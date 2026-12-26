package com.kuneplay.app.core.util

import androidx.compose.runtime.Immutable
import com.kuneplay.app.core.model.CastMember
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaTrailer
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.network.DohDns
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

@Immutable
@Serializable
data class PersonProfile(
    val id: String,
    val name: String,
    val biography: String?,
    val knownForDepartment: String?,
    val profileUrl: String?,
    val birthday: String?,
    val deathday: String?,
    val placeOfBirth: String?,
    val knownFor: List<MediaItem>
)

@Immutable
@Serializable
data class SeasonExtras(
    val seasonPosterUrl: String?,
    val episodeRatings: Map<Int, String>
)

@Immutable
@Serializable
data class BrandBadgeItem(
    val id: Int,
    val name: String,
    val logoUrl: String?
)

@Immutable
@Serializable
data class MediaProviderBranding(
    val studios: List<BrandBadgeItem> = emptyList(),
    val networks: List<BrandBadgeItem> = emptyList(),
    val watchProviders: List<BrandBadgeItem> = emptyList(),
    val region: String = "US"
) {
    val isEmpty: Boolean
        get() = studios.isEmpty() && networks.isEmpty() && watchProviders.isEmpty()
}

/**
 * Additive TMDB person, season extras (poster + episode ratings), studio/OTT branding,
 * and YouTube oEmbed title client kept separate from the protected TmdbBridge.
 */
object TmdbMediaExtrasClient {

    private const val MAX_PERSON_CACHE = 64
    private const val MAX_SEASON_CACHE = 64
    private const val MAX_BRANDING_CACHE = 64
    private const val MAX_TITLE_CACHE = 200
    private const val BRANDING_DISK_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val SEASON_DISK_TTL_MS = 3L * 24L * 60L * 60L * 1000L
    private const val PERSON_DISK_TTL_MS = 14L * 24L * 60L * 60L * 1000L
    private const val MAX_DISK_FILES_PER_DIR = 220
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Serializable
    private data class DiskBrandingSnapshot(val savedAtMs: Long, val value: MediaProviderBranding)

    @Serializable
    private data class DiskSeasonExtrasSnapshot(val savedAtMs: Long, val value: SeasonExtras)

    @Serializable
    private data class DiskPersonSnapshot(val savedAtMs: Long, val value: PersonProfile)

    @Serializable
    private data class DiskStringMapSnapshot(val savedAtMs: Long, val entries: Map<String, String>)

    @Volatile
    private var diskCacheDir: File? = null

    private val personNameToIdCache = ConcurrentHashMap<String, String>()
    private val personNameWriteLock = Any()
    private val inFlightRequests = ConcurrentHashMap<String, CompletableDeferred<Any?>>()

    private val defaultHttpClient: OkHttpClient
        get() = DohDns.metadataClient.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

