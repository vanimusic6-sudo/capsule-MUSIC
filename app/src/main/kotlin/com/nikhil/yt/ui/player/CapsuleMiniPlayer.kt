/**
 * Capsule MUSIC
 *
 * Capsule Mini Player adapted from the original Capsule/Metrolist implementation.
 *
 * GPL-3.0
 */

package com.nikhil.yt.ui.player

import com.nikhil.yt.ui.component.CapsuleFavoriteIcon
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.nikhil.yt.ui.component.CapsuleFavoriteColors
import android.os.SystemClock
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.core.Animatable
import com.nikhil.yt.ui.component.LocalPlayerMediaTravel
import com.nikhil.yt.ui.component.LocalPlayerMiniInterfaceAlpha
import com.nikhil.yt.ui.component.playerMediaSourceAlpha
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.State
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Shape
import com.kyant.backdrop.Backdrop
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.nikhil.yt.ui.component.LocalMiniPlayerGestureArbiter
import com.nikhil.yt.ui.component.LocalCapsuleBackgroundMotionEnabled
import com.nikhil.yt.LocalDatabase
import com.nikhil.yt.LocalPlayerConnection
import com.nikhil.yt.R
import com.nikhil.yt.constants.MiniPlayerHeight
import com.nikhil.yt.constants.MiniPlayerBackgroundStyle
import com.nikhil.yt.constants.MiniPlayerBackgroundStyleKey
import com.nikhil.yt.constants.ReleaseAppearanceDefaults
import com.nikhil.yt.constants.SwipeSensitivityKey
import com.nikhil.yt.constants.SwipeThumbnailKey
import com.nikhil.yt.models.MediaMetadata
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.layout.onSizeChanged
import com.nikhil.yt.together.TogetherRole
import com.nikhil.yt.together.TogetherSessionState
import com.nikhil.yt.ui.screens.settings.DiscordPresenceManager
import com.nikhil.yt.ui.theme.LocalCapsuleLightTheme
import com.nikhil.yt.ui.theme.capsuleLightCompactTokens
import com.nikhil.yt.utils.rememberEnumPreference
import com.nikhil.yt.utils.rememberPreference
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * MainActivity provides whether Capsule Dock is really visible under Mini Player.
 *
 * This is what lets the lower corners become square only while both pieces
 * are physically joined into one capsule.
 */
val LocalCapsuleDockVisible =
    compositionLocalOf { false }

private val CapsuleMiniOutline =
    Color(0xFF363640)

private val CapsuleMiniPrimary =
    Color(0xFFF1F1F1)

private val CapsuleMiniText =
    Color(0xFFF4F4F4)

private val CapsuleMiniMuted =
    Color(0xFFAAAAAA)

private val CapsuleMiniError =
    Color(0xFFFF8A8A)

// Avoid Material's inherited 24sp line height being applied to both metadata
// lines in a fixed 64dp mini player. Use the system sans family with explicit weights.
private val CapsuleMiniMetadataTextStyle =
    TextStyle(fontFamily = FontFamily.SansSerif, platformStyle = PlatformTextStyle(includeFontPadding = false))

/** Reserve vertical space for full glyphs even with large system text scaling. */
internal fun capsuleMiniMetadataVerticalPadding(fontScale: Float) =
    when {
        fontScale >= 1.9f -> 0.dp
        fontScale >= 1.65f -> 2.dp
        else -> 4.dp
    }

