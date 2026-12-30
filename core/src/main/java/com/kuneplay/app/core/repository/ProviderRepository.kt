package com.kuneplay.app.core.repository

import com.kuneplay.app.core.addons.*
import com.kuneplay.app.core.matcher.MatchScorer
import com.kuneplay.app.core.model.*
import com.kuneplay.app.core.network.DohDns
import com.kuneplay.app.core.provider.ProviderCallResult
import com.kuneplay.app.core.provider.ProviderCategory
import com.kuneplay.app.core.provider.ProviderManager
import com.kuneplay.app.core.provider.valueOrNull
import com.kuneplay.app.core.registry.PluginRegistry
import com.kuneplay.app.core.util.TmdbBridge
import com.kuneplay.app.core.util.TmdbMediaExtrasClient
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

private const val GLOBAL_TMDB_SEARCH_TIMEOUT_MS = 4_800L
private const val GLOBAL_PLUGIN_SEARCH_TIMEOUT_MS = 3_500L
private const val GLOBAL_ADDON_SEARCH_TIMEOUT_MS = 4_000L
private const val GLOBAL_SECONDARY_SEARCH_CAP_MS = 4_500L
private const val SCOPED_PLUGIN_SEARCH_TIMEOUT_MS = 15_000L
private const val PROVIDER_DETAILS_TIMEOUT_MS = 15_000L
private const val PROVIDER_CAST_TIMEOUT_MS = 10_000L
private const val PROVIDER_DIRECT_STREAM_TIMEOUT_MS = 25_000L
private const val PROVIDER_LOGO_TIMEOUT_MS = 8_000L
private const val SEARCH_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
private const val MAX_SEARCH_CACHE_ENTRIES = 160
private val NORMALIZE_TITLE_PUNCT_REGEX = Regex("""[:'\u2019\-.,!?/]+""")
private val MULTI_SPACE_REGEX = Regex("""\s+""")

data class GlobalSearchSnapshot(
    val items: List<MediaItem>,
    val isRefining: Boolean,
    val usedDeepCatalog: Boolean = false,
    val correctedQuery: String? = null
)

internal fun normalizeSearchTitle(title: String): String = title
    .lowercase(java.util.Locale.US)
    .replace(NORMALIZE_TITLE_PUNCT_REGEX, " ")
    .replace(MULTI_SPACE_REGEX, " ")
    .trim()

internal fun deduplicateSearchResults(items: List<MediaItem>): List<MediaItem> {
    val result = ArrayList<MediaItem>(items.size)
    val idToIndex = HashMap<String, Int>(items.size * 2)
    val titleYearToIndex = HashMap<String, Int>(items.size * 2)

    for (item in items) {
        val normalizedId = item.id
            .lowercase(java.util.Locale.US)
            .trim()
            .removePrefix("tmdb:")
            .removePrefix("tmdb/")
        val idKey = "${item.type.name}|$normalizedId"
        val existingByIdIdx = idToIndex[idKey]
        if (existingByIdIdx != null) {
            result[existingByIdIdx] = mergeSearchDuplicateFields(result[existingByIdIdx], item)
            continue
        }

        val year = item.year
        val normTitle = normalizeSearchTitle(item.title)
        val titleYearKey = if (year != null && year > 1900 && normTitle.isNotEmpty()) {
            "${item.type.name}|$normTitle|$year"
        } else null
        val existingByTitleIdx = if (titleYearKey != null) titleYearToIndex[titleYearKey] else null
        if (existingByTitleIdx != null) {
            result[existingByTitleIdx] = mergeSearchDuplicateFields(result[existingByTitleIdx], item)
            continue
        }

        val nextIdx = result.size
        result.add(item)
        idToIndex[idKey] = nextIdx
        if (titleYearKey != null) {
            titleYearToIndex[titleYearKey] = nextIdx
        }
    }
    return result
}

private fun mergeSearchDuplicateFields(canonical: MediaItem, duplicate: MediaItem): MediaItem {
    val needsLogo = canonical.logoUrl.isNullOrBlank() && !duplicate.logoUrl.isNullOrBlank()
    val needsBackdrop = canonical.backdropUrl.isNullOrBlank() && !duplicate.backdropUrl.isNullOrBlank()
    val needsPoster = canonical.posterUrl.isNullOrBlank() && !duplicate.posterUrl.isNullOrBlank()
    val needsRating = canonical.rating.isNullOrBlank() && !duplicate.rating.isNullOrBlank()
    val needsContentRating = canonical.contentRating.isNullOrBlank() && !duplicate.contentRating.isNullOrBlank()
    val needsGenres = canonical.genres.isEmpty() && duplicate.genres.isNotEmpty()
    if (!needsLogo && !needsBackdrop && !needsPoster && !needsRating && !needsContentRating && !needsGenres) {
        return canonical
    }
    return canonical.withEnrichment(
        logoUrl = canonical.logoUrl ?: duplicate.logoUrl,
        backdropUrl = canonical.backdropUrl ?: duplicate.backdropUrl,
        posterUrl = canonical.posterUrl ?: duplicate.posterUrl,
        rating = canonical.rating ?: duplicate.rating,
        contentRating = canonical.contentRating ?: duplicate.contentRating,
        genres = if (canonical.genres.isNotEmpty()) canonical.genres else duplicate.genres
    )
}

/**
 * High-level unified data broker connecting ViewModels and UI layers to active or global streaming providers.
 */
