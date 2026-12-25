package com.kuneplay.app.data.gifts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.kuneplay.app.core.gifts.CosmeticSlot
import com.kuneplay.app.core.gifts.GiftCategory
import com.kuneplay.app.core.gifts.SupporterVaultRegistry
import com.kuneplay.app.core.gifts.UnlockedCosmeticItem
import java.io.File
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class BundledPixelBanner(
    val key: String,
    val title: String,
    val subtitle: String,
    val accentColor: Color,
    val scrimTint: Color,
    val bitmap: ImageBitmap,
    val spriteSheetAssetPath: String? = null,
    val frameWidth: Int = bitmap.width,
    val frameHeight: Int = bitmap.height,
    val frameCount: Int = 1,
    val frameDurationMs: Int = 100,
)

data class BundledGiftedAvatar(
    val key: String,
    val title: String,
    val accentColor: Color,
    val bitmap: ImageBitmap,
    val spriteSheetAssetPath: String? = null,
    val frameWidth: Int = bitmap.width,
    val frameHeight: Int = bitmap.height,
    val frameCount: Int = 1,
    val frameDurationMs: Int = 100,
)

/**
 * Generates crisp pixel-art sprites and scenes at integer grid resolution
 * so Compose can scale them with [androidx.compose.ui.graphics.FilterQuality.None].
 * Unknown future server keys fall back deterministically without code updates.
 */
object PixelArtCatalog {

    private val bannerCache = ConcurrentHashMap<String, BundledPixelBanner>()
    private val bannerFramesCache = ConcurrentHashMap<String, List<ImageBitmap>>()
    private val bannerFirstFrameCache = ConcurrentHashMap<String, ImageBitmap>()
    private val avatarCache = ConcurrentHashMap<String, BundledGiftedAvatar>()
    private val avatarFramesCache = ConcurrentHashMap<String, List<ImageBitmap>>()
    private val avatarFirstFrameCache = ConcurrentHashMap<String, ImageBitmap>()

    /**
     * Descriptor for bundled animated pixel-art avatar sprite sheets (horizontal PNG strips
     * stored under `assets/profiles/animated/`, rendered with nearest-neighbor `FilterQuality.None`).
     */
    private data class AnimatedAvatarSpec(
        val title: String,
        val accentArgb: Long,
        val assetPath: String,
        val frameWidth: Int = 48,
        val frameHeight: Int = 48,
        val frameCount: Int = 16,
        val frameDurationMs: Int = 100,
    )

    // Bundled animated pixel-art avatar sprite sheets under assets/profiles/animated/
    private val animatedAvatarSpecs: Map<String, AnimatedAvatarSpec> = linkedMapOf(
        "gift:pixel_cyber_cat" to AnimatedAvatarSpec(
            title = "Sakura Cyber Cat",
            accentArgb = 0xFFFF75B5,
            assetPath = "profiles/animated/pixel_avatar_cyber_cat_64x64_16f.png",
            frameWidth = 64,
            frameHeight = 64,
            frameCount = 16,
            frameDurationMs = 105,
        ),
        "gift:pixel_cinema_bot" to AnimatedAvatarSpec(
            title = "Cinema Bot",
            accentArgb = 0xFFFF9C75,
            assetPath = "profiles/animated/pixel_avatar_cinema_bot_64x64_16f.png",
            frameWidth = 64,
            frameHeight = 64,
            frameCount = 16,
            frameDurationMs = 105,
        ),
        "gift:pixel_sky_owl" to AnimatedAvatarSpec(
            title = "Skyline Owl",
            accentArgb = 0xFF5AC4FF,
            assetPath = "profiles/animated/pixel_avatar_sky_owl_48x48_16f.png",
            frameWidth = 48,
            frameHeight = 48,
            frameCount = 16,
            frameDurationMs = 120,
        ),
        "gift:pixel_mint_shiba" to AnimatedAvatarSpec(
            title = "Minty Shiba",
            accentArgb = 0xFF5CE1C0,
            assetPath = "profiles/animated/pixel_avatar_mint_shiba_64x64_16f.png",
            frameWidth = 64,
            frameHeight = 64,
            frameCount = 16,
            frameDurationMs = 110,
        ),
    )

    val bundledAnimatedAvatarKeys: List<String>
        get() = animatedAvatarSpecs.keys.toList()

    fun isAnimatedAvatar(key: String?): Boolean {
        val cleanKey = key?.trim()?.lowercase().orEmpty()
        return cleanKey.isNotEmpty() && animatedAvatarSpecs.containsKey(cleanKey)
    }

    private val bundledAvatarTitles: Map<String, String> = mapOf(
        "gift:neon_fox" to "Neon Fox",
        "gift:astral_bot" to "Astral Bot",
        "gift:crimson_oni" to "Crimson Oni",
        "gift:golden_koi" to "Golden Koi",
    )

