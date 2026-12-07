/*
 * Capsule MUSIC
 *
 * Capsule is the only full-player skin. Playback, queue, lyrics providers and
 * media-session behaviour remain owned by the existing application services.
 *
 * Licensed under GPL-3.0
 */

package com.nikhil.yt.ui.player

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import android.content.res.Configuration
import android.net.Uri

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import com.nikhil.yt.ui.motion.CapsuleStandardEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.rememberCoroutineScope
import com.nikhil.yt.constants.CapsuleScrollToLyricsKey
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.navigation.NavController
import com.kyant.backdrop.Backdrop
import com.nikhil.yt.LocalPlayerConnection
import com.nikhil.yt.constants.CapsulePlayerDesign
import com.nikhil.yt.constants.CapsulePlayerDesignKey
import com.nikhil.yt.constants.ReleaseAppearanceDefaults
import com.nikhil.yt.constants.DarkModeKey
import com.nikhil.yt.constants.MiniPlayerHeight
import com.nikhil.yt.constants.MiniPlayerBackgroundStyle
import com.nikhil.yt.constants.MiniPlayerBackgroundStyleKey
import com.nikhil.yt.constants.PlayerBackgroundStyle
import com.nikhil.yt.constants.PlayerBackgroundStyleKey
import com.nikhil.yt.constants.CapsuleVideoAmbientBackgroundKey
import com.nikhil.yt.playback.video.CapsulePlaybackMode
import com.nikhil.yt.discovery.ExperimentalArtistRoute
import com.nikhil.yt.models.MediaMetadata
import com.nikhil.yt.models.mergeArtistCredits
import com.nikhil.yt.models.toMediaMetadata
import com.nikhil.yt.ui.component.BottomSheet
import com.nikhil.yt.ui.component.BottomSheetState
import com.nikhil.yt.ui.component.playerHandoffSurfaceAlpha
import com.nikhil.yt.ui.component.playerClassicSurfaceAlpha
import com.nikhil.yt.ui.component.playerBackdropContentAlpha
import com.nikhil.yt.ui.component.LocalBottomSheetPageState
import com.nikhil.yt.ui.component.LocalPlayerStableVideoWindow
import com.nikhil.yt.ui.component.LocalPlayerPreparingContent
import com.nikhil.yt.ui.component.LocalMenuState
import com.nikhil.yt.ui.component.MenuPresentation
import com.nikhil.yt.ui.component.rememberBottomSheetState
import com.nikhil.yt.ui.menu.PlayerMenu
import com.nikhil.yt.ui.screens.settings.DarkMode
import com.nikhil.yt.ui.utils.ShowMediaInfo
import com.nikhil.yt.utils.rememberEnumPreference
import com.nikhil.yt.utils.rememberPreference
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.PI

/** Compact lyrics document: keep several readable lines but avoid a second full-height panel.
 *  This only affects scroll-to-lyrics mode; the fullscreen lyrics layout is unchanged. */
internal fun capsuleInlineLyricsCardHeight(viewportHeight: Dp): Dp =
    (viewportHeight * 0.74f).coerceIn(300.dp, 540.dp)

/** An empty Media3 artwork string must not shadow an already cached thumbnail. */
internal fun capsulePlayerArtworkUrl(playbackUrl: String?, cachedUrl: String?): String? =
    playbackUrl?.takeIf { it.isNotBlank() }
        ?: cachedUrl?.takeIf { it.isNotBlank() }

