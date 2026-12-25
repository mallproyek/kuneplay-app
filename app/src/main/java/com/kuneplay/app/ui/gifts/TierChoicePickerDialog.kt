package com.kuneplay.app.ui.gifts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.core.gifts.CosmeticSanitizer
import com.kuneplay.app.core.gifts.CosmeticSlot
import com.kuneplay.app.core.gifts.GiftApiException
import com.kuneplay.app.core.gifts.GiftGrantRecord
import com.kuneplay.app.core.gifts.UnlockedCosmeticItem
import com.kuneplay.app.data.gifts.GiftManager
import com.kuneplay.app.data.gifts.LocalEntitlements
import com.kuneplay.app.data.gifts.PixelArtCatalog
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
import com.kuneplay.app.ui.components.IsolateSeparateWindowOverlayLocals
import com.kuneplay.app.ui.components.RegisterInWindowGlassOverlay
import com.kuneplay.app.ui.components.rememberWindowSafeGlassOverlayHost
import com.kuneplay.app.ui.profile.GiftedAvatarThumbnail
import com.kuneplay.app.ui.profile.HairlineDivider
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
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
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.glassElevationShadow
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

private data class PickableCosmeticOption(
    val slotKey: String,
    val cosmeticKey: String,
    val label: String,
    val artUrl: String? = null,
    val alreadyOwned: Boolean = false,
)

