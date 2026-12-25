package com.kuneplay.app.ui.onboarding

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.isLowEndHardware
import kotlinx.coroutines.launch

data class ShowcasePosterItem(
    val title: String,
    val genre: String = "",
    val year: String = "",
    val posterUrl: String,
    val fallbackDrawableRes: Int? = null,
)

fun com.kuneplay.app.core.model.MediaItem.toShowcasePosterItem(
    fallbackRes: Int? = null
): ShowcasePosterItem? {
    val url = posterUrl?.takeIf { it.isNotBlank() } ?: return null
    val displayGenre = when (type) {
        com.kuneplay.app.core.model.MediaType.TV_SERIES -> "TV Series"
        com.kuneplay.app.core.model.MediaType.ANIME -> "Anime"
        com.kuneplay.app.core.model.MediaType.LIVE_TV -> "Live TV"
        com.kuneplay.app.core.model.MediaType.MOVIE -> "Movie"
    }
    return ShowcasePosterItem(
        title = title,
        genre = displayGenre,
        year = year?.toString().orEmpty(),
        posterUrl = url,
        fallbackDrawableRes = fallbackRes
    )
}

/**
 * 16 Real Posters (8 distinct per row) from the app's catalog.
 */
internal val ShowcaseRowTop = listOf(
    ShowcasePosterItem(
        title = "Dune: Part Two",
        genre = "Sci-Fi",
        year = "2024",
        posterUrl = "https://image.tmdb.org/t/p/w342/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg",
    ),
    ShowcasePosterItem(
        title = "Arcane",
        genre = "Animation",
        year = "2024",
        posterUrl = "https://image.tmdb.org/t/p/w342/fqldf2t8ztc9aiwn397FQ3CFOxc.jpg",
    ),
    ShowcasePosterItem(
        title = "Oppenheimer",
        genre = "Drama",
        year = "2023",
        posterUrl = "https://image.tmdb.org/t/p/w342/8Gxv8gSFCU0XGDykEGv7zR1n2ua.jpg",
    ),
    ShowcasePosterItem(
        title = "Across Spider-Verse",
        genre = "Animation",
        year = "2023",
        posterUrl = "https://image.tmdb.org/t/p/w342/8Vt6mWEReuy4Of61Lnj5Xj704m8.jpg",
    ),
    ShowcasePosterItem(
        title = "Spirited Away",
        genre = "Animation",
        year = "2001",
        posterUrl = "https://image.tmdb.org/t/p/w342/39wmItIWsg5sZMyRUHLkWBcuVCM.jpg",
    ),
    ShowcasePosterItem(
        title = "Inception",
        genre = "Sci-Fi",
        year = "2010",
        posterUrl = "https://image.tmdb.org/t/p/w342/edv5CZvWj09upOsy2Y6IwDhK8bt.jpg",
    ),
    ShowcasePosterItem(
        title = "Shogun",
        genre = "Drama",
        year = "2024",
        posterUrl = "https://image.tmdb.org/t/p/w342/7O4iVfOMQmdCSxhOg1WNzG1AgYT.jpg",
    ),
    ShowcasePosterItem(
        title = "Succession",
        genre = "Drama",
        year = "2023",
        posterUrl = "https://image.tmdb.org/t/p/w342/7hwVaTvd9k04Gqj6Jj8A21mH6nL.jpg",
    ),
)

internal val ShowcaseRowBottom = listOf(
    ShowcasePosterItem(
        title = "Interstellar",
        genre = "Sci-Fi",
        year = "2014",
        posterUrl = "https://image.tmdb.org/t/p/w342/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
    ),
    ShowcasePosterItem(
        title = "Blade Runner 2049",
        genre = "Sci-Fi",
        year = "2017",
        posterUrl = "https://image.tmdb.org/t/p/w342/gajva2L0rPYkEWjzgFlBXCAVBE5.jpg",
    ),
    ShowcasePosterItem(
        title = "Cyberpunk: Edgerunners",
        genre = "Anime",
        year = "2022",
        posterUrl = "https://image.tmdb.org/t/p/w342/7jswSQ119u1Ucu4fXQJ65mKjU3T.jpg",
    ),
    ShowcasePosterItem(
        title = "The Dark Knight",
        genre = "Action",
        year = "2008",
        posterUrl = "https://image.tmdb.org/t/p/w342/qJ2tW6WMUDux911r6m7haRef0WH.jpg",
    ),
    ShowcasePosterItem(
        title = "Attack on Titan",
        genre = "Anime",
        year = "2023",
        posterUrl = "https://image.tmdb.org/t/p/w342/hTP1DtLGFamjfu8WqjnuQdP1n4i.jpg",
    ),
    ShowcasePosterItem(
        title = "The Batman",
        genre = "Action",
        year = "2022",
        posterUrl = "https://image.tmdb.org/t/p/w342/74xTEgt7R36Fpooo50r9T25onhq.jpg",
    ),
    ShowcasePosterItem(
        title = "Breaking Bad",
        genre = "Crime",
        year = "2013",
        posterUrl = "https://image.tmdb.org/t/p/w342/ztkUQFLlC19CCMYHW9o1zWhJRNq.jpg",
    ),
    ShowcasePosterItem(
        title = "Frieren",
        genre = "Anime",
        year = "2024",
        posterUrl = "https://image.tmdb.org/t/p/w342/dqNJVb7Z3QO9G2Kz9pZfIePqK8k.jpg",
    ),
)

