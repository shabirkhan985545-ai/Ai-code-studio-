package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.StudioLocalSettings
import com.example.data.GitHubSigningSecretStatus
import com.example.model.BugFixPhase
import com.example.model.BuildLogEntry
import com.example.model.BuildRecord
import com.example.model.BuildStatus
import com.example.model.BuildTargetType
import com.example.model.ChangedFileDiff
import com.example.model.CodeDiagnostic
import com.example.model.DiagnosticSeverity
import com.example.model.GitHubArtifact
import com.example.model.GitHubCommitSummary
import com.example.model.GitHubWorkflowErrorDetail
import com.example.model.GitHubWorkflowPhase
import com.example.model.GitHubWorkflowRun
import com.example.model.LogLevel
import com.example.model.ParsedPreviewUi
import com.example.model.PreviewDeviceSize
import com.example.model.QualityControlReport
import com.example.model.StudioProject
import com.example.ui.components.AiAutoBugFixCard
import com.example.ui.components.GitHubBuildCard
import com.example.ui.components.QualityControlCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RoseError
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import java.io.File

@Composable
fun LivePreviewAndBuildScreen(
    initialTab: Int = 0,
    activeProject: StudioProject?,
    previewUi: ParsedPreviewUi?,
    isLandscape: Boolean,
    deviceSize: PreviewDeviceSize,
    workerUrl: String,
    isBuilding: Boolean,
    lastBuildStatus: BuildStatus,
    buildLogs: List<BuildLogEntry>,
    lastArtifactFile: File?,
    buildRecords: List<BuildRecord>,
    diagnostics: List<CodeDiagnostic>,
    qualityReport: QualityControlReport?,
    bugFixPhase: BugFixPhase,
    bugFixSummary: String?,
    bugFixExplanation: String?,
    lastAiChangedFiles: List<ChangedFileDiff>,
    localSettings: StudioLocalSettings,
    githubTokenConfigured: Boolean,
    githubPhase: GitHubWorkflowPhase,
    githubStatusDetail: String?,
    githubBusy: Boolean,
    githubCommits: List<GitHubCommitSummary>,
    githubRuns: List<GitHubWorkflowRun>,
    githubErrors: List<GitHubWorkflowErrorDetail>,
    githubArtifacts: List<GitHubArtifact>,
    githubSigningStatus: GitHubSigningSecretStatus?,
    githubDownloadedApk: File?,
    githubDownloadedAab: File?,
    githubDownloadedSourceZip: File?,
    onToggleOrientation: () -> Unit,
    onSelectDeviceSize: (PreviewDeviceSize) -> Unit,
    onRefreshPreview: () -> Unit,
    onStartBuild: (BuildTargetType) -> Unit,
    onCancelBuild: () -> Unit,
    onClearLogs: () -> Unit,
    onInstallApk: () -> Unit,
    onShareArtifact: () -> Unit,
    onExportZip: () -> Unit,
    onImportLocalApk: (Uri) -> Unit,
    onOpenWorkerSettings: () -> Unit,
    onFixBuildErrorsWithAi: (BuildTargetType) -> Unit,
    onExplainLastBuildError: () -> Unit,
    onUndoLastAiBugFix: () -> Unit,
    onDismissBugFixExplanation: () -> Unit,
    onOpenFileInEditor: (String) -> Unit,
    onRunQualityControl: () -> Unit,
    onGitHubPushAndBuild: (String) -> Unit,
    onGitHubRefresh: () -> Unit,
    onGitHubDownloadArtifact: (GitHubArtifact) -> Unit,
    onGitHubDownloadSourceZip: () -> Unit,
    onGitHubInstallApk: () -> Unit,
    onGitHubShareFile: (File) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Live Preview") },
                modifier = Modifier.testTag("tab_live_preview")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("APK / AAB Builder") },
                modifier = Modifier.testTag("tab_build_center")
            )
        }

        if (activeProject == null) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Select or create a project first.", color = TextSecondary)
            }
            return
        }

        if (selectedTab == 0) {
            LivePreviewPane(
                previewUi = previewUi,
                isLandscape = isLandscape,
                deviceSize = deviceSize,
                onToggleOrientation = onToggleOrientation,
                onSelectDeviceSize = onSelectDeviceSize,
                onRefreshPreview = onRefreshPreview
            )
        } else {
            BuildCenterPane(
                activeProject = activeProject,
                workerUrl = workerUrl,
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
                githubRuns = githubRuns,
                githubErrors = githubErrors,
                githubArtifacts = githubArtifacts,
                githubSigningStatus = githubSigningStatus,
                githubDownloadedApk = githubDownloadedApk,
                githubDownloadedAab = githubDownloadedAab,
                githubDownloadedSourceZip = githubDownloadedSourceZip,
                onStartBuild = onStartBuild,
                onCancelBuild = onCancelBuild,
                onClearLogs = onClearLogs,
                onInstallApk = onInstallApk,
                onShareArtifact = onShareArtifact,
                onExportZip = onExportZip,
                onImportLocalApk = onImportLocalApk,
                onOpenWorkerSettings = onOpenWorkerSettings,
                onFixBuildErrorsWithAi = onFixBuildErrorsWithAi,
                onExplainLastBuildError = onExplainLastBuildError,
                onUndoLastAiBugFix = onUndoLastAiBugFix,
                onDismissBugFixExplanation = onDismissBugFixExplanation,
                onOpenFileInEditor = onOpenFileInEditor,
                onRunQualityControl = onRunQualityControl,
                onGitHubPushAndBuild = onGitHubPushAndBuild,
                onGitHubRefresh = onGitHubRefresh,
                onGitHubDownloadArtifact = onGitHubDownloadArtifact,
                onGitHubDownloadSourceZip = onGitHubDownloadSourceZip,
                onGitHubInstallApk = onGitHubInstallApk,
                onGitHubShareFile = onGitHubShareFile
            )
        }
    }
}

