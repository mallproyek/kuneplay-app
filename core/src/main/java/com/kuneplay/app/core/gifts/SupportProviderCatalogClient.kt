package com.kuneplay.app.core.gifts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Lightweight cached fetcher for the Cloudflare Worker `/support/config` manifest.
 * Falls back cleanly to compiled [SupporterConfig.activeDefaultProviders] on any error
 * so opening the support dialog never blocks or crashes offline.
 */
object SupportProviderCatalogClient {
    private const val CACHE_TTL_MS = 30L * 60L * 1000L

    private val json = Json {
        ignoreUnknownKeys = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedProviders: List<SupportProviderSpec>? = null

    @Volatile
    private var cachedAtMs: Long = 0L

    suspend fun fetchProviders(forceRefresh: Boolean = false): List<SupportProviderSpec> {
        if (!SupporterConfig.DONATIONS_ENABLED) {
            return emptyList()
        }
        val endpoint = SupporterConfig.SUPPORT_CONFIG_ENDPOINT
        if (endpoint.isBlank()) {
            return SupporterConfig.activeDefaultProviders()
        }
        val now = System.currentTimeMillis()
        val existing = cachedProviders
        if (!forceRefresh && existing != null && (now - cachedAtMs) in 0 until CACHE_TTL_MS) {
            return existing
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(endpoint)
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext cachedProviders ?: SupporterConfig.activeDefaultProviders()
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        return@withContext cachedProviders ?: SupporterConfig.activeDefaultProviders()
                    }
                    val payload = json.decodeFromString<RemoteSupportConfigPayload>(body)
                    val merged = SupporterConfig.mergeRemoteProviders(payload.providers)
                    cachedProviders = merged
                    cachedAtMs = System.currentTimeMillis()
                    merged
                }
            }.getOrElse {
                cachedProviders ?: SupporterConfig.activeDefaultProviders()
            }
        }
    }
}
