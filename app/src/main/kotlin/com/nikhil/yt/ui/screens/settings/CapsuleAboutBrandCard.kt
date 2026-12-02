/* Capsule MUSIC — brand presentation, GPL-3.0. */
package com.nikhil.yt.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val context = LocalContext.current
    val launcherIcon = remember(context) {
        context.packageManager.getApplicationIcon(context.applicationInfo)
            .toBitmap(width = 192, height = 192).asImageBitmap()
    }
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        reveal.animateTo(1f, spring(dampingRatio = 0.88f, stiffness = 105f, visibilityThreshold = 0.001f))
    }
    val scheme = MaterialTheme.colorScheme
    val ink = scheme.onSurface
    val material = scheme.surfaceContainerHigh
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(material)) {
        Canvas(Modifier.matchParentSize()) {
            val t = reveal.value.coerceIn(0f, 1f)
            drawRect(Brush.linearGradient(listOf(scheme.surfaceContainerHighest, material, scheme.surfaceContainerLow),
                start = Offset.Zero, end = Offset(size.width, size.height)))
            val extent = size.width * .58f
            val x = size.width * .78f
            val y = size.height * .34f
            for (i in 0..2) {
                val w = extent + i * 19.dp.toPx()
                val h = w * .49f
                drawRoundRect(ink.copy(alpha = (.065f-i*.013f)*t),
                    topLeft = Offset(x-w*.5f + (1f-t)*20.dp.toPx(), y-h*.5f),
                    size = Size(w,h), cornerRadius = CornerRadius(h*.5f),
                    style = Stroke(width = 1.dp.toPx()))
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp)) {
            Image(
                bitmap = launcherIcon,
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier.size(76.dp).graphicsLayer {
                    val p = reveal.value
                    scaleX = .88f + .12f * p
                    scaleY = scaleX
                },
            )
            Spacer(Modifier.height(18.dp))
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
