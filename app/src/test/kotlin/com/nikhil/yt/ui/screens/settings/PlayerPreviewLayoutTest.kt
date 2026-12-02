package com.nikhil.yt.ui.screens.settings

import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPreviewLayoutTest {
    @Test fun playerControlsHaveIndependentLanesAndVisibleQueueRail() {
        for(immersive in listOf(false,true)) {
            val p=playerPreviewLayout(immersive)
            assertTrue(p.metadata+8f < p.progress-2f)
            assertTrue(p.progress+7f < p.mode)
            assertTrue(p.mode+11f < p.transport)
            assertTrue(p.transport+p.transportHeight+3f < p.rail)
            assertTrue(p.rail+2f < 190f)
        }
    }
    @Test fun inlineLyricsEntersFromBelowTheUnchangedPlayer() {
        val start=inlineLyricsPreviewPose(0f)
        val end=inlineLyricsPreviewPose(1f)
        assertTrue(start.cardTop-start.scroll>=87f)
        assertTrue(end.cardTop-end.scroll in 5f..87f)
        assertTrue(start.cardTop==end.cardTop)
    }
}
