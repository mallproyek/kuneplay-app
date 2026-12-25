package com.kuneplay.app.ui.player

import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.components.AppAsyncImage
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.HairlineWidth
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.ShapeXS
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Top HUD Trigger Pill for Series Playback ("S1 E3").
 * Compact 36dp visual capsule wrapped in a 48dp accessible hit target.
 */
@Composable
fun EpisodeSelectorPill(
    seasonNumber: Int?,
    episodeNumber: Int?,
    isOpen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = seasonNumber ?: 1
    val e = episodeNumber ?: 1

    val reduceMotion = LocalReduceMotion.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (isOpen) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(PlayerTokens.DockChevronRotateMs, easing = PlayerTokens.EaseOut),
        label = "chevronRotation"
    )
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(pressState.isPressed)

    Box(
        modifier = modifier
            .heightIn(min = Dimens.minTouchTarget)
            .playerPressable(
                pressState = pressState,
                role = Role.Button,
                onClickLabel = if (isOpen) "Close Episode Selector" else "Open Episode Selector",
                onClick = onClick
            )
            .tvFocusable(shape = PlayerTokens.RadiusPill),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.chipHeight)
                .videoOverlayGlass(
                    shape = PlayerTokens.RadiusPill,
                    pressState = pressState,
                    pressProgress = pressProgress
                )
                .padding(horizontal = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "S$s E$e",
                    color = Color.White,
                    style = PlayerTokens.PillText,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.width(Dimens.spacing4))
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = if (isOpen) "Close Episode Selector" else "Open Episode Selector",
                    tint = Color.White,
                    modifier = Modifier
                        .size(Dimens.iconS)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
        }
    }
}

/**
 * Top HUD Playback Speed Pill ("1x").
 * Compact 36dp visual capsule wrapped in a 48dp accessible hit target.
 */
