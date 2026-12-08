// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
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
    const val EXPECTED = SYNTAX or DEADLINE or MEMORY or ISOLATED or NO_INTERNET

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
                try {
                    val isolated = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Process.isIsolated()
                    val noInternet = checkSelfPermission(Manifest.permission.INTERNET) != PackageManager.PERMISSION_GRANTED
                    // Fail closed if the manifest/platform is misconfigured.
                    if (isolated && noInternet) {
                        flags = QuickJsProbeProtocol.ISOLATED or QuickJsProbeProtocol.NO_INTERNET
                        flags = flags or QuickJsRuntimeProbe.runSelfTest()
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
                    reply.send(Message.obtain(null, QuickJsProbeProtocol.RESPONSE, flags, Process.myUid()))
                }
            }
            true
        })
    }

    override fun onBind(intent: Intent): IBinder? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Process.isIsolated()) receiver.binder
        else null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