    val bundledBannerKeys: List<String> = listOf(
        "pixel.neon_skyline",
        "pixel.midnight_cinema",
        "pixel.starlight_arcade",
        "pixel.sunset_overdrive",
        "pixel.midnight_tram",
        "pixel.rooftop_cinema",
        "pixel.ocean_observatory",
        "pixel.alpine_station",
        "pixel.zen_courtyard",
    )

    val bundledAvatarKeys: List<String> = listOf(
        "gift:neon_fox",
        "gift:astral_bot",
        "gift:crimson_oni",
        "gift:golden_koi",
    )

    private val bundledAvatarRelativePaths: Map<String, String> = buildMap {
        put("gift:neon_fox", "profiles/gift_neon_fox.webp")
        put("gift:astral_bot", "profiles/gift_astral_bot.webp")
        put("gift:crimson_oni", "profiles/gift_crimson_oni.webp")
        put("gift:golden_koi", "profiles/gift_golden_koi.webp")
        for (index in 1..10) {
            put("gift:premium_avatar_$index", "profiles/gift_premium_avatar_${index}.webp")
        }
    }

    private val bundledAvatarAssetUris: Map<String, String> =
        bundledAvatarRelativePaths.mapValues { (_, rel) -> "file:///android_asset/$rel" }

    /** Returns the verified app-private vault cache [File] for [key] if already downloaded. */
    fun resolveCachedVaultFile(key: String?): File? {
        val cleanKey = key?.trim()?.lowercase().orEmpty()
        if (cleanKey.isEmpty()) return null
        return SupporterVaultRegistry.bridge.getCachedAssetFile(cleanKey)
    }

    /**
     * Returns the public low-res, watermarked single-frame preview URL for non-supporter
     * showcase teasers on official builds (null in FOSS builds or unknown keys).
     */
    fun resolvePreviewTeaserUrl(key: String?): String? {
        val cleanKey = key?.trim()?.lowercase().orEmpty()
        if (cleanKey.isEmpty()) return null
        val relPath = animatedBannerSpecs[cleanKey]?.assetPath
            ?: animatedAvatarSpecs[cleanKey]?.assetPath
            ?: bundledAvatarRelativePaths[cleanKey]
            ?: return null
        return SupporterVaultRegistry.bridge.resolvePreviewTeaserUrl(relPath)
    }

    /** Clears in-memory decoded sprite caches (invoked on sign-out or entitlement revocation). */
    fun clearDecodedCaches() {
        bannerFramesCache.clear()
        bannerFirstFrameCache.clear()
        avatarFramesCache.clear()
        avatarFirstFrameCache.clear()
    }

    private fun openCosmeticStream(context: Context, cleanKey: String, assetPath: String): InputStream? {
        SupporterVaultRegistry.bridge.getCachedAssetFile(cleanKey)?.let { cachedFile ->
            runCatching { return cachedFile.inputStream() }
        }
        return runCatching { context.assets.open(assetPath) }.getOrNull()
    }

    fun resolveBundledAvatarAssetUri(key: String?): String? {
        val cleanKey = key?.trim()?.lowercase().orEmpty()
        if (cleanKey.isEmpty()) return null
        SupporterVaultRegistry.bridge.getCachedAssetFile(cleanKey)?.let { file ->
            return file.toURI().toString()
        }
        return bundledAvatarAssetUris[cleanKey]
    }

    private val cachedAllDescriptors: Map<CosmeticSlot, List<UnlockedCosmeticItem>> by lazy {
        val seenKeys = LinkedHashSet<String>()
        val avatars = ArrayList<UnlockedCosmeticItem>(
            animatedAvatarSpecs.size + bundledAvatarAssetUris.size + bundledAvatarKeys.size
        )
        for ((key, spec) in animatedAvatarSpecs) {
            if (seenKeys.add(key)) {
                avatars.add(
                    UnlockedCosmeticItem(
                        slot = CosmeticSlot.AVATAR_PRESET,
                        key = key,
                        label = spec.title,
                        sourceTitle = "Creator Studio All-Access",
                        grantCategory = GiftCategory.GOODWILL,
                    )
                )
            }
        }
        for (key in bundledAvatarKeys) {
            if (seenKeys.add(key)) {
                avatars.add(
                    UnlockedCosmeticItem(
                        slot = CosmeticSlot.AVATAR_PRESET,
                        key = key,
                        label = bundledAvatarTitles[key] ?: humanizeBundledAvatarLabel(key),
                        sourceTitle = "Creator Studio All-Access",
                        grantCategory = GiftCategory.GOODWILL,
                    )
                )
            }
        }
        for (key in bundledAvatarAssetUris.keys) {
            if (seenKeys.add(key)) {
                avatars.add(
                    UnlockedCosmeticItem(
                        slot = CosmeticSlot.AVATAR_PRESET,
                        key = key,
                        label = humanizeBundledAvatarLabel(key),
                        sourceTitle = "Creator Studio All-Access",
                        grantCategory = GiftCategory.GOODWILL,
                    )
                )
            }
        }

        val banners = bundledBannerKeys.map { key ->
            UnlockedCosmeticItem(
                slot = CosmeticSlot.PIXEL_BANNER,
                key = key,
                label = animatedBannerSpecs[key]?.title ?: humanizeBundledAvatarLabel(key),
                sourceTitle = "Creator Studio All-Access",
                grantCategory = GiftCategory.GOODWILL,
            )
        }

        mapOf(
            CosmeticSlot.AVATAR_PRESET to avatars,
            CosmeticSlot.PIXEL_BANNER to banners,
        )
    }

