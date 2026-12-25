package com.kuneplay.app.ui.search

import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.util.FuzzySearchMatcher

internal fun normalizeSearchText(input: String): String =
    FuzzySearchMatcher.normalize(input)

internal fun matchesSearchTokens(title: String, query: String): Boolean =
    FuzzySearchMatcher.matches(title, query)

private fun parseRecencyScore(item: MediaItem): Int {
    val date = item.releaseDate?.trim()
    if (!date.isNullOrBlank() && date.length >= 4) {
        val parts = date.split('-')
        val year = parts.getOrNull(0)?.toIntOrNull()
        if (year != null && year in 1800..2200) {
            val month = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 12) ?: 0
            val day = parts.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 31) ?: 0
            return year * 10000 + month * 100 + day
        }
    }
    return (item.year ?: 0) * 10000
}

fun rankSearchResultsBestMatch(
    items: List<MediaItem>,
    query: String,
    correctedQuery: String? = null
): List<MediaItem> {
    if (items.size <= 1) return items
    val normQuery = FuzzySearchMatcher.normalize(query)
    val normCorrected = correctedQuery?.let { FuzzySearchMatcher.normalize(it) }.orEmpty()
    if (normQuery.isBlank() && normCorrected.isBlank()) {
        return items.sortedWith(
            compareByDescending<MediaItem> { if (!it.posterUrl.isNullOrBlank() && (it.rating?.toFloatOrNull() ?: 0f) > 0f) 1 else 0 }
                .thenByDescending { parseRecencyScore(it) }
                .thenByDescending { it.rating?.toFloatOrNull() ?: 0f }
                .thenBy { it.title.length }
        )
    }

    fun matchTier(item: MediaItem): Int {
        val baseTier = if (normQuery.isNotBlank()) FuzzySearchMatcher.matchTier(item.title, query) else 0
        val correctedTier = if (normCorrected.isNotBlank()) FuzzySearchMatcher.matchTier(item.title, correctedQuery!!) else 0
        return maxOf(baseTier, correctedTier)
    }

    return items.sortedWith(
        compareByDescending<MediaItem> { matchTier(it) }
            .thenByDescending { if (!it.posterUrl.isNullOrBlank() && (it.rating?.toFloatOrNull() ?: 0f) > 0f) 1 else 0 }
            .thenByDescending { parseRecencyScore(it) }
            .thenByDescending { it.rating?.toFloatOrNull() ?: 0f }
            .thenBy { it.title.length }
    )
}
