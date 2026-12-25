package com.kuneplay.app.ui.settings.pages

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kuneplay.app.data.backup.BackupSummary
import com.kuneplay.app.data.cache.CacheCategory
import com.kuneplay.app.download.DownloadEngine
import com.kuneplay.app.download.DownloadRepository
import com.kuneplay.app.download.DownloadStorageVolume
import com.kuneplay.app.ui.components.EuthopiarGlassDialog
import com.kuneplay.app.ui.components.LocalSnackbarController
import com.kuneplay.app.ui.settings.components.*
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.tabularNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Helper to split bytes into numeral + unit for smooth roll-down animations.
 */
private fun formatBytesSplit(bytes: Long): Pair<String, String> {
    return when {
        bytes <= 0L -> "0.00" to "MB"
        bytes < 1024L -> String.format(Locale.US, "%d", bytes) to "B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f", bytes / 1024f) to "KB"
        bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f", bytes / (1024f * 1024f)) to "MB"
        else -> String.format(Locale.US, "%.2f", bytes / (1024f * 1024f * 1024f)) to "GB"
    }
}

/**
 * Redesigned "Storage & cache" Settings Screen.
 *
 * Strict High-Fidelity Design Specifications:
 * - Editorial Top Bar with 40x40dp glass back button & crossfading collapsed title.
 * - Bold 32sp Medium headline ("Storage & cache").
 * - Hero Telemetry Block: Large 38sp Medium readout on baseline with tabular figures (`tnum`).
 * - Thin 2dp horizontal progress bar (white 90% cache + white 38% config) with 3dp gap.
 * - Legend with 6dp solid circle and 6dp hollow ring.
 * - Open hairline-divided sections (CACHE MAINTENANCE, DOWNLOADS & OFFLINE STORAGE, CONFIGURATION BACKUP).
 * - Custom Glass Toggle (48x28dp) for Download over Wi-Fi only.
 * - Shared Glass Confirmation Dialog for cache clearing (white Cancel pill on left, glass Clear cache pill on right).
 * - Signature Synchronized Cache-Drain Animation: 550ms numeric countdown + 550ms 2dp bar drain + 400ms track release pulse.
 * - Reduce-motion fallback support.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageSettingsPage(
    onBack: () -> Unit,
    viewModel: StorageSettingsViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarController = LocalSnackbarController.current

    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsState()
    val cacheBreakdown by viewModel.cacheBreakdown.collectAsState()
    val clearingCategory by viewModel.clearingCategory.collectAsState()
    val autoCleanupEnabled by viewModel.autoCleanupEnabled.collectAsState()
    val maxCacheLimitMb by viewModel.maxCacheLimitMb.collectAsState()
    val cacheRetentionDays by viewModel.cacheRetentionDays.collectAsState()
    val autoClearP2pOnExit by viewModel.autoClearP2pOnExit.collectAsState()
    val lastAutoCleanTimestamp by viewModel.lastAutoCleanTimestamp.collectAsState()
    val lastAutoCleanReclaimedBytes by viewModel.lastAutoCleanReclaimedBytes.collectAsState()
    val downloadsSizeBytes by viewModel.downloadsSizeBytes.collectAsState()
    val configSizeBytes by viewModel.configSizeBytes.collectAsState()
    val customDownloadDir by viewModel.customDownloadDir.collectAsState()
    val isCalculating by viewModel.isCalculating.collectAsState()
    val isClearing by viewModel.isClearing.collectAsState()
    val wifiOnlyDownloads by viewModel.wifiOnlyDownloads.collectAsState()

    var showClearConfirmation by remember { mutableStateOf(false) }
    var showDownloadVolumeDialog by remember { mutableStateOf(false) }
    var availableDownloadVolumes by remember { mutableStateOf<List<DownloadStorageVolume>>(emptyList()) }
    var unwritablePathWarning by remember { mutableStateOf<String?>(null) }
    var isDrainAnimating by remember { mutableStateOf(false) }
    var startingDrainBytes by remember { mutableStateOf(0L) }

    val backupUiState by viewModel.backupUiState.collectAsState()
    val isExporting = backupUiState is BackupUiState.Exporting
    val isImporting = backupUiState is BackupUiState.Inspecting || backupUiState is BackupUiState.Restoring

    // Handle snackbar notification for export completion
    LaunchedEffect(backupUiState) {
        val state = backupUiState
        if (state is BackupUiState.ExportSuccess) {
            snackbarController.show(state.message)
            viewModel.dismissBackupState()
        }
    }

    // Animated float tracking the displayed byte size for the 550ms countdown roll-down
    val animatedByteSize = remember { Animatable(cacheSizeBytes.toFloat().coerceAtLeast(0f)) }

    // Pulse alpha sweep across the 2dp track upon drain completion
    val trackPulseAlpha = remember { Animatable(0f) }

    // Keep animatedByteSize in sync when not in the middle of clearing
    LaunchedEffect(cacheSizeBytes) {
        if (!isDrainAnimating && !isClearing) {
            animatedByteSize.snapTo(cacheSizeBytes.toFloat())
        }
    }

    val (currentNumeral, currentUnit) = remember(animatedByteSize.value, isDrainAnimating) {
        if (isDrainAnimating) {
            val v = animatedByteSize.value
            if (startingDrainBytes >= 1024L * 1024L * 1024L) {
                val gbs = maxOf(0f, v) / (1024f * 1024f * 1024f)
                val unit = if (v <= 0.001f) "MB" else "GB"
                String.format(Locale.US, "%.2f", gbs) to unit
            } else {
                val mbs = maxOf(0f, v) / (1024f * 1024f)
                String.format(Locale.US, "%.2f", mbs) to "MB"
            }
        } else {
            formatBytesSplit(animatedByteSize.value.toLong().coerceAtLeast(0L))
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
            } catch (_: Exception) {}
            val resolvedPath = DownloadEngine.resolveTreeUriToPath(uri)
            coroutineScope.launch {
                val isWritable = viewModel.isDirectoryWritable(resolvedPath)
                if (isWritable) {
                    viewModel.setCustomDownloadDir(resolvedPath)
                    snackbarController.show("Download directory updated")
                } else {
                    unwritablePathWarning = resolvedPath
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportConfiguration(uri)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.inspectBackup(uri)
        }
    }

    // Trigger the cache drain sequence
    fun triggerCacheClear() {
        showClearConfirmation = false
        isDrainAnimating = true
        startingDrainBytes = animatedByteSize.value.toLong()

        coroutineScope.launch {
            try {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {}

            // Await actual IO file deletion
            viewModel.clearCacheSuspend()

            if (reduceMotion) {
                // Immediate update for reduced motion
                animatedByteSize.snapTo(0f)
                isDrainAnimating = false
            } else {
                // Snappy 220ms cubic-bezier roll-down & bar drain
                val drainEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

                launch {
                    animatedByteSize.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 220, easing = drainEasing)
                    )
                }

                delay(220L)

                // Track Release Pulse (200ms sweep shimmer)
                launch {
                    trackPulseAlpha.animateTo(
                        targetValue = 0.20f,
                        animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
                    )
                    trackPulseAlpha.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 100, easing = FastOutSlowInEasing)
                    )
                }

                delay(200L)
                isDrainAnimating = false
            }

            try {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {}

            snackbarController.show("Cache cleared successfully")
        }
    }

    SettingsScaffold(
        title = "Storage & cache",
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->

        // Hero Telemetry Block
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.spacing2, bottom = Dimens.spacing20)
                .drawBehind {
                    // 0.5dp white 14% hairline divider along bottom edge
                    drawLine(
                        color = EuthopiarColors.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = Dimens.HairlineWidth.toPx()
                    )
                }
        ) {
            // Section label: "Local disk usage"
            Text(
                text = "Local disk usage",
                style = AppGlassTypography.sectionLabel.copy(color = EuthopiarColors.TextWhite45)
            )

            Spacer(modifier = Modifier.height(Dimens.spacing8))

            // Typographic Readout Row on Baseline
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isCalculating && cacheSizeBytes == 0L) "—" else "$currentNumeral $currentUnit",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 38.sp,
                        lineHeight = 38.sp,
                        letterSpacing = (-1.14).sp,
                        fontFeatureSettings = "tnum",
                        color = Color.White
                    )
                )

                Text(
                    text = if (isCalculating && cacheSizeBytes == 0L) "Calculating..." else "Cached",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        lineHeight = 22.sp,
                        color = SettingsTokens.TextWhite54
                    ),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Thin 2dp Horizontal Progress Bar
            val currentCache = animatedByteSize.value.toLong().coerceAtLeast(0L)
            val totalBytesSum = maxOf(currentCache + downloadsSizeBytes + configSizeBytes, 1024L * 1024L * 64L).toFloat()
            val cacheFraction = (currentCache.toFloat() / totalBytesSum).coerceIn(0f, 0.70f)
            val downloadsFraction = (downloadsSizeBytes.toFloat() / totalBytesSum).coerceIn(0f, 0.70f)
            val configFraction = (configSizeBytes.toFloat() / totalBytesSum).coerceIn(0.04f, 0.25f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.spacing2)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gapPx = 3.dp.toPx()
                    val cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    var cursorX = 0f

                    if (cacheFraction > 0.005f) {
                        val w = (size.width * cacheFraction).coerceAtMost(size.width - cursorX)
                        if (w > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.90f),
                                topLeft = Offset(cursorX, 0f),
                                size = Size(w, size.height),
                                cornerRadius = cornerRadius
                            )
                            cursorX += w + gapPx
                        }
                    }

                    if (downloadsFraction > 0.005f && cursorX < size.width) {
                        val w = (size.width * downloadsFraction).coerceAtMost(size.width - cursorX)
                        if (w > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.60f),
                                topLeft = Offset(cursorX, 0f),
                                size = Size(w, size.height),
                                cornerRadius = cornerRadius
                            )
                            cursorX += w + gapPx
                        }
                    }

                    if (configFraction > 0f && cursorX < size.width) {
                        val w = (size.width * configFraction).coerceAtMost(size.width - cursorX)
                        if (w > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.38f),
                                topLeft = Offset(cursorX, 0f),
                                size = Size(w, size.height),
                                cornerRadius = cornerRadius
                            )
                        }
                    }

                    if (trackPulseAlpha.value > 0.01f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = trackPulseAlpha.value),
                            topLeft = Offset.Zero,
                            size = size,
                            cornerRadius = cornerRadius
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing12))

            // Legend Row
            val (dlNumeral, dlUnit) = remember(downloadsSizeBytes) { formatBytesSplit(downloadsSizeBytes) }
            val (cfgNumeral, cfgUnit) = remember(configSizeBytes) { formatBytesSplit(configSizeBytes) }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                // Item 1: Cache
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.90f))
                    )
                    Text(
                        text = "Cache $currentNumeral $currentUnit",
                        style = AppTypography.labelSmall.copy(
                            color = EuthopiarColors.TextWhite54
                        ).tabularNumbers()
                    )
                }

                // Item 2: Downloads
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.60f))
                    )
                    Text(
                        text = "Downloads $dlNumeral $dlUnit",
                        style = AppTypography.labelSmall.copy(
                            color = EuthopiarColors.TextWhite54
                        ).tabularNumbers()
                    )
                }

                // Item 3: Data & Config
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                    )
                    Text(
                        text = "Config $cfgNumeral $cfgUnit",
                        style = AppTypography.labelSmall.copy(
                            color = EuthopiarColors.TextWhite54
                        ).tabularNumbers()
                    )
                }
            }
        }

        val retentionOptions = remember {
            listOf(
                PopoverOption(3, "3 Days", "Aggressive cleanup for tight storage"),
                PopoverOption(7, "7 Days", "Recommended balance of speed and space"),
                PopoverOption(14, "14 Days", "Extended cache for recent posters"),
                PopoverOption(30, "30 Days", "Minimal pruning up to 1 month")
            )
        }
        val cacheLimitOptions = remember { listOf(250, 500, 1024, 2048) }

        // Section 1: Smart Auto-Cleanup & Cache Maintenance
        OpenSettingsSectionHeader(title = "Cache Maintenance")

        OpenSettingsToggleRow(
            title = "Automatic cache cleanup",
            subtitle = "Prunes expired video & P2P chunks automatically while keeping posters fast",
            checked = autoCleanupEnabled,
            onCheckedChange = { viewModel.setAutoCleanupEnabled(it) },
            hazeState = hazeState
        )

        // Max Cache Limit Pill Selector
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = "Max cache limit",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 19.sp,
                            color = if (autoCleanupEnabled) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite42
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Evicts oldest P2P & stream chunks first when exceeded",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = SettingsTokens.TextWhite54
                        )
                    )
                }

                SettingsMetadataChip(
                    text = if (maxCacheLimitMb >= 1024) "${maxCacheLimitMb / 1024} GB" else "$maxCacheLimitMb MB",
                    hazeState = hazeState
                )
            }

            MonochromeSegmentedPillRow(
                options = cacheLimitOptions,
                selected = maxCacheLimitMb,
                onSelected = { viewModel.setMaxCacheLimitMb(it) },
                hazeState = hazeState,
                labelProvider = { if (it >= 1024) "${it / 1024}G" else "${it}M" },
                isAllowed = { autoCleanupEnabled }
            )
        }

        OpenSettingsRow(
            title = "Auto-delete stale cache after",
            subtitle = if (lastAutoCleanTimestamp > 0L) {
                val (recNum, recUnit) = formatBytesSplit(lastAutoCleanReclaimedBytes)
                val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(lastAutoCleanTimestamp))
                "Last auto-clean: $dateStr ($recNum $recUnit freed)"
            } else {
                "Automatically expires unused video & P2P files"
            },
            enabled = autoCleanupEnabled,
            trailingContent = {
                FrostedGlassDropdown(
                    options = retentionOptions,
                    selected = cacheRetentionDays,
                    onSelected = { if (autoCleanupEnabled) viewModel.setCacheRetentionDays(it) },
                    hazeState = hazeState,
                    popoverWidth = 230.dp
                )
            }
        )

        OpenSettingsToggleRow(
            title = "Auto-clear P2P cache on exit",
            subtitle = "Frees BitTorrent stream chunks right after leaving playback",
            checked = autoClearP2pOnExit,
            onCheckedChange = { viewModel.setAutoClearP2pOnExit(it) },
            hazeState = hazeState
        )

        val isCacheEmpty = animatedByteSize.value <= 0f && !isDrainAnimating && !isCalculating
        OpenSettingsRow(
            title = "Clear all cache",
            subtitle = "Frees artwork, video buffers, P2P pieces & HTTP temp files",
            trailingContent = {
                val pillText = when {
                    isDrainAnimating || isClearing || isCalculating -> ""
                    isCacheEmpty -> "Cleared"
                    else -> "Clear all"
                }

                SettingsPillButton(
                    text = pillText,
                    onClick = {
                        if (!isCacheEmpty && !isDrainAnimating && !isCalculating) {
                            showClearConfirmation = true
                        }
                    },
                    isLoading = isDrainAnimating || isClearing || isCalculating,
                    enabled = !isCacheEmpty && !isDrainAnimating && !isCalculating,
                    hazeState = hazeState
                )
            }
        )

        // Section 1B: Cache Breakdown by User Category
        OpenSettingsSectionHeader(title = "Cache Breakdown")

        val categoryEntries = remember {
            listOf(
                Triple(CacheCategory.IMAGES, "Images & artwork", "Cached posters, backdrops & logos"),
                Triple(CacheCategory.VIDEO_BUFFERS, "Video & stream buffers", "Temporary playback & seek segments"),
                Triple(CacheCategory.P2P_TORRENT, "P2P torrent cache", "Cached BitTorrent piece data"),
                Triple(CacheCategory.METADATA_AND_TEMP, "Metadata, updates & temp", "TMDB API cache & old APK installers")
            )
        }
        categoryEntries.forEach { (category, label, desc) ->
            val catBytes = cacheBreakdown.bytesFor(category)
            val (catNum, catUnit) = formatBytesSplit(catBytes)
            val isCatClearing = clearingCategory == category
            val isCatEmpty = catBytes <= 0L && !isCatClearing && !isCalculating
            OpenSettingsRow(
                title = label,
                subtitle = "$desc — $catNum $catUnit",
                trailingContent = {
                    SettingsPillButton(
                        text = if (isCatClearing) "" else if (isCatEmpty) "Empty" else "Clear",
                        onClick = {
                            viewModel.clearCacheCategory(category) { reclaimed ->
                                val (rNum, rUnit) = formatBytesSplit(reclaimed)
                                snackbarController.show("Cleared $label ($rNum $rUnit)")
                            }
                        },
                        isLoading = isCatClearing,
                        enabled = !isCatEmpty && !isCatClearing && !isClearing && !isCalculating,
                        hazeState = hazeState
                    )
                }
            )
        }

        // Section 2: Downloads & Offline Storage
        OpenSettingsSectionHeader(title = "Downloads & Offline Storage")

        OpenSettingsToggleRow(
            title = "Download over Wi-Fi only",
            subtitle = "Prevents downloading large media tracks over cellular data",
            checked = wifiOnlyDownloads,
            onCheckedChange = { viewModel.setWifiOnlyDownloads(it) },
            hazeState = hazeState
        )

        val isCustomDownloadDirSet = !customDownloadDir.isNullOrBlank()
        val displayDownloadDir = if (isCustomDownloadDirSet) customDownloadDir!! else viewModel.defaultDownloadDir

        OpenSettingsRow(
            title = "Download directory",
            subtitle = if (isCustomDownloadDirSet) "Custom: $displayDownloadDir" else "Default: $displayDownloadDir",
            trailingContent = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    if (isCustomDownloadDirSet) {
                        SettingsPillButton(
                            text = "Reset",
                            onClick = {
                                viewModel.setCustomDownloadDir(null)
                                snackbarController.show("Reset to default download location")
                            },
                            hazeState = hazeState
                        )
                    }
                    SettingsPillButton(
                        text = "Change",
                        onClick = {
                            coroutineScope.launch {
                                availableDownloadVolumes = viewModel.getAvailableDownloadVolumes()
                                showDownloadVolumeDialog = true
                            }
                        },
                        hazeState = hazeState
                    )
                }
            }
        )

        // Section 3: Configuration Backup
        OpenSettingsSectionHeader(title = "Configuration Backup")

        OpenSettingsRow(
            title = "Export configuration",
            subtitle = "Save preferences, user profiles, and repository configurations to JSON",
            enabled = !isExporting && !isImporting,
            onClick = {
                if (!isExporting && !isImporting) {
                    val timestamp = System.currentTimeMillis() / 1000
                    exportLauncher.launch("kuneplay_backup_$timestamp.json")
                }
            },
            trailingContent = {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color.White,
                        strokeWidth = 1.7.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        )

        OpenSettingsRow(
            title = "Import configuration",
            subtitle = "Restore app layout, user profiles, and repository sources from backup file",
            enabled = !isImporting && !isExporting,
            onClick = {
                if (!isImporting && !isExporting) {
                    importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                }
            },
            trailingContent = {
                if (isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color.White,
                        strokeWidth = 1.7.dp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        )

        // Shared Glass Confirmation Dialog for Cache Clear
        if (showClearConfirmation) {
            EuthopiarGlassDialog(
                title = "Clear all cache?",
                message = "This will free $currentNumeral $currentUnit of cached artwork, video buffers, P2P pieces, and temporary files. Your offline downloads and settings stay intact.",
                confirmText = "Clear all",
                dismissText = "Cancel",
                icon = Icons.Outlined.CleaningServices,
                onConfirm = { triggerCacheClear() },
                onDismiss = { showClearConfirmation = false }
            )
        }

        if (showDownloadVolumeDialog) {
            val activeDirPath = customDownloadDir ?: viewModel.defaultDownloadDir
            EuthopiarGlassDialog(
                title = "Download location",
                message = "Choose a verified app storage volume so direct, HLS, and torrent downloads save cleanly.",
                confirmText = "Browse Folder",
                dismissText = "Cancel",
                icon = Icons.Outlined.CheckCircleOutline,
                itemPreview = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        availableDownloadVolumes.forEach { volume ->
                            val isSelected = activeDirPath == volume.directory.absolutePath ||
                                (customDownloadDir.isNullOrBlank() && volume.isDefault)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                    .clip(ShapeM)
                                    .background(
                                        if (isSelected) EuthopiarColors.SurfaceHigh
                                        else EuthopiarColors.SurfaceLow
                                    )
                                    .border(
                                        width = if (isSelected) Dimens.StrokeWidth else Dimens.HairlineWidth,
                                        color = if (isSelected) EuthopiarColors.HairlineBorderBright
                                        else EuthopiarColors.HairlineBorder,
                                        shape = ShapeM
                                    )
                                    .settingsPressable {
                                        val nextDir = if (volume.isDefault) null else volume.directory.absolutePath
                                        viewModel.setCustomDownloadDir(nextDir)
                                        showDownloadVolumeDialog = false
                                        snackbarController.show("Download storage set to ${volume.label}")
                                    }
                                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = volume.label,
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White
                                        )
                                    )
                                    Text(
                                        text = "${DownloadRepository.formatBytes(volume.availableBytes)} free",
                                        style = TextStyle(
                                            fontFamily = AppFontFamily,
                                            fontSize = 11.sp,
                                            color = SettingsTokens.TextWhite54,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.CheckCircleOutline,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                onConfirm = {
                    showDownloadVolumeDialog = false
                    folderPickerLauncher.launch(null)
                },
                onDismiss = { showDownloadVolumeDialog = false }
            )
        }

        if (unwritablePathWarning != null) {
            EuthopiarGlassDialog(
                title = "Folder not supported",
                message = "Android restricts direct file and torrent writes to \"$unwritablePathWarning\".\n\nPlease select an app storage volume (Internal Storage or SD Card) instead.",
                confirmText = "Choose App Storage",
                dismissText = "Dismiss",
                icon = Icons.Outlined.ErrorOutline,
                onConfirm = {
                    unwritablePathWarning = null
                    coroutineScope.launch {
                        availableDownloadVolumes = viewModel.getAvailableDownloadVolumes()
                        showDownloadVolumeDialog = true
                    }
                },
                onDismiss = { unwritablePathWarning = null }
            )
        }

        // Configuration Restore Confirmation Dialog with Glass Inspection Preview Card
        when (val state = backupUiState) {
            is BackupUiState.ReadyToRestore -> {
                EuthopiarGlassDialog(
                    title = "Restore configuration?",
                    message = "Restoring this backup will replace current settings, profiles, and repository configurations.",
                    confirmText = "Restore backup",
                    dismissText = "Cancel",
                    icon = Icons.Outlined.SettingsBackupRestore,
                    itemPreview = {
                        BackupInspectionPreviewCard(state.inspection.summary)
                    },
                    onConfirm = {
                        viewModel.confirmRestore(state.inspection)
                    },
                    onDismiss = {
                        viewModel.dismissBackupState()
                    }
                )
            }
            is BackupUiState.RestoreSuccess -> {
                EuthopiarGlassDialog(
                    title = "Backup restored",
                    message = "Konfigurasi berhasil dipulihkan. Mulai ulang Kuneplay sekarang untuk menerapkan perubahan.",
                    confirmText = "Restart now",
                    dismissText = "Later",
                    icon = Icons.Outlined.CheckCircleOutline,
                    onConfirm = {
                        restartApp(context)
                    },
                    onDismiss = {
                        viewModel.dismissBackupState()
                    }
                )
            }
            is BackupUiState.RestoreError -> {
                EuthopiarGlassDialog(
                    title = "Restore failed",
                    message = state.message,
                    confirmText = "Dismiss",
                    dismissText = null,
                    icon = Icons.Outlined.ErrorOutline,
                    onConfirm = {
                        viewModel.dismissBackupState()
                    }
                )
            }
            is BackupUiState.ExportError -> {
                EuthopiarGlassDialog(
                    title = "Export failed",
                    message = state.message,
                    confirmText = "Dismiss",
                    dismissText = null,
                    icon = Icons.Outlined.ErrorOutline,
                    onConfirm = {
                        viewModel.dismissBackupState()
                    }
                )
            }
            else -> {}
        }
    }
}

/**
 * Editorial Frosted-Glass Card displaying metadata of a verified configuration snapshot before restore.
 */
