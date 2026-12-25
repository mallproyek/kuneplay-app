package com.kuneplay.app.ui.library.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.kuneplay.app.R
import com.kuneplay.app.download.DownloadItem
import com.kuneplay.app.download.DownloadRepository
import com.kuneplay.app.download.DownloadState
import com.kuneplay.app.download.StorageStats
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.library.LibraryColors
import com.kuneplay.app.ui.library.LibraryDimens
import com.kuneplay.app.ui.library.LibraryTypography
import com.kuneplay.app.ui.library.components.LibraryGlassIconTile
import com.kuneplay.app.ui.library.components.LibraryGlassPill
import com.kuneplay.app.ui.library.components.LibraryHairlineDivider
import com.kuneplay.app.ui.library.components.LibraryProgressBar
import com.kuneplay.app.ui.library.components.SelectionIndicator
import com.kuneplay.app.ui.library.sanitizeTitle
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalNavigationLayout
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalWindowDimensions
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.gpuStaggeredEntrance
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberCenteredContentPadding
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import java.util.Locale

@Composable
fun DownloadsLedgerTab(
    downloads: List<DownloadItem>,
    storageStats: StorageStats?,
    isSelectionMode: Boolean,
    selectedIds: Set<String>,
    onToggleSelect: (String) -> Unit,
    onStartSelect: (String) -> Unit,
    onPlayDownload: (DownloadItem) -> Unit,
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onExploreClick: (() -> Unit)?,
    listState: LazyListState,
    onMediaClick: ((mediaId: String, isTv: Boolean, provider: String?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val expandedTvSeries = remember { mutableStateMapOf<String, Boolean>() }
    val revealedKeys = remember { mutableSetOf<Any>() }

    val activeDownloads = remember(downloads) {
        downloads.filter {
            it.state == DownloadState.DOWNLOADING ||
                it.state == DownloadState.QUEUED ||
                it.state == DownloadState.PAUSED ||
                it.state == DownloadState.FAILED
        }
    }

    val readyDownloads = remember(downloads) {
        downloads.filter { it.state == DownloadState.COMPLETED }
    }

    // Storage computations
    val completedBytes = readyDownloads.sumOf { it.bytesDownloaded.coerceAtLeast(it.totalBytes) }
    val activeBytes = activeDownloads.sumOf { it.bytesDownloaded }
    val completedBaseBytes = if (readyDownloads.isNotEmpty()) {
        maxOf(completedBytes, storageStats?.appUsedBytes ?: 0L)
    } else {
        0L
    }
    val totalAppBytes = completedBaseBytes + activeBytes
    val hasReliableStorage = storageStats != null && storageStats.totalBytes > 0L
    val freeBytes = if (hasReliableStorage) storageStats!!.freeBytes else 0L
    val totalDeviceBytes = if (hasReliableStorage) storageStats!!.totalBytes else 0L

    val downloadedFraction = if (totalDeviceBytes > 0L && completedBytes > 0L) {
        (completedBytes.toFloat() / totalDeviceBytes.toFloat()).coerceIn(0.005f, 1f)
    } else {
        0f
    }
    val inProgressFraction = if (totalDeviceBytes > 0L && activeBytes > 0L) {
        (activeBytes.toFloat() / totalDeviceBytes.toFloat()).coerceIn(0.005f, 1f)
    } else {
        0f
    }

    val appGb = totalAppBytes / (1024.0 * 1024.0 * 1024.0)
    val isUnderOneGb = appGb < 1.0 && totalAppBytes > 0
    val targetHeroNumber = if (isUnderOneGb) {
        (totalAppBytes / (1024.0 * 1024.0)).toFloat()
    } else {
        appGb.toFloat()
    }
    val heroUnit = if (isUnderOneGb) "MB" else "GB"

    val freeGb = (freeBytes / (1024.0 * 1024.0 * 1024.0)).toInt()
    val isStorageAlmostFull = hasReliableStorage && freeBytes in 0..(2L * 1024 * 1024 * 1024)

    var hasAnimatedHero by remember { mutableStateOf(false) }
    val heroNumberAnim = remember { Animatable(if (reduceMotion) targetHeroNumber else 0f) }

    LaunchedEffect(targetHeroNumber, reduceMotion) {
        if (reduceMotion) {
            heroNumberAnim.snapTo(targetHeroNumber)
        } else if (!hasAnimatedHero) {
            hasAnimatedHero = true
            heroNumberAnim.animateTo(
                targetValue = targetHeroNumber,
                animationSpec = tween(
                    durationMillis = Motion.DurationEnter,
                    easing = Motion.EaseOutQuint
                )
            )
        } else {
            heroNumberAnim.snapTo(targetHeroNumber)
        }
    }

    val readyMovies = remember(readyDownloads) {
        readyDownloads.filter { !it.isTvSeries && !it.mediaType.equals("tv", ignoreCase = true) }
    }

    val readyMovieGroups = remember(readyMovies) {
        readyMovies
            .groupBy { it.mediaId.ifBlank { it.title.substringBefore(": ") } }
            .map { (mediaId, dls) ->
                val first = dls.first()
                val titlePart = if (first.title.contains(": ")) first.title.substringBefore(": ") else first.title
                val poster = dls.firstNotNullOfOrNull { it.posterUrl } ?: dls.firstNotNullOfOrNull { it.backdropUrl }
                val totalBytes = dls.sumOf { it.bytesDownloaded.coerceAtLeast(it.totalBytes) }
                MovieGroup(
                    mediaId = mediaId,
                    movieTitle = sanitizeTitle(titlePart),
                    posterUrl = poster,
                    downloads = dls,
                    totalBytes = totalBytes,
                    provider = first.provider
                )
            }
    }
    val readyTvGroups = remember(readyDownloads) {
        readyDownloads
            .filter { it.isTvSeries || it.mediaType.equals("tv", ignoreCase = true) }
            .groupBy { it.mediaId.ifBlank { it.title.substringBefore(": ") } }
            .map { (mediaId, eps) ->
                val first = eps.first()
                val seriesTitle = sanitizeTitle(if (first.title.contains(": ")) first.title.substringBefore(": ") else first.title)
                val poster = eps.firstNotNullOfOrNull { it.posterUrl } ?: eps.firstNotNullOfOrNull { it.backdropUrl }
                val sortedEps = eps.sortedWith(compareBy({ it.seasonNumber ?: 1 }, { it.episodeNumber ?: 1 }))
                val totalBytes = eps.sumOf { it.bytesDownloaded.coerceAtLeast(it.totalBytes) }
                TvGroup(
                    mediaId = mediaId,
                    seriesTitle = seriesTitle,
                    posterUrl = poster,
                    episodes = sortedEps,
                    totalBytes = totalBytes,
                    provider = first.provider
                )
            }
    }

    val windowDimensions = LocalWindowDimensions.current
    val navLayout = LocalNavigationLayout.current
    LazyColumn(
        state = listState,
        contentPadding = rememberCenteredContentPadding(
            maxContentWidth = Dimens.maxWideContentWidth,
            baseStart = (windowDimensions.horizontalMargin - Dimens.spacing16).coerceAtLeast(0.dp),
            baseEnd = (windowDimensions.horizontalMargin - Dimens.spacing16).coerceAtLeast(0.dp),
            bottom = navLayout.recommendedBottomContentPadding
        ),
        modifier = modifier.fillMaxSize()
    ) {
        // 1. Storage Hero Section
        item(key = "storage_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing16)
            ) {
                Text(
                    text = stringResource(R.string.library_on_this_device),
                    style = LibraryTypography.sectionLabel11
                )

                Spacer(modifier = Modifier.height(Dimens.spacing4))

                val displayedNum = if (storageStats == null && totalAppBytes == 0L) {
                    "—"
                } else if (isUnderOneGb) {
                    heroNumberAnim.value.toInt().toString()
                } else {
                    String.format(Locale.US, "%.1f", heroNumberAnim.value)
                }

                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = displayedNum,
                        style = LibraryTypography.storageHeroNumeral64.tabularNumbers()
                    )
                    if (storageStats != null || totalAppBytes > 0L) {
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Text(
                            text = heroUnit,
                            style = LibraryTypography.storageHeroUnit18,
                            modifier = Modifier.padding(bottom = Dimens.spacing8)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.spacing12))

                // Dual-Tone Storage Meter rendered strictly on GPU layers (no layout Dp relayout)
                val animDownloaded by animateFloatAsState(
                    targetValue = downloadedFraction.coerceIn(0f, 1f),
                    animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                    label = "animDownloaded"
                )
                val animInProgress by animateFloatAsState(
                    targetValue = inProgressFraction.coerceIn(0f, 1f),
                    animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                    label = "animInProgress"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(LibraryDimens.progressBarHeight)
                        .clip(CircleShape)
                        .background(LibraryColors.ProgressTrack)
                ) {
                    val readyScale = animDownloaded.coerceIn(0f, 1f)
                    val totalScale = (readyScale + animInProgress.coerceIn(0f, 1f)).coerceIn(0f, 1f)

                    if (totalScale > readyScale) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .graphicsLayer {
                                    scaleX = totalScale
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .clip(CircleShape)
                                .background(LibraryColors.Crimson)
                        )
                    }
                    if (readyScale > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .graphicsLayer {
                                    scaleX = readyScale
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }
                                .clip(CircleShape)
                                .background(LibraryColors.ProgressFill)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.spacing8))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val readyCountText = if (readyDownloads.size == 1) {
                        stringResource(R.string.library_ready_one)
                    } else {
                        stringResource(R.string.library_ready_many, readyDownloads.size)
                    }
                    val leftLabel = if (activeDownloads.isNotEmpty()) {
                        stringResource(R.string.library_ready_with_downloading, readyCountText, activeDownloads.size)
                    } else {
                        readyCountText
                    }
                    Text(
                        text = leftLabel,
                        style = LibraryTypography.metadata11.tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (hasReliableStorage) {
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Text(
                            text = stringResource(R.string.library_gb_free, freeGb),
                            style = LibraryTypography.metadata11.tabularNumbers(),
                            maxLines = 1
                        )
                    }
                }

                // Calm glass storage warning if almost full
                if (isStorageAlmostFull) {
                    Spacer(modifier = Modifier.height(Dimens.spacing12))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ShapeM)
                            .background(EuthopiarColors.SurfaceSubtle)
                            .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeM)
                            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = EuthopiarColors.TextWhite72,
                            modifier = Modifier.size(Dimens.iconS)
                        )
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Text(
                            text = stringResource(R.string.library_storage_almost_full),
                            style = LibraryTypography.metadata11,
                            color = EuthopiarColors.TextWhite88,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 2. Downloading Section
        if (activeDownloads.isNotEmpty()) {
            item(key = "section_downloading_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LibraryHairlineDivider(modifier = Modifier.padding(horizontal = Dimens.spacing16))
                    Text(
                        text = stringResource(R.string.library_section_downloading),
                        style = LibraryTypography.sectionLabel11,
                        modifier = Modifier.padding(
                            start = Dimens.spacing16,
                            top = Dimens.spacing16,
                            bottom = Dimens.spacing8
                        )
                    )
                }
            }

            itemsIndexed(
                items = activeDownloads,
                key = { _, item -> "active_${item.id}" }
            ) { index, item ->
                StaggeredDownloadingRow(
                    index = index,
                    item = item,
                    isSelectionMode = isSelectionMode,
                    isSelected = item.id in selectedIds,
                    revealedKeys = revealedKeys,
                    onLongClick = { onStartSelect(item.id) },
                    onRowClick = {
                        if (isSelectionMode) {
                            onToggleSelect(item.id)
                        } else {
                            onMediaClick?.invoke(item.mediaId, item.isTvSeries, item.provider)
                        }
                    },
                    onTogglePauseResume = {
                        if (item.state == DownloadState.PAUSED || item.state == DownloadState.FAILED) {
                            onResumeDownload(item.id)
                        } else {
                            onPauseDownload(item.id)
                        }
                    },
                    hazeState = hazeState
                )
            }
        }

        // 3. Ready to watch section
        item(key = "section_ready_to_watch_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                LibraryHairlineDivider(modifier = Modifier.padding(horizontal = Dimens.spacing16))
                Text(
                    text = stringResource(R.string.library_section_ready_to_watch),
                    style = LibraryTypography.sectionLabel11,
                    modifier = Modifier.padding(
                        start = Dimens.spacing16,
                        top = Dimens.spacing16,
                        bottom = Dimens.spacing8
                    )
                )
            }
        }

        if (readyDownloads.isEmpty()) {
            item(key = "ready_empty_state") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.spacing48, horizontal = Dimens.spacing24),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LibraryGlassIconTile(
                        icon = Icons.Outlined.Download,
                        contentDescription = null,
                        size = Dimens.spacing48,
                        radius = 16.dp,
                        iconSize = Dimens.iconL,
                        hazeState = hazeState
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing16))

                    Text(
                        text = stringResource(R.string.library_downloads_empty_title),
                        style = LibraryTypography.title15,
                        color = LibraryColors.TextWhite
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing8))

                    Text(
                        text = stringResource(R.string.library_downloads_empty_subtitle),
                        style = LibraryTypography.metadata11,
                        color = EuthopiarColors.TextWhite54,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = Dimens.spacing20)
                    )

                    if (onExploreClick != null) {
                        Spacer(modifier = Modifier.height(Dimens.spacing20))
                        LibraryGlassPill(
                            text = stringResource(R.string.library_browse_titles),
                            onClick = onExploreClick,
                            hazeState = hazeState
                        )
                    }
                }
            }
        } else {
            if (readyMovieGroups.isNotEmpty()) {
                readyMovieGroups.forEach { group ->
                    item(key = "movie_group_${group.mediaId}") {
                        MovieHeaderRow(
                            group = group,
                            isSelectionMode = isSelectionMode,
                            allSelected = group.downloads.all { it.id in selectedIds },
                            onToggleGroupSelect = {
                                val allSel = group.downloads.all { it.id in selectedIds }
                                group.downloads.forEach { dl ->
                                    if (allSel) {
                                        if (dl.id in selectedIds) onToggleSelect(dl.id)
                                    } else {
                                        if (dl.id !in selectedIds) onToggleSelect(dl.id)
                                    }
                                }
                            },
                            onMovieClick = {
                                onMediaClick?.invoke(group.mediaId, false, group.provider)
                            }
                        )
                    }

                    itemsIndexed(
                        items = group.downloads,
                        key = { _, dl -> "movie_dl_${dl.id}" }
                    ) { _, dl ->
                        NestedMovieDownloadRow(
                            item = dl,
                            isSelectionMode = isSelectionMode,
                            isSelected = dl.id in selectedIds,
                            onToggleSelect = { onToggleSelect(dl.id) },
                            onLongClick = { onStartSelect(dl.id) },
                            onPlay = { onPlayDownload(dl) }
                        )
                    }
                }
            }

            if (readyTvGroups.isNotEmpty()) {
                readyTvGroups.forEach { group ->
                    val isExpanded = expandedTvSeries[group.mediaId] ?: true
                    item(key = "tv_series_group_${group.mediaId}") {
                        TvSeriesHeaderRow(
                            group = group,
                            isSelectionMode = isSelectionMode,
                            allSelected = group.episodes.all { it.id in selectedIds },
                            isExpanded = isExpanded,
                            onToggleGroupSelect = {
                                val allSel = group.episodes.all { it.id in selectedIds }
                                group.episodes.forEach { ep ->
                                    if (allSel) {
                                        if (ep.id in selectedIds) onToggleSelect(ep.id)
                                    } else {
                                        if (ep.id !in selectedIds) onToggleSelect(ep.id)
                                    }
                                }
                            },
                            onToggleExpand = {
                                expandedTvSeries[group.mediaId] = !isExpanded
                            },
                            onSeriesDetailsClick = if (onMediaClick != null) {
                                { onMediaClick.invoke(group.mediaId, true, group.provider) }
                            } else null
                        )
                    }

                    if (isExpanded) {
                        itemsIndexed(
                            items = group.episodes,
                            key = { _, ep -> "tv_ep_${ep.id}" }
                        ) { _, ep ->
                            NestedEpisodeRow(
                                item = ep,
                                isSelectionMode = isSelectionMode,
                                isSelected = ep.id in selectedIds,
                                onToggleSelect = { onToggleSelect(ep.id) },
                                onLongClick = { onStartSelect(ep.id) },
                                onPlay = { onPlayDownload(ep) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaggeredDownloadingRow(
    index: Int,
    item: DownloadItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    revealedKeys: MutableSet<Any>,
    onLongClick: () -> Unit,
    onRowClick: () -> Unit,
    onTogglePauseResume: () -> Unit,
    hazeState: HazeState? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val actionLabel = when (item.state) {
        DownloadState.PAUSED -> stringResource(R.string.details_resume)
        DownloadState.FAILED -> stringResource(R.string.action_retry)
        else -> stringResource(R.string.library_action_pause)
    }

    val statusText = when (item.state) {
        DownloadState.DOWNLOADING -> {
            val pct = item.progressPercentage.toInt()
            val quality = item.qualityLabel.substringBefore(" ").ifBlank { "1080p" }
            val speedPart = if (!item.speed.isNullOrBlank()) " · ${item.speed}" else ""
            val sizePart = if (item.bytesDownloaded > 0L) {
                val dlStr = DownloadRepository.formatBytes(item.bytesDownloaded)
                val totalStr = if (item.totalBytes > 0L) " / ${DownloadRepository.formatBytes(item.totalBytes)}" else ""
                " · $dlStr$totalStr"
            } else ""
            "$pct%$sizePart · $quality$speedPart"
        }
        DownloadState.QUEUED -> {
            val pct = item.progressPercentage.toInt()
            if (pct > 0) stringResource(R.string.library_status_queued_pct, pct) else stringResource(R.string.library_status_queued)
        }
        DownloadState.PAUSED -> {
            val pct = item.progressPercentage.toInt()
            val sizePart = if (item.bytesDownloaded > 0L) {
                val dlStr = DownloadRepository.formatBytes(item.bytesDownloaded)
                val totalStr = if (item.totalBytes > 0L) " / ${DownloadRepository.formatBytes(item.totalBytes)}" else ""
                " · $dlStr$totalStr"
            } else ""
            val reason = item.failureReason?.takeIf { it.isNotBlank() } ?: stringResource(R.string.library_status_paused)
            "$reason · $pct%$sizePart"
        }
        DownloadState.FAILED -> {
            val reason = item.failureReason?.takeIf { it.isNotBlank() }
            if (reason != null) stringResource(R.string.library_status_failed_reason, reason) else stringResource(R.string.library_status_failed)
        }
        else -> stringResource(R.string.library_status_ready)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .gpuStaggeredEntrance(
                key = "dl_active_${item.id}",
                index = index,
                revealedKeys = revealedKeys
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                        onClick = onRowClick,
                        onLongClick = onLongClick
                    )
                    .padding(vertical = Dimens.spacing4),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVisibility(
                    visible = isSelectionMode,
                    enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationExit)),
                    exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit))
                ) {
                    Row {
                        SelectionIndicator(isSelected = isSelected)
                        Spacer(modifier = Modifier.width(Dimens.spacing12))
                    }
                }

                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 56.dp)
                        .clip(ShapeS)
                        .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeS)
                        .background(LibraryColors.Surface)
                ) {
                    val posterUrl = item.posterUrl ?: item.backdropUrl
                    if (!posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = posterUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.width(Dimens.spacing12))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = sanitizeTitle(item.title),
                        style = LibraryTypography.title15,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing4))

                    Text(
                        text = statusText,
                        style = LibraryTypography.metadata11.tabularNumbers(),
                        maxLines = if (item.state == DownloadState.FAILED) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing8))

                    LibraryProgressBar(
                        progress = (item.progressPercentage / 100f).coerceIn(0f, 1f),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            LibraryGlassPill(
                text = actionLabel,
                onClick = onTogglePauseResume,
                hazeState = null
            )
        }

        LibraryHairlineDivider(
            modifier = Modifier.padding(start = 68.dp, end = Dimens.spacing16)
        )
    }
}

