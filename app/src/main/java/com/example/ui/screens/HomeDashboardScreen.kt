package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ProjectTemplates
import com.example.model.BuildStatus
import com.example.model.CodeDiagnostic
import com.example.model.CodeLanguage
import com.example.model.DiagnosticSeverity
import com.example.model.OneClickStageProgress
import com.example.model.ProjectStorageTelemetry
import com.example.model.StudioProject
import com.example.ui.AiTaskState
import com.example.ui.ProjectsUiState
import com.example.ui.components.OneClickPipelineCard
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCardGradient
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.StudioPrimaryGradient
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun HomeDashboardScreen(
    projectsState: ProjectsUiState,
    activeProject: StudioProject?,
    diagnostics: List<CodeDiagnostic>,
    aiTaskState: AiTaskState,
    oneClickStages: List<OneClickStageProgress>,
    storageTelemetry: ProjectStorageTelemetry,
    onOneClickGenerate: (String, CodeLanguage) -> Unit,
    onOpenAiBuilder: () -> Unit,
    onCreateProject: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenBuildApk: () -> Unit,
    onOpenBuildAab: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit,
    onSelectProject: (String) -> Unit,
    onUseTemplate: (String) -> Unit
) {
    val projects = (projectsState as? ProjectsUiState.Success)?.projects.orEmpty()
    val errorCount = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
    var quickPrompt by remember { mutableStateOf("") }
    var quickLanguage by remember { mutableStateOf(CodeLanguage.KOTLIN) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Prompt Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, StudioBorder, RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero),
                    contentDescription = "AI Code Studio Hero",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x55080A12), Color(0xEB090B14))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Prompt to Android App",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Describe any Android app in plain English. Edit real Kotlin/Java files, preview live UI, sign & build APK/AAB.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenAiBuilder,
                            modifier = Modifier.testTag("dashboard_ai_builder_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AI App Builder")
                        }
                        OutlinedButton(
                            onClick = onCreateProject,
                            modifier = Modifier.testTag("dashboard_new_project_button")
                        ) {
                            Icon(Icons.Filled.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Project")
                        }
                    }
                }
            }
        }

        // One-Click AI App Creation
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(20.dp)),
                colors = CardDefaults.cardColors(containerColor = StudioSurface),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("One-Click AI App Creator", style = MaterialTheme.typography.titleMedium)
                        StatusPill("${storageTelemetry.projectCount} Projects • Unlimited", CyanSpark)
                    }
                    OutlinedTextField(
                        value = quickPrompt,
                        onValueChange = { quickPrompt = it },
                        placeholder = { Text("Describe the Android app you want to create...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_one_click_prompt_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CodeLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = quickLanguage == lang,
                                    onClick = { quickLanguage = lang },
                                    label = { Text(lang.displayName) }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val prompt = quickPrompt.trim()
                                if (prompt.isNotBlank()) {
                                    onOneClickGenerate(prompt, quickLanguage)
                                }
                            },
                            enabled = quickPrompt.isNotBlank() && aiTaskState !is AiTaskState.Running,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                            modifier = Modifier.testTag("dashboard_one_click_generate_button")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Create App")
                        }
                    }
                    if (aiTaskState is AiTaskState.Running) {
                        OneClickPipelineCard(stages = oneClickStages)
                    }
                }
            }
        }

        // Active Workspace Card
        if (activeProject != null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(StudioCardGradient)
                        .border(1.dp, ElectricViolet.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ACTIVE WORKSPACE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanSpark
                                )
                                Text(
                                    text = activeProject.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeProject.packageName} · ${activeProject.language} · ${activeProject.fileCount} files",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            StatusPill(
                                text = if (errorCount > 0) "$errorCount errors" else BuildStatus.fromRaw(activeProject.lastBuildStatus).label,
                                color = if (errorCount > 0) MaterialTheme.colorScheme.error else EmeraldSuccess
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenEditor,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("active_open_editor_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Code", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenPreview,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("active_open_preview_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Preview", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onOpenBuildApk,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("active_open_build_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Filled.Android, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Build", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Studio Tools Grid (All 10 dashboard items required)
        item {
            Text(
                text = "Studio Workspace",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(10.dp))
            val tools = listOf(
                DashboardTool("AI App Builder", "Generate from prompt", Icons.Filled.AutoAwesome, ElectricViolet, "tile_ai_builder", onOpenAiBuilder),
                DashboardTool("New Project", "Kotlin / Java / ZIP", Icons.Filled.AddCircle, ElectricBlue, "tile_new_project", onCreateProject),
                DashboardTool("My Projects", "${projects.size} saved apps", Icons.Filled.FolderOpen, CyanSpark, "tile_my_projects", onOpenProjects),
                DashboardTool("Templates", "10 ready-made apps", Icons.Filled.DashboardCustomize, EmeraldSuccess, "tile_templates", onOpenTemplates),
                DashboardTool("Code Editor", "IDE & diagnostics", Icons.Filled.Code, Color(0xFFF59E0B), "tile_code_editor", onOpenEditor),
                DashboardTool("Live Preview", "Interactive frame", Icons.Filled.PhoneAndroid, Color(0xFFEC4899), "tile_live_preview", onOpenPreview),
                DashboardTool("APK Builder", "Debug & Signed APK", Icons.Filled.Android, EmeraldSuccess, "tile_apk_builder", onOpenBuildApk),
                DashboardTool("AAB Builder", "Play bundleRelease", Icons.Filled.Archive, ElectricViolet, "tile_aab_builder", onOpenBuildAab),
                DashboardTool("Settings", "SDK, icon & runner", Icons.Filled.Settings, TextSecondary, "tile_settings", onOpenSettings),
                DashboardTool("User Profile", "Account & signing", Icons.Filled.Person, ElectricBlue, "tile_profile", onOpenProfile)
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tools.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { tool ->
                            DashboardTile(
                                tool = tool,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Recent Projects
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Recent Projects", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "See all",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricViolet,
                    modifier = Modifier
                        .clickable(onClick = onOpenProjects)
                        .padding(8.dp)
                )
            }
            if (projects.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = StudioSurface)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("No projects yet", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Tap AI App Builder or pick a template below to generate your first Android project.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(projects.take(6), key = { it.id }) { proj ->
                        Card(
                            modifier = Modifier
                                .width(230.dp)
                                .clickable {
                                    onSelectProject(proj.id)
                                    onOpenEditor()
                                }
                                .testTag("recent_project_${proj.id}"),
                            colors = CardDefaults.cardColors(containerColor = StudioSurface),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(ElectricViolet)
                                    )
                                    Text(
                                        text = proj.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = proj.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${proj.language} · ${proj.fileCount} files",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Templates quick strip
        item {
            Text("Starter Templates", style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ProjectTemplates.allTemplates, key = { it.id }) { tpl ->
                    Card(
                        modifier = Modifier
                            .width(190.dp)
                            .clickable { onUseTemplate(tpl.id) }
                            .testTag("home_template_${tpl.id}"),
                        colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = tpl.category.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanSpark
                            )
                            Text(text = tpl.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = tpl.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private data class DashboardTool(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
private fun DashboardTile(
    tool: DashboardTool,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(StudioCharcoal)
            .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = tool.onClick)
            .padding(14.dp)
            .testTag(tool.tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tool.tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = tool.icon, contentDescription = tool.title, tint = tool.tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tool.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = tool.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = color)
    }
}