@Composable
fun CapsuleMiniPlayer(
    position: Long,
    duration: Long,
    modifier: Modifier = Modifier,
    pureBlack: Boolean,
    standardStyle: Boolean = false,
    visible: Boolean = true,
    foregroundAlpha: () -> Float = { 1f },
    foregroundInteractive: Boolean = true,
    glassBackdrop: Backdrop? = null,
    keepWarm: Boolean = false,
    allowVideoPreview: Boolean = false,
) {
    val playerConnection =
        LocalPlayerConnection.current ?: return

    val onScreen = appIsOnScreen()
    val visualsActive = visible && onScreen
    val decorativeMotion = visualsActive && LocalCapsuleBackgroundMotionEnabled.current
    val miniInterfaceAlpha = LocalPlayerMiniInterfaceAlpha.current

    val mediaMetadata by
        playerConnection.mediaMetadata.collectAsState()

    val miniVideoState by playerConnection.service.videoPlaybackState.collectAsState()
    val miniVideoActive = miniVideoState.needsSurface && mediaMetadata != null &&
        miniVideoState.mediaId == mediaMetadata?.id
    val clipId = miniVideoState.videoId
    val trackId = mediaMetadata?.id
    var miniAmbient by remember(trackId) { mutableStateOf<Pair<String?, CapsuleVideoAmbientFrame>?>(null) }
    val miniAmbientSink: (CapsuleVideoAmbientFrame) -> Unit = remember(trackId, clipId) {
        { frame -> if (frame.mediaId == trackId) miniAmbient = clipId to frame }
    }
    val miniAmbientVisible = miniVideoActive && miniAmbient?.first == clipId && miniAmbient != null

    val miniPlayerBackground by
        rememberEnumPreference(
            MiniPlayerBackgroundStyleKey,
            defaultValue = ReleaseAppearanceDefaults.miniPlayerBackground,
        )

    val miniArtworkColors =
        rememberCapsuleArtworkScene(
            mediaMetadata = mediaMetadata,
            // Palette extraction is event-driven and cached, not a frame clock. Keep it warm while
            // another player surface covers the mini-player so collapsing reveals the correct
            // colour immediately instead of painting after the animation has already started.
            enabled =
                onScreen &&
                    miniPlayerBackground !=
                    MiniPlayerBackgroundStyle.THEME,
            // Retain decoded colors while STOPPED. MiniPaletteFlow is the single
            // interpolation owner; do not feed it a second, restarting animator.
            animatePalette = false,
            retainWhenDisabled = true,
        ).colors

    // VIDEO supplies pigment, not another wallpaper renderer. Every selected
    // material keeps its native geometry, highlights, and procedural effects.
    val sharedSample = LocalMiniVideoPalette.current
    val videoBands = if (miniVideoActive) {
        (miniAmbient?.second?.takeIf { miniAmbientVisible } ?: sharedSample?.takeIf {
            it.mediaId == trackId
        })?.let { sample -> sample.compactBands ?: sample.bands }
    } else null
    val themed = miniPlayerBackground == MiniPlayerBackgroundStyle.THEME
    val fallback = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary)
    val basePalette = List(3) { miniArtworkColors.getOrElse(it) { fallback[it] } }
    val targetPalette = remember(basePalette, videoBands, themed) {
        if (themed) basePalette else capsuleMiniVideoPalette(basePalette, videoBands)
    }
    val materialPalette = rememberMiniPaletteFlow(targetPalette, visualsActive)
    // The expensive surface can unmount in background; its tiny phase state survives.
    val retainedMotionTime = remember { mutableLongStateOf(STATIC_BACKGROUND_TIME_MS) }

    if (!visualsActive && !(keepWarm && onScreen)) {
        // Keep the measurement only when this is not the retained full-player dock.
        // The retained dock avoids cold composition, text layout and image decode on close.
        Box(
            modifier =
                modifier
                    .fillMaxWidth()
                    .height(MiniPlayerHeight),
        )
        return
    }

    val playbackState by
        playerConnection.playbackState.collectAsState()

    val isPlaying by
        playerConnection.isPlaying.collectAsState()

    val materialMotionTime = when (miniPlayerBackground) {
        MiniPlayerBackgroundStyle.COLOR_FLOW, MiniPlayerBackgroundStyle.CAPSULE_STAR,
        MiniPlayerBackgroundStyle.NEBULA -> rememberCapsuleAnimationTime(
            compact = true,
            running = decorativeMotion && isPlaying && playbackState == Player.STATE_READY,
            retainedTime = retainedMotionTime,
        )
        else -> null
    }

    LaunchedEffect(isPlaying, playbackState, visualsActive) {
        if (!visualsActive) return@LaunchedEffect
        // The compact surface only owns the mathematical comet phase while it is actually visible.
        // The full player/lyrics renderer takes over when the compact surface leaves composition.
        CapsuleCometPhaseClock.setRunning(
            isPlaying && playbackState == Player.STATE_READY,
        )
    }

    val database =
        LocalDatabase.current

    val currentSong by
        playerConnection.currentSong.collectAsState(
            initial = null,
        )

    val capsuleDockVisible =
        LocalCapsuleDockVisible.current

    val swipeSensitivity by
        rememberPreference(
            SwipeSensitivityKey,
            defaultValue = 0.73f,
        )

    val swipeThumbnailPref by
        rememberPreference(
            SwipeThumbnailKey,
            defaultValue = true,
        )

    val togetherState by
        playerConnection.service.togetherSessionState.collectAsState()

    val isListenTogetherGuest =
        (togetherState as? TogetherSessionState.Joined)
            ?.role is TogetherRole.Guest

    val swipeThumbnail =
        swipeThumbnailPref &&
            !isListenTogetherGuest &&
            foregroundInteractive

    val layoutDirection =
        LocalLayoutDirection.current
    val miniGestureArbiter = LocalMiniPlayerGestureArbiter.current

    val coroutineScope =
        rememberCoroutineScope()

    val offsetXAnimatable =
        remember {
            Animatable(0f)
        }

    val animationSpec = MiniPlayerSwipeSpring
    LaunchedEffect(swipeThumbnail, visualsActive) {
        if (!swipeThumbnail || !visualsActive) offsetXAnimatable.snapTo(0f)
    }

    val density = LocalDensity.current
    val normalizedSwipeSensitivity = if (swipeSensitivity.isFinite()) swipeSensitivity.coerceIn(0f, 1f) else 0.73f
    val swipeDistanceThresholdPx =
        remember(density, normalizedSwipeSensitivity) {
            with(density) {
                (84.dp - 36.dp * normalizedSwipeSensitivity).toPx()
            }
        }
    val fastSwipeMinDistancePx =
        remember(density) {
            with(density) { 24.dp.toPx() }
        }
    val swipeVelocityThresholdPxPerMs =
        remember(density, normalizedSwipeSensitivity) {
            with(density) {
                (0.55.dp - 0.30.dp * normalizedSwipeSensitivity).toPx()
            }
        }

    fun restartPresence() {
        if (DiscordPresenceManager.isRunning()) {
            runCatching {
                DiscordPresenceManager.restart()
            }
        }
    }

    fun seekPreviousPreservingPlayback() {
        if (isListenTogetherGuest) return

        val wasPlayWhenReady =
            playerConnection.player.playWhenReady

        playerConnection.player.seekToPreviousMediaItem()

        if (
            playerConnection.player.playbackState ==
            Player.STATE_IDLE ||
            playerConnection.player.playbackState ==
            Player.STATE_ENDED
        ) {
            playerConnection.player.prepare()
        }

        playerConnection.player.playWhenReady =
            wasPlayWhenReady

        restartPresence()
    }

    fun seekNextPreservingPlayback() {
        if (isListenTogetherGuest) return

        val wasPlayWhenReady =
            playerConnection.player.playWhenReady

        playerConnection.player.seekToNextMediaItem()

        if (
            playerConnection.player.playbackState ==
            Player.STATE_IDLE ||
            playerConnection.player.playbackState ==
            Player.STATE_ENDED
        ) {
            playerConnection.player.prepare()
        }

        playerConnection.player.playWhenReady =
            wasPlayWhenReady

        restartPresence()
    }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(MiniPlayerHeight)
                .windowInsetsPadding(
                    WindowInsets.systemBars.only(
                        WindowInsetsSides.Horizontal,
                    ),
                )
                .padding(horizontal = if (standardStyle) 12.dp else 10.dp)
                .let { baseModifier ->
                    if (swipeThumbnail && visualsActive) {
                        baseModifier
                            .pointerInput(miniGestureArbiter) {
                                if (miniGestureArbiter == null) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial,
                                    )
                                    miniGestureArbiter.begin()
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                                ?: break
                                            if (!change.pressed) break
                                            val movement = change.positionChange()
                                            miniGestureArbiter.record(
                                                movement.x, movement.y, viewConfiguration.touchSlop,
                                            )
                                        }
                                    } finally {
                                        miniGestureArbiter.finish()
                                    }
                                }
                            }
                            .pointerInput(
                                mediaMetadata?.id,
                                swipeDistanceThresholdPx,
                                swipeVelocityThresholdPxPerMs,
                                layoutDirection,
                            ) {
                            var dragTargetOffset = offsetXAnimatable.value
                            // Gesture accounting is pointer-local, never Compose
                            // state written on every frame of a track swipe.
                            var dragStartTime = 0L
                            var motionJob: Job? = null

                            detectHorizontalDragGestures(
                                onDragStart = {
                                    motionJob?.cancel()
                                    dragTargetOffset = offsetXAnimatable.value
                                    motionJob =
                                        coroutineScope.launch {
                                            offsetXAnimatable.stop()
                                        }
                                    dragStartTime =
                                        SystemClock.uptimeMillis()

                                },
                                onDragCancel = {
                                    val settleFrom = dragTargetOffset
                                    motionJob?.cancel()
                                    motionJob =
                                        coroutineScope.launch {
                                            offsetXAnimatable.snapTo(settleFrom)
                                            offsetXAnimatable.animateTo(
                                                0f,
                                                animationSpec,
                                            )
                                        }
                                },
                                onHorizontalDrag = {
                                        change,
                                        dragAmount,
                                    ->
                                    change.consume()
                                    val adjustedDragAmount =
                                        if (
                                            layoutDirection ==
                                            LayoutDirection.Rtl
                                        ) {
                                            -dragAmount
                                        } else {
                                            dragAmount
                                        }

                                    val tryingToSwipeRight =
                                        adjustedDragAmount > 0f

                                    val tryingToSwipeLeft =
                                        adjustedDragAmount < 0f

                                    val canSkipPrevious =
                                        playerConnection.player.previousMediaItemIndex != -1
                                    val canSkipNext =
                                        playerConnection.player.nextMediaItemIndex != -1

                                    val allowLeft =
                                        tryingToSwipeLeft &&
                                            canSkipNext

                                    val allowRight =
                                        tryingToSwipeRight &&
                                            canSkipPrevious

                                    /*
                                     * Important donor behaviour:
                                     * even at the edge of the queue the card may
                                     * return toward the center. It never gets stuck.
                                     */
                                    val returningFromLeftEdge =
                                        tryingToSwipeRight &&
                                            !canSkipPrevious &&
                                            dragTargetOffset < 0f
                                    val returningFromRightEdge =
                                        tryingToSwipeLeft &&
                                            !canSkipNext &&
                                            dragTargetOffset > 0f
                                    val canReturnToCenter =
                                        returningFromLeftEdge ||
                                            returningFromRightEdge

                                    if (
                                        allowLeft ||
                                        allowRight ||
                                        canReturnToCenter
                                    ) {
                                        // Limit displacement to the visible card and prevent crossing
                                        // a queue edge on a large return-to-centre pointer event.
                                        val limit = size.width.toFloat() * 0.60f
                                        val lower = if (canSkipNext) -limit else minOf(0f, dragTargetOffset)
                                        val upper = if (canSkipPrevious) limit else maxOf(0f, dragTargetOffset)
                                        dragTargetOffset = (dragTargetOffset + adjustedDragAmount).coerceIn(lower, upper)
                                        val nextOffset = dragTargetOffset
                                        motionJob?.cancel()
                                        motionJob =
                                            coroutineScope.launch {
                                                offsetXAnimatable.snapTo(nextOffset)
                                            }
                                    }
                                },
                                onDragEnd = {
                                    val dragDuration =
                                        SystemClock.uptimeMillis() -
                                            dragStartTime

                                    val velocity =
                                        if (dragDuration > 0L) {
                                            kotlin.math.abs(dragTargetOffset) / dragDuration
                                        } else {
                                            0f
                                        }

                                    val currentOffset = dragTargetOffset

                                    val shouldChangeSong =
                                        (
                                            kotlin.math.abs(
                                                currentOffset,
                                            ) >
                                                fastSwipeMinDistancePx &&
                                                velocity >
                                                swipeVelocityThresholdPxPerMs
                                        ) ||
                                            (
                                                kotlin.math.abs(
                                                    currentOffset,
                                                ) >
                                                    swipeDistanceThresholdPx
                                            )

                                    if (shouldChangeSong) {
                                        val canSkipPrevious =
                                            playerConnection.player.previousMediaItemIndex != -1
                                        val canSkipNext =
                                            playerConnection.player.nextMediaItemIndex != -1
                                        if (
                                            currentOffset > 0f &&
                                            canSkipPrevious
                                        ) {
                                            seekPreviousPreservingPlayback()
                                        } else if (
                                            currentOffset <= 0f &&
                                            canSkipNext
                                        ) {
                                            seekNextPreservingPlayback()
                                        }
                                    }

                                    motionJob?.cancel()
                                    motionJob =
                                        coroutineScope.launch {
                                            offsetXAnimatable.snapTo(currentOffset)
                                            offsetXAnimatable.animateTo(
                                                0f,
                                                animationSpec,
                                            )
                                        }
                                },
                            )
                        }
                    } else {
                        baseModifier
                    }
                },
    ) {
        val capsuleBottomRadius by
            animateDpAsState(
                targetValue =
                    if (capsuleDockVisible && !standardStyle) {
                        0.dp
                    } else {
                        24.dp
                    },
                animationSpec =
                    spring(
                        dampingRatio =
                            Spring.DampingRatioNoBouncy,
                        stiffness =
                            Spring.StiffnessMediumLow,
                    ),
                label =
                    "capsuleMiniPlayerBottomRadius",
            )

        val miniPlayerShape = if (standardStyle) RoundedCornerShape(14.dp) else
            RoundedCornerShape(
                topStart = 24.dp,
                topEnd = 24.dp,
                bottomStart =
                    capsuleBottomRadius,
                bottomEnd =
                    capsuleBottomRadius,
            )

        MiniPlayerSurface(
            style = miniPlayerBackground,
            pureBlack = pureBlack,
            colors = materialPalette,
            liveVideoPalette = miniVideoActive && videoBands != null,
            sharedAnimationTime = materialMotionTime,
            animated =
                decorativeMotion &&
                    isPlaying &&
                    playbackState == Player.STATE_READY,
            glassBackdrop = if (visualsActive) glassBackdrop else null,
            glassShape = miniPlayerShape,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .miniPlayerSwipeMotion(
                        offset = { offsetXAnimatable.value },
                        layoutDirection = layoutDirection,
                    )
                    .clip(miniPlayerShape)
                    .background(Color.Transparent)
                    .border(
                        width = if (standardStyle) 0.dp else 1.dp,
                        color = if (standardStyle) Color.Transparent else
                            if (LocalCapsuleLightTheme.current &&
                                miniPlayerBackground == MiniPlayerBackgroundStyle.THEME
                            ) {
                                capsuleLightCompactTokens(MaterialTheme.colorScheme).outline
                            } else {
                                capsuleSurfaceOutline(
                                    materialPalette,
                                    glass = miniPlayerBackground == MiniPlayerBackgroundStyle.GLASS,
                                )
                            },
                        shape =
                            miniPlayerShape,
                    ),
        ) {
            Row(
                verticalAlignment =
                    Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = foregroundAlpha().coerceIn(0f, 1f) *
                                (miniInterfaceAlpha?.invoke() ?: 1f)
                        }
                        .padding(
                            horizontal = 10.dp,
                            vertical = capsuleMiniMetadataVerticalPadding(LocalDensity.current.fontScale),
                        ),
            ) {
                CapsuleMiniPlayButton(
                    position = position,
                    duration = duration,
                    playbackState =
                        playbackState,
                    isPlaying =
                        isPlaying,
                    mediaMetadata =
                        mediaMetadata,
                    playerConnection =
                        playerConnection,
                    interactionEnabled = foregroundInteractive,
                    visible = visualsActive,
                    preview = miniVideoActive,
                    allowVideoPreview = allowVideoPreview && visualsActive,
                    videoAmbientSink = miniAmbientSink,
                )

                Spacer(
                    Modifier.width(10.dp),
                )

                CapsuleMiniSongInfo(
                    mediaMetadata = remember(mediaMetadata, currentSong) {
                        mediaMetadata?.let { metadata ->
                            val matchingSong = currentSong?.takeIf { it.id == metadata.id }
                            if (metadata.explicit || matchingSong?.song?.explicit != true) metadata
                            else metadata.copy(explicit = true)
                        }
                    },
                    visible = visualsActive,
                    // Do not reset a moving marquee at the start of a visible transition.
                    // It stops only after Mini has passed its zero-alpha boundary.
                    marqueeEnabled = visualsActive,
                    modifier =
                        Modifier.weight(1f),
                )

                Spacer(
                    Modifier.width(8.dp),
                )

                CapsuleFavoriteButton(
                    liked =
                        currentSong
                            ?.song
                            ?.liked ==
                            true,
                    onClick =
                        playerConnection::toggleLike,
                    standardStyle = standardStyle,
                    interactionEnabled = foregroundInteractive,
                )
            }
        }
    }
}

