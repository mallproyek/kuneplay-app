package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.model.AudioReleaseType
import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamContainer
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import org.jsoup.Jsoup
import java.net.URI
import java.net.URLEncoder

internal object Lk21Parser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val hostRegex = Regex("var host\\s*=\\s*\"([^\"]+)\"")
    private val idRegex = Regex("var id\\s*=\\s*\"([^\"]+)\"")
    private val yearRegex = Regex("""\((19|20)\d{2}\)""")

    fun parseSearchApiBase(html: String): String? {
        val doc = Jsoup.parse(html)
        return doc.selectFirst("[data-search_url]")
            ?.attr("data-search_url")
            ?.trim()
            ?.takeIf { it.startsWith("http") }
    }

    fun parseSearchResponse(body: String, providerName: String): List<MediaItem> {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val data = root["data"] as? JsonArray ?: return emptyList()
        return data.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val title = obj.string("title")?.trim().orEmpty()
            val slug = obj.string("slug")?.trim().orEmpty()
            if (title.isBlank() || slug.isBlank()) return@mapNotNull null
            val rawType = obj.string("type").orEmpty()
            val isSeries = rawType.equals("series", ignoreCase = true)
            val base = if (isSeries) Lk21Scraper.DRAMA_BASE else Lk21Scraper.LK_BASE
            val url = "$base/$slug"
            val posterName = obj.string("poster")?.trim().orEmpty()
            val poster = posterName.takeIf { it.isNotBlank() }?.let {
                if (it.startsWith("http")) it else "https://poster.assetsy.de/wp-content/uploads/$it"
            }
            MediaItem(
                id = url,
                title = title,
                url = url,
                posterUrl = poster,
                type = if (isSeries) MediaType.TV_SERIES else MediaType.MOVIE,
                year = obj.int("year"),
                provider = providerName
            )
        }.distinctBy { it.url }
    }

    fun parseDramaEpisodes(jsonText: String, baseUrl: String): List<EpisodeItem> {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return emptyList()
        val out = mutableListOf<EpisodeItem>()
        for ((seasonKey, seasonElement) in root) {
            val episodes = seasonElement as? JsonArray ?: continue
            for (element in episodes) {
                val obj = element as? JsonObject ?: continue
                val slug = obj.string("slug")?.trim().orEmpty()
                if (slug.isBlank()) continue
                val seasonNumber = obj.int("s") ?: seasonKey.toIntOrNull() ?: 1
                val episodeNumber = obj.int("episode_no") ?: continue
                val title = obj.string("title")?.trim().orEmpty().ifBlank { "Episode $episodeNumber" }
                out.add(
                    EpisodeItem(
                        id = slug,
                        title = title,
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber,
                        data = "${baseUrl.trimEnd('/')}/$slug",
                        audioType = AudioReleaseType.SUB
                    )
                )
            }
        }
        return out.distinctBy { it.data }
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }

    fun parseVideoNodeServers(html: String, pageUrl: String): List<Pair<String, String>> {
        val doc = Jsoup.parse(html, pageUrl)
        val out = mutableListOf<Pair<String, String>>()
        for (element in doc.select("[data-server][data-url]")) {
            val rawUrl = element.attr("data-url").trim()
            if (rawUrl.isBlank()) continue
            val absolute = when {
                rawUrl.startsWith("http://") || rawUrl.startsWith("https://") -> rawUrl
                rawUrl.startsWith("//") -> "https:$rawUrl"
                else -> rawUrl
            }
            if (!absolute.contains("videonode.de/iframe3/", ignoreCase = true)) continue
            val server = element.attr("data-server").trim().ifBlank { "server" }
            out.add(server to absolute)
        }
        return out.distinctBy { it.second }
    }

    fun parseVideonodeParams(html: String): Pair<String, String>? {
        val host = hostRegex.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val id = idRegex.find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        if (host.isBlank() || id.isBlank()) return null
        return host to id
    }

    fun parseJsonStringField(body: String, field: String): String? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        return (root[field] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
    }

    fun parseSeasonData(html: String): String? {
        val doc = Jsoup.parse(html)
        val script = doc.selectFirst("script#season-data") ?: return null
        return script.data().ifBlank { script.html() }.trim().takeIf { it.isNotBlank() }
    }

    fun parseYear(title: String): Int? = yearRegex.find(title)?.value?.filter { it.isDigit() }?.toIntOrNull()

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull
}

