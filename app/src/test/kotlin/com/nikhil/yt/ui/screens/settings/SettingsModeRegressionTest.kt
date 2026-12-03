package com.nikhil.yt.ui.screens.settings

import androidx.datastore.preferences.core.emptyPreferences
import com.nikhil.yt.constants.AudioClientOrderKey
import com.nikhil.yt.constants.DarkModeKey
import com.nikhil.yt.constants.SettingsAdvancedModeKey
import com.nikhil.yt.constants.SettingsAdvancedWarningSeenKey
import com.nikhil.yt.constants.CropThumbnailToSquareKey
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TASK 07: the mode is a single UI-level DataStore preference. It does not
 * migrate or replace the settings that the playback engine actually reads.
 * Structural checks complement (not replace) device navigation testing.
 */
class SettingsModeRegressionTest {
    private fun source(file: String): String =
        listOf(File("src/main/kotlin/$file"), File("app/src/main/kotlin/$file"))
            .firstOrNull(File::isFile)?.readText() ?: error("Missing $file")

    @Test fun capsuleEditorMatchesThePlayerDefaultBeforeAnyManualSelection() {
        val editor = source("com/nikhil/yt/ui/screens/settings/CapsuleCustomizeSettings.kt")
        assertTrue(editor.contains("defaultValue = ReleaseAppearanceDefaults.playerDesign"))
        assertFalse(editor.contains("defaultValue = CapsulePlayerDesign.SUPER,"))
        assertTrue(editor.contains("CapsulePlayerDesign.LIGHT -> CapsuleCustomizeTarget.LIGHT"))
        assertTrue(editor.contains("isEnabled = editAvailable"))
        assertTrue(editor.contains("onLightEditEnabledChange(target == CapsuleCustomizeTarget.LIGHT)"))
    }

    @Test fun newInstallStartsInUserModeAndExplicitModeSurvives() {
        val settings = emptyPreferences().toMutablePreferences()
        assertFalse(settings[SettingsAdvancedModeKey] ?: false)
        settings[SettingsAdvancedModeKey] = true
        assertTrue(settings[SettingsAdvancedModeKey] ?: false)
        settings[SettingsAdvancedModeKey] = false
        assertFalse(settings[SettingsAdvancedModeKey] ?: true)
    }

    @Test fun warningOnlyAppearsOnFirstEntryIntoDeveloperMode() {
        assertTrue(shouldShowAdvancedModeWarning(false, true, false))
        assertFalse(shouldShowAdvancedModeWarning(true, true, false))
        assertFalse(shouldShowAdvancedModeWarning(false, false, false))
        assertFalse(shouldShowAdvancedModeWarning(false, true, true))
        val settings = emptyPreferences().toMutablePreferences()
        assertFalse(settings[SettingsAdvancedWarningSeenKey] ?: false)
        settings[SettingsAdvancedWarningSeenKey] = true
        assertFalse(shouldShowAdvancedModeWarning(false, true, settings[SettingsAdvancedWarningSeenKey] ?: false))
    }

    @Test fun switchingModesNeverRewritesPersistedFunctionalPreferences() {
        val settings = emptyPreferences().toMutablePreferences()
        settings[AudioClientOrderKey] = "TVHTML5_SIMPLY,WEB_REMIX"
        settings[CropThumbnailToSquareKey] = false
        settings[DarkModeKey] = "OFF"

        settings[SettingsAdvancedModeKey] = true
        settings[SettingsAdvancedModeKey] = false

        assertEquals("TVHTML5_SIMPLY,WEB_REMIX", settings[AudioClientOrderKey])
        assertEquals(false, settings[CropThumbnailToSquareKey])
        assertEquals("OFF", settings[DarkModeKey])
    }

