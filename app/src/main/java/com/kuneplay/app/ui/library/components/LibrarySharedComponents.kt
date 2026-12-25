package com.kuneplay.app.ui.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.kuneplay.app.ui.components.AnchoredInWindowGlassPopup
import com.kuneplay.app.ui.components.HeaderGlassActionButton
import com.kuneplay.app.ui.library.LibraryColors
import com.kuneplay.app.ui.library.LibraryDimens
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.LiquidBackdropController
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.liquidBackdropSource
import com.kuneplay.app.ui.theme.liquidButtonIconMotion
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberGpuToggleProgress
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/**
 * Standard glass surface modifier for Library delegating to centralized [euthopiarGlassCard].
 * Automatically respects [LocalUiBlurEnabled], [LocalAmoledMode], API >= 31 gate, and low-end RAM fallback.
 */
fun Modifier.libraryGlassSurface(
    shape: Shape = RoundedCornerShape(LibraryDimens.controlRadius),
    hazeState: HazeState? = null,
    isActive: Boolean = false,
    alphaFill: Float = 0.07f
): Modifier = euthopiarGlassCard(
    shape = shape,
    hazeState = hazeState,
    borderWidth = EuthopiarGlassTokens.HairlineWidth,
    borderColor = if (isActive) EuthopiarColors.HairlineBorderActive else EuthopiarGlassTokens.HairlineBorder,
    useLocalActiveHaze = false
)

/**
 * 0.5dp hairline divider using canonical [EuthopiarColors.HairlineDivider].
 */
@Composable
fun LibraryHairlineDivider(
    modifier: Modifier = Modifier
) {
    HorizontalDivider(
        thickness = EuthopiarGlassTokens.HairlineWidth,
        color = EuthopiarColors.HairlineDivider,
        modifier = modifier
    )
}

/**
 * Thin 2dp GPU-scaled progress bar (zero measure/layout relayout on progress ticks).
 */
@Composable
fun LibraryProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "libraryProgressBar"
    )

    Box(
        modifier = modifier
            .height(LibraryDimens.progressBarHeight)
            .clip(CircleShape)
            .background(LibraryColors.ProgressTrack)
    ) {
        if (animatedProgress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = animatedProgress
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .clip(CircleShape)
                    .background(LibraryColors.ProgressFill)
            )
        }
    }
}

/**
 * Static ambient radial wash with smooth color crossfade on tab switches (zero idle frame loops).
 * Disabled in AMOLED mode for pure black contrast.
 */
