/*
 * Velune Project Original (2026)
 * Kòi Natsuko (github.com/koiverse)
 * Licensed Under GPL-3.0 | see git history for contributors
 */



package com.nikhil.yt.innertube

import com.nikhil.yt.innertube.models.AccountInfo
import com.nikhil.yt.innertube.models.YTItem
import com.nikhil.yt.innertube.models.AlbumItem
import com.nikhil.yt.innertube.models.Artist
import com.nikhil.yt.innertube.models.ArtistItem
import com.nikhil.yt.innertube.models.BrowseEndpoint
import com.nikhil.yt.innertube.models.GridRenderer
import com.nikhil.yt.innertube.models.MediaInfo
import com.nikhil.yt.innertube.models.MusicResponsiveListItemRenderer
import com.nikhil.yt.innertube.models.MusicTwoRowItemRenderer
import com.nikhil.yt.innertube.models.MusicCarouselShelfRenderer
import com.nikhil.yt.innertube.models.MusicShelfRenderer
import com.nikhil.yt.innertube.models.PlaylistItem
import com.nikhil.yt.innertube.models.SearchSuggestions
import com.nikhil.yt.innertube.models.Run
import com.nikhil.yt.innertube.models.Runs
import com.nikhil.yt.innertube.models.SongItem
import com.nikhil.yt.innertube.models.WatchEndpoint
import com.nikhil.yt.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.nikhil.yt.innertube.models.YouTubeClient
import com.nikhil.yt.innertube.models.YouTubeClient.Companion.WEB
import com.nikhil.yt.innertube.models.YouTubeClient.Companion.WEB_REMIX
import com.nikhil.yt.innertube.models.YouTubeLocale
import com.nikhil.yt.innertube.models.getContinuation
import com.nikhil.yt.innertube.models.getItems
import com.nikhil.yt.innertube.models.oddElements
import com.nikhil.yt.innertube.models.splitBySeparator
import com.nikhil.yt.innertube.models.response.AccountMenuResponse
import com.nikhil.yt.innertube.models.response.BrowseResponse
import com.nikhil.yt.innertube.models.response.CreatePlaylistResponse
import com.nikhil.yt.innertube.models.response.GetQueueResponse
import com.nikhil.yt.innertube.models.response.GetSearchSuggestionsResponse
import com.nikhil.yt.innertube.models.response.GetTranscriptResponse
import com.nikhil.yt.innertube.models.response.NextResponse
import com.nikhil.yt.innertube.models.response.PlayerResponse
import com.nikhil.yt.innertube.models.response.SearchResponse
import com.nikhil.yt.innertube.pages.AlbumPage
import com.nikhil.yt.innertube.pages.ArtistItemsContinuationPage
import com.nikhil.yt.innertube.pages.ArtistItemsPage
import com.nikhil.yt.innertube.pages.ArtistPage
import com.nikhil.yt.innertube.pages.ChartsPage
import com.nikhil.yt.innertube.pages.BrowseResult
import com.nikhil.yt.innertube.pages.ExplorePage
import com.nikhil.yt.innertube.pages.HistoryPage
import com.nikhil.yt.innertube.pages.HomePage
import com.nikhil.yt.innertube.pages.LibraryContinuationPage
import com.nikhil.yt.innertube.pages.LibraryPage
import com.nikhil.yt.innertube.pages.MoodAndGenres
import com.nikhil.yt.innertube.pages.NewReleaseAlbumPage
import com.nikhil.yt.innertube.pages.NextPage
import com.nikhil.yt.innertube.pages.NextResult
import com.nikhil.yt.innertube.pages.PageHelper
import com.nikhil.yt.innertube.pages.PlaylistContinuationPage
import com.nikhil.yt.innertube.pages.PlaylistPage
import com.nikhil.yt.innertube.pages.RelatedPage
import com.nikhil.yt.innertube.pages.SearchPage
import com.nikhil.yt.innertube.pages.SearchResult
import com.nikhil.yt.innertube.pages.SearchSuggestionPage
import com.nikhil.yt.innertube.pages.SearchSummary
import com.nikhil.yt.innertube.pages.SearchSummaryPage
import com.nikhil.yt.innertube.pages.enrichSearchSummaryArtists
import com.nikhil.yt.innertube.pages.mergeSearchSameVideoCredits
import com.nikhil.yt.innertube.pages.markExplicitVideoShelves
import com.nikhil.yt.innertube.pages.extractSearchCardArtists
import io.ktor.client.call.body
import io.ktor.client.statement.bodyAsText

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.net.Proxy
import java.util.Locale
import kotlin.random.Random


object YouTube {
    private val innerTube = InnerTube()

    var locale: YouTubeLocale
        get() = innerTube.locale
        set(value) {
            innerTube.locale = value
        }

    val authStates get() = innerTube.authStates

    var authState: PlaybackAuthState
        get() = innerTube.authState
        set(value) {
            innerTube.authState = value
        }

    var visitorData: String?
        get() = authState.visitorData
        set(value) { innerTube.updateAuthState { it.copy(visitorData = value) } }

    var dataSyncId: String?
        get() = authState.dataSyncId
        set(value) { innerTube.updateAuthState { it.copy(dataSyncId = value) } }

    var cookie: String?
        get() = authState.cookie
        set(value) { innerTube.updateAuthState { it.copy(cookie = value) } }

    var poToken: String?
        get() = authState.poToken
        set(value) { innerTube.updateAuthState { it.copy(poToken = value) } }

    var poTokenGvs: String?
        get() = authState.poTokenGvs
        set(value) { innerTube.updateAuthState { it.copy(poTokenGvs = value) } }

    var poTokenPlayer: String?
        get() = authState.poTokenPlayer
        set(value) { innerTube.updateAuthState { it.copy(poTokenPlayer = value) } }

    var webClientPoTokenEnabled: Boolean
        get() = authState.webClientPoTokenEnabled
        set(value) { innerTube.updateAuthState { it.copy(webClientPoTokenEnabled = value) } }

    var proxy: Proxy?
        get() = innerTube.proxy
        set(value) {
            innerTube.proxy = value
        }

    var streamBypassProxy: Boolean = false
    val streamProxy: Proxy?
        get() = if (streamBypassProxy) null else proxy

    var useLoginForBrowse: Boolean
        get() = innerTube.useLoginForBrowse
        set(value) {
            innerTube.useLoginForBrowse = value
        }

    suspend fun searchSuggestions(query: String): Result<SearchSuggestions> = runCatchingCancellable {
        val response = innerTube.getSearchSuggestions(WEB_REMIX, query).body<GetSearchSuggestionsResponse>()
        SearchSuggestions(
            queries = response.contents?.getOrNull(0)?.searchSuggestionsSectionRenderer?.contents?.mapNotNull { content ->
                content.searchSuggestionRenderer?.suggestion?.runs?.joinToString(separator = "") { it.text }
            }.orEmpty(),
            recommendedItems = response.contents?.getOrNull(1)?.searchSuggestionsSectionRenderer?.contents?.mapNotNull {
                it.musicResponsiveListItemRenderer?.let { renderer ->
                    SearchSuggestionPage.fromMusicResponsiveListItemRenderer(renderer)
                }
            }.orEmpty()
        )
    }

    /**
     * One primary response first, then (only if the server supplied one shelf)
     * Songs and Albums supplements in parallel. The callback lets the UI render
     * the useful primary response without sacrificing any final categories.
     * Non-UI callers continue receiving the complete result.
     */
    suspend fun searchSummary(
        query: String,
        onPrimary: (suspend (SearchSummaryPage) -> Unit)? = null,
    ): Result<SearchSummaryPage> = searchSummaryInternal(query, true, onPrimary)

