package com.nikhil.yt.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.PI

class PreviewStickerPoseTest {
    @Test fun exchangeEndpointsMatchAndEveryFrameFitsTheStage() {
        for (width in listOf(180f,240f,320f,480f,640f)) {
            for (height in listOf(92f,144f,192f)) {
                for (cardWidth in listOf(minOf(width*.43f,height*.59f),minOf(width*.59f,250f))) {
                    val stageHeight=height+48f
                    for(direction in listOf(-1f,1f)) {
                        fun pose(p:Float,old:Boolean)=previewStickerPose(p,old,direction,cardWidth,height,width,stageHeight)
                        assertEquals(pose(0f,true),pose(1f,false))
                        assertEquals(pose(0f,false),pose(1f,true))
                        assertEquals(0f,pose(.5f,true).layer,0f)
                        assertEquals(2f,pose(.5f,false).layer,0f)
                        val left=pose(.5f,true)
                        val right=pose(.5f,false)
                        assertTrue(abs(left.xDp-right.xDp)>=width*.49f)
                        for(i in 0..100) for(old in listOf(true,false)) {
                            val a=pose(i/100f,old)
                            val r=a.rotation*PI.toFloat()/180f
                            val halfW=(cardWidth*abs(cos(r))+height*abs(sin(r)))*a.scale*.5f
                            val halfH=(cardWidth*abs(sin(r))+height*abs(cos(r)))*a.scale*.5f
                            assertTrue(abs(a.xDp)+halfW<=width*.5f-3.99f)
                            assertTrue(abs(a.yDp)+halfH<=stageHeight*.5f-3.99f)
                            assertTrue(a.scale in 0f..1f)
                        }
                    }
                }
            }
        }
    }
}
