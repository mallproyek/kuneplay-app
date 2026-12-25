package com.kuneplay.app.ui.details.sheets

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import com.kuneplay.app.ui.icons.LucideIcons
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.kuneplay.app.ui.theme.pressable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kuneplay.app.data.repository.Playlist
import com.kuneplay.app.data.repository.PlaylistItem
import com.kuneplay.app.data.repository.PlaylistRepository
import com.kuneplay.app.ui.library.sanitizeTitle
import com.kuneplay.app.ui.navigation.LocalNavbarVisible
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.ShapeSheet
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.TextWhite54
import com.kuneplay.app.ui.theme.TextWhite72
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class SheetScreen {
    WATCHLIST_CATEGORY,
    ADD_TO_PLAYLIST,
    NEW_PLAYLIST_NAMING
}

/**
 * Unified Frosted Glass Bottom Sheet for Media Details:
 * Handles:
 * 1. Watchlist Category selection
 * 2. Add to Playlist (Empty, Populated)
 * 3. In-sheet "New playlist" creation flow
 *
 * Implements smooth 60fps in-sheet transitions with back stack preservation.
 */
@Composable
fun MediaDetailsActionSheet(
    mediaId: String,
    title: String,
    posterUrl: String? = null,
    backdropUrl: String? = null,
    isTvSeries: Boolean = false,
    year: Int? = null,
    provider: String? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    episodeTitle: String? = null,
    episodeData: String? = null,
    initialScreen: SheetScreen = SheetScreen.WATCHLIST_CATEGORY,
    watchlistStatus: String? = null,
    onSelectWatchlistCategory: ((categoryKey: String, categoryLabel: String) -> Unit)? = null,
    onRemoveFromWatchlist: (() -> Unit)? = null,
    onPlaylistAction: ((message: String) -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val context = LocalContext.current
    val playlistRepository = remember { PlaylistRepository.getInstance(context) }
    val userPlaylists by playlistRepository.userPlaylists.collectAsState()
    val scope = rememberCoroutineScope()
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

    val sheetProgress = remember { Animatable(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            sheetProgress.snapTo(1f)
        } else {
            sheetProgress.animateTo(
                targetValue = 1f,
                animationSpec = EuthopiarMotionTokens.SpringSheet
            )
        }
    }

    val dismissWithAnim: () -> Unit = {
        if (!isDismissing) {
            isDismissing = true
            scope.launch {
                if (reduceMotion) {
                    onDismiss()
                } else {
                    sheetProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = Motion.DurationSheetExit, easing = Motion.DrawerCurve)
                    )
                    onDismiss()
                }
            }
        }
    }

    val cleanTitle = remember(title) { sanitizeTitle(title) }

    val playlistItem = remember(mediaId, title, posterUrl, backdropUrl, isTvSeries, seasonNumber, episodeNumber, episodeTitle, episodeData) {
        PlaylistItem(
            mediaId = mediaId,
            title = cleanTitle,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            isTvSeries = isTvSeries,
            year = year,
            provider = provider,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle?.let { sanitizeTitle(it) },
            episodeData = episodeData
        )
    }

    var currentScreen by remember { mutableStateOf(initialScreen) }
    // Track if navigated into playlist from watchlist
    var navigatedFromWatchlist by remember { mutableStateOf(initialScreen == SheetScreen.WATCHLIST_CATEGORY) }

    // Intercept back key: Naming -> Playlist -> Watchlist (if opened from watchlist) -> Close
    BackHandler {
        when (currentScreen) {
            SheetScreen.NEW_PLAYLIST_NAMING -> currentScreen = SheetScreen.ADD_TO_PLAYLIST
            SheetScreen.ADD_TO_PLAYLIST -> {
                if (navigatedFromWatchlist && initialScreen == SheetScreen.WATCHLIST_CATEGORY) {
                    currentScreen = SheetScreen.WATCHLIST_CATEGORY
                } else {
                    dismissWithAnim()
                }
            }
            SheetScreen.WATCHLIST_CATEGORY -> dismissWithAnim()
        }
    }

    val isAmoled = LocalAmoledMode.current
    val animValue = sheetProgress.value
    val maxSheetHeight = (configuration.screenHeightDp * 0.85f).dp
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }

    val scrimAlpha = if (reduceMotion) EuthopiarGlassTokens.ScrimAlpha else (EuthopiarGlassTokens.ScrimAlpha * (animValue / (250f / 340f))).coerceIn(0f, EuthopiarGlassTokens.ScrimAlpha)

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
        // Scrim: 60% black fade
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
        )

        // Sheet Container: slides up from bottom
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .adaptiveHorizontalSafePadding(includeRailClearance = false)
                .widthIn(max = Dimens.maxSheetWidth)
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .onGloballyPositioned { coordinates ->
                    sheetHeightPx = coordinates.size.height.toFloat()
                }
                .graphicsLayer {
                    val slideDistance = if (sheetHeightPx > 0f) sheetHeightPx else with(density) { maxSheetHeight.toPx() }
                    translationY = (1f - animValue) * slideDistance + dragOffsetY
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { /* prevent click through */ }
                )
                .draggable(
                    state = rememberDraggableState { delta ->
                        val next = dragOffsetY + if (dragOffsetY + delta < 0f) delta * 0.18f else delta
                        dragOffsetY = next.coerceAtLeast(-24f)
                    },
                    orientation = Orientation.Vertical,
                    onDragStopped = { velocity ->
                        // Project momentum: fast downward flick (velocity > 900f px/s) or drag > 120f dismisses
                        val projected = dragOffsetY + (velocity * 0.15f)
                        if (dragOffsetY > 120f || (dragOffsetY > 24f && velocity > 900f) || projected > 220f) {
                            dismissWithAnim()
                        } else {
                            scope.launch {
                                Animatable(dragOffsetY).animateTo(
                                    targetValue = 0f,
                                    initialVelocity = velocity,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ) {
                                    dragOffsetY = value
                                }
                            }
                        }
                    }
                )
                .euthopiarGlassCard(
                    shape = ShapeSheet,
                    hazeState = hazeState,
                    isAmoled = isAmoled
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = Dimens.spacing16)
            ) {
                // Drag handle: 36 by 4 dp, white 28%
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Dimens.spacing12, bottom = Dimens.spacing8),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = Dimens.dragHandleWidth, height = Dimens.dragHandleHeight)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.28f))
                    )
                }

                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            val isMovingForward = when {
                                initialState == SheetScreen.WATCHLIST_CATEGORY && targetState == SheetScreen.ADD_TO_PLAYLIST -> true
                                initialState == SheetScreen.ADD_TO_PLAYLIST && targetState == SheetScreen.NEW_PLAYLIST_NAMING -> true
                                else -> false
                            }
                            if (isMovingForward) {
                                (slideInHorizontally(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) { 24 } +
                                    fadeIn(tween(Motion.DurationEnter)))
                                    .togetherWith(
                                        slideOutHorizontally(tween(Motion.DurationExit, easing = Motion.DrawerCurve)) { -24 } +
                                            fadeOut(tween(Motion.DurationExit))
                                    )
                            } else {
                                (slideInHorizontally(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) { -24 } +
                                    fadeIn(tween(Motion.DurationEnter)))
                                    .togetherWith(
                                        slideOutHorizontally(tween(Motion.DurationExit, easing = Motion.DrawerCurve)) { 24 } +
                                            fadeOut(tween(Motion.DurationExit))
                                    )
                            }
                        }
                    },
                    label = "sheetContentTransition"
                ) { screen ->
                    when (screen) {
                        SheetScreen.WATCHLIST_CATEGORY -> {
                            WatchlistCategoryContent(
                                title = cleanTitle,
                                currentStatus = watchlistStatus,
                                onSelectCategory = { statusKey, label ->
                                    onSelectWatchlistCategory?.invoke(statusKey, label)
                                    scope.launch {
                                        delay(250)
                                        dismissWithAnim()
                                    }
                                },
                                onNavigateToPlaylist = {
                                    navigatedFromWatchlist = true
                                    currentScreen = SheetScreen.ADD_TO_PLAYLIST
                                },
                                onRemoveFromWatchlist = {
                                    onRemoveFromWatchlist?.invoke()
                                    scope.launch {
                                        delay(150)
                                        dismissWithAnim()
                                    }
                                }
                            )
                        }

                        SheetScreen.ADD_TO_PLAYLIST -> {
                            AddToPlaylistContent(
                                title = cleanTitle,
                                playlists = userPlaylists,
                                playlistItem = playlistItem,
                                hasBackButton = navigatedFromWatchlist && initialScreen == SheetScreen.WATCHLIST_CATEGORY,
                                onBack = { currentScreen = SheetScreen.WATCHLIST_CATEGORY },
                                onNewPlaylistClick = { currentScreen = SheetScreen.NEW_PLAYLIST_NAMING },
                                onTogglePlaylist = { pl, isAlreadyIn ->
                                    if (isAlreadyIn) {
                                        playlistRepository.removeItemFromPlaylist(pl.id, playlistItem.uniqueKey)
                                        onPlaylistAction?.invoke("Removed from ${pl.title}")
                                    } else {
                                        playlistRepository.addItemToPlaylist(pl.id, playlistItem)
                                        onPlaylistAction?.invoke("Added to ${pl.title}")
                                    }
                                }
                            )
                        }

                        SheetScreen.NEW_PLAYLIST_NAMING -> {
                            NewPlaylistNamingContent(
                                existingPlaylists = userPlaylists,
                                onBack = { currentScreen = SheetScreen.ADD_TO_PLAYLIST },
                                onConfirm = { newName ->
                                    val created = playlistRepository.createPlaylist(newName)
                                    playlistRepository.addItemToPlaylist(created.id, playlistItem)
                                    onPlaylistAction?.invoke("Added to ${created.title}")
                                    dismissWithAnim()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Sheet 1: Watchlist Category Content
 */
@Composable
private fun WatchlistCategoryContent(
    title: String,
    currentStatus: String?,
    onSelectCategory: (statusKey: String, label: String) -> Unit,
    onNavigateToPlaylist: () -> Unit,
    onRemoveFromWatchlist: () -> Unit
) {
    var selectedCategoryKey by remember(currentStatus) { mutableStateOf(currentStatus) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
    ) {
        // Header block
        Text(
            text = "Add to watchlist",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 26.sp,
                lineHeight = (26 * 1.05).sp,
                letterSpacing = (-0.02).sp,
                color = Color.White
            )
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = title,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = Color.White.copy(alpha = 0.55f)
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(Dimens.spacing12))
        HorizontalDivider(thickness = Dimens.HairlineWidth, color = EuthopiarGlassTokens.HairlineDivider)

        // Category rows
        val categories = listOf(
            "TO_BE_WATCHED" to "To be watched",
            "WATCHING" to "Watching",
            "COMPLETED" to "Completed"
        )

        categories.forEach { (key, label) ->
            val icon = when (key) {
                "TO_BE_WATCHED" -> LucideIcons.Bookmark
                "WATCHING" -> LucideIcons.Play
                else -> Icons.Outlined.CheckCircle
            }
            val isSelected = selectedCategoryKey == key

            SheetActionRow(
                icon = icon,
                title = label,
                hint = null,
                isSelected = isSelected,
                showRadio = true,
                onClick = {
                    selectedCategoryKey = key
                    onSelectCategory(key, label)
                }
            )

            HorizontalDivider(thickness = Dimens.HairlineWidth, color = EuthopiarGlassTokens.HairlineDivider)
        }

        // "Add to playlist" row
        SheetActionRow(
            icon = Icons.Outlined.PlaylistAdd,
            title = "Add to playlist",
            hint = null,
            trailingIcon = Icons.Outlined.ChevronRight,
            onClick = onNavigateToPlaylist
        )

        // "Remove from watchlist" action (only if already on watchlist)
        if (!currentStatus.isNullOrBlank()) {
            HorizontalDivider(thickness = Dimens.HairlineWidth, color = EuthopiarGlassTokens.HairlineDivider)
            Spacer(modifier = Modifier.height(Dimens.spacing8))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimens.minTouchTarget)
                    .clickable(
                        role = Role.Button,
                        onClick = onRemoveFromWatchlist
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Remove from watchlist",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        color = TextWhite72
                    )
                )
            }
        }
    }
}

/**
 * Sheet 2: Add to Playlist Content
 */
@Composable
private fun AddToPlaylistContent(
    title: String,
    playlists: List<Playlist>,
    playlistItem: PlaylistItem,
    hasBackButton: Boolean,
    onBack: () -> Unit,
    onNewPlaylistClick: () -> Unit,
    onTogglePlaylist: (Playlist, Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
    ) {
        // Header block
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasBackButton) {
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .pressable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(ShapeM)
                            .background(EuthopiarColors.SurfaceHigh)
                            .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeM),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to categories",
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(Dimens.spacing8))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Add to playlist",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 26.sp,
                        lineHeight = (26 * 1.05).sp,
                        letterSpacing = (-0.02).sp,
                        color = Color.White
                    )
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = title,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = Color.White.copy(alpha = 0.55f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(Dimens.spacing12))
        HorizontalDivider(thickness = Dimens.HairlineWidth, color = EuthopiarGlassTokens.HairlineDivider)

        // "New playlist" row
        SheetActionRow(
            icon = Icons.Outlined.Add,
            title = "New playlist",
            hint = null,
            trailingIcon = Icons.Outlined.ChevronRight,
            onClick = onNewPlaylistClick
        )

        HorizontalDivider(thickness = Dimens.HairlineWidth, color = EuthopiarGlassTokens.HairlineDivider)

        if (playlists.isEmpty()) {
            // Empty State
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.spacing32),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlaylistAdd,
                    contentDescription = null,
                    tint = TextWhite54,
                    modifier = Modifier.size(28.dp)
                )

                Spacer(modifier = Modifier.height(Dimens.spacing12))

                Text(
                    text = "No playlists yet",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        color = TextPrimary
                    )
                )
            }
            HorizontalDivider(thickness = Dimens.HairlineWidth, color = EuthopiarGlassTokens.HairlineDivider)
        } else {
            // Populated State (scrollable up to 75% screen height)
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
            ) {
                items(
                    items = playlists,
                    key = { it.id }
                ) { playlist ->
                    val isAlreadyIn = remember(playlist.items, playlistItem.uniqueKey) {
                        playlist.items.any { it.uniqueKey == playlistItem.uniqueKey }
                    }

                    val firstPoster = remember(playlist.items) {
                        playlist.items.firstNotNullOfOrNull { it.posterUrl ?: it.backdropUrl }
                    }

                    SheetPlaylistRow(
                        playlist = playlist,
                        posterUrl = firstPoster,
                        isSelected = isAlreadyIn,
                        onClick = { onTogglePlaylist(playlist, isAlreadyIn) }
                    )

                    HorizontalDivider(thickness = Dimens.HairlineWidth, color = EuthopiarGlassTokens.HairlineDivider)
                }
            }
        }
    }
}

