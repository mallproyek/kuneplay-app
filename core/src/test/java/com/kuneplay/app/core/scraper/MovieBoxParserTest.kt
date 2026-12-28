package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.model.AudioReleaseType
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamContainer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MovieBoxParserTest {

    @Test
    fun signerMatchesReferenceVectors() {
        val ts = 1_700_000_000_000L
        assertEquals(
            "1700000000000,e41bb805cc23fdc5541917da93d608d5",
            MovieBoxSigner.generateClientToken(ts)
        )
        assertEquals(
            "170000000000000042.38cee5b5bf5223790645191f2c2689ce",
            MovieBoxSigner.generateClientBuild(ts, 42)
        )
        val url = "https://api.inmoviebox.com/wefeed-mobile-bff/x?b=2&a=1"
        val canonical = MovieBoxSigner.canonicalString(
            method = "GET",
            accept = "application/json",
            contentType = "application/json",
            url = url,
            body = null,
            timestampMs = ts
        )
        assertEquals(
            "GET\napplication/json\napplication/json\n\n1700000000000\n\n/wefeed-mobile-bff/x?a=1&b=2",
            canonical
        )
        assertEquals(
            "1700000000000|2|2TKSDWV9+eRMGskhAkMsSg==",
            MovieBoxSigner.generateSignature("GET", "application/json", "application/json", url, null, ts)
        )

        val body = """{"keyword":"avatar","page":1,"perPage":20,"subjectType":0,"tabId":"All"}"""
        val searchUrl = "https://apig.inmoviebox.com/wefeed-mobile-bff/subject-api/search/v2?page=1&perPage=20"
        assertEquals(
            "1700000000000|2|V65MAbJO1XjDDxDZd7rJcA==",
            MovieBoxSigner.generateSignature("POST", "application/json", "application/json", searchUrl, body, ts)
        )
        val headers = MovieBoxSigner.headers("POST", searchUrl, body, "tok", ts, "tag")
        assertEquals("Bearer tok", headers["Authorization"])
        assertEquals("2", headers["X-Play-Mode"])
        assertEquals("tag", headers["X-Client-Build"])
    }

    @Test
    fun parsesHomeRowsAndSearch() {
        val home = """
            {"code":0,"data":{"items":[
              {"type":"SUBJECTS_MOVIE","title":"Trending Movies","subjects":[
                {"subjectId":"8906247916759695608","subjectType":1,"title":"Avatar","releaseDate":"2009-12-18",
                 "genre":"Action,Adventure,Fantasy","cover":{"url":"https://img.test/avatar.jpg"},"imdbRatingValue":"7.9","countryName":"United States"}
              ]},
              {"type":"SUBJECTS_MOVIE","title":"Trending Chinese Donghua","subjects":[
                {"subjectId":"4149935036306966296","subjectType":2,"title":"Release That Witch","releaseDate":"2026-03-02",
                 "genre":"Action,Adventure,Fantasy","cover":{"url":"https://img.test/rw.jpg"},"imdbRatingValue":"9.3","countryName":"China","seNum":1,"stills":{"url":"https://img.test/rw-bg.jpg"}}
              ]},
              {"type":"FILTER","title":"Categories","subjects":[]}
            ]}}
        """.trimIndent()
        val rows = MovieBoxParser.parseHomeRows(home, "MovieBox")
        assertEquals(2, rows.size)
        assertEquals("Trending Movies", rows[0].title)
        assertEquals(MediaType.MOVIE, rows[0].items[0].type)
        assertEquals("2009", rows[0].items[0].year.toString())
        assertEquals("MovieBox", rows[0].subtitle)
        assertEquals(MediaType.ANIME, rows[1].items[0].type)
        assertEquals("https://img.test/rw-bg.jpg", rows[1].items[0].backdropUrl)

        val search = """
            {"code":0,"data":{"results":[
              {"topicType":"SUBJECT","subjects":[
                {"subjectId":"3380137095141441488","subjectType":2,"title":"Black Clover","releaseDate":"2017-10-03",
                 "genre":"Anime, Action, Adventure","cover":{"url":"https://img.test/bc.jpg"},"countryName":"Japan","imdbRatingValue":"7.1"},
                {"subjectId":"1111111111111111111","subjectType":6,"title":"Avatar Song","genre":"Music","cover":{"url":"https://img.test/song.jpg"}}
              ]}
            ]}}
        """.trimIndent()
        val items = MovieBoxParser.parseSearch(search, "MovieBox")
        assertEquals(1, items.size)
        assertEquals("Black Clover", items[0].title)
        assertEquals(MediaType.ANIME, items[0].type)
        assertEquals("2017", items[0].year.toString())
        assertEquals("MovieBox", items[0].provider)
    }

    @Test
    fun parsesDetailSeasonsAndEpisodes() {
        val detail = """
            {"code":0,"data":{
              "subjectId":"3380137095141441488","subjectType":2,"title":"Black Clover",
              "description":"Asta and Yuno were abandoned together.","releaseDate":"2017-10-03","durationSeconds":1420,
              "genre":"Anime, Action, Adventure","cover":{"url":"https://img.test/bc.jpg"},
              "stills":{"url":"https://img.test/bc-bg.jpg"},"countryName":"Japan","imdbRatingValue":"7.1",
              "contentRating":"TV-PG","subtitles":"English,Indonesian",
              "dubs":[{"lanName":"Original Audio","lanCode":"ja","original":true},{"lanName":"English dub","lanCode":"en","original":false}],
              "staffList":[
                {"staffId":"1","name":"Tatsuya Yoshihara","character":"Director","avatarUrl":""},
                {"staffId":"2","name":"Gakuto Kajiwara","character":"Asta","avatarUrl":"https://img.test/a.jpg"}
              ],
              "trailer":{"VideoAddress":{"url":"https://cdn.test/trailer.mp4"}}
            }}
        """.trimIndent()
        val seasons = """
            {"code":0,"data":{"subjectId":"3380137095141441488","seasons":[
              {"se":2,"maxEp":1,"allEp":"","resolutions":[]},
              {"se":1,"maxEp":2,"allEp":"2,1","resolutions":[]}
            ]}}
        """.trimIndent()
        val episodes = MovieBoxParser.parseSeasonInfo(seasons, "3380137095141441488")
        assertEquals(3, episodes.size)
        assertEquals(1, episodes[0].seasonNumber)
        assertEquals(1, episodes[0].episodeNumber)
        assertEquals("2", episodes[1].episodeNumber.toString())
        assertEquals("mbx:3380137095141441488:1:1", episodes[0].data)
        assertEquals("mbx:3380137095141441488:2:1", episodes[2].data)

        val parsed = MovieBoxParser.parseDetail(detail, "3380137095141441488", "MovieBox", episodes)
        assertEquals("Black Clover", parsed.title)
        assertEquals(MediaType.ANIME, parsed.type)
        assertEquals(2017, parsed.year)
        assertEquals("7.1", parsed.rating)
        assertEquals("https://img.test/bc-bg.jpg", parsed.backdropUrl)
        assertEquals("23:40", parsed.duration)
        assertEquals(listOf("Tatsuya Yoshihara"), parsed.directors)
        assertEquals(2, parsed.cast.size)
        assertTrue(parsed.availableAudioTypes.contains(AudioReleaseType.DUB))
        assertTrue(parsed.availableAudioTypes.contains(AudioReleaseType.SUB))
        assertEquals("https://cdn.test/trailer.mp4", parsed.trailerUrl)
        assertEquals(3, parsed.episodes.size)

        val payload = MovieBoxParser.parseEpisodePayload("mbx:3380137095141441488:2:5")
        assertEquals(Triple("3380137095141441488", 2, 5), payload)
    }

    @Test
    fun parsesRealDashStreamAndFiltersDecoy() {
        val playInfo = """
            {"code":0,"data":{"title":"Asta and Yuno","streams":[
              {"format":"DASH","id":"2845823543034661408",
               "url":"https://sbcdn3.hakunaymatata.com/low/480p/750983/v1/612084/index.mpd",
               "resolutions":"1080,720,480","size":"71608532","duration":1415,"codecName":"hevc",
               "signCookie":"Edge-Cache-Cookie=urlprefix=aHR0cHM6Ly9zYmNkbjMuaGFrdW5heW1hdGF0YS5jb20vbG93LzQ4MHAvNzUwOTgzL3YxLzYxMjA4NC8:sign=abc:t=1798437909"}
            ]}}
        """.trimIndent()
        val captions = """
            {"code":0,"data":{"extCaptions":[
              {"id":"1","lan":"en","lanName":"English","url":"https://cacdn.hakunaymatata.com/subtitle/en.srt"}
            ],"subjectId":"3380137095141441488"}}
        """.trimIndent()
        assertEquals("2845823543034661408", MovieBoxParser.firstStreamId(playInfo))

        val result = MovieBoxParser.parsePlayInfo(playInfo, captions)
        assertEquals(1, result.streams.size)
        val stream = result.streams[0]
        assertEquals("https://sbcdn3.hakunaymatata.com/low/480p/750983/v1/612084/index.mpd", stream.url)
        assertEquals("480p", stream.resolutionLabel)
        assertEquals(StreamContainer.DASH, stream.container)
        assertFalse(stream.isM3u8)
        assertTrue(stream.headers["Cookie"]?.startsWith("Edge-Cache-Cookie=urlprefix=") == true)
        assertEquals("hevc", stream.codec)
        assertEquals("68.3 MB", stream.size)
        assertEquals(1, result.subtitles.size)
        assertEquals("English", result.subtitles[0].name)
        assertEquals(1, stream.subtitles.size)

        val decoy = """
            {"code":0,"data":{"streams":[
              {"format":"MP4","id":"1","url":"https://macdn.aoneroom.com/other/2026/10/10/80da52722ee7de7a4303290af6783424.mp4",
               "resolutions":"1080,720,480","size":"824720","duration":23,"codecName":"h264","signCookie":""}
            ]}}
        """.trimIndent()
        assertTrue(MovieBoxParser.parsePlayInfo(decoy).streams.isEmpty())
        assertTrue(MovieBoxParser.isDecoyUrl("https://macdn.aoneroom.com/other/2026/10/10/80da52722ee7de7a4303290af6783424.mp4"))

        val cookieWithDecoyUrl = """
            {"code":0,"data":{"streams":[
              {"format":"DASH","id":"2",
               "url":"https://macdn.aoneroom.com/other/2026/10/10/80da52722ee7de7a4303290af6783424.mp4",
               "duration":23,"codecName":"hevc",
               "signCookie":"Edge-Cache-Cookie=urlprefix=aHR0cHM6Ly9zYmNkbjMuaGFrdW5heW1hdGF0YS5jb20vZGFzaC8zMjY0NzcyNTg4MzMzMTU3NDI0XzBfMF8xMDgwX2gyNjVfNTYwLw:sign=abc:t=123"}
            ]}}
        """.trimIndent()
        val decoded = MovieBoxParser.decodeSignCookieUrlPrefix(
            "Edge-Cache-Cookie=urlprefix=aHR0cHM6Ly9zYmNkbjMuaGFrdW5heW1hdGF0YS5jb20vZGFzaC8zMjY0NzcyNTg4MzMzMTU3NDI0XzBfMF8xMDgwX2gyNjVfNTYwLw:sign=abc:t=123"
        )
        assertNotNull(decoded)
        val manifest = MovieBoxParser.parsePlayInfo(cookieWithDecoyUrl).streams.single()
        assertEquals(
            "https://sbcdn3.hakunaymatata.com/dash/3264772588333157424_0_0_1080_h265_560/index.mpd",
            manifest.url
        )
        assertEquals("1080p", manifest.resolutionLabel)
    }
}
