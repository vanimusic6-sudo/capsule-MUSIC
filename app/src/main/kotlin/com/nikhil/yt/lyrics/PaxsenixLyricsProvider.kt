/* Capsule MUSIC — independent Paxsenix API integration. GPL-3.0.
 * API contracts: https://api.paxsenix.org/
 * Architecture reference: rukamori/ArchiveTune and rukamori/lyrics (GPL-3.0).
 * Separate Apple Music, Spotify and Musixmatch sources share authorization.
 * No upstream implementation copied, bundled API keys, or authentication bypass.
 */
package com.nikhil.yt.lyrics

import android.content.Context
import android.os.SystemClock
import com.nikhil.yt.constants.EnablePaxsenixAppleMusicKey
import com.nikhil.yt.utils.dataStore
import com.nikhil.yt.utils.get
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import java.util.Locale
import kotlin.math.abs

object PaxsenixLyricsProvider : LyricsProvider {
    override val name = "Paxsenix: Musixmatch"
    @Volatile private var sessionKey = ""
    @Volatile private var blockedUntil = 0L
    private val _configured = MutableStateFlow(false)
    val configured: StateFlow<Boolean> = _configured

    fun isValidSessionKey(raw: String): Boolean =
        raw.trim().let { it.length <= 1024 && it.all { ch -> ch.code in 33..126 } }

    @Synchronized fun setSessionKey(raw: String) {
        if (!isValidSessionKey(raw)) return
        sessionKey = raw.trim()
        blockedUntil = 0L
        _configured.value = sessionKey.isNotEmpty()
    }

