/*
 * Velune Project Original (2026)
 * Kòi Natsuko (github.com/koiverse)
 * Licensed Under GPL-3.0 | see git history for contributors
 */



package com.nikhil.yt.innertube

import com.nikhil.yt.innertube.models.MediaInfo
import com.nikhil.yt.innertube.models.WatchEndpoint
import com.nikhil.yt.innertube.models.ReturnYouTubeDislikeResponse
import com.nikhil.yt.innertube.models.YouTubeClient
import com.nikhil.yt.innertube.models.YouTubeLocale
import com.nikhil.yt.innertube.models.body.*
import com.nikhil.yt.innertube.models.response.NextResponse
import com.nikhil.yt.innertube.utils.parseCookieString
import com.nikhil.yt.innertube.utils.sha1
import io.ktor.client.*
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.compression.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.ExperimentalSerializationApi
import java.net.Proxy
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import javax.net.ssl.SSLException
import java.net.ProtocolException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

internal data class PlayerRequestProfile(
    val endpoint: String,
    val origin: String,
    val referer: String,
)

internal fun resolvePlayerRequestProfile(client: YouTubeClient): PlayerRequestProfile {
    val usesYouTubeMusic =
        client.clientName.equals("WEB_REMIX", ignoreCase = true) ||
            client.clientName.equals("ANDROID_MUSIC", ignoreCase = true) ||
            client.clientName.equals("IOS_MUSIC", ignoreCase = true)
    val origin =
        if (usesYouTubeMusic) {
            YouTubeClient.ORIGIN_YOUTUBE_MUSIC
        } else {
            YouTubeClient.ORIGIN_YOUTUBE
        }
    val referer =
        when {
            client.clientName.equals("TVHTML5", ignoreCase = true) ->
                YouTubeClient.REFERER_YOUTUBE_TV
            client.isEmbedded -> YouTubeClient.THIRD_PARTY_EMBED_URL
            usesYouTubeMusic -> YouTubeClient.REFERER_YOUTUBE_MUSIC
            else -> "${YouTubeClient.ORIGIN_YOUTUBE}/"
        }
    return PlayerRequestProfile(
        endpoint = "$origin/youtubei/v1/player",
        origin = origin,
        referer = referer,
    )
}

/**
 * Provide access to InnerTube endpoints.
 * For making HTTP requests, not parsing response.
 */
@OptIn(ExperimentalEncodingApi::class)
class InnerTube(injectedClient: HttpClient? = null) {
    private data class CachedPlayerBootstrap(
        val value: PlayerBootstrapConfig,
        val expiresAtMs: Long,
    )

    private companion object {
        const val PLAYER_BOOTSTRAP_TTL_MS = 30 * 60 * 1000L
        const val PLAYER_BOOTSTRAP_MISS_TTL_MS = 2 * 60 * 1000L
    }

    private var httpClient = injectedClient ?: createClient()
    private val playerBootstrapCache =
        ConcurrentHashMap<String, CachedPlayerBootstrap>()
    private val playerBootstrapMutex = Mutex()

    var locale = YouTubeLocale(
        gl = Locale.getDefault().country,
        hl = Locale.getDefault().toLanguageTag()
    )

    private val auth = MutableStateFlow(PlaybackAuthState.EMPTY)
    val authStates = auth.asStateFlow()

    var authState: PlaybackAuthState
        get() = auth.value
        set(value) { auth.value = value }

    fun updateAuthState(update: (PlaybackAuthState) -> PlaybackAuthState) {
        auth.update(update)
    }

    // We map the old variables to the new state so you don't have to rewrite the rest of the file!
    val visitorData: String? get() = authState.visitorData
    val dataSyncId: String? get() = authState.dataSyncId
    val cookie: String? get() = authState.cookie

    var proxy: Proxy? = null
        set(value) {
            field = value
            httpClient.close()
            httpClient = createClient()
        }

    var useLoginForBrowse: Boolean = false


    @OptIn(ExperimentalSerializationApi::class)
    private fun createClient() = HttpClient(OkHttp) {
        expectSuccess = true
        engine { config { retryOnConnectionFailure(false) } }

        install(ContentNegotiation) {
            json(PlayerRequestJson)
        }

        install(ContentEncoding) {
            gzip(0.9F)
            deflate(0.8F)
        }

        install(HttpTimeout) {
            requestTimeoutMillis = 15000
            connectTimeoutMillis = 10000
            socketTimeoutMillis = 15000
        }

        if (proxy != null) {
            engine {
                proxy = this@InnerTube.proxy
            }
        }

        defaultRequest {
            url(YouTubeClient.API_URL_YOUTUBE_MUSIC)
        }
    }

