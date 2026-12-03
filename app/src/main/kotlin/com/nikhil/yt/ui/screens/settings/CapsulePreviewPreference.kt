/* Capsule MUSIC — settings demonstrations, GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import com.nikhil.yt.ui.component.LocalCapsuleBackgroundMotionEnabled
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.cos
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collect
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
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

internal enum class SettingPreviewKind { PLAYER, SWIPE, LYRICS, CROSSFADE, BACKGROUND, MINI_BACKGROUND, CROP, LYRIC_ALIGNMENT, LYRIC_SEEK, LYRIC_SCROLL, VIDEO_AMBIENT, NAVIGATION, SILENCE, NORMALIZATION, BLUR, LYRIC_EXPAND, LYRIC_LINE, QUEUE_SWIPE, MUTE_PAUSE, QUEUE_SAVE }

@Composable
internal fun CapsulePreviewPreference(
    kind: SettingPreviewKind,
    value: String,
    enabled: Boolean = true,
    choices: List<String> = emptyList(),
    lightBackground: String = "DEFAULT",
    content: @Composable () -> Unit,
) {
    // The marker belongs to the same PreferenceEntry surface.
    val marker: @Composable () -> Unit = {
        when (kind) {
            SettingPreviewKind.CROSSFADE, SettingPreviewKind.SILENCE, SettingPreviewKind.NORMALIZATION ->
                AudioSettingDemonstration(kind, value, enabled)
            else -> if (choices.size > 1) {
                PreviewChoiceStack(kind, value, choices, enabled, lightBackground)
            } else CapsuleVisualSettingPreview(kind, value, enabled, lightBackground = lightBackground)
        }
    }
    CompositionLocalProvider(
        LocalSettingsCards provides true,
        LocalSettingsMarker provides marker,
        content = content,
    )
}

/** A read-only deck: the enclosing preference opens its normal selection dialog.
 * Only a committed value change starts the existing exchange animation. */
@Composable
private fun PreviewChoiceStack(
    kind: SettingPreviewKind, value: String, choices: List<String>, enabled: Boolean,
    lightBackground: String,
) {
    val selected = choices.indexOf(value).coerceAtLeast(0)
    val motionEnabled = LocalCapsuleBackgroundMotionEnabled.current
    var front by remember(kind) { mutableStateOf(value) }
    var back by remember(kind) { mutableStateOf(choices[(selected+1)%choices.size]) }
    var incoming by remember(kind) { mutableStateOf<String?>(null) }
    var direction by remember(kind) { mutableStateOf(1f) }
    val exchange = remember(kind) { Animatable(0f) }
    val scheme = MaterialTheme.colorScheme
    val currentValue by rememberUpdatedState(value)
    LaunchedEffect(kind, motionEnabled, choices) {
        snapshotFlow { currentValue }.collect { chosen ->
            val nextIndex=choices.indexOf(chosen)
            if(nextIndex<0) return@collect
            if(!motionEnabled || front==chosen) {
                front=chosen
                incoming=null
                exchange.snapTo(0f)
                if(back !in choices || back==front) back=choices[(nextIndex+1)%choices.size]
            } else {
                val shown=front
                direction=if(nextIndex>=choices.indexOf(shown))1f else -1f
                incoming=chosen
                exchange.snapTo(0f)
                exchange.animateTo(1f,PreviewStyle.deckTween())
                // Keep the outgoing card behind the new one; no abrupt rear-card replacement.
                front=chosen
                back=shown
                incoming=null
                exchange.snapTo(0f)
            }
        }
    }
    val h=settingPreviewHeight(kind)
    val stageHeight=h+48.dp
    val portrait=kind==SettingPreviewKind.PLAYER || kind==SettingPreviewKind.BACKGROUND
    val shape=RoundedCornerShape(PreviewStyle.CardRadius.dp)
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(stageHeight).padding(horizontal=6.dp),contentAlignment=Alignment.Center) {
            val active=incoming
            val p=if(active==null)0f else exchange.value.coerceIn(0f,1f)
            val behind=active ?: back
            // The lower card travels out from under the first, then crosses in depth.
            for ((index,choice) in listOf(behind,front).withIndex()) {
                val old=index==1
                val cardWidth=when {
                    portrait -> minOf(maxWidth*.43f,h*.59f)
                    kind==SettingPreviewKind.LYRICS -> minOf(maxWidth*.75f,280.dp)
                    else -> minOf(maxWidth*.59f,250.dp)
                }
                val pose=previewStickerPose(p,old,direction,cardWidth.value,h.value,maxWidth.value,stageHeight.value)
                val layer=pose.layer
                key(choice) {
                    Box(Modifier.size(cardWidth,h).zIndex(layer)
                        .graphicsLayer {
                            scaleX=pose.scale;scaleY=pose.scale
                            translationY=pose.yDp.dp.toPx()
                            translationX=pose.xDp.dp.toPx()
                            rotationZ=pose.rotation
                            alpha=1f
                        }.then(if(portrait || kind==SettingPreviewKind.MINI_BACKGROUND) Modifier else Modifier.clip(shape).background(scheme.surfaceContainerHighest).border(.8.dp,scheme.onSurface.copy(alpha=.23f),shape)),
                        contentAlignment=Alignment.Center) {
                        CapsuleVisualSettingPreview(kind,choice,enabled,lightBackground=lightBackground,
                            activePage=active==null && old, stacked=true)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=2.dp,bottom=12.dp),
            horizontalArrangement=Arrangement.spacedBy(5.dp,Alignment.CenterHorizontally)) {
            repeat(choices.size) { i ->
                Box(Modifier.size(width=if(selected==i)13.dp else 4.dp,height=4.dp)
                    .background(scheme.onSurface.copy(alpha=if(selected==i).65f else .18f),CircleShape))
            }
        }
    }
}

