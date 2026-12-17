// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.DeadObjectException
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.PowerManager
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructStat
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

// Shared, non-queuing admission for the three local diagnostics only.
internal class QuickJsDiagnosticAdmission {
    private val mutex = Mutex()

    suspend fun tryRun(block: suspend () -> Unit): Boolean {
        if (!mutex.tryLock()) return false
        try {
            currentCoroutineContext().ensureActive()
            block()
            return true
        } finally {
            mutex.unlock()
        }
    }
}

// A bind attempt owns a connection even when Android returns false or throws
// SecurityException. Release exactly once, including on coroutine cancellation.
// This helper runs on the caller's dispatcher; release must not suspend.
internal suspend fun <T> withQuickJsDiagnosticBinding(
    bind: () -> Boolean,
    release: () -> Unit,
    onReleaseFailure: (Exception) -> Unit,
    block: suspend (Boolean) -> T,
): T {
    currentCoroutineContext().ensureActive()
    try {
        val bound = try {
            bind()
        } catch (_: SecurityException) {
            false
        }
        return block(bound)
    } finally {
        try {
            release()
        } catch (error: Exception) {
            onReleaseFailure(error)
        }
    }
}

// A snapshot contains only metadata of the locally generated empty canary.
internal data class QuickJsCanaryIdentity(
    val device: Long, val inode: Long, val uid: Int, val size: Long,
    val links: Long, val permissions: Int, val regular: Boolean,
) {
    fun validFor(owner: Int): Boolean =
        uid == owner && size == 0L && links == 1L &&
            permissions == 384 && regular // 0600, no special permission bits

    fun matches(other: QuickJsCanaryIdentity?, owner: Int): Boolean =
        validFor(owner) && other == this
}

// Advisory thermal status is sampled only at explicit diagnostic boundaries.
// Unknown status (older OS or unavailable service) does not assert a temperature.
internal fun quickJsDiagnosticThermalAllows(status: Int?): Boolean =
    status == null || status < PowerManager.THERMAL_STATUS_SEVERE

internal object QuickJsIsolatedProbe {
    const val AVAILABLE = true
    private const val BIND_TIMEOUT_MS = 12_000L
    private val diagnosticsAdmission = QuickJsDiagnosticAdmission()

    private suspend fun runExclusive(busyMessage: String, block: suspend () -> Unit) {
        if (!diagnosticsAdmission.tryRun(block)) {
            Timber.tag("AudioConfig").i(busyMessage)
        }
    }

    internal enum class Failure {
        NONE, UNSUPPORTED_DEVICE, MANIFEST_INVALID, CANARY_INVALID, CANARY_CHANGED, BIND_FAILED,
        SEND_FAILED, WORKER_DIED, DISCONNECTED, BINDING_DIED, NULL_BINDING, TIMEOUT,
        INCOMPLETE_GATE, WATCHDOG_NOT_CONFIRMED, WATCHDOG_REJECTED, CLEANUP_FAILED
    }

    internal data class Result(
        val passed: Boolean, val flags: Int = 0, val metrics: LongArray? = null,
        val isolationStatus: Int = QuickJsProbeProtocol.NOT_CHECKED,
        val failure: Failure = if (passed) Failure.NONE else Failure.INCOMPLETE_GATE,
        val prefetchMask: Int? = null,
    )

