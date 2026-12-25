package com.kuneplay.app.ui.search

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.kuneplay.app.ui.icons.LucideIcons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.kuneplay.app.ui.components.AnchoredInWindowGlassPopup
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.kuneplay.app.R
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.ui.components.AppAsyncImage
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.library.sanitizeTitle
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.GlassSurfaceRole
import com.kuneplay.app.ui.theme.ImdbGold
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.SkeletonBase
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.appleFrostedEdgeIllumination
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.playButtonSpringPress
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

object SearchTokens {
    val BaseBackground = EuthopiarColors.Background
    val GlassFill = EuthopiarColors.SurfaceSubtle
    val GlassFallbackFill = EuthopiarColors.GlassFallbackDark
    val GlassBorder = EuthopiarColors.HairlineBorder
    val GlassBorderActive = EuthopiarColors.HairlineBorderActive
    val HairlineColor = EuthopiarColors.HairlineDivider
    val HairlineThickness = Dimens.HairlineWidth

    val TextWhite = TextPrimary
    val TextMuted = EuthopiarColors.TextWhite72
    val TextLabel = EuthopiarColors.TextWhite54
    val DarkText = EuthopiarColors.TextDark
    val RatingGold = ImdbGold

    val HazeBlue = EuthopiarColors.AmbientIndigo
    val HazeRose = EuthopiarColors.AmbientRose

    val DropdownRadius = EuthopiarRadii.m
    val SearchBarRadius = EuthopiarRadii.card
    val BackButtonRadius = EuthopiarRadii.m
    val PopoverRadius = EuthopiarRadii.card

    val LargeHeadline: TextStyle
        get() = AppTypography.displayHero.copy(
            fontWeight = FontWeight.Medium,
            fontSize = 40.sp,
            lineHeight = 46.sp,
            letterSpacing = (-0.50).sp
        )

    val QueryHeadline: TextStyle
        get() = AppTypography.displayHero.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = (-0.40).sp
        )

    val SectionLabel: TextStyle
        get() = AppGlassTypography.sectionLabel

    val ItemTitle: TextStyle
        get() = AppTypography.titleSmall.copy(
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = TextPrimary
        )

    val BestMatchTitle: TextStyle
        get() = AppTypography.titleMedium.copy(
            fontWeight = FontWeight.Medium,
            lineHeight = 23.sp,
            color = TextPrimary
        )

    val ItemMetadata: TextStyle
        get() = AppGlassTypography.caption.copy(
            color = TextMuted
        ).tabularNumbers()
}

/**
 * Ambient Haze Background with soft atmospheric color washes.
 * Automatically bypassed in AMOLED mode and frozen without infinite transition ticks when Reduce Motion is active.
 */
