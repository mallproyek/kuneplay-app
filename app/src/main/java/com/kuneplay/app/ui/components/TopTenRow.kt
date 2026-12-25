package com.kuneplay.app.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.zIndex
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.toBitmap
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.ui.theme.rememberAdaptiveHorizontalPadding
import com.kuneplay.app.data.preferences.SectionLabelStyle
import com.kuneplay.app.data.preferences.Top10Style
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Background
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Outline
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.SurfaceHigh
import com.kuneplay.app.ui.theme.SurfaceLow
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.TextSecondary
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

private val posterTintCache = ConcurrentHashMap<String, Color>()

@Composable
fun rememberPosterTint(
    itemId: String,
    imageUrl: String?,
    fallbackColor: Color = Accent
): Color {
    val context = LocalContext.current
    var tintColor by remember(itemId) {
        mutableStateOf(posterTintCache[itemId] ?: fallbackColor)
    }

    LaunchedEffect(itemId, imageUrl) {
        if (posterTintCache.containsKey(itemId)) {
            tintColor = posterTintCache[itemId] ?: fallbackColor
            return@LaunchedEffect
        }
        if (imageUrl.isNullOrBlank()) {
            tintColor = fallbackColor
            return@LaunchedEffect
        }

        withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(100, 150)
                    .allowHardware(false)
                    .bitmapConfig(Bitmap.Config.RGB_565)
                    .memoryCachePolicy(coil3.request.CachePolicy.DISABLED)
                    .build()
                val result = context.imageLoader.execute(request)
                if (result is SuccessResult) {
                    val rawBitmap = result.image.toBitmap()
                    val bitmap = if (rawBitmap.config == Bitmap.Config.HARDWARE) {
                        rawBitmap.copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        rawBitmap
                    }
                    val palette = try {
                        androidx.palette.graphics.Palette.from(bitmap).generate()
                    } finally {
                        if (bitmap !== rawBitmap && !bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }
                    val swatch = palette.vibrantSwatch
                        ?: palette.lightVibrantSwatch
                        ?: palette.darkVibrantSwatch
                        ?: palette.mutedSwatch
                        ?: palette.lightMutedSwatch
                        ?: palette.darkMutedSwatch
                        ?: palette.dominantSwatch

                    val extracted = if (swatch != null) {
                        val hsl = FloatArray(3)
                        androidx.core.graphics.ColorUtils.colorToHSL(swatch.rgb, hsl)
                        // Guarantee sufficient lightness on dark OLED background
                        if (hsl[2] < 0.45f) {
                            hsl[2] = 0.55f
                        }
                        // Guarantee minimum saturation so the numeral looks intentionally colored
                        if (hsl[1] < 0.35f) {
                            hsl[1] = (hsl[1] + 0.35f).coerceAtMost(0.95f)
                        }
                        Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
                    } else {
                        fallbackColor
                    }
                    posterTintCache[itemId] = extracted
                    withContext(Dispatchers.Main) {
                        tintColor = extracted
                    }
                }
            } catch (_: Throwable) {
                posterTintCache[itemId] = fallbackColor
                withContext(Dispatchers.Main) {
                    tintColor = fallbackColor
                }
            }
        }
    }

    val reduceMotion = LocalReduceMotion.current
    val animatedTint by animateColorAsState(
        targetValue = tintColor,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = com.kuneplay.app.ui.theme.Motion.DurationEnter, easing = com.kuneplay.app.ui.theme.AppleDecelCurve),
        label = "posterTint_$itemId"
    )

    return animatedTint
}

/**
 * Modern Netflix / Apple TV style "Top 10 Today" Row.
 * Supports PosterTinted and CinemaOutline treatments with zero layout shift.
 */
