package com.example.data

import com.example.model.AiChatMessage
import com.example.model.AiProjectMemory
import com.example.model.BuildRecord
import com.example.model.BuildStatus
import com.example.model.BuildTargetType
import com.example.model.ChatRole
import com.example.model.CodeLanguage
import com.example.model.ProjectVersionMeta
import com.example.model.SigningConfigMeta
import com.example.model.StudioProject
import com.example.model.UserProfile
import com.example.model.VersionSourceKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class LocalStudioRepository(private val dao: StudioDao) {

    suspend fun ensureUserProfile(
        displayName: String = "Developer",
        email: String? = null,
        photoUrl: String? = null
    ): Result<Unit> = runCatching {
        val existing = dao.getUserProfileOnce()
        val now = System.currentTimeMillis()
        if (existing == null) {
            dao.upsertUserProfile(
                UserProfileEntity(
                    id = "local_dev",
                    displayName = displayName.trim().ifBlank { "Developer" }.take(80),
                    email = email?.take(160),
                    photoUrl = photoUrl?.take(500),
                    preferredLanguage = CodeLanguage.KOTLIN.name,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } else {
            dao.upsertUserProfile(
                existing.copy(
                    displayName = displayName.trim().ifBlank { existing.displayName }.take(80),
                    email = email ?: existing.email,
                    photoUrl = photoUrl ?: existing.photoUrl,
                    updatedAt = now
                )
            )
        }
    }

    fun observeUserProfile(): Flow<UserProfile?> = dao.observeUserProfile().map { entity ->
        entity?.let {
            UserProfile(
                id = it.id,
                userId = it.id,
                displayName = it.displayName,
                email = it.email,
                photoUrl = it.photoUrl,
                preferredLanguage = it.preferredLanguage,
                buildWorkerUrl = it.buildWorkerUrl,
                createdAt = it.createdAt,
                updatedAt = it.updatedAt
            )
        }
    }

    suspend fun updateUserSettings(
        preferredLanguage: CodeLanguage,
        buildWorkerUrl: String?
    ): Result<Unit> = runCatching {
        val existing = dao.getUserProfileOnce() ?: UserProfileEntity()
        dao.upsertUserProfile(
            existing.copy(
                preferredLanguage = preferredLanguage.name,
                buildWorkerUrl = buildWorkerUrl?.trim()?.take(300),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun observeProjects(): Flow<List<StudioProject>> = dao.observeProjects().map { list ->
        list.map { e ->
            StudioProject(
                id = e.id,
                userId = "local_dev",
                name = e.name,
                packageName = e.packageName,
                description = e.description,
                language = e.language,
                templateId = e.templateId,
                minSdk = e.minSdk,
                targetSdk = e.targetSdk,
                versionCode = e.versionCode,
                versionName = e.versionName,
                primaryColorHex = e.primaryColorHex,
                secondaryColorHex = e.secondaryColorHex,
                splashEnabled = e.splashEnabled,
                fileCount = e.fileCount,
                lastBuildStatus = e.lastBuildStatus,
                createdAt = e.createdAt,
                updatedAt = e.updatedAt
            )
        }
    }

    suspend fun createProject(project: StudioProject): Result<String> = runCatching {
        val now = System.currentTimeMillis()
        val newId = project.id.takeIf { it.isNotBlank() && it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
            ?: "proj_${UUID.randomUUID().toString().take(8)}"
        dao.upsertProject(
            StudioProjectEntity(
                id = newId,
                name = project.name.trim().ifBlank { "MyApp" }.take(60),
                packageName = sanitizePackageName(project.packageName),
                description = project.description.take(500),
                language = CodeLanguage.fromRaw(project.language).name,
                templateId = project.templateId.take(60),
                minSdk = project.minSdk.coerceIn(21L, 36L),
                targetSdk = project.targetSdk.coerceIn(24L, 36L),
                versionCode = project.versionCode.coerceAtLeast(1L),
                versionName = project.versionName.trim().ifBlank { "1.0.0" }.take(30),
                primaryColorHex = normalizeHex(project.primaryColorHex, "#8B5CF6"),
                secondaryColorHex = normalizeHex(project.secondaryColorHex, "#3B82F6"),
                splashEnabled = project.splashEnabled,
                fileCount = project.fileCount.coerceIn(0L, 1000L),
                lastBuildStatus = BuildStatus.fromRaw(project.lastBuildStatus).name,
                createdAt = now,
                updatedAt = now
            )
        )
        newId
    }

    suspend fun updateProject(project: StudioProject): Result<Unit> = runCatching {
        require(project.id.isNotBlank()) { "Project ID must not be blank" }
        dao.upsertProject(
            StudioProjectEntity(
                id = project.id,
                name = project.name.trim().ifBlank { "MyApp" }.take(60),
                packageName = sanitizePackageName(project.packageName),
                description = project.description.take(500),
                language = CodeLanguage.fromRaw(project.language).name,
                templateId = project.templateId.take(60),
                minSdk = project.minSdk.coerceIn(21L, 36L),
                targetSdk = project.targetSdk.coerceIn(24L, 36L),
                versionCode = project.versionCode.coerceAtLeast(1L),
                versionName = project.versionName.trim().ifBlank { "1.0.0" }.take(30),
                primaryColorHex = normalizeHex(project.primaryColorHex, "#8B5CF6"),
                secondaryColorHex = normalizeHex(project.secondaryColorHex, "#3B82F6"),
                splashEnabled = project.splashEnabled,
                fileCount = project.fileCount.coerceIn(0L, 1000L),
                lastBuildStatus = BuildStatus.fromRaw(project.lastBuildStatus).name,
                createdAt = project.createdAt,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteProject(projectId: String): Result<Unit> = runCatching {
        dao.deleteChatMessagesForProject(projectId)
        dao.deleteBuildRecordsForProject(projectId)
        dao.deleteVersionsForProject(projectId)
        dao.deleteProjectMemory(projectId)
        dao.deleteProjectById(projectId)
    }

    fun observeChatMessages(projectId: String): Flow<List<AiChatMessage>> =
        dao.observeChatMessages(projectId).map { list ->
            list.map { e ->
                AiChatMessage(
                    id = e.id,
                    userId = "local_dev",
                    projectId = e.projectId,
                    role = e.role,
                    text = e.text,
                    modifiedFiles = e.modifiedFiles,
                    createdAt = e.createdAt
                )
            }
        }

    suspend fun addChatMessage(
        projectId: String,
        role: ChatRole,
        text: String,
        modifiedFiles: List<String> = emptyList()
    ): Result<Unit> = runCatching {
        val msgId = "msg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        dao.insertChatMessage(
            AiChatMessageEntity(
                id = msgId,
                projectId = projectId,
                role = role.name,
                text = text.trim().ifBlank { "(empty)" }.take(40_000),
                modifiedFiles = modifiedFiles.take(30),
                createdAt = System.currentTimeMillis()
            )
        )
    }

    fun observeBuilds(projectId: String): Flow<List<BuildRecord>> =
        dao.observeBuildRecords(projectId).map { list ->
            list.map { e ->
                BuildRecord(
                    id = e.id,
                    userId = "local_dev",
                    projectId = e.projectId,
                    targetType = e.targetType,
                    status = e.status,
                    durationMs = e.durationMs,
                    summary = e.summary,
                    artifactPath = e.artifactPath,
                    createdAt = e.createdAt
                )
            }
        }

    suspend fun createBuildRecord(
        projectId: String,
        targetType: BuildTargetType,
        status: BuildStatus,
        durationMs: Long,
        summary: String,
        artifactPath: String? = null
    ): Result<String> = runCatching {
        val buildId = "bld_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        dao.upsertBuildRecord(
            BuildRecordEntity(
                id = buildId,
                projectId = projectId,
                targetType = targetType.name,
                status = status.name,
                durationMs = durationMs.coerceIn(0L, 3_600_000L),
                summary = summary.take(1000),
                artifactPath = artifactPath?.take(300),
                createdAt = System.currentTimeMillis()
            )
        )
        buildId
    }

    suspend fun updateBuildRecord(
        buildId: String,
        status: BuildStatus,
        durationMs: Long,
        summary: String,
        artifactPath: String? = null
    ): Result<Unit> = runCatching {
        val existing = dao.getBuildRecordOnce(buildId) ?: return@runCatching
        dao.upsertBuildRecord(
            existing.copy(
                status = status.name,
                durationMs = durationMs.coerceIn(0L, 3_600_000L),
                summary = summary.take(1000),
                artifactPath = artifactPath?.take(300) ?: existing.artifactPath
            )
        )
    }

    fun observeSigningConfigs(): Flow<List<SigningConfigMeta>> =
        dao.observeSigningConfigs().map { list ->
            list.map { e ->
                SigningConfigMeta(
                    id = e.id,
                    userId = "local_dev",
                    alias = e.alias,
                    keystoreType = e.keystoreType,
                    subjectDn = e.subjectDn,
                    hasLocalKeystore = e.hasLocalKeystore,
                    createdAt = e.createdAt,
                    updatedAt = e.updatedAt
                )
            }
        }

    suspend fun saveSigningConfigMeta(
        alias: String,
        keystoreType: String,
        subjectDn: String,
        hasLocalKeystore: Boolean
    ): Result<Unit> = runCatching {
        val now = System.currentTimeMillis()
        dao.upsertSigningConfig(
            SigningConfigEntity(
                id = "active_signing",
                alias = alias.trim().ifBlank { "upload" }.take(64),
                keystoreType = if (keystoreType in listOf("PKCS12", "JKS", "BKS")) keystoreType else "PKCS12",
                subjectDn = subjectDn.take(200),
                hasLocalKeystore = hasLocalKeystore,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    fun observeProjectVersions(projectId: String): Flow<List<ProjectVersionMeta>> =
        dao.observeProjectVersions(projectId).map { list ->
            list.map { e ->
                ProjectVersionMeta(
                    id = e.id,
                    userId = "local_dev",
                    projectId = e.projectId,
                    versionNumber = e.versionNumber,
                    label = e.label,
                    sourceKind = e.sourceKind,
                    fileCount = e.fileCount,
                    sizeBytes = e.sizeBytes,
                    createdAt = e.createdAt
                )
            }
        }

    suspend fun createProjectVersion(
        projectId: String,
        versionId: String,
        versionNumber: Long,
        label: String,
        sourceKind: VersionSourceKind,
        fileCount: Int,
        sizeBytes: Long
    ): Result<String> = runCatching {
        val safeId = versionId.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
            ?: "v_${System.currentTimeMillis()}"
        dao.upsertProjectVersion(
            ProjectVersionEntity(
                id = safeId,
                projectId = projectId,
                versionNumber = versionNumber.coerceIn(1L, 100_000L),
                label = label.trim().ifBlank { "Snapshot v$versionNumber" }.take(100),
                sourceKind = sourceKind.name,
                fileCount = fileCount.coerceIn(0, 1000).toLong(),
                sizeBytes = sizeBytes.coerceIn(0L, 104_857_600L),
                createdAt = System.currentTimeMillis()
            )
        )
        safeId
    }

    suspend fun deleteProjectVersion(versionId: String): Result<Unit> = runCatching {
        dao.deleteProjectVersionById(versionId)
    }

    fun observeProjectMemory(projectId: String): Flow<AiProjectMemory?> =
        dao.observeProjectMemory(projectId).map { e ->
            e?.let {
                AiProjectMemory(
                    id = it.projectId,
                    userId = "local_dev",
                    projectId = it.projectId,
                    architectureSummary = it.architectureSummary,
                    preservedFeatures = it.preservedFeatures,
                    keyFileRoles = it.keyFileRoles,
                    lastModifiedSummary = it.lastModifiedSummary,
                    updatedAt = it.updatedAt
                )
            }
        }

    suspend fun saveProjectMemory(
        projectId: String,
        architectureSummary: String,
        preservedFeatures: List<String>,
        keyFileRoles: List<String>,
        lastModifiedSummary: String
    ): Result<Unit> = runCatching {
        dao.upsertProjectMemory(
            AiProjectMemoryEntity(
                projectId = projectId,
                architectureSummary = architectureSummary.trim().take(4000),
                preservedFeatures = preservedFeatures.map { it.trim().take(120) }.filter { it.isNotBlank() }.distinct().take(30),
                keyFileRoles = keyFileRoles.map { it.trim().take(200) }.filter { it.isNotBlank() }.distinct().take(40),
                lastModifiedSummary = lastModifiedSummary.trim().take(1000),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    companion object {
        fun sanitizePackageName(raw: String): String {
            val cleaned = raw.trim().lowercase()
                .replace(Regex("[^a-z0-9_.]"), "")
                .split('.')
                .filter { it.isNotBlank() }
                .map { seg ->
                    val first = seg.first()
                    if (first.isDigit()) "app$seg" else seg
                }
            return when {
                cleaned.size >= 2 -> cleaned.joinToString(".").take(100)
                cleaned.size == 1 -> "com.studio.${cleaned.first()}".take(100)
                else -> "com.studio.myapp"
            }
        }

        fun normalizeHex(raw: String, fallback: String): String {
            val trimmed = raw.trim()
            return if (trimmed.matches(Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$"))) {
                trimmed
            } else {
                fallback
            }
        }
    }
}
