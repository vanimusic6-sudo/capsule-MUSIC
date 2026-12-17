// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.QuickJsInterruptedException
import com.dokar.quickjs.ModuleLoader
import com.dokar.quickjs.binding.FunctionBinding
import com.dokar.quickjs.binding.AsyncFunctionBinding
import com.dokar.quickjs.binding.ObjectBinding
import com.dokar.quickjs.binding.JsProperty
import com.dokar.quickjs.binding.JsFunction
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlinx.coroutines.CancellationException
import java.util.concurrent.Executors
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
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

    // JNI stack bounds and teardown belong to the same OS thread, including
    // after a suspension. A single request reuses its executor across contexts.
    private class Owner(val dispatcher: CoroutineDispatcher) : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<Owner>
    }

    internal suspend fun <T> onRuntimeThread(block: suspend (CoroutineDispatcher) -> T): T {
        val owner = currentCoroutineContext()[Owner]
        if (owner != null) return withContext(owner.dispatcher) { block(owner.dispatcher) }
        val executor = Executors.newSingleThreadExecutor { Thread(it, "CapsuleQuickJs") }
        return executor.asCoroutineDispatcher().use { dispatcher ->
            withContext(dispatcher + Owner(dispatcher)) { block(dispatcher) }
        }
    }

    private suspend fun <T> withRuntime(block: suspend (QuickJs) -> T): T =
        onRuntimeThread { dispatcher ->
            val runtime = QuickJs.create(dispatcher)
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
        val stopped = captureLocalOutcome {
            runtime.evaluate<Unit>("while (true) {}")
            LocalValue.BooleanValue(false)
        } == LocalOutcome.Failure.INTERRUPTED
        stopped && runtime.evaluate<Int>("6 * 7") == 42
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

    // Device-only negative checks against the patched JNI library. Desktop
    // tests deliberately use the upstream JVM binary and cannot prove these.
    // All attempted registrations are inert local canaries with no host data.
    // Android-only: prove native defaults before any Kotlin setter runs, then
    // verify failed setters cannot change the active or reported limits.
    private suspend fun nativeResourceLimitsEnforced(): Boolean =
        onRuntimeThread { dispatcher ->
            val runtime = QuickJs.create(dispatcher)
            try {
                // Process-global native caches are owned by one runtime.
                // A rejected overlapping creation must not affect its owner.
                val overlapRejected = try {
                    QuickJs.create(dispatcher).close()
                    false
                } catch (error: IllegalStateException) {
                    error.message == "QuickJS runtime already active"
                }
                if (!overlapRejected) return@onRuntimeThread false
                if (runtime.evaluationTimeoutMillis != CPU_TIMEOUT_MS) return@onRuntimeThread false
                for (value in listOf(-1L, 0L, CPU_TIMEOUT_MS + 1L, Long.MAX_VALUE)) {
                    val rejected = try {
                        runtime.evaluationTimeoutMillis = value
                        false
                    } catch (_: IllegalArgumentException) {
                        true
                    }
                    if (!rejected || runtime.evaluationTimeoutMillis != CPU_TIMEOUT_MS) {
                        return@onRuntimeThread false
                    }
                }
                if (runtime.memoryLimit != MEMORY_BYTES ||
                    runtime.memoryUsage.mallocLimit != MEMORY_BYTES ||
                    runtime.maxStackSize != STACK_BYTES
                ) return@onRuntimeThread false
                fun denied(message: String, block: () -> Unit): Boolean = try {
                    block()
                    false
                } catch (error: QuickJsException) {
                    error.message == message
                }
                for (value in listOf(-1L, 0L, MEMORY_BYTES + 1L)) {
                    if (!denied("memory limit outside diagnostic policy") { runtime.memoryLimit = value }) {
                        return@onRuntimeThread false
                    }
                    if (runtime.memoryLimit != MEMORY_BYTES || runtime.memoryUsage.mallocLimit != MEMORY_BYTES) {
                        return@onRuntimeThread false
                    }
                }
                for (value in listOf(-1L, 0L, STACK_BYTES + 1L)) {
                    if (!denied("stack limit outside diagnostic policy") { runtime.maxStackSize = value }) {
                        return@onRuntimeThread false
                    }
                    if (runtime.maxStackSize != STACK_BYTES) return@onRuntimeThread false
                }
                currentCoroutineContext().ensureActive()
                withTimeout(WALL_TIMEOUT_MS) { runtime.evaluate<Int>("6 * 7") == 42 }
            } finally {
                runtime.close()
            }
        }

    private suspend fun nativeCapabilitiesDenied(dispatcher: CoroutineDispatcher): Boolean {
        var loaderInvoked = false
        val loaderRejected = try {
            QuickJs.create(dispatcher, ModuleLoader {
                loaderInvoked = true
                null
            }).close()
            false
        } catch (error: IllegalStateException) {
            error.message == "module loading disabled"
        }
        if (!loaderRejected || loaderInvoked) return false
        return withRuntime { runtime ->
            suspend fun denied(message: String, block: suspend () -> Unit): Boolean {
                currentCoroutineContext().ensureActive()
                return try {
                    block()
                    false
                } catch (_: QuickJsInterruptedException) {
                    false
                } catch (error: QuickJsException) {
                    currentCoroutineContext().ensureActive()
                    error.message?.contains(message) == true
                }
            }

            val localFixture = runtime.compile("1 + 2")
            val binaryRejected = try {
                denied("binary object loading disabled") { runtime.evaluate<Int>(localFixture) }
            } finally {
                localFixture.fill(0)
            }
            if (!binaryRejected) return@withRuntime false
            if (!denied("host bindings disabled") {
                runtime.defineBinding("capsuleLocalSync", FunctionBinding { _: Array<Any?> -> 1 })
            }) return@withRuntime false
            if (!denied("host bindings disabled") {
                runtime.defineBinding("capsuleLocalAsync", AsyncFunctionBinding { _: Array<Any?> -> 1 })
            }) return@withRuntime false
            if (!denied("host bindings disabled") {
                runtime.defineBinding("capsuleLocalObject", object : ObjectBinding {
                    override val properties: List<JsProperty> = emptyList()
                    override val functions: List<JsFunction> = emptyList()
                    override fun getter(name: String): Any? = null
                    override fun setter(name: String, value: Any?) = Unit
                    override fun invoke(name: String, args: Array<Any?>): Any? = null
                })
            }) return@withRuntime false
            if (!denied("module evaluation disabled") {
                runtime.compile("export const value = 1", asModule = true).fill(0)
            }) return@withRuntime false
            if (!denied("module evaluation disabled") {
                runtime.evaluate<Unit>("export const value = 1", asModule = true)
            }) return@withRuntime false
            // Locally generated, harmless oversized text is refused before
            // native conversion. It never reaches the parser.
            val oversized = " ".repeat(65537)
            if (!denied("source string outside diagnostic policy") {
                runtime.compile(oversized).fill(0)
            }) return@withRuntime false
            if (!denied("source string outside diagnostic policy") {
                runtime.evaluate<Unit>(oversized)
            }) return@withRuntime false
            runtime.evaluate<Boolean>(
                "['capsuleLocalSync','capsuleLocalAsync','capsuleLocalObject'].every(n=>typeof globalThis[n]==='undefined')"
            ) && runtime.evaluate<Int>("6 * 7") == 42
        }
    }

    // No input string or bytecode parameter. Cancellation and runtime failures
    // propagate rather than being mistaken for a successful scalar result.
    private suspend fun evaluateLocalFixture(runtime: QuickJs, fixture: LocalFixture): LocalValue =
        when (fixture) {
            LocalFixture.INTEGER -> LocalValue.Integer(runtime.evaluate<Int>("[1,2,3].reduce((a,b)=>a+b,0)"))
            LocalFixture.BOOLEAN -> LocalValue.BooleanValue(runtime.evaluate<Boolean>("Object.is(2+2,4)"))
            LocalFixture.TEMPLATE -> LocalValue.Text(runtime.evaluate<String>("`local-\${2+3}`"))
            LocalFixture.UNICODE -> LocalValue.Text(runtime.evaluate<String>("'Привет 🌍'"))
            LocalFixture.EMBEDDED_NUL -> LocalValue.Text(runtime.evaluate<String>("'a\\u0000b'"))
        }

    internal suspend fun runLocalFixture(fixture: LocalFixture): LocalOutcome =
        captureLocalOutcome { withRuntime { runtime -> evaluateLocalFixture(runtime, fixture) } }

    internal fun expectedLocalValue(fixture: LocalFixture): LocalValue =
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

    private suspend fun collectLocalFixtureRecord(
        evaluate: suspend (LocalFixture) -> LocalOutcome = ::runLocalFixture,
    ): LocalFixtureRecord? =
        when (val result = QuickJsLocalIntegrationContract.collect(evaluate = evaluate)) {
            is QuickJsLocalIntegrationContract.Outcome.Accepted -> LocalFixtureRecord(
                result.integer, result.boolean, result.template, result.unicode, result.embeddedNul,
            )
            is QuickJsLocalIntegrationContract.Outcome.Rejected -> null
        }

    internal suspend fun localFixtureContract(): Boolean = collectLocalFixtureRecord() != null

    // Separate experimental metadata operation: only these bundled documents.
    // No script, URL, credential, playback identifier or arbitrary JSON argument.
    internal enum class MetadataFixture {
        VALID, UNICODE, MISSING_FIELD, EXTRA_FIELD, WRONG_TYPE,
        INVALID_DURATION, EMPTY_TITLE, CONTROL_CHARACTER, MALFORMED_JSON,
        NON_OBJECT, NULL_FIELD, FRACTIONAL_DURATION, OVERSIZE_TITLE, NESTED_FIELD
    }

    internal data class LocalMetadata(
        val title: String, val artist: String, val durationMs: Int,
    )

    internal sealed interface MetadataOutcome {
        data class Accepted(val metadata: LocalMetadata) : MetadataOutcome
        enum class Rejected : MetadataOutcome { INVALID_METADATA, ENGINE_ERROR, INTERRUPTED }
    }

    // The only documents admitted to either parser are this closed local catalogue.
    // These are synthetic data, not player scripts or network responses.
    private fun metadataDocument(fixture: MetadataFixture): String = when (fixture) {
        MetadataFixture.VALID -> """{"title":"  Local track  ","artist":"Local artist","durationMs":180000}"""
        MetadataFixture.UNICODE -> """{"title":"Музыка 🌍","artist":"Исполнитель","durationMs":1}"""
        MetadataFixture.MISSING_FIELD -> """{"title":"Local track","durationMs":180000}"""
        MetadataFixture.EXTRA_FIELD -> """{"title":"Local track","artist":"Local artist","durationMs":180000,"extra":true}"""
        MetadataFixture.WRONG_TYPE -> """{"title":"Local track","artist":"Local artist","durationMs":"180000"}"""
        MetadataFixture.INVALID_DURATION -> """{"title":"Local track","artist":"Local artist","durationMs":-1}"""
        MetadataFixture.EMPTY_TITLE -> """{"title":"   ","artist":"Local artist","durationMs":180000}"""
        MetadataFixture.CONTROL_CHARACTER -> """{"title":"bad\u0000title","artist":"Local artist","durationMs":180000}"""
        MetadataFixture.NON_OBJECT -> """[{"title":"Local track","artist":"Local artist","durationMs":180000}]"""
        MetadataFixture.NULL_FIELD -> """{"title":null,"artist":"Local artist","durationMs":180000}"""
        MetadataFixture.FRACTIONAL_DURATION -> """{"title":"Local track","artist":"Local artist","durationMs":1.5}"""
        MetadataFixture.OVERSIZE_TITLE -> """{"title":"${"a".repeat(129)}","artist":"Local artist","durationMs":180000}"""
        MetadataFixture.NESTED_FIELD -> """{"title":{"text":"Local track"},"artist":"Local artist","durationMs":180000}"""
        MetadataFixture.MALFORMED_JSON -> """{"title":"""
    }

    private fun metadataSource(fixture: MetadataFixture): String {
        // JSON string literal encoding preserves the exact fixed document.
        // No API accepts arbitrary text to evaluate.
        val literal = JsonPrimitive(metadataDocument(fixture)).toString()
        return "JSON.stringify(JSON.parse($literal))"
    }

    // Kotlin's parser sees the original fixture, not the output of QuickJS.
    // Both paths share the same strict scalar validation after parsing.
    internal fun referenceLocalMetadata(fixture: MetadataFixture): MetadataOutcome {
        val element = try {
            Json.parseToJsonElement(metadataDocument(fixture))
        } catch (_: IllegalArgumentException) {
            return MetadataOutcome.Rejected.ENGINE_ERROR
        }
        val metadata = (element as? JsonObject)?.let(::validateMetadataObject)
        return if (metadata == null) MetadataOutcome.Rejected.INVALID_METADATA
        else MetadataOutcome.Accepted(metadata)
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
        return validateMetadataObject(data)
    }

    private fun validateMetadataObject(data: JsonObject): LocalMetadata? {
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

    internal suspend fun readLocalMetadata(fixture: MetadataFixture): MetadataOutcome =
        decodeMetadata(captureLocalOutcome {
            withRuntime { runtime -> LocalValue.Text(runtime.evaluate<String>(metadataSource(fixture))) }
        })

    private suspend fun readLocalMetadata(runtime: QuickJs, fixture: MetadataFixture): MetadataOutcome =
        decodeMetadata(captureLocalOutcome {
            LocalValue.Text(runtime.evaluate<String>(metadataSource(fixture)))
        })

    private suspend fun decodeMetadata(outcome: LocalOutcome): MetadataOutcome {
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
    // Only the fixed synthetic record crosses Binder after all checks succeed.
    // No new request fields or external metadata are accepted.
    internal data class MetadataFixtureRecord(
        val valid: LocalMetadata, val unicode: LocalMetadata,
    )

    // Fixed diagnostic wire format, never a generic serialization interface.
    internal data class DiagnosticRecord(
        val scalars: LocalFixtureRecord, val metadata: MetadataFixtureRecord,
        val tracks: QuickJsLocalTrackContract.Batch.Accepted,
        val prefetchPolicy: String,
    ) {
        fun wireBytes(): ByteArray {
            val output = ByteArrayOutputStream()
            DataOutputStream(output).use { stream ->
                stream.writeInt(4)
                stream.write(scalars.wireBytes())
                for (value in listOf(metadata.valid, metadata.unicode)) {
                    stream.writeUTF(value.title)
                    stream.writeUTF(value.artist)
                    stream.writeInt(value.durationMs)
                }
                // Stable wire IDs, independent of enum declaration order.
                fun codecId(codec: QuickJsLocalTrackContract.Codec): Int = when (codec) {
                    QuickJsLocalTrackContract.Codec.OPUS -> 1
                    QuickJsLocalTrackContract.Codec.VP9 -> 2
                }
                stream.writeInt(codecId(tracks.audio.codec))
                stream.writeInt(tracks.audio.bitrate)
                stream.writeInt(tracks.audio.sampleRate)
                stream.writeInt(tracks.audio.channels)
                stream.writeInt(codecId(tracks.video.codec))
                stream.writeInt(tracks.video.bitrate)
                stream.writeInt(tracks.video.width)
                stream.writeInt(tracks.video.height)
                stream.writeInt(tracks.video.fps)
                stream.writeUTF(prefetchPolicy)
            }
            return output.toByteArray()
        }
    }

    internal suspend fun collectLocalMetadataRecord(
        evaluate: suspend (MetadataFixture) -> MetadataOutcome = ::readLocalMetadata,
    ): MetadataFixtureRecord? =
        when (val result = QuickJsLocalMetadataContract.collect(evaluate = evaluate)) {
            is QuickJsLocalMetadataContract.Outcome.Accepted -> result.record
            is QuickJsLocalMetadataContract.Outcome.Rejected -> null
        }

    internal suspend fun localMetadataContract(): Boolean = collectLocalMetadataRecord() != null

    internal suspend fun readLocalTrack(fixture: QuickJsLocalTrackContract.Fixture): QuickJsLocalTrackContract.Outcome =
        decodeTrack(captureLocalOutcome {
            withRuntime { runtime ->
                LocalValue.Text(runtime.evaluate<String>(QuickJsLocalTrackContract.source(fixture)))
            }
        })

    private suspend fun readLocalTrack(runtime: QuickJs, fixture: QuickJsLocalTrackContract.Fixture): QuickJsLocalTrackContract.Outcome =
        decodeTrack(captureLocalOutcome {
            LocalValue.Text(runtime.evaluate<String>(QuickJsLocalTrackContract.source(fixture)))
        })

    private suspend fun decodeTrack(outcome: LocalOutcome): QuickJsLocalTrackContract.Outcome {
        currentCoroutineContext().ensureActive()
        return when (outcome) {
            LocalOutcome.Failure.INTERRUPTED -> QuickJsLocalTrackContract.Outcome.Rejected.INTERRUPTED
            LocalOutcome.Failure.ENGINE_ERROR -> QuickJsLocalTrackContract.Outcome.Rejected.ENGINE_ERROR
            is LocalOutcome.Success -> {
                val track = (outcome.value as? LocalValue.Text)?.let {
                    QuickJsLocalTrackContract.validate(it.value)
                }
                if (track == null) QuickJsLocalTrackContract.Outcome.Rejected.INVALID_TRACK
                else QuickJsLocalTrackContract.Outcome.Accepted(track)
            }
        }
    }

    // Preserve completed stages on ordinary exceptions and linkage failures.
    // Cancellation still propagates. Neither exception text nor raw native
    // objects cross IPC. A failed stage never contributes its bit.
    internal suspend fun runDiagnosticStages(
        stages: List<Pair<Int, suspend () -> Boolean>>,
    ): Int {
        var flags = 0
        for ((flag, stage) in stages) {
            currentCoroutineContext().ensureActive()
            val passed = try {
                stage()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LinkageError) {
                false
            } catch (_: Exception) {
                false
            }
            currentCoroutineContext().ensureActive()
            if (!passed) return flags
            flags = flags or flag
        }
        return flags
    }

    // Only the immutable catalogue is admitted. All 30 operations in the
    // record stage share a short-lived runtime, with one enclosing 3 s wall
    // deadline, the native 500 ms evaluation cap and the process watchdog.
    // Separate recovery tests still exercise fresh runtimes. Malformed local
    // JSON now exercises recovery in the *same* runtime before publication.
    internal suspend fun collectDiagnosticRecord(): DiagnosticRecord? = withRuntime { runtime ->
        val scalars = collectLocalFixtureRecord { fixture ->
            captureLocalOutcome { evaluateLocalFixture(runtime, fixture) }
        } ?: return@withRuntime null
        val metadata = collectLocalMetadataRecord { fixture ->
            readLocalMetadata(runtime, fixture)
        } ?: return@withRuntime null
        val tracks = QuickJsLocalTrackContract.collect { fixture ->
            readLocalTrack(runtime, fixture)
        } as? QuickJsLocalTrackContract.Batch.Accepted ?: return@withRuntime null
        currentCoroutineContext().ensureActive()
        val policy = runtime.evaluate<String>(QuickJsPrefetchPolicy.SOURCE)
        if (policy != QuickJsPrefetchPolicy.CANONICAL) return@withRuntime null
        currentCoroutineContext().ensureActive()
        DiagnosticRecord(scalars, metadata, tracks, policy)
    }

    // No side-effecting result callback. A partial mask cannot carry a record.
    internal data class SelfTestReport(val flags: Int, val record: DiagnosticRecord?) {
        init {
            require((flags == QuickJsProbeProtocol.RUNTIME_REQUIRED) == (record != null))
        }
    }

    internal suspend fun runSelfTest(): SelfTestReport = onRuntimeThread { dispatcher ->
        var record: DiagnosticRecord? = null
        val flags = runDiagnosticStages(listOf(
            QuickJsProbeProtocol.SYNTAX to suspend { syntaxAndHostBindings() },
            QuickJsProbeProtocol.SOURCE_ONLY to suspend { nativeResourceLimitsEnforced() && nativeCapabilitiesDenied(dispatcher) },
            QuickJsProbeProtocol.DEADLINE to suspend { deadlineStopsLoop() },
            QuickJsProbeProtocol.MEMORY to suspend { memoryLimitRejectsAllocation() },
            QuickJsProbeProtocol.RECOVERY to suspend { recoveryAndFreshContexts() },
            QuickJsProbeProtocol.LOCAL_FIXTURES to suspend {
                record = collectDiagnosticRecord()
                record != null
            },
        ))
        currentCoroutineContext().ensureActive()
        SelfTestReport(flags, record.takeIf { flags == QuickJsProbeProtocol.RUNTIME_REQUIRED })
    }
}
