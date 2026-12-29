package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ScraperParserTest {

    @Test
    fun animestreamSearchParsesItems() {
        val html = """
            <div class="listupd">
              <article class="bs">
                <div class="bsx">
                  <a itemprop="url" href="/anime/black-torch/" title="Black Torch">
                    <img src="https://example.test/poster.jpg" />
                  </a>
                  <div class="tt"><h2>Black Torch</h2></div>
                </div>
              </article>
            </div>
        """.trimIndent()
        val items = AnimestreamParser.parseSearchItems(
            html = html,
            baseUrl = "https://otakudesu.li/",
            providerName = "Otakudesu",
            type = MediaType.ANIME
        )
        assertEquals(1, items.size)
        assertEquals("Black Torch", items[0].title)
        assertEquals("https://otakudesu.li/anime/black-torch/", items[0].url)
        assertEquals("Otakudesu", items[0].provider)
    }

    @Test
    fun animestreamParsesEpisodesSortedAscending() {
        val html = """
            <div class="eplister">
              <ul>
                <li><a href="/ep-2/"><div class="epl-num">2</div><div class="epl-title">Episode 2</div></a></li>
                <li><a href="/ep-1/"><div class="epl-num">1</div><div class="epl-title">Episode 1</div></a></li>
              </ul>
            </div>
        """.trimIndent()
        val episodes = AnimestreamParser.parseEpisodeItems(html, "https://samehadaku.li/anime/test/")
        assertEquals(listOf(1, 2), episodes.map { it.episodeNumber })
        assertEquals("https://samehadaku.li/ep-1/", episodes[0].data)
    }

    @Test
    fun animestreamParsesBase64MirrorOptions() {
        val iframe = """<iframe src="https://ok.ru/videoembed/123"></iframe>"""
        val encoded = Base64.getEncoder().encodeToString(iframe.toByteArray())
        val html = """<select class="mirror"><option value="$encoded">OK.ru</option></select>"""
        val embeds = AnimestreamParser.parseRawEmbeds(html, "https://anichin.moe/episode-1/")
        assertEquals(1, embeds.size)
        assertEquals("https://ok.ru/videoembed/123", embeds[0].second)
        assertEquals("OK.ru", embeds[0].first)
    }

    @Test
    fun animestreamParsesSamehadakuTopDataPage() {
        val html = """<div data-page="{&quot;component&quot;:&quot;Anime/Show&quot;,&quot;props&quot;:{&quot;anime&quot;:{&quot;episodes&quot;:[{&quot;number&quot;:9,&quot;title&quot;:&quot;Black Torch Episode 9&quot;}]}}}"></div>"""
        val episodes = AnimestreamParser.parseSamehadakuTopEpisodes(html, "https://samehadaku.top/anime/black-torch")
        assertEquals(1, episodes.size)
        assertEquals(9, episodes[0].episodeNumber)
        assertEquals("samehadaku-top:https://samehadaku.top/anime/black-torch|9", episodes[0].data)
    }

    @Test
    fun extractsDirectUrlsFromEmbedPages() {
        val blogger = """var x = &quot;https://rr1---sn.googlevideo.com/videoplayback?expire=123\u0026itag=18&quot;;"""
        assertEquals(
            "https://rr1---sn.googlevideo.com/videoplayback?expire=123&itag=18",
            AnimestreamParser.extractBloggerDirectUrl(blogger)
        )

        val okRu = """&quot;hlsManifestUrl&quot;:&quot;https://ok6-13.vkuser.net/video.m3u8?cmd=videoPlayerCdn\u0026sig=abc&quot;"""
        assertEquals(
            "https://ok6-13.vkuser.net/video.m3u8?cmd=videoPlayerCdn&sig=abc",
            AnimestreamParser.extractOkRuHlsUrl(okRu)
        )

        val dmJson = """{"qualities":{"auto":[{"type":"application/x-mpegURL","url":"https://dmxleo.dailymotion.com/cdn/manifest/video/xc8o34m.m3u8?auth=1"}]}}"""
        assertEquals(
            "https://dmxleo.dailymotion.com/cdn/manifest/video/xc8o34m.m3u8?auth=1",
            AnimestreamParser.extractDailymotionHlsUrl(dmJson)
        )
        assertEquals(
            "k6hSiu7ga2HmxDO5C5g",
            AnimestreamParser.extractDailymotionVideoId("https://geo.dailymotion.com/player/xid0t.html?video=k6hSiu7ga2HmxDO5C5g")
        )
        assertEquals(
            "k6W8cAW67maXdhKNSn0",
            AnimestreamParser.extractDailymotionVideoId("https://player.nunadrama.sbs/index.php?video=k6W8cAW67maXdhKNSn0&autoplay=1&mute=1")
        )
    }

    @Test
    fun lk21ParsesSearchResponse() {
        val body = """{"totalPages":1,"data":[{"slug":"peanuts-movie-2015","title":"The Peanuts Movie (2015)","type":"movie","poster":"2015/12/poster.jpg","year":2015},{"slug":"call-me-bae-2024","title":"Call Me Bae (2024) - Series","type":"series","poster":"2024/09/poster.jpg","year":2024}]}"""
        val items = Lk21Parser.parseSearchResponse(body, "LK21")
        assertEquals(2, items.size)
        assertEquals(MediaType.MOVIE, items[0].type)
        assertEquals("https://tv14.lk21official.cc/peanuts-movie-2015", items[0].url)
        assertEquals(MediaType.TV_SERIES, items[1].type)
        assertEquals("https://tv1.nontondrama.vip/call-me-bae-2024", items[1].url)
    }

    @Test
    fun lk21ParsesDramaEpisodesFromSeasonData() {
        val scriptJson = """{"1":[{"s":1,"episode_no":2,"title":"Call Me Bae S1E2","slug":"call-me-bae-season-1-episode-2-2024"},{"s":1,"episode_no":1,"title":"Call Me Bae S1E1","slug":"call-me-bae-season-1-episode-1-2024"}],"2":[{"s":2,"episode_no":1,"title":"Call Me Bae S2E1","slug":"call-me-bae-season-2-episode-1-2024"}]}"""
        val html = """<script id="season-data" type="application/json">$scriptJson</script>"""
        val data = Lk21Parser.parseSeasonData(html)
        assertNotNull(data)
        val episodes = Lk21Parser.parseDramaEpisodes(data!!, "https://tv1.nontondrama.vip")
        assertEquals(3, episodes.size)
        assertEquals(1, episodes[0].seasonNumber)
        assertEquals(1, episodes[0].episodeNumber)
        assertEquals("https://tv1.nontondrama.vip/call-me-bae-season-1-episode-1-2024", episodes[0].data)
        assertEquals(2, episodes[2].seasonNumber)
    }

    @Test
    fun lk21ParsesVideoNodeServersAndParams() {
        val html = """
            <div data-server="p2p" data-url="https://videonode.de/iframe3/p2p/abc123"></div>
            <div data-server="hydrax" data-url="https://videonode.de/iframe3/hydrax/xyz789"></div>
            <div data-server="other" data-url="https://example.test/iframe"></div>
            <script>var host = "p2p"; var id = "abc123";</script>
        """.trimIndent()
        val servers = Lk21Parser.parseVideoNodeServers(html, "https://tv14.lk21official.cc/movie")
        assertEquals(2, servers.size)
        assertEquals("p2p", servers[0].first)
        assertEquals("https://videonode.de/iframe3/p2p/abc123", servers[0].second)
        val params = Lk21Parser.parseVideonodeParams(html)
        assertEquals("p2p" to "abc123", params)
        assertEquals(
            "https://stream.playcdn.de/playlist/c62c997108b8f71bdffc85dc2efe06e2/4/480.m3u8?x=1",
            Lk21Parser.parseJsonStringField(
                """{"status":"success","fileUrl":"https://stream.playcdn.de/playlist/c62c997108b8f71bdffc85dc2efe06e2/4/480.m3u8?x=1"}""",
                "fileUrl"
            )
        )
        assertTrue(Lk21Parser.parseYear("The Peanuts Movie (2015)") == 2015)
    }
}
