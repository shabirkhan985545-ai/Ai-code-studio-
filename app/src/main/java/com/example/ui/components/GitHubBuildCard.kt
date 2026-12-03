package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.GitHubSigningSecretStatus
import com.example.model.GitHubArtifact
import com.example.model.GitHubCommitSummary
import com.example.model.GitHubWorkflowErrorDetail
import com.example.model.GitHubWorkflowPhase
import com.example.model.GitHubWorkflowRun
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
import java.io.File

@Composable
fun GitHubBuildCard(
    tokenConfigured: Boolean,
    repoOwner: String,
    repoName: String,
    repoUrl: String,
    branch: String,
    phase: GitHubWorkflowPhase,
    statusDetail: String?,
    isBusy: Boolean,
    commits: List<GitHubCommitSummary>,
    runs: List<GitHubWorkflowRun>,
    errors: List<GitHubWorkflowErrorDetail>,
    artifacts: List<GitHubArtifact>,
    signingStatus: GitHubSigningSecretStatus?,
    downloadedApk: File?,
    downloadedAab: File?,
    downloadedSourceZip: File?,
    onPushAndBuild: (String) -> Unit,
    onRefresh: () -> Unit,
    onDownloadArtifact: (GitHubArtifact) -> Unit,
    onDownloadSourceZip: () -> Unit,
    onInstallApk: () -> Unit,
    onShareFile: (File) -> Unit,
    onOpenGitHubSettings: () -> Unit
) {
    val context = LocalContext.current
    var commitMessage by remember { mutableStateOf("") }
    var showCommitHistory by remember { mutableStateOf(false) }

    val repoLinked = tokenConfigured && repoOwner.isNotBlank() && repoName.isNotBlank()
    val phaseColor = when (phase) {
        GitHubWorkflowPhase.COMPLETED_SUCCESS -> EmeraldSuccess
        GitHubWorkflowPhase.COMPLETED_FAILURE, GitHubWorkflowPhase.ERROR -> RoseError
        GitHubWorkflowPhase.VALIDATING, GitHubWorkflowPhase.PUSHING,
        GitHubWorkflowPhase.TRIGGERING, GitHubWorkflowPhase.RUNNING -> CyanSpark
        GitHubWorkflowPhase.IDLE -> TextMuted
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, phaseColor.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
        colors = CardDefaults.cardColors(containerColor = StudioSurface)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = ElectricBlue)
                    Text("GitHub Actions CI/CD", style = MaterialTheme.typography.titleMedium)
                }
                StatusPill(phase.label, phaseColor)
            }

            if (!repoLinked) {
                Text(
                    text = if (!tokenConfigured) {
                        "Connect your GitHub account in Profile -> GitHub Integration to create/link 'ai-code-studio', push source code, and build real APK & AAB artifacts via GitHub Actions."
                    } else {
                        "GitHub connected. Select or create a repository (e.g., ai-code-studio) in Profile -> GitHub Integration."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                OutlinedButton(
                    onClick = onOpenGitHubSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_open_settings_button")
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Configure GitHub Integration")
                }
                return@Column
            }

            // Clickable Repository Link
            if (repoUrl.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioObsidian)
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl)))
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("$repoOwner/$repoName ($branch)", style = MaterialTheme.typography.labelLarge, color = CyanSpark)
                        Text(
                            text = repoUrl,
                            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open GitHub Repository",
                        tint = CyanSpark,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (!statusDetail.isNullOrBlank()) {
                Text(statusDetail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }

            if (isBusy || phase == GitHubWorkflowPhase.RUNNING || phase == GitHubWorkflowPhase.PUSHING || phase == GitHubWorkflowPhase.TRIGGERING) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Signing Secrets Status Banner
            if (signingStatus != null && !signingStatus.allConfigured) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AmberWarning.copy(alpha = 0.12f))
                        .border(1.dp, AmberWarning.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (!signingStatus.accessGranted) {
                            "Debug APK builds automatically on GitHub Actions. Release APK/AAB require repository secrets (ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD)."
                        } else {
                            "Missing release signing secrets: ${signingStatus.missingSecrets.joinToString(", ")}. Workflow builds Debug APK until configured."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning
                    )
                }
            }

            OutlinedTextField(
                value = commitMessage,
                onValueChange = { commitMessage = it },
                label = { Text("Commit message (optional)") },
                placeholder = { Text("Update project & build APK/AAB") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("github_commit_message_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onPushAndBuild(commitMessage) },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("github_push_build_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) {
                    Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Push & Build on GitHub")
                }
                OutlinedButton(
                    onClick = onRefresh,
                    enabled = !isBusy,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("github_refresh_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh GitHub Status", modifier = Modifier.size(18.dp))
                }
            }

            // Build Errors from GitHub Actions
            if (errors.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(RoseError.copy(alpha = 0.12f))
                        .border(1.dp, RoseError.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = RoseError, modifier = Modifier.size(16.dp))
                        Text("GitHub Actions Build Errors", style = MaterialTheme.typography.labelLarge, color = RoseError)
                    }
                    errors.forEach { err ->
                        Text(
                            text = "• ${err.jobName} -> ${err.stepName} (${err.conclusion})",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = TextSecondary
                        )
                    }
                }
            }

            // Workflow Build History (up to 5 recent GitHub Actions runs)
            if (runs.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("GitHub Workflow Build History", style = MaterialTheme.typography.labelLarge, color = CyanSpark)
                    runs.take(5).forEach { run ->
                        val runStatusLabel = run.conclusion ?: run.status
                        val runColor = when (run.conclusion) {
                            "success" -> EmeraldSuccess
                            "failure", "cancelled", "timed_out" -> RoseError
                            else -> CyanSpark
                        }
                        val buildDate = run.createdAtIso.take(16).replace("T", " ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioCharcoal)
                                .clickable {
                                    if (run.htmlUrl.isNotBlank()) {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(run.htmlUrl))) }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Run #${run.id} · ${run.headSha.take(7)} (${run.event})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (buildDate.isNotBlank()) buildDate else "Queued",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            StatusPill(runStatusLabel, runColor)
                        }
                    }
                }
            }

            // GitHub Actions Artifacts (APK & AAB Downloads)
            if (artifacts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("GitHub Build Artifacts", style = MaterialTheme.typography.labelLarge, color = EmeraldSuccess)
                    artifacts.forEach { art ->
                        val artDate = art.createdAtIso.take(16).replace("T", " ")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(StudioSurfaceElevated)
                                .border(1.dp, EmeraldSuccess.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(art.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${art.sizeInBytes / 1024} KB · ${if (art.expired) "Expired" else "Ready"}${if (artDate.isNotBlank()) " · $artDate" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Button(
                                onClick = { onDownloadArtifact(art) },
                                enabled = !isBusy && !art.expired,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                modifier = Modifier.testTag("github_download_artifact_${art.id}")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Fetch")
                            }
                        }
                    }
                }
            }

            // Extracted & Verified APK / AAB Actions
            if (downloadedApk != null && downloadedApk.exists()) {
                Text(
                    text = "APK: ${downloadedApk.name} (${downloadedApk.length() / 1024} KB)",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldSuccess
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onInstallApk,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("github_install_apk_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess)
                    ) {
                        Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Install APK")
                    }
                    OutlinedButton(
                        onClick = { onShareFile(downloadedApk) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share APK")
                    }
                }
            }

            if (downloadedAab != null && downloadedAab.exists()) {
                OutlinedButton(
                    onClick = { onShareFile(downloadedAab) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_share_aab_button")
                ) {
                    Icon(Icons.Filled.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share / Download AAB (${downloadedAab.name}, ${downloadedAab.length() / 1024} KB)")
                }
            }

            // Complete Repository Source Code ZIP Download
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDownloadSourceZip,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("github_download_source_zip_button")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Download GitHub Source ZIP")
                }
                if (downloadedSourceZip != null && downloadedSourceZip.exists()) {
                    OutlinedButton(
                        onClick = { onShareFile(downloadedSourceZip) },
                        modifier = Modifier.testTag("github_share_source_zip_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${downloadedSourceZip.length() / 1024} KB")
                    }
                }
            }

            // Commit History Toggle & List
            if (commits.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCommitHistory = !showCommitHistory }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Latest: ${commits.first().shortSha} · ${commits.first().message}",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    IconButton(onClick = { showCommitHistory = !showCommitHistory }) {
                        Icon(
                            if (showCommitHistory) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = "Toggle Commit History"
                        )
                    }
                }

                if (showCommitHistory) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(StudioObsidian)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        commits.take(8).forEach { commit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (commit.htmlUrl.isNotBlank()) {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(commit.htmlUrl))) }
                                        }
                                    },
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = commit.shortSha,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = CyanSpark
                                )
                                Text(
                                    text = commit.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
