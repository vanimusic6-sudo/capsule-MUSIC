/* Capsule MUSIC — local UI-only previews. GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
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
    SettingPreviewKind.LYRICS -> 184.dp
    SettingPreviewKind.LYRIC_ALIGNMENT -> 132.dp
    else -> 144.dp
}

@Composable
internal fun CapsuleVisualSettingPreview(kind: SettingPreviewKind, value: String, enabled: Boolean, lightBackground: String = "DEFAULT", activePage: Boolean = true, stacked: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val motionEnabled = LocalCapsuleBackgroundMotionEnabled.current
    var visible by remember { mutableStateOf(false) }
    val target = if (enabled && value == "true") 1f else 0f
    // Keep a single reversible progress; layout visibility must not snap it on a toggle.
    val state = animateFloatAsState(target, PreviewStyle.tween(enabled=motionEnabled), label="visual-preview-state")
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
            time.animateTo(1f, if(kind==SettingPreviewKind.LYRICS || kind==SettingPreviewKind.LYRIC_SCROLL) tween(2200,easing=LinearEasing) else PreviewStyle.tween(1100))
            demonstrated = true
        } else if (!temporal || !motionEnabled) {
            time.animateTo(0f, PreviewStyle.tween(enabled=motionEnabled))
            demonstrated=false
        }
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
            SettingPreviewKind.PLAYER -> LayoutMarker(if(value=="IMMERSIVE") 1f else 0f,
                clock=sharedClock, stacked=stacked)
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
            SettingPreviewKind.QUEUE_SWIPE -> DemoQueueSwipe(target>0f,state.value,motionEnabled)
            SettingPreviewKind.BLUR, SettingPreviewKind.LYRIC_EXPAND, SettingPreviewKind.LYRIC_LINE,
            SettingPreviewKind.MUTE_PAUSE, SettingPreviewKind.QUEUE_SAVE ->
                CompactBehaviorMarker(kind, state.value)
            else -> Unit
        }
    }
}

/** Locally drawn album art; same palette and corner geometry everywhere. */
@Composable
private fun DemoCover(index: Int, modifier: Modifier, radius: Dp = 9.dp) {
    val paper=MaterialTheme.colorScheme.surfaceContainerHigh
    Canvas(modifier.clip(RoundedCornerShape(radius))) {
        softCoverArt(StickerBounds(0f,0f,size.width,size.height,radius.toPx()),index,paper)
    }
}
@Composable
private fun DemoProgress(progress:Float, ink:Color, modifier:Modifier=Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(ink.copy(alpha=.19f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f,1f)).fillMaxHeight().background(ink,CircleShape))
    }
}

/** Player designs share the actual transport layout; only the artwork and scene differ.
 * Light has an inset square, while Immersion carries the artwork tone into the controls. */
