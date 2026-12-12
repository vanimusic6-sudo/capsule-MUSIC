// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import com.nikhil.yt.playback.audio.QuickJsRuntimeProbe.MetadataFixture
import com.nikhil.yt.playback.audio.QuickJsRuntimeProbe.MetadataOutcome
import com.nikhil.yt.playback.audio.QuickJsRuntimeProbe.LocalMetadata
import com.nikhil.yt.playback.audio.QuickJsRuntimeProbe.MetadataFixtureRecord

/** Closed synthetic metadata batch, used only inside the experimental worker. */
internal object QuickJsLocalMetadataContract {
    private const val BATCH_DEADLINE_MS = 4_000L

    sealed interface Outcome {
        data class Accepted(val record: MetadataFixtureRecord) : Outcome
        enum class Rejected : Outcome {
            INTERRUPTED, ENGINE_ERROR, INVALID_RESULT, DEADLINE, REFERENCE_MISMATCH
        }
    }

    private fun expected(fixture: MetadataFixture): MetadataOutcome = when (fixture) {
        MetadataFixture.VALID -> MetadataOutcome.Accepted(LocalMetadata("Local track", "Local artist", 180000))
        MetadataFixture.UNICODE -> MetadataOutcome.Accepted(LocalMetadata("Музыка 🌍", "Исполнитель", 1))
        MetadataFixture.MALFORMED_JSON -> MetadataOutcome.Rejected.ENGINE_ERROR
        MetadataFixture.MISSING_FIELD, MetadataFixture.EXTRA_FIELD,
        MetadataFixture.WRONG_TYPE, MetadataFixture.INVALID_DURATION,
        MetadataFixture.EMPTY_TITLE, MetadataFixture.CONTROL_CHARACTER,
        MetadataFixture.NON_OBJECT, MetadataFixture.NULL_FIELD,
        MetadataFixture.FRACTIONAL_DURATION, MetadataFixture.OVERSIZE_TITLE,
        MetadataFixture.NESTED_FIELD ->
            MetadataOutcome.Rejected.INVALID_METADATA
    }

    internal fun referenceMatches(fixture: MetadataFixture, actual: MetadataOutcome): Boolean =
        actual == expected(fixture)

    private fun rejection(actual: MetadataOutcome): Outcome.Rejected = when (actual) {
        MetadataOutcome.Rejected.INTERRUPTED -> Outcome.Rejected.INTERRUPTED
        MetadataOutcome.Rejected.ENGINE_ERROR -> Outcome.Rejected.ENGINE_ERROR
        else -> Outcome.Rejected.INVALID_RESULT
    }

    // All operations use closed fixture IDs. A shorter budget is useful for
    // tests; the independent Android process watchdog is still mandatory.
    suspend fun collect(
        deadlineMs: Long = BATCH_DEADLINE_MS,
        evaluate: suspend (MetadataFixture) -> MetadataOutcome,
    ): Outcome {
        require(deadlineMs in 1L..BATCH_DEADLINE_MS)
        currentCoroutineContext().ensureActive()
        val result = withTimeoutOrNull(deadlineMs) {
            var valid: LocalMetadata? = null
            var unicode: LocalMetadata? = null
            for (fixture in MetadataFixture.entries) {
                currentCoroutineContext().ensureActive()
                val reference = QuickJsRuntimeProbe.referenceLocalMetadata(fixture)
                if (!referenceMatches(fixture, reference))
                    return@withTimeoutOrNull Outcome.Rejected.REFERENCE_MISMATCH
                val actual = evaluate(fixture)
                currentCoroutineContext().ensureActive()
                if (actual != reference) return@withTimeoutOrNull rejection(actual)
                if (actual is MetadataOutcome.Accepted) {
                    when (fixture) {
                        MetadataFixture.VALID -> valid = actual.metadata
                        MetadataFixture.UNICODE -> unicode = actual.metadata
                        else -> return@withTimeoutOrNull Outcome.Rejected.INVALID_RESULT
                    }
                }
            }
            val recovered = evaluate(MetadataFixture.VALID)
            currentCoroutineContext().ensureActive()
            if (recovered != expected(MetadataFixture.VALID)) return@withTimeoutOrNull rejection(recovered)
            Outcome.Accepted(MetadataFixtureRecord(
                valid ?: return@withTimeoutOrNull Outcome.Rejected.INVALID_RESULT,
                unicode ?: return@withTimeoutOrNull Outcome.Rejected.INVALID_RESULT,
            ))
        }
        currentCoroutineContext().ensureActive()
        return result ?: Outcome.Rejected.DEADLINE
    }
}