    private fun playerEndpoint(client: YouTubeClient): String =
        resolvePlayerRequestProfile(client).endpoint

    private fun requestOrigin(client: YouTubeClient): String =
        resolvePlayerRequestProfile(client).origin

    private fun requestReferer(client: YouTubeClient): String =
        resolvePlayerRequestProfile(client).referer

    private fun HttpRequestBuilder.ytClient(
        client: YouTubeClient,
        setLogin: Boolean = false,
        forPlayer: Boolean = false,
    ) {
        val requestAuth = authState
        val origin = requestOrigin(client)

        contentType(ContentType.Application.Json)
        headers {
            append("X-Goog-Api-Format-Version", "1")
            append("X-YouTube-Client-Name", client.clientId)
            append("X-YouTube-Client-Version", client.clientVersion)
            append("Origin", origin)

            /*
             * Match YouTube's own player API call. Anonymous player requests
             * do not carry X-Origin or a page Referer; the embedded page is
             * represented by context.thirdParty instead. Sending both was one
             * of the differences behind the generic "reload the page" reply.
             */
            if (!forPlayer || (setLogin && requestAuth.hasLoginCookie)) {
                append("X-Origin", origin)
            }
            if (!forPlayer) {
                append("Referer", requestReferer(client))
            }

            requestAuth.visitorData?.let { append("X-Goog-Visitor-Id", it) }

            if (setLogin && requestAuth.hasLoginCookie) {
                val cookieStr = requestAuth.cookie!!
                append("cookie", cookieStr)

                if (client.loginSupported) {
                    val sapisidMap = parseCookieString(cookieStr)
                    val sapisid = sapisidMap["SAPISID"]
                    if (sapisid != null) {
                        val currentTime = System.currentTimeMillis() / 1000
                        val sapisidHash = sha1("$currentTime $sapisid $origin")
                        append("Authorization", "SAPISIDHASH ${currentTime}_${sapisidHash}")
                    }
                }
            }
        }
        userAgent(client.userAgent)
        parameter("prettyPrint", false)
    }


