package com.kuneplay.app.ui.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.semantics.contentDescription as a11yContentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.kuneplay.app.data.profile.CustomAvatarRepository
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Universal circular profile avatar component for Kuneplay.
 * Resolves the 15 bundled preset avatars (5 anime, 5 donghua, 5 film) from assets/profiles/,
 * custom cropped user uploads, Creator Gift avatars, and URI schemes.
 */
@Composable
fun ProfileAvatarImage(
    avatarId: String,
    modifier: Modifier = Modifier,
    size: Dp = Dimens.spacing48,
    borderColor: Color? = null,
    borderWidth: Dp = 2.dp,
    contentDescription: String? = "Profile Avatar",
    animate: Boolean = true,
) {
    val context = LocalContext.current
    val entitlements = com.kuneplay.app.data.gifts.LocalEntitlements.current

    val cleanGiftedKey = remember(avatarId) {
        if (avatarId.startsWith("gift:")) {
            com.kuneplay.app.core.gifts.CosmeticSanitizer.sanitizeCosmeticKey(avatarId)
        } else {
            null
        }
    }
    val unlockedGiftedAvatar = remember(cleanGiftedKey, entitlements) {
        if (cleanGiftedKey != null && entitlements.hasCosmetic(com.kuneplay.app.core.gifts.CosmeticSlot.AVATAR_PRESET, cleanGiftedKey)) {
            entitlements.findCosmetic(com.kuneplay.app.core.gifts.CosmeticSlot.AVATAR_PRESET, cleanGiftedKey)
                ?: com.kuneplay.app.core.gifts.UnlockedCosmeticItem(
                    slot = com.kuneplay.app.core.gifts.CosmeticSlot.AVATAR_PRESET,
                    key = cleanGiftedKey,
                    label = cleanGiftedKey,
                )
        } else {
            null
        }
    }
    val effectiveAvatarId = if (cleanGiftedKey != null && unlockedGiftedAvatar == null) {
        com.kuneplay.app.data.profile.DEFAULT_AVATAR_ID
    } else if (unlockedGiftedAvatar != null) {
        avatarId
    } else {
        com.kuneplay.app.data.profile.normalizeProfileAvatarId(avatarId)
    }

    val imageModel: Any? = remember(effectiveAvatarId, unlockedGiftedAvatar) {
        if (unlockedGiftedAvatar != null) {
            null
        } else when {
            effectiveAvatarId.startsWith("custom:") -> {
                val fileName = effectiveAvatarId.removePrefix("custom:")
                val file = CustomAvatarRepository.getAvatarFile(context, fileName)
                if (file.exists()) file else "file:///android_asset/${com.kuneplay.app.data.profile.DEFAULT_AVATAR_ASSET_PATH}"
            }
            effectiveAvatarId.startsWith("file://") || effectiveAvatarId.startsWith("content://") -> {
                effectiveAvatarId
            }
            effectiveAvatarId.startsWith("/") -> {
                val file = java.io.File(effectiveAvatarId)
                if (file.exists()) file else "file:///android_asset/${com.kuneplay.app.data.profile.DEFAULT_AVATAR_ASSET_PATH}"
            }
            else -> {
                "file:///android_asset/${com.kuneplay.app.data.profile.getProfileAvatarAssetPath(effectiveAvatarId)}"
            }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .aspectRatio(1f)
            .clip(CircleShape)
            .then(
                if (borderColor != null && borderWidth > 0.dp) {
                    Modifier.border(borderWidth, borderColor, CircleShape)
                } else {
                    Modifier
                }
            )
            .background(EuthopiarColors.SurfaceLow),
        contentAlignment = Alignment.Center,
    ) {
        if (avatarId.isBlank()) {
            AvatarPlaceholderBox(size = size, contentDescription = contentDescription)
        } else if (unlockedGiftedAvatar != null) {
            GiftedAvatarThumbnail(
                avatarKey = unlockedGiftedAvatar.key,
                label = unlockedGiftedAvatar.label,
                artUrl = unlockedGiftedAvatar.artUrl,
                contentDescription = contentDescription,
                animate = animate,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (imageModel != null) {
            var isLoadError by remember(imageModel) { mutableStateOf(false) }
            if (isLoadError) {
                AvatarPlaceholderBox(size = size, contentDescription = contentDescription)
            } else {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(imageModel)
                        .build(),
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    onError = { isLoadError = true },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            AvatarPlaceholderBox(size = size, contentDescription = contentDescription)
        }
    }
}

@Composable
fun GiftedAvatarThumbnail(
    avatarKey: String,
    label: String,
    artUrl: String? = null,
    contentDescription: String? = label,
    animate: Boolean = true,
    usePreviewTeaser: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val vaultRevision by com.kuneplay.app.core.gifts.SupporterVaultRegistry.bridge.vaultRevision.collectAsState()
    val isAnimatedSprite = remember(avatarKey, artUrl) {
        artUrl.isNullOrBlank() && com.kuneplay.app.data.gifts.PixelArtCatalog.isAnimatedAvatar(avatarKey)
    }

    if (isAnimatedSprite) {
        val hasCachedVaultSheet = remember(avatarKey, vaultRevision) {
            com.kuneplay.app.data.gifts.PixelArtCatalog.resolveCachedVaultFile(avatarKey) != null
        }
        val previewTeaserUrl = remember(avatarKey, usePreviewTeaser, hasCachedVaultSheet) {
            if (usePreviewTeaser && !hasCachedVaultSheet) {
                com.kuneplay.app.data.gifts.PixelArtCatalog.resolvePreviewTeaserUrl(avatarKey)
            } else {
                null
            }
        }
        var previewTeaserFailed by remember(previewTeaserUrl) { mutableStateOf(false) }

        if (previewTeaserUrl != null && !previewTeaserFailed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(previewTeaserUrl)
                    .size(192)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.None,
                onError = { previewTeaserFailed = true },
                modifier = modifier,
            )
            return
        }

        val bundledAvatar = remember(avatarKey, label) {
            com.kuneplay.app.data.gifts.PixelArtCatalog.resolveAvatar(avatarKey, label)
        }
        AnimatedPixelAvatarImage(
            bundled = bundledAvatar,
            animate = animate,
            vaultRevision = vaultRevision,
            contentDescription = contentDescription,
            modifier = modifier,
        )
        return
    }

    val resolvedAssetOrRemoteModel: Any? = remember(avatarKey, artUrl, usePreviewTeaser, vaultRevision) {
        artUrl?.takeIf { it.isNotBlank() }
            ?: com.kuneplay.app.data.gifts.PixelArtCatalog.resolveCachedVaultFile(avatarKey)
            ?: (if (usePreviewTeaser) com.kuneplay.app.data.gifts.PixelArtCatalog.resolvePreviewTeaserUrl(avatarKey) else null)
            ?: com.kuneplay.app.data.gifts.PixelArtCatalog.resolveBundledAvatarAssetUri(avatarKey)
    }
    var useSpriteFallback by remember(resolvedAssetOrRemoteModel, vaultRevision) { mutableStateOf(false) }

    if (resolvedAssetOrRemoteModel != null && !useSpriteFallback) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(resolvedAssetOrRemoteModel)
                .size(192)
                .build(),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            onError = { useSpriteFallback = true },
            modifier = modifier,
        )
    } else {
        val bundledSprite = remember(avatarKey, label) {
            com.kuneplay.app.data.gifts.PixelArtCatalog.resolveAvatar(avatarKey, label)
        }
        Image(
            bitmap = bundledSprite.bitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.None,
            modifier = modifier,
        )
    }
}

/**
 * Draw-only nearest-neighbor sprite animator for protected/bundled pixel-art avatars.
 * Decodes frames off the Main Thread and honors `LocalReduceMotion`.
 */
@Composable
private fun AnimatedPixelAvatarImage(
    bundled: com.kuneplay.app.data.gifts.BundledGiftedAvatar,
    animate: Boolean,
    vaultRevision: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val wantsAnimation = animate && !reduceMotion && bundled.frameCount > 1 && !bundled.spriteSheetAssetPath.isNullOrBlank()

    val initialFrames = remember(bundled.key, wantsAnimation, vaultRevision) {
        if (wantsAnimation) {
            com.kuneplay.app.data.gifts.PixelArtCatalog.peekCachedAvatarFrames(bundled.key)
                ?: com.kuneplay.app.data.gifts.PixelArtCatalog.peekCachedAvatarFirstFrame(bundled.key)?.let(::listOf)
                ?: listOf(bundled.bitmap)
        } else {
            listOf(com.kuneplay.app.data.gifts.PixelArtCatalog.peekCachedAvatarFirstFrame(bundled.key) ?: bundled.bitmap)
        }
    }

    val frames by produceState(
        initialValue = initialFrames,
        key1 = bundled.key,
        key2 = wantsAnimation,
        key3 = vaultRevision,
    ) {
        value = if (wantsAnimation) {
            com.kuneplay.app.data.gifts.PixelArtCatalog.loadAvatarFramesAsync(context, bundled.key)
        } else {
            listOf(com.kuneplay.app.data.gifts.PixelArtCatalog.loadAvatarFirstFrameAsync(context, bundled.key))
        }
    }

    val shouldAnimate = wantsAnimation && frames.size > 1
    val frameIndexState = remember(bundled.key, frames.size) { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    if (shouldAnimate) {
        val frameMs = bundled.frameDurationMs.toLong().coerceAtLeast(32L)
        LaunchedEffect(bundled.key, frames.size, frameMs, lifecycleOwner) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                delay(280L)
                while (isActive) {
                    delay(frameMs)
                    frameIndexState.intValue = (frameIndexState.intValue + 1) % frames.size
                }
            }
        }
    }

    Canvas(
        modifier = modifier
            .clipToBounds()
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { a11yContentDescription = contentDescription }
                } else {
                    Modifier
                }
            )
    ) {
        val idx = if (shouldAnimate) frameIndexState.intValue.coerceIn(0, frames.lastIndex) else 0
        val activeFrame = frames[idx]
        val srcW = activeFrame.width.coerceAtLeast(1)
        val srcH = activeFrame.height.coerceAtLeast(1)
        val scale = max(size.width / srcW.toFloat(), size.height / srcH.toFloat())
        val dstW = (srcW * scale).roundToInt().coerceAtLeast(1)
        val dstH = (srcH * scale).roundToInt().coerceAtLeast(1)
        val dstX = ((size.width - dstW) * 0.5f).roundToInt()
        val dstY = ((size.height - dstH) * 0.5f).roundToInt()
        drawImage(
            image = activeFrame,
            dstOffset = IntOffset(dstX, dstY),
            dstSize = IntSize(dstW, dstH),
            filterQuality = FilterQuality.None,
        )
    }
}

@Composable
private fun AvatarPlaceholderBox(
    size: Dp,
    contentDescription: String?
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EuthopiarColors.SurfaceSubtle)
            .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Person,
            contentDescription = contentDescription,
            tint = EuthopiarColors.TextWhite54,
            modifier = Modifier.size(size * 0.5f)
        )
    }
}
