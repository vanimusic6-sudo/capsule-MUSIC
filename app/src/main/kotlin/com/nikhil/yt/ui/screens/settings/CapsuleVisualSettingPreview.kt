/* Capsule MUSIC — local UI-only previews. GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.lerp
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
import kotlin.math.floor
import kotlin.math.roundToInt

private val previewPalette = listOf(Color(0xFF777A80), Color(0xFF92949A), Color(0xFFAFABA6))
private val demoTitles = listOf("Afterglow", "Blue hour", "Daybreak")
private val demoLyrics = listOf("The night is falling", "We follow the light", "Into the morning", "Where the sky begins")

/** No fake media session, no generic tap-to-replay, no network, no permanent clocks.
 * Only actual interactive settings install gesture handlers. Real player materials
 * render sample data in the same composables used during playback. */
@Composable
internal fun CapsuleVisualSettingPreview(kind: SettingPreviewKind, value: String, enabled: Boolean, playerLayout: String = "LIGHT", activePage: Boolean = true) {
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
    val height = when(kind) {
        SettingPreviewKind.PLAYER, SettingPreviewKind.BACKGROUND -> 166.dp
        SettingPreviewKind.MINI_BACKGROUND -> 84.dp
        SettingPreviewKind.SWIPE -> 104.dp
        SettingPreviewKind.VIDEO_AMBIENT -> 112.dp
        SettingPreviewKind.CROP -> 96.dp
        SettingPreviewKind.NAVIGATION -> 94.dp
        SettingPreviewKind.BLUR, SettingPreviewKind.LYRIC_EXPAND, SettingPreviewKind.LYRIC_LINE,
        SettingPreviewKind.QUEUE_SWIPE, SettingPreviewKind.MUTE_PAUSE, SettingPreviewKind.QUEUE_SAVE -> 58.dp
        else -> 112.dp
    }
    Box(
        Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,bottom=12.dp)
            .height(height).clip(RoundedCornerShape(12.dp))
            .onGloballyPositioned {
                val b=it.boundsInWindow()
                visible=b.width>0f && b.height >= it.size.height*.5f
            },
        contentAlignment = Alignment.Center,
    ) {
        when(kind) {
            SettingPreviewKind.PLAYER -> {
                val immersive by animateFloatAsState(if(value=="IMMERSIVE") 1f else 0f,tween(if(motionEnabled) 320 else 0),label="layout-marker")
                LayoutMarker(immersive, clock = sharedClock)
            }
            SettingPreviewKind.BACKGROUND ->
                LayoutMarker(if(playerLayout=="IMMERSIVE") 1f else 0f,
                    background=PlayerBackgroundStyle.entries.firstOrNull { it.name==value } ?: PlayerBackgroundStyle.DEFAULT,
                    clock=sharedClock)
            SettingPreviewKind.MINI_BACKGROUND -> MaterialMarker(kind, value, sharedClock)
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
    val scheme = MaterialTheme.colorScheme
    val base = scheme.surfaceContainerHigh
    val light = scheme.onSurface.copy(alpha = if(Math.floorMod(index,2)==0) .17f else .11f)
    Box(modifier.clip(RoundedCornerShape(radius)).background(Brush.linearGradient(
        listOf(lerp(base,scheme.onSurface,.09f),base,lerp(base,scheme.onSurface,.025f))
    )).drawWithCache {
        val edge = Brush.linearGradient(listOf(light, Color.Transparent),
            start=Offset.Zero,end=Offset(size.width*.85f,size.height*.8f))
        onDrawBehind { drawRect(edge) }
    })
}

@Composable
private fun SketchBar(width: Dp, height: Dp, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(width,height).background(color,CircleShape))
}

/** The lower edge belongs to the card rather than looking like another boxed widget. */
private fun Modifier.mergeIntoCard(color: Color): Modifier = drawWithCache {
    val fade = Brush.verticalGradient(0f to Color.Transparent, .78f to Color.Transparent,
        1f to color,startY=0f,endY=size.height.coerceAtLeast(1f))
    onDrawWithContent { drawContent(); drawRect(fade) }
}

@Composable
private fun DemoGlyph(id:Int, tint:Color, size:Dp=17.dp, modifier:Modifier=Modifier) {
    Icon(painterResource(id),contentDescription=null,tint=tint,modifier=modifier.size(size))
}

