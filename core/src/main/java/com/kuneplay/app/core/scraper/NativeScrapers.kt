package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.matcher.MatchScorer
import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.StreamSource
import com.kuneplay.app.core.model.UniversalPlugin
import com.kuneplay.app.core.registry.PluginRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Provider native Kotlin untuk sumber Indonesia:
 * - Otakudesu (anime)
 * - Samehadaku (anime)
 * - Anichin (donghua)
 * - LK21 + Nontondrama (film Indonesia/luar & drama Asia/Barat)
 */
class AnimestreamProvider(
    override val name: String,
    override val mainUrl: String,
    override val supportedTypes: Set<MediaType>,
    private val defaultType: MediaType = MediaType.ANIME
) : UniversalPlugin {
    private val scraper = AnimestreamScraper(
        providerName = name,
        baseUrl = mainUrl,
        defaultType = defaultType
    )

    override suspend fun getHomeCatalog(): List<CatalogRow> = scraper.getHomeCatalog()

    override suspend fun search(query: String): List<MediaItem> {
        val items = scraper.search(query).map { it.copy(provider = name) }
        NativeScrapers.recordSearchResults(name, query, items)
        return items
    }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
        scraper.getDetails(mediaItem)

    override suspend fun getStreamLinks(episodeData: String): StreamResult =
        scraper.getStreams(episodeData)
}

class Lk21Provider : UniversalPlugin {
    private val scraper = Lk21Scraper()

    override val name: String = "LK21"
    override val mainUrl: String = Lk21Scraper.LK_BASE
    override val supportedTypes: Set<MediaType> = setOf(MediaType.MOVIE, MediaType.TV_SERIES)

    override suspend fun getHomeCatalog(): List<CatalogRow> = scraper.getHomeCatalog()

    override suspend fun search(query: String): List<MediaItem> {
        val items = scraper.search(query).map { it.copy(provider = name) }
        NativeScrapers.recordSearchResults(name, query, items)
        return items
    }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
        scraper.getDetails(mediaItem)

    override suspend fun getStreamLinks(episodeData: String): StreamResult =
        scraper.getStreams(episodeData)
}

object NativeScrapers {
    private data class CachedResult(val timestampMs: Long, val result: StreamResult)
    private data class SearchCacheEntry(val timestampMs: Long, val items: List<Pair<String, MediaItem>>)

    private val streamCache = ConcurrentHashMap<String, CachedResult>()
    private val searchCache = ConcurrentHashMap<String, SearchCacheEntry>()
    private const val STREAM_CACHE_TTL_MS = 5 * 60 * 1000L
    private const val SEARCH_CACHE_TTL_MS = 5 * 60 * 1000L

    fun createAll(): List<UniversalPlugin> = listOf(
        AnimestreamProvider(
            name = "Otakudesu",
            mainUrl = "https://otakudesu.li",
            supportedTypes = setOf(MediaType.ANIME),
            defaultType = MediaType.ANIME
        ),
        AnimestreamProvider(
            name = "Samehadaku",
            mainUrl = "https://samehadaku.li",
            supportedTypes = setOf(MediaType.ANIME),
            defaultType = MediaType.ANIME
        ),
        AnimestreamProvider(
            name = "Anichin",
            mainUrl = "https://anichin.moe",
            supportedTypes = setOf(MediaType.ANIME, MediaType.TV_SERIES),
            defaultType = MediaType.ANIME
        ),
        Lk21Provider()
    )

    fun registerAll(registry: PluginRegistry = PluginRegistry.Default) {
        createAll().forEach { registry.registerPlugin(it) }
    }

    fun isNative(plugin: UniversalPlugin?): Boolean =
        plugin is AnimestreamProvider || plugin is Lk21Provider

    fun recordSearchResults(providerName: String, query: String, items: List<MediaItem>) {
        if (items.isEmpty()) return
        val key = MatchScorer.normalize(query)
        if (key.isBlank()) return
        searchCache[key] = SearchCacheEntry(
            timestampMs = System.currentTimeMillis(),
            items = items.map { providerName to it }
        )
    }

    /**
     * Mencari stream langsung dari provider native berdasarkan judul + season/episode.
     * Strategi cepat: cache hasil search -> tebak URL slug langsung -> baru fallback search.
     */
    suspend fun resolveStreamsByTitle(
        title: String,
        year: Int? = null,
        mediaType: String? = null,
        season: Int? = null,
        episode: Int? = null,
        alternativeTitles: List<String> = emptyList(),
        originalLanguage: String? = null
    ): StreamResult = coroutineScope {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return@coroutineScope StreamResult(streams = emptyList())
        val cacheKey = "$cleanTitle|$year|$mediaType|$season|$episode"
        streamCache[cacheKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.timestampMs <= STREAM_CACHE_TTL_MS) {
                return@coroutineScope cached.result
            }
        }

