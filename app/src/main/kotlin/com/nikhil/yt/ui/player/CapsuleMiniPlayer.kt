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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableStateOf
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
import com.nikhil.yt.models.artistCreditLine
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
// lines in a fixed 64dp mini player. Keep the actual text sizes unchanged.
private val CapsuleMiniMetadataTextStyle =
    TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))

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
    val miniAmbientAlpha by animateFloatAsState(
        targetValue = if (miniAmbientVisible) 1f else 0f,
        animationSpec = tween(300), label = "miniVideoLight",
    )

    val miniPlayerBackground by
        rememberEnumPreference(
            MiniPlayerBackgroundStyleKey,
            defaultValue = ReleaseAppearanceDefaults.miniPlayerBackground,
        )

    val miniArtworkColors =
        rememberCapsuleArtworkColors(
            mediaMetadata = mediaMetadata,
            // Palette extraction is event-driven and cached, not a frame clock. Keep it warm while
            // another player surface covers the mini-player so collapsing reveals the correct
            // colour immediately instead of painting after the animation has already started.
            enabled =
                onScreen &&
                    miniPlayerBackground !=
                    MiniPlayerBackgroundStyle.THEME,
        )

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

    val density = LocalDensity.current
    val normalizedSwipeSensitivity = swipeSensitivity.coerceIn(0f, 1f)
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
                            var totalDragDistance = 0f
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

                                    totalDragDistance =
                                        0f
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
                                        totalDragDistance +=
                                            kotlin.math.abs(
                                                adjustedDragAmount,
                                            )

                                        dragTargetOffset += adjustedDragAmount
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
                                            totalDragDistance /
                                                dragDuration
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
            colors = miniArtworkColors,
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
                                    miniArtworkColors,
                                    glass = miniPlayerBackground == MiniPlayerBackgroundStyle.GLASS,
                                )
                            },
                        shape =
                            miniPlayerShape,
                    ),
        ) {
            val sample = miniAmbient?.second
            if (sample != null && (miniAmbientVisible || miniAmbientAlpha > 0f)) {
                CapsuleVideoAmbientBackdrop(
                    bands = sample.bands, field = sample.field,
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = miniAmbientAlpha },
                    animated = visualsActive && allowVideoPreview && miniVideoActive,
                )
            }
            CompositionLocalProvider(LocalContentColor provides
                (if (miniAmbientVisible || miniAmbientAlpha > 0.5f) Color.White else LocalContentColor.current)) {
            Row(
                verticalAlignment =
                    Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = foregroundAlpha().coerceIn(0f, 1f)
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
                    standardStyle = standardStyle,
                    interactionEnabled = foregroundInteractive,
                    allowVideoPreview = allowVideoPreview && visualsActive,
                    videoAmbientSink = miniAmbientSink,
                )

                Spacer(
                    Modifier.width(12.dp),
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
            )
        } else {
            CapsuleCompactSurfaceBackground(
                style = style,
                pureBlack = pureBlack,
                colors = colors,
                modifier = materialModifier,
                animated = animated,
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
                colors = palette,
                modifier = modifier,
                compact = true,
                animated = animated,
            )

        MiniPlayerBackgroundStyle.CAPSULE_STAR ->
            CapsuleProceduralBackground(
                effect = CapsuleBackgroundEffect.CAPSULE_STAR,
                colors = palette,
                modifier = modifier,
                compact = true,
                animated = animated,
            )

        MiniPlayerBackgroundStyle.NEBULA ->
            CapsuleProceduralBackground(
                effect = CapsuleBackgroundEffect.NEBULA,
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
    standardStyle: Boolean = false,
    interactionEnabled: Boolean = true,
    allowVideoPreview: Boolean = false,
    videoAmbientSink: ((CapsuleVideoAmbientFrame) -> Unit)? = null,
) {
    val playLabel = stringResource(if (isPlaying) androidx.media3.ui.R.string.exo_controls_pause_description else R.string.play)

    val videoState by playerConnection.service.videoPlaybackState.collectAsState()
    // Slot geometry belongs to the current video session, not the output lease.
    // Retain it while the window travels; only the actual surface changes owner.
    val preview = (videoState.needsSurface || videoState.presentingVideo) &&
        mediaMetadata != null && videoState.mediaId == mediaMetadata.id
    val renderPreview = preview && allowVideoPreview
    val artShape = RoundedCornerShape(11.dp)
    Box(
        contentAlignment =
            Alignment.Center,
        modifier = (if (preview) Modifier.size(width = 92.dp, height = 52.dp)
            else Modifier.size(52.dp)).miniPlayerProgress(position, duration),
    ) {
        Box(
            contentAlignment =
                Alignment.Center,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .then(if (preview) Modifier.background(Color.Black) else Modifier)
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
            if (renderPreview) {
                // Only the active mini output samples tiny video frames; no extra decoder.
                CompositionLocalProvider(
                    LocalCapsuleVideoAmbientEnabled provides (videoAmbientSink != null),
                    LocalCapsuleVideoAmbientSink provides videoAmbientSink,
                    LocalCapsuleVideoOutputEnabled provides true,
                ) {
                    CapsuleVideoSurface(playerConnection.service, Modifier.fillMaxSize(), keepScreenAwake = false)
                }
            }
            if (!preview) {
                AsyncImage(
                    model = mediaMetadata?.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(artShape),
                )
            }

            if (
                !isPlaying ||
                playbackState ==
                Player.STATE_ENDED
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(alpha = 0.4f),
                            artShape,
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
                        Modifier.size(20.dp),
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
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement =
            Arrangement.Center,
    ) {
        mediaMetadata?.let { metadata ->
            Text(
                text =
                    metadata.title,
                color =
                    LocalContentColor.current,
                fontSize = 14.sp,
                lineHeight = 17.sp,
                style = CapsuleMiniMetadataTextStyle,
                fontWeight =
                    FontWeight.Medium,
                maxLines = 1,
                overflow =
                    TextOverflow.Clip,
                modifier = Modifier.fillMaxWidth().then(
                    if (visible) Modifier.basicMarquee(
                        iterations = 1,
                        initialDelayMillis = 3000,
                        velocity = 30.dp,
                    ) else Modifier,
                ),
            )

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
                    text = metadata.artists.artistCreditLine(),
                    color =
                        LocalContentColor.current.copy(
                            alpha = 0.7f,
                        ),
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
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
                .size(40.dp)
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
                Modifier.size(if (standardStyle) 26.dp else 20.dp),
            userActionToken = userActionToken,
        )
    }
}
