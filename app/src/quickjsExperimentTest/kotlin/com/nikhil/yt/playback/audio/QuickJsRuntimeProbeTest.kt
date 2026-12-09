package com.nikhil.yt.playback.audio

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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

    // Exercise repeated lifecycle transitions without adding any device-startup work.
    // This is a JVM wrapper regression, not an Android native memory-leak test.
    @Test fun repeatedLocalContextsCloseAndRecover() = runBlocking {
        withTimeout(60_000L) {
            repeat(16) { cycle ->
                assertTrue("Fresh-context recovery cycle ${cycle + 1}",
                    QuickJsRuntimeProbe.recoveryAndFreshContexts())
                assertTrue("Closed fixture contract cycle ${cycle + 1}",
                    QuickJsRuntimeProbe.localFixtureContract())
            }
        }
    }
}