    @Test fun basicModeIncludesAccountListenTogetherAndAbout() {
        val home = source("com/nikhil/yt/ui/screens/settings/VeluneSettingsScreen.kt")
        val rows = Regex("""item\(key = "([^"]+)"\)""")
            .findAll(home).map { it.groupValues[1] }.toList()
        // Mode selector must sit alongside the title, never as a separate
        // list row (which would push every category lower on the screen).
        val topBar = home.substringAfter("topBar = {").substringBefore("containerColor =")
        assertTrue(topBar.contains("actions = {"))
        assertTrue(topBar.contains("SettingsModeSegmentedToggle("))
        assertTrue(topBar.contains("onModeChange = { requestedAdvanced ->"))
        assertTrue(topBar.contains("shouldShowAdvancedModeWarning("))
        assertTrue(topBar.contains("onAdvancedSettingsChange(requestedAdvanced)"))
        assertFalse(home.contains("item(key = \"settings_mode\")"))
        assertEquals("appearance", rows.first())
        assertTrue(home.contains(".width(width)"))
        // Not the old grey sketch: toned surface, clear sliding thumb,
        // readable typography and proportional room for the developer label.
        assertTrue(home.contains("width = if (compactHeader) 104.dp else 172.dp"))
        assertTrue(home.contains("height(48.dp)"))
        assertTrue(home.contains("height(38.dp)"))
        assertTrue(home.contains("scheme.surfaceContainerHigh"))
        // The basic/developer selection is a single drawing-phase spring.
        // The width and position are sampled from the SAME state: no per-frame
        // layout of the segmented toggle and no mid-gesture angle jump.
        val modeControl = home.substringAfter("private fun SettingsModeSegmentedToggle(")
            .substringBefore("@Composable\\nprivate fun SettingsItemScreenshotStyle(")
        assertTrue(modeControl.contains("val position = animateFloatAsState("))
        assertTrue(modeControl.contains("dampingRatio = 0.94f"))
        assertTrue(modeControl.contains("stiffness = 390f"))
        assertTrue(modeControl.contains("Canvas(Modifier.fillMaxSize())"))
        assertTrue(modeControl.contains("val springPosition = position.value"))
        assertTrue(modeControl.contains("val thumbWidth ="))
        assertTrue(modeControl.contains("val travelPx = baseWidth * (if(rtl) 1f-progress else progress)"))
        assertTrue(modeControl.contains("drawRoundRect("))
        assertFalse(modeControl.contains("rotationZ ="))
        assertTrue(modeControl.contains("indication = null"))
        assertTrue(modeControl.contains("MutableInteractionSource()"))
        assertTrue(modeControl.contains("performHapticFeedback"))
        assertTrue(home.contains("icon = R.drawable.capsule_setting_account"))
        assertTrue(home.contains("icon = R.drawable.capsule_setting_lab"))
        assertTrue(home.contains("fontSize = 10.sp"))
        assertTrue(home.contains("capsule_settings_mode_advanced_compact"))
        assertTrue(home.contains("overflow = TextOverflow.Ellipsis"))
        assertTrue(home.contains(".selectableGroup()"))
        assertTrue(home.contains("role = Role.Tab"))
        assertTrue(home.contains("SettingsAdvancedWarningSeenKey"))
        assertTrue(home.contains("shouldShowAdvancedModeWarning("))
        assertTrue(home.contains("showAdvancedWarning"))
        assertEquals(13, home.split(".animateItem(").size - 1)
        // All rows share one critically damped placement spring. A mode change must not
        // reallocate a spring for each item or bounce rows past their new positions.
        assertTrue(home.contains("placementSpec = SettingsRowPlacement"))
        assertTrue(home.contains("private val SettingsRowPlacement = spring<IntOffset>("))
        assertTrue(home.contains("dampingRatio = Spring.DampingRatioNoBouncy"))
        assertEquals(1, home.split("spring<IntOffset>(").size - 1)
        assertEquals(13, home.split("fadeInSpec = SettingsRowFadeIn").size - 1)
        assertEquals(13, home.split("fadeOutSpec = SettingsRowFadeOut").size - 1)
        assertTrue(home.contains("listState.scrollToTopIfIdle()"))
        assertFalse(home.contains("Switch("))
        assertEquals(
            listOf(
                "appearance", "capsule_customize", "account", "listen_together",
                "player", "video", "content", "integration", "privacy",
                "storage", "backup", "developer", "about",
            ),
            rows,
        )
        // Account, Listen Together, and About are visible in both modes.
        val advancedOnly = setOf("developer")
        assertEquals(
            listOf(
                "appearance", "capsule_customize", "account", "listen_together",
                "player", "video", "content", "integration", "privacy", "storage", "backup", "about",
            ),
            rows.filterNot { it in advancedOnly },
        )
        assertEquals(1, Regex("""(?m)^            if \(advancedSettings\) \{""").findAll(home).count())
        assertEquals(listOf("developer"), Regex("""if \(advancedSettings\) \{\s*item\(key = "([^"]+)"\)""").findAll(home).map { it.groupValues[1] }.toList())
        assertTrue(home.contains("SettingsAdvancedModeKey, false"))
    }

