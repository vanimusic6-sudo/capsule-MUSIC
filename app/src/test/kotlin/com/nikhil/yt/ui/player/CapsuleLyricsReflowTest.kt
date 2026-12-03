package com.nikhil.yt.ui.player

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapsuleLyricsReflowTest {
    @Test fun matchingElementsOccupyTheSameMovingAnchorInBothDirections() {
        val closed = mutableStateOf(1f)
        val reflow = CapsuleLyricsReflow(closed)
        reflow.viewport = Rect(0f, 0f, 400f, 900f)
        val source = Rect(30f, 640f, 370f, 724f)
        val target = Rect(20f, 760f, 380f, 844f)
        reflow.measure(LyricsReflowPart.TRANSPORT, false, source)
        reflow.measure(LyricsReflowPart.TRANSPORT, true, target)
        for (i in 0..100) {
            closed.value = i / 100f
            val a = source.center + reflow.offset(LyricsReflowPart.TRANSPORT, false)
            val b = target.center + reflow.offset(LyricsReflowPart.TRANSPORT, true)
            assertEquals(a.x, b.x, 0.001f)
            assertEquals(a.y, b.y, 0.001f)
            assertTrue(a.y in source.center.y..target.center.y)
        }
    }

    @Test fun transportEdgesMeetAtEveryFrameAndEndpointsAreNatural() {
        val closed = mutableStateOf(1f)
        val reflow = CapsuleLyricsReflow(closed)
        reflow.viewport = Rect(0f, 0f, 400f, 900f)
        val source = Rect(30f, 640f, 370f, 724f)
        val target = Rect(20f, 760f, 380f, 844f)
        reflow.measure(LyricsReflowPart.TRANSPORT, false, source)
        reflow.measure(LyricsReflowPart.TRANSPORT, true, target)
        for (i in 0..100) {
            closed.value = i / 100f
            assertEquals(source.width * reflow.widthScale(LyricsReflowPart.TRANSPORT, false),
                target.width * reflow.widthScale(LyricsReflowPart.TRANSPORT, true), 0.001f)
            val out = lyricsModeSceneOpacity(closed.value, false)
            val into = lyricsModeSceneOpacity(closed.value, true)
            assertTrue(out in 0f..1f && into in 0f..1f)
            assertTrue(out + into * (1f - out) >= 0.88f - 0.001f)
        }
        assertEquals(1f, reflow.widthScale(LyricsReflowPart.TRANSPORT, false), 0f)
    }

    @Test fun lateLayoutCannotRedirectAnActiveHandoff() {
        val closed = mutableStateOf(1f)
        val reflow = CapsuleLyricsReflow(closed)
        reflow.viewport = Rect(0f, 0f, 400f, 900f)
        val source = Rect(30f, 500f, 370f, 584f)
        val target = Rect(20f, 700f, 380f, 784f)
        reflow.measure(LyricsReflowPart.TRANSPORT, false, source)
        reflow.measure(LyricsReflowPart.TRANSPORT, true, target)
        closed.value = 0.5f
        val before = reflow.offset(LyricsReflowPart.TRANSPORT, false)
        reflow.measure(LyricsReflowPart.TRANSPORT, true, Rect(20f, 600f, 380f, 684f))
        assertEquals(before, reflow.offset(LyricsReflowPart.TRANSPORT, false))
        closed.value = 0f
        reflow.measure(LyricsReflowPart.TRANSPORT, true, Rect(20f, 600f, 380f, 684f))
        assertEquals(100f, reflow.offset(LyricsReflowPart.TRANSPORT, false).y, 0.001f)
    }

    @Test fun missingAndOffscreenAnchorsDoNotMoveContent() {
        val closed = mutableStateOf(0.5f)
        val reflow = CapsuleLyricsReflow(closed)
        reflow.viewport = Rect(0f, 0f, 400f, 900f)
        reflow.measure(LyricsReflowPart.TITLE, false, Rect(20f, -200f, 350f, -100f))
        assertEquals(Offset.Zero, reflow.offset(LyricsReflowPart.TITLE, false))
        reflow.measure(LyricsReflowPart.TITLE, true, Rect(50f, 20f, 350f, 84f))
        assertEquals(Offset.Zero, reflow.offset(LyricsReflowPart.TITLE, true))
        reflow.clearDestination()
        assertEquals(Offset.Zero, reflow.offset(LyricsReflowPart.TITLE, true))
    }
}
