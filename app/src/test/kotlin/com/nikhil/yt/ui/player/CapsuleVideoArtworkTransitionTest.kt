package com.nikhil.yt.ui.player

import android.app.Application

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.nikhil.yt.playback.video.CapsulePlaybackMode
import com.nikhil.yt.playback.video.CapsuleVideoPhase
import com.nikhil.yt.playback.video.CapsuleVideoPlaybackState
import com.nikhil.yt.playback.video.hasStableVideoBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h800dp")
class CapsuleVideoArtworkTransitionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun immersiveElasticExpansionPreservesAspectAndSettledSize() {
        assertEquals(1f, capsuleVideoElasticScale(0f, 0f, true), 0f)
        assertEquals(1f, capsuleVideoElasticScale(1f, 1f, true), 0f)
        assertEquals(1f, capsuleVideoElasticScale(Float.NaN, 0f, true), 0f)
        assertTrue(capsuleVideoElasticScale(0.5f, 0.25f, true) <
            capsuleVideoElasticScale(0.5f, 0.75f, true))
        for (i in 0..1000) {
            val p = i / 1000f
            for (lead in listOf(-0.2f, p, 1.2f)) {
                assertTrue(capsuleVideoElasticScale(p, lead, true) in 0.94f..1f)
                assertEquals(1f, capsuleVideoElasticScale(p, lead, false), 0f)
            }
        }
    }

    @Test fun modeSwitchGeometryAndDissolveTravelTogether() {
        for (style in CapsuleVideoBlendStyle.entries) {
            var previous = 1f
            for (i in 0..1000) {
                val p = i / 1000f
                val photo = capsulePhotoOpacity(p, style)
                assertTrue(photo in 0f..1f)
                assertTrue(photo <= previous + 0.00001f)
                assertTrue("No sharp optical step", previous - photo < 0.006f)
                val zoom = capsuleCoverDissolveZoom(photo)
                assertTrue(zoom in 1f..1.0241f)
                previous = photo
            }
            assertTrue("The cover is already solid before the closing geometry finishes",
                capsulePhotoOpacity(0.30f, style) >= 0.999f)
            assertTrue("The optical handoff is active late in physical travel",
                capsulePhotoOpacity(0.75f, style) in 0.0f..0.95f)
        }
        assertEquals(0f, capsuleVideoGeometryProgress(0f), 0f)
        assertTrue(capsuleVideoGeometryProgress(0.05f) > 0.007f)
        assertEquals(1f, capsuleVideoGeometryProgress(1f), 0f)
        assertEquals(1f, capsuleCoverDissolveZoom(0f), 0f)
        assertEquals(1f, capsuleCoverDissolveZoom(1f), 0f)
        assertEquals(1f, capsuleCoverDissolveZoom(Float.NaN), 0f)
    }

    @Test fun videoMaskAndIntegerChildShareCentreAtOddPixelSizes() {
        for (cover in listOf(319, 320, 321, 481)) {
            for (video in listOf(135, 203, 270, 360, 479)) {
                val frame = capsuleVideoAlignedFrameDimension(cover, video, 5)
                assertTrue(frame >= maxOf(cover, video) + 10)
                assertTrue(frame <= maxOf(cover, video) + 11)
                assertEquals(0, (frame - video) % 2)
            }
        }
    }

    @Test fun videoNeverCropsOrOverscalesDuringAnyMorphFrame() {
        for ((w, h) in listOf(360 to 203, 360 to 135, 270 to 480, 360 to 360, 360 to 270)) {
            for (step in -5..105) {
                val p = step / 100f
                val cw = sharedVideoMorphDimension(320, w, p)
                val ch = sharedVideoMorphDimension(320, h, p)
                val scale = capsuleVideoMorphFitScale(cw, ch, w, h)
                assertTrue(scale in 0f..1f)
                assertTrue(w * scale <= cw + 0.001f)
                assertTrue(h * scale <= ch + 0.001f)
            }
            assertEquals(1f, capsuleVideoMorphFitScale(w.toFloat(), h.toFloat(), w, h), 0f)
        }
        assertEquals(0f, capsuleVideoMorphFitScale(Float.NaN, 10f, 10, 10), 0f)
        assertEquals(0f, capsuleVideoMorphFitScale(10f, 10f, 0, 10), 0f)
    }

    @Test fun videoWindowDoesNotFollowLateDecoderAspect() {
        val source = mutableStateOf(Size(16f, 9f))
        var window = IntSize.Zero
        compose.setContent {
            CapsuleVideoArtworkTransition(
                presentingVideo = true,
                needsSurface = true,
                fillArtworkSlot = true,
                modifier = Modifier.size(320.dp, 320.dp),
                videoSourceSize = source.value,
                video = { Box(Modifier.fillMaxSize().onSizeChanged { window = it }) },
                artwork = { Box(Modifier.fillMaxSize()) },
            )
        }
        compose.waitForIdle()
        val initial = window
        assertTrue(initial.width > 0)
        assertEquals(16f / 9f, initial.width.toFloat() / initial.height, 0.02f)
        for (aspect in listOf(Size(4f, 3f), Size(9f, 16f), Size(21f, 9f), Size(1f, 1f))) {
            compose.runOnIdle { source.value = aspect }
            compose.waitForIdle()
            assertEquals("A different video cannot resize the window", initial, window)
        }
    }

    @Test fun realAspectFitsBothScreenLimits() {
        assertEquals(IntSize(360, 203), capsuleVideoTargetSize(360, 480, Size(16f, 9f)))
        assertEquals(IntSize(360, 135), capsuleVideoTargetSize(360, 480, Size(8f, 3f)))
        assertEquals(IntSize(270, 480), capsuleVideoTargetSize(360, 480, Size(9f, 16f)))
        assertEquals(IntSize(360, 360), capsuleVideoTargetSize(360, 480, Size(1f, 1f)))
        assertEquals(IntSize(360, 450), capsuleVideoTargetSize(360, 480, Size(4f, 5f)))
        assertEquals(IntSize(360, 203), capsuleVideoTargetSize(360, 480, Size(Float.NaN, 0f)))
        assertEquals(IntSize(1, 480), capsuleVideoTargetSize(360, 480, Size(1f, 10000f)))
    }

    @Test fun noVideoDecoderOrBlackWindowBeforeArtworkLoadsInAudioMode() {
        val needsSurface = mutableStateOf(false)
        var videoCompositionCount = 0
        compose.setContent {
            CapsuleVideoArtworkTransition(
                presentingVideo = false,
                needsSurface = needsSurface.value,
                modifier = Modifier.size(320.dp, 280.dp),
                fillArtworkSlot = true,
                video = {
                    videoCompositionCount++
                    Box(Modifier.fillMaxSize())
                },
                // Mirrors the empty async-cover placeholder.
                artwork = { Box(Modifier.fillMaxSize()) },
            )
        }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("AUDIO placeholder must not mount VIDEO", 0, videoCompositionCount) }
        compose.runOnIdle { needsSurface.value = true }
        compose.waitForIdle()
        compose.runOnIdle { assertTrue("VIDEO preparation still mounts the surface", videoCompositionCount > 0) }
    }

    @Test fun knownUnavailableAndCooldownRemainStableAcrossAudioVideoTaps() {
        val state = CapsuleVideoPlaybackState(
            mode = CapsulePlaybackMode.AUDIO,
            preferredMode = CapsulePlaybackMode.AUDIO,
            mediaId = "song",
            phase = CapsuleVideoPhase.UNAVAILABLE,
        )
        assertTrue(state.hasStableVideoBlock("song", 1000L))
        assertEquals(false, state.hasStableVideoBlock("next", 1000L))
        assertTrue(state.copy(phase = CapsuleVideoPhase.REQUEST_ERROR, requestBlockedUntilMs = 3000L)
            .hasStableVideoBlock("song", 1000L))
        assertEquals(false, state.copy(phase = CapsuleVideoPhase.REQUEST_ERROR, requestBlockedUntilMs = 3000L)
            .hasStableVideoBlock("song", 3000L))
        assertEquals(false, shouldShowVideoLoading(state.copy(
            preferredMode = CapsulePlaybackMode.VIDEO,
            phase = CapsuleVideoPhase.RESOLVING,
            requestBlockedUntilMs = 3000L,
        ), nowMs = 1000L))
    }

    @Test fun resizingLightCoverCannotResizeTheNativeVideoViewport() {
        val small = mutableStateOf(false)
        var videoWidth = 0
        var videoHeight = 0
        compose.setContent {
            CapsuleVideoArtworkTransition(
                presentingVideo = false,
                needsSurface = true,
                independentVideoViewport = true,
                fillArtworkSlot = true,
                modifier = if (small.value) Modifier.size(185.dp, 140.dp)
                           else Modifier.size(340.dp, 265.dp),
                artworkCornerRadius = 16.dp,
                videoCornerRadius = 16.dp,
                video = {
                    Box(Modifier.fillMaxSize().onSizeChanged {
                        videoWidth = it.width
                        videoHeight = it.height
                    })
                },
                artwork = { Box(Modifier.fillMaxSize()) },
            )
        }
        compose.waitForIdle()
        val normalWidth = videoWidth
        val normalHeight = videoHeight
        assertTrue(normalWidth > 0)
        compose.runOnIdle { small.value = true }
        compose.waitForIdle()
        assertEquals("user's Light cover width is not VIDEO width", normalWidth, videoWidth)
        assertEquals("user's Light cover height is not VIDEO height", normalHeight, videoHeight)
    }

    @Test fun oneWindowWidthIsSharedAcrossImmersionAndLight() {
        // The recorded bug: Immersion's full-bleed slot bypassed the maximum
        // screen-width constraint because the cap used coerceAtLeast(slotWidth).
        // On the same 400dp device all three 16:9 VIDEO windows now match.
        val design = mutableStateOf(0)
        var outputWidth = 0
        compose.setContent {
            val style = design.value
            CapsuleVideoArtworkTransition(
                presentingVideo = false,
                needsSurface = true,
                modifier = if (style == 2) Modifier.size(400.dp, 440.dp)
                    else if (style == 1) Modifier.size(352.dp, 280.dp)
                    else Modifier.size(340.dp, 280.dp),
                fillArtworkSlot = style != 1,
                artworkCornerRadius = if (style == 2) 0.dp else if (style == 0) 16.dp else 24.dp,
                videoSidePadding = if (style == 2) 12.dp else 0.dp,
                videoWidthScale = if (style == 0) 1.08f else 1.04f,
                motion = if (style == 2) CapsuleVideoArtworkMotion.IMMERSIVE
                    else CapsuleVideoArtworkMotion.SCULPTED,
                video = { Box(Modifier.fillMaxSize().onSizeChanged { outputWidth = it.width }) },
                artwork = { Box(Modifier.fillMaxSize()) },
            )
        }
        compose.waitForIdle()
        val light = outputWidth
        compose.runOnIdle { design.value = 1 }
        compose.waitForIdle()
        val tallLightSlot = outputWidth
        compose.runOnIdle { design.value = 2 }
        compose.waitForIdle()
        val immersion = outputWidth
        assertTrue("Light width must be positive", light > 0)
        assertTrue("Immersion cannot be materially wider than Light: $immersion vs $light",
            kotlin.math.abs(immersion - light) <= 4)
        assertTrue("Immersion cannot be materially wider than tall Light slot: $immersion vs $tallLightSlot",
            kotlin.math.abs(immersion - tallLightSlot) <= 4)
    }

    @Test fun cornersAdvanceFromTheFirstFrameAndDoNotPopLate() {
        assertEquals(0f, capsuleMorphCornerRadius(0f, 16f, 0f), 0.001f)
        assertEquals(4f, capsuleMorphCornerRadius(0f, 16f, 0.25f), 0.001f)
        assertEquals(8f, capsuleMorphCornerRadius(0f, 16f, 0.5f), 0.001f)
        assertEquals(12f, capsuleMorphCornerRadius(0f, 16f, 0.75f), 0.001f)
        assertEquals(16f, capsuleMorphCornerRadius(0f, 16f, 1f), 0.001f)
        assertEquals(16f, capsuleMorphCornerRadius(16f, 16f, 0.5f), 0.001f)
        assertEquals(24f, capsuleMorphCornerRadius(24f, 24f, 0.5f), 0.001f)
        assertTrue(sculptedStickyStretch(0.45f, 0.70f) > 0.015f)
        assertTrue(sculptedStickyStretch(0.45f, 0.20f) < -0.015f)
        assertEquals(0f, sculptedStickyStretch(0f, 0f), 0.0001f)
        assertEquals(0f, sculptedStickyStretch(1f, 1f), 0.0001f)
    }

    @Test fun everySkinHasItsOwnMeasuredOpticalDissolve() {
        val light = capsuleVideoBlendSpec(CapsuleVideoBlendStyle.LIGHT)
        val immersion = capsuleVideoBlendSpec(CapsuleVideoBlendStyle.IMMERSION)
        // All styles use the SAME physical timeline, with distinct optical
        // reveal ranges, eliminating cross-animation drift.
        assertTrue(light.fadeSpan < immersion.fadeSpan)
        assertTrue(immersion.fadeStart < light.fadeStart)
        for (style in CapsuleVideoBlendStyle.entries) {
            assertEquals(1f, capsulePhotoOpacity(0f, style), 0.0001f)
            assertEquals(0f, capsulePhotoOpacity(1f, style), 0.0001f)
            var prior = 1f
            for (i in 0..100) {
                val alpha = capsulePhotoOpacity(i / 100f, style)
                assertTrue("alpha only decreases as VIDEO opens", alpha <= prior + 0.0001f)
                prior = alpha
            }
            val spec = capsuleVideoBlendSpec(style)
            assertEquals(1f, capsulePhotoOpacity(spec.fadeStart, style), 0.0001f)
        }
    }

    @Test fun retainedVideoBecomesFullyInvisibleUnderClosedAlbumInEveryStyle() {
        for (style in CapsuleVideoBlendStyle.entries) {
            assertEquals(1f, capsuleVideoRenderAlpha(0f, style), 0.0001f)
            assertEquals(0f, capsuleVideoRenderAlpha(1f, style), 0.0001f)
            assertEquals(1f, capsuleVideoRenderAlpha(0.99f, style), 0.0001f)
            var previous = 1f
            for (step in 0..1000) {
                val cover = step / 1000f
                val renderer = capsuleVideoRenderAlpha(cover, style)
                assertTrue("VIDEO opacity must not rise as photo returns", renderer <= previous)
                // Source-over compositing of two opaque full-contour fills.
                // Until the album is solid, its VIDEO underlay must remain
                // fully opaque; a small 1%-alpha gap was visible in CI pixels.
                val compositeAlpha = cover + renderer * (1f - cover)
                assertEquals("no transparent handoff frame in $style at $cover",
                    1f, compositeAlpha, 0.0001f)
                previous = renderer
            }
        }
    }

    @Test fun immersiveVideoStretchIsOpticalNotADeformedWindow() {
        assertEquals(0f, capsuleImmersionVideoDissolveStretch(0f), 0.00001f)
        assertEquals(0f, capsuleImmersionVideoDissolveStretch(1f), 0.00001f)
        assertTrue(capsuleImmersionVideoDissolveStretch(0.5f) > 0.045f)
        assertTrue(capsuleImmersionVideoDissolveStretch(0.25f) > 0.020f)
        assertTrue(capsuleImmersionVideoDissolveStretch(0.75f) > 0.020f)
        assertTrue(capsuleImmersionVideoDissolveStretch(0.5f) <= 0.047f)
    }

    @Test fun videoPictureSharesTheInertiaOfTheWindowWithoutPermanentDistortion() {
        assertEquals(0f, capsuleVideoContentLag(0f, 0f, true), 0.0001f)
        assertEquals(0f, capsuleVideoContentLag(1f, 1f, true), 0.0001f)
        assertTrue("video itself must move with the contour lag",
            capsuleVideoContentLag(0.48f, 0.66f, true) > 0.1f)
        assertTrue("reversals must reverse video inertia",
            capsuleVideoContentLag(0.48f, 0.27f, true) < -0.1f)
        assertTrue("no out-of-bounds renderer translate",
            kotlin.math.abs(capsuleVideoContentLag(0.5f, -2f, true)) <= 1f)
        assertTrue("Light also get subtle video-window momentum",
            capsuleVideoContentLag(0.5f, 0.65f, false) > 0f)
    }

    @Test fun jellyStretchIsBoundedReversibleAndInvisibleAtBothEndpoints() {
        assertEquals(0f, immersiveJellyStretch(0f, 0.4f), 0.0001f)
        assertEquals(0f, immersiveJellyStretch(1f, 1.08f), 0.0001f)
        val opening = immersiveJellyStretch(0.45f, 0.64f)
        val closing = immersiveJellyStretch(0.45f, 0.26f)
        assertTrue("leading edge produces a gentle jelly pull", opening > 0.01f)
        assertTrue("reverse motion pulls in the opposite direction", closing < -0.01f)
        assertTrue(opening <= 0.042f)
        assertTrue(closing >= -0.042f)
        // The previous clamp to 0..1 erased physical rebound: once the body
        // passed the endpoint, its silhouette snapped flat while spring moved.
        assertTrue(immersiveJellyStretch(1.035f, 1.09f) > 0f)
        assertTrue(immersiveJellyStretch(-0.03f, -0.08f) < 0f)
        assertEquals(0f, immersiveJellyStretch(1f, 1f), 0.0001f)
        assertEquals(0f, immersiveJellyStretch(0f, 0f), 0.0001f)
        assertTrue(immersiveEdgeTension(0.50f, 0.80f) > 0f)
        assertTrue(immersiveEdgeTension(0.50f, 0.20f) < 0f)
    }

    @Test fun rendererSurvivesSpringZeroCrossingAndStopsOnlyAfterRecoil() {
        val presenting = mutableStateOf(true)
        val needed = mutableStateOf(true)
        var attached = 0
        var detached = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CapsuleVideoArtworkTransition(
                presentingVideo = presenting.value,
                needsSurface = needed.value,
                motion = CapsuleVideoArtworkMotion.IMMERSIVE,
                modifier = Modifier.size(320.dp, 440.dp),
                fillArtworkSlot = true,
                video = { if (it) DisposableEffect(Unit) {
                    attached++
                    onDispose { detached++ }
                } },
                artwork = { Box(Modifier.fillMaxSize()) },
            )
        }
        compose.waitForIdle()
        compose.runOnIdle {
            presenting.value = false
            needed.value = false
        }
        // Several frames around the zero-crossing where a bouncy spring can
        // go slightly negative. Do not release/recreate the decoder between.
        repeat(30) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            if (it < 12) compose.runOnIdle { assertEquals(0, detached) }
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(1, attached)
            assertEquals(1, detached)
        }
    }

    @Test fun sharedBoundsChangeWidthAndHeightTogetherWithoutTwoStepStaging() {
        val coverWidth = 320
        val videoWidth = 348
        val coverHeight = 320
        val videoHeight = 196
        assertEquals(320f, sharedVideoMorphDimension(coverWidth, videoWidth, 0f), 0.001f)
        assertEquals(320f, sharedVideoMorphDimension(coverHeight, videoHeight, 0f), 0.001f)
        for (p in listOf(0.20f, 0.35f, 0.50f, 0.75f)) {
            val width = sharedVideoMorphDimension(coverWidth, videoWidth, p)
            val height = sharedVideoMorphDimension(coverHeight, videoHeight, p)
            assertTrue("width must be moving even at early progress", width > coverWidth)
            assertTrue("height must be moving even at early progress", height < coverHeight)
            assertEquals(
                "the axes should share one progress to prevent corner catch-up",
                (width - coverWidth) / (videoWidth - coverWidth),
                (height - coverHeight) / (videoHeight - coverHeight),
                0.001f,
            )
        }
        assertEquals(348f, sharedVideoMorphDimension(coverWidth, videoWidth, 1f), 0.001f)
        assertEquals(196f, sharedVideoMorphDimension(coverHeight, videoHeight, 1f), 0.001f)
    }

    @Test fun loadingIndicatorOnlyAppearsWhileAnUnpreparedClipLoads() {
        val loading = CapsuleVideoPlaybackState(
            preferredMode = CapsulePlaybackMode.VIDEO, phase = CapsuleVideoPhase.PREPARING,
        )
        assertTrue(shouldShowVideoLoading(loading))
        assertEquals(false, shouldShowVideoLoading(loading.copy(preparedVideoReady = true)))
        assertEquals(false, shouldShowVideoLoading(loading.copy(firstFrameReady = true)))
        assertEquals(false, shouldShowVideoLoading(loading.copy(phase = CapsuleVideoPhase.BUFFERING)))
    }

    @Test fun switchLabelsKeepTheirBoundsThroughRapidSelectionReversals() {
        val state = mutableStateOf(CapsuleVideoPlaybackState())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CapsuleAudioVideoToggle(state.value, Color.White, true, {}, {}, lightStyle = true)
        }
        compose.waitForIdle()
        val audio = compose.onNodeWithText("audio").fetchSemanticsNode().boundsInRoot
        val video = compose.onNodeWithText("video").fetchSemanticsNode().boundsInRoot
        repeat(8) { index ->
            compose.runOnIdle {
                state.value = if (index % 2 == 0) CapsuleVideoPlaybackState(
                    preferredMode = CapsulePlaybackMode.VIDEO, mode = CapsulePlaybackMode.VIDEO,
                    phase = CapsuleVideoPhase.PLAYING, firstFrameReady = true,
                ) else CapsuleVideoPlaybackState()
            }
            compose.mainClock.advanceTimeBy(48)
            compose.waitForIdle()
            assertEquals(audio, compose.onNodeWithText("audio").fetchSemanticsNode().boundsInRoot)
            assertEquals(video, compose.onNodeWithText("video").fetchSemanticsNode().boundsInRoot)
        }
    }

    @Test fun lightSwitchAcceptsEveryTapDuringLoadingAndReversal() = verifyTaps(light = true)
    @Test fun plainSwitchAcceptsEveryTapDuringLoadingAndReversal() = verifyTaps(light = false)

    private fun verifyTaps(light: Boolean) {
        val state = mutableStateOf(CapsuleVideoPlaybackState())
        var audioClicks = 0
        var videoClicks = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CapsuleAudioVideoToggle(state.value, Color.White, true,
                onAudioClick = { audioClicks++; state.value = CapsuleVideoPlaybackState() },
                onVideoClick = {
                    videoClicks++
                    state.value = CapsuleVideoPlaybackState(
                        preferredMode = CapsulePlaybackMode.VIDEO, phase = CapsuleVideoPhase.RESOLVING)
                },
                modifier = Modifier.size(240.dp, 48.dp), lightStyle = light,
            )
        }
        repeat(10) {
            compose.onNodeWithText(if (light) "video" else "VIDEO").performTouchInput { click() }
            compose.mainClock.advanceTimeBy(32)
            // A repeat tap while loading reaches the service's idempotent
            // handler, instead of the UI dropping input for an animation.
            compose.onNodeWithText(if (light) "video" else "VIDEO").performTouchInput { click() }
            compose.onNodeWithText(if (light) "audio" else "AUDIO").performTouchInput { click() }
            compose.mainClock.advanceTimeBy(32)
        }
        compose.runOnIdle {
            assertEquals(20, videoClicks)
            assertEquals(10, audioClicks)
            assertEquals(CapsulePlaybackMode.AUDIO, state.value.preferredMode)
        }
    }

    @Test fun lightKeepsThePreparingSurfaceWhenFirstFrameArrives() = verifyStableOutput(320, 280, true, 0)
    @Test fun immersiveKeepsThePreparingSurfaceWhenFirstFrameArrives() = verifyStableOutput(380, 440, true, 12, motion = CapsuleVideoArtworkMotion.IMMERSIVE)
    @Test fun enlargedLightWindowKeepsOneFixedNativeViewport() = verifyStableOutput(320, 280, true, 0, 1.08f)

    private fun verifyStableOutput(width: Int, height: Int, fill: Boolean, inset: Int, widthScale: Float = 1f,
        motion: CapsuleVideoArtworkMotion = CapsuleVideoArtworkMotion.SCULPTED) {
        val presenting = mutableStateOf(false)
        val needed = mutableStateOf(true)
        var attaches = 0
        var detaches = 0
        val measured = mutableListOf<IntSize>()
        var coverSize = IntSize.Zero
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CapsuleVideoArtworkTransition(
                presentingVideo = presenting.value,
                needsSurface = needed.value,
                modifier = Modifier.size(width.dp, height.dp),
                fillArtworkSlot = fill,
                videoSidePadding = inset.dp,
                videoWidthScale = widthScale,
                motion = motion,
                video = { active ->
                    if (active) DisposableEffect(Unit) {
                        attaches++
                        onDispose { detaches++ }
                    }
                    Box(Modifier.fillMaxSize().onSizeChanged { measured.add(it) })
                },
                artwork = { Box(Modifier.fillMaxSize().onSizeChanged { coverSize = it }) },
            )
        }
        compose.waitForIdle()
        val preparingSize = measured.single()
        assertTrue(preparingSize.width > 0 && preparingSize.height > 0)
        assertEquals(16f / 9f, preparingSize.width.toFloat() / preparingSize.height, 0.02f)
        if (widthScale > 1f) assertTrue("VIDEO may grow beyond the cover without resizing its decoder", preparingSize.width > coverSize.width)
        compose.runOnIdle { presenting.value = true }
        compose.mainClock.advanceTimeBy(120)
        compose.waitForIdle()
        assertEquals("first-frame readiness must not replace the output", 1, attaches)
        assertEquals(0, detaches)
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals("native viewport must not resize during the reveal", listOf(preparingSize), measured)
        // Rapid readiness reversals interrupt the animation, not the surface lease.
        compose.runOnIdle { presenting.value = false }
        compose.mainClock.advanceTimeBy(80)
        compose.runOnIdle { presenting.value = true }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        assertEquals(1, attaches)
        assertEquals(0, detaches)
        assertEquals(listOf(preparingSize), measured)
        // Only leaving the decoder lifecycle may detach it.
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { needed.value = false; presenting.value = false }
        compose.mainClock.advanceTimeBy(80)
        compose.runOnIdle { assertEquals("exit still remains attached during reverse motion", 0, detaches) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("AUDIO must release the renderer", 1, detaches) }
    }

    @Test fun immersiveBackgroundFollowsExactlyTheCoverVideoOpticalCurve() {
        for (i in 0..100) {
            val progress = i / 100f
            val cover = capsulePhotoOpacity(progress, CapsuleVideoBlendStyle.IMMERSION)
            val page = capsuleImmersiveVideoBackplateAlpha(progress)
            assertEquals("VIDEO page and photo must be a single handoff",
                1f, cover + page, 0.0001f)
        }
        assertEquals(0f, capsuleImmersiveVideoBackplateAlpha(0f), 0.0001f)
        assertEquals(1f, capsuleImmersiveVideoBackplateAlpha(1f), 0.0001f)
    }
}
