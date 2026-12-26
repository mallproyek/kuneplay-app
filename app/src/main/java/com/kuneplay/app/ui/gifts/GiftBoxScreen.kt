package com.kuneplay.app.ui.gifts

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.kuneplay.app.R
import com.kuneplay.app.core.BuildConfig as CoreBuildConfig
import com.kuneplay.app.core.gifts.CosmeticSanitizer
import com.kuneplay.app.core.gifts.CosmeticSlot
import com.kuneplay.app.core.gifts.EntitlementSnapshot
import com.kuneplay.app.core.gifts.GiftApiException
import com.kuneplay.app.core.gifts.GiftEntitlement
import com.kuneplay.app.core.gifts.GiftGrantRecord
import com.kuneplay.app.core.gifts.GiftStatus
import com.kuneplay.app.core.gifts.UnlockedCosmeticItem
import com.kuneplay.app.data.gifts.GiftManager
import com.kuneplay.app.data.gifts.GiftRedeemOutcome
import com.kuneplay.app.data.gifts.LocalEntitlements
import com.kuneplay.app.data.gifts.PixelArtCatalog
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.profile.ProfileManager
import com.kuneplay.app.data.profile.ProfileRepository
import com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
import com.kuneplay.app.ui.components.EuthopiarGlassDialog
import com.kuneplay.app.ui.components.EuthopiarStickyHeaderBar
import com.kuneplay.app.ui.components.HeaderGlassActionButton
import com.kuneplay.app.ui.components.IsolateSeparateWindowOverlayLocals
import com.kuneplay.app.ui.components.PrimaryButton
import com.kuneplay.app.ui.profile.AvatarWithThinRing
import com.kuneplay.app.ui.profile.GiftedAvatarThumbnail
import com.kuneplay.app.ui.profile.HairlineDivider
import com.kuneplay.app.ui.settings.components.OpenSettingsSectionHeader
import com.kuneplay.app.ui.settings.components.SettingsTokens
import com.kuneplay.app.ui.settings.components.settingsGlass
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppSmallFontFamily
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarHeaderTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.GoldAccent
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.adaptiveGlassSurface
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.glassElevationShadow
import com.kuneplay.app.ui.theme.liquidBackdropSource
import com.kuneplay.app.ui.theme.liquidButtonIconMotion
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberActiveScreenLiquidBackdropController
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import com.kuneplay.app.ui.util.findActivity
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GiftBoxScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    onOpenSupportersWall: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val coroutineScope = rememberCoroutineScope()
    val syncManager = remember(context) { SupabaseSyncManager.getInstance(context) }
    val giftManager = remember(context) { GiftManager.getInstance(context) }
    val profileManager = remember(context) { ProfileManager.getInstance(context) }

    val session by syncManager.sessionFlow.collectAsState()
    val entitlements = LocalEntitlements.current
    val grants by giftManager.grants.collectAsState()
    val pendingCode by giftManager.pendingGiftCode.collectAsState()
    val isSyncing by giftManager.isSyncing.collectAsState()
    val clockTampered by giftManager.clockTamperDetected.collectAsState()
    val supportersWall by giftManager.supportersWall.collectAsState()
    val activeProfile by profileManager.activeProfile.collectAsState()
    val profiles by ProfileRepository.profiles.collectAsState()

    var codeInput by remember { mutableStateOf("") }
    var codeStatusMessage by remember { mutableStateOf<String?>(null) }
    var codeIsError by remember { mutableStateOf(false) }
    var isRedeeming by remember { mutableStateOf(false) }
    var redeemCodeExpanded by remember { mutableStateOf(false) }
    var hadPendingCode by remember { mutableStateOf(!pendingCode.isNullOrBlank()) }

    var bmacEmailInput by remember { mutableStateOf("") }
    var bmacIdInput by remember { mutableStateOf("") }
    var bmacStatusMessage by remember { mutableStateOf<String?>(null) }
    var bmacIsError by remember { mutableStateOf(false) }
    var isClaimingBmac by remember { mutableStateOf(false) }

    var equipDialogGrant by remember { mutableStateOf<GiftGrantRecord?>(null) }
    var choicePickerGrant by remember { mutableStateOf<GiftGrantRecord?>(null) }
    var quickEquipCosmetic by remember { mutableStateOf<UnlockedCosmeticItem?>(null) }
    var showBmacClaimDialog by remember { mutableStateOf(false) }
    var showSupportChooser by remember { mutableStateOf(false) }
    var pendingTransferConfirm by remember { mutableStateOf<Pair<String, String>?>(null) }
    var unwrappingGrantId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (CoreBuildConfig.IS_SIDELOAD_BUILD && supportersWall == null) {
            giftManager.refreshSupportersWall(syncManager.giftClient)
        }
    }

    LaunchedEffect(pendingCode) {
        val saved = pendingCode
        if (!saved.isNullOrBlank()) {
            hadPendingCode = true
            if (codeInput.isBlank()) {
                codeInput = saved
            }
            redeemCodeExpanded = true
        } else if (hadPendingCode) {
            hadPendingCode = false
            codeInput = ""
        }
    }

    LaunchedEffect(session?.userId) {
        val uid = session?.userId
        if (!uid.isNullOrBlank()) {
            giftManager.syncWithServer(syncManager.giftClient, uid, forceRefresh = false)
        }
    }

    fun startGoogleSignIn() {
        val hostActivity = activity
        if (hostActivity != null) {
            coroutineScope.launch {
                val signRes = syncManager.signInWithGoogle(hostActivity)
                if (signRes.isFailure) {
                    onShowMessage(signRes.exceptionOrNull()?.message ?: "Google sign-in failed")
                }
            }
        } else {
            onShowMessage("Sign in from Settings -> Google Account")
        }
    }

    fun refreshGifts() {
        val uid = session?.userId ?: return
        coroutineScope.launch {
            val res = giftManager.syncWithServer(syncManager.giftClient, uid, forceRefresh = true)
            res.exceptionOrNull()?.let { err ->
                val code = (err as? GiftApiException)?.code ?: ""
                onShowMessage(GiftManager.humanizeGiftError(code, err.message))
            }
        }
    }

    fun submitCodeRedemption() {
        if (codeInput.isBlank() || isRedeeming) return
        val normalized = CosmeticSanitizer.normalizeGiftCode(codeInput)
        isRedeeming = true
        coroutineScope.launch {
            val outcome = giftManager.redeemCodeOrStash(
                giftClient = if (session != null) syncManager.giftClient else null,
                rawCode = normalized,
                currentUserId = session?.userId,
                offerGlobalEquipPrompt = false,
            )
            isRedeeming = false
            when (outcome) {
                is GiftRedeemOutcome.Redeemed -> {
                    codeInput = ""
                    codeIsError = false
                    codeStatusMessage = "Unlocked ${outcome.grant.title}!"
                    if (outcome.grant.hasPendingChoices) {
                        choicePickerGrant = outcome.grant
                    } else if (outcome.grant.hasEquippableCosmetics()) {
                        equipDialogGrant = outcome.grant
                    }
                }
                is GiftRedeemOutcome.StashedPendingSignIn -> {
                    codeIsError = false
                    codeStatusMessage = "Saved code ${outcome.normalizedCode}. Sign in with Google to claim it."
                }
                is GiftRedeemOutcome.Failed -> {
                    codeIsError = true
                    codeStatusMessage = outcome.message
                }
            }
        }
    }

    val unopenedGrants = remember(grants) {
        grants.filter { it.statusEnum == GiftStatus.UNOPENED }
    }
    val nowMs = remember(grants, entitlements) {
        maxOf(System.currentTimeMillis(), entitlements.verifiedAtMs)
    }
    val activeGrants = remember(grants, nowMs) {
        grants.filter { it.isCurrentlyEffective(nowMs) }
    }
    val pastGrants = remember(grants, nowMs) {
        grants.filter { it.statusEnum == GiftStatus.REVOKED || (it.statusEnum == GiftStatus.ACTIVE && !it.isCurrentlyEffective(nowMs)) }
    }

    val unlockedBanners = remember(entitlements) {
        entitlements.unlockedPixelBanners().distinctBy {
            CosmeticSanitizer.sanitizeCosmeticKey(it.key) ?: it.key.trim().lowercase()
        }
    }
    val unlockedAvatars = remember(entitlements) {
        entitlements.unlockedAvatars().distinctBy {
            CosmeticSanitizer.sanitizeCosmeticKey(it.key) ?: it.key.trim().lowercase()
        }
    }
    val isSupporterOrCollector = entitlements.hasAnyCosmetics || activeGrants.isNotEmpty()

    val supportersTotal = (supportersWall?.membersCount ?: 0) + (supportersWall?.donatorsCount ?: 0)
    val supportersSummary = remember(supportersTotal) {
        if (supportersTotal > 0) "Supporters wall · $supportersTotal credited" else null
    }
    val currentSession = session
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val windowDims = rememberWindowDimensions()
    val density = LocalDensity.current
    val hazeState = remember { HazeState() }
    val ambientHazeState = remember { HazeState() }
    val giftBackdropController = rememberActiveScreenLiquidBackdropController()
    val scrollState = rememberScrollState()
    val screenBg = if (isAmoled) Color.Black else Color(0xFF06070B)

    val initialEquippedBannerKey = activeProfile.equippedPixelBannerKey()
        ?.takeIf { entitlements.hasCosmetic(CosmeticSlot.PIXEL_BANNER, it) }
        ?: unlockedBanners.firstOrNull()?.key
    val ownedAccent = remember(initialEquippedBannerKey) {
        initialEquippedBannerKey?.let { PixelArtCatalog.resolveBanner(it).accentColor } ?: GoldAccent
    }
    var previewSceneAccent by remember { mutableStateOf(GoldAccent) }
    var activeTierCta by remember { mutableStateOf("Member") }
    var activeTierPrice by remember { mutableStateOf(com.kuneplay.app.core.gifts.SupporterConfig.MEMBERSHIP_MEMBER_PRICE_TAG) }

    val targetAmbientAccent = if (isSupporterOrCollector) ownedAccent else previewSceneAccent
    val ambientAccent by animateColorAsState(
        targetValue = targetAmbientAccent,
        animationSpec = if (reduceMotion) snap() else tween(460, easing = Motion.EaseOutQuint),
        label = "giftScreenAmbientAccent"
    )

    val topBarHeight = EuthopiarHeaderTokens.barHeight(windowDims.isCompactHeight)
    val headerScrollFadePx = with(density) { 88.dp.toPx() }
    val headerGlassFraction by remember {
        derivedStateOf {
            EuthopiarHeaderTokens.smootherStep(scrollState.value.toFloat() / headerScrollFadePx)
        }
    }
    val showStickyBuyDock = !isSupporterOrCollector && CoreBuildConfig.IS_SIDELOAD_BUILD

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
    ) {
        // Outer source captures BOTH ambient gradient and scrolling content for the sticky header
        // (Haze for Frosted + AGSL LiquidBackdropController for Liquid Glass).
        // Inner sibling Box captures ONLY the ambient gradient into ambientHazeState so in-page cards never self-nest.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .liquidBackdropSource(giftBackdropController, active = giftBackdropController != null)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (!isAmoled) Modifier.hazeSource(state = ambientHazeState) else Modifier)
                    .drawBehind {
                        drawRect(screenBg)
                        drawRect(
                            brush = Brush.radialGradient(
                                0.0f to ambientAccent.copy(alpha = if (isAmoled) 0.16f else 0.22f),
                                0.55f to ambientAccent.copy(alpha = 0.05f),
                                1.0f to Color.Transparent,
                                center = Offset(size.width * 0.56f, 120.dp.toPx()),
                                radius = size.width * 0.92f
                            )
                        )
                    }
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .windowInsetsPadding(
                        WindowInsets.statusBars.union(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Top)
                        )
                    )
                    .navigationBarsPadding()
                    .adaptiveHorizontalSafePadding(baseStart = 16.dp, baseEnd = 16.dp, includeRailClearance = false)
                    .padding(
                        top = topBarHeight + 8.dp,
                        bottom = if (showStickyBuyDock) 112.dp else 28.dp
                    )
            ) {
                // Unopened Direct Drops (Always First — Upgraded Press-and-Hold Wax Seal Card)
                if (unopenedGrants.isNotEmpty()) {
                    OpenSettingsSectionHeader(title = "Waiting to unwrap (${unopenedGrants.size})")
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        unopenedGrants.forEach { grant ->
                            UnopenedDropRevealCard(
                                grant = grant,
                                isUnwrapping = unwrappingGrantId == grant.id,
                                hazeState = if (!isAmoled) ambientHazeState else null,
                                onChooseRewards = { choicePickerGrant = grant },
                                onRequestUnwrap = {
                                    val uid = currentSession?.userId ?: return@UnopenedDropRevealCard
                                    if (unwrappingGrantId != null) return@UnopenedDropRevealCard
                                    unwrappingGrantId = grant.id
                                    coroutineScope.launch {
                                        val res = giftManager.unboxGift(
                                            giftClient = syncManager.giftClient,
                                            grantId = grant.id,
                                            currentUserId = uid,
                                            offerGlobalEquipPrompt = false,
                                        )
                                        unwrappingGrantId = null
                                        res.fold(
                                            onSuccess = { opened ->
                                                if (opened.hasPendingChoices) {
                                                    choicePickerGrant = opened
                                                } else if (opened.hasEquippableCosmetics()) {
                                                    equipDialogGrant = opened
                                                } else {
                                                    onShowMessage("Unwrapped ${opened.title}")
                                                }
                                            },
                                            onFailure = { err ->
                                                val c = (err as? GiftApiException)?.code ?: ""
                                                if (c == "CHOICES_REQUIRED") {
                                                    choicePickerGrant = grant
                                                } else {
                                                    onShowMessage(GiftManager.humanizeGiftError(c, err.message))
                                                }
                                            },
                                        )
                                    }
                                },
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

        if (isSupporterOrCollector) {
            // STATE A — Supporter / Collector Mode
            SupporterShowcaseHeroCard(
                activeProfileName = activeProfile.name,
                activeProfileAvatarId = activeProfile.avatarId,
                equippedBannerKey = activeProfile.equippedPixelBannerKey()
                    ?.takeIf { entitlements.hasCosmetic(CosmeticSlot.PIXEL_BANNER, it) },
                unlockedBanners = unlockedBanners,
                unlockedAvatarsCount = unlockedAvatars.size,
                entitlements = entitlements,
                userEmail = currentSession?.email,
                isSignedIn = currentSession != null,
                isSyncing = isSyncing,
                clockTampered = clockTampered,
                hazeState = ambientHazeState,
                onRefreshClick = {
                    if (currentSession != null) refreshGifts() else startGoogleSignIn()
                },
                onEquipHeroBanner = { bannerKey ->
                    val currentOwner = ProfileRepository.findProfileWearingCosmetic(
                        slot = CosmeticSlot.PIXEL_BANNER.wireName,
                        key = bannerKey,
                        excludeProfileId = activeProfile.id,
                    )
                    val matchingItem = unlockedBanners.firstOrNull { it.key == bannerKey }
                    if (currentOwner != null && matchingItem != null) {
                        quickEquipCosmetic = matchingItem
                    } else {
                        ProfileRepository.equipCosmeticExclusive(
                            activeProfile.id,
                            CosmeticSlot.PIXEL_BANNER.wireName,
                            bannerKey,
                        )
                        val title = matchingItem?.label ?: PixelArtCatalog.resolveBanner(bannerKey).title
                        onShowMessage("Equipped $title on ${activeProfile.name}")
                    }
                },
            )

            // A2. Interactive Unlocked Wardrobe
            if (unlockedBanners.isNotEmpty() || unlockedAvatars.isNotEmpty()) {
                GiftBoxUnlockedWardrobeSection(
                    unlockedBanners = unlockedBanners,
                    unlockedAvatars = unlockedAvatars,
                    profiles = profiles,
                    activeProfile = activeProfile,
                    onQuickEquip = { quickEquipCosmetic = it },
                )
            }

            // A3. Quiet Upgrade Card
            if (CoreBuildConfig.IS_SIDELOAD_BUILD && !entitlements.hasAllCosmeticsAccess) {
                GiftBoxQuietUpgradeCard(
                    ambientHazeState = ambientHazeState,
                    onUpgradeClick = { showSupportChooser = true },
                )
            }

            // A4. Active Passes
            if (activeGrants.isNotEmpty()) {
                GiftBoxActivePassesSection(
                    activeGrants = activeGrants,
                    unlockedBannersCount = unlockedBanners.size,
                    unlockedAvatarsCount = unlockedAvatars.size,
                    ambientHazeState = ambientHazeState,
                    onEquipGrant = { equipDialogGrant = it },
                )
            }

            // A5. Unified Utilities & Community Card
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            GiftBoxSupporterUtilitiesCard(
                ambientHazeState = ambientHazeState,
                redeemCodeExpanded = redeemCodeExpanded,
                onToggleRedeemExpanded = { redeemCodeExpanded = !redeemCodeExpanded },
                codeInput = codeInput,
                onCodeInputChange = {
                    codeInput = it.uppercase()
                    codeStatusMessage = null
                },
                codeStatusMessage = codeStatusMessage,
                codeIsError = codeIsError,
                isRedeeming = isRedeeming,
                onRedeemClick = ::submitCodeRedemption,
                supportersTotal = supportersTotal,
                onOpenClaimDialog = { showBmacClaimDialog = true },
                onOpenSupportersWall = onOpenSupportersWall,
                onOpenSupportChooser = { showSupportChooser = true },
            )
        } else {
            // STATE B — Non-Supporter Mode

            // B1. Pending Code Callout
            val activePendingCode = pendingCode
            if (currentSession == null && !activePendingCode.isNullOrBlank()) {
                GiftBoxPendingCodeCallout(
                    pendingCode = activePendingCode,
                    ambientHazeState = ambientHazeState,
                    ambientAccent = ambientAccent,
                    onSignInClick = ::startGoogleSignIn,
                )
                Spacer(modifier = Modifier.height(Dimens.spacing16))
            }

            // B2. Flagship Compact V2-A Obsidian Keynote Stage
            if (CoreBuildConfig.IS_SIDELOAD_BUILD) {
                SupporterCosmeticsPreviewCard(
                    previewProfileName = activeProfile.name,
                    supportersSummary = supportersSummary,
                    onSupportClick = { showSupportChooser = true },
                    userEmail = currentSession?.email,
                    onViewSupportersClick = onOpenSupportersWall,
                    onClaimOrTransferClick = { showBmacClaimDialog = true },
                    hazeState = if (!isAmoled) ambientHazeState else null,
                    showEmbeddedCta = false,
                    onActiveSceneAccentChange = { previewSceneAccent = it },
                    onSelectedTierChange = { _, price, cta ->
                        activeTierPrice = price
                        activeTierCta = cta
                    },
                )
                Spacer(modifier = Modifier.height(14.dp))
            }

            // B3. Single Unified Account & Claim Card
            GiftBoxNonSupporterAccountCard(
                userEmail = currentSession?.email,
                isSignedIn = currentSession != null,
                clockTampered = clockTampered,
                ambientHazeState = ambientHazeState,
                ambientAccent = ambientAccent,
                onSignInClick = ::startGoogleSignIn,
                redeemCodeExpanded = redeemCodeExpanded,
                onToggleRedeemExpanded = { redeemCodeExpanded = !redeemCodeExpanded },
                codeInput = codeInput,
                onCodeInputChange = {
                    codeInput = it.uppercase()
                    codeStatusMessage = null
                },
                codeStatusMessage = codeStatusMessage,
                codeIsError = codeIsError,
                isRedeeming = isRedeeming,
                onRedeemClick = ::submitCodeRedemption,
                onOpenClaimDialog = { showBmacClaimDialog = true },
            )
        }

        // Past & Ended (Both States)
        if (pastGrants.isNotEmpty()) {
            GiftBoxPastGrantsSection(pastGrants = pastGrants)
        }
        }
        }

        GiftBoxStickyTopBar(
            headerGlassFraction = headerGlassFraction,
            hazeState = hazeState,
            giftBackdropController = giftBackdropController,
            isSignedIn = currentSession != null,
            isSyncing = isSyncing,
            reduceMotion = reduceMotion,
            onBack = onBack,
            onRefresh = ::refreshGifts,
        )

        GiftBoxStickyUnlockDock(
            visible = showStickyBuyDock,
            reduceMotion = reduceMotion,
            screenBg = screenBg,
            ambientAccent = ambientAccent,
            activeTierCta = activeTierCta,
            activeTierPrice = activeTierPrice,
            onSupportClick = { showSupportChooser = true },
        )
    }

    equipDialogGrant?.let { grant ->
        PostUnboxEquipDialog(
            grant = grant,
            onDismiss = { equipDialogGrant = null },
            onEquippedFeedback = onShowMessage,
        )
    }

    val activeUid = session?.userId
    choicePickerGrant?.let { grant ->
        if (!activeUid.isNullOrBlank()) {
            TierChoicePickerDialog(
                grant = grant,
                userId = activeUid,
                onDismiss = { choicePickerGrant = null },
                onFinalized = { unlockedGrant ->
                    choicePickerGrant = null
                    equipDialogGrant = unlockedGrant
                },
            )
        }
    }

    quickEquipCosmetic?.let { item ->
        QuickCosmeticEquipDialog(
            cosmetic = item,
            onDismiss = { quickEquipCosmetic = null },
            onEquippedFeedback = onShowMessage,
        )
    }

    if (showSupportChooser) {
        SupportProviderChooserDialog(
            userEmail = session?.email,
            onDismiss = { showSupportChooser = false },
            onShowMessage = onShowMessage,
        )
    }

    if (showBmacClaimDialog) {
        BmacReceiptClaimDialog(
            isSignedIn = currentSession != null,
            userEmail = currentSession?.email,
            emailInput = bmacEmailInput,
            idInput = bmacIdInput,
            statusMessage = bmacStatusMessage,
            isError = bmacIsError,
            isClaiming = isClaimingBmac,
            onEmailChange = {
                bmacEmailInput = it
                bmacStatusMessage = null
            },
            onIdChange = {
                bmacIdInput = it
                bmacStatusMessage = null
            },
            onSignInClick = ::startGoogleSignIn,
            onSubmitClaim = {
                val uid = currentSession?.userId ?: return@BmacReceiptClaimDialog
                if (bmacEmailInput.isBlank() || bmacIdInput.isBlank() || isClaimingBmac) return@BmacReceiptClaimDialog
                val emailToSubmit = bmacEmailInput
                val idToSubmit = bmacIdInput
                isClaimingBmac = true
                bmacStatusMessage = null
                coroutineScope.launch {
                    val res = giftManager.claimBmacSupport(
                        giftClient = syncManager.giftClient,
                        bmacEmail = emailToSubmit,
                        supportId = idToSubmit,
                        currentUserId = uid,
                        offerGlobalEquipPrompt = false,
                    )
                    isClaimingBmac = false
                    res.fold(
                        onSuccess = { grant ->
                            bmacEmailInput = ""
                            bmacIdInput = ""
                            bmacIsError = false
                            bmacStatusMessage = null
                            showBmacClaimDialog = false
                            onShowMessage("Linked ${grant.title}!")
                            if (grant.hasPendingChoices) {
                                choicePickerGrant = grant
                            } else if (grant.hasEquippableCosmetics()) {
                                equipDialogGrant = grant
                            }
                        },
                        onFailure = { err ->
                            val c = (err as? GiftApiException)?.code ?: ""
                            if (c == "CLAIM_OWNED_BY_OTHER_ACCOUNT") {
                                bmacStatusMessage = null
                                showBmacClaimDialog = false
                                pendingTransferConfirm = emailToSubmit to idToSubmit
                            } else {
                                bmacIsError = true
                                bmacStatusMessage = GiftManager.humanizeGiftError(c, err.message)
                            }
                        },
                    )
                }
            },
            onDismiss = {
                if (!isClaimingBmac) {
                    showBmacClaimDialog = false
                }
            },
        )
    }

    pendingTransferConfirm?.let { (transferEmail, transferId) ->
        EuthopiarGlassDialog(
            title = "Shift Supporter Perks Here?",
            message = "This supporter membership or donation is currently active on another Google account. Shifting it to this account will immediately move those perks and supporter cosmetics here (7-day transfer cooldown applies).",
            confirmText = if (isClaimingBmac) "Transferring..." else "Move Perks Here",
            dismissText = "Cancel",
            isDestructive = false,
            onConfirm = {
                val uid = session?.userId ?: return@EuthopiarGlassDialog
                pendingTransferConfirm = null
                isClaimingBmac = true
                coroutineScope.launch {
                    val res = giftManager.claimBmacSupport(
                        giftClient = syncManager.giftClient,
                        bmacEmail = transferEmail,
                        supportId = transferId,
                        currentUserId = uid,
                        confirmTransfer = true,
                        offerGlobalEquipPrompt = false,
                    )
                    isClaimingBmac = false
                    res.fold(
                        onSuccess = { shiftedGrant ->
                            bmacEmailInput = ""
                            bmacIdInput = ""
                            bmacIsError = false
                            bmacStatusMessage = null
                            onShowMessage("Moved ${shiftedGrant.title} to this account!")
                            if (shiftedGrant.hasPendingChoices) {
                                choicePickerGrant = shiftedGrant
                            } else if (shiftedGrant.hasEquippableCosmetics()) {
                                equipDialogGrant = shiftedGrant
                            }
                        },
                        onFailure = { err ->
                            val c = (err as? GiftApiException)?.code ?: ""
                            onShowMessage(GiftManager.humanizeGiftError(c, err.message))
                        },
                    )
                }
            },
            onDismiss = { pendingTransferConfirm = null },
        )
    }
}

