package com.kuneplay.app.core.scraper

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

    override suspend fun search(query: String): List<MediaItem> =
        scraper.search(query).map { it.copy(provider = name) }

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

    override suspend fun search(query: String): List<MediaItem> =
        scraper.search(query).map { it.copy(provider = name) }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
        scraper.getDetails(mediaItem)

    override suspend fun getStreamLinks(episodeData: String): StreamResult =
        scraper.getStreams(episodeData)
}

object NativeScrapers {
    private data class CachedResult(val timestampMs: Long, val result: StreamResult)
    private val streamCache = java.util.concurrent.ConcurrentHashMap<String, CachedResult>()
    private const val STREAM_CACHE_TTL_MS = 5 * 60 * 1000L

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

    /**
     * Mencari stream langsung dari provider native berdasarkan judul + season/episode.
     * Dipakai saat user memutar item dari katalog TMDB (tanpa plugin JS).
     */
    suspend fun resolveStreamsByTitle(
        title: String,
        year: Int? = null,
        mediaType: String? = null,
        season: Int? = null,
        episode: Int? = null
    ): StreamResult = coroutineScope {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return@coroutineScope StreamResult(streams = emptyList())
        val cacheKey = "$cleanTitle|$year|$mediaType|$season|$episode"
        val cached = streamCache[cacheKey]
        if (cached != null && System.currentTimeMillis() - cached.timestampMs <= STREAM_CACHE_TTL_MS) {
            return@coroutineScope cached.result
        }
        val variants = buildList {
            add(cleanTitle)
            cleanTitle.substringBefore(":").trim().takeIf { it.length >= 3 && it != cleanTitle }?.let(::add)
            cleanTitle.substringBefore(" - ").trim().takeIf { it.length >= 3 && it != cleanTitle }?.let(::add)
        }.distinct()

        val providers = createAll()
        val searchResults = providers.map { provider ->
            async(Dispatchers.IO) {
                var found: List<MediaItem> = emptyList()
                for (query in variants) {
                    val items = withTimeoutOrNull(4_500L) {
                        runCatching { provider.search(query) }.getOrDefault(emptyList())
                    }.orEmpty()
                    if (items.isNotEmpty()) {
                        found = items
                        break
                    }
                }
                provider to found
            }
        }.awaitAll()

        val typePenalty = { item: MediaItem ->
            val requested = mediaType?.lowercase().orEmpty()
            val compatible = when {
                requested.isBlank() -> 0.0
                requested == "anime" && item.type == MediaType.ANIME -> 0.0
                (requested == "tv" || requested == "series") && (item.type == MediaType.TV_SERIES || item.type == MediaType.ANIME) -> 0.0
                requested == "movie" && item.type == MediaType.MOVIE -> 0.0
                item.type == MediaType.ANIME || requested == "anime" -> -0.05
                else -> -0.10
            }
            compatible
        }

        val normQuery = com.kuneplay.app.core.matcher.MatchScorer.normalize(cleanTitle)
        val candidates = searchResults.mapNotNull { (provider, items) ->
            val best = items.maxByOrNull { item ->
                val normTitle = com.kuneplay.app.core.matcher.MatchScorer.normalize(item.title)
                val base = when {
                    normTitle == normQuery -> 1.0
                    normTitle.contains(normQuery) || normQuery.contains(normTitle) -> 0.94
                    else -> com.kuneplay.app.core.matcher.MatchScorer.jaroWinkler(normQuery, normTitle)
                }
                val yearBonus = if (year != null && item.year != null) {
                    if (item.year == year) 0.04 else if (kotlin.math.abs(item.year - year) <= 1) 0.01 else -0.08
                } else 0.0
                base + yearBonus + typePenalty(item)
            } ?: return@mapNotNull null
            val normTitle = com.kuneplay.app.core.matcher.MatchScorer.normalize(best.title)
            val score = when {
                normTitle == normQuery -> 1.0
                normTitle.contains(normQuery) || normQuery.contains(normTitle) -> 0.94
                else -> com.kuneplay.app.core.matcher.MatchScorer.jaroWinkler(normQuery, normTitle)
            } + typePenalty(best)
            if (score < 0.72) null else Triple(provider, best, score)
        }.sortedByDescending { it.third }

        val streams = mutableListOf<StreamSource>()
        val resolvedLists = candidates.take(2).map { (provider, item, _) ->
            async(Dispatchers.IO) {
                val result = runCatching {
                    withTimeoutOrNull(10_000L) {
                        val detail = provider.getDetails(item)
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
                        if (target == null) emptyList() else provider.getStreamLinks(target.data).streams
                    }
                }.getOrNull().orEmpty()
                result.map { it.copy(addonName = it.addonName ?: provider.name) }
            }
        }.awaitAll()
        resolvedLists.forEach { list ->
            if (streams.size < 6) streams.addAll(list.take(6 - streams.size))
        }
        val finalResult = StreamResult(streams = streams.distinctBy { it.url })
        if (finalResult.streams.isNotEmpty()) {
            streamCache[cacheKey] = CachedResult(System.currentTimeMillis(), finalResult)
        }
        finalResult
    }
}
