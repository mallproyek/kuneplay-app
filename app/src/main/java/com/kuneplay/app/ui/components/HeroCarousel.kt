package com.kuneplay.app.ui.components

import android.content.res.Configuration
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import com.kuneplay.app.ui.theme.Accent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import com.kuneplay.app.ui.icons.LucideIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import com.kuneplay.app.R
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.ui.details.PlaybackActionState
import com.kuneplay.app.ui.details.PlaybackTargetHelper
import com.kuneplay.app.ui.details.localizedLabel
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.Background
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.HairlineWidth
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.rememberReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.adaptiveGlassSurface
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.glassElevationShadow
import com.kuneplay.app.ui.theme.liquidButtonIconMotion
import com.kuneplay.app.ui.theme.liquidButtonLabelMotion
import com.kuneplay.app.ui.theme.liquidGlassPressable
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import com.kuneplay.app.ui.util.TrimTransparentTransformation
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HERO_BACKGROUND_PARALLAX = 0.017f
private const val HERO_BACKGROUND_BASE_SCALE = 1.035f
private const val HERO_CONTENT_PARALLAX = 0.18f
private const val HERO_SWIPE_THRESHOLD_FRACTION = 0.16f
private const val HERO_SWIPE_VELOCITY_THRESHOLD = 300f
private const val AUTO_ADVANCE_DURATION_MS = 10000L

