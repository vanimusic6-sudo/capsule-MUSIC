// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Fixed protocol: accepts only an empty local canary basename and directory fingerprint, never scripts, URLs, credentials, arbitrary paths or bytecode. */
internal object QuickJsProbeProtocol {
    const val REQUEST = 1
    const val RESPONSE = 2
    const val WATCHDOG_REQUEST = 3
    const val WATCHDOG_ARMED = 4
    const val SYNTAX = 1
    const val DEADLINE = 2
    const val MEMORY = 4
    const val ISOLATED = 8
    const val NO_INTERNET = 16
    const val DATA_DIR_DENIED = 32
    const val BENCHMARK = 64
    const val SOURCE_ONLY = 128
    const val RECOVERY = 256
    const val LOCAL_FIXTURES = 512
    const val RUNTIME_REQUIRED = SYNTAX or DEADLINE or MEMORY or SOURCE_ONLY or RECOVERY or LOCAL_FIXTURES
    const val EXPECTED = RUNTIME_REQUIRED or ISOLATED or NO_INTERNET or DATA_DIR_DENIED or BENCHMARK
    const val METRICS = "metrics_v1"
    const val LOCAL_RECORD = "local_fixture_record_v4"
    // Independent golden bytes: big-endian integers and modified UTF-8.
    // Do not generate the expected record with the worker's serializer.
    private val expectedLocalRecord = (
        "00000004000000060100076c6f63616c2d350013d09fd180d0b8d0b2d0b5d18220eda0bcedbc8d00" +
        "0461c08062000b4c6f63616c20747261636b000c4c6f63616c206172746973740002bf200013d09c" +
        "d183d0b7d18bd0bad0b020eda0bcedbc8d0016d098d181d0bfd0bed0bbd0bdd0b8d182d0b5d0bbd1" +
        "8c00000001000000010001f4000000bb800000000200000002001e848000000500000002d0000000" +
        "1e00203533363837303931322c333030302c31323030302c34353030302c3330303030"
    ).chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    fun validLocalRecord(bytes: ByteArray?): Boolean =
        bytes != null && bytes.size == expectedLocalRecord.size &&
            MessageDigest.isEqual(bytes, expectedLocalRecord)
    const val CANARY_NAME = "canary_name_v1"
    const val DIRECTORY_ID = "directory_id_v1"
    const val ISOLATION_STATUS = "canary_status_v1"
    const val NONCE = "nonce_v2"
    const val NONCE_BYTES = 32
    const val WATCHDOG_MS = 8_000L
    const val WATCHDOG_READY_FLAGS = ISOLATED or NO_INTERNET or DATA_DIR_DENIED

    fun validRequestType(what: Int): Boolean = what == REQUEST || what == WATCHDOG_REQUEST

    // Requests carry no scalar arguments; all input is the fixed canary schema.
    fun validRequestHeader(what: Int, arg1: Int, arg2: Int): Boolean =
        validRequestType(what) && arg1 == 0 && arg2 == 0

    fun validReplySender(sendingUid: Int, claimedUid: Int, ownUid: Int): Boolean =
        sendingUid == claimedUid && claimedUid > 0 && claimedUid != ownUid


    fun validWatchdogReady(what: Int, flags: Int, status: Int): Boolean =
        what == WATCHDOG_ARMED && flags == WATCHDOG_READY_FLAGS && canaryDenied(status)

    // Only the closed failure envelope emitted by the worker before completing
    // watchdog execution is accepted here. Identity and nonce are checked by
    // the receiver first. This helper cannot confer a passing verdict.
    fun validWatchdogRejection(
        what: Int, flags: Int, status: Int, keys: Set<String>, metrics: LongArray?,
    ): Boolean =
        what == RESPONSE && metrics == null &&
            keys == setOf(ISOLATION_STATUS, NONCE) &&
            flags in setOf(0, ISOLATED or NO_INTERNET, WATCHDOG_READY_FLAGS) &&
            status in NOT_CHECKED..OTHER_ERROR

