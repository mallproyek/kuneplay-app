package com.kuneplay.app.ui.library.tabs

import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.repository.PlaylistItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistItemFilterSortTest {

    private fun item(
        mediaId: String,
        title: String,
        year: Int? = null,
        isTvSeries: Boolean = false,
    ) = PlaylistItem(mediaId = mediaId, title = title, year = year, isTvSeries = isTvSeries)

    private fun history(mediaId: String, completed: Boolean) = PlaybackHistoryEntity(
        id = "default_user::test::$mediaId",
        mediaId = mediaId,
        title = mediaId,
        episodeTitle = null,
        seasonNumber = null,
        episodeNumber = null,
        posterUrl = null,
        backdropUrl = null,
        currentPositionMs = 0L,
        durationMs = 1000L,
        isCompleted = completed,
    )

    private val items = listOf(
        item("m1", "Zeta", 2020),
        item("s1", "alpha", 2024, isTvSeries = true),
        item("m2", "Beta", 2018),
        item("s2", "Gamma", 2022, isTvSeries = true),
    )
    private val historyMap = mapOf(
        "m1" to history("m1", completed = true),
        "s1" to history("s1", completed = false),
    )

    @Test
    fun `filter ALL with CUSTOM keeps original playlist order`() {
        val result = filterAndSortPlaylistItems(items, historyMap, PlaylistItemFilter.ALL, PlaylistItemSort.CUSTOM)
        assertEquals(listOf("m1", "s1", "m2", "s2"), result.map { it.mediaId })
    }

    @Test
    fun `filter MOVIES and SERIES split by isTvSeries`() {
        assertEquals(
            listOf("m1", "m2"),
            filterAndSortPlaylistItems(items, historyMap, PlaylistItemFilter.MOVIES, PlaylistItemSort.CUSTOM).map { it.mediaId },
        )
        assertEquals(
            listOf("s1", "s2"),
            filterAndSortPlaylistItems(items, historyMap, PlaylistItemFilter.SERIES, PlaylistItemSort.CUSTOM).map { it.mediaId },
        )
    }

    @Test
    fun `filter UNFINISHED and COMPLETED rely on completed history rows only`() {
        assertEquals(
            listOf("s1", "m2", "s2"),
            filterAndSortPlaylistItems(items, historyMap, PlaylistItemFilter.UNFINISHED, PlaylistItemSort.CUSTOM).map { it.mediaId },
        )
        assertEquals(
            listOf("m1"),
            filterAndSortPlaylistItems(items, historyMap, PlaylistItemFilter.COMPLETED, PlaylistItemSort.CUSTOM).map { it.mediaId },
        )
    }

    @Test
    fun `sort TITLE is case insensitive and YEAR_DESC puts missing years first`() {
        assertEquals(
            listOf("s1", "m2", "s2", "m1"),
            filterAndSortPlaylistItems(items, emptyMap(), PlaylistItemFilter.ALL, PlaylistItemSort.TITLE).map { it.mediaId },
        )
        assertEquals(
            listOf("s1", "s2", "m1", "m2"),
            filterAndSortPlaylistItems(items, emptyMap(), PlaylistItemFilter.ALL, PlaylistItemSort.YEAR_DESC).map { it.mediaId },
        )
        val withNullYear = items + item("m3", "No Year", null)
        val sorted = filterAndSortPlaylistItems(withNullYear, emptyMap(), PlaylistItemFilter.ALL, PlaylistItemSort.YEAR_DESC)
        assertTrue(sorted.any { it.mediaId == "m3" })
        assertEquals(sorted.last().mediaId, "m3")
    }
}
