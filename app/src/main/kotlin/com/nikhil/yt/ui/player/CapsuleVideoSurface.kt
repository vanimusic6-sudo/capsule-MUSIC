/* Capsule MUSIC — retained paused frame over Media3 TextureView output. GPL-3.0.
 * TextureView attachment follows AndroidX Media3 PlayerSurface (Apache-2.0,
 * Copyright 2025 The Android Open Source Project). */
@file:Suppress("UnsafeOptInUsageError")
package com.nikhil.yt.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.view.TextureView
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import timber.log.Timber
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.withFrameNanos
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import android.view.ViewTreeObserver
import androidx.media3.common.Player
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.media3.ui.compose.state.rememberPresentationState
import com.nikhil.yt.playback.MusicService
import com.nikhil.yt.playback.video.CapsuleVideoFrameRetention

internal enum class CapsuleVideoOutputPlacement { NONE, MINI, FULL }

/** Exactly one output lease, including reversals, pressed prewarm and dismissal. */
internal fun capsuleVideoOutputPlacement(
    visible: Boolean, collapsed: Boolean, expanding: Boolean, dismissed: Boolean,
    progress: Float = 1f,
): CapsuleVideoOutputPlacement = when {
    !visible || dismissed -> CapsuleVideoOutputPlacement.NONE
    !expanding && (collapsed || (progress.isFinite() && progress <= 0.40f)) -> CapsuleVideoOutputPlacement.MINI
    else -> CapsuleVideoOutputPlacement.FULL
}

/** Full and mini windows must not both attach to the same decoder. */
internal val LocalCapsuleVideoOutputEnabled = staticCompositionLocalOf { true }

// Owned above the two output leases, not by their independently mounted views.
internal data class CapsuleSharedVideoGeometry(val mediaId: String?, val size: Size)
internal val LocalCapsuleVideoGeometry = staticCompositionLocalOf<CapsuleSharedVideoGeometry?> { null }
internal val LocalCapsuleMiniVideoAspectCorrection = staticCompositionLocalOf<(() -> Float)?> { null }

/** The decoder may redraw a frame while paused after a new surface. Keep the user's still above it. */
@Composable
internal fun CapsuleVideoSurface(
    service: MusicService,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    keepScreenAwake: Boolean = true,
    displaySize: Size? = null,
    cropPreview: Boolean = false,
) {
    // Cold first VIDEO request: the companion does not exist when the surface
    // composable first enters composition. Subscribe BEFORE the early return,
    // otherwise creation of the companion does not cause this view to recompose.
    // Read State.value now, not a lazy delegated value after the null guard.
    // Otherwise Compose does not observe it during the first cold composition.
    val state = service.videoPlaybackState.collectAsState().value
    val player = service.videoRenderPlayer
    val retention = service.videoFrameRetention
    val ambientEnabled = LocalCapsuleVideoAmbientEnabled.current
    val ambientSink = LocalCapsuleVideoAmbientSink.current
    if (player == null || retention == null) {
        Box(modifier.background(Color.Black))
        return
    }
    val still by retention.frame.collectAsState()
    val handoff by retention.handoff.collectAsState()
    val outputActive = active && LocalCapsuleVideoOutputEnabled.current
    val presentation = rememberPresentationState(player, keepContentOnReset = state.presentingVideo)
    val geometry = LocalCapsuleVideoGeometry.current
    // An exiting still is only valid for the current AUDIO item. The stopped
    // video player may no longer have a media item during the reverse animation.
    val expectedMediaId = geometry?.mediaId ?: state.mediaId ?: player.currentMediaItem?.mediaId
    val frame = still?.takeIf { it.mediaId == expectedMediaId &&
        (it.exiting || !player.playWhenReady) }
    val handoffBitmap = handoff?.takeIf {
        it.mediaId == expectedMediaId
    }?.bitmap
    val visibleBitmap = frame?.bitmap ?: handoffBitmap
    val holdFrame = frame != null || !outputActive || handoff?.presented != true
    val handoffOpacity by animateFloatAsState(
        targetValue = if (holdFrame) 1f else 0f,
        animationSpec = tween(if (holdFrame) 0 else 180),
        label = "videoFrameDissolve",
    )
    // Decoder dimensions can arrive after the first frame. A provisional 16:9
    // slot must never become a permanent lock for square/portrait clips.
    // FULL receives the contour's exact geometry, including its retained size
    // on closing. MINI independently resolves the same track's decoder size.
    val viewportSize = displaySize ?: rememberCapsuleVideoDisplaySize(
        service, expectedMediaId,
    )
    // FULL already owns a fitted integral rectangle. Measure the native child
    // exactly once in that rectangle, never crop or fit it a second time.
    // MINI crops only the shared presentation layer, not the TextureView
    // buffer. Retained pause/handoff bitmaps still contain the whole picture
    // and can be shown without a baked-in crop when FULL opens.
    val showMatte = visibleBitmap != null || (outputActive && (keepScreenAwake || state.firstFrameReady))
    Box(modifier.clipToBounds().background(if (showMatte) Color.Black else Color.Transparent)) {
      CapsuleVideoViewport(viewportSize, exactBounds = displaySize != null,
          cropPreview = cropPreview && displaySize == null) {
        if (outputActive) {
            val revision = service.videoSurfaceRevision.collectAsState().value
            key(revision) {
                CapsuleVideoTextureOutput(
                    service, player, retention, presentation.coverSurface, state.firstFrameReady,
                    ambientEnabled = ambientEnabled, audioMediaId = state.mediaId, ambientSink = ambientSink,
                    keepScreenAwake = keepScreenAwake,
                )
            }
        }
        if (visibleBitmap != null) {
            Image(
                bitmap = remember(visibleBitmap) { visibleBitmap.asImageBitmap() },
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (holdFrame) 1f else handoffOpacity },
                contentScale = ContentScale.Fit,
            )
        }
      }
    }
}