@Composable
private fun LivePreviewPane(
    previewUi: ParsedPreviewUi?,
    isLandscape: Boolean,
    deviceSize: PreviewDeviceSize,
    onToggleOrientation: () -> Unit,
    onSelectDeviceSize: (PreviewDeviceSize) -> Unit,
    onRefreshPreview: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Interactive Device Preview", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onToggleOrientation, modifier = Modifier.testTag("preview_rotate_button")) {
                    Icon(Icons.Filled.ScreenRotation, contentDescription = "Toggle Portrait/Landscape", tint = CyanSpark)
                }
                IconButton(onClick = onRefreshPreview, modifier = Modifier.testTag("preview_refresh_button")) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh Preview", tint = ElectricViolet)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PreviewDeviceSize.entries.forEach { sz ->
                FilterChip(
                    selected = deviceSize == sz,
                    onClick = { onSelectDeviceSize(sz) },
                    label = { Text(sz.label) }
                )
            }
        }

        if (previewUi == null) {
            Text("Loading preview from project files...", color = TextSecondary)
        } else {
            val primaryColor = remember(previewUi.primaryColorHex) {
                parseColorSafe(previewUi.primaryColorHex, ElectricViolet)
            }
            val secondaryColor = remember(previewUi.secondaryColorHex) {
                parseColorSafe(previewUi.secondaryColorHex, ElectricBlue)
            }

            val frameWidth = if (isLandscape) deviceSize.heightDp.coerceAtMost(560) else deviceSize.widthDp.coerceAtMost(380)
            val frameHeight = if (isLandscape) 320 else 560

            var activeNavIdx by remember(previewUi.appTitle) { mutableIntStateOf(0) }
            var previewSearch by remember { mutableStateOf("") }
            val interactiveCards = remember(previewUi) {
                mutableStateListOf(*previewUi.cards.toTypedArray())
            }

            // Mobile Device Frame
            Box(
                modifier = Modifier
                    .widthIn(max = frameWidth.dp)
                    .fillMaxWidth()
                    .height(frameHeight.dp)
                    .clip(RoundedCornerShape(32.dp))
                    .background(Color(0xFF05070C))
                    .border(4.dp, Color(0xFF2D3654), RoundedCornerShape(32.dp))
                    .padding(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF0E111B))
                ) {
                    // Simulated Device Status Bar + Camera Punch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF090B12))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("12:00", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F2937))
                        )
                        Text(previewUi.languageLabel, style = MaterialTheme.typography.labelSmall, color = CyanSpark)
                    }

                    // Parsed TopAppBar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(primaryColor.copy(alpha = 0.22f))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = previewUi.screenTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = previewUi.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (previewUi.splashEnabled) {
                            StatusPill("Splash", secondaryColor)
                        }
                    }

                    // Body content
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (previewUi.hasSearchBar) {
                                OutlinedTextField(
                                    value = previewSearch,
                                    onValueChange = { previewSearch = it },
                                    placeholder = { Text("Search ${previewUi.appTitle}...") },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Text(
                                text = "${previewUi.navTabs.getOrElse(activeNavIdx) { "Main" }} · ${previewUi.subtitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )

                            val visibleCards = interactiveCards.filter {
                                previewSearch.isBlank() || it.title.contains(previewSearch, ignoreCase = true)
                            }
                            visibleCards.forEach { card ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF171C2B))
                                        .border(1.dp, primaryColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(card.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text(card.subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    if (card.badge.isNotBlank()) {
                                        StatusPill(card.badge, secondaryColor)
                                    }
                                }
                            }
                        }

                        if (previewUi.hasFab) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(14.dp)
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(primaryColor)
                                    .clickable {
                                        interactiveCards.add(
                                            0,
                                            com.example.model.PreviewCardItem(
                                                "New Interactive Item #${interactiveCards.size + 1}",
                                                "Added in live UI preview",
                                                "New"
                                            )
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Preview FAB", tint = Color.White)
                            }
                        }
                    }

                    // Bottom Navigation inside simulated device
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF121624))
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        previewUi.navTabs.forEachIndexed { idx, tabLabel ->
                            val selected = idx == activeNavIdx
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { activeNavIdx = idx }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) primaryColor else Color.Transparent)
                                )
                                Text(
                                    text = tabLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) Color.White else TextMuted
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "Live UI preview parses your project's real MainActivity, strings.xml, and colors.xml. For full runtime execution on device, build & install the APK.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun BuildCenterPane(
    activeProject: StudioProject,
    workerUrl: String,
    isBuilding: Boolean,
    lastBuildStatus: BuildStatus,
    buildLogs: List<BuildLogEntry>,
    lastArtifactFile: File?,
    buildRecords: List<BuildRecord>,
    diagnostics: List<CodeDiagnostic>,
    qualityReport: QualityControlReport?,
    bugFixPhase: BugFixPhase,
    bugFixSummary: String?,
    bugFixExplanation: String?,
    lastAiChangedFiles: List<ChangedFileDiff>,
    localSettings: StudioLocalSettings,
    githubTokenConfigured: Boolean,
    githubPhase: GitHubWorkflowPhase,
    githubStatusDetail: String?,
    githubBusy: Boolean,
    githubCommits: List<GitHubCommitSummary>,
    githubRuns: List<GitHubWorkflowRun>,
    githubErrors: List<GitHubWorkflowErrorDetail>,
    githubArtifacts: List<GitHubArtifact>,
    githubSigningStatus: GitHubSigningSecretStatus?,
    githubDownloadedApk: File?,
    githubDownloadedAab: File?,
    githubDownloadedSourceZip: File?,
    onStartBuild: (BuildTargetType) -> Unit,
    onCancelBuild: () -> Unit,
    onClearLogs: () -> Unit,
    onInstallApk: () -> Unit,
    onShareArtifact: () -> Unit,
    onExportZip: () -> Unit,
    onImportLocalApk: (Uri) -> Unit,
    onOpenWorkerSettings: () -> Unit,
    onFixBuildErrorsWithAi: (BuildTargetType) -> Unit,
    onExplainLastBuildError: () -> Unit,
    onUndoLastAiBugFix: () -> Unit,
    onDismissBugFixExplanation: () -> Unit,
    onOpenFileInEditor: (String) -> Unit,
    onRunQualityControl: () -> Unit,
    onGitHubPushAndBuild: (String) -> Unit,
    onGitHubRefresh: () -> Unit,
    onGitHubDownloadArtifact: (GitHubArtifact) -> Unit,
    onGitHubDownloadSourceZip: () -> Unit,
    onGitHubInstallApk: () -> Unit,
    onGitHubShareFile: (File) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var selectedApkVariant by remember { mutableStateOf(BuildTargetType.DEBUG_APK) }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportLocalApk(uri)
    }

    val hasErrorsOrFailedBuild = lastBuildStatus == BuildStatus.FAILED ||
        diagnostics.any { it.severity == DiagnosticSeverity.ERROR }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Worker Status Card (honest backend configuration identification)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (workerUrl.isBlank()) AmberWarning.copy(alpha = 0.6f) else EmeraldSuccess.copy(alpha = 0.5f),
                        RoundedCornerShape(18.dp)
                    ),
                colors = CardDefaults.cardColors(containerColor = StudioSurface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (workerUrl.isBlank()) "Gradle Build Worker: Not Configured" else "Gradle Worker: Connected",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (workerUrl.isBlank()) AmberWarning else EmeraldSuccess
                        )
                        OutlinedButton(onClick = onOpenWorkerSettings, modifier = Modifier.testTag("configure_worker_button")) {
                            Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Configure")
                        }
                    }
                    Text(
                        text = if (workerUrl.isBlank()) {
                            "On-device pre-flight compiler checks & ZIP packaging run locally. To compile a real signed APK or AAB, configure your remote Android SDK/Gradle Build Worker URL or export the Gradle ZIP."
                        } else {
                            "Endpoint: $workerUrl · Isolated Gradle compilation enabled for APK & bundleRelease AAB."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Build Controls
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(18.dp)),
                colors = CardDefaults.cardColors(containerColor = StudioSurface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "${activeProject.name} · v${activeProject.versionName} (${activeProject.versionCode})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("APK Variant", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            BuildTargetType.DEBUG_APK,
                            BuildTargetType.RELEASE_APK,
                            BuildTargetType.SIGNED_APK
                        ).forEach { variant ->
                            FilterChip(
                                selected = selectedApkVariant == variant,
                                onClick = { selectedApkVariant = variant },
                                label = { Text(variant.displayName) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onStartBuild(selectedApkVariant) },
                            enabled = !isBuilding,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("build_apk_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                        ) {
                            Icon(Icons.Filled.Android, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.build_apk))
                        }

                        Button(
                            onClick = { onStartBuild(BuildTargetType.RELEASE_AAB) },
                            enabled = !isBuilding,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("build_aab_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                        ) {
                            Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.build_aab))
                        }
                    }

                    if (isBuilding) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        OutlinedButton(
                            onClick = onCancelBuild,
                            modifier = Modifier.fillMaxWidth().testTag("cancel_build_button")
                        ) {
                            Icon(Icons.Filled.Cancel, contentDescription = null, tint = RoseError)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cancel Build", color = RoseError)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onExportZip, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Export Gradle ZIP")
                        }
                        OutlinedButton(
                            onClick = { apkPickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Verify Local APK")
                        }
                    }
                }
            }
        }

        // Verified Artifact Actions (Install APK / Share)
        if (lastArtifactFile != null && lastArtifactFile.exists()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, EmeraldSuccess, RoundedCornerShape(18.dp)),
                    colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Verified Artifact Ready", style = MaterialTheme.typography.titleMedium, color = EmeraldSuccess)
                        Text(
                            "${lastArtifactFile.name} (${lastArtifactFile.length() / 1024} KB)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (lastArtifactFile.extension.equals("apk", ignoreCase = true)) {
                                Button(
                                    onClick = onInstallApk,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("install_apk_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess)
                                ) {
                                    Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.install_apk))
                                }
                            }
                            OutlinedButton(onClick = onShareArtifact, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Download / Share")
                            }
                        }
                    }
                }
            }
        }

        // AI Auto Bug Fix System (shown whenever errors/failure exist or AI applied patches)
        if (hasErrorsOrFailedBuild || lastAiChangedFiles.isNotEmpty() || bugFixPhase != BugFixPhase.IDLE) {
            item {
                AiAutoBugFixCard(
                    bugFixPhase = bugFixPhase,
                    bugFixSummary = bugFixSummary,
                    bugFixExplanation = bugFixExplanation,
                    changedFiles = lastAiChangedFiles,
                    hasErrorsOrFailedBuild = hasErrorsOrFailedBuild,
                    isBuilding = isBuilding,
                    onFixWithAi = { onFixBuildErrorsWithAi(selectedApkVariant) },
                    onExplainError = onExplainLastBuildError,
                    onRetryBuild = { onStartBuild(selectedApkVariant) },
                    onUndoAiChanges = onUndoLastAiBugFix,
                    onDismissExplanation = onDismissBugFixExplanation,
                    onOpenChangedFileInEditor = onOpenFileInEditor
                )
            }
        }

        // Final Quality Control Verification
        item {
            QualityControlCard(
                report = qualityReport,
                onRunQualityControl = onRunQualityControl
            )
        }

        // GitHub Repository & GitHub Actions APK/AAB Builder
        item {
            GitHubBuildCard(
                tokenConfigured = githubTokenConfigured,
                repoOwner = localSettings.githubRepoOwner,
                repoName = localSettings.githubRepoName,
                repoUrl = localSettings.githubRepoUrl,
                branch = localSettings.githubBranch,
                phase = githubPhase,
                statusDetail = githubStatusDetail,
                isBusy = githubBusy,
                commits = githubCommits,
                runs = githubRuns,
                errors = githubErrors,
                artifacts = githubArtifacts,
                signingStatus = githubSigningStatus,
                downloadedApk = githubDownloadedApk,
                downloadedAab = githubDownloadedAab,
                downloadedSourceZip = githubDownloadedSourceZip,
                onPushAndBuild = onGitHubPushAndBuild,
                onRefresh = onGitHubRefresh,
                onDownloadArtifact = onGitHubDownloadArtifact,
                onDownloadSourceZip = onGitHubDownloadSourceZip,
                onInstallApk = onGitHubInstallApk,
                onShareFile = onGitHubShareFile,
                onOpenGitHubSettings = onOpenWorkerSettings
            )
        }

        // Build Terminal
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(18.dp)),
                colors = CardDefaults.cardColors(containerColor = StudioObsidian)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Build Terminal", style = MaterialTheme.typography.titleSmall)
                            StatusPill(lastBuildStatus.label, statusColor(lastBuildStatus))
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    val full = buildLogs.joinToString("\n") { "[${it.timestamp}] ${it.message}" }
                                    clipboard.setText(AnnotatedString(full))
                                },
                                modifier = Modifier.testTag("copy_logs_button")
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy_logs))
                            }
                            IconButton(
                                onClick = onClearLogs,
                                modifier = Modifier.testTag("clear_terminal_button")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = stringResource(R.string.clear_terminal))
                            }
                        }
                    }

                    val logListState = rememberLazyListState()
                    LaunchedEffect(buildLogs.size) {
                        if (buildLogs.isNotEmpty()) logListState.animateScrollToItem(buildLogs.lastIndex)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF05070C))
                            .padding(10.dp)
                    ) {
                        if (buildLogs.isEmpty()) {
                            Text(
                                "Ready. Tap Build APK or Build AAB to validate files and start Gradle compilation.",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextMuted
                            )
                        } else {
                            LazyColumn(state = logListState, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(buildLogs) { entry ->
                                    val c = when (entry.level) {
                                        LogLevel.TASK -> CyanSpark
                                        LogLevel.WARN -> AmberWarning
                                        LogLevel.ERROR -> RoseError
                                        LogLevel.SUCCESS -> EmeraldSuccess
                                        LogLevel.INFO -> TextSecondary
                                    }
                                    Text(
                                        text = "[${entry.timestamp}] ${entry.message}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = if (entry.level == LogLevel.TASK) FontWeight.Bold else FontWeight.Normal
                                        ),
                                        color = c
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Build History
        if (buildRecords.isNotEmpty()) {
            item {
                Text("Build History", style = MaterialTheme.typography.titleMedium)
            }
            items(buildRecords.take(8), key = { it.id }) { rec ->
                val status = BuildStatus.fromRaw(rec.status)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(StudioCharcoal)
                        .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(BuildTargetType.fromRaw(rec.targetType).displayName, style = MaterialTheme.typography.titleSmall)
                        Text(rec.summary, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 2)
                    }
                    StatusPill(status.label, statusColor(status))
                }
            }
        }
    }
}

private fun statusColor(status: BuildStatus): Color = when (status) {
    BuildStatus.SUCCESS, BuildStatus.VALIDATED -> EmeraldSuccess
    BuildStatus.FAILED -> RoseError
    BuildStatus.NEEDS_WORKER, BuildStatus.CANCELLED -> AmberWarning
    BuildStatus.BUILDING -> CyanSpark
    BuildStatus.IDLE -> TextMuted
}

private fun parseColorSafe(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}
