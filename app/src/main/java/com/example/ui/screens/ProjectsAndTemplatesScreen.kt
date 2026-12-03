package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ProjectTemplates
import com.example.model.BuildStatus
import com.example.model.CodeLanguage
import com.example.model.ProjectStorageTelemetry
import com.example.model.ProjectVersionMeta
import com.example.model.StudioProject
import com.example.ui.ProjectsUiState
import com.example.ui.components.DuplicateProjectDialog
import com.example.ui.components.ProjectVersionsDialog
import com.example.ui.components.RenameProjectDialog
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseError
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun ProjectsAndTemplatesScreen(
    projectsState: ProjectsUiState,
    activeProjectId: String,
    initialTab: Int = 0,
    storageTelemetry: ProjectStorageTelemetry,
    versionsForActiveProject: List<ProjectVersionMeta>,
    onSelectProjectOnly: (String) -> Unit,
    onSelectAndOpenEditor: (String) -> Unit,
    onSelectAndOpenPreview: (String) -> Unit,
    onSelectAndOpenBuild: (String) -> Unit,
    onCreateFromTemplate: (templateId: String, appName: String, packageName: String, language: CodeLanguage) -> Unit,
    onDuplicateProject: (StudioProject, String, String) -> Unit,
    onRenameProject: (StudioProject, String) -> Unit,
    onSaveVersionSnapshot: (String) -> Unit,
    onRestoreVersion: (ProjectVersionMeta) -> Unit,
    onDeleteVersion: (ProjectVersionMeta) -> Unit,
    onImportZip: (Uri, String) -> Unit,
    onExportZip: (Uri) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingTemplateId by remember { mutableStateOf("notes") }
    var pendingZipUri by remember { mutableStateOf<Uri?>(null) }
    var pendingZipName by remember { mutableStateOf("ImportedApp") }
    var duplicateTarget by remember { mutableStateOf<StudioProject?>(null) }
    var renameTarget by remember { mutableStateOf<StudioProject?>(null) }
    var versionsTarget by remember { mutableStateOf<StudioProject?>(null) }

    val importZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingZipUri = uri
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) onExportZip(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("My Projects") },
                modifier = Modifier.testTag("tab_my_projects")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Templates (${ProjectTemplates.allTemplates.size})") },
                modifier = Modifier.testTag("tab_templates")
            )
        }

        if (selectedTab == 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        pendingTemplateId = "notes"
                        showCreateDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("create_project_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("New Project")
                }
                OutlinedButton(
                    onClick = { importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                    modifier = Modifier.testTag("import_zip_button")
                ) {
                    Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import ZIP")
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search projects") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Transparent Storage & Service Plan Telemetry Card (No artificial project cap)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .border(1.dp, StudioBorder, RoundedCornerShape(14.dp)),
                colors = CardDefaults.cardColors(containerColor = StudioSurfaceElevated),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(storageTelemetry.planName, style = MaterialTheme.typography.labelLarge, color = CyanSpark)
                        StatusPill("${storageTelemetry.projectCount} Active", EmeraldSuccess)
                    }
                    val totalKb = ((storageTelemetry.totalWorkspaceBytes + storageTelemetry.totalVersionBytes) / 1024L).coerceAtLeast(1L)
                    Text(
                        text = "${storageTelemetry.quotaSummary} · Device storage: ${totalKb} KB (${storageTelemetry.totalVersionBytes / 1024L} KB versions)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            when (projectsState) {
                is ProjectsUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is ProjectsUiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(projectsState.message, color = RoseError)
                    }
                }
                is ProjectsUiState.Success -> {
                    val filtered = projectsState.projects.filter {
                        searchQuery.isBlank() ||
                            it.name.contains(searchQuery, ignoreCase = true) ||
                            it.packageName.contains(searchQuery, ignoreCase = true)
                    }
                    if (filtered.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "No matching projects. Create a new project, import a ZIP, or pick a template.",
                                color = TextSecondary
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filtered, key = { it.id }) { proj ->
                                ProjectItemCard(
                                    project = proj,
                                    isActive = proj.id == activeProjectId,
                                    onEdit = { onSelectAndOpenEditor(proj.id) },
                                    onPreview = { onSelectAndOpenPreview(proj.id) },
                                    onBuild = { onSelectAndOpenBuild(proj.id) },
                                    onDuplicate = { duplicateTarget = proj },
                                    onRename = { renameTarget = proj },
                                    onOpenVersions = {
                                        onSelectProjectOnly(proj.id)
                                        versionsTarget = proj
                                    },
                                    onExportZip = {
                                        onSelectProjectOnly(proj.id)
                                        exportZipLauncher.launch("${proj.name}.zip")
                                    },
                                    onDelete = { onDeleteProject(proj.id) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(ProjectTemplates.allTemplates, key = { it.id }) { tpl ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp)),
                        colors = CardDefaults.cardColors(containerColor = StudioSurface),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tpl.category.uppercase(), style = MaterialTheme.typography.labelSmall, color = CyanSpark)
                                Text(tpl.name, style = MaterialTheme.typography.titleLarge)
                                Text(tpl.tagline, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Text(tpl.defaultPackage, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = {
                                    pendingTemplateId = tpl.id
                                    showCreateDialog = true
                                },
                                modifier = Modifier.testTag("use_template_${tpl.id}")
                            ) {
                                Text("Use")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            templateId = pendingTemplateId,
            onDismiss = { showCreateDialog = false },
            onConfirm = { tplId, name, pkg, lang ->
                showCreateDialog = false
                onCreateFromTemplate(tplId, name, pkg, lang)
            }
        )
    }

    if (pendingZipUri != null) {
        AlertDialog(
            onDismissRequest = { pendingZipUri = null },
            title = { Text("Import Android ZIP Project") },
            text = {
                OutlinedTextField(
                    value = pendingZipName,
                    onValueChange = { pendingZipName = it },
                    label = { Text("Project Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val uri = pendingZipUri!!
                    pendingZipUri = null
                    onImportZip(uri, pendingZipName)
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { pendingZipUri = null }) { Text("Cancel") }
            }
        )
    }

    duplicateTarget?.let { src ->
        DuplicateProjectDialog(
            sourceProject = src,
            onDismiss = { duplicateTarget = null },
            onConfirm = { newName, newPkg ->
                duplicateTarget = null
                onDuplicateProject(src, newName, newPkg)
            }
        )
    }

    renameTarget?.let { target ->
        RenameProjectDialog(
            project = target,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget = null
                onRenameProject(target, newName)
            }
        )
    }

    versionsTarget?.let { proj ->
        ProjectVersionsDialog(
            project = proj,
            versions = versionsForActiveProject,
            onSaveSnapshot = onSaveVersionSnapshot,
            onRestoreVersion = onRestoreVersion,
            onDeleteVersion = onDeleteVersion,
            onDismiss = { versionsTarget = null }
        )
    }
}

@Composable
private fun ProjectItemCard(
    project: StudioProject,
    isActive: Boolean,
    onEdit: () -> Unit,
    onPreview: () -> Unit,
    onBuild: () -> Unit,
    onDuplicate: () -> Unit,
    onRename: () -> Unit,
    onOpenVersions: () -> Unit,
    onExportZip: () -> Unit,
    onDelete: () -> Unit
) {
    val borderColor = if (isActive) ElectricViolet else StudioBorder
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(18.dp)),
        colors = CardDefaults.cardColors(containerColor = if (isActive) StudioSurfaceElevated else StudioSurface),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(project.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (isActive) {
                            StatusPill("ACTIVE", EmeraldSuccess)
                        }
                    }
                    Text(project.packageName, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text(
                        "${project.language} · v${project.versionName} (${project.versionCode}) · ${project.fileCount} files",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Row {
                    IconButton(onClick = onRename, modifier = Modifier.testTag("rename_project_${project.id}")) {
                        Icon(Icons.Filled.Edit, contentDescription = "Rename project", tint = TextSecondary)
                    }
                    IconButton(onClick = onDuplicate, modifier = Modifier.testTag("duplicate_project_${project.id}")) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate project", tint = CyanSpark)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_project_${project.id}")) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete project", tint = RoseError)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onEdit, modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
                    Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Code")
                }
                OutlinedButton(onClick = onPreview, modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Preview")
                }
                OutlinedButton(onClick = onBuild, modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp)) {
                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Build")
                }
                IconButton(onClick = onOpenVersions, modifier = Modifier.testTag("versions_project_${project.id}")) {
                    Icon(Icons.Filled.History, contentDescription = "Project Versions", tint = ElectricViolet)
                }
                IconButton(onClick = onExportZip) {
                    Icon(Icons.Filled.FolderZip, contentDescription = "Export ZIP", tint = CyanSpark)
                }
            }
        }
    }
}

@Composable
private fun CreateProjectDialog(
    templateId: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, CodeLanguage) -> Unit
) {
    val tpl = remember(templateId) {
        ProjectTemplates.allTemplates.firstOrNull { it.id == templateId } ?: ProjectTemplates.allTemplates.first()
    }
    var appName by remember { mutableStateOf(tpl.name.removeSuffix(" App")) }
    var packageName by remember { mutableStateOf(tpl.defaultPackage) }
    var language by remember { mutableStateOf(CodeLanguage.KOTLIN) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Android Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = appName,
                    onValueChange = { appName = it },
                    label = { Text("App Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = packageName,
                    onValueChange = { packageName = it },
                    label = { Text("Package Name (Application ID)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CodeLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = language == lang,
                            onClick = { language = lang },
                            label = { Text(lang.displayName) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(tpl.id, appName, packageName, language) },
                modifier = Modifier.testTag("confirm_create_project_button")
            ) {
                Text("Create Project")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
