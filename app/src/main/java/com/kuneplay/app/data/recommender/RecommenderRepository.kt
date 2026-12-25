package com.kuneplay.app.data.recommender

import android.content.Context
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.network.DohDns
import com.kuneplay.app.core.repository.ProviderRepository
import com.kuneplay.app.core.util.TmdbBridge
import com.kuneplay.app.data.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/**
 * Coordinates the encrypted BYOK key vault, fast verified Gemini recommendations,
 * active profile watch history/watchlist, and fast parallel TMDB artwork matching.
 */
class RecommenderRepository(
    context: Context,
    private val vault: GeminiKeyVault = GeminiKeyVault.getInstance(context),
    private val geminiApi: GeminiApiClient = GeminiApiClient(),
    private val libraryRepository: LibraryRepository = LibraryRepository.getInstance(context)
) {
    private val tmdbClient get() = DohDns.metadataClient

    val vaultState: StateFlow<GeminiVaultSnapshot> = vault.vaultState

    val tasteProfileFlow: Flow<UserTasteProfile> = combine(
        libraryRepository.history,
        libraryRepository.completed,
        libraryRepository.watchlist
    ) { historyList, completedList, watchlistList ->
        val completed = completedList
            .distinctBy { normalizeKey(it.title) }
            .take(40)
            .map {
                TasteTitle(
                    mediaId = it.mediaId,
                    title = it.title,
                    mediaType = it.mediaType ?: if (it.seasonNumber != null) "TV_SERIES" else "MOVIE",
                    posterUrl = it.posterUrl,
                    backdropUrl = it.backdropUrl,
                    isCompleted = true
                )
            }
        // Only treat titles as positive taste signals if user finished them (>=65% progress) and didn't dismiss them!
        val engagedHistory = historyList.filter { entry ->
            !entry.isDismissedFromContinueWatching && (
                entry.isCompleted ||
                    (entry.durationMs > 0L && (entry.currentPositionMs.toFloat() / entry.durationMs.toFloat()) >= 0.65f)
                )
        }
        val recent = engagedHistory
            .distinctBy { normalizeKey(it.title) }
            .take(35)
            .map {
                TasteTitle(
                    mediaId = it.mediaId,
                    title = it.title,
                    mediaType = it.mediaType ?: if (it.seasonNumber != null) "TV_SERIES" else "MOVIE",
                    posterUrl = it.posterUrl,
                    backdropUrl = it.backdropUrl,
                    isCompleted = it.isCompleted
                )
            }
        val saved = watchlistList
            .distinctBy { normalizeKey(it.title) }
            .take(30)
            .map {
                TasteTitle(
                    mediaId = it.mediaId,
                    title = it.title,
                    year = it.year,
                    mediaType = it.mediaType,
                    posterUrl = it.posterUrl,
                    backdropUrl = it.backdropUrl,
                    isCompleted = false
                )
            }

        val watchedNames = HashSet<String>()
        val watchedIds = HashSet<String>()
        (completedList + historyList).forEach { entry ->
            val k = normalizeKey(entry.title)
            if (k.isNotBlank()) watchedNames.add(k)
            val idClean = cleanNumericId(entry.mediaId)
            if (idClean.isNotBlank()) watchedIds.add(idClean)
        }

        UserTasteProfile(
            recentWatched = recent,
            completedTitles = completed,
            savedWatchlist = saved,
            watchedNormalizedTitles = watchedNames,
            watchedTmdbIds = watchedIds
        )
    }

    val bookmarkedIdsFlow: Flow<Set<String>> = libraryRepository.watchlist.map { list ->
        list.map { it.mediaId }.toSet()
    }

    suspend fun verifyAndSaveKey(rawKey: String): KeyVerificationResult {
        val result = geminiApi.verifyKeyAndDiscoverModels(rawKey)
        if (result is KeyVerificationResult.Success) {
            vault.saveVerifiedConnection(
                apiKey = rawKey.trim(),
                models = result.models
            )
        }
        return result
    }

    suspend fun refreshAvailableModels(): Result<List<GeminiModelOption>> {
        val key = vault.getDecryptedApiKey()
            ?: return Result.failure(IllegalStateException("No API key saved yet."))
        val result = geminiApi.fetchVerifiedWorkingModels(key)
        result.getOrNull()?.let { models ->
            vault.updateDiscoveredModels(models)
        }
        return result
    }

    suspend fun setPreferredModel(modelId: String) {
        vault.setPreferredModelId(modelId)
    }

    suspend fun setSeason(season: RecommenderSeason) {
        vault.setSeason(season)
    }

    suspend fun clearSavedKey() {
        vault.clearKey()
    }

    suspend fun dismissRecommendation(title: String) {
        vault.dismissTitle(normalizeKey(title))
    }

    suspend fun restoreDismissedRecommendation(title: String) {
        vault.restoreDismissedTitle(normalizeKey(title))
    }

    suspend fun toggleWatchlist(item: MediaItem): Boolean {
        return libraryRepository.toggleWatchlist(item)
    }

    suspend fun searchSeedCandidates(query: String): List<SeedMediaItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        val localHits = try {
            TmdbBridge.searchLocalCachedCatalogs(clean, limit = 12)
        } catch (_: Exception) {
            emptyList()
        }
        val primaryHits = try {
            ProviderRepository.Default.searchPrimaryAddonOnly(clean)
        } catch (_: Exception) {
            emptyList()
        }
        val combinedPrimary = (localHits + primaryHits)
        val matches = if (primaryHits.isNotEmpty() || localHits.isNotEmpty()) {
            combinedPrimary
        } else {
            try {
                if (!TmdbBridge.isQuotaLimited()) {
                    TmdbBridge.searchMulti(tmdbClient, clean)
                } else {
                    emptyList()
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
        matches
            .filter { it.title.isNotBlank() }
            .distinctBy { "${it.type.name}_${it.id}" }
            .take(12)
            .map { item ->
                SeedMediaItem(
                    id = item.id,
                    title = item.title,
                    year = item.year,
                    type = item.type,
                    posterUrl = item.posterUrl,
                    backdropUrl = item.backdropUrl,
                    rating = item.rating
                )
            }
    }

    sealed interface CurateOutcome {
        data class Success(
            val usedModel: GeminiModelOption,
            val picks: List<CuratedPick>
        ) : CurateOutcome

        data class Failure(
            val message: String,
            val isAuthError: Boolean = false,
            val isRateLimited: Boolean = false
        ) : CurateOutcome
    }

    /**
     * Fast end-to-end curation:
     * 1. Ensures verified working models are cached for this key (auto-probes once if stale/pre-v2).
     * 2. Calls Gemini with fast low-latency thinking config (~2–4s).
     * 3. Resolves posters/backdrops/ratings in parallel via fast `TmdbBridge.searchMulti` (~0.3–0.6s).
     */
    suspend fun curateRecommendations(
        mood: RecommenderMoodState,
        tasteProfile: UserTasteProfile,
        previouslyShownTitles: Set<String>,
        refinementShift: RefinementShift?
    ): CurateOutcome = withContext(Dispatchers.IO) {
        val apiKey = vault.getDecryptedApiKey()
        if (apiKey.isNullOrBlank()) {
            return@withContext CurateOutcome.Failure(
                message = "Connect your free Google AI Studio key first.",
                isAuthError = true
            )
        }

        val snapshot = vault.vaultFlow.first()
        val now = System.currentTimeMillis()
        val needsRefresh = snapshot.availableModels.isEmpty() ||
            snapshot.catalogSchemaVersion < GeminiVaultSnapshot.CURRENT_SCHEMA_VERSION ||
            (now - snapshot.lastSyncedAtMs > 24L * 60 * 60 * 1000)

        val liveModels = if (needsRefresh) {
            when (val probe = geminiApi.verifyKeyAndDiscoverModels(apiKey)) {
                is KeyVerificationResult.Success -> {
                    vault.updateDiscoveredModels(probe.models)
                    probe.models
                }
                is KeyVerificationResult.Failure -> {
                    if (snapshot.availableModels.isNotEmpty()) {
                        snapshot.availableModels
                    } else {
                        return@withContext CurateOutcome.Failure(
                            message = probe.message,
                            isAuthError = probe.isAuthError,
                            isRateLimited = probe.isRateLimited
                        )
                    }
                }
            }
        } else {
            snapshot.availableModels
        }

        // Enrich selected "Similar to..." seeds in parallel via TMDB to get REAL genres, maturity rating,
        // synopsis, and real viewer-backed TMDB collaborative recommendations (~250ms, cached)!
        val seedContexts = enrichSeedsWithTmdb(mood.seeds)

        val genResult = geminiApi.generateRecommendations(
            apiKey = apiKey,
            availableModels = liveModels,
            preferredModelId = snapshot.preferredModelId,
            mood = mood,
            tasteProfile = tasteProfile,
            previouslyShownTitles = previouslyShownTitles,
            dismissedTitles = snapshot.dismissedTitleKeys,
            refinementShift = refinementShift,
            seedContexts = seedContexts
        )

        val success = when (genResult) {
            is GeminiApiClient.GenerationResult.Failure -> {
                return@withContext CurateOutcome.Failure(
                    message = genResult.message,
                    isAuthError = genResult.isAuthError,
                    isRateLimited = genResult.isRateLimited
                )
            }
            is GeminiApiClient.GenerationResult.Success -> genResult
        }

        val seedIds = mood.seeds.map { cleanNumericId(it.id) }.filter { it.isNotBlank() }.toSet()
        val seedTitles = mood.seeds.map { normalizeKey(it.title) }.toSet()
        val prevShownNorm = previouslyShownTitles.map { normalizeKey(it) }.toSet()

        var resolved = resolveBatch(
            rawPicks = success.picks,
            mood = mood,
            seedIds = seedIds,
            seedTitles = seedTitles,
            previouslyShownNorm = prevShownNorm,
            tasteProfile = tasteProfile,
            excludeWatched = mood.excludeAlreadyWatched,
            dismissed = snapshot.dismissedTitleKeys,
            minScore = 22.0,
            enforceFilters = true
        )

        // If strict filter enforcement trimmed below 6 picks, top up from real viewer-backed TMDB seed neighbors first!
        if (resolved.size < 6 && seedContexts.isNotEmpty()) {
            val existingIds = resolved.map { cleanNumericId(it.mediaItem.id) }.toMutableSet()
            val primarySeedTitle = mood.seeds.firstOrNull()?.title.orEmpty()
            val neighborExtras = seedContexts
                .flatMap { it.tmdbSimilarItems }
                .filter { cand ->
                    val cid = cleanNumericId(cand.id)
                    val norm = normalizeKey(cand.title)
                    cid.isNotBlank() &&
                        cid !in existingIds &&
                        cid !in seedIds &&
                        norm !in seedTitles &&
                        norm !in snapshot.dismissedTitleKeys &&
                        norm !in prevShownNorm &&
                        (!mood.excludeAlreadyWatched || (cid !in tasteProfile.watchedTmdbIds && norm !in tasteProfile.watchedNormalizedTitles)) &&
                        matchesActiveFilters(cand, mood)
                }
                .distinctBy { cleanNumericId(it.id) }
                .take(6 - resolved.size)
                .mapIndexed { idx, item ->
                    existingIds.add(cleanNumericId(item.id))
                    CuratedPick(
                        uid = "${item.type.name}_${item.id}_tmdb_$idx",
                        mediaItem = item,
                        reason = if (primarySeedTitle.isNotBlank()) {
                            "Loved by viewers of $primarySeedTitle with matching tone and intensity."
                        } else {
                            "Strong audience match for tonight's mood."
                        },
                        accentHex = null
                    )
                }
            resolved = (resolved + neighborExtras).take(6)
        }

        // Gentle secondary fallback only if still fewer than 4 picks
        if (resolved.size < 4) {
            val relaxed = resolveBatch(
                rawPicks = success.picks,
                mood = mood,
                seedIds = seedIds,
                seedTitles = seedTitles,
                previouslyShownNorm = emptySet(),
                tasteProfile = tasteProfile,
                excludeWatched = false,
                dismissed = snapshot.dismissedTitleKeys,
                minScore = 12.0,
                enforceFilters = false
            )
            resolved = (resolved + relaxed)
                .distinctBy { "${it.mediaItem.type.name}_${it.mediaItem.id}" }
                .take(6)
        } else {
            resolved = resolved.take(6)
        }

        if (resolved.isEmpty()) {
            return@withContext CurateOutcome.Failure(
                message = "Couldn't match artwork for those titles right now. Try again in a moment."
            )
        }

        CurateOutcome.Success(
            usedModel = success.usedModel,
            picks = resolved
        )
    }

    private suspend fun enrichSeedsWithTmdb(seeds: List<SeedMediaItem>): List<SeedEnrichedContext> {
        if (seeds.isEmpty()) return emptyList()
        return coroutineScope {
            seeds.take(3).map { seed ->
                async {
                    val cleanId = cleanNumericId(seed.id)
                    val isTv = seed.type == MediaType.TV_SERIES || seed.type == MediaType.ANIME
                    val enriched = if (cleanId.isNotBlank()) {
                        try {
                            TmdbBridge.fetchEnrichedDetails(tmdbClient, cleanId, isTv, "tmdb")
                        } catch (_: Exception) {
                            null
                        }
                    } else {
                        null
                    }
                    if (enriched != null) {
                        val similar = enriched.recommendations
                            .filter { it.title.isNotBlank() && !it.posterUrl.isNullOrBlank() }
                            .take(16)
                        SeedEnrichedContext(
                            seed = seed,
                            genres = enriched.genres,
                            contentRating = enriched.contentRating,
                            synopsis = enriched.synopsis,
                            originalLanguage = enriched.originalLanguage,
                            tmdbSimilarTitles = similar.map { item ->
                                val yr = item.year?.let { " ($it)" } ?: ""
                                "${item.title}$yr"
                            },
                            tmdbSimilarItems = similar
                        )
                    } else {
                        SeedEnrichedContext(seed = seed)
                    }
                }
            }.awaitAll()
        }
    }

    private fun matchesActiveFilters(item: MediaItem, mood: RecommenderMoodState): Boolean {
        val formatOk = when (mood.format) {
            MediaFormatFilter.ALL -> true
            MediaFormatFilter.MOVIES -> item.type == MediaType.MOVIE
            MediaFormatFilter.SERIES -> item.type == MediaType.TV_SERIES || item.type == MediaType.ANIME
            MediaFormatFilter.ANIME -> item.type == MediaType.ANIME || item.type == MediaType.TV_SERIES || item.type == MediaType.MOVIE
        }
        if (!formatOk) return false

        val yr = item.year
        if (yr != null) {
            val eraOk = when (mood.era) {
                EraFilter.ANY -> true
                EraFilter.FRESH -> yr >= 2019
                EraFilter.MODERN -> yr in 2009..2020
                EraFilter.NOSTALGIC -> yr in 1989..2010
                EraFilter.CLASSIC -> yr <= 1991
            }
            if (!eraOk) return false
        }
        return true
    }

    private suspend fun resolveBatch(
        rawPicks: List<GeminiRawPick>,
        mood: RecommenderMoodState,
        seedIds: Set<String>,
        seedTitles: Set<String>,
        previouslyShownNorm: Set<String>,
        tasteProfile: UserTasteProfile,
        excludeWatched: Boolean,
        dismissed: Set<String>,
        minScore: Double,
        enforceFilters: Boolean
    ): List<CuratedPick> = coroutineScope {
        rawPicks.mapIndexed { index, raw ->
            async {
                resolveSinglePickFast(
                    raw = raw,
                    index = index,
                    mood = mood,
                    seedIds = seedIds,
                    seedTitles = seedTitles,
                    previouslyShownNorm = previouslyShownNorm,
                    tasteProfile = tasteProfile,
                    excludeWatched = excludeWatched,
                    dismissed = dismissed,
                    minScore = minScore,
                    enforceFilters = enforceFilters
                )
            }
        }.awaitAll().filterNotNull().distinctBy { "${it.mediaItem.type.name}_${it.mediaItem.id}" }
    }

    private suspend fun resolveSinglePickFast(
        raw: GeminiRawPick,
        index: Int,
        mood: RecommenderMoodState,
        seedIds: Set<String>,
        seedTitles: Set<String>,
        previouslyShownNorm: Set<String>,
        tasteProfile: UserTasteProfile,
        excludeWatched: Boolean,
        dismissed: Set<String>,
        minScore: Double = 22.0,
        enforceFilters: Boolean = true
    ): CuratedPick? {
        val rawTitle = raw.title.trim()
        if (rawTitle.isBlank()) return null
        val normRaw = normalizeKey(rawTitle)
        if (normRaw in seedTitles || normRaw in dismissed) return null
        if (enforceFilters && normRaw in previouslyShownNorm) return null
        if (excludeWatched && normRaw in tasteProfile.watchedNormalizedTitles) return null

        val wantsTv = raw.media_type.equals("tv", ignoreCase = true) ||
            raw.media_type.equals("series", ignoreCase = true) ||
            raw.media_type.equals("tv_series", ignoreCase = true)
        val wantsAnime = raw.media_type.equals("anime", ignoreCase = true)

        val searchResults = try {
            TmdbBridge.searchMulti(tmdbClient, rawTitle)
        } catch (_: Exception) {
            emptyList()
        }

        var matchedItem = selectBestTmdbMatch(
            candidates = searchResults,
            targetTitle = rawTitle,
            targetYear = raw.year,
            wantsTv = wantsTv,
            wantsAnime = wantsAnime,
            minScore = minScore
        )

        if (matchedItem == null) {
            val foundId = try {
                TmdbBridge.searchTmdbId(tmdbClient, rawTitle, raw.year, wantsTv)
                    ?: if (!wantsTv && wantsAnime) TmdbBridge.searchTmdbId(tmdbClient, rawTitle, raw.year, true) else null
            } catch (_: Exception) {
                null
            }
            if (foundId != null) {
                val enriched = try {
                    TmdbBridge.fetchEnrichedDetails(tmdbClient, foundId, wantsTv, "tmdb")
                } catch (_: Exception) {
                    null
                }
                if (enriched != null) {
                    matchedItem = MediaItem(
                        id = foundId,
                        title = enriched.title.ifBlank { rawTitle },
                        url = "tmdb://$foundId",
                        posterUrl = enriched.posterUrl,
                        backdropUrl = enriched.backdropUrl ?: enriched.posterUrl,
                        type = when {
                            wantsAnime -> MediaType.ANIME
                            wantsTv -> MediaType.TV_SERIES
                            else -> MediaType.MOVIE
                        },
                        year = enriched.year ?: raw.year,
                        rating = enriched.rating,
                        quality = "1080p",
                        provider = "tmdb"
                    )
                }
            }
        } else if (wantsAnime) {
            matchedItem = matchedItem.copy(type = MediaType.ANIME)
        }

        val finalItem = matchedItem ?: return null
        val cleanId = cleanNumericId(finalItem.id)
        if (cleanId in seedIds) return null
        if (excludeWatched && cleanId in tasteProfile.watchedTmdbIds) return null
        if (enforceFilters && !matchesActiveFilters(finalItem, mood)) return null

        val cleanReason = raw.reason.trim()
            .ifBlank { raw.why_for_you.trim() }
            .ifBlank { "A natural fit for tonight's mood." }

        return CuratedPick(
            uid = "${finalItem.type.name}_${finalItem.id}_$index",
            mediaItem = finalItem,
            reason = cleanReason,
            accentHex = raw.color_hint?.trim()?.takeIf { it.startsWith("#") && (it.length == 7 || it.length == 9) }
        )
    }

    private fun selectBestTmdbMatch(
        candidates: List<MediaItem>,
        targetTitle: String,
        targetYear: Int?,
        wantsTv: Boolean,
        wantsAnime: Boolean,
        minScore: Double = 20.0
    ): MediaItem? {
        if (candidates.isEmpty()) return null
        val normTarget = normalizeKey(targetTitle)
        var best: MediaItem? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (cand in candidates) {
            var score = 0.0
            val normCand = normalizeKey(cand.title)
            score += when {
                normCand == normTarget -> 50.0
                normCand.startsWith(normTarget) || normTarget.startsWith(normCand) -> 30.0
                normCand.contains(normTarget) || normTarget.contains(normCand) -> 18.0
                else -> 0.0
            }
            if (targetYear != null && cand.year != null) {
                val diff = abs(targetYear - cand.year!!)
                score += when {
                    diff == 0 -> 30.0
                    diff == 1 -> 18.0
                    diff == 2 -> 6.0
                    else -> -12.0
                }
            }
            val candIsTv = cand.type == MediaType.TV_SERIES || cand.type == MediaType.ANIME
            if (!wantsAnime) {
                score += if (candIsTv == wantsTv) 15.0 else -12.0
            }
            if (!cand.posterUrl.isNullOrBlank()) score += 8.0
            if (!cand.backdropUrl.isNullOrBlank()) score += 4.0
            val numericRating = cand.rating?.toDoubleOrNull() ?: 0.0
            if (numericRating >= 5.0) score += 6.0 else if (numericRating <= 0.1) score -= 6.0

            if (score > bestScore) {
                bestScore = score
                best = cand
            }
        }
        return best?.takeIf { bestScore >= minScore }
    }

    private fun normalizeKey(raw: String): String = raw
        .lowercase(Locale.US)
        .replace(Regex("""[^a-z0-9\s]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    private fun cleanNumericId(id: String): String = id
        .trim()
        .removePrefix("tmdb:")
        .removePrefix("tmdb/")
        .substringBefore(':')
        .substringBefore('/')
}
