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
) {
    internal data class Observation(
        val trackId: String,
        val artists: List<String>,
        val durationSeconds: Int,
        val listenedMs: Long,
        val timestamp: LocalDateTime,
    )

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
            overall * (1.0 - mix) + (contextual?.mean ?: 0.5) * mix
        }.average()
    }

    fun seedAffinity(id: String, names: List<String>, hour: Int): Double {
        val artist = affinity(names, hour)
        val track = tracks[id] ?: return artist
        val mix = 0.65 * track.confidence
        return artist * (1.0 - mix) + track.mean * mix
    }

    fun candidateScore(names: List<String>, seedAffinity: Double, providerRank: Int, hour: Int): Double {
        // Candidate source remains the dominant signal until audio features are
        // available. Unknown artists have a neutral prior, not a rejection.
        val prior = 1.0 / (1.0 + providerRank.coerceAtLeast(0) * 0.12)
        return 0.45 * prior + 0.30 * seedAffinity.coerceIn(0.0, 1.0) +
            0.25 * affinity(names, hour)
    }

    companion object {
        const val MAX_OBSERVATIONS = 512
        private fun key(value: String) = value.trim().lowercase(Locale.ROOT)
        private fun period(hour: Int) = hour.coerceIn(0, 23) / 6

        fun train(observations: List<Observation>, now: LocalDateTime): CapsuleFlowModel {
            val artists = mutableMapOf<String, Evidence>()
            val tracks = mutableMapOf<String, Evidence>()
            val contexts = mutableMapOf<Pair<String, Int>, Evidence>()
            observations.asSequence()
                .filter { it.trackId.isNotBlank() && it.durationSeconds > 0 && it.listenedMs > 0 && !it.timestamp.isAfter(now) }
                .sortedByDescending { it.timestamp }.take(MAX_OBSERVATIONS)
                .forEach { observation ->
                    val ageHours = ChronoUnit.HOURS.between(observation.timestamp, now).coerceAtLeast(0)
                    if (ageHours > 90L * 24) return@forEach
                    val weight = exp(-ln(2.0) * ageHours / (21.0 * 24.0))
                    val reward = (observation.listenedMs / (observation.durationSeconds * 1000.0)).coerceIn(0.0, 1.0)
                    tracks.getOrPut(observation.trackId) { Evidence() }.observe(reward, weight)
                    val names = observation.artists.map(::key).filter { it.isNotBlank() }.distinct()
                    for (name in names) {
                        val share = weight / names.size
                        artists.getOrPut(name) { Evidence() }.observe(reward, share)
                        contexts.getOrPut(name to period(observation.timestamp.hour)) { Evidence() }.observe(reward, share)
                    }
                }
            return CapsuleFlowModel(artists, tracks, contexts)
        }
    }
}
