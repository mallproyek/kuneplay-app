package com.kuneplay.app.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.data.profile.ProfileManager
import com.kuneplay.app.data.profile.ProfileWatchStats
import com.kuneplay.app.data.profile.ProfileWatchStatsRepository
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.profile.AvatarWithThinRing
import com.kuneplay.app.ui.profile.ProfileGlassChip
import com.kuneplay.app.ui.profile.ProfileGlassPill
import com.kuneplay.app.ui.profile.ProfileManagementSheet
import com.kuneplay.app.ui.profile.ProfileWatchStatsCard
import com.kuneplay.app.ui.profile.SettingsHairlineRow
import com.kuneplay.app.ui.settings.components.GoogleCloudAccountCard
import com.kuneplay.app.ui.settings.components.settingsPressable
import com.kuneplay.app.ui.settings.models.SettingsCategory
import com.kuneplay.app.ui.settings.models.SettingsPage
import com.kuneplay.app.ui.settings.models.isVisibleFor
import com.kuneplay.app.ui.settings.search.SettingsSearchBar
import com.kuneplay.app.ui.settings.search.getAllSettingsSearchEntries
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.GoldAccent
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalNavigationLayout
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.gpuStaggeredEntrance
import com.kuneplay.app.ui.theme.rememberCenteredContentPadding
import com.kuneplay.app.ui.theme.tabularNumbers

