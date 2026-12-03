/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



package com.nikhil.yt.ui.menu
import com.nikhil.yt.ui.component.CapsuleLyricsPill
import com.nikhil.yt.ui.player.CapsuleLightPanelShape
import com.nikhil.yt.ui.motion.LocalCapsuleModalClose
import com.nikhil.yt.ui.component.capsulePressClickable
import androidx.compose.ui.text.font.FontWeight
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import com.nikhil.yt.ui.component.VeluneLoader
import android.app.SearchManager
import android.content.Intent
import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalConfiguration
import com.nikhil.yt.utils.reportRecoverableException
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.nikhil.yt.LocalDatabase
import com.nikhil.yt.R
import com.nikhil.yt.db.entities.LyricsEntity
import com.nikhil.yt.lyrics.LyricsUtils.isTtml
import com.nikhil.yt.lyrics.LyricsUtils.parseLyrics
import com.nikhil.yt.lyrics.LyricsUtils.parseTtml
import com.nikhil.yt.models.MediaMetadata
import com.nikhil.yt.ui.component.DefaultDialog
import com.nikhil.yt.ui.component.ListDialog
import com.nikhil.yt.ui.component.NewAction
import com.nikhil.yt.ui.component.NewActionGrid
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
    val resources = LocalResources.current
    val database = LocalDatabase.current

    var showEditDialog by rememberSaveable {
        mutableStateOf(false)
    }


    if (showEditDialog) {
        val editMetadata = remember { mediaMetadataProvider() }
        var draft by rememberSaveable(editMetadata.id, stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue(lyricsProvider()?.takeIf { it.id == editMetadata.id }?.lyrics.orEmpty()))
        }
        val ink = MaterialTheme.colorScheme.onSurface
        DefaultDialog(
            onDismiss = { showEditDialog = false },
            title = { Text(stringResource(R.string.edit_lyrics), style = MaterialTheme.typography.titleLarge) },
            capsuleLyricsStyle = true,
            horizontalAlignment = Alignment.Start,
            contentScrollable = true,
            buttons = {
                val close = LocalCapsuleModalClose.current
                CapsuleLyricsPill(
                    label = stringResource(R.string.cancel_button), ink = ink,
                    modifier = Modifier.weight(1f),
                    onClick = { close { showEditDialog = false } },
                )
                Spacer(Modifier.width(8.dp))
                CapsuleLyricsPill(
                    label = stringResource(android.R.string.ok), ink = ink,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val text = draft.text
                        close {
                            showEditDialog = false
                            viewModel.updateLyrics(editMetadata, text)
                        }
                    },
                )
            },
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                shape = CapsuleLightPanelShape,
                minLines = 4,
                maxLines = 10,
            )
        }
    }

    var showSearchDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var showSearchResultDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // Capture the requested song once. A result must not be written to the next song.
    var searchMediaMetadata by remember { mutableStateOf(mediaMetadataProvider()) }
    val (titleField, onTitleFieldChange) =
        rememberSaveable(showSearchDialog, searchMediaMetadata.id, stateSaver = TextFieldValue.Saver) {
            mutableStateOf(
                TextFieldValue(
                    text = searchMediaMetadata.title,
                ),
            )
        }
    val (artistField, onArtistFieldChange) =
        rememberSaveable(showSearchDialog, searchMediaMetadata.id, stateSaver = TextFieldValue.Saver) {
            mutableStateOf(
                TextFieldValue(
                    text = searchMediaMetadata.artists.joinToString { it.name },
                ),
            )
        }

    val isNetworkAvailable by viewModel.isNetworkAvailable.collectAsState()
    var searchSourceId by rememberSaveable { mutableStateOf<String?>(null) }
    var synchronizedOnly by rememberSaveable { mutableStateOf(false) }

    if (showSearchDialog) {
        CapsuleLyricsSearchDialog(
            titleField = titleField,
            onTitleChange = onTitleFieldChange,
            artistField = artistField,
            onArtistChange = onArtistFieldChange,
            sourceId = searchSourceId,
            onSourceChange = { searchSourceId = it },
            syncedOnly = synchronizedOnly,
            onSyncedOnlyChange = { synchronizedOnly = it },
            onDismiss = { showSearchDialog = false },
            onSearch = {
                // Dismiss search BEFORE displaying the results; avoid stacked
                // full-window scrims and stale keyboard/focus owners.
                showSearchDialog = false
                viewModel.search(
                    searchMediaMetadata.id,
                    titleField.text.trim(),
                    artistField.text.trim(),
                    searchMediaMetadata.duration,
                    providerId = searchSourceId,
                    synchronizedOnly = synchronizedOnly,
                )
                showSearchResultDialog = true
                if (!isNetworkAvailable) {
                    Toast.makeText(context, resources.getString(R.string.error_no_internet), Toast.LENGTH_SHORT).show()
                }
            },
            onWebSearch = {
                showSearchDialog = false
                onDismiss()
                try {
                    context.startActivity(
                        Intent(Intent.ACTION_WEB_SEARCH).apply {
                            putExtra(
                                SearchManager.QUERY,
                                "${artistField.text} ${titleField.text} lyrics"
                            )
                        },
                    )
                } catch (error: Exception) {
                    reportRecoverableException("LyricsMenu", "open web lyrics search", error)
                }
            },
        )
    }

    if (showSearchResultDialog) {
        val results by viewModel.results.collectAsState()
        val isLoading by viewModel.isLoading.collectAsState()

        var expandedItemIndex by rememberSaveable {
            mutableStateOf(-1)
        }

        ListDialog(
            capsuleLyricsStyle = true,
            onDismiss = {
                showSearchResultDialog = false
                viewModel.cancelSearch()
            },
        ) {
            itemsIndexed(results) { index, result ->
                val close = LocalCapsuleModalClose.current
                Row(
                    modifier =
                    Modifier
                        .fillMaxWidth()
                        .capsulePressClickable {
                            val requestedSong = searchMediaMetadata
                            val selectedLyrics = result.lyrics
                            close {
                                showSearchResultDialog = false
                                viewModel.cancelSearch()
                                viewModel.updateLyrics(requestedSong, selectedLyrics)
                            }
                        }
                        .padding(12.dp)
                        .animateContentSize(),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                    ) {
                        val displayLyrics = remember(result.lyrics) {
                            val raw = result.lyrics.trim()
                            when {
                                isTtml(raw) -> parseTtml(raw).joinToString("\n") { it.text }.trim()
                                raw.startsWith("[") -> parseLyrics(raw).joinToString("\n") { it.text }.trim()
                                else -> raw
                            }
                        }

                        Text(
                            text = displayLyrics,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (index == expandedItemIndex) 12 else 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = result.providerName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                maxLines = 1,
                            )
                            if (result.lyrics.startsWith("[") || isTtml(result.lyrics)) {
                                Icon(
                                    painter = painterResource(R.drawable.capsule_soft_sync),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier =
                                    Modifier
                                        .padding(start = 4.dp)
                                        .size(18.dp),
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            expandedItemIndex = if (expandedItemIndex == index) -1 else index
                        },
                    ) {
                        Icon(
                            painter = painterResource(if (index == expandedItemIndex) R.drawable.expand_less else R.drawable.expand_more),
                            contentDescription = null,
                        )
                    }
                }
            }

            if (isLoading) {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        VeluneLoader()
                    }
                }
            }

            if (!isLoading && results.isEmpty()) {
                item {
                    Text(
                        text = resources.getString(R.string.lyrics_not_found),
                        textAlign = TextAlign.Center,
                        modifier =
                        Modifier
                            .fillMaxWidth(),
                    )
                }
            }
        }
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
                            showSearchDialog = true
                        }
                    )
                ),
                modifier = Modifier.padding(vertical = 4.dp),
                columns = 3,
                compact = true,
            )
        Spacer(modifier = Modifier.height(8.dp))
        LyricsTuning()
        Spacer(modifier = Modifier.height(8.dp))
    }
}
