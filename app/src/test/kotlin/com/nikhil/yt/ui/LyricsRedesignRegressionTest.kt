package com.nikhil.yt.ui

import com.nikhil.yt.ui.component.LyricsResumeMoreOpacity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LyricsRedesignRegressionTest {
    private fun source(relative: String): String =
        listOf(File("src/main/kotlin/com/nikhil/yt/$relative"), File("app/src/main/kotlin/com/nikhil/yt/$relative"))
            .first { it.isFile }.readText()

    @Test fun separateVolumeCapsulePrecedesTransport() {
        val content = source("ui/player/CapsuleLyricsContent.kt")
        assertTrue(content.indexOf("CapsuleLyricsVolumeSlider(") < content.indexOf("CapsuleLightControls("))
        assertTrue(content.contains(".border(1.dp, ink.copy(alpha = 0.16f), CapsuleLightPanelShape)"))
        assertFalse(content.contains("CapsuleLyricsSideButton("))
    }

    @Test fun resumeUsesHistoricalMoreMaterialAndStopsShimmerWhenHidden() {
        assertEquals(0.78f, LyricsResumeMoreOpacity, 0f)
        val button = source("ui/component/CapsuleResumeLyricsButton.kt")
        assertTrue(button.contains("capsuleMenuOpaqueSurface("))
        assertTrue(button.contains("LaunchedEffect(running)"))
        assertTrue(button.contains("if (running) while (isActive)"))
        val lyrics = source("ui/component/Lyrics.kt")
        assertTrue(lyrics.contains("running = isVisible && !isAppMinimized && isPlaying"))
    }
}
