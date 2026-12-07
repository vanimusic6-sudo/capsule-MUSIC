/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



package com.nikhil.yt.viewmodels

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.nikhil.yt.utils.GlobalLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nikhil.yt.innertube.YouTube
import com.nikhil.yt.innertube.models.SongItem
import com.nikhil.yt.innertube.models.filterExplicit
import com.nikhil.yt.innertube.pages.SearchSummaryPage
import com.nikhil.yt.constants.HideExplicitKey
import com.nikhil.yt.models.ItemsPage
import com.nikhil.yt.discovery.ExperimentalCatalog
import com.nikhil.yt.constants.ExperimentalSourcesEnabledKey
import com.nikhil.yt.utils.dataStore
import com.nikhil.yt.utils.get
import com.nikhil.yt.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.nikhil.yt.innertube.models.YTItem
import com.nikhil.yt.innertube.models.PlaylistItem
import com.nikhil.yt.innertube.models.WatchEndpoint
import com.nikhil.yt.playback.queues.YouTubeQueue
import com.nikhil.yt.playback.queues.Queue
import com.nikhil.yt.models.toMediaMetadata
import com.nikhil.yt.extensions.toMediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

// Shared in-process provider catalogue. One request per TTL, not per keystroke.
private object SearchGenreCatalogue {
    private val mutex = Mutex()
    private var titles = emptyList<String>()
    private var expiresAt = 0L
    suspend fun get(): List<String> = mutex.withLock {
        if (SystemClock.elapsedRealtime() < expiresAt) return@withLock titles
        val result = withTimeoutOrNull(2200L) { YouTube.moodAndGenres().getOrNull() }
        if (result != null) titles = result.flatMap { group -> group.items.map { it.title } }.distinct()
        expiresAt = SystemClock.elapsedRealtime() + if (result != null) 30 * 60_000L else 60_000L
        titles
    }
}