/** The contour and both TextureView leases use the same track-scoped display
 * dimensions. A retained bitmap is never allowed to determine the native ratio.
 * Keep the last real dimensions through a decoder reset or closing dissolve. */
@Composable
internal fun rememberCapsuleVideoDisplaySize(service: MusicService, mediaId: String?): Size {
    val shared = LocalCapsuleVideoGeometry.current
    if (shared != null && mediaId != null && shared.mediaId == mediaId) return shared.size
    val state = service.videoPlaybackState.collectAsState().value
    val player = service.videoRenderPlayer
    val matching = mediaId != null && state.mediaId == mediaId
    val streamSize = if (matching) state.width?.takeIf { it > 0 }?.let { width ->
        state.height?.takeIf { it > 0 }?.let { height -> Size(width.toFloat(), height.toFloat()) }
    } else null
    val decoderSize = if (player != null && matching && state.needsSurface) {
        val presentation = rememberPresentationState(player, keepContentOnReset = false)
        val coded = player.videoSize
        if (player.currentMediaItem?.mediaId == mediaId) {
            presentation.videoSizeDp ?: coded.takeIf { it.width > 0 && it.height > 0 }
                ?.let { Size(it.width * it.pixelWidthHeightRatio, it.height.toFloat()) }
        } else null
    } else null
    return rememberCapsuleVideoViewportSize(mediaId, decoderSize, streamSize, null)
}

/** Real dimensions replace provisional metadata immediately; resets retain only a known size. */
@Composable
internal fun rememberCapsuleVideoViewportSize(
    videoKey: String?, decoderSize: Size?, streamSize: Size?, retainedSize: Size?,
): Size {
    fun Size?.valid() = this?.takeIf { it.width.isFinite() && it.height.isFinite() && it.width > 0f && it.height > 0f }
    var lastDecoder by remember(videoKey) { mutableStateOf<Size?>(null) }
    var lastStream by remember(videoKey) { mutableStateOf<Size?>(null) }
    val decoded = decoderSize.valid()
    val reported = streamSize.valid()
    SideEffect {
        if (decoded != null && decoded != lastDecoder) lastDecoder = decoded
        if (reported != null && reported != lastStream) lastStream = reported
    }
    // Decoder geometry outranks manifest estimates even while the decoder
    // briefly resets its size during an output lease transfer. A view-sized
    // snapshot must never resize a known movie to the outgoing mini window.
    return decoded ?: lastDecoder ?: reported ?: lastStream ?: retainedSize.valid() ?: Size(16f, 9f)
}

/** Uniform center crop of the fitted native/still layer, never an independent
 * stretch of its axes. The underlying bitmap remains complete. */
internal fun capsuleVideoPreviewCropScale(viewport: IntSize, fitted: IntSize): Float {
    if (viewport.width <= 0 || viewport.height <= 0 ||
        fitted.width <= 0 || fitted.height <= 0
    ) return 1f
    return maxOf(1f, viewport.width.toFloat() / fitted.width,
        viewport.height.toFloat() / fitted.height)
}

