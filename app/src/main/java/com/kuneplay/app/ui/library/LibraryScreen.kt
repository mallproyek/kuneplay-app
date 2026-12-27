package com.kuneplay.app.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kuneplay.app.R
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.data.repository.Playlist
import com.kuneplay.app.download.DownloadItem
import com.kuneplay.app.download.DownloadState
import com.kuneplay.app.download.StorageStats
import com.kuneplay.app.ui.components.EuthopiarDialogMultiItemRow
import com.kuneplay.app.ui.components.EuthopiarDialogSingleItemRow
import com.kuneplay.app.ui.components.EuthopiarGlassDialog
import com.kuneplay.app.ui.components.LocalSnackbarController
import com.kuneplay.app.ui.library.components.CreatePlaylistDialog
import com.kuneplay.app.ui.library.components.LibraryAmbientHazeBackground
import com.kuneplay.app.ui.library.components.LibraryGlassPill
import com.kuneplay.app.ui.library.components.LibraryHairlineDivider
import com.kuneplay.app.ui.library.components.libraryGlassSurface
import com.kuneplay.app.ui.library.tabs.DownloadsLedgerTab
import com.kuneplay.app.ui.library.tabs.PlaylistDetailView
import com.kuneplay.app.ui.library.tabs.PlaylistsTab
import com.kuneplay.app.ui.library.tabs.SavedWallTab
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.LocalHapticFeedbackEnabled
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalWindowDimensions
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.QuietRecedeMotionTokens
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.performQuietRemovalHaptic
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    onMediaClick: (mediaId: String, type: MediaType, provider: String?) -> Unit,
    onPlayMedia: (mediaId: String, title: String, epTitle: String?, season: Int?, episode: Int?, type: MediaType) -> Unit,
    onExploreClick: (() -> Unit)? = null,
    initialFilter: LibraryFilter? = null,
    viewModel: LibraryViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    LibraryScreen(
        onMediaClick = onMediaClick,
        onPlayMedia = { mId, title, epTitle, season, episode, type, prov, epData ->
            onPlayMedia(mId, title, epTitle, season, episode, type)
        },
        onPlayDownload = null,
        onExploreClick = onExploreClick,
        initialFilter = initialFilter,
        viewModel = viewModel,
        modifier = modifier
    )
}

