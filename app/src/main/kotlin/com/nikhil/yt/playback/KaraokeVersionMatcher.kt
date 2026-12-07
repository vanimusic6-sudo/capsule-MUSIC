/* Capsule MUSIC — source selection for karaoke, GPL-3.0. */
package com.nikhil.yt.playback

import com.nikhil.yt.innertube.models.SongItem
import com.nikhil.yt.models.MediaMetadata
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

internal const val KARAOKE_SOURCE_PREFIX = "capsule-karaoke:"
internal data class KaraokeVersionState(
    val enabled: Boolean = false,
    val original: MediaMetadata? = null,
    val version: SongItem? = null,
    val loading: Boolean = false,
    val unavailable: Boolean = false,
) {
    val active: Boolean get() = enabled && original != null && version != null
    fun display(metadata: MediaMetadata?): MediaMetadata? {
        val cover = version ?: return metadata
        if (!active || metadata == null || metadata.id != original?.id) return metadata
        return metadata.copy(title = metadata.title + " (Karaoke)",
            artists = listOfNotNull(KaraokeVersionMatcher.creator(cover, original)?.let {
                MediaMetadata.Artist(it.id, it.name)
            }))
    }
}

internal object KaraokeVersionMatcher {
    private val videoId = Regex("[A-Za-z0-9_-]{11}")
    private val channelId = Regex("UC[A-Za-z0-9_-]{22}")
    private val marker = Regex("(?iu)\\b(karaoke|instrumental|караоке|минусовка|минус|backing track|no vocals|without vocals)\\b")
    private val reject = Regex("(?iu)\\b(guide vocals?|with vocals?|vocal cover|acapella|a cappella|acoustic cover|reaction|tutorial|nightcore|sped up|slowed|live|ремикс|реакция|урок|с вокалом)\\b")
    private val tokens = Regex("[\\p{L}\\p{N}]+")
    private val marks = Regex("\\p{M}+")
    private fun words(text: String) = tokens.findAll(Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFKD).replace(marks, "")).map { it.value }.toList()
    private fun containsPhrase(haystack: List<String>, needle: List<String>): Boolean =
        needle.isNotEmpty() && haystack.windowed(needle.size).any { it == needle }

    // Official channel identities, not easily spoofed display names.
    private val preferredChannels = setOf(
        "UCwTRjvjVge51X-ILJ4i22ew", // Sing King
        "UCbqcG1rdt9LMwOJN4PyGTKg", // KaraFun
        "UCWLqO9ztz16a_Ko4YB9PnFQ", // Party Tyme
    )
    private val synthetic = Regex("(?iu)\\b(ai generated|ai karaoke|ai instrumental|ai vocal remov(?:al|er)|vocal remov(?:al|er)|vocals? removed|ai separated|stem separation|demucs|spleeter|uvr|нейросеть|нейросети|удален вокал|удаление вокала)\\b")
    private val alternateArrangement = Regex("(?iu)\\b(piano only|acoustic|orchestral|guitar only|different key|lower key|higher key|male key|female key|remake|remix|8d|mashup)\\b")
    private val cleanMarker = Regex("(?iu)\\b(karaoke version|backing track|instrumental version|original instrumental|official instrumental|без вокала|минусовка)\\b")
    private val instrumentalMarker = Regex("(?iu)\\b(instrumentals?|инструментал(?:ьная|ьный|ьное)?)\\b")
    private val karaokeMarker = Regex("(?iu)\\b(karaoke|караоке|backing track)\\b")
    private val officialInstrumental = Regex("(?iu)\\b(official instrumental|instrumental official|официальная инструментальная версия)\\b")

    // A bare instrumental label is too often a low-quality vocal-removal
    // upload. Top-result placement cannot override this eligibility rule.
    private fun acceptableInstrumental(item: SongItem, original: MediaMetadata): Boolean {
        if (!instrumentalMarker.containsMatchIn(item.title)) return true
        if (karaokeMarker.containsMatchIn(item.title)) return true
        return officialInstrumental.containsMatchIn(item.title) &&
            creator(item, original)?.id in preferredChannels
    }

    fun creator(version: SongItem, original: MediaMetadata? = null): com.nikhil.yt.innertube.models.Artist? {
        val credits = version.artists.filter { candidate ->
            candidate.name.isNotBlank() && candidate.id?.matches(channelId) == true &&
                original?.artists.orEmpty().none { prior ->
                    (prior.id != null && prior.id == candidate.id) || words(prior.name) == words(candidate.name)
                }
        }
        return credits.firstOrNull { it.id in preferredChannels } ?: credits.firstOrNull()
    }
    fun creatorUrl(version: SongItem, original: MediaMetadata? = null): String? =
        creator(version, original)?.id?.let { "https://music.youtube.com/channel/$it" }

    fun select(original: MediaMetadata, candidates: List<SongItem>, hideExplicit: Boolean,
        topResultIds: Set<String> = emptySet()): SongItem? {
        if (!original.id.matches(videoId) || original.duration <= 0) return null
        val title = words(original.title)
        val artists = original.artists.map { words(it.name) }.filter { it.isNotEmpty() }
        if (title.isEmpty() || artists.isEmpty()) return null
        val tolerance = (original.duration * 0.06).toInt().coerceIn(5, 15)
        return candidates.asSequence().distinctBy { it.id }.withIndex()
            .filter { (_, item) ->
                item.id.matches(videoId) && item.id != original.id && !item.unavailable &&
                    (!hideExplicit || !item.explicit) && marker.containsMatchIn(item.title) &&
                    !reject.containsMatchIn(item.title) && !synthetic.containsMatchIn(item.title) &&
                    creator(item, original) != null && acceptableInstrumental(item, original) &&
                    item.duration?.let { abs(it.toLong() - original.duration) <= tolerance } == true &&
                    containsPhrase(words(item.title), title) &&
                    artists.any { artist -> containsPhrase(words(item.title), artist) ||
                        item.artists.any { containsPhrase(words(it.name), artist) } }
            }
            .maxByOrNull { (rank, item) ->
                val producer = creator(item, original)
                val durationError = abs(requireNotNull(item.duration).toLong() - original.duration)
                val preferred = if (producer?.id in preferredChannels) 100 else 0
                val top = if (item.id in topResultIds) 50 else 0
                val searchRank = (24 - rank * 3).coerceAtLeast(0)
                val label = if (cleanMarker.containsMatchIn(item.title)) 8 else 0
                val arrangement = if (alternateArrangement.containsMatchIn(item.title)) 28 else 0
                preferred + top + searchRank + label - arrangement - durationError.toInt()
            }?.value?.let { item ->
                // Downstream UI and attribution receive only the selected creator.
                item.copy(artists = listOfNotNull(creator(item, original)))
            }
    }
}