        val titles = buildList {
            add(cleanTitle)
            alternativeTitles.map { it.trim() }.filter { it.isNotBlank() }.forEach(::add)
            cleanTitle.substringBefore(":").trim().takeIf { it.length >= 3 && it != cleanTitle }?.let(::add)
            cleanTitle.substringBefore(" - ").trim().takeIf { it.length >= 3 && it != cleanTitle }?.let(::add)
        }.distinct()

        val providers = createAll()
        val requestedType = mediaType?.lowercase().orEmpty()
        val wantsSeries = requestedType == "tv" || requestedType == "series" || requestedType == "anime" ||
            (episode != null && episode > 0)
        val isCjkTitle = cleanTitle.any { ch ->
            ch in '\u4e00'..'\u9fff' || ch in '\u3040'..'\u30ff' || ch in '\uac00'..'\ud7af'
        }

        // 1) Coba URL slug langsung (tanpa search yang lambat).
        val slugCandidates = providers.flatMap { provider ->
            val slug = titles.asSequence()
                .map { slugify(it) }
                .firstOrNull { it.isNotBlank() }
                .orEmpty()
            if (slug.isBlank()) {
                emptyList()
            } else {
                directUrls(provider, slug, year, titles).map { provider to it }
            }
        }
        if (slugCandidates.isNotEmpty()) {
            val directResults = slugCandidates.map { (provider, url) ->
                async(Dispatchers.IO) {
                    runCatching {
                        withTimeoutOrNull(3_500L) {
                            val item = MediaItem(
                                id = url,
                                title = cleanTitle,
                                url = url,
                                posterUrl = null,
                                type = provider.supportedTypes.firstOrNull() ?: MediaType.MOVIE,
                                year = year,
                                provider = provider.name
                            )
                            val detail = provider.getDetails(item)
                            if (detail.episodes.isEmpty()) return@withTimeoutOrNull emptyList<StreamSource>()
                            val detailNorm = MatchScorer.normalize(detail.title)
                            val titleMatches = titles.any { raw ->
                                val norm = MatchScorer.normalize(raw)
                                norm.isNotBlank() && (
                                    detailNorm == norm ||
                                        detailNorm.contains(norm) ||
                                        norm.contains(detailNorm) ||
                                        MatchScorer.jaroWinkler(norm, detailNorm) >= 0.55
                                    )
                            }
                            if (!titleMatches && !isCjkTitle) return@withTimeoutOrNull emptyList<StreamSource>()
                            resolveEpisodeStreams(provider, detail, season, episode, wantsSeries)
                        }
                    }.getOrNull().orEmpty()
                }
            }.awaitAll()
            val directStreams = directResults.flatten().distinctBy { it.url }
            if (directStreams.isNotEmpty()) {
                val result = StreamResult(streams = directStreams.take(6))
                streamCache[cacheKey] = CachedResult(System.currentTimeMillis(), result)
                return@coroutineScope result
            }
        }

        // 2) Pakai cache hasil search yang sebelumnya sudah dijalankan di layar Search.
        val now = System.currentTimeMillis()
        val cachedCandidates = titles.flatMap { raw ->
            val key = MatchScorer.normalize(raw)
            val entry = searchCache[key]
            if (entry != null && now - entry.timestampMs <= SEARCH_CACHE_TTL_MS) entry.items else emptyList()
        }.distinctBy { (providerName, item) -> "$providerName|${item.url}" }

        // 3) Fallback jaringan: search paralel dengan timeout pendek.
        val searchResults: List<Pair<String, List<MediaItem>>> = if (cachedCandidates.isNotEmpty()) {
            emptyList()
        } else {
            providers.map { provider ->
                async(Dispatchers.IO) {
                    var found: List<MediaItem> = emptyList()
                    for (query in titles) {
                        val items = withTimeoutOrNull(9_000L) {
                            runCatching { provider.search(query) }.getOrDefault(emptyList())
                        }.orEmpty()
                        if (items.isNotEmpty()) {
                            found = items
                            break
                        }
                    }
                    provider.name to found
                }
            }.awaitAll()
        }

