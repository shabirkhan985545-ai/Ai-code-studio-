package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.model.BuildTargetType
import com.example.model.CodeDiagnostic
import com.example.model.DiagnosticSeverity
import com.example.model.ProjectFileNode
import com.example.model.QualityCheckItem
import com.example.model.QualityCheckStatus
import com.example.model.QualityControlReport
import com.example.model.StudioProject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ProjectFileManager(private val context: Context) {

    private val projectsRoot: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    private val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    private val versionsDir: File
        get() = File(context.filesDir, "versions").apply { mkdirs() }

    fun getProjectDir(projectId: String): File {
        require(projectId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid project ID" }
        return File(projectsRoot, projectId).apply { mkdirs() }
    }

    private fun resolveSafeFile(projectId: String, relativePath: String): File {
        val root = getProjectDir(projectId)
        val cleanRel = relativePath.trim().trimStart('/')
        require(cleanRel.isNotBlank() && !cleanRel.contains("..")) { "Unsafe relative path: $relativePath" }
        val target = File(root, cleanRel)
        val rootCanonical = root.canonicalPath
        val targetCanonical = target.canonicalPath
        require(targetCanonical == rootCanonical || targetCanonical.startsWith("$rootCanonical${File.separator}")) {
            "Path escapes project sandbox"
        }
        return target
    }

    fun projectExistsOnDisk(projectId: String): Boolean {
        val dir = File(projectsRoot, projectId)
        return dir.exists() && (dir.listFiles()?.isNotEmpty() == true)
    }

    fun writeAllFiles(projectId: String, files: Map<String, String>): Int {
        var count = 0
        files.forEach { (relPath, content) ->
            val file = resolveSafeFile(projectId, relPath)
            file.parentFile?.mkdirs()
            file.writeText(content)
            count++
        }
        return count
    }

    fun listFileTree(projectId: String): List<ProjectFileNode> {
        val root = getProjectDir(projectId)
        val result = mutableListOf<ProjectFileNode>()
        fun walk(dir: File, depth: Int) {
            val children = dir.listFiles()?.sortedWith(
                compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }
            ) ?: return
            for (child in children) {
                val rel = child.relativeTo(root).path.replace(File.separatorChar, '/')
                result.add(
                    ProjectFileNode(
                        relativePath = rel,
                        name = child.name,
                        directory = child.isDirectory,
                        sizeBytes = if (child.isFile) child.length() else 0L,
                        depth = depth
                    )
                )
                if (child.isDirectory) {
                    walk(child, depth + 1)
                }
            }
        }
        walk(root, 0)
        return result
    }

    fun listAllTextFiles(projectId: String): Map<String, String> {
        val root = getProjectDir(projectId)
        val map = linkedMapOf<String, String>()
        root.walkTopDown()
            .filter { it.isFile && it.length() <= 512_000 }
            .sortedBy { it.relativeTo(root).path }
            .forEach { file ->
                val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                map[rel] = runCatching { file.readText() }.getOrDefault("")
            }
        return map
    }

    fun countFiles(projectId: String): Int {
        val root = getProjectDir(projectId)
        return root.walkTopDown().count { it.isFile }
    }

    fun readFile(projectId: String, relativePath: String): String {
        val file = resolveSafeFile(projectId, relativePath)
        return if (file.exists() && file.isFile) file.readText() else ""
    }

    fun writeFile(projectId: String, relativePath: String, content: String) {
        val file = resolveSafeFile(projectId, relativePath)
        file.parentFile?.mkdirs()
        file.writeText(content)
    }

    fun createFile(projectId: String, relativePath: String, initialContent: String = "") {
        val file = resolveSafeFile(projectId, relativePath)
        require(!file.exists()) { "File already exists: $relativePath" }
        file.parentFile?.mkdirs()
        file.writeText(initialContent)
    }

    fun createFolder(projectId: String, relativePath: String) {
        val dir = resolveSafeFile(projectId, relativePath)
        dir.mkdirs()
    }

    fun renamePath(projectId: String, oldRelativePath: String, newName: String): String {
        val cleanNewName = newName.trim()
        require(cleanNewName.isNotBlank() && !cleanNewName.contains('/') && !cleanNewName.contains("..")) {
            "Invalid file or folder name"
        }
        val oldFile = resolveSafeFile(projectId, oldRelativePath)
        require(oldFile.exists()) { "Source path does not exist" }
        val newFile = File(oldFile.parentFile, cleanNewName)
        require(!newFile.exists()) { "Target already exists" }
        val ok = oldFile.renameTo(newFile)
        require(ok) { "Failed to rename path" }
        return newFile.relativeTo(getProjectDir(projectId)).path.replace(File.separatorChar, '/')
    }

    fun deletePath(projectId: String, relativePath: String) {
        val target = resolveSafeFile(projectId, relativePath)
        if (target.exists()) {
            target.deleteRecursively()
        }
    }

    fun deleteProjectDirectory(projectId: String) {
        val dir = File(projectsRoot, projectId)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    fun exportProjectToZipFile(projectId: String, archiveName: String): File {
        val root = getProjectDir(projectId)
        val safeName = archiveName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFile = File(exportsDir, "${safeName}.zip")
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
            root.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                val entry = ZipEntry(rel)
                zos.putNextEntry(entry)
                FileInputStream(file).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        return outFile
    }

    fun exportProjectToUri(projectId: String, destinationUri: Uri): Boolean {
        val root = getProjectDir(projectId)
        val output = context.contentResolver.openOutputStream(destinationUri) ?: return false
        output.use { out ->
            ZipOutputStream(BufferedOutputStream(out)).use { zos ->
                root.walkTopDown().filter { it.isFile }.forEach { file ->
                    val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                    zos.putNextEntry(ZipEntry(rel))
                    FileInputStream(file).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        return true
    }

    fun importZipFromUri(projectId: String, sourceUri: Uri): Int {
        val root = getProjectDir(projectId)
        val rootCanonical = root.canonicalPath
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Unable to open ZIP archive")

        var importedFiles = 0
        var totalBytes = 0L
        val maxTotalBytes = 32L * 1024L * 1024L // 32MB zip-bomb protection
        val maxEntries = 600

        input.use { raw ->
            ZipInputStream(BufferedInputStream(raw)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    if (importedFiles >= maxEntries) {
                        throw IllegalStateException("ZIP exceeds maximum entry limit ($maxEntries)")
                    }
                    val cleanName = entry.name.trimStart('/')
                    if (cleanName.isNotBlank() && !cleanName.contains("..") && !cleanName.startsWith("__MACOSX")) {
                        val destFile = File(root, cleanName)
                        val destCanonical = destFile.canonicalPath
                        if (!destCanonical.startsWith("$rootCanonical${File.separator}") && destCanonical != rootCanonical) {
                            throw SecurityException("Blocked unsafe ZIP path: $cleanName")
                        }
                        if (entry.isDirectory) {
                            destFile.mkdirs()
                        } else {
                            destFile.parentFile?.mkdirs()
                            FileOutputStream(destFile).use { fos ->
                                val buffer = ByteArray(8192)
                                var read = zis.read(buffer)
                                while (read != -1) {
                                    totalBytes += read
                                    if (totalBytes > maxTotalBytes) {
                                        throw IllegalStateException("ZIP archive exceeds 32MB uncompressed limit")
                                    }
                                    fos.write(buffer, 0, read)
                                    read = zis.read(buffer)
                                }
                            }
                            importedFiles++
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        return importedFiles
    }

    fun formatCode(relativePath: String, source: String): String {
        val ext = relativePath.substringAfterLast('.', "").lowercase()
        if (ext !in listOf("kt", "java", "gradle", "kts", "json", "css", "js")) {
            return source.lines().joinToString("\n") { it.trimEnd() }
        }
        val out = StringBuilder()
        var indent = 0
        source.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                out.append('\n')
                return@forEach
            }
            if (trimmed.startsWith("}") || trimmed.startsWith("]") || trimmed.startsWith(")")) {
                indent = (indent - 1).coerceAtLeast(0)
            }
            out.append("    ".repeat(indent)).append(trimmed).append('\n')
            val opens = trimmed.count { it == '{' } - trimmed.count { it == '}' }
            if (opens > 0) {
                indent += opens
            } else if (opens < 0 && !(trimmed.startsWith("}"))) {
                indent = (indent + opens).coerceAtLeast(0)
            }
        }
        return out.toString().trimEnd() + "\n"
    }

    fun analyzeProjectFiles(projectId: String): List<CodeDiagnostic> {
        val files = listAllTextFiles(projectId)
        val diagnostics = mutableListOf<CodeDiagnostic>()

        if (!files.keys.any { it.endsWith("AndroidManifest.xml") }) {
            diagnostics.add(
                CodeDiagnostic(
                    relativePath = "app/src/main/AndroidManifest.xml",
                    line = 1,
                    severity = DiagnosticSeverity.ERROR,
                    message = "Missing AndroidManifest.xml in app/src/main/."
                )
            )
        }
        if (!files.keys.any { it.endsWith("build.gradle.kts") || it.endsWith("build.gradle") }) {
            diagnostics.add(
                CodeDiagnostic(
                    relativePath = "app/build.gradle.kts",
                    line = 1,
                    severity = DiagnosticSeverity.ERROR,
                    message = "Missing Gradle build script (build.gradle.kts or build.gradle)."
                )
            )
        }

        files.forEach { (path, content) ->
            when (path.substringAfterLast('.', "").lowercase()) {
                "xml" -> diagnostics.addAll(validateXml(path, content))
                "kt", "java" -> diagnostics.addAll(validateJvmSource(path, content))
                "json" -> diagnostics.addAll(validateJson(path, content))
            }
        }
        return diagnostics
    }

    private fun validateXml(path: String, content: String): List<CodeDiagnostic> {
        if (content.isBlank()) {
            return listOf(CodeDiagnostic(path, 1, DiagnosticSeverity.ERROR, "XML file is empty."))
        }
        return try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(content))
            var event = parser.eventType
            var hasApplication = false
            var hasActivity = false
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    if (parser.name == "application") hasApplication = true
                    if (parser.name == "activity") hasActivity = true
                }
                event = parser.next()
            }
            if (path.endsWith("AndroidManifest.xml") && (!hasApplication || !hasActivity)) {
                listOf(
                    CodeDiagnostic(
                        path,
                        1,
                        DiagnosticSeverity.WARNING,
                        "Manifest should declare both <application> and at least one <activity>."
                    )
                )
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            val line = (e as? org.xmlpull.v1.XmlPullParserException)?.lineNumber?.coerceAtLeast(1) ?: 1
            listOf(
                CodeDiagnostic(
                    path,
                    line,
                    DiagnosticSeverity.ERROR,
                    "XML syntax error: ${e.message ?: "Malformed XML"}"
                )
            )
        }
    }

    private fun validateJvmSource(path: String, content: String): List<CodeDiagnostic> {
        val issues = mutableListOf<CodeDiagnostic>()
        if (!content.contains("package ")) {
            issues.add(
                CodeDiagnostic(path, 1, DiagnosticSeverity.WARNING, "Missing package declaration.")
            )
        }
        var braceBalance = 0
        var parenBalance = 0
        var inString = false
        var inLineComment = false
        var inBlockComment = false
        var lineNum = 1
        var i = 0
        while (i < content.length) {
            val c = content[i]
            val next = if (i + 1 < content.length) content[i + 1] else '\u0000'
            if (c == '\n') {
                inLineComment = false
                lineNum++
                i++
                continue
            }
            if (inLineComment) {
                i++
                continue
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false
                    i += 2
                } else {
                    i++
                }
                continue
            }
            if (!inString && c == '/' && next == '/') {
                inLineComment = true
                i += 2
                continue
            }
            if (!inString && c == '/' && next == '*') {
                inBlockComment = true
                i += 2
                continue
            }
            if (c == '"' && (i == 0 || content[i - 1] != '\\')) {
                inString = !inString
                i++
                continue
            }
            if (!inString) {
                when (c) {
                    '{' -> braceBalance++
                    '}' -> {
                        braceBalance--
                        if (braceBalance < 0) {
                            issues.add(CodeDiagnostic(path, lineNum, DiagnosticSeverity.ERROR, "Unexpected closing brace '}'"))
                            braceBalance = 0
                        }
                    }
                    '(' -> parenBalance++
                    ')' -> {
                        parenBalance--
                        if (parenBalance < 0) {
                            issues.add(CodeDiagnostic(path, lineNum, DiagnosticSeverity.ERROR, "Unexpected closing parenthesis ')'"))
                            parenBalance = 0
                        }
                    }
                }
            }
            i++
        }
        if (braceBalance > 0) {
            issues.add(CodeDiagnostic(path, lineNum, DiagnosticSeverity.ERROR, "Unclosed '{' brace ($braceBalance remaining)."))
        }
        if (parenBalance > 0) {
            issues.add(CodeDiagnostic(path, lineNum, DiagnosticSeverity.ERROR, "Unclosed '(' parenthesis ($parenBalance remaining)."))
        }
        if (path.endsWith(".java") && !content.contains("class ") && !content.contains("interface ") && !content.contains("enum ")) {
            issues.add(CodeDiagnostic(path, 1, DiagnosticSeverity.WARNING, "Java file contains no class/interface/enum declaration."))
        }
        return issues
    }

    private fun validateJson(path: String, content: String): List<CodeDiagnostic> {
        return try {
            val trimmed = content.trim()
            if (trimmed.startsWith("[")) org.json.JSONArray(trimmed) else org.json.JSONObject(trimmed)
            emptyList()
        } catch (e: Exception) {
            listOf(CodeDiagnostic(path, 1, DiagnosticSeverity.ERROR, "Invalid JSON: ${e.message}"))
        }
    }

    fun saveVersionSnapshotArchive(projectId: String, versionId: String): Long {
        require(versionId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid version ID" }
        val root = getProjectDir(projectId)
        val projectVersionsDir = File(versionsDir, projectId).apply { mkdirs() }
        val zipFile = File(projectVersionsDir, "$versionId.zip")
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
            root.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                zos.putNextEntry(ZipEntry(rel))
                FileInputStream(file).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        return zipFile.length()
    }

    fun restoreVersionSnapshotArchive(projectId: String, versionId: String): Int {
        require(versionId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid version ID" }
        val zipFile = File(File(versionsDir, projectId), "$versionId.zip")
        require(zipFile.exists()) { "Version snapshot archive not found on this device." }
        val root = getProjectDir(projectId)
        val rootCanonical = root.canonicalPath
        root.listFiles()?.forEach { it.deleteRecursively() }

        var restored = 0
        var totalBytes = 0L
        val maxTotalBytes = 32L * 1024L * 1024L
        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val cleanName = entry.name.trimStart('/')
                if (cleanName.isNotBlank() && !cleanName.contains("..")) {
                    val destFile = File(root, cleanName)
                    val destCanonical = destFile.canonicalPath
                    if (!destCanonical.startsWith("$rootCanonical${File.separator}") && destCanonical != rootCanonical) {
                        throw SecurityException("Unsafe path in version archive: $cleanName")
                    }
                    if (entry.isDirectory) {
                        destFile.mkdirs()
                    } else {
                        destFile.parentFile?.mkdirs()
                        FileOutputStream(destFile).use { fos ->
                            val buffer = ByteArray(8192)
                            var read = zis.read(buffer)
                            while (read != -1) {
                                totalBytes += read
                                if (totalBytes > maxTotalBytes) {
                                    throw IllegalStateException("Snapshot exceeds size limit")
                                }
                                fos.write(buffer, 0, read)
                                read = zis.read(buffer)
                            }
                        }
                        restored++
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return restored
    }

    fun deleteVersionSnapshotArchive(projectId: String, versionId: String) {
        val zipFile = File(File(versionsDir, projectId), "$versionId.zip")
        if (zipFile.exists()) zipFile.delete()
    }

    fun deleteAllVersionsForProject(projectId: String) {
        val dir = File(versionsDir, projectId)
        if (dir.exists()) dir.deleteRecursively()
    }

    fun duplicateProjectFiles(
        sourceProjectId: String,
        targetProjectId: String,
        oldPackage: String,
        newPackage: String,
        newAppName: String
    ): Int {
        val sourceFiles = listAllTextFiles(sourceProjectId)
        val oldPkgPath = oldPackage.replace('.', '/')
        val newPkgPath = newPackage.replace('.', '/')
        val duplicated = linkedMapOf<String, String>()

        sourceFiles.forEach { (rel, rawContent) ->
            var nextRel = rel
            if (oldPkgPath != newPkgPath && rel.contains("/$oldPkgPath/")) {
                nextRel = rel.replace("/$oldPkgPath/", "/$newPkgPath/")
            }
            var nextContent = rawContent
            if (oldPackage != newPackage) {
                nextContent = nextContent.replace(oldPackage, newPackage)
            }
            if (nextRel.endsWith("strings.xml")) {
                nextContent = nextContent.replace(
                    Regex("""<string name="app_name">.*?</string>"""),
                    """<string name="app_name">${escapeXml(newAppName)}</string>"""
                )
            } else if (nextRel.endsWith("settings.gradle.kts") || nextRel.endsWith("settings.gradle")) {
                nextContent = nextContent.replace(
                    Regex("""rootProject\.name\s*=\s*["'].*?["']"""),
                    """rootProject.name = "$newAppName""""
                )
            }
            duplicated[nextRel] = nextContent
        }
        return writeAllFiles(targetProjectId, duplicated)
    }

    fun renameProjectOnDisk(projectId: String, newAppName: String) {
        val files = listAllTextFiles(projectId)
        val safeName = newAppName.trim().ifBlank { "MyApp" }
        files.keys.filter { it.endsWith("strings.xml") }.forEach { path ->
            val updated = files.getValue(path).replace(
                Regex("""<string name="app_name">.*?</string>"""),
                """<string name="app_name">${escapeXml(safeName)}</string>"""
            )
            writeFile(projectId, path, updated)
        }
        files.keys.filter { it.endsWith("settings.gradle.kts") || it.endsWith("settings.gradle") }.forEach { path ->
            val updated = files.getValue(path).replace(
                Regex("""rootProject\.name\s*=\s*["'].*?["']"""),
                """rootProject.name = "$safeName""""
            )
            writeFile(projectId, path, updated)
        }
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    fun computeTotalProjectsStorageBytes(): Long =
        projectsRoot.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun computeTotalVersionsStorageBytes(): Long =
        versionsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun runQualityControlChecks(
        project: StudioProject,
        workerConfigured: Boolean,
        lastArtifactFile: File?,
        lastTargetType: BuildTargetType
    ): QualityControlReport {
        val files = listAllTextFiles(project.id)
        val diagnostics = analyzeProjectFiles(project.id)
        val errors = diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }
        val warnings = diagnostics.filter { it.severity == DiagnosticSeverity.WARNING }

        val hasSettings = files.keys.any { it == "settings.gradle.kts" || it == "settings.gradle" }
        val hasRootGradle = files.keys.any { it == "build.gradle.kts" || it == "build.gradle" }
        val hasAppGradle = files.keys.any { it == "app/build.gradle.kts" || it == "app/build.gradle" }
        val structureOk = hasSettings && hasRootGradle && hasAppGradle

        val hasManifest = files.keys.any { it.endsWith("app/src/main/AndroidManifest.xml") || it.endsWith("AndroidManifest.xml") }
        val hasStrings = files.keys.any { it.endsWith("res/values/strings.xml") }
        val hasMainActivity = files.keys.any { it.endsWith("MainActivity.kt") || it.endsWith("MainActivity.java") }
        val requiredOk = hasManifest && hasStrings && hasMainActivity

        val testFiles = files.keys.filter { it.contains("/src/test/") && (it.endsWith(".kt") || it.endsWith(".java")) }
        val testErrors = errors.filter { it.relativePath.contains("/src/test/") }
        val testCheck = when {
            testFiles.isEmpty() -> QualityCheckItem(
                title = "Unit Tests",
                detail = "No test files under src/test/; add unit tests or ask AI to generate them.",
                status = QualityCheckStatus.WARNING
            )
            testErrors.isNotEmpty() -> QualityCheckItem(
                title = "Unit Tests",
                detail = "${testErrors.size} error(s) in ${testFiles.size} test file(s).",
                status = QualityCheckStatus.FAILED
            )
            else -> QualityCheckItem(
                title = "Unit Tests",
                detail = "${testFiles.size} test file(s) statically verified (execution runs on Gradle worker).",
                status = QualityCheckStatus.PASSED
            )
        }

        val staticItem = when {
            errors.isNotEmpty() -> QualityCheckItem(
                title = "Static & Syntax Validation",
                detail = "${errors.size} error(s), ${warnings.size} warning(s) detected across ${files.size} files.",
                status = QualityCheckStatus.FAILED
            )
            warnings.isNotEmpty() -> QualityCheckItem(
                title = "Static & Syntax Validation",
                detail = "0 errors, ${warnings.size} warning(s) across ${files.size} files.",
                status = QualityCheckStatus.WARNING
            )
            else -> QualityCheckItem(
                title = "Static & Syntax Validation",
                detail = "0 errors across ${files.size} files.",
                status = QualityCheckStatus.PASSED
            )
        }

        var artifactVerified = false
        val buildAndArtifactItem = when {
            lastArtifactFile != null && lastArtifactFile.exists() -> {
                val validArchive = verifyBinaryArtifactArchive(lastArtifactFile, lastTargetType)
                if (validArchive) {
                    artifactVerified = true
                    QualityCheckItem(
                        title = "Compiled Artifact & Verification",
                        detail = "Verified real ${lastTargetType.extension.uppercase()} (${lastArtifactFile.name}, ${lastArtifactFile.length() / 1024} KB).",
                        status = QualityCheckStatus.PASSED
                    )
                } else {
                    QualityCheckItem(
                        title = "Compiled Artifact & Verification",
                        detail = "Artifact ${lastArtifactFile.name} failed binary manifest/DEX verification.",
                        status = QualityCheckStatus.FAILED
                    )
                }
            }
            workerConfigured -> QualityCheckItem(
                title = "Gradle Compilation & Artifact",
                detail = "Gradle worker configured — run Build APK/AAB to compile & verify output binary.",
                status = QualityCheckStatus.WARNING
            )
            else -> QualityCheckItem(
                title = "Gradle Compilation & Artifact",
                detail = "Pre-flight ready; configure a Remote Gradle Build Worker URL in Settings to compile real .apk/.aab.",
                status = QualityCheckStatus.PENDING_WORKER
            )
        }

        val items = listOf(
            QualityCheckItem(
                title = "Project Structure",
                detail = if (structureOk) {
                    "settings.gradle, root build script, and app/ module present."
                } else {
                    "Missing Gradle structure (${listOfNotNull(if (!hasSettings) "settings.gradle.kts" else null, if (!hasRootGradle) "build.gradle.kts" else null, if (!hasAppGradle) "app/build.gradle.kts" else null).joinToString()})."
                },
                status = if (structureOk) QualityCheckStatus.PASSED else QualityCheckStatus.FAILED
            ),
            QualityCheckItem(
                title = "Required Android Files",
                detail = if (requiredOk) {
                    "AndroidManifest.xml, strings.xml, and MainActivity present."
                } else {
                    "Missing required entry files (${listOfNotNull(if (!hasManifest) "AndroidManifest.xml" else null, if (!hasStrings) "strings.xml" else null, if (!hasMainActivity) "MainActivity" else null).joinToString()})."
                },
                status = if (requiredOk) QualityCheckStatus.PASSED else QualityCheckStatus.FAILED
            ),
            staticItem,
            testCheck,
            buildAndArtifactItem
        )

        val hasBlocking = items.any { it.status == QualityCheckStatus.FAILED }
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        return QualityControlReport(
            projectId = project.id,
            generatedAtLabel = stamp,
            overallReady = !hasBlocking,
            hasBlockingErrors = hasBlocking,
            artifactVerified = artifactVerified,
            items = items
        )
    }

    private fun verifyBinaryArtifactArchive(file: File, targetType: BuildTargetType): Boolean {
        if (!file.exists() || file.length() < 1024L) return false
        return try {
            ZipFile(file).use { zip ->
                if (targetType == BuildTargetType.RELEASE_AAB || file.extension.equals("aab", ignoreCase = true)) {
                    zip.getEntry("BundleConfig.pb") != null || zip.getEntry("base/manifest/AndroidManifest.xml") != null
                } else {
                    zip.getEntry("AndroidManifest.xml") != null &&
                        (zip.getEntry("classes.dex") != null || zip.entries().asSequence().any { it.name.endsWith(".dex") })
                }
            }
        } catch (_: Exception) {
            false
        }
    }
}