@Composable
private fun BackupInspectionPreviewCard(summary: BackupSummary?) {
    if (summary == null) return

    val formattedDate = remember(summary.exportedAt) {
        if (summary.exportedAt > 0L) {
            val sdf = SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.getDefault())
            sdf.format(Date(summary.exportedAt))
        } else {
            "Unknown date"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ShapeM)
            .background(EuthopiarColors.SurfaceLow)
            .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeM)
            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing12),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val headerTitle = if (!summary.deviceModel.isNullOrBlank()) {
                "Backup (${summary.deviceModel})"
            } else {
                "Backup snapshot"
            }
            Text(
                text = headerTitle,
                style = AppGlassTypography.sectionLabel.copy(color = EuthopiarColors.TextWhite45),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(end = Dimens.spacing8)
            )
            Text(
                text = formattedDate,
                style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite72).tabularNumbers()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color.White.copy(alpha = 0.10f))
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            BackupStatItem(label = "Settings", count = summary.preferencesCount)
            BackupStatItem(label = "Profiles", count = summary.profilesCount)
            BackupStatItem(label = "Sources", count = summary.repositoriesCount)
            BackupStatItem(label = "Addons", count = summary.addonsCount)
        }

        if (summary.playlistsCount > 0 || summary.savedContentCount > 0 || summary.historyCount > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                BackupStatItem(label = "Playlists", count = summary.playlistsCount)
                BackupStatItem(label = "Saved", count = summary.savedContentCount)
                BackupStatItem(label = "History", count = summary.historyCount)
            }
        }
    }
}

@Composable
private fun BackupStatItem(label: String, count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = AppTypography.titleSmall.copy(
                fontWeight = FontWeight.Medium,
                color = EuthopiarColors.TextWhite96
            ).tabularNumbers()
        )
        Spacer(modifier = Modifier.height(Dimens.spacing2))
        Text(
            text = label,
            style = AppTypography.labelSmall.copy(
                color = EuthopiarColors.TextWhite54
            )
        )
    }
}

/**
 * Clean application restart trigger recreating the task cleanly.
 */
private fun restartApp(context: android.content.Context) {
    try {
        val pm = context.packageManager
        val intent = pm.getLaunchIntentForPackage(context.packageName)
        val componentName = intent?.component
        val restartIntent = Intent.makeRestartActivityTask(componentName)
        context.startActivity(restartIntent)
        Runtime.getRuntime().exit(0)
    } catch (e: Exception) {
        android.util.Log.e("StorageSettings", "Failed to restart app: ${e.message}", e)
    }
}
