// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

internal object QuickJsIsolatedProbe {
    private const val BIND_TIMEOUT_MS = 12_000L

    internal data class Result(val passed: Boolean, val flags: Int = 0, val metrics: LongArray? = null)

    internal suspend fun selfTest(context: Context): Result = withContext(Dispatchers.Main.immediate) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@withContext Result(false)
        val answer = CompletableDeferred<Result>()
        val callback = Messenger(Handler(Looper.getMainLooper()) { response ->
            // Android supplies sendingUid for Messenger messages. Do not trust
            // a claimed UID without comparing it with the Binder identity.
            val verifiedSender = response.what == QuickJsProbeProtocol.RESPONSE &&
                response.sendingUid == response.arg2 && response.arg2 > 0 && response.arg2 != Process.myUid()
            if (verifiedSender) {
                val metrics = runCatching {
                    response.peekData()?.getLongArray(QuickJsProbeProtocol.METRICS)
                }.getOrNull()
                val validMetrics = QuickJsProbeProtocol.validMetrics(metrics)
                answer.complete(Result(
                    QuickJsProbeProtocol.validReply(response.what, response.arg1, response.arg2, Process.myUid()) &&
                        validMetrics,
                    response.arg1,
                    metrics?.takeIf { validMetrics },
                ))
            }
            true
        })
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (answer.isCompleted) return
                try {
                    Messenger(service).send(Message.obtain(null, QuickJsProbeProtocol.REQUEST).apply {
                        replyTo = callback
                    })
                } catch (_: Exception) {
                    answer.complete(Result(false))
                }
            }

            override fun onServiceDisconnected(name: ComponentName) { answer.complete(Result(false)) }
            override fun onBindingDied(name: ComponentName) { answer.complete(Result(false)) }
            override fun onNullBinding(name: ComponentName) { answer.complete(Result(false)) }
        }
        var bound = false
        try {
            bound = context.bindService(
                Intent(context, QuickJsIsolatedService::class.java),
                connection, Context.BIND_AUTO_CREATE or Context.BIND_NOT_FOREGROUND,
            )
            if (bound) withTimeoutOrNull(BIND_TIMEOUT_MS) { answer.await() } ?: Result(false)
            else Result(false)
        } finally {
            answer.cancel()
            if (bound) runCatching { context.unbindService(connection) }
        }
    }

    suspend fun logSelfTest(context: Context) {
        val started = System.nanoTime()
        try {
            val result = selfTest(context.applicationContext)
            Timber.tag("AudioConfig").i(
                "quickjs-isolated-probe passed=%s flags=%d expected=%d elapsedMs=%d",
                result.passed, result.flags, QuickJsProbeProtocol.EXPECTED,
                (System.nanoTime() - started) / 1_000_000L,
            )
            result.metrics?.let { m ->
                Timber.tag("AudioConfig").i(
                    "quickjs-metrics-v1 warmRuntimeInitNs=%d eval10Ns=%d processCpuMs=%d pssBeforeKiB=%d pssAfterKiB=%d nativeBeforeBytes=%d nativeAfterBytes=%d",
                    m[0], m[1], m[2], m[3], m[4], m[5], m[6],
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Timber.tag("AudioConfig").w("quickjs-isolated-probe failed type=%s", error.javaClass.simpleName)
        }
    }
}
