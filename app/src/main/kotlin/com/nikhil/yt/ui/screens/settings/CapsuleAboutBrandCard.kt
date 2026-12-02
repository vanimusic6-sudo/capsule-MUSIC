/* Capsule MUSIC — brand presentation, GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikhil.yt.BuildConfig
import com.nikhil.yt.R

/** The unboxed comet is part of the background composition, not an app icon tile. */
@Composable
internal fun CapsuleAboutBrandCard() {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(600)) }
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSurface
    val material = scheme.surfaceContainerHigh
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(material)) {
        val markSize = minOf(maxWidth * .78f, 260.dp)
        Canvas(Modifier.matchParentSize()) {
            drawRect(Brush.linearGradient(listOf(scheme.surfaceContainerLow, material, scheme.surfaceContainerHighest),
                start=Offset.Zero,end=Offset(size.width,size.height)))
            drawRect(Brush.radialGradient(listOf(scheme.primary.copy(alpha=.12f),Color.Transparent),
                center=Offset(size.width*.78f,size.height*.38f),radius=size.width.coerceAtLeast(1f)*.65f))
        }
        Image(painter=painterResource(R.drawable.ic_capsule_monochrome),contentDescription=null,
            colorFilter=ColorFilter.tint(ink),
            modifier=Modifier.align(Alignment.CenterEnd).offset(x=markSize*.16f,y=(-12).dp).size(markSize)
                .graphicsLayer {
                    val t=reveal.value
                    alpha=.18f+.26f*t
                    scaleX=.93f+.07f*t
                    scaleY=scaleX
                    translationX=(1f-t)*14.dp.toPx()
                })
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to material,.38f to material.copy(alpha=.91f),.66f to material.copy(alpha=.20f),1f to Color.Transparent)))
        Column(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=24.dp)) {
            Spacer(Modifier.height(38.dp))
            Text("capsule",color=ink,fontSize=36.sp,fontWeight=FontWeight.Bold,letterSpacing=(-1.7).sp,lineHeight=42.sp)
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.capsule_about_version_badge,BuildConfig.VERSION_NAME.trim(),
                stringResource(if(BuildConfig.DEBUG) R.string.capsule_about_debug else R.string.capsule_about_stable)),
                style=MaterialTheme.typography.labelMedium,color=scheme.onSurfaceVariant,
                modifier=Modifier.clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerLow)
                    .padding(horizontal=12.dp,vertical=7.dp))
        }
    }
}
