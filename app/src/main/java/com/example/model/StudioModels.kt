package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CodeLanguage(val displayName: String, val ext: String) {
    KOTLIN("Kotlin", "kt"),
    JAVA("Java", "java");

    companion object {
        fun fromRaw(raw: String?): CodeLanguage =
            entries.firstOrNull { it.name == raw } ?: KOTLIN
    }
}

enum class BuildTargetType(val displayName: String, val gradleTask: String, val extension: String) {
    DEBUG_APK("Debug APK", "assembleDebug", "apk"),
    RELEASE_APK("Release APK", "assembleRelease", "apk"),
    SIGNED_APK("Signed Release APK", "assembleRelease", "apk"),
    RELEASE_AAB("Release App Bundle (.aab)", "bundleRelease", "aab");

    companion object {
        fun fromRaw(raw: String?): BuildTargetType =
            entries.firstOrNull { it.name == raw } ?: DEBUG_APK
    }
}

enum class BuildStatus(val label: String) {
    IDLE("Idle"),
    VALIDATED("Pre-flight Passed"),
    BUILDING("Building"),
    SUCCESS("Build Succeeded"),
    FAILED("Build Failed"),
    CANCELLED("Cancelled"),
    NEEDS_WORKER("Worker Setup Needed");

    companion object {
        fun fromRaw(raw: String?): BuildStatus =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}

enum class ChatRole {
    USER,
    MODEL;