@Composable
private fun LayoutMarker(immersive: Float, background: PlayerBackgroundStyle = PlayerBackgroundStyle.DEFAULT, clock: State<Long>, stacked:Boolean=false) {
    val scheme=MaterialTheme.colorScheme
    val immersion=immersive>.5f
    val shape=RoundedCornerShape(PreviewStyle.CardRadius.dp)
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
                val artTone=lerp(material,Color(0xFF9CAEB4),.30f)
                val artLight=lerp(artTone,Color(0xFFC6BECE),.27f)
                if(immersion) {
                    // Match the actual 60% artwork / 55% controls overlap.
                    // No horizontal seam: a quiet empty cover dissolves into the page.
                    drawRoundRect(
                        brush=Brush.verticalGradient(
                            0f to artLight,.44f to artTone,1f to material,
                            startY=2f,endY=114f),
                        topLeft=Offset(2f,2f),size=Size(108f,112f),cornerRadius=CornerRadius(PreviewStyle.CardRadius-1f))
                } else {
                    // A single artwork block and a quiet heading, rather than a tiny screenshot.
                    markerText(ink.copy(alpha=.30f),46f,10f,20f,2f)
                    softCoverArt(StickerBounds(12f,20f,88f,88f,PreviewStyle.CoverRadius),0,material,.40f)
                }
                // Keep one clean contour on the sticker; no double frame around the phone.
                // The outer Compose surface is already the card; no inset phone border.
                val layout=playerPreviewLayout(immersion)
                val metaY=layout.metadata
                val progressY=layout.progress
                val modeY=layout.mode
                val transportY=layout.transport
                markerText(ink,12f,metaY,52f,3.4f)
                markerText(ink.copy(alpha=.49f),12f,metaY+6f,34f,2.1f)
                markerHeart(ink,88f,metaY-4f,13f)
                // A drawn seek bar rather than a miniature reproduction of the controls.
                markerText(ink.copy(alpha=.19f),13f,progressY,86f,3.5f)
                markerText(ink.copy(alpha=.75f),13f,progressY,46f,3.5f)
                // Keep the audio/video silhouette, omit tiny icons and timer labels.
                drawRoundRect(ink.copy(alpha=.085f),Offset(35f,modeY),Size(42f,9f),CornerRadius(4.5f))
                drawRoundRect(ink.copy(alpha=.22f),Offset(36.5f,modeY+1.5f),Size(19f,6f),CornerRadius(3f))
                // Three illustrative transport marks with a generous, rounded panel.
                // A light filled transport surface, no enclosing outline.
                drawRoundRect(ink.copy(alpha=.065f),Offset(12f,transportY),Size(88f,layout.transportHeight),CornerRadius(8f))
                val cy=transportY+layout.transportHeight*.5f
                markerSkip(ink.copy(alpha=.65f),31f,cy,11f,false)
                drawCircle(ink.copy(alpha=.12f),9f,Offset(56f,cy))
                markerCenteredPlay(ink,56f,cy,12f)
                markerSkip(ink.copy(alpha=.65f),81f,cy,11f,true)
                markerText(ink.copy(alpha=.49f),40f,layout.rail,32f,1.9f)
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
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val w=minOf(maxWidth*.96f,240.dp)
        MiniPlayerSurface(style=style,pureBlack=false,colors=previewPalette,animated=false,sharedAnimationTime=clock,
            glassShape=shape,modifier=Modifier.width(w).height(w*.27f).clip(shape)) {
            StickerCanvas(Modifier.fillMaxSize(),220f,60f) { defaultInk,paper,_ ->
                val ink=if(style==MiniPlayerBackgroundStyle.THEME) defaultInk else Color.White.copy(alpha=.86f)
                // The real mini material supplies the single outer surface.
                drawCircle(ink.copy(alpha=.22f),21f,Offset(31f,30f),style=Stroke(1.5f))
                drawArc(ink,startAngle=-90f,sweepAngle=212f,useCenter=false,topLeft=Offset(10f,9f),size=Size(42f,42f),style=Stroke(2f,cap=StrokeCap.Round))
                softCoverArt(StickerBounds(13.5f,12.5f,35f,35f,17.5f),1,paper,.86f)
                drawCircle(Color.Black.copy(alpha=.18f),17.5f,Offset(31f,30f))
                markerCenteredPlay(Color.White.copy(alpha=.95f),31f,30f,15f)
                markerText(ink,63f,24f,77f,3.7f)
                markerText(ink.copy(alpha=.52f),63f,36f,52f,2.4f)
                markerHeart(ink,181f,21f,18f)
            }
        }
    }
}

