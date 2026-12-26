package com.kuneplay.app.ui.gifts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.core.BuildConfig as CoreBuildConfig
import com.kuneplay.app.core.gifts.CosmeticSlot
import com.kuneplay.app.core.gifts.SupporterConfig
import com.kuneplay.app.core.gifts.UnlockedCosmeticItem
import com.kuneplay.app.data.gifts.LocalEntitlements
import com.kuneplay.app.data.gifts.PixelArtCatalog
import com.kuneplay.app.ui.components.PrimaryButton
import com.kuneplay.app.ui.profile.GiftedAvatarThumbnail
import com.kuneplay.app.ui.profile.HairlineDivider
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.GoldAccent
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.adaptiveGlassSurface
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

private data class SupporterTierOption(
    val id: String,
    val priceTag: String,
    val title: String,
    val hint: String?,
    val desc: String,
)

private val PreviewStageShape = RoundedCornerShape(26.dp)
private val LeadSceneShape = RoundedCornerShape(18.dp)
private val SmallSceneShape = RoundedCornerShape(14.dp)

/**
 * Refined v5 Instant View showcase shown ONLY when the user holds zero unlocked cosmetics
 * on sideload builds. Zero horizontal rails, zero card trios, zero overlays stamped on art:
 * live Profile/Switcher/Header morph stage, bright scene grid, expandable 18-avatar grid,
 * and calm hairline tier rows.
 */
