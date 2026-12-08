/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */

package com.nikhil.yt

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import android.widget.Toast.LENGTH_SHORT
import androidx.datastore.preferences.core.edit
import com.nikhil.yt.playback.audio.playbackAuthState
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.request.CachePolicy
import coil3.request.allowHardware
import coil3.request.crossfade
import com.nikhil.yt.constants.*
import com.nikhil.yt.extensions.*
import com.nikhil.yt.utils.dataStore
import com.nikhil.yt.utils.CapsuleBrand
import com.nikhil.yt.utils.PreferenceStore
import com.nikhil.yt.utils.DebugLoggingController
import com.nikhil.yt.utils.get
import com.nikhil.yt.utils.reportRecoverableException
import com.nikhil.yt.utils.reportException
import com.nikhil.yt.innertube.CapsuleAnonymousSession
import com.nikhil.yt.innertube.YouTube
import com.nikhil.yt.innertube.models.YouTubeLocale
import com.nikhil.yt.playback.audio.CapsuleInnerTubeXPlayer
import com.nikhil.yt.playback.audio.CapsuleAudioEngine
import com.nikhil.yt.lastfm.LastFM
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.content.Intent
import java.io.PrintWriter
import java.io.StringWriter
import kotlin.system.exitProcess
import timber.log.Timber
import java.net.Proxy
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean

@HiltAndroidApp
class App : Application(), SingletonImageLoader.Factory {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    internal fun launchLifecycleCleanup(block: suspend () -> Unit) =
        applicationScope.launch(Dispatchers.IO) { block() }
    @Volatile private var isInitialized = false
    private val didRunImageCacheTrim = AtomicBoolean(false)
    private val didRunQuickJsProbe = AtomicBoolean(false)
    private var webRemixWarmupJob: Job? = null

