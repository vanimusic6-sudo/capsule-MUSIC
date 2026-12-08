package com.nikhil.yt.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Automatic queue navigation policy, not a stream retry budget.
 * A manual retry or ambiguous refusal must not advance automatically.
 * An exhausted, verified item-local recovery can advance, but never while a route-wide gate is active.
 */
internal fun mayAutoSkipAfterTerminalFailure(
    autoSkipRequested: Boolean,
    rejectedStream: Boolean,
    manualRetry: Boolean,
    exhaustedItemRecovery: Boolean = false,
    routeBlocked: Boolean = false,
): Boolean = autoSkipRequested && !routeBlocked && !manualRetry &&
    (!rejectedStream || exhaustedItemRecovery)

internal enum class TerminalPlaybackAction {
    SKIP,
    STOP,
}

internal data class TerminalPlaybackDecision(
    val action: TerminalPlaybackAction,
    val circuitOpenedNow: Boolean,
    val mayAutoSkip: Boolean,
    val failureCount: Int,
    val circuitOpen: Boolean,
)

/**
 * Owns automatic audio-playback recovery bookkeeping and delayed recovery work.
 *
 * The Media3 error callback and all ExoPlayer mutations stay in MusicService.
 * This class owns only retry/failure state and delayed recovery scheduling.
 */
