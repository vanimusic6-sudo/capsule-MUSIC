/* Capsule MUSIC — local UI-only previews. GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikhil.yt.R
import com.nikhil.yt.constants.MiniPlayerBackgroundStyle
import com.nikhil.yt.constants.PlayerBackgroundStyle
import com.nikhil.yt.ui.player.MiniPlayerSurface
import com.nikhil.yt.ui.player.PlayerBackground
import com.nikhil.yt.ui.player.STATIC_BACKGROUND_TIME_MS
import com.nikhil.yt.ui.component.LocalCapsuleBackgroundMotionEnabled
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlin.math.floor
import kotlin.math.roundToInt

private val previewPalette = listOf(Color(0xFF777A80), Color(0xFF92949A), Color(0xFFAFABA6))
private val demoTitles = listOf("Afterglow", "Blue hour", "Daybreak")
private val demoLyrics = listOf("The night is falling", "We follow the light", "Into the morning", "Where the sky begins")

/** No fake media session, no generic tap-to-replay, no network, no permanent clocks.
 * Only actual interactive settings install gesture handlers. Real player materials
 * render sample data in the same composables used during playback. */
internal fun settingPreviewHeight(kind: SettingPreviewKind): Dp = when(kind) {
    SettingPreviewKind.PLAYER, SettingPreviewKind.BACKGROUND -> 192.dp
    SettingPreviewKind.MINI_BACKGROUND -> 92.dp
    SettingPreviewKind.SWIPE -> 126.dp
    SettingPreviewKind.VIDEO_AMBIENT, SettingPreviewKind.NAVIGATION -> 132.dp
    SettingPreviewKind.CROP -> 110.dp
    SettingPreviewKind.BLUR, SettingPreviewKind.LYRIC_EXPAND, SettingPreviewKind.LYRIC_LINE,
    SettingPreviewKind.QUEUE_SWIPE, SettingPreviewKind.MUTE_PAUSE, SettingPreviewKind.QUEUE_SAVE -> 96.dp
    else -> 144.dp
}

@Composable
internal fun CapsuleVisualSettingPreview(kind: SettingPreviewKind, value: String, enabled: Boolean, lightBackground: String = "DEFAULT", activePage: Boolean = true, stacked: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val motionEnabled = LocalCapsuleBackgroundMotionEnabled.current
    var visible by remember { mutableStateOf(false) }
    val target = if (enabled && value == "true") 1f else 0f
    // Keep a single reversible progress; layout visibility must not snap it on a toggle.
    val state = animateFloatAsState(target, tween(if(motionEnabled) 460 else 0), label="visual-preview-state")
    val time = remember(kind) { Animatable(0f) }
    var demonstrated by remember(kind, value) { mutableStateOf(false) }
    val temporal = when (kind) {
        SettingPreviewKind.BACKGROUND -> value in listOf("GLOW_ANIMATED", "CAPSULE_STAR", "NEBULA")
        SettingPreviewKind.MINI_BACKGROUND -> value in listOf("COLOR_FLOW", "CAPSULE_STAR", "NEBULA")
        SettingPreviewKind.LYRICS -> value != "NONE"
        SettingPreviewKind.LYRIC_SCROLL, SettingPreviewKind.VIDEO_AMBIENT -> target > 0f
        else -> false
    }
    LaunchedEffect(visible, value, temporal, motionEnabled, activePage) {
        if (visible && activePage && temporal && motionEnabled && !demonstrated) {
            time.snapTo(0f)
            time.animateTo(1f, tween(1500))
            demonstrated = true
        } else if (!temporal || !motionEnabled) time.animateTo(0f, tween(if(motionEnabled) 460 else 0))
    }
    val sharedClock = remember(time) { derivedStateOf { STATIC_BACKGROUND_TIME_MS + (time.value * 2400f).toLong() } }
    val height = settingPreviewHeight(kind)
    Box(
        Modifier.fillMaxWidth().padding(start=if(stacked) 0.dp else 12.dp,end=if(stacked) 0.dp else 12.dp,bottom=if(stacked) 0.dp else 12.dp)
            .height(height)
            .onGloballyPositioned {
                val b=it.boundsInWindow()
                visible=b.width>0f && b.height >= it.size.height*.5f
            },
        contentAlignment = Alignment.Center,
    ) {
        when(kind) {
            SettingPreviewKind.PLAYER -> LayoutMarker(if(value=="IMMERSIVE") 1f else 0f, clock=sharedClock, stacked=stacked)
            SettingPreviewKind.BACKGROUND ->
                LayoutMarker(0f,
                    background=PlayerBackgroundStyle.entries.firstOrNull { it.name==value } ?: PlayerBackgroundStyle.DEFAULT,
                    clock=sharedClock, stacked=stacked)
            SettingPreviewKind.MINI_BACKGROUND -> MiniMaterialMarker(value, sharedClock, stacked)
            SettingPreviewKind.SWIPE -> DemoSwipe(enabled=target>0f,motionEnabled=motionEnabled,progress=state.value)
            SettingPreviewKind.CROP -> DemoCrop(state.value)
            SettingPreviewKind.VIDEO_AMBIENT -> DemoVideo(state.value,time.value)
            SettingPreviewKind.NAVIGATION -> DemoNavigation(state.value)
            SettingPreviewKind.LYRICS, SettingPreviewKind.LYRIC_ALIGNMENT, SettingPreviewKind.LYRIC_SEEK, SettingPreviewKind.LYRIC_SCROLL ->
                DemoLyrics(kind,value,target>0f,state.value,time.value,motionEnabled)
            SettingPreviewKind.BLUR, SettingPreviewKind.LYRIC_EXPAND, SettingPreviewKind.LYRIC_LINE,
            SettingPreviewKind.QUEUE_SWIPE, SettingPreviewKind.MUTE_PAUSE, SettingPreviewKind.QUEUE_SAVE ->
                CompactBehaviorMarker(kind, state.value)
            else -> Unit
        }
    }
}

