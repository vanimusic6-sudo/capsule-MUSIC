package com.nikhil.yt.playback.audio

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.*
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Exercise the pinned extractor, its internal retries, Ktor, OkHttp, and actual HTTP responses. */
class InnerTubeXTransportTest {
    @Before fun before() = CapsulePlaybackSafety.clear()
    @After fun after() = CapsulePlaybackSafety.clear()

    @Test fun playerHashDiagnosticsNeverIncludeUrlOrQuery() {
        assertEquals("4478f82b", diagnosticPlayerHash(
            "https://www.youtube.com/s/player/4478f82b/player_ias.vflset/en_US/base.js?token=private",
        ))
        assertEquals("unknown", diagnosticPlayerHash("https://evil.test/s/player/4478f82b/base.js"))
        assertEquals("unknown", diagnosticPlayerHash("https://www.youtube.com/s/player/private-token/base.js"))
        assertEquals("unknown", diagnosticPlayerHash(""))
    }

    @Test fun repeatedUnsupportedWarningsAreCoalescedButDifferentReasonsAndPlayersRemainVisible() {
        var now = 0L
        val gate = AudioCipherWarningGate { now }
        val warning = "Kotlin player unavailable player=4478f82b type=UnsupportedPlayerException reason=Template interpolation is unsupported"
        val otherReason = warning.replace("Template interpolation is unsupported", "Cannot isolate n transform: Unsupported built-in method 'forEach'")
        assertTrue(gate.shouldLog(warning))
        assertFalse(gate.shouldLog(warning))
        assertTrue(gate.shouldLog(otherReason))
        val landmarks = warning.replace("Template interpolation is unsupported",
            "Missing or ambiguous signature/n landmarks; supply PlayerHints")
        assertTrue(gate.shouldLog(landmarks))
        assertFalse(gate.shouldLog(landmarks))
        assertTrue(gate.shouldLog(warning.replace("4478f82b", "12345678")))
        assertTrue(gate.shouldLog("HTTP 429"))
        assertTrue(gate.shouldLog("HTTP 429"))
        assertTrue(gate.shouldLog(warning.replace("Template interpolation is unsupported", "new failure")))
        now = 29_999L
        assertFalse(gate.shouldLog(warning))
        now = 30_000L
        assertTrue(gate.shouldLog(warning))
    }

    @Test fun rawHttp200BotCheckStopsTheNextWireRequest() = runBlocking {
        withFixture(200, """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}""") { extractor, requests ->
            val wireGenerationBefore = CapsulePlaybackSafety.wireBotSignalGeneration()

            assertTrue(runCatching { extractor.extract("one", hints()) }.isFailure)
            assertTrue(CapsulePlaybackSafety.wireBotSignalGeneration() > wireGenerationBefore)
            assertTrue(runCatching { extractor.extract("two", hints()) }.isFailure)
            assertEquals(1, requests.get())
        }
    }

    @Test fun raw429StopsEvenTheLibrarysNestedRetries() = runBlocking {
        withFixture(429, "Too Many Requests") { extractor, requests ->
            assertTrue(runCatching { extractor.extract("one", hints()) }.isFailure)
            assertNotNull(CapsulePlaybackSafety.blockedExceptionOrNull())
            assertEquals(1, requests.get())
        }
    }

    @Test fun ageRestrictionDoesNotBlockOtherTracks() = runBlocking {
        withFixture(200, """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm your age"}}""") { extractor, requests ->
            runCatching { extractor.extract("one", hints()) }
            runCatching { extractor.extract("two", hints()) }
            assertNull(CapsulePlaybackSafety.blockedExceptionOrNull())
            assertEquals(2, requests.get())
        }
    }

    @Test fun inspectingSuccessfulResponsesDoesNotConsumeTheAudioContract() = runBlocking {
        val body = """{
            "playabilityStatus":{"status":"OK"},
            "videoDetails":{"videoId":"one","title":"I'm not a bot","lengthSeconds":"60"},
            "streamingData":{"expiresInSeconds":"3600","adaptiveFormats":[{
                "itag":140,"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":128000,
                "contentLength":"1000","audioQuality":"AUDIO_QUALITY_MEDIUM","quality":"tiny",
                "url":"https://rr1.googlevideo.com/videoplayback?expire=9999999999"}]}
        }"""
        withFixture(200, body) { extractor, requests ->
            val stream = requireNotNull(extractor.extract("one", hints()))
            assertEquals(140, stream.itag)
            assertEquals(1000L, stream.contentLengthBytes)
            assertNull(CapsulePlaybackSafety.blockedExceptionOrNull())
            assertEquals(1, requests.get())
        }
    }

