/* Capsule MUSIC — source-owned karaoke routing. GPL-3.0. */
package com.nikhil.yt.playback

import com.nikhil.yt.innertube.models.SongItem
import com.nikhil.yt.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One source decision per original and mode generation, before any audio resolve. */
internal class KaraokeSourceRouter(private val clock: () -> Long) {
    data class Key(val generation: Long, val originalId: String) {
        override fun toString() = "$KARAOKE_SOURCE_PREFIX$generation:$originalId"
    }
    data class Decision(val originalId: String, val version: SongItem?) {
        val sourceId: String get() = version?.id ?: originalId
    }
    private data class Cached(val decision: Decision, val expiresAt: Long)
    private val lock = Any()
    private val searchMutex = Mutex()
    private var generation = 0L
    private var enabled = false
    private val decisions = mutableMapOf<String, Decision>()
    private val cache = LinkedHashMap<Pair<String, Boolean>, Cached>(16, 0.75f, true)
    fun enabled() = synchronized(lock) { enabled }
    fun changeMode(value: Boolean): Boolean = synchronized(lock) {
        if (enabled == value) return@synchronized false
        enabled = value
        generation++
        decisions.clear()
        true
    }
    fun keyFor(id: String): Key? = synchronized(lock) {
        if (enabled && id.matches(VIDEO_ID)) Key(generation, id) else null
    }
    fun current(key: Key) = synchronized(lock) { enabled && generation == key.generation }
    fun decision(id: String): Decision? = synchronized(lock) { decisions[id] }
    fun selectedId(id: String?): String? = synchronized(lock) {
        if (id == null || !enabled || !id.matches(VIDEO_ID)) id else decisions[id]?.sourceId
    }
    suspend fun resolve(key: Key, original: MediaMetadata?, hideExplicit: Boolean,
        search: suspend (MediaMetadata) -> SongItem?, stillWanted: suspend () -> Boolean): Decision = searchMutex.withLock {
        if (!current(key) || !stillWanted()) throw CancellationException("Obsolete karaoke source")
        decision(key.originalId)?.let { return@withLock it }
        val cached = synchronized(lock) {
            cache[key.originalId to hideExplicit]?.takeIf { clock() < it.expiresAt }?.decision
        }
        val result = cached ?: Decision(key.originalId, original?.let { search(it) })
        if (!stillWanted()) throw CancellationException("Karaoke selection moved")
        synchronized(lock) {
            if (!enabled || generation != key.generation) throw CancellationException("Karaoke mode changed")
            if (cached == null) {
                cache[key.originalId to hideExplicit] = Cached(result, clock() + if (result.version != null) 30 * 60_000L else 60_000L)
                while (cache.size > 128) cache.remove(cache.keys.first())
            }
            decisions[key.originalId] = result
        }
        result
    }
    fun retainDecisions(ids: Set<String>) = synchronized(lock) { decisions.keys.retainAll(ids) }
    fun fallback(id: String): Boolean = synchronized(lock) {
        val prior = decisions[id] ?: return@synchronized false
        if (prior.version == null) return@synchronized false
        decisions[id] = Decision(id, null)
        cache.keys.removeAll { it.first == id }
        true
    }
    companion object {
        private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
        fun parse(value: String): Key? {
            if (!value.startsWith(KARAOKE_SOURCE_PREFIX)) return null
            val parts = value.removePrefix(KARAOKE_SOURCE_PREFIX).split(':')
            if (parts.size != 2 || !parts[1].matches(VIDEO_ID)) return null
            return Key(parts[0].toLongOrNull() ?: return null, parts[1])
        }
    }
}