private data class MovieGroup(
    val mediaId: String,
    val movieTitle: String,
    val posterUrl: String?,
    val downloads: List<DownloadItem>,
    val totalBytes: Long,
    val provider: String?
)

private data class TvGroup(
    val mediaId: String,
    val seriesTitle: String,
    val posterUrl: String?,
    val episodes: List<DownloadItem>,
    val totalBytes: Long,
    val provider: String?
)

@Composable
private fun TvSeriesHeaderRow(
    group: TvGroup,
    isSelectionMode: Boolean,
    allSelected: Boolean,
    isExpanded: Boolean,
    onToggleGroupSelect: () -> Unit,
    onToggleExpand: () -> Unit,
    onSeriesDetailsClick: (() -> Unit)? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val totalGb = group.totalBytes / (1024.0 * 1024.0 * 1024.0)
    val totalSizeText = if (totalGb < 1.0) {
        val mb = (group.totalBytes / (1024 * 1024)).coerceAtLeast(1)
        "$mb MB"
    } else {
        String.format(Locale.US, "%.1f GB", totalGb)
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "chevronRotation"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    role = Role.Button,
                    onClick = {
                        if (isSelectionMode) onToggleGroupSelect() else onToggleExpand()
                    }
                )
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                SelectionIndicator(isSelected = allSelected)
                Spacer(modifier = Modifier.width(Dimens.spacing12))
            }

            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 56.dp)
                    .clip(ShapeS)
                    .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeS)
                    .background(LibraryColors.Surface)
            ) {
                if (!group.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = group.posterUrl,
                        contentDescription = group.seriesTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.seriesTitle,
                    style = LibraryTypography.title15,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                val epCountText = if (group.episodes.size == 1) {
                    stringResource(R.string.library_episodes_one)
                } else {
                    stringResource(R.string.library_episodes_many, group.episodes.size)
                }
                Text(
                    text = "$epCountText · $totalSizeText",
                    style = LibraryTypography.metadata11.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing8))

            if (!isSelectionMode && onSeriesDetailsClick != null) {
                val viewSeriesDesc = stringResource(R.string.library_view_series_details)
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClickLabel = viewSeriesDesc,
                            onClick = onSeriesDetailsClick
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.OpenInNew,
                        contentDescription = viewSeriesDesc,
                        tint = EuthopiarColors.TextWhite54,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                }
            }

            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = stringResource(
                    if (isExpanded) R.string.library_collapse_episodes else R.string.library_expand_episodes
                ),
                tint = EuthopiarColors.TextWhite72,
                modifier = Modifier
                    .size(Dimens.iconL)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }

        LibraryHairlineDivider(
            modifier = Modifier.padding(start = 68.dp, end = Dimens.spacing16)
        )
    }
}

