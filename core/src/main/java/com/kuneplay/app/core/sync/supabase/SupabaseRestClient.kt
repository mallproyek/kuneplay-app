package com.kuneplay.app.core.sync.supabase

import com.kuneplay.app.core.BuildConfig
import com.kuneplay.app.core.network.DohDns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder

class SupabaseRestClient(
    private val supabaseUrl: String = BuildConfig.SUPABASE_URL.trimEnd('/'),
    private val anonKey: String = BuildConfig.SUPABASE_ANON_KEY,
    private val tokenAuthenticator: SupabaseTokenAuthenticator,
    baseClient: OkHttpClient = DohDns.createOkHttpClient()
) {
    private val httpClient: OkHttpClient = baseClient.newBuilder()
        .authenticator(tokenAuthenticator)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    // PostgREST rejects bulk array payloads with PGRST102 unless every object shares an identical key set.
    // Using explicitNulls = true keeps nullable fields uniform across batch elements while also allowing null clearing.
    private val writeJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = true
    }

    private fun normalizePostgrestObject(element: JsonObject): JsonObject {
        if (!element.containsKey("updated_at")) return element
        return JsonObject(element.filterKeys { it != "updated_at" })
    }

    internal fun <T> encodePostgrestObject(item: T, serializer: KSerializer<T>): String {
        val raw = writeJson.encodeToJsonElement(serializer, item)
        return if (raw is JsonObject) normalizePostgrestObject(raw).toString() else raw.toString()
    }

    internal fun <T> encodeUniformPostgrestBatch(items: List<T>, serializer: KSerializer<T>): JsonArray {
        if (items.isEmpty()) return JsonArray(emptyList())
        val objects = items.map { item ->
            val raw = writeJson.encodeToJsonElement(serializer, item)
            if (raw is JsonObject) normalizePostgrestObject(raw) else JsonObject(emptyMap())
        }
        val allKeys = LinkedHashSet<String>()
        objects.forEach { obj -> allKeys.addAll(obj.keys) }
        val normalized = objects.map { obj ->
            if (obj.keys.size == allKeys.size && obj.keys.containsAll(allKeys)) {
                obj
            } else {
                JsonObject(allKeys.associateWith { key -> obj[key] ?: JsonNull })
            }
        }
        return JsonArray(normalized)
    }

    private fun <T> encodeUniformPostgrestBatchString(items: List<T>, serializer: KSerializer<T>): String =
        encodeUniformPostgrestBatch(items, serializer).toString()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun isConfigured(): Boolean = supabaseUrl.isNotBlank() && anonKey.isNotBlank()

    private suspend fun buildAuthorizedRequest(builder: Request.Builder): Request.Builder {
        if (!isConfigured()) {
            throw IOException("Sinkronisasi Supabase belum dikonfigurasi.")
        }
        val token = tokenAuthenticator.getValidAccessToken()
        return builder
            .header("apikey", anonKey)
            .apply {
                if (!token.isNullOrBlank()) {
                    header("Authorization", "Bearer $token")
                }
            }
    }

    suspend fun upsertAccount(account: CloudUserAccount): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val body = encodePostgrestObject(account, CloudUserAccount.serializer())
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/user_accounts?on_conflict=user_id")
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates")
                    .post(body.toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    android.util.Log.e("SupabaseRestClient", "Upsert account failed [${response.code}]: $err")
                    return@withContext Result.failure(IOException("Upsert account failed [${response.code}]: $err"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Upsert account exception", e)
            Result.failure(e)
        }
    }

    suspend fun upsertProfile(profile: CloudUserProfile): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val body = encodePostgrestObject(profile, CloudUserProfile.serializer())
            postProfilesWithSchemaFallback(body, "Upsert profile")
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Upsert profile exception", e)
            Result.failure(e)
        }
    }

    suspend fun upsertProfilesBatch(profiles: List<CloudUserProfile>): Result<Unit> = withContext(Dispatchers.IO) {
        if (profiles.isEmpty()) return@withContext Result.success(Unit)
        try {
            val deduped = profiles.associateBy { "${it.userId}::${it.profileId}" }.values.toList()
            val body = encodeUniformPostgrestBatchString(deduped, CloudUserProfile.serializer())
            postProfilesWithSchemaFallback(body, "Upsert profiles batch")
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Upsert profiles batch exception", e)
            Result.failure(e)
        }
    }

    private suspend fun postProfilesWithSchemaFallback(bodyJson: String, label: String): Result<Unit> {
        suspend fun executePost(payload: String): Pair<Int, String> {
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/profiles?on_conflict=user_id,profile_id")
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates")
                    .post(payload.toRequestBody(jsonMediaType))
            ).build()
            return httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string() ?: ""
                if (response.isSuccessful) 200 to "" else response.code to raw
            }
        }

        val (code, err) = executePost(bodyJson)
        if (code == 200) return Result.success(Unit)
        if (code == 400 && err.contains("PGRST204") && err.contains("equipped_cosmetics")) {
            val stripped = stripJsonKey(bodyJson, "equipped_cosmetics")
            val (retryCode, retryErr) = executePost(stripped)
            if (retryCode == 200) return Result.success(Unit)
            android.util.Log.e("SupabaseRestClient", "$label failed after schema fallback [$retryCode]: $retryErr")
            return Result.failure(IOException("$label failed [$retryCode]: $retryErr"))
        }
        android.util.Log.e("SupabaseRestClient", "$label failed [$code]: $err")
        return Result.failure(IOException("$label failed [$code]: $err"))
    }

    private fun stripJsonKey(rawJson: String, keyToStrip: String): String {
        val parsed = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return rawJson
        return when (parsed) {
            is JsonObject -> JsonObject(parsed.filterKeys { it != keyToStrip }).toString()
            is JsonArray -> JsonArray(parsed.map { el ->
                if (el is JsonObject) JsonObject(el.filterKeys { it != keyToStrip }) else el
            }).toString()
            else -> rawJson
        }
    }

    suspend fun pullProfiles(userId: String): Result<List<CloudUserProfile>> = withContext(Dispatchers.IO) {
        try {
            val encodedUserId = URLEncoder.encode(userId, Charsets.UTF_8.name())
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/profiles?user_id=eq.$encodedUserId&order=client_updated_at_ms.asc")
                    .get()
            ).build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Pull profiles failed [${response.code}]: $err"))
                }
                val raw = response.body?.string() ?: "[]"
                val arr = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull()
                val profiles = if (arr != null) {
                    decodeCloudProfilesWithPresence(arr)
                } else {
                    json.decodeFromString<List<CloudUserProfile>>(raw)
                }
                Result.success(profiles)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun mergeUserSettings(
        settingsMap: Map<String, String>,
        clientUpdatedAtMs: Long
    ): Result<Unit> {
        val wrappedMap = settingsMap.mapValues { (_, value) ->
            CloudSettingEntry(value = value, ts = clientUpdatedAtMs)
        }
        return mergeUserSettingsEntries(wrappedMap)
    }

    suspend fun mergeUserSettingsEntries(
        entriesMap: Map<String, CloudSettingEntry>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (entriesMap.isEmpty()) return@withContext Result.success(Unit)
        try {
            val payload = buildJsonObject {
                put("p_incoming_settings", json.encodeToJsonElement(entriesMap))
            }
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/rpc/merge_user_settings")
                    .header("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Merge settings failed [${response.code}]: $err"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullUserSettings(userId: String): Result<CloudUserSettings?> = withContext(Dispatchers.IO) {
        try {
            val encodedUserId = URLEncoder.encode(userId, Charsets.UTF_8.name())
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/user_settings?user_id=eq.$encodedUserId&limit=1")
                    .get()
            ).build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Pull settings failed [${response.code}]: $err"))
                }
                val raw = response.body?.string() ?: "[]"
                val list = json.decodeFromString<List<CloudUserSettings>>(raw)
                Result.success(list.firstOrNull())
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertPlaybackBatch(items: List<CloudPlaybackItem>): Result<Unit> {
        return upsertPlaybackBatchWithAccepted(items).map { }
    }

    suspend fun upsertPlaybackBatchWithAccepted(
        items: List<CloudPlaybackItem>
    ): Result<Set<String>> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext Result.success(emptySet())
        try {
            // Deduplicate by composite primary key (user_id, profile_id, provider, media_id), keeping latest row
            val deduped = items
                .groupBy { "${it.userId}::${it.profileId}::${it.provider}::${it.mediaId}" }
                .mapValues { (_, group) ->
                    group.maxWithOrNull(
                        compareBy<CloudPlaybackItem> { it.lastWatchedTimestamp }
                            .thenBy { it.currentPositionMs }
                    )!!
                }
                .values
                .toList()

            // First try conflict-safe server RPC (handles clock skew & GREATEST position)
            val uniformRows = encodeUniformPostgrestBatch(deduped, CloudPlaybackItem.serializer())
            val rpcPayload = buildJsonObject {
                put("p_rows", uniformRows)
            }
            val rpcRequest = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/rpc/upsert_playback_history_batch")
                    .header("Content-Type", "application/json")
                    .post(rpcPayload.toString().toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(rpcRequest).execute().use { rpcResponse ->
                if (rpcResponse.isSuccessful) {
                    val raw = rpcResponse.body?.string().orEmpty()
                    val accepted = if (raw.isBlank()) {
                        emptySet()
                    } else {
                        runCatching {
                            json.decodeFromString<List<CloudPlaybackItem>>(raw)
                                .map { "${it.profileId}|${it.provider.trim().lowercase()}|${it.mediaId}" }
                                .toSet()
                        }.getOrElse {
                            deduped.map { "${it.profileId}|${it.provider.trim().lowercase()}|${it.mediaId}" }.toSet()
                        }
                    }
                    return@withContext Result.success(accepted)
                }
            }

            // Fallback to direct REST upsert if RPC is unavailable
            val body = uniformRows.toString()
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/playback_history?on_conflict=user_id,profile_id,provider,media_id")
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates")
                    .post(body.toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    android.util.Log.e("SupabaseRestClient", "Upsert playback batch failed [${response.code}]: $err")
                    return@withContext Result.failure(IOException("Upsert playback batch failed [${response.code}]: $err"))
                }
                val allKeys = deduped.map { "${it.profileId}|${it.provider.trim().lowercase()}|${it.mediaId}" }.toSet()
                Result.success(allKeys)
            }
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Upsert playback batch exception", e)
            Result.failure(e)
        }
    }

    suspend fun pullPlaybackDelta(
        userId: String,
        sinceWatermark: String? = null
    ): Result<List<CloudPlaybackItem>> = withContext(Dispatchers.IO) {
        try {
            val allResults = mutableListOf<CloudPlaybackItem>()
            var currentWatermark = sinceWatermark
            val pageSize = 500
            var pageCount = 0
            val encodedUserId = URLEncoder.encode(userId, Charsets.UTF_8.name())
            val selectProjection = "user_id,profile_id,provider,media_id,title,episode_title,season_number,episode_number,poster_url,backdrop_url,current_position_ms,duration_ms,is_completed,is_dismissed,is_deleted,media_type,episode_data,last_watched_timestamp,updated_at"

            while (pageCount < 10) {
                pageCount++
                var url = "$supabaseUrl/rest/v1/playback_history?user_id=eq.$encodedUserId&select=$selectProjection"
                if (!currentWatermark.isNullOrBlank()) {
                    val encodedWatermark = URLEncoder.encode(currentWatermark, Charsets.UTF_8.name())
                    url += "&updated_at=gt.$encodedWatermark"
                }
                url += "&order=updated_at.asc&limit=$pageSize"

                val request = buildAuthorizedRequest(
                    Request.Builder().url(url).get()
                ).build()

                val pageList = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val err = response.body?.string() ?: ""
                        android.util.Log.e("SupabaseRestClient", "Pull playback failed [${response.code}]: $err")
                        return@withContext Result.failure(IOException("Pull playback failed [${response.code}]: $err"))
                    }
                    val raw = response.body?.string() ?: "[]"
                    json.decodeFromString<List<CloudPlaybackItem>>(raw)
                }

                allResults.addAll(pageList)
                val nextWatermark = pageList.lastOrNull()?.updatedAt
                if (pageList.size < pageSize || nextWatermark.isNullOrBlank() || nextWatermark == currentWatermark) {
                    break
                }
                currentWatermark = nextWatermark
            }

            Result.success(allResults)
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Pull playback exception", e)
            Result.failure(e)
        }
    }

    suspend fun upsertWatchlistBatch(items: List<CloudWatchlistItem>): Result<Unit> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext Result.success(Unit)
        try {
            val deduped = items
                .groupBy { "${it.userId}::${it.profileId}::${it.mediaId}" }
                .mapValues { (_, group) ->
                    group.maxByOrNull { it.clientUpdatedAtMs }!!
                }
                .values
                .toList()
            val body = encodeUniformPostgrestBatchString(deduped, CloudWatchlistItem.serializer())
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/watchlist?on_conflict=user_id,profile_id,media_id")
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates")
                    .post(body.toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    android.util.Log.e("SupabaseRestClient", "Upsert watchlist batch failed [${response.code}]: $err")
                    return@withContext Result.failure(IOException("Upsert watchlist batch failed [${response.code}]: $err"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Upsert watchlist batch exception", e)
            Result.failure(e)
        }
    }

    suspend fun pullWatchlistDelta(
        userId: String,
        sinceWatermark: String? = null
    ): Result<List<CloudWatchlistItem>> = withContext(Dispatchers.IO) {
        try {
            val allResults = mutableListOf<CloudWatchlistItem>()
            var currentWatermark = sinceWatermark
            val pageSize = 500
            var pageCount = 0
            val encodedUserId = URLEncoder.encode(userId, Charsets.UTF_8.name())
            val selectProjection = "user_id,profile_id,media_id,title,poster_url,backdrop_url,media_type,rating,release_year,status,is_deleted,added_timestamp,client_updated_at_ms,updated_at"

            while (pageCount < 10) {
                pageCount++
                var url = "$supabaseUrl/rest/v1/watchlist?user_id=eq.$encodedUserId&select=$selectProjection"
                if (!currentWatermark.isNullOrBlank()) {
                    val encodedWatermark = URLEncoder.encode(currentWatermark, Charsets.UTF_8.name())
                    url += "&updated_at=gt.$encodedWatermark"
                }
                url += "&order=updated_at.asc&limit=$pageSize"

                val request = buildAuthorizedRequest(
                    Request.Builder().url(url).get()
                ).build()

                val pageList = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val err = response.body?.string() ?: ""
                        android.util.Log.e("SupabaseRestClient", "Pull watchlist failed [${response.code}]: $err")
                        return@withContext Result.failure(IOException("Pull watchlist failed [${response.code}]: $err"))
                    }
                    val raw = response.body?.string() ?: "[]"
                    json.decodeFromString<List<CloudWatchlistItem>>(raw)
                }

                allResults.addAll(pageList)
                val nextWatermark = pageList.lastOrNull()?.updatedAt
                if (pageList.size < pageSize || nextWatermark.isNullOrBlank() || nextWatermark == currentWatermark) {
                    break
                }
                currentWatermark = nextWatermark
            }

            Result.success(allResults)
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Pull watchlist exception", e)
            Result.failure(e)
        }
    }

    suspend fun upsertPlaylistsBatch(items: List<CloudPlaylist>): Result<Unit> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext Result.success(Unit)
        try {
            val deduped = items
                .groupBy { "${it.userId}::${it.profileId}::${it.playlistId}" }
                .mapValues { (_, group) ->
                    group.maxByOrNull { it.clientUpdatedAtMs }!!
                }
                .values
                .toList()
            val body = encodeUniformPostgrestBatchString(deduped, CloudPlaylist.serializer())
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/user_playlists?on_conflict=user_id,profile_id,playlist_id")
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates")
                    .post(body.toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Upsert playlists batch failed [${response.code}]: $err"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pullPlaylistsDelta(
        userId: String,
        sinceWatermark: String? = null
    ): Result<List<CloudPlaylist>> = withContext(Dispatchers.IO) {
        try {
            val allResults = mutableListOf<CloudPlaylist>()
            var currentWatermark = sinceWatermark
            val pageSize = 200
            var pageCount = 0
            val encodedUserId = URLEncoder.encode(userId, Charsets.UTF_8.name())
            val selectProjection = "user_id,profile_id,playlist_id,title,is_system,items_json,created_at_ms,last_played_at_ms,is_deleted,client_updated_at_ms,updated_at"

            while (pageCount < 10) {
                pageCount++
                var url = "$supabaseUrl/rest/v1/user_playlists?user_id=eq.$encodedUserId&select=$selectProjection"
                if (!currentWatermark.isNullOrBlank()) {
                    val encodedWatermark = URLEncoder.encode(currentWatermark, Charsets.UTF_8.name())
                    url += "&updated_at=gt.$encodedWatermark"
                }
                url += "&order=updated_at.asc&limit=$pageSize"

                val request = buildAuthorizedRequest(
                    Request.Builder().url(url).get()
                ).build()

                val pageList = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val err = response.body?.string() ?: ""
                        return@withContext Result.failure(IOException("Pull playlists failed [${response.code}]: $err"))
                    }
                    val raw = response.body?.string() ?: "[]"
                    json.decodeFromString<List<CloudPlaylist>>(raw)
                }

                allResults.addAll(pageList)
                val nextWatermark = pageList.lastOrNull()?.updatedAt
                if (pageList.size < pageSize || nextWatermark.isNullOrBlank() || nextWatermark == currentWatermark) {
                    break
                }
                currentWatermark = nextWatermark
            }

            Result.success(allResults)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertAddonsBatch(items: List<CloudUserAddon>): Result<Unit> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext Result.success(Unit)
        try {
            val deduped = items
                .groupBy { "${it.userId}::${it.manifestUrl}" }
                .mapValues { (_, group) ->
                    group.maxByOrNull { it.clientUpdatedAtMs }!!
                }
                .values
                .toList()

            // First try conflict-safe server RPC (enforces 60-second cooldown & deletion protection)
            val uniformRows = encodeUniformPostgrestBatch(deduped, CloudUserAddon.serializer())
            val rpcPayload = buildJsonObject {
                put("p_rows", uniformRows)
            }
            val rpcRequest = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/rpc/upsert_user_addons_batch")
                    .header("Content-Type", "application/json")
                    .post(rpcPayload.toString().toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(rpcRequest).execute().use { rpcResponse ->
                if (rpcResponse.isSuccessful) {
                    return@withContext Result.success(Unit)
                }
            }

            // Fallback to direct REST upsert if RPC is unavailable
            val body = uniformRows.toString()
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/user_addons?on_conflict=user_id,manifest_url")
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates")
                    .post(body.toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    android.util.Log.e("SupabaseRestClient", "Upsert addons batch failed [${response.code}]: $err")
                    return@withContext Result.failure(IOException("Upsert addons batch failed [${response.code}]: $err"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Upsert addons batch exception", e)
            Result.failure(e)
        }
    }

    suspend fun pullAddonsDelta(
        userId: String,
        sinceWatermark: String? = null
    ): Result<List<CloudUserAddon>> = withContext(Dispatchers.IO) {
        try {
            val allResults = mutableListOf<CloudUserAddon>()
            var currentWatermark = sinceWatermark
            val pageSize = 100
            var pageCount = 0
            val encodedUserId = URLEncoder.encode(userId, Charsets.UTF_8.name())
            val selectProjection = "user_id,manifest_url,addon_type,name,is_deleted,client_updated_at_ms,updated_at"

            while (pageCount < 10) {
                pageCount++
                var url = "$supabaseUrl/rest/v1/user_addons?user_id=eq.$encodedUserId&select=$selectProjection"
                if (!currentWatermark.isNullOrBlank()) {
                    val encodedWatermark = URLEncoder.encode(currentWatermark, Charsets.UTF_8.name())
                    url += "&updated_at=gt.$encodedWatermark"
                }
                url += "&order=updated_at.asc&limit=$pageSize"

                val request = buildAuthorizedRequest(
                    Request.Builder().url(url).get()
                ).build()

                val pageList = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val err = response.body?.string() ?: ""
                        android.util.Log.e("SupabaseRestClient", "Pull addons failed [${response.code}]: $err")
                        return@withContext Result.failure(IOException("Pull addons failed [${response.code}]: $err"))
                    }
                    val raw = response.body?.string() ?: "[]"
                    json.decodeFromString<List<CloudUserAddon>>(raw)
                }

                allResults.addAll(pageList)
                val nextWatermark = pageList.lastOrNull()?.updatedAt
                if (pageList.size < pageSize || nextWatermark.isNullOrBlank() || nextWatermark == currentWatermark) {
                    break
                }
                currentWatermark = nextWatermark
            }

            Result.success(allResults)
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Pull addons exception", e)
            Result.failure(e)
        }
    }

    /**
     * Fetches profiles, settings, addons, playback, watchlist, and playlists in one RPC round-trip
     * when `pull_sync_bundle` is deployed. Returns `Result.success(null)` if the RPC is not yet
     * deployed (HTTP 404 / PGRST202) so callers can smoothly fall back to individual table queries.
     */
    suspend fun pullSyncBundle(
        playbackSince: String? = null,
        watchlistSince: String? = null,
        playlistsSince: String? = null,
        addonsSince: String? = null,
        includeProfiles: Boolean = true,
        includeSettings: Boolean = true
    ): Result<CloudSyncBundle?> = withContext(Dispatchers.IO) {
        try {
            val payload = buildJsonObject {
                if (!playbackSince.isNullOrBlank()) put("p_playback_since", playbackSince) else put("p_playback_since", JsonNull)
                if (!watchlistSince.isNullOrBlank()) put("p_watchlist_since", watchlistSince) else put("p_watchlist_since", JsonNull)
                if (!playlistsSince.isNullOrBlank()) put("p_playlists_since", playlistsSince) else put("p_playlists_since", JsonNull)
                if (!addonsSince.isNullOrBlank()) put("p_addons_since", addonsSince) else put("p_addons_since", JsonNull)
                put("p_include_profiles", includeProfiles)
                put("p_include_settings", includeSettings)
            }
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/rpc/pull_sync_bundle")
                    .header("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string() ?: ""
                if (response.code == 404 || (response.code == 400 && raw.contains("PGRST202"))) {
                    return@withContext Result.success(null)
                }
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("Pull sync bundle failed [${response.code}]: $raw"))
                }
                if (raw.isBlank() || raw == "null") {
                    return@withContext Result.success(CloudSyncBundle())
                }
                val bundle = json.decodeFromString<CloudSyncBundle>(raw)
                val profilesArr = runCatching {
                    (json.parseToJsonElement(raw) as? JsonObject)?.get("profiles") as? JsonArray
                }.getOrNull()
                val resolvedProfiles = if (profilesArr != null) {
                    decodeCloudProfilesWithPresence(profilesArr)
                } else {
                    bundle.profiles
                }
                Result.success(bundle.copy(profiles = resolvedProfiles))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun decodeCloudProfilesWithPresence(profilesArray: JsonArray): List<CloudUserProfile> =
        profilesArray.map { element ->
            val obj = element as? JsonObject
            val decoded = json.decodeFromJsonElement(CloudUserProfile.serializer(), element)
            decoded.copy(hasRemoteEquippedCosmetics = obj?.containsKey("equipped_cosmetics") == true)
        }

    /**
     * Pushes per-profile daily watch seconds (Fase 10) idempotently.
     * - Primary key: `(user_id, profile_id, device_id, activity_date)`.
     * - Primary path: RPC `merge_profile_watch_activity_batch(p_rows jsonb)` (`GREATEST` merge + future-date guard).
     * - Fallback: direct upsert with `on_conflict=user_id,profile_id,device_id,activity_date`.
     */
    suspend fun upsertProfileWatchActivityBatch(
        items: List<CloudProfileWatchActivityItem>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext Result.success(Unit)
        try {
            val deduped = items
                .map { item ->
                    item.copy(
                        profileId = item.profileId.trim().ifBlank { "default_user" },
                        deviceId = item.deviceId.trim().ifBlank { com.kuneplay.app.core.streak.DEFAULT_WATCH_DEVICE_ID },
                        watchSeconds = item.watchSeconds.coerceAtLeast(0),
                    )
                }
                .groupBy { "${it.userId}::${it.profileId}::${it.deviceId}::${it.activityDate}" }
                .values
                .map { group ->
                    val latest = group.maxBy { it.clientUpdatedAtMs }
                    latest.copy(
                        watchSeconds = group.maxOf { it.watchSeconds },
                        clientUpdatedAtMs = group.maxOf { it.clientUpdatedAtMs },
                    )
                }
            if (deduped.isEmpty()) return@withContext Result.success(Unit)

            val rpcPayload = buildJsonObject {
                put("p_rows", encodeUniformPostgrestBatch(deduped, CloudProfileWatchActivityItem.serializer()))
            }
            val rpcRequest = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/rpc/merge_profile_watch_activity_batch")
                    .header("Content-Type", "application/json")
                    .post(rpcPayload.toString().toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(rpcRequest).execute().use { response ->
                val raw = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    return@withContext Result.success(Unit)
                }
                val isRpcMissing = response.code == 404 ||
                    (response.code == 400 && raw.contains("PGRST202"))
                if (!isRpcMissing) {
                    android.util.Log.e("SupabaseRestClient", "RPC merge_profile_watch_activity_batch failed [${response.code}]: $raw")
                    return@withContext Result.failure(IOException("Merge profile_watch_activity RPC failed [${response.code}]: $raw"))
                }
            }

            val tableBody = encodeUniformPostgrestBatchString(deduped, CloudProfileWatchActivityItem.serializer())
            val req = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/profile_watch_activity?on_conflict=user_id,profile_id,device_id,activity_date")
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates")
                    .post(tableBody.toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    android.util.Log.e("SupabaseRestClient", "Upsert profile_watch_activity failed [${response.code}]: $raw")
                    return@withContext Result.failure(IOException("Upsert profile_watch_activity failed [${response.code}]: $raw"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Upsert profile_watch_activity exception", e)
            Result.failure(e)
        }
    }

    /**
     * Pulls all per-profile watch activity rows for the account (all profiles and devices).
     */
    suspend fun pullProfileWatchActivity(userId: String): Result<List<CloudProfileWatchActivityItem>> = withContext(Dispatchers.IO) {
        try {
            val encodedUserId = URLEncoder.encode(userId, Charsets.UTF_8.name())
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/profile_watch_activity?user_id=eq.$encodedUserId&order=activity_date.desc&limit=2000")
                    .get()
            ).build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string() ?: "[]"
                if (!response.isSuccessful) {
                    android.util.Log.e("SupabaseRestClient", "Pull profile_watch_activity failed [${response.code}]: $raw")
                    return@withContext Result.failure(IOException("Pull profile_watch_activity failed [${response.code}]: $raw"))
                }
                val items = json.decodeFromString<List<CloudProfileWatchActivityItem>>(raw)
                Result.success(items)
            }
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Pull profile_watch_activity exception", e)
            Result.failure(e)
        }
    }

    /**
     * Pushes watch activity rows idempotently using the active Supabase schema (migrations 001–003):
     * - Primary key: `(user_id, device_id, activity_date)` with `profile_id = '__account__'`.
     * - Primary path: RPC `merge_watch_activity_batch(p_rows jsonb)` (`GREATEST` merge + future-date guard).
     * - Fallback (only if RPC is missing): direct upsert with `on_conflict=user_id,device_id,activity_date`
     *   and `profile_id = '__account__'`.
     */
    suspend fun upsertWatchActivityBatch(
        items: List<CloudWatchActivityItem>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext Result.success(Unit)
        try {
            val accountMerged = aggregateWatchActivityForAccount(items)
            if (accountMerged.isEmpty()) return@withContext Result.success(Unit)

            // 1. Primary path: idempotent multi-device RPC `merge_watch_activity_batch(p_rows jsonb)`
            val rpcPayload = buildJsonObject {
                put("p_rows", encodeUniformPostgrestBatch(accountMerged, CloudWatchActivityItem.serializer()))
            }
            val rpcRequest = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/rpc/merge_watch_activity_batch")
                    .header("Content-Type", "application/json")
                    .post(rpcPayload.toString().toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(rpcRequest).execute().use { response ->
                val raw = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    return@withContext Result.success(Unit)
                }
                val isRpcMissing = response.code == 404 ||
                    (response.code == 400 && raw.contains("PGRST202"))
                if (!isRpcMissing) {
                    android.util.Log.e("SupabaseRestClient", "RPC merge_watch_activity_batch failed [${response.code}]: $raw")
                    return@withContext Result.failure(IOException("Merge watch_activity RPC failed [${response.code}]: $raw"))
                }
            }

            // 2. Fallback: direct table upsert matching PK (user_id, device_id, activity_date)
            val tableBody = encodeUniformPostgrestBatchString(accountMerged, CloudWatchActivityItem.serializer())
            val req = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/watch_activity?on_conflict=user_id,device_id,activity_date")
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates")
                    .post(tableBody.toRequestBody(jsonMediaType))
            ).build()

            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    android.util.Log.e("SupabaseRestClient", "Upsert watch_activity failed [${response.code}]: $raw")
                    return@withContext Result.failure(IOException("Upsert watch_activity failed [${response.code}]: $raw"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Upsert watch_activity exception", e)
            Result.failure(e)
        }
    }

    /**
     * Merges watch activity rows to match PK `(user_id, device_id, activity_date)` with
     * `profile_id = '__account__'`. Duplicate rows sharing the same `(user, device, profile, date)`
     * are deduplicated by `max` first, while distinct legacy profiles on the same device & date
     * are combined with `max(accountRow, sum(perProfileRows))` so nothing is lost or double-counted.
     */
    private fun aggregateWatchActivityForAccount(
        items: List<CloudWatchActivityItem>
    ): List<CloudWatchActivityItem> {
        val normalized = items.map { item ->
            item.copy(
                deviceId = item.deviceId.trim().ifBlank { com.kuneplay.app.core.streak.DEFAULT_WATCH_DEVICE_ID },
                profileId = item.profileId.trim().ifBlank { com.kuneplay.app.core.streak.ACCOUNT_WATCH_PROFILE_ID },
                watchSeconds = item.watchSeconds.coerceAtLeast(0),
                sessionsCount = item.sessionsCount.coerceAtLeast(0),
            )
        }

        val dedupedPerProfile = normalized
            .groupBy { "${it.userId}::${it.deviceId}::${it.profileId}::${it.activityDate}" }
            .values
            .map { group ->
                val latest = group.maxBy { it.clientUpdatedAtMs }
                latest.copy(
                    watchSeconds = group.maxOf { it.watchSeconds },
                    sessionsCount = group.maxOf { it.sessionsCount },
                    clientUpdatedAtMs = group.maxOf { it.clientUpdatedAtMs },
                )
            }

        return dedupedPerProfile
            .groupBy { "${it.userId}::${it.deviceId}::${it.activityDate}" }
            .values
            .map { group ->
                val accountRows = group.filter { it.profileId == com.kuneplay.app.core.streak.ACCOUNT_WATCH_PROFILE_ID }
                val legacyRows = group.filter { it.profileId != com.kuneplay.app.core.streak.ACCOUNT_WATCH_PROFILE_ID }
                val accountSeconds = accountRows.maxOfOrNull { it.watchSeconds } ?: 0
                val legacySeconds = legacyRows.sumOf { it.watchSeconds.toLong() }
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
                val accountSessions = accountRows.maxOfOrNull { it.sessionsCount } ?: 0
                val legacySessions = legacyRows.sumOf { it.sessionsCount.toLong() }
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
                val latest = group.maxBy { it.clientUpdatedAtMs }
                latest.copy(
                    profileId = com.kuneplay.app.core.streak.ACCOUNT_WATCH_PROFILE_ID,
                    watchSeconds = maxOf(accountSeconds, legacySeconds),
                    sessionsCount = maxOf(accountSessions, legacySessions),
                    clientUpdatedAtMs = group.maxOf { it.clientUpdatedAtMs },
                )
            }
    }

    /**
     * Pulls all watch_activity rows for the account (all profiles and devices combined).
     */
    suspend fun pullWatchActivity(userId: String): Result<List<CloudWatchActivityItem>> = withContext(Dispatchers.IO) {
        try {
            val encodedUserId = URLEncoder.encode(userId, Charsets.UTF_8.name())
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$supabaseUrl/rest/v1/watch_activity?user_id=eq.$encodedUserId&order=activity_date.desc&limit=1000")
                    .get()
            ).build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string() ?: "[]"
                if (!response.isSuccessful) {
                    android.util.Log.e("SupabaseRestClient", "Pull watch_activity failed [${response.code}]: $raw")
                    return@withContext Result.failure(IOException("Pull watch_activity failed [${response.code}]: $raw"))
                }
                val items = json.decodeFromString<List<CloudWatchActivityItem>>(raw)
                Result.success(items)
            }
        } catch (e: Exception) {
            android.util.Log.e("SupabaseRestClient", "Pull watch_activity exception", e)
            Result.failure(e)
        }
    }
}