    fun initDiskCache(cacheRootDir: File) {
        runCatching {
            val dir = File(File(cacheRootDir, TmdbBridge.DISK_CACHE_DIR_NAME), "extras")
            if (!dir.exists()) dir.mkdirs()
            val nameMapFile = File(dir, "person_name_map.json")
            if (nameMapFile.exists()) {
                runCatching {
                    val snap = json.decodeFromString(DiskStringMapSnapshot.serializer(), nameMapFile.readText())
                    if (System.currentTimeMillis() - snap.savedAtMs < PERSON_DISK_TTL_MS) {
                        personNameToIdCache.putAll(snap.entries)
                    }
                }
            }
            diskCacheDir = dir
        }
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> coalesceInFlight(key: String, block: suspend () -> T): T {
        inFlightRequests[key]?.let { return it.await() as T }
        val created = CompletableDeferred<Any?>()
        val prior = inFlightRequests.putIfAbsent(key, created)
        if (prior != null) return prior.await() as T
        return try {
            val res = block()
            created.complete(res)
            res
        } catch (t: Throwable) {
            created.completeExceptionally(t)
            throw t
        } finally {
            inFlightRequests.remove(key, created)
        }
    }

    private fun sanitizeFileToken(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun writeFileAtomically(dir: File, name: String, content: String) {
        if (!dir.exists()) dir.mkdirs()
        val target = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        try {
            tmp.writeText(content)
            if (!tmp.renameTo(target)) target.writeText(content)
        } finally {
            runCatching { if (tmp.exists()) tmp.delete() }
        }
    }

    private fun pruneDirIfNeeded(dir: File) {
        runCatching {
            val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
            if (files.size <= MAX_DISK_FILES_PER_DIR) return
            files.sortedBy { it.lastModified() }
                .take((files.size - MAX_DISK_FILES_PER_DIR + 24).coerceAtMost(files.size))
                .forEach { runCatching { it.delete() } }
        }
    }

    private fun persistPersonNameMap() {
        val dir = diskCacheDir ?: return
        runCatching {
            synchronized(personNameWriteLock) {
                val snap = DiskStringMapSnapshot(
                    savedAtMs = System.currentTimeMillis(),
                    entries = HashMap(personNameToIdCache)
                )
                writeFileAtomically(dir, "person_name_map.json", json.encodeToString(DiskStringMapSnapshot.serializer(), snap))
            }
        }
    }

    private fun readDiskBranding(key: String): MediaProviderBranding? {
        val dir = diskCacheDir ?: return null
        return runCatching {
            val file = File(File(dir, "branding"), "${sanitizeFileToken(key)}.json")
            if (!file.exists()) return null
            val snap = json.decodeFromString(DiskBrandingSnapshot.serializer(), file.readText())
            if (System.currentTimeMillis() - snap.savedAtMs < BRANDING_DISK_TTL_MS) snap.value else null
        }.getOrNull()
    }

    private fun writeDiskBranding(key: String, value: MediaProviderBranding) {
        val dir = diskCacheDir ?: return
        runCatching {
            val sub = File(dir, "branding")
            val snap = DiskBrandingSnapshot(System.currentTimeMillis(), value)
            writeFileAtomically(sub, "${sanitizeFileToken(key)}.json", json.encodeToString(DiskBrandingSnapshot.serializer(), snap))
            pruneDirIfNeeded(sub)
        }
    }

    private fun readDiskSeasonExtras(key: String): SeasonExtras? {
        val dir = diskCacheDir ?: return null
        return runCatching {
            val file = File(File(dir, "seasons"), "${sanitizeFileToken(key)}.json")
            if (!file.exists()) return null
            val snap = json.decodeFromString(DiskSeasonExtrasSnapshot.serializer(), file.readText())
            if (System.currentTimeMillis() - snap.savedAtMs < SEASON_DISK_TTL_MS) snap.value else null
        }.getOrNull()
    }

    private fun writeDiskSeasonExtras(key: String, value: SeasonExtras) {
        val dir = diskCacheDir ?: return
        runCatching {
            val sub = File(dir, "seasons")
            val snap = DiskSeasonExtrasSnapshot(System.currentTimeMillis(), value)
            writeFileAtomically(sub, "${sanitizeFileToken(key)}.json", json.encodeToString(DiskSeasonExtrasSnapshot.serializer(), snap))
            pruneDirIfNeeded(sub)
        }
    }

    private fun readDiskPerson(personId: String): PersonProfile? {
        val dir = diskCacheDir ?: return null
        return runCatching {
            val file = File(File(dir, "persons"), "${sanitizeFileToken(personId)}.json")
            if (!file.exists()) return null
            val snap = json.decodeFromString(DiskPersonSnapshot.serializer(), file.readText())
            if (System.currentTimeMillis() - snap.savedAtMs < PERSON_DISK_TTL_MS) snap.value else null
        }.getOrNull()
    }

    private fun writeDiskPerson(personId: String, value: PersonProfile) {
        val dir = diskCacheDir ?: return
        runCatching {
            val sub = File(dir, "persons")
            val snap = DiskPersonSnapshot(System.currentTimeMillis(), value)
            writeFileAtomically(sub, "${sanitizeFileToken(personId)}.json", json.encodeToString(DiskPersonSnapshot.serializer(), snap))
            pruneDirIfNeeded(sub)
        }
    }

    /**
     * Zero-network lookup checking both in-memory and 7-day disk caches for studio/OTT branding.
     */
    suspend fun loadCachedMediaBranding(
        mediaId: String,
        imdbId: String?,
        type: MediaType,
        region: String = defaultWatchRegion()
    ): MediaProviderBranding? = withContext(Dispatchers.IO) {
        if (type == MediaType.LIVE_TV) return@withContext null
        val isTv = type == MediaType.TV_SERIES || type == MediaType.ANIME
        val kind = if (isTv) "tv" else "movie"
        val normRegion = region.trim().uppercase(Locale.US).takeIf { it.length == 2 } ?: "US"
        val tmdbId = resolveCachedTmdbIdOnly(mediaId, imdbId, isTv) ?: return@withContext null
        val cacheKey = "$kind:$tmdbId:$normRegion"
        synchronized(brandingCacheLock) {
            brandingCache[cacheKey]?.let { return@withContext it }
        }
        val diskHit = readDiskBranding(cacheKey)
        if (diskHit != null) {
            synchronized(brandingCacheLock) {
                brandingCache[cacheKey] = diskHit
            }
        }
        diskHit
    }

    private val personCacheLock = Any()
    private val personCache = object : LinkedHashMap<String, PersonProfile>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PersonProfile>?): Boolean =
            size > MAX_PERSON_CACHE
    }