/** Quiet neutral sample surfaces: light and depth, no illustrative content. */
@Composable
private fun DemoCover(index: Int, modifier: Modifier, radius: Dp = 9.dp) {
    val scheme=MaterialTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(radius)).background(scheme.surfaceContainerHighest)) {
        StickerCanvas(Modifier.fillMaxSize(),70f,70f) { ink,_,_ ->
            markerWash(ink,0f,0f,70f,70f,4f,if(Math.floorMod(index,2)==0).72f else .46f)
        }
    }
}
@Composable
private fun DemoProgress(progress:Float, ink:Color, modifier:Modifier=Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(ink.copy(alpha=.19f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f,1f)).fillMaxHeight().background(ink,CircleShape))
    }
}

/** Use the same vector glyphs as playback, without installing a player or session. */
private fun DrawScope.previewGlyph(painter:Painter, ink:Color, x:Float,y:Float,extent:Float) {
    translate(x-extent*.5f,y-extent*.5f) {
        with(painter) { draw(Size(extent,extent),colorFilter=ColorFilter.tint(ink)) }
    }
}

/** Player designs share the actual transport layout; only the artwork and scene differ.
 * Light has an inset square, while Immersion carries the artwork tone into the controls. */
@Composable
private fun LayoutMarker(immersive: Float, background: PlayerBackgroundStyle = PlayerBackgroundStyle.DEFAULT, clock: State<Long>, stacked:Boolean=false) {
    val scheme=MaterialTheme.colorScheme
    val immersion=immersive>.5f
    val shape=RoundedCornerShape(9.dp)
    val repeat=painterResource(R.drawable.capsule_transport_repeat)
    val previous=painterResource(R.drawable.capsule_transport_previous)
    val next=painterResource(R.drawable.capsule_transport_next)
    val more=painterResource(R.drawable.capsule_transport_more)
    val shuffle=painterResource(R.drawable.capsule_transport_shuffle)
    val sleep=painterResource(R.drawable.capsule_soft_bedtime)
    val music=painterResource(R.drawable.ic_music)
    val video=painterResource(R.drawable.capsule_setting_video)
    val heart=painterResource(R.drawable.favorite_border)
    val collapse=painterResource(R.drawable.expand_more)
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val w=minOf(maxWidth,maxHeight*.59f)
        val h=w/.59f
        val material=if(immersion) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh
        Box(Modifier.width(w).height(h).clip(shape).background(material)) {
            if(!immersion && background!=PlayerBackgroundStyle.DEFAULT)
                PlayerBackground(background,previewPalette,animated=false,sharedAnimationTime=clock)
            StickerCanvas(Modifier.fillMaxSize().padding(2.dp),112f,190f) { normalInk,paper,accent ->
                val custom=!immersion && background!=PlayerBackgroundStyle.DEFAULT
                val ink=if(custom) Color.White.copy(alpha=.9f) else normalInk
                val artTone=lerp(scheme.surfaceContainerHighest,scheme.onSurface,.23f)
                val artLight=lerp(artTone,scheme.onSurface,.08f)
                if(immersion) {
                    // Match the actual 60% artwork / 55% controls overlap.
                    // No horizontal seam: a quiet empty cover dissolves into the page.
                    drawRoundRect(
                        brush=Brush.verticalGradient(
                            0f to artLight,.44f to artTone,1f to material,
                            startY=2f,endY=114f),
                        topLeft=Offset(2f,2f),size=Size(108f,112f),cornerRadius=CornerRadius(7f))
                } else {
                    previewGlyph(collapse,ink.copy(alpha=.63f),12f,10f,10f)
                    markerText(ink.copy(alpha=.40f),47f,10f,18f,1.5f)
                    previewGlyph(more,ink.copy(alpha=.60f),100f,10f,9f)
                    // The artwork and transport share the same outer edges in Light.
                    markerFrame(ink.copy(alpha=.48f),10f,19f,92f,92f,7f)
                    markerWash(ink,11f,20f,90f,90f,6f,.95f)
                }
                // Keep one clean contour on the sticker; no double frame around the phone.
                markerFrame(ink.copy(alpha=.67f),1f,1f,110f,188f,8f)
                val metaY=if(immersion) 109f else 114f
                val progressY=metaY+16f
                val modeY=progressY+10f
                val transportY=modeY+13f
                markerText(ink,10f,metaY,59f,2.9f)
                markerText(ink.copy(alpha=.53f),10f,metaY+6f,39f,1.9f)
                previewGlyph(heart,ink,95f,metaY+2f,13f)
                // Real player uses a rounded track without a visible thumb.
                markerText(ink.copy(alpha=.21f),11f,progressY,90f,3f)
                markerText(ink,11f,progressY,48f,3f)
                markerText(ink.copy(alpha=.43f),11f,progressY+6f,8f,1.15f)
                markerText(ink.copy(alpha=.43f),93f,progressY+6f,8f,1.15f)
                // Shuffle | audio/video | sleep timer, exactly as in CapsuleLightModeItem.
                previewGlyph(shuffle,ink.copy(alpha=.69f),17f,modeY+5f,10f)
                markerFrame(ink.copy(alpha=.37f),30f,modeY,52f,11f,4f)
                drawRoundRect(ink.copy(alpha=.13f),Offset(31.5f,modeY+1.5f),Size(24f,8f),CornerRadius(3f))
                previewGlyph(music,ink,43f,modeY+5.5f,7f)
                previewGlyph(video,ink.copy(alpha=.55f),69f,modeY+5.5f,7f)
                previewGlyph(sleep,ink.copy(alpha=.69f),95f,modeY+5f,10f)
                // Repeat | previous | orbital play | next | more.
                markerFrame(ink.copy(alpha=.36f),10f,transportY,92f,23f,5f,ink.copy(alpha=.035f))
                previewGlyph(repeat,ink.copy(alpha=.70f),19f,transportY+11.5f,10f)
                previewGlyph(previous,ink,36f,transportY+11.5f,11f)
                drawCircle(ink.copy(alpha=.19f),8.1f,Offset(56f,transportY+11.5f),style=Stroke(1.2f))
                drawArc(ink,startAngle=-90f,sweepAngle=232f,useCenter=false,
                    topLeft=Offset(47.9f,transportY+3.4f),size=Size(16.2f,16.2f),
                    style=Stroke(1.35f,cap=StrokeCap.Round))
                markerPlay(ink,53.7f,transportY+7.8f,7.5f)
                previewGlyph(next,ink,76f,transportY+11.5f,11f)
                previewGlyph(more,ink.copy(alpha=.70f),93f,transportY+11.5f,10f)
                markerText(ink.copy(alpha=.49f),40f,184f,32f,1.9f)
            }
        }
    }
}

