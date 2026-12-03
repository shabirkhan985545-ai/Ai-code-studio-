package com.example.data

import com.example.model.AppTemplate
import com.example.model.CodeLanguage

object ProjectTemplates {

    val allTemplates: List<AppTemplate> = listOf(
        AppTemplate(
            id = "calculator",
            name = "Calculator App",
            category = "Utilities",
            tagline = "Scientific & standard arithmetic engine with expression history",
            defaultPackage = "com.studio.calculator",
            primaryColorHex = "#8B5CF6",
            secondaryColorHex = "#3B82F6"
        ),
        AppTemplate(
            id = "notes",
            name = "Notes App",
            category = "Productivity",
            tagline = "Rich markdown notes with pinned folders and instant search",
            defaultPackage = "com.studio.notes",
            primaryColorHex = "#6366F1",
            secondaryColorHex = "#22D3EE"
        ),
        AppTemplate(
            id = "todo",
            name = "To-Do App",
            category = "Productivity",
            tagline = "Task planner with priorities, due badges, and completion streaks",
            defaultPackage = "com.studio.taskflow",
            primaryColorHex = "#10B981",
            secondaryColorHex = "#3B82F6"
        ),
        AppTemplate(
            id = "weather",
            name = "Weather App",
            category = "Weather",
            tagline = "Hourly forecast, UV index, wind telemetry, and 7-day cards",
            defaultPackage = "com.studio.skycast",
            primaryColorHex = "#0EA5E9",
            secondaryColorHex = "#6366F1"
        ),
        AppTemplate(
            id = "music",
            name = "Music Player",
            category = "Media",
            tagline = "Audio player UI with equalizer bars, queue, and mini-player",
            defaultPackage = "com.studio.pulseaudio",
            primaryColorHex = "#EC4899",
            secondaryColorHex = "#8B5CF6"
        ),
        AppTemplate(
            id = "shopping",
            name = "Shopping App",
            category = "Commerce",
            tagline = "Product catalog, category filters, cart counter, and checkout",
            defaultPackage = "com.studio.shopflow",
            primaryColorHex = "#8B5CF6",
            secondaryColorHex = "#F59E0B"
        ),
        AppTemplate(
            id = "chat",
            name = "Chat App",
            category = "Social",
            tagline = "Real-time messaging threads, status dots, and media composer",
            defaultPackage = "com.studio.pulsechat",
            primaryColorHex = "#10B981",
            secondaryColorHex = "#06B6D4"
        ),
        AppTemplate(
            id = "school",
            name = "School App",
            category = "Education",
            tagline = "Student timetable, attendance tracker, assignments, and grades",
            defaultPackage = "com.studio.campusos",
            primaryColorHex = "#3B82F6",
            secondaryColorHex = "#8B5CF6"
        ),
        AppTemplate(
            id = "business",
            name = "Business App",
            category = "Enterprise",
            tagline = "KPI revenue dashboard, invoice tracker, and client CRM",
            defaultPackage = "com.studio.bizmetrics",
            primaryColorHex = "#6366F1",
            secondaryColorHex = "#10B981"
        ),
        AppTemplate(
            id = "news",
            name = "News App",
            category = "Publishing",
            tagline = "Breaking headlines feed, topic chips, and bookmark reader",
            defaultPackage = "com.studio.newspulse",
            primaryColorHex = "#EF4444",
            secondaryColorHex = "#8B5CF6"
        )
    )

