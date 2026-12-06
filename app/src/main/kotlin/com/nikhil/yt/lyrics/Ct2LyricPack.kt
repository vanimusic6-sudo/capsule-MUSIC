/*
 * Capsule MUSIC — optional, content-verified local translation model.
 * GPL-3.0. OPUS-MT model: Apache-2.0.
 */
package com.nikhil.yt.lyrics

import android.content.Context
import android.os.Build
import android.os.Process
import com.nikhil.yt.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class Ct2PackState { MISSING, DOWNLOADING, READY, FAILED }

internal object Ct2LyricPack {
    private const val revision = "8693481face72247976d2a7da8610ed4c75d9e83"
    private const val url = "https://huggingface.co/manancode/opus-mt-en-ru-ctranslate2-android/resolve/"
    private data class Artifact(val name: String, val size: Long, val sha: String)
    // Independently published checksums in ordois' manifest for the same conversion.
    private val artifacts = listOf(
        Artifact("config.json", 223, "8f6496adfc930cbfecbe8281112197705c488fab47d34b4829b06d7f478909af"),
        Artifact("model.bin", 78276475, "f5ae1da30bcb61e877c549be8fb5a434193893eb97509ccd0b954465f9a8f80c"),
        Artifact("shared_vocabulary.json", 2300269, "bf1812383ed402163a2ed1b553e175e7db96a54ed68b6c15566018fdf945ed99"),
        Artifact("source.spm", 802781, "16bebef1389a0b8ab452772c4e35b9e605e5713f8ac7baa71ca701394eaa086d"),
        Artifact("target.spm", 1080169, "745998e51ba5b058e38b7ac7765c25c43ed5c1c39cc92b27163b9b2e323c9d7c"),
    )
    val supported: Boolean get() = BuildConfig.CAPSULE_CT2_ENABLED &&
        runCatching {
            Process.is64Bit() && Build.SUPPORTED_ABIS.firstOrNull() == "arm64-v8a"
        }.getOrDefault(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val _state = MutableStateFlow(Ct2PackState.MISSING)
    val state = _state.asStateFlow()
    private val _revision = MutableStateFlow(0L)
    val modelRevision = _revision.asStateFlow()
    private var verified = false
    private fun directory(context: Context) = File(context.noBackupFilesDir, "ct2-enru-v1")

    private fun digest(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val bytes = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(bytes)
                if (n < 0) break
                md.update(bytes, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    private fun valid(dir: File, artifact: Artifact): Boolean {
        val f = File(dir, artifact.name)
        return f.isFile && f.length() == artifact.size && digest(f) == artifact.sha
    }

    private fun verify(dir: File): Boolean {
        if (verified && artifacts.all { File(dir, it.name).length() == it.size }) return true
        verified = runCatching { artifacts.all { valid(dir, it) } }.getOrDefault(false)
        return verified
    }

    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        if (!supported || state.value == Ct2PackState.DOWNLOADING) return@withContext
        mutex.withLock {
            val previous = _state.value
            _state.value = if (verify(directory(context))) Ct2PackState.READY else Ct2PackState.MISSING
            if (_state.value == Ct2PackState.READY && previous != Ct2PackState.READY) _revision.value++
        }
    }

    fun install(context: Context) {
        if (!supported || _state.value == Ct2PackState.DOWNLOADING) return
        _state.value = Ct2PackState.DOWNLOADING
        val app = context.applicationContext
        scope.launch {
            mutex.withLock {
                val dir = directory(app)
                try {
                    check(dir.mkdirs() || dir.isDirectory)
                    verified = false
                    for (artifact in artifacts) {
                        currentCoroutineContext().ensureActive()
                        if (!valid(dir, artifact)) download(dir, artifact)
                    }
                    check(verify(dir))
                    _state.value = Ct2PackState.READY
                    _revision.value++
                } catch (cancelled: CancellationException) {
                    _state.value = Ct2PackState.MISSING
                    throw cancelled
                } catch (failure: Exception) {
                    // Do not log redirect URLs or signed CDN tokens.
                    timber.log.Timber.w("CT2 pack install failed: %s", failure.javaClass.simpleName)
                    verified = false
                    _state.value = Ct2PackState.FAILED
                }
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
            dir.delete()
            Ct2LyricTranslator.clearDiskCache(context)
            _state.value = Ct2PackState.MISSING
            _revision.value++
        }
    }

    suspend fun <T> withModel(context: Context, block: suspend (File) -> T): T? {
        if (!supported || _state.value == Ct2PackState.DOWNLOADING) return null
        return mutex.withLock {
            val dir = directory(context)
            if (!verify(dir)) return@withLock null
            block(dir)
        }
    }

    private fun safeUri(uri: URI): Boolean {
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme == "https" && uri.userInfo == null && (uri.port == -1 || uri.port == 443) &&
            (host == "huggingface.co" || host.endsWith(".huggingface.co") || host.endsWith(".hf.co"))
    }

    private suspend fun download(dir: File, artifact: Artifact) {
        val part = File(dir, artifact.name + ".part")
        var uri = URI(url + revision + "/" + artifact.name)
        try {
            repeat(6) {
                currentCoroutineContext().ensureActive()
                check(safeUri(uri))
                val c = uri.toURL().openConnection() as HttpURLConnection
                try {
                    c.instanceFollowRedirects = false
                    c.connectTimeout = 15_000
                    c.readTimeout = 30_000
                    c.setRequestProperty("Accept-Encoding", "identity")
                    val status = c.responseCode
                    if (status in 300..399) {
                        uri = uri.resolve(requireNotNull(c.getHeaderField("Location")))
                        return@repeat
                    }
                    check(status == 200)
                    check(c.contentLengthLong < 0 || c.contentLengthLong == artifact.size)
                    val md = MessageDigest.getInstance("SHA-256")
                    c.inputStream.buffered().use { input ->
                        part.outputStream().buffered().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                check(total <= artifact.size)
                                md.update(buffer, 0, n)
                                output.write(buffer, 0, n)
                            }
                            check(total == artifact.size)
                        }
                    }
                    check(md.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == artifact.sha)
                    check(part.renameTo(File(dir, artifact.name)))
                    return
                } finally {
                    c.disconnect()
                }
            }
            error("Too many model redirects")
        } finally {
            part.delete()
        }
    }
}