    /**
     * Full client-known premium cosmetics catalog used when a verified Google VIP/Creator
     * receipt grants `"creator_all_access"`, ensuring new cosmetics unlock automatically.
     * Cached lazily without allocating procedural bitmaps on the Main Thread.
     */
    fun allBundledCosmeticDescriptors(): Map<CosmeticSlot, List<UnlockedCosmeticItem>> = cachedAllDescriptors

    private fun humanizeBundledAvatarLabel(key: String): String {
        val suffix = key.substringAfter("gift:premium_avatar_", "")
        return if (suffix.isNotEmpty()) {
            "Premium Avatar $suffix"
        } else {
            key.substringAfter(':').replace('_', ' ').split(' ').joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        }
    }

    fun resolveBanner(key: String, titleOverride: String? = null): BundledPixelBanner {
        val cleanKey = key.trim().lowercase()
        val cached = bannerCache[cleanKey]
        if (cached != null) {
            return if (titleOverride.isNullOrBlank()) cached else cached.copy(title = titleOverride)
        }
        val built = animatedBannerSpecs[cleanKey]?.let { buildAnimatedSpriteBanner(cleanKey, it) }
            ?: buildProceduralFallbackBanner(cleanKey, titleOverride ?: cleanKey)
        bannerCache[cleanKey] = built
        return if (titleOverride.isNullOrBlank()) built else built.copy(title = titleOverride)
    }

    /**
     * Non-blocking O(1) cache lookup for already-decoded animated frames (zero I/O on Main Thread).
     */
    fun peekCachedBannerFrames(key: String): List<ImageBitmap>? {
        val cleanKey = key.trim().lowercase()
        return bannerFramesCache[cleanKey]
    }

    /**
     * Non-blocking O(1) cache lookup for a static frame-0 preview (zero I/O on Main Thread).
     */
    fun peekCachedBannerFirstFrame(key: String): ImageBitmap? {
        val cleanKey = key.trim().lowercase()
        return bannerFirstFrameCache[cleanKey] ?: bannerFramesCache[cleanKey]?.firstOrNull()
    }

    /**
     * Decodes only the first `frameWidth x frameHeight` frame of a horizontal sprite sheet
     * (used for static thumbnails when `animate = false`), avoiding 24-bitmap slicing.
     */
    @Suppress("DEPRECATION")
    fun resolveBannerFirstFrame(context: Context, key: String): ImageBitmap {
        val cleanKey = key.trim().lowercase()
        peekCachedBannerFirstFrame(cleanKey)?.let { return it }

        val banner = resolveBanner(cleanKey)
        val assetPath = banner.spriteSheetAssetPath
        if (assetPath.isNullOrBlank() || banner.frameCount <= 1) {
            bannerFirstFrameCache[cleanKey] = banner.bitmap
            return banner.bitmap
        }

        val fw = banner.frameWidth.coerceAtLeast(1)
        val fh = banner.frameHeight.coerceAtLeast(1)
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decodedFirst = runCatching {
            openCosmeticStream(context, cleanKey, assetPath)?.use { stream ->
                val regionDecoder = BitmapRegionDecoder.newInstance(stream, false)
                try {
                    if (regionDecoder != null && regionDecoder.width >= fw && regionDecoder.height >= fh) {
                        regionDecoder.decodeRegion(Rect(0, 0, fw, fh), opts)?.asImageBitmap()
                    } else null
                } finally {
                    regionDecoder?.recycle()
                }
            }
        }.getOrNull() ?: runCatching {
            val sheet = openCosmeticStream(context, cleanKey, assetPath)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return@runCatching null
            try {
                if (sheet.width >= fw && sheet.height >= fh) {
                    Bitmap.createBitmap(sheet, 0, 0, fw, fh).asImageBitmap()
                } else null
            } finally {
                if (!sheet.isRecycled) sheet.recycle()
            }
        }.getOrNull()

        if (decodedFirst != null) {
            bannerFirstFrameCache[cleanKey] = decodedFirst
            return decodedFirst
        }
        return banner.bitmap
    }

    suspend fun loadBannerFirstFrameAsync(context: Context, key: String): ImageBitmap {
        peekCachedBannerFirstFrame(key)?.let { return it }
        val appContext = context.applicationContext
        return withContext(Dispatchers.Default) {
            resolveBannerFirstFrame(appContext, key)
        }
    }

    suspend fun loadBannerFramesAsync(context: Context, key: String): List<ImageBitmap> {
        peekCachedBannerFrames(key)?.let { return it }
        val appContext = context.applicationContext
        return withContext(Dispatchers.Default) {
            resolveBannerFrames(appContext, key)
        }
    }

