package com.kuneplay.app.core.gifts

import com.kuneplay.app.core.sync.supabase.SupabaseTokenAuthenticator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class GiftApiException(
    val code: String,
    val httpStatus: Int,
    override val message: String,
) : IOException(message) {
    val isBackendUnavailable: Boolean
        get() = httpStatus == 404 || code == "PGRST202" || code == "GIFT_SERVER_NOT_CONFIGURED" || code == "RECEIPT_SIGNER_NOT_CONFIGURED"
}

@Serializable
private data class AccountVersionRow(
    val entitlement_version: Int = 0,
)

class SupabaseGiftClient(
    private val supabaseUrl: String,
    private val anonKey: String,
    private val tokenAuthenticator: SupabaseTokenAuthenticator,
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build(),
) {
    private val cleanUrl = supabaseUrl.trim().trimEnd('/')
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    @Volatile
    var serverClockSkewMs: Long = 0L
        private set

    fun estimatedServerNowMs(): Long = System.currentTimeMillis() + serverClockSkewMs

    /** Returns the user's current auto-refreshed Supabase JWT for authenticated vault requests. */
    suspend fun getValidAccessToken(): String? = tokenAuthenticator.getValidAccessToken()

    suspend fun fetchAccountEntitlementVersion(userId: String): Result<Int?> = withContext(Dispatchers.IO) {
        if (cleanUrl.isBlank() || anonKey.isBlank()) {
            return@withContext Result.failure(GiftApiException("NOT_CONFIGURED", 0, "Supabase is not configured"))
        }
        try {
            val encodedUid = URLEncoder.encode(userId, Charsets.UTF_8.name())
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$cleanUrl/rest/v1/user_accounts?user_id=eq.$encodedUid&select=entitlement_version&limit=1")
                    .get()
            ).build()

            baseClient.newCall(request).execute().use { response ->
                updateClockSkew(response)
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    // Gracefully degrade if migration 006 hasn't been applied on backend yet.
                    if (response.code == 400 && raw.contains("PGRST204") && raw.contains("entitlement_version")) {
                        return@withContext Result.success(null)
                    }
                    return@withContext Result.failure(parseApiException(response.code, raw))
                }
                val rows = json.decodeFromString<List<AccountVersionRow>>(raw.ifBlank { "[]" })
                Result.success(rows.firstOrNull()?.entitlement_version)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncMyGifts(): Result<GiftSyncResponse> =
        postRpc("rpc_sync_my_gifts", JsonObject(emptyMap()))

    suspend fun redeemGiftCode(rawCode: String): Result<GiftGrantRecord> =
        postRpc(
            "rpc_redeem_gift_code",
            buildJsonObject { put("p_raw_code", rawCode.trim()) }
        )

    suspend fun unboxGift(grantId: String): Result<GiftGrantRecord> =
        postRpc(
            "rpc_unbox_gift",
            buildJsonObject { put("p_grant_id", grantId.trim()) }
        )

    suspend fun claimBmacSupport(
        bmacEmail: String,
        supportId: String,
        confirmTransfer: Boolean = false,
    ): Result<GiftGrantRecord> {
        val primary = postRpc<GiftGrantRecord>(
            "rpc_claim_or_transfer_bmac_support",
            buildJsonObject {
                put("p_bmac_email", bmacEmail.trim().lowercase())
                put("p_support_id", supportId.trim())
                put("p_confirm_transfer", confirmTransfer)
            }
        )
        if (primary.isFailure && !confirmTransfer) {
            val err = primary.exceptionOrNull() as? GiftApiException
            if (err?.code == "PGRST202") {
                return postRpc(
                    "rpc_claim_bmac_support",
                    buildJsonObject {
                        put("p_bmac_email", bmacEmail.trim().lowercase())
                        put("p_support_id", supportId.trim())
                    }
                )
            }
        }
        return primary
    }

    suspend fun finalizeGrantChoices(
        grantId: String,
        selectedBySlot: Map<String, List<String>>,
    ): Result<GiftGrantRecord> =
        postRpc(
            "rpc_finalize_grant_choices",
            buildJsonObject {
                put("p_grant_id", grantId.trim())
                put(
                    "p_selected_cosmetics",
                    buildJsonObject {
                        selectedBySlot.forEach { (slot, keys) ->
                            putJsonArray(slot) {
                                keys.distinct().forEach { add(JsonPrimitive(it)) }
                            }
                        }
                    }
                )
            }
        )

    suspend fun fetchCosmeticCatalog(): Result<List<CosmeticCatalogEntry>> = withContext(Dispatchers.IO) {
        if (cleanUrl.isBlank() || anonKey.isBlank()) {
            return@withContext Result.failure(GiftApiException("NOT_CONFIGURED", 0, "Supabase is not configured"))
        }
        try {
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$cleanUrl/rest/v1/cosmetic_catalog_items?is_active=eq.true&select=slot,cosmetic_key,label,art_url,thumbnail_url,exclusive_per_profile")
                    .get()
            ).build()

            baseClient.newCall(request).execute().use { response ->
                updateClockSkew(response)
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(parseApiException(response.code, raw))
                }
                Result.success(json.decodeFromString<List<CosmeticCatalogEntry>>(raw.ifBlank { "[]" }))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchBmacSupportersWall(): Result<BmacSupportersWallResponse> = withContext(Dispatchers.IO) {
        if (cleanUrl.isBlank() || anonKey.isBlank()) {
            return@withContext Result.failure(GiftApiException("NOT_CONFIGURED", 0, "Supabase is not configured"))
        }
        try {
            val bearer = tokenAuthenticator.getValidAccessToken() ?: anonKey
            val request = Request.Builder()
                .url("$cleanUrl/rest/v1/rpc/rpc_list_bmac_supporters")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .post("{}".toRequestBody(jsonMediaType))
                .build()

            baseClient.newCall(request).execute().use { response ->
                updateClockSkew(response)
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(parseApiException(response.code, raw))
                }
                Result.success(json.decodeFromString<BmacSupportersWallResponse>(raw))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun mintGiftReceipt(): Result<MintGiftReceiptEnvelope> = withContext(Dispatchers.IO) {
        if (cleanUrl.isBlank() || anonKey.isBlank()) {
            return@withContext Result.failure(GiftApiException("NOT_CONFIGURED", 0, "Supabase is not configured"))
        }
        try {
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$cleanUrl/functions/v1/mint-gift-receipt")
                    .header("Content-Type", "application/json")
                    .post("{}".toRequestBody(jsonMediaType))
            ).build()

            baseClient.newCall(request).execute().use { response ->
                updateClockSkew(response)
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(parseApiException(response.code, raw))
                }
                Result.success(json.decodeFromString<MintGiftReceiptEnvelope>(raw))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend inline fun <reified T> postRpc(
        rpcName: String,
        payload: JsonObject,
    ): Result<T> = withContext(Dispatchers.IO) {
        if (cleanUrl.isBlank() || anonKey.isBlank()) {
            return@withContext Result.failure(GiftApiException("NOT_CONFIGURED", 0, "Supabase is not configured"))
        }
        try {
            val request = buildAuthorizedRequest(
                Request.Builder()
                    .url("$cleanUrl/rest/v1/rpc/$rpcName")
                    .header("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(jsonMediaType))
            ).build()

            baseClient.newCall(request).execute().use { response ->
                updateClockSkew(response)
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(parseApiException(response.code, raw))
                }
                Result.success(json.decodeFromString<T>(raw))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun buildAuthorizedRequest(builder: Request.Builder): Request.Builder {
        val token = tokenAuthenticator.getValidAccessToken()
            ?: throw GiftApiException("GOOGLE_SIGNIN_REQUIRED", 401, "Google sign-in required")
        return builder
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $token")
    }

    private fun updateClockSkew(response: Response) {
        val dateHeader = response.header("Date") ?: return
        val serverMs = parseHttpDateMs(dateHeader) ?: return
        serverClockSkewMs = serverMs - System.currentTimeMillis()
    }

    private fun parseHttpDateMs(dateStr: String): Long? = runCatching {
        val sdf = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("GMT")
        sdf.parse(dateStr)?.time
    }.getOrNull()

    private fun parseApiException(httpStatus: Int, rawBody: String): GiftApiException {
        val obj = runCatching { json.parseToJsonElement(rawBody) as? JsonObject }.getOrNull()
        val rawMessage = (obj?.get("message") as? JsonPrimitive)?.content
            ?: (obj?.get("msg") as? JsonPrimitive)?.content
            ?: (obj?.get("error") as? JsonPrimitive)?.content
            ?: rawBody.ifBlank { "HTTP $httpStatus" }
        val explicitCode = (obj?.get("code") as? JsonPrimitive)?.content.orEmpty()
        val rawErrorCode = (obj?.get("error") as? JsonPrimitive)?.content.orEmpty()

        val matchedKnown = KNOWN_ERROR_CODES.firstOrNull { known ->
            rawMessage.contains(known, ignoreCase = true) ||
                explicitCode.equals(known, ignoreCase = true) ||
                rawErrorCode.equals(known, ignoreCase = true)
        }
        val code = when {
            matchedKnown != null -> matchedKnown
            explicitCode.isNotBlank() -> explicitCode
            rawErrorCode.isNotBlank() -> rawErrorCode
            httpStatus == 404 -> "PGRST202"
            httpStatus == 401 -> "GOOGLE_SIGNIN_REQUIRED"
            else -> "GIFT_API_ERROR"
        }
        return GiftApiException(code = code, httpStatus = httpStatus, message = rawMessage)
    }

    companion object {
        private val KNOWN_ERROR_CODES = listOf(
            "GOOGLE_SIGNIN_REQUIRED",
            "RATE_LIMITED",
            "INVALID_OR_UNAVAILABLE_CODE",
            "INVALID_OR_EXPIRED_CODE",
            "CODE_ALREADY_USED",
            "CODE_RESERVED_FOR_ANOTHER_EMAIL",
            "ALREADY_REDEEMED_BY_YOU",
            "ALREADY_REDEEMED",
            "CAMPAIGN_ALREADY_CLAIMED",
            "LIFETIME_GIFT_ALREADY_OWNED",
            "GIFT_NOT_FOUND",
            "GIFT_REVOKED",
            "INVALID_OR_UNAVAILABLE_CLAIM",
            "CLAIM_ALREADY_USED",
            "ALREADY_CLAIMED_ON_THIS_ACCOUNT",
            "CLAIM_OWNED_BY_OTHER_ACCOUNT",
            "TRANSFER_COOLDOWN_ACTIVE",
            "CHOICES_REQUIRED",
            "NO_PENDING_CHOICES",
            "INVALID_CHOICE_PAYLOAD",
            "INVALID_CHOICE_COUNT",
            "INVALID_COSMETIC_SELECTION",
            "COSMETIC_ALREADY_OWNED",
            "GIFT_NOT_FOUND_OR_REVOKED",
            "GIFT_SERVER_NOT_CONFIGURED",
            "RECEIPT_SIGNER_NOT_CONFIGURED",
            "RECEIPT_SIGNER_MISCONFIGURED",
            "RECEIPT_SIGNER_ERROR",
            "PGRST202",
        )
    }
}
