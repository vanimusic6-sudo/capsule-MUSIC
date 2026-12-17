package com.nikhil.yt.playback.audio

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickJsProbeProtocolTest {
    private fun diagnosticRecord() = QuickJsRuntimeProbe.DiagnosticRecord(
        QuickJsRuntimeProbe.LocalFixtureRecord(6, true, "local-5", "Привет 🌍", "a\u0000b"),
        QuickJsRuntimeProbe.MetadataFixtureRecord(
            QuickJsRuntimeProbe.LocalMetadata("Local track", "Local artist", 180000),
            QuickJsRuntimeProbe.LocalMetadata("Музыка 🌍", "Исполнитель", 1),
        ),
        QuickJsLocalTrackContract.Batch.Accepted(
            QuickJsLocalTrackContract.Track.Audio(QuickJsLocalTrackContract.Codec.OPUS, 128000, 48000, 2),
            QuickJsLocalTrackContract.Track.Video(QuickJsLocalTrackContract.Codec.VP9, 2000000, 1280, 720, 30),
        ),
        QuickJsPrefetchPolicy.CANONICAL,
    )
    @Test fun diagnosticThermalPolicyStopsAtSevereAndAbove() {
        assertTrue(quickJsDiagnosticThermalAllows(null))
        for (status in 0..2) assertTrue(quickJsDiagnosticThermalAllows(status))
        for (status in 3..6) assertFalse(quickJsDiagnosticThermalAllows(status))
        assertFalse(quickJsDiagnosticThermalAllows(Int.MAX_VALUE))
    }

    @Test fun onlyCompleteIsolatedResultIsAccepted() {
        val p = QuickJsProbeProtocol
        assertTrue(p.validReply(p.RESPONSE, p.EXPECTED, 99001, 10100))
        assertFalse(p.validReply(p.REQUEST, p.EXPECTED, 99001, 10100))
        assertFalse(p.validReply(p.RESPONSE, p.EXPECTED, 10100, 10100))
        assertFalse(p.validReply(p.RESPONSE, p.EXPECTED, -1, 10100))
        for (bit in listOf(p.SYNTAX, p.DEADLINE, p.MEMORY, p.ISOLATED, p.NO_INTERNET, p.DATA_DIR_DENIED, p.BENCHMARK, p.SOURCE_ONLY, p.RECOVERY, p.LOCAL_FIXTURES)) {
            assertFalse(p.validReply(p.RESPONSE, p.EXPECTED xor bit, 99001, 10100))
        }
        assertFalse(p.validReply(p.RESPONSE, p.EXPECTED or 1024, 99001, 10100))
    }

    @Test fun watchdogRequiresExactReadinessAndBoundedDeathWindow() {
        val p = QuickJsProbeProtocol
        assertTrue(p.validRequestType(p.REQUEST))
        assertTrue(p.validRequestType(p.WATCHDOG_REQUEST))
        assertFalse(p.validRequestType(p.RESPONSE))
        assertFalse(p.validRequestType(p.WATCHDOG_ARMED))
        assertFalse(p.validRequestType(-1))
        assertTrue(p.validWatchdogReady(p.WATCHDOG_ARMED, p.WATCHDOG_READY_FLAGS, p.HIDDEN))
        assertTrue(p.validWatchdogReady(p.WATCHDOG_ARMED, p.WATCHDOG_READY_FLAGS, p.ACCESS_DENIED))
        assertFalse(p.validWatchdogReady(p.RESPONSE, p.WATCHDOG_READY_FLAGS, p.HIDDEN))
        assertFalse(p.validWatchdogReady(p.WATCHDOG_ARMED, p.WATCHDOG_READY_FLAGS xor p.ISOLATED, p.HIDDEN))
        assertFalse(p.validWatchdogReady(p.WATCHDOG_ARMED, p.WATCHDOG_READY_FLAGS, p.UNEXPECTED_ACCESS))
        assertFalse(p.watchdogDeathInWindow(null, 9000))
        assertFalse(p.watchdogDeathInWindow(1000, 1001))
        assertTrue(p.watchdogDeathInWindow(1000, 9000))
        assertFalse(p.watchdogDeathInWindow(1000, 13000))
        assertFalse(p.watchdogDeathInWindow(1000, 999))
    }

    @Test fun watchdogFailureEnvelopeCannotBeAcceptedAsReadinessOrSuccess() {
        val p = QuickJsProbeProtocol
        val keys = setOf(p.ISOLATION_STATUS, p.NONCE)
        val validFlags = setOf(0, p.ISOLATED or p.NO_INTERNET, p.WATCHDOG_READY_FLAGS)
        for (flags in 0..p.EXPECTED) {
            for (status in p.NOT_CHECKED..p.OTHER_ERROR) {
                val rejected = p.validWatchdogRejection(p.RESPONSE, flags, status, keys, null)
                assertTrue(rejected == (flags in validFlags))
                assertFalse(p.validWatchdogRejection(p.WATCHDOG_ARMED, flags, status, keys, null))
                if (rejected) {
                    assertFalse(p.validWatchdogReady(p.RESPONSE, flags, status))
                    assertFalse(p.validReply(p.RESPONSE, flags, 99001, 10100))
                }
            }
        }
        assertFalse(p.validWatchdogRejection(p.RESPONSE, 0, -1, keys, null))
        assertFalse(p.validWatchdogRejection(p.RESPONSE, 0, p.OTHER_ERROR + 1, keys, null))
        assertFalse(p.validWatchdogRejection(p.RESPONSE, 0, p.NOT_CHECKED, keys - p.NONCE, null))
        assertFalse(p.validWatchdogRejection(p.RESPONSE, 0, p.NOT_CHECKED, keys + p.METRICS, null))
        assertFalse(p.validWatchdogRejection(p.RESPONSE, 0, p.NOT_CHECKED, keys, LongArray(7)))
    }

    @Test fun canaryNamesCannotSelectArbitraryPaths() {
        val p = QuickJsProbeProtocol
        assertTrue(p.validCanaryName("capsule-quickjs-probe-123.tmp"))
        for (name in listOf(null, "", "../secret", "/data/local/tmp/test", "capsule-quickjs-probe-../a.tmp",
            "capsule-quickjs-probe-.tmp", "capsule-quickjs-probe-" + "a".repeat(65) + ".tmp")) {
            assertFalse(p.validCanaryName(name))
        }
        assertTrue(p.directoryIdentity("/data/user/0/test").contentEquals(p.directoryIdentity("/data/user/0/test")))
        assertFalse(p.directoryIdentity("/data/user/0/test").contentEquals(p.directoryIdentity("/data/user/1/test")))
    }

    @Test fun canaryIdentityRequiresPrivateEmptyRegularSingleLinkFile() {
        val original = QuickJsCanaryIdentity(1L, 2L, 10100, 0L, 1L, 384, true)
        assertTrue(original.validFor(10100))
        assertTrue(original.matches(original.copy(), 10100))
        assertFalse(original.validFor(10101))
        assertFalse(original.matches(null, 10100))
        for (invalid in listOf(
            original.copy(size = 1L),
            original.copy(links = 0L),
            original.copy(links = 2L),
            original.copy(regular = false),
            original.copy(uid = 10101),
            original.copy(permissions = 420), // 0644
            original.copy(permissions = 0),
            original.copy(permissions = 384 or 2048), // setuid
        )) {
            assertFalse(invalid.validFor(10100))
            assertFalse(original.matches(invalid, 10100))
            assertFalse(invalid.matches(invalid, 10100))
        }
    }

    @Test fun replacementCanaryCannotSatisfyOriginalIdentity() {
        val original = QuickJsCanaryIdentity(1L, 2L, 10100, 0L, 1L, 384, true)
        assertFalse(original.matches(original.copy(device = 2L), 10100))
        assertFalse(original.matches(original.copy(inode = 3L), 10100))
        assertFalse(original.matches(original, 10101))
    }

    @Test fun onlyDenialOrNamespaceHidingIsAccepted() {
        val p = QuickJsProbeProtocol
        assertTrue(p.canaryDenied(p.ACCESS_DENIED))
        assertTrue(p.canaryDenied(p.HIDDEN))
        for (status in listOf(p.NOT_CHECKED, p.UNEXPECTED_ACCESS, p.DIRECTORY_MISMATCH, p.OTHER_ERROR, -1)) {
            assertFalse(p.canaryDenied(status))
        }
    }

    @Test fun requestAndResponseRejectUnexpectedFields() {
        val p = QuickJsProbeProtocol
        val request = setOf(p.CANARY_NAME, p.DIRECTORY_ID, p.NONCE)
        assertTrue(p.validRequestKeys(request))
        assertFalse(p.validRequestKeys(request + "script"))
        assertFalse(p.validRequestKeys(request - p.NONCE))
        val response = setOf(p.ISOLATION_STATUS, p.NONCE)
        assertTrue(p.validReplyKeys(response))
        assertTrue(p.validReplyKeys(response + p.METRICS))
        assertTrue(p.validReplyKeys(response + p.METRICS + p.LOCAL_RECORD))
        assertFalse(p.validReplyKeys(response + p.LOCAL_RECORD))
        assertFalse(p.validReplyKeys(response + "url"))
        assertFalse(p.validReplyKeys(response - p.NONCE))
    }

    @Test fun nonceMustMatchInFull() {
        val p = QuickJsProbeProtocol
        val nonce = ByteArray(p.NONCE_BYTES) { it.toByte() }
        assertTrue(p.matchesNonce(nonce, nonce.copyOf()))
        assertFalse(p.matchesNonce(nonce, null))
        assertFalse(p.matchesNonce(nonce, ByteArray(31)))
        assertFalse(p.matchesNonce(nonce, nonce.copyOf().apply { this[lastIndex] = 0 }))
        assertFalse(p.matchesNonce(ByteArray(0), ByteArray(0)))
    }

    @Test fun metricsRequireExactNonNegativeScalarSchema() {
        val p = QuickJsProbeProtocol
        assertTrue(p.validMetrics(longArrayOf(1, 2, 3, 4, 5, 6, 7)))
        assertFalse(p.validMetrics(null))
        assertFalse(p.validMetrics(LongArray(6)))
        assertFalse(p.validMetrics(LongArray(8)))
        assertFalse(p.validMetrics(longArrayOf(1, 2, -1, 4, 5, 6, 7)))
    }

    @Test fun watchdogTimingAcceptsOnlyTheInclusiveWindow() {
        val p = QuickJsProbeProtocol
        val armedAt = 100_000L
        val earliest = armedAt + p.WATCHDOG_MS - 2_000L
        val latest = armedAt + p.WATCHDOG_MS + 3_000L
        assertFalse(p.watchdogDeathInWindow(armedAt, earliest - 1))
        assertTrue(p.watchdogDeathInWindow(armedAt, earliest))
        assertTrue(p.watchdogDeathInWindow(armedAt, latest))
        assertFalse(p.watchdogDeathInWindow(armedAt, latest + 1))
        assertFalse(p.watchdogDeathInWindow(-1L, 8_000L))
        assertFalse(p.watchdogDeathInWindow(armedAt, Long.MAX_VALUE))
        assertFalse(p.watchdogDeathInWindow(Long.MAX_VALUE, Long.MIN_VALUE))
    }

    @Test fun allPartialDiagnosticMasksAreRejected() {
        val p = QuickJsProbeProtocol
        for (flags in 0..p.EXPECTED) {
            if (flags == p.EXPECTED) {
                assertTrue(p.validReply(p.RESPONSE, flags, 99001, 10100))
            } else {
                assertFalse(p.validReply(p.RESPONSE, flags, 99001, 10100))
            }
            assertFalse(p.validReply(p.RESPONSE, flags, 10100, 10100))
        }
        assertFalse(p.validReply(p.RESPONSE, -1, 99001, 10100))
        assertFalse(p.validReply(p.RESPONSE, p.EXPECTED, 0, 10100))
    }

    @Test fun everyRequiredIpcFieldAndNonceByteMatters() {
        val p = QuickJsProbeProtocol
        val request = setOf(p.CANARY_NAME, p.DIRECTORY_ID, p.NONCE)
        val reply = setOf(p.ISOLATION_STATUS, p.NONCE)
        for (key in request) {
            assertFalse(p.validRequestKeys(request - key))
        }
        for (key in reply) {
            assertFalse(p.validReplyKeys(reply - key))
            assertFalse(p.validReplyKeys((reply + p.METRICS) - key))
        }
        val nonce = ByteArray(p.NONCE_BYTES) { it.toByte() }
        for (i in nonce.indices) {
            val changed = nonce.copyOf()
            changed[i] = (changed[i].toInt() xor 1).toByte()
            assertFalse(p.matchesNonce(nonce, changed))
        }
        assertFalse(p.matchesNonce(nonce, nonce.copyOf(p.NONCE_BYTES + 1)))
    }

    @Test fun closedRequestHeaderRejectsUnusedArguments() {
        val p = QuickJsProbeProtocol
        for (type in listOf(p.REQUEST, p.WATCHDOG_REQUEST)) {
            assertTrue(p.validRequestHeader(type, 0, 0))
            for (value in listOf(-1, 1, Int.MIN_VALUE, Int.MAX_VALUE)) {
                assertFalse(p.validRequestHeader(type, value, 0))
                assertFalse(p.validRequestHeader(type, 0, value))
            }
        }
        assertFalse(p.validRequestHeader(p.RESPONSE, 0, 0))
        assertFalse(p.validRequestHeader(p.WATCHDOG_ARMED, 0, 0))
    }

    @Test fun successfulDiagnosticRequiresAllContractConditionsTogether() {
        val p = QuickJsProbeProtocol
        val fields = setOf(p.ISOLATION_STATUS, p.NONCE, p.METRICS, p.LOCAL_RECORD)
        val metrics = longArrayOf(1, 2, 3, 4, 5, 6, 7)
        val record = diagnosticRecord().wireBytes()
        fun accepts(
            what: Int = p.RESPONSE, flags: Int = p.EXPECTED,
            sender: Int = 99001, claimed: Int = 99001,
            keys: Set<String> = fields, status: Int = p.HIDDEN,
            values: LongArray? = metrics, localRecord: ByteArray? = record,
        ): Boolean = p.validDiagnosticResult(what, flags, sender, claimed, 10100, keys, status, values, localRecord)
        assertTrue(accepts())
        assertTrue(accepts(status = p.ACCESS_DENIED))
        assertFalse(accepts(what = p.WATCHDOG_ARMED))
        assertFalse(accepts(flags = p.EXPECTED xor p.LOCAL_FIXTURES))
        assertFalse(accepts(sender = 99002))
        assertFalse(accepts(sender = 10100, claimed = 10100))
        assertFalse(accepts(sender = 0, claimed = 0))
        for (field in fields) assertFalse(accepts(keys = fields - field))
        assertFalse(accepts(keys = fields + "extra"))
        assertFalse(accepts(status = p.NOT_CHECKED))
        assertFalse(accepts(status = p.UNEXPECTED_ACCESS))
        assertFalse(accepts(values = null))
        assertFalse(accepts(values = LongArray(8)))
        assertFalse(accepts(localRecord = null))
        assertFalse(accepts(localRecord = record.copyOf(record.size - 1)))
        assertFalse(accepts(localRecord = record.copyOf(record.size + 1)))
        for (index in record.indices) {
            assertFalse(accepts(localRecord = record.copyOf().apply {
                this[index] = (this[index].toInt() xor 1).toByte()
            }))
        }
        for (index in metrics.indices) {
            assertFalse(accepts(values = metrics.copyOf().apply { this[index] = -1 }))
        }
    }

    @Test fun localRecordPreservesExactTypedWireSchema() {
        val record = QuickJsRuntimeProbe.LocalFixtureRecord(6, true, "local-5", "Привет 🌍", "a\u0000b")
        // Fixed expected bytes independently specify the big-endian scalar
        // fields and modified UTF-8 encoding, including surrogate pair and NUL.
        val expected = "000000060100076c6f63616c2d350013d09fd180d0b8d0b2d0b5d18220eda0bcedbc8d000461c08062"
        val actual = record.wireBytes().joinToString("") { "%02x".format(it.toInt() and 255) }
        assertEquals(expected, actual)
        val p = QuickJsProbeProtocol
        val complete = diagnosticRecord()
        assertTrue(p.validLocalRecord(complete.wireBytes()))
        assertFalse(p.validLocalRecord(record.wireBytes()))
        assertFalse(p.validLocalRecord(complete.copy(scalars = record.copy(boolean = false)).wireBytes()))
        assertFalse(p.validLocalRecord(complete.copy(scalars = record.copy(embeddedNul = "ab")).wireBytes()))
        assertFalse(p.validLocalRecord(complete.copy(metadata = complete.metadata.copy(
            valid = complete.metadata.valid.copy(durationMs = 180001),
        )).wireBytes()))
        assertFalse(p.validLocalRecord(complete.copy(metadata = complete.metadata.copy(
            unicode = complete.metadata.unicode.copy(title = "Other"),
        )).wireBytes()))
        for (oldKey in listOf("local_fixture_record_v1", "local_fixture_record_v2")) {
            assertFalse(p.validReplyKeys(setOf(p.ISOLATION_STATUS, p.NONCE, p.METRICS, oldKey)))
        }
        // A genuine v2-shaped record must fail even when all old fields are correct.
        val oldRecord = complete.wireBytes().copyOf(complete.wireBytes().size - 36)
        oldRecord[3] = 2
        assertFalse(p.validLocalRecord(oldRecord))
        assertFalse(p.validLocalRecord(complete.copy(tracks = complete.tracks.copy(
            audio = complete.tracks.audio.copy(codec = QuickJsLocalTrackContract.Codec.VP9),
        )).wireBytes()))
        assertFalse(p.validLocalRecord(complete.copy(tracks = complete.tracks.copy(
            video = complete.tracks.video.copy(fps = 60),
        )).wireBytes()))
    }

    @Test fun prefetchPolicyMustMatchNativeSchedulingAtBoundaries() {
        val mask = 1 shl 29
        for (playing in listOf(false,true)) for (video in listOf(false,true))
            for (pos in listOf(-1L,0L,2999L,3000L,15000L,15001L,59999L,60000L,60001L))
                for (duration in listOf(-1L,0L,60000L,180000L))
                    for (ahead in listOf(0L,1L,11999L,12000L,60000L)) {
                        assertTrue(QuickJsPrefetchPolicy.compare(mask,playing,video,pos,duration,ahead).matches)
                    }
        assertFalse(QuickJsPrefetchPolicy.compare(0,true,false,4000,30000,15000).matches)
        assertFalse(QuickJsProbeProtocol.validLocalRecord(diagnosticRecord().copy(prefetchPolicy = "0").wireBytes()))
    }

    @Test fun versionedMediaWireRecordHasExactFieldOrderAndNoTrailingData() {
        val record = diagnosticRecord()
        java.io.DataInputStream(java.io.ByteArrayInputStream(record.wireBytes())).use { input ->
            assertEquals(4, input.readInt())
            assertEquals(6, input.readInt())
            assertTrue(input.readBoolean())
            assertEquals("local-5", input.readUTF())
            assertEquals("Привет 🌍", input.readUTF())
            assertEquals("a\u0000b", input.readUTF())
            assertEquals("Local track", input.readUTF())
            assertEquals("Local artist", input.readUTF())
            assertEquals(180000, input.readInt())
            assertEquals("Музыка 🌍", input.readUTF())
            assertEquals("Исполнитель", input.readUTF())
            assertEquals(1, input.readInt())
            for (expected in listOf(1, 128000, 48000, 2, 2, 2000000, 1280, 720, 30)) {
                assertEquals(expected, input.readInt())
            }
            assertEquals("536870912,3000,12000,45000,30000", input.readUTF())
            assertEquals(-1, input.read())
        }
    }

    @Test fun concurrentDiagnosticsRejectWhileOccupiedAndRecoverAfterCancellation() = runBlocking {
        withTimeout(10_000L) {
            val gate = QuickJsDiagnosticAdmission()
            val entered = CompletableDeferred<Unit>()
            val hold = CompletableDeferred<Unit>()
            val owner = async(Dispatchers.Default) {
                gate.tryRun {
                    entered.complete(Unit)
                    hold.await()
                }
            }
            try {
                entered.await()
                val contenders = List(16) {
                    async(Dispatchers.Default) {
                        gate.tryRun { error("Concurrent diagnostic was admitted") }
                    }
                }
                assertTrue(contenders.awaitAll().all { !it })
            } finally {
                owner.cancelAndJoin()
            }
            var enteredAgain = false
            assertTrue(gate.tryRun { enteredAgain = true })
            assertTrue(enteredAgain)
        }
    }

    @Test fun everyBindAttemptReleasesExactlyOnce() = runBlocking {
        for (bindResult in listOf(true, false, null)) {
            var attempts = 0
            var releases = 0
            val result = withQuickJsDiagnosticBinding(
                bind = {
                    attempts++
                    bindResult ?: throw SecurityException("local bind rejection")
                },
                release = { releases++ },
                onReleaseFailure = { error("Unexpected cleanup failure") },
            ) { bound -> bound }
            assertEquals(bindResult == true, result)
            assertEquals(1, attempts)
            assertEquals(1, releases)
        }
    }

    @Test fun bindingReleaseRunsOnCancellationAndOperationFailure() = runBlocking {
        withTimeout(10_000L) {
            var releases = 0
            val entered = CompletableDeferred<Unit>()
            val pending = CompletableDeferred<Unit>()
            val caller = launch {
                withQuickJsDiagnosticBinding(
                    bind = { true },
                    release = { releases++ },
                    onReleaseFailure = { error("Unexpected cleanup failure") },
                ) {
                    entered.complete(Unit)
                    pending.await()
                }
            }
            entered.await()
            caller.cancelAndJoin()
            assertTrue(caller.isCancelled)
            assertEquals(1, releases)
            val failure = IllegalStateException("local operation failure")
            var observed = false
            try {
                withQuickJsDiagnosticBinding(
                    bind = { true },
                    release = { releases++ },
                    onReleaseFailure = { error("Unexpected cleanup failure") },
                ) { throw failure }
            } catch (error: IllegalStateException) {
                assertTrue(error === failure)
                observed = true
            }
            assertTrue(observed)
            assertEquals(2, releases)
        }
    }

    @Test fun cleanupErrorIsReportedWithoutReplacingCancellation() = runBlocking {
        val failure = IllegalStateException("local cleanup failure")
        var reported = 0
        var cancelled = false
        try {
            withQuickJsDiagnosticBinding(
                bind = { true },
                release = { throw failure },
                onReleaseFailure = {
                    assertTrue(it === failure)
                    reported++
                },
            ) { throw CancellationException("local cancellation") }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertEquals(1, reported)
    }

    @Test fun diagnosticAdmissionReleasesAfterFailure() = runBlocking {
        val gate = QuickJsDiagnosticAdmission()
        val failure = IllegalStateException("local diagnostic failure")
        var observed = false
        try {
            gate.tryRun { throw failure }
        } catch (error: IllegalStateException) {
            assertTrue(error === failure)
            observed = true
        }
        assertTrue(observed)
        assertTrue(gate.tryRun { })
    }

    @Test fun qualificationRequiresDeathRecoveryAndTwelveMoreSessions() = runBlocking {
        val probe = QuickJsIsolatedProbe
        val p = QuickJsProbeProtocol
        val calls = mutableListOf<Boolean>()
        val steps = mutableListOf<Int>()
        val verdict = probe.runCandidateSteps({ true }, {}, { watchdog ->
            calls += watchdog
            if (watchdog) QuickJsIsolatedProbe.Result(true,isolationStatus=p.ACCESS_DENIED)
            else QuickJsIsolatedProbe.Result(true,p.EXPECTED,LongArray(7),p.ACCESS_DENIED)
        }, { steps += it })
        assertEquals("PASS", verdict)
        assertEquals((1..15).toList(), steps)
        assertEquals(listOf(1), calls.indices.filter { calls[it] })
    }

    @Test fun qualificationStopsBeforePublishingFailureOrOverheating() = runBlocking {
        val probe = QuickJsIsolatedProbe
        val p = QuickJsProbeProtocol
        var completed = 0
        val ok = QuickJsIsolatedProbe.Result(true,p.EXPECTED,LongArray(7),p.HIDDEN)
        val result = probe.runCandidateSteps({ true }, {}, { watchdog ->
            if (watchdog) QuickJsIsolatedProbe.Result(false,failure=QuickJsIsolatedProbe.Failure.WATCHDOG_NOT_CONFIRMED)
            else ok
        }, { completed = it })
        assertEquals(1,completed)
        assertEquals("WATCHDOG_NOT_CONFIRMED",result)
        assertEquals("THERMAL_STOP",probe.runCandidateSteps({ false }, {}, { error("unexpected") }, {}))
        assertEquals("INCOMPLETE_GATE",probe.runCandidateSteps({ true }, {}, { ok.copy(metrics=null) }, {}))
    }
}
