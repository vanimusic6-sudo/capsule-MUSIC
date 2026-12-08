package com.nikhil.yt.playback.audio

import com.metrolist.innertubex.extraction.PlayerConfig
import com.metrolist.innertubex.extraction.YtConfigParser
import com.nikhil.yt.utils.GlobalLog
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/** Measures InnerTubeX's existing watch/embed config fetch without changing it. */
internal class DiagnosticYtConfigParser(
    private val delegate: YtConfigParser,
) : YtConfigParser {
    override suspend fun fetchConfig(videoId: String, useLoginCookies: Boolean): PlayerConfig =
        measured("watch", videoId, useLoginCookies) {
            delegate.fetchConfig(videoId, useLoginCookies)
        }

    override suspend fun fetchEmbeddedConfig(videoId: String, useLoginCookies: Boolean): PlayerConfig =
        measured("embed", videoId, useLoginCookies) {
            delegate.fetchEmbeddedConfig(videoId, useLoginCookies)
        }

    private suspend fun measured(
        kind: String,
        videoId: String,
        authenticated: Boolean,
        block: suspend () -> PlayerConfig,
    ): PlayerConfig {
        if (!GlobalLog.isEnabled) return block()

        val startedAtNs = System.nanoTime()
        Timber.tag(TAG).i(
            "config-fetch-start kind=%s id=%s authenticated=%s",
            kind,
            videoId,
            authenticated,
        )
        return try {
            block().also {
                Timber.tag(TAG).i(
                    "config-fetch-ready kind=%s id=%s authenticated=%s player=%s elapsedMs=%d",
                    kind,
                    videoId,
                    authenticated,
                    diagnosticPlayerHash(it.playerUrl),
                    (System.nanoTime() - startedAtNs) / 1_000_000L,
                )
            }
        } catch (cancelled: CancellationException) {
            Timber.tag(TAG).d(
                "config-fetch-cancelled kind=%s id=%s authenticated=%s elapsedMs=%d",
                kind,
                videoId,
                authenticated,
                (System.nanoTime() - startedAtNs) / 1_000_000L,
            )
            throw cancelled
        } catch (failure: Throwable) {
            Timber.tag(TAG).w(
                "config-fetch-failed kind=%s id=%s authenticated=%s type=%s elapsedMs=%d",
                kind,
                videoId,
                authenticated,
                failure.javaClass.simpleName,
                (System.nanoTime() - startedAtNs) / 1_000_000L,
            )
            throw failure
        }
    }

    private companion object {
        const val TAG = "AudioConfig"
    }
}


// Never emit a player URL, query, or arbitrary source text.
private val playerHashPattern = Regex("""^https://(?:www\.|m\.|music\.)?youtube\.com/s/player/([0-9a-fA-F]{8})/""")
internal fun diagnosticPlayerHash(url: String): String =
    playerHashPattern.find(url)?.groupValues?.get(1)?.lowercase(java.util.Locale.ROOT) ?: "unknown"

/**
 * The pinned library already caches failed compilations for 60 seconds.
 * Coalesce repeated warnings from those cached failures, not actual operations.
 * Other warnings, all error events and per-format outcome diagnostics are untouched.
 * One bounded instance per extraction bundle, using monotonic time.
 */
internal class AudioCipherWarningGate(
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    private val knownWarning = Regex(
        """^Kotlin player unavailable player=([0-9a-fA-F]{8}) type=UnsupportedPlayerException reason=(.*)$""",
    )
    private val last = linkedMapOf<String, Long>()

    @Synchronized
    fun shouldLog(message: String): Boolean {
        val match = knownWarning.matchEntire(message) ?: return true
        val category = when {
            match.groupValues[2] == "Cannot isolate n transform: Unsupported built-in method 'forEach'" -> "foreach"
            match.groupValues[2] == "Template interpolation is unsupported" -> "template"
            match.groupValues[2] == "Missing or ambiguous signature/n landmarks; supply PlayerHints" -> "landmarks"
            else -> return true
        }
        val key = match.groupValues[1].lowercase(java.util.Locale.ROOT) + ":" + category
        val now = nowMs()
        val previous = last[key]
        if (previous != null && now >= previous && now - previous < 30_000L) return false
        last.remove(key)
        last[key] = now
        if (last.size > 32) last.remove(last.keys.first())
        return true
    }
}
