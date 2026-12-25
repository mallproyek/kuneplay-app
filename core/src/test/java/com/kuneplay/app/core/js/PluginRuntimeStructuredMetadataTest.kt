package com.kuneplay.app.core.js

import com.kuneplay.app.core.model.StreamContainer
import com.kuneplay.app.core.streams.StreamParser
import com.kuneplay.app.core.streams.toStreamItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginRuntimeStructuredMetadataTest {

    private val dummyScraper = PluginScraper(
        id = "repo_euth:test_provider",
        name = "TestProvider",
        repoId = "repo_euth"
    )

    @Test
    fun `parseJsonResults preserves structured v3_1_0 metadata and subtitles`() {
        val raw = """
            [
              {
                "name": "HubCloud",
                "title": "Dune.2021.2160p.WEB-DL.DV.HEVC.Atmos.mkv",
                "url": "https://cdn.example.com/movie/dune.mkv",
                "quality": "2160p",
                "size": "18.4 GB",
                "language": "English",
                "description": "4K WEB-DL · English / Hindi Dual Audio · Dolby Vision",
                "server": "HubCloud",
                "subServer": "PixelServer",
                "streamType": "Direct",
                "isAdaptive": false,
                "hdrType": "DV",
                "codec": "HEVC",
                "audioFormat": "Dolby Atmos",
                "sourceType": "WEB-DL",
                "tags": ["10bit", "IMAX"],
                "subtitles": [
                  {
                    "url": "https://subs.example.com/dune.en.vtt",
                    "language": "English",
                    "name": "English [CC]"
                  }
                ]
              }
            ]
        """.trimIndent()

        val results = PluginRuntime.parseJsonResults(raw, scraperId = "test_provider")
        assertEquals(1, results.size)
        val item = results[0]
        assertEquals("4K WEB-DL · English / Hindi Dual Audio · Dolby Vision", item.description)
        assertEquals("HubCloud", item.server)
        assertEquals("PixelServer", item.subServer)
        assertEquals("Direct", item.streamType)
        assertEquals(false, item.isAdaptive)
        assertEquals("DV", item.hdrType)
        assertEquals("HEVC", item.codec)
        assertEquals("Dolby Atmos", item.audioFormat)
        assertEquals("WEB-DL", item.sourceType)
        assertEquals(listOf("10bit", "IMAX"), item.tags)
        assertEquals(1, item.subtitles?.size)

        val source = item.toStreamSource()
        assertEquals("HubCloud › PixelServer", source.serverName)
        assertEquals("HubCloud", source.primaryServer)
        assertEquals("PixelServer", source.subServer)
        assertEquals("Direct", source.streamType)
        assertEquals(false, source.isAdaptive)
        assertEquals("DV", source.hdrType)
        assertEquals("HEVC", source.codec)
        assertEquals("Dolby Atmos", source.audioFormat)
        assertEquals("WEB-DL", source.sourceType)
        assertEquals(listOf("10bit", "IMAX"), source.tags)
        assertEquals(StreamContainer.MKV, source.container)
    }

    @Test
    fun `parseJsonResults keeps legacy minimal plugin schema working cleanly`() {
        val raw = """
            {
              "streams": [
                {
                  "title": "Server 1",
                  "name": "VidLink",
                  "url": "https://stream.example.com/master.m3u8",
                  "quality": "1080p"
                }
              ]
            }
        """.trimIndent()

        val results = PluginRuntime.parseJsonResults(raw, scraperId = "legacy", targetTitle = "Inception")
        assertEquals(1, results.size)
        val res = results[0]
        assertEquals("Inception", res.title)
        assertEquals("VidLink", res.name)
        assertEquals("1080p", res.quality)
        assertNull(res.description)
        assertNull(res.server)
        assertNull(res.subServer)
        assertNull(res.streamType)
        assertNull(res.isAdaptive)
        assertNull(res.hdrType)
        assertNull(res.codec)
        assertNull(res.audioFormat)
        assertNull(res.sourceType)
        assertNull(res.tags)

        val streamItem = res.toStreamItem(dummyScraper)
        assertEquals(StreamContainer.HLS, streamItem.container)
        assertEquals("1080p FHD", streamItem.quality)
        assertFalse(streamItem.description.isNullOrBlank())
    }

    @Test
    fun `toStreamItem fixes 4KHDHub and DS4K false 4K resolution detection`() {
        val res1080Hub = PluginRuntimeResult(
            title = "4KHDHub · Avengers Doomsday 1080p WEB-DL x264",
            name = "4KHDHub",
            url = "https://cdn.example.com/avengers.mp4"
        ).toStreamItem(dummyScraper)
        assertEquals("1080p FHD", res1080Hub.quality)

        val res1080Ds4k = PluginRuntimeResult(
            title = "ShowBox DS4K 1080p HEVC",
            name = "DS4K Release",
            url = "https://cdn.example.com/ds4k.mkv"
        ).toStreamItem(dummyScraper)
        assertEquals("1080p FHD", res1080Ds4k.quality)

        val res720Hub = PluginRuntimeResult(
            title = "4KHDHub 720p HD",
            url = "https://cdn.example.com/movie_720p.mp4"
        ).toStreamItem(dummyScraper)
        assertEquals("720p HD", res720Hub.quality)

        val resTrue4k = PluginRuntimeResult(
            title = "4KHDHub 2160p BluRay REMUX",
            url = "https://cdn.example.com/movie_2160p.mkv"
        ).toStreamItem(dummyScraper)
        assertEquals("4K 2160p", resTrue4k.quality)
    }

    @Test
    fun `StreamParser fixes 4KHDHub and DS4K resolution detection and preserves structured fields`() {
        val payload = """
            {
              "streams": [
                {
                  "name": "4KHDHub",
                  "title": "4KHDHub DS4K Movie 1080p BluRay",
                  "url": "https://cdn.example.com/video.mp4",
                  "server": "4KHDHub",
                  "subServer": "Mirror 1",
                  "streamType": "Direct MP4",
                  "isAdaptive": false,
                  "hdrType": "HDR10",
                  "codec": "HEVC",
                  "audioFormat": "DDP 5.1",
                  "sourceType": "BluRay",
                  "tags": ["10bit"]
                }
              ]
            }
        """.trimIndent()

        val items = StreamParser.parse(payload, "4KHDHub", "plugin.4khdhub")
        assertEquals(1, items.size)
        val item = items[0]
        assertEquals("1080p FHD", item.quality)
        assertEquals(StreamContainer.MP4, item.container)
        assertEquals("4KHDHub", item.server)
        assertEquals("Mirror 1", item.subServer)
        assertEquals("Direct MP4", item.streamType)
        assertEquals(false, item.isAdaptive)
        assertEquals("HDR10", item.hdrType)
        assertEquals("HEVC", item.codec)
        assertEquals("DDP 5.1", item.audioFormat)
        assertEquals("BluRay", item.sourceType)
        assertEquals(listOf("10bit"), item.tags)
    }

    @Test
    fun `toStreamItem populates container description both subtitles and structured badges`() {
        val sub = PluginSubtitleResult(
            url = "https://subs.example.com/en.srt",
            language = "en",
            name = "English"
        )
        val structured = PluginRuntimeResult(
            title = "File.mkv",
            name = "GDFlix",
            url = "https://cdn.example.com/stream.mkv?token=abc",
            type = "direct",
            description = "Custom Plugin Description · ENG · 10bit",
            server = "GDFlix",
            subServer = "Mirror 2",
            streamType = "Direct MKV",
            isAdaptive = false,
            hdrType = "HDR10+",
            codec = "HEVC",
            audioFormat = "DDP 5.1",
            sourceType = "BluRay",
            tags = listOf("10bit"),
            subtitles = listOf(sub)
        ).toStreamItem(dummyScraper)

        assertEquals(StreamContainer.MKV, structured.container)
        assertEquals("Custom Plugin Description · ENG · 10bit", structured.description)
        assertEquals("GDFlix › Mirror 2", structured.name)
        assertEquals("GDFlix", structured.server)
        assertEquals("Mirror 2", structured.subServer)
        assertEquals("Direct MKV", structured.streamType)
        assertEquals(false, structured.isAdaptive)
        assertEquals("HDR10+", structured.hdrType)
        assertEquals("HEVC", structured.codec)
        assertEquals("DDP 5.1", structured.audioFormat)
        assertEquals("BluRay", structured.sourceType)
        assertEquals(listOf("10bit"), structured.tags)
        assertEquals(1, structured.externalSubtitles.size)
        assertEquals(1, structured.subtitles.size)
        assertEquals(structured.externalSubtitles, structured.subtitles)
        assertTrue(structured.audioLanguages.contains("ENG"))
    }
}