/** The real mini layout: circular art/play/progress, title, artist, heart. */
@Composable
private fun MiniMaterialMarker(value:String,clock:State<Long>,stacked:Boolean) {
    val scheme=MaterialTheme.colorScheme
    val style=MiniPlayerBackgroundStyle.entries.firstOrNull{it.name==value} ?: MiniPlayerBackgroundStyle.THEME
    val shape=RoundedCornerShape(16.dp)
    val heart=painterResource(R.drawable.favorite_border)
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val w=minOf(maxWidth*.96f,240.dp)
        MiniPlayerSurface(style=style,pureBlack=false,colors=previewPalette,animated=false,sharedAnimationTime=clock,
            glassShape=shape,modifier=Modifier.width(w).height(w*.27f).clip(shape)) {
            StickerCanvas(Modifier.fillMaxSize(),220f,60f) { defaultInk,_,_ ->
                val ink=if(style==MiniPlayerBackgroundStyle.THEME) defaultInk else Color.White.copy(alpha=.86f)
                markerFrame(ink.copy(alpha=.56f),1f,1f,218f,58f,16f)
                drawCircle(ink.copy(alpha=.22f),21f,Offset(31f,30f),style=Stroke(1.5f))
                drawArc(ink,startAngle=-90f,sweepAngle=212f,useCenter=false,topLeft=Offset(10f,9f),size=Size(42f,42f),style=Stroke(2f,cap=StrokeCap.Round))
                drawCircle(ink.copy(alpha=.13f),17.5f,Offset(31f,30f))
                markerPlay(ink,27f,23f,14f)
                markerText(ink,62f,24f,80f,3.0f)
                markerText(ink.copy(alpha=.52f),62f,36f,57f,2.0f)
                drawCircle(ink.copy(alpha=.50f),17f,Offset(190f,30f),style=Stroke(1.1f))
                previewGlyph(heart,ink,190f,30f,19f)
            }
        }
    }
}