/**
 * Flagship Cinematic Hero Carousel Overhaul matching Part 1 - Part 7 design specifications.
 *
 * Global Visual Language:
 * - Bold, minimal, modern, cinematic atmosphere.
 * - Deep artwork field with top safe legibility scrim & multi-stop bottom melt to near-black background.
 * - Soft color haze blob behind lower hero subtly derived from the slide's dominant color tone.
 * - Studio ClearLogo with text fallback in 28-30sp medium wide tracking.
 * - Wrapping row of small glass chips (24px tall, 8px radius, 11sp, 6px gaps, outline icons, no colors).
 * - White primary pill button (48px tall, weight 1f, 15sp medium dark text, dark play icon).
 * - Glass secondary pill button (48px tall, 20px padding, outline info icon, 14sp regular text).
 * - Thin 2px progress bar (white 18% track, white 90% fill, 11sp muted minutes-left label).
 * - Centered thin 2px pagination segments (28px active with auto-advance fill, 16px inactive).
 * - 60fps hardware-accelerated stagger motion on slide transitions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HeroCarousel(
    items: List<MediaItem>,
    onPlayClick: (MediaItem, PlaybackHistoryEntity?) -> Unit,
    onDetailsClick: (MediaItem) -> Unit,
    onBookmarkClick: (MediaItem) -> Unit,
    playbackMap: Map<String, PlaybackHistoryEntity> = emptyMap(),
    bookmarkedIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
    pagerState: PagerState = rememberPagerState(
        initialPage = if (items.size > 1) (1000 / 2) * items.size else 0,
        pageCount = { if (items.size > 1) items.size * 1000 else items.size.coerceAtLeast(1) }
    ),
    isOffScreen: Boolean = false,
    isFeedScrolling: () -> Boolean = { false },
    playFocusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    stretchPx: () -> Float = { 0f },
    scrollOffsetPx: () -> Float = { 0f },
) {
    if (items.isEmpty()) return

    val configuration = LocalConfiguration.current
    val reduceMotion = rememberReduceMotion()
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    val windowDimensions = rememberWindowDimensions()

    // Responsive carousel height: generous portrait poster framing while keeping Continue Watching visible on launch
    val carouselHeight = when {
        windowDimensions.isTV -> (configuration.screenHeightDp * 0.60f + 40f).coerceIn(480f, 600f).dp
        windowDimensions.isCompactHeight -> (configuration.screenHeightDp * 0.72f).coerceIn(240f, 320f).dp
        windowDimensions.isTablet -> (configuration.screenHeightDp * 0.52f).coerceIn(390f, 500f).dp
        else -> (configuration.screenHeightDp * 0.56f + 16f).coerceIn(445f, 525f).dp
    }
    val contentBottomPadding = if (windowDimensions.isCompactHeight) 6.dp else 10.dp
    val heroWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val maxStretchPx = with(density) { 180.dp.toPx() }

    val heroHazeState = remember { HazeState() }
    var hasFocus by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Auto-advance progress timer for active pagination segment fill
    val autoAdvanceProgress = remember { Animatable(0f) }
    var isUserTouching by remember { mutableStateOf(false) }
    var lastPage by remember { mutableStateOf(pagerState.currentPage) }

    // Auto-advance loop: 10 seconds vsync-synced, pausing on interaction, feed scrolling, backgrounded, or reduce motion
    LaunchedEffect(items.size, reduceMotion, hasFocus, isOffScreen, pagerState.currentPage, isUserTouching) {
        if (pagerState.currentPage != lastPage) {
            lastPage = pagerState.currentPage
            autoAdvanceProgress.snapTo(0f)
        }
        if (!reduceMotion && items.size > 1 && !isOffScreen && !isUserTouching && !hasFocus) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { pagerState.isScrollInProgress || isFeedScrolling() }.first { !it }
                val remainingFraction = (1f - autoAdvanceProgress.value).coerceIn(0f, 1f)
                val remainingDuration = (AUTO_ADVANCE_DURATION_MS * remainingFraction).roundToInt().coerceAtLeast(1)

                autoAdvanceProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = remainingDuration,
                        easing = LinearEasing
                    )
                )

                snapshotFlow { pagerState.isScrollInProgress || isFeedScrolling() || hasFocus || isUserTouching }.first { !it }

                if (!hasFocus && !isOffScreen && !isUserTouching) {
                    val nextPage = pagerState.currentPage + 1
                    if (nextPage < pagerState.pageCount) {
                        try {
                            pagerState.animateScrollToPage(
                                nextPage,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                            )
                        } finally {
                            if (abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                                withContext(NonCancellable) {
                                    val settleTarget = (pagerState.currentPage + pagerState.currentPageOffsetFraction.roundToInt())
                                        .coerceIn(0, pagerState.pageCount - 1)
                                    pagerState.scrollToPage(settleTarget)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Snap to virtual middle page on initial setup for bidirectional infinity
    LaunchedEffect(items.size) {
        if (items.size > 1 && pagerState.currentPage == 0 && pagerState.pageCount > items.size) {
            val middlePage = (pagerState.pageCount / (2 * items.size)) * items.size
            pagerState.scrollToPage(middlePage)
        }
    }

    // Multi-plane visible layer calculation
    val currentVirtualPage = pagerState.currentPage
    val visiblePages = listOf(
        currentVirtualPage,
        currentVirtualPage - 1,
        currentVirtualPage + 1,
    ).distinct()
        .mapNotNull { page ->
            if (page !in 0 until pagerState.pageCount) return@mapNotNull null
            val pageOffset = heroPageOffset(pagerState, page)
            val visibility = (1f - abs(pageOffset)).coerceIn(0f, 1f)
            if (visibility <= 0f) {
                null
            } else {
                val actualIndex = if (items.isNotEmpty()) {
                    ((page % items.size) + items.size) % items.size
                } else 0
                HeroPageLayer(
                    page = page,
                    itemIndex = actualIndex,
                    visibility = visibility,
                    offset = pageOffset,
                )
            }
        }
        .sortedBy(HeroPageLayer::page)

    val currentActualIndex = if (items.isNotEmpty()) {
        ((currentVirtualPage % items.size) + items.size) % items.size
    } else 0
    val currentSlideItem = items.getOrNull(currentActualIndex)

    // Soft color haze derived from current slide's identity via genuine poster swatch extraction
    val targetHazeColor = if (currentSlideItem != null) {
        rememberPosterTint(
            itemId = currentSlideItem.id,
            imageUrl = currentSlideItem.backdropUrl ?: currentSlideItem.posterUrl,
            fallbackColor = EuthopiarColors.AmbientIndigo
        )
    } else EuthopiarColors.AmbientIndigo
    val animatedHazeColor by animateColorAsState(
        targetValue = targetHazeColor,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 600, easing = LinearOutSlowInEasing),
        label = "heroSlideHazeColor"
    )

    val isAmoled = LocalAmoledMode.current
    val baseBg = if (isAmoled) Color.Black else Background

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heroStretchHeight(carouselHeight, stretchPx)
            .background(baseBg)
            .onFocusChanged { hasFocus = it.hasFocus }
    ) {
        // Clipped & swipeable carousel planes (Backdrop Artwork, Logo/Chips/Progress HUD, Pagination)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .heroPagerGesture(
                    pagerState = pagerState,
                    itemCount = items.size,
                    coroutineScope = coroutineScope,
                    reduceMotion = reduceMotion,
                    onUserTouchChange = { isUserTouching = it },
                )
                .clipToBounds()
        ) {
            // Keep Compose's Pager layout measurements fully active in the background
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = false,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.001f },
            ) {
                Box(modifier = Modifier.fillMaxSize())
            }

            // ==========================================
            // Plane 1: Backdrop Artwork Field & Contrast Scrims
            // ==========================================
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = heroHazeState)
            ) {
                visiblePages.forEach { layer ->
                    key(layer.page) {
                        val item = items[layer.itemIndex]
                        val isCurrentItem = layer.page == currentVirtualPage

                        HeroBackdropLayer(
                            layer = layer,
                            item = item,
                            heroWidthPx = heroWidthPx,
                            isCurrentItem = isCurrentItem,
                            isOffScreen = isOffScreen,
                            isFeedScrolling = isFeedScrolling,
                            reduceMotion = reduceMotion,
                            scrollOffsetPx = scrollOffsetPx
                        )
                    }
                }
                HeroScrimsOverlay(
                    baseBg = baseBg,
                    animatedHazeColor = animatedHazeColor,
                    isAmoled = isAmoled,
                    carouselHeight = carouselHeight
                )
            }

            // ==========================================
            // Planes 2 & 4: Sliding HUD Metadata & Pagination
            // ==========================================
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .heroStretchContentCompress(stretchPx, maxStretchPx)
            ) {
                visiblePages.forEach { layer ->
                    key(layer.page) {
                        val item = items[layer.itemIndex]
                        val isCurrentItem = layer.page == currentVirtualPage

                        HeroHudContent(
                            layer = layer,
                            item = item,
                            isCurrentItem = isCurrentItem,
                            playbackHistory = playbackMap[item.id],
                            itemsCount = items.size,
                            heroHazeState = heroHazeState,
                            heroWidthPx = heroWidthPx,
                            scrollOffsetPx = scrollOffsetPx,
                            contentBottomPadding = contentBottomPadding,
                            reduceMotion = reduceMotion
                        )
                    }
                }

                // ==========================================
                // Plane 4: Vertical Right-Edge Pagination Track
                // ==========================================
                if (items.size > 1) {
                    HeroPagination(
                        itemsCount = items.size,
                        currentVirtualPage = currentVirtualPage,
                        progressProvider = { autoAdvanceProgress.value },
                        reduceMotion = reduceMotion,
                        currentPageOffsetFractionProvider = { pagerState.currentPageOffsetFraction },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(top = 56.dp, bottom = 104.dp, end = 5.dp)
                    )
                }
            }
        }

        // ==========================================
        // Plane 3: Delinked Stationary Foreground Action Row (Depth separation & zero swipe conflict/clipping)
        // ==========================================
        if (currentSlideItem != null) {
            val windowDimensions = rememberWindowDimensions()
            val currentPlayback = playbackMap[currentSlideItem.id]
            val isCurrentBookmarked = bookmarkedIds.contains(currentSlideItem.id)
            val isCurrentResuming = remember(currentSlideItem.id, currentSlideItem.type, currentPlayback) {
                PlaybackTargetHelper.resolveActionState(currentPlayback, currentSlideItem.type) is PlaybackActionState.Resume
            }
            val resumeBottomReserve by animateDpAsState(
                targetValue = if (isCurrentResuming) 28.dp else 0.dp,
                animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationMicro),
                label = "heroResumeRowReserve"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        clip = false
                        alpha = (1f - (scrollOffsetPx() / 320.dp.toPx())).coerceIn(0f, 1f)
                    }
                    .heroStretchContentCompress(stretchPx, maxStretchPx)
            ) {
                HeroStationaryActionRow(
                    item = currentSlideItem,
                    playbackHistory = currentPlayback,
                    isBookmarked = isCurrentBookmarked,
                    heroHazeState = heroHazeState,
                    ambientGlowColor = animatedHazeColor,
                    playFocusRequester = playFocusRequester,
                    reduceMotion = reduceMotion,
                    onPlayClick = onPlayClick,
                    onDetailsClick = onDetailsClick,
                    onBookmarkClick = onBookmarkClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (windowDimensions.isWideViewport) {
                                Modifier.widthIn(max = 580.dp)
                            } else Modifier
                        )
                        .align(Alignment.BottomStart)
                        .adaptiveHorizontalSafePadding(
                            baseStart = windowDimensions.horizontalMargin,
                            baseEnd = windowDimensions.horizontalMargin
                        )
                        .padding(bottom = contentBottomPadding + resumeBottomReserve)
                )
            }
        }
    }
}

/**
 * Floating HUD Content block for a carousel slide with staggered element entrance.
 * Action buttons sit on a separate stationary foreground layer ([HeroStationaryActionRow]) so
 * slides transition cleanly beneath them without button clip/drag interference.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxScope.HeroHudContent(
    layer: HeroPageLayer,
    item: MediaItem,
    isCurrentItem: Boolean,
    playbackHistory: PlaybackHistoryEntity?,
    itemsCount: Int,
    heroHazeState: HazeState,
    heroWidthPx: Float,
    scrollOffsetPx: () -> Float,
    contentBottomPadding: androidx.compose.ui.unit.Dp,
    reduceMotion: Boolean
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val tenDpPx = with(density) { 10.dp.toPx() }

    val absOffset = abs(layer.offset)
    val enterFraction = (1f - absOffset).coerceIn(0f, 1f)
    // Outgoing elements fade out quickly (~150ms equivalent in transition)
    val outgoingAlpha = (1f - absOffset * 2.5f).coerceIn(0f, 1f)

    // Stagger calculations for incoming elements: logo -> chips (+40ms) -> actions (+80ms) -> progress (+120ms)
    val logoStagger = if (reduceMotion) enterFraction else ((enterFraction - 0.15f) / 0.65f).coerceIn(0f, 1f)
    val logoAlpha = if (isCurrentItem) outgoingAlpha.coerceAtLeast(logoStagger) else logoStagger
    val logoRise = if (reduceMotion) 0f else (1f - logoStagger) * tenDpPx

    val chipsStagger = if (reduceMotion) enterFraction else ((enterFraction - 0.25f) / 0.65f).coerceIn(0f, 1f)
    val chipsAlpha = if (isCurrentItem) outgoingAlpha.coerceAtLeast(chipsStagger) else chipsStagger
    val chipsRise = if (reduceMotion) 0f else (1f - chipsStagger) * tenDpPx

    val progressStagger = if (reduceMotion) enterFraction else ((enterFraction - 0.45f) / 0.55f).coerceIn(0f, 1f)
    val progressAlpha = if (isCurrentItem) outgoingAlpha.coerceAtLeast(progressStagger) else progressStagger
    val progressRise = if (reduceMotion) 0f else (1f - progressStagger) * tenDpPx

    val actionState = remember(item.id, playbackHistory) {
        PlaybackTargetHelper.resolveActionState(playbackHistory, item.type)
    }

    val windowDimensions = rememberWindowDimensions()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (windowDimensions.isWideViewport) {
                    Modifier.widthIn(max = 580.dp)
                } else Modifier
            )
            .align(Alignment.BottomStart)
            .adaptiveHorizontalSafePadding(
                baseStart = windowDimensions.horizontalMargin,
                baseEnd = windowDimensions.horizontalMargin
            )
            .padding(bottom = contentBottomPadding)
            .graphicsLayer {
                val scrollExitAlpha = (1f - (scrollOffsetPx() / 320.dp.toPx())).coerceIn(0f, 1f)
                alpha = scrollExitAlpha
                translationX = -layer.offset * heroWidthPx * HERO_CONTENT_PARALLAX
            },
        horizontalAlignment = Alignment.Start
    ) {
        // 1. Studio ClearLogo (or Text Fallback)
        var isLogoError by remember(item.logoUrl) { mutableStateOf(false) }
        val maxLogoWidth = if (windowDimensions.isWideViewport) {
            minOf((configuration.screenWidthDp * 0.45f).dp, 420.dp)
        } else {
            (configuration.screenWidthDp * 0.70f).dp
        }
        Box(
            modifier = Modifier
                .graphicsLayer {
                    alpha = logoAlpha
                    translationY = logoRise
                }
                .padding(bottom = if (windowDimensions.isCompactHeight) 8.dp else 12.dp)
        ) {
            if (!item.logoUrl.isNullOrBlank() && !isLogoError) {
                val context = LocalContext.current
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.logoUrl)
                        .crossfade(true)
                        .transformations(TrimTransparentTransformation())
                        .build(),
                    contentDescription = item.title,
                    modifier = Modifier
                        .heightIn(
                            min = if (windowDimensions.isCompactHeight) 32.dp else 40.dp,
                            max = if (windowDimensions.isCompactHeight) 48.dp else 64.dp
                        )
                        .widthIn(max = maxLogoWidth),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    onError = { isLogoError = true }
                )
            } else {
                Text(
                    text = item.title,
                    style = AppTypography.displayHero.copy(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 28.sp,
                        letterSpacing = (-0.01).em
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics {
                        contentDescription = item.title
                    }
                )
            }
        }

        // 2. Metadata Row (pill-free shadowed inline strip, missing fields hidden)
        Box(
            modifier = Modifier
                .graphicsLayer {
                    alpha = chipsAlpha
                    translationY = chipsRise
                }
                .padding(bottom = Dimens.spacing12)
        ) {
            HeroMetadataChips(
                year = item.year,
                type = item.type,
                quality = item.quality,
                contentRating = item.contentRating,
                imdbRating = item.rating,
                rottenTomatoesRating = item.rottenTomatoesRating,
                hazeState = heroHazeState
            )
        }

        // 3. Fixed Spacer matching Stationary Foreground Action Row (delinked so buttons remain steady across slides)
        Spacer(modifier = Modifier.height(Dimens.buttonHeight))

        // 4. Progress Row Slot: Thin 2px Progress Bar + Muted Minutes Left (only allocated for Resume items)
        if (actionState is PlaybackActionState.Resume) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .graphicsLayer {
                        alpha = progressAlpha
                        translationY = progressRise
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(Dimens.spacing2)
                        .clip(RoundedCornerShape(1.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                ) {
                    val clampedProgress = actionState.progress.coerceIn(0f, 1f)
                    if (clampedProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(clampedProgress)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(1.dp))
                                .background(Color.White.copy(alpha = 0.90f))
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.hero_minutes_left, actionState.minutesLeft),
                    style = AppTypography.timeLabel.tabularNumbers().copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        color = EuthopiarColors.TextWhite72,
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = Color.Black.copy(alpha = 0.40f),
                            offset = Offset(0f, 1f),
                            blurRadius = 4f
                        )
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Stationary Foreground Action Row (Play + Details + Watchlist) delinked from horizontal slide swipes
 * to create crisp Z-depth over sliding logos/metadata and prevent zoom/slide clipping against siblings.
 */
