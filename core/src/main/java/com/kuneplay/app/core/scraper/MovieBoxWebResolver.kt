package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.model.StreamContainer
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.StreamSource
import com.kuneplay.app.core.model.SubtitleTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Kontrak playback publik MovieBox web (h5-api), hasil port dari MovieBoxWebResolver AnyFilm 4.11.
 *
 * Endpoint mobile play-info/v2 dapat mengembalikan placeholder anti-piracy berdurasi 23 detik.
 * Web contract mengembalikan stream penuh + caption, dengan guest token jangka pendek yang
 * dipertukarkan lewat header `x-user` pada endpoint home.
 */
internal object MovieBoxWebContract {
    const val WEB_API = "https://h5-api.aoneroom.com"
    const val ORIGIN = "https://movieboxhd.net"
    const val HOME_PATH = "/wefeed-h5api-bff/home"
    const val SEARCH_PATH = "/wefeed-h5api-bff/subject/search"
    const val PLAY_PATH = "/wefeed-h5api-bff/subject/play"
    const val CAPTION_PATH = "/wefeed-h5api-bff/subject/caption"

    const val WEB_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    const val MEDIA_USER_AGENT = "MovieBoxPro/16.2.1 (Android 14; com.community.mbox.in)"
    const val HLS_USER_AGENT = "MovieBox/4.0.02 (Android 14; Pixel 6)"
    const val MEDIA_COOKIE = "Referer=https://movieboxhd.net/;Origin=https://movieboxhd.net"
    const val CLIENT_INFO = """{"timezone":"Asia/Kolkata"}"""

    const val PLACEHOLDER_DURATION_SECONDS = 23L
    const val MAX_STREAMS = 8