@Composable
fun TopBarSpeedPill(
    playbackSpeed: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val speedLabel = if (playbackSpeed == 1.0f) "1x" else "${playbackSpeed}x"
    val isCustomSpeed = playbackSpeed != 1.0f
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(pressState.isPressed)

    Box(
        modifier = modifier
            .heightIn(min = Dimens.minTouchTarget)
            .playerPressable(
                pressState = pressState,
                role = Role.Button,
                onClickLabel = "Playback Speed: $speedLabel",
                onClick = onClick
            )
            .tvFocusable(shape = PlayerTokens.RadiusPill),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.chipHeight)
                .videoOverlayGlass(
                    shape = PlayerTokens.RadiusPill,
                    pressState = pressState,
                    pressProgress = pressProgress
                )
                .padding(horizontal = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isCustomSpeed) {
                    Box(
                        modifier = Modifier
                            .size(PlayerTokens.SizeActiveDot)
                            .clip(PlayerTokens.RadiusCircle)
                            .background(Color.White)
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                }
                Text(
                    text = speedLabel,
                    color = Color.White,
                    style = PlayerTokens.PillText,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Frameless Full-Width Cinema Episode & Season Carousel Overlay.
 *
 * Replaces the legacy boxed panel / nested dropdown with an airy, theater-grade shelf that sits
 * directly over live video:
 * - Atmospheric live Haze blur veil + obsidian directional gradient (yields cleanly with player HUD)
 * - Horizontal glass Season pill strip (zero nested dropdown popups)
 * - Widescreen 16:9 horizontal episode filmstrip in landscape (and editorial wide cards in portrait)
 * - Interruptible vertical swipe-to-dismiss with spring recovery, full enter/exit choreography,
 *   and zero-overlap coordination with player HUD controls
 */
@Composable
fun EpisodeSelectorPanel(
    isOpen: Boolean,
    currentSeason: Int?,
    currentEpisode: Int?,
    selectedSeasonInPanel: Int,
    availableSeasons: List<Int>,
    episodes: List<EpisodeItem>,
    playbackMap: Map<Pair<Int, Int>, PlaybackHistoryEntity>,
    fallbackBackdropUrl: String? = null,
    isLoading: Boolean,
    onSeasonSelect: (Int) -> Unit,
    onEpisodeSelect: (EpisodeItem) -> Unit,
    onDismiss: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    seriesTitle: String = ""
) {
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        configuration.screenWidthDp > configuration.screenHeightDp
    val screenHeightDp = configuration.screenHeightDp
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val playerHaze = LocalPlayerHazeState.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        uiBlurEnabled && !isLowEnd && playerHaze != null

    val dragOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 88.dp.toPx() }
    val dismissFadeRangePx = with(density) { 240.dp.toPx() }
    var scrollToActivePulse by remember { mutableIntStateOf(0) }

    var isMounted by remember { mutableStateOf(isOpen) }
    val openProgress = remember { Animatable(if (isOpen) 1f else 0f) }
    val currentIsOpen by rememberUpdatedState(isOpen)

    LaunchedEffect(isOpen, reduceMotion) {
        if (isOpen) {
            isMounted = true
            if (openProgress.value <= 0.001f) {
                dragOffsetY.snapTo(0f)
                // Let cold composition, Haze attachment, and LazyRow layout complete while invisible
                withFrameNanos {}
            }
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = if (reduceMotion) {
                    tween(PlayerTokens.ReduceMotionFadeInMs)
                } else {
                    tween(durationMillis = 300, easing = Motion.DrawerCurve)
                }
            )
        } else {
            openProgress.animateTo(
                targetValue = 0f,
                animationSpec = if (reduceMotion) {
                    tween(PlayerTokens.ReduceMotionFadeOutMs)
                } else {
                    tween(durationMillis = 195, easing = Motion.DrawerCurve)
                }
            )
            if (!currentIsOpen) {
                dragOffsetY.snapTo(0f)
                isMounted = false
            }
        }
    }

    BackHandler(enabled = isOpen) {
        onDismiss()
    }

    if (!isOpen && !isMounted) return

    val seasonsList = remember(availableSeasons, currentSeason) {
        val unique = availableSeasons.distinct().sorted()
        if (unique.isNotEmpty()) unique else listOf(currentSeason ?: 1)
    }
    val activeSeason = currentSeason ?: seasonsList.firstOrNull() ?: 1
    val activeEpisode = currentEpisode ?: 1

    val activeSeasonEpisodes = remember(episodes, selectedSeasonInPanel) {
        episodes
            .filter { it.seasonNumber == selectedSeasonInPanel }
            .distinctBy { it.seasonNumber to it.episodeNumber }
            .sortedBy { it.episodeNumber }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(22f)
    ) {
        // Layer A: Full-screen atmospheric live Haze veil + directional cinema scrim
        val topScrimAlpha = if (canBlur) 0.42f else if (isAmoled) 0.78f else 0.70f
        val midScrimAlpha = if (canBlur) 0.66f else if (isAmoled) 0.90f else 0.85f
        val bottomScrimAlpha = if (canBlur) 0.90f else if (isAmoled) 0.98f else 0.95f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val dragFadeFactor = (1f - (dragOffsetY.value / dismissFadeRangePx)).coerceIn(0.18f, 1f)
                    alpha = (openProgress.value * dragFadeFactor).coerceIn(0f, 1f)
                }
                .then(
                    if (canBlur && playerHaze != null) {
                        Modifier.hazeEffect(state = playerHaze) {
                            backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                            blurRadius = if (isLiquidGlass) {
                                EuthopiarLiquidGlassTokens.OverlayCrystalBlurRadius
                            } else {
                                EuthopiarGlassTokens.AppleFrostBlurRadius
                            }
                            tints = listOf(HazeTint(Color.Black.copy(alpha = 0.28f)))
                            noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                            fallbackTint = HazeTint(Color.Black.copy(alpha = 0.82f))
                        }
                    } else {
                        Modifier
                    }
                )
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = topScrimAlpha),
                        0.42f to Color.Black.copy(alpha = midScrimAlpha),
                        1.0f to Color.Black.copy(alpha = bottomScrimAlpha)
                    )
                )
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
                .pointerInput(reduceMotion) {
                    var lastDragDelta = 0f
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetY.value > dismissThresholdPx || lastDragDelta > 28f) {
                                onDismiss()
                            } else {
                                scope.launch {
                                    if (reduceMotion) dragOffsetY.snapTo(0f)
                                    else dragOffsetY.animateTo(0f, EuthopiarMotionTokens.SpringSheet)
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                if (reduceMotion) dragOffsetY.snapTo(0f)
                                else dragOffsetY.animateTo(0f, EuthopiarMotionTokens.SpringSheet)
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            lastDragDelta = dragAmount
                            val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                            scope.launch { dragOffsetY.snapTo(next) }
                        }
                    )
                }
        )

        // Layer B: Frameless Full-Width Cinema Stage (bottom-anchored with GPU-driven glide)
        val initialSeasonIdx = remember(seasonsList, selectedSeasonInPanel) {
            seasonsList.indexOf(selectedSeasonInPanel).coerceAtLeast(0)
        }
        val seasonStripState = rememberLazyListState(initialFirstVisibleItemIndex = initialSeasonIdx)
        var isActiveEpisodeVisibleInCurrentList by remember { mutableStateOf(true) }

        val showJumpToCurrentPill by remember(
            selectedSeasonInPanel,
            activeSeason,
            isActiveEpisodeVisibleInCurrentList
        ) {
            derivedStateOf {
                selectedSeasonInPanel != activeSeason || !isActiveEpisodeVisibleInCurrentList
            }
        }

        // Keep active season pill smoothly visible
        LaunchedEffect(selectedSeasonInPanel, seasonsList) {
            val seasonIdx = seasonsList.indexOf(selectedSeasonInPanel)
            if (seasonIdx >= 0) {
                val visible = seasonStripState.layoutInfo.visibleItemsInfo
                if (visible.none { it.index == seasonIdx }) {
                    seasonStripState.animateScrollToItem(seasonIdx.coerceAtLeast(0))
                }
            }
        }

        val topBottomPad = if (isLandscape) Dimens.spacing12 else Dimens.spacing16
        val horizontalEdgePad = Dimens.spacing24
        val enterTravelPx = with(density) { (if (isLandscape) 88.dp else 112.dp).toPx() }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(
                    if (!isLandscape) {
                        Modifier.heightIn(max = (screenHeightDp * 0.70f).dp)
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    val progress = openProgress.value.coerceIn(0f, 1f)
                    alpha = progress
                    translationY = if (reduceMotion) {
                        dragOffsetY.value
                    } else {
                        ((1f - progress) * enterTravelPx) + dragOffsetY.value
                    }
                }
                .navigationBarsPadding()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(bottom = topBottomPad)
        ) {
                // Drag-to-dismiss zone: centered grabber pill + editorial header row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(reduceMotion) {
                            var lastDragDelta = 0f
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffsetY.value > dismissThresholdPx || lastDragDelta > 28f) {
                                        onDismiss()
                                    } else {
                                        scope.launch {
                                            if (reduceMotion) dragOffsetY.snapTo(0f)
                                            else dragOffsetY.animateTo(0f, EuthopiarMotionTokens.SpringSheet)
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        if (reduceMotion) dragOffsetY.snapTo(0f)
                                        else dragOffsetY.animateTo(0f, EuthopiarMotionTokens.SpringSheet)
                                    }
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    lastDragDelta = dragAmount
                                    val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                                    scope.launch { dragOffsetY.snapTo(next) }
                                }
                            )
                        }
                ) {
                    EpisodeSelectorHeaderBar(
                        seriesTitle = seriesTitle,
                        isLandscape = isLandscape,
                        isLoading = isLoading,
                        selectedSeasonInPanel = selectedSeasonInPanel,
                        activeSeasonEpisodeCount = activeSeasonEpisodes.size,
                        activeSeason = activeSeason,
                        activeEpisode = activeEpisode,
                        showJumpToCurrentPill = showJumpToCurrentPill,
                        reduceMotion = reduceMotion,
                        horizontalEdgePad = horizontalEdgePad,
                        onJumpToCurrent = {
                            onInteraction()
                            if (selectedSeasonInPanel != activeSeason) {
                                onSeasonSelect(activeSeason)
                            }
                            scrollToActivePulse++
                        },
                        onDismiss = onDismiss,
                    )
                }

                Spacer(modifier = Modifier.height(if (isLandscape) Dimens.spacing8 else Dimens.spacing12))

                // Horizontal Season Strip (replaces the old nested popup dropdown completely)
                LazyRow(
                    state = seasonStripState,
                    contentPadding = PaddingValues(horizontal = horizontalEdgePad, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(
                        items = seasonsList,
                        key = { seasonNum -> "season_pill_$seasonNum" }
                    ) { seasonNum ->
                        val isSelected = seasonNum == selectedSeasonInPanel
                        val isWatchingSeason = seasonNum == activeSeason
                        SeasonPillChip(
                            seasonNumber = seasonNum,
                            isSelected = isSelected,
                            isWatchingSeason = isWatchingSeason,
                            onClick = {
                                onInteraction()
                                if (!isSelected) {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Throwable) {}
                                    onSeasonSelect(seasonNum)
                                }
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isLandscape) Dimens.spacing12 else Dimens.spacing12))

                // Episodes Carousel (Landscape) / Editorial List (Portrait) with directional season cross-slide
                AnimatedContent(
                    targetState = selectedSeasonInPanel,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            val forward = targetState >= initialState
                            val shiftPx = with(density) { 26.dp.roundToPx() }
                            (fadeIn(tween(200, easing = Motion.EaseOutQuint)) +
                                slideInHorizontally(tween(220, easing = Motion.EaseOutQuint)) {
                                    if (forward) shiftPx else -shiftPx
                                }) togetherWith (fadeOut(tween(120, easing = Motion.EaseOutQuint)) +
                                slideOutHorizontally(tween(130, easing = Motion.EaseOutQuint)) {
                                    if (forward) -shiftPx / 2 else shiftPx / 2
                                })
                        }
                    },
                    label = "cinemaSeasonEpisodesTransition",
                    modifier = Modifier.fillMaxWidth()
                ) { targetSeason ->
                    EpisodeSelectorSeasonContent(
                        targetSeason = targetSeason,
                        selectedSeasonInPanel = selectedSeasonInPanel,
                        isOpen = isOpen,
                        isLandscape = isLandscape,
                        screenHeightDp = screenHeightDp,
                        horizontalEdgePad = horizontalEdgePad,
                        episodes = episodes,
                        playbackMap = playbackMap,
                        fallbackBackdropUrl = fallbackBackdropUrl,
                        isLoading = isLoading,
                        activeSeason = activeSeason,
                        activeEpisode = activeEpisode,
                        scrollToActivePulse = scrollToActivePulse,
                        onActiveVisibilityChange = { isActiveEpisodeVisibleInCurrentList = it },
                        onInteraction = onInteraction,
                        onDismiss = onDismiss,
                        onEpisodeSelect = onEpisodeSelect,
                    )
                }
        }
    }
}

