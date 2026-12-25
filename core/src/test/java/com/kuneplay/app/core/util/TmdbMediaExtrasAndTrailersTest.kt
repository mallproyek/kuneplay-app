package com.kuneplay.app.core.util

import com.kuneplay.app.core.addons.AddonMetaParser
import com.kuneplay.app.core.model.CastMember
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbMediaExtrasAndTrailersTest {

    @Test
    fun addonMetaParserKeepsAllDeduplicatedTrailersWithYoutubeThumbnails() {
        val payload = """
            {
              "meta": {
                "id": "tt0137523",
                "type": "movie",
                "name": "Fight Club",
                "trailers": [
                  { "source": "dfeUzm6KF4g", "type": "Trailer" },
                  { "source": "BdJKm16Co6M", "type": "Trailer" },
                  { "source": "dfeUzm6KF4g", "type": "Trailer" },
                  { "source": "https://www.youtube.com/watch?v=abc123DEF45", "type": "Teaser", "name": "Official Teaser" }
                ]
              }
            }
        """.trimIndent()

        val detail = AddonMetaParser.parseMeta(payload, addonName = "Nuvio")
        assertNotNull(detail)
        assertEquals(3, detail!!.trailers.size)
        assertEquals("https://www.youtube.com/watch?v=dfeUzm6KF4g", detail.trailerUrl)
        assertEquals("Trailer", detail.trailers[0].title)
        assertEquals("https://img.youtube.com/vi/dfeUzm6KF4g/hqdefault.jpg", detail.trailers[0].thumbnailUrl)
        assertEquals("Trailer 2", detail.trailers[1].title)
        assertEquals("Official Teaser", detail.trailers[2].title)
        assertEquals("Teaser", detail.trailers[2].type)
        assertEquals("abc123DEF45", detail.trailers[2].youtubeKey)
    }

    @Test
    fun addonMetaParserFallsBackToTrailerStreamsWhenTrailersMissing() {
        val payload = """
            {
              "meta": {
                "id": "tt0903747",
                "type": "series",
                "name": "Breaking Bad",
                "trailerStreams": [
                  { "title": "Series Trailer", "ytId": "VFkjBy2b50Q" }
                ]
              }
            }
        """.trimIndent()

        val detail = AddonMetaParser.parseMeta(payload, addonName = "Cinemeta")
        assertNotNull(detail)
        assertEquals(1, detail!!.trailers.size)
        assertEquals("Series Trailer", detail.trailers[0].title)
        assertEquals("VFkjBy2b50Q", detail.trailers[0].youtubeKey)
    }

    @Test
    fun resolveTrailersSynthesizesFallbackFromSingleTrailerUrl() {
        val detail = MediaDetail(
            id = "550",
            title = "Fight Club",
            url = "tmdb:movie:550",
            posterUrl = null,
            backdropUrl = "https://image.tmdb.org/t/p/w780/bg.jpg",
            type = MediaType.MOVIE,
            year = 1999,
            synopsis = null,
            trailerUrl = "https://www.youtube.com/watch?v=dfeUzm6KF4g"
        )
        val resolved = TmdbMediaExtrasClient.resolveTrailers(detail)
        assertEquals(1, resolved.size)
        assertEquals("dfeUzm6KF4g", resolved[0].youtubeKey)
        assertEquals("https://img.youtube.com/vi/dfeUzm6KF4g/hqdefault.jpg", resolved[0].thumbnailUrl)
    }

    @Test
    fun extractYoutubeKeySupportsKeysAndUrls() {
        assertEquals("dfeUzm6KF4g", TmdbMediaExtrasClient.extractYoutubeKey("dfeUzm6KF4g"))
        assertEquals("dfeUzm6KF4g", TmdbMediaExtrasClient.extractYoutubeKey("https://www.youtube.com/watch?v=dfeUzm6KF4g&t=5s"))
        assertEquals("dfeUzm6KF4g", TmdbMediaExtrasClient.extractYoutubeKey("https://youtu.be/dfeUzm6KF4g"))
        assertEquals("dfeUzm6KF4g", TmdbMediaExtrasClient.extractYoutubeKey("https://www.youtube.com/embed/dfeUzm6KF4g"))
        assertNull(TmdbMediaExtrasClient.extractYoutubeKey("not-a-valid-url"))
    }

    @Test
    fun parsePersonProfileRanksKnownForCreditsAndDeduplicatesAndFiltersTalkShows() {
        val payload = """
            {
              "id": 819,
              "name": "Edward Norton",
              "biography": "American actor and filmmaker.",
              "known_for_department": "Acting",
              "birthday": "1969-08-18",
              "place_of_birth": "Boston, Massachusetts, USA",
              "profile_path": "/8nytsqL59SFJTVYVrN72k6qkGgJ.jpg",
              "combined_credits": {
                "cast": [
                  {
                    "id": 550,
                    "media_type": "movie",
                    "title": "Fight Club",
                    "character": "Narrator",
                    "poster_path": "/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
                    "release_date": "1999-10-15",
                    "vote_count": 29000,
                    "vote_average": 8.4,
                    "popularity": 85.0
                  },
                  {
                    "id": 550,
                    "media_type": "movie",
                    "title": "Fight Club",
                    "character": "Duplicate Entry",
                    "poster_path": "/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
                    "release_date": "1999-10-15",
                    "vote_count": 29000,
                    "vote_average": 8.4,
                    "popularity": 85.0
                  },
                  {
                    "id": 99999,
                    "media_type": "tv",
                    "name": "Late Night Talk",
                    "character": "Self",
                    "poster_path": "/talk.jpg",
                    "first_air_date": "2020-01-01",
                    "genre_ids": [10767],
                    "episode_count": 1,
                    "vote_count": 4000,
                    "vote_average": 6.5,
                    "popularity": 20.0
                  },
                  {
                    "id": 120467,
                    "media_type": "movie",
                    "title": "The Grand Budapest Hotel",
                    "character": "Henckels",
                    "poster_path": "/eWdyYQreja6JGCzqHWXpWHDrrPo.jpg",
                    "release_date": "2014-02-26",
                    "vote_count": 15000,
                    "vote_average": 8.0,
                    "popularity": 45.0
                  },
                  {
                    "id": 777,
                    "media_type": "movie",
                    "title": "No Poster Film",
                    "character": "Lead",
                    "poster_path": null,
                    "vote_count": 50000,
                    "popularity": 100.0
                  }
                ]
              }
            }
        """.trimIndent()

        val profile = TmdbMediaExtrasClient.parsePersonProfile(
            payload,
            CastMember(id = "Edward Norton", name = "Edward Norton")
        )
        assertNotNull(profile)
        assertEquals("819", profile!!.id)
        assertEquals("American actor and filmmaker.", profile.biography)
        assertEquals("Acting", profile.knownForDepartment)
        assertEquals("1969-08-18", profile.birthday)
        assertEquals(3, profile.knownFor.size)
        assertEquals("Fight Club", profile.knownFor[0].title)
        assertEquals(1999, profile.knownFor[0].year)
        assertEquals("8.4", profile.knownFor[0].rating)
        assertEquals("The Grand Budapest Hotel", profile.knownFor[1].title)
        assertTrue(profile.knownFor.none { it.title == "No Poster Film" })
        assertEquals("Late Night Talk", profile.knownFor.last().title)
    }

    @Test
    fun parseSeasonExtrasExtractsPosterAndValidEpisodeRatings() {
        val payload = """
            {
              "season_number": 2,
              "poster_path": "/s2_poster.jpg",
              "episodes": [
                { "episode_number": 1, "vote_average": 8.74, "vote_count": 120 },
                { "episode_number": 2, "vote_average": 0.0, "vote_count": 0 },
                { "episode_number": 3, "vote_average": 9.1, "vote_count": 55 }
              ]
            }
        """.trimIndent()

        val extras = TmdbMediaExtrasClient.parseSeasonExtras(payload)
        assertNotNull(extras)
        assertEquals("https://image.tmdb.org/t/p/w342/s2_poster.jpg", extras!!.seasonPosterUrl)
        assertEquals("8.7", extras.episodeRatings[1])
        assertNull(extras.episodeRatings[2])
        assertEquals("9.1", extras.episodeRatings[3])
    }

    @Test
    fun addonMetaParserExtractsEpisodeRatingsAndSeasonPosters() {
        val payload = """
            {
              "meta": {
                "id": "tt0903747",
                "type": "series",
                "name": "Breaking Bad",
                "seasons": [
                  { "season": 1, "poster": "https://cdn.example/s1.jpg" }
                ],
                "videos": [
                  { "id": "tt0903747:1:1", "season": 1, "episode": 1, "title": "Pilot", "imdbRating": "9.0" },
                  { "id": "tt0903747:1:2", "season": 1, "episode": 2, "title": "Cat's in the Bag", "rating": 8.6 }
                ]
              }
            }
        """.trimIndent()

        val detail = AddonMetaParser.parseMeta(payload, addonName = "Nuvio")
        assertNotNull(detail)
        assertEquals("https://cdn.example/s1.jpg", detail!!.seasonPosters[1])
        assertEquals("9.0", detail.episodes[0].rating)
        assertEquals("8.6", detail.episodes[1].rating)
    }

    @Test
    fun parseMediaBrandingExtractsStudiosNetworksAndRegionalWatchProviders() {
        val payload = """
            {
              "production_companies": [
                { "id": 1, "name": "No Logo Inc", "logo_path": null },
                { "id": 174, "name": "Warner Bros. Pictures", "logo_path": "/wb.png" },
                { "id": 999, "name": "Warner Bros. Pictures", "logo_path": "/wb_dup.png" }
              ],
              "networks": [
                { "id": 49, "name": "HBO", "logo_path": "/hbo.png" }
              ],
              "watch/providers": {
                "results": {
                  "IN": {
                    "flatrate": [
                      { "provider_id": 119, "provider_name": "Amazon Prime Video", "logo_path": "/prime.jpg", "display_priority": 5 },
                      { "provider_id": 8, "provider_name": "Netflix", "logo_path": "/netflix.jpg", "display_priority": 1 }
                    ]
                  },
                  "US": {
                    "flatrate": [
                      { "provider_id": 1899, "provider_name": "Max", "logo_path": "/max.jpg", "display_priority": 1 }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val movieBranding = TmdbMediaExtrasClient.parseMediaBranding(payload, isTv = false, preferredRegion = "IN")
        assertNotNull(movieBranding)
        assertEquals("IN", movieBranding!!.region)
        assertEquals("Warner Bros. Pictures", movieBranding.studios[0].name)
        assertEquals("https://image.tmdb.org/t/p/w185/wb.png", movieBranding.studios[0].logoUrl)
        assertEquals(2, movieBranding.studios.size)
        assertTrue(movieBranding.networks.isEmpty())
        assertEquals(listOf("Netflix", "Amazon Prime Video"), movieBranding.watchProviders.map { it.name })
        assertEquals("https://image.tmdb.org/t/p/w92/netflix.jpg", movieBranding.watchProviders[0].logoUrl)

        val fallbackUs = TmdbMediaExtrasClient.parseMediaBranding(payload, isTv = true, preferredRegion = "DE")
        assertNotNull(fallbackUs)
        assertEquals("US", fallbackUs!!.region)
        assertEquals(listOf("HBO"), fallbackUs.networks.map { it.name })
        assertEquals(listOf("Max"), fallbackUs.watchProviders.map { it.name })

        assertNull(TmdbMediaExtrasClient.parseMediaBranding("{}", isTv = false, preferredRegion = "US"))
    }
}
