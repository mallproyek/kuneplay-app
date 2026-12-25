package com.kuneplay.app.ui.home

import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAnimeTabTest {

    @Test
    fun computeHomeTabs_centersAllWithTrendingAndAnimeLeftAndMoviesAndTvRight() {
        val movieRow = CatalogRow(
            title = "Trending Movies",
            items = listOf(MediaItem(id = "1", title = "Dune", url = "tmdb://1", posterUrl = null, type = MediaType.MOVIE))
        )
        val tvRow = CatalogRow(
            title = "Popular TV Shows",
            items = listOf(MediaItem(id = "2", title = "Severance", url = "tmdb://2", posterUrl = null, type = MediaType.TV_SERIES))
        )

        val tabs = computeHomeTabs(listOf(movieRow, tvRow))

        assertEquals(
            listOf(
                HomeFilterTab.TRENDING,
                HomeFilterTab.ANIME,
                HomeFilterTab.ALL,
                HomeFilterTab.MOVIES,
                HomeFilterTab.TV_SHOWS
            ),
            tabs
        )
        assertEquals(2, tabs.indexOf(HomeFilterTab.ALL))
        assertTrue(HomeFilterTab.ANIME in tabs)
    }

    @Test
    fun classifyCatalogItem_placesAnimeMoviesInAnimeAndRegularMoviesInMovies() {
        val animeSeries = MediaItem(id = "10", title = "Frieren", url = "tmdb://10", posterUrl = null, type = MediaType.ANIME)
        val animeFilm = MediaItem(id = "11", title = "Spirited Away", url = "tmdb://11", posterUrl = null, type = MediaType.MOVIE)
        val regularFilm = MediaItem(id = "12", title = "Oppenheimer", url = "tmdb://12", posterUrl = null, type = MediaType.MOVIE)

        assertEquals(HomeFilterTab.ANIME, classifyCatalogItem(animeSeries, "Trending Anime Series"))
        assertEquals(HomeFilterTab.ANIME, classifyCatalogItem(animeFilm, "Popular Anime Movies"))
        assertEquals(HomeFilterTab.MOVIES, classifyCatalogItem(regularFilm, "Popular Movies"))
    }

    @Test
    fun deduplicateHomeCatalogRows_eliminatesDuplicatesFromTop10ThroughAllBottomRows() {
        val topTen = listOf(
            MediaItem(id = "100", title = "Dune: Part Two", url = "tmdb://100", posterUrl = "p1", backdropUrl = "b1", type = MediaType.MOVIE, year = 2024),
            MediaItem(id = "200", title = "Severance", url = "tmdb://200", posterUrl = "p2", backdropUrl = "b2", type = MediaType.TV_SERIES, year = 2022)
        )
        val rows = listOf(
            CatalogRow("Row 1", listOf(
                MediaItem(id = "tmdb:100", title = "Dune: Part Two", url = "tmdb://100", posterUrl = "p", type = MediaType.MOVIE, year = 2024),
                MediaItem(id = "101", title = "Inception", url = "tmdb://101", posterUrl = "p", type = MediaType.MOVIE, year = 2010)
            )),
            CatalogRow("Row 2", listOf(
                MediaItem(id = "102", title = "Arrival", url = "tmdb://102", posterUrl = "p", type = MediaType.MOVIE, year = 2016)
            )),
            CatalogRow("Row 3", listOf(
                MediaItem(id = "103", title = "Blade Runner 2049", url = "tmdb://103", posterUrl = "p", type = MediaType.MOVIE, year = 2017)
            )),
            CatalogRow("Row 4", listOf(
                MediaItem(id = "101", title = "Inception", url = "tmdb://101", posterUrl = "p", type = MediaType.MOVIE, year = 2010),
                MediaItem(id = "999", title = "Arrival", url = "tmdb://999", posterUrl = "p", type = MediaType.MOVIE, year = 2016),
                MediaItem(id = "104", title = "Interstellar", url = "tmdb://104", posterUrl = "p", type = MediaType.MOVIE, year = 2014)
            )),
            CatalogRow("Row 5", listOf(
                MediaItem(id = "105", title = "The Batman", url = "tmdb://105", posterUrl = "p", type = MediaType.MOVIE, year = 2022)
            )),
            CatalogRow("Row 6", listOf(
                MediaItem(id = "888", title = "Dune: Part Two!", url = "tmdb://888", posterUrl = "p", type = MediaType.MOVIE, year = 2024),
                MediaItem(id = "106", title = "Parasite", url = "tmdb://106", posterUrl = "p", type = MediaType.MOVIE, year = 2019)
            )),
            CatalogRow("Row 7", listOf(
                MediaItem(id = "107", title = "Frieren", url = "tmdb://107", posterUrl = "p", type = MediaType.ANIME, year = 2023)
            )),
            CatalogRow("Row 8 (All Duplicates)", listOf(
                MediaItem(id = "200", title = "Severance", url = "tmdb://200", posterUrl = "p", type = MediaType.TV_SERIES, year = 2022),
                MediaItem(id = "104", title = "Interstellar", url = "tmdb://104", posterUrl = "p", type = MediaType.MOVIE, year = 2014),
                MediaItem(id = "777", title = "Parasite", url = "tmdb://777", posterUrl = "p", type = MediaType.MOVIE, year = 2019)
            ))
        )

        val deduped = deduplicateHomeCatalogRows(topTenItems = topTen, rows = rows)

        // Row 8 was 100% duplicates so it must be dropped completely
        assertEquals(7, deduped.size)
        assertFalse(deduped.any { it.title == "Row 8 (All Duplicates)" })

        // Verify Top 10 items + every remaining card across all 7 rows has zero ID or title+year duplicates
        val seenIds = topTen.map { it.id }.toMutableSet()
        val seenTitleYears = topTen.map { "${it.type.name}|${it.title.lowercase().filter(Char::isLetterOrDigit)}|${it.year}" }.toMutableSet()
        for (row in deduped) {
            for (item in row.items) {
                val cleanId = item.id.removePrefix("tmdb:")
                val tk = "${item.type.name}|${item.title.lowercase().filter(Char::isLetterOrDigit)}|${item.year}"
                assertTrue("Duplicate id leaked into ${row.title}: $cleanId", seenIds.add(cleanId))
                assertTrue("Duplicate title+year leaked into ${row.title}: $tk", seenTitleYears.add(tk))
            }
        }
        assertEquals(listOf("104"), deduped.first { it.title == "Row 4" }.items.map { it.id })
        assertEquals(listOf("106"), deduped.first { it.title == "Row 6" }.items.map { it.id })
    }

    @Test
    fun isHeroEligible_blocksOver100EpisodeSeriesAndSoapsAcrossAllRegions() {
        val over100 = MediaItem(
            id = "301", title = "Long Serial", url = "tmdb://301", posterUrl = "p", backdropUrl = "b",
            type = MediaType.TV_SERIES, episodeCount = 101
        )
        val hugeSerial = MediaItem(
            id = "302", title = "Mega Soap", url = "tmdb://302", posterUrl = "p", backdropUrl = "b",
            type = MediaType.TV_SERIES, episodeCount = 500
        )
        val exact100 = MediaItem(
            id = "303", title = "Limit Series", url = "tmdb://303", posterUrl = "p", backdropUrl = "b",
            type = MediaType.TV_SERIES, episodeCount = 100
        )
        val limited24 = MediaItem(
            id = "304", title = "Prestige Mini", url = "tmdb://304", posterUrl = "p", backdropUrl = "b",
            type = MediaType.TV_SERIES, episodeCount = 24
        )
        val soapGenre = MediaItem(
            id = "305", title = "Daily Drama", url = "tmdb://305", posterUrl = "p", backdropUrl = "b",
            type = MediaType.TV_SERIES, genres = listOf("Drama", "Soap")
        )
        val soapFlagged = MediaItem(
            id = "306", title = "Flagged Serial", url = "tmdb://306", posterUrl = "p", backdropUrl = "b",
            type = MediaType.TV_SERIES
        )

        assertFalse(isHeroEligible(over100, isSoapCheck = { false }))
        assertFalse(isHeroEligible(hugeSerial, isSoapCheck = { false }))
        assertTrue(isHeroEligible(exact100, isSoapCheck = { false }))
        assertTrue(isHeroEligible(limited24, isSoapCheck = { false }))
        assertFalse(isHeroEligible(soapGenre, isSoapCheck = { false }))
        assertFalse(isHeroEligible(soapFlagged, isSoapCheck = { it.id == "306" }))
    }

    @Test
    fun buildHeroItemsForTab_producesDedicatedCategoryHeroesForAllFiveTabs() {
        val m1 = MediaItem(id = "1", title = "Movie One", url = "tmdb://1", posterUrl = "p1", backdropUrl = "b1", type = MediaType.MOVIE, logoUrl = "l1")
        val m2 = MediaItem(id = "2", title = "Movie Two", url = "tmdb://2", posterUrl = "p2", backdropUrl = "b2", type = MediaType.MOVIE, logoUrl = "l2")
        val tvGood = MediaItem(id = "3", title = "Prestige Series", url = "tmdb://3", posterUrl = "p3", backdropUrl = "b3", type = MediaType.TV_SERIES, episodeCount = 10, logoUrl = "l3")
        val tvOver100 = MediaItem(id = "4", title = "Daily Soap 500", url = "tmdb://4", posterUrl = "p4", backdropUrl = "b4", type = MediaType.TV_SERIES, episodeCount = 500, logoUrl = "l4")
        val anime1 = MediaItem(id = "5", title = "Frieren", url = "tmdb://5", posterUrl = "p5", backdropUrl = "b5", type = MediaType.ANIME, episodeCount = 28, logoUrl = "l5")
        val trend1 = MediaItem(id = "6", title = "Trending Pick", url = "tmdb://6", posterUrl = "p6", backdropUrl = "b6", type = MediaType.MOVIE, logoUrl = "l6")

        val trendingRow = CatalogRow("Trending Today", listOf(trend1, m1), eyebrow = "TRENDING")
        val movieRow = CatalogRow("Popular Movies", listOf(m1, m2))
        val tvRow = CatalogRow("Popular Web Series", listOf(tvGood, tvOver100))
        val animeRow = CatalogRow("Trending Anime Series", listOf(anime1))
        val allRows = listOf(trendingRow, movieRow, tvRow, animeRow)

        val moviesHero = buildHeroItemsForTab(HomeFilterTab.MOVIES, listOf(movieRow), emptyList(), seed = 42L, isSoapCheck = { false })
        val tvHero = buildHeroItemsForTab(HomeFilterTab.TV_SHOWS, listOf(tvRow), emptyList(), seed = 42L, isSoapCheck = { false })
        val animeHero = buildHeroItemsForTab(HomeFilterTab.ANIME, listOf(animeRow), emptyList(), seed = 42L, isSoapCheck = { false })
        val trendingHero = buildHeroItemsForTab(HomeFilterTab.TRENDING, listOf(trendingRow), emptyList(), seed = 42L, isSoapCheck = { false })
        val allHero = buildHeroItemsForTab(HomeFilterTab.ALL, allRows, emptyList(), seed = 42L, isSoapCheck = { false })

        assertTrue(moviesHero.isNotEmpty())
        assertTrue(moviesHero.all { it.type == MediaType.MOVIE })

        assertEquals(listOf("3"), tvHero.map { it.id })
        assertTrue(tvHero.all { it.type == MediaType.TV_SERIES && (it.episodeCount ?: 0) <= MAX_HERO_EPISODE_COUNT })

        assertEquals(listOf("5"), animeHero.map { it.id })
        assertTrue(animeHero.all { it.type == MediaType.ANIME })

        assertTrue(trendingHero.any { it.id == "6" })
        assertTrue(trendingHero.all { it.id in setOf("6", "1") })

        assertFalse(allHero.any { it.id == "4" })
        assertTrue(allHero.size >= 4)
    }
}
