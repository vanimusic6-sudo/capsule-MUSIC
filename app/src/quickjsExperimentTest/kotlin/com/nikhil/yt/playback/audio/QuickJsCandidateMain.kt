// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import com.dokar.quickjs.QuickJs
import java.io.File
import kotlinx.coroutines.runBlocking

/** CI-only Linux process. Never present in an application source set. */
internal object QuickJsCandidateMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val root = File(args.single()).canonicalFile
        val wrapper = File(QuickJs::class.java.protectionDomain.codeSource.location.toURI())
        check(wrapper.canonicalFile == root.resolve("classes.jar"))
        runBlocking {
            repeat(3) { cycle ->
                val report = QuickJsRuntimeProbe.runSelfTest()
                val expected = QuickJsProbeProtocol.RUNTIME_REQUIRED
                check(report.flags == expected) { "Cycle $cycle flags=${report.flags} expected=$expected" }
                check(QuickJsProbeProtocol.validLocalRecord(report.record?.wireBytes()))
                val sample = QuickJsRuntimeProbe.benchmark()
                check(sample.initNs > 0 && sample.evalNs > 0)
                println("Candidate JNI cycle ${cycle + 1} passed. Flags=${report.flags}")
            }
        }
        val libraries = File("/proc/self/maps").readLines()
            .map { it.substringAfterLast(' ') }.filter { it.endsWith("/libquickjs.so") }.toSet()
        check(libraries == setOf(root.resolve("libquickjs.so").path))
    }
}