/** Crop the same muted artwork; the excluded sides remain as ghost guides. */
@Composable
private fun DemoCrop(progress:Float) {
    StickerCanvas(Modifier.fillMaxSize(),240f,100f) { ink,paper,accent ->
        rotate(-8f,Offset(120f,50f)) {
            markerFrame(ink.copy(alpha=.35f),51f,14f,138f,72f,7f)
            markerWash(ink,52f,15f,136f,70f,5f,.28f)
            val w=138f-66f*progress
            val x=120f-w*.5f
            markerFrame(ink,x,14f,w,72f,7f,paper)
            markerWash(ink,x+2f,16f,w-4f,68f,5f,.78f)
            if(progress>.01f) {
                markerDash(ink.copy(alpha=.45f*progress),51f,9f,x,9f)
                markerDash(ink.copy(alpha=.45f*progress),x+w,91f,189f,91f)
                markerArrow(accent.copy(alpha=.75f*progress),38f,50f,x-5f,50f)
                markerArrow(accent.copy(alpha=.75f*progress),202f,50f,x+w+5f,50f)
            }
        }
    }
}

@Composable
private fun DemoSwipe(enabled:Boolean,motionEnabled:Boolean,progress:Float) {
    val scope=rememberCoroutineScope()
    val position=remember { Animatable(0f) }
    val swipeHint=stringResource(R.string.capsule_preview_swipe)
    val next=stringResource(R.string.capsule_preview_next)
    val previous=stringResource(R.string.capsule_preview_previous)
    var dragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(enabled) {
        if(!enabled) {
            settling?.cancel()
            val start=if(dragging) dragPosition else position.value
            position.snapTo(start)
            dragging=false
            if(motionEnabled) position.animateTo(start.roundToInt().toFloat(),spring(dampingRatio=.93f,stiffness=260f))
            else position.snapTo(start.roundToInt().toFloat())
        }
    }
    suspend fun settle(target:Float) {
        if(motionEnabled) position.animateTo(target.coerceIn(-999f,999f),spring(dampingRatio=.9f,stiffness=300f))
        else position.snapTo(target.coerceIn(-999f,999f))
    }
    val gesture=if(enabled) Modifier.pointerInput(motionEnabled) {
        var origin=0f
        detectHorizontalDragGestures(
            onDragStart={
                settling?.cancel()
                origin=if(dragging)dragPosition else position.value
                dragPosition=origin
                dragging=true
            },
            onHorizontalDrag={change,amount ->
                change.consume()
                dragPosition=(dragPosition-amount/(size.width.coerceAtLeast(1)*.39f)).coerceIn(origin-1f,origin+1f).coerceIn(-999f,999f)
            },
            onDragEnd={
                val start=dragPosition
                val delta=start-origin
                val target=if(kotlin.math.abs(delta)>.17f) origin.roundToInt()+if(delta>0) 1 else -1 else origin.roundToInt()
                settling=scope.launch { position.snapTo(start);dragging=false;settle(target.toFloat()) }
            },
            onDragCancel={val start=dragPosition;settling=scope.launch {position.snapTo(start);dragging=false;settle(origin.roundToInt().toFloat())}},
        )
    }.semantics {
        contentDescription=swipeHint
        customActions=listOf(
            CustomAccessibilityAction(next){settling?.cancel();settling=scope.launch{settle(position.value.roundToInt()+1f)};true},
            CustomAccessibilityAction(previous){settling?.cancel();settling=scope.launch{settle(position.value.roundToInt()-1f)};true},
        )
    } else Modifier
    val index=if(dragging) dragPosition else position.value
    val selected=index.roundToInt()
    val ink=MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(84.dp).then(gesture),contentAlignment=Alignment.Center) {
            val cover=minOf(62.dp,maxWidth*.29f)
            val step=cover+5.dp
            val base=floor(index).toInt()
            for(i in base-2..base+2) {
                val distance=i-index
                val focus=(1f-kotlin.math.abs(distance)).coerceIn(0f,1f)
                DemoCover(i,Modifier.offset(x=step*distance).size(cover).graphicsLayer {
                    val scale=.81f+.19f*focus
                    scaleX=scale;scaleY=scale
                    rotationZ=(distance*11f*progress).coerceIn(-15f,15f)
                    alpha=(.25f*progress+.75f*focus+.25f*(1f-progress)*focus)
                    alpha=alpha.coerceIn(0f,1f)
                },12.dp)
            }
        }
        Text(demoTitles[Math.floorMod(selected,3)],fontWeight=FontWeight.Medium,fontSize=11.sp,lineHeight=13.sp,color=ink.copy(alpha=.72f))
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp),modifier=Modifier.padding(top=3.dp)) {
            repeat(3){ i -> Box(Modifier.width(if(i==Math.floorMod(selected,3)) 14.dp else 4.dp).height(4.dp).background(ink.copy(alpha=if(i==Math.floorMod(selected,3)) .8f else .22f*progress),CircleShape)) }
        }
    }
}

