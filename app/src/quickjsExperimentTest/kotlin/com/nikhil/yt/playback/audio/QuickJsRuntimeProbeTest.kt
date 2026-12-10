package com.nikhil.yt.playback.audio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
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

    @Test fun typedLocalResultsAreExactAndNotCoerced() = runBlocking {
        val expected = mapOf(
            QuickJsRuntimeProbe.LocalFixture.INTEGER to QuickJsRuntimeProbe.LocalValue.Integer(6),
            QuickJsRuntimeProbe.LocalFixture.BOOLEAN to QuickJsRuntimeProbe.LocalValue.BooleanValue(true),
            QuickJsRuntimeProbe.LocalFixture.TEMPLATE to QuickJsRuntimeProbe.LocalValue.Text("local-5"),
            QuickJsRuntimeProbe.LocalFixture.UNICODE to QuickJsRuntimeProbe.LocalValue.Text("Привет 🌍"),
            QuickJsRuntimeProbe.LocalFixture.EMBEDDED_NUL to QuickJsRuntimeProbe.LocalValue.Text("a\u0000b"),
        )
        assertEquals(QuickJsRuntimeProbe.LocalFixture.entries.toSet(), expected.keys)
        for ((fixture, value) in expected) {
            assertEquals(QuickJsRuntimeProbe.LocalOutcome.Success(value), QuickJsRuntimeProbe.runLocalFixture(fixture))
        }
    }

    @Test fun cancelledCallerDoesNotReceiveDiagnosticSuccessAndFreshCallWorks() = runBlocking {
        val cancelled = Job(coroutineContext[Job])
        cancelled.cancel()
        var propagated = false
        try {
            withContext(cancelled) {
                QuickJsRuntimeProbe.runLocalFixture(QuickJsRuntimeProbe.LocalFixture.INTEGER)
            }
        } catch (_: CancellationException) {
            propagated = true
        }
        assertTrue("Caller cancellation must propagate", propagated)
        assertEquals(
            QuickJsRuntimeProbe.LocalOutcome.Success(QuickJsRuntimeProbe.LocalValue.Integer(6)),
            QuickJsRuntimeProbe.runLocalFixture(QuickJsRuntimeProbe.LocalFixture.INTEGER),
        )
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
