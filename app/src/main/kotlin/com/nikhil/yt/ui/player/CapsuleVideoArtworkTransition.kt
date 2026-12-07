/* Capsule MUSIC — stable GPU cover/video composition. GPL-3.0. */
package com.nikhil.yt.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import com.nikhil.yt.ui.component.LocalPlayerMediaTravel
import com.nikhil.yt.ui.component.LocalPlayerFullInterfaceOwnsReveal
import com.nikhil.yt.ui.component.playerMediaDestinationAlpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.PI

internal enum class CapsuleVideoArtworkMotion { SCULPTED, IMMERSIVE }

/** Each skin gets its own optical handoff; physical layout stays shared. */
internal enum class CapsuleVideoBlendStyle { LIGHT, IMMERSION }

internal data class CapsuleVideoBlendSpec(
    /** Shared spring progress before the first visible VIDEO pixel. */
    val fadeStart: Float,
    /** Reversible handover distance in the same shared spring timeline. */
    val fadeSpan: Float,
)

internal fun capsuleVideoBlendSpec(style: CapsuleVideoBlendStyle): CapsuleVideoBlendSpec =
    when (style) {
        CapsuleVideoBlendStyle.LIGHT -> CapsuleVideoBlendSpec(fadeStart = 0.58f, fadeSpan = 0.42f)
        CapsuleVideoBlendStyle.IMMERSION -> CapsuleVideoBlendSpec(fadeStart = 0.30f, fadeSpan = 0.70f)
    }

/**
 * Blend both children from one physical timeline, with no separately retargeted
 * alpha animations. Closing retraces opening exactly from the spring's current
 * velocity, and a completed VIDEO can stay mounted without bleeding through.
 */
internal fun capsulePhotoOpacity(progress: Float, style: CapsuleVideoBlendStyle): Float {
    val blend = capsuleVideoBlendSpec(style)
    // Keep main's solid cover on reverse, but ease into the first visible
    // VIDEO pixels earlier. The cubic component removes the long optical dead zone.
    val p = if (progress.isFinite()) ((progress - blend.fadeStart) / blend.fadeSpan).coerceIn(0f, 1f) else 0f
    return (1f - (0.55f * smoothVideoStep(p) + 0.45f * p * p * (3f - 2f * p))).coerceIn(0f, 1f)
}

/**
 * All designs use the source display aspect and GPU-clipped shared silhouette.
 * Both children retain FIXED measured sizes. Only graphics layers redraw
 * on each spring frame, so TextureView never gets laid out/resized per frame.
 *
 * Reversing the target while in flight retains the spring's velocity.
 */
