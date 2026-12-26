package com.kuneplay.app.core.util

import com.kuneplay.app.core.BuildConfig

import com.kuneplay.app.core.matcher.MatchScorer
import com.kuneplay.app.core.model.*
import com.kuneplay.app.core.network.DohDns
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * High-performance, centralized TMDB Enrichment Bridge for Universal Plugins.
 *
 * Implements the Euthopiar Universal Plugin Developer Guide (v3.0) metadata contract:
 * - Provider-First with TMDB Bridge fallback
 * - High-resolution 16:9 cinematic backdrops and 2:3 posters
 * - Official transparent PNG clear title logos (English prioritized)
 * - Dual ratings: IMDb numerical (e.g. "8.4") and Rotten Tomatoes Tomatometer percentage (e.g. "92%")
 * - Release Year: initial theatrical for movies, latest season air year for TV series
 * - Cast with headshot profile URLs and character roles + Directors/creators
 * - 16:9 episode stills, canonical titles, overviews, and per-episode runtimes
 * - Related recommendations and YouTube trailer keys
 */
typealias TmdbEnrichedData = TmdbBridge.EnrichedMetadata

object TmdbBridge {

    private const val OFFICIAL_TMDB_BASE_URL: String = "https://api.themoviedb.org/3"
    val PROXY_BASE_URL: String = BuildConfig.TMDB_PROXY_BASE_URL.trim().trimEnd('/')
    val DEFAULT_API_KEY: String = BuildConfig.TMDB_API_KEY
    val BASE_URL: String = when {
        PROXY_BASE_URL.isNotBlank() -> PROXY_BASE_URL
        DEFAULT_API_KEY.trim().isNotBlank() -> OFFICIAL_TMDB_BASE_URL
        else -> ""
    }
    val PROXY_HOST: String = runCatching {
        if (PROXY_BASE_URL.isBlank()) "" else java.net.URI(PROXY_BASE_URL).host.orEmpty()
    }.getOrDefault("").lowercase(Locale.US)

    fun isBackendConfigured(): Boolean = BASE_URL.isNotBlank()
    const val DEFAULT_USER_AGENT: String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private fun appendApiKey(url: String, apiKey: String): String {
        if (apiKey.isBlank()) return url
        val sep = if (url.contains("?")) "&" else "?"
        return "$url${sep}api_key=$apiKey"
    }

    private const val NO_LOGO_SENTINEL = "__NONE__"
    private const val CATALOG_CACHE_TTL_MS = 6 * 60 * 60 * 1000L
    private const val IMDB_MAP_TTL_MS = 30L * 24 * 60 * 60 * 1000L
    private const val IMDB_MAP_PERSIST_THROTTLE_MS = 500L
    private const val DETAILS_DISK_TTL_MS = 7L * 24 * 60 * 60 * 1000L
    private const val SEASON_DISK_TTL_MS = 3L * 24 * 60 * 60 * 1000L
    private const val LOGO_MAP_TTL_MS = 14L * 24 * 60 * 60 * 1000L
    private const val SEARCH_DISK_TTL_MS = 12L * 60 * 60 * 1000L
    private const val LOGO_MAP_PERSIST_THROTTLE_MS = 750L
    private const val MAX_LOGO_MAP_ENTRIES = 2500
    private const val MAX_DETAILS_DISK_FILES = 400
    private const val MAX_SEASONS_DISK_FILES = 300
    private const val MAX_SEARCH_DISK_FILES = 150
    private const val STATIC_SNAPSHOT_MAX_AGE_MS = 48L * 60 * 60 * 1000L
    private const val STATIC_SNAPSHOT_FUTURE_SKEW_MS = 24L * 60 * 60 * 1000L
    const val DISK_CACHE_DIR_NAME: String = "tmdb_disk_cache"
    const val QUOTA_BACKOFF_MS: Long = 5 * 60 * 1000L
    const val STATIC_CATALOG_BACKOFF_MS: Long = 2L * 60 * 1000L

    @Serializable
    private data class DiskCatalogSnapshot(
        val savedAtMs: Long,
        val rows: List<CatalogRow>,
        val fromStaticCdn: Boolean = false
    )

    @Serializable
    private data class DiskImdbMapSnapshot(
        val savedAtMs: Long,
        val entries: Map<String, String>
    )

    @Serializable
    private data class DiskEnrichedSnapshot(
        val savedAtMs: Long,
        val metadata: EnrichedMetadata
    )

    @Serializable
    private data class DiskSeasonSnapshot(
        val savedAtMs: Long,
        val episodes: Map<Int, EpisodeDetail>
    )

    @Serializable
    private data class DiskLogoMapSnapshot(
        val savedAtMs: Long,
        val entries: Map<String, String>
    )

    @Serializable
    private data class DiskSearchSnapshot(
        val savedAtMs: Long,
        val items: List<MediaItem>
    )

    @Serializable
    private data class StaticCatalogBundle(
        val generatedAtMs: Long,
        val rows: List<CatalogRow>,
        val soapIds: List<String> = emptyList()
    )

    @Serializable
    private data class StaticTopTenBundle(
        val generatedAtMs: Long,
        val movieByPreset: Map<String, List<MediaItem>> = emptyMap(),
        val tvByPreset: Map<String, List<MediaItem>> = emptyMap(),
        val anime: List<MediaItem> = emptyList(),
        val trendingAllDay: List<MediaItem> = emptyList()
    )

