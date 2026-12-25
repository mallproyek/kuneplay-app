package com.kuneplay.app.ui.library.tabs

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.components.AnchoredInWindowGlassPopup
import coil3.compose.AsyncImage
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.repository.Playlist
import com.kuneplay.app.data.repository.PlaylistItem
import com.kuneplay.app.ui.components.EuthopiarGlassDialog
import com.kuneplay.app.ui.components.EuthopiarStickyHeaderBar
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.library.LibraryColors
import com.kuneplay.app.ui.library.LibraryTypography
import com.kuneplay.app.ui.library.components.LibraryGlassBackButton
import com.kuneplay.app.ui.library.components.LibraryGlassIconTile
import com.kuneplay.app.ui.library.components.LibraryGlassOverflowButton
import com.kuneplay.app.ui.library.components.LibraryGlassPill
import com.kuneplay.app.ui.library.components.LibraryHairlineDivider
import com.kuneplay.app.ui.library.components.LibraryProgressBar
import com.kuneplay.app.ui.library.components.PlaylistMosaic
import com.kuneplay.app.ui.library.sanitizeTitle
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarHeaderTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LiquidBackdropController
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalNavigationLayout
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.LocalWindowDimensions
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.animateHeaderVisibilityProgress
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.gpuStaggeredEntrance
import com.kuneplay.app.ui.theme.headerMotionGraphics
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.liquidBackdropSource
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberActiveScreenLiquidBackdropController
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@Composable
fun PlaylistDetailView(
    playlist: Playlist,
    historyMap: Map<String, PlaybackHistoryEntity>,
    onBack: () -> Unit,
    onResumeAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onPlayItem: (PlaylistItem, PlaybackHistoryEntity?) -> Unit,
    onDeletePlaylist: ((String) -> Unit)? = null,
    onRemoveItem: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    liquidBackdropController: LiquidBackdropController? = null
) {
    BackHandler(onBack = onBack)

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var itemToRemove by remember { mutableStateOf<PlaylistItem?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val revealedKeys = remember(playlist.id) { mutableSetOf<Any>() }

    if (showDeleteConfirm) {
        EuthopiarGlassDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = "Delete Playlist?",
            message = "Are you sure you want to delete \"${sanitizeTitle(playlist.title)}\"? This action cannot be undone.",
            confirmText = "Delete",
            dismissText = "Cancel",
            icon = Icons.Outlined.DeleteOutline,
            isDestructive = true,
            hazeState = hazeState,
            onConfirm = {
                showDeleteConfirm = false
                onDeletePlaylist?.invoke(playlist.id)
                onBack()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    if (itemToRemove != null) {
        val targetItem = itemToRemove!!
        EuthopiarGlassDialog(
            onDismissRequest = { itemToRemove = null },
            title = "Remove from Playlist?",
            message = "Remove \"${sanitizeTitle(targetItem.title)}\" from this playlist?",
            confirmText = "Remove",
            dismissText = "Cancel",
            icon = Icons.Outlined.DeleteOutline,
            isDestructive = true,
            hazeState = hazeState,
            onConfirm = {
                val key = targetItem.uniqueKey
                itemToRemove = null
                onRemoveItem?.invoke(key)
            },
            onDismiss = { itemToRemove = null }
        )
    }

    val posters = remember(playlist.items) {
        playlist.items.mapNotNull { it.backdropUrl ?: it.posterUrl }.take(4)
    }

    val totalRemainingMinutes = remember(playlist.items, historyMap) {
        var totalMinutes = 0
        for (item in playlist.items) {
            val history = historyMap[item.mediaId]
            if (history != null) {
                if (!history.isCompleted) {
                    val defaultDurationMs = if (item.isTvSeries) 50L * 60000L else ((item.durationMinutes?.toLong() ?: 110L) * 60000L)
                    val effectiveDurationMs = if (history.durationMs > 0L) history.durationMs else defaultDurationMs
                    val remainingMs = (effectiveDurationMs - history.currentPositionMs).coerceAtLeast(0L)
                    val minutes = (remainingMs / 60000).toInt()
                    totalMinutes += minutes
                }
            } else {
                val fullMinutes = if (item.isTvSeries) 50 else (item.durationMinutes ?: 110)
                totalMinutes += fullMinutes
            }
        }
        totalMinutes
    }

    val formattedRemainingTime = remember(totalRemainingMinutes) {
        if (totalRemainingMinutes >= 60) {
            val h = totalRemainingMinutes / 60
            val m = totalRemainingMinutes % 60
            if (m > 0) "${h}h ${m}m left" else "${h}h left"
        } else {
            "${totalRemainingMinutes}m left"
        }
    }

    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val glassStyle = LocalGlassStyle.current
    val playlistHazeState = rememberHazeState()
    val resolvedBackdropController = rememberActiveScreenLiquidBackdropController(
        sharedOverride = liquidBackdropController
    )
    val pageBg = if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background
    val listState = rememberLazyListState()
    val scrollOffsetPx by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1000f else listState.firstVisibleItemScrollOffset.toFloat()
        }
    }
    val headerScrollFraction by remember {
        derivedStateOf {
            EuthopiarHeaderTokens.scrollRevealFraction(
                scrollOffsetPx = scrollOffsetPx,
                distancePx = with(density) { EuthopiarHeaderTokens.ScrollTransitionDistance.toPx() }
            )
        }
    }
    val isScrolled by remember {
        derivedStateOf {
            headerScrollFraction > 0.55f
        }
    }
    val titleVisibilityProgress = animateHeaderVisibilityProgress(
        visible = isScrolled,
        glassStyle = glassStyle,
        reduceMotion = reduceMotion
    )

    val windowDimensions = LocalWindowDimensions.current
    val navLayout = LocalNavigationLayout.current

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = playlistHazeState)
                .liquidBackdropSource(resolvedBackdropController, active = resolvedBackdropController != null)
                .background(pageBg)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = navLayout.recommendedBottomContentPadding)
            ) {
            // 1. Full-width Hero Collage header
            item(key = "playlist_hero_mosaic") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (windowDimensions.isCompactHeight) 116.dp else 156.dp)
                ) {
                    PlaylistMosaic(
                        posters = posters,
                        cornerRadius = 0.dp,
                        overlayAlpha = 0.75f,
                        modifier = Modifier.fillMaxSize()
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.spacing72)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        pageBg
                                    )
                                )
                            )
                    )
                }
            }

            // 2. Headline Block & Action Row
            item(key = "playlist_caption") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .adaptiveHorizontalSafePadding(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = Dimens.maxWideContentWidth)
                            .fillMaxWidth()
                            .padding(horizontal = windowDimensions.horizontalMargin, vertical = Dimens.spacing12)
                    ) {
                        Text(
                            text = sanitizeTitle(playlist.title),
                            style = LibraryTypography.pageHeadline,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing8))

                        val countText = "${playlist.items.size} title${if (playlist.items.size != 1) "s" else ""}"
                        val metaLine = if (playlist.items.isNotEmpty()) "$countText · $formattedRemainingTime" else countText
                        Text(
                            text = metaLine,
                            style = LibraryTypography.metadata11.tabularNumbers(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (playlist.items.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(Dimens.spacing16))

                            val allCompleted = remember(playlist.items, historyMap) {
                                playlist.items.all { item ->
                                    historyMap[item.mediaId]?.isCompleted == true
                                }
                            }
                            val resumePillLabel = if (allCompleted) "Replay all" else "Resume all"

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LibraryGlassPill(
                                    text = resumePillLabel,
                                    icon = LucideIcons.Play,
                                    isPrimary = true,
                                    onClick = onResumeAll,
                                    hazeState = null
                                )

                                LibraryGlassPill(
                                    text = "Download all",
                                    icon = Icons.Outlined.Download,
                                    isPrimary = false,
                                    onClick = onDownloadAll,
                                    hazeState = null
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing16))
                        LibraryHairlineDivider()
                    }
                }
            }

            // 3. Empty state or Continuity Rows
            if (playlist.items.isEmpty()) {
                item(key = "playlist_empty_state") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Dimens.spacing48, horizontal = Dimens.spacing24),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LibraryGlassIconTile(
                            icon = Icons.Outlined.VideoLibrary,
                            contentDescription = null,
                            size = Dimens.spacing48,
                            radius = 16.dp,
                            iconSize = Dimens.iconL,
                            hazeState = null
                        )
                        Spacer(modifier = Modifier.height(Dimens.spacing16))
                        Text(
                            text = "This playlist is empty",
                            style = LibraryTypography.title15,
                            color = LibraryColors.TextWhite
                        )
                        Spacer(modifier = Modifier.height(Dimens.spacing8))
                        Text(
                            text = "Add movies or series from any details screen.",
                            style = LibraryTypography.metadata11,
                            color = EuthopiarColors.TextWhite54,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = playlist.items,
                    key = { _, item -> "detail_item_${item.uniqueKey}" }
                ) { index, item ->
                    val history = historyMap[item.mediaId]
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .adaptiveHorizontalSafePadding(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = Dimens.maxWideContentWidth)
                                .fillMaxWidth()
                        ) {
                            StaggeredPlaylistRow(
                                index = index,
                                item = item,
                                history = history,
                                revealedKeys = revealedKeys,
                                onClick = { onPlayItem(item, history) },
                                onLongClick = if (!playlist.isSystem && onRemoveItem != null) {
                                    { itemToRemove = item }
                                } else null
                            )
                        }
                    }
                }
            }
        }
        }

        // Pinned Sticky Header matching Home Header frosted/liquid tokens & appear/disappear physics
        EuthopiarStickyHeaderBar(
            modifier = Modifier.align(Alignment.TopCenter),
            visible = true,
            glassFraction = { headerScrollFraction },
            hazeState = playlistHazeState,
            liquidBackdropController = resolvedBackdropController,
            showArtworkScrim = true,
            horizontalBasePadding = Dimens.spacing12
        ) { isFloatingOverArtwork ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LibraryGlassBackButton(
                    onClick = onBack,
                    hazeState = playlistHazeState,
                    floatingOverArtwork = isFloatingOverArtwork
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = Dimens.spacing12)
                        .headerMotionGraphics(
                            progress = titleVisibilityProgress,
                            isAppearing = isScrolled,
                            glassStyle = glassStyle,
                            reduceMotion = reduceMotion
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isScrolled || titleVisibilityProgress > 0.01f) {
                        Text(
                            text = sanitizeTitle(playlist.title),
                            style = LibraryTypography.title15,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                if (!playlist.isSystem && onDeletePlaylist != null) {
                    var overflowBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
                    Box(modifier = Modifier.onGloballyPositioned { overflowBounds = it.boundsInRoot() }) {
                        LibraryGlassOverflowButton(
                            onClick = { showOverflowMenu = true },
                            hazeState = playlistHazeState,
                            floatingOverArtwork = isFloatingOverArtwork
                        )

                        val density = LocalDensity.current
                        AnchoredInWindowGlassPopup(
                            overlayKey = "playlist_overflow_menu",
                            visible = showOverflowMenu,
                            triggerBoundsInRoot = overflowBounds,
                            alignment = Alignment.TopEnd,
                            verticalOffsetPx = with(density) { Dimens.minTouchTarget.roundToPx() },
                            onDismissRequest = { showOverflowMenu = false }
                        ) { inWindowHaze ->
                            Row(
                                modifier = Modifier
                                    .widthIn(min = 180.dp)
                                    .euthopiarGlassCard(
                                        shape = ShapeM,
                                        hazeState = inWindowHaze ?: playlistHazeState,
                                        isAmoled = isAmoled,
                                        useSpecularBrush = true
                                    )
                                    .pressable(
                                        scaleDown = 0.98f,
                                        role = Role.Button,
                                        onClickLabel = "Delete playlist",
                                        onClick = {
                                            showOverflowMenu = false
                                            showDeleteConfirm = true
                                        }
                                    )
                                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = EuthopiarColors.DestructiveText,
                                    modifier = Modifier.size(Dimens.iconM)
                                )
                                Text(
                                    text = "Delete playlist",
                                    style = LibraryTypography.metadata11.copy(
                                        fontSize = 13.sp,
                                        color = EuthopiarColors.DestructiveText
                                    )
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.size(Dimens.minTouchTarget))
                }
            }
        }
    }
}

/**
 * Editorial playlist row with GPU-only entrance, tabular remaining time, and 68dp+ touch row.
 */
@Composable
private fun StaggeredPlaylistRow(
    index: Int,
    item: PlaylistItem,
    history: PlaybackHistoryEntity?,
    revealedKeys: MutableSet<Any>,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val defaultDurationMs = if (item.isTvSeries) 50L * 60000L else ((item.durationMinutes?.toLong() ?: 110L) * 60000L)
    val effectiveDurationMs = if (history != null && history.durationMs > 0L) history.durationMs else defaultDurationMs

    val progress = if (history != null && effectiveDurationMs > 0L) {
        (history.currentPositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val hasProgress = history != null && !history.isCompleted && (history.currentPositionMs > 5000L || progress > 0.02f)

    val remainingString = if (history != null && !history.isCompleted) {
        val remMs = (effectiveDurationMs - history.currentPositionMs).coerceAtLeast(0L)
        val remM = (remMs / 60000).toInt().coerceAtLeast(1)
        if (hasProgress) "${remM}m left" else "${remM}m"
    } else if (history?.isCompleted == true) {
        "Finished"
    } else {
        val fullM = if (item.isTvSeries) 50 else (item.durationMinutes ?: 110)
        "${fullM}m"
    }

    val sublineText = when {
        hasProgress && item.isTvSeries -> {
            val s = history?.seasonNumber ?: 1
            val e = history?.episodeNumber ?: 1
            "Continue · S$s E$e"
        }
        hasProgress -> "Continue"
        history?.isCompleted == true -> "Completed"
        else -> "Not started"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .gpuStaggeredEntrance(
                key = "pl_row_${item.uniqueKey}",
                index = index,
                revealedKeys = revealedKeys
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    role = Role.Button,
                    onLongClick = onLongClick,
                    onClick = onClick
                )
                .padding(horizontal = Dimens.spacing16),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
                    text = sublineText,
                    style = LibraryTypography.metadata11.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(Dimens.spacing4))
                LibraryProgressBar(
                    progress = if (hasProgress) progress else 0f,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Text(
                text = remainingString,
                style = LibraryTypography.metadata11.tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        LibraryHairlineDivider(
            modifier = Modifier.padding(start = 68.dp, end = Dimens.spacing16)
        )
    }
}
