/* Capsule MUSIC — local UI-only previews. GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.ui.layout.ContentScale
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

private val previewPalette = listOf(Color(0xFF5D637F), Color(0xFFAD777E), Color(0xFFDAAD83))
private val previewInk = Color(0xFFF8F4F2)
private val demoTitles = listOf("Afterglow", "Blue hour", "Daybreak")
private val demoArtists = listOf("Capsule sessions", "North coast", "Quiet skies")
private val demoCovers = listOf(R.drawable.capsule_demo_afterglow, R.drawable.capsule_demo_bluehour, R.drawable.capsule_demo_daybreak)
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
        SettingPreviewKind.PLAYER -> 224.dp
        SettingPreviewKind.BACKGROUND -> 178.dp
        SettingPreviewKind.SWIPE -> 158.dp
        SettingPreviewKind.MINI_BACKGROUND -> 112.dp
        SettingPreviewKind.VIDEO_AMBIENT -> 154.dp
        SettingPreviewKind.CROP -> 136.dp
        SettingPreviewKind.NAVIGATION -> 142.dp
        else -> 138.dp
    }
    Box(
        Modifier.fillMaxWidth().padding(start=12.dp,end=12.dp,bottom=12.dp)
            .height(height).clip(RoundedCornerShape(17.dp))
            .background(scheme.surfaceContainer)
            .onGloballyPositioned {
                val b=it.boundsInWindow()
                visible=b.width>0f && b.height >= it.size.height*.5f
            },
        contentAlignment = Alignment.Center,
    ) {
        when(kind) {
            SettingPreviewKind.PLAYER, SettingPreviewKind.BACKGROUND -> {
                Crossfade(targetState=value, animationSpec=tween(if(motionEnabled) 280 else 0), label="preview-player") { selected ->
                    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                        DemoPlayer(
                            immersive=kind==SettingPreviewKind.PLAYER && selected=="IMMERSIVE",
                            background=if(kind==SettingPreviewKind.BACKGROUND)
                                PlayerBackgroundStyle.entries.firstOrNull { it.name==selected } ?: PlayerBackgroundStyle.DEFAULT
                            else PlayerBackgroundStyle.DEFAULT,
                            compact=kind==SettingPreviewKind.BACKGROUND,
                            clock=sharedClock,
                        )
                    }
                }
            }
            SettingPreviewKind.MINI_BACKGROUND -> Crossfade(targetState=value, animationSpec=tween(if(motionEnabled) 280 else 0),label="preview-mini") { selected ->
                Box(Modifier.fillMaxSize().padding(12.dp),contentAlignment=Alignment.Center) {
                    DemoMiniPlayer(MiniPlayerBackgroundStyle.entries.firstOrNull { it.name==selected } ?: MiniPlayerBackgroundStyle.THEME, sharedClock)
                }
            }
            SettingPreviewKind.SWIPE -> DemoSwipe(enabled=target>0f,motionEnabled=motionEnabled,progress=state.value)
            SettingPreviewKind.CROP -> DemoCrop(state.value)
            SettingPreviewKind.VIDEO_AMBIENT -> DemoVideo(state.value,time.value)
            SettingPreviewKind.NAVIGATION -> DemoNavigation(state.value)
            SettingPreviewKind.LYRICS, SettingPreviewKind.LYRIC_ALIGNMENT, SettingPreviewKind.LYRIC_SEEK, SettingPreviewKind.LYRIC_SCROLL ->
                DemoLyrics(kind,value,target>0f,state.value,time.value,motionEnabled)
            else -> Unit
        }
    }
}

@Composable
private fun DemoCover(index: Int, modifier: Modifier, radius: Dp = 9.dp) {
    Image(
        painterResource(demoCovers[Math.floorMod(index,demoCovers.size)]),
        contentDescription=null, contentScale=ContentScale.Crop,
        modifier=modifier.clip(RoundedCornerShape(radius)),
    )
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

/** A cropped, readable now-playing scene with the real background renderer. */
@Composable
private fun DemoPlayer(immersive:Boolean,background:PlayerBackgroundStyle,compact:Boolean,clock:State<Long>) {
    val scheme=MaterialTheme.colorScheme
    val colored=immersive || background!=PlayerBackgroundStyle.DEFAULT
    val ink=if(colored) previewInk else scheme.onSurface
    val base=if(colored) Color(0xFF24263A) else scheme.surface
    val shape=RoundedCornerShape(17.dp)
    BoxWithConstraints(
        Modifier.widthIn(max=if(compact) 200.dp else 192.dp).fillMaxWidth(.66f)
            .fillMaxHeight(.93f).clip(shape).background(base).border(1.dp,ink.copy(alpha=.10f),shape)
    ) {
        val cover=if(compact) 65.dp else 91.dp
        if(!immersive) PlayerBackground(background,previewPalette,animated=false,sharedAnimationTime=clock)
        Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
            if(immersive) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    DemoCover(0,Modifier.fillMaxSize(),0.dp)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent,.55f to Color.Transparent,1f to base)))
                    DemoGlyph(R.drawable.expand_more,previewInk,16.dp,Modifier.align(Alignment.TopStart).padding(8.dp))
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal=9.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                    DemoGlyph(R.drawable.expand_more,ink,14.dp)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.width(28.dp).height(3.dp).background(ink.copy(alpha=.20f),CircleShape))
                    Spacer(Modifier.weight(1f))
                    DemoGlyph(R.drawable.capsule_setting_lyrics,ink,12.dp)
                }
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center) {
                    DemoCover(0,Modifier.size(cover),10.dp)
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal=12.dp).padding(bottom=7.dp),verticalArrangement=Arrangement.spacedBy(if(compact) 4.dp else 6.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(demoTitles[0],fontSize=if(compact) 12.sp else 14.sp,lineHeight=16.sp,fontWeight=FontWeight.Bold,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Text(demoArtists[0],fontSize=9.sp,lineHeight=11.sp,color=ink.copy(alpha=.65f),maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    DemoGlyph(R.drawable.favorite_border,ink,15.dp)
                }
                DemoProgress(.42f,ink)
                DemoTransport(ink,base,compact)
            }
        }
    }
}

