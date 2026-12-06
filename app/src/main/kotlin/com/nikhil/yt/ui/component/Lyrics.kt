/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



package com.nikhil.yt.ui.component
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.os.SystemClock
import android.os.Build
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nikhil.yt.ui.player.appIsOnScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.foundation.text.InlineTextContent
import kotlin.math.sin
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.activity.compose.BackHandler
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.view.WindowManager
import androidx.palette.graphics.Palette
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.nikhil.yt.LocalPlayerConnection
import com.nikhil.yt.R
import com.nikhil.yt.constants.CapsulePlayerDesign
import com.nikhil.yt.constants.CapsulePlayerDesignKey
import com.nikhil.yt.constants.DarkModeKey
import com.nikhil.yt.constants.LyricsClickKey
import com.nikhil.yt.constants.LyricsRomanizeJapaneseKey
import com.nikhil.yt.constants.LyricsRomanizeKoreanKey
import com.nikhil.yt.constants.LyricsRussianReadingKey
import com.nikhil.yt.constants.LyricsRussianTranslationKey
import com.nikhil.yt.constants.RetiredLyricsTranslationEngineKey
import com.nikhil.yt.constants.LyricsMlKitLocalKey
import com.nikhil.yt.utils.dataStore
import kotlinx.coroutines.flow.first
import com.nikhil.yt.constants.LyricsLanguageOrderKey
import com.nikhil.yt.lyrics.LyricLanguageOrder
import com.nikhil.yt.lyrics.primaryLyricAuxiliary
import com.nikhil.yt.lyrics.auxiliaryLyricDisplayEntry
import com.nikhil.yt.constants.LyricsScrollKey
import com.nikhil.yt.constants.LyricsSyncOffsetKey
import com.nikhil.yt.constants.LyricsTextPositionKey
import com.nikhil.yt.constants.LyricsAnimationStyle
import com.nikhil.yt.constants.LyricsAnimationStyleKey
import com.nikhil.yt.constants.ReleaseAppearanceDefaults
import com.nikhil.yt.constants.LyricsTextSizeKey
import com.nikhil.yt.constants.LyricsUsePlayerThemeKey
import com.nikhil.yt.constants.LyricsLineSpacingKey
import com.nikhil.yt.constants.PlayerBackgroundStyle
import com.nikhil.yt.constants.PlayerBackgroundStyleKey
import com.nikhil.yt.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import com.nikhil.yt.lyrics.LyricsEntry
import com.nikhil.yt.lyrics.withInstrumentalBreaks
import com.nikhil.yt.lyrics.LyricsUtils.isChinese
import com.nikhil.yt.lyrics.findInstrumentalAwareLineIndex as findCurrentLineIndex
import com.nikhil.yt.lyrics.InstrumentalNotePhase
import com.nikhil.yt.lyrics.instrumentalNotePhase
import androidx.media3.common.Player
import com.nikhil.yt.lyrics.LyricsUtils.isJapanese
import com.nikhil.yt.lyrics.LyricsUtils.isKorean
import com.nikhil.yt.lyrics.LyricsUtils.isTtml
import com.nikhil.yt.lyrics.LyricsUtils.parseLyrics
import com.nikhil.yt.lyrics.LyricsUtils.parseTtml
import com.nikhil.yt.ui.component.shimmer.ShimmerHost
import com.nikhil.yt.ui.component.shimmer.TextPlaceholder
import com.nikhil.yt.ui.menu.LyricsMenu
import com.nikhil.yt.ui.menu.clampOffset
import com.nikhil.yt.ui.screens.settings.DarkMode
import com.nikhil.yt.ui.screens.settings.LyricsPosition
import com.nikhil.yt.ui.utils.fadingEdge
import com.nikhil.yt.ui.utils.smoothFadingEdge
import com.nikhil.yt.utils.ComposeToImage
import com.nikhil.yt.utils.rememberEnumPreference
import com.nikhil.yt.utils.rememberPreference
import com.nikhil.yt.utils.reportRecoverableException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.pow
import kotlin.math.abs
import kotlin.math.exp
import com.nikhil.yt.ui.motion.CapsuleMotion
import com.nikhil.yt.ui.motion.CapsuleStandardEasing


/**
 * Style-specific measured scroll laws. The target is remeasured on every frame.
 * Each law returns a positive distance bounded by the actual remaining error.
 */
internal fun lyricStyleScrollDistance(
    style: LyricsAnimationStyle,
    error: Float,
    viewport: Float,
    dt: Float,
    elapsed: Float,
    velocity: Float,
): Float {
    if (!error.isFinite() || !viewport.isFinite() || viewport <= 0f ||
        !dt.isFinite() || dt <= 0f || !elapsed.isFinite() || !velocity.isFinite() || error <= 0f) return 0f
    val t = elapsed.coerceAtLeast(0f)
    val v = velocity.coerceAtLeast(0f)
    val speed = when (style) {
        LyricsAnimationStyle.APPLE -> {
            val desired = minOf(error * 8.5f, viewport * 1.85f)
            v + (desired - v) * (1f - exp(-12f * dt))
        }
        LyricsAnimationStyle.ARCHIVE_TUNE -> {
            val desired = minOf(error * 11f, viewport * 2.25f)
            v + (desired - v) * (1f - exp(-17f * dt))
        }
        LyricsAnimationStyle.BRACCATO -> {
            val desired = minOf(error * 13f, viewport * 2.65f)
            v + (desired - v) * (1f - exp(-24f * dt))
        }
        LyricsAnimationStyle.KARAOKE ->
            minOf(error * 9f, viewport * 1.7f) * (1f - exp(-12f * t))
        LyricsAnimationStyle.FADE ->
            minOf(error * 7.5f, viewport * 1.45f) * (1f - exp(-16f * t))
        LyricsAnimationStyle.GLOW -> {
            val desired = minOf(error * 8f, viewport * 1.65f)
            v + (desired - v) * (1f - exp(-10f * dt))
        }
        LyricsAnimationStyle.SLIDE ->
            minOf(error * 12f, kotlin.math.sqrt(error * viewport * 12f),
                viewport * 2.5f) * (1f - exp(-22f * t))
        LyricsAnimationStyle.NONE ->
            minOf(error * 12f, viewport * 2f) * (1f - exp(-20f * t))
        else -> minOf(error * 10f, viewport * 2f)
    }
    // Bound the residual velocity as we approach the anchor; a clamp to the
    // entire remaining distance alone would stop the elastic styles abruptly.
    return minOf(error, minOf(speed.coerceAtLeast(0f), error * 16f) * dt)
}

private val AppleMusicEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1.0f)
private val ReturnToSyncSettleEasing = CubicBezierEasing(0.22f, 0f, 0.16f, 1f)
private val ReturnFocusEasing = CubicBezierEasing(0.24f, 0f, 0.18f, 1f)
private val SmoothDecelerateEasing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)

// Row alpha handles the line-to-line focus. Word fill must never reset its resting brightness.
private const val AppleWordBaseAlpha = 0.62f
private const val FadeWordBaseAlpha = 0.65f
private const val GlowWordBaseAlpha = 0.58f
private const val SlideWordBaseAlpha = 0.62f
private const val KaraokeWordBaseAlpha = 0.70f
private const val RomanizedWordBaseAlpha = 0.50f

private fun lyricFillAlpha(baseAlpha: Float, progress: Float, filledAlpha: Float = 1f): Float =
    baseAlpha + (filledAlpha - baseAlpha) * progress.coerceIn(0f, 1f)

private fun isRtlText(text: String): Boolean {
    for (ch in text) {
        when (Character.getDirectionality(ch)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE -> return true

            Character.DIRECTIONALITY_LEFT_TO_RIGHT,
            Character.DIRECTIONALITY_LEFT_TO_RIGHT_EMBEDDING,
            Character.DIRECTIONALITY_LEFT_TO_RIGHT_OVERRIDE -> return false
        }
    }
    return false
}

private fun rtlAwareHorizontalGradient(
    isRtl: Boolean,
    vararg colorStops: Pair<Float, Color>
): Brush {
    val stops =
        if (isRtl) {
            colorStops
                .map { (f, c) -> (1f - f).coerceIn(0f, 1f) to c }
                .sortedBy { it.first }
        } else {
            colorStops.toList()
        }
    return Brush.horizontalGradient(*stops.toTypedArray())
}


/**
 * Renders a single word with karaoke fill animation.
 * Optimized to perform animation in the draw phase to avoid recomposition.
 */
@Composable
private fun KaraokeWord(
    text: String,
    startTime: Long,
    endTime: Long,
    currentTimeProvider: () -> Long,
    isRtl: Boolean,
    fontSize: TextUnit,
    textColor: Color,
    inactiveAlpha: Float,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    isBackground: Boolean = false,
    nudgeEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val duration = endTime - startTime
    // Future/completed words no longer invalidate their render layers on every lyric tick.
    // Include both tails so the soft mask (200ms) and nudge (370ms) finish exactly as before.
    val sampledTime = remember(currentTimeProvider, startTime, endTime) {
        derivedStateOf(structuralEqualityPolicy()) {
            currentTimeProvider().coerceIn(
                minOf(startTime, endTime) - 1L,
                maxOf(endTime + 200L, startTime + 370L),
            )
        }
    }
    val isDone = remember(sampledTime, endTime) {
        derivedStateOf(structuralEqualityPolicy()) { sampledTime.value >= endTime }
    }
    val glowPadding = 10.dp // Reduced to 10dp for tighter spacing

    Box(
        modifier = modifier
            .layout { measurable, constraints ->
                val glowPaddingPx = glowPadding.roundToPx()
                val looseConstraints = constraints.copy(
                    minWidth = 0,
                    maxWidth = Constraints.Infinity,
                    minHeight = 0,
                    maxHeight = Constraints.Infinity
                )
                val placeable = measurable.measure(looseConstraints)
                
                val coreWidth = (placeable.width - glowPaddingPx * 2).coerceAtLeast(0)
                val coreHeight = (placeable.height - glowPaddingPx * 2).coerceAtLeast(0)
                
                layout(coreWidth, coreHeight) {
                    placeable.place(-glowPaddingPx, -glowPaddingPx)
                }
            }
            .graphicsLayer {
                clip = false
                val currentTime = sampledTime.value
                
                // Nudge parameters
                val maxShift = 5f
                val attackDuration = 120L
                val decayDuration = 250L
                val totalImpulseTime = attackDuration + decayDuration
                
                val shift = if (nudgeEnabled && currentTime >= startTime && currentTime < startTime + totalImpulseTime) {
                    val timeSinceStart = currentTime - startTime
                    if (timeSinceStart < attackDuration) {
                        // Attack: 0 -> max
                        val progress = timeSinceStart.toFloat() / attackDuration.toFloat()
                        androidx.compose.ui.util.lerp(0f, maxShift, progress)
                    } else {
                        // Decay: max -> 0
                        val decayProgress = (timeSinceStart - attackDuration).toFloat() / decayDuration.toFloat()
                        androidx.compose.ui.util.lerp(maxShift, 0f, decayProgress)
                    }
                } else {
                    0f
                }
                
                translationX = if (isRtl) -shift else shift
            }
    ) {
        // 1. Inactive (unfilled) layer
        val effectiveFontSize = if (isBackground) fontSize * 0.7f else fontSize
        val effectiveAlpha = if (isBackground) 0.6f else 1f
        
        Text(
            text = text,
            fontSize = effectiveFontSize,
            color = textColor.copy(alpha = inactiveAlpha * effectiveAlpha),
            fontWeight = fontWeight,
            modifier = Modifier.padding(glowPadding)
        )

        // 2. Completed (filled) layer
        Text(
            text = text,
            fontSize = effectiveFontSize,
            color = textColor.copy(alpha = effectiveAlpha),
            fontWeight = fontWeight,
            modifier = Modifier
                .padding(glowPadding)
                .drawWithContent {
                    if (isDone.value) {
                        drawContent()
                    }
                }
        )

        // 3. Active (filling) layer - SOFT MASK (no glow)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val currentTime = sampledTime.value
                    val fadeDuration = 200L
                    // Allocate the soft-mask buffer only during the actual fill/fade.
                    // Future words and finished tails contain no overlay to composite.
                    compositingStrategy =
                        if (currentTime >= minOf(startTime, endTime) && currentTime < endTime + fadeDuration) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                    if (currentTime < minOf(startTime, endTime)) {
                        alpha = 0f
                    } else if (currentTime >= endTime) {
                        val timeSinceEnd = currentTime - endTime
                        val fadeProgress = (timeSinceEnd.toFloat() / fadeDuration.toFloat()).coerceIn(0f, 1f)
                        alpha = 1f - fadeProgress
                    } else {
                        alpha = 1f
                    }
                }
                .drawWithContent {
                    val currentTime = sampledTime.value
                    val progress = if (duration > 0) {
                        val elapsed = currentTime - startTime
                        (elapsed.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    } else if (currentTime >= endTime) {
                        1f
                    } else {
                        0f
                    }

                    val fadeDuration = 200L
                    val isFading = currentTime >= endTime && currentTime < (endTime + fadeDuration)
                    
                    if ((progress > 0f && progress < 1f) || isFading) {
                        drawContent()
                        
                        val fadeWidth = 20f 
                        val totalWidth = size.width
                        val paddingPx = glowPadding.toPx()
                        
                        // Calculated relative to the padded box
                        val textWidth = totalWidth - (paddingPx * 2)
                        
                        // Fill width based on text width
                        val fillWidth = textWidth * progress
                        
                        val endFraction = (paddingPx + fillWidth + fadeWidth) / totalWidth
                        val solidFraction = (paddingPx + fillWidth) / totalWidth

                        val softFillBrush =
                            if (!isRtl) {
                                Brush.horizontalGradient(
                                    0f to Color.Black,
                                    solidFraction.coerceAtLeast(0f) to Color.Black,
                                    endFraction.coerceAtMost(1f) to Color.Transparent
                                )
                            } else {
                                val solidStartX = (paddingPx + (textWidth - fillWidth)).coerceIn(0f, totalWidth)
                                val fadeStartX = (solidStartX - fadeWidth).coerceIn(0f, totalWidth)
                                val fadeStartFraction = (fadeStartX / totalWidth).coerceIn(0f, 1f)
                                val solidStartFraction = (solidStartX / totalWidth).coerceIn(0f, 1f)
                                Brush.horizontalGradient(
                                    0f to Color.Transparent,
                                    fadeStartFraction to Color.Transparent,
                                    solidStartFraction to Color.Black,
                                    1f to Color.Black
                                )
                            }
                        
                        drawRect(
                            brush = softFillBrush,
                            blendMode = BlendMode.DstIn
                        )
                    }
                }
                .padding(glowPadding)
        ) {
             Text(
                text = text,
                fontSize = effectiveFontSize,
                color = textColor.copy(alpha = effectiveAlpha),
                fontWeight = fontWeight
                // Removed shadow effect to match player's clean style
             )
        }
    }
}


