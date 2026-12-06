package com.nikhil.yt.playback.video

import com.nikhil.yt.constants.CapsuleVideoQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.nikhil.yt.innertube.CapsuleVideoRequestGuard
import kotlinx.coroutines.withContext

internal data class CapsuleVideoResolveRequest(
    val sourceMediaId: String,
    val title: String,
    val artists: List<String>,
    val durationSeconds: Int?,
    val quality: CapsuleVideoQuality,
    val originalVideo: Boolean = false,
    /** Actual YouTube Music artist browse IDs, never guessed from names. */
    val artistBrowseIds: List<String> = emptyList(),
)

/** Use all existing metadata before rejecting clips for missing source artist. */
internal fun capsuleVideoSourceArtists(
    primary: List<String>, secondary: List<String>, media3Artist: String?,
): List<String> {
    fun cleaned(names: List<String>) = names.map(String::trim).filter(String::isNotEmpty).distinct()
    return cleaned(primary).ifEmpty { cleaned(secondary) }.ifEmpty {
        cleaned(listOfNotNull(media3Artist))
    }
}

/** AUDIO's verified /player response can identify an official source clip even
 * when an older playlist/library row lost its watch-endpoint type. */
internal fun shouldUseCanonicalVideo(metadataOriginal: Boolean, verifiedMusicVideoType: String?): Boolean =
    metadataOriginal || verifiedMusicVideoType == "MUSIC_VIDEO_TYPE_OMV"

/**
 * Owns latest-only VIDEO resolve work. Player replacement and VIDEO/AUDIO state
 * transitions deliberately remain in MusicService.
 */
internal class CapsuleVideoResolveCoordinator(
    private val scopeProvider: () -> CoroutineScope,
    private val resolver: suspend (CapsuleVideoResolveRequest) -> Result<YouTubeVideoResolver.ResolvedVideo> = { request ->
        withContext(Dispatchers.IO) {
            YouTubeVideoResolver.resolveForSong(
                sourceMediaId = request.sourceMediaId,
                title = request.title,
                artists = request.artists,
                durationSeconds = request.durationSeconds,
                artistBrowseIds = request.artistBrowseIds,
                quality = request.quality,
                originalVideo = request.originalVideo,
            )
        }
    },
) {
    private var generation = 0L
    private var job: Job? = null

    fun cancel() {
        generation += 1L
        job?.cancel()
        job = null
    }

    fun resolve(
        request: CapsuleVideoResolveRequest,
        isRelevant: () -> Boolean,
        onResult: (Result<YouTubeVideoResolver.ResolvedVideo>) -> Unit,
    ) {
        job?.cancel()
        val requestGeneration = ++generation
        val launched =
            scopeProvider().launch(start = CoroutineStart.LAZY) {
                suspend fun attempt(value: CapsuleVideoResolveRequest): Result<YouTubeVideoResolver.ResolvedVideo> =
                    try {
                        resolver(value)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Throwable) {
                        Result.failure(failure)
                    }

                var result = attempt(request)
                if (generation == requestGeneration && isRelevant() &&
                    result.exceptionOrNull()?.let(::canRetryInitialVideoResolve) == true &&
                    !CapsuleVideoRequestGuard.isBlocked()
                ) {
                    delay(750L)
                    if (generation != requestGeneration || !isRelevant()) return@launch
                    if (!CapsuleVideoRequestGuard.isBlocked()) {
                        result = attempt(request.copy(quality = CapsuleVideoQuality.P360))
                    }
                }
                if (generation != requestGeneration) return@launch
                job = null
                if (!isRelevant()) return@launch
                onResult(result)
            }
        job = launched
        launched.start()
    }
}
