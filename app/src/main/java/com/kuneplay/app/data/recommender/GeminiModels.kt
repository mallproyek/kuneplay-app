package com.kuneplay.app.data.recommender

import androidx.compose.runtime.Immutable
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import kotlinx.serialization.Serializable

/**
 * A live Gemini model verified directly against the user's own Google AI Studio API key.
 */
@Immutable
@Serializable
data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val badge: String,
    val summary: String,
    val majorVersion: Int,
    val minorVersion: Int,
    val variant: String, // "flash", "flash-lite", "pro", "other"
    val isPreview: Boolean,
    val isFreeFriendly: Boolean,
    val inputTokenLimit: Int = 0,
    val verifiedOnKey: Boolean = false
)

enum class RecommenderSeason(val id: String, val label: String) {
    SAKURA("sakura", "Sakura"),
    WINTER("winter", "Winter");

    companion object {
        fun fromId(raw: String?): RecommenderSeason =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: SAKURA
    }
}

/**
 * Local Bring-Your-Own-Key Google AI Studio state snapshot.
 */
@Immutable
data class GeminiVaultSnapshot(
    val hasKey: Boolean = false,
    val maskedKey: String = "",
    val preferredModelId: String = AUTO_MODEL_ID,
    val availableModels: List<GeminiModelOption> = emptyList(),
    val lastSyncedAtMs: Long = 0L,
    val dismissedTitleKeys: Set<String> = emptySet(),
    val catalogSchemaVersion: Int = 0,
    val season: RecommenderSeason = RecommenderSeason.SAKURA
) {
    val resolvedActiveModel: GeminiModelOption?
        get() = GeminiModelCatalog.resolveEffectiveModel(availableModels, preferredModelId)

    val activeModelLabel: String
        get() {
            val resolved = resolvedActiveModel
            return when {
                !hasKey -> "Not connected"
                preferredModelId == AUTO_MODEL_ID && resolved != null -> "Auto (${resolved.displayName})"
                resolved != null -> resolved.displayName
                preferredModelId != AUTO_MODEL_ID -> GeminiModelCatalog.prettifyModelId(preferredModelId)
                else -> "Auto"
            }
        }

    companion object {
        const val AUTO_MODEL_ID = "auto"
        const val CURRENT_SCHEMA_VERSION = 3
    }
}

enum class MediaFormatFilter(
    val label: String,
    val promptHint: String,
    @androidx.annotation.StringRes val labelRes: Int
) {
    ALL("All", "a balanced mix of movies and series", com.kuneplay.app.R.string.library_filter_all),
    MOVIES("Movies", "feature films only (no TV series)", com.kuneplay.app.R.string.home_tab_movies),
    SERIES("Series", "TV series or limited series only (no movies)", com.kuneplay.app.R.string.search_type_series),
    ANIME("Anime", "anime movies or anime series only", com.kuneplay.app.R.string.home_tab_anime)
}

enum class EraFilter(
    val label: String,
    val promptHint: String,
    @androidx.annotation.StringRes val labelRes: Int? = null
) {
    ANY("Any era", "any release year", com.kuneplay.app.R.string.recommender_era_any),
    FRESH("2020s", "released in 2020 or newer", null),
    MODERN("2010s", "released between 2010 and 2019", null),
    NOSTALGIC("90s–00s", "released between 1990 and 2009", com.kuneplay.app.R.string.recommender_era_nostalgic),
    CLASSIC("Classic", "released before 1990", com.kuneplay.app.R.string.recommender_era_classic)
}

enum class RuntimeFilter(
    val label: String,
    val promptHint: String,
    @androidx.annotation.StringRes val labelRes: Int
) {
    ANY("Any length", "any runtime", com.kuneplay.app.R.string.recommender_runtime_any),
    QUICK("Short", "under 100 minutes or short-episode series", com.kuneplay.app.R.string.recommender_runtime_short),
    FEATURE("Standard", "around 100 to 140 minutes or tight seasons", com.kuneplay.app.R.string.recommender_runtime_standard),
    EPIC("Long", "over 140 minutes or deep multi-season sagas", com.kuneplay.app.R.string.recommender_runtime_long)
}

enum class RefinementShift(val label: String, val promptInstruction: String) {
    DARKER("Darker", "Shift darker, more atmospheric, tense, and emotionally raw."),
    WARMER("Lighter", "Shift warmer, lighter, more uplifting, and humane."),
    DEEPER_CUTS("Hidden gems", "Go off the beaten path — overlooked international, indie, or cult gems."),
    FRESH_WAVE("Try again", "Keep the exact same mood, but give completely fresh, different titles.")
}