@Composable
internal fun ArchiveTuneWord(
    text: String,
    startTime: Long,
    endTime: Long,
    playbackPosition: State<Long>,
    isRtl: Boolean,
    fontSize: TextUnit,
    textColor: Color,
    isBackground: Boolean,
    lineFocus: State<Float>,
    motionEnabled: Boolean,
    activeLine: Boolean = true,
    releaseCompleted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val effectiveFontSize = if (isBackground) fontSize * 0.82f else fontSize
    val duration = (endTime - startTime).coerceAtLeast(1L)
    // Future words don't observe the position. Completed words clamp to 1;
    // only the word being sung invalidates its paint on each audio-clock tick.
    val progressState = remember(playbackPosition, startTime, duration, activeLine, releaseCompleted) {
        derivedStateOf(structuralEqualityPolicy()) {
            if (!activeLine && !releaseCompleted) 0f
            else ((playbackPosition.value - startTime).toFloat() / duration).coerceIn(0f, 1f)
        }
    }
    val paintMode = remember(progressState) {
        derivedStateOf(structuralEqualityPolicy()) {
            when {
                progressState.value <= 0f -> 0
                progressState.value >= 1f -> 2
                else -> 1
            }
        }
    }.value
    val restingAlpha = if (isBackground) 0.65f else 0.82f
    val completedAlpha = if (isBackground) 0.88f else 1f
    val fontWeight = FontWeight.Bold

    Box(modifier.graphicsLayer {
        val progress = progressState.value
        val wave = sin(progress * Math.PI).toFloat().coerceIn(0f, 1f)
        val safeLineFocus = if (motionEnabled) lineFocus.value.coerceIn(0f, 1f) else 0f
        val scale = (0.96f + 0.04f * wave * safeLineFocus).coerceIn(0.96f, 1f)
        scaleX = scale
        scaleY = scale
        translationY = -2.dp.toPx() * wave * safeLineFocus
        clip = false
    }) {
        Text(
            text = text,
            fontSize = effectiveFontSize,
            color = textColor.copy(alpha = if (paintMode == 2) completedAlpha else restingAlpha),
            fontWeight = fontWeight,
        )
        if (paintMode == 1) {
            // Both the mask and final single-layer glyph converge to the same color.
            // No frame-time gradient/shadow allocation or per-word Animatable.
            Text(
                text = text,
                fontSize = effectiveFontSize,
                color = textColor,
                fontWeight = fontWeight,
                modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
                    alpha = ((completedAlpha - restingAlpha) / (1f - restingAlpha)).coerceIn(0f, 1f)
                    compositingStrategy = CompositingStrategy.Offscreen
                }.drawWithCache {
                    val edge = (size.width * 0.16f).coerceIn(1f, 10.dp.toPx().coerceAtLeast(1f))
                    val mask = Brush.horizontalGradient(
                        colors = if (isRtl) listOf(Color.Transparent, Color.Black)
                            else listOf(Color.Black, Color.Transparent),
                        startX = -edge, endX = edge,
                    )
                    onDrawWithContent {
                        drawContent()
                        val progress = progressState.value
                        val sweep = (size.width + 2f * edge) * progress - edge
                        val shift = if (isRtl) size.width - sweep else sweep
                        translate(left = shift) {
                            drawRect(brush = mask, topLeft = Offset(-shift, 0f),
                                size = size, blendMode = BlendMode.DstIn)
                        }
                    }
                },
            )
        }
    }
}


