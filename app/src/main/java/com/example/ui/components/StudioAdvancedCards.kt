package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Difference
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AiProjectMemory
import com.example.model.BugFixPhase
import com.example.model.ChangedFileDiff
import com.example.model.OneClickStageProgress
import com.example.model.ProjectVersionMeta
import com.example.model.QualityCheckStatus
import com.example.model.QualityControlReport
import com.example.model.StageState
import com.example.model.StudioProject
import com.example.model.VersionSourceKind
import com.example.ui.screens.StatusPill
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

@Composable
fun OneClickPipelineCard(
    stages: List<OneClickStageProgress>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ElectricViolet.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "One-Click AI App Creation Pipeline",
                style = MaterialTheme.typography.titleMedium,
                color = CyanSpark
            )
            stages.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (item.state) {
                        StageState.COMPLETED -> Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Completed",
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(18.dp)
                        )
                        StageState.ACTIVE -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CyanSpark
                        )
                        StageState.FAILED -> Icon(
                            Icons.Filled.Error,
                            contentDescription = "Failed",
                            tint = RoseError,
                            modifier = Modifier.size(18.dp)
                        )
                        StageState.PENDING -> Icon(
                            Icons.Filled.RadioButtonUnchecked,
                            contentDescription = "Pending",
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${item.stage.stepIndex}. ${item.stage.label}",
                            style = MaterialTheme.typography.labelLarge,
                            color = when (item.state) {
                                StageState.COMPLETED -> EmeraldSuccess
                                StageState.ACTIVE -> Color.White
                                StageState.FAILED -> RoseError
                                StageState.PENDING -> TextMuted
                            }
                        )
                        if (item.detail.isNotBlank()) {
                            Text(
                                text = item.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiProjectMemoryCard(
    memory: AiProjectMemory?,
    onAddPreservedFeature: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var newFeatureInput by remember { mutableStateOf("") }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp)),
        colors = CardDefaults.cardColors(containerColor = StudioSurface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .testTag("toggle_project_memory_card"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Memory, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(18.dp))
                    Text("AI Project Memory", style = MaterialTheme.typography.titleSmall)
                    val featureCount = memory?.preservedFeatures?.size ?: 0
                    StatusPill("$featureCount preserved", ElectricViolet)
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = TextSecondary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = memory?.architectureSummary?.ifBlank { "Architecture memory is synced automatically as you generate or edit this project." }
                            ?: "No AI memory captured yet — send a chat edit or generate features to populate context.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (!memory?.preservedFeatures.isNullOrEmpty()) {
                        Text("Preserved Features", style = MaterialTheme.typography.labelSmall, color = CyanSpark)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            memory!!.preservedFeatures.forEach { feat ->
                                StatusPill(feat, EmeraldSuccess)
                            }
                        }
                    }
                    if (!memory?.keyFileRoles.isNullOrEmpty()) {
                        Text(
                            text = "Indexed ${memory!!.keyFileRoles.size} file role(s) · Last change: ${memory.lastModifiedSummary.ifBlank { "Initial" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newFeatureInput,
                            onValueChange = { newFeatureInput = it },
                            placeholder = { Text("Pin feature to preserve...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("pin_feature_input")
                        )
                        Button(
                            onClick = {
                                val clean = newFeatureInput.trim()
                                if (clean.isNotBlank()) {
                                    onAddPreservedFeature(clean)
                                    newFeatureInput = ""
                                }
                            },
                            enabled = newFeatureInput.isNotBlank(),
                            modifier = Modifier.testTag("pin_feature_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Pin Feature", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAutoBugFixCard(
    bugFixPhase: BugFixPhase,
    bugFixSummary: String?,
    bugFixExplanation: String?,
    changedFiles: List<ChangedFileDiff>,
    hasErrorsOrFailedBuild: Boolean,
    isBuilding: Boolean,
    onFixWithAi: () -> Unit,
    onExplainError: () -> Unit,
    onRetryBuild: () -> Unit,
    onUndoAiChanges: () -> Unit,
    onDismissExplanation: () -> Unit,
    onOpenChangedFileInEditor: (String) -> Unit
) {
    var showChangedFilesDialog by remember { mutableStateOf(false) }

    val borderColor = when (bugFixPhase) {
        BugFixPhase.VERIFIED_PASSED -> EmeraldSuccess
        BugFixPhase.FIX_FAILED_STILL_ERRORS -> RoseError
        BugFixPhase.ANALYZING_AND_PATCHING, BugFixPhase.REVALIDATING -> CyanSpark
        else -> if (hasErrorsOrFailedBuild) RoseError.copy(alpha = 0.7f) else StudioBorder
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(18.dp)),
        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, tint = ElectricViolet)
                    Text("AI Auto Bug Fix System", style = MaterialTheme.typography.titleMedium)
                }
                val (statusText, statusTint) = when (bugFixPhase) {
                    BugFixPhase.ANALYZING_AND_PATCHING -> "Fixing..." to CyanSpark
                    BugFixPhase.REVALIDATING -> "Verifying..." to CyanSpark
                    BugFixPhase.EXPLAINING -> "Explaining..." to CyanSpark
                    BugFixPhase.VERIFIED_PASSED -> "Verified" to EmeraldSuccess
                    BugFixPhase.FIX_FAILED_STILL_ERRORS -> "Errors Remain" to RoseError
                    BugFixPhase.IDLE -> if (hasErrorsOrFailedBuild) ("Needs Fix" to RoseError) else ("Ready" to TextMuted)
                }
                StatusPill(statusText, statusTint)
            }

            Text(
                text = bugFixSummary ?: if (hasErrorsOrFailedBuild) {
                    "Build or syntax errors detected. AI reads build logs, repairs failing files/dependencies, and re-runs verification checks."
                } else {
                    "Ready to diagnose Gradle or compilation errors automatically if a build fails."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            val busy = bugFixPhase == BugFixPhase.ANALYZING_AND_PATCHING ||
                bugFixPhase == BugFixPhase.REVALIDATING ||
                bugFixPhase == BugFixPhase.EXPLAINING ||
                isBuilding

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onFixWithAi,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier.testTag("bug_fix_with_ai_button")
                ) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Fix with AI")
                }

                OutlinedButton(
                    onClick = onExplainError,
                    enabled = !busy,
                    modifier = Modifier.testTag("bug_fix_explain_button")
                ) {
                    Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Explain Error")
                }

                OutlinedButton(
                    onClick = onRetryBuild,
                    enabled = !busy,
                    modifier = Modifier.testTag("bug_fix_retry_build_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry Build")
                }

                OutlinedButton(
                    onClick = { showChangedFilesDialog = true },
                    enabled = changedFiles.isNotEmpty(),
                    modifier = Modifier.testTag("bug_fix_view_changes_button")
                ) {
                    Icon(Icons.Filled.Difference, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View Changed Files (${changedFiles.size})")
                }

                OutlinedButton(
                    onClick = onUndoAiChanges,
                    enabled = !busy && changedFiles.isNotEmpty(),
                    modifier = Modifier.testTag("bug_fix_undo_button")
                ) {
                    Icon(Icons.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp), tint = AmberWarning)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Undo AI Changes", color = AmberWarning)
                }
            }
        }
    }

    if (!bugFixExplanation.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = onDismissExplanation,
            title = { Text("AI Error Explanation") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(bugFixExplanation, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissExplanation) { Text("Close") }
            }
        )
    }

    if (showChangedFilesDialog) {
        AlertDialog(
            onDismissRequest = { showChangedFilesDialog = false },
            title = { Text("Files Changed by AI (${changedFiles.size})") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(changedFiles, key = { it.relativePath }) { diff ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(StudioObsidian)
                                .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    showChangedFilesDialog = false
                                    onOpenChangedFileInEditor(diff.relativePath)
                                }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = diff.relativePath,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = CyanSpark,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                StatusPill(
                                    diff.changeType,
                                    when (diff.changeType) {
                                        "CREATED" -> EmeraldSuccess
                                        "DELETED" -> RoseError
                                        else -> ElectricBlue
                                    }
                                )
                            }
                            if (diff.newContent.isNotBlank()) {
                                Text(
                                    text = diff.newContent.lines().take(3).joinToString("\n"),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = TextMuted,
                                    maxLines = 3
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChangedFilesDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
fun QualityControlCard(
    report: QualityControlReport?,
    onRunQualityControl: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                when {
                    report == null -> StudioBorder
                    report.hasBlockingErrors -> RoseError.copy(alpha = 0.65f)
                    report.artifactVerified -> EmeraldSuccess.copy(alpha = 0.7f)
                    else -> CyanSpark.copy(alpha = 0.5f)
                },
                RoundedCornerShape(18.dp)
            ),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = EmeraldSuccess)
                    Text("Final Quality Control", style = MaterialTheme.typography.titleMedium)
                }
                OutlinedButton(
                    onClick = onRunQualityControl,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("run_quality_control_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Verify")
                }
            }

            if (report == null) {
                Text("Run verification to check project structure, tests, and APK/AAB artifacts.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            } else {
                report.items.forEach { item ->
                    val (icon, tint) = when (item.status) {
                        QualityCheckStatus.PASSED -> Icons.Filled.CheckCircle to EmeraldSuccess
                        QualityCheckStatus.WARNING -> Icons.Filled.Warning to AmberWarning
                        QualityCheckStatus.FAILED -> Icons.Filled.Error to RoseError
                        QualityCheckStatus.PENDING_WORKER -> Icons.Filled.History to CyanSpark
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.labelLarge, color = tint)
                            Text(item.detail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                    }
                }
                Text(
                    text = "Checked at ${report.generatedAtLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
fun ProjectVersionsDialog(
    project: StudioProject,
    versions: List<ProjectVersionMeta>,
    onSaveSnapshot: (String) -> Unit,
    onRestoreVersion: (ProjectVersionMeta) -> Unit,
    onDeleteVersion: (ProjectVersionMeta) -> Unit,
    onDismiss: () -> Unit
) {
    var snapshotLabel by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${project.name} · Versions (${versions.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = snapshotLabel,
                        onValueChange = { snapshotLabel = it },
                        placeholder = { Text("Snapshot label...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("version_label_input")
                    )
                    Button(
                        onClick = {
                            onSaveSnapshot(snapshotLabel.ifBlank { "Manual Checkpoint" })
                            snapshotLabel = ""
                        },
                        modifier = Modifier.testTag("save_version_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Save Snapshot", modifier = Modifier.size(16.dp))
                    }
                }

                if (versions.isEmpty()) {
                    Text("No saved snapshots yet. Create one above to preserve a restore point.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(versions, key = { it.id }) { ver ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(StudioCharcoal)
                                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "v${ver.versionNumber} · ${ver.label}",
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${VersionSourceKind.fromRaw(ver.sourceKind).displayName} · ${ver.fileCount} files (${(ver.sizeBytes / 1024).coerceAtLeast(1)} KB)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                Row {
                                    IconButton(
                                        onClick = { onRestoreVersion(ver) },
                                        modifier = Modifier.testTag("restore_version_${ver.id}")
                                    ) {
                                        Icon(Icons.Filled.Restore, contentDescription = "Restore Version", tint = CyanSpark)
                                    }
                                    IconButton(
                                        onClick = { onDeleteVersion(ver) },
                                        modifier = Modifier.testTag("delete_version_${ver.id}")
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete Version", tint = RoseError)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun DuplicateProjectDialog(
    sourceProject: StudioProject,
    onDismiss: () -> Unit,
    onConfirm: (newName: String, newPackage: String) -> Unit
) {
    var name by remember { mutableStateOf("${sourceProject.name} Copy") }
    var pkg by remember { mutableStateOf("${sourceProject.packageName}.copy") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Duplicate '${sourceProject.name}'") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("New App Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("duplicate_name_input")
                )
                OutlinedTextField(
                    value = pkg,
                    onValueChange = { pkg = it },
                    label = { Text("New Package Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("duplicate_package_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, pkg) },
                modifier = Modifier.testTag("confirm_duplicate_project_button")
            ) {
                Text("Duplicate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RenameProjectDialog(
    project: StudioProject,
    onDismiss: () -> Unit,
    onConfirm: (newName: String) -> Unit
) {
    var name by remember { mutableStateOf(project.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Project") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Project Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("rename_project_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_rename_project_button")
            ) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