@Composable
private fun GiftBoxUnlockedWardrobeSection(
    unlockedBanners: List<UnlockedCosmeticItem>,
    unlockedAvatars: List<UnlockedCosmeticItem>,
    profiles: List<com.kuneplay.app.data.profile.UserProfile>,
    activeProfile: com.kuneplay.app.data.profile.UserProfile,
    onQuickEquip: (UnlockedCosmeticItem) -> Unit,
) {
    OpenSettingsSectionHeader(title = "Your collection")
    Spacer(modifier = Modifier.height(Dimens.spacing8))

    if (unlockedBanners.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(GoldAccent),
                )
                Text(
                    text = "Pixel scenes",
                    style = AppGlassTypography.sectionLabel,
                )
                Text(
                    text = "${unlockedBanners.size}",
                    style = AppGlassTypography.caption.tabularNumbers().copy(
                        fontSize = 11.sp,
                        color = GoldAccent.copy(alpha = 0.85f),
                    ),
                )
            }
            Text(
                text = "Tap to equip",
                style = AppGlassTypography.caption.copy(
                    fontSize = 11.sp,
                    color = EuthopiarColors.TextWhite45,
                ),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            itemsIndexed(
                items = unlockedBanners,
                key = { idx, item -> "vault_banner_${item.key}_$idx" },
            ) { _, item ->
                val wornBy = profiles.firstOrNull { it.equippedPixelBannerKey() == item.key }
                val isOnActive = wornBy?.id == activeProfile.id
                val resolvedMeta = remember(item.key, item.label) {
                    PixelArtCatalog.resolveBanner(item.key, item.label)
                }
                Column(
                    modifier = Modifier
                        .width(216.dp)
                        .clip(ShapeL)
                        .background(Color(0xFF101117))
                        .border(
                            width = if (isOnActive) 1.5.dp else EuthopiarGlassTokens.HairlineWidth,
                            color = if (isOnActive) Color.White else EuthopiarGlassTokens.HairlineBorder,
                            shape = ShapeL,
                        )
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClick = { onQuickEquip(item) },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(70.dp),
                    ) {
                        PixelArtBannerBackdrop(
                            bannerKey = item.key,
                            animate = false,
                            topScrimAlpha = 0.08f,
                            bottomScrimAlpha = 0.24f,
                            horizontalLeftScrimAlpha = 0.14f,
                            showBottomAccentHairline = isOnActive,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isOnActive) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Equipped",
                                    tint = EuthopiarColors.TextDark,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        } else if (wornBy != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .clip(ShapeFull)
                                    .background(Color.Black.copy(alpha = 0.68f))
                                    .border(
                                        EuthopiarGlassTokens.HairlineWidth,
                                        GoldAccent.copy(alpha = 0.50f),
                                        ShapeFull,
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = "On ${wornBy.name}",
                                    style = AppGlassTypography.caption.copy(
                                        fontSize = 10.sp,
                                        color = GoldAccent,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = resolvedMeta.title,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = if (isOnActive) Color.White else EuthopiarColors.TextWhite88,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when {
                                isOnActive -> "On ${activeProfile.name}"
                                wornBy != null -> "On ${wornBy.name} · Tap to move"
                                else -> "Tap to equip"
                            },
                            style = AppGlassTypography.caption.copy(
                                fontSize = 11.sp,
                                color = if (isOnActive) GoldAccent else EuthopiarColors.TextWhite54,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }

    if (unlockedAvatars.isNotEmpty()) {
        if (unlockedBanners.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(GoldAccent),
                )
                Text(
                    text = "Collector avatars",
                    style = AppGlassTypography.sectionLabel,
                )
                Text(
                    text = "${unlockedAvatars.size}",
                    style = AppGlassTypography.caption.tabularNumbers().copy(
                        fontSize = 11.sp,
                        color = GoldAccent.copy(alpha = 0.85f),
                    ),
                )
            }
            Text(
                text = "1 per profile",
                style = AppGlassTypography.caption.copy(
                    fontSize = 11.sp,
                    color = EuthopiarColors.TextWhite45,
                ),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            itemsIndexed(
                items = unlockedAvatars,
                key = { idx, item -> "vault_avatar_${item.key}_$idx" },
            ) { _, item ->
                val wornBy = profiles.firstOrNull {
                    it.avatarId == item.key || it.avatarPresetId == item.key
                }
                val isOnActive = wornBy?.id == activeProfile.id
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(72.dp)
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClick = { onQuickEquip(item) },
                        ),
                ) {
                    Box(
                        modifier = Modifier.size(62.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isOnActive) 2.dp else 0.75.dp,
                                    color = when {
                                        isOnActive -> Color.White
                                        wornBy != null -> EuthopiarGlassTokens.HairlineBorder
                                        else -> GoldAccent.copy(alpha = 0.45f)
                                    },
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            GiftedAvatarThumbnail(
                                avatarKey = item.key,
                                label = item.label,
                                artUrl = item.artUrl,
                                contentDescription = item.label,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape),
                            )
                        }
                        if (isOnActive) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .border(Dimens.StrokeWidth, EuthopiarColors.TextDark, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Check,
                                    contentDescription = "Equipped",
                                    tint = EuthopiarColors.TextDark,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        } else if (wornBy != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(EuthopiarColors.Background)
                                    .border(0.75.dp, GoldAccent.copy(alpha = 0.55f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SwapHoriz,
                                    contentDescription = "On ${wornBy.name}",
                                    tint = GoldAccent,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = if (wornBy != null) {
                            "On ${wornBy.name}"
                        } else {
                            item.label.replace("Premium Avatar ", "Edition ")
                        },
                        style = AppGlassTypography.caption.copy(
                            fontSize = 10.sp,
                            color = when {
                                wornBy != null -> GoldAccent
                                isOnActive -> Color.White
                                else -> EuthopiarColors.TextWhite54
                            },
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun GiftBoxQuietUpgradeCard(
    ambientHazeState: HazeState,
    onUpgradeClick: () -> Unit,
) {
    val totalBundledAvatars = remember {
        PixelArtCatalog.allBundledCosmeticDescriptors()[CosmeticSlot.AVATAR_PRESET].orEmpty().size
    }
    Spacer(modifier = Modifier.height(Dimens.spacing20))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeCard)
            .settingsGlass(shape = ShapeCard, hazeState = ambientHazeState)
            .border(EuthopiarGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.26f), ShapeCard)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Unlock the full vault",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Color.White,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "All ${formatCountNoun(PixelArtCatalog.bundledBannerKeys.size, "scene", "scenes")}, ${formatCountNoun(totalBundledAvatars, "avatar", "avatars")} & future drops from \$5.",
                style = AppGlassTypography.caption.tabularNumbers().copy(
                    fontSize = 11.sp,
                    color = EuthopiarColors.TextWhite54,
                ),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = 36.dp)
                .clip(ShapeFull)
                .background(Color.White.copy(alpha = 0.12f))
                .border(EuthopiarGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.42f), ShapeFull)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClick = onUpgradeClick,
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Upgrade",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = Color.White,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun GiftBoxActivePassesSection(
    activeGrants: List<GiftGrantRecord>,
    unlockedBannersCount: Int,
    unlockedAvatarsCount: Int,
    ambientHazeState: HazeState,
    onEquipGrant: (GiftGrantRecord) -> Unit,
) {
    OpenSettingsSectionHeader(title = "Active passes (${activeGrants.size})")
    Spacer(modifier = Modifier.height(Dimens.spacing8))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        activeGrants.forEach { grant ->
            val accent = categoryAccentColor(grant.categoryEnum, grant.presentation.accentHex)
            val hasAllAccessFeature = grant.entitlements.any {
                it is GiftEntitlement.FeatureUnlock &&
                    (it.key == EntitlementSnapshot.ALL_COSMETICS_ACCESS_FEATURE ||
                        it.key == EntitlementSnapshot.CREATOR_ALL_ACCESS_FEATURE)
            }
            val explicitCount = grant.entitlements.count { it is GiftEntitlement.CosmeticUnlock }
            val nonCosmeticSummary = remember(grant) {
                grant.entitlements.mapNotNull { ent ->
                    when (ent) {
                        is GiftEntitlement.BadgeGrant -> ent.label.ifBlank { ent.key }
                        is GiftEntitlement.FeatureUnlock -> ent.label.ifBlank { ent.key }
                        is GiftEntitlement.QuotaOverride -> ent.label.ifBlank { "${ent.key}: ${ent.limit}" }
                        is GiftEntitlement.CustomFlag -> ent.label.ifBlank { ent.key }
                        else -> null
                    }
                }.joinToString(" · ")
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeCard)
                    .settingsGlass(shape = ShapeCard, hazeState = ambientHazeState)
                    .border(EuthopiarGlassTokens.HairlineWidth, accent.copy(alpha = 0.30f), ShapeCard)
                    .padding(Dimens.spacing16),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = categoryDisplayBadge(grant.categoryEnum, grant.presentation.badgeText),
                        style = AppGlassTypography.caption.copy(
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Text(
                        text = formatGiftExpirySummary(grant.expiresAtMs),
                        style = AppGlassTypography.caption,
                    )
                }
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = grant.title,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = Color.White,
                    ),
                )
                if (hasAllAccessFeature || grant.hasEquippableCosmetics()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (hasAllAccessFeature) {
                                buildString {
                                    append("All ")
                                    append(formatCountNoun(unlockedBannersCount, "scene", "scenes"))
                                    append(", ")
                                    append(formatCountNoun(unlockedAvatarsCount, "avatar", "avatars"))
                                    append(" & future drops")
                                }
                            } else if (explicitCount == 1) {
                                "1 cosmetic unlocked"
                            } else {
                                "$explicitCount cosmetics unlocked"
                            },
                            style = AppGlassTypography.caption.tabularNumbers().copy(
                                fontSize = 12.sp,
                                color = if (hasAllAccessFeature) GoldAccent.copy(alpha = 0.88f) else EuthopiarColors.TextWhite72,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .clip(ShapeFull)
                                .background(EuthopiarColors.SurfaceElevated)
                                .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeFull)
                                .pressable(
                                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                    role = Role.Button,
                                    onClick = { onEquipGrant(grant) },
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Equip",
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = Color.White,
                                ),
                            )
                        }
                    }
                } else if (nonCosmeticSummary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = nonCosmeticSummary,
                        style = AppGlassTypography.caption.copy(color = EuthopiarColors.TextWhite72),
                    )
                }
            }
        }
    }
}

