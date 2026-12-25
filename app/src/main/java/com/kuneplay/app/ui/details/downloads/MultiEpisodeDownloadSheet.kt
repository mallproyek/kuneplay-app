package com.kuneplay.app.ui.details.downloads

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlin.math.tanh
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.download.DownloadItem
import com.kuneplay.app.download.DownloadState
import com.kuneplay.app.ui.navigation.LocalNavbarVisible
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.ShapeSheet
import com.kuneplay.app.ui.theme.ShapeXS
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.rememberGpuToggleProgress
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * In-window monochrome frosted glass bottom sheet for batch episode downloads.
 * Attaches real-time Haze blur directly to the sheet container (matching [SeasonSheet]
 * rather than blurring the full Activity window behind a modal dialog).
 */
@Composable
fun MultiEpisodeDownloadSheet(
    detail: MediaDetail,
    initialSeason: Int,
    episodePlaybackMap: Map<Pair<Int, Int>, PlaybackHistoryEntity>,
    downloads: List<DownloadItem>,
    batchState: BatchDownloadState,
    onStartBatchDownload: (
        episodes: List<EpisodeItem>,
        preferredQuality: BatchPreferredQuality,
        preferSameProvider: Boolean
    ) -> Unit,
    onCancelBatchDownload: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val navbarVisible = LocalNavbarVisible.current

    DisposableEffect(Unit) {
        navbarVisible.value = false
        onDispose {
            navbarVisible.value = true
        }
    }

    val availableSeasons = remember(detail.episodes) {
        detail.episodes.map { it.seasonNumber }.distinct().sorted()
    }
    var activeSeason by remember(initialSeason, availableSeasons) {
        mutableIntStateOf(
            if (initialSeason in availableSeasons) initialSeason
            else availableSeasons.firstOrNull() ?: initialSeason
        )
    }

    var selectedFilter by remember { mutableStateOf(BatchEpisodeFilter.UNWATCHED) }
    val batchContext = LocalContext.current
    val defaultQuality by remember { com.kuneplay.app.data.preferences.PreferencesRepository.getInstance(batchContext) }
        .defaultQuality.collectAsState(initial = "Auto")
    var userSelectedQuality by remember { mutableStateOf<BatchPreferredQuality?>(null) }
    val preferredQuality = userSelectedQuality ?: BatchPreferredQuality.fromDefaultQuality(defaultQuality)
    var preferSameProvider by remember { mutableStateOf(true) }

    val seasonEpisodes = remember(detail.episodes, activeSeason) {
        BatchEpisodeDownloadPlanner.episodesForSeason(detail.episodes, activeSeason)
    }
    val downloadedLookup = remember(downloads, detail.id, detail.title) {
        BatchEpisodeDownloadPlanner.buildDownloadedLookup(downloads, detail)
    }

    var selectedIds by remember(activeSeason) {
        mutableStateOf(
            BatchEpisodeDownloadPlanner.computeSelectionForFilter(
                seasonEpisodes = seasonEpisodes,
                playbackMap = episodePlaybackMap,
                downloadedLookup = downloadedLookup,
                filter = selectedFilter
            )
        )
    }

    LaunchedEffect(seasonEpisodes, episodePlaybackMap, downloadedLookup, selectedFilter) {
        if (selectedFilter != BatchEpisodeFilter.CUSTOM) {
            selectedIds = BatchEpisodeDownloadPlanner.computeSelectionForFilter(
                seasonEpisodes = seasonEpisodes,
                playbackMap = episodePlaybackMap,
                downloadedLookup = downloadedLookup,
                filter = selectedFilter
            )
        } else {
            val validIds = seasonEpisodes.asSequence()
                .filter { !BatchEpisodeDownloadPlanner.isEpisodeAlreadyDownloaded(it, downloadedLookup) }
                .map { it.id }
                .toSet()
            selectedIds = selectedIds.intersect(validIds)
        }
    }

    val selectedEpisodes = remember(seasonEpisodes, selectedIds) {
        seasonEpisodes.filter { selectedIds.contains(it.id) }
    }

    val sheetProgress = remember { Animatable(0f) }
    val dragOffsetYState = remember { mutableFloatStateOf(0f) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            sheetProgress.snapTo(1f)
        } else {
            withFrameNanos { }
            sheetProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f)
            )
        }
    }

    val dismissWithAnim: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            coroutineScope.launch {
                if (reduceMotion) {
                    onDismiss()
                } else {
                    sheetProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 190, easing = Motion.DrawerCurve)
                    )
                    onDismiss()
                }
            }
        }
    }

    BackHandler { dismissWithAnim() }

    val maxSheetHeight = (configuration.screenHeightDp * 0.84f).dp
    val maxSheetHeightPx = with(density) { maxSheetHeight.toPx() }
    val sheetShape = ShapeSheet

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(100f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = dismissWithAnim
            )
    ) {
        // Dim scrim animated purely in draw phase (zero per-frame recomposition)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val animValue = sheetProgress.value
                    val scrimAlpha = if (reduceMotion) {
                        EuthopiarGlassTokens.ScrimAlpha
                    } else {
                        (EuthopiarGlassTokens.ScrimAlpha * (animValue / (250f / 340f)))
                            .coerceIn(0f, EuthopiarGlassTokens.ScrimAlpha)
                    }
                    if (scrimAlpha > 0f) {
                        drawRect(Color.Black.copy(alpha = scrimAlpha))
                    }
                }
        )

        // Sheet Surface animated purely via GPU graphicsLayer with Haze blur clipped strictly to sheet bounds
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .adaptiveHorizontalSafePadding(includeRailClearance = false)
                .widthIn(max = Dimens.maxSheetWidth)
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                // Pure translationY only on blurred Haze sheet root (zero scale/alpha saveLayer lag!)
                .graphicsLayer {
                    val slideDistance = if (size.height > 0f) size.height else maxSheetHeightPx
                    translationY = (1f - sheetProgress.value) * slideDistance + dragOffsetYState.floatValue
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { /* consume touch */ }
                )
                .draggable(
                    state = rememberDraggableState { delta ->
                        val current = dragOffsetYState.floatValue
                        val next = current + if (current + delta < 0f) delta * 0.18f else delta
                        dragOffsetYState.floatValue = next.coerceAtLeast(-24f)
                    },
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity ->
                        val dragOffset = dragOffsetYState.floatValue
                        val projected = dragOffset + (velocity * 0.15f)
                        if (dragOffset > 120f || (dragOffset > 24f && velocity > 900f) || projected > 220f) {
                            dismissWithAnim()
                        } else {
                            coroutineScope.launch {
                                Animatable(dragOffset).animateTo(
                                    targetValue = 0f,
                                    initialVelocity = velocity,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ) {
                                    dragOffsetYState.floatValue = value
                                }
                            }
                        }
                    }
                )
                .euthopiarGlassCard(
                    shape = sheetShape,
                    hazeState = hazeState,
                    isAmoled = isAmoled
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                // Drag Handle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Dimens.spacing12, bottom = Dimens.spacing8),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = Dimens.dragHandleWidth, height = Dimens.dragHandleHeight)
                            .clip(ShapeFull)
                            .background(Color.White.copy(alpha = 0.28f))
                    )
                }

                // Header row with clean inline dismiss action
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.spacing20)
                        .padding(bottom = Dimens.spacing12),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Download episodes",
                            style = EuthopiarGlassTokens.HeaderTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(Dimens.spacing2))
                        Text(
                            text = "${detail.title} — Season $activeSeason (${seasonEpisodes.size} eps)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = EuthopiarGlassTokens.HeaderSubtitle.tabularNumbers()
                        )
                    }
                    Text(
                        text = "Done",
                        style = AppTypography.labelLarge.copy(
                            fontSize = 14.sp,
                            color = TextPrimary.copy(alpha = 0.88f)
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = dismissWithAnim)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                HorizontalDivider(
                    thickness = EuthopiarGlassTokens.HairlineWidth,
                    color = EuthopiarGlassTokens.HairlineDivider
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12)
                ) {
                    BatchDownloadControlsHeader(
                        availableSeasons = availableSeasons,
                        activeSeason = activeSeason,
                        selectedFilter = selectedFilter,
                        preferredQuality = preferredQuality,
                        preferSameProvider = preferSameProvider,
                        batchState = batchState,
                        reduceMotion = reduceMotion,
                        onSelectSeason = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            activeSeason = it
                        },
                        onSelectFilter = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedFilter = it
                        },
                        onSelectQuality = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            userSelectedQuality = it
                        },
                        onTogglePreferSameProvider = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            preferSameProvider = !preferSameProvider
                        },
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    HorizontalDivider(
                        thickness = EuthopiarGlassTokens.HairlineWidth,
                        color = EuthopiarGlassTokens.HairlineDivider
                    )

                    // Virtualized Episode Checklist with live download state
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                    ) {
                        items(
                            items = seasonEpisodes,
                            key = { "${it.seasonNumber}_${it.episodeNumber}_${it.id}" },
                            contentType = { "batch_ep_row" }
                        ) { ep ->
                            val playback = episodePlaybackMap[ep.seasonNumber to ep.episodeNumber]
                            val isWatched = BatchEpisodeDownloadPlanner.isEpisodeWatched(playback)
                            val downloadItem = BatchEpisodeDownloadPlanner.findEpisodeDownload(ep, downloadedLookup)
                            val isCompleted = downloadItem?.state == DownloadState.COMPLETED
                            val isActiveOrPaused = downloadItem != null && (
                                downloadItem.state == DownloadState.QUEUED ||
                                    downloadItem.state == DownloadState.DOWNLOADING ||
                                    downloadItem.state == DownloadState.PAUSED
                                )
                            val isSelected = selectedIds.contains(ep.id)

                            BatchEpisodeCheckRow(
                                episode = ep,
                                isSelected = isSelected,
                                isWatched = isWatched,
                                downloadItem = downloadItem,
                                enabled = !batchState.isRunning && !isCompleted && !isActiveOrPaused,
                                onToggle = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedFilter = BatchEpisodeFilter.CUSTOM
                                    selectedIds = if (isSelected) selectedIds - ep.id else selectedIds + ep.id
                                }
                            )
                            HorizontalDivider(
                                thickness = EuthopiarGlassTokens.HairlineWidth,
                                color = Color.White.copy(alpha = 0.08f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    BatchDownloadActionCta(
                        batchState = batchState,
                        selectedCount = selectedEpisodes.size,
                        reduceMotion = reduceMotion,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                            if (batchState.isRunning) {
                                onCancelBatchDownload()
                            } else {
                                onStartBatchDownload(selectedEpisodes, preferredQuality, preferSameProvider)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchDownloadControlsHeader(
    availableSeasons: List<Int>,
    activeSeason: Int,
    selectedFilter: BatchEpisodeFilter,
    preferredQuality: BatchPreferredQuality,
    preferSameProvider: Boolean,
    batchState: BatchDownloadState,
    reduceMotion: Boolean,
    onSelectSeason: (Int) -> Unit,
    onSelectFilter: (BatchEpisodeFilter) -> Unit,
    onSelectQuality: (BatchPreferredQuality) -> Unit,
    onTogglePreferSameProvider: () -> Unit,
) {
    val density = LocalDensity.current
    if (availableSeasons.size > 1) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(end = Dimens.spacing8)
        ) {
            items(availableSeasons) { season ->
                val isAct = season == activeSeason
                val tColor by animateColorAsState(
                    targetValue = if (isAct) TextPrimary else EuthopiarGlassTokens.TextWhite54,
                    animationSpec = if (reduceMotion) snap() else tween(160),
                    label = "seasonTabColor"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable(enabled = !batchState.isRunning, role = Role.Tab) {
                            onSelectSeason(season)
                        }
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = "Season $season",
                        style = AppTypography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            fontWeight = if (isAct) FontWeight.SemiBold else FontWeight.Medium,
                            color = tColor
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(if (isAct) 24.dp else 0.dp)
                            .height(2.dp)
                            .clip(ShapeFull)
                            .background(TextPrimary)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacing8))
    }

    val filterEntries = BatchEpisodeFilter.entries
    val selectedFilterIdx = filterEntries.indexOf(selectedFilter).coerceAtLeast(0)
    var segWidthPx by remember { mutableIntStateOf(0) }
    val indicatorOffsetPx by animateFloatAsState(
        targetValue = if (filterEntries.isNotEmpty()) {
            (segWidthPx.toFloat() / filterEntries.size.toFloat()) * selectedFilterIdx
        } else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.72f, stiffness = 320f),
        label = "batchFilterSlide"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .padding(3.dp)
            .onSizeChanged { segWidthPx = it.width }
    ) {
        if (segWidthPx > 0) {
            val pillW = with(density) { (segWidthPx.toFloat() / filterEntries.size.toFloat()).toDp() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(indicatorOffsetPx.roundToInt(), 0) }
                    .width(pillW)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(9.dp))
                    .background(TextPrimary)
            )
        }
        Row(modifier = Modifier.fillMaxSize()) {
            filterEntries.forEach { filter ->
                val isSel = selectedFilter == filter
                val labelCol by animateColorAsState(
                    targetValue = if (isSel) EuthopiarGlassTokens.TextDark else EuthopiarGlassTokens.TextWhite72,
                    animationSpec = if (reduceMotion) snap() else tween(140),
                    label = "filterLabelCol"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = !batchState.isRunning,
                            role = Role.Tab
                        ) {
                            onSelectFilter(filter)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = filter.label,
                        style = AppTypography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                            color = labelCol
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Quality",
            style = AppGlassTypography.sectionLabel.copy(fontSize = 12.sp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BatchPreferredQuality.entries.forEach { quality ->
                val isSel = preferredQuality == quality
                val qCol by animateColorAsState(
                    targetValue = if (isSel) TextPrimary else EuthopiarGlassTokens.TextWhite54,
                    animationSpec = if (reduceMotion) snap() else tween(140),
                    label = "qualityCol"
                )
                Text(
                    text = quality.label,
                    style = AppTypography.labelMedium.copy(
                        fontSize = 12.5.sp,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        color = qCol
                    ).tabularNumbers(),
                    modifier = Modifier
                        .clickable(enabled = !batchState.isRunning, role = Role.RadioButton) {
                            onSelectQuality(quality)
                        }
                        .padding(vertical = 6.dp)
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(Dimens.spacing8))
    HorizontalDivider(
        thickness = EuthopiarGlassTokens.HairlineWidth,
        color = EuthopiarGlassTokens.HairlineDivider
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .clickable(enabled = !batchState.isRunning, role = Role.Switch) {
                onTogglePreferSameProvider()
            }
            .padding(vertical = Dimens.spacing8),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Prefer same source",
                style = AppTypography.bodyLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = EuthopiarGlassTokens.TextWhite96
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Use matching provider across episodes",
                style = AppGlassTypography.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(Dimens.spacing12))
        MonochromeGlassSwitch(
            checked = preferSameProvider,
            enabled = !batchState.isRunning
        )
    }

    AnimatedVisibility(visible = batchState.isRunning || !batchState.statusMessage.isNullOrBlank()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.spacing8)
                .clip(ShapeS)
                .background(EuthopiarColors.SurfaceSubtle)
                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineDivider, ShapeS)
                .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            val progressText = if (batchState.isRunning) {
                val label = batchState.currentEpisodeLabel ?: "Preparing..."
                val queuedNote = if (batchState.enqueuedCount > 0) " (${batchState.enqueuedCount} queued)" else ""
                "Resolving $label (${batchState.processedCount}/${batchState.totalCount})$queuedNote"
            } else {
                batchState.statusMessage.orEmpty()
            }
            Text(
                text = progressText,
                style = AppTypography.bodySmall.copy(
                    fontWeight = FontWeight.Medium,
                    color = EuthopiarGlassTokens.TextWhite96
                ).tabularNumbers(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (batchState.isRunning && batchState.totalCount > 0) {
                LinearProgressIndicator(
                    progress = { (batchState.processedCount.toFloat() / batchState.totalCount.toFloat()).coerceIn(0.03f, 1f) },
                    color = TextPrimary,
                    trackColor = EuthopiarColors.SurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Dimens.spacing4)
                        .clip(ShapeFull)
                )
            }
        }
    }
}

@Composable
private fun BatchDownloadActionCta(
    batchState: BatchDownloadState,
    selectedCount: Int,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val ctaInteraction = remember { MutableInteractionSource() }
    val ctaPressed by ctaInteraction.collectIsPressedAsState()
    val ctaScale by animateFloatAsState(
        targetValue = if (ctaPressed && !reduceMotion) EuthopiarMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "batchCtaScale"
    )
    val canStart = !batchState.isRunning && selectedCount > 0
    val ctaContainer = when {
        batchState.isRunning -> EuthopiarColors.SurfaceSelected
        canStart -> TextPrimary
        else -> EuthopiarColors.SurfaceSelected
    }
    val ctaContentColor = if (canStart) EuthopiarGlassTokens.TextDark else TextPrimary

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(Dimens.buttonHeight)
            .graphicsLayer {
                scaleX = ctaScale
                scaleY = ctaScale
            }
            .clip(ShapeCard)
            .background(ctaContainer)
            .then(
                if (batchState.isRunning || !canStart) {
                    Modifier.border(
                        Dimens.HairlineWidth,
                        EuthopiarColors.HairlineBorder,
                        ShapeCard
                    )
                } else Modifier
            )
            .clickable(
                interactionSource = ctaInteraction,
                indication = null,
                enabled = batchState.isRunning || canStart,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            if (batchState.isRunning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.iconS),
                    color = TextPrimary,
                    strokeWidth = 2.dp
                )
                Text(
                    text = "Cancel Batch (${batchState.processedCount}/${batchState.totalCount})",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AppTypography.labelLarge.copy(color = TextPrimary).tabularNumbers()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.FileDownload,
                    contentDescription = null,
                    tint = ctaContentColor.copy(alpha = if (canStart) 1f else 0.55f),
                    modifier = Modifier.size(Dimens.iconM)
                )
                AnimatedContent(
                    targetState = if (selectedCount == 0) {
                        "Select episodes to download"
                    } else {
                        "Download $selectedCount ${if (selectedCount == 1) "Episode" else "Episodes"}"
                    },
                    transitionSpec = {
                        if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                        else fadeIn(tween(150)) togetherWith fadeOut(tween(100))
                    },
                    label = "batchCtaLabel"
                ) { ctaText ->
                    Text(
                        text = ctaText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AppTypography.labelLarge.copy(
                            color = ctaContentColor.copy(alpha = if (canStart) 1f else 0.55f)
                        ).tabularNumbers()
                    )
                }
            }
        }
    }
}

@Composable
private fun MonochromeGlassSwitch(
    checked: Boolean,
    enabled: Boolean
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) TextPrimary else EuthopiarColors.SurfaceSelected,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "switchTrack"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) Color.Black else EuthopiarColors.TextWhite88,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "switchThumb"
    )
    val thumbProgress by rememberGpuToggleProgress(checked)
    val knobInsetPx = with(density) { 3.dp.toPx() }
    val travelPx = with(density) { (Dimens.toggleWidth - Dimens.toggleKnobSize - 6.dp).toPx() }

    Box(
        modifier = Modifier
            .size(width = Dimens.toggleWidth, height = Dimens.toggleHeight)
            .clip(ShapeFull)
            .background(trackColor.copy(alpha = if (enabled) trackColor.alpha else trackColor.alpha * 0.5f))
            .border(Dimens.HairlineWidth, Color.White.copy(alpha = if (checked) 0.0f else 0.18f), ShapeFull),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = knobInsetPx + travelPx * thumbProgress
                }
                .size(Dimens.toggleKnobSize)
                .clip(ShapeFull)
                .background(thumbColor)
        )
    }
}

