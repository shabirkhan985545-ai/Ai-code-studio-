package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.StudioLocalSettings
import com.example.data.GitHubService
import com.example.data.GitHubSigningSecretStatus
import com.example.model.CodeLanguage
import com.example.model.GitHubRepo
import com.example.model.GitHubUser
import com.example.model.SigningConfigMeta
import com.example.model.StudioProject
import com.example.model.UserProfile
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseError
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.TextSecondary

@Composable
fun ProfileAndSettingsScreen(
    userProfile: UserProfile?,
    activeProject: StudioProject?,
    localSettings: StudioLocalSettings,
    signingConfigs: List<SigningConfigMeta>,
    hasLocalKeystore: Boolean,
    savedAlias: String,
    githubTokenConfigured: Boolean,
    githubUser: GitHubUser?,
    githubRepos: List<GitHubRepo>,
    githubSigningStatus: GitHubSigningSecretStatus?,
    githubBusy: Boolean,
    onConnectGitHubToken: (String) -> Unit,
    onDisconnectGitHub: () -> Unit,
    onCreateOrSelectGitHubRepo: (String, Boolean) -> Unit,
    onSelectExistingGitHubRepo: (GitHubRepo) -> Unit,
    onSetGitHubAutoPush: (Boolean) -> Unit,
    onUpdateDeveloperProfile: (String, String) -> Unit,
    onSaveProjectSettings: (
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
    ) -> Unit,
    onGenerateKeystore: (alias: String, storePass: String, keyPass: String, cn: String, org: String, cc: String) -> Unit,
    onImportKeystore: (uri: Uri, alias: String, storePass: String, keyPass: String) -> Unit,
    onSaveWorkerConfig: (url: String, token: String) -> Unit,
    onUpdateEditorPrefs: (fontSize: Int, autoSave: Boolean, wordWrap: Boolean) -> Unit
) {
    var profileNameInput by remember(userProfile?.displayName, githubUser?.name) {
        mutableStateOf(userProfile?.displayName ?: githubUser?.name ?: "Developer")
    }
    var profileEmailInput by remember(userProfile?.email) {
        mutableStateOf(userProfile?.email.orEmpty())
    }

    var workerUrlInput by remember(localSettings.buildWorkerUrl) { mutableStateOf(localSettings.buildWorkerUrl) }
    var workerTokenInput by remember(localSettings.buildWorkerToken) { mutableStateOf(localSettings.buildWorkerToken) }
    var fontSizeSlider by remember(localSettings.editorFontSizeSp) { mutableFloatStateOf(localSettings.editorFontSizeSp.toFloat()) }
    var autoSaveToggle by remember(localSettings.autoSaveEnabled) { mutableStateOf(localSettings.autoSaveEnabled) }
    var wordWrapToggle by remember(localSettings.wordWrapEnabled) { mutableStateOf(localSettings.wordWrapEnabled) }

    // Signing states (passwords stay in local memory / Android keystore prefs only)
    var ksAlias by remember(savedAlias) { mutableStateOf(savedAlias) }
    var ksStorePass by remember { mutableStateOf("") }
    var ksKeyPass by remember { mutableStateOf("") }
    var ksCn by remember { mutableStateOf(userProfile?.displayName ?: "Developer") }
    var ksOrg by remember { mutableStateOf("AI Code Studio") }
    var ksCountry by remember { mutableStateOf("US") }

    // Custom App Icon Photo Picker (zero-permission)
    var selectedIconUri by remember { mutableStateOf<Uri?>(null) }
    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedIconUri = uri
    }

    val keystoreFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && ksStorePass.isNotBlank() && ksKeyPass.isNotBlank()) {
            onImportKeystore(uri, ksAlias, ksStorePass, ksKeyPass)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Developer Profile Card (Local Room + GitHub Identity)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(20.dp)),
                colors = CardDefaults.cardColors(containerColor = StudioSurface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val photoUrl = githubUser?.avatarUrl?.takeIf { it.isNotBlank() }
                            ?: localSettings.githubAvatarUrl.takeIf { it.isNotBlank() }
                            ?: userProfile?.photoUrl
                        if (!photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = "Developer avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(56.dp).clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(ElectricViolet.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = ElectricViolet)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userProfile?.displayName ?: githubUser?.name ?: "Developer",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = if (githubTokenConfigured) {
                                    "GitHub @${githubUser?.login ?: localSettings.githubUsername.ifBlank { "connected" }}"
                                } else {
                                    "Local Studio Workspace · Connect GitHub below"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        StatusPill(
                            text = if (githubTokenConfigured) "GitHub Ready" else "Local",
                            color = if (githubTokenConfigured) EmeraldSuccess else CyanSpark
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = profileNameInput,
                            onValueChange = { profileNameInput = it },
                            label = { Text("Developer Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("profile_name_input")
                        )
                        OutlinedTextField(
                            value = profileEmailInput,
                            onValueChange = { profileEmailInput = it },
                            label = { Text("Email (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("profile_email_input")
                        )
                    }

                    OutlinedButton(
                        onClick = { onUpdateDeveloperProfile(profileNameInput, profileEmailInput) },
                        modifier = Modifier.fillMaxWidth().testTag("save_profile_button")
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Developer Profile")
                    }
                }
            }
        }

        // GitHub & GitHub Actions Integration
        item {
            var patInput by remember { mutableStateOf("") }
            var repoNameInput by remember(localSettings.githubRepoName) {
                mutableStateOf(localSettings.githubRepoName.ifBlank { "ai-code-studio" })
            }
            var privateRepo by remember { mutableStateOf(true) }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(20.dp)),
                colors = CardDefaults.cardColors(containerColor = StudioSurface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = CyanSpark)
                            Text("GitHub Integration", style = MaterialTheme.typography.titleLarge)
                        }
                        if (githubTokenConfigured) {
                            StatusPill("@${githubUser?.login ?: localSettings.githubUsername.ifBlank { "Connected" }}", EmeraldSuccess)
                        }
                    }

                    Text(
                        "Connect a GitHub Personal Access Token (repo & workflow scopes) stored privately on-device. Push code, run .github/workflows/android-build.yml, and download APK/AAB artifacts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    if (!githubTokenConfigured) {
                        OutlinedTextField(
                            value = patInput,
                            onValueChange = { patInput = it },
                            label = { Text("GitHub Personal Access Token") },
                            placeholder = { Text("ghp_... or github_pat_...") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("github_pat_input")
                        )
                        Button(
                            onClick = {
                                onConnectGitHubToken(patInput)
                                patInput = ""
                            },
                            enabled = !githubBusy && patInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("github_connect_button")
                        ) {
                            Text("Connect GitHub Account")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (localSettings.githubRepoOwner.isNotBlank() && localSettings.githubRepoName.isNotBlank()) {
                                    "Linked Repo: ${localSettings.githubRepoOwner}/${localSettings.githubRepoName}"
                                } else {
                                    "No repository linked yet"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanSpark,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = onDisconnectGitHub,
                                modifier = Modifier.testTag("github_disconnect_button")
                            ) {
                                Text("Disconnect", color = RoseError)
                            }
                        }

                        OutlinedTextField(
                            value = repoNameInput,
                            onValueChange = { repoNameInput = it },
                            label = { Text("Repository Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("github_repo_name_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = privateRepo, onClick = { privateRepo = true }, label = { Text("Private") })
                            FilterChip(selected = !privateRepo, onClick = { privateRepo = false }, label = { Text("Public") })
                        }

                        Button(
                            onClick = { onCreateOrSelectGitHubRepo(repoNameInput, privateRepo) },
                            enabled = !githubBusy && repoNameInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().testTag("github_create_repo_button")
                        ) {
                            Text("Create or Link Repository")
                        }

                        if (githubRepos.isNotEmpty()) {
                            Text("Existing Repositories", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                githubRepos.take(12).forEach { repo ->
                                    val selected = repo.name == localSettings.githubRepoName &&
                                        repo.ownerLogin == localSettings.githubRepoOwner
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectExistingGitHubRepo(repo) },
                                        label = { Text(repo.name) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto-push & trigger Actions on AI edits", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(
                                checked = localSettings.githubAutoPushEnabled,
                                onCheckedChange = onSetGitHubAutoPush,
                                modifier = Modifier.testTag("github_autopush_switch")
                            )
                        }

                        val sec = githubSigningStatus
                        val secText = when {
                            sec == null -> "GitHub Actions signing secrets: ${GitHubService.REQUIRED_RELEASE_SECRETS.joinToString(", ")}"
                            sec.allConfigured -> "All 4 GitHub release signing secrets configured."
                            else -> "Missing GitHub Actions secrets for signed Release APK/AAB: ${sec.missingSecrets.joinToString(", ")}"
                        }
                        Text(
                            text = secText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (sec?.allConfigured == true) EmeraldSuccess else AmberWarning
                        )
                    }
                }
            }
        }

        // Active App Settings
        if (activeProject != null) {
            item {
                var appName by remember(activeProject.id) { mutableStateOf(activeProject.name) }
                var pkgName by remember(activeProject.id) { mutableStateOf(activeProject.packageName) }
                var lang by remember(activeProject.id) { mutableStateOf(CodeLanguage.fromRaw(activeProject.language)) }
                var minSdk by remember(activeProject.id) { mutableStateOf(activeProject.minSdk.toString()) }
                var targetSdk by remember(activeProject.id) { mutableStateOf(activeProject.targetSdk.toString()) }
                var verCode by remember(activeProject.id) { mutableStateOf(activeProject.versionCode.toString()) }
                var verName by remember(activeProject.id) { mutableStateOf(activeProject.versionName) }
                var primaryHex by remember(activeProject.id) { mutableStateOf(activeProject.primaryColorHex) }
                var secondaryHex by remember(activeProject.id) { mutableStateOf(activeProject.secondaryColorHex) }
                var splashEnabled by remember(activeProject.id) { mutableStateOf(activeProject.splashEnabled) }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioBorder, RoundedCornerShape(20.dp)),
                    colors = CardDefaults.cardColors(containerColor = StudioSurface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("App Settings (${activeProject.name})", style = MaterialTheme.typography.titleLarge)

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (selectedIconUri != null) {
                                AsyncImage(
                                    model = selectedIconUri,
                                    contentDescription = "Selected App Icon",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    iconPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            ) {
                                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Choose App Icon")
                            }
                        }

                        OutlinedTextField(value = appName, onValueChange = { appName = it }, label = { Text("App Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = pkgName, onValueChange = { pkgName = it }, label = { Text("Package Name / Application ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CodeLanguage.entries.forEach { l ->
                                FilterChip(selected = lang == l, onClick = { lang = l }, label = { Text(l.displayName) })
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = minSdk, onValueChange = { minSdk = it }, label = { Text("Min SDK") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = targetSdk, onValueChange = { targetSdk = it }, label = { Text("Target SDK") }, singleLine = true, modifier = Modifier.weight(1f))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = verCode, onValueChange = { verCode = it }, label = { Text("Version Code") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = verName, onValueChange = { verName = it }, label = { Text("Version Name") }, singleLine = true, modifier = Modifier.weight(1f))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = primaryHex, onValueChange = { primaryHex = it }, label = { Text("Primary Color") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = secondaryHex, onValueChange = { secondaryHex = it }, label = { Text("Secondary Color") }, singleLine = true, modifier = Modifier.weight(1f))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Enable Splash Screen", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = splashEnabled, onCheckedChange = { splashEnabled = it })
                        }

                        Button(
                            onClick = {
                                onSaveProjectSettings(
                                    appName,
                                    pkgName,
                                    lang,
                                    minSdk.toIntOrNull() ?: 24,
                                    targetSdk.toIntOrNull() ?: 35,
                                    verCode.toIntOrNull() ?: 1,
                                    verName,
                                    primaryHex,
                                    secondaryHex,
                                    splashEnabled
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("save_app_settings_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save App Settings")
                        }
                    }
                }
            }
        }

        // App Signing Manager
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(20.dp)),
                colors = CardDefaults.cardColors(containerColor = StudioSurface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = CyanSpark)
                        Text("App Signing Manager", style = MaterialTheme.typography.titleLarge)
                    }
                    val activeMeta = signingConfigs.firstOrNull()
                    if (hasLocalKeystore) {
                        StatusPill("Keystore Ready: ${activeMeta?.alias ?: savedAlias} (${activeMeta?.keystoreType ?: "PKCS12"})", EmeraldSuccess)
                    } else {
                        Text("No signing keystore on device yet. Passwords are stored locally in Android private storage and never sent to AI.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }

                    OutlinedTextField(value = ksAlias, onValueChange = { ksAlias = it }, label = { Text("Key Alias") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = ksStorePass,
                        onValueChange = { ksStorePass = it },
                        label = { Text("Keystore Password (min 6 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ksKeyPass,
                        onValueChange = { ksKeyPass = it },
                        label = { Text("Key Password (min 6 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = ksCn, onValueChange = { ksCn = it }, label = { Text("CN / Name") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = ksOrg, onValueChange = { ksOrg = it }, label = { Text("Org") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = ksCountry, onValueChange = { ksCountry = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.width(80.dp))
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onGenerateKeystore(ksAlias, ksStorePass, ksKeyPass, ksCn, ksOrg, ksCountry) },
                            enabled = ksStorePass.length >= 6 && ksKeyPass.length >= 6,
                            modifier = Modifier.weight(1f).testTag("generate_keystore_button")
                        ) {
                            Text("Generate Keystore")
                        }
                        OutlinedButton(
                            onClick = { keystoreFileLauncher.launch(arrayOf("*/*")) },
                            enabled = ksStorePass.isNotBlank() && ksKeyPass.isNotBlank(),
                            modifier = Modifier.weight(1f).testTag("import_keystore_button")
                        ) {
                            Text("Import Keystore")
                        }
                    }
                }
            }
        }

        // Remote Gradle Build Worker & IDE Preferences
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(20.dp)),
                colors = CardDefaults.cardColors(containerColor = StudioSurface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = ElectricViolet)
                        Text("Remote Gradle Build Worker", style = MaterialTheme.typography.titleLarge)
                    }
                    Text(
                        "Connect an isolated Android SDK + Gradle compilation worker (POST /api/v1/builds) for real APK and bundleRelease AAB generation.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = workerUrlInput,
                        onValueChange = { workerUrlInput = it },
                        label = { Text("Build Worker Base URL (e.g. https://builder.yourdomain.com)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("worker_url_input")
                    )
                    OutlinedTextField(
                        value = workerTokenInput,
                        onValueChange = { workerTokenInput = it },
                        label = { Text("Worker Bearer Token (optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveWorkerConfig(workerUrlInput, workerTokenInput) },
                        modifier = Modifier.fillMaxWidth().testTag("save_worker_config_button")
                    ) {
                        Text("Save Worker Endpoint")
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Editor Preferences", style = MaterialTheme.typography.titleMedium)
                    Text("Font Size: ${fontSizeSlider.toInt()}sp", style = MaterialTheme.typography.bodySmall)
                    Slider(
                        value = fontSizeSlider,
                        onValueChange = {
                            fontSizeSlider = it
                            onUpdateEditorPrefs(it.toInt(), autoSaveToggle, wordWrapToggle)
                        },
                        valueRange = 10f..20f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-save edits to disk", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = autoSaveToggle,
                            onCheckedChange = {
                                autoSaveToggle = it
                                onUpdateEditorPrefs(fontSizeSlider.toInt(), it, wordWrapToggle)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Word wrap in Code Editor", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = wordWrapToggle,
                            onCheckedChange = {
                                wordWrapToggle = it
                                onUpdateEditorPrefs(fontSizeSlider.toInt(), autoSaveToggle, it)
                            }
                        )
                    }
                }
            }
        }
    }
}
