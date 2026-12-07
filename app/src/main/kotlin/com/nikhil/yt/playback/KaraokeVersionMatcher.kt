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
            artists = cover.artists.filter { it.name.isNotBlank() }.map { MediaMetadata.Artist(it.id, it.name) }
                .ifEmpty { metadata.artists })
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

    fun creator(version: SongItem) = version.artists.firstOrNull { it.name.isNotBlank() && it.id?.matches(channelId) == true }
    fun creatorUrl(version: SongItem): String? = creator(version)?.id?.let { "https://music.youtube.com/channel/$it" }

    fun select(original: MediaMetadata, candidates: List<SongItem>, hideExplicit: Boolean): SongItem? {
        if (!original.id.matches(videoId) || original.duration <= 0) return null
        val title = words(original.title)
        val artists = original.artists.map { words(it.name) }.filter { it.isNotEmpty() }
        if (title.isEmpty() || artists.isEmpty()) return null
        val tolerance = (original.duration * 0.06).toInt().coerceIn(5, 15)
        return candidates.asSequence().distinctBy { it.id }
            .filter { item ->
                item.id.matches(videoId) && item.id != original.id && !item.unavailable &&
                    (!hideExplicit || !item.explicit) && marker.containsMatchIn(item.title) &&
                    !reject.containsMatchIn(item.title) && creator(item) != null &&
                    item.duration?.let { abs(it.toLong() - original.duration) <= tolerance } == true &&
                    containsPhrase(words(item.title), title) &&
                    artists.any { artist -> containsPhrase(words(item.title), artist) ||
                        item.artists.any { containsPhrase(words(it.name), artist) } }
            }
            .minByOrNull { abs(requireNotNull(it.duration).toLong() - original.duration) }
    }
}