@Composable
internal fun CapsuleVideoViewport(
    sourceSize: Size?,
    exactBounds: Boolean = false,
    cropPreview: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Single integer-pixel measurement for the entire native/still stack.
    // Do not combine a size modifier, an aspect modifier and a second image
    // crop: their independent rounding/overflow produces different frames.
    Layout(
        modifier = Modifier.fillMaxSize().clipToBounds(),
        content = { Box(Modifier.fillMaxSize()) { content() } },
    ) { measurables, constraints ->
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else constraints.minHeight
        val fitted = if (exactBounds || width == 0 || height == 0) IntSize(width, height)
            else capsuleVideoTargetSize(width, height, sourceSize)
        val frame = measurables.single().measure(Constraints.fixed(fitted.width, fitted.height))
        layout(width, height) {
            val x = (width - fitted.width) / 2
            val y = (height - fitted.height) / 2
            if (cropPreview && !exactBounds && width > 0 && height > 0) {
                val zoom = capsuleVideoPreviewCropScale(IntSize(width, height), fitted)
                // Half-pixel correction keeps odd-sized viewports centered;
                // cover both edges even with integer placement coordinates.
                frame.placeWithLayer(x, y) {
                    scaleX = zoom
                    scaleY = zoom
                    translationX = (width - fitted.width) * 0.5f - x
                    translationY = (height - fitted.height) * 0.5f - y
                }
            } else {
                frame.place(x, y)
            }
        }
    }
}