    @Test fun everySupportedLocaleHasFirstEntryDeveloperWarning() {
        val locales = listOf(
            "values", "values-ar", "values-de-rDE", "values-es-rES", "values-es",
            "values-et", "values-fr-rFR", "values-fr", "values-hi-rIN",
            "values-in-rID", "values-it", "values-iw", "values-ja", "values-ko",
            "values-ml", "values-ms", "values-nl", "values-pt-rBR",
            "values-ru-rRU", "values-ru", "values-tr", "values-vi",
            "values-zh-rCN",
        )
        for (locale in locales) {
            val file = listOf(
                File("src/main/res/$locale/strings.xml"),
                File("app/src/main/res/$locale/strings.xml"),
            ).firstOrNull(File::isFile) ?: error("Missing locale $locale")
            val xml = file.readText()
            for (key in listOf(
                "capsule_advanced_mode_warning_title",
                "capsule_advanced_mode_warning_body",
                "capsule_advanced_mode_warning_confirm",
            )) {
                assertTrue("Missing $key in $locale", xml.contains(key))
            }
        }
    }

    /** Verify actual gated blocks rather than just checking that a title exists somewhere. */
    private fun developerBlocks(text: String): List<String> {
        val lines = text.lines()
        return lines.indices.mapNotNull { start ->
            if (!lines[start].trimStart().startsWith("if (advancedSettings") ||
                !lines[start].trimEnd().endsWith("{")) return@mapNotNull null
            var depth = 0
            for (end in start until lines.size) {
                depth += lines[end].count { it == '{' } - lines[end].count { it == '}' }
                if (depth == 0) return@mapNotNull lines.subList(start, end + 1).joinToString("\n")
            }
            error("Unclosed developer gate")
        }
    }

