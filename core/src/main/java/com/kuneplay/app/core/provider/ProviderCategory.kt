package com.kuneplay.app.core.provider

import com.kuneplay.app.core.model.MediaType

/**
 * Categories exposed to provider routing. The UI/domain selects a content category
 * instead of hard-coding provider names; providers declare compatibility through
 * [com.kuneplay.app.core.model.UniversalPlugin.supportedTypes].
 */
enum class ProviderCategory(val mediaTypes: Set<MediaType>) {
    MOVIES(setOf(MediaType.MOVIE)),
    TV_SHOWS(setOf(MediaType.TV_SERIES)),
    ANIME(setOf(MediaType.ANIME)),
    LIVE_TV(setOf(MediaType.LIVE_TV)),
    ALL(MediaType.entries.toSet());

    fun matches(supportedTypes: Set<MediaType>): Boolean {
        if (this == ALL) return true
        if (supportedTypes.isEmpty()) return false
        return supportedTypes.any { it in mediaTypes }
    }

    companion object {
        fun fromMediaType(type: MediaType?): ProviderCategory = when (type) {
            MediaType.MOVIE -> MOVIES
            MediaType.TV_SERIES -> TV_SHOWS
            MediaType.ANIME -> ANIME
            MediaType.LIVE_TV -> LIVE_TV
            null -> ALL
        }

        fun fromMediaTypeLabel(
            mediaType: String?,
            hasEpisodicContext: Boolean = false
        ): ProviderCategory {
            return when (mediaType?.trim()?.lowercase().orEmpty()) {
                "movie", "movies", "film" -> MOVIES
                "tv", "tv_series", "tv_show", "tv_shows", "series", "show", "shows" -> TV_SHOWS
                "anime", "donghua" -> ANIME
                "live", "live_tv", "channel", "tv_channel" -> LIVE_TV
                else -> if (hasEpisodicContext) TV_SHOWS else ALL
            }
        }
    }
}