    // Karaoke needs the real Top result, but not the automatic album/song supplements.
    suspend fun searchKaraokeSummary(query: String): Result<SearchSummaryPage> =
        searchSummaryInternal(query, false, null)

    private suspend fun searchSummaryInternal(
        query: String,
        supplementSparse: Boolean,
        onPrimary: (suspend (SearchSummaryPage) -> Unit)?,
    ): Result<SearchSummaryPage> = runCatchingCancellable {
        val response = innerTube.search(WEB_REMIX, query).body<SearchResponse>()

        val searchSections = response.contents?.tabbedSearchResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer?.contents.orEmpty()
        val correctedQuery = searchSections.firstNotNullOfOrNull { section ->
            section.showingResultsForRenderer?.query ?: section.itemSectionRenderer?.contents
                ?.firstNotNullOfOrNull { it.showingResultsForRenderer?.query }
        }?.trim()?.takeIf { it.isNotBlank() && it.length <= 256 }
        val suggestedQuery = searchSections.firstNotNullOfOrNull { section ->
            section.didYouMeanRenderer?.query ?: section.itemSectionRenderer?.contents
                ?.firstNotNullOfOrNull { it.didYouMeanRenderer?.query }
        }?.trim()?.takeIf { it.isNotBlank() && it.length <= 256 }
        var parsedSummaries = searchSections.mapNotNull { section ->
                try {
                    when {
                        section.musicCardShelfRenderer != null -> {
                            val renderer = section.musicCardShelfRenderer
                            val topItem = SearchSummaryPage.fromMusicCardShelfRenderer(renderer)
                            val cardArtists = extractSearchCardArtists(renderer)
                            val subItems = renderer.contents?.mapNotNull { content ->
                                try {
                                    content.musicResponsiveListItemRenderer?.let {
                                        SearchSummaryPage.fromMusicResponsiveListItemRenderer(it, cardArtists)
                                    }
                                } catch (e: Exception) { null }
                            }.orEmpty()

                            SearchSummary(
                                title = renderer.header?.musicCardShelfHeaderBasicRenderer?.title?.runs?.firstOrNull()?.text ?: "Top result",
                                items = mergeSearchSameVideoCredits(listOfNotNull(topItem) + subItems),
                                isTopResult = true,
                            )
                        }

                        section.musicShelfRenderer != null -> {
                            val renderer = section.musicShelfRenderer
                            val parsedItems = renderer.contents?.mapNotNull { content ->
                                val mrlir = content.musicResponsiveListItemRenderer ?: return@mapNotNull null
                                var item = try { SearchSummaryPage.fromMusicResponsiveListItemRenderer(mrlir) } catch(e: Exception) { null }
                                if (item == null) {
                                    item = try { SearchPage.toYTItem(mrlir) } catch(e: Exception) { null }
                                }
                                item
                            }.orEmpty()

                            SearchSummary(
                                title = renderer.title?.runs?.firstOrNull()?.text ?: "Other",
                                items = mergeSearchSameVideoCredits(parsedItems)
                            )
                        }

                        section.musicCarouselShelfRenderer != null -> {
                            val renderer = section.musicCarouselShelfRenderer
                            val parsedItems = renderer.contents.mapNotNull { content ->
                                try {
                                    content.musicTwoRowItemRenderer?.let { convertMusicTwoRowItem(it) }
                                } catch (e: Exception) { null }
                            }.orEmpty()

                            SearchSummary(
                                title = renderer.header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs?.firstOrNull()?.text ?: "More",
                                items = mergeSearchSameVideoCredits(parsedItems)
                            )
                        }
                        else -> null
                    }
                } catch (e: Exception) {
                    null
                }
            }.filter { it.items.isNotEmpty() }

        if (supplementSparse && parsedSummaries.size <= 1) {
            // First meaningful content is available after ONE network call.
            // This is not the completed search: the supplements must still run.
            if (parsedSummaries.isNotEmpty()) {
                onPrimary?.invoke(SearchSummaryPage(
                    enrichSearchSummaryArtists(markExplicitVideoShelves(parsedSummaries))
                ))
            }
            // Previously the two extra endpoint calls ran serially, so a
            // one-shelf response waited through both latencies before drawing.
            // Keep BOTH categories but wait for only their longest request.
            val (songsFallback, albumsFallback) = coroutineScope {
                val songs = async {
                    search(correctedQuery ?: query, SearchFilter.FILTER_SONG).getOrNull()?.items.orEmpty()
                }
                val albums = async {
                    search(correctedQuery ?: query, SearchFilter.FILTER_ALBUM).getOrNull()?.items.orEmpty()
                }
                songs.await() to albums.await()
            }
            if (songsFallback.isNotEmpty()) {
                parsedSummaries = parsedSummaries + SearchSummary(
                    title = "Songs", items = songsFallback.take(12),
                )
            }
            if (albumsFallback.isNotEmpty()) {
                parsedSummaries = parsedSummaries + SearchSummary(
                    title = "Albums", items = albumsFallback.take(12),
                )
            }
        }

        SearchSummaryPage(summaries = enrichSearchSummaryArtists(markExplicitVideoShelves(parsedSummaries)), correctedQuery = correctedQuery, suggestedQuery = suggestedQuery)
    }




    suspend fun search(query: String, filter: SearchFilter): Result<SearchResult> = runCatchingCancellable {
        val response = innerTube.search(WEB_REMIX, query, filter.value).body<SearchResponse>()
        // Filtered playlists and mixes are not always in the last shelf.
        // Ignore non-shelf sections without discarding earlier valid results.
        val shelves = response.contents?.tabbedSearchResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer?.contents.orEmpty()
            .flatMap { section -> listOfNotNull(section.musicShelfRenderer) +
                section.itemSectionRenderer?.contents.orEmpty().mapNotNull { it.musicShelfRenderer } }
        SearchResult(
            items = mergeSearchSameVideoCredits(shelves.flatMap { shelf ->
                shelf.contents.orEmpty().getItems().mapNotNull {
                    SearchPage.toYTItem(it, selectedFromVideoResults = filter == SearchFilter.FILTER_VIDEO)
                }
            }).let { if (filter == SearchFilter.FILTER_EPISODE) it.filterIsInstance<SongItem>() else it },
            continuation = shelves.asReversed().firstNotNullOfOrNull { shelf ->
                shelf.continuations?.getContinuation() ?: shelf.contents?.getContinuation()
            },
        )
    }

    suspend fun searchContinuation(
        continuation: String,
        selectedFromVideoResults: Boolean = false,
    ): Result<SearchResult> = runCatchingCancellable {
        val response = innerTube.search(WEB_REMIX, continuation = continuation).body<SearchResponse>()
        val items = response.continuationContents?.musicShelfContinuation?.contents
            ?.mapNotNull {
                it.musicResponsiveListItemRenderer?.let { renderer -> SearchPage.toYTItem(renderer, selectedFromVideoResults) }
            } ?: emptyList()
        val shelf = response.continuationContents?.musicShelfContinuation
        SearchResult(
            items = items,
            continuation = shelf?.continuations?.getContinuation() ?: shelf?.contents?.firstNotNullOfOrNull {
                it.continuationItemRenderer?.continuationEndpoint?.continuationCommand?.token
            }
        )
    }

