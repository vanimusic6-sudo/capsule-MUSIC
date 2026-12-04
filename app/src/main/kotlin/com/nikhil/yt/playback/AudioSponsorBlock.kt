/* Capsule MUSIC — optional read-only SponsorBlock integration. GPL-3.0.
 * Segment data: SponsorBlock contributors, CC BY-NC-SA 4.0.
 * https://sponsor.ajay.app/ — https://creativecommons.org/licenses/by-nc-sa/4.0/
 */
package com.nikhil.yt.playback

import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl

internal data class AudioSponsorSegment(
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
    val category: String = "sponsor",
)

internal data class AudioLyricsIntro(val mediaId: String, val endMs: Long, val durationMs: Long)

/** Only a validated leading non-music cut can indicate a studio/clip timeline mismatch. */
internal fun audioLyricsIntro(mediaId: String, segments: List<AudioSponsorSegment>, durationMs: Long): AudioLyricsIntro? {
    if (durationMs <= 0L) return null
    val candidate = segments.filter { it.category == "music_offtopic" && it.startMs in 0L..250L &&
        it.endMs in 1500L..30_000L && kotlin.math.abs(it.durationMs - durationMs) <= 1000L }
        .maxByOrNull { it.endMs } ?: return null
    if (audioSponsorTarget(segments, emptySet(), durationMs, candidate.startMs) != candidate) return null
    return AudioLyricsIntro(mediaId, candidate.endMs, durationMs)
}

/** A conservative heuristic, not cumulative subtraction of skipped playback time. */
internal fun lyricsIntroDelayMs(intro: AudioLyricsIntro?, firstMs: Long, lastMs: Long): Long {
    if (intro == null || intro.endMs !in 1500L..30_000L ||
        intro.durationMs <= intro.endMs || firstMs < 0L || lastMs <= firstMs ||
        firstMs >= intro.endMs - 500L || lastMs > intro.durationMs - intro.endMs + 500L) return 0L
    return intro.endMs
}

/** Fail closed for different audio/video edits or implausible community data. */
internal fun audioSponsorTarget(
    segments: List<AudioSponsorSegment>,
    skipped: Set<AudioSponsorSegment>,
    durationMs: Long,
    positionMs: Long,
): AudioSponsorSegment? {
    if (durationMs <= 0 || positionMs < 0 || positionMs >= durationMs) return null
    val eligible = segments.filter {
        it.durationMs > 0 && abs(it.durationMs - durationMs) <= 1000L &&
            it.startMs >= 0 && it.endMs in (it.startMs + 500L)..durationMs &&
            it.endMs - it.startMs <= durationMs / 2
    }
    // Bound aggregate cuts, including overlapping segments.
    if (eligible.sumOf { it.endMs - it.startMs } > durationMs / 2) return null
    return eligible.filter { it !in skipped && positionMs >= it.startMs &&
        positionMs < it.endMs - 100L }.maxByOrNull { it.endMs }
}