@Composable
fun SearchAmbientHazeBackground(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isAmoled = LocalAmoledMode.current
    val baseBg = if (isAmoled) EuthopiarColors.AmoledBackground else SearchTokens.BaseBackground

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isAmoled) Modifier.hazeSource(state = hazeState) else Modifier)
                .background(baseBg)
                .then(
                    if (!isAmoled) {
                        Modifier.drawWithCache {
                            val maxDim = maxOf(size.width, size.height)
                            val topBrush = Brush.radialGradient(
                                0.00f to SearchTokens.HazeBlue.copy(alpha = 0.14f),
                                0.35f to SearchTokens.HazeBlue.copy(alpha = 0.08f),
                                0.70f to SearchTokens.HazeBlue.copy(alpha = 0.02f),
                                1.00f to Color.Transparent,
                                center = Offset(size.width * 0.95f, size.height * 0.10f),
                                radius = maxDim * 1.15f
                            )
                            val bottomBrush = Brush.radialGradient(
                                0.00f to SearchTokens.HazeRose.copy(alpha = 0.12f),
                                0.35f to SearchTokens.HazeRose.copy(alpha = 0.06f),
                                0.70f to SearchTokens.HazeRose.copy(alpha = 0.015f),
                                1.00f to Color.Transparent,
                                center = Offset(size.width * 0.05f, size.height * 0.85f),
                                radius = maxDim * 1.05f
                            )
                            onDrawBehind {
                                drawRect(brush = topBrush)
                                drawRect(brush = bottomBrush)
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        )
        content()
    }
}

/**
 * Standard glass surface modifier with top-lit vertical gradient hairline border,
 * AMOLED adaptation, low-end RAM fallback, and `LocalUiBlurEnabled` gating.
 */
fun Modifier.searchGlassSurface(
    shape: Shape = RoundedCornerShape(SearchTokens.SearchBarRadius),
    hazeState: HazeState? = null,
    isActive: Boolean = false,
    hasGlow: Boolean = false
): Modifier = composed {
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isLowEnd = LocalContext.current.isLowEndHardware()
    val fallbackFill = EuthopiarGlassTokens.fallbackFill(isAmoled)
    val canBlur = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null

    this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.CrystalBlurRadius
                    } else {
                        EuthopiarGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.crystalHazeTints(
                            isAmoled = isAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL
                        )
                    } else {
                        EuthopiarGlassTokens.appleDarkTints(
                            material = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                            isAmoled = isAmoled
                        )
                    }
                    noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                    fallbackTint = HazeTint(fallbackFill)
                }
            } else {
                Modifier.background(fallbackFill, shape)
            }
        )
        .then(
            if (hasGlow) {
                Modifier.drawBehind {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.08f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                    )
                }
            } else Modifier
        )
        .then(
            if (isLiquidGlass) {
                Modifier.liquidGlassButtonEdgeOverlay(
                    shape = shape,
                    isAmoled = isAmoled,
                    pressProgress = if (isActive) 0.45f else 0f
                )
            } else {
                Modifier.appleFrostedEdgeIllumination(
                    shape = shape,
                    isAmoled = isAmoled,
                    borderWidth = SearchTokens.HairlineThickness,
                    borderColorOverride = if (isActive) SearchTokens.GlassBorderActive else null,
                    showBodySheen = isActive,
                    showInnerTopGlow = canBlur
                )
            }
        )
}

/**
 * Hairline divider 0.5dp white 14% alpha across content width.
 */
@Composable
fun SearchHairlineDivider(
    modifier: Modifier = Modifier
) {
    HorizontalDivider(
        thickness = SearchTokens.HairlineThickness,
        color = SearchTokens.HairlineColor,
        modifier = modifier
    )
}

/**
 * Equal-width rounded glass dropdown box with anchored popover.
 * Supports start, center, and trailing inward anchors to prevent screen edge overflow.
 */
