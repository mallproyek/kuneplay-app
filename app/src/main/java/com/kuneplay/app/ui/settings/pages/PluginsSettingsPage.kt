package com.kuneplay.app.ui.settings.pages

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForwardIos
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import android.content.Intent
import android.net.Uri
import com.kuneplay.app.core.addons.ManagedAddon
import com.kuneplay.app.core.addons.addonTransportBaseUrl
import com.kuneplay.app.core.model.PluginManifest
import com.kuneplay.app.ui.settings.PluginManagerViewModel
import com.kuneplay.app.ui.settings.plugins.*
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.rememberCenteredContentPadding
import com.kuneplay.app.ui.theme.tabularNumbers
import kotlinx.coroutines.launch
import java.net.URLEncoder

enum class PluginsTab(val label: String) {
    REPOSITORIES("Repositories"),
    ADDONS("Addons"),
    SCRAPERS("Scrapers")
}

/**
 * Screen 1: The Hub ("Plugins & Addons").
 * High-performance virtualized architecture with:
 * - Fixed Top Bar (Back & spinning Refresh button + compact title fade)
 * - Collapsible Headline & 3-Column Metric Summary Row with 2dp segmented bar
 * - HorizontalPager supporting fluid left/right swiping between tabs
 * - Dynamic sliding & resizing white underline tracking pager touch drag
 * - Fully virtualized LazyColumns per tab for 120 FPS buttery smooth scrolling
 * - 100% white-on-dark monochrome status language (NO red, green, orange, yellow, gold)
 */