internal fun capsulePlayerDesignForOrientation(
    selected: CapsulePlayerDesign,
    isLandscape: Boolean,
): CapsulePlayerDesign =
    if (isLandscape) {
        CapsulePlayerDesign.LIGHT
    } else {
        selected
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheetPlayer(
    state: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
    pureBlack: Boolean,
    backAction: com.nikhil.yt.ui.component.PlayerBackAction? = null,
    miniPlayerBackdrop: Backdrop? = null,
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val playerConnection = LocalPlayerConnection.current ?: return

    var showInlineLyrics by rememberSaveable {
        mutableStateOf(false)
    }
    val (scrollToLyricsPreference, _) = rememberPreference(CapsuleScrollToLyricsKey, false)
    val inlineLyricsScroll = rememberScrollState()
    val playerScope = rememberCoroutineScope()

    val queueSheetState =
        rememberBottomSheetState(
            dismissedBound = 0.dp,
            expandedBound = state.expandedBound,
            collapsedBound = 0.dp,
            initialAnchor = 1,
        )

    var playerSceneExposed by remember { mutableStateOf(true) }
    val lyricsUsePlayerTheme by rememberPreference(
        com.nikhil.yt.constants.LyricsUsePlayerThemeKey,
        ReleaseAppearanceDefaults.usePlayerThemeInLyrics,
    )
    val playerDesign by rememberEnumPreference(CapsulePlayerDesignKey, ReleaseAppearanceDefaults.playerDesign)
    val configuration = LocalConfiguration.current
    val isLandscape =
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Custom Capsule layouts are portrait-authored. Landscape always presents the original
    // fixed Light layout without changing the saved preference. CapsulePlayerContent deliberately
    // keeps CanvasV2 out of landscape, so the short/wide viewport cannot rewrite portrait state.
    val effectivePlayerDesign =
        capsulePlayerDesignForOrientation(
            selected = playerDesign,
            isLandscape = isLandscape,
        )

    val playerBackground by
        rememberEnumPreference(
            key = PlayerBackgroundStyleKey,
            defaultValue = ReleaseAppearanceDefaults.playerBackground,
        )
    val miniPlayerBackground by
        rememberEnumPreference(
            MiniPlayerBackgroundStyleKey,
            ReleaseAppearanceDefaults.miniPlayerBackground,
        )

    val systemDark = isSystemInDarkTheme()
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
    val useBlackBackground =
        remember(systemDark, darkTheme, pureBlack) {
            val effectiveDark =
                if (darkTheme == DarkMode.AUTO) systemDark else darkTheme == DarkMode.ON
            effectiveDark && pureBlack
        }

    val playbackState by playerConnection.playbackState.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val playbackError by playerConnection.error.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val videoPlaybackState by playerConnection.service.videoPlaybackState.collectAsState()
    // Keep one authoritative track-scoped aspect alive even when the FULL
    // subtree is disposed, so opening cannot regress to provisional 16:9.
    val sharedVideoSize = rememberCapsuleVideoDisplaySize(playerConnection.service, mediaMetadata?.id)
    val sharedVideoGeometry = remember(mediaMetadata?.id, sharedVideoSize) {
        CapsuleSharedVideoGeometry(mediaMetadata?.id, sharedVideoSize)
    }
    val miniVideoAspectCorrection: () -> Float = remember(state) {
        {
            if (state.classicPlayerPresentation) {
                val p = state.visualProgress
                val x = com.nikhil.yt.ui.component.playerMiniApproach(p)
                val y = com.nikhil.yt.ui.component.playerMiniHeightScale(p)
                if (x.isFinite() && y.isFinite() && x > 0f && y > 0f) x / y else 1f
            } else 1f
        }
    }
    val videoAmbientEnabled by rememberPreference(CapsuleVideoAmbientBackgroundKey, false)
    // Read the last real video colour field BEFORE the video surface resumes.
    // A process/Activity restart must not show the ordinary album wallpaper
    // until the user presses Play. Persist only a 20x16 colour field, not video.
    var videoAmbientFrame by remember(mediaMetadata?.id) {
        mutableStateOf(
            if (videoAmbientEnabled) CapsuleVideoAmbientResume.get(context, mediaMetadata?.id)
            else null,
        )
    }
    val videoAmbientSink: (CapsuleVideoAmbientFrame) -> Unit =
        remember(context, mediaMetadata?.id) {
            { sample ->
                if (sample.mediaId == mediaMetadata?.id) {
                    videoAmbientFrame = sample
                    CapsuleVideoAmbientResume.put(context, sample)
                }
            }
        }
    val positionDiscontinuityRevision by playerConnection.positionDiscontinuityRevision.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val currentSongLiked = currentSong?.song?.liked == true
    val canSkipNext by playerConnection.canSkipNext.collectAsState()
    val automix by playerConnection.service.automixItems.collectAsState()

    /*
     * Playback metadata can arrive before Room relations. Merge the richer
     * local artist/album information as soon as it becomes available, but keep
     * the same MediaMetadata object shape used by the rest of the player.
     */
    val karaokeState by playerConnection.service.karaokeVersionState.collectAsState()
    val enrichedMetadata =
        remember(mediaMetadata, currentSong, karaokeState) {
            val metadata = mediaMetadata ?: return@remember null
            // Room's currentSong flow can lag one media item behind Media3.
            // Never hydrate a new track with the old track's artwork or credits.
            val currentSongForTrack = currentSong?.takeIf { it.id == metadata.id }
            val localArtistCredits = currentSongForTrack?.toMediaMetadata()?.artists.orEmpty()
            val enrichedArtists =
                if (karaokeState.active && karaokeState.original?.id == metadata.id) {
                    karaokeState.display(karaokeState.original)?.artists.orEmpty()
                } else mergeArtistCredits(
                    primary = metadata.artists,
                    secondary = localArtistCredits,
                )

            val album =
                metadata.album
                    ?: currentSongForTrack?.album?.let {
                        MediaMetadata.Album(
                            id = it.id,
                            title = it.title,
                        )
                    }
                    ?: currentSongForTrack?.song?.albumId?.let { albumId ->
                        MediaMetadata.Album(
                            id = albumId,
                            title = currentSongForTrack?.song?.albumName.orEmpty(),
                        )
                    }

            metadata.copy(
                artists = enrichedArtists,
                // Media3 may temporarily publish an empty artwork URL on a
                // freshly selected track. An empty string is NOT a valid
                // image, and previously masked the already cached Room art
                // until navigation/track switching forced a new composition.
                thumbnailUrl = capsulePlayerArtworkUrl(
                    metadata.thumbnailUrl, currentSongForTrack?.song?.thumbnailUrl,
                ),
                album = album,
                // Media3 can temporarily omit the explicit flag; never borrow
                // the previous track's E, only the matching local song's flag.
                explicit = metadata.explicit || currentSongForTrack?.song?.explicit == true,
            )
        }

    val onScreen = appIsOnScreen()
    val requestedVideoOutput by remember(state, onScreen) {
        derivedStateOf {
            capsuleVideoOutputPlacement(onScreen, state.isCollapsed, state.isExpandedOrExpanding,
                state.isDismissedOrDismissing, state.visualProgress)
        }
    }
    // Capture while the outgoing TextureView is still attached and bound.
    // Disposing it first can make getBitmap return an empty buffer on some GPUs.
    var videoOutputPlacement by remember(state, playerConnection) { mutableStateOf(requestedVideoOutput) }
    LaunchedEffect(requestedVideoOutput, playerConnection) {
        if (videoOutputPlacement != requestedVideoOutput) {
            playerConnection.service.videoFrameRetention?.retainCurrentHandoffFrame()
            videoOutputPlacement = requestedVideoOutput
        }
    }
    com.nikhil.yt.ui.component.PlayerTransitionLifetime(state, onScreen)

    // Sample the current Immersion cover while MINI is still displayed.
    // Previously colour extraction did not start until the sheet opened;
    // a quick tap had to wait for multiple sequential image decodes.
    val warmedImmersiveTone = if (effectivePlayerDesign == CapsulePlayerDesign.IMMERSIVE) {
        rememberImmersiveEdgeColor(
            mediaMetadata = enrichedMetadata,
            // Preload as soon as playback metadata exists, even while the
            // mini-player is still transitioning out of Dismissed.
            enabled = onScreen && !enrichedMetadata?.thumbnailUrl.isNullOrBlank(),
            refreshOnOpen = state.isExpandedOrExpanding,
            visibleArtworkAspectRatio = configuration.screenWidthDp.toFloat() /
                immersiveArtworkHeight(configuration.screenHeightDp.dp).value.coerceAtLeast(1f),
        )
    } else null
    // Keep already decoded artwork across Android STOP/START and mini/full handoffs.
    // The full visual tree is still unmounted off-screen to avoid animation/CPU work.
    // Only a few existing painters remain; no off-screen image requests are made.
    val decodedArtworkCache = remember {
        mutableStateMapOf<String, Pair<String, Painter>>()
    }
    val immersiveSceneMemory = remember { ImmersiveSceneMemory() }


    var position by remember(mediaMetadata?.id) {
        mutableLongStateOf(playerConnection.service.capsuleTimelinePlayer.currentPosition.coerceAtLeast(0L))
    }
    var duration by remember(mediaMetadata?.id) {
        mutableLongStateOf(playerConnection.service.capsuleTimelinePlayer.duration)
    }
    var sliderPosition by remember(mediaMetadata?.id) {
        mutableStateOf<Long?>(null)
    }

    /*
     * The clock that drives the progress bar and the time readouts stops with the screen.
     *
     * Composition does not stop when the app is backgrounded, so this loop used to keep waking
     * every 300ms to read a position nobody could see and recompose the whole player around it.
     * Playback position is the service's business, not this screen's; this is only the readout.
     * Coming back restarts the loop, which reads immediately, so nothing is stale on return.
     */
    LaunchedEffect(
        mediaMetadata?.id,
        videoPlaybackState.presentingVideo,
        videoPlaybackState.videoId,
        positionDiscontinuityRevision,
        playbackState,
        isPlaying,
        sliderPosition,
        onScreen,
        playerSceneExposed,
        state.isDismissed,
        queueSheetState.isExpanded,
    ) {
        if (sliderPosition != null) return@LaunchedEffect
        // The existing visible timeline also owns the finite window transition.
        // Lyrics owns its own visible progress readout. Do not keep the hidden player clock alive
        // underneath it, and do not poll anything after the whole sheet was dismissed.
        if (!onScreen || !playerSceneExposed || state.isDismissed || queueSheetState.isExpanded) return@LaunchedEffect

        while (isActive) {
            position = playerConnection.service.capsuleTimelinePlayer.currentPosition.coerceAtLeast(0L)
            duration =
                playerConnection.service.capsuleTimelinePlayer.duration
                    .takeIf { it > 0L && it != C.TIME_UNSET }
                    ?: C.TIME_UNSET
            if (!isPlaying) break
            delay(
                when {
                    state.isExpanded -> 300L
                    else -> 1_000L
                },
            )
        }
    }

    LaunchedEffect(canSkipNext, automix) {
        if (!canSkipNext) {
            automix.firstOrNull()?.let { next ->
                playerConnection.service.addToQueueAutomix(next, 0)
            }
        }
    }

    // A matching saved sample is usable as soon as VIDEO returns, even
    // paused. Different-track colours must never leak into the next song.
    LaunchedEffect(enrichedMetadata?.id, videoAmbientEnabled) {
        if (!videoAmbientEnabled) {
            videoAmbientFrame = null
        } else if (videoAmbientFrame?.mediaId != enrichedMetadata?.id) {
            videoAmbientFrame = CapsuleVideoAmbientResume.get(context, enrichedMetadata?.id)
        }
    }
    // Buffering and a recovered decoder may temporarily clear firstFrameReady.
    // The last valid VIDEO field must not blink back to the album gradient.
    var videoFrameWasPresented by remember(enrichedMetadata?.id, videoPlaybackState.videoId) {
        mutableStateOf(false)
    }
    LaunchedEffect(videoPlaybackState.mode, videoPlaybackState.preferredMode,
        videoPlaybackState.presentingVideo, enrichedMetadata?.id) {
        if (videoPlaybackState.preferredMode != CapsulePlaybackMode.VIDEO ||
            videoPlaybackState.mode != CapsulePlaybackMode.VIDEO
        ) videoFrameWasPresented = false
        else if (videoPlaybackState.presentingVideo) videoFrameWasPresented = true
    }
    val videoBackdropActive = capsuleVideoAmbientShouldStayVisible(
        videoPlaybackState, enrichedMetadata?.id, videoAmbientEnabled,
        everPresentedFrame = videoFrameWasPresented,
    )
    val activeVideoAmbientBands = videoAmbientFrame?.takeIf { sample ->
        videoBackdropActive && sample.mediaId == enrichedMetadata?.id
    }?.bands
    val retainedVideoAmbient = videoAmbientFrame?.takeIf { frame ->
        videoAmbientEnabled && frame.mediaId == enrichedMetadata?.id
    }
    val retainedVideoAmbientBands = retainedVideoAmbient?.bands
    val activeVideoAmbientField = retainedVideoAmbient?.takeIf {
        videoBackdropActive
    }?.field
    val videoAmbientOverlayAlpha = remember { Animatable(if (activeVideoAmbientBands != null) 1f else 0f) }
    var videoAmbientOverlayMounted by remember { mutableStateOf(activeVideoAmbientBands != null) }
    LaunchedEffect(activeVideoAmbientBands != null) {
        if (activeVideoAmbientBands != null) {
            videoAmbientOverlayMounted = true
            videoAmbientOverlayAlpha.animateTo(
                1f, tween(durationMillis = 300),
            )
        } else {
            videoAmbientOverlayAlpha.animateTo(
                0f, tween(durationMillis = 240),
            )
            videoAmbientOverlayMounted = false
        }
    }
    val videoAmbientCaptureActive =
        videoBackdropActive && onScreen &&
            state.isExpandedOrExpanding && !state.isAnimationRunning && !showInlineLyrics

    // A hidden inline-lyrics card must not force an EXTRA artwork request
    // while the user is simply listening. Derived state changes only when
    // the scroll leaves/returns to zero, not on every gesture pixel.
    val inlineArtworkIntent by remember(inlineLyricsScroll) {
        derivedStateOf { inlineLyricsScroll.value > 0 }
    }
    val needsArtworkPalette =
        onScreen &&
            enrichedMetadata != null &&
            (miniPlayerBackground != MiniPlayerBackgroundStyle.THEME ||
                // Even a THEME mini-player needs an artwork palette for the
                // compact lyrics gradient; it must not fall back to flat ink.
                (scrollToLyricsPreference && !isLandscape && inlineArtworkIntent) ||
                (showInlineLyrics && lyricsUsePlayerTheme) ||
                (effectivePlayerDesign != CapsulePlayerDesign.IMMERSIVE &&
                    playerBackground != PlayerBackgroundStyle.DEFAULT))
    val artworkScene =
        rememberCapsuleArtworkScene(
            mediaMetadata = enrichedMetadata,
            enabled = needsArtworkPalette,
            refreshOnOpen = state.isExpandedOrExpanding,
            // Colour-only backdrops can gently settle after a delayed decode
            // instead of snapping from their neutral first frame. Immersion,
            // Scene Light and Star retain atomic colour + spatial-field swaps,
            // preventing the old stripe/threshold flicker regressions.
            animatePalette = effectivePlayerDesign != CapsulePlayerDesign.IMMERSIVE &&
                playerBackground != PlayerBackgroundStyle.SCENE_LIGHT &&
                playerBackground != PlayerBackgroundStyle.CAPSULE_STAR,
            // Preserve the last painted palette across STOP/START; pause extraction, not pixels.
            retainWhenDisabled = true,
        )

    /*
     * Exactly one expensive 960px preparation owner per visible track:
     * Immersion's crop sampler OR the Light/mini color-field sampler OR
     * this fallback preloader. Previously all three could request the
     * same song concurrently, wasting network and heating the device.
     * Artist portraits remain eligible for their normal delayed preload.
     */
    if (onScreen) {
        PreloadCapsuleTrackAssets(
            mediaMetadata = enrichedMetadata,
            skipArtworkPrefetch = state.shouldLayerAboveCollapsedChrome ||
                needsArtworkPalette ||
                effectivePlayerDesign == CapsulePlayerDesign.IMMERSIVE ||
                (enrichedMetadata?.id?.let(decodedArtworkCache::containsKey) == true),
        )
    }

    val gradientColors = artworkScene.colors

    val textColor =
        when {
            // Ambient video always paints a dark, derived backdrop even when
            // the user's ordinary skin uses the light/default theme.
            activeVideoAmbientBands != null -> Color.White
            playerBackground == PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
            else -> Color.White
        }

    val backdropNeedsClock =
        when (playerBackground) {
            PlayerBackgroundStyle.GLOW_ANIMATED,
            PlayerBackgroundStyle.CAPSULE_STAR,
            PlayerBackgroundStyle.NEBULA,
            -> true

            else -> false
        }
    val pageIsDrawn by remember(state) { derivedStateOf {
        !state.playerMotion || state.classicPlayerPresentation ||
            com.nikhil.yt.ui.component.playerPageVisible(state.visualProgress)
    } }
    val backdropTimelineRunning =
        backdropNeedsClock &&
            !state.isAnimationRunning &&
            effectivePlayerDesign != CapsulePlayerDesign.IMMERSIVE &&
            state.shouldLayerAboveCollapsedChrome &&
            pageIsDrawn &&
            onScreen &&
            isPlaying &&
            playbackState == Player.STATE_READY &&
            !videoPlaybackState.presentingVideo &&
            !queueSheetState.isExpanded &&
            (playerSceneExposed || (showInlineLyrics && lyricsUsePlayerTheme &&
                !(scrollToLyricsPreference && !isLandscape)))
    val sharedBackdropAnimationTime =
        rememberCapsuleAnimationTime(
            compact = false,
            running = backdropTimelineRunning,
        )

    // Parent Player owns BACK as one unit. Lyrics/Queue may choose what BACK does only while
    // the Player's semantic target is Expanded.
    val handlePlayerBack: () -> Unit = {
        when {
            showInlineLyrics && state.isExpandedOrExpanding -> showInlineLyrics = false
            queueSheetState.isExpandedOrExpanding ->
                queueSheetState.collapseSoft()
            state.isExpandedOrExpanding -> {
                if (scrollToLyricsPreference && inlineLyricsScroll.value > 0) {
                    playerScope.launch { inlineLyricsScroll.animateScrollTo(0) }
                } else {
                    state.collapseSoft()
                }
            }
        }
    }
    val currentPlayerBack by androidx.compose.runtime.rememberUpdatedState(handlePlayerBack)
    if (backAction == null) {
        BackHandler(enabled = state.isExpandedOrExpanding) { currentPlayerBack() }
    } else {
        androidx.compose.runtime.DisposableEffect(backAction) {
            backAction.callback = { currentPlayerBack() }
            onDispose { backAction.callback = null }
        }
    }

    PlaybackErrorOverlay(
        mediaId = mediaMetadata?.id,
        error = playbackError,
        visible = onScreen && state.isExpandedOrExpanding,
        retry = playerConnection.service::retryCurrentFromFreshStream,
    )

    // 12915.mp4: the extra full-height compact 'plate' was the grey rectangle left after the
    // real album vanished on close. The accepted main-sheet presentation no longer needs it:
    // it already retains the actual Mini and prepares the real fullscreen artwork early.
    // Generic sheets still use the original compact transition material.
    val showCompactTransitionPlate by remember(state) {
        derivedStateOf { !state.playerMotion && state.visualProgress < 0.5f }
    }
    val showPlayerBackdrop by remember(state, effectivePlayerDesign) {
        derivedStateOf {
            effectivePlayerDesign != CapsulePlayerDesign.IMMERSIVE &&
                (
                    if (state.playerMotion) state.isExpandedOrExpanding ||
                        state.isAnimationRunning || state.compactOpenPress ||
                        com.nikhil.yt.ui.component.playerPageVisible(state.visualProgress)
                    else state.visualProgress > state.contentHandoffPoint
                )
        }
    }

    CompositionLocalProvider(
        LocalPlayerStableVideoWindow provides
            (videoPlaybackState.presentingVideo || videoPlaybackState.needsSurface),
    ) {
    BottomSheet(
        state = state,
        modifier = modifier,
        backgroundColor = if (effectivePlayerDesign == CapsulePlayerDesign.IMMERSIVE && !videoPlaybackState.presentingVideo)
            warmedImmersiveTone?.takeIf { it.ready }?.edge ?: playerSurfaceColor(useBlackBackground)
        else playerSurfaceColor(useBlackBackground),
        // Full-player transitions are tap-to-open / Android-Back-to-close.
        // Only the docked Mini retains its independent swipe-down-to-clear gesture.
        gesturesEnabled = false,
        compactSwipeDismissEnabled = true,
        allowSwipeDismiss = false,
        dismissOnlyFromCollapsed = true,
        backHandlerEnabled = false,
        collapsedContentHeight = MiniPlayerHeight,
        // Keep the compact card inset for dock hit-testing; the destination is full-width
        // from its first visible frame and inherits only the vertical dock geometry.
        collapsedHorizontalInset = 12.dp,
        collapsedTopCornerRadius = 14.dp,
        // Paint the shell solid before artwork arrives; the old translucent material
        // revealed the Home UI THROUGH the cover in the middle of the rise.
        surfaceAlpha = if (state.classicPlayerPresentation)
            ::playerClassicSurfaceAlpha
        else ::playerHandoffSurfaceAlpha,
        onDismiss = {
            playerConnection.service.stopAndClearPlayback()
        },
        collapsedContent = {
            val miniVisible = onScreen && state.compactSurfaceVisible
            CompositionLocalProvider(
                LocalMiniVideoPalette provides retainedVideoAmbient,
                LocalCapsuleVideoGeometry provides sharedVideoGeometry,
                LocalCapsuleMiniVideoAspectCorrection provides miniVideoAspectCorrection,
            ) {
            MiniPlayer(
                // Avoid propagating the full-player's 300ms progress clock into a subtree that is
                // completely covered. As soon as the collapse animation leaves the expanded
                // anchor, live values are restored before the mini-player is visibly exposed.
                position = position,
                duration = duration,
                pureBlack = pureBlack,
                visible = miniVisible,
                // Retain native mini composition and decoded artwork while the full player covers it.
                // Position updates and decorative motion remain gated; no redraw of the hidden card.
                keepWarm = onScreen && state.playerMotion && !state.isDismissed,
                glassBackdrop = miniPlayerBackdrop,
                // PlayerWindow fades the entire Mini once, including its background.
                foregroundAlpha = { 1f },
                foregroundInteractive = state.compactForegroundAcceptsInput,
                allowVideoPreview = videoOutputPlacement == CapsuleVideoOutputPlacement.MINI,
            )
            }
        },
        backgroundContent = {
            // Generic sheets keep their old bridge. The classic player intentionally does NOT
            // draw a second grey full-height placeholder; it reveals its actual artwork instead.
            if (showCompactTransitionPlate) {
                CapsuleCompactSurfaceBackground(
                    style = miniPlayerBackground,
                    pureBlack = pureBlack,
                    colors = gradientColors,
                    modifier = Modifier.fillMaxSize(),
                    animated = false,
                )
            }
            if (showPlayerBackdrop || (LocalPlayerPreparingContent.current &&
                    effectivePlayerDesign != CapsulePlayerDesign.IMMERSIVE)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            // Both player windows own the opacity of the composited surface.
                            // A second backdrop fade exposes a grey plate during the reveal.
                            alpha = if (state.playerMotion) 1f
                                else playerBackdropContentAlpha(state.visualProgress, state.contentHandoffPoint)
                        }
                        .background(playerSurfaceColor(useBlackBackground))
                        .drawWithContent { if (!showInlineLyrics || playerSceneExposed) drawContent() },
                ) {
                    // Keep the original artwork backdrop alive under the
                    // temporary video ambience. Both entry and exit crossfade
                    // on the GPU; palette samples NEVER replace it abruptly.
                    // Keep the prepared artwork scene for reversal, but do not
                    // shade another full-page layer beneath opaque video light.
                    Box(Modifier.fillMaxSize().drawWithContent {
                        if ((!showInlineLyrics || playerSceneExposed) &&
                            (!videoAmbientOverlayMounted || effectivePlayerDesign == CapsulePlayerDesign.IMMERSIVE || retainedVideoAmbientBands == null ||
                                videoAmbientOverlayAlpha.value < 0.999f)) drawContent()
                    }) {
                        PlayerBackground(
                            playerBackground = playerBackground,
                            gradientColors = gradientColors,
                            artworkField = artworkScene.field,
                            animated = if (playerBackground == PlayerBackgroundStyle.SCENE_LIGHT)
                                onScreen && pageIsDrawn && playerSceneExposed &&
                                    !state.isAnimationRunning && state.shouldLayerAboveCollapsedChrome else backdropTimelineRunning,
                            sharedAnimationTime = sharedBackdropAnimationTime,
                        )
                    }
                    if (videoAmbientOverlayMounted && retainedVideoAmbientBands != null &&
                        effectivePlayerDesign != CapsulePlayerDesign.IMMERSIVE) {
                        CapsuleVideoAmbientBackdrop(
                            bands = retainedVideoAmbientBands,
                            field = retainedVideoAmbient?.field,
                            animated = onScreen && pageIsDrawn && playerSceneExposed && videoBackdropActive &&
                                !state.isAnimationRunning,
                            modifier = Modifier.fillMaxSize().graphicsLayer {
                                alpha = videoAmbientOverlayAlpha.value
                            },
                        )
                    }
                }
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            enrichedMetadata?.let { metadata ->
                Box(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Same sink works for Light and Immersion without touching
                    // the Media3 service or starting another renderer.
                    CompositionLocalProvider(
                        LocalCapsuleVideoGeometry provides sharedVideoGeometry,
                        LocalCapsuleVideoAmbientEnabled provides videoAmbientCaptureActive,
                        LocalCapsuleVideoAmbientSink provides videoAmbientSink,
                        LocalCapsuleVideoOutputEnabled provides (videoOutputPlacement == CapsuleVideoOutputPlacement.FULL),
                    ) {
                    CapsulePlayerLyricsHost(
                    design = effectivePlayerDesign,
                    warmedImmersiveTone = warmedImmersiveTone,
                    sceneMemory = immersiveSceneMemory,
                    showLyrics = showInlineLyrics,
                    scrollToLyrics = scrollToLyricsPreference && !isLandscape,
                    scrollState = inlineLyricsScroll,
                    mediaMetadata = metadata,
                    decodedArtworkCache = decodedArtworkCache,
                    playerArtworkColors = gradientColors,
                    playerArtworkField = artworkScene.field,
                    playerPaletteAlreadyAnimated =
                        effectivePlayerDesign != CapsulePlayerDesign.IMMERSIVE &&
                            playerBackground != PlayerBackgroundStyle.SCENE_LIGHT &&
                            playerBackground != PlayerBackgroundStyle.CAPSULE_STAR,
                    videoAmbientBands = activeVideoAmbientBands.orEmpty(),
                    videoAmbientField = activeVideoAmbientField,
                    backdropAnimationTime = sharedBackdropAnimationTime,
                    sliderPosition = sliderPosition,
                    position = position,
                    duration = duration,
                    onSeekPreview = {
                        sliderPosition = it
                    },
                    onSeekFinished = {
                        sliderPosition?.let {
                            playerConnection.service.seekToCapsuleTimeline(it)
                            position = it
                        }
                        sliderPosition = null
                    },
                    textColor = textColor,
                    liked = currentSongLiked,
                    playerConnection = playerConnection,
                    navController = navController,
                    playerState = state,
                    queueState = queueSheetState,
                    onPlayerExposureChanged = { playerSceneExposed = it },
                    onShowLyrics = {
                        showInlineLyrics = true
                    },
                    onHideLyrics = {
                        showInlineLyrics = false
                    },
                    // BottomSheet owns the one transition alpha for every player design.
                    // Immersive keeps this hook for its internal layout, but a second fade here
                    // would square the opacity and desynchronise it from Light.
                    transitionForegroundAlpha = { 1f },
                    onShowMenu = {
                        menuState.show(presentation = MenuPresentation.CAPSULE_PLAYER) {
                            PlayerMenu(
                                mediaMetadata = metadata,
                                navController = navController,
                                playerBottomSheetState = state,
                                onShowDetailsDialog = {
                                    bottomSheetPageState.show {
                                        ShowMediaInfo(metadata.id)
                                    }
                                },
                                onDismiss = menuState::dismiss,
                            )
                        }
                    },
                    )
                    }
                }
            }
        }

        Queue(
            state = queueSheetState,
            playerBottomSheetState = state,
            navController = navController,
            backgroundColor =
                if (useBlackBackground) {
                    Color.Black
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            onBackgroundColor =
                if (useBlackBackground) {
                    Color.White
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            pureBlack = pureBlack,
        )
    }
    }
}

/**
 * The destination density changes across stationary, overlapping regions.
 * No moving contour or page geometry. Only allocate an offscreen target
 * during the actual optical handoff.
 */
private fun Modifier.lyricsDensityReveal(
    mask: LyricsDensityMask,
    closed: () -> Float,
): Modifier = graphicsLayer {
    val coverage = mask.coverageState(1f - closed())
    compositingStrategy = if (coverage == LyricsDensityLayerState.PARTIAL)
        CompositingStrategy.Offscreen else CompositingStrategy.Auto
}.drawWithContent {
    val open = 1f - closed().coerceIn(0f, 1f)
    val coverage = mask.coverageState(open)
    if (coverage == LyricsDensityLayerState.HIDDEN) return@drawWithContent
    drawContent()
    if (coverage == LyricsDensityLayerState.OPAQUE || size.width <= 0f || size.height <= 0f)
        return@drawWithContent
    drawIntoCanvas { canvas ->
        mask.draw(canvas.nativeCanvas, size.width, size.height, open)
    }
}

/** Responsive onset and an unhurried optical transition, with no readiness gate. */
private const val LyricsPanelOpenMs = 540
private const val LyricsPanelCloseMs = 410
// Direct response followed by a short, controlled settle. Local gradients
// already provide their own smooth acceleration and must not be eased twice.
private val LyricsPanelEasing = CubicBezierEasing(0.22f, 0.27f, 0.74f, 0.84f)

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun CapsulePlayerLyricsHost(
    design: CapsulePlayerDesign,
    warmedImmersiveTone: ImmersiveArtworkTone?,
    sceneMemory: ImmersiveSceneMemory,
    showLyrics: Boolean,
    scrollToLyrics: Boolean,
    scrollState: ScrollState,
    mediaMetadata: MediaMetadata,
    decodedArtworkCache: MutableMap<String, Pair<String, Painter>>,
    playerArtworkColors: List<Color>,
    playerArtworkField: CapsuleColorField?,
    playerPaletteAlreadyAnimated: Boolean,
    videoAmbientBands: List<Color>,
    videoAmbientField: CapsuleColorField?,
    backdropAnimationTime: State<Long>,
    sliderPosition: Long?,
    position: Long,
    duration: Long,
    onSeekPreview: (Long) -> Unit,
    onSeekFinished: () -> Unit,
    textColor: Color,
    liked: Boolean,
    playerConnection: com.nikhil.yt.playback.PlayerConnection,
    navController: NavController,
    playerState: BottomSheetState,
    queueState: BottomSheetState,
    onPlayerExposureChanged: (Boolean) -> Unit,
    onShowLyrics: () -> Unit,
    onHideLyrics: () -> Unit,
    transitionForegroundAlpha: () -> Float,
    onShowMenu: () -> Unit,
) {
    // Prepare the two small mask renderers before the tap. Neither the
    // layout nor a lyrics-provider callback controls the transition clock.
    val opticalVariant = remember { mutableStateOf(LyricsDensityVariant.BROKEN_LIGHT) }
    var opticalCycleStarted by remember { mutableStateOf(false) }
    val matteDensity = remember { LyricsDensityMask(ink = false, variantProvider = { opticalVariant.value }) }
    val inkDensity = remember { LyricsDensityMask(ink = true, variantProvider = { opticalVariant.value }) }
    val videoState = playerConnection.service.videoPlaybackState.collectAsStateWithLifecycle()
    val sheetOffset = animateFloatAsState(
        targetValue = if (showLyrics) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (showLyrics) LyricsPanelOpenMs else LyricsPanelCloseMs,
            // The mask already has its own eased, staggered regional ramps.
            // A second steep ease-in-out compresses the visible light into
            // a handful of frames; use a nearly uniform optical clock.
            easing = if (showLyrics) LyricsPanelOpticalOpenEasing else LyricsPanelEasing,
        ),
        label = "lyricsPanelMotion",
    )
    // Keep one field for the whole open/close cycle, including a reversal
    // halfway through. A new field is chosen only when no mask is visible.
    LaunchedEffect(showLyrics) {
        if (showLyrics) {
            opticalCycleStarted = true
        } else if (opticalCycleStarted) {
            snapshotFlow { sheetOffset.value }.first { it >= 1f }
            opticalVariant.value = nextLyricsDensityVariant(opticalVariant.value, Random.nextInt(2))
            opticalCycleStarted = false
        }
    }
    var frozenCardPalette by remember(mediaMetadata.id) { mutableStateOf<List<Color>?>(null) }
    // Immersion is painted from its visible crop, not the generic album
    // palette. The latter is sometimes neutral even as the player has a
    // saturated photographic floor (the missing-colour bug below the player).
    // Parent and ImmersiveAudioScene now observe ONE prepared bitmap. Sampling
    // three pixels along its final visible scanline makes the page below the
    // player start at the actual photo-to-floor background, without a new decode.
    val preparedLyricsScene = if (design == CapsulePlayerDesign.IMMERSIVE)
        sceneMemory.prepared else null
    // Text/Lyrics deliberately uses the cover-derived palette. A Canvas is
    // a moving VIDEO wallpaper for the main Immersion player, not a reason
    // to recolour the text document, its card or the full Lyrics sheet.
    val inlineSceneColors = remember(
        design, warmedImmersiveTone, playerArtworkColors, preparedLyricsScene,
        mediaMetadata.id,
    ) {
        capsuleInlineLyricsPreparedSeamColors(preparedLyricsScene, mediaMetadata.id)
            ?: capsuleInlineLyricsSceneColors(
                playerColors = playerArtworkColors,
                immersiveTone = if (design == CapsulePlayerDesign.IMMERSIVE)
                    warmedImmersiveTone else null,
            )
    }
    // A hidden card has no independent animation work. For styles whose
    // full-player palette already interpolates, paint those same RGB frames
    // directly; for atomic Immersion/Star/Scene swaps, make one smooth
    // transition HERE and share its result between compact and expanded text.
    val inlineSurfaceActive by remember(showLyrics, scrollToLyrics, scrollState) {
        derivedStateOf { showLyrics || sheetOffset.value != 1f || (scrollToLyrics && scrollState.value > 0) }
    }
    val inlineTarget = capsuleLyricsSharedColors(
        frozenDuringOpening = frozenCardPalette,
        playerColors = inlineSceneColors,
    )
    // Separate the PAPER (visible photo continuation) from the CARD (a
    // softly brighter layer sampled from the same cover). Using the final
    // dark bottom scanline for both made lyrics look like an empty black page.
    val inlineCardColors = remember(
        design, warmedImmersiveTone, inlineSceneColors,
    ) {
        if (design == CapsulePlayerDesign.IMMERSIVE)
            capsuleInlineLyricsSceneColors(inlineSceneColors, warmedImmersiveTone)
        else inlineSceneColors
    }
    // Keep the palette animation mounted for the entire handoff, including closing.
    val transitioningPalette = if (
        inlineSurfaceActive && (design == CapsulePlayerDesign.IMMERSIVE || !playerPaletteAlreadyAnimated)
    ) {
        inlineTarget.mapIndexed { index, target ->
            animateColorAsState(
                targetValue = target,
                animationSpec = tween(880, easing = CapsuleStandardEasing),
                label = "inlineSharedSceneColor$index",
            ).value
        }
    } else {
        inlineTarget
    }
    // Normal-player decorative clocks sleep only after the mode handoff ends.
    val transitioningCardColors = if (inlineSurfaceActive && design == CapsulePlayerDesign.IMMERSIVE) {
        inlineCardColors.mapIndexed { index, color ->
            animateColorAsState(
                targetValue = color,
                animationSpec = tween(550, easing = CapsuleStandardEasing),
                label = "lyricsCardColor$index",
            ).value
        }
    } else inlineCardColors
    val playerMotionActive by remember(showLyrics) {
        derivedStateOf { (!showLyrics || sheetOffset.value != 0f) && !queueState.isExpanded }
    }
    LaunchedEffect(playerMotionActive) { onPlayerExposureChanged(playerMotionActive) }
    val lyricsLayerMounted by remember(showLyrics) {
        derivedStateOf { showLyrics || sheetOffset.value != 1f }
    }
    val lyricsAtDestination by remember(showLyrics) {
        derivedStateOf { if (showLyrics) sheetOffset.value == 0f else !lyricsLayerMounted }
    }
    // Preserve the document through reversal; remove it only at the closed endpoint.
    LaunchedEffect(playerState.isExpandedOrExpanding, scrollToLyrics) {
        if ((!playerState.isExpandedOrExpanding || !scrollToLyrics) && scrollState.value > 0) {
            scrollState.scrollTo(0)
        }
    }
    LaunchedEffect(showLyrics, lyricsAtDestination) {
        if (lyricsAtDestination) frozenCardPalette = null
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().clipToBounds(),
    ) {
        // Capture constraints before entering the nested BoxScope/ColumnScope.
        val viewportHeight = maxHeight
        val viewportHeightPx = constraints.maxHeight.toFloat()
        // Both surfaces consume one sample of the player's actual visible cover crop.
        // Hoisting it also avoids a second decode/extraction when Lyrics opens.
        val onScreen = appIsOnScreen()
        val immersiveArtworkTone =
            if (design == CapsulePlayerDesign.IMMERSIVE) warmedImmersiveTone else null
        // Shared by both the scrollable lyrics bridge AND its fullscreen
        // aperture, which is declared outside the scroll-only branch.
        val immersiveReflection = preparedLyricsScene
            ?.takeIf { it.frame.mediaId == mediaMetadata.id }?.bitmap
        // Blur the already prepared artwork continuation on the worker,
        // while the player is open. Never capture or decode a second image.
        val softenedReflection by produceState<Pair<ImageBitmap, ImageBitmap>?>(null, immersiveReflection, design) {
            if (design != CapsulePlayerDesign.IMMERSIVE) {
                value = null
                return@produceState
            }
            // Keep the previous ready image during a temporary missing scene.
            // Only replace it once the worker has completed the newest matte.
            val source = immersiveReflection ?: return@produceState
            if (value?.first === source) return@produceState
            value = source to withContext(Dispatchers.Default) {
                capsuleLyricsSoftMatte(source)
            }
        }
        // A single ready matte survives opening, closing and track preparation.
        // No neutral placeholder or second blur fade on each tap.
        val fullscreenLyricsMatte = softenedReflection?.second
        val renderPlayer: @Composable () -> Unit = {
        Box(
            modifier =
                Modifier
                    .fillMaxSize(),
        ) {
            if (design == CapsulePlayerDesign.IMMERSIVE) {
                /*
                 * A separate screen rather than a third set of branches through the other one.
                 * Immersion inverts the layout — the artwork is the screen and the controls are
                 * guests that leave — so threading it through a design flag would have meant a
                 * conditional on nearly every line of a composable that already carries two.
                 */
                CapsuleImmersiveContent(
                    mediaMetadata = mediaMetadata,
                    artworkTone = requireNotNull(immersiveArtworkTone),
                    sceneMemory = sceneMemory,
                    decodedArtworkCache = decodedArtworkCache,
                    videoAmbientBands = videoAmbientBands,
                    videoAmbientField = videoAmbientField,
                    sliderPosition = sliderPosition,
                    positionMs = position,
                    durationMs = duration,
                    onSeekPreview = onSeekPreview,
                    onSeekFinished = onSeekFinished,
                    textColor = textColor,
                    liked = liked,
                    playerConnection = playerConnection,
                    onToggleLike = playerConnection::toggleLike,
                    onArtistSelected = { artist ->
                        artist.id?.let { artistId ->
                            onHideLyrics()
                            navController.navigate(ExperimentalArtistRoute.forMetadata(mediaMetadata) ?: "artist/$artistId")
                            playerState.collapseSoft()
                        }
                    },
                    onShowLyrics = onShowLyrics,
                    artworkClickEnabled = !scrollToLyrics,
                    onMenuClick = onShowMenu,
                    onExpandQueue = {
                        if (!showLyrics) {
                            queueState.expandSoft()
                        }
                    },
                    bottomPadding = 0.dp,
                    open = playerState.isExpandedOrExpanding ||
                        (!playerState.isCollapsed && !playerState.isDismissed),
                    controlsActive = playerMotionActive,
                    transitionForegroundAlpha = transitionForegroundAlpha,
                )
                return@Box
            }

            CapsulePlayerContent(
                mediaMetadata = mediaMetadata,
                decodedArtworkCache = decodedArtworkCache,
                sliderPosition = sliderPosition,
                positionMs = position,
                durationMs = duration,
                onSeekPreview = onSeekPreview,
                onSeekFinished = onSeekFinished,
                textColor = textColor,
                liked = liked,
                playerConnection = playerConnection,
                onToggleLike = playerConnection::toggleLike,
                onExpandQueue = {
                    if (!showLyrics) {
                        queueState.expandSoft()
                    }
                },
                onCollapse = playerState::collapseSoft,
                onArtworkClick = onShowLyrics,
                artworkClickEnabled = !scrollToLyrics,
                onArtistSelected = { artist ->
                    artist.id?.let { artistId ->
                        onHideLyrics()
                        navController.navigate(ExperimentalArtistRoute.forMetadata(mediaMetadata) ?: "artist/$artistId")
                        playerState.collapseSoft()
                    }
                },
                onMenuClick = onShowMenu,
                bottomPadding = 0.dp,
                motionActive = playerMotionActive,
                open =
                    playerState.isExpandedOrExpanding ||
                        (!playerState.isCollapsed && !playerState.isDismissed),
            )
        }
        }

        // Blur the actual outgoing screen, not a synthetic translucent
        // cover. Keep SurfaceView/TextureView paths unfiltered during video.
        Box(Modifier.fillMaxSize().drawWithContent {
            if (matteDensity.coverageState(1f - sheetOffset.value) != LyricsDensityLayerState.OPAQUE) drawContent()
        }.graphicsLayer {
            val video = videoState.value
            val radius = lyricsOpticalBlurDp(1f - sheetOffset.value, incoming = false).dp.toPx()
            renderEffect = if (android.os.Build.VERSION.SDK_INT >= 31 &&
                !video.presentingVideo && !video.needsSurface && radius >= 0.5f &&
                matteDensity.coverageState(1f - sheetOffset.value) != LyricsDensityLayerState.OPAQUE
            ) BlurEffect(radius, radius, TileMode.Clamp) else null
        }) {
        if (scrollToLyrics) {
            // Like a natural scrollable Now Playing document, not a swipe-to-open modal.
            // This reuses the SAME player, with its normal measurements and touch targets.
            // Only the card below the viewport is mounted when the user approaches it.
            // Predict only a *real* downward gesture. Sitting in the normal
            // player (scroll=0) does not start a lyrics network request. Once
            // the page moves ~2.5% towards its card, prepare the CURRENT song;
            // card rendering itself still waits until ~12% travel.
            val lyricsFetchIntent by remember(scrollState, viewportHeightPx) {
                derivedStateOf { capsuleShouldPrefetchInlineLyrics(scrollState.value, viewportHeightPx) }
            }
            val lyricsCardReady by remember(scrollState, viewportHeightPx) {
                derivedStateOf { scrollState.value > viewportHeightPx * 0.12f }
            }
            if (onScreen && playerState.isExpandedOrExpanding &&
                lyricsFetchIntent && !queueState.isExpanded && !showLyrics
            ) {
                val existing by playerConnection.currentLyrics.collectAsStateWithLifecycle(initialValue = null)
                RequestLyricsIfMissing(
                    mediaMetadata = mediaMetadata,
                    currentLyrics = existing?.takeIf { it.id == mediaMetadata.id },
                    requestDelayMs = 260L,
                )
            }
            // Keep the actual compact lyrics in place while the fullscreen
            // layer grows over them. Unmount their lyric renderer only once
            // the full layer is practically opaque; no hint/text flash.
            val compactPreviewActive by remember(showLyrics) {
                derivedStateOf { sheetOffset.value > 0.10f }
            }
            // Carry one shared photo-derived gradient through the entire
            // scrollable page. The former black parent background was visible
            // as a sharp strip below the Immersion viewport and above the card.
            val immersiveBridgeStops = remember(transitioningPalette, design) {
                capsuleInlineLyricsImmersiveStops(transitioningPalette)
            }
            val scrollBackdrop = if (design == CapsulePlayerDesign.IMMERSIVE) {
                Modifier.drawWithCache {
                    val fallback = Brush.horizontalGradient(immersiveBridgeStops)
                    val seam = viewportHeightPx.coerceIn(0f, size.height)
                    val extension = (size.height - seam).coerceAtLeast(0f)
                    val bottomShadow = Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.34f),
                        startY = seam,
                        endY = size.height.coerceAtLeast(seam + 1f),
                    )
                    onDrawBehind {
                        // The first viewport is covered by the actual player.
                        // Mirror the *bottom half of its prepared texture* into
                        // the second viewport. Its first reflected scanline is
                        // exactly the player's last visible pixel: no color-field
                        // approximation, second photo sample or seam to blend.
                        if (immersiveReflection != null && extension >= 1f) {
                            val slice = (immersiveReflection.height * 0.52f).roundToInt()
                                .coerceIn(1, immersiveReflection.height)
                            withTransform({
                                scale(
                                    scaleX = 1f,
                                    scaleY = -1f,
                                    pivot = Offset(size.width / 2f, seam + extension / 2f),
                                )
                            }) {
                                drawImage(
                                    image = immersiveReflection,
                                    srcOffset = IntOffset(0, immersiveReflection.height - slice),
                                    srcSize = IntSize(immersiveReflection.width, slice),
                                    dstOffset = IntOffset(0, seam.roundToInt()),
                                    dstSize = IntSize(
                                        size.width.roundToInt().coerceAtLeast(1),
                                        extension.roundToInt().coerceAtLeast(1),
                                    ),
                                )
                            }
                        } else {
                            // The existing cheap palette fallback is used only
                            // until the decoded artwork texture becomes ready.
                            drawRect(fallback)
                        }
                        drawRect(bottomShadow)
                    }
                }
            } else Modifier
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(
                    scrollState,
                    enabled = playerState.isExpanded && !showLyrics && !queueState.isExpanded,
                ).then(scrollBackdrop),
            ) {
                Box(Modifier.fillMaxWidth().height(viewportHeight)) { renderPlayer() }
                CapsuleInlineLyricsCard(
                    colors = if (design == CapsulePlayerDesign.IMMERSIVE)
                        transitioningCardColors else transitioningPalette,
                    immersive = design == CapsulePlayerDesign.IMMERSIVE,
                    visible = onScreen && playerState.isExpandedOrExpanding &&
                        lyricsCardReady && compactPreviewActive,
                    sliderPosition = sliderPosition,
                    onFullScreen = {
                        // Prevent late artwork extraction from changing either
                        // side of an active expansion independently.
                        frozenCardPalette = transitioningPalette.toList()
                        onShowLyrics()
                    },
                    modifier = Modifier.fillMaxWidth().height(capsuleInlineLyricsCardHeight(viewportHeight)),
                )
                Spacer(Modifier.height(16.dp))
            }
        } else {
            renderPlayer()
        }
        }

        // The matte gains density in several fixed regions simultaneously.
        if (lyricsLayerMounted) {
            Box(Modifier.fillMaxSize().lyricsDensityReveal(matteDensity) {
                sheetOffset.value
            }.background(if (scrollToLyrics || design == CapsulePlayerDesign.IMMERSIVE)
                Color(0xFF141414) else MaterialTheme.colorScheme.surface)) {
            if (scrollToLyrics || design == CapsulePlayerDesign.IMMERSIVE) {
                CapsuleInlineLyricsBackdrop(
                    colors = if (design == CapsulePlayerDesign.IMMERSIVE) transitioningCardColors else transitioningPalette,
                    immersive = design == CapsulePlayerDesign.IMMERSIVE,
                    immersiveBitmap = fullscreenLyricsMatte,
                    fullscreenImmersion = design == CapsulePlayerDesign.IMMERSIVE,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                CapsuleLyricsBackdropLayer(
                    mediaMetadata = mediaMetadata,
                    immersiveArtworkTone = immersiveArtworkTone,
                    playerArtworkColors = playerArtworkColors,
                    playerArtworkField = playerArtworkField,
                    backdropAnimationTime = backdropAnimationTime,
                    isVisible = lyricsLayerMounted && !queueState.isExpanded,
                    instantBackdrop = !lyricsAtDestination,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            }
        }

        // Ink follows the local density clock, not a global second phase.
        // The same field runs backwards on close, including interrupted taps.
        if (lyricsLayerMounted) {
            val blockTouches = !showLyrics || !lyricsAtDestination
            Box(
                Modifier.fillMaxSize().pointerInput(blockTouches) {
                    if (blockTouches) awaitPointerEventScope {
                        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                },
            ) {
                Box(
                    Modifier.fillMaxSize().lyricsDensityReveal(inkDensity) {
                        sheetOffset.value
                    }.graphicsLayer {
                        // Filter inside the density layer so blurred glyphs
                        // never spill across the locally opaque matte.
                        val open = 1f - sheetOffset.value
                        // The regional mask already fades the ink. Keep only
                        // a shallow optical attenuation, rather than multiplying
                        // by a second near-zero ramp that delays the visible text.
                        alpha = lyricsOpticalInkGain(open)
                        val radius = lyricsOpticalBlurDp(open, incoming = true).dp.toPx()
                        renderEffect = if (android.os.Build.VERSION.SDK_INT >= 31 &&
                            inkDensity.coverageState(open) == LyricsDensityLayerState.PARTIAL &&
                            radius >= 0.5f
                        ) BlurEffect(radius, radius, TileMode.Clamp) else null
                    },
                ) {
                    LyricsScreen(
                        mediaMetadata = mediaMetadata,
                        onBackClick = onHideLyrics,
                        playerArtworkColors = playerArtworkColors,
                        backdropAnimationTime = backdropAnimationTime,
                        drawBackdrop = false,
                        isVisible = lyricsLayerMounted && !queueState.isExpanded,
                        forceLightInk = scrollToLyrics || design == CapsulePlayerDesign.IMMERSIVE,
                        backHandlerEnabled = showLyrics && playerState.isExpandedOrExpanding,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun playerSurfaceColor(useBlackBackground: Boolean): Color =
    if (useBlackBackground) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.surface
    }
