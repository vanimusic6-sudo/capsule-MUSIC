/*
 * Capsule MUSIC — optional, pinned OPUS-MT mobile model pack.
 * GPL-3.0; Helsinki-NLP model is Apache-2.0.
 */
package com.nikhil.yt.lyrics

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class OpusPackState { MISSING, DOWNLOADING, READY, FAILED }

internal object OpusLyricModelPack {
    private const val revision = "3172938c8acb3f54ab522db1aaca1f12bf168322"
    private const val repository = "https://huggingface.co/Helsinki-NLP/opus-mt_tiny_eng-rus/resolve/"
    private data class Artifact(val name: String, val maxBytes: Long, val sha256: String?)
    private val artifacts = listOf(
        Artifact("model.tflite", 24_000_000, "8764c3a42aedbcde2d494a55777d5f2d40955d608e1f4de387df0c3a137adc17"),
        Artifact("source.spm", 2_000_000, "8282335e85cc36ac5ec1cba7ce18399ce948bf72f3c755b1aced54a13b373c02"),
        // A normal Git file rather than an LFS model blob. Its exact revision
        // is pinned; validate the Git blob ETag when supplied by the origin.
        Artifact("vocab.json", 3_000_000, null),
    )
    private val mutex = Mutex()
    private val _state = MutableStateFlow(OpusPackState.MISSING)
    val state = _state.asStateFlow()
    private var verified = false
    private fun directory(context: Context) = File(context.noBackupFilesDir, "opus-mt/enru-$revision")

    private fun digest(file: File, algorithm: String = "SHA-256", gitBlob: Boolean = false): String {
        val md = MessageDigest.getInstance(algorithm)
        if (gitBlob) md.update(("blob " + file.length() + "\u0000").toByteArray(Charsets.UTF_8))
        file.inputStream().buffered().use { input ->
            val bytes = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(bytes)
                if (count < 0) break
                md.update(bytes, 0, count)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    private fun valid(dir: File, artifact: Artifact): Boolean {
        val file = File(dir, artifact.name)
        if (!file.isFile || file.length() !in 1..artifact.maxBytes) return false
        val expected = artifact.sha256 ?: File(dir, "vocab.sha256")
            .takeIf { it.isFile && it.length() == 64L }?.readText() ?: return false
        return digest(file) == expected
    }

    private fun verify(dir: File): Boolean {
        if (verified && artifacts.all { File(dir, it.name).isFile }) return true
        verified = runCatching { artifacts.all { valid(dir, it) } }.getOrDefault(false)
        return verified
    }

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _state.value = if (verify(directory(context))) OpusPackState.READY else OpusPackState.MISSING
        }
    }

    suspend fun install(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val dir = directory(context)
            if (verify(dir)) {
                _state.value = OpusPackState.READY
                return@withLock
            }
            _state.value = OpusPackState.DOWNLOADING
            try {
                check(dir.mkdirs() || dir.isDirectory)
                verified = false
                for (artifact in artifacts) {
                    currentCoroutineContext().ensureActive()
                    if (!valid(dir, artifact)) download(dir, artifact)
                }
                // Validate the vocabulary and SentencePiece format before reporting ready.
                OpusEnglishTokenizer.load(File(dir, "source.spm"), File(dir, "vocab.json"))
                check(verify(dir))
                _state.value = OpusPackState.READY
            } catch (cancelled: CancellationException) {
                _state.value = OpusPackState.MISSING
                throw cancelled
            } catch (_: Exception) {
                verified = false
                _state.value = OpusPackState.FAILED
            }
        }
    }

    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            verified = false
            val dir = directory(context)
            for (artifact in artifacts) {
                File(dir, artifact.name).delete()
                File(dir, artifact.name + ".part").delete()
            }
            File(dir, "vocab.sha256").delete()
            dir.delete()
            _state.value = OpusPackState.MISSING
        }
    }

    /** Hold the pack lock for the duration of the native interpreter session. */
    suspend fun <T> withInstalledModel(context: Context, block: suspend (File) -> T): T? =
        mutex.withLock {
            val dir = directory(context)
            if (!verify(dir)) return@withLock null
            block(dir)
        }

    private fun safeUri(uri: URI): Boolean {
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme == "https" && uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
            (host == "huggingface.co" || host.endsWith(".huggingface.co") || host.endsWith(".hf.co"))
    }

    private suspend fun download(dir: File, artifact: Artifact) {
        var uri = URI(repository + revision + "/" + artifact.name)
        val part = File(dir, artifact.name + ".part")
        var gitTag: String? = null
        try {
            repeat(6) {
                currentCoroutineContext().ensureActive()
                check(safeUri(uri)) { "Unexpected model download host" }
                val connection = uri.toURL().openConnection() as HttpURLConnection
                try {
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 12_000
                    connection.readTimeout = 20_000
                    connection.setRequestProperty("Accept-Encoding", "identity")
                    val code = connection.responseCode
                    if (uri.host == "huggingface.co") {
                        val reported = connection.getHeaderField("X-Repo-Commit")
                        check(reported == null || reported == revision) { "Unexpected model revision" }
                        gitTag = (connection.getHeaderField("X-Linked-ETag") ?: connection.getHeaderField("ETag"))
                            ?.trim('"')?.takeIf { it.matches(Regex("[a-fA-F0-9]{40}")) }
                    }
                    if (code in 300..399) {
                        uri = uri.resolve(requireNotNull(connection.getHeaderField("Location")))
                        return@repeat
                    }
                    check(code == 200) { "Model download HTTP $code" }
                    val declared = connection.contentLengthLong
                    check(declared < 0 || declared in 1..artifact.maxBytes)
                    connection.inputStream.buffered().use { input ->
                        part.outputStream().buffered().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var size = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                size += read
                                check(size <= artifact.maxBytes)
                                output.write(buffer, 0, read)
                            }
                            check(size > 0 && (declared < 0 || declared == size))
                        }
                    }
                    val sha = digest(part)
                    if (artifact.sha256 != null) {
                        check(sha == artifact.sha256) { "Model integrity check failed" }
                    } else {
                        // The vocab is data only, but still verify a published Git blob
                        // identifier and retain its SHA-256 for subsequent local opens.
                        val tag = requireNotNull(gitTag) { "Missing pinned vocabulary Git blob identifier" }
                        check(digest(part, "SHA-1", gitBlob = true).equals(tag, true))
                    }
                    val target = File(dir, artifact.name)
                    check(part.renameTo(target)) { "Cannot install translation pack" }
                    if (artifact.sha256 == null) File(dir, "vocab.sha256").writeText(sha)
                    return
                } finally {
                    connection.disconnect()
                }
            }
            error("Too many model download redirects")
        } finally {
            part.delete()
        }
    }
}