/**
 * Dynamic Obsidian-Glass reward chooser shown when a supporter pack grants pending per-slot
 * choices (such as Tier 2: pick 5 Avatars and 5 Pixel Scenes, or future cosmetic slots).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TierChoicePickerDialog(
    grant: GiftGrantRecord,
    userId: String,
    onDismiss: () -> Unit,
    onFinalized: (GiftGrantRecord) -> Unit,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val syncManager = remember(context) { SupabaseSyncManager.getInstance(context) }
    val giftManager = remember(context) { GiftManager.getInstance(context) }
    val entitlements = LocalEntitlements.current

    val accentColor = remember(grant) {
        categoryAccentColor(grant.categoryEnum, grant.presentation.accentHex)
    }

    val requiredBySlot = remember(grant) {
        grant.pendingSlotChoices.orEmpty().filterValues { it > 0 }
    }

    var remoteOptionsBySlot by remember(grant.id) { mutableStateOf<Map<String, List<PickableCosmeticOption>>>(emptyMap()) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val selectedBySlot = remember(grant.id) { mutableStateMapOf<String, List<String>>() }

    LaunchedEffect(grant.id) {
        val catalogRes = syncManager.giftClient.fetchCosmeticCatalog()
        val entries = catalogRes.getOrNull().orEmpty()
        if (entries.isNotEmpty()) {
            remoteOptionsBySlot = entries
                .groupBy { it.slot.trim().lowercase() }
                .mapValues { (slotKey, list) ->
                    val slotEnum = CosmeticSlot.fromWire(slotKey)
                    list.mapNotNull { entry ->
                        val cleanKey = CosmeticSanitizer.sanitizeCosmeticKey(entry.cosmeticKey) ?: return@mapNotNull null
                        val owned = slotEnum != null && entitlements.hasCosmetic(slotEnum, cleanKey)
                        PickableCosmeticOption(
                            slotKey = slotKey,
                            cosmeticKey = cleanKey,
                            label = entry.label,
                            artUrl = entry.artUrl,
                            alreadyOwned = owned,
                        )
                    }
                }
        }
    }

    val bundledBySlot = remember(entitlements) {
        val bundled = PixelArtCatalog.allBundledCosmeticDescriptors()
        bundled.entries.associate { (slot, items) ->
            slot.wireName to items.map { item ->
                val clean = CosmeticSanitizer.sanitizeCosmeticKey(item.key) ?: item.key
                PickableCosmeticOption(
                    slotKey = slot.wireName,
                    cosmeticKey = clean,
                    label = item.label,
                    artUrl = item.artUrl,
                    alreadyOwned = entitlements.hasCosmetic(slot, clean),
                )
            }
        }
    }

    val optionsBySlot = remember(requiredBySlot, remoteOptionsBySlot, bundledBySlot) {
        requiredBySlot.keys.associateWith { slotKey ->
            val normSlot = slotKey.trim().lowercase()
            val merged = LinkedHashMap<String, PickableCosmeticOption>()
            remoteOptionsBySlot[normSlot].orEmpty().forEach { merged[it.cosmeticKey] = it }
            bundledBySlot[normSlot].orEmpty().forEach { merged.putIfAbsent(it.cosmeticKey, it) }
            merged.values.toList()
        }
    }

    LaunchedEffect(grant.id, optionsBySlot) {
        val keysToPrefetch = optionsBySlot.values.flatten().map { it.cosmeticKey }.distinct()
        if (keysToPrefetch.isNotEmpty()) {
            giftManager.ensureVaultAssetsCached(syncManager.giftClient, keysToPrefetch)
        }
    }

    val effectiveTargets = remember(requiredBySlot, optionsBySlot) {
        requiredBySlot.mapValues { (slotKey, quota) ->
            val unownedCount = optionsBySlot[slotKey].orEmpty().count { !it.alreadyOwned }
            minOf(quota, unownedCount)
        }
    }

    val isReadyToConfirm = effectiveTargets.all { (slotKey, reqCount) ->
        reqCount == 0 || selectedBySlot[slotKey].orEmpty().size == reqCount
    }

    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val dialogProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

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

    val safeDismiss: () -> Unit = {
        if (!isSubmitting && !isClosing) {
            isClosing = true
            if (reduceMotion) {
                onDismiss()
            } else {
                coroutineScope.launch {
                    dialogProgress.animateTo(0f, tween(Motion.DurationExit, easing = HudExitEasing))
                    onDismiss()
                }
            }
        }
    }

    val animVal = dialogProgress.value.coerceIn(0f, 1.05f)
    val initialScale = if (isLiquidGlass) EuthopiarMotionTokens.LiquidDialogInitialScale else EuthopiarMotionTokens.DialogInitialScale
    val cardScale = if (reduceMotion) 1f else initialScale + (1f - initialScale) * animVal
    val cardAlpha = if (reduceMotion) 1f else animVal.coerceIn(0f, 1f)
    val targetScrim = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimAlpha else EuthopiarGlassTokens.ScrimAlpha
    val scrimTint = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimTint else Color.Black
    val scrimAlpha = if (reduceMotion) targetScrim else (targetScrim * animVal).coerceIn(0f, targetScrim)

    val renderPickerBody: @Composable (HazeState?) -> Unit = { activeHaze ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimTint.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = safeDismiss,
                )
                .safeDrawingPadding()
                .padding(Dimens.spacing20),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
                    .heightIn(max = 680.dp)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                    }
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
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .verticalScroll(rememberScrollState())
                    .padding(Dimens.spacing20),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = grant.title,
                            style = AppGlassTypography.sheetTitle.copy(fontSize = 19.sp),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Select your supporter rewards below. Items you already own stay marked so you never waste a pick.",
                            style = AppGlassTypography.caption,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .clip(CircleShape)
                            .pressable(
                                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                role = Role.Button,
                                onClick = { if (!isSubmitting) onDismiss() },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = EuthopiarColors.TextWhite54,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.spacing12))
                HairlineDivider()
                Spacer(modifier = Modifier.height(Dimens.spacing12))

                effectiveTargets.entries.forEach { (slotKey, targetCount) ->
                    TierChoicePickerSlotSection(
                        slotKey = slotKey,
                        targetCount = targetCount,
                        options = optionsBySlot[slotKey].orEmpty(),
                        picked = selectedBySlot[slotKey].orEmpty(),
                        accentColor = accentColor,
                        isSubmitting = isSubmitting,
                        onToggleOption = { cosmeticKey ->
                            errorMessage = null
                            selectedBySlot[slotKey] = toggleSelection(
                                selectedBySlot[slotKey].orEmpty(),
                                cosmeticKey,
                                targetCount,
                            )
                        },
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing16))
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage.orEmpty(),
                        style = AppGlassTypography.caption.copy(color = Color(0xFFFF7A7A)),
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                }

                TierChoiceConfirmButton(
                    isReadyToConfirm = isReadyToConfirm,
                    isSubmitting = isSubmitting,
                    isLiquidGlass = isLiquidGlass,
                    onClick = {
                        isSubmitting = true
                        errorMessage = null
                        coroutineScope.launch {
                            val payload = effectiveTargets.keys.associateWith { k -> selectedBySlot[k].orEmpty() }
                            val res = giftManager.finalizeGrantChoices(
                                giftClient = syncManager.giftClient,
                                grantId = grant.id,
                                selectedBySlot = payload,
                                currentUserId = userId,
                                offerGlobalEquipPrompt = false,
                            )
                            isSubmitting = false
                            res.fold(
                                onSuccess = { finalized -> onFinalized(finalized) },
                                onFailure = { err ->
                                    val code = (err as? GiftApiException)?.code ?: ""
                                    errorMessage = GiftManager.humanizeGiftError(code, err.message)
                                },
                            )
                        }
                    },
                )
            }
        }
    }

    val overlayHost = rememberWindowSafeGlassOverlayHost()
    val overlayKey = remember { Any() }

    if (overlayHost != null) {
        BackHandler { safeDismiss() }
        RegisterInWindowGlassOverlay(
            host = overlayHost,
            key = overlayKey,
            visible = true,
        ) { hostHaze ->
            renderPickerBody(hostHaze)
        }
    } else {
        Dialog(
            onDismissRequest = safeDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            IsolateSeparateWindowOverlayLocals {
                ApplyWindowBlurEffect(dismissing = isSubmitting || isClosing)
                renderPickerBody(null)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TierChoicePickerSlotSection(
    slotKey: String,
    targetCount: Int,
    options: List<PickableCosmeticOption>,
    picked: List<String>,
    accentColor: Color,
    isSubmitting: Boolean,
    onToggleOption: (String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = formatSlotTitle(slotKey),
            style = AppGlassTypography.sectionLabel,
        )
        Text(
            text = "${picked.size} / $targetCount picked",
            style = AppGlassTypography.caption.tabularNumbers().copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (picked.size == targetCount) GoldAccent else accentColor,
            ),
        )
    }
    Spacer(modifier = Modifier.height(Dimens.spacing8))

    if (slotKey.equals(CosmeticSlot.AVATAR_PRESET.wireName, ignoreCase = true)) {
        TierChoiceAvatarGrid(
            options = options,
            picked = picked,
            isSubmitting = isSubmitting,
            onToggleOption = onToggleOption,
        )
    } else if (slotKey.equals(CosmeticSlot.PIXEL_BANNER.wireName, ignoreCase = true)) {
        TierChoiceBannerGrid(
            options = options,
            picked = picked,
            isSubmitting = isSubmitting,
            onToggleOption = onToggleOption,
        )
    } else {
        TierChoiceFallbackSlotList(
            options = options,
            picked = picked,
            isSubmitting = isSubmitting,
            onToggleOption = onToggleOption,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TierChoiceAvatarGrid(
    options: List<PickableCosmeticOption>,
    picked: List<String>,
    isSubmitting: Boolean,
    onToggleOption: (String) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        options.forEach { opt ->
            val isPicked = opt.cosmeticKey in picked
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(64.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                opt.alreadyOwned -> Color.White.copy(alpha = 0.04f)
                                isPicked -> GoldAccent.copy(alpha = 0.16f)
                                else -> EuthopiarColors.SurfaceSubtle
                            }
                        )
                        .border(
                            width = if (isPicked) 2.dp else EuthopiarGlassTokens.HairlineWidth,
                            color = when {
                                opt.alreadyOwned -> EuthopiarColors.HairlineDividerSubtle
                                isPicked -> GoldAccent
                                else -> EuthopiarGlassTokens.HairlineBorder
                            },
                            shape = CircleShape,
                        )
                        .pressable(
                            enabled = !opt.alreadyOwned && !isSubmitting,
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Checkbox,
                            onClick = { onToggleOption(opt.cosmeticKey) },
                        )
                        .padding(3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    GiftedAvatarThumbnail(
                        avatarKey = opt.cosmeticKey,
                        label = opt.label,
                        artUrl = opt.artUrl,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape),
                    )
                    if (isPicked) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(GoldAccent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Selected",
                                tint = EuthopiarColors.TextDark,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = if (opt.alreadyOwned) "Owned" else opt.label.replace("Premium Avatar ", "Edition "),
                    style = AppGlassTypography.caption.copy(
                        fontSize = 10.sp,
                        color = if (opt.alreadyOwned) EuthopiarColors.TextWhite42 else EuthopiarColors.TextWhite72,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TierChoiceBannerGrid(
    options: List<PickableCosmeticOption>,
    picked: List<String>,
    isSubmitting: Boolean,
    onToggleOption: (String) -> Unit,
) {
    val columnCount = if (LocalConfiguration.current.screenWidthDp >= 560) 2 else 1
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing8),
    ) {
        options.chunked(columnCount).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
            ) {
                rowItems.forEach { opt ->
                    val isPicked = opt.cosmeticKey in picked
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(ShapeM)
                            .background(
                                if (isPicked) GoldAccent.copy(alpha = 0.14f)
                                else EuthopiarColors.SurfaceSubtle
                            )
                            .border(
                                width = if (isPicked) 1.5.dp else EuthopiarGlassTokens.HairlineWidth,
                                color = when {
                                    opt.alreadyOwned -> EuthopiarColors.HairlineDividerSubtle
                                    isPicked -> GoldAccent
                                    else -> EuthopiarGlassTokens.HairlineBorder
                                },
                                shape = ShapeM,
                            )
                            .pressable(
                                enabled = !opt.alreadyOwned && !isSubmitting,
                                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                role = Role.Checkbox,
                                onClick = { onToggleOption(opt.cosmeticKey) },
                            ),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp),
                        ) {
                            PixelArtBannerBackdrop(
                                bannerKey = opt.cosmeticKey,
                                requireEntitlementCheck = false,
                                animate = isPicked,
                                topScrimAlpha = 0.10f,
                                bottomScrimAlpha = 0.24f,
                                horizontalLeftScrimAlpha = 0.16f,
                                showBottomAccentHairline = isPicked,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (isPicked) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(GoldAccent),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "Selected",
                                        tint = EuthopiarColors.TextDark,
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = opt.label,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = if (opt.alreadyOwned) EuthopiarColors.TextWhite42 else Color.White,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (opt.alreadyOwned) {
                                Text(
                                    text = "Owned",
                                    style = AppGlassTypography.caption.copy(fontSize = 9.sp),
                                )
                            }
                        }
                    }
                }
                repeat(columnCount - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TierChoiceFallbackSlotList(
    options: List<PickableCosmeticOption>,
    picked: List<String>,
    isSubmitting: Boolean,
    onToggleOption: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing8),
    ) {
        options.forEach { opt ->
            val isPicked = opt.cosmeticKey in picked
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .clip(ShapeM)
                    .background(if (isPicked) GoldAccent.copy(alpha = 0.14f) else EuthopiarColors.SurfaceSubtle)
                    .border(
                        width = if (isPicked) 1.5.dp else EuthopiarGlassTokens.HairlineWidth,
                        color = if (isPicked) GoldAccent else EuthopiarGlassTokens.HairlineBorder,
                        shape = ShapeM,
                    )
                    .pressable(
                        enabled = !opt.alreadyOwned && !isSubmitting,
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Checkbox,
                        onClick = { onToggleOption(opt.cosmeticKey) },
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = opt.label,
                    style = AppGlassTypography.body.copy(
                        color = if (opt.alreadyOwned) EuthopiarColors.TextWhite42 else Color.White,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = when {
                        opt.alreadyOwned -> "Owned"
                        isPicked -> "Selected"
                        else -> "Select"
                    },
                    style = AppGlassTypography.caption.copy(
                        color = if (isPicked) GoldAccent else EuthopiarColors.TextWhite54,
                    ),
                )
            }
        }
    }
}

@Composable
private fun TierChoiceConfirmButton(
    isReadyToConfirm: Boolean,
    isSubmitting: Boolean,
    isLiquidGlass: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .adaptiveGlassPressable(
                enabled = isReadyToConfirm && !isSubmitting,
                liquidSwellScale = 1.03f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClick = onClick,
            )
            .clip(ShapeFull)
            .background(
                when {
                    !isReadyToConfirm || isSubmitting -> Color.White.copy(alpha = 0.16f)
                    isLiquidGlass -> Color.White.copy(alpha = 0.96f)
                    else -> Color.White
                },
            )
            .padding(horizontal = Dimens.spacing16),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = if (isReadyToConfirm) EuthopiarColors.TextDark else EuthopiarColors.TextWhite54,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = if (isSubmitting) "Unlocking Picks..." else "Confirm & Unlock Rewards",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (isReadyToConfirm) EuthopiarColors.TextDark else EuthopiarColors.TextWhite54,
                ),
            )
        }
    }
}

private fun toggleSelection(
    current: List<String>,
    key: String,
    maxCount: Int,
): List<String> {
    if (key in current) return current - key
    if (current.size >= maxCount) {
        return if (maxCount <= 1) listOf(key) else current.drop(1) + key
    }
    return current + key
}

private fun formatSlotTitle(slotKey: String): String = when (slotKey.trim().lowercase()) {
    CosmeticSlot.AVATAR_PRESET.wireName -> "Avatars"
    CosmeticSlot.PIXEL_BANNER.wireName -> "Pixel Art Scenes"
    else -> slotKey.replace('_', ' ').split(' ').joinToString(" ") { w ->
        w.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }
}