    fun generateFilesForTemplate(
        templateId: String,
        appName: String,
        packageName: String,
        language: CodeLanguage,
        minSdk: Int = 24,
        targetSdk: Int = 35,
        versionCode: Int = 1,
        versionName: String = "1.0.0",
        primaryColorHex: String = "#8B5CF6",
        secondaryColorHex: String = "#3B82F6",
        splashEnabled: Boolean = true
    ): Map<String, String> {
        val tpl = allTemplates.firstOrNull { it.id == templateId } ?: allTemplates.first()
        val pkgPath = packageName.replace('.', '/')
        val files = linkedMapOf<String, String>()

        files["settings.gradle.kts"] = """
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "$appName"
include(":app")
""".trimStart()

        files["build.gradle.kts"] = """
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}
""".trimStart()

        files["gradle.properties"] = """
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
""".trimStart()

        files["gradlew"] = """#!/bin/sh
# Gradle wrapper launcher generated by AI Code Studio
exec gradle "${'$'}@"
"""
        files["gradlew.bat"] = """@rem Gradle wrapper launcher generated by AI Code Studio
gradle %*
"""

        val composeBlock = if (language == CodeLanguage.KOTLIN) {
            """
    buildFeatures {
        compose = true
    }
""".trimEnd()
        } else {
            ""
        }

        val depsBlock = if (language == CodeLanguage.KOTLIN) {
            """
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.11.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
""".trimEnd()
        } else {
            """
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
""".trimEnd()
        }

        val pluginsBlock = if (language == CodeLanguage.KOTLIN) {
            """
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
""".trimEnd()
        } else {
            """
    id("com.android.application")
""".trimEnd()
        }

        files["app/build.gradle.kts"] = """
plugins {
$pluginsBlock
}

android {
    namespace = "$packageName"
    compileSdk = $targetSdk

    defaultConfig {
        applicationId = "$packageName"
        minSdk = $minSdk
        targetSdk = $targetSdk
        versionCode = $versionCode
        versionName = "$versionName"
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("STORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val relSigning = signingConfigs.findByName("release")
            if (relSigning?.storeFile != null) {
                signingConfig = relSigning
            }
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
$composeBlock
}

dependencies {
$depsBlock
}
""".trimStart()

        files["app/proguard-rules.pro"] = "# ProGuard rules for $appName\n"
        files.putAll(
            githubWorkflowSupportFiles(
                appName = appName,
                description = tpl.tagline,
                compileSdk = targetSdk,
                buildToolsVersion = "$targetSdk.0.0"
            )
        )

        files["app/src/main/AndroidManifest.xml"] = """
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />

    <application
        android:allowBackup="true"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.App">
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>

</manifest>
""".trimStart()

        files["app/src/main/res/values/strings.xml"] = """
<resources>
    <string name="app_name">$appName</string>
    <string name="app_tagline">${tpl.tagline}</string>
</resources>
""".trimStart()

        files["app/src/main/res/values/colors.xml"] = """
<resources>
    <color name="color_primary">$primaryColorHex</color>
    <color name="color_secondary">$secondaryColorHex</color>
    <color name="color_background">#0E111B</color>
    <color name="color_surface">#171C2B</color>
</resources>
""".trimStart()

        files["app/src/main/res/values/themes.xml"] = """
<resources>
    <style name="Theme.App" parent="android:Theme.Material.NoActionBar">
        <item name="android:windowBackground">@color/color_background</item>
    </style>
</resources>
""".trimStart()

        if (language == CodeLanguage.KOTLIN) {
            files["app/src/main/java/$pkgPath/MainActivity.kt"] = buildKotlinMainActivity(
                packageName = packageName,
                appName = appName,
                templateId = tpl.id,
                primaryHex = primaryColorHex,
                secondaryHex = secondaryColorHex,
                splashEnabled = splashEnabled
            )
            files["app/src/main/java/$pkgPath/ui/Theme.kt"] = """
package $packageName.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AppDarkColors = darkColorScheme(
    primary = Color(0xFF${primaryColorHex.removePrefix("#")}),
    secondary = Color(0xFF${secondaryColorHex.removePrefix("#")}),
    background = Color(0xFF0E111B),
    surface = Color(0xFF171C2B)
)

@Composable
fun GeneratedAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AppDarkColors, content = content)
}
""".trimStart()
        } else {
            files["app/src/main/java/$pkgPath/MainActivity.java"] = buildJavaMainActivity(
                packageName = packageName,
                appName = appName,
                templateId = tpl.id
            )
            files["app/src/main/res/layout/activity_main.xml"] = """
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/color_background"
    android:orientation="vertical"
    android:padding="20dp">

    <TextView
        android:id="@+id/titleView"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/app_name"
        android:textColor="#FFFFFF"
        android:textSize="24sp"
        android:textStyle="bold" />

    <TextView
        android:id="@+id/subtitleView"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_marginTop="6dp"
        android:text="@string/app_tagline"
        android:textColor="#A3B0CC"
        android:textSize="14sp" />

    <androidx.recyclerview.widget.RecyclerView
        android:id="@+id/recyclerView"
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_marginTop="16dp"
        android:layout_weight="1" />
</LinearLayout>
""".trimStart()
        }

        return files
    }

