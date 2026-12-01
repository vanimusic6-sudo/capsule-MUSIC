package com.nikhil.yt.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.nikhil.yt.constants.MiniPlayerBackgroundStyle
import com.nikhil.yt.ui.player.MiniPlayerSurface
import com.nikhil.yt.ui.player.CapsuleBackgroundEffect
import com.nikhil.yt.ui.player.CapsuleProceduralBackground
import com.nikhil.yt.ui.player.miniPlayerProgress
import com.nikhil.yt.ui.player.capsuleMiniVideoWidth
import com.nikhil.yt.ui.player.capsuleMiniProgressFraction
import com.nikhil.yt.ui.player.MiniMediaInset
import com.nikhil.yt.ui.player.MiniMediaGap
import com.nikhil.yt.ui.player.miniMediaViewport
import com.nikhil.yt.ui.player.MiniMediaRadius
import com.nikhil.yt.ui.player.MiniMediaInnerRadius
import com.nikhil.yt.ui.player.MiniMediaStroke
import com.nikhil.yt.ui.player.MiniMediaTrackInset
import com.nikhil.yt.ui.player.MiniMediaTrackRadius
import com.nikhil.yt.ui.player.MiniArtworkSize
import com.nikhil.yt.ui.player.MiniArtworkRadius
import com.nikhil.yt.ui.player.MiniMediaHeight
import com.nikhil.yt.ui.player.capsuleMiniMediaSize
import com.nikhil.yt.ui.player.miniMediaSize
import com.nikhil.yt.ui.player.capsuleMiniPauseScale
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.layout.Row
import com.nikhil.yt.ui.player.CapsuleVideoViewport
import androidx.compose.ui.geometry.Size
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w393dp-h851dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MiniPlayerAppearanceTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun capture(tag: String): Bitmap {
        compose.waitForIdle()
        val bounds = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        lateinit var bitmap: Bitmap
        compose.runOnIdle {
            bitmap = Bitmap.createBitmap(bounds.width.roundToInt(), bounds.height.roundToInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.translate(-bounds.left, -bounds.top)
            compose.activity.findViewById<View>(android.R.id.content).draw(canvas)
        }
        return bitmap
    }

    @Test fun switchingEveryMiniPlayerStyleChangesTheRenderedSurface() {
        var style by mutableStateOf(MiniPlayerBackgroundStyle.THEME)
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                MiniPlayerSurface(
                    style, pureBlack = false,
                    colors = listOf(Color(0xFF647BBE), Color(0xFFBF7791), Color(0xFF96A6AF)),
                    modifier = Modifier.fillMaxWidth().height(64.dp).testTag("mini"),
                    animated = false,
                ) { Text("Capsule") }
            }
        }
        val hashes = mutableSetOf<Int>()
        for (candidate in MiniPlayerBackgroundStyle.entries) {
            compose.runOnIdle { style = candidate }
            val bitmap = capture("mini")
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            hashes += pixels.contentHashCode()
            val output = File("build/reports/ui-previews/mini-${candidate.name.lowercase()}.png")
            output.parentFile.mkdirs()
            output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertEquals("A selected style must not be replaced by a fixed panel", MiniPlayerBackgroundStyle.entries.size, hashes.size)
    }

    @Test fun contentRemainsReadableWithEffectsSelectedInALightAppTheme() {
        var style by mutableStateOf(MiniPlayerBackgroundStyle.THEME)
        var observedColor = Color.Unspecified
        val scheme = lightColorScheme()
        compose.setContent {
            MaterialTheme(colorScheme = scheme) {
                MiniPlayerSurface(style, false, emptyList(), Modifier.size(100.dp, 64.dp), animated = false) {
                    val color = LocalContentColor.current
                    SideEffect { observedColor = color }
                    Text("Capsule")
                }
            }
        }
        compose.runOnIdle { assertEquals(scheme.onSurface, observedColor) }
        for (candidate in MiniPlayerBackgroundStyle.entries.filter { it != MiniPlayerBackgroundStyle.THEME }) {
            compose.runOnIdle { style = candidate }
            compose.runOnIdle { assertEquals(Color(0xFFF4F4F4), observedColor) }
        }
    }

    @Test fun capsuleGlowHasArtworkLightAtTheTopAndFadesToADarkLowerPlayer() {
        var effect by mutableStateOf(CapsuleBackgroundEffect.CAPSULE_GLOW)
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CapsuleProceduralBackground(
                    effect = effect,
                    colors = listOf(Color(0xFFBC6242), Color(0xFFAB713E), Color(0xFF692842)),
                    modifier = Modifier.size(200.dp, 400.dp).testTag("glow"),
                    animated = false,
                )
            }
        }
        val glow = capture("glow")
        val top = glow.getPixel(glow.width / 2, glow.height / 10)
        val bottom = glow.getPixel(glow.width / 2, glow.height * 9 / 10)
        assertTrue(android.graphics.Color.red(top) > android.graphics.Color.red(bottom) + 20)
        assertTrue(android.graphics.Color.red(top) > android.graphics.Color.blue(top))
        assertTrue(android.graphics.Color.red(bottom) < 20)
        val output = File("build/reports/ui-previews/player-capsule-glow.png")
        output.parentFile.mkdirs()
        output.outputStream().use { glow.compress(Bitmap.CompressFormat.PNG, 100, it) }
        compose.runOnIdle { effect = CapsuleBackgroundEffect.AMBIENT_GLOW }
        assertTrue("Capsule Glow must have its own composition", !glow.sameAs(capture("glow")))
    }

    @Test fun progressHasADimUnplayedTrackAndResetsForUnknownDuration() {
        var position by mutableStateOf(0L)
        var duration by mutableStateOf(100L)
        compose.setContent {
            Box(Modifier.size(50.dp).background(Color.Black).miniPlayerProgress(position, duration).testTag("progress"))
        }
        fun rightEdge(bitmap: Bitmap) = android.graphics.Color.red(bitmap.getPixel(bitmap.width - 3, bitmap.height / 2))
        val empty = capture("progress")
        assertTrue("Unplayed track must not be a bright white ring", rightEdge(empty) in 1..80)
        compose.runOnIdle { position = 50L }
        val halfway = capture("progress")
        assertTrue(rightEdge(halfway) > 180)
        assertTrue(android.graphics.Color.red(halfway.getPixel(2, halfway.height / 2)) < 80)
        compose.runOnIdle { duration = 0L }
        assertTrue(empty.sameAs(capture("progress")))
    }
    @Test fun miniMediaGeometryLeavesARealGapAndFitsNarrowWindows() {
        assertEquals(MiniMediaRadius, MiniMediaInnerRadius + MiniMediaInset)
        assertEquals(MiniMediaTrackRadius, MiniMediaInnerRadius + MiniMediaStroke / 2f + MiniMediaGap)
        assertEquals(2.dp, MiniMediaGap)
        assertEquals(MiniMediaGap, MiniMediaInset - MiniMediaTrackInset - MiniMediaStroke / 2f)
        assertTrue(capsuleMiniVideoWidth(320) < capsuleMiniVideoWidth(393))
        assertEquals(96, capsuleMiniVideoWidth(1000))
        assertEquals(0f, capsuleMiniProgressFraction(50, 0), 0f)
        assertEquals(0f, capsuleMiniProgressFraction(-50, 100), 0f)
        assertEquals(1f, capsuleMiniProgressFraction(Long.MAX_VALUE, 100), 0f)
        assertEquals(0.5f, capsuleMiniProgressFraction(50, 100), 0f)
    }

    @Test fun mediaTileStaysSquareEvenWhenTheRowHasLessVerticalSpace() {
        for (w in listOf(40, 48, 56, 90, 180)) {
            for (h in listOf(32, 45, 48, 56, 64)) {
                val audio = capsuleMiniMediaSize(w, h, 48, 1f)
                assertEquals(audio.width, audio.height)
                assertEquals(minOf(w, h, 48), audio.height)
                val video = capsuleMiniMediaSize(w, h, 56, 96f / 56f)
                assertTrue(video.width <= w && video.height <= h)
                assertTrue(kotlin.math.abs(video.width - video.height * 96f / 56f) <= 1f)
            }
        }
        assertEquals(IntSize.Zero, capsuleMiniMediaSize(0, 56, 56, 1f))
        assertEquals(0.88f, capsuleMiniPauseScale(false), 0f)
        assertEquals(1f, capsuleMiniPauseScale(true), 0f)
    }

    @Test fun measuredAudioTileIsSquareInsideConstrainedRow() {
        compose.setContent {
            Row(Modifier.size(180.dp, 56.dp)) {
                Box(Modifier.miniMediaSize(preferredHeight = MiniArtworkSize) { 1f }
                    .miniPlayerProgress(MiniArtworkRadius) { 0.6f }
                    .testTag("square-tile")) {
                    Box(Modifier.fillMaxSize().miniMediaViewport(MiniArtworkRadius)) {
                        Box(Modifier.fillMaxSize().background(Color.Red))
                    }
                }
            }
        }
        val bounds = compose.onNodeWithTag("square-tile").fetchSemanticsNode().boundsInRoot
        assertEquals(bounds.width, bounds.height, 0f)
        assertEquals(with(compose.density) { MiniArtworkSize.roundToPx().toFloat() }, bounds.height, 0f)
        assertEquals(48.dp, MiniArtworkSize)
        assertEquals(56.dp, MiniMediaHeight)
        assertEquals(4.dp, MiniArtworkRadius - MiniMediaInset)
        assertEquals(8.dp, MiniArtworkRadius)
    }

    @Test fun whiteArtworkAndWideVideoKeepDarkGapOutsideTheirClip() {
        var wide by mutableStateOf(false)
        compose.setContent {
            Box(Modifier.size(if (wide) 96.dp else 56.dp, 56.dp)
                .miniPlayerProgress(100, 100).testTag("mediaGap")) {
                Box(Modifier.fillMaxSize().miniMediaViewport()) {
                    Box(Modifier.fillMaxSize().background(Color.White))
                }
            }
        }
        for (video in listOf(false, true)) {
            compose.runOnIdle { wide = video }
            val bitmap = capture("mediaGap")
            val y = bitmap.height / 2
            // Sample away from antialiasing at the stroke and content edges.
            fun redAt(dp: Float) = android.graphics.Color.red(
                bitmap.getPixel((dp * bitmap.height / 56f).toInt(), y))
            assertTrue("Progress stroke must stay visible", redAt(1.25f) > 150)
            assertTrue("Reserved gap must stay dark", redAt(3f) < 60)
            assertTrue("Content fills inner viewport", redAt(6f) > 220)
        }
    }

    @Test fun croppedVideoFillsTheRoundedMediaWindowWithoutTouchingProgress() {
        var aspect by mutableStateOf(Size(21f, 9f))
        compose.setContent {
            Box(Modifier.size(96.dp, 56.dp).miniPlayerProgress(100, 100).testTag("crop")) {
                Box(Modifier.fillMaxSize().miniMediaViewport()) {
                    CapsuleVideoViewport(aspect, cropPreview = true) {
                        Box(Modifier.fillMaxSize().background(Color.Red))
                    }
                }
            }
        }
        for (ratio in listOf(Size(21f, 9f), Size(16f, 9f), Size(4f, 3f),
            Size(1f, 1f), Size(9f, 16f))) {
            compose.runOnIdle { aspect = ratio }
            val bitmap = capture("crop")
            try {
                val w = bitmap.width
                val h = bitmap.height
                val px = h / 56f
                val inner = (6f * px).roundToInt()
                val gap = (3f * px).roundToInt()
                val stroke = (1.25f * px).roundToInt()
                for ((x, y) in listOf(inner to h / 2, w - 1 - inner to h / 2,
                    w / 2 to inner, w / 2 to h - 1 - inner)) {
                    val pixel = bitmap.getPixel(x, y)
                    assertTrue("No Fit gutters for $ratio", android.graphics.Color.red(pixel) > 220 &&
                        android.graphics.Color.green(pixel) < 30)
                }
                assertTrue("Keep the dark gap", android.graphics.Color.red(bitmap.getPixel(gap, h / 2)) < 60)
                assertTrue("Keep progress outside the video", android.graphics.Color.green(bitmap.getPixel(stroke, h / 2)) > 150)
            } finally { bitmap.recycle() }
        }
    }

    @Test fun exportRefinedBackgroundGallery() {
        var effect by mutableStateOf(CapsuleBackgroundEffect.MATTE_GRADIENT)
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CapsuleProceduralBackground(
                    effect = effect,
                    colors = listOf(Color(0xFFBC6242), Color(0xFFAB713E), Color(0xFF692842)),
                    modifier = Modifier.size(200.dp, 350.dp).testTag("background"),
                    animated = false,
                )
            }
        }
        val styles = CapsuleBackgroundEffect.entries.filter { it != CapsuleBackgroundEffect.CAPSULE_GLOW }
        val gallery = Bitmap.createBitmap(720, 864, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(gallery)
        canvas.drawColor(android.graphics.Color.BLACK)
        val label = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 13f
        }
        styles.forEachIndexed { index, selected ->
            compose.runOnIdle { effect = selected }
            val bitmap = capture("background")
            val x = index % 3 * 240
            val y = index / 3 * 432
            canvas.drawBitmap(bitmap, null, android.graphics.Rect(x + 6, y + 6, x + 234, y + 405), null)
            canvas.drawText(selected.name.replace('_', ' '), x + 12f, y + 423f, label)
        }
        val output = File("build/reports/ui-previews/player-background-gallery.png")
        output.parentFile.mkdirs()
        output.outputStream().use { gallery.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

}