@Composable
fun PluginsSettingsPage(
    onBack: () -> Unit,
    onNavigateToRepo: ((String) -> Unit)? = null,
    viewModel: PluginManagerViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val installedPlugins by viewModel.installedPlugins.collectAsState()
    val providerRepos by viewModel.providerRepos.collectAsState()
    val repositoryUrls by viewModel.repositoryUrls.collectAsState()
    val addonsUiState by viewModel.addonsUiState.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val testingIds by viewModel.testingPluginIds.collectAsState()
    val healthMap by viewModel.pluginHealthMap.collectAsState()
    val p2pStreamsEnabled by viewModel.p2pStreamsEnabled.collectAsState()
    val hasActiveDebrid by viewModel.hasActiveDebrid.collectAsState()

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { PluginsTab.entries.size })

    var repoUrlInput by rememberSaveable { mutableStateOf("") }
    var addonUrlInput by rememberSaveable { mutableStateOf("") }
    var scraperSearchQuery by rememberSaveable { mutableStateOf("") }

    var statusDialogState by remember { mutableStateOf<StatusDialogState?>(null) }
    var alreadyInstalledAlert by remember { mutableStateOf<Pair<String, String>?>(null) }
    var repoToDelete by remember { mutableStateOf<String?>(null) }
    var pluginToDelete by remember { mutableStateOf<PluginManifest?>(null) }
    var addonToDelete by remember { mutableStateOf<ManagedAddon?>(null) }
    var isSyncingOfficial by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }

    // Segmented progress numbers
    val totalAvailableScrapers = remember(providerRepos, installedPlugins) {
        val repoScraperIds = providerRepos.flatMap { it.plugins }.map { it.id }.toSet()
        val installedIds = installedPlugins.map { it.id }.toSet()
        (repoScraperIds + installedIds).size
    }
    val downloadedCount = installedPlugins.count { it.isEnabled }
    val disabledCount = installedPlugins.count { !it.isEnabled }
    val notDownloadedCount = (totalAvailableScrapers - installedPlugins.size).coerceAtLeast(0)

    val pageBg = if (isAmoled) PluginsGlassTokens.AmoledBackground else PluginsGlassTokens.BaseDarkBackground
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Collapsible header math
    val maxCollapseHeight = 175.dp
    val maxCollapsePx = with(density) { maxCollapseHeight.toPx() }
    var collapseOffsetPx by remember { mutableFloatStateOf(0f) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < 0f) { // Scrolling up -> collapse header
                    val prev = collapseOffsetPx
                    collapseOffsetPx = (collapseOffsetPx + delta).coerceIn(-maxCollapsePx, 0f)
                    val consumed = collapseOffsetPx - prev
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta > 0f) { // Scrolling down -> expand header
                    val prev = collapseOffsetPx
                    collapseOffsetPx = (collapseOffsetPx + delta).coerceIn(-maxCollapsePx, 0f)
                    val consumed = collapseOffsetPx - prev
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }
        }
    }

    val collapseFraction = (-collapseOffsetPx / maxCollapsePx).coerceIn(0f, 1f)

    // Live filtering for scrapers tab (matching name, description, types, and language)
    val filteredScrapers = remember(installedPlugins, scraperSearchQuery) {
        val base = installedPlugins.distinctBy { it.id }
        if (scraperSearchQuery.isBlank()) {
            base
        } else {
            val q = scraperSearchQuery.trim().lowercase()
            base.filter { p ->
                p.name.lowercase().contains(q) ||
                p.description.lowercase().contains(q) ||
                p.supportedTypes.any { it.lowercase().contains(q) } ||
                p.id.lowercase().contains(q)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageBg)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
        ) {
            // 1. Fixed Top Bar (Back & Refresh Buttons + Animated Compact Title)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .adaptiveHorizontalSafePadding(baseStart = 20.dp, baseEnd = 20.dp, includeRailClearance = false),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = Dimens.maxWideContentWidth)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PluginsGlassCircleButton(
                        icon = Icons.AutoMirrored.Outlined.ArrowBack,
                        onClick = onBack,
                        contentDescription = "Back",
                        size = 40.dp
                    )

                    Text(
                        text = "Plugins & addons",
                        style = TextStyle(
                            fontFamily = com.kuneplay.app.ui.theme.AppHeadingFontFamily,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        modifier = Modifier.alpha(collapseFraction)
                    )

                    PluginsGlassCircleButton(
                        icon = Icons.Outlined.Sync,
                        onClick = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                            statusDialogState = StatusDialogState.Installing
                            viewModel.updateAllReposAndAddons { success, msg ->
                                statusDialogState = if (success) {
                                    StatusDialogState.Success(msg)
                                } else {
                                    StatusDialogState.Error(msg)
                                }
                            }
                        },
                        contentDescription = "Update all repositories and addons",
                        isLoading = isRefreshing,
                        size = 40.dp
                    )
                }
            }

            // 2. Collapsible Header Area (GPU-driven collapse without re-measuring inner text)
            PluginsCollapsibleSummaryHeader(
                collapseFraction = collapseFraction,
                downloadedCount = downloadedCount,
                disabledCount = disabledCount,
                notDownloadedCount = notDownloadedCount,
                repoCount = repositoryUrls.size,
                addonCount = addonsUiState.addons.size,
            )

            // 3. Tab Row: Repositories / Addons / Scrapers with GPU sliding white underline
            HubTabRow(
                pagerState = pagerState,
                onSelectTab = { tab ->
                    scope.launch {
                        if (reduceMotion) pagerState.scrollToPage(tab.ordinal)
                        else pagerState.animateScrollToPage(tab.ordinal)
                    }
                },
                reduceMotion = reduceMotion
            )

            // 4. Horizontal Pager (Virtualized per-page LazyColumns)
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) { page ->
                when (page) {
                    0 -> PluginsRepositoriesTab(
                        navBarBottomInset = navBarBottomInset,
                        repoUrlInput = repoUrlInput,
                        onRepoUrlInputChange = { repoUrlInput = it },
                        repositoryUrls = repositoryUrls,
                        providerRepos = providerRepos,
                        statusDialogState = statusDialogState,
                        onStatusDialogChange = { statusDialogState = it },
                        onAlreadyInstalledAlert = { title, msg -> alreadyInstalledAlert = title to msg },
                        isSyncingOfficial = isSyncingOfficial,
                        onSyncingOfficialChange = { isSyncingOfficial = it },
                        isRefreshing = isRefreshing,
                        p2pStreamsEnabled = p2pStreamsEnabled,
                        hasActiveDebrid = hasActiveDebrid,
                        viewModel = viewModel,
                        onNavigateToRepo = onNavigateToRepo,
                        onRequestDeleteRepo = { repoToDelete = it },
                    )
                    1 -> PluginsAddonsTab(
                        navBarBottomInset = navBarBottomInset,
                        addonUrlInput = addonUrlInput,
                        onAddonUrlInputChange = { addonUrlInput = it },
                        addons = addonsUiState.addons,
                        statusDialogState = statusDialogState,
                        onStatusDialogChange = { statusDialogState = it },
                        onAlreadyInstalledAlert = { title, msg -> alreadyInstalledAlert = title to msg },
                        isRefreshing = isRefreshing,
                        p2pStreamsEnabled = p2pStreamsEnabled,
                        hasActiveDebrid = hasActiveDebrid,
                        viewModel = viewModel,
                        onShowToast = { toastMessage = it },
                        onRequestDeleteAddon = { addonToDelete = it },
                    )
                    2 -> PluginsScrapersTab(
                        navBarBottomInset = navBarBottomInset,
                        scraperSearchQuery = scraperSearchQuery,
                        onScraperSearchQueryChange = { scraperSearchQuery = it },
                        installedPlugins = installedPlugins,
                        filteredScrapers = filteredScrapers,
                        testingIds = testingIds,
                        healthMap = healthMap,
                        viewModel = viewModel,
                        onRequestDeletePlugin = { pluginToDelete = it },
                    )
                }
            }
        }

        // Glass Toast for in-page notifications
        PluginsGlassToast(
            message = toastMessage,
            onDismiss = { toastMessage = null },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        )
    }

    // Modal: Install Status In-Place Dialog
    statusDialogState?.let { state ->
        PluginsInstallStatusDialog(
            state = state,
            onDismiss = { statusDialogState = null }
        )
    }

    // Modal: Already Installed Alert Dialog
    alreadyInstalledAlert?.let { (title, msg) ->
        com.kuneplay.app.ui.components.EuthopiarGlassDialog(
            title = title,
            message = msg,
            confirmText = "Got it",
            dismissText = null,
            icon = Icons.Outlined.CheckCircle,
            onConfirm = { alreadyInstalledAlert = null },
            onDismiss = { alreadyInstalledAlert = null }
        )
    }

    PluginsConfirmationModals(
        repoToDelete = repoToDelete,
        pluginToDelete = pluginToDelete,
        addonToDelete = addonToDelete,
        viewModel = viewModel,
        onClearRepo = { repoToDelete = null },
        onClearPlugin = { pluginToDelete = null },
        onClearAddon = { addonToDelete = null },
    )
}

