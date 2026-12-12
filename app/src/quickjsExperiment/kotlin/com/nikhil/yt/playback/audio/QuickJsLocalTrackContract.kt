// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Closed, synthetic track-description experiment. No stream URLs, credentials,
 * network requests, external documents or executable caller input.
 * The bounds here describe fixtures, not a production codec capability list.
 */
internal object QuickJsLocalTrackContract {
    enum class Fixture {
        AUDIO, VIDEO, WRONG_TYPE, INVALID_RATE, EXTRA_FIELD, INVALID_DIMENSIONS,
        UNSUPPORTED_CODEC, MALFORMED
    }
    enum class Codec { OPUS, VP9 }
    sealed interface Track {
        data class Audio(val codec: Codec, val bitrate: Int, val sampleRate: Int, val channels: Int) : Track
        data class Video(val codec: Codec, val bitrate: Int, val width: Int, val height: Int, val fps: Int) : Track
    }
    sealed interface Outcome {
        data class Accepted(val track: Track) : Outcome
        enum class Rejected : Outcome { INVALID_TRACK, ENGINE_ERROR, INTERRUPTED }
    }
    sealed interface Batch {
        data class Accepted(val audio: Track.Audio, val video: Track.Video) : Batch
        enum class Rejected : Batch { MISMATCH, INTERRUPTED, ENGINE_ERROR, DEADLINE }
    }

    private const val DEADLINE_MS = 2_000L
    private val audio = Track.Audio(Codec.OPUS, 128000, 48000, 2)
    private val video = Track.Video(Codec.VP9, 2000000, 1280, 720, 30)
    private fun document(fixture: Fixture): String = when (fixture) {
        Fixture.AUDIO -> """{"kind":"audio","codec":"opus","bitrate":128000,"sampleRate":48000,"channels":2}"""
        Fixture.VIDEO -> """{"kind":"video","codec":"vp9","bitrate":2000000,"width":1280,"height":720,"fps":30}"""
        Fixture.WRONG_TYPE -> """{"kind":"audio","codec":"opus","bitrate":"128000","sampleRate":48000,"channels":2}"""
        Fixture.INVALID_RATE -> """{"kind":"audio","codec":"opus","bitrate":128000,"sampleRate":0,"channels":2}"""
        Fixture.EXTRA_FIELD -> """{"kind":"audio","codec":"opus","bitrate":128000,"sampleRate":48000,"channels":2,"width":1}"""
        Fixture.INVALID_DIMENSIONS -> """{"kind":"video","codec":"vp9","bitrate":2000000,"width":0,"height":720,"fps":30}"""
        Fixture.UNSUPPORTED_CODEC -> """{"kind":"video","codec":"unknown","bitrate":2000000,"width":1280,"height":720,"fps":30}"""
        Fixture.MALFORMED -> """{"kind":"""
    }

    // Only the closed catalogue may become a fixed JS expression.
    fun source(fixture: Fixture): String =
        "JSON.stringify(JSON.parse(" + JsonPrimitive(document(fixture)).toString() + "))"

    fun validate(output: String): Track? {
        if (output.length !in 1..1024) return null
        val root = try {
            Json.parseToJsonElement(output) as? JsonObject ?: return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        return validateObject(root)
    }

    private fun validateObject(root: JsonObject): Track? {
        fun text(key: String): String? =
            (root[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
        fun integer(key: String, bounds: IntRange): Int? {
            val value = root[key] as? JsonPrimitive ?: return null
            if (value.isString) return null
            return value.content.toIntOrNull()?.takeIf { it in bounds }
        }
        val bitrate = integer("bitrate", 1..100_000_000) ?: return null
        return when (text("kind")) {
            "audio" -> {
                if (root.keys != setOf("kind", "codec", "bitrate", "sampleRate", "channels") ||
                    text("codec") != "opus") return null
                Track.Audio(Codec.OPUS, bitrate,
                    integer("sampleRate", 8000..192000) ?: return null,
                    integer("channels", 1..8) ?: return null)
            }
            "video" -> {
                if (root.keys != setOf("kind", "codec", "bitrate", "width", "height", "fps") ||
                    text("codec") != "vp9") return null
                Track.Video(Codec.VP9, bitrate,
                    integer("width", 1..8192) ?: return null,
                    integer("height", 1..8192) ?: return null,
                    integer("fps", 1..240) ?: return null)
            }
            else -> null
        }
    }

    fun reference(fixture: Fixture): Outcome {
        val root = try {
            Json.parseToJsonElement(document(fixture)) as? JsonObject
        } catch (_: IllegalArgumentException) {
            return Outcome.Rejected.ENGINE_ERROR
        }
        return root?.let(::validateObject)?.let { Outcome.Accepted(it) } ?: Outcome.Rejected.INVALID_TRACK
    }

    fun expected(fixture: Fixture): Outcome = when (fixture) {
        Fixture.AUDIO -> Outcome.Accepted(audio)
        Fixture.VIDEO -> Outcome.Accepted(video)
        Fixture.MALFORMED -> Outcome.Rejected.ENGINE_ERROR
        else -> Outcome.Rejected.INVALID_TRACK
    }

    suspend fun collect(
        deadlineMs: Long = DEADLINE_MS,
        evaluate: suspend (Fixture) -> Outcome,
    ): Batch {
        require(deadlineMs in 1L..DEADLINE_MS)
        currentCoroutineContext().ensureActive()
        val result = withTimeoutOrNull(deadlineMs) {
            var acceptedAudio: Track.Audio? = null
            var acceptedVideo: Track.Video? = null
            for (fixture in Fixture.entries) {
                currentCoroutineContext().ensureActive()
                val expected = expected(fixture)
                if (reference(fixture) != expected) return@withTimeoutOrNull Batch.Rejected.MISMATCH
                val actual = evaluate(fixture)
                currentCoroutineContext().ensureActive()
                if (actual != expected) return@withTimeoutOrNull when (actual) {
                    Outcome.Rejected.INTERRUPTED -> Batch.Rejected.INTERRUPTED
                    Outcome.Rejected.ENGINE_ERROR -> Batch.Rejected.ENGINE_ERROR
                    else -> Batch.Rejected.MISMATCH
                }
                if (actual is Outcome.Accepted) {
                    when (val track = actual.track) {
                        is Track.Audio -> acceptedAudio = track
                        is Track.Video -> acceptedVideo = track
                    }
                }
            }
            val recovery = evaluate(Fixture.AUDIO)
            currentCoroutineContext().ensureActive()
            if (recovery != expected(Fixture.AUDIO)) return@withTimeoutOrNull when (recovery) {
                Outcome.Rejected.INTERRUPTED -> Batch.Rejected.INTERRUPTED
                Outcome.Rejected.ENGINE_ERROR -> Batch.Rejected.ENGINE_ERROR
                else -> Batch.Rejected.MISMATCH
            }
            Batch.Accepted(
                acceptedAudio ?: return@withTimeoutOrNull Batch.Rejected.MISMATCH,
                acceptedVideo ?: return@withTimeoutOrNull Batch.Rejected.MISMATCH,
            )
        }
        currentCoroutineContext().ensureActive()
        return result ?: Batch.Rejected.DEADLINE
    }
}
