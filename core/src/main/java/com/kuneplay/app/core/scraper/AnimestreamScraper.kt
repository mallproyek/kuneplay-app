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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URLEncoder
import java.util.Base64

/**
 * Parser murni (tanpa jaringan) untuk situs bertema WordPress "Animestream":
 * Otakudesu, Samehadaku.li, dan Anichin.
 */
internal object AnimestreamParser {
    private val titleYearRegex = Regex("""(19|20)\d{2}""")
    private val mediaUrlRegex = Regex(
        """https?://[^"'<>\\\s]+\.(?:mp4|m3u8)(?:[^"'<>\\\s]*)""",
        RegexOption.IGNORE_CASE
    )
    private val googlevideoRegex = Regex(
        """https?://[^"'\s\\]+?googlevideo\.com/videoplayback[^"'\s\\]*"""
    )
    private val mirrorSrcRegex = Regex("""src=["']([^"']+)["']""")
    private val okRuHlsRegex = Regex("\"hlsManifestUrl\"\\s*:\\s*\"([^\"]+)\"")
    private val dailymotionIdRegex = Regex("""(?:video/|video=)([A-Za-z0-9]+)""")

    fun parseSearchItems(
        html: String,
        baseUrl: String,
        providerName: String,
        type: MediaType
    ): List<MediaItem> {
        val doc = Jsoup.parse(html, baseUrl)
        return doc.select("article.bs").mapNotNull { article ->
            val link = article.selectFirst(".bsx a[itemprop=url]")
                ?: article.selectFirst(".bsx a")
                ?: return@mapNotNull null
            val href = link.absUrl("href").ifBlank { link.attr("href") }.trim()
            if (href.isBlank()) return@mapNotNull null
            val h2 = article.selectFirst(".tt h2")
            val title = link.attr("title").trim()
                .ifBlank { h2?.text()?.trim().orEmpty() }
                .ifBlank { link.text().trim() }
            val img = article.selectFirst("img")
            val poster: String? = if (img != null) {
                val candidate = img.absUrl("src").trim()
                    .ifBlank { img.attr("src").trim() }
                    .ifBlank { img.absUrl("data-src").trim() }
                    .ifBlank { img.attr("data-src").trim() }
                absolutize(candidate, baseUrl).takeIf { it.isNotBlank() }
            } else {
                null
            }
            MediaItem(
                id = href,
                title = title,
                url = href,
                posterUrl = poster,
                type = type,
                provider = providerName
            )
        }.distinctBy { it.url }
    }

    fun parseEpisodeItems(html: String, pageUrl: String): List<EpisodeItem> {
        val doc = Jsoup.parse(html, pageUrl)
        val items = doc.select(".eplister ul li a").mapIndexedNotNull { index, link ->
            val href = link.absUrl("href").ifBlank { link.attr("href") }.trim()
            if (href.isBlank()) return@mapIndexedNotNull null
            val number = link.selectFirst(".epl-num")?.text()?.trim()?.toIntOrNull() ?: (index + 1)
            val title = link.selectFirst(".epl-title")?.text()?.trim().orEmpty()
                .ifBlank { link.text().trim() }
                .ifBlank { "Episode $number" }
            EpisodeItem(
                id = href,
                title = title,
                seasonNumber = 1,
                episodeNumber = number,
                data = href,
                audioType = AudioReleaseType.SUB
            )
        }
        return items.distinctBy { it.data }.sortedBy { it.episodeNumber }
    }