@Composable
private fun DemoVideo(progress:Float,time:Float) {
    StickerCanvas(Modifier.fillMaxSize(),240f,104f) { ink,paper,accent ->
        val glow=progress.coerceIn(0f,1f)
        for(i in 0..2) {
            val margin=8f+i*5f
            markerFrame(accent.copy(alpha=glow*(.32f-i*.075f)),52f-margin,14f-margin*.4f,136f+margin*2,76.5f+margin*.8f,10f)
        }
        markerSticker(ink,52f,14f,136f,76.5f,7f,paper)
        markerWash(ink,54f,16f,132f,72.5f,5f,.55f)
        drawCircle(paper,13f,Offset(120f,51f))
        markerPlay(ink,116f,43f,15f)
        markerLine(ink.copy(alpha=.42f),60f,82f,180f,82f,2f)
        markerLine(ink,60f,82f,100f+25f*time,82f,2.2f)
        markerDash(accent.copy(alpha=.55f*glow),26f,51f,42f,51f)
        markerDash(accent.copy(alpha=.55f*glow),198f,51f,214f,51f)
    }
}

@Composable
private fun DemoNavigation(progress:Float) {
    StickerCanvas(Modifier.fillMaxSize(),240f,108f) { ink,paper,accent ->
        rotate(-5f,Offset(120f,54f)) {
            markerSticker(ink,37f,7f,166f,94f,11f,paper)
            markerText(ink,48f,17f,35f,2.6f)
            for(i in 0..2) {
                markerFrame(ink.copy(alpha=.38f),48f+49f*i,27f,42f,30f,5f)
                markerWash(ink,49f+49f*i,28f,40f,28f,4f,.42f)
            }
            val h=30f-10f*progress
            val top=94f-h
            markerFrame(ink,46f,top,148f,h,9f,paper)
            // Home, search, library: actual order, labels disappear in compact mode.
            val x=70f;val y=top+10f
            markerLine(ink,x-5f,y,x,y-5f);markerLine(ink,x,y-5f,x+5f,y);markerFrame(ink,x-4f,y,8f,6f,1f)
            drawCircle(ink,4.2f,Offset(119f,y),style=Stroke(1.3f))
            markerLine(ink,122f,y+3f,127f,y+8f)
            for(i in 0..2) markerLine(ink,166f+i*4f,y-4f,166f+i*4f,y+6f)
            for(i in 0..2) markerText(ink.copy(alpha=.60f*(1f-progress)),62f+50f*i,top+h-5f,16f,1.6f)
            markerDash(accent,210f,top,220f,top)
            markerDash(accent,210f,94f,220f,94f)
        }
    }
}

