package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AiChatMessage
import com.example.model.AiProjectMemory
import com.example.model.BuildRecord
import com.example.model.BuildStatus
import com.example.model.BuildTargetType
import com.example.model.ChatRole
import com.example.model.CodeLanguage
import com.example.model.ProjectFileDoc
import com.example.model.ProjectVersionMeta
import com.example.model.SigningConfigMeta
import com.example.model.StudioProject
import com.example.model.UserProfile
import com.example.model.VersionSourceKind
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

class FirestoreStudioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?,
        photoUrl: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "Developer" }.take(80)
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email?.take(160),
                    "photoUrl" to photoUrl?.take(500),
                    "preferredLanguage" to CodeLanguage.KOTLIN.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                email?.take(160)?.let { updatePayload["email"] = it }
                photoUrl?.take(500)?.let { updatePayload["photoUrl"] = it }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun updateUserSettings(
        preferredLanguage: CodeLanguage,
        buildWorkerUrl: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val payload = mutableMapOf<String, Any>(
                "preferredLanguage" to preferredLanguage.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!buildWorkerUrl.isNullOrBlank()) {
                payload["buildWorkerUrl"] = buildWorkerUrl.trim().take(300)
            }
            db.collection("users").document(uid).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeProjects(userId: String): Flow<List<StudioProject>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/projects"
        emitAll(
            db.collection("users").document(userId).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(StudioProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(project: StudioProject): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val cleanPkg = sanitizePackageName(project.packageName)
            val safeName = project.name.trim().ifBlank { "MyApp" }.take(60)
            val docRef = if (project.id.isNotBlank() && project.id.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                db.collection("users").document(uid).collection("projects").document(project.id)
            } else {
                db.collection("users").document(uid).collection("projects").document()
            }
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to safeName,
                "packageName" to cleanPkg,
                "description" to project.description.take(500),
                "language" to CodeLanguage.fromRaw(project.language).name,
                "templateId" to project.templateId.take(60),
                "minSdk" to project.minSdk.coerceIn(21L, 36L),
                "targetSdk" to project.targetSdk.coerceIn(24L, 36L),
                "versionCode" to project.versionCode.coerceAtLeast(1L),
                "versionName" to project.versionName.trim().ifBlank { "1.0.0" }.take(30),
                "primaryColorHex" to normalizeHex(project.primaryColorHex, "#8B5CF6"),
                "secondaryColorHex" to normalizeHex(project.secondaryColorHex, "#3B82F6"),
                "splashEnabled" to project.splashEnabled,
                "fileCount" to project.fileCount.coerceIn(0L, 500L),
                "lastBuildStatus" to BuildStatus.fromRaw(project.lastBuildStatus).name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProject(project: StudioProject): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/${project.id}"
        return try {
            val uid = requireUserId()
            require(project.id.isNotBlank()) { "Project ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("projects").document(project.id)
            path = docRef.path
            val payload = mapOf(
                "name" to project.name.trim().ifBlank { "MyApp" }.take(60),
                "packageName" to sanitizePackageName(project.packageName),
                "description" to project.description.take(500),
                "language" to CodeLanguage.fromRaw(project.language).name,
                "minSdk" to project.minSdk.coerceIn(21L, 36L),
                "targetSdk" to project.targetSdk.coerceIn(24L, 36L),
                "versionCode" to project.versionCode.coerceAtLeast(1L),
                "versionName" to project.versionName.trim().ifBlank { "1.0.0" }.take(30),
                "primaryColorHex" to normalizeHex(project.primaryColorHex, "#8B5CF6"),
                "secondaryColorHex" to normalizeHex(project.secondaryColorHex, "#3B82F6"),
                "splashEnabled" to project.splashEnabled,
                "fileCount" to project.fileCount.coerceIn(0L, 500L),
                "lastBuildStatus" to BuildStatus.fromRaw(project.lastBuildStatus).name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank())
            val projRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = projRef.path
            projRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun syncProjectFiles(projectId: String, files: Map<String, String>): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/files"
        return try {
            val uid = requireUserId()
            val filesCol = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("files")
            path = filesCol.path
            val batch = db.batch()
            files.entries.take(40).forEach { (relPath, content) ->
                if (relPath.length in 1..240 && content.length <= 250_000) {
                    val fileDocId = hashFileId(relPath)
                    val docRef = filesCol.document(fileDocId)
                    batch.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "projectId" to projectId,
                            "relativePath" to relPath,
                            "content" to content,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchCloudFiles(projectId: String): Result<List<ProjectFileDoc>> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/files"
        return try {
            val uid = requireUserId()
            val snap = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("files")
                .get()
                .await()
            Result.success(
                snap.toObjects(ProjectFileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observeChatMessages(userId: String, projectId: String): Flow<List<AiChatMessage>> = flow {
        if (userId.isBlank() || projectId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/projects/$projectId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AiChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addChatMessage(
        projectId: String,
        role: ChatRole,
        text: String,
        modifiedFiles: List<String> = emptyList()
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/messages"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("messages")
            val docRef = colRef.document()
            path = docRef.path
            val safeText = text.trim().ifBlank { "(empty)" }.take(40_000)
            val payload = mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "role" to role.name,
                "text" to safeText,
                "modifiedFiles" to modifiedFiles.take(30),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeBuilds(userId: String, projectId: String): Flow<List<BuildRecord>> = flow {
        if (userId.isBlank() || projectId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/projects/$projectId/builds"
        emitAll(
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("builds")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(BuildRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createBuildRecord(
        projectId: String,
        targetType: BuildTargetType,
        status: BuildStatus,
        durationMs: Long,
        summary: String,
        artifactPath: String? = null
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/builds"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("builds")
                .document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "targetType" to targetType.name,
                "status" to status.name,
                "durationMs" to durationMs.coerceIn(0L, 3_600_000L),
                "summary" to summary.take(1000),
                "artifactPath" to artifactPath?.take(300),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBuildRecord(
        projectId: String,
        buildId: String,
        status: BuildStatus,
        durationMs: Long,
        summary: String,
        artifactPath: String? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/builds/$buildId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("builds").document(buildId)
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "status" to status.name,
                "durationMs" to durationMs.coerceIn(0L, 3_600_000L),
                "summary" to summary.take(1000)
            )
            if (!artifactPath.isNullOrBlank()) {
                payload["artifactPath"] = artifactPath.take(300)
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeSigningConfigs(userId: String): Flow<List<SigningConfigMeta>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/signing_configs"
        emitAll(
            db.collection("users").document(userId)
                .collection("signing_configs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SigningConfigMeta::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveSigningConfigMeta(
        alias: String,
        keystoreType: String,
        subjectDn: String,
        hasLocalKeystore: Boolean
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/signing_configs"
        return try {
            val uid = requireUserId()
            val safeAlias = alias.trim().ifBlank { "release" }.take(64)
            val docId = "active_signing"
            val docRef = db.collection("users").document(uid)
                .collection("signing_configs").document(docId)
            path = docRef.path
            val existingSnap = docRef.get().await()
            val safeType = if (keystoreType in listOf("PKCS12", "JKS", "BKS")) keystoreType else "PKCS12"
            if (!existingSnap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "alias" to safeAlias,
                        "keystoreType" to safeType,
                        "subjectDn" to subjectDn.take(200),
                        "hasLocalKeystore" to hasLocalKeystore,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "alias" to safeAlias,
                        "keystoreType" to safeType,
                        "subjectDn" to subjectDn.take(200),
                        "hasLocalKeystore" to hasLocalKeystore,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeProjectVersions(userId: String, projectId: String): Flow<List<ProjectVersionMeta>> = flow {
        if (userId.isBlank() || projectId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/projects/$projectId/versions"
        emitAll(
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("versions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ProjectVersionMeta::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProjectVersion(
        projectId: String,
        versionId: String,
        versionNumber: Long,
        label: String,
        sourceKind: VersionSourceKind,
        fileCount: Int,
        sizeBytes: Long
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/versions/$versionId"
        return try {
            val uid = requireUserId()
            val safeId = versionId.takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) } ?: "v_${System.currentTimeMillis()}"
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("versions").document(safeId)
            path = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "projectId" to projectId,
                    "versionNumber" to versionNumber.coerceIn(1L, 100_000L),
                    "label" to label.trim().ifBlank { "Snapshot v$versionNumber" }.take(100),
                    "sourceKind" to sourceKind.name,
                    "fileCount" to fileCount.coerceIn(0, 1000),
                    "sizeBytes" to sizeBytes.coerceIn(0L, 104_857_600L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProjectVersion(projectId: String, versionId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/versions/$versionId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("versions").document(versionId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeProjectMemory(userId: String, projectId: String): Flow<AiProjectMemory?> = flow {
        if (userId.isBlank() || projectId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$userId/projects/$projectId/memory/context"
        emitAll(
            db.collection("users").document(userId)
                .collection("projects").document(projectId)
                .collection("memory").document("context")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(AiProjectMemory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProjectMemory(
        projectId: String,
        architectureSummary: String,
        preservedFeatures: List<String>,
        keyFileRoles: List<String>,
        lastModifiedSummary: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/memory/context"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("memory").document("context")
            path = docRef.path
            val safeFeatures = preservedFeatures
                .map { it.trim().take(120) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(30)
            val safeRoles = keyFileRoles
                .map { it.trim().take(200) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(40)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "projectId" to projectId,
                        "architectureSummary" to architectureSummary.trim().take(4000),
                        "preservedFeatures" to safeFeatures,
                        "keyFileRoles" to safeRoles,
                        "lastModifiedSummary" to lastModifiedSummary.trim().take(1000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "architectureSummary" to architectureSummary.trim().take(4000),
                        "preservedFeatures" to safeFeatures,
                        "keyFileRoles" to safeRoles,
                        "lastModifiedSummary" to lastModifiedSummary.trim().take(1000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun hashFileId(relativePath: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(relativePath.toByteArray())
        return digest.take(16).joinToString("") { "%02x".format(it) }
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