@Composable
fun LibraryAmbientHazeBackground(
    tabIndex: Int,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    liquidController: LiquidBackdropController? = null,
    captureLiquid: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val baseBg = if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background

    val (rawTopColor, rawBottomColor) = when (tabIndex) {
        0 -> LibraryColors.HazeTeal to LibraryColors.HazeIndigo
        2 -> LibraryColors.HazeViolet to LibraryColors.HazeIndigo
        else -> LibraryColors.HazeIndigo to LibraryColors.HazeRose
    }
    val topBlobColor by animateColorAsState(
        targetValue = rawTopColor,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "topBlobColor"
    )
    val bottomBlobColor by animateColorAsState(
        targetValue = rawBottomColor,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "bottomBlobColor"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .liquidBackdropSource(controller = liquidController, active = captureLiquid)
    ) {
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
                                0.00f to topBlobColor.copy(alpha = 0.14f),
                                0.35f to topBlobColor.copy(alpha = 0.07f),
                                0.70f to topBlobColor.copy(alpha = 0.02f),
                                1.00f to Color.Transparent,
                                center = Offset(size.width * 0.92f, size.height * 0.10f),
                                radius = maxDim * 1.1f
                            )
                            val bottomBrush = Brush.radialGradient(
                                0.00f to bottomBlobColor.copy(alpha = 0.12f),
                                0.35f to bottomBlobColor.copy(alpha = 0.06f),
                                0.70f to bottomBlobColor.copy(alpha = 0.02f),
                                1.00f to Color.Transparent,
                                center = Offset(size.width * 0.08f, size.height * 0.86f),
                                radius = maxDim * 1.0f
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
 * Glass toggle switch for "Offline only" using GPU `graphicsLayer { translationX }`.
 */
@Composable
fun LibraryGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val toggleProgress by rememberGpuToggleProgress(checked)
    val startPx = with(density) { 2.dp.toPx() }
    val endPx = with(density) { 16.dp.toPx() }

    val trackAlpha by animateFloatAsState(
        targetValue = if (checked) 0.18f else 0.07f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "trackAlpha"
    )

    val borderAlpha by animateFloatAsState(
        targetValue = if (checked) 0.32f else 0.16f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "borderAlpha"
    )

    val knobColor = if (checked) Color.White else EuthopiarColors.TextWhite54

    Box(
        modifier = modifier
            .size(Dimens.minTouchTarget)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                enabled = enabled,
                onClickLabel = "Offline only, switch, ${if (checked) "on" else "off"}"
            ) {
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = LibraryDimens.toggleWidth, height = LibraryDimens.toggleHeight)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = trackAlpha))
                .border(EuthopiarGlassTokens.HairlineWidth, Color.White.copy(alpha = borderAlpha), CircleShape)
                .padding(vertical = Dimens.spacing2),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = startPx + (endPx - startPx) * toggleProgress
                    }
                    .size(LibraryDimens.toggleKnobSize)
                    .clip(CircleShape)
                    .background(knobColor)
            )
        }
    }
}

/**
 * Rounded glass dropdown (32dp visual height inside 48dp accessible touch box)
 * with origin-aware GPU popover reveal and 48dp option rows.
 */
