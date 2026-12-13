package com.nikhil.yt.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cheap source-level guards for the UI work that exists specifically to avoid warming the phone.
 *
 * These do not benchmark thermals. They pin the conditions that prevent hidden/paused decorative
 * work from quietly returning during later visual refactors.
 */
class UiEnergyRegressionTest {
    private fun source(relative: String): String {
        val candidates =
            listOf(
                File("src/main/kotlin/$relative"),
                File("app/src/main/kotlin/$relative"),
            )
        return candidates.firstOrNull(File::isFile)?.readText()
            ?: error("Could not find $relative")
    }

    @Test
    fun `immersive video motion keeps a single gradient and disposes invisible preloader`() {
        val src = source("com/nikhil/yt/ui/player/CapsuleImmersiveContent.kt")
        assertTrue(src.contains("capsuleImmersiveNeedsArtworkPreload(coverImageReady, artworkTone.ready"))
        assertTrue(src.contains("internal fun ImmersiveAudioScene("))
        // Immersion now paints ONE even cheaper opaque pixel-exact album
        // background instead of its former full-screen gradient shader.
        // Guard against accidental second full-screen paint in either mode.
        assertTrue("calculate only one artwork continuation per decoded cover",
            src.split("capsuleImmersiveImageBackdropBitmap(visible, coverFraction)").size - 1 == 1)
        val preparation = src.substringAfter("val readyFrame = frame ?: return@LaunchedEffect")
            .substringBefore("matchedPaint?.let {")
        assertTrue("check cached/retained exact geometry before doing background work",
            preparation.contains("matchedPaint = immersivePaintCache[paintKey]") &&
                preparation.contains("entryScene?.takeIf { it.paintKey == paintKey }?.bitmap"))
        assertTrue("prepare only a cache miss off the UI thread",
            preparation.contains("?: withContext(Dispatchers.Default)"))
        assertTrue("no second tinted bitmap over the real photograph",
            !src.contains("matchedPaint?.second?.let { overlay ->"))
        assertTrue("VIDEO must use a neutral fallback when ambient is off",
            src.contains(".background(Color(0xFF111116))"))
        // Keep the real video compositor alive to protect the paused frame;
        // removing its surface for a fake energy saving causes black flashes.
        val video = source("com/nikhil/yt/ui/player/CapsuleVideoArtworkTransition.kt")
        assertTrue(video.contains("body.isRunning || lead.isRunning"))
        // A decoder lease must survive the morph, but decorative inertia
        // belongs to the contour, not the decoded frame itself.
        assertTrue(video.contains("else capsuleVideoMorphFitScale("))
        assertTrue(video.contains("val reveal = if (stableVideo || interfaceOwnsReveal || p == null) 1f"))
        assertTrue(video.contains("LocalPlayerFullInterfaceOwnsReveal.current"))
        assertTrue(!video.contains("playerVideoWindowScale("))
        assertTrue(!video.contains("playerVideoDestinationAlpha("))
        assertTrue(!video.contains("compactVideoScale"))
        assertTrue(video.contains("shape = directVideoShape"))
        assertTrue(video.contains("clip = !settledVideo"))
        assertTrue(!video.contains("val lag = capsuleVideoContentLag(p, lead.value, immersive)"))
        assertTrue(video.contains("scaleX = if (stableVideo) 1f"))
    }

    @Test fun `debug logging never launches QuickJS diagnostics at startup`() {
        val app = source("com/nikhil/yt/App.kt")
        assertTrue(!app.contains("QuickJsIsolatedProbe.logSelfTest("))
        assertTrue(!app.contains("QuickJsIsolatedProbe.logWatchdogRegression("))
        assertTrue(!app.contains("QuickJsIsolatedProbe.logLifecycleStress("))
        val debug = source("com/nikhil/yt/ui/screens/settings/DebugSettings.kt")
        assertTrue(debug.contains("onClick = { launchDiagnostic(0) }"))
        assertTrue(debug.contains("QuickJsIsolatedProbe.logSelfTest(context.applicationContext)"))
    }

    @Test fun `disabledDiscordRPCNeverPollsDataStoreDuringPlayerEvents`() {
        val owner = source("com/nikhil/yt/playback/presence/DiscordPresenceOwner.kt")
        assertTrue(owner.contains("LEGACY_DISCORD_GATEWAY_AVAILABLE = false"))
        assertTrue(owner.contains("if (!LEGACY_DISCORD_GATEWAY_AVAILABLE) return DiscordPresenceUpdateResult.SKIPPED"))
        val service = source("com/nikhil/yt/playback/MusicService.kt")
        val onEvents = service.substringAfter("override fun onEvents(player: Player, events: Player.Events) {")
            .substringBefore("override fun onShuffleModeEnabledChanged(")
        assertTrue(!onEvents.contains("discordPresenceOwner.ensure()"))
        assertTrue(service.contains("discordPresenceOwner.reconcile("))
        val presence = source("com/nikhil/yt/playback/presence/PlaybackPresenceCoordinator.kt")
        assertTrue(presence.contains("if (!gate.canAttempt()) return"))
        assertTrue(presence.contains("if (!LEGACY_DISCORD_GATEWAY_AVAILABLE && (!lbEnabled || lbToken.isBlank()))"))
        assertTrue(presence.contains("val song = songProvider(mediaId)"))
    }