    // Verify the installed, merged manifest before starting even a diagnostic
    // worker. The worker's own Process.isIsolated check remains independent.
    @Suppress("DEPRECATION")
    private fun hasIsolatedPrivateService(context: Context): Boolean {
        return try {
            val component = ComponentName(context, QuickJsIsolatedService::class.java)
            val info = context.packageManager.getServiceInfo(component, 0)
            info.enabled && !info.exported &&
                info.packageName == context.packageName &&
                info.applicationInfo.uid == Process.myUid() &&
                (info.flags and ServiceInfo.FLAG_ISOLATED_PROCESS) != 0
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun canaryIdentity(stat: StructStat): QuickJsCanaryIdentity =
        QuickJsCanaryIdentity(
            stat.st_dev, stat.st_ino, stat.st_uid, stat.st_size, stat.st_nlink,
            stat.st_mode and 0xfff, OsConstants.S_ISREG(stat.st_mode),
        )

    private fun canaryAtPath(file: File): QuickJsCanaryIdentity? =
        try {
            // Do not follow a replacement symbolic link.
            canaryIdentity(Os.lstat(file.path))
        } catch (_: ErrnoException) {
            null
        } catch (_: SecurityException) {
            null
        }

    private suspend fun selfTest(context: Context, watchdogTest: Boolean = false): Result = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return@withContext Result(false, failure = Failure.UNSUPPORTED_DEVICE)
        }
        if (!hasIsolatedPrivateService(context)) {
            return@withContext Result(false, failure = Failure.MANIFEST_INVALID)
        }
        val root = context.applicationInfo.dataDir
            ?: return@withContext Result(false, failure = Failure.CANARY_INVALID)
        val canary = try {
            File.createTempFile(QuickJsProbeProtocol.CANARY_PREFIX, ".tmp", File(root))
        } catch (_: IOException) {
            return@withContext Result(false, failure = Failure.CANARY_INVALID)
        } catch (_: SecurityException) {
            return@withContext Result(false, failure = Failure.CANARY_INVALID)
        }
        var cleanupFailed = false
        fun markCleanupFailure() {
            cleanupFailed = true
            Timber.tag("AudioConfig").w("quickjs-canary-cleanup-failed")
        }
        suspend fun inspectAndProbe(): Result {
            if (!QuickJsProbeProtocol.validCanaryName(canary.name)) {
                return Result(false, failure = Failure.CANARY_INVALID)
            }
            val fd = try {
                Os.open(canary.path, OsConstants.O_RDONLY or OsConstants.O_CLOEXEC or
                    OsConstants.O_NOFOLLOW or OsConstants.O_NONBLOCK, 0)
            } catch (_: ErrnoException) {
                return Result(false, failure = Failure.CANARY_INVALID)
            } catch (_: SecurityException) {
                return Result(false, failure = Failure.CANARY_INVALID)
            }
            try {
                val owner = Process.myUid()
                val before = try {
                    // Refuse unexpected file types or ownership before changing permissions.
                    val initial = canaryIdentity(Os.fstat(fd))
                    if (!initial.regular || initial.uid != owner ||
                        initial.size != 0L || initial.links != 1L
                    ) return Result(false, failure = Failure.CANARY_INVALID)
                    Os.fchmod(fd, 384)
                    canaryIdentity(Os.fstat(fd))
                } catch (_: ErrnoException) {
                    return Result(false, failure = Failure.CANARY_INVALID)
                } catch (_: SecurityException) {
                    return Result(false, failure = Failure.CANARY_INVALID)
                }
                if (!before.matches(canaryAtPath(canary), owner)) {
                    return Result(false, failure = Failure.CANARY_INVALID)
                }
                val nonce = ByteArray(QuickJsProbeProtocol.NONCE_BYTES).also { SecureRandom().nextBytes(it) }
                val result = bindAndProbe(context, canary.name, QuickJsProbeProtocol.directoryIdentity(root), nonce, watchdogTest)
                // Keep the original descriptor open until after the reply so its
                // inode cannot be recycled during the probe. Check metadata, not content.
                val descriptorAfter = try {
                    canaryIdentity(Os.fstat(fd))
                } catch (_: ErrnoException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
                return if (!before.matches(descriptorAfter, owner) ||
                    !before.matches(canaryAtPath(canary), owner)
                ) Result(false, failure = Failure.CANARY_CHANGED) else result
            } finally {
                try {
                    Os.close(fd)
                } catch (_: ErrnoException) {
                    markCleanupFailure()
                }
            }
        }
        val result = try {
            inspectAndProbe()
        } finally {
            try {
                if (!canary.delete()) markCleanupFailure()
            } catch (_: SecurityException) {
                markCleanupFailure()
            }
        }
        if (cleanupFailed && result.passed) Result(false, failure = Failure.CLEANUP_FAILED)
        else result
    }

    private data class ReplyPayload(
        val isolationStatus: Int, val metrics: LongArray?, val keys: Set<String>,
        val localRecord: ByteArray?,
    )

    private suspend fun bindAndProbe(
        context: Context, canaryName: String, directoryId: ByteArray, nonce: ByteArray,
        watchdogTest: Boolean,
    ): Result = withContext(Dispatchers.Main.immediate) {
        val answer = CompletableDeferred<Result>()
        val mainHandler = Handler(Looper.getMainLooper())
        var workerBinder: IBinder? = null
        var deathLinked = false
        var armedAt: Long? = null
        var armedStatus = QuickJsProbeProtocol.NOT_CHECKED
        // Only the death of the actual bound Binder can satisfy the watchdog
        // test. Disconnect, timeout and null binding are not evidence of death.
        val deathRecipient = IBinder.DeathRecipient {
            val observedAt = SystemClock.elapsedRealtime()
            mainHandler.post {
                if (!answer.isCompleted) {
                    if (!watchdogTest) {
                        answer.complete(Result(false, failure = Failure.WORKER_DIED))
                        return@post
                    }
                    val confirmed =
                        QuickJsProbeProtocol.watchdogDeathInWindow(armedAt, observedAt)
                    answer.complete(Result(
                        confirmed,
                        isolationStatus = armedStatus,
                        failure = if (confirmed) Failure.NONE else Failure.WATCHDOG_NOT_CONFIRMED,
                    ))
                }
            }
        }
        val callback = Messenger(Handler(Looper.getMainLooper()) { response ->
            // Android supplies sendingUid for Messenger messages. Do not trust
            // a claimed UID without comparing it with the Binder identity.
            val expectedType = if (watchdogTest) {
                response.what == QuickJsProbeProtocol.WATCHDOG_ARMED ||
                    response.what == QuickJsProbeProtocol.RESPONSE
            } else response.what == QuickJsProbeProtocol.RESPONSE
            val verifiedSender = expectedType &&
                QuickJsProbeProtocol.validReplySender(response.sendingUid, response.arg2, Process.myUid())
            if (workerBinder != null && verifiedSender && response.obj == null &&
                response.replyTo == null && !answer.isCompleted
            ) {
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
                    ReplyPayload(
                        status, data.getLongArray(QuickJsProbeProtocol.METRICS), data.keySet().toSet(),
                        data.getByteArray(QuickJsProbeProtocol.LOCAL_RECORD),
                    )
                }.getOrNull() ?: return@Handler true
                val (isolationStatus, metrics, keys, localRecord) = payload
                if (watchdogTest) {
                    // An authenticated, nonce-matched failure is terminal, never
                    // watchdog success. Do not wait for a death that was not armed.
                    if (QuickJsProbeProtocol.validWatchdogRejection(
                            response.what, response.arg1, isolationStatus, keys, metrics,
                        )
                    ) {
                        answer.complete(Result(
                            false, isolationStatus = isolationStatus,
                            failure = Failure.WATCHDOG_REJECTED,
                        ))
                        return@Handler true
                    }
                    if (armedAt == null && metrics == null &&
                        QuickJsProbeProtocol.validWatchdogReady(response.what, response.arg1, isolationStatus)
                    ) {
                        armedStatus = isolationStatus
                        armedAt = SystemClock.elapsedRealtime()
                    }
                    return@Handler true
                }
                val passed = QuickJsProbeProtocol.validDiagnosticResult(
                    response.what, response.arg1, response.sendingUid, response.arg2, Process.myUid(),
                    keys, isolationStatus, metrics, localRecord,
                )
                answer.complete(Result(
                    passed,
                    response.arg1,
                    metrics?.takeIf { passed },
                    isolationStatus,
                    // Only inspect the exact, authenticated v4 record once all gates pass.
                    prefetchMask = if (passed) checkNotNull(localRecord).takeLast(
                        QuickJsPrefetchPolicy.CANONICAL.length
                    ).toByteArray().decodeToString().substringBefore(',').toIntOrNull() else null,
                ))
            }
            true
        })
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (answer.isCompleted || workerBinder != null) return
                workerBinder = service
                try {
                    // Observe unexpected worker death during ordinary probes as well.
                    service.linkToDeath(deathRecipient, 0)
                    deathLinked = true
                    val requestType = if (watchdogTest) QuickJsProbeProtocol.WATCHDOG_REQUEST else QuickJsProbeProtocol.REQUEST
                    Messenger(service).send(Message.obtain(null, requestType).apply {
                        replyTo = callback
                        data = Bundle().apply {
                            putString(QuickJsProbeProtocol.CANARY_NAME, canaryName)
                            putByteArray(QuickJsProbeProtocol.DIRECTORY_ID, directoryId)
                            putByteArray(QuickJsProbeProtocol.NONCE, nonce)
                        }
                    })
                } catch (_: DeadObjectException) {
                    answer.complete(Result(false, failure = Failure.WORKER_DIED))
                } catch (_: Exception) {
                    answer.complete(Result(false, failure = Failure.SEND_FAILED))
                }
            }

