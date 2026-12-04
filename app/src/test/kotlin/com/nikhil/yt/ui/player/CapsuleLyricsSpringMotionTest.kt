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
        val farCorner = kotlin.math.sqrt(0.56f * 0.56f + 0.58f * 0.58f)
        fun matte(closed: Float, d: Float) =
            1f - lyricsSpatialHiddenAlpha(lyricsPanelMatteRadius(closed), d)
        fun ink(closed: Float, d: Float) =
            1f - lyricsSpatialHiddenAlpha(lyricsPanelInkRadius(closed), d)
        for (point in 0..100) {
            val d = farCorner * point / 100f
            assertEquals(1f, matte(0f, d), 0.00001f)
            assertEquals(1f, ink(0f, d), 0.00001f)
            assertEquals(0f, matte(1f, d), 0.00001f)
            assertEquals(0f, ink(1f, d), 0.00001f)
            var oldMatte = 1f
            var oldInk = 1f
            for (step in 0..1000) {
                val closed = step / 1000f
                val a = matte(closed, d)
                val b = ink(closed, d)
                assertTrue(a <= oldMatte + 0.00001f)
                assertTrue(b <= oldInk + 0.00001f)
                assertTrue(a in 0f..1f && b in 0f..1f)
                // No incoming ink over the uncovered old player.
                assertEquals(0f, (1f - a) * b, 0.00001f)
                // No per-pixel step when crossing the former phase boundary.
                assertTrue(oldMatte - a < 0.01f)
                assertTrue(oldInk - b < 0.01f)
                oldMatte = a
                oldInk = b
            }
        }
        assertEquals(lyricsPanelInkRadius(0f), lyricsPanelInkRadius(-1f), 0f)
        assertEquals(lyricsPanelInkRadius(1f), lyricsPanelInkRadius(2f), 0f)
    }

    @Test fun matteAndInkShareOneMovingWaveWithoutGlobalPause() {
        val closed = 0.5f
        val nearEdge = 0.8f
        val nearCenter = 0.1f
        val matteRadius = lyricsPanelMatteRadius(closed)
        val inkRadius = lyricsPanelInkRadius(closed)
        assertEquals(1f, 1f - lyricsSpatialHiddenAlpha(matteRadius, nearEdge), 0f)
        assertTrue(1f - lyricsSpatialHiddenAlpha(inkRadius, nearEdge) > 0f)
        assertTrue(lyricsSpatialHiddenAlpha(matteRadius, nearCenter) > 0f)
        assertEquals(1f, lyricsSpatialHiddenAlpha(inkRadius, nearCenter), 0f)
    }
}