@Composable
private fun GiftBoxSupporterUtilitiesCard(
    ambientHazeState: HazeState,
    redeemCodeExpanded: Boolean,
    onToggleRedeemExpanded: () -> Unit,
    codeInput: String,
    onCodeInputChange: (String) -> Unit,
    codeStatusMessage: String?,
    codeIsError: Boolean,
    isRedeeming: Boolean,
    onRedeemClick: () -> Unit,
    supportersTotal: Int,
    onOpenClaimDialog: () -> Unit,
    onOpenSupportersWall: (() -> Unit)?,
    onOpenSupportChooser: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeCard)
            .settingsGlass(shape = ShapeCard, hazeState = ambientHazeState)
            .padding(Dimens.spacing16),
    ) {
        RedeemCodeExpanderBlock(
            rowTitle = "Redeem a gift code",
            expanded = redeemCodeExpanded,
            onToggleExpanded = onToggleRedeemExpanded,
            codeInput = codeInput,
            onCodeInputChange = onCodeInputChange,
            codeStatusMessage = codeStatusMessage,
            codeIsError = codeIsError,
            isRedeeming = isRedeeming,
            onRedeemClick = onRedeemClick,
        )

        if (CoreBuildConfig.IS_SIDELOAD_BUILD) {
            Spacer(modifier = Modifier.height(4.dp))
            HairlineDivider()
            UtilityActionRow(
                title = "Link or shift a supporter receipt",
                trailing = {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = EuthopiarColors.TextWhite54,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = onOpenClaimDialog,
            )
            if (onOpenSupportersWall != null) {
                HairlineDivider()
                UtilityActionRow(
                    title = "Supporters Wall",
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (supportersTotal > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(ShapeFull)
                                        .background(GoldAccent.copy(alpha = 0.14f))
                                        .border(
                                            EuthopiarGlassTokens.HairlineWidth,
                                            GoldAccent.copy(alpha = 0.40f),
                                            ShapeFull,
                                        )
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = "$supportersTotal",
                                        style = AppGlassTypography.caption.tabularNumbers().copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = GoldAccent,
                                        ),
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = EuthopiarColors.TextWhite54,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    onClick = onOpenSupportersWall,
                )
            }
            HairlineDivider()
            UtilityActionRow(
                title = "Support Euthopiar",
                trailing = {
                    Icon(
                        imageVector = Icons.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = EuthopiarColors.TextWhite54,
                        modifier = Modifier.size(16.dp),
                    )
                },
                onClick = onOpenSupportChooser,
            )
        }
    }
}

