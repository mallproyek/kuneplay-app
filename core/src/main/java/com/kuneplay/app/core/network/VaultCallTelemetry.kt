package com.kuneplay.app.core.network

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Response
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

import com.kuneplay.app.core.BuildConfig
import java.net.URI

/**
 * Debug-only telemetry tracker for requests hitting configured proxy/gifts workers.
 * Zero overhead in release builds because callers only install [interceptor] when `enabled == true`.
 */
object VaultCallTelemetry {
    const val TAG = "KUNE_CF_SPIKE"
    private val VAULT_HOST: String = runCatching {
        val raw = BuildConfig.TMDB_PROXY_BASE_URL.trim()
        if (raw.isBlank()) "" else URI(raw).host.orEmpty()
    }.getOrDefault("").lowercase(Locale.US)
    private val GIFTS_HOST: String = runCatching {
        val raw = BuildConfig.GIFT_WORKER_BASE_URL.trim()
        if (raw.isBlank()) "" else URI(raw).host.orEmpty()
    }.getOrDefault("").lowercase(Locale.US)
    private const val DUP_WINDOW_MS = 60_000L

    @Volatile
    var enabled: Boolean = false

    @Volatile
    var currentScreen: String = "startup"

    private val jsPluginCallDepth = ThreadLocal<Boolean>()
    private val totalVaultCalls = AtomicInteger(0)
    private val totalGiftsCalls = AtomicInteger(0)
    private val routeEndpointCounts = ConcurrentHashMap<String, AtomicInteger>()
    private val endpointCounts = ConcurrentHashMap<String, AtomicInteger>()
    private val cacheStatusCounts = ConcurrentHashMap<String, AtomicInteger>()
    private val duplicateKeyTimestamps = ConcurrentHashMap<String, Long>()
    private val duplicateCounts = ConcurrentHashMap<String, AtomicInteger>()
    private val recentLines = ArrayDeque<String>(240)

    fun <T> withSourceJsPlugin(block: () -> T): T {
        val prev = jsPluginCallDepth.get() == true
        jsPluginCallDepth.set(true)
        return try {
            block()
        } finally {
            jsPluginCallDepth.set(prev)
        }
    }

    fun markScreen(route: String) {
        val normalized = route.trim().ifBlank { "unknown" }
        if (currentScreen != normalized) {
            currentScreen = normalized
            if (enabled) {
                Log.i(TAG, ">>> SCREEN=$normalized (vaultTotal=${totalVaultCalls.get()} giftsTotal=${totalGiftsCalls.get()})")
            }
        }
    }

    fun reset(reason: String = "manual") {
        totalVaultCalls.set(0)
        totalGiftsCalls.set(0)
        routeEndpointCounts.clear()
        endpointCounts.clear()
        cacheStatusCounts.clear()
        duplicateKeyTimestamps.clear()
        duplicateCounts.clear()
        synchronized(recentLines) { recentLines.clear() }
        if (enabled) {
            Log.i(TAG, "=== RESET ($reason) ===")
        }
    }

    fun dumpSummary(label: String = "manual") {
        if (!enabled) return
        Log.i(TAG, "================ CF SPIKE SUMMARY ($label) ================")
        Log.i(TAG, "TOTAL proxy-vault=${totalVaultCalls.get()} | gifts-worker=${totalGiftsCalls.get()}")
        Log.i(TAG, "CACHE: " + cacheStatusCounts.entries.sortedByDescending { it.value.get() }.joinToString(", ") { "${it.key}=${it.value.get()}" })
        Log.i(TAG, "--- TOP ENDPOINTS ---")
        endpointCounts.entries.sortedByDescending { it.value.get() }.take(20).forEach { (k, v) ->
            Log.i(TAG, "  ${v.get()}x  $k")
        }
        Log.i(TAG, "--- TOP SCREEN x ENDPOINT ---")
        routeEndpointCounts.entries.sortedByDescending { it.value.get() }.take(25).forEach { (k, v) ->
            Log.i(TAG, "  ${v.get()}x  $k")
        }
        val dups = duplicateCounts.entries.sortedByDescending { it.value.get() }.take(15)
        if (dups.isNotEmpty()) {
            Log.i(TAG, "--- DUPLICATES (same URL within 60s) ---")
            dups.forEach { (k, v) -> Log.i(TAG, "  +${v.get()} dup  $k") }
        }
        Log.i(TAG, "==========================================================")
    }