@Composable
private fun DemoProgress(progress:Float, ink:Color, modifier:Modifier=Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(ink.copy(alpha=.19f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f,1f)).fillMaxHeight().background(ink,CircleShape))
    }
}

/** Show a substantial fragment of the layout; fade the lower part into the parent card. */
@Composable
private fun LayoutMarker(immersive: Float, background: PlayerBackgroundStyle = PlayerBackgroundStyle.DEFAULT, clock: State<Long>) {
    val scheme=MaterialTheme.colorScheme
    val surface=scheme.surfaceContainerLow
    val ink=if(background==PlayerBackgroundStyle.DEFAULT) scheme.onSurface else Color.White
    val line=ink.copy(alpha=.20f)
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomCenter) {
        val w=minOf(maxWidth*.62f,166.dp)
        val lightCover=minOf(w*.70f,76.dp)
        val cover=lightCover*(1f-immersive)+w*immersive
        val coverHeight=lightCover*(1f-immersive)+88.dp*immersive
        // A second, understated plane gives the composition a foreground and background.
        Box(Modifier.align(Alignment.BottomCenter).offset(x=(-18).dp,y=16.dp)
            .width(w).height(146.dp).graphicsLayer{rotationZ=-9f}
            .background(scheme.surfaceContainerHigh.copy(alpha=.64f),RoundedCornerShape(16.dp))
            .border(1.dp,scheme.onSurface.copy(alpha=.11f),RoundedCornerShape(16.dp)))
        Box(Modifier.width(w).height(160.dp).offset(x=8.dp,y=4.dp)
            .clip(RoundedCornerShape(topStart=16.dp,topEnd=16.dp))
            .background(scheme.surfaceContainerHighest).mergeIntoCard(surface)) {
            PlayerBackground(background,previewPalette,animated=false,sharedAnimationTime=clock)
            Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
                Spacer(Modifier.height(8.dp*(1f-immersive)))
                if(immersive<.99f) Row(Modifier.fillMaxWidth().padding(horizontal=11.dp),verticalAlignment=Alignment.CenterVertically) {
                    DemoGlyph(R.drawable.expand_more,ink.copy(alpha=.55f),10.dp)
                    Spacer(Modifier.weight(1f))
                    SketchBar(22.dp,2.dp,line)
                    Spacer(Modifier.weight(1f))
                    DemoGlyph(R.drawable.capsule_setting_lyrics,ink.copy(alpha=.55f),10.dp)
                }
                Spacer(Modifier.height(3.dp*(1f-immersive)))
                DemoCover(0,Modifier.width(cover).height(coverHeight),radius=9.dp*(1f-immersive))
                Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=5.dp),
                    verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        SketchBar(54.dp,5.dp,ink.copy(alpha=.76f))
                        Spacer(Modifier.weight(1f))
                        DemoGlyph(R.drawable.favorite_border,ink.copy(alpha=.65f),12.dp)
                    }
                    SketchBar(36.dp,3.dp,line)
                    Box(Modifier.fillMaxWidth().height(2.dp).background(line,CircleShape)) {
                        Box(Modifier.fillMaxWidth(.39f).fillMaxHeight().background(ink.copy(alpha=.64f),CircleShape))
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly,
                        verticalAlignment=Alignment.CenterVertically) {
                        DemoGlyph(R.drawable.ic_skip_previous,ink.copy(alpha=.52f),11.dp)
                        Box(Modifier.size(20.dp).background(ink.copy(alpha=.78f),CircleShape),contentAlignment=Alignment.Center) {
                            DemoGlyph(R.drawable.pause,scheme.surfaceContainerHighest,11.dp)
                        }
                        DemoGlyph(R.drawable.ic_skip_next,ink.copy(alpha=.52f),11.dp)
                    }
                }
            }
        }
    }
}

