package com.nikhil.yt.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsReleaseGeometryTest {
    @Test fun eachLyricAlignmentHasItsOwnAnchor() {
        for (width in listOf(64f,82f,94f,120f,144f,200f)) {
            val actual=width.coerceAtMost(144f)
            assertEquals(18f,lyricAlignmentStart("LEFT",18f,162f,width),0f)
            assertEquals(90f,lyricAlignmentStart("CENTER",18f,162f,width)+actual/2f,.001f)
            assertEquals(162f,lyricAlignmentStart("RIGHT",18f,162f,width)+actual,.001f)
        }
    }
    @Test fun largerLyricDeckStaysInsideStage() {
        for(w in listOf(180f,240f,320f,480f,640f)) {
            val h=184f
            val card=minOf(w*.75f,280f)
            for(i in 0..100) for(old in listOf(true,false)) for(direction in listOf(-1f,1f)) {
                val pose=previewStickerPose(i/100f,old,direction,card,h,w,h+48f)
                val rad=pose.rotation*Math.PI.toFloat()/180f
                val halfW=(card*kotlin.math.abs(kotlin.math.cos(rad))+h*kotlin.math.abs(kotlin.math.sin(rad)))*pose.scale/2f
                val halfH=(card*kotlin.math.abs(kotlin.math.sin(rad))+h*kotlin.math.abs(kotlin.math.cos(rad)))*pose.scale/2f
                assertTrue(kotlin.math.abs(pose.xDp)+halfW<=w/2f-3.99f)
                assertTrue(kotlin.math.abs(pose.yDp)+halfH<=(h+48f)/2f-3.99f)
            }
        }
    }
}
