// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.QuickJsInterruptedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import timber.log.Timber

/**
 * Experimental compatibility probe: only immutable, bundled synthetic fixtures.
 * No caller-supplied scripts, network fetching, bytecode loading, host bindings,
 * credentials or integration with the playback resolver. A context without host
 * bindings is NOT an OS sandbox; never execute untrusted player code here.
 */
internal object QuickJsRuntimeProbe {
    private const val MEMORY_BYTES = 8L * 1024 * 1024
    private const val STACK_BYTES = 256L * 1024
    private const val CPU_TIMEOUT_MS = 500L
    private const val WALL_TIMEOUT_MS = 3_000L
    private const val SYNTAX_FIXTURE = "const values = [1, 2, 3]; let sum = 0; values.forEach(n => sum += n); `sum=\${sum}`;"
    private const val NO_HOST_BINDINGS =
        "['fetch','XMLHttpRequest','require','process','Java','Packages','std','os','Android'].every(n => typeof globalThis[n] === 'undefined')"

    private suspend fun <T> withRuntime(block: suspend (QuickJs) -> T): T =
        withContext(Dispatchers.Default) {
            val runtime = QuickJs.create(Dispatchers.Default)
            try {
                runtime.memoryLimit = MEMORY_BYTES
                runtime.maxStackSize = STACK_BYTES
                runtime.evaluationTimeoutMillis = CPU_TIMEOUT_MS
                withTimeout(WALL_TIMEOUT_MS) { block(runtime) }
            } finally {
                runtime.close()
            }
        }

    internal suspend fun syntaxAndHostBindings(): Boolean = withRuntime { runtime ->
        runtime.evaluate<String>(SYNTAX_FIXTURE) == "sum=6" &&
            runtime.evaluate<Boolean>(NO_HOST_BINDINGS)
    }

    internal suspend fun deadlineStopsLoop(): Boolean = withRuntime { runtime ->
        try {
            runtime.evaluate<Unit>("while (true) {}")
            false
        } catch (_: QuickJsInterruptedException) {
            true
        }
    }

    internal suspend fun memoryLimitRejectsAllocation(): Boolean = withRuntime { runtime ->
        try {
            runtime.evaluate<Int>("new Uint8Array(32 * 1024 * 1024).byteLength")
            false
        } catch (_: QuickJsInterruptedException) {
            false
        } catch (_: QuickJsException) {
            true
        }
    }

    /** Run once when diagnostic logging is enabled. No effect on playback. */
    suspend fun logLocalSelfTest() {
        val startNs = System.nanoTime()
        try {
            val syntax = syntaxAndHostBindings()
            val timeout = deadlineStopsLoop()
            val memory = memoryLimitRejectsAllocation()
            Timber.tag("AudioConfig").i(
                "quickjs-local-probe syntaxAndNoHostBindings=%s deadline=%s memoryLimit=%s elapsedMs=%d",
                syntax, timeout, memory, (System.nanoTime() - startNs) / 1_000_000L,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: LinkageError) {
            Timber.tag("AudioConfig").w("quickjs-local-probe failed type=%s", error.javaClass.simpleName)
        } catch (error: Exception) {
            Timber.tag("AudioConfig").w("quickjs-local-probe failed type=%s", error.javaClass.simpleName)
        }
    }
}
