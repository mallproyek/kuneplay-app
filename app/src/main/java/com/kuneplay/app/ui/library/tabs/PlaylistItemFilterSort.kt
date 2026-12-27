package com.kuneplay.app.ui.library.tabs

import androidx.annotation.StringRes
import com.kuneplay.app.R
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.repository.PlaylistItem

/**
 * Simple item filters for playlist detail (Fase 10). Intentionally flat — no folders or nested groups.
 */
enum class PlaylistItemFilter(@StringRes val labelRes: Int) {
    ALL(R.string.library_playlist_filter_all),
    MOVIES(R.string.library_playlist_filter_movies),
    SERIES(R.string.library_playlist_filter_series),
    UNFINISHED(R.string.library_playlist_filter_unfinished),
    COMPLETED(R.string.library_playlist_filter_completed)
}

/**
 * Item ordering options for playlist detail. [CUSTOM] preserves the user's manual order (and enables reordering).
 */
enum class PlaylistItemSort(@StringRes val labelRes: Int) {
    CUSTOM(R.string.library_playlist_sort_custom),
    TITLE(R.string.library_playlist_sort_title),
    YEAR_DESC(R.string.library_playlist_sort_year)
}

fun filterAndSortPlaylistItems(
    items: List<PlaylistItem>,
    historyMap: Map<String, PlaybackHistoryEntity>,
    filter: PlaylistItemFilter,
    sort: PlaylistItemSort
): List<PlaylistItem> {
    val filtered = when (filter) {
        PlaylistItemFilter.ALL -> items
        PlaylistItemFilter.MOVIES -> items.filterNot { it.isTvSeries }
        PlaylistItemFilter.SERIES -> items.filter { it.isTvSeries }
        PlaylistItemFilter.UNFINISHED -> items.filter { item ->
            historyMap[item.mediaId]?.isCompleted != true
        }
        PlaylistItemFilter.COMPLETED -> items.filter { item ->
            historyMap[item.mediaId]?.isCompleted == true
        }
    }

    return when (sort) {
        PlaylistItemSort.CUSTOM -> filtered
        PlaylistItemSort.TITLE -> filtered.sortedWith(
            compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        PlaylistItemSort.YEAR_DESC -> filtered.sortedByDescending { it.year ?: 0 }
    }
}