/**
 * Sheet 2 - Subpage: New Playlist Naming Step
 */
@Composable
private fun NewPlaylistNamingContent(
    existingPlaylists: List<Playlist>,
    onBack: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val reduceMotion = LocalReduceMotion.current
    val shakeOffset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        delay(100)
        try { focusRequester.requestFocus() } catch (_: Exception) {}
    }

    val trimmed = name.trim()
    val isDuplicate = remember(trimmed, existingPlaylists) {
        trimmed.isNotEmpty() && existingPlaylists.any { it.title.equals(trimmed, ignoreCase = true) }
    }

    fun triggerShake() {
        if (!reduceMotion) {
            scope.launch {
                shakeOffset.animateTo(4f, tween(40))
                shakeOffset.animateTo(-4f, tween(40))
                shakeOffset.animateTo(3f, tween(40))
                shakeOffset.animateTo(-3f, tween(40))
                shakeOffset.animateTo(0f, tween(40))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
    ) {
        // Header with Back Chevron
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(Dimens.minTouchTarget)
                    .pressable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(ShapeM)
                        .background(EuthopiarColors.SurfaceHigh)
                        .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeM),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing8))

            Text(
                text = "New playlist",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 26.sp,
                    lineHeight = (26 * 1.05).sp,
                    letterSpacing = (-0.02).sp,
                    color = TextPrimary
                )
            )
        }

        Spacer(modifier = Modifier.height(Dimens.spacing16))

        // Glass Text Field (48dp tall, 0.5dp hairline, 12dp radius)
        val density = LocalDensity.current
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = with(density) { shakeOffset.value.dp.toPx() }
                }
                .height(Dimens.minTouchTarget)
                .clip(ShapeM)
                .background(EuthopiarColors.SurfaceHigh)
                .border(
                    width = Dimens.HairlineWidth,
                    color = if (errorMessage != null) EuthopiarColors.HairlineBorderStrong else EuthopiarColors.HairlineBorder,
                    shape = ShapeM
                )
                .padding(horizontal = Dimens.spacing16),
            contentAlignment = Alignment.CenterStart
        ) {
            if (name.isEmpty()) {
                Text(
                    text = "Playlist name",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 15.sp,
                        color = EuthopiarColors.TextMuted
                    )
                )
            }

            BasicTextField(
                value = name,
                onValueChange = {
                    if (it.length <= 40) {
                        name = it
                        errorMessage = null
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 15.sp,
                    color = TextPrimary
                ),
                cursorBrush = SolidColor(TextPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
            )
        }

        // Live counter shown near limit (length >= 30) or inline validation error
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.spacing8, start = Dimens.spacing4, end = Dimens.spacing4),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 12.sp,
                        color = TextWhite72
                    )
                )
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }

            if (name.length >= 30) {
                Text(
                    text = "${name.length}/40",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 11.sp,
                        color = TextWhite54
                    ).tabularNumbers()
                )
            }
        }

        Spacer(modifier = Modifier.height(Dimens.spacing16))

        // White Pill Button "Create and add"
        val isButtonActive = trimmed.isNotEmpty() && !isDuplicate
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.minTouchTarget)
                .clip(ShapeM)
                .background(if (isButtonActive) TextPrimary else TextPrimary.copy(alpha = 0.30f))
                .clickable(
                    role = Role.Button,
                    onClick = {
                        if (trimmed.isEmpty()) {
                            errorMessage = "Enter a name"
                            triggerShake()
                        } else if (isDuplicate) {
                            errorMessage = "You already have a playlist with that name"
                            triggerShake()
                        } else {
                            onConfirm(trimmed)
                        }
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Create and add",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    color = if (isButtonActive) EuthopiarColors.TextDark else EuthopiarColors.TextDark.copy(alpha = 0.6f)
                )
            )
        }
    }
}

