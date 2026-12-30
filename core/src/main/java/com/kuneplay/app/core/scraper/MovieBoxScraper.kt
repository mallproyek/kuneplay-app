package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.model.AudioReleaseType
import com.kuneplay.app.core.model.CastMember
import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamContainer
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.StreamSource
import com.kuneplay.app.core.model.SubtitleTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.Random
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal object MovieBoxConstants {
    const val PROVIDER_NAME = "MovieBox"
    const val DEFAULT_HOST = "https://apig.inmoviebox.com"
    val HOST_POOL = listOf(
        "https://apig.inmoviebox.com",
        "https://api6.aoneroom.com",
        "https://api5.aoneroom.com",
        "https://api4.aoneroom.com",
        "https://api4sg.aoneroom.com",
        "https://api3.aoneroom.com",
        "https://api6sg.aoneroom.com",
        "https://api.inmoviebox.com"
    )
    const val USER_AGENT =
        "com.community.oneroom/50020120 (Linux; U; Android 13; en_US; 23078RKD5C; Build/TQ2A.230405.003; Cronet/135.0.7012.3)"
    const val CLIENT_INFO_BASE =
        """{"package_name":"com.community.oneroom","version_name":"4.0.01.0813.03","version_code":50020120,"os":"android","os_version":"13","install_ch":"ps","device_id":"0123456789abcdef0123456789abcdef","install_store":"ps","gaid":"11111111-2222-3333-4444-555555555555","brand":"Redmi","model":"23078RKD5C","system_language":"en","net":"NETWORK_WIFI","region":"US","timezone":"Asia/Kolkata","sp_code":"40401","X-Play-Mode":"2"}"""
    const val SECRET_B64 = "76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O"
    const val CERT_SHA256 = "03d4b741632d136bc23e2de4c6adcdb7712f1980b619c183221801730bbd0410"
    const val BUILD_SALT = "oneroom"
    const val ACCEPT = "application/json"
    const val CONTENT_TYPE = "application/json"
    const val REFERER = "https://api.inmoviebox.com/"
    const val EPISODE_PREFIX = "mbx:"
    const val SIGNATURE_BODY_MAX_BYTES = 102_400
    val RETRY_HTTP_CODES = setOf(401, 403, 406, 407, 429, 440, 441, 500, 502, 503, 504)
}

internal object MovieBoxSigner {
    private const val HEX = "0123456789abcdef"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val uriRegex = Regex("""^\d{10,}$""")

    fun md5Hex(text: String): String = md5Hex(text.toByteArray(Charsets.UTF_8))

