/* Capsule MUSIC — original marker illustration primitives, GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.material3.MaterialTheme

/** Soft pen illustration: controlled curves, quiet tonal washes, no texture or noise. */
internal fun DrawScope.markerLine(ink:Color, x:Float,y:Float,x2:Float,y2:Float,width:Float=1.2f) {
    val dx=x2-x; val dy=y2-y
    val path=Path().apply {
        moveTo(x,y)
        quadraticBezierTo(x+dx*.50f-dy*.003f,y+dy*.50f+dx*.003f,x2,y2)
    }
    drawPath(path,ink,style=Stroke(width*.94f,cap=StrokeCap.Round,join=StrokeJoin.Round))
}
internal fun DrawScope.markerFrame(ink:Color,x:Float,y:Float,w:Float,h:Float,r:Float=7f,fill:Color=Color.Transparent) {
    if(w<=0f || h<=0f)return
    val corner=CornerRadius(r.coerceIn(0f,minOf(w,h)*.5f))
    if(fill!=Color.Transparent) drawRoundRect(fill,Offset(x,y),Size(w,h),corner)
    drawRoundRect(ink.copy(alpha=ink.alpha*.72f),Offset(x,y),Size(w,h),corner,
        style=Stroke(if(minOf(w,h)>18f)1.05f else .85f,cap=StrokeCap.Round,join=StrokeJoin.Round))
}
/** A single muted marker wash. No stripes, grain or repeated strokes. */
internal fun DrawScope.markerWash(ink:Color,x:Float,y:Float,w:Float,h:Float,r:Float=3f,strength:Float=1f) {
    if(w<=0f || h<=0f)return
    val opacity=ink.alpha*strength.coerceIn(0f,1f)
    val corner=CornerRadius(r.coerceIn(0f,minOf(w,h)*.5f))
    drawRoundRect(
        brush=Brush.linearGradient(
            listOf(ink.copy(alpha=opacity*.23f),ink.copy(alpha=opacity*.145f)),
            start=Offset(x,y),end=Offset(x+w,y+h)),
        topLeft=Offset(x,y),size=Size(w,h),cornerRadius=corner,
    )
}
/** A quiet, inset sticker edge with no separate background tile. */
internal fun DrawScope.markerSticker(ink:Color,x:Float,y:Float,w:Float,h:Float,r:Float,fill:Color=Color.Transparent) {
    if(w<=0f || h<=0f)return
    val corner=CornerRadius(r.coerceIn(0f,minOf(w,h)*.5f))
    if(fill!=Color.Transparent) {
        drawRoundRect(ink.copy(alpha=ink.alpha*.075f),Offset(x+.65f,y+1.5f),Size(w,h),corner)
        drawRoundRect(fill,Offset(x,y),Size(w,h),corner)
    }
    markerFrame(ink.copy(alpha=ink.alpha*.78f),x,y,w,h,r)
}

