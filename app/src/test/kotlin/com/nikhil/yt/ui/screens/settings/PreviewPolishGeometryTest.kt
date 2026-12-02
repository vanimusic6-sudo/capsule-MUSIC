package com.nikhil.yt.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewPolishGeometryTest {
    @Test fun cropStaysCenteredAndKeepsRoundedMask() {
        for(i in 0..100) {
            val b=cropPreviewBounds(i/100f)
            assertEquals(120f,b.x+b.width/2f,.001f)
            assertTrue(b.width in 72f..138f)
            assertTrue(b.radius>0f && b.radius<=minOf(b.width,b.height)/2f)
        }
        assertEquals(72f,cropPreviewBounds(1f).width,0f)
    }
    @Test fun lyricScrollIsContinuousAndClamped() {
        var last=0f
        for(i in 0..1000) {
            val p=lyricPreviewPose(SettingPreviewKind.LYRIC_SCROLL,i/1000f,1f,1f)
            assertTrue(p.scrollRows>=last && p.scrollRows-last<.01f)
            assertEquals(1f+p.scrollRows,p.focus,.001f)
            last=p.scrollRows
        }
        assertEquals(1f,last,0f)
        assertEquals(0f,lyricPreviewPose(SettingPreviewKind.LYRIC_SCROLL,1f,0f,1f).scrollRows,0f)
    }
}