@Composable
fun LibraryScreen(
    onMediaClick: (mediaId: String, type: MediaType, provider: String?) -> Unit,
    onPlayMedia: (mediaId: String, title: String, epTitle: String?, season: Int?, episode: Int?, type: MediaType, provider: String?, episodeData: String?) -> Unit,
    onPlayDownload: ((DownloadItem) -> Unit)? = null,
    onExploreClick: (() -> Unit)? = null,
    initialFilter: LibraryFilter? = null,
    viewModel: LibraryViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current
    val view = LocalView.current
    val hapticsEnabled = LocalHapticFeedbackEnabled.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val windowDimensions = LocalWindowDimensions.current
    val reduceMotion = LocalReduceMotion.current
    val snackbarController = LocalSnackbarController.current
    val navbarVisible = com.kuneplay.app.ui.navigation.LocalNavbarVisible.current

    val hazeState = remember { HazeState() }

    // State collections
    val downloads by viewModel.downloads.collectAsState()
    val downloadsMap by viewModel.downloadsMap.collectAsState()
    val items by viewModel.items.collectAsState()
    val savedRemovalStates by viewModel.savedRemovalStates.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val historyMap by viewModel.historyMap.collectAsState()
    val continueWatchingList by viewModel.continueWatching.collectAsState(initial = emptyList())
    val isOfflineOnly by viewModel.isOfflineOnly.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val selectedItemIds by viewModel.selectedItemIds.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val persistedLastTab by viewModel.libraryLastTab.collectAsState(initial = 1)

    val storageStats by produceState<StorageStats?>(initialValue = null, downloads) {
        value = viewModel.getStorageStats()
    }

    // Determine initial tab from initialFilter if provided, else persisted last tab
    var initialTabApplied by rememberSaveable { mutableStateOf(false) }
    val initialPage = when (initialFilter) {
        LibraryFilter.DOWNLOADS -> 0
        LibraryFilter.HISTORY, LibraryFilter.WATCHING -> 1
        else -> 1
    }

    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { 3 })

    LaunchedEffect(persistedLastTab) {
        if (!initialTabApplied && initialFilter == null) {
            initialTabApplied = true
            if (persistedLastTab in 0..2 && pagerState.currentPage != persistedLastTab) {
                pagerState.scrollToPage(persistedLastTab)
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        viewModel.saveLastTab(pagerState.currentPage)
        if (isSelectionMode) {
            viewModel.exitSelectionMode()
        }
    }

    LaunchedEffect(initialFilter) {
        if (initialFilter != null) {
            val target = when (initialFilter) {
                LibraryFilter.DOWNLOADS -> 0
                LibraryFilter.HISTORY, LibraryFilter.WATCHING -> 1
                else -> 1
            }
            if (pagerState.currentPage != target) {
                pagerState.scrollToPage(target)
            }
        }
    }

    // Preserve scroll positions per tab
    val downloadsListState = rememberLazyListState()
    val savedGridState = rememberLazyGridState()
    val playlistsGridState = rememberLazyGridState()

    // Active download indicator (subtle 5dp white dot next to Downloads tab)
    val hasActiveDownloads = remember(downloads) {
        downloads.any { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED }
    }

    // Playlist detail view state
    var selectedPlaylistForDetail by remember { mutableStateOf<Playlist?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showConfirmDeleteDialog by remember { mutableStateOf(false) }

    // Keep navbar hidden during selection mode (including Select All), inside a playlist detail view,
    // or while the New Playlist sheet / Delete confirmation dialog is open.
    val shouldHideNavbar = isSelectionMode ||
        selectedPlaylistForDetail != null ||
        showCreatePlaylistDialog ||
        showConfirmDeleteDialog

    androidx.compose.runtime.DisposableEffect(shouldHideNavbar, windowDimensions.useSideNavigationRail) {
        navbarVisible.value = !shouldHideNavbar
        onDispose {
            navbarVisible.value = true
        }
    }

    // Navbar scroll observation (paused while any navbar-hiding task is active so layout shifts cannot unhide it)
    if (!shouldHideNavbar) {
        when (pagerState.currentPage) {
            0 -> com.kuneplay.app.ui.navigation.ObserveScrollForNavbar(downloadsListState)
            1 -> com.kuneplay.app.ui.navigation.ObserveScrollForNavbar(savedGridState)
            2 -> com.kuneplay.app.ui.navigation.ObserveScrollForNavbar(playlistsGridState)
        }
    }

    // First in-progress item for Continue Card
    val continueWatchingItem = remember(continueWatchingList) {
        continueWatchingList.firstOrNull { !it.isCompleted && it.currentPositionMs > 1000L }
    }

    // Back handling
    BackHandler(enabled = isSelectionMode || selectedPlaylistForDetail != null) {
        if (selectedPlaylistForDetail != null) {
            selectedPlaylistForDetail = null
        } else if (isSelectionMode) {
            viewModel.exitSelectionMode()
        }
    }

    CompositionLocalProvider(
        com.kuneplay.app.ui.longpress.LocalLongPressHazeState provides hazeState
    ) {
    Box(modifier = modifier.fillMaxSize()) {
        LibraryAmbientHazeBackground(
            tabIndex = pagerState.currentPage,
            hazeState = hazeState,
            modifier = Modifier.fillMaxSize()
        ) {
        AnimatedContent(
            targetState = selectedPlaylistForDetail?.id,
            transitionSpec = {
                if (reduceMotion) {
                    EnterTransition.None.togetherWith(ExitTransition.None)
                } else if (targetState != null) {
                    (slideInHorizontally(
                        animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                        initialOffsetX = { fullWidth -> fullWidth }
                    ) + fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))).togetherWith(
                        slideOutHorizontally(
                            animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                            targetOffsetX = { fullWidth -> -fullWidth / 4 }
                        ) + fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
                    )
                } else {
                    (slideInHorizontally(
                        animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                        initialOffsetX = { fullWidth -> -fullWidth / 4 }
                    ) + fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))).togetherWith(
                        slideOutHorizontally(
                            animationSpec = tween(Motion.DurationEnter, easing = Motion.DrawerCurve),
                            targetOffsetX = { fullWidth -> fullWidth }
                        ) + fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
                    )
                }
            },
            label = "playlistTransition",
            modifier = Modifier.fillMaxSize()
        ) { playlistId ->
            val currentPlaylist = if (playlistId == null) {
                null
            } else {
                playlists.firstOrNull { it.id == playlistId }
                    ?: selectedPlaylistForDetail?.takeIf { it.id == playlistId }
            }
            if (currentPlaylist != null) {
                // Full-screen Playlist Detail Screen
                PlaylistDetailView(
                    playlist = currentPlaylist,
                    historyMap = historyMap,
                    onBack = { selectedPlaylistForDetail = null },
                    onResumeAll = {
                        val firstUnfinished = currentPlaylist.items.firstOrNull { item ->
                            val h = historyMap[item.mediaId]
                            h == null || !h.isCompleted
                        } ?: currentPlaylist.items.firstOrNull()

                        if (firstUnfinished != null) {
                            val h = historyMap[firstUnfinished.mediaId]
                            val s = h?.seasonNumber ?: (if (firstUnfinished.isTvSeries) 1 else null)
                            val ep = h?.episodeNumber ?: (if (firstUnfinished.isTvSeries) 1 else null)
                            val epTitle = h?.episodeTitle ?: firstUnfinished.episodeTitle
                            val epData = h?.episodeData ?: firstUnfinished.episodeData ?: (if (firstUnfinished.isTvSeries) "${firstUnfinished.mediaId}:$s:$ep" else firstUnfinished.mediaId)
                            val type = if (firstUnfinished.isTvSeries) MediaType.TV_SERIES else MediaType.MOVIE

                            viewModel.updatePlaylistLastPlayed(currentPlaylist.id)
                            onPlayMedia(firstUnfinished.mediaId, firstUnfinished.title, epTitle, s, ep, type, firstUnfinished.provider, epData)
                        }
                    },
                    onDownloadAll = {
                        snackbarController.show(
                            context.getString(R.string.library_downloading_playlist, currentPlaylist.title)
                        )
                    },
                    onPlayItem = { item, history ->
                        val s = history?.seasonNumber ?: (if (item.isTvSeries) 1 else null)
                        val ep = history?.episodeNumber ?: (if (item.isTvSeries) 1 else null)
                        val epTitle = history?.episodeTitle ?: item.episodeTitle
                        val epData = history?.episodeData ?: item.episodeData ?: (if (item.isTvSeries) "${item.mediaId}:$s:$ep" else item.mediaId)
                        val type = if (item.isTvSeries) MediaType.TV_SERIES else MediaType.MOVIE

                        viewModel.updatePlaylistLastPlayed(currentPlaylist.id)
                        onPlayMedia(item.mediaId, item.title, epTitle, s, ep, type, item.provider, epData)
                    },
                    onDeletePlaylist = { id ->
                        viewModel.deletePlaylist(id)
                        selectedPlaylistForDetail = null
                    },
                    onRemoveItem = { itemKey ->
                        viewModel.removeItemFromPlaylist(currentPlaylist.id, itemKey)
                    },
                    onRenamePlaylist = { id, newTitle ->
                        val renamed = viewModel.renamePlaylist(id, newTitle)
                        if (renamed) {
                            snackbarController.show(
                                context.getString(R.string.library_playlist_renamed, newTitle)
                            )
                        } else {
                            snackbarController.show(
                                context.getString(R.string.library_playlist_rename_failed)
                            )
                        }
                    },
                    onReorderItem = { playlistId, fromIndex, toIndex ->
                        viewModel.reorderPlaylistItems(playlistId, fromIndex, toIndex)
                    },
                    existingPlaylists = playlists,
                    hazeState = hazeState
                )
            } else {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. Pinned Header: "Library" left, "Select" right (or "{N} selected" / "Done")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .adaptiveHorizontalSafePadding(
                            baseStart = windowDimensions.horizontalMargin,
                            baseEnd = windowDimensions.horizontalMargin
                        )
                        .padding(vertical = if (windowDimensions.isCompactHeight) 8.dp else 12.dp)
                ) {
                    val isDownloadsTab = pagerState.currentPage == 0
                    val selectableIds = remember(isDownloadsTab, downloads, items, isOfflineOnly, downloadsMap) {
                        if (isDownloadsTab) {
                            downloads.map { it.id }.toSet()
                        } else if (isOfflineOnly) {
                            items.filter { item ->
                                val dl = downloadsMap[item.mediaId] ?: downloadsMap[item.id]
                                dl?.state == com.kuneplay.app.download.DownloadState.COMPLETED
                            }.map { it.id }.toSet()
                        } else {
                            items.map { it.id }.toSet()
                        }
                    }
                    val canSelect = (pagerState.currentPage == 0 || pagerState.currentPage == 1) && selectableIds.isNotEmpty()

                    Crossfade(
                        targetState = isSelectionMode,
                        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                        label = "headerCrossfade"
                    ) { selectionModeActive ->
                        if (!selectionModeActive) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.library_title),
                                    style = if (windowDimensions.isCompactHeight) {
                                        LibraryTypography.pageHeadline.copy(fontSize = 26.sp, lineHeight = 32.sp)
                                    } else {
                                        LibraryTypography.pageHeadline
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .semantics { heading() }
                                )

                                // Select action pill (Downloads and Saved only)
                                if (canSelect) {
                                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                                    LibraryGlassPill(
                                        text = stringResource(R.string.library_select),
                                        onClick = {
                                            if (!reduceMotion) {
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            viewModel.startSelectionMode()
                                        },
                                        hazeState = hazeState
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val count = selectedItemIds.size
                                val allSelected = selectableIds.isNotEmpty() && selectedItemIds.containsAll(selectableIds)

                                AnimatedContent(
                                    targetState = count,
                                    transitionSpec = {
                                        if (reduceMotion) {
                                            EnterTransition.None.togetherWith(ExitTransition.None)
                                        } else if (targetState > initialState) {
                                            (slideInVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) { it / 2 } + fadeIn(tween(Motion.DurationEnter)))
                                                .togetherWith(slideOutVertically(tween(Motion.DurationExit)) { -it / 2 } + fadeOut(tween(Motion.DurationExit)))
                                        } else {
                                            (slideInVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) { -it / 2 } + fadeIn(tween(Motion.DurationEnter)))
                                                .togetherWith(slideOutVertically(tween(Motion.DurationExit)) { it / 2 } + fadeOut(tween(Motion.DurationExit)))
                                        }
                                    },
                                    label = "selectedCountAnim",
                                    modifier = Modifier.weight(1f, fill = false)
                                ) { currentCount ->
                                    Text(
                                        text = stringResource(R.string.library_selected_count, currentCount),
                                        style = LibraryTypography.pageHeadline.copy(
                                            fontSize = 22.sp,
                                            lineHeight = 28.sp
                                        ).tabularNumbers(),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Spacer(modifier = Modifier.width(Dimens.spacing8))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selectableIds.isNotEmpty()) {
                                        LibraryGlassPill(
                                            text = if (allSelected) {
                                                stringResource(R.string.library_deselect_all)
                                            } else {
                                                stringResource(R.string.library_select_all)
                                            },
                                            onClick = {
                                                if (!reduceMotion) {
                                                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                if (isDownloadsTab || isOfflineOnly) {
                                                    viewModel.selectAllIds(selectableIds)
                                                } else {
                                                    viewModel.selectAll(items)
                                                }
                                            },
                                            hazeState = hazeState
                                        )
                                    }

                                    LibraryGlassPill(
                                        text = stringResource(R.string.action_done),
                                        onClick = { viewModel.exitSelectionMode() },
                                        hazeState = hazeState
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Tabs Row: Isolated composable so pagerState.currentPageOffsetFraction never recomposes HorizontalPager tabs
                LibraryTabBar(
                    pagerState = pagerState,
                    downloadsCount = downloads.size,
                    savedCount = items.size,
                    playlistsCount = playlists.size,
                    hasActiveDownloads = hasActiveDownloads,
                    horizontalMargin = windowDimensions.horizontalMargin,
                    reduceMotion = reduceMotion,
                    onTabClick = { index ->
                        if (!reduceMotion) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        coroutineScope.launch {
                            if (reduceMotion) {
                                pagerState.scrollToPage(index)
                            } else {
                                pagerState.animateScrollToPage(index)
                            }
                        }
                    }
                )

                // 3. Horizontal Pager (Downloads, Saved, Playlists)
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { page ->
                    when (page) {
                        0 -> DownloadsLedgerTab(
                            downloads = downloads,
                            storageStats = storageStats,
                            isSelectionMode = isSelectionMode,
                            selectedIds = selectedItemIds,
                            onToggleSelect = { id ->
                                if (!reduceMotion) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleSelection(id)
                            },
                            onStartSelect = { id ->
                                if (!reduceMotion) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.startSelectionMode(id)
                            },
                            onPlayDownload = { item ->
                                if (onPlayDownload != null) {
                                    onPlayDownload(item)
                                } else {
                                    val isTv = item.isTvSeries
                                    val epData = item.episodeId ?: item.id
                                    onPlayMedia(
                                        item.mediaId,
                                        item.title,
                                        item.subtitle,
                                        if (isTv) item.seasonNumber ?: 1 else null,
                                        if (isTv) item.episodeNumber ?: 1 else null,
                                        if (isTv) MediaType.TV_SERIES else MediaType.MOVIE,
                                        item.provider ?: "Offline",
                                        epData
                                    )
                                }
                            },
                            onPauseDownload = { viewModel.pauseDownload(it) },
                            onResumeDownload = { viewModel.resumeDownload(it) },
                            onExploreClick = onExploreClick,
                            listState = downloadsListState,
                            onMediaClick = { mediaId, isTv, provider ->
                                onMediaClick(mediaId, if (isTv) MediaType.TV_SERIES else MediaType.MOVIE, provider)
                            },
                            hazeState = hazeState
                        )

                        1 -> SavedWallTab(
                            items = items,
                            downloadsMap = downloadsMap,
                            continueWatchingItem = continueWatchingItem,
                            isOfflineOnly = isOfflineOnly,
                            onToggleOfflineOnly = { viewModel.toggleOfflineOnly() },
                            sortOrder = sortOrder,
                            onSelectSortOrder = { viewModel.setSortOrder(it) },
                            selectedFilter = selectedFilter,
                            onSelectFilter = { viewModel.selectFilter(it) },
                            isSelectionMode = isSelectionMode,
                            selectedIds = selectedItemIds,
                            onToggleSelect = { id ->
                                if (!reduceMotion) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleSelection(id)
                            },
                            onStartSelect = { id ->
                                if (!reduceMotion) hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.startSelectionMode(id)
                            },
                            onItemClick = { item ->
                                onMediaClick(item.mediaId, item.mediaType, item.provider)
                            },
                            onPlayHistoryItem = { h ->
                                val isTv = h.seasonNumber != null || h.episodeNumber != null || h.mediaType?.contains("tv", ignoreCase = true) == true
                                val s = h.seasonNumber ?: (if (isTv) 1 else null)
                                val ep = h.episodeNumber ?: (if (isTv) 1 else null)
                                val epData = h.episodeData ?: (if (isTv) "${h.mediaId}:$s:$ep" else h.mediaId)
                                val type = if (isTv) MediaType.TV_SERIES else MediaType.MOVIE

                                onPlayMedia(h.mediaId, h.title, h.episodeTitle, s, ep, type, h.provider, epData)
                            },
                            onHistoryItemClick = { h ->
                                val isTv = h.seasonNumber != null || h.episodeNumber != null || h.mediaType?.contains("tv", ignoreCase = true) == true
                                val type = if (isTv) MediaType.TV_SERIES else MediaType.MOVIE
                                onMediaClick(h.mediaId, type, h.provider)
                            },
                            onExploreClick = onExploreClick,
                            gridState = savedGridState,
                            removalStates = savedRemovalStates,
                            hazeState = hazeState
                        )

                        2 -> PlaylistsTab(
                            playlists = playlists,
                            onSelectPlaylist = { pl ->
                                selectedPlaylistForDetail = pl
                            },
                            onCreatePlaylistClick = {
                                showCreatePlaylistDialog = true
                            },
                            gridState = playlistsGridState,
                            onDeletePlaylist = { id ->
                                viewModel.deletePlaylist(id)
                            },
                            onRenamePlaylist = { id, newTitle ->
                                val renamed = viewModel.renamePlaylist(id, newTitle)
                                if (renamed) {
                                    snackbarController.show(
                                        context.getString(R.string.library_playlist_renamed, newTitle)
                                    )
                                } else {
                                    snackbarController.show(
                                        context.getString(R.string.library_playlist_rename_failed)
                                    )
                                }
                            },
                            hazeState = hazeState
                        )
                    }
                }
            }
        }
    }

        // 4. Floating Glass Action Bar in Selection Mode (Replaces floating navbar)
        AnimatedVisibility(
            visible = isSelectionMode,
            enter = if (reduceMotion) {
                fadeIn(snap())
            } else {
                slideInVertically(
                    animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                    initialOffsetY = { it }
                ) + fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
            },
            exit = if (reduceMotion) {
                fadeOut(snap())
            } else {
                slideOutVertically(
                    animationSpec = tween(Motion.DurationExit, easing = Motion.DrawerCurve),
                    targetOffsetY = { it }
                ) + fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16)
                .navigationBarsPadding()
                .padding(bottom = Dimens.spacing20)
                .widthIn(max = 460.dp)
        ) {
            val count = selectedItemIds.size
            val actionLabel = if (pagerState.currentPage == 0) {
                when (count) {
                    0 -> stringResource(R.string.library_delete_downloads)
                    1 -> stringResource(R.string.library_delete_downloads_one)
                    else -> stringResource(R.string.library_delete_downloads_many, count)
                }
            } else {
                when (count) {
                    0 -> stringResource(R.string.library_remove_saved)
                    1 -> stringResource(R.string.library_remove_saved_one)
                    else -> stringResource(R.string.library_remove_saved_many, count)
                }
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .libraryGlassSurface(
                        shape = ShapeCard,
                        hazeState = hazeState,
                        isActive = true
                    )
                    .pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                        role = Role.Button,
                        enabled = count > 0,
                        onClick = {
                            if (count > 0) {
                                showConfirmDeleteDialog = true
                            }
                        }
                    )
                    .padding(horizontal = Dimens.spacing24, vertical = Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = if (count > 0) Color.White else EuthopiarColors.TextWhite42,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                    Text(
                        text = actionLabel,
                        style = LibraryTypography.title14.tabularNumbers(),
                        color = if (count > 0) Color.White else EuthopiarColors.TextWhite42,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    // 5. Destructive Action Confirmation Dialog
    if (showConfirmDeleteDialog) {
        val isDownloadsTab = pagerState.currentPage == 0
        val count = selectedItemIds.size
        val previewItems: List<Triple<String, String, String?>> = if (isDownloadsTab) {
            downloads.filter { it.id in selectedItemIds }.map { dl ->
                val meta = if (!dl.subtitle.isNullOrBlank()) {
                    dl.subtitle
                } else if (dl.seasonNumber != null && dl.episodeNumber != null) {
                    stringResource(R.string.library_season_episode_full, dl.seasonNumber, dl.episodeNumber)
                } else if (dl.isTvSeries) {
                    stringResource(R.string.library_type_tv_series)
                } else {
                    stringResource(R.string.library_type_movie)
                }
                Triple(dl.title, meta, dl.posterUrl)
            }
        } else {
            items.filter { it.id in selectedItemIds }.map { item ->
                val meta = if (item.seasonNumber != null && item.episodeNumber != null) {
                    stringResource(R.string.library_season_episode_full, item.seasonNumber, item.episodeNumber)
                } else if (item.mediaType == MediaType.TV_SERIES) {
                    stringResource(R.string.library_type_tv_series)
                } else {
                    stringResource(R.string.library_type_movie)
                }
                Triple(item.title, meta, item.posterUrl)
            }
        }

        EuthopiarGlassDialog(
            onDismissRequest = { showConfirmDeleteDialog = false },
            title = stringResource(
                if (isDownloadsTab) R.string.library_dialog_delete_downloads_title
                else R.string.library_dialog_remove_saved_title
            ),
            message = if (isDownloadsTab) {
                if (count == 1) {
                    stringResource(R.string.library_dialog_delete_downloads_one)
                } else {
                    stringResource(R.string.library_dialog_delete_downloads_many, count)
                }
            } else {
                if (count == 1) {
                    stringResource(R.string.library_dialog_remove_saved_one)
                } else {
                    stringResource(R.string.library_dialog_remove_saved_many, count)
                }
            },
            confirmText = stringResource(
                if (isDownloadsTab) R.string.library_action_delete else R.string.library_action_remove
            ),
            dismissText = stringResource(R.string.action_cancel),
            icon = Icons.Outlined.DeleteOutline,
            isDestructive = true,
            hazeState = hazeState,
            itemPreview = if (previewItems.isNotEmpty()) {
                {
                    if (previewItems.size == 1) {
                        val (itemTitle, itemMeta, itemPoster) = previewItems.first()
                        EuthopiarDialogSingleItemRow(
                            title = itemTitle,
                            metadata = itemMeta,
                            posterUrl = itemPoster
                        )
                    } else {
                        val posters = previewItems.mapNotNull { it.third }
                        val label = stringResource(
                            R.string.library_multi_preview,
                            previewItems.first().first,
                            previewItems.size - 1
                        )
                        EuthopiarDialogMultiItemRow(
                            posterUrls = posters,
                            label = label
                        )
                    }
                }
            } else null,
            onConfirm = {
                showConfirmDeleteDialog = false
                if (isDownloadsTab) {
                    viewModel.deleteSelectedDownloads()
                    snackbarController.show(
                        if (count == 1) {
                            context.getString(R.string.library_deleted_downloads_one)
                        } else {
                            context.getString(R.string.library_deleted_downloads_many, count)
                        }
                    )
                } else {
                    performQuietRemovalHaptic(view, enabled = hapticsEnabled)
                    val toRemove = items.filter { it.id in selectedItemIds }
                    val visibleIdsInOrder = savedGridState.layoutInfo.visibleItemsInfo
                        .mapNotNull { it.key as? String }
                    viewModel.exitSelectionMode()
                    viewModel.requestRemoveFromCurrentFilterWithUndo(
                        itemsToRemove = toRemove,
                        visibleIdsInOrder = visibleIdsInOrder,
                        reduceMotion = reduceMotion
                    ) { undoAction ->
                        snackbarController.show(
                            message = if (count == 1) {
                                context.getString(R.string.library_removed_titles_one)
                            } else {
                                context.getString(R.string.library_removed_titles_many, count)
                            },
                            actionLabel = context.getString(R.string.action_undo),
                            durationMillis = 4500L
                        ) {
                            undoAction()
                        }
                    }
                }
            },
            onDismiss = { showConfirmDeleteDialog = false }
        )
    }

    // 6. Create Playlist Dialog
    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onConfirm = { name ->
                viewModel.createPlaylist(name)
                snackbarController.show(context.getString(R.string.library_created_playlist, name))
            },
            existingPlaylists = playlists,
            hazeState = hazeState
        )
    }
}
}
}

@Composable
private fun LibraryTabBar(
    pagerState: androidx.compose.foundation.pager.PagerState,
    downloadsCount: Int,
    savedCount: Int,
    playlistsCount: Int,
    hasActiveDownloads: Boolean,
    horizontalMargin: androidx.compose.ui.unit.Dp,
    reduceMotion: Boolean,
    onTabClick: (Int) -> Unit
) {
    val tabTitles = listOf(
        stringResource(R.string.library_tab_downloads),
        stringResource(R.string.library_tab_saved),
        stringResource(R.string.library_tab_playlists)
    )
    val tabCoordinates = remember { mutableStateMapOf<Int, androidx.compose.ui.layout.LayoutCoordinates>() }
    var tabContainerCoordinates by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { tabContainerCoordinates = it }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .adaptiveHorizontalSafePadding(
                        baseStart = horizontalMargin,
                        baseEnd = horizontalMargin
                    ),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing24),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabTitles.forEachIndexed { index, title ->
                    val isSelected = pagerState.currentPage == index
                    val pageOffset = (pagerState.currentPage + pagerState.currentPageOffsetFraction) - index
                    val selectionFraction = (1f - kotlin.math.abs(pageOffset)).coerceIn(0f, 1f)
                    val textColor = androidx.compose.ui.graphics.lerp(
                        EuthopiarColors.TextWhite54,
                        Color.White,
                        selectionFraction
                    )
                    val countColor = androidx.compose.ui.graphics.lerp(
                        EuthopiarColors.TextWhite42,
                        EuthopiarColors.TextWhite72,
                        selectionFraction
                    )

                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = Dimens.minTouchTarget)
                            .onGloballyPositioned { coordinates ->
                                tabCoordinates[index] = coordinates
                            }
                            .pressable(
                                scaleDown = 0.98f,
                                role = Role.Tab,
                                onClick = {
                                    if (!isSelected) {
                                        onTabClick(index)
                                    }
                                }
                            )
                            .padding(vertical = Dimens.spacing12),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = title,
                            style = (if (isSelected) LibraryTypography.tab14Active else LibraryTypography.tab14Inactive).copy(color = textColor),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        val countForTab = when (index) {
                            0 -> downloadsCount
                            1 -> savedCount
                            2 -> playlistsCount
                            else -> 0
                        }

                        if (countForTab > 0) {
                            Spacer(modifier = Modifier.width(Dimens.spacing8))
                            AnimatedContent(
                                targetState = countForTab,
                                transitionSpec = {
                                    if (reduceMotion) {
                                        fadeIn(snap()) togetherWith fadeOut(snap())
                                    } else {
                                        (fadeIn(tween(QuietRecedeMotionTokens.CountBadgeDurationMs)) +
                                            slideInVertically(tween(QuietRecedeMotionTokens.CountBadgeDurationMs)) { -it / 2 }) togetherWith
                                        (fadeOut(tween(140)) +
                                            slideOutVertically(tween(140)) { it / 2 })
                                    }
                                },
                                label = "libraryTabCount"
                            ) { animatedCount ->
                                Text(
                                    text = "$animatedCount",
                                    style = LibraryTypography.metadata11.copy(
                                        fontSize = 11.sp,
                                        color = countColor
                                    ).tabularNumbers(),
                                    maxLines = 1
                                )
                            }
                        }

                        if (index == 0) {
                            AnimatedVisibility(
                                visible = hasActiveDownloads,
                                enter = if (reduceMotion) fadeIn(snap()) else scaleIn(tween(Motion.DurationMicro)) + fadeIn(tween(Motion.DurationMicro)),
                                exit = if (reduceMotion) fadeOut(snap()) else scaleOut(tween(Motion.DurationMicro)) + fadeOut(tween(Motion.DurationMicro))
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                                    Box(
                                        modifier = Modifier
                                            .size(Dimens.spacing4)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.85f))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LibraryHairlineDivider(modifier = Modifier.align(Alignment.BottomStart))

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .height(LibraryDimens.underlineHeight)
                    .graphicsLayer {
                        val continuousPosition = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 2f)
                        val baseIndex = continuousPosition.toInt().coerceIn(0, 2)
                        val nextIndex = (baseIndex + 1).coerceIn(0, 2)
                        val fraction = (continuousPosition - baseIndex).coerceIn(0f, 1f)

                        val parent = tabContainerCoordinates
                        val baseCoords = tabCoordinates[baseIndex]
                        val nextCoords = tabCoordinates[nextIndex]

                        if (parent != null && parent.isAttached && baseCoords != null && baseCoords.isAttached) {
                            val basePos = parent.localPositionOf(baseCoords, androidx.compose.ui.geometry.Offset.Zero)
                            val baseW = baseCoords.size.width.toFloat()

                            val nextPos = if (nextCoords != null && nextCoords.isAttached) {
                                parent.localPositionOf(nextCoords, androidx.compose.ui.geometry.Offset.Zero)
                            } else {
                                basePos
                            }
                            val nextW = if (nextCoords != null && nextCoords.isAttached) {
                                nextCoords.size.width.toFloat()
                            } else {
                                baseW
                            }

                            val startX = androidx.compose.ui.util.lerp(basePos.x, nextPos.x, fraction)
                            val targetW = androidx.compose.ui.util.lerp(baseW, nextW, fraction)
                            translationX = startX
                            scaleX = targetW / 1.dp.toPx()
                            alpha = 1f
                        } else {
                            alpha = 0f
                        }
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .width(1.dp)
                    .background(Color.White)
            )
        }
    }
}