internal fun DrawScope.markerDash(ink:Color,x:Float,y:Float,x2:Float,y2:Float) {
    drawLine(ink,Offset(x,y),Offset(x2,y2),1f,StrokeCap.Round,
        pathEffect=PathEffect.dashPathEffect(floatArrayOf(3.5f,4.5f)))
}
internal fun DrawScope.markerHeart(ink:Color,x:Float,y:Float,s:Float) {
    val path=Path().apply {
        moveTo(x+s*.50f,y+s*.91f)
        cubicTo(x+s*.26f,y+s*.75f,x-s*.04f,y+s*.40f,x+s*.08f,y+s*.20f)
        cubicTo(x+s*.19f,y-s*.03f,x+s*.40f,y+s*.08f,x+s*.50f,y+s*.26f)
        cubicTo(x+s*.65f,y-.03f,x+s*.93f,y+s*.04f,x+s*.97f,y+s*.27f)
        cubicTo(x+s*1.03f,y+s*.48f,x+s*.76f,y+s*.72f,x+s*.50f,y+s*.91f)
    }
    drawPath(path,ink.copy(alpha=ink.alpha*.09f))
    drawPath(path,ink,style=Stroke(1.15f,cap=StrokeCap.Round,join=StrokeJoin.Round))
}
internal fun DrawScope.markerPlay(ink:Color,x:Float,y:Float,s:Float) {
    val path=Path().apply{moveTo(x,y);lineTo(x+s*.83f,y+s*.50f);lineTo(x,y+s);close()}
    drawPath(path,ink.copy(alpha=ink.alpha*.20f))
    drawPath(path,ink,style=Stroke(1.15f,cap=StrokeCap.Round,join=StrokeJoin.Round))
}
/** Metadata is a deliberate rounded stroke, distinct from decorative pen lines. */
internal fun DrawScope.markerText(ink:Color,x:Float,y:Float,w:Float,weight:Float=2.2f) {
    if(w<=0f)return
    drawLine(ink,Offset(x,y),Offset(x+w,y),weight,StrokeCap.Round)
}
internal fun DrawScope.markerArrow(ink:Color,x:Float,y:Float,x2:Float,y2:Float) {
    markerLine(ink,x,y,x2,y2)
    val delta=Offset(x2-x,y2-y)
    val len=delta.getDistance().coerceAtLeast(.01f)
    val u=delta/len
    val perp=Offset(-u.y,u.x)
    val end=Offset(x2,y2)
    val a=end-u*6f+perp*3.5f;val b=end-u*6f-perp*3.5f
    markerLine(ink,a.x,a.y,x2,y2);markerLine(ink,b.x,b.y,x2,y2)
}
@Composable
internal fun StickerCanvas(modifier:Modifier, width:Float,height:Float, draw:DrawScope.(Color,Color,Color)->Unit) {
    val scheme=MaterialTheme.colorScheme
    val ink=lerp(scheme.onSurface,scheme.onSurfaceVariant,.22f).copy(alpha=.86f)
    val paper=lerp(scheme.surfaceContainerHigh,scheme.surfaceContainerHighest,.42f)
    val accent=lerp(scheme.primary,scheme.onSurfaceVariant,.20f).copy(alpha=.83f)
    Canvas(modifier) {
        val scale=minOf(size.width/(width+8f),size.height/(height+8f))
        if(scale<=0f)return@Canvas
        withTransform({
            translate((size.width-width*scale)*.5f,(size.height-height*scale)*.5f)
            scale(scale,scale,Offset.Zero)
        }) { draw(ink,paper,accent) }
    }
}

/** Concentric contours share a single radius; insets cannot round independently. */
internal data class StickerBounds(val x:Float,val y:Float,val width:Float,val height:Float,val radius:Float) {
    fun inset(amount:Float):StickerBounds {
        val d=amount.coerceIn(0f,minOf(width,height)*.5f)
        return StickerBounds(x+d,y+d,width-2f*d,height-2f*d,(radius-d).coerceAtLeast(0f))
    }
}
internal fun DrawScope.markerPanel(ink:Color,bounds:StickerBounds,fill:Color,strength:Float=.65f) {
    markerSticker(ink,bounds.x,bounds.y,bounds.width,bounds.height,bounds.radius,fill)
    val inner=bounds.inset(2f)
    markerWash(ink,inner.x,inner.y,inner.width,inner.height,inner.radius,strength)
}
internal fun DrawScope.markerCenteredPlay(ink:Color,x:Float,y:Float,s:Float) {
    markerPlay(ink,x-s*.415f,y-s*.5f,s)
}
internal fun DrawScope.markerSkip(ink:Color,x:Float,y:Float,s:Float,next:Boolean) {
    val dir=if(next)1f else -1f
    val tip=x+dir*s*.18f
    val base=x-dir*s*.32f
    val path=Path().apply {
        moveTo(base,y-s*.38f);lineTo(tip,y);lineTo(base,y+s*.38f);close()
    }
    drawPath(path,ink.copy(alpha=ink.alpha*.15f))
    drawPath(path,ink,style=Stroke(1.15f,cap=StrokeCap.Round,join=StrokeJoin.Round))
    markerLine(ink,x+dir*s*.34f,y-s*.38f,x+dir*s*.34f,y+s*.38f,1.15f)
}
internal fun DrawScope.markerDots(ink:Color,x:Float,y:Float) {
    for(i in -1..1) drawCircle(ink,1.05f,Offset(x+i*3.4f,y))
}