@Composable
internal fun MiniPlayerSurface(
    style: MiniPlayerBackgroundStyle,
    pureBlack: Boolean,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    glassBackdrop: Backdrop? = null,
    glassShape: Shape = RoundedCornerShape(24.dp),
    liveVideoPalette: Boolean = false,
    sharedAnimationTime: State<Long>? = null,
    content: @Composable () -> Unit,
) {
    // Layout (standard or connected dock) must not override the chosen background.
    val contentColor = if (style == MiniPlayerBackgroundStyle.THEME && !pureBlack) {
        MaterialTheme.colorScheme.onSurface
    } else {
        CapsuleMiniText
    }
    Box(modifier) {
        val materialModifier = Modifier.matchParentSize()
        if (style == MiniPlayerBackgroundStyle.GLASS) {
            CapsuleGlassSurface(
                colors = colors,
                modifier = materialModifier,
                backdrop = glassBackdrop,
                shape = glassShape,
                liveVideoPalette = liveVideoPalette,
            )
        } else {
            CapsuleCompactSurfaceBackground(
                style = style,
                pureBlack = pureBlack,
                colors = colors,
                modifier = materialModifier,
                animated = animated,
                liveVideoPalette = liveVideoPalette,
                sharedAnimationTime = sharedAnimationTime,
            )
        }
        CompositionLocalProvider(LocalContentColor provides contentColor, content = content)
    }
}