            override fun onServiceDisconnected(name: ComponentName) {
                if (!watchdogTest) answer.complete(Result(false, failure = Failure.DISCONNECTED))
            }
            override fun onBindingDied(name: ComponentName) {
                if (!watchdogTest) answer.complete(Result(false, failure = Failure.BINDING_DIED))
            }
            override fun onNullBinding(name: ComponentName) {
                answer.complete(Result(false, failure = Failure.NULL_BINDING))
            }
        }
        var cleanupFailed = false
        val result = withQuickJsDiagnosticBinding(
            bind = {
                context.bindService(
                    Intent(context, QuickJsIsolatedService::class.java),
                    connection, Context.BIND_AUTO_CREATE or Context.BIND_NOT_FOREGROUND,
                )
            },
            release = {
                answer.cancel()
                try {
                    if (deathLinked) workerBinder?.unlinkToDeath(deathRecipient, 0)
                } finally {
                    // Even an unlink failure must not prevent releasing the connection.
                    context.unbindService(connection)
                }
            },
            onReleaseFailure = {
                cleanupFailed = true
                Timber.tag("AudioConfig").w("quickjs-binding-cleanup-failed")
            },
        ) { bound ->
            if (bound) {
                withTimeoutOrNull(BIND_TIMEOUT_MS) { answer.await() }
                    ?: Result(false, failure = Failure.TIMEOUT)
            } else Result(false, failure = Failure.BIND_FAILED)
        }
        // Cleanup failures must never produce a passing diagnostic. Preserve
        // the original failure if the operation had already failed.
        if (cleanupFailed && result.passed) Result(false, failure = Failure.CLEANUP_FAILED)
        else result
    }

    private fun thermalStatus(context: Context): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return try {
            context.getSystemService(PowerManager::class.java)?.currentThermalStatus
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun thermalAllowsDiagnostic(context: Context, phase: String): Boolean {
        val status = thermalStatus(context)
        val allowed = quickJsDiagnosticThermalAllows(status)
        Timber.tag("AudioConfig").i(
            "quickjs-thermal phase=%s status=%s allowed=%s",
            phase, status?.toString() ?: "unknown", allowed,
        )
        return allowed
    }

    // Explicit diagnostics only. The worker's independent hard deadline remains.
    // Compare scheduling policy only; no resolution, network call or prefetch is issued.
    // The service has exited before the first player sample is read.
    suspend fun monitorPrefetch(context: Context, player: androidx.media3.common.Player,
        update: (Int,Int,Int,Int) -> Unit): String {
        var outcome = "BUSY"
        diagnosticsAdmission.tryRun {
            if (!thermalAllowsDiagnostic(context, "prefetch")) { outcome = "THERMAL"; return@tryRun }
            val check = selfTest(context.applicationContext)
            val mask = check.prefetchMask
            if (!check.passed || mask == null) { outcome = check.failure.name; return@tryRun }
            withContext(Dispatchers.Main.immediate) {
                var active = 0
                var ready = 0
                var mismatches = 0
                for (step in 1..60) {
                    currentCoroutineContext().ensureActive()
                    val pos = player.currentPosition.coerceAtLeast(0)
                    val playing = player.isPlaying
                    val video = player.currentTracks.isTypeSelected(androidx.media3.common.C.TRACK_TYPE_VIDEO)
                    val result = QuickJsPrefetchPolicy.compare(mask, playing, video, pos, player.duration,
                        (player.bufferedPosition.coerceAtLeast(0) - pos).coerceAtLeast(0))
                    if (playing && !video) active++
                    if (result.eligible && result.waitMs == 0L) ready++
                    if (!result.matches) mismatches++
                    update(step,active,ready,mismatches)
                    if (step < 60) delay(500)
                }
                outcome = when {
                    mismatches > 0 -> "MISMATCH"
                    active == 0 -> "NO_AUDIO"
                    else -> "PASS"
                }
                Timber.tag("AudioConfig").i(
                    "quickjs-prefetch result=%s samples=60 active=%d ready=%d mismatches=%d",
                    outcome, active, ready, mismatches)
            }
        }
        return outcome
    }

    suspend fun logSelfTest(context: Context) = runDiagnostics(context, watchdogRegression = false)

    // Explicit experimental test entrypoint, not called from application startup.
    internal suspend fun logWatchdogRegression(context: Context) =
        runDiagnostics(context, watchdogRegression = true)

    // Bounded manual diagnostic only. No playback, external input or startup work.
    internal suspend fun logLifecycleStress(context: Context) = runExclusive("quickjs-stress skipped reason=busy") {
        val cycles = 12
        var completed = 0
        var thermalStopped = false
        val started = SystemClock.elapsedRealtime()
        try {
            val appContext = context.applicationContext
            val finished = withTimeoutOrNull(180_000L) {
                Timber.tag("AudioConfig").i("quickjs-stress-start cycles=%d", cycles)
                repeat(cycles) { index ->
                    // Give Android time to release the previous binding. A reused
                    // consumed service cannot pass a new request; never retry it silently.
                    if (index != 0) delay(750L)
                    currentCoroutineContext().ensureActive()
                    if (!thermalAllowsDiagnostic(appContext, "stress-cycle")) {
                        thermalStopped = true
                        return@withTimeoutOrNull false
                    }
                    val cycleStart = SystemClock.elapsedRealtime()
                    val result = selfTest(appContext)
                    val m = result.metrics
                    if (!result.passed || !QuickJsProbeProtocol.validMetrics(m) || m == null) {
                        Timber.tag("AudioConfig").w(
                            "quickjs-stress-cycle index=%d passed=false flags=%d reason=%s",
                            index + 1, result.flags, result.failure.name,
                        )
                        return@withTimeoutOrNull false
                    }
                    completed++
                    Timber.tag("AudioConfig").i(
                        "quickjs-stress-cycle index=%d passed=true elapsedMs=%d pssBeforeKiB=%d pssAfterKiB=%d nativeBeforeBytes=%d nativeAfterBytes=%d initNs=%d eval10Ns=%d cpuMs=%d",
                        index + 1, SystemClock.elapsedRealtime() - cycleStart,
                        m[3], m[4], m[5], m[6], m[0], m[1], m[2],
                    )
                }
                true
            }
            Timber.tag("AudioConfig").i(
                "quickjs-stress-end passed=%s completed=%d expected=%d elapsedMs=%d reason=%s",
                finished == true, completed, cycles, SystemClock.elapsedRealtime() - started,
                when {
                    thermalStopped -> "THERMAL_STOP"
                    finished == true -> "NONE"
                    finished == null -> "TIMEOUT"
                    else -> "CYCLE_FAILED"
                },
            )
        } catch (cancelled: CancellationException) {
            Timber.tag("AudioConfig").i("quickjs-stress-cancelled completed=%d expected=%d", completed, cycles)
            throw cancelled
        } catch (error: Exception) {
            Timber.tag("AudioConfig").w("quickjs-stress-failed completed=%d type=%s", completed, error.javaClass.simpleName)
        }
    }

    private suspend fun runDiagnostics(context: Context, watchdogRegression: Boolean) =
        runExclusive("quickjs-diagnostics skipped reason=busy") {
            try {
                val appContext = context.applicationContext
                if (!thermalAllowsDiagnostic(appContext, "start")) {
                    Timber.tag("AudioConfig").i("quickjs-diagnostics skipped reason=thermal")
                    return@runExclusive
                }
                if (watchdogRegression) {
                    val started = System.nanoTime()
                    val watchdog = selfTest(appContext, watchdogTest = true)
                    Timber.tag("AudioConfig").i(
                        "quickjs-watchdog-death passed=%s elapsedMs=%d canaryStatus=%d reason=%s",
                        watchdog.passed, (System.nanoTime() - started) / 1_000_000L,
                        watchdog.isolationStatus, watchdog.failure.name,
                    )
                    if (!watchdog.passed) return@runExclusive
                    if (!thermalAllowsDiagnostic(appContext, "watchdog-recovery")) {
                        Timber.tag("AudioConfig").i("quickjs-watchdog-recovery skipped reason=thermal")
                        return@runExclusive
                    }
                }
                val restartStarted = System.nanoTime()
                val result = selfTest(appContext)
                if (watchdogRegression) {
                    Timber.tag("AudioConfig").i(
                        "quickjs-watchdog-recovery passed=%s elapsedMs=%d",
                        result.passed, (System.nanoTime() - restartStarted) / 1_000_000L,
                    )
                }
                Timber.tag("AudioConfig").i(
                    "quickjs-isolated-probe passed=%s flags=%d expected=%d elapsedMs=%d canaryStatus=%d reason=%s",
                    result.passed, result.flags, QuickJsProbeProtocol.EXPECTED,
                    (System.nanoTime() - restartStarted) / 1_000_000L, result.isolationStatus, result.failure.name,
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

    // Called only from an explicit button. One admission for the whole run:
    // baseline, actual binder death, recovery and 12 fresh service lifetimes.
    internal suspend fun qualifyCandidate(context: Context, progress: (Int) -> Unit): String {
        var verdict = "BUSY"
        val app = context.applicationContext
        val admitted = diagnosticsAdmission.tryRun {
            val started = SystemClock.elapsedRealtime()
            var completed = 0
            try {
                verdict = withTimeoutOrNull(210_000L) {
                    runCandidateSteps(
                        ready = { thermalAllowsDiagnostic(app, "qualification") },
                        pause = { delay(750L) },
                        run = { watchdog ->
                            val start = SystemClock.elapsedRealtime()
                            val result = selfTest(app,watchdog)
                            val metrics = result.metrics
                            Timber.tag("AudioConfig").i(
                                "quickjs-qualification step=%d watchdog=%s passed=%s flags=%d elapsedMs=%d reason=%s",
                                completed + 1, watchdog, result.passed, result.flags,
                                SystemClock.elapsedRealtime() - start, result.failure.name,
                            )
                            if (metrics != null && QuickJsProbeProtocol.validMetrics(metrics)) {
                                Timber.tag("AudioConfig").i(
                                    "quickjs-qualification initNs=%d eval10Ns=%d cpuMs=%d pssBeforeKiB=%d pssAfterKiB=%d nativeBeforeBytes=%d nativeAfterBytes=%d",
                                    metrics[0], metrics[1], metrics[2], metrics[3], metrics[4], metrics[5], metrics[6],
                                )
                            }
                            result
                        },
                        completed = { count ->
                            completed = count
                            progress(count)
                        },
                    )
                } ?: "TIMEOUT"
            } catch (cancelled: CancellationException) {
                Timber.tag("AudioConfig").i("quickjs-qualification cancelled completed=%d",completed)
                throw cancelled
            } catch (_: Exception) {
                verdict = "EXCEPTION"
            }
            Timber.tag("AudioConfig").i(
                "quickjs-qualification result=%s completed=%d expected=15 elapsedMs=%d",
                verdict, completed, SystemClock.elapsedRealtime() - started,
            )
        }
        return if (admitted) verdict else "BUSY"
    }

    internal suspend fun runCandidateSteps(
        ready: () -> Boolean,
        pause: suspend () -> Unit,
        run: suspend (Boolean) -> Result,
        completed: (Int) -> Unit,
    ): String {
        repeat(15) { index ->
            currentCoroutineContext().ensureActive()
            if (index != 0) pause()
            if (!ready()) return "THERMAL_STOP"
            val watchdog = index == 1
            val result = run(watchdog)
            currentCoroutineContext().ensureActive()
            if (!result.passed) return result.failure.name
            if (!QuickJsProbeProtocol.canaryDenied(result.isolationStatus)) return "ISOLATION"
            if (!watchdog && (result.flags != QuickJsProbeProtocol.EXPECTED ||
                    !QuickJsProbeProtocol.validMetrics(result.metrics))) return "INCOMPLETE_GATE"
            completed(index + 1)
        }
        return "PASS"
    }
}
