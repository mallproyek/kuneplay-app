package com.kuneplay.app.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DohDnsTest {

    @Test
    fun parseDnsJson_extractsIpv4ARecordsWithoutReflection() {
        val payload = """
            {
              "Status": 0,
              "Answer": [
                { "name": "image.tmdb.org.", "type": 5, "TTL": 300, "data": "tmdb.cdn.net." },
                { "name": "tmdb.cdn.net.", "type": 1, "TTL": 300, "data": "104.16.61.155" },
                { "name": "tmdb.cdn.net.", "type": 1, "TTL": 300, "data": "104.16.62.155" }
              ]
            }
        """.trimIndent()

        val addresses = DohDns().parseDnsJson(payload, "image.tmdb.org")
        assertEquals(2, addresses.size)
        assertEquals("image.tmdb.org", addresses[0].hostName)
        assertEquals("104.16.61.155", addresses[0].hostAddress)
        assertEquals("104.16.62.155", addresses[1].hostAddress)
    }

    @Test
    fun parseDnsJson_returnsEmptyOnNonZeroStatusOrMalformedPayload() {
        val nxdomain = """{"Status":3,"Answer":[]}"""
        assertTrue(DohDns().parseDnsJson(nxdomain, "missing.invalid").isEmpty())
        assertTrue(DohDns().parseDnsJson("not-json", "missing.invalid").isEmpty())
    }

    @Test
    fun resolveMetadataCacheMaxAgeSeconds_assignsSmartPerEndpointTtls() {
        val tmdbHost = "api.themoviedb.org"

        // 30 days: external_ids & find
        assertEquals(2_592_000, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/movie/550/external_ids"))
        assertEquals(2_592_000, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/tv/1399/external_ids"))
        assertEquals(2_592_000, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/find/tt0137523"))

        // 14 days: images & person profiles
        assertEquals(1_209_600, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/movie/550/images"))
        assertEquals(1_209_600, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/tv/1399/images"))
        assertEquals(1_209_600, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/person/1892"))

        // 3 days: season; 7 days: movie/tv detail paths
        assertEquals(259_200, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/tv/1399/season/1"))
        assertEquals(604_800, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/movie/550"))
        assertEquals(604_800, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/tv/1399"))

        // 12 hours: discover, popular, top_rated, now_playing, upcoming
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/discover/movie"))
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/movie/popular"))
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/movie/top_rated"))
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/movie/now_playing"))
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/movie/upcoming"))

        // 6 hours: trending, default TMDB fallback, Nuvio catalogs, Cinemeta & configured static CDN; 24 hours: Nuvio meta & IMDb suggestions
        assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/trending/all/day"))
        assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/genre/movie/list"))
        assertEquals(86_400, resolveMetadataCacheMaxAgeSeconds("catalog.nuvio.tv", "/meta/movie/tt0137523.json"))
        assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds("catalog.nuvio.tv", "/catalog/movie/popular-movies/search=dune.json"))
        assertEquals(86_400, resolveMetadataCacheMaxAgeSeconds("v3.sg.media-imdb.com", "/suggestion/b/breaking%20bad.json"))
        assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds("v3-cinemeta.strem.io", "/meta/series/tt0944947.json"))

        com.kuneplay.app.core.util.TmdbBridge.configureStaticCatalog("https://catalog.example.test/static")
        try {
            assertEquals(21_600, resolveMetadataCacheMaxAgeSeconds("catalog.example.test", "/static/home_global.json"))
        } finally {
            com.kuneplay.app.core.util.TmdbBridge.configureStaticCatalog("")
        }

        // 12 hours: search
        assertEquals(43_200, resolveMetadataCacheMaxAgeSeconds(tmdbHost, "/3/search/multi"))

        // Non-metadata and unconfigured hosts return null
        assertNull(resolveMetadataCacheMaxAgeSeconds("example.com", "/3/movie/550"))
    }
}