@Composable
internal fun CapsuleCompactSurfaceBackground(
    style: MiniPlayerBackgroundStyle,
    pureBlack: Boolean,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    liveVideoPalette: Boolean = false,
    sharedAnimationTime: State<Long>? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val surface = MaterialTheme.colorScheme.surface
    val palette =
        listOf(
            colors.getOrElse(0) { primary },
            colors.getOrElse(1) { secondary },
            colors.getOrElse(2) { tertiary },
        )

    when (style) {
        MiniPlayerBackgroundStyle.THEME ->
            Box(
                modifier =
                    modifier.background(
                        if (pureBlack) {
                            Brush.linearGradient(
                                listOf(
                                    Color.Black,
                                    Color.Black,
                                ),
                            )
                        } else if (LocalCapsuleLightTheme.current) {
                            // Capsule Light material: use its own surface depth
                            // instead of the old 30% black gradient.
                            val tones = capsuleLightCompactTokens(MaterialTheme.colorScheme)
                            Brush.linearGradient(listOf(tones.surfaceStart, tones.surfaceEnd))
                        } else {
                            Brush.linearGradient(
                                listOf(
                                    lerp(surface, primary, 0.12f).copy(
                                        alpha = 1f,
                                    ),
                                    lerp(surface, Color.Black, 0.3f).copy(
                                        alpha = 1f,
                                    ),
                                ),
                            )
                        },
                    ),
            )

        MiniPlayerBackgroundStyle.GRADIENT ->
            CapsuleProceduralBackground(
                effect = CapsuleBackgroundEffect.MATTE_GRADIENT,
                colors = palette,
                modifier = modifier,
                compact = true,
                animated = false,
            )

        MiniPlayerBackgroundStyle.COLOR_FLOW ->
            CapsuleProceduralBackground(
                effect = CapsuleBackgroundEffect.COLOR_FLOW,
                sharedAnimationTime = sharedAnimationTime,
                colors = palette,
                modifier = modifier,
                compact = true,
                animated = animated,
            )

        MiniPlayerBackgroundStyle.CAPSULE_STAR ->
            CapsuleProceduralBackground(
                effect = CapsuleBackgroundEffect.CAPSULE_STAR,
                sharedAnimationTime = sharedAnimationTime,
                liveVideoPalette = liveVideoPalette,
                colors = palette,
                modifier = modifier,
                compact = true,
                animated = animated,
            )

        MiniPlayerBackgroundStyle.NEBULA ->
            CapsuleProceduralBackground(
                effect = CapsuleBackgroundEffect.NEBULA,
                sharedAnimationTime = sharedAnimationTime,
                colors = palette,
                modifier = modifier,
                compact = true,
                animated = animated,
            )

        MiniPlayerBackgroundStyle.CAPSULE_GLOW ->
            CapsuleProceduralBackground(
                effect = CapsuleBackgroundEffect.CAPSULE_GLOW,
                colors = palette,
                modifier = modifier,
                compact = true,
                animated = false,
            )

        MiniPlayerBackgroundStyle.GLASS ->
            CapsuleGlassSurface(
                colors = palette,
                modifier = modifier,
            )
    }
}

