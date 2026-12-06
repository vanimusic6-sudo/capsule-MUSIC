/*
 * Capsule MUSIC — experimental on-device translation with Bergamot.
 * GPL-3.0. TranslateKit and its native components retain upstream licenses.
 */
package com.nikhil.yt.lyrics

import android.content.Context
import android.os.Build
import android.os.Process
import com.duckduckgo.translatekit.ModelSpec
import com.duckduckgo.translatekit.TranslateKit
import com.duckduckgo.translatekit.TranslationModel
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

enum class LyricTranslationEngine { GOOGLE, BERGAMOT, HYBRID }

internal fun bergamotSupported(): Boolean =
    Build.VERSION.SDK_INT >= 28 && Process.is64Bit() &&
        Build.SUPPORTED_64_BIT_ABIS.any { it == "arm64-v8a" || it == "x86_64" }

// One worker for all lyric surfaces; the native engine itself also uses one
// worker. Never run inference on the playback or UI thread.
private val bergamotDispatcher by lazy {
    Executors.newSingleThreadExecutor { runnable ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            runnable.run()
        }, "CapsuleBergamot").apply { isDaemon = true }
    }.asCoroutineDispatcher()
}

private data class ModelArtifact(val name: String, val size: Long, val sha256: String)
private val modelArtifacts = listOf(
    ModelArtifact("model.enru.intgemm.alphas.bin", 31561787L, "184cb5cda528eeefc0f75f5d0035d787b71d74af135e3c5608d01ae02ecfb920"),
    ModelArtifact("vocab.enru.spm", 904455L, "56ee63e14e8cb926c394242adc3ed7cc602644c3d33058cff2ce2959d52a6258"),
    ModelArtifact("lex.50.50.enru.s2t.bin", 2774540L, "4d91839726b960e70b6d05c53d0cffd16262832b1c0e1ea99d66f412dcc6a239"),
)

private const val ModelAsset = "bergamot/enru-2.1"
private var verifiedDirectory: File? = null // only touched on bergamotDispatcher

private fun verifyModelFile(file: File, artifact: ModelArtifact): Boolean {
    if (!file.isFile || file.length() != artifact.size) return false
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == artifact.sha256
}

private suspend fun extractModel(context: Context): File {
    val directory = File(context.noBackupFilesDir, ModelAsset)
    if (verifiedDirectory == directory && modelArtifacts.all {
            File(directory, it.name).length() == it.size
        }) return directory
    check(directory.mkdirs() || directory.isDirectory)
    for (artifact in modelArtifacts) {
        currentCoroutineContext().ensureActive()
        val target = File(directory, artifact.name)
        if (verifyModelFile(target, artifact)) continue
        val temporary = File(directory, artifact.name + ".part")
        try {
            context.assets.open("$ModelAsset/${artifact.name}").use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var written = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        written += count
                        check(written <= artifact.size)
                        output.write(buffer, 0, count)
                    }
                }
            }
            check(verifyModelFile(temporary, artifact)) { "Invalid bundled translation model" }
            check(temporary.renameTo(target)) { "Cannot install bundled translation model" }
        } finally {
            temporary.delete()
        }
    }
    verifiedDirectory = directory
    return directory
}

/** A session owns only one loaded native model, released after a document. */
internal class BergamotLyricSession(private val context: Context) {
    private var model: TranslationModel? = null
    private var englishDocument = false

    suspend fun initialize(document: String): Boolean {
        if (!bergamotSupported() || document.isBlank()) return false
        return withContext(bergamotDispatcher) {
            TranslateKit.init(context.applicationContext)
            if (!TranslateKit.isInitialized()) return@withContext false
            val language = TranslateKit.detectLanguage(document.take(12_000))
            // Avoid feeding a mixed-language song to an English-only model.
            englishDocument = language.isReliable && language.language == "en" &&
                language.topLanguages.any { it.language == "en" && it.percent >= 85 }
            englishDocument
        }
    }

    suspend fun translate(source: String): String = withContext(bergamotDispatcher) {
        check(englishDocument)
        currentCoroutineContext().ensureActive()
        val active = model ?: run {
            val directory = extractModel(context.applicationContext)
            TranslateKit.loadModel(ModelSpec(
                sourceLang = "en",
                targetLang = "ru",
                modelPath = File(directory, modelArtifacts[0].name).absolutePath,
                vocabPaths = listOf(File(directory, modelArtifacts[1].name).absolutePath),
                shortlistPath = File(directory, modelArtifacts[2].name).absolutePath,
                numWorkers = 1,
            )).also { model = it }
        }
        // The batch API preserves one output per input. A multiline
        // translation can otherwise shift translated lyrics to a wrong time.
        val lines = source.lines()
        check(lines.size <= 22 && source.length <= 12_000)
        val results = active.translate(lines, isHtml = false)
        currentCoroutineContext().ensureActive()
        check(results.size == lines.size)
        results.joinToString("\n") { result ->
            result.text.trim().replace(Regex("[\\r\\n]+"), " ")
        }
    }

    suspend fun close() {
        if (model == null) return
        withContext(bergamotDispatcher) {
            model?.close()
            model = null
        }
    }
}
