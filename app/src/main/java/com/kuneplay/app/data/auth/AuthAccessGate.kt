package com.kuneplay.app.data.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AuthMode {
    UNKNOWN,
    SIGNED_OUT,
    GUEST,
    AUTHENTICATED
}

enum class ProtectedAction(
    val title: String,
    val message: String
) {
    PLAY_VIDEO(
        title = "Masuk untuk Menonton",
        message = "Mode Tamu hanya dapat melihat beranda, pencarian, dan halaman detail. Masuk atau daftar untuk memutar video."
    ),
    PLAY_TRAILER(
        title = "Masuk untuk Memutar Trailer",
        message = "Mode Tamu tidak dapat memutar trailer. Silakan masuk atau daftar terlebih dahulu."
    ),
    DOWNLOAD(
        title = "Masuk untuk Mengunduh",
        message = "Unduhan hanya tersedia untuk pengguna yang sudah masuk."
    ),
    EDIT_WATCHLIST(
        title = "Masuk untuk Mengelola Watchlist",
        message = "Simpan dan sinkronkan daftar tontonan Anda dengan masuk atau membuat akun Kuneplay."
    ),
    EDIT_PLAYLIST(
        title = "Masuk untuk Mengelola Playlist",
        message = "Membuat dan mengubah playlist memerlukan akun Kuneplay."
    ),
    EDIT_PROFILE(
        title = "Masuk untuk Mengelola Profil",
        message = "Mode Tamu tidak dapat mengubah profil. Silakan masuk atau daftar terlebih dahulu."
    ),
    EDIT_SETTINGS(
        title = "Masuk untuk Membuka Pengaturan",
        message = "Pengaturan akun dan aplikasi hanya dapat diubah setelah Anda masuk."
    ),
    MANAGE_PLUGINS(
        title = "Masuk untuk Mengelola Plugin",
        message = "Menambah atau mengubah plugin hanya tersedia setelah Anda masuk."
    ),
    VIEW_LIBRARY(
        title = "Masuk untuk Membuka Pustaka",
        message = "Pustaka, watchlist, riwayat, dan unduhan tersedia setelah Anda masuk."
    ),
    VIEW_DISCOVER(
        title = "Masuk untuk Membuka Jelajah",
        message = "Fitur rekomendasi hanya tersedia untuk pengguna yang sudah masuk."
    ),
    VIEW_PROFILE(
        title = "Masuk ke Akun Kuneplay",
        message = "Kelola profil, pengaturan, dan sinkronisasi lintas perangkat setelah masuk."
    )
}

data class PendingPasswordReset(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresIn: Long = 3600L
)

/**
 * Centralized authorization gate enforcing Guest Mode boundaries across UI, ViewModels,
 * Repositories, Services, and Deep Links.
 */
object AuthAccessGate {
    private val _authMode = MutableStateFlow(AuthMode.UNKNOWN)
    val authMode: StateFlow<AuthMode> = _authMode.asStateFlow()

    private val _pendingPrompt = MutableStateFlow<ProtectedAction?>(null)
    val pendingPrompt: StateFlow<ProtectedAction?> = _pendingPrompt.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    private val _pendingPasswordReset = MutableStateFlow<PendingPasswordReset?>(null)
    val pendingPasswordReset: StateFlow<PendingPasswordReset?> = _pendingPasswordReset.asStateFlow()

    @Volatile
    private var _isGuest: Boolean = false

    fun setAuthMode(mode: AuthMode) {
        _isGuest = (mode == AuthMode.GUEST)
        _authMode.value = mode
        if (mode == AuthMode.AUTHENTICATED) {
            _pendingPrompt.value = null
        }
    }

    fun isGuestMode(): Boolean = _isGuest || _authMode.value == AuthMode.GUEST

    fun isAuthenticated(): Boolean = _authMode.value == AuthMode.AUTHENTICATED

    fun canSyncToCloud(): Boolean = _authMode.value == AuthMode.AUTHENTICATED

    /**
     * Checks whether the caller may perform [action].
     * When the app is in Guest Mode, blocks the action and optionally emits a sign-in prompt.
     */
    fun requireAuthenticated(action: ProtectedAction, showPrompt: Boolean = true): Boolean {
        if (isGuestMode()) {
            if (showPrompt) {
                _pendingPrompt.value = action
            }
            return false
        }
        return true
    }

    /**
     * Strict check requiring an active authenticated session (blocks both Guest and Signed-Out).
     */
    fun isAllowedForStrictAction(action: ProtectedAction, showPrompt: Boolean = true): Boolean {
        if (_authMode.value != AuthMode.AUTHENTICATED) {
            if (showPrompt) {
                _pendingPrompt.value = action
            }
            return false
        }
        return true
    }

    fun notifySignInRequired(action: ProtectedAction) {
        _pendingPrompt.value = action
    }

    fun dismissPrompt() {
        _pendingPrompt.value = null
    }

    fun setStatusBanner(message: String?) {
        _statusBannerMessage.value = message
    }

    fun consumeStatusBanner() {
        _statusBannerMessage.value = null
    }

    fun notifySessionExpired(message: String = "Sesi Anda telah berakhir. Silakan masuk kembali.") {
        setAuthMode(AuthMode.SIGNED_OUT)
        _statusBannerMessage.value = message
    }

    fun setPendingPasswordReset(reset: PendingPasswordReset?) {
        _pendingPasswordReset.value = reset
    }

    fun isRouteAllowedForGuest(route: String?): Boolean {
        if (route.isNullOrBlank()) return true
        val base = route.substringBefore("?").trim().lowercase()
        return base == "home" ||
            base == "search" ||
            base == "details" ||
            base.startsWith("details/")
    }

    fun promptActionForBlockedRoute(route: String?): ProtectedAction {
        val base = route?.substringBefore("?")?.trim()?.lowercase().orEmpty()
        return when {
            base.startsWith("player") -> ProtectedAction.PLAY_VIDEO
            base == "downloads" -> ProtectedAction.DOWNLOAD
            base.startsWith("settings/plugins") -> ProtectedAction.MANAGE_PLUGINS
            base.startsWith("settings") -> ProtectedAction.EDIT_SETTINGS
            base == "profile" -> ProtectedAction.VIEW_PROFILE
            base == "library" -> ProtectedAction.VIEW_LIBRARY
            base == "recommender" -> ProtectedAction.VIEW_DISCOVER
            else -> ProtectedAction.EDIT_SETTINGS
        }
    }
}
