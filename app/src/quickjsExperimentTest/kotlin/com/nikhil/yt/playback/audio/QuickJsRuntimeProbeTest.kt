package com.nikhil.yt.playback.audio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickJsRuntimeProbeTest {
    @Test fun runtimeOwnerSurvivesSuspensionAndClosesAfterFailure() = runBlocking {
        lateinit var thread: Thread
        try {
            QuickJsRuntimeProbe.onRuntimeThread {
                thread = Thread.currentThread()
                kotlinx.coroutines.delay(5)
                assertTrue(thread === Thread.currentThread())
                withContext(kotlinx.coroutines.Dispatchers.Default) {
                    QuickJsRuntimeProbe.onRuntimeThread {
                        assertTrue(thread === Thread.currentThread())
                    }
                }
                throw IllegalArgumentException("fixture")
            }
        } catch (expected: IllegalArgumentException) {
            assertEquals("fixture", expected.message)
        }
        thread.join(2000)
        assertTrue(!thread.isAlive)
        QuickJsRuntimeProbe.onRuntimeThread { assertTrue(thread !== Thread.currentThread()) }
    }

    @Test fun diagnosticStagesPreserveOnlyCompletedBitsAndStopOnFailure() = runBlocking {
        for (failure in listOf(
            suspend { false },
            suspend { throw IllegalStateException("local fixture"); false },
            suspend { throw NoSuchMethodError("local fixture"); false },
        )) {
            var laterCalls = 0
            val flags = QuickJsRuntimeProbe.runDiagnosticStages(listOf(
                QuickJsProbeProtocol.SYNTAX to suspend { true },
                QuickJsProbeProtocol.SOURCE_ONLY to failure,
                QuickJsProbeProtocol.DEADLINE to suspend { laterCalls++; true },
            ))
            assertEquals(QuickJsProbeProtocol.SYNTAX, flags)
            assertEquals(0, laterCalls)
        }
    }

    @Test fun diagnosticStageCancellationIsNotAResult() = runBlocking {
        var laterCalls = 0
        var cancelled = false
        try {
            QuickJsRuntimeProbe.runDiagnosticStages(listOf(
                QuickJsProbeProtocol.SYNTAX to suspend { true },
                QuickJsProbeProtocol.SOURCE_ONLY to suspend { throw CancellationException("local fixture") },
                QuickJsProbeProtocol.DEADLINE to suspend { laterCalls++; true },
            ))
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertEquals(0, laterCalls)
    }

    @Test fun memoryUsageConstructorAndNativeLimitWorkOnJvm() = runBlocking {
        val runtime = com.dokar.quickjs.QuickJs.create(kotlinx.coroutines.Dispatchers.Default)
        try {
            runtime.memoryLimit = 8L * 1024 * 1024
            assertEquals(8L * 1024 * 1024, runtime.memoryUsage.mallocLimit)
        } finally {
            runtime.close()
        }
    }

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

    @Test fun integrationCollectsCompleteTypedResultFromActualLocalRuntime() = runBlocking {
        val result = QuickJsLocalIntegrationContract.collect(evaluate = QuickJsRuntimeProbe::runLocalFixture)
        assertTrue(result is QuickJsLocalIntegrationContract.Outcome.Accepted)
        val accepted = result as QuickJsLocalIntegrationContract.Outcome.Accepted
        assertEquals(6, accepted.integer)
        assertTrue(accepted.boolean)
        assertEquals("local-5", accepted.template)
        assertEquals("Привет 🌍", accepted.unicode)
        assertEquals("a\u0000b", accepted.embeddedNul)
        assertTrue(accepted.elapsedNs >= 0L)
    }

    @Test fun integrationRejectsWrongTypeOrValueWithoutFurtherEvaluation() = runBlocking {
        for (invalid in listOf(
            QuickJsRuntimeProbe.LocalValue.BooleanValue(true),
            QuickJsRuntimeProbe.LocalValue.Integer(7),
        )) {
            var calls = 0
            val result = QuickJsLocalIntegrationContract.collect {
                calls++
                QuickJsRuntimeProbe.LocalOutcome.Success(invalid)
            }
            assertEquals(QuickJsLocalIntegrationContract.Outcome.Rejected.INVALID_RESULT, result)
            assertEquals(1, calls)
        }
    }

    @Test fun integrationDoesNotPublishPartialResultsAfterEngineFailure() = runBlocking {
        for ((failure, expected) in listOf(
            QuickJsRuntimeProbe.LocalOutcome.Failure.INTERRUPTED to QuickJsLocalIntegrationContract.Outcome.Rejected.INTERRUPTED,
            QuickJsRuntimeProbe.LocalOutcome.Failure.ENGINE_ERROR to QuickJsLocalIntegrationContract.Outcome.Rejected.ENGINE_ERROR,
        )) {
            var calls = 0
            val result = QuickJsLocalIntegrationContract.collect { fixture ->
                calls++
                if (fixture == QuickJsRuntimeProbe.LocalFixture.INTEGER) {
                    QuickJsRuntimeProbe.LocalOutcome.Success(QuickJsRuntimeProbe.LocalValue.Integer(6))
                } else failure
            }
            assertEquals(expected, result)
            assertEquals(2, calls)
        }
    }

    @Test fun integrationPropagatesCallerCancellation() = runBlocking {
        withTimeout(5_000L) {
            val entered = CompletableDeferred<Unit>()
            val pending = CompletableDeferred<QuickJsRuntimeProbe.LocalOutcome>()
            val caller = async {
                QuickJsLocalIntegrationContract.collect {
                    entered.complete(Unit)
                    pending.await()
                }
            }
            try {
                entered.await()
            } finally {
                caller.cancelAndJoin()
            }
            assertTrue(caller.isCancelled)
        }
    }

    @Test fun integrationDeadlineDiscardsPartialResultsAndFreshBatchWorks() = runBlocking {
        var calls = 0
        var waitingOperationCleanedUp = false
        val result = QuickJsLocalIntegrationContract.collect(deadlineMs = 250L) { fixture ->
            calls++
            if (fixture == QuickJsRuntimeProbe.LocalFixture.INTEGER) {
                QuickJsRuntimeProbe.LocalOutcome.Success(QuickJsRuntimeProbe.LocalValue.Integer(6))
            } else {
                try {
                    awaitCancellation()
                } finally {
                    waitingOperationCleanedUp = true
                }
            }
        }
        assertEquals(QuickJsLocalIntegrationContract.Outcome.Rejected.DEADLINE, result)
        assertEquals(2, calls)
        assertTrue(waitingOperationCleanedUp)
        val fresh = QuickJsLocalIntegrationContract.collect(evaluate = QuickJsRuntimeProbe::runLocalFixture)
        assertTrue(fresh is QuickJsLocalIntegrationContract.Outcome.Accepted)
    }

    @Test fun integrationDoesNotConvertParentDeadlineToLocalRejection() = runBlocking {
        var returnedOutcome = false
        val result = withTimeoutOrNull(250L) {
            QuickJsLocalIntegrationContract.collect {
                awaitCancellation()
            }
            returnedOutcome = true
        }
        assertNull(result)
        assertTrue("Parent cancellation must propagate through the local contract", !returnedOutcome)
    }

    @Test fun integrationCannotDisableOrExtendBatchDeadline() = runBlocking {
        for (invalid in listOf(Long.MIN_VALUE, -1L, 0L, 3_001L, Long.MAX_VALUE)) {
            var evaluated = false
            var rejected = false
            try {
                QuickJsLocalIntegrationContract.collect(deadlineMs = invalid) {
                    evaluated = true
                    QuickJsRuntimeProbe.LocalOutcome.Failure.ENGINE_ERROR
                }
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertTrue(rejected)
            assertTrue(!evaluated)
        }
    }

    @Test fun localMetadataExtractionProducesBoundedTypedFields() = runBlocking {
        val p = QuickJsRuntimeProbe
        assertEquals(
            QuickJsRuntimeProbe.MetadataOutcome.Accepted(
                QuickJsRuntimeProbe.LocalMetadata("Local track", "Local artist", 180000),
            ),
            p.readLocalMetadata(QuickJsRuntimeProbe.MetadataFixture.VALID),
        )
        assertEquals(
            QuickJsRuntimeProbe.MetadataOutcome.Accepted(
                QuickJsRuntimeProbe.LocalMetadata("Музыка 🌍", "Исполнитель", 1),
            ),
            p.readLocalMetadata(QuickJsRuntimeProbe.MetadataFixture.UNICODE),
        )
    }

    @Test fun localMetadataRejectsInvalidSchemaAndRecoversAfterMalformedJson() = runBlocking {
        val p = QuickJsRuntimeProbe
        for (fixture in listOf(
            QuickJsRuntimeProbe.MetadataFixture.MISSING_FIELD,
            QuickJsRuntimeProbe.MetadataFixture.EXTRA_FIELD,
            QuickJsRuntimeProbe.MetadataFixture.WRONG_TYPE,
            QuickJsRuntimeProbe.MetadataFixture.INVALID_DURATION,
            QuickJsRuntimeProbe.MetadataFixture.EMPTY_TITLE,
            QuickJsRuntimeProbe.MetadataFixture.CONTROL_CHARACTER,
            QuickJsRuntimeProbe.MetadataFixture.NON_OBJECT,
            QuickJsRuntimeProbe.MetadataFixture.NULL_FIELD,
            QuickJsRuntimeProbe.MetadataFixture.FRACTIONAL_DURATION,
            QuickJsRuntimeProbe.MetadataFixture.OVERSIZE_TITLE,
            QuickJsRuntimeProbe.MetadataFixture.NESTED_FIELD,
        )) {
            assertEquals(fixture.name, QuickJsRuntimeProbe.MetadataOutcome.Rejected.INVALID_METADATA,
                p.readLocalMetadata(fixture))
        }
        assertEquals(QuickJsRuntimeProbe.MetadataOutcome.Rejected.ENGINE_ERROR,
            p.readLocalMetadata(QuickJsRuntimeProbe.MetadataFixture.MALFORMED_JSON))
        assertTrue(p.readLocalMetadata(QuickJsRuntimeProbe.MetadataFixture.VALID)
            is QuickJsRuntimeProbe.MetadataOutcome.Accepted)
    }

    @Test fun isolatedSelfTestMetadataGateChecksAllLocalFixturesAndRecovery() = runBlocking {
        assertTrue(QuickJsRuntimeProbe.localMetadataContract())
    }

    @Test fun metadataGatePropagatesCancellationAndFreshGateWorks() = runBlocking {
        val cancelled = Job(coroutineContext[Job])
        cancelled.cancel()
        var propagated = false
        try {
            withContext(cancelled) { QuickJsRuntimeProbe.localMetadataContract() }
        } catch (_: CancellationException) {
            propagated = true
        }
        assertTrue("Cancellation must not publish metadata gate success", propagated)
        assertTrue(QuickJsRuntimeProbe.localMetadataContract())
    }

    @Test fun metadataRecordContainsActualAcceptedValues() = runBlocking {
        val expected = QuickJsRuntimeProbe.MetadataFixtureRecord(
            QuickJsRuntimeProbe.LocalMetadata("Local track", "Local artist", 180000),
            QuickJsRuntimeProbe.LocalMetadata("Музыка 🌍", "Исполнитель", 1),
        )
        assertEquals(expected, QuickJsRuntimeProbe.collectLocalMetadataRecord())
    }

    @Test fun metadataValidationEnforcesTextAndDurationBoundaries() {
        val p = QuickJsRuntimeProbe
        fun document(title: String, duration: String, artist: String = "artist") =
            """{"title":"$title","artist":"$artist","durationMs":$duration}"""
        for (duration in listOf("1", "86400000")) {
            assertEquals(duration.toInt(), p.validateLocalMetadata(document("a".repeat(128), duration))?.durationMs)
        }
        for (duration in listOf("0", "-1", "86400001", "2147483648", "1.5", "true", "null", "\"1\"")) {
            assertNull(duration, p.validateLocalMetadata(document("title", duration)))
        }
        assertNull(p.validateLocalMetadata(document("a".repeat(129), "1")))
        assertNull(p.validateLocalMetadata(document("title", "1", " ")))
        assertNull(p.validateLocalMetadata(document("title", "1", "a".repeat(129))))
        assertNull(p.validateLocalMetadata(document("a".repeat(2049), "1")))
        assertNull(p.validateLocalMetadata("[]"))
        assertNull(p.validateLocalMetadata("null"))
        assertNull(p.validateLocalMetadata("""{"title":[],"artist":"artist","durationMs":1}"""))
        assertNull(p.validateLocalMetadata("""{"title":"title","artist":{},"durationMs":1}"""))
    }

    @Test fun metadataValidationRejectsUnpairedSurrogatesAndPreservesPairs() {
        val p = QuickJsRuntimeProbe
        fun document(title: String) = """{"title":"$title","artist":"artist","durationMs":1}"""
        for (invalid in listOf("\uD800", "\uDC00", "\uD800a", "a\uDC00")) {
            assertNull(p.validateLocalMetadata(document(invalid)))
        }
        assertEquals("🌍", p.validateLocalMetadata(document("🌍"))?.title)
        assertNull(p.validateLocalMetadata(document("bad\\u0000title")))
    }

    @Test fun metadataConsumerRejectsUnexpectedOutcomesWithoutPartialPublication() = runBlocking {
        val p = QuickJsRuntimeProbe
        for ((failure, expected) in listOf(
            QuickJsRuntimeProbe.MetadataOutcome.Rejected.INTERRUPTED to QuickJsLocalMetadataContract.Outcome.Rejected.INTERRUPTED,
            QuickJsRuntimeProbe.MetadataOutcome.Rejected.ENGINE_ERROR to QuickJsLocalMetadataContract.Outcome.Rejected.ENGINE_ERROR,
            QuickJsRuntimeProbe.MetadataOutcome.Rejected.INVALID_METADATA to QuickJsLocalMetadataContract.Outcome.Rejected.INVALID_RESULT,
        )) {
            var calls = 0
            val result = QuickJsLocalMetadataContract.collect { fixture ->
                calls++
                if (fixture == QuickJsRuntimeProbe.MetadataFixture.VALID) p.readLocalMetadata(fixture) else failure
            }
            assertEquals(expected, result)
            assertEquals(2, calls)
        }
    }

    @Test fun metadataConsumerRejectsFailedRecoveryAfterCompleteBatch() = runBlocking {
        var calls = 0
        val p = QuickJsRuntimeProbe
        val result = QuickJsLocalMetadataContract.collect { fixture ->
            calls++
            if (calls > QuickJsRuntimeProbe.MetadataFixture.entries.size)
                QuickJsRuntimeProbe.MetadataOutcome.Rejected.INTERRUPTED
            else p.readLocalMetadata(fixture)
        }
        assertEquals(QuickJsLocalMetadataContract.Outcome.Rejected.INTERRUPTED, result)
        assertEquals(QuickJsRuntimeProbe.MetadataFixture.entries.size + 1, calls)
    }

    @Test fun metadataConsumerDeadlineDiscardsPartialResultsAndRecovers() = runBlocking {
        var cleaned = false
        val result = QuickJsLocalMetadataContract.collect(deadlineMs = 250L) { fixture ->
            if (fixture == QuickJsRuntimeProbe.MetadataFixture.VALID)
                QuickJsRuntimeProbe.MetadataOutcome.Accepted(
                    QuickJsRuntimeProbe.LocalMetadata("Local track", "Local artist", 180000),
                )
            else try {
                awaitCancellation()
            } finally {
                cleaned = true
            }
        }
        assertEquals(QuickJsLocalMetadataContract.Outcome.Rejected.DEADLINE, result)
        assertTrue(cleaned)
        assertTrue(QuickJsLocalMetadataContract.collect(evaluate = QuickJsRuntimeProbe::readLocalMetadata)
            is QuickJsLocalMetadataContract.Outcome.Accepted)
    }

    @Test fun metadataConsumerDoesNotSwallowParentDeadline() = runBlocking {
        var published = false
        val result = withTimeoutOrNull(250L) {
            QuickJsLocalMetadataContract.collect { awaitCancellation() }
            published = true
        }
        assertNull(result)
        assertTrue(!published)
    }

    @Test fun metadataConsumerRejectsInvalidBudgetsBeforeEvaluation() = runBlocking {
        for (invalid in listOf(Long.MIN_VALUE, -1L, 0L, 4001L, Long.MAX_VALUE)) {
            var evaluated = false
            var rejected = false
            try {
                QuickJsLocalMetadataContract.collect(deadlineMs = invalid) {
                    evaluated = true
                    QuickJsRuntimeProbe.MetadataOutcome.Rejected.ENGINE_ERROR
                }
            } catch (_: IllegalArgumentException) {
                rejected = true
            }
            assertTrue(rejected && !evaluated)
        }
    }

    @Test fun fixedMetadataParsersMatchIndependentExpectedOutcomes() = runBlocking {
        val p = QuickJsRuntimeProbe
        for (fixture in QuickJsRuntimeProbe.MetadataFixture.entries) {
            val reference = p.referenceLocalMetadata(fixture)
            assertTrue(fixture.name, QuickJsLocalMetadataContract.referenceMatches(fixture, reference))
            assertEquals(fixture.name, reference, p.readLocalMetadata(fixture))
        }
    }

    @Test fun shadowComparisonRejectsAnIncorrectButWellTypedValue() = runBlocking {
        val p = QuickJsRuntimeProbe
        var calls = 0
        val wrong = QuickJsRuntimeProbe.MetadataOutcome.Accepted(
            QuickJsRuntimeProbe.LocalMetadata("Local track", "Local artist", 180001),
        )
        assertTrue(!QuickJsLocalMetadataContract.referenceMatches(QuickJsRuntimeProbe.MetadataFixture.VALID, wrong))
        val result = QuickJsLocalMetadataContract.collect {
            calls++
            wrong
        }
        assertEquals(QuickJsLocalMetadataContract.Outcome.Rejected.INVALID_RESULT, result)
        assertEquals(1, calls)
        assertTrue(p.localMetadataContract())
    }

    @Test fun localAudioAndVideoDescriptionsMatchTypedReference() = runBlocking {
        val c = QuickJsLocalTrackContract
        for (fixture in QuickJsLocalTrackContract.Fixture.entries) {
            assertEquals(fixture.name, c.expected(fixture), c.reference(fixture))
            assertEquals(fixture.name, c.expected(fixture), QuickJsRuntimeProbe.readLocalTrack(fixture))
        }
        assertEquals(
            QuickJsLocalTrackContract.Batch.Accepted(
                QuickJsLocalTrackContract.Track.Audio(QuickJsLocalTrackContract.Codec.OPUS, 128000, 48000, 2),
                QuickJsLocalTrackContract.Track.Video(QuickJsLocalTrackContract.Codec.VP9, 2000000, 1280, 720, 30),
            ),
            c.collect(evaluate = QuickJsRuntimeProbe::readLocalTrack),
        )
    }

    @Test fun localTrackBatchNeverPublishesPartialOrMismatchedResults() = runBlocking {
        val c = QuickJsLocalTrackContract
        var calls = 0
        val result = c.collect { fixture ->
            calls++
            if (fixture == QuickJsLocalTrackContract.Fixture.VIDEO)
                c.expected(QuickJsLocalTrackContract.Fixture.AUDIO)
            else c.expected(fixture)
        }
        assertEquals(QuickJsLocalTrackContract.Batch.Rejected.MISMATCH, result)
        assertEquals(2, calls)
        var recoveryCalls = 0
        val failedRecovery = c.collect { fixture ->
            recoveryCalls++
            if (recoveryCalls > QuickJsLocalTrackContract.Fixture.entries.size)
                QuickJsLocalTrackContract.Outcome.Rejected.INTERRUPTED
            else c.expected(fixture)
        }
        assertEquals(QuickJsLocalTrackContract.Batch.Rejected.INTERRUPTED, failedRecovery)
    }

    @Test fun localTrackBatchDeadlineAndParentCancellationStayDistinct() = runBlocking {
        val c = QuickJsLocalTrackContract
        var cleaned = false
        val timed = c.collect(deadlineMs = 250L) { fixture ->
            if (fixture == QuickJsLocalTrackContract.Fixture.AUDIO) c.expected(fixture)
            else try { awaitCancellation() } finally { cleaned = true }
        }
        assertEquals(QuickJsLocalTrackContract.Batch.Rejected.DEADLINE, timed)
        assertTrue(cleaned)
        var returned = false
        val cancelled = withTimeoutOrNull(250L) {
            c.collect { awaitCancellation() }
            returned = true
        }
        assertNull(cancelled)
        assertTrue(!returned)
    }

    @Test fun localTrackValidationRejectsUnexpectedShapesAndNumericBounds() {
        val c = QuickJsLocalTrackContract
        fun audio(rate: String, channels: String, bitrate: String) =
            """{"kind":"audio","codec":"opus","bitrate":$bitrate,"sampleRate":$rate,"channels":$channels}"""
        assertNull(c.validate(audio("48000", "0", "128000")))
        assertNull(c.validate(audio("48000", "9", "128000")))
        assertNull(c.validate(audio("192001", "2", "128000")))
        assertNull(c.validate(audio("48000", "2", "100000001")))
        assertNull(c.validate(audio("48000", "2", "1.5")))
        assertNull(c.validate(audio("48000", "2", "true")))
        assertNull(c.validate("[]"))
        assertNull(c.validate(" ".repeat(1025)))
    }

    @Test fun singleRuntimeDiagnosticRecordMatchesIndependentWireGolden() = runBlocking {
        repeat(2) {
            val record = checkNotNull(QuickJsRuntimeProbe.collectDiagnosticRecord())
            assertTrue(QuickJsProbeProtocol.validLocalRecord(record.wireBytes()))
        }
    }

    @Test fun cancelledRecordDoesNotPublishAndNextSessionWorks() = runBlocking {
        val cancelled = Job(coroutineContext[Job])
        cancelled.cancel()
        var published = false
        try {
            withContext(cancelled) {
                QuickJsRuntimeProbe.collectDiagnosticRecord()
                published = true
            }
        } catch (_: CancellationException) {
            // Expected. No report may escape the cancelled session.
        }
        assertTrue(!published)
        val fresh = checkNotNull(QuickJsRuntimeProbe.collectDiagnosticRecord())
        assertTrue(QuickJsProbeProtocol.validLocalRecord(fresh.wireBytes()))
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
