/* Capsule MUSIC — shared lyrics pills; no separate grey tiles. GPL-3.0 */
package com.nikhil.yt.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nikhil.yt.R
import com.nikhil.yt.constants.LyricsSyncOffsetKey
import com.nikhil.yt.constants.LyricsTextPositionKey
import com.nikhil.yt.ui.component.CapsuleLyricsPill
import com.nikhil.yt.ui.component.CapsuleMenuTileGap
import com.nikhil.yt.ui.screens.settings.LyricsPosition
import com.nikhil.yt.utils.rememberEnumPreference
import com.nikhil.yt.utils.rememberPreference

private const val OFFSET_STEP_MS = 100
internal const val OFFSET_LIMIT_MS = 3_000
private val LyricsTuningTileHeight = 52.dp

@Composable
internal fun LyricsTuning() {
    val (position, onPositionChange) = rememberEnumPreference(LyricsTextPositionKey, LyricsPosition.LEFT)
    val (storedOffsetMs, onOffsetChange) = rememberPreference(LyricsSyncOffsetKey, defaultValue = 0)
    val offsetMs = clampOffset(storedOffsetMs)
    val positions = listOf(LyricsPosition.LEFT, LyricsPosition.CENTER, LyricsPosition.RIGHT)
    val ink = MaterialTheme.colorScheme.onSurface
    val syncLabel = stringResource(R.string.lyrics_sync_offset)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(CapsuleMenuTileGap)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CapsuleMenuTileGap)) {
            positions.forEach { value ->
                val chosen = position == value
                CapsuleLyricsPill(
                    label = stringResource(when (value) {
                        LyricsPosition.LEFT -> R.string.left
                        LyricsPosition.CENTER -> R.string.center
                        LyricsPosition.RIGHT -> R.string.right
                    }),
                    modifier = Modifier.weight(1f).height(LyricsTuningTileHeight)
                        .semantics { selected = chosen },
                    ink = ink,
                    selected = chosen,
                    onClick = { onPositionChange(value) },
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CapsuleMenuTileGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CapsuleLyricsPill(label = "−", ink = ink, enabled = offsetMs > -OFFSET_LIMIT_MS,
                modifier = Modifier.size(LyricsTuningTileHeight).semantics { contentDescription = "$syncLabel −" },
                onClick = { onOffsetChange(clampOffset(offsetMs - OFFSET_STEP_MS)) })
            Box(
                modifier = Modifier.weight(1f).height(LyricsTuningTileHeight),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(R.string.lyrics_sync_offset_value, offsetMs / 1000f),
                    style = MaterialTheme.typography.titleSmall, color = ink,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            CapsuleLyricsPill(label = "+", ink = ink, enabled = offsetMs < OFFSET_LIMIT_MS,
                modifier = Modifier.size(LyricsTuningTileHeight).semantics { contentDescription = "$syncLabel +" },
                onClick = { onOffsetChange(clampOffset(offsetMs + OFFSET_STEP_MS)) })
            CapsuleLyricsPill(label = stringResource(R.string.reset), ink = ink,
                enabled = offsetMs != 0, modifier = Modifier.width(72.dp).height(LyricsTuningTileHeight),
                onClick = { onOffsetChange(0) })
        }
    }
}

internal fun clampOffset(offsetMs: Int): Int = offsetMs.coerceIn(-OFFSET_LIMIT_MS, OFFSET_LIMIT_MS)
