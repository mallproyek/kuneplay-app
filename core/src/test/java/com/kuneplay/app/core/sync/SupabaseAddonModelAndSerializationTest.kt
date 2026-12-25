package com.kuneplay.app.core.sync

import com.kuneplay.app.core.sync.supabase.CloudPlaybackItem
import com.kuneplay.app.core.sync.supabase.CloudPlaylist
import com.kuneplay.app.core.sync.supabase.CloudSyncBundle
import com.kuneplay.app.core.sync.supabase.CloudUserAddon
import com.kuneplay.app.core.sync.supabase.CloudUserProfile
import com.kuneplay.app.core.sync.supabase.CloudWatchlistItem
import com.kuneplay.app.core.sync.supabase.SupabaseAuthClient
import com.kuneplay.app.core.sync.supabase.SupabaseRestClient
import com.kuneplay.app.core.sync.supabase.SupabaseSession
import com.kuneplay.app.core.sync.supabase.SupabaseTokenAuthenticator
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okio.Buffer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class SupabaseAddonModelAndSerializationTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Test
    fun testCloudUserAddonSerializationRoundTrip() {
        val addon = CloudUserAddon(
            userId = "user_abc_123",
            manifestUrl = "https://torrentio.strem.fun/manifest.json",
            addonType = "stremio",
            name = "Torrentio",
            isDeleted = false,
            clientUpdatedAtMs = 1700000000000L,
            updatedAt = "2026-11-09T12:00:00Z"
        )

        val serialized = json.encodeToString(addon)
        assertTrue(serialized.contains("\"user_id\":\"user_abc_123\""))
        assertTrue(serialized.contains("\"manifest_url\":\"https://torrentio.strem.fun/manifest.json\""))
        assertTrue(serialized.contains("\"addon_type\":\"stremio\""))
        assertTrue(serialized.contains("\"name\":\"Torrentio\""))
        assertTrue(serialized.contains("\"is_deleted\":false"))

        val deserialized = json.decodeFromString<CloudUserAddon>(serialized)
        assertEquals(addon.userId, deserialized.userId)
        assertEquals(addon.manifestUrl, deserialized.manifestUrl)
        assertEquals(addon.addonType, deserialized.addonType)
        assertEquals(addon.name, deserialized.name)
        assertFalse(deserialized.isDeleted)
        assertEquals(1700000000000L, deserialized.clientUpdatedAtMs)
        assertEquals("2026-11-09T12:00:00Z", deserialized.updatedAt)
    }

    @Test
    fun testCloudUserAddonDeduplicationKeepsLatest() {
        val oldItem = CloudUserAddon(
            userId = "user_1",
            manifestUrl = "https://example.com/manifest.json",
            addonType = "stremio",
            name = "Old Name",
            isDeleted = false,
            clientUpdatedAtMs = 1000L
        )
        val newItem = CloudUserAddon(
            userId = "user_1",
            manifestUrl = "https://example.com/manifest.json",
            addonType = "stremio",
            name = "New Name",
            isDeleted = false,
            clientUpdatedAtMs = 5000L
        )
        val deletedItem = CloudUserAddon(
            userId = "user_1",
            manifestUrl = "https://example.com/manifest.json",
            addonType = "stremio",
            name = "New Name",
            isDeleted = true,
            clientUpdatedAtMs = 10000L
        )

        val list = listOf(oldItem, newItem, deletedItem)
        val deduped = list
            .groupBy { "${it.userId}::${it.manifestUrl}" }
            .mapValues { (_, group) ->
                group.maxByOrNull { it.clientUpdatedAtMs }!!
            }
            .values
            .toList()

        assertEquals(1, deduped.size)
        assertEquals(10000L, deduped[0].clientUpdatedAtMs)
        assertTrue(deduped[0].isDeleted)
    }

    @Test
    fun testJsRepoTypeSerialization() {
        val repo = CloudUserAddon(
            userId = "user_999",
            manifestUrl = "https://raw.githubusercontent.com/org/repo/main/manifest.json",
            addonType = "js_repo",
            name = null,
            isDeleted = false,
            clientUpdatedAtMs = 2000L
        )

        val serialized = json.encodeToString(repo)
        assertTrue(serialized.contains("\"addon_type\":\"js_repo\""))

        val deserialized = json.decodeFromString<CloudUserAddon>(serialized)
        assertEquals("js_repo", deserialized.addonType)
        assertNull(deserialized.name)
    }

    @Test
    fun testCloudPlaylistDecodesBothStringAndRawJsonArray() {
        val directTableJson = """
            {
              "user_id": "u1",
              "profile_id": "default_user",
              "playlist_id": "pl_1",
              "title": "Favorites",
              "is_system": true,
              "items_json": "[{\"mediaId\":\"tt0133093\"}]",
              "created_at_ms": 1000,
              "last_played_at_ms": 2000,
              "is_deleted": false,
              "client_updated_at_ms": 3000
            }
        """.trimIndent()
        val fromTable = json.decodeFromString<CloudPlaylist>(directTableJson)
        assertTrue(fromTable.itemsJson.contains("tt0133093"))

        val rpcJsonbPayload = """
            {
              "user_id": "u1",
              "profile_id": "default_user",
              "playlist_id": "pl_1",
              "title": "Favorites",
              "is_system": true,
              "items_json": [{"mediaId":"tt0133093"}],
              "created_at_ms": 1000,
              "last_played_at_ms": 2000,
              "is_deleted": false,
              "client_updated_at_ms": 3000
            }
        """.trimIndent()
        val fromRpc = json.decodeFromString<CloudPlaylist>(rpcJsonbPayload)
        assertTrue(fromRpc.itemsJson.startsWith("["))
        assertTrue(fromRpc.itemsJson.contains("tt0133093"))
    }

    @Test
    fun testCloudSyncBundleDecodesFromRpcPayload() {
        val bundleJson = """
            {
              "profiles": [
                {
                  "profile_id": "default_user",
                  "user_id": "u1",
                  "name": "Primary",
                  "profile_type": "ADMIN",
                  "avatar_id": "avatar_1",
                  "is_deleted": false,
                  "client_updated_at_ms": 1234
                }
              ],
              "settings": {
                "user_id": "u1",
                "settings_json": {
                  "ui_blur_enabled": { "val": "true", "ts": 1234 }
                },
                "schema_version": 1
              },
              "addons": [],
              "playback": [],
              "watchlist": [],
              "playlists": [
                {
                  "user_id": "u1",
                  "profile_id": "default_user",
                  "playlist_id": "pl_mix",
                  "title": "Watch Later",
                  "is_system": false,
                  "items_json": [{"mediaId":"123"}],
                  "created_at_ms": 100,
                  "last_played_at_ms": 200,
                  "is_deleted": false,
                  "client_updated_at_ms": 300
                }
              ]
            }
        """.trimIndent()

        val bundle = json.decodeFromString<CloudSyncBundle>(bundleJson)
        assertEquals(1, bundle.profiles.size)
        assertEquals("Primary", bundle.profiles[0].name)
        assertEquals("true", bundle.settings?.settingsJson?.get("ui_blur_enabled")?.value)
        assertEquals(1, bundle.playlists.size)
        assertTrue(bundle.playlists[0].itemsJson.contains("123"))
    }

    @Test
    fun testTokenAuthenticatorSingleflightPersistsRotatedTokenBeforeWaitersReturn() = runBlocking {
        val refreshCount = AtomicInteger(0)
        val expiredCallbacks = AtomicInteger(0)
        val persistedSession = AtomicReference(
            SupabaseSession(
                accessToken = "old_access",
                refreshToken = "old_refresh",
                expiresIn = 3600,
                expiresAtMs = System.currentTimeMillis() - 60_000L,
                userId = "u1",
                email = "user@example.com",
                displayName = null,
                avatarUrl = null
            )
        )

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                refreshCount.incrementAndGet()
                Thread.sleep(60)
                val bodyJson = """
                    {
                      "access_token": "rotated_access_1",
                      "refresh_token": "rotated_refresh_1",
                      "expires_in": 3600,
                      "user": { "id": "u1", "email": "user@example.com" }
                    }
                """.trimIndent()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val authClient = SupabaseAuthClient("https://example.supabase.co", "anon", mockHttp)
        val authenticator = SupabaseTokenAuthenticator(
            authClient = authClient,
            sessionProvider = { persistedSession.get() },
            onSessionRefreshed = { updated -> persistedSession.set(updated) },
            onSessionExpired = { expiredCallbacks.incrementAndGet() }
        )

        val tokens = listOf(
            async { authenticator.getValidAccessToken() },
            async { authenticator.getValidAccessToken() }
        ).awaitAll()

        assertEquals(listOf("rotated_access_1", "rotated_access_1"), tokens)
        assertEquals(1, refreshCount.get())
        assertEquals("rotated_refresh_1", persistedSession.get().refreshToken)
        assertEquals(0, expiredCallbacks.get())
    }

    @Test
    fun testTokenAuthenticatorPreservesSessionOnTransient503Error() = runBlocking {
        val expiredCallbacks = AtomicInteger(0)
        val initialSession = SupabaseSession(
            accessToken = "old_access",
            refreshToken = "valid_refresh",
            expiresIn = 3600,
            expiresAtMs = System.currentTimeMillis() - 60_000L,
            userId = "u1",
            email = "user@example.com",
            displayName = null,
            avatarUrl = null
        )

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(503)
                    .message("Service Unavailable")
                    .body("{\"error\":\"overloaded\"}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val authClient = SupabaseAuthClient("https://example.supabase.co", "anon", mockHttp)
        val authenticator = SupabaseTokenAuthenticator(
            authClient = authClient,
            sessionProvider = { initialSession },
            onSessionRefreshed = {},
            onSessionExpired = { expiredCallbacks.incrementAndGet() }
        )

        val token = authenticator.getValidAccessToken()
        assertNull(token)
        assertEquals(0, expiredCallbacks.get())
    }

    @Test
    fun testAllPostgrestBatchUpsertsEmitUniformKeysWithoutUpdatedAtPreventingPgrst102() = runBlocking {
        val capturedBodies = mutableMapOf<String, String>()
        val validSession = SupabaseSession(
            accessToken = "valid_access",
            refreshToken = "valid_refresh",
            expiresIn = 3600,
            expiresAtMs = System.currentTimeMillis() + 3600_000L,
            userId = "user_1",
            email = "user@example.com",
            displayName = "Test",
            avatarUrl = null
        )

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val sink = Buffer()
                req.body?.writeTo(sink)
                val bodyStr = sink.readUtf8()
                if (path.contains("/rpc/upsert_")) {
                    return@addInterceptor Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body("{}".toResponseBody("application/json".toMediaType()))
                        .build()
                }
                capturedBodies[path] = bodyStr
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(201)
                    .message("Created")
                    .body("[]".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val authClient = SupabaseAuthClient("https://example.supabase.co", "anon", mockHttp)
        val authenticator = SupabaseTokenAuthenticator(
            authClient = authClient,
            sessionProvider = { validSession },
            onSessionRefreshed = {},
            onSessionExpired = {}
        )
        val restClient = SupabaseRestClient(
            supabaseUrl = "https://example.supabase.co",
            anonKey = "anon",
            tokenAuthenticator = authenticator,
            baseClient = mockHttp
        )

        assertTrue(
            restClient.upsertProfilesBatch(
                listOf(
                    CloudUserProfile(
                        profileId = "default_user",
                        userId = "user_1",
                        name = "Primary",
                        profileType = "ADMIN",
                        customAvatarUrl = "https://example.com/photo.jpg",
                        pinHash = null,
                        updatedAt = "2026-12-06T00:00:00Z"
                    ),
                    CloudUserProfile(
                        profileId = "prof_2",
                        userId = "user_1",
                        name = "Kids",
                        profileType = "KIDS",
                        customAvatarUrl = null,
                        pinHash = "sha256_pin",
                        pinSalt = "salt_1",
                        updatedAt = null
                    )
                )
            ).isSuccess
        )

        assertTrue(
            restClient.upsertWatchlistBatch(
                listOf(
                    CloudWatchlistItem(
                        userId = "user_1",
                        profileId = "default_user",
                        mediaId = "tt1",
                        title = "Movie With Metadata",
                        posterUrl = "https://img/p.jpg",
                        backdropUrl = "https://img/b.jpg",
                        rating = 8.5,
                        releaseYear = 2024,
                        updatedAt = "2026-12-06T00:00:00Z"
                    ),
                    CloudWatchlistItem(
                        userId = "user_1",
                        profileId = "prof_2",
                        mediaId = "tt2",
                        title = "Movie Minimal",
                        posterUrl = null,
                        backdropUrl = null,
                        rating = null,
                        releaseYear = null,
                        updatedAt = null
                    )
                )
            ).isSuccess
        )

        assertTrue(
            restClient.upsertPlaybackBatch(
                listOf(
                    CloudPlaybackItem(
                        userId = "user_1",
                        mediaId = "tt1",
                        title = "Movie",
                        mediaType = "MOVIE",
                        updatedAt = "2026-12-06T00:00:00Z"
                    ),
                    CloudPlaybackItem(
                        userId = "user_1",
                        mediaId = "tt2::s1_e1",
                        title = "Series",
                        episodeTitle = "Pilot",
                        seasonNumber = 1,
                        episodeNumber = 1,
                        posterUrl = "https://img/p.jpg",
                        backdropUrl = "https://img/b.jpg",
                        mediaType = "TV_SERIES",
                        episodeData = "{\"ep\":1}",
                        updatedAt = null
                    )
                )
            ).isSuccess
        )

        assertTrue(
            restClient.upsertPlaylistsBatch(
                listOf(
                    CloudPlaylist(userId = "user_1", playlistId = "pl_1", title = "A", updatedAt = "2026-12-06T00:00:00Z"),
                    CloudPlaylist(userId = "user_1", playlistId = "pl_2", title = "B", updatedAt = null)
                )
            ).isSuccess
        )

        assertTrue(
            restClient.upsertAddonsBatch(
                listOf(
                    CloudUserAddon(userId = "user_1", manifestUrl = "https://a.com/manifest.json", addonType = "stremio", name = "Addon A", updatedAt = "2026-12-06T00:00:00Z"),
                    CloudUserAddon(userId = "user_1", manifestUrl = "https://b.com/repo.json", addonType = "js_repo", name = null, updatedAt = null)
                )
            ).isSuccess
        )

        listOf(
            "/rest/v1/profiles",
            "/rest/v1/watchlist",
            "/rest/v1/playback_history",
            "/rest/v1/user_playlists",
            "/rest/v1/user_addons"
        ).forEach { endpoint ->
            val raw = capturedBodies[endpoint] ?: error("Missing captured payload for $endpoint")
            val array = json.parseToJsonElement(raw).jsonArray
            assertEquals("Expected 2 rows for $endpoint", 2, array.size)
            val firstKeys = array[0].jsonObject.keys
            val secondKeys = array[1].jsonObject.keys
            assertEquals("Key mismatch would trigger PGRST102 for $endpoint", firstKeys, secondKeys)
            assertFalse("Server-managed updated_at must not be sent for $endpoint", firstKeys.contains("updated_at"))
        }

        val profilesArray = json.parseToJsonElement(capturedBodies.getValue("/rest/v1/profiles")).jsonArray
        assertEquals(JsonNull, profilesArray[0].jsonObject["pin_hash"])
        assertEquals(JsonNull, profilesArray[1].jsonObject["custom_avatar_url"])
    }

    @Test
    fun `upsertProfilesBatch strips equipped_cosmetics and retries cleanly on PGRST204`() = runBlocking {
        val validSession = SupabaseSession(
            accessToken = "valid_access",
            refreshToken = "valid_refresh",
            expiresIn = 3600,
            expiresAtMs = System.currentTimeMillis() + 3600_000L,
            userId = "user_1",
            email = "user@example.com",
            displayName = "Test",
            avatarUrl = null
        )
        val attempts = AtomicInteger(0)
        val capturedPayloads = mutableListOf<String>()

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val sink = Buffer()
                req.body?.writeTo(sink)
                val bodyStr = sink.readUtf8()
                capturedPayloads.add(bodyStr)
                val attempt = attempts.incrementAndGet()
                if (attempt == 1) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(400)
                        .message("Bad Request")
                        .body(
                            "{\"code\":\"PGRST204\",\"message\":\"Could not find the 'equipped_cosmetics' column of 'profiles' in the schema cache\"}"
                                .toResponseBody("application/json".toMediaType())
                        )
                        .build()
                } else {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(201)
                        .message("Created")
                        .body("[]".toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
            .build()

        val authClient = SupabaseAuthClient("https://example.supabase.co", "anon", mockHttp)
        val authenticator = SupabaseTokenAuthenticator(
            authClient = authClient,
            sessionProvider = { validSession },
            onSessionRefreshed = {},
            onSessionExpired = {}
        )
        val restClient = SupabaseRestClient(
            supabaseUrl = "https://example.supabase.co",
            anonKey = "anon",
            tokenAuthenticator = authenticator,
            baseClient = mockHttp
        )

        val result = restClient.upsertProfilesBatch(
            listOf(
                CloudUserProfile(
                    profileId = "default_user",
                    userId = "user_1",
                    name = "Primary",
                    profileType = "ADMIN",
                    equippedCosmetics = mapOf("pixel_banner" to "pixel.neon_skyline")
                )
            )
        )
        assertTrue(result.isSuccess)
        assertEquals(2, attempts.get())
        assertTrue(capturedPayloads[0].contains("equipped_cosmetics"))
        assertFalse(capturedPayloads[1].contains("equipped_cosmetics"))
    }

    @Test
    fun `pullSyncBundle marks omitted equipped_cosmetics as absent and explicit field as present`() = runBlocking {
        val validSession = SupabaseSession(
            accessToken = "valid_access",
            refreshToken = "valid_refresh",
            expiresIn = 3600,
            expiresAtMs = System.currentTimeMillis() + 3600_000L,
            userId = "user_1",
            email = "user@example.com",
            displayName = "Test",
            avatarUrl = null
        )
        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val body = """
                    {
                      "profiles": [
                        {
                          "profile_id": "default_user",
                          "user_id": "user_1",
                          "name": "LegacyRpcRow",
                          "profile_type": "ADMIN",
                          "avatar_id": "default1"
                        },
                        {
                          "profile_id": "guest_1",
                          "user_id": "user_1",
                          "name": "ExplicitEmptyRow",
                          "profile_type": "STANDARD",
                          "avatar_id": "default2",
                          "equipped_cosmetics": {}
                        }
                      ],
                      "addons": [],
                      "playback": [],
                      "watchlist": [],
                      "playlists": []
                    }
                """.trimIndent()
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val authClient = SupabaseAuthClient("https://example.supabase.co", "anon", mockHttp)
        val authenticator = SupabaseTokenAuthenticator(
            authClient = authClient,
            sessionProvider = { validSession },
            onSessionRefreshed = {},
            onSessionExpired = {}
        )
        val restClient = SupabaseRestClient(
            supabaseUrl = "https://example.supabase.co",
            anonKey = "anon",
            tokenAuthenticator = authenticator,
            baseClient = mockHttp
        )

        val res = restClient.pullSyncBundle()
        assertTrue(res.isSuccess)
        val profiles = res.getOrNull()?.profiles.orEmpty()
        assertEquals(2, profiles.size)
        assertFalse(profiles[0].hasRemoteEquippedCosmetics)
        assertTrue(profiles[1].hasRemoteEquippedCosmetics)
    }
}
