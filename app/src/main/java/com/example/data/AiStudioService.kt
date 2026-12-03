package com.example.data

import android.util.Log
import com.example.model.AiChatMessage
import com.example.model.AiProjectMemory
import com.example.model.CodeDiagnostic
import com.example.model.CodeLanguage
import com.example.model.OneClickStage
import com.example.model.StageState
import com.example.model.StudioProject
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class GeneratedProjectOutput(
    val appName: String,
    val packageName: String,
    val summary: String,
    val primaryColorHex: String,
    val secondaryColorHex: String,
    val architectureNotes: String,
    val preservedFeatures: List<String>,
    val keyFileRoles: List<String>,
    val files: Map<String, String>
)

data class ChatModificationOutput(
    val reply: String,
    val updatedFiles: Map<String, String>,
    val deletedFiles: List<String>,
    val updatedArchitectureSummary: String? = null,
    val addedFeatures: List<String> = emptyList(),
    val updatedFileRoles: List<String> = emptyList()
)

data class AiBugFixOutput(
    val rootCauseSummary: String,
    val suspectedFiles: List<String>,
    val updatedFiles: Map<String, String>,
    val deletedFiles: List<String>
)

class AiStudioService {

    private companion object {
        const val TAG = "AiStudioService"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    private val projectGenSchema = Schema.obj(
        properties = mapOf(
            "appName" to Schema.string(description = "Short 1-3 word Android app name"),
            "packageName" to Schema.string(description = "Valid reverse-DNS package name e.g. com.studio.myapp"),
            "summary" to Schema.string(description = "Concise 1-2 sentence summary of the generated app"),
            "primaryColorHex" to Schema.string(description = "Primary hex color e.g. #8B5CF6"),
            "secondaryColorHex" to Schema.string(description = "Secondary hex color e.g. #3B82F6"),
            "architectureNotes" to Schema.string(description = "Concise architecture, navigation, and database breakdown"),
            "preservedFeatures" to Schema.array(
                description = "List of implemented features and screens to preserve in future edits",
                items = Schema.string(description = "Feature name")
            ),
            "keyFileRoles" to Schema.array(
                description = "Key files and their roles formatted as 'path: role'",
                items = Schema.string(description = "File role mapping")
            ),
            "files" to Schema.array(
                description = "Complete Android project source and Gradle files",
                items = Schema.obj(
                    properties = mapOf(
                        "relativePath" to Schema.string(description = "Path relative to project root e.g. app/src/main/java/com/studio/myapp/MainActivity.kt"),
                        "content" to Schema.string(description = "Full valid file content")
                    )
                )
            )
        )
    )

    private val chatEditSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Clear explanation of the code changes made"),
            "updatedArchitectureSummary" to Schema.string(description = "Updated architecture summary preserving existing components"),
            "addedFeatures" to Schema.array(
                description = "New features added by this change",
                items = Schema.string(description = "Feature summary")
            ),
            "updatedFileRoles" to Schema.array(
                description = "Updated or created file role mappings formatted as 'path: role'",
                items = Schema.string(description = "File role")
            ),
            "fileChanges" to Schema.array(
                description = "Files created, updated, or deleted in the project",
                items = Schema.obj(
                    properties = mapOf(
                        "relativePath" to Schema.string(description = "Relative file path inside the project"),
                        "action" to Schema.enumeration(values = listOf("UPSERT", "DELETE")),
                        "content" to Schema.string(description = "Full updated file content when action is UPSERT, empty string when DELETE")
                    )
                )
            )
        )
    )

    private val bugFixSchema = Schema.obj(
        properties = mapOf(
            "rootCauseSummary" to Schema.string(description = "Diagnosis of the compilation/Gradle/syntax errors found"),
            "suspectedFiles" to Schema.array(
                description = "Paths of problematic files identified in the build logs or diagnostics",
                items = Schema.string(description = "Relative file path")
            ),
            "fileChanges" to Schema.array(
                description = "Corrected full file contents to fix the build errors",
                items = Schema.obj(
                    properties = mapOf(
                        "relativePath" to Schema.string(description = "Relative file path"),
                        "action" to Schema.enumeration(values = listOf("UPSERT", "DELETE")),
                        "content" to Schema.string(description = "Complete fixed file content when action is UPSERT")
                    )
                )
            )
        )
    )

    private fun jsonGenConfig(schema: Schema, level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun textGenConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryProjectModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = jsonGenConfig(projectGenSchema, ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are a senior Android architect inside AI Code Studio. " +
                        "Generate clean, compilable, production-grade Android projects using either Kotlin (Jetpack Compose Material 3) or Java (AndroidX Material + XML layouts) as requested. " +
                        "Always include settings.gradle.kts, build.gradle.kts, gradle.properties, app/build.gradle.kts, app/src/main/AndroidManifest.xml, res/values/strings.xml, res/values/colors.xml, res/values/themes.xml, and MainActivity plus screen/model files. " +
                        "Never include markdown code fences inside JSON fields."
                )
            }
        )
    }

    private val fallbackProjectModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = jsonGenConfig(projectGenSchema, ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You are a senior Android architect inside AI Code Studio. " +
                        "Generate clean, compilable Android projects using Kotlin or Java as requested. " +
                        "Always include Gradle build scripts, AndroidManifest.xml, resources, and MainActivity."
                )
            }
        )
    }

    private val primaryChatEditModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = jsonGenConfig(chatEditSchema, ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are the AI coding assistant in AI Code Studio. " +
                        "When asked to add features, change themes, add screens, or fix errors, always return complete updated file contents in fileChanges so the IDE applies them directly to disk. " +
                        "Never truncate files with '// ... existing code'. Return full valid files."
                )
            }
        )
    }

    private val fallbackChatEditModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = jsonGenConfig(chatEditSchema, ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You are the AI coding assistant in AI Code Studio. " +
                        "Return complete updated file contents in fileChanges so the IDE writes them directly to disk."
                )
            }
        )
    }

    private val primaryCodeAssistModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textGenConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCodeAssistModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textGenConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primaryBugFixModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = jsonGenConfig(bugFixSchema, ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are the AI Auto Bug Fix engine inside AI Code Studio. " +
                        "Inspect Gradle build logs, compilation errors, missing dependencies, wrong imports, and Kotlin/Java syntax issues. " +
                        "Identify exact failing files and output complete corrected file contents in fileChanges so the project builds cleanly. " +
                        "Never truncate code or emit placeholders."
                )
            }
        )
    }

    private val fallbackBugFixModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = jsonGenConfig(bugFixSchema, ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You are the AI Auto Bug Fix engine inside AI Code Studio. " +
                        "Fix Gradle, dependency, import, and Kotlin/Java compiler errors by returning complete corrected files in fileChanges."
                )
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateAndroidProject(
        userPrompt: String,
        language: CodeLanguage,
        minSdk: Int = 24,
        targetSdk: Int = 35,
        onStageUpdate: (OneClickStage, StageState, String) -> Unit = { _, _, _ -> }
    ): GeneratedProjectOutput {
        onStageUpdate(OneClickStage.UNDERSTANDING_PROMPT, StageState.ACTIVE, "Analyzing requirements & feature scope...")
        val promptText = """
Build a complete ${language.displayName} Android application for this request:
"$userPrompt"

Constraints:
- Language: ${language.displayName} (${if (language == CodeLanguage.KOTLIN) "Jetpack Compose + Material 3" else "AndroidX AppCompat + Material Components + XML layouts"})
- minSdk = $minSdk, targetSdk = $targetSdk
- Include navigation, rich interactive UI screens, domain data models, local/repository persistence structure, and error handling.
- Ensure AndroidManifest.xml, app/build.gradle.kts, build.gradle.kts, settings.gradle.kts, gradle.properties, strings.xml, colors.xml, themes.xml, and MainActivity.${language.ext} are complete and valid.
- Include at least one unit test file under app/src/test/java/... verifying core logic.
- Populate preservedFeatures and keyFileRoles accurately for AI Project Memory.
""".trimIndent()
        onStageUpdate(OneClickStage.UNDERSTANDING_PROMPT, StageState.COMPLETED, "Requirements extracted (${language.displayName})")
        onStageUpdate(OneClickStage.PLANNING_ARCHITECTURE, StageState.ACTIVE, "Designing architecture, navigation & dependencies...")

        var enteredDesign = false
        var enteredCodegen = false
        val jsonString = runWithFallback(primaryProjectModel, fallbackProjectModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(promptText).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val len = buffer.length
                    if (!enteredDesign && len > 220) {
                        enteredDesign = true
                        onStageUpdate(OneClickStage.PLANNING_ARCHITECTURE, StageState.COMPLETED, "Architecture & dependencies planned")
                        onStageUpdate(OneClickStage.DESIGNING_UI, StageState.ACTIVE, "Designing screens, palette & Compose/XML UI...")
                    }
                    if (!enteredCodegen && (len > 900 || buffer.contains("\"files\""))) {
                        enteredCodegen = true
                        onStageUpdate(OneClickStage.DESIGNING_UI, StageState.COMPLETED, "UI hierarchy & theme designed")
                        onStageUpdate(OneClickStage.GENERATING_SOURCE_CODE, StageState.ACTIVE, "Streaming ${language.displayName} source code...")
                    }
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI model returned an empty project response.")
        }

        if (!enteredDesign) {
            onStageUpdate(OneClickStage.PLANNING_ARCHITECTURE, StageState.COMPLETED, "Architecture planned")
            onStageUpdate(OneClickStage.DESIGNING_UI, StageState.COMPLETED, "UI designed")
        } else if (!enteredCodegen) {
            onStageUpdate(OneClickStage.DESIGNING_UI, StageState.COMPLETED, "UI designed")
        }
        onStageUpdate(OneClickStage.GENERATING_SOURCE_CODE, StageState.COMPLETED, "Source code generated")

        val root = JSONObject(jsonString)
        val appName = root.optString("appName", "StudioApp").trim().ifBlank { "StudioApp" }.take(40)
        val pkg = FirestoreStudioRepository.sanitizePackageName(
            root.optString("packageName", "com.studio.generatedapp")
        )
        val summary = root.optString("summary", userPrompt.take(200))
        val primaryHex = FirestoreStudioRepository.normalizeHex(root.optString("primaryColorHex"), "#8B5CF6")
        val secondaryHex = FirestoreStudioRepository.normalizeHex(root.optString("secondaryColorHex"), "#3B82F6")
        val notes = root.optString("architectureNotes", "")

        val preservedFeatures = buildList {
            val arr = root.optJSONArray("preservedFeatures")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it.take(120)) }
                }
            }
        }
        val keyFileRoles = buildList {
            val arr = root.optJSONArray("keyFileRoles")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it.take(200)) }
                }
            }
        }

        val filesMap = linkedMapOf<String, String>()
        val filesArr = root.optJSONArray("files")
        if (filesArr != null) {
            for (i in 0 until filesArr.length()) {
                val obj = filesArr.optJSONObject(i) ?: continue
                val rel = obj.optString("relativePath").trim().trimStart('/')
                val body = obj.optString("content")
                if (rel.isNotBlank() && !rel.contains("..")) {
                    filesMap[rel] = body
                }
            }
        }

        // Guarantee essential Gradle & manifest skeleton files exist
        val fallbackSkeleton = ProjectTemplates.generateFilesForTemplate(
            templateId = "business",
            appName = appName,
            packageName = pkg,
            language = language,
            minSdk = minSdk,
            targetSdk = targetSdk,
            primaryColorHex = primaryHex,
            secondaryColorHex = secondaryHex
        )
        fallbackSkeleton.forEach { (rel, content) ->
            if (!filesMap.containsKey(rel) && !rel.endsWith("MainActivity.${language.ext}")) {
                filesMap[rel] = content
            }
        }
        val hasEntryActivity = filesMap.keys.any { it.endsWith("MainActivity.${language.ext}") }
        if (!hasEntryActivity) {
            val mainKey = fallbackSkeleton.keys.first { it.endsWith("MainActivity.${language.ext}") }
            filesMap[mainKey] = fallbackSkeleton.getValue(mainKey)
        }

        val computedRoles = if (keyFileRoles.isNotEmpty()) {
            keyFileRoles
        } else {
            filesMap.keys.take(15).map { path -> "$path: Generated project component" }
        }

        return GeneratedProjectOutput(
            appName = appName,
            packageName = pkg,
            summary = summary,
            primaryColorHex = primaryHex,
            secondaryColorHex = secondaryHex,
            architectureNotes = notes.ifBlank { summary },
            preservedFeatures = preservedFeatures,
            keyFileRoles = computedRoles,
            files = filesMap
        )
    }

    suspend fun modifyProjectWithChat(
        project: StudioProject,
        currentFiles: Map<String, String>,
        chatHistory: List<AiChatMessage>,
        userInstruction: String,
        memory: AiProjectMemory? = null
    ): ChatModificationOutput {
        val memorySection = if (memory != null) {
            buildString {
                appendLine("=== AI PROJECT MEMORY (STRICTLY PRESERVE EXISTING FEATURES) ===")
                appendLine("Architecture: ${memory.architectureSummary}")
                if (memory.preservedFeatures.isNotEmpty()) {
                    appendLine("Preserved Features (DO NOT REMOVE OR BREAK): ${memory.preservedFeatures.joinToString(" | ")}")
                }
                if (memory.keyFileRoles.isNotEmpty()) {
                    appendLine("Known File Roles:")
                    memory.keyFileRoles.take(20).forEach { appendLine("  - $it") }
                }
                if (memory.lastModifiedSummary.isNotBlank()) {
                    appendLine("Previous Change: ${memory.lastModifiedSummary}")
                }
            }
        } else {
            ""
        }

        val contextSnippet = buildString {
            appendLine("Project Name: ${project.name}")
            appendLine("Package: ${project.packageName}")
            appendLine("Language: ${project.language}")
            appendLine("SDK: min=${project.minSdk}, target=${project.targetSdk}")
            appendLine("All existing file paths (${currentFiles.size}): ${currentFiles.keys.joinToString(", ")}")
            if (memorySection.isNotBlank()) appendLine(memorySection)
            appendLine("Active file snapshots:")
            currentFiles.entries.take(16).forEach { (path, body) ->
                appendLine("--- FILE: $path ---")
                appendLine(body.take(4000))
            }
        }

        val geminiHistory = chatHistory.takeLast(8).map { msg ->
            content(if (msg.role == "USER") "user" else "model") {
                text(msg.text.take(2000))
            }
        }

        val prompt = """
Active Project Context:
$contextSnippet

Developer Request:
"$userInstruction"

Instructions:
1. Understand existing architecture and preserved features before modifying anything.
2. Modify ONLY the necessary files and avoid overwriting working unrelated code.
3. Return complete updated file contents in fileChanges, plus updatedArchitectureSummary, addedFeatures, and updatedFileRoles.
""".trimIndent()

        val jsonString = runWithFallback(primaryChatEditModel, fallbackChatEditModel) { model ->
            val chat = model.startChat(history = geminiHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI coding assistant returned an empty response.")
        }

        val root = JSONObject(jsonString)
        val reply = root.optString("reply", "Updated project files.")
        val updated = linkedMapOf<String, String>()
        val deleted = mutableListOf<String>()
        val changesArr = root.optJSONArray("fileChanges")
        if (changesArr != null) {
            for (i in 0 until changesArr.length()) {
                val obj = changesArr.optJSONObject(i) ?: continue
                val rel = obj.optString("relativePath").trim().trimStart('/')
                val action = obj.optString("action", "UPSERT")
                val body = obj.optString("content")
                if (rel.isNotBlank() && !rel.contains("..")) {
                    if (action == "DELETE") {
                        deleted.add(rel)
                    } else if (body.isNotBlank()) {
                        updated[rel] = body
                    }
                }
            }
        }
        val addedFeatures = buildList {
            val arr = root.optJSONArray("addedFeatures")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it.take(120)) }
                }
            }
        }
        val updatedRoles = buildList {
            val arr = root.optJSONArray("updatedFileRoles")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it.take(200)) }
                }
            }
        }

        return ChatModificationOutput(
            reply = reply,
            updatedFiles = updated,
            deletedFiles = deleted,
            updatedArchitectureSummary = root.optString("updatedArchitectureSummary").trim().ifBlank { null },
            addedFeatures = addedFeatures,
            updatedFileRoles = updatedRoles
        )
    }

    suspend fun analyzeAndFixBuildErrors(
        project: StudioProject,
        currentFiles: Map<String, String>,
        buildLogs: List<String>,
        diagnostics: List<CodeDiagnostic>,
        memory: AiProjectMemory? = null
    ): AiBugFixOutput {
        val logText = buildLogs.takeLast(120).joinToString("\n").ifBlank { "(no Gradle logs captured)" }
        val diagText = diagnostics.joinToString("\n") {
            "- ${it.relativePath}:${it.line} [${it.severity}] ${it.message}"
        }.ifBlank { "(none)" }

        // Prioritize files mentioned in logs/diagnostics plus Gradle scripts and Manifest
        val priorityPaths = currentFiles.keys.sortedByDescending { path ->
            val mentionedInLog = logText.contains(path.substringAfterLast('/'))
            val mentionedInDiag = diagnostics.any { it.relativePath == path }
            val isCoreConfig = path.endsWith("build.gradle.kts") || path.endsWith("build.gradle") ||
                path.endsWith("AndroidManifest.xml") || path.endsWith("MainActivity.kt") || path.endsWith("MainActivity.java")
            when {
                mentionedInDiag || mentionedInLog -> 3
                isCoreConfig -> 2
                else -> 1
            }
        }

        val filesContext = buildString {
            priorityPaths.take(18).forEach { path ->
                appendLine("--- FILE: $path ---")
                appendLine(currentFiles[path].orEmpty().take(4500))
            }
        }

        val memoryNote = memory?.let {
            "Architecture: ${it.architectureSummary}\nPreserved Features: ${it.preservedFeatures.joinToString(", ")}"
        }.orEmpty()

        val prompt = """
Fix the build/compilation errors for Android project `${project.name}` (${project.packageName}, ${project.language}).
$memoryNote

=== GRADLE / BUILD LOGS ===
$logText

=== STATIC DIAGNOSTICS ===
$diagText

=== PROJECT FILES ===
$filesContext

Tasks:
1. Identify compilation errors, missing dependencies in build.gradle(.kts), incorrect imports, and Kotlin/Java/XML errors.
2. List the problematic files in suspectedFiles.
3. Return complete corrected contents for only the files that need fixes in fileChanges, preserving existing working features.
""".trimIndent()

        val jsonString = runWithFallback(primaryBugFixModel, fallbackBugFixModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (jsonString.isBlank()) {
            throw IllegalStateException("AI Auto Bug Fix returned an empty response.")
        }

        val root = JSONObject(jsonString)
        val rootCause = root.optString("rootCauseSummary", "Generated fixes for detected build issues.")
        val suspected = buildList {
            val arr = root.optJSONArray("suspectedFiles")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }
        val updated = linkedMapOf<String, String>()
        val deleted = mutableListOf<String>()
        val changesArr = root.optJSONArray("fileChanges")
        if (changesArr != null) {
            for (i in 0 until changesArr.length()) {
                val obj = changesArr.optJSONObject(i) ?: continue
                val rel = obj.optString("relativePath").trim().trimStart('/')
                val action = obj.optString("action", "UPSERT")
                val body = obj.optString("content")
                if (rel.isNotBlank() && !rel.contains("..")) {
                    if (action == "DELETE") deleted.add(rel) else if (body.isNotBlank()) updated[rel] = body
                }
            }
        }

        return AiBugFixOutput(
            rootCauseSummary = rootCause,
            suspectedFiles = suspected,
            updatedFiles = updated,
            deletedFiles = deleted
        )
    }

    suspend fun explainBuildError(
        project: StudioProject,
        buildLogs: List<String>,
        diagnostics: List<CodeDiagnostic>
    ): String {
        val logText = buildLogs.takeLast(80).joinToString("\n").ifBlank { "(no Gradle logs)" }
        val diagText = diagnostics.joinToString("\n") {
            "- ${it.relativePath}:${it.line} [${it.severity}] ${it.message}"
        }.ifBlank { "(none)" }

        val prompt = """
Explain why the Android build for `${project.name}` (${project.language}) failed, in plain developer language:
1. Root cause
2. Problematic file(s) & line/dependency
3. How to fix it

Build Logs:
$logText

Static Diagnostics:
$diagText
""".trimIndent()

        val result = runWithFallback(primaryCodeAssistModel, fallbackCodeAssistModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (result.isBlank()) throw IllegalStateException("AI returned an empty error explanation.")
        return result.trim()
    }

    suspend fun fixDiagnostics(
        project: StudioProject,
        files: Map<String, String>,
        diagnostics: List<CodeDiagnostic>
    ): ChatModificationOutput {
        val fixResult = analyzeAndFixBuildErrors(
            project = project,
            currentFiles = files,
            buildLogs = emptyList(),
            diagnostics = diagnostics
        )
        return ChatModificationOutput(
            reply = fixResult.rootCauseSummary,
            updatedFiles = fixResult.updatedFiles,
            deletedFiles = fixResult.deletedFiles
        )
    }

    suspend fun generateCodeForEditor(
        filePath: String,
        currentCode: String,
        instruction: String,
        language: CodeLanguage
    ): String {
        val prompt = """
You are editing file `$filePath` (${language.displayName}).
Current file content:
$currentCode

Task: $instruction

Output ONLY the updated full file source code with no markdown backticks or explanation.
""".trimIndent()

        val result = runWithFallback(primaryCodeAssistModel, fallbackCodeAssistModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (result.isBlank()) throw IllegalStateException("AI returned empty code.")
        return result.trim()
    }

    suspend fun explainCode(filePath: String, code: String): String {
        val prompt = """
Explain the structure, components, and key logic of `$filePath` concisely in 4-6 bullet points for an Android developer:

${code.take(6000)}
""".trimIndent()

        val result = runWithFallback(primaryCodeAssistModel, fallbackCodeAssistModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (result.isBlank()) throw IllegalStateException("AI returned empty explanation.")
        return result.trim()
    }
}
