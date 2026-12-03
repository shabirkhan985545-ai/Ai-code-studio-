package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(name = "ai_code_studio_prefs")

data class StudioLocalSettings(
    val activeProjectId: String = "",
    val buildWorkerUrl: String = "",
    val buildWorkerToken: String = "",
    val editorFontSizeSp: Int = 13,
    val autoSaveEnabled: Boolean = true,
    val wordWrapEnabled: Boolean = false,
    val githubUsername: String = "",
    val githubAvatarUrl: String = "",
    val githubRepoOwner: String = "",
    val githubRepoName: String = "",
    val githubRepoUrl: String = "",
    val githubBranch: String = "main",
    val githubAutoPushEnabled: Boolean = false
)

class StudioPreferences(private val context: Context) {
    private object Keys {
        val ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
        val BUILD_WORKER_URL = stringPreferencesKey("build_worker_url")
        val BUILD_WORKER_TOKEN = stringPreferencesKey("build_worker_token")
        val EDITOR_FONT_SIZE_SP = intPreferencesKey("editor_font_size_sp")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_enabled")
        val WORD_WRAP = booleanPreferencesKey("word_wrap_enabled")
        val GITHUB_USERNAME = stringPreferencesKey("github_username")
        val GITHUB_AVATAR_URL = stringPreferencesKey("github_avatar_url")
        val GITHUB_REPO_OWNER = stringPreferencesKey("github_repo_owner")
        val GITHUB_REPO_NAME = stringPreferencesKey("github_repo_name")
        val GITHUB_REPO_URL = stringPreferencesKey("github_repo_url")
        val GITHUB_BRANCH = stringPreferencesKey("github_branch")
        val GITHUB_AUTO_PUSH = booleanPreferencesKey("github_auto_push_enabled")
        val GITHUB_AUTO_PUSH_EXPLICIT = booleanPreferencesKey("github_auto_push_explicit")
    }

    val settingsFlow: Flow<StudioLocalSettings> = context.studioDataStore.data.map { prefs ->
        StudioLocalSettings(
            activeProjectId = prefs[Keys.ACTIVE_PROJECT_ID] ?: "",
            buildWorkerUrl = prefs[Keys.BUILD_WORKER_URL] ?: "",
            buildWorkerToken = prefs[Keys.BUILD_WORKER_TOKEN] ?: "",
            editorFontSizeSp = prefs[Keys.EDITOR_FONT_SIZE_SP] ?: 13,
            autoSaveEnabled = prefs[Keys.AUTO_SAVE] ?: true,
            wordWrapEnabled = prefs[Keys.WORD_WRAP] ?: false,
            githubUsername = prefs[Keys.GITHUB_USERNAME] ?: "",
            githubAvatarUrl = prefs[Keys.GITHUB_AVATAR_URL] ?: "",
            githubRepoOwner = prefs[Keys.GITHUB_REPO_OWNER] ?: "",
            githubRepoName = prefs[Keys.GITHUB_REPO_NAME] ?: "",
            githubRepoUrl = prefs[Keys.GITHUB_REPO_URL] ?: "",
            githubBranch = prefs[Keys.GITHUB_BRANCH] ?: "main",
            githubAutoPushEnabled = prefs[Keys.GITHUB_AUTO_PUSH] ?: false
        )
    }

    suspend fun setActiveProjectId(projectId: String) {
        context.studioDataStore.edit { it[Keys.ACTIVE_PROJECT_ID] = projectId }
    }

    suspend fun setBuildWorkerConfig(url: String, token: String) {
        context.studioDataStore.edit {
            it[Keys.BUILD_WORKER_URL] = url.trim().removeSuffix("/")
            it[Keys.BUILD_WORKER_TOKEN] = token.trim()
        }
    }

    suspend fun setEditorPreferences(fontSizeSp: Int, autoSave: Boolean, wordWrap: Boolean) {
        context.studioDataStore.edit {
            it[Keys.EDITOR_FONT_SIZE_SP] = fontSizeSp.coerceIn(10, 22)
            it[Keys.AUTO_SAVE] = autoSave
            it[Keys.WORD_WRAP] = wordWrap
        }
    }

    suspend fun setGitHubUser(username: String, avatarUrl: String) {
        context.studioDataStore.edit {
            it[Keys.GITHUB_USERNAME] = username.trim()
            it[Keys.GITHUB_AVATAR_URL] = avatarUrl.trim()
        }
    }

    suspend fun setGitHubRepository(owner: String, repoName: String, repoUrl: String, branch: String = "main") {
        context.studioDataStore.edit {
            it[Keys.GITHUB_REPO_OWNER] = owner.trim()
            it[Keys.GITHUB_REPO_NAME] = repoName.trim()
            it[Keys.GITHUB_REPO_URL] = repoUrl.trim()
            it[Keys.GITHUB_BRANCH] = branch.trim().ifBlank { "main" }
            if (it[Keys.GITHUB_AUTO_PUSH_EXPLICIT] != true) {
                it[Keys.GITHUB_AUTO_PUSH] = true
            }
        }
    }

    suspend fun setGitHubAutoPush(enabled: Boolean) {
        context.studioDataStore.edit {
            it[Keys.GITHUB_AUTO_PUSH] = enabled
            it[Keys.GITHUB_AUTO_PUSH_EXPLICIT] = true
        }
    }

    suspend fun clearGitHubConfig() {
        context.studioDataStore.edit {
            it.remove(Keys.GITHUB_USERNAME)
            it.remove(Keys.GITHUB_AVATAR_URL)
            it.remove(Keys.GITHUB_REPO_OWNER)
            it.remove(Keys.GITHUB_REPO_NAME)
            it.remove(Keys.GITHUB_REPO_URL)
            it.remove(Keys.GITHUB_BRANCH)
            it[Keys.GITHUB_AUTO_PUSH] = false
            it[Keys.GITHUB_AUTO_PUSH_EXPLICIT] = false
        }
    }
}
