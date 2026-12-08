package com.nikhil.yt.playback.audio

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickJsRuntimeProbeTest {
    @Test fun syntheticSyntaxAndNoHostBindings() = runBlocking {
        assertTrue(QuickJsRuntimeProbe.syntaxAndHostBindings())
    }

    @Test fun nativeExecutionDeadlineInterruptsInfiniteLoop() = runBlocking {
        assertTrue(QuickJsRuntimeProbe.deadlineStopsLoop())
    }

    @Test fun nativeMemoryLimitRejectsOversizedAllocation() = runBlocking {
        assertTrue(QuickJsRuntimeProbe.memoryLimitRejectsAllocation())
    }
}