    @Test fun okWithAudioFormatsButNoUsableUrlsIsPreparationFailure() = runBlocking {
        val body = """{
            "playabilityStatus":{"status":"OK"},
            "videoDetails":{"videoId":"one","title":"fixture","lengthSeconds":"60"},
            "streamingData":{"expiresInSeconds":"3600","adaptiveFormats":[
                {"itag":140,"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":128000,
                 "contentLength":"1000","audioQuality":"AUDIO_QUALITY_MEDIUM","quality":"tiny",
                 "url":"https://rr1.googlevideo.com/videoplayback?n=fixture"},
                {"itag":251,"mimeType":"audio/webm; codecs=\"opus\"","bitrate":160000,
                 "contentLength":"1200","audioQuality":"AUDIO_QUALITY_MEDIUM","quality":"tiny",
                 "url":"https://rr1.googlevideo.com/videoplayback?n=fixture2"}]}
        }"""
        val processed = AtomicInteger()
        val rejectedCipher = object : ExtractionCipherService {
            override suspend fun initialize() = Unit
            override suspend fun preloadPlayerCode(playerUrl: String) = Unit
            override suspend fun prewarmEjs() = Unit
            override suspend fun processFormats(
                playerUrl: String,
                formats: List<com.metrolist.innertubex.models.response.PlayerResponse.StreamingData.Format>,
            ): List<com.metrolist.innertubex.models.response.PlayerResponse.StreamingData.Format> {
                processed.addAndGet(formats.size)
                return formats.map { it.copy(url = null) }
            }
        }
        withFixture(200, body, rejectedCipher) { extractor, requests ->
            val error = runCatching { extractor.extract("one", hints()) }.exceptionOrNull()
            assertTrue(error is StreamResolveException)
            val failure = error as StreamResolveException
            assertEquals(StreamResolveException.Reason.NO_PLAYABLE_STREAM, failure.reason)
            val outcomes = failure.diagnostics?.attempts.orEmpty().map { it.outcome }
            assertTrue("Actual pinned library diagnostics: $outcomes", outcomes.contains("playable_response"))
            assertTrue(CapsuleAudioFallbackPolicy.formatCompatibilityFailure(
                com.nikhil.yt.innertube.YouTubeFailureKind.NONE,
                failure.reason == StreamResolveException.Reason.NO_PLAYABLE_STREAM && failure.cause == null,
                outcomes,
            ))
            assertTrue(processed.get() >= 2)
            assertTrue(requests.get() in 1..2)
            assertNull(CapsulePlaybackSafety.blockedExceptionOrNull())
        }
    }

    private fun hints() = ContentHints(playbackClientOverrideId = "VISIONOS")
        .withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = false)

    private suspend fun withFixture(
        status: Int,
        body: String,
        cipherOverride: ExtractionCipherService? = null,
        block: suspend (InnerTubeExtractor, AtomicInteger) -> Unit,
    ) {
        val requests = AtomicInteger()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.use {
                requests.incrementAndGet()
                it.requestBody.readBytes()
                val bytes = body.toByteArray()
                it.responseHeaders.add("Content-Type", "application/json")
                it.sendResponseHeaders(status, bytes.size.toLong())
                it.responseBody.write(bytes)
            }
        }
        server.start()
        val client = HttpClient(OkHttp) {
            expectSuccess = false
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            engine {
                config {
                    retryOnConnectionFailure(false)
                    addInterceptor(CapsuleAudioRequestInterceptor(access = AudioAccessDiscipline()))
                    // Redirect only the test transport, after the production YouTube guard.
                    addInterceptor { chain ->
                        val local = chain.request().url.newBuilder().scheme("http")
                            .host("127.0.0.1").port(server.address.port).build()
                        chain.proceed(chain.request().newBuilder().url(local).build())
                    }
                }
            }
        }
        val innerTube = InnerTube(client, retryDelay = {})
        val cipher = YouTubeCipherService(client)
        try {
            val parser = object : YtConfigParser {
                override suspend fun fetchConfig(videoId: String, useLoginCookies: Boolean) =
                    PlayerConfig("https://www.youtube.com/s/player/test/base.js", 123, null, null)
            }
            block(InnerTubeExtractor(parser, cipherOverride ?: cipher, innerTube, CapsuleAudioClientStrategy), requests)
        } finally {
            cipher.dispose()
            innerTube.close()
            client.close()
            server.stop(0)
        }
    }
}