@Composable
private fun HeroStationaryActionRow(
    item: MediaItem,
    playbackHistory: PlaybackHistoryEntity?,
    isBookmarked: Boolean,
    heroHazeState: HazeState,
    ambientGlowColor: Color,
    playFocusRequester: androidx.compose.ui.focus.FocusRequester?,
    reduceMotion: Boolean,
    onPlayClick: (MediaItem, PlaybackHistoryEntity?) -> Unit,
    onDetailsClick: (MediaItem) -> Unit,
    onBookmarkClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val isAmoled = LocalAmoledMode.current
    val buttonCornerRadius = Dimens.buttonHeight / 2
    val actionState = remember(item.id, playbackHistory) {
        PlaybackTargetHelper.resolveActionState(playbackHistory, item.type)
    }

    val detailsPressState = rememberLiquidPressState()
    val detailsPressProgress = animateLiquidPressProgress(
        isPressed = detailsPressState.isPressed,
        enabled = true
    )
    val bookmarkPressState = rememberLiquidPressState()
    val bookmarkPressProgress = animateLiquidPressProgress(
        isPressed = bookmarkPressState.isPressed,
        enabled = true
    )

    // Scroll fade sits on the full-bleed parent Box above so no post-padding graphicsLayer clips
    // swelling/stretching buttons or optical elevation shadows.
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
    ) {
        // Primary CTA: Dedicated Sculpted Luminous Porcelain Play Pill (distinct from translucent glass siblings)
        val primaryActionLabel = actionState.localizedLabel()
        PrimaryButton(
            text = primaryActionLabel,
            icon = LucideIcons.Play,
            iconSize = Dimens.iconL,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            ambientGlowColor = ambientGlowColor,
            animatedLabel = true,
            onClickLabel = stringResource(R.string.hero_play_for, primaryActionLabel, item.title),
            onClick = { onPlayClick(item, playbackHistory) },
            modifier = Modifier
                .weight(1f)
                .then(
                    if (playFocusRequester != null) Modifier.focusRequester(playFocusRequester) else Modifier
                )
        )

        // Secondary Button: Clear Liquid Glass / Apple Frosted Details Pill
        val detailsContentColor = Color.White
        val detailsForItemDesc = stringResource(R.string.hero_details_for, item.title)
        Box(
            modifier = Modifier
                .heightIn(min = Dimens.buttonHeight)
                .adaptiveGlassPressable(
                    pressState = detailsPressState,
                    enabled = true,
                    liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScalePill,
                    frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    onClickLabel = detailsForItemDesc,
                    onClick = { onDetailsClick(item) }
                )
                .tvFocusable(shape = ShapeFull)
                .glassElevationShadow(cornerRadius = buttonCornerRadius, elevationAlpha = 0.18f)
                .adaptiveGlassSurface(
                    shape = ShapeFull,
                    cornerRadius = buttonCornerRadius,
                    hazeState = heroHazeState,
                    appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                    pressProgress = detailsPressProgress,
                    isAmoled = isAmoled,
                    variant = LiquidGlassVariant.DARK_CRYSTAL,
                    touchPointNormalized = detailsPressState.touchNormalized,
                    pressState = detailsPressState
                )
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = LucideIcons.Info,
                    contentDescription = null,
                    tint = detailsContentColor,
                    modifier = Modifier
                        .size(Dimens.iconM)
                        .liquidButtonIconMotion(
                            pressProgress = detailsPressProgress,
                            rotationDeg = -10f,
                            scaleBoost = 0.16f,
                            reduceMotion = reduceMotion
                        )
                )
                Spacer(modifier = Modifier.width(Dimens.spacing8))
                Text(
                    text = stringResource(R.string.hero_details),
                    fontFamily = AppFontFamily,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = detailsContentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.liquidButtonLabelMotion(
                        pressProgress = detailsPressProgress,
                        nudgeX = 1.5.dp,
                        scaleBoost = 0.03f,
                        reduceMotion = reduceMotion
                    )
                )
            }
        }

        // Watchlist Button: Spherical Liquid Glass / Apple Frosted Droplet
        val watchlistActionDesc = if (isBookmarked) {
            stringResource(R.string.hero_watchlist_options_for, item.title)
        } else {
            stringResource(R.string.hero_add_watchlist_for, item.title)
        }
        Box(
            modifier = Modifier
                .size(Dimens.buttonHeight)
                .adaptiveGlassPressable(
                    pressState = bookmarkPressState,
                    enabled = true,
                    liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                    frostedScaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    onClickLabel = watchlistActionDesc,
                    onClick = { onBookmarkClick(item) }
                )
                .tvFocusable(shape = ShapeFull)
                .glassElevationShadow(cornerRadius = buttonCornerRadius, elevationAlpha = 0.18f)
                .adaptiveGlassSurface(
                    shape = ShapeFull,
                    cornerRadius = buttonCornerRadius,
                    hazeState = heroHazeState,
                    appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                    pressProgress = bookmarkPressProgress,
                    isAmoled = isAmoled,
                    variant = LiquidGlassVariant.DARK_CRYSTAL,
                    touchPointNormalized = bookmarkPressState.touchNormalized,
                    pressState = bookmarkPressState
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isBookmarked,
                transitionSpec = {
                    val transition = if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        (fadeIn(tween(Motion.DurationPopoverEnter)) + scaleIn(initialScale = 0.92f, animationSpec = EuthopiarMotionTokens.SpringMicro))
                            .togetherWith(fadeOut(tween(Motion.DurationMicro)) + scaleOut(targetScale = 0.92f))
                    }
                    transition using SizeTransform(clip = false)
                },
                label = "heroWatchlistTransition"
            ) { bookmarked ->
                val restTint = if (bookmarked) Accent else Color.White
                val activeTint = if (bookmarked) lerp(restTint, Color.White, bookmarkPressProgress * 0.45f) else restTint
                Icon(
                    imageVector = if (bookmarked) LucideIcons.Check else LucideIcons.Plus,
                    contentDescription = if (bookmarked) {
                        stringResource(R.string.details_in_watchlist)
                    } else {
                        stringResource(R.string.hero_add_to_watchlist)
                    },
                    tint = activeTint,
                    modifier = Modifier
                        .size(Dimens.iconM)
                        .liquidButtonIconMotion(
                            pressProgress = bookmarkPressProgress,
                            nudgeY = if (bookmarked) (-1.5).dp else 0.dp,
                            rotationDeg = if (bookmarked) -6f else 90f,
                            scaleBoost = 0.20f,
                            reduceMotion = reduceMotion
                        )
                )
            }
        }
    }
}

