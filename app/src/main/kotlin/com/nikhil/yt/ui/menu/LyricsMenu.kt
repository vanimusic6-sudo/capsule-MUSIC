/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



package com.nikhil.yt.ui.menu

import androidx.compose.runtime.DisposableEffect
import android.app.SearchManager
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import com.nikhil.yt.utils.reportRecoverableException
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.nikhil.yt.R
import com.nikhil.yt.LocalPlayerConnection
import com.nikhil.yt.playback.KaraokeVersionMatcher
import androidx.compose.ui.platform.LocalUriHandler
import com.nikhil.yt.ui.component.CapsuleMenuTileShape
import com.nikhil.yt.ui.component.CapsuleMenuBlack
import com.nikhil.yt.db.entities.LyricsEntity
import com.nikhil.yt.models.MediaMetadata
import com.nikhil.yt.ui.component.NewAction
import com.nikhil.yt.ui.component.NewActionGrid
import com.nikhil.yt.ui.component.TextFieldDialog
import com.nikhil.yt.viewmodels.LyricsMenuViewModel


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsMenu(
    lyricsProvider: () -> LyricsEntity?,
    mediaMetadataProvider: () -> MediaMetadata,
    onDismiss: () -> Unit,
    viewModel: LyricsMenuViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val service = LocalPlayerConnection.current?.service
    val karaokeState = service?.karaokeVersionState?.collectAsState()?.value
    val karaokeEnabled = karaokeState?.active == true || karaokeState?.loading == true
    val uriHandler = LocalUriHandler.current

    var showEditDialog by rememberSaveable {
        mutableStateOf(false)
    }


    if (showEditDialog) {
        TextFieldDialog(
            onDismiss = { showEditDialog = false },
            icon = { Icon(painter = painterResource(R.drawable.capsule_soft_edit), contentDescription = null) },
            title = { Text(text = mediaMetadataProvider().title) },
            initialTextFieldValue = TextFieldValue(lyricsProvider()?.lyrics.orEmpty()),
            singleLine = false,
            onDone = {
                viewModel.updateLyrics(mediaMetadataProvider(), it)
            },
        )
    }

    var showSearchDialog by rememberSaveable {
        mutableStateOf(false)
    }
    // Search result ownership belongs to the live ViewModel, not a restored flag.
    var showSearchResultDialog by remember {
        mutableStateOf(false)
    }

    var searchMediaMetadata by rememberSaveable { mutableStateOf(mediaMetadataProvider()) }
    val (titleField, onTitleFieldChange) =
        rememberSaveable(showSearchDialog, stateSaver = TextFieldValue.Saver) {
            mutableStateOf(
                TextFieldValue(
                    text = searchMediaMetadata.title,
                ),
            )
        }
    val (artistField, onArtistFieldChange) =
        rememberSaveable(showSearchDialog, stateSaver = TextFieldValue.Saver) {
            mutableStateOf(
                TextFieldValue(
                    text = searchMediaMetadata.artists.joinToString { it.name },
                ),
            )
        }

    val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsState()
    var searchSourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var synchronizedOnly by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(showSearchDialog, viewModel) {
        onDispose { if (showSearchDialog) viewModel.cancelSearch() }
    }
    if (showSearchDialog) {
        val results by viewModel.results.collectAsState()
        val isLoading by viewModel.isLoading.collectAsState()
        val searchFailed by viewModel.searchFailed.collectAsState()
        CapsuleLyricsSearchDialog(
            titleField = titleField,
            onTitleChange = onTitleFieldChange,
            artistField = artistField,
            onArtistChange = onArtistFieldChange,
            sourceId = searchSourceId,
            onSourceChange = { searchSourceId = it },
            syncedOnly = synchronizedOnly,
            onSyncedOnlyChange = { synchronizedOnly = it },
            showingResults = showSearchResultDialog,
            results = results,
            isLoading = isLoading,
            isNetworkAvailable = isNetworkAvailable,
            searchFailed = searchFailed,
            onReturnToForm = {
                viewModel.cancelSearch()
                showSearchResultDialog = false
            },
            onDismiss = {
                viewModel.cancelSearch()
                showSearchResultDialog = false
                showSearchDialog = false
            },
            onSearch = {
                if (titleField.text.isNotBlank() && artistField.text.isNotBlank()) {
                    viewModel.search(
                        searchMediaMetadata.id, titleField.text.trim(), artistField.text.trim(),
                        searchMediaMetadata.duration, providerId = searchSourceId,
                        synchronizedOnly = synchronizedOnly,
                        album = searchMediaMetadata.album?.title?.takeIf {
                            titleField.text.trim() == searchMediaMetadata.title.trim() &&
                                artistField.text.trim() == searchMediaMetadata.artists.joinToString { it.name }.trim()
                        },
                    )
                    showSearchResultDialog = true
                }
            },
            onApply = { result ->
                viewModel.cancelSearch()
                viewModel.updateLyrics(searchMediaMetadata, result.lyrics)
                showSearchResultDialog = false
                showSearchDialog = false
            },
            onWebSearch = {
                viewModel.cancelSearch()
                showSearchResultDialog = false
                showSearchDialog = false
                onDismiss()
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_WEB_SEARCH).apply {
                            putExtra(SearchManager.QUERY, "${artistField.text} ${titleField.text} lyrics")
                        },
                    )
                } catch (error: Exception) {
                    reportRecoverableException("LyricsMenu", "open web lyrics search", error)
                }
            },
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Fixed-size More menu: there is no second full-screen expansion anchor.
    // On small phones, only the CONTENT scrolls inside this compact space.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.52f).dp)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()),
    ) {
            // Enhanced Action Grid using NewMenuComponents
            NewActionGrid(
                actions = listOf(
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.capsule_soft_edit),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.edit),
                        onClick = { showEditDialog = true }
                    ),
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.cached),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.refresh),
                        onClick = {
                            viewModel.refetchLyrics(mediaMetadataProvider(), lyricsProvider())
                        }
                    ),
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.search),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.search),
                        onClick = {
                            searchMediaMetadata = mediaMetadataProvider()
                            showSearchResultDialog = false
                            showSearchDialog = true
                        }
                    )
                ),
                modifier = Modifier.padding(vertical = 4.dp),
                columns = 3,
                compact = false,
            )
        Spacer(modifier = Modifier.height(8.dp))
        Surface(
            shape = CapsuleMenuTileShape,
            color = CapsuleMenuBlack,
            modifier = Modifier.fillMaxWidth().toggleable(
                value = karaokeEnabled, role = Role.Switch, enabled = service != null,
                onValueChange = { service?.setKaraokeVersionEnabled(it) },
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(R.string.karaoke), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(when {
                        karaokeState?.loading == true -> R.string.capsule_karaoke_searching
                        karaokeState?.unavailable == true -> R.string.capsule_karaoke_unavailable
                        else -> R.string.capsule_karaoke_desc
                    }),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = karaokeEnabled, onCheckedChange = null)
            }
        }
        karaokeState?.version?.let { version ->
            val creator = KaraokeVersionMatcher.creator(version)
            val url = KaraokeVersionMatcher.creatorUrl(version)
            if (creator != null && url != null) {
                TextButton(onClick = {
                    try { uriHandler.openUri(url) }
                    catch (error: Exception) { reportRecoverableException("LyricsMenu", "open karaoke creator", error) }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.capsule_karaoke_creator, creator.name))
                }
                Text(stringResource(R.string.capsule_karaoke_timing), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LyricsTuning()
        Spacer(modifier = Modifier.height(8.dp))
    }
}