@Composable
internal fun CapsuleVideoArtworkTransition(
    presentingVideo: Boolean,
    needsSurface: Boolean,
    modifier: Modifier = Modifier,
    transitionKey: Any? = null,
    // Immersion shares the same physical spring with its background.
    // The other skins still own their motion as before.
    sharedProgress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>? = null,
    fillArtworkSlot: Boolean = false,
    artworkCornerRadius: Dp = 24.dp,
    videoCornerRadius: Dp = 24.dp,
    artworkOffsetY: Dp = 0.dp,
    videoSidePadding: Dp = 0.dp,
    videoWidthScale: Float = 1f,
    independentVideoViewport: Boolean = false,
    motion: CapsuleVideoArtworkMotion = CapsuleVideoArtworkMotion.SCULPTED,
    blendStyle: CapsuleVideoBlendStyle = CapsuleVideoBlendStyle.LIGHT,
    fixedImmersiveArtwork: Boolean = false,
    artworkBackground: Color = Color.Transparent,
    outline: Color = Color.Transparent,
    artworkClickable: Boolean = false,
    onArtworkClick: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") videoSourceSize: Size? = null,
    video: @Composable (active: Boolean) -> Unit,
    artwork: @Composable () -> Unit,
) {
    // Artwork taps open Lyrics. The default Material ripple would flood the large
    // artwork bounds with a pale veil during the Lyrics aperture animation.
    // Keep click semantics and hit target, but never draw a pressed overlay.
    val artworkTapInteraction = remember { MutableInteractionSource() }
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val windowWidth = with(density) { configuration.screenWidthDp.dp.roundToPx() }
    val windowHeight = with(density) { configuration.screenHeightDp.dp.roundToPx() }
    val immersive = motion == CapsuleVideoArtworkMotion.IMMERSIVE
    val target = if (presentingVideo) 1f else 0f
    // Animatable exposes isRunning: a video surface cannot be destroyed for
    // one frame when an underdamped closing spring crosses zero and rebounds.
    // animateTo() maintains velocity on target reversal (including mid-flight).
    // Each mediaId gets its own starting position without carry-over.
    val body = sharedProgress ?: remember(transitionKey) { Animatable(target) }
    LaunchedEffect(body, target, immersive) {
        // An initial AUDIO placeholder already sits at zero. Starting a
        // no-op spring there can momentarily mark isRunning=true and mount
        // the black video surface before the cover image is ready.
        if (abs(body.value - target) > 0.0001f || abs(body.velocity) > 0.0001f) {
            body.animateTo(
                targetValue = target,
                animationSpec = if (immersive)
                    spring(dampingRatio = 0.90f, stiffness = 106f, visibilityThreshold = 0.001f)
                else
                    spring(dampingRatio = 0.94f, stiffness = 162f, visibilityThreshold = 0.001f),
            )
        }
    }
    // Both player families now have a leading-edge spring. In Light it
    // is tighter and almost critically damped: enough for attached-edge drag,
    // not the bigger liquid wobble of Immersion.
    val lead = remember(transitionKey) { Animatable(target) }
    LaunchedEffect(lead, target, immersive) {
        if (abs(lead.value - target) > 0.0001f || abs(lead.velocity) > 0.0001f) {
            lead.animateTo(
                targetValue = target,
                animationSpec = if (immersive)
                    spring(dampingRatio = 0.84f, stiffness = 184f, visibilityThreshold = 0.001f)
                else
                    spring(dampingRatio = 0.90f, stiffness = 242f, visibilityThreshold = 0.001f),
            )
        }
    }
    // Optical reveal is derived directly from body.value inside GPU layers.
    // No separate coroutine/frame-clock: this also makes the transitions
    // reproducible by Robolectric and avoids photo/video state drift.
    // Render lease must not flicker during a negative spring overshoot.
    // Derived state only changes composition at the mount/unmount boundary.
    val surfaceActive by remember(presentingVideo, needsSurface, body, lead) {
        derivedStateOf {
            presentingVideo || needsSurface || body.isRunning || lead.isRunning ||
                abs(body.value) > 0.001f || abs(lead.value) > 0.001f
        }
    }

    val mediaTravel = LocalPlayerMediaTravel.current
    val interfaceOwnsReveal = LocalPlayerFullInterfaceOwnsReveal.current
    BoxWithConstraints(modifier.fillMaxSize().graphicsLayer {
        val stableVideo = surfaceActive || presentingVideo
        val p = mediaTravel?.invoke()
        // Already-playing video is rendered in its final state. The outer
        // PlayerWindow alone owns the opening/closing motion and opacity.
        val reveal = if (stableVideo || interfaceOwnsReveal || p == null) 1f else playerMediaDestinationAlpha(p)
        alpha = reveal
        val dissolve = 1f - reveal
        // The movie travels with the page. No secondary scale, counter-scale
        // or translation around a different pivot during mini/full opening.
        scaleX = if (stableVideo) 1f else 1f - 0.035f * dissolve
        scaleY = scaleX
        translationY = if (stableVideo) 0f else 6.dp.toPx() * dissolve
    }, contentAlignment = Alignment.Center) {
        val slotWidth = constraints.maxWidth.coerceAtLeast(1)
        val slotHeight = constraints.maxHeight.coerceAtLeast(1)
        val coverWidth = if (fillArtworkSlot) slotWidth else min(slotWidth, slotHeight)
        val coverHeight = if (fillArtworkSlot) slotHeight else coverWidth
        // The old coerceAtLeast(slotWidth) silently disabled the device-width
        // cap in Immersion, whose slot is full bleed. Its VIDEO window became
        // almost screen-wide while Light were inset. All designs now
        // share an explicit screen-relative target. Keep the user-sized Light
        // artwork slot as an upper bound when it is unusually small.
        val sharedWindowWidth = (windowWidth - with(density) { 32.dp.roundToPx() }).coerceAtLeast(1)
        val availableVideoWidth = ((slotWidth * videoWidthScale).roundToInt() -
            with(density) { (videoSidePadding.toPx() * 2).roundToInt() }).coerceAtLeast(1)
        // A custom resized AUDIO cover must never shrink the VIDEO decoder:
        // only a screen-level height budget applies to Light's VIDEO target.
        val videoHeightLimit = if (independentVideoViewport)
            (windowHeight * 0.40f).roundToInt().coerceAtLeast(1)
        else slotHeight
        // The design owns the window; the decoder owns only its inner fitted image.
        // Even a late change of coded dimensions must not resize this contour.
        val videoBounds = capsuleVideoWindowSize(
            minOf(if (independentVideoViewport) sharedWindowWidth else availableVideoWidth, sharedWindowWidth),
            videoHeightLimit,
        )
        val videoWidth = videoBounds.width
        val videoHeight = videoBounds.height
        // A small, fixed overscan is reserved around Immersion so the jelly
        // silhouette cannot be cropped by its own graphics layer at the peak.
        val overscan = with(density) { (if (immersive) 8.dp else 5.dp).roundToPx() }
        // Centre the native window on whole pixels. An odd parent-child size
        // difference otherwise puts the Compose contour half a pixel away
        // from the integer-positioned AndroidView.
        val frameWidth = capsuleVideoAlignedFrameDimension(coverWidth, videoWidth, overscan)
        val frameHeight = capsuleVideoAlignedFrameDimension(coverHeight, videoHeight, overscan)
        val frameWidthDp = with(density) { frameWidth.toDp() }
        val frameHeightDp = with(density) { frameHeight.toDp() }
        val coverWidthDp = with(density) { coverWidth.toDp() }
        val coverHeightDp = with(density) { coverHeight.toDp() }
        val videoWidthDp = with(density) { videoWidth.toDp() }
        val videoHeightDp = with(density) { videoHeight.toDp() }
        val directVideoShape = remember(videoCornerRadius) { RoundedCornerShape(videoCornerRadius) }
        val coverOffset = with(density) { artworkOffsetY.toPx() }
        val artworkRadius = with(density) { artworkCornerRadius.toPx() }
        val videoRadius = with(density) { videoCornerRadius.toPx() }
        // Fixed per layout; avoid repeated density conversion and Stroke allocation in draw.
        val contourPullPx = with(density) { (if (immersive) 6.dp else 4.dp).toPx() }
        val contourOutlineStroke = Stroke(with(density) { 1.dp.toPx() })

        // Immersion is a FULL-BLEED artwork dissolved into a stationary page
        // gradient, not a card. The previous implementation clipped/scaled its
        // album inside the moving VIDEO contour, changing the visible artwork
        // pixels right at the page gradient seam on every closing frame. Keep
        // the poster + its lower fade pinned to the screen, and morph ONLY the
        // VIDEO window above it. Both layers use the same spring progress.
        if (fixedImmersiveArtwork) {
            // A colour matte behind the photo used to show through its alpha
            // feather, hiding the actual scene continuation behind it. This
            // fixed artwork layer MUST remain transparent outside the bitmap.
            // Light keep the separate opaque protective matte below.
            Box(
                Modifier
                    .requiredSize(coverWidthDp, coverHeightDp)
                    .graphicsLayer { alpha = capsulePhotoOpacity(body.value, blendStyle) },
                contentAlignment = Alignment.Center,
            ) { artwork() }
        }

        // Geometry is one shared bounds transformation. Sequential vertical
        // then horizontal resize in the old implementation felt like two
        // separate snapping animations, not one attached material surface.
        // The renderer is NEVER resized; only this contour follows the spring.
        fun widthAt(p: Float, leading: Float): Float {
            val base = sharedVideoMorphDimension(coverWidth, videoWidth, p)
            // Immersion is now a stretch-and-dissolve of the VIDEO picture,
            // not a rubber-edged geometric deformation of the viewport.
            val sticky = if (immersive) 0f else sculptedStickyStretch(p.coerceIn(0f, 1f), leading)
            return base * (1f + sticky)
        }
        fun heightAt(p: Float, leading: Float): Float {
            val base = sharedVideoMorphDimension(coverHeight, videoHeight, p)
            // Immersion is now a stretch-and-dissolve of the VIDEO picture,
            // not a rubber-edged geometric deformation of the viewport.
            val sticky = if (immersive) 0f else sculptedStickyStretch(p.coerceIn(0f, 1f), leading)
            return base * (1f - sticky * 0.55f)
        }
        Box(
            Modifier
                .requiredSize(frameWidthDp, frameHeightDp)
                .graphicsLayer {
                    val p = body.value
                    val leading = lead.value
                    val w = widthAt(p, leading)
                    val h = heightAt(p, leading)
                    val adhesion = if (immersive) 0f
                        else sculptedEdgeTension(p, leading)
                    val left = (size.width - w) / 2f
                    val top = (size.height - h) / 2f
                    // Corner radius is *part of* the moving silhouette, not
                    // another smoothstep that stays square for half the travel
                    // then suddenly rounds near the video frame. Light
                    // will keep their existing artwork radius at both ends.
                    val radius = capsuleMorphCornerRadius(
                        artworkRadius, videoRadius, p,
                    ).coerceIn(0f, min(w, h) / 2f)
                    // One continuous cubic contour across both styles and
                    // throughout the entire motion. Never switch between
                    // RoundRect and an elastic path mid-flight: the change in
                    // corner curvature itself caused an apparent sharp 'pop'.
                    val pullPx = contourPullPx * adhesion
                    // At the video endpoint the exact-sized movie owns its
                    // rounded outline. A large generic-path parent clipped
                    // a nested TextureView/bitmap inconsistently while the
                    // entire page was also translucent. Keep the elastic
                    // path only for the actual album/video morph.
                    val settledVideo = presentingVideo && !body.isRunning && !lead.isRunning &&
                        p >= 0.999f && abs(leading - 1f) <= 0.001f
                    if (!settledVideo) {
                        shape = GenericShape { _, _ ->
                            addPath(capsuleStickyContourPath(left, top, w, h, radius, pullPx))
                        }
                    }
                    clip = !settledVideo
                    // The picture itself is the edge; no second elevated silhouette
                    // or dark halo protruding around the video.
                    shadowElevation = 0f
                    translationY = coverOffset * (1f - p.coerceIn(0f, 1f))
                }
                .drawWithContent {
                    drawContent()
                    if (outline.alpha > 0f) {
                        val p = body.value
                        val leading = lead.value
                        val w = widthAt(p, leading)
                        val h = heightAt(p, leading)
                        val adhesion = if (immersive) 0f
                            else sculptedEdgeTension(p, leading)
                        val left = (size.width - w) / 2f
                        val top = (size.height - h) / 2f
                        val radius = capsuleMorphCornerRadius(artworkRadius, videoRadius, p)
                            .coerceIn(0f, min(w, h) / 2f)
                        val pullPx = contourPullPx * adhesion
                        drawPath(
                            path = capsuleStickyContourPath(left, top, w, h, radius, pullPx),
                            color = outline,
                            style = contourOutlineStroke,
                        )
                    }
                }
                .clickable(
                    interactionSource = artworkTapInteraction,
                    indication = null,
                    enabled = artworkClickable,
                    onClick = onArtworkClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            // The VIDEO decoder is not an artwork placeholder. Without this gate a
            // black 16:9 rectangle was composed before the first cover loaded,
            // even in AUDIO/VIDEO N/A. Keep it mounted throughout preparation
            // and reverse animation, then release it when that phase finishes.
            if (surfaceActive) {
                Box(
                    Modifier
                        .requiredSize(videoWidthDp, videoHeightDp)
                        .graphicsLayer {
                            val p = body.value
                            val contourWidth = widthAt(p, lead.value)
                            val contourHeight = heightAt(p, lead.value)
                            // The decoded frame is never a rubber sheet. Fit
                            // uniformly inside the moving contour, never zoom
                            // past the final native rectangle and never crop
                            // encoded black bars or the sides of a wide movie.
                            // Only the actual AUDIO/VIDEO mode switch may
                            // morph the contour. Mini/full travel is irrelevant.
                            val scale = if (presentingVideo && !body.isRunning && !lead.isRunning &&
                                p >= 0.999f && abs(lead.value - 1f) <= 0.001f) 1f
                            else capsuleVideoMorphFitScale(
                                contourWidth, contourHeight, videoWidth, videoHeight,
                            ) * capsuleVideoElasticScale(p, lead.value, immersive)
                            scaleX = scale
                            scaleY = scale
                            // Native output, retained bitmap and matte share
                            // one exact rectangular render node and outline.
                            // No square black surface can precede its corners.
                            shape = directVideoShape
                            clip = true
                            // The native VIDEO can stay mounted for recovery
                            // while becoming optically invisible under the
                            // outgoing photo. An actual zero-alpha renderer
                            // prevents stale VIDEO leaking through any corner
                            // even on devices with different RenderNode order.
                            alpha = if (fixedImmersiveArtwork)
                                1f - capsulePhotoOpacity(p, blendStyle)
                            else
                                capsuleVideoRenderAlpha(capsulePhotoOpacity(p, blendStyle), blendStyle)
                            translationY = 0f
                        }
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    video(true)
                }
            }
            // This FULL-SIZE opaque matte is important: the album artwork is
            // often FIT/CROP with different dimensions and its independently
            // deformed child can leave tiny triangular gaps near the rounded
            // contour. Those gaps must show album tone, NEVER a video frame.
            // Animating the matte+bitmap together also eliminates double-alpha
            // compositing at the edges, with a single GPU opacity layer.
            if (!fixedImmersiveArtwork) Box(
                Modifier
                    // Android's VIDEO TextureView and a full-frame Compose
                    // alpha layer may be reordered across render nodes. Make
                    // the album/matte the explicit front-most child even when
                    // VIDEO is retained while closing (needsSurface=true).
                    .zIndex(1f)
                    .requiredSize(frameWidthDp, frameHeightDp)
                    .graphicsLayer { alpha = capsulePhotoOpacity(body.value, blendStyle) }
                    .background(artworkBackground.compositeOver(Color(0xFF141414))),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .requiredSize(coverWidthDp, coverHeightDp)
                        .graphicsLayer {
                            val p = body.value
                            if (immersive) {
                                // Immersion's album is the TOP of a stationary,
                                // screen-aligned gradient. Scaling its bitmap
                                // during VIDEO -> AUDIO moves the colour sampled
                                // at the bottom seam while the page gradient does
                                // not move: a one-frame colour flash on each
                                // redraw, especially apparent at 60 Hz. The
                                // closing mask is smaller than the original
                                // full-bleed album, so no artwork rescale is
                                // needed to fill it. Keep the album fixed and
                                // let the common contour do the physical work.
                                scaleX = 1f
                                scaleY = 1f
                            } else {
                                val fill = maxOf(
                                    widthAt(p, lead.value) / coverWidth.toFloat(),
                                    heightAt(p, lead.value) / coverHeight.toFloat(),
                                ).coerceIn(0.5f, 3f)
                                val stretch = sculptedStickyStretch(p, lead.value)
                                val zoom = capsuleCoverDissolveZoom(capsulePhotoOpacity(p, blendStyle))
                                // Keep main's tactile album deformation, with a small
                                // uniform optical pull during its actual dissolve.
                                scaleX = fill * zoom * (1f + stretch * 0.20f)
                                scaleY = fill * zoom * (1f - stretch * 0.12f)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { artwork() }
            }
        }
    }
}

/** The video is always fitted, including every intermediate/reversed morph frame. */
/** In Immersion the full-bleed photo remains stationary. Give the incoming
 * movie a small uniform elastic expansion inside its exact aspect ratio.
 * Never enlarge it past the fitted viewport or bend its pixels. */
internal fun capsuleVideoElasticScale(body: Float, lead: Float, immersive: Boolean): Float {
    if (!immersive || !body.isFinite() || !lead.isFinite()) return 1f
    val p = body.coerceIn(0f, 1f)
    if (p == 0f || p == 1f) return 1f
    val envelope = sin((PI * p).toFloat()).coerceIn(0f, 1f)
    val separation = (lead - body).coerceIn(-0.4f, 0.4f)
    return 1f - envelope * envelope * (0.045f - 0.035f * separation)
}

internal fun capsuleVideoMorphFitScale(
    contourWidth: Float, contourHeight: Float, videoWidth: Int, videoHeight: Int,
): Float {
    if (!contourWidth.isFinite() || !contourHeight.isFinite() ||
        contourWidth <= 0f || contourHeight <= 0f || videoWidth <= 0 || videoHeight <= 0
    ) return 0f
    return minOf(contourWidth / videoWidth, contourHeight / videoHeight, 1f)
}

/** Give the fixed VIDEO child and the shared contour an identical pixel centre. */
internal fun capsuleVideoAlignedFrameDimension(cover: Int, video: Int, overscan: Int): Int {
    val frame = max(cover, video) + overscan * 2
    return frame + (frame - video) % 2
}

/** Fit the actual frame inside both screen limits, preserving portrait, square
 * and ultrawide ratios. Unknown/invalid metadata has a provisional 16:9 slot;
 * it is only shown once the normal first-frame gate allows VIDEO presentation. */
internal fun capsuleVideoWindowSize(maxWidth: Int, maxHeight: Int): IntSize =
    capsuleVideoTargetSize(maxWidth, maxHeight, Size(16f, 9f))

internal fun capsuleVideoTargetSize(maxWidth: Int, maxHeight: Int, source: Size?): IntSize {
    val widthLimit = maxWidth.coerceAtLeast(1)
    val heightLimit = maxHeight.coerceAtLeast(1)
    val ratio = source?.takeIf {
        it.width.isFinite() && it.height.isFinite() && it.width > 0f && it.height > 0f
    }?.let { it.width.toDouble() / it.height.toDouble() } ?: (16.0 / 9.0)
    val width = minOf(widthLimit.toDouble(), heightLimit.toDouble() * ratio)
    val height = width / ratio
    return IntSize(
        width.roundToInt().coerceIn(1, widthLimit),
        height.roundToInt().coerceIn(1, heightLimit),
    )
}

internal fun transitionDimension(cover: Int, video: Int, progress: Float): Int =
    (cover + (video - cover) * progress.coerceIn(-0.015f, 1.015f)).roundToInt().coerceAtLeast(1)

internal fun smoothVideoStep(progress: Float): Float {
    val p = if (progress.isFinite()) progress.coerceIn(0f, 1f).toDouble() else 0.0
    // Double precision avoids tiny endpoint overshoots when this drives layer alpha.
    return (p * p * p * (10.0 + p * (-15.0 + 6.0 * p))).toFloat().coerceIn(0f, 1f)
}

/**
 * A shared container transform: WIDTH and HEIGHT start and finish together.
 * The old independent stages created a two-step flatten-then-expand jump.
 */
internal fun sharedVideoMorphDimension(fromPx: Int, toPx: Int, progress: Float): Float =
    fromPx.toFloat() + (toPx - fromPx).toFloat() * capsuleVideoGeometryProgress(progress)

/** Physical time already comes from the body spring. Do not stop the geometry
 * a second time at both ends. Keep width, height and reverse motion in sync. */
internal fun capsuleVideoGeometryProgress(progress: Float): Float {
    val p = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f
    return (0.30f * p + 0.70f * smoothVideoStep(p)).coerceIn(0f, 1f)
}

/** Small optical pull on the outgoing photo only; never stretch the decoded video. */
internal fun capsuleCoverDissolveZoom(photoAlpha: Float): Float {
    val a = if (photoAlpha.isFinite()) photoAlpha.coerceIn(0f, 1f) else 1f
    return 1f + 0.024f * 4f * a * (1f - a)
}

/**
 * Two springs create a perceptible, BOUNDED trailing deformation. Sampling
 * only body progress and clipping it to 0..1 in the previous version erased
 * the settling motion altogether: the two springs were nearly indistinguishable.
 *
 * Inertia is strongest in the middle, but a tiny endpoint rebound remains
 * while the body overshoots 0/1. Everything is EXACT at rest.
 */
internal fun immersiveJellyStretch(body: Float, lead: Float): Float {
    val p = body.coerceIn(0f, 1f)
    val middle = sin((PI * p).toFloat()).coerceAtLeast(0f)
    val lag = (lead - body).coerceIn(-0.55f, 0.55f)
    val recoil = (body - p) * 0.36f
    return (lag * 0.16f * middle + recoil * 0.58f).coerceIn(-0.026f, 0.026f)
}

internal fun immersiveEdgeTension(body: Float, lead: Float): Float {
    val p = body.coerceIn(0f, 1f)
    val middle = sin((PI * p).toFloat()).coerceAtLeast(0f)
    return ((lead - body) * middle).coerceIn(-0.30f, 0.30f)
}

/** Corner deformation follows the physical progress from the first frame. */
internal fun capsuleMorphCornerRadius(startPx: Float, endPx: Float, progress: Float): Float =
    startPx + (endPx - startPx) * progress.coerceIn(0f, 1f)

/** Controlled adhesive pull for Light; at rest there is no distortion. */
internal fun sculptedStickyStretch(body: Float, lead: Float): Float {
    val p = body.coerceIn(0f, 1f)
    val middle = sin((PI * p).toFloat()).coerceAtLeast(0f)
    val pull = (lead - body) * 0.19f * middle + (body - p) * 0.10f
    // Smooth saturation, rather than a hard clamp that abruptly stops the
    // edge deformation when the leading spring reaches maximum separation.
    val limit = 0.024f
    return pull / kotlin.math.sqrt(1f + (pull / limit) * (pull / limit))
}

internal fun sculptedEdgeTension(body: Float, lead: Float): Float {
    val p = body.coerceIn(0f, 1f)
    return ((lead - body) * sin((PI * p).toFloat()).coerceAtLeast(0f))
        .coerceIn(-0.25f, 0.25f)
}

/**
 * One contour implementation for the filled clip AND the outline. The curved
 * edges have zero tension at rest, so they reduce exactly to rounded corners
 * whose control points are tangent to their adjacent straight lines.
 */
internal fun capsuleStickyContourPath(
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    cornerRadius: Float,
    pullPx: Float,
): Path = Path().apply {
    val right = left + width
    val bottom = top + height
    val radius = cornerRadius.coerceIn(0f, min(width, height) * 0.5f)
    val inner = (width - radius * 2f).coerceAtLeast(0f)
    val k = radius * 0.55228475f
    moveTo(left + radius, top)
    cubicTo(
        left + radius + inner * 0.30f, top - pullPx,
        left + radius + inner * 0.70f, top - pullPx,
        right - radius, top,
    )
    cubicTo(right - radius + k, top, right, top + radius - k, right, top + radius)
    lineTo(right, bottom - radius)
    cubicTo(right, bottom - radius + k, right - radius + k, bottom, right - radius, bottom)
    cubicTo(
        right - radius - inner * 0.30f, bottom - pullPx * 0.65f,
        right - radius - inner * 0.70f, bottom - pullPx * 0.65f,
        left + radius, bottom,
    )
    cubicTo(left + radius - k, bottom, left, bottom - radius + k, left, bottom - radius)
    lineTo(left, top + radius)
    cubicTo(left, top + radius - k, left + radius - k, top, left + radius, top)
    close()
}

/**
 * Dimensionless inertia of the VIDEO picture relative to the shared contour.
 * The largest possible translate is 3dp, with no non-uniform video stretching.
 * This stays zero before opening and after settling, including at 60 Hz.
 */
internal fun capsuleVideoContentLag(body: Float, lead: Float, immersive: Boolean): Float {
    val p = body.coerceIn(0f, 1f)
    val envelope = sin((PI * p).toFloat()).coerceAtLeast(0f)
    val gain = if (immersive) 3.2f else 2.2f
    return ((lead - body) * envelope * gain).coerceIn(-1f, 1f)
}

/**
 * Album photo becomes fully opaque before the window unfolds across most of
 * the screen on VIDEO -> AUDIO. The old .23..1.00 fade overlaid two unrelated
 * scenes for almost the entire morph, perceived as a broken transparent photo.
 * The shorter smooth fifth-order handover has zero derivative at both ends.
 */
internal fun capsuleCoverVideoHandover(body: Float, immersive: Boolean): Float {
    val start = if (immersive) 0.50f else 0.38f
    val length = if (immersive) 0.43f else 0.52f
    return smoothVideoStep((body - start) / length)
}

/** Dissolve stretch peaks mid-blend and returns to exact 16:9 at both ends. */
internal fun capsuleImmersionVideoDissolveStretch(photoAlpha: Float): Float {
    val p = photoAlpha.coerceIn(0f, 1f)
    return (0.047f * sin((PI * p).toFloat())).coerceIn(0f, 0.047f)
}

/**
 * Fade the VIDEO renderer itself at the END of the photo handover. The opaque
 * album matte already covers the whole outline; this second, short optical
 * release ensures that a retained native VIDEO view cannot shine through
 * its corners on devices that reorder video/compositing render nodes.
 */
internal fun capsuleVideoRenderAlpha(
    coverAlpha: Float,
    @Suppress("UNUSED_PARAMETER") style: CapsuleVideoBlendStyle,
): Float {
    // A fractional matte alpha is not an opaque backing. Fading the VIDEO
    // renderer at 0.99f cover opacity introduced transparent pixels in the
    // opening/closing frames (RGBA alpha 253/254 in Robolectric snapshots).
    // Preserve a fully opaque VIDEO under the dissolving album, then hide it
    // only when the front matte is solid: invisible handoff, no dark gaps.
    // The transition is otherwise entirely driven by the shared spring.
    return if (coverAlpha >= 1f) 0f else 1f
}