@Composable
private fun NestedEpisodeRow(
    item: DownloadItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val episodeFallbackTitle = stringResource(R.string.library_episode_number, item.episodeNumber ?: 1)
    val cleanEpisodeTitle = remember(item, episodeFallbackTitle) {
        val s = item.seasonNumber ?: 1
        val e = item.episodeNumber ?: 1
        val titlePart = if (item.title.contains(": ")) {
            item.title.substringAfter(": ")
        } else {
            item.subtitle ?: episodeFallbackTitle
        }
        "S$s:E$e · ${sanitizeTitle(titlePart)}"
    }

    val bytes = item.bytesDownloaded.coerceAtLeast(item.totalBytes)
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    val isMb = gb < 1.0
    val sizeText = if (isMb) {
        val mb = (bytes / (1024 * 1024)).coerceAtLeast(1)
        "$mb MB"
    } else {
        String.format(Locale.US, "%.1f GB", gb)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    onClick = {
                        if (isSelectionMode) onToggleSelect() else onPlay()
                    },
                    onLongClick = onLongClick
                )
                .padding(start = Dimens.spacing32, end = Dimens.spacing16, top = Dimens.spacing8, bottom = Dimens.spacing8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationExit)),
                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit))
            ) {
                Row {
                    SelectionIndicator(isSelected = isSelected)
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                }
            }

            val playLabel = stringResource(R.string.details_play)
            Box(
                modifier = Modifier
                    .size(Dimens.minTouchTarget)
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClickLabel = playLabel,
                        onClick = onPlay
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.spacing32)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.Play,
                        contentDescription = playLabel,
                        tint = EuthopiarColors.TextDark,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = cleanEpisodeTitle,
                    style = LibraryTypography.title14.tabularNumbers(),
                    color = LibraryColors.TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing2))
                val quality = item.qualityLabel.substringBefore(" ").ifBlank { "1080p" }
                val offlineLabel = stringResource(R.string.library_offline)
                Text(
                    text = "$quality · $offlineLabel",
                    style = LibraryTypography.metadata11.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Text(
                text = sizeText,
                style = LibraryTypography.metadata11.tabularNumbers(),
                maxLines = 1
            )
        }

        LibraryHairlineDivider(
            modifier = Modifier.padding(start = Dimens.spacing72, end = Dimens.spacing16)
        )
    }
}

