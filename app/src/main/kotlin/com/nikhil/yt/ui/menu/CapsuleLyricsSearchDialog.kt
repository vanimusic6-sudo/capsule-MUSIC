/*
 * Capsule MUSIC — compact lyrics lookup and source selection.
 * GPL-3.0. Reuses the application's existing animated modal and colour theme.
 */
package com.nikhil.yt.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.clip
import com.nikhil.yt.ui.component.capsulePressClickable
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import com.nikhil.yt.ui.component.CapsuleSoftSwitch
import com.nikhil.yt.ui.component.CapsuleLyricsPill
import com.nikhil.yt.ui.player.CapsuleLightPanelShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nikhil.yt.R
import com.nikhil.yt.constants.LyricsProviderOrder
import com.nikhil.yt.ui.component.DefaultDialog
import com.nikhil.yt.ui.motion.LocalCapsuleModalClose

internal fun lyricsSearchSourceTitle(id: String?): String = when (id) {
    null -> "Все источники"
    LyricsProviderOrder.BETTER_LYRICS_PORTATO -> "BL Portato · QQ"
    LyricsProviderOrder.BETTER_LYRICS -> "Better Lyrics"
    LyricsProviderOrder.LRCLIB -> "LRCLIB"
    LyricsProviderOrder.YOUTUBE_SYNCED -> "YouTube Sync"
    LyricsProviderOrder.KUGOU -> "KuGou"
    LyricsProviderOrder.BINIMUM -> "BiniLyrics"
    LyricsProviderOrder.YOUTUBE -> "YouTube Plain"
    else -> "Все источники"
}

internal fun lyricsSearchSourceDescription(id: String?): String = when (id) {
    null -> "Искать параллельно во всех включённых каталогах"
    LyricsProviderOrder.BETTER_LYRICS_PORTATO -> "QQ · пословная разметка"
    LyricsProviderOrder.BETTER_LYRICS -> "TTML · слова и слоги"
    LyricsProviderOrder.LRCLIB -> "Открытая база · LRC"
    LyricsProviderOrder.YOUTUBE_SYNCED -> "YouTube Music · временные метки"
    LyricsProviderOrder.KUGOU -> "Отдельная база · построчный LRC"
    LyricsProviderOrder.BINIMUM -> "Дополнительные TTML-тексты"
    LyricsProviderOrder.YOUTUBE -> "Обычный текст и субтитры"
    else -> ""
}

@Composable
internal fun CapsuleLyricsSearchDialog(
    titleField: TextFieldValue,
    onTitleChange: (TextFieldValue) -> Unit,
    artistField: TextFieldValue,
    onArtistChange: (TextFieldValue) -> Unit,
    sourceId: String?,
    onSourceChange: (String?) -> Unit,
    syncedOnly: Boolean,
    onSyncedOnlyChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSearch: () -> Unit,
    onWebSearch: () -> Unit,
) {
    var showSources by remember { mutableStateOf(false) }
    val surfaceShape = CapsuleLightPanelShape
    val fieldColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.36f)
    val ink = MaterialTheme.colorScheme.onSurface
    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.search_lyrics), style = MaterialTheme.typography.titleLarge) },
        contentScrollable = true,
        capsuleLyricsStyle = true,
        horizontalAlignment = Alignment.Start,
        buttons = {
            val close = LocalCapsuleModalClose.current
            CapsuleLyricsPill(
                label = stringResource(R.string.cancel_button), ink = ink,
                modifier = Modifier.weight(1f),
                onClick = { close(onDismiss) },
            )
            Spacer(Modifier.width(8.dp))
            CapsuleLyricsPill(
                label = stringResource(R.string.search), ink = ink,
                modifier = Modifier.weight(1f),
                enabled = titleField.text.isNotBlank() && artistField.text.isNotBlank(),
                onClick = { close(onSearch) },
            )
        },
    ) {
        OutlinedTextField(
            value = titleField,
            onValueChange = onTitleChange,
            singleLine = true,
            label = { Text(stringResource(R.string.song_title)) },
            modifier = Modifier.fillMaxWidth(),
            shape = surfaceShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = fieldColor,
                unfocusedContainerColor = fieldColor,
            ),
            trailingIcon = {
                if (titleField.text.isNotEmpty()) {
                    IconButton(onClick = { onTitleChange(TextFieldValue("")) }) {
                        Icon(painterResource(R.drawable.close), stringResource(R.string.clear))
                    }
                }
            },
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = artistField,
            onValueChange = onArtistChange,
            singleLine = true,
            label = { Text(stringResource(R.string.song_artists)) },
            modifier = Modifier.fillMaxWidth(),
            shape = surfaceShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = fieldColor,
                unfocusedContainerColor = fieldColor,
            ),
            trailingIcon = {
                if (artistField.text.isNotEmpty()) {
                    IconButton(onClick = { onArtistChange(TextFieldValue("")) }) {
                        Icon(painterResource(R.drawable.close), stringResource(R.string.clear))
                    }
                }
            },
        )
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth()
                .clip(surfaceShape)
                .background(ink.copy(alpha = 0.055f))
                .capsulePressClickable(inset = 0.dp, radius = 18.dp) { showSources = !showSources }
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (sourceId == null) stringResource(R.string.capsule_lyrics_all_sources)
                    else lyricsSearchSourceTitle(sourceId),
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.Medium,
            )
            Icon(painterResource(R.drawable.expand_more), stringResource(R.string.select_dialog),
                Modifier.size(22.dp))
        }
        if (showSources) {
            (listOf<String?>(null) + LyricsProviderOrder.supportedProviders).forEach { id ->
                val chosen = id == sourceId
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .clip(surfaceShape)
                        .background(ink.copy(alpha = if (chosen) 0.10f else 0f))
                        .selectable(selected = chosen, role = Role.RadioButton,
                            interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {
                            onSourceChange(id)
                            showSources = false
                        })
                        .padding(horizontal = 15.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (id == null) stringResource(R.string.capsule_lyrics_all_sources)
                            else lyricsSearchSourceTitle(id),
                        modifier = Modifier.weight(1f),
                        color = ink.copy(alpha = if (chosen) 1f else 0.66f),
                        fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (chosen) Text("✓", color = ink)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.capsule_lyrics_synced_only),
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            CapsuleSoftSwitch(checked = syncedOnly, onCheckedChange = onSyncedOnlyChange)
        }
        val close = LocalCapsuleModalClose.current
        CapsuleLyricsPill(label = stringResource(R.string.search_online), ink = ink,
            modifier = Modifier.fillMaxWidth(), onClick = { close(onWebSearch) })
    }
}