open class ProviderRepository(
    val registry: PluginRegistry = PluginRegistry.Default,
    val providerManager: ProviderManager = ProviderManager(registry)
) {
    private data class CachedSearchEntry(
        val timestampMs: Long,
        val items: List<MediaItem>,
        val usedDeepCatalog: Boolean,
        val correctedQuery: String? = null
    )

    private val searchGate = Semaphore(permits = 6)
    private val searchCacheLock = Any()
    private val searchCache = ConcurrentHashMap<String, CachedSearchEntry>()
    private val inFlightSearches = ConcurrentHashMap<String, CompletableDeferred<CachedSearchEntry?>>()
    internal var metadataClientFactory: () -> OkHttpClient = { DohDns.metadataClient }
    internal var addonHttpGet: suspend (String) -> AddonHttpResult = { url ->
        executeMediatorHttpGet(metadataClientFactory(), url)
    }
    internal var suggestionHttpGet: suspend (String) -> AddonHttpResult = { url ->
        executeMediatorHttpGet(metadataClientFactory(), url)
    }

    internal fun clearSearchAndMetaCachesForTesting() {
        searchCache.clear()
        inFlightSearches.clear()
        CatalogMetadataMediator.resetStateForTesting()
    }
    val activePlugin: StateFlow<UniversalPlugin> get() = registry.activePlugin
    val plugins: StateFlow<List<UniversalPlugin>> get() = registry.plugins

    /**
     * Fetches the home catalog rows. Fetches canonical TMDB core rows first (Trending, Popular),
     * then dynamically fetches and appends enabled Stremio addon catalog rails.
     */
    suspend fun getHomeCatalog(): List<CatalogRow> = withContext(Dispatchers.IO) {
        coroutineScope {
            val tmdbDeferred = async {
                try {
                    TmdbBridge.fetchHomeCatalogForRegions(metadataClientFactory())
                } catch (_: Exception) {
                    emptyList<CatalogRow>()
                }
            }
            val stremioDeferred = async {
                if (TmdbBridge.activeRegionPresets == listOf(com.kuneplay.app.core.model.ContentRegionPreset.GLOBAL)) {
                    withTimeoutOrNull(5_000L) {
                        fetchStremioCatalogRails(offset = 0, limit = 6, perCatalogTimeoutMs = 4_500L)
                    } ?: emptyList()
                } else {
                    emptyList()
                }
            }
            val tmdbRows = tmdbDeferred.await()
            val stremioRows = stremioDeferred.await()
            val fallbackRows = if (tmdbRows.isEmpty() && stremioRows.isEmpty()) {
                withTimeoutOrNull(5_000L) {
                    fetchStremioCatalogRails(offset = 0, limit = 6, perCatalogTimeoutMs = 4_500L)
                } ?: emptyList()
            } else {
                emptyList()
            }
            val combined = tmdbRows + stremioRows + fallbackRows
            CatalogMetadataMediator.registerCatalogItems(combined)
            combined
        }
    }

    /**
     * Fetches dedicated Anime catalog rows from TMDB Discover plus any enabled Stremio anime catalogs.
     */
    open suspend fun getAnimeCatalog(): List<CatalogRow> = withContext(Dispatchers.IO) {
        coroutineScope {
            val tmdbDeferred = async {
                try {
                    TmdbBridge.fetchAnimeCatalog(metadataClientFactory())
                } catch (_: Exception) {
                    emptyList<CatalogRow>()
                }
            }
            val stremioAnimeDeferred = async {
                withTimeoutOrNull(5_000L) {
                    val addonRepo = com.kuneplay.app.core.addons.AddonRepository.getInstanceOrNull()
                        ?: return@withTimeoutOrNull emptyList()
                    val readyAddons = addonRepo.uiState.value.addons.filter { it.enabled && it.manifest != null }
                    if (readyAddons.isEmpty()) return@withTimeoutOrNull emptyList()
                    val animeDefs = com.kuneplay.app.core.addons.buildHomeCatalogDefinitions(readyAddons)
                        .filter { def ->
                            def.type.equals("anime", ignoreCase = true) ||
                                def.defaultTitle.contains("anime", ignoreCase = true) ||
                                def.catalogName.contains("anime", ignoreCase = true)
                        }
                        .take(4)
                    animeDefs.map { def ->
                        async(Dispatchers.IO) {
                            try {
                                withTimeoutOrNull(4_500L) {
                                    val resp = com.kuneplay.app.core.js.network.httpRequestRaw(
                                        "GET", def.buildCatalogUrl(), emptyMap(), "", followRedirects = true
                                    )
                                    if (resp.status in 200..299 && resp.body.isNotBlank()) {
                                        val parsed = com.kuneplay.app.core.addons.HomeCatalogParser.parseCatalog(
                                            payload = resp.body, addonName = def.addonName, maxItems = 20
                                        )
                                        if (parsed.isNotEmpty()) {
                                            CatalogRow(
                                                title = def.defaultTitle,
                                                items = parsed,
                                                subtitle = def.addonName,
                                                eyebrow = "ANIME"
                                            )
                                        } else null
                                    } else null
                                }
                            } catch (_: Exception) { null }
                        }
                    }.awaitAll().filterNotNull()
                } ?: emptyList()
            }
            val tmdbRows = tmdbDeferred.await()
            val stremioRows = stremioAnimeDeferred.await()
            val combined = (tmdbRows + stremioRows).distinctBy { it.title.trim().lowercase() }
            CatalogMetadataMediator.registerCatalogItems(combined)
            combined
        }
    }

    /**
     * Fetches cached / static trending items without invoking Stremio catalog rail fan-outs.
     */
    open suspend fun getCachedTrendingItems(limit: Int = 20): List<MediaItem> = withContext(Dispatchers.IO) {
        val rows = try {
            TmdbBridge.fetchHomeCatalogForRegions(metadataClientFactory())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
        CatalogMetadataMediator.registerCatalogItems(rows)
        rows.firstOrNull { it.items.isNotEmpty() }?.items?.take(limit).orEmpty()
    }

    /**
     * Progressively loads batches of extra catalog rails for smooth infinite-scrolling.
     * Supports both progressive TMDB genres and Stremio catalog pagination.
     */
    suspend fun getProgressiveHomeRails(offset: Int, limit: Int = 4): List<CatalogRow> = withContext(Dispatchers.IO) {
        if (TmdbBridge.activeRegionPresets != listOf(com.kuneplay.app.core.model.ContentRegionPreset.GLOBAL)) {
            return@withContext emptyList()
        }
        val tmdbRails = try {
            TmdbBridge.fetchProgressiveRails(metadataClientFactory(), offset, limit)
        } catch (_: Exception) {
            emptyList<CatalogRow>()
        }

        val rails = if (tmdbRails.isNotEmpty()) {
            tmdbRails
        } else {
            // Load subsequent Stremio catalog rails if TMDB rails have been exhausted
            val stremioOffset = 6 + (offset - 38).coerceAtLeast(0)
            fetchStremioCatalogRails(offset = stremioOffset, limit = limit)
        }
        CatalogMetadataMediator.registerCatalogItems(rails)
        rails
    }

    private suspend fun fetchStremioCatalogRails(
        offset: Int,
        limit: Int,
        perCatalogTimeoutMs: Long = 10_000L
    ): List<CatalogRow> = withContext(Dispatchers.IO) {
        val addonRepo = com.kuneplay.app.core.addons.AddonRepository.getInstanceOrNull() ?: return@withContext emptyList()
        val enabledAddons = addonRepo.uiState.value.addons.filter { it.enabled }
        if (enabledAddons.isEmpty()) return@withContext emptyList()

        val readyAddons = enabledAddons.map { addon ->
            if (addon.manifest == null) {
                try {
                    addonRepo.refreshAddon(addon.manifestUrl)
                    addonRepo.uiState.value.addons.firstOrNull { it.manifestUrl == addon.manifestUrl } ?: addon
                } catch (_: Exception) {
                    addon
                }
            } else {
                addon
            }
        }.filter { it.manifest != null }

        if (readyAddons.isEmpty()) return@withContext emptyList()

        val allDefs = com.kuneplay.app.core.addons.buildHomeCatalogDefinitions(readyAddons)
        val targetDefs = allDefs.drop(offset).take(limit)
        if (targetDefs.isEmpty()) return@withContext emptyList()

        coroutineScope {
            val deferred = targetDefs.map { def ->
                async(Dispatchers.IO) {
                    try {
                        withTimeoutOrNull(perCatalogTimeoutMs) {
                            val url = def.buildCatalogUrl()
                            val response = com.kuneplay.app.core.js.network.httpRequestRaw("GET", url, emptyMap(), "", followRedirects = true)
                            if (response.status in 200..299 && response.body.isNotBlank()) {
                                val parsed = com.kuneplay.app.core.addons.HomeCatalogParser.parseCatalog(
                                    payload = response.body,
                                    addonName = def.addonName,
                                    maxItems = 20
                                )
                                if (parsed.isNotEmpty()) {
                                    CatalogRow(
                                        title = def.defaultTitle,
                                        items = parsed,
                                        subtitle = def.addonName,
                                        eyebrow = def.type.uppercase()
                                    )
                                } else null
                            } else null
                        }
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            deferred.awaitAll().filterNotNull()
        }
    }

    /**
     * Executes a search for [query] using local catalog cache + primary catalog addon + non-duplicate
     * plugins/addons first, falling back sequentially to Cloudflare only if the primary addon fails
     * or returns empty.
     */
    suspend fun search(query: String, isGlobal: Boolean = false): List<MediaItem> = withContext(Dispatchers.IO) {
        if (!isGlobal) {
            val currentPlugin = providerManager.resolveProvider(category = ProviderCategory.ALL)
                ?: registry.activePlugin.value
            val result = providerManager.runIsolated(
                provider = currentPlugin,
                operation = "search",
                timeoutMs = SCOPED_PLUGIN_SEARCH_TIMEOUT_MS
            ) { currentPlugin.search(query) }
            return@withContext result.valueOrNull().orEmpty().map { item ->
                if (item.provider == null) item.copy(provider = currentPlugin.name) else item
            }
        }

        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()

        val (stdKey, deepKey) = searchCacheKeys(clean)
        (getFreshSearchCache(deepKey) ?: getFreshSearchCache(stdKey))?.let { return@withContext it.items }

        val localHits = TmdbBridge.searchLocalCachedCatalogs(clean, limit = 24)
        val enabledAddons = getEnabledAddonsSnapshot()
        coroutineScope {
            val startedMs = System.currentTimeMillis()
            val primaryDeferred = async {
                CatalogMetadataMediator.searchPrimaryAddon(clean, enabledAddons, addonHttpGet)
            }
            val secondaryDeferred = launchSecondaryGlobalSearches(clean, skipNuvioCatalog = true)

            val primaryResult = primaryDeferred.await()
            val elapsedMs = System.currentTimeMillis() - startedMs
            val remainingCapMs = (GLOBAL_SECONDARY_SEARCH_CAP_MS - elapsedMs).coerceAtLeast(150L)
            val secondaryItems = withTimeoutOrNull(remainingCapMs) {
                secondaryDeferred.await()
            } ?: emptyList()

            val primaryMerged = deduplicateSearchResults(localHits + primaryResult.items + secondaryItems)
            val needsCloudflareFailover = !primaryResult.succeeded && !TmdbBridge.isQuotaLimited()

            if (!needsCloudflareFailover) {
                val (finalItems, resolvedCorrection) = enrichTypoSearchZeroCloudflare(
                    cleanQuery = clean,
                    localHits = localHits,
                    primaryResult = primaryResult,
                    secondaryItems = secondaryItems,
                    enabledAddons = enabledAddons
                )
                putSearchCache(
                    stdKey,
                    CachedSearchEntry(
                        timestampMs = System.currentTimeMillis(),
                        items = finalItems,
                        usedDeepCatalog = false,
                        correctedQuery = resolvedCorrection
                    )
                )
                finalItems
            } else {
                val tmdbItems = launchTmdbGlobalSearch(clean).await()
                val finalItems = deduplicateSearchResults(tmdbItems + primaryMerged)
                putSearchCache(
                    deepKey,
                    CachedSearchEntry(System.currentTimeMillis(), finalItems, usedDeepCatalog = true)
                )
                finalItems
            }
        }
    }

    /**
     * Progressive global search flow: paints cached local hits at 0ms, then queries primary addon +
     * secondary plugins/addons concurrently, failing over sequentially to Cloudflare only if needed.
     */
    open fun searchGlobalProgressive(query: String): Flow<GlobalSearchSnapshot> = channelFlow {
        val clean = query.trim()
        if (clean.isBlank()) {
            send(GlobalSearchSnapshot(emptyList(), isRefining = false, usedDeepCatalog = false))
            return@channelFlow
        }

        val (stdKey, deepKey) = searchCacheKeys(clean)
        (getFreshSearchCache(deepKey) ?: getFreshSearchCache(stdKey))?.let { cached ->
            send(
                GlobalSearchSnapshot(
                    items = cached.items,
                    isRefining = false,
                    usedDeepCatalog = cached.usedDeepCatalog,
                    correctedQuery = cached.correctedQuery
                )
            )
            return@channelFlow
        }

        val localHits = TmdbBridge.searchLocalCachedCatalogs(clean, limit = 24)
        if (localHits.isNotEmpty()) {
            send(
                GlobalSearchSnapshot(
                    items = deduplicateSearchResults(localHits),
                    isRefining = true,
                    usedDeepCatalog = false
                )
            )
        }

        val existingInFlight = inFlightSearches[stdKey]
        if (existingInFlight != null) {
            val shared = try {
                existingInFlight.await()
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                null
            }
            if (shared != null) {
                send(
                    GlobalSearchSnapshot(
                        items = shared.items,
                        isRefining = false,
                        usedDeepCatalog = shared.usedDeepCatalog,
                        correctedQuery = shared.correctedQuery
                    )
                )
                return@channelFlow
            }
        }

        val newDeferred = CompletableDeferred<CachedSearchEntry?>()
        val prevDeferred = inFlightSearches.putIfAbsent(stdKey, newDeferred)
        if (prevDeferred != null) {
            val shared = try {
                prevDeferred.await()
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                null
            }
            if (shared != null) {
                send(
                    GlobalSearchSnapshot(
                        items = shared.items,
                        isRefining = false,
                        usedDeepCatalog = shared.usedDeepCatalog,
                        correctedQuery = shared.correctedQuery
                    )
                )
                return@channelFlow
            }
        }

        try {
            val enabledAddons = getEnabledAddonsSnapshot()
            val entry = coroutineScope {
                val startedMs = System.currentTimeMillis()
                val primaryDeferred = async {
                    CatalogMetadataMediator.searchPrimaryAddon(clean, enabledAddons, addonHttpGet)
                }
                val secondaryDeferred = launchSecondaryGlobalSearches(clean, skipNuvioCatalog = true)

                val primaryResult = primaryDeferred.await()
                val elapsedMs = System.currentTimeMillis() - startedMs
                val remainingCapMs = (GLOBAL_SECONDARY_SEARCH_CAP_MS - elapsedMs).coerceAtLeast(150L)
                val secondaryItems = withTimeoutOrNull(remainingCapMs) {
                    secondaryDeferred.await()
                } ?: emptyList()

                val primaryMerged = deduplicateSearchResults(localHits + primaryResult.items + secondaryItems)
                val needsCloudflareFailover = !primaryResult.succeeded && !TmdbBridge.isQuotaLimited()

                if (!needsCloudflareFailover) {
                    val hasStrongPrimaryMatch = primaryResult.items.any {
                        com.kuneplay.app.core.util.FuzzySearchMatcher.matchTier(it.title, clean) >= 2
                    }
                    val needsTypoResolution = primaryResult.succeeded &&
                        clean.length >= 3 &&
                        (primaryResult.items.isEmpty() || !hasStrongPrimaryMatch)

                    if (!needsTypoResolution) {
                        val stdEntry = CachedSearchEntry(
                            timestampMs = System.currentTimeMillis(),
                            items = primaryMerged,
                            usedDeepCatalog = false,
                            correctedQuery = null
                        )
                        putSearchCache(stdKey, stdEntry)
                        send(
                            GlobalSearchSnapshot(
                                items = primaryMerged,
                                isRefining = false,
                                usedDeepCatalog = false,
                                correctedQuery = null
                            )
                        )
                        stdEntry
                    } else {
                        if (primaryMerged.isNotEmpty()) {
                            send(
                                GlobalSearchSnapshot(
                                    items = primaryMerged,
                                    isRefining = true,
                                    usedDeepCatalog = false,
                                    correctedQuery = null
                                )
                            )
                        }
                        val (correctedItems, resolvedCorrection) = enrichTypoSearchZeroCloudflare(
                            cleanQuery = clean,
                            localHits = localHits,
                            primaryResult = primaryResult,
                            secondaryItems = secondaryItems,
                            enabledAddons = enabledAddons,
                            onIntermediate = { previewItems, hintQuery ->
                                send(
                                    GlobalSearchSnapshot(
                                        items = previewItems,
                                        isRefining = true,
                                        usedDeepCatalog = false,
                                        correctedQuery = hintQuery
                                    )
                                )
                            }
                        )
                        val stdEntry = CachedSearchEntry(
                            timestampMs = System.currentTimeMillis(),
                            items = correctedItems,
                            usedDeepCatalog = false,
                            correctedQuery = resolvedCorrection
                        )
                        putSearchCache(stdKey, stdEntry)
                        send(
                            GlobalSearchSnapshot(
                                items = correctedItems,
                                isRefining = false,
                                usedDeepCatalog = false,
                                correctedQuery = resolvedCorrection
                            )
                        )
                        stdEntry
                    }
                } else {
                    if (primaryMerged.isNotEmpty()) {
                        send(
                            GlobalSearchSnapshot(
                                items = primaryMerged,
                                isRefining = true,
                                usedDeepCatalog = false
                            )
                        )
                    }
                    var tmdbItems = launchTmdbGlobalSearch(clean).await()
                    var fallbackCorrection: String? = null
                    var imdbFallbackItems: List<MediaItem> = emptyList()
                    if (tmdbItems.isEmpty() && clean.length >= 3) {
                        val imdbSuggest = ImdbSuggestionClient.suggest(clean, suggestionHttpGet)
                        imdbFallbackItems = imdbSuggest.items
                        fallbackCorrection = imdbSuggest.suggestedQuery
                        if (!fallbackCorrection.isNullOrBlank() && !TmdbBridge.isQuotaLimited()) {
                            tmdbItems = launchTmdbGlobalSearch(fallbackCorrection).await()
                        }
                    }
                    val finalItems = deduplicateSearchResults(tmdbItems + imdbFallbackItems + primaryMerged)
                    val deepEntry = CachedSearchEntry(
                        timestampMs = System.currentTimeMillis(),
                        items = finalItems,
                        usedDeepCatalog = true,
                        correctedQuery = fallbackCorrection
                    )
                    putSearchCache(deepKey, deepEntry)
                    send(
                        GlobalSearchSnapshot(
                            items = finalItems,
                            isRefining = false,
                            usedDeepCatalog = true,
                            correctedQuery = fallbackCorrection
                        )
                    )
                    deepEntry
                }
            }
            newDeferred.complete(entry)
        } catch (t: Throwable) {
            newDeferred.complete(null)
            throw t
        } finally {
            inFlightSearches.remove(stdKey, newDeferred)
        }
    }

    /**
     * Explicit opt-in deeper catalog search querying Cloudflare TMDB and merging with primary hits.
     */
    open fun searchGlobalDeep(query: String): Flow<GlobalSearchSnapshot> = channelFlow {
        val clean = query.trim()
        if (clean.isBlank()) {
            send(GlobalSearchSnapshot(emptyList(), isRefining = false, usedDeepCatalog = true))
            return@channelFlow
        }
        val (stdKey, deepKey) = searchCacheKeys(clean)
        getFreshSearchCache(deepKey)?.let { cached ->
            send(GlobalSearchSnapshot(cached.items, isRefining = false, usedDeepCatalog = true))
            return@channelFlow
        }

        val existingBase = getFreshSearchCache(stdKey)?.items
            ?: deduplicateSearchResults(TmdbBridge.searchLocalCachedCatalogs(clean, limit = 24))
        if (existingBase.isNotEmpty()) {
            send(GlobalSearchSnapshot(existingBase, isRefining = true, usedDeepCatalog = false))
        }

        val tmdbItems = if (!TmdbBridge.isQuotaLimited()) {
            launchTmdbGlobalSearch(clean).await()
        } else emptyList()

        val finalItems = deduplicateSearchResults(tmdbItems + existingBase)
        putSearchCache(
            deepKey,
            CachedSearchEntry(System.currentTimeMillis(), finalItems, usedDeepCatalog = true)
        )
        send(GlobalSearchSnapshot(finalItems, isRefining = false, usedDeepCatalog = true))
    }

    /**
     * Queries only the cached search entries and primary catalog addon without invoking Cloudflare.
     */
    open suspend fun searchPrimaryAddonOnly(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        val (stdKey, deepKey) = searchCacheKeys(clean)
        (getFreshSearchCache(deepKey) ?: getFreshSearchCache(stdKey))?.let { return@withContext it.items }

        val result = CatalogMetadataMediator.searchPrimaryAddon(clean, getEnabledAddonsSnapshot(), addonHttpGet)
        if (result.succeeded && result.items.isNotEmpty()) {
            val deduped = deduplicateSearchResults(result.items)
            putSearchCache(
                stdKey,
                CachedSearchEntry(System.currentTimeMillis(), deduped, usedDeepCatalog = false)
            )
            deduped
        } else {
            emptyList()
        }
    }

    /**
     * Resolves misspelled or space-collapsed queries ("breakingbad", "braking bad", "avngers")
     * with ZERO Cloudflare Worker calls by consulting IMDb's public suggestion CDN and re-querying
     * the primary Nuvio catalog with the canonical corrected title.
     */
    private suspend fun enrichTypoSearchZeroCloudflare(
        cleanQuery: String,
        localHits: List<MediaItem>,
        primaryResult: PrimaryAddonSearchResult,
        secondaryItems: List<MediaItem>,
        enabledAddons: List<ManagedAddon>,
        onIntermediate: (suspend (List<MediaItem>, String?) -> Unit)? = null
    ): Pair<List<MediaItem>, String?> {
        val baseMerged = deduplicateSearchResults(localHits + primaryResult.items + secondaryItems)
        val hasStrongPrimaryMatch = primaryResult.items.any {
            com.kuneplay.app.core.util.FuzzySearchMatcher.matchTier(it.title, cleanQuery) >= 2
        }
        if (!primaryResult.succeeded || cleanQuery.length < 3 || (primaryResult.items.isNotEmpty() && hasStrongPrimaryMatch)) {
            return baseMerged to null
        }

        val imdbSuggestion = ImdbSuggestionClient.suggest(cleanQuery, suggestionHttpGet)
        if (imdbSuggestion.items.isEmpty() && imdbSuggestion.suggestedQuery.isNullOrBlank()) {
            return baseMerged to null
        }

        val suggested = imdbSuggestion.suggestedQuery
        if (imdbSuggestion.items.isNotEmpty() && onIntermediate != null && !suggested.isNullOrBlank()) {
            val preview = deduplicateSearchResults(localHits + imdbSuggestion.items + primaryResult.items + secondaryItems)
            onIntermediate(preview, suggested)
        }

        val correctedNuvioItems = if (!suggested.isNullOrBlank() && !CatalogMetadataMediator.isPrimaryCircuitOpen()) {
            CatalogMetadataMediator.searchPrimaryAddon(suggested, enabledAddons, addonHttpGet).items
        } else {
            emptyList()
        }

        val merged = deduplicateSearchResults(
            localHits + correctedNuvioItems + imdbSuggestion.items + primaryResult.items + secondaryItems
        )
        val effectiveCorrection = suggested?.takeIf { merged.isNotEmpty() }
        return merged to effectiveCorrection
    }

    private fun searchCacheKeys(cleanQuery: String): Pair<String, String> {
        val norm = normalizeSearchTitle(cleanQuery)
        val localeSegment = "${CatalogMetadataMediator.activeLanguageTag}:${CatalogMetadataMediator.activeRegionCode}"
        return "std:$localeSegment:$norm" to "deep:$localeSegment:$norm"
    }

    private fun getFreshSearchCache(key: String): CachedSearchEntry? {
        val entry = searchCache[key] ?: return null
        if (System.currentTimeMillis() - entry.timestampMs > SEARCH_CACHE_TTL_MS) {
            searchCache.remove(key, entry)
            return null
        }
        return entry
    }

    private fun putSearchCache(key: String, entry: CachedSearchEntry) {
        synchronized(searchCacheLock) {
            val now = System.currentTimeMillis()
            if (searchCache.size >= MAX_SEARCH_CACHE_ENTRIES) {
                val iter = searchCache.entries.iterator()
                var oldestKey: String? = null
                var oldestTs = Long.MAX_VALUE
                while (iter.hasNext()) {
                    val curr = iter.next()
                    if (now - curr.value.timestampMs > SEARCH_CACHE_TTL_MS) {
                        iter.remove()
                    } else if (curr.value.timestampMs < oldestTs) {
                        oldestTs = curr.value.timestampMs
                        oldestKey = curr.key
                    }
                }
                if (searchCache.size >= MAX_SEARCH_CACHE_ENTRIES && oldestKey != null) {
                    searchCache.remove(oldestKey)
                }
            }
            searchCache[key] = entry
        }
    }

    private fun getEnabledAddonsSnapshot(): List<ManagedAddon> =
        com.kuneplay.app.core.addons.AddonRepository.getInstanceOrNull()
            ?.uiState?.value?.addons
            ?.filter { it.enabled && it.manifest != null }
            .orEmpty()

    private suspend fun executeMediatorHttpGet(client: OkHttpClient, url: String): AddonHttpResult =
        suspendCancellableCoroutine { cont ->
            val request = try {
                Request.Builder()
                    .url(url)
                    .header("User-Agent", TmdbBridge.DEFAULT_USER_AGENT)
                    .build()
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(AddonHttpResult(0, ""))
                return@suspendCancellableCoroutine
            }
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resume(AddonHttpResult(0, ""))
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val bodyStr = try {
                            resp.body?.string().orEmpty()
                        } catch (_: Exception) {
                            ""
                        }
                        if (cont.isActive) {
                            cont.resume(AddonHttpResult(resp.code, bodyStr))
                        }
                    }
                }
            })
        }

    private fun CoroutineScope.launchTmdbGlobalSearch(query: String): Deferred<List<MediaItem>> =
        async(Dispatchers.IO) {
            try {
                withTimeoutOrNull(GLOBAL_TMDB_SEARCH_TIMEOUT_MS) {
                    TmdbBridge.searchMulti(metadataClientFactory(), query)
                } ?: emptyList()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                emptyList()
            }
        }

    private fun CoroutineScope.launchSecondaryGlobalSearches(
        query: String,
        skipNuvioCatalog: Boolean = true
    ): Deferred<List<MediaItem>> =
        async(Dispatchers.IO) {
            val registered = providerManager.enabledProviders()
            val pluginDeferreds = registered.map { plugin ->
                async(Dispatchers.IO) {
                    searchGate.withPermit {
                        providerManager.runIsolated(
                            provider = plugin,
                            operation = "search",
                            timeoutMs = GLOBAL_PLUGIN_SEARCH_TIMEOUT_MS
                        ) { plugin.search(query) }.valueOrNull().orEmpty().map { item ->
                            if (item.provider == null) item.copy(provider = plugin.name) else item
                        }
                    }
                }
            }

            val allSearchDefs = com.kuneplay.app.core.addons.AddonRepository.getInstanceOrNull()?.let { repo ->
                com.kuneplay.app.core.addons.buildSearchCatalogDefinitions(repo.uiState.value.addons)
            } ?: emptyList()
            val searchDefs = if (skipNuvioCatalog) {
                allSearchDefs.filterNot { it.manifestUrl.contains("catalog.nuvio.tv", ignoreCase = true) }
            } else {
                allSearchDefs
            }

            val stremioDeferreds = searchDefs.map { def ->
                async(Dispatchers.IO) {
                    try {
                        withTimeoutOrNull(GLOBAL_ADDON_SEARCH_TIMEOUT_MS) {
                            val url = def.buildCatalogUrl(search = query)
                            val response = com.kuneplay.app.core.js.network.httpRequestRaw("GET", url, emptyMap(), "", followRedirects = true)
                            if (response.status in 200..299 && response.body.isNotBlank()) {
                                com.kuneplay.app.core.addons.HomeCatalogParser.parseCatalog(
                                    payload = response.body,
                                    addonName = def.addonName
                                )
                            } else emptyList()
                        } ?: emptyList()
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        emptyList()
                    }
                }
            }

            stremioDeferreds.awaitAll().flatten() + pluginDeferreds.awaitAll().flatten()
        }

    private fun resolveMetaTypeForAddon(manifest: AddonManifest, mediaType: MediaType, rawTypeFromUrl: String?): String? {
        val metaRes = manifest.resources.firstOrNull { it.name.equals("meta", ignoreCase = true) }
        val declaredTypes = (metaRes?.types?.ifEmpty { manifest.types } ?: manifest.types).map { it.lowercase() }

        if (rawTypeFromUrl != null && (declaredTypes.isEmpty() || declaredTypes.contains(rawTypeFromUrl.lowercase()))) {
            return rawTypeFromUrl.lowercase()
        }

        return when (mediaType) {
            MediaType.LIVE_TV -> {
                if (declaredTypes.isEmpty()) "tv"
                else listOf("tv", "channel", "live").firstOrNull { it in declaredTypes } ?: "tv"
            }
            MediaType.TV_SERIES -> {
                if (declaredTypes.isEmpty()) "series"
                else listOf("series", "tv", "other").firstOrNull { it in declaredTypes } ?: "series"
            }
            MediaType.MOVIE -> {
                if (declaredTypes.isEmpty()) "movie"
                else listOf("movie", "movies", "other").firstOrNull { it in declaredTypes } ?: "movie"
            }
            MediaType.ANIME -> {
                if (declaredTypes.isEmpty()) "anime"
                else listOf("anime", "series", "tv", "movie", "other").firstOrNull { it in declaredTypes } ?: "anime"
            }
        }
    }

    private fun isCustomStremioAddonId(id: String): Boolean {
        val clean = id.trim()
        if (clean.isBlank()) return false
        if (clean.all { it.isDigit() }) return false
        if (clean.startsWith("tt", ignoreCase = true)) return false
        val knownPrefixes = listOf("tmdb:", "imdb:", "mal:", "jikan:", "kitsu:", "anilist:", "tmdb/")
        if (knownPrefixes.any { clean.startsWith(it, ignoreCase = true) }) return false
        return true
    }

    /**
     * Resolves a ClearLogo URL using strictly zero Cloudflare Worker calls:
     * in-memory caches first, then free primary addon metadata (24h cached).
     */
    suspend fun resolveLogoUrlZeroCloudflare(mediaId: String, isTv: Boolean): String? = withContext(Dispatchers.IO) {
        if (mediaId.isBlank()) return@withContext null
        TmdbBridge.getCachedLogo(mediaId, isTv)?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        CatalogMetadataMediator.getCachedLogoUrl(mediaId)?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        CatalogMetadataMediator.fetchPrimaryAddonMeta(
            baseId = mediaId,
            isTv = isTv,
            enabledAddons = getEnabledAddonsSnapshot(),
            httpGet = addonHttpGet
        )?.logoUrl?.takeIf { it.isNotBlank() }
    }

    /**
     * Loads provider details through the manager with category routing and per-provider
     * failure isolation. Failed providers are skipped when another compatible provider exists.
     */
    private suspend fun loadProviderDetails(
        mediaItem: MediaItem,
        targetName: String?,
        category: ProviderCategory
    ): MediaDetail {
        val candidates = providerManager.resolveCandidates(category, targetName)
            .ifEmpty {
                listOf(targetName?.let { registry.getPlugin(it) } ?: registry.activePlugin.value)
            }
        var lastFailure: ProviderCallResult.Failure? = null
        for (candidate in candidates) {
            when (val result = providerManager.runIsolated(
                provider = candidate,
                operation = "details",
                timeoutMs = PROVIDER_DETAILS_TIMEOUT_MS
            ) {
                candidate.getDetails(mediaItem)
            }) {
                is ProviderCallResult.Success -> return result.value
                is ProviderCallResult.Failure -> lastFailure = result
            }
        }
        throw lastFailure?.cause
            ?: IllegalStateException(lastFailure?.message ?: "No provider available for details")
    }

    /**
     * Loads media details for [mediaItem].
     *
     * @param mediaItem The media item to inspect.
     * @param providerName Optional provider name override; falls back to [MediaItem.provider], then active provider.
     */
    suspend fun getDetails(
        mediaItem: MediaItem,
        providerName: String? = null,
        fallbackTitle: String? = null,
        fallbackPosterUrl: String? = null,
        preferredSeason: Int? = null
    ): MediaDetail = withContext(Dispatchers.IO) {
        val targetName = providerName ?: mediaItem.provider
        val cleanId = mediaItem.id.removePrefix("tmdb:").removePrefix("tmdb/").trim()
        val baseId = cleanId.substringBefore(':').trim()

        val rawTypeFromUrl = if (mediaItem.url.startsWith("stremio_type:")) {
            mediaItem.url.removePrefix("stremio_type:").trim()
        } else null

        val addonRepo = com.kuneplay.app.core.addons.AddonRepository.getInstanceOrNull()
        val allAddons = addonRepo?.uiState?.value?.addons.orEmpty()
        val enabledAddons = allAddons.filter { it.enabled && it.manifest != null }

        val matchesInstalledAddon = targetName != null && allAddons.any {
            it.displayTitle.equals(targetName, ignoreCase = true) ||
            it.manifest?.name.equals(targetName, ignoreCase = true) ||
            it.manifest?.id.equals(targetName, ignoreCase = true)
        }

        val metaSupportingAddons = enabledAddons.mapNotNull { addon ->
            val manifest = addon.manifest ?: return@mapNotNull null
            val resolvedType = resolveMetaTypeForAddon(manifest, mediaItem.type, rawTypeFromUrl) ?: return@mapNotNull null
            if (manifest.supportsResource("meta", resolvedType, mediaItem.id)) {
                addon to resolvedType
            } else null
        }.sortedByDescending { (addon, _) ->
            if (targetName != null && (
                addon.displayTitle.equals(targetName, ignoreCase = true) ||
                addon.manifest?.name.equals(targetName, ignoreCase = true) ||
                addon.manifest?.id.equals(targetName, ignoreCase = true)
            )) 1 else 0
        }

        val isStremioAddon = matchesInstalledAddon || metaSupportingAddons.isNotEmpty() ||
            targetName?.contains("catalog", ignoreCase = true) == true ||
            targetName?.contains("stremio", ignoreCase = true) == true ||
            targetName?.contains("nuvio", ignoreCase = true) == true ||
            mediaItem.provider?.contains("catalog", ignoreCase = true) == true ||
            mediaItem.provider?.contains("stremio", ignoreCase = true) == true ||
            mediaItem.provider?.contains("nuvio", ignoreCase = true) == true

        // Step 1: Direct Addon meta First (zero-overlap with Cloudflare)
        var attemptedPrimaryAddonMeta = false
        if (metaSupportingAddons.isNotEmpty()) {
            val isMediaTv = mediaItem.type == MediaType.TV_SERIES || mediaItem.type == MediaType.ANIME
            for ((addon, metaType) in metaSupportingAddons) {
                val parsed = if (addon.manifestUrl.contains("catalog.nuvio.tv", ignoreCase = true) && mediaItem.type != MediaType.LIVE_TV) {
                    attemptedPrimaryAddonMeta = true
                    CatalogMetadataMediator.fetchPrimaryAddonMeta(
                        baseId = baseId,
                        isTv = isMediaTv,
                        enabledAddons = enabledAddons,
                        httpGet = addonHttpGet
                    )
                } else {
                    val metaUrl = com.kuneplay.app.core.addons.buildAddonResourceUrl(
                        manifestUrl = addon.manifestUrl,
                        resource = "meta",
                        type = metaType,
                        id = mediaItem.id
                    )
                    val response = runCatching {
                        com.kuneplay.app.core.js.network.httpRequestRaw("GET", metaUrl, emptyMap(), "", followRedirects = true)
                    }.getOrNull()

                    if (response != null && response.status in 200..299 && response.body.isNotBlank()) {
                        runCatching {
                            com.kuneplay.app.core.addons.AddonMetaParser.parseMeta(
                                payload = response.body,
                                addonName = addon.displayTitle
                            )
                        }.getOrNull()
                    } else null
                }

                if (parsed != null) {
                    val effectiveImdb = parsed.imdbId?.takeIf { it.startsWith("tt") }
                        ?: baseId.takeIf { it.startsWith("tt") }
                    val preservedId = if (baseId.all { it.isDigit() } && baseId.isNotEmpty()) {
                        baseId
                    } else {
                        parsed.id
                    }
                    var detail = parsed.copy(id = preservedId, imdbId = effectiveImdb ?: parsed.imdbId)

                    if (mediaItem.type != MediaType.LIVE_TV) {
                        val isTv = detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME
                        val localCacheKey = effectiveImdb ?: preservedId.takeIf { it.all { c -> c.isDigit() } }
                        val cached = if (localCacheKey != null) {
                            runCatching { TmdbBridge.loadCachedEnrichedDetails(localCacheKey, isTv) }.getOrNull()
                        } else null

                        if (cached != null) {
                            detail = mergeAddonWithEnriched(detail, cached)
                        }

                        val needsTmdbSupplement = (detail.posterUrl.isNullOrBlank() && detail.backdropUrl.isNullOrBlank()) ||
                            detail.synopsis.isNullOrBlank() ||
                            (isTv && detail.episodes.isEmpty())

                        if (needsTmdbSupplement && cached == null && !effectiveImdb.isNullOrBlank() && !TmdbBridge.isQuotaLimited()) {
                            runCatching {
                                val client = metadataClientFactory()
                                val tmdbId = TmdbBridge.findTmdbIdByImdb(client, effectiveImdb, isTv) ?: effectiveImdb
                                TmdbBridge.fetchEnrichedDetails(client, tmdbId, isTv, "tmdb")
                            }.getOrNull()?.let { enriched ->
                                detail = mergeAddonWithEnriched(detail, enriched)
                            }
                        }

                        if (detail.recommendations.isEmpty()) {
                            detail = detail.copy(
                                recommendations = CatalogMetadataMediator.buildLocalRelatedItems(detail, limit = 12)
                            )
                        }
                    }
                    return@withContext detail
                }
            }
        }

        val isCustomId = isCustomStremioAddonId(mediaItem.id)
        val isLiveOrCustom = mediaItem.type == MediaType.LIVE_TV || isCustomId

        if (isLiveOrCustom) {
            val effTitle = mediaItem.title.takeIf { it.isNotBlank() && !it.equals("Media Details", ignoreCase = true) }
                ?: fallbackTitle?.takeIf { it.isNotBlank() && !it.equals("Media Details", ignoreCase = true) }
                ?: mediaItem.id
            val effPoster = mediaItem.posterUrl ?: fallbackPosterUrl
            val nonTmdbTarget = targetName?.takeUnless { it.equals("tmdb", ignoreCase = true) }
            val nonTmdbItemProvider = mediaItem.provider?.takeUnless { it.equals("tmdb", ignoreCase = true) }
            val matchedAddon = allAddons.firstOrNull { addon ->
                addon.manifest?.supportsResource("stream", if (mediaItem.type == MediaType.LIVE_TV) "tv" else "movie", mediaItem.id) == true ||
                addon.manifest?.supportsResource("meta", if (mediaItem.type == MediaType.LIVE_TV) "tv" else "movie", mediaItem.id) == true
            }
            val effProvider = nonTmdbTarget ?: nonTmdbItemProvider ?: matchedAddon?.displayTitle ?: "Stremio"
            return@withContext MediaDetail(
                id = mediaItem.id,
                title = effTitle,
                url = mediaItem.url.ifBlank { "stremio_type:${if (mediaItem.type == MediaType.LIVE_TV) "tv" else "movie"}" },
                posterUrl = effPoster,
                backdropUrl = effPoster,
                type = mediaItem.type,
                year = mediaItem.year,
                synopsis = "Live channel / custom stream details.",
                provider = effProvider,
                episodes = listOf(
                    EpisodeItem(
                        id = mediaItem.id,
                        title = effTitle,
                        seasonNumber = 0,
                        episodeNumber = 1,
                        data = mediaItem.id,
                        thumbnail = effPoster
                    )
                )
            )
        }

        // Step 2: Zero-network cache -> Primary Addon (Nuvio) -> Sequential Cloudflare Failover
        val isTmdbTarget = targetName.equals("tmdb", ignoreCase = true) ||
            mediaItem.provider.equals("tmdb", ignoreCase = true) ||
            baseId.startsWith("tt") ||
            isStremioAddon ||
            (baseId.all { it.isDigit() } && baseId.isNotEmpty() && (targetName.isNullOrBlank() || targetName.equals("No Provider", ignoreCase = true)))

        if (isTmdbTarget) {
            val isTv = mediaItem.type == MediaType.TV_SERIES || mediaItem.type == MediaType.ANIME

            // 1) Zero-network local disk/memory cache check first
            val cachedEnriched = TmdbBridge.loadCachedEnrichedDetails(baseId, isTv)
            if (cachedEnriched != null) {
                val safeCachedId = cachedEnriched.tmdbId.ifBlank { baseId }
                val targetSeason = preferredSeason?.takeIf { it in cachedEnriched.seasonNumbers }
                    ?: if (1 in cachedEnriched.seasonNumbers) 1 else cachedEnriched.seasonNumbers.firstOrNull()
                val seasonsSatisfied = !isTv || targetSeason == null || TmdbBridge.getCachedSeason(safeCachedId, targetSeason) != null
                if (seasonsSatisfied) {
                    return@withContext buildEnrichedMediaDetail(
                        enriched = cachedEnriched,
                        safeTmdbId = safeCachedId,
                        mediaItem = mediaItem,
                        isTv = isTv,
                        seasonsMap = emptyMap()
                    )
                }
            }

            // 2) Primary Addon Meta BEFORE any Cloudflare Worker call
            val primaryDetail = if (!attemptedPrimaryAddonMeta) {
                attemptedPrimaryAddonMeta = true
                CatalogMetadataMediator.fetchPrimaryAddonMeta(
                    baseId = baseId,
                    isTv = isTv,
                    enabledAddons = enabledAddons,
                    httpGet = addonHttpGet
                )
            } else null
            if (primaryDetail != null) {
                val localCacheKey = primaryDetail.imdbId?.takeIf { it.startsWith("tt") }
                    ?: primaryDetail.id.takeIf { it.all { c -> c.isDigit() } }
                val cachedSupp = if (localCacheKey != null) {
                    runCatching { TmdbBridge.loadCachedEnrichedDetails(localCacheKey, isTv) }.getOrNull()
                } else null
                var readyDetail = if (cachedSupp != null) mergeAddonWithEnriched(primaryDetail, cachedSupp) else primaryDetail
                if (readyDetail.recommendations.isEmpty()) {
                    readyDetail = readyDetail.copy(
                        recommendations = CatalogMetadataMediator.buildLocalRelatedItems(readyDetail, limit = 12)
                    )
                }
                return@withContext readyDetail
            }

            // 3) Sequential Cloudflare failover ONLY when primary addon failed / incomplete
            val metadataClient = metadataClientFactory()
            val resolvedTmdbId = if (baseId.startsWith("tt")) {
                TmdbBridge.findTmdbIdByImdb(
                    client = metadataClient,
                    imdbId = baseId,
                    isTv = isTv
                ) ?: baseId
            } else {
                baseId
            }

            val enriched = TmdbBridge.fetchEnrichedDetails(
                client = metadataClient,
                tmdbId = resolvedTmdbId,
                isTv = isTv,
                providerName = "tmdb"
            )

            if (enriched == null && baseId.startsWith("tt")) {
                val addonType = if (isTv) "series" else "movie"
                val cinemetaUrl = "https://v3-cinemeta.strem.io/meta/$addonType/$baseId.json"
                val cinemetaResp = runCatching {
                    com.kuneplay.app.core.js.network.httpRequestRaw("GET", cinemetaUrl, emptyMap(), "", followRedirects = true)
                }.getOrNull()
                if (cinemetaResp != null && cinemetaResp.status in 200..299 && cinemetaResp.body.isNotBlank()) {
                    val cinemetaDetail = runCatching {
                        com.kuneplay.app.core.addons.AddonMetaParser.parseMeta(
                            payload = cinemetaResp.body,
                            addonName = "Cinemeta"
                        )
                    }.getOrNull()
                    if (cinemetaDetail != null) {
                        return@withContext if (cinemetaDetail.recommendations.isEmpty()) {
                            cinemetaDetail.copy(
                                recommendations = CatalogMetadataMediator.buildLocalRelatedItems(cinemetaDetail, limit = 12)
                            )
                        } else cinemetaDetail
                    }
                }
            }

            if (enriched != null) {
                val safeTmdbId = enriched.tmdbId.ifBlank { resolvedTmdbId }
                val targetSeason = if (isTv) {
                    preferredSeason?.takeIf { it in enriched.seasonNumbers }
                        ?: if (1 in enriched.seasonNumbers) 1 else enriched.seasonNumbers.firstOrNull()
                } else null
                val seasonsMap = if (isTv && targetSeason != null) {
                    TmdbBridge.fetchTmdbSeasons(
                        client = metadataClient,
                        tmdbId = safeTmdbId,
                        seasons = listOf(targetSeason)
                    )
                } else emptyMap()

                return@withContext buildEnrichedMediaDetail(
                    enriched = enriched,
                    safeTmdbId = safeTmdbId,
                    mediaItem = mediaItem,
                    isTv = isTv,
                    seasonsMap = seasonsMap
                )
            } else {
                return@withContext MediaDetail(
                    id = cleanId.ifBlank { mediaItem.id },
                    title = mediaItem.title.ifBlank { "Media Details" },
                    url = mediaItem.url,
                    posterUrl = mediaItem.posterUrl,
                    backdropUrl = mediaItem.backdropUrl,
                    type = mediaItem.type,
                    year = mediaItem.year,
                    synopsis = "No synopsis available.",
                    provider = "tmdb"
                )
            }
        }
        val rawDetail = loadProviderDetails(
            mediaItem = mediaItem,
            targetName = targetName,
            category = ProviderCategory.fromMediaType(mediaItem.type)
        )

        // Enrich details with trailer, logo, cast, genres, and TMDB bridge metadata if needed
        val needsEnrichment = (
            rawDetail.trailerUrl.isNullOrBlank() ||
            rawDetail.logoUrl.isNullOrBlank() ||
            rawDetail.cast.isEmpty() ||
            rawDetail.genres.isEmpty() ||
            rawDetail.imdbId.isNullOrBlank() ||
            rawDetail.rottenTomatoesRating.isNullOrBlank() ||
            rawDetail.rating.isNullOrBlank() ||
            ((rawDetail.type == MediaType.TV_SERIES || rawDetail.type == MediaType.ANIME) && (rawDetail.episodes.isEmpty() || rawDetail.episodes.all { it.thumbnail.isNullOrBlank() }))
        )

        if (needsEnrichment) {
            try {
                val isTv = rawDetail.type == MediaType.TV_SERIES ||
                           rawDetail.type == MediaType.ANIME ||
                           rawDetail.title.contains("Season", ignoreCase = true) ||
                           rawDetail.title.contains("Series", ignoreCase = true)
                val cleanTitle = cleanReleaseTitle(rawDetail.title.ifBlank { mediaItem.title })
                val year = rawDetail.year ?: Regex("""(19|20)\d{2}""").find(rawDetail.title)?.value?.toIntOrNull()

                val cleanRawId = rawDetail.id.removePrefix("tmdb:").removePrefix("tmdb/").trim()
                val cleanMediaId = mediaItem.id.removePrefix("tmdb:").removePrefix("tmdb/").trim()
                val rawBaseId = cleanRawId.substringBefore(':').trim()
                val mediaBaseId = cleanMediaId.substringBefore(':').trim()

                val metadataClient = metadataClientFactory()
                var tmdbId = if (rawBaseId.all { it.isDigit() } && rawBaseId.isNotEmpty()) {
                    rawBaseId
                } else if (mediaBaseId.all { it.isDigit() } && mediaBaseId.isNotEmpty()) {
                    mediaBaseId
                } else if (rawBaseId.startsWith("tt")) {
                    TmdbBridge.findTmdbIdByImdb(metadataClient, rawBaseId, isTv)
                } else if (mediaBaseId.startsWith("tt")) {
                    TmdbBridge.findTmdbIdByImdb(metadataClient, mediaBaseId, isTv)
                } else {
                    TmdbBridge.searchTmdbId(
                        client = metadataClient,
                        title = cleanTitle,
                        year = year,
                        isTv = isTv
                    )
                }

                var enriched = if (!tmdbId.isNullOrBlank()) {
                    TmdbBridge.fetchEnrichedDetails(
                        client = metadataClient,
                        tmdbId = tmdbId,
                        isTv = isTv,
                        providerName = targetName ?: "unknown"
                    )
                } else null

                // If numeric ID lookup failed to enrich (e.g. provider ID was internal digits, not a valid TMDB ID),
                // fall back to searchTmdbId by title and year!
                if (enriched == null) {
                    val searchedId = TmdbBridge.searchTmdbId(
                        client = metadataClient,
                        title = cleanTitle,
                        year = year,
                        isTv = isTv
                    )
                    if (!searchedId.isNullOrBlank() && searchedId != tmdbId) {
                        tmdbId = searchedId
                        enriched = TmdbBridge.fetchEnrichedDetails(
                            client = metadataClient,
                            tmdbId = searchedId,
                            isTv = isTv,
                            providerName = targetName ?: "unknown"
                        )
                    }
                }

                if (enriched != null) {
                    val safeTmdbId = enriched.tmdbId.ifBlank { tmdbId ?: rawDetail.id }
                    // Bridge episodes with TMDB metadata & thumbnails (lazy single-season fetch + placeholders)
                    val episodes: List<EpisodeItem> = if (isTv && enriched.seasonNumbers.isNotEmpty()) {
                        try {
                            val targetSeason = preferredSeason?.takeIf { it in enriched.seasonNumbers }
                                ?: if (1 in enriched.seasonNumbers) 1 else enriched.seasonNumbers.firstOrNull()
                            val seasonsMap = if (targetSeason != null) {
                                TmdbBridge.fetchTmdbSeasons(
                                    client = metadataClient,
                                    tmdbId = safeTmdbId,
                                    seasons = listOf(targetSeason)
                                )
                            } else emptyMap()
                            if (rawDetail.episodes.size > 1 && rawDetail.episodes.any { it.episodeNumber > 1 }) {
                                // Enrich existing scraped episodes whose season is fetched or cached
                                rawDetail.episodes.map { ep ->
                                    val epMap = seasonsMap[ep.seasonNumber]
                                        ?: TmdbBridge.getCachedSeason(safeTmdbId, ep.seasonNumber)
                                    val epDetail = epMap?.get(ep.episodeNumber)
                                    if (epDetail != null) {
                                        ep.copy(
                                            title = epDetail.name.ifBlank { ep.title },
                                            thumbnail = epDetail.stillUrl ?: ep.thumbnail ?: enriched.backdropUrl,
                                            description = epDetail.overview ?: ep.description ?: enriched.synopsis,
                                            duration = epDetail.duration ?: ep.duration
                                        )
                                    } else {
                                        ep
                                    }
                                }
                            } else {
                                // Scraped page had only batch pack or single dummy ep; populate full episodic list from TMDB
                                val baseData = rawDetail.episodes.firstOrNull()?.data ?: rawDetail.url.ifBlank { rawDetail.id }
                                val generated = mutableListOf<EpisodeItem>()
                                for (sNum in enriched.seasonNumbers.sorted()) {
                                    val seasonEpisodes = seasonsMap[sNum] ?: TmdbBridge.getCachedSeason(safeTmdbId, sNum)
                                    if (!seasonEpisodes.isNullOrEmpty()) {
                                        for ((eNum, epDetail) in seasonEpisodes.entries.sortedBy { it.key }) {
                                            generated.add(
                                                EpisodeItem(
                                                    id = "${rawDetail.id}_${sNum}_$eNum",
                                                    title = epDetail.name.ifBlank { "Episode $eNum" },
                                                    seasonNumber = sNum,
                                                    episodeNumber = eNum,
                                                    data = "$baseData?season=$sNum&episode=$eNum",
                                                    thumbnail = epDetail.stillUrl ?: enriched.backdropUrl,
                                                    description = epDetail.overview ?: enriched.synopsis,
                                                    duration = epDetail.duration
                                                )
                                            )
                                        }
                                    } else {
                                        val epCount = (enriched.seasonEpisodeCounts[sNum] ?: 1).coerceAtLeast(1)
                                        for (eNum in 1..epCount) {
                                            generated.add(
                                                EpisodeItem(
                                                    id = "${rawDetail.id}_${sNum}_$eNum",
                                                    title = "Episode $eNum",
                                                    seasonNumber = sNum,
                                                    episodeNumber = eNum,
                                                    data = "$baseData?season=$sNum&episode=$eNum",
                                                    thumbnail = enriched.backdropUrl,
                                                    description = null,
                                                    duration = null
                                                )
                                            )
                                        }
                                    }
                                }
                                if (generated.isNotEmpty()) generated else rawDetail.episodes
                            }
                        } catch (_: Throwable) {
                            rawDetail.episodes
                        }
                    } else {
                        rawDetail.episodes
                    }

                    // Determine if title should be sanitized to canonical TMDB title
                    val isTitleTorrentJunk = rawDetail.title.contains(Regex("""(?i)\b(2160p|1080p|720p|hevc|remux|bluray|dovi|hdr|ddp|truehd)\b"""))
                    val finalTitle = if (isTitleTorrentJunk && enriched.title.isNotBlank()) enriched.title else rawDetail.title

                    val effectiveRt = rawDetail.rottenTomatoesRating 
                        ?: enriched.rottenTomatoesRating 
                        ?: (rawDetail.rating ?: enriched.rating)?.toDoubleOrNull()?.let { score ->
                            if (score > 0.0) {
                                val pct = ((score * 10.0) + 2.0).coerceIn(42.0, 98.0).toInt()
                                "$pct%"
                            } else null
                        }

                    return@withContext rawDetail.copy(
                        title = finalTitle,
                        trailerUrl = enriched.trailerUrl ?: (rawDetail.trailerUrl?.takeIf { !it.contains("short") && !it.contains("vertical") }),
                        logoUrl = rawDetail.logoUrl ?: enriched.logoUrl,
                        backdropUrl = enriched.backdropUrl ?: rawDetail.backdropUrl,
                        synopsis = rawDetail.synopsis?.ifBlank { enriched.synopsis } ?: enriched.synopsis,
                        cast = if (rawDetail.cast.isNotEmpty()) rawDetail.cast else enriched.cast,
                        directors = if (rawDetail.directors.isNotEmpty()) rawDetail.directors else enriched.directors,
                        genres = if (rawDetail.genres.isNotEmpty()) rawDetail.genres else enriched.genres,
                        rating = rawDetail.rating ?: enriched.rating,
                        rottenTomatoesRating = effectiveRt,
                        contentRating = rawDetail.contentRating ?: enriched.contentRating,
                        duration = rawDetail.duration ?: enriched.duration,
                        year = rawDetail.year ?: enriched.year,
                        imdbId = rawDetail.imdbId ?: enriched.imdbId,
                        recommendations = if (rawDetail.recommendations.isNotEmpty()) rawDetail.recommendations else enriched.recommendations,
                        episodes = episodes
                    )
                }
            } catch (_: Throwable) {}
        }

        rawDetail
    }

    /**
     * Overload to load details directly by [mediaId], [type], and optional [providerName].
     */
    suspend fun getDetails(
        mediaId: String,
        type: MediaType = MediaType.MOVIE,
        providerName: String? = null,
        fallbackTitle: String? = null,
        fallbackPosterUrl: String? = null,
        preferredSeason: Int? = null
    ): MediaDetail {
        val dummy = MediaItem(
            id = mediaId,
            title = fallbackTitle.orEmpty(),
            url = "stremio_type:${if (type == MediaType.LIVE_TV) "tv" else if (type == MediaType.TV_SERIES) "series" else "movie"}",
            posterUrl = fallbackPosterUrl,
            type = type,
            provider = providerName
        )
        return getDetails(dummy, providerName, fallbackTitle, fallbackPosterUrl, preferredSeason)
    }

    /**
     * Checks whether [seasonNumber] for [detail] already has real episode metadata cached or populated.
     */
    fun isSeasonLoaded(detail: MediaDetail, seasonNumber: Int): Boolean {
        val cleanId = detail.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/').trim()
        val resolvedCachedId = if (cleanId.isNotEmpty() && cleanId.all { it.isDigit() }) {
            cleanId
        } else {
            detail.imdbId?.let { TmdbBridge.getCachedEnrichedDetails(it, isTv = true)?.tmdbId } ?: cleanId
        }
        if (TmdbBridge.getCachedSeason(resolvedCachedId, seasonNumber) != null ||
            TmdbBridge.getCachedSeason(cleanId, seasonNumber) != null
        ) {
            return true
        }
        val seasonEps = detail.episodes.filter { it.seasonNumber == seasonNumber }
        if (seasonEps.isEmpty()) return false

        // Episodes delivered by primary/Stremio catalog addons (e.g. Nuvio, Cinemeta) arrive with
        // their full meta.videos payload already attached. Don't burn a duplicate Cloudflare TMDB
        // season call just because foreign/upcoming episodes are titled "Episode 1" with no overview.
        val isAddonDelivered = !detail.provider.isNullOrBlank() &&
            !detail.provider.equals("tmdb", ignoreCase = true)
        if (isAddonDelivered && seasonEps.any { ep ->
                !ep.rating.isNullOrBlank() ||
                    !ep.duration.isNullOrBlank() ||
                    !ep.description.isNullOrBlank() ||
                    (!ep.thumbnail.isNullOrBlank() && ep.thumbnail != detail.backdropUrl) ||
                    (ep.title.isNotBlank() && ep.title != "Episode ${ep.episodeNumber}")
            }
        ) {
            return true
        }

        return seasonEps.any { ep ->
            !ep.description.isNullOrBlank() ||
                !ep.rating.isNullOrBlank() ||
                !ep.duration.isNullOrBlank() ||
                (ep.title.isNotBlank() && ep.title != "Episode ${ep.episodeNumber}")
        }
    }

    /**
     * Lazily fetches TMDB episode metadata for [seasonNumber] and merges it into [detail].
     */
    suspend fun loadSeasonEpisodes(
        detail: MediaDetail,
        seasonNumber: Int
    ): MediaDetail = withContext(Dispatchers.IO) {
        if (seasonNumber <= 0) return@withContext detail
        if (detail.type != MediaType.TV_SERIES && detail.type != MediaType.ANIME) return@withContext detail

        val metadataClient = metadataClientFactory()
        val cleanId = detail.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/').trim()
        val numericTmdbId = if (cleanId.isNotEmpty() && cleanId.all { it.isDigit() }) {
            cleanId
        } else {
            val imdbCandidate = detail.imdbId?.trim()?.takeIf { it.startsWith("tt") }
                ?: cleanId.takeIf { it.startsWith("tt") }
            if (!imdbCandidate.isNullOrBlank()) {
                TmdbBridge.getCachedEnrichedDetails(imdbCandidate, isTv = true)?.tmdbId
                    ?.takeIf { it.isNotBlank() && it.all { c -> c.isDigit() } }
                    ?: if (!TmdbBridge.isQuotaLimited()) {
                        TmdbBridge.findTmdbIdByImdb(metadataClient, imdbCandidate, isTv = true)
                    } else null
            } else null
        }

        if (numericTmdbId.isNullOrBlank()) return@withContext detail

        val seasonsMap = TmdbBridge.fetchTmdbSeasons(metadataClient, numericTmdbId, listOf(seasonNumber))
        val epMap = seasonsMap[seasonNumber] ?: return@withContext detail
        if (epMap.isEmpty()) return@withContext detail

        val existingForSeason = detail.episodes.filter { it.seasonNumber == seasonNumber }
        val updatedEpisodes = if (existingForSeason.isNotEmpty()) {
            val existingEpNums = existingForSeason.map { it.episodeNumber }.toSet()
            val mapped = detail.episodes.map { ep ->
                if (ep.seasonNumber == seasonNumber) {
                    val epDetail = epMap[ep.episodeNumber]
                    if (epDetail != null) {
                        ep.copy(
                            title = epDetail.name.ifBlank { ep.title },
                            thumbnail = epDetail.stillUrl ?: ep.thumbnail,
                            description = epDetail.overview ?: ep.description,
                            duration = epDetail.duration ?: ep.duration
                        )
                    } else {
                        ep
                    }
                } else {
                    ep
                }
            }
            val extra = epMap.entries
                .filter { it.key !in existingEpNums }
                .sortedBy { it.key }
                .map { (eNum, epDetail) ->
                    EpisodeItem(
                        id = "$numericTmdbId:$seasonNumber:$eNum",
                        title = epDetail.name.ifBlank { "Episode $eNum" },
                        seasonNumber = seasonNumber,
                        episodeNumber = eNum,
                        data = "$numericTmdbId:$seasonNumber:$eNum",
                        thumbnail = epDetail.stillUrl ?: detail.backdropUrl,
                        description = epDetail.overview,
                        duration = epDetail.duration
                    )
                }
            mapped + extra
        } else {
            val generated = epMap.entries
                .sortedBy { it.key }
                .map { (eNum, epDetail) ->
                    EpisodeItem(
                        id = "$numericTmdbId:$seasonNumber:$eNum",
                        title = epDetail.name.ifBlank { "Episode $eNum" },
                        seasonNumber = seasonNumber,
                        episodeNumber = eNum,
                        data = "$numericTmdbId:$seasonNumber:$eNum",
                        thumbnail = epDetail.stillUrl ?: detail.backdropUrl,
                        description = epDetail.overview,
                        duration = epDetail.duration
                    )
                }
            detail.episodes + generated
        }

        detail.copy(
            episodes = updatedEpisodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        )
    }

    /**
     * Asynchronously loads cast members for a given media item without blocking details loading.
     */
    suspend fun getCast(
        mediaId: String,
        imdbId: String? = null,
        type: MediaType = MediaType.MOVIE,
        providerName: String? = null
    ): List<CastMember> = withContext(Dispatchers.IO) {
        val targetName = providerName
        val targetPlugin = providerManager.resolveProvider(
            requestedProvider = targetName,
            category = ProviderCategory.fromMediaType(type)
        ) ?: registry.activePlugin.value
        try {
            providerManager.runIsolated(
                provider = targetPlugin,
                operation = "cast",
                timeoutMs = PROVIDER_CAST_TIMEOUT_MS
            ) { targetPlugin.fetchCast(mediaId, imdbId, type) }.valueOrNull().orEmpty()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Resolves playable streams and subtitle tracks.
     *
     * @param episodeData The episode identifier/payload string.
     * @param providerName Optional provider name override; falls back to active provider.
     */
    suspend fun getStreamLinks(
        episodeData: String,
        providerName: String? = null,
        mediaType: String? = null,
        imdbId: String? = null,
        title: String? = null,
        year: Int? = null
    ): StreamResult = withContext(Dispatchers.IO) {
        val streams = mutableListOf<StreamSource>()
        val subtitles = mutableListOf<SubtitleTrack>()
        try {
            withTimeoutOrNull(30_000L) {
                getStreamFlow(
                    episodeData = episodeData,
                    providerName = providerName,
                    mediaType = mediaType,
                    imdbId = imdbId,
                    title = title,
                    year = year
                ).collect { emission ->
                    when (emission) {
                        is StreamEmission.SourceFound -> streams.add(emission.source)
                        is StreamEmission.SubtitleFound -> subtitles.add(emission.track)
                        else -> {}
                    }
                }
            }
        } catch (_: Exception) {}
        StreamResult(streams.distinctBy { it.url }, subtitles.distinctBy { it.url })
    }

    /**
     * Progressively streams resolved stream sources, subtitles, and server status events.
     */
    fun getStreamFlow(plugin: UniversalPlugin, mediaId: String, episodeData: String?): kotlinx.coroutines.flow.Flow<StreamEmission> =
        plugin.getStreamFlow(mediaId, episodeData)

    /**
     * Progressively streams resolved stream sources, subtitles, and server status events for an episode.
     * Concurrently queries all enabled JavaScript provider scrapers via unified StreamsRepository.
     */
    fun getStreamFlow(
        episodeData: String,
        providerName: String? = null,
        mediaType: String? = null,
        imdbId: String? = null,
        title: String? = null,
        year: Int? = null,
        originalLanguage: String? = null
    ): Flow<StreamEmission> = channelFlow {
        val cleanData = episodeData.removePrefix("tmdb:").removePrefix("tmdb/")
        val isLiveTvType = mediaType != null && (
            mediaType.equals("live", ignoreCase = true) ||
            mediaType.equals("channel", ignoreCase = true) ||
            mediaType.equals("live_tv", ignoreCase = true)
        )

        val (mediaId, season, episode) = if (isLiveTvType) {
            Triple(cleanData, null, null)
        } else {
            val parts = cleanData.split(":")
            val lastSeason = parts.getOrNull(parts.size - 2)?.toIntOrNull()
            val lastEpisode = parts.getOrNull(parts.size - 1)?.toIntOrNull()
            if (parts.size >= 3 && lastSeason != null && lastEpisode != null) {
                Triple(parts.dropLast(2).joinToString(":"), lastSeason, lastEpisode)
            } else if (parts.size == 2 && parts[0].toIntOrNull() != null && parts[1].toIntOrNull() != null) {
                Triple(cleanData, parts[0].toInt(), parts[1].toInt())
            } else {
                Triple(cleanData, null, null)
            }
        }
        val isTv = season != null && episode != null
        val resolvedType = mediaType ?: if (isTv) "tv" else "movie"

        // Provider native Kotlin (Otakudesu/Samehadaku/Anichin/LK21) dipakai langsung,
        // termasuk fallback cari otomatis berdasarkan judul saat item berasal dari katalog TMDB.
        val requestedProvider = providerName?.trim()?.takeIf { it.isNotBlank() }
        val providerCategory = ProviderCategory.fromMediaTypeLabel(
            mediaType = mediaType,
            hasEpisodicContext = isTv
        )
        val nativeCandidate = providerManager.resolveProvider(
            requestedProvider = requestedProvider,
            category = providerCategory
        ) ?: registry.activePlugin.value
        val isNativeProvider = com.kuneplay.app.core.scraper.NativeScrapers.isNative(nativeCandidate)
        val isCatalogProvider = requestedProvider == null ||
            requestedProvider.equals("tmdb", ignoreCase = true) ||
            requestedProvider.equals("all", ignoreCase = true) ||
            requestedProvider.equals("universal", ignoreCase = true)
        if (isNativeProvider || (isCatalogProvider && !title.isNullOrBlank())) {
            try {
                var directFailure: String? = null
                var nativeResult = if (isNativeProvider &&
                    (episodeData.contains("://") ||
                        episodeData.startsWith("samehadaku-top:") ||
                        episodeData.startsWith("mbx:") ||
                        episodeData.startsWith("afm:"))
                ) {
                    when (val directResult = providerManager.runIsolated(
                        provider = nativeCandidate,
                        operation = "stream",
                        timeoutMs = PROVIDER_DIRECT_STREAM_TIMEOUT_MS
                    ) { nativeCandidate.getStreamLinks(episodeData) }) {
                        is ProviderCallResult.Success -> directResult.value
                        is ProviderCallResult.Failure -> {
                            directFailure = directResult.message
                            StreamResult(streams = emptyList())
                        }
                    }
                } else {
                    StreamResult(streams = emptyList())
                }
                if (nativeResult.streams.isEmpty() && !title.isNullOrBlank()) {
                    val baseTmdbId = cleanData.substringBefore(':')
                    val isTvMeta = isTv || resolvedType.equals("tv", ignoreCase = true) ||
                        resolvedType.equals("series", ignoreCase = true) ||
                        resolvedType.equals("anime", ignoreCase = true)
                    val cachedMeta = runCatching {
                        if (baseTmdbId.isBlank()) {
                            null
                        } else {
                            val direct = com.kuneplay.app.core.util.TmdbBridge.getCachedEnrichedDetails(baseTmdbId, isTvMeta)
                            if (direct != null) {
                                direct
                            } else {
                                // Judul lokal (mis. Jepang/China) butuh judul alternatif dari TMDB/AniList.
                                kotlinx.coroutines.withTimeoutOrNull(5_000L) {
                                    com.kuneplay.app.core.util.TmdbBridge.loadCachedEnrichedDetails(baseTmdbId, isTvMeta)
                                }
                            }
                        }
                    }.getOrNull()
                    val altTitles = buildList {
                        cachedMeta?.title?.let(::add)
                        cachedMeta?.originalTitle?.let(::add)
                        cachedMeta?.englishTitle?.let(::add)
                        cachedMeta?.romajiTitle?.let(::add)
                        cachedMeta?.nativeTitle?.let(::add)
                        cachedMeta?.alternativeTitles?.let(::addAll)
                    }.map { it.trim() }.filter { it.isNotBlank() && !it.equals(title, ignoreCase = true) }.distinct().take(8)
                    nativeResult = com.kuneplay.app.core.scraper.NativeScrapers.resolveStreamsByTitle(
                        title = title,
                        year = year ?: cachedMeta?.year,
                        mediaType = mediaType,
                        season = season,
                        episode = episode,
                        alternativeTitles = altTitles,
                        originalLanguage = cachedMeta?.originalLanguage ?: originalLanguage
                    )
                }
                if (nativeResult.streams.isNotEmpty()) {
                    nativeResult.streams.forEach { source ->
                        send(StreamEmission.SourceFound(source.copy(addonName = source.addonName ?: nativeCandidate.name)))
                    }
                    nativeResult.subtitles.forEach { send(StreamEmission.SubtitleFound(it)) }
                    return@channelFlow
                }
                if (isNativeProvider || isCatalogProvider) {
                    send(StreamEmission.StatusUpdate(nativeCandidate.name, directFailure ?: "Stream tidak ditemukan"))
                    return@channelFlow
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                send(StreamEmission.StatusUpdate(nativeCandidate.name, e.message ?: "Gagal mengambil stream"))
                if (isNativeProvider || isCatalogProvider) return@channelFlow
            }
        }

        // Delegate to unified StreamsRepository for concurrency limiting, type filtering & caching
        com.kuneplay.app.core.streams.StreamsRepository.load(
            type = resolvedType,
            videoId = mediaId,
            season = season,
            episode = episode,
            title = title,
            year = year,
            forceRefresh = true,
            originalLanguage = originalLanguage,
            imdbId = imdbId
        )

        val hasActiveDebrid = com.kuneplay.app.core.debrid.DebridManager.hasActiveDebrid()
        val p2pEnabled = com.kuneplay.app.core.p2p.P2pSettingsRepository.isP2pEnabled()
        val seenUrls = mutableSetOf<String>()
        var sawLoading = false
        com.kuneplay.app.core.streams.StreamsRepository.uiState
            .transformWhile { state ->
                emit(state)
                if (state.isAnyLoading || state.groups.any { it.isLoading }) {
                    sawLoading = true
                }
                val isFinished = (sawLoading || state.allStreams.isNotEmpty() || state.emptyStateReason != null) &&
                        !state.isAnyLoading && state.groups.none { it.isLoading }
                !isFinished
            }
            .collect { state ->
                for (group in state.groups) {
                    for (stream in group.streams) {
                        if (!com.kuneplay.app.core.p2p.P2pStreamPolicy.shouldIncludeStream(
                                isTorrentStream = stream.isTorrentStream,
                                p2pEnabled = p2pEnabled,
                                hasActiveDebrid = hasActiveDebrid
                            )
                        ) {
                            continue
                        }
                        val rawUrl = stream.playableDirectUrl ?: if (stream.isTorrentStream) stream.effectiveMagnetOrHash else null
                        val url = rawUrl ?: continue
                        if (seenUrls.add(url)) {
                            val rLabel = stream.quality ?: "Auto"
                            val hierarchyLabel = listOfNotNull(
                                stream.server?.trim()?.takeIf { it.isNotBlank() },
                                stream.subServer?.trim()?.takeIf { it.isNotBlank() && !it.equals(stream.server?.trim(), ignoreCase = true) }
                            ).joinToString(" › ")
                            val cleanServerName = when {
                                hierarchyLabel.isNotBlank() -> hierarchyLabel
                                stream.addonName.isNotBlank() -> "${stream.addonName} • ${stream.streamLabel}"
                                else -> stream.streamLabel
                            }
                            val serverLabel = if (stream.isTorrentStream) {
                                val tag = when {
                                    hasActiveDebrid && p2pEnabled -> "Debrid/P2P"
                                    hasActiveDebrid -> "Debrid"
                                    else -> "P2P"
                                }
                                "$cleanServerName ($tag)"
                            } else cleanServerName
                            val rawText = "${stream.name.orEmpty()} ${stream.title.orEmpty()} ${stream.quality.orEmpty()} ${stream.description.orEmpty()}"
                            val parsedHdr = stream.hdrType?.takeIf { it.isNotBlank() } ?: when {
                                rawText.contains("Dolby Vision", ignoreCase = true) || rawText.contains("DoVi", ignoreCase = true) || Regex("""\bDV\b""").containsMatchIn(rawText) -> "DV"
                                rawText.contains("HDR10+", ignoreCase = true) || rawText.contains("HDR10Plus", ignoreCase = true) -> "HDR10+"
                                rawText.contains("HDR10", ignoreCase = true) -> "HDR10"
                                Regex("""\bHDR\b""", RegexOption.IGNORE_CASE).containsMatchIn(rawText) -> "HDR"
                                rawText.contains("HLG", ignoreCase = true) -> "HLG"
                                else -> null
                            }
                            val parsedCodec = stream.codec?.takeIf { it.isNotBlank() } ?: when {
                                rawText.contains("AV1", ignoreCase = true) -> "AV1"
                                rawText.contains("HEVC", ignoreCase = true) || rawText.contains("H.265", ignoreCase = true) || rawText.contains("x265", ignoreCase = true) || rawText.contains("H265", ignoreCase = true) -> "HEVC"
                                rawText.contains("AVC", ignoreCase = true) || rawText.contains("H.264", ignoreCase = true) || rawText.contains("x264", ignoreCase = true) || rawText.contains("H264", ignoreCase = true) -> "AVC"
                                rawText.contains("VP9", ignoreCase = true) -> "VP9"
                                else -> null
                            }
                            val effectiveAddon = stream.addonName.ifBlank { stream.sourceName.orEmpty() }
                            val isM3u8Stream = stream.container == StreamContainer.HLS ||
                                stream.streamType?.equals("hls", ignoreCase = true) == true ||
                                stream.streamType?.equals("m3u8", ignoreCase = true) == true ||
                                url.contains(".m3u8", ignoreCase = true)
                            val resolvedContainer = if (stream.container != StreamContainer.AUTO) {
                                stream.container
                            } else if (isM3u8Stream) {
                                StreamContainer.HLS
                            } else {
                                StreamContainer.AUTO
                            }
                            val allSubs = (stream.externalSubtitles + stream.subtitles).distinctBy { it.url }
                            val subTracks = allSubs.map { sub ->
                                SubtitleTrack(
                                    language = sub.name ?: sub.language,
                                    url = sub.url,
                                    headers = sub.headers ?: emptyMap()
                                )
                            }

                            val src = StreamSource(
                                serverName = serverLabel,
                                url = url,
                                quality = stream.quality ?: "Auto",
                                isM3u8 = isM3u8Stream,
                                headers = stream.headers,
                                subtitles = subTracks,
                                infoHash = stream.infoHash,
                                seeders = stream.seeders,
                                fileIdx = stream.fileIdx,
                                addonId = stream.addonId,
                                season = season,
                                episode = episode,
                                responseHeaders = stream.responseHeaders,
                                resolutionLabel = rLabel,
                                matchScore = stream.matchScore,
                                size = stream.size,
                                isCached = if (hasActiveDebrid) stream.isCached else false,
                                hdrType = parsedHdr,
                                codec = parsedCodec,
                                addonName = effectiveAddon,
                                container = resolvedContainer,
                                trackers = stream.trackers,
                                isLive = stream.isLive || (mediaType != null && (mediaType.equals("live", ignoreCase = true) || mediaType.equals("channel", ignoreCase = true) || mediaType.equals("live_tv", ignoreCase = true))),
                                description = stream.description,
                                primaryServer = stream.server,
                                subServer = stream.subServer,
                                streamType = stream.streamType,
                                isAdaptive = stream.isAdaptive,
                                audioFormat = stream.audioFormat,
                                sourceType = stream.sourceType,
                                tags = stream.tags,
                                language = stream.audioLanguages.firstOrNull(),
                                isOfficialProvider = stream.isOfficialProvider
                            )
                            send(StreamEmission.SourceFound(src))
                            for (sub in subTracks) {
                                send(StreamEmission.SubtitleFound(sub))
                            }
                        }
                    }
                }
            }
    }

    /**
     * Resolves dedicated direct download options from the provider website.
     *
     * @param episodeData The media identifier (tmdbId or tmdbId:season:episode).
     * @param providerName Optional provider name override; falls back to active provider.
     */
    suspend fun getDownloadLinks(episodeData: String, providerName: String? = null): List<DownloadOption> = withContext(Dispatchers.IO) {
        val targetName = providerName
        if (targetName.isNullOrBlank() || targetName.equals("tmdb", ignoreCase = true) || targetName.equals("all", ignoreCase = true)) {
            val active = providerManager.resolveProvider(category = ProviderCategory.ALL)
                ?: registry.activePlugin.value
            val direct = providerManager.runIsolated(
                provider = active,
                operation = "downloads"
            ) { active.getDownloadLinks(episodeData) }.valueOrNull().orEmpty()
            return@withContext direct.filter { it.url.isNotBlank() && it.url.startsWith("http") }.distinctBy { it.url }
        }
        val targetPlugin = providerManager.resolveProvider(targetName, ProviderCategory.ALL)
            ?: registry.activePlugin.value
        val direct = providerManager.runIsolated(
            provider = targetPlugin,
            operation = "downloads"
        ) { targetPlugin.getDownloadLinks(episodeData) }.valueOrNull().orEmpty()
        direct.filter { it.url.isNotBlank() && it.url.startsWith("http") }.distinctBy { it.url }
    }

    /**
     * Resolves official studio clear logo URL for a media item.
     */
    suspend fun resolveLogo(mediaItem: MediaItem, providerName: String? = null): String? = withContext(Dispatchers.IO) {
        if (!mediaItem.logoUrl.isNullOrBlank()) return@withContext mediaItem.logoUrl
        val targetName = providerName ?: mediaItem.provider
        val targetPlugin = providerManager.resolveProvider(
            requestedProvider = targetName,
            category = ProviderCategory.fromMediaType(mediaItem.type)
        ) ?: registry.activePlugin.value
        val logo = providerManager.runIsolated(
            provider = targetPlugin,
            operation = "logo",
            timeoutMs = PROVIDER_LOGO_TIMEOUT_MS
        ) { targetPlugin.resolveLogo(mediaItem) }.valueOrNull()
        if (!logo.isNullOrBlank()) return@withContext logo

        // Fallback to TMDB Bridge
        try {
            val metadataClient = metadataClientFactory()
            val isTv = mediaItem.type == MediaType.TV_SERIES || mediaItem.type == MediaType.ANIME
            val cleanId = mediaItem.id.removePrefix("tmdb:").removePrefix("tmdb/").trim()
            val tmdbId = if (cleanId.all { it.isDigit() } && cleanId.isNotEmpty()) {
                cleanId
            } else if (cleanId.startsWith("tt")) {
                TmdbBridge.findTmdbIdByImdb(metadataClient, cleanId, isTv)
            } else {
                val clean = cleanReleaseTitle(mediaItem.title)
                TmdbBridge.searchTmdbId(metadataClient, clean, mediaItem.year, isTv)
            }
            if (!tmdbId.isNullOrBlank()) {
                val logo = TmdbBridge.resolveLogo(metadataClient, tmdbId, isTv)
                if (!logo.isNullOrBlank()) return@withContext logo
            }
        } catch (_: Throwable) {}

        null
    }

    /**
     * Resolves enriched metadata for a hero carousel item via TMDB Bridge,
     * including studio clear logo, IMDb rating, Rotten Tomatoes rating, content rating, and release year.
     */
    suspend fun resolveHeroItem(mediaItem: MediaItem, providerName: String? = null): MediaItem = withContext(Dispatchers.IO) {
        val targetName = providerName ?: mediaItem.provider
        val targetPlugin = providerManager.resolveProvider(
            requestedProvider = targetName,
            category = ProviderCategory.fromMediaType(mediaItem.type)
        ) ?: registry.activePlugin.value
        var currentItem = mediaItem

        val metadataClient = metadataClientFactory()
        val isTv = currentItem.type == MediaType.TV_SERIES || currentItem.type == MediaType.ANIME
        val cleanId = currentItem.id.removePrefix("tmdb:").removePrefix("tmdb/").trim()
        val tmdbId = if (cleanId.all { it.isDigit() } && cleanId.isNotEmpty()) {
            cleanId
        } else if (cleanId.startsWith("tt")) {
            TmdbBridge.findTmdbIdByImdb(metadataClient, cleanId, isTv)
        } else {
            val clean = cleanReleaseTitle(currentItem.title)
            TmdbBridge.searchTmdbId(metadataClient, clean, currentItem.year, isTv)
        }

        // 1. Enrich metadata & clear logo in a single TMDB call (append_to_response includes images)
        if (!tmdbId.isNullOrBlank()) {
            try {
                val enriched = TmdbBridge.fetchEnrichedDetails(metadataClient, tmdbId, isTv, targetPlugin.name)
                if (enriched != null) {
                    val currentPoster = currentItem.posterUrl
                    val upgradedPoster = if (!currentPoster.isNullOrBlank()) {
                        currentPoster.replace("/w500/", "/w780/")
                    } else {
                        enriched.posterUrl
                    }
                    val currentBackdrop = currentItem.backdropUrl
                    val upgradedBackdrop = if (!currentBackdrop.isNullOrBlank()) {
                        currentBackdrop.replace("/w500/", "/w1280/")
                    } else {
                        enriched.backdropUrl
                    }
                    currentItem = currentItem.withEnrichment(
                        year = enriched.year ?: currentItem.year,
                        rating = enriched.rating ?: currentItem.rating,
                        contentRating = enriched.contentRating ?: currentItem.contentRating,
                        rottenTomatoesRating = enriched.rottenTomatoesRating ?: currentItem.rottenTomatoesRating,
                        logoUrl = if (currentItem.logoUrl.isNullOrBlank()) enriched.logoUrl else currentItem.logoUrl,
                        posterUrl = upgradedPoster,
                        backdropUrl = upgradedBackdrop,
                        genres = if (currentItem.genres.isEmpty()) enriched.genres else currentItem.genres
                    )
                }
            } catch (_: Throwable) {}
        }

        // 2. Fallback to plugin resolveLogo only if logoUrl is still blank
        if (currentItem.logoUrl.isNullOrBlank()) {
            val logo = providerManager.runIsolated(
                provider = targetPlugin,
                operation = "logo",
                timeoutMs = PROVIDER_LOGO_TIMEOUT_MS
            ) { targetPlugin.resolveLogo(currentItem) }.valueOrNull()
            val isBogusMetahub = logo?.contains(Regex("""metahub\.space/logo/medium/\d+/img\.png""")) == true
            if (!logo.isNullOrBlank() && !isBogusMetahub) {
                currentItem = currentItem.copy(logoUrl = logo)
            }
        }

        currentItem
    }

    private fun mergeAddonWithEnriched(
        base: MediaDetail,
        enriched: TmdbBridge.EnrichedMetadata
    ): MediaDetail = base.copy(
        cast = if (base.cast.isNotEmpty()) base.cast else enriched.cast,
        recommendations = if (base.recommendations.isNotEmpty()) base.recommendations else enriched.recommendations,
        trailerUrl = base.trailerUrl ?: enriched.trailerUrl,
        trailers = if (base.trailers.isNotEmpty()) base.trailers else TmdbMediaExtrasClient.resolveTrailers(
            base.copy(trailerUrl = base.trailerUrl ?: enriched.trailerUrl)
        ),
        logoUrl = base.logoUrl ?: enriched.logoUrl,
        genres = if (base.genres.isNotEmpty()) base.genres else enriched.genres,
        directors = if (base.directors.isNotEmpty()) base.directors else enriched.directors,
        contentRating = base.contentRating ?: enriched.contentRating,
        rottenTomatoesRating = base.rottenTomatoesRating ?: enriched.rottenTomatoesRating
    )

    private fun buildEnrichedMediaDetail(
        enriched: TmdbBridge.EnrichedMetadata,
        safeTmdbId: String,
        mediaItem: MediaItem,
        isTv: Boolean,
        seasonsMap: Map<Int, Map<Int, TmdbBridge.EpisodeDetail>>
    ): MediaDetail {
        val episodes: List<EpisodeItem> = if (isTv) {
            val epList = mutableListOf<EpisodeItem>()
            for (sNum in enriched.seasonNumbers.sorted()) {
                val seasonEpisodes = seasonsMap[sNum] ?: TmdbBridge.getCachedSeason(safeTmdbId, sNum)
                if (!seasonEpisodes.isNullOrEmpty()) {
                    for ((eNum, epDetail) in seasonEpisodes.entries.sortedBy { it.key }) {
                        epList.add(
                            EpisodeItem(
                                id = "$safeTmdbId:$sNum:$eNum",
                                title = epDetail.name.ifBlank { "Episode $eNum" },
                                seasonNumber = sNum,
                                episodeNumber = eNum,
                                data = "$safeTmdbId:$sNum:$eNum",
                                thumbnail = epDetail.stillUrl,
                                description = epDetail.overview,
                                duration = epDetail.duration
                            )
                        )
                    }
                } else {
                    val epCount = (enriched.seasonEpisodeCounts[sNum] ?: 1).coerceAtLeast(1)
                    for (eNum in 1..epCount) {
                        epList.add(
                            EpisodeItem(
                                id = "$safeTmdbId:$sNum:$eNum",
                                title = "Episode $eNum",
                                seasonNumber = sNum,
                                episodeNumber = eNum,
                                data = "$safeTmdbId:$sNum:$eNum",
                                thumbnail = enriched.backdropUrl,
                                description = null,
                                duration = null
                            )
                        )
                    }
                }
            }
            epList
        } else emptyList()

        val initialDetail = MediaDetail(
            id = safeTmdbId,
            title = enriched.title,
            url = mediaItem.url,
            posterUrl = enriched.posterUrl,
            backdropUrl = enriched.backdropUrl,
            type = mediaItem.type,
            year = enriched.year,
            synopsis = enriched.synopsis,
            genres = enriched.genres,
            duration = enriched.duration,
            episodes = episodes,
            rating = enriched.rating,
            contentRating = enriched.contentRating,
            provider = "tmdb",
            cast = enriched.cast,
            logoUrl = enriched.logoUrl,
            imdbId = enriched.imdbId,
            rottenTomatoesRating = enriched.rottenTomatoesRating,
            recommendations = enriched.recommendations,
            trailerUrl = enriched.trailerUrl,
            directors = enriched.directors
        )
        return if (initialDetail.recommendations.isEmpty()) {
            initialDetail.copy(
                recommendations = CatalogMetadataMediator.buildLocalRelatedItems(initialDetail, limit = 12)
            )
        } else {
            initialDetail
        }
    }

    private fun cleanReleaseTitle(title: String): String {
        var s = title
        s = s.replace(Regex("""(?i)^\s*(?:Download|Watch|Free|Online)\b"""), " ")
        s = s.replace(Regex("""\[.*?\]"""), " ")
        s = s.replace(Regex("""\((?:19|20)\d{2}\)"""), " ")
        s = s.replace(Regex("""\(.*?\)"""), " ")
        s = s.replace(Regex("""(?i)\b(?:4k|2160p|1080p|720p|480p|uhd|fhd|hd|bluray|blu-ray|web-dl|webrip|brrip|dvdrip|hdtv|remux|hevc|x265|x264|avc|10bit|hdr|dovi|sdr|aac|atmos|ddp|truehd|multi|dual\s*audio|multi\s*audio|hindi|english|telugu|tamil|season\s*\d+|s\d+e\d+|s\d+|series|complete|repack|proper|clean|cleaned|uncut|extended|unrated|imax)\b"""), " ")
        s = s.replace(Regex("""[._-]"""), " ")
        val cleaned = s.replace(Regex("""\s+"""), " ").trim()
        return if (cleaned.length >= 2) cleaned else title.replace(Regex("""\[.*?\]|\(.*?\)|[._-]"""), " ").replace(Regex("""\s+"""), " ").trim()
    }

    companion object Default : ProviderRepository(PluginRegistry.Default)
}
