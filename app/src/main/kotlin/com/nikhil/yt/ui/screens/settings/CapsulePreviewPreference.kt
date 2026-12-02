/* Capsule MUSIC — settings demonstrations, GPL-3.0. */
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
import androidx.compose.runtime.CompositionLocalProvider
import com.nikhil.yt.ui.component.LocalSettingsMarker
import com.nikhil.yt.ui.component.LocalSettingsCards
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

internal enum class SettingPreviewKind { PLAYER, SWIPE, LYRICS, CROSSFADE, BACKGROUND, MINI_BACKGROUND, CROP, LYRIC_ALIGNMENT, LYRIC_SEEK, LYRIC_SCROLL, VIDEO_AMBIENT, NAVIGATION, SILENCE, NORMALIZATION, BLUR, LYRIC_EXPAND, LYRIC_LINE, QUEUE_SWIPE, MUTE_PAUSE, QUEUE_SAVE }

@Composable
internal fun CapsulePreviewPreference(
    kind: SettingPreviewKind,
    value: String,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    // The marker belongs to the same PreferenceEntry surface.
    val marker: @Composable () -> Unit = {
        when (kind) {
            SettingPreviewKind.CROSSFADE, SettingPreviewKind.SILENCE, SettingPreviewKind.NORMALIZATION ->
                AudioSettingDemonstration(kind, value, enabled)
            else -> CapsuleVisualSettingPreview(kind, value, enabled)
        }
    }
    CompositionLocalProvider(
        LocalSettingsCards provides true,
        LocalSettingsMarker provides marker,
        content = content,
    )
}

/** The audio illustrations deliberately retain the approved waveforms and reversible geometry.
 * They have no playback connection or replay handler; their enclosing preference owns taps. */
@Composable
private fun AudioSettingDemonstration(kind: SettingPreviewKind, value: String, enabled: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSurface
    val muted = scheme.onSurfaceVariant
    val accent = scheme.primary
    val target = if (!enabled) 0f else when (kind) {
        SettingPreviewKind.CROSSFADE -> (value.toIntOrNull() ?: 0).coerceIn(0, 10) / 10f
        else -> if (value == "true") 1f else 0f
    }
    val moving = target > 0f
    val effect = remember(kind) { Animatable(target) }
    val phase = remember(kind) { Animatable(0f) }
    var visible by remember { mutableStateOf(false) }
    var played by remember(kind, value) { mutableStateOf(false) }
    LaunchedEffect(visible, target) {
        if (visible) effect.animateTo(target, tween(520, easing = CubicBezierEasing(.2f, .0f, .2f, 1f)))
        else effect.snapTo(target)
    }
    LaunchedEffect(visible, moving, kind, value) {
        if (visible && moving && !played) {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(1100, easing = CubicBezierEasing(.25f,.1f,.25f,1f)))
            played = true
        }
    }
    Canvas(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .height(82.dp).clip(RoundedCornerShape(12.dp))
            .onGloballyPositioned {
                val b = it.boundsInWindow()
                visible = b.width > 0f && b.height >= it.size.height * .5f
            },
    ) {
        val motion = phase.value.coerceIn(0f,1f)
        val state = effect.value.coerceIn(0f,1f)
        val u = minOf(size.width / 280f, size.height / 92f)
        if (u <= 0f) return@Canvas
        withTransform({
            translate((size.width - 280f*u)/2f,(size.height-92f*u)/2f)
            scale(u,u,Offset.Zero)
        }) {
            when (kind) {
                SettingPreviewKind.SILENCE -> {
                    val left=23f; val step=6.5f; val removed=8f*step*state
                    drawRoundRect(accent.copy(alpha=.08f*(1f-state)),Offset(left+12f*step,16f),Size(8f*step*(1f-state),58f),CornerRadius(5f))
                    for (i in 0..35) {
                        val quiet=i in 12..19
                        val x=left+i*step-(if(i>=20)removed else if(quiet)(i-12)*step*state else 0f)
                        if(quiet && state >= .96f) continue
                        val h=if(quiet) 2f else 6f+17f*abs(sin(i*1.73f))
                        bar(if(quiet) muted.copy(alpha=.65f*(1f-state)) else ink.copy(alpha=.60f),x,45f-h,x,45f+h,if(quiet) 1.5f*(1f-state) else 1.8f)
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
                        panel(x,12f,110f,66f,9f,scheme.surfaceContainer.copy(alpha=.50f))
                        for(j in 0..11) {
                            val bx=x+11f+j*8f
                            val h=(5f+16f*abs(sin(j*1.91f+i)))*level
                            bar(if(i==0)ink.copy(alpha=.78f) else accent,bx,39f-h,bx,39f+h,2f)
                        }
                        bar(muted.copy(alpha=.25f),x+10f,70f,x+100f,70f,2f)
                        bar(accent,x+10f,70f,x+10f+90f*level,70f,2f)
                    }
                }
                SettingPreviewKind.CROSSFADE -> {
                    val mid=140f
                    val span=state*69f
                    val left=21f; val right=259f
                    val a=muted.copy(alpha=.72f); val b=accent.copy(alpha=.78f)
                    val start=mid-span; val end=mid+span
                    if(span>.1f) panel(start,9f,span*2f,65f,7f,accent.copy(alpha=.09f))
                    for(i in 0..38) {
                        val x=left+i*(right-left)/38f
                        val out=if(span<.1f) {if(x<mid)1f else 0f} else ((end-x)/(2f*span)).coerceIn(0f,1f)
                        val incoming=1f-out
                        val h=4f+9f*abs(sin(i*1.71f))
                        if(out>.01f)bar(a,x,30f-h*out,x,30f+h*out,3f)
                        if(incoming>.01f)bar(b,x,61f-h*incoming,x,61f+h*incoming,3f)
                    }
                    bar(a,left,82f,start,82f,2f)
                    if(span>.1f) bar(accent,start,82f,end,82f,3f)
                    bar(b,end,82f,right,82f,2f)
                    if(moving) drawCircle(ink,3f,Offset(left+(right-left)*motion,82f))
                }
                else -> Unit
            }
        }
    }
}

private fun DrawScope.panel(x:Float,y:Float,w:Float,h:Float,r:Float,c:Color) =
    drawRoundRect(c,Offset(x,y),Size(w,h),CornerRadius(r))
private fun DrawScope.bar(c:Color,x:Float,y:Float,x2:Float,y2:Float,w:Float) =
    drawLine(c,Offset(x,y),Offset(x2,y2),strokeWidth=w,cap=StrokeCap.Round)