/**
 * Standard Action Row inside sheets:
 * - >=48dp touch target
 * - 36x36 glass icon tile
 * - Title 16sp, hint 12sp
 * - Selection indicator or chevron
 */
@Composable
private fun SheetActionRow(
    icon: ImageVector,
    title: String,
    hint: String?,
    isSelected: Boolean = false,
    showRadio: Boolean = false,
    trailingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.98f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "rowScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = if (showRadio) Role.RadioButton else Role.Button,
                onClick = onClick
            )
            .padding(vertical = Dimens.spacing12),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextPrimary.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
        )

        Spacer(modifier = Modifier.width(Dimens.spacing12))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 16.sp,
                    color = TextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!hint.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = hint,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        color = TextWhite54
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (showRadio) {
            Spacer(modifier = Modifier.width(Dimens.spacing12))
            RoundSelectionIndicator(isSelected = isSelected)
        } else if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(Dimens.spacing12))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = TextWhite54,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Playlist row with thumbnail or icon tile and round selection indicator.
 */
@Composable
private fun SheetPlaylistRow(
    playlist: Playlist,
    posterUrl: String?,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.98f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "plRowScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Checkbox,
                onClick = onClick
            )
            .padding(vertical = Dimens.spacing12),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Thumbnail or fallback icon tile
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(ShapeS)
                .background(EuthopiarColors.SurfaceHigh)
                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeS),
            contentAlignment = Alignment.Center
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.VideoLibrary,
                    contentDescription = null,
                    tint = TextWhite72,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(Dimens.spacing12))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sanitizeTitle(playlist.title),
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 16.sp,
                    color = TextPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = "${playlist.items.size} titles",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    color = TextWhite54
                ).tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(Dimens.spacing12))

        RoundSelectionIndicator(isSelected = isSelected)
    }
}

/**
 * 22px round selection indicator:
 * - Unselected: hollow circle with 30% white outline
 * - Selected: solid white (92%) circle with dark check mark
 */
@Composable
fun RoundSelectionIndicator(
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val checkScale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.92f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "checkScale"
    )

    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .then(
                if (isSelected) {
                    Modifier.background(Color.White.copy(alpha = 0.92f))
                } else {
                    Modifier
                        .background(Color.Transparent)
                        .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = EuthopiarColors.TextDark,
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer {
                        scaleX = checkScale
                        scaleY = checkScale
                    }
            )
        }
    }
}
