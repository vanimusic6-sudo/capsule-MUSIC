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
import androidx.compose.ui.graphics.drawscope.rotate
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

private val previewPalette = listOf(Color(0xFF626979), Color(0xFF81818A), Color(0xFF9C9188))
private val demoTitles = listOf("Afterglow", "Blue hour", "Daybreak")
private val demoLyrics = listOf("The night is falling", "We follow the light", "Into the morning", "Where the sky begins")

/** No fake media session, no generic tap-to-replay, no network, no permanent clocks.
 * Only actual interactive settings install gesture handlers. Real player materials
 * render sample data in the same composables used during playback. */
@Composable
internal fun CapsuleVisualSettingPreview(kind: SettingPreviewKind, value: String, enabled: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val motionEnabled = LocalCapsuleBackgroundMotionEnabled.current
    var visible by remember { mutableStateOf(false) }
    val target = if (enabled && value == "true") 1f else 0f
    val state = remember(kind) { Animatable(target) }
    LaunchedEffect(visible, target, motionEnabled) {
        if (visible && motionEnabled) state.animateTo(target, tween(420))
        else state.snapTo(target)
    }
    val time = remember(kind) { Animatable(0f) }
    var demonstrated by remember(kind, value) { mutableStateOf(false) }
    val temporal = when (kind) {
        SettingPreviewKind.BACKGROUND -> value in listOf("GLOW_ANIMATED", "CAPSULE_STAR", "NEBULA")
        SettingPreviewKind.MINI_BACKGROUND -> value in listOf("COLOR_FLOW", "CAPSULE_STAR", "NEBULA")
        SettingPreviewKind.LYRICS -> value != "NONE"
        SettingPreviewKind.LYRIC_SCROLL, SettingPreviewKind.VIDEO_AMBIENT -> target > 0f
        else -> false
    }
    LaunchedEffect(visible, value, temporal, motionEnabled) {
        if (visible && temporal && motionEnabled && !demonstrated) {
            time.snapTo(0f)
            time.animateTo(1f, tween(1500))
            demonstrated = true
        } else if (!temporal || !motionEnabled) time.snapTo(0f)
    }
    val sharedClock = remember(time) { derivedStateOf { STATIC_BACKGROUND_TIME_MS + (time.value * 2400f).toLong() } }
    val height = when(kind) {
        SettingPreviewKind.PLAYER -> 100.dp
        SettingPreviewKind.BACKGROUND, SettingPreviewKind.MINI_BACKGROUND -> 66.dp
        SettingPreviewKind.SWIPE -> 104.dp
        SettingPreviewKind.VIDEO_AMBIENT -> 92.dp
        SettingPreviewKind.CROP -> 88.dp
        SettingPreviewKind.NAVIGATION -> 82.dp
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
                LayoutMarker(immersive)
            }
            SettingPreviewKind.BACKGROUND, SettingPreviewKind.MINI_BACKGROUND ->
                Crossfade(targetState=value, animationSpec=tween(if(motionEnabled) 240 else 0), label="material-marker") { selected ->
                    MaterialMarker(kind, selected, sharedClock)
                }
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

@Composable
private fun DemoCover(index: Int, modifier: Modifier, radius: Dp = 9.dp) {
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSurfaceVariant
    val tint = scheme.primary
    val shape = RoundedCornerShape(radius)
    // Empty sleeve, with a quiet record motif instead of landscape illustrations.
    Canvas(modifier.clip(shape).background(scheme.surfaceContainerHigh)) {
        val u=minOf(size.width,size.height)
        if(u<=0f)return@Canvas
        val c=center
        val stroke=1.dp.toPx()
        drawRoundRect(ink.copy(alpha=.28f),Offset(stroke*.5f,stroke*.5f),
            Size((size.width-stroke).coerceAtLeast(0f),(size.height-stroke).coerceAtLeast(0f)),
            CornerRadius(radius.toPx()),style=Stroke(stroke))
        rotate(-11f,c) {
            val r=u*.24f
            drawCircle(tint.copy(alpha=.08f),r,c)
            drawCircle(ink.copy(alpha=.47f),r,c,style=Stroke(stroke))
            drawCircle(ink.copy(alpha=.24f),r*.73f,c,style=Stroke(stroke*.7f))
            drawCircle(tint.copy(alpha=.58f),r*.15f,c)
            val x=c.x-r*.72f
            val y=c.y+r*.72f
            drawLine(ink.copy(alpha=.28f),Offset(x,y),Offset(x+r*.50f,y),stroke,StrokeCap.Round)
            if(Math.floorMod(index,2)==1) drawLine(ink.copy(alpha=.24f),Offset(c.x+r*.28f,c.y-r*.72f),Offset(c.x+r*.70f,c.y-r*.72f),stroke,StrokeCap.Round)
        }
    }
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

@Composable
private fun DemoTransport(ink:Color, surface:Color, compact:Boolean) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceEvenly) {
        DemoGlyph(R.drawable.ic_skip_previous,ink,if(compact) 12.dp else 15.dp)
        Box(Modifier.size(if(compact) 24.dp else 32.dp).background(ink,CircleShape),contentAlignment=Alignment.Center) {
            DemoGlyph(R.drawable.pause,surface,if(compact) 13.dp else 18.dp)
        }
        DemoGlyph(R.drawable.ic_skip_next,ink,if(compact) 12.dp else 15.dp)
    }
}

