package com.nikhil.yt.playback.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickJsProbeProtocolTest {
    @Test fun onlyCompleteIsolatedResultIsAccepted() {
        val p = QuickJsProbeProtocol
        assertTrue(p.validReply(p.RESPONSE, p.EXPECTED, 99001, 10100))
        assertFalse(p.validReply(p.REQUEST, p.EXPECTED, 99001, 10100))
        assertFalse(p.validReply(p.RESPONSE, p.EXPECTED, 10100, 10100))
        assertFalse(p.validReply(p.RESPONSE, p.EXPECTED, -1, 10100))
        for (bit in listOf(p.SYNTAX, p.DEADLINE, p.MEMORY, p.ISOLATED, p.NO_INTERNET, p.DATA_DIR_DENIED, p.BENCHMARK)) {
            assertFalse(p.validReply(p.RESPONSE, p.EXPECTED xor bit, 99001, 10100))
        }
        assertFalse(p.validReply(p.RESPONSE, p.EXPECTED or 128, 99001, 10100))
    }

    @Test fun metricsRequireExactNonNegativeScalarSchema() {
        val p = QuickJsProbeProtocol
        assertTrue(p.validMetrics(longArrayOf(1, 2, 3, 4, 5, 6, 7)))
        assertFalse(p.validMetrics(null))
        assertFalse(p.validMetrics(LongArray(6)))
        assertFalse(p.validMetrics(LongArray(8)))
        assertFalse(p.validMetrics(longArrayOf(1, 2, -1, 4, 5, 6, 7)))
    }
}
