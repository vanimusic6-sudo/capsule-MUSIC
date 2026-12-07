package com.nikhil.yt.ui.screens.search
import com.nikhil.yt.ui.utils.rememberCapsuleFlingBehavior

import com.nikhil.yt.ui.component.capsulePressClickable
import com.nikhil.yt.ui.component.capsulePressCombinedClickable
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.nikhil.yt.LocalPlayerAwareWindowInsets
import com.nikhil.yt.LocalPlayerConnection
import com.nikhil.yt.R
import com.nikhil.yt.constants.AppBarHeight
import com.nikhil.yt.constants.ExperimentalSourcesEnabledKey
import com.nikhil.yt.constants.SearchFilterHeight
import com.nikhil.yt.discovery.ExperimentalArtistRoute
import com.nikhil.yt.discovery.ExperimentalCatalog
import com.nikhil.yt.discovery.ExperimentalTrackQueue
import com.nikhil.yt.extensions.togglePlayPause
import com.nikhil.yt.innertube.YouTube.SearchFilter.Companion.FILTER_ALBUM
import com.nikhil.yt.innertube.YouTube.SearchFilter.Companion.FILTER_ARTIST
import com.nikhil.yt.innertube.YouTube.SearchFilter.Companion.FILTER_COMMUNITY_PLAYLIST
import com.nikhil.yt.innertube.YouTube.SearchFilter.Companion.FILTER_FEATURED_PLAYLIST
import com.nikhil.yt.innertube.YouTube.SearchFilter.Companion.FILTER_SONG
import com.nikhil.yt.innertube.YouTube.SearchFilter.Companion.FILTER_VIDEO
import com.nikhil.yt.innertube.YouTube.SearchFilter.Companion.FILTER_EPISODE
import com.nikhil.yt.viewmodels.SearchSectionKind
import com.nikhil.yt.viewmodels.searchSectionKind
import com.nikhil.yt.viewmodels.buildSearchCollection
import com.nikhil.yt.innertube.models.*
import com.nikhil.yt.models.toMediaMetadata
import com.nikhil.yt.playback.queues.YouTubeQueue
import com.nikhil.yt.ui.component.*
import com.nikhil.yt.ui.component.shimmer.ListItemPlaceHolder
import com.nikhil.yt.ui.component.shimmer.ShimmerHost
import com.nikhil.yt.ui.menu.*
import com.nikhil.yt.utils.rememberPreference
import com.nikhil.yt.viewmodels.OnlineSearchViewModel
import kotlinx.coroutines.launch

private enum class SearchChip {
    ALL, SONGS, VIDEOS, ALBUMS, ARTISTS, COMMUNITY_PLAYLISTS, FEATURED_PLAYLISTS, EPISODES,
    OPENVERSE, ARCHIVE, CCMIXTER, RADIO,
}

private enum class RareFilter { ALL, SHORT, LONG, ELECTRONIC, AMBIENT }

private fun filterRare(
    tracks: List<ExperimentalCatalog.Track>,
    filter: RareFilter,
): List<ExperimentalCatalog.Track> = tracks.filter { track ->
    when (filter) {
        RareFilter.ALL -> true
        RareFilter.SHORT -> track.durationSeconds in 1..240
        RareFilter.LONG -> track.durationSeconds > 240
        RareFilter.ELECTRONIC ->
            listOf("electronic", "techno", "house", "edm", "electro", "synth").any {
                track.genre?.contains(it, ignoreCase = true) == true
            }
        RareFilter.AMBIENT ->
            listOf("ambient", "chill", "downtempo").any {
                track.genre?.contains(it, ignoreCase = true) == true
            }
    }
}