@Composable
private fun GiftBoxPendingCodeCallout(
    pendingCode: String,
    ambientHazeState: HazeState,
    ambientAccent: Color,
    onSignInClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeCard)
            .settingsGlass(shape = ShapeCard, hazeState = ambientHazeState)
            .border(EuthopiarGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.45f), ShapeCard)
            .padding(Dimens.spacing16),
    ) {
        Text(
            text = "Gift code $pendingCode is saved",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = Color.White,
            ),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Sign in with Google to claim it automatically.",
            style = AppGlassTypography.caption.copy(
                fontSize = 12.sp,
                color = EuthopiarColors.TextWhite72,
            ),
        )
        Spacer(modifier = Modifier.height(12.dp))
        PrimaryButton(
            text = "Sign in with Google",
            onClick = onSignInClick,
            ambientGlowColor = ambientAccent,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun GiftBoxNonSupporterAccountCard(
    userEmail: String?,
    isSignedIn: Boolean,
    clockTampered: Boolean,
    ambientHazeState: HazeState,
    ambientAccent: Color,
    onSignInClick: () -> Unit,
    redeemCodeExpanded: Boolean,
    onToggleRedeemExpanded: () -> Unit,
    codeInput: String,
    onCodeInputChange: (String) -> Unit,
    codeStatusMessage: String?,
    codeIsError: Boolean,
    isRedeeming: Boolean,
    onRedeemClick: () -> Unit,
    onOpenClaimDialog: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeCard)
            .settingsGlass(shape = ShapeCard, hazeState = ambientHazeState)
            .padding(Dimens.spacing16),
    ) {
        if (!isSignedIn) {
            Text(
                text = "Google account",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = Color.White,
                ),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Sign in so unlocked cosmetics stay synced across reinstalls and devices.",
                style = AppGlassTypography.caption.copy(
                    fontSize = 12.sp,
                    color = EuthopiarColors.TextWhite72,
                ),
            )
            Spacer(modifier = Modifier.height(12.dp))
            PrimaryButton(
                text = "Sign in with Google",
                onClick = onSignInClick,
                ambientGlowColor = ambientAccent,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = userEmail ?: "Signed in with Google",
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
                    text = if (clockTampered) {
                        "Device clock out of sync — tap Refresh above to verify"
                    } else {
                        "Ready for gifts & automatic supporter delivery"
                    },
                    style = AppGlassTypography.caption.copy(
                        color = if (clockTampered) EuthopiarColors.Warning else EuthopiarColors.TextWhite54,
                    ),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HairlineDivider()

        RedeemCodeExpanderBlock(
            rowTitle = "Have a gift code?",
            expanded = redeemCodeExpanded,
            onToggleExpanded = onToggleRedeemExpanded,
            codeInput = codeInput,
            onCodeInputChange = onCodeInputChange,
            codeStatusMessage = codeStatusMessage,
            codeIsError = codeIsError,
            isRedeeming = isRedeeming,
            onRedeemClick = onRedeemClick,
        )

        if (CoreBuildConfig.IS_SIDELOAD_BUILD) {
            HairlineDivider()
            UtilityActionRow(
                title = "Already supported? Link or shift receipt",
                trailing = {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = EuthopiarColors.TextWhite54,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = onOpenClaimDialog,
            )
        }
    }
}

@Composable
private fun GiftBoxPastGrantsSection(
    pastGrants: List<GiftGrantRecord>,
) {
    OpenSettingsSectionHeader(title = "Past & ended (${pastGrants.size})")
    Spacer(modifier = Modifier.height(Dimens.spacing8))
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
        pastGrants.forEach { grant ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ShapeM)
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(EuthopiarGlassTokens.HairlineWidth, SettingsTokens.HairlineDivider, ShapeM)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = null,
                    tint = EuthopiarColors.TextWhite42,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = grant.title,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = EuthopiarColors.TextWhite54,
                        ),
                    )
                    Text(
                        text = grant.revokeReason ?: if (grant.statusEnum == GiftStatus.REVOKED) "Revoked" else "Expired",
                        style = AppGlassTypography.caption,
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxScope.GiftBoxStickyTopBar(
    headerGlassFraction: Float,
    hazeState: HazeState,
    giftBackdropController: com.kuneplay.app.ui.theme.LiquidBackdropController?,
    isSignedIn: Boolean,
    isSyncing: Boolean,
    reduceMotion: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    EuthopiarStickyHeaderBar(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .zIndex(20f)
            .then(
                if (headerGlassFraction > 0.25f) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* Absorb header taps while scrolled */ }
                } else {
                    Modifier
                }
            ),
        visible = true,
        glassFraction = { headerGlassFraction },
        hazeState = hazeState,
        liquidBackdropController = giftBackdropController,
        showArtworkScrim = false,
        horizontalBasePadding = Dimens.spacing16,
        includeRailClearance = false,
    ) { isFloatingOverArtwork ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HeaderGlassActionButton(
                onClickLabel = stringResource(R.string.onboarding_back),
                onClick = onBack,
                floatingOverArtwork = isFloatingOverArtwork,
                hazeState = hazeState,
                scrollDockFraction = headerGlassFraction,
            ) { pressProgress ->
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.onboarding_back),
                    tint = Color.White.copy(alpha = 0.96f),
                    modifier = Modifier
                        .size(20.dp)
                        .liquidButtonIconMotion(
                            pressProgress = pressProgress,
                            nudgeX = (-2).dp,
                            scaleBoost = 0.16f,
                            reduceMotion = reduceMotion,
                        ),
                )
            }
            Text(
                text = "Creator Gift Box",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    letterSpacing = (-0.25).sp,
                    color = Color.White,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = (0.86f + 0.14f * headerGlassFraction).coerceIn(0f, 1f) },
            )
            if (isSignedIn) {
                HeaderGlassActionButton(
                    onClickLabel = "Refresh Gift Box",
                    onClick = onRefresh,
                    floatingOverArtwork = isFloatingOverArtwork,
                    hazeState = hazeState,
                    scrollDockFraction = headerGlassFraction,
                ) { pressProgress ->
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Refresh",
                            tint = Color.White,
                            modifier = Modifier
                                .size(18.dp)
                                .liquidButtonIconMotion(
                                    pressProgress = pressProgress,
                                    scaleBoost = 0.16f,
                                    reduceMotion = reduceMotion,
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.GiftBoxStickyUnlockDock(
    visible: Boolean,
    reduceMotion: Boolean,
    screenBg: Color,
    ambientAccent: Color,
    activeTierCta: String,
    activeTierPrice: String,
    onSupportClick: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(220, easing = Motion.EaseOutQuint)) + slideInVertically(tween(260, easing = Motion.EaseOutQuint)) { it / 2 },
        exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(180)) + slideOutVertically(tween(220, easing = Motion.DrawerCurve)) { it / 2 },
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .zIndex(24f),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* Block taps behind the dock */ }
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.28f to screenBg.copy(alpha = 0.88f),
                        1.0f to screenBg.copy(alpha = 0.98f),
                    )
                )
                .navigationBarsPadding()
                .adaptiveHorizontalSafePadding(baseStart = 16.dp, baseEnd = 16.dp, includeRailClearance = false)
                .padding(top = 14.dp, bottom = 10.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                PrimaryButton(
                    text = "Support Euthopiar",
                    icon = Icons.Outlined.Coffee,
                    ambientGlowColor = ambientAccent,
                    onClick = onSupportClick,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "$activeTierCta · $activeTierPrice · One Google account",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 11.sp,
                        color = EuthopiarColors.TextWhite42,
                    ).tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupporterShowcaseHeroCard(
    activeProfileName: String,
    activeProfileAvatarId: String,
    equippedBannerKey: String?,
    unlockedBanners: List<UnlockedCosmeticItem>,
    unlockedAvatarsCount: Int,
    entitlements: EntitlementSnapshot,
    userEmail: String?,
    isSignedIn: Boolean,
    isSyncing: Boolean,
    clockTampered: Boolean,
    hazeState: HazeState,
    onRefreshClick: () -> Unit,
    onEquipHeroBanner: (String) -> Unit,
) {
    val heroBannerKey = equippedBannerKey ?: unlockedBanners.firstOrNull()?.key
    val activeSceneTitle = remember(equippedBannerKey) {
        equippedBannerKey?.let { PixelArtCatalog.resolveBanner(it).title }
    }
    val statusTitle = remember(entitlements) {
        when {
            entitlements.hasCreatorAllAccess -> "Creator Studio"
            entitlements.hasBadge("member_plus") || entitlements.hasFeature("member_plus_access") -> "Member Plus"
            entitlements.hasBadge("bmac_member") -> "Member"
            entitlements.hasAllCosmeticsAccess -> "Legend Pass"
            entitlements.unlockedBadges.isNotEmpty() -> entitlements.unlockedBadges.first().label.ifBlank { "Supporter Vault" }
            else -> "Supporter Vault"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeCard)
            .settingsGlass(shape = ShapeCard, hazeState = hazeState)
            .border(EuthopiarGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.34f), ShapeCard),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
        ) {
            if (heroBannerKey != null) {
                PixelArtBannerBackdrop(
                    bannerKey = heroBannerKey,
                    animate = true,
                    topScrimAlpha = 0.22f,
                    bottomScrimAlpha = 0.78f,
                    horizontalLeftScrimAlpha = 0.68f,
                    showBottomAccentHairline = true,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(EuthopiarColors.SurfaceLow),
                )
            }

            if (equippedBannerKey == null && heroBannerKey != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(ShapeFull)
                        .background(Color.Black.copy(alpha = 0.56f))
                        .border(EuthopiarGlassTokens.HairlineWidth, GoldAccent.copy(alpha = 0.45f), ShapeFull)
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClick = { onEquipHeroBanner(heroBannerKey) },
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "Equip on $activeProfileName",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = GoldAccent,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!isSignedIn) {
                HeaderGlassActionButton(
                    onClickLabel = "Sign in with Google",
                    onClick = onRefreshClick,
                    floatingOverArtwork = true,
                    hazeState = null,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) { _ ->
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.LockOpen,
                            contentDescription = "Sign in",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AvatarWithThinRing(
                    avatarId = activeProfileAvatarId,
                    avatarSize = 50.dp,
                    ringGap = 2.dp,
                    ringBorderWidth = 1.dp,
                    ringColor = GoldAccent.copy(alpha = 0.65f),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeProfileName,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp,
                            color = Color.White,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = activeSceneTitle ?: "No scene equipped yet",
                        style = AppGlassTypography.caption.copy(
                            fontSize = 12.sp,
                            color = EuthopiarColors.TextWhite72,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.spacing16),
        ) {
            Text(
                text = statusTitle,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = Color.White,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = buildString {
                    append(formatCountNoun(unlockedBanners.size, "scene", "scenes"))
                    append(" · ")
                    append(formatCountNoun(unlockedAvatarsCount, "avatar", "avatars"))
                    append(" unlocked")
                },
                style = AppGlassTypography.caption.tabularNumbers().copy(
                    fontSize = 12.sp,
                    color = GoldAccent.copy(alpha = 0.90f),
                ),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = when {
                    clockTampered -> "Device clock out of sync — tap Refresh to verify"
                    isSignedIn -> userEmail ?: "Signed in with Google"
                    else -> "Sign in with Google to keep gifts synced"
                },
                style = AppGlassTypography.caption.copy(
                    fontSize = 11.sp,
                    color = if (clockTampered) EuthopiarColors.Warning else EuthopiarColors.TextWhite54,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (entitlements.unlockedBadges.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    entitlements.unlockedBadges.forEach { badge ->
                        Row(
                            modifier = Modifier
                                .clip(ShapeFull)
                                .background(GoldAccent.copy(alpha = 0.14f))
                                .border(
                                    EuthopiarGlassTokens.HairlineWidth,
                                    GoldAccent.copy(alpha = 0.42f),
                                    ShapeFull,
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = badge.label.ifBlank { badge.key },
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = Color.White,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RedeemCodeExpanderBlock(
    rowTitle: String,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    codeInput: String,
    onCodeInputChange: (String) -> Unit,
    codeStatusMessage: String?,
    codeIsError: Boolean,
    isRedeeming: Boolean,
    onRedeemClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClick = onToggleExpanded,
                )
                .padding(vertical = Dimens.spacing8),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ConfirmationNumber,
                    contentDescription = null,
                    tint = EuthopiarColors.TextWhite72,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = rowTitle,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        color = Color.White,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = EuthopiarColors.TextWhite54,
                modifier = Modifier.size(18.dp),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Dimens.spacing8),
            ) {
                Text(
                    text = "Enter a gift or drop code (e.g. EUTH-7K9P-M2XQ-4VTR).",
                    style = AppGlassTypography.caption,
                )
                Spacer(modifier = Modifier.height(10.dp))
                GiftMonochromeInputBox(
                    value = codeInput,
                    onValueChange = onCodeInputChange,
                    placeholder = "EUTH-XXXX-XXXX-XXXX",
                    monospace = true,
                )
                AnimatedVisibility(visible = !codeStatusMessage.isNullOrBlank()) {
                    Column {
                        Spacer(modifier = Modifier.height(Dimens.spacing8))
                        Text(
                            text = codeStatusMessage.orEmpty(),
                            style = AppGlassTypography.caption.copy(
                                color = if (codeIsError) Color(0xFFFF7A7A) else GoldAccent.copy(alpha = 0.92f),
                            ),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                PrimaryButton(
                    text = if (isRedeeming) "Redeeming..." else "Redeem Code",
                    enabled = codeInput.isNotBlank() && !isRedeeming,
                    isFaded = codeInput.isBlank(),
                    onClick = onRedeemClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun UtilityActionRow(
    title: String,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = Dimens.spacing8),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = EuthopiarColors.TextWhite88,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
        )
        trailing()
    }
}

@Composable
private fun BmacReceiptClaimDialog(
    isSignedIn: Boolean,
    userEmail: String?,
    emailInput: String,
    idInput: String,
    statusMessage: String?,
    isError: Boolean,
    isClaiming: Boolean,
    onEmailChange: (String) -> Unit,
    onIdChange: (String) -> Unit,
    onSignInClick: () -> Unit,
    onSubmitClaim: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val scrimTint = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimTint else Color.Black
    val scrimAlpha = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimAlpha else EuthopiarGlassTokens.ScrimAlpha

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        IsolateSeparateWindowOverlayLocals {
            ApplyWindowBlurEffect(dismissing = isClaiming)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimTint.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    )
                    .padding(Dimens.spacing20),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .heightIn(max = 600.dp)
                        .glassElevationShadow(
                            cornerRadius = EuthopiarGlassTokens.RadiusDialog,
                            elevationAlpha = if (isLiquidGlass) 0.36f else 0.24f,
                            ambientBlur = 20.dp,
                            ambientDrop = 10.dp,
                        )
                        .euthopiarGlassCard(
                            shape = ShapeDialog,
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
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SUPPORTER PERKS",
                            style = AppGlassTypography.caption.copy(
                                color = GoldAccent,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                letterSpacing = 0.6.sp,
                            ),
                        )
                        Text(
                            text = "Link Supporter Receipt",
                            style = AppGlassTypography.sheetTitle.copy(fontSize = 18.sp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .pressable(
                                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                role = Role.Button,
                                onClickLabel = "Close",
                                onClick = onDismiss,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = EuthopiarColors.TextWhite54,
                            modifier = Modifier.size(Dimens.iconM),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HairlineDivider()
                Spacer(modifier = Modifier.height(14.dp))

                if (!isSignedIn) {
                    Text(
                        text = "Sign in with Google first to link your supporter receipt (Buy Me a Coffee, Ko-fi, GitHub Sponsors, or Razorpay) and keep supporter perks tied safely to your account.",
                        style = AppGlassTypography.body.copy(
                            color = EuthopiarColors.TextWhite88,
                            fontSize = 13.sp,
                        ),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .clip(ShapeFull)
                            .background(Color.White)
                            .pressable(
                                scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                                role = Role.Button,
                                onClick = onSignInClick,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Sign in with Google",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = EuthopiarColors.TextDark,
                            ),
                        )
                    }
                } else {
                    Text(
                        text = buildString {
                            append("Enter the email and ID from your receipt")
                            if (!userEmail.isNullOrBlank()) {
                                append(" to link or move perks onto $userEmail")
                            }
                            append(". Transfers are available once every 7 days.")
                        },
                        style = AppGlassTypography.caption.copy(
                            fontSize = 12.sp,
                            color = EuthopiarColors.TextWhite72,
                        ),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    GiftMonochromeInputBox(
                        value = emailInput,
                        onValueChange = onEmailChange,
                        placeholder = "Receipt email",
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    GiftMonochromeInputBox(
                        value = idInput,
                        onValueChange = onIdChange,
                        placeholder = stringResource(R.string.support_claim_id_hint),
                    )
                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(Dimens.spacing8))
                        Text(
                            text = statusMessage,
                            style = AppGlassTypography.caption.copy(
                                color = if (isError) Color(0xFFFF7A7A) else GoldAccent.copy(alpha = 0.92f),
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    val canSubmit = emailInput.isNotBlank() && idInput.isNotBlank() && !isClaiming
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .adaptiveGlassPressable(
                                enabled = canSubmit,
                                liquidSwellScale = 1.03f,
                                frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                                role = Role.Button,
                                onClick = onSubmitClaim,
                            )
                            .clip(ShapeFull)
                            .background(if (canSubmit) Color.White else Color.White.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (isClaiming) "Verifying..." else "Link Supporter Receipt",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = EuthopiarColors.TextDark,
                            ),
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun GiftMonochromeInputBox(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    monospace: Boolean = false,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.buttonHeight)
            .clip(ShapeM)
            .background(EuthopiarColors.SurfaceSubtle)
            .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeM)
            .padding(horizontal = 14.dp, vertical = Dimens.spacing12),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = TextStyle(
                    fontFamily = if (monospace) FontFamily.Monospace else AppFontFamily,
                    fontSize = 14.sp,
                    color = EuthopiarColors.TextWhite42,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(Color.White),
            textStyle = TextStyle(
                fontFamily = if (monospace) FontFamily.Monospace else AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = Color.White,
                letterSpacing = if (monospace) 0.8.sp else 0.sp,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun formatCountNoun(count: Int, singular: String, plural: String): String =
    if (count == 1) "$count $singular" else "$count $plural"