/**
 * Vertical right-edge Hero slide indicator:
 * - Vertically flowing 2dp-wide segments stacked top-to-bottom (4dp gap, 10dp unselected, 22dp active).
 * - Compact sliding window of 7 segments when >8 slides.
 * - Individual crisp dark segment backings for legibility over bright artwork without hazy grey boxes.
 * - Active segment auto-advance fills top-to-bottom.
 */
@Composable
private fun HeroPagination(
    itemsCount: Int,
    currentVirtualPage: Int,
    progressProvider: () -> Float,
    reduceMotion: Boolean,
    currentPageOffsetFractionProvider: () -> Float = { 0f },
    modifier: Modifier = Modifier
) {
    if (itemsCount <= 1) return

    val activeIndex = ((currentVirtualPage % itemsCount) + itemsCount) % itemsCount
    val density = LocalDensity.current
    val widthPx = with(density) { 2.dp.toPx() }
    val gapPx = with(density) { 4.dp.toPx() }
    val selectedHeightPx = with(density) { 22.dp.toPx() }
    val unselectedHeightPx = with(density) { 10.dp.toPx() }
    val inflatePx = with(density) { 0.75.dp.toPx() }
    val backingWidthPx = widthPx + inflatePx * 2f
    val cornerRadius = CornerRadius(widthPx / 2f, widthPx / 2f)
    val backingCornerRadius = CornerRadius(backingWidthPx / 2f, backingWidthPx / 2f)
    val backingColor = Color.Black.copy(alpha = 0.32f)
    val trackColor = Color.White.copy(alpha = 0.32f)
    val slideDescription = stringResource(R.string.hero_slide_of_total, activeIndex + 1, itemsCount)

    val trackModifier = modifier
        .wrapContentHeight()
        .padding(horizontal = 2.dp, vertical = 4.dp)

    if (itemsCount <= 8) {
        val dotHeights = remember(itemsCount) { FloatArray(itemsCount) }
        val dotAlphas = remember(itemsCount) { FloatArray(itemsCount) }
        val trackHeightDp = ((itemsCount - 1) * 14 + 22).dp

        Box(
            modifier = trackModifier,
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .width(2.dp)
                    .height(trackHeightDp)
                    .semantics {
                        contentDescription = slideDescription
                    }
            ) {
                val offsetFraction = currentPageOffsetFractionProvider().coerceIn(-1f, 1f)
                val continuousPage = ((activeIndex.toFloat() + offsetFraction) % itemsCount + itemsCount) % itemsCount
                var totalHeightPx = (itemsCount - 1) * gapPx

                for (index in 0 until itemsCount) {
                    val rawDiff = kotlin.math.abs(index.toFloat() - continuousPage)
                    val dist = minOf(rawDiff, itemsCount.toFloat() - rawDiff)
                    val sel = (1f - dist).coerceIn(0f, 1f)
                    val segHeightPx = unselectedHeightPx + (selectedHeightPx - unselectedHeightPx) * sel
                    val dotAlpha = 0.32f + (0.95f - 0.32f) * sel
                    dotHeights[index] = segHeightPx
                    dotAlphas[index] = dotAlpha
                    totalHeightPx += segHeightPx
                }

                var startY = (size.height - totalHeightPx) / 2f

                for (index in 0 until itemsCount) {
                    val segHeightPx = dotHeights[index]
                    val dotAlpha = dotAlphas[index]
                    val isActive = index == activeIndex

                    drawRoundRect(
                        color = backingColor,
                        topLeft = Offset(-inflatePx, startY - inflatePx),
                        size = Size(backingWidthPx, segHeightPx + inflatePx * 2f),
                        cornerRadius = backingCornerRadius
                    )

                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, startY),
                        size = Size(widthPx, segHeightPx),
                        cornerRadius = cornerRadius
                    )

                    if (isActive) {
                        val fraction = if (!reduceMotion) progressProvider().coerceIn(0f, 1f) else 1f
                        if (fraction > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = dotAlpha),
                                topLeft = Offset(0f, startY),
                                size = Size(widthPx, segHeightPx * fraction),
                                cornerRadius = cornerRadius
                            )
                        }
                    }

                    startY += segHeightPx + gapPx
                }
            }
        }
    } else {
        val maxVisible = 7
        val windowStart = (activeIndex - maxVisible / 2).coerceIn(0, itemsCount - maxVisible)
        val heightsPx = remember(maxVisible) { FloatArray(maxVisible) }
        val slotAlphas = remember(maxVisible) { FloatArray(maxVisible) }
        val slotActive = remember(maxVisible) { BooleanArray(maxVisible) }
        val slotStates = (0 until maxVisible).map { slot ->
            val slideIndex = windowStart + slot
            val isActive = slideIndex == activeIndex
            val isEdge = (slot == 0 && windowStart > 0) || (slot == maxVisible - 1 && windowStart + maxVisible < itemsCount)
            val targetHeight = when {
                isActive -> 22.dp
                isEdge -> 6.dp
                else -> 10.dp
            }
            val targetAlpha = if (isActive) 0.95f else 0.32f
            val animHeight by animateDpAsState(
                targetValue = targetHeight,
                animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
                label = "compactPaginationHeight_$slot"
            )
            val animAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
                label = "compactPaginationAlpha_$slot"
            )
            Triple(animHeight, animAlpha, isActive)
        }
        val trackHeightDp = ((maxVisible - 1) * 14 + 22).dp

        Box(
            modifier = trackModifier,
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .width(2.dp)
                    .height(trackHeightDp)
                    .semantics {
                        contentDescription = slideDescription
                    }
            ) {
                var totalHeightPx = (maxVisible - 1) * gapPx
                for (slot in 0 until maxVisible) {
                    val item = slotStates[slot]
                    val hPx = with(density) { item.first.toPx() }
                    heightsPx[slot] = hPx
                    slotAlphas[slot] = item.second
                    slotActive[slot] = item.third
                    totalHeightPx += hPx
                }
                var startY = (size.height - totalHeightPx) / 2f

                for (slot in 0 until maxVisible) {
                    val segHeightPx = heightsPx[slot]
                    val alpha = slotAlphas[slot]
                    val isActive = slotActive[slot]

                    drawRoundRect(
                        color = backingColor,
                        topLeft = Offset(-inflatePx, startY - inflatePx),
                        size = Size(backingWidthPx, segHeightPx + inflatePx * 2f),
                        cornerRadius = backingCornerRadius
                    )

                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, startY),
                        size = Size(widthPx, segHeightPx),
                        cornerRadius = cornerRadius
                    )

                    if (isActive) {
                        val fraction = if (!reduceMotion) progressProvider().coerceIn(0f, 1f) else 1f
                        if (fraction > 0f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = alpha),
                                topLeft = Offset(0f, startY),
                                size = Size(widthPx, segHeightPx * fraction),
                                cornerRadius = cornerRadius
                            )
                        }
                    }

                    startY += segHeightPx + gapPx
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.HeroScrimsOverlay(
    baseBg: Color,
    animatedHazeColor: Color,
    isAmoled: Boolean,
    carouselHeight: androidx.compose.ui.unit.Dp
) {
    // 2. Multi-stop vertical melt scrim (Smootherstep 11 stops)
    // Sized to the full hero rectangle, extending 2dp past bottom edge to prevent fractional rounding seam
    val meltStops = remember(baseBg, animatedHazeColor, isAmoled) {
        calculateHeroMeltColorStops(
            baseBg = baseBg,
            dominantColor = animatedHazeColor,
            isAmoled = isAmoled
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = meltStops,
                        startY = 0f,
                        endY = size.height
                    ),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height + 2.dp.toPx())
                )
            }
    )

    // 3. HUD Contrast Scrim: Runs from 48dp above top of logo down to hero bottom edge
    // Alpha rises over first 60% with smootherstep from 0 to 0.40, then holds at 0.40
    val hudScrimStops = remember(baseBg) {
        calculateHudScrimColorStops(baseBg)
    }
    val hudScrimHeight = (carouselHeight * 0.55f).coerceIn(210.dp, 320.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(hudScrimHeight)
            .align(Alignment.BottomCenter)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = hudScrimStops,
                        startY = 0f,
                        endY = size.height
                    ),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height + 2.dp.toPx())
                )
            }
    )

    // 4. Side vignette for start-aligned typography contrast (mirrors cleanly for Arabic RTL)
    val isRtlLayout = androidx.compose.ui.platform.LocalLayoutDirection.current ==
        androidx.compose.ui.unit.LayoutDirection.Rtl
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    colorStops = if (isRtlLayout) {
                        arrayOf(
                            0.20f to baseBg.copy(alpha = 0.00f),
                            0.55f to baseBg.copy(alpha = 0.30f),
                            1.00f to baseBg.copy(alpha = 0.80f),
                        )
                    } else {
                        arrayOf(
                            0.00f to baseBg.copy(alpha = 0.80f),
                            0.45f to baseBg.copy(alpha = 0.30f),
                            0.80f to baseBg.copy(alpha = 0.00f),
                        )
                    }
                )
            )
    )

    // 5. Top status bar and header protection scrim (75% black down to transparent ~120dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp)
            .align(Alignment.TopCenter)
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.75f),
                    0.55f to Color.Black.copy(alpha = 0.35f),
                    1.0f to Color.Black.copy(alpha = 0.00f),
                )
            )
    )
}