    private val seasonCacheLock = Any()
    private val seasonCache = object : LinkedHashMap<String, SeasonExtras>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SeasonExtras>?): Boolean =
            size > MAX_SEASON_CACHE
    }

    private val brandingCacheLock = Any()
    private val brandingCache = object : LinkedHashMap<String, MediaProviderBranding>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MediaProviderBranding>?): Boolean =
            size > MAX_BRANDING_CACHE
    }

    private val imdbToTmdbCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val youtubeTitleCacheLock = Any()
    private val youtubeTitleCache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
            size > MAX_TITLE_CACHE
    }

    private val youtubeIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val youtubeWatchRegex = Regex("""(?:v=|youtu\.be/|embed/|shorts/)([A-Za-z0-9_-]{11})""")

    fun extractYoutubeKey(urlOrKey: String?): String? {
        val trimmed = urlOrKey?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (youtubeIdRegex.matches(trimmed)) return trimmed
        return youtubeWatchRegex.find(trimmed)?.groupValues?.getOrNull(1)
    }

    fun youtubeThumbnailUrl(key: String): String =
        "https://img.youtube.com/vi/$key/hqdefault.jpg"

    fun resolveTrailers(detail: MediaDetail): List<MediaTrailer> {
        if (detail.trailers.isNotEmpty()) {
            return detail.trailers.distinctBy { it.youtubeKey ?: it.url }
        }
        val singleUrl = detail.trailerUrl?.takeIf { it.isNotBlank() } ?: return emptyList()
        val key = extractYoutubeKey(singleUrl)
        return listOf(
            MediaTrailer(
                id = key ?: singleUrl,
                url = singleUrl,
                title = "Official Trailer",
                type = "Trailer",
                thumbnailUrl = key?.let(::youtubeThumbnailUrl) ?: detail.backdropUrl,
                youtubeKey = key
            )
        )
    }

    suspend fun fetchPersonProfile(
        castMember: CastMember,
        client: OkHttpClient = defaultHttpClient
    ): PersonProfile? = withContext(Dispatchers.IO) {
        val cleanId = castMember.id.trim()
        val cleanName = castMember.name.trim()
        if (cleanId.isBlank() && cleanName.isBlank()) return@withContext null

        val isNumericId = cleanId.isNotEmpty() && cleanId.all { it.isDigit() }
        val lowerName = cleanName.lowercase(Locale.US)
        val cacheKey = if (isNumericId) "id:$cleanId" else "name:$lowerName"
        synchronized(personCacheLock) {
            personCache[cacheKey]?.let { return@withContext it }
        }

        val knownNumericId = when {
            isNumericId -> cleanId
            lowerName.isNotBlank() -> personNameToIdCache[lowerName]
            else -> null
        }
        if (!knownNumericId.isNullOrBlank()) {
            val numericCacheKey = "id:$knownNumericId"
            synchronized(personCacheLock) {
                personCache[numericCacheKey]?.let { hit ->
                    personCache[cacheKey] = hit
                    return@withContext hit
                }
            }
            readDiskPerson(knownNumericId)?.let { diskHit ->
                synchronized(personCacheLock) {
                    personCache[numericCacheKey] = diskHit
                    personCache[cacheKey] = diskHit
                }
                return@withContext diskHit
            }
        }

        coalesceInFlight("person:$cacheKey") {
            synchronized(personCacheLock) {
                personCache[cacheKey]?.let { return@coalesceInFlight it }
            }
            if (TmdbBridge.isQuotaLimited()) return@coalesceInFlight null

            val apiKey = TmdbBridge.DEFAULT_API_KEY
            val resolvedId = knownNumericId
                ?: searchPersonId(cleanName, apiKey, client)?.also { foundId ->
                    if (lowerName.isNotBlank()) {
                        personNameToIdCache[lowerName] = foundId
                        persistPersonNameMap()
                    }
                }
                ?: return@coalesceInFlight null

            val numericCacheKey = "id:$resolvedId"
            synchronized(personCacheLock) {
                personCache[numericCacheKey]?.let { hit ->
                    personCache[cacheKey] = hit
                    return@coalesceInFlight hit
                }
            }
            readDiskPerson(resolvedId)?.let { diskHit ->
                synchronized(personCacheLock) {
                    personCache[numericCacheKey] = diskHit
                    personCache[cacheKey] = diskHit
                }
                return@coalesceInFlight diskHit
            }

            val url = appendApiKey(
                "${TmdbBridge.BASE_URL}/person/$resolvedId?append_to_response=combined_credits&language=en-US",
                apiKey
            )
            val body = executeGet(url, client) ?: return@coalesceInFlight null
            val profile = parsePersonProfile(body, castMember) ?: return@coalesceInFlight null

            synchronized(personCacheLock) {
                personCache[numericCacheKey] = profile
                personCache[cacheKey] = profile
            }
            writeDiskPerson(resolvedId, profile)
            profile
        }
    }

    suspend fun fetchSeasonExtras(
        mediaId: String,
        imdbId: String?,
        seasonNumber: Int,
        client: OkHttpClient = defaultHttpClient
    ): SeasonExtras? = withContext(Dispatchers.IO) {
        if (seasonNumber <= 0) return@withContext null
        val cachedTmdb = resolveCachedTmdbIdOnly(mediaId, imdbId, isTv = true)
        if (cachedTmdb != null) {
            val cacheKey = "$cachedTmdb:$seasonNumber"
            synchronized(seasonCacheLock) {
                seasonCache[cacheKey]?.let { return@withContext it }
            }
            readDiskSeasonExtras(cacheKey)?.let { diskHit ->
                synchronized(seasonCacheLock) { seasonCache[cacheKey] = diskHit }
                return@withContext diskHit
            }
        }
        if (TmdbBridge.isQuotaLimited()) return@withContext null

        val apiKey = TmdbBridge.DEFAULT_API_KEY
        val tmdbId = cachedTmdb ?: resolveTmdbId(mediaId, imdbId, isTv = true, apiKey = apiKey, client = client)
            ?: return@withContext null

        val cacheKey = "$tmdbId:$seasonNumber"
        synchronized(seasonCacheLock) {
            seasonCache[cacheKey]?.let { return@withContext it }
        }
        readDiskSeasonExtras(cacheKey)?.let { diskHit ->
            synchronized(seasonCacheLock) { seasonCache[cacheKey] = diskHit }
            return@withContext diskHit
        }

        coalesceInFlight("season:$cacheKey") {
            synchronized(seasonCacheLock) {
                seasonCache[cacheKey]?.let { return@coalesceInFlight it }
            }
            // Canonical season URL aligned with TmdbBridge.fetchTmdbSeasons so OkHttp disk cache shares entries.
            val url = appendApiKey(
                "${TmdbBridge.BASE_URL}/tv/$tmdbId/season/$seasonNumber",
                apiKey
            )
            val body = executeGet(url, client) ?: return@coalesceInFlight null
            val extras = parseSeasonExtras(body) ?: return@coalesceInFlight null

            synchronized(seasonCacheLock) {
                seasonCache[cacheKey] = extras
            }
            writeDiskSeasonExtras(cacheKey, extras)
            extras
        }
    }

    suspend fun fetchMediaBranding(
        mediaId: String,
        imdbId: String?,
        type: MediaType,
        region: String = defaultWatchRegion(),
        client: OkHttpClient = defaultHttpClient
    ): MediaProviderBranding? = withContext(Dispatchers.IO) {
        if (type == MediaType.LIVE_TV) return@withContext null
        val isTv = type == MediaType.TV_SERIES || type == MediaType.ANIME
        val kind = if (isTv) "tv" else "movie"
        val normRegion = region.trim().uppercase(Locale.US).takeIf { it.length == 2 } ?: "US"

        val cachedTmdb = resolveCachedTmdbIdOnly(mediaId, imdbId, isTv)
        if (cachedTmdb != null) {
            val cacheKey = "$kind:$cachedTmdb:$normRegion"
            synchronized(brandingCacheLock) {
                brandingCache[cacheKey]?.let { return@withContext it }
            }
            readDiskBranding(cacheKey)?.let { diskHit ->
                synchronized(brandingCacheLock) { brandingCache[cacheKey] = diskHit }
                return@withContext diskHit
            }
        }
        if (TmdbBridge.isQuotaLimited()) return@withContext null

        val apiKey = TmdbBridge.DEFAULT_API_KEY
        val tmdbId = cachedTmdb ?: resolveTmdbId(mediaId, imdbId, isTv = isTv, apiKey = apiKey, client = client)
            ?: return@withContext null

        val cacheKey = "$kind:$tmdbId:$normRegion"
        synchronized(brandingCacheLock) {
            brandingCache[cacheKey]?.let { return@withContext it }
        }
        readDiskBranding(cacheKey)?.let { diskHit ->
            synchronized(brandingCacheLock) { brandingCache[cacheKey] = diskHit }
            return@withContext diskHit
        }

        coalesceInFlight("branding:$cacheKey") {
            synchronized(brandingCacheLock) {
                brandingCache[cacheKey]?.let { return@coalesceInFlight it }
            }
            val url = appendApiKey(
                "${TmdbBridge.BASE_URL}/$kind/$tmdbId?append_to_response=watch/providers&language=en-US",
                apiKey
            )
            val body = executeGet(url, client) ?: return@coalesceInFlight null
            val branding = parseMediaBranding(body, isTv = isTv, preferredRegion = normRegion)
                ?: return@coalesceInFlight null

            synchronized(brandingCacheLock) {
                brandingCache[cacheKey] = branding
            }
            writeDiskBranding(cacheKey, branding)
            branding
        }
    }

    private fun defaultWatchRegion(): String =
        Locale.getDefault().country.uppercase(Locale.US).takeIf { it.length == 2 } ?: "US"

    private fun resolveCachedTmdbIdOnly(
        mediaId: String,
        imdbId: String?,
        isTv: Boolean
    ): String? {
        val cleanMediaId = mediaId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (cleanMediaId.isNotEmpty() && cleanMediaId.all { it.isDigit() }) return cleanMediaId
        val cleanImdbId = imdbId?.trim()?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: cleanMediaId.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: return null
        val kind = if (isTv) "tv" else "movie"
        return imdbToTmdbCache["$kind:$cleanImdbId"]
            ?: TmdbBridge.getCachedTmdbIdByImdb(cleanImdbId)?.also {
                imdbToTmdbCache["$kind:$cleanImdbId"] = it
            }
    }

    private fun resolveTmdbId(
        mediaId: String,
        imdbId: String?,
        isTv: Boolean,
        apiKey: String,
        client: OkHttpClient
    ): String? {
        resolveCachedTmdbIdOnly(mediaId, imdbId, isTv)?.let { return it }
        val cleanMediaId = mediaId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        val cleanImdbId = imdbId?.trim()?.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: cleanMediaId.takeIf { it.startsWith("tt", ignoreCase = true) }
            ?: return null
        val kind = if (isTv) "tv" else "movie"
        val key = "$kind:$cleanImdbId"
        return findTmdbIdByImdb(cleanImdbId, isTv, apiKey, client)?.also {
            imdbToTmdbCache[key] = it
            TmdbBridge.recordIdMapping(it, cleanImdbId, isTv)
        }
    }

    private fun findTmdbIdByImdb(
        imdbId: String,
        isTv: Boolean,
        apiKey: String,
        client: OkHttpClient
    ): String? {
        val url = appendApiKey(
            "${TmdbBridge.BASE_URL}/find/$imdbId?external_source=imdb_id",
            apiKey
        )
        val body = executeGet(url, client) ?: return null
        val field = if (isTv) "tv_results" else "movie_results"
        return runCatching {
            val root = json.parseToJsonElement(body) as? JsonObject ?: return null
            val results = root[field] as? JsonArray ?: return null
            results.filterIsInstance<JsonObject>().firstOrNull()?.nonBlankString("id")
        }.getOrNull()
    }

    internal fun parseMediaBranding(
        payload: String,
        isTv: Boolean,
        preferredRegion: String = "US"
    ): MediaProviderBranding? = runCatching {
        val root = json.parseToJsonElement(payload) as? JsonObject ?: return null

        fun parseCompanyList(arrayKey: String, limit: Int): List<BrandBadgeItem> {
            val arr = root[arrayKey] as? JsonArray ?: return emptyList()
            val seenNames = HashSet<String>()
            val parsed = arr.filterIsInstance<JsonObject>().mapNotNull { obj ->
                val name = obj.nonBlankString("name") ?: return@mapNotNull null
                if (!seenNames.add(name.lowercase(Locale.US))) return@mapNotNull null
                val id = (obj["id"] as? JsonPrimitive)?.intOrNull ?: name.hashCode()
                val logoUrl = obj.nonBlankString("logo_path")
                    ?.let { "https://image.tmdb.org/t/p/w185$it" }
                BrandBadgeItem(id = id, name = name, logoUrl = logoUrl)
            }
            return parsed
                .sortedByDescending { !it.logoUrl.isNullOrBlank() }
                .take(limit)
        }

        val studios = parseCompanyList("production_companies", limit = 3)
        val networks = if (isTv) parseCompanyList("networks", limit = 3) else emptyList()

        val watchResults = ((root["watch/providers"] as? JsonObject)?.get("results") as? JsonObject)
        val normRegion = preferredRegion.trim().uppercase(Locale.US).takeIf { it.length == 2 } ?: "US"

        fun extractProvidersForRegion(code: String): List<BrandBadgeItem> {
            val regionObj = watchResults?.get(code) as? JsonObject ?: return emptyList()
            val flatrate = (regionObj["flatrate"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
            val free = (regionObj["free"] as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
            val pool = if (flatrate.isNotEmpty()) flatrate else free
            val seen = HashSet<String>()
            return pool.mapNotNull { obj ->
                val name = obj.nonBlankString("provider_name") ?: return@mapNotNull null
                if (!seen.add(name.lowercase(Locale.US))) return@mapNotNull null
                val id = (obj["provider_id"] as? JsonPrimitive)?.intOrNull ?: name.hashCode()
                val logoUrl = obj.nonBlankString("logo_path")
                    ?.let { "https://image.tmdb.org/t/p/w92$it" }
                val priority = (obj["display_priority"] as? JsonPrimitive)?.intOrNull ?: 999
                Triple(priority, name, BrandBadgeItem(id = id, name = name, logoUrl = logoUrl))
            }
                .sortedBy { it.first }
                .take(4)
                .map { it.third }
        }

        val regionalProviders = extractProvidersForRegion(normRegion)
        val (resolvedRegion, watchProviders) = when {
            regionalProviders.isNotEmpty() -> normRegion to regionalProviders
            normRegion != "US" -> {
                val usProviders = extractProvidersForRegion("US")
                if (usProviders.isNotEmpty()) "US" to usProviders else normRegion to emptyList()
            }
            else -> normRegion to emptyList()
        }

        val result = MediaProviderBranding(
            studios = studios,
            networks = networks,
            watchProviders = watchProviders,
            region = resolvedRegion
        )
        if (result.isEmpty) null else result
    }.getOrNull()

    internal fun parseSeasonExtras(payload: String): SeasonExtras? = runCatching {
        val root = json.parseToJsonElement(payload) as? JsonObject ?: return null
        val posterUrl = root.nonBlankString("poster_path")
            ?.let { "https://image.tmdb.org/t/p/w342$it" }
        val ratings = LinkedHashMap<Int, String>()
        val episodes = root["episodes"] as? JsonArray
        if (episodes != null) {
            for (elem in episodes) {
                val ep = elem as? JsonObject ?: continue
                val epNum = (ep["episode_number"] as? JsonPrimitive)?.intOrNull ?: continue
                val voteAvg = (ep["vote_average"] as? JsonPrimitive)?.doubleOrNull ?: continue
                val voteCount = (ep["vote_count"] as? JsonPrimitive)?.intOrNull ?: 1
                if (voteAvg > 0.0 && voteCount > 0) {
                    ratings[epNum] = String.format(Locale.US, "%.1f", voteAvg)
                }
            }
        }
        if (posterUrl == null && ratings.isEmpty()) return null
        SeasonExtras(seasonPosterUrl = posterUrl, episodeRatings = ratings)
    }.getOrNull()

    suspend fun fetchYoutubeTitle(
        youtubeKey: String,
        client: OkHttpClient = defaultHttpClient
    ): String? = withContext(Dispatchers.IO) {
        val cleanKey = extractYoutubeKey(youtubeKey) ?: return@withContext null
        synchronized(youtubeTitleCacheLock) {
            youtubeTitleCache[cleanKey]?.let { return@withContext it }
        }
        val watchUrl = URLEncoder.encode("https://www.youtube.com/watch?v=$cleanKey", "UTF-8")
        val oembedUrl = "https://www.youtube.com/oembed?url=$watchUrl&format=json"
        val body = executeGet(oembedUrl, client) ?: return@withContext null
        val title = runCatching {
            val obj = json.parseToJsonElement(body) as? JsonObject
            obj.nonBlankString("title")
        }.getOrNull() ?: return@withContext null

        synchronized(youtubeTitleCacheLock) {
            youtubeTitleCache[cleanKey] = title
        }
        title
    }

    private fun searchPersonId(
        name: String,
        apiKey: String,
        client: OkHttpClient
    ): String? {
        if (name.isBlank()) return null
        val encoded = URLEncoder.encode(name, "UTF-8")
        val url = appendApiKey(
            "${TmdbBridge.BASE_URL}/search/person?query=$encoded&include_adult=false&language=en-US",
            apiKey
        )
        val body = executeGet(url, client) ?: return null
        return runCatching {
            val root = json.parseToJsonElement(body) as? JsonObject ?: return null
            val results = root["results"] as? JsonArray ?: return null
            val targetLower = name.lowercase(Locale.US)
            val best = results
                .filterIsInstance<JsonObject>()
                .sortedWith(
                    compareByDescending<JsonObject> { obj ->
                        val n = obj.nonBlankString("name")?.lowercase(Locale.US)
                        when {
                            n == targetLower -> 2
                            n?.contains(targetLower) == true -> 1
                            else -> 0
                        }
                    }.thenByDescending { obj ->
                        (obj["popularity"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
                    }
                )
                .firstOrNull() ?: return null
            best.nonBlankString("id")
        }.getOrNull()
    }

    internal fun parsePersonProfile(
        payload: String,
        fallbackCast: CastMember
    ): PersonProfile? = runCatching {
        val root = json.parseToJsonElement(payload) as? JsonObject ?: return null
        val id = root.nonBlankString("id") ?: fallbackCast.id
        val name = root.nonBlankString("name") ?: fallbackCast.name
        val biography = root.nonBlankString("biography")
        val department = root.nonBlankString("known_for_department")
        val profileUrl = root.nonBlankString("profile_path")
            ?.let { "https://image.tmdb.org/t/p/w500$it" }
            ?: fallbackCast.profileUrl
        val birthday = root.nonBlankString("birthday")
        val deathday = root.nonBlankString("deathday")
        val placeOfBirth = root.nonBlankString("place_of_birth")

        val credits = root["combined_credits"] as? JsonObject
        val castCredits = (credits?.get("cast") as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
        val crewCredits = (credits?.get("crew") as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty()
        val primaryPool = if (
            castCredits.size >= 4 ||
            (!department.equals("Directing", ignoreCase = true) && !department.equals("Writing", ignoreCase = true))
        ) {
            castCredits
        } else {
            castCredits + crewCredits
        }

        val knownFor = rankKnownForCredits(primaryPool, limit = 12)
        PersonProfile(
            id = id,
            name = name,
            biography = biography,
            knownForDepartment = department,
            profileUrl = profileUrl,
            birthday = birthday,
            deathday = deathday,
            placeOfBirth = placeOfBirth,
            knownFor = knownFor
        )
    }.getOrNull()

    internal fun rankKnownForCredits(
        credits: List<JsonObject>,
        limit: Int = 12
    ): List<MediaItem> {
        data class ScoredCredit(val item: MediaItem, val score: Double)

        val seenKeys = HashSet<String>()
        val scored = ArrayList<ScoredCredit>(credits.size)

        for (obj in credits) {
            val mediaTypeRaw = obj.nonBlankString("media_type")?.lowercase(Locale.US) ?: continue
            if (mediaTypeRaw != "movie" && mediaTypeRaw != "tv") continue
            val tmdbId = obj.nonBlankString("id") ?: continue
            val dedupeKey = "$mediaTypeRaw:$tmdbId"
            if (!seenKeys.add(dedupeKey)) continue

            val posterPath = obj.nonBlankString("poster_path") ?: continue
            val title = obj.nonBlankString("title") ?: obj.nonBlankString("name") ?: continue
            val voteCount = (obj["vote_count"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
            val popularity = (obj["popularity"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
            val voteAvg = (obj["vote_average"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
            val character = obj.nonBlankString("character")?.lowercase(Locale.US).orEmpty()

            val isTalkOrSelf = character.contains("self") ||
                character.contains("archive footage") ||
                character.contains("uncredited") ||
                character.contains("host") ||
                character.contains("guest")
            val episodeCount = (obj["episode_count"] as? JsonPrimitive)?.intOrNull ?: 1
            val genreIds = (obj["genre_ids"] as? JsonArray)
                ?.mapNotNull { (it as? JsonPrimitive)?.intOrNull }
                .orEmpty()
            val isTalkShow = 10767 in genreIds || 10763 in genreIds

            val penalty = when {
                isTalkShow -> 0.12
                isTalkOrSelf -> 0.35
                mediaTypeRaw == "tv" && episodeCount == 1 -> 0.55
                else -> 1.0
            }
            val score = (voteCount * 0.65 + popularity * 18.0) * penalty * (0.8 + (voteAvg / 50.0))

            val dateStr = obj.nonBlankString("release_date") ?: obj.nonBlankString("first_air_date")
            val year = dateStr?.take(4)?.toIntOrNull()
            val ratingText = if (voteAvg > 0.0 && voteCount >= 20) {
                String.format(Locale.US, "%.1f", voteAvg)
            } else null
            val backdropUrl = obj.nonBlankString("backdrop_path")
                ?.let { "https://image.tmdb.org/t/p/w780$it" }
            val mediaType = if (mediaTypeRaw == "tv") MediaType.TV_SERIES else MediaType.MOVIE

            scored.add(
                ScoredCredit(
                    item = MediaItem(
                        id = tmdbId,
                        title = title,
                        url = "tmdb:$mediaTypeRaw:$tmdbId",
                        posterUrl = "https://image.tmdb.org/t/p/w500$posterPath",
                        backdropUrl = backdropUrl,
                        type = mediaType,
                        year = year,
                        rating = ratingText,
                        provider = "tmdb"
                    ),
                    score = score
                )
            )
        }

        return scored
            .sortedByDescending { it.score }
            .take(limit)
            .map { it.item }
    }

    private fun executeGet(url: String, client: OkHttpClient): String? = runCatching {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return@runCatching null
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", TmdbBridge.DEFAULT_USER_AGENT)
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.isSuccessful) {
                body.takeIf { it.isNotBlank() }
            } else {
                TmdbBridge.inspectResponseForQuotaLimit(url, resp.code, body)
                null
            }
        }
    }.getOrNull()

    private fun appendApiKey(url: String, apiKey: String): String {
        if (apiKey.isBlank()) return url
        val sep = if (url.contains("?")) "&" else "?"
        return "$url${sep}api_key=$apiKey"
    }

    private fun JsonObject?.nonBlankString(name: String): String? {
        val primitive = this?.get(name) as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        val content = primitive.contentOrNull?.trim()
        return if (content.isNullOrBlank() || content.equals("null", ignoreCase = true)) null else content
    }
}