    /**
     * Decodes and slices horizontal pixel sprite sheets from assets on first access.
     * Falls back cleanly to single-frame [BundledPixelBanner.bitmap] if unavailable.
     */
    fun resolveBannerFrames(context: Context, key: String): List<ImageBitmap> {
        val cleanKey = key.trim().lowercase()
        bannerFramesCache[cleanKey]?.let { return it }

        val banner = resolveBanner(cleanKey)
        val assetPath = banner.spriteSheetAssetPath
        if (assetPath.isNullOrBlank() || banner.frameCount <= 1) {
            val single = listOf(banner.bitmap)
            bannerFramesCache[cleanKey] = single
            bannerFirstFrameCache[cleanKey] = banner.bitmap
            return single
        }

        val decoded = runCatching {
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val sheet = openCosmeticStream(context, cleanKey, assetPath)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return@runCatching null

            try {
                val fw = banner.frameWidth.coerceAtLeast(1)
                val fh = banner.frameHeight.coerceAtLeast(1)
                val maxFrames = (sheet.width / fw).coerceAtMost(banner.frameCount)
                if (maxFrames <= 0 || sheet.height < fh) return@runCatching null

                ArrayList<ImageBitmap>(maxFrames).apply {
                    for (i in 0 until maxFrames) {
                        val frameBmp = Bitmap.createBitmap(sheet, i * fw, 0, fw, fh)
                        add(frameBmp.asImageBitmap())
                    }
                }
            } finally {
                if (!sheet.isRecycled) sheet.recycle()
            }
        }.getOrNull()

        if (!decoded.isNullOrEmpty()) {
            bannerFramesCache[cleanKey] = decoded
            bannerFirstFrameCache[cleanKey] = decoded.first()
            return decoded
        }
        return listOf(banner.bitmap)
    }

    fun resolveAvatar(key: String, titleOverride: String? = null): BundledGiftedAvatar {
        val cleanKey = key.trim().lowercase()
        val cached = avatarCache[cleanKey]
        if (cached != null) {
            return if (titleOverride.isNullOrBlank()) cached else cached.copy(title = titleOverride)
        }
        val built = animatedAvatarSpecs[cleanKey]?.let { spec ->
            val fallback = buildFallbackPixelAvatar(cleanKey, titleOverride ?: spec.title)
            BundledGiftedAvatar(
                key = cleanKey,
                title = titleOverride?.takeIf { it.isNotBlank() } ?: spec.title,
                accentColor = Color(spec.accentArgb),
                bitmap = fallback.bitmap,
                spriteSheetAssetPath = spec.assetPath,
                frameWidth = spec.frameWidth,
                frameHeight = spec.frameHeight,
                frameCount = spec.frameCount,
                frameDurationMs = spec.frameDurationMs,
            )
        } ?: when (cleanKey) {
            "gift:neon_fox" -> buildNeonFoxAvatar()
            "gift:astral_bot" -> buildAstralBotAvatar()
            "gift:crimson_oni" -> buildCrimsonOniAvatar()
            "gift:golden_koi" -> buildGoldenKoiAvatar()
            else -> buildFallbackPixelAvatar(cleanKey, titleOverride ?: cleanKey)
        }
        avatarCache[cleanKey] = built
        return if (titleOverride.isNullOrBlank()) built else built.copy(title = titleOverride)
    }

    fun peekCachedAvatarFrames(key: String): List<ImageBitmap>? {
        val cleanKey = key.trim().lowercase()
        return avatarFramesCache[cleanKey]
    }

    fun peekCachedAvatarFirstFrame(key: String): ImageBitmap? {
        val cleanKey = key.trim().lowercase()
        return avatarFirstFrameCache[cleanKey] ?: avatarFramesCache[cleanKey]?.firstOrNull()
    }

    @Suppress("DEPRECATION")
    fun resolveAvatarFirstFrame(context: Context, key: String): ImageBitmap {
        val cleanKey = key.trim().lowercase()
        peekCachedAvatarFirstFrame(cleanKey)?.let { return it }

        val avatar = resolveAvatar(cleanKey)
        val assetPath = avatar.spriteSheetAssetPath
        if (assetPath.isNullOrBlank() || avatar.frameCount <= 1) {
            avatarFirstFrameCache[cleanKey] = avatar.bitmap
            return avatar.bitmap
        }

        val fw = avatar.frameWidth.coerceAtLeast(1)
        val fh = avatar.frameHeight.coerceAtLeast(1)
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decodedFirst = runCatching {
            openCosmeticStream(context, cleanKey, assetPath)?.use { stream ->
                val regionDecoder = BitmapRegionDecoder.newInstance(stream, false)
                try {
                    if (regionDecoder != null && regionDecoder.width >= fw && regionDecoder.height >= fh) {
                        regionDecoder.decodeRegion(Rect(0, 0, fw, fh), opts)?.asImageBitmap()
                    } else null
                } finally {
                    regionDecoder?.recycle()
                }
            }
        }.getOrNull() ?: runCatching {
            val sheet = openCosmeticStream(context, cleanKey, assetPath)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return@runCatching null
            try {
                if (sheet.width >= fw && sheet.height >= fh) {
                    Bitmap.createBitmap(sheet, 0, 0, fw, fh).asImageBitmap()
                } else null
            } finally {
                if (!sheet.isRecycled) sheet.recycle()
            }
        }.getOrNull()

        if (decodedFirst != null) {
            avatarFirstFrameCache[cleanKey] = decodedFirst
            return decodedFirst
        }
        return avatar.bitmap
    }