    private fun currentProcessName(): String? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            val pid = android.os.Process.myPid()
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            activityManager?.runningAppProcesses
                ?.firstOrNull { it.pid == pid }
                ?.processName
        }
    }

    override fun onCreate() {
        super.onCreate()
        // The isolated JS worker must not initialize databases, account state,
        // DataStore, credential migration, caches or network clients.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && android.os.Process.isIsolated()) return
        if (currentProcessName()?.endsWith(":capsule_js") == true) return
        instance = this

        val processName = currentProcessName()
        if (processName?.endsWith(":crash") == true) {
            return
        }

        /*
         * The VIDEO extractor is intentionally a minimal process. Do not start
         * account DataStore observers, YouTube auth, Last.fm, image cache,
         * presence or any other normal-app subsystem here. NewPipe gets only a
         * credential-free downloader from CapsuleVideoExtractorProvider.
         */
        if (processName?.endsWith(":capsule_video") == true) {
            com.nikhil.yt.playback.video.CapsuleVideoProcessDiagnostics.install(this)
            return
        }

        // Recover a DB interrupted by process death during backup restore
        // before Hilt/Room can open it. Never start with half-replaced files.
        com.nikhil.yt.viewmodels.BackupRestoreStaging.recoverInterrupted(
            getDatabasePath(com.nikhil.yt.db.InternalDatabase.DB_NAME).parentFile!!,
            com.nikhil.yt.db.InternalDatabase.DB_NAME,
        )

        PreferenceStore.start(this)
        // Convert legacy plaintext credentials to Keystore-encrypted values.
        // The secure DataStore wrapper avoids disk writes if already migrated.
        launchLifecycleCleanup {
            dataStore.edit { preferences ->
                val retired = preferences[RetiredLyricsTranslationEngineKey]
                if (preferences[RetiredLyricsLocalKey] == true ||
                    (retired != null && !retired.equals("GOOGLE", ignoreCase = true))) {
                    preferences[LyricsRussianTranslationKey] = false
                }
                preferences.remove(RetiredLyricsTranslationEngineKey)
                preferences.remove(RetiredLyricsLocalKey)
            }
            // Only delete the exact former model artifacts from private storage.
            val retiredModel = java.io.File(noBackupFilesDir, "bergamot/enru-2.1")
            listOf("model.enru.intgemm.alphas.bin", "vocab.enru.spm", "lex.50.50.enru.s2t.bin").forEach { name ->
                java.io.File(retiredModel, name).delete()
                java.io.File(retiredModel, "$name.part").delete()
            }
            retiredModel.delete()
            retiredModel.parentFile?.delete()
            // The retired OPUS model pack lives exclusively in this app-private directory.
            java.io.File(noBackupFilesDir, "opus-mt").deleteRecursively()
            java.io.File(noBackupFilesDir, "mlkit-lyrics-v1").deleteRecursively()
        }
        migrateLegacyBrandPreferences()


        // Seed all account fields from the same preference transaction before playback starts.
        PreferenceStore.snapshot()?.let { YouTube.authState = it.playbackAuthState() }
        applicationScope.launch(Dispatchers.IO) {
            dataStore.data.map { it.playbackAuthState() }.distinctUntilChanged().collect { state ->
                val sessionChanged = YouTube.authState != state
                YouTube.authState = state
                // The first DataStore emission can equal the synchronous
                // PreferenceStore snapshot; don't invalidate the same session.
                if (sessionChanged) {
                    CapsuleAnonymousSession.reset()
                    webRemixWarmupJob?.cancel()
                    CapsuleAudioEngine.cancelStartupWarmup()
                }

                // Warm WEB_REMIX even when the selected AUDIO client is VISIONOS.
                // The visitor observer below obtains missing visitorData and publishes it
                // through DataStore; this collector then starts only the shared BotGuard
                // minter warmup; stream extraction never waits for it for the new authenticated/anonymous session.
                if (!state.visitorData.isNullOrBlank() ||
                    (!state.poTokenPlayer.isNullOrBlank() && !state.poTokenGvs.isNullOrBlank())
                ) {
                    webRemixWarmupJob = applicationScope.launch(Dispatchers.IO) {
                        // Config fetch + JS runtime/player code start before the first tap.
                        // prewarm starts its independently owned work before awaiting it.
                        launch { CapsuleAudioEngine.prewarm() }
                        CapsuleAudioEngine.prewarmWebRemixForStartup()
                    }
                }
            }
        }

        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[DebugLoggingEnabledKey] ?: false }
                .distinctUntilChanged()
                .collect { enabled ->
                    DebugLoggingController.setEnabled(enabled)
                    if (enabled && com.nikhil.yt.playback.audio.QuickJsIsolatedProbe.AVAILABLE &&
                        !Build.FINGERPRINT.startsWith("robolectric", ignoreCase = true) &&
                        didRunQuickJsProbe.compareAndSet(false, true)
                    ) {
                        applicationScope.launch {
                            com.nikhil.yt.playback.audio.QuickJsIsolatedProbe.logSelfTest(this@App)
                        }
                    }
                }
        }

        initializeCriticalSync()
        initializeDeferredAsync()
    }

    private fun migrateLegacyBrandPreferences() {
        applicationScope.launch(Dispatchers.IO) {
            try {
                dataStore.edit { preferences ->
                    com.nikhil.yt.constants.migrateRetiredPlayerDesign(preferences)
                    if (
                        preferences[DiscordActivityButton2LabelKey] ==
                        CapsuleBrand.LEGACY_DISCORD_BUTTON_LABEL
                    ) {
                        preferences[DiscordActivityButton2LabelKey] =
                            CapsuleBrand.DEFAULT_DISCORD_BUTTON_LABEL
                    }
                    if (
                        preferences[DiscordActivityButton2CustomUrlKey] ==
                        CapsuleBrand.LEGACY_REPOSITORY_URL
                    ) {
                        preferences[DiscordActivityButton2CustomUrlKey] =
                            CapsuleBrand.REPOSITORY_URL
                    }
                    // Revoke the locally retained legacy Discord user-token credential.
                    preferences.remove(DiscordTokenKey)
                    preferences.remove(DiscordUsernameKey)
                    preferences.remove(DiscordNameKey)
                    preferences[EnableDiscordRPCKey] = false
                }
            } catch (error: Exception) {
                reportRecoverableException("App", "migrate legacy Discord branding", error)
            }
        }
    }

    private fun initializeCriticalSync() {
        val locale = Locale.getDefault()
        val languageTag = locale.toLanguageTag().replace("-Hant", "")
        YouTube.locale = YouTubeLocale(
            gl = locale.country.takeIf { it in CountryCodeToName } ?: "US",
            hl = locale.language.takeIf { it in LanguageCodeToName }
                ?: languageTag.takeIf { it in LanguageCodeToName }
                ?: "en"
        )
        LastFM.initialize(
            apiKey = BuildConfig.LASTFM_API_KEY,
            secret = BuildConfig.LASTFM_SECRET
        )
    }

    private fun initializeDeferredAsync() {
        applicationScope.launch(Dispatchers.IO) {
            try {
                val prefs = dataStore.data.first()

                prefs[ContentCountryKey]?.takeIf { it != SYSTEM_DEFAULT }?.let { country ->
                    YouTube.locale = YouTube.locale.copy(gl = country)
                }
                prefs[ContentLanguageKey]?.takeIf { it != SYSTEM_DEFAULT }?.let { lang ->
                    YouTube.locale = YouTube.locale.copy(hl = lang)
                }

                LastFM.sessionKey = prefs[LastFMSessionKey]

                /*
                 * This flag still controls the legacy anonymous web session.
                 * Modern AUDIO has its own InnerTubeX TokenProvider and does not
                 * use this preference as a gate for Web BotGuard PoTokens.
                 */
                YouTube.webClientPoTokenEnabled = prefs[WebClientPoTokenEnabledKey] ?: false

                // Do not auto-enable Media3 audio offload here. Before a selected
                // audio format and route exist, support is UNKNOWN. Offload stays
                // disabled for unset preferences; an explicit user choice survives.

                if (prefs[ProxyEnabledKey] == true) {
                    try {
                        val proxyUrl = requireNotNull(prefs[ProxyUrlKey]) {
                            "Proxy is enabled but its URL is missing"
                        }
                        YouTube.proxy = Proxy(
                            prefs[ProxyTypeKey].toEnum(defaultValue = Proxy.Type.HTTP),
                            proxyUrl.toInetSocketAddress()
                        )
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@App, "Failed to parse proxy url.", LENGTH_SHORT).show()
                        }
                        reportException(e)
                    }
                    YouTube.streamBypassProxy = prefs[StreamBypassProxyKey] == true
                }

                if (prefs[UseLoginForBrowse] != false) {
                    YouTube.useLoginForBrowse = true
                }

                isInitialized = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Timber.e(e, "Error during deferred initialization")
                reportException(e)
            }
        }

        // The visitor bootstrap is a real network request. Robolectric runs
        // on a desktop JVM (no AndroidKeyStore) and must never launch this
        // background network/write side effect during unrelated unit tests.
        // Production initialization and credential encryption stay unchanged.
        if (!Build.FINGERPRINT.startsWith("robolectric", ignoreCase = true)) {
        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[VisitorDataKey] }
                .distinctUntilChanged()
                .collect { visitorData ->
                    visitorData
                            ?.trim()
                            ?.takeIf { it.isNotBlank() && it != "null" }
                            ?: YouTube.visitorData().onFailure {
                                reportException(it)
                            }.getOrNull()?.also { newVisitorData ->
                                dataStore.edit { settings ->
                                    settings[VisitorDataKey] = newVisitorData
                                }
                            }

                    // Publishing through DataStore keeps visitor/account/token updates coherent.
                    // The auth collector above independently warms WEB_REMIX once it arrives,
                    // regardless of the currently selected playback client.

                }
        }
        }

        // Robolectric JVM tests must report background exceptions to Gradle.
        // Installing our production crash handler inside the test worker would
        // kill the entire executor with exitProcess(2), hiding the actual error
        // and aborting every remaining test.
        if (!Build.FINGERPRINT.startsWith("robolectric", ignoreCase = true)) {
        try {
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    val sw = StringWriter()
                    val pw = PrintWriter(sw)
                    throwable.printStackTrace(pw)
                    val stack = sw.toString()
                    // The crash activity may fail to open after low-memory
                    // termination or process death. Persist a bounded stack
                    // synchronously before handing off to the crash process.
                    // This file is private to the app and never uploaded.
                    runCatching {
                        val target = java.io.File(filesDir, "capsule-last-crash.txt")
                        val temp = java.io.File(filesDir, "capsule-last-crash.tmp")
                        temp.writeText(
                            "Capsule Music\n" +
                                "Time: " + java.util.Date() + "\n" +
                                "Build: " + BuildConfig.GIT_COMMIT + "\n" +
                                "Thread: " + thread.name + "\n\n" +
                                stack.take(160_000),
                        )
                        if (!temp.renameTo(target)) {
                            temp.copyTo(target, overwrite = true)
                            temp.delete()
                        }
                    }

                    val intent = Intent(this@App, DebugActivity::class.java).apply {
                        putExtra(DebugActivity.EXTRA_STACK_TRACE, stack)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    startActivity(intent)
                    try { Thread.sleep(100) } catch (_: InterruptedException) {}
                } catch (e: Exception) {
                    reportException(e)
                } finally {
                    android.os.Process.killProcess(android.os.Process.myPid())
                    exitProcess(2)
                }
            }
        } catch (e: Exception) {
            reportException(e)
        }
        }
        applicationScope.launch(Dispatchers.IO) {
            dataStore.data
                .map { it[LastFMSessionKey] }
                .distinctUntilChanged()
                .collect { sessionKey ->
                    LastFM.sessionKey = sessionKey
                }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val smartTrimmer = dataStore[SmartTrimmerKey] ?: false
        val imageCacheConfig = resolveImageDiskCacheConfig(dataStore[MaxImageCacheSizeKey])

        val diskCache = DiskCache.Builder()
            .directory(cacheDir.resolve("coil"))
            .maxSizeBytes(imageCacheConfig.maxSizeBytes)
            .build()

        if (smartTrimmer && imageCacheConfig.policy == CachePolicy.ENABLED && didRunImageCacheTrim.compareAndSet(false, true)) {
            applicationScope.launch(Dispatchers.IO) { trimImageDiskCache(diskCache) }
        }

        return ImageLoader.Builder(this)
            .components { add(com.nikhil.yt.playback.DownloadedArtworkInterceptor(this@App)) }
            .crossfade(true)
            .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            .diskCache(diskCache)
            .diskCachePolicy(imageCacheConfig.policy)
            .build()
    }

    private fun trimImageDiskCache(diskCache: DiskCache) {
        try {
            val limitBytes = diskCache.maxSize
            if (limitBytes <= 0L || limitBytes == Long.MAX_VALUE) return

            val dir = java.io.File(diskCache.directory.toString())
            if (!dir.exists()) return

            val files = dir.walkTopDown().filter { it.isFile }.sortedBy { it.lastModified() }.toList()
            var currentSize = files.sumOf { it.length() }
            if (currentSize <= limitBytes) return

            for (file in files) {
                if (currentSize <= limitBytes) break
                val size = file.length()
                if (runCatching { file.delete() }.getOrDefault(false)) currentSize -= size
            }
        } catch (error: Exception) {
            reportRecoverableException("App", "trim image disk cache", error)
        }
    }

    companion object {
        lateinit var instance: App
            private set

        fun forgetAccount(context: Context) {
            CoroutineScope(Dispatchers.IO).launch {
                context.dataStore.edit { settings ->
                    settings.remove(InnerTubeCookieKey)
                    settings.remove(PoTokenKey)
                    settings.remove(VisitorDataKey)
                    settings.remove(DataSyncIdKey)
                    settings.remove(AccountNameKey)
                    settings.remove(AccountEmailKey)
                    settings.remove(AccountChannelHandleKey)
                }
            }
        }
    }
}

internal data class ImageDiskCacheConfig(
    val policy: CachePolicy,
    val maxSizeBytes: Long,
)

internal fun resolveImageDiskCacheConfig(maxImageCacheSizeMb: Int?): ImageDiskCacheConfig {
    val sizeMb = maxImageCacheSizeMb ?: 512
    if (sizeMb == 0) return ImageDiskCacheConfig(policy = CachePolicy.DISABLED, maxSizeBytes = 1L)
    if (sizeMb < 0) return ImageDiskCacheConfig(policy = CachePolicy.ENABLED, maxSizeBytes = Long.MAX_VALUE)
    val bytesPerMb = 1024L * 1024L
    val safeSizeMb = sizeMb.toLong().coerceAtMost(Long.MAX_VALUE / bytesPerMb)
    return ImageDiskCacheConfig(policy = CachePolicy.ENABLED, maxSizeBytes = safeSizeMb * bytesPerMb)
}
