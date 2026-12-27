package com.kuneplay.app.ui.gifts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.core.gifts.CosmeticSanitizer
import com.kuneplay.app.core.gifts.CosmeticSlot
import com.kuneplay.app.core.gifts.GiftCategory
import com.kuneplay.app.core.gifts.GiftEntitlement
import com.kuneplay.app.core.gifts.GiftGrantRecord
import com.kuneplay.app.core.gifts.UnlockedCosmeticItem
import com.kuneplay.app.data.gifts.GiftManager
import com.kuneplay.app.data.gifts.LocalEntitlements
import com.kuneplay.app.data.gifts.PixelArtCatalog
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.profile.ProfileRepository
import com.kuneplay.app.data.profile.UserProfile
import com.kuneplay.app.ui.components.IsolateSeparateWindowOverlayLocals
import com.kuneplay.app.ui.components.RegisterInWindowGlassOverlay
import com.kuneplay.app.ui.components.rememberWindowSafeGlassOverlayHost
import com.kuneplay.app.ui.profile.GiftedAvatarThumbnail
import com.kuneplay.app.ui.profile.ProfileAvatarImage
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.GoldAccent
import com.kuneplay.app.ui.theme.HudExitEasing
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalLiquidLightState
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.glassElevationShadow
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

fun categoryAccentColor(category: GiftCategory, overrideHex: String? = null): Color {
    val cleanHex = overrideHex?.takeIf { CosmeticSanitizer.sanitizeHexColor(it, "") == it.trim() }
    if (cleanHex != null) {
        runCatching { return Color(android.graphics.Color.parseColor(cleanHex)) }
    }
    return when (category) {
        GiftCategory.SUPPORTER -> GoldAccent
        GiftCategory.GOODWILL -> Color(0xFFE5D5B5)
        GiftCategory.COMMUNITY -> Color(0xFFDCE4F2)
    }
}

fun categoryDisplayBadge(category: GiftCategory, customBadge: String? = null): String {
    if (!customBadge.isNullOrBlank()) return customBadge.trim()
    return when (category) {
        GiftCategory.COMMUNITY -> "Community Drop"
        GiftCategory.GOODWILL -> "Creator Gift"
        GiftCategory.SUPPORTER -> "Supporter Perk"
    }
}

fun formatGiftExpirySummary(expiresAtMs: Long?): String {
    if (expiresAtMs == null) return "Lifetime keepsake"
    val df = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    return "Active until ${df.format(Date(expiresAtMs))}"
}

fun GiftGrantRecord.hasEquippableCosmetics(): Boolean =
    GiftManager.grantHasEquippableCosmetics(this)

private fun formatCosmeticTitle(label: String, key: String): String =
    label.ifBlank { key }.replace("Premium Avatar ", "Edition ")

/**
 * Shared in-window (or separate-window fallback) Liquid/Frosted glass modal shell for cosmetic popups.
 */
@Composable
private fun CosmeticGlassModalHost(
    onDismiss: () -> Unit,
    content: @Composable (animateDismiss: () -> Unit) -> Unit,
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val dialogProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            dialogProgress.snapTo(1f)
        } else {
            dialogProgress.animateTo(
                targetValue = 1f,
                animationSpec = if (isLiquidGlass) {
                    EuthopiarMotionTokens.SpringLiquidDialogEnter
                } else {
                    EuthopiarMotionTokens.SpringDialogScale
                },
            )
        }
    }

    val animateDismiss: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            if (reduceMotion) {
                onDismiss()
            } else {
                coroutineScope.launch {
                    dialogProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = Motion.DurationExit, easing = HudExitEasing),
                    )
                    onDismiss()
                }
            }
        }
    }

    val animValue = dialogProgress.value.coerceIn(0f, 1.05f)
    val initialScale = if (isLiquidGlass) {
        EuthopiarMotionTokens.LiquidDialogInitialScale
    } else {
        EuthopiarMotionTokens.DialogInitialScale
    }
    val cardScale = if (reduceMotion) 1f else initialScale + (1f - initialScale) * animValue
    val cardTranslationY = if (reduceMotion) 0f else {
        (1f - animValue).coerceIn(0f, 1f) * with(density) { (if (isLiquidGlass) 14.dp else 10.dp).toPx() }
    }
    val cardAlpha = if (reduceMotion) 1f else animValue.coerceIn(0f, 1f)
    val targetScrim = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimAlpha else EuthopiarGlassTokens.ScrimAlpha
    val scrimTint = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimTint else Color.Black
    val scrimAlpha = if (reduceMotion) targetScrim else (targetScrim * animValue).coerceIn(0f, targetScrim)

    val renderModal: @Composable (HazeState?) -> Unit = { activeHaze ->
        val windowDims = rememberWindowDimensions()
        val maxCardHeight = (windowDims.heightDp * if (windowDims.isCompactHeight) 0.90f else 0.84f)
            .coerceAtLeast(320.dp)
            .coerceAtMost(680.dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimTint.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = animateDismiss,
                )
                .safeDrawingPadding()
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing16),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = if (windowDims.isWideViewport) 500.dp else 440.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxCardHeight)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        translationY = cardTranslationY
                        alpha = cardAlpha
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .glassElevationShadow(
                        cornerRadius = EuthopiarGlassTokens.RadiusDialog,
                        elevationAlpha = if (isLiquidGlass) 0.38f else 0.24f,
                        ambientBlur = 22.dp,
                        ambientDrop = 10.dp,
                    )
                    .euthopiarGlassCard(
                        shape = ShapeDialog,
                        hazeState = activeHaze,
                        isAmoled = isAmoled,
                        useSpecularBrush = true,
                    ),
            ) {
                content(animateDismiss)
            }
        }
    }

    val overlayHost = rememberWindowSafeGlassOverlayHost()
    val overlayKey = remember { Any() }

    if (overlayHost != null) {
        BackHandler { animateDismiss() }
        RegisterInWindowGlassOverlay(
            host = overlayHost,
            key = overlayKey,
            visible = true,
        ) { hostHaze ->
            renderModal(hostHaze)
        }
    } else {
        Dialog(
            onDismissRequest = animateDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            IsolateSeparateWindowOverlayLocals {
                ApplyWindowBlurEffect(dismissing = isDismissing)
                renderModal(null)
            }
        }
    }
}

