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
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

/**
 * Provider native Kotlin untuk sumber Indonesia + global:
 * - MovieBox (film, series, anime & donghua)
 * - AniFam (anime & donghua via API anifam.net)
 * - Otakudesu (anime)
 * - Samehadaku (anime)
 * - Anichin (donghua)
 * - LK21 + Nontondrama (film Indonesia/luar & drama Asia/Barat)
 */
class MovieBoxProvider : UniversalPlugin {
    private val scraper = MovieBoxScraper()

    override val name: String = MovieBoxConstants.PROVIDER_NAME
    override val mainUrl: String = "https://moviebox.ph"
    override val supportedTypes: Set<MediaType> =
        setOf(MediaType.MOVIE, MediaType.TV_SERIES, MediaType.ANIME)

    override suspend fun getHomeCatalog(): List<CatalogRow> = scraper.getHomeCatalog()

    override suspend fun search(query: String): List<MediaItem> {
        val items = scraper.search(query).map { it.copy(provider = name) }
        NativeScrapers.recordSearchResults(name, query, items)
        return items
    }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
        scraper.getDetails(mediaItem)

    override suspend fun getStreamLinks(episodeData: String): StreamResult =
        NativeScrapers.validateStreams(scraper.getStreams(episodeData))
}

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
        NativeScrapers.validateStreams(scraper.getStreams(episodeData))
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
        NativeScrapers.validateStreams(scraper.getStreams(episodeData))
}

object NativeScrapers {
    private data class CachedResult(val timestampMs: Long, val result: StreamResult)
    private data class SearchCacheEntry(val timestampMs: Long, val items: List<Pair<String, MediaItem>>)

    private val streamCache = ConcurrentHashMap<String, CachedResult>()
    private val searchCache = ConcurrentHashMap<String, SearchCacheEntry>()
    private const val STREAM_CACHE_TTL_MS = 5 * 60 * 1000L
    private const val SEARCH_CACHE_TTL_MS = 5 * 60 * 1000L
    private const val TOTAL_RESOLVE_TIMEOUT_MS = 18_000L

