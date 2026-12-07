package com.nikhil.yt.ui

import java.io.File
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.nikhil.yt.ui.player.capsuleInlineLyricsStops
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsUiRegressionTest {
    @Test
    fun `lyrics renderer keeps current-track colors and uniformly scales the real page`() {
        val backdrop = source("com/nikhil/yt/ui/player/CapsuleLyricsContent.kt")
        val card = source("com/nikhil/yt/ui/player/CapsuleInlineLyricsCard.kt")
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        // A -> B with B still decoding: neither a retained spatial field nor
        // a prior lyric palette is allowed to repaint B's neutral preview.
        assertTrue("Lyrics must share the player\u0027s prepared image field",
            backdrop.contains("val artworkField = if (parentSuppliesScene) playerArtworkField else localArtworkScene.field"))
        assertTrue("Lyrics must share the player\u0027s already-animated RGB colors",
            backdrop.contains("val artworkColors = if (parentSuppliesScene) playerArtworkColors else localArtworkScene.colors"))
        assertFalse(card.contains("Color(0xFF35506C)"))
        // Both pages keep final pixel coordinates. Only the soft mask moves.
        assertTrue(player.contains("lyricsDensityReveal(inkDensity)"))
        assertFalse(player.contains("alpha = lyricsPanelOpacity(p)"))
        assertFalse(player.contains("translationY = lyricsPanelTravelDp(p).dp.toPx()"))
        assertFalse(player.contains("scaleX = zoom"))
        assertTrue(player.contains("targetValue = if (showLyrics) 0f else 1f"))
        assertFalse(player.contains("lyricsPrepared"))
        assertFalse(player.contains("clipPath(aperture)"))
    }
    @Test
    fun `compact lyrics gradient never dims into a fixed black floor`() {
        // Even a bright image with dark secondary bands must not dive into
        // black at the bottom when the card is revealed by a scroll.
        val stops = capsuleInlineLyricsStops(
            listOf(Color(0xFFB9A88A), Color.Black, Color.Black),
        )
        assertTrue(stops.size == 3)
        assertTrue(
            "Lower compact-lyrics stop should remain close to the cover-based anchor",
            stops.last().luminance() >= stops.first().luminance() * 0.65f,
        )
        val compact = source("com/nikhil/yt/ui/player/CapsuleInlineLyricsCard.kt")
        assertFalse("Do not restore the dark near-black gradient floor",
            compact.contains("Color(0xFF0A0F18)"))
        assertFalse("Avoid a second alpha-mixed backdrop over the mini surface",
            compact.contains("it.copy(alpha = 0.84f)"))
    }

    private fun source(relative: String): String {
        val candidates =
            listOf(
                File("src/main/kotlin/$relative"),
                File("app/src/main/kotlin/$relative"),
            )
        return candidates.firstOrNull(File::isFile)?.readText()
            ?: error("Could not find $relative")
    }

    @Test
    fun `embedded lyrics keep the original player scroll and only a fullscreen button`() {
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        val compact = source("com/nikhil/yt/ui/player/CapsuleInlineLyricsCard.kt")
        assertTrue("Keep the original player-to-lyrics scrolling", player.contains(".verticalScroll("))
        assertTrue(player.contains("Box(Modifier.fillMaxWidth().height(viewportHeight)) { renderPlayer() }"))
        assertFalse("A snap pager changes the entire interaction model", player.contains("VerticalPager("))
        assertFalse(player.contains("rememberPagerState("))
        assertTrue("Compact and full lyrics share a single gradient surface",
            compact.contains("CapsuleInlineLyricsBackdrop("))
        assertFalse("An opaque gradient must not hide expensive mini-player effects",
            compact.contains("MiniPlayerSurface("))
        assertTrue("Fullscreen is a real button", compact.contains("FilledTonalButton(onClick = onFullScreen)"))
        assertTrue("The normal fullscreen lyrics tree stays intact", player.contains("LyricsScreen("))
        assertFalse("The full page must not lift or retreat",
            player.contains("translationY = lyricsPanelTravelDp(p).dp.toPx()"))
        assertTrue(player.contains("lyricsDensityReveal(inkDensity)"))
        assertFalse("A centered popup is not a matched-bounds transition",
            player.contains("scaleX = 0.90f + 0.10f * open"))
    }

    @Test
    fun `compact lyrics are read only and do not consume the parent scroll`() {
        val compact = source("com/nikhil/yt/ui/player/CapsuleInlineLyricsCard.kt")
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(compact.contains("allowUserInteraction = false"))
        assertFalse("Preview must never seek Media3", compact.contains("onLineSeek = onLineSeek"))
        assertTrue(lyrics.contains("userScrollEnabled = allowUserInteraction && hasDisplayableLyrics"))
        assertTrue(lyrics.contains("enabled = allowUserInteraction && !languagePreparationPending && !isReturningToSync"))
        assertTrue("Nested scroll must return unconsumed drag to the parent",
            lyrics.contains("if (!allowUserInteraction) return Offset.Zero"))
        assertTrue("Nested fling must return unconsumed velocity to the parent",
            lyrics.contains("if (!allowUserInteraction) return Velocity.Zero"))
    }

    @Test
    fun `immersion shares the reflected player texture while keeping the lyric card distinct`() {
        val card = source("com/nikhil/yt/ui/player/CapsuleInlineLyricsCard.kt")
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        assertTrue(player.contains("val immersiveReflection = preparedLyricsScene"))
        assertTrue(player.contains("scaleY = -1f"))
        assertTrue(player.contains("srcOffset = IntOffset(0, immersiveReflection.height - slice)"))
        assertTrue(card.contains("capsuleInlineLyricsImmersivePanelStops(colors)"))
        assertTrue(card.contains("Color.White.copy(alpha = 0.13f)"))
        assertTrue(card.contains("Modifier.border("))
        assertTrue(player.contains("immersiveBitmap = fullscreenLyricsMatte"))
    }

    @Test
    fun `compact lyrics has an artwork gradient even with plain mini player styling`() {
        val compact = source("com/nikhil/yt/ui/player/CapsuleInlineLyricsCard.kt")
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        assertTrue(compact.contains("capsuleInlineLyricsStops(colors)"))
        assertTrue(compact.contains("Brush.verticalGradient(capsuleInlineLyricsStops(colors))"))
        assertTrue("The compact card reuses the fullscreen backdrop implementation",
            compact.contains("CapsuleInlineLyricsBackdrop("))
        assertTrue("THEME style must still extract the art palette",
            player.contains("(scrollToLyricsPreference && !isLandscape)"))
    }

    @Test
    fun `scroll mode expands one unified gradient without hint or hidden GPU work`() {
        val compact = source("com/nikhil/yt/ui/player/CapsuleInlineLyricsCard.kt")
        val player = source("com/nikhil/yt/ui/player/Player.kt")
        assertFalse("No scroll-down label can flash under the transitioning page",
            compact.contains("capsule_inline_lyrics_hint"))
        val matte = player.substringAfter("// The matte gains density").substringBefore("// Ink follows")
        assertTrue("Fullscreen uses the same gradient composable as compact lyrics",
            matte.contains("if (scrollToLyrics || design == CapsulePlayerDesign.IMMERSIVE)") &&
                matte.contains("CapsuleInlineLyricsBackdrop(") &&
                compact.contains("CapsuleInlineLyricsBackdrop("))
        assertTrue("One spring governs the inline transition",
            player.contains("val sheetOffset = animateFloatAsState(") && !player.contains("sheetEdge.animateTo("))
        val ink = player.substringAfter("// Ink follows the local density clock").substringBefore("private fun playerSurfaceColor")
        assertTrue("Ink follows the same sheet clock without a second backdrop",
            ink.contains("lyricsDensityReveal(inkDensity)") &&
                ink.contains("sheetOffset.value") && ink.contains("drawBackdrop = false"))
        assertTrue("The hidden regular wallpaper clock must stop in inline-fullscreen mode",
            player.contains("!(scrollToLyricsPreference && !isLandscape)"))
        assertTrue("Compact text sleeps after being covered",
            player.contains("sheetOffset.value > 0.10f"))
    }

    @Test
    fun `mini player artist is width constrained and can scroll on small screens`() {
        val mini = source("com/nikhil/yt/ui/player/CapsuleMiniPlayer.kt")
        val artist = mini.substringAfter("private fun CapsuleMiniSongInfo(")
            .substringBefore("private fun CapsuleFavoriteButton(")
        assertTrue("Artist row uses its actual measured slot",
            artist.contains("Row(\n                modifier = Modifier.fillMaxWidth(),"))
        assertTrue("Artist text cannot occupy the space reserved for the like button",
            artist.contains("Modifier.weight(1f).then("))
        assertTrue("Long artist names must remain readable after the first scroll",
            artist.contains("iterations = Int.MAX_VALUE"))
    }

    @Test
    fun `lyrics header keeps physical cutout inset while status bar is hidden`() {
        val source = source("com/nikhil/yt/ui/player/CapsuleLyricsContent.kt")
        assertTrue(source.contains("WindowInsets.systemBarsIgnoringVisibility"))
    }

    @Test
    fun `manual lyric scrolling stays detached until resume is pressed`() {
        val source = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(Regex("""visible\s*=\s*isManualScrolling\s*&&\s*isSynced\s*&&\s*hasDisplayableLyrics\s*&&\s*scrollLyrics""").containsMatchIn(source))
        assertFalse(source.contains("delay(LyricsPreviewTime)"))
        assertTrue(source.contains("isManualScrolling = false"))
    }

    @Test
    fun `sync offset restarts full lyrics timing loop immediately`() {
        val source = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(source.contains("wordSyncLeadMs,\n        lineSyncLeadMs,"))
    }

    @Test
    fun `lyrics translation action is fully removed`() {
        val source = source("com/nikhil/yt/ui/menu/LyricsMenu.kt")
        assertFalse(source.contains("showTranslateDialog"))
        assertFalse(source.contains("R.drawable.translate"))
        assertFalse(source.contains("TranslatorLanguages"))
    }

    @Test
    fun `archive tune animation is a dedicated style`() {
        val keys = source("com/nikhil/yt/constants/PreferenceKeys.kt")
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(keys.contains("ARCHIVE_TUNE"))
        assertTrue(lyrics.contains("ArchiveTuneWord"))
        assertTrue(lyrics.contains("LyricsAnimationStyle.ARCHIVE_TUNE"))
    }

    @Test
    fun `lyrics menu does not own or reapply Android system bars`() {
        val activity = source("com/nikhil/yt/MainActivity.kt")
        val screen = source("com/nikhil/yt/ui/player/LyricsScreen.kt")
        val menu = source("com/nikhil/yt/ui/menu/LyricsMenu.kt")
        assertFalse(activity.contains("LocalLyricsStatusBarRequest"))
        assertFalse(screen.contains("requestLyricsStatusBarHidden"))
        assertFalse(menu.contains("keepStatusBarHidden"))
    }

    @Test
    fun `initial lyrics focus waits for a real current line`() {
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(lyrics.contains("findCurrentLineIndex(\n                lines,\n                playerConnection.player.currentPosition"))
        assertTrue(lyrics.contains("initialScrollDone = false"))
        assertTrue(lyrics.contains("suspend fun anchorLyricLine("))
        assertTrue(Regex("""anchorLyricLine\(\s*targetIndex = currentLineIndex,\s*animated = false,""").containsMatchIn(lyrics))
    }

    @Test
    fun `tapping a lyric leaves free scroll and restores follow mode`() {
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(lyrics.contains("isManualScrolling = false"))
        assertTrue(lyrics.contains("currentLineIndex = index"))
        assertTrue(lyrics.contains("deferredCurrentLineIndex = index"))
        assertTrue(lyrics.contains("returnFocusHoldIndex = -1"))
        assertTrue(lyrics.contains("playerConnection.player.seekTo(seekPosition)"))
        assertTrue(lyrics.contains("val seekPosition = (item.time - userOffsetMs)"))
        assertTrue(lyrics.contains(".coerceIn(0L, playerConnection.player.duration"))
    }

    @Test
    fun `apple lyrics measure full glyph bounds and animate within them`() {
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(lyrics.contains("appleLayoutFontSize = lyricsTextSize.sp"))
        assertFalse(lyrics.contains("appleLayoutFontSize = lyricsTextSize.sp * 0.96f"))
        assertTrue(lyrics.contains("val appleScaleTarget ="))
        assertTrue(lyrics.contains("0.96f"))
        assertTrue(lyrics.contains("appleVisualScale"))
        assertTrue(lyrics.contains("scaleX = appleVisualScale"))
        assertFalse(lyrics.contains("appleMusicStyle &&"))
    }

    @Test
    fun `lyrics renders the selected player theme through the shared background renderer`() {
        val content = source("com/nikhil/yt/ui/player/CapsuleLyricsContent.kt")
        assertTrue(content.contains("is CapsuleLyricsBackdrop.PlayerTheme -> PlayerBackground("))
        assertTrue(content.contains("playerBackground = backdrop.style"))
        assertTrue(content.contains("sharedAnimationTime = backdropAnimationTime"))
        assertTrue(content.contains("CapsuleLyricsBackdrop.ImmersiveColoring ->"))
        assertTrue(content.contains("animated = isVisible && onScreen && isPlaying"))
    }

    @Test
    fun `animated lyric focus does not change text metrics`() {
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertFalse(lyrics.contains("val wordWeight = if (hasRomanization)"))
        assertFalse(lyrics.contains("fontWeight = if (isActiveLine)"))
    }

    @Test
    fun `lyrics tuning keeps three fixed alignment tiles and bounded inline sync`() {
        val tuning = source("com/nikhil/yt/ui/menu/LyricsTuning.kt")
        // Old expand/dialog layout was removed deliberately. Verify the current
        // contract, not implementation details from the retired control panel.
        assertTrue(tuning.contains("val positions = listOf(LyricsPosition.LEFT, LyricsPosition.CENTER, LyricsPosition.RIGHT)"))
        assertTrue(tuning.contains("modifier = Modifier.weight(1f).height(LyricsTuningTileHeight)"))
        assertTrue(tuning.contains("textAlign = TextAlign.Center"))
        assertTrue(tuning.contains("val offsetMs = clampOffset(storedOffsetMs)"))
        assertTrue(tuning.contains("internal const val OFFSET_LIMIT_MS = 3_000"))
        assertFalse(tuning.contains("showOffsetDialog"))
        assertFalse(tuning.contains("LyricsBackgroundStyle"))
    }

    @Test
    fun `lyrics controls inherit the selected background instead of opaque black`() {
        val content = source("com/nikhil/yt/ui/player/CapsuleLyricsContent.kt")
        assertFalse(content.contains("Color(0xFF171717)"))
        assertTrue(content.contains("CapsuleLightControls("))
        assertTrue(content.contains(".background(ink.copy(alpha = 0.035f))"))
        assertTrue(content.indexOf("CapsuleLyricsVolumeSlider(") < content.indexOf("CapsuleLightControls("))
        assertFalse(content.contains("lyricsPanelColorShape"))
    }

    @Test
    fun `archive tune words use full stable glyph bounds and a bounded visual wave`() {
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(lyrics.contains("archiveTuneMaxFontSize = lyricsTextSize.sp"))
        assertTrue(lyrics.contains("fontSize = archiveTuneMaxFontSize"))
        assertTrue(lyrics.contains("(0.96f + 0.04f * wave * safeLineFocus).coerceIn(0.96f, 1f)"))
        assertTrue(lyrics.contains("if (hasWordTimings && displayItem.words != null)"))
        assertTrue(lyrics.contains("auxiliaryLyricDisplayEntry(item, primaryAuxiliary, nextLineMs, isSynced)"))
        assertTrue(lyrics.contains("val fontWeight = FontWeight.Bold"))
    }

    // Display-frame cadence and pause behavior are exercised by CapsuleBackgroundClockTest.
    // Do not reintroduce the old test that required a visible-motion FPS cap.

    @Test
    fun `apple growth is text local and leaves viewport padding intact`() {
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(lyrics.contains(".padding(horizontal = 4.dp, vertical = 2.dp)"))
        assertTrue(lyrics.contains("clip = false"))
        assertTrue(lyrics.contains("scaleX = appleVisualScale"))
        assertFalse(lyrics.contains("appleMusicStyle &&"))
    }
}
