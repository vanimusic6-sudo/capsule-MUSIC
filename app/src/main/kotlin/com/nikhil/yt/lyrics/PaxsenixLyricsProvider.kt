/* Capsule MUSIC — independent Paxsenix API integration. GPL-3.0.
 * API contract: https://api.paxsenix.org/lyrics/musixmatch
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

object PaxsenixLyricsProvider : LyricsProvider {
    override val name = "Paxsenix"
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
        sessionKey.isNotBlank() && (context.dataStore[EnablePaxsenixAppleMusicKey] ?: true)

    override suspend fun getLyrics(
        id: String, title: String, artist: String, album: String?, duration: Int,
    ): Result<String> {
        val key = sessionKey
        if (key.isBlank() || title.isBlank() || artist.isBlank() || duration <= 0 ||
            SystemClock.elapsedRealtime() < blockedUntil) {
            return Result.failure(NoLyricsFromProvider("Paxsenix unavailable or not configured"))
        }
        return try {
            val response = client.get("https://api.paxsenix.org/lyrics/musixmatch") {
                parameter("t", LyricsQueryCleanup.title(title))
                parameter("a", LyricsQueryCleanup.artist(artist))
                parameter("d", duration)
                header(HttpHeaders.Authorization, "Bearer $key")
                header(HttpHeaders.Accept, "application/json, text/plain")
                header(HttpHeaders.UserAgent, "CapsuleMusic")
            }
            if (sessionKey != key) return Result.failure(NoLyricsFromProvider("Paxsenix key changed"))
            when (response.status.value) {
                401, 403 -> {
                    blockedUntil = Long.MAX_VALUE
                    Result.failure(NoLyricsFromProvider("Paxsenix authorization required"))
                }
                429 -> {
                    val wait = response.headers["Retry-After"]?.trim()?.toLongOrNull()
                        ?.coerceIn(60L, Long.MAX_VALUE / 1000L)?.times(1000L)
                        ?: 600_000L
                    val now = SystemClock.elapsedRealtime()
                    blockedUntil = if (wait > Long.MAX_VALUE - now) Long.MAX_VALUE else now + wait
                    Result.failure(NoLyricsFromProvider("Paxsenix rate limited"))
                }
                200 -> extractPaxsenixTimedLyrics(response.bodyAsText())?.let { Result.success(it) }
                    ?: Result.failure(NoLyricsFromProvider("No timed Paxsenix lyrics"))
                else -> Result.failure(NoLyricsFromProvider("Paxsenix HTTP ${response.status.value}"))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Never send request headers or a credential-bearing exception to logs.
            Result.failure(NoLyricsFromProvider("Paxsenix request failed"))
        }
    }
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
                else listOf("syncedLyrics", "lrc", "ttml", "lyrics", "content", "data", "result")
                    .firstNotNullOfOrNull { node[it]?.let { child -> read(child, depth + 1) } }
            }
            is JsonArray -> timed(node.take(300).filterIsInstance<JsonPrimitive>()
                .mapNotNull { it.contentOrNull }.joinToString("\n"))
            else -> null
        }
    }
    return read(json, 0)
}
