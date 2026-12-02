/* Capsule MUSIC — original vector settings illustrations. GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

internal enum class SettingsBannerKind {
    APPEARANCE, PLAYBACK, CONTENT, PRIVACY, VIDEO, CUSTOMIZE, LAB, NETWORK, STORAGE, BACKUP, LYRICS, ACCOUNT, SOCIAL
}

/** One short, cancellable entry illustration. No infinite animation, bitmap,
 * remote asset, readback or new dependency. Draw state is read only in Canvas. */
@Composable
internal fun CapsuleSettingsBanner(
    kind: SettingsBannerKind,
    modifier: Modifier = Modifier,
    horizontalInset: Dp = 16.dp,
) {
    val phase = remember(kind) { Animatable(0f) }
    var visible by remember(kind) { mutableStateOf(false) }
    var played by remember(kind) { mutableStateOf(false) }
    val palette = MaterialTheme.colorScheme
    val ink = palette.onSurface
    val accent = when (kind) {
        SettingsBannerKind.APPEARANCE, SettingsBannerKind.CUSTOMIZE -> Color(0xFF9C8CE5)
        SettingsBannerKind.PLAYBACK, SettingsBannerKind.LYRICS -> Color(0xFF76B9DF)
        SettingsBannerKind.VIDEO -> Color(0xFFDA9B83)
        SettingsBannerKind.PRIVACY, SettingsBannerKind.STORAGE -> Color(0xFF70B8A4)
        else -> palette.primary
    }
    LaunchedEffect(visible, kind) {
        if (visible && !played) {
            phase.animateTo(1f, tween(1250, easing = CubicBezierEasing(0.19f, 0.72f, 0.25f, 1f)))
            played = true
        }
    }
    Canvas(
        modifier.fillMaxWidth().padding(horizontal = horizontalInset, vertical = 8.dp)
            .height(124.dp).clip(RoundedCornerShape(22.dp))
            .onGloballyPositioned {
                val bounds = it.boundsInWindow()
                visible = bounds.width > 0f && bounds.height >= it.size.height * 0.35f
            },
    ) {
        val p = phase.value.coerceIn(0f, 1f)
        drawRect(Brush.linearGradient(listOf(palette.surfaceContainerHigh,
            accent.copy(alpha = 0.20f), palette.surfaceContainerLow)))
        val unit = minOf(size.width / 320f, size.height / 124f)
        if (unit <= 0f) return@Canvas
        withTransform({
            translate((size.width - 320f * unit) / 2f, (size.height - 124f * unit) / 2f)
            scale(unit, unit, Offset.Zero)
        }) {
            val glow = accent.copy(alpha = 0.13f)
            drawCircle(glow, 55f, Offset(264f, 18f))
            drawCircle(glow, 43f, Offset(58f, 104f))
            for (i in 0..2) {
                drawCircle(ink.copy(alpha = 0.055f), 2f, Offset(20f + i * 9f, 18f))
            }
            val shift = 14f * (1f - p)
            when (kind) {
                SettingsBannerKind.PLAYBACK -> {
                    card(44f, 33f + shift, 232f, 65f, 21f, ink, accent)
                    drawCircle(accent.copy(alpha = .22f), 23f, Offset(79f, 65f + shift))
                    triangle(76f, 65f + shift, 12f, ink)
                    for (i in 0..14) {
                        val h = 6f + 18f * kotlin.math.abs(sin(i * 1.19f + p * 2.4f))
                        line(accent, 119f + i * 9f, 64f + shift - h / 2f, 119f + i * 9f, 64f + shift + h / 2f, 3f)
                    }
                    line(ink.copy(alpha = .17f), 121f, 85f + shift, 249f, 85f + shift, 3f)
                    line(accent, 121f, 85f + shift, 121f + 104f * p, 85f + shift, 3f)
                }
                SettingsBannerKind.APPEARANCE -> {
                    for (i in 0..2) {
                        val x = 52f + i * 63f
                        val y = 24f + (1f - p) * (18f - i * 4f) + (i % 2) * 12f
                        card(x, y, 78f, 78f, 17f, ink, accent.copy(alpha = .85f - i * .15f))
                        drawRoundRect(Brush.linearGradient(listOf(accent.copy(alpha=.50f), ink.copy(alpha=.05f))),
                            Offset(x+8f,y+8f),Size(62f,39f),CornerRadius(9f))
                        line(ink.copy(alpha=.55f),x+12f,y+56f,x+56f,y+56f,3f)
                        line(ink.copy(alpha=.25f),x+12f,y+65f,x+42f,y+65f,3f)
                    }
                }
                SettingsBannerKind.VIDEO -> {
                    val w = 80f + 118f * p
                    val h = 80f - 13f * p
                    card(160f-w/2f,62f-h/2f,w,h,16f,ink,accent)
                    drawRoundRect(Brush.linearGradient(listOf(accent.copy(alpha=.45f),ink.copy(alpha=.06f))),
                        Offset(166f-w/2f,68f-h/2f),Size(w-12f,h-12f),CornerRadius(10f))
                    triangle(160f,62f,17f,ink)
                }
                SettingsBannerKind.LYRICS -> {
                    card(53f,20f,214f,88f,18f,ink,accent)
                    for(i in 0..4) {
                        val y=36f+i*14f
                        val active=i==2
                        val length=if(active) 40f+128f*p else 120f-(i%2)*28f
                        line(if(active) accent else ink.copy(alpha=.18f+i*.025f),77f,y,77f+length,y,if(active) 6f else 4f)
                    }
                }
                SettingsBannerKind.STORAGE -> {
                    card(51f,35f,218f,61f,18f,ink,accent)
                    val widths=listOf(72f,42f,31f,29f)
                    var x=67f
                    widths.forEachIndexed { i,w ->
                        drawRoundRect(accent.copy(alpha=.85f-i*.17f),Offset(x,71f),Size(w*p,10f),CornerRadius(5f))
                        x+=w+3f
                    }
                    line(ink.copy(alpha=.65f),160f,17f+shift,160f,53f,3f)
                    line(ink.copy(alpha=.65f),149f,43f,160f,54f,3f)
                    line(ink.copy(alpha=.65f),160f,54f,171f,43f,3f)
                }
                SettingsBannerKind.PRIVACY -> {
                    val path=Path().apply { moveTo(160f,17f+shift);lineTo(204f,32f+shift);lineTo(204f,61f+shift)
                        cubicTo(204f,83f+shift,181f,99f+shift,160f,108f+shift)
                        cubicTo(139f,99f+shift,116f,83f+shift,116f,61f+shift);lineTo(116f,32f+shift);close() }
                    drawPath(path,accent.copy(alpha=.23f));drawPath(path,accent,style=Stroke(2.4f))
                    line(ink,144f,62f+shift,156f,74f+shift,4f)
                    line(ink,156f,74f+shift,179f,49f+shift,4f)
                }
                SettingsBannerKind.CUSTOMIZE -> {
                    card(87f, 13f, 146f, 98f, 17f, ink, accent)
                    for (i in 0..2) {
                        val x = 101f + i * 39f
                        val y = 30f + (1f-p) * (i-1) * 12f
                        drawRoundRect(accent.copy(alpha = .18f+i*.10f), Offset(x,y),Size(33f,30f),CornerRadius(8f))
                    }
                    line(ink.copy(alpha=.2f),107f,75f,211f,75f,4f)
                    drawCircle(accent, 6f, Offset(119f+70f*p,75f))
                    line(ink.copy(alpha=.2f),107f,90f,211f,90f,4f)
                    drawCircle(accent, 6f, Offset(199f-56f*p,90f))
                }
                SettingsBannerKind.CONTENT -> {
                    val center = Offset(160f,62f)
                    drawCircle(accent.copy(alpha=.13f),45f,center)
                    drawCircle(accent.copy(alpha=.75f),45f,center,style=Stroke(2f))
                    drawOval(accent.copy(alpha=.52f), Offset(139f,17f), Size(42f,90f),style=Stroke(1.7f))
                    line(accent.copy(alpha=.52f),115f,62f,205f,62f,1.7f)
                    for (i in 0..2) {
                        val y = 31f + i*31f
                        val x = if(i%2==0) 83f-shift else 231f+shift
                        drawCircle(ink.copy(alpha=.12f),11f,Offset(x,y))
                        drawCircle(accent,3.5f,Offset(x,y))
                    }
                }
                SettingsBannerKind.LAB -> {
                    val flask=Path().apply {
                        moveTo(145f,20f);lineTo(175f,20f);lineTo(175f,45f)
                        lineTo(204f,93f);quadraticBezierTo(210f,106f,192f,106f)
                        lineTo(128f,106f);quadraticBezierTo(110f,106f,116f,93f)
                        lineTo(145f,45f);close()
                    }
                    drawPath(flask,accent.copy(alpha=.20f))
                    drawPath(flask,accent,style=Stroke(2.4f))
                    for(i in 0..4) {
                        drawCircle(accent.copy(alpha=.36f+i*.10f),3f+i*.7f,
                            Offset(139f+i*10f,91f-i*8f-shift))
                    }
                    line(ink.copy(alpha=.6f),140f,20f,180f,20f,3f)
                }
                SettingsBannerKind.BACKUP -> {
                    card(65f,34f,190f,64f,17f,ink,accent)
                    for(i in 0..2) {
                        val y=43f+i*15f
                        line(ink.copy(alpha=.27f),81f,y,157f,y,3f)
                        drawCircle(accent.copy(alpha=.7f),2.5f,Offset(233f,y))
                    }
                    drawCircle(accent.copy(alpha=.22f),26f,Offset(192f,65f))
                    line(accent,192f,83f,192f,54f-shift,3.5f)
                    line(accent,181f,65f-shift,192f,54f-shift,3.5f)
                    line(accent,203f,65f-shift,192f,54f-shift,3.5f)
                }
                SettingsBannerKind.ACCOUNT, SettingsBannerKind.SOCIAL -> {
                    val xs = if (kind == SettingsBannerKind.ACCOUNT) listOf(160f) else listOf(106f,214f)
                    xs.forEach { x ->
                        drawCircle(accent.copy(alpha=.16f),43f,Offset(x,62f))
                        drawCircle(accent,13f,Offset(x,43f+shift))
                        drawRoundRect(ink.copy(alpha=.52f),Offset(x-21f,63f+shift),Size(42f,25f),CornerRadius(13f))
                    }
                    if (xs.size == 2) line(accent,149f,62f,149f+22f*p,62f,3f)
                    else drawCircle(ink.copy(alpha=.20f),43f,Offset(160f,62f),style=Stroke(1.5f))
                }
                SettingsBannerKind.NETWORK -> {
                    val nodes=listOf(Offset(58f,63f),Offset(122f,29f),Offset(160f,82f),Offset(223f,35f),Offset(266f,78f))
                    val edges=listOf(0 to 1,0 to 2,1 to 2,1 to 3,2 to 3,2 to 4,3 to 4)
                    edges.forEachIndexed { i,(a,b) ->
                        val t=(p*1.5f-i*.055f).coerceIn(0f,1f)
                        drawLine(accent.copy(alpha=.48f),nodes[a],nodes[a]+(nodes[b]-nodes[a])*t,strokeWidth=2f,cap=StrokeCap.Round)
                    }
                    nodes.forEachIndexed { i,n ->
                        drawCircle(accent.copy(alpha=.14f),15f,n)
                        drawCircle(if(i==2) accent else ink.copy(alpha=.75f),5f+2f*p,n)
                    }
                }
            }
        }
    }
}

private fun DrawScope.card(x:Float,y:Float,w:Float,h:Float,r:Float,ink:Color,accent:Color) {
    drawRoundRect(ink.copy(alpha=.065f),Offset(x,y),Size(w,h),CornerRadius(r))
    drawRoundRect(accent.copy(alpha=.42f),Offset(x,y),Size(w,h),CornerRadius(r),style=Stroke(1.4f))
}
private fun DrawScope.line(c:Color,x:Float,y:Float,x2:Float,y2:Float,w:Float) =
    drawLine(c,Offset(x,y),Offset(x2,y2),strokeWidth=w,cap=StrokeCap.Round)
private fun DrawScope.triangle(x:Float,y:Float,r:Float,c:Color) {
    drawPath(Path().apply { moveTo(x-r*.60f,y-r);lineTo(x+r,y);lineTo(x-r*.60f,y+r);close() },c)
}
