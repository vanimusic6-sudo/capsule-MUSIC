/* Capsule MUSIC — functional previews of selected preferences, GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import com.nikhil.yt.R
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

internal enum class SettingPreviewKind { PLAYER, SWIPE, LYRICS, CROSSFADE, BACKGROUND, MINI_BACKGROUND, CROP, LYRIC_ALIGNMENT, LYRIC_SEEK, LYRIC_SCROLL, VIDEO_AMBIENT, NAVIGATION, SILENCE, NORMALIZATION }

/** The real setting and its demonstration share one surface. The preview
 * uses sandboxed sample state; only the actual row changes persisted values. */
@Composable
internal fun CapsulePreviewPreference(
    kind: SettingPreviewKind,
    value: String,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(scheme.surfaceContainerLow)
            .testTag("capsule:setting-preview:${kind.name}"),
    ) {
        content()
        SettingDemonstration(kind, value, enabled)
    }
}

@Composable
private fun SettingDemonstration(kind: SettingPreviewKind, value: String, enabled: Boolean) {
    val phase = remember(kind, value) { Animatable(0f) }
    var track by remember(kind) { mutableIntStateOf(0) }
    var drag by remember(kind) { mutableFloatStateOf(0f) }
    var lineIndex by remember(kind) { mutableIntStateOf(1) }
    var replay by remember(kind) { mutableIntStateOf(0) }
    var dragging by remember(kind) { mutableStateOf(false) }
    val dragOffset = animateFloatAsState(if (dragging) 0f else drag, spring(dampingRatio = 0.87f, stiffness = 320f), label = "preview-drag")
    val sample = animateFloatAsState(track.toFloat(), spring(dampingRatio = 0.91f, stiffness = 260f), label = "preview-track")
    val line = animateFloatAsState(lineIndex.toFloat(), spring(dampingRatio = 0.90f, stiffness = 300f), label = "preview-line")
    var visible by remember { mutableStateOf(false) }
    var played by remember(kind, value, replay) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSurface
    val muted = scheme.onSurfaceVariant
    val accent = scheme.primary
    val moving = enabled && when (kind) {
        SettingPreviewKind.SWIPE -> value == "true"
        SettingPreviewKind.LYRICS -> value != "NONE"
        SettingPreviewKind.CROSSFADE -> (value.toIntOrNull() ?: 0) > 0
        SettingPreviewKind.PLAYER, SettingPreviewKind.BACKGROUND, SettingPreviewKind.MINI_BACKGROUND -> true
        SettingPreviewKind.LYRIC_ALIGNMENT -> false
        else -> value == "true"
    }
    LaunchedEffect(visible, moving, kind, value, replay) {
        if (visible && moving && !played) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(1100, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)))
            played = true
        }
    }
    val swipeHint = stringResource(R.string.capsule_preview_swipe)
    val tapHint = stringResource(R.string.capsule_preview_tap)
    val nextHint = stringResource(R.string.capsule_preview_next)
    val previousHint = stringResource(R.string.capsule_preview_previous)
    val replayHint = stringResource(R.string.capsule_preview_replay)
    val interactive = moving && (kind == SettingPreviewKind.SWIPE || kind == SettingPreviewKind.LYRIC_SEEK)
    val gestures = when {
        kind == SettingPreviewKind.SWIPE && moving -> Modifier.pointerInput(value) {
            var delta = 0f
            detectHorizontalDragGestures(
                onDragStart = { delta = 0f; drag = 0f; dragging = true },
                onHorizontalDrag = { change, amount -> change.consume(); delta += amount; drag = (delta / size.width.coerceAtLeast(1)).coerceIn(-.42f,.42f) },
                onDragEnd = { if (abs(delta) > size.width * .10f) track = (track + if (delta < 0f) 1 else -1).coerceIn(-1000,1000); drag = 0f; dragging = false },
                onDragCancel = { drag = 0f; dragging = false },
            )
        }.semantics {
            contentDescription = swipeHint
            customActions = listOf(CustomAccessibilityAction(nextHint) { track = (track+1).coerceAtMost(1000); true },
                CustomAccessibilityAction(previousHint) { track = (track-1).coerceAtLeast(-1000); true })
        }
        kind == SettingPreviewKind.LYRIC_SEEK && moving -> Modifier.pointerInput(value) {
            detectTapGestures { offset -> lineIndex = (offset.y / (size.height.coerceAtLeast(1) / 3f)).toInt().coerceIn(0,2) }
        }.semantics { contentDescription = tapHint; customActions = listOf(CustomAccessibilityAction(nextHint) { lineIndex = (lineIndex+1)%3; true }) }
        moving -> Modifier.pointerInput(value, kind) { detectTapGestures { replay++ } }
            .semantics { customActions = listOf(CustomAccessibilityAction(replayHint) { replay++; true }) }
        else -> Modifier
    }
    Canvas(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .height(if (kind == SettingPreviewKind.PLAYER) 128.dp else 92.dp)
            .clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainer)
            .then(gestures)
            .onGloballyPositioned {
                val b = it.boundsInWindow()
                visible = b.width > 0f && b.height >= it.size.height * 0.5f
            },
    ) {
        val p = if (moving) phase.value.coerceIn(0f, 1f) else 0f
        val u = minOf(size.width / 280f, size.height / (if (kind == SettingPreviewKind.PLAYER) 128f else 92f))
        val logicalHeight = if (kind == SettingPreviewKind.PLAYER) 128f else 92f
        if (u <= 0f) return@Canvas
        withTransform({
            translate((size.width - 280f*u)/2f,(size.height-logicalHeight*u)/2f)
            scale(u,u,Offset.Zero)
        }) {
            when (kind) {
                SettingPreviewKind.PLAYER -> {
                    // A small player layout, not an unrelated illustration.
                    val immersed = value == "IMMERSIVE"
                    panel(94f,4f,92f,120f,13f,scheme.surface)
                    val top = if (immersed) 8f else 18f
                    val w = if (immersed) 84f else 66f
                    artwork(140f-w/2f,top,w,w*.76f,Color(0xFF536B82),0)
                    val textY = if (immersed) 77f else 78f
                    bar(ink.copy(alpha=.8f),105f,textY,151f,textY,3f)
                    bar(muted.copy(alpha=.55f),105f,textY+7f,135f,textY+7f,2.5f)
                    bar(muted.copy(alpha=.22f),105f,94f,175f,94f,2f)
                    bar(accent,105f,94f,105f+52f*p,94f,2f)
                    drawCircle(ink,10f,Offset(140f,111f))
                    triangle(139f,111f,4f,scheme.surface)
                    triangle(115f,111f,3f,muted)
                    triangle(165f,111f,3f,muted)
                }
                SettingPreviewKind.SWIPE -> {
                    val current = sample.value
                    val index = kotlin.math.floor(current).toInt()
                    val colors = listOf(Color(0xFF536B82),Color(0xFF8A626B),Color(0xFF557C70),Color(0xFF8B7755))
                    for (i in index-2..index+2) {
                        val x = 105f + (i-current)*78f + (if (dragging) drag else dragOffset.value)*280f
                        if (x < -76f || x > 280f) continue
                        val shade = colors[Math.floorMod(i, colors.size)]
                        val selected = (1f-abs(i-current)).coerceIn(0f,1f)
                        artwork(x, 10f+5f*(1f-selected), 70f, 70f, shade, i)
                    }
                    if (moving) {
                        val x = 140f + 10f * (1f-p)
                        bar(ink.copy(alpha=.72f),x-12f,86f,x+12f,86f,2f)
                        bar(ink.copy(alpha=.72f),x-8f,82f,x-12f,86f,2f)
                        bar(ink.copy(alpha=.72f),x-8f,90f,x-12f,86f,2f)
                    }
                }
                SettingPreviewKind.LYRICS -> {
                    // Distinct selected animation behavior; NONE stays still.
                    val slide = if (value == "SLIDE" || value == "ARCHIVE_TUNE" || value == "APPLE") 9f*p else 0f
                    for(i in 0..2) {
                        val y=25f+i*21f-slide
                        val active=i==1
                        val length=if(i==0) 106f else if(i==1) 148f else 121f
                        val a=if(active) 0.95f else 0.22f
                        val fade=if(active&&value=="FADE") .35f+.6f*p else a
                        bar(ink.copy(alpha=fade),55f,y,55f+length,y,if(active) 6f else 4f)
                        if(active&&(value=="KARAOKE"||value=="APPLE"||value=="ARCHIVE_TUNE")) {
                            bar(accent,55f,y,55f+length*p,y,6f)
                        }
                        if(active&&value=="GLOW")bar(accent.copy(alpha=.35f*p),55f,y,55f+length,y,9f)
                    }
                }
                SettingPreviewKind.BACKGROUND, SettingPreviewKind.MINI_BACKGROUND, SettingPreviewKind.VIDEO_AMBIENT -> {
                    val mini = kind == SettingPreviewKind.MINI_BACKGROUND
                    val ambient = kind == SettingPreviewKind.VIDEO_AMBIENT
                    val themed = value == "DEFAULT" || value == "THEME" || (ambient && !moving)
                    val tint = when {
                        themed -> scheme.surface
                        value.contains("NEBULA") -> Color(0xFF444B79)
                        value.contains("STAR") -> Color(0xFF454C65)
                        value.contains("GLASS") -> scheme.surfaceContainerHighest
                        else -> Color(0xFF536B82)
                    }
                    val x = if(mini) 34f else 88f
                    val y = if(mini) 23f else 7f
                    val w = if(mini) 212f else 104f
                    val h = if(mini) 46f else 78f
                    panel(x,y,w,h,14f,tint)
                    if (!themed) drawRoundRect(Brush.linearGradient(listOf(tint, tint.copy(alpha=.48f), scheme.surface),
                        start=Offset(x,y),end=Offset(x+w*(.65f+.35f*p),y+h)),Offset(x,y),Size(w,h),CornerRadius(14f))
                    if (mini) {
                        artwork(x+6f,y+6f,34f,34f,Color(0xFF8A626B),1)
                        bar(ink,x+50f,y+17f,x+111f,y+17f,3f)
                        bar(muted,x+50f,y+28f,x+89f,y+28f,2.5f)
                        triangle(x+w-22f,y+23f,7f,ink)
                    } else {
                        artwork(x+18f,y+7f,w-36f,42f,Color(0xFF8A626B),1)
                        bar(ink,x+19f,y+58f,x+63f,y+58f,3f)
                        bar(muted,x+19f,y+67f,x+w-19f,y+67f,2f)
                    }
                }
                SettingPreviewKind.CROP -> {
                    val cropped = value == "true"
                    val w = if(cropped) 112f - 42f*p else 112f
                    artwork(140f-w/2f,11f,w,70f,Color(0xFF557C70),2)
                    if(cropped) {
                        drawRoundRect(ink.copy(alpha=.6f),Offset(105f,11f),Size(70f,70f),CornerRadius(8f),style=androidx.compose.ui.graphics.drawscope.Stroke(1.6f))
                    }
                }
                SettingPreviewKind.LYRIC_ALIGNMENT, SettingPreviewKind.LYRIC_SEEK, SettingPreviewKind.LYRIC_SCROLL -> {
                    val lengths = listOf(112f,154f,91f)
                    val active = if(kind == SettingPreviewKind.LYRIC_SEEK) line.value else if(kind == SettingPreviewKind.LYRIC_SCROLL && moving) 1f+p else 1f
                    for(i in 0..2) {
                        val w=lengths[i]
                        val x=when(value) {"CENTER"->140f-w/2f;"RIGHT"->224f-w;else->56f}
                        val y=24f+i*22f-if(kind==SettingPreviewKind.LYRIC_SCROLL&&moving) 10f*p else 0f
                        val focus=(1f-abs(i-active)).coerceIn(0f,1f)
                        bar(ink.copy(alpha=.20f+.75f*focus),x,y,x+w,y,4f+2f*focus)
                    }
                    if(kind==SettingPreviewKind.LYRIC_SEEK)drawCircle(accent,3f,Offset(38f,24f+22f*line.value))
                }
                SettingPreviewKind.NAVIGATION -> {
                    val h = if (value=="true") 50f - 20f*p else 50f
                    panel(53f,7f,174f,78f,12f,scheme.surface)
                    panel(59f,79f-h,162f,h,12f,scheme.surfaceContainerHighest)
                    for(i in 0..2) {
                        val x=86f+i*54f
                        drawCircle(if(i==0)accent else muted,5f,Offset(x,79f-h/2f))
                        if(value!="true")bar(muted.copy(alpha=.6f),x-9f,70f,x+9f,70f,2f)
                    }
                }
                SettingPreviewKind.SILENCE, SettingPreviewKind.NORMALIZATION -> {
                    val normal = kind == SettingPreviewKind.NORMALIZATION
                    for (i in 0..32) {
                        val x=27f+i*7f
                        val low=i in 12..20
                        val level=if(normal) { if(moving) (if(i<16) .95f-.30f*p else .30f+.35f*p) else if(i<16) .95f else .30f } else if(low) .06f else .68f
                        val h=(5f+18f*abs(sin(i*1.67f)))*level
                        if(!normal&&moving&&low&&p>.85f)continue
                        val shifted=if(!normal&&moving&&i>20)x-42f*p else x
                        bar(if(i<16) muted.copy(alpha=.75f) else accent,shifted,46f-h,shifted,46f+h,3f)
                    }
                    bar(muted.copy(alpha=.3f),27f,76f,251f,76f,2f)
                    if(moving)drawCircle(accent,3f,Offset(27f+224f*p,76f))
                }
                SettingPreviewKind.CROSSFADE -> {
                    val seconds=(value.toIntOrNull()?:0).coerceIn(0,10)
                    val overlap=if(enabled) seconds/10f else 0f
                    val mid=140f
                    val span=12f+overlap*45f
                    for(i in 0..35) {
                        val x=21f+i*6.8f
                        val height=7f+17f*abs(sin(i*1.73f))
                        val outgoing=if(overlap==0f) { if(x<mid)1f else 0f } else ((mid+span-x)/(2f*span)).coerceIn(0f,1f)
                        val incoming=1f-outgoing
                        if(outgoing>0f)bar(muted.copy(alpha=.65f*outgoing),x,46f-height,x,46f+height,3f)
                        if(incoming>0f)bar(accent.copy(alpha=.75f*incoming),x,46f-height,x,46f+height,3f)
                    }
                    bar(muted.copy(alpha=.25f),21f,78f,259f,78f,2f)
                    if(overlap>0f)bar(accent,mid-span,78f,mid+span,78f,3f)
                    if(moving)drawCircle(ink,3f,Offset(21f+238f*p,78f))
                }
            }
        }
    }
    if (interactive || moving) {
        Text(
            text = if (kind == SettingPreviewKind.SWIPE) swipeHint else if (kind == SettingPreviewKind.LYRIC_SEEK) tapHint else replayHint,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 0.dp).padding(bottom = 10.dp),
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** Locally generated sample artwork with solid composition, not user media. */
private fun DrawScope.artwork(x:Float,y:Float,w:Float,h:Float,color:Color,index:Int) {
    drawRoundRect(Brush.linearGradient(listOf(color,Color(0xFF20242D)),
        start=Offset(x,y),end=Offset(x+w,y+h)),Offset(x,y),Size(w,h),CornerRadius(8f))
    val r = minOf(w,h)*.27f
    drawCircle(Color(0xFFD9D1BC).copy(alpha=.82f),r,Offset(x+w*.61f,y+h*.39f))
    val path=Path().apply { moveTo(x+w*.08f,y+h*.86f);lineTo(x+w*.34f,y+h*.38f);lineTo(x+w*.61f,y+h*.86f);close() }
    drawPath(path,Color(0xFF181B23).copy(alpha=.72f))
    if(Math.floorMod(index,2)==1) drawCircle(Color(0xFFE3C6A9).copy(alpha=.65f),r*.24f,Offset(x+w*.28f,y+h*.27f))
}

private fun DrawScope.panel(x:Float,y:Float,w:Float,h:Float,r:Float,c:Color) =
    drawRoundRect(c,Offset(x,y),Size(w,h),CornerRadius(r))
private fun DrawScope.bar(c:Color,x:Float,y:Float,x2:Float,y2:Float,w:Float) =
    drawLine(c,Offset(x,y),Offset(x2,y2),strokeWidth=w,cap=StrokeCap.Round)
private fun DrawScope.triangle(x:Float,y:Float,r:Float,c:Color) {
    drawPath(Path().apply { moveTo(x-r*.6f,y-r);lineTo(x+r,y);lineTo(x-r*.6f,y+r);close() },c)
}