@Composable
fun SearchGlassDropdown(
    label: String,
    selectedValue: String?,
    options: List<String>,
    onSelect: (String) -> Unit,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onDismiss: () -> Unit,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
    isTrailing: Boolean = false,
    isCenter: Boolean = false,
    displayMapper: (String) -> String = { it }
) {
    val isFiltered = !selectedValue.isNullOrBlank() &&
            selectedValue != "All" &&
            selectedValue != "All types" &&
            selectedValue != "All genres" &&
            selectedValue != "Any year"
    val displayLabel = if (isFiltered) displayMapper(selectedValue!!) else label
    val filterA11yLabel = stringResource(R.string.search_filter_a11y, label, displayLabel)
    val reduceMotion = LocalReduceMotion.current

    val chevronAngle by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) androidx.compose.animation.core.snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "chevronRotation"
    )

    var triggerBounds by remember { mutableStateOf<Rect?>(null) }

    // Outer box has 48dp height for accessible tap target
    Box(
        modifier = modifier
            .height(Dimens.minTouchTarget)
            .onGloballyPositioned { triggerBounds = it.boundsInRoot() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.chipHeight)
                .searchGlassSurface(
                    shape = ShapeM,
                    hazeState = hazeState,
                    isActive = isFiltered || isExpanded
                )
                .tvFocusable(shape = ShapeM)
                .pressable(
                    role = Role.DropdownList,
                    onClickLabel = filterA11yLabel,
                    onClick = onToggleExpand
                )
                .padding(horizontal = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AnimatedContent(
                    targetState = displayLabel,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(androidx.compose.animation.core.snap()) togetherWith fadeOut(androidx.compose.animation.core.snap())
                        } else {
                            fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                        }
                    },
                    modifier = Modifier.weight(1f),
                    label = "dropdownLabelCrossfade"
                ) { currentLabel ->
                    Text(
                        text = currentLabel,
                        style = AppTypography.bodySmall.copy(
                            fontWeight = if (isFiltered) FontWeight.Medium else FontWeight.Normal,
                            color = if (isFiltered) TextPrimary else SearchTokens.TextMuted
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = if (isFiltered) TextPrimary else SearchTokens.TextMuted,
                    modifier = Modifier
                        .size(Dimens.iconS)
                        .graphicsLayer { rotationZ = chevronAngle }
                )
            }
        }

        var isPopupRendered by remember { mutableStateOf(false) }
        val popupAnim = remember { Animatable(0f) }

        LaunchedEffect(isExpanded) {
            if (isExpanded) {
                isPopupRendered = true
                if (reduceMotion) {
                    popupAnim.snapTo(1f)
                } else {
                    popupAnim.animateTo(1f, EuthopiarMotionTokens.SpringDialogScale)
                }
            } else if (isPopupRendered) {
                if (reduceMotion) {
                    popupAnim.snapTo(0f)
                    isPopupRendered = false
                } else {
                    popupAnim.animateTo(0f, tween(Motion.DurationPopoverExit, easing = Motion.EaseOutQuint))
                    isPopupRendered = false
                }
            }
        }

        if (isPopupRendered) {
            val density = LocalDensity.current
            val popoverScale = EuthopiarMotionTokens.PopoverInitialScale + ((1f - EuthopiarMotionTokens.PopoverInitialScale) * popupAnim.value)
            val popoverAlpha = popupAnim.value
            val popoverOffsetY = (1f - popupAnim.value) * (-6f) * density.density

            val popupAlignment = when {
                isTrailing -> Alignment.TopEnd
                isCenter -> Alignment.TopCenter
                else -> Alignment.TopStart
            }
            val origin = when {
                isTrailing -> TransformOrigin(1f, 0f)
                isCenter -> TransformOrigin(0.5f, 0f)
                else -> TransformOrigin(0f, 0f)
            }

            AnchoredInWindowGlassPopup(
                overlayKey = "search_filter_${label}_${isTrailing}_${isCenter}",
                visible = true,
                triggerBoundsInRoot = triggerBounds,
                alignment = popupAlignment,
                verticalOffsetPx = with(density) { Dimens.minTouchTarget.roundToPx() },
                onDismissRequest = onDismiss
            ) { inWindowHaze ->
                val isAmoled = LocalAmoledMode.current

                Box(
                    modifier = Modifier
                        .widthIn(min = 152.dp, max = 224.dp)
                        .heightIn(max = 280.dp)
                        .graphicsLayer {
                            scaleX = popoverScale
                            scaleY = popoverScale
                            alpha = popoverAlpha
                            translationY = popoverOffsetY
                            transformOrigin = origin
                        }
                        .euthopiarGlassCard(
                            shape = ShapeCard,
                            hazeState = inWindowHaze ?: hazeState,
                            isAmoled = isAmoled,
                            useSpecularBrush = true
                        )
                        .padding(vertical = Dimens.spacing4)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        options.forEachIndexed { index, option ->
                            val isChosen = if (selectedValue == null) {
                                option == "All" || option == "All types" || option == "All genres" || option == "Any year"
                            } else {
                                option.equals(selectedValue, ignoreCase = true)
                            }

                            val rowAlpha by animateFloatAsState(
                                targetValue = if (isExpanded) 1f else 0f,
                                animationSpec = if (reduceMotion) androidx.compose.animation.core.snap() else tween(
                                    durationMillis = Motion.DurationPopoverEnter,
                                    delayMillis = if (index < 5) index * 16 else 80
                                ),
                                label = "rowAlpha_$index"
                            )

                            val optionLabel = displayMapper(option)
                            val selectOptionLabel = stringResource(R.string.search_select_option_a11y, optionLabel)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = Dimens.minTouchTarget)
                                    .graphicsLayer { alpha = rowAlpha }
                                    .tvFocusable(shape = ShapeS)
                                    .pressable(
                                        role = Role.RadioButton,
                                        onClickLabel = selectOptionLabel,
                                        onClick = {
                                            onSelect(option)
                                            onDismiss()
                                        }
                                    )
                                    .padding(horizontal = Dimens.spacing12),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = optionLabel,
                                    style = AppTypography.bodySmall.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (isChosen) FontWeight.Medium else FontWeight.Normal,
                                        color = if (isChosen) TextPrimary else SearchTokens.TextMuted
                                    ).tabularNumbers(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )

                                if (isChosen) {
                                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                                    val checkScale by animateFloatAsState(
                                        targetValue = 1f,
                                        animationSpec = if (reduceMotion) androidx.compose.animation.core.snap() else EuthopiarMotionTokens.SpringMicro,
                                        label = "checkScale"
                                    )
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = stringResource(R.string.onboarding_selected_desc),
                                        tint = TextPrimary,
                                        modifier = Modifier
                                            .size(Dimens.iconS)
                                            .graphicsLayer {
                                                scaleX = checkScale
                                                scaleY = checkScale
                                            }
                                    )
                                }
                            }

                            if (index < options.lastIndex) {
                                SearchHairlineDivider(
                                    modifier = Modifier.padding(horizontal = Dimens.spacing12)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Recent search vertical list row flush with the 20dp global rail.
 */
@Composable
fun RecentSearchRow(
    query: String,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Dimens.minTouchTarget)
                .tvFocusable(shape = ShapeS)
                .pressable(
                    role = Role.Button,
                    onClickLabel = "Search for $query",
                    onClick = onClick
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.History,
                contentDescription = null,
                tint = SearchTokens.TextLabel,
                modifier = Modifier.size(Dimens.iconM)
            )

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Text(
                text = query,
                style = AppTypography.bodyLarge.copy(fontSize = 15.sp, color = TextPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .size(Dimens.minTouchTarget)
                    .tvFocusable(shape = CircleShape)
                    .pressable(
                        role = Role.Button,
                        onClickLabel = "Remove $query from recent searches",
                        onClick = onRemove
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Remove $query",
                    tint = SearchTokens.TextLabel,
                    modifier = Modifier.size(Dimens.iconS)
                )
            }
        }

        SearchHairlineDivider()
    }
}

