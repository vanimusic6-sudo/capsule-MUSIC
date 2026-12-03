package com.nikhil.yt.ui.component

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricViewportFocusTest {
    @Test fun opticalFocusIsSmoothAndBounded() {
        assertEquals(0f, lyricViewportDefocus(0f), 0f)
        assertEquals(0f, lyricViewportDefocus(0.1f), 0f)
        assertEquals(1f, lyricViewportDefocus(1f), 0f)
        for (i in 0 until 100) {
            val a = lyricViewportDefocus(i / 100f)
            val b = lyricViewportDefocus((i + 1) / 100f)
            assertTrue(b >= a)
            assertTrue(b - a < 0.025f)
        }
    }
}