@Composable
private fun HeroBackdropLayer(
    layer: HeroPageLayer,
    item: MediaItem,
    heroWidthPx: Float,
    isCurrentItem: Boolean,
    isOffScreen: Boolean,
    isFeedScrolling: () -> Boolean,
    reduceMotion: Boolean,
    scrollOffsetPx: () -> Float,
) {
    val configuration = LocalConfiguration.current
    val windowDimensions = rememberWindowDimensions()
    val isLandscapeOrLarge = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE ||
        windowDimensions.isTablet || windowDimensions.isTV
    val isAmoled = LocalAmoledMode.current
    val screenBg = if (isAmoled) Color.Black else Background

    val rawArtworkUrl = if (isLandscapeOrLarge) {
        item.backdropUrl ?: item.posterUrl
    } else {
        item.posterUrl ?: item.backdropUrl
    }

    val artworkUrl = remember(rawArtworkUrl, isLandscapeOrLarge) {
        if (rawArtworkUrl == null) null
        else if (isLandscapeOrLarge) {
            rawArtworkUrl.replace("/t/p/w500/", "/t/p/w1280/")
        } else {
            rawArtworkUrl.replace("/t/p/w500/", "/t/p/w780/")
        }
    }

    // Settling scale on slide change: settles from 102% (1.02f) down to 100% (1.00f)
    val settleScaleAnim = remember(layer.page) { Animatable(if (reduceMotion) 1.0f else 1.02f) }
    LaunchedEffect(layer.page, isCurrentItem, reduceMotion) {
        if (isCurrentItem && !reduceMotion) {
            settleScaleAnim.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 500, easing = LinearOutSlowInEasing)
            )
        }
    }

    // Ken Burns subtle cinematic zoom in: pauses when scrolled offscreen, while feed is scrolling, or backgrounded
    val kenBurnsScale = remember(layer.page) { Animatable(1.0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(layer.page, isCurrentItem, isOffScreen, reduceMotion, lifecycleOwner) {
        if (isCurrentItem && !isOffScreen && !reduceMotion) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { isFeedScrolling() }.first { !it }
                val remaining = ((1.024f - kenBurnsScale.value) / 0.024f).coerceIn(0f, 1f)
                val durationMs = (9600f * remaining).roundToInt().coerceAtLeast(1)
                kenBurnsScale.animateTo(
                    targetValue = 1.024f,
                    animationSpec = tween(
                        durationMillis = durationMs,
                        easing = LinearEasing
                    )
                )
            }
        }
    }

    var isImageError by remember(artworkUrl) { mutableStateOf(false) }

    if (artworkUrl == null || isImageError) {
        // Dark neutral block with soft glass icon tile when image is missing or fails to load (Part 5)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(screenBg)
                .graphicsLayer {
                    val scrollY = scrollOffsetPx().coerceAtLeast(0f)
                    alpha = layer.visibility
                    translationX = -layer.offset * heroWidthPx * HERO_BACKGROUND_PARALLAX
                    translationY = scrollY * 0.5f
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(Dimens.spacing64)
                    .clip(ShapeCard)
                    .background(EuthopiarColors.SurfaceSubtle)
                    .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_type_movie_clapperboard),
                    contentDescription = item.title,
                    tint = Color.White.copy(alpha = 0.60f),
                    modifier = Modifier.size(Dimens.iconXL)
                )
            }
        }
    } else {
        val context = LocalContext.current
        val imageRequest = remember(artworkUrl, context) {
            ImageRequest.Builder(context)
                .data(artworkUrl)
                .crossfade(true)
                .build()
        }

        AsyncImage(
            model = imageRequest,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            alignment = if (isLandscapeOrLarge) Alignment.Center else androidx.compose.ui.BiasAlignment(0f, -0.58f),
            onError = { isImageError = true },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scrollY = scrollOffsetPx().coerceAtLeast(0f)
                    alpha = layer.visibility
                    translationX = -layer.offset * heroWidthPx * HERO_BACKGROUND_PARALLAX
                    // 0.5x Parallax drift: backdrop scrolls slower than the feed for true depth
                    translationY = scrollY * 0.5f
                    // Parallax zoom: poster zooms subtly into background as user scrolls down the page
                    val scrollZoom = 1f + (scrollY * 0.0005f).coerceAtMost(0.12f)
                    val scale = HERO_BACKGROUND_BASE_SCALE * settleScaleAnim.value * kenBurnsScale.value * scrollZoom
                    scaleX = scale
                    scaleY = scale
                }
        )
    }
}

