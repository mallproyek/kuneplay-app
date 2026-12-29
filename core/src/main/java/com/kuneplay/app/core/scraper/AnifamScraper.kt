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
import com.kuneplay.app.core.model.SubtitleTrack
import com.kuneplay.app.core.model.UniversalPlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.net.URLEncoder
import java.util.Locale

internal object AnifamConstants {
    const val PROVIDER_NAME = "AniFam"
    const val BASE_URL = "https://anifam.net"
    const val EPISODE_PREFIX = "afm:"
    const val USER_AGENT = "okhttp/4.12.0"
    val API_HEADERS = mapOf(
        "Accept" to "application/json",
        "x-app-version" to "20",
        "x-app-platform" to "android",
        "User-Agent" to USER_AGENT
    )
}

internal object AnifamParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val yearRegex = Regex("""(19|20)\d{2}""")
    private val sectionTitles = linkedMapOf(
        "spotlight" to "Spotlight",
        "trending" to "Trending",
        "latest" to "Latest",
        "new_releases" to "New Releases",
        "top_airing" to "Top Airing",
        "most_popular" to "Most Popular",
        "completed" to "Completed",
        "top_movies" to "Top Movies"
    )

    fun parseHome(body: String, providerName: String): List<CatalogRow> {
        val root = parseObject(body) ?: return emptyList()
        val rows = mutableListOf<CatalogRow>()
        for ((key, title) in sectionTitles) {
            val array = root.arr(key) ?: continue
            val items = array.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                parseItem(obj, providerName)
            }.distinctBy { it.id }
            if (items.isNotEmpty()) {
                rows.add(CatalogRow(title = title, items = items, subtitle = providerName))
            }
        }
        return rows
    }

    fun parseSearch(body: String, providerName: String): List<MediaItem> {
        val root = parseObject(body) ?: return emptyList()
        val data = root.arr("data") ?: root.arr("items") ?: return emptyList()
        return data.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            parseItem(obj, providerName)
        }.distinctBy { it.id }
    }

    fun parseDetail(
        body: String,
        fallback: MediaItem,
        episodes: List<EpisodeItem>,
        providerName: String
    ): MediaDetail {
        val root = parseObject(body) ?: return MediaDetail(
            id = fallback.id,
            title = fallback.title,
            url = fallback.url,
            posterUrl = fallback.posterUrl,
            backdropUrl = fallback.backdropUrl,
            type = fallback.type,
            year = fallback.year,
            synopsis = null,
            episodes = episodes,
            provider = providerName
        )
        val posterPath = root.string("poster")
        val bannerPath = root.string("banner")
        val poster = absoluteMediaUrl(posterPath) ?: fallback.posterUrl
        val backdrop = absoluteMediaUrl(bannerPath) ?: poster
        val genres = (root["genres"] as? JsonArray)?.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            obj.string("name")?.trim()?.takeIf { it.isNotBlank() }
        }.orEmpty()
        val dubbed = (root.double("dub") ?: 0.0) > 0.0
        val audioTypes = buildSet {
            add(AudioReleaseType.SUB)
            if (dubbed) add(AudioReleaseType.DUB)
        }
        val year = yearRegex.find(root.string("aired").orEmpty())?.value?.toIntOrNull()
            ?: yearRegex.find(root.string("season").orEmpty())?.value?.toIntOrNull()
            ?: fallback.year
        return MediaDetail(
            id = fallback.id,
            title = root.string("title")?.trim().orEmpty().ifBlank { fallback.title },
            url = fallback.url,
            posterUrl = poster,
            backdropUrl = backdrop,
            type = fallback.type,
            year = year,
            synopsis = root.string("synopsis")?.trim()?.takeIf { it.isNotBlank() },
            genres = genres,
            duration = root.string("duration")?.trim()?.takeIf { it.isNotBlank() },
            episodes = episodes,
            rating = root.string("score")?.trim()?.takeIf { it.isNotBlank() } ?: fallback.rating,
            contentRating = root.string("rating")?.trim()?.takeIf { it.isNotBlank() },
            provider = providerName,
            availableAudioTypes = audioTypes,
            directors = (root["studios"] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() }
            }.orEmpty()
        )
    }

    fun parseEpisodes(body: String, providerName: String): List<EpisodeItem> {
        val root = parseObject(body) ?: return emptyList()
        val data = root.arr("data") ?: return emptyList()
        return data.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val episodeId = obj.int("id") ?: return@mapNotNull null
            val number = obj.int("number") ?: episodeId
            val title = obj.string("title")?.trim().orEmpty().ifBlank { "Episode $number" }
            EpisodeItem(
                id = "afm:$episodeId",
                title = title,
                seasonNumber = 1,
                episodeNumber = number,
                data = "${AnifamConstants.EPISODE_PREFIX}$episodeId",
                thumbnail = absoluteMediaUrl(obj.string("thumbnail")),
                audioType = AudioReleaseType.SUB,
                availableLanguages = (obj["dub_langs"] as? JsonArray)?.mapNotNull {
                    (it as? JsonPrimitive)?.contentOrNull
                }.orEmpty()
            )
        }.distinctBy { it.data }.sortedBy { it.episodeNumber }
    }

    fun parsePlay(body: String): StreamResult {
        val root = parseObject(body) ?: return StreamResult(streams = emptyList())
        val sources = root.arr("sources") ?: return StreamResult(streams = emptyList())
        val streams = mutableListOf<StreamSource>()
        val allSubtitles = mutableListOf<SubtitleTrack>()

        for (element in sources) {
            val source = element as? JsonObject ?: continue
            val kind = source.string("kind").orEmpty().lowercase(Locale.US)
            if (kind != "hls" && kind != "mp4" && kind != "dash") continue
            val server = source.string("server")?.trim().orEmpty().ifBlank { "AniFam" }
            val mediaHeaders = buildMap {
                put("User-Agent", AnifamConstants.USER_AGENT)
                (source["media_headers"] as? JsonObject)?.forEach { (k, v) ->
                    val value = (v as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    if (k.isNotBlank() && value.isNotBlank()) put(k, value)
                }
            }
            val subTracks = (source["subtitles"] as? JsonArray)?.mapNotNull { subEl ->
                val sub = subEl as? JsonObject ?: return@mapNotNull null
                val url = sub.string("url")?.trim().orEmpty()
                if (!url.startsWith("http")) return@mapNotNull null
                val label = sub.string("label")?.trim().orEmpty()
                val lang = sub.string("lang")?.trim().orEmpty()
                SubtitleTrack(
                    url = url,
                    language = lang.ifBlank { label }.ifBlank { "Subtitle" },
                    headers = mediaHeaders,
                    name = label.ifBlank { lang.uppercase(Locale.US) }.ifBlank { "Subtitle" },
                    mimeType = if (url.contains(".vtt", ignoreCase = true)) "text/vtt" else "application/x-subrip"
                )
            }.orEmpty()
            allSubtitles.addAll(subTracks)

            val urls = linkedSetOf<String>()
            source.string("url")?.trim()?.takeIf { it.startsWith("http") }?.let { urls.add(it) }
            (source["mirrors"] as? JsonArray)?.forEach { mirrorEl ->
                val mirror = (mirrorEl as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (mirror.startsWith("http")) urls.add(mirror)
            }
            for (url in urls) {
                val isHls = url.contains(".m3u8", ignoreCase = true) || kind == "hls"
                val isDash = kind == "dash" || url.contains(".mpd", ignoreCase = true)
                streams.add(
                    StreamSource(
                        url = url,
                        serverName = "AniFam • ${source.string("server")?.trim().orEmpty().ifBlank { "HLS" }}",
                        resolutionLabel = "Auto",
                        quality = "Auto",
                        isM3u8 = isHls,
                        headers = mediaHeaders,
                        addonId = "anifam",
                        addonName = AnifamConstants.PROVIDER_NAME,
                        subtitles = subTracks,
                        container = when {
                            isHls -> StreamContainer.HLS
                            isDash -> StreamContainer.DASH
                            else -> StreamContainer.AUTO
                        },
                        isAdaptive = isHls || isDash
                    )
                )
            }
        }

        val distinctSubtitles = allSubtitles.distinctBy { it.url }
        return StreamResult(
            streams = streams.distinctBy { it.url },
            subtitles = distinctSubtitles
        )
    }

    fun parseEpisodePayload(payload: String): Pair<Int, String?>? {
        val raw = payload.trim()
        if (!raw.startsWith(AnifamConstants.EPISODE_PREFIX)) return null
        val parts = raw.removePrefix(AnifamConstants.EPISODE_PREFIX).split(':')
        val episodeId = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
        val track = parts.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
        return episodeId to track
    }

    fun numericAnimeId(mediaItem: MediaItem): Int? {
        mediaItem.id.removePrefix("anifam:").trim().toIntOrNull()?.let { return it }
        Regex("""/anime/(\d+)""").find(mediaItem.url)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        return null
    }

    private fun parseItem(obj: JsonObject, providerName: String): MediaItem? {
        val id = obj.int("id") ?: return null
        val title = obj.string("title")?.trim().orEmpty()
            .ifBlank { obj.string("title_romaji")?.trim().orEmpty() }
            .ifBlank { obj.string("title_jp")?.trim().orEmpty() }
        if (title.isBlank()) return null
        val slug = obj.string("slug")?.trim().orEmpty()
        val poster = absoluteMediaUrl(obj.string("poster"))
        val episodeCount = obj.int("eps") ?: obj.int("sub")?.takeIf { it > 0 }
        return MediaItem(
            id = "anifam:$id",
            title = title,
            url = if (slug.isNotBlank()) "${AnifamConstants.BASE_URL}/anime/$slug" else "${AnifamConstants.BASE_URL}/anime/$id",
            posterUrl = poster,
            backdropUrl = absoluteMediaUrl(obj.string("banner")) ?: poster,
            type = MediaType.ANIME,
            year = null,
            rating = obj.string("score")?.trim()?.takeIf { it.isNotBlank() && it != "0" },
            provider = providerName,
            contentRating = obj.string("rating")?.trim()?.takeIf { it.isNotBlank() },
            genres = emptyList(),
            episodeCount = episodeCount
        )
    }

    private fun absoluteMediaUrl(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isBlank()) return null
        return if (value.startsWith("http://") || value.startsWith("https://")) value
        else "${AnifamConstants.BASE_URL}/${value.trimStart('/')}"
    }

    private fun parseObject(body: String): JsonObject? =
        runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }
    private fun JsonObject.double(key: String): Double? =
        (this[key] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.trim()?.toDoubleOrNull() }
    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
}