    // The acknowledgement is sent just after scheduling the watchdog. A small
    // allowance covers IPC scheduling, but immediate deaths are not a pass.
    fun watchdogDeathInWindow(armedAt: Long?, observedAt: Long): Boolean =
        armedAt != null && armedAt >= 0 && observedAt >= armedAt &&
            observedAt - armedAt in (WATCHDOG_MS - 2_000L)..(WATCHDOG_MS + 3_000L)
    fun validRequestKeys(keys: Set<String>): Boolean =
        keys == setOf(CANARY_NAME, DIRECTORY_ID, NONCE)
    fun validReplyKeys(keys: Set<String>): Boolean =
        keys == setOf(ISOLATION_STATUS, NONCE) ||
            keys == setOf(ISOLATION_STATUS, NONCE, METRICS) ||
            keys == setOf(ISOLATION_STATUS, NONCE, METRICS, LOCAL_RECORD)
    fun matchesNonce(expected: ByteArray, actual: ByteArray?): Boolean =
        expected.size == NONCE_BYTES && actual?.size == NONCE_BYTES && MessageDigest.isEqual(expected, actual)
    const val CANARY_PREFIX = "capsule-quickjs-probe-"
    const val NOT_CHECKED = 0
    const val ACCESS_DENIED = 1
    const val HIDDEN = 2
    const val UNEXPECTED_ACCESS = 3
    const val DIRECTORY_MISMATCH = 4
    const val OTHER_ERROR = 5
    private val canaryPattern = Regex("capsule-quickjs-probe-[A-Za-z0-9_-]{1,64}\\.tmp")
    fun validCanaryName(name: String?): Boolean = name != null && canaryPattern.matches(name)
    fun directoryIdentity(path: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(path.toByteArray(Charsets.UTF_8))
    fun canaryDenied(status: Int): Boolean = status == ACCESS_DENIED || status == HIDDEN
    // init ns, ten evaluations ns, process CPU ms, PSS before/after KiB,
    // native allocated bytes before/after. Samples are not peak usage.
    fun validMetrics(values: LongArray?): Boolean =
        values != null && values.size == 7 && values.all { it >= 0L }

    fun validReply(what: Int, flags: Int, uid: Int, ownUid: Int): Boolean =
        what == RESPONSE && flags == EXPECTED && uid > 0 && uid != ownUid

    // Success requires the full versioned scalar, metadata and track record.
    fun validDiagnosticResult(
        what: Int, flags: Int, sendingUid: Int, claimedUid: Int, ownUid: Int,
        keys: Set<String>, status: Int, metrics: LongArray?, localRecord: ByteArray?,
    ): Boolean =
        validReplySender(sendingUid, claimedUid, ownUid) &&
            validReply(what, flags, claimedUid, ownUid) &&
            keys == setOf(ISOLATION_STATUS, NONCE, METRICS, LOCAL_RECORD) &&
            canaryDenied(status) && validMetrics(metrics) && validLocalRecord(localRecord)

}

class QuickJsIsolatedService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var consumed = false
    private val receiver by lazy {
        Messenger(Handler(Looper.getMainLooper()) { message ->
            val reply = message.replyTo
            if (!QuickJsProbeProtocol.validRequestHeader(message.what, message.arg1, message.arg2) || reply == null ||
                message.obj != null || consumed || message.sendingUid != applicationInfo.uid ||
                message.sendingUid == Process.myUid()
            ) return@Handler true
            val request = runCatching {
                val data = message.peekData() ?: return@runCatching null
                if (data.hasFileDescriptors() || !QuickJsProbeProtocol.validRequestKeys(data.keySet())) return@runCatching null
                val name = data.getString(QuickJsProbeProtocol.CANARY_NAME) ?: return@runCatching null
                val directory = data.getByteArray(QuickJsProbeProtocol.DIRECTORY_ID) ?: return@runCatching null
                val nonce = data.getByteArray(QuickJsProbeProtocol.NONCE) ?: return@runCatching null
                if (!QuickJsProbeProtocol.validCanaryName(name) || directory.size != 32 ||
                    nonce.size != QuickJsProbeProtocol.NONCE_BYTES
                ) return@runCatching null
                Triple(name, directory, nonce)
            }.getOrNull() ?: return@Handler true
            val (canaryName, directoryId, nonce) = request
            val watchdogTest = message.what == QuickJsProbeProtocol.WATCHDOG_REQUEST
            // One valid probe per service instance; rejected messages execute no JS.
            consumed = true
            scope.launch {
                var flags = 0
                var metrics: LongArray? = null
                var localRecord: ByteArray? = null
                var isolationStatus = QuickJsProbeProtocol.NOT_CHECKED
                try {
                    val isolated = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Process.isIsolated()
                    val noInternet = checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED
                    // Fail closed if the manifest/platform is misconfigured.
                    if (isolated && noInternet) {
                        flags = QuickJsProbeProtocol.ISOLATED or QuickJsProbeProtocol.NO_INTERNET
                        isolationStatus = checkCanary(canaryName, directoryId)
                        if (QuickJsProbeProtocol.canaryDenied(isolationStatus)) {
                            flags = flags or QuickJsProbeProtocol.DATA_DIR_DENIED
                            val report = withHardDeadline {
                                if (watchdogTest) {
                                    // The actual independent watchdog is armed.
                                    // Simulate an operation that never completes,
                                    // without executing any native or external JS.
                                    reply.send(Message.obtain(null, QuickJsProbeProtocol.WATCHDOG_ARMED,
                                        flags, Process.myUid()).apply {
                                        data = Bundle().apply {
                                            putInt(QuickJsProbeProtocol.ISOLATION_STATUS, isolationStatus)
                                            putByteArray(QuickJsProbeProtocol.NONCE, nonce)
                                        }
                                    })
                                    awaitCancellation()
                                }
                                val before = memorySample()
                                val cpuStart = Process.getElapsedCpuTime()
                                val selfTest = QuickJsRuntimeProbe.runSelfTest()
                                val runtimeFlags = selfTest.flags
                                if (runtimeFlags != QuickJsProbeProtocol.RUNTIME_REQUIRED) {
                                    runtimeFlags to null
                                } else {
                                    localRecord = checkNotNull(selfTest.record).wireBytes()
                                    val benchmark = QuickJsRuntimeProbe.benchmark()
                                    val cpuMs = Process.getElapsedCpuTime() - cpuStart
                                    val after = memorySample()
                                    runtimeFlags to longArrayOf(
                                        benchmark.initNs, benchmark.evalNs, cpuMs,
                                        before.first, after.first, before.second, after.second,
                                    )
                                }
                            }
                            flags = flags or report.first
                            metrics = report.second
                            if (QuickJsProbeProtocol.validMetrics(metrics) &&
                                QuickJsProbeProtocol.validLocalRecord(localRecord)
                            ) {
                                flags = flags or QuickJsProbeProtocol.BENCHMARK
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: LinkageError) {
                    // Return only a failed bitmask, never native exception data.
                } catch (_: Exception) {
                    // Same fail-closed response.
                }
                runCatching {
                    reply.send(Message.obtain(null, QuickJsProbeProtocol.RESPONSE, flags, Process.myUid()).apply {
                        data = Bundle().apply {
                            putInt(QuickJsProbeProtocol.ISOLATION_STATUS, isolationStatus)
                            putByteArray(QuickJsProbeProtocol.NONCE, nonce)
                            metrics?.let { putLongArray(QuickJsProbeProtocol.METRICS, it) }
                            if (flags == QuickJsProbeProtocol.EXPECTED) {
                                localRecord?.let { putByteArray(QuickJsProbeProtocol.LOCAL_RECORD, it) }
                            }
                        }
                    })
                }
            }
            true
        })
    }

    // Independent OS-process watchdog: the native interrupt hook and coroutine
    // timeout cannot guarantee interruption of every native operation.
    private suspend fun <T> withHardDeadline(block: suspend () -> T): T {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Process.isIsolated())
        val armed = AtomicBoolean(true)
        val executor = Executors.newSingleThreadScheduledExecutor()
        try {
            val alarm = executor.schedule({
                if (armed.compareAndSet(true, false) && Process.isIsolated()) {
                    Process.killProcess(Process.myPid())
                }
            }, QuickJsProbeProtocol.WATCHDOG_MS, TimeUnit.MILLISECONDS)
            try {
                return block()
            } finally {
                armed.set(false)
                alarm.cancel(false)
            }
        } finally {
            armed.set(false)
            executor.shutdownNow()
        }
    }

    private fun checkCanary(name: String, directoryId: ByteArray): Int {
        val root = applicationInfo.dataDir ?: return QuickJsProbeProtocol.DIRECTORY_MISMATCH
        if (!QuickJsProbeProtocol.validCanaryName(name) ||
            !MessageDigest.isEqual(QuickJsProbeProtocol.directoryIdentity(root), directoryId)
        ) return QuickJsProbeProtocol.DIRECTORY_MISMATCH
        // No directory enumeration, data read, or caller-supplied directory.
        return try {
            val fd = Os.open(File(root, name).path, OsConstants.O_RDONLY or OsConstants.O_CLOEXEC, 0)
            Os.close(fd)
            QuickJsProbeProtocol.UNEXPECTED_ACCESS
        } catch (error: ErrnoException) {
            when (error.errno) {
                OsConstants.EACCES, OsConstants.EPERM -> QuickJsProbeProtocol.ACCESS_DENIED
                OsConstants.ENOENT -> QuickJsProbeProtocol.HIDDEN
                else -> QuickJsProbeProtocol.OTHER_ERROR
            }
        }
    }

    private fun memorySample(): Pair<Long, Long> {
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        return info.totalPss.toLong() to Debug.getNativeHeapAllocatedSize()
    }

    override fun onBind(intent: Intent): IBinder? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Process.isIsolated()) receiver.binder
        else null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
