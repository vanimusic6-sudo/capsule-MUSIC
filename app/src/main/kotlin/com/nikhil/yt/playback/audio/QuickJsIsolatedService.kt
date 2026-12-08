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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Fixed protocol: accepts no script, URL, credentials, file path or bytecode. */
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
                message.obj != null || message.peekData()?.isEmpty == false || busy
            ) return@Handler true
            busy = true
            scope.launch {
                var flags = 0
                var metrics: LongArray? = null
                try {
                    val isolated = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Process.isIsolated()
                    val noInternet = checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED
                    // Fail closed if the manifest/platform is misconfigured.
                    if (isolated && noInternet) {
                        flags = QuickJsProbeProtocol.ISOLATED or QuickJsProbeProtocol.NO_INTERNET
                        // Attempt only to open the directory itself, never enumerate or
                        // read its contents. Missing paths and other errors are not proof.
                        if (privateDirectoryDenied()) {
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
                        metrics?.let { values -> data = Bundle().apply {
                            putLongArray(QuickJsProbeProtocol.METRICS, values)
                        } }
                    })
                }
            }
            true
        })
    }

    private fun privateDirectoryDenied(): Boolean {
        val path = applicationInfo.dataDir ?: return false
        return try {
            // dataDir is supplied by Android, not by the IPC caller. No content is read.
            // O_DIRECTORY is not exposed by the public Android OsConstants API.
            val fd = Os.open(path, OsConstants.O_RDONLY or OsConstants.O_CLOEXEC, 0)
            Os.close(fd)
            false
        } catch (error: ErrnoException) {
            error.errno == OsConstants.EACCES || error.errno == OsConstants.EPERM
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
