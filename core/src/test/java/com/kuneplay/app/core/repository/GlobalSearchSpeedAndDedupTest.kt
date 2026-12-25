package com.kuneplay.app.core.repository

import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.UniversalPlugin
import com.kuneplay.app.core.registry.PluginRegistry
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalSearchSpeedAndDedupTest {

    @Test
    fun deduplicateSearchResults_prefersFirstCanonicalEntryAndDeduplicatesCrossSourceDuplicates() {
        val tmdbMatrix = MediaItem(
            id = "603",
            title = "The Matrix",
            url = "tmdb://603",
            posterUrl = "https://image.tmdb.org/t/p/w780/matrix.jpg",
            type = MediaType.MOVIE,
            year = 1999,
            provider = "tmdb"
        )
        val stremioMatrix = MediaItem(
            id = "tt0133093",
            title = "The Matrix:",
            url = "tt0133093",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 1999,
            provider = "Cinemeta"
        )
        val pluginTmdbPrefixed = MediaItem(
            id = "tmdb:603",
            title = "The Matrix",
            url = "https://plugin.example/matrix",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 1999,
            provider = "PluginA"
        )
        val dune1984 = MediaItem(
            id = "841",
            title = "Dune",
            url = "tmdb://841",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 1984,
            provider = "tmdb"
        )
        val dune2021 = MediaItem(
            id = "438631",
            title = "Dune",
            url = "tmdb://438631",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 2021,
            provider = "tmdb"
        )
        val batmanSeries = MediaItem(
            id = "2098",
            title = "The Batman",
            url = "tmdb://2098",
            posterUrl = null,
            type = MediaType.TV_SERIES,
            year = 2004,
            provider = "tmdb"
        )
        val batmanMovie = MediaItem(
            id = "414906",
            title = "The Batman",
            url = "tmdb://414906",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 2022,
            provider = "tmdb"
        )
        val undatedLiveTv1 = MediaItem(
            id = "ch-1",
            title = "Sports HD",
            url = "live://1",
            posterUrl = null,
            type = MediaType.LIVE_TV,
            year = null,
            provider = "LiveAddon"
        )
        val undatedLiveTv2 = MediaItem(
            id = "ch-2",
            title = "Sports HD",
            url = "live://2",
            posterUrl = null,
            type = MediaType.LIVE_TV,
            year = null,
            provider = "BackupAddon"
        )

        val deduped = deduplicateSearchResults(
            listOf(
                tmdbMatrix,
                stremioMatrix,
                pluginTmdbPrefixed,
                dune1984,
                dune2021,
                batmanSeries,
                batmanMovie,
                undatedLiveTv1,
                undatedLiveTv2
            )
        )

        assertEquals(7, deduped.size)
        assertEquals(listOf("603", "841", "438631", "2098", "414906", "ch-1", "ch-2"), deduped.map { it.id })
    }

    @Test
    fun globalSearch_doesNotHangPastSecondaryCap_whenPluginStalls() = runBlocking {
        val registry = PluginRegistry()
        registry.registerPlugin(object : UniversalPlugin {
            override val name = "FastLive"
            override val mainUrl = "https://fast.local"
            override val supportedTypes = setOf(MediaType.LIVE_TV)
            override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
            override suspend fun search(query: String): List<MediaItem> = listOf(
                MediaItem(id = "fast-1", title = "Fast Live Channel", url = "https://fast.local/1", posterUrl = null, type = MediaType.LIVE_TV)
            )
            override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = throw UnsupportedOperationException()
            override suspend fun getStreamLinks(episodeData: String): StreamResult = throw UnsupportedOperationException()
        })
        registry.registerPlugin(object : UniversalPlugin {
            override val name = "HangingPlugin"
            override val mainUrl = "https://hang.local"
            override val supportedTypes = setOf(MediaType.MOVIE)
            override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
            override suspend fun search(query: String): List<MediaItem> {
                delay(20_000L)
                return emptyList()
            }
            override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = throw UnsupportedOperationException()
            override suspend fun getStreamLinks(episodeData: String): StreamResult = throw UnsupportedOperationException()
        })

        val repo = ProviderRepository(registry)
        val startMs = System.currentTimeMillis()
        val results = repo.search("Fast", isGlobal = true)
        val elapsedMs = System.currentTimeMillis() - startMs

        assertTrue("Expected fast plugin item to survive despite slow peer", results.any { it.id == "fast-1" })
        assertTrue("Expected bounded wait well under 10s, took ${elapsedMs}ms", elapsedMs < 9_500L)
    }
}