/** Sample the actual player material as a close-up rather than a miniature phone. */
@Composable
private fun MaterialMarker(kind:SettingPreviewKind,value:String,clock:State<Long>) {
    val scheme=MaterialTheme.colorScheme
    val mini=kind==SettingPreviewKind.MINI_BACKGROUND
    val card=scheme.surfaceContainerLow
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomCenter) {
        val w=minOf(maxWidth*.94f,310.dp)
        val shape=RoundedCornerShape(if(mini) 20.dp else 18.dp)
        val modifier=Modifier.width(w).height(if(mini) 57.dp else 106.dp)
            .offset(x=if(mini) 8.dp else 16.dp,y=if(mini) 2.dp else 18.dp)
            .clip(shape).background(scheme.surfaceContainerHighest)
        if(mini) {
            val style=MiniPlayerBackgroundStyle.entries.firstOrNull{it.name==value} ?: MiniPlayerBackgroundStyle.THEME
            Box(Modifier.width(w).height(56.dp).offset(x=(-8).dp,y=(-8).dp)
                .graphicsLayer{rotationZ=-5f}
                .background(scheme.onSurface.copy(alpha=.065f),shape))
            MiniPlayerSurface(style=style,pureBlack=false,colors=previewPalette,animated=false,
                sharedAnimationTime=clock,glassShape=shape,modifier=modifier) {
                val ink=if(style==MiniPlayerBackgroundStyle.THEME) scheme.onSurface else Color.White
                Row(Modifier.fillMaxSize().padding(horizontal=9.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    DemoCover(0,Modifier.size(39.dp),8.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                        SketchBar(46.dp,5.dp,ink.copy(alpha=.80f))
                        SketchBar(30.dp,3.dp,ink.copy(alpha=.32f))
                    }
                    DemoGlyph(R.drawable.favorite_border,ink.copy(alpha=.64f),17.dp)
                    Spacer(Modifier.width(9.dp))
                    DemoGlyph(R.drawable.pause,ink.copy(alpha=.86f),19.dp)
                }
            }
        } else {
            val background=PlayerBackgroundStyle.entries.firstOrNull{it.name==value} ?: PlayerBackgroundStyle.DEFAULT
            val ink=if(background==PlayerBackgroundStyle.DEFAULT)scheme.onSurface else Color.White
            Box(modifier.mergeIntoCard(card)) {
                PlayerBackground(background,previewPalette,animated=false,sharedAnimationTime=clock)
                Row(Modifier.fillMaxWidth().padding(13.dp),verticalAlignment=Alignment.CenterVertically) {
                    DemoCover(0,Modifier.size(62.dp),9.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                        SketchBar(49.dp,6.dp,ink.copy(alpha=.78f))
                        SketchBar(35.dp,4.dp,ink.copy(alpha=.28f))
                        Box(Modifier.fillMaxWidth(.83f).height(3.dp).background(ink.copy(alpha=.15f),CircleShape)) {
                            Box(Modifier.fillMaxWidth(.47f).fillMaxHeight().background(ink.copy(alpha=.65f),CircleShape))
                        }
                    }
                }
            }
        }
    }
}