private data class HeroPageLayer(
    val page: Int,
    val itemIndex: Int,
    val visibility: Float,
    val offset: Float,
)

private fun heroPageOffset(
    pagerState: PagerState,
    page: Int,
): Float = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction

private fun Modifier.heroPagerGesture(
    pagerState: PagerState,
    itemCount: Int,
    coroutineScope: CoroutineScope,
    reduceMotion: Boolean,
    onUserTouchChange: (Boolean) -> Unit = {},
): Modifier {
    if (itemCount <= 1) return this

    return pointerInput(pagerState, itemCount, reduceMotion) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            onUserTouchChange(true)
            val widthPx = size.width.toFloat().takeIf { it > 0f } ?: run {
                onUserTouchChange(false)
                return@awaitEachGesture
            }
            val velocityTracker = VelocityTracker().apply {
                addPosition(down.uptimeMillis, down.position)
            }
            val startPage = pagerState.currentPage
            var totalDx = 0f
            var totalDy = 0f
            var dragging = false

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    onUserTouchChange(false)
                    break
                }
                velocityTracker.addPosition(change.uptimeMillis, change.position)

                if (!change.pressed) {
                    onUserTouchChange(false)
                    if (dragging) {
                        val targetPage = resolveHeroTargetPage(
                            startPage = startPage,
                            pageCount = pagerState.pageCount,
                            totalDx = totalDx,
                            velocityX = velocityTracker.calculateVelocity().x,
                            widthPx = widthPx,
                        )
                        coroutineScope.launch {
                            if (reduceMotion) {
                                pagerState.scrollToPage(targetPage)
                            } else {
                                pagerState.animateScrollToPage(
                                    targetPage,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    } else if (abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                        coroutineScope.launch {
                            val targetPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction.roundToInt())
                                .coerceIn(0, pagerState.pageCount - 1)
                            if (reduceMotion) {
                                pagerState.scrollToPage(targetPage)
                            } else {
                                pagerState.animateScrollToPage(
                                    targetPage,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                            }
                        }
                    }
                    break
                }

                val delta = change.position - change.previousPosition
                totalDx += delta.x
                totalDy += delta.y

                if (!dragging) {
                    val horizontalDrag =
                        abs(totalDx) > viewConfiguration.touchSlop && abs(totalDx) > abs(totalDy)
                    val verticalDrag =
                        abs(totalDy) > viewConfiguration.touchSlop && abs(totalDy) > abs(totalDx)

                    when {
                        verticalDrag -> {
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.changes.none { it.pressed }) break
                            }
                            onUserTouchChange(false)
                            if (abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                                coroutineScope.launch {
                                    val targetPage = (pagerState.currentPage + pagerState.currentPageOffsetFraction.roundToInt())
                                        .coerceIn(0, pagerState.pageCount - 1)
                                    if (reduceMotion) {
                                        pagerState.scrollToPage(targetPage)
                                    } else {
                                        pagerState.animateScrollToPage(
                                            targetPage,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                            }
                            break
                        }
                        horizontalDrag -> dragging = true
                        else -> continue
                    }
                }

                pagerState.dispatchRawDelta(-delta.x)
                change.consume()
            }
        }
    }
}