    suspend fun album(browseId: String, withSongs: Boolean = true): Result<AlbumPage> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, browseId).body<BrowseResponse>()
        val contents = response.contents ?: throw IllegalStateException("Missing browse contents for $browseId")
        val twoColumn = contents.twoColumnBrowseResultsRenderer
        val header = twoColumn?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents
            ?.firstNotNullOfOrNull { it.musicResponsiveHeaderRenderer }
        val playlistId = AlbumPage.getPlaylistId(response)
            ?: throw IllegalStateException("Missing album playlist for $browseId")
        val albumTitle = AlbumPage.getTitle(response)
            ?: throw IllegalStateException("Missing album title for $browseId")
        val albumArtists = AlbumPage.getArtists(response)
        val albumYear = AlbumPage.getYear(response)
        val albumThumbnail = header?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
            ?: AlbumPage.getThumbnail(response).orEmpty()
        val album = AlbumItem(
            browseId = browseId, playlistId = playlistId, title = albumTitle,
            artists = albumArtists, year = albumYear, thumbnail = albumThumbnail, explicit = false,
        )
        val inlineSongs = AlbumPage.completeInlineSongs(response, album)
        AlbumPage(
            album = album,
            songs = if (!withSongs) emptyList() else inlineSongs ?: albumSongs(playlistId, album).getOrThrow(),
            otherVersions = twoColumn?.secondaryContents?.sectionListRenderer?.contents?.getOrNull(1)?.musicCarouselShelfRenderer?.contents
                ?.mapNotNull { it.musicTwoRowItemRenderer }
                ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                .orEmpty()
        )
    }

    suspend fun albumSongs(playlistId: String, album: AlbumItem? = null): Result<List<SongItem>> = runCatchingCancellable {
        var response = innerTube.browse(WEB_REMIX, "VL$playlistId").body<BrowseResponse>()
        val songs = response.contents?.twoColumnBrowseResultsRenderer
            ?.secondaryContents?.sectionListRenderer
            ?.contents?.firstOrNull()
            ?.musicPlaylistShelfRenderer?.contents?.getItems()
            ?.mapNotNull {
                AlbumPage.getSong(it, album)
            }.orEmpty()
            .toMutableList()
        var continuation = response.contents?.twoColumnBrowseResultsRenderer?.secondaryContents?.sectionListRenderer
            ?.contents?.firstOrNull()?.musicPlaylistShelfRenderer?.contents?.getContinuation()
        val seenContinuations = mutableSetOf<String>()
        var requestCount = 0
        val maxRequests = 50 // Prevent excessive API calls
        
        var consecutiveEmptyResponses = 0
        while (continuation != null && requestCount < maxRequests) {
            if (continuation in seenContinuations) {
                break
            }
            seenContinuations.add(continuation)
            requestCount++
            
            response = innerTube.browse(
                client = WEB_REMIX,
                continuation = continuation,
            ).body<BrowseResponse>()
            
            val newSongs = response.onResponseReceivedActions?.firstOrNull()?.appendContinuationItemsAction?.continuationItems?.getItems()?.mapNotNull {
                AlbumPage.getSong(it, album)
            }.orEmpty()
            
            if (newSongs.isEmpty()) {
                consecutiveEmptyResponses++
                if (consecutiveEmptyResponses >= 2) break
            } else {
                consecutiveEmptyResponses = 0
                songs += newSongs
            }
            
            continuation = response.continuationContents?.musicPlaylistShelfContinuation?.continuations?.getContinuation()
        }
        songs
    }

    suspend fun artist(browseId: String): Result<ArtistPage> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, browseId).body<BrowseResponse>()

        val page = ArtistPage(
            artist = ArtistItem(
                id = browseId,
                title = response.header?.musicImmersiveHeaderRenderer?.title?.runs?.firstOrNull()?.text
                    ?: response.header?.musicVisualHeaderRenderer?.title?.runs?.firstOrNull()?.text
                    ?: response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text!!,
                thumbnail = response.header?.musicImmersiveHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
                    ?: response.header?.musicVisualHeaderRenderer?.foregroundThumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
                    ?: response.header?.musicDetailHeaderRenderer?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl(),
                channelId = response.header?.musicImmersiveHeaderRenderer?.subscriptionButton?.subscribeButtonRenderer?.channelId,
                playEndpoint = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
                    ?.tabRenderer?.content?.sectionListRenderer?.contents?.firstOrNull()?.musicShelfRenderer
                    ?.contents?.firstOrNull()?.musicResponsiveListItemRenderer?.overlay?.musicItemThumbnailOverlayRenderer
                    ?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint,
                shuffleEndpoint = response.header?.musicImmersiveHeaderRenderer?.playButton?.buttonRenderer?.navigationEndpoint?.watchEndpoint
                    ?: response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer
                        ?.contents?.firstOrNull()?.musicShelfRenderer?.contents?.firstOrNull()?.musicResponsiveListItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                radioEndpoint = response.header?.musicImmersiveHeaderRenderer?.startRadioButton?.buttonRenderer?.navigationEndpoint?.watchEndpoint
            ),
            sections = (
                response.contents?.singleColumnBrowseResultsRenderer?.tabs
                    ?.firstNotNullOfOrNull { it.tabRenderer.content?.sectionListRenderer?.contents }
                    ?: response.contents?.twoColumnBrowseResultsRenderer?.tabs
                        ?.firstNotNullOfOrNull { it?.tabRenderer?.content?.sectionListRenderer?.contents }
                    ?: response.contents?.sectionListRenderer?.contents
                ).orEmpty().mapNotNull(ArtistPage::fromSectionListRendererContent),
            description = response.header?.musicImmersiveHeaderRenderer?.description?.runs?.firstOrNull()?.text
        )
        // Harvest only actual VIDEO shelves from this already-performed artist
        // browse. Playback can now recognize a clip directly from the page
        // without an extra query or another request to the artist endpoint.
        YouTubeMusicArtistVideoHints.remember(page)
        page
    }

    suspend fun artistItems(endpoint: BrowseEndpoint): Result<ArtistItemsPage> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, endpoint.browseId, endpoint.params).body<BrowseResponse>()
        // The catalog renderer is not guaranteed to be the first content block.
        // Artist release pages can use the two-column layout, a nested itemSection,
        // a carousel, a grid, or a responsive-list shelf.
        val sections = response.contents?.singleColumnBrowseResultsRenderer?.tabs
            ?.firstNotNullOfOrNull { it.tabRenderer.content?.sectionListRenderer?.contents }
            ?: response.contents?.twoColumnBrowseResultsRenderer?.tabs
                ?.firstNotNullOfOrNull { it?.tabRenderer?.content?.sectionListRenderer?.contents }
            ?: response.contents?.sectionListRenderer?.contents
            ?: emptyList()
        // Full-discography browse responses can contain several grids/shelves:
        // taking the FIRST matching renderer drops all subsequent official
        // releases (and reproduces the notorious 3-out-of-7 album problem).
        // Keep the whole requested catalog, not a single preview shelf.
        val allSections = sections.flatMap { section ->
            listOf(section) + section.itemSectionRenderer?.contents.orEmpty().map { nested ->
                section.copy(
                    gridRenderer = nested.gridRenderer,
                    musicShelfRenderer = nested.musicShelfRenderer,
                    musicCarouselShelfRenderer = null,
                    musicPlaylistShelfRenderer = null,
                )
            }
        }
        val grids = allSections.mapNotNull { it.gridRenderer }
        val carousels = allSections.mapNotNull { it.musicCarouselShelfRenderer }
        val playlistShelves = allSections.mapNotNull { it.musicPlaylistShelfRenderer }
        val musicShelves = allSections.mapNotNull { it.musicShelfRenderer }
        val title = grids.firstNotNullOfOrNull { it.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text }
            ?: carousels.firstNotNullOfOrNull { it.header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs?.firstOrNull()?.text }
            ?: response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text
            ?: musicShelves.firstNotNullOfOrNull { it.title?.runs?.firstOrNull()?.text }
            ?: ""
        val items = allSections.flatMap { block ->
            block.gridRenderer?.items?.mapNotNull {
                it.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer)
            }.orEmpty() +
                block.musicCarouselShelfRenderer?.contents?.mapNotNull {
                    it.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer)
                        ?: it.musicResponsiveListItemRenderer?.let(ArtistItemsPage::fromMusicResponsiveListItemRenderer)
                }.orEmpty() +
                (block.musicPlaylistShelfRenderer?.contents.orEmpty() +
                    block.musicShelfRenderer?.contents.orEmpty())
                    .getItems().mapNotNull(ArtistItemsPage::fromMusicResponsiveListItemRenderer)
        }
        ArtistItemsPage(
            title = title,
            items = items.distinctBy { item -> "${item::class.simpleName}:${item.id}" },
            continuation = grids.firstNotNullOfOrNull { it.continuations?.getContinuation() }
                ?: playlistShelves.firstNotNullOfOrNull { it.continuations?.getContinuation() ?: it.contents.getContinuation() }
                ?: musicShelves.firstNotNullOfOrNull { it.continuations?.getContinuation() ?: it.contents?.getContinuation() },
        )
    }

    suspend fun artistItemsContinuation(continuation: String): Result<ArtistItemsContinuationPage> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, continuation = continuation).body<BrowseResponse>()

        when {
            response.continuationContents?.sectionListContinuation != null -> {
                val section = response.continuationContents.sectionListContinuation
                val items = section.contents.flatMap { block ->
                    block.gridRenderer?.items?.mapNotNull {
                        it.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer)
                    } ?: block.musicCarouselShelfRenderer?.contents?.mapNotNull {
                        it.musicTwoRowItemRenderer?.let(ArtistItemsPage::fromMusicTwoRowItemRenderer)
                            ?: it.musicResponsiveListItemRenderer?.let(ArtistItemsPage::fromMusicResponsiveListItemRenderer)
                    } ?: (block.musicShelfRenderer?.contents ?: block.musicPlaylistShelfRenderer?.contents)
                        ?.getItems()?.mapNotNull {
                            ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                        }.orEmpty()
                }
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = section.continuations?.getContinuation(),
                )
            }

            response.continuationContents?.gridContinuation != null -> {
                val gridContinuation = response.continuationContents.gridContinuation
                val items = gridContinuation.items.mapNotNull {
                    it.musicTwoRowItemRenderer?.let { renderer ->
                        ArtistItemsPage.fromMusicTwoRowItemRenderer(renderer)
                    }
                }
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else gridContinuation.continuations?.getContinuation()
                )
            }

            response.continuationContents?.musicPlaylistShelfContinuation != null -> {
                val musicPlaylistShelfContinuation = response.continuationContents.musicPlaylistShelfContinuation
                val items = musicPlaylistShelfContinuation.contents.getItems().mapNotNull {
                    ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                }
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else musicPlaylistShelfContinuation.continuations?.getContinuation()
                )
            }

            else -> {
                val continuationItems = response.onResponseReceivedActions?.firstOrNull()
                    ?.appendContinuationItemsAction?.continuationItems
                val items = continuationItems?.getItems()?.mapNotNull {
                    ArtistItemsPage.fromMusicResponsiveListItemRenderer(it)
                } ?: emptyList()
                ArtistItemsContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else continuationItems?.getContinuation()
                )
            }
        }
    }

    suspend fun player(
        videoId: String,
        playlistId: String? = null,
        client: YouTubeClient,
        signatureTimestamp: Int? = null,
        poToken: String? = null
    ): Result<PlayerResponse> = runCatchingCancellable {

        val resolvedPoToken =
            authState.resolvePlayerPoToken(
                client = client,
                explicitPoToken = poToken,
            )

        innerTube.player(client, videoId, playlistId, signatureTimestamp, resolvedPoToken).body<PlayerResponse>()
    }

    suspend fun playlist(playlistId: String): Result<PlaylistPage> = runCatchingCancellable {
        // A playlist shared by another YouTube user may arrive in a
        // single-column renderer, with a musicDetailHeader and no custom
        // thumbnail. None of those presentation differences mean it has no
        // downloadable tracks.
        val normalizedId = playlistId.removePrefix("VL")
        val response = innerTube.browse(
            client = WEB_REMIX,
            browseId = "VL$normalizedId",
            setLogin = true,
        ).body<BrowseResponse>()
        val main = response.contents?.twoColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer
            ?: response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
                ?.tabRenderer?.content?.sectionListRenderer
        val mainSections = main?.contents.orEmpty()
        val secondary = response.contents?.twoColumnBrowseResultsRenderer?.secondaryContents
            ?.sectionListRenderer
        val secondarySections = secondary?.contents.orEmpty()
        val header = (mainSections + secondarySections)
            .firstNotNullOfOrNull { section ->
                section.musicResponsiveHeaderRenderer
                    ?: section.musicEditablePlaylistDetailHeaderRenderer?.header?.musicResponsiveHeaderRenderer
            }
        val fallbackHeader = response.header?.musicDetailHeaderRenderer
            ?: response.header?.musicEditablePlaylistDetailHeaderRenderer?.header?.musicDetailHeaderRenderer
        val title = header?.title?.runs?.firstOrNull()?.text
            ?: fallbackHeader?.title?.runs?.firstOrNull()?.text
            ?: response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text
            ?: throw IllegalStateException("PLAYLIST_PRIVATE")
        val playlistShelf = (secondarySections + mainSections)
            .firstNotNullOfOrNull { it.musicPlaylistShelfRenderer }
        val musicShelf = if (playlistShelf == null) {
            (secondarySections + mainSections).firstNotNullOfOrNull { it.musicShelfRenderer }
        } else null
        val tracks = playlistShelf?.contents?.getItems()
            ?: musicShelf?.contents?.getItems().orEmpty()
        val thumbnail = header?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
            ?: fallbackHeader?.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl()
            ?: response.header?.musicHeaderRenderer?.thumbnail?.thumbnails?.lastOrNull()?.url
        val editable = (mainSections + secondarySections)
            .any { it.musicEditablePlaylistDetailHeaderRenderer != null }
        PlaylistPage(
            playlist = PlaylistItem(
                id = normalizedId,
                title = title,
                author = header?.straplineTextOne?.runs?.firstOrNull()?.let {
                    Artist(name = it.text, id = it.navigationEndpoint?.browseEndpoint?.browseId)
                },
                songCountText = header?.secondSubtitle?.runs?.firstOrNull()?.text,
                thumbnail = thumbnail?.toHighResThumbnail(),
                playEndpoint = null,
                shuffleEndpoint = header?.buttons?.lastOrNull()?.menuRenderer?.items
                    ?.firstOrNull()?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                radioEndpoint = header?.buttons?.getOrNull(2)?.menuRenderer?.items
                    ?.find { it.menuNavigationItemRenderer?.icon?.iconType == "MIX" }
                    ?.menuNavigationItemRenderer?.navigationEndpoint?.watchPlaylistEndpoint,
                isEditable = editable,
            ),
            songs = tracks.mapNotNull { PlaylistPage.fromMusicResponsiveListItemRenderer(it) },
            songsContinuation = playlistShelf?.contents?.getContinuation()
                ?: playlistShelf?.continuations?.getContinuation()
                ?: musicShelf?.contents?.getContinuation()
                ?: musicShelf?.continuations?.getContinuation()
                ?: secondary?.continuations?.getContinuation()
                ?: main?.continuations?.getContinuation(),
            continuation = secondary?.continuations?.getContinuation()
                ?: main?.continuations?.getContinuation(),
        )
    }


    suspend fun playlistContinuation(continuation: String): Result<PlaylistContinuationPage> = runCatchingCancellable {
        val response = innerTube.browse(
            client = WEB_REMIX,
            continuation = continuation,
            browseId = "",
            setLogin = true
        ).body<BrowseResponse>()

        val mainContents: List<MusicShelfRenderer.Content> = buildList {
            response.continuationContents?.sectionListContinuation?.contents
                .orEmpty()
                .forEach { sectionContent ->
                    addAll(sectionContent.musicPlaylistShelfRenderer?.contents.orEmpty())
                }
        }

        val appendedContents = response.onResponseReceivedActions
            ?.firstOrNull()
            ?.appendContinuationItemsAction
            ?.continuationItems
            .orEmpty()

        val directShelfContents = response.continuationContents
            ?.musicPlaylistShelfContinuation?.contents.orEmpty() +
            response.continuationContents?.musicShelfContinuation?.contents.orEmpty()
        val allContents = mainContents + directShelfContents + appendedContents

        val songs = allContents
            .mapNotNull(MusicShelfRenderer.Content::musicResponsiveListItemRenderer)
            .mapNotNull(PlaylistPage::fromMusicResponsiveListItemRenderer)
            .distinctBy { it.id }

        val nextContinuation = if (songs.isEmpty()) null else {
            response.continuationContents
                ?.sectionListContinuation
                ?.continuations
                ?.getContinuation()
                ?: response.continuationContents
                    ?.musicPlaylistShelfContinuation
                    ?.continuations
                    ?.getContinuation()
                ?: response.continuationContents
                    ?.musicShelfContinuation
                    ?.continuations
                    ?.getContinuation()
                ?: response.onResponseReceivedActions
                    ?.firstOrNull()
                    ?.appendContinuationItemsAction
                    ?.continuationItems
                    ?.getContinuation()
        }

        PlaylistContinuationPage(
            songs = songs,
            continuation = nextContinuation
        )
    }

    suspend fun home(continuation: String? = null): Result<HomePage> = runCatchingCancellable {
        if (continuation != null) {
            return@runCatchingCancellable homeContinuation(continuation).getOrThrow()
        }

        val response = innerTube.browse(
            WEB_REMIX,
            browseId = "FEmusic_home",
            setLogin = true,
        ).body<BrowseResponse>()
        val continuation = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer?.continuations?.getContinuation()
        val sectionListRender = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer
        // Missing renderer is a valid empty response, not a reason to crash Home.
        val sections = sectionListRender?.contents.orEmpty()
            .mapNotNull { it.musicCarouselShelfRenderer }
            .mapNotNull {
                HomePage.Section.fromMusicCarouselShelfRenderer(it)
            }.toMutableList()
        HomePage(sections, continuation)
    }

    private suspend fun homeContinuation(continuation: String): Result<HomePage> = runCatchingCancellable {
        val response =
            innerTube.browse(WEB_REMIX, continuation = continuation, setLogin = true).body<BrowseResponse>()
        val sections = response.continuationContents?.sectionListContinuation?.contents
            ?.mapNotNull { it.musicCarouselShelfRenderer }
            ?.mapNotNull {
                HomePage.Section.fromMusicCarouselShelfRenderer(it)
            }.orEmpty()
        val nextContinuation = if (sections.isEmpty()) null else {
            response.continuationContents?.sectionListContinuation?.continuations?.getContinuation()
        }
        HomePage(
            sections = sections,
            continuation = nextContinuation
        )
    }

    suspend fun explore(): Result<ExplorePage> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_explore", setLogin = true).body<BrowseResponse>()
        ExplorePage(
            newReleaseAlbums = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents?.find {
                it.musicCarouselShelfRenderer?.header?.musicCarouselShelfBasicHeaderRenderer?.moreContentButton?.buttonRenderer?.navigationEndpoint?.browseEndpoint?.browseId == "FEmusic_new_releases_albums"
            }?.musicCarouselShelfRenderer?.contents
                ?.mapNotNull { it.musicTwoRowItemRenderer }
                ?.mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer).orEmpty(),
            moodAndGenres = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents?.find {
                it.musicCarouselShelfRenderer?.header?.musicCarouselShelfBasicHeaderRenderer?.moreContentButton?.buttonRenderer?.navigationEndpoint?.browseEndpoint?.browseId == "FEmusic_moods_and_genres"
            }?.musicCarouselShelfRenderer?.contents
                ?.mapNotNull { it.musicNavigationButtonRenderer }
                ?.mapNotNull(MoodAndGenres.Companion::fromMusicNavigationButtonRenderer)
                .orEmpty()
        )
    }

    suspend fun newReleaseAlbums(): Result<List<AlbumItem>> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_new_releases_albums", setLogin = true).body<BrowseResponse>()
        val contents =
            response.contents
                ?.singleColumnBrowseResultsRenderer
                ?.tabs
                ?.firstOrNull()
                ?.tabRenderer
                ?.content
                ?.sectionListRenderer
                ?.contents
                .orEmpty()

        contents
            .asSequence()
            .flatMap { content ->
                when {
                    content.gridRenderer?.items != null -> {
                        content.gridRenderer.items
                            .asSequence()
                            .mapNotNull { it.musicTwoRowItemRenderer }
                            .mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                    }

                    content.musicCarouselShelfRenderer?.contents != null -> {
                        content.musicCarouselShelfRenderer.contents
                            .asSequence()
                            .mapNotNull { it.musicTwoRowItemRenderer }
                            .mapNotNull(NewReleaseAlbumPage::fromMusicTwoRowItemRenderer)
                    }

                    else -> emptySequence()
                }
            }
            .toList()
    }

    suspend fun moodAndGenres(): Result<List<MoodAndGenres>> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, browseId = "FEmusic_moods_and_genres").body<BrowseResponse>()
        response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents!!
            .mapNotNull(MoodAndGenres.Companion::fromSectionListRendererContent)
    }

    suspend fun browse(browseId: String, params: String?): Result<BrowseResult> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, browseId = browseId, params = params).body<BrowseResponse>()
        BrowseResult(
            title = response.header?.musicHeaderRenderer?.title?.runs?.firstOrNull()?.text,
            items = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()?.tabRenderer?.content?.sectionListRenderer?.contents?.mapNotNull { content ->
                when {
                    content.gridRenderer != null -> {
                        BrowseResult.Item(
                            title = content.gridRenderer.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text,
                            items = content.gridRenderer.items
                                .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                                .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer)
                        )
                    }

                    content.musicCarouselShelfRenderer != null -> {
                        BrowseResult.Item(
                            title = content.musicCarouselShelfRenderer.header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs?.firstOrNull()?.text,
                            items = content.musicCarouselShelfRenderer.contents
                                .mapNotNull(MusicCarouselShelfRenderer.Content::musicTwoRowItemRenderer)
                                .mapNotNull(RelatedPage.Companion::fromMusicTwoRowItemRenderer)
                        )
                    }

                    else -> null
                }
            }.orEmpty()
        )
    }

    suspend fun library(browseId: String, tabIndex: Int = 0) = runCatchingCancellable {
        val response = innerTube.browse(
            client = WEB_REMIX,
            browseId = browseId,
            setLogin = true
        ).body<BrowseResponse>()

        val tabs = response.contents?.singleColumnBrowseResultsRenderer?.tabs

        val contents = if (tabs != null && tabIndex >= 0 && tabIndex < tabs.size) {
            tabs[tabIndex].tabRenderer.content?.sectionListRenderer?.contents?.firstOrNull()
        } else {
            null
        }

        when {
            contents?.gridRenderer != null -> {
                LibraryPage(
                    items = contents.gridRenderer.items.orEmpty()
                        .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                        .mapNotNull { LibraryPage.fromMusicTwoRowItemRenderer(it) },
                    continuation = contents.gridRenderer.continuations?.getContinuation()
                )
            }

            contents?.musicShelfRenderer?.contents != null -> {
                LibraryPage(
                    items = contents.musicShelfRenderer.contents
                        .mapNotNull(MusicShelfRenderer.Content::musicResponsiveListItemRenderer)
                        .mapNotNull { LibraryPage.fromMusicResponsiveListItemRenderer(it) },
                    continuation = contents.musicShelfRenderer.continuations?.getContinuation()
                )
            }

            else -> {
                LibraryPage(
                    items = emptyList(),
                    continuation = null
                )
            }
        }
    }

    suspend fun libraryContinuation(continuation: String) = runCatchingCancellable {
        val response = innerTube.browse(
            client = WEB_REMIX,
            continuation = continuation,
            setLogin = true
        ).body<BrowseResponse>()

        val contents = response.continuationContents

        when {
            contents?.gridContinuation != null -> {
                val items = contents.gridContinuation.items
                    .mapNotNull(GridRenderer.Item::musicTwoRowItemRenderer)
                    .mapNotNull { LibraryPage.fromMusicTwoRowItemRenderer(it) }
                LibraryContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else contents.gridContinuation.continuations?.getContinuation()
                )
            }

            contents?.musicShelfContinuation?.contents != null -> {
                val items = contents.musicShelfContinuation.contents
                    .mapNotNull(MusicShelfRenderer.Content::musicResponsiveListItemRenderer)
                    .mapNotNull { LibraryPage.fromMusicResponsiveListItemRenderer(it) }
                LibraryContinuationPage(
                    items = items,
                    continuation = if (items.isEmpty()) null else contents.musicShelfContinuation.continuations?.getContinuation()
                )
            }

            else -> {
                LibraryContinuationPage(
                    items = emptyList(),
                    continuation = null
                )
            }
        }
    }

    suspend fun libraryRecentActivity(): Result<LibraryPage> = runCatchingCancellable {
        val continuation = LibraryFilter.FILTER_RECENT_ACTIVITY.value

        val response = innerTube.browse(
            client = WEB_REMIX,
            continuation = continuation,
            setLogin = true
        ).body<BrowseResponse>()

        val gridItems = response.continuationContents?.sectionListContinuation?.contents?.firstOrNull()
            ?.gridRenderer?.items
        
        if (gridItems == null) {
            return@runCatchingCancellable LibraryPage(
                items = emptyList(),
                continuation = null
            )
        }
        
        val items = gridItems.mapNotNull {
            it.musicTwoRowItemRenderer?.let { renderer ->
                LibraryPage.fromMusicTwoRowItemRenderer(renderer)
            }
        }.toMutableList()

        /*
         * We need to fetch the artist page when accessing the library because it allows to have
         * a proper playEndpoint, which is needed to correctly report the playing indicator in
         * the home page.
         *
         * Despite this, we need to use the old thumbnail because it's the proper format for a
         * square picture, which is what we need.
         */
        items.forEachIndexed { index, item ->
            if (item is ArtistItem) {
                artist(item.id).getOrNull()?.artist?.let { fetchedArtist ->
                    items[index] = fetchedArtist.copy(thumbnail = item.thumbnail)
                }
            }
        }

        LibraryPage(
            items = items,
            continuation = null
        )
    }

    suspend fun getChartsPage(continuation: String? = null): Result<ChartsPage> = runCatchingCancellable {
        val response = innerTube.browse(
            client = WEB_REMIX,
            browseId = "FEmusic_charts",
            params = "ggMGCgQIgAQ%3D",
            continuation = continuation
        ).body<BrowseResponse>()

        val sections = mutableListOf<ChartsPage.ChartSection>()
    
        response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
            ?.tabRenderer?.content?.sectionListRenderer?.contents?.forEach { content ->
            
                content.musicCarouselShelfRenderer?.let { renderer ->
                    val title = renderer.header?.musicCarouselShelfBasicHeaderRenderer?.title?.runs?.firstOrNull()?.text
                        ?: return@forEach
                
                    val items = renderer.contents.mapNotNull { item ->
                        when {
                            item.musicResponsiveListItemRenderer != null ->
                                convertToChartItem(item.musicResponsiveListItemRenderer)
                            item.musicTwoRowItemRenderer != null -> 
                                convertMusicTwoRowItem(item.musicTwoRowItemRenderer)
                            else -> null
                        }
                    }.filterNotNull()
                
                    if (items.isNotEmpty()) {
                        sections.add(
                            ChartsPage.ChartSection(
                                title = title,
                                items = items,
                                chartType = determineChartType(title)
                            )
                        )
                    }
                }
            
                content.gridRenderer?.let { renderer ->
                    val title = renderer.header?.gridHeaderRenderer?.title?.runs?.firstOrNull()?.text
                        ?: return@let
                
                    val items = renderer.items.mapNotNull { item ->
                        item.musicTwoRowItemRenderer?.let { renderer ->
                            convertMusicTwoRowItem(renderer)
                        }
                    }.filterNotNull()
                
                    if (items.isNotEmpty()) {
                        sections.add(
                            ChartsPage.ChartSection(
                                title = title,
                                items = items,
                                chartType = ChartsPage.ChartType.NEW_RELEASES
                            )
                        )
                    }
                }
            }

        ChartsPage(
            sections = sections,
            continuation = response.continuationContents?.sectionListContinuation?.continuations?.getContinuation()
        )
    }

    private fun determineChartType(title: String): ChartsPage.ChartType {
        return when {
            title.contains("Trending", ignoreCase = true) -> ChartsPage.ChartType.TRENDING
            title.contains("Top", ignoreCase = true) -> ChartsPage.ChartType.TOP
            else -> ChartsPage.ChartType.GENRE
        }
    }

    private fun convertToChartItem(renderer: MusicResponsiveListItemRenderer): YTItem? {
        return try {
            when {
                renderer.flexColumns.size >= 3 && renderer.playlistItemData?.videoId != null -> {
                    val firstColumn = renderer.flexColumns.getOrNull(0)
                        ?.musicResponsiveListItemFlexColumnRenderer
                        ?.text ?: return null
                
                    val secondColumn = renderer.flexColumns.getOrNull(1)
                        ?.musicResponsiveListItemFlexColumnRenderer
                        ?.text ?: return null

                    val titleRun = firstColumn.runs?.firstOrNull() ?: return null
                    val title = titleRun.text.takeIf { it.isNotBlank() } ?: return null

                    val artists = PageHelper.extractArtists(secondColumn.runs)

                    val thirdColumn = renderer.flexColumns.getOrNull(2)
                        ?.musicResponsiveListItemFlexColumnRenderer
                        ?.text

                    SongItem(
                        id = renderer.playlistItemData.videoId,
                        title = title,
                        artists = artists,
                        thumbnail = renderer.thumbnail?.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                        explicit = renderer.badges?.any { 
                            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE" 
                        } == true,
                        chartPosition = thirdColumn?.runs?.firstOrNull()?.text?.toIntOrNull(),
                        chartChange = thirdColumn?.runs?.getOrNull(1)?.text
                    )
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun convertMusicTwoRowItem(renderer: MusicTwoRowItemRenderer): YTItem? {
        return try {
            when {
                renderer.isSong -> {
                    val subtitle = renderer.subtitle?.runs ?: return null
                    val artistRuns = subtitle.splitBySeparator().firstOrNull()
                    SongItem(
                        id = renderer.navigationEndpoint.watchEndpoint?.videoId ?: return null,
                        title = renderer.title.runs?.firstOrNull()?.text ?: return null,
                        artists = PageHelper.extractArtists(artistRuns),
                        thumbnail = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                        explicit = renderer.subtitleBadges?.any {
                            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                        } == true
                    )
                }
                renderer.isAlbum -> {
                    AlbumItem(
                        browseId = renderer.navigationEndpoint.browseEndpoint?.browseId ?: return null,
                        playlistId = renderer.thumbnailOverlay?.musicItemThumbnailOverlayRenderer?.content
                            ?.musicPlayButtonRenderer?.playNavigationEndpoint
                            ?.watchPlaylistEndpoint?.playlistId ?: return null,
                        title = renderer.title.runs?.firstOrNull()?.text ?: return null,
                        artists = renderer.subtitle?.runs?.oddElements()?.drop(1)?.mapNotNull {
                            it.navigationEndpoint?.browseEndpoint?.browseId?.let { id ->
                                Artist(name = it.text, id = id)
                            }
                        },
                        year = renderer.subtitle?.runs?.lastOrNull()?.text?.toIntOrNull(),
                        thumbnail = renderer.thumbnailRenderer.musicThumbnailRenderer?.getThumbnailUrl() ?: return null,
                        explicit = renderer.subtitleBadges?.any {
                            it.musicInlineBadgeRenderer?.icon?.iconType == "MUSIC_EXPLICIT_BADGE"
                        } == true
                    )
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    suspend fun musicHistory() = runCatchingCancellable {
        val response = innerTube.browse(
            client = WEB_REMIX,
            browseId = "FEmusic_history",
            setLogin = true
        ).body<BrowseResponse>()

        HistoryPage(
            sections = response.contents?.singleColumnBrowseResultsRenderer?.tabs?.firstOrNull()
                ?.tabRenderer?.content?.sectionListRenderer?.contents
                ?.mapNotNull {
                    it.musicShelfRenderer?.let { musicShelfRenderer ->
                        HistoryPage.fromMusicShelfRenderer(musicShelfRenderer)
                    }
                }
        )
    }

    suspend fun likeVideo(videoId: String, like: Boolean) = runCatchingCancellable {
        if (like)
            innerTube.likeVideo(WEB_REMIX, videoId)
        else
            innerTube.unlikeVideo(WEB_REMIX, videoId)
    }

    suspend fun likePlaylist(playlistId: String, like: Boolean) = runCatchingCancellable {
        if (like)
            innerTube.likePlaylist(WEB_REMIX, playlistId)
        else
            innerTube.unlikePlaylist(WEB_REMIX, playlistId)
    }

    suspend fun subscribeChannel(channelId: String, subscribe: Boolean) = runCatchingCancellable {
        if (subscribe)
            innerTube.subscribeChannel(WEB_REMIX, channelId)
        else
            innerTube.unsubscribeChannel(WEB_REMIX, channelId)
    }

    suspend fun getChannelId(browseId: String): String {
        artist(browseId).onSuccess {
            return it.artist.channelId ?: ""
        }
        return ""
    }

    suspend fun addToPlaylist(playlistId: String, videoId: String) = runCatchingCancellable {
        innerTube.addToPlaylist(WEB_REMIX, playlistId, videoId)
    }

    suspend fun addPlaylistToPlaylist(playlistId: String, addPlaylistId: String) = runCatchingCancellable {
        innerTube.addPlaylistToPlaylist(WEB_REMIX, playlistId, addPlaylistId)
    }

    suspend fun removeFromPlaylist(playlistId: String, videoId: String, setVideoId: String) = runCatchingCancellable {
        innerTube.removeFromPlaylist(WEB_REMIX, playlistId, videoId, setVideoId)
    }

    suspend fun moveSongPlaylist(playlistId: String, setVideoId: String, successorSetVideoId: String?) = runCatchingCancellable {
        innerTube.moveSongPlaylist(WEB_REMIX, playlistId, setVideoId, successorSetVideoId)
    }

    suspend fun createPlaylist(title: String) = runCatchingCancellable {
        innerTube.createPlaylist(WEB_REMIX, title).body<CreatePlaylistResponse>().playlistId
    }

    suspend fun renamePlaylist(playlistId: String, name: String) = runCatchingCancellable {
        innerTube.renamePlaylist(WEB_REMIX, playlistId, name)
    }

    suspend fun deletePlaylist(playlistId: String) = runCatchingCancellable {
        innerTube.deletePlaylist(WEB_REMIX, playlistId)
    }

    suspend fun registerPlayback(playlistId: String? = null, playbackTracking: String) = runCatchingCancellable {
        val cpn = (1..16).map {
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"[kotlin.random.Random.Default.nextInt(0, 64)]
        }.joinToString("")

        val playbackUrl = playbackTracking.replace(
            "https://s.youtube.com",
            "https://music.youtube.com",
        )

        innerTube.registerPlayback(
            url = playbackUrl,
            playlistId = playlistId,
            cpn = cpn,
            poToken = authState.resolveGvsPoToken()
        )
    }


    suspend fun next(endpoint: WatchEndpoint, continuation: String? = null): Result<NextResult> =
        nextInternal(endpoint, continuation, allowAutomixExpansion = true)

    private suspend fun nextInternal(
        endpoint: WatchEndpoint,
        continuation: String?,
        allowAutomixExpansion: Boolean,
    ): Result<NextResult> = runCatchingCancellable {
        val response = innerTube.next(
            WEB_REMIX,
            endpoint.videoId,
            endpoint.playlistId,
            endpoint.playlistSetVideoId,
            endpoint.index,
            endpoint.params,
            continuation).body<NextResponse>()
        if (continuation == null) endpoint.videoId?.let { sourceId ->
            YouTubeMusicVideoLinkResolver.rememberQueueCounterpart(sourceId, response)
        }
        val result = NextPage.fromResponse(response, endpoint)
        val preview = NextPage.playlistPanel(response)?.contents?.lastOrNull()
            ?.automixPreviewVideoRenderer?.content?.automixPlaylistVideoRenderer
            ?.navigationEndpoint?.watchPlaylistEndpoint
        // A preview is optional, not an unbounded chain of watch-next calls.
        // Keep the original queue when the preview is missing or unavailable.
        if (allowAutomixExpansion && preview != null && preview != endpoint) {
            val expanded = nextInternal(preview, null, allowAutomixExpansion = false).getOrNull()
            if (expanded != null && expanded.items.isNotEmpty()) {
                return@runCatchingCancellable result.copy(
                    items = (result.items + expanded.items).distinctBy { it.id },
                    continuation = expanded.continuation,
                    endpoint = preview,
                    currentIndex = result.currentIndex?.let { index ->
                        result.items.getOrNull(index)?.id?.let { id ->
                            (result.items + expanded.items).distinctBy { it.id }.indexOfFirst { it.id == id }
                                .takeIf { it >= 0 }
                        }
                    },
                )
            }
        }
        result
    }

    /**
     * YouTube Music's Android browse response includes line-aligned timing
     * data absent from the WEB_REMIX plain-text description. Metrolist 14
     * reads this exact timedLyricsData contract. Keep this request separate
     * from playback clients; no tokens or player clients are cycled here.
     */
    suspend fun synchronizedLyrics(videoId: String): Result<String?> = runCatchingCancellable {
        require(videoId.matches(Regex("[A-Za-z0-9_-]{11}"))) { "Invalid video id" }
        val nextResponse = innerTube.next(
            WEB_REMIX, videoId, playlistId = null, playlistSetVideoId = null,
            index = null, params = null, continuation = null,
        ).bodyAsText()
        val browseId = YouTubeMusicTimedLyrics.findLyricsBrowseId(
            Json.parseToJsonElement(nextResponse),
        ) ?: return@runCatchingCancellable null
        val client = YouTubeClient.ANDROID_MUSIC.copy(
            clientVersion = "8.25.52",
            userAgent = "com.google.android.apps.youtube.music/8.25.52 (Linux; U; Android 14) gzip",
            androidSdkVersion = "34",
            osVersion = "14",
        )
        val timedResponse = innerTube.browse(client, browseId = browseId).bodyAsText()
        YouTubeMusicTimedLyrics.toSynchronizedLrc(Json.parseToJsonElement(timedResponse))
    }

    suspend fun lyrics(endpoint: BrowseEndpoint): Result<String?> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, endpoint.browseId, endpoint.params).body<BrowseResponse>()
        response.contents?.sectionListRenderer?.contents?.firstOrNull()?.musicDescriptionShelfRenderer?.description?.runs?.firstOrNull()?.text
    }

    suspend fun related(endpoint: BrowseEndpoint): Result<RelatedPage> = runCatchingCancellable {
        val response = innerTube.browse(WEB_REMIX, endpoint.browseId).body<BrowseResponse>()
        val songs = mutableListOf<SongItem>()
        val albums = mutableListOf<AlbumItem>()
        val artists = mutableListOf<ArtistItem>()
        val playlists = mutableListOf<PlaylistItem>()
        response.contents?.sectionListRenderer?.contents?.forEach { sectionContent ->
            sectionContent.musicCarouselShelfRenderer?.contents?.forEach { content ->
                when (val item = content.musicResponsiveListItemRenderer?.let(RelatedPage.Companion::fromMusicResponsiveListItemRenderer)
                    ?: content.musicTwoRowItemRenderer?.let(RelatedPage.Companion::fromMusicTwoRowItemRenderer)) {
                    is SongItem -> if (content.musicResponsiveListItemRenderer?.overlay
                            ?.musicItemThumbnailOverlayRenderer?.content
                            ?.musicPlayButtonRenderer?.playNavigationEndpoint
                            ?.watchEndpoint?.watchEndpointMusicSupportedConfigs
                            ?.watchEndpointMusicConfig?.musicVideoType == MUSIC_VIDEO_TYPE_ATV
                    ) songs.add(item)

                    is AlbumItem -> albums.add(item)
                    is ArtistItem -> artists.add(item)
                    is PlaylistItem -> playlists.add(item)
                    null -> {}
                }
            }
        }
        RelatedPage(songs, albums, artists, playlists)
    }

    suspend fun queue(videoIds: List<String>? = null, playlistId: String? = null): Result<List<SongItem>> = runCatchingCancellable {
        if (videoIds != null) {
            assert(videoIds.size <= MAX_GET_QUEUE_SIZE) // Max video limit
        }
        innerTube.getQueue(WEB_REMIX, videoIds, playlistId).body<GetQueueResponse>().queueDatas
            .mapNotNull {
                it.content.playlistPanelVideoRenderer?.let { renderer ->
                    NextPage.fromPlaylistPanelVideoRenderer(renderer)
                }
            }
    }

    suspend fun transcript(videoId: String): Result<String> = runCatchingCancellable {
        val response = innerTube.getTranscript(WEB, videoId).body<GetTranscriptResponse>()
        response.actions?.firstOrNull()?.updateEngagementPanelAction?.content?.transcriptRenderer?.body?.transcriptBodyRenderer?.cueGroups?.joinToString(separator = "\n") { group ->
            val time = group.transcriptCueGroupRenderer.cues[0].transcriptCueRenderer.startOffsetMs
            val text = group.transcriptCueGroupRenderer.cues[0].transcriptCueRenderer.cue.simpleText
                .trim('♪')
                .trim(' ')
            "[%02d:%02d.%03d]$text".format(time / 60000, (time / 1000) % 60, time % 1000)
        }!!
    }

    suspend fun visitorData(): Result<String> = runCatchingCancellable {
        Json.parseToJsonElement(innerTube.getSwJsData().bodyAsText().substring(5))
            .jsonArray[0]
            .jsonArray[2]
            .jsonArray.first {
                (it as? JsonPrimitive)?.contentOrNull?.let { candidate ->
                    VISITOR_DATA_REGEX.containsMatchIn(candidate)
                } ?: false
            }
            .jsonPrimitive.content
    }

    suspend fun accountInfo(): Result<AccountInfo> = runCatchingCancellable {
        val response = innerTube.accountMenu(WEB_REMIX).body<AccountMenuResponse>()
        val accountInfo = response.actions.firstOrNull()
            ?.openPopupAction?.popup?.multiPageMenuRenderer
            ?.header?.activeAccountHeaderRenderer
            ?.toAccountInfo()
        accountInfo ?: throw IllegalStateException("Failed to get account info - user may not be logged in")
    }

    suspend fun getMediaInfo(videoId: String): Result<MediaInfo> = runCatchingCancellable {
        return innerTube.getMediaInfo(videoId)
    }

    @JvmInline
    value class SearchFilter(val value: String) {
        companion object {
            val FILTER_SONG = SearchFilter("EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D")
            val FILTER_VIDEO = SearchFilter("EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D")
            // YouTube's Episodes filter, also used by GPL-3.0 Metrolist (Models.kt).
            val FILTER_EPISODE = SearchFilter("EgWKAQJIAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ALBUM = SearchFilter("EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_ARTIST = SearchFilter("EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D")
            val FILTER_FEATURED_PLAYLIST = SearchFilter("EgeKAQQoADgBagwQDhAKEAMQBRAJEAQ%3D")
            val FILTER_COMMUNITY_PLAYLIST = SearchFilter("EgeKAQQoAEABagoQAxAEEAoQCRAF")
        }
    }

    @JvmInline
    value class LibraryFilter(val value: String) {
        companion object {
            val FILTER_RECENT_ACTIVITY = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpYnJhcnlfbGFuZGluZxoQZ2dNR0tnUUlCaEFCb0FZQg%3D%3D")
            val FILTER_RECENTLY_PLAYED = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpYnJhcnlfbGFuZGluZxoQZ2dNR0tnUUlCUkFCb0FZQg%3D%3D")
            val FILTER_PLAYLISTS_ALPHABETICAL = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpa2VkX3BsYXlsaXN0cxoQZ2dNR0tnUUlBUkFBb0FZQg%3D%3D")
            val FILTER_PLAYLISTS_RECENTLY_SAVED = LibraryFilter("4qmFsgIrEhdGRW11c2ljX2xpa2VkX3BsYXlsaXN0cxoQZ2dNR0tnUUlBQkFCb0FZQg%3D%3D")
        }
    }

    const val MAX_GET_QUEUE_SIZE = 1000

    private val VISITOR_DATA_REGEX = Regex("^Cg[t|s]")
}

fun String.toHighResThumbnail(): String {
    if (this.contains("=")) {
        return this.substringBefore("=") + "=w540-h540-l90-rj"
    }
    if (this.contains("hqdefault.jpg")) {
        return this.replace("hqdefault.jpg", "maxresdefault.jpg")
    }

    return this
}

/** Cancellation must not become an ordinary empty recommendation result. */
internal inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try { Result.success(block()) }
    catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
    catch (failure: Exception) { Result.failure(failure) }
