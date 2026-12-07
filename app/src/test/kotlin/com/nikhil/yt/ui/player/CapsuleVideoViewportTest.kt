@file:Suppress("UnsafeOptInUsageError")
package com.nikhil.yt.ui.player

import android.app.Application
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.viewinterop.AndroidView
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp")
class CapsuleVideoViewportTest {
    @get:Rule val compose = createComposeRule()
    @Test fun portraitFrameKeepsItsScaleAndCentreOnPauseAndExit() = verify(Size(9f, 16f))
    @Test fun wideFrameKeepsItsScaleAndCentreOnPauseAndExit() = verify(Size(21f, 9f))
    @Test fun squareFrameKeepsItsScaleAndCentreOnPauseAndExit() = verify(Size(1f, 1f))

    @Test fun lateSquareDimensionsFitInsideTheUnchangedWideSlotWithoutRecreatingOutput() {
        val decoder = mutableStateOf<Size?>(null)
        val metadata = mutableStateOf<Size?>(null)
        val clip = mutableStateOf("first")
        var bounds = Rect.Zero
        var outer = Rect.Zero
        var creates = 0
        compose.setContent {
            val aspect = rememberCapsuleVideoViewportSize(clip.value, decoder.value, metadata.value, null)
            Box(Modifier.size(320.dp, 180.dp).onGloballyPositioned { outer = it.boundsInRoot() }) {
                CapsuleVideoViewport(aspect) {
                    AndroidView(factory = { creates++; View(it) }, modifier = Modifier.fillMaxSize()
                        .onGloballyPositioned { bounds = it.boundsInRoot() })
                }
            }
        }
        compose.waitForIdle()
        assertEquals(16f / 9f, bounds.width / bounds.height, 0.02f)
        val originalOuter = outer
        compose.runOnIdle { metadata.value = Size(720f, 720f) }
        compose.waitForIdle()
        assertEquals(1f, bounds.width / bounds.height, 0.02f)
        compose.runOnIdle { decoder.value = Size(600f, 800f) }
        compose.waitForIdle()
        assertEquals(0.75f, bounds.width / bounds.height, 0.02f)
        compose.runOnIdle { decoder.value = null; metadata.value = null }
        compose.waitForIdle()
        assertEquals("A reset preserves the last real dimensions", 0.75f, bounds.width / bounds.height, 0.02f)
        compose.runOnIdle { clip.value = "next"; metadata.value = Size(1280f, 720f) }
        compose.waitForIdle()
        assertEquals(16f / 9f, bounds.width / bounds.height, 0.02f)
        assertEquals("Changing aspect never replaces the native output", 1, creates)
        assertEquals("The design window stays fixed", originalOuter, outer)
    }

    @Test fun decoderAspectSurvivesStaleManifestAndOutputRecreation() {
        val decoder = mutableStateOf<Size?>(Size(2400f, 900f))
        val manifest = mutableStateOf<Size?>(Size(1920f, 1080f))
        val clip = mutableStateOf("wide")
        var actual = Size.Zero
        compose.setContent {
            actual = rememberCapsuleVideoViewportSize(clip.value, decoder.value, manifest.value, null)
        }
        compose.runOnIdle {
            assertEquals(8f / 3f, actual.width / actual.height, 0.001f)
            decoder.value = null
        }
        compose.runOnIdle {
            assertEquals(8f / 3f, actual.width / actual.height, 0.001f)
            manifest.value = Size(640f, 480f)
        }
        compose.runOnIdle {
            assertEquals(8f / 3f, actual.width / actual.height, 0.001f)
            clip.value = "new"
        }
        compose.runOnIdle { assertEquals(4f / 3f, actual.width / actual.height, 0.001f) }
    }

    @Test fun miniHandoffBitmapNeverOverridesDecodedWideFrame() {
        val decoder = mutableStateOf<Size?>(Size(2100f, 900f))
        val still = mutableStateOf<Size?>(Size(960f, 540f))
        var actual = Size.Zero
        compose.setContent {
            actual = rememberCapsuleVideoViewportSize("wide", decoder.value, null, still.value)
        }
        compose.runOnIdle {
            assertEquals(21f / 9f, actual.width / actual.height, 0.001f)
            decoder.value = null
        }
        compose.runOnIdle {
            assertEquals(21f / 9f, actual.width / actual.height, 0.001f)
            still.value = null
        }
        compose.runOnIdle { assertEquals(21f / 9f, actual.width / actual.height, 0.001f) }
    }

    @Test fun fullContourMeasuresNativeAndStillAtTheIdenticalIntegerBounds() {
        var slot = Rect.Zero
        var live = Rect.Zero
        var still = Rect.Zero
        compose.setContent {
            Box(Modifier.size(321.dp, 181.dp).onGloballyPositioned { slot = it.boundsInRoot() }) {
                CapsuleVideoViewport(Size(1920f, 1080f), exactBounds = true) {
                    AndroidView(factory = { View(it) }, modifier = Modifier.fillMaxSize()
                        .onGloballyPositioned { live = it.boundsInRoot() })
                    Box(Modifier.fillMaxSize().onGloballyPositioned { still = it.boundsInRoot() })
                }
            }
        }
        compose.runOnIdle {
            assertTrue(live.width > 0 && live.height > 0)
            assertEquals(slot, live)
            assertEquals(live, still)
        }
    }

