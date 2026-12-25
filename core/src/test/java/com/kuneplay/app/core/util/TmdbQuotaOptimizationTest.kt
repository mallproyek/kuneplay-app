package com.kuneplay.app.core.util

import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.ContentRegionPreset
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.UniversalPlugin
import com.kuneplay.app.core.registry.PluginRegistry
import com.kuneplay.app.core.repository.ProviderRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class TmdbQuotaOptimizationTest {

    @Before
    fun setUp() {
        TmdbBridge.clearCachesForTesting()
        TmdbBridge.activeRegionPreset = ContentRegionPreset.GLOBAL
    }

    @After
    fun tearDown() {
        TmdbBridge.clearCachesForTesting()
        TmdbBridge.activeRegionPreset = ContentRegionPreset.GLOBAL
    }

    private fun jsonResponse(chain: okhttp3.Interceptor.Chain, code: Int, body: String): Response {
        return Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(body.toResponseBody("application/json".toMediaType()))
            .build()
    }

    @Test
    fun buildRegionalCoreFeeds_setsResolveLogosFalseAcrossAllPresets() {
        for (preset in ContentRegionPreset.entries) {
            val feeds = TmdbBridge.buildRegionalCoreFeeds(
                preset = preset,
                todayStr = "2026-12-07",
                apiKey = ""
            )
            assertTrue("Expected feeds for preset ${preset.id}", feeds.isNotEmpty())
            assertTrue(
                "Expected resolveLogos=false for all feeds in preset ${preset.id}",
                feeds.all { !it.resolveLogos }
            )
        }
    }

    @Test
    fun resolveLogo_usesAtMostOneCallAndNegativeCachesEmptyResponses() = runBlocking {
        val requestUrls = CopyOnWriteArrayList<String>()
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requestUrls.add(chain.request().url.toString())
                jsonResponse(chain, 200, """{"id":550,"logos":[]}""")
            }
            .build()

        val first = TmdbBridge.resolveLogo(mockClient, tmdbId = "550", isTv = false, imdbId = null, apiKey = "")
        assertNull(first)
        assertEquals(1, requestUrls.size)
        assertTrue(requestUrls[0].contains("/3/movie/550/images?include_image_language=en,null"))

        val second = TmdbBridge.resolveLogo(mockClient, tmdbId = "550", isTv = false, imdbId = null, apiKey = "")
        assertNull(second)
        assertEquals("Second lookup should hit negative cache with 0 HTTP calls", 1, requestUrls.size)
        assertNull(TmdbBridge.getCachedLogo("550", isTv = false))
    }

    @Test
    fun fetchEnrichedDetails_doesNotMakeSecondaryVideosOrImagesCallsWhenEmpty() = runBlocking {
        val vaultPaths = CopyOnWriteArrayList<String>()
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                if (url.host.contains("euthopiar-vault")) {
                    vaultPaths.add(url.encodedPath)
                    val body = """
                        {
                          "id": 550,
                          "title": "Fight Club",
                          "poster_path": "/p.jpg",
                          "backdrop_path": "/b.jpg",
                          "overview": "Test overview",
                          "vote_average": 8.4,
                          "runtime": 139,
                          "release_date": "1999-10-15",
                          "genres": [{"id": 18, "name": "Drama"}],
                          "external_ids": {},
                          "credits": {"cast": [], "crew": []},
                          "videos": {"results": []},
                          "recommendations": {"results": []},
                          "images": {"logos": []}
                        }
                    """.trimIndent()
                    jsonResponse(chain, 200, body)
                } else {
                    jsonResponse(chain, 404, "{}")
                }
            }
            .build()

        val details = TmdbBridge.fetchEnrichedDetails(
            client = mockClient,
            tmdbId = "550",
            isTv = false,
            providerName = "tmdb",
            apiKey = ""
        )

        assertNotNull(details)
        assertNull(details?.logoUrl)
        assertNull(details?.trailerUrl)
        assertEquals(listOf("/3/movie/550"), vaultPaths)
        assertFalse(vaultPaths.any { it.endsWith("/videos") || it.endsWith("/images") })
        assertNull(TmdbBridge.getCachedLogo("550", isTv = false))
    }

    @Test
    fun singleFlightCoalescing_deduplicatesConcurrentResolveLogoAndEnrichedDetails() = runBlocking {
        val logoCalls = AtomicInteger(0)
        val detailsCalls = AtomicInteger(0)
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                if (url.host.contains("euthopiar-vault")) {
                    Thread.sleep(60)
                    if (url.encodedPath.endsWith("/images")) {
                        logoCalls.incrementAndGet()
                        jsonResponse(
                            chain,
                            200,
                            """{"id":603,"logos":[{"file_path":"/matrix.png","iso_639_1":"en","vote_average":9.0}]}"""
                        )
                    } else {
                        detailsCalls.incrementAndGet()
                        jsonResponse(
                            chain,
                            200,
                            """
                            {
                              "id": 603,
                              "title": "The Matrix",
                              "poster_path": "/m_p.jpg",
                              "backdrop_path": "/m_b.jpg",
                              "overview": "Matrix",
                              "vote_average": 8.7,
                              "release_date": "1999-03-31",
                              "genres": [],
                              "external_ids": {"imdb_id": "tt0133093"},
                              "credits": {"cast": [], "crew": []},
                              "videos": {"results": []},
                              "recommendations": {"results": []},
                              "images": {"logos": [{"file_path": "/matrix.png", "iso_639_1": "en", "vote_average": 9.0}]}
                            }
                            """.trimIndent()
                        )
                    }
                } else {
                    jsonResponse(chain, 404, "{}")
                }
            }
            .build()

        val concurrentLogos = (1..4).map {
            async(Dispatchers.IO) {
                TmdbBridge.resolveLogo(mockClient, tmdbId = "603", isTv = false, apiKey = "")
            }
        }.awaitAll()

        assertEquals(1, logoCalls.get())
        assertTrue(concurrentLogos.all { it == "https://image.tmdb.org/t/p/w500/matrix.png" })

        val concurrentDetails = (1..4).map {
            async(Dispatchers.IO) {
                TmdbBridge.fetchEnrichedDetails(mockClient, tmdbId = "603", isTv = false, providerName = "tmdb", apiKey = "")
            }
        }.awaitAll()

        assertEquals(1, detailsCalls.get())
        assertTrue(concurrentDetails.all { it?.title == "The Matrix" })
    }

    @Test
    fun diskCachePersistence_survivesRamClearAndWipesOnClearHomeCatalogCache() = runBlocking {
        val tempDir = Files.createTempDirectory("tmdb_disk_cache_test").toFile()
        try {
            TmdbBridge.initDiskCache(tempDir)
            val networkCalls = AtomicInteger(0)
            val mockClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    networkCalls.incrementAndGet()
                    val body = """
                        {
                          "page": 1,
                          "results": [
                            {
                              "id": 550,
                              "title": "Fight Club",
                              "poster_path": "/fc.jpg",
                              "backdrop_path": "/fc_b.jpg",
                              "vote_average": 8.4,
                              "release_date": "1999-10-15"
                            }
                          ]
                        }
                    """.trimIndent()
                    jsonResponse(chain, 200, body)
                }
                .build()

            val firstRows = TmdbBridge.fetchHomeCatalog(mockClient, ContentRegionPreset.GLOBAL, apiKey = "")
            assertTrue(firstRows.isNotEmpty())
            assertTrue(networkCalls.get() > 0)

            val homeDiskFile = File(tempDir, "${TmdbBridge.DISK_CACHE_DIR_NAME}/home_global.json")
            assertTrue("Expected home_global.json to be written", homeDiskFile.exists())

            TmdbBridge.recordIdMapping("550", "tt0137523", isTv = false)
            val imdbMapFile = File(tempDir, "${TmdbBridge.DISK_CACHE_DIR_NAME}/imdb_map.json")
            assertTrue("Expected imdb_map.json to be written", imdbMapFile.exists())

            // Simulate process restart: clear in-memory caches and re-init disk cache
            TmdbBridge.clearCachesForTesting()
            TmdbBridge.initDiskCache(tempDir)

            val failClient = OkHttpClient.Builder()
                .addInterceptor {
                    throw AssertionError("Expected 0 HTTP requests on warm disk cache hit")
                }
                .build()

            val secondRows = TmdbBridge.fetchHomeCatalog(failClient, ContentRegionPreset.GLOBAL, apiKey = "")
            assertEquals(firstRows.size, secondRows.size)
            assertEquals(firstRows.first().title, secondRows.first().title)
            assertEquals("tt0137523", TmdbBridge.resolveImdbId(type = "movie", tmdbId = "550", client = failClient))

            TmdbBridge.clearHomeCatalogCache()
            assertFalse("Expected home_global.json to be deleted by clearHomeCatalogCache", homeDiskFile.exists())
            assertTrue("Expected imdb_map.json to be preserved by clearHomeCatalogCache", imdbMapFile.exists())

            TmdbBridge.clearAllDiskCache()
            assertFalse("Expected imdb_map.json to be deleted by clearAllDiskCache", imdbMapFile.exists())
            TmdbBridge.setQuotaBackoffForTesting(System.currentTimeMillis() + 60_000L)
            assertNull(TmdbBridge.resolveImdbId(type = "movie", tmdbId = "550", client = failClient))
            TmdbBridge.setQuotaBackoffForTesting(0L)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun quotaCircuitBreaker_tripsOn1027And429AndShortCircuitsVaultCalls() = runBlocking {
        val vaultCalls = AtomicInteger(0)
        val quota1027Client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                vaultCalls.incrementAndGet()
                jsonResponse(chain, 503, "Error 1027: Worker exceeded daily request limit")
            }
            .build()

        val row = TmdbBridge.fetchCatalogRow(
            client = quota1027Client,
            title = "Trending",
            url = "${TmdbBridge.BASE_URL}/trending/all/day",
            providerName = "tmdb",
            apiKey = ""
        )
        assertNull(row)
        assertEquals(1, vaultCalls.get())
        assertTrue(TmdbBridge.isQuotaLimited())

        val failIfCalledClient = OkHttpClient.Builder()
            .addInterceptor {
                throw AssertionError("Expected vault request to short-circuit while quota-limited")
            }
            .build()

        assertNull(TmdbBridge.fetchEnrichedDetails(failIfCalledClient, "550", false, "tmdb", apiKey = ""))
        assertTrue(TmdbBridge.fetchTmdbSeasons(failIfCalledClient, "1399", listOf(1), apiKey = "").isEmpty())
        assertTrue(TmdbBridge.searchMulti(failIfCalledClient, "Matrix", apiKey = "").isEmpty())
        assertNull(TmdbBridge.resolveLogo(failIfCalledClient, "550", false, apiKey = ""))

        // Verify fetchEnrichedDetails breaks on attempt 1 (1 HTTP call, no retries) for 503 Error 1027
        TmdbBridge.clearCachesForTesting()
        val hardQuotaDetailsCalls = AtomicInteger(0)
        val hardQuotaDetailsClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                hardQuotaDetailsCalls.incrementAndGet()
                jsonResponse(chain, 503, "Error 1027: Worker exceeded daily request limit")
            }
            .build()
        val hardQuotaDetails = TmdbBridge.fetchEnrichedDetails(hardQuotaDetailsClient, "550", false, "tmdb", apiKey = "")
        assertNull(hardQuotaDetails)
        assertEquals("Expected immediate break on 503 Error 1027 without retrying", 1, hardQuotaDetailsCalls.get())
        assertTrue(TmdbBridge.isQuotaLimited())

        // Verify 429 retry exhaustion also trips circuit breaker
        TmdbBridge.clearCachesForTesting()
        val rateLimitClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                jsonResponse(chain, 429, """{"status_message":"Too Many Requests"}""")
            }
            .build()
        val details = TmdbBridge.fetchEnrichedDetails(rateLimitClient, "550", false, "tmdb", apiKey = "")
        assertNull(details)
        assertTrue(TmdbBridge.isQuotaLimited())

        TmdbBridge.setQuotaBackoffForTesting(System.currentTimeMillis() - 1_000L)
        assertFalse(TmdbBridge.isQuotaLimited())
    }

    @Test
    fun providerRepository_lazyTvSeasonLoadingAndOnDemandSeasonLoad() = runBlocking {
        val requestedPaths = CopyOnWriteArrayList<String>()

        fun buildSeasonJson(season: Int, count: Int): String {
            val eps = (1..count).joinToString(",") { ep ->
                """{"episode_number":$ep,"name":"S${season}E${ep} Title","overview":"Overview S${season}E${ep}","still_path":"/s${season}e${ep}.jpg","runtime":45}"""
            }
            return """{"season_number":$season,"episodes":[$eps]}"""
        }

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                if (!url.host.contains("euthopiar-vault")) {
                    return@addInterceptor jsonResponse(chain, 404, "{}")
                }
                val path = url.encodedPath
                requestedPaths.add(path)
                when {
                    path == "/3/tv/1399" -> jsonResponse(
                        chain,
                        200,
                        """
                        {
                          "id": 1399,
                          "name": "Four Season Show",
                          "poster_path": "/show_p.jpg",
                          "backdrop_path": "/show_b.jpg",
                          "overview": "Show overview",
                          "vote_average": 9.1,
                          "first_air_date": "2011-04-17",
                          "genres": [{"id": 18, "name": "Drama"}],
                          "seasons": [
                            {"season_number": 1, "episode_count": 8, "name": "Season 1", "air_date": "2011-04-17"},
                            {"season_number": 2, "episode_count": 10, "name": "Season 2", "air_date": "2012-04-01"},
                            {"season_number": 3, "episode_count": 6, "name": "Season 3", "air_date": "2013-03-31"},
                            {"season_number": 4, "episode_count": 12, "name": "Season 4", "air_date": "2014-04-06"}
                          ],
                          "external_ids": {"imdb_id": "tt0944947"},
                          "credits": {"cast": [], "crew": []},
                          "videos": {"results": []},
                          "recommendations": {"results": []},
                          "images": {"logos": [{"file_path": "/logo.png", "iso_639_1": "en", "vote_average": 9.0}]}
                        }
                        """.trimIndent()
                    )
                    path == "/3/tv/1399/season/1" -> jsonResponse(chain, 200, buildSeasonJson(1, 8))
                    path == "/3/tv/1399/season/3" -> jsonResponse(chain, 200, buildSeasonJson(3, 6))
                    else -> jsonResponse(chain, 404, "{}")
                }
            }
            .build()

        val repo = ProviderRepository(PluginRegistry()).apply {
            metadataClientFactory = { mockClient }
        }

        val detail = repo.getDetails(
            mediaId = "1399",
            type = MediaType.TV_SERIES,
            providerName = "tmdb"
        )

        val initialSeasonPaths = requestedPaths.filter { it.contains("/season/") }
        assertEquals(listOf("/3/tv/1399/season/1"), initialSeasonPaths)
        assertEquals(36, detail.episodes.size)
        assertTrue(detail.episodes.all { it.id == "1399:${it.seasonNumber}:${it.episodeNumber}" })
        assertTrue(repo.isSeasonLoaded(detail, 1))
        assertFalse(repo.isSeasonLoaded(detail, 2))
        assertFalse(repo.isSeasonLoaded(detail, 3))
        assertFalse(repo.isSeasonLoaded(detail, 4))

        val season3Placeholders = detail.episodes.filter { it.seasonNumber == 3 }
        assertEquals(6, season3Placeholders.size)
        assertEquals("Episode 1", season3Placeholders.first().title)

        requestedPaths.clear()
        val updated = repo.loadSeasonEpisodes(detail, 3)

        assertEquals(listOf("/3/tv/1399/season/3"), requestedPaths)
        assertEquals(36, updated.episodes.size)
        assertTrue(repo.isSeasonLoaded(updated, 3))

        val season3Loaded = updated.episodes.filter { it.seasonNumber == 3 }
        assertEquals(6, season3Loaded.size)
        assertEquals("S3E1 Title", season3Loaded[0].title)
        assertEquals("https://image.tmdb.org/t/p/w500/s3e1.jpg", season3Loaded[0].thumbnail)
        assertEquals("Overview S3E1", season3Loaded[0].description)
        assertEquals("45m", season3Loaded[0].duration)
        assertEquals("1399:3:1", season3Loaded[0].id)
    }

    @Test
    fun resolveHeroItem_enrichesInSingleTmdbCall() = runBlocking {
        val vaultPaths = CopyOnWriteArrayList<String>()
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                if (url.host.contains("euthopiar-vault")) {
                    vaultPaths.add(url.encodedPath)
                    jsonResponse(
                        chain,
                        200,
                        """
                        {
                          "id": 550,
                          "title": "Fight Club",
                          "poster_path": "/fc_p.jpg",
                          "backdrop_path": "/fc_b.jpg",
                          "overview": "Overview",
                          "vote_average": 8.4,
                          "release_date": "1999-10-15",
                          "genres": [{"id": 18, "name": "Drama"}],
                          "external_ids": {"imdb_id": "tt0137523"},
                          "credits": {"cast": [], "crew": []},
                          "videos": {"results": []},
                          "recommendations": {"results": []},
                          "images": {"logos": [{"file_path": "/fc_logo.png", "iso_639_1": "en", "vote_average": 8.0}]}
                        }
                        """.trimIndent()
                    )
                } else {
                    jsonResponse(chain, 404, "{}")
                }
            }
            .build()

        val registry = PluginRegistry().apply {
            registerPlugin(object : UniversalPlugin {
                override val name = "tmdb"
                override val mainUrl = "https://example.invalid"
                override val supportedTypes = setOf(MediaType.MOVIE)
                override suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()
                override suspend fun search(query: String): List<MediaItem> = emptyList()
                override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = throw UnsupportedOperationException()
                override suspend fun getStreamLinks(episodeData: String): StreamResult = throw UnsupportedOperationException()
                override suspend fun resolveLogo(mediaItem: MediaItem): String? {
                    throw AssertionError("Plugin resolveLogo should not be called when TMDB enriched logo is present")
                }
            })
        }
        val repo = ProviderRepository(registry).apply {
            metadataClientFactory = { mockClient }
        }

        val hero = repo.resolveHeroItem(
            MediaItem(
                id = "550",
                title = "Fight Club",
                url = "tmdb://550",
                posterUrl = null,
                type = MediaType.MOVIE,
                provider = "tmdb"
            )
        )

        assertEquals("https://image.tmdb.org/t/p/w500/fc_logo.png", hero.logoUrl)
        assertEquals(listOf("/3/movie/550"), vaultPaths)
    }

    @Test
    fun staticCatalogHome_servesPreEnrichedLogosSoapIdsAndWorksWhenQuotaLimited() = runBlocking {
        val vaultCalls = AtomicInteger(0)
        val staticCalls = AtomicInteger(0)
        val nowMs = System.currentTimeMillis()
        val staticPayload = """
            {
              "generatedAtMs": $nowMs,
              "soapIds": ["999999"],
              "rows": [
                {
                  "title": "Trending Today",
                  "eyebrow": "SPOTLIGHT",
                  "subtitle": "Top trending titles today",
                  "items": [
                    {
                      "id": "550",
                      "title": "Fight Club",
                      "url": "tmdb://550",
                      "posterUrl": "https://image.tmdb.org/t/p/w780/fc.jpg",
                      "backdropUrl": "https://image.tmdb.org/t/p/w1280/fc_b.jpg",
                      "type": "MOVIE",
                      "year": 1999,
                      "rating": "8.4",
                      "quality": "1080p",
                      "provider": "tmdb",
                      "logoUrl": "https://image.tmdb.org/t/p/w500/hero.png",
                      "contentRating": "R",
                      "rottenTomatoesRating": "88%",
                      "genres": ["Drama"]
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                when {
                    url.host == "thearcreactorguy.github.io" && url.encodedPath == "/Euthopiar-Catalogs/home_global.json" -> {
                        staticCalls.incrementAndGet()
                        jsonResponse(chain, 200, staticPayload)
                    }
                    url.host.contains("euthopiar-vault") -> {
                        vaultCalls.incrementAndGet()
                        jsonResponse(chain, 500, "{}")
                    }
                    else -> jsonResponse(chain, 404, "{}")
                }
            }
            .build()

        TmdbBridge.configureStaticCatalog("https://thearcreactorguy.github.io/Euthopiar-Catalogs")
        TmdbBridge.setQuotaBackoffForTesting(System.currentTimeMillis() + 60_000L)
        assertTrue(TmdbBridge.isQuotaLimited())

        val rows = TmdbBridge.fetchHomeCatalog(mockClient, ContentRegionPreset.GLOBAL, apiKey = "")
        assertEquals(1, staticCalls.get())
        assertEquals(0, vaultCalls.get())
        assertEquals(1, rows.size)
        assertEquals("Trending Today", rows[0].title)
        assertEquals("https://image.tmdb.org/t/p/w500/hero.png", TmdbBridge.getCachedLogo("550", isTv = false))
        assertTrue(TmdbBridge.indianTvSerialsCache.contains("999999"))
        assertTrue(
            TmdbBridge.isIndianTvSerial(
                MediaItem(id = "999999", title = "Daily Soap", url = "", posterUrl = null, type = MediaType.TV_SERIES)
            )
        )
    }

    @Test
    fun staticCatalog_servesProgressiveAnimeTopTenAndTrendingAllWithZeroVaultCalls() = runBlocking {
        val vaultCalls = AtomicInteger(0)
        val nowMs = System.currentTimeMillis()

        val progressivePayload = """
            {
              "generatedAtMs": $nowMs,
              "soapIds": [],
              "rows": [
                {"title": "Rail 1", "items": [{"id": "1", "title": "M1", "url": "tmdb://1", "posterUrl": "https://image.tmdb.org/t/p/w780/1.jpg", "type": "MOVIE"}]},
                {"title": "Rail 2", "items": [{"id": "2", "title": "M2", "url": "tmdb://2", "posterUrl": "https://image.tmdb.org/t/p/w780/2.jpg", "type": "MOVIE"}]},
                {"title": "Rail 3", "items": [{"id": "3", "title": "M3", "url": "tmdb://3", "posterUrl": "https://image.tmdb.org/t/p/w780/3.jpg", "type": "MOVIE"}]},
                {"title": "Rail 4", "items": [{"id": "4", "title": "M4", "url": "tmdb://4", "posterUrl": "https://image.tmdb.org/t/p/w780/4.jpg", "type": "MOVIE"}]}
              ]
            }
        """.trimIndent()

        val animePayload = """
            {
              "generatedAtMs": $nowMs,
              "soapIds": [],
              "rows": [
                {"title": "Trending Anime Series", "items": [{"id": "85937", "title": "Demon Slayer", "url": "tmdb://85937", "posterUrl": "https://image.tmdb.org/t/p/w780/ds.jpg", "type": "ANIME"}]}
              ]
            }
        """.trimIndent()

        val topTenPayload = """
            {
              "generatedAtMs": $nowMs,
              "movieByPreset": {
                "global": [{"id": "550", "title": "Fight Club", "url": "", "posterUrl": "https://image.tmdb.org/t/p/w780/fc.jpg", "type": "MOVIE"}]
              },
              "tvByPreset": {
                "global": [{"id": "1399", "title": "Game of Thrones", "url": "", "posterUrl": "https://image.tmdb.org/t/p/w780/got.jpg", "type": "TV_SERIES"}]
              },
              "anime": [
                {"id": "85937", "title": "Demon Slayer", "url": "", "posterUrl": "https://image.tmdb.org/t/p/w780/ds.jpg", "type": "ANIME"}
              ],
              "trendingAllDay": [
                {"id": "603", "title": "The Matrix", "url": "", "posterUrl": "https://image.tmdb.org/t/p/w780/tm.jpg", "type": "MOVIE"}
              ]
            }
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                if (url.host.contains("euthopiar-vault")) {
                    vaultCalls.incrementAndGet()
                    return@addInterceptor jsonResponse(chain, 500, "{}")
                }
                if (url.host == "thearcreactorguy.github.io") {
                    when (url.encodedPath) {
                        "/Euthopiar-Catalogs/progressive_global.json" -> jsonResponse(chain, 200, progressivePayload)
                        "/Euthopiar-Catalogs/anime.json" -> jsonResponse(chain, 200, animePayload)
                        "/Euthopiar-Catalogs/topten.json" -> jsonResponse(chain, 200, topTenPayload)
                        else -> jsonResponse(chain, 404, "{}")
                    }
                } else {
                    jsonResponse(chain, 404, "{}")
                }
            }
            .build()

        TmdbBridge.configureStaticCatalog("https://thearcreactorguy.github.io/Euthopiar-Catalogs")

        val sliced = TmdbBridge.fetchProgressiveRails(mockClient, offset = 2, limit = 2, apiKey = "")
        assertEquals(listOf("Rail 3", "Rail 4"), sliced.map { it.title })

        val animeRows = TmdbBridge.fetchAnimeCatalog(mockClient, apiKey = "")
        assertEquals(1, animeRows.size)
        assertEquals("Trending Anime Series", animeRows[0].title)

        val topMovies = TmdbBridge.fetchTrendingTopTen(MediaType.MOVIE, client = mockClient, apiKey = "")
        assertEquals(listOf("550"), topMovies.map { it.id })

        val topTv = TmdbBridge.fetchTrendingTopTen(MediaType.TV_SERIES, client = mockClient, apiKey = "")
        assertEquals(listOf("1399"), topTv.map { it.id })

        val topAnime = TmdbBridge.fetchAnimeTopTen(client = mockClient, apiKey = "")
        assertEquals(listOf("85937"), topAnime.map { it.id })

        val trendingAll = TmdbBridge.fetchTrendingAll(client = mockClient, apiKey = "")
        assertEquals(listOf("603"), trendingAll.map { it.id })

        assertEquals(0, vaultCalls.get())
    }

    @Test
    fun staticCatalog_fallsBackToLiveVaultAndBacksOffOn404OrStaleSnapshot() = runBlocking {
        val vaultCalls = AtomicInteger(0)
        val livePayload = """
            {
              "page": 1,
              "results": [
                {
                  "id": 680,
                  "title": "Pulp Fiction",
                  "poster_path": "/pf.jpg",
                  "backdrop_path": "/pf_b.jpg",
                  "vote_average": 8.5,
                  "release_date": "1994-09-10"
                }
              ]
            }
        """.trimIndent()

        // Case 1: 404 from static CDN -> backoff + seamless live fallback
        val notFoundClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                when {
                    url.host == "thearcreactorguy.github.io" -> jsonResponse(chain, 404, "Not Found")
                    url.host.contains("euthopiar-vault") -> {
                        vaultCalls.incrementAndGet()
                        jsonResponse(chain, 200, livePayload)
                    }
                    else -> jsonResponse(chain, 404, "{}")
                }
            }
            .build()

        TmdbBridge.configureStaticCatalog("https://thearcreactorguy.github.io/Euthopiar-Catalogs")
        val fallbackRowsOn404 = TmdbBridge.fetchHomeCatalog(notFoundClient, ContentRegionPreset.GLOBAL, apiKey = "")
        assertTrue(TmdbBridge.isStaticCatalogBackedOff())
        assertTrue(vaultCalls.get() > 0)
        assertTrue(fallbackRowsOn404.isNotEmpty())
        assertEquals("680", fallbackRowsOn404.first().items.first().id)

        // Case 2: Stale (>48h, e.g., 72h old) snapshot -> backoff + seamless live fallback
        TmdbBridge.clearCachesForTesting()
        vaultCalls.set(0)
        val staleTimestampMs = System.currentTimeMillis() - (72L * 60 * 60 * 1000L)
        val staleStaticPayload = """
            {
              "generatedAtMs": $staleTimestampMs,
              "soapIds": [],
              "rows": [
                {
                  "title": "Stale Row",
                  "items": [
                    {
                      "id": "111",
                      "title": "Old Movie",
                      "url": "tmdb://111",
                      "posterUrl": "https://image.tmdb.org/t/p/w780/old.jpg",
                      "type": "MOVIE"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val staleClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                when {
                    url.host == "thearcreactorguy.github.io" -> jsonResponse(chain, 200, staleStaticPayload)
                    url.host.contains("euthopiar-vault") -> {
                        vaultCalls.incrementAndGet()
                        jsonResponse(chain, 200, livePayload)
                    }
                    else -> jsonResponse(chain, 404, "{}")
                }
            }
            .build()

        TmdbBridge.configureStaticCatalog("https://thearcreactorguy.github.io/Euthopiar-Catalogs")
        val fallbackRowsOnStale = TmdbBridge.fetchHomeCatalog(staleClient, ContentRegionPreset.GLOBAL, apiKey = "")
        assertTrue(TmdbBridge.isStaticCatalogBackedOff())
        assertTrue(vaultCalls.get() > 0)
        assertTrue(fallbackRowsOnStale.isNotEmpty())
        assertEquals("680", fallbackRowsOnStale.first().items.first().id)
    }

    @Test
    fun diskFallbackSnapshot_upgradesToStaticCdnWithLogosWhenCdnBecomesReachable() = runBlocking {
        val tempDir = Files.createTempDirectory("tmdb_disk_upgrade_test").toFile()
        try {
            TmdbBridge.initDiskCache(tempDir)
            val livePayload = """
                {
                  "page": 1,
                  "results": [
                    {
                      "id": 680,
                      "title": "Pulp Fiction",
                      "poster_path": "/pf.jpg",
                      "backdrop_path": "/pf_b.jpg",
                      "vote_average": 8.5,
                      "release_date": "1994-10-14"
                    }
                  ]
                }
            """.trimIndent()
            val liveClient = OkHttpClient.Builder()
                .addInterceptor { chain -> jsonResponse(chain, 200, livePayload) }
                .build()

            // First load runs without static CDN -> writes a 0-logo live fallback snapshot to disk
            val fallbackRows = TmdbBridge.fetchHomeCatalog(liveClient, ContentRegionPreset.GLOBAL, apiKey = "")
            assertTrue(fallbackRows.isNotEmpty())
            assertNull(fallbackRows.first().items.first().logoUrl)

            // Simulate next launch with static CDN configured and reachable
            TmdbBridge.clearCachesForTesting()
            TmdbBridge.initDiskCache(tempDir)
            TmdbBridge.configureStaticCatalog("https://thearcreactorguy.github.io/Euthopiar-Catalogs")

            val staticPayload = """
                {
                  "generatedAtMs": ${System.currentTimeMillis()},
                  "soapIds": [],
                  "rows": [
                    {
                      "title": "Trending Today",
                      "items": [
                        {
                          "id": "680",
                          "title": "Pulp Fiction",
                          "url": "tmdb://680",
                          "posterUrl": "https://image.tmdb.org/t/p/w780/pf.jpg",
                          "type": "MOVIE",
                          "logoUrl": "https://image.tmdb.org/t/p/w500/pf_logo.png"
                        }
                      ]
                    }
                  ]
                }
            """.trimIndent()
            val cdnClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    if (chain.request().url.host == "thearcreactorguy.github.io") {
                        jsonResponse(chain, 200, staticPayload)
                    } else {
                        throw AssertionError("Expected static CDN upgrade instead of live vault call")
                    }
                }
                .build()

            val upgraded = TmdbBridge.fetchHomeCatalog(cdnClient, ContentRegionPreset.GLOBAL, apiKey = "")
            assertEquals("https://image.tmdb.org/t/p/w500/pf_logo.png", upgraded.first().items.first().logoUrl)
            assertEquals("https://image.tmdb.org/t/p/w500/pf_logo.png", TmdbBridge.getCachedLogo("680", isTv = false))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun staticTopTenBundle_hydratesLogoCacheImmediately() = runBlocking {
        val topTenPayload = """
            {
              "generatedAtMs": ${System.currentTimeMillis()},
              "movieByPreset": {
                "global": [
                  {
                    "id": "27205",
                    "title": "Inception",
                    "url": "",
                    "posterUrl": "https://image.tmdb.org/t/p/w780/inc.jpg",
                    "type": "MOVIE",
                    "logoUrl": "https://image.tmdb.org/t/p/w500/inception_logo.png"
                  }
                ]
              },
              "tvByPreset": {},
              "anime": [],
              "trendingAllDay": []
            }
        """.trimIndent()

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain -> jsonResponse(chain, 200, topTenPayload) }
            .build()

        TmdbBridge.configureStaticCatalog("https://thearcreactorguy.github.io/Euthopiar-Catalogs")
        val items = TmdbBridge.fetchTrendingTopTen(
            type = MediaType.MOVIE,
            preset = ContentRegionPreset.GLOBAL,
            client = mockClient,
            apiKey = ""
        )
        assertEquals(1, items.size)
        assertEquals("https://image.tmdb.org/t/p/w500/inception_logo.png", items.first().logoUrl)
        assertEquals("https://image.tmdb.org/t/p/w500/inception_logo.png", TmdbBridge.getCachedLogo("27205", isTv = false))
    }

    @Test
    fun resolveLogo_skipsUndecodableSvgLogosAndSelectsRasterPng() = runBlocking {
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                jsonResponse(
                    chain,
                    200,
                    """
                    {
                      "id": 157336,
                      "logos": [
                        {"file_path": "/vector_logo.svg", "iso_639_1": "en", "vote_average": 10.0},
                        {"file_path": "/raster_logo.png", "iso_639_1": "en", "vote_average": 5.0}
                      ]
                    }
                    """.trimIndent()
                )
            }
            .build()

        val resolved = TmdbBridge.resolveLogo(mockClient, tmdbId = "157336", isTv = false, apiKey = "")
        assertEquals("https://image.tmdb.org/t/p/w500/raster_logo.png", resolved)
    }

    @Test
    fun metadataSeasonsLogosAndSearchPersistToDiskAcrossRestartAndPreserveOnClearHome() = runBlocking {
        val tempDir = Files.createTempDirectory("tmdb_full_disk_cache_test").toFile()
        try {
            TmdbBridge.initDiskCache(tempDir)
            val httpCalls = AtomicInteger(0)
            val mockClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val url = chain.request().url
                    if (!url.host.contains("euthopiar-vault")) {
                        return@addInterceptor jsonResponse(chain, 404, "{}")
                    }
                    httpCalls.incrementAndGet()
                    when {
                        url.encodedPath == "/3/movie/999/images" -> jsonResponse(
                            chain,
                            200,
                            """{"id":999,"logos":[{"file_path":"/logo999.png","iso_639_1":"en","vote_average":9.5}]}"""
                        )
                        url.encodedPath == "/3/movie/550" -> jsonResponse(
                            chain,
                            200,
                            """
                            {
                              "id": 550,
                              "title": "Fight Club",
                              "poster_path": "/fc_p.jpg",
                              "backdrop_path": "/fc_b.jpg",
                              "overview": "First rule.",
                              "vote_average": 8.4,
                              "runtime": 139,
                              "release_date": "1999-10-15",
                              "genres": [{"id": 18, "name": "Drama"}],
                              "external_ids": {"imdb_id": "tt0137523"},
                              "credits": {"cast": [], "crew": []},
                              "videos": {"results": []},
                              "recommendations": {"results": []},
                              "images": {"logos": [{"file_path": "/fc_logo.png", "iso_639_1": "en", "vote_average": 9.0}]}
                            }
                            """.trimIndent()
                        )
                        url.encodedPath == "/3/tv/1399/season/1" -> jsonResponse(
                            chain,
                            200,
                            """
                            {
                              "season_number": 1,
                              "episodes": [
                                {"episode_number": 1, "name": "Winter Is Coming", "overview": "Ep 1", "still_path": "/s1e1.jpg", "runtime": 62}
                              ]
                            }
                            """.trimIndent()
                        )
                        url.encodedPath == "/3/search/multi" -> jsonResponse(
                            chain,
                            200,
                            """
                            {
                              "page": 1,
                              "results": [
                                {
                                  "id": 603,
                                  "media_type": "movie",
                                  "title": "The Matrix",
                                  "poster_path": "/m_p.jpg",
                                  "backdrop_path": "/m_b.jpg",
                                  "vote_average": 8.7,
                                  "release_date": "1999-03-31"
                                }
                              ]
                            }
                            """.trimIndent()
                        )
                        else -> jsonResponse(chain, 404, "{}")
                    }
                }
                .build()

            val logo = TmdbBridge.resolveLogo(mockClient, tmdbId = "999", isTv = false, apiKey = "")
            assertEquals("https://image.tmdb.org/t/p/w500/logo999.png", logo)

            val details = TmdbBridge.fetchEnrichedDetails(mockClient, tmdbId = "550", isTv = false, providerName = "tmdb", apiKey = "")
            assertNotNull(details)
            assertEquals("Fight Club", details?.title)

            val seasons = TmdbBridge.fetchTmdbSeasons(mockClient, tmdbId = "1399", seasons = listOf(1), apiKey = "")
            assertEquals("Winter Is Coming", seasons[1]?.get(1)?.name)

            val search = TmdbBridge.searchMulti(mockClient, query = "Matrix", apiKey = "")
            assertEquals(1, search.size)
            assertEquals("The Matrix", search.first().title)
            assertEquals(4, httpCalls.get())

            val cacheDir = File(tempDir, TmdbBridge.DISK_CACHE_DIR_NAME)
            val logoMapFile = File(cacheDir, "logo_map.json")
            val detailFile = File(cacheDir, "details/movie_550.json")
            val seasonFile = File(cacheDir, "seasons/1399_s1.json")
            val searchDir = File(cacheDir, "search")
            assertTrue(logoMapFile.exists())
            assertTrue(detailFile.exists())
            assertTrue(seasonFile.exists())
            assertTrue(searchDir.listFiles()?.any { it.isFile && it.name.endsWith(".json") } == true)

            // Home catalog clear must preserve metadata, seasons, logos, and search disk caches
            TmdbBridge.clearHomeCatalogCache()
            assertTrue(logoMapFile.exists())
            assertTrue(detailFile.exists())
            assertTrue(seasonFile.exists())
            assertTrue(searchDir.listFiles()?.any { it.isFile && it.name.endsWith(".json") } == true)

            // Simulate full process restart: clear RAM and reload from disk
            TmdbBridge.clearCachesForTesting()
            TmdbBridge.initDiskCache(tempDir)

            val failClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    throw AssertionError("Expected 0 HTTP requests on warm disk cache hit: ${chain.request().url}")
                }
                .build()

            val warmLogo = TmdbBridge.resolveLogo(failClient, tmdbId = "999", isTv = false, apiKey = "")
            assertEquals("https://image.tmdb.org/t/p/w500/logo999.png", warmLogo)

            val warmDetails = TmdbBridge.fetchEnrichedDetails(failClient, tmdbId = "550", isTv = false, providerName = "tmdb", apiKey = "")
            assertNotNull(warmDetails)
            assertEquals("Fight Club", warmDetails?.title)

            val warmSeasons = TmdbBridge.fetchTmdbSeasons(failClient, tmdbId = "1399", seasons = listOf(1), apiKey = "")
            assertEquals("Winter Is Coming", warmSeasons[1]?.get(1)?.name)

            val warmSearch = TmdbBridge.searchMulti(failClient, query = "  matrix  ", apiKey = "")
            assertEquals(1, warmSearch.size)
            assertEquals("The Matrix", warmSearch.first().title)

            TmdbBridge.clearAllDiskCache()
            assertFalse(logoMapFile.exists())
            assertFalse(detailFile.exists())
            assertFalse(seasonFile.exists())
            assertFalse(searchDir.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun searchLocalCachedCatalogs_returnsMatchingTitlesWithZeroHttpCalls() = runBlocking {
        val staticPayload = """
            {
              "generatedAtMs": ${System.currentTimeMillis()},
              "soapIds": [],
              "rows": [
                {
                  "title": "Trending Today",
                  "items": [
                    {
                      "id": "66732",
                      "title": "Stranger Things",
                      "url": "tmdb://66732",
                      "posterUrl": "https://image.tmdb.org/t/p/w780/st.jpg",
                      "type": "TV_SERIES",
                      "year": 2016,
                      "rating": "8.6",
                      "logoUrl": "https://image.tmdb.org/t/p/w500/st_logo.png",
                      "genres": ["Sci-Fi & Fantasy", "Mystery"]
                    },
                    {
                      "id": "693134",
                      "title": "Dune: Part Two",
                      "url": "tmdb://693134",
                      "posterUrl": "https://image.tmdb.org/t/p/w780/dune2.jpg",
                      "type": "MOVIE",
                      "year": 2024,
                      "rating": "8.3"
                    },
                    {
                      "id": "603",
                      "title": "The Matrix",
                      "url": "tmdb://603",
                      "posterUrl": "https://image.tmdb.org/t/p/w780/matrix.jpg",
                      "type": "MOVIE",
                      "year": 1999,
                      "rating": "8.7"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val cdnCalls = AtomicInteger(0)
        val cdnClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                cdnCalls.incrementAndGet()
                jsonResponse(chain, 200, staticPayload)
            }
            .build()

        TmdbBridge.configureStaticCatalog("https://thearcreactorguy.github.io/Euthopiar-Catalogs")
        val rows = TmdbBridge.fetchHomeCatalog(cdnClient, ContentRegionPreset.GLOBAL, apiKey = "")
        assertTrue(rows.isNotEmpty())
        assertEquals(1, cdnCalls.get())

        val strangerMatches = TmdbBridge.searchLocalCachedCatalogs("stranger")
        assertEquals(1, strangerMatches.size)
        assertEquals("Stranger Things", strangerMatches.first().title)

        val duneMatches = TmdbBridge.searchLocalCachedCatalogs("dune part")
        assertEquals(1, duneMatches.size)
        assertEquals("Dune: Part Two", duneMatches.first().title)

        assertTrue(TmdbBridge.searchLocalCachedCatalogs("a").isEmpty())
        assertNotNull(TmdbBridge.getCachedCatalogItem("66732", isTv = true))
        assertEquals(1, cdnCalls.get())
    }
}