internal class PlaybackRecoveryCoordinator(
    private val scopeProvider: () -> CoroutineScope,
    maxConsecutiveTrackFailures: Int,
    private val currentMediaIdProvider: () -> String?,
    private val playWhenReadyProvider: () -> Boolean,
    private val currentIndexProvider: () -> Int,
    private val positionGenerationProvider: () -> Long,
    private val connectedProvider: () -> Boolean,
    private val playbackBlockedProvider: () -> Boolean,
    private val healthyPlaybackProvider: (String) -> Boolean,
    private val recoveryProgressProvider: (String) -> Boolean = healthyPlaybackProvider,
    private val pausePlayback: () -> Unit,
    private val preparePlayback: () -> Unit,
    private val healthyPlaybackDelayMs: Long = 5_000L,
    private val networkRetryProgressGraceMs: Long = 5_000L,
    private val playbackPositionMsProvider: (() -> Long)? = null,
    private val onHealthyStream: (String) -> Unit = {},
    private val healthyStreamResetDelayMs: Long = 30_000L,
) {
    private val retryBudget = PlaybackRetryBudget()
    private val cdnRecoveryPlan = AudioCdnRecoveryPlan()
    private val noPlayableFreshResolveUsed = LinkedHashSet<String>()

    /**
     * How many times a signed URL has been rejected for a song, counted separately from the retry
     * budget because the budget also counts failures that say nothing about the stream URL.
     */
    private val signedUrlRejections = LinkedHashMap<String, Int>()
    private val failureGuard = ConsecutiveTrackFailureGuard(maxConsecutiveTrackFailures)

    private var networkRecoveryJob: Job? = null
    private var networkRecoverySelection: Triple<String, Int, Long>? = null

    fun isNetworkRecoveryActive(): Boolean =
        waitingForNetworkConnection.value || networkRecoveryJob?.isActive == true
    private var healthyResetJob: Job? = null
    private var healthyResetSelection: Triple<String, Int, Long>? = null

    val waitingForNetworkConnection = MutableStateFlow(false)

    fun nextRetryDelayMs(mediaId: String): Long? = retryBudget.nextDelayMs(mediaId)

    fun onCdnFailure(
        mediaId: String,
        signedUrlRejected: Boolean,
        unresponsiveOpen: Boolean = false,
    ): AudioCdnRecoveryAction =
        cdnRecoveryPlan.onFailure(mediaId, signedUrlRejected, unresponsiveOpen)

    fun hasUsedCdnRecovery(mediaId: String): Boolean =
        cdnRecoveryPlan.recoveryUsed(mediaId)

    /** A user returning to a different queue item may start a new bounded
     * CDN attempt. Keep access/refusal history and the queue failure guard. */
    fun onExplicitTrackSelection(mediaId: String): Boolean {
        if (!cdnRecoveryPlan.recoveryUsed(mediaId)) return false
        cdnRecoveryPlan.reset(mediaId)
        retryBudget.reset(mediaId)
        return true
    }

    fun resetRetry(mediaId: String) {
        retryBudget.reset(mediaId)
        cdnRecoveryPlan.reset(mediaId)
        noPlayableFreshResolveUsed.remove(mediaId)
        signedUrlRejections.remove(mediaId)
    }

    fun clearRetryBudget() {
        retryBudget.clear()
        cdnRecoveryPlan.clear()
        noPlayableFreshResolveUsed.clear()
        signedUrlRejections.clear()
    }

    /**
     * Records a 403/410 on this song's signed URL and returns how many there have now been.
     *
     * The count is what decides whether the extraction client is still trusted. A rejected signed
     * URL names one URL on one CDN node; it is not evidence against the client that produced it,
     * and a re-resolve almost always lands on a different node. Retiring the client on the first
     * rejection therefore gave up a working profile — in practice a PoToken-carrying one — to fix
     * something the new URL alone would usually have fixed.
     */
    fun recordSignedUrlRejection(mediaId: String): Int {
        val count = (signedUrlRejections.remove(mediaId) ?: 0) + 1
        signedUrlRejections[mediaId] = count
        if (signedUrlRejections.size > SIGNED_URL_REJECTION_MEMORY) {
            signedUrlRejections.remove(signedUrlRejections.keys.first())
        }
        return count
    }

    /** Exactly one clean playback resolve may follow a deterministic no-stream result. */
    fun claimNoPlayableFreshResolve(mediaId: String): Boolean {
        if (!noPlayableFreshResolveUsed.add(mediaId)) return false
        if (noPlayableFreshResolveUsed.size > 128) {
            noPlayableFreshResolveUsed.remove(noPlayableFreshResolveUsed.first())
        }
        return true
    }

    fun cancelNetworkRecovery(clearWaiting: Boolean = true) {
        networkRecoveryJob?.cancel()
        networkRecoveryJob = null
        networkRecoverySelection = null
        if (clearWaiting) waitingForNetworkConnection.value = false
    }

    fun onConnectivityChanged(isConnected: Boolean) {
        if (!isNetworkRecoveryActive()) return
        if (!isConnected) {
            // A disconnect during the post-prepare grace is still an active
            // recovery. Preserve the reconnect intent only for the same item.
            val selection = networkRecoverySelection
            if (!playWhenReadyProvider() ||
                (selection != null && selection != Triple(
                    currentMediaIdProvider(), currentIndexProvider(), positionGenerationProvider(),
                ))
            ) {
                cancelNetworkRecovery()
                return
            }
            waitingForNetworkConnection.value = true
            // When connectivity drops DURING a scheduled retry, cancel that timer but
            // preserve the waiting flag. Without this, an early reconnect event may
            // arrive while the old timer is still active, get ignored, and leave
            // playback permanently waiting when that timer later exits offline.
            // This path does not consume another retry slot or touch the stream URL.
            cancelNetworkRecovery(clearWaiting = false)
            return
        }
        if (waitingForNetworkConnection.value && networkRecoveryJob?.isActive != true) {
            recoverFromNetworkError()
        }
    }

    fun recoverFromNetworkError() {
        val mediaId = currentMediaIdProvider()
        val selection = mediaId?.let { Triple(it, currentIndexProvider(), positionGenerationProvider()) }
        // Duplicate callbacks from the same load must not consume another slot
        // while the original prepare/grace is still outstanding.
        if (networkRecoveryJob?.isActive == true && networkRecoverySelection == selection &&
            connectedProvider() && !playbackBlockedProvider() && playWhenReadyProvider()
        ) return
        cancelNetworkRecovery(clearWaiting = true)
        if (mediaId == null || !playWhenReadyProvider()) return

        waitingForNetworkConnection.value = true
        if (!connectedProvider()) {
            Timber.tag("PlaybackRecovery").i(
                "Transport recovery waiting for connectivity id=%s; resolved stream preserved",
                mediaId,
            )
            return
        }

        val retryDelay = if (playbackBlockedProvider()) null else retryBudget.nextDelayMs(mediaId)
        if (retryDelay == null) {
            waitingForNetworkConnection.value = false
            pausePlayback()
            Timber.tag("PlaybackRecovery").w(
                "Network recovery stopped for %s; automatic retry budget exhausted or cooldown active",
                mediaId,
            )
            return
        }

        val index = currentIndexProvider()
        val positionGeneration = positionGenerationProvider()
        networkRecoverySelection = Triple(mediaId, index, positionGeneration)
        networkRecoveryJob =
            scopeProvider().launch {
                delay(retryDelay)
                if (
                    !playWhenReadyProvider() ||
                    currentMediaIdProvider() != mediaId ||
                    currentIndexProvider() != index ||
                    positionGenerationProvider() != positionGeneration
                ) {
                    waitingForNetworkConnection.value = false
                    networkRecoveryJob = null
                    return@launch
                }
                if (playbackBlockedProvider()) {
                    waitingForNetworkConnection.value = false
                    pausePlayback()
                    networkRecoveryJob = null
                    return@launch
                }
                if (waitingForNetworkConnection.value && connectedProvider()) {
                    waitingForNetworkConnection.value = false
                    Timber.tag("PlaybackRecovery").i(
                        "Retrying same resolved stream id=%s delayMs=%d",
                        mediaId,
                        retryDelay,
                    )
                    preparePlayback()

                    // Media3 can occasionally remain BUFFERING/isLoading=false after a
                    // transport reset without emitting a second PlayerError. Give the
                    // same URL a bounded grace period, then spend the next existing
                    // retry-budget slot. This never starts a new YouTube resolve.
                    delay(networkRetryProgressGraceMs)
                    if (
                        playWhenReadyProvider() &&
                        currentMediaIdProvider() == mediaId &&
                        currentIndexProvider() == index &&
                        positionGenerationProvider() == positionGeneration &&
                        !playbackBlockedProvider() &&
                        !recoveryProgressProvider(mediaId)
                    ) {
                        networkRecoveryJob = null
                        Timber.tag("PlaybackRecovery").w(
                            "Same-stream transport retry made no progress id=%s; using next bounded retry",
                            mediaId,
                        )
                        recoverFromNetworkError()
                        return@launch
                    }
                } else if (!connectedProvider()) {
                    waitingForNetworkConnection.value = true
                }
                networkRecoveryJob = null
                networkRecoverySelection = null
            }
    }

    fun onPlaybackActivity(
        mediaId: String?,
        ready: Boolean,
        playing: Boolean,
    ) {
        if (!ready || !playing || mediaId.isNullOrBlank()) {
            cancelHealthyReset()
            return
        }
        scheduleHealthyReset(mediaId)
    }

    private companion object {
        /** Bounded like the other per-song maps here; a queue is not a leak budget. */
        const val SIGNED_URL_REJECTION_MEMORY = 128
    }

    private fun scheduleHealthyReset(mediaId: String) {
        val selection = Triple(mediaId, currentIndexProvider(), positionGenerationProvider())
        if (healthyResetSelection == selection) return
        cancelHealthyReset()
        healthyResetSelection = selection
        val initialPosition = playbackPositionMsProvider?.invoke()
        fun stillHealthy(): Boolean =
            healthyPlaybackProvider(mediaId) && currentMediaIdProvider() == mediaId &&
                currentIndexProvider() == selection.second &&
                positionGenerationProvider() == selection.third &&
                (initialPosition == null || (playbackPositionMsProvider?.invoke() ?: initialPosition) > initialPosition)
        healthyResetJob =
            scopeProvider().launch {
                delay(healthyPlaybackDelayMs)
                if (stillHealthy()) failureGuard.onHealthyPlayback()
                // READY for a few seconds must not refill transport retries:
                // a bad CDN can repeatedly deliver a tiny audible window.
                delay((healthyStreamResetDelayMs - healthyPlaybackDelayMs).coerceAtLeast(0L))
                if (stillHealthy()) {
                    resetRetry(mediaId)
                    onHealthyStream(mediaId)
                    Timber.tag("PlaybackRecovery").i(
                        "Stream recovery budget reset after sustained playback id=%s",
                        mediaId,
                    )
                } else {
                    healthyResetSelection = null
                }
                healthyResetJob = null
            }
    }

    fun cancelHealthyReset() {
        healthyResetJob?.cancel()
        healthyResetJob = null
        healthyResetSelection = null
    }

    fun resetFailureGuard() {
        cancelHealthyReset()
        failureGuard.reset()
    }

    fun recordTerminalFailure(
        mediaId: String?,
        autoSkipEnabled: Boolean,
    ): TerminalPlaybackDecision {
        cancelHealthyReset()
        val wasOpen = failureGuard.isOpen
        val mayAutoSkip = failureGuard.recordFailure(mediaId)
        return TerminalPlaybackDecision(
            action =
                if (mayAutoSkip && autoSkipEnabled) {
                    TerminalPlaybackAction.SKIP
                } else {
                    TerminalPlaybackAction.STOP
                },
            circuitOpenedNow = !wasOpen && failureGuard.isOpen,
            mayAutoSkip = mayAutoSkip,
            failureCount = failureGuard.failureCount,
            circuitOpen = failureGuard.isOpen,
        )
    }

    fun cancelTransientWork() {
        cancelNetworkRecovery()
        cancelHealthyReset()
    }
}


/** Traverse only the supplied queue order; stop on repeats and invalid indices. */
internal fun nextErrorQueueIndex(
    currentIndex: Int,
    itemCount: Int,
    next: (Int) -> Int,
    unavailable: (Int) -> Boolean,
): Int? {
    if (currentIndex !in 0 until itemCount) return null
    val visited = hashSetOf(currentIndex)
    var index = next(currentIndex)
    while (index in 0 until itemCount && visited.add(index)) {
        if (!unavailable(index)) return index
        index = next(index)
    }
    return null
}