@Composable
private fun CapsuleMiniPlayButton(
    position: Long,
    duration: Long,
    playbackState: Int,
    isPlaying: Boolean,
    mediaMetadata: MediaMetadata?,
    playerConnection:
        com.nikhil.yt.playback.PlayerConnection,
    interactionEnabled: Boolean = true,
    visible: Boolean = true,
    preview: Boolean = false,
    allowVideoPreview: Boolean = false,
    videoAmbientSink: ((CapsuleVideoAmbientFrame) -> Unit)? = null,
) {
    val playLabel = stringResource(if (isPlaying) androidx.media3.ui.R.string.exo_controls_pause_description else R.string.play)

    // One animated width owns both the perimeter and the child layout. The Row
    // remeasures its weighted metadata as the video opens, so nothing overlaps.
    val mediaTravel = LocalPlayerMediaTravel.current
    val interfaceOwnsReveal = LocalPlayerMiniInterfaceAlpha.current != null
    val parentAspectCorrection = LocalCapsuleMiniVideoAspectCorrection.current
    val renderPreview = preview && allowVideoPreview
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val tileHeight = if (preview) MiniMediaHeight else MiniArtworkSize
    val tileRadius = if (preview) MiniMediaRadius else MiniArtworkRadius
    val targetWidth = if (preview) capsuleMiniVideoWidth(screenWidth).dp else MiniArtworkSize
    val animatedWidth by animateDpAsState(
        targetValue = targetWidth,
        // An audio cover is square from the first audio frame. Only
        // entering the wider video mode animates the layout width.
        animationSpec = tween(if (visible && preview) 320 else 0, easing = FastOutSlowInEasing),
        label = "miniMediaMorph",
    )
    val discontinuity by playerConnection.positionDiscontinuityRevision.collectAsState()
    val progress = rememberMiniProgress(position, duration, mediaMetadata?.id, discontinuity,
        running = visible && interactionEnabled && isPlaying && playbackState == Player.STATE_READY)
    val videoOpacity = animateFloatAsState(
        targetValue = if (preview && visible) 1f else 0f,
        animationSpec = tween(if (visible) 220 else 0), label = "miniVideoReveal",
    )
    // Scale the entire outlined tile together, keeping its measured touch target
    // and decoder viewport stable. isPlaying is the playback intent (not buffering).
    val mediaPauseScale = animateFloatAsState(
        targetValue = capsuleMiniPauseScale(isPlaying),
        animationSpec = tween(if (visible) 300 else 0, easing = FastOutSlowInEasing),
        label = "miniMediaPauseScale",
    )
    val pauseOverlay = animateFloatAsState(
        targetValue = if (isPlaying) 0f else 1f,
        animationSpec = tween(if (visible) 220 else 0, easing = FastOutSlowInEasing),
        label = "miniPauseOverlay",
    )
    val pauseOverlayVisible by remember { derivedStateOf { pauseOverlay.value > 0f } }
    Box(
        contentAlignment =
            Alignment.Center,
        modifier = Modifier.miniMediaSize(preferredHeight = tileHeight) {
            if (preview) animatedWidth / tileHeight else 1f
        }
            .graphicsLayer {
                val p = mediaTravel?.invoke() ?: 0f
                // One foreground envelope for title, controls and artwork.
                // Keep pause feedback independent of the page handoff.
                alpha = if (preview || interfaceOwnsReveal) 1f else playerMediaSourceAlpha(p)
                val dissolve = 1f - alpha
                val scale = mediaPauseScale.value * (1f - 0.045f * dissolve)
                // The surrounding mini card retains its physical squash, but
                // the entire media tile (including its outline) does not.
                val correction = parentAspectCorrection?.invoke() ?: 1f
                scaleX = scale / maxOf(1f, correction)
                scaleY = scale * minOf(1f, correction)
            }.miniPlayerProgress(tileRadius, progress),
    ) {
        Box(
            contentAlignment =
                Alignment.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .miniMediaViewport(tileRadius)
                    .semantics { contentDescription = playLabel }
                    .clickable(
                        enabled = interactionEnabled,
                        role = Role.Button,
                    ) {
                        if (
                            playbackState ==
                            Player.STATE_ENDED
                        ) {
                            playerConnection.player
                                .seekTo(0)

                            playerConnection.player
                                .playWhenReady =
                                true
                        } else {
                            playerConnection.player
                                .playWhenReady =
                                !playerConnection.player
                                    .playWhenReady
                        }
                    },
        ) {
            // Keep the already-decoded cover below the native layer as a safety net.
            // The retained video frame covers it during normal mini/full handoffs.
            AsyncImage(
                model = mediaMetadata?.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (preview && visible) {
                // Keep the still composited throughout the shell's travel, even
                // after the native decoder lease has moved to the full player.
                CompositionLocalProvider(
                    LocalCapsuleVideoAmbientEnabled provides (renderPreview && videoAmbientSink != null),
                    LocalCapsuleVideoAmbientSink provides videoAmbientSink,
                    LocalCapsuleVideoOutputEnabled provides renderPreview,
                ) {
                    CapsuleVideoSurface(playerConnection.service,
                        Modifier.fillMaxSize().graphicsLayer { alpha = videoOpacity.value },
                        active = renderPreview, keepScreenAwake = false, cropPreview = true)
                }
            }

            if (!isPlaying || pauseOverlayVisible) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = pauseOverlay.value }
                        .background(
                            Color.Black.copy(alpha = 0.4f),
                            miniMediaInnerShape(tileRadius),
                        ),
                )

                Icon(
                    painter =
                        painterResource(
                            if (
                                playbackState ==
                                Player.STATE_ENDED
                            ) {
                                R.drawable.replay
                            } else {
                                R.drawable.play
                            },
                        ),
                    contentDescription =
                        null,
                    tint =
                        Color.White,
                    modifier =
                        Modifier.size(20.dp).graphicsLayer { alpha = pauseOverlay.value },
                )
            }
        }
    }
}

