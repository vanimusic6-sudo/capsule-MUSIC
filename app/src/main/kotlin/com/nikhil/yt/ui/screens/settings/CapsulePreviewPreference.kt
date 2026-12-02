/* Capsule MUSIC — functional previews of selected preferences, GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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

internal enum class SettingPreviewKind { PLAYER, SWIPE, LYRICS, CROSSFADE }

/** The real setting and its demonstration share one surface. The preview
 * has no input or independent preference state; only the actual row changes values. */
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
    var visible by remember { mutableStateOf(false) }
    var played by remember(kind, value) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSurface
    val muted = scheme.onSurfaceVariant
    val accent = scheme.primary
    val moving = enabled && when (kind) {
        SettingPreviewKind.SWIPE -> value == "true"
        SettingPreviewKind.LYRICS -> value != "NONE"
        SettingPreviewKind.CROSSFADE -> (value.toIntOrNull() ?: 0) > 0
        SettingPreviewKind.PLAYER -> true
    }
    LaunchedEffect(visible, moving, kind, value) {
        if (visible && moving && !played) {
            phase.animateTo(1f, tween(1100, easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)))
            played = true
        }
    }
    Canvas(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .height(if (kind == SettingPreviewKind.PLAYER) 128.dp else 92.dp)
            .clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainer)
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
                    panel(140f-w/2f,top,w,w*.76f,8f,accent.copy(alpha=.26f))
                    drawCircle(accent.copy(alpha=.45f),w*.20f,Offset(140f,top+w*.38f))
                    drawCircle(scheme.surface, w*.055f, Offset(140f,top+w*.38f))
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
                    // Only enabled gestures move the same mock artwork slot.
                    val t = p
                    val x = 106f-54f*t
                    panel(36f,17f,208f,58f,14f,scheme.surface)
                    panel(x,23f,52f,46f,8f,accent.copy(alpha=.32f*(1f-.7f*t)))
                    panel(174f-54f*t,23f,52f,46f,8f,accent.copy(alpha=.16f+.2f*t))
                    bar(muted.copy(alpha=.55f),116f,80f,164f,80f,2f)
                    if (moving) {
                        bar(accent,130f,46f,150f,46f,2.5f)
                        bar(accent,135f,41f,130f,46f,2.5f)
                        bar(accent,135f,51f,130f,46f,2.5f)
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
}

private fun DrawScope.panel(x:Float,y:Float,w:Float,h:Float,r:Float,c:Color) =
    drawRoundRect(c,Offset(x,y),Size(w,h),CornerRadius(r))
private fun DrawScope.bar(c:Color,x:Float,y:Float,x2:Float,y2:Float,w:Float) =
    drawLine(c,Offset(x,y),Offset(x2,y2),strokeWidth=w,cap=StrokeCap.Round)
private fun DrawScope.triangle(x:Float,y:Float,r:Float,c:Color) {
    drawPath(Path().apply { moveTo(x-r*.6f,y-r);lineTo(x+r,y);lineTo(x-r*.6f,y+r);close() },c)
}