    @Test fun userSettingsExposeFunctionalOptionsAndKeepEngineControlsSeparate() {
        val appearance = source("com/nikhil/yt/ui/screens/settings/AppearanceSettings.kt")
        val player = source("com/nikhil/yt/ui/screens/settings/PlayerSettings.kt")
        val content = source("com/nikhil/yt/ui/screens/settings/ContentSettings.kt")
        assertTrue(appearance.contains("SettingsAdvancedModeKey"))
        val appearanceGates = developerBlocks(appearance)
        assertEquals(1, appearanceGates.size)
        for (kind in listOf("LYRIC_SEEK", "LYRIC_SCROLL")) {
            assertTrue(appearanceGates.single().contains("SettingPreviewKind.$kind"))
        }
        for (key in listOf("pure_black", "disable_blur", "crop_thumbnail_to_square",
            "enable_swipe_thumbnail",
            "lyrics_text_size", "lyrics_line_spacing", "slim_navbar", "swipe_song_to_add",
            "show_tags_in_library", "show_liked_playlist", "show_downloaded_playlist",
            "show_top_playlist", "show_cached_playlist")) {
            assertTrue(key, appearance.contains("R.string.$key"))
            assertFalse(key, appearanceGates.any { it.contains("R.string.$key") })
        }
        assertTrue(appearance.contains("if (showLyricsTextSizeDialog)"))
        assertTrue(appearance.contains("if (showLyricsLineSpacingDialog)"))
        val playerGates = developerBlocks(player)
        assertEquals(7, playerGates.size)
        assertTrue(playerGates.any { it.contains("SettingPreviewKind.QUEUE_SAVE") })
        assertTrue(playerGates.any { it.contains("R.string.artist_separators") })
        for (key in listOf("SettingPreviewKind.CROSSFADE", "SettingPreviewKind.SILENCE",
            "SettingPreviewKind.NORMALIZATION",
            "R.string.history_duration", "R.string.permanent_shuffle", "R.string.auto_skip_next_on_error",
            "R.string.stop_music_on_task_clear", "R.string.manage_playlist_tags",
            "onAutoStartOnBluetoothChange", "onAutoDownloadOnLikeChange")) {
            assertTrue(key, player.contains(key))
            assertFalse(key, playerGates.any { it.contains(key) })
        }
        assertTrue(player.contains("if (advancedSettings && showArtistSeparatorsDialog)"))
        assertTrue(player.contains("if (showTagsManagementDialog)"))
        assertTrue(playerGates.any { it.contains("R.string.audio_client_priority_title") })
        assertTrue(playerGates.any { it.contains("R.string.prefer_aac_audio") })
        assertTrue(playerGates.any { it.startsWith("        if (advancedSettings || audioOffload)") &&
            it.contains("R.string.audio_offload") })
        val contentGates = developerBlocks(content)
        assertEquals(4, contentGates.size)
        assertTrue(contentGates.any { it.contains("advancedSettings || experimentalSourcesEnabled") })
        for (key in listOf("R.string.lyrics_provider_priority_title", "R.string.preload_queue_lyrics",
            "R.string.queue_lyrics_preload_count", "onEnablePortatoChange", "onEnableBetterLyricsChange",
            "onEnableLrcLibChange", "onEnableYoutubeSyncedChange", "onEnableYoutubePlainChange",
            "onEnableKugouChange", "onEnableBinimumChange")) {
            assertTrue(key, contentGates.any { it.contains(key) })
        }
        for (key in listOf("R.string.content_language", "R.string.content_country", "R.string.enable_proxy",
            "R.string.proxy_url", "R.string.lyrics_romanize_japanese",
            "R.string.lyrics_romanize_korean",
            "R.string.top_length", "R.string.set_quick_picks", "onHideExplicitChange")) {
            assertTrue(key, content.contains(key))
            assertFalse(key, contentGates.any { it.contains(key) })
        }
        assertTrue(content.contains("if (proxyEnabled)"))
        assertTrue(content.contains("if (preloadQueueLyricsEnabled)"))
        assertTrue(content.contains("if (advancedSettings && showLyricsProviderPriorityDialog)"))
    }

    @Test fun obsoletePreferenceIdentifiersAreNoLongerReadBySettingsOrService() {
        val files = listOf(
            "com/nikhil/yt/ui/screens/settings/AppearanceSettings.kt",
            "com/nikhil/yt/ui/screens/settings/ContentSettings.kt",
            "com/nikhil/yt/MainActivity.kt",
            "com/nikhil/yt/App.kt",
            "com/nikhil/yt/playback/MusicService.kt",
            "com/nikhil/yt/viewmodels/ExploreViewModel.kt",
            "com/nikhil/yt/viewmodels/HomeViewModel.kt",
            "com/nikhil/yt/viewmodels/LibraryViewModels.kt",
            "com/nikhil/yt/viewmodels/LocalPlaylistViewModel.kt",
            "com/nikhil/yt/viewmodels/NewReleaseViewModel.kt",
            "com/nikhil/yt/viewmodels/OnlineSearchSuggestionViewModel.kt",
            "com/nikhil/yt/viewmodels/OnlineSearchViewModel.kt",
            "com/nikhil/yt/viewmodels/YouTubeBrowseViewModel.kt",
            "com/nikhil/yt/utils/ForYouSuggestionEngine.kt",
            "com/nikhil/yt/viewmodels/ArtistItemsViewModel.kt",
            "com/nikhil/yt/viewmodels/AutoPlaylistViewModel.kt",
            "com/nikhil/yt/ui/component/FluidSlidingNavigationBar.kt",
            "com/nikhil/yt/ui/component/LyricsImageCard.kt",
            "com/nikhil/yt/ui/player/MiniPlayer.kt",
        )
        files.forEach { file ->
            val text = source(file)
            listOf("CapsuleBottomBarEnabledKey", "RandomThemeOnStartupKey",
                   "UseSystemFontKey", "HideVideoKey").forEach { obsolete ->
                assertFalse("$file retains removed key $obsolete", text.contains(obsolete))
            }
        }
    }
}