@Composable
private fun MovieHeaderRow(
    group: MovieGroup,
    isSelectionMode: Boolean,
    allSelected: Boolean,
    onToggleGroupSelect: () -> Unit,
    onMovieClick: () -> Unit
) {
    val totalGb = group.totalBytes / (1024.0 * 1024.0 * 1024.0)
    val totalSizeText = if (totalGb < 1.0) {
        val mb = (group.totalBytes / (1024 * 1024)).coerceAtLeast(1)
        "$mb MB"
    } else {
        String.format(Locale.US, "%.1f GB", totalGb)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    role = Role.Button,
                    onClick = {
                        if (isSelectionMode) onToggleGroupSelect() else onMovieClick()
                    }
                )
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                SelectionIndicator(isSelected = allSelected)
                Spacer(modifier = Modifier.width(Dimens.spacing12))
            }

            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 56.dp)
                    .clip(ShapeS)
                    .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeS)
                    .background(LibraryColors.Surface)
            ) {
                if (!group.posterUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = group.posterUrl,
                        contentDescription = group.movieTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.movieTitle,
                    style = LibraryTypography.title15,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                val dlCountText = if (group.downloads.size == 1) {
                    stringResource(R.string.library_files_one)
                } else {
                    stringResource(R.string.library_files_many, group.downloads.size)
                }
                Text(
                    text = "$dlCountText · $totalSizeText",
                    style = LibraryTypography.metadata11.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        LibraryHairlineDivider(
            modifier = Modifier.padding(start = 68.dp, end = Dimens.spacing16)
        )
    }
}

@Composable
private fun NestedMovieDownloadRow(
    item: DownloadItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val bytes = item.bytesDownloaded.coerceAtLeast(item.totalBytes)
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    val isMb = gb < 1.0
    val sizeText = if (isMb) {
        val mb = (bytes / (1024 * 1024)).coerceAtLeast(1)
        "$mb MB"
    } else {
        String.format(Locale.US, "%.1f GB", gb)
    }

    val quality = item.qualityLabel.substringBefore(" ").ifBlank { "1080p" }
    val displaySubtitle = buildString {
        append(quality)
        if (!item.provider.isNullOrBlank()) {
            append(" · ${item.provider}")
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    onClick = {
                        if (isSelectionMode) onToggleSelect() else onPlay()
                    },
                    onLongClick = onLongClick
                )
                .padding(start = Dimens.spacing32, end = Dimens.spacing16, top = Dimens.spacing8, bottom = Dimens.spacing8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationExit)),
                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit))
            ) {
                Row {
                    SelectionIndicator(isSelected = isSelected)
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                }
            }

            val moviePlayLabel = stringResource(R.string.details_play)
            Box(
                modifier = Modifier
                    .size(Dimens.minTouchTarget)
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClickLabel = moviePlayLabel,
                        onClick = onPlay
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.spacing32)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.Play,
                        contentDescription = moviePlayLabel,
                        tint = EuthopiarColors.TextDark,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sanitizeTitle(item.title),
                    style = LibraryTypography.title14,
                    color = LibraryColors.TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing2))
                val offlineText = stringResource(R.string.library_offline)
                Text(
                    text = "$displaySubtitle · $offlineText",
                    style = LibraryTypography.metadata11.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Text(
                text = sizeText,
                style = LibraryTypography.metadata11.tabularNumbers(),
                maxLines = 1
            )
        }

        LibraryHairlineDivider(
            modifier = Modifier.padding(start = Dimens.spacing72, end = Dimens.spacing16)
        )
    }
}