@Composable
fun SupporterCosmeticsPreviewCard(
    onClaimOrTransferClick: (() -> Unit)? = null,
    claimButtonLabel: String = "Already supported? Link or shift receipt",
    onViewSupportersClick: (() -> Unit)? = null,
    onSupportClick: (() -> Unit)? = null,
    userEmail: String? = null,
    supportersSummary: String? = null,
    previewProfileName: String = "Your Profile",
    hazeState: HazeState? = null,
    showEmbeddedCta: Boolean = true,
    onActiveSceneAccentChange: ((Color) -> Unit)? = null,
    onSelectedTierChange: ((id: String, priceTag: String, ctaText: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (!CoreBuildConfig.IS_SIDELOAD_BUILD) return
    val entitlements = LocalEntitlements.current
    if (entitlements.hasAnyCosmetics) return

    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val haptic = LocalHapticFeedback.current
    var showSupportChooser by remember { mutableStateOf(false) }

    val allDescriptors = remember { PixelArtCatalog.allBundledCosmeticDescriptors() }
    val previewAvatars = remember(allDescriptors) {
        allDescriptors[CosmeticSlot.AVATAR_PRESET].orEmpty()
    }
    val previewBannerKeys = remember { PixelArtCatalog.bundledBannerKeys }

    val tierOptions = remember {
        listOf(
            SupporterTierOption(
                id = "member_plus",
                priceTag = SupporterConfig.MEMBERSHIP_MEMBER_PLUS_PRICE_TAG,
                title = "Member Plus",
                hint = "Early access",
                desc = "All Premium Cosmetics while active, Glow, Discord & early builds",
            ),
            SupporterTierOption(
                id = "member",
                priceTag = SupporterConfig.MEMBERSHIP_MEMBER_PRICE_TAG,
                title = "Member",
                hint = "Active pass",
                desc = "All Premium Cosmetics while active + Member-only Glow",
            ),
            SupporterTierOption(
                id = "tier3",
                priceTag = SupporterConfig.TIER_LEGEND_PRICE_TAG,
                title = "Legend",
                hint = "Forever",
                desc = "Own all current & future Premium Cosmetics forever",
            ),
            SupporterTierOption(
                id = "tier2",
                priceTag = SupporterConfig.TIER_SUPPORTER_PLUS_PRICE_TAG,
                title = "Supporter Plus",
                hint = "Pick yours",
                desc = "Hand-pick 7 Premium Cosmetics forever",
            ),
            SupporterTierOption(
                id = "tier1",
                priceTag = SupporterConfig.TIER_SUPPORTER_PRICE_TAG,
                title = "Supporter",
                hint = null,
                desc = "Random drop: 3 Premium Cosmetics forever",
            ),
        )
    }

    var selectedBannerIndex by remember(previewBannerKeys) { mutableIntStateOf(0) }
    var selectedAvatarKey by remember(previewAvatars) { mutableStateOf(previewAvatars.firstOrNull()?.key) }
    var selectedTierId by remember { mutableStateOf("member") }
    var contextTabIndex by remember { mutableIntStateOf(0) }
    var scenesExpanded by remember { mutableStateOf(false) }
    var avatarsExpanded by remember { mutableStateOf(false) }

    val safeBannerIndex = selectedBannerIndex.coerceIn(0, (previewBannerKeys.size - 1).coerceAtLeast(0))
    val selectedBannerKey = previewBannerKeys.getOrElse(safeBannerIndex) { "pixel.neon_skyline" }
    val bannerMeta = remember(selectedBannerKey) { PixelArtCatalog.resolveBanner(selectedBannerKey) }
    val selectedAvatarMeta = remember(selectedAvatarKey, previewAvatars) {
        previewAvatars.firstOrNull { it.key == selectedAvatarKey }
    }
    val selectedTier = remember(selectedTierId, tierOptions) {
        tierOptions.firstOrNull { it.id == selectedTierId } ?: tierOptions.first()
    }
    val cleanProfileName = remember(previewProfileName) {
        previewProfileName.trim().ifEmpty { "Your Profile" }
    }
    val screenBg = if (isAmoled) Color.Black else Color(0xFF06070B)

    val animatedAccent by animateColorAsState(
        targetValue = bannerMeta.accentColor,
        animationSpec = if (reduceMotion) snap() else tween(360, easing = Motion.EaseOutQuint),
        label = "giftV5Accent",
    )
    LaunchedEffect(bannerMeta.accentColor) {
        onActiveSceneAccentChange?.invoke(bannerMeta.accentColor)
    }
    LaunchedEffect(selectedTier.id, selectedTier.priceTag, selectedTier.title) {
        onSelectedTierChange?.invoke(selectedTier.id, selectedTier.priceTag, selectedTier.title)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        // 1. Live App Preview Stage (Profile / Switcher / Header morph)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(146.dp)
                .clip(PreviewStageShape)
                .background(if (isAmoled) Color(0xFF090A0E) else Color(0xFF0D1017))
                .border(0.6.dp, animatedAccent.copy(alpha = 0.28f), PreviewStageShape)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCard,
                    role = Role.Button,
                    onClickLabel = "Next scene",
                    onClick = {
                        if (previewBannerKeys.size > 1) {
                            selectedBannerIndex = (safeBannerIndex + 1) % previewBannerKeys.size
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = contextTabIndex,
                transitionSpec = {
                    if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                    else fadeIn(tween(180, easing = Motion.EaseOutQuint)) togetherWith fadeOut(tween(120, easing = Motion.DrawerCurve))
                },
                contentAlignment = Alignment.Center,
                label = "v5ContextStage",
            ) { tab ->
                when (tab) {
                    0 -> Box(modifier = Modifier.fillMaxSize()) {
                        Crossfade(
                            targetState = selectedBannerKey,
                            animationSpec = if (reduceMotion) snap() else tween(220, easing = Motion.EaseOutQuint),
                            label = "v5HeroBanner",
                        ) { sceneKey ->
                            PixelArtBannerBackdrop(
                                bannerKey = sceneKey,
                                requireEntitlementCheck = false,
                                animate = true,
                                usePreviewTeaser = true,
                                topScrimAlpha = 0.14f,
                                bottomScrimAlpha = 0.72f,
                                horizontalLeftScrimAlpha = 0.68f,
                                showBottomAccentHairline = true,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            selectedAvatarMeta?.let { av ->
                                Crossfade(
                                    targetState = av.key,
                                    animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
                                    label = "v5HeroAvatar",
                                ) { key ->
                                    val item = previewAvatars.firstOrNull { it.key == key } ?: av
                                    GiftedAvatarThumbnail(
                                        avatarKey = item.key,
                                        label = item.label,
                                        artUrl = item.artUrl,
                                        usePreviewTeaser = true,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = cleanProfileName,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 17.sp,
                                        letterSpacing = (-0.25).sp,
                                        color = Color.White,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        append(bannerMeta.title)
                                        if (selectedAvatarMeta != null) {
                                            append(" · ")
                                            append(shortAvatarLabel(selectedAvatarMeta.label))
                                        }
                                    },
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 12.5.sp,
                                        color = EuthopiarColors.TextWhite72,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    1 -> Row(
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            selectedAvatarMeta?.let { av ->
                                GiftedAvatarThumbnail(
                                    avatarKey = av.key,
                                    label = av.label,
                                    artUrl = av.artUrl,
                                    usePreviewTeaser = true,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, Color.White.copy(alpha = 0.92f), CircleShape),
                                )
                            }
                            Text(
                                text = cleanProfileName,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 12.sp,
                                    color = Color.White,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "G",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 16.sp,
                                        color = EuthopiarColors.TextWhite42,
                                    ),
                                )
                            }
                            Text(
                                text = "Guest",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 12.sp,
                                    color = EuthopiarColors.TextWhite42,
                                ),
                                maxLines = 1,
                            )
                        }
                    }

                    else -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(ShapeFull)
                                .border(0.6.dp, Color.White.copy(alpha = 0.18f), ShapeFull),
                        ) {
                            PixelArtBannerBackdrop(
                                bannerKey = selectedBannerKey,
                                requireEntitlementCheck = false,
                                animate = false,
                                usePreviewTeaser = true,
                                topScrimAlpha = 0.25f,
                                bottomScrimAlpha = 0.62f,
                                horizontalLeftScrimAlpha = 0.78f,
                                showBottomAccentHairline = false,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "EUTHOPIAR",
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        letterSpacing = 1.1.sp,
                                        color = Color.White,
                                    ),
                                )
                                selectedAvatarMeta?.let { av ->
                                    GiftedAvatarThumbnail(
                                        avatarKey = av.key,
                                        label = av.label,
                                        artUrl = av.artUrl,
                                        usePreviewTeaser = true,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, Color.White.copy(alpha = 0.92f), CircleShape),
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Top bar on your home screen",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 11.5.sp,
                                color = EuthopiarColors.TextWhite42,
                            ),
                        )
                    }
                }
            }
        }

        // Calm underline context switcher (zero heavy pill boxes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
        ) {
            listOf("Profile", "Switcher", "Header").forEachIndexed { idx, label ->
                val active = idx == contextTabIndex
                val textColor by animateColorAsState(
                    targetValue = if (active) Color.White else EuthopiarColors.TextWhite42,
                    animationSpec = if (reduceMotion) snap() else tween(160, easing = Motion.EaseOutQuint),
                    label = "v5CtxInk_$idx",
                )
                val lineScale by animateFloatAsState(
                    targetValue = if (active) 1f else 0f,
                    animationSpec = if (reduceMotion) snap() else tween(200, easing = Motion.EaseOutQuint),
                    label = "v5CtxLine_$idx",
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Tab,
                            onClick = { contextTabIndex = idx },
                        )
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = label,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            color = textColor,
                        ),
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.5.dp)
                            .graphicsLayer {
                                scaleX = lineScale
                                alpha = lineScale
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                            }
                            .clip(ShapeFull)
                            .background(Color.White),
                    )
                }
            }
        }

        // 2. Concise Plain Headline
        Text(
            text = "Make your profile move.",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 27.sp,
                lineHeight = 30.sp,
                letterSpacing = (-0.75).sp,
                color = Color.White,
            ),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${previewBannerKeys.size} looping pixel scenes and ${previewAvatars.size} avatars. Streaming stays free and ad-free.",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 13.5.sp,
                lineHeight = 19.5.sp,
                color = EuthopiarColors.TextWhite72,
            ),
        )

        Spacer(modifier = Modifier.height(24.dp))

        // 3. Open Scene Grid (zero sideways rail, zero overlays stamped on art)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Scenes",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.5.sp,
                    letterSpacing = (-0.2).sp,
                    color = Color.White,
                ),
            )
            Text(
                text = "Shuffle",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = animatedAccent,
                ),
                modifier = Modifier
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClick = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                            if (previewBannerKeys.size > 1) {
                                selectedBannerIndex = (safeBannerIndex + 1) % previewBannerKeys.size
                            }
                            if (previewAvatars.size > 1) {
                                val curAvIdx = previewAvatars.indexOfFirst { it.key == selectedAvatarKey }.coerceAtLeast(0)
                                selectedAvatarKey = previewAvatars[(curAvIdx + 3) % previewAvatars.size].key
                            }
                        },
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        if (previewBannerKeys.isNotEmpty()) {
            val leadKey = previewBannerKeys.first()
            SceneLookbookTile(
                bannerKey = leadKey,
                isSelected = safeBannerIndex == 0,
                isLead = true,
                animate = safeBannerIndex == 0,
                trailingMeta = "${previewBannerKeys.size} scenes",
                onClick = { selectedBannerIndex = 0 },
            )
            val firstPair = previewBannerKeys.drop(1).take(2)
            if (firstPair.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    firstPair.forEachIndexed { idx, key ->
                        val actualIdx = idx + 1
                        SceneLookbookTile(
                            bannerKey = key,
                            isSelected = safeBannerIndex == actualIdx,
                            isLead = false,
                            animate = safeBannerIndex == actualIdx,
                            trailingMeta = null,
                            onClick = { selectedBannerIndex = actualIdx },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (firstPair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }

            val extraScenes = previewBannerKeys.drop(3)
            if (extraScenes.isNotEmpty()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = scenesExpanded,
                    enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(180, easing = Motion.EaseOutQuint)) + expandVertically(tween(240, easing = Motion.EaseOutQuint)),
                    exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(120)) + shrinkVertically(tween(180, easing = Motion.DrawerCurve)),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 10.dp),
                    ) {
                        extraScenes.chunked(2).forEachIndexed { pairIdx, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                pair.forEachIndexed { colIdx, key ->
                                    val actualIdx = 3 + pairIdx * 2 + colIdx
                                    SceneLookbookTile(
                                        bannerKey = key,
                                        isSelected = safeBannerIndex == actualIdx,
                                        isLead = false,
                                        animate = safeBannerIndex == actualIdx,
                                        trailingMeta = null,
                                        onClick = { selectedBannerIndex = actualIdx },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (scenesExpanded) "Show fewer scenes" else "Show all ${previewBannerKeys.size} scenes",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = EuthopiarColors.TextWhite54,
                    ),
                    modifier = Modifier
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClick = { scenesExpanded = !scenesExpanded },
                        )
                        .padding(vertical = 4.dp),
                )
            }
        }

        // 4. Expandable Open Avatar Grid (no dead +N tile, zero sideways rail)
        if (previewAvatars.isNotEmpty()) {
            Spacer(modifier = Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Avatars",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.5.sp,
                        letterSpacing = (-0.2).sp,
                        color = Color.White,
                    ),
                )
                selectedAvatarMeta?.let { av ->
                    val isAnim = remember(av.key) { PixelArtCatalog.isAnimatedAvatar(av.key) }
                    Text(
                        text = buildString {
                            append(shortAvatarLabel(av.label))
                            if (isAnim) append(" · Animated")
                        },
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 12.5.sp,
                            color = EuthopiarColors.TextWhite42,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.height(11.dp))

            val hasMoreAvatars = previewAvatars.size > 5
            val topAvatars = if (hasMoreAvatars) previewAvatars.take(5) else previewAvatars
            val extraAvatars = if (hasMoreAvatars) previewAvatars.drop(5) else emptyList()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                topAvatars.forEach { av ->
                    AvatarPickerCircle(
                        avatar = av,
                        selected = av.key == selectedAvatarKey,
                        ringGapColor = screenBg,
                        accentColor = animatedAccent,
                        reduceMotion = reduceMotion,
                        onClick = { selectedAvatarKey = av.key },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (hasMoreAvatars) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(0.6.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                            .pressable(
                                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                role = Role.Button,
                                onClickLabel = if (avatarsExpanded) "Show fewer avatars" else "Show all avatars",
                                onClick = { avatarsExpanded = !avatarsExpanded },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (avatarsExpanded) "Less" else "+${extraAvatars.size}",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.5.sp,
                                color = EuthopiarColors.TextWhite72,
                            ).tabularNumbers(),
                            maxLines = 1,
                        )
                    }
                } else {
                    repeat((6 - topAvatars.size).coerceAtLeast(0)) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            if (extraAvatars.isNotEmpty()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = avatarsExpanded,
                    enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(180, easing = Motion.EaseOutQuint)) + expandVertically(tween(240, easing = Motion.EaseOutQuint)),
                    exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(120)) + shrinkVertically(tween(180, easing = Motion.DrawerCurve)),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 10.dp),
                    ) {
                        extraAvatars.chunked(6).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                rowItems.forEach { av ->
                                    AvatarPickerCircle(
                                        avatar = av,
                                        selected = av.key == selectedAvatarKey,
                                        ringGapColor = screenBg,
                                        accentColor = animatedAccent,
                                        reduceMotion = reduceMotion,
                                        onClick = { selectedAvatarKey = av.key },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat((6 - rowItems.size).coerceAtLeast(0)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Quiet Hairline Tier Chooser (zero card trio, zero glow soup)
        Spacer(modifier = Modifier.height(26.dp))
        Text(
            text = "Choose a drop",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.5.sp,
                letterSpacing = (-0.2).sp,
                color = Color.White,
            ),
        )
        Spacer(modifier = Modifier.height(10.dp))
        HairlineDivider()
        tierOptions.forEach { option ->
            val isSelected = option.id == selectedTierId
            val radioBorder by animateColorAsState(
                targetValue = if (isSelected) Color.White else Color.White.copy(alpha = 0.28f),
                animationSpec = if (reduceMotion) snap() else tween(160, easing = Motion.EaseOutQuint),
                label = "v5RadioBorder_${option.id}",
            )
            val priceColor by animateColorAsState(
                targetValue = if (isSelected) Color.White else EuthopiarColors.TextWhite72,
                animationSpec = if (reduceMotion) snap() else tween(160, easing = Motion.EaseOutQuint),
                label = "v5PriceInk_${option.id}",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 58.dp)
                    .pressable(
                        scaleDown = 0.985f,
                        role = Role.RadioButton,
                        onClickLabel = option.title,
                        onClick = { selectedTierId = option.id },
                    )
                    .padding(horizontal = 2.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, radioBorder, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSelected,
                        enter = if (reduceMotion) fadeIn(snap()) else scaleIn(spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium), initialScale = 0.2f) + fadeIn(tween(120)),
                        exit = if (reduceMotion) fadeOut(snap()) else scaleOut(tween(100), targetScale = 0.2f) + fadeOut(tween(100)),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = option.title,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                                letterSpacing = (-0.2).sp,
                                color = Color.White,
                            ),
                            maxLines = 1,
                        )
                        if (option.hint != null) {
                            Text(
                                text = option.hint,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp,
                                    color = animatedAccent,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        text = option.desc,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 12.2.sp,
                            color = EuthopiarColors.TextWhite42,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = option.priceTag,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        color = priceColor,
                    ).tabularNumbers(),
                    maxLines = 1,
                )
            }
            HairlineDivider()
        }

        // 6. Honest Indie Promise + Supporters Wall link
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Zero ads. Zero locked streams. Built by one indie developer — support keeps servers running and cosmetics are a thank-you.",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                color = EuthopiarColors.TextWhite54,
            ),
        )
        if (onViewSupportersClick != null) {
            Spacer(modifier = Modifier.height(10.dp))
            HairlineDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClick = onViewSupportersClick,
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = supportersSummary ?: "Supporters wall",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.5.sp,
                        color = EuthopiarColors.TextWhite82,
                    ).tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = EuthopiarColors.TextWhite42,
                    modifier = Modifier.size(18.dp),
                )
            }
            HairlineDivider()
        }

        if (showEmbeddedCta) {
            Spacer(modifier = Modifier.height(16.dp))
            PrimaryButton(
                text = "Support Euthopiar",
                icon = Icons.Outlined.Coffee,
                ambientGlowColor = animatedAccent,
                onClick = {
                    if (onSupportClick != null) onSupportClick()
                    else showSupportChooser = true
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (onClaimOrTransferClick != null) {
                Spacer(modifier = Modifier.height(8.dp))
                val secPress = rememberLiquidPressState()
                val secProgress = animateLiquidPressProgress(isPressed = secPress.isPressed)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .adaptiveGlassPressable(
                            pressState = secPress,
                            liquidSwellScale = 1.02f,
                            frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                            role = Role.Button,
                            onClick = onClaimOrTransferClick,
                        )
                        .adaptiveGlassSurface(
                            shape = ShapeFull,
                            cornerRadius = 22.dp,
                            hazeState = hazeState,
                            pressProgress = secProgress,
                            appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                            isAmoled = isAmoled,
                        )
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LockOpen,
                            contentDescription = null,
                            tint = EuthopiarColors.TextWhite88,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = claimButtonLabel,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.5.sp,
                                color = Color.White,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (showSupportChooser) {
        SupportProviderChooserDialog(
            userEmail = userEmail,
            onDismiss = { showSupportChooser = false },
        )
    }
}

@Composable
private fun SceneLookbookTile(
    bannerKey: String,
    isSelected: Boolean,
    isLead: Boolean,
    animate: Boolean,
    trailingMeta: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resolved = remember(bannerKey) { PixelArtCatalog.resolveBanner(bannerKey) }
    val shape = if (isLead) LeadSceneShape else SmallSceneShape
    Column(
        modifier = modifier
            .fillMaxWidth()
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleCard,
                role = Role.Button,
                onClickLabel = resolved.title,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isLead) 108.dp else 70.dp)
                .graphicsLayer { alpha = if (isSelected) 1f else 0.88f }
                .clip(shape)
                .background(Color(0xFF0D1017))
                .then(
                    if (isSelected) Modifier.border(2.dp, Color.White, shape)
                    else Modifier.border(0.5.dp, Color.White.copy(alpha = 0.12f), shape)
                ),
        ) {
            PixelBannerBitmapImage(
                bundled = resolved,
                animate = animate,
                usePreviewTeaser = true,
                contentDescription = resolved.title,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = resolved.title,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    fontSize = 12.2.sp,
                    color = if (isSelected) Color.White else EuthopiarColors.TextWhite72,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailingMeta != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = trailingMeta,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 11.5.sp,
                        color = EuthopiarColors.TextWhite42,
                    ).tabularNumbers(),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AvatarPickerCircle(
    avatar: UnlockedCosmeticItem,
    selected: Boolean,
    ringGapColor: Color,
    accentColor: Color,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAnimated = remember(avatar.key) { PixelArtCatalog.isAnimatedAvatar(avatar.key) }
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "v5AvatarScale",
    )
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                role = Role.Button,
                onClickLabel = avatar.label,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .then(
                    if (selected) {
                        Modifier
                            .border(1.5.dp, Color.White, CircleShape)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(ringGapColor)
                    } else {
                        Modifier.border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    }
                ),
            contentAlignment = Alignment.Center,
        ) {
            GiftedAvatarThumbnail(
                avatarKey = avatar.key,
                label = avatar.label,
                artUrl = avatar.artUrl,
                usePreviewTeaser = true,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        }
        if (isAnimated) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(ringGapColor)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(accentColor),
            )
        }
    }
}