@Composable
private fun DemoLyrics(kind:SettingPreviewKind,value:String,enabled:Boolean,progress:Float,phase:Float,motionEnabled:Boolean) {
    val scheme=MaterialTheme.colorScheme
    var selected by remember { mutableIntStateOf(1) }
    val active=when(kind) {
        SettingPreviewKind.LYRIC_SEEK -> if(enabled)selected else 1
        SettingPreviewKind.LYRIC_SCROLL -> if(phase*progress>.55f)2 else 1
        SettingPreviewKind.LYRICS -> if(value!="NONE" && phase>.66f)2 else 1
        else -> 1
    }
    val position by animateFloatAsState(active.toFloat(),tween(if(motionEnabled) 360 else 0),label="lyric-preview-line")
    val hint=stringResource(R.string.capsule_preview_tap)
    val next=stringResource(R.string.capsule_preview_next)
    val alignment=if(kind==SettingPreviewKind.LYRIC_ALIGNMENT) when(value) {
        "CENTER"->TextAlign.Center
        "RIGHT"->TextAlign.End
        else->TextAlign.Start
    } else TextAlign.Start
    Column(Modifier.fillMaxSize().padding(horizontal=22.dp,vertical=6.dp)
        .clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerHighest.copy(alpha=.64f))
        .border(1.dp,scheme.onSurfaceVariant.copy(alpha=.25f),RoundedCornerShape(10.dp))
        .padding(horizontal=10.dp,vertical=12.dp),verticalArrangement=Arrangement.Center) {
        for(i in demoLyrics.indices) {
            val focus=(1f-kotlin.math.abs(i-position)).coerceIn(0f,1f)
            val karaoke=kind==SettingPreviewKind.LYRICS && value in listOf("KARAOKE","APPLE","ARCHIVE_TUNE")
            val glow=kind==SettingPreviewKind.LYRICS && value=="GLOW"
            val slide=kind==SettingPreviewKind.LYRICS && value in listOf("SLIDE","APPLE","ARCHIVE_TUNE")
            val fg=scheme.onSurface.copy(alpha=.32f+.68f*focus)
            val lineGesture=if(kind==SettingPreviewKind.LYRIC_SEEK && enabled) Modifier.pointerInput(i) { detectTapGestures { selected=i } }.semantics {
                contentDescription=hint
                customActions=listOf(CustomAccessibilityAction(next){selected=i;true})
            } else Modifier
            Box(Modifier.fillMaxWidth().height(23.dp).then(lineGesture).graphicsLayer {
                translationY=if(kind==SettingPreviewKind.LYRIC_SCROLL) -4.dp.toPx()*phase*progress else if(slide) -4.dp.toPx()*phase else 0f
            }.background(if(glow) scheme.primary.copy(alpha=.12f*focus) else Color.Transparent,RoundedCornerShape(8.dp)),contentAlignment=Alignment.CenterStart) {
                Text(demoLyrics[i],fontSize=12.sp,lineHeight=16.sp,fontWeight=if(focus>.5f) FontWeight.Bold else FontWeight.Medium,
                    textAlign=alignment,color=if(karaoke && focus>.5f) scheme.primary else fg,maxLines=1,overflow=TextOverflow.Ellipsis,
                    modifier=Modifier.fillMaxWidth().padding(horizontal=4.dp).graphicsLayer {
                        alpha=if(kind==SettingPreviewKind.LYRICS && value=="FADE") .55f+.45f*focus else 1f
                        scaleX=if(kind==SettingPreviewKind.LYRICS && value=="APPLE") .95f+.05f*focus else 1f
                        scaleY=scaleX
                    })
            }
        }
        if(kind==SettingPreviewKind.LYRIC_SEEK) DemoProgress((position+1f)/demoLyrics.size,scheme.primary.copy(alpha=.35f+.65f*progress),Modifier.padding(top=5.dp))
    }
}

