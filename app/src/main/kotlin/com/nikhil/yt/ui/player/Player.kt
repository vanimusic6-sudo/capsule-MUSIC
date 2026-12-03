/*
 * Capsule MUSIC
 *
 * Capsule is the only full-player skin. Playback, queue, lyrics providers and
 * media-session behaviour remain owned by the existing application services.
 *
 * Licensed under GPL-3.0
 */

package com.nikhil.yt.ui.player

import android.content.res.Configuration
import android.net.Uri

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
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
import kotlinx.coroutines.coroutineScope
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
    val enrichedMetadata =
        remember(mediaMetadata, currentSong) {
            val metadata = mediaMetadata ?: return@remember null
            // Room's currentSong flow can lag one media item behind Media3.
            // Never hydrate a new track with the old track's artwork or credits.
            val currentSongForTrack = currentSong?.takeIf { it.id == metadata.id }
            val localArtistCredits = currentSongForTrack?.toMediaMetadata()?.artists.orEmpty()
            val enrichedArtists =
                mergeArtistCredits(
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
        showInlineLyrics,
        state.isDismissed,
        queueSheetState.isExpanded,
    ) {
        if (sliderPosition != null) return@LaunchedEffect
        // The existing visible timeline also owns the finite window transition.
        // Lyrics owns its own visible progress readout. Do not keep the hidden player clock alive
        // underneath it, and do not poll anything after the whole sheet was dismissed.
        if (!onScreen || showInlineLyrics || state.isDismissed || queueSheetState.isExpanded) return@LaunchedEffect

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
                        .drawWithContent { if (playerSceneExposed) drawContent() },
                ) {
                    // Keep the original artwork backdrop alive under the
                    // temporary video ambience. Both entry and exit crossfade
                    // on the GPU; palette samples NEVER replace it abruptly.
                    // Keep the prepared artwork scene for reversal, but do not
                    // shade another full-page layer beneath opaque video light.
                    Box(Modifier.fillMaxSize().drawWithContent {
                        if (playerSceneExposed &&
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
 * Lyrics / player shared spatial aperture.
 *
 * The old animation translated a fully painted Lyrics page across the entire
 * display. Its text and buttons flew 800–1000px even though the user was
 * simply changing views, making both directions feel heavy and jerky on 60Hz.
 *
 * Keep the TWO actual pages at their final pixel coordinates. Morph only a
 * bounded upper aperture edge, revealing/covering Lyrics as one sheet. Its
 * content is inverse-translated by exactly the edge displacement, so text,
 * slider and palette never drift. No page zoom, global fade, timed stage, or
 * extra list-layout pass. The player stays stable underneath the aperture.
 *
 * Spring velocity survives mid-flight reversals. A small second lip spring
 * adds video-like edge softness without animating the lyrics glyphs.
 */
private const val LyricsOpenSpringStiffness = 220f
private const val LyricsCloseSpringStiffness = 285f
private val LyricsFrameCornerRadius = 18.dp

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
    // Each property keeps its current value on cancellation. A quick reverse therefore starts
    // from the pixels already on screen, rather than switching to another geometry formula.
    val sheetOffset = remember { Animatable(if (showLyrics) 0f else 1f) }
    // A subtle contour-only leading edge shares a single physical target
    // with the aperture. It never stretches the heavy LyricsScreen subtree.
    val sheetEdge = remember { Animatable(if (showLyrics) 0f else 1f) }
    // Geometry holders do not recompose on scroll. Only the button snapshots
    // the exact real compact-card rectangle before the spring starts.
    val hostBoundsInRoot = remember { arrayOf<Rect?>(null) }
    val cardBoundsInRoot = remember { arrayOf<Rect?>(null) }
    val artworkBoundsInRoot = remember { arrayOf<Rect?>(null) }
    var frozenCardBounds by remember { mutableStateOf<Rect?>(null) }
    val matchedMorph = scrollToLyrics || frozenCardBounds != null
    val openFromArtwork: () -> Unit = {
        if (frozenCardBounds == null) {
            val source = artworkBoundsInRoot[0]
            val host = hostBoundsInRoot[0]
            if (host != null && host.width > 0f && host.height > 0f) {
                frozenCardBounds = if (source != null && source.width > 0f && source.height > 0f) {
                    Rect(source.left - host.left, source.top - host.top,
                        source.right - host.left, source.bottom - host.top)
                } else capsuleLyricsFallbackAnchor(host.width, host.height)
            }
        }
        onShowLyrics()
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
        derivedStateOf { showLyrics || (scrollToLyrics && scrollState.value > 0) }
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
    val transitioningPalette = if (
        scrollToLyrics && inlineSurfaceActive && !playerPaletteAlreadyAnimated &&
            preparedLyricsScene?.frame?.mediaId != mediaMetadata.id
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
    // Opacity derives directly from sheet position: no third coroutine, no
    // arbitrary millisecond delay and no de-synchronised close/reopen fade.
    // The outgoing player stays fully present while Lyrics travels across it. Once the page has
    // covered the last pixel, its lyric row and decorative orbit can sleep until closing starts.
    val playerMotionActive by remember(showLyrics) {
        derivedStateOf { (!showLyrics || sheetOffset.value > 0.001f) && !queueState.isExpanded }
    }
    LaunchedEffect(playerMotionActive) { onPlayerExposureChanged(playerMotionActive) }
    var lyricsLayerMounted by remember { mutableStateOf(showLyrics) }
    var lyricsRuntimeActive by remember { mutableStateOf(showLyrics) }
    // When ink is 100% transparent, drop its expensive LazyColumn and
    // interactive controls. Match the ACTUAL optical curve, not an unrelated
    // hard-coded threshold: the old 0.80 cutoff caused a visible sudden
    // disappearance while alpha was still > 0 at closing.
    LaunchedEffect(playerState.isExpandedOrExpanding, scrollToLyrics) {
        if ((!playerState.isExpandedOrExpanding || !scrollToLyrics) && scrollState.value > 0) {
            scrollState.scrollTo(0)
        }
    }
    val lyricsInkMounted by remember(showLyrics, matchedMorph) {
        derivedStateOf {
            showLyrics || if (matchedMorph) capsuleInlineMorphContentOpacity(1f - sheetOffset.value) > 0.0001f
                else capsuleLyricsForegroundOpacity(sheetOffset.value) > 0.0001f
        }
    }

    LaunchedEffect(showLyrics) {
        if (showLyrics) {
            if (!lyricsLayerMounted) {
                sheetOffset.snapTo(1f)
                sheetEdge.snapTo(1f)
            }
            lyricsLayerMounted = true
            // Pre-compose and measure text before the optical threshold,
            // keeping its first visible frame in exactly the right position.
            lyricsRuntimeActive = true
            coroutineScope {
                launch {
                    sheetOffset.animateTo(
                        0f,
                        spring(
                            dampingRatio = 0.95f,
                            stiffness = LyricsOpenSpringStiffness,
                            visibilityThreshold = 0.001f,
                        ),
                    )
                }
                // The compact-to-fullscreen mode uses ONLY the page spring.
                // The ordinary lyrics sheet retains its contour spring.
                if (!matchedMorph) {
                    launch {
                        sheetEdge.animateTo(
                            0f,
                            spring(
                                dampingRatio = 0.87f,
                                stiffness = 183f,
                                visibilityThreshold = 0.001f,
                            ),
                        )
                    }
                }
            }
            // Freeze only the geometrical expansion, not the whole lyrics session.
            // Leaving this snapshot pinned until Back caused late artwork responses
            // to have no effect until Lyrics was closed and reopened.
            frozenCardPalette = null
        } else if (lyricsLayerMounted) {
            // Keep the text rendering stable until its position-coupled fade
            // finishes. Disabling lyrics on the first closing frame used to
            // snap the live list before the physical sheet could carry it away.
            // Two Animatables retain *their current velocity* after an
            // interruption. Both geometry and optical reveal derive from
            // these two values, so a mid-open BACK never pops or flashes.
            coroutineScope {
                launch {
                    sheetOffset.animateTo(
                        1f,
                        spring(
                            dampingRatio = 0.99f,
                            stiffness = LyricsCloseSpringStiffness,
                            visibilityThreshold = 0.001f,
                        ),
                    )
                }
                if (!matchedMorph) {
                    launch {
                        sheetEdge.animateTo(
                            1f,
                            spring(
                                dampingRatio = 0.99f,
                                stiffness = LyricsCloseSpringStiffness,
                                visibilityThreshold = 0.001f,
                            ),
                        )
                    }
                }
            }
            lyricsRuntimeActive = false
            lyricsLayerMounted = false
            frozenCardPalette = null
            frozenCardBounds = null
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
            .onGloballyPositioned { hostBoundsInRoot[0] = it.boundsInRoot() },
    ) {
        // Both surfaces consume one sample of the player's actual visible cover crop.
        // Hoisting it also avoids a second decode/extraction when Lyrics opens.
        val onScreen = appIsOnScreen()
        val immersiveArtworkTone =
            if (design == CapsulePlayerDesign.IMMERSIVE) warmedImmersiveTone else null
        // Shared by both the scrollable lyrics bridge AND its fullscreen
        // aperture, which is declared outside the scroll-only branch.
        val immersiveReflection = preparedLyricsScene
            ?.takeIf { it.frame.mediaId == mediaMetadata.id }?.bitmap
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
                    onShowLyrics = openFromArtwork,
                    onLyricsAnchorChanged = { artworkBoundsInRoot[0] = it },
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
                onArtworkClick = openFromArtwork,
                onLyricsAnchorChanged = { artworkBoundsInRoot[0] = it },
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

        if (scrollToLyrics) {
            // Like a natural scrollable Now Playing document, not a swipe-to-open modal.
            // This reuses the SAME player, with its normal measurements and touch targets.
            // Only the card below the viewport is mounted when the user approaches it.
            val viewportHeight = maxHeight
            val viewportHeightPx = constraints.maxHeight.toFloat()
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
                derivedStateOf { !showLyrics || sheetOffset.value > 0.10f }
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
                        inlineCardColors else transitioningPalette,
                    immersive = design == CapsulePlayerDesign.IMMERSIVE,
                    visible = onScreen && playerState.isExpandedOrExpanding &&
                        lyricsCardReady && compactPreviewActive,
                    sliderPosition = sliderPosition,
                    onBoundsChanged = { cardBoundsInRoot[0] = it },
                    onFullScreen = {
                        val card = cardBoundsInRoot[0]
                        val host = hostBoundsInRoot[0]
                        if (frozenCardBounds == null) frozenCardBounds = if (card != null && host != null) {
                            Rect(
                                card.left - host.left, card.top - host.top,
                                card.right - host.left, card.bottom - host.top,
                            )
                        } else null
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

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val fullHeightPx = constraints.maxHeight.toFloat()
            val density = LocalDensity.current
            val systemBars = WindowInsets.systemBarsIgnoringVisibility
            val safeTopPx = systemBars.getTop(density).toFloat()
            val safeBottomPx = systemBars.getBottom(density).toFloat()
            val lipBudgetPx = with(density) { 18.dp.toPx() }
            // One actual zooming surface; the content is measured only at final size.
            // Counter-scale the ink below so letters never stretch with the panel.
            val aperture = remember { Path() }
            fun matchedBounds(widthPx: Float, heightPx: Float, open: Float): Rect {
                val fallback = capsuleLyricsFallbackAnchor(widthPx, heightPx)
                return capsuleInlineLyricsMorphBounds(
                    frozenCardBounds ?: fallback, widthPx, heightPx, open,
                )
            }
            val lyricsFrame = Modifier.graphicsLayer {
                if (matchedMorph) {
                    val open = (1f - sheetOffset.value).coerceIn(0f, 1f)
                    val widthPx = size.width.coerceAtLeast(1f)
                    val heightPx = size.height.coerceAtLeast(1f)
                    val bounds = matchedBounds(widthPx, heightPx, open)
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = bounds.left
                    translationY = bounds.top
                    scaleX = (bounds.width / widthPx).coerceAtLeast(0.01f)
                    scaleY = (bounds.height / heightPx).coerceAtLeast(0.01f)
                    alpha = capsuleInlineMorphSurfaceOpacity(open)
                    clip = false
                } else {
                    // Layout not measured yet (e.g. restored directly into Lyrics).
                    alpha = capsuleLyricsSheetBackdropOpacity(sheetOffset.value)
                    translationX = 0f
                    transformOrigin = TransformOrigin.Center
                    translationY = capsuleLyricsTranslation(
                        sheetOffset.value,
                        capsuleLyricsEdgeRecoil(sheetOffset.value, sheetEdge.value),
                        fullHeightPx, lipBudgetPx,
                    )
                    scaleX = 1f
                    scaleY = 1f
                    shape = RoundedCornerShape(
                        topStart = LyricsFrameCornerRadius * sheetOffset.value.coerceIn(0f, 1f),
                        topEnd = LyricsFrameCornerRadius * sheetOffset.value.coerceIn(0f, 1f),
                        bottomStart = 0.dp, bottomEnd = 0.dp,
                    )
                    clip = sheetOffset.value > 0.0001f || sheetEdge.value > 0.0001f
                }
            }.drawWithContent {
                if (matchedMorph && sheetOffset.value > 0.0001f) {
                    val open = (1f - sheetOffset.value).coerceIn(0f, 1f)
                    val widthPx = size.width.coerceAtLeast(1f)
                    val heightPx = size.height.coerceAtLeast(1f)
                    val bounds = matchedBounds(widthPx, heightPx, open)
                    val screenRadius = (if (scrollToLyrics) 28.dp else if (design == CapsulePlayerDesign.IMMERSIVE) 0.dp else 16.dp).toPx() * (1f - open)
                    val sx = (bounds.width / widthPx).coerceAtLeast(0.01f)
                    val sy = (bounds.height / heightPx).coerceAtLeast(0.01f)
                    aperture.reset()
                    aperture.addRoundRect(RoundRect(
                        Rect(0f, 0f, widthPx, heightPx),
                        CornerRadius(screenRadius / sx, screenRadius / sy),
                    ))
                    clipPath(aperture) { this@drawWithContent.drawContent() }
                } else drawContent()
            }

            if (lyricsLayerMounted) {
                Box(modifier = Modifier.fillMaxSize().then(lyricsFrame)) {
                    Box(
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            val displacement = capsuleLyricsTranslation(
                                sheetOffset.value,
                                capsuleLyricsEdgeRecoil(
                                    sheetOffset.value, sheetEdge.value,
                                ),
                                fullHeightPx,
                                lipBudgetPx,
                            )
                            translationY = if (matchedMorph) 0f else -displacement
                        },
                    ) {
                        if (scrollToLyrics) {
                            // The compact preview and normal fullscreen Lyrics
                            // use the SAME cover gradient, with no extra sampler,
                            // animated wallpaper or independently fading theme.
                            CapsuleInlineLyricsBackdrop(
                                colors = if (design == CapsulePlayerDesign.IMMERSIVE)
                                    inlineCardColors else transitioningPalette,
                                immersive = design == CapsulePlayerDesign.IMMERSIVE,
                                immersiveBitmap = immersiveReflection,
                                artworkAccentColors = playerArtworkColors,
                                fullscreenImmersion = design == CapsulePlayerDesign.IMMERSIVE,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else if (design == CapsulePlayerDesign.IMMERSIVE) {
                            // Reuse the SAME prepared photo-continuation and
                            // cover-derived palette as the underlying player.
                            // A second Lyrics-specific gradient was flashing as
                            // a flat orange/gray canvas on the first frames.
                            CapsuleInlineLyricsBackdrop(
                                colors = inlineCardColors,
                                immersive = true,
                                immersiveBitmap = immersiveReflection,
                                artworkAccentColors = playerArtworkColors,
                                fullscreenImmersion = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            CapsuleLyricsBackdropLayer(
                                mediaMetadata = mediaMetadata,
                                immersiveArtworkTone = immersiveArtworkTone,
                                playerArtworkColors = playerArtworkColors,
                                playerArtworkField = playerArtworkField,
                                backdropAnimationTime = backdropAnimationTime,
                                isVisible = showLyrics && !queueState.isExpanded,
                                instantBackdrop = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    // No extra translucent edge scrim: on bright artwork,
                    // that colour layer was seen as haze above the aperture.
                    // Shape, clip and two physical springs supply the edge
                    // depth without another GPU blend pass.

                    // The Lyrics foreground is ALREADY painted at its
                    // final full-screen coordinates, then the same aperture
                    // reveals it. Only a subtle optical handoff prevents
                    // hard clipping of bright lyric glyphs at the moving edge.
                    if (lyricsInkMounted) Box(
                        modifier = Modifier.fillMaxSize()
                            .graphicsLayer {
                                val displacement = capsuleLyricsTranslation(
                                    sheetOffset.value,
                                    capsuleLyricsEdgeRecoil(
                                        sheetOffset.value, sheetEdge.value,
                                    ),
                                    fullHeightPx,
                                    lipBudgetPx,
                                )
                                // Do not fade one full-screen Lyrics
                                // RenderNode independently of the incoming
                                // header/line/transport layers. Each ink zone
                                // now reads the SAME physical sheet position
                                // below and fades naturally as the aperture
                                // reaches its resting coordinates.
                                translationY = if (matchedMorph) 0f else -displacement
                                // One spring also controls all fullscreen ink.
                                // No second screen-wide popup or staged zones.
                                if (matchedMorph) {
                                    val open = (1f - sheetOffset.value).coerceIn(0f, 1f)
                                    val widthPx = size.width.coerceAtLeast(1f)
                                    val heightPx = size.height.coerceAtLeast(1f)
                                    val bounds = matchedBounds(widthPx, heightPx, open)
                                    val sx = (bounds.width / widthPx).coerceAtLeast(0.01f)
                                    val sy = (bounds.height / heightPx).coerceAtLeast(0.01f)
                                    val uniform = minOf(sx, sy)
                                    scaleX = uniform / sx
                                    scaleY = uniform / sy
                                    alpha = capsuleInlineMorphContentOpacity(open)
                                } else {
                                    scaleX = 1f
                                    scaleY = 1f
                                    alpha = 1f
                                }
                            }
                            .drawWithContent {
                                clipRect(top = safeTopPx, bottom = size.height - safeBottomPx) {
                                    this@drawWithContent.drawContent()
                                }
                            },
                    ) {
                        LyricsScreen(
                            mediaMetadata = mediaMetadata,
                            onBackClick = onHideLyrics,
                            playerArtworkColors = playerArtworkColors,
                            backdropAnimationTime = backdropAnimationTime,
                            drawBackdrop = false,
                            isVisible = lyricsRuntimeActive && !queueState.isExpanded,
                            // In inline mode, one parent layer owns alpha and
                            // expansion. Do not animate header, lyric lines and
                            // controls independently as four separate screens.
                            motionPosition = { if (matchedMorph) 0f else sheetOffset.value },
                            forceLightInk = scrollToLyrics || design == CapsulePlayerDesign.IMMERSIVE,
                            backHandlerEnabled =
                                showLyrics && playerState.isExpandedOrExpanding,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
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
