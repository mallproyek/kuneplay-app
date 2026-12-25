package com.kuneplay.app.ui.gifts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.semantics.contentDescription as a11yContentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.roundToInt
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.kuneplay.app.core.gifts.CosmeticSlot
import com.kuneplay.app.core.gifts.SupporterVaultRegistry
import com.kuneplay.app.data.gifts.BundledPixelBanner
import com.kuneplay.app.data.gifts.LocalEntitlements
import com.kuneplay.app.data.gifts.PixelArtCatalog
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.ShapeFull
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Renders an unlocked pixel-art scene cleanly inside any showcase container
 * (Settings Google Card, Settings Account Row, Home Header, Profile Switcher)
 * using nearest-neighbor (`FilterQuality.None`) pixel scaling and calibrated dark scrims
 * so overlaid white text remains crisp and high-contrast.
 */
@Composable
fun PixelArtBannerBackdrop(
    bannerKey: String?,
    modifier: Modifier = Modifier,
    requireEntitlementCheck: Boolean = true,
    animate: Boolean = true,
    usePreviewTeaser: Boolean = false,
    topScrimAlpha: Float = 0.42f,
    bottomScrimAlpha: Float = 0.68f,
    horizontalLeftScrimAlpha: Float = 0.56f,
    showBottomAccentHairline: Boolean = true,
) {
    if (bannerKey.isNullOrBlank()) return
    val entitlements = LocalEntitlements.current
    if (requireEntitlementCheck && !entitlements.hasCosmetic(CosmeticSlot.PIXEL_BANNER, bannerKey)) {
        return
    }

    val unlockedItem = entitlements.findCosmetic(CosmeticSlot.PIXEL_BANNER, bannerKey)
    val bundled = remember(bannerKey, unlockedItem?.label) {
        PixelArtCatalog.resolveBanner(bannerKey, unlockedItem?.label)
    }

    Box(modifier = modifier) {
        PixelBannerBitmapImage(
            bundled = bundled,
            remoteArtUrl = unlockedItem?.artUrl,
            animate = animate,
            usePreviewTeaser = usePreviewTeaser,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )

        // Calibrated left-weighted + vertical obsidian scrims preserve legibility over bright pixels
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to bundled.scrimTint.copy(alpha = horizontalLeftScrimAlpha),
                        0.55f to bundled.scrimTint.copy(alpha = horizontalLeftScrimAlpha * 0.45f),
                        1.0f to Color.Transparent
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = topScrimAlpha),
                        1.0f to Color.Black.copy(alpha = bottomScrimAlpha)
                    )
                )
        )

        if (showBottomAccentHairline) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(EuthopiarGlassTokens.HairlineWidth)
                    .background(
                        Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            0.18f to bundled.accentColor.copy(alpha = 0.28f),
                            0.55f to bundled.accentColor.copy(alpha = 0.50f),
                            0.88f to bundled.accentColor.copy(alpha = 0.22f),
                            1.0f to Color.Transparent
                        )
                    )
            )
        }
    }
}

/**
 * Shared nearest-neighbor pixel banner renderer. Plays multi-frame asset sprite sheets
 * smoothly unless [animate] is false or system Reduced Motion is active.
 */
@Composable
fun PixelBannerBitmapImage(
    bundled: BundledPixelBanner,
    remoteArtUrl: String? = null,
    animate: Boolean = true,
    usePreviewTeaser: Boolean = false,
    contentDescription: String? = bundled.title,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val vaultRevision by SupporterVaultRegistry.bridge.vaultRevision.collectAsState()

    if (!remoteArtUrl.isNullOrBlank()) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(remoteArtUrl)
                .build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.None,
            modifier = modifier,
        )
        return
    }

    val hasCachedVaultSheet = remember(bundled.key, vaultRevision) {
        PixelArtCatalog.resolveCachedVaultFile(bundled.key) != null
    }
    val previewTeaserUrl = remember(bundled.key, usePreviewTeaser, hasCachedVaultSheet) {
        if (usePreviewTeaser && !hasCachedVaultSheet) {
            PixelArtCatalog.resolvePreviewTeaserUrl(bundled.key)
        } else {
            null
        }
    }
    var previewTeaserFailed by remember(previewTeaserUrl) { mutableStateOf(false) }

    if (previewTeaserUrl != null && !previewTeaserFailed) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(previewTeaserUrl)
                .build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.None,
            onError = { previewTeaserFailed = true },
            modifier = modifier,
        )
        return
    }

    val wantsAnimation = animate && !reduceMotion && bundled.frameCount > 1 && !bundled.spriteSheetAssetPath.isNullOrBlank()

    // Non-blocking frame loading: static thumbnails decode ONLY frame 0 on a background thread;
    // animated showcases decode full sprite sheets off-thread so navigation transitions stay 60-120 FPS.
    val initialFrames = remember(bundled.key, wantsAnimation, vaultRevision) {
        if (wantsAnimation) {
            PixelArtCatalog.peekCachedBannerFrames(bundled.key)
                ?: PixelArtCatalog.peekCachedBannerFirstFrame(bundled.key)?.let(::listOf)
                ?: listOf(bundled.bitmap)
        } else {
            listOf(PixelArtCatalog.peekCachedBannerFirstFrame(bundled.key) ?: bundled.bitmap)
        }
    }

    val frames by produceState(
        initialValue = initialFrames,
        key1 = bundled.key,
        key2 = wantsAnimation,
        key3 = vaultRevision,
    ) {
        value = if (wantsAnimation) {
            PixelArtCatalog.loadBannerFramesAsync(context, bundled.key)
        } else {
            listOf(PixelArtCatalog.loadBannerFirstFrameAsync(context, bundled.key))
        }
    }

    val shouldAnimate = wantsAnimation && frames.size > 1
    val frameIndexState = remember(bundled.key, frames.size) { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    if (shouldAnimate) {
        val frameMs = bundled.frameDurationMs.toLong().coerceAtLeast(32L)
        LaunchedEffect(bundled.key, frames.size, frameMs, lifecycleOwner) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Let lateral screen push settle smoothly before starting the 10 FPS frame loop
                delay(280L)
                while (isActive) {
                    delay(frameMs)
                    frameIndexState.intValue = (frameIndexState.intValue + 1) % frames.size
                }
            }
        }
    }

    // Draw-phase frame lookup: ticking frameIndexState repaints Canvas directly with zero recompositions
    val semanticsModifier = if (!contentDescription.isNullOrBlank()) {
        Modifier.semantics { a11yContentDescription = contentDescription }
    } else Modifier

    Canvas(
        modifier = modifier
            .clipToBounds()
            .then(semanticsModifier)
    ) {
        val idx = if (shouldAnimate) frameIndexState.intValue else 0
        val bmp = frames.getOrElse(idx) { bundled.bitmap }
        val srcW = bmp.width.coerceAtLeast(1).toFloat()
        val srcH = bmp.height.coerceAtLeast(1).toFloat()
        val dstW = size.width
        val dstH = size.height
        if (dstW < 1f || dstH < 1f) return@Canvas
        val scale = max(dstW / srcW, dstH / srcH)
        val drawnW = (srcW * scale).roundToInt().coerceAtLeast(1)
        val drawnH = (srcH * scale).roundToInt().coerceAtLeast(1)
        val offsetX = ((dstW - drawnW) * 0.5f).roundToInt()
        val offsetY = ((dstH - drawnH) * 0.5f).roundToInt()
        drawImage(
            image = bmp,
            dstOffset = IntOffset(offsetX, offsetY),
            dstSize = IntSize(drawnW, drawnH),
            filterQuality = FilterQuality.None,
        )
    }
}