/** A focused diagram of cover geometry, not a fake playback screen. */
@Composable
private fun LayoutMarker(immersive: Float) {
    val scheme = MaterialTheme.colorScheme
    val line = scheme.onSurfaceVariant
    val tint = scheme.primary
    Canvas(Modifier.fillMaxSize().padding(horizontal=30.dp,vertical=12.dp).graphicsLayer { rotationZ = -7f }) {
        val h=size.height
        val w=minOf(h*.72f,size.width*.6f)
        if(w<=0f || h<=0f) return@Canvas
        val x=(size.width-w)/2f
        val r=9.dp.toPx()
        val stroke=1.dp.toPx()
        drawRoundRect(line.copy(alpha=.48f),Offset(x,0f),Size(w,h),CornerRadius(r),style=Stroke(stroke))
        val inset=w*(.16f*(1f-immersive)+.04f)
        val top=h*(.12f*(1f-immersive)+.025f)
        val coverW=w-2*inset
        val coverH=coverW.coerceAtMost(h*.52f)*(1f-immersive)+h*.56f*immersive
        drawRoundRect(tint.copy(alpha=.12f),Offset(x+inset,top),Size(coverW,coverH),CornerRadius(5.dp.toPx()))
        drawRoundRect(tint.copy(alpha=.56f),Offset(x+inset,top),Size(coverW,coverH),CornerRadius(5.dp.toPx()),style=Stroke(stroke))
        val textY=h*.68f
        drawLine(line.copy(alpha=.65f),Offset(x+w*.17f,textY),Offset(x+w*.66f,textY),stroke,StrokeCap.Round)
        drawLine(line.copy(alpha=.35f),Offset(x+w*.17f,textY+h*.08f),Offset(x+w*.49f,textY+h*.08f),stroke,StrokeCap.Round)
        drawLine(line.copy(alpha=.48f),Offset(x+w*.17f,h*.84f),Offset(x+w*.83f,h*.84f),stroke,StrokeCap.Round)
        drawCircle(tint.copy(alpha=.65f),h*.045f,Offset(x+w*.5f,h*.93f),style=Stroke(stroke))
        val guideY=top+coverH*.5f
        drawLine(line.copy(alpha=.32f),Offset(x-18.dp.toPx(),guideY),Offset(x-5.dp.toPx(),guideY),stroke,StrokeCap.Round)
        drawLine(line.copy(alpha=.32f),Offset(x+w+5.dp.toPx(),guideY),Offset(x+w+18.dp.toPx(),guideY),stroke,StrokeCap.Round)
    }
}

/** Sample the real material without invented metadata or tiny controls. */
@Composable
private fun MaterialMarker(kind:SettingPreviewKind,value:String,clock:State<Long>) {
    val scheme=MaterialTheme.colorScheme
    val shape=RoundedCornerShape(12.dp)
    val mini=kind==SettingPreviewKind.MINI_BACKGROUND
    val modifier=Modifier.fillMaxWidth(.68f).height(if(mini) 38.dp else 44.dp).graphicsLayer { rotationZ = if(mini) -3f else -5f }.clip(shape)
        .background(scheme.surfaceContainer).border(1.dp,scheme.onSurfaceVariant.copy(alpha=.18f),shape)
    if(mini) {
        val style=MiniPlayerBackgroundStyle.entries.firstOrNull{it.name==value} ?: MiniPlayerBackgroundStyle.THEME
        MiniPlayerSurface(style=style,pureBlack=false,colors=previewPalette,animated=false,sharedAnimationTime=clock,glassShape=shape,modifier=modifier) {
            MaterialGuide(if(style==MiniPlayerBackgroundStyle.THEME) scheme.onSurfaceVariant else Color.White)
        }
    } else {
        val background=PlayerBackgroundStyle.entries.firstOrNull{it.name==value} ?: PlayerBackgroundStyle.DEFAULT
        Box(modifier) {
            PlayerBackground(background,previewPalette,animated=false,sharedAnimationTime=clock)
            MaterialGuide(if(background==PlayerBackgroundStyle.DEFAULT) scheme.onSurfaceVariant else Color.White)
        }
    }
}

@Composable
private fun MaterialGuide(ink: Color) {
    Canvas(Modifier.fillMaxSize().padding(8.dp)) {
        val stroke=1.dp.toPx()
        val h=size.height
        if (h<=0f || size.width<h*3f) return@Canvas
        drawRoundRect(ink.copy(alpha=.45f),Offset.Zero,Size(h,h),CornerRadius(5.dp.toPx()),style=Stroke(stroke))
        drawLine(ink.copy(alpha=.40f),Offset(h+9.dp.toPx(),h*.36f),Offset(size.width*.64f,h*.36f),stroke,StrokeCap.Round)
        drawLine(ink.copy(alpha=.24f),Offset(h+9.dp.toPx(),h*.68f),Offset(size.width*.48f,h*.68f),stroke,StrokeCap.Round)
    }
}