private fun resolveHeroTargetPage(
    startPage: Int,
    pageCount: Int,
    totalDx: Float,
    velocityX: Float,
    widthPx: Float,
): Int {
    // Kowalski momentum projection: project where finger momentum naturally settles
    val projectedDx = totalDx + (velocityX * 0.18f)
    val pageDelta = -(projectedDx / widthPx).roundToInt()
    val rawTarget = if (pageDelta != 0) {
        startPage + pageDelta
    } else if (abs(totalDx) > widthPx * HERO_SWIPE_THRESHOLD_FRACTION || abs(velocityX) > HERO_SWIPE_VELOCITY_THRESHOLD) {
        if (totalDx > 0f || velocityX > 0f) startPage - 1 else startPage + 1
    } else {
        startPage
    }
    return rawTarget.coerceIn(0, pageCount - 1)
}

/**
 * Calculates 11-stop smootherstep vertical melt scrim color stops:
 * - Curve: a(t) = 6t^5 - 15t^4 + 10t^3 starting at 30% of hero height, reaching 1.000 at 95%
 * - Zero RGB gray-fringe: uses exact baseBg RGB at 0 alpha instead of Color.Transparent
 * - LCD mode: drifts toward dominant muted color in middle (k(t) = 0.25 * 4t(1-t)) and returns to pure baseBg
 * - AMOLED mode: pure #000000 with 0 tint for 100% 0-nit OLED shutoff
 */