@Composable
private fun CapsuleMiniSongInfo(
    mediaMetadata: MediaMetadata?,
    visible: Boolean,
    marqueeEnabled: Boolean = visible,
    modifier: Modifier = Modifier,
) {
    val playerConnection =
        LocalPlayerConnection.current

    val error by
        if (visible) {
            playerConnection
                ?.error
                ?.collectAsState()
                ?: remember {
                    androidx.compose.runtime.mutableStateOf<
                        androidx.media3.common.PlaybackException?
                    >(null)
                }
        } else {
            remember {
                androidx.compose.runtime.mutableStateOf<
                    androidx.media3.common.PlaybackException?
                >(null)
            }
        }

    CapsuleMiniSongMetadata(mediaMetadata, error != null, marqueeEnabled, modifier)
}

// A pure UI unit, so real narrow-screen typography can be regression-tested
// without booting playback. The same marquees remain enabled in the live player.
@Composable
internal fun CapsuleMiniSongMetadata(
    mediaMetadata: MediaMetadata?,
    hasError: Boolean,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    val compactTypography = fontScale >= 1.45f || hasError
    val metadataGap = when {
        fontScale >= 1.9f -> 1.dp
        fontScale >= 1.45f -> 2.dp
        else -> 3.dp
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
    ) {
        mediaMetadata?.let { metadata ->
            var titleViewport by remember { mutableStateOf(0) }
            var titleWidth by remember(metadata.id, metadata.title) { mutableStateOf(0) }
            val titleOverflows = titleViewport > 0 && titleWidth > titleViewport + 2
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            Text(
                text =
                    metadata.title,
                color =
                    LocalContentColor.current,
                fontSize = if (compactTypography) 14.sp else 15.sp,
                lineHeight = if (fontScale >= 1.9f) 16.sp else if (compactTypography) 17.sp else 19.sp,
                style = CapsuleMiniMetadataTextStyle,
                fontWeight =
                    FontWeight.SemiBold,
                maxLines = 1,
                overflow =
                    TextOverflow.Clip,
                onTextLayout = { titleWidth = it.size.width },
                modifier = Modifier.fillMaxWidth()
                    .onSizeChanged { titleViewport = it.width }
                    .graphicsLayer {
                        compositingStrategy = if (titleOverflows) CompositingStrategy.Offscreen
                            else CompositingStrategy.Auto
                    }
                    .drawWithCache {
                        val fadeWidth = 22.dp.toPx().coerceAtMost(size.width * 0.29f)
                        val start = if (rtl) 0f else size.width - fadeWidth
                        val inkFade = Brush.horizontalGradient(
                            0f to (if (rtl) Color.Transparent else Color.White),
                            1f to (if (rtl) Color.White else Color.Transparent),
                            startX = start, endX = start + fadeWidth,
                        )
                        onDrawWithContent {
                            drawContent()
                            if (titleOverflows && fadeWidth > 0f)
                                drawRect(inkFade, Offset(start, 0f), Size(fadeWidth, size.height),
                                    blendMode = BlendMode.DstIn)
                        }
                    }.then(
                    if (visible) Modifier.basicMarquee(
                        iterations = 1,
                        initialDelayMillis = 3000,
                        velocity = 30.dp,
                    ) else Modifier,
                ),
            )

            Spacer(Modifier.height(metadataGap))

            // Fill only the allotted mini-player metadata slot. Without a
            // weighted artist the Row measured its full intrinsic text width
            // and the right edge was clipped behind the favorite control.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (metadata.explicit) {
                    ExplicitBadge(
                        color = CapsuleMiniMuted,
                        size = 14.dp,
                        fontSize = 8.sp,
                    )

                    Spacer(
                        Modifier.width(5.dp),
                    )
                }

                Text(
                    text = metadata.artists.map { it.name }.filter { it.isNotBlank() }.joinToString(" • "),
                    color =
                        LocalContentColor.current.copy(
                            alpha = 0.76f,
                        ),
                    fontWeight = FontWeight.Medium,
                    fontSize = if (compactTypography) 12.sp else 13.sp,
                    lineHeight = if (fontScale >= 1.9f) 14.sp else if (compactTypography) 15.sp else 16.sp,
                    style = CapsuleMiniMetadataTextStyle,
                    maxLines = 1,
                    overflow =
                        TextOverflow.Clip,
                    // The badge reserves its own width; the rest belongs to
                    // the artist. Loop the marquee rather than truncating the
                    // full name permanently on narrower phones.
                    modifier = Modifier.weight(1f).then(
                        if (visible) Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 1700,
                            repeatDelayMillis = 2000,
                            velocity = 28.dp,
                        ) else Modifier,
                    ),
                )
            }

            if (hasError) {
                Text(
                    text =
                        stringResource(R.string.error_unknown),
                    color =
                        CapsuleMiniError,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    style = CapsuleMiniMetadataTextStyle,
                    maxLines = 1,
                    overflow =
                        TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CapsuleFavoriteButton(
    liked: Boolean,
    onClick: () -> Unit,
    standardStyle: Boolean = false,
    interactionEnabled: Boolean = true,
) {
    val favoriteTint = CapsuleFavoriteColors.selected(LocalContentColor.current)
    val favoriteInteraction = remember { MutableInteractionSource() }
    var userActionToken by remember { mutableIntStateOf(0) }
    Box(
        contentAlignment =
            Alignment.Center,
        modifier =
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .border(
                    width = if (standardStyle) 0.dp else 1.dp,
                    color = if (standardStyle) Color.Transparent else
                        if (liked) {
                            favoriteTint
                                .copy(
                                    alpha =
                                        0.5f,
                                )
                        } else {
                            CapsuleMiniOutline
                                .copy(
                                    alpha =
                                        0.3f,
                                )
                        },
                    shape =
                        CircleShape,
                )
                .background(
                    color = if (standardStyle) Color.Transparent else
                        if (liked) {
                            favoriteTint
                                .copy(
                                    alpha =
                                        0.1f,
                                )
                        } else {
                            Color.Transparent
                        },
                    shape =
                        CircleShape,
                )
                .clickable(
                    enabled = interactionEnabled,
                    interactionSource = favoriteInteraction,
                    indication = null,
                    onClick = {
                        // Parent vertical draggable may win/cancel PressInteraction on some touch
                        // streams. Arm the morph explicitly before the Room-backed liked state
                        // arrives, just like the full Light player does.
                        userActionToken += 1
                        onClick()
                    },
                ),
    ) {
        CapsuleFavoriteIcon(
            liked = liked,
            interactionSource = favoriteInteraction,
            tint =
                if (liked) {
                    favoriteTint
                } else {
                    LocalContentColor.current.copy(alpha = 0.65f)
                },
            modifier =
                Modifier.size(if (standardStyle) 28.dp else 24.dp),
            userActionToken = userActionToken,
        )
    }
}
