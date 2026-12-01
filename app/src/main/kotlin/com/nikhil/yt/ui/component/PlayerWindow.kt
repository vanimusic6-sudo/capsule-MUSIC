/* Capsule MUSIC — coordinated mini-to-player transition. GPL-3.0. */
package com.nikhil.yt.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

/** One live mini and one rounded destination, driven by the same physical anchor. */
@Composable
internal fun PlayerWindow(
    state: BottomSheetState,
    modifier: Modifier,
    backgroundColor: Color,
    onDismiss: (() -> Unit)?,
    compactSwipeDismissEnabled: Boolean,
    backHandlerEnabled: Boolean,
    miniHeight: Dp,
    miniInset: Dp,
    miniRadius: Dp,
    collapsedContent: @Composable BoxScope.() -> Unit,
    backgroundContent: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val mediaTravel = remember(state) { { state.visualProgress } }
    val miniInterfaceAlpha = remember(state) { { playerMiniInterfaceAlpha(state.visualProgress) } }
    // Video must not inherit the decorative page stretch. Inverse scaling
    // a child around its own centre cannot undo a parent's top-pivot stretch.
    val stableVideoWindow = rememberUpdatedState(LocalPlayerStableVideoWindow.current)
    val pageVerticalScale = remember(state) { {
        val p = state.visualProgress
        val velocity = state.frameVelocityFraction
        val impulse = if (state.isExpandedOrExpanding && velocity.isFinite() && velocity > 0f)
            playerSilkPhase(velocity, 0f, 2.5f) *
                playerSilkPhase(p, 0.025f, 0.18f) *
                (1f - playerSilkPhase(p, 0.55f, 0.95f))
        else 0f
        playerPageMediaScale(stableVideoWindow.value, impulse)
    } }
    val arbiter = remember(state) { MiniPlayerGestureArbiter() }
    val insets = WindowInsets.systemBars
    val direction = LocalLayoutDirection.current
    val localDensity = LocalDensity.current
    val navigationHeight = LocalPlayerNavigationHeight.current
    val leftInset = with(localDensity) { miniInset.toPx() } + insets.getLeft(localDensity, direction)
    val rightInset = with(localDensity) { miniInset.toPx() } + insets.getRight(localDensity, direction)
    // Only layout coordinates are retained. Frame progress is read inside
    // graphics layers, so exposing blocks does not remeasure the editor.
    val pageCoordinates = remember(state) { mutableStateOf<LayoutCoordinates?>(null) }
    val contentAperture = remember(state, localDensity, leftInset, rightInset, navigationHeight, miniHeight, pageVerticalScale) {
        PlayerContentAperture { child, top, height ->
            val p = state.visualProgress
            val page = pageCoordinates.value
            if (p >= 1f || page == null || !page.isAttached || child == null || !child.isAttached) 1f
            else {
                val canvasTop = page.localPositionOf(child, Offset.Zero).y
                val frame = with(localDensity) {
                    playerPresentationBounds(p, page.size.width.toFloat(), page.size.height.toFloat(),
                        (state.expandedBound - state.collapsedBound).toPx(), miniHeight.toPx(),
                        leftInset, rightInset, navigationHeight.toPx())
                }
                val exposed = minOf(frame.height, page.size.height - frame.top) / pageVerticalScale()
                playerApertureLayerAlpha(
                    playerFullInterfaceAlpha(p),
                    playerApertureBlockAlpha(exposed, canvasTop + top, height),
                )
            }
        }
    }
    val interaction = remember(state) { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val compactInteractive by remember(state) { derivedStateOf { state.compactForegroundAcceptsInput } }
    LaunchedEffect(state, pressed, compactInteractive) {
        state.setCompactOpenPress(pressed && compactInteractive)
    }
    val renderPage by remember(state) { derivedStateOf {
        !state.isDismissed && (pressed || state.isExpandedOrExpanding || state.isAnimationRunning ||
            state.compactOpenPress || playerPageVisible(state.visualProgress))
    } }
    val sceneTransitioning by remember(state) { derivedStateOf {
        state.isAnimationRunning || state.compactOpenPress || (state.isExpandedOrExpanding && !state.isExpanded)
    } }
    val pageDraws by remember(state) { derivedStateOf { playerPageVisible(state.visualProgress) } }
    val liftShadowDraws by remember(state) { derivedStateOf { playerLiftShadowAlpha(state.visualProgress) > 0f } }
    val sourceDraws by remember(state) { derivedStateOf {
        !state.isDismissed && playerMiniDrawAlpha(state.visualProgress) > 0f
    } }
    val sourceClock by remember(state) { derivedStateOf {
        sourceDraws && !state.isAnimationRunning && !state.isExpandedOrExpanding
    } }
    val pageAccessible by remember(state) { derivedStateOf {
        state.isExpandedOrExpanding && playerPageAcceptsInput(state.visualProgress)
    } }
    val intercept by remember(state) { derivedStateOf {
        playerSceneShouldInterceptTouch(state.visualProgress, state.isExpandedOrExpanding, state.isDismissed)
    } }

    if (backHandlerEnabled && state.isExpandedOrExpanding) BackHandler(onBack = state::collapseSoft)

    Box(
        modifier.fillMaxSize().clipToBounds()
            .then(if (intercept) Modifier.pointerInput(state, leftInset, rightInset, miniHeight) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val p = state.visualProgress
                    val dockTop = (state.expandedBound - state.collapsedBound).toPx()
                    val miniTop = dockTop + playerMiniTravelPx(p, dockTop, density, state.frameVelocityFraction) +
                        (state.collapsedBound - state.value).toPx().coerceAtLeast(0f)
                    val compactHit = state.compactForegroundAcceptsInput &&
                        down.position.x in leftInset..(size.width - rightInset) &&
                        down.position.y in miniTop..(miniTop + miniHeight.toPx())
                    if (!compactHit && (!state.isExpandedOrExpanding || !playerPageAcceptsInput(p))) {
                        down.consume()
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                }
            } else Modifier),
    ) {
        // The actual compact card moves, not a captured replica.
        if (onDismiss == null || !state.isDismissed) {
            Box(
                Modifier.zIndex(2f)
                    .offset { IntOffset(0, (state.expandedBound - state.collapsedBound).roundToPx()) }
                    .fillMaxWidth().height(miniHeight)
                    .graphicsLayer {
                        val p = state.visualProgress
                        val dockTop = (state.expandedBound - state.collapsedBound).toPx()
                        alpha = playerMiniDrawAlpha(p)
                        // A retained, invisible mini cannot sit over the full player's
                        // hit targets. Move it outside the viewport only once alpha is zero.
                        translationY = if (alpha <= 0f) state.collapsedBound.toPx() + miniHeight.toPx()
                            else (state.collapsedBound - state.value).toPx().coerceAtLeast(0f) +
                                playerMiniTravelPx(p, dockTop, density, state.frameVelocityFraction)
                    }
                    .semantics { if (!compactInteractive) hideFromAccessibility() }
                    .then(if (compactSwipeDismissEnabled && onDismiss != null && compactInteractive)
                        Modifier.bottomSheetDraggable(
                            state = state, onDismiss = onDismiss, dismissOnlyFromCollapsed = true,
                            miniGestureArbiter = arbiter, compactDismissOnly = true,
                        ) else Modifier)
                    .then(if (compactInteractive) Modifier.clickable(
                        interactionSource = interaction, indication = null, onClick = state::expandSoft,
                    ) else Modifier)
                    .drawWithContent { if (sourceDraws) drawContent() },
            ) {
                CompositionLocalProvider(
                    LocalCapsuleBackgroundMotionEnabled provides sourceClock,
                    LocalMiniPlayerGestureArbiter provides arbiter,
                    LocalPlayerMediaTravel provides mediaTravel,
                    LocalPlayerMiniInterfaceAlpha provides miniInterfaceAlpha,
                ) { collapsedContent() }
            }
        }

        if (renderPage) {
            // A thin cached gradient gives the rising surface depth. Unlike a
            // full-screen blurred shadow it never samples or repaints Home.
            val liftShadow = remember {
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
            }
            Box(
                Modifier.fillMaxWidth().height(14.dp).zIndex(0.5f)
                    .graphicsLayer {
                        val p = state.visualProgress
                        alpha = playerLiftShadowAlpha(p)
                        val dockTop = (state.expandedBound - state.collapsedBound).toPx()
                        translationY = dockTop * (1f - playerFrameGeometryProgress(p)) - size.height
                    }
                    .drawWithContent { if (liftShadowDraws) drawContent() }
                    .background(liftShadow),
            )
            key("capsule-player-window") {
                Box(
                    Modifier.fillMaxSize().zIndex(1f)
                        .semantics { if (!pageAccessible) hideFromAccessibility() }
                        // An invisible full-size layer must not steal the dock's
                        // hit targets. Disable its pointer tree at compact rest.
                        .graphicsLayer {
                            val p = state.visualProgress
                            val opacity = playerTravelPresentationOpacity(p, state.frameVelocityFraction)
                            alpha = opacity
                            when {
                                opacity <= 0f -> {
                                    translationY = size.height
                                    shape = RectangleShape
                                    clip = false
                                }
                                p >= 1f -> {
                                    translationY = 0f
                                    shape = RectangleShape
                                    clip = false
                                }
                                else -> {
                                    val frame = playerPresentationBounds(p, size.width, size.height,
                                        (state.expandedBound - state.collapsedBound).toPx(),
                                        miniHeight.toPx(), leftInset, rightInset, navigationHeight.toPx())
                                    translationY = frame.top
                                    val radius = playerPageRadius(p, miniRadius.toPx(), density)
                                        .coerceAtMost(minOf(frame.width, frame.height) * 0.5f)
                                    shape = PlayerWindowShape(Rect(frame.left, 0f, frame.right, frame.height), radius, 0f)
                                    clip = true
                                }
                            }
                        }
                        .drawWithContent { if (pageDraws) drawContent() },
                ) {
                    // One complete destination surface; all designs keep their native layout.
                    CompositionLocalProvider(
                        LocalCapsuleBackgroundMotionEnabled provides (pageDraws && !state.isAnimationRunning),
                        LocalPlayerSceneTransition provides sceneTransitioning,
                        LocalPlayerMediaTravel provides mediaTravel,
                        LocalPlayerFullInterfaceOwnsReveal provides true,
                        LocalPlayerContentAperture provides contentAperture,
                        LocalPlayerPageVerticalScale provides pageVerticalScale,
                    ) {
                        // Isolate native content in a stable render node. The outer layer owns
                        // the animated aperture and whole-page alpha, not each child draw.
                        Box(Modifier.fillMaxSize().graphicsLayer {
                            // Audio retains the shell impulse; video is rigid at its source.
                            scaleY = pageVerticalScale()
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                        }.background(backgroundColor)) {
                            Box(Modifier.fillMaxSize(), content = backgroundContent)
                            // The background keeps moving across the shared
                            // foreground crossover. Keep the page and decoder
                            // mounted even when their foreground is transparent.
                            Box(Modifier.fillMaxSize().onGloballyPositioned {
                                pageCoordinates.value = it
                            }.graphicsLayer {
                                alpha = playerFullInterfaceAlpha(state.visualProgress)
                            }, content = content)
                        }
                    }
                }
            }
        }
    }
}