@Composable
private fun CapsuleVideoTextureOutput(
    service: MusicService,
    player: Player,
    retention: CapsuleVideoFrameRetention,
    coverSurface: Boolean,
    firstFrameReady: Boolean,
    ambientEnabled: Boolean,
    audioMediaId: String?,
    ambientSink: ((CapsuleVideoAmbientFrame) -> Unit)?,
    keepScreenAwake: Boolean,
) {
    val owner = remember(service, player) { Any() }
    var texture by remember { mutableStateOf<CapsuleFrameTextureView?>(null) }
    // Readiness belongs to this particular output lease, not the shared decoder.
    var nativeFrameReady by remember { mutableStateOf(false) }
    var bindingActive by remember { mutableStateOf(false) }
    var bindingEpoch by remember { mutableStateOf(0L) }
    var decoderFrameSignal by remember { mutableStateOf(0L) }
    val host = LocalView.current
    // Media3 listener pauses the capture coroutine outright, instead of
    // waking on a timer every four seconds while the video is paused/buffering.
    var videoActuallyPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    // Surface ownership is registered only after the real TextureView has a
    // SurfaceTexture. Previously this was called at composition time, before
    // AndroidView existed, so a cold decoder could be marked rendering-ready
    // without any actual output target.
    DisposableEffect(host, player, keepScreenAwake) {
        val wasKeepingScreenOn = host.keepScreenOn
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (keepScreenAwake) host.keepScreenOn = player.playWhenReady && player.currentMediaItem != null
                videoActuallyPlaying = player.isPlaying
            }
        }
        player.addListener(listener)
        videoActuallyPlaying = player.isPlaying
        if (keepScreenAwake) host.keepScreenOn = player.playWhenReady && player.currentMediaItem != null
        onDispose { player.removeListener(listener); if (keepScreenAwake) host.keepScreenOn = wasKeepingScreenOn }
    }
    AndroidView(
        // Allow the receiving texture to consume its buffer once the decoder
        // signals readiness. The retained still remains above it until a real
        // timestamp is observed; alpha=0 can suppress native texture traversal.
        modifier = Modifier.fillMaxSize().graphicsLayer {
            alpha = if (nativeFrameReady || firstFrameReady || decoderFrameSignal > 0L) 1f else 0f
        },
        factory = { CapsuleFrameTextureView(it, retention).also { view -> texture = view } },
        // Do not pool a TextureView across output leases: its native surface
        // and capture registration must belong to this composition only.
        onReset = null,
        update = { view -> if (texture !== view) texture = view },
        onRelease = {
            retention.retainHandoffFrame(it)
            retention.retainPausedFrame()
            player.clearVideoTextureView(it)
        },
    )
    val view = texture
    val ambientMemory = remember(view, audioMediaId) { CapsuleVideoAmbientCaptureMemory() }
    // Keep spatial and temporal diffusion across 700 ms captures and rebuffering.
    // Only one capture coroutine owns this filter at a time.
    val ambientSceneFilter = remember(view, audioMediaId) { CapsuleVideoLightFilter() }
    if (view != null) {
        DisposableEffect(view, player, retention) {
            view.captureFrame = {
                if (view.hasVideoFrame && view.isAvailable && view.width > 0 && view.height > 0) {
                    // Read once on pause/exit, never on a playback timer. Bound the one retained bitmap.
                    val scale = minOf(1f, 960f / view.width, 540f / view.height)
                    try { view.getBitmap((view.width * scale).toInt().coerceAtLeast(1),
                        (view.height * scale).toInt().coerceAtLeast(1)) } catch (_: RuntimeException) { null }
                } else null
            }
            val listener = object : Player.Listener {
                override fun onRenderedFirstFrame() {
                    if (!retention.isCaptureOwner(view)) return
                    decoderFrameSignal += 1L
                }
                override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                    view.hasVideoFrame = false
                }
            }
            player.addListener(listener)
            onDispose {
                retention.retainHandoffFrame(view)
                retention.retainPausedFrame()
                // Native binding owns capture registration until it clears the texture.
                player.removeListener(listener)
            }
        }
        // The codec's first-frame event can be lost when the Activity stops
        // or the native lease changes. Verify the real receiving texture too.
        // This is a bounded startup check, never a steady playback timer.
        LaunchedEffect(view, bindingActive, bindingEpoch, decoderFrameSignal, firstFrameReady, audioMediaId) {
            val mediaId = audioMediaId ?: return@LaunchedEffect
            if (!bindingActive || (!firstFrameReady && decoderFrameSignal == 0L)) return@LaunchedEffect
            if (nativeFrameReady && view.hasVideoFrame) return@LaunchedEffect
            repeat(30) {
                if (!retention.isCaptureOwner(view) || !view.isAttachedToWindow ||
                    player.currentMediaItem?.mediaId != mediaId) return@LaunchedEffect
                val timestamp = if (view.isAvailable && view.isShown)
                    runCatching { view.surfaceTexture?.timestamp ?: 0L }.getOrDefault(0L) else 0L
                if (timestamp != 0L) {
                    view.hasVideoFrame = true
                    nativeFrameReady = true
                    retention.onHandoffFramePresented(view)
                    retention.retainPausedFrame()
                    Timber.tag("CapsuleVideo").d("VIDEO native output frame confirmed")
                    return@LaunchedEffect
                }
                delay(50L)
            }
            if (retention.isCaptureOwner(view) && view.isAttachedToWindow && view.isShown &&
                player.currentMediaItem?.mediaId == mediaId) {
                service.requestVideoUiSurfaceRecovery(owner, mediaId)
            }
        }
        // Decoder frame callbacks drive capture; there is no wallpaper timer
        // and no replacement of Media3's SurfaceTextureListener.
        LaunchedEffect(view, player, ambientEnabled, videoActuallyPlaying,
            audioMediaId, firstFrameReady, ambientSink) {
            val sink = ambientSink ?: return@LaunchedEffect
            val trackId = audioMediaId?.takeIf(String::isNotBlank) ?: return@LaunchedEffect
            if (!ambientEnabled) return@LaunchedEffect
            val buffer = Bitmap.createBitmap(VIDEO_AMBIENT_SAMPLE_WIDTH,
                VIDEO_AMBIENT_SAMPLE_HEIGHT, Bitmap.Config.ARGB_8888)
            val frames = Channel<Long>(Channel.CONFLATED)
            val decoder = player as? ExoPlayer
            // Snapshot ownership for this effect. On pause the Compose state
            // already reads false while the cancelled effect runs its finally.
            val listeningForFrames = videoActuallyPlaying
            var unchangedAmbientSamples = 0
            val metadata = VideoFrameMetadataListener { _, releaseTimeNs, _, _ ->
                frames.trySend(releaseTimeNs)
            }
            val draws = ViewTreeObserver.OnDrawListener { frames.trySend(System.nanoTime()) }
            if (listeningForFrames) {
                if (decoder != null) decoder.setVideoFrameMetadataListener(metadata)
                else view.viewTreeObserver.addOnDrawListener(draws)
            }
            suspend fun capture(): Boolean {
                if (!view.isAvailable || !view.isShown || !view.hasVideoFrame ||
                    player.playbackState == Player.STATE_IDLE) return false
                // GPU readback stays on the view thread. Extraction is tiny and off-main.
                view.getBitmap(buffer)
                val sample = withContext(Dispatchers.Default) {
                    capsuleVideoAmbientFrameFromBitmap(buffer, trackId)?.let {
                        capsuleSceneLightVideoFrame(it, ambientSceneFilter, System.nanoTime())
                    }
                } ?: return false
                if (ambientMemory.shouldPublish(sample, compact = !keepScreenAwake)) {
                    unchangedAmbientSamples = 0
                    sink(sample)
                } else {
                    unchangedAmbientSamples = (unchangedAmbientSamples + 1).coerceAtMost(8)
                }
                return true
            }
            try {
                if (!listeningForFrames) {
                    val retained = retention.frame.value?.takeIf {
                        it.mediaId == player.currentMediaItem?.mediaId
                    }?.bitmap
                    if (retained != null && ambientMemory.previous == null) {
                        val reduced = Bitmap.createScaledBitmap(retained,
                            VIDEO_AMBIENT_SAMPLE_WIDTH, VIDEO_AMBIENT_SAMPLE_HEIGHT, true)
                        try {
                            withContext(Dispatchers.Default) {
                                capsuleVideoAmbientFrameFromBitmap(reduced, trackId)?.let {
                                    capsuleSceneLightVideoFrame(it, ambientSceneFilter, System.nanoTime())
                                }
                            }?.let { if (ambientMemory.shouldPublish(it, compact = !keepScreenAwake)) sink(it) }
                        } finally { if (reduced !== retained) reduced.recycle() }
                    }
                    if (ambientMemory.previous == null && firstFrameReady) {
                        for (attempt in 0 until 4) {
                            withFrameNanos { }
                            if (runCatching { capture() }.getOrDefault(false)) break
                            delay(120L)
                        }
                    }
                    return@LaunchedEffect
                }
                frames.trySend(System.nanoTime())
                var lastCaptureNs = 0L
                var failures = 0
                for (signal in frames) {
                    if (!isActive) break
                    val now = System.nanoTime()
                    if (now - lastCaptureNs <
                        capsuleVideoAmbientCaptureIntervalMs(unchangedAmbientSamples) * 1_000_000L
                    ) continue
                    // Metadata precedes presentation: wait for the next display frame
                    // before reading the already-rendered TextureView.
                    withFrameNanos { }
                    try {
                        if (capture()) {
                            lastCaptureNs = now
                            failures = 0
                        } else {
                            // A decoder/surface handoff is not a reason to
                            // read back on every video callback while unavailable.
                            lastCaptureNs = now
                        }
                    } catch (_: RuntimeException) {
                        if (++failures >= 3) break
                    }
                }
            } finally {
                if (listeningForFrames) {
                    if (decoder != null) decoder.clearVideoFrameMetadataListener(metadata)
                    else if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnDrawListener(draws)
                }
                frames.close()
                buffer.recycle()
            }
        }
        // Observe native attachment/pre-draw once, then sleep. Never poll the
        // surface every 32 ms, or replace Media3's SurfaceTextureListener.
        DisposableEffect(view, player, service, owner) {
            val binding = CapsuleVideoSurfaceBinding(
                view = view,
                isReady = { view.isAvailable && view.width > 0 && view.height > 0 },
                onAttached = {
                    // Register the logical output first; a frame callback from a
                    // fast cached decoder must never arrive before the session
                    // knows that this real TextureView is available.
                    view.hasVideoFrame = false
                    nativeFrameReady = false
                    decoderFrameSignal = 0L
                    bindingEpoch += 1L
                    bindingActive = true
                    retention.registerCapture(view) { view.captureFrame?.invoke() }
                    service.attachVideoSurface(owner)
                    player.setVideoTextureView(view)
                    Timber.tag("CapsuleVideo").i("VIDEO surface-bound available=true width=%d height=%d", view.width, view.height)
                },
                onDetached = {
                    bindingActive = false
                    nativeFrameReady = false
                    decoderFrameSignal = 0L
                    retention.retainHandoffFrame(view)
                    retention.retainPausedFrame()
                    retention.unregisterCapture(view)
                    service.detachVideoSurface(owner)
                    player.clearVideoTextureView(view)
                },
            )
            onDispose {
                retention.retainHandoffFrame(view)
                binding.dispose()
                retention.unregisterCapture(view)
                player.clearVideoTextureView(view)
                view.captureFrame = null
            }
        }
    }
    if (keepScreenAwake && coverSurface && !firstFrameReady && !nativeFrameReady) {
        Box(Modifier.fillMaxSize().background(Color.Black))
    }
}

private class CapsuleFrameTextureView(context: Context, private val retention: CapsuleVideoFrameRetention) : TextureView(context) {
    var hasVideoFrame = false
    var captureFrame: (() -> Bitmap?)? = null
    override fun onWindowVisibilityChanged(visibility: Int) {
        if (visibility != View.VISIBLE) {
            retention.retainHandoffFrame(this)
            retention.retainPausedFrame()
            hasVideoFrame = false
        }
        super.onWindowVisibilityChanged(visibility)
    }
    override fun onDetachedFromWindow() {
        retention.retainHandoffFrame(this)
        retention.retainPausedFrame()
        hasVideoFrame = false
        super.onDetachedFromWindow()
    }
}
