// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import android.content.Context

/** Production builds have no QuickJS code or JNI dependency. */
internal object QuickJsIsolatedProbe {
    const val AVAILABLE = false

    @Suppress("UNUSED_PARAMETER")
    suspend fun monitorPrefetch(context: Context, player: androidx.media3.common.Player,
        update: (Int,Int,Int,Int) -> Unit): String = "UNAVAILABLE"

    @Suppress("UNUSED_PARAMETER")
    suspend fun logSelfTest(context: Context) = Unit

    @Suppress("UNUSED_PARAMETER")
    suspend fun logWatchdogRegression(context: Context) = Unit

    @Suppress("UNUSED_PARAMETER")
    suspend fun logLifecycleStress(context: Context) = Unit

    @Suppress("UNUSED_PARAMETER")
    suspend fun qualifyCandidate(context: Context, progress: (Int) -> Unit): String = "UNAVAILABLE"
}
