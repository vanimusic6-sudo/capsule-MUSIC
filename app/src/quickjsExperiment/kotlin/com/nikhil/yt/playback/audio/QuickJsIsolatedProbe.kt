// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

internal object QuickJsIsolatedProbe {
    const val AVAILABLE = true
    private const val BIND_TIMEOUT_MS = 12_000L

    internal data class Result(
        val passed: Boolean, val flags: Int = 0, val metrics: LongArray? = null,
        val isolationStatus: Int = QuickJsProbeProtocol.NOT_CHECKED,
    )

    internal suspend fun selfTest(context: Context, watchdogTest: Boolean = false): Result = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return@withContext Result(false)
        val root = context.applicationInfo.dataDir ?: return@withContext Result(false)
        val canary = File.createTempFile(QuickJsProbeProtocol.CANARY_PREFIX, ".tmp", File(root))
        try {
            if (!QuickJsProbeProtocol.validCanaryName(canary.name)) return@withContext Result(false)
            Os.chmod(canary.path, 384) // 0600: only the app UID can read the empty file.
            val fd = Os.open(canary.path, OsConstants.O_RDONLY or OsConstants.O_CLOEXEC, 0)
            val before = try { Os.fstat(fd) } finally { Os.close(fd) }
            if (before.st_size != 0L || before.st_uid != Process.myUid()) return@withContext Result(false)
            val nonce = ByteArray(QuickJsProbeProtocol.NONCE_BYTES).also { SecureRandom().nextBytes(it) }
            val result = bindAndProbe(context, canary.name, QuickJsProbeProtocol.directoryIdentity(root), nonce, watchdogTest)
            val after = Os.stat(canary.path)
            // ENOENT in the worker is evidence only when the same canary
            // remains present in the normal app namespace throughout the test.
            if (after.st_dev != before.st_dev || after.st_ino != before.st_ino ||
                after.st_size != 0L || after.st_uid != before.st_uid
            ) Result(false) else result
        } finally {
            if (!canary.delete()) Timber.tag("AudioConfig").w("quickjs-canary-cleanup-failed")
        }
    }

    private suspend fun bindAndProbe(
        context: Context, canaryName: String, directoryId: ByteArray, nonce: ByteArray,
        watchdogTest: Boolean,
    ): Result = withContext(Dispatchers.Main.immediate) {
        val answer = CompletableDeferred<Result>()
        val mainHandler = Handler(Looper.getMainLooper())
        var workerBinder: IBinder? = null
        var armedAt: Long? = null
        var armedStatus = QuickJsProbeProtocol.NOT_CHECKED
        // Only the death of the actual bound Binder can satisfy the watchdog
        // test. Disconnect, timeout and null binding are not evidence of death.
        val deathRecipient = IBinder.DeathRecipient {
            val observedAt = SystemClock.elapsedRealtime()
            mainHandler.post {
                if (!answer.isCompleted) {
                    answer.complete(Result(
                        watchdogTest && QuickJsProbeProtocol.watchdogDeathInWindow(armedAt, observedAt),
                        isolationStatus = armedStatus,
                    ))
                }
            }
        }
        val callback = Messenger(Handler(Looper.getMainLooper()) { response ->
            // Android supplies sendingUid for Messenger messages. Do not trust
            // a claimed UID without comparing it with the Binder identity.
            val expectedType = if (watchdogTest) QuickJsProbeProtocol.WATCHDOG_ARMED else QuickJsProbeProtocol.RESPONSE
            val verifiedSender = response.what == expectedType &&
                response.sendingUid == response.arg2 && response.arg2 > 0 && response.arg2 != Process.myUid()
            if (verifiedSender && response.obj == null && response.replyTo == null && !answer.isCompleted) {
                // A fresh unpredictable challenge binds this result to this request.
                // Never deserialize arbitrary script results or host objects.
                val payload = runCatching {
                    val data = response.peekData() ?: return@runCatching null
                    if (data.hasFileDescriptors() || !QuickJsProbeProtocol.validReplyKeys(data.keySet()) ||
                        !QuickJsProbeProtocol.matchesNonce(nonce, data.getByteArray(QuickJsProbeProtocol.NONCE))
                    ) return@runCatching null
                    if (watchdogTest && data.keySet() != setOf(QuickJsProbeProtocol.ISOLATION_STATUS, QuickJsProbeProtocol.NONCE)) {
                        return@runCatching null
                    }
                    val status = data.getInt(QuickJsProbeProtocol.ISOLATION_STATUS, QuickJsProbeProtocol.NOT_CHECKED)
                    status to data.getLongArray(QuickJsProbeProtocol.METRICS)
                }.getOrNull() ?: return@Handler true
                val (isolationStatus, metrics) = payload
                if (watchdogTest) {
                    if (armedAt == null && metrics == null &&
                        QuickJsProbeProtocol.validWatchdogReady(response.what, response.arg1, isolationStatus)
                    ) {
                        armedStatus = isolationStatus
                        armedAt = SystemClock.elapsedRealtime()
                    }
                    return@Handler true
                }
                val validMetrics = QuickJsProbeProtocol.validMetrics(metrics)
                answer.complete(Result(
                    QuickJsProbeProtocol.validReply(response.what, response.arg1, response.arg2, Process.myUid()) &&
                        validMetrics && QuickJsProbeProtocol.canaryDenied(isolationStatus),
                    response.arg1,
                    metrics?.takeIf { validMetrics },
                    isolationStatus,
                ))
            }
            true
        })
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (answer.isCompleted || workerBinder != null) return
                workerBinder = service
                try {
                    if (watchdogTest) service.linkToDeath(deathRecipient, 0)
                    val requestType = if (watchdogTest) QuickJsProbeProtocol.WATCHDOG_REQUEST else QuickJsProbeProtocol.REQUEST
                    Messenger(service).send(Message.obtain(null, requestType).apply {
                        replyTo = callback
                        data = Bundle().apply {
                            putString(QuickJsProbeProtocol.CANARY_NAME, canaryName)
                            putByteArray(QuickJsProbeProtocol.DIRECTORY_ID, directoryId)
                            putByteArray(QuickJsProbeProtocol.NONCE, nonce)
                        }
                    })
                } catch (_: Exception) {
                    answer.complete(Result(false))
                }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                if (!watchdogTest) answer.complete(Result(false))
            }
            override fun onBindingDied(name: ComponentName) {
                if (!watchdogTest) answer.complete(Result(false))
            }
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
            if (watchdogTest) runCatching { workerBinder?.unlinkToDeath(deathRecipient, 0) }
            if (bound) runCatching { context.unbindService(connection) }
        }
    }

    suspend fun logSelfTest(context: Context) {
        val started = System.nanoTime()
        try {
            val appContext = context.applicationContext
            val watchdog = selfTest(appContext, watchdogTest = true)
            Timber.tag("AudioConfig").i(
                "quickjs-watchdog-death passed=%s elapsedMs=%d canaryStatus=%d",
                watchdog.passed, (System.nanoTime() - started) / 1_000_000L, watchdog.isolationStatus,
            )
            // Do not launch another worker if termination was not confirmed.
            if (!watchdog.passed) return
            val restartStarted = System.nanoTime()
            val result = selfTest(appContext)
            Timber.tag("AudioConfig").i(
                "quickjs-watchdog-recovery passed=%s elapsedMs=%d",
                result.passed, (System.nanoTime() - restartStarted) / 1_000_000L,
            )
            Timber.tag("AudioConfig").i(
                "quickjs-isolated-probe passed=%s flags=%d expected=%d elapsedMs=%d canaryStatus=%d",
                result.passed, result.flags, QuickJsProbeProtocol.EXPECTED,
                (System.nanoTime() - restartStarted) / 1_000_000L, result.isolationStatus,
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
