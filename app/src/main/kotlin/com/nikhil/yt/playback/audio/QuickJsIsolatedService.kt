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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Fixed protocol: accepts only an empty local canary basename and directory fingerprint, never scripts, URLs, credentials, arbitrary paths or bytecode. */
internal object QuickJsProbeProtocol {
    const val REQUEST = 1
    const val RESPONSE = 2
    const val SYNTAX = 1
    const val DEADLINE = 2
    const val MEMORY = 4
    const val ISOLATED = 8
    const val NO_INTERNET = 16
    const val DATA_DIR_DENIED = 32
    const val BENCHMARK = 64
    const val EXPECTED = SYNTAX or DEADLINE or MEMORY or ISOLATED or NO_INTERNET or DATA_DIR_DENIED or BENCHMARK
    const val METRICS = "metrics_v1"
    const val CANARY_NAME = "canary_name_v1"
    const val DIRECTORY_ID = "directory_id_v1"
    const val ISOLATION_STATUS = "canary_status_v1"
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
}

class QuickJsIsolatedService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var busy = false
    private val receiver by lazy {
        Messenger(Handler(Looper.getMainLooper()) { message ->
            val reply = message.replyTo
            if (message.what != QuickJsProbeProtocol.REQUEST || reply == null ||
                message.obj != null || busy || message.sendingUid != applicationInfo.uid ||
                message.sendingUid == Process.myUid()
            ) return@Handler true
            val request = message.peekData() ?: return@Handler true
            val canaryName = runCatching { request.getString(QuickJsProbeProtocol.CANARY_NAME) }.getOrNull()
            val directoryId = runCatching { request.getByteArray(QuickJsProbeProtocol.DIRECTORY_ID) }.getOrNull()
            if (request.size() != 2 || canaryName == null || !QuickJsProbeProtocol.validCanaryName(canaryName) ||
                directoryId == null || directoryId.size != 32
            ) return@Handler true
            busy = true
            scope.launch {
                var flags = 0
                var metrics: LongArray? = null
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
                            val before = memorySample()
                            val cpuStart = Process.getElapsedCpuTime()
                            flags = flags or QuickJsRuntimeProbe.runSelfTest()
                            val benchmark = QuickJsRuntimeProbe.benchmark()
                            val cpuMs = Process.getElapsedCpuTime() - cpuStart
                            val after = memorySample()
                            metrics = longArrayOf(
                                benchmark.initNs, benchmark.evalNs, cpuMs,
                                before.first, after.first, before.second, after.second,
                            )
                            if (QuickJsProbeProtocol.validMetrics(metrics)) {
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
                } finally {
                    busy = false
                }
                runCatching {
                    reply.send(Message.obtain(null, QuickJsProbeProtocol.RESPONSE, flags, Process.myUid()).apply {
                        data = Bundle().apply {
                            putInt(QuickJsProbeProtocol.ISOLATION_STATUS, isolationStatus)
                            metrics?.let { putLongArray(QuickJsProbeProtocol.METRICS, it) }
                        }
                    })
                }
            }
            true
        })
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
