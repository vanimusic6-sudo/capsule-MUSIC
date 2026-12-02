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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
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
    val phase = remember(kind) { Animatable(0f) }
    var track by remember(kind) { mutableIntStateOf(0) }
    var drag by remember(kind) { mutableFloatStateOf(0f) }
    var lineIndex by remember(kind) { mutableIntStateOf(1) }
    var replay by remember(kind) { mutableIntStateOf(0) }
    var dragging by remember(kind) { mutableStateOf(false) }
    val releaseOffset = remember(kind) { Animatable(0f) }
    LaunchedEffect(dragging) {
        if (dragging) releaseOffset.snapTo(0f)
        else {
            releaseOffset.snapTo(drag)
            releaseOffset.animateTo(0f, spring(dampingRatio = 0.95f, stiffness = 350f))
            drag = 0f
        }
    }
    val sample = animateFloatAsState(track.toFloat(), spring(dampingRatio = 0.91f, stiffness = 260f), label = "preview-track")
    val line = animateFloatAsState(lineIndex.toFloat(), spring(dampingRatio = 0.90f, stiffness = 300f), label = "preview-line")
    var visible by remember { mutableStateOf(false) }
    var played by remember(kind, value, replay) { mutableStateOf(false) }
    val labelPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }
    }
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
    val toggle = kind in setOf(SettingPreviewKind.SWIPE, SettingPreviewKind.CROP,
        SettingPreviewKind.LYRIC_SEEK, SettingPreviewKind.LYRIC_SCROLL,
        SettingPreviewKind.VIDEO_AMBIENT, SettingPreviewKind.NAVIGATION,
        SettingPreviewKind.SILENCE, SettingPreviewKind.NORMALIZATION)
    val target = when (kind) {
        SettingPreviewKind.CROSSFADE -> if (enabled) (value.toIntOrNull() ?: 0).coerceIn(0, 10) / 10f else 0f
        else -> if (moving) 1f else 0f
    }
    // State and demonstration clocks are independent. Never reset state on a toggle:
    // a new target interrupts the in-flight animation from its current value.
    val effect = remember(kind) { Animatable(target) }
    var lastEffectReplay by remember(kind) { mutableIntStateOf(0) }
    LaunchedEffect(visible, target, replay) {
        val replayRequested = replay != lastEffectReplay
        lastEffectReplay = replay
        if (visible) {
            if (replayRequested && (toggle || kind == SettingPreviewKind.CROSSFADE)) effect.snapTo(0f)
            effect.animateTo(target, tween(520, easing = CubicBezierEasing(.2f, .0f, .2f, 1f)))
        } else effect.snapTo(target)
    }
    LaunchedEffect(visible, moving, kind, value, replay) {
        if (visible && moving && !played) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(1100, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)))
            played = true
        }
    }
    LaunchedEffect(moving) {
        if (!moving) { drag = 0f; dragging = false; track = 0; lineIndex = 1 }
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
                onDragEnd = { if (abs(delta) > size.width * .10f) track = (track + if (delta < 0f) 1 else -1).coerceIn(-1000,1000); dragging = false },
                onDragCancel = { dragging = false },
            )
        }.semantics {
            contentDescription = swipeHint
            customActions = listOf(CustomAccessibilityAction(nextHint) { track = (track+1).coerceAtMost(1000); true },
                CustomAccessibilityAction(previousHint) { track = (track-1).coerceAtLeast(-1000); true })
        }
        kind == SettingPreviewKind.LYRIC_SEEK && moving -> Modifier.pointerInput(value) {
            detectTapGestures { offset ->
                val scale = minOf(size.width / 280f, size.height / 92f)
                if (scale > 0f) {
                    val localY = (offset.y - (size.height - 92f * scale) / 2f) / scale
                    lineIndex = kotlin.math.round((localY - 22f) / 23f).toInt().coerceIn(0,2)
                }
            }
        }.semantics { contentDescription = tapHint; customActions = listOf(CustomAccessibilityAction(nextHint) { lineIndex = (lineIndex+1)%3; true }) }
        moving -> Modifier.pointerInput(value, kind) { detectTapGestures { replay++ } }
            .semantics { customActions = listOf(CustomAccessibilityAction(replayHint) { replay++; true }) }
        else -> Modifier
    }
    Canvas(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .height(if (kind == SettingPreviewKind.PLAYER) 176.dp else 112.dp)
            .clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainer)
            .then(gestures)
            .onGloballyPositioned {
                val b = it.boundsInWindow()
                visible = b.width > 0f && b.height >= it.size.height * 0.5f
            },
    ) {
        val motion = phase.value.coerceIn(0f, 1f)
        val state = effect.value.coerceIn(0f, 1f)
        val p = if (toggle) state else motion
        val u = minOf(size.width / 280f, size.height / (if (kind == SettingPreviewKind.PLAYER) 160f else 92f))
        val logicalHeight = if (kind == SettingPreviewKind.PLAYER) 160f else 92f
        if (u <= 0f) return@Canvas
        withTransform({
            translate((size.width - 280f*u)/2f,(size.height-logicalHeight*u)/2f)
            scale(u,u,Offset.Zero)
        }) {
            when (kind) {
                SettingPreviewKind.PLAYER -> {
                    val immersed = value == "IMMERSIVE"
                    val x = 89f
                    val w = 102f
                    panel(x, 2f, w, 156f, 14f, scheme.surface)
                    if (immersed) {
                        panel(x+3f,5f,w-6f,148f,11f,Color(0xFF283B49))
                        artwork(x+3f,5f,w-6f,87f,Color(0xFF587E90),0)
                        drawRoundRect(Brush.verticalGradient(listOf(Color.Transparent,Color(0xFF283B49)),startY=67f,endY=93f),
                            Offset(x+3f,65f),Size(w-6f,30f),CornerRadius(7f))
                    } else {
                        artwork(x+13f,20f,w-26f,w-26f,Color(0xFF587E90),0)
                    }
                    val fg = if (immersed) Color.White else ink
                    label(labelPaint,"Night drive",x+12f,108f,8f,fg)
                    label(labelPaint,"Capsule sessions",x+12f,118f,5.8f,fg.copy(alpha=.68f))
                    drawHeart(x+w-14f,104f,fg)
                    bar(fg.copy(alpha=.25f),x+12f,126f,x+w-12f,126f,2f)
                    bar(fg,x+12f,126f,x+12f+(w-24f)*(.36f+.20f*p),126f,2f)
                    drawCircle(fg,9f,Offset(140f,143f))
                    bar(if(immersed) Color(0xFF283B49) else scheme.surface,138f,139f,138f,147f,2f)
                    bar(if(immersed) Color(0xFF283B49) else scheme.surface,142f,139f,142f,147f,2f)
                    triangle(116f,143f,4f,fg)
                    triangle(164f,143f,4f,fg)
                    // Phone frame makes the cover margin and immersive continuation comparable.
                    drawRoundRect(muted.copy(alpha=.35f),Offset(x,2f),Size(w,156f),CornerRadius(14f),style=Stroke(1f))
                }
                SettingPreviewKind.SWIPE -> {
                    val current = sample.value
                    val index = kotlin.math.floor(current).toInt()
                    val colors = listOf(Color(0xFF536B82),Color(0xFF8A626B),Color(0xFF557C70),Color(0xFF8B7755))
                    for (i in index-2..index+2) {
                        val x = 105f + (i-current)*78f + (if (dragging) drag else releaseOffset.value)*280f
                        if (x < -76f || x > 280f) continue
                        val shade = colors[Math.floorMod(i, colors.size)]
                        val selected = (1f-abs(i-current)).coerceIn(0f,1f)
                        artwork(x, 10f+5f*(1f-selected), 70f, 70f, shade, i)
                    }
                    if (state > .01f) {
                        val x = 140f + 10f * (1f-motion)
                        bar(ink.copy(alpha=.72f*state),x-12f,86f,x+12f,86f,2f)
                        bar(ink.copy(alpha=.72f*state),x-8f,82f,x-12f,86f,2f)
                        bar(ink.copy(alpha=.72f*state),x-8f,90f,x-12f,86f,2f)
                    }
                }
                SettingPreviewKind.LYRICS -> {
                    val slide = if (value in setOf("SLIDE","ARCHIVE_TUNE","APPLE")) 15f*p else 0f
                    val lines = listOf("Under the city lights","We follow the sound","Until the morning comes")
                    for(i in 0..2) {
                        val y = 25f+i*23f-slide
                        val active = i==1
                        val a = if(active) .95f else .32f
                        val fade = if(active && value=="FADE") .25f+.70f*p else a
                        val sz = if(active) 14f else 11f
                        if(active && value=="GLOW") {
                            drawRoundRect(accent.copy(alpha=.13f*p),Offset(27f,y-14f),Size(226f,21f),CornerRadius(8f))
                        }
                        label(labelPaint,lines[i],33f,y,sz,ink.copy(alpha=fade))
                        if(active && value in setOf("KARAOKE","APPLE","ARCHIVE_TUNE")) {
                            val textWidth = labelPaint.measureText(lines[i])
                            clipPath(Path().apply { addRect(Rect(33f,y-18f,33f+textWidth*p,y+5f)) }) {
                                label(labelPaint,lines[i],33f,y,sz,accent)
                            }
                        }
                    }
                }
                SettingPreviewKind.BACKGROUND, SettingPreviewKind.MINI_BACKGROUND, SettingPreviewKind.VIDEO_AMBIENT -> {
                    val mini = kind == SettingPreviewKind.MINI_BACKGROUND
                    val ambient = kind == SettingPreviewKind.VIDEO_AMBIENT
                    val x = if(mini) 22f else 88f
                    val y = if(mini) 22f else 3f
                    val w = if(mini) 236f else 104f
                    val h = if(mini) 49f else 86f
                    val themed = value == "DEFAULT" || value == "THEME"
                    val fg = if(themed) ink else Color.White
                    if (ambient) {
                        // A video frame and a surrounding field, not an audio cover.
                        panel(39f,6f,202f,80f,12f,lerp(scheme.surface,Color(0xFF3E3A59),state))
                        clipPath(Path().apply { addRoundRect(RoundRect(Rect(39f,6f,241f,86f),CornerRadius(12f))) }) {
                            drawRect(Brush.radialGradient(listOf(Color(0xFFAC6B55).copy(alpha=.8f*state),Color.Transparent),
                                center=Offset(92f+48f*motion,31f),radius=135f),Offset(39f,6f),Size(202f,80f))
                        }
                        artwork(88f,12f,104f,58f,Color(0xFFB66E58),2)
                        triangle(140f,41f,8f,Color.White)
                        bar(Color.White.copy(alpha=.60f),94f,65f,130f+48f*motion,65f,2f)
                    } else {
                        previewBackground(value,x,y,w,h,scheme.surface,motion)
                        if(mini) {
                            artwork(x+5f,y+5f,39f,39f,Color(0xFF8A626B),1)
                            label(labelPaint,"Night drive",x+52f,y+19f,10f,fg)
                            label(labelPaint,"Capsule sessions",x+52f,y+32f,7f,fg.copy(alpha=.68f))
                            triangle(x+w-20f,y+24f,7f,fg)
                            drawHeart(x+w-48f,y+24f,fg)
                        } else {
                            artwork(x+23f,y+9f,58f,46f,Color(0xFF8A626B),1)
                            label(labelPaint,"Night drive",x+12f,y+66f,8f,fg)
                            bar(fg.copy(alpha=.35f),x+12f,y+72f,x+w-12f,y+72f,1.5f)
                            bar(fg,x+12f,y+72f,x+46f,y+72f,1.5f)
                            triangle(x+w/2f,y+79f,3.5f,fg)
                        }
                    }
                }
                SettingPreviewKind.CROP -> {
                    val w = 126f-56f*state
                    val x = 140f-w/2f
                    clipPath(Path().apply { addRoundRect(RoundRect(Rect(x,11f,x+w,81f),CornerRadius(8f))) }) {
                        artwork(77f,11f,126f,70f,Color(0xFF557C70),2)
                    }
                    drawRoundRect(ink.copy(alpha=.5f*state),Offset(x,11f),Size(w,70f),CornerRadius(8f),style=Stroke(1f))
                }
                SettingPreviewKind.LYRIC_ALIGNMENT, SettingPreviewKind.LYRIC_SEEK, SettingPreviewKind.LYRIC_SCROLL -> {
                    val lines = listOf("Under the city lights","We follow the sound","Until the morning comes")
                    val active = when(kind) {
                        SettingPreviewKind.LYRIC_SEEK -> 1f+(line.value-1f)*state
                        SettingPreviewKind.LYRIC_SCROLL -> 1f+state
                        else -> 1f
                    }
                    for(i in 0..2) {
                        val focus=(1f-abs(i-active)).coerceIn(0f,1f)
                        val sz=10f+3f*focus
                        labelPaint.textSize=sz
                        val w=labelPaint.measureText(lines[i])
                        val x=when(value) {"CENTER"->140f-w/2f;"RIGHT"->246f-w;else->36f}
                        val y=26f+i*23f-if(kind==SettingPreviewKind.LYRIC_SCROLL) 16f*state else 0f
                        label(labelPaint,lines[i],x,y,sz,ink.copy(alpha=.30f+.65f*focus))
                    }
                    if(kind==SettingPreviewKind.LYRIC_SEEK) {
                        drawCircle(accent.copy(alpha=state),3f,Offset(23f,22f+23f*active))
                        bar(muted.copy(alpha=.25f),36f,84f,244f,84f,2f)
                        bar(accent,36f,84f,36f+208f*(active+1f)/4f,84f,2f)
                    }
                }
                SettingPreviewKind.NAVIGATION -> {
                    val h = 37f-15f*state
                    panel(34f,4f,212f,84f,13f,scheme.surface)
                    artwork(44f,12f,35f,26f,Color(0xFF536B82),0)
                    artwork(85f,12f,35f,26f,Color(0xFF8A626B),1)
                    artwork(126f,12f,35f,26f,Color(0xFF557C70),2)
                    artwork(167f,12f,35f,26f,Color(0xFF8B7755),3)
                    panel(40f,83f-h,200f,h,10f,scheme.surfaceContainerHighest)
                    val cy=83f-h/2f-5f*(1f-state)
                    for(i in 0..2) {
                        val x=74f+i*66f
                        val c=if(i==0)accent else muted
                        if(i==0) {
                            drawPath(Path().apply { moveTo(x-6f,cy);lineTo(x,cy-6f);lineTo(x+6f,cy);lineTo(x+6f,cy+5f);lineTo(x-6f,cy+5f);close() },c,style=Stroke(1.5f))
                        } else if(i==1) {
                            drawCircle(c,4.5f,Offset(x-1f,cy-1f),style=Stroke(1.5f))
                            bar(c,x+2f,cy+2f,x+6f,cy+6f,1.5f)
                        } else {
                            for(j in -1..1)bar(c,x-5f,cy+j*4f,x+5f,cy+j*4f,1.5f)
                        }
                        labelPaint.textAlign=android.graphics.Paint.Align.CENTER
                        label(labelPaint,listOf("Home","Search","Library")[i],x,80f,6.5f,muted.copy(alpha=1f-state))
                        labelPaint.textAlign=android.graphics.Paint.Align.LEFT
                    }
                }
                SettingPreviewKind.SILENCE -> {
                    val left=23f; val step=6.5f; val removed=8f*step*state
                    drawRoundRect(accent.copy(alpha=.08f*(1f-state)),Offset(left+12f*step,16f),Size(8f*step*(1f-state),58f),CornerRadius(5f))
                    for (i in 0..35) {
                        val quiet=i in 12..19
                        val x=left+i*step-(if(i>=20)removed else if(quiet)(i-12)*step*state else 0f)
                        val h=if(quiet) 2f else 6f+17f*abs(sin(i*1.73f))
                        bar(if(quiet) muted.copy(alpha=.65f*(1f-state)) else ink.copy(alpha=.8f),x,45f-h,x,45f+h,2.5f)
                    }
                    bar(muted.copy(alpha=.28f),left,78f,left+35f*step,78f,2f)
                    bar(accent,left,78f,left+35f*step-removed,78f,2f)
                    drawCircle(accent,2.5f,Offset(left+35f*step-removed,78f))
                }
                SettingPreviewKind.NORMALIZATION -> {
                    // Two tracks with unequal levels converge on a common target.
                    val targetLevel=0.64f
                    for(i in 0..1) {
                        val x=24f+i*122f
                        val raw=if(i==0).96f else .30f
                        val level=raw+(targetLevel-raw)*state
                        panel(x,12f,110f,66f,9f,scheme.surface)
                        for(j in 0..11) {
                            val bx=x+11f+j*8f
                            val h=(9f+20f*abs(sin(j*1.91f+i)))*level
                            bar(if(i==0)ink.copy(alpha=.78f) else accent,bx,45f-h,bx,45f+h,3f)
                        }
                        bar(muted.copy(alpha=.25f),x+10f,70f,x+100f,70f,2f)
                        bar(accent,x+10f,70f,x+10f+90f*level,70f,2f)
                    }
                }
                SettingPreviewKind.CROSSFADE -> {
                    val mid=140f
                    val span=state*69f
                    val left=21f; val right=259f
                    val a=Color(0xFF809DBB); val b=Color(0xFFD9A18A)
                    val start=mid-span; val end=mid+span
                    if(span>.1f) panel(start,9f,span*2f,65f,7f,accent.copy(alpha=.09f))
                    for(i in 0..38) {
                        val x=left+i*(right-left)/38f
                        val out=if(span<.1f) {if(x<mid)1f else 0f} else ((end-x)/(2f*span)).coerceIn(0f,1f)
                        val incoming=1f-out
                        val h=5f+12f*abs(sin(i*1.71f))
                        if(out>.01f)bar(a,x,30f-h*out,x,30f+h*out,3f)
                        if(incoming>.01f)bar(b,x,61f-h*incoming,x,61f+h*incoming,3f)
                    }
                    bar(a,left,82f,start,82f,2f)
                    if(span>.1f) bar(accent,start,82f,end,82f,3f)
                    bar(b,end,82f,right,82f,2f)
                    if(moving) drawCircle(ink,3f,Offset(left+(right-left)*motion,82f))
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
private fun DrawScope.label(paint: android.graphics.Paint, text: String, x: Float, y: Float, size: Float, color: Color) {
    paint.color = color.toArgb()
    paint.textSize = size
    drawContext.canvas.nativeCanvas.drawText(text,x,y,paint)
}

private fun DrawScope.drawHeart(x:Float,y:Float,c:Color) {
    drawPath(Path().apply {
        moveTo(x,y+5f); cubicTo(x-12f,y-2f,x-5f,y-9f,x,y-4f)
        cubicTo(x+5f,y-9f,x+12f,y-2f,x,y+5f); close()
    },c,style=Stroke(1.3f))
}

private fun DrawScope.previewBackground(style:String,x:Float,y:Float,w:Float,h:Float,theme:Color,p:Float) {
    val rect=Rect(x,y,x+w,y+h)
    val area=Size(w,h)
    val origin=Offset(x,y)
    val rose=Color(0xFF8A626B)
    val blue=Color(0xFF485F7A)
    val dark=Color(0xFF151820)
    clipPath(Path().apply { addRoundRect(RoundRect(rect,CornerRadius(13f))) }) {
        fun fill(c:Color) = drawRect(c,origin,area)
        fun wash(c:Color,cx:Float,cy:Float,r:Float) = drawRect(
            Brush.radialGradient(listOf(c,Color.Transparent),Offset(x+w*cx,y+h*cy),r),origin,area)
        when(style) {
            "THEME","DEFAULT" -> fill(theme)
            "COLORING" -> fill(Color(0xFF674C55))
            "GRADIENT" -> drawRect(Brush.verticalGradient(listOf(rose,blue,dark),startY=y,endY=y+h),origin,area)
            "GLOW" -> { fill(dark); wash(rose,.50f,.12f,w*.65f) }
            "GLOW_ANIMATED","COLOR_FLOW" -> {
                fill(dark); wash(rose,.15f+.35f*p,.22f,w*.72f); wash(blue,.92f-.34f*p,.85f,w*.70f)
            }
            "CAPSULE_GLOW" -> {
                fill(Color(0xFF30232F)); wash(rose,.50f,.05f,w*.80f); wash(blue,.90f,.95f,w*.45f)
            }
            "CAPSULE_STAR" -> {
                fill(Color(0xFF121827)); wash(blue,.72f,.30f,w*.55f)
                for(i in 0..23) {
                    val sx=x+((i*47+13)%97)/97f*w
                    val sy=y+((i*31+17)%89)/89f*h
                    drawCircle(Color.White.copy(alpha=.20f+((i%5)*.11f)),if(i%7==0)1.3f else .55f,Offset(sx,sy))
                }
            }
            "NEBULA" -> {
                fill(dark); wash(Color(0xFF836AA2),.28f+.1f*p,.22f,w*.72f)
                wash(Color(0xFF395D99),.85f,.75f,w*.72f)
            }
            "SCENE_LIGHT" -> {
                fill(Color(0xFF18181C)); wash(Color(0xFFCF9A82),.50f,.12f,w*.54f)
                drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color(0xFF09090B)),startY=y+h*.4f,endY=y+h),origin,area)
            }
            "GLASS" -> {
                fill(Color(0xFF384655)); wash(rose,.24f,.10f,w*.63f)
                drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha=.19f),Color.White.copy(alpha=.04f)),origin,Offset(x+w,y+h)),origin,area)
            }
            else -> fill(theme)
        }
    }
    if(style=="GLASS")drawRoundRect(Color.White.copy(alpha=.25f),origin,area,CornerRadius(13f),style=Stroke(1f))
}

