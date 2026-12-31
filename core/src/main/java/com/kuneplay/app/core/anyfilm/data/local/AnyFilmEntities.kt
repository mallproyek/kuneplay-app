package com.kuneplay.app.core.anyfilm.data.local

/**
 * Plain data models migrated from AnyFilm 4.11 (`data/local/MovieEntities.kt`).
 * Room annotations intentionally omitted: Kuneplay keeps its own database schema.
 */
data class FavoriteEntity(
    val id: String,
    val name: String,
    val poster: String,
    val isTvShow: Boolean,
    val rating: String? = null,
    val year: String? = null,
    val addedAt: Long = System.currentTimeMillis()
)

data class HistoryEntity(
    val id: String,
    val subjectId: String,
    val name: String,
    val poster: String,
    val isTvShow: Boolean,
    val season: Int,
    val episode: Int,
    val seeTime: Long,
    val totalTime: Long,
    val timestamp: Long = System.currentTimeMillis()
)
