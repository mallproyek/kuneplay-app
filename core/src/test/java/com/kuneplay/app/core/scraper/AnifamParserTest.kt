package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamContainer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnifamParserTest {

    @Test
    fun parsesSearchAndHomeRows() {
        val search = """
            {"data":[{"id":409,"slug":"release-that-witch","title":"Release that Witch","poster":"/storage/media/2026/10/release-that-witch.webp","type":"ONA","eps":8,"rating":"PG-13","score":8.21}]}
        """.trimIndent()
        val items = AnifamParser.parseSearch(search, "AniFam")
        assertEquals(1, items.size)
        assertEquals("anifam:409", items[0].id)
        assertEquals("Release that Witch", items[0].title)
        assertEquals(MediaType.ANIME, items[0].type)
        assertEquals("https://anifam.net/storage/media/2026/10/release-that-witch.webp", items[0].posterUrl)
        assertEquals("8.21", items[0].rating)

        val home = """
            {"spotlight":[{"id":1,"slug":"a","title":"A","poster":"/p/a.webp","type":"TV","score":8.0}],
             "trending":[{"id":2,"slug":"b","title":"B","poster":"/p/b.webp","type":"ONA","score":7.5}]}
        """.trimIndent()
        val rows = AnifamParser.parseHome(home, "AniFam")
        assertEquals(2, rows.size)
        assertEquals("Spotlight", rows[0].title)
        assertEquals("Trending", rows[1].title)
    }

    @Test
    fun parsesDetailEpisodesAndPlayStreams() {
        val detail = """
            {"id":409,"slug":"release-that-witch","title":"Release that Witch","poster":"/storage/p.webp",
             "synopsis":"Sinopsis","type":"ONA","score":8.21,"rating":"PG-13","duration":"22m",
             "aired":"Mar 2, 2026 to ?","genres":[{"name":"Fantasy"}],"studios":["Thundray"],"dub":0}
        """.trimIndent()
        val episodesBody = """
            {"data":[{"id":2871,"number":1,"title":"Episode 1","has_sub":true,"dub_langs":["hi"]},
                     {"id":2872,"number":2,"title":"Episode 2","has_sub":true,"dub_langs":[]}]}
        """.trimIndent()
        val episodes = AnifamParser.parseEpisodes(episodesBody, "AniFam")
        assertEquals(2, episodes.size)
        assertEquals("afm:2871", episodes[0].data)
        val item = AnifamParser.parseSearch(
            """{"data":[{"id":409,"slug":"release-that-witch","title":"Release that Witch","poster":"/p.webp","type":"ONA","score":8.21}]}""",
            "AniFam"
        ).single()
        val parsedDetail = AnifamParser.parseDetail(detail, item, episodes, "AniFam")
        assertEquals(2026, parsedDetail.year)
        assertEquals("Sinopsis", parsedDetail.synopsis)
        assertEquals(listOf("Fantasy"), parsedDetail.genres)
        assertEquals(2, parsedDetail.episodes.size)

        val play = """
            {"episode_id":2871,"sources":[{
              "kind":"hls","server":"AniFam",
              "url":"https://hls.dramahot.top/p/x/master.m3u8?v=1",
              "mirrors":["https://hls.dramahot.top/v/x/master.m3u8?v=1"],
              "media_headers":{"Referer":"https://zokoanime.video/"},
              "qualities":[{"height":1080,"bandwidth":5300000}],
              "subtitles":[{"lang":"en","label":"English","url":"https://hls.dramahot.top/subs/en.vtt","default":true}]
            }]}
        """.trimIndent()
        val result = AnifamParser.parsePlay(play)
        assertEquals(2, result.streams.size)
        val first = result.streams[0]
        assertEquals(StreamContainer.HLS, first.container)
        assertTrue(first.isM3u8)
        assertEquals("https://zokoanime.video/", first.headers["Referer"])
        assertEquals(1, result.subtitles.size)
        assertEquals("English", result.subtitles[0].name)
    }
}