    fun parseSamehadakuTopEpisodes(html: String, pageUrl: String): List<EpisodeItem> {
        val doc = Jsoup.parse(html, pageUrl)
        val raw = doc.selectFirst("[data-page]")?.attr("data-page") ?: return emptyList()
        val decoded = Parser.unescapeEntities(raw, false)
        val root = runCatching {
            Json { ignoreUnknownKeys = true; isLenient = true }
                .parseToJsonElement(decoded)
                .jsonObject
        }.getOrNull() ?: return emptyList()
        val episodes = root["props"]
            ?.jsonObject
            ?.get("anime")
            ?.jsonObject
            ?.get("episodes")
            ?.jsonArray
            ?: return emptyList()

        return episodes.mapIndexedNotNull { index, element ->
            val obj = element as? JsonObject ?: return@mapIndexedNotNull null
            val number = (obj["number"] as? JsonPrimitive)?.intOrNull ?: (index + 1)
            val title = (obj["title"] as? JsonPrimitive)?.contentOrNull ?: "Episode $number"
            EpisodeItem(
                id = "$pageUrl#$number",
                title = title,
                seasonNumber = 1,
                episodeNumber = number,
                data = "samehadaku-top:$pageUrl|$number",
                audioType = AudioReleaseType.SUB
            )
        }.distinctBy { it.data }.sortedBy { it.episodeNumber }
    }

    fun parseRawEmbeds(html: String, pageUrl: String): List<Pair<String, String>> {
        val doc = Jsoup.parse(html, pageUrl)
        val out = mutableListOf<Pair<String, String>>()

        doc.select("#pembed iframe, .player-embed iframe").forEach { frame ->
            val src = absolutize(frame.attr("src"), pageUrl)
            if (src.isNotBlank()) out.add("Player" to src)
        }
        doc.select("select.mirror option").forEach { option ->
            val value = option.attr("value").trim()
            if (value.isNotBlank()) {
                val src = decodeMirrorOption(value)
                if (!src.isNullOrBlank()) {
                    val label = option.text().trim().ifBlank { "Mirror" }
                    out.add(label to absolutize(src, pageUrl))
                }
            }
        }
        return out.distinctBy { it.second }
    }

    fun decodeMirrorOption(value: String): String? {
        val raw = value.trim()
        if (raw.isBlank()) return null
        val padded = raw + "=".repeat((4 - raw.length % 4) % 4)
        return runCatching {
            val decoded = String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
            mirrorSrcRegex.find(decoded)?.groupValues?.getOrNull(1)?.trim()
        }.getOrNull()
    }

    fun extractBloggerDirectUrl(html: String): String? {
        val text = cleanDecodedText(html)
        return googlevideoRegex.find(text)?.value?.trim()?.takeIf { it.startsWith("http") }
    }

    fun extractDesustreamUrl(html: String): String? {
        val text = cleanDecodedText(html)
        return mediaUrlRegex.find(text)?.value?.trim()?.takeIf { it.startsWith("http") }
    }

    fun extractOkRuHlsUrl(html: String): String? {
        val text = cleanDecodedText(html)
        return okRuHlsRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.startsWith("http") }
    }

    fun extractDailymotionVideoId(url: String): String? =
        dailymotionIdRegex.find(url)?.groupValues?.getOrNull(1)

    fun extractDailymotionHlsUrl(jsonBody: String): String? {
        val root = runCatching {
            Json { ignoreUnknownKeys = true; isLenient = true }
                .parseToJsonElement(jsonBody)
                .jsonObject
        }.getOrNull()
        val qualities = root?.get("qualities") as? JsonObject
        if (qualities != null) {
            for ((_, value) in qualities) {
                val list = value as? JsonArray ?: continue
                for (item in list) {
                    val obj = item as? JsonObject ?: continue
                    val url = (obj["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    val type = (obj["type"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    if (url.startsWith("http") &&
                        (type.contains("mpegURL", ignoreCase = true) || url.contains(".m3u8", ignoreCase = true))
                    ) {
                        return url
                    }
                }
            }
        }
        val unescaped = jsonBody.replace("\\/", "/")
        return Regex("""https?://[^"]+\.m3u8[^"]*""").find(unescaped)?.value
    }

    fun extractYear(text: String): Int? = titleYearRegex.find(text)?.value?.toIntOrNull()

    private fun cleanDecodedText(raw: String): String {
        return Parser.unescapeEntities(raw, false)
            .replace("\\u0026", "&")
            .replace("\\/", "/")
            .replace("\\\"", "\"")
    }

    private fun absolutize(url: String, baseUrl: String): String {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return ""
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (trimmed.startsWith("//")) return "https:$trimmed"
        return runCatching { java.net.URI(baseUrl).resolve(trimmed).toString() }.getOrDefault(trimmed)
    }
}