@Composable
private fun DemoCrop(progress:Float) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp),contentAlignment=Alignment.Center) {
        val h=minOf((maxHeight-6.dp).coerceAtLeast(1.dp),58.dp,maxWidth)
        val wide=minOf(maxWidth,h*1.78f)
        val width=wide+(h-wide)*progress
        // Crop the identical source with fixed height, rather than stretching a picture.
        Box(Modifier.width(width).height(h).graphicsLayer { rotationZ = -7f }.clip(RoundedCornerShape(13.dp))) {
            DemoCover(2,Modifier.requiredWidth(wide).height(h).align(Alignment.Center),0.dp)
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
            val step=cover+12.dp
            val base=floor(index).toInt()
            for(i in base-2..base+2) {
                val distance=i-index
                val focus=(1f-kotlin.math.abs(distance)).coerceIn(0f,1f)
                DemoCover(i,Modifier.offset(x=step*distance).size(cover).graphicsLayer {
                    val scale=.81f+.19f*focus
                    scaleX=scale;scaleY=scale
                    rotationZ=(distance*8f-3f).coerceIn(-13f,13f)
                    alpha=.35f*progress+.65f*focus+.65f*(1f-progress)*focus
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
    Box(Modifier.fillMaxSize().padding(9.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface)) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha=progress }) {
            PlayerBackground(PlayerBackgroundStyle.SCENE_LIGHT,previewPalette,animated=false)
        }
        Box(Modifier.fillMaxSize().padding(horizontal=22.dp,vertical=5.dp),contentAlignment=Alignment.Center) {
            Box(Modifier.heightIn(max=60.dp).aspectRatio(16f/9f).graphicsLayer { rotationZ = -4f }.clip(RoundedCornerShape(11.dp)).background(Color.Black)) {
                DemoCover(2,Modifier.fillMaxSize(),0.dp)
                Box(Modifier.align(Alignment.Center).size(30.dp).background(Color.Black.copy(alpha=.40f),CircleShape),contentAlignment=Alignment.Center) {
                    DemoGlyph(R.drawable.ic_play_white,Color.White,15.dp)
                }
                DemoProgress(.32f+.18f*time,Color.White,Modifier.align(Alignment.BottomCenter).padding(7.dp))
            }
        }
    }
}

@Composable
private fun DemoNavigation(progress:Float) {
    val scheme=MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(.76f).fillMaxHeight(.81f).graphicsLayer { rotationZ = -3f }.clip(RoundedCornerShape(16.dp)).background(scheme.surface).border(1.dp,scheme.outlineVariant.copy(alpha=.5f),RoundedCornerShape(16.dp))) {
        Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=5.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Box(Modifier.width(44.dp).height(3.dp).background(scheme.onSurfaceVariant.copy(alpha=.5f),CircleShape)) }
                DemoGlyph(R.drawable.search,scheme.onSurface,15.dp)
            }
            Spacer(Modifier.height(3.dp))
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(5.dp).fillMaxWidth().height(36.dp-10.dp*progress).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh),verticalAlignment=Alignment.CenterVertically) {
            val icons=listOf(R.drawable.home_filled,R.drawable.search,R.drawable.library_outlined)
            for(i in 0..2) {
                val ink=if(i==0)scheme.primary else scheme.onSurfaceVariant
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Box(Modifier.width(38.dp).height(16.dp).background(if(i==0)scheme.primary.copy(alpha=.13f) else Color.Transparent,CircleShape),contentAlignment=Alignment.Center) {
                        DemoGlyph(icons[i],ink,16.dp)
                    }
                    if(progress<.995f) Box(Modifier.height(11.dp*(1f-progress)),contentAlignment=Alignment.Center) {
                        Text(listOf("Home","Search","Library")[i],fontSize=8.sp,lineHeight=10.sp,color=ink.copy(alpha=1f-progress),maxLines=1)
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
        SettingPreviewKind.LYRIC_SCROLL -> if(enabled && phase>.55f)2 else 1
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
    Column(Modifier.fillMaxSize().padding(horizontal=14.dp,vertical=6.dp),verticalArrangement=Arrangement.Center) {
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
                translationY=if(kind==SettingPreviewKind.LYRIC_SCROLL) -7.dp.toPx()*progress*phase else if(slide) -4.dp.toPx()*phase else 0f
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
    Canvas(Modifier.fillMaxSize().padding(horizontal=23.dp,vertical=8.dp)) {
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
            drawRoundRect(color.copy(alpha=color.alpha*.28f),pt(a+1.4f,b+1.4f),Size(width*u,height*u),CornerRadius(5f*u),style=Stroke(u*.65f))
            drawRoundRect(color,pt(a,b),Size(width*u,height*u),CornerRadius(5f*u),style=Stroke(u))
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