@Composable
private fun PluginsCollapsibleSummaryHeader(
    collapseFraction: Float,
    downloadedCount: Int,
    disabledCount: Int,
    notDownloadedCount: Int,
    repoCount: Int,
    addonCount: Int,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val visibleHeight = (placeable.height * (1f - collapseFraction)).toInt().coerceAtLeast(0)
                layout(placeable.width, visibleHeight) {
                    if (visibleHeight > 0) {
                        placeable.placeRelativeWithLayer(0, 0) {
                            alpha = 1f - collapseFraction
                            translationY = -(placeable.height * collapseFraction * 0.35f)
                        }
                    }
                }
            }
            .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing20, baseEnd = Dimens.spacing20, includeRailClearance = false),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = Dimens.maxWideContentWidth)
                .fillMaxWidth()
                .padding(bottom = Dimens.spacing12),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(
                    text = "Plugins",
                    style = AppTypography.displaySmall.copy(
                        color = EuthopiarColors.TextWhite96,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 36.sp,
                        letterSpacing = (-0.5).sp
                    )
                )
                Text(
                    text = "& addons",
                    style = AppTypography.displaySmall.copy(
                        color = EuthopiarColors.TextWhite96,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 36.sp,
                        letterSpacing = (-0.5).sp
                    )
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)
                    ) {
                        Text(
                            text = "${downloadedCount + disabledCount}",
                            style = AppTypography.headlineMedium.copy(
                                color = EuthopiarColors.TextWhite96,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Medium
                            ).tabularNumbers()
                        )
                        Text(
                            text = "Active scrapers",
                            style = AppTypography.labelSmall.copy(
                                color = EuthopiarColors.TextWhite45
                            )
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)
                    ) {
                        Text(
                            text = "$repoCount",
                            style = AppTypography.headlineMedium.copy(
                                color = EuthopiarColors.TextWhite96,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Medium
                            ).tabularNumbers()
                        )
                        Text(
                            text = "Linked repos",
                            style = AppTypography.labelSmall.copy(
                                color = EuthopiarColors.TextWhite45
                            )
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)
                    ) {
                        Text(
                            text = "$addonCount",
                            style = AppTypography.headlineMedium.copy(
                                color = EuthopiarColors.TextWhite96,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Medium
                            ).tabularNumbers()
                        )
                        Text(
                            text = "Cloud addons",
                            style = AppTypography.labelSmall.copy(
                                color = EuthopiarColors.TextWhite45
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Dimens.spacing2)
                        .clip(RoundedCornerShape(1.dp))
                        .background(EuthopiarColors.HairlineDivider)
                ) {
                    val total = (downloadedCount + disabledCount + notDownloadedCount).coerceAtLeast(1).toFloat()
                    if (downloadedCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(downloadedCount / total)
                                .fillMaxHeight()
                                .background(Color.White.copy(alpha = 0.88f))
                        )
                    }
                    if (disabledCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(disabledCount / total)
                                .fillMaxHeight()
                                .background(Color.White.copy(alpha = 0.30f))
                        )
                    }
                    if (notDownloadedCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(notDownloadedCount / total)
                                .fillMaxHeight()
                                .background(Color.White.copy(alpha = 0.14f))
                        )
                    }
                }

                Text(
                    text = "$downloadedCount active, $disabledCount disabled, $notDownloadedCount available",
                    style = AppTypography.labelMedium.copy(
                        color = EuthopiarColors.TextWhite72
                    ).tabularNumbers()
                )
            }
        }
    }
}

