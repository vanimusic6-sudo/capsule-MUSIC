// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.QuickJsInterruptedException
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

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

    // Closed catalogue: there is deliberately no String/script parameter.
    // This interface accepts only compile-time local fixture identifiers.
    internal enum class LocalFixture {
        INTEGER, BOOLEAN, TEMPLATE, UNICODE, EMBEDDED_NUL
    }

    // Results cross the local diagnostic API only as closed scalar types.
    // Do not expose QuickJs, native pointers, host objects or arbitrary scripts.
    internal sealed interface LocalValue {
        data class Integer(val value: Int) : LocalValue
        data class BooleanValue(val value: Boolean) : LocalValue
        data class Text(val value: String) : LocalValue
    }

    // No error message, stack trace or native object crosses this contract.
    internal sealed interface LocalOutcome {
        data class Success(val value: LocalValue) : LocalOutcome
        enum class Failure : LocalOutcome { INTERRUPTED, ENGINE_ERROR }
    }

    private suspend fun captureLocalOutcome(block: suspend () -> LocalValue): LocalOutcome {
        currentCoroutineContext().ensureActive()
        return try {
            val value = block()
            currentCoroutineContext().ensureActive()
            LocalOutcome.Success(value)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: QuickJsInterruptedException) {
            currentCoroutineContext().ensureActive()
            LocalOutcome.Failure.INTERRUPTED
        } catch (_: QuickJsException) {
            currentCoroutineContext().ensureActive()
            LocalOutcome.Failure.ENGINE_ERROR
        }
    }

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
            runtime.evaluate<Boolean>(NO_HOST_BINDINGS) &&
            runtime.evaluate<Boolean>("'e\\u0301'.normalize('NFC') === '\\u00e9'")
    }

    internal suspend fun deadlineStopsLoop(): Boolean = withRuntime { runtime ->
        captureLocalOutcome {
            runtime.evaluate<Unit>("while (true) {}")
            LocalValue.BooleanValue(false)
        } == LocalOutcome.Failure.INTERRUPTED
    }

    internal suspend fun memoryLimitRejectsAllocation(): Boolean = withRuntime { runtime ->
        val rejected = try {
            runtime.evaluate<Int>("new Uint8Array(32 * 1024 * 1024).byteLength")
            false
        } catch (_: QuickJsInterruptedException) {
            false
        } catch (error: QuickJsException) {
            // An arbitrary JS or JNI error is not evidence of an allocation cap.
            error.message?.contains("out of memory", ignoreCase = true) == true
        }
        if (!rejected || runtime.evaluate<Int>("6 * 7") != 42) return@withRuntime false
        // Exercise the configured stack bound with a fixed local fixture.
        // A timeout or unrelated error is not proof of stack-limit enforcement.
        val stackRejected = try {
            runtime.evaluate<Int>("function capsuleLocalRecurse(n) { return 1 + capsuleLocalRecurse(n + 1); } capsuleLocalRecurse(0)")
            false
        } catch (_: QuickJsInterruptedException) {
            false
        } catch (error: QuickJsException) {
            error.message?.contains("stack overflow", ignoreCase = true) == true
        }
        stackRejected && runtime.evaluate<Int>("6 * 7") == 42
    }

    // Exercise repeated creation/close and recovery from ordinary JS errors.
    // The marker must not carry over to a newly created runtime.
    internal suspend fun recoveryAndFreshContexts(): Boolean {
        repeat(4) {
            val recovered = withRuntime { runtime ->
                if (!runtime.evaluate<Boolean>("typeof globalThis.capsuleLocalMarker === 'undefined'")) {
                    return@withRuntime false
                }
                if (runtime.evaluate<Int>("globalThis.capsuleLocalMarker = 42; 42") != 42) {
                    return@withRuntime false
                }
                val rejected = captureLocalOutcome {
                    runtime.evaluate<Unit>("throw new Error('capsule-local-fixture')")
                    LocalValue.BooleanValue(false)
                } == LocalOutcome.Failure.ENGINE_ERROR
                rejected && runtime.evaluate<Int>("globalThis.capsuleLocalMarker + 1") == 43
            }
            if (!recovered) return false
        }
        return true
    }

    internal data class Benchmark(val initNs: Long, val evalNs: Long)

    // A separate fresh runtime, after self-tests have already loaded JNI.
    // Fixed local arithmetic only; this is not a player-script benchmark.
    internal suspend fun benchmark(): Benchmark {
        val started = System.nanoTime()
        return withRuntime { runtime ->
            val initNs = System.nanoTime() - started
            val evalStarted = System.nanoTime()
            repeat(10) {
                check(runtime.evaluate<Int>("Array.from({length:1000}, (_, i) => i).reduce((a,b) => a+b, 0)") == 499500)
            }
            Benchmark(initNs, System.nanoTime() - evalStarted)
        }
    }

    // Device-only proof that the JNI binary rejects binary objects.
    // The input is generated locally from a constant harmless expression.
    // No external bytecode, and no arbitrary caller-provided input.
    private suspend fun binaryObjectsDenied(): Boolean = withRuntime { runtime ->
        val localFixture = runtime.compile("1 + 2")
        try {
            runtime.evaluate<Int>(localFixture)
            false
        } catch (_: QuickJsInterruptedException) {
            false
        } catch (error: QuickJsException) {
            error.message?.contains("binary object loading disabled") == true
        } finally {
            localFixture.fill(0)
        }
    }

    // No input string or bytecode parameter. Cancellation and runtime failures
    // propagate rather than being mistaken for a successful scalar result.
    private suspend fun evaluateLocalFixture(fixture: LocalFixture): LocalValue =
        withRuntime { runtime ->
            when (fixture) {
                LocalFixture.INTEGER -> LocalValue.Integer(runtime.evaluate<Int>("[1,2,3].reduce((a,b)=>a+b,0)"))
                LocalFixture.BOOLEAN -> LocalValue.BooleanValue(runtime.evaluate<Boolean>("Object.is(2+2,4)"))
                LocalFixture.TEMPLATE -> LocalValue.Text(runtime.evaluate<String>("`local-\${2+3}`"))
                LocalFixture.UNICODE -> LocalValue.Text(runtime.evaluate<String>("'Привет 🌍'"))
                LocalFixture.EMBEDDED_NUL -> LocalValue.Text(runtime.evaluate<String>("'a\\u0000b'"))
            }
        }

    internal suspend fun runLocalFixture(fixture: LocalFixture): LocalOutcome =
        captureLocalOutcome { evaluateLocalFixture(fixture) }

    private fun expectedLocalValue(fixture: LocalFixture): LocalValue =
        when (fixture) {
            LocalFixture.INTEGER -> LocalValue.Integer(6)
            LocalFixture.BOOLEAN -> LocalValue.BooleanValue(true)
            LocalFixture.TEMPLATE -> LocalValue.Text("local-5")
            LocalFixture.UNICODE -> LocalValue.Text("Привет 🌍")
            LocalFixture.EMBEDDED_NUL -> LocalValue.Text("a\u0000b")
        }
    internal suspend fun verifyLocalFixture(fixture: LocalFixture): Boolean =
        runLocalFixture(fixture) == LocalOutcome.Success(expectedLocalValue(fixture))

    // Fixed local output only. No decoder for arbitrary records is exposed.
    // DataOutputStream's fixed-width scalars and modified UTF preserve the NUL.
    internal data class LocalFixtureRecord(
        val integer: Int, val boolean: Boolean, val template: String,
        val unicode: String, val embeddedNul: String,
    ) {
        fun wireBytes(): ByteArray {
            val output = ByteArrayOutputStream()
            DataOutputStream(output).use {
                it.writeInt(integer)
                it.writeBoolean(boolean)
                it.writeUTF(template)
                it.writeUTF(unicode)
                it.writeUTF(embeddedNul)
            }
            return output.toByteArray()
        }
    }

    private suspend fun collectLocalFixtureRecord(): LocalFixtureRecord? {
        val values = mutableMapOf<LocalFixture, LocalValue>()
        for (fixture in LocalFixture.entries) {
            val outcome = runLocalFixture(fixture)
            if (outcome !is LocalOutcome.Success || outcome.value != expectedLocalValue(fixture)) return null
            values[fixture] = outcome.value
        }
        currentCoroutineContext().ensureActive()
        return LocalFixtureRecord(
            (values.getValue(LocalFixture.INTEGER) as LocalValue.Integer).value,
            (values.getValue(LocalFixture.BOOLEAN) as LocalValue.BooleanValue).value,
            (values.getValue(LocalFixture.TEMPLATE) as LocalValue.Text).value,
            (values.getValue(LocalFixture.UNICODE) as LocalValue.Text).value,
            (values.getValue(LocalFixture.EMBEDDED_NUL) as LocalValue.Text).value,
        )
    }

    internal suspend fun localFixtureContract(): Boolean = collectLocalFixtureRecord() != null

    // Separate experimental metadata operation: only these bundled documents.
    // No script, URL, credential, playback identifier or arbitrary JSON argument.
    internal enum class MetadataFixture {
        VALID, UNICODE, MISSING_FIELD, EXTRA_FIELD, WRONG_TYPE,
        INVALID_DURATION, EMPTY_TITLE, CONTROL_CHARACTER, MALFORMED_JSON
    }

    internal data class LocalMetadata(
        val title: String, val artist: String, val durationMs: Int,
    )

    internal sealed interface MetadataOutcome {
        data class Accepted(val metadata: LocalMetadata) : MetadataOutcome
        enum class Rejected : MetadataOutcome { INVALID_METADATA, ENGINE_ERROR, INTERRUPTED }
    }

    private fun metadataSource(fixture: MetadataFixture): String = when (fixture) {
        MetadataFixture.VALID -> """JSON.stringify(JSON.parse('{"title":"  Local track  ","artist":"Local artist","durationMs":180000}'))"""
        MetadataFixture.UNICODE -> """JSON.stringify(JSON.parse('{"title":"Музыка 🌍","artist":"Исполнитель","durationMs":1}'))"""
        MetadataFixture.MISSING_FIELD -> """JSON.stringify(JSON.parse('{"title":"Local track","durationMs":180000}'))"""
        MetadataFixture.EXTRA_FIELD -> """JSON.stringify(JSON.parse('{"title":"Local track","artist":"Local artist","durationMs":180000,"extra":true}'))"""
        MetadataFixture.WRONG_TYPE -> """JSON.stringify(JSON.parse('{"title":"Local track","artist":"Local artist","durationMs":"180000"}'))"""
        MetadataFixture.INVALID_DURATION -> """JSON.stringify(JSON.parse('{"title":"Local track","artist":"Local artist","durationMs":-1}'))"""
        MetadataFixture.EMPTY_TITLE -> """JSON.stringify(JSON.parse('{"title":"   ","artist":"Local artist","durationMs":180000}'))"""
        MetadataFixture.CONTROL_CHARACTER -> """JSON.stringify(JSON.parse('{"title":"bad\\u0000title","artist":"Local artist","durationMs":180000}'))"""
        MetadataFixture.MALFORMED_JSON -> """JSON.stringify(JSON.parse('{"title":'))"""
    }

    // Only the exact bounded scalar schema is accepted; no coercion of strings,
    // numbers or objects. This function consumes local synthetic output only.
    // Pure Kotlin validation, internal for synthetic boundary regressions.
    // No caller-controlled text is passed to the JavaScript runtime.
    internal fun validateLocalMetadata(output: String): LocalMetadata? {
        if (output.length !in 1..2048) return null
        val data = try {
            Json.parseToJsonElement(output) as? JsonObject ?: return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (data.keys != setOf("title", "artist", "durationMs")) return null
        fun textField(name: String): String? {
            val value = data[name] as? JsonPrimitive ?: return null
            if (!value.isString) return null
            val raw = value.content
            if (raw.length !in 1..128 || raw.any { it.isISOControl() }) return null
            var index = 0
            while (index < raw.length) {
                val ch = raw[index++]
                if (Character.isHighSurrogate(ch)) {
                    if (index >= raw.length || !Character.isLowSurrogate(raw[index++])) return null
                } else if (Character.isLowSurrogate(ch)) return null
            }
            return raw.trim().takeIf { it.isNotEmpty() }
        }
        val title = textField("title") ?: return null
        val artist = textField("artist") ?: return null
        val duration = data["durationMs"] as? JsonPrimitive ?: return null
        if (duration.isString) return null
        val durationMs = duration.content.toIntOrNull()?.takeIf { it in 1..86_400_000 } ?: return null
        return LocalMetadata(title, artist, durationMs)
    }

    internal suspend fun readLocalMetadata(fixture: MetadataFixture): MetadataOutcome {
        val outcome = captureLocalOutcome {
            withRuntime { runtime ->
                LocalValue.Text(runtime.evaluate<String>(metadataSource(fixture)))
            }
        }
        currentCoroutineContext().ensureActive()
        return when (outcome) {
            LocalOutcome.Failure.INTERRUPTED -> MetadataOutcome.Rejected.INTERRUPTED
            LocalOutcome.Failure.ENGINE_ERROR -> MetadataOutcome.Rejected.ENGINE_ERROR
            is LocalOutcome.Success -> {
                val text = outcome.value as? LocalValue.Text
                val metadata = text?.let { validateLocalMetadata(it.value) }
                if (metadata == null) MetadataOutcome.Rejected.INVALID_METADATA
                else MetadataOutcome.Accepted(metadata)
            }
        }
    }

    // Android self-test uses only the same immutable local fixture catalogue.
    // No metadata or new request fields cross Binder; publish the existing
    // scalar record only after this complete metadata check succeeds.
    internal data class MetadataFixtureRecord(
        val valid: LocalMetadata, val unicode: LocalMetadata,
    )

    // Fixed diagnostic wire format, never a generic serialization interface.
    internal data class DiagnosticRecord(
        val scalars: LocalFixtureRecord, val metadata: MetadataFixtureRecord,
    ) {
        fun wireBytes(): ByteArray {
            val output = ByteArrayOutputStream()
            DataOutputStream(output).use { stream ->
                stream.writeInt(2)
                stream.write(scalars.wireBytes())
                for (value in listOf(metadata.valid, metadata.unicode)) {
                    stream.writeUTF(value.title)
                    stream.writeUTF(value.artist)
                    stream.writeInt(value.durationMs)
                }
            }
            return output.toByteArray()
        }
    }

    internal suspend fun collectLocalMetadataRecord(): MetadataFixtureRecord? {
        var valid: LocalMetadata? = null
        var unicode: LocalMetadata? = null
        for (fixture in MetadataFixture.entries) {
            val expected: MetadataOutcome = when (fixture) {
                MetadataFixture.VALID -> MetadataOutcome.Accepted(
                    LocalMetadata("Local track", "Local artist", 180000),
                )
                MetadataFixture.UNICODE -> MetadataOutcome.Accepted(
                    LocalMetadata("Музыка 🌍", "Исполнитель", 1),
                )
                MetadataFixture.MALFORMED_JSON -> MetadataOutcome.Rejected.ENGINE_ERROR
                MetadataFixture.MISSING_FIELD, MetadataFixture.EXTRA_FIELD,
                MetadataFixture.WRONG_TYPE, MetadataFixture.INVALID_DURATION,
                MetadataFixture.EMPTY_TITLE, MetadataFixture.CONTROL_CHARACTER ->
                    MetadataOutcome.Rejected.INVALID_METADATA
            }
            val actual = readLocalMetadata(fixture)
            if (actual != expected) return null
            if (actual is MetadataOutcome.Accepted) {
                when (fixture) {
                    MetadataFixture.VALID -> valid = actual.metadata
                    MetadataFixture.UNICODE -> unicode = actual.metadata
                    else -> return null
                }
            }
        }
        // Verify a fresh successful evaluation after the rejected documents.
        val recovered = readLocalMetadata(MetadataFixture.VALID) ==
            MetadataOutcome.Accepted(LocalMetadata("Local track", "Local artist", 180000))
        currentCoroutineContext().ensureActive()
        if (!recovered) return null
        return MetadataFixtureRecord(valid ?: return null, unicode ?: return null)
    }

    internal suspend fun localMetadataContract(): Boolean = collectLocalMetadataRecord() != null

    internal suspend fun runSelfTest(onLocalRecord: (DiagnosticRecord) -> Unit = {}): Int {
        var flags = 0
        // Fail closed: don't perform further JNI operations after a failed gate.
        if (!syntaxAndHostBindings()) return flags
        flags = flags or QuickJsProbeProtocol.SYNTAX
        if (!binaryObjectsDenied()) return flags
        flags = flags or QuickJsProbeProtocol.SOURCE_ONLY
        if (!deadlineStopsLoop()) return flags
        flags = flags or QuickJsProbeProtocol.DEADLINE
        if (!memoryLimitRejectsAllocation()) return flags
        flags = flags or QuickJsProbeProtocol.MEMORY
        if (!recoveryAndFreshContexts()) return flags
        flags = flags or QuickJsProbeProtocol.RECOVERY
        val record = collectLocalFixtureRecord() ?: return flags
        val metadata = collectLocalMetadataRecord() ?: return flags
        currentCoroutineContext().ensureActive()
        onLocalRecord(DiagnosticRecord(record, metadata))
        flags = flags or QuickJsProbeProtocol.LOCAL_FIXTURES
        return flags
    }
}
