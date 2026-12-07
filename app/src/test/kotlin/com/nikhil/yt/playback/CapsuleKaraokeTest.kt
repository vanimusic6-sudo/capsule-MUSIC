package com.nikhil.yt.playback

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.*
import org.junit.Test

class CapsuleKaraokeTest {
    private fun rms(rate: Int, hz: Int, side: Boolean, enabled: Boolean): Double {
        val stage = CapsuleKaraokeStage(rate, 2)
        stage.setEnabled(enabled)
        val frame = DoubleArray(2)
        var sum = 0.0
        for (i in 0 until rate) {
            val sample = 0.3 * sin(2.0 * PI * hz * i / rate)
            frame[0] = sample
            frame[1] = if (side) -sample else sample
            stage.apply(frame)
            if (i >= rate / 2) sum += frame[0] * frame[0]
        }
        return sqrt(sum / (rate / 2))
    }

    @Test fun reducesCenteredVoiceButKeepsBassAndStereoSide() {
        for (rate in listOf(4000, 16000, 44100, 48000, 96000, 384000)) {
            val vocal = rms(rate, 1000, false, true) / rms(rate, 1000, false, false)
            val bass = rms(rate, 50, false, true) / rms(rate, 50, false, false)
            assertTrue("center voice ratio = $vocal", vocal < 0.025)
            assertTrue("bass ratio = $bass", bass > 0.95)
            assertEquals(rms(rate, 1000, true, false), rms(rate, 1000, true, true), 1e-10)
        }
    }

    @Test fun rampsAndBypassesUnsupportedChannelLayouts() {
        val stage = CapsuleKaraokeStage(48000, 2)
        val frame = doubleArrayOf(0.5, 0.5)
        stage.setEnabled(true)
        stage.apply(frame)
        assertTrue(frame[0] > 0.499)
        repeat(4000) { frame[0] = 0.5; frame[1] = 0.5; stage.apply(frame) }
        stage.setEnabled(false)
        repeat(4000) { frame[0] = 0.5; frame[1] = 0.5; stage.apply(frame) }
        assertFalse(stage.active)
        assertArrayEquals(doubleArrayOf(0.5, 0.5), frame, 1e-10)
        for (channels in listOf(1, 6)) {
            val mono = CapsuleKaraokeStage(48000, channels)
            mono.setEnabled(true)
            val data = DoubleArray(channels) { 0.4 }
            mono.apply(data)
            assertFalse(mono.active)
            assertArrayEquals(DoubleArray(channels) { 0.4 }, data, 0.0)
        }
    }

    @Test fun karaokeOnlyPreservesFrameCountAndReturnsToBitExactBypass() {
        val filter = CapsuleStudioEqFilter(48000, 2)
        fun pcm(): ByteBuffer = ByteBuffer.allocate(4800 * 4).order(ByteOrder.nativeOrder()).apply {
            repeat(4800) { putShort(12000); putShort(12000) }
            flip()
        }
        fun render(): ByteArray {
            val input = pcm()
            val output = ByteBuffer.allocate(input.remaining()).order(ByteOrder.nativeOrder())
            filter.process(input, output)
            assertEquals(4800 * 4, output.position())
            assertEquals(0, filter.pendingBytes)
            return output.array()
        }
        filter.setKaraoke(true)
        assertFalse(render().contentEquals(pcm().array()))
        filter.setKaraoke(false)
        render()
        assertArrayEquals(pcm().array(), render())
        assertTrue(CapsuleStudioSound(karaoke = true).enabled)
    }
}
