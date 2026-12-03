package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

class StudioRoomConverters {
    @TypeConverter
    fun fromStringList(value: List<String>): String {
        val arr = JSONArray()
        value.forEach { arr.put(it) }
        return arr.toString()
    }

    @TypeConverter
    fun toStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }
        }.getOrDefault(emptyList())
    }
}

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: String = "local_dev",
    val displayName: String = "Developer",
    val email: String? = null,
    val photoUrl: String? = null,
    val preferredLanguage: String = "KOTLIN",
    val buildWorkerUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "projects")
data class StudioProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val packageName: String,
    val description: String,
    val language: String,
    val templateId: String,
    val minSdk: Long,
    val targetSdk: Long,
    val versionCode: Long,
    val versionName: String,
    val primaryColorHex: String,
    val secondaryColorHex: String,
    val splashEnabled: Boolean,
    val fileCount: Long,
    val lastBuildStatus: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "chat_messages")
data class AiChatMessageEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val role: String,
    val text: String,
    val modifiedFiles: List<String>,
    val createdAt: Long
)

@Entity(tableName = "build_records")
data class BuildRecordEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val targetType: String,
    val status: String,
    val durationMs: Long,
    val summary: String,
    val artifactPath: String?,
    val createdAt: Long
)

@Entity(tableName = "signing_configs")
data class SigningConfigEntity(
    @PrimaryKey val id: String = "active_signing",
    val alias: String,
    val keystoreType: String,
    val subjectDn: String,
    val hasLocalKeystore: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "project_versions")
data class ProjectVersionEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val versionNumber: Long,
    val label: String,
    val sourceKind: String,
    val fileCount: Long,
    val sizeBytes: Long,
    val createdAt: Long
)

@Entity(tableName = "project_memory")
data class AiProjectMemoryEntity(
    @PrimaryKey val projectId: String,
    val architectureSummary: String,
    val preservedFeatures: List<String>,
    val keyFileRoles: List<String>,
    val lastModifiedSummary: String,
    val updatedAt: Long
)

@Dao
interface StudioDao {
    @Query("SELECT * FROM user_profile WHERE id = 'local_dev' LIMIT 1")
    fun observeUserProfile(): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE id = 'local_dev' LIMIT 1")
    suspend fun getUserProfileOnce(): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUserProfile(profile: UserProfileEntity)

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<StudioProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: StudioProjectEntity)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)

    @Query("SELECT * FROM chat_messages WHERE projectId = :projectId ORDER BY createdAt ASC")
    fun observeChatMessages(projectId: String): Flow<List<AiChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(msg: AiChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE projectId = :projectId")
    suspend fun deleteChatMessagesForProject(projectId: String)

    @Query("SELECT * FROM build_records WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeBuildRecords(projectId: String): Flow<List<BuildRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBuildRecord(record: BuildRecordEntity)

    @Query("SELECT * FROM build_records WHERE id = :buildId LIMIT 1")
    suspend fun getBuildRecordOnce(buildId: String): BuildRecordEntity?

    @Query("DELETE FROM build_records WHERE projectId = :projectId")
    suspend fun deleteBuildRecordsForProject(projectId: String)

    @Query("SELECT * FROM signing_configs")
    fun observeSigningConfigs(): Flow<List<SigningConfigEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSigningConfig(config: SigningConfigEntity)

    @Query("SELECT * FROM project_versions WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeProjectVersions(projectId: String): Flow<List<ProjectVersionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjectVersion(version: ProjectVersionEntity)

    @Query("DELETE FROM project_versions WHERE id = :versionId")
    suspend fun deleteProjectVersionById(versionId: String)

    @Query("DELETE FROM project_versions WHERE projectId = :projectId")
    suspend fun deleteVersionsForProject(projectId: String)

    @Query("SELECT * FROM project_memory WHERE projectId = :projectId LIMIT 1")
    fun observeProjectMemory(projectId: String): Flow<AiProjectMemoryEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjectMemory(memory: AiProjectMemoryEntity)

    @Query("DELETE FROM project_memory WHERE projectId = :projectId")
    suspend fun deleteProjectMemory(projectId: String)
}

@Database(
    entities = [
        UserProfileEntity::class,
        StudioProjectEntity::class,
        AiChatMessageEntity::class,
        BuildRecordEntity::class,
        SigningConfigEntity::class,
        ProjectVersionEntity::class,
        AiProjectMemoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(StudioRoomConverters::class)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun studioDao(): StudioDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        fun getInstance(context: Context): StudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "ai_code_studio_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
