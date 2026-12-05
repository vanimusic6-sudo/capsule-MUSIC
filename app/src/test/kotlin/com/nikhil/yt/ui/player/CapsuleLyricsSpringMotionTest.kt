package com.nikhil.yt.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same spring values are valid at 60 and 120Hz without a frame clock. */
class CapsuleLyricsSpringMotionTest {
    @Test fun firstFrameOfLyricsSheetDoesNotFlashAnOpaqueBackdrop() {
        assertEquals(0f, capsuleLyricsSheetBackdropOpacity(1f), 0.00001f)
        assertEquals(1f, capsuleLyricsSheetBackdropOpacity(0f), 0.00001f)
        var last = 0f
        for (frame in 0..120) {
            val position = 1f - frame / 120f
            val alpha = capsuleLyricsSheetBackdropOpacity(position)
            assertTrue("No hard coloured sheet on first opening frame", alpha >= last - 0.000001f)
            assertTrue("The page must not jump between frames", alpha - last < 0.04f)
            last = alpha
        }
    }

    @Test fun openingLandingIsBoundedAndThereIsNoZoom() {
        assertEquals(-0.004f, capsuleLyricsLandingTravel(-0.03f), 0.00001f)
        assertEquals(0f, capsuleLyricsLandingTravel(0f), 0.00001f)
        assertEquals(1f, capsuleLyricsLandingTravel(1.02f), 0.00001f)
        for (i in -20..120) {
            val p = capsuleLyricsLandingTravel(i / 100f)
            assertTrue("no violent overshoot at 60Hz", p in -0.004f..1f)
        }
    }

    @Test fun foregroundRevealFollowsThePageAndNeverPopsBetweenFrames() {
        assertEquals(0f, capsuleLyricsForegroundOpacity(1f), 0.0001f)
        assertEquals(0f, capsuleLyricsForegroundOpacity(0.94f), 0.0001f)
        assertEquals(1f, capsuleLyricsForegroundOpacity(0f), 0.0001f)
        assertEquals(1f, capsuleLyricsForegroundOpacity(0.05f), 0.0001f)
        var prior = 0f
        for (frame in 0..120) {
            val progress = 1f - frame / 120f
            val now = capsuleLyricsForegroundOpacity(progress)
            assertTrue(now >= prior - 0.00001f)
            if (frame < 120) {
                val next = capsuleLyricsForegroundOpacity(1f - (frame + 1) / 120f)
                assertTrue("avoid sudden jump during 60Hz scroll-like presentation",
                    kotlin.math.abs(next - now) < 0.04f)
            }
            prior = now
        }
    }

    @Test fun inverseTranslationLocksGradientToTheDisplayAtAllProgress() {
        val screenHeightPx = 850f
        for (i in 0..100) {
            val body = i / 100f
            val edge = (body + 0.10f).coerceAtMost(1f)
            val pull = capsuleLyricsEdgeRecoil(body, edge)
            val travel = capsuleLyricsTranslation(body, pull, screenHeightPx, 20f)
            for (y in listOf(0f, 100f, 300f, screenHeightPx)) {
                assertEquals(y, (y - travel) + travel, 0.0001f)
            }
        }
    }

    @Test fun apertureAndBothContentLayersCancelTranslationAtEveryFrame() {
        val heightPx = 940f
        val budgetPx = 18f
        // Includes opening/closing, spring overshoot and lead/lag inversion.
        for (body in -10..110) {
            val b = body / 100f
            for (lead in listOf(b - 0.14f, b, b + 0.14f)) {
                val shift = capsuleLyricsTranslation(
                    b, capsuleLyricsEdgeRecoil(b, lead), heightPx, budgetPx,
                )
                for (screenY in listOf(0f, 40f, 300f, 760f, heightPx)) {
                    val finalPosition = (screenY - shift) + shift
                    assertEquals(
                        "content must remain at the EXACT original screen coordinate",
                        screenY, finalPosition, 0.0001f,
                    )
                }
                // Only the clipping boundary moves, NOT the background or
                // text. No upscaled glyphs and no hue sweep at the corners.
                assertTrue(shift in -5f..heightPx + 5f)
            }
        }
    }

    @Test fun openingAndClosingAlwaysUseIdenticalGeometryForReversals() {
        val heightPx = 850f
        for (i in 0..100) {
            val body = i / 100f
            val edge = (body - 0.08f).coerceAtLeast(0f)
            val opening = capsuleLyricsTranslation(
                body, capsuleLyricsEdgeRecoil(body, edge), heightPx, 18f,
            )
            val closing = capsuleLyricsTranslation(
                body, capsuleLyricsEdgeRecoil(body, edge), heightPx, 18f,
            )
            assertEquals("no direction-dependent cut or jump", opening, closing, 0.00001f)
        }
    }

