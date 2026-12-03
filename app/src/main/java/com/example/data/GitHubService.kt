package com.example.data

import android.content.Context
import android.util.Base64
import com.example.model.BuildTargetType
import com.example.model.GitHubArtifact
import com.example.model.GitHubCommitSummary
import com.example.model.GitHubRepo
import com.example.model.GitHubUser
import com.example.model.GitHubWorkflowErrorDetail
import com.example.model.GitHubWorkflowRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

data class GitHubPushOutcome(
    val commitSha: String,
    val commitUrl: String,
    val pushedFileCount: Int,
    val branch: String
)

data class GitHubSigningSecretStatus(
    val presentSecrets: List<String>,
    val missingSecrets: List<String>,
    val accessGranted: Boolean
) {
    val allConfigured: Boolean
        get() = accessGranted && missingSecrets.isEmpty()
}

data class ExtractedGitHubArtifacts(
    val apkFile: File?,
    val aabFile: File?
)

class GitHubService(
    private val context: Context,
    private val buildRunner: GradleBuildRunner
) {
    companion object {
        private const val API_BASE = "https://api.github.com"
        private const val PREFS_NAME = "studio_github_vault"
        private const val KEY_GITHUB_TOKEN = "github_pat_token"
        const val WORKFLOW_FILE = "android-build.yml"
        val REQUIRED_RELEASE_SECRETS = listOf(
            "ANDROID_KEYSTORE_BASE64",
            "ANDROID_KEYSTORE_PASSWORD",
            "ANDROID_KEY_ALIAS",
            "ANDROID_KEY_PASSWORD"
        )
    }

    private val vaultPrefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    fun saveToken(token: String) {
        val clean = token.trim()
        require(clean.isNotBlank()) { "GitHub token cannot be blank." }
        vaultPrefs.edit().putString(KEY_GITHUB_TOKEN, clean).apply()
    }

    fun getToken(): String? = vaultPrefs.getString(KEY_GITHUB_TOKEN, null)?.takeIf { it.isNotBlank() }

    fun hasToken(): Boolean = !getToken().isNullOrBlank()

    fun clearToken() {
        vaultPrefs.edit().remove(KEY_GITHUB_TOKEN).apply()
    }

    private fun requestBuilder(url: String, token: String): Request.Builder =
        Request.Builder()
            .url(url)
            .addHeader("Accept", "application/vnd.github+json")
            .addHeader("X-GitHub-Api-Version", "2022-11-28")
            .addHeader("Authorization", "Bearer $token")
            .addHeader("User-Agent", "AI-Code-Studio-Android")

    private fun parseGitHubError(code: Int, rawBody: String): String {
        val msg = runCatching { JSONObject(rawBody).optString("message") }.getOrDefault("")
        return when {
            code == 401 -> "GitHub token rejected (401). Check that your Personal Access Token is valid."
            code == 403 && msg.contains("rate limit", ignoreCase = true) ->
                "GitHub API rate limit reached. Try again shortly."
            code == 403 -> "GitHub permission denied (403): ${msg.ifBlank { "Ensure repo & workflow scopes are enabled." }}"
            msg.isNotBlank() -> "GitHub API ($code): $msg"
            else -> "GitHub API error ($code)"
        }
    }

    suspend fun verifyTokenAndFetchUser(token: String): Result<GitHubUser> = withContext(Dispatchers.IO) {
        runCatching {
            val req = requestBuilder("$API_BASE/user", token.trim()).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, body))
                }
                val json = JSONObject(body)
                GitHubUser(
                    login = json.getString("login"),
                    name = json.optString("name").ifBlank { json.getString("login") },
                    avatarUrl = json.optString("avatar_url"),
                    htmlUrl = json.optString("html_url")
                )
            }
        }
    }

    suspend fun listRepositories(token: String): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = requestBuilder("$API_BASE/user/repos?sort=updated&per_page=50&affiliation=owner", token)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseGitHubError(resp.code, body))
                val arr = JSONArray(body)
                (0 until arr.length()).map { i -> parseRepo(arr.getJSONObject(i)) }
            }
        }
    }

    suspend fun createOrGetRepository(
        token: String,
        ownerHint: String,
        repoName: String = "ai-code-studio",
        description: String = "Android app project generated with AI Code Studio",
        isPrivate: Boolean = true
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = repoName.trim()
                .replace(Regex("[^a-zA-Z0-9._-]"), "-")
                .trim('-')
                .ifBlank { "ai-code-studio" }
            val payload = JSONObject().apply {
                put("name", cleanName)
                put("description", description.take(250))
                put("private", isPrivate)
                put("auto_init", true)
            }
            val req = requestBuilder("$API_BASE/user/repos", token)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    return@runCatching parseRepo(JSONObject(body))
                }
                if (resp.code == 422 && ownerHint.isNotBlank()) {
                    // Repository may already exist for this user; fetch it directly
                    val getReq = requestBuilder("$API_BASE/repos/$ownerHint/$cleanName", token).get().build()
                    client.newCall(getReq).execute().use { existingResp ->
                        val existingBody = existingResp.body?.string().orEmpty()
                        if (existingResp.isSuccessful) {
                            return@runCatching parseRepo(JSONObject(existingBody))
                        }
                    }
                }
                throw IllegalStateException(parseGitHubError(resp.code, body))
            }
        }
    }

    private fun parseRepo(json: JSONObject): GitHubRepo {
        val ownerObj = json.optJSONObject("owner")
        return GitHubRepo(
            id = json.optLong("id"),
            name = json.optString("name"),
            fullName = json.optString("full_name"),
            ownerLogin = ownerObj?.optString("login").orEmpty(),
            htmlUrl = json.optString("html_url"),
            defaultBranch = json.optString("default_branch").ifBlank { "main" },
            isPrivate = json.optBoolean("private", true),
            description = json.optString("description")
        )
    }

    suspend fun pushProjectFiles(
        token: String,
        owner: String,
        repo: String,
        branch: String = "main",
        commitMessage: String,
        files: Map<String, String>
    ): Result<GitHubPushOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            require(files.isNotEmpty()) { "Project contains no files to push." }
            val safeBranch = branch.trim().ifBlank { "main" }

            // 1. Resolve current branch HEAD commit SHA, bootstrapping an empty repo if needed
            var headCommitSha = getBranchHeadSha(token, owner, repo, safeBranch)
            if (headCommitSha == null) {
                bootstrapEmptyRepo(token, owner, repo, safeBranch, files["README.md"])
                delay(700L)
                headCommitSha = getBranchHeadSha(token, owner, repo, safeBranch)
                    ?: throw IllegalStateException("Repository '$owner/$repo' branch '$safeBranch' could not be initialized.")
            }

            // 2. Create Git blobs for every workspace file
            val treeEntries = JSONArray()
            var pushedCount = 0
            files.toSortedMap().forEach { (rawPath, content) ->
                val cleanPath = rawPath.trim().trimStart('/')
                if (cleanPath.isBlank() || cleanPath.startsWith(".git/") || cleanPath.contains("..")) return@forEach
                val encoded = Base64.encodeToString(content.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                val blobBody = JSONObject().apply {
                    put("content", encoded)
                    put("encoding", "base64")
                }
                val blobReq = requestBuilder("$API_BASE/repos/$owner/$repo/git/blobs", token)
                    .post(blobBody.toString().toRequestBody(jsonMediaType))
                    .build()
                val blobSha = client.newCall(blobReq).execute().use { resp ->
                    val b = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("Blob failed for $cleanPath: ${parseGitHubError(resp.code, b)}")
                    JSONObject(b).getString("sha")
                }
                val fileMode = if (cleanPath == "gradlew" || cleanPath.endsWith(".sh")) "100755" else "100644"
                treeEntries.put(
                    JSONObject().apply {
                        put("path", cleanPath)
                        put("mode", fileMode)
                        put("type", "blob")
                        put("sha", blobSha)
                    }
                )
                pushedCount++
            }

            // 3. Create Git tree representing the complete project snapshot
            val treeReq = requestBuilder("$API_BASE/repos/$owner/$repo/git/trees", token)
                .post(JSONObject().apply { put("tree", treeEntries) }.toString().toRequestBody(jsonMediaType))
                .build()
            val newTreeSha = client.newCall(treeReq).execute().use { resp ->
                val b = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Tree creation failed: ${parseGitHubError(resp.code, b)}")
                JSONObject(b).getString("sha")
            }

            // 4. Create commit pointing to the tree and previous branch HEAD
            val commitPayload = JSONObject().apply {
                put("message", commitMessage.ifBlank { "Update project from AI Code Studio" })
                put("tree", newTreeSha)
                put("parents", JSONArray().put(headCommitSha))
            }
            val commitReq = requestBuilder("$API_BASE/repos/$owner/$repo/git/commits", token)
                .post(commitPayload.toString().toRequestBody(jsonMediaType))
                .build()
            val newCommitJson = client.newCall(commitReq).execute().use { resp ->
                val b = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Commit creation failed: ${parseGitHubError(resp.code, b)}")
                JSONObject(b)
            }
            val newCommitSha = newCommitJson.getString("sha")
            val commitHtmlUrl = newCommitJson.optString("html_url")
                .ifBlank { "https://github.com/$owner/$repo/commit/$newCommitSha" }

            // 5. Fast-forward branch ref
            val encodedBranch = URLEncoder.encode(safeBranch, "UTF-8").replace("+", "%20")
            val refPayload = JSONObject().apply {
                put("sha", newCommitSha)
                put("force", true)
            }
            val refReq = requestBuilder("$API_BASE/repos/$owner/$repo/git/refs/heads/$encodedBranch", token)
                .patch(refPayload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(refReq).execute().use { resp ->
                val b = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException("Branch update failed: ${parseGitHubError(resp.code, b)}")
            }

            GitHubPushOutcome(
                commitSha = newCommitSha,
                commitUrl = commitHtmlUrl,
                pushedFileCount = pushedCount,
                branch = safeBranch
            )
        }
    }

    private fun getBranchHeadSha(token: String, owner: String, repo: String, branch: String): String? {
        val encoded = URLEncoder.encode(branch, "UTF-8").replace("+", "%20")
        val req = requestBuilder("$API_BASE/repos/$owner/$repo/git/ref/heads/$encoded", token).get().build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val b = resp.body?.string().orEmpty()
            JSONObject(b).optJSONObject("object")?.optString("sha")?.takeIf { it.isNotBlank() }
        }
    }

    private fun bootstrapEmptyRepo(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        readmeContent: String?
    ) {
        val text = readmeContent?.takeIf { it.isNotBlank() } ?: "# $repo\n\nInitialized by AI Code Studio.\n"
        val encoded = Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val payload = JSONObject().apply {
            put("message", "Initialize repository from AI Code Studio")
            put("content", encoded)
            put("branch", branch)
        }
        val req = requestBuilder("$API_BASE/repos/$owner/$repo/contents/README.md", token)
            .put(payload.toString().toRequestBody(jsonMediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val b = resp.body?.string().orEmpty()
            if (!resp.isSuccessful && resp.code != 422) {
                throw IllegalStateException("Repo bootstrap failed: ${parseGitHubError(resp.code, b)}")
            }
        }
    }

    suspend fun fetchCommitHistory(
        token: String,
        owner: String,
        repo: String,
        branch: String = "main"
    ): Result<List<GitHubCommitSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedBranch = URLEncoder.encode(branch, "UTF-8")
            val req = requestBuilder("$API_BASE/repos/$owner/$repo/commits?sha=$encodedBranch&per_page=15", token)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (resp.code == 409) return@runCatching emptyList()
                    throw IllegalStateException(parseGitHubError(resp.code, body))
                }
                val arr = JSONArray(body)
                (0 until arr.length()).map { idx ->
                    val obj = arr.getJSONObject(idx)
                    val sha = obj.getString("sha")
                    val commitObj = obj.getJSONObject("commit")
                    val authorObj = commitObj.optJSONObject("author")
                    GitHubCommitSummary(
                        sha = sha,
                        shortSha = sha.take(7),
                        message = commitObj.optString("message").lineSequence().firstOrNull().orEmpty(),
                        authorName = authorObj?.optString("name").orEmpty(),
                        dateIso = authorObj?.optString("date").orEmpty(),
                        htmlUrl = obj.optString("html_url")
                    )
                }
            }
        }
    }

    suspend fun checkSigningSecrets(
        token: String,
        owner: String,
        repo: String
    ): GitHubSigningSecretStatus = withContext(Dispatchers.IO) {
        runCatching {
            val req = requestBuilder("$API_BASE/repos/$owner/$repo/actions/secrets", token).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@runCatching GitHubSigningSecretStatus(
                        presentSecrets = emptyList(),
                        missingSecrets = REQUIRED_RELEASE_SECRETS,
                        accessGranted = false
                    )
                }
                val body = resp.body?.string().orEmpty()
                val arr = JSONObject(body).optJSONArray("secrets") ?: JSONArray()
                val names = (0 until arr.length()).mapNotNull { i ->
                    arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }
                }.toSet()
                val present = REQUIRED_RELEASE_SECRETS.filter { it in names }
                val missing = REQUIRED_RELEASE_SECRETS.filter { it !in names }
                GitHubSigningSecretStatus(present, missing, accessGranted = true)
            }
        }.getOrElse {
            GitHubSigningSecretStatus(emptyList(), REQUIRED_RELEASE_SECRETS, accessGranted = false)
        }
    }

    suspend fun triggerWorkflowDispatch(
        token: String,
        owner: String,
        repo: String,
        workflowFile: String = WORKFLOW_FILE,
        ref: String = "main"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply { put("ref", ref) }
            val req = requestBuilder("$API_BASE/repos/$owner/$repo/actions/workflows/$workflowFile/dispatches", token)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(parseGitHubError(resp.code, body))
                }
            }
        }
    }

    suspend fun fetchWorkflowRuns(
        token: String,
        owner: String,
        repo: String,
        workflowFile: String = WORKFLOW_FILE
    ): Result<List<GitHubWorkflowRun>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = requestBuilder(
                "$API_BASE/repos/$owner/$repo/actions/workflows/$workflowFile/runs?per_page=10",
                token
            ).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (resp.code == 404) return@runCatching emptyList()
                    throw IllegalStateException(parseGitHubError(resp.code, body))
                }
                val arr = JSONObject(body).optJSONArray("workflow_runs") ?: JSONArray()
                (0 until arr.length()).map { i ->
                    val run = arr.getJSONObject(i)
                    GitHubWorkflowRun(
                        id = run.getLong("id"),
                        name = run.optString("name").ifBlank { "Android APK and AAB Build" },
                        status = run.optString("status", "unknown"),
                        conclusion = run.optString("conclusion").takeIf { it.isNotBlank() && it != "null" },
                        headSha = run.optString("head_sha"),
                        htmlUrl = run.optString("html_url"),
                        createdAtIso = run.optString("created_at"),
                        updatedAtIso = run.optString("updated_at"),
                        event = run.optString("event")
                    )
                }
            }
        }
    }

    suspend fun fetchRunFailedSteps(
        token: String,
        owner: String,
        repo: String,
        runId: Long
    ): List<GitHubWorkflowErrorDetail> = withContext(Dispatchers.IO) {
        runCatching {
            val req = requestBuilder("$API_BASE/repos/$owner/$repo/actions/runs/$runId/jobs", token).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("jobs") ?: JSONArray()
                val errors = mutableListOf<GitHubWorkflowErrorDetail>()
                for (i in 0 until arr.length()) {
                    val job = arr.getJSONObject(i)
                    val jobName = job.optString("name", "build")
                    val jobConc = job.optString("conclusion")
                    val steps = job.optJSONArray("steps") ?: JSONArray()
                    var addedStep = false
                    for (j in 0 until steps.length()) {
                        val step = steps.getJSONObject(j)
                        val stepConc = step.optString("conclusion")
                        if (stepConc in listOf("failure", "cancelled", "timed_out")) {
                            errors.add(
                                GitHubWorkflowErrorDetail(
                                    jobName = jobName,
                                    stepName = step.optString("name", "Unknown step"),
                                    conclusion = stepConc
                                )
                            )
                            addedStep = true
                        }
                    }
                    if (!addedStep && jobConc in listOf("failure", "cancelled", "timed_out")) {
                        errors.add(GitHubWorkflowErrorDetail(jobName, "Job failed", jobConc))
                    }
                }
                errors
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchRunArtifacts(
        token: String,
        owner: String,
        repo: String,
        runId: Long
    ): Result<List<GitHubArtifact>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = requestBuilder("$API_BASE/repos/$owner/$repo/actions/runs/$runId/artifacts", token).get().build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw IllegalStateException(parseGitHubError(resp.code, body))
                val arr = JSONObject(body).optJSONArray("artifacts") ?: JSONArray()
                (0 until arr.length()).map { i ->
                    val art = arr.getJSONObject(i)
                    GitHubArtifact(
                        id = art.getLong("id"),
                        name = art.optString("name", "AI-Code-Studio-Android-Builds"),
                        sizeInBytes = art.optLong("size_in_bytes"),
                        expired = art.optBoolean("expired", false),
                        archiveDownloadUrl = art.optString("archive_download_url"),
                        createdAtIso = art.optString("created_at")
                    )
                }
            }
        }
    }

    suspend fun downloadAndExtractArtifact(
        token: String,
        artifact: GitHubArtifact
    ): Result<ExtractedGitHubArtifacts> = withContext(Dispatchers.IO) {
        runCatching {
            require(!artifact.expired) { "GitHub artifact '${artifact.name}' has expired." }
            val targetDir = File(context.filesDir, "builds/github_${artifact.id}").apply {
                mkdirs()
            }
            val zipFile = File(targetDir, "${artifact.name}.zip")

            val req = requestBuilder(artifact.archiveDownloadUrl, token).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Artifact download failed (${resp.code})")
                }
                resp.body?.byteStream()?.use { input ->
                    FileOutputStream(zipFile).use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Empty artifact ZIP stream from GitHub")
            }

            var extractedApk: File? = null
            var extractedAab: File? = null
            val rootCanonical = targetDir.canonicalPath

            ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val cleanName = entry.name.trimStart('/')
                    if (!entry.isDirectory && cleanName.isNotBlank() && !cleanName.contains("..")) {
                        val dest = File(targetDir, cleanName.substringAfterLast('/'))
                        if (dest.canonicalPath.startsWith("$rootCanonical${File.separator}")) {
                            FileOutputStream(dest).use { fos -> zis.copyTo(fos) }
                            when {
                                dest.extension.equals("apk", ignoreCase = true) -> {
                                    if (buildRunner.verifyRealAndroidArtifact(dest, BuildTargetType.DEBUG_APK)) {
                                        // Prefer release APK if both debug & release exist
                                        if (extractedApk == null || dest.name.contains("release", ignoreCase = true)) {
                                            extractedApk = dest
                                        }
                                    }
                                }
                                dest.extension.equals("aab", ignoreCase = true) -> {
                                    if (buildRunner.verifyRealAndroidArtifact(dest, BuildTargetType.RELEASE_AAB)) {
                                        extractedAab = dest
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            if (extractedApk == null && extractedAab == null) {
                throw IllegalStateException("Downloaded ZIP contained no valid .apk or .aab Android binary.")
            }
            ExtractedGitHubArtifacts(apkFile = extractedApk, aabFile = extractedAab)
        }
    }

    suspend fun downloadRepositorySourceZip(
        token: String,
        owner: String,
        repo: String,
        branch: String = "main"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeBranch = branch.trim().ifBlank { "main" }
            val encodedBranch = URLEncoder.encode(safeBranch, "UTF-8")
            val req = requestBuilder("$API_BASE/repos/$owner/$repo/zipball/$encodedBranch", token)
                .get()
                .build()
            val buildsRoot = File(context.filesDir, "builds/github_src").apply { mkdirs() }
            val safeRepo = repo.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dest = File(buildsRoot, "${safeRepo}-${safeBranch}-source.zip")
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Source ZIP download failed (${resp.code})")
                }
                resp.body?.byteStream()?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("Empty repository source ZIP stream")
            }
            dest
        }
    }
}
