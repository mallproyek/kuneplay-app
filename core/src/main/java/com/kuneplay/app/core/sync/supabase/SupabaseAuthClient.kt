package com.kuneplay.app.core.sync.supabase

import com.kuneplay.app.core.BuildConfig
import com.kuneplay.app.core.network.DohDns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class SupabaseAuthClient(
    private val supabaseUrl: String = BuildConfig.SUPABASE_URL.trimEnd('/'),
    private val anonKey: String = BuildConfig.SUPABASE_ANON_KEY,
    private val httpClient: OkHttpClient = DohDns.createOkHttpClient()
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    var serverClockSkewMs: Long = 0L
        private set

    fun isConfigured(): Boolean = supabaseUrl.isNotBlank() && anonKey.isNotBlank()

    suspend fun signInWithGoogleIdToken(idToken: String, nonce: String? = null): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi Supabase belum dikonfigurasi."))
        }
        val cleanToken = idToken.trim()
        if (cleanToken.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Token ID Google kosong. Silakan coba masuk kembali."))
        }
        try {
            val cleanNonce = nonce?.trim()?.takeIf { it.isNotEmpty() }
            val payload = buildJsonObject {
                put("provider", "google")
                put("id_token", cleanToken)
                if (cleanNonce != null) {
                    put("nonce", cleanNonce)
                }
            }.toString()
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/token?grant_type=id_token")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException(mapGoogleIdTokenErrorToIndonesian(response.code, raw))
                    )
                }
                val tokenResp = json.decodeFromString<SupabaseAuthTokenResponse>(raw)
                val session = mapToSession(tokenResp)
                Result.success(session)
            }
        } catch (e: Exception) {
            Result.failure(IOException(mapNetworkErrorToIndonesian(e)))
        }
    }

    suspend fun refreshSession(refreshToken: String): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi Supabase belum dikonfigurasi."))
        }
        try {
            val reqBody = SupabaseRefreshTokenRequest(refreshToken = refreshToken)
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/token?grant_type=refresh_token")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                if (!response.isSuccessful) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Session refresh failed [HTTP ${response.code}]: $err"))
                }
                val raw = response.body?.string() ?: ""
                val tokenResp = json.decodeFromString<SupabaseAuthTokenResponse>(raw)
                val session = mapToSession(tokenResp)
                Result.success(session)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut(accessToken: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi Supabase belum dikonfigurasi."))
        }
        try {
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/logout")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $accessToken")
                .post("{}".toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                if (!response.isSuccessful && response.code != 401 && response.code != 404) {
                    val err = response.body?.string() ?: ""
                    return@withContext Result.failure(IOException("Sign out failed [HTTP ${response.code}]: $err"))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signInWithEmailPassword(email: String, password: String): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi Supabase belum dikonfigurasi."))
        }
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("Masukkan alamat email yang valid."))
        }
        if (password.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Kata sandi tidak boleh kosong."))
        }
        try {
            val reqBody = SupabaseEmailAuthRequest(email = cleanEmail, password = password)
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/token?grant_type=password")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException(mapErrorToIndonesian(response.code, raw, "Gagal masuk. Periksa email dan kata sandi Anda."))
                    )
                }
                val tokenResp = json.decodeFromString<SupabaseAuthTokenResponse>(raw)
                Result.success(mapToSession(tokenResp))
            }
        } catch (e: Exception) {
            Result.failure(IOException(mapNetworkErrorToIndonesian(e)))
        }
    }

    suspend fun signUpWithEmailPassword(
        email: String,
        password: String,
        displayName: String? = null
    ): Result<SupabaseSignUpResult> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi Supabase belum dikonfigurasi."))
        }
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("Masukkan alamat email yang valid."))
        }
        if (password.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("Kata sandi minimal 6 karakter."))
        }
        try {
            val cleanName = displayName?.trim()?.takeIf { it.isNotBlank() }
            val reqBody = SupabaseEmailAuthRequest(
                email = cleanEmail,
                password = password,
                data = cleanName?.let { mapOf("full_name" to it) }
            )
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/signup")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException(mapErrorToIndonesian(response.code, raw, "Gagal mendaftar akun baru."))
                    )
                }
                // Supabase returns access_token immediately if email confirmation is disabled,
                // otherwise returns the user object without access_token.
                val hasToken = raw.contains("\"access_token\"")
                if (hasToken) {
                    val tokenResp = runCatching { json.decodeFromString<SupabaseAuthTokenResponse>(raw) }.getOrNull()
                    if (tokenResp != null && tokenResp.accessToken.isNotBlank()) {
                        return@withContext Result.success(SupabaseSignUpResult.Authenticated(mapToSession(tokenResp)))
                    }
                }
                Result.success(SupabaseSignUpResult.ConfirmationRequired(cleanEmail))
            }
        } catch (e: Exception) {
            Result.failure(IOException(mapNetworkErrorToIndonesian(e)))
        }
    }

    suspend fun requestPasswordReset(
        email: String,
        redirectTo: String = PASSWORD_RESET_REDIRECT_URI
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi Supabase belum dikonfigurasi."))
        }
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return@withContext Result.failure(IllegalArgumentException("Masukkan alamat email yang valid."))
        }
        try {
            val encodedRedirect = java.net.URLEncoder.encode(redirectTo, "UTF-8")
            val reqBody = SupabaseRecoverPasswordRequest(email = cleanEmail)
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/recover?redirect_to=$encodedRedirect")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException(mapErrorToIndonesian(response.code, raw, "Gagal mengirim tautan reset kata sandi."))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(IOException(mapNetworkErrorToIndonesian(e)))
        }
    }

    suspend fun updatePassword(accessToken: String, newPassword: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi Supabase belum dikonfigurasi."))
        }
        if (accessToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Sesi pemulihan tidak valid. Silakan minta tautan baru."))
        }
        if (newPassword.length < 6) {
            return@withContext Result.failure(IllegalArgumentException("Kata sandi baru minimal 6 karakter."))
        }
        try {
            val reqBody = SupabaseUpdatePasswordRequest(password = newPassword)
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/user")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $accessToken")
                .header("Content-Type", "application/json")
                .put(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException(mapErrorToIndonesian(response.code, raw, "Gagal memperbarui kata sandi."))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(IOException(mapNetworkErrorToIndonesian(e)))
        }
    }

    suspend fun getUserByAccessToken(accessToken: String): Result<SupabaseAuthUserResponse> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi Supabase belum dikonfigurasi."))
        }
        if (accessToken.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Token akses kosong."))
        }
        try {
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/user")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException(mapErrorToIndonesian(response.code, raw, "Sesi tidak valid atau sudah berakhir."))
                    )
                }
                Result.success(json.decodeFromString<SupabaseAuthUserResponse>(raw))
            }
        } catch (e: Exception) {
            Result.failure(IOException(mapNetworkErrorToIndonesian(e)))
        }
    }

    suspend fun verifyRecoveryTokenHash(tokenHash: String): Result<SupabaseSession> = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext Result.failure(IllegalStateException("Sinkronisasi Supabase belum dikonfigurasi."))
        }
        if (tokenHash.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Token pemulihan tidak valid."))
        }
        try {
            val reqBody = SupabaseVerifyTokenHashRequest(tokenHash = tokenHash, type = "recovery")
            val request = Request.Builder()
                .url("$supabaseUrl/auth/v1/verify")
                .header("apikey", anonKey)
                .header("Content-Type", "application/json")
                .post(json.encodeToString(reqBody).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { response ->
                updateClockSkew(response.header("Date"))
                val raw = response.body?.string() ?: ""
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException(mapErrorToIndonesian(response.code, raw, "Tautan pemulihan tidak valid atau sudah kedaluwarsa."))
                    )
                }
                val tokenResp = json.decodeFromString<SupabaseAuthTokenResponse>(raw)
                Result.success(mapToSession(tokenResp))
            }
        } catch (e: Exception) {
            Result.failure(IOException(mapNetworkErrorToIndonesian(e)))
        }
    }

    private fun mapToSession(resp: SupabaseAuthTokenResponse): SupabaseSession {
        val user = resp.user
        val meta = user?.userMetadata
        val displayName = meta?.get("full_name")?.jsonPrimitive?.content
            ?: meta?.get("name")?.jsonPrimitive?.content
            ?: user?.email?.substringBefore("@")
        val avatarUrl = meta?.get("avatar_url")?.jsonPrimitive?.content
            ?: meta?.get("picture")?.jsonPrimitive?.content
        val now = System.currentTimeMillis()
        val expiresAtMs = now + (resp.expiresIn * 1000L)

        return SupabaseSession(
            accessToken = resp.accessToken,
            refreshToken = resp.refreshToken,
            expiresIn = resp.expiresIn,
            expiresAtMs = expiresAtMs,
            userId = user?.id ?: "",
            email = user?.email,
            displayName = displayName,
            avatarUrl = avatarUrl
        )
    }

    private fun mapErrorToIndonesian(code: Int, rawBody: String, fallback: String): String {
        val lower = rawBody.lowercase(Locale.ROOT)
        return when {
            lower.contains("invalid login credentials") || lower.contains("invalid_grant") ->
                "Email atau kata sandi salah."
            lower.contains("email not confirmed") ->
                "Email belum dikonfirmasi. Silakan periksa kotak masuk atau folder spam Anda."
            lower.contains("user already registered") || lower.contains("already been registered") ->
                "Email ini sudah terdaftar. Silakan masuk atau gunakan Lupa Kata Sandi."
            lower.contains("password should be at least") || lower.contains("weak_password") ->
                "Kata sandi terlalu lemah. Gunakan minimal 6 karakter."
            lower.contains("rate limit") || code == 429 ->
                "Terlalu banyak percobaan. Tunggu beberapa saat lalu coba lagi."
            lower.contains("expired") || lower.contains("otp_expired") ->
                "Tautan atau sesi telah kedaluwarsa. Silakan ulangi proses."
            lower.contains("invalid email") || lower.contains("unable to validate email") ->
                "Format alamat email tidak valid."
            code == 401 ->
                "Sesi Anda tidak valid atau telah berakhir. Silakan masuk kembali."
            code >= 500 ->
                "Server autentikasi sedang bermasalah. Coba beberapa saat lagi."
            else -> fallback
        }
    }

    private fun mapGoogleIdTokenErrorToIndonesian(code: Int, rawBody: String): String {
        val lower = rawBody.lowercase(Locale.ROOT)
        return when {
            lower.contains("provider is not enabled") || lower.contains("unsupported provider") ->
                "Login Google belum diaktifkan di Supabase Auth."
            lower.contains("unacceptable audience") || lower.contains("invalid audience") || lower.contains("aud") ->
                "Token ID Google ditolak: periksa kecocokan GOOGLE_WEB_CLIENT_ID dengan Client ID Google di Supabase."
            lower.contains("nonce") ->
                "Verifikasi keamanan (nonce) login Google gagal. Silakan coba masuk kembali."
            lower.contains("rate limit") || code == 429 ->
                "Terlalu banyak percobaan login. Tunggu beberapa saat lalu coba lagi."
            lower.contains("bad_id_token") || lower.contains("invalid id_token") || lower.contains("invalid jwt") ->
                "Token ID Google tidak valid atau sudah kedaluwarsa. Silakan coba lagi."
            code == 401 || code == 403 ->
                "Autentikasi Google ditolak oleh server. Pastikan konfigurasi OAuth dan Supabase sudah sesuai."
            code >= 500 ->
                "Server autentikasi sedang bermasalah. Coba beberapa saat lagi."
            else -> "Gagal masuk dengan Google [HTTP $code]. Silakan coba lagi."
        }
    }

    private fun mapNetworkErrorToIndonesian(e: Exception): String {
        return when (e) {
            is java.net.UnknownHostException,
            is java.net.ConnectException,
            is java.net.SocketTimeoutException -> "Tidak dapat terhubung ke server. Periksa koneksi internet Anda."
            else -> e.message?.takeIf { it.isNotBlank() } ?: "Terjadi kesalahan saat menghubungi server."
        }
    }

    private fun updateClockSkew(dateHeader: String?) {
        if (dateHeader.isNullOrBlank()) return
        try {
            val serverZdt = ZonedDateTime.parse(dateHeader, DateTimeFormatter.RFC_1123_DATE_TIME)
            val serverMillis = serverZdt.toInstant().toEpochMilli()
            serverClockSkewMs = serverMillis - System.currentTimeMillis()
        } catch (_: Exception) {
            // Ignore clock skew parse failure, fallback to 0
        }
    }

    companion object {
        const val PASSWORD_RESET_REDIRECT_URI = "kuneplay://auth/reset-password"
    }
}