/** Small, single-purpose diagrams; all positions use normalized coordinates. */
@Composable
private fun CompactBehaviorMarker(kind: SettingPreviewKind, state: Float) {
    StickerCanvas(Modifier.fillMaxSize(),240f,92f) { ink,paper,accent ->
        when(kind) {
            SettingPreviewKind.BLUR -> {
                markerSticker(ink,49f,9f,142f,74f,10f,paper)
                markerWash(ink,57f,16f,126f,25f,5f,.65f)
                for(i in 0..2) markerText(ink.copy(alpha=.62f),60f,48f+i*9f,55f+i*14f,2.4f)
                val blur=1f-state
                drawRoundRect(paper.copy(alpha=.55f*blur),Offset(50f,9f),Size(140f,22f),CornerRadius(8f))
                markerWash(ink,54f,11f,132f,16f,6f,.65f*blur)
                markerFrame(ink.copy(alpha=.55f),53f,10f,134f,18f,7f)
            }
            SettingPreviewKind.LYRIC_EXPAND,SettingPreviewKind.LYRIC_LINE -> {
                val expand=if(kind==SettingPreviewKind.LYRIC_EXPAND)state else 0f
                rotate(-4f,Offset(120f,46f)) {
                    markerSticker(ink,84f,3f,72f,86f,7f,paper)
                    val coverH=27f-13f*expand
                    markerWash(ink,94f,9f,52f,coverH,5f,.72f)
                    if(kind==SettingPreviewKind.LYRIC_EXPAND) {
                        for(i in 0..2) markerLine(ink.copy(alpha=.72f*expand),93f,40f+i*9f,145f-i*7f,40f+i*9f,2f)
                        markerArrow(accent.copy(alpha=.65f*state),167f,66f,167f,23f)
                    } else {
                        markerLine(accent.copy(alpha=.85f*state),92f,44f,146f,44f,2f)
                        markerDash(ink.copy(alpha=.35f),165f,44f,179f,44f)
                    }
                    markerLine(ink,93f,69f,135f,69f,1.5f)
                    markerPlay(ink,116f,76f,9f)
                }
            }
            SettingPreviewKind.QUEUE_SWIPE -> {
                // Actual SwipeToSongBox: left swipe reveals add-to-queue at the right.
                // The arrow lives above the row and never intersects the add glyph.
                val pose=queueSwipePreviewPose(state)
                markerFrame(ink.copy(alpha=.30f),38f,28f,164f,44f,9f,paper)
                if(pose.progress>.001f) {
                    markerWash(accent,pose.rowRight,29f,202f-pose.rowRight,42f,7f,.82f)
                    val plus=accent.copy(alpha=pose.progress)
                    markerLine(plus,pose.plusX,43f,pose.plusX,57f,2f)
                    markerLine(plus,pose.plusX-7f,50f,pose.plusX+7f,50f,2f)
                }
                markerSticker(ink,pose.rowLeft,28f,164f,44f,9f,paper)
                markerWash(ink,pose.rowLeft+9f,35f,30f,30f,5f,.74f)
                markerText(ink,pose.rowLeft+51f,43f,92f,2.7f)
                markerText(ink.copy(alpha=.52f),pose.rowLeft+51f,54f,70f,1.8f)
                markerArrow(accent.copy(alpha=.80f*pose.progress),pose.arrowStartX,pose.arrowY,pose.arrowEndX,pose.arrowY)
            }
            SettingPreviewKind.MUTE_PAUSE -> {
                rotate(-6f,Offset(70f,46f)) {
                    markerSticker(ink,41f,21f,58f,50f,9f,paper)
                    val speaker=Path().apply{moveTo(52f,40f);lineTo(60f,40f);lineTo(72f,31f);lineTo(72f,60f);lineTo(60f,51f);lineTo(52f,51f);close()}
                    drawPath(speaker,ink,style=Stroke(1.4f))
                    markerLine(accent,78f,36f,88f,55f,2f)
                }
                markerArrow(accent.copy(alpha=.80f*state),108f,46f,142f,46f)
                drawCircle(ink.copy(alpha=.66f),25f,Offset(173f,46f),style=Stroke(1.3f))
                markerPlay(ink.copy(alpha=1f-state),167f,35f,20f)
                markerLine(ink.copy(alpha=state),168f,35f,168f,57f,3f)
                markerLine(ink.copy(alpha=state),178f,35f,178f,57f,3f)
            }
            SettingPreviewKind.QUEUE_SAVE -> {
                rotate(-6f,Offset(83f,46f)) {
                    markerSticker(ink,42f,11f,82f,70f,8f,paper)
                    for(i in 0..2) {
                        markerWash(ink,49f,19f+i*19f,13f,13f,3f,.60f)
                        markerText(ink,68f,24f+i*19f,44f,2f)
                        markerText(ink.copy(alpha=.44f),68f,29f+i*19f,30f,1.3f)
                    }
                }
                markerArrow(accent.copy(alpha=.75f*state),132f,46f,155f,46f)
                markerFrame(ink,163f,29f,36f,36f,7f,paper)
                markerLine(accent.copy(alpha=state),170f,46f,179f,54f,2f)
                markerLine(accent.copy(alpha=state),179f,54f,192f,37f,2f)
            }
            else -> Unit
        }
    }
}

/** Geometry mirrors the real leftward gesture; fixed-width song, revealed action at the right.
 * The arrow has its own vertical lane including its head and line caps. */
internal data class QueueSwipePreviewPose(
    val progress:Float,val rowLeft:Float,val rowRight:Float,val plusX:Float,
    val arrowStartX:Float,val arrowEndX:Float,val arrowY:Float,
)
internal fun queueSwipePreviewPose(state:Float):QueueSwipePreviewPose {
    val p=state.coerceIn(0f,1f)
    val left=38f-31f*p
    return QueueSwipePreviewPose(p,left,left+164f,186.5f,166f,112f-31f*p,14f)
}
