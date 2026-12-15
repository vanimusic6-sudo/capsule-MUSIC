// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Experimental consumer contract for the existing immutable local fixtures.
 * Used by the isolated diagnostic worker; never a remote-script or playback API.
 */
internal object QuickJsLocalIntegrationContract {
    private const val BATCH_DEADLINE_MS = 3_000L

    sealed interface Outcome {
        data class Accepted(
            val integer: Int,
            val boolean: Boolean,
            val template: String,
            val unicode: String,
            val embeddedNul: String,
            val elapsedNs: Long,
        ) : Outcome

        enum class Rejected : Outcome {
            INTERRUPTED, ENGINE_ERROR, INVALID_RESULT, DEADLINE
        }
    }

    // The evaluator accepts only a closed fixture identifier, never source text.
    suspend fun collect(
        deadlineMs: Long = BATCH_DEADLINE_MS,
        evaluate: suspend (QuickJsRuntimeProbe.LocalFixture) -> QuickJsRuntimeProbe.LocalOutcome,
    ): Outcome {
        // Tests can shorten the budget, but cannot extend or disable it.
        require(deadlineMs in 1L..BATCH_DEADLINE_MS)
        currentCoroutineContext().ensureActive()
        val started = System.nanoTime()
        val result = withTimeoutOrNull(deadlineMs) {
            val values = mutableMapOf<QuickJsRuntimeProbe.LocalFixture, QuickJsRuntimeProbe.LocalValue>()
            for (fixture in QuickJsRuntimeProbe.LocalFixture.entries) {
                currentCoroutineContext().ensureActive()
                val outcome = evaluate(fixture)
                currentCoroutineContext().ensureActive()
                when (outcome) {
                    QuickJsRuntimeProbe.LocalOutcome.Failure.INTERRUPTED ->
                        return@withTimeoutOrNull Outcome.Rejected.INTERRUPTED
                    QuickJsRuntimeProbe.LocalOutcome.Failure.ENGINE_ERROR ->
                        return@withTimeoutOrNull Outcome.Rejected.ENGINE_ERROR
                    is QuickJsRuntimeProbe.LocalOutcome.Success -> {
                        if (outcome.value != QuickJsRuntimeProbe.expectedLocalValue(fixture)) {
                            return@withTimeoutOrNull Outcome.Rejected.INVALID_RESULT
                        }
                        values[fixture] = outcome.value
                    }
                }
            }
            // Publish only after all fixture types and exact values have passed.
            currentCoroutineContext().ensureActive()
            Outcome.Accepted(
                integer = (values.getValue(QuickJsRuntimeProbe.LocalFixture.INTEGER) as QuickJsRuntimeProbe.LocalValue.Integer).value,
                boolean = (values.getValue(QuickJsRuntimeProbe.LocalFixture.BOOLEAN) as QuickJsRuntimeProbe.LocalValue.BooleanValue).value,
                template = (values.getValue(QuickJsRuntimeProbe.LocalFixture.TEMPLATE) as QuickJsRuntimeProbe.LocalValue.Text).value,
                unicode = (values.getValue(QuickJsRuntimeProbe.LocalFixture.UNICODE) as QuickJsRuntimeProbe.LocalValue.Text).value,
                embeddedNul = (values.getValue(QuickJsRuntimeProbe.LocalFixture.EMBEDDED_NUL) as QuickJsRuntimeProbe.LocalValue.Text).value,
                elapsedNs = System.nanoTime() - started,
            )
        }
        currentCoroutineContext().ensureActive()
        return result ?: Outcome.Rejected.DEADLINE
    }

}
