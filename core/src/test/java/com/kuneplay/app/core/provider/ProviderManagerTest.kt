package com.kuneplay.app.core.provider

import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.UniversalPlugin
import com.kuneplay.app.core.registry.PluginRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class ProviderManagerTest {

    @Test
    fun categoryRouting_filtersBySupportedTypesAndKeepsActiveFirstWhenCompatible() {
        val registry = PluginRegistry(listOf(fakePlugin("MovieOnly", setOf(MediaType.MOVIE))))
        val manager = ProviderManager(registry)
        registry.registerPlugin(fakePlugin("AniFam", setOf(MediaType.ANIME, MediaType.TV_SERIES)))
        registry.registerPlugin(fakePlugin("MovieBox", setOf(MediaType.MOVIE, MediaType.TV_SERIES, MediaType.ANIME)))
        registry.registerPlugin(fakePlugin("LK21", setOf(MediaType.MOVIE, MediaType.TV_SERIES)))

        assertEquals(
            listOf("MovieOnly", "MovieBox", "LK21"),
            manager.resolveCandidates(ProviderCategory.MOVIES).map { it.name }
        )
        assertEquals(
            listOf("AniFam", "MovieBox"),
            manager.resolveCandidates(ProviderCategory.ANIME).map { it.name }
        )
        assertEquals(
            listOf("MovieBox", "AniFam", "LK21"),
            manager.resolveCandidates(ProviderCategory.TV_SHOWS).map { it.name }
        )

        // Explicit provider selection and disabled filters keep legacy behavior.
        assertEquals(
            listOf("MovieOnly"),
            manager.resolveCandidates(ProviderCategory.ANIME, "MovieOnly").map { it.name }
        )
        assertEquals(
            listOf("AniFam", "MovieBox"),
            manager.resolveCandidates(ProviderCategory.ANIME, "tmdb").map { it.name }
        )

        registry.setPluginEnabled("AniFam", false)
        assertEquals(
            listOf("MovieBox"),
            manager.resolveCandidates(ProviderCategory.ANIME).map { it.name }
        )
    }

    @Test
    fun categoryMapping_handlesMediaTypeAndPlayerLabels() {
        assertEquals(ProviderCategory.MOVIES, ProviderCategory.fromMediaType(MediaType.MOVIE))
        assertEquals(ProviderCategory.TV_SHOWS, ProviderCategory.fromMediaType(MediaType.TV_SERIES))
        assertEquals(ProviderCategory.ANIME, ProviderCategory.fromMediaType(MediaType.ANIME))
        assertEquals(ProviderCategory.LIVE_TV, ProviderCategory.fromMediaType(MediaType.LIVE_TV))
        assertEquals(ProviderCategory.ALL, ProviderCategory.fromMediaType(null))

        assertEquals(ProviderCategory.MOVIES, ProviderCategory.fromMediaTypeLabel("movie"))
        assertEquals(ProviderCategory.TV_SHOWS, ProviderCategory.fromMediaTypeLabel("tv"))
        assertEquals(ProviderCategory.ANIME, ProviderCategory.fromMediaTypeLabel("anime"))
        assertEquals(ProviderCategory.LIVE_TV, ProviderCategory.fromMediaTypeLabel("live_tv"))
        assertEquals(ProviderCategory.TV_SHOWS, ProviderCategory.fromMediaTypeLabel(null, hasEpisodicContext = true))
        assertEquals(ProviderCategory.ALL, ProviderCategory.fromMediaTypeLabel(null, hasEpisodicContext = false))
    }

    @Test
    fun failureIsolation_recordsSanitizedHealthAndDeprioritizesCoolingProvider() = runBlocking {
        var now = 10_000L
        val active = fakePlugin("MovieBox", setOf(MediaType.MOVIE))
        val registry = PluginRegistry(listOf(active))
        val manager = ProviderManager(
            registry = registry,
            baseCooldownMs = 1_000L,
            maxCooldownMs = 4_000L,
            clock = { now }
        )
        registry.registerPlugin(fakePlugin("LK21", setOf(MediaType.MOVIE)))

        val failure = manager.runIsolated(active, "search", timeoutMs = 500L) {
            throw IOException("request failed https://example.test/path?token=secret-value")
        }
        assertTrue(failure is ProviderCallResult.Failure)
        assertNull(failure.valueOrNull())

        val health = manager.healthSnapshot()["MovieBox"]
        assertTrue(health != null)
        assertEquals(1, health!!.consecutiveFailures)
        assertTrue(health.isCoolingDown(now))
        assertFalse(health.lastErrorMessage.orEmpty().contains("secret-value"))

        assertEquals(
            listOf("LK21", "MovieBox"),
            manager.resolveCandidates(ProviderCategory.MOVIES).map { it.name }
        )

        now += 1_001L
        assertEquals(
            listOf("MovieBox", "LK21"),
            manager.resolveCandidates(ProviderCategory.MOVIES).map { it.name }
        )

        val success = manager.runIsolated(active, "search") { "ok" }
        assertEquals("ok", success.valueOrNull())
        val recovered = manager.healthSnapshot()["MovieBox"]
        assertTrue(recovered != null)
        assertEquals(0, recovered!!.consecutiveFailures)
        assertEquals(1L, recovered.totalSuccesses)
        assertFalse(recovered.isCoolingDown(now))
    }

    @Test
    fun failureIsolation_convertsTimeoutToFailureWithoutCancellingCaller() = runBlocking {
        val plugin = fakePlugin("MovieBox", setOf(MediaType.MOVIE))
        val manager = ProviderManager(PluginRegistry(listOf(plugin)))

        val result = manager.runIsolated(plugin, "search", timeoutMs = 25L) {
            delay(500L)
            "late"
        }

        assertTrue(result is ProviderCallResult.Failure)
        val failure = result as ProviderCallResult.Failure
        assertTrue(failure.timedOut)
        assertTrue(failure.message.contains("timeout"))
        assertEquals(1L, manager.healthSnapshot()["MovieBox"]?.totalFailures)
    }

    @Test
    fun runAllIsolated_keepsHealthyProvidersWhenPeerFails() = runBlocking {
        val failing = fakePlugin("Failing", setOf(MediaType.MOVIE))
        val healthy = fakePlugin("Healthy", setOf(MediaType.MOVIE))
        val manager = ProviderManager(PluginRegistry(listOf(failing, healthy)))

        val results = manager.runAllIsolated(
            providers = listOf(failing, healthy),
            operation = "search",
            timeoutMs = 500L
        ) { plugin ->
            if (plugin.name == "Failing") throw IllegalStateException("boom")
            "result-${plugin.name}"
        }

        assertEquals(2, results.size)
        assertTrue(results[0].second is ProviderCallResult.Failure)
        assertEquals("result-Healthy", results[1].second.valueOrNull())
    }

    @Test
    fun cancellation_isRethrownAndNotCountedAsProviderFailure() = runBlocking {
        val plugin = fakePlugin("MovieBox", setOf(MediaType.MOVIE))
        val manager = ProviderManager(PluginRegistry(listOf(plugin)))

        try {
            manager.runIsolated(plugin, "search") {
                throw CancellationException("caller cancelled")
            }
            fail("Expected CancellationException to be rethrown")
        } catch (expected: CancellationException) {
            assertEquals("caller cancelled", expected.message)
        }

        assertNull(manager.healthSnapshot()["MovieBox"])
    }

    private fun fakePlugin(
        name: String,
        supportedTypes: Set<MediaType>
    ): UniversalPlugin = object : UniversalPlugin {
        override val name: String = name
        override val mainUrl: String = "https://example.test/$name"
        override val supportedTypes: Set<MediaType> = supportedTypes
        override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
        override suspend fun search(query: String): List<MediaItem> = emptyList()
        override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
            throw UnsupportedOperationException()
        override suspend fun getStreamLinks(episodeData: String): StreamResult = StreamResult(emptyList())
    }
}