        val providerNamePool = cachedCandidates.map { it.first } + searchResults.map { it.first }
        val candidatePairs = buildList {
            cachedCandidates.forEach { add(it) }
            searchResults.forEach { (providerName, items) ->
                val sorted = if (wantsSeries) {
                    items.sortedWith(
                        compareBy(
                            { if (it.title.contains("movie", ignoreCase = true)) 1 else 0 },
                            { it.title.length }
                        )
                    )
                } else items
                sorted.take(3).forEach { add(providerName to it) }
            }
        }.distinctBy { (providerName, item) -> "$providerName|${item.url}" }

        val normQueryTitles = titles.map { MatchScorer.normalize(it) }.filter { it.isNotBlank() }
        val candidates = candidatePairs.mapNotNull { (providerName, item) ->
            val provider = providers.firstOrNull { it.name.equals(providerName, ignoreCase = true) }
                ?: return@mapNotNull null
            val normTitle = MatchScorer.normalize(item.title)
            val score = normQueryTitles.maxOfOrNull { normQuery ->
                when {
                    normTitle == normQuery -> 1.0
                    normTitle.contains(normQuery) || normQuery.contains(normTitle) -> 0.94
                    else -> MatchScorer.jaroWinkler(normQuery, normTitle)
                }
            } ?: 0.0
            val accepted = score >= 0.72 || isCjkTitle
            if (!accepted) return@mapNotNull null
            val yearAdjust = if (year != null && item.year != null && kotlin.math.abs(item.year - year) > 1) -0.15 else 0.0
            Triple(provider, item, score + yearAdjust)
        }.sortedByDescending { it.third }

        val resolvedLists = candidates.take(2).map { (provider, item, _) ->
            async(Dispatchers.IO) {
                runCatching {
                    withTimeoutOrNull(10_000L) {
                        val detail = provider.getDetails(item)
                        resolveEpisodeStreams(provider, detail, season, episode, wantsSeries)
                    }
                }.getOrNull().orEmpty().map { it.copy(addonName = it.addonName ?: provider.name) }
            }
        }.awaitAll()

        val streams = resolvedLists.flatten().distinctBy { it.url }.take(6)
        val finalResult = StreamResult(streams = streams)
        if (finalResult.streams.isNotEmpty()) {
            streamCache[cacheKey] = CachedResult(System.currentTimeMillis(), finalResult)
        }
        finalResult
    }

    private suspend fun resolveEpisodeStreams(
        provider: UniversalPlugin,
        detail: MediaDetail,
        season: Int?,
        episode: Int?,
        wantsSeries: Boolean
    ): List<StreamSource> {
        if (wantsSeries && detail.episodes.size <= 1 &&
            detail.title.contains("movie", ignoreCase = true)
        ) {
            return emptyList()
        }
        val targetSeason = season?.takeIf { it > 0 }
        val targetEpisode = episode?.takeIf { it > 0 }
        val target = if (targetEpisode != null) {
            detail.episodes.firstOrNull { ep ->
                ep.episodeNumber == targetEpisode &&
                    (targetSeason == null || ep.seasonNumber == targetSeason || ep.seasonNumber <= 0)
            } ?: detail.episodes.firstOrNull { it.episodeNumber == targetEpisode }
        } else {
            detail.episodes.firstOrNull()
        }
        if (target == null) return emptyList()
        return provider.getStreamLinks(target.data).streams
    }

    private fun slugify(text: String): String {
        val slug = text.lowercase()
            .replace(Regex("""[^a-z0-9]+"""), "-")
            .trim('-')
        if (slug.length < 3 || slug.none { it in 'a'..'z' }) return ""
        return slug
    }

    private fun directUrls(
        provider: UniversalPlugin,
        slug: String,
        year: Int?,
        titles: List<String>
    ): List<String> {
        val base = provider.mainUrl.trimEnd('/')
        return when (provider.name) {
            "Otakudesu", "Samehadaku" -> listOf("$base/anime/$slug/")
            "Anichin" -> listOf("$base/$slug/")
            "LK21" -> {
                val out = linkedSetOf<String>()
                val slugs = linkedSetOf(slug)
                if (slug.startsWith("the-")) slugs.add(slug.removePrefix("the-"))
                if (year != null && !slug.endsWith("-$year")) slugs.add("$slug-$year")
                for (s in slugs) {
                    out.add("${Lk21Scraper.LK_BASE}/$s")
                    out.add("${Lk21Scraper.DRAMA_BASE}/$s")
                }
                out.toList()
            }
            else -> emptyList()
        }
    }
}
