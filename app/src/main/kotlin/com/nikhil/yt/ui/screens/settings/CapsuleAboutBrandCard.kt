/* Capsule MUSIC — brand presentation, GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.core.Animatable
import com.nikhil.yt.ui.component.LocalCapsuleBackgroundMotionEnabled
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikhil.yt.BuildConfig
import com.nikhil.yt.R

/** A short material-style reveal using the actual Capsule mark.
 * No external artwork, bitmaps, perpetual loops or changes to app behavior. */
@Composable
internal fun CapsuleAboutBrandCard() {
    val reveal = remember { Animatable(0f) }
    val motion=LocalCapsuleBackgroundMotionEnabled.current
    LaunchedEffect(motion) {
        if(motion) reveal.animateTo(1f,PreviewStyle.tween(620)) else reveal.snapTo(1f)
    }
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSurface
    val material = scheme.surfaceContainerHigh
    BoxWithConstraints(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(26.dp)).background(material)) {
        val markSize=minOf(maxWidth*1.48f,maxHeight*2.25f)
        Canvas(Modifier.matchParentSize()) {
            val t = reveal.value.coerceIn(0f, 1f)
            drawRect(Brush.linearGradient(listOf(scheme.surfaceContainerHighest, material, scheme.surfaceContainerLow),
                start = Offset.Zero, end = Offset(size.width, size.height)))
            // The mark and its atmosphere share the same origin and orbit angle.
            val origin = center
            val haloRadius = maxOf(size.width,size.height)*.65f
            drawCircle(Brush.radialGradient(
                listOf(ink.copy(alpha=.065f*t), Color.Transparent),
                center=origin,radius=haloRadius),radius=haloRadius,center=origin)
            rotate(-40f,origin) {
                for(i in 0..2) {
                    val w=minOf(size.width,size.height*1.65f)*(.82f+.12f*i)
                    val h=w*.44f
                    drawOval(ink.copy(alpha=(.064f-i*.014f)*t),
                        topLeft=Offset(origin.x-w*.5f,origin.y-h*.5f),
                        size=Size(w,h),style=Stroke(.8.dp.toPx()))
                }
            }
        }
        Image(
                painter = painterResource(R.drawable.ic_capsule_monochrome),
                colorFilter = ColorFilter.tint(ink.copy(alpha = .34f)),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier.align(Alignment.Center).requiredSize(markSize).graphicsLayer {
                    val p = reveal.value
                    scaleX = .93f + .07f * p
                    scaleY = scaleX
                    alpha = .76f+.24f*p
                },
            )
        Column(Modifier.fillMaxWidth().height(230.dp).padding(horizontal = 24.dp, vertical = 24.dp),verticalArrangement=Arrangement.Bottom) {
            Text("capsule", color = ink, fontSize = 36.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-1.7).sp, lineHeight = 42.sp)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.capsule_about_version_badge, BuildConfig.VERSION_NAME.trim(),
                    stringResource(if (BuildConfig.DEBUG) R.string.capsule_about_debug else R.string.capsule_about_stable)),
                    style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerLow)
                        .padding(horizontal = 12.dp, vertical = 7.dp))
            }
        }
    }
}