@Composable
private fun DemoMiniPlayer(style:MiniPlayerBackgroundStyle,clock:State<Long>) {
    val ink=if(style==MiniPlayerBackgroundStyle.THEME) MaterialTheme.colorScheme.onSurface else previewInk
    val shape=RoundedCornerShape(23.dp)
    MiniPlayerSurface(
        style=style,pureBlack=false,colors=previewPalette,animated=false,
        sharedAnimationTime=clock,glassShape=shape,
        modifier=Modifier.fillMaxWidth().height(70.dp).clip(shape).border(1.dp,ink.copy(alpha=.13f),shape),
    ) {
        Row(Modifier.fillMaxSize().padding(9.dp),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(50.dp).border(1.5.dp,ink.copy(alpha=.65f),RoundedCornerShape(13.dp)).padding(3.dp)) {
                DemoCover(0,Modifier.fillMaxSize(),10.dp)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(demoTitles[0],fontSize=14.sp,lineHeight=18.sp,fontWeight=FontWeight.SemiBold,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(demoArtists[0],fontSize=11.sp,lineHeight=14.sp,color=ink.copy(alpha=.65f),maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            DemoGlyph(R.drawable.favorite_border,ink,19.dp)
            Spacer(Modifier.width(9.dp))
            DemoGlyph(R.drawable.pause,ink,24.dp)
        }
    }
}

@Composable
private fun DemoCrop(progress:Float) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(10.dp),contentAlignment=Alignment.Center) {
        val h=minOf(maxHeight,100.dp,maxWidth)
        val wide=minOf(maxWidth,h*1.78f)
        val width=wide+(h-wide)*progress
        // Crop the identical source with fixed height, rather than stretching a picture.
        Box(Modifier.width(width).height(h).clip(RoundedCornerShape(13.dp))) {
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
        BoxWithConstraints(Modifier.fillMaxWidth().height(105.dp).clip(RoundedCornerShape(12.dp)).then(gesture),contentAlignment=Alignment.Center) {
            val cover=minOf(94.dp,maxWidth*.40f)
            val step=cover+12.dp
            val base=floor(index).toInt()
            for(i in base-2..base+2) {
                val distance=i-index
                val focus=(1f-kotlin.math.abs(distance)).coerceIn(0f,1f)
                DemoCover(i,Modifier.offset(x=step*distance).size(cover).graphicsLayer {
                    val scale=.81f+.19f*focus
                    scaleX=scale;scaleY=scale
                    alpha=.35f*progress+.65f*focus+.65f*(1f-progress)*focus
                    alpha=alpha.coerceIn(0f,1f)
                },12.dp)
            }
        }
        Text(demoTitles[Math.floorMod(selected,3)],fontWeight=FontWeight.SemiBold,fontSize=14.sp,lineHeight=17.sp,color=ink)
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp),modifier=Modifier.padding(top=6.dp)) {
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
        Box(Modifier.fillMaxSize().padding(horizontal=22.dp,vertical=13.dp),contentAlignment=Alignment.Center) {
            Box(Modifier.widthIn(max=210.dp).fillMaxWidth().aspectRatio(16f/9f).clip(RoundedCornerShape(11.dp)).background(Color.Black)) {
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
    Box(Modifier.fillMaxWidth(.91f).fillMaxHeight(.88f).clip(RoundedCornerShape(16.dp)).background(scheme.surface).border(1.dp,scheme.outlineVariant.copy(alpha=.5f),RoundedCornerShape(16.dp))) {
        Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=9.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("Capsule",fontSize=15.sp,lineHeight=18.sp,fontWeight=FontWeight.Bold,color=scheme.onSurface,modifier=Modifier.weight(1f))
                DemoGlyph(R.drawable.search,scheme.onSurface,15.dp)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                repeat(3) { i -> DemoCover(i,Modifier.weight(1f).height(34.dp),7.dp) }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(5.dp).fillMaxWidth().height(45.dp-13.dp*progress).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh),verticalAlignment=Alignment.CenterVertically) {
            val icons=listOf(R.drawable.home_filled,R.drawable.search,R.drawable.library_outlined)
            for(i in 0..2) {
                val ink=if(i==0)scheme.primary else scheme.onSurfaceVariant
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Box(Modifier.width(38.dp).height(20.dp).background(if(i==0)scheme.primary.copy(alpha=.13f) else Color.Transparent,CircleShape),contentAlignment=Alignment.Center) {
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
    Column(Modifier.fillMaxSize().padding(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.Center) {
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
            Box(Modifier.fillMaxWidth().height(26.dp).then(lineGesture).graphicsLayer {
                translationY=if(kind==SettingPreviewKind.LYRIC_SCROLL) -7.dp.toPx()*progress*phase else if(slide) -4.dp.toPx()*phase else 0f
            }.background(if(glow) scheme.primary.copy(alpha=.12f*focus) else Color.Transparent,RoundedCornerShape(8.dp)),contentAlignment=Alignment.CenterStart) {
                Text(demoLyrics[i],fontSize=14.sp,lineHeight=19.sp,fontWeight=if(focus>.5f) FontWeight.Bold else FontWeight.Medium,
                    textAlign=alignment,color=if(karaoke && focus>.5f) scheme.primary else fg,maxLines=1,overflow=TextOverflow.Ellipsis,
                    modifier=Modifier.fillMaxWidth().padding(horizontal=4.dp).graphicsLayer {
                        alpha=if(kind==SettingPreviewKind.LYRICS && value=="FADE" && focus>.5f) .45f+.55f*phase else 1f
                    })
            }
        }
        if(kind==SettingPreviewKind.LYRIC_SEEK) DemoProgress((position+1f)/demoLyrics.size,scheme.primary,Modifier.padding(top=5.dp))
    }
}
