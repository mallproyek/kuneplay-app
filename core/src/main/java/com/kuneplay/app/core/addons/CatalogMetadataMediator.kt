package com.kuneplay.app.core.addons

import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.ContentRegionPreset
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.repository.normalizeSearchTitle
import java.net.URLEncoder
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

data class AddonHttpResult(
    val statusCode: Int,
    val body: String
)

data class PrimaryAddonSearchResult(
    val items: List<MediaItem>,
    val succeeded: Boolean
)

/**
 * Single gateway mediating catalog search, metadata enrichment, free related picks,
 * and locale/region configuration between app repositories and catalog addons.
 */
object CatalogMetadataMediator {

    private const val NUVIO_HOST = "catalog.nuvio.tv"
    private const val NUVIO_BASE_URL = "https://catalog.nuvio.tv"
    private const val PRIMARY_SEARCH_TIMEOUT_MS = 5_800L
    private const val PRIMARY_META_TIMEOUT_MS = 6_500L
    private const val PRIMARY_BACKOFF_MS = 3L * 60L * 1000L
    private const val META_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
    private const val MAX_META_CACHE_ENTRIES = 140
    private const val MAX_RELATED_POOL_SIZE = 1_200

    private data class CachedMetaEntry(
        val timestampMs: Long,
        val detail: MediaDetail
    )

    private data class ScoredRelatedCandidate(
        val item: MediaItem,
        val genreOverlap: Int,
        val ratingValue: Double,
        val yearValue: Int
    )

    @Volatile
    var activeLanguageTag: String = "en-US"

    @Volatile
    var activeRegionCode: String = "US"

    private val consecutiveFailures = AtomicInteger(0)
    private val primaryBackoffUntilMs = AtomicLong(0L)