    fun normalizeEndpoint(path: String): String {
        return path
            .replace(Regex("""/3/(movie|tv)/(\d+)(/.*)?$""", RegexOption.IGNORE_CASE)) { m ->
                "/3/${m.groupValues[1].lowercase(Locale.US)}/:id${m.groupValues[3]}"
            }
            .replace(Regex("""/tv/:id/season/\d+(/episode/\d+)?""", RegexOption.IGNORE_CASE)) { m ->
                if (m.groupValues[1].isNotEmpty()) "/tv/:id/season/:n/episode/:e" else "/tv/:id/season/:n"
            }
            .replace(Regex("""/3/person/\d+""", RegexOption.IGNORE_CASE), "/3/person/:id")
            .replace(Regex("""/3/find/[^/?]+""", RegexOption.IGNORE_CASE), "/3/find/:extId")
    }

    private fun redactQuery(query: String?): String {
        if (query.isNullOrBlank()) return ""
        return query.split("&")
            .filterNot { it.startsWith("api_key=", ignoreCase = true) }
            .joinToString("&")
    }

    val interceptor: Interceptor = Interceptor { chain ->
        val req = chain.request()
        if (!enabled) return@Interceptor chain.proceed(req)

        val host = req.url.host.lowercase(Locale.US)
        val isVault = VAULT_HOST.isNotBlank() && host == VAULT_HOST
        val isGifts = GIFTS_HOST.isNotBlank() && host == GIFTS_HOST
        if (!isVault && !isGifts) return@Interceptor chain.proceed(req)

        val t0 = System.currentTimeMillis()
        val resp: Response = chain.proceed(req)
        val ms = System.currentTimeMillis() - t0
        val worker = if (isVault) "vault" else "gifts"
        val source = if (req.header("X-Euth-Source") == "js_plugin" || jsPluginCallDepth.get() == true) {
            "js_plugin"
        } else {
            "native"
        }
        val path = req.url.encodedPath
        val normPath = if (isVault) normalizeEndpoint(path) else path
        val safeQuery = redactQuery(req.url.encodedQuery)
        val dedupeKey = "$worker:$path?$safeQuery"
        val now = System.currentTimeMillis()
        val prevTs = duplicateKeyTimestamps.put(dedupeKey, now)
        val isDup = prevTs != null && (now - prevTs) <= DUP_WINDOW_MS
        if (isDup) {
            duplicateCounts.computeIfAbsent(dedupeKey) { AtomicInteger(0) }.incrementAndGet()
        }

        val count = if (isVault) totalVaultCalls.incrementAndGet() else totalGiftsCalls.incrementAndGet()
        val cfCache = resp.header("cf-cache-status")?.uppercase(Locale.US) ?: "NONE"
        val screen = currentScreen

        if (isVault) {
            val epKey = "[$source] $normPath"
            endpointCounts.computeIfAbsent(epKey) { AtomicInteger(0) }.incrementAndGet()
            routeEndpointCounts.computeIfAbsent("$screen | $epKey") { AtomicInteger(0) }.incrementAndGet()
            cacheStatusCounts.computeIfAbsent(cfCache) { AtomicInteger(0) }.incrementAndGet()
        }

        val dupFlag = if (isDup) " DUP60s" else ""
        val qPart = if (safeQuery.isNotBlank()) "?${safeQuery.take(90)}" else ""
        val line = "#$count [$worker/$source] screen=$screen code=${resp.code} cf=$cfCache ${ms}ms$dupFlag $normPath raw=$path$qPart"
        synchronized(recentLines) {
            if (recentLines.size >= 240) recentLines.removeFirst()
            recentLines.addLast(line)
        }
        Log.i(TAG, line)
        resp
    }
}