    private fun buildKotlinMainActivity(
        packageName: String,
        appName: String,
        templateId: String,
        primaryHex: String,
        secondaryHex: String,
        splashEnabled: Boolean
    ): String {
        val sampleItems = when (templateId) {
            "calculator" -> listOf("Standard Mode", "Scientific Functions", "Unit Converter", "History Tape")
            "notes" -> listOf("Product Roadmap Ideas", "Kotlin Coroutines Cheatsheet", "Weekly Reading Notes", "Design Tokens")
            "todo" -> listOf("Ship v1.2 Release Build", "Review Pull Requests", "Update Firebase Security Rules", "UI Polish Pass")
            "weather" -> listOf("San Francisco · 68°F Clear", "Humidity 52% · Wind 9 mph", "UV Index 5 · Moderate", "7-Day Outlook")
            "music" -> listOf("Midnight Horizon · Synthwave", "Starlight Pulse · Ambient", "Neon Drift · Lo-Fi Beats", "Electric Echo · Chill")
            "shopping" -> listOf("Studio Headphones · $199", "Mechanical Keyboard · $149", "USB-C Dock Pro · $89", "Desk Mat XL · $34")
            "chat" -> listOf("Alex Rivera · Online", "Design Team · 3 unread", "DevOps Alerts · Build passed", "Maya Chen · Typing...")
            "school" -> listOf("CS 301 · Algorithms 10:00 AM", "MATH 210 · Linear Algebra", "Lab Assignment #4 Due", "GPA Summary: 3.92")
            "business" -> listOf("Monthly Revenue · $48,290", "Active Invoices · 14 Paid", "Pipeline Growth · +18.4%", "Top Client: Acme Labs")
            "news" -> listOf("Android 16 Developer Preview", "Compose Performance Benchmarks", "On-Device AI Trends", "Cloud Build Pipelines")
            else -> listOf("Dashboard Overview", "Quick Actions", "Activity Feed", "Workspace Settings")
        }
        val itemsKotlin = sampleItems.joinToString(", ") { "\"$it\"" }
        return """
package $packageName

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import $packageName.ui.GeneratedAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GeneratedAppTheme {
                MainScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    var selectedTab by remember { mutableIntStateOf(0) }
    val items = remember { mutableStateListOf($itemsKotlin) }
    val tabs = listOf("Home", "Explore", "Saved", "Settings")

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("$appName") })
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { items.add(0, "New ${templateId.replaceFirstChar { it.uppercase() }} Item") }) {
                Icon(Icons.Filled.Add, contentDescription = "Add")
            }
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Text(label.take(1)) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items) { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(entry, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Active module: ${'$'}{tabs[selectedTab]} · Splash=$splashEnabled", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
""".trimStart()
    }

    private fun buildJavaMainActivity(
        packageName: String,
        appName: String,
        templateId: String
    ): String {
        return """
package $packageName;

import android.os.Bundle;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        TextView titleView = findViewById(R.id.titleView);
        titleView.setText("$appName ($templateId)");
    }
}
""".trimStart()
    }

