/*
 * Velune - by Nikhil
 * Licensed Under GPL-3.0
 */

package com.nikhil.yt.utils

import com.nikhil.yt.db.MusicDatabase
import com.nikhil.yt.discovery.CapsuleFlowModel
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.nikhil.yt.db.entities.Song
import com.nikhil.yt.db.entities.SongSkipEntity
import com.nikhil.yt.innertube.YouTube
import com.nikhil.yt.innertube.models.WatchEndpoint
import com.nikhil.yt.innertube.models.filterExplicit
import com.nikhil.yt.innertube.models.SongItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.LocalTime
import kotlin.math.ln
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Capsule taste recommendation engine.
 *
 * A recommendation seed must be supported by real listening behaviour. Following an artist or
 * touching a song once is not enough. Repeated listening and completion-equivalent play time raise
 * confidence; skips reduce it. When there is not enough evidence, Home deliberately shows no
 * personalised shelf instead of fabricating one.
 */
@Singleton
class ForYouSuggestionEngine @Inject constructor(
    private val database: MusicDatabase
) {

    companion object {
        const val MAX_SUGGESTIONS = 24
        private const val MAX_SEED_SONGS = 5
        private const val MIN_SEED_SONGS = 2
        private const val MIN_UNIQUE_LISTENED_SONGS = 8
        private const val MIN_SEED_ARTISTS = 2
        private const val MIN_WINDOW_PLAY_TIME_MS = 20L * 60L * 1000L
        private const val MIN_EQUIVALENT_PLAYS = 1.5
        private val MORNING = 6..11
        private val AFTERNOON = 12..17
        private val EVENING = 18..21
        private val NIGHT = 22..23
    }

    /**
     * Get current time of day category
     */
    private fun getTimeOfDay(): String {
        val hour = LocalTime.now().hour
        return when (hour) {
            in MORNING -> "morning"
            in AFTERNOON -> "afternoon"
            in EVENING -> "evening"
            else -> "night"
        }
    }

    private fun hasEnoughListeningEvidence(
        song: Song,
        playCount: Int,
        windowPlayTimeMs: Long,
    ): Boolean {
        val durationMs =
            (song.song.duration.takeIf { it > 0 } ?: 180)
                .coerceAtLeast(30) * 1_000.0
        val equivalentPlays = windowPlayTimeMs.coerceAtLeast(0L) / durationMs

        return (playCount >= 2 && equivalentPlays >= MIN_EQUIVALENT_PLAYS) ||
            equivalentPlays >= 2.0 ||
            playCount >= 4
    }

    private fun scoreSong(
        song: Song,
        windowPlayTimeMs: Long,
        playCount: Int,
        skipMap: Map<String, SongSkipEntity>,
        likedIds: Set<String>,
        likeWeight: Double,
        recentIds: Set<String>,
        timeOfDay: String,
    ): Float {
        val base =
            RecommendationScore.calculate(
                totalPlayTimeMs = windowPlayTimeMs,
                durationSeconds = song.song.duration,
                skipCount = skipMap[song.id]?.takeIf { System.currentTimeMillis() - it.lastSkippedAt in 0L..(90L * 86_400_000L) }?.skipCount ?: 0,
                liked = false,
                recent = song.id in recentIds,
                timeOfDay = timeOfDay,
            )
        // Repeat count is a separate signal from raw play time: deliberately replaying a track
        // should matter more than leaving one very long track running once.
        val repeatBonus = (ln(1.0 + playCount.coerceAtLeast(0)) * 0.9).toFloat()
        // Rare likes are explicit evidence. The absence of a like costs nothing.
        val explicitBonus = if (song.id in likedIds) likeWeight.toFloat() * 1.5f else 0f
        return base + repeatBonus + explicitBonus
    }

    /**
     * Build one high-confidence taste shelf. Sources are intentionally limited to listening
     * behaviour; subscriptions and a single accidental play are not seeds.
     */
    suspend fun getSuggestions(
        hideExplicit: Boolean = false,
    ): List<SongItem> {
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 30
        val timeOfDay = getTimeOfDay()

        val allSongs = database.mostPlayedSongs(fromTimeStamp, limit = 100).first()
        val statsById =
            database.mostPlayedSongsStats(fromTimeStamp, limit = 100)
                .first()
                .associateBy { it.id }
        val likedSongs = database.likedSongsByPlayTimeAsc().first()
        val likedIds = likedSongs.map { it.id }.toSet()
        val skipMap = database.getAllSkips().first().associateBy { it.songId }
        val events = database.flowTrainingEvents(CapsuleFlowModel.MAX_OBSERVATIONS)
        val recentIds = events.take(24).map { it.song.id }.toSet()
        val now = LocalDateTime.now()

        // Two recent songs cannot represent a person's taste. Wait for meaningful,
        // varied listening history instead of pretending to have recommendations.
        if (allSongs.distinctBy { it.id }.size < MIN_UNIQUE_LISTENED_SONGS) return emptyList()
        val listenedMs = statsById.values.sumOf { (it.timeListened ?: 0L).coerceAtLeast(0L) }
        if (listenedMs < MIN_WINDOW_PLAY_TIME_MS) return emptyList()

        val model = withContext(Dispatchers.Default) {
            CapsuleFlowModel.train(events.map { event ->
                CapsuleFlowModel.Observation(event.song.id, event.song.artists.map { it.name },
                    event.song.song.duration, event.event.playTime, event.event.timestamp)
            }, now, likedSongs.sortedByDescending { it.song.likedDate }.map {
                CapsuleFlowModel.Like(it.id, it.artists.map { artist -> artist.name })
            })
        }
        val heardIds = (allSongs.map { it.id } + events.map { it.song.id } + likedIds).toHashSet()
        val seedSongs =
            (allSongs + likedSongs.takeLast(100)).distinctBy { it.id }
                .filter { !it.song.isLocal && (!hideExplicit || !it.song.explicit) }
                .mapNotNull { song ->
                    val stats = statsById[song.id]
                    val windowPlayTime = stats?.timeListened ?: 0L
                    val playCount = stats?.songCountListened ?: 0
                    if (song.id !in likedIds && !hasEnoughListeningEvidence(song, playCount, windowPlayTime)) {
                        return@mapNotNull null
                    }
                    song to scoreSong(
                        song = song,
                        windowPlayTimeMs = windowPlayTime,
                        playCount = playCount,
                        skipMap = skipMap,
                        likedIds = likedIds,
                        likeWeight = model.likeWeight,
                        recentIds = recentIds,
                        timeOfDay = timeOfDay,
                    ) * (0.7f + 0.6f * model.seedAffinity(song.id, song.artists.map { it.name }, now.hour).toFloat())
                }
                .filter { (_, score) -> score > 0f }
                .sortedByDescending { (_, score) -> score }
                .map { (song, _) -> song }
                .distinctBy { it.artists.firstOrNull()?.name?.trim()?.lowercase() ?: it.id }
                .take(MAX_SEED_SONGS)

        if (seedSongs.size < MIN_SEED_SONGS) return emptyList()
        val seedArtistCount =
            seedSongs.flatMap { song -> song.artists.map { it.name.trim().lowercase() } }
                .filter { it.isNotBlank() }
                .distinct()
                .size
        if (seedArtistCount < MIN_SEED_ARTISTS) return emptyList()

        val seedIds = seedSongs.mapTo(mutableSetOf()) { it.id }
        val relatedBuckets = mutableListOf<List<SongItem>>()

        for (seed in seedSongs) {
            currentCoroutineContext().ensureActive()
            try {
                val endpoint =
                    YouTube.next(WatchEndpoint(videoId = seed.id))
                        .getOrNull()
                        ?.relatedEndpoint
                        ?: continue
                val related = YouTube.related(endpoint).getOrNull() ?: continue
                val bucket =
                    related.songs
                        .filterExplicit(hideExplicit)
                        .filter { candidate ->
                            !candidate.unavailable && !candidate.isOriginalVideo &&
                                candidate.id !in heardIds &&
                                candidate.id !in recentIds &&
                                candidate.title.isNotBlank() &&
                                (candidate.duration == null || candidate.duration in 35..900) &&
                                // Repeated skipping is explicit negative feedback.
                                (skipMap[candidate.id]?.let { skip ->
                                    skip.skipCount >= 2 &&
                                        System.currentTimeMillis() - skip.lastSkippedAt <
                                            90L * 86_400_000L
                                } != true)
                        }
                        .distinctBy { it.id }
                        .take(14)
                val seedAffinity = model.seedAffinity(seed.id, seed.artists.map { it.name }, now.hour)
                val ranked = bucket.withIndex().sortedByDescending { (rank, song) ->
                    model.candidateScore(song.artists.map { it.name }, seedAffinity, rank, now.hour, song.duration)
                }.map { it.value }
                if (ranked.isNotEmpty()) relatedBuckets += ranked
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                reportRecoverableException("TasteRecommendations", "load related songs", error)
            }
        }

        if (relatedBuckets.size < MIN_SEED_ARTISTS) return emptyList()

        // Interleave sources so one favourite track cannot dominate the whole shelf.
        val suggestions = mutableListOf<SongItem>()
        val seenIds = heardIds.toMutableSet()
        val artistCounts = mutableMapOf<String, Int>()
        val longestBucket = relatedBuckets.maxOfOrNull { it.size } ?: 0
        for (index in 0 until longestBucket) {
            for (bucket in relatedBuckets) {
                val item = bucket.getOrNull(index) ?: continue
                if (item.id in seenIds) continue
                val artist = item.artists.firstOrNull()?.name?.trim()?.lowercase()
                    ?.takeIf { it.isNotBlank() } ?: item.id
                if ((artistCounts[artist] ?: 0) >= 3) continue
                seenIds += item.id
                artistCounts[artist] = (artistCounts[artist] ?: 0) + 1
                suggestions += item
                if (suggestions.size >= MAX_SUGGESTIONS) return suggestions
            }
        }

        return suggestions
    }

    /**
     * Record a skip for a song
     */
    suspend fun recordSkip(songId: String) {
        val existing = database.getSkip(songId)
        if (existing != null) {
            database.upsertSkip(
                existing.copy(
                    skipCount = existing.skipCount + 1,
                    lastSkippedAt = System.currentTimeMillis()
                )
            )
        } else {
            database.upsertSkip(SongSkipEntity(songId = songId, skipCount = 1))
        }
    }
}