@Composable
private fun RareTrackRow(
    track: ExperimentalCatalog.Track,
    active: Boolean,
    onClick: () -> Unit,
    onArtistClick: () -> Unit,
    onMenuClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().capsulePressClickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CapsuleFadeAsyncImage(
            model = track.artwork,
            modifier = Modifier.size(60.dp).clip(RoundedCornerShape(11.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                modifier = Modifier.clickable(onClick = onArtistClick),
                text = track.artist + " · " + track.source.title +
                    (track.catalogProvider?.let { " · $it" } ?: "") +
                    if (track.playable) "" else " · ↗",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onMenuClick) {
            Icon(painterResource(R.drawable.more_vert), contentDescription = "More")
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OnlineSearchResult(
    navController: NavController,
    viewModel: OnlineSearchViewModel = hiltViewModel(),
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val (experimentalEnabled, _) = rememberPreference(ExperimentalSourcesEnabledKey, false)
    var rareSource by remember { mutableStateOf<ExperimentalCatalog.Source?>(null) }
    var rareFilter by remember { mutableStateOf(RareFilter.ALL) }

    LaunchedEffect(experimentalEnabled) {
        if (!experimentalEnabled) {
            rareSource = null
            viewModel.disableExperimentalSearch()
        }
    }
    LaunchedEffect(rareSource, experimentalEnabled) {
        if (experimentalEnabled) {
            rareSource?.let(viewModel::ensureExperimentalSearch)
        }
    }

    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val filteredPage by remember(filter) {
        derivedStateOf { filter?.value?.let { viewModel.viewStateMap[it] } }
    }
    val searchSummary = viewModel.summaryPage
    val episodePage = viewModel.viewStateMap[FILTER_EPISODE.value]
    val playlists = viewModel.collectionPlaylists
    val podcastVideos = viewModel.podcastVideos
    val collection = remember(searchSummary, episodePage, viewModel.podcastIntent, podcastVideos) {
        searchSummary?.let { buildSearchCollection(it, viewModel.podcastIntent, episodePage?.items.orEmpty(), podcastVideos) }
    }
    var collectionOpen by remember(viewModel.query) { mutableStateOf(false) }
    var mixOpen by remember(viewModel.query) { mutableStateOf(false) }
    BackHandler(enabled = collectionOpen || mixOpen) {
        if (mixOpen) viewModel.closeSearchMix()
        if (collectionOpen) viewModel.closePodcastCollection()
        mixOpen = false
        collectionOpen = false
        coroutineScope.launch { listState.scrollToItem(0) }
    }
    val collectionTitle = stringResource(R.string.capsule_search_podcasts)
    LaunchedEffect(listState, collectionOpen, viewModel.podcastExtraPending, viewModel.podcastExtraBusy, viewModel.podcastExtraFailed, episodePage?.continuation) {
        if (collectionOpen && viewModel.podcastExtraPending && !viewModel.podcastExtraBusy && !viewModel.podcastExtraFailed && episodePage?.continuation == null) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.any { it.key == "podcast-video-loading" } }
                .collect { if (it) viewModel.loadMorePodcastVideos() }
        }
    }
    val rareStatus = rareSource?.let { viewModel.experimentalResults[it] }
    val rareTracks = (rareStatus as? OnlineSearchViewModel.ExperimentalSearchState.Ready)
        ?.tracks.orEmpty()
    val visibleRareTracks = remember(rareTracks, rareFilter) { filterRare(rareTracks, rareFilter) }

    val pagingFilter = if (collectionOpen) FILTER_EPISODE else filter
    val pagingCursor = if (collectionOpen) episodePage?.continuation else filteredPage?.continuation
    val pagingFailed = pagingFilter?.value != null && viewModel.paginationFailedFor == pagingFilter.value
    LaunchedEffect(listState, rareSource, pagingFilter, pagingCursor, collectionOpen, mixOpen, viewModel.paginationBusy, pagingFailed) {
        if (!mixOpen && rareSource == null && pagingFilter != null && pagingCursor != null && !viewModel.paginationBusy && !pagingFailed) {
            snapshotFlow {
                listState.layoutInfo.visibleItemsInfo.any { it.key == "collection-loading" || it.key == "loading" }
            }.collect { visible -> if (visible) viewModel.loadMore(pagingFilter) }
        }
    }

    LaunchedEffect(listState, mixOpen, viewModel.mixCursor, viewModel.mixLoading, viewModel.mixFailed) {
        if (mixOpen && viewModel.mixCursor != null && !viewModel.mixLoading && !viewModel.mixFailed) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.any { it.key == "mix-loading" } }
                .collect { if (it) viewModel.loadMoreMix() }
        }
    }

    val youtubeItemContent: @Composable LazyItemScope.(YTItem) -> Unit = { item ->
        val openMenu = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            menuState.show {
                when (item) {
                    is SongItem -> YouTubeSongMenu(
                        song = item, navController = navController, onDismiss = menuState::dismiss)
                    is AlbumItem -> YouTubeAlbumMenu(
                        albumItem = item, navController = navController, onDismiss = menuState::dismiss)
                    is ArtistItem -> YouTubeArtistMenu(
                        artist = item, onDismiss = menuState::dismiss)
                    is PlaylistItem -> YouTubePlaylistMenu(
                        playlist = item, coroutineScope = coroutineScope, onDismiss = menuState::dismiss)
                }
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(
            com.nikhil.yt.ui.component.LocalSongListVisuals provides
                com.nikhil.yt.ui.component.SongListVisuals(
                    rowHeight = 78.dp, thumbnailSize = 60.dp, thumbnailCornerRadius = 11.dp,
                ),
        ) {
        // Credits are resolved by the Innertube parser BEFORE the summary
        // appears. Per-row Room Flow subscriptions used to trigger a late
        // second-artist jump and incurred one observer per visible result.
        YouTubeListItem(
            item = item,
            isActive = when(item) {
                is SongItem -> mediaMetadata?.id == item.id
                is AlbumItem -> mediaMetadata?.album?.id == item.id
                else -> false
            },
            isPlaying = isPlaying,
            showSourceIcon = false,
            trailingContent = {
                IconButton(onClick = openMenu) {
                    Icon(painterResource(R.drawable.more_vert), contentDescription = null)
                }
            },
            modifier = Modifier.capsulePressCombinedClickable(
                onLongClick = openMenu,
                onClick = {
                    when(item) {
                        is SongItem -> if (mediaMetadata?.id == item.id) {
                            playerConnection.player.togglePlayPause()
                        } else {
                            playerConnection.playQueue(
                                (if (mixOpen) viewModel.queueForMixSong(item) else null)
                                    ?: YouTubeQueue(WatchEndpoint(videoId = item.id), item.toMediaMetadata())
                            )
                        }
                        is AlbumItem -> navController.navigate("album/${item.id}")
                        is ArtistItem -> navController.navigate("artist/${item.id}")
                        is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                    }
                },
            ).animateItem(),
        )
        }
    }

    LazyColumn(
            flingBehavior = rememberCapsuleFlingBehavior(),
            overscrollEffect = null,
        state = listState,
        contentPadding = LocalPlayerAwareWindowInsets.current
            .add(WindowInsets(top = AppBarHeight + (if (collectionOpen || mixOpen) 0.dp else SearchFilterHeight) + 8.dp))
            .asPaddingValues(),
    ) {
        if (mixOpen && filter == null && rareSource == null) {
            item(key = "mix-heading") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            mixOpen = false
                            viewModel.closeSearchMix()
                            coroutineScope.launch { listState.scrollToItem(0) }
                        }) {
                            Icon(painterResource(R.drawable.arrow_back), contentDescription = stringResource(R.string.capsule_search_back))
                        }
                        Text(stringResource(R.string.radio), style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        CollectionArtwork(viewModel.mixSongs.firstOrNull()?.thumbnail ?: viewModel.mixSeeds.firstOrNull()?.thumbnail,
                            Modifier.size(104.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(viewModel.query, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                                maxLines = 3, overflow = TextOverflow.Ellipsis)
                            val first = viewModel.mixSongs.firstOrNull()
                            if (first != null) FilledTonalButton(onClick = {
                                viewModel.queueForMixSong(first)?.let { playerConnection.playQueue(it) }
                            }) { Text(stringResource(R.string.start_mix)) }
                        }
                    }
                }
            }
            items(viewModel.mixSongs, key = { "mix_${it.id}" }, itemContent = youtubeItemContent)
            if (viewModel.mixLoading || viewModel.mixCursor != null || viewModel.mixFailed) {
                item(key = "mix-loading") {
                    SearchPageFooter(viewModel.mixFailed, onRetry = viewModel::retryMix)
                }
            } else if (viewModel.mixSongs.isEmpty()) {
                item(key = "mix-empty") {
                    EmptyPlaceholder(icon = R.drawable.search, text = stringResource(R.string.no_results_found))
                }
            }
        } else if (collectionOpen && filter == null && rareSource == null) {
            item(key = "collection-heading") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { collectionOpen = false; viewModel.closePodcastCollection(); coroutineScope.launch { listState.scrollToItem(0) } }) {
                            Icon(painterResource(R.drawable.arrow_back), contentDescription = stringResource(R.string.capsule_search_back))
                        }
                        Text(collectionTitle, style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        val cover = collection.orEmpty().firstOrNull { !it.thumbnail.isNullOrBlank() }?.thumbnail
                        if (cover != null) AsyncImage(model = cover, contentDescription = null,
                            modifier = Modifier.size(104.dp).clip(RoundedCornerShape(18.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(viewModel.podcastIntent?.subject?.ifBlank { viewModel.query } ?: viewModel.query,
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                                maxLines = 3, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(R.string.capsule_search_episodes), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            items(collection.orEmpty(), key = { "collection_${it.id}" }, itemContent = youtubeItemContent)
            if (viewModel.podcastIntent != null && episodePage?.continuation != null) {
                item(key = "collection-loading") {
                    SearchPageFooter(pagingFailed, onRetry = { viewModel.loadMore(FILTER_EPISODE) })
                }
            }
            if (viewModel.podcastExtraBusy || viewModel.podcastExtraFailed || (viewModel.podcastExtraPending && episodePage?.continuation == null)) {
                item(key = "podcast-video-loading") {
                    SearchPageFooter(viewModel.podcastExtraFailed, onRetry = viewModel::loadMorePodcastVideos)
                }
            } else if (collection.isNullOrEmpty() && episodePage?.continuation == null) {
                item(key = "podcast-empty") {
                    EmptyPlaceholder(icon = R.drawable.search, text = stringResource(R.string.no_results_found))
                }
            }
        } else if (rareSource != null) {
            item(key = "experimental-heading") {
                Text(
                    text = rareSource!!.title + " · " + stringResource(R.string.capsule_discovery_experimental),
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            item(key = "experimental-filters") {
                Row(
                    Modifier.horizontalScroll(rememberScrollState(),
            flingBehavior = rememberCapsuleFlingBehavior(),
            overscrollEffect = null)
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        RareFilter.ALL to stringResource(R.string.capsule_search_all),
                        RareFilter.SHORT to stringResource(R.string.capsule_discovery_short),
                        RareFilter.LONG to stringResource(R.string.capsule_discovery_long),
                        RareFilter.ELECTRONIC to stringResource(R.string.capsule_discovery_electronic),
                        RareFilter.AMBIENT to "Ambient",
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = rareFilter == value,
                            onClick = { rareFilter = value },
                            label = { Text(label) },
                        )
                    }
                }
            }
            when (rareStatus) {
                null, OnlineSearchViewModel.ExperimentalSearchState.Loading ->
                    item(key = "rare-loading") {
                        ShimmerHost { repeat(6) { ListItemPlaceHolder() } }
                    }
                is OnlineSearchViewModel.ExperimentalSearchState.Failed ->
                    item(key = "rare-error") {
                        Column(Modifier.padding(20.dp)) {
                            Text(
                                stringResource(R.string.capsule_discovery_unavailable) +
                                    " · " + rareStatus.message.take(100),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = {
                                rareSource?.let(viewModel::retryExperimentalSearch)
                            }) {
                                Text(stringResource(R.string.capsule_discovery_retry))
                            }
                        }
                    }
                is OnlineSearchViewModel.ExperimentalSearchState.Ready -> {
                    if (visibleRareTracks.isEmpty()) {
                        item(key = "rare-empty") {
                            Column(Modifier.padding(20.dp)) {
                                Text(
                                    stringResource(R.string.no_results_found),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(onClick = { rareSource?.let(viewModel::retryExperimentalSearch) }) {
                                    Text(stringResource(R.string.capsule_discovery_retry))
                                }
                            }
                        }
                    }
                    items(visibleRareTracks, key = { "rare-${it.mediaId}" }) { track ->
                        RareTrackRow(
                            track = track,
                            active = mediaMetadata?.id == track.mediaId,
                            onClick = {
                                if (track.playable) {
                                    if (mediaMetadata?.id == track.mediaId) {
                                        playerConnection.player.togglePlayPause()
                                    } else {
                                        ExperimentalTrackQueue.create(
                                            viewModel.query, visibleRareTracks, track
                                        )?.let(playerConnection::playQueue)
                                    }
                                } else {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(track.sourcePage)))
                                    }
                                }
                            },
                            onArtistClick = {
                                navController.navigate(ExperimentalArtistRoute.forTrack(track))
                            },
                            onMenuClick = {
                                menuState.show {
                                    ListItem(
                                        headlineContent = { Text(stringResource(R.string.view_artist)) },
                                        supportingContent = { Text(track.artist) },
                                        leadingContent = { Icon(painterResource(R.drawable.artist), null) },
                                        modifier = Modifier.clickable {
                                            menuState.dismiss()
                                            navController.navigate(ExperimentalArtistRoute.forTrack(track))
                                        },
                                    )
                                    ListItem(
                                        headlineContent = { Text(stringResource(R.string.capsule_discovery_open_source)) },
                                        supportingContent = { Text(track.source.title) },
                                        leadingContent = { Icon(painterResource(R.drawable.info), null) },
                                        modifier = Modifier.clickable {
                                            menuState.dismiss()
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(track.sourcePage)))
                                            }
                                        },
                                    )
                                    track.license?.let { license ->
                                        ListItem(
                                            headlineContent = { Text(stringResource(R.string.capsule_discovery_license)) },
                                            supportingContent = { Text(license, maxLines = 2) },
                                            modifier = Modifier.clickable {
                                                menuState.dismiss()
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(license)))
                                                }
                                            },
                                        )
                                    }
                                }
                            },
                        )
                    }
                }
            }
        } else if (filter == null) {
            if (searchSummary == null) {
                if (viewModel.summaryRequestFailed) {
                    item(key = "summary-error") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(stringResource(R.string.error_unknown))
                            TextButton(onClick = viewModel::retrySummary) {
                                Text(stringResource(R.string.retry))
                            }
                        }
                    }
                } else {
                    // Keep the complete shelf geometry reserved while all
                    // responses run concurrently. No lone Top result jump.
                    item(key = "summary-loading") {
                        ShimmerHost { repeat(8) { ListItemPlaceHolder() } }
                    }
                }
            } else {
                if (viewModel.mixSeeds.isNotEmpty() && viewModel.podcastIntent == null) {
                    item(key = "dynamic-mix") {
                        SearchCollectionCard(viewModel.query, stringResource(R.string.start_mix),
                            viewModel.mixSeeds.map { it.thumbnail }, R.drawable.radio) {
                            viewModel.openSearchMix()
                            mixOpen = true
                            coroutineScope.launch { listState.scrollToItem(0) }
                        }
                    }
                }
                if (playlists.isNotEmpty()) {
                    item(key = "smart-playlists") {
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(stringResource(R.string.capsule_search_playlists), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(playlists, key = { it.id }) { playlist ->
                                    Column(
                                        Modifier.width(142.dp).clip(RoundedCornerShape(14.dp))
                                            .capsulePressClickable { navController.navigate("online_playlist/${Uri.encode(playlist.id)}") }
                                            .padding(bottom = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        CollectionArtwork(playlist.thumbnail, Modifier.fillMaxWidth().aspectRatio(1f))
                                        Text(playlist.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        playlist.author?.name?.takeIf { it.isNotBlank() }?.let { author ->
                                            Text(author, style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (viewModel.podcastIntent != null) {
                    item(key = "smart-collection") {
                        SearchCollectionCard(viewModel.podcastIntent.subject.ifBlank { viewModel.query },
                            collectionTitle, collection.orEmpty().mapNotNull { it.thumbnail }, R.drawable.queue_music) {
                            collectionOpen = true
                            viewModel.openPodcastCollection()
                            coroutineScope.launch { listState.scrollToItem(0) }
                        }
                    }
                }
                if (viewModel.podcastIntent != null) {
                    items(collection.orEmpty().take(4), key = { "podcast_preview_${it.id}" }, itemContent = youtubeItemContent)
                } else searchSummary.summaries.forEachIndexed { index, summary ->
                    if (index > 0) item(key = "divider_$index") {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            thickness = 0.5.dp,
                        )
                    }
                    item(key = "heading_$index") {
                        Text(
                            localizedSearchTitle(searchSectionKind(summary), summary.title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        )
                    }
                    items(summary.items.distinctBy { it.id }, key = { "shelf_${index}_${it.id}" },
                        itemContent = youtubeItemContent)
                }
                if (searchSummary.summaries.isEmpty() && viewModel.podcastIntent == null && playlists.isEmpty()) item(key = "all-empty") {
                    EmptyPlaceholder(icon = R.drawable.search,
                        text = stringResource(R.string.no_results_found))
                }
            }
        } else {
            // Snapshot the Compose state into a stable local value for Kotlin smart casts.
            val page = filteredPage
            if (page == null) {
                item(key = "filtered-loading") {
                    ShimmerHost { repeat(6) { ListItemPlaceHolder() } }
                }
            } else {
                items(page.items.distinctBy { it.id },
                    key = { "filtered_${it.id}" }, itemContent = youtubeItemContent)
                if (page.continuation != null) item(key = "loading") {
                    SearchPageFooter(pagingFailed, onRetry = { viewModel.loadMore(filter) })
                }
                if (page.items.isEmpty()) item(key = "filtered-empty") {
                    EmptyPlaceholder(icon = R.drawable.search,
                        text = stringResource(R.string.no_results_found))
                }
            }
        }
    }

    val selectedChip = when {
        rareSource == ExperimentalCatalog.Source.OPENVERSE -> SearchChip.OPENVERSE
        rareSource == ExperimentalCatalog.Source.ARCHIVE -> SearchChip.ARCHIVE
        rareSource == ExperimentalCatalog.Source.CCMIXTER -> SearchChip.CCMIXTER
        filter == FILTER_SONG -> SearchChip.SONGS
        filter == FILTER_VIDEO -> SearchChip.VIDEOS
        filter == FILTER_EPISODE -> SearchChip.EPISODES
        filter == FILTER_ALBUM -> SearchChip.ALBUMS
        filter == FILTER_ARTIST -> SearchChip.ARTISTS
        filter == FILTER_COMMUNITY_PLAYLIST -> SearchChip.COMMUNITY_PLAYLISTS
        filter == FILTER_FEATURED_PLAYLIST -> SearchChip.FEATURED_PLAYLISTS
        else -> SearchChip.ALL
    }
    if (!collectionOpen && !mixOpen) Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.windowInsetsPadding(
            WindowInsets.systemBarsIgnoringVisibility.only(WindowInsetsSides.Top)
                .add(WindowInsets(top = AppBarHeight))
        ).fillMaxWidth(),
    ) {
        ChipsRow(
            chips = buildList {
                add(SearchChip.ALL to stringResource(R.string.capsule_search_all))
                add(SearchChip.SONGS to stringResource(R.string.capsule_search_songs))
                add(SearchChip.VIDEOS to stringResource(R.string.capsule_search_videos))
                add(SearchChip.EPISODES to stringResource(R.string.capsule_search_episodes))
                add(SearchChip.ALBUMS to stringResource(R.string.capsule_search_albums))
                add(SearchChip.ARTISTS to stringResource(R.string.capsule_search_artists))
                add(SearchChip.COMMUNITY_PLAYLISTS to stringResource(R.string.capsule_search_community))
                add(SearchChip.FEATURED_PLAYLISTS to stringResource(R.string.capsule_search_featured))
            },
            currentValue = selectedChip,
            onValueUpdate = { chip ->
                if (collectionOpen) viewModel.closePodcastCollection()
                collectionOpen = false
                if (mixOpen) viewModel.closeSearchMix()
                mixOpen = false
                rareFilter = RareFilter.ALL
                rareSource = when(chip) {
                    SearchChip.OPENVERSE -> ExperimentalCatalog.Source.OPENVERSE
                    SearchChip.ARCHIVE -> ExperimentalCatalog.Source.ARCHIVE
                    SearchChip.CCMIXTER -> ExperimentalCatalog.Source.CCMIXTER
                    else -> null
                }
                viewModel.filter.value = when(chip) {
                    SearchChip.SONGS -> FILTER_SONG
                    SearchChip.VIDEOS -> FILTER_VIDEO
                    SearchChip.EPISODES -> FILTER_EPISODE
                    SearchChip.ALBUMS -> FILTER_ALBUM
                    SearchChip.ARTISTS -> FILTER_ARTIST
                    SearchChip.COMMUNITY_PLAYLISTS -> FILTER_COMMUNITY_PLAYLIST
                    SearchChip.FEATURED_PLAYLISTS -> FILTER_FEATURED_PLAYLIST
                    else -> null
                }
                coroutineScope.launch { listState.scrollToItem(0) }
            },
            icons = mapOf(
                SearchChip.ALL to R.drawable.search,
                SearchChip.SONGS to R.drawable.music_note,
                SearchChip.VIDEOS to R.drawable.slow_motion_video,
                SearchChip.EPISODES to R.drawable.queue_music,
                SearchChip.ALBUMS to R.drawable.album,
                SearchChip.ARTISTS to R.drawable.person,
                SearchChip.COMMUNITY_PLAYLISTS to R.drawable.queue_music,
                SearchChip.FEATURED_PLAYLISTS to R.drawable.playlist_play,
                SearchChip.OPENVERSE to R.drawable.ic_capsule_openverse,
                SearchChip.ARCHIVE to R.drawable.ic_capsule_archive_home,
                SearchChip.CCMIXTER to R.drawable.ic_capsule_ccmixter_home,
                SearchChip.RADIO to R.drawable.ic_capsule_radio_home,
            ),
            persistentIconValues = setOf(SearchChip.OPENVERSE,
                SearchChip.ARCHIVE, SearchChip.CCMIXTER, SearchChip.RADIO),
            iconAccentColors = mapOf(
                SearchChip.OPENVERSE to Color(0xFF138C9B),
                SearchChip.ARCHIVE to Color(0xFFB87346),
                SearchChip.CCMIXTER to Color(0xFF18A995),
                SearchChip.RADIO to Color(0xFF26A99E),
            ),
        )
    }
}

@Composable
private fun SearchCollectionCard(title: String, subtitle: String, covers: List<String>, icon: Int, onClick: () -> Unit) {
    val artwork = remember(covers) { covers.filter { it.isNotBlank() }.distinct().take(2) }
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(22.dp), color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().capsulePressClickable(onClick = onClick)) {
        Row(Modifier.background(Brush.horizontalGradient(listOf(scheme.secondaryContainer.copy(alpha = 0.42f), scheme.surface)))
            .padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(width = 88.dp, height = 76.dp), contentAlignment = Alignment.Center) {
                if (artwork.size > 1) CollectionArtwork(artwork[1], Modifier.align(Alignment.CenterEnd).size(62.dp))
                if (artwork.isNotEmpty()) CollectionArtwork(artwork[0], Modifier.align(Alignment.CenterStart).size(72.dp))
                else Icon(painterResource(icon), contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(34.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).background(scheme.surfaceVariant), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.arrow_forward), contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun CollectionArtwork(cover: String?, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        if (cover.isNullOrBlank()) {
            Icon(painterResource(R.drawable.queue_music), contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
        } else {
            AsyncImage(model = cover, contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        }
    }
}

@Composable
private fun SearchPageFooter(failed: Boolean, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(12.dp), contentAlignment = Alignment.Center) {
        if (failed) TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
        else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
    }
}

@Composable
private fun localizedSearchTitle(kind: SearchSectionKind, fallback: String): String = when (kind) {
    SearchSectionKind.TOP -> stringResource(R.string.capsule_search_top)
    SearchSectionKind.SONGS -> stringResource(R.string.capsule_search_songs)
    SearchSectionKind.VIDEOS -> stringResource(R.string.capsule_search_videos)
    SearchSectionKind.ALBUMS -> stringResource(R.string.capsule_search_albums)
    SearchSectionKind.ARTISTS -> stringResource(R.string.capsule_search_artists)
    SearchSectionKind.PLAYLISTS -> stringResource(R.string.capsule_search_playlists)
    SearchSectionKind.COMMUNITY -> stringResource(R.string.capsule_search_community)
    SearchSectionKind.FEATURED -> stringResource(R.string.capsule_search_featured)
    SearchSectionKind.PODCASTS -> stringResource(R.string.capsule_search_podcasts)
    SearchSectionKind.EPISODES -> stringResource(R.string.capsule_search_episodes)
    SearchSectionKind.OTHER -> fallback.takeUnless { it in setOf("Other", "More", "") } ?: stringResource(R.string.capsule_search_more)
}