    private val client by lazy {
        HttpClient(OkHttp) {
            followRedirects = false
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 6500
                connectTimeoutMillis = 3000
                socketTimeoutMillis = 6500
            }
        }
    }

    override fun isEnabled(context: Context): Boolean =
        isFamilyEnabled(context) && (context.dataStore[com.nikhil.yt.constants.EnablePaxsenixMusixmatchSourceKey] ?: true)

    internal fun isFamilyEnabled(context: Context): Boolean =
        sessionKey.isNotBlank() && SystemClock.elapsedRealtime() >= blockedUntil &&
            (context.dataStore[EnablePaxsenixAppleMusicKey] ?: true)

    override suspend fun getLyrics(
        id: String, title: String, artist: String, album: String?, duration: Int,
    ): Result<String> = getFrom(PaxsenixSource.MUSIXMATCH, title, artist, duration)

    internal suspend fun getFrom(
        source: PaxsenixSource, title: String, artist: String, duration: Int,
    ): Result<String> {
        val key = sessionKey
        if (key.isBlank() || title.isBlank() || artist.isBlank() || duration <= 0 ||
            SystemClock.elapsedRealtime() < blockedUntil) {
            return Result.failure(NoLyricsFromProvider("Paxsenix unavailable or not configured"))
        }
        return try {
            val cleanTitle = LyricsQueryCleanup.title(title)
            val cleanArtist = LyricsQueryCleanup.artist(artist)
            val raw = when (source) {
                PaxsenixSource.MUSIXMATCH -> request(key, "lyrics/musixmatch", mapOf(
                    "t" to cleanTitle, "a" to cleanArtist, "d" to duration.toString(),
                ))
                else -> {
                    val search = request(key, source.searchPath, mapOf("q" to "$cleanTitle $cleanArtist"))
                    val track = selectPaxsenixTrack(search, cleanTitle, cleanArtist, duration, source)
                        ?: throw NoLyricsFromProvider("No matching Paxsenix track")
                    request(key, source.lyricsPath, mapOf("id" to track))
                }
            }
            if (sessionKey != key) return Result.failure(NoLyricsFromProvider("Paxsenix key changed"))
            extractPaxsenixTimedLyrics(raw)?.let { Result.success(it) }
                ?: Result.failure(NoLyricsFromProvider("No timed Paxsenix lyrics"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: NoLyricsFromProvider) {
            Result.failure(failure)
        } catch (_: Exception) {
            // No request headers or credential-bearing exceptions reach logs.
            Result.failure(NoLyricsFromProvider("Paxsenix request failed"))
        }
    }

    private suspend fun request(key: String, path: String, query: Map<String, String>): String {
        if (sessionKey != key || SystemClock.elapsedRealtime() < blockedUntil)
            throw NoLyricsFromProvider("Paxsenix unavailable")
        val response = client.get("https://api.paxsenix.org/$path") {
            query.forEach { (name, value) -> parameter(name, value) }
            header(HttpHeaders.Authorization, "Bearer $key")
            header(HttpHeaders.Accept, "application/json, text/plain")
            header(HttpHeaders.UserAgent, "CapsuleMusic")
        }
        if (sessionKey != key) throw NoLyricsFromProvider("Paxsenix key changed")
        val now = SystemClock.elapsedRealtime()
        when (response.status.value) {
            401 -> blockedUntil = Long.MAX_VALUE
            403 -> blockedUntil = maxOf(blockedUntil, now + 60_000L)
            429 -> {
                val raw = response.headers["Retry-After"]?.trim()
                val wait = raw?.toLongOrNull()?.coerceIn(60L, Long.MAX_VALUE / 1000L)?.times(1000L)
                    ?: raw?.let {
                        runCatching {
                            java.time.ZonedDateTime.parse(it, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
                                .toInstant().toEpochMilli() - System.currentTimeMillis()
                        }.getOrNull()
                    } ?: 600_000L
                val bounded = maxOf(60_000L, wait)
                blockedUntil = maxOf(blockedUntil, if (bounded > Long.MAX_VALUE - now) Long.MAX_VALUE else now + bounded)
            }
            200 -> {
                if (response.headers["Content-Length"]?.toLongOrNull()?.let { it > 512_000L } == true)
                    throw NoLyricsFromProvider("Paxsenix payload too large")
                return response.bodyAsText().takeIf { it.length <= 512_000 }
                    ?: throw NoLyricsFromProvider("Paxsenix payload too large")
            }
        }
        throw NoLyricsFromProvider("Paxsenix HTTP ${response.status.value}")
    }
}

internal enum class PaxsenixSource(val searchPath: String, val lyricsPath: String) {
    APPLE("apple-music/search", "lyrics/applemusic"),
    SPOTIFY("spotify/search", "lyrics/spotify"),
    MUSIXMATCH("", "lyrics/musixmatch"),
}

object PaxsenixAppleLyricsProvider : LyricsProvider {
    override val name = "Paxsenix: Apple Music"
    override fun isEnabled(context: Context): Boolean =
        PaxsenixLyricsProvider.isFamilyEnabled(context) && (context.dataStore[com.nikhil.yt.constants.EnablePaxsenixAppleSourceKey] ?: true)
    override suspend fun getLyrics(id: String, title: String, artist: String, album: String?, duration: Int) =
        PaxsenixLyricsProvider.getFrom(PaxsenixSource.APPLE, title, artist, duration)
}

object PaxsenixSpotifyLyricsProvider : LyricsProvider {
    override val name = "Paxsenix: Spotify"
    override fun isEnabled(context: Context): Boolean =
        PaxsenixLyricsProvider.isFamilyEnabled(context) && (context.dataStore[com.nikhil.yt.constants.EnablePaxsenixSpotifySourceKey] ?: true)
    override suspend fun getLyrics(id: String, title: String, artist: String, album: String?, duration: Int) =
        PaxsenixLyricsProvider.getFrom(PaxsenixSource.SPOTIFY, title, artist, duration)
}

private fun JsonObject.string(vararg keys: String): String? =
    keys.firstNotNullOfOrNull { (get(it) as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf(String::isNotEmpty) }

private fun normalizedPaxsenixName(value: String): String =
    value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), "")

internal fun selectPaxsenixTrack(body: String, title: String, artist: String, duration: Int, source: PaxsenixSource): String? {
    if (body.length !in 1..512_000 || duration <= 0 || source == PaxsenixSource.MUSIXMATCH) return null
    val root = runCatching { Json.parseToJsonElement(body) }.getOrNull() ?: return null
    val expectedTitle = normalizedPaxsenixName(title)
    val expectedArtist = normalizedPaxsenixName(artist)
    if (expectedTitle.isEmpty() || expectedArtist.isEmpty()) return null
    var remaining = 3000
    var best: String? = null
    var bestDifference = Long.MAX_VALUE
    fun visit(node: JsonElement, depth: Int) {
        if (depth > 10 || remaining-- <= 0) return
        when (node) {
            is JsonObject -> {
                val attributes = node["attributes"] as? JsonObject ?: node
                val id = node.string("id", "trackId", "track_id", "realId")
                    ?: attributes.string("id", "trackId", "track_id")
                val trackTitle = attributes.string("name", "title", "trackName", "track_name")
                val artistName = attributes.string("artistName", "artist_name", "artist")
                    ?: (attributes["artists"] as? JsonArray)?.firstOrNull()?.let {
                        (it as? JsonObject)?.string("name", "artistName") ?: (it as? JsonPrimitive)?.contentOrNull
                    }
                val durationMillis = attributes.string("durationInMillis", "durationMs", "duration_ms")?.toLongOrNull()
                    ?: attributes.string("duration")?.toLongOrNull()?.let { if (it in 1..9999) it * 1000L else it }
                if (id != null && id.matches(Regex("[A-Za-z0-9_-]{1,128}")) &&
                    trackTitle != null && artistName != null && durationMillis != null && durationMillis in 1..86_400_000L &&
                    normalizedPaxsenixName(LyricsQueryCleanup.title(trackTitle)) == expectedTitle &&
                    normalizedPaxsenixName(LyricsQueryCleanup.artist(artistName)) == expectedArtist) {
                    val difference = abs(durationMillis - duration * 1000L)
                    if (difference <= 4000L && difference < bestDifference) {
                        bestDifference = difference
                        best = id
                    }
                }
                node.values.forEach { visit(it, depth + 1) }
            }
            is JsonArray -> node.forEach { visit(it, depth + 1) }
            else -> Unit
        }
    }
    visit(root, 0)
    return best
}

private fun paxsenixStamp(ms: Long): String =
    String.format(Locale.ROOT, "%02d:%02d.%03d", ms / 60_000L, ms / 1000L % 60L, ms % 1000L)

/** Apple timestamp/word objects and Spotify line objects become real LRC. */
internal fun paxsenixStructuredLines(array: JsonArray): String? {
    val lines = array.take(500).mapNotNull { element ->
        val line = element as? JsonObject ?: return@mapNotNull null
        val start = line.string("timestamp", "startTimeMs", "startTime", "time")?.toLongOrNull()
            ?.takeIf { it in 0..86_400_000L } ?: return@mapNotNull null
        val wordArray = line["text"] as? JsonArray
        val words = wordArray?.take(300)?.mapNotNull { it as? JsonObject }.orEmpty()
        val text = line.string("words", "text", "line", "lyric")
            ?: words.mapNotNull { it.string("text", "word") }.joinToString(" ").trim()
        if (text.isBlank()) return@mapNotNull null
        // Preserve syllable timing only when all entries have a valid,
        // monotonic absolute timestamp. Otherwise retain reliable line timing.
        val timedWords = words.mapNotNull { word ->
            val value = word.string("text", "word") ?: return@mapNotNull null
            val time = word.string("timestamp", "startTimeMs", "time")?.toLongOrNull()
                ?.takeIf { it in start..minOf(86_400_000L, start + 60_000L) } ?: return@mapNotNull null
            time to value
        }
        val content = if (timedWords.isNotEmpty() && timedWords.size == words.size &&
            timedWords.zipWithNext().all { (x, y) -> x.first <= y.first }) {
            timedWords.joinToString(" ") { (time, word) -> "<${paxsenixStamp(time)}>$word" }
        } else text
        start to "[${paxsenixStamp(start)}]$content"
    }
    return lines.sortedBy { it.first }.map { it.second }.distinct().joinToString("\n").takeIf { it.isNotBlank() }
}

/** Only actual timed lyrics are accepted, never an API status/error message. */
internal fun extractPaxsenixTimedLyrics(body: String): String? {
    if (body.length !in 1..512_000) return null
    fun timed(value: String): String? = value.trim().takeIf {
        it.isNotBlank() && lyricsSyncQuality(it) != LyricsSyncQuality.PLAIN
    }
    val raw = body.trim()
    if (raw.startsWith("[") && raw.getOrNull(1)?.isDigit() == true || raw.startsWith("<")) return timed(raw)
    val json = runCatching { Json.parseToJsonElement(raw) }.getOrNull() ?: return null
    fun read(node: JsonElement, depth: Int): String? {
        if (depth > 4) return null
        return when (node) {
            is JsonPrimitive -> node.contentOrNull?.let(::timed)
            is JsonObject -> {
                val error = (node["error"] as? JsonPrimitive)?.contentOrNull
                val success = (node["success"] as? JsonPrimitive)?.contentOrNull
                if (!error.isNullOrBlank() && error != "false" || success == "false") null
                else listOf("syncedLyrics", "lrc", "ttml", "lyrics", "content", "lines", "data", "result")
                    .firstNotNullOfOrNull { node[it]?.let { child -> read(child, depth + 1) } }
            }
            is JsonArray -> paxsenixStructuredLines(node) ?: timed(node.take(300).filterIsInstance<JsonPrimitive>()
                .mapNotNull { it.contentOrNull }.joinToString("\n"))
            else -> null
        }
    }
    return read(json, 0)
}