/** Actual app navigation height; zero for rail layouts and routes without a bar. */
internal val LocalPlayerNavigationHeight = staticCompositionLocalOf { 0.dp }

/** A cached artwork enters with the page instead of starting a separate reveal. */
internal val LocalPlayerSceneTransition = staticCompositionLocalOf { false }

/** The full foreground already has a single optical envelope. Its artwork
 * must not multiply it by an independent reveal or zoom during page travel. */
internal val LocalPlayerFullInterfaceOwnsReveal = staticCompositionLocalOf { false }

/** Local, layout-aware reveal for the lower control groups; never the video. */
internal fun interface PlayerContentAperture {
    fun alpha(canvas: LayoutCoordinates?, top: Float, height: Float): Float
}
internal val LocalPlayerContentAperture = staticCompositionLocalOf<PlayerContentAperture?> { null }

/** Compact foreground only; its surface/background continues to travel. */
internal val LocalPlayerMiniInterfaceAlpha = staticCompositionLocalOf<(() -> Float)?> { null }

/** Shared position for a reversible optical media handoff; null outside PlayerWindow. */
internal val LocalPlayerMediaTravel = staticCompositionLocalOf<(() -> Float)?> { null }

/** A live movie uses rigid page geometry, regardless of player skin. */
internal val LocalPlayerStableVideoWindow = staticCompositionLocalOf { false }

/** Read on the graphics layer, so aspect correction never relayouts the page. */
internal val LocalPlayerPageVerticalScale = staticCompositionLocalOf<(() -> Float)?> { null }