private fun shortAvatarLabel(raw: String): String =
    raw.replace("Premium Avatar ", "Edition ").trim().ifEmpty { "Avatar" }

private fun AppTypography.captionCompat(sizeSp: Int): TextStyle = TextStyle(
    fontFamily = AppFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp + 4).sp,
)

@Composable
fun ProfileCosmeticsTeaseBanner(
    previewProfileName: String,
    onExploreGiftBox: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED ||
        !CoreBuildConfig.IS_SIDELOAD_BUILD ||
        LocalEntitlements.current.hasAnyCosmetics
    ) return

    val reduceMotion = LocalReduceMotion.current
    val previewBannerKeys = remember { PixelArtCatalog.bundledBannerKeys }
    var selectedBannerIndex by remember(previewBannerKeys) { mutableIntStateOf(0) }
    val selectedBannerKey = previewBannerKeys.getOrElse(selectedBannerIndex) { "pixel.neon_skyline" }
    val bannerMeta = remember(selectedBannerKey) {
        PixelArtCatalog.resolveBanner(selectedBannerKey)
    }
    val collectorAvatar = remember {
        PixelArtCatalog.allBundledCosmeticDescriptors()[CosmeticSlot.AVATAR_PRESET].orEmpty().firstOrNull()
    }
    val cleanProfileName = remember(previewProfileName) {
        previewProfileName.trim().ifEmpty { "Your Profile" }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeCard)
            .background(EuthopiarColors.SurfaceLow)
            .border(EuthopiarGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.28f), ShapeCard),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCard,
                    role = Role.Button,
                    onClickLabel = "Next Pixel Scene",
                    onClick = {
                        if (previewBannerKeys.isNotEmpty()) {
                            selectedBannerIndex = (selectedBannerIndex + 1) % previewBannerKeys.size
                        }
                    },
                ),
        ) {
            Crossfade(
                targetState = selectedBannerKey,
                animationSpec = if (reduceMotion) snap() else tween(200, easing = Motion.EaseOutQuint),
                label = "profileTeaseBanner",
            ) { sceneKey ->
                PixelArtBannerBackdrop(
                    bannerKey = sceneKey,
                    requireEntitlementCheck = false,
                    animate = true,
                    usePreviewTeaser = true,
                    topScrimAlpha = 0.20f,
                    bottomScrimAlpha = 0.78f,
                    horizontalLeftScrimAlpha = 0.62f,
                    showBottomAccentHairline = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (previewBannerKeys.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(ShapeFull)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .border(EuthopiarGlassTokens.HairlineWidth, Color.White.copy(alpha = 0.18f), ShapeFull)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${selectedBannerIndex + 1}/${previewBannerKeys.size}",
                        style = AppTypography.captionCompat(10).tabularNumbers().copy(
                            color = EuthopiarColors.TextWhite88,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(1.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (collectorAvatar != null) {
                        GiftedAvatarThumbnail(
                            avatarKey = collectorAvatar.key,
                            label = collectorAvatar.label,
                            artUrl = collectorAvatar.artUrl,
                            usePreviewTeaser = true,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cleanProfileName,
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
                        text = bannerMeta.title,
                        style = AppGlassTypography.caption.copy(
                            fontSize = 11.sp,
                            color = EuthopiarColors.TextWhite72,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Animated scenes & collector avatars",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Included when you support Euthopiar.",
                    style = AppGlassTypography.caption.copy(
                        fontSize = 11.sp,
                        color = EuthopiarColors.TextWhite54,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(ShapeFull)
                    .background(Color.White)
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                        role = Role.Button,
                        onClick = onExploreGiftBox,
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Explore",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = EuthopiarColors.TextDark,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}
