package com.nikhil.yt.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewStickerPoseTest {
    @Test fun frontAndRearExchangeWithoutEndpointJump() {
        for(direction in listOf(-1f,1f)) {
            val front=previewStickerPose(0f,true,direction)
            val rear=previewStickerPose(0f,false,direction)
            assertEquals(front,previewStickerPose(1f,false,direction))
            assertEquals(rear,previewStickerPose(1f,true,direction))
            assertEquals(0f,previewStickerPose(.5f,true,direction).layer,0f)
            assertEquals(2f,previewStickerPose(.5f,false,direction).layer,0f)
            for(i in 0..100) {
                val a=previewStickerPose(i/100f,true,direction)
                val b=previewStickerPose(i/100f,false,direction)
                assertTrue(a.scale in .92f..1f && b.scale in .92f..1f)
                assertEquals(0f,a.travel+b.travel,.0001f)
            }
        }
    }
}