    suspend fun loadAvatarFirstFrameAsync(context: Context, key: String): ImageBitmap {
        peekCachedAvatarFirstFrame(key)?.let { return it }
        val appContext = context.applicationContext
        return withContext(Dispatchers.Default) {
            resolveAvatarFirstFrame(appContext, key)
        }
    }

    fun resolveAvatarFrames(context: Context, key: String): List<ImageBitmap> {
        val cleanKey = key.trim().lowercase()
        avatarFramesCache[cleanKey]?.let { return it }

        val avatar = resolveAvatar(cleanKey)
        val assetPath = avatar.spriteSheetAssetPath
        if (assetPath.isNullOrBlank() || avatar.frameCount <= 1) {
            val single = listOf(avatar.bitmap)
            avatarFramesCache[cleanKey] = single
            avatarFirstFrameCache[cleanKey] = avatar.bitmap
            return single
        }

        val decoded = runCatching {
            val opts = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val sheet = openCosmeticStream(context, cleanKey, assetPath)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return@runCatching null

            try {
                val fw = avatar.frameWidth.coerceAtLeast(1)
                val fh = avatar.frameHeight.coerceAtLeast(1)
                val maxFrames = (sheet.width / fw).coerceAtMost(avatar.frameCount)
                if (maxFrames <= 0 || sheet.height < fh) return@runCatching null

                ArrayList<ImageBitmap>(maxFrames).apply {
                    for (i in 0 until maxFrames) {
                        val frameBmp = Bitmap.createBitmap(sheet, i * fw, 0, fw, fh)
                        add(frameBmp.asImageBitmap())
                    }
                }
            } finally {
                if (!sheet.isRecycled) sheet.recycle()
            }
        }.getOrNull()

        if (!decoded.isNullOrEmpty()) {
            avatarFramesCache[cleanKey] = decoded
            avatarFirstFrameCache[cleanKey] = decoded.first()
            return decoded
        }
        return listOf(avatar.bitmap)
    }

    suspend fun loadAvatarFramesAsync(context: Context, key: String): List<ImageBitmap> {
        peekCachedAvatarFrames(key)?.let { return it }
        val appContext = context.applicationContext
        return withContext(Dispatchers.Default) {
            resolveAvatarFrames(appContext, key)
        }
    }

    private fun newPixelCanvas(w: Int, h: Int): Pair<Bitmap, Canvas> {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        return bmp to Canvas(bmp)
    }

