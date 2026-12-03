package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.StudioPreferences
import com.example.data.AiStudioService
import com.example.data.FirestoreStudioRepository
import com.example.data.GitHubService
import com.example.data.GradleBuildRunner
import com.example.data.ProjectFileManager
import com.example.data.SigningManager
import com.example.ui.screens.AiBuilderScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CodeEditorScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LivePreviewAndBuildScreen
import com.example.ui.screens.ProfileAndSettingsScreen
import com.example.ui.screens.ProjectsAndTemplatesScreen
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object StudioRoutes {
    const val HOME = "home"
    const val PROJECTS = "projects"
    const val AI_BUILDER = "ai_builder"
    const val EDITOR = "editor"
    const val PROFILE = "profile"
    const val PREVIEW_BUILD = "preview_build"
}

private data class BottomNavDest(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val tag: String
)

@Composable
fun StudioAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedStudioShell(currentUserId = user.uid)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedStudioShell(currentUserId: String) {
    val studioViewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val fileManager = ProjectFileManager(app)
                val signingManager = SigningManager(app)
                val buildRunner = GradleBuildRunner(app, fileManager, signingManager)
                StudioViewModel(
                    appContext = app,
                    repository = FirestoreStudioRepository(db),
                    fileManager = fileManager,
                    aiService = AiStudioService(),
                    signingManager = signingManager,
                    buildRunner = buildRunner,
                    gitHubService = GitHubService(app, buildRunner),
                    preferences = StudioPreferences(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: StudioRoutes.HOME

    val projectsState by studioViewModel.projectsState.collectAsStateWithLifecycle()
    val activeProject by studioViewModel.activeProject.collectAsStateWithLifecycle()
    val activeProjectId by studioViewModel.activeProjectId.collectAsStateWithLifecycle()
    val userProfile by studioViewModel.userProfile.collectAsStateWithLifecycle()
    val localSettings by studioViewModel.localSettings.collectAsStateWithLifecycle()
    val fileTree by studioViewModel.fileTree.collectAsStateWithLifecycle()
    val openTabs by studioViewModel.openTabs.collectAsStateWithLifecycle()
    val selectedTabPath by studioViewModel.selectedTabPath.collectAsStateWithLifecycle()
    val diagnostics by studioViewModel.diagnostics.collectAsStateWithLifecycle()
    val chatMessages by studioViewModel.chatMessages.collectAsStateWithLifecycle()
    val aiTaskState by studioViewModel.aiTaskState.collectAsStateWithLifecycle()
    val aiExplanation by studioViewModel.aiExplanation.collectAsStateWithLifecycle()
    val previewUi by studioViewModel.previewUi.collectAsStateWithLifecycle()
    val previewLandscape by studioViewModel.previewLandscape.collectAsStateWithLifecycle()
    val previewDeviceSize by studioViewModel.previewDeviceSize.collectAsStateWithLifecycle()
    val buildLogs by studioViewModel.buildLogs.collectAsStateWithLifecycle()
    val isBuilding by studioViewModel.isBuilding.collectAsStateWithLifecycle()
    val lastBuildStatus by studioViewModel.lastBuildStatus.collectAsStateWithLifecycle()
    val lastArtifactFile by studioViewModel.lastArtifactFile.collectAsStateWithLifecycle()
    val buildRecords by studioViewModel.buildRecords.collectAsStateWithLifecycle()
    val signingConfigs by studioViewModel.signingConfigs.collectAsStateWithLifecycle()
    val statusBanner by studioViewModel.statusBanner.collectAsStateWithLifecycle()
    val projectVersions by studioViewModel.projectVersions.collectAsStateWithLifecycle()
    val projectMemory by studioViewModel.projectMemory.collectAsStateWithLifecycle()
    val storageTelemetry by studioViewModel.storageTelemetry.collectAsStateWithLifecycle()
    val oneClickStages by studioViewModel.oneClickStages.collectAsStateWithLifecycle()
    val qualityReport by studioViewModel.qualityReport.collectAsStateWithLifecycle()
    val bugFixPhase by studioViewModel.bugFixPhase.collectAsStateWithLifecycle()
    val bugFixSummary by studioViewModel.bugFixSummary.collectAsStateWithLifecycle()
    val bugFixExplanation by studioViewModel.bugFixExplanation.collectAsStateWithLifecycle()
    val lastAiChangedFiles by studioViewModel.lastAiChangedFiles.collectAsStateWithLifecycle()
    val githubTokenConfigured by studioViewModel.githubTokenConfigured.collectAsStateWithLifecycle()
    val githubUser by studioViewModel.githubUser.collectAsStateWithLifecycle()
    val githubRepos by studioViewModel.githubRepos.collectAsStateWithLifecycle()
    val githubCommits by studioViewModel.githubCommits.collectAsStateWithLifecycle()
    val githubWorkflowRuns by studioViewModel.githubWorkflowRuns.collectAsStateWithLifecycle()
    val githubArtifacts by studioViewModel.githubArtifacts.collectAsStateWithLifecycle()
    val githubDownloadedApk by studioViewModel.githubDownloadedApk.collectAsStateWithLifecycle()
    val githubDownloadedAab by studioViewModel.githubDownloadedAab.collectAsStateWithLifecycle()
    val githubSigningStatus by studioViewModel.githubSigningStatus.collectAsStateWithLifecycle()
    val githubPhase by studioViewModel.githubPhase.collectAsStateWithLifecycle()
    val githubStatusDetail by studioViewModel.githubStatusDetail.collectAsStateWithLifecycle()
    val githubErrors by studioViewModel.githubErrors.collectAsStateWithLifecycle()
    val githubBusy by studioViewModel.githubBusy.collectAsStateWithLifecycle()

    var projectsInitialTab by remember { mutableIntStateOf(0) }
    var previewBuildInitialTab by remember { mutableIntStateOf(0) }

    val navItems = listOf(
        BottomNavDest(StudioRoutes.HOME, R.string.nav_home, Icons.Filled.Home, "nav_home"),
        BottomNavDest(StudioRoutes.PROJECTS, R.string.nav_projects, Icons.Filled.FolderOpen, "nav_projects"),
        BottomNavDest(StudioRoutes.AI_BUILDER, R.string.nav_ai_builder, Icons.Filled.AutoAwesome, "nav_ai_builder"),
        BottomNavDest(StudioRoutes.EDITOR, R.string.nav_editor, Icons.Filled.Code, "nav_editor"),
        BottomNavDest(StudioRoutes.PROFILE, R.string.nav_profile, Icons.Filled.Person, "nav_profile")
    )

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(StudioRoutes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(StudioObsidian)) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = StudioObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = StudioCharcoal),
                    title = {
                        Column {
                            Text(
                                text = "AI Code Studio",
                                style = MaterialTheme.typography.titleLarge
                            )
                            if (activeProject != null) {
                                Text(
                                    text = "${activeProject!!.name} · ${activeProject!!.packageName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanSpark
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                previewBuildInitialTab = 0
                                navController.navigate(StudioRoutes.PREVIEW_BUILD)
                            },
                            modifier = Modifier.testTag("topbar_preview_button")
                        ) {
                            Icon(Icons.Filled.PhoneAndroid, contentDescription = "Live Preview", tint = CyanSpark)
                        }
                        IconButton(
                            onClick = {
                                previewBuildInitialTab = 1
                                navController.navigate(StudioRoutes.PREVIEW_BUILD)
                            },
                            modifier = Modifier.testTag("topbar_build_button")
                        ) {
                            Icon(Icons.Filled.Build, contentDescription = "Build APK/AAB", tint = ElectricViolet)
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = StudioCharcoal,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = StudioCharcoal,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { dest ->
                            val selected = currentRoute == dest.route
                            val label = stringResource(dest.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = label) },
                                label = { Text(label) },
                                modifier = Modifier.testTag(dest.tag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    AnimatedVisibility(visible = !statusBanner.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StudioSurfaceElevated)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = statusBanner.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = CyanSpark,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { studioViewModel.dismissBanner() }) {
                                Icon(Icons.Filled.Close, contentDescription = "Dismiss")
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = StudioRoutes.HOME,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        composable(StudioRoutes.HOME) {
                            HomeDashboardScreen(
                                projectsState = projectsState,
                                activeProject = activeProject,
                                diagnostics = diagnostics,
                                aiTaskState = aiTaskState,
                                oneClickStages = oneClickStages,
                                storageTelemetry = storageTelemetry,
                                onOneClickGenerate = { prompt, lang ->
                                    studioViewModel.generateAppWithAi(prompt, lang) {
                                        previewBuildInitialTab = 0
                                        navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                    }
                                },
                                onOpenAiBuilder = { navigateTopLevel(StudioRoutes.AI_BUILDER) },
                                onCreateProject = {
                                    projectsInitialTab = 0
                                    navigateTopLevel(StudioRoutes.PROJECTS)
                                },
                                onOpenProjects = {
                                    projectsInitialTab = 0
                                    navigateTopLevel(StudioRoutes.PROJECTS)
                                },
                                onOpenTemplates = {
                                    projectsInitialTab = 1
                                    navigateTopLevel(StudioRoutes.PROJECTS)
                                },
                                onOpenEditor = { navigateTopLevel(StudioRoutes.EDITOR) },
                                onOpenPreview = {
                                    previewBuildInitialTab = 0
                                    navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                },
                                onOpenBuildApk = {
                                    previewBuildInitialTab = 1
                                    navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                },
                                onOpenBuildAab = {
                                    previewBuildInitialTab = 1
                                    navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                },
                                onOpenSettings = { navigateTopLevel(StudioRoutes.PROFILE) },
                                onOpenProfile = { navigateTopLevel(StudioRoutes.PROFILE) },
                                onSelectProject = { studioViewModel.selectProject(it) },
                                onUseTemplate = {
                                    projectsInitialTab = 1
                                    navigateTopLevel(StudioRoutes.PROJECTS)
                                }
                            )
                        }

                        composable(StudioRoutes.PROJECTS) {
                            ProjectsAndTemplatesScreen(
                                projectsState = projectsState,
                                activeProjectId = activeProjectId,
                                initialTab = projectsInitialTab,
                                storageTelemetry = storageTelemetry,
                                versionsForActiveProject = projectVersions,
                                onSelectProjectOnly = { studioViewModel.selectProject(it) },
                                onSelectAndOpenEditor = { id ->
                                    studioViewModel.selectProject(id)
                                    navigateTopLevel(StudioRoutes.EDITOR)
                                },
                                onSelectAndOpenPreview = { id ->
                                    studioViewModel.selectProject(id)
                                    previewBuildInitialTab = 0
                                    navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                },
                                onSelectAndOpenBuild = { id ->
                                    studioViewModel.selectProject(id)
                                    previewBuildInitialTab = 1
                                    navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                },
                                onCreateFromTemplate = { tplId, name, pkg, lang ->
                                    studioViewModel.createProjectFromTemplate(tplId, name, pkg, lang) {
                                        navigateTopLevel(StudioRoutes.EDITOR)
                                    }
                                },
                                onDuplicateProject = { src, newName, newPkg ->
                                    studioViewModel.duplicateProject(src, newName, newPkg)
                                },
                                onRenameProject = { proj, newName ->
                                    studioViewModel.renameProject(proj, newName)
                                },
                                onSaveVersionSnapshot = { label ->
                                    studioViewModel.saveManualVersionSnapshot(label)
                                },
                                onRestoreVersion = { ver ->
                                    studioViewModel.restoreProjectVersion(ver)
                                },
                                onDeleteVersion = { ver ->
                                    studioViewModel.deleteProjectVersion(ver)
                                },
                                onImportZip = { uri, name -> studioViewModel.importProjectZipFromUri(uri, name) },
                                onExportZip = { uri -> studioViewModel.exportProjectZipToUri(uri) },
                                onDeleteProject = { id -> studioViewModel.deleteProject(id) }
                            )
                        }

                        composable(StudioRoutes.AI_BUILDER) {
                            AiBuilderScreen(
                                activeProject = activeProject,
                                chatMessages = chatMessages,
                                aiTaskState = aiTaskState,
                                oneClickStages = oneClickStages,
                                projectMemory = projectMemory,
                                onGenerateApp = { prompt, lang ->
                                    studioViewModel.generateAppWithAi(prompt, lang) {
                                        previewBuildInitialTab = 0
                                        navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                    }
                                },
                                onSendChatCommand = { cmd -> studioViewModel.sendAiChatModification(cmd) },
                                onAddPreservedFeature = { feat -> studioViewModel.addPreservedFeature(feat) },
                                onFixAllErrors = { studioViewModel.fixAllErrorsWithAi() },
                                onOpenEditor = { navigateTopLevel(StudioRoutes.EDITOR) },
                                onOpenPreview = {
                                    previewBuildInitialTab = 0
                                    navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                },
                                onOpenBuild = {
                                    previewBuildInitialTab = 1
                                    navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                },
                                onClearError = { studioViewModel.clearAiError() }
                            )
                        }

                        composable(StudioRoutes.EDITOR) {
                            CodeEditorScreen(
                                activeProject = activeProject,
                                fileTree = fileTree,
                                openTabs = openTabs,
                                selectedTabPath = selectedTabPath,
                                diagnostics = diagnostics,
                                editorFontSizeSp = localSettings.editorFontSizeSp,
                                wordWrap = localSettings.wordWrapEnabled,
                                aiTaskState = aiTaskState,
                                aiExplanation = aiExplanation,
                                onOpenFile = { studioViewModel.openFileInEditor(it) },
                                onCloseTab = { studioViewModel.closeEditorTab(it) },
                                onUpdateContent = { studioViewModel.updateActiveFileContent(it) },
                                onSaveFile = { studioViewModel.saveActiveFile() },
                                onUndo = { studioViewModel.undoEditor() },
                                onRedo = { studioViewModel.redoEditor() },
                                onFormat = { studioViewModel.formatActiveFile() },
                                onReplaceAll = { f, r -> studioViewModel.replaceInActiveFile(f, r) },
                                onCreateFileOrFolder = { p, isDir -> studioViewModel.createNewFileOrFolder(p, isDir) },
                                onRenamePath = { old, newName -> studioViewModel.renameFileOrFolder(old, newName) },
                                onDeletePath = { studioViewModel.deleteFileOrFolder(it) },
                                onShareZip = { studioViewModel.shareProjectZip() },
                                onAiGenerateInFile = { studioViewModel.aiGenerateCodeInActiveFile(it) },
                                onAiExplainFile = { studioViewModel.aiExplainActiveFile() },
                                onDismissAiExplanation = { studioViewModel.clearAiExplanation() },
                                onOpenPreview = {
                                    previewBuildInitialTab = 0
                                    navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                },
                                onOpenBuild = {
                                    previewBuildInitialTab = 1
                                    navController.navigate(StudioRoutes.PREVIEW_BUILD)
                                }
                            )
                        }

                        composable(StudioRoutes.PREVIEW_BUILD) {
                            BackHandler { navController.popBackStack() }
                            LivePreviewAndBuildScreen(
                                initialTab = previewBuildInitialTab,
                                activeProject = activeProject,
                                previewUi = previewUi,
                                isLandscape = previewLandscape,
                                deviceSize = previewDeviceSize,
                                workerUrl = localSettings.buildWorkerUrl,
                                isBuilding = isBuilding,
                                lastBuildStatus = lastBuildStatus,
                                buildLogs = buildLogs,
                                lastArtifactFile = lastArtifactFile,
                                buildRecords = buildRecords,
                                diagnostics = diagnostics,
                                qualityReport = qualityReport,
                                bugFixPhase = bugFixPhase,
                                bugFixSummary = bugFixSummary,
                                bugFixExplanation = bugFixExplanation,
                                lastAiChangedFiles = lastAiChangedFiles,
                                localSettings = localSettings,
                                githubTokenConfigured = githubTokenConfigured,
                                githubPhase = githubPhase,
                                githubStatusDetail = githubStatusDetail,
                                githubBusy = githubBusy,
                                githubCommits = githubCommits,
                                githubRuns = githubWorkflowRuns,
                                githubErrors = githubErrors,
                                githubArtifacts = githubArtifacts,
                                githubSigningStatus = githubSigningStatus,
                                githubDownloadedApk = githubDownloadedApk,
                                githubDownloadedAab = githubDownloadedAab,
                                onToggleOrientation = { studioViewModel.togglePreviewOrientation() },
                                onSelectDeviceSize = { studioViewModel.setPreviewDeviceSize(it) },
                                onRefreshPreview = { studioViewModel.refreshPreview() },
                                onStartBuild = { studioViewModel.startBuild(it) },
                                onCancelBuild = { studioViewModel.cancelBuild() },
                                onClearLogs = { studioViewModel.clearBuildLogs() },
                                onInstallApk = { studioViewModel.installBuiltApk() },
                                onShareArtifact = { studioViewModel.shareBuiltArtifact() },
                                onExportZip = { studioViewModel.shareProjectZip() },
                                onImportLocalApk = { studioViewModel.importAndVerifyLocalApk(it) },
                                onOpenWorkerSettings = { navigateTopLevel(StudioRoutes.PROFILE) },
                                onFixBuildErrorsWithAi = { target -> studioViewModel.fixBuildErrorsWithAi(target) },
                                onExplainLastBuildError = { studioViewModel.explainLastBuildError() },
                                onUndoLastAiBugFix = { studioViewModel.undoLastAiBugFix() },
                                onDismissBugFixExplanation = { studioViewModel.clearBugFixExplanation() },
                                onOpenFileInEditor = { path ->
                                    studioViewModel.openFileInEditor(path)
                                    navigateTopLevel(StudioRoutes.EDITOR)
                                },
                                onRunQualityControl = { studioViewModel.runQualityControlChecks() },
                                onGitHubPushAndBuild = { msg -> studioViewModel.pushActiveProjectAndTriggerActions(msg) },
                                onGitHubRefresh = { studioViewModel.refreshGitHubStatus() },
                                onGitHubDownloadArtifact = { art -> studioViewModel.downloadGitHubArtifact(art) },
                                onGitHubInstallApk = { studioViewModel.installDownloadedGitHubApk() },
                                onGitHubShareFile = { file -> studioViewModel.shareDownloadedGitHubFile(file) }
                            )
                        }

                        composable(StudioRoutes.PROFILE) {
                            ProfileAndSettingsScreen(
                                userProfile = userProfile,
                                activeProject = activeProject,
                                localSettings = localSettings,
                                signingConfigs = signingConfigs,
                                hasLocalKeystore = studioViewModel.hasLocalSigningKeystore(),
                                savedAlias = studioViewModel.getSavedSigningAlias(),
                                githubTokenConfigured = githubTokenConfigured,
                                githubUser = githubUser,
                                githubRepos = githubRepos,
                                githubSigningStatus = githubSigningStatus,
                                githubBusy = githubBusy,
                                onConnectGitHubToken = { studioViewModel.connectGitHubToken(it) },
                                onDisconnectGitHub = { studioViewModel.disconnectGitHub() },
                                onCreateOrSelectGitHubRepo = { name, priv ->
                                    studioViewModel.createOrSelectGitHubRepo(name, priv)
                                },
                                onSelectExistingGitHubRepo = { studioViewModel.selectExistingGitHubRepo(it) },
                                onSetGitHubAutoPush = { studioViewModel.setGitHubAutoPush(it) },
                                onSaveProjectSettings = { name, pkg, lang, minSdk, targetSdk, verCode, verName, pHex, sHex, splash ->
                                    studioViewModel.updateProjectSettings(
                                        name, pkg, lang, minSdk, targetSdk, verCode, verName, pHex, sHex, splash
                                    )
                                },
                                onGenerateKeystore = { alias, sp, kp, cn, org, cc ->
                                    studioViewModel.generateKeystore(alias, sp, kp, cn, org, cc)
                                },
                                onImportKeystore = { uri, alias, sp, kp ->
                                    studioViewModel.importKeystore(uri, alias, sp, kp)
                                },
                                onSaveWorkerConfig = { url, token -> studioViewModel.saveWorkerConfig(url, token) },
                                onUpdateEditorPrefs = { fontSize, autoSave, wrap ->
                                    studioViewModel.updateEditorPreferences(fontSize, autoSave, wrap)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