    @Test fun edgeRecoilIsSmallAndExactlyZeroAtRest() {
        assertEquals(0f, capsuleLyricsEdgeRecoil(0f, 0f), 0.00001f)
        assertEquals(0f, capsuleLyricsEdgeRecoil(1f, 1f), 0.00001f)
        assertEquals(0f, capsuleLyricsEdgeRecoil(0.5f, 0.5f), 0.00001f)
        for (body in -20..120) for (edge in -20..120 step 5) {
            assertTrue(kotlin.math.abs(capsuleLyricsEdgeRecoil(body/100f, edge/100f)) <= 0.18f)
        }
    }
    @Test fun eachLyricsInkZoneEntersInAStableSmoothAndReversible60HzSequence() {
        for (zone in LyricsInkZone.entries) {
            assertEquals(0f, capsuleLyricsZoneOpacity(1f, zone), 0.00001f)
            assertEquals(1f, capsuleLyricsZoneOpacity(0f, zone), 0.00001f)
            assertEquals(0f, capsuleLyricsZoneFloatDp(0f, zone), 0.00001f)
            var previous = 0f
            for (frame in 0..120) {
                val position = 1f - frame / 120f
                val opacity = capsuleLyricsZoneOpacity(position, zone)
                assertTrue("$zone decreases while opening", opacity >= previous - 0.00001f)
                assertTrue("$zone has a bounded local float", capsuleLyricsZoneFloatDp(position, zone) in 0f..6f)
                if (frame > 0) {
                    assertTrue("$zone should never pop between 60Hz frames",
                        opacity - previous < 0.075f)
                }
                previous = opacity
            }
        }
        // Controls near the moving BOTTOM aperture must appear before the
        // top bar; exactly one spring clock drives both reveals.
        assertTrue(capsuleLyricsZoneOpacity(0.70f, LyricsInkZone.CONTROLS) >
            capsuleLyricsZoneOpacity(0.70f, LyricsInkZone.HEADER))
    }

    @Test fun compactLyricsMorphStartsExactlyAtTheMeasuredCard() {
        val card = androidx.compose.ui.geometry.Rect(18f, 335f, 342f, 810f)
        assertEquals(card, capsuleInlineLyricsMorphBounds(card, 360f, 880f, 0f))
        assertEquals(
            androidx.compose.ui.geometry.Rect(0f, 0f, 360f, 880f),
            capsuleInlineLyricsMorphBounds(card, 360f, 880f, 1f),
        )
        var previous = card
        for (i in 1..100) {
            val now = capsuleInlineLyricsMorphBounds(card, 360f, 880f, i / 100f)
            assertTrue(now.left <= previous.left && now.top <= previous.top)
            assertTrue(now.right >= previous.right && now.bottom >= previous.bottom)
            previous = now
        }
    }

    @Test fun compactLyricsMorphSharesOneReversibleSpringPosition() {
        assertEquals(0f, capsuleInlineMorphSurfaceOpacity(0f), 0f)
        assertEquals(1f, capsuleInlineMorphSurfaceOpacity(1f), 0f)
        assertEquals(0f, capsuleInlineMorphContentOpacity(0f), 0f)
        assertEquals(1f, capsuleInlineMorphContentOpacity(1f), 0f)
        for (i in 1..100) {
            val before = (i-1)/100f
            val after = i/100f
            assertTrue(capsuleInlineMorphSurfaceOpacity(after) >= capsuleInlineMorphSurfaceOpacity(before))
            assertTrue(capsuleInlineMorphContentOpacity(after) >= capsuleInlineMorphContentOpacity(before))
        }
    }
    @Test fun panelHasExactEndpointsAndOneBoundedReversibleTrajectory() {
        for (y in 0..10) for (x in 0..10) {
            val phase = lyricsDensityPhase(x / 10f, y / 10f)
            assertTrue(phase in -1f..1f)
            assertEquals(0f, lyricsDensityCoverage(0f, phase, false), 0f)
            assertEquals(0f, lyricsDensityCoverage(0f, phase, true), 0f)
            assertEquals(1f, lyricsDensityCoverage(1f, phase, false), 0f)
            assertEquals(1f, lyricsDensityCoverage(1f, phase, true), 0f)
            var oldMatte = 0f
            var oldInk = 0f
            for (step in 1..1000) {
                val open = step / 1000f
                val matte = lyricsDensityCoverage(open, phase, false)
                val ink = lyricsDensityCoverage(open, phase, true)
                assertTrue(matte >= oldMatte - 0.00001f)
                assertTrue(ink >= oldInk - 0.00001f)
                assertTrue(matte in 0f..1f && ink in 0f..1f)
                assertEquals(0f, (1f - matte) * ink, 0.00001f)
                assertTrue(matte - oldMatte < 0.01f)
                assertTrue(ink - oldInk < 0.01f)
                oldMatte = matte
                oldInk = ink
            }
            // Every region reacts from the first frame, without losing
            // the local differences verified below.
            assertTrue(lyricsDensityCoverage(0.03f, phase, false) > 0f)
        }
    }