@Immutable
data class SeedMediaItem(
    val id: String,
    val title: String,
    val year: Int? = null,
    val type: MediaType = MediaType.MOVIE,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val rating: String? = null,
    val sourceHint: String? = null
)

@Immutable
data class TasteTitle(
    val mediaId: String,
    val title: String,
    val year: Int? = null,
    val mediaType: String = "MOVIE",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val isCompleted: Boolean = false
)

@Immutable
data class UserTasteProfile(
    val recentWatched: List<TasteTitle> = emptyList(),
    val completedTitles: List<TasteTitle> = emptyList(),
    val savedWatchlist: List<TasteTitle> = emptyList(),
    val watchedNormalizedTitles: Set<String> = emptySet(),
    val watchedTmdbIds: Set<String> = emptySet()
) {
    val totalHistorySignals: Int
        get() = recentWatched.size + completedTitles.size + savedWatchlist.size

    val quickSeedSuggestions: List<SeedMediaItem>
        get() {
            val seen = HashSet<String>()
            val combined = completedTitles + recentWatched + savedWatchlist
            val result = ArrayList<SeedMediaItem>(12)
            for (entry in combined) {
                val clean = entry.title.trim()
                if (clean.isBlank()) continue
                if (!seen.add(clean.lowercase())) continue
                val type = when {
                    entry.mediaType.equals("ANIME", ignoreCase = true) -> MediaType.ANIME
                    entry.mediaType.contains("TV", ignoreCase = true) -> MediaType.TV_SERIES
                    else -> MediaType.MOVIE
                }
                result.add(
                    SeedMediaItem(
                        id = entry.mediaId,
                        title = clean,
                        year = entry.year,
                        type = type,
                        posterUrl = entry.posterUrl,
                        backdropUrl = entry.backdropUrl,
                        sourceHint = if (entry.isCompleted) "Watched" else "Watchlist"
                    )
                )
                if (result.size >= 12) break
            }
            return result
        }
}

@Immutable
data class SeedEnrichedContext(
    val seed: SeedMediaItem,
    val genres: List<String> = emptyList(),
    val contentRating: String? = null,
    val synopsis: String? = null,
    val originalLanguage: String? = null,
    val tmdbSimilarTitles: List<String> = emptyList(),
    val tmdbSimilarItems: List<MediaItem> = emptyList()
)

@Immutable
data class RecommenderMoodState(
    /** 0f = Dark & tense, 1f = Light & warm */
    val warmth: Float = 0.45f,
    /** 0f = Slow & atmospheric, 1f = Fast & gripping */
    val pace: Float = 0.48f,
    /** True once the user intentionally sculpts the 2D mood pad (prevents default center from overriding seeds). */
    val moodFieldTouched: Boolean = false,
    /** 0f = Grounded, 1f = Mind-bending */
    val mindBend: Float = 0.35f,
    /** 0f = Popular classics, 1f = Hidden gems */
    val discoveryDepth: Float = 0.45f,
    val format: MediaFormatFilter = MediaFormatFilter.ALL,
    val era: EraFilter = EraFilter.ANY,
    val runtime: RuntimeFilter = RuntimeFilter.ANY,
    val seeds: List<SeedMediaItem> = emptyList(),
    val whisperPrompt: String = "",
    val blendWatchHistory: Boolean = true,
    val excludeAlreadyWatched: Boolean = true
) {
    val activeFilterCount: Int
        get() {
            var count = 0
            if (format != MediaFormatFilter.ALL) count++
            if (era != EraFilter.ANY) count++
            if (runtime != RuntimeFilter.ANY) count++
            if (mindBend > 0.65f || mindBend < 0.15f) count++
            if (discoveryDepth > 0.68f || discoveryDepth < 0.18f) count++
            return count
        }
}

@Immutable
data class CuratedPick(
    val uid: String,
    val mediaItem: MediaItem,
    val reason: String,
    val accentHex: String? = null
)

enum class RecommenderStage {
    COMPOSER,
    LOADING,
    RESULTS,
    ERROR
}

@Serializable
data class GeminiRawRecommendationPayload(
    val picks: List<GeminiRawPick> = emptyList()
)

@Serializable
data class GeminiRawPick(
    val title: String = "",
    val year: Int? = null,
    val media_type: String = "movie",
    val reason: String = "",
    val why_for_you: String = "",
    val color_hint: String? = null
)

sealed interface KeyVerificationResult {
    data class Success(
        val activeModel: GeminiModelOption,
        val models: List<GeminiModelOption>,
        val filteredOutPaidCount: Int = 0,
        val totalDiscoveredCount: Int = models.size
    ) : KeyVerificationResult

    data class Failure(
        val message: String,
        val isAuthError: Boolean = false,
        val isRateLimited: Boolean = false
    ) : KeyVerificationResult
}
