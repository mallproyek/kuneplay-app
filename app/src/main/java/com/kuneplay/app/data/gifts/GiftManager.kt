package com.kuneplay.app.data.gifts

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.pm.PackageInfoCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kuneplay.app.core.BuildConfig as CoreBuildConfig
import com.kuneplay.app.core.gifts.BmacSupportersWallResponse
import com.kuneplay.app.core.gifts.ClockAnchor
import com.kuneplay.app.core.gifts.CosmeticSlot
import com.kuneplay.app.core.gifts.EntitlementSnapshot
import com.kuneplay.app.core.gifts.Es256ReceiptVerifier
import com.kuneplay.app.core.gifts.GiftClockGuard
import com.kuneplay.app.core.gifts.GiftEntitlement
import com.kuneplay.app.core.gifts.GiftEntitlementResolver
import com.kuneplay.app.core.gifts.GiftGrantRecord
import com.kuneplay.app.core.gifts.GiftStatus
import com.kuneplay.app.core.gifts.MintGiftReceiptEnvelope
import com.kuneplay.app.core.gifts.ReceiptVerificationResult
import com.kuneplay.app.core.gifts.SupabaseGiftClient
import com.kuneplay.app.core.gifts.SupporterVaultRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.giftsDataStore: DataStore<Preferences> by preferencesDataStore(name = "kuneplay_gifts")

val LocalEntitlements = staticCompositionLocalOf { EntitlementSnapshot.EMPTY }

object FeatureGate {
    fun isEnabled(snapshot: EntitlementSnapshot, featureKey: String): Boolean =
        snapshot.hasFeature(featureKey)

    fun quotaLimit(snapshot: EntitlementSnapshot, quotaKey: String, defaultLimit: Int): Int =
        snapshot.quotaOverrides[quotaKey]?.coerceAtLeast(defaultLimit) ?: defaultLimit
}

sealed interface GiftRedeemOutcome {
    data class Redeemed(val grant: GiftGrantRecord) : GiftRedeemOutcome
    data class StashedPendingSignIn(val normalizedCode: String) : GiftRedeemOutcome
    data class Failed(val errorCode: String, val message: String) : GiftRedeemOutcome
}

class GiftManager private constructor(private val context: Context) {

    private object Keys {
        val RECEIPT_USER_ID = stringPreferencesKey("receipt_user_id")
        val RECEIPT_PAYLOAD_B64 = stringPreferencesKey("receipt_payload_b64")
        val RECEIPT_SIG_B64 = stringPreferencesKey("receipt_sig_b64")
        val RECEIPT_KID = stringPreferencesKey("receipt_kid")
        val RECEIPT_VER = intPreferencesKey("receipt_ver")
        val GRANTS_JSON = stringPreferencesKey("cached_grants_json")
        val PENDING_GIFT_CODE = stringPreferencesKey("pending_gift_code")
        val ANCHOR_SERVER_MS = longPreferencesKey("clock_anchor_server_ms")
        val ANCHOR_WALL_MS = longPreferencesKey("clock_anchor_wall_ms")
        val ANCHOR_ELAPSED_MS = longPreferencesKey("clock_anchor_elapsed_ms")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    @Volatile
    private var hasMutatedPendingCodeInSession = false
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val verifier = Es256ReceiptVerifier(
        publicKeySpkiBase64 = CoreBuildConfig.GIFT_RECEIPT_PUBLIC_KEY,
        json = json,
    )

    private val _entitlements = MutableStateFlow(EntitlementSnapshot.EMPTY)
    val entitlements: StateFlow<EntitlementSnapshot> = _entitlements.asStateFlow()

    private val _grants = MutableStateFlow<List<GiftGrantRecord>>(emptyList())
    val grants: StateFlow<List<GiftGrantRecord>> = _grants.asStateFlow()

    private val _unopenedGiftsCount = MutableStateFlow(0)
    val unopenedGiftsCount: StateFlow<Int> = _unopenedGiftsCount.asStateFlow()

    private val _pendingGiftCode = MutableStateFlow<String?>(null)
    val pendingGiftCode: StateFlow<String?> = _pendingGiftCode.asStateFlow()

