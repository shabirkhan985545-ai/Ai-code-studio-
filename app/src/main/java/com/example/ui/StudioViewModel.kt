package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.StudioLocalSettings
import com.example.core.StudioPreferences
import com.example.data.AiStudioService
import com.example.data.GitHubService
import com.example.data.GitHubSigningSecretStatus
import com.example.data.GradleBuildRunner
import com.example.data.LocalStudioRepository
import com.example.data.PreviewParser
import com.example.data.ProjectFileManager
import com.example.data.ProjectTemplates
import com.example.data.SigningManager
import com.example.model.AiChatMessage
import com.example.model.AiProjectMemory
import com.example.model.BugFixPhase
import com.example.model.BuildLogEntry
import com.example.model.BuildRecord
import com.example.model.BuildStatus
import com.example.model.BuildTargetType
import com.example.model.ChangedFileDiff
import com.example.model.ChatRole
import com.example.model.CodeDiagnostic
import com.example.model.CodeLanguage
import com.example.model.DiagnosticSeverity
import com.example.model.GitHubArtifact
import com.example.model.GitHubCommitSummary
import com.example.model.GitHubRepo
import com.example.model.GitHubUser
import com.example.model.GitHubWorkflowErrorDetail
import com.example.model.GitHubWorkflowPhase
import com.example.model.GitHubWorkflowRun
import com.example.model.LogLevel
import com.example.model.OneClickStage
import com.example.model.OneClickStageProgress
import com.example.model.ParsedPreviewUi
import com.example.model.PreviewDeviceSize
import com.example.model.ProjectFileNode
import com.example.model.ProjectStorageTelemetry
import com.example.model.ProjectVersionMeta
import com.example.model.QualityControlReport
import com.example.model.SigningConfigMeta
import com.example.model.StageState
import com.example.model.StudioProject
import com.example.model.UserProfile
import com.example.model.VersionSourceKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface ProjectsUiState {
    data object Loading : ProjectsUiState
    data class Success(val projects: List<StudioProject>) : ProjectsUiState
    data class Error(val message: String) : ProjectsUiState
}

sealed interface AiTaskState {
    data object Idle : AiTaskState
    data class Running(val stage: String) : AiTaskState
    data class Error(val message: String) : AiTaskState
}