/** Original local artwork and motion vocabulary; no image downloads or bitmap cache. */
internal object PreviewStyle {
    const val CardRadius=12f
    const val CoverRadius=9f
    const val MotionMs=300
    val Ease=CubicBezierEasing(.26f,0f,.72f,1f)
    fun tween(duration:Int=MotionMs,enabled:Boolean=true)=
        androidx.compose.animation.core.tween<Float>(if(enabled)duration else 0,easing=Ease)
    fun settle()=spring<Float>(dampingRatio=.94f,stiffness=400f)
    fun deckTween()=androidx.compose.animation.core.tween<Float>(400,easing=CubicBezierEasing(.32f,0f,.68f,1f))
}
private val softCoverColors=listOf(
    listOf(Color(0xFFAC9EBF),Color(0xFF7D91A6),Color(0xFFDDD0C4)),
    listOf(Color(0xFF98B3AD),Color(0xFF7893A5),Color(0xFFC6D3BE)),
    listOf(Color(0xFFD0B29F),Color(0xFFB38E9F),Color(0xFFE5D3B6)),
)
/** Three quiet abstract covers in one art direction: broad, softly lit fields.
 * The same normalized composition is cropped to the requested shape. */
internal fun DrawScope.softCoverArt(bounds:StickerBounds,index:Int,paper:Color,strength:Float=1f) {
    if(bounds.width<=0f || bounds.height<=0f)return
    val (x,y,w,h,r)=bounds
    val colors=softCoverColors[Math.floorMod(index,softCoverColors.size)]
    val mix=strength.coerceIn(0f,1f)*.76f
    val a=lerp(paper,colors[0],mix)
    val b=lerp(paper,colors[1],mix)
    val c=lerp(paper,colors[2],mix)
    val corner=CornerRadius(r.coerceIn(0f,minOf(w,h)*.5f))
    clipPath(stickerMask(bounds)) {
        drawRoundRect(Brush.linearGradient(listOf(a,b),Offset(x,y),Offset(x+w,y+h)),Offset(x,y),Size(w,h),corner)
        drawRect(Brush.radialGradient(listOf(c.copy(alpha=.78f),Color.Transparent),
            center=Offset(x+w*.18f,y+h*.13f),radius=maxOf(w,h)*.83f),Offset(x,y),Size(w,h))
        drawRect(Brush.radialGradient(listOf(a.copy(alpha=.80f),Color.Transparent),
            center=Offset(x+w*.88f,y+h*.85f),radius=maxOf(w,h)*.72f),Offset(x,y),Size(w,h))
    }
}

internal fun stickerMask(bounds:StickerBounds):Path {
    val (x,y,w,h,r)=bounds
    return Path().apply { addRoundRect(RoundRect(x,y,x+w,y+h,CornerRadius(r.coerceIn(0f,minOf(w,h)*.5f)))) }
}

/** Small original line drawings, shared stroke with the other preview symbols. */
internal fun DrawScope.markerHome(ink:Color,x:Float,y:Float) {
    val path=Path().apply {
        moveTo(x-5.8f,y-.6f);lineTo(x,y-5.8f);lineTo(x+5.8f,y-.6f)
        moveTo(x-4.4f,y-1.8f);lineTo(x-4.4f,y+5f);lineTo(x+4.4f,y+5f);lineTo(x+4.4f,y-1.8f)
        moveTo(x-1.5f,y+5f);lineTo(x-1.5f,y+1.6f);lineTo(x+1.5f,y+1.6f);lineTo(x+1.5f,y+5f)
    }
    drawPath(path,ink,style=Stroke(1.35f,cap=StrokeCap.Round,join=StrokeJoin.Round))
}
internal fun DrawScope.markerSearch(ink:Color,x:Float,y:Float) {
    drawCircle(ink,3.9f,Offset(x-1f,y-1f),style=Stroke(1.35f))
    markerLine(ink,x+1.8f,y+1.8f,x+5.3f,y+5.3f,1.45f)
}
internal fun DrawScope.markerLibrary(ink:Color,x:Float,y:Float) {
    val left=x-5.25f
    val right=x+.85f
    val top=y-5.25f
    val stroke=Stroke(1.35f,cap=StrokeCap.Round,join=StrokeJoin.Round)
    fun cell(cx:Float,cy:Float,w:Float,h:Float) {
        drawRoundRect(ink,Offset(cx,cy),Size(w,h),CornerRadius(1.15f),style=stroke)
    }
    cell(left,top,4.4f,5.9f)
    cell(left,top+8.0f,4.4f,2.5f)
    cell(right,top,4.4f,2.9f)
    cell(right,top+5.0f,4.4f,5.5f)
}
