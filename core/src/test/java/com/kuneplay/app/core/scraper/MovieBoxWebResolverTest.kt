package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.model.StreamContainer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class MovieBoxWebResolverTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun webContract_buildsGuestTokenDetailPathsAndEndpoints() {
        assertEquals(
            "1700000000,89da8c2d42b407040b11533d97cd8620",
            MovieBoxWebContract.webClientToken(1_700_000_000_000L)
        )
        assertEquals(
            "call-me-bae-Ig3hyhM07l4",
            MovieBoxWebContract.detailPathFromDetailUrl("https://movieboxhd.net/detail/call-me-bae-Ig3hyhM07l4?x=1")
        )
        assertEquals(
            "raw-slug_01",
            MovieBoxWebContract.detailPathFromDetailUrl("raw-slug_01")
        )
        assertNull(MovieBoxWebContract.detailPathFromDetailUrl("bad slug/path"))

        val playPath = MovieBoxWebContract.buildPlayPath(
            subjectId = "3380137095141441488",
            season = 1,
            episode = 2,
            detailPath = "call-me-bae-Ig3hyhM07l4"
        )
        assertTrue(playPath.startsWith("/wefeed-h5api-bff/subject/play?"))
        assertTrue(playPath.contains("subjectId=3380137095141441488"))
        assertTrue(playPath.contains("se=1"))
        assertTrue(playPath.contains("ep=2"))
        assertTrue(playPath.contains("detailPath=call-me-bae-Ig3hyhM07l4"))
        assertTrue(playPath.contains("streamSignType=1"))
        assertEquals(
            "/wefeed-h5api-bff/subject/caption?subjectId=3380137095141441488&id=77",
            MovieBoxWebContract.buildCaptionPath("3380137095141441488", "77")
        )

        val search = json.parseToJsonElement(
            """{"data":{"items":[
                {"subjectId":"111","detailPath":"other"},
                {"subjectId":"3380137095141441488","detailUrl":"https://movieboxhd.net/detail/avatar-new"}
            ]}}"""
        ) as JsonObject
        assertEquals(
            "avatar-new",
            MovieBoxWebContract.detailPathForSubject(search, "3380137095141441488")
        )
        assertEquals(
            listOf("[HD] Avatar (2009)", "Avatar"),
            MovieBoxWebContract.searchKeywords("[HD] Avatar (2009)")
        )
        assertEquals(
            """{"keyword":"Avatar","page":1,"perPage":24,"subjectType":0}""",
            MovieBoxWebContract.buildSearchBody("Avatar")
        )
    }

    @Test
    fun parsePlay_filtersPlaceholdersDrmCodecEpisodeAndSortsStreams() {
        val body = """
            {"code":200,"data":{"streams":[
              {"id":"101","url":"https://macdn.aoneroom.com/other/placeholder.mp4","duration":1415,"codecName":"h264","resolution":1080},
              {"id":"102","url":"https://cdn.aoneroom.com/v/b164fbfb4347792950bdfbfb563d39d9.mp4","duration":1415,"codecName":"h264","resolution":1080},
              {"id":"103","url":"https://cdn.aoneroom.com/v/1080/real.mp4","duration":1415,"codecName":"h264","resolutions":"1080,720","size":"71608532"},
              {"id":"104","url":"https://cdn.aoneroom.com/v/720/master.m3u8","duration":1415,"codecName":"hevc","quality":"720p","size":"40000000"},
              {"id":"105","url":"https://cdn.aoneroom.com/v/1080/manifest.mpd","duration":1415,"codecName":"avc","resolutions":[1080,720],"format":"DASH","size":"90000000"},
              {"id":"106","url":"https://cdn.aoneroom.com/v/short.mp4","duration":23,"codecName":"h264","resolution":1080},
              {"id":"107","url":"https://cdn.aoneroom.com/v/vip.mp4","vipLocked":true,"codecName":"h264","resolution":1080},
              {"id":"108","url":"https://cdn.aoneroom.com/v/drm.mp4","drm":{"scheme":"widevine"},"codecName":"h264","resolution":1080},
              {"id":"109","url":"https://cdn.aoneroom.com/v/av1.mp4","codecName":"av1","resolution":1080},
              {"id":"110","url":"https://cdn.aoneroom.com/v/ep2.mp4","episode":2,"season":1,"codecName":"h264","resolution":2160},
              {"id":"111","url":"http://cdn.aoneroom.com/v/insecure.mp4","codecName":"h264","resolution":1080},
              {"id":"112","url":"https://cdn.aoneroom.com/v/1080/real.mp4","codecName":"h264","resolution":1080}
            ]}}
        """.trimIndent()
        val play = MovieBoxWebContract.parsePlay(parseObject(body), season = 1, episode = 3)
        assertEquals(listOf("105", "103", "104"), play.streams.map { it.id })
        assertEquals(listOf(1080, 1080, 720), play.streams.map { it.resolution })
        assertEquals(StreamContainer.DASH, play.streams[0].container)
        assertEquals(StreamContainer.MP4, play.streams[1].container)
        assertEquals(StreamContainer.HLS, play.streams[2].container)
        assertFalse(play.restricted)

        val restricted = MovieBoxWebContract.parsePlay(
            parseObject("""{"code":0,"data":{"limited":true,"streams":[]}}""")
        )
        assertTrue(restricted.restricted)
        assertTrue(restricted.streams.isEmpty())

        val noResource = MovieBoxWebContract.parsePlay(
            parseObject("""{"code":0,"data":{"hasResource":false,"streams":[]}}""")
        )
        assertTrue(noResource.streams.isEmpty())

        val errorCode = MovieBoxWebContract.parsePlay(
            parseObject("""{"code":401,"data":{"streams":[{"url":"https://cdn.aoneroom.com/a.mp4"}]}}""")
        )
        assertTrue(errorCode.streams.isEmpty())
    }

    @Test
    fun parseCaptions_handlesLanguageFieldsAndDeduplication() {
        val body = """
            {"code":0,"data":{"captions":[
              {"lan":"en","lanName":"English","url":"https://cdn.hakunaymatata.com/sub/en.srt"},
              {"language":"id","name":"Indonesia","src":"https://cdn.hakunaymatata.com/sub/id.vtt"},
              {"lan":"en","lanName":"Duplicate","url":"https://cdn.hakunaymatata.com/sub/en.srt"},
              {"lan":"fr","url":"http://cdn.hakunaymatata.com/sub/fr.srt"}
            ]}}
        """.trimIndent()
        val captions = MovieBoxWebContract.parseCaptions(parseObject(body))
        assertEquals(2, captions.size)
        assertEquals("English", captions[0].lanName)
        assertEquals("id", captions[1].lan)
        assertEquals("Indonesia", captions[1].lanName)
    }

    @Test
    fun resolver_fetchesGuestTokenPlayAndCaptionsWithHostSpecificHeaders() = runBlocking {
        var mobileLookups = 0
        val transport = FakeTransport { request ->
            when {
                request.url.endsWith(MovieBoxWebContract.HOME_PATH) -> MovieBoxWebHttpResponse(
                    code = 200,
                    body = "{}",
                    headers = mapOf("X-User" to """{"token":"guest-1"}""")
                )
                request.url.contains(MovieBoxWebContract.PLAY_PATH) -> MovieBoxWebHttpResponse(
                    code = 200,
                    body = """
                        {"code":0,"data":{"streams":[
                          {"id":"77","url":"https://cdn.aoneroom.com/v/720/master.m3u8",
                           "duration":1415,"codecName":"h264","resolution":720,"size":"45000000"}
                        ]}}
                    """.trimIndent()
                )
                request.url.contains(MovieBoxWebContract.CAPTION_PATH) -> MovieBoxWebHttpResponse(
                    code = 200,
                    body = """
                        {"code":0,"data":{"captions":[
                          {"lan":"en","lanName":"English","url":"https://cdn.hakunaymatata.com/sub/en.srt"}
                        ]}}
                    """.trimIndent()
                )
                else -> MovieBoxWebHttpResponse(404, "")
            }
        }
        val resolver = MovieBoxWebResolver(
            transport = transport,
            mobileDetailFetcher = {
                mobileLookups++
                MovieBoxWebMobileDetail(
                    detailUrl = "https://movieboxhd.net/detail/Avatar-Ig3hyhM07l4",
                    title = "Avatar"
                )
            },
            clock = { 1_700_000_000_000L }
        )

        val play = resolver.resolvePlayback("3380137095141441488", 0, 0)
        assertNotNull(play)
        assertEquals(1, play!!.streams.size)
        assertEquals(1, play.captions.size)
        assertEquals(1, mobileLookups)
        assertEquals(3, transport.requests.size)

        val home = transport.requests[0]
        assertEquals("GET", home.method)
        assertEquals(MovieBoxWebContract.WEB_API + MovieBoxWebContract.HOME_PATH, home.url)
        assertEquals(MovieBoxWebContract.WEB_USER_AGENT, home.headers["User-Agent"])
        assertEquals(MovieBoxWebContract.ORIGIN, home.headers["Origin"])
        assertEquals("${MovieBoxWebContract.ORIGIN}/", home.headers["Referer"])
        assertEquals(
            "1700000000,89da8c2d42b407040b11533d97cd8620",
            home.headers["X-Client-Token"]
        )

        val playRequest = transport.requests[1]
        assertTrue(playRequest.url.contains("detailPath=Avatar-Ig3hyhM07l4"))
        assertTrue(playRequest.url.contains("streamSignType=1"))
        assertEquals("Bearer guest-1", playRequest.headers["Authorization"])
        assertEquals(
            "${MovieBoxWebContract.ORIGIN}/detail/Avatar-Ig3hyhM07l4",
            playRequest.headers["Referer"]
        )
        assertEquals(MovieBoxWebContract.WEB_USER_AGENT, playRequest.headers["User-Agent"])

        val captionRequest = transport.requests[2]
        assertTrue(captionRequest.url.contains("id=77"))
        assertEquals("Bearer guest-1", captionRequest.headers["Authorization"])

        val result = MovieBoxWebContract.toStreamResult(play, "MovieBox")
        assertEquals(1, result.streams.size)
        val stream = result.streams.single()
        assertEquals(StreamContainer.HLS, stream.container)
        assertTrue(stream.isM3u8)
        assertEquals("hls", stream.sourceType)
        assertEquals(MovieBoxWebContract.HLS_USER_AGENT, stream.headers["User-Agent"])
        assertEquals("${MovieBoxWebContract.ORIGIN}/", stream.headers["Referer"])
        assertEquals(MovieBoxWebContract.ORIGIN, stream.headers["Origin"])
        assertEquals(1, result.subtitles.size)
        assertEquals("text/vtt", MovieBoxWebContract.toStreamResult(
            play.copy(captions = listOf(
                MovieBoxWebCaption("id", "Indonesia", "https://cdn.hakunaymatata.com/sub/id.vtt")
            )),
            "MovieBox"
        ).subtitles.single().mimeType)
    }

    @Test
    fun resolver_refreshesGuestTokenOn401AndFallsBackToWebSearchForDetailPath() = runBlocking {
        var homeCalls = 0
        var searchCalls = 0
        val transport = FakeTransport { request ->
            when {
                request.url.endsWith(MovieBoxWebContract.HOME_PATH) -> {
                    homeCalls++
                    MovieBoxWebHttpResponse(
                        code = 200,
                        body = "{}",
                        headers = mapOf("x-user" to """{"token":"guest-$homeCalls"}""")
                    )
                }
                request.url.contains(MovieBoxWebContract.SEARCH_PATH) -> {
                    searchCalls++
                    if (searchCalls == 1) {
                        MovieBoxWebHttpResponse(401, """{"code":401,"message":"expired"}""")
                    } else {
                        MovieBoxWebHttpResponse(
                            200,
                            """{"data":{"items":[{"id":"3380137095141441488","detailPath":"avatar-new"}]}}"""
                        )
                    }
                }
                request.url.contains(MovieBoxWebContract.PLAY_PATH) -> MovieBoxWebHttpResponse(
                    200,
                    """{"code":0,"data":{"streams":[
                        {"id":"55","url":"https://cdn.aoneroom.com/v/1080/full.mp4","duration":1415,"codecName":"h264","resolution":1080}
                    ]}}"""
                )
                request.url.contains(MovieBoxWebContract.CAPTION_PATH) -> MovieBoxWebHttpResponse(200, "{}")
                else -> MovieBoxWebHttpResponse(404, "")
            }
        }
        val resolver = MovieBoxWebResolver(
            transport = transport,
            mobileDetailFetcher = { MovieBoxWebMobileDetail(detailUrl = null, title = "Avatar (2009)") },
            clock = { 1_700_000_000_000L }
        )

        val play = resolver.resolvePlayback("3380137095141441488", 0, 0)
        assertNotNull(play)
        assertEquals(StreamContainer.MP4, play!!.streams.single().container)
        assertEquals(2, homeCalls)
        assertEquals(2, searchCalls)

        val searches = transport.requests.filter { it.url.contains(MovieBoxWebContract.SEARCH_PATH) }
        assertEquals(2, searches.size)
        assertEquals("Bearer guest-1", searches[0].headers["Authorization"])
        assertEquals("Bearer guest-2", searches[1].headers["Authorization"])
        assertEquals("POST", searches[0].method)
        val playRequest = transport.requests.first { it.url.contains(MovieBoxWebContract.PLAY_PATH) }
        assertEquals("Bearer guest-2", playRequest.headers["Authorization"])
        assertTrue(playRequest.url.contains("detailPath=avatar-new"))

        val mapped = MovieBoxWebContract.toStreamResult(play, "MovieBox")
        val stream = mapped.streams.single()
        assertEquals(StreamContainer.MP4, stream.container)
        assertFalse(stream.isM3u8)
        assertEquals("mp4", stream.sourceType)
        assertEquals(MovieBoxWebContract.MEDIA_USER_AGENT, stream.headers["User-Agent"])
    }

    @Test
    fun resolver_failureReturnsNullWithoutThrowing() = runBlocking {
        val resolver = MovieBoxWebResolver(
            transport = FakeTransport { throw IOException("network down") },
            mobileDetailFetcher = { null }
        )
        assertNull(resolver.resolvePlayback("3380137095141441488", 0, 0))
    }

    @Test
    fun headersAndPlaceholderDetection_areHostAndFormatSpecific() {
        val webHeaders = MovieBoxWebContract.guestRequestHeaders(1_700_000_000_000L)
        assertEquals(MovieBoxWebContract.WEB_USER_AGENT, webHeaders["User-Agent"])
        assertEquals(MovieBoxWebContract.ORIGIN, webHeaders["Origin"])
        assertNotNull(webHeaders["X-Client-Token"])

        val hlsHeaders = MovieBoxWebContract.mediaHeaders(
            "https://cdn.aoneroom.com/v/720/master.m3u8",
            StreamContainer.HLS
        )
        assertEquals(MovieBoxWebContract.HLS_USER_AGENT, hlsHeaders["User-Agent"])
        assertEquals("${MovieBoxWebContract.ORIGIN}/", hlsHeaders["Referer"])
        assertEquals(MovieBoxWebContract.ORIGIN, hlsHeaders["Origin"])

        val dashHeaders = MovieBoxWebContract.mediaHeaders(
            "https://cdn.aoneroom.com/v/1080/manifest.mpd",
            StreamContainer.DASH
        )
        assertEquals(MovieBoxWebContract.MEDIA_USER_AGENT, dashHeaders["User-Agent"])
        assertEquals("${MovieBoxWebContract.ORIGIN}/", dashHeaders["Referer"])

        val mp4Headers = MovieBoxWebContract.mediaHeaders(
            "https://cdn.hakunaymatata.com/v/1080/full.mp4",
            StreamContainer.MP4
        )
        assertEquals(MovieBoxWebContract.MEDIA_USER_AGENT, mp4Headers["User-Agent"])

        val externalHeaders = MovieBoxWebContract.mediaHeaders(
            "https://cdn.example.test/video/master.m3u8",
            StreamContainer.HLS
        )
        assertEquals(MovieBoxWebContract.WEB_USER_AGENT, externalHeaders["User-Agent"])
        assertNull(externalHeaders["Referer"])
        assertNull(externalHeaders["Origin"])

        assertTrue(MovieBoxWebContract.isPlaceholderUrl("https://macdn.aoneroom.com/other/video.mp4"))
        assertTrue(MovieBoxWebContract.isPlaceholderUrl("https://cdn.aoneroom.com/b164fbfb4347792950bdfbfb563d39d9.mp4"))
        assertTrue(MovieBoxWebContract.isPlaceholderUrl("https://cdn.aoneroom.com/please_update.mp4"))
        assertTrue(MovieBoxWebContract.isPlaceholderUrl("https://cdn.aoneroom.com/video.mp4", durationSeconds = 23))
        assertTrue(MovieBoxWebContract.isPlaceholderUrl(""))
        assertFalse(MovieBoxWebContract.isPlaceholderUrl("https://cdn.aoneroom.com/v/1080/full.mp4", durationSeconds = 1415))
    }

    private fun parseObject(raw: String): JsonObject =
        json.parseToJsonElement(raw) as JsonObject

    private data class RecordedRequest(
        val method: String,
        val url: String,
        val body: String?,
        val headers: Map<String, String>
    )

    private class FakeTransport(
        private val handler: (RecordedRequest) -> MovieBoxWebHttpResponse
    ) : MovieBoxWebTransport {
        val requests = mutableListOf<RecordedRequest>()

        override suspend fun request(
            method: String,
            url: String,
            body: String?,
            headers: Map<String, String>
        ): MovieBoxWebHttpResponse {
            val recorded = RecordedRequest(method, url, body, headers)
            requests.add(recorded)
            return handler(recorded)
        }
    }
}
