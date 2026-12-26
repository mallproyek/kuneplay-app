package com.kuneplay.app.core.telemetry

import com.kuneplay.app.core.BuildConfig
import com.kuneplay.app.core.gifts.SupporterConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

enum class FeedbackKind(val wireName: String) {
    BUG("bug"),
    FEATURE("feature"),
    TICKET("ticket"),
}

@Serializable
data class FeedbackSubmitRequest(
    val kind: String,
    val title: String,
    val body: String,
    @SerialName("steps_to_reproduce") val stepsToReproduce: String? = null,
    @SerialName("contact_handle") val contactHandle: String? = null,
    val platform: String = "mobile",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("version_code") val versionCode: Int? = null,
    @SerialName("device_model") val deviceModel: String = "",
    @SerialName("android_sdk") val androidSdk: Int? = null,
    @SerialName("active_plugins") val activePlugins: List<String> = emptyList(),
    val breadcrumbs: List<String> = emptyList(),
    @SerialName("install_hash") val installHash: String = "",
)

@Serializable
data class FeedbackSubmitResponse(
    val ok: Boolean = false,
    val id: String = "",
    @SerialName("short_code") val shortCode: String = "",
    val kind: String = "",
    val status: String = "open",
    @SerialName("linked_to_account") val linkedToAccount: Boolean = false,
    val error: String? = null,
)