    @Test fun compactCropCoversEveryEdgeWithoutStretchingOrChangingNativeAspect() {
        for (width in listOf(75, 84, 95, 176, 193)) {
            for (height in listOf(45, 46, 49, 96)) {
                for (aspect in listOf(Size(16f, 9f), Size(21f, 9f), Size(4f, 3f),
                    Size(9f, 16f), Size(1f, 1f), Size(8f, 3f))) {
                    val slot = IntSize(width, height)
                    val fitted = capsuleVideoTargetSize(width, height, aspect)
                    val scale = capsuleVideoPreviewCropScale(slot, fitted)
                    assertTrue(scale.isFinite() && scale >= 1f)
                    assertTrue(fitted.width * scale >= width - 0.001f)
                    assertTrue(fitted.height * scale >= height - 0.001f)
                    assertTrue(kotlin.math.abs(fitted.width * scale - width) < 0.001f ||
                        kotlin.math.abs(fitted.height * scale - height) < 0.001f)
                }
            }
        }
        assertEquals(1f, capsuleVideoPreviewCropScale(IntSize.Zero, IntSize.Zero), 0f)
    }

    @Test fun compactCropDoesNotBakeIntoNativeFrameOrRecreateTheOutput() {
        val crop = mutableStateOf(true)
        var nativeSize = IntSize.Zero
        var nativeCreates = 0
        compose.setContent {
            Box(Modifier.size(84.dp, 46.dp)) {
                CapsuleVideoViewport(Size(2400f, 900f), cropPreview = crop.value) {
                    AndroidView(factory = { nativeCreates++; View(it) },
                        modifier = Modifier.fillMaxSize().onSizeChanged { nativeSize = it })
                }
            }
        }
        compose.waitForIdle()
        val original = nativeSize
        assertTrue(original.width > 0 && original.height > 0)
        assertEquals(8f / 3f, original.width.toFloat() / original.height, 0.09f)
        compose.runOnIdle { crop.value = false }
        compose.waitForIdle()
        assertEquals(original, nativeSize)
        assertEquals(1, nativeCreates)
    }

    @Test fun ultrawideMiniRetainsWholePictureDuringResizeAndHandoff() {
        val expanded = mutableStateOf(false)
        val aspect = Size(2400f, 900f)
        var native = Rect.Zero
        var outer = Rect.Zero
        var still = Rect.Zero
        compose.setContent {
            Box(Modifier.size(if (expanded.value) 320.dp else 84.dp,
                if (expanded.value) 180.dp else 46.dp).onGloballyPositioned { outer = it.boundsInRoot() }) {
                CapsuleVideoViewport(aspect) {
                    if (!expanded.value) AndroidView(factory = { View(it) }, modifier = Modifier.fillMaxSize()
                        .onGloballyPositioned { native = it.boundsInRoot() })
                    else Box(Modifier.fillMaxSize().onGloballyPositioned { still = it.boundsInRoot() })
                }
            }
        }
        compose.runOnIdle {
            assertTrue(native.width > 0 && native.height > 0)
            assertTrue(native.width <= outer.width && native.height <= outer.height)
            assertEquals(8f / 3f, native.width / native.height, 0.09f)
            expanded.value = true
        }
        compose.runOnIdle {
            assertTrue(still.width > 0 && still.height > 0)
            assertTrue(still.width <= outer.width && still.height <= outer.height)
            assertEquals(8f / 3f, still.width / still.height, 0.03f)
        }
    }

    private fun verify(aspect: Size) {
        val paused = mutableStateOf(false)
        val active = mutableStateOf(true)
        var liveBounds = Rect.Zero
        var stillBounds = Rect.Zero
        var creates = 0
        compose.setContent {
            Box(Modifier.size(320.dp, 180.dp)) {
                CapsuleVideoViewport(if (paused.value) Size(aspect.width * 100, aspect.height * 100) else aspect) {
                    if (active.value) AndroidView(
                        factory = { creates++; View(it) },
                        modifier = Modifier.fillMaxSize().onGloballyPositioned { liveBounds = it.boundsInRoot() },
                    )
                    if (paused.value) Box(Modifier.fillMaxSize().onGloballyPositioned { stillBounds = it.boundsInRoot() })
                }
            }
        }
        compose.waitForIdle()
        val playingBounds = liveBounds
        assertTrue(playingBounds.width > 0 && playingBounds.height > 0)
        assertEquals(aspect.width / aspect.height, playingBounds.width / playingBounds.height, 0.02f)
        compose.runOnIdle { paused.value = true }
        compose.waitForIdle()
        assertEquals(playingBounds, liveBounds)
        assertEquals(playingBounds, stillBounds)
        assertEquals(1, creates)
        compose.runOnIdle { active.value = false }
        compose.waitForIdle()
        assertEquals(playingBounds, stillBounds)
    }
}
