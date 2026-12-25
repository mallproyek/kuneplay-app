package com.kuneplay.app.core.gifts

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Open-core seam for protected supporter asset resolution, verified on-device caching,
 * and official-build verification.
 *
 * Open-source / FOSS builds run cleanly with [FossSupporterVaultBridge] without needing
 * any official distribution signing checks or server asset endpoints. Official release builds
 * register a platform implementation via reflection at app startup.
 */
interface SupporterVaultBridge {
    val isOfficialBuild: Boolean

    /** Monotonically incremented whenever private vault cache files are added, pruned, or cleared. */
    val vaultRevision: StateFlow<Int>

    suspend fun resolveProtectedAssetUrl(
        assetKey: String,
        accessToken: String,
    ): Result<String>

    /** Non-blocking O(1) disk check for an already-verified vault asset in app-private storage. */
    fun getCachedAssetFile(assetKey: String): File? = null

    /**
     * Public low-res, watermarked single-frame teaser URL used strictly for non-supporter
     * showcase previews on official builds. Returns null in FOSS builds.
     */
    fun resolvePreviewTeaserUrl(relativeAssetPath: String): String? = null

    /** Fetches a single entitled asset via signed Storage URL, verifies SHA-256, and caches locally. */
    suspend fun fetchAndCacheAsset(
        assetKey: String,
        accessToken: String,
    ): Result<File> = Result.failure(
        UnsupportedOperationException("Official build required for protected supporter assets.")
    )

    /**
     * Batch-fetches and caches all missing entitled assets in a single Edge Function round-trip.
     * Returns the normalized keys that are now available locally.
     */
    suspend fun prefetchAssets(
        assetKeys: Collection<String>,
        accessToken: String,
    ): Set<String> = emptySet()

    /** Deletes any cached vault files not in [retainedKeys] (e.g. after Tier 2 choice finalization). */
    fun pruneCacheExcept(retainedKeys: Set<String>) {}

    fun verifyClientIntegrityHint(): Boolean

    fun clearVaultCache() {}
}

object FossSupporterVaultBridge : SupporterVaultBridge {
    override val isOfficialBuild: Boolean = false

    override val vaultRevision: StateFlow<Int> = MutableStateFlow(0)

    override suspend fun resolveProtectedAssetUrl(
        assetKey: String,
        accessToken: String,
    ): Result<String> = Result.failure(
        UnsupportedOperationException("Official build required for protected supporter assets.")
    )

    override fun verifyClientIntegrityHint(): Boolean = true
}

object SupporterVaultRegistry {
    @Volatile
    var bridge: SupporterVaultBridge = FossSupporterVaultBridge
}