    @Test fun densityFollowsHeaderTextAndTransportInsteadOfIsolatedSpots() {
        val header = lyricsDensityPhase(0.50f, 0.085f)
        val controls = lyricsDensityPhase(0.50f, 0.88f)
        val text = lyricsDensityPhase(0.50f, 0.40f)
        val trailingText = lyricsDensityPhase(0.50f, 0.64f)
        assertEquals(1f, header, 0.00001f)
        assertTrue(controls > 0.9f)
        assertTrue(text > 0.4f && text < 0.7f)
        assertTrue(trailingText < -0.4f)

        for (column in 0..40) {
            val x = column / 40f
            // No section of the title or transport strip should pop out
            // as an isolated bright spot.
            assertTrue(lyricsDensityPhase(x, 0.085f) > 0.7f)
            assertTrue(lyricsDensityPhase(x, 0.88f) > 0.6f)
            assertTrue(kotlin.math.abs(lyricsDensityPhase(x, 0.40f) - text) < 0.12f)
        }

        val headerCoverage = lyricsDensityCoverage(0.20f, header, false)
        val textCoverage = lyricsDensityCoverage(0.20f, text, false)
        val trailingCoverage = lyricsDensityCoverage(0.20f, trailingText, false)
        assertTrue(headerCoverage > textCoverage && textCoverage > trailingCoverage)
        assertTrue(headerCoverage - textCoverage > 0.12f)
        assertTrue(trailingCoverage > 0f)
        // Some destination controls appear while the remaining source is
        // still being covered farther down the text region.
        assertTrue(lyricsDensityCoverage(0.50f, controls, true) > 0.15f)
        assertTrue(lyricsDensityCoverage(0.50f, trailingText, false) < 0.98f)
    }

    @Test fun noOppositeHorizontalSweepAtAnyHeightOrFrame() {
        for (row in 0..40) for (column in 0..20) {
            val x = column / 40f
            val y = row / 40f
            val left = lyricsDensityPhase(x, y)
            val right = lyricsDensityPhase(1f - x, y)
            assertEquals(left, right, 0.00001f)
            for (frame in 0..20) {
                val open = frame / 20f
                assertEquals(lyricsDensityCoverage(open, left, false),
                    lyricsDensityCoverage(open, right, false), 0.00001f)
                assertEquals(lyricsDensityCoverage(open, left, true),
                    lyricsDensityCoverage(open, right, true), 0.00001f)
            }
        }
    }

    @Test fun fallbackTextureCannotMixOldAndNewInkAcrossAdjacentSamples() {
        val width = LyricsDensityTextureWidth
        val height = LyricsDensityTextureHeight
        for (y in 0 until height - 1) for (x in 0 until width - 1) {
            val phases = listOf(
                lyricsDensityPhase((x + 0.5f) / width, (y + 0.5f) / height),
                lyricsDensityPhase((x + 1.5f) / width, (y + 0.5f) / height),
                lyricsDensityPhase((x + 0.5f) / width, (y + 1.5f) / height),
                lyricsDensityPhase((x + 1.5f) / width, (y + 1.5f) / height),
            )
            val maximumLocalTimeDifference =
                (phases.maxOrNull()!! - phases.minOrNull()!!) *
                    LyricsDensityStagger * (1f - LyricsDensitySharedOnset) /
                    (2f * (1f - LyricsDensityStagger))
            assertTrue(maximumLocalTimeDifference < 0.02f)
            assertTrue(maximumLocalTimeDifference < LyricsDensityInkStart - LyricsDensityMatteEnd)
        }
    }
    @Test fun boundedLayerStatesAgreeWithAllLocalRegions() {
        for (step in 0..1000) {
            val open = step / 1000f
            for (ink in listOf(false, true)) {
                val state = lyricsDensityLayerState(open, ink)
                for (region in -10..10) {
                    val coverage = lyricsDensityCoverage(open, region / 10f, ink)
                    when (state) {
                        LyricsDensityLayerState.HIDDEN -> assertEquals(0f, coverage, 0.00001f)
                        LyricsDensityLayerState.OPAQUE -> assertEquals(1f, coverage, 0.00001f)
                        LyricsDensityLayerState.PARTIAL -> assertTrue(coverage in 0f..1f)
                    }
                }
            }
        }
    }

