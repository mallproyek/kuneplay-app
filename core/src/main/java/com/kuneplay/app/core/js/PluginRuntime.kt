package com.kuneplay.app.core.js

import com.kuneplay.app.core.js.crypto.CryptoBridge
import com.kuneplay.app.core.js.dom.DomBridge
import com.kuneplay.app.core.js.host.HostApiRegistry
import com.kuneplay.app.core.js.host.HostFunctions
import com.kuneplay.app.core.js.network.FetchBridge
import com.kuneplay.app.core.js.network.UrlBridge
import com.kuneplay.app.core.js.wasm.WasmBridge
import com.kuneplay.app.core.model.DrmConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object PluginRuntime {
    private val json = Json { ignoreUnknownKeys = true }
    private val scraperSemaphore = Semaphore(MAX_CONCURRENT_PLUGINS)
    private val activeRepoJobs = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.CopyOnWriteArrayList<Job>>()

    private data class ScraperHealthStats(
        val consecutiveTimeouts: Int = 0,
        val consecutiveFailures: Int = 0,
        val lastFailureAtMs: Long = 0L
    )

    private val scraperHealthMap = java.util.concurrent.ConcurrentHashMap<String, ScraperHealthStats>()
    private const val HEALTH_DECAY_WINDOW_MS = 10 * 60 * 1000L
    private const val OFFICIAL_TIMEOUT_MS = 25_000L
    private const val THIRD_PARTY_TIMEOUT_MS = 20_000L
    private const val DEGRADED_TIMEOUT_MS = 12_000L

    fun isScraperDegraded(scraperId: String): Boolean {
        val stats = scraperHealthMap[scraperId] ?: return false
        val expired = System.currentTimeMillis() - stats.lastFailureAtMs > HEALTH_DECAY_WINDOW_MS
        if (expired) return false
        return stats.consecutiveTimeouts >= 2 || stats.consecutiveFailures >= 3
    }

    fun recordScraperSuccess(scraperId: String) {
        if (scraperId.isNotBlank()) scraperHealthMap.remove(scraperId)
    }

    fun recordScraperTimeout(scraperId: String) {
        if (scraperId.isBlank()) return
        scraperHealthMap.compute(scraperId) { _, prev ->
            val now = System.currentTimeMillis()
            val base = if (prev != null && now - prev.lastFailureAtMs <= HEALTH_DECAY_WINDOW_MS) prev else ScraperHealthStats()
            base.copy(
                consecutiveTimeouts = base.consecutiveTimeouts + 1,
                consecutiveFailures = base.consecutiveFailures + 1,
                lastFailureAtMs = now
            )
        }
    }

    fun recordScraperError(scraperId: String) {
        if (scraperId.isBlank()) return
        scraperHealthMap.compute(scraperId) { _, prev ->
            val now = System.currentTimeMillis()
            val base = if (prev != null && now - prev.lastFailureAtMs <= HEALTH_DECAY_WINDOW_MS) prev else ScraperHealthStats()
            base.copy(
                consecutiveFailures = base.consecutiveFailures + 1,
                lastFailureAtMs = now
            )
        }
    }

    fun effectiveTimeoutMs(scraperId: String, isOfficial: Boolean): Long = when {
        isOfficial -> OFFICIAL_TIMEOUT_MS
        isScraperDegraded(scraperId) -> DEGRADED_TIMEOUT_MS
        else -> THIRD_PARTY_TIMEOUT_MS
    }

    fun resetHealthForTesting() {
        scraperHealthMap.clear()
    }

    fun registerRepoJob(repoId: String, job: Job) {
        if (repoId.isBlank()) return
        val list = activeRepoJobs.computeIfAbsent(repoId) { java.util.concurrent.CopyOnWriteArrayList() }
        list.add(job)
        job.invokeOnCompletion { list.remove(job) }
    }

    fun cancelJobsForRepo(repoId: String) {
        if (repoId.isBlank()) return
        activeRepoJobs.remove(repoId)?.forEach { job ->
            if (job.isActive) {
                job.cancel(CancellationException("Repository $repoId was deleted"))
            }
        }
    }

    suspend fun executePlugin(
        code: String,
        tmdbId: String,
        mediaType: String,
        season: Int? = null,
        episode: Int? = null,
        scraperId: String = "plugin",
        scraperSettingsJson: String = "{}",
        imdbId: String? = null,
        absoluteEpisode: Int? = null,
        title: String? = null,
        year: Int? = null,
        repoId: String = "",
        originalTitle: String? = null,
        alternativeTitles: Set<String> = emptySet(),
        tvdbId: Int? = null,
        seasonYear: Int? = null,
        seasonName: String? = null,
        malId: Int? = null,
        anilistId: Int? = null,
        romajiTitle: String? = null,
        englishTitle: String? = null,
        seasonSpecificTitle: String? = null,
        isOfficial: Boolean = false
    ): List<PluginRuntimeResult> {
        val timeoutMs = effectiveTimeoutMs(scraperId, isOfficial)
        return scraperSemaphore.withPermit {
            withContext(pluginDispatcher) {
                coroutineContext[Job]?.let { job ->
                    if (repoId.isNotBlank()) registerRepoJob(repoId, job)
                }
                try {
                    withTimeout(timeoutMs) {
                        val results = executePluginInternal(
                            code = code,
                            tmdbId = tmdbId,
                            mediaType = mediaType,
                            season = season,
                            episode = episode,
                            scraperId = scraperId,
                            scraperSettingsJson = scraperSettingsJson,
                            imdbId = imdbId,
                            absoluteEpisode = absoluteEpisode,
                            title = title,
                            year = year,
                            repoId = repoId,
                            originalTitle = originalTitle,
                            alternativeTitles = alternativeTitles,
                            tvdbId = tvdbId,
                            seasonYear = seasonYear,
                            seasonName = seasonName,
                            malId = malId,
                            anilistId = anilistId,
                            romajiTitle = romajiTitle,
                            englishTitle = englishTitle,
                            seasonSpecificTitle = seasonSpecificTitle,
                            timeoutMs = timeoutMs
                        )
                        if (results.isNotEmpty()) {
                            recordScraperSuccess(scraperId)
                        }
                        results
                    }
                } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                    recordScraperTimeout(scraperId)
                    android.util.Log.w("PluginRuntime", "Plugin $scraperId timed out after ${timeoutMs}ms")
                    emptyList()
                }
            }
        }
    }

    private suspend fun executePluginInternal(
        code: String,
        tmdbId: String,
        mediaType: String,
        season: Int?,
        episode: Int?,
        scraperId: String,
        scraperSettingsJson: String,
        imdbId: String? = null,
        absoluteEpisode: Int? = null,
        title: String? = null,
        year: Int? = null,
        repoId: String = "",
        originalTitle: String? = null,
        alternativeTitles: Set<String> = emptySet(),
        tvdbId: Int? = null,
        seasonYear: Int? = null,
        seasonName: String? = null,
        malId: Int? = null,
        anilistId: Int? = null,
        romajiTitle: String? = null,
        englishTitle: String? = null,
        seasonSpecificTitle: String? = null,
        timeoutMs: Long = PLUGIN_TIMEOUT_MS
    ): List<PluginRuntimeResult> {
        val jsRuntime = JsRuntime()
        val deferred = CompletableDeferred<String>()
        val callArgsJson = JsonObject(
            mapOf(
                "tmdbId" to JsonPrimitive(tmdbId),
                "mediaType" to JsonPrimitive(mediaType),
                "season" to (season?.let(::JsonPrimitive) ?: JsonNull),
                "episode" to (episode?.let(::JsonPrimitive) ?: JsonNull),
                "imdbId" to (imdbId?.let(::JsonPrimitive) ?: JsonNull),
                "absoluteEpisode" to (absoluteEpisode?.let(::JsonPrimitive) ?: JsonNull),
                "title" to (title?.let(::JsonPrimitive) ?: JsonNull),
                "year" to (year?.let(::JsonPrimitive) ?: JsonNull),
                "id" to JsonPrimitive(tmdbId),
                "originalTitle" to (originalTitle?.let(::JsonPrimitive) ?: JsonNull),
                "alternativeTitles" to kotlinx.serialization.json.JsonArray(alternativeTitles.map { JsonPrimitive(it) }),
                "tvdbId" to (tvdbId?.let(::JsonPrimitive) ?: JsonNull),
                "seasonYear" to (seasonYear?.let(::JsonPrimitive) ?: JsonNull),
                "seasonName" to (seasonName?.let(::JsonPrimitive) ?: JsonNull),
                "malId" to (malId?.let(::JsonPrimitive) ?: JsonNull),
                "anilistId" to (anilistId?.let(::JsonPrimitive) ?: JsonNull),
                "romajiTitle" to (romajiTitle?.let(::JsonPrimitive) ?: JsonNull),
                "englishTitle" to (englishTitle?.let(::JsonPrimitive) ?: JsonNull),
                "seasonSpecificTitle" to (seasonSpecificTitle?.let(::JsonPrimitive) ?: JsonNull)
            )
        ).toString()

        val domBridge = DomBridge()
        val hostRegistry = HostApiRegistry().apply {
            addModule(
                HostFunctions(
                    scraperId = scraperId,
                    scraperSettingsJson = scraperSettingsJson,
                    callArgsJson = callArgsJson,
                    onResult = { deferred.complete(it) }
                )
            )
            addModule(FetchBridge())
            addModule(UrlBridge())
            addModule(CryptoBridge())
            addModule(WasmBridge())
            addModule(domBridge)
        }

        try {
            jsRuntime.use(timeoutMs = timeoutMs) {
                hostRegistry.registerAll(this)
                evaluateCached({ JsRuntime.polyfillBytecode(this) }, JsBindings.staticPolyfillCode)
                evaluate<Any?>(wrapPluginModule(code))
                evaluateCached({ JsRuntime.callBytecode(this) }, JsBindings.staticCallCode)
                deferred.await()
            }
            return parseJsonResults(deferred.await(), scraperId, targetTitle = title)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            recordScraperError(scraperId)
            android.util.Log.e("PluginRuntime", "Error executing plugin $scraperId: ${e.message}", e)
            return emptyList()
        } finally {
            domBridge.clear()
        }
    }

    private fun wrapPluginModule(code: String): String = """
        var module = { exports: {} };
        var exports = module.exports;
        (function() {
            $code
        })();
    """.trimIndent()

    private suspend fun com.dokar.quickjs.QuickJs.evaluateCached(
        bytecode: com.dokar.quickjs.QuickJs.() -> ByteArray,
        source: String
    ) {
        val compiled = runCatching { bytecode() }.getOrNull()
        if (compiled != null) {
            evaluate<Any?>(compiled)
        } else {
            evaluate<Any?>(source)
        }
    }

    fun parseJsonResults(
        rawJson: String,
        scraperId: String = "plugin",
        targetTitle: String? = null
    ): List<PluginRuntimeResult> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val parsedElement = json.parseToJsonElement(rawJson)
            val jsonArray = when (parsedElement) {
                is JsonArray -> parsedElement
                is JsonObject -> {
                    (parsedElement["streams"] as? JsonArray)
                        ?: (parsedElement["results"] as? JsonArray)
                        ?: (parsedElement["data"] as? JsonArray)
                        ?: JsonArray(listOf(parsedElement))
                }
                else -> return emptyList()
            }

            jsonArray.mapNotNull { itemElement ->
                try {
                    val obj = itemElement as? JsonObject ?: return@mapNotNull null

                    // 1. Title Coalescing
                    val rawTitle = obj.string("title")
                    val rawName = obj.string("name")
                    val rawLabel = obj.string("label")
                    val rawDesc = obj.string("description")
                    val rawFilename = obj.string("filename")
                    val explicitRawTitle = obj.string("rawTitle") ?: obj.string("raw_title") ?: rawFilename

                    val inferredTitle = rawTitle
                        ?: rawName
                        ?: rawLabel
                        ?: rawDesc
                        ?: rawFilename
                        ?: targetTitle
                        ?: "$scraperId Stream"

                    val isGeneric = rawTitle == null ||
                            rawTitle.equals("Server", ignoreCase = true) ||
                            rawTitle.startsWith("Server ", ignoreCase = true) ||
                            rawTitle.equals("Auto", ignoreCase = true) ||
                            rawTitle.equals("Direct", ignoreCase = true) ||
                            rawTitle.equals("HLS", ignoreCase = true)

                    val cleanTitle = if (!targetTitle.isNullOrBlank() && isGeneric) {
                        targetTitle.trim()
                    } else {
                        inferredTitle.trim()
                    }
                    val finalName = rawName?.trim() ?: if (rawTitle != null && cleanTitle != rawTitle) rawTitle.trim() else null

                    // 2. Mutable headers & URL / infoHash extraction
                    val headersMap = mutableMapOf<String, String>()

                    // Top-level headers
                    (obj["headers"] as? JsonObject)?.forEach { (k, v) ->
                        (v as? JsonPrimitive)?.contentOrNull?.let { headersMap[k.trim()] = it.trim() }
                    }

                    // Top-level cookie
                    obj.string("cookie")?.let { cookieStr ->
                        if (cookieStr.isNotBlank()) headersMap["Cookie"] = cookieStr.trim()
                    }

                    // Check URL candidates: url, streamUrl, link, file, externalUrl, magnet, stream
                    var rawUrl: String? = null
                    val candidateFields = listOf("url", "streamUrl", "link", "file", "externalUrl", "magnet", "stream")
                    for (field in candidateFields) {
                        val valueElement = obj[field] ?: continue
                        when (valueElement) {
                            is JsonPrimitive -> {
                                val str = valueElement.contentOrNull?.trim()
                                if (!str.isNullOrBlank()) {
                                    rawUrl = str
                                    break
                                }
                            }
                            is JsonObject -> {
                                val nestedUrl = valueElement.string("url")
                                    ?: valueElement.string("link")
                                    ?: valueElement.string("file")
                                    ?: valueElement.string("streamUrl")
                                if (!nestedUrl.isNullOrBlank()) {
                                    rawUrl = nestedUrl.trim()
                                    (valueElement["headers"] as? JsonObject)?.forEach { (hk, hv) ->
                                        (hv as? JsonPrimitive)?.contentOrNull?.let { headersMap[hk.trim()] = it.trim() }
                                    }
                                    valueElement.string("cookie")?.let { cStr ->
                                        if (cStr.isNotBlank()) headersMap["Cookie"] = cStr.trim()
                                    }
                                    break
                                }
                            }
                            else -> {}
                        }
                    }

                    // Check infoHash
                    var infoHash = obj.string("infoHash")?.trim()

                    // Check clientResolve
                    val crObj = (obj["clientResolve"] as? JsonObject)
                        ?: ((obj["behaviorHints"] as? JsonObject)?.get("clientResolve") as? JsonObject)
                    if (crObj != null) {
                        val crInfoHash = crObj.string("infoHash")?.trim()
                        val crMagnet = (crObj.string("magnetUri") ?: crObj.string("magnet"))?.trim()
                        if (infoHash.isNullOrBlank() && !crInfoHash.isNullOrBlank()) {
                            infoHash = crInfoHash
                        }
                        if (rawUrl.isNullOrBlank() && !crMagnet.isNullOrBlank()) {
                            rawUrl = crMagnet
                        }
                    }

                    // Hoist behaviorHints proxyHeaders if present
                    val hintsObj = obj["behaviorHints"] as? JsonObject
                    val proxyHeaders = hintsObj?.get("proxyHeaders")
                    if (proxyHeaders is JsonObject) {
                        val reqHeaders = (proxyHeaders["request"] as? JsonObject)
                            ?: (proxyHeaders["headers"] as? JsonObject)
                            ?: proxyHeaders
                        reqHeaders.forEach { (k, v) ->
                            (v as? JsonPrimitive)?.contentOrNull?.let { headersMap[k.trim()] = it.trim() }
                        }
                    }

                    // Extract fileIdx if present
                    val fileIdx = parseIntegerMetric(obj, "fileIdx", "file_idx", "fileIndex", "index")
                        ?: hintsObj?.let { parseIntegerMetric(it, "fileIdx", "file_idx", "fileIndex", "index") }

                    // If rawUrl is missing/blank, but infoHash is present: synthesize magnet
                    if (rawUrl.isNullOrBlank() && !infoHash.isNullOrBlank()) {
                        rawUrl = "magnet:?xt=urn:btih:$infoHash"
                    }

                    // Drop item ONLY if both URL and infoHash are missing
                    if (rawUrl.isNullOrBlank() && infoHash.isNullOrBlank()) {
                        return@mapNotNull null
                    }
                    val finalUrl = rawUrl ?: "magnet:?xt=urn:btih:$infoHash"

                    // 3. Seeders & Peers regex coercion
                    val descStr = obj.string("description").orEmpty()
                    val seeders = parseIntegerMetric(obj, "seeders", "seeds")
                        ?: extractRegexMetric(cleanTitle, """(?:👤|👥|seeds?:?|seeders?:?)\s*(\d+)""")
                        ?: extractRegexMetric(rawName.orEmpty(), """(?:👤|👥|seeds?:?|seeders?:?)\s*(\d+)""")
                        ?: extractRegexMetric(descStr, """(?:👤|👥|seeds?:?|seeders?:?)\s*(\d+)""")

                    val peers = parseIntegerMetric(obj, "peers", "leechers")
                        ?: extractRegexMetric(cleanTitle, """(?:leechers?:?|peers?:?)\s*(\d+)""")
                        ?: extractRegexMetric(rawName.orEmpty(), """(?:leechers?:?|peers?:?)\s*(\d+)""")
                        ?: extractRegexMetric(descStr, """(?:leechers?:?|peers?:?)\s*(\d+)""")

                    // 4. Resolution parsing & fallback
                    val explicitQuality = obj.string("quality") ?: obj.string("resolution") ?: obj.string("res")
                    val combinedText = "$cleanTitle ${rawName.orEmpty()} $descStr ${explicitQuality.orEmpty()} $finalUrl"
                    val strippedForQuality = combinedText.replace(
                        Regex("""(?i)\b(?:4khdhub|ds4k|4k\s*remaster(?:ed)?|hdr10\+?|hdr|hdrip|hdts|hdtv|hdtc|hdcam)\b"""),
                        " "
                    )
                    val inferredQuality = when {
                        Regex("""(?i)\b2160p?\b""").containsMatchIn(combinedText) -> "4K"
                        Regex("""(?i)\b1440p?\b""").containsMatchIn(combinedText) -> "1440p"
                        Regex("""(?i)\b1080p?\b""").containsMatchIn(combinedText) -> "1080p"
                        Regex("""(?i)\b720p?\b""").containsMatchIn(combinedText) -> "720p"
                        Regex("""(?i)\b(480p?|576p?|360p?)\b""").containsMatchIn(combinedText) -> "480p"
                        Regex("""(?i)\b(4k|uhd)\b""").containsMatchIn(strippedForQuality) -> "4K"
                        Regex("""(?i)\b2k\b""").containsMatchIn(strippedForQuality) -> "1440p"
                        Regex("""(?i)\bfhd\b""").containsMatchIn(strippedForQuality) -> "1080p"
                        Regex("""(?i)\bhd\b""").containsMatchIn(strippedForQuality) -> "720p"
                        Regex("""(?i)\bsd\b""").containsMatchIn(strippedForQuality) -> "480p"
                        else -> null
                    }
                    val finalQuality = explicitQuality?.takeIf { it.isNotBlank() && !it.equals("Auto", ignoreCase = true) }
                        ?: inferredQuality
                        ?: "Auto"

                    // Size
                    val size = obj.string("size") ?: obj.string("fileSize")

                    // Language, provider, type, format, manifestContent
                    val language = obj.string("language") ?: obj.string("lang")
                    val provider = obj.string("provider") ?: scraperId
                    val type = obj.string("type")
                    val format = obj.string("format") ?: obj.string("container") ?: obj.string("mimeType")
                    val manifestContent = obj.string("manifestContent") ?: obj.string("manifest")

                    // Structured v3.1.0 optional metadata
                    val cleanDescription = rawDesc?.trim()?.takeIf { it.isNotBlank() }
                    val cleanServer = (obj.string("server") ?: obj.string("serverName"))?.trim()?.takeIf { it.isNotBlank() }
                    val cleanSubServer = (obj.string("subServer") ?: obj.string("sub_server") ?: obj.string("subserver"))?.trim()?.takeIf { it.isNotBlank() }
                    val cleanStreamType = (obj.string("streamType") ?: obj.string("stream_type"))?.trim()?.takeIf { it.isNotBlank() }
                    val cleanIsAdaptive = obj.boolean("isAdaptive") ?: obj.boolean("is_adaptive") ?: obj.boolean("adaptive")
                    val cleanHdrType = (obj.string("hdrType") ?: obj.string("hdr_type") ?: obj.string("hdr"))?.trim()?.takeIf { it.isNotBlank() }
                    val cleanCodec = (obj.string("codec") ?: obj.string("videoCodec") ?: obj.string("video_codec"))?.trim()?.takeIf { it.isNotBlank() }
                    val cleanAudioFormat = (obj.string("audioFormat") ?: obj.string("audio_format") ?: obj.string("audio"))?.trim()?.takeIf { it.isNotBlank() }
                    val cleanSourceType = (obj.string("sourceType") ?: obj.string("source_type") ?: obj.string("releaseType"))?.trim()?.takeIf { it.isNotBlank() }
                    val cleanTags = (obj["tags"] as? JsonArray)?.mapNotNull { tElem ->
                        (tElem as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    }?.distinct()?.takeIf { it.isNotEmpty() }

                    // Trackers extraction from trackers and sources arrays
                    val extractedTrackers = mutableListOf<String>()
                    (obj["trackers"] as? JsonArray)?.forEach { tElem ->
                        (tElem as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }?.let {
                            extractedTrackers.add(it)
                        }
                    }
                    (obj["sources"] as? JsonArray)?.forEach { sElem ->
                        (sElem as? JsonPrimitive)?.contentOrNull?.trim()?.let { srcStr ->
                            if (srcStr.startsWith("tracker:", ignoreCase = true)) {
                                val t = srcStr.substring(8).trim()
                                if (t.isNotBlank()) extractedTrackers.add(t)
                            } else if (srcStr.startsWith("udp://", ignoreCase = true) || srcStr.startsWith("http://", ignoreCase = true) || srcStr.startsWith("https://", ignoreCase = true)) {
                                extractedTrackers.add(srcStr)
                            }
                        }
                    }

                    // DRM configuration extraction
                    val drmObj = obj["drm"] as? JsonObject
                    val drmConfig = if (drmObj != null) {
                        val scheme = drmObj.string("scheme") ?: "clearkey"
                        val licenseUrl = drmObj.string("licenseUrl") ?: drmObj.string("url")
                        val drmHeaders = (drmObj["headers"] as? JsonObject)?.mapNotNull { (k, v) ->
                            (v as? JsonPrimitive)?.contentOrNull?.let { k.trim() to it.trim() }
                        }?.toMap() ?: emptyMap()
                        val clearKeys = (drmObj["clearKeys"] as? JsonObject)?.mapNotNull { (k, v) ->
                            (v as? JsonPrimitive)?.contentOrNull?.let { k.trim() to it.trim() }
                        }?.toMap() ?: emptyMap()
                        DrmConfig(
                            scheme = scheme,
                            licenseUrl = licenseUrl,
                            headers = drmHeaders,
                            clearKeys = clearKeys
                        )
                    } else null

                    // 5. Tolerant Subtitle Parsing
                    val subtitlesList = mutableListOf<PluginSubtitleResult>()
                    val rawSubs = obj["subtitles"] as? JsonArray
                    rawSubs?.forEach { subElem ->
                        try {
                            val subObj = subElem as? JsonObject ?: return@forEach
                            val subUrl = subObj.string("url") ?: subObj.string("file") ?: subObj.string("link") ?: return@forEach
                            if (subUrl.isBlank()) return@forEach
                            val subLang = subObj.string("language") ?: subObj.string("lang") ?: subObj.string("label") ?: "und"
                            val subName = subObj.string("name") ?: subObj.string("title")
                            val subMime = subObj.string("mimeType") ?: subObj.string("format")
                            val subHeaders = (subObj["headers"] as? JsonObject)?.mapNotNull { (sk, sv) ->
                                (sv as? JsonPrimitive)?.contentOrNull?.let { sk.trim() to it.trim() }
                            }?.toMap()
                            subtitlesList.add(
                                PluginSubtitleResult(
                                    url = subUrl.trim(),
                                    language = subLang.trim(),
                                    name = subName?.trim(),
                                    headers = subHeaders,
                                    mimeType = subMime?.trim()
                                )
                            )
                        } catch (_: Exception) {}
                    }

                    PluginRuntimeResult(
                        title = cleanTitle,
                        name = finalName ?: rawName,
                        url = finalUrl,
                        quality = finalQuality,
                        size = size?.trim(),
                        language = language?.trim(),
                        provider = provider,
                        type = type?.trim(),
                        seeders = seeders,
                        peers = peers,
                        infoHash = infoHash,
                        fileIdx = fileIdx,
                        headers = if (headersMap.isNotEmpty()) headersMap else null,
                        subtitles = if (subtitlesList.isNotEmpty()) subtitlesList else null,
                        format = format?.trim(),
                        trackers = if (extractedTrackers.isNotEmpty()) extractedTrackers.distinct() else null,
                        drm = drmConfig,
                        manifestContent = manifestContent?.trim(),
                        rawTitle = explicitRawTitle?.trim(),
                        description = cleanDescription,
                        server = cleanServer,
                        subServer = cleanSubServer,
                        streamType = cleanStreamType,
                        isAdaptive = cleanIsAdaptive,
                        hdrType = cleanHdrType,
                        codec = cleanCodec,
                        audioFormat = cleanAudioFormat,
                        sourceType = cleanSourceType,
                        tags = cleanTags
                    )
                } catch (e: Exception) {
                    android.util.Log.w("PluginRuntime", "Skipping malformed stream item from $scraperId: ${e.message}")
                    null
                }
            }
        }.getOrElse { e ->
            android.util.Log.w("PluginRuntime", "Failed to parse JSON results from $scraperId: ${e.message}")
            emptyList()
        }
    }

    private fun JsonObject.string(name: String): String? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        if (!primitive.isString && primitive.content.equals("null", ignoreCase = true)) return null
        return primitive.contentOrNull
    }

    private fun JsonObject.boolean(name: String): Boolean? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        return primitive.booleanOrNull ?: primitive.contentOrNull?.trim()?.toBooleanStrictOrNull()
    }

    private fun parseIntegerMetric(obj: JsonObject, vararg keys: String): Int? {
        for (k in keys) {
            val elem = obj[k] ?: continue
            if (elem is JsonPrimitive) {
                elem.intOrNull?.let { return it }
                val str = elem.contentOrNull ?: continue
                val num = Regex("""\b(\d+)\b""").find(str)?.groupValues?.get(1)?.toIntOrNull()
                if (num != null) return num
            }
        }
        return null
    }

    private fun extractRegexMetric(text: String, regexPattern: String): Int? {
        if (text.isBlank()) return null
        return Regex(regexPattern, RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toIntOrNull()
    }
}