/**
 * Trending today ranked list row with 2:3 poster art and tabular numerals.
 */
@Composable
fun TrendingRankedRow(
    rank: Int,
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rankStr = String.format("%02d", rank)
    val rankAlpha = when (rank) {
        1 -> 0.92f
        2 -> 0.68f
        else -> 0.54f
    }

    val typeLabel = when (item.type) {
        MediaType.MOVIE -> "Movie"
        MediaType.TV_SERIES -> "Series"
        MediaType.ANIME -> "Anime"
        MediaType.LIVE_TV -> "Live TV"
    }

    val metadataText = listOfNotNull(
        typeLabel,
        item.year?.toString(),
        item.quality?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .tvFocusable(shape = ShapeS)
                .pressable(
                    onClickLabel = "Open ${item.title}",
                    onClick = onClick
                )
                .padding(vertical = Dimens.spacing8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Rank numeral with tabular digits
            Text(
                text = rankStr,
                style = AppTypography.titleLarge.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 28.sp,
                    lineHeight = 30.sp,
                    letterSpacing = (-0.02).sp,
                    color = Color.White.copy(alpha = rankAlpha)
                ).tabularNumbers(),
                modifier = Modifier.width(Dimens.spacing40)
            )

            // Poster thumbnail 36x54dp (exact 2:3 cinematic ratio)
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 54.dp)
                    .clip(ShapeS)
                    .background(EuthopiarColors.SurfaceLow)
                    .border(SearchTokens.HairlineThickness, SearchTokens.HairlineColor, ShapeS),
                contentAlignment = Alignment.Center
            ) {
                val poster = item.posterUrl ?: item.backdropUrl
                AppAsyncImage(
                    model = poster,
                    contentDescription = item.title,
                    titleForFallback = item.title,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = sanitizeTitle(item.title),
                    style = SearchTokens.ItemTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(Dimens.spacing2))

                Text(
                    text = metadataText,
                    style = SearchTokens.ItemMetadata,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        SearchHairlineDivider()
    }
}

/**
 * First result row: Best match with exact 2:3 poster (64x96dp), isolated Play button, and golden star rating.
 */