    private fun Paint.pixelAt(canvas: Canvas, x: Int, y: Int, color: Int, w: Int = 1, h: Int = 1) {
        this.color = color
        canvas.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), this)
    }

    private data class FallbackBlock(
        val x: Int,
        val y: Int,
        val w: Int,
        val h: Int,
        val argb: Int,
    )

    private data class AnimatedBannerSpec(
        val title: String,
        val subtitle: String,
        val accentArgb: Long,
        val scrimArgb: Long,
        val midSkyArgb: Int,
        val groundArgb: Int,
        val assetPath: String,
        val accentBlocks: List<FallbackBlock>,
    )

    private val animatedBannerSpecs: Map<String, AnimatedBannerSpec> = mapOf(
        "pixel.neon_skyline" to AnimatedBannerSpec(
            title = "Neon Skyline",
            subtitle = "Animated Cyber Harbor Rain",
            accentArgb = 0xFF00F0FF,
            scrimArgb = 0xFF040B14,
            midSkyArgb = 0xFF0A202E.toInt(),
            groundArgb = 0xFF050E19.toInt(),
            assetPath = "banners/pixel_neon_skyline_180x40_24f.png",
            accentBlocks = listOf(
                FallbackBlock(91, 4, 22, 29, 0xFF050D16.toInt()),
                FallbackBlock(94, 7, 16, 7, 0xFF00F0FF.toInt()),
                FallbackBlock(119, 11, 5, 13, 0xFFFF2A85.toInt()),
                FallbackBlock(58, 24, 122, 2, 0xFF183446.toInt()),
                FallbackBlock(92, 22, 24, 2, 0xFF00F0FF.toInt()),
            ),
        ),
        "pixel.midnight_cinema" to AnimatedBannerSpec(
            title = "Midnight Cinema",
            subtitle = "Animated Velvet Premiere Palace",
            accentArgb = 0xFFFFB84D,
            scrimArgb = 0xFF0B0510,
            midSkyArgb = 0xFF200E26.toInt(),
            groundArgb = 0xFF09060E.toInt(),
            assetPath = "banners/pixel_midnight_cinema_180x40_24f.png",
            accentBlocks = listOf(
                FallbackBlock(72, 13, 76, 21, 0xFF26162A.toInt()),
                FallbackBlock(107, 2, 6, 16, 0xFF901834.toInt()),
                FallbackBlock(82, 18, 56, 6, 0xFFFFB84D.toInt()),
                FallbackBlock(100, 25, 20, 9, 0xFFD92B4B.toInt()),
                FallbackBlock(108, 27, 4, 6, 0xFFFFEEB8.toInt()),
            ),
        ),
        "pixel.starlight_arcade" to AnimatedBannerSpec(
            title = "Starlight Arcade",
            subtitle = "Animated Cosmic CRT Parlor",
            accentArgb = 0xFF36F5FF,
            scrimArgb = 0xFF0D061F,
            midSkyArgb = 0xFF27114E.toInt(),
            groundArgb = 0xFF0B0718.toInt(),
            assetPath = "banners/pixel_starlight_arcade_180x40_24f.png",
            accentBlocks = listOf(
                FallbackBlock(84, 8, 44, 6, 0xFFFFD84D.toInt()),
                FallbackBlock(70, 16, 80, 2, 0xFFFF4FD8.toInt()),
                FallbackBlock(76, 22, 10, 10, 0xFF36F5FF.toInt()),
                FallbackBlock(90, 22, 10, 10, 0xFFFF4FD8.toInt()),
                FallbackBlock(104, 22, 10, 10, 0xFF4DFF88.toInt()),
            ),
        ),
        "pixel.sunset_overdrive" to AnimatedBannerSpec(
            title = "Sunset Overdrive",
            subtitle = "Animated Outrun Coastal Highway",
            accentArgb = 0xFFFFB938,
            scrimArgb = 0xFF16071A,
            midSkyArgb = 0xFFB23034.toInt(),
            groundArgb = 0xFF0E0714.toInt(),
            assetPath = "banners/pixel_sunset_overdrive_180x40_24f.png",
            accentBlocks = listOf(
                FallbackBlock(116, 8, 24, 16, 0xFFFFB938.toInt()),
                FallbackBlock(0, 26, 180, 6, 0xFF4E162E.toInt()),
                FallbackBlock(82, 31, 24, 5, 0xFFA43456.toInt()),
                FallbackBlock(106, 35, 16, 1, 0xFFFFF099.toInt()),
                FallbackBlock(74, 15, 2, 18, 0xFF0F0614.toInt()),
            ),
        ),
        "pixel.midnight_tram" to AnimatedBannerSpec(
            title = "Midnight Tram",
            subtitle = "Animated Neo-Noir Skyline",
            accentArgb = 0xFF46D2FF,
            scrimArgb = 0xFF070B19,
            midSkyArgb = 0xFF0C1328.toInt(),
            groundArgb = 0xFF060A16.toInt(),
            assetPath = "banners/pixel_midnight_tram_180x40_24f.png",
            accentBlocks = listOf(
                FallbackBlock(92, 24, 28, 1, 0xFF203458.toInt()),
                FallbackBlock(98, 22, 12, 1, 0xFFFFB84D.toInt()),
                FallbackBlock(98, 23, 12, 1, 0xFF46D2FF.toInt()),
                FallbackBlock(120, 11, 16, 21, 0xFF101A34.toInt()),
                FallbackBlock(119, 12, 1, 7, 0xFF46D2FF.toInt()),
                FallbackBlock(125, 14, 8, 2, 0xFFFFB84D.toInt()),
            ),
        ),
        "pixel.rooftop_cinema" to AnimatedBannerSpec(
            title = "Rooftop Cinema",
            subtitle = "Animated Sunset Terrace",
            accentArgb = 0xFFFFB84D,
            scrimArgb = 0xFF160C20,
            midSkyArgb = 0xFF401C2E.toInt(),
            groundArgb = 0xFF120C16.toInt(),
            assetPath = "banners/pixel_rooftop_cinema_180x40_24f.png",
            accentBlocks = listOf(
                FallbackBlock(74, 15, 15, 14, 0xFF26161E.toInt()),
                FallbackBlock(80, 21, 4, 3, 0xFFFFB84D.toInt()),
                FallbackBlock(117, 13, 28, 14, 0xFF8462C4.toInt()),
                FallbackBlock(120, 15, 22, 9, 0xFFFFB84D.toInt()),
                FallbackBlock(102, 13, 2, 1, 0xFFFFE8AE.toInt()),
            ),
        ),
        "pixel.ocean_observatory" to AnimatedBannerSpec(
            title = "Ocean Observatory",
            subtitle = "Animated Abyssal Reef",
            accentArgb = 0xFF46D2FF,
            scrimArgb = 0xFF041216,
            midSkyArgb = 0xFF092C32.toInt(),
            groundArgb = 0xFF030D10.toInt(),
            assetPath = "banners/pixel_ocean_observatory_180x40_24f.png",
            accentBlocks = listOf(
                FallbackBlock(82, 15, 32, 17, 0xFF1C2A2E.toInt()),
                FallbackBlock(85, 18, 26, 11, 0xFF123844.toInt()),
                FallbackBlock(92, 26, 12, 2, 0xFFFFB84D.toInt()),
                FallbackBlock(128, 12, 8, 5, 0xFF46D2FF.toInt()),
                FallbackBlock(136, 19, 7, 4, 0xFF6EF2B7.toInt()),
            ),
        ),
        "pixel.alpine_station" to AnimatedBannerSpec(
            title = "Alpine Station",
            subtitle = "Animated Aurora Valley",
            accentArgb = 0xFFFFB84D,
            scrimArgb = 0xFF080F12,
            midSkyArgb = 0xFF0F1F23.toInt(),
            groundArgb = 0xFF070E12.toInt(),
            assetPath = "banners/pixel_alpine_station_180x40_24f.png",
            accentBlocks = listOf(
                FallbackBlock(64, 5, 62, 3, 0xFF36B276.toInt()),
                FallbackBlock(86, 15, 38, 4, 0xFFA4CEDE.toInt()),
                FallbackBlock(88, 19, 34, 12, 0xFF2A1A1C.toInt()),
                FallbackBlock(92, 22, 7, 5, 0xFFFFB84D.toInt()),
                FallbackBlock(106, 22, 7, 5, 0xFFFFB84D.toInt()),
            ),
        ),
        "pixel.zen_courtyard" to AnimatedBannerSpec(
            title = "Zen Courtyard",
            subtitle = "Animated Misty Bamboo Garden",
            accentArgb = 0xFFFFB84D,
            scrimArgb = 0xFF140C12,
            midSkyArgb = 0xFF321C26.toInt(),
            groundArgb = 0xFF081212.toInt(),
            assetPath = "banners/pixel_zen_courtyard_180x40_24f.png",
            accentBlocks = listOf(
                FallbackBlock(74, 11, 18, 4, 0xFF38A07E.toInt()),
                FallbackBlock(77, 15, 12, 13, 0xFF36161A.toInt()),
                FallbackBlock(90, 23, 38, 3, 0xFF602424.toInt()),
                FallbackBlock(103, 18, 4, 4, 0xFFFFB84D.toInt()),
                FallbackBlock(124, 9, 14, 4, 0xFFFF6B9D.toInt()),
            ),
        ),
    )

    private fun buildAnimatedSpriteBanner(
        key: String,
        spec: AnimatedBannerSpec,
    ): BundledPixelBanner {
        val w = 180
        val h = 40
        val (bmp, c) = newPixelCanvas(w, h)
        val p = Paint().apply { isAntiAlias = false }

        // Fallback frame matching palette & 180x40 safe-zone geometry if asset unavailable
        p.pixelAt(c, 0, 0, spec.scrimArgb.toInt(), w, 14)
        p.pixelAt(c, 0, 14, spec.midSkyArgb, w, 18)
        for (block in spec.accentBlocks) {
            p.pixelAt(c, block.x, block.y, block.argb, block.w, block.h)
        }
        p.pixelAt(c, 0, 32, spec.groundArgb, w, 8)

        return BundledPixelBanner(
            key = key,
            title = spec.title,
            subtitle = spec.subtitle,
            accentColor = Color(spec.accentArgb),
            scrimTint = Color(spec.scrimArgb),
            bitmap = bmp.asImageBitmap(),
            spriteSheetAssetPath = spec.assetPath,
            frameWidth = w,
            frameHeight = h,
            frameCount = 24,
            frameDurationMs = 100,
        )
    }

    private fun buildProceduralFallbackBanner(key: String, title: String): BundledPixelBanner {
        val w = 64
        val h = 24
        val (bmp, c) = newPixelCanvas(w, h)
        val p = Paint().apply { isAntiAlias = false }
        val seed = abs(key.hashCode())
        val hues = intArrayOf(0xFF46D2FF.toInt(), 0xFF6EF2B7.toInt(), 0xFFB388FF.toInt(), 0xFFFFB84D.toInt())
        val accent = hues[seed % hues.size]
        p.pixelAt(c, 0, 0, 0xFF0A0F1E.toInt(), w, h)
        for (i in 0 until 24) {
            val px = (seed + i * 17) % w
            val py = (seed + i * 7) % (h - 4)
            p.pixelAt(c, px, py, if (i % 3 == 0) accent else (0x55FFFFFF).toInt())
        }
        p.pixelAt(c, 0, h - 3, (accent and 0x00FFFFFF) or 0x55000000, w, 1)
        return BundledPixelBanner(
            key = key,
            title = title,
            subtitle = "Creator Pixel Backdrop",
            accentColor = Color(accent),
            scrimTint = Color(0xFF090D18),
            bitmap = bmp.asImageBitmap(),
        )
    }

    private fun buildNeonFoxAvatar(): BundledGiftedAvatar {
        val (bmp, c) = newPixelCanvas(16, 16)
        val p = Paint().apply { isAntiAlias = false }
        p.pixelAt(c, 0, 0, 0xFF0C1528.toInt(), 16, 16)
        // Fox ears & head silhouette
        p.pixelAt(c, 3, 2, 0xFFFF7A3D.toInt(), 2, 4)
        p.pixelAt(c, 11, 2, 0xFFFF7A3D.toInt(), 2, 4)
        p.pixelAt(c, 4, 5, 0xFFFF7A3D.toInt(), 8, 7)
        p.pixelAt(c, 5, 9, 0xFFF7EFE5.toInt(), 6, 4)
        p.pixelAt(c, 5, 7, 0xFF46D2FF.toInt(), 2, 2) // cyan visor eye
        p.pixelAt(c, 9, 7, 0xFF46D2FF.toInt(), 2, 2)
        p.pixelAt(c, 7, 11, 0xFF0C1528.toInt(), 2, 1)
        return BundledGiftedAvatar("gift:neon_fox", "Neon Fox", Color(0xFF46D2FF), bmp.asImageBitmap())
    }

    private fun buildAstralBotAvatar(): BundledGiftedAvatar {
        val (bmp, c) = newPixelCanvas(16, 16)
        val p = Paint().apply { isAntiAlias = false }
        p.pixelAt(c, 0, 0, 0xFF100E24.toInt(), 16, 16)
        p.pixelAt(c, 7, 1, 0xFFB388FF.toInt(), 2, 3)
        p.pixelAt(c, 4, 4, 0xFF28244A.toInt(), 8, 8)
        p.pixelAt(c, 5, 6, 0xFF6EF2FF.toInt(), 6, 3)
        p.pixelAt(c, 6, 7, 0xFFFFFFFF.toInt(), 1, 1)
        p.pixelAt(c, 9, 7, 0xFFFFFFFF.toInt(), 1, 1)
        p.pixelAt(c, 6, 10, 0xFFB388FF.toInt(), 4, 1)
        return BundledGiftedAvatar("gift:astral_bot", "Astral Bot", Color(0xFFB388FF), bmp.asImageBitmap())
    }

    private fun buildCrimsonOniAvatar(): BundledGiftedAvatar {
        val (bmp, c) = newPixelCanvas(16, 16)
        val p = Paint().apply { isAntiAlias = false }
        p.pixelAt(c, 0, 0, 0xFF1C0910.toInt(), 16, 16)
        p.pixelAt(c, 4, 2, 0xFFF5ECE0.toInt(), 2, 3) // left horn
        p.pixelAt(c, 10, 2, 0xFFF5ECE0.toInt(), 2, 3) // right horn
        p.pixelAt(c, 3, 5, 0xFFD93848.toInt(), 10, 8)
        p.pixelAt(c, 5, 7, 0xFFFFD166.toInt(), 2, 2)
        p.pixelAt(c, 9, 7, 0xFFFFD166.toInt(), 2, 2)
        p.pixelAt(c, 5, 11, 0xFFF5ECE0.toInt(), 1, 2)
        p.pixelAt(c, 10, 11, 0xFFF5ECE0.toInt(), 1, 2)
        return BundledGiftedAvatar("gift:crimson_oni", "Crimson Oni", Color(0xFFD93848), bmp.asImageBitmap())
    }

    private fun buildGoldenKoiAvatar(): BundledGiftedAvatar {
        val (bmp, c) = newPixelCanvas(16, 16)
        val p = Paint().apply { isAntiAlias = false }
        p.pixelAt(c, 0, 0, 0xFF0A1B2E.toInt(), 16, 16)
        p.pixelAt(c, 3, 11, (0x3346D2FF).toInt(), 10, 2)
        p.pixelAt(c, 4, 6, 0xFFFFB84D.toInt(), 8, 5)
        p.pixelAt(c, 6, 4, 0xFFFF7A45.toInt(), 4, 3)
        p.pixelAt(c, 5, 7, 0xFFFFFFFF.toInt(), 2, 2)
        p.pixelAt(c, 11, 5, 0xFFFFD166.toInt(), 3, 5)
        return BundledGiftedAvatar("gift:golden_koi", "Golden Koi", Color(0xFFFFB84D), bmp.asImageBitmap())
    }

    private fun buildFallbackPixelAvatar(key: String, title: String): BundledGiftedAvatar {
        val (bmp, c) = newPixelCanvas(16, 16)
        val p = Paint().apply { isAntiAlias = false }
        val seed = abs(key.hashCode())
        val accent = intArrayOf(0xFF46D2FF.toInt(), 0xFFFFB84D.toInt(), 0xFF6EF2B7.toInt(), 0xFFB388FF.toInt())[seed % 4]
        p.pixelAt(c, 0, 0, 0xFF0E1324.toInt(), 16, 16)
        p.pixelAt(c, 4, 4, accent, 8, 8)
        p.pixelAt(c, 6, 6, 0xFF0E1324.toInt(), 4, 4)
        return BundledGiftedAvatar(key, title, Color(accent), bmp.asImageBitmap())
    }
}