    /**
     * Simple retry wrapper for transient IO errors (socket aborts, timeouts).
     * Retries the given block up to [maxAttempts] times with exponential backoff.
     * Cancellation is respected since [delay] will throw if the coroutine is cancelled.
     */
    private suspend fun <T> withRetry(
        maxAttempts: Int = 3,
        initialDelay: Long = 500L,
        factor: Double = 2.0,
        block: suspend () -> T,
    ): T {
        var currentDelay = initialDelay
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            if (CapsuleVideoRequestGuard.serverRateLimitRemainingMs() > 0L) {
                throw CapsuleVideoRequestGuard.RequestBlockedException("YouTube server rate limit active")
            }
            try {
                return block()
            } catch (e: ResponseException) {
                if (e.response.status.value == 429) {
                    CapsuleVideoRequestGuard.recordRateLimit(e.response.headers["Retry-After"])
                }
                throw e
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                // TLS and protocol failures are not transient transport errors.
                // Do not multiply requests on a failed security handshake.
                if (generateSequence(e as Throwable?) { it.cause }.take(12)
                        .any { it is SSLException || it is ProtocolException }) throw e
                attempt++
                if (attempt >= maxAttempts) throw e
                delay(currentDelay)
                currentDelay = (currentDelay * factor).toLong()
            }
        }
    }

    suspend fun search(
        client: YouTubeClient,
        query: String? = null,
        params: String? = null,
        continuation: String? = null,
    ) = withRetry {
        httpClient.post("search") {
        ytClient(client, setLogin = useLoginForBrowse)
        setBody(
            SearchBody(
                context = client.toContext(
                    locale,
                    visitorData,
                    if (useLoginForBrowse) dataSyncId else null
                ),
                query = query,
                params = params
            )
        )
        parameter("continuation", continuation)
        parameter("ctoken", continuation)
        }
    }

    suspend fun player(
        client: YouTubeClient,
        videoId: String,
        playlistId: String?,
        signatureTimestamp: Int?,
        poToken: String? = null,
    ) = withRetry {
        val bootstrap = resolvePlayerBootstrap(client, videoId)

        httpClient.post(playerEndpoint(client)) {
            ytClient(
                client = client,
                setLogin = true,
                forPlayer = true,
            )
            bootstrap.apiKey?.let { parameter("key", it) }
            setBody(
                buildPlayerRequestPayload(
                    client = client,
                    locale = locale,
                    visitorData = visitorData,
                    dataSyncId = dataSyncId,
                    videoId = videoId,
                    playlistId = playlistId,
                    signatureTimestamp =
                        signatureTimestamp.takeIf {
                            client.useSignatureTimestamp
                        },
                    poToken = poToken,
                    bootstrap = bootstrap,
                ),
            )
        }
    }

    private suspend fun resolvePlayerBootstrap(
        client: YouTubeClient,
        videoId: String,
    ): PlayerBootstrapConfig {
        val url = playerBootstrapUrl(client, videoId)
            ?: return PlayerBootstrapConfig.EMPTY
        val cacheKey =
            listOf(
                client.clientName.uppercase(Locale.US),
                client.clientVersion,
                if (client.isEmbedded) "embedded" else "standard",
            ).joinToString(":")
        val now = System.currentTimeMillis()

        playerBootstrapCache[cacheKey]
            ?.takeIf { it.expiresAtMs > now }
            ?.let { return it.value }

        return playerBootstrapMutex.withLock {
            val lockedNow = System.currentTimeMillis()
            playerBootstrapCache[cacheKey]
                ?.takeIf { it.expiresAtMs > lockedNow }
                ?.let { return@withLock it.value }

            val parsed =
                runCatchingCancellable {
                    val html =
                        withRetry(
                            maxAttempts = 2,
                            initialDelay = 250L,
                        ) {
                            httpClient
                                .get(url) {
                                    userAgent(client.userAgent)
                                    if (client.isEmbedded) {
                                        header(
                                            "Referer",
                                            YouTubeClient.THIRD_PARTY_EMBED_URL,
                                        )
                                    }
                                }
                                .bodyAsText()
                        }
                    parsePlayerBootstrapConfig(html, client)
                }.getOrElse { failure ->
                    // A bootstrap refusal is not missing optional metadata.
                    // Preserve the server's denial for the caller instead of
                    // immediately issuing another player request.
                    val causes = generateSequence(failure as Throwable?) { it.cause }.take(12).toList()
                    if (causes.any {
                            it is SSLException || it is ProtocolException ||
                                it is CapsuleVideoRequestGuard.RequestBlockedException ||
                                (it is ResponseException && it.response.status.value in setOf(401, 403, 429))
                        }) throw failure
                    PlayerBootstrapConfig.EMPTY
                }

            playerBootstrapCache[cacheKey] =
                CachedPlayerBootstrap(
                    value = parsed,
                    expiresAtMs =
                        lockedNow +
                            if (parsed.hasRuntimeData) {
                                PLAYER_BOOTSTRAP_TTL_MS
                            } else {
                                PLAYER_BOOTSTRAP_MISS_TTL_MS
                            },
                )
            parsed
        }
    }

    suspend fun registerPlayback(
        url: String,
        cpn: String,
        playlistId: String?,
        poToken: String? = null,
        client: YouTubeClient = YouTubeClient.WEB_REMIX,
    ) = withRetry(maxAttempts = 1) {
        requireTrustedTrackingUrl(url)
        httpClient.config { followRedirects = false }.use { trackingClient ->
            trackingClient.get(url) {
                ytClient(client, true)
                parameter("ver", "2")
                parameter("c", client.clientName)
                parameter("cpn", cpn)

                if (!poToken.isNullOrBlank()) {
                    parameter("pot", poToken)
                }

                if (playlistId != null) {
                    parameter("list", playlistId)
                    parameter("referrer", "https://music.youtube.com/playlist?list=$playlistId")
                }
            }
        }
    }


    suspend fun browse(
        client: YouTubeClient,
        browseId: String? = null,
        params: String? = null,
        continuation: String? = null,
        setLogin: Boolean = false,
    ) = withRetry {
        httpClient.post("browse") {
            ytClient(client, setLogin = setLogin || useLoginForBrowse)
            setBody(
                BrowseBody(
                    context = client.toContext(
                        locale,
                        visitorData,
                        if (setLogin || useLoginForBrowse) dataSyncId else null
                    ),
                    browseId = browseId,
                    params = params,
                    continuation = continuation
                )
            )
        }
    }

    suspend fun next(
        client: YouTubeClient,
        videoId: String?,
        playlistId: String?,
        playlistSetVideoId: String?,
        index: Int?,
        params: String?,
        continuation: String? = null,
        audioVideoCounterpart: Boolean = false,
    ) = withRetry {
        httpClient.post("next") {
            ytClient(client, setLogin = true)
            setBody(
                NextBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    videoId = videoId,
                    playlistId = playlistId,
                    playlistSetVideoId = playlistSetVideoId,
                    index = index,
                    params = params,
                    continuation = continuation,
                    enablePersistentPlaylistPanel = true.takeIf { audioVideoCounterpart },
                    isAudioOnly = true.takeIf { audioVideoCounterpart },
                    tunerSettingValue = "AUTOMIX_SETTING_NORMAL".takeIf { audioVideoCounterpart },
                    watchEndpointMusicSupportedConfigs = if (audioVideoCounterpart)
                        WatchEndpoint.WatchEndpointMusicSupportedConfigs(
                            WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig(
                                WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.MUSIC_VIDEO_TYPE_ATV
                            )
                        ) else null,
                )
            )
        }
    }

    suspend fun getSearchSuggestions(
        client: YouTubeClient,
        input: String,
    ) = withRetry {
        httpClient.post("music/get_search_suggestions") {
            ytClient(client)
            setBody(
                GetSearchSuggestionsBody(
                    context = client.toContext(locale, visitorData, null),
                    input = input
                )
            )
        }
    }

    suspend fun getQueue(
        client: YouTubeClient,
        videoIds: List<String>?,
        playlistId: String?,
    ) = withRetry {
        httpClient.post("music/get_queue") {
            ytClient(client)
            setBody(
                GetQueueBody(
                    context = client.toContext(locale, visitorData, null),
                    videoIds = videoIds,
                    playlistId = playlistId
                )
            )
        }
    }

    suspend fun getTranscript(
        client: YouTubeClient,
        videoId: String,
    ) = withRetry {
        httpClient.post("https://music.youtube.com/youtubei/v1/get_transcript") {
            parameter("key", "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX3")
            headers {
                append("Content-Type", "application/json")
            }
            setBody(
                GetTranscriptBody(
                    context = client.toContext(locale, null, null),
                    params = Base64.Default.encode(
                        "\n${11.toChar()}$videoId".encodeToByteArray()
                    )
                )
            )
        }
    }

    suspend fun getSwJsData() = withRetry { httpClient.get("https://music.youtube.com/sw.js_data") }


    suspend fun accountMenu(client: YouTubeClient) = withRetry {
        httpClient.post("account/account_menu") {
            ytClient(client, setLogin = true)
            setBody(AccountMenuBody(client.toContext(locale, visitorData, dataSyncId)))
        }
    }

    suspend fun likeVideo(
        client: YouTubeClient,
        videoId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("like/like") {
            ytClient(client, setLogin = true)
            setBody(
                LikeBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    target = LikeBody.Target.VideoTarget(videoId)
                )
            )
        }
    }

    suspend fun unlikeVideo(
        client: YouTubeClient,
        videoId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("like/removelike") {
            ytClient(client, setLogin = true)
            setBody(
                LikeBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    target = LikeBody.Target.VideoTarget(videoId)
                )
            )
        }
    }

    suspend fun subscribeChannel(
        client: YouTubeClient,
        channelId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("subscription/subscribe") {
            ytClient(client, setLogin = true)
            setBody(
                SubscribeBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    channelIds = listOf(channelId)
                )
            )
        }
    }

    suspend fun unsubscribeChannel(
        client: YouTubeClient,
        channelId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("subscription/unsubscribe") {
            ytClient(client, setLogin = true)
            setBody(
                SubscribeBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    channelIds = listOf(channelId)
                )
            )
        }
    }

    suspend fun likePlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("like/like") {
            ytClient(client, setLogin = true)
            setBody(
                LikeBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    target = LikeBody.Target.PlaylistTarget(playlistId)
                )
            )
        }
    }

    suspend fun unlikePlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("like/removelike") {
            ytClient(client, setLogin = true)
            setBody(
                LikeBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    target = LikeBody.Target.PlaylistTarget(playlistId)
                )
            )
        }
    }

    suspend fun addToPlaylist(
        client: YouTubeClient,
        playlistId: String,
        videoId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("browse/edit_playlist") {
            ytClient(client, setLogin = true)
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    playlistId = playlistId.removePrefix("VL"),
                    actions = listOf(
                        Action.AddVideoAction(addedVideoId = videoId)
                    )
                )
            )
        }
    }

    suspend fun addPlaylistToPlaylist(
        client: YouTubeClient,
        playlistId: String,
        addPlaylistId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("browse/edit_playlist") {
            ytClient(client, setLogin = true)
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    playlistId = playlistId.removePrefix("VL"),
                    actions = listOf(
                        Action.AddPlaylistAction(addedFullListId = addPlaylistId)
                    )
                )
            )
        }
    }

    suspend fun removeFromPlaylist(
        client: YouTubeClient,
        playlistId: String,
        videoId: String,
        setVideoId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("browse/edit_playlist") {
            ytClient(client, setLogin = true)
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    playlistId = playlistId.removePrefix("VL"),
                    actions = listOf(
                        Action.RemoveVideoAction(
                            removedVideoId = videoId,
                            setVideoId = setVideoId,
                        )
                    )
                )
            )
        }
    }

    suspend fun moveSongPlaylist(
        client: YouTubeClient,
        playlistId: String,
        setVideoId: String,
        successorSetVideoId: String?,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("browse/edit_playlist") {
            ytClient(client, setLogin = true)
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    playlistId = playlistId,
                    actions = listOf(
                        Action.MoveVideoAction(
                            movedSetVideoIdSuccessor = successorSetVideoId,
                            setVideoId = setVideoId,
                        )
                    )

                )
            )
        }
    }

    suspend fun createPlaylist(
        client: YouTubeClient,
        title: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("playlist/create") {
            ytClient(client, true)
            setBody(
                CreatePlaylistBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    title = title
                )
            )
        }
    }

    suspend fun renamePlaylist(
        client: YouTubeClient,
        playlistId: String,
        name: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("browse/edit_playlist") {
            ytClient(client, setLogin = true)
            setBody(
                EditPlaylistBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    playlistId = playlistId,
                    actions = listOf(
                        Action.RenamePlaylistAction(
                            playlistName = name
                        )
                    )
                )
            )
        }
    }

    suspend fun deletePlaylist(
        client: YouTubeClient,
        playlistId: String,
    ) = withRetry(maxAttempts = 1) {
        httpClient.post("playlist/delete") {
            ytClient(client, setLogin = true)
            setBody(
                PlaylistDeleteBody(
                    context = client.toContext(locale, visitorData, dataSyncId),
                    playlistId = playlistId
                )
            )
        }
    }

    private suspend fun returnYouTubeDislike(videoId: String) = withRetry {
        httpClient.get("https://returnyoutubedislikeapi.com/Votes?videoId=$videoId") {
            contentType(ContentType.Application.Json)
        }
    }


    suspend fun getMediaInfo(videoId: String): Result<MediaInfo> =
        runCatchingCancellable {
            val response = next(client = YouTubeClient.WEB, videoId, null, null, null, null, null).body<NextResponse>()

            val baseForInfo =
                response.contents.twoColumnWatchNextResults
                    ?.results
                    ?.results
                    ?.content
                    ?.find {
                        it?.videoSecondaryInfoRenderer != null
                    }?.videoSecondaryInfoRenderer

            val baseForTitle =
                response.contents.twoColumnWatchNextResults
                    ?.results
                    ?.results
                    ?.content
                    ?.find {
                        it?.videoPrimaryInfoRenderer != null
                    }?.videoPrimaryInfoRenderer

            val returnYouTubeDislikeResponse =
                returnYouTubeDislike(videoId).body<ReturnYouTubeDislikeResponse>()

            return@runCatchingCancellable MediaInfo(
                videoId = videoId,
                title = baseForTitle
                    ?.title
                    ?.runs
                    ?.firstOrNull()
                    ?.text,
                author = baseForInfo
                    ?.owner
                    ?.videoOwnerRenderer
                    ?.title
                    ?.runs
                    ?.firstOrNull()
                    ?.text,
                authorId =
                    baseForInfo
                        ?.owner
                        ?.videoOwnerRenderer
                        ?.navigationEndpoint
                        ?.browseEndpoint
                        ?.browseId,
                authorThumbnail =
                    baseForInfo
                        ?.owner
                        ?.videoOwnerRenderer
                        ?.thumbnail
                        ?.thumbnails
                        ?.find {
                            it.height == 48
                        }?.url
                        ?.replace("s48", "s960"),
                description = baseForInfo?.attributedDescription?.content,
                subscribers =
                    baseForInfo
                        ?.owner
                        ?.videoOwnerRenderer
                        ?.subscriberCountText
                        ?.simpleText?.split(" ")?.firstOrNull(),
                uploadDate = baseForTitle?.dateText?.simpleText,
                viewCount = returnYouTubeDislikeResponse.viewCount,
                like = returnYouTubeDislikeResponse.likes,
                dislike = returnYouTubeDislikeResponse.dislikes,
            )

        }


}