/**
 * Redesigned obsidian-gold post-redeem / full-access unboxing modal.
 * Showcases unlocked Pixel Scenes and Collector Avatars on a live stage with visual thumbnails
 * and effortless 1-tap equipping (single profile) or household profile selection.
 */
@Composable
fun PostUnboxEquipDialog(
    grant: GiftGrantRecord,
    onDismiss: () -> Unit,
    onEquippedFeedback: (String) -> Unit,
) {
    val entitlements = LocalEntitlements.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current

    val equippableCosmetics = remember(grant, entitlements) {
        val explicit = grant.entitlements.filterIsInstance<GiftEntitlement.CosmeticUnlock>()
        val raw = if (explicit.isNotEmpty()) {
            explicit
        } else if (grant.hasEquippableCosmetics()) {
            val bundled by lazy(LazyThreadSafetyMode.NONE) {
                PixelArtCatalog.allBundledCosmeticDescriptors()
            }
            val banners = if (entitlements.hasAllCosmeticsAccess) {
                entitlements.unlockedPixelBanners().ifEmpty {
                    bundled[CosmeticSlot.PIXEL_BANNER].orEmpty()
                }
            } else {
                bundled[CosmeticSlot.PIXEL_BANNER].orEmpty()
            }
            val avatars = if (entitlements.hasAllCosmeticsAccess) {
                entitlements.unlockedAvatars().ifEmpty {
                    bundled[CosmeticSlot.AVATAR_PRESET].orEmpty()
                }
            } else {
                bundled[CosmeticSlot.AVATAR_PRESET].orEmpty()
            }
            (banners + avatars).map { item ->
                GiftEntitlement.CosmeticUnlock(
                    slot = item.slot,
                    key = item.key,
                    label = item.label,
                    artUrl = item.artUrl,
                    thumbnailUrl = item.thumbnailUrl,
                    exclusivePerProfile = item.exclusivePerProfile,
                )
            }
        } else {
            emptyList()
        }
        raw.distinctBy { ent ->
            val normKey = CosmeticSanitizer.sanitizeCosmeticKey(ent.key) ?: ent.key.trim().lowercase()
            ent.slot to normKey
        }
    }

    val sceneItems = remember(equippableCosmetics) {
        equippableCosmetics.filter { it.slot == CosmeticSlot.PIXEL_BANNER }
    }
    val avatarItems = remember(equippableCosmetics) {
        equippableCosmetics.filter { it.slot == CosmeticSlot.AVATAR_PRESET }
    }
    val activeSlots = remember(sceneItems, avatarItems) {
        buildList {
            if (sceneItems.isNotEmpty()) add(CosmeticSlot.PIXEL_BANNER)
            if (avatarItems.isNotEmpty()) add(CosmeticSlot.AVATAR_PRESET)
        }
    }
    val hasMultipleSlots = activeSlots.size > 1
    val isFullCollection = activeSlots.size >= 2 && equippableCosmetics.size >= 6

    val nonCosmeticLabels = remember(grant) {
        grant.entitlements.mapNotNull { ent ->
            when (ent) {
                is GiftEntitlement.BadgeGrant -> ent.label.ifBlank { ent.key }
                is GiftEntitlement.FeatureUnlock -> ent.label.ifBlank { ent.key }
                is GiftEntitlement.QuotaOverride -> ent.label.ifBlank { "${ent.key}: ${ent.limit}" }
                else -> null
            }
        }
    }

    val profiles by ProfileRepository.profiles.collectAsState()
    val activeProfileId by ProfileRepository.activeProfileId.collectAsState()
    val activeProfile = remember(profiles, activeProfileId) {
        profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
    }

    var activeSlotTab by remember(grant.id) {
        mutableStateOf(
            if (sceneItems.isNotEmpty()) CosmeticSlot.PIXEL_BANNER else CosmeticSlot.AVATAR_PRESET
        )
    }
    var selectedSceneIndex by remember(grant.id) { mutableIntStateOf(0) }
    var selectedAvatarIndex by remember(grant.id) { mutableIntStateOf(0) }
    var pendingTransfer by remember(grant.id) { mutableStateOf<Pair<UserProfile, UserProfile>?>(null) }

    val activeList = when (activeSlotTab) {
        CosmeticSlot.PIXEL_BANNER -> sceneItems
        CosmeticSlot.AVATAR_PRESET -> avatarItems
    }
    val activeIndex = when (activeSlotTab) {
        CosmeticSlot.PIXEL_BANNER -> selectedSceneIndex
        CosmeticSlot.AVATAR_PRESET -> selectedAvatarIndex
    }
    val selectedCosmetic = activeList.getOrNull(activeIndex) ?: equippableCosmetics.firstOrNull()

    LaunchedEffect(activeSlotTab, selectedSceneIndex, selectedAvatarIndex) {
        pendingTransfer = null
    }

    val accentColor = remember(grant) {
        categoryAccentColor(grant.categoryEnum, grant.presentation.accentHex)
    }
    val stageBadgeLabel = remember(grant, isFullCollection) {
        if (isFullCollection) "Full Access" else categoryDisplayBadge(grant.categoryEnum, grant.presentation.badgeText)
    }

    CosmeticGlassModalHost(onDismiss = onDismiss) { animateDismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            // 1. Live Edge-to-Edge Hero Stage
            if (selectedCosmetic != null) {
                val cleanKey = CosmeticSanitizer.sanitizeCosmeticKey(selectedCosmetic.key) ?: selectedCosmetic.key
                val previewBannerKey = if (selectedCosmetic.slot == CosmeticSlot.PIXEL_BANNER) {
                    cleanKey
                } else {
                    sceneItems.getOrNull(selectedSceneIndex)?.let {
                        CosmeticSanitizer.sanitizeCosmeticKey(it.key) ?: it.key
                    } ?: activeProfile?.equippedPixelBannerKey()
                }
                val previewAvatarKey = if (selectedCosmetic.slot == CosmeticSlot.AVATAR_PRESET) {
                    cleanKey
                } else {
                    activeProfile?.avatarId ?: com.kuneplay.app.data.profile.DEFAULT_AVATAR_ID
                }

                CosmeticHeroStage(
                    badgeLabel = stageBadgeLabel,
                    accentColor = accentColor,
                    slot = selectedCosmetic.slot,
                    bannerKey = previewBannerKey,
                    avatarKey = previewAvatarKey,
                    avatarArtUrl = if (selectedCosmetic.slot == CosmeticSlot.AVATAR_PRESET) selectedCosmetic.artUrl else null,
                    profileName = activeProfile?.name ?: "Your profile",
                    itemTitle = formatCosmeticTitle(selectedCosmetic.label, cleanKey),
                    reduceMotion = reduceMotion,
                    onClose = animateDismiss,
                )
            } else {
                // Non-cosmetic perk/badge header stage
                NonCosmeticCelebrationHeader(
                    badgeLabel = stageBadgeLabel,
                    accentColor = accentColor,
                    onClose = animateDismiss,
                )
            }

            // 2. Modal Body Content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing16),
            ) {
                Text(
                    text = grant.title,
                    style = AppGlassTypography.sheetTitle.copy(fontSize = 20.sp),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                val unlockSummary = remember(sceneItems.size, avatarItems.size, nonCosmeticLabels, selectedCosmetic) {
                    buildString {
                        val parts = mutableListOf<String>()
                        if (sceneItems.isNotEmpty()) {
                            parts += if (sceneItems.size == 1) "1 pixel scene" else "${sceneItems.size} pixel scenes"
                        }
                        if (avatarItems.isNotEmpty()) {
                            parts += if (avatarItems.size == 1) "1 collector avatar" else "${avatarItems.size} collector avatars"
                        }
                        if (parts.isNotEmpty()) {
                            append(parts.joinToString(" · "))
                            append(" added to your Vault")
                        } else if (nonCosmeticLabels.isNotEmpty()) {
                            append("Unlocked: ${nonCosmeticLabels.joinToString(" · ")}")
                        }
                    }
                }
                if (unlockSummary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = unlockSummary,
                        style = AppGlassTypography.caption.copy(
                            fontSize = 12.sp,
                            color = EuthopiarColors.TextWhite72,
                        ).tabularNumbers(),
                    )
                }

                if (nonCosmeticLabels.isNotEmpty() && equippableCosmetics.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Also unlocked: ${nonCosmeticLabels.joinToString(" · ")}",
                        style = AppGlassTypography.caption.copy(
                            fontSize = 11.sp,
                            color = GoldAccent.copy(alpha = 0.90f),
                        ),
                    )
                }

                if (!grant.creatorNote.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "\"${grant.creatorNote.orEmpty().trim()}\"",
                        style = AppGlassTypography.body.copy(
                            color = EuthopiarColors.TextWhite88,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ShapeM)
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(EuthopiarGlassTokens.HairlineWidth, accentColor.copy(alpha = 0.24f), ShapeM)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }

                // 3. Visual Collection Gallery (for Full Access or Multi-Item Unlocks)
                if (equippableCosmetics.size > 1) {
                    Spacer(modifier = Modifier.height(16.dp))

                    if (hasMultipleSlots) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ShapeFull)
                                .background(EuthopiarColors.SurfaceSubtle)
                                .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineDivider, ShapeFull)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            activeSlots.map { slot ->
                                when (slot) {
                                    CosmeticSlot.PIXEL_BANNER -> slot to "Scenes · ${sceneItems.size}"
                                    CosmeticSlot.AVATAR_PRESET -> slot to "Avatars · ${avatarItems.size}"
                                }
                            }.forEach { (slot, label) ->
                                val selected = activeSlotTab == slot
                                val tabBg by animateColorAsState(
                                    targetValue = if (selected) Color.White else Color.Transparent,
                                    animationSpec = if (reduceMotion) snap() else tween(Motion.DurationMicro, easing = Motion.EaseOutQuint),
                                    label = "unboxSlotBg_${slot.wireName}",
                                )
                                val tabInk by animateColorAsState(
                                    targetValue = if (selected) EuthopiarColors.TextDark else EuthopiarColors.TextWhite72,
                                    animationSpec = if (reduceMotion) snap() else tween(Motion.DurationMicro, easing = Motion.EaseOutQuint),
                                    label = "unboxSlotInk_${slot.wireName}",
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(ShapeFull)
                                        .background(tabBg)
                                        .pressable(
                                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                            role = Role.Tab,
                                            onClick = {
                                                if (!selected) {
                                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                                    activeSlotTab = slot
                                                }
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            fontSize = 12.sp,
                                            color = tabInk,
                                        ).tabularNumbers(),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Visual thumbnail strip
                    when (activeSlotTab) {
                        CosmeticSlot.PIXEL_BANNER -> {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                itemsIndexed(
                                    items = sceneItems,
                                    key = { idx, item -> "scene_${CosmeticSanitizer.sanitizeCosmeticKey(item.key) ?: item.key}_$idx" },
                                ) { idx, item ->
                                    val cleanKey = CosmeticSanitizer.sanitizeCosmeticKey(item.key) ?: item.key
                                    val chosen = idx == selectedSceneIndex
                                    val isEquippedSomewhere = profiles.any {
                                        it.equippedCosmetics[CosmeticSlot.PIXEL_BANNER.wireName] == cleanKey
                                    }
                                    Column(
                                        modifier = Modifier
                                            .width(114.dp)
                                            .clip(ShapeS)
                                            .pressable(
                                                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                                role = Role.Tab,
                                                onClick = {
                                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                                    selectedSceneIndex = idx
                                                },
                                            ),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(50.dp)
                                                .clip(ShapeS)
                                                .border(
                                                    width = if (chosen) 1.35.dp else EuthopiarGlassTokens.HairlineWidth,
                                                    color = if (chosen) GoldAccent else EuthopiarGlassTokens.HairlineBorder,
                                                    shape = ShapeS,
                                                ),
                                        ) {
                                            PixelArtBannerBackdrop(
                                                bannerKey = cleanKey,
                                                requireEntitlementCheck = false,
                                                animate = false,
                                                topScrimAlpha = 0.08f,
                                                bottomScrimAlpha = 0.24f,
                                                horizontalLeftScrimAlpha = 0.12f,
                                                showBottomAccentHairline = false,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                            if (isEquippedSomewhere) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(4.dp)
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .background(GoldAccent),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Check,
                                                        contentDescription = "Equipped",
                                                        tint = EuthopiarColors.TextDark,
                                                        modifier = Modifier.size(10.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(
                                            text = formatCosmeticTitle(item.label, cleanKey),
                                            style = TextStyle(
                                                fontFamily = AppFontFamily,
                                                fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                                                fontSize = 11.sp,
                                                color = if (chosen) Color.White else EuthopiarColors.TextWhite54,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        CosmeticSlot.AVATAR_PRESET -> {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                itemsIndexed(
                                    items = avatarItems,
                                    key = { idx, item -> "avatar_${CosmeticSanitizer.sanitizeCosmeticKey(item.key) ?: item.key}_$idx" },
                                ) { idx, item ->
                                    val cleanKey = CosmeticSanitizer.sanitizeCosmeticKey(item.key) ?: item.key
                                    val chosen = idx == selectedAvatarIndex
                                    val isEquippedSomewhere = profiles.any { it.avatarId == cleanKey }
                                    Column(
                                        modifier = Modifier
                                            .width(58.dp)
                                            .pressable(
                                                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                                role = Role.Tab,
                                                onClick = {
                                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                                    selectedAvatarIndex = idx
                                                },
                                            ),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box(contentAlignment = Alignment.TopEnd) {
                                            GiftedAvatarThumbnail(
                                                avatarKey = cleanKey,
                                                label = formatCosmeticTitle(item.label, cleanKey),
                                                artUrl = item.artUrl,
                                                contentDescription = formatCosmeticTitle(item.label, cleanKey),
                                                modifier = Modifier
                                                    .size(52.dp)
                                                    .clip(CircleShape)
                                                    .border(
                                                        width = if (chosen) 1.6.dp else EuthopiarGlassTokens.HairlineWidth,
                                                        color = if (chosen) GoldAccent else EuthopiarGlassTokens.HairlineBorder,
                                                        shape = CircleShape,
                                                    ),
                                            )
                                            if (isEquippedSomewhere) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .background(GoldAccent),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Check,
                                                        contentDescription = "Equipped",
                                                        tint = EuthopiarColors.TextDark,
                                                        modifier = Modifier.size(10.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(
                                            text = formatCosmeticTitle(item.label, cleanKey),
                                            style = TextStyle(
                                                fontFamily = AppFontFamily,
                                                fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Normal,
                                                fontSize = 10.sp,
                                                color = if (chosen) Color.White else EuthopiarColors.TextWhite54,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Equip Section (1-tap primary action for single profile, or sleek household picker)
                if (selectedCosmetic != null) {
                    val slotWire = selectedCosmetic.slot.wireName
                    val cleanKey = CosmeticSanitizer.sanitizeCosmeticKey(selectedCosmetic.key) ?: selectedCosmetic.key
                    val cosmeticTitle = formatCosmeticTitle(selectedCosmetic.label, cleanKey)

                    Spacer(modifier = Modifier.height(16.dp))

                    if (profiles.size == 1) {
                        val soleProfile = profiles.first()
                        val alreadyEquipped = when (selectedCosmetic.slot) {
                            CosmeticSlot.AVATAR_PRESET -> soleProfile.avatarId == cleanKey
                            CosmeticSlot.PIXEL_BANNER -> soleProfile.equippedCosmetics[slotWire] == cleanKey
                        }

                        CosmeticActionButtons(
                            primaryLabel = if (alreadyEquipped) "Equipped on ${soleProfile.name}" else "Equip on ${soleProfile.name}",
                            primaryEnabled = !alreadyEquipped,
                            secondaryLabel = if (equippableCosmetics.size > 1) "Done · Keep in Vault" else "Keep in Vault",
                            onPrimaryClick = {
                                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                ProfileRepository.equipCosmeticExclusive(soleProfile.id, slotWire, cleanKey)
                                onEquippedFeedback("Equipped $cosmeticTitle on ${soleProfile.name}")
                                if (equippableCosmetics.size <= 1) animateDismiss()
                            },
                            onSecondaryClick = animateDismiss,
                        )
                    } else {
                        HouseholdProfileEquipPicker(
                            profiles = profiles,
                            activeProfileId = activeProfileId,
                            slot = selectedCosmetic.slot,
                            slotWire = slotWire,
                            cleanKey = cleanKey,
                            cosmeticTitle = cosmeticTitle,
                            accentColor = accentColor,
                            allowRemoveOnTap = false,
                            pendingTransfer = pendingTransfer,
                            onSelectTransfer = { pendingTransfer = it },
                            onEquipCompleted = { msg ->
                                onEquippedFeedback(msg)
                                if (equippableCosmetics.size <= 1) animateDismiss()
                            },
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        CosmeticSecondaryGlassPill(
                            text = "Done · Keep in Vault",
                            onClick = animateDismiss,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(18.dp))
                    CosmeticPrimaryWhitePill(
                        text = "Done",
                        onClick = animateDismiss,
                    )
                }
            }
        }
    }
}

/**
 * Redesigned quick-equip modal when tapping an unlocked cosmetic inside the Gift Box Vault.
 */
@Composable
fun QuickCosmeticEquipDialog(
    cosmetic: UnlockedCosmeticItem,
    onDismiss: () -> Unit,
    onEquippedFeedback: (String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val cleanKey = remember(cosmetic.key) {
        CosmeticSanitizer.sanitizeCosmeticKey(cosmetic.key) ?: cosmetic.key
    }
    val displayTitle = remember(cosmetic.label, cleanKey) {
        formatCosmeticTitle(cosmetic.label, cleanKey)
    }
    val slotWire = cosmetic.slot.wireName
    val profiles by ProfileRepository.profiles.collectAsState()
    val activeProfileId by ProfileRepository.activeProfileId.collectAsState()
    val activeProfile = remember(profiles, activeProfileId) {
        profiles.firstOrNull { it.id == activeProfileId } ?: profiles.firstOrNull()
    }
    var pendingTransfer by remember(cleanKey) { mutableStateOf<Pair<UserProfile, UserProfile>?>(null) }

    CosmeticGlassModalHost(onDismiss = onDismiss) { animateDismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            // Live Hero Stage
            val previewBannerKey = if (cosmetic.slot == CosmeticSlot.PIXEL_BANNER) {
                cleanKey
            } else {
                activeProfile?.equippedPixelBannerKey()
            }
            val previewAvatarKey = if (cosmetic.slot == CosmeticSlot.AVATAR_PRESET) {
                cleanKey
            } else {
                activeProfile?.avatarId ?: com.kuneplay.app.data.profile.DEFAULT_AVATAR_ID
            }

            CosmeticHeroStage(
                badgeLabel = when (cosmetic.slot) {
                    CosmeticSlot.PIXEL_BANNER -> "Pixel Scene"
                    CosmeticSlot.AVATAR_PRESET -> "Collector Avatar"
                },
                accentColor = GoldAccent,
                slot = cosmetic.slot,
                bannerKey = previewBannerKey,
                avatarKey = previewAvatarKey,
                avatarArtUrl = if (cosmetic.slot == CosmeticSlot.AVATAR_PRESET) cosmetic.artUrl else null,
                profileName = activeProfile?.name ?: "Your profile",
                itemTitle = displayTitle,
                reduceMotion = reduceMotion,
                onClose = animateDismiss,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing16),
            ) {
                Text(
                    text = displayTitle,
                    style = AppGlassTypography.sheetTitle.copy(fontSize = 19.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = when (cosmetic.slot) {
                        CosmeticSlot.PIXEL_BANNER -> "Appears on your Profile header, Settings & Switcher"
                        CosmeticSlot.AVATAR_PRESET -> "Exclusive collector avatar for your household profile"
                    },
                    style = AppGlassTypography.caption.copy(color = EuthopiarColors.TextWhite54),
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (profiles.size == 1) {
                    val soleProfile = profiles.first()
                    val alreadyEquipped = when (cosmetic.slot) {
                        CosmeticSlot.AVATAR_PRESET -> soleProfile.avatarId == cleanKey
                        CosmeticSlot.PIXEL_BANNER -> soleProfile.equippedCosmetics[slotWire] == cleanKey
                    }
                    CosmeticActionButtons(
                        primaryLabel = if (alreadyEquipped) "Remove from ${soleProfile.name}" else "Equip on ${soleProfile.name}",
                        primaryEnabled = true,
                        secondaryLabel = "Close",
                        onPrimaryClick = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                            if (alreadyEquipped) {
                                ProfileRepository.equipCosmeticExclusive(soleProfile.id, slotWire, null)
                                onEquippedFeedback("Removed $displayTitle from ${soleProfile.name}")
                            } else {
                                ProfileRepository.equipCosmeticExclusive(soleProfile.id, slotWire, cleanKey)
                                onEquippedFeedback("Equipped $displayTitle on ${soleProfile.name}")
                            }
                            animateDismiss()
                        },
                        onSecondaryClick = animateDismiss,
                    )
                } else {
                    HouseholdProfileEquipPicker(
                        profiles = profiles,
                        activeProfileId = activeProfileId,
                        slot = cosmetic.slot,
                        slotWire = slotWire,
                        cleanKey = cleanKey,
                        cosmeticTitle = displayTitle,
                        accentColor = GoldAccent,
                        allowRemoveOnTap = true,
                        pendingTransfer = pendingTransfer,
                        onSelectTransfer = { pendingTransfer = it },
                        onEquipCompleted = { msg ->
                            onEquippedFeedback(msg)
                            animateDismiss()
                        },
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    CosmeticSecondaryGlassPill(
                        text = "Close",
                        onClick = animateDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun CosmeticHeroStage(
    badgeLabel: String,
    accentColor: Color,
    slot: CosmeticSlot,
    bannerKey: String?,
    avatarKey: String,
    avatarArtUrl: String?,
    profileName: String,
    itemTitle: String,
    reduceMotion: Boolean,
    onClose: () -> Unit,
) {
    val stageShape = RoundedCornerShape(
        topStart = EuthopiarGlassTokens.RadiusDialog,
        topEnd = EuthopiarGlassTokens.RadiusDialog,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(164.dp)
            .clip(stageShape)
            .background(Color(0xFF0A0C12)),
    ) {
        // Animated stage backdrop
        AnimatedContent(
            targetState = bannerKey.orEmpty(),
            transitionSpec = {
                if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                else fadeIn(tween(220, easing = Motion.EaseOutQuint)) togetherWith fadeOut(tween(140))
            },
            label = "cosmeticStageBackdrop",
            modifier = Modifier.fillMaxSize(),
        ) { currentBanner ->
            if (currentBanner.isNotBlank()) {
                PixelArtBannerBackdrop(
                    bannerKey = currentBanner,
                    requireEntitlementCheck = false,
                    animate = !reduceMotion,
                    topScrimAlpha = 0.22f,
                    bottomScrimAlpha = 0.42f,
                    horizontalLeftScrimAlpha = 0.20f,
                    showBottomAccentHairline = false,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.22f),
                                    Color(0xFF0E1119),
                                    Color(0xFF090B10),
                                ),
                                center = Offset(480f, 180f),
                                radius = 620f,
                            ),
                        ),
                )
            }
        }

        // Smooth bottom vignette for foreground legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.28f),
                        0.45f to Color.Transparent,
                        1.0f to Color(0xFF0B0D14).copy(alpha = 0.88f),
                    ),
                ),
        )

        // Subtle gold bottom accent hairline
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(EuthopiarGlassTokens.HairlineWidth)
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        0.28f to accentColor.copy(alpha = 0.48f),
                        0.72f to accentColor.copy(alpha = 0.48f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        // Top-left subtle edition badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 14.dp)
                .clip(ShapeFull)
                .background(Color.Black.copy(alpha = 0.56f))
                .border(EuthopiarGlassTokens.HairlineWidth, accentColor.copy(alpha = 0.55f), ShapeFull)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = badgeLabel,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = accentColor,
                ),
                maxLines = 1,
            )
        }

        // Top-right close orb
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 6.dp, end = 6.dp)
                .size(Dimens.minTouchTarget)
                .adaptiveGlassPressable(
                    liquidSwellScale = 1.08f,
                    frostedScaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClickLabel = "Close",
                    onClick = onClose,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.54f))
                    .border(EuthopiarGlassTokens.HairlineWidth, Color.White.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Live Foreground Subject
        when (slot) {
            CosmeticSlot.AVATAR_PRESET -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AnimatedContent(
                        targetState = avatarKey,
                        transitionSpec = {
                            if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                            else fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                        },
                        label = "stageAvatarFocus",
                    ) { key ->
                        GiftedAvatarThumbnail(
                            avatarKey = key,
                            label = itemTitle,
                            artUrl = avatarArtUrl,
                            contentDescription = itemTitle,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, GoldAccent.copy(alpha = 0.80f), CircleShape),
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = itemTitle,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = EuthopiarColors.TextWhite88,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            CosmeticSlot.PIXEL_BANNER -> {
                // Live Profile-on-Scene preview badge anchored bottom-left
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(1.35.dp, GoldAccent.copy(alpha = 0.78f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        ProfileAvatarImage(avatarId = avatarKey, size = 40.dp)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profileName,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = Color.White,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = itemTitle,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 11.sp,
                                color = EuthopiarColors.TextWhite82,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NonCosmeticCelebrationHeader(
    badgeLabel: String,
    accentColor: Color,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(accentColor.copy(alpha = 0.14f), Color.Transparent),
                ),
            )
            .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .clip(ShapeFull)
                .background(accentColor.copy(alpha = 0.14f))
                .border(EuthopiarGlassTokens.HairlineWidth, accentColor.copy(alpha = 0.45f), ShapeFull)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = badgeLabel,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = accentColor,
                ),
            )
        }

        Box(
            modifier = Modifier
                .size(Dimens.minTouchTarget)
                .adaptiveGlassPressable(
                    liquidSwellScale = 1.08f,
                    frostedScaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClickLabel = "Close",
                    onClick = onClose,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Close",
                tint = EuthopiarColors.TextWhite72,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun HouseholdProfileEquipPicker(
    profiles: List<UserProfile>,
    activeProfileId: String,
    slot: CosmeticSlot,
    slotWire: String,
    cleanKey: String,
    cosmeticTitle: String,
    accentColor: Color,
    allowRemoveOnTap: Boolean,
    pendingTransfer: Pair<UserProfile, UserProfile>?,
    onSelectTransfer: (Pair<UserProfile, UserProfile>?) -> Unit,
    onEquipCompleted: (String) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Equip on profile",
                style = AppTypography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                ),
            )
            Text(
                text = "One profile per item",
                style = AppGlassTypography.caption.copy(
                    fontSize = 11.sp,
                    color = EuthopiarColors.TextWhite42,
                ),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        profiles.forEachIndexed { index, prof ->
            val alreadyOnThis = when (slot) {
                CosmeticSlot.AVATAR_PRESET -> prof.avatarId == cleanKey
                CosmeticSlot.PIXEL_BANNER -> prof.equippedCosmetics[slotWire] == cleanKey
            }
            val currentOwner = ProfileRepository.findProfileWearingCosmetic(
                slot = slotWire,
                key = cleanKey,
                excludeProfileId = prof.id,
            )
            val isActiveProf = prof.id == activeProfileId

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 54.dp)
                    .drawBehind {
                        if (index < profiles.lastIndex) {
                            drawLine(
                                color = EuthopiarGlassTokens.HairlineDivider,
                                start = Offset(0f, size.height),
                                end = Offset(size.width, size.height),
                                strokeWidth = EuthopiarGlassTokens.HairlineWidth.toPx(),
                            )
                        }
                    }
                    .pressable(
                        scaleDown = 0.99f,
                        role = Role.Button,
                        onClick = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                            if (alreadyOnThis) {
                                if (allowRemoveOnTap) {
                                    ProfileRepository.equipCosmeticExclusive(prof.id, slotWire, null)
                                    onSelectTransfer(null)
                                    onEquipCompleted("Removed $cosmeticTitle from ${prof.name}")
                                }
                            } else if (currentOwner != null) {
                                onSelectTransfer(prof to currentOwner)
                            } else {
                                ProfileRepository.equipCosmeticExclusive(prof.id, slotWire, cleanKey)
                                onEquipCompleted("Equipped $cosmeticTitle on ${prof.name}")
                            }
                        },
                    )
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileAvatarImage(avatarId = prof.avatarId, size = 34.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isActiveProf) "${prof.name} · Active" else prof.name,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            color = Color.White,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val sub = when {
                        alreadyOnThis && allowRemoveOnTap -> "Equipped · tap to remove"
                        alreadyOnThis -> "Currently equipped"
                        currentOwner != null -> "On ${currentOwner.name} · tap to move"
                        else -> "Tap to equip"
                    }
                    Text(
                        text = sub,
                        style = AppGlassTypography.caption.copy(
                            color = if (alreadyOnThis) accentColor else EuthopiarColors.TextWhite54,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = when {
                        alreadyOnThis -> Icons.Outlined.Check
                        currentOwner != null -> Icons.Outlined.SwapHoriz
                        else -> Icons.Outlined.AutoAwesome
                    },
                    contentDescription = null,
                    tint = if (alreadyOnThis) accentColor else EuthopiarColors.TextWhite54,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        pendingTransfer?.let { (targetProf, ownerProf) ->
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeM)
                    .background(GoldAccent.copy(alpha = 0.12f))
                    .border(EuthopiarGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.45f), ShapeM)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Move from ${ownerProf.name} to ${targetProf.name}?",
                    style = AppGlassTypography.caption.copy(color = Color.White),
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .adaptiveGlassPressable(
                            liquidSwellScale = 1.04f,
                            frostedScaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClick = {
                                ProfileRepository.equipCosmeticExclusive(targetProf.id, slotWire, cleanKey)
                                onSelectTransfer(null)
                                onEquipCompleted("Moved $cosmeticTitle to ${targetProf.name}")
                            },
                        )
                        .clip(ShapeFull)
                        .background(Color.White)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Move",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = EuthopiarColors.TextDark,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun CosmeticActionButtons(
    primaryLabel: String,
    primaryEnabled: Boolean,
    secondaryLabel: String,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CosmeticPrimaryWhitePill(
            text = primaryLabel,
            enabled = primaryEnabled,
            onClick = onPrimaryClick,
        )
        CosmeticSecondaryGlassPill(
            text = secondaryLabel,
            onClick = onSecondaryClick,
        )
    }
}

@Composable
private fun CosmeticPrimaryWhitePill(
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.buttonHeight)
            .adaptiveGlassPressable(
                enabled = enabled,
                liquidSwellScale = 1.03f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClickLabel = text,
                onClick = onClick,
            )
            .clip(ShapeFull)
            .background(
                when {
                    !enabled -> Color.White.copy(alpha = 0.22f)
                    isLiquidGlass -> Color.White.copy(alpha = 0.96f)
                    else -> Color.White
                },
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = AppGlassTypography.primaryButton.copy(
                color = if (enabled) EuthopiarColors.TextDark else EuthopiarColors.TextWhite72,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CosmeticSecondaryGlassPill(
    text: String,
    onClick: () -> Unit,
) {
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val lightState = LocalLiquidLightState.current
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(
        isPressed = pressState.isPressed,
        enabled = isLiquidGlass,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .adaptiveGlassPressable(
                pressState = pressState,
                liquidSwellScale = 1.03f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClickLabel = text,
                onClick = onClick,
            )
            .clip(ShapeFull)
            .background(
                if (isLiquidGlass) Color.White.copy(alpha = 0.10f)
                else EuthopiarColors.SurfaceSubtle,
            )
            .then(
                if (isLiquidGlass) {
                    Modifier.liquidGlassButtonEdgeOverlay(
                        shape = ShapeFull,
                        isAmoled = isAmoled,
                        pressProgress = pressProgress,
                        touchNormalized = pressState.touchNormalized,
                        lightState = lightState,
                    )
                } else {
                    Modifier.border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeFull)
                },
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = EuthopiarColors.TextWhite88,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