internal class AnimestreamScraper(
    private val providerName: String,
    private val baseUrl: String,
    private val defaultType: MediaType
) {
    private val base = baseUrl.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun getHomeCatalog(): List<CatalogRow> = withContext(Dispatchers.IO) {
        runCatching {
            val response = ScraperHttp.get("$base/")
            val items = AnimestreamParser.parseSearchItems(
                response.body,
                response.finalUrl,
                providerName,
                defaultType
            )
            if (items.isEmpty()) {
                emptyList()
            } else {
                listOf(CatalogRow(title = providerName, items = items, subtitle = providerName))
            }
        }.getOrDefault(emptyList())
    }

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val response = ScraperHttp.get("$base/?s=$encoded")
        AnimestreamParser.parseSearchItems(
            response.body,
            response.finalUrl,
            providerName,
            defaultType
        )
    }

    suspend fun getDetails(mediaItem: MediaItem): MediaDetail = withContext(Dispatchers.IO) {
        val targetUrl = mediaItem.url.ifBlank { mediaItem.id }
        val response = ScraperHttp.get(targetUrl)
        val doc = Jsoup.parse(response.body, response.finalUrl)

        var episodes = AnimestreamParser.parseEpisodeItems(response.body, response.finalUrl)
        if (episodes.isEmpty() && response.body.contains("data-page")) {
            episodes = AnimestreamParser.parseSamehadakuTopEpisodes(response.body, response.finalUrl)
        }

        val title = doc.selectFirst("h1")?.text()?.trim().orEmpty()
            .ifBlank { doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim().orEmpty() }
            .ifBlank { doc.title().substringBefore(" - ").trim() }
            .ifBlank { mediaItem.title }
        val poster = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: mediaItem.posterUrl
        val synopsis = doc.selectFirst(".synopsis")?.text()?.trim()?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=description]")?.attr("content")?.trim()?.takeIf { it.isNotBlank() }
        val year = AnimestreamParser.extractYear(title) ?: mediaItem.year
        val detailType = if (mediaItem.type == MediaType.LIVE_TV) defaultType else mediaItem.type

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
        val streams = mutableListOf<StreamSource>()
        val content = episodeData.trim()

        if (content.startsWith("samehadaku-top:")) {
            resolveSamehadakuTopStream(content.removePrefix("samehadaku-top:"), streams)
        } else {
            val response = ScraperHttp.get(content)
            val embeds = AnimestreamParser.parseRawEmbeds(response.body, response.finalUrl)
                .filter { isSupportedEmbed(it.second) }
            val resolved = embeds.map { (label, embedUrl) ->
                async(Dispatchers.IO) {
                    val source = resolveEmbed(embedUrl, content) ?: return@async null
                    source.copy(serverName = "$providerName • $label")
                }
            }.awaitAll().filterNotNull()
            streams.addAll(resolved)
        }

        StreamResult(streams = streams.distinctBy { it.url })
    }

    private suspend fun resolveSamehadakuTopStream(payload: String, out: MutableList<StreamSource>) {
        val separator = payload.lastIndexOf('|')
        if (separator <= 0) return
        val pageUrl = payload.substring(0, separator)
        val episodeNumber = payload.substring(separator + 1).toIntOrNull() ?: return
        val response = runCatching { ScraperHttp.get(pageUrl) }.getOrNull() ?: return
        val doc = Jsoup.parse(response.body, response.finalUrl)
        val raw = doc.selectFirst("[data-page]")?.attr("data-page") ?: return
        val root = runCatching {
            json.parseToJsonElement(Parser.unescapeEntities(raw, false)).jsonObject
        }.getOrNull() ?: return
        val episodes = root["props"]?.jsonObject?.get("anime")?.jsonObject?.get("episodes") as? JsonArray
        val episode = episodes?.mapNotNull { it as? JsonObject }?.firstOrNull { element ->
            ((element["number"] as? JsonPrimitive)?.intOrNull ?: -1) == episodeNumber
        } ?: return
        val videoUrl = (episode["video_url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (videoUrl.isNotBlank()) {
            val mediaResponse = runCatching { ScraperHttp.get(videoUrl, referer = "https://samehadaku.top/") }.getOrNull()
            val direct = mediaResponse?.body?.let { AnimestreamParser.extractDesustreamUrl(it) }
            if (!direct.isNullOrBlank()) {
                out.add(buildStream("Samehadaku • Desustream", direct, "https://samehadaku.top/"))
            }
        }
    }

    private fun isSupportedEmbed(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("blogger.com/video") ||
            lower.contains("ok.ru/video") ||
            lower.contains("dailymotion.com") ||
            lower.contains("dai.ly") ||
            lower.contains("desustream.net") ||
            lower.contains(".m3u8") ||
            lower.contains(".mp4")
    }

    private suspend fun resolveEmbed(embedUrl: String, referer: String): StreamSource? {
        val lower = embedUrl.lowercase()
        return when {
            lower.contains("blogger.com/video") -> {
                val body = runCatching { ScraperHttp.get(embedUrl, referer = referer).body }.getOrNull() ?: return null
                val direct = AnimestreamParser.extractBloggerDirectUrl(body) ?: return null
                buildStream("Blogger", direct, "https://www.blogger.com/")
            }
            lower.contains("ok.ru/videoembed") || lower.contains("ok.ru/video/") -> {
                val body = runCatching { ScraperHttp.get(embedUrl, referer = referer).body }.getOrNull() ?: return null
                val direct = AnimestreamParser.extractOkRuHlsUrl(body) ?: return null
                buildStream("OK.ru", direct, "https://ok.ru/")
            }
            lower.contains("dailymotion.com") || lower.contains("dai.ly") -> {
                val videoId = AnimestreamParser.extractDailymotionVideoId(embedUrl) ?: return null
                val body = runCatching {
                    ScraperHttp.get(
                        "https://www.dailymotion.com/player/metadata/video/$videoId",
                        referer = "https://geo.dailymotion.com/"
                    ).body
                }.getOrNull() ?: return null
                val direct = AnimestreamParser.extractDailymotionHlsUrl(body) ?: return null
                buildStream("Dailymotion", direct, "https://www.dailymotion.com/")
            }
            lower.contains("desustream.net") -> {
                val body = runCatching { ScraperHttp.get(embedUrl, referer = referer).body }.getOrNull() ?: return null
                val direct = AnimestreamParser.extractDesustreamUrl(body) ?: return null
                buildStream("Desustream", direct, embedUrl)
            }
            lower.contains(".m3u8") || lower.contains(".mp4") -> {
                buildStream("Direct", embedUrl, referer)
            }
            else -> null
        }
    }

    private fun buildStream(server: String, url: String, referer: String): StreamSource {
        val isHls = url.contains(".m3u8", ignoreCase = true)
        return StreamSource(
            url = url,
            serverName = server,
            resolutionLabel = "Auto",
            quality = "Auto",
            isM3u8 = isHls,
            headers = mapOf(
                "Referer" to referer,
                "User-Agent" to ScraperHttp.USER_AGENT
            ),
            container = if (isHls) StreamContainer.HLS else StreamContainer.AUTO
        )
    }
}
