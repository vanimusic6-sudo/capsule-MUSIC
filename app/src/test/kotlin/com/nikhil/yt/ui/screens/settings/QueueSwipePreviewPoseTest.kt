package com.nikhil.yt.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueSwipePreviewPoseTest {
    @Test fun rowMovesLeftAndArrowNeverTouchesPlus() {
        for(i in 0..100) {
            val p=queueSwipePreviewPose(i/100f)
            assertEquals(164f,p.rowRight-p.rowLeft,.001f)
            assertTrue(p.arrowStartX>p.arrowEndX)
            assertTrue(p.arrowY+4.5f<28f)
            assertTrue(p.arrowY+4.5f<43f)
            assertTrue(p.rowLeft>=7f && p.rowRight<=202f)
        }
        val end=queueSwipePreviewPose(1f)
        assertTrue(end.plusX-7f>end.rowRight)
        assertTrue(end.plusX+7f<202f)
    }
}