    @Test fun `optionalWallpapersThrottleFramesButNeverReduceLyricFPS`() {
        val wallpaper = source("com/nikhil/yt/ui/player/CapsuleBackgroundEffects.kt")
        assertTrue(wallpaper.contains("delay(capsuleAmbientFrameDelayMs(compact))"))
        assertTrue(wallpaper.contains("FULL_AMBIENT_FRAME_DELAY_MS = 32L"))
        assertTrue(wallpaper.contains("if (!isVisible || !running || !motionEnabled) return@LaunchedEffect"))
        assertTrue(wallpaper.contains("val nebulaSparks = if (effect == CapsuleBackgroundEffect.NEBULA)"))
        val lyrics = source("com/nikhil/yt/ui/component/Lyrics.kt")
        assertTrue(lyrics.contains("withInfiniteAnimationFrameNanos { }"))
    }

    @Test fun `idleAudioPrefetchSleepsAndWakesOnRealPlayback`() {
        val service = source("com/nikhil/yt/playback/MusicService.kt")
        assertTrue(service.contains("AUDIO_PREFETCH_RECHECK_MS = 20_000L"))
        assertTrue(service.contains("AUDIO_PREFETCH_PAUSED_RECHECK_MS = 30_000L"))
        assertTrue(service.contains("if (isPlaying && prefetchScheduleJob?.isActive == true) prefetchUpcomingAudio()"))
        assertTrue(service.contains("Player.EVENT_PLAYBACK_PARAMETERS_CHANGED"))
    }

    @Test
    fun `mini player procedural motion stops when playback is not active`() {
        val source = source("com/nikhil/yt/ui/player/CapsuleMiniPlayer.kt")
        val normalized = source.replace(Regex("\\s+"), " ")
        assertTrue(normalized.contains(
            "val decorativeMotion = visualsActive && LocalCapsuleBackgroundMotionEnabled.current",
        ))
        assertTrue(normalized.contains(
            "animated = decorativeMotion && isPlaying && playbackState == Player.STATE_READY",
        ))
    }

    @Test
    fun `collapsed player refresh is slower than expanded player refresh`() {
        val source = source("com/nikhil/yt/ui/player/Player.kt")
        assertTrue(source.contains("state.isExpanded -> 300L"))
        assertTrue(source.contains("else -> 1_000L"))
        assertTrue(source.contains("if (!isPlaying) break"))
        assertTrue(source.contains("positionDiscontinuityRevision,"))
    }

    @Test
    fun `rapid track changes do not immediately start high resolution visual preloads`() {
        val source = source("com/nikhil/yt/ui/player/CapsuleMediaPreload.kt")
        // A 420 ms dwell still cancels speculative decoding during rapid skips,
        // but unlike 1.2 s no longer strands stable tracks behind a grey cover.
        assertTrue(source.contains("CAPSULE_VISUAL_PREFETCH_SETTLE_MS = 420L"))
        assertTrue(source.contains("delay(CAPSULE_VISUAL_PREFETCH_SETTLE_MS)"))
    }

    @Test
    fun `single artist tracks do not preload chooser portraits`() {
        val source = source("com/nikhil/yt/ui/component/ArtistSelectionItem.kt")
        assertTrue(source.contains("if (targets.size < 2) return@LaunchedEffect"))
    }

    @Test
    fun `download rows ignore unrelated download map updates`() {
        val source = source("com/nikhil/yt/playback/DownloadUtil.kt")
        assertTrue(source.contains(".distinctUntilChanged()"))
    }

    @Test
    fun `live search suggestions are debounced`() {
        val source = source("com/nikhil/yt/viewmodels/OnlineSearchSuggestionViewModel.kt")
        assertTrue(source.contains(".debounce(180L)"))
    }

    @Test
    fun `home hero artwork is decoded at display size`() {
        val source = source("com/nikhil/yt/ui/screens/HomeScreenComponents.kt")
        assertTrue(source.contains(".size(Size(requestWidthPx, requestHeightPx))"))
        assertTrue(!source.contains("song.song.thumbnailUrl?.toHighResThumbnail()"))
    }
    @Test
    fun `online playlist optional metadata is bounded by the visible viewport`() {
        val viewModel = source("com/nikhil/yt/viewmodels/OnlinePlaylistViewModel.kt")
        val screen = source("com/nikhil/yt/ui/screens/playlist/OnlinePlaylistScreen.kt")
        assertTrue("Never fetch one video count per track during playlist load",
            !viewModel.contains("prefetchViewCounts(playlistPage.songs.map"))
        assertTrue("Continuation batches must not start a whole-page metadata fan-out",
            !viewModel.contains("prefetchViewCounts(playlistContinuationPage.songs.map"))
        // Count the *semantic* bounds, not a specific lambda spelling.
        // The previous regression asserted old text from a replaced ViewModel
        // despite the newer implementation retaining the same thermal limits.
        assertTrue(viewModel.contains("videoIds.distinct().filter { it.isNotBlank() }.take(8)"))
        assertTrue(viewModel.contains("delay(250)"))
        assertTrue(viewModel.contains("Semaphore(permits = 2)"))
        assertTrue(viewModel.contains("viewCountsJob?.cancel()"))
        assertTrue(viewModel.contains("uniqueIds.filterNot { _viewCounts.value.containsKey(it) }"))
        assertTrue(screen.contains("keys.filterIsInstance<String>().filter(knownSongIds::contains)"))
        assertTrue(screen.contains("viewModel.prefetchViewCounts(emptyList())"))
        assertTrue(screen.contains("val wrappedSongs = remember(filteredSongs)"))
    }

}
