package com.nikhil.yt.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BraccatoWordTest {
    @Test fun sweepIsBoundedMonotonicAndHandlesZeroDuration() {
        for (duration in listOf(0L, 1L, 140L, 900L, 2500L)) {
            var previous = -0.2f
            for (ms in -1000L..4000L step 10) {
                val sweep = braccatoSwipe(ms, duration)
                assertTrue(sweep.isFinite() && sweep >= -0.2001f && sweep <= 1.4001f)
                assertTrue(sweep >= previous - 0.0001f)
                previous = sweep
            }
        }
    }

    @Test fun sweepCompletesAtWordBoundary() {
        for (duration in listOf(1L, 140L, 900L, 2500L)) {
            assertTrue(braccatoSwipe(duration - 1L, duration) < 1.1f)
            assertEquals(1.1f, braccatoSwipe(duration, duration), 0.0001f)
        }
    }

    @Test fun wobbleReturnsExactlyToRest() {
        assertEquals(0f, braccatoWobble(-1L), 0f)
        assertEquals(0f, braccatoWobble(0L), 0f)
        assertEquals(0f, braccatoWobble(1000L), 0f)
        for (ms in 1L..1000L) assertTrue(braccatoWobble(ms) in 0f..1f)
    }
}