/**
 * PAGE 1: POSTER COLLAGE
 * - Full-bleed (edge to edge), height 304 dp, clipped.
 * - Two rows of poster tiles. Each tile: 96x144 dp (2:3) or 76x114 dp compact, 12 dp (`ShapeM`) radius,
 *   0.5 dp hairline border.
 * - Row 2 shifted left by half a tile (48 dp / 40 dp compact) so rows do not line up.
 * - Zero-recomposition GPU `graphicsLayer { translationX }` drift; pauses on background,
 *   page inactive, battery saver, reduce motion, or low-end device.
 */
@Composable
fun OnboardingPosterMarquee(
    modifier: Modifier = Modifier,
    topRowItems: List<ShowcasePosterItem> = ShowcaseRowTop,
    bottomRowItems: List<ShowcasePosterItem> = ShowcaseRowBottom,
    isLoading: Boolean = false,
    isActive: Boolean = true,
    compact: Boolean = false,
) {
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // Lifecycle check for background state
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppInForeground by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isAppInForeground = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Battery saver check
    val isBatterySaver = remember(context) {
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            powerManager?.isPowerSaveMode == true
        } catch (_: Exception) {
            false
        }
    }

    // Low-end device detection
    val isLowEnd = remember(context) {
        context.isLowEndHardware() || Build.VERSION.SDK_INT < Build.VERSION_CODES.S
    }

    val shouldAnimate = isActive && isAppInForeground && !reduceMotion && !isBatterySaver && !isLowEnd

    val cardWidth = if (compact) 76.dp else Dimens.spacing96
    val cardHeight = if (compact) 114.dp else 144.dp
    val tileGap = if (compact) Dimens.spacing8 else Dimens.spacing12
    val rowGap = if (compact) Dimens.spacing8 else Dimens.spacing12
    val row2Shift = if (compact) Dimens.spacing40 else Dimens.spacing48

    val row1Items = remember(topRowItems) {
        val base = if (topRowItems.isNotEmpty()) topRowItems else ShowcaseRowTop
        var list = base
        while (list.size < 8) {
            list = list + base
        }
        list
    }
    val row2Items = remember(bottomRowItems) {
        val base = if (bottomRowItems.isNotEmpty()) bottomRowItems else ShowcaseRowBottom
        var list = base
        while (list.size < 8) {
            list = list + base
        }
        list
    }

    val density = LocalDensity.current
    val itemStridePx = with(density) { (cardWidth + tileGap).toPx() }
    val cycleLength1Px = itemStridePx * row1Items.size
    val cycleLength2Px = itemStridePx * row2Items.size
    val shiftPx = with(density) { row2Shift.toPx() }

    // Clocks run ONLY when shouldAnimate is true and are read ONLY inside graphicsLayer (zero recomposition)
    val driftClock1 = remember { Animatable(0f) }
    val driftClock2 = remember { Animatable(0.35f) }

    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        launch {
            driftClock1.snapTo(driftClock1.value % 1f)
            driftClock1.animateTo(
                targetValue = driftClock1.value + 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 24000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            )
        }
        launch {
            val base2 = driftClock2.value % 1f
            driftClock2.snapTo(base2)
            driftClock2.animateTo(
                targetValue = base2 + 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 28000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            )
        }
    }

    // Subtle loading settle alpha (honors isLoading without layout shift)
    val loadingAlpha by animateFloatAsState(
        targetValue = if (isLoading && topRowItems === ShowcaseRowTop) 0.78f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "marqueeLoadingAlpha"
    )

    // Repeated 3 times for seamless wrapping
    val topItems = remember(row1Items) { row1Items + row1Items + row1Items }
    val bottomItems = remember(row2Items) { row2Items + row2Items + row2Items }

    val pageBgColor = if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background

    // Pre-calculated Smootherstep Gradient for bottom melt
    val meltBrush = remember(pageBgColor) {
        Brush.verticalGradient(
            0.00f to pageBgColor.copy(alpha = 0.000f),
            0.15f to pageBgColor.copy(alpha = 0.025f),
            0.30f to pageBgColor.copy(alpha = 0.163f),
            0.50f to pageBgColor.copy(alpha = 0.500f),
            0.70f to pageBgColor.copy(alpha = 0.837f),
            0.85f to pageBgColor.copy(alpha = 0.975f),
            0.95f to pageBgColor.copy(alpha = 1.000f),
            1.00f to pageBgColor.copy(alpha = 1.000f),
        )
    }

    // Top soft vignette scrim (softens poster crop beneath status/progress bar)
    val topVignetteBrush = remember(pageBgColor) {
        Brush.verticalGradient(
            0.00f to pageBgColor.copy(alpha = 0.85f),
            0.40f to pageBgColor.copy(alpha = 0.35f),
            1.00f to Color.Transparent,
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(if (compact) 240.dp else 304.dp)
            .clip(RectangleShape)
            .graphicsLayer { alpha = loadingAlpha }
            .clearAndSetSemantics {}, // Decorative collage hidden from screen readers
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(rowGap),
        ) {
            // ROW 1: moves left (or right in RTL), read strictly inside graphicsLayer
            Row(
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .graphicsLayer {
                        if (!shouldAnimate) {
                            translationX = 0f
                        } else {
                            val factor1 = driftClock1.value % 1f
                            val rawOffset1 = -(factor1 * cycleLength1Px)
                            translationX = if (isRtl) -rawOffset1 - cycleLength1Px else rawOffset1
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(tileGap),
            ) {
                val renderItems = if (!shouldAnimate) row1Items + row1Items else topItems
                renderItems.forEachIndexed { index, item ->
                    androidx.compose.runtime.key(index) {
                        OnboardingPosterTile(
                            item = item,
                            width = cardWidth,
                            height = cardHeight,
                        )
                    }
                }
            }

            // ROW 2: shifted by half a tile, moves right (or left in RTL), read strictly inside graphicsLayer
            Row(
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .graphicsLayer {
                        if (!shouldAnimate) {
                            translationX = if (isRtl) shiftPx else -shiftPx
                        } else {
                            val factor2 = driftClock2.value % 1f
                            val rawOffset2 = -cycleLength2Px - shiftPx + (factor2 * cycleLength2Px)
                            translationX = if (isRtl) -rawOffset2 - cycleLength2Px else rawOffset2
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(tileGap),
            ) {
                val renderItems = if (!shouldAnimate) row2Items + row2Items else bottomItems
                renderItems.forEachIndexed { index, item ->
                    androidx.compose.runtime.key(index) {
                        OnboardingPosterTile(
                            item = item,
                            width = cardWidth,
                            height = cardHeight,
                        )
                    }
                }
            }
        }

        // TOP VIGNETTE SCRIM (softens poster entry beneath top bar)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.spacing40)
                .align(Alignment.TopCenter)
                .drawBehind {
                    drawRect(brush = topVignetteBrush)
                },
        )

        // BOTTOM MELT SCRIM
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 104.dp else 132.dp)
                .align(Alignment.BottomCenter)
                .graphicsLayer { translationY = Dimens.spacing2.toPx() }
                .drawBehind {
                    drawRect(brush = meltBrush)
                },
        )
    }
}

/**
 * Individual poster tile: 96x144 dp (2:3), 12 dp (`ShapeM`) corner radius, 0.5 dp hairline border.
 * Uses a calm obsidian poster skeleton until live TMDB artwork decodes (zero legacy illustrations).
 */
@Composable
private fun OnboardingPosterTile(
    item: ShowcasePosterItem,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val shape = ShapeM
    val placeholderBrush = remember {
        Brush.verticalGradient(
            0.0f to Color(0xFF1A1D26),
            0.55f to Color(0xFF12141C),
            1.0f to Color(0xFF0C0E14),
        )
    }

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .clip(shape)
            .background(placeholderBrush)
            .border(
                width = Dimens.HairlineWidth,
                color = EuthopiarColors.HairlineBorder,
                shape = shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (item.posterUrl.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(item.posterUrl)
                    .crossfade(Motion.DurationEnter)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