@Composable
private fun EpisodeSelectorHeaderBar(
    seriesTitle: String,
    isLandscape: Boolean,
    isLoading: Boolean,
    selectedSeasonInPanel: Int,
    activeSeasonEpisodeCount: Int,
    activeSeason: Int,
    activeEpisode: Int,
    showJumpToCurrentPill: Boolean,
    reduceMotion: Boolean,
    horizontalEdgePad: Dp,
    onJumpToCurrent: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.spacing4, bottom = Dimens.spacing4),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 3.5.dp)
                .clip(ShapeFull)
                .background(Color.White.copy(alpha = 0.28f))
        )
    }

    val headerTitle = seriesTitle.trim().ifBlank { "Episodes" }
    val countLabel = when {
        isLoading && activeSeasonEpisodeCount == 0 -> "Loading Season $selectedSeasonInPanel…"
        activeSeasonEpisodeCount == 1 -> "Season $selectedSeasonInPanel · 1 episode"
        activeSeasonEpisodeCount > 0 -> "Season $selectedSeasonInPanel · $activeSeasonEpisodeCount episodes"
        else -> "Season $selectedSeasonInPanel"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalEdgePad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
            modifier = Modifier
                .weight(1f)
                .padding(end = Dimens.spacing12)
        ) {
            Text(
                text = headerTitle,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (isLandscape) 18.sp else 20.sp,
                    lineHeight = if (isLandscape) 22.sp else 24.sp,
                    letterSpacing = (-0.3).sp,
                    color = Color.White,
                    shadow = PlayerTokens.VideoTextShadow
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )

            if (isLandscape) {
                Text(
                    text = countLabel,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                        color = EuthopiarColors.TextWhite54
                    ).tabularNumbers(),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            AnimatedVisibility(
                visible = showJumpToCurrentPill,
                enter = if (reduceMotion) {
                    fadeIn(snap())
                } else {
                    fadeIn(tween(170, easing = Motion.EaseOutQuint)) +
                        scaleIn(initialScale = 0.92f, animationSpec = tween(170, easing = Motion.EaseOutQuint))
                },
                exit = if (reduceMotion) {
                    fadeOut(snap())
                } else {
                    fadeOut(tween(130, easing = Motion.EaseOutQuint)) +
                        scaleOut(targetScale = 0.92f, animationSpec = tween(130, easing = Motion.EaseOutQuint))
                }
            ) {
                val jumpPressState = rememberLiquidPressState()
                val jumpPressProgress = animateLiquidPressProgress(jumpPressState.isPressed)
                Box(
                    modifier = Modifier
                        .heightIn(min = Dimens.minTouchTarget)
                        .playerPressable(
                            pressState = jumpPressState,
                            role = Role.Button,
                            onClickLabel = "Jump to currently playing episode S$activeSeason E$activeEpisode",
                            onClick = onJumpToCurrent
                        )
                        .tvFocusable(shape = PlayerTokens.RadiusPill),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .videoOverlayGlass(
                                shape = PlayerTokens.RadiusPill,
                                pressState = jumpPressState,
                                pressProgress = jumpPressProgress
                            )
                            .padding(horizontal = Dimens.spacing12),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Text(
                            text = "S$activeSeason E$activeEpisode",
                            style = PlayerTokens.PillText.copy(fontSize = 12.sp),
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            val closePressState = rememberLiquidPressState()
            val closePressProgress = animateLiquidPressProgress(closePressState.isPressed)
            Box(
                modifier = Modifier
                    .size(PlayerTokens.TouchTargetMin)
                    .playerPressable(
                        pressState = closePressState,
                        liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                        role = Role.Button,
                        onClickLabel = "Close Episodes",
                        onClick = onDismiss
                    )
                    .tvFocusable(shape = PlayerTokens.RadiusCircle),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .videoOverlayGlass(
                            shape = PlayerTokens.RadiusCircle,
                            pressState = closePressState,
                            pressProgress = closePressProgress
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (!isLandscape) {
        Text(
            text = countLabel,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                color = EuthopiarColors.TextWhite54
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = horizontalEdgePad)
        )
    }
}

@Composable
private fun EpisodeSelectorSeasonContent(
    targetSeason: Int,
    selectedSeasonInPanel: Int,
    isOpen: Boolean,
    isLandscape: Boolean,
    screenHeightDp: Int,
    horizontalEdgePad: Dp,
    episodes: List<EpisodeItem>,
    playbackMap: Map<Pair<Int, Int>, PlaybackHistoryEntity>,
    fallbackBackdropUrl: String?,
    isLoading: Boolean,
    activeSeason: Int,
    activeEpisode: Int,
    scrollToActivePulse: Int,
    onActiveVisibilityChange: (Boolean) -> Unit,
    onInteraction: () -> Unit,
    onDismiss: () -> Unit,
    onEpisodeSelect: (EpisodeItem) -> Unit,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val seasonEpisodes = remember(episodes, targetSeason) {
        episodes
            .filter { it.seasonNumber == targetSeason }
            .distinctBy { it.seasonNumber to it.episodeNumber }
            .sortedBy { it.episodeNumber }
    }

    val thumbHeight = remember(screenHeightDp) {
        (screenHeightDp * 0.40f).coerceIn(114f, 174f).dp
    }
    val thumbWidth = remember(thumbHeight) {
        thumbHeight * (16f / 9f)
    }
    val showLandscapeSynopsis = screenHeightDp >= 390

    if (isLoading && seasonEpisodes.isEmpty()) {
        if (isLandscape) {
            CinemaFilmstripSkeleton(
                thumbWidth = thumbWidth,
                thumbHeight = thumbHeight,
                horizontalPadding = horizontalEdgePad
            )
        } else {
            PortraitEpisodeListSkeleton(horizontalPadding = horizontalEdgePad)
        }
    } else if (seasonEpisodes.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isLandscape) thumbHeight + 48.dp else 140.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No episodes available for Season $targetSeason",
                color = EuthopiarColors.TextWhite72,
                style = PlayerTokens.SheetSubtitle
            )
        }
    } else {
        val leadingPeekPx = with(density) { 20.dp.roundToPx() }
        val targetActiveIdx = remember(seasonEpisodes, activeSeason, activeEpisode) {
            seasonEpisodes.indexOfFirst {
                it.seasonNumber == activeSeason && it.episodeNumber == activeEpisode
            }
        }
        val seasonListState = rememberLazyListState(
            initialFirstVisibleItemIndex = if (targetActiveIdx >= 0) targetActiveIdx else 0,
            initialFirstVisibleItemScrollOffset = if (targetActiveIdx > 0) -leadingPeekPx else 0
        )

        LaunchedEffect(isOpen, targetSeason, targetActiveIdx) {
            if (!isOpen) return@LaunchedEffect
            if (targetActiveIdx >= 0) {
                if (seasonListState.firstVisibleItemIndex != targetActiveIdx) {
                    seasonListState.scrollToItem(
                        index = targetActiveIdx,
                        scrollOffset = if (targetActiveIdx > 0) -leadingPeekPx else 0
                    )
                }
            } else if (seasonListState.firstVisibleItemIndex != 0) {
                seasonListState.scrollToItem(0)
            }
        }

        LaunchedEffect(seasonListState, targetSeason, selectedSeasonInPanel, targetActiveIdx) {
            if (targetSeason == selectedSeasonInPanel) {
                if (targetActiveIdx < 0) {
                    onActiveVisibilityChange(true)
                } else {
                    snapshotFlow {
                        val visible = seasonListState.layoutInfo.visibleItemsInfo
                        visible.isEmpty() || visible.any { it.index == targetActiveIdx }
                    }.collect { visible ->
                        onActiveVisibilityChange(visible)
                    }
                }
            }
        }

        LaunchedEffect(scrollToActivePulse) {
            if (scrollToActivePulse > 0 && targetSeason == selectedSeasonInPanel && targetActiveIdx >= 0) {
                seasonListState.animateScrollToItem(
                    index = targetActiveIdx,
                    scrollOffset = if (targetActiveIdx > 0) -leadingPeekPx else 0
                )
            }
        }

        if (isLandscape) {
            LazyRow(
                state = seasonListState,
                contentPadding = PaddingValues(horizontal = horizontalEdgePad),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(
                    items = seasonEpisodes,
                    key = { ep -> "ep_card_${ep.seasonNumber}_${ep.episodeNumber}" }
                ) { episodeItem ->
                    val isNowPlaying = activeSeason == episodeItem.seasonNumber &&
                        activeEpisode == episodeItem.episodeNumber
                    val historyEntry = playbackMap[episodeItem.seasonNumber to episodeItem.episodeNumber]
                    val isCompleted = historyEntry?.isCompleted == true
                    val watchProgress = if (historyEntry != null && historyEntry.durationMs > 0L) {
                        (historyEntry.currentPositionMs.toFloat() / historyEntry.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val remainingMinutes = remember(historyEntry, isCompleted, watchProgress) {
                        if (!isCompleted && watchProgress > 0.03f && historyEntry != null && historyEntry.durationMs > 0L) {
                            val remMs = (historyEntry.durationMs - historyEntry.currentPositionMs).coerceAtLeast(0L)
                            val mins = (remMs / 60_000L).toInt()
                            if (mins >= 1) "${mins}m left" else null
                        } else null
                    }

                    CinemaEpisodeFilmstripCard(
                        episode = episodeItem,
                        fallbackBackdropUrl = fallbackBackdropUrl,
                        thumbWidth = thumbWidth,
                        thumbHeight = thumbHeight,
                        showSynopsis = showLandscapeSynopsis,
                        isNowPlaying = isNowPlaying,
                        isCompleted = isCompleted,
                        watchProgress = watchProgress,
                        remainingLabel = remainingMinutes,
                        onClick = {
                            onInteraction()
                            if (isNowPlaying) {
                                onDismiss()
                            } else {
                                try {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                } catch (_: Throwable) {}
                                onEpisodeSelect(episodeItem)
                            }
                        }
                    )
                }
            }
        } else {
            LazyColumn(
                state = seasonListState,
                contentPadding = PaddingValues(
                    start = horizontalEdgePad,
                    end = horizontalEdgePad,
                    bottom = Dimens.spacing12
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(
                    items = seasonEpisodes,
                    key = { ep -> "ep_row_${ep.seasonNumber}_${ep.episodeNumber}" }
                ) { episodeItem ->
                    val isNowPlaying = activeSeason == episodeItem.seasonNumber &&
                        activeEpisode == episodeItem.episodeNumber
                    val historyEntry = playbackMap[episodeItem.seasonNumber to episodeItem.episodeNumber]
                    val isCompleted = historyEntry?.isCompleted == true
                    val watchProgress = if (historyEntry != null && historyEntry.durationMs > 0L) {
                        (historyEntry.currentPositionMs.toFloat() / historyEntry.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    PortraitCinemaEpisodeRow(
                        episode = episodeItem,
                        fallbackBackdropUrl = fallbackBackdropUrl,
                        isNowPlaying = isNowPlaying,
                        isCompleted = isCompleted,
                        watchProgress = watchProgress,
                        onClick = {
                            onInteraction()
                            if (isNowPlaying) {
                                onDismiss()
                            } else {
                                try {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                } catch (_: Throwable) {}
                                onEpisodeSelect(episodeItem)
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * Tactile horizontal Season capsule pill.
 * Active season renders as crisp Luminous White for effortless figure-ground hierarchy;
 * inactive seasons use directional viscoelastic Video-Overlay Glass with a subtle dot on the playing season.
 */
@Composable
private fun SeasonPillChip(
    seasonNumber: Int,
    isSelected: Boolean,
    isWatchingSeason: Boolean,
    onClick: () -> Unit
) {
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(pressState.isPressed, enabled = !isSelected)

    Box(
        modifier = Modifier
            .height(42.dp)
            .playerPressable(
                isWhiteElement = isSelected,
                pressState = if (isSelected) null else pressState,
                role = Role.Tab,
                onClickLabel = "Season $seasonNumber",
                onClick = onClick
            )
            .tvFocusable(shape = PlayerTokens.RadiusPill),
        contentAlignment = Alignment.Center
    ) {
        val pillModifier = if (isSelected) {
            Modifier
                .height(34.dp)
                .clip(PlayerTokens.RadiusPill)
                .background(Color.White)
                .padding(horizontal = 16.dp)
        } else {
            Modifier
                .height(34.dp)
                .videoOverlayGlass(
                    shape = PlayerTokens.RadiusPill,
                    pressState = pressState,
                    pressProgress = pressProgress
                )
                .padding(horizontal = 16.dp)
        }

        Row(
            modifier = pillModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isWatchingSeason && !isSelected) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.90f))
                )
            }
            Text(
                text = "Season $seasonNumber",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    letterSpacing = (-0.1).sp,
                    color = if (isSelected) PlayerTokens.LabelDark else EuthopiarColors.TextWhite82
                ).tabularNumbers(),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Widescreen 16:9 Cinema Filmstrip Card for landscape browsing.
 * Features an optical top-edge catchlight rim, subtle bottom vignette for badge legibility,
 * animated micro-equalizer on the active episode, bottom watch-progress rail, and crisp tactile press-in.
 */
@Composable
private fun CinemaEpisodeFilmstripCard(
    episode: EpisodeItem,
    fallbackBackdropUrl: String?,
    thumbWidth: Dp,
    thumbHeight: Dp,
    showSynopsis: Boolean,
    isNowPlaying: Boolean,
    isCompleted: Boolean,
    watchProgress: Float,
    remainingLabel: String?,
    onClick: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.968f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "episodeFilmstripCardScale"
    )
    val pressWashAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.10f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(110),
        label = "episodeFilmstripCardWash"
    )

    val resolvedThumbnail = episode.thumbnail?.takeIf { it.isNotBlank() }
        ?: fallbackBackdropUrl?.takeIf { it.isNotBlank() }
    val cleanTitle = remember(episode.episodeNumber, episode.title) {
        formatCleanEpisodeTitle(episode.episodeNumber, episode.title)
    }
    val durationLabel = remember(episode.duration) {
        episode.duration?.trim()?.takeIf { it.isNotBlank() }
    }
    val cornerBadgeText = remainingLabel ?: durationLabel
    val cardShape = remember { RoundedCornerShape(14.dp) }

    Column(
        modifier = Modifier
            .width(thumbWidth)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .tvFocusable(shape = cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Play Episode ${episode.episodeNumber}: $cleanTitle",
                onClick = onClick
            )
    ) {
        // 16:9 Widescreen Thumbnail Stage
        Box(
            modifier = Modifier
                .width(thumbWidth)
                .height(thumbHeight)
                .clip(cardShape)
                .background(Color(0xFF141418))
                .drawWithCache {
                    val outline = cardShape.createOutline(size, layoutDirection, this)
                    val path = Path().apply { addOutline(outline) }
                    val strokePx = (if (isNowPlaying) 1.5.dp else 0.85.dp).toPx()
                    val rimBrush = if (isNowPlaying) {
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.96f),
                            1.0f to Color.White.copy(alpha = 0.72f)
                        )
                    } else {
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.28f),
                            0.40f to Color.White.copy(alpha = 0.08f),
                            1.0f to Color.White.copy(alpha = 0.12f)
                        )
                    }
                    onDrawWithContent {
                        drawContent()
                        clipPath(path) {
                            drawPath(
                                path = path,
                                brush = rimBrush,
                                style = Stroke(width = strokePx * 2f)
                            )
                        }
                    }
                }
        ) {
            AppAsyncImage(
                model = resolvedThumbnail,
                contentDescription = cleanTitle,
                contentScale = ContentScale.Crop,
                titleForFallback = "E${episode.episodeNumber}",
                modifier = Modifier.fillMaxSize()
            )

            // Bottom subtle vignette for razor-sharp badge & progress bar legibility
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.45f)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.66f)
                        )
                    )
            )

            // Subtle tactile press wash
            if (pressWashAlpha > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = pressWashAlpha))
                )
            }

            // Top-Left Badge: Animated micro-equalizer "PLAYING" or minimal "E04" tag
            if (isNowPlaying) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(ShapeFull)
                        .background(Color.Black.copy(alpha = 0.76f))
                        .border(HairlineWidth, Color.White.copy(alpha = 0.30f), ShapeFull)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    PlayingEqualizerBars(reduceMotion = reduceMotion)
                    Text(
                        text = "PLAYING",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp,
                            letterSpacing = 0.7.sp,
                            color = Color.White
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(ShapeXS)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(HairlineWidth, Color.White.copy(alpha = 0.16f), ShapeXS)
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "E${episode.episodeNumber}",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            color = Color.White.copy(alpha = 0.94f)
                        ).tabularNumbers(),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Bottom-Right Status Pill: Watched check circle, remaining time, or duration
            if (isCompleted) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Watched",
                        tint = PlayerTokens.LabelDark,
                        modifier = Modifier.size(13.dp)
                    )
                }
            } else if (cornerBadgeText != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = 8.dp,
                            bottom = if (watchProgress > 0.03f) 10.dp else 8.dp
                        )
                        .clip(ShapeXS)
                        .background(Color.Black.copy(alpha = 0.78f))
                        .border(HairlineWidth, Color.White.copy(alpha = 0.14f), ShapeXS)
                        .padding(horizontal = 6.dp, vertical = 2.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cornerBadgeText,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            color = Color.White
                        ).tabularNumbers(),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Bottom Edge Watch Progress Rail
            if (!isCompleted && watchProgress > 0.03f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomStart)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(watchProgress)
                            .fillMaxHeight()
                            .background(Color.White)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(9.dp))

        // Crisp Editorial Metadata Below Thumbnail
        Text(
            text = cleanTitle,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = if (isNowPlaying) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                letterSpacing = (-0.15).sp,
                color = Color.White
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        Spacer(modifier = Modifier.height(2.dp))

        val secondaryLine = remember(isNowPlaying, isCompleted, watchProgress, episode.episodeNumber, durationLabel) {
            when {
                isNowPlaying -> if (durationLabel != null) "Playing now · $durationLabel" else "Playing now"
                isCompleted -> "Episode ${episode.episodeNumber} · Watched"
                watchProgress > 0.03f -> "Episode ${episode.episodeNumber} · ${(watchProgress * 100f).roundToInt()}%"
                else -> if (durationLabel != null) "Episode ${episode.episodeNumber} · $durationLabel" else "Episode ${episode.episodeNumber}"
            }
        }
        Text(
            text = secondaryLine,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = if (isNowPlaying) FontWeight.Medium else FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                color = if (isNowPlaying) EuthopiarColors.TextWhite96 else EuthopiarColors.TextWhite72
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        val synopsis = episode.description?.trim()?.takeIf { it.isNotBlank() }
        if (showSynopsis && synopsis != null) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = synopsis,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = EuthopiarColors.TextWhite54
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp)
            )
        }
    }
}