@Composable
private fun PluginsConfirmationModals(
    repoToDelete: String?,
    pluginToDelete: PluginManifest?,
    addonToDelete: ManagedAddon?,
    viewModel: PluginManagerViewModel,
    onClearRepo: () -> Unit,
    onClearPlugin: () -> Unit,
    onClearAddon: () -> Unit,
) {
    // Modal: Delete Repository Confirmation
    repoToDelete?.let { url ->
        PluginsSharedGlassDialog(
            title = "Delete repository?",
            message = "This will remove repository \"$url\" and its registered scrapers.",
            confirmText = "Delete",
            dismissText = "Cancel",
            onConfirm = {
                viewModel.removeRepository(url)
                onClearRepo()
            },
            onDismiss = onClearRepo,
            itemPreview = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pluginsRowGlass(shape = RoundedCornerShape(PluginsGlassTokens.RadiusIcon))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = url,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        )
    }

    // Modal: Uninstall Scraper Confirmation
    pluginToDelete?.let { manifest ->
        PluginsSharedGlassDialog(
            title = "Uninstall ${manifest.name}?",
            message = "This will remove the provider from active resolution.",
            confirmText = "Uninstall",
            dismissText = "Cancel",
            onConfirm = {
                viewModel.uninstallPlugin(manifest) { _ -> }
                onClearPlugin()
            },
            onDismiss = onClearPlugin,
            itemPreview = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pluginsRowGlass(shape = RoundedCornerShape(PluginsGlassTokens.RadiusIcon))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = manifest.name,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "v${manifest.versionName.ifBlank { manifest.version.toString() }}",
                            color = PluginsGlassTokens.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }
        )
    }

    // Modal: Uninstall Addon Confirmation
    addonToDelete?.let { addon ->
        PluginsSharedGlassDialog(
            title = "Uninstall ${addon.displayTitle}?",
            message = "This will remove the Stremio addon manifest.",
            confirmText = "Uninstall",
            dismissText = "Cancel",
            onConfirm = {
                viewModel.removeAddon(addon.manifestUrl)
                onClearAddon()
            },
            onDismiss = onClearAddon,
            itemPreview = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pluginsRowGlass(shape = RoundedCornerShape(PluginsGlassTokens.RadiusIcon))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Widgets,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = addon.displayTitle,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "v${addon.manifest?.version ?: "1.0"}",
                            color = PluginsGlassTokens.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun PluginsRepositoriesTab(
    navBarBottomInset: androidx.compose.ui.unit.Dp,
    repoUrlInput: String,
    onRepoUrlInputChange: (String) -> Unit,
    repositoryUrls: Set<String>,
    providerRepos: List<PluginManagerViewModel.ProviderRepoInfo>,
    statusDialogState: StatusDialogState?,
    onStatusDialogChange: (StatusDialogState?) -> Unit,
    onAlreadyInstalledAlert: (String, String) -> Unit,
    isSyncingOfficial: Boolean,
    onSyncingOfficialChange: (Boolean) -> Unit,
    isRefreshing: Boolean,
    p2pStreamsEnabled: Boolean,
    hasActiveDebrid: Boolean,
    viewModel: PluginManagerViewModel,
    onNavigateToRepo: ((String) -> Unit)?,
    onRequestDeleteRepo: (String) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboardManager = LocalClipboardManager.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = rememberCenteredContentPadding(
            maxContentWidth = Dimens.maxWideContentWidth,
            baseStart = 20.dp,
            baseEnd = 20.dp,
            top = 16.dp,
            bottom = 24.dp + navBarBottomInset,
            includeRailClearance = false
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            val repoCardDensity = LocalDensity.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInRoot()
                        val radiusPx = with(repoCardDensity) { 20.dp.toPx() }
                        com.kuneplay.app.ui.walkthrough.WalkthroughCoordinator.instance.reportTarget(
                            step = com.kuneplay.app.ui.walkthrough.WalkthroughStep.STEP_3_INSTALL_REPO,
                            bounds = bounds,
                            cornerRadiusPx = radiusPx,
                            isInteractive = true
                        )
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "ADD REPOSITORY",
                    style = TextStyle(
                        fontFamily = com.kuneplay.app.ui.theme.AppSmallFontFamily,
                        color = PluginsGlassTokens.TextTertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.1.sp
                    )
                )
                Text(
                    text = "Mendukung plugin Kuneplay dan repositori JS yang kompatibel dengan Nuvio.",
                    style = TextStyle(
                        fontFamily = com.kuneplay.app.ui.theme.AppFontFamily,
                        color = PluginsGlassTokens.TextSecondary,
                        fontSize = 12.sp
                    )
                )

                PluginsGlassInputField(
                    value = repoUrlInput,
                    onValueChange = onRepoUrlInputChange,
                    placeholder = "https://example.com/repo.json",
                    onPaste = {
                        val text = clipboardManager.getText()?.text
                        if (!text.isNullOrBlank()) {
                            onRepoUrlInputChange(text.trim())
                        }
                    },
                    onClear = { onRepoUrlInputChange("") },
                    modifier = Modifier.fillMaxWidth()
                )

                val installButtonState = when {
                    statusDialogState is StatusDialogState.Installing -> InstallButtonState.BUSY
                    repoUrlInput.isNotBlank() -> InstallButtonState.READY
                    else -> InstallButtonState.EMPTY
                }

                PluginsInstallButton(
                    state = installButtonState,
                    label = "Install repository",
                    onClick = {
                        val url = repoUrlInput.trim()
                        if (url.isNotBlank()) {
                            if (repositoryUrls.contains(url)) {
                                onAlreadyInstalledAlert(
                                    "Repository Already Installed",
                                    "The repository \"$url\" is already installed on your device."
                                )
                            } else {
                                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                onStatusDialogChange(StatusDialogState.Installing)
                                viewModel.addRepository(url) { success, msg ->
                                    onStatusDialogChange(
                                        if (success) {
                                            onRepoUrlInputChange("")
                                            com.kuneplay.app.ui.walkthrough.WalkthroughCoordinator.instance.complete(context)
                                            StatusDialogState.Success(msg ?: url)
                                        } else {
                                            StatusDialogState.Error(
                                                message = msg ?: "Failed to add repository",
                                                onRetry = {
                                                    onStatusDialogChange(StatusDialogState.Installing)
                                                    viewModel.addRepository(url) { s, m ->
                                                        onStatusDialogChange(
                                                            if (s) {
                                                                onRepoUrlInputChange("")
                                                                StatusDialogState.Success(m ?: url)
                                                            } else {
                                                                StatusDialogState.Error(m ?: "Failed to add repository")
                                                            }
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(PluginsGlassTokens.RadiusPill))
                        .background(PluginsGlassTokens.GlassFill)
                        .border(
                            PluginsGlassTokens.HairlineWidth,
                            PluginsGlassTokens.HairlineBorder,
                            RoundedCornerShape(PluginsGlassTokens.RadiusPill)
                        )
                        .pluginsPressable(enabled = !isSyncingOfficial, scaleDown = 0.98f) {
                            try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                            onSyncingOfficialChange(true)
                            onStatusDialogChange(StatusDialogState.Installing)
                            viewModel.syncCommunityRepository { success, msg ->
                                onSyncingOfficialChange(false)
                                onStatusDialogChange(
                                    if (success) {
                                        com.kuneplay.app.ui.walkthrough.WalkthroughCoordinator.instance.complete(context)
                                        StatusDialogState.Success(msg ?: "Repositori berhasil disinkronkan")
                                    } else {
                                        StatusDialogState.Error(msg ?: "Gagal menyinkronkan repositori")
                                    }
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isSyncingOfficial) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Text(
                                text = "Menyinkronkan...",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Sinkronkan repositori plugin",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        item {
            P2pStreamPreferenceCard(
                p2pEnabled = p2pStreamsEnabled,
                hasActiveDebrid = hasActiveDebrid,
                onToggle = { enabled ->
                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                    viewModel.setP2pStreamsEnabled(enabled)
                }
            )
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Installed (${repositoryUrls.size})",
                    style = AppGlassTypography.sectionLabel.copy(
                        color = EuthopiarColors.TextWhite45
                    ).tabularNumbers()
                )

                if (repositoryUrls.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .pluginsPressable(enabled = !isRefreshing, scaleDown = 0.98f) {
                                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                onStatusDialogChange(StatusDialogState.Installing)
                                viewModel.updateAllReposAndAddons { success, msg ->
                                    onStatusDialogChange(if (success) StatusDialogState.Success(msg) else StatusDialogState.Error(msg))
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(Dimens.spacing32)
                                .clip(ShapeFull)
                                .background(EuthopiarColors.SurfaceLow)
                                .border(
                                    Dimens.HairlineWidth,
                                    EuthopiarColors.HairlineBorder,
                                    ShapeFull
                                )
                                .padding(horizontal = Dimens.spacing12),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Sync,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Update all",
                                    style = AppTypography.labelSmall.copy(
                                        color = EuthopiarColors.TextWhite96,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (repositoryUrls.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .pluginsRowGlass(shape = RoundedCornerShape(PluginsGlassTokens.RadiusProviderIcon)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = "No repositories yet",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Add a repository URL above to discover scrapers.",
                            color = PluginsGlassTokens.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }
        } else {
            val repoList = repositoryUrls.toList()
            items(repoList.distinct(), key = { it }) { url ->
                val repoInfo = providerRepos.find { it.url == url }
                val repoName = repoInfo?.name ?: url.substringAfterLast("/").substringBefore(".json").ifBlank { url }
                val host = remember(url) {
                    url.removePrefix("https://").removePrefix("http://").substringBefore("/")
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pluginsPressable(scaleDown = 0.98f) {
                            val encoded = URLEncoder.encode(url, "UTF-8")
                            onNavigateToRepo?.invoke("settings/plugins/repo/$encoded")
                        }
                        .padding(vertical = Dimens.spacing8),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = EuthopiarColors.TextWhite82,
                        modifier = Modifier.size(Dimens.iconM)
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)
                    ) {
                        Text(
                            text = repoName,
                            style = AppTypography.bodyLarge.copy(
                                color = EuthopiarColors.TextWhite96,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${repoInfo?.plugins?.size ?: 0} scrapers — $host",
                            style = AppTypography.bodySmall.copy(
                                color = EuthopiarColors.TextWhite54
                            ).tabularNumbers(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .clip(CircleShape)
                            .pluginsPressable(scaleDown = 0.98f) {
                                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                onStatusDialogChange(StatusDialogState.Installing)
                                viewModel.updateRepositoryAndPlugins(url) { success, msg ->
                                    onStatusDialogChange(if (success) StatusDialogState.Success(msg) else StatusDialogState.Error(msg))
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = "Update repository plugins",
                            tint = EuthopiarColors.TextWhite72,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .clip(CircleShape)
                            .pluginsPressable(scaleDown = 0.98f) {
                                onRequestDeleteRepo(url)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete",
                            tint = EuthopiarColors.TextWhite45,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                    }

                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowForwardIos,
                        contentDescription = "Open",
                        tint = Color.White.copy(alpha = 0.35f),
                        modifier = Modifier.size(13.dp)
                    )
                }

                if (url != repoList.lastOrNull()) {
                    PluginsHairlineDivider()
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(36.dp))
        }
    }
}

@Composable
private fun PluginsAddonsTab(
    navBarBottomInset: androidx.compose.ui.unit.Dp,
    addonUrlInput: String,
    onAddonUrlInputChange: (String) -> Unit,
    addons: List<ManagedAddon>,
    statusDialogState: StatusDialogState?,
    onStatusDialogChange: (StatusDialogState?) -> Unit,
    onAlreadyInstalledAlert: (String, String) -> Unit,
    isRefreshing: Boolean,
    p2pStreamsEnabled: Boolean,
    hasActiveDebrid: Boolean,
    viewModel: PluginManagerViewModel,
    onShowToast: (String) -> Unit,
    onRequestDeleteAddon: (ManagedAddon) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboardManager = LocalClipboardManager.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = rememberCenteredContentPadding(
            maxContentWidth = Dimens.maxWideContentWidth,
            baseStart = 20.dp,
            baseEnd = 20.dp,
            top = 16.dp,
            bottom = 24.dp + navBarBottomInset,
            includeRailClearance = false
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "ADD STREMIO ADDON",
                    style = TextStyle(
                        fontFamily = com.kuneplay.app.ui.theme.AppSmallFontFamily,
                        color = PluginsGlassTokens.TextTertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.1.sp
                    )
                )
                Text(
                    text = "Install any Stremio HTTP addon (manifest.json or stremio://) for additional Movies, Series, Anime, Debrid, and Torrent catalogs & streams.",
                    style = TextStyle(
                        fontFamily = com.kuneplay.app.ui.theme.AppFontFamily,
                        color = PluginsGlassTokens.TextSecondary,
                        fontSize = 12.sp
                    )
                )

                PluginsGlassInputField(
                    value = addonUrlInput,
                    onValueChange = onAddonUrlInputChange,
                    placeholder = "https://addon.example.com/manifest.json",
                    onPaste = {
                        val text = clipboardManager.getText()?.text
                        if (!text.isNullOrBlank()) {
                            onAddonUrlInputChange(text.trim())
                        }
                    },
                    onClear = { onAddonUrlInputChange("") },
                    modifier = Modifier.fillMaxWidth()
                )

                val installButtonState = when {
                    statusDialogState is StatusDialogState.Installing -> InstallButtonState.BUSY
                    addonUrlInput.isNotBlank() -> InstallButtonState.READY
                    else -> InstallButtonState.EMPTY
                }

                PluginsInstallButton(
                    state = installButtonState,
                    label = "Install addon",
                    onClick = {
                        val url = addonUrlInput.trim()
                        if (url.isNotBlank()) {
                            if (addons.any { it.manifestUrl.trim().equals(url, ignoreCase = true) }) {
                                onAlreadyInstalledAlert(
                                    "Addon Already Installed",
                                    "The addon from \"$url\" is already installed on your device."
                                )
                            } else {
                                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                onStatusDialogChange(StatusDialogState.Installing)
                                viewModel.installAddon(url) { success, msg ->
                                    onStatusDialogChange(
                                        if (success) {
                                            onAddonUrlInputChange("")
                                            StatusDialogState.Success(msg ?: url)
                                        } else {
                                            StatusDialogState.Error(
                                                message = msg ?: "Failed to install addon",
                                                onRetry = {
                                                    onStatusDialogChange(StatusDialogState.Installing)
                                                    viewModel.installAddon(url) { s, m ->
                                                        onStatusDialogChange(
                                                            if (s) {
                                                                onAddonUrlInputChange("")
                                                                StatusDialogState.Success(m ?: url)
                                                            } else {
                                                                StatusDialogState.Error(m ?: "Failed to install addon")
                                                            }
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }

        item {
            P2pStreamPreferenceCard(
                p2pEnabled = p2pStreamsEnabled,
                hasActiveDebrid = hasActiveDebrid,
                onToggle = { enabled ->
                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                    viewModel.setP2pStreamsEnabled(enabled)
                }
            )
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Installed (${addons.size})",
                    style = AppGlassTypography.sectionLabel.copy(
                        color = EuthopiarColors.TextWhite45
                    ).tabularNumbers()
                )

                if (addons.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .pluginsPressable(enabled = !isRefreshing, scaleDown = 0.98f) {
                                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                onStatusDialogChange(StatusDialogState.Installing)
                                viewModel.updateAllAddons { success, msg ->
                                    onStatusDialogChange(if (success) StatusDialogState.Success(msg ?: "Addons updated") else StatusDialogState.Error(msg ?: "Failed to update addons"))
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(Dimens.spacing32)
                                .clip(ShapeFull)
                                .background(EuthopiarColors.SurfaceLow)
                                .border(
                                    Dimens.HairlineWidth,
                                    EuthopiarColors.HairlineBorder,
                                    ShapeFull
                                )
                                .padding(horizontal = Dimens.spacing12),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Sync,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Update all",
                                    style = AppTypography.labelSmall.copy(
                                        color = EuthopiarColors.TextWhite96,
                                        fontWeight = FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (addons.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .pluginsRowGlass(shape = RoundedCornerShape(PluginsGlassTokens.RadiusProviderIcon)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Widgets,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = "No Stremio addons installed",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Add a manifest URL above to install community addons.",
                            color = PluginsGlassTokens.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }
        } else {
            items(addons.distinctBy { it.manifestUrl }, key = { it.manifestUrl }) { addon ->
                val isEnabled = addon.enabled
                val rowAlpha = if (isEnabled) 1f else 0.55f

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .alpha(rowAlpha)
                        .padding(vertical = Dimens.spacing8),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Widgets,
                            contentDescription = null,
                            tint = EuthopiarColors.TextWhite82,
                            modifier = Modifier.size(Dimens.iconM)
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                            ) {
                                Text(
                                    text = addon.displayTitle,
                                    style = AppTypography.bodyLarge.copy(
                                        color = EuthopiarColors.TextWhite96,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                val vStr = "v${addon.manifest?.version ?: "1.0"}"
                                Text(
                                    text = vStr,
                                    style = AppTypography.bodySmall.copy(
                                        color = EuthopiarColors.TextWhite54
                                    ).tabularNumbers(),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            val desc = addon.manifest?.description
                            if (!desc.isNullOrBlank()) {
                                Text(
                                    text = desc,
                                    style = AppTypography.bodySmall.copy(
                                        color = EuthopiarColors.TextWhite54
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        PluginsGlassToggle(
                            checked = isEnabled,
                            onCheckedChange = { viewModel.toggleAddon(addon.manifestUrl, it) },
                            modifier = Modifier.alpha(1f / rowAlpha)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Dimens.spacing32),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (addon.manifest?.behaviorHints?.configurable == true) {
                            Box(
                                modifier = Modifier
                                    .size(Dimens.minTouchTarget)
                                    .clip(CircleShape)
                                    .pluginsPressable(scaleDown = 0.98f) {
                                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                        val baseUrl = addonTransportBaseUrl(addon.manifestUrl)
                                        val query = addon.manifestUrl.substringAfter("?", "")
                                        val configUrl = if (query.isNotBlank()) "$baseUrl/configure?$query" else "$baseUrl/configure"
                                        try {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(configUrl)).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            onShowToast("Could not open configuration: ${e.message}")
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Configure Addon",
                                    tint = EuthopiarColors.TextWhite72,
                                    modifier = Modifier.size(Dimens.iconM)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .clip(CircleShape)
                                .pluginsPressable(scaleDown = 0.98f) {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                    viewModel.refreshAddon(addon.manifestUrl)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = "Update Addon",
                                tint = EuthopiarColors.TextWhite72,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .clip(CircleShape)
                                .pluginsPressable(scaleDown = 0.98f) {
                                    onRequestDeleteAddon(addon)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Uninstall Addon",
                                tint = EuthopiarColors.TextWhite45,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                        }
                    }
                }

                if (addon != addons.lastOrNull()) {
                    PluginsHairlineDivider()
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(36.dp))
        }
    }
}

@Composable
private fun PluginsScrapersTab(
    navBarBottomInset: androidx.compose.ui.unit.Dp,
    scraperSearchQuery: String,
    onScraperSearchQueryChange: (String) -> Unit,
    installedPlugins: List<PluginManifest>,
    filteredScrapers: List<PluginManifest>,
    testingIds: Set<String>,
    healthMap: Map<String, PluginManagerViewModel.PluginHealth>,
    viewModel: PluginManagerViewModel,
    onRequestDeletePlugin: (PluginManifest) -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = rememberCenteredContentPadding(
            maxContentWidth = Dimens.maxWideContentWidth,
            baseStart = 20.dp,
            baseEnd = 20.dp,
            top = 16.dp,
            bottom = 24.dp + navBarBottomInset,
            includeRailClearance = false
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.minTouchTarget)
                    .clip(RoundedCornerShape(PluginsGlassTokens.RadiusInput))
                    .background(PluginsGlassTokens.GlassFill)
                    .border(
                        PluginsGlassTokens.HairlineWidth,
                        PluginsGlassTokens.HairlineBorder,
                        RoundedCornerShape(PluginsGlassTokens.RadiusInput)
                    )
                    .padding(start = Dimens.spacing12, end = Dimens.spacing4),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = EuthopiarColors.TextWhite45,
                        modifier = Modifier.size(Dimens.iconM)
                    )

                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (scraperSearchQuery.isEmpty()) {
                            Text(
                                text = "Search ${installedPlugins.size} scrapers",
                                style = AppTypography.bodyMedium.copy(
                                    color = EuthopiarColors.TextWhite45
                                ).tabularNumbers()
                            )
                        }
                        BasicTextField(
                            value = scraperSearchQuery,
                            onValueChange = onScraperSearchQueryChange,
                            singleLine = true,
                            textStyle = AppTypography.bodyMedium.copy(
                                color = EuthopiarColors.TextWhite96
                            ),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (scraperSearchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .clip(CircleShape)
                                .pluginsPressable(scaleDown = 0.98f) {
                                    onScraperSearchQueryChange("")
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear search",
                                tint = EuthopiarColors.TextWhite72,
                                modifier = Modifier.size(Dimens.iconS)
                            )
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(Dimens.spacing2))
            Text(
                text = "Installed (${filteredScrapers.size})",
                style = AppGlassTypography.sectionLabel.copy(
                    color = EuthopiarColors.TextWhite45
                ).tabularNumbers()
            )
        }

        if (installedPlugins.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .pluginsRowGlass(shape = RoundedCornerShape(PluginsGlassTokens.RadiusProviderIcon)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Extension,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Text(
                            text = "No scrapers installed",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Install community repositories to discover providers.",
                            color = PluginsGlassTokens.TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }
        } else if (filteredScrapers.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "No scrapers matching \"$scraperSearchQuery\"",
                            color = PluginsGlassTokens.TextSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal
                        )
                        PluginsGlassPillButton(
                            text = "Clear search",
                            onClick = { onScraperSearchQueryChange("") }
                        )
                    }
                }
            }
        } else {
            items(filteredScrapers.distinctBy { it.id }, key = { it.id }) { manifest ->
                val isTesting = testingIds.contains(manifest.id)
                val health = healthMap[manifest.id]
                val isEnabled = manifest.isEnabled
                val rowAlpha = if (isEnabled) 1f else 0.55f

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .alpha(rowAlpha)
                        .padding(vertical = Dimens.spacing8),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Extension,
                            contentDescription = null,
                            tint = EuthopiarColors.TextWhite82,
                            modifier = Modifier.size(Dimens.iconM)
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                            ) {
                                Text(
                                    text = manifest.name,
                                    style = AppTypography.bodyLarge.copy(
                                        color = EuthopiarColors.TextWhite96,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                val vStr = "v${manifest.versionName.ifBlank { manifest.version.toString() }}"
                                Text(
                                    text = vStr,
                                    style = AppTypography.bodySmall.copy(
                                        color = EuthopiarColors.TextWhite54
                                    ).tabularNumbers(),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            Text(
                                text = "English — Concurrent scraper",
                                style = AppTypography.bodySmall.copy(
                                    color = EuthopiarColors.TextWhite54
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        PluginsGlassToggle(
                            checked = isEnabled,
                            onCheckedChange = { viewModel.togglePluginEnabled(manifest) },
                            modifier = Modifier.alpha(1f / rowAlpha)
                        )

                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .clip(CircleShape)
                                .pluginsPressable(scaleDown = 0.98f) {
                                    onRequestDeletePlugin(manifest)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Uninstall",
                                tint = EuthopiarColors.TextWhite45,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                        }
                    }

                    if (manifest.description.isNotBlank()) {
                        Text(
                            text = manifest.description,
                            style = AppTypography.bodySmall.copy(
                                color = EuthopiarColors.TextWhite54
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = Dimens.spacing32)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = Dimens.spacing32),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                .pluginsPressable(enabled = !isTesting, scaleDown = 0.98f) {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                    viewModel.testPlugin(manifest)
                                },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(Dimens.spacing32)
                                    .clip(ShapeFull)
                                    .background(EuthopiarColors.SurfaceLow)
                                    .border(
                                        Dimens.HairlineWidth,
                                        EuthopiarColors.HairlineBorder,
                                        ShapeFull
                                    )
                                    .padding(horizontal = Dimens.spacing12),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                                ) {
                                    if (isTesting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(Dimens.iconXS),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Testing...",
                                            style = AppTypography.labelMedium.copy(color = Color.White)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Speed,
                                            contentDescription = null,
                                            tint = EuthopiarColors.TextWhite72,
                                            modifier = Modifier.size(Dimens.iconS)
                                        )
                                        Text(
                                            text = if (health != null) "Retest" else "Test",
                                            style = AppTypography.labelMedium.copy(color = Color.White)
                                        )
                                    }
                                }
                            }
                        }

                        if (health != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (health.isWorking) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircle,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = health.message,
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.ErrorOutline,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.60f),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Not responding",
                                        color = Color.White.copy(alpha = 0.60f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                if (manifest != filteredScrapers.lastOrNull()) {
                    PluginsHairlineDivider()
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(36.dp))
        }
    }
}

/**
 * Three text tabs: "Repositories", "Addons", "Scrapers".
 * Left aligned, 22dp spacing between tabs, 13sp medium.
 * Underline dynamically glides and stretches with PagerState touch scroll position.
 */
@Composable
private fun HubTabRow(
    pagerState: PagerState,
    onSelectTab: (PluginsTab) -> Unit,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    // Initialize with calibrated defaults in px so GPU underline renders cleanly on frame 0
    val tabPositionsPx = remember {
        mutableStateMapOf<Int, Pair<Float, Float>>()
    }

    val continuousPosition = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
        .coerceIn(0f, (PluginsTab.entries.size - 1).toFloat())

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = Dimens.maxWideContentWidth)
                .fillMaxWidth()
                .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing20, baseEnd = Dimens.spacing20, includeRailClearance = false),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing24),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PluginsTab.entries.forEachIndexed { index, tab ->
                val tabDistance = kotlin.math.abs(continuousPosition - index)
                val activeRatio = (1f - tabDistance).coerceIn(0f, 1f)
                val textAlpha = 0.45f + (0.55f * activeRatio)
                val textColor = Color.White.copy(alpha = textAlpha)

                Box(
                    modifier = Modifier
                        .heightIn(min = Dimens.minTouchTarget)
                        .onGloballyPositioned { coords ->
                            val xPx = coords.positionInParent().x
                            val wPx = coords.size.width.toFloat()
                            if (wPx > 0f) {
                                tabPositionsPx[index] = xPx to wPx
                            }
                        }
                        .pluginsPressable(scaleDown = 0.98f) {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                            onSelectTab(tab)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = AppTypography.bodySmall.copy(
                            color = textColor,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
        }

        // Underline and Hairline container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.spacing2)
        ) {
            // Full width hairline divider
            HorizontalDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
                thickness = Dimens.HairlineWidth,
                color = EuthopiarColors.HairlineDivider
            )

            // Inner container aligned identically to the centered tab row
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = Dimens.maxWideContentWidth)
                    .fillMaxWidth()
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing20, baseEnd = Dimens.spacing20, includeRailClearance = false)
            ) {
                val baseIndex = continuousPosition.toInt().coerceIn(0, PluginsTab.entries.size - 1)
                val nextIndex = (baseIndex + 1).coerceIn(0, PluginsTab.entries.size - 1)
                val fraction = if (reduceMotion) 0f else (continuousPosition - baseIndex).coerceIn(0f, 1f)

                val baseTab = tabPositionsPx[baseIndex]
                val nextTab = tabPositionsPx[nextIndex]

                val targetOffsetPx = if (baseTab != null && nextTab != null) {
                    baseTab.first + (nextTab.first - baseTab.first) * fraction
                } else baseTab?.first ?: 0f

                val targetWidthPx = if (baseTab != null && nextTab != null) {
                    baseTab.second + (nextTab.second - baseTab.second) * fraction
                } else baseTab?.second ?: 0f

                if (targetWidthPx > 0f) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(Dimens.spacing2)
                            .graphicsLayer {
                                val dpOnePx = with(density) { 1.dp.toPx() }.coerceAtLeast(1f)
                                translationX = targetOffsetPx
                                scaleX = targetWidthPx / dpOnePx
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .background(Color.White)
                    )
                }
            }
        }
    }
}

@Composable
private fun P2pStreamPreferenceCard(
    p2pEnabled: Boolean,
    hasActiveDebrid: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val subtitle = when {
        p2pEnabled -> "Streams torrents directly from peers (needs active seeds/Wi-Fi, or Debrid for instant speeds). Turn off for Direct servers only."
        hasActiveDebrid -> "Peer swarm off — Direct HTTPS & Debrid-cached torrents only"
        else -> "P2P off — Showing fast Direct HTTPS / HLS servers only"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeL)
            .background(EuthopiarColors.SurfaceLow)
            .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeL)
            .pluginsPressable(role = Role.Switch) { onToggle(!p2pEnabled) }
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing2)
        ) {
            Text(
                text = "Allow P2P torrent streams",
                style = AppTypography.bodyMedium.copy(
                    color = EuthopiarColors.TextWhite96,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = subtitle,
                style = AppTypography.bodySmall.copy(
                    color = EuthopiarColors.TextWhite54
                )
            )
        }

        PluginsGlassToggle(
            checked = p2pEnabled,
            onCheckedChange = onToggle
        )
    }
}