@Composable
fun LibraryGlassDropdown(
    selectedLabel: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onDismiss: () -> Unit,
    hazeState: HazeState?,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val chevronAngle by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint),
        label = "chevronAngle"
    )

    var triggerBounds by remember { mutableStateOf<Rect?>(null) }

    Box(
        modifier = modifier
            .height(Dimens.minTouchTarget)
            .onGloballyPositioned { triggerBounds = it.boundsInRoot() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(LibraryDimens.dropdownHeight)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    role = Role.DropdownList,
                    onClickLabel = "Sort by, currently $selectedLabel",
                    onClick = onToggleExpand
                )
                .libraryGlassSurface(
                    shape = RoundedCornerShape(LibraryDimens.dropdownRadius),
                    hazeState = hazeState,
                    isActive = isExpanded
                )
                .padding(horizontal = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = selectedLabel,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.5.sp,
                        color = Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = EuthopiarColors.TextWhite72,
                    modifier = Modifier
                        .size(Dimens.iconS)
                        .graphicsLayer { rotationZ = chevronAngle }
                )
            }
        }

        var isPopupRendered by remember { mutableStateOf(false) }
        val popupAnim = remember { Animatable(0f) }

        LaunchedEffect(isExpanded, reduceMotion) {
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
            val t = popupAnim.value.coerceIn(0f, 1.15f)
            val popoverScale = if (reduceMotion) 1f else EuthopiarMotionTokens.PopoverInitialScale + (1f - EuthopiarMotionTokens.PopoverInitialScale) * t
            val popoverAlpha = popupAnim.value.coerceIn(0f, 1f)
            val popoverOffsetY = if (reduceMotion) 0f else (1f - popupAnim.value) * with(density) { (-6).dp.toPx() }

            AnchoredInWindowGlassPopup(
                overlayKey = "library_sort_dropdown",
                visible = true,
                triggerBoundsInRoot = triggerBounds,
                alignment = Alignment.TopStart,
                verticalOffsetPx = with(density) { Dimens.spacing48.roundToPx() },
                onDismissRequest = onDismiss
            ) { inWindowHaze ->
                val isAmoled = LocalAmoledMode.current
                val popoverShape = ShapeM

                Box(
                    modifier = Modifier
                        .widthIn(min = 168.dp, max = 240.dp)
                        .graphicsLayer {
                            scaleX = popoverScale
                            scaleY = popoverScale
                            alpha = popoverAlpha
                            translationY = popoverOffsetY
                            transformOrigin = TransformOrigin(0f, 0f)
                        }
                        .euthopiarGlassCard(
                            shape = popoverShape,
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
                            val isChosen = option.equals(selectedLabel, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                    .pressable(
                                        scaleDown = 0.98f,
                                        role = Role.Button,
                                        onClick = {
                                            onSelect(option)
                                            onDismiss()
                                        }
                                    )
                                    .padding(horizontal = Dimens.spacing16),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = option,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = if (isChosen) FontWeight.Medium else FontWeight.Normal,
                                        fontSize = 13.sp,
                                        color = if (isChosen) Color.White else EuthopiarColors.TextWhite54
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                if (isChosen) {
                                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconS)
                                    )
                                }
                            }

                            if (index < options.lastIndex) {
                                LibraryHairlineDivider(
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
 * Glass pill with 48dp minimum touch target wrapper and GPU spring press.
 */
@Composable
fun LibraryGlassPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isPrimary: Boolean = false,
    hazeState: HazeState? = null
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (isPrimary) {
                        Modifier
                            .clip(CircleShape)
                            .background(Color.White)
                    } else {
                        Modifier.libraryGlassSurface(
                            shape = ShapeM,
                            hazeState = hazeState
                        )
                    }
                )
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isPrimary) EuthopiarColors.TextDark else Color.White,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
                Text(
                    text = text,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = if (isPrimary) FontWeight.Medium else FontWeight.Normal,
                        fontSize = 13.sp,
                        color = if (isPrimary) EuthopiarColors.TextDark else Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Glass rounded square icon tile with outline icon inside.
 */
@Composable
fun LibraryGlassIconTile(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    radius: Dp = EuthopiarRadii.m,
    iconSize: Dp = Dimens.iconM,
    hazeState: HazeState? = null
) {
    Box(
        modifier = modifier
            .size(size)
            .libraryGlassSurface(
                shape = RoundedCornerShape(radius),
                hazeState = hazeState
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = EuthopiarColors.TextWhite82,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Header circle back button matching Home Header tokens.
 */
@Composable
fun LibraryGlassBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    floatingOverArtwork: Boolean = false
) {
    val reduceMotion = LocalReduceMotion.current
    HeaderGlassActionButton(
        onClickLabel = "Go back",
        onClick = onClick,
        modifier = modifier,
        floatingOverArtwork = floatingOverArtwork,
        hazeState = hazeState,
        reduceMotion = reduceMotion
    ) { pressProgress ->
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = "Back",
            tint = Color.White,
            modifier = Modifier
                .size(Dimens.iconM)
                .liquidButtonIconMotion(
                    pressProgress = pressProgress,
                    nudgeX = (-2).dp,
                    scaleBoost = 0.16f,
                    reduceMotion = reduceMotion
                )
        )
    }
}

/**
 * Header circle overflow button matching Home Header tokens.
 */
@Composable
fun LibraryGlassOverflowButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    floatingOverArtwork: Boolean = false
) {
    val reduceMotion = LocalReduceMotion.current
    HeaderGlassActionButton(
        onClickLabel = "More options",
        onClick = onClick,
        modifier = modifier,
        floatingOverArtwork = floatingOverArtwork,
        hazeState = hazeState,
        reduceMotion = reduceMotion
    ) { pressProgress ->
        Icon(
            imageVector = Icons.Outlined.MoreVert,
            contentDescription = "More options",
            tint = Color.White,
            modifier = Modifier
                .size(Dimens.iconM)
                .liquidButtonIconMotion(
                    pressProgress = pressProgress,
                    scaleBoost = 0.16f,
                    reduceMotion = reduceMotion
                )
        )
    }
}