@Composable
fun TopTenRow(
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    title: String = androidx.compose.ui.res.stringResource(com.kuneplay.app.R.string.home_top_10_today),
    style: Top10Style = Top10Style.PosterTinted,
    sectionLabelStyle: SectionLabelStyle = SectionLabelStyle.AccentBar,
    subtitle: String? = null,
    eyebrow: String? = null,
    onItemLongClick: ((MediaItem) -> Unit)? = null
) {
    if (items.isEmpty()) return
    val topItems = items.take(10)
    val windowDimensions = rememberWindowDimensions()
    val scaleMode = LocalCardScaleMode.current
    val horizontalGap = CardDimensions.topTenCardGap(scaleMode)
    val bottomPadding = CardDimensions.railBottomSpacing(scaleMode)
    val topTenRowState = androidx.compose.runtime.saveable.rememberSaveable(
        "top_10_row_$title",
        saver = androidx.compose.foundation.lazy.LazyListState.Saver
    ) {
        androidx.compose.foundation.lazy.LazyListState()
    }
    val firstRankItemId = topItems.firstOrNull()?.id
    LaunchedEffect(firstRankItemId) {
        if (firstRankItemId != null && !topTenRowState.isScrollInProgress && topTenRowState.firstVisibleItemIndex > 0) {
            topTenRowState.scrollToItem(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding)
    ) {
        SectionHeader(
            title = title,
            style = sectionLabelStyle,
            subtitle = subtitle,
            eyebrow = eyebrow
        )

        LazyRow(
            state = topTenRowState,
            contentPadding = rememberAdaptiveHorizontalPadding(
                baseStart = windowDimensions.horizontalMargin,
                baseEnd = windowDimensions.horizontalMargin
            ),
            horizontalArrangement = Arrangement.spacedBy(horizontalGap),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(
                items = topItems,
                key = { _, item -> "top10_${item.id}_${item.provider ?: ""}" }
            ) { index, item ->
                when (style) {
                    Top10Style.PosterTinted -> {
                        TopTenRankCardPosterTinted(
                            rank = index + 1,
                            item = item,
                            onClick = { onItemClick(item) },
                            onLongClick = onItemLongClick?.let { { it(item) } }
                        )
                    }
                    Top10Style.CinemaOutline -> {
                        TopTenRankCardCinemaOutline(
                            rank = index + 1,
                            item = item,
                            onClick = { onItemClick(item) },
                            onLongClick = onItemLongClick?.let { { it(item) } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopTenRankCardPosterTinted(
    rank: Int,
    item: MediaItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val scaleMode = LocalCardScaleMode.current
    val windowDimensions = rememberWindowDimensions()
    val posterWidth = CardDimensions.verticalWidth(scaleMode, windowDimensions.widthDp)
    val posterHeight = posterWidth / Dimens.posterAspectRatio

    val isTwoDigit = rank >= 10
    val scaleFactor = CardDimensions.phoneWidthScaleFactor(windowDimensions.widthDp)
    val tabPeekWidth = (if (isTwoDigit) 90f else 58f).dp * scaleFactor
    val totalItemWidth = posterWidth + tabPeekWidth

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) EuthopiarMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "topTenCardScale"
    )

    val tintColor = rememberPosterTint(
        itemId = item.id,
        imageUrl = item.posterUrl ?: item.backdropUrl,
        fallbackColor = Accent
    )

    val glowBrush = remember(tintColor) {
        Brush.radialGradient(
            colors = listOf(
                tintColor.copy(alpha = 0.44f),
                tintColor.copy(alpha = 0.22f),
                Color.Transparent
            )
        )
    }

    val numberBrush = remember(tintColor) {
        Brush.verticalGradient(
            colors = listOf(
                tintColor.copy(alpha = 0.96f),
                tintColor.copy(alpha = 0.22f)
            )
        )
    }

    val rankContentDesc = androidx.compose.ui.res.stringResource(
        com.kuneplay.app.R.string.home_top_10_rank_a11y,
        rank,
        item.title
    )
    Box(
        modifier = Modifier
            .width(totalItemWidth)
            .height(posterHeight)
            .semantics(mergeDescendants = true) {
                this.role = Role.Button
                this.contentDescription = rankContentDesc
            }
            .pressable(
                scaleDown = 1f,
                interactionSource = interactionSource,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .tvFocusable(shape = ShapeS)
    ) {
        // LAYER 1: GLOW (Luminous multi-stop radial diffusion centered behind numeral, radius ~140dp, BlendMode.Plus)
        val glowXOffset = if (isTwoDigit) (-18).dp else (-30).dp
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(280.dp)
                .offset(x = glowXOffset)
                .zIndex(0f)
                .drawBehind {
                    drawCircle(
                        brush = glowBrush,
                        radius = size.minDimension / 2f,
                        center = center,
                        blendMode = BlendMode.Plus
                    )
                }
        )

        // LAYER 2: RANK NUMBER (Flagship size, bold/black font weight, vertical brush 95% -> 4%, right 25-30% covered by card)
        val rankFontSize = if (isTwoDigit) 132.sp else 150.sp
        val rankLetterSpacing = if (isTwoDigit) (-0.06).em else (-0.04).em
        val rankXOffset = if (isTwoDigit) (-8).dp else (-4).dp

        Text(
            text = rank.toString(),
            style = AppTypography.numeralDisplay.copy(
                fontSize = rankFontSize,
                lineHeight = rankFontSize,
                fontWeight = FontWeight.Black,
                letterSpacing = rankLetterSpacing,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                brush = numberBrush
            ),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = rankXOffset)
                .clearAndSetSemantics { }
                .zIndex(1f)
        )

        // LAYER 3: POSTER CARD (Overlaps the right side of the numeral cleanly)
        Box(
            modifier = Modifier
                .width(posterWidth)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
                .zIndex(2f)
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .clip(ShapeS)
                .background(SurfaceLow)
                .border(Dimens.HairlineWidth, com.kuneplay.app.ui.theme.EuthopiarColors.HairlineDividerSubtle, ShapeS)
                .topTenPosterOpticalLip()
        ) {
            AppAsyncImage(
                model = item.posterUrl ?: item.backdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                titleForFallback = item.title,
                modifier = Modifier.fillMaxSize()
            )

            ReleaseStatusBadge(
                status = item.releaseStatus,
                releaseDate = item.releaseDate,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Dimens.spacing8)
            )
        }
    }
}

@Composable
private fun TopTenRankCardCinemaOutline(
    rank: Int,
    item: MediaItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val scaleMode = LocalCardScaleMode.current
    val windowDimensions = rememberWindowDimensions()
    val posterWidth = CardDimensions.verticalWidth(scaleMode, windowDimensions.widthDp)
    val posterHeight = posterWidth / Dimens.posterAspectRatio
    val isAmoled = com.kuneplay.app.ui.theme.LocalAmoledMode.current
    val density = LocalDensity.current

    val isTwoDigit = rank >= 10
    val scaleFactor = CardDimensions.phoneWidthScaleFactor(windowDimensions.widthDp)
    val tabPeekWidth = (if (isTwoDigit) 90f else 58f).dp * scaleFactor
    val totalItemWidth = posterWidth + tabPeekWidth

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) EuthopiarMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "topTenOutlineCardScale"
    )

    val strokeWidthPx = remember(density, scaleMode) {
        with(density) { (2.1.dp * scaleMode.verticalFactor).toPx().coerceIn(2.5f, 7.5f) }
    }
    val strokeBrush = remember(isAmoled) {
        Brush.verticalGradient(
            0.0f to Color.White.copy(alpha = if (isAmoled) 0.88f else 0.92f),
            0.52f to Color(0xFFC8D2E3).copy(alpha = if (isAmoled) 0.42f else 0.48f),
            1.0f to Color(0xFF7B859A).copy(alpha = 0.14f)
        )
    }
    val interiorFillColor = if (isAmoled) {
        Color.Black.copy(alpha = 0.78f)
    } else {
        Background.copy(alpha = 0.84f)
    }

    val rankContentDesc = androidx.compose.ui.res.stringResource(
        com.kuneplay.app.R.string.home_top_10_rank_a11y,
        rank,
        item.title
    )
    Box(
        modifier = Modifier
            .width(totalItemWidth)
            .height(posterHeight)
            .semantics(mergeDescendants = true) {
                this.role = Role.Button
                this.contentDescription = rankContentDesc
            }
            .pressable(
                scaleDown = 1f,
                interactionSource = interactionSource,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .tvFocusable(shape = ShapeS)
    ) {
        // LAYER 1: ARCHITECTURAL ETCHED-OUTLINE NUMERAL (Zero clunky slab, crisp OLED depth)
        val rankFontSize = if (isTwoDigit) 132.sp else 150.sp
        val rankLetterSpacing = if (isTwoDigit) (-0.06).em else (-0.04).em
        val rankXOffset = if (isTwoDigit) (-8).dp else (-4).dp

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = rankXOffset)
                .clearAndSetSemantics { }
                .zIndex(1f)
        ) {
            // Outer metallic-silver vertical gradient stroke
            Text(
                text = rank.toString(),
                style = AppTypography.numeralDisplay.copy(
                    fontSize = rankFontSize,
                    lineHeight = rankFontSize,
                    fontWeight = FontWeight.Black,
                    letterSpacing = rankLetterSpacing,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    drawStyle = Stroke(width = strokeWidthPx * 2f, join = StrokeJoin.Round),
                    brush = strokeBrush
                )
            )
            // Deep obsidian cutout core so the etched rim reads razor-sharp against any background
            Text(
                text = rank.toString(),
                style = AppTypography.numeralDisplay.copy(
                    fontSize = rankFontSize,
                    lineHeight = rankFontSize,
                    fontWeight = FontWeight.Black,
                    letterSpacing = rankLetterSpacing,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    color = interiorFillColor
                )
            )
        }

        // LAYER 2: POSTER CARD with subtle left-edge cast shadow separating it physically above the numeral
        Box(
            modifier = Modifier
                .width(posterWidth)
                .fillMaxHeight()
                .align(Alignment.CenterEnd)
                .zIndex(2f)
                .drawBehind {
                    val shadowW = 18.dp.toPx()
                    val isRtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                    val startX = if (isRtl) size.width else -shadowW
                    val endX = if (isRtl) size.width + shadowW else 0f
                    val brush = if (isRtl) {
                        Brush.horizontalGradient(
                            0.0f to Color.Black.copy(alpha = 0.62f),
                            1.0f to Color.Transparent,
                            startX = startX,
                            endX = endX
                        )
                    } else {
                        Brush.horizontalGradient(
                            0.0f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.62f),
                            startX = startX,
                            endX = endX
                        )
                    }
                    drawRect(
                        brush = brush,
                        topLeft = Offset(startX, 6.dp.toPx()),
                        size = Size(shadowW, (size.height - 12.dp.toPx()).coerceAtLeast(1f))
                    )
                }
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                }
                .clip(ShapeS)
                .background(SurfaceLow)
                .border(Dimens.HairlineWidth, com.kuneplay.app.ui.theme.EuthopiarColors.HairlineDividerSubtle, ShapeS)
                .topTenPosterOpticalLip()
        ) {
            AppAsyncImage(
                model = item.posterUrl ?: item.backdropUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                titleForFallback = item.title,
                modifier = Modifier.fillMaxSize()
            )

            ReleaseStatusBadge(
                status = item.releaseStatus,
                releaseDate = item.releaseDate,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Dimens.spacing8)
            )
        }
    }
}

private fun Modifier.topTenPosterOpticalLip(): Modifier = drawWithCache {
    val outline = ShapeS.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    val strokePx = 0.85.dp.toPx()
    val topCatchlight = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = 0.13f),
        0.26f to Color.White.copy(alpha = 0.02f),
        1.0f to Color.Transparent
    )
    onDrawWithContent {
        drawContent()
        clipPath(path) {
            drawPath(
                path = path,
                brush = topCatchlight,
                style = Stroke(width = strokePx * 2f)
            )
        }
    }
}