@HiltViewModel
class OnlineSearchViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val query = savedStateHandle.get<String>("query")!!
    internal val podcastIntent = podcastSearchIntent(query)
    private var effectiveQuery = query.trim()
    internal var mixSeeds by mutableStateOf<List<SongItem>>(emptyList())
        private set
    internal val hasSearchMix: Boolean get() = mixSeeds.isNotEmpty() || mixPlaylists.isNotEmpty()
    internal var mixSongs by mutableStateOf<List<SongItem>>(emptyList())
        private set
    internal var mixLoading by mutableStateOf(false)
        private set
    internal var mixFailed by mutableStateOf(false)
        private set
    internal var mixCursor by mutableStateOf<String?>(null)
        private set
    private var mixEndpoint: WatchEndpoint? = null
    private var mixJob: Job? = null
    private var mixGeneration = 0L
    private var lastMixSeed: String? = null
    private var lastMixPlaylist: String? = null
    private var mixPlaylists by mutableStateOf<List<PlaylistItem>>(emptyList())
    private val mixCursors = mutableSetOf<String>()
    private var mixEmptyPages = 0
    private val emptySearchPages = mutableMapOf<String, Int>()
    internal var collectionPlaylists by mutableStateOf<List<PlaylistItem>>(emptyList())
        private set
    internal var podcastVideos by mutableStateOf<List<YTItem>>(emptyList())
        private set
    internal var podcastVideoCursor by mutableStateOf<String?>(null)
        private set
    internal var podcastExtraPending by mutableStateOf(false)
        private set
    internal var podcastExtraBusy by mutableStateOf(false)
        private set
    internal var podcastExtraFailed by mutableStateOf(false)
        private set
    private var podcastExtraJob: Job? = null
    private var podcastExtraStarted = false
    private var podcastInterviewCursor: String? = null
    private val podcastVideoCursors = mutableSetOf<String>()
    private var podcastEmptyPages = 0
    private var podcastGeneration = 0L
    val filter = MutableStateFlow<YouTube.SearchFilter?>(null)
    // The default Results tab is published atomically. A one-shelf response
    // must never appear as a finished search and then push everything down.
    var summaryPage by mutableStateOf<SearchSummaryPage?>(null)
        private set
    var summaryRequestFailed by mutableStateOf(false)
        private set
    private var summaryJob: Job? = null
    val viewStateMap = mutableStateMapOf<String, ItemsPage?>()

    sealed interface ExperimentalSearchState {
        data object Loading : ExperimentalSearchState
        data class Ready(val tracks: List<ExperimentalCatalog.Track>) : ExperimentalSearchState
        data class Failed(val message: String) : ExperimentalSearchState
    }

    val experimentalResults = mutableStateMapOf<ExperimentalCatalog.Source, ExperimentalSearchState>()
    private var experimentalSearchJob: Job? = null
    private var loadMoreJob: Job? = null
    internal var paginationBusy by mutableStateOf(false)
        private set
    internal var paginationFailedFor by mutableStateOf<String?>(null)
        private set
    private val consumedCursors = mutableMapOf<String, MutableSet<String>>()

    init {
        // Unlike collectLatest on the selected chip, this work is NOT cancelled
        // when the user briefly visits Songs or Albums. One complete result is
        // delivered in one Compose state write; the UI never shifts its shelves
        // underneath a finger.
        retrySummary()
        viewModelScope.launch {
            filter.collectLatest { selectedFilter ->
                if (selectedFilter == null || viewStateMap[selectedFilter.value] != null) {
                    return@collectLatest
                }
                if (selectedFilter == YouTube.SearchFilter.FILTER_EPISODE && podcastIntent != null) {
                    summaryJob?.join()
                    if (viewStateMap[selectedFilter.value] != null) return@collectLatest
                }
                searchFiltered(selectedFilter)
                    .onSuccess { result ->
                        val hideExplicit = withContext(Dispatchers.IO) {
                            context.dataStore.get(HideExplicitKey, false)
                        }
                        viewStateMap[selectedFilter.value] = ItemsPage(
                            result.items.distinctBy { it.id }.filterExplicit(hideExplicit),
                            result.continuation,
                        )
                    }.onFailure { reportException(it) }
            }
        }
    }

    private suspend fun searchFiltered(selectedFilter: YouTube.SearchFilter): Result<com.nikhil.yt.innertube.pages.SearchResult> {
        val primary = YouTube.search(effectiveQuery, selectedFilter)
        if (primary.getOrNull()?.items?.isNotEmpty() == true) return primary
        if (primary.isFailure) return primary
        val original = effectiveQuery
        val alternative = withTimeoutOrNull(1800L) {
            providerSearchAlternative(original, YouTube.searchSuggestions(original).getOrNull()?.queries.orEmpty())
        } ?: return primary
        val fallback = withTimeoutOrNull(3500L) { YouTube.search(alternative, selectedFilter) }
        return fallback?.takeIf { it.getOrNull()?.items?.isNotEmpty() == true } ?: primary
    }

    /**
     * Preserve the speed improvement from concurrent Songs/Albums requests,
     * but present the *complete* summary at once. Errors terminate the skeleton
     * and offer retry instead of leaving an infinite loading state.
     */
    fun retrySummary() {
        if (summaryPage != null || summaryJob?.isActive == true) return
        summaryRequestFailed = false
        summaryJob = viewModelScope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            try {
                val hideExplicit = withContext(Dispatchers.IO) {
                    context.dataStore.get(HideExplicitKey, false)
                }
                // This callback is diagnostic only; it does NOT change UI state.
                val (response, episodePage) = supervisorScope {
                    val episodes = podcastIntent?.let {
                        async(Dispatchers.IO) { withTimeoutOrNull(5500L) { searchFiltered(YouTube.SearchFilter.FILTER_EPISODE).getOrNull() } }
                    }
                    val extra = podcastIntent?.let {
                        async(Dispatchers.IO) {
                            withTimeoutOrNull(5500L) { searchFiltered(YouTube.SearchFilter.FILTER_VIDEO).getOrNull() }
                        }
                    }
                    val primaryQuery = effectiveQuery
                    val primary = withContext(Dispatchers.Default) {
                    YouTube.searchSummary(primaryQuery, onPrimary = { primary ->
                        if (GlobalLog.isEnabled) {
                            GlobalLog.append(Log.DEBUG, "SearchLatency",
                                "primaryMs=${SystemClock.elapsedRealtime() - startedAt} shelves=${primary.summaries.size}")
                        }
                    })
                    }.getOrThrow()
                    val videoResult = extra?.await()
                    val candidates = videoResult?.items.orEmpty().filterExplicit(hideExplicit)
                    val episodeResult = episodes?.await()
                    var summary = primary
                    if (primary.summaries.all { it.items.isEmpty() }) {
                        // One bounded fallback, preserving arbitrary names when the first query works.
                        val alternative = primary.correctedQuery ?: primary.suggestedQuery
                            ?: withTimeoutOrNull(1800L) {
                                providerSearchAlternative(primaryQuery,
                                    YouTube.searchSuggestions(primaryQuery).getOrNull()?.queries.orEmpty())
                            }
                        if (alternative != null) {
                            val fallback = withTimeoutOrNull(4000L) { YouTube.searchSummary(alternative).getOrNull() }
                            if (fallback != null && fallback.summaries.any { it.items.isNotEmpty() }) {
                                summary = fallback
                                effectiveQuery = alternative
                            }
                        }
                    }
                    val providerQuery = summary.correctedQuery
                    if (!providerQuery.isNullOrBlank()) effectiveQuery = providerQuery
                    if (podcastIntent != null) {
                        podcastVideos = candidates.filterIsInstance<SongItem>().filter { relevantPodcast(it, podcastIntent.subject, false) }
                        podcastVideoCursor = videoResult?.continuation
                        podcastExtraPending = true
                    } else {
                        val serverItems = summary.summaries.flatMap { it.items }.filterExplicit(hideExplicit)
                        val styleQuery = if (isKnownSearchStyle(query)) "Deep House" else effectiveQuery
                        val knownStyle = isKnownSearchStyle(styleQuery)
                        if (knownStyle || (!isNamedMusicQuery(styleQuery, serverItems) && !isNamedMusicQuery(query, serverItems))) {
                            val genres = if (knownStyle) emptyList() else withContext(Dispatchers.IO) { SearchGenreCatalogue.get() }
                            val catalog = findSearchPlaylists(styleQuery, serverItems)
                                .filter { stylePlaylistMatches(styleQuery, it.title) }
                            val additional = if (catalog.size >= 4 && !knownStyle) emptyList() else supervisorScope {
                                listOf(YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST, YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST)
                                    .map { filter ->
                                        async(Dispatchers.IO) {
                                            withTimeoutOrNull(2200L) {
                                                YouTube.search(styleQuery, filter).getOrNull()?.items.orEmpty()
                                                    .filterIsInstance<PlaylistItem>()
                                                    .filter { it.id.isNotBlank() && stylePlaylistMatches(styleQuery, it.title) }
                                            }.orEmpty()
                                        }
                                    }.flatMap { it.await() }
                            }
                            val relevant = (catalog + additional).distinctBy { it.id }
                            if (isStyleCollectionQuery(styleQuery, serverItems, genres, relevant)) {
                                collectionPlaylists = relevant.take(8)
                                mixPlaylists = relevant.filter { it.radioEndpoint != null }
                                mixSeeds = searchMixSeeds(serverItems)
                            }
                        }
                    }
                    summary to episodeResult
                }
                episodePage?.let {
                    viewStateMap[YouTube.SearchFilter.FILTER_EPISODE.value] =
                        ItemsPage(it.items.distinctBy { item -> item.id }.filterExplicit(hideExplicit), it.continuation)
                }
                val completed = withContext(Dispatchers.Default) {
                    val filtered = response.filterExplicit(hideExplicit)
                    filtered.withFilteredSongCredits(
                        filtered.summaries.flatMap { it.items }.filterIsInstance<SongItem>()
                    )
                }
                // One observable update = one settled content layout.
                summaryPage = completed
                if (GlobalLog.isEnabled) {
                    GlobalLog.append(Log.DEBUG, "SearchLatency",
                        "completeMs=${SystemClock.elapsedRealtime() - startedAt} shelves=${completed.summaries.size}")
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                summaryRequestFailed = true
                reportException(error)
            }
        }
    }

    fun openPodcastCollection() {
        podcastEmptyPages = 0
        podcastExtraPending = !podcastExtraStarted || podcastVideoCursor != null || podcastInterviewCursor != null
        if (!podcastExtraStarted) loadMorePodcastVideos()
    }

    fun closePodcastCollection() {
        podcastGeneration++
        podcastExtraJob?.cancel()
        podcastExtraJob = null
        podcastExtraBusy = false
    }

    fun loadMorePodcastVideos() {
        val intent = podcastIntent ?: return
        if (podcastExtraBusy || podcastEmptyPages >= 3) return
        val first = !podcastExtraStarted
        val cursor = podcastVideoCursor ?: podcastInterviewCursor
        if (!first && cursor == null) return
        val owner = podcastGeneration
        podcastExtraBusy = true
        podcastExtraFailed = false
        podcastExtraJob = viewModelScope.launch {
            try {
                val hideExplicit = withContext(Dispatchers.IO) { context.dataStore.get(HideExplicitKey, false) }
                val response = withContext(Dispatchers.IO) {
                    if (first) {
                        val subject = intent.subject
                        val term = if (subject.any { it in 'а'..'я' }) "интервью" else "interview"
                        YouTube.search(if (subject.isBlank()) effectiveQuery else "$subject $term", YouTube.SearchFilter.FILTER_VIDEO).getOrThrow()
                    } else YouTube.searchContinuation(requireNotNull(cursor), selectedFromVideoResults = true).getOrThrow()
                }
                if (owner != podcastGeneration) return@launch
                val oldSize = podcastVideos.size
                val accepted = response.items.filterIsInstance<SongItem>()
                    .filter { relevantPodcast(it, intent.subject, false) }.filterExplicit(hideExplicit)
                podcastVideos = (podcastVideos + accepted).distinctBy { it.id }
                if (!first && cursor != null) podcastVideoCursors += cursor
                val next = response.continuation?.takeUnless { it in podcastVideoCursors }
                if (first) {
                    podcastExtraStarted = true
                    podcastInterviewCursor = next
                } else if (cursor == podcastVideoCursor) podcastVideoCursor = next
                else podcastInterviewCursor = next
                podcastEmptyPages = if (podcastVideos.size > oldSize) 0 else podcastEmptyPages + 1
                podcastExtraPending = podcastEmptyPages < 3 &&
                    (!podcastExtraStarted || podcastVideoCursor != null || podcastInterviewCursor != null)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (owner == podcastGeneration) {
                    podcastExtraFailed = true
                    reportException(error)
                }
            } finally {
                if (owner == podcastGeneration) podcastExtraBusy = false
            }
        }
    }

    fun openSearchMix() {
        if (podcastIntent != null) return
        val seed = chooseSearchMixSeed(mixSeeds, lastMixSeed)
        val playlist = mixPlaylists.filterNot { it.id == lastMixPlaylist }.randomOrNull() ?: mixPlaylists.firstOrNull()
        val endpoint = playlist?.radioEndpoint ?: seed?.let { WatchEndpoint(videoId = it.id) } ?: return
        lastMixSeed = seed?.id
        mixJob?.cancel()
        mixGeneration++
        mixCursors.clear()
        mixEmptyPages = 0
        mixSongs = emptyList()
        mixCursor = null
        lastMixPlaylist = playlist?.id
        // Prefer a style-specific provider radio over the radio of one artist.
        mixEndpoint = endpoint
        requestMixPage(null)
    }

    fun closeSearchMix() {
        mixGeneration++
        mixJob?.cancel()
        mixJob = null
        mixLoading = false
        mixSongs = emptyList()
        mixCursor = null
        mixEndpoint = null
        mixCursors.clear()
    }

    fun loadMoreMix() {
        if (mixLoading) return
        val cursor = mixCursor ?: return
        if (cursor !in mixCursors) requestMixPage(cursor)
    }

    fun retryMix() {
        if (mixLoading) return
        requestMixPage(mixCursor)
    }

    private fun requestMixPage(cursor: String?) {
        val endpoint = mixEndpoint ?: return
        val owner = mixGeneration
        mixLoading = true
        mixFailed = false
        mixJob = viewModelScope.launch {
            try {
                val hideExplicit = withContext(Dispatchers.IO) { context.dataStore.get(HideExplicitKey, false) }
                val result = withContext(Dispatchers.IO) { YouTube.next(endpoint, cursor).getOrThrow() }
                if (owner != mixGeneration) return@launch
                if (cursor != null) mixCursors += cursor
                mixEndpoint = result.endpoint
                val oldSize = mixSongs.size
                mixSongs = appendSearchMix(mixSongs, result.items, hideExplicit)
                mixEmptyPages = if (mixSongs.size > oldSize) 0 else mixEmptyPages + 1
                mixCursor = result.continuation?.takeUnless { it in mixCursors || mixEmptyPages >= 3 }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (owner == mixGeneration) {
                    mixFailed = true
                    reportException(error)
                }
            } finally {
                if (owner == mixGeneration) mixLoading = false
            }
        }
    }

    internal fun queueForMixSong(song: SongItem): YouTubeQueue? {
        val endpoint = mixEndpoint ?: return null
        val index = mixSongs.indexOfFirst { it.id == song.id }
        if (index < 0) return null
        val items = mixSongs.map { it.toMediaMetadata().toMediaItem() }
        return YouTubeQueue(endpoint, song.toMediaMetadata(), mixCursor,
            Queue.Status(query, items, index))
    }

    fun ensureExperimentalSearch(source: ExperimentalCatalog.Source) {
        if (experimentalResults[source] != null) return
        experimentalSearchJob?.cancel()
        // A cancelled previous source must not remain stuck in Loading on return.
        experimentalResults.entries.removeAll { (otherSource, state) ->
            otherSource != source && state is ExperimentalSearchState.Loading
        }
        experimentalResults[source] = ExperimentalSearchState.Loading
        experimentalSearchJob = viewModelScope.launch {
            try {
                delay(220L)
                if (!context.dataStore.get(ExperimentalSourcesEnabledKey, false)) return@launch
                val tracks = ExperimentalCatalog.search(source, query)
                if (context.dataStore.get(ExperimentalSourcesEnabledKey, false)) {
                    experimentalResults[source] = ExperimentalSearchState.Ready(tracks)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                experimentalResults[source] =
                    ExperimentalSearchState.Failed(failure.message ?: "Source unavailable")
            }
        }
    }

    fun retryExperimentalSearch(source: ExperimentalCatalog.Source) {
        experimentalSearchJob?.cancel()
        experimentalResults.remove(source)
        ensureExperimentalSearch(source)
    }

    fun disableExperimentalSearch() {
        experimentalSearchJob?.cancel()
        experimentalResults.clear()
    }

    fun loadMore(filterOverride: YouTube.SearchFilter? = null) {
        if (loadMoreJob?.isActive == true) return

        val filterValue = (filterOverride ?: filter.value)?.value ?: return
        val viewState = viewStateMap[filterValue] ?: return
        val continuation = viewState.continuation ?: return

        val used = consumedCursors.getOrPut(filterValue) { mutableSetOf() }
        if (continuation in used) return
        paginationBusy = true
        paginationFailedFor = null
        loadMoreJob =
            viewModelScope.launch {
                try {
                val searchResult =
                    YouTube.searchContinuation(
                        continuation,
                        selectedFromVideoResults = filterValue == YouTube.SearchFilter.FILTER_VIDEO.value,
                    ).getOrThrow()
                val hideExplicit = withContext(Dispatchers.IO) { context.dataStore.get(HideExplicitKey, false) }
                val newItems = if (filterValue == YouTube.SearchFilter.FILTER_EPISODE.value)
                    searchResult.items.filterIsInstance<SongItem>() else searchResult.items
                used += continuation
                val merged = (viewState.items + newItems).distinctBy { it.id }.filterExplicit(hideExplicit)
                val intent = podcastIntent
                val hasNewVisibleItems = if (intent != null && filterValue == YouTube.SearchFilter.FILTER_EPISODE.value) {
                    val oldIds = viewState.items.map { it.id }.toHashSet()
                    merged.filterIsInstance<SongItem>().any { it.id !in oldIds && relevantPodcast(it, intent.subject, true) }
                } else merged.size > viewState.items.size
                val emptyCount = if (hasNewVisibleItems) 0 else (emptySearchPages[filterValue] ?: 0) + 1
                emptySearchPages[filterValue] = emptyCount
                viewStateMap[filterValue] =
                    ItemsPage(merged, searchResult.continuation?.takeUnless { it in used || emptyCount >= 3 })
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    paginationFailedFor = filterValue
                    reportException(error)
                } finally {
                    paginationBusy = false
                }
            }
    }

}