    fun md5Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(bytes)
        val out = StringBuilder(digest.size * 2)
        for (b in digest) {
            val value = b.toInt() and 0xff
            out.append(HEX[value ushr 4])
            out.append(HEX[value and 0x0f])
        }
        return out.toString()
    }

    fun generateClientToken(timestampMs: Long): String {
        val ts = timestampMs.toString()
        return "$ts,${md5Hex(ts.reversed())}"
    }

    fun generateClientBuild(timestampMs: Long, randomPart: Int): String {
        val millis = (timestampMs % 1000).toString().padStart(3, '0')
        val stamp = "${timestampMs / 1000}${millis}000${randomPart.coerceIn(0, 999)}"
        val tag = md5Hex("${MovieBoxConstants.CERT_SHA256}${MovieBoxConstants.BUILD_SALT}${stamp}")
        return "$stamp.$tag"
    }

    fun clientInfoWithBuildTag(buildTag: String): String {
        val base = runCatching {
            json.parseToJsonElement(MovieBoxConstants.CLIENT_INFO_BASE) as? JsonObject
        }.getOrNull() ?: return MovieBoxConstants.CLIENT_INFO_BASE
        val map = base.toMutableMap()
        map["X-Client-Build"] = JsonPrimitive(buildTag)
        return JsonObject(map).toString()
    }

    fun sortedQueryString(url: String): String {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isBlank()) return ""
        val pairs = query.split('&')
            .filter { it.isNotEmpty() }
            .map { part ->
                val idx = part.indexOf('=')
                val key = if (idx >= 0) part.substring(0, idx) else part
                val value = if (idx >= 0) part.substring(idx + 1) else ""
                urlDecode(key) to urlDecode(value)
            }
            .sortedBy { it.first }
        return pairs.joinToString("&") { "${it.first}=${it.second}" }
    }

    fun canonicalString(
        method: String,
        accept: String,
        contentType: String,
        url: String,
        body: String?,
        timestampMs: Long
    ): String {
        val uri = runCatching { URI(url) }.getOrNull()
        val path = uri?.rawPath?.takeIf { it.isNotEmpty() }
            ?: url.substringAfter("://").substringAfter('/', "").let { "/$it" }.substringBefore('?')
        val sortedQuery = sortedQueryString(url)
        val canonicalUrl = if (sortedQuery.isNotEmpty()) "$path?$sortedQuery" else path

        val bodyBytes = body?.toByteArray(Charsets.UTF_8)
        val bodyHash = if (bodyBytes != null && bodyBytes.isNotEmpty()) {
            val truncated = if (bodyBytes.size > MovieBoxConstants.SIGNATURE_BODY_MAX_BYTES) {
                bodyBytes.copyOfRange(0, MovieBoxConstants.SIGNATURE_BODY_MAX_BYTES)
            } else {
                bodyBytes
            }
            md5Hex(truncated)
        } else {
            ""
        }
        val bodyLength = if (bodyBytes != null && bodyBytes.isNotEmpty()) bodyBytes.size.toString() else ""

        return buildString {
            append(method.uppercase()).append('\n')
            append(accept).append('\n')
            append(contentType).append('\n')
            append(bodyLength).append('\n')
            append(timestampMs).append('\n')
            append(bodyHash).append('\n')
            append(canonicalUrl)
        }
    }

    fun generateSignature(
        method: String,
        accept: String,
        contentType: String,
        url: String,
        body: String?,
        timestampMs: Long,
        secretB64: String = MovieBoxConstants.SECRET_B64
    ): String {
        val canonical = canonicalString(method, accept, contentType, url, body, timestampMs)
        val key = Base64.getDecoder().decode(secretB64)
        val mac = Mac.getInstance("HmacMD5")
        mac.init(SecretKeySpec(key, "HmacMD5"))
        val signature = Base64.getEncoder().encodeToString(mac.doFinal(canonical.toByteArray(Charsets.UTF_8)))
        return "$timestampMs|2|$signature"
    }

    fun headers(
        method: String,
        url: String,
        body: String?,
        token: String?,
        timestampMs: Long,
        buildTag: String
    ): Map<String, String> {
        val headers = linkedMapOf(
            "User-Agent" to MovieBoxConstants.USER_AGENT,
            "Accept" to MovieBoxConstants.ACCEPT,
            "Content-Type" to MovieBoxConstants.CONTENT_TYPE,
            "Connection" to "keep-alive",
            "X-Client-Token" to generateClientToken(timestampMs),
            "x-tr-signature" to generateSignature(
                method = method,
                accept = MovieBoxConstants.ACCEPT,
                contentType = MovieBoxConstants.CONTENT_TYPE,
                url = url,
                body = body,
                timestampMs = timestampMs
            ),
            "X-Client-Info" to clientInfoWithBuildTag(buildTag),
            "X-Client-Build" to buildTag,
            "X-Client-Status" to "0",
            "X-Play-Mode" to "2"
        )
        if (!token.isNullOrBlank()) {
            headers["Authorization"] = "Bearer $token"
        }
        return headers
    }

    fun isDirectSubjectId(value: String): Boolean = uriRegex.matches(value.trim())

    private fun urlDecode(raw: String): String =
        runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
}

/**
 * Sesi jaringan MovieBox. Token visitor-login dan host aktif dipakai bersama
 * oleh semua instance provider agar tidak login ulang setiap resolve.
 */
internal object MovieBoxApiClient {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mutex = Mutex()
    private val random = Random()

    @Volatile
    private var token: String? = null

    @Volatile
    private var activeHostIndex: Int = 0