/** A fixed source under a moving crop aperture. Dashed guides reveal the removed area. */
@Composable
private fun DemoCrop(progress:Float) {
    val scheme=MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal=18.dp),contentAlignment=Alignment.Center) {
        val h=minOf(64.dp,maxHeight*.72f,maxWidth*.65f)
        val wide=minOf(maxWidth*.78f,h*1.85f)
        val width=wide+(h-wide)*progress
        val shape=RoundedCornerShape(10.dp)
        Box(Modifier.width(wide).height(h)) {
            Box(Modifier.matchParentSize().graphicsLayer { rotationZ = -7f; alpha=.23f }
                .background(scheme.surfaceContainerHighest,RoundedCornerShape(10.dp)))
            Box(Modifier.matchParentSize().graphicsLayer { alpha=.36f }) {
                DemoCover(0,Modifier.fillMaxSize(),10.dp)
            }
            Box(Modifier.align(Alignment.Center).width(width).height(h).clip(shape)) {
                DemoCover(0,Modifier.requiredWidth(wide).height(h).align(Alignment.Center),0.dp)
            }
            Canvas(Modifier.matchParentSize()) {
                val inset=(size.width-width.toPx())*.5f
                val stroke=1.25.dp.toPx()
                val corner=8.dp.toPx()
                val ink=scheme.onSurface.copy(alpha=.65f)
                val left=inset+stroke
                val right=size.width-inset-stroke
                val top=stroke
                val bottom=size.height-stroke
                val path=Path().apply {
                    moveTo(left,top+corner);lineTo(left,top);lineTo(left+corner,top)
                    moveTo(right-corner,top);lineTo(right,top);lineTo(right,top+corner)
                    moveTo(left,bottom-corner);lineTo(left,bottom);lineTo(left+corner,bottom)
                    moveTo(right-corner,bottom);lineTo(right,bottom);lineTo(right,bottom-corner)
                }
                drawPath(path,ink,style=Stroke(stroke,cap=StrokeCap.Round))
                if(progress>.01f) {
                    val dash=PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),4.dp.toPx()))
                    drawLine(ink.copy(alpha=.25f*progress),Offset(0f,top),Offset(0f,bottom),stroke,pathEffect=dash)
                    drawLine(ink.copy(alpha=.25f*progress),Offset(size.width,top),Offset(size.width,bottom),stroke,pathEffect=dash)
                }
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
    LaunchedEffect(enabled) {
        if(!enabled) {
            dragging=false
            position.snapTo(position.value.roundToInt().toFloat())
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
                origin=position.value
                dragPosition=origin
                dragging=true
                scope.launch { position.stop() }
            },
            onHorizontalDrag={change,amount ->
                change.consume()
                dragPosition=(dragPosition-amount/(size.width.coerceAtLeast(1)*.39f)).coerceIn(origin-1f,origin+1f).coerceIn(-999f,999f)
            },
            onDragEnd={
                val start=dragPosition
                val delta=start-origin
                val target=if(kotlin.math.abs(delta)>.17f) origin.roundToInt()+if(delta>0) 1 else -1 else origin.roundToInt()
                scope.launch { position.snapTo(start);dragging=false;settle(target.toFloat()) }
            },
            onDragCancel={val start=dragPosition;scope.launch {position.snapTo(start);dragging=false;settle(origin.roundToInt().toFloat())}},
        )
    }.semantics {
        contentDescription=swipeHint
        customActions=listOf(
            CustomAccessibilityAction(next){scope.launch{settle(position.value.roundToInt()+1f)};true},
            CustomAccessibilityAction(previous){scope.launch{settle(position.value.roundToInt()-1f)};true},
        )
    } else Modifier
    val index=if(dragging) dragPosition else position.value
    val selected=index.roundToInt()
    val ink=MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(12.dp)).then(gesture),contentAlignment=Alignment.Center) {
            val cover=minOf(62.dp,maxWidth*.32f)
            val step=cover+5.dp
            val base=floor(index).toInt()
            for(i in base-2..base+2) {
                val distance=i-index
                val focus=(1f-kotlin.math.abs(distance)).coerceIn(0f,1f)
                DemoCover(i,Modifier.offset(x=step*distance).size(cover).graphicsLayer {
                    val scale=.81f+.19f*focus
                    scaleX=scale;scaleY=scale
                    rotationZ=(distance*11f).coerceIn(-15f,15f)
                    alpha=.25f*progress+.75f*focus+.75f*(1f-progress)*focus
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
    val scheme=MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val w=minOf(maxWidth*.70f,184.dp)
        Box(Modifier.width(w+44.dp).height(94.dp).graphicsLayer{alpha=progress}.clip(RoundedCornerShape(20.dp))) {
            PlayerBackground(PlayerBackgroundStyle.SCENE_LIGHT,previewPalette,animated=false)
            Box(Modifier.matchParentSize().mergeIntoCard(scheme.surfaceContainerLow))
        }
        Box(Modifier.width(w).aspectRatio(16f/9f).clip(RoundedCornerShape(12.dp))
            .border(1.dp,scheme.onSurface.copy(alpha=.14f),RoundedCornerShape(12.dp))) {
            DemoCover(0,Modifier.fillMaxSize(),0.dp)
            Box(Modifier.align(Alignment.Center).size(29.dp).background(scheme.onSurface.copy(alpha=.13f),CircleShape),
                contentAlignment=Alignment.Center) { DemoGlyph(R.drawable.ic_play_white,scheme.onSurface.copy(alpha=.75f),15.dp) }
            DemoProgress(.32f+.18f*time,scheme.onSurface.copy(alpha=.75f),Modifier.align(Alignment.BottomCenter).padding(8.dp))
        }
    }
}

@Composable
private fun DemoNavigation(progress:Float) {
    val scheme=MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.BottomCenter) {
        val w=minOf(maxWidth*.86f,252.dp)
        Box(Modifier.width(w*.87f).height(73.dp).offset(x=(-10).dp,y=9.dp).graphicsLayer{rotationZ=-6f}
            .background(scheme.surfaceContainerHigh.copy(alpha=.75f),RoundedCornerShape(15.dp)))
        Box(Modifier.width(w).height(88.dp).offset(x=10.dp,y=12.dp)
            .clip(RoundedCornerShape(topStart=15.dp,topEnd=15.dp)).background(scheme.surfaceContainerHighest)) {
            Column(Modifier.fillMaxSize().padding(horizontal=11.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                SketchBar(51.dp,4.dp,scheme.onSurface.copy(alpha=.32f))
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    repeat(3) { DemoCover(it,Modifier.weight(1f).height(19.dp),6.dp) }
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(horizontal=8.dp,vertical=10.dp)
                .fillMaxWidth().height(35.dp-9.dp*progress)
                .background(scheme.surfaceContainerLow,RoundedCornerShape(13.dp)),
                verticalAlignment=Alignment.CenterVertically) {
                val icons=listOf(R.drawable.home_filled,R.drawable.search,R.drawable.library_outlined)
                for(i in 0..2) Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.Center) {
                    DemoGlyph(icons[i],scheme.onSurface.copy(alpha=if(i==0).85f else .42f),15.dp)
                    if(progress<.98f) Box(Modifier.height(8.dp*(1f-progress)),contentAlignment=Alignment.Center) {
                        SketchBar(19.dp,2.5.dp,scheme.onSurface.copy(alpha=.30f*(1f-progress)))
                    }
                }
            }
        }
    }
}

@Composable
private fun DemoLyrics(kind:SettingPreviewKind,value:String,enabled:Boolean,progress:Float,phase:Float,motionEnabled:Boolean) {
    val scheme=MaterialTheme.colorScheme
    var selected by remember { mutableIntStateOf(1) }
    val active=when(kind) {
        SettingPreviewKind.LYRIC_SEEK -> if(enabled)selected else 1
        SettingPreviewKind.LYRIC_SCROLL -> if(phase>.55f)2 else 1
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
        .clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerHighest.copy(alpha=.64f))
        .padding(horizontal=12.dp,vertical=4.dp).mergeIntoCard(scheme.surfaceContainerLow),verticalArrangement=Arrangement.Center) {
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
            Box(Modifier.fillMaxWidth().height(21.dp).then(lineGesture).graphicsLayer {
                translationY=if(kind==SettingPreviewKind.LYRIC_SCROLL) -7.dp.toPx()*phase else if(slide) -4.dp.toPx()*phase else 0f
            }.background(if(glow) scheme.primary.copy(alpha=.12f*focus) else Color.Transparent,RoundedCornerShape(8.dp)),contentAlignment=Alignment.CenterStart) {
                Text(demoLyrics[i],fontSize=12.sp,lineHeight=16.sp,fontWeight=if(focus>.5f) FontWeight.Bold else FontWeight.Medium,
                    textAlign=alignment,color=if(karaoke && focus>.5f) scheme.primary else fg,maxLines=1,overflow=TextOverflow.Ellipsis,
                    modifier=Modifier.fillMaxWidth().padding(horizontal=4.dp).graphicsLayer {
                        alpha=if(kind==SettingPreviewKind.LYRICS && value=="FADE" && focus>.5f) .45f+.55f*phase else 1f
                    })
            }
        }
        if(kind==SettingPreviewKind.LYRIC_SEEK) DemoProgress((position+1f)/demoLyrics.size,scheme.primary,Modifier.padding(top=5.dp))
    }
}