data class EditorTab(
    val relativePath: String,
    val content: String,
    val dirty: Boolean = false,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class StudioViewModel(
    private val appContext: Context,
    private val repository: LocalStudioRepository,
    private val fileManager: ProjectFileManager,
    private val aiService: AiStudioService,
    private val signingManager: SigningManager,
    private val buildRunner: GradleBuildRunner,
    private val gitHubService: GitHubService,
    private val preferences: StudioPreferences
) : ViewModel() {

    private companion object {
        const val TAG = "StudioViewModel"
    }

    val localSettings: StateFlow<StudioLocalSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StudioLocalSettings())

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Profile stream warning", error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val projectsState: StateFlow<ProjectsUiState> = repository.observeProjects()
        .map<List<StudioProject>, ProjectsUiState> { ProjectsUiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(ProjectsUiState.Error(error.message ?: "Failed to load projects"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ProjectsUiState.Loading)

    val signingConfigs: StateFlow<List<SigningConfigMeta>> = repository.observeSigningConfigs()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Signing configs stream warning", error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeProjectId = MutableStateFlow("")
    val activeProjectId: StateFlow<String> = _activeProjectId.asStateFlow()

    val activeProject: StateFlow<StudioProject?> = combine(projectsState, _activeProjectId) { state, selectedId ->
        val list = (state as? ProjectsUiState.Success)?.projects.orEmpty()
        list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val chatMessages: StateFlow<List<AiChatMessage>> = activeProject
        .flatMapLatest { proj ->
            if (proj == null) flowOf(emptyList())
            else repository.observeChatMessages(proj.id)
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Chat observe error", error)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val buildRecords: StateFlow<List<BuildRecord>> = activeProject
        .flatMapLatest { proj ->
            if (proj == null) flowOf(emptyList())
            else repository.observeBuilds(proj.id)
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Build records observe error", error)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val projectVersions: StateFlow<List<ProjectVersionMeta>> = activeProject
        .flatMapLatest { proj ->
            if (proj == null) flowOf(emptyList())
            else repository.observeProjectVersions(proj.id)
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Versions observe error", error)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val projectMemory: StateFlow<AiProjectMemory?> = activeProject
        .flatMapLatest { proj ->
            if (proj == null) flowOf(null)
            else repository.observeProjectMemory(proj.id)
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Memory observe error", error)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val _storageTelemetry = MutableStateFlow(ProjectStorageTelemetry())
    val storageTelemetry: StateFlow<ProjectStorageTelemetry> = _storageTelemetry.asStateFlow()

    private val _oneClickStages = MutableStateFlow(
        OneClickStage.entries.map { OneClickStageProgress(it, StageState.PENDING, "") }
    )
    val oneClickStages: StateFlow<List<OneClickStageProgress>> = _oneClickStages.asStateFlow()

    private val _fileTree = MutableStateFlow<List<ProjectFileNode>>(emptyList())
    val fileTree: StateFlow<List<ProjectFileNode>> = _fileTree.asStateFlow()

    private val _openTabs = MutableStateFlow<List<EditorTab>>(emptyList())
    val openTabs: StateFlow<List<EditorTab>> = _openTabs.asStateFlow()

    private val _selectedTabPath = MutableStateFlow("")
    val selectedTabPath: StateFlow<String> = _selectedTabPath.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<CodeDiagnostic>>(emptyList())
    val diagnostics: StateFlow<List<CodeDiagnostic>> = _diagnostics.asStateFlow()

    private val _previewUi = MutableStateFlow<ParsedPreviewUi?>(null)
    val previewUi: StateFlow<ParsedPreviewUi?> = _previewUi.asStateFlow()

    private val _previewLandscape = MutableStateFlow(false)
    val previewLandscape: StateFlow<Boolean> = _previewLandscape.asStateFlow()

    private val _previewDeviceSize = MutableStateFlow(PreviewDeviceSize.STANDARD_PHONE)
    val previewDeviceSize: StateFlow<PreviewDeviceSize> = _previewDeviceSize.asStateFlow()

    private val _aiTaskState = MutableStateFlow<AiTaskState>(AiTaskState.Idle)
    val aiTaskState: StateFlow<AiTaskState> = _aiTaskState.asStateFlow()

    private val _aiExplanation = MutableStateFlow<String?>(null)
    val aiExplanation: StateFlow<String?> = _aiExplanation.asStateFlow()

    private val _buildLogs = MutableStateFlow<List<BuildLogEntry>>(emptyList())
    val buildLogs: StateFlow<List<BuildLogEntry>> = _buildLogs.asStateFlow()

    private val _isBuilding = MutableStateFlow(false)
    val isBuilding: StateFlow<Boolean> = _isBuilding.asStateFlow()

    private val _lastBuildStatus = MutableStateFlow(BuildStatus.IDLE)
    val lastBuildStatus: StateFlow<BuildStatus> = _lastBuildStatus.asStateFlow()

    private val _lastTargetType = MutableStateFlow(BuildTargetType.DEBUG_APK)
    val lastTargetType: StateFlow<BuildTargetType> = _lastTargetType.asStateFlow()

    private val _lastArtifactFile = MutableStateFlow<File?>(null)
    val lastArtifactFile: StateFlow<File?> = _lastArtifactFile.asStateFlow()

    private val _qualityReport = MutableStateFlow<QualityControlReport?>(null)
    val qualityReport: StateFlow<QualityControlReport?> = _qualityReport.asStateFlow()

    private val _bugFixPhase = MutableStateFlow(BugFixPhase.IDLE)
    val bugFixPhase: StateFlow<BugFixPhase> = _bugFixPhase.asStateFlow()

    private val _lastAiChangedFiles = MutableStateFlow<List<ChangedFileDiff>>(emptyList())
    val lastAiChangedFiles: StateFlow<List<ChangedFileDiff>> = _lastAiChangedFiles.asStateFlow()

    private val _bugFixSummary = MutableStateFlow<String?>(null)
    val bugFixSummary: StateFlow<String?> = _bugFixSummary.asStateFlow()

    private val _bugFixExplanation = MutableStateFlow<String?>(null)
    val bugFixExplanation: StateFlow<String?> = _bugFixExplanation.asStateFlow()

    private val _preFixBackupVersionId = MutableStateFlow<String?>(null)
    val preFixBackupVersionId: StateFlow<String?> = _preFixBackupVersionId.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _githubTokenConfigured = MutableStateFlow(gitHubService.hasToken())
    val githubTokenConfigured: StateFlow<Boolean> = _githubTokenConfigured.asStateFlow()

    private val _githubUser = MutableStateFlow<GitHubUser?>(null)
    val githubUser: StateFlow<GitHubUser?> = _githubUser.asStateFlow()

    private val _githubRepos = MutableStateFlow<List<GitHubRepo>>(emptyList())
    val githubRepos: StateFlow<List<GitHubRepo>> = _githubRepos.asStateFlow()

    private val _githubCommits = MutableStateFlow<List<GitHubCommitSummary>>(emptyList())
    val githubCommits: StateFlow<List<GitHubCommitSummary>> = _githubCommits.asStateFlow()

    private val _githubWorkflowRuns = MutableStateFlow<List<GitHubWorkflowRun>>(emptyList())
    val githubWorkflowRuns: StateFlow<List<GitHubWorkflowRun>> = _githubWorkflowRuns.asStateFlow()

    private val _githubArtifacts = MutableStateFlow<List<GitHubArtifact>>(emptyList())
    val githubArtifacts: StateFlow<List<GitHubArtifact>> = _githubArtifacts.asStateFlow()

    private val _githubDownloadedApk = MutableStateFlow<File?>(null)
    val githubDownloadedApk: StateFlow<File?> = _githubDownloadedApk.asStateFlow()

    private val _githubDownloadedAab = MutableStateFlow<File?>(null)
    val githubDownloadedAab: StateFlow<File?> = _githubDownloadedAab.asStateFlow()

    private val _githubDownloadedSourceZip = MutableStateFlow<File?>(null)
    val githubDownloadedSourceZip: StateFlow<File?> = _githubDownloadedSourceZip.asStateFlow()

    private val _githubSigningStatus = MutableStateFlow<GitHubSigningSecretStatus?>(null)
    val githubSigningStatus: StateFlow<GitHubSigningSecretStatus?> = _githubSigningStatus.asStateFlow()

    private val _githubPhase = MutableStateFlow(GitHubWorkflowPhase.IDLE)
    val githubPhase: StateFlow<GitHubWorkflowPhase> = _githubPhase.asStateFlow()

    private val _githubStatusDetail = MutableStateFlow<String?>(null)
    val githubStatusDetail: StateFlow<String?> = _githubStatusDetail.asStateFlow()

    private val _githubErrors = MutableStateFlow<List<GitHubWorkflowErrorDetail>>(emptyList())
    val githubErrors: StateFlow<List<GitHubWorkflowErrorDetail>> = _githubErrors.asStateFlow()

    private val _githubBusy = MutableStateFlow(false)
    val githubBusy: StateFlow<Boolean> = _githubBusy.asStateFlow()

    private var activeBuildJob: Job? = null
    private var activeGitHubJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(displayName = "Developer")
        }

        viewModelScope.launch {
            localSettings.collect { settings ->
                if (_activeProjectId.value.isBlank() && settings.activeProjectId.isNotBlank()) {
                    _activeProjectId.value = settings.activeProjectId
                }
            }
        }

        viewModelScope.launch {
            activeProject
                .distinctUntilChangedBy { it?.id }
                .collect { proj ->
                    if (proj != null) {
                        hydrateProjectWorkspace(proj)
                    }
                }
        }

        viewModelScope.launch {
            projectsState.collect { state ->
                val count = (state as? ProjectsUiState.Success)?.projects?.size ?: 0
                refreshStorageTelemetry(count)
            }
        }

        if (gitHubService.hasToken()) {
            refreshGitHubStatus()
        }
    }

    private fun refreshStorageTelemetry(projectCountOverride: Int? = null) {
        val count = projectCountOverride
            ?: (projectsState.value as? ProjectsUiState.Success)?.projects?.size
            ?: 0
        _storageTelemetry.value = ProjectStorageTelemetry(
            projectCount = count,
            totalWorkspaceBytes = fileManager.computeTotalProjectsStorageBytes(),
            totalVersionBytes = fileManager.computeTotalVersionsStorageBytes()
        )
    }

    fun updateDeveloperProfile(displayName: String, email: String) {
        viewModelScope.launch {
            repository.ensureUserProfile(
                displayName = displayName.trim().ifBlank { "Developer" },
                email = email.trim().takeIf { it.isNotBlank() }
            ).onSuccess {
                _statusBanner.value = "Updated developer profile"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to update profile"
            }
        }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun clearAiExplanation() {
        _aiExplanation.value = null
    }

    fun clearBugFixExplanation() {
        _bugFixExplanation.value = null
    }

    fun clearAiError() {
        if (_aiTaskState.value is AiTaskState.Error) _aiTaskState.value = AiTaskState.Idle
    }

    fun selectProject(projectId: String) {
        _activeProjectId.value = projectId
        _lastAiChangedFiles.value = emptyList()
        _bugFixPhase.value = BugFixPhase.IDLE
        _bugFixSummary.value = null
        _bugFixExplanation.value = null
        _preFixBackupVersionId.value = null
        viewModelScope.launch { preferences.setActiveProjectId(projectId) }
    }

    private suspend fun hydrateProjectWorkspace(project: StudioProject) {
        if (!fileManager.projectExistsOnDisk(project.id)) {
            val files = ProjectTemplates.generateFilesForTemplate(
                templateId = project.templateId.ifBlank { "notes" },
                appName = project.name,
                packageName = project.packageName,
                language = CodeLanguage.fromRaw(project.language),
                minSdk = project.minSdk.toInt(),
                targetSdk = project.targetSdk.toInt(),
                versionCode = project.versionCode.toInt(),
                versionName = project.versionName,
                primaryColorHex = project.primaryColorHex,
                secondaryColorHex = project.secondaryColorHex,
                splashEnabled = project.splashEnabled
            )
            fileManager.writeAllFiles(project.id, files)
        }
        refreshWorkspaceState(project)
    }

    fun refreshWorkspaceState(project: StudioProject? = activeProject.value) {
        val proj = project ?: return
        val tree = fileManager.listFileTree(proj.id)
        _fileTree.value = tree
        _diagnostics.value = fileManager.analyzeProjectFiles(proj.id)
        val allFiles = fileManager.listAllTextFiles(proj.id)
        _previewUi.value = PreviewParser.parseFromProjectFiles(proj, allFiles)
        _qualityReport.value = fileManager.runQualityControlChecks(
            project = proj,
            workerConfigured = localSettings.value.buildWorkerUrl.isNotBlank(),
            lastArtifactFile = _lastArtifactFile.value,
            lastTargetType = _lastTargetType.value
        )
        refreshStorageTelemetry()

        if (_openTabs.value.none { it.relativePath == _selectedTabPath.value }) {
            val defaultPath = tree.firstOrNull {
                !it.directory && (it.name.endsWith("MainActivity.kt") || it.name.endsWith("MainActivity.java"))
            }?.relativePath ?: tree.firstOrNull { !it.directory }?.relativePath.orEmpty()
            if (defaultPath.isNotBlank()) {
                openFileInEditor(defaultPath)
            } else {
                _openTabs.value = emptyList()
                _selectedTabPath.value = ""
            }
        } else {
            _openTabs.value = _openTabs.value.map { tab ->
                if (!tab.dirty && allFiles.containsKey(tab.relativePath)) {
                    tab.copy(content = allFiles.getValue(tab.relativePath))
                } else {
                    tab
                }
            }
        }
    }

    fun runQualityControlChecks() {
        val proj = activeProject.value ?: return
        val report = fileManager.runQualityControlChecks(
            project = proj,
            workerConfigured = localSettings.value.buildWorkerUrl.isNotBlank(),
            lastArtifactFile = _lastArtifactFile.value,
            lastTargetType = _lastTargetType.value
        )
        _qualityReport.value = report
        _statusBanner.value = if (report.hasBlockingErrors) {
            "Quality Control found blocking error(s) — fix before building."
        } else if (report.artifactVerified) {
            "Quality Control passed with verified ${ _lastTargetType.value.extension.uppercase() } artifact."
        } else {
            "Quality Control structure & static checks passed."
        }
    }

    fun createProjectFromTemplate(
        templateId: String,
        appName: String,
        packageName: String,
        language: CodeLanguage,
        onCreated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val tpl = ProjectTemplates.allTemplates.firstOrNull { it.id == templateId }
                ?: ProjectTemplates.allTemplates.first()
            val cleanName = appName.trim().ifBlank { tpl.name }
            val cleanPkg = LocalStudioRepository.sanitizePackageName(
                packageName.ifBlank { tpl.defaultPackage }
            )
            val files = ProjectTemplates.generateFilesForTemplate(
                templateId = tpl.id,
                appName = cleanName,
                packageName = cleanPkg,
                language = language,
                primaryColorHex = tpl.primaryColorHex,
                secondaryColorHex = tpl.secondaryColorHex
            )
            val proj = StudioProject(
                userId = "local_dev",
                name = cleanName,
                packageName = cleanPkg,
                description = tpl.tagline,
                language = language.name,
                templateId = tpl.id,
                primaryColorHex = tpl.primaryColorHex,
                secondaryColorHex = tpl.secondaryColorHex,
                fileCount = files.size.toLong()
            )
            val res = repository.createProject(proj)
            res.onSuccess { newId ->
                fileManager.writeAllFiles(newId, files)
                val createdProj = proj.copy(id = newId)
                createSnapshotInternal(createdProj, "Template Baseline (${tpl.name})", VersionSourceKind.TEMPLATE, 1L)
                repository.saveProjectMemory(
                    projectId = newId,
                    architectureSummary = "${tpl.name} (${language.displayName}) template baseline with Material 3 UI.",
                    preservedFeatures = listOf(tpl.name, "Theme & Resources", "MainActivity"),
                    keyFileRoles = files.keys.take(12).map { "$it: Template module" },
                    lastModifiedSummary = "Initialized from ${tpl.name} template"
                )
                selectProject(newId)
                _openTabs.value = emptyList()
                _selectedTabPath.value = ""
                refreshWorkspaceState(createdProj)
                _statusBanner.value = "Created '$cleanName' (${files.size} files)"
                onCreated()
                triggerAutoPushIfReady(createdProj, "Create Template App: $cleanName")
            }.onFailure { err ->
                _statusBanner.value = "Failed to create project: ${err.localizedMessage}"
            }
        }
    }

    private fun updateOneClickStage(stage: OneClickStage, state: StageState, detail: String) {
        _oneClickStages.value = _oneClickStages.value.map { item ->
            if (item.stage == stage) item.copy(state = state, detail = detail) else item
        }
    }

    private fun resetOneClickStages() {
        _oneClickStages.value = OneClickStage.entries.map {
            OneClickStageProgress(it, StageState.PENDING, "")
        }
    }

    fun generateAppWithAi(
        prompt: String,
        language: CodeLanguage,
        onGenerated: () -> Unit = {}
    ) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            resetOneClickStages()
            _aiTaskState.value = AiTaskState.Running("1/7 Understanding Prompt...")
            try {
                val output = aiService.generateAndroidProject(
                    userPrompt = prompt.trim(),
                    language = language,
                    onStageUpdate = { stage, state, detail ->
                        updateOneClickStage(stage, state, detail)
                        if (state == StageState.ACTIVE) {
                            _aiTaskState.value = AiTaskState.Running("${stage.stepIndex}/7 ${stage.label}...")
                        }
                    }
                )

                // Stage 5: Creating Project Files
                updateOneClickStage(OneClickStage.CREATING_PROJECT_FILES, StageState.ACTIVE, "Writing ${output.files.size} source & Gradle files...")
                _aiTaskState.value = AiTaskState.Running("5/7 Creating Project Files...")
                val proj = StudioProject(
                    userId = "local_dev",
                    name = output.appName,
                    packageName = output.packageName,
                    description = output.summary,
                    language = language.name,
                    templateId = "ai_generated",
                    primaryColorHex = output.primaryColorHex,
                    secondaryColorHex = output.secondaryColorHex,
                    fileCount = output.files.size.toLong()
                )
                val createdId = repository.createProject(proj).getOrThrow()
                val createdProj = proj.copy(id = createdId)
                fileManager.writeAllFiles(createdId, output.files)
                updateOneClickStage(OneClickStage.CREATING_PROJECT_FILES, StageState.COMPLETED, "${output.files.size} files saved")

                // Stage 6: Checking Errors (with automatic fix pass if diagnostics detect errors)
                updateOneClickStage(OneClickStage.CHECKING_ERRORS, StageState.ACTIVE, "Running static & structure diagnostics...")
                _aiTaskState.value = AiTaskState.Running("6/7 Checking Errors...")
                var diagnostics = fileManager.analyzeProjectFiles(createdId)
                var errorCount = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
                if (errorCount > 0) {
                    updateOneClickStage(OneClickStage.CHECKING_ERRORS, StageState.ACTIVE, "Auto-fixing $errorCount error(s)...")
                    runCatching {
                        val fixOut = aiService.fixDiagnostics(createdProj, output.files, diagnostics)
                        fixOut.updatedFiles.forEach { (p, c) -> fileManager.writeFile(createdId, p, c) }
                        diagnostics = fileManager.analyzeProjectFiles(createdId)
                        errorCount = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
                    }
                }
                if (errorCount == 0) {
                    updateOneClickStage(OneClickStage.CHECKING_ERRORS, StageState.COMPLETED, "0 errors verified (${diagnostics.size} warnings)")
                } else {
                    updateOneClickStage(OneClickStage.CHECKING_ERRORS, StageState.FAILED, "$errorCount error(s) require manual/AI repair")
                }

                // Stage 7: Preparing Build (QC report, AI Project Memory, v1 snapshot)
                updateOneClickStage(OneClickStage.PREPARING_BUILD, StageState.ACTIVE, "Saving AI Memory, v1 snapshot & Quality Control...")
                _aiTaskState.value = AiTaskState.Running("7/7 Preparing Build...")
                repository.saveProjectMemory(
                    projectId = createdId,
                    architectureSummary = output.architectureNotes,
                    preservedFeatures = output.preservedFeatures.ifEmpty { listOf(output.appName, "Main Navigation") },
                    keyFileRoles = output.keyFileRoles,
                    lastModifiedSummary = "Initial One-Click AI generation"
                )
                createSnapshotInternal(createdProj, "Initial AI Generation", VersionSourceKind.AI_CREATE, 1L)
                repository.addChatMessage(createdId, ChatRole.USER, prompt.trim())
                repository.addChatMessage(
                    createdId,
                    ChatRole.MODEL,
                    "Generated ${output.appName} (${output.files.size} files).\n\n${output.architectureNotes}",
                    output.files.keys.take(25).toList()
                )

                val qc = fileManager.runQualityControlChecks(
                    project = createdProj,
                    workerConfigured = localSettings.value.buildWorkerUrl.isNotBlank(),
                    lastArtifactFile = null,
                    lastTargetType = _lastTargetType.value
                )
                _qualityReport.value = qc
                updateOneClickStage(
                    OneClickStage.PREPARING_BUILD,
                    if (qc.hasBlockingErrors) StageState.FAILED else StageState.COMPLETED,
                    if (qc.hasBlockingErrors) "Build prep completed with blocking errors" else "Ready for APK/AAB build"
                )

                val mergedGeneratedFiles = output.files.toMutableMap().apply {
                    ProjectTemplates.githubWorkflowSupportFiles(output.appName, output.summary).forEach { (k, v) ->
                        putIfAbsent(k, v)
                    }
                }
                fileManager.writeAllFiles(createdId, mergedGeneratedFiles)

                selectProject(createdId)
                _openTabs.value = emptyList()
                _selectedTabPath.value = ""
                refreshWorkspaceState(createdProj)
                _aiTaskState.value = AiTaskState.Idle
                _statusBanner.value = "One-Click Studio created '${output.appName}' (${mergedGeneratedFiles.size} files)"
                onGenerated()

                if (localSettings.value.githubAutoPushEnabled &&
                    gitHubService.hasToken() &&
                    localSettings.value.githubRepoOwner.isNotBlank() &&
                    localSettings.value.githubRepoName.isNotBlank() &&
                    errorCount == 0 &&
                    !qc.hasBlockingErrors
                ) {
                    pushProjectAndTriggerActionsInternal(createdProj, "AI Create: ${output.appName}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI project generation failed", e)
                val activeStage = _oneClickStages.value.firstOrNull { it.state == StageState.ACTIVE }?.stage
                    ?: OneClickStage.GENERATING_SOURCE_CODE
                updateOneClickStage(activeStage, StageState.FAILED, e.localizedMessage ?: "Failed")
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "AI project generation failed.")
            }
        }
    }

    fun sendAiChatModification(instruction: String) {
        val proj = activeProject.value ?: return
        if (instruction.isBlank()) return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("Loading AI Project Memory & modifying files...")
            try {
                // Save version backup prior to AI chat edits so user can always restore
                createSnapshotInternal(proj, "Before: ${instruction.trim().take(36)}", VersionSourceKind.AI_EDIT)
                repository.addChatMessage(proj.id, ChatRole.USER, instruction.trim())
                val currentFiles = fileManager.listAllTextFiles(proj.id)
                val mem = projectMemory.value
                val result = aiService.modifyProjectWithChat(
                    project = proj,
                    currentFiles = currentFiles,
                    chatHistory = chatMessages.value,
                    userInstruction = instruction.trim(),
                    memory = mem
                )
                result.deletedFiles.forEach { fileManager.deletePath(proj.id, it) }
                result.updatedFiles.forEach { (rel, content) -> fileManager.writeFile(proj.id, rel, content) }

                val totalFiles = fileManager.countFiles(proj.id)
                repository.updateProject(proj.copy(fileCount = totalFiles.toLong()))

                // Update persistent AI Project Memory preserving prior features + architecture
                val mergedFeatures = ((mem?.preservedFeatures.orEmpty()) + result.addedFeatures).distinct().take(30)
                val mergedRoles = ((mem?.keyFileRoles.orEmpty()) + result.updatedFileRoles).distinct().take(40)
                val nextArch = result.updatedArchitectureSummary ?: mem?.architectureSummary.orEmpty().ifBlank { proj.description }
                repository.saveProjectMemory(
                    projectId = proj.id,
                    architectureSummary = nextArch,
                    preservedFeatures = mergedFeatures,
                    keyFileRoles = mergedRoles,
                    lastModifiedSummary = instruction.trim().take(200)
                )

                val touched = (result.updatedFiles.keys + result.deletedFiles).distinct().take(25)
                repository.addChatMessage(proj.id, ChatRole.MODEL, result.reply, touched)

                _openTabs.value = _openTabs.value.map { tab ->
                    val updatedContent = result.updatedFiles[tab.relativePath]
                    if (updatedContent != null) tab.copy(content = updatedContent, dirty = false) else tab
                }
                refreshWorkspaceState(proj)
                _aiTaskState.value = AiTaskState.Idle
                _statusBanner.value = "AI updated ${touched.size} file(s) & synced Project Memory"

                if (localSettings.value.githubAutoPushEnabled &&
                    gitHubService.hasToken() &&
                    localSettings.value.githubRepoOwner.isNotBlank() &&
                    localSettings.value.githubRepoName.isNotBlank() &&
                    _diagnostics.value.none { it.severity == DiagnosticSeverity.ERROR }
                ) {
                    pushProjectAndTriggerActionsInternal(
                        proj.copy(fileCount = totalFiles.toLong()),
                        "AI Edit: ${instruction.trim().take(72)}"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI chat modification failed", e)
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "AI modification failed.")
            }
        }
    }

    fun fixAllErrorsWithAi() {
        val proj = activeProject.value ?: return
        val currentIssues = _diagnostics.value
        if (currentIssues.isEmpty() && _lastBuildStatus.value != BuildStatus.FAILED) {
            _statusBanner.value = "No syntax or build errors detected."
            return
        }
        fixBuildErrorsWithAi(_lastTargetType.value)
    }

    fun fixBuildErrorsWithAi(retryTarget: BuildTargetType = _lastTargetType.value) {
        val proj = activeProject.value ?: return
        if (_bugFixPhase.value == BugFixPhase.ANALYZING_AND_PATCHING ||
            _bugFixPhase.value == BugFixPhase.REVALIDATING
        ) return

        viewModelScope.launch {
            _bugFixPhase.value = BugFixPhase.ANALYZING_AND_PATCHING
            _bugFixExplanation.value = null
            _bugFixSummary.value = "Reading build logs & analyzing problematic files..."
            try {
                // Create durable pre-fix backup so Undo AI Changes can revert safely
                val backupVersionId = createSnapshotInternal(
                    project = proj,
                    label = "Pre-AI Bug Fix Backup",
                    sourceKind = VersionSourceKind.PRE_FIX
                )
                _preFixBackupVersionId.value = backupVersionId

                val beforeFiles = fileManager.listAllTextFiles(proj.id)
                val logLines = _buildLogs.value.map { "[${it.level.name}] ${it.message}" }
                val diags = fileManager.analyzeProjectFiles(proj.id)

                val fixResult = aiService.analyzeAndFixBuildErrors(
                    project = proj,
                    currentFiles = beforeFiles,
                    buildLogs = logLines,
                    diagnostics = diags,
                    memory = projectMemory.value
                )

                val diffs = mutableListOf<ChangedFileDiff>()
                fixResult.deletedFiles.forEach { rel ->
                    val prev = beforeFiles[rel]
                    if (prev != null) {
                        fileManager.deletePath(proj.id, rel)
                        diffs.add(ChangedFileDiff(rel, prev, "", "DELETED"))
                    }
                }
                fixResult.updatedFiles.forEach { (rel, newBody) ->
                    val prev = beforeFiles[rel]
                    if (prev != newBody) {
                        fileManager.writeFile(proj.id, rel, newBody)
                        diffs.add(
                            ChangedFileDiff(
                                relativePath = rel,
                                previousContent = prev,
                                newContent = newBody,
                                changeType = if (prev == null) "CREATED" else "UPDATED"
                            )
                        )
                    }
                }
                _lastAiChangedFiles.value = diffs

                val totalFiles = fileManager.countFiles(proj.id)
                repository.updateProject(proj.copy(fileCount = totalFiles.toLong()))

                _openTabs.value = _openTabs.value.map { tab ->
                    val updated = fixResult.updatedFiles[tab.relativePath]
                    if (updated != null) tab.copy(content = updated, dirty = false) else tab
                }
                refreshWorkspaceState(proj)

                // Never claim fixed until checks/build actually pass!
                _bugFixPhase.value = BugFixPhase.REVALIDATING
                _bugFixSummary.value = "${fixResult.rootCauseSummary}\nApplied ${diffs.size} file change(s). Re-running build checks..."

                val settings = localSettings.value
                if (settings.buildWorkerUrl.isNotBlank()) {
                    // Re-run real Gradle build against remote worker
                    _isBuilding.value = true
                    _lastBuildStatus.value = BuildStatus.BUILDING
                    _buildLogs.value = _buildLogs.value + BuildLogEntry(
                        timestamp = "RETRY",
                        level = LogLevel.TASK,
                        message = "> Re-running Gradle build after AI Auto Bug Fix..."
                    )
                    val outcome = buildRunner.runBuildPipeline(
                        project = proj,
                        targetType = retryTarget,
                        workerUrl = settings.buildWorkerUrl,
                        workerToken = settings.buildWorkerToken,
                        onLog = { entry -> _buildLogs.value = _buildLogs.value + entry }
                    )
                    _isBuilding.value = false
                    _lastBuildStatus.value = outcome.status
                    _lastArtifactFile.value = outcome.artifactFile
                    repository.updateProject(proj.copy(lastBuildStatus = outcome.status.name))
                    refreshWorkspaceState(proj)

                    if (outcome.status == BuildStatus.SUCCESS) {
                        _bugFixPhase.value = BugFixPhase.VERIFIED_PASSED
                        _bugFixSummary.value = "Verified: ${fixResult.rootCauseSummary} — Gradle build passed (${outcome.summary})."
                        _statusBanner.value = "AI Auto Bug Fix verified: Gradle build succeeded!"
                    } else {
                        _bugFixPhase.value = BugFixPhase.FIX_FAILED_STILL_ERRORS
                        _bugFixSummary.value = "Patched ${diffs.size} file(s), but build still failed: ${outcome.summary}"
                        _statusBanner.value = "Build still has errors after AI patch — inspect logs or retry."
                    }
                } else {
                    // Run static + structure validation cleanly and report honest status
                    val postDiagnostics = fileManager.analyzeProjectFiles(proj.id)
                    val remainingErrors = postDiagnostics.filter { it.severity == DiagnosticSeverity.ERROR }
                    val qc = fileManager.runQualityControlChecks(proj, false, _lastArtifactFile.value, retryTarget)
                    _qualityReport.value = qc
                    if (remainingErrors.isEmpty() && !qc.hasBlockingErrors) {
                        _lastBuildStatus.value = BuildStatus.NEEDS_WORKER
                        _bugFixPhase.value = BugFixPhase.VERIFIED_PASSED
                        _bugFixSummary.value = "${fixResult.rootCauseSummary}\nLocal syntax & structure checks now pass (0 errors). Connect a Gradle worker to run full APK/AAB compilation."
                        _statusBanner.value = "AI patch passed local checks (0 errors)."
                    } else {
                        _lastBuildStatus.value = BuildStatus.FAILED
                        _bugFixPhase.value = BugFixPhase.FIX_FAILED_STILL_ERRORS
                        _bugFixSummary.value = "Patched ${diffs.size} file(s), but ${remainingErrors.size} error(s) remain."
                        _statusBanner.value = "${remainingErrors.size} error(s) still remain after patch."
                    }
                }
            } catch (e: CancellationException) {
                _isBuilding.value = false
                throw e
            } catch (e: Exception) {
                _isBuilding.value = false
                Log.e(TAG, "AI Auto Bug Fix failed", e)
                _bugFixPhase.value = BugFixPhase.FIX_FAILED_STILL_ERRORS
                _bugFixSummary.value = "Auto Bug Fix failed: ${e.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun explainLastBuildError() {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            val prevPhase = _bugFixPhase.value
            _bugFixPhase.value = BugFixPhase.EXPLAINING
            try {
                val logs = _buildLogs.value.map { "[${it.level.name}] ${it.message}" }
                val diags = fileManager.analyzeProjectFiles(proj.id)
                _bugFixExplanation.value = aiService.explainBuildError(proj, logs, diags)
                _bugFixPhase.value = prevPhase
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _bugFixPhase.value = prevPhase
                _statusBanner.value = e.localizedMessage ?: "Failed explaining error"
            }
        }
    }

    fun undoLastAiBugFix() {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            val backupId = _preFixBackupVersionId.value
            val diffs = _lastAiChangedFiles.value
            runCatching {
                if (!backupId.isNullOrBlank()) {
                    fileManager.restoreVersionSnapshotArchive(proj.id, backupId)
                } else if (diffs.isNotEmpty()) {
                    diffs.forEach { diff ->
                        if (diff.previousContent == null) {
                            fileManager.deletePath(proj.id, diff.relativePath)
                        } else {
                            fileManager.writeFile(proj.id, diff.relativePath, diff.previousContent)
                        }
                    }
                }
                val restoredFiles = fileManager.listAllTextFiles(proj.id)
                repository.updateProject(proj.copy(fileCount = restoredFiles.size.toLong()))
                _openTabs.value = _openTabs.value.map { tab ->
                    restoredFiles[tab.relativePath]?.let { tab.copy(content = it, dirty = false) } ?: tab
                }
                _lastAiChangedFiles.value = emptyList()
                _preFixBackupVersionId.value = null
                _bugFixPhase.value = BugFixPhase.IDLE
                _bugFixSummary.value = "Reverted last AI bug fix changes."
                refreshWorkspaceState(proj)
                _statusBanner.value = "Undid AI changes & restored previous project files"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to undo AI changes"
            }
        }
    }

    fun openFileInEditor(relativePath: String) {
        val proj = activeProject.value ?: return
        val existing = _openTabs.value.firstOrNull { it.relativePath == relativePath }
        if (existing != null) {
            _selectedTabPath.value = relativePath
            return
        }
        val content = fileManager.readFile(proj.id, relativePath)
        _openTabs.value = _openTabs.value + EditorTab(relativePath = relativePath, content = content)
        _selectedTabPath.value = relativePath
    }

    fun closeEditorTab(relativePath: String) {
        val next = _openTabs.value.filterNot { it.relativePath == relativePath }
        _openTabs.value = next
        if (_selectedTabPath.value == relativePath) {
            _selectedTabPath.value = next.lastOrNull()?.relativePath.orEmpty()
        }
    }

    fun updateActiveFileContent(newText: String) {
        val proj = activeProject.value ?: return
        val path = _selectedTabPath.value
        if (path.isBlank()) return
        _openTabs.value = _openTabs.value.map { tab ->
            if (tab.relativePath == path && tab.content != newText) {
                val updatedUndo = (tab.undoStack + tab.content).takeLast(30)
                tab.copy(
                    content = newText,
                    dirty = true,
                    undoStack = updatedUndo,
                    redoStack = emptyList()
                )
            } else {
                tab
            }
        }
        if (localSettings.value.autoSaveEnabled) {
            fileManager.writeFile(proj.id, path, newText)
            _diagnostics.value = fileManager.analyzeProjectFiles(proj.id)
            _previewUi.value = PreviewParser.parseFromProjectFiles(proj, fileManager.listAllTextFiles(proj.id))
        }
    }

    fun saveActiveFile() {
        val proj = activeProject.value ?: return
        val tab = _openTabs.value.firstOrNull { it.relativePath == _selectedTabPath.value } ?: return
        fileManager.writeFile(proj.id, tab.relativePath, tab.content)
        _openTabs.value = _openTabs.value.map {
            if (it.relativePath == tab.relativePath) it.copy(dirty = false) else it
        }
        refreshWorkspaceState(proj)
        _statusBanner.value = "Saved ${tab.relativePath}"
        triggerAutoPushIfReady(proj, "Update ${tab.relativePath}")
    }

    fun undoEditor() {
        val path = _selectedTabPath.value
        val tab = _openTabs.value.firstOrNull { it.relativePath == path } ?: return
        val prev = tab.undoStack.lastOrNull() ?: return
        _openTabs.value = _openTabs.value.map {
            if (it.relativePath == path) {
                it.copy(
                    content = prev,
                    dirty = true,
                    undoStack = it.undoStack.dropLast(1),
                    redoStack = (it.redoStack + it.content).takeLast(30)
                )
            } else it
        }
        activeProject.value?.let {
            if (localSettings.value.autoSaveEnabled) fileManager.writeFile(it.id, path, prev)
        }
    }

    fun redoEditor() {
        val path = _selectedTabPath.value
        val tab = _openTabs.value.firstOrNull { it.relativePath == path } ?: return
        val next = tab.redoStack.lastOrNull() ?: return
        _openTabs.value = _openTabs.value.map {
            if (it.relativePath == path) {
                it.copy(
                    content = next,
                    dirty = true,
                    undoStack = (it.undoStack + it.content).takeLast(30),
                    redoStack = it.redoStack.dropLast(1)
                )
            } else it
        }
        activeProject.value?.let {
            if (localSettings.value.autoSaveEnabled) fileManager.writeFile(it.id, path, next)
        }
    }

    fun formatActiveFile() {
        val tab = _openTabs.value.firstOrNull { it.relativePath == _selectedTabPath.value } ?: return
        val formatted = fileManager.formatCode(tab.relativePath, tab.content)
        updateActiveFileContent(formatted)
        _statusBanner.value = "Formatted ${tab.relativePath}"
    }

    fun replaceInActiveFile(find: String, replace: String): Int {
        if (find.isEmpty()) return 0
        val tab = _openTabs.value.firstOrNull { it.relativePath == _selectedTabPath.value } ?: return 0
        val count = tab.content.split(find).size - 1
        if (count > 0) {
            updateActiveFileContent(tab.content.replace(find, replace))
        }
        return count
    }

    fun aiGenerateCodeInActiveFile(instruction: String) {
        val proj = activeProject.value ?: return
        val tab = _openTabs.value.firstOrNull { it.relativePath == _selectedTabPath.value } ?: return
        if (instruction.isBlank()) return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("Generating code for ${tab.relativePath}...")
            try {
                val updated = aiService.generateCodeForEditor(
                    filePath = tab.relativePath,
                    currentCode = tab.content,
                    instruction = instruction.trim(),
                    language = CodeLanguage.fromRaw(proj.language)
                )
                updateActiveFileContent(updated)
                saveActiveFile()
                _aiTaskState.value = AiTaskState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "Code generation failed.")
            }
        }
    }

    fun aiExplainActiveFile() {
        val tab = _openTabs.value.firstOrNull { it.relativePath == _selectedTabPath.value } ?: return
        viewModelScope.launch {
            _aiTaskState.value = AiTaskState.Running("Analyzing ${tab.relativePath}...")
            try {
                val explanation = aiService.explainCode(tab.relativePath, tab.content)
                _aiExplanation.value = explanation
                _aiTaskState.value = AiTaskState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiTaskState.value = AiTaskState.Error(e.localizedMessage ?: "Code explanation failed.")
            }
        }
    }

    fun createNewFileOrFolder(relativePath: String, isFolder: Boolean) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            runCatching {
                if (isFolder) {
                    fileManager.createFolder(proj.id, relativePath)
                } else {
                    fileManager.createFile(proj.id, relativePath, "// Created in AI Code Studio\n")
                    openFileInEditor(relativePath.trim().trimStart('/'))
                }
                val count = fileManager.countFiles(proj.id)
                repository.updateProject(proj.copy(fileCount = count.toLong()))
                refreshWorkspaceState(proj)
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to create path"
            }
        }
    }

    fun renameFileOrFolder(oldRelativePath: String, newName: String) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            runCatching {
                val newRel = fileManager.renamePath(proj.id, oldRelativePath, newName)
                _openTabs.value = _openTabs.value.map {
                    if (it.relativePath == oldRelativePath) it.copy(relativePath = newRel) else it
                }
                if (_selectedTabPath.value == oldRelativePath) _selectedTabPath.value = newRel
                refreshWorkspaceState(proj)
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to rename"
            }
        }
    }

    fun deleteFileOrFolder(relativePath: String) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            runCatching {
                fileManager.deletePath(proj.id, relativePath)
                closeEditorTab(relativePath)
                val count = fileManager.countFiles(proj.id)
                repository.updateProject(proj.copy(fileCount = count.toLong()))
                refreshWorkspaceState(proj)
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to delete"
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId).onSuccess {
                fileManager.deleteProjectDirectory(projectId)
                fileManager.deleteAllVersionsForProject(projectId)
                if (_activeProjectId.value == projectId) _activeProjectId.value = ""
                refreshStorageTelemetry()
                _statusBanner.value = "Project deleted"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Delete failed"
            }
        }
    }

    fun duplicateProject(source: StudioProject, newName: String, newPackage: String) {
        viewModelScope.launch {
            val cleanName = newName.trim().ifBlank { "${source.name} Copy" }.take(60)
            val cleanPkg = LocalStudioRepository.sanitizePackageName(
                newPackage.ifBlank { "${source.packageName}.copy" }
            )
            val duplicatedMeta = source.copy(
                id = "",
                userId = "local_dev",
                name = cleanName,
                packageName = cleanPkg,
                lastBuildStatus = BuildStatus.IDLE.name,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            repository.createProject(duplicatedMeta).onSuccess { targetId ->
                runCatching {
                    val count = fileManager.duplicateProjectFiles(
                        sourceProjectId = source.id,
                        targetProjectId = targetId,
                        oldPackage = source.packageName,
                        newPackage = cleanPkg,
                        newAppName = cleanName
                    )
                    repository.updateProject(duplicatedMeta.copy(id = targetId, fileCount = count.toLong()))

                    val srcMem = projectMemory.value
                    repository.saveProjectMemory(
                        projectId = targetId,
                        architectureSummary = srcMem?.architectureSummary.orEmpty().ifBlank { duplicatedMeta.description },
                        preservedFeatures = srcMem?.preservedFeatures.orEmpty(),
                        keyFileRoles = srcMem?.keyFileRoles.orEmpty(),
                        lastModifiedSummary = "Duplicated from ${source.name}"
                    )
                    createSnapshotInternal(duplicatedMeta.copy(id = targetId), "Duplicated Baseline", VersionSourceKind.MANUAL, 1L)
                    selectProject(targetId)
                    _openTabs.value = emptyList()
                    _selectedTabPath.value = ""
                    refreshWorkspaceState(duplicatedMeta.copy(id = targetId))
                    _statusBanner.value = "Duplicated '${source.name}' -> '$cleanName' ($count files)"
                }.onFailure { err ->
                    repository.deleteProject(targetId)
                    fileManager.deleteProjectDirectory(targetId)
                    _statusBanner.value = err.message ?: "Failed duplicating project"
                }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed duplicating project"
            }
        }
    }

    fun renameProject(project: StudioProject, newName: String) {
        val cleanName = newName.trim().ifBlank { return }.take(60)
        viewModelScope.launch {
            val updated = project.copy(name = cleanName)
            repository.updateProject(updated).onSuccess {
                fileManager.renameProjectOnDisk(project.id, cleanName)
                if (activeProject.value?.id == project.id) {
                    refreshWorkspaceState(updated)
                }
                _statusBanner.value = "Renamed project to '$cleanName'"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Rename failed"
            }
        }
    }

    private suspend fun createSnapshotInternal(
        project: StudioProject,
        label: String,
        sourceKind: VersionSourceKind,
        explicitVersionNumber: Long? = null
    ): String? {
        return runCatching {
            val verId = "v_${System.currentTimeMillis()}_${(100..999).random()}"
            val bytes = fileManager.saveVersionSnapshotArchive(project.id, verId)
            val fileCount = fileManager.countFiles(project.id)
            val nextNum = explicitVersionNumber ?: ((projectVersions.value.maxOfOrNull { it.versionNumber } ?: 0L) + 1L)
            repository.createProjectVersion(
                projectId = project.id,
                versionId = verId,
                versionNumber = nextNum,
                label = label,
                sourceKind = sourceKind,
                fileCount = fileCount,
                sizeBytes = bytes
            ).getOrThrow()
            refreshStorageTelemetry()
            verId
        }.getOrNull()
    }

    fun saveManualVersionSnapshot(label: String) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            val verId = createSnapshotInternal(
                project = proj,
                label = label.trim().ifBlank { "Manual Checkpoint" },
                sourceKind = VersionSourceKind.MANUAL
            )
            _statusBanner.value = if (verId != null) {
                "Saved project version snapshot"
            } else {
                "Failed saving version snapshot"
            }
        }
    }

    fun restoreProjectVersion(version: ProjectVersionMeta) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            runCatching {
                createSnapshotInternal(
                    project = proj,
                    label = "Backup before restoring v${version.versionNumber}",
                    sourceKind = VersionSourceKind.RESTORE
                )
                val restoredCount = fileManager.restoreVersionSnapshotArchive(proj.id, version.id)
                val allFiles = fileManager.listAllTextFiles(proj.id)
                repository.updateProject(proj.copy(fileCount = restoredCount.toLong()))
                _openTabs.value = _openTabs.value.mapNotNull { tab ->
                    allFiles[tab.relativePath]?.let { tab.copy(content = it, dirty = false) }
                }
                refreshWorkspaceState(proj)
                _statusBanner.value = "Restored version v${version.versionNumber} (${version.label})"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to restore version archive"
            }
        }
    }

    fun deleteProjectVersion(version: ProjectVersionMeta) {
        viewModelScope.launch {
            repository.deleteProjectVersion(version.id).onSuccess {
                fileManager.deleteVersionSnapshotArchive(version.projectId, version.id)
                refreshStorageTelemetry()
                _statusBanner.value = "Deleted version v${version.versionNumber}"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed deleting version"
            }
        }
    }

    fun addPreservedFeature(feature: String) {
        val proj = activeProject.value ?: return
        val clean = feature.trim().take(120)
        if (clean.isBlank()) return
        viewModelScope.launch {
            val mem = projectMemory.value
            val updatedFeatures = (mem?.preservedFeatures.orEmpty() + clean).distinct().take(30)
            repository.saveProjectMemory(
                projectId = proj.id,
                architectureSummary = mem?.architectureSummary.orEmpty().ifBlank { proj.description },
                preservedFeatures = updatedFeatures,
                keyFileRoles = mem?.keyFileRoles.orEmpty(),
                lastModifiedSummary = "Pinned feature to AI memory: $clean"
            )
            _statusBanner.value = "Added '$clean' to AI Project Memory"
        }
    }

    fun exportProjectZipToUri(uri: Uri) {
        val proj = activeProject.value ?: return
        val ok = runCatching { fileManager.exportProjectToUri(proj.id, uri) }.getOrDefault(false)
        _statusBanner.value = if (ok) "Exported ${proj.name}.zip" else "ZIP export failed"
    }

    fun shareProjectZip() {
        val proj = activeProject.value ?: return
        val zipFile = fileManager.exportProjectToZipFile(proj.id, proj.name)
        buildRunner.shareArtifact(zipFile)
    }

    fun importProjectZipFromUri(uri: Uri, projectName: String) {
        viewModelScope.launch {
            val cleanName = projectName.trim().ifBlank { "ImportedApp" }
            val proj = StudioProject(
                userId = "local_dev",
                name = cleanName,
                packageName = LocalStudioRepository.sanitizePackageName("com.studio.$cleanName"),
                description = "Imported Android Studio ZIP project",
                language = CodeLanguage.KOTLIN.name,
                templateId = "imported_zip"
            )
            repository.createProject(proj).onSuccess { newId ->
                runCatching {
                    val count = fileManager.importZipFromUri(newId, uri)
                    val importedProj = proj.copy(id = newId, fileCount = count.toLong())
                    repository.updateProject(importedProj)
                    val importedFiles = fileManager.listAllTextFiles(newId)
                    createSnapshotInternal(importedProj, "Imported ZIP Baseline", VersionSourceKind.IMPORT, 1L)
                    repository.saveProjectMemory(
                        projectId = newId,
                        architectureSummary = "Imported Android project '$cleanName' ($count files).",
                        preservedFeatures = listOf("Imported Existing Source"),
                        keyFileRoles = importedFiles.keys.take(15).map { "$it: Imported file" },
                        lastModifiedSummary = "Imported from ZIP archive"
                    )
                    selectProject(newId)
                    refreshWorkspaceState(importedProj)
                    _statusBanner.value = "Imported $count files into '$cleanName'"
                }.onFailure { err ->
                    repository.deleteProject(newId)
                    fileManager.deleteProjectDirectory(newId)
                    _statusBanner.value = "ZIP import blocked: ${err.message}"
                }
            }
        }
    }

    fun updateProjectSettings(
        name: String,
        packageName: String,
        language: CodeLanguage,
        minSdk: Int,
        targetSdk: Int,
        versionCode: Int,
        versionName: String,
        primaryHex: String,
        secondaryHex: String,
        splashEnabled: Boolean
    ) {
        val proj = activeProject.value ?: return
        val updated = proj.copy(
            name = name.trim().ifBlank { proj.name },
            packageName = LocalStudioRepository.sanitizePackageName(packageName),
            language = language.name,
            minSdk = minSdk.toLong().coerceIn(21L, 36L),
            targetSdk = targetSdk.toLong().coerceIn(24L, 36L),
            versionCode = versionCode.toLong().coerceAtLeast(1L),
            versionName = versionName.trim().ifBlank { "1.0.0" },
            primaryColorHex = LocalStudioRepository.normalizeHex(primaryHex, proj.primaryColorHex),
            secondaryColorHex = LocalStudioRepository.normalizeHex(secondaryHex, proj.secondaryColorHex),
            splashEnabled = splashEnabled
        )
        viewModelScope.launch {
            repository.updateProject(updated).onSuccess {
                // Sync updated manifest/strings/colors/gradle metadata on disk
                syncMetadataFilesOnDisk(updated)
                refreshWorkspaceState(updated)
                _statusBanner.value = "Saved app settings for ${updated.name}"
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed updating settings"
            }
        }
    }

    private fun syncMetadataFilesOnDisk(project: StudioProject) {
        val stringsPath = "app/src/main/res/values/strings.xml"
        val currentStrings = fileManager.readFile(project.id, stringsPath)
        if (currentStrings.isNotBlank()) {
            val updatedStrings = currentStrings.replace(
                Regex("""<string\s+name="app_name">[^<]*</string>"""),
                """<string name="app_name">${project.name}</string>"""
            )
            fileManager.writeFile(project.id, stringsPath, updatedStrings)
        }
        val colorsPath = "app/src/main/res/values/colors.xml"
        val currentColors = fileManager.readFile(project.id, colorsPath)
        if (currentColors.isNotBlank()) {
            val updatedColors = currentColors
                .replace(
                    Regex("""<color\s+name="color_primary">[^<]*</color>"""),
                    """<color name="color_primary">${project.primaryColorHex}</color>"""
                )
                .replace(
                    Regex("""<color\s+name="color_secondary">[^<]*</color>"""),
                    """<color name="color_secondary">${project.secondaryColorHex}</color>"""
                )
            fileManager.writeFile(project.id, colorsPath, updatedColors)
        }
    }

    fun togglePreviewOrientation() {
        _previewLandscape.value = !_previewLandscape.value
    }

    fun setPreviewDeviceSize(size: PreviewDeviceSize) {
        _previewDeviceSize.value = size
    }

    fun refreshPreview() {
        refreshWorkspaceState()
        _statusBanner.value = "Preview refreshed from source files"
    }

    fun startBuild(targetType: BuildTargetType) {
        val proj = activeProject.value ?: return
        if (_isBuilding.value) return
        _lastTargetType.value = targetType
        activeBuildJob = viewModelScope.launch {
            _isBuilding.value = true
            _lastBuildStatus.value = BuildStatus.BUILDING
            _buildLogs.value = emptyList()
            val buildId = repository.createBuildRecord(
                projectId = proj.id,
                targetType = targetType,
                status = BuildStatus.BUILDING,
                durationMs = 0L,
                summary = "Starting ${targetType.displayName}..."
            ).getOrNull()

            try {
                val settings = localSettings.value
                val outcome = buildRunner.runBuildPipeline(
                    project = proj,
                    targetType = targetType,
                    workerUrl = settings.buildWorkerUrl,
                    workerToken = settings.buildWorkerToken,
                    onLog = { entry ->
                        _buildLogs.value = _buildLogs.value + entry
                    }
                )
                _lastBuildStatus.value = outcome.status
                _lastArtifactFile.value = outcome.artifactFile
                if (buildId != null) {
                    repository.updateBuildRecord(
                        buildId = buildId,
                        status = outcome.status,
                        durationMs = outcome.durationMs,
                        summary = outcome.summary,
                        artifactPath = outcome.artifactFile?.absolutePath
                    )
                }
                repository.updateProject(proj.copy(lastBuildStatus = outcome.status.name))
                _qualityReport.value = fileManager.runQualityControlChecks(
                    project = proj,
                    workerConfigured = settings.buildWorkerUrl.isNotBlank(),
                    lastArtifactFile = outcome.artifactFile,
                    lastTargetType = targetType
                )
            } catch (e: CancellationException) {
                _lastBuildStatus.value = BuildStatus.CANCELLED
                if (buildId != null) {
                    repository.updateBuildRecord(
                        buildId = buildId,
                        status = BuildStatus.CANCELLED,
                        durationMs = 0L,
                        summary = "Build cancelled by user."
                    )
                }
            } finally {
                _isBuilding.value = false
            }
        }
    }

    fun cancelBuild() {
        viewModelScope.launch {
            buildRunner.cancelActiveBuild()
            activeBuildJob?.cancel()
            _isBuilding.value = false
            _lastBuildStatus.value = BuildStatus.CANCELLED
            _buildLogs.value = _buildLogs.value + BuildLogEntry(
                timestamp = "CANCEL",
                level = LogLevel.WARN,
                message = "Build cancelled by user."
            )
        }
    }

    fun clearBuildLogs() {
        _buildLogs.value = emptyList()
    }

    fun installBuiltApk() {
        val file = _lastArtifactFile.value ?: return
        buildRunner.launchPackageInstaller(file)
            .onSuccess { status ->
                _statusBanner.value = if (status == "PERMISSION_REQUIRED") {
                    "Enable 'Install unknown apps' for AI Code Studio, then tap Install APK again."
                } else {
                    "Opened Android Package Installer for ${file.name}"
                }
            }
            .onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to launch installer"
            }
    }

    fun importAndVerifyLocalApk(uri: Uri) {
        val projName = activeProject.value?.name ?: "App"
        buildRunner.stageAndVerifyLocalApk(uri, projName)
            .onSuccess { file ->
                _lastArtifactFile.value = file
                _lastBuildStatus.value = BuildStatus.SUCCESS
                _buildLogs.value = _buildLogs.value + BuildLogEntry(
                    timestamp = "VERIFY",
                    level = LogLevel.SUCCESS,
                    message = "Verified real APK: ${file.name} (${file.length() / 1024} KB)"
                )
                _statusBanner.value = "Verified ${file.name}. Ready to install."
            }
            .onFailure { err ->
                _statusBanner.value = err.message ?: "Invalid APK file"
            }
    }

    fun shareBuiltArtifact() {
        _lastArtifactFile.value?.let { buildRunner.shareArtifact(it) }
    }

    fun generateKeystore(
        alias: String,
        storePass: String,
        keyPass: String,
        cn: String,
        org: String,
        cc: String
    ) {
        viewModelScope.launch {
            runCatching {
                val res = signingManager.generatePkcs12Keystore(alias, storePass, keyPass, cn, org, cc)
                repository.saveSigningConfigMeta(res.alias, res.keystoreType, res.subjectDn, true)
                _statusBanner.value = res.message
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Keystore generation failed"
            }
        }
    }

    fun importKeystore(uri: Uri, alias: String, storePass: String, keyPass: String) {
        viewModelScope.launch {
            runCatching {
                val res = signingManager.importKeystoreFromUri(uri, alias, storePass, keyPass)
                repository.saveSigningConfigMeta(res.alias, res.keystoreType, res.subjectDn, true)
                _statusBanner.value = res.message
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Keystore import failed"
            }
        }
    }

    fun saveWorkerConfig(url: String, token: String) {
        viewModelScope.launch {
            preferences.setBuildWorkerConfig(url, token)
            repository.updateUserSettings(
                CodeLanguage.fromRaw(userProfile.value?.preferredLanguage),
                url.ifBlank { null }
            )
            _statusBanner.value = if (url.isBlank()) "Cleared build worker URL" else "Saved build worker endpoint"
        }
    }

    fun updateEditorPreferences(fontSizeSp: Int, autoSave: Boolean, wordWrap: Boolean) {
        viewModelScope.launch {
            preferences.setEditorPreferences(fontSizeSp, autoSave, wordWrap)
        }
    }

    fun hasLocalSigningKeystore(): Boolean = signingManager.hasActiveKeystore()
    fun getSavedSigningAlias(): String = signingManager.getSavedAlias()

    fun connectGitHubToken(tokenInput: String) {
        val clean = tokenInput.trim()
        if (clean.isBlank()) {
            _statusBanner.value = "Paste a GitHub Personal Access Token (repo + workflow scopes)."
            return
        }
        viewModelScope.launch {
            _githubBusy.value = true
            _githubStatusDetail.value = "Verifying GitHub token..."
            gitHubService.verifyTokenAndFetchUser(clean)
                .onSuccess { user ->
                    gitHubService.saveToken(clean)
                    _githubTokenConfigured.value = true
                    _githubUser.value = user
                    preferences.setGitHubUser(user.login, user.avatarUrl)
                    val repos = gitHubService.listRepositories(clean).getOrDefault(emptyList())
                    _githubRepos.value = repos
                    val currentOwner = localSettings.value.githubRepoOwner
                    val currentRepo = localSettings.value.githubRepoName
                    if (currentOwner.isBlank() || currentRepo.isBlank()) {
                        repos.firstOrNull { it.name.equals("ai-code-studio", ignoreCase = true) }?.let { matched ->
                            preferences.setGitHubRepository(matched.ownerLogin, matched.name, matched.htmlUrl, matched.defaultBranch)
                        }
                    }
                    refreshGitHubStatus()
                    _statusBanner.value = "Connected GitHub account @${user.login}"
                }
                .onFailure { err ->
                    _githubPhase.value = GitHubWorkflowPhase.ERROR
                    _githubStatusDetail.value = err.message ?: "GitHub verification failed"
                    _statusBanner.value = err.message ?: "GitHub token verification failed"
                }
            _githubBusy.value = false
        }
    }

    fun disconnectGitHub() {
        activeGitHubJob?.cancel()
        gitHubService.clearToken()
        _githubTokenConfigured.value = false
        _githubUser.value = null
        _githubRepos.value = emptyList()
        _githubCommits.value = emptyList()
        _githubWorkflowRuns.value = emptyList()
        _githubArtifacts.value = emptyList()
        _githubDownloadedApk.value = null
        _githubDownloadedAab.value = null
        _githubDownloadedSourceZip.value = null
        _githubSigningStatus.value = null
        _githubErrors.value = emptyList()
        _githubPhase.value = GitHubWorkflowPhase.IDLE
        _githubStatusDetail.value = "GitHub disconnected"
        viewModelScope.launch {
            preferences.clearGitHubConfig()
        }
        _statusBanner.value = "Disconnected GitHub account"
    }

    fun createOrSelectGitHubRepo(repoName: String = "ai-code-studio", isPrivate: Boolean = true) {
        val token = gitHubService.getToken()
        if (token.isNullOrBlank()) {
            _statusBanner.value = "Connect your GitHub Personal Access Token first."
            return
        }
        viewModelScope.launch {
            _githubBusy.value = true
            _githubStatusDetail.value = "Creating/linking repository '$repoName'..."
            val ownerHint = _githubUser.value?.login ?: localSettings.value.githubUsername
            gitHubService.createOrGetRepository(
                token = token,
                ownerHint = ownerHint,
                repoName = repoName,
                description = activeProject.value?.description?.ifBlank { "Android project built with AI Code Studio" }
                    ?: "Android project built with AI Code Studio",
                isPrivate = isPrivate
            ).onSuccess { repo ->
                preferences.setGitHubRepository(repo.ownerLogin, repo.name, repo.htmlUrl, repo.defaultBranch)
                val updatedRepos = gitHubService.listRepositories(token).getOrDefault(_githubRepos.value)
                _githubRepos.value = updatedRepos
                refreshGitHubStatus()
                _statusBanner.value = "Linked repository ${repo.fullName}"
            }.onFailure { err ->
                _githubPhase.value = GitHubWorkflowPhase.ERROR
                _githubStatusDetail.value = err.message ?: "Failed creating GitHub repository"
                _statusBanner.value = err.message ?: "Failed creating GitHub repository"
            }
            _githubBusy.value = false
        }
    }

    fun selectExistingGitHubRepo(repo: GitHubRepo) {
        viewModelScope.launch {
            preferences.setGitHubRepository(repo.ownerLogin, repo.name, repo.htmlUrl, repo.defaultBranch)
            refreshGitHubStatus()
            _statusBanner.value = "Selected GitHub repository ${repo.fullName}"
        }
    }

    fun setGitHubAutoPush(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setGitHubAutoPush(enabled)
            _statusBanner.value = if (enabled) {
                "Auto-push & GitHub Actions build enabled for AI changes"
            } else {
                "Auto-push to GitHub disabled"
            }
        }
    }

    fun refreshGitHubStatus() {
        val token = gitHubService.getToken() ?: return
        viewModelScope.launch {
            _githubBusy.value = true
            runCatching {
                if (_githubUser.value == null) {
                    gitHubService.verifyTokenAndFetchUser(token).onSuccess { u ->
                        _githubUser.value = u
                        preferences.setGitHubUser(u.login, u.avatarUrl)
                    }
                }
                if (_githubRepos.value.isEmpty()) {
                    gitHubService.listRepositories(token).onSuccess { _githubRepos.value = it }
                }
                val settings = localSettings.value
                val owner = settings.githubRepoOwner
                val repo = settings.githubRepoName
                val branch = settings.githubBranch.ifBlank { "main" }
                if (owner.isNotBlank() && repo.isNotBlank()) {
                    gitHubService.fetchCommitHistory(token, owner, repo, branch)
                        .onSuccess { _githubCommits.value = it }
                    val secretStatus = gitHubService.checkSigningSecrets(token, owner, repo)
                    _githubSigningStatus.value = secretStatus

                    val runs = gitHubService.fetchWorkflowRuns(token, owner, repo).getOrDefault(emptyList())
                    _githubWorkflowRuns.value = runs
                    val latest = runs.firstOrNull()
                    if (latest != null) {
                        syncStateFromWorkflowRun(token, owner, repo, latest)
                    } else {
                        _githubPhase.value = GitHubWorkflowPhase.IDLE
                        _githubStatusDetail.value = "No GitHub Actions runs recorded yet. Tap Push & Build on GitHub."
                    }
                }
            }.onFailure { err ->
                _githubStatusDetail.value = err.message ?: "Unable to refresh GitHub status"
            }
            _githubBusy.value = false
        }
    }

    private suspend fun syncStateFromWorkflowRun(
        token: String,
        owner: String,
        repo: String,
        latest: GitHubWorkflowRun
    ) {
        when (latest.status) {
            "completed" -> {
                if (latest.conclusion == "success") {
                    _githubErrors.value = emptyList()
                    val artifacts = gitHubService.fetchRunArtifacts(token, owner, repo, latest.id).getOrDefault(emptyList())
                    _githubArtifacts.value = artifacts
                    _githubPhase.value = GitHubWorkflowPhase.COMPLETED_SUCCESS
                    _githubStatusDetail.value = if (artifacts.isNotEmpty()) {
                        "GitHub Actions build passed (${latest.headSha.take(7)}). ${artifacts.size} artifact bundle(s) ready."
                    } else {
                        "GitHub Actions build passed (${latest.headSha.take(7)})."
                    }
                } else {
                    val errors = gitHubService.fetchRunFailedSteps(token, owner, repo, latest.id)
                    _githubErrors.value = errors
                    _githubArtifacts.value = emptyList()
                    _githubPhase.value = GitHubWorkflowPhase.COMPLETED_FAILURE
                    _githubStatusDetail.value = "GitHub Actions run ended with '${latest.conclusion ?: "failure"}'."
                }
            }
            "queued", "in_progress", "waiting", "pending" -> {
                _githubErrors.value = emptyList()
                _githubPhase.value = GitHubWorkflowPhase.RUNNING
                _githubStatusDetail.value = "GitHub Actions ${latest.status} (${latest.headSha.take(7)})..."
            }
            else -> {
                _githubPhase.value = GitHubWorkflowPhase.IDLE
                _githubStatusDetail.value = "Workflow status: ${latest.status}"
            }
        }
    }

    private fun triggerAutoPushIfReady(proj: StudioProject, commitMessage: String) {
        val settings = localSettings.value
        if (!settings.githubAutoPushEnabled ||
            !gitHubService.hasToken() ||
            settings.githubRepoOwner.isBlank() ||
            settings.githubRepoName.isBlank() ||
            _githubBusy.value
        ) {
            return
        }
        val blockingErrors = fileManager.analyzeProjectFiles(proj.id).count { it.severity == DiagnosticSeverity.ERROR }
        if (blockingErrors > 0) return

        activeGitHubJob?.cancel()
        activeGitHubJob = viewModelScope.launch {
            pushProjectAndTriggerActionsInternal(proj, commitMessage)
        }
    }

    fun pushActiveProjectAndTriggerActions(commitMessage: String = "") {
        val proj = activeProject.value ?: return
        activeGitHubJob?.cancel()
        activeGitHubJob = viewModelScope.launch {
            pushProjectAndTriggerActionsInternal(proj, commitMessage)
        }
    }

    private suspend fun pushProjectAndTriggerActionsInternal(
        proj: StudioProject,
        commitMessage: String = ""
    ) {
        val token = gitHubService.getToken()
        val settings = localSettings.value
        val owner = settings.githubRepoOwner
        val repo = settings.githubRepoName
        val branch = settings.githubBranch.ifBlank { "main" }

        if (token.isNullOrBlank() || owner.isBlank() || repo.isBlank()) {
            _githubPhase.value = GitHubWorkflowPhase.ERROR
            _githubStatusDetail.value = "Connect GitHub token and select/create a repository in Profile -> GitHub Integration."
            _statusBanner.value = "GitHub authorization or repository missing — configure in Profile."
            return
        }

        _githubBusy.value = true
        _githubErrors.value = emptyList()

        try {
            // Step 1: Validate workspace files & ensure GitHub Actions workflow files exist
            _githubPhase.value = GitHubWorkflowPhase.VALIDATING
            _githubStatusDetail.value = "Validating project files & preparing workflow..."
            val supportFiles = ProjectTemplates.githubWorkflowSupportFiles(
                appName = proj.name,
                description = proj.description.ifBlank { "Android app built in AI Code Studio" }
            )
            supportFiles.forEach { (rel, content) ->
                if (fileManager.readFile(proj.id, rel).isBlank()) {
                    fileManager.writeFile(proj.id, rel, content)
                }
            }

            val diags = fileManager.analyzeProjectFiles(proj.id)
            val blocking = diags.filter { it.severity == DiagnosticSeverity.ERROR }
            if (blocking.isNotEmpty()) {
                _githubPhase.value = GitHubWorkflowPhase.ERROR
                _githubStatusDetail.value = "Push halted: ${blocking.size} syntax/structure error(s) found. Run Fix with AI first."
                _statusBanner.value = "GitHub push blocked by ${blocking.size} code error(s)."
                return
            }

            // Step 2: Push all source files to GitHub
            _githubPhase.value = GitHubWorkflowPhase.PUSHING
            _githubStatusDetail.value = "Pushing ${fileManager.countFiles(proj.id)} files to $owner/$repo ($branch)..."
            val allFiles = fileManager.listAllTextFiles(proj.id)
            val msg = commitMessage.trim().ifBlank { "Build ${proj.name} v${proj.versionName} (${proj.versionCode})" }
            val pushOutcome = gitHubService.pushProjectFiles(
                token = token,
                owner = owner,
                repo = repo,
                branch = branch,
                commitMessage = msg,
                files = allFiles
            ).getOrThrow()

            gitHubService.fetchCommitHistory(token, owner, repo, branch)
                .onSuccess { _githubCommits.value = it }
            _githubSigningStatus.value = gitHubService.checkSigningSecrets(token, owner, repo)

            // Step 3: Ensure GitHub Actions workflow is triggered for this commit
            _githubPhase.value = GitHubWorkflowPhase.TRIGGERING
            _githubStatusDetail.value = "Pushed ${pushOutcome.pushedFileCount} files (${pushOutcome.commitSha.take(7)}). Waiting for GitHub Actions..."
            kotlinx.coroutines.delay(2500L)

            var runs = gitHubService.fetchWorkflowRuns(token, owner, repo).getOrDefault(emptyList())
            var targetRun = runs.firstOrNull { it.headSha == pushOutcome.commitSha }
            if (targetRun == null) {
                // Explicitly dispatch if push trigger is delayed or branch differed
                gitHubService.triggerWorkflowDispatch(token, owner, repo, GitHubService.WORKFLOW_FILE, branch)
                kotlinx.coroutines.delay(2500L)
                runs = gitHubService.fetchWorkflowRuns(token, owner, repo).getOrDefault(emptyList())
                targetRun = runs.firstOrNull { it.headSha == pushOutcome.commitSha } ?: runs.firstOrNull()
            }

            val initialRun = targetRun ?: run {
                _githubPhase.value = GitHubWorkflowPhase.RUNNING
                _githubStatusDetail.value = "Pushed commit ${pushOutcome.commitSha.take(7)}. Workflow queued — tap Refresh shortly."
                return
            }

            // Step 4: Poll workflow until real completion (up to ~8 minutes)
            _githubWorkflowRuns.value = runs
            _githubPhase.value = GitHubWorkflowPhase.RUNNING
            var currentRun: GitHubWorkflowRun = initialRun
            var attempts = 0
            while (currentRun.status != "completed" && attempts < 80) {
                _githubStatusDetail.value = "GitHub Actions ${currentRun.status} (#${currentRun.id}) — building APK & AAB..."
                kotlinx.coroutines.delay(6000L)
                attempts++
                val refreshed = gitHubService.fetchWorkflowRuns(token, owner, repo).getOrDefault(emptyList())
                if (refreshed.isNotEmpty()) {
                    _githubWorkflowRuns.value = refreshed
                    currentRun = refreshed.firstOrNull { it.id == initialRun.id } ?: refreshed.first()
                }
            }

            if (currentRun.status != "completed") {
                _githubStatusDetail.value = "Build still running on GitHub Actions (#${currentRun.id}). Tap Refresh to check progress."
                return
            }

            syncStateFromWorkflowRun(token, owner, repo, currentRun)
            if (currentRun.conclusion == "success") {
                _statusBanner.value = "GitHub Actions built ${proj.name} successfully! Artifacts ready."
            } else {
                _statusBanner.value = "GitHub Actions build failed (${currentRun.conclusion}). Inspect errors in Build Center."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _githubPhase.value = GitHubWorkflowPhase.ERROR
            _githubStatusDetail.value = e.message ?: "GitHub workflow error"
            _statusBanner.value = e.message ?: "GitHub workflow failed"
        } finally {
            _githubBusy.value = false
        }
    }

    fun downloadGitHubArtifact(artifact: GitHubArtifact) {
        val token = gitHubService.getToken()
        if (token.isNullOrBlank()) {
            _statusBanner.value = "Connect GitHub token first."
            return
        }
        viewModelScope.launch {
            _githubBusy.value = true
            _githubStatusDetail.value = "Downloading & verifying ${artifact.name}..."
            gitHubService.downloadAndExtractArtifact(token, artifact)
                .onSuccess { extracted ->
                    _githubDownloadedApk.value = extracted.apkFile
                    _githubDownloadedAab.value = extracted.aabFile
                    if (extracted.apkFile != null) {
                        _lastArtifactFile.value = extracted.apkFile
                        _lastBuildStatus.value = BuildStatus.SUCCESS
                    } else if (extracted.aabFile != null) {
                        _lastArtifactFile.value = extracted.aabFile
                        _lastBuildStatus.value = BuildStatus.SUCCESS
                    }
                    refreshWorkspaceState()
                    val summary = buildString {
                        extracted.apkFile?.let { append("APK: ${it.name} (${it.length() / 1024} KB) ") }
                        extracted.aabFile?.let { append("AAB: ${it.name} (${it.length() / 1024} KB)") }
                    }.trim()
                    _githubStatusDetail.value = "Downloaded & verified -> $summary"
                    _statusBanner.value = "GitHub artifact ready: $summary"
                }
                .onFailure { err ->
                    _githubStatusDetail.value = err.message ?: "Artifact download failed"
                    _statusBanner.value = err.message ?: "Artifact download failed"
                }
            _githubBusy.value = false
        }
    }

    fun downloadGitHubSourceZip() {
        val token = gitHubService.getToken()
        val settings = localSettings.value
        val owner = settings.githubRepoOwner
        val repo = settings.githubRepoName
        val branch = settings.githubBranch.ifBlank { "main" }
        if (token.isNullOrBlank() || owner.isBlank() || repo.isBlank()) {
            _statusBanner.value = "Connect GitHub token and select a repository first."
            return
        }
        viewModelScope.launch {
            _githubBusy.value = true
            _githubStatusDetail.value = "Downloading $owner/$repo ($branch) source ZIP..."
            gitHubService.downloadRepositorySourceZip(token, owner, repo, branch)
                .onSuccess { zipFile ->
                    _githubDownloadedSourceZip.value = zipFile
                    _githubStatusDetail.value = "Source ZIP ready: ${zipFile.name} (${zipFile.length() / 1024} KB)"
                    _statusBanner.value = "Downloaded ${zipFile.name} (${zipFile.length() / 1024} KB)"
                    buildRunner.shareArtifact(zipFile)
                }
                .onFailure { err ->
                    _githubStatusDetail.value = err.message ?: "Source ZIP download failed"
                    _statusBanner.value = err.message ?: "Source ZIP download failed"
                }
            _githubBusy.value = false
        }
    }

    fun installDownloadedGitHubApk() {
        val apk = _githubDownloadedApk.value ?: _lastArtifactFile.value ?: return
        buildRunner.launchPackageInstaller(apk)
            .onSuccess { status ->
                _statusBanner.value = if (status == "PERMISSION_REQUIRED") {
                    "Enable 'Install unknown apps' for AI Code Studio, then tap Install APK again."
                } else {
                    "Opened Android Package Installer for ${apk.name}"
                }
            }
            .onFailure { err ->
                _statusBanner.value = err.message ?: "Unable to launch installer"
            }
    }

    fun shareDownloadedGitHubFile(file: File) {
        buildRunner.shareArtifact(file)
    }
}
