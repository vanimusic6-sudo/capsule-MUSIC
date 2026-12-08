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

    @Test fun benchmarkExecutesFixedArithmetic() = runBlocking {
        val result = QuickJsRuntimeProbe.benchmark()
        assertTrue(result.initNs >= 0L)
        assertTrue(result.evalNs >= 0L)
    }

    @Test fun freshContextsRecoverFromLocalExceptionsWithoutStateCarryover() = runBlocking {
        assertTrue(QuickJsRuntimeProbe.recoveryAndFreshContexts())
    }

    @Test fun closedLocalFixtureContractPreservesScalarTypesAndUnicode() = runBlocking {
        assertTrue(QuickJsRuntimeProbe.localFixtureContract())
    }

    @Test fun nativeMemoryLimitRejectsOversizedAllocationAndRecovers() = runBlocking {
        assertTrue(QuickJsRuntimeProbe.memoryLimitRejectsAllocation())
    }
}