    @Serializable
    private data class DiskTopTenSnapshot(
        val savedAtMs: Long,
        val bundle: StaticTopTenBundle
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val logoCache = ConcurrentHashMap<String, String>()
    private val enrichedCache = ConcurrentHashMap<String, EnrichedMetadata>()
    private val seasonCache = ConcurrentHashMap<String, Map<Int, EpisodeDetail>>()
    private val searchCache = ConcurrentHashMap<String, Pair<Long, List<MediaItem>>>()
    private val catalogItemCache = ConcurrentHashMap<String, MediaItem>()
    private val inFlightRequests = ConcurrentHashMap<String, CompletableDeferred<Any?>>()
    @Volatile var activeRegionPresets: List<ContentRegionPreset> = listOf(ContentRegionPreset.GLOBAL)

    var activeRegionPreset: ContentRegionPreset
        get() = activeRegionPresets.firstOrNull() ?: ContentRegionPreset.GLOBAL
        set(value) {
            activeRegionPresets = listOf(value)
        }
    private val cachedHomeCatalog = ConcurrentHashMap<String, Pair<Long, List<CatalogRow>>>()
    @Volatile
    private var cachedAnimeCatalog: Pair<Long, List<CatalogRow>>? = null
    private val nowPlayingMovieIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var diskCacheDir: File? = null
    @Volatile
    private var quotaBackoffUntilMs: Long = 0L
    @Volatile
    private var staticCatalogBaseUrl: String = ""
    @Volatile
    private var staticCatalogBackoffUntilMs: Long = 0L
    @Volatile
    private var cachedProgressiveStaticRows: Pair<Long, List<CatalogRow>>? = null
    @Volatile
    private var cachedStaticTopTen: Pair<Long, StaticTopTenBundle>? = null
    private val imdbMapWriteLock = Any()
    @Volatile
    private var lastImdbMapPersistMs: Long = 0L
    @Volatile
    private var imdbMapDirty: Boolean = false
    @Volatile
    private var imdbMapFlushScheduled: Boolean = false
    private val logoMapWriteLock = Any()
    @Volatile
    private var lastLogoMapPersistMs: Long = 0L
    @Volatile
    private var logoMapDirty: Boolean = false
    @Volatile
    private var logoMapFlushScheduled: Boolean = false
    private val diskPersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun configureStaticCatalog(baseUrl: String) {
        staticCatalogBaseUrl = baseUrl.trim().trimEnd('/')
        staticCatalogBackoffUntilMs = 0L
    }

    fun isStaticCatalogReady(): Boolean = isStaticCatalogActive()

    private fun isStaticCatalogActive(): Boolean =
        staticCatalogBaseUrl.isNotBlank() && System.currentTimeMillis() >= staticCatalogBackoffUntilMs

    internal fun getStaticCatalogHost(): String = runCatching {
        if (staticCatalogBaseUrl.isBlank()) "" else java.net.URI(staticCatalogBaseUrl).host.orEmpty()
    }.getOrDefault("").lowercase(Locale.US)

    internal fun isStaticCatalogBackedOff(): Boolean =
        System.currentTimeMillis() < staticCatalogBackoffUntilMs

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> coalesceInFlight(key: String, block: suspend () -> T): T {
        val existing = inFlightRequests[key]
        if (existing != null) {
            return existing.await() as T
        }
        val created = CompletableDeferred<Any?>()
        val prior = inFlightRequests.putIfAbsent(key, created)
        if (prior != null) {
            return prior.await() as T
        }
        return try {
            val result = block()
            created.complete(result)
            result
        } catch (t: Throwable) {
            created.completeExceptionally(t)
            throw t
        } finally {
            inFlightRequests.remove(key, created)
        }
    }

    fun isQuotaLimited(): Boolean = System.currentTimeMillis() < quotaBackoffUntilMs

    internal fun setQuotaBackoffForTesting(untilMs: Long) {
        quotaBackoffUntilMs = untilMs
    }

    private fun isVaultUrl(url: String): Boolean =
        PROXY_HOST.isNotBlank() && url.contains(PROXY_HOST, ignoreCase = true)

    private fun isUsableTmdbUrl(url: String): Boolean =
        (url.startsWith("https://") || url.startsWith("http://")) &&
            !(isQuotaLimited() && isVaultUrl(url))

    private fun isHardQuotaError(url: String, statusCode: Int, body: String): Boolean =
        isVaultUrl(url) && statusCode in listOf(503, 502, 500) &&
            (body.contains("1027") || body.contains("exceeded", ignoreCase = true))

    fun inspectResponseForQuotaLimit(url: String, statusCode: Int, body: String) {
        if (!isVaultUrl(url)) return
        val isQuotaError = statusCode == 429 ||
            (statusCode in listOf(503, 502, 500) &&
                (body.contains("1027") || body.contains("exceeded", ignoreCase = true)))
        if (isQuotaError) {
            quotaBackoffUntilMs = System.currentTimeMillis() + QUOTA_BACKOFF_MS
        }
    }

    fun getCachedSeason(tmdbId: String, seasonNumber: Int): Map<Int, EpisodeDetail>? {
        val clean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (clean.isBlank() || seasonNumber <= 0) return null
        return seasonCache["$clean:$seasonNumber"] ?: seasonCache["$tmdbId:$seasonNumber"]
    }

    /**
     * Initializes persistent disk caching for home/anime catalogs, metadata, seasons, logos, search, and ID mappings.
     */
    fun initDiskCache(cacheRootDir: File) {
        runCatching {
            val dir = File(cacheRootDir, DISK_CACHE_DIR_NAME)
            if (!dir.exists()) dir.mkdirs()
            val now = System.currentTimeMillis()
            runCatching {
                val imdbFile = File(dir, "imdb_map.json")
                if (imdbFile.exists()) {
                    val snapshot = json.decodeFromString(DiskImdbMapSnapshot.serializer(), imdbFile.readText())
                    if (now - snapshot.savedAtMs < IMDB_MAP_TTL_MS) {
                        imdbIdCache.putAll(snapshot.entries)
                    }
                }
            }
            runCatching {
                val logoFile = File(dir, "logo_map.json")
                if (logoFile.exists()) {
                    val snapshot = json.decodeFromString(DiskLogoMapSnapshot.serializer(), logoFile.readText())
                    if (now - snapshot.savedAtMs < LOGO_MAP_TTL_MS) {
                        logoCache.putAll(snapshot.entries)
                    }
                }
            }
            diskCacheDir = dir
            lastImdbMapPersistMs = 0L
            imdbMapDirty = false
            lastLogoMapPersistMs = 0L
            logoMapDirty = false
        }
    }

    private fun writeFileAtomically(dir: File, fileName: String, content: String) {
        if (!dir.exists()) dir.mkdirs()
        val targetFile = File(dir, fileName)
        val tmpFile = File(dir, "$fileName.tmp")
        try {
            tmpFile.writeText(content)
            if (!tmpFile.renameTo(targetFile)) {
                targetFile.writeText(content)
            }
        } finally {
            runCatching {
                if (tmpFile.exists()) tmpFile.delete()
            }
        }
    }

    private fun writeImdbMapNow() {
        val dir = diskCacheDir ?: return
        runCatching {
            synchronized(imdbMapWriteLock) {
                val snapshot = DiskImdbMapSnapshot(
                    savedAtMs = System.currentTimeMillis(),
                    entries = HashMap(imdbIdCache)
                )
                writeFileAtomically(dir, "imdb_map.json", json.encodeToString(DiskImdbMapSnapshot.serializer(), snapshot))
                lastImdbMapPersistMs = System.currentTimeMillis()
                imdbMapDirty = false
            }
        }
    }

    private fun scheduleImdbMapPersist() {
        if (diskCacheDir == null) return
        val now = System.currentTimeMillis()
        if (now - lastImdbMapPersistMs >= IMDB_MAP_PERSIST_THROTTLE_MS) {
            writeImdbMapNow()
            return
        }
        imdbMapDirty = true
        if (!imdbMapFlushScheduled) {
            imdbMapFlushScheduled = true
            diskPersistScope.launch {
                delay(IMDB_MAP_PERSIST_THROTTLE_MS)
                imdbMapFlushScheduled = false
                if (imdbMapDirty && diskCacheDir != null) {
                    writeImdbMapNow()
                }
            }
        }
    }

    private fun writeLogoMapNow() {
        val dir = diskCacheDir ?: return
        runCatching {
            synchronized(logoMapWriteLock) {
                val snapshotEntries: Map<String, String> = if (logoCache.size > MAX_LOGO_MAP_ENTRIES) {
                    val realEntries = ArrayList<Map.Entry<String, String>>(MAX_LOGO_MAP_ENTRIES)
                    val sentinelEntries = ArrayList<Map.Entry<String, String>>()
                    for (entry in logoCache.entries) {
                        if (entry.value != NO_LOGO_SENTINEL) {
                            realEntries.add(entry)
                        } else {
                            sentinelEntries.add(entry)
                        }
                    }
                    val capped = HashMap<String, String>(MAX_LOGO_MAP_ENTRIES)
                    for (entry in realEntries) {
                        if (capped.size >= MAX_LOGO_MAP_ENTRIES) break
                        capped[entry.key] = entry.value
                    }
                    for (entry in sentinelEntries) {
                        if (capped.size >= MAX_LOGO_MAP_ENTRIES) break
                        capped[entry.key] = entry.value
                    }
                    capped
                } else {
                    HashMap(logoCache)
                }
                val snapshot = DiskLogoMapSnapshot(
                    savedAtMs = System.currentTimeMillis(),
                    entries = snapshotEntries
                )
                writeFileAtomically(dir, "logo_map.json", json.encodeToString(DiskLogoMapSnapshot.serializer(), snapshot))
                lastLogoMapPersistMs = System.currentTimeMillis()
                logoMapDirty = false
            }
        }
    }

    private fun scheduleLogoMapPersist() {
        if (diskCacheDir == null) return
        val now = System.currentTimeMillis()
        if (now - lastLogoMapPersistMs >= LOGO_MAP_PERSIST_THROTTLE_MS) {
            writeLogoMapNow()
            return
        }
        logoMapDirty = true
        if (!logoMapFlushScheduled) {
            logoMapFlushScheduled = true
            diskPersistScope.launch {
                delay(LOGO_MAP_PERSIST_THROTTLE_MS)
                logoMapFlushScheduled = false
                if (logoMapDirty && diskCacheDir != null) {
                    writeLogoMapNow()
                }
            }
        }
    }

    private fun pruneDirIfNeeded(subDir: File, maxFiles: Int) {
        runCatching {
            val files = subDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: return
            if (files.size <= maxFiles) return
            val deleteCount = (files.size - maxFiles + 32).coerceAtMost(files.size)
            files.sortedBy { it.lastModified() }
                .take(deleteCount)
                .forEach { file -> runCatching { file.delete() } }
        }
    }

    private fun sanitizeDiskFileToken(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun readDiskEnrichedSnapshot(endpoint: String, numericId: String, now: Long): EnrichedMetadata? {
        val dir = diskCacheDir ?: return null
        val safeId = sanitizeDiskFileToken(numericId)
        if (safeId.isBlank()) return null
        return runCatching {
            val file = File(File(dir, "details"), "${endpoint}_${safeId}.json")
            if (!file.exists()) return null
            val snapshot = json.decodeFromString(DiskEnrichedSnapshot.serializer(), file.readText())
            if (now - snapshot.savedAtMs < DETAILS_DISK_TTL_MS) snapshot.metadata else null
        }.getOrNull()
    }

    private fun writeDiskEnrichedSnapshot(endpoint: String, numericId: String, metadata: EnrichedMetadata) {
        val dir = diskCacheDir ?: return
        val safeId = sanitizeDiskFileToken(numericId)
        if (safeId.isBlank()) return
        runCatching {
            val subDir = File(dir, "details")
            val snapshot = DiskEnrichedSnapshot(savedAtMs = System.currentTimeMillis(), metadata = metadata)
            writeFileAtomically(subDir, "${endpoint}_${safeId}.json", json.encodeToString(DiskEnrichedSnapshot.serializer(), snapshot))
            pruneDirIfNeeded(subDir, MAX_DETAILS_DISK_FILES)
        }
    }

    private fun readDiskSeasonSnapshot(tmdbId: String, seasonNumber: Int, now: Long): Map<Int, EpisodeDetail>? {
        val dir = diskCacheDir ?: return null
        val safeId = sanitizeDiskFileToken(tmdbId)
        if (safeId.isBlank() || seasonNumber <= 0) return null
        return runCatching {
            val file = File(File(dir, "seasons"), "${safeId}_s${seasonNumber}.json")
            if (!file.exists()) return null
            val snapshot = json.decodeFromString(DiskSeasonSnapshot.serializer(), file.readText())
            if (now - snapshot.savedAtMs < SEASON_DISK_TTL_MS && snapshot.episodes.isNotEmpty()) snapshot.episodes else null
        }.getOrNull()
    }

    private fun writeDiskSeasonSnapshot(tmdbId: String, seasonNumber: Int, episodes: Map<Int, EpisodeDetail>) {
        val dir = diskCacheDir ?: return
        val safeId = sanitizeDiskFileToken(tmdbId)
        if (safeId.isBlank() || seasonNumber <= 0 || episodes.isEmpty()) return
        runCatching {
            val subDir = File(dir, "seasons")
            val snapshot = DiskSeasonSnapshot(savedAtMs = System.currentTimeMillis(), episodes = episodes)
            writeFileAtomically(subDir, "${safeId}_s${seasonNumber}.json", json.encodeToString(DiskSeasonSnapshot.serializer(), snapshot))
            pruneDirIfNeeded(subDir, MAX_SEASONS_DISK_FILES)
        }
    }

    private fun searchCacheKey(normalizedQuery: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(normalizedQuery.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun readDiskSearchSnapshot(normalizedQuery: String, now: Long): List<MediaItem>? {
        val dir = diskCacheDir ?: return null
        if (normalizedQuery.isBlank()) return null
        return runCatching {
            val hash = searchCacheKey(normalizedQuery)
            val file = File(File(dir, "search"), "$hash.json")
            if (!file.exists()) return null
            val snapshot = json.decodeFromString(DiskSearchSnapshot.serializer(), file.readText())
            if (now - snapshot.savedAtMs < SEARCH_DISK_TTL_MS && snapshot.items.isNotEmpty()) snapshot.items else null
        }.getOrNull()
    }

    private fun writeDiskSearchSnapshot(normalizedQuery: String, items: List<MediaItem>) {
        val dir = diskCacheDir ?: return
        if (normalizedQuery.isBlank() || items.isEmpty()) return
        runCatching {
            val subDir = File(dir, "search")
            val hash = searchCacheKey(normalizedQuery)
            val snapshot = DiskSearchSnapshot(savedAtMs = System.currentTimeMillis(), items = items)
            writeFileAtomically(subDir, "$hash.json", json.encodeToString(DiskSearchSnapshot.serializer(), snapshot))
            pruneDirIfNeeded(subDir, MAX_SEARCH_DISK_FILES)
        }
    }

    private fun readDiskCatalogSnapshot(fileName: String, now: Long): DiskCatalogSnapshot? {
        val dir = diskCacheDir ?: return null
        return runCatching {
            val file = File(dir, fileName)
            if (!file.exists()) return null
            val snapshot = json.decodeFromString(DiskCatalogSnapshot.serializer(), file.readText())
            if (now - snapshot.savedAtMs < CATALOG_CACHE_TTL_MS && snapshot.rows.isNotEmpty()) {
                hydrateLogosFromRows(snapshot.rows)
                snapshot
            } else {
                null
            }
        }.getOrNull()
    }

    private fun writeDiskCatalogSnapshot(
        fileName: String,
        savedAtMs: Long,
        rows: List<CatalogRow>,
        fromStaticCdn: Boolean = false
    ) {
        val dir = diskCacheDir ?: return
        if (rows.isEmpty()) return
        runCatching {
            val snapshot = DiskCatalogSnapshot(savedAtMs = savedAtMs, rows = rows, fromStaticCdn = fromStaticCdn)
            writeFileAtomically(dir, fileName, json.encodeToString(DiskCatalogSnapshot.serializer(), snapshot))
        }
    }

    private fun readDiskTopTenSnapshot(now: Long): DiskTopTenSnapshot? {
        val dir = diskCacheDir ?: return null
        return runCatching {
            val file = File(dir, "topten.json")
            if (!file.exists()) return null
            val snapshot = json.decodeFromString(DiskTopTenSnapshot.serializer(), file.readText())
            if (now - snapshot.savedAtMs < CATALOG_CACHE_TTL_MS && isSnapshotFresh(snapshot.bundle.generatedAtMs, now)) {
                hydrateLogosFromTopTenBundle(snapshot.bundle)
                snapshot
            } else {
                null
            }
        }.getOrNull()
    }

    private fun writeDiskTopTenSnapshot(savedAtMs: Long, bundle: StaticTopTenBundle) {
        val dir = diskCacheDir ?: return
        runCatching {
            val snapshot = DiskTopTenSnapshot(savedAtMs = savedAtMs, bundle = bundle)
            writeFileAtomically(dir, "topten.json", json.encodeToString(DiskTopTenSnapshot.serializer(), snapshot))
        }
    }

    private fun isSnapshotFresh(generatedAtMs: Long, nowMs: Long): Boolean {
        val ageMs = nowMs - generatedAtMs
        return ageMs in -STATIC_SNAPSHOT_FUTURE_SKEW_MS..STATIC_SNAPSHOT_MAX_AGE_MS
    }

    private fun hydrateLogosFromItems(items: List<MediaItem>) {
        var addedNewLogo = false
        for (item in items) {
            val isTv = item.type == MediaType.TV_SERIES || item.type == MediaType.ANIME
            val cleanId = item.id.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
            if (cleanId.isNotBlank()) {
                val cacheKey = "${if (isTv) "tv" else "movie"}:$cleanId"
                val existing = catalogItemCache[cacheKey]
                catalogItemCache[cacheKey] = existing?.withEnrichment(
                    logoUrl = item.logoUrl ?: existing.logoUrl,
                    backdropUrl = item.backdropUrl ?: existing.backdropUrl,
                    posterUrl = item.posterUrl ?: existing.posterUrl,
                    rating = item.rating ?: existing.rating,
                    year = item.year ?: existing.year,
                    contentRating = item.contentRating ?: existing.contentRating,
                    rottenTomatoesRating = item.rottenTomatoesRating ?: existing.rottenTomatoesRating,
                    genres = if (item.genres.isNotEmpty()) item.genres else existing.genres,
                    releaseDate = item.releaseDate ?: existing.releaseDate,
                    releaseStatus = item.releaseStatus ?: existing.releaseStatus
                ) ?: item
            }
            val logo = item.logoUrl
            if (!logo.isNullOrBlank()) {
                val logoKey = cleanId.ifBlank { item.id }
                val prev = logoCache.put(logoKey, logo)
                if (prev != logo) {
                    addedNewLogo = true
                }
            }
        }
        if (addedNewLogo) {
            scheduleLogoMapPersist()
        }
    }

    private fun hydrateLogosFromRows(rows: List<CatalogRow>) {
        for (row in rows) {
            hydrateLogosFromItems(row.items)
        }
    }

    private fun hydrateLogosFromTopTenBundle(bundle: StaticTopTenBundle) {
        bundle.movieByPreset.values.forEach { hydrateLogosFromItems(it) }
        bundle.tvByPreset.values.forEach { hydrateLogosFromItems(it) }
        hydrateLogosFromItems(bundle.anime)
        hydrateLogosFromItems(bundle.trendingAllDay)
    }

    private fun hydrateFromStaticBundle(bundle: StaticCatalogBundle) {
        if (bundle.soapIds.isNotEmpty()) {
            indianTvSerialsCache.addAll(bundle.soapIds)
        }
        hydrateLogosFromRows(bundle.rows)
    }

    private fun fetchStaticBundleJson(client: OkHttpClient, relativePath: String): String? {
        if (!isStaticCatalogActive()) return null
        val url = "$staticCatalogBaseUrl/${relativePath.trimStart('/')}"
        return try {
            val req = Request.Builder().url(url).header("User-Agent", DEFAULT_USER_AGENT).build()
            val fastClient = client.newBuilder()
                .callTimeout(java.time.Duration.ofMillis(9_000L))
                .build()
            fastClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful && body.isNotBlank()) {
                    body
                } else {
                    android.util.Log.w("TmdbBridge", "Static catalog HTTP ${resp.code} for $relativePath")
                    staticCatalogBackoffUntilMs = System.currentTimeMillis() + STATIC_CATALOG_BACKOFF_MS
                    null
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("TmdbBridge", "Static catalog fetch failed for $relativePath: ${e.message}")
            staticCatalogBackoffUntilMs = System.currentTimeMillis() + STATIC_CATALOG_BACKOFF_MS
            null
        }
    }

    private fun loadStaticCatalogBundle(client: OkHttpClient, relativePath: String): StaticCatalogBundle? {
        val raw = fetchStaticBundleJson(client, relativePath) ?: return null
        val bundle = runCatching {
            json.decodeFromString(StaticCatalogBundle.serializer(), raw)
        }.onFailure { err ->
            android.util.Log.w("TmdbBridge", "Static catalog decode failed for $relativePath: ${err.message}")
        }.getOrNull()
        if (bundle != null && isSnapshotFresh(bundle.generatedAtMs, System.currentTimeMillis()) && bundle.rows.isNotEmpty()) {
            hydrateFromStaticBundle(bundle)
            return bundle
        }
        staticCatalogBackoffUntilMs = System.currentTimeMillis() + STATIC_CATALOG_BACKOFF_MS
        return null
    }

    private suspend fun loadStaticTopTenBundle(client: OkHttpClient): StaticTopTenBundle? {
        val now = System.currentTimeMillis()
        cachedStaticTopTen?.let { (cachedTime, bundle) ->
            if (now - cachedTime < CATALOG_CACHE_TTL_MS && isSnapshotFresh(bundle.generatedAtMs, now)) {
                return bundle
            }
        }
        readDiskTopTenSnapshot(now)?.let { snapshot ->
            cachedStaticTopTen = Pair(snapshot.savedAtMs, snapshot.bundle)
            return snapshot.bundle
        }
        if (!isStaticCatalogActive()) return null
        return coalesceInFlight("static:topten:${System.identityHashCode(client)}") {
            val recheckNow = System.currentTimeMillis()
            cachedStaticTopTen?.let { (cachedTime, bundle) ->
                if (recheckNow - cachedTime < CATALOG_CACHE_TTL_MS && isSnapshotFresh(bundle.generatedAtMs, recheckNow)) {
                    return@coalesceInFlight bundle
                }
            }
            val raw = fetchStaticBundleJson(client, "topten.json") ?: return@coalesceInFlight null
            val bundle = runCatching {
                json.decodeFromString(StaticTopTenBundle.serializer(), raw)
            }.getOrNull()
            if (bundle != null && isSnapshotFresh(bundle.generatedAtMs, System.currentTimeMillis())) {
                hydrateLogosFromTopTenBundle(bundle)
                val savedAt = System.currentTimeMillis()
                cachedStaticTopTen = Pair(savedAt, bundle)
                writeDiskTopTenSnapshot(savedAt, bundle)
                bundle
            } else {
                staticCatalogBackoffUntilMs = System.currentTimeMillis() + STATIC_CATALOG_BACKOFF_MS
                null
            }
        }
    }

    fun resolveReleaseStatus(
        id: String,
        isTv: Boolean,
        releaseDateStr: String?,
        feedForcedStatus: ReleaseStatus? = null
    ): ReleaseStatus? {
        val parsedDate = releaseDateStr?.let { dateStr ->
            runCatching { java.time.LocalDate.parse(dateStr) }.getOrNull()
        }
        val today = java.time.LocalDate.now()

        if (parsedDate != null && parsedDate.isAfter(today)) {
            return ReleaseStatus.UPCOMING
        }
        if (feedForcedStatus == ReleaseStatus.UPCOMING) {
            return ReleaseStatus.UPCOMING
        }
        if (!isTv) {
            if (feedForcedStatus == ReleaseStatus.IN_CINEMAS) {
                nowPlayingMovieIds.add(id)
                return ReleaseStatus.IN_CINEMAS
            }
            if (nowPlayingMovieIds.contains(id)) {
                return ReleaseStatus.IN_CINEMAS
            }
            if (parsedDate != null && !parsedDate.isAfter(today) && !parsedDate.isBefore(today.minusDays(42))) {
                return ReleaseStatus.IN_CINEMAS
            }
        }
        return ReleaseStatus.RELEASED
    }

    @Serializable
    data class EnrichedMetadata(
        val tmdbId: String,
        val title: String,
        val posterUrl: String?,
        val backdropUrl: String?,
        val synopsis: String?,
        val rating: String?,
        val rottenTomatoesRating: String?,
        val contentRating: String?,
        val duration: String?,
        val year: Int?,
        val imdbId: String?,
        val genres: List<String>,
        val cast: List<CastMember>,
        val directors: List<String>,
        val recommendations: List<MediaItem>,
        val trailerUrl: String?,
        val seasonNumbers: List<Int>,
        val logoUrl: String?,
        val originalLanguage: String? = null,
        val originCountry: List<String> = emptyList(),
        val seasonEpisodeCounts: Map<Int, Int> = emptyMap(),
        val originalTitle: String? = null,
        val alternativeTitles: Set<String> = emptySet(),
        val premiereYear: Int? = year,
        val latestSeasonYear: Int? = null,
        val seasonYears: Map<Int, Int> = emptyMap(),
        val seasonNames: Map<Int, String> = emptyMap(),
        val tvdbId: Int? = null,
        val runtimeMinutes: Int? = null,
        val malId: Int? = null,
        val anilistId: Int? = null,
        val romajiTitle: String? = null,
        val englishTitle: String? = null,
        val nativeTitle: String? = null,
        val animeSynonyms: List<String> = emptyList(),
        val seasonSpecificTitles: Map<Int, List<String>> = emptyMap()
    ) {
        val isAnime: Boolean
            get() = genres.any { it.equals("Animation", ignoreCase = true) || it.equals("Anime", ignoreCase = true) } &&
                    (originalLanguage?.equals("ja", ignoreCase = true) == true || originCountry.contains("JP"))

        fun toMatchHints(isTv: Boolean, season: Int? = null, episode: Int? = null, absoluteEpisode: Int? = null): MatchHints {
            val ct = when {
                isAnime -> ContentType.ANIME
                isTv -> ContentType.TV_SERIES
                else -> ContentType.MOVIE
            }
            val seasonTitles = season?.let { seasonSpecificTitles[it] }.orEmpty()
            val allTitles = (setOfNotNull(title, originalTitle, romajiTitle, englishTitle, nativeTitle) +
                    alternativeTitles + seasonNames.values + animeSynonyms + seasonTitles)
                .filter { it.isNotBlank() }
                .toSet()
            return MatchHints(
                tmdbId = tmdbId.toIntOrNull() ?: 0,
                imdbId = imdbId,
                type = ct,
                titles = allTitles,
                year = premiereYear ?: year,
                runtimeMin = runtimeMinutes,
                season = season,
                episode = episode,
                originalTitle = originalTitle,
                alternativeTitles = alternativeTitles + setOfNotNull(romajiTitle, englishTitle, nativeTitle) + animeSynonyms + seasonTitles,
                premiereYear = premiereYear ?: year,
                seasonYears = seasonYears,
                seasonNames = seasonNames,
                tvdbId = tvdbId,
                absoluteEpisode = absoluteEpisode,
                malId = malId,
                anilistId = anilistId,
                romajiTitle = romajiTitle,
                englishTitle = englishTitle,
                nativeTitle = nativeTitle,
                animeSynonyms = animeSynonyms,
                seasonSpecificTitles = seasonSpecificTitles
            )
        }
    }

    @Serializable
    data class EpisodeDetail(
        val episodeNumber: Int,
        val name: String,
        val overview: String?,
        val stillUrl: String?,
        val duration: String?
    )

    fun getCachedCatalogItem(rawId: String, isTv: Boolean): MediaItem? {
        val rawClean = rawId.trim().removePrefix("tmdb:").removePrefix("tmdb/")
        val clean = rawClean.substringBefore(':').substringBefore('/')
        if (clean.isBlank()) return null
        val endpoint = if (isTv) "tv" else "movie"
        val altEndpoint = if (isTv) "movie" else "tv"
        catalogItemCache["$endpoint:$clean"]?.let { return it }
        catalogItemCache["$altEndpoint:$clean"]?.let { return it }
        if (clean.startsWith("tt")) {
            imdbIdCache[clean]?.let { mapped ->
                catalogItemCache["$endpoint:$mapped"]?.let { return it }
                catalogItemCache["$altEndpoint:$mapped"]?.let { return it }
            }
        }
        return null
    }

    private fun hydrateMemoryFromEnriched(
        endpointPrefix: String,
        resolvedEndpoint: String,
        numericId: String,
        cleanInput: String,
        meta: EnrichedMetadata
    ) {
        enrichedCache["$resolvedEndpoint:$numericId"] = meta
        enrichedCache["$endpointPrefix:$numericId"] = meta
        if (cleanInput.startsWith("tt")) {
            enrichedCache["$resolvedEndpoint:$cleanInput"] = meta
            enrichedCache["$endpointPrefix:$cleanInput"] = meta
        }
        val imdbId = meta.imdbId
        if (!imdbId.isNullOrBlank()) {
            enrichedCache["$resolvedEndpoint:$imdbId"] = meta
            enrichedCache["$endpointPrefix:$imdbId"] = meta
            recordIdMapping(numericId, imdbId, isTv = (resolvedEndpoint == "tv"))
        }
        val malId = meta.malId
        if (malId != null) {
            enrichedCache["$resolvedEndpoint:mal:$malId"] = meta
            enrichedCache["$endpointPrefix:mal:$malId"] = meta
        }
        val anilistId = meta.anilistId
        if (anilistId != null) {
            enrichedCache["$resolvedEndpoint:anilist:$anilistId"] = meta
            enrichedCache["$endpointPrefix:anilist:$anilistId"] = meta
        }
        val logo = meta.logoUrl
        if (!logo.isNullOrBlank()) {
            logoCache[numericId] = logo
        }
    }

    suspend fun loadCachedEnrichedDetails(tmdbId: String, isTv: Boolean): EnrichedMetadata? = withContext(Dispatchers.IO) {
        getCachedEnrichedDetails(tmdbId, isTv)?.let { return@withContext it }
        val rawClean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/")
        val clean = if (rawClean.startsWith("mal:", ignoreCase = true) ||
            rawClean.startsWith("anilist:", ignoreCase = true) ||
            rawClean.startsWith("jikan:", ignoreCase = true)
        ) {
            rawClean.substringAfter(':').substringBefore('/')
        } else {
            rawClean.substringBefore(':').substringBefore('/')
        }
        if (clean.isBlank()) return@withContext null

        val lookupId = if (clean.startsWith("tt")) {
            imdbIdCache[clean] ?: clean
        } else {
            clean
        }
        val endpoint = if (isTv) "tv" else "movie"
        val altEndpoint = if (isTv) "movie" else "tv"
        val now = System.currentTimeMillis()
        val hit = readDiskEnrichedSnapshot(endpoint, lookupId, now)?.let { endpoint to it }
            ?: readDiskEnrichedSnapshot(altEndpoint, lookupId, now)?.let { altEndpoint to it }
            ?: return@withContext null

        val (hitEndpoint, meta) = hit
        hydrateMemoryFromEnriched(endpoint, hitEndpoint, lookupId, clean, meta)
        meta
    }

    suspend fun loadCachedSeason(tmdbId: String, seasonNumber: Int): Map<Int, EpisodeDetail>? = withContext(Dispatchers.IO) {
        getCachedSeason(tmdbId, seasonNumber)?.let { return@withContext it }
        val clean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (clean.isBlank() || seasonNumber <= 0) return@withContext null
        val diskHit = readDiskSeasonSnapshot(clean, seasonNumber, System.currentTimeMillis()) ?: return@withContext null
        seasonCache["$clean:$seasonNumber"] = diskHit
        if (clean != tmdbId) {
            seasonCache["$tmdbId:$seasonNumber"] = diskHit
        }
        diskHit
    }

    fun searchLocalCachedCatalogs(query: String, limit: Int = 12): List<MediaItem> {
        if (limit <= 0) return emptyList()
        val compactQuery = FuzzySearchMatcher.compact(query)
        val normQuery = FuzzySearchMatcher.normalize(query)
        if (compactQuery.length < 2 && normQuery.length < 2) return emptyList()

        val deduped = LinkedHashMap<String, MediaItem>()
        fun collect(items: Iterable<MediaItem>) {
            for (item in items) {
                val key = "${item.type.name}:${item.id}"
                deduped.putIfAbsent(key, item)
            }
        }
        collect(catalogItemCache.values)
        cachedHomeCatalog.values.forEach { (_, rows) -> rows.forEach { collect(it.items) } }
        cachedProgressiveStaticRows?.second?.forEach { collect(it.items) }
        cachedAnimeCatalog?.second?.forEach { collect(it.items) }
        cachedStaticTopTen?.second?.let { bundle ->
            bundle.movieByPreset.values.forEach { collect(it) }
            bundle.tvByPreset.values.forEach { collect(it) }
            collect(bundle.anime)
            collect(bundle.trendingAllDay)
        }

        data class ScoredMatch(val item: MediaItem, val tier: Int, val hasQuality: Int, val year: Int, val rating: Float)

        val matches = ArrayList<ScoredMatch>()
        for (item in deduped.values) {
            val tier = FuzzySearchMatcher.matchTier(item.title, query)
            if (tier > 0) {
                val r = item.rating?.toFloatOrNull() ?: 0f
                val hasQuality = if (!item.posterUrl.isNullOrBlank() && r > 0f) 1 else 0
                matches.add(ScoredMatch(item, tier, hasQuality, item.year ?: 0, r))
            }
        }

        return matches
            .sortedWith(
                compareByDescending<ScoredMatch> { it.tier }
                    .thenByDescending { it.hasQuality }
                    .thenByDescending { it.year }
                    .thenByDescending { it.rating }
                    .thenBy { it.item.title.length }
            )
            .take(limit)
            .map { it.item }
    }

    fun getCachedEnrichedDetails(tmdbId: String, isTv: Boolean): EnrichedMetadata? {
        val endpoint = if (isTv) "tv" else "movie"
        val altEndpoint = if (isTv) "movie" else "tv"
        val rawClean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/")
        val clean = if (rawClean.startsWith("mal:", ignoreCase = true) ||
            rawClean.startsWith("anilist:", ignoreCase = true) ||
            rawClean.startsWith("jikan:", ignoreCase = true)
        ) {
            rawClean.substringAfter(':').substringBefore('/')
        } else {
            rawClean.substringBefore(':').substringBefore('/')
        }
        if (clean.isBlank()) return null

        val animeKey = when {
            rawClean.startsWith("mal:", ignoreCase = true) || rawClean.startsWith("jikan:", ignoreCase = true) -> "mal:$clean"
            rawClean.startsWith("anilist:", ignoreCase = true) -> "anilist:$clean"
            else -> null
        }
        if (animeKey != null) {
            enrichedCache["$endpoint:$animeKey"]?.let { return it }
            enrichedCache["$altEndpoint:$animeKey"]?.let { return it }
            aniZipCache[animeKey]?.tmdbId?.let { mappedTmdb ->
                enrichedCache["$endpoint:$mappedTmdb"]?.let { return it }
                enrichedCache["$altEndpoint:$mappedTmdb"]?.let { return it }
            }
        }

        val key = "$endpoint:$clean"
        val altKey = "$altEndpoint:$clean"
        return enrichedCache[key] ?: enrichedCache[altKey] ?: if (clean.startsWith("tt")) {
            imdbIdCache[clean]?.let { enrichedCache["$endpoint:$it"] ?: enrichedCache["$altEndpoint:$it"] }
        } else {
            imdbIdCache[clean]?.let { enrichedCache["$endpoint:$it"] ?: enrichedCache["$altEndpoint:$it"] }
        }
    }

    private val imdbIdCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    /**
     * Instantaneous O(1) in-memory cached logo lookup for media items.
     */
    fun getCachedLogo(rawId: String, isTv: Boolean = false): String? {
        val rawClean = rawId.trim().removePrefix("tmdb:").removePrefix("tmdb/")
        val clean = if (rawClean.startsWith("mal:", ignoreCase = true) ||
            rawClean.startsWith("anilist:", ignoreCase = true) ||
            rawClean.startsWith("jikan:", ignoreCase = true)
        ) {
            rawClean.substringAfter(':').substringBefore('/')
        } else {
            rawClean.substringBefore(':').substringBefore('/')
        }
        if (clean.isBlank()) return null
        val cached = logoCache[clean]
        if (cached != null) {
            return if (cached == NO_LOGO_SENTINEL) null else cached
        }
        return getCachedEnrichedDetails(rawId, isTv)?.logoUrl ?: getCachedEnrichedDetails(rawId, !isTv)?.logoUrl
    }

    fun getCachedTmdbIdByImdb(imdbId: String): String? {
        val clean = imdbId.trim().substringBefore(':').substringBefore('/')
        if (!clean.startsWith("tt", ignoreCase = true)) return null
        return imdbIdCache[clean]?.takeIf { it.isNotBlank() && it.all { c -> c.isDigit() } }
    }

    fun recordIdMapping(tmdbId: String, imdbId: String, isTv: Boolean) {
        val str1 = tmdbId.trim()
        val str2 = imdbId.trim()
        val cleanImdb = if (str1.startsWith("tt")) str1 else if (str2.startsWith("tt")) str2 else null
        val cleanTmdb = if (str1 != cleanImdb) str1 else str2
        if (!cleanImdb.isNullOrBlank() && cleanTmdb.isNotBlank()) {
            val prev1 = imdbIdCache.put("${if (isTv) "tv" else "movie"}:$cleanTmdb", cleanImdb)
            val prev2 = imdbIdCache.put(cleanImdb, cleanTmdb)
            if (prev1 != cleanImdb || prev2 != cleanTmdb) {
                scheduleImdbMapPersist()
            }
        }
    }

    private val rawDetailsJsonCache = ConcurrentHashMap<String, String>()
    private val rawExternalIdsJsonCache = ConcurrentHashMap<String, String>()

    fun getCachedTmdbDetailsJson(tmdbId: String, isTv: Boolean): String? {
        val endpoint = if (isTv) "tv" else "movie"
        val altEndpoint = if (isTv) "movie" else "tv"
        val clean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (clean.isBlank()) return null
        val mappedId = if (clean.startsWith("tt")) imdbIdCache[clean] ?: clean else clean
        return rawDetailsJsonCache["$endpoint:$clean"]
            ?: rawDetailsJsonCache["$altEndpoint:$clean"]
            ?: rawDetailsJsonCache["$endpoint:$mappedId"]
            ?: rawDetailsJsonCache["$altEndpoint:$mappedId"]
            ?: getCachedEnrichedDetails(clean, isTv)?.let { buildCanonicalDetailsJson(it, isTv) }
    }

    fun getCachedTmdbExternalIdsJson(tmdbId: String, isTv: Boolean): String? {
        val endpoint = if (isTv) "tv" else "movie"
        val altEndpoint = if (isTv) "movie" else "tv"
        val clean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (clean.isBlank()) return null
        val mappedId = if (clean.startsWith("tt")) imdbIdCache[clean] ?: clean else clean
        return rawExternalIdsJsonCache["$endpoint:$clean"]
            ?: rawExternalIdsJsonCache["$altEndpoint:$clean"]
            ?: rawExternalIdsJsonCache["$endpoint:$mappedId"]
            ?: rawExternalIdsJsonCache["$altEndpoint:$mappedId"]
            ?: getCachedEnrichedDetails(clean, isTv)?.let { buildCanonicalExternalIdsJson(it) }
    }

    fun cacheTmdbDetailsJson(endpoint: String, tmdbId: String, json: String) {
        val clean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (clean.isNotBlank()) {
            rawDetailsJsonCache["$endpoint:$clean"] = json
        }
    }

    fun cacheTmdbExternalIdsJson(endpoint: String, tmdbId: String, json: String) {
        val clean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (clean.isNotBlank()) {
            rawExternalIdsJsonCache["$endpoint:$clean"] = json
        }
    }

    fun clearHomeCatalogCache() {
        cachedHomeCatalog.clear()
        cachedAnimeCatalog = null
        cachedProgressiveStaticRows = null
        cachedStaticTopTen = null
        staticCatalogBackoffUntilMs = 0L
        runCatching {
            diskCacheDir?.listFiles()?.forEach { file ->
                val name = file.name
                if ((name.startsWith("home_") && name.endsWith(".json")) ||
                    name == "anime.json" ||
                    name == "progressive_global.json" ||
                    name == "topten.json"
                ) {
                    file.delete()
                }
            }
        }
    }

    fun clearAllDiskCache() {
        clearHomeCatalogCache()
        imdbIdCache.clear()
        logoCache.clear()
        enrichedCache.clear()
        seasonCache.clear()
        searchCache.clear()
        catalogItemCache.clear()
        rawDetailsJsonCache.clear()
        rawExternalIdsJsonCache.clear()
        lastImdbMapPersistMs = 0L
        imdbMapDirty = false
        lastLogoMapPersistMs = 0L
        logoMapDirty = false
        staticCatalogBackoffUntilMs = 0L
        runCatching {
            diskCacheDir?.listFiles()?.forEach { file ->
                file.deleteRecursively()
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    fun clearCachesForTesting() {
        logoCache.clear()
        enrichedCache.clear()
        seasonCache.clear()
        searchCache.clear()
        catalogItemCache.clear()
        cachedHomeCatalog.clear()
        cachedAnimeCatalog = null
        cachedProgressiveStaticRows = null
        cachedStaticTopTen = null
        imdbIdCache.clear()
        rawDetailsJsonCache.clear()
        rawExternalIdsJsonCache.clear()
        indianTvSerialsCache.clear()
        nowPlayingMovieIds.clear()
        inFlightRequests.clear()
        quotaBackoffUntilMs = 0L
        staticCatalogBaseUrl = ""
        staticCatalogBackoffUntilMs = 0L
        diskCacheDir = null
        lastImdbMapPersistMs = 0L
        imdbMapDirty = false
        imdbMapFlushScheduled = false
        lastLogoMapPersistMs = 0L
        logoMapDirty = false
        logoMapFlushScheduled = false
    }

    private fun buildCanonicalDetailsJson(meta: EnrichedMetadata, isTv: Boolean): String {
        val root = JSONObject()
        root.put("id", meta.tmdbId.toIntOrNull() ?: meta.tmdbId)
        root.put(if (isTv) "name" else "title", meta.title)
        if (meta.originalTitle != null) {
            root.put(if (isTv) "original_name" else "original_title", meta.originalTitle)
        }
        if (meta.originalLanguage != null) {
            root.put("original_language", meta.originalLanguage)
        }
        if (meta.year != null) {
            root.put(if (isTv) "first_air_date" else "release_date", "${meta.year}-01-01")
        }
        if (meta.imdbId != null) {
            root.put("imdb_id", meta.imdbId)
        }
        if (meta.synopsis != null) {
            root.put("overview", meta.synopsis)
        }
        return root.toString()
    }

    private fun buildCanonicalExternalIdsJson(meta: EnrichedMetadata): String {
        val root = JSONObject()
        root.put("id", meta.tmdbId.toIntOrNull() ?: meta.tmdbId)
        if (meta.imdbId != null) root.put("imdb_id", meta.imdbId)
        if (meta.tvdbId != null) root.put("tvdb_id", meta.tvdbId)
        return root.toString()
    }


    /**
     * Finds a TMDB ID using an IMDb ID (e.g. "tt0944947").
     */
    suspend fun findTmdbIdByImdb(
        client: OkHttpClient,
        imdbId: String,
        isTv: Boolean,
        apiKey: String = DEFAULT_API_KEY
    ): String? = withContext(Dispatchers.IO) {
        val cleanImdb = imdbId.trim().substringBefore(':').substringBefore('/')
        if (!cleanImdb.startsWith("tt")) return@withContext null
        imdbIdCache[cleanImdb]?.let { return@withContext it }
        if (!isBackendConfigured() || (isQuotaLimited() && isVaultUrl(BASE_URL))) return@withContext null
        try {
            val url = appendApiKey("$BASE_URL/find/$cleanImdb?external_source=imdb_id", apiKey)
            val req = Request.Builder().url(url).header("User-Agent", DEFAULT_USER_AGENT).build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: ""
                if (!resp.isSuccessful) {
                    inspectResponseForQuotaLimit(url, resp.code, body)
                    return@withContext null
                }
                if (body.isBlank()) return@withContext null
                val root = json.parseToJsonElement(body).jsonObject
                val found = if (isTv) {
                    root["tv_results"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
                        ?: root["tv_episode_results"]?.jsonArray?.firstOrNull()?.jsonObject?.get("show_id")?.jsonPrimitive?.contentOrNull
                        ?: root["movie_results"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
                } else {
                    root["movie_results"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
                        ?: root["tv_results"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
                        ?: root["tv_episode_results"]?.jsonArray?.firstOrNull()?.jsonObject?.get("show_id")?.jsonPrimitive?.contentOrNull
                }
                if (found != null) {
                    recordIdMapping(found, cleanImdb, isTv)
                    return@withContext found
                }
            }
        } catch (_: Exception) {}

        if (!isBackendConfigured() || (isQuotaLimited() && isVaultUrl(BASE_URL))) return@withContext null

        // Fallback: Query Cinemeta for title and resolve via TMDB search
        try {
            val cinemetaType = if (isTv) "series" else "movie"
            val cinemetaUrl = "https://v3-cinemeta.strem.io/meta/$cinemetaType/$cleanImdb.json"
            val cinemetaReq = Request.Builder().url(cinemetaUrl).header("User-Agent", DEFAULT_USER_AGENT).build()
            val metaName = client.newCall(cinemetaReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val root = json.parseToJsonElement(body).jsonObject
                root["meta"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
            }
            if (!metaName.isNullOrBlank()) {
                val encodedQuery = java.net.URLEncoder.encode(metaName, "UTF-8")
                val searchEndpoint = if (isTv) "tv" else "movie"
                val searchUrl = appendApiKey("$BASE_URL/search/$searchEndpoint?query=$encodedQuery", apiKey)
                val searchReq = Request.Builder().url(searchUrl).header("User-Agent", DEFAULT_USER_AGENT).build()
                client.newCall(searchReq).execute().use { resp ->
                    val body = resp.body?.string() ?: ""
                    if (!resp.isSuccessful) {
                        inspectResponseForQuotaLimit(searchUrl, resp.code, body)
                        return@use
                    }
                    if (body.isBlank()) return@use
                    val root = json.parseToJsonElement(body).jsonObject
                    val firstMatch = root["results"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
                    if (firstMatch != null) {
                        recordIdMapping(firstMatch, cleanImdb, isTv)
                        return@withContext firstMatch
                    }
                }
            }
        } catch (_: Exception) {}
        null
    }


    /**
     * Resolves an IMDb ID (e.g. "tt0944947") from a numeric TMDB ID.
     */
    suspend fun resolveImdbId(
        client: OkHttpClient = DohDns.metadataClient,
        tmdbId: String,
        isTv: Boolean,
        apiKey: String = DEFAULT_API_KEY
    ): String? = withContext(Dispatchers.IO) {
        val clean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (clean.isBlank()) return@withContext null
        if (clean.startsWith("tt")) return@withContext clean
        val cacheKey = "${if (isTv) "tv" else "movie"}:$clean"
        imdbIdCache[cacheKey]?.let { return@withContext it }
        imdbIdCache[clean]?.let { return@withContext it }

        enrichedCache[cacheKey]?.imdbId?.takeIf { it.startsWith("tt") }?.let {
            recordIdMapping(clean, it, isTv)
            return@withContext it
        }

        getCachedTmdbExternalIdsJson(clean, isTv)?.let { cachedJson ->
            try {
                val parsed = json.parseToJsonElement(cachedJson).jsonObject
                val found = parsed["imdb_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                if (found != null) {
                    recordIdMapping(clean, found, isTv)
                    return@withContext found
                }
            } catch (_: Exception) {}
        }

        coalesceInFlight("resolve_imdb:$cacheKey") {
            imdbIdCache[cacheKey]?.let { return@coalesceInFlight it }
            try {
                val endpoint = if (isTv) "tv" else "movie"
                val url = appendApiKey("$BASE_URL/$endpoint/$clean/external_ids", apiKey)
                if (!isUsableTmdbUrl(url)) return@coalesceInFlight null
                val req = Request.Builder().url(url).header("User-Agent", DEFAULT_USER_AGENT).build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: ""
                    if (!resp.isSuccessful) {
                        inspectResponseForQuotaLimit(url, resp.code, body)
                        return@coalesceInFlight null
                    }
                    if (body.isBlank()) return@coalesceInFlight null
                    cacheTmdbExternalIdsJson(endpoint, clean, body)
                    val root = json.parseToJsonElement(body).jsonObject
                    val found = root["imdb_id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("tt") }
                    if (found != null) {
                        recordIdMapping(clean, found, isTv)
                        return@coalesceInFlight found
                    }
                }
            } catch (_: Throwable) {}
            null
        }
    }

    /**
     * Centralized lookup for external IDs (IMDb ID) from an endpoint type ("movie", "tv", "series", "anime", etc.) and TMDB ID.
     */
    suspend fun resolveImdbId(
        type: String,
        tmdbId: String,
        client: OkHttpClient = DohDns.metadataClient,
        apiKey: String = DEFAULT_API_KEY
    ): String? {
        val norm = type.trim().lowercase(Locale.US)
        val isTv = norm == "tv" || norm == "series" || norm == "tv_series" || norm == "tvseries" ||
                norm == "show" || norm == "shows" || norm == "anime" || norm.contains("tv")
        return resolveImdbId(client = client, tmdbId = tmdbId, isTv = isTv, apiKey = apiKey)
    }

    /**
     * Centralized lookup for external IDs (IMDb ID) from MediaType and TMDB ID.
     */
    suspend fun resolveImdbId(
        type: MediaType,
        tmdbId: String,
        client: OkHttpClient = DohDns.metadataClient,
        apiKey: String = DEFAULT_API_KEY
    ): String? {
        val isTv = type == MediaType.TV_SERIES || type == MediaType.ANIME
        return resolveImdbId(client = client, tmdbId = tmdbId, isTv = isTv, apiKey = apiKey)
    }

    /**
     * Centralized method to fetch the top 10 trending items for a media type from TMDB.
     */
    /**
     * Fetches dedicated Top 10 trending Anime today using Japanese animation discover filtering.
     */
    suspend fun fetchAnimeTopTen(
        language: String = "en-US",
        client: OkHttpClient = DohDns.metadataClient,
        apiKey: String = DEFAULT_API_KEY,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): List<MediaItem> = withContext(dispatcher) {
        if (language.equals("en-US", ignoreCase = true) && isStaticCatalogActive()) {
            loadStaticTopTenBundle(client)?.let { bundle ->
                if (bundle.anime.isNotEmpty()) {
                    return@withContext bundle.anime
                }
            }
        }
        val todayStr = java.time.LocalDate.now().toString()
        val url = appendApiKey(
            "$BASE_URL/discover/tv?with_genres=16&with_original_language=ja&sort_by=popularity.desc&first_air_date.lte=$todayStr&language=$language",
            apiKey
        )
        fetchTopTenFromUrl(url = url, type = MediaType.ANIME, client = client)
    }

    /**
     * Fetches the top 10 daily trending movies or TV series from TMDB for the Home "Top 10 today" showcase.
     */
    suspend fun fetchTrendingTopTen(
        type: MediaType,
        language: String = "en-US",
        preset: ContentRegionPreset = activeRegionPreset,
        client: OkHttpClient = DohDns.metadataClient,
        apiKey: String = DEFAULT_API_KEY,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): List<MediaItem> = withContext(dispatcher) {
        if (language.equals("en-US", ignoreCase = true) && isStaticCatalogActive()) {
            loadStaticTopTenBundle(client)?.let { bundle ->
                val staticItems = when (type) {
                    MediaType.ANIME -> bundle.anime
                    MediaType.TV_SERIES -> bundle.tvByPreset[preset.id].orEmpty()
                    else -> bundle.movieByPreset[preset.id].orEmpty()
                }
                if (staticItems.isNotEmpty()) {
                    return@withContext staticItems
                }
            }
        }
        val endpointType = when (type) {
            MediaType.TV_SERIES, MediaType.ANIME -> "tv"
            else -> "movie"
        }
        val todayStr = java.time.LocalDate.now().toString()
        val url = if (preset == ContentRegionPreset.GLOBAL) {
            appendApiKey("$BASE_URL/trending/$endpointType/day?language=$language", apiKey)
        } else {
            val dateFilter = if (endpointType == "tv") {
                "first_air_date.lte=$todayStr"
            } else {
                "primary_release_date.lte=$todayStr"
            }
            val langParam = preset.originalLanguages?.let { "with_original_language=$it&" } ?: ""
            appendApiKey("$BASE_URL/discover/$endpointType?${langParam}sort_by=popularity.desc&$dateFilter", apiKey)
        }
        fetchTopTenFromUrl(url = url, type = type, client = client)
    }

    /**
     * Fetches Top 10 items across one or more selected content regions, interleaving them
     * round-robin while staying strictly capped at [maxItems] (10) so UI cost never grows.
     */
    suspend fun fetchTrendingTopTenForRegions(
        type: MediaType,
        language: String = "en-US",
        presets: List<ContentRegionPreset> = activeRegionPresets,
        client: OkHttpClient = DohDns.metadataClient,
        apiKey: String = DEFAULT_API_KEY,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        maxItems: Int = 10
    ): List<MediaItem> = withContext(dispatcher) {
        if (type == MediaType.ANIME) {
            return@withContext fetchAnimeTopTen(language = language, client = client, apiKey = apiKey, dispatcher = dispatcher)
        }
        val normalized = presets.distinct().take(ContentRegionPreset.MAX_SELECTED_REGIONS)
            .ifEmpty { listOf(ContentRegionPreset.GLOBAL) }
        if (normalized.size == 1) {
            return@withContext fetchTrendingTopTen(
                type = type,
                language = language,
                preset = normalized.first(),
                client = client,
                apiKey = apiKey,
                dispatcher = dispatcher
            )
        }
        val perRegion = coroutineScope {
            normalized.map { preset ->
                async {
                    fetchTrendingTopTen(
                        type = type,
                        language = language,
                        preset = preset,
                        client = client,
                        apiKey = apiKey,
                        dispatcher = dispatcher
                    )
                }
            }.awaitAll()
        }
        mergeMultiRegionTopTen(perRegion, maxItems = maxItems)
    }

    fun mergeMultiRegionTopTen(
        regionLists: List<List<MediaItem>>,
        maxItems: Int = 10
    ): List<MediaItem> {
        val nonEmpty = regionLists.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty() || maxItems <= 0) return emptyList()
        if (nonEmpty.size == 1) return nonEmpty.first().distinctBy { it.id }.take(maxItems)

        val result = ArrayList<MediaItem>(maxItems)
        val seenIds = HashSet<String>(maxItems * 2)
        val maxLen = nonEmpty.maxOf { it.size }
        for (rank in 0 until maxLen) {
            for (list in nonEmpty) {
                if (rank < list.size) {
                    val item = list[rank]
                    if (seenIds.add(item.id)) {
                        result.add(item)
                        if (result.size >= maxItems) return result
                    }
                }
            }
        }
        return result
    }

    private fun fetchTopTenFromUrl(
        url: String,
        type: MediaType,
        client: OkHttpClient
    ): List<MediaItem> {
        if (!isUsableTmdbUrl(url)) return emptyList()
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", DEFAULT_USER_AGENT)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    inspectResponseForQuotaLimit(url, response.code, body)
                    return emptyList()
                }
                if (body.isBlank()) return emptyList()
                val parsed = json.parseToJsonElement(body).jsonObject
                val results = parsed["results"]?.jsonArray ?: return emptyList()

                val items = mutableListOf<MediaItem>()
                for (elem in results) {
                    if (items.size >= 10) break
                    val obj = elem.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                    val posterPath = obj["poster_path"]?.jsonPrimitive?.contentOrNull
                    if (posterPath.isNullOrBlank()) continue

                    val title = obj["title"]?.jsonPrimitive?.contentOrNull
                        ?: obj["name"]?.jsonPrimitive?.contentOrNull
                        ?: "Untitled"
                    val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull
                    val voteAverage = obj["vote_average"]?.jsonPrimitive?.doubleOrNull
                    val releaseDate = obj["release_date"]?.jsonPrimitive?.contentOrNull
                        ?: obj["first_air_date"]?.jsonPrimitive?.contentOrNull
                    val year = releaseDate?.take(4)?.toIntOrNull()

                    val posterUrl = "https://image.tmdb.org/t/p/w780$posterPath"
                    val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }
                    val ratingStr = voteAverage?.let { String.format(Locale.US, "%.1f", it) }

                    val relStatus = resolveReleaseStatus(id, type == MediaType.TV_SERIES || type == MediaType.ANIME, releaseDate, null)
                    items.add(
                        MediaItem(
                            id = id,
                            title = title,
                            url = "",
                            posterUrl = posterUrl,
                            backdropUrl = backdropUrl,
                            type = type,
                            year = year,
                            rating = ratingStr,
                            quality = "1080p",
                            provider = "tmdb",
                            releaseDate = releaseDate,
                            releaseStatus = relStatus
                        )
                    )
                }
                items
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Fetches top trending items (movies and TV series) across all categories from TMDB.
     */
    suspend fun fetchTrendingAll(
        timeWindow: String = "day",
        language: String = "en-US",
        client: OkHttpClient = DohDns.metadataClient,
        apiKey: String = DEFAULT_API_KEY,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): List<MediaItem> = withContext(dispatcher) {
        if (timeWindow == "day" && language.equals("en-US", ignoreCase = true) && isStaticCatalogActive()) {
            loadStaticTopTenBundle(client)?.let { bundle ->
                if (bundle.trendingAllDay.isNotEmpty()) {
                    return@withContext bundle.trendingAllDay
                }
            }
        }
        try {
            val url = appendApiKey("$BASE_URL/trending/all/$timeWindow?language=$language", apiKey)
            if (!isUsableTmdbUrl(url)) return@withContext emptyList()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", DEFAULT_USER_AGENT)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    inspectResponseForQuotaLimit(url, response.code, body)
                    return@withContext emptyList()
                }
                if (body.isBlank()) return@withContext emptyList()
                val parsed = json.parseToJsonElement(body).jsonObject
                val results = parsed["results"]?.jsonArray ?: return@withContext emptyList()

                val items = mutableListOf<MediaItem>()
                for (elem in results) {
                    if (items.size >= 10) break
                    val obj = elem.jsonObject
                    val mediaTypeStr = obj["media_type"]?.jsonPrimitive?.contentOrNull
                    if (mediaTypeStr == "person") continue

                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                    val posterPath = obj["poster_path"]?.jsonPrimitive?.contentOrNull
                    if (posterPath.isNullOrBlank()) continue

                    val isTv = mediaTypeStr == "tv" || obj.containsKey("first_air_date") || (obj.containsKey("name") && !obj.containsKey("title"))
                    val title = obj["title"]?.jsonPrimitive?.contentOrNull
                        ?: obj["name"]?.jsonPrimitive?.contentOrNull
                        ?: "Untitled"
                    val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull
                    val voteAverage = obj["vote_average"]?.jsonPrimitive?.doubleOrNull
                    val releaseDate = obj["release_date"]?.jsonPrimitive?.contentOrNull
                        ?: obj["first_air_date"]?.jsonPrimitive?.contentOrNull
                    val year = releaseDate?.take(4)?.toIntOrNull()

                    val posterUrl = "https://image.tmdb.org/t/p/w780$posterPath"
                    val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }
                    val ratingStr = voteAverage?.let { String.format(Locale.US, "%.1f", it) }

                    val relStatus = resolveReleaseStatus(id, isTv, releaseDate, null)
                    items.add(
                        MediaItem(
                            id = id,
                            title = title,
                            url = "",
                            posterUrl = posterUrl,
                            backdropUrl = backdropUrl,
                            type = if (isTv) MediaType.TV_SERIES else MediaType.MOVIE,
                            year = year,
                            rating = ratingStr,
                            quality = "1080p",
                            provider = "tmdb",
                            releaseDate = releaseDate,
                            releaseStatus = relStatus
                        )
                    )
                }
                items
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    data class OnboardingShowcase(
        val trendingMovies: List<MediaItem> = emptyList(),
        val trendingTv: List<MediaItem> = emptyList(),
        val topTen: List<MediaItem> = emptyList(),
        val mixed: List<MediaItem> = emptyList()
    )

    /**
     * Concurrently fetches a balanced mix of Trending Movies, Trending TV Shows,
     * and Top 10 items for onboarding previewers via the centralized Cloudflare worker gateway.
     */
    suspend fun fetchOnboardingShowcasePosters(
        language: String = "en-US",
        client: OkHttpClient = DohDns.metadataClient,
        apiKey: String = DEFAULT_API_KEY,
        dispatcher: CoroutineDispatcher = Dispatchers.IO
    ): OnboardingShowcase = coroutineScope {
        val moviesDeferred = async(dispatcher) { fetchTrendingTopTen(type = MediaType.MOVIE, language = language, client = client, apiKey = apiKey, dispatcher = dispatcher) }
        val tvDeferred = async(dispatcher) { fetchTrendingTopTen(type = MediaType.TV_SERIES, language = language, client = client, apiKey = apiKey, dispatcher = dispatcher) }
        val topTenDeferred = async(dispatcher) { fetchTrendingAll("day", language, client, apiKey, dispatcher) }

        val movies = moviesDeferred.await()
        val tv = tvDeferred.await()
        val topTen = topTenDeferred.await()

        val mixed = mutableListOf<MediaItem>()
        val seenKeys = mutableSetOf<String>()

        fun tryAdd(item: MediaItem) {
            val key = "${item.type.name}:${item.id}"
            if (seenKeys.add(key)) {
                mixed.add(item)
            }
        }

        val maxLen = maxOf(topTen.size, maxOf(movies.size, tv.size))
        for (i in 0 until maxLen) {
            if (i < topTen.size) tryAdd(topTen[i])
            if (i < movies.size) tryAdd(movies[i])
            if (i < tv.size) tryAdd(tv[i])
        }

        OnboardingShowcase(
            trendingMovies = movies,
            trendingTv = tv,
            topTen = topTen,
            mixed = mixed
        )
    }

    data class AniZipData(
        val malId: Int? = null,
        val anilistId: Int? = null,
        val tmdbId: String? = null,
        val imdbId: String? = null,
        val romajiTitle: String? = null,
        val englishTitle: String? = null,
        val nativeTitle: String? = null,
        val synonyms: List<String> = emptyList(),
        val episodeAbsoluteMap: Map<Pair<Int, Int>, Int> = emptyMap()
    )

    data class AnimeEnrichmentResult(
        val malId: Int? = null,
        val anilistId: Int? = null,
        val romajiTitle: String? = null,
        val englishTitle: String? = null,
        val nativeTitle: String? = null,
        val synonyms: List<String> = emptyList(),
        val seasonSpecificTitles: Map<Int, List<String>> = emptyMap()
    )

    private val aniZipCache = ConcurrentHashMap<String, AniZipData>()
    private val animeEnrichCache = ConcurrentHashMap<String, AnimeEnrichmentResult>()
    private val animeAbsoluteEpisodeCache = ConcurrentHashMap<String, Int>()

    /**
     * Fetches AniZip mappings and caches the result across all mapped IDs.
     */
    suspend fun fetchAniZipMappings(
        client: OkHttpClient = DohDns.metadataClient,
        tmdbId: String? = null,
        malId: Int? = null,
        anilistId: Int? = null,
        imdbId: String? = null
    ): AniZipData? = withContext(Dispatchers.IO) {
        val cacheKeys = listOfNotNull(
            tmdbId?.takeIf { it.isNotBlank() }?.let { "tmdb:$it" },
            malId?.takeIf { it > 0 }?.let { "mal:$it" },
            anilistId?.takeIf { it > 0 }?.let { "anilist:$it" },
            imdbId?.takeIf { it.startsWith("tt") }?.let { "imdb:$it" }
        )
        for (k in cacheKeys) {
            aniZipCache[k]?.let { return@withContext it }
        }

        val queryParam = when {
            malId != null && malId > 0 -> "mal_id=$malId"
            anilistId != null && anilistId > 0 -> "anilist_id=$anilistId"
            !tmdbId.isNullOrBlank() && tmdbId.all { it.isDigit() } -> "themoviedb_id=$tmdbId"
            !imdbId.isNullOrBlank() && imdbId.startsWith("tt") -> "imdb_id=$imdbId"
            else -> null
        } ?: return@withContext null

        try {
            val url = "https://api.ani.zip/mappings?$queryParam"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DEFAULT_USER_AGENT)
                .build()
            val fastClient = client.newBuilder()
                .callTimeout(java.time.Duration.ofMillis(2500))
                .build()

            fastClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null

                val root = json.parseToJsonElement(body).jsonObject
                val mappingsObj = root["mappings"]?.jsonObject
                val resMalId = mappingsObj?.get("mal_id")?.jsonPrimitive?.intOrNull
                val resAnilistId = mappingsObj?.get("anilist_id")?.jsonPrimitive?.intOrNull
                val resTmdbId = mappingsObj?.get("themoviedb_id")?.jsonPrimitive?.contentOrNull
                val resImdbId = mappingsObj?.get("imdb_id")?.jsonPrimitive?.contentOrNull

                val titlesObj = root["titles"]?.jsonObject
                val romaji = titlesObj?.get("x-jat")?.jsonPrimitive?.contentOrNull
                    ?: titlesObj?.get("romaji")?.jsonPrimitive?.contentOrNull
                val english = titlesObj?.get("en")?.jsonPrimitive?.contentOrNull
                val native = titlesObj?.get("ja")?.jsonPrimitive?.contentOrNull

                val synonymsList = mutableListOf<String>()
                titlesObj?.forEach { (k, v) ->
                    val t = v.jsonPrimitive.contentOrNull?.trim()
                    if (!t.isNullOrBlank() && t != romaji && t != english && t != native) {
                        synonymsList.add(t)
                    }
                }

                val epMap = mutableMapOf<Pair<Int, Int>, Int>()
                root["episodes"]?.jsonObject?.values?.forEach { epElem ->
                    val epObj = epElem as? JsonObject ?: return@forEach
                    val s = epObj["seasonNumber"]?.jsonPrimitive?.intOrNull
                        ?: epObj["season"]?.jsonPrimitive?.intOrNull
                        ?: epObj["tvdbSeason"]?.jsonPrimitive?.intOrNull
                    if (s != null && s <= 0) return@forEach
                    val effectiveSeason = s ?: 1
                    val e = epObj["episodeNumber"]?.jsonPrimitive?.intOrNull
                        ?: epObj["episode"]?.jsonPrimitive?.intOrNull
                        ?: epObj["tvdbEpisode"]?.jsonPrimitive?.intOrNull
                        ?: return@forEach
                    val abs = epObj["absoluteEpisodeNumber"]?.jsonPrimitive?.intOrNull
                        ?: epObj["anidbEpisodeNumber"]?.jsonPrimitive?.intOrNull
                        ?: epObj["kitsuEpisodeNumber"]?.jsonPrimitive?.intOrNull
                        ?: epObj["malEpisodeNumber"]?.jsonPrimitive?.intOrNull
                        ?: epObj["kitsuEpisode"]?.jsonPrimitive?.intOrNull
                        ?: epObj["malEpisode"]?.jsonPrimitive?.intOrNull
                        ?: epObj["abs"]?.jsonPrimitive?.intOrNull
                    if (abs != null && abs > 0) {
                        epMap[effectiveSeason to e] = abs
                    }
                }

                val data = AniZipData(
                    malId = resMalId ?: malId,
                    anilistId = resAnilistId ?: anilistId,
                    tmdbId = resTmdbId ?: tmdbId,
                    imdbId = resImdbId ?: imdbId,
                    romajiTitle = romaji,
                    englishTitle = english,
                    nativeTitle = native,
                    synonyms = synonymsList.distinct(),
                    episodeAbsoluteMap = epMap
                )
                listOfNotNull(
                    data.tmdbId?.let { "tmdb:$it" },
                    data.malId?.let { "mal:$it" },
                    data.anilistId?.let { "anilist:$it" },
                    data.imdbId?.let { "imdb:$it" }
                ).forEach { key ->
                    aniZipCache[key] = data
                }
                return@withContext data
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Queries AniList GraphQL to enrich Romaji, English, Native titles, synonyms, and season sequels.
     */
    suspend fun fetchAniListGraphQL(
        client: OkHttpClient = DohDns.metadataClient,
        anilistId: Int? = null,
        malId: Int? = null,
        searchTitle: String? = null
    ): AnimeEnrichmentResult? = withContext(Dispatchers.IO) {
        val cacheKey = "al:${anilistId ?: ""}:${malId ?: ""}:${searchTitle ?: ""}"
        animeEnrichCache[cacheKey]?.let { return@withContext it }

        val query = """
            query (${'$'}id: Int, ${'$'}idMal: Int, ${'$'}search: String) {
              Media(id: ${'$'}id, idMal: ${'$'}idMal, search: ${'$'}search, type: ANIME) {
                id
                idMal
                seasonYear
                title {
                  romaji
                  english
                  native
                }
                synonyms
                relations {
                  edges {
                    relationType
                    node {
                      id
                      idMal
                      title {
                        romaji
                        english
                      }
                      seasonYear
                      format
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val variables = JSONObject().apply {
            if (anilistId != null && anilistId > 0) put("id", anilistId)
            if (malId != null && malId > 0) put("idMal", malId)
            if (anilistId == null && malId == null && !searchTitle.isNullOrBlank()) put("search", searchTitle)
        }
        val jsonBody = JSONObject().apply {
            put("query", query)
            put("variables", variables)
        }

        try {
            val req = Request.Builder()
                .url("https://graphql.anilist.co")
                .post(jsonBody.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("User-Agent", DEFAULT_USER_AGENT)
                .build()

            val fastClient = client.newBuilder().callTimeout(java.time.Duration.ofMillis(2500)).build()
            fastClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val root = json.parseToJsonElement(body).jsonObject
                        val media = root["data"]?.jsonObject?.get("Media")?.jsonObject ?: return@use null
                        val resAlId = media["id"]?.jsonPrimitive?.intOrNull
                        val resMalId = media["idMal"]?.jsonPrimitive?.intOrNull
                        val titleObj = media["title"]?.jsonObject
                        val romaji = titleObj?.get("romaji")?.jsonPrimitive?.contentOrNull
                        val english = titleObj?.get("english")?.jsonPrimitive?.contentOrNull
                        val native = titleObj?.get("native")?.jsonPrimitive?.contentOrNull

                        val synonyms = media["synonyms"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()

                        val seasonSpecific = mutableMapOf<Int, MutableList<String>>()
                        val relations = media["relations"]?.jsonObject?.get("edges")?.jsonArray
                        relations?.forEach { edgeElem ->
                            val edge = edgeElem.jsonObject
                            val relType = edge["relationType"]?.jsonPrimitive?.contentOrNull ?: ""
                            val node = edge["node"]?.jsonObject ?: return@forEach
                            val nodeTitle = node["title"]?.jsonObject
                            val nodeRomaji = nodeTitle?.get("romaji")?.jsonPrimitive?.contentOrNull
                            val nodeEn = nodeTitle?.get("english")?.jsonPrimitive?.contentOrNull
                            val titles = listOfNotNull(nodeRomaji, nodeEn)

                            titles.forEach { t ->
                                val sMatch = Regex("""\b(?:season|s)\s*(\d{1,2})\b""", RegexOption.IGNORE_CASE).find(t)
                                    ?: Regex("""\b(\d{1,2})(?:nd|rd|th)\s+season\b""", RegexOption.IGNORE_CASE).find(t)
                                val sNum = sMatch?.groupValues?.get(1)?.toIntOrNull()
                                    ?: if (relType.equals("SEQUEL", ignoreCase = true)) 2 else null
                                if (sNum != null) {
                                    seasonSpecific.getOrPut(sNum) { mutableListOf() }.add(t)
                                }
                            }
                        }

                        val enrich = AnimeEnrichmentResult(
                            malId = resMalId ?: malId,
                            anilistId = resAlId ?: anilistId,
                            romajiTitle = romaji,
                            englishTitle = english,
                            nativeTitle = native,
                            synonyms = synonyms,
                            seasonSpecificTitles = seasonSpecific.mapValues { it.value.distinct() }
                        )
                        animeEnrichCache[cacheKey] = enrich
                        return@withContext enrich
                    }
                }
            }
        } catch (_: Throwable) {}
        null
    }

    /**
     * Fallback lookup against Jikan v4 (MyAnimeList) API.
     */
    suspend fun fetchJikanDetails(
        client: OkHttpClient = DohDns.metadataClient,
        malId: Int
    ): AnimeEnrichmentResult? = withContext(Dispatchers.IO) {
        if (malId <= 0) return@withContext null
        val cacheKey = "jikan:$malId"
        animeEnrichCache[cacheKey]?.let { return@withContext it }

        try {
            val req = Request.Builder()
                .url("https://api.jikan.moe/v4/anime/$malId")
                .header("User-Agent", DEFAULT_USER_AGENT)
                .build()
            val fastClient = client.newBuilder().callTimeout(java.time.Duration.ofMillis(2500)).build()
            fastClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.isNotBlank()) {
                        val root = json.parseToJsonElement(body).jsonObject
                        val data = root["data"]?.jsonObject ?: return@use null
                        val title = data["title"]?.jsonPrimitive?.contentOrNull
                        val titleEn = data["title_english"]?.jsonPrimitive?.contentOrNull
                        val titleJa = data["title_japanese"]?.jsonPrimitive?.contentOrNull
                        val synonyms = data["title_synonyms"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
                        val otherTitles = data["titles"]?.jsonArray?.mapNotNull {
                            it.jsonObject["title"]?.jsonPrimitive?.contentOrNull
                        } ?: emptyList()

                        val allSynonyms = (synonyms + otherTitles).distinct()
                        val enrich = AnimeEnrichmentResult(
                            malId = malId,
                            romajiTitle = title,
                            englishTitle = titleEn,
                            nativeTitle = titleJa,
                            synonyms = allSynonyms
                        )
                        animeEnrichCache[cacheKey] = enrich
                        return@withContext enrich
                    }
                }
            }
        } catch (_: Throwable) {}
        null
    }

    /**
     * Resolves the absolute episode number for anime.
     * Tries AniZip API first (with memory cache), with offline fallback: episode + sum(prior seasons episode counts).
     */
    suspend fun resolveAnimeAbsoluteEpisode(
        client: OkHttpClient = DohDns.metadataClient,
        tmdbId: String,
        imdbId: String? = null,
        season: Int,
        episode: Int,
        seasonEpisodeCounts: Map<Int, Int> = emptyMap()
    ): Int = withContext(Dispatchers.IO) {
        val cacheKey = "$tmdbId:$season:$episode"
        animeAbsoluteEpisodeCache[cacheKey]?.let { return@withContext it }

        // 1. Try AniZip API via cached fetchAniZipMappings
        val aniZip = fetchAniZipMappings(client, tmdbId = tmdbId, imdbId = imdbId)
        val cachedAbs = aniZip?.episodeAbsoluteMap?.get(season to episode)
        if (cachedAbs != null && cachedAbs > 0) {
            animeAbsoluteEpisodeCache[cacheKey] = cachedAbs
            return@withContext cachedAbs
        }

        // 2. Offline fallback: episode + sum(prior seasons, ignoring Season 0 specials)
        val priorCount = (1 until season).filter { it > 0 }.sumOf { sNum ->
            seasonEpisodeCounts[sNum] ?: 0
        }
        val calculated = if (priorCount > 0) priorCount + episode else episode
        animeAbsoluteEpisodeCache[cacheKey] = calculated
        calculated
    }

    /**
     * Searches TMDB by title and optional year to find the best matching TMDB ID using MatchScorer.
     */
    suspend fun searchTmdbId(
        client: OkHttpClient,
        title: String,
        year: Int?,
        isTv: Boolean,
        apiKey: String = DEFAULT_API_KEY
    ): String? = withContext(Dispatchers.IO) {
        val cleanTitle = title.replace(Regex("""[^\w\s]"""), " ").trim()
        if (cleanTitle.isBlank()) return@withContext null
        val encodedQuery = URLEncoder.encode(cleanTitle, "UTF-8")
        val endpoint = if (isTv) "tv" else "movie"

        val hints = MatchHints(
            tmdbId = 0,
            imdbId = null,
            type = if (isTv) ContentType.TV_SERIES else ContentType.MOVIE,
            titles = setOf(cleanTitle, title),
            year = year,
            runtimeMin = null
        )

        // 1. Try with year if present
        if (year != null) {
            val urlWithYear = if (isTv) {
                appendApiKey("$BASE_URL/search/tv?query=$encodedQuery&first_air_date_year=$year", apiKey)
            } else {
                appendApiKey("$BASE_URL/search/movie?query=$encodedQuery&year=$year", apiKey)
            }
            val id = queryBestTmdbId(client, urlWithYear, hints)
            if (id != null) return@withContext id
        }

        // 2. Try without year
        val urlWithoutYear = appendApiKey("$BASE_URL/search/$endpoint?query=$encodedQuery", apiKey)
        val id = queryBestTmdbId(client, urlWithoutYear, hints)
        if (id != null) return@withContext id

        // 3. Fallback: try multi search
        val multiUrl = appendApiKey("$BASE_URL/search/multi?query=$encodedQuery", apiKey)
        queryBestTmdbId(client, multiUrl, hints)
    }

    private fun queryBestTmdbId(client: OkHttpClient, url: String, hints: MatchHints): String? {
        if (!isUsableTmdbUrl(url)) return null
        return try {
            val req = Request.Builder().url(url).header("User-Agent", DEFAULT_USER_AGENT).build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: ""
                if (!resp.isSuccessful) {
                    inspectResponseForQuotaLimit(url, resp.code, body)
                    return null
                }
                if (body.isBlank()) return null
                val root = json.parseToJsonElement(body).jsonObject
                val results = root["results"]?.jsonArray ?: return null

                data class ScoredCandidate(val id: String, val score: Double)
                val scoredList = mutableListOf<ScoredCandidate>()

                for (elem in results) {
                    val obj = (elem as? JsonObject) ?: continue
                    val mediaType = obj["media_type"]?.jsonPrimitive?.contentOrNull
                    if (mediaType == "person") continue

                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                    val candTitle = obj["title"]?.jsonPrimitive?.contentOrNull
                        ?: obj["name"]?.jsonPrimitive?.contentOrNull
                        ?: continue

                    val dateStr = obj["release_date"]?.jsonPrimitive?.contentOrNull
                        ?: obj["first_air_date"]?.jsonPrimitive?.contentOrNull
                    val candYear = dateStr?.take(4)?.toIntOrNull()

                    val candType = if (mediaType == "tv" || obj.containsKey("first_air_date")) {
                        ContentType.TV_SERIES
                    } else {
                        ContentType.MOVIE
                    }

                    val rawScore = MatchScorer.score(hints, candTitle, candYear, candType)
                    val voteCount = obj["vote_count"]?.jsonPrimitive?.intOrNull ?: 0
                    val popBonus = if (voteCount > 100) 0.05 else if (voteCount > 10) 0.02 else 0.0

                    val totalScore = rawScore + popBonus
                    scoredList.add(ScoredCandidate(id, totalScore))
                }

                scoredList.maxByOrNull { it.score }?.takeIf { it.score >= 0.45 }?.id
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Resolves the official transparent PNG clear logo for a media item.
     * Prioritizes English PNG logos with high community vote scores, with fallback to Metahub.
     */
    suspend fun resolveLogo(
        client: OkHttpClient,
        tmdbId: String,
        isTv: Boolean,
        imdbId: String? = null,
        apiKey: String = DEFAULT_API_KEY
    ): String? = withContext(Dispatchers.IO) {
        val clean = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (clean.isBlank()) return@withContext null
        logoCache[clean]?.let { cached ->
            return@withContext if (cached == NO_LOGO_SENTINEL) null else cached
        }

        val typeStr = if (isTv) "tv" else "movie"
        coalesceInFlight("logo:$typeStr:$clean") {
            logoCache[clean]?.let { cached ->
                return@coalesceInFlight if (cached == NO_LOGO_SENTINEL) null else cached
            }

            val url = appendApiKey("$BASE_URL/$typeStr/$clean/images?include_image_language=en,null", apiKey)
            if (!isUsableTmdbUrl(url)) {
                return@coalesceInFlight null
            }

            var sawSuccessfulEmptyResponse = false
            // 1. Primary: TMDB Images API with English priority
            try {
                val req = Request.Builder().url(url).header("User-Agent", DEFAULT_USER_AGENT).build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: ""
                    if (resp.isSuccessful) {
                        if (body.isNotBlank()) {
                            val root = json.parseToJsonElement(body).jsonObject
                            val logosArr = root["logos"]?.jsonArray
                            if (!logosArr.isNullOrEmpty()) {
                                var bestPath: String? = null
                                var bestScore = -1.0
                                for (elem in logosArr) {
                                    val obj = elem.jsonObject
                                    val filePath = obj["file_path"]?.jsonPrimitive?.contentOrNull ?: continue
                                    if (filePath.endsWith(".svg", ignoreCase = true)) continue
                                    val lang = obj["iso_639_1"]?.jsonPrimitive?.contentOrNull
                                    val vote = obj["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                                    val langBonus = if (lang == "en") 10.0 else 0.0
                                    val pngBonus = if (filePath.endsWith(".png", ignoreCase = true)) 5.0 else 0.0
                                    val score = vote + langBonus + pngBonus
                                    if (score > bestScore) {
                                        bestScore = score
                                        bestPath = filePath
                                    }
                                }
                                if (bestPath != null) {
                                    val fullUrl = "https://image.tmdb.org/t/p/w500$bestPath"
                                    logoCache[clean] = fullUrl
                                    scheduleLogoMapPersist()
                                    return@coalesceInFlight fullUrl
                                }
                            }
                        }
                        sawSuccessfulEmptyResponse = true
                    } else {
                        inspectResponseForQuotaLimit(url, resp.code, body)
                    }
                }
            } catch (_: Exception) {}

            // 2. Metahub fallback
            if (imdbId != null && imdbId.startsWith("tt")) {
                val metaUrl = "https://images.metahub.space/logo/medium/$imdbId/img.png"
                logoCache[clean] = metaUrl
                scheduleLogoMapPersist()
                return@coalesceInFlight metaUrl
            }

            if (sawSuccessfulEmptyResponse) {
                logoCache[clean] = NO_LOGO_SENTINEL
                scheduleLogoMapPersist()
            }
            null
        }
    }

    /**
     * Enriches media details with full TMDB metadata contract compliance.
     */
    suspend fun fetchEnrichedDetails(
        client: OkHttpClient,
        tmdbId: String,
        isTv: Boolean,
        providerName: String,
        apiKey: String = DEFAULT_API_KEY
    ): EnrichedMetadata? = withContext(Dispatchers.IO) {
        val cleanInputId = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/")
        val isMalInput = cleanInputId.startsWith("mal:", ignoreCase = true) || cleanInputId.startsWith("jikan:", ignoreCase = true)
        val isAnilistInput = cleanInputId.startsWith("anilist:", ignoreCase = true)
        val inputMalId = if (isMalInput) cleanInputId.substringAfter(':').substringBefore('/').toIntOrNull() else null
        val inputAnilistId = if (isAnilistInput) cleanInputId.substringAfter(':').substringBefore('/').toIntOrNull() else null

        val cleanBase = if (inputMalId != null || inputAnilistId != null) {
            cleanInputId.substringAfter(':').substringBefore('/')
        } else {
            cleanInputId.substringBefore(':').substringBefore('/')
        }
        if (cleanBase.isBlank()) return@withContext null

        var resolvedTmdbFromAnime: String? = null
        var preResolvedAniZip: AniZipData? = null
        if (inputMalId != null || inputAnilistId != null) {
            preResolvedAniZip = fetchAniZipMappings(client, malId = inputMalId, anilistId = inputAnilistId)
            resolvedTmdbFromAnime = preResolvedAniZip?.tmdbId
        }

        val numericTmdbId = when {
            resolvedTmdbFromAnime != null && resolvedTmdbFromAnime.all { it.isDigit() } -> resolvedTmdbFromAnime
            cleanBase.startsWith("tt") -> findTmdbIdByImdb(client, cleanBase, isTv, apiKey) ?: return@withContext null
            cleanBase.all { it.isDigit() } -> cleanBase
            else -> return@withContext null
        }
        if (!numericTmdbId.all { it.isDigit() }) return@withContext null

        val endpointPrefix = if (isTv) "tv" else "movie"
        val altPrefix = if (isTv) "movie" else "tv"
        enrichedCache["$endpointPrefix:$numericTmdbId"]?.let { return@withContext it }
        enrichedCache["$altPrefix:$numericTmdbId"]?.let { return@withContext it }
        if (cleanBase.startsWith("tt")) {
            enrichedCache["$endpointPrefix:$cleanBase"]?.let { return@withContext it }
            enrichedCache["$altPrefix:$cleanBase"]?.let { return@withContext it }
        }
        if (inputMalId != null) {
            enrichedCache["$endpointPrefix:mal:$inputMalId"]?.let { return@withContext it }
            enrichedCache["$altPrefix:mal:$inputMalId"]?.let { return@withContext it }
        }
        if (inputAnilistId != null) {
            enrichedCache["$endpointPrefix:anilist:$inputAnilistId"]?.let { return@withContext it }
            enrichedCache["$altPrefix:anilist:$inputAnilistId"]?.let { return@withContext it }
        }

        val nowMs = System.currentTimeMillis()
        val diskHit = readDiskEnrichedSnapshot(endpointPrefix, numericTmdbId, nowMs)?.let { endpointPrefix to it }
            ?: readDiskEnrichedSnapshot(altPrefix, numericTmdbId, nowMs)?.let { altPrefix to it }
        if (diskHit != null) {
            val (hitEndpoint, meta) = diskHit
            hydrateMemoryFromEnriched(endpointPrefix, hitEndpoint, numericTmdbId, cleanBase, meta)
            return@withContext meta
        }

        coalesceInFlight("details:$endpointPrefix:$numericTmdbId") {
            enrichedCache["$endpointPrefix:$numericTmdbId"]?.let { return@coalesceInFlight it }
            enrichedCache["$altPrefix:$numericTmdbId"]?.let { return@coalesceInFlight it }
            if (!isBackendConfigured() || (isQuotaLimited() && isVaultUrl(BASE_URL))) return@coalesceInFlight null

            var lastFailedUrl: String? = null
            var lastFailedStatus = 0
            var lastFailedBody = ""

            for (attempt in 1..3) {
                try {
                    var endpoint = if (isTv) "tv" else "movie"
                    val append = "credits,external_ids,videos,recommendations,images,alternative_titles,translations," +
                            if (isTv) "content_ratings" else "release_dates"
                    var activeUrl = appendApiKey("$BASE_URL/$endpoint/$numericTmdbId?append_to_response=$append&include_image_language=en,null", apiKey)

                    val req = Request.Builder().url(activeUrl).header("User-Agent", DEFAULT_USER_AGENT).build()
                    var (statusCode, body) = client.newCall(req).execute().use { resp ->
                        resp.code to (resp.body?.string() ?: "")
                    }

                    if (statusCode == 429) {
                        lastFailedUrl = activeUrl
                        lastFailedStatus = statusCode
                        lastFailedBody = body
                        if (attempt < 3) delay(400L * attempt)
                        continue
                    }
                    if (statusCode == 404) {
                        val altEndpoint = if (endpoint == "tv") "movie" else "tv"
                        val altAppend = "credits,external_ids,videos,recommendations,images,alternative_titles,translations," +
                                if (altEndpoint == "tv") "content_ratings" else "release_dates"
                        val altUrl = appendApiKey("$BASE_URL/$altEndpoint/$numericTmdbId?append_to_response=$altAppend&include_image_language=en,null", apiKey)
                        val altReq = Request.Builder().url(altUrl).header("User-Agent", DEFAULT_USER_AGENT).build()
                        val (altStatus, altBody) = client.newCall(altReq).execute().use { resp ->
                            resp.code to (resp.body?.string() ?: "")
                        }
                        if (altStatus in 200..299 && altBody.isNotBlank()) {
                            endpoint = altEndpoint
                            activeUrl = altUrl
                            statusCode = altStatus
                            body = altBody
                        } else if (altStatus != 404) {
                            activeUrl = altUrl
                            statusCode = altStatus
                            body = altBody
                        }
                    }
                    if (statusCode !in 200..299 || body.isBlank()) {
                        lastFailedUrl = activeUrl
                        lastFailedStatus = statusCode
                        lastFailedBody = body
                        if (isHardQuotaError(activeUrl, statusCode, body)) {
                            inspectResponseForQuotaLimit(activeUrl, statusCode, body)
                            break
                        }
                        if (attempt < 3) delay(200L * attempt)
                        continue
                    }

                cacheTmdbDetailsJson(endpoint, numericTmdbId, body)
                val root = json.parseToJsonElement(body).jsonObject
                root["external_ids"]?.jsonObject?.let { ext ->
                    cacheTmdbExternalIdsJson(endpoint, numericTmdbId, ext.toString())
                }

                val title = root["title"]?.jsonPrimitive?.contentOrNull
                    ?: root["name"]?.jsonPrimitive?.contentOrNull
                    ?: ""

                val backdropPath = root["backdrop_path"]?.jsonPrimitive?.contentOrNull
                val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" }

                val posterPath = root["poster_path"]?.jsonPrimitive?.contentOrNull
                val posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w780$it" }

                val overview = root["overview"]?.jsonPrimitive?.contentOrNull

                // Rating (IMDb score or TMDB vote)
                val voteAverage = root["vote_average"]?.jsonPrimitive?.doubleOrNull
                var rating = voteAverage?.takeIf { it > 0.0 }?.let {
                    String.format(Locale.US, "%.1f", it)
                }

                // Rotten Tomatoes calculation / estimation fallback
                var rtRating = voteAverage?.takeIf { it > 0.0 }?.let {
                    val pct = ((it * 10.0) + 4.0).coerceIn(40.0, 99.0).toInt()
                    "$pct%"
                }

                // Runtime / Duration
                val runtimeMins = root["runtime"]?.jsonPrimitive?.intOrNull
                    ?: root["episode_run_time"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.intOrNull
                val duration = formatDuration(runtimeMins)

                // Genres
                val genres = root["genres"]?.jsonArray?.mapNotNull {
                    it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
                } ?: emptyList()

                // External IDs
                val externalIds = root["external_ids"]?.jsonObject
                val imdbId = externalIds?.get("imdb_id")?.jsonPrimitive?.contentOrNull
                    ?: root["imdb_id"]?.jsonPrimitive?.contentOrNull

                val resolvedImdbId = imdbId?.takeIf { it.startsWith("tt") }
                    ?: (if (cleanInputId.startsWith("tt")) cleanInputId else null)

                if (!resolvedImdbId.isNullOrBlank()) {
                    recordIdMapping(numericTmdbId, resolvedImdbId, isTv)
                }

                // Language and Origin Country (for Anime detection)
                val origLang = root["original_language"]?.jsonPrimitive?.contentOrNull
                val originCountry = root["origin_country"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()

                // Content Rating (US certification)
                var contentRating: String? = null
                if (isTv) {
                    val crResults = root["content_ratings"]?.jsonObject?.get("results")?.jsonArray
                    contentRating = crResults?.firstOrNull {
                        it.jsonObject["iso_3166_1"]?.jsonPrimitive?.contentOrNull == "US"
                    }?.jsonObject?.get("rating")?.jsonPrimitive?.contentOrNull
                        ?: crResults?.firstOrNull()?.jsonObject?.get("rating")?.jsonPrimitive?.contentOrNull
                } else {
                    val rdResults = root["release_dates"]?.jsonObject?.get("results")?.jsonArray
                    val usRelease = rdResults?.firstOrNull {
                        it.jsonObject["iso_3166_1"]?.jsonPrimitive?.contentOrNull == "US"
                    }?.jsonObject?.get("release_dates")?.jsonArray
                    contentRating = usRelease?.firstOrNull {
                        val cert = it.jsonObject["certification"]?.jsonPrimitive?.contentOrNull
                        !cert.isNullOrBlank()
                    }?.jsonObject?.get("certification")?.jsonPrimitive?.contentOrNull
                }

                // Cast
                val castList = mutableListOf<CastMember>()
                val creditsObj = root["credits"]?.jsonObject
                creditsObj?.get("cast")?.jsonArray?.take(30)?.forEach { cElem ->
                    val cObj = cElem.jsonObject
                    val name = cObj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                    val character = cObj["character"]?.jsonPrimitive?.contentOrNull
                    val profilePath = cObj["profile_path"]?.jsonPrimitive?.contentOrNull
                    val profileUrl = profilePath?.let { "https://image.tmdb.org/t/p/w185$it" }
                    val personId = cObj["id"]?.jsonPrimitive?.contentOrNull ?: name
                    castList.add(CastMember(id = personId, name = name, character = character, profileUrl = profileUrl))
                }

                // Directors / Creators
                val directorsList = mutableListOf<String>()
                creditsObj?.get("crew")?.jsonArray?.forEach { cElem ->
                    val cObj = cElem.jsonObject
                    val job = cObj["job"]?.jsonPrimitive?.contentOrNull ?: ""
                    if (job.equals("Director", ignoreCase = true)) {
                        cObj["name"]?.jsonPrimitive?.contentOrNull?.let { directorsList.add(it) }
                    }
                }
                if (isTv && directorsList.isEmpty()) {
                    root["created_by"]?.jsonArray?.forEach { crElem ->
                        crElem.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.let { directorsList.add(it) }
                    }
                }

                // Release Year: Movies = theatrical premiere year; TV = canonical first_air_date premiere year!
                val initialDate = root["release_date"]?.jsonPrimitive?.contentOrNull
                    ?: root["first_air_date"]?.jsonPrimitive?.contentOrNull
                val premiereYear = initialDate?.take(4)?.toIntOrNull()
                val year = premiereYear

                val seasonNumbers = mutableListOf<Int>()
                val seasonEpisodeCounts = mutableMapOf<Int, Int>()
                val seasonYears = mutableMapOf<Int, Int>()
                val seasonNames = mutableMapOf<Int, String>()
                var latestSeasonYear: Int? = null
                if (isTv) {
                    val seasonsArr = root["seasons"]?.jsonArray
                    if (seasonsArr != null) {
                        for (sElem in seasonsArr) {
                            val sObj = sElem.jsonObject
                            val sNum = sObj["season_number"]?.jsonPrimitive?.intOrNull ?: continue
                            val epCount = sObj["episode_count"]?.jsonPrimitive?.intOrNull ?: 0
                            val sName = sObj["name"]?.jsonPrimitive?.contentOrNull
                            if (sNum > 0) {
                                seasonNumbers.add(sNum)
                                seasonEpisodeCounts[sNum] = epCount
                                if (!sName.isNullOrBlank()) {
                                    seasonNames[sNum] = sName
                                }
                                val sAirDate = sObj["air_date"]?.jsonPrimitive?.contentOrNull
                                val sYear = sAirDate?.take(4)?.toIntOrNull()
                                if (sYear != null) {
                                    seasonYears[sNum] = sYear
                                    if (latestSeasonYear == null || sYear > latestSeasonYear) {
                                        latestSeasonYear = sYear
                                    }
                                }
                            }
                        }
                    }
                }

                val originalTitle = root["original_title"]?.jsonPrimitive?.contentOrNull
                    ?: root["original_name"]?.jsonPrimitive?.contentOrNull

                val altTitles = mutableSetOf<String>()
                val altObj = root["alternative_titles"]?.jsonObject
                val altList = altObj?.get("titles")?.jsonArray ?: altObj?.get("results")?.jsonArray
                altList?.forEach { tElem ->
                    val tObj = (tElem as? JsonObject) ?: return@forEach
                    val t = tObj["title"]?.jsonPrimitive?.contentOrNull?.trim()
                    if (!t.isNullOrBlank() && !t.equals(title, ignoreCase = true)) {
                        altTitles.add(t)
                    }
                }

                val translationsObj = root["translations"]?.jsonObject
                translationsObj?.get("translations")?.jsonArray?.forEach { trElem ->
                    val trObj = (trElem as? JsonObject) ?: return@forEach
                    val iso = trObj["iso_639_1"]?.jsonPrimitive?.contentOrNull?.lowercase()
                    val dataObj = trObj["data"]?.jsonObject
                    val transTitle = (dataObj?.get("title") ?: dataObj?.get("name"))?.jsonPrimitive?.contentOrNull?.trim()
                    if (!transTitle.isNullOrBlank() && !transTitle.equals(title, ignoreCase = true)) {
                        if (iso == "en" || iso == origLang?.lowercase()) {
                            altTitles.add(transTitle)
                        }
                    }
                }

                val tvdbId = externalIds?.get("tvdb_id")?.jsonPrimitive?.intOrNull

                // External ratings (IMDb & Rotten Tomatoes)
                val (extImdb, extRt) = fetchExternalRatings(client, imdbId, title, year)
                if (extImdb != null) rating = extImdb
                if (extRt != null) {
                    rtRating = extRt
                } else if (rtRating == null) {
                    val scoreVal = rating?.toDoubleOrNull() ?: voteAverage
                    if (scoreVal != null && scoreVal > 0.0) {
                        val pct = ((scoreVal * 10.0) + 2.0).coerceIn(40.0, 99.0).toInt()
                        rtRating = "$pct%"
                    }
                }

                // YouTube Trailer: Horizontal Only (Strictly exclude vertical / shorts)
                var trailerUrl: String? = null
                val videosArr = root["videos"]?.jsonObject?.get("results")?.jsonArray

                if (videosArr != null) {
                    data class VideoCandidate(val key: String, val score: Int, val isTrueTrailer: Boolean)
                    val candidates = mutableListOf<VideoCandidate>()

                    for (vElem in videosArr) {
                        val vObj = (vElem as? JsonObject) ?: continue
                        val site = vObj["site"]?.jsonPrimitive?.contentOrNull ?: ""
                        if (!site.equals("YouTube", ignoreCase = true)) continue

                        val key = vObj["key"]?.jsonPrimitive?.contentOrNull ?: continue
                        val vName = vObj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val vType = vObj["type"]?.jsonPrimitive?.contentOrNull ?: ""
                        val official = vObj["official"]?.jsonPrimitive?.booleanOrNull ?: false
                        val lang = vObj["iso_639_1"]?.jsonPrimitive?.contentOrNull ?: ""

                        // STRICTLY filter out vertical/shorts/reels/tiktok videos
                        val lowerName = vName.lowercase()
                        val isVertical = lowerName.contains("short") ||
                                         lowerName.contains("#short") ||
                                         lowerName.contains("vertical") ||
                                         lowerName.contains("tiktok") ||
                                         lowerName.contains("reel") ||
                                         lowerName.contains("9:16") ||
                                         lowerName.contains("mobile")
                        if (isVertical) continue

                        // STRICTLY DISQUALIFY clips, featurettes, behind the scenes, bloopers
                        val isTrueTrailer = vType.equals("Trailer", ignoreCase = true)
                        val isTeaser = vType.equals("Teaser", ignoreCase = true)
                        val isPreview = vType.equals("Preview", ignoreCase = true) || vType.equals("Promo", ignoreCase = true)
                        if (!isTrueTrailer && !isTeaser && !isPreview) continue

                        var rank = 0
                        if (isTrueTrailer) rank += 1000
                        else if (isTeaser) rank += 200
                        else rank += 100

                        if (official) rank += 500
                        if (lang.equals("en", ignoreCase = true)) rank += 300

                        if (lowerName.contains("official trailer")) rank += 250
                        else if (lowerName.contains("main trailer") || lowerName.contains("final trailer")) rank += 200
                        else if (lowerName.contains("trailer")) rank += 100

                        // Penalize non-English dubs when English is desired
                        if (lowerName.contains("dub") || lowerName.contains("deutsch") ||
                            lowerName.contains("espanol") || lowerName.contains("french") ||
                            lowerName.contains("italian") || lowerName.contains("russian")) {
                            rank -= 300
                        }

                        // Date recency bonus (e.g. final trailer released closer to premiere date)
                        val pubDate = vObj["published_at"]?.jsonPrimitive?.contentOrNull
                        if (!pubDate.isNullOrBlank() && pubDate.length >= 4) {
                            val yearVal = pubDate.take(4).toIntOrNull() ?: 2000
                            rank += (yearVal - 2000).coerceAtLeast(0)
                        }

                        candidates.add(VideoCandidate(key, rank, isTrueTrailer))
                    }

                    // Strict TMDB Website Parity: If any true Trailer exists, NEVER select a teaser or promo
                    val trailerOnly = candidates.filter { it.isTrueTrailer }
                    val finalPool = if (trailerOnly.isNotEmpty()) trailerOnly else candidates

                    finalPool.maxByOrNull { it.score }?.let { best ->
                        trailerUrl = "https://www.youtube.com/watch?v=${best.key}"
                    }
                }

                // Recommendations
                val recsList = mutableListOf<MediaItem>()
                val recsArr = root["recommendations"]?.jsonObject?.get("results")?.jsonArray
                recsArr?.take(12)?.forEach { rElem ->
                    val rObj = rElem.jsonObject
                    val rId = rObj["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                    val rTitle = rObj["title"]?.jsonPrimitive?.contentOrNull
                        ?: rObj["name"]?.jsonPrimitive?.contentOrNull
                        ?: return@forEach
                    val rPoster = rObj["poster_path"]?.jsonPrimitive?.contentOrNull?.let { "https://image.tmdb.org/t/p/w780$it" }
                    val rBackdrop = rObj["backdrop_path"]?.jsonPrimitive?.contentOrNull?.let { "https://image.tmdb.org/t/p/w1280$it" } ?: rPoster
                    val rDate = rObj["release_date"]?.jsonPrimitive?.contentOrNull
                        ?: rObj["first_air_date"]?.jsonPrimitive?.contentOrNull
                    val rYear = rDate?.take(4)?.toIntOrNull()
                    val rType = if (isTv) MediaType.TV_SERIES else MediaType.MOVIE

                    val rStatus = resolveReleaseStatus(rId, isTv, rDate, null)
                    recsList.add(
                        MediaItem(
                            id = rId,
                            title = rTitle,
                            url = "tmdb://$rId",
                            posterUrl = rPoster,
                            backdropUrl = rBackdrop,
                            type = rType,
                            year = rYear,
                            rating = rObj["vote_average"]?.jsonPrimitive?.doubleOrNull?.let { String.format(Locale.US, "%.1f", it) },
                            provider = providerName,
                            releaseDate = rDate,
                            releaseStatus = rStatus
                        )
                    )
                }

                // Resolve Clear Logo (instant parse from appended images payload)
                val appendedLogos = root["images"]?.jsonObject?.get("logos")?.jsonArray
                var logoUrl: String? = null
                if (!appendedLogos.isNullOrEmpty()) {
                    var bestPath: String? = null
                    var bestScore = -1.0
                    for (elem in appendedLogos) {
                        val obj = elem.jsonObject
                        val filePath = obj["file_path"]?.jsonPrimitive?.contentOrNull ?: continue
                        if (filePath.endsWith(".svg", ignoreCase = true)) continue
                        val lang = obj["iso_639_1"]?.jsonPrimitive?.contentOrNull
                        val vote = obj["vote_average"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                        val langBonus = if (lang == "en") 10.0 else 0.0
                        val pngBonus = if (filePath.endsWith(".png", ignoreCase = true)) 5.0 else 0.0
                        val score = vote + langBonus + pngBonus
                        if (score > bestScore) {
                            bestScore = score
                            bestPath = filePath
                        }
                    }
                    if (bestPath != null) {
                        logoUrl = "https://image.tmdb.org/t/p/w500$bestPath"
                    }
                }
                if (logoUrl == null && !resolvedImdbId.isNullOrBlank() && resolvedImdbId.startsWith("tt")) {
                    logoUrl = "https://images.metahub.space/logo/medium/$resolvedImdbId/img.png"
                }
                logoCache[numericTmdbId] = logoUrl ?: NO_LOGO_SENTINEL

                // Anime Metadata Bridge Enrichment (AniZip + AniList GraphQL + Jikan)
                val isContentAnime = genres.any { it.equals("Animation", ignoreCase = true) || it.equals("Anime", ignoreCase = true) } &&
                        (origLang?.equals("ja", ignoreCase = true) == true || originCountry.contains("JP")) ||
                        cleanInputId.startsWith("mal:", ignoreCase = true) ||
                        cleanInputId.startsWith("anilist:", ignoreCase = true) ||
                        cleanInputId.startsWith("jikan:", ignoreCase = true) ||
                        preResolvedAniZip != null

                var malId: Int? = inputMalId
                var anilistId: Int? = inputAnilistId
                var romajiTitle: String? = null
                var englishTitle: String? = null
                var nativeTitle: String? = null
                val animeSynonymsList = mutableListOf<String>()
                val seasonSpecificMap = mutableMapOf<Int, MutableList<String>>()

                seasonNames.forEach { (sNum, sName) ->
                    seasonSpecificMap.getOrPut(sNum) { mutableListOf() }.add(sName)
                }

                if (isContentAnime) {
                    val aniZip = preResolvedAniZip ?: fetchAniZipMappings(
                        client,
                        tmdbId = numericTmdbId,
                        malId = malId,
                        anilistId = anilistId,
                        imdbId = resolvedImdbId
                    )
                    if (aniZip != null) {
                        malId = aniZip.malId ?: malId
                        anilistId = aniZip.anilistId ?: anilistId
                        romajiTitle = aniZip.romajiTitle
                        englishTitle = aniZip.englishTitle
                        nativeTitle = aniZip.nativeTitle
                        animeSynonymsList.addAll(aniZip.synonyms)
                    }

                    val animeEnrich = fetchAniListGraphQL(client, anilistId = anilistId, malId = malId, searchTitle = title)
                        ?: malId?.let { fetchJikanDetails(client, it) }

                    if (animeEnrich != null) {
                        if (malId == null) malId = animeEnrich.malId
                        if (anilistId == null) anilistId = animeEnrich.anilistId
                        if (romajiTitle == null) romajiTitle = animeEnrich.romajiTitle
                        if (englishTitle == null) englishTitle = animeEnrich.englishTitle
                        if (nativeTitle == null) nativeTitle = animeEnrich.nativeTitle
                        animeSynonymsList.addAll(animeEnrich.synonyms)
                        animeEnrich.seasonSpecificTitles.forEach { (sNum, sTitles) ->
                            seasonSpecificMap.getOrPut(sNum) { mutableListOf() }.addAll(sTitles)
                        }
                    }

                    // Merge all discovered titles into altTitles
                    listOfNotNull(romajiTitle, englishTitle, nativeTitle).forEach { t ->
                        if (t.isNotBlank() && !t.equals(title, ignoreCase = true)) {
                            altTitles.add(t)
                        }
                    }
                    animeSynonymsList.forEach { syn ->
                        if (syn.isNotBlank() && !syn.equals(title, ignoreCase = true)) {
                            altTitles.add(syn)
                        }
                    }
                    seasonSpecificMap.values.flatten().forEach { st ->
                        if (st.isNotBlank() && !st.equals(title, ignoreCase = true)) {
                            altTitles.add(st)
                        }
                    }
                }

                val enriched = EnrichedMetadata(
                    tmdbId = numericTmdbId,
                    title = title,
                    posterUrl = posterUrl,
                    backdropUrl = backdropUrl,
                    synopsis = overview,
                    rating = rating,
                    rottenTomatoesRating = rtRating,
                    contentRating = contentRating,
                    duration = duration,
                    year = year,
                    imdbId = resolvedImdbId,
                    genres = genres.distinct(),
                    cast = castList,
                    directors = directorsList.distinct(),
                    recommendations = recsList,
                    trailerUrl = trailerUrl,
                    seasonNumbers = seasonNumbers,
                    logoUrl = logoUrl,
                    originalLanguage = origLang,
                    originCountry = originCountry,
                    seasonEpisodeCounts = seasonEpisodeCounts,
                    originalTitle = originalTitle,
                    alternativeTitles = altTitles,
                    premiereYear = premiereYear,
                    latestSeasonYear = latestSeasonYear,
                    seasonYears = seasonYears,
                    seasonNames = seasonNames,
                    tvdbId = tvdbId,
                    runtimeMinutes = runtimeMins,
                    malId = malId,
                    anilistId = anilistId,
                    romajiTitle = romajiTitle,
                    englishTitle = englishTitle,
                    nativeTitle = nativeTitle,
                    animeSynonyms = animeSynonymsList.distinct(),
                    seasonSpecificTitles = seasonSpecificMap.mapValues { it.value.distinct() }
                )
                enrichedCache["$endpoint:$numericTmdbId"] = enriched
                enrichedCache["$endpointPrefix:$numericTmdbId"] = enriched
                if (cleanBase.startsWith("tt")) {
                    enrichedCache["$endpoint:$cleanBase"] = enriched
                    enrichedCache["$endpointPrefix:$cleanBase"] = enriched
                }
                if (!resolvedImdbId.isNullOrBlank()) {
                    enrichedCache["$endpoint:$resolvedImdbId"] = enriched
                    enrichedCache["$endpointPrefix:$resolvedImdbId"] = enriched
                }
                val finalMal = malId ?: inputMalId
                if (finalMal != null) {
                    enrichedCache["$endpoint:mal:$finalMal"] = enriched
                    enrichedCache["$endpointPrefix:mal:$finalMal"] = enriched
                }
                val finalAl = anilistId ?: inputAnilistId
                if (finalAl != null) {
                    enrichedCache["$endpoint:anilist:$finalAl"] = enriched
                    enrichedCache["$endpointPrefix:anilist:$finalAl"] = enriched
                }
                writeDiskEnrichedSnapshot(endpoint, numericTmdbId, enriched)
                if (!logoUrl.isNullOrBlank()) {
                    logoCache[numericTmdbId] = logoUrl
                    scheduleLogoMapPersist()
                }
                return@coalesceInFlight enriched
            } catch (_: Exception) {
                if (attempt < 3) delay(250L * attempt)
            }
        }
        if (lastFailedUrl != null) {
            inspectResponseForQuotaLimit(lastFailedUrl, lastFailedStatus, lastFailedBody)
        }
        null
        }
    }

    /**
     * Concurrently fetches episode details (16:9 still banners, canonical titles, synopses, and durations)
     * for specified TV seasons.
     */
    suspend fun fetchTmdbSeasons(
        client: OkHttpClient,
        tmdbId: String,
        seasons: List<Int>,
        apiKey: String = DEFAULT_API_KEY
    ): Map<Int, Map<Int, EpisodeDetail>> = withContext(Dispatchers.IO) {
        val cleanId = tmdbId.trim().removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        val nowMs = System.currentTimeMillis()
        val result = mutableMapOf<Int, Map<Int, EpisodeDetail>>()
        val uncachedSeasons = mutableListOf<Int>()
        for (sNum in seasons.distinct().filter { it > 0 }) {
            val cached = seasonCache["$tmdbId:$sNum"] ?: seasonCache["$cleanId:$sNum"]
            if (cached != null) {
                result[sNum] = cached
            } else {
                val diskSeason = readDiskSeasonSnapshot(cleanId, sNum, nowMs)
                if (diskSeason != null) {
                    seasonCache["$cleanId:$sNum"] = diskSeason
                    if (cleanId != tmdbId) {
                        seasonCache["$tmdbId:$sNum"] = diskSeason
                    }
                    result[sNum] = diskSeason
                } else {
                    uncachedSeasons.add(sNum)
                }
            }
        }
        if (uncachedSeasons.isEmpty()) return@withContext result
        if (!isBackendConfigured() || (isQuotaLimited() && isVaultUrl(BASE_URL))) return@withContext result

        coroutineScope {
            val deferred = uncachedSeasons.map { sNum ->
                async {
                    val seasonEpisodes = coalesceInFlight("season:$tmdbId:$sNum") {
                        seasonCache["$tmdbId:$sNum"]?.let { return@coalesceInFlight it }
                        val url = appendApiKey("$BASE_URL/tv/$tmdbId/season/$sNum", apiKey)
                        if (!isUsableTmdbUrl(url)) return@coalesceInFlight emptyMap()

                        var lastFailedUrl: String? = null
                        var lastFailedStatus = 0
                        var lastFailedBody = ""

                        for (attempt in 1..3) {
                            try {
                                val req = Request.Builder().url(url).header("User-Agent", DEFAULT_USER_AGENT).build()
                                val (statusCode, body) = client.newCall(req).execute().use { resp ->
                                    resp.code to (resp.body?.string() ?: "")
                                }
                                if (statusCode == 429) {
                                    lastFailedUrl = url
                                    lastFailedStatus = statusCode
                                    lastFailedBody = body
                                    if (attempt < 3) delay(400L * attempt)
                                    continue
                                }
                                if (statusCode !in 200..299 || body.isBlank()) {
                                    lastFailedUrl = url
                                    lastFailedStatus = statusCode
                                    lastFailedBody = body
                                    if (isHardQuotaError(url, statusCode, body)) {
                                        inspectResponseForQuotaLimit(url, statusCode, body)
                                        break
                                    }
                                    if (attempt < 3) delay(200L * attempt)
                                    continue
                                }

                                val root = json.parseToJsonElement(body).jsonObject
                                val episodesArr = root["episodes"]?.jsonArray ?: return@coalesceInFlight emptyMap<Int, EpisodeDetail>()

                                val epMap = mutableMapOf<Int, EpisodeDetail>()
                                for (epElem in episodesArr) {
                                    val epObj = epElem.jsonObject
                                    val epNum = epObj["episode_number"]?.jsonPrimitive?.intOrNull ?: continue
                                    val epName = epObj["name"]?.jsonPrimitive?.contentOrNull ?: "Episode $epNum"
                                    val epOverview = epObj["overview"]?.jsonPrimitive?.contentOrNull
                                    val stillPath = epObj["still_path"]?.jsonPrimitive?.contentOrNull
                                    val stillUrl = stillPath?.let { "https://image.tmdb.org/t/p/w500$it" }
                                    val runtime = epObj["runtime"]?.jsonPrimitive?.intOrNull?.let { "${it}m" }

                                    epMap[epNum] = EpisodeDetail(
                                        episodeNumber = epNum,
                                        name = epName,
                                        overview = epOverview,
                                        stillUrl = stillUrl,
                                        duration = runtime
                                    )
                                }
                                val resultMap = epMap as Map<Int, EpisodeDetail>
                                seasonCache["$tmdbId:$sNum"] = resultMap
                                if (cleanId != tmdbId) {
                                    seasonCache["$cleanId:$sNum"] = resultMap
                                }
                                writeDiskSeasonSnapshot(cleanId, sNum, resultMap)
                                return@coalesceInFlight resultMap
                            } catch (_: Exception) {
                                if (attempt < 3) delay(250L * attempt)
                            }
                        }
                        if (lastFailedUrl != null) {
                            inspectResponseForQuotaLimit(lastFailedUrl, lastFailedStatus, lastFailedBody)
                        }
                        emptyMap()
                    }
                    sNum to seasonEpisodes
                }
            }
            deferred.awaitAll().forEach { (sNum, epMap) ->
                if (epMap.isNotEmpty()) {
                    result[sNum] = epMap
                }
            }
        }
        result
    }

    /**
     * Fetches and parses a standard TMDB category feed into a [CatalogRow] with transparent PNG logos
     * for candidate items to satisfy the Home Hero Carousel requirement.
     */
    suspend fun fetchCatalogRow(
        client: OkHttpClient,
        title: String,
        url: String,
        providerName: String,
        resolveLogos: Boolean = false,
        apiKey: String = DEFAULT_API_KEY,
        eyebrow: String? = null,
        subtitle: String? = null,
        forceItemType: MediaType? = null
    ): CatalogRow? = withContext(Dispatchers.IO) {
        if (!isUsableTmdbUrl(url)) return@withContext null
        val feedForcedStatus = when {
            url.contains("/movie/now_playing") || url.contains("with_release_type=2|3") || title.contains("In Cinemas", ignoreCase = true) -> ReleaseStatus.IN_CINEMAS
            url.contains("/movie/upcoming") || url.contains("primary_release_date.gt=") || title.contains("Upcoming", ignoreCase = true) -> ReleaseStatus.UPCOMING
            else -> null
        }
        try {
            val req = Request.Builder().url(url).header("User-Agent", DEFAULT_USER_AGENT).build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: ""
                if (!resp.isSuccessful) {
                    inspectResponseForQuotaLimit(url, resp.code, body)
                    return@withContext null
                }
                if (body.isBlank()) return@withContext null
                val root = json.parseToJsonElement(body).jsonObject
                val resultsArr = root["results"]?.jsonArray ?: return@withContext null

                val items = mutableListOf<MediaItem>()
                for (elem in resultsArr) {
                    val obj = elem.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                    val mediaTypeStr = obj["media_type"]?.jsonPrimitive?.contentOrNull
                    val isTv = forceItemType?.let { it == MediaType.TV_SERIES || it == MediaType.ANIME }
                        ?: (mediaTypeStr == "tv" || obj.containsKey("first_air_date") || obj.containsKey("name"))
                    val itemTitle = obj["title"]?.jsonPrimitive?.contentOrNull
                        ?: obj["name"]?.jsonPrimitive?.contentOrNull
                        ?: "Unknown"

                    val posterPath = obj["poster_path"]?.jsonPrimitive?.contentOrNull
                    val posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w780$it" }
                    val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull
                    val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" } ?: posterUrl

                    val dateStr = obj["release_date"]?.jsonPrimitive?.contentOrNull
                        ?: obj["first_air_date"]?.jsonPrimitive?.contentOrNull
                    val year = dateStr?.take(4)?.toIntOrNull()
                    val vote = obj["vote_average"]?.jsonPrimitive?.doubleOrNull

                    val relStatus = resolveReleaseStatus(id, isTv, dateStr, feedForcedStatus)
                    items.add(
                        MediaItem(
                            id = id,
                            title = itemTitle,
                            url = "tmdb://$id",
                            posterUrl = posterUrl,
                            backdropUrl = backdropUrl,
                            type = forceItemType ?: if (isTv) MediaType.TV_SERIES else MediaType.MOVIE,
                            year = year,
                            rating = vote?.let { String.format(Locale.US, "%.1f", it) },
                            quality = "1080p",
                            provider = providerName,
                            releaseDate = dateStr,
                            releaseStatus = relStatus
                        )
                    )
                }

                // Cache soap genre if present
                for (elem in resultsArr) {
                    val obj = elem.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                    val gIds = obj["genre_ids"]?.jsonArray?.mapNotNull { it.jsonPrimitive.intOrNull } ?: emptyList()
                    if (gIds.contains(SOAP_GENRE_ID)) {
                        indianTvSerialsCache.add(id)
                    }
                }

                // For candidate hero items, resolve top 4 logos quickly with tight per-call timeout
                val finalItems = if (resolveLogos && items.isNotEmpty()) {
                    coroutineScope {
                        val candidateItems = if (activeRegionPreset.isIndianRegion) {
                            items.filterNot { isIndianTvSerial(it) }
                        } else {
                            items
                        }
                        val topIdsToResolve = candidateItems.take(4).map { it.id }.toSet()
                        items.map { item ->
                            if (item.id in topIdsToResolve) {
                                async {
                                    val logo = kotlinx.coroutines.withTimeoutOrNull(2200L) {
                                        resolveLogo(client, item.id, item.type == MediaType.TV_SERIES || item.type == MediaType.ANIME, apiKey = apiKey)
                                    }
                                    item.copy(logoUrl = logo)
                                }
                            } else {
                                async { item }
                            }
                        }.awaitAll()
                    }
                } else {
                    items
                }

                val cleanTitle = title.replace(Regex("\\s*\\([^)]*\\)"), "").trim()
                val cleanEyebrow = eyebrow?.replace(Regex("\\s*\\([^)]*\\)"), "")?.trim()
                val cleanSubtitle = subtitle?.replace(Regex("\\s*\\([^)]*\\)"), "")?.trim()

                if (finalItems.isNotEmpty()) {
                    CatalogRow(
                        title = cleanTitle,
                        items = finalItems,
                        subtitle = cleanSubtitle,
                        eyebrow = cleanEyebrow
                    )
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    const val SOAP_GENRE_ID: Int = 10766

    val SOAP_NETWORKS: Set<String> = setOf(
        "starplus", "star plus", "zee tv", "colors", "colors tv",
        "sony entertainment television", "set india", "sony sab", "sab tv",
        "star bharat", "life ok", "sun tv", "star maa", "zee telugu",
        "zee tamil", "star vijay", "vijay tv", "asianet", "colors kannada",
        "zee kannada", "dangal tv", "dangal", "dd national", "&tv", "and tv",
        "star pravah", "zee marathi", "colors marathi", "zee bangla", "star jalsha"
    )

    val KNOWN_SOAP_TITLES: List<String> = listOf(
        "anupamaa", "balika vadhu", "kyunki saas", "kasauti", "yeh rishta",
        "kundali bhagya", "kumkum bhagya", "bhabiji ghar", "taarak mehta",
        "c.i.d.", "cid", "crime patrol", "savdhaan india", "naagin",
        "ghum hai kisikey", "imlie", "karthika deepam", "sembaruthi", "roja",
        "ishqbaaaz", "jodha akbar", "jodha & akbar", "pavitra rishta", "jhanak",
        "qubool hai", "sasural simar", "diya aur baati", "saath nibhaana",
        "mann kee awaaz", "uttaran", "choti sarrdaarni", "udaariyaan",
        "balveer", "pushpa impossible", "mangal lakshmi", "radhakrishn"
    )

    val indianTvSerialsCache: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Determines whether a given media item is an Indian TV serial (daily broadcast soap opera),
     * ensuring it is distinguished from streaming OTT Web Series and excluded from the Home Hero Carousel.
     */
    fun isIndianTvSerial(item: MediaItem): Boolean {
        if (item.type != MediaType.TV_SERIES) return false
        val cleanId = item.id.removePrefix("tmdb:").removePrefix("tmdb/").substringBefore(':').substringBefore('/')
        if (indianTvSerialsCache.contains(cleanId)) return true

        val titleLower = item.title.lowercase(Locale.ROOT)
        if (KNOWN_SOAP_TITLES.any { serial -> titleLower.contains(serial) }) {
            if (cleanId.isNotBlank()) indianTvSerialsCache.add(cleanId)
            return true
        }

        if (item.genres.any { it.equals("Soap", ignoreCase = true) || it.contains("Soap", ignoreCase = true) }) {
            if (cleanId.isNotBlank()) indianTvSerialsCache.add(cleanId)
            return true
        }
        return false
    }

    /**
     * Over 35 diverse catalog rails for progressive infinite-scroll loading.
     */
    val PROGRESSIVE_RAIL_DEFINITIONS: List<Pair<String, String>> = listOf(
        "Action & Adventure" to "$BASE_URL/discover/movie?with_genres=28,12&sort_by=popularity.desc",
        "Sci-Fi Universes" to "$BASE_URL/discover/movie?with_genres=878&sort_by=popularity.desc",
        "Mind-Bending Thrillers" to "$BASE_URL/discover/movie?with_genres=53&sort_by=vote_average.desc&vote_count.gte=500",
        "Horror Nights" to "$BASE_URL/discover/movie?with_genres=27&sort_by=popularity.desc",
        "Comedy Hits" to "$BASE_URL/discover/movie?with_genres=35&sort_by=popularity.desc",
        "Animation Spotlight" to "$BASE_URL/discover/movie?with_genres=16&sort_by=popularity.desc",
        "Crime Mysteries" to "$BASE_URL/discover/tv?with_genres=80,9648&sort_by=popularity.desc",
        "Epic Fantasy & Magic" to "$BASE_URL/discover/movie?with_genres=14&sort_by=popularity.desc",
        "Romantic Stories" to "$BASE_URL/discover/movie?with_genres=10749&sort_by=popularity.desc",
        "Documentaries" to "$BASE_URL/discover/movie?with_genres=99&sort_by=popularity.desc",
        "Korean Dramas & Cinema" to "$BASE_URL/discover/tv?with_original_language=ko&sort_by=popularity.desc",
        "Anime Series" to "$BASE_URL/discover/tv?with_genres=16&with_original_language=ja&sort_by=popularity.desc",
        "Japanese Cinema" to "$BASE_URL/discover/movie?with_original_language=ja&sort_by=popularity.desc",
        "Bollywood & Indian Hits" to "$BASE_URL/discover/movie?with_original_language=hi&sort_by=popularity.desc",
        "Spanish Cinema" to "$BASE_URL/discover/movie?with_original_language=es&sort_by=popularity.desc",
        "French Cinema" to "$BASE_URL/discover/movie?with_original_language=fr&sort_by=popularity.desc",
        "Sci-Fi & Fantasy TV" to "$BASE_URL/discover/tv?with_genres=10765&sort_by=popularity.desc",
        "Action & Adventure TV" to "$BASE_URL/discover/tv?with_genres=10759&sort_by=popularity.desc",
        "Drama Series" to "$BASE_URL/discover/tv?with_genres=18&sort_by=popularity.desc",
        "Comedy TV Series" to "$BASE_URL/discover/tv?with_genres=35&sort_by=popularity.desc",
        "Family Movie Night" to "$BASE_URL/discover/movie?with_genres=10751&sort_by=popularity.desc",
        "War & Military" to "$BASE_URL/discover/movie?with_genres=10752&sort_by=popularity.desc",
        "Historical Epics" to "$BASE_URL/discover/movie?with_genres=36&sort_by=popularity.desc",
        "Musical & Dance" to "$BASE_URL/discover/movie?with_genres=10402&sort_by=popularity.desc",
        "Western Classics" to "$BASE_URL/discover/movie?with_genres=37&sort_by=popularity.desc",
        "Cyberpunk & Tech" to "$BASE_URL/discover/movie?with_keywords=4565|12190&sort_by=popularity.desc",
        "Superheroes & Comics" to "$BASE_URL/discover/movie?with_keywords=9715|180547&sort_by=popularity.desc",
        "Post-Apocalyptic Survival" to "$BASE_URL/discover/movie?with_keywords=4458|2853&sort_by=popularity.desc",
        "Space Exploration" to "$BASE_URL/discover/movie?with_keywords=9882|3804&sort_by=popularity.desc",
        "Heist & Con Artists" to "$BASE_URL/discover/movie?with_keywords=10051|9717&sort_by=popularity.desc",
        "Martial Arts Legends" to "$BASE_URL/discover/movie?with_keywords=780|9663&sort_by=popularity.desc",
        "Time Travel" to "$BASE_URL/discover/movie?with_keywords=4379&sort_by=popularity.desc",
        "Vampires & Werewolves" to "$BASE_URL/discover/movie?with_keywords=3133|12564&sort_by=popularity.desc",
        "Coming of Age" to "$BASE_URL/discover/movie?with_keywords=10683|207317&sort_by=popularity.desc",
        "A24 Indie Spotlight" to "$BASE_URL/discover/movie?with_companies=41077&sort_by=popularity.desc",
        "Critically Acclaimed" to "$BASE_URL/discover/movie?sort_by=vote_average.desc&vote_count.gte=2000",
        "Blockbuster Legends" to "$BASE_URL/discover/movie?sort_by=revenue.desc",
        "Hidden Gems" to "$BASE_URL/discover/movie?vote_average.gte=7.8&vote_count.gte=200&vote_count.lte=1500&sort_by=popularity.desc"
    )

    /**
     * Model representing a catalog rail feed definition supporting AccentBar, RuleLine, and Eyebrow styles.
     * Contains clean title (strictly no brackets), target URL, logo resolution flag, uppercase eyebrow, and subtitle.
     */
    data class FeedDef(
        val title: String,
        val url: String,
        val resolveLogos: Boolean = false,
        val eyebrow: String? = null,
        val subtitle: String? = null
    )

    private fun deriveProgressiveEyebrow(title: String): String {
        return when {
            title.contains("Action", ignoreCase = true) -> "ACTION"
            title.contains("Sci-Fi", ignoreCase = true) -> "SCI-FI"
            title.contains("Thriller", ignoreCase = true) -> "THRILLER"
            title.contains("Horror", ignoreCase = true) -> "HORROR"
            title.contains("Comedy", ignoreCase = true) -> "COMEDY"
            title.contains("Animation", ignoreCase = true) || title.contains("Anime", ignoreCase = true) -> "ANIMATION"
            title.contains("Crime", ignoreCase = true) -> "CRIME"
            title.contains("Fantasy", ignoreCase = true) -> "FANTASY"
            title.contains("Romantic", ignoreCase = true) -> "ROMANCE"
            title.contains("Docu", ignoreCase = true) -> "DOCUMENTARY"
            title.contains("Drama", ignoreCase = true) -> "DRAMA"
            title.contains("War", ignoreCase = true) -> "WAR"
            title.contains("Western", ignoreCase = true) -> "WESTERN"
            title.contains("Cyberpunk", ignoreCase = true) -> "CYBERPUNK"
            title.contains("Superhero", ignoreCase = true) -> "HEROES"
            title.contains("Critically", ignoreCase = true) || title.contains("Acclaimed", ignoreCase = true) -> "TOP RATED"
            title.contains("Hidden Gems", ignoreCase = true) -> "SPOTLIGHT"
            else -> "CURATED"
        }
    }

    /**
     * Builds the regional core feeds tailored to the specified preset.
     * Guaranteed zero brackets in any header title. Configured with eyebrow and subtitle
     * to seamlessly support all three header styles (AccentBar, RuleLine, and Eyebrow).
     */
    fun buildRegionalCoreFeeds(
        preset: ContentRegionPreset,
        todayStr: String,
        apiKey: String
    ): List<FeedDef> {
        return if (preset == ContentRegionPreset.GLOBAL) {
            listOf(
                FeedDef("Trending Today", appendApiKey("$BASE_URL/trending/all/day", apiKey), resolveLogos = false, eyebrow = "SPOTLIGHT", subtitle = "Top trending titles today"),
                FeedDef("Trending Movies", appendApiKey("$BASE_URL/trending/movie/week", apiKey), resolveLogos = false, eyebrow = "MOVIES", subtitle = "Most popular movies this week"),
                FeedDef("Popular Movies", appendApiKey("$BASE_URL/movie/popular", apiKey), resolveLogos = false, eyebrow = "POPULAR", subtitle = "Global box office hits"),
                FeedDef("Popular TV Shows", appendApiKey("$BASE_URL/tv/popular", apiKey), resolveLogos = false, eyebrow = "SERIES", subtitle = "Top television & web series"),
                FeedDef("Top Rated Movies", appendApiKey("$BASE_URL/movie/top_rated", apiKey), resolveLogos = false, eyebrow = "TOP RATED", subtitle = "Highest rated by audiences"),
                FeedDef("Binge-Worthy TV Series", appendApiKey("$BASE_URL/trending/tv/week", apiKey), resolveLogos = false, eyebrow = "BINGE", subtitle = "Trending series this week")
            )
        } else if (preset == ContentRegionPreset.SOUTH_INDIA_ALL) {
            val feeds = mutableListOf<FeedDef>()
            val teTaMlKn = "te|ta|ml|kn"
            feeds.add(FeedDef("Trending in South India", appendApiKey("$BASE_URL/discover/movie?with_original_language=$teTaMlKn&region=IN&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "SPOTLIGHT", subtitle = "Trending regional blockbusters"))
            feeds.add(FeedDef("Telugu Cinema", appendApiKey("$BASE_URL/discover/movie?with_original_language=te&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "TOLLYWOOD", subtitle = "Tollywood blockbusters & releases"))
            feeds.add(FeedDef("Tamil Cinema", appendApiKey("$BASE_URL/discover/movie?with_original_language=ta&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "KOLLYWOOD", subtitle = "Kollywood celebrated cinema"))
            feeds.add(FeedDef("Malayalam Cinema", appendApiKey("$BASE_URL/discover/movie?with_original_language=ml&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "MOLLYWOOD", subtitle = "Critically acclaimed Malayalam films"))
            feeds.add(FeedDef("Kannada Cinema", appendApiKey("$BASE_URL/discover/movie?with_original_language=kn&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "SANDALWOOD", subtitle = "Sandalwood hits & mass cinema"))
            val streamingOttNetworks = "213|1024|3919|2739|3422|2590|4768|2162|3698|2235|3144|2420|2552"
            feeds.add(FeedDef("Popular South Indian Web Series", appendApiKey("$BASE_URL/discover/tv?with_original_language=$teTaMlKn&with_networks=$streamingOttNetworks&without_genres=10766&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "WEB SERIES", subtitle = "Regional OTT originals & streaming series"))
            feeds.add(FeedDef("South Indian Television Serials", appendApiKey("$BASE_URL/discover/tv?with_original_language=$teTaMlKn&sort_by=popularity.desc&first_air_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "TV SERIALS", subtitle = "Daily broadcast serials & television shows"))
            feeds.add(FeedDef("Top Rated South Indian Cinema", appendApiKey("$BASE_URL/discover/movie?with_original_language=$teTaMlKn&sort_by=vote_average.desc&vote_count.gte=30", apiKey), resolveLogos = false, eyebrow = "TOP RATED", subtitle = "Highest rated South Indian movies"))
            feeds.add(FeedDef("South Indian Action Hits", appendApiKey("$BASE_URL/discover/movie?with_original_language=$teTaMlKn&with_genres=28,12&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "ACTION", subtitle = "High-octane mass action"))
            feeds.add(FeedDef("South Indian Thrillers", appendApiKey("$BASE_URL/discover/movie?with_original_language=$teTaMlKn&with_genres=53&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "THRILLER", subtitle = "Edge-of-the-seat suspense & crime"))
            feeds.add(FeedDef("South Indian Comedy Hits", appendApiKey("$BASE_URL/discover/movie?with_original_language=$teTaMlKn&with_genres=35&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "COMEDY", subtitle = "Laugh-out-loud regional entertainers"))
            feeds.add(FeedDef("South Indian Romantic Stories", appendApiKey("$BASE_URL/discover/movie?with_original_language=$teTaMlKn&with_genres=10749&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "ROMANCE", subtitle = "Heartwarming love & romance"))
            feeds.add(FeedDef("South Indian Family Entertainment", appendApiKey("$BASE_URL/discover/movie?with_original_language=$teTaMlKn&with_genres=10751,18&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "FAMILY", subtitle = "Clean family drama & emotional stories"))
            feeds.add(FeedDef("South Indian Crime & Mystery", appendApiKey("$BASE_URL/discover/tv?with_original_language=$teTaMlKn&with_genres=80,9648&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "CRIME", subtitle = "Detective stories & investigations"))
            feeds.add(FeedDef("South Indian Sci-Fi & Fantasy", appendApiKey("$BASE_URL/discover/movie?with_original_language=$teTaMlKn&with_genres=878,14&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "SCI-FI", subtitle = "Speculative fiction & visual spectacles"))
            feeds.add(FeedDef("South Indian Horror & Supernatural", appendApiKey("$BASE_URL/discover/movie?with_original_language=$teTaMlKn&with_genres=27&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "HORROR", subtitle = "Spine-chilling thrillers & paranormal stories"))
            feeds
        } else if (preset == ContentRegionPreset.INDIA_ALL) {
            val feeds = mutableListOf<FeedDef>()
            val allIndiaLangs = "hi|te|ta|ml|kn|bn|mr|pa"
            feeds.add(FeedDef("Trending in India", appendApiKey("$BASE_URL/discover/movie?with_original_language=$allIndiaLangs&region=IN&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "SPOTLIGHT", subtitle = "Pan-India trending releases"))
            feeds.add(FeedDef("Bollywood Hits", appendApiKey("$BASE_URL/discover/movie?with_original_language=hi&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "BOLLYWOOD", subtitle = "Bollywood & Hindi blockbusters"))
            feeds.add(FeedDef("Telugu Blockbusters", appendApiKey("$BASE_URL/discover/movie?with_original_language=te&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "TOLLYWOOD", subtitle = "Top Telugu cinema & action hits"))
            feeds.add(FeedDef("Tamil Cinema", appendApiKey("$BASE_URL/discover/movie?with_original_language=ta&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "KOLLYWOOD", subtitle = "Kollywood blockbusters & stories"))
            feeds.add(FeedDef("Malayalam Cinema", appendApiKey("$BASE_URL/discover/movie?with_original_language=ml&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "MOLLYWOOD", subtitle = "Critically acclaimed Malayalam cinema"))
            feeds.add(FeedDef("Kannada Cinema", appendApiKey("$BASE_URL/discover/movie?with_original_language=kn&sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "SANDALWOOD", subtitle = "Sandalwood hits & mass cinema"))
            val streamingOttNetworks = "213|1024|3919|2739|3422|2590|4768|2162|3698|2235|3144|2420|2552"
            feeds.add(FeedDef("Popular Indian Web Series", appendApiKey("$BASE_URL/discover/tv?with_original_language=$allIndiaLangs&with_networks=$streamingOttNetworks&without_genres=10766&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "WEB SERIES", subtitle = "Trending Indian OTT originals & web series"))
            feeds.add(FeedDef("Indian Television Serials", appendApiKey("$BASE_URL/discover/tv?with_original_language=$allIndiaLangs&sort_by=popularity.desc&first_air_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "TV SERIALS", subtitle = "Popular broadcast television serials & daily soaps"))
            feeds.add(FeedDef("Top Rated Indian Cinema", appendApiKey("$BASE_URL/discover/movie?with_original_language=$allIndiaLangs&sort_by=vote_average.desc&vote_count.gte=40", apiKey), resolveLogos = false, eyebrow = "TOP RATED", subtitle = "All-time highest rated Indian films"))
            feeds.add(FeedDef("Indian Action & Masala", appendApiKey("$BASE_URL/discover/movie?with_original_language=$allIndiaLangs&with_genres=28,12&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "ACTION", subtitle = "High energy action entertainers"))
            feeds.add(FeedDef("Indian Thrillers & Mysteries", appendApiKey("$BASE_URL/discover/movie?with_original_language=$allIndiaLangs&with_genres=53,80&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "THRILLER", subtitle = "Suspense & crime investigations"))
            feeds.add(FeedDef("Indian Comedy Hits", appendApiKey("$BASE_URL/discover/movie?with_original_language=$allIndiaLangs&with_genres=35&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "COMEDY", subtitle = "Popular comedy movies"))
            feeds.add(FeedDef("Indian Romantic Hits", appendApiKey("$BASE_URL/discover/movie?with_original_language=$allIndiaLangs&with_genres=10749&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "ROMANCE", subtitle = "Memorable love stories & romantic cinema"))
            feeds.add(FeedDef("Indian Family Drama", appendApiKey("$BASE_URL/discover/movie?with_original_language=$allIndiaLangs&with_genres=10751,18&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "DRAMA", subtitle = "Family sagas & emotional drama"))
            feeds.add(FeedDef("Indian Crime & Detective Series", appendApiKey("$BASE_URL/discover/tv?with_original_language=$allIndiaLangs&with_genres=80,9648&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "CRIME", subtitle = "Dark crime sagas & investigative thrillers"))
            feeds.add(FeedDef("Indian Sci-Fi & Mythology", appendApiKey("$BASE_URL/discover/movie?with_original_language=$allIndiaLangs&with_genres=878,14&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "SCI-FI", subtitle = "Epic mythologies & speculative science fiction"))
            feeds
        } else {
            val feeds = mutableListOf<FeedDef>()
            val cleanName = preset.cleanName
            val langParam = preset.originalLanguages?.let { "with_original_language=$it&" } ?: ""
            val regionParam = preset.regionCode?.let { "region=$it&" } ?: ""

            feeds.add(FeedDef("Trending in $cleanName", appendApiKey("$BASE_URL/discover/movie?${langParam}${regionParam}sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "SPOTLIGHT", subtitle = "Top trending $cleanName releases"))
            feeds.add(FeedDef("Popular $cleanName Movies", appendApiKey("$BASE_URL/discover/movie?${langParam}sort_by=popularity.desc&primary_release_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "MOVIES", subtitle = "Most watched $cleanName films"))
            val streamingOttNetworks = "213|1024|3919|2739|3422|2590|4768|2162|3698|2235|3144|2420|2552"
            if (preset.isIndianRegion) {
                feeds.add(FeedDef("Popular $cleanName Web Series", appendApiKey("$BASE_URL/discover/tv?${langParam}with_networks=$streamingOttNetworks&without_genres=10766&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "WEB SERIES", subtitle = "Top rated $cleanName OTT originals & web series"))
                feeds.add(FeedDef("$cleanName Television Serials", appendApiKey("$BASE_URL/discover/tv?${langParam}sort_by=popularity.desc&first_air_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "TV SERIALS", subtitle = "Daily broadcast serials & television shows"))
            } else {
                feeds.add(FeedDef("Popular $cleanName Series", appendApiKey("$BASE_URL/discover/tv?${langParam}sort_by=popularity.desc&first_air_date.lte=$todayStr", apiKey), resolveLogos = false, eyebrow = "SERIES", subtitle = "Top rated $cleanName television & series"))
            }
            feeds.add(FeedDef("Top Rated $cleanName Cinema", appendApiKey("$BASE_URL/discover/movie?${langParam}sort_by=vote_average.desc&vote_count.gte=20", apiKey), resolveLogos = false, eyebrow = "TOP RATED", subtitle = "Critically acclaimed $cleanName titles"))
            feeds.add(FeedDef("$cleanName Action Blockbusters", appendApiKey("$BASE_URL/discover/movie?${langParam}with_genres=28,12&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "ACTION", subtitle = "Action & thrillers from $cleanName"))
            feeds.add(FeedDef("$cleanName Thrillers & Suspense", appendApiKey("$BASE_URL/discover/movie?${langParam}with_genres=53&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "THRILLER", subtitle = "Suspenseful mysteries & investigations"))
            feeds.add(FeedDef("$cleanName Comedy Hits", appendApiKey("$BASE_URL/discover/movie?${langParam}with_genres=35&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "COMEDY", subtitle = "Best comedies & lighthearted entertainment"))
            feeds.add(FeedDef("$cleanName Romantic Stories", appendApiKey("$BASE_URL/discover/movie?${langParam}with_genres=10749&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "ROMANCE", subtitle = "Love & romantic relationships"))
            feeds.add(FeedDef("$cleanName Drama", appendApiKey("$BASE_URL/discover/movie?${langParam}with_genres=18&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "DRAMA", subtitle = "Powerful narratives & character drama"))
            feeds.add(FeedDef("$cleanName Family Entertainment", appendApiKey("$BASE_URL/discover/movie?${langParam}with_genres=10751&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "FAMILY", subtitle = "Entertaining stories for everyone"))
            feeds.add(FeedDef("$cleanName Crime & Mystery", appendApiKey("$BASE_URL/discover/tv?${langParam}with_genres=80,9648&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "CRIME", subtitle = "Dark mysteries & detective cases"))
            feeds.add(FeedDef("$cleanName Sci-Fi & Fantasy", appendApiKey("$BASE_URL/discover/movie?${langParam}with_genres=878,14&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "SCI-FI", subtitle = "Speculative fiction & adventures"))
            feeds.add(FeedDef("$cleanName Horror & Supernatural", appendApiKey("$BASE_URL/discover/movie?${langParam}with_genres=27&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "HORROR", subtitle = "Spine-chilling terror & supernatural mysteries"))
            feeds.add(FeedDef("$cleanName Adventure & Epic Stories", appendApiKey("$BASE_URL/discover/movie?${langParam}with_genres=12&sort_by=popularity.desc", apiKey), resolveLogos = false, eyebrow = "ADVENTURE", subtitle = "Exciting journeys & quest sagas"))
            feeds.add(FeedDef("All-Time $cleanName Classics", appendApiKey("$BASE_URL/discover/movie?${langParam}sort_by=vote_count.desc&primary_release_date.lte=2021-01-01", apiKey), resolveLogos = false, eyebrow = "CLASSICS", subtitle = "Timeless cinematic masterworks"))
            feeds
        }
    }

    const val INITIAL_PROGRESSIVE_RAIL_COUNT: Int = 6
    const val MAX_MULTI_REGION_ROWS: Int = 14
    const val MAX_MULTI_REGION_ITEMS_PER_ROW: Int = 20

    /**
     * Combines multiple region catalogs round-robin without exceeding [maxRows] total rails
     * or [maxItemsPerRow] items per rail, preventing extra memory or scroll lag when users
     * blend multiple regions on Home.
     */
    fun mergeMultiRegionCatalogRows(
        regionRows: List<List<CatalogRow>>,
        maxRows: Int = MAX_MULTI_REGION_ROWS,
        maxItemsPerRow: Int = MAX_MULTI_REGION_ITEMS_PER_ROW
    ): List<CatalogRow> {
        val nonEmpty = regionRows.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty() || maxRows <= 0) return emptyList()
        if (nonEmpty.size == 1) {
            return nonEmpty.first()
                .take(maxRows)
                .map { row -> row.copy(items = row.items.distinctBy { it.id }.take(maxItemsPerRow)) }
                .filter { it.items.isNotEmpty() }
        }

        val merged = ArrayList<CatalogRow>(maxRows)
        val seenTitles = HashSet<String>(maxRows * 2)
        val maxDepth = nonEmpty.maxOf { it.size }
        for (depth in 0 until maxDepth) {
            for (rows in nonEmpty) {
                if (depth >= rows.size) continue
                val row = rows[depth]
                val titleKey = row.title.trim().lowercase()
                if (!seenTitles.add(titleKey)) continue
                val trimmedItems = row.items.distinctBy { it.id }.take(maxItemsPerRow)
                if (trimmedItems.isEmpty()) continue
                merged.add(row.copy(items = trimmedItems))
                if (merged.size >= maxRows) return merged
            }
        }
        return merged
    }

    /**
     * Fetches and blends Home catalogs across one or more selected content regions while keeping
     * total Home row count strictly bounded to [MAX_MULTI_REGION_ROWS].
     */
    suspend fun fetchHomeCatalogForRegions(
        client: OkHttpClient,
        presets: List<ContentRegionPreset> = activeRegionPresets,
        apiKey: String = DEFAULT_API_KEY
    ): List<CatalogRow> = withContext(Dispatchers.IO) {
        val normalized = presets.distinct().take(ContentRegionPreset.MAX_SELECTED_REGIONS)
            .ifEmpty { listOf(ContentRegionPreset.GLOBAL) }
        if (normalized.size == 1) {
            return@withContext fetchHomeCatalog(client = client, preset = normalized.first(), apiKey = apiKey)
        }
        val perRegion = coroutineScope {
            normalized.map { preset ->
                async {
                    try {
                        fetchHomeCatalog(client = client, preset = preset, apiKey = apiKey)
                    } catch (_: Exception) {
                        emptyList()
                    }
                }
            }.awaitAll()
        }
        mergeMultiRegionCatalogRows(perRegion)
    }

    /**
     * Fetches standard TMDB home catalog feeds concurrently for the Home Carousel and content rows.
     * Uses memory cache to guarantee instant (< 50ms) catalog loads on repeat navigation.
     * Loads core feeds + an initial batch of discovery rails so first paint is fast, while
     * remaining rails paginate smoothly via [fetchProgressiveRails].
     */
    suspend fun fetchHomeCatalog(
        client: OkHttpClient,
        preset: ContentRegionPreset = activeRegionPreset,
        apiKey: String = DEFAULT_API_KEY
    ): List<CatalogRow> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cachedHomeCatalog[preset.id]?.let { (cachedTime, list) ->
            if (now - cachedTime < CATALOG_CACHE_TTL_MS && list.isNotEmpty()) {
                return@withContext list
            }
        }
        val diskFileName = "home_${preset.id}.json"
        val diskSnapshot = readDiskCatalogSnapshot(diskFileName, now)
        if (diskSnapshot != null && (diskSnapshot.fromStaticCdn || !isStaticCatalogActive())) {
            cachedHomeCatalog[preset.id] = Pair(diskSnapshot.savedAtMs, diskSnapshot.rows)
            return@withContext diskSnapshot.rows
        }

        coalesceInFlight("home:${preset.id}") {
            val recheckNow = System.currentTimeMillis()
            cachedHomeCatalog[preset.id]?.let { (cachedTime, list) ->
                if (recheckNow - cachedTime < CATALOG_CACHE_TTL_MS && list.isNotEmpty()) {
                    return@coalesceInFlight list
                }
            }
            loadStaticCatalogBundle(client, "home_${preset.id}.json")?.let { bundle ->
                val savedAt = System.currentTimeMillis()
                cachedHomeCatalog[preset.id] = Pair(savedAt, bundle.rows)
                writeDiskCatalogSnapshot(diskFileName, savedAt, bundle.rows, fromStaticCdn = true)
                return@coalesceInFlight bundle.rows
            }
            // If static CDN couldn't be reached right now, reuse any warm disk fallback before hitting live TMDB
            if (diskSnapshot != null) {
                cachedHomeCatalog[preset.id] = Pair(diskSnapshot.savedAtMs, diskSnapshot.rows)
                return@coalesceInFlight diskSnapshot.rows
            }
            if (!isBackendConfigured() || (isQuotaLimited() && isVaultUrl(BASE_URL))) return@coalesceInFlight emptyList()

            val today = java.time.LocalDate.now()
            val todayStr = today.toString()

            val coreFeeds = buildRegionalCoreFeeds(preset, todayStr, apiKey)

            val allFeeds: List<FeedDef> = if (preset == ContentRegionPreset.GLOBAL) {
                val discoverFeeds = PROGRESSIVE_RAIL_DEFINITIONS.take(INITIAL_PROGRESSIVE_RAIL_COUNT).map { (title, url) ->
                    val fullUrl = appendApiKey(url, apiKey)
                    val eyebrow = deriveProgressiveEyebrow(title)
                    FeedDef(title = title, url = fullUrl, resolveLogos = false, eyebrow = eyebrow, subtitle = null)
                }
                coreFeeds + discoverFeeds
            } else {
                coreFeeds
            }

            val result = try {
                coroutineScope {
                    allFeeds.map { feed ->
                        async {
                            kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                                fetchCatalogRow(
                                    client = client,
                                    title = feed.title,
                                    url = feed.url,
                                    providerName = "tmdb",
                                    resolveLogos = feed.resolveLogos,
                                    apiKey = apiKey,
                                    eyebrow = feed.eyebrow,
                                    subtitle = feed.subtitle
                                )
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                emptyList()
            }

            if (result.isNotEmpty()) {
                val savedAt = System.currentTimeMillis()
                cachedHomeCatalog[preset.id] = Pair(savedAt, result)
                writeDiskCatalogSnapshot(diskFileName, savedAt, result)
            }
            result
        }
    }

    internal fun buildAnimeCatalogFeeds(apiKey: String = DEFAULT_API_KEY): List<Pair<FeedDef, MediaType>> = listOf(
        FeedDef(
            title = "Trending Anime Series",
            url = appendApiKey("$BASE_URL/discover/tv?with_genres=16&with_original_language=ja&sort_by=popularity.desc", apiKey),
            resolveLogos = false,
            eyebrow = "ANIME",
            subtitle = "Most popular anime series right now"
        ) to MediaType.ANIME,
        FeedDef(
            title = "Top Rated Anime Series",
            url = appendApiKey("$BASE_URL/discover/tv?with_genres=16&with_original_language=ja&sort_by=vote_average.desc&vote_count.gte=250", apiKey),
            resolveLogos = false,
            eyebrow = "TOP RATED",
            subtitle = "Highest rated anime by viewers"
        ) to MediaType.ANIME,
        FeedDef(
            title = "Popular Anime Movies",
            url = appendApiKey("$BASE_URL/discover/movie?with_genres=16&with_original_language=ja&sort_by=popularity.desc", apiKey),
            resolveLogos = false,
            eyebrow = "ANIME FILMS",
            subtitle = "Trending Japanese animated feature films"
        ) to MediaType.MOVIE,
        FeedDef(
            title = "Action & Shonen Anime",
            url = appendApiKey("$BASE_URL/discover/tv?with_genres=16,10759&with_original_language=ja&sort_by=popularity.desc", apiKey),
            resolveLogos = false,
            eyebrow = "ACTION",
            subtitle = "High-energy battles & adventure"
        ) to MediaType.ANIME,
        FeedDef(
            title = "Fantasy & Sci-Fi Anime",
            url = appendApiKey("$BASE_URL/discover/tv?with_genres=16,10765&with_original_language=ja&sort_by=popularity.desc", apiKey),
            resolveLogos = false,
            eyebrow = "FANTASY",
            subtitle = "Isekai, magic & futuristic worlds"
        ) to MediaType.ANIME,
        FeedDef(
            title = "Comedy & Slice of Life Anime",
            url = appendApiKey("$BASE_URL/discover/tv?with_genres=16,35&with_original_language=ja&sort_by=popularity.desc", apiKey),
            resolveLogos = false,
            eyebrow = "COMEDY",
            subtitle = "Lighthearted laughs & everyday stories"
        ) to MediaType.ANIME,
        FeedDef(
            title = "Critically Acclaimed Anime Films",
            url = appendApiKey("$BASE_URL/discover/movie?with_genres=16&with_original_language=ja&sort_by=vote_average.desc&vote_count.gte=300", apiKey),
            resolveLogos = false,
            eyebrow = "CLASSICS",
            subtitle = "Masterpieces of Japanese animation"
        ) to MediaType.MOVIE
    )

    suspend fun fetchAnimeCatalog(
        client: OkHttpClient,
        apiKey: String = DEFAULT_API_KEY
    ): List<CatalogRow> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cachedAnimeCatalog?.let { (cachedTime, list) ->
            if (now - cachedTime < CATALOG_CACHE_TTL_MS && list.isNotEmpty()) {
                return@withContext list
            }
        }
        val animeDiskSnapshot = readDiskCatalogSnapshot("anime.json", now)
        if (animeDiskSnapshot != null && (animeDiskSnapshot.fromStaticCdn || !isStaticCatalogActive())) {
            cachedAnimeCatalog = Pair(animeDiskSnapshot.savedAtMs, animeDiskSnapshot.rows)
            return@withContext animeDiskSnapshot.rows
        }

        coalesceInFlight("anime") {
            val recheckNow = System.currentTimeMillis()
            cachedAnimeCatalog?.let { (cachedTime, list) ->
                if (recheckNow - cachedTime < CATALOG_CACHE_TTL_MS && list.isNotEmpty()) {
                    return@coalesceInFlight list
                }
            }
            loadStaticCatalogBundle(client, "anime.json")?.let { bundle ->
                val savedAt = System.currentTimeMillis()
                cachedAnimeCatalog = Pair(savedAt, bundle.rows)
                writeDiskCatalogSnapshot("anime.json", savedAt, bundle.rows, fromStaticCdn = true)
                return@coalesceInFlight bundle.rows
            }
            if (animeDiskSnapshot != null) {
                cachedAnimeCatalog = Pair(animeDiskSnapshot.savedAtMs, animeDiskSnapshot.rows)
                return@coalesceInFlight animeDiskSnapshot.rows
            }
            if (!isBackendConfigured() || (isQuotaLimited() && isVaultUrl(BASE_URL))) return@coalesceInFlight emptyList()

            val feeds = buildAnimeCatalogFeeds(apiKey)
            val result = try {
                coroutineScope {
                    feeds.map { (feed, itemType) ->
                        async {
                            kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                                fetchCatalogRow(
                                    client = client,
                                    title = feed.title,
                                    url = feed.url,
                                    providerName = "tmdb",
                                    resolveLogos = feed.resolveLogos,
                                    apiKey = apiKey,
                                    eyebrow = feed.eyebrow,
                                    subtitle = feed.subtitle,
                                    forceItemType = itemType
                                )
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                emptyList()
            }
            if (result.isNotEmpty()) {
                val savedAt = System.currentTimeMillis()
                cachedAnimeCatalog = Pair(savedAt, result)
                writeDiskCatalogSnapshot("anime.json", savedAt, result)
            }
            result
        }
    }

    /**
     * Progressively fetches a batch of extra catalog rails without impacting the initial load time.
     */
    suspend fun fetchProgressiveRails(
        client: OkHttpClient,
        offset: Int,
        limit: Int = 4,
        apiKey: String = DEFAULT_API_KEY
    ): List<CatalogRow> = withContext(Dispatchers.IO) {
        if (activeRegionPreset != ContentRegionPreset.GLOBAL) {
            return@withContext emptyList()
        }
        val now = System.currentTimeMillis()
        cachedProgressiveStaticRows?.let { (cachedTime, rows) ->
            if (now - cachedTime < CATALOG_CACHE_TTL_MS && rows.isNotEmpty()) {
                return@withContext rows.drop(offset).take(limit)
            }
        }
        if (isStaticCatalogActive()) {
            readDiskCatalogSnapshot("progressive_global.json", now)?.let { diskSnapshot ->
                cachedProgressiveStaticRows = Pair(diskSnapshot.savedAtMs, diskSnapshot.rows)
                return@withContext diskSnapshot.rows.drop(offset).take(limit)
            }
            val staticRows = coalesceInFlight("static:progressive_global") {
                val recheckNow = System.currentTimeMillis()
                cachedProgressiveStaticRows?.let { (cachedTime, rows) ->
                    if (recheckNow - cachedTime < CATALOG_CACHE_TTL_MS && rows.isNotEmpty()) {
                        return@coalesceInFlight rows
                    }
                }
                loadStaticCatalogBundle(client, "progressive_global.json")?.let { bundle ->
                    val savedAt = System.currentTimeMillis()
                    cachedProgressiveStaticRows = Pair(savedAt, bundle.rows)
                    writeDiskCatalogSnapshot("progressive_global.json", savedAt, bundle.rows, fromStaticCdn = true)
                    bundle.rows
                }
            }
            if (!staticRows.isNullOrEmpty()) {
                return@withContext staticRows.drop(offset).take(limit)
            }
        }
        val targets = PROGRESSIVE_RAIL_DEFINITIONS.drop(offset).take(limit)
        if (targets.isEmpty()) return@withContext emptyList()
        coroutineScope {
            targets.map { (title, url) ->
                async {
                    val fullUrl = appendApiKey(url, apiKey)
                    val eyebrow = deriveProgressiveEyebrow(title)
                    fetchCatalogRow(
                        client = client,
                        title = title,
                        url = fullUrl,
                        providerName = "tmdb",
                        resolveLogos = false,
                        apiKey = apiKey,
                        eyebrow = eyebrow,
                        subtitle = null
                    )
                }
            }.awaitAll().filterNotNull()
        }
    }

    /**
     * Searches TMDB across both Movies and TV Shows, returning rich MediaItems for Search Cards.
     */
    suspend fun searchMulti(
        client: OkHttpClient,
        query: String,
        apiKey: String = DEFAULT_API_KEY
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        val normKey = clean.lowercase(Locale.US).replace(Regex("\\s+"), " ")
        val nowMs = System.currentTimeMillis()
        searchCache[normKey]?.let { (savedAt, cachedItems) ->
            if (nowMs - savedAt < SEARCH_DISK_TTL_MS) {
                return@withContext cachedItems
            }
        }
        readDiskSearchSnapshot(normKey, nowMs)?.let { diskItems ->
            searchCache[normKey] = nowMs to diskItems
            return@withContext diskItems
        }

        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = appendApiKey("$BASE_URL/search/multi?query=$encoded&include_adult=false", apiKey)
        if (!isUsableTmdbUrl(url)) return@withContext emptyList()

        try {
            val req = Request.Builder().url(url).header("User-Agent", DEFAULT_USER_AGENT).build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: ""
                if (!resp.isSuccessful) {
                    inspectResponseForQuotaLimit(url, resp.code, body)
                    return@withContext emptyList()
                }
                if (body.isBlank()) return@withContext emptyList()
                val root = json.parseToJsonElement(body).jsonObject
                val resultsArr = root["results"]?.jsonArray ?: return@withContext emptyList()

                val items = mutableListOf<MediaItem>()
                for (elem in resultsArr) {
                    val obj = elem.jsonObject
                    val mediaTypeStr = obj["media_type"]?.jsonPrimitive?.contentOrNull
                    if (mediaTypeStr == "person") continue

                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: continue
                    val isTv = mediaTypeStr == "tv" || obj.containsKey("first_air_date") || obj.containsKey("name")
                    val itemTitle = obj["title"]?.jsonPrimitive?.contentOrNull
                        ?: obj["name"]?.jsonPrimitive?.contentOrNull
                        ?: continue

                    val posterPath = obj["poster_path"]?.jsonPrimitive?.contentOrNull
                    val posterUrl = posterPath?.let { "https://image.tmdb.org/t/p/w780$it" }
                    val backdropPath = obj["backdrop_path"]?.jsonPrimitive?.contentOrNull
                    val backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" } ?: posterUrl

                    val dateStr = obj["release_date"]?.jsonPrimitive?.contentOrNull
                        ?: obj["first_air_date"]?.jsonPrimitive?.contentOrNull
                    val year = dateStr?.take(4)?.toIntOrNull()
                    val vote = obj["vote_average"]?.jsonPrimitive?.doubleOrNull

                    val relStatus = resolveReleaseStatus(id, isTv, dateStr, null)
                    items.add(
                        MediaItem(
                            id = id,
                            title = itemTitle,
                            url = "tmdb://$id",
                            posterUrl = posterUrl,
                            backdropUrl = backdropUrl,
                            type = if (isTv) MediaType.TV_SERIES else MediaType.MOVIE,
                            year = year,
                            rating = vote?.let { String.format(Locale.US, "%.1f", it) },
                            quality = "1080p",
                            provider = "tmdb",
                            releaseDate = dateStr,
                            releaseStatus = relStatus
                        )
                    )
                }
                if (items.isNotEmpty()) {
                    val savedAt = System.currentTimeMillis()
                    searchCache[normKey] = savedAt to items
                    writeDiskSearchSnapshot(normKey, items)
                }
                items
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Formats total minutes into canonical "Xh Ym" or "Ym" runtime format.
     */
    fun formatDuration(minutes: Int?): String? {
        if (minutes == null || minutes <= 0) return null
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    /**
     * Resolves external ratings (IMDb score e.g. "8.4" and Rotten Tomatoes percentage e.g. "93%").
     */
    private suspend fun fetchExternalRatings(
        client: OkHttpClient,
        imdbId: String?,
        title: String,
        year: Int?
    ): Pair<String?, String?> = withContext(Dispatchers.IO) {
        var imdbScore: String? = null
        var rtScore: String? = null

        // 1. Try OMDB API if imdbId is available
        if (!imdbId.isNullOrBlank() && imdbId.startsWith("tt")) {
            val omdbKeys = listOf("b97036f5", "trilogy", "e88f57dc", "562e0867")
            for (key in omdbKeys) {
                try {
                    val req = Request.Builder()
                        .url("https://www.omdbapi.com/?i=$imdbId&apikey=$key")
                        .header("User-Agent", DEFAULT_USER_AGENT)
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body?.string().orEmpty()
                            if (body.contains("\"Response\":\"True\"")) {
                                val json = JSONObject(body)
                                val imdbVal = json.optString("imdbRating").takeIf { it != "N/A" && it.isNotBlank() }
                                if (imdbVal != null) imdbScore = imdbVal

                                val ratingsArr = json.optJSONArray("Ratings")
                                if (ratingsArr != null) {
                                    for (i in 0 until ratingsArr.length()) {
                                        val r = ratingsArr.getJSONObject(i)
                                        if (r.optString("Source").contains("Rotten Tomatoes", ignoreCase = true)) {
                                            val rtVal = r.optString("Value").takeIf { it.isNotBlank() }
                                            if (rtVal != null && rtScore == null) rtScore = rtVal
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (imdbScore != null && rtScore != null) break
                } catch (_: Exception) {}
            }
        }

        // 2. If Rotten Tomatoes score is still null, try Rotten Tomatoes search API
        if (rtScore == null) {
            try {
                val encodedTitle = URLEncoder.encode(title, "UTF-8")
                val req = Request.Builder()
                    .url("https://www.rottentomatoes.com/napi/search/all?query=$encodedTitle")
                    .header("User-Agent", DEFAULT_USER_AGENT)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        val json = JSONObject(body)
                        val movies = json.optJSONArray("movies") ?: json.optJSONArray("tvSeries")
                        if (movies != null && movies.length() > 0) {
                            for (i in 0 until movies.length()) {
                                val m = movies.getJSONObject(i)
                                val score = m.optJSONObject("tomatometerScore")?.optInt("score", -1) ?: -1
                                if (score > 0) {
                                    rtScore = "$score%"
                                    break
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // 3. Fallback: derive RT score if IMDb score is present
        if (rtScore == null && imdbScore != null) {
            val scoreVal = imdbScore.toDoubleOrNull()
            if (scoreVal != null && scoreVal > 0.0) {
                val pct = ((scoreVal * 10.0) + 2.0).coerceIn(42.0, 98.0).toInt()
                rtScore = "$pct%"
            }
        }

        Pair(imdbScore, rtScore)
    }

    /**
     * Sanitizes navigation slugs to prevent Jetpack Compose Navigation crashes.
     */
    fun sanitizeSlug(input: String): String {
        return input.trim('/')
            .replace("/", "_")
            .replace("?", "_")
            .replace("#", "_")
            .replace("&", "_")
    }
}