internal class AnifamScraper(private val providerName: String = AnifamConstants.PROVIDER_NAME) {
    suspend fun getHomeCatalog(): List<CatalogRow> = withContext(Dispatchers.IO) {
        val response = runCatching {
            ScraperHttp.request("GET", "${AnifamConstants.BASE_URL}/api/v1/app/home", headers = AnifamConstants.API_HEADERS)
        }.getOrNull() ?: return@withContext emptyList()
        AnifamParser.parseHome(response.body, providerName)
    }

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val keyword = query.trim()
        if (keyword.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val response = runCatching {
            ScraperHttp.request(
                "GET",
                "${AnifamConstants.BASE_URL}/api/v1/app/search?q=$encoded",
                headers = AnifamConstants.API_HEADERS
            )
        }.getOrNull() ?: return@withContext emptyList()
        AnifamParser.parseSearch(response.body, providerName)
    }

    suspend fun getDetails(mediaItem: MediaItem): MediaDetail = withContext(Dispatchers.IO) {
        val animeId = AnifamParser.numericAnimeId(mediaItem) ?: return@withContext AnifamParser.parseDetail(
            body = "",
            fallback = mediaItem,
            episodes = emptyList(),
            providerName = providerName
        )
        val detailRoot = runCatching {
            ScraperHttp.request(
                "GET",
                "${AnifamConstants.BASE_URL}/api/v1/app/anime/$animeId",
                headers = AnifamConstants.API_HEADERS
            )
        }.getOrNull()
        val episodesRoot = runCatching {
            ScraperHttp.request(
                "GET",
                "${AnifamConstants.BASE_URL}/api/v1/app/anime/$animeId/episodes",
                headers = AnifamConstants.API_HEADERS
            )
        }.getOrNull()
        val episodes = episodesRoot?.let { AnifamParser.parseEpisodes(it.body, providerName) }.orEmpty()
        val detail = AnifamParser.parseDetail(
            body = detailRoot?.body.orEmpty(),
            fallback = mediaItem,
            episodes = episodes,
            providerName = providerName
        )
        if (episodes.isNotEmpty()) detail else detail.copy(
            episodes = listOf(
                EpisodeItem(
                    id = "fallback",
                    title = detail.title,
                    seasonNumber = 1,
                    episodeNumber = 1,
                    data = "",
                    audioType = AudioReleaseType.SUB
                )
            )
        )
    }