/** Small, single-purpose diagrams; all positions use normalized coordinates. */
@Composable
private fun CompactBehaviorMarker(kind: SettingPreviewKind, state: Float) {
    val scheme=MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxSize().padding(horizontal=23.dp,vertical=6.dp)
        .drawWithCache {
            val wash=Brush.radialGradient(listOf(scheme.onSurface.copy(alpha=.035f),Color.Transparent),center=size.let { Offset(it.width*.5f,it.height*.5f) },radius=size.width.coerceAtLeast(1f)*.42f)
            onDrawBehind { drawRect(wash) }
        }) {
        val w=size.width
        val h=size.height
        if(w<=0f || h<=0f) return@Canvas
        val u=minOf(w/230f,h/52f)
        val x=(w-220f*u)/2f
        val y=(h-44f*u)/2f
        val ink=scheme.onSurfaceVariant
        val accent=scheme.primary
        fun pt(a:Float,b:Float)=Offset(x+a*u,y+b*u)
        fun line(a:Float,b:Float,c:Float,d:Float,color:Color=ink.copy(alpha=.58f)) =
            drawLine(color,pt(a,b),pt(c,d),1.5f*u,StrokeCap.Round)
        fun frame(a:Float,b:Float,width:Float,height:Float,color:Color=ink.copy(alpha=.33f)) {
            drawRoundRect(Brush.linearGradient(listOf(ink.copy(alpha=.12f),ink.copy(alpha=.035f)),pt(a,b),pt(a+width,b+height)),pt(a,b),Size(width*u,height*u),CornerRadius(5f*u))
            drawRoundRect(color.copy(alpha=color.alpha*.70f),pt(a,b),Size(width*u,height*u),CornerRadius(5f*u),style=Stroke(.75f*u))
            // Restrained broken guide strokes convey direction, not noise.
            if(width>35f) drawLine(color.copy(alpha=.30f),pt(a+5f,b+height+2f),pt(a+width-5f,b+height+2f),u*.65f,cap=StrokeCap.Round,pathEffect=PathEffect.dashPathEffect(floatArrayOf(3f*u,4f*u)))
        }
        fun arrow(a:Float,b:Float,c:Float,d:Float) {
            line(a,b,c,d,accent.copy(alpha=.75f*state))
            if(c>a){line(c-5f,d-4f,c,d,accent.copy(alpha=.75f*state));line(c-5f,d+4f,c,d,accent.copy(alpha=.75f*state))}
            else if(d<b){line(c-4f,d+5f,c,d,accent.copy(alpha=.75f*state));line(c+4f,d+5f,c,d,accent.copy(alpha=.75f*state))}
        }
        when(kind) {
            SettingPreviewKind.BLUR -> {
                for(i in 0..5) {
                    val alpha=.12f+(state*.42f)
                    drawCircle(ink.copy(alpha=alpha), (8f-3f*state)*u,pt(65f+i*18f,22f),style=Stroke((5f-4f*state)*u))
                }
                frame(42f,5f,136f,34f)
            }
            SettingPreviewKind.LYRIC_EXPAND, SettingPreviewKind.LYRIC_LINE -> {
                frame(73f,3f,74f,38f)
                val shift=if(kind==SettingPreviewKind.LYRIC_EXPAND) 12f*state else 0f
                frame(81f,8f-shift*.35f,20f,18f)
                line(107f,12f-shift*.2f,137f,12f-shift*.2f)
                line(107f,18f-shift*.2f,128f,18f-shift*.2f)
                line(81f,31f-shift,137f,31f-shift,accent.copy(alpha=.78f*state))
                if(kind==SettingPreviewKind.LYRIC_EXPAND)arrow(160f,33f,160f,11f)
            }
            SettingPreviewKind.QUEUE_SWIPE -> {
                frame(42f+30f*state,6f,136f-30f*state,32f)
                frame(50f+30f*state,12f,20f,20f)
                line(78f+30f*state,17f,151f,17f)
                line(78f+30f*state,25f,132f,25f)
                arrow(15f,22f,37f+30f*state,22f)
            }
            SettingPreviewKind.MUTE_PAUSE -> {
                frame(46f,8f,36f,28f)
                line(53f,19f,60f,19f);line(60f,19f,68f,13f);line(68f,13f,68f,29f);line(68f,29f,60f,23f);line(60f,23f,53f,23f);line(53f,23f,53f,19f)
                line(71f,14f,77f,29f,accent.copy(alpha=.8f))
                arrow(91f,22f,127f,22f)
                drawCircle(ink.copy(alpha=.38f),15f*u,pt(151f,22f),style=Stroke(u))
                line(147f,15f,147f,29f,accent.copy(alpha=.75f*state));line(155f,15f,155f,29f,accent.copy(alpha=.75f*state))
            }
            SettingPreviewKind.QUEUE_SAVE -> {
                frame(48f,4f,78f,36f)
                for(i in 0..2){frame(54f,8f+i*10f,7f,7f);line(67f,11f+i*10f,116f,11f+i*10f)}
                arrow(134f,22f,153f,22f)
                frame(163f,10f,25f,25f)
                line(168f,22f,174f,28f,accent.copy(alpha=.8f*state));line(174f,28f,183f,16f,accent.copy(alpha=.8f*state))
            }
            else -> Unit
        }
    }
}