internal fun calculateHeroMeltColorStops(
    baseBg: Color,
    dominantColor: Color,
    isAmoled: Boolean
): Array<Pair<Float, Color>> {
    val tValues = floatArrayOf(0.0f, 0.1f, 0.2f, 0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1.0f)
    val fractions = floatArrayOf(0.300f, 0.365f, 0.430f, 0.495f, 0.560f, 0.625f, 0.690f, 0.755f, 0.820f, 0.885f, 0.950f)
    val alphas = floatArrayOf(0.000f, 0.009f, 0.058f, 0.163f, 0.317f, 0.500f, 0.683f, 0.837f, 0.942f, 0.991f, 1.000f)

    val stops = mutableListOf<Pair<Float, Color>>()
    val zeroAlphaBg = baseBg.copy(alpha = 0f)
    stops.add(0.0f to zeroAlphaBg)

    for (i in tValues.indices) {
        val t = tValues[i]
        val fraction = fractions[i]
        val alpha = alphas[i]

        val rgbColor = if (isAmoled) {
            baseBg
        } else {
            val k = (0.25f * 4f * t * (1f - t)).coerceIn(0f, 0.25f)
            androidx.compose.ui.graphics.lerp(baseBg, dominantColor, k)
        }
        stops.add(fraction to rgbColor.copy(alpha = alpha))
    }

    stops.add(1.0f to baseBg.copy(alpha = 1.0f))
    return stops.toTypedArray()
}

/**
 * Calculates HUD contrast scrim stops:
 * - Runs from 48dp above top of logo down to hero bottom edge
 * - Alpha rises over the first 60% of its height with smootherstep from 0 to 0.40, then holds at 0.40
 */
internal fun calculateHudScrimColorStops(
    baseBg: Color
): Array<Pair<Float, Color>> {
    val zeroAlphaBg = baseBg.copy(alpha = 0f)
    val maxHudAlpha = 0.40f

    return arrayOf(
        0.00f to zeroAlphaBg,
        0.12f to baseBg.copy(alpha = maxHudAlpha * 0.058f),
        0.24f to baseBg.copy(alpha = maxHudAlpha * 0.317f),
        0.36f to baseBg.copy(alpha = maxHudAlpha * 0.683f),
        0.48f to baseBg.copy(alpha = maxHudAlpha * 0.942f),
        0.60f to baseBg.copy(alpha = maxHudAlpha),
        1.00f to baseBg.copy(alpha = maxHudAlpha)
    )
}