internal class AudioSponsorBlock {
    private val clientDelegate = lazy {
        OkHttpClient.Builder()
            .callTimeout(5, TimeUnit.SECONDS)
            .followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectionPool(ConnectionPool(0, 30, TimeUnit.SECONDS))
            .build()
    }
    private val client by clientDelegate
    private data class Cached(val segments: List<AudioSponsorSegment>, val until: Long)
    private val cache = object : LinkedHashMap<String, Cached>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Cached>?) =
            size > 96
    }
    @Volatile private var retryAfterElapsed = 0L
    @Volatile private var closed = false

    suspend fun segments(id: String, online: Boolean): List<AudioSponsorSegment> {
        if (closed || !isYouTubeId(id)) return emptyList()
        val now = android.os.SystemClock.elapsedRealtime()
        cache[id]?.let {
            if (now < it.until) return it.segments
            cache.remove(id)
        }
        if (!online || now < retryAfterElapsed) return emptyList()
        val url = requestUrl(id)
        val request = Request.Builder().url(url)
            .header("User-Agent", "CapsuleMusic/SponsorBlock")
            .build()
        val result = suspendCancellableCoroutine<List<AudioSponsorSegment>?> { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!call.isCanceled()) timber.log.Timber.tag("SponsorBlock").d("lookup transport failure: %s", e.javaClass.simpleName)
                    continuation.resume(null)
                }
                override fun onResponse(call: Call, response: Response) {
                    val parsed = response.use { r ->
                        try {
                            when {
                                r.code == 404 -> emptyList()
                                r.code == 429 -> {
                                    val header = r.header("Retry-After")?.trim()
                                    val requestedMs = header?.toLongOrNull()
                                        ?.coerceIn(0L, Long.MAX_VALUE / 1000L)?.times(1000L)
                                        ?: header?.let {
                                            runCatching {
                                                java.time.ZonedDateTime.parse(it, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
                                                    .toInstant().toEpochMilli() - System.currentTimeMillis()
                                            }.getOrNull()
                                        }
                                    val wait = maxOf(600_000L, requestedMs ?: 0L)
                                    val now = android.os.SystemClock.elapsedRealtime()
                                    retryAfterElapsed = if (wait > Long.MAX_VALUE - now) Long.MAX_VALUE else now + wait
                                    null
                                }
                                !r.isSuccessful -> null
                                else -> {
                                    val bytes = r.peekBody(512L * 1024L + 1L).bytes()
                                    if (bytes.size > 512 * 1024) null
                                    else parseAudioSponsorSegments(bytes.toString(Charsets.UTF_8), id)
                                }
                            }
                        } catch (_: Exception) { null }
                    }
                    timber.log.Timber.tag("SponsorBlock").d(
                        "lookup status=%d accepted=%d", response.code, parsed?.size ?: -1,
                    )
                    continuation.resume(parsed)
                }
            })
        }
        if (closed) return emptyList()
        if (result != null) {
            val ttl = if (result.isEmpty()) 5 * 60_000L else 30 * 60_000L
            cache[id] = Cached(result, android.os.SystemClock.elapsedRealtime() + ttl)
        }
        return result.orEmpty()
    }

    fun close() {
        closed = true
        if (clientDelegate.isInitialized()) client.dispatcher.cancelAll()
        // No idle TLS sockets: do not evict/close them on the player looper.
        cache.clear()
    }

    companion object {
        private val idPattern = Regex("[A-Za-z0-9_-]{11}")
        fun isYouTubeId(id: String): Boolean = idPattern.matches(id)
        internal fun requestUrl(id: String): okhttp3.HttpUrl {
            require(isYouTubeId(id))
            return "https://sponsor.ajay.app/api/skipSegments".toHttpUrl().newBuilder()
                .addPathSegment(hashPrefix(id))
                .addQueryParameter("category", "sponsor")
                .addQueryParameter("category", "music_offtopic")
                .addQueryParameter("actionType", "skip")
                .addQueryParameter("service", "YouTube")
                .addQueryParameter("trimUUIDs", "true")
                .build()
        }

        internal fun hashPrefix(id: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(id.toByteArray(Charsets.UTF_8))
            val alphabet = "0123456789abcdef"
            return buildString(4) {
                for (i in 0..1) {
                    val value = digest[i].toInt() and 255
                    append(alphabet[value shr 4]); append(alphabet[value and 15])
                }
            }
        }
    }
}

internal fun parseAudioSponsorSegments(body: String, id: String): List<AudioSponsorSegment> {
    fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
    fun millis(value: String?): Long? = value?.toDoubleOrNull()
        ?.takeIf { it.isFinite() && it >= 0.0 && it <= 86_400.0 }?.let { (it * 1000.0).toLong() }
    val root = Json.parseToJsonElement(body) as? JsonArray ?: return emptyList()
    val match = root.asSequence().filterIsInstance<JsonObject>()
        .firstOrNull { it.string("videoID") == id } ?: return emptyList()
    val entries = match["segments"] as? JsonArray ?: return emptyList()
    return entries.asSequence().take(128).filterIsInstance<JsonObject>().mapNotNull { entry ->
        val category = entry.string("category") ?: return@mapNotNull null
        if (category !in setOf("sponsor", "music_offtopic") ||
            entry.string("actionType") != "skip") return@mapNotNull null
        val range = entry["segment"] as? JsonArray ?: return@mapNotNull null
        if (range.size != 2) return@mapNotNull null
        val start = millis((range[0] as? JsonPrimitive)?.contentOrNull) ?: return@mapNotNull null
        val end = millis((range[1] as? JsonPrimitive)?.contentOrNull) ?: return@mapNotNull null
        val duration = millis(entry.string("videoDuration")) ?: return@mapNotNull null
        if (duration <= 0 || end <= start || end > duration + 1000L) return@mapNotNull null
        AudioSponsorSegment(start, end, duration, category)
    }.distinct().sortedBy { it.startMs }.toList()
}
