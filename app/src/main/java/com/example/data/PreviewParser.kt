package com.example.data

import com.example.model.ParsedPreviewUi
import com.example.model.PreviewCardItem
import com.example.model.StudioProject

object PreviewParser {

    fun parseFromProjectFiles(
        project: StudioProject,
        files: Map<String, String>
    ): ParsedPreviewUi {
        val stringsXml = files.entries.firstOrNull { it.key.endsWith("strings.xml") }?.value.orEmpty()
        val colorsXml = files.entries.firstOrNull { it.key.endsWith("colors.xml") }?.value.orEmpty()
        val mainSource = files.entries.firstOrNull {
            it.key.endsWith("MainActivity.kt") || it.key.endsWith("MainActivity.java")
        }?.value.orEmpty()
        val layoutXml = files.entries.firstOrNull { it.key.endsWith("activity_main.xml") }?.value.orEmpty()
        val allUiSource = mainSource + "\n" + layoutXml

        val parsedAppName = Regex("""<string\s+name="app_name">([^<]+)</string>""")
            .find(stringsXml)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() } ?: project.name

        val parsedTagline = Regex("""<string\s+name="app_tagline">([^<]+)</string>""")
            .find(stringsXml)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() } ?: project.description.ifBlank { "Live UI extracted from project files" }

        val primaryHex = Regex("""<color\s+name="color_primary">(#[0-9A-Fa-f]{6,8})</color>""")
            .find(colorsXml)?.groupValues?.getOrNull(1) ?: project.primaryColorHex

        val secondaryHex = Regex("""<color\s+name="color_secondary">(#[0-9A-Fa-f]{6,8})</color>""")
            .find(colorsXml)?.groupValues?.getOrNull(1) ?: project.secondaryColorHex

        // Extract quoted string literals from Compose Text(...) / listOf(...) / Button(...)
        val quotedStrings = Regex(""""([^"\n]{2,64})"""")
            .findAll(mainSource)
            .map { it.groupValues[1] }
            .filterNot {
                it.startsWith("com.") || it.startsWith("#") || it.contains("Active module")
            }
            .distinct()
            .toList()

        val tabsMatch = Regex("""tabs\s*=\s*listOf\(([^)]+)\)""").find(mainSource)?.groupValues?.getOrNull(1)
        val navTabs = if (!tabsMatch.isNullOrBlank()) {
            Regex(""""([^"]+)"""").findAll(tabsMatch).map { it.groupValues[1] }.take(5).toList()
        } else {
            listOf("Home", "Explore", "Activity", "Settings")
        }

        val itemsMatch = Regex("""mutableStateListOf\(([^)]+)\)""").find(mainSource)?.groupValues?.getOrNull(1)
        val rawItems = if (!itemsMatch.isNullOrBlank()) {
            Regex(""""([^"]+)"""").findAll(itemsMatch).map { it.groupValues[1] }.toList()
        } else {
            quotedStrings.filter { it != parsedAppName && it !in navTabs }.take(5)
        }

        val cards = if (rawItems.isNotEmpty()) {
            rawItems.take(6).mapIndexed { index, text ->
                val parts = text.split("·").map { it.trim() }
                PreviewCardItem(
                    title = parts.firstOrNull().orEmpty().ifBlank { text },
                    subtitle = parts.getOrNull(1) ?: "Component #${index + 1} · ${project.packageName}",
                    badge = if (index == 0) "Active" else ""
                )
            }
        } else {
            listOf(
                PreviewCardItem(parsedAppName, parsedTagline, "Main"),
                PreviewCardItem("Package", project.packageName, "App ID"),
                PreviewCardItem("Version", "v${project.versionName} (${project.versionCode})", "SDK ${project.targetSdk}")
            )
        }

        val hasFab = allUiSource.contains("FloatingActionButton", ignoreCase = true)
        val hasSearchBar = allUiSource.contains("Search", ignoreCase = true) ||
            allUiSource.contains("OutlinedTextField", ignoreCase = true)

        val screenTitle = Regex("""TopAppBar\([^)]*Text\("([^"]+)"\)""")
            .find(mainSource)?.groupValues?.getOrNull(1) ?: parsedAppName

        return ParsedPreviewUi(
            appTitle = parsedAppName,
            packageName = project.packageName,
            primaryColorHex = primaryHex,
            secondaryColorHex = secondaryHex,
            screenTitle = screenTitle,
            subtitle = parsedTagline,
            navTabs = navTabs.ifEmpty { listOf("Home", "Tools", "Settings") },
            cards = cards,
            actions = listOf("Primary Action", "Filter"),
            hasFab = hasFab,
            hasSearchBar = hasSearchBar,
            splashEnabled = project.splashEnabled,
            languageLabel = project.language
        )
    }
}
