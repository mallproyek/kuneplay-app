package com.kuneplay.app.data.auth

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.sync.supabase.SupabaseAuthClient
import com.kuneplay.app.core.sync.supabase.SupabaseSession
import com.kuneplay.app.core.sync.supabase.SupabaseTokenAuthenticator
import com.kuneplay.app.data.local.AppDatabase
import com.kuneplay.app.data.repository.LibraryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthAccessAndSessionTest {

    private lateinit var database: AppDatabase
    private lateinit var libraryRepository: LibraryRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        libraryRepository = LibraryRepository(
            watchlistDao = database.watchlistDao(),
            playbackHistoryDao = database.playbackHistoryDao()
        )
        AuthAccessGate.setAuthMode(AuthMode.UNKNOWN)
        AuthAccessGate.dismissPrompt()
        AuthAccessGate.consumeStatusBanner()
    }

    @After
    fun tearDown() {
        AuthAccessGate.setAuthMode(AuthMode.UNKNOWN)
        AuthAccessGate.dismissPrompt()
        AuthAccessGate.consumeStatusBanner()
        database.close()
    }

    @Test
    fun guest_cannot_play_video_and_restricted_routes_are_blocked() {
        AuthAccessGate.setAuthMode(AuthMode.GUEST)

        val allowedToPlay = AuthAccessGate.requireAuthenticated(ProtectedAction.PLAY_VIDEO)
        assertFalse(allowedToPlay)
        assertEquals(ProtectedAction.PLAY_VIDEO, AuthAccessGate.pendingPrompt.value)

        assertTrue(AuthAccessGate.isRouteAllowedForGuest("home"))
        assertTrue(AuthAccessGate.isRouteAllowedForGuest("search"))
        assertTrue(AuthAccessGate.isRouteAllowedForGuest("details/550?provider=tmdb"))

        assertFalse(AuthAccessGate.isRouteAllowedForGuest("player/550?provider=tmdb"))
        assertFalse(AuthAccessGate.isRouteAllowedForGuest("library"))
        assertFalse(AuthAccessGate.isRouteAllowedForGuest("downloads"))
        assertFalse(AuthAccessGate.isRouteAllowedForGuest("profile"))
        assertFalse(AuthAccessGate.isRouteAllowedForGuest("settings"))
        assertFalse(AuthAccessGate.isRouteAllowedForGuest("settings/plugins"))
        assertFalse(AuthAccessGate.isRouteAllowedForGuest("recommender"))
        assertEquals(ProtectedAction.PLAY_VIDEO, AuthAccessGate.promptActionForBlockedRoute("player/550"))
        assertFalse(AuthAccessGate.canSyncToCloud())
    }

    @Test
    fun guest_cannot_add_to_watchlist() = runBlocking {
        AuthAccessGate.setAuthMode(AuthMode.GUEST)
        val movie = MediaItem(
            id = "tmdb:550",
            title = "Fight Club",
            url = "",
            posterUrl = null,
            type = MediaType.MOVIE,
            year = 1999,
            provider = "tmdb"
        )

        libraryRepository.setWatchlistStatus(movie, "TO_BE_WATCHED")
        assertEquals(ProtectedAction.EDIT_WATCHLIST, AuthAccessGate.pendingPrompt.value)

        AuthAccessGate.dismissPrompt()
        val toggled = libraryRepository.toggleWatchlist(movie)
        assertFalse(toggled)
        assertEquals(ProtectedAction.EDIT_WATCHLIST, AuthAccessGate.pendingPrompt.value)

        val storedItems = database.watchlistDao().observeWatchlist("default_user").first()
        assertTrue(storedItems.isEmpty())
    }

    @Test
    fun expired_session_triggers_sign_out_with_indonesian_message() = runBlocking {
        val nowMs = System.currentTimeMillis()
        val expiredSession = SupabaseSession(
            accessToken = "expired-access-token",
            refreshToken = "invalid-refresh-token",
            expiresIn = 3600L,
            expiresAtMs = nowMs - 60_000L,
            userId = "user-123",
            email = "pengguna@contoh.id",
            displayName = "Pengguna",
            avatarUrl = null
        )
        assertTrue(expiredSession.isExpired(nowMs = nowMs))

        val failingClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(401)
                    .message("Unauthorized")
                    .body(
                        """{"error":"invalid_grant","error_description":"Invalid Refresh Token: Refresh Token Not Found"}"""
                            .toResponseBody("application/json".toMediaType())
                    )
                    .build()
            }
            .build()

        val authClient = SupabaseAuthClient(
            supabaseUrl = "https://example.supabase.co",
            anonKey = "test-anon-key",
            httpClient = failingClient
        )

        var sessionExpiredCalled = false
        val authenticator = SupabaseTokenAuthenticator(
            authClient = authClient,
            sessionProvider = { expiredSession },
            onSessionRefreshed = {},
            onSessionExpired = {
                sessionExpiredCalled = true
                AuthAccessGate.notifySessionExpired()
            }
        )

        AuthAccessGate.setAuthMode(AuthMode.AUTHENTICATED)
        val token = authenticator.getValidAccessToken()

        assertNull(token)
        assertTrue(sessionExpiredCalled)
        assertEquals(AuthMode.SIGNED_OUT, AuthAccessGate.authMode.value)
        assertEquals(
            "Sesi Anda telah berakhir. Silakan masuk kembali.",
            AuthAccessGate.statusBannerMessage.value
        )
    }
}