/** Crop the same muted artwork; the excluded sides remain as ghost guides. */
@Composable
private fun DemoCrop(progress:Float) {
    StickerCanvas(Modifier.fillMaxSize(),240f,100f) { ink,paper,accent ->
        rotate(-4f,Offset(120f,50f)) {
            val original=StickerBounds(51f,14f,138f,72f,PreviewStyle.CoverRadius)
            val crop=cropPreviewBounds(progress)
            // Ghost of the original, then the same original artwork clipped to the selection.
            // The clip and the outline use identical rounded geometry, including all four corners.
            softCoverArt(original,2,paper,.36f)
            clipPath(stickerMask(original)) {
                drawRect(paper.copy(alpha=.65f*progress),Offset(original.x,original.y),Size(original.width,original.height))
            }
            clipPath(stickerMask(crop)) { softCoverArt(original,2,paper,.82f) }
            markerFrame(ink.copy(alpha=.65f),crop.x,crop.y,crop.width,crop.height,crop.radius)
            val x=crop.x
            val w=crop.width
            if(progress>.12f) {
                val guideAlpha=((progress-.12f)/.25f).coerceIn(0f,1f)
                markerDash(ink.copy(alpha=.45f*guideAlpha),51f,9f,x,9f)
                markerDash(ink.copy(alpha=.45f*guideAlpha),x+w,91f,189f,91f)
                markerArrow(accent.copy(alpha=.75f*guideAlpha),32f,50f,x-6f,50f)
                markerArrow(accent.copy(alpha=.75f*guideAlpha),208f,50f,x+w+6f,50f)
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
            if(motionEnabled) position.animateTo(start.roundToInt().toFloat(),PreviewStyle.settle())
            else position.snapTo(start.roundToInt().toFloat())
        }
    }
    suspend fun settle(target:Float) {
        if(motionEnabled) position.animateTo(target.coerceIn(-999f,999f),PreviewStyle.settle())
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
        BoxWithConstraints(Modifier.fillMaxWidth().height(84.dp).clipToBounds().then(gesture),contentAlignment=Alignment.Center) {
            val cover=minOf(66.dp,maxWidth*.29f)
            val step=cover+5.dp
            val base=floor(index).toInt()
            for(i in (base-2..base+2).sortedByDescending { kotlin.math.abs(it-index) }) {
                val distance=i-index
                val focus=(1f-kotlin.math.abs(distance)).coerceIn(0f,1f)
                DemoCover(i,Modifier.offset(x=step*distance).size(cover).graphicsLayer {
                    val scale=.88f+.12f*focus
                    scaleX=scale;scaleY=scale
                    rotationZ=(distance*5f*progress).coerceIn(-8f,8f)
                    alpha=(.38f*progress+.62f*focus+.38f*(1f-progress)*focus)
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
        val drift=.88f+.12f*time
        drawRoundRect(brush=Brush.radialGradient(
            listOf(accent.copy(alpha=.22f*glow*drift),accent.copy(alpha=.07f*glow),Color.Transparent),
            center=Offset(120f,53f),radius=104f),topLeft=Offset(8f,2f),size=Size(224f,100f),cornerRadius=CornerRadius(15f))
        softCoverArt(StickerBounds(52f,14f,136f,76.5f,PreviewStyle.CardRadius),1,paper,.70f)
        drawCircle(paper.copy(alpha=.88f),13f,Offset(120f,49f))
        markerCenteredPlay(ink,120f,49f,16f)
        markerText(ink.copy(alpha=.21f),65f,80f,110f,2.5f)
        markerText(ink,65f,80f,40f+25f*time*glow,2.5f)
    }
}

@Composable
private fun DemoNavigation(progress:Float) {
    StickerCanvas(Modifier.fillMaxSize(),240f,108f) { ink,paper,accent ->
        rotate(-2f,Offset(120f,54f)) {
            // Only a small suggestion of the page above the navigation.
            for(i in 0..1) markerText(ink.copy(alpha=.16f),57f,40f+i*9f,92f-i*25f,3f)
            val h=30f-10f*progress
            val top=94f-h
            drawRoundRect(paper,Offset(46f,top),Size(148f,h),CornerRadius(h*.36f))
            drawRoundRect(ink.copy(alpha=.09f),Offset(50f,top+3f),Size(40f,h-6f),CornerRadius((h-6f)*.33f))
            // Home, search, library: actual order, labels disappear in compact mode.
            val layout=navigationPreviewLayout(progress)
            val y=top+layout.iconCenter
            markerHome(ink,70f,y)
            markerSearch(ink.copy(alpha=.72f),120f,y)
            markerLibrary(ink.copy(alpha=.72f),170f,y)
            for(i in 0..2) markerText(ink.copy(alpha=.60f*layout.labelAlpha),62f+50f*i,top+h-5f,16f,1.6f)
            markerDash(accent,210f,top,220f,top)
            markerDash(accent,210f,94f,220f,94f)
        }
    }
}

/** A stable four-line sample. Focus, word fill and actual vertical scrolling are
 * derived from one clock, not from independently restarting line animations. */
@Composable
private fun DemoLyrics(kind:SettingPreviewKind,value:String,enabled:Boolean,progress:Float,phase:Float,motionEnabled:Boolean) {
    val scheme=MaterialTheme.colorScheme
    var selected by remember { mutableIntStateOf(1) }
    val seekPosition by animateFloatAsState(if(enabled)selected.toFloat() else 1f,
        PreviewStyle.tween(330,motionEnabled),label="lyric-preview-seek")
    val pose=lyricPreviewPose(kind,if(value=="NONE" && kind==SettingPreviewKind.LYRICS)0f else phase,progress,seekPosition)
    val hint=stringResource(R.string.capsule_preview_tap)
    val alignment=if(kind==SettingPreviewKind.LYRIC_ALIGNMENT) when(value) {
        "CENTER"->TextAlign.Center
        "RIGHT"->TextAlign.End
        else->TextAlign.Start
    } else TextAlign.Start
    if(kind==SettingPreviewKind.LYRIC_ALIGNMENT) {
        LyricAlignmentMarker(value)
        return
    }
    val style=if(kind==SettingPreviewKind.LYRICS)value else "NONE"
    val ink=scheme.onSurface
    val accent=lerp(ink,scheme.primary,.24f)
    val scrolling=kind==SettingPreviewKind.LYRIC_SCROLL || kind==SettingPreviewKind.LYRIC_SEEK
    val rowHeight=if(kind==SettingPreviewKind.LYRICS) 36.dp else 24.dp
    val textSize=if(kind==SettingPreviewKind.LYRICS) 13.sp else 11.sp
    Column(Modifier.fillMaxSize().padding(horizontal=if(kind==SettingPreviewKind.LYRICS || kind==SettingPreviewKind.LYRIC_ALIGNMENT) 10.dp else 24.dp,vertical=8.dp),
        verticalArrangement=Arrangement.Center) {
        Box(Modifier.fillMaxWidth().height(rowHeight*4).clipToBounds()) {
            Column(Modifier.fillMaxWidth().wrapContentSize(Alignment.TopStart,unbounded=true).height(rowHeight*(if(scrolling)5 else 4)).graphicsLayer { translationY=if(scrolling) -pose.scrollRows*rowHeight.toPx() else 0f }) {
                // A fifth line is available to enter the viewport naturally while scrolling.
                val lines=if(scrolling)demoLyrics+"A quiet new day" else demoLyrics
                lines.forEachIndexed { i,line ->
                    val focus=(1f-kotlin.math.abs(i-pose.focus)).coerceIn(0f,1f)
                    val fill=(pose.clock-i).coerceIn(0f,1f)
                    val base=ink.copy(alpha=.29f+.71f*focus)
                    val lineGesture=if(kind==SettingPreviewKind.LYRIC_SEEK && enabled) Modifier.pointerInput(i) {
                        detectTapGestures { selected=i }
                    }.semantics { contentDescription=hint;onClick { selected=i;true } } else Modifier
                    Box(Modifier.fillMaxWidth().height(rowHeight).then(lineGesture),contentAlignment=Alignment.CenterStart) {
                        val words=remember(line){line.split(" ")}
                        val sample=buildAnnotatedString {
                            if(style=="SLIDE") {
                                val dim=ink.copy(alpha=.25f+.15f*focus)
                                val lit=ink.copy(alpha=.38f+.62f*focus)
                                val span=if(fill<=0f) SpanStyle(color=dim) else if(fill>=1f) SpanStyle(color=lit) else SpanStyle(brush=Brush.horizontalGradient(
                                    0f to lit,(fill-.08f).coerceAtLeast(0f) to lit,
                                    (fill+.08f).coerceAtMost(1f) to dim,1f to dim))
                                withStyle(span){ append(line) }
                            } else words.forEachIndexed { wordIndex,word ->
                                val f=(fill*words.size-wordIndex).coerceIn(0f,1f)
                                val soft=f*f*(3f-2f*f)
                                val dim=ink.copy(alpha=.25f+.15f*focus)
                                val lit=ink.copy(alpha=.38f+.62f*focus)
                                val color=when(style) {
                                    "FADE" -> lerp(dim,lit,soft)
                                    "KARAOKE","APPLE","ARCHIVE_TUNE","BRACCATO" -> lerp(dim,lit,soft)
                                    else -> base
                                }
                                val shadow=if(style=="GLOW") Shadow(accent.copy(alpha=.42f*focus*soft),Offset.Zero,5f) else null
                                val span=when {
                                    style=="KARAOKE" || style=="APPLE" || style=="BRACCATO" -> {
                                        val edge=if(style=="KARAOKE") .025f else .12f
                                        if(f<=0f) SpanStyle(color=dim) else if(f>=1f) SpanStyle(color=lit) else SpanStyle(brush=Brush.horizontalGradient(
                                            0f to lit,(f-edge).coerceAtLeast(0f) to lit,
                                            (f+edge).coerceAtMost(1f) to dim,1f to dim))
                                    }
                                    style=="ARCHIVE_TUNE" -> SpanStyle(color=color,shadow=Shadow(accent.copy(alpha=.15f*focus*soft),Offset.Zero,3f))
                                    else -> SpanStyle(color=color,shadow=shadow)
                                }
                                withStyle(span) {
                                    append(word);if(wordIndex<words.lastIndex)append(" ")
                                }
                            }
                        }
                        val lineScale=when(style) {
                            "APPLE" -> .96f+.04f*focus
                            "ARCHIVE_TUNE" -> .97f+.03f*focus
                            else -> 1f
                        }
                        Text(sample,fontSize=textSize,lineHeight=if(kind==SettingPreviewKind.LYRICS) 19.sp else 15.sp,fontWeight=FontWeight.SemiBold,
                            textAlign=alignment,maxLines=1,overflow=TextOverflow.Ellipsis,
                            modifier=Modifier.fillMaxWidth().padding(horizontal=4.dp).graphicsLayer {
                                scaleX=lineScale;scaleY=lineScale
                                transformOrigin=TransformOrigin(if(alignment==TextAlign.End)1f else if(alignment==TextAlign.Center).5f else 0f,.5f)
                            })
                    }
                }
            }
        }
        if(kind==SettingPreviewKind.LYRIC_SEEK) DemoProgress((pose.focus+1f)/5f,scheme.primary.copy(alpha=.35f+.65f*progress),Modifier.padding(top=5.dp))
    }
}

/** Different line lengths make all three physical alignment anchors visible. */
@Composable
private fun LyricAlignmentMarker(value:String) {
    StickerCanvas(Modifier.fillMaxSize(),180f,108f) { ink,_,accent ->
        val lengths=listOf(82f,120f,94f,64f)
        val left=18f
        val right=162f
        lengths.forEachIndexed { i,length ->
            val x=lyricAlignmentStart(value,left,right,length)
            val y=23f+i*20f
            markerText(if(i==1)ink else ink.copy(alpha=.34f),x,y,length,if(i==1)5f else 3.5f)
        }
        val anchor=when(value){"CENTER"->90f;"RIGHT"->right;else->left}
        markerDash(accent.copy(alpha=.35f),anchor,6f,anchor,14f)
        markerDash(accent.copy(alpha=.35f),anchor,91f,anchor,100f)
    }
}
internal fun lyricAlignmentStart(value:String,left:Float,right:Float,length:Float):Float {
    val w=length.coerceIn(0f,(right-left).coerceAtLeast(0f))
    return when(value) {
        "CENTER" -> left+(right-left-w)*.5f
        "RIGHT" -> right-w
        else -> left
    }
}

internal data class LyricPreviewPose(val focus:Float,val clock:Float,val scrollRows:Float)
internal fun lyricPreviewPose(kind:SettingPreviewKind,phase:Float,progress:Float,seek:Float):LyricPreviewPose {
    val p=phase.coerceIn(0f,1f)
    val clock=if(kind==SettingPreviewKind.LYRICS) 1f+2f*p else 1f
    val transition=((p-.40f)/.35f).coerceIn(0f,1f)
    val smooth=transition*transition*(3f-2f*transition)
    return when(kind) {
        SettingPreviewKind.LYRIC_SCROLL -> {
            val move=smooth*progress.coerceIn(0f,1f)
            LyricPreviewPose(1f+move,1f+move,move)
        }
        SettingPreviewKind.LYRIC_SEEK -> {
            val s=seek.coerceIn(0f,4f)
            LyricPreviewPose(s,s,(s-1f).coerceIn(0f,1f))
        }
        SettingPreviewKind.LYRICS -> LyricPreviewPose(1f+smooth,clock,0f)
        else -> LyricPreviewPose(1f,1f,0f)
    }
}

/** Small, single-purpose diagrams; all positions use normalized coordinates. */
@Composable
private fun CompactBehaviorMarker(kind: SettingPreviewKind, state: Float) {
    StickerCanvas(Modifier.fillMaxSize(),240f,92f) { ink,paper,accent ->
        when(kind) {
            SettingPreviewKind.BLUR -> {
                markerWash(ink,57f,22f,126f,19f,5f,.65f)
                for(i in 0..2) markerText(ink.copy(alpha=.62f),60f,48f+i*9f,55f+i*14f,2.4f)
                val blur=1f-state
                drawRoundRect(paper.copy(alpha=.86f),Offset(52f,12f),Size(136f,25f),CornerRadius(8f))
                markerWash(ink,55f,15f,130f,19f,5f,.55f*blur)
                markerText(ink.copy(alpha=.28f+.36f*state),64f,24f,53f,2.8f)
            }
            SettingPreviewKind.LYRIC_EXPAND -> {
                // The real inline Lyrics card is BELOW the player, not a resized cover.
                val pose=inlineLyricsPreviewPose(state)
                markerSticker(ink,80f,3f,80f,86f,8f,paper)
                clipPath(stickerMask(StickerBounds(82f,5f,76f,82f,6f))) {
                    translate(top=-pose.scroll) {
                        softCoverArt(StickerBounds(93f,10f,54f,44f,6f),0,paper,.60f)
                        markerText(ink,90f,60f,42f,2.3f)
                        markerText(ink.copy(alpha=.52f),90f,66f,28f,1.5f)
                        markerFrame(ink.copy(alpha=.48f),89f,71f,62f,13f,4f)
                        markerCenteredPlay(ink,120f,77.5f,7f)
                        drawRoundRect(ink.copy(alpha=.065f),Offset(85f,pose.cardTop),Size(70f,42f),CornerRadius(6f))
                        markerText(ink,92f,pose.cardTop+9f,26f,2.3f)
                        for(i in 0..2) markerText(ink.copy(alpha=.55f),92f,pose.cardTop+17f+i*7f,52f-i*5f,1.7f)
                    }
                }
                markerArrow(accent.copy(alpha=.76f*state),176f,65f,176f,24f)
            }
            SettingPreviewKind.LYRIC_LINE -> {
                rotate(-4f,Offset(120f,46f)) {
                    markerSticker(ink,84f,3f,72f,86f,7f,paper)
                    softCoverArt(StickerBounds(94f,9f,52f,30f,6f),0,paper,.60f)
                    markerText(accent.copy(alpha=.86f*state),94f,44f,50f,1.8f)
                    val metadata=50f+5f*state
                    markerText(ink,93f,metadata,42f,2f)
                    markerText(ink.copy(alpha=.50f),93f,metadata+5f,28f,1.5f)
                    drawRoundRect(ink.copy(alpha=.065f),Offset(93f,70f),Size(54f,13f),CornerRadius(5f))
                    markerCenteredPlay(ink,120f,76.5f,7f)
                    markerDash(ink.copy(alpha=.35f*state),165f,45f,179f,45f)
                }
            }
            SettingPreviewKind.MUTE_PAUSE -> {
                rotate(-3f,Offset(70f,46f)) {
                    drawRoundRect(paper,Offset(41f,21f),Size(58f,50f),CornerRadius(12f))
                    val speaker=Path().apply{moveTo(52f,40f);lineTo(60f,40f);lineTo(72f,31f);lineTo(72f,60f);lineTo(60f,51f);lineTo(52f,51f);close()}
                    drawPath(speaker,ink,style=Stroke(1.4f))
                    markerLine(accent.copy(alpha=.32f+.68f*state),79f,39f,88f,53f,2f)
                }
                markerArrow(accent.copy(alpha=.80f*state),108f,46f,142f,46f)
                drawCircle(ink.copy(alpha=.66f),25f,Offset(173f,46f),style=Stroke(1.3f))
                markerCenteredPlay(ink.copy(alpha=1f-state),173f,46f,20f)
                markerLine(ink.copy(alpha=state),168f,36f,168f,56f,3f)
                markerLine(ink.copy(alpha=state),178f,36f,178f,56f,3f)
            }
            SettingPreviewKind.QUEUE_SAVE -> {
                rotate(-3f,Offset(83f,46f)) {
                    for(i in 0..2) {
                        softCoverArt(StickerBounds(49f,19f+i*19f,13f,13f,3f),i,paper,.68f)
                        markerText(ink,68f,24f+i*19f,44f,2f)
                        markerText(ink.copy(alpha=.44f),68f,29f+i*19f,30f,1.3f)
                    }
                }
                markerArrow(accent.copy(alpha=.75f*state),132f,46f,155f,46f)
                drawRoundRect(paper,Offset(163f,29f),Size(36f,36f),CornerRadius(10f))
                markerLine(accent.copy(alpha=state),170f,46f,179f,54f,2f)
                markerLine(accent.copy(alpha=state),179f,54f,192f,37f,2f)
            }
            else -> Unit
        }
    }
}

/** The demonstration consumes horizontal drags but never writes the real setting. */
@Composable
private fun DemoQueueSwipe(enabled:Boolean,state:Float,motionEnabled:Boolean) {
    val scope=rememberCoroutineScope()
    val offset=remember { Animatable(0f) }
    var interacting by remember { mutableStateOf(false) }
    var settlingNow by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    var settling by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(enabled) {
        if(!enabled) { settling?.cancel();interacting=false;settlingNow=false;offset.snapTo(0f) }
    }
    val gesture=if(enabled) Modifier.pointerInput(motionEnabled) {
        detectHorizontalDragGestures(
            onDragStart={
                settling?.cancel()
                drag=if(settlingNow)offset.value else if(interacting)drag else 0f
                settlingNow=false
                interacting=true
            },
            onHorizontalDrag={change,amount->
                change.consume()
                drag=(drag-amount/(size.width.coerceAtLeast(1)*.30f)).coerceIn(0f,1f)
            },
            onDragEnd={
                val start=drag
                settling=scope.launch {
                    offset.snapTo(start)
                    settlingNow=true
                    if(motionEnabled) offset.animateTo(1f,PreviewStyle.tween(220)) else offset.snapTo(1f)
                    interacting=false
                    settlingNow=false
                    offset.snapTo(0f)
                }
            },
            onDragCancel={
                val start=drag
                settling?.cancel()
                settling=scope.launch {
                    offset.snapTo(start)
                    settlingNow=true
                    if(motionEnabled) offset.animateTo(1f,PreviewStyle.tween(220)) else offset.snapTo(1f)
                    interacting=false
                    settlingNow=false
                }
            },
        )
    } else Modifier
    // State animation remains the normal demonstration; the active drag temporarily owns it.
    val progress=if(settlingNow) offset.value else if(interacting) drag else state
    StickerCanvas(Modifier.fillMaxSize().then(gesture),240f,92f) { ink,paper,accent ->
        val pose=queueSwipePreviewPose(progress)
        markerFrame(ink.copy(alpha=.30f),38f,28f,164f,44f,9f,paper)
        if(pose.progress>.001f) {
            markerWash(accent,38f,28f,164f,44f,9f,.82f)
            val plus=accent.copy(alpha=queuePlusAlpha(pose))
            markerLine(plus,pose.plusX,43f,pose.plusX,57f,2f)
            markerLine(plus,pose.plusX-7f,50f,pose.plusX+7f,50f,2f)
        }
        markerSticker(ink,pose.rowLeft,28f,164f,44f,9f,paper)
        softCoverArt(StickerBounds(pose.rowLeft+9f,35f,30f,30f,6f),2,paper,.82f)
        markerText(ink,pose.rowLeft+51f,43f,91f,3f)
        markerText(ink.copy(alpha=.52f),pose.rowLeft+51f,54f,70f,1.8f)
        markerArrow(accent.copy(alpha=.80f*pose.progress),pose.arrowStartX,pose.arrowY,pose.arrowEndX,pose.arrowY)
    }
}

internal data class InlineLyricsPreviewPose(val scroll:Float,val cardTop:Float)
internal fun inlineLyricsPreviewPose(progress:Float)=InlineLyricsPreviewPose(52f*progress.coerceIn(0f,1f),92f)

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

/** Shared, testable layout in sticker units; every control lives in its own lane. */
internal data class PlayerPreviewLayout(
    val metadata:Float,val progress:Float,val mode:Float,val transport:Float,
    val transportHeight:Float,val rail:Float,
)
internal fun playerPreviewLayout(immersive:Boolean):PlayerPreviewLayout =
    if(immersive) PlayerPreviewLayout(109f,125f,138f,153f,23f,184f)
    else PlayerPreviewLayout(116f,131f,143f,157f,22f,185f)

internal data class NavigationPreviewLayout(val iconCenter:Float,val labelAlpha:Float)
internal fun navigationPreviewLayout(progress:Float):NavigationPreviewLayout {
    val p=progress.coerceIn(0f,1f)
    return NavigationPreviewLayout(10f,(1f-p/.48f).coerceIn(0f,1f))
}
internal fun queuePlusAlpha(pose:QueueSwipePreviewPose):Float =
    ((pose.plusX-8f-pose.rowRight)/6f).coerceIn(0f,1f)*pose.progress

internal fun cropPreviewBounds(progress:Float):StickerBounds {
    val width=138f-66f*progress.coerceIn(0f,1f)
    return StickerBounds(120f-width*.5f,14f,width,72f,PreviewStyle.CoverRadius)
}