/** A bounded, two-card exchange. The outgoing sticker slides away while
 * the incoming sticker rises, then both settle without changing identity.
 * Fit rotated bounds to the actual available stage, including stroke margins. */
internal data class PreviewStickerPose(val xDp:Float,val yDp:Float,val scale:Float,val rotation:Float,val layer:Float)
internal fun previewStickerPose(
    progress:Float, outgoing:Boolean, direction:Float,
    cardWidth:Float, cardHeight:Float, stageWidth:Float, stageHeight:Float,
):PreviewStickerPose {
    val p=progress.coerceIn(0f,1f)
    val depth=if(outgoing)p else 1f-p
    val travel=(1f-abs(2f*p-1f)).coerceIn(0f,1f)
    val arc=travel*travel*(3f-2f*travel)
    val side=if(outgoing)-1f else 1f
    val rotation=.65f-4.2f*depth
    val rad=rotation*PI.toFloat()/180f
    val c=abs(cos(rad));val s=abs(sin(rad))
    val rotatedWidth=cardWidth*c+cardHeight*s
    val rotatedHeight=cardWidth*s+cardHeight*c
    val margin=4f
    val restScale=1f-.04f*depth
    val passingScale=minOf(restScale, (stageWidth*.5f-2f*margin).coerceAtLeast(0f)/rotatedWidth.coerceAtLeast(1f))
    val scale=minOf(restScale+(passingScale-restScale)*arc,
        (stageWidth-2f*margin).coerceAtLeast(0f)/rotatedWidth.coerceAtLeast(1f),
        (stageHeight-2f*margin).coerceAtLeast(0f)/rotatedHeight.coerceAtLeast(1f))
    val xLimit=((stageWidth-rotatedWidth*scale)*.5f-margin).coerceAtLeast(0f)
    val yLimit=((stageHeight-rotatedHeight*scale)*.5f-margin).coerceAtLeast(0f)
    val restX=7f-23f*depth
    val passingX=direction*side*stageWidth*.25f
    val x=(restX*(1f-arc)+passingX*arc).coerceIn(-xLimit,xLimit)
    val y=(5f*depth+(if(outgoing)-3f else 2f)*arc).coerceIn(-yLimit,yLimit)
    return PreviewStickerPose(x,y,scale,rotation,if(outgoing==(p<.5f))2f else 0f)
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
    val motionEnabled = LocalCapsuleBackgroundMotionEnabled.current
    val effect = animateFloatAsState(target, PreviewStyle.tween(320,motionEnabled), label = "audio-preview-state")
    val phase = remember(kind) { Animatable(0f) }
    var visible by remember { mutableStateOf(false) }
    var played by remember(kind) { mutableStateOf(false) }

    LaunchedEffect(visible, moving, kind, value, motionEnabled) {
        if (visible && moving && !played && motionEnabled) {
            phase.snapTo(0f)
            phase.animateTo(1f, PreviewStyle.tween(1100))
            played = true
        } else if(!moving || !motionEnabled) {
            phase.animateTo(0f,PreviewStyle.tween(220,motionEnabled))
            played=false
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
                        bar(if(quiet) muted.copy(alpha=.65f*(1f-state)*(1f-state)) else ink.copy(alpha=.60f),x,45f-h,x,45f+h,if(quiet) 1.5f*(1f-state) else 1.8f)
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
                    if(span>.1f) panel(start,8f,span*2f,69f,7f,accent.copy(alpha=.065f))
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
                    if(state>.001f) drawCircle(ink.copy(alpha=state),3f,Offset(left+(right-left)*motion,82f))
                }
                else -> Unit
            }
        }
    }
}

private fun DrawScope.panel(x:Float,y:Float,w:Float,h:Float,r:Float,c:Color) =
    drawRoundRect(c,Offset(x,y),Size(w,h),CornerRadius(r.coerceAtMost(minOf(w,h)*.5f)))
private fun DrawScope.bar(c:Color,x:Float,y:Float,x2:Float,y2:Float,w:Float) =
    markerLine(c,x,y,x2,y2,w.coerceAtLeast(.15f))
