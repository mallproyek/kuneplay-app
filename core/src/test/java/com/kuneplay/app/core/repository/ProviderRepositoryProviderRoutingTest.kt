package com.kuneplay.app.core.repository

import com.kuneplay.app.core.model.CastMember
import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.UniversalPlugin
import com.kuneplay.app.core.registry.PluginRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ProviderRepositoryProviderRoutingTest {

    @Test
    fun scopedSearch_isolatesActiveProviderFailure() = runBlocking {
        val failing = object : UniversalPlugin {
            override val name: String = "FailingActive"
            override val mainUrl: String = "https://failing.test"
            override val supportedTypes: Set<MediaType> = setOf(MediaType.MOVIE)
            override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
            override suspend fun search(query: String): List<MediaItem> = throw IOException("offline")
            override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
                throw UnsupportedOperationException()
            override suspend fun getStreamLinks(episodeData: String): StreamResult = StreamResult(emptyList())
        }
        val repository = ProviderRepository(PluginRegistry(listOf(failing)))

        val results = repository.search("batman", isGlobal = false)

        assertTrue(results.isEmpty())
        assertEquals(
            1L,
            repository.providerManager.healthSnapshot()["FailingActive"]?.totalFailures
        )
    }

    @Test
    fun details_routeByCategoryAndFallbackFromBrokenProvider() = runBlocking {
        val activeMovie = simplePlugin("MovieOnly", setOf(MediaType.MOVIE))
        val brokenAnime = object : UniversalPlugin {
            override val name: String = "BrokenAnime"
            override val mainUrl: String = "https://broken.test"
            override val supportedTypes: Set<MediaType> = setOf(MediaType.ANIME)
            override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
            override suspend fun search(query: String): List<MediaItem> = emptyList()
            override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = throw IOException("broken")
            override suspend fun getStreamLinks(episodeData: String): StreamResult = StreamResult(emptyList())
        }
        val healthyAnime = object : UniversalPlugin {
            override val name: String = "HealthyAnime"
            override val mainUrl: String = "https://healthy.test"
            override val supportedTypes: Set<MediaType> = setOf(MediaType.ANIME)
            override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
            override suspend fun search(query: String): List<MediaItem> = emptyList()
            override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = completeAnimeDetail(mediaItem)
            override suspend fun getStreamLinks(episodeData: String): StreamResult = StreamResult(emptyList())
        }
        val registry = PluginRegistry(listOf(activeMovie))
        registry.registerPlugin(brokenAnime)
        registry.registerPlugin(healthyAnime)
        val repository = ProviderRepository(registry)

        val detail = repository.getDetails(
            MediaItem(
                id = "tmdb:603",
                title = "Anime Test",
                url = "https://example.test/anime",
                posterUrl = null,
                type = MediaType.ANIME,
                provider = "MissingProvider"
            )
        )

        assertEquals("HealthyAnime", detail.provider)
        assertEquals("Anime Test", detail.title)
        assertEquals(1L, repository.providerManager.healthSnapshot()["BrokenAnime"]?.totalFailures)
        assertEquals(1L, repository.providerManager.healthSnapshot()["HealthyAnime"]?.totalSuccesses)
    }

    private fun simplePlugin(
        name: String,
        types: Set<MediaType>
    ): UniversalPlugin = object : UniversalPlugin {
        override val name: String = name
        override val mainUrl: String = "https://example.test/$name"
        override val supportedTypes: Set<MediaType> = types
        override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
        override suspend fun search(query: String): List<MediaItem> = emptyList()
        override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
            throw UnsupportedOperationException()
        override suspend fun getStreamLinks(episodeData: String): StreamResult = StreamResult(emptyList())
    }

    private fun completeAnimeDetail(mediaItem: MediaItem): MediaDetail = MediaDetail(
        id = "healthy-anime-1",
        title = mediaItem.title,
        url = mediaItem.url,
        posterUrl = mediaItem.posterUrl,
        backdropUrl = null,
        type = MediaType.ANIME,
        year = 2024,
        synopsis = "Synopsis",
        genres = listOf("Anime"),
        episodes = listOf(
            EpisodeItem(
                id = "healthy-anime-1:1:1",
                title = "Episode 1",
                seasonNumber = 1,
                episodeNumber = 1,
                data = "afm:1",
                thumbnail = "https://example.test/thumb.jpg"
            )
        ),
        rating = "8.0",
        provider = "HealthyAnime",
        cast = listOf(CastMember(id = "cast-1", name = "Actor")),
        logoUrl = "https://example.test/logo.png",
        imdbId = "tt1234567",
        rottenTomatoesRating = "90%",
        trailerUrl = "https://example.test/trailer"
    )
}