private fun DrawScope.artwork(x:Float,y:Float,w:Float,h:Float,color:Color,index:Int) {
    drawRoundRect(Brush.linearGradient(listOf(color,Color(0xFF20242D)),
        start=Offset(x,y),end=Offset(x+w,y+h)),Offset(x,y),Size(w,h),CornerRadius(8f))
    clipPath(Path().apply { addRoundRect(RoundRect(Rect(x,y,x+w,y+h),CornerRadius(8f))) }) {
        val r=minOf(w,h)*.27f
        when(Math.floorMod(index,4)) {
            0 -> {
                drawCircle(Color(0xFFE6D3AE),r,Offset(x+w*.68f,y+h*.31f))
                for(i in 0..2)drawPath(Path().apply {
                    moveTo(x,y+h*(.64f+i*.12f)); cubicTo(x+w*.28f,y+h*(.28f+i*.13f),x+w*.53f,y+h*(.92f-i*.04f),x+w,y+h*(.58f+i*.12f))
                    lineTo(x+w,y+h);lineTo(x,y+h);close()
                },lerp(color,Color(0xFF171D29),.35f+i*.24f))
            }
            1 -> {
                drawCircle(Color(0xFFE3B9A0),r*1.4f,Offset(x+w*.50f,y+h*.48f))
                for(i in 0..3)drawCircle(Color(0xFF432C44).copy(alpha=.75f),r*(.3f+i*.29f),Offset(x+w*.50f,y+h*.48f),style=Stroke(1.3f))
            }
            2 -> {
                drawPath(Path().apply {moveTo(x,y+h);lineTo(x+w*.46f,y);lineTo(x+w*.67f,y);lineTo(x+w*.25f,y+h);close()},Color(0xFFDBA978).copy(alpha=.8f))
                drawPath(Path().apply {moveTo(x+w*.55f,y+h);lineTo(x+w*.89f,y);lineTo(x+w,y);lineTo(x+w,y+h);close()},Color(0xFF182E38))
            }
            else -> {
                for(i in 0..5)drawCircle(Color(0xFFE1B77A).copy(alpha=.12f+i*.10f),r*(1.7f-i*.22f),Offset(x+w*.53f,y+h*.48f),style=Stroke(2f))
            }
        }
    }
}

private fun DrawScope.panel(x:Float,y:Float,w:Float,h:Float,r:Float,c:Color) =
    drawRoundRect(c,Offset(x,y),Size(w,h),CornerRadius(r))
private fun DrawScope.bar(c:Color,x:Float,y:Float,x2:Float,y2:Float,w:Float) =
    drawLine(c,Offset(x,y),Offset(x2,y2),strokeWidth=w,cap=StrokeCap.Round)
private fun DrawScope.triangle(x:Float,y:Float,r:Float,c:Color) {
    drawPath(Path().apply { moveTo(x-r*.6f,y-r);lineTo(x+r,y);lineTo(x-r*.6f,y+r);close() },c)
}