    private val _openGiftBoxEvents = MutableSharedFlow<String?>(extraBufferCapacity = 2)
    val openGiftBoxEvents: SharedFlow<String?> = _openGiftBoxEvents.asSharedFlow()

    fun requestOpenGiftBox(code: String? = null) {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) return
        _openGiftBoxEvents.tryEmit(code)
    }

    private val _openSupportersWallEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 2)
    val openSupportersWallEvents: SharedFlow<Unit> = _openSupportersWallEvents.asSharedFlow()

    fun requestOpenSupportersWall() {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) return
        _openSupportersWallEvents.tryEmit(Unit)
    }

    private val _supportersWall = MutableStateFlow<BmacSupportersWallResponse?>(null)
    val supportersWall: StateFlow<BmacSupportersWallResponse?> = _supportersWall.asStateFlow()

    private val _pendingEquipPromptGrant = MutableStateFlow<GiftGrantRecord?>(null)
    val pendingEquipPromptGrant: StateFlow<GiftGrantRecord?> = _pendingEquipPromptGrant.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _clockTamperDetected = MutableStateFlow(false)
    val clockTamperDetected: StateFlow<Boolean> = _clockTamperDetected.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val currentAppBuildCode: Int by lazy {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            PackageInfoCompat.getLongVersionCode(info).toInt()
        }.getOrDefault(16)
    }

    private var lastEntitlementCheckAtMs: Long = 0L

    init {
        scope.launch {
            hydrateFromDisk(currentUserId = null)
        }
    }

    suspend fun hydrateFromDisk(currentUserId: String?): Boolean {
        val prefs = context.giftsDataStore.data
            .catch { ex -> if (ex is IOException) emit(emptyPreferences()) else throw ex }
            .first()

        val diskPending = prefs[Keys.PENDING_GIFT_CODE]?.takeIf { it.isNotBlank() }
        if (!hasMutatedPendingCodeInSession && _pendingGiftCode.value == null) {
            _pendingGiftCode.value = diskPending
        }

        val storedUser = prefs[Keys.RECEIPT_USER_ID]?.takeIf { it.isNotBlank() } ?: run {
            _grants.value = emptyList()
            _unopenedGiftsCount.value = 0
            _entitlements.value = EntitlementSnapshot.EMPTY
            return false
        }

        if (!currentUserId.isNullOrBlank() && storedUser != currentUserId) {
            _grants.value = emptyList()
            _unopenedGiftsCount.value = 0
            _entitlements.value = EntitlementSnapshot.EMPTY
            return false
        }

        val cachedGrants = prefs[Keys.GRANTS_JSON]?.let { raw ->
            runCatching { json.decodeFromString<List<GiftGrantRecord>>(raw) }.getOrNull()
        }.orEmpty()
        _grants.value = cachedGrants
        val unopenedCount = cachedGrants.count { it.statusEnum == GiftStatus.UNOPENED }
        _unopenedGiftsCount.value = unopenedCount

        val payloadB64 = prefs[Keys.RECEIPT_PAYLOAD_B64] ?: return false
        val sigB64 = prefs[Keys.RECEIPT_SIG_B64] ?: return false
        val envelope = MintGiftReceiptEnvelope(
            payloadB64 = payloadB64,
            signatureB64 = sigB64,
            kid = prefs[Keys.RECEIPT_KID].orEmpty(),
            entitlementVersion = prefs[Keys.RECEIPT_VER] ?: 0,
        )

        val anchor = ClockAnchor(
            lastKnownServerNowMs = prefs[Keys.ANCHOR_SERVER_MS] ?: 0L,
            lastKnownWallMs = prefs[Keys.ANCHOR_WALL_MS] ?: 0L,
            lastElapsedRealtimeMs = prefs[Keys.ANCHOR_ELAPSED_MS] ?: 0L,
        )
        val wallNow = System.currentTimeMillis()
        val elapsedNow = SystemClock.elapsedRealtime()
        val preEval = GiftClockGuard.evaluate(
            anchor = anchor,
            currentWallMs = wallNow,
            currentElapsedRealtimeMs = elapsedNow,
            receiptIatMs = anchor.lastKnownServerNowMs,
            receiptRefreshAfterMs = null,
            receiptExpMs = null,
        )

        return when (val result = verifier.verify(envelope, expectedUserId = storedUser, nowMs = preEval.effectiveNowMs)) {
            is ReceiptVerificationResult.Verified -> {
                val receipt = result.receipt
                val fullEval = GiftClockGuard.evaluate(
                    anchor = anchor,
                    currentWallMs = wallNow,
                    currentElapsedRealtimeMs = elapsedNow,
                    receiptIatMs = receipt.iatMs,
                    receiptRefreshAfterMs = receipt.refreshAfterMs,
                    receiptExpMs = receipt.expMs,
                )
                _clockTamperDetected.value = fullEval.isClockTampered
                if (fullEval.isClockTampered || fullEval.isOfflineGraceExpired) {
                    _entitlements.value = EntitlementSnapshot.EMPTY.copy(
                        userId = storedUser,
                        entitlementVersion = receipt.ver,
                        unopenedCount = unopenedCount,
                        isOfflineDegraded = true,
                    )
                    true
                } else {
                    _entitlements.value = GiftEntitlementResolver.resolveFromReceipt(
                        receipt = receipt,
                        currentAppBuild = currentAppBuildCode,
                        nowMs = fullEval.effectiveNowMs,
                        grantMetadataById = cachedGrants.associateBy { it.id },
                        unopenedCount = unopenedCount,
                        isOfflineDegraded = false,
                    ).withBundledCatalogIfAllAccess(PixelArtCatalog.allBundledCosmeticDescriptors())
                    fullEval.needsServerRefresh
                }
            }
            is ReceiptVerificationResult.Rejected -> {
                _entitlements.value = EntitlementSnapshot.EMPTY.copy(
                    userId = storedUser,
                    unopenedCount = unopenedCount,
                    isOfflineDegraded = true,
                )
                true
            }
        }
    }

    suspend fun syncWithServer(
        giftClient: SupabaseGiftClient,
        expectedUserId: String,
        forceRefresh: Boolean = false,
    ): Result<EntitlementSnapshot> = syncMutex.withLock {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
            return@withLock Result.success(EntitlementSnapshot(userId = expectedUserId))
        }
        if (expectedUserId.isBlank()) {
            return@withLock Result.failure(IllegalStateException("GOOGLE_SIGNIN_REQUIRED"))
        }
        val needsOfflineOrVersionCheck = hydrateFromDisk(expectedUserId)
        val nowWall = System.currentTimeMillis()
        val currentSnapshot = _entitlements.value

        if (!forceRefresh && !needsOfflineOrVersionCheck && (nowWall - lastEntitlementCheckAtMs) < VERSION_CHECK_MIN_INTERVAL_MS) {
            scheduleVaultPrefetchIfNeeded(giftClient, currentSnapshot, _grants.value)
            return@withLock Result.success(currentSnapshot)
        }

        _isSyncing.value = true
        try {
            if (!forceRefresh && currentSnapshot.userId == expectedUserId && !needsOfflineOrVersionCheck) {
                val versionRes = giftClient.fetchAccountEntitlementVersion(expectedUserId)
                lastEntitlementCheckAtMs = System.currentTimeMillis()
                val remoteVer = versionRes.getOrNull()
                if (versionRes.isSuccess && remoteVer == currentSnapshot.entitlementVersion) {
                    scheduleVaultPrefetchIfNeeded(giftClient, currentSnapshot, _grants.value)
                    return@withLock Result.success(currentSnapshot)
                }
            }

            val syncRes = giftClient.syncMyGifts()
            if (syncRes.isFailure) {
                val err = syncRes.exceptionOrNull()!!
                _lastSyncError.value = err.message
                return@withLock Result.failure(err)
            }

            val syncPayload = syncRes.getOrThrow()
            val prevRevokedCount = _grants.value.count { it.statusEnum == GiftStatus.REVOKED }
            val nextRevokedCount = syncPayload.grants.count { it.statusEnum == GiftStatus.REVOKED }
            lastEntitlementCheckAtMs = System.currentTimeMillis()
            _grants.value = syncPayload.grants
            val unopenedCount = syncPayload.grants.count { it.statusEnum == GiftStatus.UNOPENED }
            _unopenedGiftsCount.value = unopenedCount

            val receiptRes = giftClient.mintGiftReceipt()
            if (receiptRes.isFailure) {
                // Save grants list & unopened count even if Edge Function isn't deployed yet
                persistGrantsAndAnchor(expectedUserId, syncPayload.grants, syncPayload.serverNowMs, null)
                val err = receiptRes.exceptionOrNull()!!
                _lastSyncError.value = err.message
                return@withLock Result.failure(err)
            }

            val envelope = receiptRes.getOrThrow()
            val verifyNowMs = maxOf(syncPayload.serverNowMs, giftClient.estimatedServerNowMs())
            when (val verified = verifier.verify(envelope, expectedUserId, verifyNowMs)) {
                is ReceiptVerificationResult.Verified -> {
                    _clockTamperDetected.value = false
                    _lastSyncError.value = null
                    persistGrantsAndAnchor(expectedUserId, syncPayload.grants, verifyNowMs, envelope)
                    val resolved = GiftEntitlementResolver.resolveFromReceipt(
                        receipt = verified.receipt,
                        currentAppBuild = currentAppBuildCode,
                        nowMs = verifyNowMs,
                        grantMetadataById = syncPayload.grants.associateBy { it.id },
                        unopenedCount = unopenedCount,
                        isOfflineDegraded = false,
                    ).withBundledCatalogIfAllAccess(PixelArtCatalog.allBundledCosmeticDescriptors())
                    if (nextRevokedCount > prevRevokedCount || (!resolved.hasAnyCosmetics && currentSnapshot.hasAnyCosmetics)) {
                        SupporterVaultRegistry.bridge.clearVaultCache()
                        PixelArtCatalog.clearDecodedCaches()
                    }
                    _entitlements.value = resolved
                    scheduleVaultPrefetchIfNeeded(giftClient, resolved, syncPayload.grants)
                    Result.success(resolved)
                }
                is ReceiptVerificationResult.Rejected -> {
                    _lastSyncError.value = verified.reason
                    Result.failure(IllegalStateException("Receipt verification failed: ${verified.reason}"))
                }
            }
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun redeemCodeOrStash(
        giftClient: SupabaseGiftClient?,
        rawCode: String,
        currentUserId: String?,
        offerGlobalEquipPrompt: Boolean = true,
    ): GiftRedeemOutcome {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
            return GiftRedeemOutcome.Failed("GIFTS_DISABLED", "Fitur ini sedang dinonaktifkan.")
        }
        val trimmed = rawCode.trim()
        if (trimmed.isBlank()) {
            return GiftRedeemOutcome.Failed("INVALID_OR_EXPIRED_CODE", "Enter a gift code first.")
        }
        if (currentUserId.isNullOrBlank() || giftClient == null) {
            stashPendingGiftCode(trimmed)
            return GiftRedeemOutcome.StashedPendingSignIn(trimmed.uppercase())
        }

        val res = giftClient.redeemGiftCode(trimmed)
        if (res.isFailure) {
            val err = res.exceptionOrNull()
            val code = (err as? com.kuneplay.app.core.gifts.GiftApiException)?.code ?: "REDEEM_FAILED"
            return GiftRedeemOutcome.Failed(code, humanizeGiftError(code, err?.message))
        }

        val grant = res.getOrThrow()
        clearPendingGiftCode()
        syncWithServer(giftClient, currentUserId, forceRefresh = true)
        if (offerGlobalEquipPrompt && !grant.hasPendingChoices) {
            maybeOfferEquipPrompt(grant)
        }
        return GiftRedeemOutcome.Redeemed(grant)
    }

    suspend fun unboxGift(
        giftClient: SupabaseGiftClient,
        grantId: String,
        currentUserId: String,
        offerGlobalEquipPrompt: Boolean = true,
    ): Result<GiftGrantRecord> {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
            return Result.failure(IllegalStateException("GIFTS_DISABLED"))
        }
        val res = giftClient.unboxGift(grantId)
        if (res.isSuccess) {
            val unboxed = res.getOrThrow()
            syncWithServer(giftClient, currentUserId, forceRefresh = true)
            if (offerGlobalEquipPrompt && !unboxed.hasPendingChoices) {
                maybeOfferEquipPrompt(unboxed)
            }
        }
        return res
    }

    suspend fun claimBmacSupport(
        giftClient: SupabaseGiftClient,
        bmacEmail: String,
        supportId: String,
        currentUserId: String,
        confirmTransfer: Boolean = false,
        offerGlobalEquipPrompt: Boolean = true,
    ): Result<GiftGrantRecord> {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
            return Result.failure(IllegalStateException("DONATIONS_DISABLED"))
        }
        val res = giftClient.claimBmacSupport(bmacEmail, supportId, confirmTransfer = confirmTransfer)
        if (res.isSuccess) {
            val claimed = res.getOrThrow()
            syncWithServer(giftClient, currentUserId, forceRefresh = true)
            if (offerGlobalEquipPrompt && !claimed.hasPendingChoices) {
                maybeOfferEquipPrompt(claimed)
            }
        }
        return res
    }

    suspend fun finalizeGrantChoices(
        giftClient: SupabaseGiftClient,
        grantId: String,
        selectedBySlot: Map<String, List<String>>,
        currentUserId: String,
        offerGlobalEquipPrompt: Boolean = true,
    ): Result<GiftGrantRecord> {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
            return Result.failure(IllegalStateException("GIFTS_DISABLED"))
        }
        val res = giftClient.finalizeGrantChoices(grantId, selectedBySlot)
        if (res.isSuccess) {
            val finalized = res.getOrThrow()
            val synced = syncWithServer(giftClient, currentUserId, forceRefresh = true).getOrNull()
            if (synced != null) {
                val retained = collectEntitledVaultKeys(synced, _grants.value)
                SupporterVaultRegistry.bridge.pruneCacheExcept(retained)
                PixelArtCatalog.clearDecodedCaches()
            }
            if (offerGlobalEquipPrompt) {
                maybeOfferEquipPrompt(finalized)
            }
        }
        return res
    }

    suspend fun refreshSupportersWall(
        giftClient: SupabaseGiftClient,
    ): Result<BmacSupportersWallResponse> {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
            return Result.failure(IllegalStateException("DONATIONS_DISABLED"))
        }
        val res = giftClient.fetchBmacSupportersWall()
        res.onSuccess { wall -> _supportersWall.value = wall }
        return res
    }

    suspend fun stashPendingGiftCode(rawCode: String) {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) return
        val clean = rawCode.trim()
        if (clean.isBlank()) return
        hasMutatedPendingCodeInSession = true
        _pendingGiftCode.value = clean
        context.giftsDataStore.edit { prefs ->
            prefs[Keys.PENDING_GIFT_CODE] = clean
        }
    }

    suspend fun clearPendingGiftCode() {
        hasMutatedPendingCodeInSession = true
        _pendingGiftCode.value = null
        context.giftsDataStore.edit { prefs ->
            prefs.remove(Keys.PENDING_GIFT_CODE)
        }
    }

    fun dismissEquipPrompt() {
        _pendingEquipPromptGrant.value = null
    }

    suspend fun clearForSignOut() {
        lastEntitlementCheckAtMs = 0L
        _grants.value = emptyList()
        _unopenedGiftsCount.value = 0
        _entitlements.value = EntitlementSnapshot.EMPTY
        _pendingEquipPromptGrant.value = null
        _clockTamperDetected.value = false
        _lastSyncError.value = null
        SupporterVaultRegistry.bridge.clearVaultCache()
        PixelArtCatalog.clearDecodedCaches()
        context.giftsDataStore.edit { prefs ->
            prefs.remove(Keys.RECEIPT_USER_ID)
            prefs.remove(Keys.RECEIPT_PAYLOAD_B64)
            prefs.remove(Keys.RECEIPT_SIG_B64)
            prefs.remove(Keys.RECEIPT_KID)
            prefs.remove(Keys.RECEIPT_VER)
            prefs.remove(Keys.GRANTS_JSON)
            prefs.remove(Keys.ANCHOR_SERVER_MS)
            prefs.remove(Keys.ANCHOR_WALL_MS)
            prefs.remove(Keys.ANCHOR_ELAPSED_MS)
        }
    }

    fun ensureVaultAssetsCached(
        giftClient: SupabaseGiftClient,
        keys: Collection<String>,
    ) {
        if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) return
        if (keys.isEmpty()) return
        val bridge = SupporterVaultRegistry.bridge
        if (!bridge.isOfficialBuild) return
        val missing = keys.map { it.trim().lowercase() }.filter { it.isNotEmpty() && bridge.getCachedAssetFile(it) == null }
        if (missing.isEmpty()) return
        scope.launch {
            val token = giftClient.getValidAccessToken() ?: return@launch
            bridge.prefetchAssets(missing, token)
        }
    }

    private fun scheduleVaultPrefetchIfNeeded(
        giftClient: SupabaseGiftClient,
        snapshot: EntitlementSnapshot,
        grants: List<GiftGrantRecord>,
    ) {
        val keysToCache = collectEntitledVaultKeys(snapshot, grants)
        if (keysToCache.isNotEmpty()) {
            ensureVaultAssetsCached(giftClient, keysToCache)
        }
    }

    private fun collectEntitledVaultKeys(
        snapshot: EntitlementSnapshot,
        grants: List<GiftGrantRecord>,
    ): Set<String> {
        val out = LinkedHashSet<String>()
        snapshot.unlockedPixelBanners().forEach { out.add(it.key.trim().lowercase()) }
        snapshot.unlockedAvatars().forEach { out.add(it.key.trim().lowercase()) }

        // Include cosmetics inside unopened packs & pending Tier 2 choice slots so unboxing/picking renders full art
        val bundled by lazy(LazyThreadSafetyMode.NONE) { PixelArtCatalog.allBundledCosmeticDescriptors() }
        for (grant in grants) {
            if (grant.statusEnum != GiftStatus.ACTIVE && grant.statusEnum != GiftStatus.UNOPENED) continue
            for (ent in grant.entitlements) {
                if (ent is GiftEntitlement.CosmeticUnlock) {
                    out.add(ent.key.trim().lowercase())
                } else if (ent is GiftEntitlement.FeatureUnlock &&
                    (ent.key == EntitlementSnapshot.ALL_COSMETICS_ACCESS_FEATURE ||
                        ent.key == EntitlementSnapshot.CREATOR_ALL_ACCESS_FEATURE)
                ) {
                    bundled.values.flatten().forEach { out.add(it.key.trim().lowercase()) }
                }
            }
            val pending = grant.pendingSlotChoices.orEmpty()
            for ((slotKey, quota) in pending) {
                if (quota <= 0) continue
                val slotEnum = CosmeticSlot.fromWire(slotKey) ?: continue
                bundled[slotEnum].orEmpty().forEach { out.add(it.key.trim().lowercase()) }
            }
        }
        return out
    }

    private fun maybeOfferEquipPrompt(grant: GiftGrantRecord) {
        if (grantHasEquippableCosmetics(grant)) {
            _pendingEquipPromptGrant.value = grant
        }
    }

    private suspend fun persistGrantsAndAnchor(
        userId: String,
        grants: List<GiftGrantRecord>,
        serverNowMs: Long,
        envelope: MintGiftReceiptEnvelope?,
    ) {
        val encodedGrants = json.encodeToString(grants)
        val wallNow = System.currentTimeMillis()
        val elapsedNow = SystemClock.elapsedRealtime()
        context.giftsDataStore.edit { prefs ->
            prefs[Keys.RECEIPT_USER_ID] = userId
            prefs[Keys.GRANTS_JSON] = encodedGrants
            prefs[Keys.ANCHOR_SERVER_MS] = serverNowMs
            prefs[Keys.ANCHOR_WALL_MS] = wallNow
            prefs[Keys.ANCHOR_ELAPSED_MS] = elapsedNow
            if (envelope != null) {
                prefs[Keys.RECEIPT_PAYLOAD_B64] = envelope.payloadB64
                prefs[Keys.RECEIPT_SIG_B64] = envelope.signatureB64
                prefs[Keys.RECEIPT_KID] = envelope.kid
                prefs[Keys.RECEIPT_VER] = envelope.entitlementVersion
            }
        }
    }

    companion object {
        private const val VERSION_CHECK_MIN_INTERVAL_MS = 30_000L

        internal fun grantHasEquippableCosmetics(grant: GiftGrantRecord): Boolean =
            grant.entitlements.any { ent ->
                (ent is GiftEntitlement.CosmeticUnlock &&
                    (ent.slot == CosmeticSlot.AVATAR_PRESET ||
                        ent.slot == CosmeticSlot.PIXEL_BANNER)) ||
                    (ent is GiftEntitlement.FeatureUnlock &&
                        (ent.key == EntitlementSnapshot.ALL_COSMETICS_ACCESS_FEATURE ||
                            ent.key == EntitlementSnapshot.CREATOR_ALL_ACCESS_FEATURE))
            }

        @Volatile
        private var INSTANCE: GiftManager? = null

        fun getInstance(context: Context): GiftManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: GiftManager(context.applicationContext).also { INSTANCE = it }
            }
        }

        fun humanizeGiftError(code: String, rawMessage: String?): String = when (code) {
            "GOOGLE_SIGNIN_REQUIRED" -> "Sign in with Google first to unwrap and keep gifts across devices."
            "RATE_LIMITED" -> "Too many attempts right now. Please wait 15 minutes before trying again."
            "INVALID_OR_EXPIRED_CODE", "INVALID_OR_UNAVAILABLE_CODE" -> "This code is invalid, revoked, or unavailable for this account."
            "CODE_ALREADY_USED" -> "This single-use gift code has already been claimed."
            "CODE_RESERVED_FOR_ANOTHER_EMAIL" -> "This creator gift is reserved for a different Google account."
            "ALREADY_REDEEMED", "ALREADY_REDEEMED_BY_YOU", "CAMPAIGN_ALREADY_CLAIMED" -> "You have already redeemed this gift on this Google account."
            "LIFETIME_GIFT_ALREADY_OWNED" -> "You already have everything in this gift unlocked on your account — no code was consumed."
            "GIFT_REVOKED" -> "This gift is no longer active."
            "INVALID_OR_UNAVAILABLE_CLAIM" -> "No matching supporter receipt found. Double-check your support email and Receipt / Payment ID."
            "CLAIM_ALREADY_USED" -> "That supporter receipt has already been linked to an account."
            "ALREADY_CLAIMED_ON_THIS_ACCOUNT" -> "This supporter perk is already active on your current Google account."
            "CLAIM_OWNED_BY_OTHER_ACCOUNT" -> "This supporter perk is active on another Google account. Confirm transfer to move perks here and remove them from the old account."
            "TRANSFER_COOLDOWN_ACTIVE" -> "Supporter perks can only be shifted between accounts once every 7 days."
            "CHOICES_REQUIRED" -> "Choose your Tier 2 supporter rewards before unlocking this pack."
            "INVALID_CHOICE_COUNT" -> "Please select the required number of unowned rewards for every category."
            "COSMETIC_ALREADY_OWNED" -> "One of your selected cosmetics is already permanently unlocked on your account — pick a different item."
            "GIFT_NOT_FOUND_OR_REVOKED" -> "This gift pack was revoked or is no longer available."
            "PGRST202", "GIFT_SERVER_NOT_CONFIGURED", "RECEIPT_SIGNER_NOT_CONFIGURED",
            "RECEIPT_SIGNER_MISCONFIGURED", "RECEIPT_SIGNER_ERROR" ->
                "Creator Gift Box backend is still finishing server setup. Check back shortly."
            else -> rawMessage?.take(120)?.ifBlank { null } ?: "Unable to process gift right now."
        }
    }
}