    suspend fun getStreams(episodeData: String): StreamResult = withContext(Dispatchers.IO) {
        val (episodeId, track) = AnifamParser.parseEpisodePayload(episodeData)
            ?: return@withContext StreamResult(streams = emptyList())
        val body = if (track.isNullOrBlank()) "{}" else """{"track":"${track.replace("\"", "")}"}"""
        val response = runCatching {
            ScraperHttp.request(
                method = "POST",
                url = "${AnifamConstants.BASE_URL}/api/v1/app/episodes/$episodeId/play",
                body = body,
                headers = AnifamConstants.API_HEADERS + ("Content-Type" to "application/json")
            )
        }.getOrNull() ?: return@withContext StreamResult(streams = emptyList())
        AnifamParser.parsePlay(response.body)
    }
}

class AnifamProvider : UniversalPlugin {
    private val scraper = AnifamScraper()

    override val name: String = AnifamConstants.PROVIDER_NAME
    override val mainUrl: String = AnifamConstants.BASE_URL
    override val supportedTypes: Set<MediaType> = setOf(MediaType.ANIME, MediaType.TV_SERIES)

    override suspend fun getHomeCatalog(): List<CatalogRow> = scraper.getHomeCatalog()

    override suspend fun search(query: String): List<MediaItem> {
        val items = scraper.search(query).map { it.copy(provider = name) }
        NativeScrapers.recordSearchResults(name, query, items)
        return items
    }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail = scraper.getDetails(mediaItem)

    override suspend fun getStreamLinks(episodeData: String): StreamResult =
        NativeScrapers.validateStreams(scraper.getStreams(episodeData))
}
