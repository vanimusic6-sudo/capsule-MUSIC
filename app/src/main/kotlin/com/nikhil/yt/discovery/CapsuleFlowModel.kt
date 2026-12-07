/* Capsule MUSIC — local preference model. GPL-3.0. */
package com.nikhil.yt.discovery

import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln

/**
 * Recency-weighted beta posterior over listening completion. Fractional
 * observations update a prior without requiring a shared training corpus.
 * This is a local ranking baseline, not a trained audio embedding or a bandit.
 * History excludes short plays below the user's threshold: missing events
 * must never be manufactured into negative feedback.
 */
internal class CapsuleFlowModel private constructor(
    private val artists: Map<String, Evidence>,
    private val tracks: Map<String, Evidence>,
    private val contexts: Map<Pair<String, Int>, Evidence>,
    private val lengths: Map<Int, Evidence>,
    private val sessionArtists: Map<String, Evidence>,
    private val sessionLengths: Map<Int, Evidence>,
    val sessionMinutes: Long,
    val likeWeight: Double,
) {
    internal data class Observation(
        val trackId: String,
        val artists: List<String>,
        val durationSeconds: Int,
        val listenedMs: Long,
        val timestamp: LocalDateTime,
    )

    internal data class Like(val trackId: String, val artists: List<String>)

    private class Evidence {
        var positive = 0.0
        var negative = 0.0
        fun observe(reward: Double, weight: Double) {
            positive += reward * weight
            negative += (1.0 - reward) * weight
        }
        // Neutral prior keeps a single accidental observation from dominating.
        val mean: Double get() = (2.0 + positive) / (4.0 + positive + negative)
        val confidence: Double get() = (positive + negative) / (4.0 + positive + negative)
    }

    private fun affinity(names: List<String>, hour: Int): Double {
        val keys = names.map(::key).filter { it.isNotBlank() }.distinct()
        if (keys.isEmpty()) return 0.5
        return keys.map { name ->
            val overall = artists[name]?.mean ?: 0.5
            val contextual = contexts[name to period(hour)]
            val mix = 0.35 * (contextual?.confidence ?: 0.0)
            val stable = overall * (1.0 - mix) + (contextual?.mean ?: 0.5) * mix
            val current = sessionArtists[name]
            val sessionMix = 0.38 * (current?.confidence ?: 0.0)
            stable * (1.0 - sessionMix) + (current?.mean ?: 0.5) * sessionMix
        }.average()
    }

    fun seedAffinity(id: String, names: List<String>, hour: Int): Double {
        val artist = affinity(names, hour)
        val track = tracks[id] ?: return artist
        val mix = 0.65 * track.confidence
        return artist * (1.0 - mix) + track.mean * mix
    }

    fun durationAffinity(seconds: Int?): Double {
        val bucket = seconds?.takeIf { it > 0 }?.let(::lengthBucket) ?: return 0.5
        val global = lengths[bucket]?.mean ?: 0.5
        val current = sessionLengths[bucket]
        val mix = 0.35 * (current?.confidence ?: 0.0)
        return global * (1.0 - mix) + (current?.mean ?: 0.5) * mix
    }

    fun candidateScore(names: List<String>, seedAffinity: Double, providerRank: Int, hour: Int, durationSeconds: Int? = null): Double {
        // Candidate source remains the dominant signal until audio features are
        // available. Unknown artists have a neutral prior, not a rejection.
        val prior = 1.0 / (1.0 + providerRank.coerceAtLeast(0) * 0.12)
        return 0.40 * prior + 0.27 * seedAffinity.coerceIn(0.0, 1.0) +
            0.25 * affinity(names, hour) + 0.08 * durationAffinity(durationSeconds)
    }

    companion object {
        const val MAX_OBSERVATIONS = 512
        private fun key(value: String) = value.trim().lowercase(Locale.ROOT)
        private fun period(hour: Int) = hour.coerceIn(0, 23) / 6

        private fun lengthBucket(seconds: Int): Int = when {
            seconds < 120 -> 0
            seconds < 240 -> 1
            seconds < 420 -> 2
            else -> 3
        }

        // Estimate the rarity of explicit positive feedback. Unliked songs
        // are not negative observations. Clamp the weight to avoid overfitting.
        internal fun rareLikeWeight(likes: Int, heard: Int): Double {
            val ratio = (likes.coerceAtLeast(0) + 1.0) / (maxOf(heard, likes, 1) + 2.0)
            return (2.0 + ln(1.0 / ratio)).coerceIn(2.0, 6.0)
        }

        fun train(observations: List<Observation>, now: LocalDateTime, likes: List<Like> = emptyList()): CapsuleFlowModel {
            val artists = mutableMapOf<String, Evidence>()
            val tracks = mutableMapOf<String, Evidence>()
            val contexts = mutableMapOf<Pair<String, Int>, Evidence>()
            val lengths = mutableMapOf<Int, Evidence>()
            val sessionArtists = mutableMapOf<String, Evidence>()
            val sessionLengths = mutableMapOf<Int, Evidence>()
            val recent = observations.asSequence()
                .filter { it.trackId.isNotBlank() && it.durationSeconds > 0 && it.listenedMs > 0 && !it.timestamp.isAfter(now) }
                .filter { ChronoUnit.HOURS.between(it.timestamp, now) <= 90L * 24 }
                .sortedByDescending { it.timestamp }.take(MAX_OBSERVATIONS).toList()

            // History timestamps are playback-end times. Approximate session
            // boundaries from the next track's listening time, not its length.
            val session = mutableListOf<Observation>()
            var nextStart = now
            for (event in recent) {
                val gap = ChronoUnit.MINUTES.between(event.timestamp, nextStart)
                if (gap >= 25) break
                session += event
                nextStart = event.timestamp.minusSeconds((event.listenedMs / 1000).coerceIn(1L, 3600L))
            }
            val sessionMinutes = if (session.isEmpty()) 0L else
                ChronoUnit.MINUTES.between(nextStart, session.first().timestamp).coerceAtLeast(0L)
            val sessionSet = session.toHashSet()
            recent.forEach { observation ->
                    val ageHours = ChronoUnit.HOURS.between(observation.timestamp, now).coerceAtLeast(0)
                    if (ageHours > 90L * 24) return@forEach
                    val weight = exp(-ln(2.0) * ageHours / (21.0 * 24.0))
                    val reward = (observation.listenedMs / (observation.durationSeconds * 1000.0)).coerceIn(0.0, 1.0)
                    tracks.getOrPut(observation.trackId) { Evidence() }.observe(reward, weight)
                    lengths.getOrPut(lengthBucket(observation.durationSeconds)) { Evidence() }.observe(reward, weight)
                    val inSession = observation in sessionSet
                    if (inSession) sessionLengths.getOrPut(lengthBucket(observation.durationSeconds)) { Evidence() }.observe(reward, 1.0)
                    val names = observation.artists.map(::key).filter { it.isNotBlank() }.distinct()
                    for (name in names) {
                        val share = weight / names.size
                        artists.getOrPut(name) { Evidence() }.observe(reward, share)
                        contexts.getOrPut(name to period(observation.timestamp.hour)) { Evidence() }.observe(reward, share)
                        if (inSession) sessionArtists.getOrPut(name) { Evidence() }.observe(reward, 1.0 / names.size)
                    }
                }
            val uniqueLikes = likes.filter { it.trackId.isNotBlank() }.distinctBy { it.trackId }
            val likeWeight = rareLikeWeight(uniqueLikes.size, (recent.map { it.trackId } + uniqueLikes.map { it.trackId }).distinct().size)
            // Each active like contributes once, never on every replay.
            for (like in uniqueLikes.take(256)) {
                tracks.getOrPut(like.trackId) { Evidence() }.observe(1.0, likeWeight)
                val names = like.artists.map(::key).filter { it.isNotBlank() }.distinct()
                for (name in names) artists.getOrPut(name) { Evidence() }.observe(1.0, likeWeight * 0.5 / names.size)
            }
            return CapsuleFlowModel(artists, tracks, contexts, lengths, sessionArtists, sessionLengths, sessionMinutes, likeWeight)
        }
    }
}
