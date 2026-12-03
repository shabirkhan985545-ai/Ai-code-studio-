package com.example.data

import android.util.Log
import com.example.BuildConfig
import com.example.model.AiChatMessage
import com.example.model.AiProjectMemory
import com.example.model.CodeDiagnostic
import com.example.model.CodeLanguage
import com.example.model.OneClickStage
import com.example.model.StageState
import com.example.model.StudioProject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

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
        const val PRIMARY_MODEL = "gemini-2.5-flash"
        const val FALLBACK_MODEL = "gemini-2.5-flash-lite"
        const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        const val PRIMARY_TIMEOUT_MS = 45_000L
        const val FALLBACK_TIMEOUT_MS = 45_000L
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun requireGeminiApiKey(): String {
        val key = BuildConfig.GEMINI_API_KEY.trim()
        if (key.isBlank() || key == "GEMINI_API_KEY_DEFAULT_VALUE") {
            throw IllegalStateException(
                "GEMINI_API_KEY is not configured. Add GEMINI_API_KEY in the AI Studio Secrets panel."
            )
        }
        return key
    }

    private fun strProp(desc: String): JSONObject = JSONObject().apply {
        put("type", "STRING")
        put("description", desc)
    }

    private fun arrayProp(desc: String, items: JSONObject): JSONObject = JSONObject().apply {
        put("type", "ARRAY")
        put("description", desc)
        put("items", items)
    }

    private val projectGenSchema: JSONObject by lazy {
        JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("appName", strProp("Short 1-3 word Android app name"))
                put("packageName", strProp("Valid reverse-DNS package name e.g. com.studio.myapp"))
                put("summary", strProp("Concise 1-2 sentence summary of the generated app"))
                put("primaryColorHex", strProp("Primary hex color e.g. #8B5CF6"))
                put("secondaryColorHex", strProp("Secondary hex color e.g. #3B82F6"))
                put("architectureNotes", strProp("Concise architecture, navigation, and persistence breakdown"))
                put("preservedFeatures", arrayProp("Implemented features and screens", strProp("Feature name")))
                put("keyFileRoles", arrayProp("Key files formatted as 'path: role'", strProp("File role mapping")))
                put(
                    "files",
                    arrayProp(
                        "Complete Android project source and Gradle files",
                        JSONObject().apply {
                            put("type", "OBJECT")
                            put("properties", JSONObject().apply {
                                put("relativePath", strProp("Path relative to project root"))
                                put("content", strProp("Full valid file content"))
                            })
                            put("required", JSONArray().put("relativePath").put("content"))
                        }
                    )
                )
            })
            put(
                "required",
                JSONArray().put("appName").put("packageName").put("summary").put("files")
            )
        }
    }

    private val chatEditSchema: JSONObject by lazy {
        JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("reply", strProp("Clear explanation of code changes made"))
                put("updatedArchitectureSummary", strProp("Updated architecture summary preserving existing features"))
                put("addedFeatures", arrayProp("New features added", strProp("Feature summary")))
                put("updatedFileRoles", arrayProp("Updated file roles formatted as 'path: role'", strProp("File role")))
                put(
                    "fileChanges",
                    arrayProp(
                        "Files created, updated, or deleted",
                        JSONObject().apply {
                            put("type", "OBJECT")
                            put("properties", JSONObject().apply {
                                put("relativePath", strProp("Relative file path inside project"))
                                put("action", JSONObject().apply {
                                    put("type", "STRING")
                                    put("enum", JSONArray().put("UPSERT").put("DELETE"))
                                })
                                put("content", strProp("Full updated file content when action is UPSERT"))
                            })
                            put("required", JSONArray().put("relativePath").put("action").put("content"))
                        }
                    )
                )
            })
            put("required", JSONArray().put("reply").put("fileChanges"))
        }
    }

    private val bugFixSchema: JSONObject by lazy {
        JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("rootCauseSummary", strProp("Diagnosis of the compilation/Gradle/syntax errors found"))
                put("suspectedFiles", arrayProp("Paths of problematic files", strProp("Relative file path")))
                put(
                    "fileChanges",
                    arrayProp(
                        "Corrected full file contents to fix build errors",
                        JSONObject().apply {
                            put("type", "OBJECT")
                            put("properties", JSONObject().apply {
                                put("relativePath", strProp("Relative file path"))
                                put("action", JSONObject().apply {
                                    put("type", "STRING")
                                    put("enum", JSONArray().put("UPSERT").put("DELETE"))
                                })
                                put("content", strProp("Complete fixed file content when action is UPSERT"))
                            })
                            put("required", JSONArray().put("relativePath").put("action").put("content"))
                        }
                    )
                )
            })
            put("required", JSONArray().put("rootCauseSummary").put("fileChanges"))
        }
    }

    private suspend fun callGemini(
        model: String,
        systemPrompt: String?,
        contents: JSONArray,
        responseSchema: JSONObject?,
        maxTokens: Int = 8192
    ): String = withContext(Dispatchers.IO) {
        val apiKey = requireGeminiApiKey()
        val payload = JSONObject().apply {
            if (!systemPrompt.isNullOrBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                )
            }
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", maxTokens)
                if (responseSchema != null) {
                    put("responseMimeType", "application/json")
                    put("responseSchema", responseSchema)
                }
            })
        }

        val req = Request.Builder()
            .url("$BASE_URL/$model:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val msg = runCatching {
                    JSONObject(raw).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                throw GeminiHttpException(resp.code, msg.ifBlank { "Gemini API error (${resp.code})" })
            }
            val json = JSONObject(raw)
            val candidates = json.optJSONArray("candidates") ?: throw IllegalStateException("No candidates returned")
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("Empty candidate content")
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                sb.append(parts.optJSONObject(i)?.optString("text").orEmpty())
            }
            sb.toString()
        }
    }

    private class GeminiHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

    private suspend fun runWithFallback(
        systemPrompt: String?,
        contents: JSONArray,
        responseSchema: JSONObject?,
        maxTokens: Int = 8192
    ): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                callGemini(PRIMARY_MODEL, systemPrompt, contents, responseSchema, maxTokens)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GeminiHttpException) {
            if (e.statusCode in listOf(400, 401, 403)) throw e
            Log.w(TAG, "Primary model HTTP ${e.statusCode}; falling back to $FALLBACK_MODEL", e)
        } catch (e: Exception) {
            if (e.message?.contains("GEMINI_API_KEY") == true) throw e
            Log.w(TAG, "Primary model failed; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            callGemini(FALLBACK_MODEL, systemPrompt, contents, responseSchema, maxTokens)
        }
    }

    private fun singleUserContent(text: String): JSONArray =
        JSONArray().put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", text)))
            }
        )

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
- Include navigation, rich interactive UI screens, domain data models, local persistence structure, and error handling.
- Ensure AndroidManifest.xml, app/build.gradle.kts, build.gradle.kts, settings.gradle.kts, gradle.properties, strings.xml, colors.xml, themes.xml, and MainActivity.${language.ext} are complete and valid.
- Include at least one unit test file under app/src/test/java/... verifying core logic.
- Populate preservedFeatures and keyFileRoles accurately for AI Project Memory.
""".trimIndent()
        onStageUpdate(OneClickStage.UNDERSTANDING_PROMPT, StageState.COMPLETED, "Requirements extracted (${language.displayName})")
        onStageUpdate(OneClickStage.PLANNING_ARCHITECTURE, StageState.ACTIVE, "Designing architecture, navigation & dependencies...")
        onStageUpdate(OneClickStage.PLANNING_ARCHITECTURE, StageState.COMPLETED, "Architecture & dependencies planned")
        onStageUpdate(OneClickStage.DESIGNING_UI, StageState.ACTIVE, "Designing screens, palette & Compose/XML UI...")

        val sysPrompt = "You are a senior Android architect inside AI Code Studio. " +
            "Generate clean, compilable, production-grade Android projects using Kotlin (Jetpack Compose Material 3) or Java (AndroidX Material + XML layouts) as requested. " +
            "Do NOT include Firebase or Firestore dependencies unless explicitly requested. " +
            "Never wrap JSON field values in markdown code fences."

        onStageUpdate(OneClickStage.DESIGNING_UI, StageState.COMPLETED, "UI hierarchy & theme designed")
        onStageUpdate(OneClickStage.GENERATING_SOURCE_CODE, StageState.ACTIVE, "Generating ${language.displayName} source code via Gemini...")

        val jsonString = runWithFallback(
            systemPrompt = sysPrompt,
            contents = singleUserContent(promptText),
            responseSchema = projectGenSchema,
            maxTokens = 8192
        )

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI model returned an empty project response.")
        }
        onStageUpdate(OneClickStage.GENERATING_SOURCE_CODE, StageState.COMPLETED, "Source code generated")

        val root = JSONObject(jsonString)
        val appName = root.optString("appName", "StudioApp").trim().ifBlank { "StudioApp" }.take(40)
        val pkg = LocalStudioRepository.sanitizePackageName(
            root.optString("packageName", "com.studio.generatedapp")
        )
        val summary = root.optString("summary", userPrompt.take(200))
        val primaryHex = LocalStudioRepository.normalizeHex(root.optString("primaryColorHex"), "#8B5CF6")
        val secondaryHex = LocalStudioRepository.normalizeHex(root.optString("secondaryColorHex"), "#3B82F6")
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
                    appendLine("Preserved Features: ${memory.preservedFeatures.joinToString(" | ")}")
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

        val contents = JSONArray()
        chatHistory.takeLast(8).forEach { msg ->
            contents.put(
                JSONObject().apply {
                    put("role", if (msg.role == "USER") "user" else "model")
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text.take(2000))))
                }
            )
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
        contents.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }
        )

        val sysPrompt = "You are the AI coding assistant in AI Code Studio. " +
            "Always return complete updated file contents in fileChanges so the IDE writes them directly to disk. " +
            "Never truncate files with placeholders."

        val jsonString = runWithFallback(
            systemPrompt = sysPrompt,
            contents = contents,
            responseSchema = chatEditSchema,
            maxTokens = 8192
        )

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

        val sysPrompt = "You are the AI Auto Bug Fix engine inside AI Code Studio. " +
            "Identify exact failing files and output complete corrected file contents in fileChanges so the project builds cleanly."

        val jsonString = runWithFallback(
            systemPrompt = sysPrompt,
            contents = singleUserContent(prompt),
            responseSchema = bugFixSchema,
            maxTokens = 8192
        )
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

        val result = runWithFallback(
            systemPrompt = null,
            contents = singleUserContent(prompt),
            responseSchema = null,
            maxTokens = 4096
        )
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

        val result = runWithFallback(
            systemPrompt = null,
            contents = singleUserContent(prompt),
            responseSchema = null,
            maxTokens = 8192
        )
        if (result.isBlank()) throw IllegalStateException("AI returned empty code.")
        return result.trim()
    }

    suspend fun explainCode(filePath: String, code: String): String {
        val prompt = """
Explain the structure, components, and key logic of `$filePath` concisely in 4-6 bullet points for an Android developer:

${code.take(6000)}
""".trimIndent()

        val result = runWithFallback(
            systemPrompt = null,
            contents = singleUserContent(prompt),
            responseSchema = null,
            maxTokens = 4096
        )
        if (result.isBlank()) throw IllegalStateException("AI returned empty explanation.")
        return result.trim()
    }
}