    companion object {
        fun fromRaw(raw: String?): ChatRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Developer",
    val email: String? = null,
    val photoUrl: String? = null,
    val preferredLanguage: String = CodeLanguage.KOTLIN.name,
    val buildWorkerUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudioProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val packageName: String = "com.studio.myapp",
    val description: String = "",
    val language: String = CodeLanguage.KOTLIN.name,
    val templateId: String = "custom",
    val minSdk: Long = 24L,
    val targetSdk: Long = 35L,
    val versionCode: Long = 1L,
    val versionName: String = "1.0.0",
    val primaryColorHex: String = "#8B5CF6",
    val secondaryColorHex: String = "#3B82F6",
    val splashEnabled: Boolean = true,
    val fileCount: Long = 0L,
    val lastBuildStatus: String = BuildStatus.IDLE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectFileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val relativePath: String = "",
    val content: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val role: String = ChatRole.USER.name,
    val text: String = "",
    val modifiedFiles: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BuildRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val targetType: String = BuildTargetType.DEBUG_APK.name,
    val status: String = BuildStatus.IDLE.name,
    val durationMs: Long = 0L,
    val summary: String = "",
    val artifactPath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SigningConfigMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val alias: String = "release",
    val keystoreType: String = "PKCS12",
    val subjectDn: String = "CN=Developer, O=AI Code Studio, C=US",
    val hasLocalKeystore: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class ProjectFileNode(
    val relativePath: String,
    val name: String,
    val directory: Boolean,
    val sizeBytes: Long,
    val depth: Int
)

enum class DiagnosticSeverity {
    ERROR,
    WARNING,
    INFO
}

data class CodeDiagnostic(
    val relativePath: String,
    val line: Int,
    val severity: DiagnosticSeverity,
    val message: String
)

data class AppTemplate(
    val id: String,
    val name: String,
    val category: String,
    val tagline: String,
    val defaultPackage: String,
    val primaryColorHex: String,
    val secondaryColorHex: String
)

enum class PreviewDeviceSize(val label: String, val widthDp: Int, val heightDp: Int) {
    COMPACT_PHONE("Phone (360dp)", 340, 620),
    STANDARD_PHONE("Pro Phone (412dp)", 380, 680),
    FOLDABLE("Foldable (560dp)", 480, 620),
    TABLET("Tablet (720dp)", 580, 720)
}

data class ParsedPreviewUi(
    val appTitle: String,
    val packageName: String,
    val primaryColorHex: String,
    val secondaryColorHex: String,
    val screenTitle: String,
    val subtitle: String,
    val navTabs: List<String>,
    val cards: List<PreviewCardItem>,
    val actions: List<String>,
    val hasFab: Boolean,
    val hasSearchBar: Boolean,
    val splashEnabled: Boolean,
    val languageLabel: String
)

data class PreviewCardItem(
    val title: String,
    val subtitle: String,
    val badge: String = ""
)

data class BuildLogEntry(
    val timestamp: String,
    val level: LogLevel,
    val message: String
)

enum class LogLevel {
    INFO,
    TASK,
    WARN,
    ERROR,
    SUCCESS
}

enum class VersionSourceKind(val displayName: String) {
    MANUAL("Manual Snapshot"),
    AI_CREATE("AI One-Click Build"),
    AI_EDIT("AI Chat Modification"),
    PRE_FIX("Pre-AI Fix Backup"),
    RESTORE("Pre-Restore Backup"),
    TEMPLATE("Template Baseline"),
    IMPORT("ZIP Import");

    companion object {
        fun fromRaw(raw: String?): VersionSourceKind =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class ProjectVersionMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val versionNumber: Long = 1L,
    val label: String = "Snapshot",
    val sourceKind: String = VersionSourceKind.MANUAL.name,
    val fileCount: Long = 0L,
    val sizeBytes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiProjectMemory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val architectureSummary: String = "",
    val preservedFeatures: List<String> = emptyList(),
    val keyFileRoles: List<String> = emptyList(),
    val lastModifiedSummary: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class OneClickStage(val stepIndex: Int, val label: String) {
    UNDERSTANDING_PROMPT(1, "Understanding Prompt"),
    PLANNING_ARCHITECTURE(2, "Planning Architecture"),
    DESIGNING_UI(3, "Designing UI"),
    GENERATING_SOURCE_CODE(4, "Generating Source Code"),
    CREATING_PROJECT_FILES(5, "Creating Project Files"),
    CHECKING_ERRORS(6, "Checking Errors"),
    PREPARING_BUILD(7, "Preparing Build")
}

enum class StageState {
    PENDING,
    ACTIVE,
    COMPLETED,
    FAILED
}

data class OneClickStageProgress(
    val stage: OneClickStage,
    val state: StageState = StageState.PENDING,
    val detail: String = ""
)

data class ChangedFileDiff(
    val relativePath: String,
    val previousContent: String?,
    val newContent: String,
    val changeType: String
)

enum class BugFixPhase {
    IDLE,
    ANALYZING_AND_PATCHING,
    REVALIDATING,
    VERIFIED_PASSED,
    FIX_FAILED_STILL_ERRORS,
    EXPLAINING
}

enum class QualityCheckStatus {
    PASSED,
    WARNING,
    FAILED,
    PENDING_WORKER
}

data class QualityCheckItem(
    val title: String,
    val detail: String,
    val status: QualityCheckStatus
)

data class QualityControlReport(
    val projectId: String,
    val generatedAtLabel: String,
    val overallReady: Boolean,
    val hasBlockingErrors: Boolean,
    val artifactVerified: Boolean,
    val items: List<QualityCheckItem>
)

data class ProjectStorageTelemetry(
    val projectCount: Int = 0,
    val totalWorkspaceBytes: Long = 0L,
    val totalVersionBytes: Long = 0L,
    val planName: String = "Unlimited Projects • Cloud Sync",
    val quotaSummary: String = "No project count limit • Synced up to 40 source files/project (250 KB/file)"
)

enum class GitHubWorkflowPhase(val label: String) {
    IDLE("Idle"),
    VALIDATING("Validating Project"),
    PUSHING("Pushing Source to GitHub"),
    TRIGGERING("Triggering GitHub Actions"),
    RUNNING("Building on GitHub Actions"),
    COMPLETED_SUCCESS("Build Passed"),
    COMPLETED_FAILURE("Build Failed"),
    ERROR("GitHub Error")
}

data class GitHubUser(
    val login: String,
    val name: String,
    val avatarUrl: String,
    val htmlUrl: String
)

data class GitHubRepo(
    val id: Long,
    val name: String,
    val fullName: String,
    val ownerLogin: String,
    val htmlUrl: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val description: String = ""
)

data class GitHubCommitSummary(
    val sha: String,
    val shortSha: String,
    val message: String,
    val authorName: String,
    val dateIso: String,
    val htmlUrl: String
)

data class GitHubWorkflowRun(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String?,
    val headSha: String,
    val htmlUrl: String,
    val createdAtIso: String,
    val updatedAtIso: String,
    val event: String
)

data class GitHubWorkflowErrorDetail(
    val jobName: String,
    val stepName: String,
    val conclusion: String
)

data class GitHubArtifact(
    val id: Long,
    val name: String,
    val sizeInBytes: Long,
    val expired: Boolean,
    val archiveDownloadUrl: String,
    val createdAtIso: String
)