    private val DUMMY_MARKERS = listOf(
        "macdn.aoneroom.com",
        "b164fbfb4347792950bdfbfb563d39d9",
        "please_update",
        "update_app",
        "/notice.mp4"
    )
    private val allowedCodecs = setOf("h264", "avc", "h265", "hevc")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        val hex = "0123456789abcdef"
        val out = StringBuilder(digest.size * 2)
        for (byte in digest) {
            val value = byte.toInt() and 0xff
            out.append(hex[value ushr 4])
            out.append(hex[value and 0x0f])
        }
        return out.toString()
    }

    /** X-Client-Token web guest: `<seconds>,<md5(reversed seconds)>`. */
    fun webClientToken(nowMs: Long = System.currentTimeMillis()): String {
        val seconds = (nowMs / 1000L).toString()
        return "$seconds,${md5Hex(seconds.reversed())}"
    }

    fun isPlaceholderUrl(url: String, durationSeconds: Long? = null): Boolean {
        val lower = url.trim().lowercase(Locale.US)
        if (lower.isEmpty()) return true
        if (DUMMY_MARKERS.any { lower.contains(it) }) return true
        return durationSeconds != null && durationSeconds in 1L..PLACEHOLDER_DURATION_SECONDS
    }

    fun isHttpsUrl(raw: String?): Boolean {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.length > 4096) return false
        return try {
            val uri = URI(text)
            uri.scheme.equals("https", ignoreCase = true) &&
                !uri.host.isNullOrBlank() &&
                uri.userInfo.isNullOrEmpty()
        } catch (_: Exception) {
            false
        }
    }

    fun detailPathFromDetailUrl(detailUrl: String?): String? {
        val raw = detailUrl?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val after = when {
            raw.contains("/detail/") -> raw.substringAfter("/detail/")
            !raw.contains("://") && !raw.contains('/') -> raw
            else -> raw.substringAfterLast('/')
        }
        val path = after.substringBefore('?').substringBefore('#').trim('/')
        if (path.isEmpty() || path.length > 240) return null
        val allowed = path.all { ch ->
            ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '-' || ch == '_'
        }
        return path.takeIf { allowed }
    }

    fun buildPlayPath(subjectId: String, season: Int, episode: Int, detailPath: String): String {
        val se = season.coerceAtLeast(0)
        val ep = episode.coerceAtLeast(0)
        return "$PLAY_PATH?subjectId=${encode(subjectId)}&se=$se&ep=$ep" +
            "&detailPath=${encode(detailPath)}&streamSignType=1"
    }

    fun buildCaptionPath(subjectId: String, streamId: String): String =
        "$CAPTION_PATH?subjectId=${encode(subjectId)}&id=${encode(streamId)}"

    fun buildSearchPath(): String = SEARCH_PATH

    fun buildSearchBody(keyword: String): String = buildJsonObject {
        put("keyword", keyword)
        put("page", 1)
        put("perPage", 24)
        put("subjectType", 0)
    }.toString()

    fun searchKeywords(title: String): List<String> {
        val clean = title.trim()
        if (clean.isEmpty()) return emptyList()
        val withoutTags = clean
            .replace(Regex("""\s*[\[\(][^\]\)]*[\]\)]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return listOf(clean, withoutTags).filter { it.isNotEmpty() }.distinct().take(3)
    }

    fun detailPathForSubject(searchResponse: JsonObject, subjectId: String): String? {
        val target = subjectId.trim()
        if (target.isEmpty()) return null
        val data = searchResponse.obj("data")
        val items = data?.arr("items") ?: data?.arr("list") ?: return null
        for (item in items) {
            val obj = item as? JsonObject ?: continue
            val id = textId(obj["subjectId"]).ifEmpty { textId(obj["id"]) }
            if (id != target) continue
            val detail = obj.string("detailPath") ?: obj.string("detailUrl")
            val path = detailPathFromDetailUrl(detail)
            if (path != null) return path
        }
        return null
    }

    fun parseMobileDetail(body: String): MovieBoxWebMobileDetail? {
        val root = parseObject(body) ?: return null
        val data = root.obj("data") ?: root
        val detailUrl = data.string("detailUrl")
            ?: data.string("webDetailUrl")
            ?: data.string("detailPath")
        val title = data.string("title") ?: data.string("name")
        if (detailUrl.isNullOrBlank() && title.isNullOrBlank()) return null
        return MovieBoxWebMobileDetail(detailUrl = detailUrl, title = title)
    }

    fun guestRequestHeaders(nowMs: Long = System.currentTimeMillis()): Map<String, String> =
        linkedMapOf(
            "Accept" to "application/json",
            "Content-Type" to "application/json",
            "X-Client-Info" to CLIENT_INFO,
            "X-Request-Lang" to "en",
            "x-site-domain" to "",
            "Referer" to "$ORIGIN/",
            "Origin" to ORIGIN,
            "User-Agent" to WEB_USER_AGENT,
            "X-Client-Token" to webClientToken(nowMs)
        )

    fun apiRequestHeaders(bearerToken: String, detailPath: String?): Map<String, String> {
        val referer = if (!detailPath.isNullOrEmpty()) {
            "$ORIGIN/detail/$detailPath"
        } else {
            "$ORIGIN/"
        }
        return linkedMapOf(
            "Accept" to "application/json",
            "Content-Type" to "application/json",
            "X-Client-Info" to CLIENT_INFO,
            "X-Request-Lang" to "en",
            "x-site-domain" to "",
            "Referer" to referer,
            "Origin" to ORIGIN,
            "User-Agent" to WEB_USER_AGENT,
            "Authorization" to "Bearer $bearerToken"
        )
    }

    fun resolveContainer(url: String, format: String? = null): StreamContainer {
        val path = runCatching { URI(url.trim()).path }
            .getOrNull()
            ?.lowercase(Locale.US)
            ?: url.substringBefore('?').lowercase(Locale.US)
        val fmt = format?.trim()?.lowercase(Locale.US).orEmpty()
        return when {
            path.endsWith(".m3u8") || fmt == "hls" || fmt == "m3u8" || fmt.contains("hls") ->
                StreamContainer.HLS
            path.endsWith(".mpd") || fmt == "dash" || fmt == "mpd" || fmt.contains("dash") ->
                StreamContainer.DASH
            path.endsWith(".mp4") || fmt == "mp4" ->
                StreamContainer.MP4
            else -> StreamContainer.AUTO
        }
    }

    /**
     * Header media mengikuti kebutuhan host: API memakai browser UA, CDN MovieBox memakai UA
     * aplikasi (berbeda untuk HLS vs DASH/MP4) dan Referer/Origin web.
     */
    fun mediaHeaders(url: String, container: StreamContainer = StreamContainer.AUTO): Map<String, String> {
        val host = runCatching { URI(url.trim()).host }.getOrNull().orEmpty().lowercase(Locale.US)
        val isMovieBoxHost = host.contains("aoneroom.com") ||
            host.contains("hakunaymatata.com") ||
            host.contains("moviebox") ||
            host.contains("inmoviebox.com")
        val headers = linkedMapOf<String, String>()
        if (isMovieBoxHost) {
            val resolvedContainer = if (container == StreamContainer.AUTO) resolveContainer(url) else container
            val ua = if (resolvedContainer == StreamContainer.HLS) HLS_USER_AGENT else MEDIA_USER_AGENT
            headers["User-Agent"] = ua
            headers["Referer"] = "$ORIGIN/"
            headers["Origin"] = ORIGIN
        } else {
            headers["User-Agent"] = WEB_USER_AGENT
        }
        return headers
    }

    fun parsePlay(root: JsonObject, season: Int = 0, episode: Int = 0): MovieBoxWebPlay {
        if (root.containsKey("code")) {
            val code = root.int("code")
            if (code != null && code != 0 && code != 200) {
                return MovieBoxWebPlay(emptyList(), emptyList())
            }
        }
        val data = root.obj("data") ?: root
        if (data.containsKey("hasResource") && !(data.flagLike("hasResource") ?: true)) {
            return MovieBoxWebPlay(emptyList(), emptyList())
        }
        if (data.flagTrue("limited") || data.flagTrue("vipLocked")) {
            return MovieBoxWebPlay(emptyList(), emptyList(), restricted = true)
        }
        val array = data.arr("streams") ?: return MovieBoxWebPlay(emptyList(), emptyList())
        val streams = mutableListOf<MovieBoxWebStream>()
        for (element in array) {
            val stream = element as? JsonObject ?: continue
            if (stream.flagTrue("vipLocked") || hasDrm(stream["drm"])) continue
            val codec = stream.string("codecName")?.trim()?.lowercase(Locale.US).orEmpty()
            if (codec.isNotEmpty() && codec !in allowedCodecs) continue
            if (episodeMismatch(stream, season, episode)) continue
            val rawUrl = stream.string("url")
                ?: stream.string("playUrl")
                ?: stream.string("src")
                ?: continue
            val url = rawUrl.trim()
            val duration = stream.long("duration")
            if (!isHttpsUrl(url) || isPlaceholderUrl(url, duration)) continue
            if (streams.any { it.url == url }) continue
            val resolution = resolutionOf(stream)
            val format = stream.string("format")
                ?: stream.string("type")
                ?: stream.string("container")
            val container = resolveContainer(url, format)
            val label = resolution?.let { "${it}p" }
                ?: stream.string("quality")?.trim()?.takeIf { it.isNotEmpty() }
                ?: stream.string("label")?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Auto"
            val id = textId(stream["id"])
            val size = stream.string("size")?.trim().orEmpty()
            streams.add(
                MovieBoxWebStream(
                    id = id,
                    url = url,
                    quality = label,
                    resolution = resolution ?: 0,
                    size = size,
                    container = container,
                    codec = codec.takeIf { it.isNotEmpty() },
                    durationSeconds = duration
                )
            )
        }
        val ordered = streams
            .sortedWith(
                compareByDescending<MovieBoxWebStream> { it.resolution }
                    .thenByDescending { it.size.toLongOrNull() ?: 0L }
            )
            .take(MAX_STREAMS)
        return MovieBoxWebPlay(ordered, emptyList())
    }

    fun parseCaptions(root: JsonObject): List<MovieBoxWebCaption> {
        val data = root.obj("data") ?: root
        val array = data.arr("captions") ?: root.arr("captions") ?: root.arr("extCaptions")
            ?: return emptyList()
        val captions = mutableListOf<MovieBoxWebCaption>()
        for (element in array) {
            val item = element as? JsonObject ?: continue
            val url = (item.string("url") ?: item.string("src"))?.trim().orEmpty()
            if (!isHttpsUrl(url)) continue
            if (captions.any { it.url == url }) continue
            val lan = item.string("lan")
                ?: item.string("lang")
                ?: item.string("language")
                ?: "und"
            val lanName = item.string("lanName")?.trim()?.takeIf { it.isNotEmpty() }
                ?: item.string("label")?.trim()?.takeIf { it.isNotEmpty() }
                ?: item.string("name")?.trim()?.takeIf { it.isNotEmpty() }
                ?: lan
            captions.add(MovieBoxWebCaption(lan = lan, lanName = lanName, url = url))
        }
        return captions
    }

    fun toStreamResult(play: MovieBoxWebPlay, providerName: String): StreamResult {
        val subtitles = play.captions.map { caption ->
            val label = caption.lanName.trim().ifBlank { caption.lan.trim().uppercase(Locale.US) }
                .ifBlank { "Subtitle" }
            SubtitleTrack(
                url = caption.url,
                language = label,
                headers = mediaHeaders(caption.url, StreamContainer.AUTO),
                name = label,
                mimeType = subtitleMimeType(caption.url)
            )
        }.distinctBy { it.url }

        val streams = play.streams.mapNotNull { webStream ->
            if (isPlaceholderUrl(webStream.url, webStream.durationSeconds)) return@mapNotNull null
            val container = if (webStream.container == StreamContainer.AUTO) {
                resolveContainer(webStream.url)
            } else {
                webStream.container
            }
            val isHls = container == StreamContainer.HLS
            val sourceType = when (container) {
                StreamContainer.HLS -> "hls"
                StreamContainer.DASH -> "dash"
                StreamContainer.MP4 -> "mp4"
                else -> null
            }
            StreamSource(
                url = webStream.url,
                serverName = "MovieBox • ${webStream.quality}",
                resolutionLabel = webStream.quality,
                quality = webStream.quality,
                isM3u8 = isHls,
                headers = mediaHeaders(webStream.url, container),
                subtitles = subtitles,
                addonId = "moviebox",
                addonName = providerName,
                size = formatByteSize(webStream.size),
                codec = webStream.codec?.takeIf { it.isNotBlank() },
                container = container,
                isAdaptive = container == StreamContainer.HLS || container == StreamContainer.DASH,
                sourceType = sourceType
            )
        }.distinctBy { it.url }
        return StreamResult(streams = streams, subtitles = subtitles)
    }

    private fun subtitleMimeType(url: String): String? {
        val path = runCatching { URI(url).path }.getOrNull()?.lowercase(Locale.US) ?: return null
        return when {
            path.endsWith(".vtt") -> "text/vtt"
            path.endsWith(".srt") -> "application/x-subrip"
            path.endsWith(".ass") || path.endsWith(".ssa") -> "text/x-ssa"
            else -> null
        }
    }

    private fun formatByteSize(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val value = text.toLongOrNull()?.takeIf { it > 0 } ?: return text
        val gb = 1024.0 * 1024.0 * 1024.0
        val mb = 1024.0 * 1024.0
        return when {
            value >= gb -> String.format(Locale.US, "%.2f GB", value / gb)
            value >= mb -> String.format(Locale.US, "%.1f MB", value / mb)
            else -> "${value / 1024} KB"
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun parseObject(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    private fun textId(value: JsonElement?): String {
        if (value == null || value !is JsonPrimitive) return ""
        val text = if (value.booleanOrNull != null) {
            ""
        } else {
            val numeric = value.contentOrNull?.trim().orEmpty()
            if (numeric.isNotEmpty() && numeric.all { it.isDigit() }) numeric else ""
        }
        return text.takeIf { it.length in 1..64 } ?: ""
    }

    private fun hasDrm(value: JsonElement?): Boolean {
        if (value == null) return false
        return when (value) {
            is JsonPrimitive -> {
                if (value.booleanOrNull == false) return false
                val text = value.contentOrNull?.trim().orEmpty()
                text.isNotEmpty()
            }
            else -> true
        }
    }

    private fun episodeMismatch(stream: JsonObject, season: Int, episode: Int): Boolean {
        if (episode > 0) {
            val ep = number(stream, "episode", "episodeNumber", "ep")
            if (ep != null && ep != episode) return true
        }
        if (season > 0) {
            val se = number(stream, "season", "seasonNumber", "se")
            if (se != null && se != season) return true
        }
        return false
    }

    private fun number(obj: JsonObject, vararg keys: String): Int? {
        for (key in keys) {
            val primitive = obj[key] as? JsonPrimitive ?: continue
            primitive.intOrNull?.let { return it }
            val text = primitive.contentOrNull?.trim() ?: continue
            text.toIntOrNull()?.let { return it }
            text.toDoubleOrNull()?.let { return it.toInt() }
        }
        return null
    }

    private fun resolutionOf(stream: JsonObject): Int? {
        number(stream, "resolution")?.takeIf { it in 1..4320 }?.let { return it }
        when (val resolutions = stream["resolutions"]) {
            is JsonPrimitive -> {
                val best = resolutions.contentOrNull.orEmpty()
                    .split(',')
                    .mapNotNull { part -> part.trim().trimEnd('p', 'P').toIntOrNull() }
                    .filter { it in 1..4320 }
                    .maxOrNull()
                if (best != null) return best
            }
            is JsonArray -> {
                val best = resolutions.mapNotNull { element ->
                    val primitive = element as? JsonPrimitive ?: return@mapNotNull null
                    primitive.intOrNull ?: primitive.contentOrNull?.trim()?.toIntOrNull()
                }.filter { it in 1..4320 }.maxOrNull()
                if (best != null) return best
            }
            else -> Unit
        }
        stream.string("quality")?.trim()?.trimEnd('p', 'P')?.toDoubleOrNull()?.toInt()
            ?.takeIf { it in 1..4320 }?.let { return it }
        number(stream, "height")?.takeIf { it in 1..4320 }?.let { return it }
        return null
    }

    private fun JsonObject.string(key: String): String? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        if (primitive.contentOrNull == null) return null
        return primitive.contentOrNull
    }

    private fun JsonObject.int(key: String): Int? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.intOrNull ?: primitive.contentOrNull?.trim()?.toIntOrNull()
    }

    private fun JsonObject.long(key: String): Long? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        return primitive.longOrNull
            ?: primitive.contentOrNull?.trim()?.toLongOrNull()
            ?: primitive.doubleOrNull?.toLong()
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonObject.flagTrue(key: String): Boolean = flagLike(key) == true

    private fun JsonObject.flagLike(key: String): Boolean? {
        val primitive = this[key] as? JsonPrimitive ?: return null
        primitive.booleanOrNull?.let { return it }
        primitive.intOrNull?.let { return it == 1 }
        val text = primitive.contentOrNull?.trim()?.lowercase(Locale.US) ?: return null
        return when (text) {
            "1", "true" -> true
            "0", "false" -> false
            else -> null
        }
    }
}

internal data class MovieBoxWebStream(
    val id: String,
    val url: String,
    val quality: String,
    val resolution: Int,
    val size: String,
    val container: StreamContainer = StreamContainer.AUTO,
    val codec: String? = null,
    val durationSeconds: Long? = null
)

internal data class MovieBoxWebCaption(
    val lan: String,
    val lanName: String,
    val url: String
)

internal data class MovieBoxWebPlay(
    val streams: List<MovieBoxWebStream>,
    val captions: List<MovieBoxWebCaption>,
    val restricted: Boolean = false
)

internal data class MovieBoxWebMobileDetail(
    val detailUrl: String?,
    val title: String?
)

internal data class MovieBoxWebHttpResponse(
    val code: Int,
    val body: String,
    val headers: Map<String, String> = emptyMap()
) {
    fun header(name: String): String? =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}

internal interface MovieBoxWebTransport {
    suspend fun request(
        method: String,
        url: String,
        body: String?,
        headers: Map<String, String>
    ): MovieBoxWebHttpResponse
}

internal object ScraperHttpMovieBoxWebTransport : MovieBoxWebTransport {
    override suspend fun request(
        method: String,
        url: String,
        body: String?,
        headers: Map<String, String>
    ): MovieBoxWebHttpResponse {
        val response = ScraperHttp.requestRaw(method, url, body, headers)
        return MovieBoxWebHttpResponse(
            code = response.code,
            body = response.body,
            headers = response.headers
        )
    }
}

/**
 * Resolver web playback MovieBox yang terisolasi. Semua kegagalan jaringan/parsing
 * (selain cancellation) dikembalikan sebagai null agar provider lain dan fallback mobile tetap aman.
 */
internal class MovieBoxWebResolver(
    private val transport: MovieBoxWebTransport = ScraperHttpMovieBoxWebTransport,
    private val mobileDetailFetcher: suspend (String) -> MovieBoxWebMobileDetail? = { null },
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val tokenMutex = Mutex()
    private val detailPathCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var cachedTokenExpiresAtMs: Long = 0L

    suspend fun resolvePlayback(
        subjectId: String,
        season: Int,
        episode: Int,
        detailUrlHint: String? = null
    ): MovieBoxWebPlay? {
        val target = subjectId.trim()
        if (target.isEmpty()) return null
        return try {
            val detailPath = resolveDetailPath(target, detailUrlHint) ?: return null
            val playJson = webGetJson(
                pathWithQuery = MovieBoxWebContract.buildPlayPath(target, season, episode, detailPath),
                detailPath = detailPath,
                postBody = null
            ) ?: return null
            val play = MovieBoxWebContract.parsePlay(playJson, season, episode)
            if (play.streams.isEmpty()) return play
            val streamId = play.streams.firstOrNull()?.id.orEmpty()
            val captions = if (streamId.isNotEmpty()) {
                webGetJson(
                    pathWithQuery = MovieBoxWebContract.buildCaptionPath(target, streamId),
                    detailPath = detailPath,
                    postBody = null
                )?.let { MovieBoxWebContract.parseCaptions(it) }.orEmpty()
            } else {
                emptyList()
            }
            play.copy(captions = captions)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun resolveDetailPath(subjectId: String, detailUrlHint: String?): String? {
        detailPathCache[subjectId]?.let { return it }
        var detailUrl = detailUrlHint
        var title: String? = null
        var path = MovieBoxWebContract.detailPathFromDetailUrl(detailUrl)
        if (path == null) {
            val mobile = try {
                mobileDetailFetcher(subjectId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (!mobile?.detailUrl.isNullOrBlank()) detailUrl = mobile?.detailUrl
            title = mobile?.title
            path = MovieBoxWebContract.detailPathFromDetailUrl(detailUrl)
        }
        if (path == null && !title.isNullOrBlank()) {
            path = searchDetailPath(subjectId, title)
        }
        if (path != null) detailPathCache[subjectId] = path
        return path
    }

    private suspend fun searchDetailPath(subjectId: String, title: String): String? {
        for (keyword in MovieBoxWebContract.searchKeywords(title)) {
            val body = MovieBoxWebContract.buildSearchBody(keyword)
            val response = webGetJson(
                pathWithQuery = MovieBoxWebContract.buildSearchPath(),
                detailPath = null,
                postBody = body
            ) ?: continue
            val path = MovieBoxWebContract.detailPathForSubject(response, subjectId)
            if (path != null) return path
        }
        return null
    }

    private suspend fun webGetJson(
        pathWithQuery: String,
        detailPath: String?,
        postBody: String?
    ): JsonObject? {
        var bearer = webBearer() ?: return null
        for (attempt in 0..1) {
            val url = MovieBoxWebContract.WEB_API + pathWithQuery
            val headers = MovieBoxWebContract.apiRequestHeaders(bearer, detailPath)
            val method = if (postBody != null) "POST" else "GET"
            val response = try {
                transport.request(method, url, postBody, headers)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                return null
            }
            if (isUnauthorized(response)) {
                if (attempt == 0) {
                    bearer = webBearer(forceRefresh = true) ?: return null
                    continue
                }
                return null
            }
            if (response.code !in 200..299) return null
            return parseObject(response.body)
        }
        return null
    }

    private suspend fun webBearer(forceRefresh: Boolean = false): String? {
        val now = clock()
        if (!forceRefresh) {
            cachedToken?.takeIf { it.isNotBlank() && now < cachedTokenExpiresAtMs }?.let { return it }
        }
        return tokenMutex.withLock {
            val lockedNow = clock()
            if (!forceRefresh) {
                cachedToken?.takeIf { it.isNotBlank() && lockedNow < cachedTokenExpiresAtMs }
                    ?.let { return@withLock it }
            } else {
                cachedToken = null
                cachedTokenExpiresAtMs = 0L
            }
            val response = try {
                transport.request(
                    method = "GET",
                    url = MovieBoxWebContract.WEB_API + MovieBoxWebContract.HOME_PATH,
                    body = null,
                    headers = MovieBoxWebContract.guestRequestHeaders(lockedNow)
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                return@withLock null
            }
            if (response.code !in 200..299) return@withLock null
            val xUser = response.header("x-user") ?: return@withLock null
            val token = parseObject(xUser)?.string("token")?.trim().orEmpty()
            if (token.isBlank()) return@withLock null
            cachedToken = token
            cachedTokenExpiresAtMs = lockedNow + TOKEN_TTL_MS
            token
        }
    }

    private fun isUnauthorized(response: MovieBoxWebHttpResponse): Boolean {
        if (response.code == 401) return true
        val body = response.body
        if (body.contains("JWT token has expired", ignoreCase = true)) return true
        val parsedCode = parseObject(body)?.string("code")?.trim()?.toIntOrNull()
            ?: (parseObject(body)?.get("code") as? JsonPrimitive)?.intOrNull
        if (parsedCode == 401 || parsedCode == 441) return true
        return Regex(""""code"\s*:\s*"?\s*(401|441)\b""").containsMatchIn(body)
    }

    private fun parseObject(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    companion object {
        const val TOKEN_TTL_MS = 30 * 60 * 1000L
    }
}