@Composable
fun BestMatchResultRow(
    item: MediaItem,
    onPlay: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val typeLabel = when (item.type) {
        MediaType.MOVIE -> "Movie"
        MediaType.TV_SERIES -> "Series"
        MediaType.ANIME -> "Anime"
        MediaType.LIVE_TV -> "Live TV"
    }

    val metadata = listOfNotNull(
        typeLabel,
        item.year?.toString(),
        item.quality?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    val ratingNum = item.rating?.toFloatOrNull()?.let { String.format("%.1f", it) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .tvFocusable(shape = ShapeM)
                .pressable(
                    onClickLabel = "Open ${item.title}",
                    onClick = onClick
                )
                .padding(vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Poster 64 x 96 dp (exact 2:3 cinematic ratio on 4dp grid)
            Box(
                modifier = Modifier
                    .size(width = 64.dp, height = 96.dp)
                    .clip(ShapeM)
                    .background(EuthopiarColors.SurfaceLow)
                    .border(SearchTokens.HairlineThickness, SearchTokens.HairlineColor, ShapeM),
                contentAlignment = Alignment.Center
            ) {
                val poster = item.posterUrl ?: item.backdropUrl
                AppAsyncImage(
                    model = poster,
                    contentDescription = item.title,
                    titleForFallback = item.title,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Best match",
                    style = SearchTokens.SectionLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(Dimens.spacing2))

                Text(
                    text = sanitizeTitle(item.title),
                    style = SearchTokens.BestMatchTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(Dimens.spacing4))

                Text(
                    text = metadata,
                    style = SearchTokens.ItemMetadata,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(Dimens.spacing4))

                // Play pill button with 48dp hit area floor & isolated click consumption
                Box(
                    modifier = Modifier
                        .height(Dimens.minTouchTarget)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* absorb taps to prevent row click bubbling */ },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .height(Dimens.chipHeight)
                            .clip(ShapeS)
                            .background(TextPrimary)
                            .tvFocusable(shape = ShapeS)
                            .playButtonSpringPress(
                                role = Role.Button,
                                onClickLabel = "Play ${item.title}",
                                onClick = onPlay
                            )
                            .padding(horizontal = Dimens.spacing12),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Play,
                                contentDescription = null,
                                tint = SearchTokens.DarkText,
                                modifier = Modifier.size(Dimens.iconS)
                            )
                            Text(
                                text = "Play",
                                style = AppTypography.bodySmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = SearchTokens.DarkText
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Rating aligned to right with filled star and tabular numbers
            if (ratingNum != null) {
                Spacer(modifier = Modifier.width(Dimens.spacing8))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Rating $ratingNum",
                        tint = SearchTokens.RatingGold,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                    Text(
                        text = ratingNum,
                        style = AppTypography.timeLabel.copy(color = TextPrimary)
                    )
                }
            }
        }

        SearchHairlineDivider()
    }
}

/**
 * Compact result row: poster 40x60 (2:3 ratio), title, quality metadata, and filled star rating.
 */
@Composable
fun CompactResultRow(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val typeLabel = when (item.type) {
        MediaType.MOVIE -> "Movie"
        MediaType.TV_SERIES -> "Series"
        MediaType.ANIME -> "Anime"
        MediaType.LIVE_TV -> "Live TV"
    }

    val metadata = listOfNotNull(
        typeLabel,
        item.year?.toString(),
        item.quality?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    val ratingNum = item.rating?.toFloatOrNull()?.let { String.format("%.1f", it) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .tvFocusable(shape = ShapeS)
                .pressable(
                    onClickLabel = "Open ${item.title}",
                    onClick = onClick
                )
                .padding(vertical = Dimens.spacing8),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Poster 40 x 60 dp (exact 2:3 cinematic ratio on 4dp grid)
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 60.dp)
                    .clip(ShapeS)
                    .background(EuthopiarColors.SurfaceLow)
                    .border(SearchTokens.HairlineThickness, SearchTokens.HairlineColor, ShapeS),
                contentAlignment = Alignment.Center
            ) {
                val poster = item.posterUrl ?: item.backdropUrl
                AppAsyncImage(
                    model = poster,
                    contentDescription = item.title,
                    titleForFallback = item.title,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = sanitizeTitle(item.title),
                    style = SearchTokens.ItemTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(Dimens.spacing2))

                Text(
                    text = metadata,
                    style = SearchTokens.ItemMetadata,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (ratingNum != null) {
                Spacer(modifier = Modifier.width(Dimens.spacing8))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Rating $ratingNum",
                        tint = SearchTokens.RatingGold,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                    Text(
                        text = ratingNum,
                        style = AppTypography.timeLabel.copy(color = TextPrimary)
                    )
                }
            }
        }

        SearchHairlineDivider()
    }
}