    fun githubWorkflowSupportFiles(
        appName: String,
        description: String,
        compileSdk: Int = 35,
        buildToolsVersion: String = "$compileSdk.0.0"
    ): Map<String, String> {
        val d = '$'
        val workflowYml = """
name: Android APK and AAB Build

on:
  workflow_dispatch:
  push:
    branches:
      - main

permissions:
  contents: read

jobs:
  build:
    runs-on: ubuntu-latest

    steps:
      - name: Checkout Source Code
        uses: actions/checkout@v4

      - name: Set Up JDK
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Set Up Android SDK
        uses: android-actions/setup-android@v4
        with:
          packages: 'platform-tools'

      - name: Install Required Android SDK Platform and Build Tools
        run: |
          yes | sdkmanager --licenses > /dev/null 2>&1 || true
          sdkmanager --install "platforms;android-$compileSdk" "build-tools;$buildToolsVersion"

      - name: Set Up Gradle
        uses: gradle/actions/setup-gradle@v4

      - name: Grant Gradle Permission
        run: chmod +x gradlew

      - name: Build Debug APK
        run: ./gradlew assembleDebug --no-daemon

      - name: Configure Release Signing Secrets
        id: check_signing
        env:
          ANDROID_KEYSTORE_BASE64: ${d}{{ secrets.ANDROID_KEYSTORE_BASE64 }}
          ANDROID_KEYSTORE_PASSWORD: ${d}{{ secrets.ANDROID_KEYSTORE_PASSWORD }}
          ANDROID_KEY_ALIAS: ${d}{{ secrets.ANDROID_KEY_ALIAS }}
          ANDROID_KEY_PASSWORD: ${d}{{ secrets.ANDROID_KEY_PASSWORD }}
        run: |
          if [ -n "${d}ANDROID_KEYSTORE_BASE64" ] && [ -n "${d}ANDROID_KEYSTORE_PASSWORD" ] && [ -n "${d}ANDROID_KEY_PASSWORD" ]; then
            echo "${d}ANDROID_KEYSTORE_BASE64" | base64 -d > "${d}{{ github.workspace }}/my-upload-key.jks"
            {
              echo "KEYSTORE_PATH=${d}{{ github.workspace }}/my-upload-key.jks"
              echo "STORE_PASSWORD=${d}ANDROID_KEYSTORE_PASSWORD"
              echo "KEY_PASSWORD=${d}ANDROID_KEY_PASSWORD"
              echo "KEY_ALIAS=${d}{ANDROID_KEY_ALIAS:-upload}"
            } >> "${d}GITHUB_ENV"
            echo "configured=true" >> "${d}GITHUB_OUTPUT"
          else
            echo "configured=false" >> "${d}GITHUB_OUTPUT"
            echo "::notice::Release signing secrets missing; skipping signed Release APK/AAB and keeping Debug APK."
          fi

      - name: Build Release APK
        if: steps.check_signing.outputs.configured == 'true'
        run: ./gradlew assembleRelease --no-daemon

      - name: Build Release AAB
        if: steps.check_signing.outputs.configured == 'true'
        run: ./gradlew bundleRelease --no-daemon

      - name: Upload Build Artifacts
        uses: actions/upload-artifact@v4
        with:
          name: AI-Code-Studio-Builds
          path: |
            app/build/outputs/apk/**/*.apk
            app/build/outputs/bundle/**/*.aab
          if-no-files-found: error
          retention-days: 14
""".trimStart()

        val gitignore = """
*.iml
.gradle
.kotlin
/local.properties
/.idea
.DS_Store
/build
/app/build
.cxx
local.properties
.env
*.jks
*.keystore
*.p12
*.apk
*.aab
""".trimStart()

        val readme = """
# $appName

$description

Built with **AI Code Studio**.

## GitHub Actions CI/CD

This repository includes `.github/workflows/android-build.yml` to compile `app-debug.apk` on every push to `main` or manual dispatch, plus signed Release APK & AAB when the 4 signing secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) are configured.
""".trimStart()

        return linkedMapOf(
            ".github/workflows/android-build.yml" to workflowYml,
            ".gitignore" to gitignore,
            "README.md" to readme
        )
    }
}