@Composable
private fun BatchOptionPill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val bgColor by animateColorAsState(
        targetValue = if (selected) TextPrimary else EuthopiarColors.SurfaceSubtle,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "pillBg"
    )
    val borderColor = if (selected) TextPrimary else EuthopiarColors.HairlineBorder
    val textColor = if (selected) EuthopiarGlassTokens.TextDark else EuthopiarGlassTokens.TextWhite82

    Box(
        modifier = Modifier
            .heightIn(min = Dimens.minTouchTarget)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.chipHeight)
                .clip(ShapeM)
                .background(bgColor)
                .border(Dimens.HairlineWidth, borderColor, ShapeM)
                .padding(horizontal = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppTypography.bodySmall.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = textColor.copy(alpha = if (enabled) 1f else 0.50f)
                ).tabularNumbers()
            )
        }
    }
}

@Composable
private fun BatchEpisodeCheckRow(
    episode: EpisodeItem,
    isSelected: Boolean,
    isWatched: Boolean,
    downloadItem: DownloadItem?,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val epCode = String.format(Locale.US, "E%02d", episode.episodeNumber)
    val state = downloadItem?.state
    val isCompleted = state == DownloadState.COMPLETED
    val isDownloading = state == DownloadState.DOWNLOADING || state == DownloadState.QUEUED
    val isPaused = state == DownloadState.PAUSED
    val isFailed = state == DownloadState.FAILED
    val pct = downloadItem?.progressPercentage?.toInt()?.coerceIn(0, 100) ?: 0

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(enabled = enabled, role = Role.Checkbox, onClick = onToggle)
            .padding(vertical = Dimens.spacing8, horizontal = Dimens.spacing4),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Leading status / checkbox glyph
        when {
            isCompleted -> {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(ShapeS)
                        .background(EuthopiarColors.SuccessSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DownloadDone,
                        contentDescription = "Downloaded",
                        tint = EuthopiarColors.Success,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            isDownloading -> {
                Box(
                    modifier = Modifier.size(22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (pct > 0) {
                        CircularProgressIndicator(
                            progress = { (pct / 100f).coerceIn(0.05f, 1f) },
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = TextPrimary,
                            trackColor = Color.White.copy(alpha = 0.18f),
                            strokeCap = StrokeCap.Round
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = TextPrimary,
                            trackColor = Color.White.copy(alpha = 0.18f)
                        )
                    }
                }
            }
            isPaused -> {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(ShapeS)
                        .background(EuthopiarColors.SurfacePressed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Pause,
                        contentDescription = "Paused",
                        tint = EuthopiarColors.TextWhite88,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            else -> {
                val checkScale by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0.90f,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = 420f),
                    label = "epCheckScale"
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = checkScale
                            scaleY = checkScale
                        }
                        .clip(CircleShape)
                        .background(if (isSelected) TextPrimary else Color.Transparent)
                        .border(
                            width = if (isSelected) 0.dp else Dimens.StrokeWidth,
                            color = if (isSelected) TextPrimary else EuthopiarColors.TextWhite38,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(Dimens.spacing12))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                Text(
                    text = epCode,
                    style = AppTypography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = if (isCompleted) EuthopiarColors.TextWhite45 else EuthopiarColors.TextWhite72
                    ).tabularNumbers()
                )
                Text(
                    text = episode.title.ifBlank { "Episode ${episode.episodeNumber}" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                    style = AppTypography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isCompleted) EuthopiarColors.TextWhite45 else EuthopiarGlassTokens.TextWhite96
                    )
                )
            }
        }

        Spacer(modifier = Modifier.width(Dimens.spacing8))

        when {
            isCompleted -> {
                Text(
                    text = "Downloaded",
                    maxLines = 1,
                    style = AppTypography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = EuthopiarColors.Success.copy(alpha = 0.85f)
                    )
                )
            }
            isDownloading -> {
                val statusLabel = when {
                    pct > 0 -> "$pct%"
                    !downloadItem?.speed.isNullOrBlank() -> downloadItem?.speed ?: "Starting..."
                    else -> "Starting..."
                }
                Text(
                    text = statusLabel,
                    maxLines = 1,
                    style = AppTypography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = EuthopiarColors.TextWhite88
                    ).tabularNumbers()
                )
            }
            isPaused -> {
                Text(
                    text = if (pct > 0) "Paused $pct%" else "Paused",
                    maxLines = 1,
                    style = AppTypography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = EuthopiarGlassTokens.TextWhite54
                    ).tabularNumbers()
                )
            }
            isFailed -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = EuthopiarColors.DestructiveText,
                        modifier = Modifier.size(Dimens.iconXS)
                    )
                    Text(
                        text = "Failed",
                        maxLines = 1,
                        style = AppTypography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            color = EuthopiarColors.DestructiveText
                        )
                    )
                }
            }
            isWatched -> {
                Text(
                    text = "Watched",
                    maxLines = 1,
                    style = AppTypography.labelSmall.copy(
                        fontWeight = FontWeight.Normal,
                        color = EuthopiarGlassTokens.TextWhite54
                    )
                )
            }
        }
    }
}