internal class Lk21Scraper(
    private val providerName: String = "LK21"
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun getHomeCatalog(): List<CatalogRow> = emptyList()

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val searchPage = runCatching { ScraperHttp.get("$LK_BASE/search?s=$encoded") }.getOrNull()
        val apiBase = searchPage?.body?.let { Lk21Parser.parseSearchApiBase(it) }
            ?: "https://gudangvape.com/"
        val response = ScraperHttp.get(
            url = "${apiBase.trimEnd('/')}/search.php?s=$encoded&page=1",
            referer = "$LK_BASE/",
            extraHeaders = mapOf("Accept" to "application/json")
        )
        Lk21Parser.parseSearchResponse(response.body, providerName)
    }

    suspend fun getDetails(mediaItem: MediaItem): MediaDetail = withContext(Dispatchers.IO) {
        val pageUrl = mediaItem.url.ifBlank { mediaItem.id }
        val response = ScraperHttp.get(pageUrl)
        val doc = Jsoup.parse(response.body, response.finalUrl)

        val title = doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim().orEmpty()
            .ifBlank { doc.title().substringBefore(" | ").substringBefore(" - ").trim() }
            .ifBlank { mediaItem.title }
        val poster = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: mediaItem.posterUrl
        val synopsis = doc.selectFirst(".synopsis")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim()?.takeIf { it.isNotBlank() }
        val year = Lk21Parser.parseYear(title) ?: mediaItem.year

        val seasonData = Lk21Parser.parseSeasonData(response.body)
        val episodes = if (!seasonData.isNullOrBlank()) {
            Lk21Parser.parseDramaEpisodes(seasonData, DRAMA_BASE)
        } else {
            listOf(
                EpisodeItem(
                    id = pageUrl,
                    title = title,
                    seasonNumber = 0,
                    episodeNumber = 1,
                    data = pageUrl,
                    audioType = AudioReleaseType.SUB
                )
            )
        }
        val detailType = if (!seasonData.isNullOrBlank()) MediaType.TV_SERIES else mediaItem.type

        MediaDetail(
            id = mediaItem.id,
            title = title,
            url = response.finalUrl,
            posterUrl = poster,
            backdropUrl = poster,
            type = detailType,
            year = year,
            synopsis = synopsis,
            episodes = episodes,
            provider = providerName
        )
    }

    suspend fun getStreams(episodeData: String): StreamResult = withContext(Dispatchers.IO) {
        val pageUrl = episodeData.trim()
        if (pageUrl.isBlank()) return@withContext StreamResult(streams = emptyList())
        val response = ScraperHttp.get(pageUrl)
        val streams = mutableListOf<StreamSource>()

        val parsedServers = Lk21Parser.parseVideoNodeServers(response.body, response.finalUrl)
            .filter { !it.first.equals("hydrax", ignoreCase = true) }
        val servers = parsedServers.filter { it.first.equals("p2p", ignoreCase = true) }
            .ifEmpty { parsedServers }
            .take(1)
        val resolved = servers.map { (server, iframeUrl) ->
            async(Dispatchers.IO) {
                resolveVideoNode(iframeUrl, pageUrl, server)
            }
        }.awaitAll().filterNotNull()
        streams.addAll(resolved)

        StreamResult(streams = streams.distinctBy { it.url })
    }

    private suspend fun resolveVideoNode(
        iframeUrl: String,
        pageUrl: String,
        server: String
    ): StreamSource? {
        val iframeResponse = runCatching { ScraperHttp.get(iframeUrl, referer = pageUrl) }.getOrNull() ?: return null
        val (host, id) = Lk21Parser.parseVideonodeParams(iframeResponse.body) ?: return null
        val iframeUri = runCatching { URI(iframeUrl) }.getOrNull() ?: return null
        val origin = "${iframeUri.scheme}://${iframeUri.authority}"

        val apiResponse = runCatching {
            ScraperHttp.postForm(
                url = "$origin/api.php",
                form = mapOf("host" to host, "id" to id),
                referer = iframeUrl,
                origin = origin
            )
        }.getOrNull() ?: return null
        val embedUrl = Lk21Parser.parseJsonStringField(apiResponse.body, "embedUrl") ?: return null
        val embedUri = runCatching { URI(embedUrl) }.getOrNull() ?: return null
        if (embedUri.host?.contains("playcdn.de", ignoreCase = true) != true) return null

        val slug = embedUri.path?.trim('/')?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: return null
        val verifyUrl = "${embedUri.scheme}://${embedUri.authority}/verify/${URLEncoder.encode(slug, "UTF-8")}"
        val verifyResponse = runCatching { ScraperHttp.get(verifyUrl, referer = embedUrl) }.getOrNull() ?: return null
        val fileUrl = Lk21Parser.parseJsonStringField(verifyResponse.body, "fileUrl") ?: return null
        val isHls = fileUrl.contains(".m3u8", ignoreCase = true)

        return StreamSource(
            url = fileUrl,
            serverName = "$providerName • $server",
            resolutionLabel = "Auto",
            quality = "Auto",
            isM3u8 = isHls,
            headers = mapOf(
                "Referer" to embedUrl,
                "User-Agent" to ScraperHttp.USER_AGENT
            ),
            container = if (isHls) StreamContainer.HLS else StreamContainer.AUTO
        )
    }

    companion object {
        const val LK_BASE = "https://tv14.lk21official.cc"
        const val DRAMA_BASE = "https://tv1.nontondrama.vip"
    }
}