@Serializable
data class TicketReplyItem(
    val id: String = "",
    @SerialName("item_id") val itemId: String = "",
    @SerialName("sender_role") val senderRole: String = "admin",
    @SerialName("sender_label") val senderLabel: String = "Dukungan Kuneplay",
    val message: String = "",
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
data class UserSupportTicket(
    val id: String = "",
    @SerialName("short_code") val shortCode: String = "",
    val kind: String = "ticket",
    val status: String = "open",
    val title: String = "",
    val body: String = "",
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val replies: List<TicketReplyItem> = emptyList(),
)

@Serializable
private data class MyTicketsEnvelope(
    val ok: Boolean = false,
    val items: List<UserSupportTicket> = emptyList(),
    val error: String? = null,
)

@Serializable
private data class TicketReplyRequest(val message: String)

@Serializable
private data class TicketReplyEnvelope(
    val ok: Boolean = false,
    val reply: TicketReplyItem? = null,
    val error: String? = null,
)

@Serializable
private data class EcosystemConfigEnvelope(
    val links: EcosystemLinksNode? = null,
    val community: EcosystemCommunityNode? = null,
)

@Serializable
private data class EcosystemLinksNode(
    val discord: String? = null,
    val telegram: String? = null,
    val x: String? = null,
    val website: String? = null,
    @SerialName("github_profile") val githubProfile: String? = null,
)

@Serializable
private data class EcosystemCommunityNode(
    val discord: String? = null,
    val telegram: String? = null,
    @SerialName("bug_report_url") val bugReportUrl: String? = null,
    @SerialName("feature_request_url") val featureRequestUrl: String? = null,
)

data class EcosystemLinks(
    val discord: String = DEFAULT_DISCORD_URL,
    val telegram: String = DEFAULT_TELEGRAM_URL,
    val githubIssues: String = DEFAULT_GITHUB_ISSUES_URL,
    val website: String = DEFAULT_WEBSITE_URL,
) {
    companion object {
        const val DEFAULT_DISCORD_URL = ""
        const val DEFAULT_TELEGRAM_URL = ""
        const val DEFAULT_GITHUB_ISSUES_URL = ""
        const val DEFAULT_WEBSITE_URL = ""
    }
}

/**
 * HTTP client for optional Kuneplay telemetry, feedback, 2-way tickets, and ecosystem config.
 * Disabled by default until a self-hosted endpoint is supplied via BuildConfig.
 */
object FeedbackHubClient {
    const val ENABLED: Boolean = false
    val WORKER_BASE_URL: String = BuildConfig.FEEDBACK_WORKER_BASE_URL
        .ifBlank { BuildConfig.GIFT_WORKER_BASE_URL }
        .trim()
        .trimEnd('/')
    private const val LINKS_CACHE_TTL_MS = 30L * 60L * 1000L
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedLinks: EcosystemLinks? = null

    @Volatile
    private var cachedLinksAtMs: Long = 0L

    suspend fun uploadCrash(report: PendingCrashReport): Boolean {
        if (!ENABLED || !SupporterConfig.DONATIONS_ENABLED || WORKER_BASE_URL.isBlank()) return false
        return withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.encodeToString(report)
            val request = Request.Builder()
                .url("$WORKER_BASE_URL/telemetry/crash")
                .header("User-Agent", "Kuneplay-Android/${report.appVersion.ifBlank { "1.0" }}")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(request).execute().use { resp ->
                resp.isSuccessful || resp.code == 400 || resp.code == 413
            }
        }.getOrDefault(false)
        }
    }

    suspend fun submitFeedback(
        requestPayload: FeedbackSubmitRequest,
        accessToken: String? = null,
    ): Result<FeedbackSubmitResponse> {
        if (!ENABLED || !SupporterConfig.DONATIONS_ENABLED || WORKER_BASE_URL.isBlank()) {
            return Result.failure(IllegalStateException("FEEDBACK_DISABLED"))
        }
        return withContext(Dispatchers.IO) {
        runCatching {
            val bodyStr = json.encodeToString(requestPayload)
            val builder = Request.Builder()
                .url("$WORKER_BASE_URL/feedback/submit")
                .header("User-Agent", "Kuneplay-Android/${requestPayload.appVersion.ifBlank { "1.0" }}")
                .post(bodyStr.toRequestBody(JSON_MEDIA))
            if (!accessToken.isNullOrBlank()) {
                builder.header("Authorization", "Bearer $accessToken")
            }
            client.newCall(builder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val parsed = runCatching { json.decodeFromString<FeedbackSubmitResponse>(raw) }.getOrNull()
                if (!resp.isSuccessful || parsed == null || !parsed.ok) {
                    val msg = parsed?.error ?: "Could not submit right now (HTTP ${resp.code}). Please try again."
                    error(msg)
                }
                parsed
            }
        }
        }
    }

    suspend fun fetchMyTickets(accessToken: String): Result<List<UserSupportTicket>> {
        if (!ENABLED || !SupporterConfig.DONATIONS_ENABLED || WORKER_BASE_URL.isBlank()) {
            return Result.success(emptyList())
        }
        return withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("$WORKER_BASE_URL/feedback/my-tickets")
                .header("User-Agent", "Kuneplay-Android")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val parsed = runCatching { json.decodeFromString<MyTicketsEnvelope>(raw) }.getOrNull()
                if (!resp.isSuccessful || parsed == null || !parsed.ok) {
                    error(parsed?.error ?: "Could not load your tickets (HTTP ${resp.code}).")
                }
                parsed.items
            }
        }
        }
    }

    suspend fun replyToTicket(
        ticketId: String,
        message: String,
        accessToken: String,
    ): Result<TicketReplyItem> {
        if (!ENABLED || !SupporterConfig.DONATIONS_ENABLED || WORKER_BASE_URL.isBlank()) {
            return Result.failure(IllegalStateException("FEEDBACK_DISABLED"))
        }
        return withContext(Dispatchers.IO) {
        runCatching {
            val payload = json.encodeToString(TicketReplyRequest(message = message.trim()))
            val req = Request.Builder()
                .url("$WORKER_BASE_URL/feedback/my-tickets/$ticketId/reply")
                .header("User-Agent", "Kuneplay-Android")
                .header("Authorization", "Bearer $accessToken")
                .post(payload.toRequestBody(JSON_MEDIA))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val parsed = runCatching { json.decodeFromString<TicketReplyEnvelope>(raw) }.getOrNull()
                if (!resp.isSuccessful || parsed == null || !parsed.ok || parsed.reply == null) {
                    error(parsed?.error ?: "Failed to send reply (HTTP ${resp.code}).")
                }
                parsed.reply
            }
        }
        }
    }

    suspend fun fetchEcosystemLinks(forceRefresh: Boolean = false): EcosystemLinks {
        if (!ENABLED || !SupporterConfig.DONATIONS_ENABLED || WORKER_BASE_URL.isBlank()) {
            return EcosystemLinks()
        }
        val now = System.currentTimeMillis()
        val existing = cachedLinks
        if (!forceRefresh && existing != null && (now - cachedLinksAtMs) in 0 until LINKS_CACHE_TTL_MS) {
            return existing
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("$WORKER_BASE_URL/ecosystem/config")
                    .header("User-Agent", "Kuneplay-Android")
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext existing ?: EcosystemLinks()
                    val raw = resp.body?.string().orEmpty()
                    val parsed = json.decodeFromString<EcosystemConfigEnvelope>(raw)
                    val resolved = EcosystemLinks(
                        discord = safeHttps(parsed.community?.discord ?: parsed.links?.discord, EcosystemLinks.DEFAULT_DISCORD_URL),
                        telegram = safeHttps(parsed.community?.telegram ?: parsed.links?.telegram, EcosystemLinks.DEFAULT_TELEGRAM_URL),
                        githubIssues = safeHttps(parsed.community?.bugReportUrl, EcosystemLinks.DEFAULT_GITHUB_ISSUES_URL),
                        website = safeHttps(parsed.links?.website, EcosystemLinks.DEFAULT_WEBSITE_URL),
                    )
                    cachedLinks = resolved
                    cachedLinksAtMs = System.currentTimeMillis()
                    resolved
                }
            }.getOrElse { existing ?: EcosystemLinks() }
        }
    }

    private fun safeHttps(candidate: String?, fallback: String): String {
        val trimmed = candidate?.trim().orEmpty()
        return if (trimmed.startsWith("https://")) trimmed else fallback
    }
}