/**
 * Wide editorial row for portrait player orientation, sharing the same visual tokens as the filmstrip.
 */
@Composable
private fun PortraitCinemaEpisodeRow(
    episode: EpisodeItem,
    fallbackBackdropUrl: String?,
    isNowPlaying: Boolean,
    isCompleted: Boolean,
    watchProgress: Float,
    onClick: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val rowScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) 0.975f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "portraitEpRowScale"
    )
    val resolvedThumbnail = episode.thumbnail?.takeIf { it.isNotBlank() }
        ?: fallbackBackdropUrl?.takeIf { it.isNotBlank() }
    val cleanTitle = remember(episode.episodeNumber, episode.title) {
        formatCleanEpisodeTitle(episode.episodeNumber, episode.title)
    }
    val durationLabel = remember(episode.duration) {
        episode.duration?.trim()?.takeIf { it.isNotBlank() }
    }
    val thumbShape = remember { RoundedCornerShape(10.dp) }
    val rowShape = remember { RoundedCornerShape(14.dp) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = rowScale
                scaleY = rowScale
            }
            .clip(rowShape)
            .background(
                when {
                    isPressed -> Color.White.copy(alpha = 0.11f)
                    isNowPlaying -> Color.White.copy(alpha = 0.09f)
                    else -> Color.White.copy(alpha = 0.03f)
                }
            )
            .border(
                width = HairlineWidth,
                color = if (isNowPlaying) Color.White.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.08f),
                shape = rowShape
            )
            .tvFocusable(shape = rowShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = "Play Episode ${episode.episodeNumber}: $cleanTitle",
                onClick = onClick
            )
            .padding(Dimens.spacing8),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .height(76.dp)
                .clip(thumbShape)
                .background(Color(0xFF141418))
                .border(
                    width = if (isNowPlaying) 1.5.dp else HairlineWidth,
                    color = if (isNowPlaying) Color.White else PlayerTokens.StandardGlassBorder,
                    shape = thumbShape
                )
        ) {
            AppAsyncImage(
                model = resolvedThumbnail,
                contentDescription = cleanTitle,
                contentScale = ContentScale.Crop,
                titleForFallback = "E${episode.episodeNumber}",
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(ShapeXS)
                    .background(Color.Black.copy(alpha = 0.74f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isNowPlaying) {
                    PlayingEqualizerBars(reduceMotion = reduceMotion)
                } else {
                    Text(
                        text = "E${episode.episodeNumber}",
                        style = PlayerTokens.TooltipLabel.copy(fontSize = 10.sp).tabularNumbers(),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (isCompleted) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Watched",
                        tint = PlayerTokens.LabelDark,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            if (!isCompleted && watchProgress > 0.03f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomStart)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(watchProgress)
                            .fillMaxHeight()
                            .background(Color.White)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(Dimens.spacing12))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = cleanTitle,
                style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = when {
                    isNowPlaying -> if (durationLabel != null) "Playing now · $durationLabel" else "Playing now"
                    isCompleted -> "Episode ${episode.episodeNumber} · Watched"
                    else -> if (durationLabel != null) "Episode ${episode.episodeNumber} · $durationLabel" else "Episode ${episode.episodeNumber}"
                },
                style = PlayerTokens.RowMeta.tabularNumbers(),
                color = if (isNowPlaying) EuthopiarColors.TextWhite96 else EuthopiarColors.TextWhite72,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val synopsis = episode.description?.trim()?.takeIf { it.isNotBlank() }
            if (synopsis != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = synopsis,
                    style = PlayerTokens.RowMeta.copy(fontSize = 11.5.sp, lineHeight = 15.sp),
                    color = EuthopiarColors.TextWhite54,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Micro 3-bar living audio equalizer indicator for the active episode.
 */
@Composable
private fun PlayingEqualizerBars(reduceMotion: Boolean) {
    if (reduceMotion) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(1.5.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.height(9.dp)
        ) {
            Box(Modifier.width(2.dp).height(5.dp).clip(ShapeFull).background(Color.White))
            Box(Modifier.width(2.dp).height(9.dp).clip(ShapeFull).background(Color.White))
            Box(Modifier.width(2.dp).height(6.dp).clip(ShapeFull).background(Color.White))
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "playingEqBars")
    val b1 = transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eqBar1"
    )
    val b2 = transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eqBar2"
    )
    val b3 = transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(380, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eqBar3"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(9.dp)
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(9.dp)
                .graphicsLayer {
                    scaleY = b1.value
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(ShapeFull)
                .background(Color.White)
        )
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(9.dp)
                .graphicsLayer {
                    scaleY = b2.value
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(ShapeFull)
                .background(Color.White)
        )
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(9.dp)
                .graphicsLayer {
                    scaleY = b3.value
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(ShapeFull)
                .background(Color.White)
        )
    }
}

/**
 * Matching 16:9 horizontal filmstrip skeleton while fetching a newly selected season.
 */
@Composable
private fun CinemaFilmstripSkeleton(
    thumbWidth: Dp,
    thumbHeight: Dp,
    horizontalPadding: Dp
) {
    val reduceMotion = LocalReduceMotion.current
    val pulseAlpha = if (reduceMotion) {
        0.10f
    } else {
        val transition = rememberInfiniteTransition(label = "epFilmstripSkeleton")
        val v by transition.animateFloat(
            initialValue = 0.06f,
            targetValue = 0.14f,
            animationSpec = infiniteRepeatable(tween(750, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "skeletonAlpha"
        )
        v
    }
    val cardShape = remember { RoundedCornerShape(14.dp) }

    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = false,
        modifier = Modifier.fillMaxWidth()
    ) {
        items(4) {
            Column(modifier = Modifier.width(thumbWidth)) {
                Box(
                    modifier = Modifier
                        .width(thumbWidth)
                        .height(thumbHeight)
                        .clip(cardShape)
                        .background(Color.White.copy(alpha = pulseAlpha))
                )
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(14.dp)
                        .clip(ShapeS)
                        .background(Color.White.copy(alpha = pulseAlpha))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.42f)
                        .height(11.dp)
                        .clip(ShapeS)
                        .background(Color.White.copy(alpha = pulseAlpha * 0.8f))
                )
            }
        }
    }
}

@Composable
private fun PortraitEpisodeListSkeleton(horizontalPadding: Dp) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
    ) {
        repeat(3) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(Dimens.spacing8),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(136.dp)
                        .height(76.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.09f))
                )
                Spacer(modifier = Modifier.width(Dimens.spacing12))
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(14.dp)
                            .clip(ShapeS)
                            .background(Color.White.copy(alpha = 0.09f))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(11.dp)
                            .clip(ShapeS)
                            .background(Color.White.copy(alpha = 0.07f))
                    )
                }
            }
        }
    }
}

private fun formatCleanEpisodeTitle(episodeNumber: Int, rawTitle: String): String {
    val trimmed = rawTitle.trim()
    return when {
        trimmed.matches(Regex("""^(?:Episode\s+)?$episodeNumber[:.\s\-–—]+.*""", RegexOption.IGNORE_CASE)) -> trimmed
        trimmed.isBlank() -> "Episode $episodeNumber"
        else -> "$episodeNumber. $trimmed"
    }
}