@Composable
fun SettingsRootScreen(
    onNavigateToPage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val profileManager = remember { ProfileManager.getInstance(context) }
    val activeProfile by profileManager.activeProfile.collectAsState()
    val tvManager = remember { com.kuneplay.app.data.tv.TvCompanionManager.getInstance(context) }
    val tvConnectionState by tvManager.connectionState.collectAsState()
    val tvConnectedDevice by tvManager.connectedTv.collectAsState()
    val tvSavedDevice by tvManager.savedTv.collectAsState()
    val giftManager = remember(context) { com.kuneplay.app.data.gifts.GiftManager.getInstance(context) }
    val unopenedGiftsCount by giftManager.unopenedGiftsCount.collectAsState()
    val streakRepository = remember(context) { com.kuneplay.app.data.streak.StreakRepository.getInstance(context) }
    val streakState by streakRepository.streakState.collectAsStateWithLifecycle()
    val profileStatsRepository = remember(context) { ProfileWatchStatsRepository.getInstance(context) }
    val profileStats by remember(activeProfile.id, profileStatsRepository) {
        profileStatsRepository.observeStats(activeProfile.id)
    }.collectAsStateWithLifecycle(initialValue = ProfileWatchStats(isReady = false))

    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current

    var showProfileSheet by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val allSearchEntries = remember { getAllSettingsSearchEntries() }
    val currentConfig = androidx.compose.ui.platform.LocalConfiguration.current
    val filteredSearchEntries = remember(searchQuery, activeProfile, currentConfig) {
        if (searchQuery.isBlank()) {
            emptyList()
        } else {
            val q = searchQuery.trim().lowercase()
            allSearchEntries.filter { entry ->
                entry.page.isVisibleFor(activeProfile) && (
                    entry.searchableText.contains(q) ||
                        context.getString(entry.page.titleRes).lowercase().contains(q) ||
                        context.getString(entry.page.subtitleRes).lowercase().contains(q) ||
                        context.getString(entry.category.titleRes).lowercase().contains(q)
                )
            }
        }
    }

    // One-shot GPU entrance tracking across scroll/subpage returns
    val revealedKeys = remember { mutableSetOf<Any>() }
    var hasAnimatedHeader by rememberSaveable { mutableStateOf(false) }
    var headerTriggered by remember { mutableStateOf(hasAnimatedHeader || reduceMotion) }

    LaunchedEffect(Unit) {
        if (!hasAnimatedHeader && !reduceMotion) {
            headerTriggered = true
            hasAnimatedHeader = true
        }
    }

    val headerAlpha by animateFloatAsState(
        targetValue = if (headerTriggered || hasAnimatedHeader || reduceMotion) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "headerAlpha"
    )
    val headerTranslationY by animateFloatAsState(
        targetValue = if (headerTriggered || hasAnimatedHeader || reduceMotion) 0f else 10f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "headerTranslationY"
    )

    val backgroundColor = if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background

    val navLayout = LocalNavigationLayout.current
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = if (navLayout.hasBottomNav) {
        Dimens.bottomClearanceFloating + Dimens.spacing24 + navBarBottomInset
    } else {
        Dimens.spacing24 + navBarBottomInset
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .then(
                if (!isAmoled) {
                    Modifier.drawBehind {
                        val maxDim = maxOf(size.width, size.height)
                        drawRect(
                            brush = Brush.radialGradient(
                                0.00f to EuthopiarColors.AmbientIndigo.copy(alpha = 0.14f),
                                0.45f to EuthopiarColors.AmbientIndigo.copy(alpha = 0.06f),
                                0.80f to Color.Transparent,
                                center = Offset(size.width * 0.90f, size.height * 0.15f),
                                radius = maxDim * 0.90f
                            )
                        )
                    }
                } else Modifier
            )
    ) {
        val centeredPadding = rememberCenteredContentPadding(
            maxContentWidth = Dimens.maxContentWidth,
            bottom = listBottomPadding
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = centeredPadding
        ) {
            // 1. Headline "Settings"
            item(key = "header_title") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = Dimens.spacing20)
                        .padding(top = Dimens.spacing24, bottom = Dimens.spacing16)
                        .graphicsLayer {
                            alpha = headerAlpha
                            translationY = headerTranslationY * density
                        }
                ) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 38.sp,
                            lineHeight = 40.sp,
                            letterSpacing = (-0.8).sp,
                            color = EuthopiarColors.TextWhite96
                        ),
                        modifier = Modifier.semantics { heading() }
                    )
                }
            }

            // 2. Search Field
            item(key = "header_search") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.spacing20)
                        .padding(bottom = Dimens.spacing20)
                        .graphicsLayer {
                            alpha = headerAlpha
                            translationY = headerTranslationY * density
                        }
                ) {
                    SettingsSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it }
                    )
                }
            }

            // Search Results Mode
            if (searchQuery.isNotBlank()) {
                if (filteredSearchEntries.isEmpty()) {
                    item(key = "search_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing48),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = stringResource(R.string.settings_search_empty_title),
                                style = AppTypography.titleSmall.copy(color = EuthopiarColors.TextWhite96),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing8))

                            Text(
                                text = stringResource(R.string.settings_search_empty_hint),
                                style = AppGlassTypography.caption,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    items(filteredSearchEntries, key = { "search_${it.id}" }) { entry ->
                        Box(modifier = Modifier.animateItem()) {
                            Column {
                                SettingsHairlineRow(
                                    title = entry.title,
                                    subtitle = stringResource(
                                        R.string.settings_search_result_subtitle,
                                        stringResource(entry.page.titleRes),
                                        entry.description
                                    ),
                                    icon = entry.icon,
                                    onClick = {
                                        searchQuery = ""
                                        onNavigateToPage(entry.page.route)
                                    }
                                )
                                SettingsRowHairline()
                            }
                        }
                    }
                }
            } else {
                // Normal Hub Categories Mode

                // Category: Akun & Profil
                item(key = "group_account_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.Account.titleRes))
                }

                // 3. Account Row
                item(key = "account_row") {
                    val entitlements = com.kuneplay.app.data.gifts.LocalEntitlements.current
                    val rawBannerKey = activeProfile.equippedPixelBannerKey()
                    val hasUnlockedBanner = !rawBannerKey.isNullOrBlank() &&
                        entitlements.hasCosmetic(com.kuneplay.app.core.gifts.CosmeticSlot.PIXEL_BANNER, rawBannerKey)
                    val activeBannerTitle = remember(rawBannerKey, hasUnlockedBanner) {
                        if (hasUnlockedBanner) {
                            com.kuneplay.app.data.gifts.PixelArtCatalog.resolveBanner(rawBannerKey!!).title
                        } else {
                            null
                        }
                    }
                    val hasCollectorAvatar = activeProfile.avatarId.startsWith("gift:") &&
                        entitlements.hasCosmetic(com.kuneplay.app.core.gifts.CosmeticSlot.AVATAR_PRESET, activeProfile.avatarId)
                    val profileCardBg = if (isAmoled) {
                        EuthopiarColors.GlassAmoledBase.copy(alpha = 0.92f)
                    } else {
                        EuthopiarColors.SurfaceLow.copy(alpha = 0.86f)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.spacing20)
                            .gpuStaggeredEntrance(
                                key = "account_row",
                                index = 0,
                                revealedKeys = revealedKeys
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(ShapeCard)
                                .background(profileCardBg)
                                .border(
                                    width = EuthopiarGlassTokens.HairlineWidth,
                                    color = if (hasUnlockedBanner) {
                                        GoldAccent.copy(alpha = 0.34f)
                                    } else {
                                        EuthopiarGlassTokens.HairlineBorder
                                    },
                                    shape = ShapeCard
                                )
                        ) {
                            if (hasUnlockedBanner) {
                                com.kuneplay.app.ui.gifts.PixelArtBannerBackdrop(
                                    bannerKey = rawBannerKey,
                                    animate = true,
                                    topScrimAlpha = 0.18f,
                                    bottomScrimAlpha = 0.62f,
                                    horizontalLeftScrimAlpha = 0.68f,
                                    showBottomAccentHairline = true,
                                    modifier = Modifier.matchParentSize()
                                )
                            }

                            val accountManageHint = stringResource(R.string.settings_account_manage_hint)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .settingsPressable(
                                        scaleDown = EuthopiarMotionTokens.PressScaleCard,
                                        role = Role.Button,
                                        onClickLabel = accountManageHint,
                                        onClick = { showProfileSheet = true }
                                    )
                                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing16)
                                    .tvFocusable(shape = ShapeCard),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarWithThinRing(
                                    avatarId = activeProfile.avatarId,
                                    avatarSize = 50.dp,
                                    ringGap = Dimens.spacing4,
                                    ringBorderWidth = if (hasCollectorAvatar || hasUnlockedBanner) 1.dp else Dimens.HairlineWidth,
                                    ringColor = if (hasCollectorAvatar || hasUnlockedBanner) {
                                        GoldAccent.copy(alpha = 0.65f)
                                    } else {
                                        Color.White.copy(alpha = 0.30f)
                                    }
                                )

                                Spacer(modifier = Modifier.width(Dimens.spacing16))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                                    ) {
                                        Text(
                                            text = activeProfile.name,
                                            style = AppTypography.titleMedium.copy(
                                                fontWeight = FontWeight.Medium,
                                                color = EuthopiarColors.TextWhite96
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )

                                        ProfileGlassChip(
                                            text = if (activeProfile.isKids) {
                                                stringResource(R.string.settings_profile_kids)
                                            } else {
                                                activeProfile.type.displayName
                                            },
                                            showLockIcon = activeProfile.isPinLocked
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(Dimens.spacing4))

                                    if (activeBannerTitle != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(GoldAccent)
                                            )
                                            Text(
                                                text = activeBannerTitle,
                                                style = AppGlassTypography.caption.copy(
                                                    color = EuthopiarColors.TextWhite82,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = stringResource(R.string.settings_account_manage_hint),
                                            style = AppGlassTypography.caption,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(Dimens.spacing12))

                                ProfileGlassPill(
                                    text = stringResource(R.string.settings_account_switch),
                                    onClick = { showProfileSheet = true },
                                    visualHeight = 32.dp,
                                    horizontalPadding = Dimens.spacing16,
                                    fontSize = 13
                                )
                            }
                        }
                    }
                }

                // 3a. Fase 10: Active-profile basic statistics card
                item(key = "profile_stats_card") {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = Dimens.spacing20)
                            .padding(top = Dimens.spacing12)
                            .gpuStaggeredEntrance(
                                key = "profile_stats_card",
                                index = 1,
                                revealedKeys = revealedKeys
                            )
                    ) {
                        ProfileWatchStatsCard(stats = profileStats)
                    }
                }

                // 3b. Fase 9: Watching Streak Card (current + longest streak, hidden for Guest)
                if (!streakState.isGuest && streakState.isReady) {
                    item(key = "profile_streak_card") {
                        Box(
                            modifier = Modifier
                                .padding(horizontal = Dimens.spacing20)
                                .padding(top = Dimens.spacing12)
                                .gpuStaggeredEntrance(
                                    key = "profile_streak_card",
                                    index = 2,
                                    revealedKeys = revealedKeys
                                )
                        ) {
                            com.kuneplay.app.ui.profile.ProfileStreakCard(state = streakState)
                        }
                    }
                }

                // 3c. Google Cloud Sync Card
                item(key = "google_cloud_sync_card") {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = Dimens.spacing20)
                            .padding(top = Dimens.spacing12, bottom = Dimens.spacing8)
                            .gpuStaggeredEntrance(
                                key = "google_cloud_sync_card",
                                index = 3,
                                revealedKeys = revealedKeys
                            )
                    ) {
                        GoogleCloudAccountCard()
                    }
                }

                // Category: Tampilan
                item(key = "group_appearance_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.Appearance.titleRes))
                }
                item(key = "row_appearance") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_appearance",
                            index = 4,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.Appearance.titleRes),
                            subtitle = stringResource(SettingsPage.Appearance.subtitleRes),
                            icon = SettingsPage.Appearance.icon,
                            onClick = { onNavigateToPage(SettingsPage.Appearance.route) }
                        )
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing24))
                }

                // Category: Pemutaran
                item(key = "group_playback_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.Playback.titleRes))
                }
                item(key = "row_playback") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_playback",
                            index = 5,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.Playback.titleRes),
                            subtitle = stringResource(SettingsPage.Playback.subtitleRes),
                            icon = SettingsPage.Playback.icon,
                            onClick = { onNavigateToPage(SettingsPage.Playback.route) }
                        )
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing24))
                }

                // Category: Unduhan
                item(key = "group_downloads_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.Downloads.titleRes))
                }
                item(key = "row_downloads") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_downloads",
                            index = 6,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.Downloads.titleRes),
                            subtitle = stringResource(SettingsPage.Downloads.subtitleRes),
                            icon = SettingsPage.Downloads.icon,
                            onClick = { onNavigateToPage(SettingsPage.Downloads.route) }
                        )
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing24))
                }

                // Category: Notifikasi (Fase 11 framework)
                item(key = "group_notifications_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.Notifications.titleRes))
                }
                item(key = "row_notifications") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_notifications",
                            index = 6,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.Notifications.titleRes),
                            subtitle = stringResource(SettingsPage.Notifications.subtitleRes),
                            icon = SettingsPage.Notifications.icon,
                            onClick = { onNavigateToPage(SettingsPage.Notifications.route) }
                        )
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing24))
                }

                // Category: Kai & Yura Assistant (Fase 12 framework)
                item(key = "group_assistant_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.Assistant.titleRes))
                }
                item(key = "row_assistant") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_assistant",
                            index = 6,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.Assistant.titleRes),
                            subtitle = stringResource(SettingsPage.Assistant.subtitleRes),
                            icon = SettingsPage.Assistant.icon,
                            onClick = { onNavigateToPage(SettingsPage.Assistant.route) }
                        )
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing24))
                }

                // Category: Privasi
                item(key = "group_privacy_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.Privacy.titleRes))
                }
                item(key = "row_privacy") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_privacy",
                            index = 6,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.Privacy.titleRes),
                            subtitle = stringResource(SettingsPage.Privacy.subtitleRes),
                            icon = SettingsPage.Privacy.icon,
                            onClick = { onNavigateToPage(SettingsPage.Privacy.route) }
                        )
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing24))
                }

                // Category: Bahasa
                item(key = "group_language_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.Language.titleRes))
                }
                item(key = "row_language") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_language",
                            index = 6,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.Language.titleRes),
                            subtitle = stringResource(SettingsPage.Language.subtitleRes),
                            icon = SettingsPage.Language.icon,
                            onClick = { onNavigateToPage(SettingsPage.Language.route) }
                        )
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing24))
                }

                // Category: Ekosistem & Plugin (Hidden for Kids)
                if (SettingsPage.Plugins.isVisibleFor(activeProfile)) {
                    item(key = "group_ecosystem_header") {
                        SettingsSectionHeader(title = stringResource(SettingsCategory.Ecosystem.titleRes))
                    }

                    item(key = "row_integrations") {
                        Box(
                            modifier = Modifier.gpuStaggeredEntrance(
                                key = "row_integrations",
                                index = 7,
                                revealedKeys = revealedKeys
                            )
                        ) {
                            SettingsHairlineRow(
                                title = stringResource(SettingsPage.Integrations.titleRes),
                                subtitle = stringResource(SettingsPage.Integrations.subtitleRes),
                                icon = SettingsPage.Integrations.icon,
                                onClick = { onNavigateToPage(SettingsPage.Integrations.route) }
                            )
                        }
                        SettingsRowHairline()
                    }

                    item(key = "row_plugins") {
                        val rowDensity = LocalDensity.current
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .gpuStaggeredEntrance(
                                    key = "row_plugins",
                                    index = 7,
                                    revealedKeys = revealedKeys
                                )
                                .clip(ShapeCard)
                                .onGloballyPositioned { coordinates ->
                                    val bounds = coordinates.boundsInRoot()
                                    val radiusPx = with(rowDensity) { 16.dp.toPx() }
                                    com.kuneplay.app.ui.walkthrough.WalkthroughCoordinator.instance.reportTarget(
                                        step = com.kuneplay.app.ui.walkthrough.WalkthroughStep.STEP_2_PLUGINS_TILE,
                                        bounds = bounds,
                                        cornerRadiusPx = radiusPx,
                                        isInteractive = false
                                    )
                                }
                        ) {
                            SettingsHairlineRow(
                                title = stringResource(SettingsPage.Plugins.titleRes),
                                subtitle = stringResource(SettingsPage.Plugins.subtitleRes),
                                icon = SettingsPage.Plugins.icon,
                                contentPadding = PaddingValues(horizontal = Dimens.spacing20, vertical = Dimens.spacing16),
                                onClick = {
                                    com.kuneplay.app.ui.walkthrough.WalkthroughCoordinator.instance.onTargetTapped(
                                        com.kuneplay.app.ui.walkthrough.WalkthroughStep.STEP_2_PLUGINS_TILE
                                    )
                                    onNavigateToPage(SettingsPage.Plugins.route)
                                }
                            )
                        }
                        SettingsRowHairline()
                    }

                    if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                        item(key = "row_gifts") {
                            Box(
                                modifier = Modifier.gpuStaggeredEntrance(
                                    key = "row_gifts",
                                    index = 7,
                                    revealedKeys = revealedKeys
                                )
                            ) {
                                SettingsHairlineRow(
                                    title = stringResource(SettingsPage.Gifts.titleRes),
                                    subtitle = if (unopenedGiftsCount == 1) {
                                        stringResource(R.string.settings_gifts_waiting_one)
                                    } else if (unopenedGiftsCount > 1) {
                                        stringResource(R.string.settings_gifts_waiting_many, unopenedGiftsCount)
                                    } else {
                                        stringResource(SettingsPage.Gifts.subtitleRes)
                                    },
                                    icon = SettingsPage.Gifts.icon,
                                    onClick = { onNavigateToPage(SettingsPage.Gifts.route) }
                                )
                            }
                            SettingsRowHairline()
                        }

                        item(key = "row_supporters") {
                            Box(
                                modifier = Modifier.gpuStaggeredEntrance(
                                    key = "row_supporters",
                                    index = 7,
                                    revealedKeys = revealedKeys
                                )
                            ) {
                                SettingsHairlineRow(
                                    title = stringResource(SettingsPage.Supporters.titleRes),
                                    subtitle = stringResource(SettingsPage.Supporters.subtitleRes),
                                    icon = SettingsPage.Supporters.icon,
                                    onClick = { onNavigateToPage(SettingsPage.Supporters.route) }
                                )
                            }
                            SettingsRowHairline()
                        }
                    }

                    item(key = "row_tv_companion") {
                        Box(
                            modifier = Modifier.gpuStaggeredEntrance(
                                key = "row_tv_companion",
                                index = 7,
                                revealedKeys = revealedKeys
                            )
                        ) {
                            val tvSubtitle = when {
                                tvConnectionState == com.kuneplay.app.data.tv.TvConnectionState.CONNECTED && tvConnectedDevice != null ->
                                    stringResource(R.string.settings_tv_connected, tvConnectedDevice?.name ?: "")
                                tvConnectionState == com.kuneplay.app.data.tv.TvConnectionState.RECONNECTING && tvSavedDevice != null ->
                                    stringResource(R.string.settings_tv_reconnecting, tvSavedDevice?.name ?: "")
                                tvSavedDevice != null ->
                                    stringResource(R.string.settings_tv_paired, tvSavedDevice?.name ?: "")
                                else -> stringResource(SettingsPage.TvCompanion.subtitleRes)
                            }
                            SettingsHairlineRow(
                                title = stringResource(SettingsPage.TvCompanion.titleRes),
                                subtitle = tvSubtitle,
                                icon = SettingsPage.TvCompanion.icon,
                                onClick = { onNavigateToPage(SettingsPage.TvCompanion.route) }
                            )
                        }
                        Spacer(modifier = Modifier.height(Dimens.spacing24))
                    }
                }

                // Category: Penyimpanan & Cache
                item(key = "group_storage_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.Storage.titleRes))
                }
                item(key = "row_storage") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_storage",
                            index = 8,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.Storage.titleRes),
                            subtitle = stringResource(SettingsPage.Storage.subtitleRes),
                            icon = SettingsPage.Storage.icon,
                            onClick = { onNavigateToPage(SettingsPage.Storage.route) }
                        )
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing24))
                }

                // Category: Tentang
                item(key = "group_about_header") {
                    SettingsSectionHeader(title = stringResource(SettingsCategory.About.titleRes))
                }

                if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                    item(key = "row_help_feedback") {
                        Box(
                            modifier = Modifier.gpuStaggeredEntrance(
                                key = "row_help_feedback",
                                index = 9,
                                revealedKeys = revealedKeys
                            )
                        ) {
                            SettingsHairlineRow(
                                title = stringResource(SettingsPage.HelpFeedback.titleRes),
                                subtitle = stringResource(SettingsPage.HelpFeedback.subtitleRes),
                                icon = SettingsPage.HelpFeedback.icon,
                                onClick = { onNavigateToPage(SettingsPage.HelpFeedback.route) }
                            )
                        }
                        SettingsRowHairline()
                    }
                }

                item(key = "row_updates") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_updates",
                            index = 9,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.Updates.titleRes),
                            subtitle = stringResource(SettingsPage.Updates.subtitleRes),
                            icon = SettingsPage.Updates.icon,
                            onClick = { onNavigateToPage(SettingsPage.Updates.route) }
                        )
                    }
                    SettingsRowHairline()
                }

                item(key = "row_about") {
                    Box(
                        modifier = Modifier.gpuStaggeredEntrance(
                            key = "row_about",
                            index = 9,
                            revealedKeys = revealedKeys
                        )
                    ) {
                        SettingsHairlineRow(
                            title = stringResource(SettingsPage.About.titleRes),
                            subtitle = stringResource(SettingsPage.About.subtitleRes),
                            icon = SettingsPage.About.icon,
                            onClick = { onNavigateToPage(SettingsPage.About.route) }
                        )
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing24))
                }

                // App version caption
                item(key = "app_version_caption") {
                    val versionName = remember(context) {
                        try {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
                        } catch (_: Exception) {
                            null
                        }
                    }
                    val appVersionCaption = if (versionName != null) {
                        stringResource(R.string.settings_version_caption, versionName)
                    } else {
                        stringResource(R.string.settings_version_caption_fallback)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Dimens.spacing12),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = appVersionCaption,
                            style = AppTypography.labelSmall.tabularNumbers().copy(
                                color = EuthopiarColors.TextWhite42
                            )
                        )
                    }
                }
            }
        }
    }

    if (showProfileSheet) {
        ProfileManagementSheet(
            onDismiss = { showProfileSheet = false }
        )
    }
}

/**
 * Clean sentence-case section label followed by a 0.5dp hairline divider.
 */
@Composable
private fun SettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing20)
    ) {
        Text(
            text = title,
            style = AppGlassTypography.sectionLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(Dimens.spacing8))

        HorizontalDivider(
            thickness = Dimens.HairlineWidth,
            color = EuthopiarColors.HairlineDivider
        )
    }
}

/**
 * Hairline separator between setting rows.
 */
@Composable
private fun SettingsRowHairline() {
    Box(modifier = Modifier.padding(horizontal = Dimens.spacing20)) {
        HorizontalDivider(
            thickness = Dimens.HairlineWidth,
            color = EuthopiarColors.HairlineDivider
        )
    }
}