    fun createAll(): List<UniversalPlugin> = listOf(
        // Migrated AnyFilm 4.11 backend is primary; legacy native scrapers remain inside
        // the wrappers as fallback when AnyFilm is unavailable or returns nothing.
        AnyFilmMovieBoxProvider(),
        AnyFilmAnifamProvider(),
        AnyFilmCastleProvider(),
        AnyFilmMxPlayerProvider(),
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
        plugin is MovieBoxProvider ||
            plugin is AnifamProvider ||
            plugin is AnyFilmMovieBoxProvider ||
            plugin is AnyFilmAnifamProvider ||
            plugin is AnyFilmCastleProvider ||
            plugin is AnyFilmMxPlayerProvider ||
            plugin is AnimestreamProvider ||
            plugin is Lk21Provider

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
     * Memastikan URL hasil ekstraksi benar-benar media (HLS/DASH/MP4), bukan halaman HTML/404.
     */
    suspend fun validateStreams(result: StreamResult): StreamResult {
        if (result.streams.isEmpty()) return result
        val checked = coroutineScope {
            result.streams.map { stream ->
                async(Dispatchers.IO) {
                    if (!stream.url.startsWith("http://", ignoreCase = true) &&
                        !stream.url.startsWith("https://", ignoreCase = true)
                    ) {
                        return@async stream to true
                    }
                    val probe = withTimeoutOrNull(4_000L) {
                        runCatching { ScraperHttp.probe(stream.url, stream.headers) }.getOrNull()
                    }
                    val ok = probe != null && isValidMediaProbe(probe, stream)
                    android.util.Log.d(
                        "NativeScrapers",
                        "validate url=${stream.url.substringBefore('?').take(120)} code=${probe?.code} " +
                            "mime=${probe?.contentType} final=${probe?.finalUrl?.substringBefore('?')} ok=$ok err=${probe?.error}"
                    )
                    stream to ok
                }
            }.awaitAll()
        }
        return result.copy(streams = checked.filter { it.second }.map { it.first })
    }

    private fun isValidMediaProbe(probe: ScraperProbeResult, stream: StreamSource): Boolean {
        if (probe.code !in 200..299) return false
        val ct = probe.contentType?.lowercase().orEmpty()
        val sample = probe.sample
        val trimmed = sample.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (ct.contains("text/html") ||
            trimmed.startsWith("<!DOCTYPE", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true)
        ) {
            return false
        }
        if (sample.contains("#EXTM3U") || sample.contains("<MPD", ignoreCase = true) ||
            ct.contains("mpegurl") || ct.contains("m3u8") || ct.contains("dash") || ct.contains("mpd")
        ) {
            return true
        }
        if (ct.startsWith("video/") || ct.contains("octet-stream") || ct.contains("matroska") || ct.contains("mp4")) {
            return true
        }
        val path = probe.finalUrl.substringBefore('?').lowercase()
        if (path.endsWith(".m3u8") || path.endsWith(".mp4") || path.endsWith(".mkv") ||
            path.endsWith(".webm") || path.endsWith(".mpd") || path.endsWith(".ts")
        ) {
            return true
        }
        if (sample.length >= 8 && sample.substring(4, 8) == "ftyp") return true
        if (sample.isNotEmpty() && sample[0].code == 0x47) return true
        return stream.isM3u8 && sample.isNotEmpty()
    }

    /**
     * Resolver cepat: semua sumber berlomba secara paralel (direct slug + cache + search)
     * dan hasil pertama yang berhasil langsung dipakai.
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
        val searchQueries = buildSearchQueries(titles)

        val providers = createAll()
        val requestedType = mediaType?.lowercase().orEmpty()
        val wantsSeries = requestedType == "tv" || requestedType == "series" || requestedType == "anime" ||
            (episode != null && episode > 0)
        val isCjkTitle = cleanTitle.any { ch ->
            ch in '\u4e00'..'\u9fff' || ch in '\u3040'..'\u30ff' || ch in '\uac00'..'\ud7af'
        }

        val resultChannel = Channel<StreamResult>(Channel.UNLIMITED)
        val jobs = mutableListOf<Job>()

        // A) Direct slug: tebak URL halaman detail tanpa search.
        val slug = titles.asSequence().map { slugify(it) }.firstOrNull { it.isNotBlank() }.orEmpty()
        if (slug.isNotBlank()) {
            for (provider in providers) {
                val urls = directUrls(provider, slug, year).take(2)
                for (url in urls) {
                    jobs += launch(Dispatchers.IO) {
                        val detail = fetchDirectDetail(provider, url, cleanTitle, year, titles, isCjkTitle)
                            ?: return@launch
                        val streams = runCatching {
                            withTimeoutOrNull(10_000L) {
                                resolveEpisodeStreams(provider, detail, season, episode, wantsSeries)
                            }
                        }.getOrNull().orEmpty()
                        if (streams.isNotEmpty()) {
                            resultChannel.send(StreamResult(streams = streams.distinctBy { it.url }.take(6)))
                        }
                    }
                }
            }
        }

        // B) Cache hasil search yang sudah pernah dijalankan di layar Search.
        val now = System.currentTimeMillis()
        val cachedCandidates = titles.flatMap { raw ->
            val entry = searchCache[MatchScorer.normalize(raw)]
            if (entry != null && now - entry.timestampMs <= SEARCH_CACHE_TTL_MS) entry.items else emptyList()
        }.distinctBy { (providerName, item) -> "$providerName|${item.url}" }
        if (cachedCandidates.isNotEmpty()) {
            jobs += launch(Dispatchers.IO) {
                val pairs = cachedCandidates.mapNotNull { (providerName, item) ->
                    val provider = providers.firstOrNull { it.name.equals(providerName, ignoreCase = true) }
                        ?: return@mapNotNull null
                    provider to item
                }
                val streams = resolveFromItems(providers, pairs, titles, year, wantsSeries, season, episode, isCjkTitle)
                if (streams.isNotEmpty()) {
                    resultChannel.send(StreamResult(streams = streams.distinctBy { it.url }.take(6)))
                }
            }
        }

        // C) Search paralel per provider: yang tercepat berhasil langsung menang.
        for (provider in providers) {
            jobs += launch(Dispatchers.IO) {
                val maxQueries = if (provider.name.equals("LK21", ignoreCase = true)) 5 else 3
                var found: List<MediaItem> = emptyList()
                for (query in searchQueries.take(maxQueries)) {
                    val items = withTimeoutOrNull(9_000L) {
                        runCatching { provider.search(query) }.getOrDefault(emptyList())
                    }.orEmpty()
                    if (items.isNotEmpty()) {
                        found = items
                        break
                    }
                }
                if (found.isEmpty()) return@launch
                val allowCjkTrust = isCjkTitle && provider.name.equals("Anichin", ignoreCase = true)
                val ranked = rankItems(found, titles, year, wantsSeries, allowCjkTrust)
                for ((item, _) in ranked.take(2)) {
                    val detail = runCatching {
                        withTimeoutOrNull(8_000L) { provider.getDetails(item) }
                    }.getOrNull() ?: continue
                    val streams = runCatching {
                        withTimeoutOrNull(10_000L) {
                            resolveEpisodeStreams(provider, detail, season, episode, wantsSeries)
                        }
                    }.getOrNull().orEmpty()
                    if (streams.isNotEmpty()) {
                        resultChannel.send(
                            StreamResult(
                                streams = streams.map { it.copy(addonName = it.addonName ?: provider.name) }
                                    .distinctBy { it.url }
                                    .take(6)
                            )
                        )
                        return@launch
                    }
                }
            }
        }

        val result = withTimeoutOrNull(TOTAL_RESOLVE_TIMEOUT_MS) { resultChannel.receive() }
        jobs.forEach { it.cancel() }
        resultChannel.close()

        val finalResult = result ?: StreamResult(streams = emptyList())
        if (finalResult.streams.isNotEmpty()) {
            streamCache[cacheKey] = CachedResult(System.currentTimeMillis(), finalResult)
        }
        finalResult
    }

    private fun buildSearchQueries(titles: List<String>): List<String> {
        val derived = mutableListOf<String>()
        for (raw in titles) {
            val t = raw.trim()
            if (t.isBlank()) continue
            t.substringBefore(":").trim().takeIf { it.length >= 3 && it != t }?.let(derived::add)
            t.substringBefore(" - ").trim().takeIf { it.length >= 3 && it != t }?.let(derived::add)
        }
        val all = (derived + titles).map { it.trim() }.filter { it.length >= 2 }.distinct()
        val latin = all.filter { s -> s.any { (it in 'a'..'z') || (it in 'A'..'Z') } }
        return (latin + all.filterNot { it in latin }).distinct()
    }

    private suspend fun fetchDirectDetail(
        provider: UniversalPlugin,
        url: String,
        cleanTitle: String,
        year: Int?,
        titles: List<String>,
        isCjkTitle: Boolean
    ): MediaDetail? {
        return runCatching {
            withTimeoutOrNull(8_000L) {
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
                if (detail.episodes.isEmpty()) return@withTimeoutOrNull null
                if (detail.url.trimEnd('/').equals(provider.mainUrl.trimEnd('/'), ignoreCase = true)) {
                    return@withTimeoutOrNull null
                }
                val detailNorm = MatchScorer.normalize(detail.title)
                val titleMatches = titles.any { raw ->
                    val norm = MatchScorer.normalize(raw)
                    norm.isNotBlank() && titlesMatch(norm, detailNorm)
                }
                if (!titleMatches && !(isCjkTitle && provider.name.equals("Anichin", ignoreCase = true))) {
                    return@withTimeoutOrNull null
                }
                detail
            }
        }.getOrNull()
    }

    private suspend fun resolveFromItems(
        providers: List<UniversalPlugin>,
        pairs: List<Pair<UniversalPlugin, MediaItem>>,
        titles: List<String>,
        year: Int?,
        wantsSeries: Boolean,
        season: Int?,
        episode: Int?,
        isCjkTitle: Boolean
    ): List<StreamSource> {
        // Cached search results: hanya percaya jika judul benar-benar cocok.
        val candidates = pairs.mapNotNull { (provider, item) ->
            val allowCjkTrust = isCjkTitle && provider.name.equals("Anichin", ignoreCase = true)
            val score = scoreItem(item, titles, year, wantsSeries, allowCjkTrust) ?: return@mapNotNull null
            Triple(provider, item, score)
        }.sortedByDescending { it.third }
        for ((provider, item, _) in candidates.take(3)) {
            val detail = runCatching {
                withTimeoutOrNull(8_000L) { provider.getDetails(item) }
            }.getOrNull() ?: continue
            val streams = runCatching {
                withTimeoutOrNull(10_000L) {
                    resolveEpisodeStreams(provider, detail, season, episode, wantsSeries)
                }
            }.getOrNull().orEmpty()
            if (streams.isNotEmpty()) return streams
        }
        return emptyList()
    }

    private fun rankItems(
        items: List<MediaItem>,
        titles: List<String>,
        year: Int?,
        wantsSeries: Boolean,
        allowCjkTrust: Boolean
    ): List<Pair<MediaItem, Double>> {
        val ordered = if (wantsSeries) {
            items.sortedWith(
                compareBy(
                    { if (it.title.contains("movie", ignoreCase = true)) 1 else 0 },
                    { it.title.length }
                )
            )
        } else items
        return ordered.mapNotNull { item ->
            val score = scoreItem(item, titles, year, wantsSeries, allowCjkTrust) ?: return@mapNotNull null
            item to score
        }.sortedByDescending { it.second }
    }

    private fun scoreItem(
        item: MediaItem,
        titles: List<String>,
        year: Int?,
        wantsSeries: Boolean,
        allowCjkTrust: Boolean
    ): Double? {
        val normTitle = MatchScorer.normalize(item.title)
        val titleScore = titles.map { MatchScorer.normalize(it) }.filter { it.isNotBlank() }.maxOfOrNull { normQuery ->
            when {
                normTitle == normQuery -> 1.0
                normTitle.contains(normQuery) || normQuery.contains(normTitle) -> 0.94
                else -> tokenOverlapScore(normQuery, normTitle)
            }
        } ?: 0.0
        if (titleScore < 0.80 && !allowCjkTrust) return null
        var score = titleScore
        if (year != null && item.year != null) {
            score += when {
                item.year == year -> 0.04
                kotlin.math.abs(item.year - year) <= 1 -> 0.01
                else -> -0.15
            }
        }
        if (wantsSeries && item.title.contains("movie", ignoreCase = true)) score -= 0.10
        return score
    }

    private fun titlesMatch(normQuery: String, normCandidate: String): Boolean {
        if (normQuery.isBlank() || normCandidate.isBlank()) return false
        if (normQuery == normCandidate) return true
        if (normQuery.length >= 3 && normCandidate.length >= 3 &&
            (normCandidate.contains(normQuery) || normQuery.contains(normCandidate))
        ) {
            return true
        }
        return tokenOverlapScore(normQuery, normCandidate) >= 0.80
    }

    private fun tokenOverlapScore(normQuery: String, normCandidate: String): Double {
        val queryTokens = normQuery.split(' ').filter { it.length >= 2 }.toSet()
        if (queryTokens.isEmpty()) return 0.0
        val candidateTokens = normCandidate.split(' ').filter { it.length >= 2 }.toSet()
        val overlap = queryTokens.count { it in candidateTokens }
        val ratio = overlap.toDouble() / queryTokens.size.toDouble()
        val extraTokens = (candidateTokens.size - overlap).coerceAtLeast(0)
        return if (ratio >= 0.75 && extraTokens <= queryTokens.size + 2) 0.82 else ratio * 0.7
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
        year: Int?
    ): List<String> {
        val base = provider.mainUrl.trimEnd('/')
        return when (provider.name) {
            "Otakudesu", "Samehadaku" -> listOf("$base/anime/$slug/")
            "Anichin" -> listOf("$base/$slug/", "https://anichin.my/$slug/")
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