/**
 * Calm, minimal placeholder row (no infinite shimmer loops).
 */
@Composable
fun ResultSkeletonRow(
    isFirst: Boolean,
    modifier: Modifier = Modifier
) {
    val blockColor = SkeletonBase

    Column(modifier = modifier.fillMaxWidth()) {
        if (isFirst) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.spacing12),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 96.dp)
                        .clip(ShapeM)
                        .background(blockColor)
                )

                Spacer(modifier = Modifier.width(Dimens.spacing12))

                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(width = 72.dp, height = 12.dp)
                            .clip(RoundedCornerShape(EuthopiarRadii.xs))
                            .background(blockColor)
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(EuthopiarRadii.xs))
                            .background(blockColor)
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Box(
                        modifier = Modifier
                            .size(width = 92.dp, height = 12.dp)
                            .clip(RoundedCornerShape(EuthopiarRadii.xs))
                            .background(blockColor)
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing12))
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 28.dp)
                            .clip(ShapeS)
                            .background(blockColor)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .padding(vertical = Dimens.spacing8),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 60.dp)
                        .clip(ShapeS)
                        .background(blockColor)
                )

                Spacer(modifier = Modifier.width(Dimens.spacing12))

                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.65f)
                            .height(16.dp)
                            .clip(RoundedCornerShape(EuthopiarRadii.xs))
                            .background(blockColor)
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Box(
                        modifier = Modifier
                            .size(width = 80.dp, height = 12.dp)
                            .clip(RoundedCornerShape(EuthopiarRadii.xs))
                            .background(blockColor)
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.spacing12))

                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 12.dp)
                        .clip(RoundedCornerShape(EuthopiarRadii.xs))
                        .background(blockColor)
                )
            }
        }

        SearchHairlineDivider()
    }
}

/**
 * Glass snackbar toast for "Recent searches cleared" with Undo button.
 * Includes imePadding to ride cleanly above the keyboard.
 */
@Composable
fun SearchGlassToast(
    message: String,
    actionLabel: String?,
    onActionClick: () -> Unit,
    isVisible: Boolean,
    hazeState: HazeState?,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    AnimatedVisibility(
        visible = isVisible,
        enter = if (reduceMotion) fadeIn(androidx.compose.animation.core.snap()) else (
            slideInVertically(
                initialOffsetY = { it },
                animationSpec = EuthopiarMotionTokens.SpringSpatial
            ) + fadeIn(tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint))
        ),
        exit = if (reduceMotion) fadeOut(androidx.compose.animation.core.snap()) else (
            slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(Motion.DurationExit, easing = Motion.EaseOutQuint)
            ) + fadeOut(tween(Motion.DurationExit))
        ),
        modifier = modifier.imePadding()
    ) {
        val toastShape = RoundedCornerShape(13.dp)
        val actionShape = RoundedCornerShape(9.dp)
        val hasAction = actionLabel != null

        Box(
            modifier = Modifier
                .widthIn(min = 148.dp, max = 332.dp)
                .euthopiarGlassCard(
                    shape = toastShape,
                    hazeState = hazeState,
                    cornerRadius = 13.dp,
                    useSpecularBrush = true,
                    surfaceRole = GlassSurfaceRole.COMPACT_PILL
                )
                .padding(
                    start = 14.dp,
                    end = if (hasAction) 6.dp else 14.dp,
                    top = 4.dp,
                    bottom = 4.dp
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = message,
                    style = AppTypography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        color = EuthopiarColors.TextWhite96
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(vertical = 6.dp)
                )

                if (actionLabel != null) {
                    Box(
                        modifier = Modifier
                            .width(Dimens.HairlineWidth)
                            .height(16.dp)
                            .background(EuthopiarColors.HairlineDivider)
                    )
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(actionShape)
                            .tvFocusable(shape = actionShape)
                            .adaptiveGlassPressable(
                                liquidSwellScale = 1.04f,
                                frostedScaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                role = Role.Button,
                                onClickLabel = actionLabel,
                                onClick = onActionClick
                            )
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = actionLabel,
                            style = AppTypography.labelMedium.copy(
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = EuthopiarColors.TextWhite96
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
