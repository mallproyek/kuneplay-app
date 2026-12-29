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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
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
        """https?://[^"'<>\\\s]+\.(?:mp4|m3u8)(?=[?"'#\s<>\\/&]|$)(?:[^"'<>\\\s]*)""",
        RegexOption.IGNORE_CASE
    )
    private val googlevideoRegex = Regex(
        """https?://[^"'\s\\]+?googlevideo\.com/videoplayback[^"'\s\\]*"""
    )
    private val mirrorSrcRegex = Regex("""src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val sourceSrcRegex = Regex("""<source[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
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
        val decoded = runCatching {
            String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
        }.getOrNull()?.let { Parser.unescapeEntities(it, false) } ?: raw
        return mirrorSrcRegex.find(decoded)?.groupValues?.getOrNull(1)?.trim()
            ?: decoded.trim().takeIf { it.startsWith("http") }
    }

    fun extractBloggerDirectUrl(html: String): String? {
        val text = cleanDecodedText(html)
        return googlevideoRegex.find(text)?.value?.trim()?.takeIf { it.startsWith("http") }
    }

    fun extractDesustreamUrl(html: String): String? {
        val text = cleanDecodedText(html)
        sourceSrcRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.startsWith("http") }?.let { return it }
        googlevideoRegex.find(text)?.value?.trim()
            ?.takeIf { it.startsWith("http") }?.let { return it }
        return mediaUrlRegex.find(text)?.value?.trim()?.takeIf { it.startsWith("http") }
    }

    fun parseSamehadakuTopEpisodeStreamEntries(html: String, episodeNumber: Int?): List<Pair<String, String>> {
        val doc = Jsoup.parse(html)
        val raw = doc.selectFirst("[data-page]")?.attr("data-page") ?: return emptyList()
        val root = runCatching {
            Json { ignoreUnknownKeys = true; isLenient = true }
                .parseToJsonElement(Parser.unescapeEntities(raw, false))
                .jsonObject
        }.getOrNull() ?: return emptyList()
        val episodes = root["props"]?.jsonObject?.get("anime")?.jsonObject?.get("episodes") as? JsonArray
            ?: return emptyList()
        val objects = episodes.mapNotNull { it as? JsonObject }
        val chosen = episodeNumber ?: objects.mapNotNull { (it["number"] as? JsonPrimitive)?.intOrNull }.maxOrNull()
        val target = objects.firstOrNull { (it["number"] as? JsonPrimitive)?.intOrNull == chosen } ?: return emptyList()
        val out = linkedSetOf<Pair<String, String>>()
        val seenUrls = mutableSetOf<String>()
        fun addEntry(label: String, url: String) {
            if (url.startsWith("http") && seenUrls.add(url)) out.add(label to url)
        }
        (target["video_url"] as? JsonPrimitive)?.contentOrNull?.trim()
            ?.takeIf { it.startsWith("http") }
            ?.let { addEntry("Player", it) }
        (target["mirror_streams"] as? JsonArray)?.forEach { element ->
            val obj = element as? JsonObject ?: return@forEach
            val url = (obj["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (url.startsWith("http")) {
                val label = (obj["label"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty().ifBlank { "Mirror" }
                addEntry(label, url)
            }
        }
        return out.toList()
    }

    fun unpackPackedJs(input: String): String? {
        val match = Regex(
            """eval\(function\(p,a,c,k,e,d\)\{.*?\}\('(.*?)',(\d+),(\d+),'(.*?)'\.split\('\|'\)""",
            RegexOption.DOT_MATCHES_ALL
        ).find(input) ?: return null
        val payload = match.groupValues[1]
        val radix = match.groupValues[2].toIntOrNull() ?: return null
        val words = match.groupValues[4].split('|')
        if (radix !in 2..62) return null
        return Regex("""\b[0-9A-Za-z]+\b""").replace(payload) { m ->
            val token = m.value
            var n = 0
            var valid = true
            for (ch in token) {
                val digit = when (ch) {
                    in '0'..'9' -> ch - '0'
                    in 'a'..'z' -> ch - 'a' + 10
                    in 'A'..'Z' -> ch - 'A' + 36
                    else -> { valid = false; 0 }
                }
                if (!valid || digit >= radix) {
                    valid = false
                    break
                }
                n = n * radix + digit
            }
            if (valid && n < words.size && words[n].isNotEmpty()) words[n] else token
        }
    }

    fun extractDirectMediaUrl(html: String, baseUrl: String): String? {
        val mediaRegex = Regex(
            """(?:https?:)?//[^"'\s<>\\]+?\.(?:m3u8|mp4)(?=[?"'#\s<>\\/&]|$)(?:\?[^"'\s<>\\]*)?""",
            RegexOption.IGNORE_CASE
        )
        val relativeRegex = Regex(
            """["'](/[^"'\s<>]+?\.(?:m3u8|mp4)(?:\?[^"'\s<>]*)?)["']""",
            RegexOption.IGNORE_CASE
        )
        val texts = mutableListOf(cleanDecodedText(html))
        unpackPackedJs(html)?.let { texts.add(cleanDecodedText(it)) }
        val candidates = mutableListOf<String>()
        for (text in texts) {
            sourceSrcRegex.findAll(text).forEach { match ->
                val raw = Parser.unescapeEntities(match.groupValues[1].trim(), false)
                if (raw.startsWith("http")) candidates.add(raw)
            }
            googlevideoRegex.findAll(text).forEach { match ->
                val raw = match.value.trim()
                if (raw.startsWith("http")) candidates.add(raw)
            }
            mediaRegex.findAll(text).forEach { match ->
                val raw = match.value
                candidates.add(if (raw.startsWith("//")) "https:$raw" else raw)
            }
            relativeRegex.findAll(text).forEach { match ->
                candidates.add(absolutize(match.groupValues[1], baseUrl))
            }
        }
        return candidates.firstOrNull { it.contains(".m3u8", ignoreCase = true) }
            ?: candidates.firstOrNull { it.contains(".mp4", ignoreCase = true) }
            ?: candidates.firstOrNull { it.contains("googlevideo.com/videoplayback", ignoreCase = true) }
            ?: candidates.firstOrNull()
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
        val unicodeDecoded = Regex("""\\u([0-9a-fA-F]{4})""").replace(raw) { match ->
            match.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: match.value
        }
        return Parser.unescapeEntities(unicodeDecoded, false)
            .replace("\\/", "/")
            .replace("\\\"", "\"")
            .replace("\\'", "'")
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
        if (response.body.contains("data-page")) {
            val topEpisodes = AnimestreamParser.parseSamehadakuTopEpisodes(response.body, response.finalUrl)
            if (topEpisodes.size > episodes.size) episodes = topEpisodes
        }
        if (episodes.size <= 1) {
            val firstEpisodeUrl = episodes.firstOrNull()?.data?.takeIf { it.startsWith("http", ignoreCase = true) }
            if (!firstEpisodeUrl.isNullOrBlank()) {
                val episodeResponse = runCatching { ScraperHttp.get(firstEpisodeUrl) }.getOrNull()
                if (episodeResponse != null && episodeResponse.body.contains("data-page")) {
                    val topEpisodes = AnimestreamParser.parseSamehadakuTopEpisodes(
                        episodeResponse.body,
                        episodeResponse.finalUrl
                    )
                    if (topEpisodes.size > episodes.size) episodes = topEpisodes
                }
            }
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
            val response = runCatching { ScraperHttp.get(content) }.getOrNull()
                ?: return@withContext StreamResult(streams = emptyList())
            val embeds = AnimestreamParser.parseRawEmbeds(response.body, response.finalUrl)
                .filter { isSupportedEmbed(it.second) }
            streams.addAll(resolveEmbedsFast(embeds, content, 4_500L))

            if (response.body.contains("data-page")) {
                val slugNumber = Regex("""episode[-_ ]?(\d+)""", RegexOption.IGNORE_CASE)
                    .find(content)?.groupValues?.getOrNull(1)?.toIntOrNull()
                val entries = AnimestreamParser.parseSamehadakuTopEpisodeStreamEntries(response.body, slugNumber)
                if (entries.isNotEmpty()) {
                    resolveTopEntries(entries, response.finalUrl, streams)
                }
            }
        }

        StreamResult(streams = streams.distinctBy { it.url })
    }

    private suspend fun resolveSamehadakuTopStream(payload: String, out: MutableList<StreamSource>) {
        val separator = payload.lastIndexOf('|')
        if (separator <= 0) return
        val pageUrl = payload.substring(0, separator)
        val episodeNumber = payload.substring(separator + 1).toIntOrNull() ?: return
        val response = runCatching { ScraperHttp.get(pageUrl) }.getOrNull() ?: return
        val entries = AnimestreamParser.parseSamehadakuTopEpisodeStreamEntries(response.body, episodeNumber)
        if (entries.isNotEmpty()) {
            resolveTopEntries(entries, response.finalUrl, out)
        }
    }

    private suspend fun resolveTopEntries(
        entries: List<Pair<String, String>>,
        pageUrl: String,
        out: MutableList<StreamSource>
    ) {
        val filtered = entries.filterNot { it.second.contains("mega.nz", ignoreCase = true) }
        out.addAll(resolveEmbedsFast(filtered, pageUrl, 4_500L))
    }

    private suspend fun resolveEmbedsFast(
        entries: List<Pair<String, String>>,
        referer: String,
        maxWaitMs: Long
    ): List<StreamSource> = coroutineScope {
        if (entries.isEmpty()) return@coroutineScope emptyList()
        val channel = Channel<StreamSource>(Channel.UNLIMITED)
        val jobs = entries.map { (label, url) ->
            launch(Dispatchers.IO) {
                val source = withTimeoutOrNull(6_000L) { resolveEmbed(url, referer) }
                if (source != null) {
                    channel.send(source.copy(serverName = "$providerName • $label"))
                }
            }
        }
        val results = mutableListOf<StreamSource>()
        val first = withTimeoutOrNull(maxWaitMs) { channel.receive() }
        if (first != null) {
            results.add(first)
            // Beri jendela singkat agar mirror paralel lain ikut terkumpul
            // sehingga URL pertama yang mungkin 403 saat validasi tidak mematikan mirror yang sehat.
            withTimeoutOrNull(1_200L) {
                while (results.size < 6) {
                    val extra = channel.receive()
                    if (results.none { it.url == extra.url }) {
                        results.add(extra)
                    }
                }
            }
        }
        jobs.forEach { it.cancel() }
        channel.close()
        results
    }

    private fun isSupportedEmbed(url: String): Boolean {
        val lower = url.lowercase()
        if (!lower.startsWith("http")) return false
        return lower.contains("blogger.com/video") ||
            lower.contains("ok.ru/video") ||
            lower.contains("dailymotion.com") ||
            lower.contains("dai.ly") ||
            lower.contains("desustream.") ||
            lower.contains("minochinos.") ||
            lower.contains("callistanise.") ||
            lower.contains("rubyvidhub.") ||
            lower.contains("hgcloud.") ||
            lower.contains("nunadrama.") ||
            lower.contains("rpmplay.") ||
            lower.contains("mp4upload.") ||
            lower.contains("mega.nz") ||
            lower.contains("short.icu") ||
            lower.contains(".m3u8") ||
            lower.contains(".mp4")
    }

    private suspend fun resolveEmbed(embedUrl: String, referer: String): StreamSource? {
        val lower = embedUrl.lowercase()
        return when {
            lower.contains("blogger.com/video") -> {
                val response = runCatching { ScraperHttp.get(embedUrl, referer = referer) }.getOrNull() ?: return null
                val direct = AnimestreamParser.extractBloggerDirectUrl(response.body)
                    ?: AnimestreamParser.extractDirectMediaUrl(response.body, response.finalUrl)
                    ?: return null
                buildStream("Blogger", direct, "https://www.blogger.com/")
            }
            lower.contains("ok.ru/videoembed") || lower.contains("ok.ru/video/") -> {
                val response = runCatching { ScraperHttp.get(embedUrl, referer = referer) }.getOrNull() ?: return null
                val direct = AnimestreamParser.extractOkRuHlsUrl(response.body)
                    ?: AnimestreamParser.extractDirectMediaUrl(response.body, response.finalUrl)
                    ?: return null
                buildStream("OK.ru", direct, "https://ok.ru/")
            }
            lower.contains("dailymotion.com") || lower.contains("dai.ly") || lower.contains("nunadrama.") -> {
                val videoId = AnimestreamParser.extractDailymotionVideoId(embedUrl)
                if (videoId != null) {
                    val body = runCatching {
                        ScraperHttp.get(
                            "https://www.dailymotion.com/player/metadata/video/$videoId",
                            referer = "https://geo.dailymotion.com/"
                        ).body
                    }.getOrNull()
                    val direct = body?.let { AnimestreamParser.extractDailymotionHlsUrl(it) }
                    if (direct != null) {
                        buildStream("Dailymotion", direct, "https://www.dailymotion.com/")
                    } else if (lower.contains("nunadrama.")) {
                        resolveGenericEmbed(embedUrl, referer)
                    } else {
                        null
                    }
                } else if (lower.contains("nunadrama.")) {
                    resolveGenericEmbed(embedUrl, referer)
                } else {
                    null
                }
            }
            lower.contains("desustream.") || lower.contains("mp4upload.") || lower.contains("mega.nz") -> {
                val candidates = linkedSetOf<String>()
                when {
                    lower.contains("desustream.info") -> {
                        candidates.add(embedUrl.replace("desustream.info", "desustream.net"))
                        candidates.add(embedUrl.replace("desustream.info", "desustream.com"))
                        candidates.add(embedUrl)
                    }
                    lower.contains("desustream.com") -> {
                        candidates.add(embedUrl.replace("desustream.com", "desustream.net"))
                        candidates.add(embedUrl)
                    }
                    else -> candidates.add(embedUrl)
                }
                for (candidate in candidates) {
                    val response = runCatching { ScraperHttp.get(candidate, referer = referer) }.getOrNull() ?: continue
                    val direct = AnimestreamParser.extractDesustreamUrl(response.body)
                        ?: AnimestreamParser.extractDirectMediaUrl(response.body, response.finalUrl)
                        ?: continue
                    return buildStream("Desustream", direct, response.finalUrl)
                }
                null
            }
            lower.contains(".m3u8") || lower.contains(".mp4") -> {
                buildStream("Direct", embedUrl, referer)
            }
            else -> resolveGenericEmbed(embedUrl, referer)
        }
    }

    private suspend fun resolveGenericEmbed(embedUrl: String, referer: String): StreamSource? {
        val response = runCatching { ScraperHttp.get(embedUrl, referer = referer) }.getOrNull() ?: return null
        val direct = AnimestreamParser.extractDirectMediaUrl(response.body, response.finalUrl) ?: return null
        val server = when {
            embedUrl.contains("blogger", ignoreCase = true) -> "Blogger"
            embedUrl.contains("desustream", ignoreCase = true) -> "Desustream"
            embedUrl.contains("mp4upload", ignoreCase = true) -> "MP4Upload"
            embedUrl.contains("mega.nz", ignoreCase = true) -> "Mega"
            else -> "Embed"
        }
        return buildStream(server, direct, response.finalUrl)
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
