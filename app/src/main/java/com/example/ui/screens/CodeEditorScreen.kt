package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CodeDiagnostic
import com.example.model.DiagnosticSeverity
import com.example.model.ProjectFileNode
import com.example.model.StudioProject
import com.example.ui.AiTaskState
import com.example.ui.EditorTab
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
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CodeEditorScreen(
    activeProject: StudioProject?,
    fileTree: List<ProjectFileNode>,
    openTabs: List<EditorTab>,
    selectedTabPath: String,
    diagnostics: List<CodeDiagnostic>,
    editorFontSizeSp: Int,
    wordWrap: Boolean,
    aiTaskState: AiTaskState,
    aiExplanation: String?,
    onOpenFile: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onUpdateContent: (String) -> Unit,
    onSaveFile: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onFormat: () -> Unit,
    onReplaceAll: (String, String) -> Int,
    onCreateFileOrFolder: (String, Boolean) -> Unit,
    onRenamePath: (String, String) -> Unit,
    onDeletePath: (String) -> Unit,
    onShareZip: () -> Unit,
    onAiGenerateInFile: (String) -> Unit,
    onAiExplainFile: () -> Unit,
    onDismissAiExplanation: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenBuild: () -> Unit
) {
    if (activeProject == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("No active project. Create or select a project to start coding.", color = TextSecondary)
        }
        return
    }

    val clipboard = LocalClipboardManager.current
    val activeTab = openTabs.firstOrNull { it.relativePath == selectedTabPath }

    var showExplorer by remember { mutableStateOf(false) }
    var showSearchReplace by remember { mutableStateOf(false) }
    var findText by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf<Boolean?>(null) } // true=folder, false=file
    var createPathInput by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<String?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var showAiGenDialog by remember { mutableStateOf(false) }
    var aiGenInstruction by remember { mutableStateOf("") }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }

    val autocompleteTokens = remember(activeTab?.relativePath) {
        val ext = activeTab?.relativePath?.substringAfterLast('.', "").orEmpty().lowercase()
        when (ext) {
            "kt", "kts" -> listOf("fun ", "val ", "var ", "class ", "override ", "@Composable\n", "remember { }", "Scaffold(", "Button(", "Text(\"\")", "import ")
            "java" -> listOf("public class ", "private ", "protected ", "@Override\n", "void ", "String ", "findViewById(", "import ")
            "xml" -> listOf("<LinearLayout", "<TextView", "<Button", "android:layout_width=\"match_parent\"", "android:layout_height=\"wrap_content\"", "android:text=\"\"")
            else -> listOf("{", "}", "()", "implementation(\"\")", "true", "false")
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val wideLayout = maxWidth >= 700.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Top IDE Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioCharcoal)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!wideLayout) {
                    IconButton(onClick = { showExplorer = !showExplorer }, modifier = Modifier.testTag("toggle_explorer_button")) {
                        Icon(
                            if (showExplorer) Icons.Filled.FolderOpen else Icons.Filled.Folder,
                            contentDescription = "File Explorer",
                            tint = ElectricViolet
                        )
                    }
                }
                IconButton(onClick = onUndo, enabled = (activeTab?.undoStack?.isNotEmpty() == true)) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                }
                IconButton(onClick = onRedo, enabled = (activeTab?.redoStack?.isNotEmpty() == true)) {
                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                }
                IconButton(onClick = onSaveFile, enabled = activeTab != null, modifier = Modifier.testTag("editor_save_button")) {
                    Icon(Icons.Filled.Save, contentDescription = "Save File", tint = EmeraldSuccess)
                }
                IconButton(onClick = onFormat, enabled = activeTab != null) {
                    Icon(Icons.AutoMirrored.Filled.FormatIndentIncrease, contentDescription = "Format Code")
                }
                IconButton(onClick = { showSearchReplace = !showSearchReplace }) {
                    Icon(Icons.Filled.FindReplace, contentDescription = "Search & Replace")
                }
                IconButton(
                    onClick = {
                        activeTab?.let { clipboard.setText(AnnotatedString(it.content)) }
                    },
                    enabled = activeTab != null
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy All")
                }
                IconButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text
                        if (!pasted.isNullOrEmpty() && activeTab != null) {
                            onUpdateContent(activeTab.content + "\n" + pasted)
                        }
                    },
                    enabled = activeTab != null
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = "Paste")
                }
                IconButton(
                    onClick = { showAiGenDialog = true },
                    enabled = activeTab != null && aiTaskState !is AiTaskState.Running,
                    modifier = Modifier.testTag("editor_ai_generate_button")
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = "AI Generate Code", tint = ElectricViolet)
                }
                IconButton(
                    onClick = onAiExplainFile,
                    enabled = activeTab != null && aiTaskState !is AiTaskState.Running,
                    modifier = Modifier.testTag("editor_ai_explain_button")
                ) {
                    Icon(Icons.Filled.HelpOutline, contentDescription = "AI Explain Code", tint = CyanSpark)
                }
                IconButton(onClick = onOpenPreview, modifier = Modifier.testTag("editor_preview_button")) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = "Live Preview", tint = ElectricBlue)
                }
                IconButton(onClick = onOpenBuild, modifier = Modifier.testTag("editor_build_button")) {
                    Icon(Icons.Filled.Build, contentDescription = "Build APK/AAB", tint = EmeraldSuccess)
                }
                IconButton(onClick = onShareZip) {
                    Icon(Icons.Filled.Share, contentDescription = "Export Project ZIP")
                }
            }

            if (aiTaskState is AiTaskState.Running) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Search & Replace Bar
            AnimatedVisibility(visible = showSearchReplace) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioSurface)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = findText,
                        onValueChange = { findText = it },
                        label = { Text("Find") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = replaceText,
                        onValueChange = { replaceText = it },
                        label = { Text("Replace") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onReplaceAll(findText, replaceText) }) {
                        Text("Replace")
                    }
                }
            }

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // File Explorer Pane (always visible on wide screens, toggleable on phone)
                if (wideLayout || showExplorer) {
                    FileExplorerPane(
                        projectName = activeProject.name,
                        fileTree = fileTree,
                        selectedPath = selectedTabPath,
                        onSelectFile = {
                            onOpenFile(it)
                            if (!wideLayout) showExplorer = false
                        },
                        onCreateFile = {
                            createPathInput = "app/src/main/java/${activeProject.packageName.replace('.', '/')}/NewScreen.kt"
                            showCreateDialog = false
                        },
                        onCreateFolder = {
                            createPathInput = "app/src/main/java/${activeProject.packageName.replace('.', '/')}/components"
                            showCreateDialog = true
                        },
                        onRename = { path ->
                            renameTarget = path
                            renameInput = path.substringAfterLast('/')
                        },
                        onDelete = onDeletePath,
                        modifier = Modifier
                            .width(if (wideLayout) 250.dp else 240.dp)
                            .fillMaxHeight()
                    )
                }

                // Main Code Editor Area
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    // Open File Tabs
                    if (openTabs.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StudioObsidian)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            openTabs.forEach { tab ->
                                val selected = tab.relativePath == selectedTabPath
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) StudioSurfaceElevated else StudioCharcoal)
                                        .border(
                                            1.dp,
                                            if (selected) ElectricViolet else StudioBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onOpenFile(tab.relativePath) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = tab.relativePath.substringAfterLast('/') + if (tab.dirty) " •" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) Color.White else TextSecondary,
                                        maxLines = 1
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Close tab",
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable { onCloseTab(tab.relativePath) },
                                        tint = TextMuted
                                    )
                                }
                            }
                        }
                    }

                    // Editor Text Surface with Line Numbers + Syntax Highlighting
                    if (activeTab == null) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Open a file from the File Explorer to edit.", color = TextSecondary)
                        }
                    } else {
                        val fileDiagnostics = diagnostics.filter { it.relativePath == activeTab.relativePath }
                        val errorLines = fileDiagnostics.filter { it.severity == DiagnosticSeverity.ERROR }.map { it.line }.toSet()

                        SyntaxCodeCanvas(
                            content = activeTab.content,
                            relativePath = activeTab.relativePath,
                            fontSizeSp = editorFontSizeSp,
                            wordWrap = wordWrap,
                            errorLines = errorLines,
                            onContentChange = onUpdateContent,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )

                        // Auto-completion Quick Insert Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StudioCharcoal)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            autocompleteTokens.forEach { token ->
                                AssistChip(
                                    onClick = { onUpdateContent(activeTab.content + token) },
                                    label = {
                                        Text(
                                            text = token.trim().replace("\n", ""),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // Diagnostics Status Footer
                    val errCount = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }
                    val warnCount = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioSurface)
                            .clickable { showDiagnosticsSheet = true }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Filled.Error,
                                contentDescription = null,
                                tint = if (errCount > 0) RoseError else if (warnCount > 0) AmberWarning else EmeraldSuccess,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "$errCount errors · $warnCount warnings (tap to inspect)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = activeTab?.relativePath ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog != null) {
        val isFolder = showCreateDialog == true
        AlertDialog(
            onDismissRequest = { showCreateDialog = null },
            title = { Text(if (isFolder) "Create Folder" else "Create File") },
            text = {
                OutlinedTextField(
                    value = createPathInput,
                    onValueChange = { createPathInput = it },
                    label = { Text("Relative path from project root") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateFileOrFolder(createPathInput, isFolder)
                    showCreateDialog = null
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = null }) { Text("Cancel") }
            }
        )
    }

    if (renameTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename File / Folder") },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("New name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenamePath(renameTarget!!, renameInput)
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showAiGenDialog) {
        AlertDialog(
            onDismissRequest = { showAiGenDialog = false },
            title = { Text("AI Code Generation") },
            text = {
                OutlinedTextField(
                    value = aiGenInstruction,
                    onValueChange = { aiGenInstruction = it },
                    label = { Text("Describe code to add or refactor in this file") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val prompt = aiGenInstruction
                    aiGenInstruction = ""
                    showAiGenDialog = false
                    onAiGenerateInFile(prompt)
                }) { Text("Apply AI Edit") }
            },
            dismissButton = {
                TextButton(onClick = { showAiGenDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (!aiExplanation.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = onDismissAiExplanation,
            title = { Text("AI Code Explanation") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(aiExplanation, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                Button(onClick = onDismissAiExplanation) { Text("Close") }
            }
        )
    }

    if (showDiagnosticsSheet) {
        AlertDialog(
            onDismissRequest = { showDiagnosticsSheet = false },
            title = { Text("Compiler & Static Diagnostics") },
            text = {
                if (diagnostics.isEmpty()) {
                    Text("All project XML, Kotlin/Java, and Gradle files passed static checks.", color = EmeraldSuccess)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(diagnostics) { d ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(StudioCharcoal)
                                    .clickable {
                                        showDiagnosticsSheet = false
                                        onOpenFile(d.relativePath)
                                    }
                                    .padding(10.dp)
                            ) {
                                Text(
                                    "${d.relativePath}:${d.line}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (d.severity == DiagnosticSeverity.ERROR) RoseError else AmberWarning
                                )
                                Text(d.message, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showDiagnosticsSheet = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun FileExplorerPane(
    projectName: String,
    fileTree: List<ProjectFileNode>,
    selectedPath: String,
    onSelectFile: (String) -> Unit,
    onCreateFile: () -> Unit,
    onCreateFolder: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.border(1.dp, StudioBorder),
        color = StudioCharcoal
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurface)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = projectName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onCreateFile, modifier = Modifier.size(34.dp).testTag("new_file_button")) {
                    Icon(Icons.Filled.Add, contentDescription = "New File", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onCreateFolder, modifier = Modifier.size(34.dp).testTag("new_folder_button")) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = "New Folder", modifier = Modifier.size(18.dp))
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                items(fileTree, key = { it.relativePath }) { node ->
                    val isSelected = node.relativePath == selectedPath
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) ElectricViolet.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable(enabled = !node.directory) { onSelectFile(node.relativePath) }
                            .padding(start = (10 + node.depth * 12).dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (node.directory) Icons.Filled.Folder else Icons.Filled.Description,
                                contentDescription = null,
                                tint = if (node.directory) AmberWarning else CyanSpark,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = node.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isSelected) Color.White else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!node.directory) {
                            Row {
                                Icon(
                                    Icons.Filled.DriveFileRenameOutline,
                                    contentDescription = "Rename",
                                    tint = TextMuted,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onRename(node.relativePath) }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Delete",
                                    tint = RoseError.copy(alpha = 0.8f),
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onDelete(node.relativePath) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SyntaxCodeCanvas(
    content: String,
    relativePath: String,
    fontSizeSp: Int,
    wordWrap: Boolean,
    errorLines: Set<Int>,
    onContentChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var tfv by remember(relativePath, content) {
        mutableStateOf(TextFieldValue(content, TextRange(content.length)))
    }
    val lines = remember(tfv.text) { tfv.text.split('\n') }
    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val codeStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp + 6).sp,
        color = TextPrimary
    )
    val syntaxTransform = remember(relativePath) { SyntaxHighlightTransformation(relativePath) }

    Row(
        modifier = modifier
            .background(StudioObsidian)
            .verticalScroll(verticalScroll)
            .padding(vertical = 8.dp)
    ) {
        // Line numbers gutter
        Column(
            modifier = Modifier
                .background(StudioCharcoal)
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.End
        ) {
            lines.forEachIndexed { idx, _ ->
                val lineNum = idx + 1
                val hasError = lineNum in errorLines
                Text(
                    text = lineNum.toString(),
                    style = codeStyle.copy(
                        color = if (hasError) RoseError else TextMuted,
                        fontWeight = if (hasError) FontWeight.Bold else FontWeight.Normal
                    )
                )
            }
        }

        val editorModifier = if (wordWrap) {
            Modifier.weight(1f).padding(horizontal = 10.dp)
        } else {
            Modifier.weight(1f).horizontalScroll(horizontalScroll).padding(horizontal = 10.dp)
        }

        BasicTextField(
            value = tfv,
            onValueChange = { next ->
                tfv = next
                if (next.text != content) {
                    onContentChange(next.text)
                }
            },
            textStyle = codeStyle,
            cursorBrush = SolidColor(ElectricViolet),
            visualTransformation = syntaxTransform,
            modifier = editorModifier.testTag("code_editor_text_field")
        )
    }
}

private class SyntaxHighlightTransformation(relativePath: String) : VisualTransformation {
    private val ext = relativePath.substringAfterLast('.', "").lowercase()
    private val keywords = setOf(
        "package", "import", "class", "interface", "object", "data", "sealed", "enum",
        "fun", "val", "var", "if", "else", "when", "for", "while", "return", "try", "catch",
        "override", "private", "public", "protected", "suspend", "true", "false", "null",
        "new", "void", "extends", "implements", "static", "final", "plugins", "android", "dependencies"
    )
    private val tokenRegex = Regex(
        """(//[^\n]*|/\*[\s\S]*?\*/|<!--[\s\S]*?-->|"(?:\\.|[^"\\])*"|@[A-Za-z_][A-Za-z0-9_]*|</?[A-Za-z0-9_.:-]+|\b[A-Za-z_][A-Za-z0-9_]*\b)"""
    )

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val highlighted = buildAnnotatedString {
            append(raw)
            if (raw.length > 60_000) return@buildAnnotatedString
            tokenRegex.findAll(raw).forEach { match ->
                val tok = match.value
                val style = when {
                    tok.startsWith("//") || tok.startsWith("/*") || tok.startsWith("<!--") ->
                        SpanStyle(color = Color(0xFF6B7896))
                    tok.startsWith("\"") ->
                        SpanStyle(color = Color(0xFF34D399))
                    tok.startsWith("@") ->
                        SpanStyle(color = Color(0xFFFBBF24))
                    tok.startsWith("<") ->
                        SpanStyle(color = Color(0xFF60A5FA), fontWeight = FontWeight.Medium)
                    tok in keywords ->
                        SpanStyle(color = Color(0xFFC084FC), fontWeight = FontWeight.SemiBold)
                    tok.firstOrNull()?.isUpperCase() == true && ext != "txt" && ext != "md" ->
                        SpanStyle(color = Color(0xFF38BDF8))
                    else -> null
                }
                if (style != null) {
                    addStyle(style, match.range.first, match.range.last + 1)
                }
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}
