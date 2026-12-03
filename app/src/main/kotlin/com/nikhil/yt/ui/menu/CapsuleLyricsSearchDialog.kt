/*
 * Capsule MUSIC — compact lyrics lookup and source selection.
 * GPL-3.0. Reuses the application's existing animated modal and colour theme.
 */
package com.nikhil.yt.ui.menu

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import com.nikhil.yt.ui.component.CapsuleSoftSwitch
import com.nikhil.yt.ui.component.capsulePressClickable
import androidx.compose.material3.ButtonDefaults
import com.nikhil.yt.ui.player.CapsuleLightPanelShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    val ink = MaterialTheme.colorScheme.onSurface
    val fieldColor = ink.copy(alpha = 0.045f)
    if (showSources) {
        CapsuleLyricsSourcePicker(
            selected = sourceId,
            onSelected = {
                onSourceChange(it)
                showSources = false
            },
            onDismiss = { showSources = false },
        )
    }
    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.search_lyrics), style = MaterialTheme.typography.titleLarge) },
        lyricsSearchSurface = true,
        contentScrollable = true,
        horizontalAlignment = Alignment.Start,
        buttons = {
            val close = LocalCapsuleModalClose.current
            TextButton(onClick = { close(onDismiss) }) { Text(stringResource(R.string.cancel_button), color = ink) }
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = titleField.text.isNotBlank() && artistField.text.isNotBlank(),
                shape = surfaceShape,
                colors = ButtonDefaults.buttonColors(containerColor = ink.copy(alpha = 0.12f), contentColor = ink,
                    disabledContainerColor = ink.copy(alpha = 0.04f), disabledContentColor = ink.copy(alpha = 0.38f)),
                onClick = { close(onSearch) },
            ) { Text(stringResource(R.string.search)) }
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
                focusedBorderColor = ink.copy(alpha = 0.32f),
                unfocusedBorderColor = ink.copy(alpha = 0.12f),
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
                focusedBorderColor = ink.copy(alpha = 0.32f),
                unfocusedBorderColor = ink.copy(alpha = 0.12f),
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
                .background(fieldColor)
                .border(1.dp, ink.copy(alpha = 0.12f), surfaceShape)
                .capsulePressClickable(inset = 0.dp, radius = 18.dp) { showSources = true }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (sourceId == null) stringResource(R.string.capsule_lyrics_all_sources)
                else lyricsSearchSourceTitle(sourceId), Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Icon(painterResource(R.drawable.expand_more), stringResource(R.string.select_dialog), Modifier.size(22.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.capsule_lyrics_synced_only), Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium)
            CapsuleSoftSwitch(checked = syncedOnly, onCheckedChange = onSyncedOnlyChange)
        }
        val close = LocalCapsuleModalClose.current
        TextButton(onClick = { close(onWebSearch) }) {
            Text(stringResource(R.string.search_online), color = ink, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun CapsuleLyricsSourcePicker(
    selected: String?,
    onSelected: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.select_dialog), style = MaterialTheme.typography.titleLarge) },
        horizontalAlignment = Alignment.Start,
        contentScrollable = true,
        lyricsSearchSurface = true,
        buttons = {
            val close = LocalCapsuleModalClose.current
            TextButton(onClick = { close(onDismiss) }) { Text(stringResource(R.string.cancel_button), color = ink) }
        },
    ) {
        val close = LocalCapsuleModalClose.current
        (listOf<String?>(null) + LyricsProviderOrder.supportedProviders).forEach { id ->
            val chosen = id == selected
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clip(CapsuleLightPanelShape)
                    .background(ink.copy(alpha = if (chosen) 0.09f else 0f))
                    .selectable(selected = chosen, role = Role.RadioButton,
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                        onClick = { close { onSelected(id) } })
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (id == null) stringResource(R.string.capsule_lyrics_all_sources) else lyricsSearchSourceTitle(id),
                    Modifier.weight(1f), fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (chosen) Icon(painterResource(R.drawable.check), null, Modifier.size(18.dp), tint = ink)
            }
        }
    }
}
