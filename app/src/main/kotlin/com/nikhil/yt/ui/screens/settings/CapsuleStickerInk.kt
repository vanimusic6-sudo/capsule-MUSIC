/* Capsule MUSIC — original marker illustration primitives, GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.material3.MaterialTheme
import kotlin.math.sin

/** Deliberate, deterministic pen irregularity; no texture files or per-frame randomness. */
internal fun DrawScope.markerLine(ink:Color, x:Float,y:Float,x2:Float,y2:Float,width:Float=1.2f) {
    val dx=x2-x; val dy=y2-y
    val path=Path().apply {
        moveTo(x,y)
        quadraticBezierTo(x+dx*.43f-dy*.009f,y+dy*.43f+dx*.009f,x2,y2)
    }
    drawPath(path,ink,style=Stroke(width,cap=StrokeCap.Round))
}
internal fun DrawScope.markerFrame(ink:Color,x:Float,y:Float,w:Float,h:Float,r:Float=7f,fill:Color=Color.Transparent) {
    if(w<=0f || h<=0f)return
    val c=r.coerceAtMost(minOf(w,h)*.45f)
    val path=Path().apply {
        moveTo(x+c,y+.6f)
        cubicTo(x+w*.35f,y-.25f,x+w*.68f,y+.5f,x+w-c,y)
        quadraticBezierTo(x+w,y+.2f,x+w,y+c)
        lineTo(x+w-.5f,y+h-c)
        quadraticBezierTo(x+w-.6f,y+h,x+w-c,y+h-.2f)
        lineTo(x+c,y+h)
        quadraticBezierTo(x,y+h-.3f,x+.25f,y+h-c)
        lineTo(x,y+c)
        quadraticBezierTo(x+.2f,y,x+c,y+.6f)
        close()
    }
    if(fill!=Color.Transparent)drawPath(path,fill)
    drawPath(path,ink,style=Stroke(1.25f,cap=StrokeCap.Round))
}
internal fun DrawScope.markerHatch(ink:Color,x:Float,y:Float,w:Float,h:Float,r:Float=3f, strength:Float=1f) {
    if(w<=0f||h<=0f)return
    val mask=Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(
        androidx.compose.ui.geometry.Rect(x,y,x+w,y+h),CornerRadius(r))) }
    clipPath(mask) {
        drawRoundRect(ink.copy(alpha=ink.alpha*.07f*strength),Offset(x,y),Size(w,h),CornerRadius(r))
        val count=((w+h*.55f)/3.5f).toInt().coerceIn(1,160)
        for(i in 0..count) {
            val base=x+i*3.5f-h*.5f
            val jitter=sin(i*2.13f)*.85f
            markerLine(ink.copy(alpha=ink.alpha*(.23f+.12f*sin(i*1.9f))*strength),
                base,y+h+1f,base+h*.50f+jitter,y-1f,1.7f+(i%3)*.23f)
        }
    }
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
    drawPath(path,ink,style=Stroke(1.2f,cap=StrokeCap.Round))
}
internal fun DrawScope.markerPlay(ink:Color,x:Float,y:Float,s:Float) {
    val path=Path().apply{moveTo(x,y);lineTo(x+s*.83f,y+s*.50f);lineTo(x,y+s);close()}
    drawPath(path,ink,style=Stroke(1.3f,cap=StrokeCap.Round))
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
    val ink=scheme.onSurface.copy(alpha=.82f)
    val paper=scheme.surfaceContainerHighest
    val accent=scheme.primary.copy(alpha=.76f)
    Canvas(modifier) {
        val scale=minOf(size.width/width,size.height/height)
        if(scale<=0f)return@Canvas
        withTransform({
            translate((size.width-width*scale)*.5f,(size.height-height*scale)*.5f)
            scale(scale,scale,Offset.Zero)
        }) { draw(ink,paper,accent) }
    }
}
