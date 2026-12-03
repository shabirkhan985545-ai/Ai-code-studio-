package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiChatMessage
import com.example.model.AiProjectMemory
import com.example.model.CodeLanguage
import com.example.model.OneClickStageProgress
import com.example.model.StageState
import com.example.model.StudioProject
import com.example.ui.AiTaskState
import com.example.ui.components.AiProjectMemoryCard
import com.example.ui.components.OneClickPipelineCard
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseError
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCharcoal
import com.example.ui.theme.StudioPrimaryGradient
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiBuilderScreen(
    activeProject: StudioProject?,
    chatMessages: List<AiChatMessage>,
    aiTaskState: AiTaskState,
    oneClickStages: List<OneClickStageProgress>,
    projectMemory: AiProjectMemory?,
    onGenerateApp: (prompt: String, language: CodeLanguage) -> Unit,
    onSendChatCommand: (String) -> Unit,
    onAddPreservedFeature: (String) -> Unit,
    onFixAllErrors: () -> Unit,
    onOpenEditor: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenBuild: () -> Unit,
    onClearError: () -> Unit
) {
    var selectedMode by remember { mutableIntStateOf(0) }
    var promptText by remember { mutableStateOf("") }
    var selectedLanguage by remember { mutableStateOf(CodeLanguage.KOTLIN) }
    var chatInput by remember { mutableStateOf("") }

    val examplePrompts = listOf(
        "Create a shopping application.",
        "Create a WhatsApp-like messaging app.",
        "Create a music player.",
        "Create a calculator.",
        "Create a video streaming app.",
        "Create a social media application.",
        "Create a food delivery app.",
        "Create a school management application."
    )

    val chatCommands = listOf(
        "Add login and signup.",
        "Change app theme to blue.",
        "Add Firebase authentication.",
        "Add payment gateway.",
        "Add a bottom navigation bar.",
        "Add push notifications.",
        "Fix all errors.",
        "Improve UI design.",
        "Add splash screen.",
        "Add a profile page."
    )

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedMode) {
            Tab(
                selected = selectedMode == 0,
                onClick = { selectedMode = 0 },
                text = { Text("Prompt to App") },
                modifier = Modifier.testTag("tab_prompt_to_app")
            )
            Tab(
                selected = selectedMode == 1,
                onClick = { selectedMode = 1 },
                text = { Text("AI Coding Chat") },
                modifier = Modifier.testTag("tab_ai_chat")
            )
        }

        if (aiTaskState is AiTaskState.Running) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurfaceElevated)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = aiTaskState.stage,
                        style = MaterialTheme.typography.labelLarge,
                        color = CyanSpark
                    )
                }
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        if (aiTaskState is AiTaskState.Error) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RoseError.copy(alpha = 0.14f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = RoseError)
                    Text(aiTaskState.message, style = MaterialTheme.typography.bodySmall, color = RoseError)
                }
                TextButton(onClick = onClearError) { Text("Dismiss") }
            }
        }

        if (selectedMode == 0) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("AI Prompt to Android App", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Gemini plans the architecture, generates Kotlin or Java screens, Gradle scripts, manifest, and prepares your project for preview and building.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Target Language:", style = MaterialTheme.typography.labelLarge)
                    CodeLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = selectedLanguage == lang,
                            onClick = { selectedLanguage = lang },
                            label = { Text(lang.displayName) },
                            modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}")
                        )
                    }
                }

                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = { Text(stringResource(R.string.prompt_placeholder)) },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_prompt_input")
                )

                Button(
                    onClick = { onGenerateApp(promptText, selectedLanguage) },
                    enabled = promptText.isNotBlank() && aiTaskState !is AiTaskState.Running,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("generate_app_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.generate_app), style = MaterialTheme.typography.titleMedium)
                }

                val hasActiveOrFinishedStage = oneClickStages.any { it.state != StageState.PENDING }
                if (aiTaskState is AiTaskState.Running || hasActiveOrFinishedStage) {
                    OneClickPipelineCard(
                        stages = oneClickStages,
                        modifier = Modifier.testTag("ai_builder_pipeline_card")
                    )
                }

                Text("Example App Prompts", style = MaterialTheme.typography.titleMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    examplePrompts.forEachIndexed { idx, sample ->
                        AssistChip(
                            onClick = { promptText = sample },
                            label = { Text(sample, style = MaterialTheme.typography.bodySmall) },
                            modifier = Modifier.testTag("example_prompt_$idx")
                        )
                    }
                }

                if (activeProject != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp)),
                        colors = CardDefaults.cardColors(containerColor = StudioSurface)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Active Project: ${activeProject.name}", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onOpenPreview, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Preview")
                                }
                                OutlinedButton(onClick = onOpenEditor, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Edit Code")
                                }
                                OutlinedButton(onClick = onOpenBuild, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Build")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // AI Coding Chat Assistant
            Column(modifier = Modifier.fillMaxSize()) {
                if (activeProject == null) {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text("Create or select a project first so AI Chat can modify its real files.", color = TextSecondary)
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioCharcoal)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Context: ${activeProject.name}", style = MaterialTheme.typography.titleSmall)
                            Text("${activeProject.packageName} · ${activeProject.language}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        OutlinedButton(onClick = onFixAllErrors, enabled = aiTaskState !is AiTaskState.Running) {
                            Text("Fix Errors")
                        }
                    }

                    AiProjectMemoryCard(
                        memory = projectMemory,
                        onAddPreservedFeature = onAddPreservedFeature
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        chatCommands.forEach { cmd ->
                            AssistChip(
                                onClick = {
                                    if (cmd == "Fix all errors.") onFixAllErrors() else onSendChatCommand(cmd)
                                },
                                label = { Text(cmd, style = MaterialTheme.typography.bodySmall) }
                            )
                        }
                    }

                    val listState = rememberLazyListState()
                    LaunchedEffect(chatMessages.size) {
                        if (chatMessages.isNotEmpty()) {
                            listState.animateScrollToItem(chatMessages.lastIndex)
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (chatMessages.isEmpty()) {
                            item {
                                Text(
                                    "Ask AI to add login, change theme colors, add navigation, fix errors, or refactor screens. Changes are applied directly to project files on disk.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary
                                )
                            }
                        } else {
                            items(chatMessages, key = { it.id }) { msg ->
                                val isUser = msg.role == "USER"
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (isUser) ElectricViolet.copy(alpha = 0.25f) else StudioSurface)
                                            .border(
                                                1.dp,
                                                if (isUser) ElectricViolet.copy(alpha = 0.6f) else StudioBorder,
                                                RoundedCornerShape(16.dp)
                                            )
                                            .padding(12.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                            if (msg.modifiedFiles.isNotEmpty()) {
                                                Text(
                                                    "Modified: ${msg.modifiedFiles.joinToString(", ")}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = EmeraldSuccess
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StudioCharcoal)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it },
                            placeholder = { Text("Modify app (e.g. Add splash screen)...") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ai_chat_input")
                        )
                        IconButton(
                            onClick = {
                                val cmd = chatInput
                                chatInput = ""
                                onSendChatCommand(cmd)
                            },
                            enabled = chatInput.isNotBlank() && aiTaskState !is AiTaskState.Running,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(StudioPrimaryGradient)
                                .testTag("ai_chat_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send AI modification", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}