    private val metaCacheLock = Any()
    private val metaCache = object : LinkedHashMap<String, CachedMetaEntry>(160, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedMetaEntry>?): Boolean =
            size > MAX_META_CACHE_ENTRIES
    }

    private val relatedPoolLock = Any()
    private val relatedPool = object : LinkedHashMap<String, MediaItem>(256, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaItem>?): Boolean =
            size > MAX_RELATED_POOL_SIZE
    }

    private val logoCacheLock = Any()
    private val logoCache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > MAX_RELATED_POOL_SIZE
    }

    /**
     * Returns an immediately available cached logo URL from in-memory metadata or catalog pools
     * without touching the network or Cloudflare Workers.
     */
    fun getCachedLogoUrl(rawId: String): String? {
        val cleanId = normalizeMediaIdForCache(rawId)
        if (cleanId.isBlank()) return null

        val nowMs = System.currentTimeMillis()
        synchronized(metaCacheLock) {
            for (typeSegment in arrayOf("movie", "series")) {
                val cached = metaCache["$activeLanguageTag:$activeRegionCode:$typeSegment:$cleanId"]
                if (cached != null) {
                    if (nowMs - cached.timestampMs <= META_CACHE_TTL_MS) {
                        val logo = cached.detail.logoUrl
                        if (!logo.isNullOrBlank()) return logo
                    } else {
                        metaCache.remove("$activeLanguageTag:$activeRegionCode:$typeSegment:$cleanId")
                    }
                }
            }
        }

        val normLower = cleanId.lowercase(Locale.US)
        synchronized(logoCacheLock) {
            val cachedLogo = logoCache[normLower]
            if (!cachedLogo.isNullOrBlank()) return cachedLogo
        }

        synchronized(relatedPoolLock) {
            for (type in arrayOf(MediaType.MOVIE, MediaType.TV_SERIES, MediaType.ANIME)) {
                val poolLogo = relatedPool["${type.name}|$normLower"]?.logoUrl
                if (!poolLogo.isNullOrBlank()) return poolLogo
            }
        }
        return null
    }

    fun updateLocaleAndRegion(
        appLanguageTag: String,
        regionPresets: List<ContentRegionPreset>
    ) {
        activeLanguageTag = mapAppLanguageToNuvioTag(appLanguageTag)
        val primaryPreset = regionPresets.firstOrNull() ?: ContentRegionPreset.GLOBAL
        activeRegionCode = mapPresetToIsoRegion(primaryPreset)
    }

    fun isPrimaryCircuitOpen(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < primaryBackoffUntilMs.get()

    fun resolvePrimaryCatalogBaseUrl(enabledAddons: List<ManagedAddon>): String {
        val activeAddons = enabledAddons.filter { it.enabled }
        val nuvioAddon = activeAddons.firstOrNull { addon ->
            addon.manifestUrl.contains(NUVIO_HOST, ignoreCase = true)
        }
        if (nuvioAddon != null) {
            val bareCheck = nuvioAddon.manifestUrl.substringBefore("?").trim().removeSuffix("/")
            val isBareNuvio = bareCheck.equals("$NUVIO_BASE_URL/manifest.json", ignoreCase = true) ||
                bareCheck.equals("http://$NUVIO_HOST/manifest.json", ignoreCase = true) ||
                bareCheck.equals(NUVIO_BASE_URL, ignoreCase = true) ||
                bareCheck.equals("http://$NUVIO_HOST", ignoreCase = true)
            if (!isBareNuvio) {
                return addonTransportBaseUrl(nuvioAddon.manifestUrl).trimEnd('/')
            }
        } else {
            val customPrimary = activeAddons.firstOrNull { addon ->
                val manifest = addon.manifest ?: return@firstOrNull false
                !addon.manifestUrl.contains(NUVIO_HOST, ignoreCase = true) &&
                    manifest.catalogs.any { cat -> cat.extra.any { it.name.equals("search", ignoreCase = true) } } &&
                    manifest.supportsResource("meta", "movie", "") &&
                    manifest.supportsResource("meta", "series", "")
            }
            if (customPrimary != null) {
                return addonTransportBaseUrl(customPrimary.manifestUrl).trimEnd('/')
            }
        }

        val lang = activeLanguageTag
        val region = activeRegionCode
        if (lang != "en-US" || region != "US") {
            val configJson = """{"language":"$lang","region":"$region"}"""
            val encoded = URLEncoder.encode(configJson, "UTF-8").replace("+", "%20")
            return "$NUVIO_BASE_URL/$encoded"
        }
        return NUVIO_BASE_URL
    }

    suspend fun searchPrimaryAddon(
        query: String,
        enabledAddons: List<ManagedAddon>,
        httpGet: suspend (String) -> AddonHttpResult
    ): PrimaryAddonSearchResult {
        val clean = query.trim()
        if (clean.isBlank() || isPrimaryCircuitOpen()) {
            return PrimaryAddonSearchResult(emptyList(), succeeded = false)
        }

        val baseUrl = resolvePrimaryCatalogBaseUrl(enabledAddons).trimEnd('/')
        val (addonName, movieCatId, seriesCatId) = resolvePrimaryAddonMetaDescriptor(enabledAddons, baseUrl)
        val encodedQuery = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")

        val movieUrl = "$baseUrl/catalog/movie/${movieCatId.encodeAddonPathSegment()}/search=$encodedQuery.json"
        val seriesUrl = "$baseUrl/catalog/series/${seriesCatId.encodeAddonPathSegment()}/search=$encodedQuery.json"

        val (movieOutcome, seriesOutcome) = coroutineScope {
            val movieDeferred = async(Dispatchers.IO) { safeHttpGet(movieUrl, httpGet, PRIMARY_SEARCH_TIMEOUT_MS) }
            val seriesDeferred = async(Dispatchers.IO) { safeHttpGet(seriesUrl, httpGet, PRIMARY_SEARCH_TIMEOUT_MS) }
            movieDeferred.await() to seriesDeferred.await()
        }

        val movieOk = movieOutcome.statusCode in 200..299 && movieOutcome.body.isNotBlank()
        val seriesOk = seriesOutcome.statusCode in 200..299 && seriesOutcome.body.isNotBlank()
        val any2xx = movieOutcome.statusCode in 200..299 || seriesOutcome.statusCode in 200..299

        recordCombinedSearchOutcome(any2xx, movieOutcome.statusCode, seriesOutcome.statusCode)

        val movieItems = if (movieOk) {
            HomeCatalogParser.parseCatalog(movieOutcome.body, addonName = addonName, maxItems = 25)
        } else emptyList()
        val seriesItems = if (seriesOk) {
            HomeCatalogParser.parseCatalog(seriesOutcome.body, addonName = addonName, maxItems = 25)
        } else emptyList()

        return PrimaryAddonSearchResult(
            items = interleaveItems(movieItems, seriesItems),
            succeeded = any2xx
        )
    }

    suspend fun fetchPrimaryAddonMeta(
        baseId: String,
        isTv: Boolean,
        enabledAddons: List<ManagedAddon>,
        httpGet: suspend (String) -> AddonHttpResult
    ): MediaDetail? {
        val cleanBaseId = baseId.trim()
            .removePrefix("tmdb:")
            .removePrefix("tmdb/")
            .substringBefore(':')
            .trim()
        if (cleanBaseId.isBlank()) return null

        val typeSegment = if (isTv) "series" else "movie"
        val cacheKey = "$activeLanguageTag:$activeRegionCode:$typeSegment:$cleanBaseId"
        val nowMs = System.currentTimeMillis()
        synchronized(metaCacheLock) {
            val cached = metaCache[cacheKey]
            if (cached != null) {
                if (nowMs - cached.timestampMs <= META_CACHE_TTL_MS) {
                    return cached.detail
                } else {
                    metaCache.remove(cacheKey)
                }
            }
        }

        if (isPrimaryCircuitOpen(nowMs)) return null

        val metaId = when {
            cleanBaseId.startsWith("tt", ignoreCase = true) -> cleanBaseId
            cleanBaseId.all { it.isDigit() } -> "tmdb:$cleanBaseId"
            else -> return null
        }

        val baseUrl = resolvePrimaryCatalogBaseUrl(enabledAddons).trimEnd('/')
        val addonName = resolvePrimaryAddonMetaDescriptor(enabledAddons, baseUrl).first
        val metaUrl = "$baseUrl/meta/$typeSegment/${metaId.encodeAddonPathSegment()}.json"

        val response = safeHttpGet(metaUrl, httpGet, PRIMARY_META_TIMEOUT_MS)
        recordSingleOutcome(response.statusCode)

        if (response.statusCode !in 200..299 || response.body.isBlank()) return null

        val parsed = AddonMetaParser.parseMeta(
            payload = response.body,
            addonName = addonName
        ) ?: return null

        if (parsed.title.isBlank()) return null
        if (parsed.posterUrl.isNullOrBlank() && parsed.backdropUrl.isNullOrBlank()) return null
        if (isTv && parsed.episodes.isEmpty()) return null

        val resolvedImdbId = parsed.imdbId?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: parsed.id.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: cleanBaseId.takeIf { it.startsWith("tt", ignoreCase = true) }

        val preservedId = if (cleanBaseId.all { it.isDigit() }) {
            cleanBaseId
        } else {
            parsed.id.ifBlank { cleanBaseId }
        }

        var detail = parsed.copy(
            id = preservedId,
            imdbId = resolvedImdbId
        )

        if (detail.recommendations.isEmpty()) {
            detail = detail.copy(
                recommendations = buildLocalRelatedItems(detail, limit = 12)
            )
        }

        synchronized(metaCacheLock) {
            metaCache[cacheKey] = CachedMetaEntry(
                timestampMs = System.currentTimeMillis(),
                detail = detail
            )
        }
        if (cleanBaseId.all { it.isDigit() } && !resolvedImdbId.isNullOrBlank()) {
            runCatching {
                com.kuneplay.app.core.util.TmdbBridge.recordIdMapping(cleanBaseId, resolvedImdbId, isTv = isTv)
            }
        }

        val detailLogo = detail.logoUrl
        if (!detailLogo.isNullOrBlank()) {
            recordLogoUrl(cleanBaseId, detailLogo)
            recordLogoUrl(detail.id, detailLogo)
            detail.imdbId?.let { recordLogoUrl(it, detailLogo) }
        }
        return detail
    }

    fun registerCatalogItems(rows: List<CatalogRow>) {
        if (rows.isEmpty()) return
        val logosToRecord = ArrayList<Pair<String, String>>(16)
        synchronized(relatedPoolLock) {
            for (row in rows) {
                for (item in row.items) {
                    putItemIntoPoolLocked(item)
                    val logo = item.logoUrl
                    if (!logo.isNullOrBlank()) {
                        logosToRecord.add(item.id to logo)
                    }
                }
            }
        }
        recordLogoUrls(logosToRecord)
    }

    fun registerMediaItems(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val logosToRecord = ArrayList<Pair<String, String>>(8)
        synchronized(relatedPoolLock) {
            for (item in items) {
                putItemIntoPoolLocked(item)
                val logo = item.logoUrl
                if (!logo.isNullOrBlank()) {
                    logosToRecord.add(item.id to logo)
                }
            }
        }
        recordLogoUrls(logosToRecord)
    }

    fun buildLocalRelatedItems(detail: MediaDetail, limit: Int = 12): List<MediaItem> {
        if (limit <= 0) return emptyList()
        val snapshot = synchronized(relatedPoolLock) {
            relatedPool.values.toList()
        }
        if (snapshot.isEmpty()) return emptyList()

        val cleanDetailId = detail.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").lowercase(Locale.US)
        val cleanImdb = detail.imdbId?.trim()?.lowercase(Locale.US)
        val normDetailTitle = normalizeSearchTitle(detail.title)
        val detailGenres = detail.genres
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotBlank() }
            .toSet()

        val seenTitleYears = HashSet<String>(limit * 2)
        val candidates = ArrayList<ScoredRelatedCandidate>(64)

        for (item in snapshot) {
            if (!isCompatibleMediaType(detail.type, item.type)) continue

            val normItemId = item.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").lowercase(Locale.US)
            if (normItemId == cleanDetailId) continue
            if (cleanImdb != null && normItemId == cleanImdb) continue

            val normTitle = normalizeSearchTitle(item.title)
            if (normTitle.isBlank() || normTitle == normDetailTitle) continue

            val dedupKey = "${item.type.name}|$normTitle|${item.year ?: 0}"
            if (!seenTitleYears.add(dedupKey)) continue

            val itemGenres = item.genres.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }
            val overlap = if (detailGenres.isEmpty() || itemGenres.isEmpty()) {
                0
            } else {
                itemGenres.count { it in detailGenres }
            }
            val ratingNum = item.rating?.toDoubleOrNull() ?: 0.0
            val yearNum = item.year ?: 0

            candidates.add(
                ScoredRelatedCandidate(
                    item = item,
                    genreOverlap = overlap,
                    ratingValue = ratingNum,
                    yearValue = yearNum
                )
            )
        }

        return candidates
            .sortedWith(
                compareByDescending<ScoredRelatedCandidate> { it.genreOverlap }
                    .thenByDescending { it.ratingValue }
                    .thenByDescending { it.yearValue }
            )
            .take(limit)
            .map { it.item }
    }

    fun resetStateForTesting() {
        consecutiveFailures.set(0)
        primaryBackoffUntilMs.set(0L)
        activeLanguageTag = "en-US"
        activeRegionCode = "US"
        synchronized(metaCacheLock) {
            metaCache.clear()
        }
        synchronized(relatedPoolLock) {
            relatedPool.clear()
        }
        synchronized(logoCacheLock) {
            logoCache.clear()
        }
    }

    private fun normalizeMediaIdForCache(rawId: String): String = rawId
        .trim()
        .removePrefix("tmdb:")
        .removePrefix("tmdb/")
        .removePrefix("imdb:")
        .substringBefore(':')
        .trim()

    private fun recordLogoUrl(rawId: String, logoUrl: String) {
        val clean = normalizeMediaIdForCache(rawId).lowercase(Locale.US)
        if (clean.isBlank() || logoUrl.isBlank()) return
        synchronized(logoCacheLock) {
            logoCache[clean] = logoUrl
        }
    }

    private fun recordLogoUrls(pairs: List<Pair<String, String>>) {
        if (pairs.isEmpty()) return
        synchronized(logoCacheLock) {
            for ((rawId, logoUrl) in pairs) {
                val clean = normalizeMediaIdForCache(rawId).lowercase(Locale.US)
                if (clean.isNotBlank() && logoUrl.isNotBlank()) {
                    logoCache[clean] = logoUrl
                }
            }
        }
    }

    private fun putItemIntoPoolLocked(item: MediaItem) {
        if (item.type == MediaType.LIVE_TV) return
        if (item.id.isBlank() || item.title.isBlank()) return
        if (item.posterUrl.isNullOrBlank() && item.backdropUrl.isNullOrBlank()) return

        val normId = item.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").lowercase(Locale.US)
        val key = "${item.type.name}|$normId"
        val existing = relatedPool[key]
        relatedPool[key] = if (existing == null) {
            item
        } else {
            existing.withEnrichment(
                logoUrl = existing.logoUrl ?: item.logoUrl,
                backdropUrl = existing.backdropUrl ?: item.backdropUrl,
                posterUrl = existing.posterUrl ?: item.posterUrl,
                rating = existing.rating ?: item.rating,
                year = existing.year ?: item.year,
                contentRating = existing.contentRating ?: item.contentRating,
                genres = if (existing.genres.size >= item.genres.size) existing.genres else item.genres
            )
        }
    }

    private suspend fun safeHttpGet(
        url: String,
        httpGet: suspend (String) -> AddonHttpResult,
        timeoutMs: Long = PRIMARY_META_TIMEOUT_MS
    ): AddonHttpResult {
        return try {
            withTimeoutOrNull(timeoutMs) {
                httpGet(url)
            } ?: AddonHttpResult(statusCode = 0, body = "")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            AddonHttpResult(statusCode = 0, body = "")
        }
    }

    private fun recordSingleOutcome(statusCode: Int) {
        when {
            statusCode in 200..299 -> {
                consecutiveFailures.set(0)
                primaryBackoffUntilMs.set(0L)
            }
            isImmediateTripStatus(statusCode) -> {
                primaryBackoffUntilMs.set(System.currentTimeMillis() + PRIMARY_BACKOFF_MS)
            }
            statusCode == 404 -> Unit
            else -> {
                if (consecutiveFailures.incrementAndGet() >= 3) {
                    primaryBackoffUntilMs.set(System.currentTimeMillis() + PRIMARY_BACKOFF_MS)
                }
            }
        }
    }

    private fun recordCombinedSearchOutcome(
        any2xx: Boolean,
        movieStatus: Int,
        seriesStatus: Int
    ) {
        when {
            any2xx -> {
                consecutiveFailures.set(0)
                primaryBackoffUntilMs.set(0L)
            }
            isImmediateTripStatus(movieStatus) || isImmediateTripStatus(seriesStatus) -> {
                primaryBackoffUntilMs.set(System.currentTimeMillis() + PRIMARY_BACKOFF_MS)
            }
            movieStatus == 404 && seriesStatus == 404 -> Unit
            else -> {
                if (consecutiveFailures.incrementAndGet() >= 3) {
                    primaryBackoffUntilMs.set(System.currentTimeMillis() + PRIMARY_BACKOFF_MS)
                }
            }
        }
    }

    private fun isImmediateTripStatus(statusCode: Int): Boolean =
        statusCode == 403 || statusCode == 429 || statusCode in 500..599

    private fun resolvePrimaryAddonMetaDescriptor(
        enabledAddons: List<ManagedAddon>,
        resolvedBaseUrl: String
    ): Triple<String, String, String> {
        if (!resolvedBaseUrl.contains(NUVIO_HOST, ignoreCase = true)) {
            val matched = enabledAddons.firstOrNull { addon ->
                addon.enabled && addonTransportBaseUrl(addon.manifestUrl).trimEnd('/').equals(resolvedBaseUrl, ignoreCase = true)
            }
            val manifest = matched?.manifest
            if (manifest != null) {
                val movieCat = manifest.catalogs.firstOrNull { cat ->
                    cat.type.equals("movie", ignoreCase = true) &&
                        cat.extra.any { it.name.equals("search", ignoreCase = true) }
                }?.id ?: "popular-movies"
                val seriesCat = manifest.catalogs.firstOrNull { cat ->
                    (cat.type.equals("series", ignoreCase = true) || cat.type.equals("tv", ignoreCase = true)) &&
                        cat.extra.any { it.name.equals("search", ignoreCase = true) }
                }?.id ?: "popular-series"
                return Triple(matched.displayTitle, movieCat, seriesCat)
            }
        }
        return Triple("Nuvio Catalog", "popular-movies", "popular-series")
    }

    private fun interleaveItems(first: List<MediaItem>, second: List<MediaItem>): List<MediaItem> {
        if (first.isEmpty()) return second
        if (second.isEmpty()) return first
        val maxLen = maxOf(first.size, second.size)
        val merged = ArrayList<MediaItem>(first.size + second.size)
        for (i in 0 until maxLen) {
            if (i < first.size) merged.add(first[i])
            if (i < second.size) merged.add(second[i])
        }
        return merged
    }

    private fun isCompatibleMediaType(targetType: MediaType, candidateType: MediaType): Boolean =
        when (targetType) {
            MediaType.MOVIE -> candidateType == MediaType.MOVIE
            MediaType.TV_SERIES, MediaType.ANIME ->
                candidateType == MediaType.TV_SERIES || candidateType == MediaType.ANIME
            MediaType.LIVE_TV -> candidateType == MediaType.LIVE_TV
        }

    private fun mapAppLanguageToNuvioTag(rawTag: String): String {
        val clean = rawTag.trim().replace('_', '-').lowercase(Locale.US)
        return when {
            clean == "hi" || clean.startsWith("hi-") -> "hi-IN"
            clean == "es" || clean.startsWith("es-") -> "es-ES"
            clean == "pt" || clean == "pt-br" || clean.startsWith("pt-") -> "pt-BR"
            clean == "ar" || clean.startsWith("ar-") -> "ar-SA"
            clean == "fr" || clean.startsWith("fr-") -> "fr-FR"
            clean == "id" || clean == "in" || clean.startsWith("id-") || clean.startsWith("in-") -> "id-ID"
            clean == "tr" || clean.startsWith("tr-") -> "tr-TR"
            else -> "en-US"
        }
    }

    private fun mapPresetToIsoRegion(preset: ContentRegionPreset): String = when (preset) {
        ContentRegionPreset.INDIA_ALL,
        ContentRegionPreset.NORTH_INDIA_HINDI,
        ContentRegionPreset.SOUTH_INDIA_ALL,
        ContentRegionPreset.SOUTH_INDIA_TELUGU,
        ContentRegionPreset.SOUTH_INDIA_TAMIL,
        ContentRegionPreset.SOUTH_INDIA_MALAYALAM,
        ContentRegionPreset.SOUTH_INDIA_KANNADA -> "IN"
        ContentRegionPreset.UNITED_STATES -> "US"
        ContentRegionPreset.UNITED_KINGDOM -> "GB"
        ContentRegionPreset.SOUTH_KOREA -> "KR"
        ContentRegionPreset.JAPAN -> "JP"
        ContentRegionPreset.BRAZIL -> "BR"
        ContentRegionPreset.SPAIN -> "ES"
        ContentRegionPreset.SPANISH_LATAM -> "MX"
        ContentRegionPreset.FRANCE -> "FR"
        ContentRegionPreset.GERMANY -> "DE"
        ContentRegionPreset.ITALY -> "IT"
        ContentRegionPreset.NORDIC -> "SE"
        ContentRegionPreset.TURKEY -> "TR"
        ContentRegionPreset.ARABIC_MENA -> "EG"
        ContentRegionPreset.CHINESE -> "CN"
        ContentRegionPreset.THAILAND -> "TH"
        ContentRegionPreset.INDONESIA -> "ID"
        ContentRegionPreset.GLOBAL -> "US"
    }
}
