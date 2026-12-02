package com.nikhil.yt.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerIllustrationGeometryTest {
    @Test fun insetPreservesConcentricCorners() {
        val outer=StickerBounds(12f,20f,88f,88f,8f)
        val inner=outer.inset(2f)
        assertEquals(14f,inner.x,0f)
        assertEquals(22f,inner.y,0f)
        assertEquals(84f,inner.width,0f)
        assertEquals(6f,inner.radius,0f)
        assertEquals(0f,outer.inset(100f).width,0f)
    }
    @Test fun plusOnlyAppearsWithClearanceFromTheRow() {
        for(i in 0..100) {
            val pose=queueSwipePreviewPose(i/100f)
            if(queuePlusAlpha(pose)>0f) assertTrue(pose.rowRight<pose.plusX-8f)
        }
        assertEquals(1f,queuePlusAlpha(queueSwipePreviewPose(1f)),0f)
    }
    @Test fun navigationLabelsFadeBeforeTheirLaneBecomesTooShort() {
        for(i in 0..100) {
            val p=i/100f
            val layout=navigationPreviewLayout(p)
            if(layout.labelAlpha>0f) assertTrue(30f-10f*p-5f-.8f>layout.iconCenter+6f)
        }
    }
}
