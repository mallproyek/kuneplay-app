package com.kuneplay.app.core.util

import com.kuneplay.app.core.model.MediaType
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbBridgeAnimeTest {

    @Test
    fun testOfflineAnimeEpisodeSumExcludesSeasonZeroSpecials() = runBlocking {
        // Season 0 has 8 specials; Season 1 has 25; Season 2 has 12.
        // For Season 3 Episode 5: expected is 25 + 12 + 5 = 42.
        val seasonCounts = mapOf(
            0 to 8,  // Specials
            1 to 25,
            2 to 12,
            3 to 22
        )

        val absEp = TmdbBridge.resolveAnimeAbsoluteEpisode(
            tmdbId = "fake_anime_id_9999",
            season = 3,
            episode = 5,
            seasonEpisodeCounts = seasonCounts
        )

        assertEquals(42, absEp)
    }

    @Test
    fun testSeasonOneReturnsEpisodeDirectly() = runBlocking {
        val seasonCounts = mapOf(
            0 to 4,
            1 to 12
        )

        val absEp = TmdbBridge.resolveAnimeAbsoluteEpisode(
            tmdbId = "fake_anime_id_8888",
            season = 1,
            episode = 7,
            seasonEpisodeCounts = seasonCounts
        )

        assertEquals(7, absEp)
    }

    @Test
    fun testBuildAnimeCatalogFeeds_preservesMovieMediaTypeForAnimeFilms() {
        val feeds = TmdbBridge.buildAnimeCatalogFeeds(apiKey = "test_key")
        assertTrue(feeds.size >= 7)
        assertTrue(feeds.all { (feed, _) ->
            feed.url.contains("with_genres=16") && feed.url.contains("with_original_language=ja")
        })
        val seriesFeed = feeds.first { (feed, _) -> feed.title == "Trending Anime Series" }
        assertEquals(MediaType.ANIME, seriesFeed.second)
        val movieFeed = feeds.first { (feed, _) -> feed.title == "Popular Anime Movies" }
        assertEquals(MediaType.MOVIE, movieFeed.second)
    }

    @Test
    fun testFetchAnimeTopTenQueriesJapaneseAnimationDiscover() = runBlocking {
        var requestedUrl = ""
        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requestedUrl = chain.request().url.toString()
                val body = """
                    {"page":1,"results":[{"id":85937,"name":"Demon Slayer","poster_path":"/p.jpg","vote_average":8.7,"first_air_date":"2019-04-06"}]}
                """.trimIndent()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val items = TmdbBridge.fetchAnimeTopTen(client = mockClient, apiKey = "test_key")
        assertEquals(1, items.size)
        assertEquals(MediaType.ANIME, items[0].type)
        assertTrue(requestedUrl.contains("/discover/tv"))
        assertTrue(requestedUrl.contains("with_genres=16"))
        assertTrue(requestedUrl.contains("with_original_language=ja"))
    }
}
