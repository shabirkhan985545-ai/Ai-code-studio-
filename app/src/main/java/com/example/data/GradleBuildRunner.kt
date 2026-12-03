package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.model.BuildLogEntry
import com.example.model.BuildStatus
import com.example.model.BuildTargetType
import com.example.model.DiagnosticSeverity
import com.example.model.LogLevel
import com.example.model.StudioProject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

data class BuildExecutionOutcome(
    val status: BuildStatus,
    val summary: String,
    val artifactFile: File? = null,
    val durationMs: Long = 0L
)

class GradleBuildRunner(
    private val context: Context,
    private val fileManager: ProjectFileManager,
    private val signingManager: SigningManager
) {
    private val buildsDir: File
        get() = File(context.filesDir, "builds").apply { mkdirs() }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var activeJobId: String? = null

    @Volatile
    private var activeWorkerBaseUrl: String? = null

    private fun nowStamp(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    suspend fun runBuildPipeline(
        project: StudioProject,
        targetType: BuildTargetType,
        workerUrl: String,
        workerToken: String,
        onLog: (BuildLogEntry) -> Unit
    ): BuildExecutionOutcome = withContext(Dispatchers.IO) {
        val startedAt = System.currentTimeMillis()
        fun log(level: LogLevel, msg: String) {
            onLog(BuildLogEntry(nowStamp(), level, msg))
        }

        log(LogLevel.TASK, "> Task :validateProjectStructure")
        log(LogLevel.INFO, "Target: ${targetType.displayName} (gradle ${targetType.gradleTask})")
        log(LogLevel.INFO, "ApplicationId: ${project.packageName} | v${project.versionName} (${project.versionCode})")

        val diagnostics = fileManager.analyzeProjectFiles(project.id)
        val errors = diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }
        val warnings = diagnostics.filter { it.severity == DiagnosticSeverity.WARNING }

        warnings.forEach { warn ->
            log(LogLevel.WARN, "w: ${warn.relativePath}:${warn.line} - ${warn.message}")
        }
        if (errors.isNotEmpty()) {
            errors.forEach { err ->
                log(LogLevel.ERROR, "e: ${err.relativePath}:${err.line} - ${err.message}")
            }
            val elapsed = System.currentTimeMillis() - startedAt
            log(LogLevel.ERROR, "PRE-FLIGHT FAILED with ${errors.size} error(s) in ${elapsed}ms.")
            return@withContext BuildExecutionOutcome(
                status = BuildStatus.FAILED,
                summary = "Pre-flight validation failed with ${errors.size} error(s).",
                durationMs = elapsed
            )
        }

        log(LogLevel.SUCCESS, "Pre-flight static checks passed (${fileManager.countFiles(project.id)} files verified).")

        val requiresSigning = targetType == BuildTargetType.SIGNED_APK || targetType == BuildTargetType.RELEASE_AAB
        if (requiresSigning && !signingManager.hasActiveKeystore()) {
            log(LogLevel.ERROR, "Release signing requires a configured keystore in Signing Manager.")
            return@withContext BuildExecutionOutcome(
                status = BuildStatus.FAILED,
                summary = "Missing signing keystore for ${targetType.displayName}.",
                durationMs = System.currentTimeMillis() - startedAt
            )
        }

        log(LogLevel.TASK, "> Task :packageSourceArchive")
        val sourceZip = fileManager.exportProjectToZipFile(project.id, "${project.id}_source")
        log(LogLevel.INFO, "Archived real Gradle project (${sourceZip.length()} bytes): ${sourceZip.name}")

        val cleanUrl = workerUrl.trim().removeSuffix("/")
        if (cleanUrl.isBlank()) {
            val elapsed = System.currentTimeMillis() - startedAt
            log(LogLevel.WARN, "No Remote Gradle Build Worker URL configured.")
            log(
                LogLevel.INFO,
                "Configure your Android SDK + Gradle Build Worker URL in Profile -> Build Runner Settings, " +
                    "or export the project ZIP to compile with `./gradlew ${targetType.gradleTask}`."
            )
            return@withContext BuildExecutionOutcome(
                status = BuildStatus.NEEDS_WORKER,
                summary = "Pre-flight passed & ZIP ready. Configure Remote Gradle Build Worker URL to compile real ${targetType.extension.uppercase()}.",
                durationMs = elapsed
            )
        }

        activeWorkerBaseUrl = cleanUrl
        return@withContext try {
            log(LogLevel.TASK, "> Task :dispatchToGradleWorker ($cleanUrl)")
            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "projectZip",
                    sourceZip.name,
                    sourceZip.asRequestBody("application/zip".toMediaType())
                )
                .addFormDataPart("gradleTask", targetType.gradleTask)
                .addFormDataPart("applicationId", project.packageName)
                .addFormDataPart("appName", project.name)
                .addFormDataPart("versionCode", project.versionCode.toString())
                .addFormDataPart("versionName", project.versionName)

            if (requiresSigning) {
                val ksB64 = signingManager.exportKeystoreBase64ForWorker()
                val storePass = signingManager.getSavedStorePasswordOrNull()
                val keyPass = signingManager.getSavedKeyPasswordOrNull()
                val alias = signingManager.getSavedAlias()
                if (!ksB64.isNullOrBlank() && !storePass.isNullOrBlank() && !keyPass.isNullOrBlank()) {
                    // Passed securely over request body, never logged
                    multipart.addFormDataPart("signingKeystoreBase64", ksB64)
                    multipart.addFormDataPart("signingAlias", alias)
                    multipart.addFormDataPart("signingStorePassword", storePass)
                    multipart.addFormDataPart("signingKeyPassword", keyPass)
                }
            }

            val reqBuilder = Request.Builder()
                .url("$cleanUrl/api/v1/builds")
                .post(multipart.build())
            if (workerToken.isNotBlank()) {
                reqBuilder.addHeader("Authorization", "Bearer $workerToken")
            }

            val submitResp = client.newCall(reqBuilder.build()).execute()
            if (!submitResp.isSuccessful) {
                val errBody = submitResp.body?.string().orEmpty().take(300)
                throw IllegalStateException("Worker rejected build (${submitResp.code}): $errBody")
            }

            val submitJson = JSONObject(submitResp.body?.string().orEmpty())
            val jobId = submitJson.getString("jobId")
            activeJobId = jobId
            log(LogLevel.INFO, "Build job queued on worker: $jobId")

            var printedLines = 0
            var finalStatus = "RUNNING"
            var downloadUrl = ""

            while (finalStatus in listOf("QUEUED", "RUNNING", "BUILDING")) {
                delay(1500L)
                val pollReq = Request.Builder().url("$cleanUrl/api/v1/builds/$jobId").apply {
                    if (workerToken.isNotBlank()) addHeader("Authorization", "Bearer $workerToken")
                }.get().build()

                val pollResp = client.newCall(pollReq).execute()
                if (!pollResp.isSuccessful) {
                    throw IllegalStateException("Failed polling build job (${pollResp.code})")
                }
                val pollJson = JSONObject(pollResp.body?.string().orEmpty())
                finalStatus = pollJson.optString("status", "FAILED")
                downloadUrl = pollJson.optString("artifactUrl", "$cleanUrl/api/v1/builds/$jobId/artifact")
                val logsArr = pollJson.optJSONArray("logs")
                if (logsArr != null) {
                    for (i in printedLines until logsArr.length()) {
                        val line = logsArr.optString(i)
                        val lvl = when {
                            line.startsWith("> Task") -> LogLevel.TASK
                            line.contains("error:", ignoreCase = true) || line.contains("FAILURE") -> LogLevel.ERROR
                            line.contains("warning:", ignoreCase = true) -> LogLevel.WARN
                            else -> LogLevel.INFO
                        }
                        log(lvl, line)
                    }
                    printedLines = logsArr.length()
                }
            }

            if (finalStatus != "SUCCESS") {
                val elapsed = System.currentTimeMillis() - startedAt
                log(LogLevel.ERROR, "Gradle build finished with status: $finalStatus")
                return@withContext BuildExecutionOutcome(
                    status = if (finalStatus == "CANCELLED") BuildStatus.CANCELLED else BuildStatus.FAILED,
                    summary = "Remote Gradle build $finalStatus.",
                    durationMs = elapsed
                )
            }

            log(LogLevel.TASK, "> Task :downloadAndVerifyArtifact")
            val artifactReq = Request.Builder().url(downloadUrl).apply {
                if (workerToken.isNotBlank()) addHeader("Authorization", "Bearer $workerToken")
            }.get().build()
            val artifactResp = client.newCall(artifactReq).execute()
            if (!artifactResp.isSuccessful) {
                throw IllegalStateException("Failed downloading artifact (${artifactResp.code})")
            }

            val safeFileBase = project.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val outFile = File(buildsDir, "${safeFileBase}-${targetType.name.lowercase()}.${targetType.extension}")
            artifactResp.body?.byteStream()?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Empty artifact stream")

            val verified = verifyRealAndroidArtifact(outFile, targetType)
            if (!verified) {
                outFile.delete()
                throw IllegalStateException("Downloaded file failed binary APK/AAB archive verification.")
            }

            val elapsed = System.currentTimeMillis() - startedAt
            log(LogLevel.SUCCESS, "BUILD SUCCESSFUL in ${elapsed / 1000.0}s -> ${outFile.name} (${outFile.length()} bytes)")
            BuildExecutionOutcome(
                status = BuildStatus.SUCCESS,
                summary = "Compiled & verified ${outFile.name} (${outFile.length() / 1024} KB)",
                artifactFile = outFile,
                durationMs = elapsed
            )
        } catch (e: CancellationException) {
            cancelActiveBuild()
            throw e
        } catch (e: Exception) {
            val elapsed = System.currentTimeMillis() - startedAt
            log(LogLevel.ERROR, "Build error: ${e.message ?: "Network/worker failure"}")
            BuildExecutionOutcome(
                status = BuildStatus.FAILED,
                summary = e.message ?: "Build failed",
                durationMs = elapsed
            )
        } finally {
            activeJobId = null
        }
    }

    suspend fun cancelActiveBuild() = withContext(Dispatchers.IO) {
        val jobId = activeJobId ?: return@withContext
        val baseUrl = activeWorkerBaseUrl ?: return@withContext
        runCatching {
            val req = Request.Builder().url("$baseUrl/api/v1/builds/$jobId").delete().build()
            client.newCall(req).execute().close()
        }
    }

    fun verifyRealAndroidArtifact(file: File, targetType: BuildTargetType): Boolean {
        if (!file.exists() || file.length() < 1024L) return false
        return try {
            ZipFile(file).use { zip ->
                if (targetType == BuildTargetType.RELEASE_AAB || file.extension.equals("aab", ignoreCase = true)) {
                    zip.getEntry("BundleConfig.pb") != null ||
                        zip.getEntry("base/manifest/AndroidManifest.xml") != null
                } else {
                    zip.getEntry("AndroidManifest.xml") != null &&
                        (zip.getEntry("classes.dex") != null || zip.entries().asSequence().any { it.name.endsWith(".dex") })
                }
            }
        } catch (_: Exception) {
            false
        }
    }

    fun stageAndVerifyLocalApk(sourceUri: Uri, targetName: String): Result<File> {
        return try {
            val safeName = targetName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dest = File(buildsDir, "${safeName}_imported.apk")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return Result.failure(IllegalStateException("Unable to read selected APK"))

            if (!verifyRealAndroidArtifact(dest, BuildTargetType.DEBUG_APK)) {
                dest.delete()
                return Result.failure(IllegalArgumentException("File is not a valid Android APK (missing AndroidManifest.xml or classes.dex)."))
            }
            Result.success(dest)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun launchPackageInstaller(apkFile: File): Result<String> {
        if (!apkFile.exists()) {
            return Result.failure(IllegalStateException("APK file not found on disk."))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return Result.success("PERMISSION_REQUIRED")
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return Result.success("INSTALLER_LAUNCHED")
    }

    fun shareArtifact(file: File) {
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val mime = when (file.extension.lowercase()) {
            "apk" -> "application/vnd.android.package-archive"
            "zip" -> "application/zip"
            else -> "application/octet-stream"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