@RequiresApi(Build.VERSION_CODES.M)
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@SuppressLint("UnusedBoxWithConstraintsScope", "StringFormatInvalid")
@Composable
fun Lyrics(
    sliderPositionProvider: () -> Long?,
    isVisible: Boolean = true,
    modifier: Modifier = Modifier,
    onLineSeek: (Long) -> Unit = {},
    // Compact lyrics below the player show synced lines but never accept
    // their own drag, seek or selection. Parent Now Playing keeps scrolling.
    allowUserInteraction: Boolean = true,
    inkColor: Color? = null,
    onContentReady: () -> Unit = {},
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current

    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()

    LyricsScreenAwake(isPlaying = isPlaying, visible = isVisible, onScreen = appIsOnScreen())

    val landscapeOffset =
        configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val lyricsTextPosition by rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.LEFT)
    val lyricsAnimationStyle by rememberEnumPreference(LyricsAnimationStyleKey, ReleaseAppearanceDefaults.lyricsAnimation)
    val lyricsTextSize by rememberPreference(LyricsTextSizeKey, 26f)
    val lyricsLineSpacing by rememberPreference(LyricsLineSpacingKey, 1.3f)
    val lyricsFontFamily = remember { FontFamily(Font(R.font.sfprodisplaybold)) }

    val verticalLineSpacing = with(LocalDensity.current) {
        (lyricsTextSize.sp * (lyricsLineSpacing - 1f)).toDp().coerceAtLeast(0.dp)
    }
    val changeLyrics by rememberPreference(LyricsClickKey, true)
    val scrollLyrics by rememberPreference(LyricsScrollKey, true)
    val romanizeJapaneseLyrics by rememberPreference(LyricsRomanizeJapaneseKey, true)
    val romanizeKoreanLyrics by rememberPreference(LyricsRomanizeKoreanKey, true)
    val russianReading by rememberPreference(LyricsRussianReadingKey, java.util.Locale.getDefault().language == "ru")
    val translationEnabled by rememberPreference(LyricsRussianTranslationKey, false)
    val retiredTranslationEngine by rememberPreference(RetiredLyricsTranslationEngineKey, "GOOGLE")
    val mlKitLocal by rememberPreference(LyricsMlKitLocalKey, false)
    val mlKitModelRevision by com.nikhil.yt.lyrics.MlKitLyricsBridge.modelRevision.collectAsState()
    val russianTranslation = translationEnabled && retiredTranslationEngine.equals("GOOGLE", ignoreCase = true)
    val languageOrder by rememberEnumPreference(LyricsLanguageOrderKey, LyricLanguageOrder.ORIGINAL)
    val scope = rememberCoroutineScope()

    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val lyricsEntity by playerConnection.currentLyrics.collectAsStateWithLifecycle(initialValue = null)
    // The flow may still hold the previous track for one composition.
    val lyrics = remember(lyricsEntity, mediaMetadata?.id) {
        lyricsEntity?.takeIf { it.id == mediaMetadata?.id }?.lyrics?.trim()
    }

    val playerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = ReleaseAppearanceDefaults.playerBackground
    )
    val playerDesign by rememberEnumPreference(
        key = CapsulePlayerDesignKey,
        defaultValue = ReleaseAppearanceDefaults.playerDesign,
    )
    val lyricsUsePlayerTheme by rememberPreference(
        LyricsUsePlayerThemeKey,
        defaultValue = ReleaseAppearanceDefaults.usePlayerThemeInLyrics,
    )

    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
    val isSystemInDarkTheme = isSystemInDarkTheme()
    val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
        if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
    }

    // Avoid mistaking a plain YouTube caption beginning with "[music]" for LRC.
    val hasTimedLrc = remember(lyrics) {
        lyrics?.let {
            Regex("""(?m)^\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]""")
                .containsMatchIn(it)
        } ?: false
    }
    val lines = remember(lyrics, hasTimedLrc, mediaMetadata?.id, mediaMetadata?.duration, mlKitLocal, if (mlKitLocal) mlKitModelRevision else 0L) {
        when {
            lyrics == null || lyrics == LYRICS_NOT_FOUND -> emptyList()
            hasTimedLrc || isTtml(lyrics) -> {
                val parsed = if (hasTimedLrc) parseLyrics(lyrics) else parseTtml(lyrics, mediaMetadata?.duration)
                listOf(LyricsEntry.HEAD_LYRICS_ENTRY) + withInstrumentalBreaks(
                    parsed, songDurationMs = (mediaMetadata?.duration?.toLong() ?: 0L) * 1000L,
                )
            }
            else -> lyrics.lines().mapIndexed { index, line ->
                // Untimed YouTube subtitles may contain only a music cue.
                val note = com.nikhil.yt.lyrics.isInstrumentalCue(line)
                LyricsEntry(index * 100L, if (note) "" else line, isInstrumental = note)
            }
        }
    }
    val isSynced = remember(lyrics, hasTimedLrc) {
        !lyrics.isNullOrEmpty() && (hasTimedLrc || isTtml(lyrics))
    }
    val hasDisplayableLyrics = remember(lyrics, lines) {
        !lyrics.isNullOrBlank() && lyrics != LYRICS_NOT_FOUND &&
            lines.any { it.text.isNotBlank() || it.isInstrumental }
    }

    val lyricsUsesDarkSurface =
        lyricsUsePlayerTheme &&
            (
                playerDesign == CapsulePlayerDesign.IMMERSIVE ||
                    playerBackground != PlayerBackgroundStyle.DEFAULT
            )
    val lyricsBaseColor =
        inkColor ?: if (useDarkTheme || lyricsUsesDarkSurface) Color.White else Color.Black
    // Cached sub-pixel blur levels; no RenderEffect creation during a scroll.
    val lyricSoftBlur = remember(density) {
        if (Build.VERSION.SDK_INT >= 31) with(density) {
            (1..14).map { step ->
                val radius = (step * 0.20f).dp.toPx()
                BlurEffect(radius, radius, TileMode.Clamp)
            }
        } else emptyList()
    }
    val lyricsGlowColor = lyricsBaseColor
    val textColor = lyricsBaseColor

    /*
     * The user's own correction, plus any validated per-recording intro correction.
     *
     * A lyrics file that is uniformly early or late is the common defect and the only one a single
     * number can fix, so this is a shift rather than a rate: positive shows lines sooner, negative
     * later. Clamped on read as well as on write, because a value can also arrive from a restored
     * backup or an older build.
     */
    val syncOffsetMs by rememberPreference(LyricsSyncOffsetKey, defaultValue = 0)
    val intro by playerConnection.service.audioLyricsIntro.collectAsStateWithLifecycle()
    val automaticDelayMs = remember(intro, lines, isSynced, mediaMetadata?.id) {
        if (!isSynced || intro?.mediaId != mediaMetadata?.id) 0L
        else {
            val sung = lines.filter { !it.isInstrumental && it.text.isNotBlank() }
            com.nikhil.yt.playback.lyricsIntroDelayMs(
                intro, sung.minOfOrNull { it.time } ?: -1L, sung.maxOfOrNull { it.time } ?: -1L,
            )
        }
    }
    // No universal 300ms advance. Manual correction remains additive, and
    // a validated studio/clip mismatch affects only this specific track.
    val userOffsetMs = clampOffset(syncOffsetMs).toLong() - automaticDelayMs
    val wordSyncLeadMs = userOffsetMs
    val lineSyncLeadMs = userOffsetMs

    var currentLineIndex by remember(mediaMetadata?.id, lyrics) {
        mutableIntStateOf(if (isSynced) findCurrentLineIndex(lines, playerConnection.player.currentPosition,
            leadMs = lineSyncLeadMs, instrumentalLeadMs = userOffsetMs) else -1)
    }
    var deferredCurrentLineIndex by rememberSaveable {
        mutableIntStateOf(0)
    }

    // Media3 1.11's dynamic scheduler publishes a coarse position even when
    // queried at display cadence. ArchiveTune's clock bridges those samples.
    val playbackClock = remember(playerConnection.player, mediaMetadata?.id) { LyricsPlaybackClock() }
    val clockDiagnostics = remember(mediaMetadata?.id) { LyricsClockDiagnostics() }
    val playbackPositionState = remember { mutableLongStateOf(0L) }
    var currentPlaybackPosition by playbackPositionState
    var pausedSeekLineIndex by remember(mediaMetadata?.id, lyrics) {
        mutableIntStateOf(-1)
    }
    val hasPausedSeekPreview = !isPlaying && pausedSeekLineIndex in lines.indices

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            // The selected line joins the normal focus/word animation only when playback resumes.
            pausedSeekLineIndex = -1
        }
    }

    var previousLineIndex by rememberSaveable {
        mutableIntStateOf(0)
    }

    var lastPreviewTime by rememberSaveable {
        mutableLongStateOf(0L)
    }
    var isSeeking by remember {
        mutableStateOf(false)
    }

    var initialScrollDone by remember(mediaMetadata?.id) {
        mutableStateOf(false)
    }

    var shouldScrollToFirstLine by rememberSaveable {
        mutableStateOf(true)
    }

    var isAppMinimized by rememberSaveable {
        mutableStateOf(false)
    }

    val needsReading = remember(lines, russianReading) {
        russianReading && lines.any {
            when (com.nikhil.yt.lyrics.readingScript(it.text)) {
                com.nikhil.yt.lyrics.ReadingScript.JAPANESE,
                com.nikhil.yt.lyrics.ReadingScript.KOREAN,
                com.nikhil.yt.lyrics.ReadingScript.MANDARIN -> true
                else -> false
            }
        }
    }
    var readingPrepared by remember(lines, russianReading) { mutableStateOf(!needsReading) }
    LaunchedEffect(lines, russianReading, romanizeJapaneseLyrics, romanizeKoreanLyrics, isVisible, isAppMinimized) {
        if (isVisible && !isAppMinimized) {
            if (russianReading) {
                if (!readingPrepared) {
                    kotlinx.coroutines.withTimeoutOrNull(3_000L) {
                        com.nikhil.yt.lyrics.prepareRussianReadings(lines)
                    }
                    readingPrepared = true
                }
            } else {
                com.nikhil.yt.lyrics.prepareLyricsRomanization(lines, romanizeJapaneseLyrics, romanizeKoreanLyrics)
            }
        }
    }
    val needsTranslation = remember(lines, russianTranslation) {
        russianTranslation && lines.any { com.nikhil.yt.lyrics.needsRussianTranslation(it) }
    }
    var translationPrepared by remember(lines, russianTranslation) {
        mutableStateOf(!needsTranslation || lines.all {
            !com.nikhil.yt.lyrics.needsRussianTranslation(it) || it.russianTranslationFlow.value != null
        })
    }
    val languagePreparationPending = (needsTranslation && !translationPrepared) ||
        (needsReading && !readingPrepared)
    LaunchedEffect(lines, russianTranslation, mlKitLocal, isVisible, isAppMinimized, allowUserInteraction) {
        if (needsTranslation && !translationPrepared && isVisible && !isAppMinimized) {
            // Read one coherent preference snapshot before any lyric leaves the device.
            val consent = try {
                val prefs = context.dataStore.data.first()
                prefs[LyricsRussianTranslationKey] == true &&
                    (prefs[RetiredLyricsTranslationEngineKey] ?: "GOOGLE").equals("GOOGLE", ignoreCase = true) &&
                    (prefs[LyricsMlKitLocalKey] == true) == mlKitLocal
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (!consent) {
                translationPrepared = true
                return@LaunchedEffect
            }
            val preferredLineMs = lines.getOrNull(currentLineIndex)?.time
            val status = if (mlKitLocal) {
                com.nikhil.yt.lyrics.MlKitLyricsBridge.prepare(context.applicationContext, lines, preferredLineMs)
            } else com.nikhil.yt.lyrics.prepareRussianTranslationForDisplay(lines, preferredLineMs)
            translationPrepared = true
            // Compact and full hosts share results; only the interactive host
            // announces failure. Never show a toast from a passive card.
            if (allowUserInteraction && (status == null ||
                status == com.nikhil.yt.lyrics.RussianTranslationStatus.UNAVAILABLE ||
                status == com.nikhil.yt.lyrics.RussianTranslationStatus.PARTIAL)) {
                val hasPartial = lines.any { it.russianTranslationFlow.value != null }
                android.widget.Toast.makeText(context,
                    if (hasPartial) R.string.lyrics_russian_translation_partial
                    else if (mlKitLocal) R.string.lyrics_mlkit_unavailable
                    else R.string.lyrics_russian_translation_unavailable,
                    android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    // Keep cached opens free of a one-frame spinner flash.
    var showLanguageLoader by remember(lines, russianTranslation, russianReading) { mutableStateOf(false) }
    LaunchedEffect(languagePreparationPending, isVisible) {
        showLanguageLoader = false
        if (languagePreparationPending && isVisible) {
            delay(180L)
            showLanguageLoader = true
        }
    }

    LyricsFrameDiagnostics(
        enabled = isVisible && !isAppMinimized && isPlaying && isSynced && !languagePreparationPending,
        style = lyricsAnimationStyle.name,
    )

    var showProgressDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var shareDialogData by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    var showColorPickerDialog by remember { mutableStateOf(false) }
    var selectedGlassStyle by remember { mutableStateOf(LyricsGlassStyle.FrostedDark) }
    var paletteGlassStyle by remember { mutableStateOf<LyricsGlassStyle?>(null) }

    var isSelectionModeActive by rememberSaveable { mutableStateOf(false) }
    val selectedIndices = remember { mutableStateListOf<Int>() }
    var showMaxSelectionToast by remember { mutableStateOf(false) }

    // Start near the live lyric on the very first layout, not at row zero.
    // The exact centre correction below is performed before the list draws.
    val lazyListState = rememberLazyListState(
        initialFirstVisibleItemIndex = currentLineIndex.coerceAtLeast(0),
    )
    val seekHandoffAlpha = remember { mutableStateOf(1f) }
    val anchoredInkAlpha = animateFloatAsState(
        targetValue = if (!languagePreparationPending && (!isSynced || currentLineIndex !in lines.indices || initialScrollDone)) 1f else 0f,
        animationSpec = tween(260, easing = CubicBezierEasing(0.22f, 0f, 0.25f, 1f)),
        label = "lyricsAnchoredInk",
    )
    val latestContentReady = androidx.compose.runtime.rememberUpdatedState(onContentReady)
    // Center the prepared document before revealing its ink. Keep the player
    // controls available while the bounded translation request is pending.
    LaunchedEffect(isVisible, lyrics, isSynced, initialScrollDone, currentLineIndex in lines.indices, mediaMetadata?.id, languagePreparationPending) {
        if (isVisible && !languagePreparationPending && (!isSynced || lines.isEmpty() || currentLineIndex !in lines.indices || initialScrollDone)) {
            withFrameNanos { }
            latestContentReady.value()
        }
    }

    BackHandler(enabled = isSelectionModeActive) {
        isSelectionModeActive = false
        selectedIndices.clear()
    }

    val maxSelectionLimit = 5

    LaunchedEffect(showMaxSelectionToast) {
        if (showMaxSelectionToast) {
            Toast.makeText(
                context,
                resources.getString(R.string.max_selection_limit, maxSelectionLimit),
                Toast.LENGTH_SHORT
            ).show()
            showMaxSelectionToast = false
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                // Never preserve a half-finished list offset across background/foreground. The old
                // Velune logic only reset when the current line happened to be visible, which is
                // exactly how an accidental off-centre anchor survived a minimize cycle.
                initialScrollDone = false
                isAppMinimized = true
            } else if (event == Lifecycle.Event.ON_START) {
                isAppMinimized = false
                initialScrollDone = false
                lastPreviewTime = 0L
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(lines) {
        isSelectionModeActive = false
        selectedIndices.clear()
    }

    var isManualScrolling by rememberSaveable {
        mutableStateOf(false)
    }
    var isReturningToSync by remember {
        mutableStateOf(false)
    }
    LaunchedEffect(mediaMetadata?.id, isSynced, hasDisplayableLyrics) {
        if (!isSynced || !hasDisplayableLyrics) {
            isManualScrolling = false
            isReturningToSync = false
        }
    }
    val returnBridgeProgress = remember { Animatable(0f) }
    var returnBridgeDirection by remember {
        mutableIntStateOf(0)
    }
    var returnVisualFocusIndex by remember {
        mutableIntStateOf(-1)
    }
    var returnFocusHoldIndex by remember {
        mutableIntStateOf(-1)
    }
    val returnBridgeShiftPx = with(density) { 18.dp.toPx() }

    val manualScrollThresholdPx = with(density) { 28.dp.toPx() }

    /*
     * Every path that gives focus back to the synced line goes through the same physical anchor.
     * Previously visible items were centred, off-screen items were aligned to the list start, and
     * the "resume auto-scroll" button used yet another path. That let the anchor drift all the way
     * under the bottom controls and made the bad position persistent.
     */
    /*
     * Normal playback tracking and explicit seek use this canonical centre anchor.
     * Manual "return to sync" deliberately does NOT come through here anymore:
     * long-distance return has different visual/performance constraints and owns its
     * own controller below.
     */
    suspend fun anchorLyricLine(
        targetIndex: Int,
        animated: Boolean,
        seek: Boolean = false,
    ) {
        if (!isVisible || targetIndex !in lines.indices) return

        try {
            var itemInfo =
                lazyListState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == targetIndex }

            val initialLayout = lazyListState.layoutInfo
            val viewport = initialLayout.viewportEndOffset - initialLayout.viewportStartOffset
            val nearby = initialLayout.visibleItemsInfo.minOfOrNull { abs(it.index - targetIndex) } ?: Int.MAX_VALUE
            // One measured motion trajectory for short and wrapped lines.
            if (animated && !seek && viewport > 0 && nearby <= 6 &&
                !lines[targetIndex].isInstrumental && lines.getOrNull(targetIndex - 1)?.isInstrumental != true
            ) {
                lazyListState.scroll {
                    var previousFrame = withFrameNanos { it }
                    val startFrame = previousFrame
                    var velocity = 0f
                    var settledFrames = 0
                    while (true) {
                        val now = withFrameNanos { it }
                        val dt = ((now - previousFrame) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                        previousFrame = now
                        val layout = lazyListState.layoutInfo
                        val visible = layout.visibleItemsInfo
                        val height = layout.viewportEndOffset - layout.viewportStartOffset
                        if (height <= 0 || visible.isEmpty()) break
                        val anchor = layout.viewportStartOffset + height * 0.5f
                        val measured = visible.firstOrNull { it.index == targetIndex }
                        val nearest = if (targetIndex > visible.last().index) visible.last() else visible.first()
                        // Use only the direction of a not-yet-measured row.
                        // An average-height estimate can overrun a wrapped
                        // block, then visibly reverse for a second correction.
                        val error = if (measured != null) measured.offset + measured.size * 0.5f - anchor
                        else if (targetIndex > nearest.index) height * 0.45f else -height * 0.45f
                        if (measured != null && abs(error) <= 1.5f && abs(velocity) < 12f) {
                            settledFrames++
                            if (settledFrames >= 3) break
                        } else {
                            settledFrames = 0
                        }
                        val elapsed = (now - startFrame) / 1_000_000_000f
                        val directed = if (velocity * error > 0f) abs(velocity) else 0f
                        val distance = lyricStyleScrollDistance(
                            lyricsAnimationStyle, abs(error), height.toFloat(), dt, elapsed, directed,
                        )
                        val requested = if (error < 0f) -distance else distance
                        velocity = requested / dt
                        val consumed = scrollBy(requested)
                        if (abs(requested) > 0.5f && abs(consumed) < abs(requested) * 0.5f) {
                            velocity *= 0.5f
                            if (abs(consumed) < 0.1f && measured != null) break
                        }
                        // No final snap and no second correction pass.
                        if (now - startFrame >= 2_000_000_000L) break
                    }
                }
                return
            }
            if (itemInfo == null && animated && !seek && initialScrollDone && nearby > 6) {
                // A long automatic seek (including a SponsorBlock cut) must
                // not fling through dozens of skipped lyrics or visibly snap.
                // Only the document ink dissolves; the player stays fixed.
                try {
                    androidx.compose.animation.core.animate(
                        initialValue = seekHandoffAlpha.value,
                        targetValue = 0f,
                        animationSpec = tween(105, easing = CapsuleStandardEasing),
                    ) { value, _ -> seekHandoffAlpha.value = value }
                    lazyListState.scrollToItem(targetIndex)
                    withFrameNanos { }
                    val positioned = lazyListState.layoutInfo
                    val row = positioned.visibleItemsInfo.firstOrNull { it.index == targetIndex }
                    if (row != null) {
                        val center = (positioned.viewportStartOffset + positioned.viewportEndOffset) / 2
                        val correction = row.offset + row.size / 2 - center
                        if (abs(correction) > 1) lazyListState.scrollBy(correction.toFloat())
                    }
                    withFrameNanos { }
                    androidx.compose.animation.core.animate(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = tween(175, easing = CapsuleStandardEasing),
                    ) { value, _ -> seekHandoffAlpha.value = value }
                } finally {
                    // A new lyric, manual gesture or close may cancel this
                    // coroutine. Never leave the document invisible.
                    seekHandoffAlpha.value = 1f
                }
                return
            }
            if (itemInfo == null) {
                // Opening/restoration and slider seeks position directly.
                lazyListState.scrollToItem(targetIndex)
                withFrameNanos { }
                itemInfo = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
            }

            val measuredItem = itemInfo ?: return
            val layout = lazyListState.layoutInfo
            val viewportHeight =
                layout.viewportEndOffset - layout.viewportStartOffset
            if (viewportHeight <= 0) return

            val anchorY =
                layout.viewportStartOffset + viewportHeight / 2
            // Aim at the final expanded note centre while its neighbours are still moving.
            val target = lines[targetIndex]
            val targetHeight = if (target.isInstrumental && instrumentalNotePhase(
                    playerConnection.player.currentPosition + userOffsetMs,
                    target.time, target.durationMs,
                ) == InstrumentalNotePhase.ACTIVE
            ) with(density) { ActiveInstrumentalRowHeight.roundToPx() } else measuredItem.size
            val previous = lines.getOrNull(targetIndex - 1)
            val previousNoteShrink = if (previous?.isInstrumental == true &&
                instrumentalNotePhase(
                    playerConnection.player.currentPosition + userOffsetMs,
                    previous.time, previous.durationMs,
                ) == InstrumentalNotePhase.COMPLETED
            ) {
                val previousHeight = layout.visibleItemsInfo
                    .firstOrNull { it.index == targetIndex - 1 }?.size
                previousHeight?.let {
                    (it - with(density) { CompletedInstrumentalRowHeight.roundToPx() }).coerceAtLeast(0)
                } ?: 0
            } else 0
            val itemCenter = measuredItem.offset - previousNoteShrink + targetHeight / 2
            val offset = itemCenter - anchorY
            if (abs(offset) <= 2) return

            if (!animated) {
                lazyListState.scrollBy(offset.toFloat())
            } else if (seek) {
                lazyListState.animateScrollBy(
                    value = offset.toFloat(),
                    animationSpec =
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                )
            } else {
                lazyListState.animateScrollBy(
                    value = offset.toFloat(),
                    animationSpec = spring(dampingRatio = 1f, stiffness = 150f, visibilityThreshold = 0.5f),
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A new line or gesture can invalidate layout between frames.
            // The next tracking pass owns the correction.
        }
    }

    LaunchedEffect(
        isVisible,
        isAppMinimized,
        lines,
        mediaMetadata?.id,
        lineSyncLeadMs,
    ) {
        // The lyrics surface remains mounted while its close animation runs. Stop owning the list
        // the instant it becomes hidden, otherwise an in-flight auto-scroll can be cancelled at an
        // arbitrary pixel and that stale position survives a quick reopen.
        if (!isVisible || isAppMinimized) {
            isReturningToSync = false
            isManualScrolling = false
            isSeeking = false
            lastPreviewTime = 0L
            initialScrollDone = false
            return@LaunchedEffect
        }

        if (!isSynced || lines.isEmpty()) return@LaunchedEffect
        val targetIndex =
            findCurrentLineIndex(
                lines,
                playerConnection.player.currentPosition,
                leadMs = lineSyncLeadMs,
                instrumentalLeadMs = userOffsetMs,
            )
        if (targetIndex >= 0) {
            isManualScrolling = false
            currentLineIndex = targetIndex
            deferredCurrentLineIndex = targetIndex
            previousLineIndex = targetIndex
            // Reopening always performs one authoritative center pass from the live playback
            // position instead of trusting whatever offset the previous transition left behind.
            initialScrollDone = false
            lastPreviewTime = 0L
        }
    }

    var seekRevision by remember(playerConnection.player) { mutableIntStateOf(0) }
    // Media3 publishes the actual post-seek position for both the service's
    // SponsorBlock seek and normal controls. Do not subtract skipped time:
    // synchronized lyrics belong to the original media timeline.
    val onTimelineSeek = androidx.compose.runtime.rememberUpdatedState<(Player.PositionInfo, Player.PositionInfo, Int) -> Unit> {
        oldPosition, newPosition, reason ->
        val id = mediaMetadata?.id
        if ((reason == Player.DISCONTINUITY_REASON_SEEK ||
                reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) &&
            id != null && oldPosition.mediaItem?.mediaId == id &&
            newPosition.mediaItem?.mediaId == id && isVisible && !isAppMinimized &&
            isSynced && sliderPositionProvider() == null
        ) {
            val position = playbackClock.reset(newPosition.positionMs)
            currentPlaybackPosition = (position + wordSyncLeadMs).coerceAtLeast(0L)
            val target = findCurrentLineIndex(
                lines, position, leadMs = lineSyncLeadMs, instrumentalLeadMs = userOffsetMs,
            )
            currentLineIndex = target
            if (!isManualScrolling && !isSelectionModeActive && !isReturningToSync) {
                returnFocusHoldIndex = -1
                deferredCurrentLineIndex = target
            }
        }
    }
    DisposableEffect(playerConnection.player) {
        val listener = object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                onTimelineSeek.value(oldPosition, newPosition, reason)
            }

            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_POSITION_DISCONTINUITY) ||
                    events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                    events.contains(Player.EVENT_IS_PLAYING_CHANGED) ||
                    events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) ||
                    events.contains(Player.EVENT_PLAYBACK_PARAMETERS_CHANGED)
                ) seekRevision++
            }
        }
        playerConnection.player.addListener(listener)
        onDispose { playerConnection.player.removeListener(listener) }
    }
    val sliderPreviewPosition = sliderPositionProvider()

    LaunchedEffect(
        lyrics,
        lines,
        isAppMinimized,
        wordSyncLeadMs,
        lineSyncLeadMs,
        lyricsAnimationStyle,
        isManualScrolling,
        isReturningToSync,
        isPlaying,
        isVisible,
        pausedSeekLineIndex,
        seekRevision,
        sliderPreviewPosition,
        languagePreparationPending,
    ) {
        // No display-rate playback clock while the document is hidden for preparation.
        if (!isVisible || isAppMinimized || isReturningToSync || languagePreparationPending) return@LaunchedEffect
        if (lyrics.isNullOrEmpty() || (!lyrics.startsWith("[") && !isTtml(lyrics))) {
            currentLineIndex = -1
            currentPlaybackPosition = 0L
            return@LaunchedEffect
        }

        playbackClock.reset(sliderPositionProvider() ?: playerConnection.player.currentPosition)
        /*
         * Update first, sleep second. Velune did the opposite, so reopening lyrics or returning
         * from the background could show the stale line until the next polling/animation beat.
         *
         * Visible word/note motion follows the display clock. Line-only tracking sleeps
         * until its next timing boundary; paused playback waits for a player/seek event.
         */
        while (isActive) {
            val sliderPosition = sliderPositionProvider()
            if (sliderPosition != null && pausedSeekLineIndex >= 0) {
                // Scrubbing the slider takes ownership away from an earlier clicked-line preview.
                pausedSeekLineIndex = -1
            }
            val seekingNow = sliderPosition != null
            if (isSeeking != seekingNow) {
                isSeeking = seekingNow
            }

            val player = playerConnection.player
            val sourcePosition = sliderPosition ?: player.currentPosition
            val sampleTimeNanos = SystemClock.elapsedRealtimeNanos()
            val position = playbackClock.update(
                sourcePositionMs = sourcePosition,
                sampleTimeNanos = sampleTimeNanos,
                speed = player.playbackParameters.speed,
                isAdvancing = player.isPlaying && !seekingNow,
                durationMs = player.duration,
            )
            clockDiagnostics.sample(sourcePosition, position, sampleTimeNanos)
            val newLineIndex =
                if (hasPausedSeekPreview && sliderPosition == null) {
                    pausedSeekLineIndex
                } else {
                    findCurrentLineIndex(
                        lines,
                        position,
                        leadMs = lineSyncLeadMs,
                        instrumentalLeadMs = userOffsetMs,
                    )
                }

            if (currentLineIndex != newLineIndex) {
                currentLineIndex = newLineIndex
            }

            // Line-synced styles also synthesize word progress from this clock.
            // Their lack of explicit word timestamps must not freeze the reveal.
            val needsFineProgress =
                lines.getOrNull(newLineIndex)?.isInstrumental == true ||
                    lyricsAnimationStyle != LyricsAnimationStyle.NONE

            val syncedPosition =
                (position + wordSyncLeadMs)
                    .coerceAtLeast(0L)
            if (currentPlaybackPosition != syncedPosition) {
                currentPlaybackPosition = syncedPosition
            }

            // Seek/listener and slider changes restart this effect with an immediate sample.
            // Actual decoder readiness matters: the UI's play intent also stays
            // true while buffering. A media event restarts us when sound resumes.
            if (!player.isPlaying) return@LaunchedEffect

            if (needsFineProgress && !isManualScrolling) {
                withInfiniteAnimationFrameNanos { }
            } else {
                // No animated progress consumes this state. Wake at the next line,
                // rather than ticking/recomposing inactive text on a fixed FPS timer.
                val next = lines.getOrNull(newLineIndex + 1)
                val lead = if (next?.isInstrumental == true) userOffsetMs else lineSyncLeadMs
                val speed = playerConnection.player.playbackParameters.speed.coerceAtLeast(0.1f)
                val waitMs = next?.let { ((it.time - lead - position) / speed).toLong() } ?: 250L
                delay(waitMs.coerceIn(1L, 250L))
            }
        }
    }

    LaunchedEffect(isSeeking) {
        if (isSeeking) {
            lastPreviewTime = 0L
        }
    }

    LaunchedEffect(
        currentLineIndex,
        lastPreviewTime,
        initialScrollDone,
        isReturningToSync,
        isVisible,
        isAppMinimized,
        lyricsAnimationStyle,
        isManualScrolling,
        languagePreparationPending,
    ) {
        if (languagePreparationPending) {
            initialScrollDone = false
            return@LaunchedEffect
        }
        if (!isVisible || isAppMinimized || !isSynced) return@LaunchedEffect
        if (currentLineIndex !in lines.indices) return@LaunchedEffect

        if (isReturningToSync) {
            deferredCurrentLineIndex = currentLineIndex
            return@LaunchedEffect
        }

        if (!initialScrollDone) {
            // Preparation can take several seconds while playback continues.
            // Recenter on the real playhead before the first visible frame.
            val position = sliderPositionProvider() ?: playerConnection.player.currentPosition
            val liveIndex = findCurrentLineIndex(lines, position, leadMs = lineSyncLeadMs, instrumentalLeadMs = userOffsetMs)
            if (!hasPausedSeekPreview && liveIndex in lines.indices && liveIndex != currentLineIndex) {
                currentLineIndex = liveIndex
                return@LaunchedEffect
            }
            shouldScrollToFirstLine = false
            // Opening/foregrounding is state restoration, not choreography: land on the live line
            // immediately so the user never waits for the next lyric transition to regain focus.
            anchorLyricLine(
                targetIndex = currentLineIndex,
                animated = false,
            )
            initialScrollDone = true
        } else {
            deferredCurrentLineIndex = currentLineIndex

            when {
                isSeeking -> {
                    anchorLyricLine(
                        targetIndex = currentLineIndex,
                        animated = true,
                        seek = true,
                    )
                }

                scrollLyrics &&
                    !isManualScrolling &&
                    (
                        lastPreviewTime == 0L ||
                            currentLineIndex != previousLineIndex
                    ) &&
                    currentLineIndex != previousLineIndex -> {
                    anchorLyricLine(
                        targetIndex = currentLineIndex,
                        animated = true,
                    )
                    if (
                        returnFocusHoldIndex >= 0 &&
                        currentLineIndex != returnFocusHoldIndex
                    ) {
                        returnFocusHoldIndex = -1
                    }
                }
            }
        }

        if (currentLineIndex > 0) {
            shouldScrollToFirstLine = true
        }
        previousLineIndex = currentLineIndex
    }

    /*
     * Manual return-to-sync is a geometry hand-off followed by a focus hand-off.
     *
     * ArchiveTune/SimpMusic both avoid dragging a LazyList through large off-screen distances:
     * bring the target into layout, wait one frame, then animate only the local correction. We use
     * the same performance rule, but hide the far reposition inside a soft directional dissolve so
     * the user still perceives continuity rather than a teleport.
     */
    LaunchedEffect(
        isReturningToSync,
        isVisible,
        isAppMinimized,
        isSynced,
        mediaMetadata?.id,
    ) {
        if (!isReturningToSync || !isVisible || isAppMinimized || !isSynced) {
            if (returnBridgeProgress.value != 0f) {
                returnBridgeProgress.snapTo(0f)
            }
            returnVisualFocusIndex = -1
            return@LaunchedEffect
        }

        try {
            returnFocusHoldIndex = -1
            returnVisualFocusIndex = -1

            var targetIndex = currentLineIndex
            if (targetIndex !in lines.indices) {
                targetIndex =
                    findCurrentLineIndex(
                        lines,
                        playerConnection.player.currentPosition,
                        leadMs = lineSyncLeadMs,
                        instrumentalLeadMs = userOffsetMs,
                    )
            }
            if (targetIndex !in lines.indices) {
                isManualScrolling = false
                isReturningToSync = false
                return@LaunchedEffect
            }

            deferredCurrentLineIndex = targetIndex

            var layout = lazyListState.layoutInfo
            var visible = layout.visibleItemsInfo
            val viewportHeight =
                layout.viewportEndOffset - layout.viewportStartOffset
            if (visible.isEmpty() || viewportHeight <= 0) {
                isManualScrolling = false
                isReturningToSync = false
                return@LaunchedEffect
            }

            val anchorY =
                layout.viewportStartOffset + viewportHeight / 2
            var targetInfo =
                visible.firstOrNull { it.index == targetIndex }

            if (targetInfo == null) {
                val centreItem =
                    visible.minByOrNull {
                        abs((it.offset + it.size / 2) - anchorY)
                    } ?: return@LaunchedEffect
                val indexDistance =
                    targetIndex - centreItem.index

                returnBridgeDirection =
                    if (indexDistance > 0) -1 else 1
                returnBridgeProgress.snapTo(0f)

                // Finish the outgoing half before changing list geometry; the former
                // concurrent midpoint could begin showing the new list before measurement.
                returnBridgeProgress.animateTo(
                    targetValue = 0.5f,
                    animationSpec = tween(150, easing = CapsuleStandardEasing),
                )

                /*
                 * At the fully hidden midpoint sample playback directly instead of trusting a
                 * polling state that may be one lyric behind. Freeze that target for the incoming
                 * half; a later line change is handled only after this hand-off is complete.
                 */
                val midpointTarget =
                    findCurrentLineIndex(
                        lines,
                        playerConnection.player.currentPosition,
                        leadMs = lineSyncLeadMs,
                        instrumentalLeadMs = userOffsetMs,
                    )
                if (midpointTarget in lines.indices) {
                    targetIndex = midpointTarget
                    currentLineIndex = midpointTarget
                    deferredCurrentLineIndex = midpointTarget
                }

                lazyListState.scrollToItem(targetIndex)
                withFrameNanos { }

                layout = lazyListState.layoutInfo
                targetInfo =
                    layout.visibleItemsInfo
                        .firstOrNull { it.index == targetIndex }
                val hiddenViewportHeight =
                    layout.viewportEndOffset - layout.viewportStartOffset

                if (targetInfo != null && hiddenViewportHeight > 0) {
                    val hiddenAnchor =
                        layout.viewportStartOffset + hiddenViewportHeight / 2
                    val hiddenOffset =
                        (targetInfo.offset + targetInfo.size / 2) - hiddenAnchor
                    if (abs(hiddenOffset) > 1) {
                        lazyListState.scrollBy(hiddenOffset.toFloat())
                        withFrameNanos { }
                    }
                }

                /*
                 * Geometry is finished before focus starts. Archive Tune's good-looking hand-off is
                 * based on the same separation: the active line acquires emphasis independently of
                 * the list motion rather than trying to become bright while still finding its slot.
                 */
                returnVisualFocusIndex = targetIndex

                returnBridgeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(185, easing = CapsuleStandardEasing),
                )
                returnBridgeProgress.snapTo(0f)
            } else {
                val exactOffset =
                    (targetInfo.offset + targetInfo.size / 2) - anchorY
                if (abs(exactOffset) > 2) {
                    lazyListState.animateScrollBy(
                        value = exactOffset.toFloat(),
                        animationSpec = spring(dampingRatio = 1f, stiffness = 235f, visibilityThreshold = 0.5f),
                    )
                    returnVisualFocusIndex = targetIndex
                } else {
                    returnVisualFocusIndex = targetIndex
                }
            }

            /*
             * Hold the visual focus that actually landed. If playback crossed into another lyric
             * during the incoming half, do not change brightness on the same frame we release the
             * return controller. Normal tracking will first move geometry to the new line and only
             * then release this hold.
             */
            returnFocusHoldIndex = targetIndex
            previousLineIndex = targetIndex
            deferredCurrentLineIndex = targetIndex
            lastPreviewTime = 0L
            initialScrollDone = true
            isManualScrolling = false
            isReturningToSync = false
        } finally {
            if (returnBridgeProgress.value != 0f) {
                returnBridgeProgress.snapTo(0f)
            }
            returnBridgeDirection = 0
            returnVisualFocusIndex = -1
        }
    }

    LaunchedEffect(
        returnFocusHoldIndex,
        currentLineIndex,
        isReturningToSync,
    ) {
        if (
            !isReturningToSync &&
            returnFocusHoldIndex in lines.indices &&
            returnFocusHoldIndex == currentLineIndex
        ) {
            // Let the 500ms-ish focus acquire finish instead of dropping the hold immediately.
            delay(520L)
            if (currentLineIndex == returnFocusHoldIndex) {
                returnFocusHoldIndex = -1
            }
        }
    }

    BoxWithConstraints(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 12.dp)
    ) {

        if (lyrics == LYRICS_NOT_FOUND) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.lyrics_not_found),
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.alpha(0.5f)
                )
            }
        } else {
            LazyColumn(
            flingBehavior = rememberCapsuleFlingBehavior(),
            overscrollEffect = null,
            state = lazyListState,
            userScrollEnabled = allowUserInteraction && hasDisplayableLyrics && !isReturningToSync && !languagePreparationPending,
            contentPadding = WindowInsets.systemBarsIgnoringVisibility
                .only(WindowInsetsSides.Top)
                .add(WindowInsets(top = maxHeight / 2, bottom = maxHeight / 2))
                .asPaddingValues(),
            modifier = Modifier
                .graphicsLayer {
                    val bridge = returnBridgeProgress.value
                    val anchored = !isSynced || currentLineIndex !in lines.indices || initialScrollDone
                    if (!anchored || languagePreparationPending) {
                        // The sheet's optical reveal runs independently, but
                        // an uncentered lyric list must never travel into view.
                        translationY = 0f
                        alpha = 0f
                    } else if (bridge > 0f && returnBridgeDirection != 0) {
                        val outgoing =
                            bridge <= 0.5f
                        val phase =
                            if (outgoing) {
                                (bridge / 0.5f).coerceIn(0f, 1f)
                            } else {
                                ((bridge - 0.5f) / 0.5f).coerceIn(0f, 1f)
                            }
                        val alphaEase =
                            AppleMusicEasing.transform(phase)
                        val shift = returnBridgeShiftPx * returnBridgeDirection

                        /*
                         * Keep the fake travel tiny and let opacity do the work. The old 68dp shift
                         * made the hand-off feel like a throw; ~30dp only communicates direction.
                         */
                        if (outgoing) {
                            translationY = shift * alphaEase
                            alpha = 1f - alphaEase
                        } else {
                            translationY = -shift * (1f - alphaEase)
                            alpha = alphaEase
                        }
                    } else {
                        translationY = 0f
                        alpha = seekHandoffAlpha.value * anchoredInkAlpha.value
                    }
                }
                .smoothFadingEdge(top = 72.dp, bottom = 72.dp)
                .nestedScroll(
                    remember(
                        allowUserInteraction,
                        manualScrollThresholdPx,
                        scrollLyrics,
                        isSynced,
                        hasDisplayableLyrics,
                        isReturningToSync,
                        mediaMetadata?.id,
                    ) {
                        var accumulatedDragPx = 0f
                        var enteredManualMode = false

                        fun registerUserDrag(deltaPx: Float) {
                            if (
                                deltaPx <= 0f ||
                                !isSynced ||
                                !hasDisplayableLyrics ||
                                enteredManualMode ||
                                isSelectionModeActive ||
                                isReturningToSync
                            ) {
                                return
                            }

                            accumulatedDragPx += deltaPx
                            if (accumulatedDragPx >= manualScrollThresholdPx) {
                                enteredManualMode = true
                                isManualScrolling = true
                                // One state write on entry is enough. While manual mode owns the
                                // list, continuously refreshing this timestamp has no behavioural
                                // value and only causes extra snapshot invalidations.
                                lastPreviewTime = System.currentTimeMillis()
                            }
                        }

                        object : NestedScrollConnection {
                            override fun onPreScroll(
                                available: Offset,
                                source: NestedScrollSource,
                            ): Offset {
                                if (!allowUserInteraction) return Offset.Zero
                                if (
                                    source == NestedScrollSource.UserInput &&
                                    !isSelectionModeActive &&
                                    !isReturningToSync
                                ) {
                                    val draggingPastTop =
                                        available.y > 0f &&
                                            !lazyListState.canScrollBackward
                                    val draggingPastBottom =
                                        available.y < 0f &&
                                            !lazyListState.canScrollForward

                                    if (draggingPastTop || draggingPastBottom) {
                                        registerUserDrag(abs(available.y))

                                        /*
                                         * Stop edge overscroll here, before the player's outer
                                         * sheet sees it. Normal in-range scroll still returns zero
                                         * and remains entirely LazyColumn's job.
                                         */
                                        return Offset(
                                            x = 0f,
                                            y = available.y,
                                        )
                                    }
                                }
                                return Offset.Zero
                            }

                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource,
                            ): Offset {
                                if (!allowUserInteraction) return Offset.Zero
                                if (source == NestedScrollSource.UserInput) {
                                    registerUserDrag(
                                        abs(consumed.y) + abs(available.y),
                                    )
                                }

                                /*
                                 * Consume any vertical remainder at the lyric viewport boundary.
                                 * Otherwise that unconsumed delta bubbles to the player's parent
                                 * sheet and a drag on empty lyric space / past the list edge can
                                 * start collapsing the whole player.
                                 */
                                return if (
                                    source == NestedScrollSource.UserInput &&
                                    !isSelectionModeActive
                                ) {
                                    Offset(
                                        x = 0f,
                                        y = available.y,
                                    )
                                } else {
                                    Offset.Zero
                                }
                            }

                            override suspend fun onPostFling(
                                consumed: Velocity,
                                available: Velocity,
                            ): Velocity {
                                if (!allowUserInteraction) return Velocity.Zero
                                if (
                                    enteredManualMode &&
                                    !isSelectionModeActive &&
                                    !isReturningToSync
                                ) {
                                    lastPreviewTime = System.currentTimeMillis()
                                    isManualScrolling = true
                                }

                                /*
                                 * Never auto-return after a fling that did not move the list.
                                 * That case is exactly what happens when the user swipes farther
                                 * past the top/bottom boundary.
                                 */
                                accumulatedDragPx = 0f
                                enteredManualMode = false

                                return if (!isSelectionModeActive) {
                                    Velocity(
                                        x = 0f,
                                        y = available.y,
                                    )
                                } else {
                                    Velocity.Zero
                                }
                            }
                        }
                    },
                )
        ) {
            val displayedCurrentLineIndex =
                when {
                    hasPausedSeekPreview -> pausedSeekLineIndex
                    // A local return keeps the current focus while the list glides into place.
                    // Only the distant bridge temporarily hands focus to its hidden midpoint.
                    isReturningToSync && returnBridgeDirection != 0 -> returnVisualFocusIndex
                    isReturningToSync -> currentLineIndex
                    returnFocusHoldIndex in lines.indices -> returnFocusHoldIndex
                    isSeeking || isSelectionModeActive -> deferredCurrentLineIndex
                    else -> currentLineIndex
                }

            if (lyrics == null) {
                item {
                    ShimmerHost(fadeToSurface = false) {
                        repeat(10) { index ->
                            Box(
                                contentAlignment = when (lyricsTextPosition) {
                                    LyricsPosition.LEFT -> Alignment.CenterStart
                                    LyricsPosition.CENTER -> Alignment.Center
                                    LyricsPosition.RIGHT -> Alignment.CenterEnd
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 4.dp)
                            ) {
                                // The bars fade individually; the artwork gradient remains
                                // visible in every gap and behind the entire loading column.
                                TextPlaceholder(
                                    color = lyricsBaseColor.copy(
                                        alpha = 0.32f * (1f - index / 12f),
                                    ),
                                )
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = lines,
                    key = { index, item -> "${index}_${item.time}_${item.text.hashCode()}" }, // Stable keys for better recycling
                    contentType = { _, item ->
                        if (item.isInstrumental) "instrumental_note" else "lyric_line"
                    }
                ) { index, item ->
                    val isSelected = selectedIndices.contains(index)

                    val distance = abs(index - displayedCurrentLineIndex)

                    val archiveTuneStyle =
                        lyricsAnimationStyle == LyricsAnimationStyle.ARCHIVE_TUNE ||
                            lyricsAnimationStyle == LyricsAnimationStyle.BRACCATO
                    // Playback emphasis and viewport optics are deliberately independent.
                    // Manual scrolling never dims a row based on the song's remote live index.
                    val targetAlpha = when {
                        !isSynced || isSelectionModeActive || isManualScrolling || isReturningToSync -> 1f
                        hasPausedSeekPreview -> if (distance == 0) 1f else 0.88f
                        distance == 0 -> 1f
                        distance == 1 -> 0.92f
                        distance == 2 -> 0.83f
                        else -> 0.77f
                    }

                    val archiveLineIsFocused =
                        archiveTuneStyle &&
                            isSynced &&
                            !hasPausedSeekPreview &&
                            index == displayedCurrentLineIndex
                    val animatedAlphaState =
                        animateFloatAsState(
                            targetValue = targetAlpha,
                            animationSpec = if (!isVisible || isAppMinimized) {
                                androidx.compose.animation.core.snap()
                            } else spring(
                                dampingRatio = 1f,
                                stiffness = 250f,
                                visibilityThreshold = 0.003f,
                            ),
                            label = "lyricAlpha",
                        )

                    val notePhase = if (item.isInstrumental) {
                        val phase by remember(item, playbackPositionState, userOffsetMs, wordSyncLeadMs) {
                            derivedStateOf(structuralEqualityPolicy()) {
                                instrumentalNotePhase(
                                    playbackPositionState.longValue + userOffsetMs - wordSyncLeadMs,
                                    item.time, item.durationMs,
                                )
                            }
                        }
                        phase
                    } else null

                    val itemModifier = Modifier
                        .fillMaxWidth()
                        // Removed .clip() to prevent glow clipping
                        .combinedClickable(
                            enabled = allowUserInteraction && !languagePreparationPending && !isReturningToSync && notePhase != InstrumentalNotePhase.UPCOMING,
                            onClick = {
                                if (isSelectionModeActive && item.isInstrumental) {
                                    // A timing marker is not text that can be shared.
                                } else if (isSelectionModeActive) {
                                    if (isSelected) {
                                        selectedIndices.remove(index)
                                        if (selectedIndices.isEmpty()) {
                                            isSelectionModeActive = false
                                        }
                                    } else {
                                        if (selectedIndices.size < maxSelectionLimit) {
                                            selectedIndices.add(index)
                                        } else {
                                            showMaxSelectionToast = true
                                        }
                                    }
                                } else if (isSynced && (changeLyrics || item.isInstrumental)) {
                                    isManualScrolling = false
                                    // An explicit seek supersedes the previous return-to-sync hold.
                                    // Otherwise that held line wins over currentLineIndex below.
                                    returnFocusHoldIndex = -1
                                    returnVisualFocusIndex = -1
                                    isSeeking = false
                                    pausedSeekLineIndex = if (isPlaying || item.isInstrumental) -1 else index
                                    lastPreviewTime = 0L
                                    currentLineIndex = index
                                    deferredCurrentLineIndex = index
                                    previousLineIndex = index
                                    val seekPosition = (item.time - userOffsetMs)
                                        .coerceIn(0L, playerConnection.player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE)
                                    currentPlaybackPosition = (seekPosition + wordSyncLeadMs)
                                        .coerceAtLeast(0L)
                                    initialScrollDone = true
                                    playerConnection.player.seekTo(seekPosition)
                                    if (item.isInstrumental) playerConnection.player.play()
                                    // The player seek and the visible progress readout must share
                                    // the same event. A paused track has no running display clock.
                                    onLineSeek(seekPosition)
                                    scope.launch {
                                        anchorLyricLine(
                                            targetIndex = index,
                                            animated = true,
                                            seek = true,
                                        )
                                        isManualScrolling = false
                                    }
                                    lastPreviewTime = 0L
                                }
                            },
                            onLongClick = {
                                if (item.isInstrumental) return@combinedClickable
                                if (!isSelectionModeActive) {
                                    isSelectionModeActive = true
                                    selectedIndices.add(index)
                                } else if (!isSelected && selectedIndices.size < maxSelectionLimit) {
                                    selectedIndices.add(index)
                                } else if (!isSelected) {
                                    showMaxSelectionToast = true
                                }
                            }
                        )
                        .background(
                            color = if (isSelected && isSelectionModeActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                            else Color.Transparent,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(
                            horizontal = 24.dp,
                            vertical = if (item.isInstrumental) 0.dp else 8.dp
                        )
                        /*
                         * One layer for both opacity and the tiny return-focus scale. Reading the
                         * animation State inside graphicsLayer keeps those frame-by-frame updates in
                         * the layer invalidation path instead of recomposing the entire text row.
                         */
                        .graphicsLayer {
                            // Read layout only here, not in composition. Absolute distance from
                            // the viewport center is symmetric and continuously follows dragging.
                            // The live row becomes crisp as its actual geometry reaches the center.
                            val layout = lazyListState.layoutInfo
                            val viewport = (layout.viewportEndOffset - layout.viewportStartOffset).coerceAtLeast(1)
                            val center = (layout.viewportStartOffset + layout.viewportEndOffset) * 0.5f
                            val row = layout.visibleItemsInfo.firstOrNull { it.index == index }
                            val normalizedDistance = row?.let {
                                abs(it.offset + it.size * 0.5f - center) / (viewport * 0.5f)
                            } ?: 0f
                            val focus = lyricViewportDefocus(normalizedDistance)
                            val opticalFocus = allowUserInteraction && !isSelectionModeActive && !item.isInstrumental
                            val useOptics = opticalFocus
                            alpha = (animatedAlphaState.value * if (useOptics) 1f - 0.29f * focus else 1f)
                                .coerceIn(0f, 1f)
                            renderEffect = if (useOptics && lyricSoftBlur.isNotEmpty()) {
                                val level = (focus * lyricSoftBlur.size + 0.5f).toInt().coerceIn(0, lyricSoftBlur.size)
                                lyricSoftBlur.getOrNull(level - 1)
                            } else null
                        }

                    if (item.isInstrumental) {
                        Column(
                            modifier = itemModifier,
                            horizontalAlignment = when (lyricsTextPosition) {
                                LyricsPosition.LEFT -> Alignment.Start
                                LyricsPosition.CENTER -> Alignment.CenterHorizontally
                                LyricsPosition.RIGHT -> Alignment.End
                            },
                        ) {
                            if (isSynced) {
                                InstrumentalLyricNote(
                                    startMs = item.time,
                                    durationMs = item.durationMs,
                                    playbackPosition = playbackPositionState,
                                    clockOffsetMs = userOffsetMs - wordSyncLeadMs,
                                    textColor = lyricsBaseColor,
                                    phase = requireNotNull(notePhase),
                                )
                            } else {
                                // A plain transcript has no clock: show the same note
                                // glyph with a one-time fade when playback changes.
                                val noteFill = animateFloatAsState(
                                    targetValue = if (isPlaying) 1f else 0.45f,
                                    animationSpec = tween(460, easing = CapsuleStandardEasing),
                                    label = "plainYoutubeMusicNote",
                                )
                                InstrumentalNoteGlyph(
                                    fill = { noteFill.value },
                                    textColor = lyricsBaseColor,
                                    modifier = Modifier.size(40.dp),
                                )
                            }
                        }
                        return@itemsIndexed
                    }

                    // The light hand-off is intentionally asymmetric: the new line lights up
                    // quickly, while the old one leaves a long soft tail.
                    val archiveLineFocus = animateFloatAsState(
                        targetValue = if (archiveLineIsFocused) 1f else 0f,
                        animationSpec = if (!isVisible || isAppMinimized || !isPlaying) androidx.compose.animation.core.snap()
                            else spring(dampingRatio = 0.98f, stiffness = if (archiveLineIsFocused) 260f else 210f,
                                visibilityThreshold = 0.003f),
                        label = "archiveLineFocus",
                    )

                    val baseLayoutDirection = LocalLayoutDirection.current
                    val lineIsRtl = remember(item.text) { isRtlText(item.text) }
                    val romanizedText: String? =
                        if (russianReading) {
                            val value by item.russianReadingFlow.collectAsState()
                            value
                        } else if (romanizeJapaneseLyrics || romanizeKoreanLyrics) {
                            val value by item.romanizedTextFlow.collectAsState()
                            value
                        } else {
                            null
                        }
                    val translatedText = if (russianTranslation) {
                        val value by item.russianTranslationFlow.collectAsState()
                        value
                    } else null
                    val primaryAuxiliary = primaryLyricAuxiliary(languageOrder, translatedText, romanizedText)
                    val nextLineMs = lines.getOrNull(index + 1)?.time
                    val displayItem = remember(item, primaryAuxiliary, nextLineMs, isSynced) {
                        if (primaryAuxiliary == null) item
                        else auxiliaryLyricDisplayEntry(item, primaryAuxiliary, nextLineMs, isSynced)
                    }
                    val hasWordTimings = displayItem.words?.isNotEmpty() == true
                    val displayIsRtl = remember(primaryAuxiliary, lineIsRtl) {
                        if (primaryAuxiliary == null) lineIsRtl else isRtlText(primaryAuxiliary)
                    }
                    val hasRomanization = remember(romanizedText) { romanizedText != null }

                    val lineLayoutDirection = remember(displayIsRtl, primaryAuxiliary, baseLayoutDirection) {
                        if (displayIsRtl) LayoutDirection.Rtl
                        else if (primaryAuxiliary != null) LayoutDirection.Ltr
                        else baseLayoutDirection
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides lineLayoutDirection) {
                        CompositionLocalProvider(
                            LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = lyricsFontFamily)
                        ) {
                            Column(
                                modifier = itemModifier,
                                horizontalAlignment = when (lyricsTextPosition) {
                                    LyricsPosition.LEFT -> Alignment.Start
                                    LyricsPosition.CENTER -> Alignment.CenterHorizontally
                                    LyricsPosition.RIGHT -> Alignment.End
                                }
                            ) {
                        val isActiveLine = index == displayedCurrentLineIndex && isSynced &&
                            !hasPausedSeekPreview
                        val secondaryFontSize = (lyricsTextSize * 0.58f).coerceIn(12f, 21f).sp
                        val secondaryLineHeight = secondaryFontSize * 1.30f
                        val secondaryAlpha = if (romanizedText != null || translatedText != null) {
                            animateFloatAsState(
                                targetValue = if (isActiveLine) 0.76f else 0.57f,
                                animationSpec = if (!isVisible || isAppMinimized || languagePreparationPending)
                                    androidx.compose.animation.core.snap()
                                else tween(240, easing = CapsuleStandardEasing),
                                label = "lyricAuxiliaryInk",
                            ).value
                        } else 0.57f
                        // Distance/focus dimming lives on the row's single animated alpha layer.
                        // Keeping a second alpha in the text color caused a brief two-phase flash
                        // whenever a line changed from upcoming -> active -> passed.
                        val lineColor =
                            if (lyricsAnimationStyle == LyricsAnimationStyle.SLIDE &&
                                !hasPausedSeekPreview && index > displayedCurrentLineIndex
                            ) {
                                lyricsBaseColor.copy(alpha = SlideWordBaseAlpha)
                            } else {
                                lyricsBaseColor
                            }
                        val alignment = remember(lyricsTextPosition) {
                            when (lyricsTextPosition) {
                                LyricsPosition.LEFT -> TextAlign.Start
                                LyricsPosition.CENTER -> TextAlign.Center
                                LyricsPosition.RIGHT -> TextAlign.End
                            }
                        }

                        val effectiveAnimationStyle = lyricsAnimationStyle

                        val reduceMotionDuringScroll =
                            isSelectionModeActive ||
                                isManualScrolling ||
                                isReturningToSync ||
                                hasPausedSeekPreview || !isVisible || isAppMinimized || !isPlaying

                        /*
                         * Apple-style emphasis used to measure the glyphs at 96% and then enlarge
                         * that raster layer past 100% (1 / .96). On some Android renderers the
                         * offscreen Text layer keeps its original tight glyph bounds, so stems and
                         * bowls on letters such as Cyrillic п/р/б were shaved by a pixel while the
                         * layer grew. Render at the full font size instead and animate only from
                         * 96% -> 100%. The visual sizes are identical, but the layer never expands
                         * beyond the bitmap it was measured for.
                         */
                        val appleLayoutFontSize = lyricsTextSize.sp
                        val appleScaleTarget =
                            if (
                                effectiveAnimationStyle == LyricsAnimationStyle.APPLE &&
                                isActiveLine &&
                                !reduceMotionDuringScroll
                            ) {
                                1f
                            } else if (effectiveAnimationStyle == LyricsAnimationStyle.APPLE) {
                                0.96f
                            } else {
                                1f
                            }
                        val appleVisualScale by animateFloatAsState(
                            targetValue = appleScaleTarget,
                            animationSpec = if (!isVisible || isAppMinimized) androidx.compose.animation.core.snap()
                                else spring(dampingRatio = 1f, stiffness = 260f, visibilityThreshold = 0.001f),
                            label = "appleLyricScale",
                        )

                        if (effectiveAnimationStyle == LyricsAnimationStyle.KARAOKE) {
                            val isCjk = remember(displayItem.text) {
                                isChinese(displayItem.text) || isJapanese(displayItem.text) || isKorean(displayItem.text)
                            }

                            val wordsToRender = remember(displayItem.words, displayItem.text, displayItem.time, lines.size, index, displayIsRtl, isCjk) {
                                if (hasWordTimings && displayItem.words != null) {
                                    val baseWords = displayItem.words.filter { it.text.isNotBlank() }
                                    baseWords.flatMapIndexed { idx, word ->
                                        val prevText = baseWords.getOrNull(idx - 1)?.text
                                        val nextText = baseWords.getOrNull(idx + 1)?.text
                                        val includeSpace =
                                            if (isCjk) {
                                                // Add space at CJK↔Latin boundaries
                                                val currEdge = if (displayIsRtl) word.text.firstOrNull() else word.text.lastOrNull()
                                                val neighborEdge = if (displayIsRtl) prevText?.lastOrNull() else nextText?.firstOrNull()
                                                val neighbor = if (displayIsRtl) prevText else nextText
                                                currEdge != null && neighborEdge != null && neighbor != null &&
                                                    (currEdge.code < 0x3000 || neighborEdge.code < 0x3000) &&
                                                    shouldAppendWordSpace(
                                                        if (displayIsRtl) neighbor else word.text,
                                                        if (displayIsRtl) word.text else neighbor
                                                    )
                                            } else if (displayIsRtl) {
                                                prevText != null && shouldAppendWordSpace(prevText, word.text)
                                            } else {
                                                nextText != null && shouldAppendWordSpace(word.text, nextText)
                                            }

                                        val wordStartMs = (word.startTime * 1000).toLong()
                                        val wordEndMs = (word.endTime * 1000).toLong()
                                        val wordDuration = wordEndMs - wordStartMs

                                        if (isCjk && word.text.length > 3) {
                                            // Split long CJK phrases into individual characters for FlowRow wrapping
                                            // Short entries (1-3 chars) are kept intact — TTML already provides granular timing
                                            val chars = word.text.toList()
                                            chars.mapIndexed { charIdx, char ->
                                                val charStartMs = wordStartMs + (wordDuration * charIdx / chars.size)
                                                val charEndMs = wordStartMs + (wordDuration * (charIdx + 1) / chars.size)
                                                // Add space only at the last/first character boundary with next/prev word
                                                val charText = when {
                                                    includeSpace && !displayIsRtl && charIdx == chars.lastIndex -> "${char} "
                                                    includeSpace && displayIsRtl && charIdx == 0 -> " ${char}"
                                                    else -> char.toString()
                                                }
                                                Triple(charText, charStartMs to charEndMs, word.isBackground)
                                            }
                                        } else {
                                            val displayText = when {
                                                !includeSpace -> word.text
                                                displayIsRtl -> " ${word.text}"
                                                else -> "${word.text} "
                                            }
                                            listOf(Triple(
                                                displayText,
                                                wordStartMs to wordEndMs,
                                                word.isBackground,
                                            ))
                                        }
                                    }
                                } else {
                                    // Simulate word timings - cache this computation
                                    val nextLineTime = lines.getOrNull(index + 1)?.time ?: (displayItem.time + 5000L).coerceAtLeast(displayItem.time + 1000L)
                                    val lineDuration = (nextLineTime - displayItem.time).coerceAtLeast(100L)
                                    
                                    val splitWords = if (isCjk) {
                                        displayItem.text.map { it.toString() }
                                    } else {
                                        displayItem.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                                    }
                                    val lengths = splitWords.mapIndexed { idx, wordText ->
                                        val prevText = splitWords.getOrNull(idx - 1)
                                        val nextText = splitWords.getOrNull(idx + 1)
                                        val includeSpace =
                                            if (isCjk) {
                                                val currEdge = if (displayIsRtl) wordText.firstOrNull() else wordText.lastOrNull()
                                                val neighborEdge = if (displayIsRtl) prevText?.lastOrNull() else nextText?.firstOrNull()
                                                val neighbor = if (displayIsRtl) prevText else nextText
                                                currEdge != null && neighborEdge != null && neighbor != null &&
                                                    (currEdge.code < 0x3000 || neighborEdge.code < 0x3000) &&
                                                    shouldAppendWordSpace(
                                                        if (displayIsRtl) neighbor else wordText,
                                                        if (displayIsRtl) wordText else neighbor
                                                    )
                                            } else if (displayIsRtl) {
                                                prevText != null && shouldAppendWordSpace(prevText, wordText)
                                            } else {
                                                nextText != null && shouldAppendWordSpace(wordText, nextText)
                                            }
                                        wordText.length + if (includeSpace) 1 else 0
                                    }
                                    val totalLength = lengths.sum().coerceAtLeast(1)
                                    
                                    var currentOffset = 0L
                                    splitWords.mapIndexed { idx, wordText ->
                                        val wordDuration = (lineDuration * (lengths[idx].toDouble() / totalLength)).toLong()
                                        
                                        val startTime = displayItem.time + currentOffset
                                        val endTime = startTime + wordDuration
                                        currentOffset += wordDuration
                                        
                                        val prevText = splitWords.getOrNull(idx - 1)
                                        val nextText = splitWords.getOrNull(idx + 1)
                                        val includeSpace =
                                            if (isCjk) {
                                                val currEdge = if (displayIsRtl) wordText.firstOrNull() else wordText.lastOrNull()
                                                val neighborEdge = if (displayIsRtl) prevText?.lastOrNull() else nextText?.firstOrNull()
                                                val neighbor = if (displayIsRtl) prevText else nextText
                                                currEdge != null && neighborEdge != null && neighbor != null &&
                                                    (currEdge.code < 0x3000 || neighborEdge.code < 0x3000) &&
                                                    shouldAppendWordSpace(
                                                        if (displayIsRtl) neighbor else wordText,
                                                        if (displayIsRtl) wordText else neighbor
                                                    )
                                            } else if (displayIsRtl) {
                                                prevText != null && shouldAppendWordSpace(prevText, wordText)
                                            } else {
                                                nextText != null && shouldAppendWordSpace(wordText, nextText)
                                            }
                                        val displayText =
                                            when {
                                                !includeSpace -> wordText
                                                displayIsRtl -> " $wordText"
                                                else -> "$wordText "
                                            }
                                        
                                        Triple(displayText, startTime to endTime, false)
                                    }
                                }
                            }

                            val horizontalSpacing = 0.dp // Reduced to 0dp, relying on padding and text spaces
                            val karaokeCurrentTimeProvider: () -> Long = {
                                when {
                                    isActiveLine -> currentPlaybackPosition
                                    index < displayedCurrentLineIndex -> Long.MAX_VALUE
                                    else -> Long.MIN_VALUE
                                }
                            }

                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp), 
                                horizontalArrangement = when (lyricsTextPosition) {
                                    LyricsPosition.LEFT -> Arrangement.spacedBy(horizontalSpacing, Alignment.Start)
                                    LyricsPosition.CENTER -> Arrangement.spacedBy(horizontalSpacing, Alignment.CenterHorizontally)
                                    LyricsPosition.RIGHT -> Arrangement.spacedBy(horizontalSpacing, Alignment.End)
                                },
                                verticalArrangement = Arrangement.spacedBy(verticalLineSpacing),
                            ) {
                                wordsToRender.forEach { (text, timings, isBg) ->
                                    val (wordStartMs, wordEndMs) = timings
                                    
                                    KaraokeWord(
                                        text = text,
                                        startTime = wordStartMs,
                                        endTime = wordEndMs,
                                        currentTimeProvider = karaokeCurrentTimeProvider,
                                        isRtl = displayIsRtl,
                                        fontSize = lyricsTextSize.sp,
                                        textColor = lyricsBaseColor,
                                        inactiveAlpha = KaraokeWordBaseAlpha,
                                        fontWeight = FontWeight.Bold,
                                        isBackground = isBg,
                                        nudgeEnabled = isActiveLine && !reduceMotionDuringScroll,
                                    )
                                }
                            }
                        } else if (effectiveAnimationStyle == LyricsAnimationStyle.ARCHIVE_TUNE || effectiveAnimationStyle == LyricsAnimationStyle.BRACCATO) {
                            if (hasWordTimings && displayItem.words != null) {
                                val archiveTuneMaxFontSize = lyricsTextSize.sp
                                FlowRow(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                    horizontalArrangement =
                                        when (lyricsTextPosition) {
                                            LyricsPosition.LEFT -> Arrangement.Start
                                            LyricsPosition.CENTER -> Arrangement.Center
                                            LyricsPosition.RIGHT -> Arrangement.End
                                        },
                                    verticalArrangement = Arrangement.spacedBy(verticalLineSpacing),
                                ) {
                                    displayItem.words.forEachIndexed { wordIndex, word ->
                                        val nextText = displayItem.words.getOrNull(wordIndex + 1)?.text
                                        val displayText =
                                            if (
                                                nextText != null &&
                                                shouldAppendWordSpace(word.text, nextText)
                                            ) {
                                                if (displayIsRtl) " ${word.text}" else "${word.text} "
                                            } else {
                                                word.text
                                            }

                                        if (effectiveAnimationStyle == LyricsAnimationStyle.BRACCATO) {
                                            BraccatoWord(
                                                text = displayText,
                                                startTime = (word.startTime * 1000).toLong(),
                                                endTime = (word.endTime * 1000).toLong(),
                                                playbackPosition = playbackPositionState,
                                                isRtl = displayIsRtl,
                                                fontSize = archiveTuneMaxFontSize,
                                                textColor = lyricsBaseColor,
                                                isBackground = word.isBackground,
                                                activeLine = isActiveLine,
                                                motionEnabled = isActiveLine && !reduceMotionDuringScroll,
                                                passedLine = index < displayedCurrentLineIndex,
                                            )
                                        } else ArchiveTuneWord(
                                            text = displayText,
                                            startTime = (word.startTime * 1000).toLong(),
                                            endTime = (word.endTime * 1000).toLong(),
                                            playbackPosition = playbackPositionState,
                                            isRtl = displayIsRtl,
                                            fontSize = archiveTuneMaxFontSize,
                                            textColor = lyricsBaseColor,
                                            isBackground = word.isBackground,
                                            lineFocus = archiveLineFocus,
                                            activeLine = isActiveLine,
                                            motionEnabled = isActiveLine && !reduceMotionDuringScroll,
                                            // Keep the old line's reveal layer alive during the
                                            // focus tail without subscribing every visible line to
                                            // the playback clock.
                                            releaseCompleted = !isActiveLine && index < displayedCurrentLineIndex,
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = displayItem.text,
                                    fontSize = lyricsTextSize.sp * 0.96f,
                                    color = if (isActiveLine) lyricsBaseColor else lineColor,
                                    textAlign = alignment,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                                )
                            }
                        } else if (hasWordTimings && displayItem.words != null && effectiveAnimationStyle == LyricsAnimationStyle.APPLE) {
                            val styledText = buildAnnotatedString {
                                displayItem.words.forEachIndexed { wordIndex, word ->
                                    val wordStartMs = (word.startTime * 1000).toLong()
                                    val wordEndMs = (word.endTime * 1000).toLong()
                                    val wordDuration = wordEndMs - wordStartMs

                                    val isWordActive = isActiveLine && currentPlaybackPosition >= wordStartMs && currentPlaybackPosition <= wordEndMs
                                    val hasWordPassed = isActiveLine && currentPlaybackPosition > wordEndMs

                                    val transitionProgress = when {
                                        !isActiveLine -> 0f
                                        hasWordPassed -> 1f
                                        isWordActive && wordDuration > 0 -> {
                                            val elapsed = currentPlaybackPosition - wordStartMs

                                            val linear = (elapsed.toFloat() / wordDuration).coerceIn(0f, 1f)

                                            linear * linear * (3f - 2f * linear) 
                                        }
                                        else -> 0f
                                    }

                                    val wordAlpha = when {
                                        !isActiveLine && index < displayedCurrentLineIndex ->
                                            1f
                                        !isActiveLine -> AppleWordBaseAlpha
                                        hasWordPassed -> 1f
                                        isWordActive -> lyricFillAlpha(AppleWordBaseAlpha, transitionProgress)
                                        else -> AppleWordBaseAlpha
                                    }

                                    // Apply background vocal styling
                                    val effectiveAlpha = if (word.isBackground) wordAlpha * 0.6f else wordAlpha
                                    val wordColor = lyricsBaseColor.copy(alpha = effectiveAlpha)

                                    val wordWeight = FontWeight.Bold

                                    withStyle(
                                        style = SpanStyle(
                                            color = wordColor,
                                            fontWeight = wordWeight,
                                            fontSize = if (word.isBackground) appleLayoutFontSize * 0.7f else TextUnit.Unspecified
                                        )
                                    ) {
                                        append(word.text)
                                    }

                                    if (wordIndex < displayItem.words.size - 1) {
                                        append(" ")
                                    }
                                }
                            }

                            Text(
                                text = styledText,
                                fontSize = appleLayoutFontSize,
                                textAlign = alignment,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                                modifier =
                                    Modifier
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .graphicsLayer {
                                            clip = false
                                            scaleX = appleVisualScale
                                            scaleY = appleVisualScale
                                        },
                            )
                        } else if (hasWordTimings && displayItem.words != null && effectiveAnimationStyle == LyricsAnimationStyle.FADE) {
                            /*
                             * Keep one typography/layout path for the whole lifetime of the row.
                             * The old implementation swapped inactive Medium plain Text for active
                             * Bold annotated Text, so glyph widths and wrapping could change at the
                             * exact moment the line became current.
                             */
                            val styledText =
                                buildAnnotatedString {
                                    displayItem.words.forEachIndexed { wordIndex, word ->
                                        val wordStartMs = (word.startTime * 1000).toLong()
                                        val wordEndMs = (word.endTime * 1000).toLong()
                                        val wordDuration = (wordEndMs - wordStartMs).coerceAtLeast(1L)

                                        val isWordActive =
                                            isActiveLine &&
                                                !reduceMotionDuringScroll &&
                                                currentPlaybackPosition in wordStartMs..wordEndMs
                                        val hasWordPassed =
                                            isActiveLine &&
                                                currentPlaybackPosition > wordEndMs

                                        val fadeProgress =
                                            when {
                                                hasWordPassed -> 1f
                                                isWordActive -> {
                                                    val linear =
                                                        (
                                                            (currentPlaybackPosition - wordStartMs)
                                                                .toFloat() /
                                                                wordDuration.toFloat()
                                                        ).coerceIn(0f, 1f)
                                                    linear * linear * (3f - 2f * linear)
                                                }
                                                else -> 0f
                                            }

                                        val wordAlpha =
                                            when {
                                                !isActiveLine &&
                                                    index < displayedCurrentLineIndex ->
                                                    1f
                                                !isActiveLine -> FadeWordBaseAlpha
                                                reduceMotionDuringScroll -> FadeWordBaseAlpha
                                                else -> lyricFillAlpha(FadeWordBaseAlpha, fadeProgress)
                                            }
                                        val effectiveAlpha =
                                            if (word.isBackground) wordAlpha * 0.6f else wordAlpha

                                        withStyle(
                                            style =
                                                SpanStyle(
                                                    color =
                                                        lyricsBaseColor.copy(
                                                            alpha = effectiveAlpha,
                                                        ),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize =
                                                        if (word.isBackground) {
                                                            lyricsTextSize.sp * 0.85f
                                                        } else {
                                                            TextUnit.Unspecified
                                                        },
                                                ),
                                        ) {
                                            append(word.text)
                                        }

                                        if (wordIndex < displayItem.words.size - 1) append(" ")
                                    }
                                }

                            Text(
                                text = styledText,
                                fontSize = lyricsTextSize.sp,
                                textAlign = alignment,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                            )
                        } else if (hasWordTimings && displayItem.words != null && effectiveAnimationStyle == LyricsAnimationStyle.GLOW) {
                            /*
                             * Same measured text in active/inactive states. Glow is paint-only now:
                             * no Medium -> Bold layout swap when focus changes.
                             */
                            val styledText =
                                buildAnnotatedString {
                                    displayItem.words.forEachIndexed { wordIndex, word ->
                                        val wordStartMs = (word.startTime * 1000).toLong()
                                        val wordEndMs = (word.endTime * 1000).toLong()
                                        val wordDuration = (wordEndMs - wordStartMs).coerceAtLeast(1L)

                                        val isWordActive =
                                            isActiveLine &&
                                                !reduceMotionDuringScroll &&
                                                currentPlaybackPosition in wordStartMs..wordEndMs
                                        val hasWordPassed =
                                            isActiveLine &&
                                                currentPlaybackPosition > wordEndMs

                                        val fillProgress =
                                            when {
                                                hasWordPassed -> 1f
                                                isWordActive -> {
                                                    val linear =
                                                        (
                                                            (currentPlaybackPosition - wordStartMs)
                                                                .toFloat() /
                                                                wordDuration.toFloat()
                                                        ).coerceIn(0f, 1f)
                                                    linear * linear * (3f - 2f * linear)
                                                }
                                                else -> 0f
                                            }

                                        val brightness =
                                            when {
                                                !isActiveLine &&
                                                    index < displayedCurrentLineIndex ->
                                                    1f
                                                !isActiveLine -> GlowWordBaseAlpha
                                                reduceMotionDuringScroll -> GlowWordBaseAlpha
                                                isWordActive || hasWordPassed ->
                                                    lyricFillAlpha(GlowWordBaseAlpha, fillProgress)
                                                else -> GlowWordBaseAlpha
                                            }
                                        val effectiveAlpha =
                                            if (word.isBackground) brightness * 0.6f else brightness

                                        // Keep the expensive blur only on the word that is actually
                                        // moving. Completed words stay bright but do not carry a
                                        // shadow that would disappear abruptly at line hand-off.
                                        val glowIntensity = fillProgress * fillProgress
                                        val wordShadow =
                                            if (isWordActive && glowIntensity > 0.05f) {
                                                val floatAmount =
                                                    sin(fillProgress * Math.PI).toFloat() * 0.5f
                                                Shadow(
                                                    color =
                                                        lyricsGlowColor.copy(
                                                            alpha =
                                                                if (hasRomanization) {
                                                                    0.55f + (0.25f * glowIntensity)
                                                                } else {
                                                                    0.45f + (0.25f * glowIntensity)
                                                                },
                                                        ),
                                                    offset = Offset(0f, -floatAmount),
                                                    blurRadius =
                                                        if (hasRomanization) {
                                                            16f + (8f * glowIntensity)
                                                        } else {
                                                            13f + (8f * glowIntensity)
                                                        },
                                                )
                                            } else {
                                                null
                                            }

                                        withStyle(
                                            style =
                                                SpanStyle(
                                                    color =
                                                        lyricsBaseColor.copy(
                                                            alpha = effectiveAlpha,
                                                        ),
                                                    fontWeight = FontWeight.Bold,
                                                    shadow = wordShadow,
                                                    fontSize =
                                                        if (word.isBackground) {
                                                            lyricsTextSize.sp * 0.7f
                                                        } else {
                                                            TextUnit.Unspecified
                                                        },
                                                ),
                                        ) {
                                            append(word.text)
                                        }

                                        if (wordIndex < displayItem.words.size - 1) append(" ")
                                    }
                                }

                            Text(
                                text = styledText,
                                fontSize = lyricsTextSize.sp,
                                textAlign = alignment,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                            )
                        } else if (hasWordTimings && displayItem.words != null && effectiveAnimationStyle == LyricsAnimationStyle.SLIDE) {
                            val firstWordStartMs =
                                (displayItem.words.firstOrNull()?.startTime?.times(1000))?.toLong() ?: 0L
                            val lastWordEndMs =
                                (displayItem.words.lastOrNull()?.endTime?.times(1000))?.toLong() ?: 0L
                            val lineDuration = (lastWordEndMs - firstWordStartMs).coerceAtLeast(1L)
                            val isLineActive =
                                isActiveLine &&
                                    !reduceMotionDuringScroll &&
                                    currentPlaybackPosition in firstWordStartMs..lastWordEndMs
                            val hasLinePassed =
                                isActiveLine &&
                                    currentPlaybackPosition > lastWordEndMs

                            val fillProgress =
                                when {
                                    hasLinePassed -> 1f
                                    isLineActive -> {
                                        (
                                            (currentPlaybackPosition - firstWordStartMs).toFloat() /
                                                lineDuration.toFloat()
                                        ).coerceIn(0f, 1f)
                                    }
                                    else -> 0f
                                }

                            val styledText =
                                buildAnnotatedString {
                                    val stableStyle =
                                        when {
                                            isLineActive -> {
                                                SpanStyle(
                                                    brush =
                                                        rtlAwareHorizontalGradient(
                                                            isRtl = displayIsRtl,
                                                            0.0f to lyricsBaseColor,
                                                            (fillProgress * 0.95f)
                                                                .coerceIn(0f, 1f) to lyricsBaseColor,
                                                            fillProgress to
                                                                lyricsBaseColor.copy(alpha = 0.9f),
                                                            (fillProgress + 0.02f)
                                                                .coerceIn(0f, 1f) to
                                                                lyricsBaseColor.copy(alpha = SlideWordBaseAlpha),
                                                            (fillProgress + 0.08f)
                                                                .coerceIn(0f, 1f) to
                                                                lyricsBaseColor.copy(alpha = SlideWordBaseAlpha),
                                                            1.0f to
                                                                lyricsBaseColor.copy(alpha = SlideWordBaseAlpha),
                                                        ),
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                            !isActiveLine &&
                                                index < displayedCurrentLineIndex ->
                                                SpanStyle(
                                                    color =
                                                        lyricsBaseColor.copy(
                                                            alpha =
                                                                1f,
                                                        ),
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            hasLinePassed ->
                                                SpanStyle(
                                                    color = lyricsBaseColor,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            else ->
                                                SpanStyle(
                                                    color =
                                                        if (isActiveLine) {
                                                            lyricsBaseColor.copy(alpha = SlideWordBaseAlpha)
                                                        } else {
                                                            lineColor
                                                        },
                                                    fontWeight = FontWeight.Bold,
                                                )
                                        }

                                    withStyle(stableStyle) {
                                        append(displayItem.text)
                                    }
                                }

                            Text(
                                text = styledText,
                                fontSize = lyricsTextSize.sp,
                                textAlign = alignment,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                            )
                        } else if (hasWordTimings && displayItem.words != null && effectiveAnimationStyle == LyricsAnimationStyle.KARAOKE) {
                            val styledText = buildAnnotatedString {
                                displayItem.words.forEachIndexed { wordIndex, word ->
                                    val wordStartMs = (word.startTime * 1000).toLong()
                                    val wordEndMs = (word.endTime * 1000).toLong()
                                    val wordDuration = (wordEndMs - wordStartMs).coerceAtLeast(1L)

                                    val isWordActive = isActiveLine && currentPlaybackPosition >= wordStartMs && currentPlaybackPosition < wordEndMs
                                    val hasWordPassed = (isActiveLine && currentPlaybackPosition >= wordEndMs) || (!isActiveLine && index < displayedCurrentLineIndex)
                                    val isUpcoming = isActiveLine && currentPlaybackPosition < wordStartMs

                                    if (isWordActive && wordDuration > 0) {
                                        val timeElapsed = currentPlaybackPosition - wordStartMs
                                        val linearProgress = (timeElapsed.toFloat() / wordDuration.toFloat()).coerceIn(0f, 1f)
                                        
                                        val fillProgress = linearProgress * linearProgress * (3f - 2f * linearProgress)
                                        
                                        val breatheCycleDuration = wordDuration.toFloat().coerceIn(400f, 2000f)
                                        val breathePhase = (timeElapsed % breatheCycleDuration) / breatheCycleDuration
                                        val breatheEffect = (sin(breathePhase * Math.PI.toFloat()) * 0.05f).coerceIn(0f, 0.05f)
                                        
                                        val glowIntensity = (fillProgress + breatheEffect).coerceIn(0f, 1.0f)

                                        val wordBrush = rtlAwareHorizontalGradient(
                                            isRtl = displayIsRtl,
                                            0.0f to lyricsBaseColor,
                                            (fillProgress * 0.85f).coerceIn(0f, 0.99f) to lyricsBaseColor,
                                            fillProgress.coerceIn(0.01f, 0.99f) to lyricsBaseColor.copy(alpha = 0.85f),
                                            (fillProgress + 0.02f).coerceIn(0.01f, 1f) to lyricsBaseColor.copy(alpha = 0.45f),
                                            (fillProgress + 0.08f).coerceIn(0.01f, 1f) to lyricsBaseColor.copy(alpha = 0.3f),
                                            1.0f to lyricsBaseColor.copy(alpha = 0.3f)
                                        )

                                        withStyle(
                                            style = SpanStyle(
                                                brush = wordBrush,
                                                fontWeight = FontWeight.Bold
                                            )
                                        ) {
                                            append(word.text)
                                        }
                                    } else if (hasWordPassed) {
                                        withStyle(
                                            style = SpanStyle(
                                                color =
                                                    lyricsBaseColor.copy(
                                                        alpha =
                                                            if (!isActiveLine) {
                                                                1f
                                                            } else {
                                                                1f
                                                            },
                                                    ),
                                                fontWeight = FontWeight.Bold
                                            )
                                        ) {
                                            append(word.text)
                                        }
                                    } else if (isUpcoming && isActiveLine) {
                                        withStyle(
                                            style = SpanStyle(
                                                color = lyricsBaseColor.copy(alpha = 0.3f),
                                                fontWeight = FontWeight.Bold
                                            )
                                        ) {
                                            append(word.text)
                                        }
                                    } else {
                                        val wordColor = if (!isActiveLine) lineColor else lyricsBaseColor.copy(alpha = 0.3f)

                                        withStyle(
                                            style = SpanStyle(
                                                color = wordColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        ) {
                                            append(word.text)
                                        }
                                    }

                                    if (wordIndex < displayItem.words.size - 1) {
                                        append(" ")
                                    }
                                }
                            }

                            Text(
                                text = styledText,
                                fontSize = lyricsTextSize.sp,
                                textAlign = alignment,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp
                            )
                        } else if (hasWordTimings && displayItem.words != null && effectiveAnimationStyle == LyricsAnimationStyle.APPLE) {

                            val styledText = buildAnnotatedString {
                                displayItem.words.forEachIndexed { wordIndex, word ->
                                    val wordStartMs = (word.startTime * 1000).toLong()
                                    val wordEndMs = (word.endTime * 1000).toLong()
                                    val wordDuration = wordEndMs - wordStartMs

                                    val isWordActive = isActiveLine && currentPlaybackPosition >= wordStartMs && currentPlaybackPosition < wordEndMs
                                    val hasWordPassed = (isActiveLine && currentPlaybackPosition >= wordEndMs) || (!isActiveLine && index < displayedCurrentLineIndex)

                                    val rawProgress = if (isWordActive && wordDuration > 0) {
                                        val elapsed = currentPlaybackPosition - wordStartMs
                                        (elapsed.toFloat() / wordDuration).coerceIn(0f, 1f)
                                    } else if (hasWordPassed) {
                                        1f
                                    } else {
                                        0f
                                    }

                                    val smoothProgress = rawProgress * rawProgress * (3f - 2f * rawProgress)

                                    val wordAlpha = when {
                                        !isActiveLine && index < displayedCurrentLineIndex ->
                                            1f
                                        !isActiveLine -> 0.55f
                                        hasWordPassed -> 1f
                                        isWordActive -> 0.55f + (0.45f * smoothProgress)
                                        else -> 0.35f
                                    }

                                    val wordColor = lyricsBaseColor.copy(alpha = wordAlpha)

                                    val wordWeight = FontWeight.Bold

                                    withStyle(
                                        style = SpanStyle(
                                            color = wordColor,
                                            fontWeight = wordWeight
                                        )
                                    ) {
                                        append(word.text)
                                    }

                                    if (wordIndex < displayItem.words.size - 1) {
                                        append(" ")
                                    }
                                }
                            }

                            Text(
                                text = styledText,
                                fontSize = appleLayoutFontSize,
                                textAlign = alignment,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                                modifier =
                                    Modifier
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .graphicsLayer {
                                            clip = false
                                            scaleX = appleVisualScale
                                            scaleY = appleVisualScale
                                        },
                            )
                        } else if (isActiveLine && effectiveAnimationStyle == LyricsAnimationStyle.GLOW && !reduceMotionDuringScroll) {

                            val styledText = buildAnnotatedString {
                                withStyle(
                                    style = SpanStyle(
                                        shadow = Shadow(
                                            color = lyricsGlowColor.copy(alpha = if (hasRomanization) 0.9f else 0.8f),
                                            offset = Offset(0f, 0f),
                                            blurRadius = if (hasRomanization) 36f else 30f
                                        )
                                    )
                                ) {
                                    append(displayItem.text)
                                }
                            }

                            Text(
                                text = styledText,
                                fontSize = lyricsTextSize.sp,
                                color = lyricsBaseColor,
                                textAlign = alignment,
                                fontWeight = FontWeight.Bold,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp
                            )
                        } else if (isActiveLine && effectiveAnimationStyle == LyricsAnimationStyle.SLIDE && !reduceMotionDuringScroll) {

                            val fillProgress = remember { Animatable(0f) }

                            LaunchedEffect(index) {
                                fillProgress.snapTo(0f)
                                fillProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(
                                        durationMillis = 1200,
                                        easing = CapsuleStandardEasing
                                    )
                                )
                            }

                            val fill = fillProgress.value

                            val slideBrush = rtlAwareHorizontalGradient(
                                isRtl = displayIsRtl,
                                0.0f to lyricsBaseColor.copy(alpha = SlideWordBaseAlpha),
                                (fill * 0.7f).coerceIn(0f, 1f) to lyricsBaseColor.copy(alpha = 0.9f),
                                fill to lyricsBaseColor,
                                (fill + 0.1f).coerceIn(0f, 1f) to lyricsBaseColor.copy(alpha = 0.7f),
                                1.0f to lyricsBaseColor.copy(alpha = if (fill >= 1f) 1f else SlideWordBaseAlpha)
                            )

                            val styledText = buildAnnotatedString {
                                withStyle(
                                    style = SpanStyle(
                                        brush = slideBrush
                                    )
                                ) {
                                    append(displayItem.text)
                                }
                            }

                            Text(
                                text = styledText,
                                fontSize = lyricsTextSize.sp,
                                textAlign = alignment,
                                fontWeight = FontWeight.Bold,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                                modifier = Modifier
                            )
                        } else if (isActiveLine && effectiveAnimationStyle == LyricsAnimationStyle.APPLE && !reduceMotionDuringScroll) {

                            val styledText = if (displayItem.words != null) {
                                buildAnnotatedString {
                                    displayItem.words.forEachIndexed { idx, word ->
                                        if (word.isBackground) {
                                            withStyle(SpanStyle(fontSize = appleLayoutFontSize * 0.7f)) {
                                                append(word.text)
                                            }
                                        } else {
                                            append(word.text)
                                        }
                                        if (idx < displayItem.words.size - 1) append(" ")
                                    }
                                }
                            } else AnnotatedString(displayItem.text)

                            Text(
                                text = styledText,
                                fontSize = appleLayoutFontSize,
                                color = lyricsBaseColor,
                                textAlign = alignment,
                                fontWeight = FontWeight.Bold,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                                modifier =
                                    Modifier
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .graphicsLayer {
                                            clip = false
                                            scaleX = appleVisualScale
                                            scaleY = appleVisualScale
                                        },
                            )
                        } else {

                            val styledText = if (displayItem.words != null) {
                                buildAnnotatedString {
                                    displayItem.words.forEachIndexed { idx, word ->
                                        if (word.isBackground) {
                                            withStyle(SpanStyle(fontSize = lyricsTextSize.sp * 0.7f)) {
                                                append(word.text)
                                            }
                                        } else {
                                            append(word.text)
                                        }
                                        if (idx < displayItem.words.size - 1) append(" ")
                                    }
                                }
                            } else AnnotatedString(displayItem.text)

                            Text(
                                text = styledText,
                                fontSize = lyricsTextSize.sp,
                                color = lineColor,
                                textAlign = alignment,
                                fontWeight = FontWeight.Bold,
                                lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
                                modifier = Modifier
                            )
                        }
                        if (primaryAuxiliary != null) {
                            Text(
                                text = item.text,
                                fontSize = secondaryFontSize,
                                lineHeight = secondaryLineHeight,
                                color = lyricsBaseColor.copy(alpha = secondaryAlpha),
                                textAlign = alignment,
                                fontWeight = FontWeight.Medium,
                                style = LocalTextStyle.current.copy(
                                    textDirection = if (lineIsRtl) TextDirection.Rtl else TextDirection.Ltr,
                                ),
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        if (russianReading || romanizeJapaneseLyrics || romanizeKoreanLyrics) {

                            val romanizedFontSize = secondaryFontSize
                            romanizedText?.takeUnless { languageOrder == LyricLanguageOrder.PRONUNCIATION && primaryAuxiliary != null }?.let { romanized ->

                                if (primaryAuxiliary == null && !russianReading && hasWordTimings && item.words != null && item.words.isNotEmpty() && isActiveLine && effectiveAnimationStyle != LyricsAnimationStyle.NONE && !reduceMotionDuringScroll) {

                                    val romanizedWords = remember(romanized) { romanized.split(" ") }
                                    val mainWords = item.words

                                    val romanizedStyledText = buildAnnotatedString {
                                        romanizedWords.forEachIndexed { romIndex, romWord ->

                                            val wordIndex = (romIndex.toFloat() / romanizedWords.size * mainWords.size).toInt().coerceIn(0, mainWords.size - 1)
                                            val word = mainWords.getOrNull(wordIndex)

                                            if (word != null) {
                                                val wordStartMs = (word.startTime * 1000).toLong()
                                                val wordEndMs = (word.endTime * 1000).toLong()
                                                val wordDuration = wordEndMs - wordStartMs
                                                val isWordActive = currentPlaybackPosition in wordStartMs..wordEndMs
                                                val hasWordPassed = currentPlaybackPosition > wordEndMs

                                                when (effectiveAnimationStyle) {
                                                    LyricsAnimationStyle.APPLE,
                                                    LyricsAnimationStyle.KARAOKE,
                                                    LyricsAnimationStyle.ARCHIVE_TUNE,
                                                    LyricsAnimationStyle.BRACCATO -> {
                                                        val rawProgress = if (isWordActive && wordDuration > 0) {
                                                            val elapsed = currentPlaybackPosition - wordStartMs
                                                            (elapsed.toFloat() / wordDuration).coerceIn(0f, 1f)
                                                        } else if (hasWordPassed) {
                                                            1f
                                                        } else {
                                                            0f
                                                        }
                                                        val smoothProgress = rawProgress * rawProgress * (3f - 2f * rawProgress)

                                                        val romAlpha = when {
                                                            hasWordPassed -> 0.8f
                                                            isWordActive -> lyricFillAlpha(RomanizedWordBaseAlpha, smoothProgress, 0.8f)
                                                            else -> RomanizedWordBaseAlpha
                                                        }

                                                        withStyle(
                                                            style = SpanStyle(
                                                                color = lyricsBaseColor.copy(alpha = romAlpha),
                                                                fontWeight = FontWeight.Medium
                                                            )
                                                        ) {
                                                            append(romWord)
                                                        }
                                                    }
                                                    LyricsAnimationStyle.FADE -> {
                                                        val fadeProgress = if (isWordActive && wordDuration > 0) {
                                                            val timeElapsed = currentPlaybackPosition - wordStartMs
                                                            (timeElapsed.toFloat() / wordDuration.toFloat()).coerceIn(0f, 1f)
                                                        } else if (hasWordPassed) {
                                                            1f
                                                        } else {
                                                            0f
                                                        }
                                                        val romAlpha = lyricFillAlpha(RomanizedWordBaseAlpha, fadeProgress, 0.8f)

                                                        withStyle(
                                                            style = SpanStyle(
                                                                color = lyricsBaseColor.copy(alpha = romAlpha),
                                                                fontWeight = FontWeight.Medium
                                                            )
                                                        ) {
                                                            append(romWord)
                                                        }
                                                    }
                                                    LyricsAnimationStyle.SLIDE -> {
                                                        if (isWordActive && wordDuration > 0) {
                                                            val timeElapsed = currentPlaybackPosition - wordStartMs
                                                            val fillProgress = (timeElapsed.toFloat() / wordDuration.toFloat()).coerceIn(0f, 1f)

                                                            val romBrush = rtlAwareHorizontalGradient(
                                                                isRtl = lineIsRtl,
                                                                0.0f to lyricsBaseColor.copy(alpha = 0.8f),
                                                                (fillProgress * 0.95f).coerceIn(0f, 1f) to lyricsBaseColor.copy(alpha = 0.8f),
                                                                fillProgress to lyricsBaseColor.copy(alpha = 0.5f),
                                                                (fillProgress + 0.05f).coerceIn(0f, 1f) to lyricsBaseColor.copy(alpha = RomanizedWordBaseAlpha),
                                                                1.0f to lyricsBaseColor.copy(alpha = RomanizedWordBaseAlpha)
                                                            )

                                                            withStyle(
                                                                style = SpanStyle(
                                                                    brush = romBrush,
                                                                    fontWeight = FontWeight.Medium
                                                                )
                                                            ) {
                                                                append(romWord)
                                                            }
                                                        } else {
                                                            val romColor = when {
                                                                hasWordPassed -> lyricsBaseColor.copy(alpha = 0.7f)
                                                                else -> lyricsBaseColor.copy(alpha = RomanizedWordBaseAlpha)
                                                            }
                                                            withStyle(
                                                                style = SpanStyle(
                                                                    color = romColor,
                                                                    fontWeight = FontWeight.Medium
                                                                )
                                                            ) {
                                                                append(romWord)
                                                            }
                                                        }
                                                    }
                                                    LyricsAnimationStyle.GLOW -> {
                                                        val fillProgress = if (isWordActive && wordDuration > 0) {
                                                            val timeElapsed = currentPlaybackPosition - wordStartMs
                                                            (timeElapsed.toFloat() / wordDuration.toFloat()).coerceIn(0f, 1f)
                                                        } else if (hasWordPassed) {
                                                            1f
                                                        } else {
                                                            0f
                                                        }

                                                        val romAlpha = lyricFillAlpha(RomanizedWordBaseAlpha, fillProgress, 0.8f)
                                                        val romShadow = if (isWordActive && fillProgress > 0.05f) {
                                                            Shadow(
                                                                color = lyricsGlowColor.copy(alpha = 0.5f * fillProgress),
                                                                offset = Offset.Zero,
                                                                blurRadius = 10f * fillProgress
                                                            )
                                                        } else null

                                                        withStyle(
                                                            style = SpanStyle(
                                                                color = lyricsBaseColor.copy(alpha = romAlpha),
                                                                fontWeight = FontWeight.Medium,
                                                                shadow = romShadow
                                                            )
                                                        ) {
                                                            append(romWord)
                                                        }
                                                    }
                                                    else -> {

                                                        val romColor = when {
                                                            !isActiveLine -> lyricsBaseColor.copy(alpha = 0.5f)
                                                            isWordActive -> lyricsBaseColor.copy(alpha = 0.8f)
                                                            hasWordPassed -> lyricsBaseColor.copy(alpha = 0.7f)
                                                            else -> lyricsBaseColor.copy(alpha = RomanizedWordBaseAlpha)
                                                        }

                                                        withStyle(
                                                            style = SpanStyle(
                                                                color = romColor,
                                                                fontWeight = FontWeight.Medium
                                                            )
                                                        ) {
                                                            append(romWord)
                                                        }
                                                    }
                                                }
                                            } else {
                                                withStyle(
                                                    style = SpanStyle(
                                                        color = lyricsBaseColor.copy(alpha = 0.5f),
                                                        fontWeight = FontWeight.Normal
                                                    )
                                                ) {
                                                    append(romWord)
                                                }
                                            }

                                            if (romIndex < romanizedWords.size - 1) {
                                                append(" ")
                                            }
                                        }
                                    }

                                    Text(
                                        text = romanizedStyledText,
                                        fontSize = romanizedFontSize,
                                        lineHeight = secondaryLineHeight,
                                        textAlign = when (lyricsTextPosition) {
                                            LyricsPosition.LEFT -> TextAlign.Start
                                            LyricsPosition.CENTER -> TextAlign.Center
                                            LyricsPosition.RIGHT -> TextAlign.End
                                        },
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                } else {

                                    Text(
                                        text = romanized,
                                        fontSize = romanizedFontSize,
                                        lineHeight = secondaryLineHeight,
                                        color = lyricsBaseColor.copy(alpha = secondaryAlpha),
                                        style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                                        textAlign = when (lyricsTextPosition) {
                                            LyricsPosition.LEFT -> TextAlign.Start
                                            LyricsPosition.CENTER -> TextAlign.Center
                                            LyricsPosition.RIGHT -> TextAlign.End
                                        },
                                        fontWeight = FontWeight.Normal,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                            }
                        translatedText?.takeUnless { languageOrder == LyricLanguageOrder.TRANSLATION && primaryAuxiliary != null }?.let { translation ->
                            Text(
                                text = translation,
                                fontSize = secondaryFontSize,
                                lineHeight = secondaryLineHeight,
                                color = lyricsBaseColor.copy(alpha = secondaryAlpha),
                                style = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                                textAlign = when (lyricsTextPosition) {
                                    LyricsPosition.LEFT -> TextAlign.Start
                                    LyricsPosition.CENTER -> TextAlign.Center
                                    LyricsPosition.RIGHT -> TextAlign.End
                                },
                                fontWeight = FontWeight.Normal,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        }
                    }
                    }
                }
            }
        }

            if (mlKitLocal && russianTranslation && translationPrepared && hasDisplayableLyrics) {
                Text(
                    text = stringResource(R.string.lyrics_mlkit_attribution),
                    color = lyricsBaseColor,
                    fontSize = 10.sp,
                    modifier = Modifier.align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }

            if (languagePreparationPending && showLanguageLoader) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        color = lyricsBaseColor.copy(alpha = 0.72f),
                        strokeWidth = 2.dp,
                    )
                }
            }

            AnimatedVisibility(
                visible =
                    isManualScrolling &&
                        isSynced &&
                        hasDisplayableLyrics &&
                        scrollLyrics &&
                        !isSelectionModeActive &&
                        !isReturningToSync,
                enter = slideInVertically(
                    animationSpec = tween(durationMillis = 220, easing = CapsuleStandardEasing),
                    initialOffsetY = { it / 6 }
                ) + fadeIn(
                    animationSpec = tween(durationMillis = 180, easing = CapsuleStandardEasing)
                ),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = 160, easing = CapsuleStandardEasing),
                    targetOffsetY = { it / 6 }
                ) + fadeOut(
                    animationSpec = tween(durationMillis = 145, easing = CapsuleStandardEasing)
                ),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
            ) {
                CapsuleResumeLyricsButton(
                    label = stringResource(R.string.resume_autoscroll),
                    running = isVisible && !isAppMinimized && isPlaying,
                    onClick = {
                        if (!isReturningToSync && currentLineIndex in lines.indices) {
                            deferredCurrentLineIndex = currentLineIndex
                            lastPreviewTime = 0L
                            isReturningToSync = true
                        }
                    },
                )
            }

        if (isSelectionModeActive) {
            mediaMetadata?.let { metadata ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp), 
                    contentAlignment = Alignment.Center
                ) {

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Box(
                            modifier = Modifier
                                .size(48.dp) 
                                .background(
                                    color = Color.Black.copy(alpha = 0.3f),
                                    shape = CircleShape
                                )
                                .clickable {
                                    isSelectionModeActive = false
                                    selectedIndices.clear()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.close),
                                contentDescription = stringResource(R.string.cancel),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .background(
                                    color = if (selectedIndices.isNotEmpty()) 
                                        Color.White.copy(alpha = 0.9f) 
                                    else 
                                        Color.White.copy(alpha = 0.5f), 
                                    shape = RoundedCornerShape(24.dp)
                                )
                                .clickable(enabled = selectedIndices.isNotEmpty()) {
                                    if (selectedIndices.isNotEmpty()) {
                                        val sortedIndices = selectedIndices.sorted()
                                        val selectedLyricsText = sortedIndices
                                            .mapNotNull { lines.getOrNull(it)?.text }
                                            .joinToString("\n")

                                        if (selectedLyricsText.isNotBlank()) {
                                            shareDialogData = Triple(
                                                selectedLyricsText,
                                                metadata.title,
                                                metadata.artists.joinToString { it.name }
                                            )
                                            showShareDialog = true
                                        }
                                        isSelectionModeActive = false
                                        selectedIndices.clear()
                                    }
                                }
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.share),
                                contentDescription = stringResource(R.string.share_selected),
                                tint = Color.Black, 
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.share),
                                color = Color.Black, 
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

    }

    if (showProgressDialog) {
        BasicAlertDialog(onDismissRequest = {  }) {
            Card( 
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Box(modifier = Modifier.padding(32.dp)) {
                    Text(
                        text = stringResource(R.string.generating_image) + "\n" + stringResource(R.string.please_wait),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (showShareDialog && shareDialogData != null) {
        val (lyricsText, songTitle, artists) =
            requireNotNull(shareDialogData) { "Lyrics share dialog data is missing" }
        BasicAlertDialog(onDismissRequest = { showShareDialog = false }) {
            Card(
                shape = MaterialTheme.shapes.medium,
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth(0.85f)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = stringResource(R.string.share_lyrics),
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val shareIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    type = "text/plain"
                                    val songLink = "https://music.youtube.com/watch?v=${mediaMetadata?.id}"

                                    putExtra(Intent.EXTRA_TEXT, "\"$lyricsText\"\n\n$songTitle - $artists\n$songLink")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, resources.getString(R.string.share_lyrics)))
                                showShareDialog = false
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.share), 
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.share_as_text),
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {

                                shareDialogData = Triple(lyricsText, songTitle, artists)
                                showColorPickerDialog = true
                                showShareDialog = false
                            }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.share), 
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.share_as_image),
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Text(
                            text = stringResource(R.string.cancel),
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clickable { showShareDialog = false }
                                .padding(vertical = 8.dp, horizontal = 12.dp)
                        )
                    }
                }
            }
        }
    }

    if (showColorPickerDialog && shareDialogData != null) {
        val (lyricsText, songTitle, artists) =
            requireNotNull(shareDialogData) { "Lyrics image dialog data is missing" }
        val coverUrl = mediaMetadata?.thumbnailUrl

        LaunchedEffect(coverUrl) {
            if (coverUrl != null) {
                withContext(Dispatchers.IO) {
                    try {
                        val loader = ImageLoader(context)
                        val req = ImageRequest.Builder(context).data(coverUrl).allowHardware(false).build()
                        val result = loader.execute(req)
                        val bmp = result.image?.toBitmap()
                        if (bmp != null) {
                            val palette = Palette.from(bmp).generate()
                            paletteGlassStyle = LyricsGlassStyle.fromPalette(palette)
                        }
                    } catch (error: Exception) {
                        reportRecoverableException("Lyrics", "derive lyrics palette", error)
                    }
                }
            }
        }

        val availableStyles = remember(paletteGlassStyle) {
            val base = LyricsGlassStyle.allPresets.toMutableList()
            paletteGlassStyle?.let { base.add(0, it) }
            base
        }

        BasicAlertDialog(onDismissRequest = { showColorPickerDialog = false }) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState(),
            flingBehavior = rememberCapsuleFlingBehavior(),
            overscrollEffect = null)
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.customize_colors),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.02).em
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        LyricsImageCard(
                            lyricText = lyricsText,
                            mediaMetadata = mediaMetadata ?: return@Box,
                            glassStyle = selectedGlassStyle,
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = stringResource(id = R.string.customize_colors),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState(),
            flingBehavior = rememberCapsuleFlingBehavior(),
            overscrollEffect = null)
                    ) {
                        availableStyles.forEach { style ->
                            val isSelected = selectedGlassStyle == style
                            Box(
                                modifier = Modifier
                                    .size(width = 72.dp, height = 72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                2.5.dp,
                                                MaterialTheme.colorScheme.primary,
                                                RoundedCornerShape(16.dp)
                                            )
                                        } else {
                                            Modifier.border(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                                RoundedCornerShape(16.dp)
                                            )
                                        }
                                    )
                                    .clickable { selectedGlassStyle = style },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    style.surfaceTint.copy(alpha = 0.6f),
                                                    style.overlayColor.copy(alpha = 0.4f),
                                                )
                                            ),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                )

                                Box(
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .fillMaxSize()
                                        .background(
                                            style.surfaceTint.copy(alpha = style.surfaceAlpha),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .border(
                                            0.5.dp,
                                            Color.White.copy(alpha = 0.15f),
                                            RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Aa",
                                        color = style.textColor,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            showColorPickerDialog = false
                            showProgressDialog = true
                            scope.launch {
                                try {
                                    val exportSize = 1080
                                    val image = ComposeToImage.createLyricsImage(
                                        context = context,
                                        coverArtUrl = coverUrl,
                                        songTitle = songTitle,
                                        artistName = artists,
                                        lyrics = lyricsText,
                                        width = exportSize,
                                        height = exportSize,
                                        glassStyle = selectedGlassStyle,
                                    )
                                    val timestamp = System.currentTimeMillis()
                                    val filename = "lyrics_$timestamp"
                                    val uri = ComposeToImage.saveBitmapAsFile(context, image, filename)
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Lyrics"))
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Failed to create image: ${e.message}", Toast.LENGTH_SHORT).show()
                                } finally {
                                    showProgressDialog = false
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(
                            text = stringResource(id = R.string.share),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
        } 
    }
}

private const val VELUNE_AUTO_SCROLL_DURATION = 1500L 
private const val VELUNE_INITIAL_SCROLL_DURATION = 1000L 
private const val VELUNE_SEEK_DURATION = 800L 
private const val VELUNE_FAST_SEEK_DURATION = 600L 


private val NoSpaceAfterChars: Set<Char> = setOf('(', '[', '{', '«', '‹', '“', '‘')

private fun shouldAppendWordSpace(current: String, next: String): Boolean {
    if (current.isEmpty() || next.isEmpty()) return false
    val last = current.last()
    val first = next.first()
    if (last.isWhitespace() || first.isWhitespace()) return false
    if (!first.isLetterOrDigit()) return false
    return last !in NoSpaceAfterChars
}
