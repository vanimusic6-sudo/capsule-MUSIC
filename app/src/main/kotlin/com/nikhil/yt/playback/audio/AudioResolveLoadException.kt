@file:Suppress("UnsafeOptInUsageError")
package com.nikhil.yt.playback.audio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import java.net.SocketTimeoutException

/** The synchronous Media3 source boundary must throw IO, never PlaybackException. */
internal class AudioResolveLoadException(cause: Throwable) :
    IOException("Audio stream resolution failed", cause)

internal fun audioResolveLoadFailure(failure: Throwable): IOException = when (failure) {
    is TimeoutCancellationException -> AudioResolveLoadException(
        SocketTimeoutException("Audio stream resolution timed out").apply { initCause(failure) },
    )
    is CancellationException -> cancelledAudioLoad(failure)
    is AudioResolveLoadException -> failure
    // Preserve the stage even when the original cause was already IO.
    // Media3's Loader must not retry this entire resolver as a CDN read.
    else -> AudioResolveLoadException(failure)
}