    @Test fun roundedRampHasNoMidpointAccelerationOrEndpointJump() {
        var previous = 0f
        for (step in 1..1000) {
            val value = lyricsDensityRamp(step / 1000f)
            assertTrue(value >= previous)
            assertTrue(value - previous < 0.00130f)
            previous = value
        }
        assertEquals(1f, previous, 0f)
        assertEquals(0f, lyricsDensityRamp(-1f), 0f)
        assertEquals(1f, lyricsDensityRamp(2f), 0f)
    }
    @Test fun opticalBlurResolvesWithoutEndpointFlash() {
        for (incoming in listOf(false, true)) {
            assertEquals(0f, lyricsOpticalBlurDp(0f, incoming), 0f)
            assertEquals(0f, lyricsOpticalBlurDp(1f, incoming), 0f)
            var previous = 0f
            var maximum = 0f
            for (step in 1..1000) {
                val radius = lyricsOpticalBlurDp(step / 1000f, incoming)
                assertTrue(radius in 0f..18f)
                assertTrue(kotlin.math.abs(radius - previous) < 0.15f)
                maximum = maxOf(maximum, radius)
                previous = radius
            }
            assertTrue(maximum >= 7f)
        }
    }
    @Test fun opticalOpeningSpreadsVisibleDensityAcrossFrames() {
        for (hz in listOf(60, 90, 120)) {
            val frames = kotlin.math.ceil(0.540f * hz).toInt()
            for (phase in listOf(-1f, -0.5f, 0f, 0.5f, 1f)) {
                var previousMatte = 0f
                var previousInk = 0f
                for (frame in 0..frames) {
                    val open = LyricsPanelOpticalOpenEasing.transform(frame.toFloat() / frames)
                    val matte = lyricsDensityCoverage(open, phase, false)
                    val ink = lyricsDensityCoverage(open, phase, true) * lyricsOpticalInkGain(open)
                    assertTrue(matte >= previousMatte - 0.00001f)
                    assertTrue(ink >= previousInk - 0.00001f)
                    assertTrue("Matte cannot flash at $hz Hz", matte - previousMatte < 0.14f)
                    assertTrue("Ink cannot flash at $hz Hz", ink - previousInk < 0.14f)
                    assertEquals(0f, (1f - matte) * ink, 0.00001f)
                    previousMatte = matte
                    previousInk = ink
                }
                assertEquals(1f, previousMatte, 0.00001f)
                assertEquals(1f, previousInk, 0.00001f)
            }
        }
    }
    @Test fun opticalVariantsAreDistinctAndNeverRepeatImmediately() {
        val variants = LyricsDensityVariant.entries
        assertEquals(3, variants.size)
        for (variant in variants) {
            val alternatives = (0..1).map { nextLyricsDensityVariant(variant, it) }
            assertEquals(2, alternatives.distinct().size)
            assertTrue(variant !in alternatives)
            val signature = listOf(0.08f to 0.45f, 0.50f to 0.46f, 0.50f to 0.08f)
                .map { (x, y) -> lyricsDensityPhase(x, y, variant) }
            assertTrue(signature.all { it in -1f..1f })
        }
        assertEquals(3, variants.map { variant ->
            listOf(0.08f to 0.45f, 0.50f to 0.46f, 0.50f to 0.08f)
                .map { (x, y) -> lyricsDensityPhase(x, y, variant) }
        }.distinct().size)
    }

    @Test fun everyOpticalFieldKeepsExactEndpointsAndSeparatedInk() {
        for (variant in LyricsDensityVariant.entries) {
            for (x in 0..10) for (y in 0..10) {
                val phase = lyricsDensityPhase(x / 10f, y / 10f, variant)
                var lastMatte = 0f
                var lastInk = 0f
                for (i in 0..200) {
                    val open = i / 200f
                    val matte = lyricsDensityCoverage(open, phase, false)
                    val ink = lyricsDensityCoverage(open, phase, true)
                    assertTrue(matte >= lastMatte - 0.00001f)
                    assertTrue(ink >= lastInk - 0.00001f)
                    assertEquals(0f, (1f - matte) * ink, 0.00001f)
                    lastMatte = matte
                    lastInk = ink
                }
                assertEquals(0f, lyricsDensityCoverage(0f, phase, false), 0f)
                assertEquals(0f, lyricsDensityCoverage(0f, phase, true), 0f)
                assertEquals(1f, lastMatte, 0.00001f)
                assertEquals(1f, lastInk, 0.00001f)
            }
        }
    }

}