    suspend fun ensureToken(forceRefresh: Boolean = false): String {
        if (!forceRefresh) {
            token?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return mutex.withLock {
            if (!forceRefresh) {
                token?.takeIf { it.isNotBlank() }?.let { return@withLock it }
            }
            val fresh = login()
            token = fresh
            fresh
        }
    }

    private suspend fun login(): String {
        val body = "{}"
        var lastError: Throwable? = null
        for (offset in MovieBoxConstants.HOST_POOL.indices) {
            val idx = (activeHostIndex + offset) % MovieBoxConstants.HOST_POOL.size
            val base = MovieBoxConstants.HOST_POOL[idx]
            val url = "$base/wefeed-mobile-bff/user-api/visitor-login"
            try {
                val ts = System.currentTimeMillis()
                val buildTag = MovieBoxSigner.generateClientBuild(ts, random.nextInt(1000))
                val response = ScraperHttp.request(
                    method = "POST",
                    url = url,
                    body = body,
                    headers = MovieBoxSigner.headers("POST", url, body, null, ts, buildTag)
                )
                val root = parseObject(response.body)
                val code = root?.int("code") ?: 0
                val newToken = root?.obj("data")?.string("token")?.trim().orEmpty()
                if (response.code in 200..299 && code == 0 && newToken.isNotBlank()) {
                    activeHostIndex = idx
                    return newToken
                }
                lastError = IllegalStateException("MovieBox visitor-login gagal (code=$code)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("MovieBox visitor-login gagal")
    }

    suspend fun requestJson(
        pathAndQuery: String,
        method: String = "GET",
        body: String? = null,
        includeToken: Boolean = true,
        retryAuth: Boolean = true
    ): JsonObject {
        val authToken = if (includeToken) ensureToken() else null
        var authError = false
        var lastError: Throwable? = null
        val pool = MovieBoxConstants.HOST_POOL

        for (offset in pool.indices) {
            val idx = (activeHostIndex + offset) % pool.size
            val base = pool[idx]
            val url = "$base$pathAndQuery"
            try {
                val ts = System.currentTimeMillis()
                val buildTag = MovieBoxSigner.generateClientBuild(ts, random.nextInt(1000))
                val response = ScraperHttp.request(
                    method = method,
                    url = url,
                    body = body,
                    headers = MovieBoxSigner.headers(method, url, body, authToken, ts, buildTag)
                )
                val root = parseObject(response.body) ?: JsonObject(emptyMap())
                val code = root.int("code") ?: 0
                if (response.code in 200..299 && (code == 0 || code == 200)) {
                    activeHostIndex = idx
                    return root
                }
                val message = root.string("message").orEmpty()
                lastError = IllegalStateException("MovieBox HTTP ${response.code} code=$code $message".trim())
                if (response.code in setOf(401, 440, 441) || code in setOf(440, 441)) {
                    authError = true
                    break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastError = e
                val message = e.message.orEmpty()
                if (message.contains("HTTP 440") ||
                    message.contains("HTTP 441") ||
                    message.contains("HTTP 401")
                ) {
                    authError = true
                    break
                }
            }
        }

        if (authError && includeToken && retryAuth) {
            token = null
            return requestJson(pathAndQuery, method, body, includeToken = true, retryAuth = false)
        }
        throw lastError ?: IllegalStateException("MovieBox request gagal")
    }

    private fun parseObject(body: String): JsonObject? =
        runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
}

internal object MovieBoxParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val yearRegex = Regex("""(19|20)\d{2}""")
    private val subjectIdRegex = Regex("""(\d{15,})""")
    private val resolutionRegex = Regex("""(\d{3,4})[pP](?:/|$)""")
    private val heightTokenRegex = Regex("""(?:^|[/_\-.])(2160|1440|1080|720|480|360|240)(?=$|[/_\-.])""")
    private val allowedSubjectTypes = setOf(1, 2, 8, 10)
    private val knownHeights = listOf(2160, 1440, 1080, 720, 480, 360, 240)

    fun parseHomeRows(body: String, providerName: String): List<CatalogRow> {
        val root = parseObject(body) ?: return emptyList()
        val data = unwrapData(root)
        val items = data.arr("items") ?: return emptyList()
        val rows = mutableListOf<CatalogRow>()
        for (element in items) {
            val item = element as? JsonObject ?: continue
            val subjects = item.arr("subjects") ?: continue
            val parsed = subjects.mapNotNull { subjectEl ->
                val subject = subjectEl as? JsonObject ?: return@mapNotNull null
                if (!isSupportedSubject(subject)) return@mapNotNull null
                parseSubject(subject, providerName)
            }.distinctBy { it.id }
            if (parsed.isEmpty()) continue
            val rowTitle = item.string("title")?.trim().orEmpty().ifBlank { providerName }
            rows.add(
                CatalogRow(
                    title = rowTitle,
                    items = parsed,
                    subtitle = providerName
                )
            )
        }
        return rows
    }

    fun parseSearch(body: String, providerName: String): List<MediaItem> {
        val root = parseObject(body) ?: return emptyList()
        val data = unwrapData(root)
        val out = linkedMapOf<String, MediaItem>()

        data.arr("results")?.forEach { resultEl ->
            val result = resultEl as? JsonObject ?: return@forEach
            result.arr("subjects")?.forEach { subjectEl ->
                val subject = subjectEl as? JsonObject ?: return@forEach
                if (!isSupportedSubject(subject)) return@forEach
                val item = parseSubject(subject, providerName) ?: return@forEach
                out.putIfAbsent(item.id, item)
            }
        }

        if (out.isEmpty()) {
            data.arr("items")?.forEach { subjectEl ->
                val subject = subjectEl as? JsonObject ?: return@forEach
                if (!isSupportedSubject(subject)) return@forEach
                val item = parseSubject(subject, providerName) ?: return@forEach
                out.putIfAbsent(item.id, item)
            }
        }
        return out.values.toList()
    }

    fun parseDetail(
        body: String,
        subjectId: String,
        providerName: String,
        episodes: List<EpisodeItem>,
        fallback: MediaItem? = null
    ): MediaDetail {
        val root = parseObject(body)
        val data = root?.let { unwrapData(it) } ?: JsonObject(emptyMap())
        val parsed = parseSubject(data, providerName)
        val genres = splitCsv(data.string("genre"))
        val country = data.string("countryName").orEmpty()
        val item = parsed ?: fallback?.copy(provider = providerName) ?: MediaItem(
            id = subjectId,
            title = data.string("title")?.trim().orEmpty().ifBlank { "MovieBox" },
            url = "https://moviebox.ph/detail/$subjectId",
            posterUrl = null,
            type = mapType(data.int("subjectType"), genres, country),
            provider = providerName
        )

        val staff = data.arr("staffList")?.mapNotNull { it as? JsonObject }.orEmpty()
        val cast = staff.mapNotNull { member ->
            val name = member.string("name")?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            CastMember(
                id = member.string("staffId")?.trim().orEmpty().ifBlank { name },
                name = name,
                character = member.string("character")?.trim()?.takeIf { it.isNotBlank() },
                profileUrl = member.string("avatarUrl")?.trim()?.takeIf { it.startsWith("http") }
            )
        }
        val directors = staff.filter {
            it.string("character")?.contains("director", ignoreCase = true) == true
        }.mapNotNull { it.string("name")?.trim()?.takeIf { name -> name.isNotBlank() } }

        val dubs = data.arr("dubs")?.mapNotNull { it as? JsonObject }.orEmpty()
        val hasDub = dubs.any { dub ->
            val original = dub.bool("original") ?: false
            val lanName = dub.string("lanName").orEmpty()
            !original && lanName.contains("dub", ignoreCase = true)
        }
        val audioTypes = buildSet {
            add(AudioReleaseType.SUB)
            if (hasDub) add(AudioReleaseType.DUB)
        }

        val trailer = data.obj("trailer")?.let { it.obj("VideoAddress") ?: it.obj("videoAddress") }
        val trailerUrl = trailer?.string("url")?.trim()
            ?.takeIf { it.startsWith("http") && !isDecoyUrl(it) }

        val detailType = when {
            fallback?.type == MediaType.ANIME && item.type == MediaType.TV_SERIES -> MediaType.ANIME
            else -> item.type
        }

        return MediaDetail(
            id = subjectId,
            title = item.title,
            url = "https://moviebox.ph/detail/$subjectId",
            posterUrl = item.posterUrl ?: fallback?.posterUrl,
            backdropUrl = item.backdropUrl ?: item.posterUrl ?: fallback?.backdropUrl,
            type = detailType,
            year = parseYear(data.string("releaseDate")) ?: fallback?.year ?: item.year,
            synopsis = data.string("description")?.trim()?.takeIf { it.isNotBlank() },
            genres = genres.ifEmpty { item.genres },
            duration = formatDuration(data.int("durationSeconds") ?: data.int("duration")?.takeIf { it > 0 }),
            episodes = episodes,
            rating = item.rating,
            contentRating = data.string("contentRating")?.trim()?.takeIf { it.isNotBlank() } ?: item.contentRating,
            provider = providerName,
            cast = cast,
            availableAudioTypes = audioTypes,
            trailerUrl = trailerUrl,
            directors = directors
        )
    }

    fun parseSeasonInfo(body: String, subjectId: String): List<EpisodeItem> {
        val root = parseObject(body) ?: return emptyList()
        val data = unwrapData(root)
        val seasons = data.arr("seasons") ?: return emptyList()
        val out = mutableListOf<EpisodeItem>()

        for (seasonEl in seasons) {
            val season = seasonEl as? JsonObject ?: continue
            val seasonNumber = season.int("se") ?: continue
            val maxEp = season.int("maxEp") ?: 0
            val allEp = season.string("allEp").orEmpty().trim()
            val numbers = if (allEp.isNotBlank()) {
                allEp.split(',').mapNotNull { it.trim().toIntOrNull() }
                    .filter { it > 0 }.distinct().sorted()
            } else if (maxEp > 0) {
                (1..maxEp).toList()
            } else {
                emptyList()
            }
            for (episodeNumber in numbers) {
                out.add(
                    EpisodeItem(
                        id = "$subjectId:$seasonNumber:$episodeNumber",
                        title = "Episode $episodeNumber",
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber,
                        data = buildEpisodePayload(subjectId, seasonNumber, episodeNumber),
                        audioType = AudioReleaseType.SUB
                    )
                )
            }
        }
        return out.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
    }

    fun buildEpisodePayload(subjectId: String, season: Int, episode: Int): String =
        "${MovieBoxConstants.EPISODE_PREFIX}$subjectId:$season:$episode"

    fun parseEpisodePayload(payload: String): Triple<String, Int, Int>? {
        val raw = payload.trim()
        if (raw.isBlank()) return null
        if (!raw.startsWith(MovieBoxConstants.EPISODE_PREFIX)) {
            return if (MovieBoxSigner.isDirectSubjectId(raw)) Triple(raw, 0, 0) else null
        }
        val parts = raw.removePrefix(MovieBoxConstants.EPISODE_PREFIX).split(':')
        if (parts.size < 3) return null
        val subjectId = parts[0].trim().ifBlank { return null }
        val season = parts[1].trim().toIntOrNull() ?: return null
        val episode = parts[2].trim().toIntOrNull() ?: return null
        return Triple(subjectId, season, episode)
    }

    fun firstStreamId(body: String): String? {
        val root = parseObject(body) ?: return null
        val data = unwrapData(root)
        val streams = data.arr("streams") ?: return null
        return streams.asSequence()
            .mapNotNull { it as? JsonObject }
            .mapNotNull { it.string("id")?.trim()?.takeIf { id -> id.isNotBlank() } }
            .firstOrNull()
    }

    fun parsePlayInfo(body: String, captionsBody: String? = null): StreamResult {
        val root = parseObject(body) ?: return StreamResult(streams = emptyList())
        val data = unwrapData(root)
        val streamsArr = data.arr("streams") ?: return StreamResult(streams = emptyList())
        val out = mutableListOf<StreamSource>()

        for (element in streamsArr) {
            val stream = element as? JsonObject ?: continue
            val rawUrl = stream.string("url")?.trim().orEmpty()
            val signCookie = stream.string("signCookie")?.trim().orEmpty()
            val format = stream.string("format").orEmpty()
            val duration = stream.long("duration") ?: 0L
            val decodedBase = decodeSignCookieUrlPrefix(signCookie)
            val manifestUrl = when {
                !decodedBase.isNullOrBlank() -> resourceToManifest(decodedBase)
                rawUrl.startsWith("http") && !isDecoyUrl(rawUrl) -> rawUrl
                else -> null
            } ?: continue
            if (isDecoyUrl(manifestUrl)) continue
            if (duration in 1L..119L && decodedBase == null) continue

            val declaredResolutions = stream.string("resolutions").orEmpty()
                .split(',').mapNotNull { it.trim().toIntOrNull() }
            val resLabel = detectResolution(manifestUrl)?.let { "${it}p" }
                ?: declaredResolutions.maxOrNull()?.let { "${it}p" }
                ?: "Auto"
            val isHls = manifestUrl.contains(".m3u8", ignoreCase = true) ||
                format.equals("HLS", ignoreCase = true)
            val isDash = manifestUrl.contains(".mpd", ignoreCase = true) ||
                format.equals("DASH", ignoreCase = true)
            val isMp4 = manifestUrl.contains(".mp4", ignoreCase = true) ||
                format.equals("MP4", ignoreCase = true)
            val container = when {
                isHls -> StreamContainer.HLS
                isDash -> StreamContainer.DASH
                isMp4 -> StreamContainer.MP4
                else -> StreamContainer.AUTO
            }
            val headers = buildMap {
                if (signCookie.isNotBlank()) put("Cookie", signCookie)
                put("User-Agent", MovieBoxConstants.USER_AGENT)
                put("Referer", MovieBoxConstants.REFERER)
            }
            out.add(
                StreamSource(
                    url = manifestUrl,
                    serverName = "MovieBox • $resLabel",
                    resolutionLabel = resLabel,
                    quality = resLabel,
                    isM3u8 = isHls,
                    headers = headers,
                    addonId = "moviebox",
                    addonName = MovieBoxConstants.PROVIDER_NAME,
                    size = formatSize(stream.string("size")?.trim()?.toLongOrNull()),
                    codec = stream.string("codecName")?.trim()?.takeIf { it.isNotBlank() },
                    container = container,
                    isAdaptive = isHls || isDash,
                    sourceType = when (container) {
                        StreamContainer.HLS -> "hls"
                        StreamContainer.DASH -> "dash"
                        StreamContainer.MP4 -> "mp4"
                        else -> null
                    }
                )
            )
        }

        val subtitles = captionsBody?.let { parseCaptions(it) }.orEmpty()
        val distinctStreams = out.distinctBy { it.url }.map { stream ->
            if (subtitles.isEmpty()) stream else stream.copy(subtitles = subtitles)
        }
        return StreamResult(streams = distinctStreams, subtitles = subtitles)
    }

    fun parseCaptions(body: String): List<SubtitleTrack> {
        val root = parseObject(body) ?: return emptyList()
        val data = unwrapData(root)
        val captions = data.arr("extCaptions") ?: data.arr("captions") ?: return emptyList()
        return captions.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val url = item.string("url")?.trim().orEmpty()
            if (!url.startsWith("http")) return@mapNotNull null
            val lanName = item.string("lanName")?.trim().orEmpty()
            val lan = item.string("lan")?.trim().orEmpty()
            val label = lanName.ifBlank { lan.uppercase(Locale.US) }.ifBlank { "Subtitle" }
            SubtitleTrack(
                url = url,
                language = label,
                headers = mapOf("User-Agent" to MovieBoxConstants.USER_AGENT),
                name = label,
                mimeType = "application/x-subrip"
            )
        }.distinctBy { it.url }
    }

    fun decodeSignCookieUrlPrefix(signCookie: String): String? {
        if (signCookie.isBlank()) return null
        for (rawPart in signCookie.split(';')) {
            val part = rawPart.trim()
            val prefixIdx = part.indexOf("urlprefix=")
            if (prefixIdx >= 0) {
                val prefixPart = part.substring(prefixIdx + "urlprefix=".length)
                val token = prefixPart.substringBefore(':').trim()
                val normalized = token.replace('-', '+').replace('_', '/')
                val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
                val decoded = runCatching {
                    String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
                }.getOrNull()?.trim()
                if (!decoded.isNullOrBlank() && decoded.startsWith("http")) {
                    return decoded
                }
            }
            if (part.startsWith("CloudFront-Policy=")) {
                val policyRaw = part.removePrefix("CloudFront-Policy=").trim()
                val normalized = policyRaw
                    .replace('-', '+')
                    .replace('_', '=')
                    .replace('~', '/')
                val padded = normalized + "=".repeat((4 - normalized.length % 4) % 4)
                val decoded = runCatching {
                    String(Base64.getDecoder().decode(padded), Charsets.UTF_8)
                }.getOrNull() ?: continue
                val policy = parseObject(decoded) ?: continue
                val statements = policy.arr("Statement") ?: continue
                var bestBase: String? = null
                var bestHeight = -1
                for (statementEl in statements) {
                    val statement = statementEl as? JsonObject ?: continue
                    val resource = statement.string("Resource")?.trim().orEmpty()
                    if (!resource.startsWith("http")) continue
                    val height = statementRenditionHeight(resource)
                    if (height > bestHeight) {
                        bestHeight = height
                        bestBase = resource
                    }
                }
                if (!bestBase.isNullOrBlank()) return bestBase
            }
        }
        return null
    }

    fun isDecoyUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.US)
        return lower.contains("b164fbfb4347792950bdfbfb563d39d9") ||
            lower.contains("/notice.mp4") ||
            lower.contains("macdn.aoneroom.com") ||
            lower.contains("please_update") ||
            lower.contains("update_app")
    }

    fun resolveSubjectId(mediaItem: MediaItem): String {
        val id = mediaItem.id.trim()
        if (MovieBoxSigner.isDirectSubjectId(id)) return id
        val fromUrl = subjectIdRegex.find(mediaItem.url)?.groupValues?.getOrNull(1)
        if (!fromUrl.isNullOrBlank()) return fromUrl
        val fromId = subjectIdRegex.find(id)?.groupValues?.getOrNull(1)
        return fromId ?: id
    }

    private fun parseSubject(subject: JsonObject, providerName: String): MediaItem? {
        val id = subject.string("subjectId")?.trim().orEmpty()
        if (id.isBlank()) return null
        val title = subject.string("title")?.trim().orEmpty()
            .ifBlank { subject.string("postTitle")?.trim().orEmpty() }
        if (title.isBlank()) return null
        val genres = splitCsv(subject.string("genre"))
        val country = subject.string("countryName").orEmpty()
        val type = mapType(subject.int("subjectType"), genres, country)
        val cover = subject.obj("cover")?.string("url")?.trim()?.takeIf { it.startsWith("http") }
            ?: subject.obj("poster")?.string("url")?.trim()?.takeIf { it.startsWith("http") }
        val still = subject.obj("stills")?.string("url")?.trim()?.takeIf { it.startsWith("http") }
        val rating = (subject.string("imdbRatingValue") ?: subject.string("imdbRate"))
            ?.trim()?.takeIf { it.isNotBlank() && it != "0" && it != "0.0" }
        return MediaItem(
            id = id,
            title = title,
            url = "https://moviebox.ph/detail/$id",
            posterUrl = cover,
            backdropUrl = still ?: cover,
            type = type,
            year = parseYear(subject.string("releaseDate")),
            rating = rating,
            provider = providerName,
            contentRating = subject.string("contentRating")?.trim()?.takeIf { it.isNotBlank() },
            genres = genres
        )
    }

    private fun isSupportedSubject(subject: JsonObject): Boolean {
        val rawType = subject.int("subjectType") ?: return true
        return rawType in allowedSubjectTypes
    }

    private fun mapType(rawType: Int?, genres: List<String>, country: String): MediaType {
        return when (rawType) {
            1 -> MediaType.MOVIE
            2, 8, 10 -> {
                val looksAnime = rawType != 2 ||
                    genres.any {
                        it.equals("Anime", ignoreCase = true) ||
                            it.equals("Animation", ignoreCase = true) ||
                            it.equals("Animated", ignoreCase = true) ||
                            it.equals("Donghua", ignoreCase = true)
                    } ||
                    country.equals("Japan", ignoreCase = true) ||
                    country.equals("China", ignoreCase = true)
                if (looksAnime) MediaType.ANIME else MediaType.TV_SERIES
            }
            5, 6, 7 -> MediaType.TV_SERIES
            else -> MediaType.MOVIE
        }
    }

    private fun resourceToManifest(raw: String): String? {
        val base = raw.trim().trimEnd('*').trimEnd('/')
        if (!base.startsWith("http://") && !base.startsWith("https://")) return null
        if (base.endsWith(".mpd", ignoreCase = true) || base.endsWith(".m3u8", ignoreCase = true)) return base
        val isHls = base.split('/').any { it.equals("hls", ignoreCase = true) }
        return if (isHls) "$base/index.m3u8" else "$base/index.mpd"
    }

    private fun detectResolution(url: String): Int? {
        val match = resolutionRegex.find(url)
        val pValue = match?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (pValue != null && pValue in 144..4320) return pValue
        val tokenValue = heightTokenRegex.find(url)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return tokenValue?.takeIf { it in 144..4320 }
    }

    private fun statementRenditionHeight(resource: String): Int {
        var best = 0
        var run = StringBuilder()
        for (ch in resource) {
            if (ch.isDigit()) {
                run.append(ch)
            } else {
                val value = run.toString().toIntOrNull()
                if (value != null && value in knownHeights) best = maxOf(best, value)
                run = StringBuilder()
            }
        }
        val tail = run.toString().toIntOrNull()
        if (tail != null && tail in knownHeights) best = maxOf(best, tail)
        return best
    }

    private fun unwrapData(root: JsonObject): JsonObject = root.obj("data") ?: root

    private fun parseObject(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    private fun splitCsv(value: String?): List<String> =
        value.orEmpty().split(',').map { it.trim() }.filter { it.isNotBlank() }

    private fun parseYear(date: String?): Int? =
        date?.takeIf { it.isNotBlank() }?.let { yearRegex.find(it)?.value?.toIntOrNull() }

    private fun formatDuration(seconds: Int?): String? {
        val total = seconds?.takeIf { it > 0 } ?: return null
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) {
            "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}"
        } else {
            "$m:${s.toString().padStart(2, '0')}"
        }
    }

    private fun formatSize(bytes: Long?): String? {
        val value = bytes?.takeIf { it > 0 } ?: return null
        val gb = 1024.0 * 1024.0 * 1024.0
        val mb = 1024.0 * 1024.0
        return when {
            value >= gb -> String.format(Locale.US, "%.2f GB", value / gb)
            value >= mb -> String.format(Locale.US, "%.1f MB", value / mb)
            else -> "${value / 1024} KB"
        }
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.trim()?.toLongOrNull() }

    private fun JsonObject.bool(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.let { it.booleanOrNull ?: it.contentOrNull?.toBooleanStrictOrNull() }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
}

internal class MovieBoxScraper(
    private val providerName: String = MovieBoxConstants.PROVIDER_NAME
) {
    private val webResolver = MovieBoxWebResolver(
        transport = ScraperHttpMovieBoxWebTransport,
        mobileDetailFetcher = { subjectId -> fetchWebMobileDetail(subjectId) }
    )

    private suspend fun fetchWebMobileDetail(subjectId: String): MovieBoxWebMobileDetail? {
        return try {
            val root = MovieBoxApiClient.requestJson(
                "/wefeed-mobile-bff/subject-api/get?subjectId=$subjectId"
            )
            MovieBoxWebContract.parseMobileDetail(root.toString())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun getHomeCatalog(): List<CatalogRow> = withContext(Dispatchers.IO) {
        val tabConfigs = listOf(0 to 5, 2 to 3, 8 to 8)
        val fetched = tabConfigs.map { (tabId, _) ->
            async {
                runCatching {
                    MovieBoxApiClient.requestJson(
                        "/wefeed-mobile-bff/tab-operating?page=1&tabId=$tabId&version="
                    )
                }.getOrNull()
            }
        }.awaitAll()

        val out = mutableListOf<CatalogRow>()
        val seenRowTitles = mutableSetOf<String>()
        fetched.forEachIndexed { index, root ->
            if (root == null) return@forEachIndexed
            val limit = tabConfigs[index].second
            val rows = MovieBoxParser.parseHomeRows(root.toString(), providerName)
            var taken = 0
            for (row in rows) {
                val key = row.title.lowercase(Locale.US).trim()
                if (key.isBlank() || !seenRowTitles.add(key)) continue
                out.add(row)
                taken++
                if (taken >= limit) break
            }
        }
        out
    }

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val keyword = query.trim()
        if (keyword.isBlank()) return@withContext emptyList()
        val body = buildJsonObject {
            put("keyword", keyword)
            put("page", 1)
            put("perPage", 20)
            put("subjectType", 0)
            put("tabId", "All")
        }.toString()
        val root = runCatching {
            MovieBoxApiClient.requestJson(
                pathAndQuery = "/wefeed-mobile-bff/subject-api/search/v2?page=1&perPage=20",
                method = "POST",
                body = body
            )
        }.getOrNull() ?: return@withContext emptyList()
        MovieBoxParser.parseSearch(root.toString(), providerName)
    }

    suspend fun getDetails(mediaItem: MediaItem): MediaDetail = withContext(Dispatchers.IO) {
        val subjectId = MovieBoxParser.resolveSubjectId(mediaItem)
        val detailRoot = MovieBoxApiClient.requestJson(
            "/wefeed-mobile-bff/subject-api/get?subjectId=$subjectId"
        )
        val preliminary = MovieBoxParser.parseDetail(
            body = detailRoot.toString(),
            subjectId = subjectId,
            providerName = providerName,
            episodes = emptyList(),
            fallback = mediaItem
        )
        val episodes = if (preliminary.type == MediaType.MOVIE) {
            listOf(
                EpisodeItem(
                    id = "$subjectId:0:0",
                    title = preliminary.title,
                    seasonNumber = 0,
                    episodeNumber = 1,
                    data = MovieBoxParser.buildEpisodePayload(subjectId, 0, 0),
                    audioType = AudioReleaseType.SUB
                )
            )
        } else {
            val seasonsRoot = runCatching {
                MovieBoxApiClient.requestJson(
                    "/wefeed-mobile-bff/subject-api/season-info?subjectId=$subjectId"
                )
            }.getOrNull()
            val parsedEpisodes = seasonsRoot?.let {
                MovieBoxParser.parseSeasonInfo(it.toString(), subjectId)
            }.orEmpty()
            if (parsedEpisodes.isNotEmpty()) {
                parsedEpisodes
            } else {
                listOf(
                    EpisodeItem(
                        id = "$subjectId:1:1",
                        title = "Episode 1",
                        seasonNumber = 1,
                        episodeNumber = 1,
                        data = MovieBoxParser.buildEpisodePayload(subjectId, 1, 1),
                        audioType = AudioReleaseType.SUB
                    )
                )
            }
        }
        preliminary.copy(episodes = episodes)
    }

    suspend fun getStreams(episodeData: String): StreamResult = withContext(Dispatchers.IO) {
        val parsedPayload = MovieBoxParser.parseEpisodePayload(episodeData)
            ?: return@withContext StreamResult(streams = emptyList())
        val (subjectId, season, episode) = parsedPayload

        // Prioritaskan web playback contract (stream penuh), lalu fallback ke API mobile lama.
        val webResult = try {
            webResolver.resolvePlayback(subjectId, season, episode)
                ?.let { MovieBoxWebContract.toStreamResult(it, providerName) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        if (webResult != null && webResult.streams.isNotEmpty()) {
            return@withContext webResult
        }

        var playBody = runCatching {
            MovieBoxApiClient.requestJson(
                "/wefeed-mobile-bff/subject-api/play-info/v2?subjectId=$subjectId&se=$season&ep=$episode"
            ).toString()
        }.getOrNull()

        val primaryHasStreams = playBody?.let { MovieBoxParser.parsePlayInfo(it).streams.isNotEmpty() } ?: false
        if (!primaryHasStreams && (season != 0 || episode != 0)) {
            val alt = runCatching {
                MovieBoxApiClient.requestJson(
                    "/wefeed-mobile-bff/subject-api/play-info/v2?subjectId=$subjectId&se=0&ep=0"
                ).toString()
            }.getOrNull()
            if (alt != null && MovieBoxParser.parsePlayInfo(alt).streams.isNotEmpty()) {
                playBody = alt
            }
        }

        val resolvedPlayBody = playBody
        val hasStreams = resolvedPlayBody?.let {
            MovieBoxParser.parsePlayInfo(it).streams.isNotEmpty()
        } ?: false
        if (!hasStreams) {
            val legacy = runCatching {
                MovieBoxApiClient.requestJson(
                    "/wefeed-mobile-bff/subject-api/play-info?subjectId=$subjectId&se=$season&ep=$episode"
                ).toString()
            }.getOrNull()
            if (legacy != null && MovieBoxParser.parsePlayInfo(legacy).streams.isNotEmpty()) {
                playBody = legacy
            }
        }

        val finalPlayBody = playBody ?: return@withContext StreamResult(streams = emptyList())
        if (MovieBoxParser.parsePlayInfo(finalPlayBody).streams.isEmpty()) {
            return@withContext StreamResult(streams = emptyList())
        }

        val streamId = MovieBoxParser.firstStreamId(finalPlayBody)
        val captionsBody = if (!streamId.isNullOrBlank()) {
            runCatching {
                MovieBoxApiClient.requestJson(
                    "/wefeed-mobile-bff/subject-api/get-ext-captions?subjectId=$subjectId&resourceId=$streamId"
                ).toString()
            }.getOrNull()
        } else {
            null
        }
        MovieBoxParser.parsePlayInfo(finalPlayBody, captionsBody)
    }
}
