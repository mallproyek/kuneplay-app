package com.kuneplay.app.ui.settings.components

import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.ui.components.EuthopiarStickyHeaderBar
import com.kuneplay.app.ui.components.HeaderGlassActionButton
import com.kuneplay.app.ui.components.IsolateSeparateWindowOverlayLocals
import com.kuneplay.app.ui.components.RegisterInWindowGlassOverlay
import com.kuneplay.app.ui.components.rememberWindowSafeGlassOverlayHost
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.GlassSurfaceRole
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.glassElevationShadow
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.liquidBackdropSource
import com.kuneplay.app.ui.theme.liquidButtonIconMotion
import com.kuneplay.app.ui.theme.originPopoverReveal
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberActiveScreenLiquidBackdropController
import com.kuneplay.app.ui.theme.rememberGpuToggleProgress
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Global Design Tokens for the Euthopiar Settings Overhaul.
 * Delegates internally to canonical `ui/theme/` tokens while preserving public tested API fields.
 */
object SettingsTokens {
    val LcdBackground = EuthopiarColors.LcdBackground
    val AmoledBackground = EuthopiarColors.AmoledBackground

    val GlassFillLcd = Color.White.copy(alpha = 0.07f)
    val GlassFillAmoled = EuthopiarColors.SurfaceSubtle
    val GlassFillPressed = EuthopiarColors.SurfaceElevated
    val GlassFillDisabled = EuthopiarColors.SurfaceDisabled

    val HairlineBorder = EuthopiarColors.HairlineBorder
    val HairlineBorderBright = Color.White.copy(alpha = 0.32f)
    val HairlineDivider = Color.White.copy(alpha = 0.14f)
    val HairlineDividerSubtle = EuthopiarColors.SurfacePressed

    val HairlineWidth = Dimens.HairlineWidth

    val LowEndFallback = EuthopiarColors.GlassFallbackDark
    val PopoverFallback = EuthopiarColors.GlassFallbackDark

    val PopoverFillLcd = EuthopiarColors.GlassBaseDark.copy(alpha = 0.72f)
    val PopoverFillAmoled = EuthopiarColors.GlassAmoledBase.copy(alpha = 0.78f)

    val TextWhite96 = EuthopiarColors.TextWhite96
    val TextWhite88 = EuthopiarColors.TextWhite88
    val TextWhite82 = EuthopiarColors.TextWhite82
    val TextWhite72 = EuthopiarColors.TextWhite72
    val TextWhite54 = EuthopiarColors.TextWhite54
    val TextWhite45 = EuthopiarColors.TextWhite45
    val TextWhite42 = EuthopiarColors.TextWhite42
    val TextWhite40 = Color.White.copy(alpha = 0.40f)
    val TextWhite30 = Color.White.copy(alpha = 0.30f)
    val TextDark = EuthopiarColors.TextDark

    // Corner Radii (preserving test-contract field values while aligning shared shapes to EuthopiarRadii)
    val RadiusChip = EuthopiarRadii.s
    val RadiusControl = EuthopiarRadii.m
    val RadiusTile = 13.dp
    val RadiusTileEmblem = 15.dp
    val RadiusPopover = 18.dp
    val RadiusPreviewCard = EuthopiarRadii.l
    val RadiusDialog = EuthopiarRadii.dialog
    val RadiusPill = 999.dp

    // Ambient Haze washes for LCD dark mode (delegated to EuthopiarColors)
    val HazeIndigoBlob = EuthopiarColors.AmbientIndigo
    val HazeVioletBlob = EuthopiarColors.AmbientViolet
    val HazeTealBlob = EuthopiarColors.AmbientTeal
}

/**
 * Universal frosted glass modifier with Haze blur, AMOLED true black, and low-end fallback.
 * Reserves Haze blur exclusively for elevated overlays/bars/popovers and avoids double-painting
 * opaque backgrounds on top of [hazeEffect].
 */
fun Modifier.settingsGlass(
    shape: Shape = RoundedCornerShape(SettingsTokens.RadiusControl),
    hazeState: HazeState? = null,
    blurRadius: Dp = EuthopiarGlassTokens.AppleFrostBlurRadius,
    customBorderColor: Color = SettingsTokens.HairlineBorder,
    borderWidth: Dp = SettingsTokens.HairlineWidth,
    customFill: Color? = null
): Modifier = composed {
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = LocalContext.current.isLowEndHardware()

    val canBlur = uiBlurEnabled && !isLowEnd && !isAmoled && hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val fallback = customFill ?: if (isLowEnd) EuthopiarGlassTokens.fallbackFill(isAmoled) else {
        if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd
    }

    this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                    this.blurRadius = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.CrystalBlurRadius
                    } else {
                        blurRadius
                    }
                    tints = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.crystalHazeTints(
                            isAmoled = isAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL
                        )
                    } else {
                        EuthopiarGlassTokens.appleDarkTints(
                            material = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                            isAmoled = isAmoled,
                            customFill = customFill
                        )
                    }
                    noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                    fallbackTint = HazeTint(EuthopiarGlassTokens.fallbackFill(isAmoled))
                }
            } else {
                Modifier.background(fallback, shape)
            }
        )
        .then(
            when {
                isLiquidGlass && canBlur && borderWidth > 0.dp -> Modifier.liquidGlassButtonEdgeOverlay(
                    shape = shape,
                    isAmoled = isAmoled
                )
                borderWidth > 0.dp -> Modifier.border(borderWidth, customBorderColor, shape)
                else -> Modifier
            }
        )
}

/**
 * Tactile physics press scale modifier for interactive rows, buttons, and settings surfaces.
 * Delegates to canonical [Modifier.pressable] in `ui/theme/Motion.kt`.
 */
fun Modifier.settingsPressable(
    enabled: Boolean = true,
    scaleDown: Float = EuthopiarMotionTokens.PressScaleLarge,
    pressedAlpha: Float = 0.90f,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    onClick: () -> Unit
): Modifier = pressable(
    enabled = enabled,
    scaleDown = scaleDown,
    pressedAlpha = pressedAlpha,
    role = role,
    onClickLabel = onClickLabel,
    onClick = onClick
)

/**
 * Architectural Settings Page Scaffold with:
 * - Dynamic AMOLED True Black (#000000) vs LCD Dark (#09090D) Canvas transition
 * - Subtle ambient radial washes behind scrolling content in LCD mode (disabled in AMOLED)
 * - Pinned frosted glass top bar with crossfading title on scroll
 * - 40x40dp glass back button inside a 48x48dp touch target
 * - Large 32sp Medium headline with tight tracking
 */
@Composable
fun SettingsScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState = rememberHazeState(),
    overlay: @Composable (BoxScope.(HazeState) -> Unit)? = null,
    content: @Composable ColumnScope.(HazeState) -> Unit
) {
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val scrollState = rememberScrollState()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isLowEnd = LocalContext.current.isLowEndHardware()

    // Smooth canvas background transition
    val animatedBgColor by animateColorAsState(
        targetValue = if (isAmoled) SettingsTokens.AmoledBackground else SettingsTokens.LcdBackground,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "scaffoldBg"
    )

    // Collapsing header threshold in px (~80dp)
    val collapseThresholdPx = with(density) { 80.dp.roundToPx() }
    val isScrolledPastHeadline by remember(collapseThresholdPx) {
        derivedStateOf { scrollState.value > collapseThresholdPx }
    }
    val settingsBackdropController = rememberActiveScreenLiquidBackdropController()
    val settingsAmbientHazeState = rememberHazeState()

    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val statusBarTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(animatedBgColor)
    ) {
        // Outer source captures BOTH ambient gradient and scrolling content for sticky header + modal overlays.
        // Inner sibling Box captures ONLY the ambient gradient into settingsAmbientHazeState so in-page glass cards never self-nest.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .liquidBackdropSource(settingsBackdropController, active = settingsBackdropController != null)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (!isAmoled) Modifier.hazeSource(state = settingsAmbientHazeState) else Modifier)
                    .background(animatedBgColor)
                    .then(
                        if (!isAmoled) {
                            Modifier.drawWithCache {
                                val maxDim = maxOf(size.width, size.height)
                                val topBrush = Brush.radialGradient(
                                    0.00f to SettingsTokens.HazeIndigoBlob.copy(alpha = 0.14f),
                                    0.45f to SettingsTokens.HazeIndigoBlob.copy(alpha = 0.07f),
                                    0.80f to Color.Transparent,
                                    center = Offset(size.width * 0.88f, size.height * 0.12f),
                                    radius = maxDim * 0.80f
                                )
                                val midBrush = Brush.radialGradient(
                                    0.00f to SettingsTokens.HazeTealBlob.copy(alpha = 0.12f),
                                    0.45f to SettingsTokens.HazeVioletBlob.copy(alpha = 0.06f),
                                    0.80f to Color.Transparent,
                                    center = Offset(size.width * 0.12f, size.height * 0.52f),
                                    radius = maxDim * 0.72f
                                )
                                onDrawBehind {
                                    drawRect(brush = topBrush)
                                    drawRect(brush = midBrush)
                                }
                            }
                        } else Modifier
                    )
            )
            // Main Scrolling Content
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing20, baseEnd = Dimens.spacing20, includeRailClearance = false)
                    .padding(
                        top = statusBarTopInset + Dimens.spacing8,
                        bottom = navBarBottomInset + Dimens.spacing32
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = Dimens.maxContentWidth)
                        .fillMaxWidth()
                ) {
                    // Expanded Header Area: Glass Back Button matching pinned Sticky Header action style
                    HeaderGlassActionButton(
                        onClickLabel = "Navigate back",
                        onClick = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                            onBack()
                        },
                        floatingOverArtwork = false,
                        hazeState = settingsAmbientHazeState,
                        isAmoled = isAmoled,
                        reduceMotion = reduceMotion
                    ) { pressProgress ->
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = SettingsTokens.TextWhite96,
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

                    Spacer(modifier = Modifier.height(Dimens.spacing16))

                    // Large 32sp Medium Headline
                    Text(
                        text = title,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 32.sp,
                            lineHeight = 36.sp,
                            letterSpacing = (-0.8).sp,
                            color = SettingsTokens.TextWhite96
                        ),
                        modifier = Modifier.semantics { heading() }
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing24))

                    // Screen Specific Body Content
                    content(settingsAmbientHazeState)
                }
            }
        }

        // Pinned Compact Top Bar matching Home Header Frosted/Liquid tokens & appear/disappear motion physics
        EuthopiarStickyHeaderBar(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .then(
                    if (isScrolledPastHeadline) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { /* Absorb header touches when visible */ }
                    } else {
                        Modifier
                    }
                ),
            visible = isScrolledPastHeadline,
            glassFraction = { 1f },
            hazeState = hazeState,
            liquidBackdropController = settingsBackdropController,
            horizontalBasePadding = Dimens.spacing20,
            includeRailClearance = false,
            maxContentWidth = Dimens.maxContentWidth
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeaderGlassActionButton(
                    onClickLabel = "Navigate back",
                    onClick = {
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                        onBack()
                    },
                    floatingOverArtwork = false,
                    hazeState = hazeState,
                    isAmoled = isAmoled,
                    reduceMotion = reduceMotion
                ) { pressProgress ->
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = SettingsTokens.TextWhite96,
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

                Spacer(modifier = Modifier.width(Dimens.spacing12))

                Text(
                    text = title,
                    style = AppTypography.titleSmall.copy(color = SettingsTokens.TextWhite96),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Overlay slot (in-window sheets and dialogs)
        overlay?.invoke(this, hazeState)
    }
}

/**
 * Clean sentence-case section header with a 0.5dp hairline divider below.
 */
@Composable
fun OpenSettingsSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dimens.spacing24)
    ) {
        Text(
            text = title,
            style = AppGlassTypography.sectionLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(bottom = Dimens.spacing8)
                .semantics { heading() }
        )

        HorizontalDivider(
            thickness = SettingsTokens.HairlineWidth,
            color = SettingsTokens.HairlineDivider
        )
    }
}

/**
 * Open Settings Row:
 * - Minimum height 56dp, vertical padding 16dp
 * - Bottom border 0.5dp hairline divider
 * - Left column (weight 1f, 16dp gap before right accessory)
 */
@Composable
fun OpenSettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleBadge: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val isClickable = onClick != null && enabled

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.spacing56)
                .then(
                    if (isClickable) {
                        Modifier
                            .tvFocusable(shape = ShapeM)
                            .settingsPressable(
                                enabled = enabled,
                                onClick = {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                    onClick?.invoke()
                                }
                            )
                    } else Modifier
                )
                .padding(vertical = Dimens.spacing16),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Content Column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = Dimens.spacing16)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Text(
                        text = title,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            color = if (enabled) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite40
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (titleBadge != null) {
                        titleBadge()
                    }
                }

                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    Text(
                        text = subtitle,
                        style = AppGlassTypography.caption.copy(
                            color = if (enabled) SettingsTokens.TextWhite54 else SettingsTokens.TextWhite30
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right Accessory Column
            if (trailingContent != null) {
                Box(
                    modifier = Modifier.wrapContentSize(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    trailingContent()
                }
            }
        }

        HorizontalDivider(
            thickness = SettingsTokens.HairlineWidth,
            color = SettingsTokens.HairlineDivider
        )
    }
}

/**
 * Open Settings Toggle Row:
 * - Minimum height 56dp, vertical padding 16dp
 * - Bottom border 0.5dp hairline divider
 * - Merged semantics with Role.Switch for screen readers
 */
@Composable
fun OpenSettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleBadge: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    hazeState: HazeState? = null
) {
    val haptic = LocalHapticFeedback.current
    val toggleAction = {
        if (enabled) {
            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
            onCheckedChange(!checked)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.spacing56)
                .semantics(mergeDescendants = true) {
                    this.role = Role.Switch
                }
                .tvFocusable(shape = ShapeM)
                .settingsPressable(
                    enabled = enabled,
                    role = Role.Switch,
                    onClick = toggleAction
                )
                .padding(vertical = Dimens.spacing16),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Content Column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = Dimens.spacing16)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Text(
                        text = title,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            color = if (enabled) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite40
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (titleBadge != null) {
                        titleBadge()
                    }
                }

                if (!subtitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    Text(
                        text = subtitle,
                        style = AppGlassTypography.caption.copy(
                            color = if (enabled) SettingsTokens.TextWhite54 else SettingsTokens.TextWhite30
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right Toggle Column
            CustomGlassToggle(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                hazeState = hazeState
            )
        }

        HorizontalDivider(
            thickness = SettingsTokens.HairlineWidth,
            color = SettingsTokens.HairlineDivider
        )
    }
}

/**
 * Custom Frosted Glass Toggle (Switch) driven purely by GPU `graphicsLayer { translationX }`.
 * - Dimensions: 48dp wide by 28dp tall, full pill radius, 4dp internal padding, 20dp knob
 * - Touch target: 54x48dp
 */
@Composable
fun CustomGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val thumbProgress by rememberGpuToggleProgress(checked)
    val thumbTravelPx = with(density) { Dimens.spacing20.toPx() }

    val colorSpec = if (reduceMotion) snap<Color>() else tween<Color>(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint)

    val trackBorderColor by animateColorAsState(
        targetValue = if (checked) Color.White.copy(alpha = 0.35f) else SettingsTokens.HairlineBorder,
        animationSpec = colorSpec,
        label = "trackBorder"
    )

    val trackBgColor by animateColorAsState(
        targetValue = when {
            checked -> Color.White.copy(alpha = 0.72f)
            isAmoled -> SettingsTokens.GlassFillAmoled
            else -> SettingsTokens.GlassFillLcd
        },
        animationSpec = colorSpec,
        label = "trackBg"
    )

    val thumbColor by animateColorAsState(
        targetValue = if (checked) SettingsTokens.TextDark else Color.White.copy(alpha = 0.48f),
        animationSpec = colorSpec,
        label = "thumbColor"
    )

    Box(
        modifier = modifier
            .size(width = 54.dp, height = Dimens.minTouchTarget)
            .settingsPressable(
                enabled = enabled,
                scaleDown = 1f,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = Dimens.spacing48, height = 28.dp)
                .clip(CircleShape)
                .background(trackBgColor, CircleShape)
                .border(SettingsTokens.HairlineWidth, trackBorderColor, CircleShape)
                .padding(Dimens.spacing4),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val sign = if (isRtl) -1f else 1f
                        translationX = sign * thumbProgress * thumbTravelPx
                    }
                    .size(Dimens.spacing20)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }
}

/**
 * Monochrome Segmented Pill Row (48dp touch target wrappers, 36dp visual pills, 12dp radius).
 */
@Composable
fun <T> MonochromeSegmentedPillRow(
    options: List<T>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    labelProvider: (T) -> String = { it.toString() },
    isAllowed: (T) -> Boolean = { true }
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val colorSpec = if (reduceMotion) snap<Color>() else tween<Color>(Motion.DurationPopoverExit, easing = Motion.EaseOutQuint)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dimens.spacing12),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
    ) {
        options.forEach { option ->
            val isCurrentSelected = option == selected
            val enabled = isAllowed(option)

            val bgColor by animateColorAsState(
                targetValue = when {
                    !enabled -> Color.White.copy(alpha = 0.03f)
                    isCurrentSelected -> Color.White
                    isAmoled -> SettingsTokens.GlassFillAmoled
                    else -> SettingsTokens.GlassFillLcd
                },
                animationSpec = colorSpec,
                label = "segBg"
            )

            val borderColor by animateColorAsState(
                targetValue = when {
                    !enabled -> Color.White.copy(alpha = 0.05f)
                    isCurrentSelected -> Color.White
                    else -> SettingsTokens.HairlineBorder
                },
                animationSpec = colorSpec,
                label = "segBorder"
            )

            val textColor by animateColorAsState(
                targetValue = when {
                    !enabled -> SettingsTokens.TextWhite30
                    isCurrentSelected -> SettingsTokens.TextDark
                    else -> SettingsTokens.TextWhite72
                },
                animationSpec = colorSpec,
                label = "segText"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .settingsPressable(
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = {
                            if (enabled && !isCurrentSelected) {
                                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                onSelected(option)
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Dimens.chipHeight)
                        .clip(ShapeM)
                        .background(bgColor, ShapeM)
                        .border(SettingsTokens.HairlineWidth, borderColor, ShapeM)
                        .padding(horizontal = Dimens.spacing8),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelProvider(option),
                        style = AppTypography.labelMedium.copy(color = textColor),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Option item model for the Frosted Glass Floating Popover Menu.
 */
data class PopoverOption<T>(
    val value: T,
    val title: String,
    val description: String? = null,
    val colorSwatch: Color? = null
)

/**
 * Frosted Glass Dropdown Trigger Pill with origin-aware Floating Popover Menu (`TransformOrigin(1f, 0f)`).
 */
@Composable
fun <T> FrostedGlassDropdown(
    options: List<PopoverOption<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    popoverWidth: Dp = 240.dp
) {
    var expanded by remember { mutableStateOf(false) }
    var dialogVisible by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val scope = rememberCoroutineScope()

    val currentOption = remember(options, selected) {
        options.firstOrNull { it.value == selected }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "chevronRot"
    )

    val triggerBorderColor by animateColorAsState(
        targetValue = if (expanded) SettingsTokens.HairlineBorderBright else SettingsTokens.HairlineBorder,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint),
        label = "triggerBorder"
    )

    val dismissPopover: () -> Unit = {
        if (reduceMotion) {
            dialogVisible = false
            expanded = false
        } else {
            scope.launch {
                dialogVisible = false
                delay(Motion.DurationPopoverExit.toLong())
                expanded = false
            }
        }
    }

    // Trigger Pill (48dp touch target around 36dp visual pill)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .adaptiveGlassPressable(
                liquidSwellScale = 1.04f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                onClickLabel = "Change selection",
                onClick = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                    if (expanded) {
                        dismissPopover()
                    } else {
                        dialogVisible = reduceMotion
                        expanded = true
                    }
                }
            ),
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.chipHeight)
                .clip(ShapeM)
                .background(if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd, ShapeM)
                .border(SettingsTokens.HairlineWidth, triggerBorderColor, ShapeM)
                .padding(start = Dimens.spacing12, end = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (currentOption?.colorSwatch != null) {
                    Box(
                        modifier = Modifier
                            .size(Dimens.spacing12 - Dimens.spacing2)
                            .clip(RoundedCornerShape(EuthopiarRadii.xs))
                            .background(currentOption.colorSwatch)
                            .border(SettingsTokens.HairlineWidth, Color.White.copy(alpha = 0.35f), RoundedCornerShape(EuthopiarRadii.xs))
                    )
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                }

                Text(
                    text = currentOption?.title ?: selected.toString(),
                    style = AppTypography.labelMedium.copy(color = SettingsTokens.TextWhite96),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Spacer(modifier = Modifier.width(Dimens.spacing8))

                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier
                        .size(Dimens.iconS)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
        }
    }

    // Origin-Aware Floating Popover Menu (renders in-window over real Haze when overlay host is present)
    val overlayHost = rememberWindowSafeGlassOverlayHost()
    val popoverKey = remember { Any() }

    LaunchedEffect(expanded) {
        if (expanded) {
            dialogVisible = true
        }
    }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (expanded && dialogVisible) 0.34f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(
            if (dialogVisible) Motion.DurationPopoverEnter else Motion.DurationPopoverExit,
            easing = Motion.EaseOutQuint
        ),
        label = "dropdownScrimAlpha"
    )

    val renderPopoverContent: @Composable (HazeState?) -> Unit = { hostHazeState ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = dismissPopover
                ),
            contentAlignment = Alignment.Center
        ) {
            val popoverWindowDims = rememberWindowDimensions()
            Box(
                modifier = Modifier
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing20, baseEnd = Dimens.spacing20, includeRailClearance = false)
                    .widthIn(min = 200.dp, max = popoverWidth.coerceAtLeast(240.dp))
                    .heightIn(max = popoverWindowDims.dialogMaxHeight(verticalMargin = Dimens.spacing32).coerceAtMost(390.dp))
                    .originPopoverReveal(
                        visible = dialogVisible,
                        pivotFractionX = 1f,
                        pivotFractionY = 0f
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .glassElevationShadow(
                        cornerRadius = EuthopiarRadii.l,
                        elevationAlpha = if (LocalGlassStyle.current == GlassStyle.LIQUID) 0.34f else 0.22f,
                        ambientBlur = 18.dp,
                        ambientDrop = 8.dp
                    )
                    .euthopiarGlassCard(
                        shape = ShapeL,
                        hazeState = hostHazeState ?: hazeState,
                        isAmoled = isAmoled,
                        blurRadius = EuthopiarGlassTokens.AppleFrostBlurRadius,
                        useSpecularBrush = true,
                        cornerRadius = EuthopiarRadii.l,
                        useLiveRefraction = hostHazeState != null,
                        surfaceRole = GlassSurfaceRole.COMPACT_PILL
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = Dimens.spacing8)
                ) {
                    options.forEachIndexed { index, option ->
                        FrostedGlassDropdownOptionRow(
                            option = option,
                            isSelected = option.value == selected,
                            onSelect = {
                                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                onSelected(option.value)
                                dismissPopover()
                            },
                        )

                        if (index < options.lastIndex) {
                            HorizontalDivider(
                                thickness = SettingsTokens.HairlineWidth,
                                color = SettingsTokens.HairlineDividerSubtle
                            )
                        }
                    }
                }
            }
        }
    }

    if (overlayHost != null) {
        if (expanded) {
            BackHandler { dismissPopover() }
        }
        RegisterInWindowGlassOverlay(
            host = overlayHost,
            key = popoverKey,
            visible = expanded
        ) { hostHaze ->
            renderPopoverContent(hostHaze)
        }
    } else if (expanded) {
        Dialog(
            onDismissRequest = dismissPopover,
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                usePlatformDefaultWidth = false
            )
        ) {
            IsolateSeparateWindowOverlayLocals {
                ApplyWindowBlurEffect(
                    enabled = uiBlurEnabled,
                    blurRadiusPx = 76,
                    dismissing = !dialogVisible
                )
                renderPopoverContent(null)
            }
        }
    }
}

@Composable
private fun <T> FrostedGlassDropdownOptionRow(
    option: PopoverOption<T>,
    isSelected: Boolean,
    onSelect: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .settingsPressable(onClick = onSelect)
            .padding(vertical = Dimens.spacing12, horizontal = Dimens.spacing16)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = Dimens.spacing12)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    if (option.colorSwatch != null) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.spacing12 - Dimens.spacing2)
                                .clip(RoundedCornerShape(EuthopiarRadii.xs))
                                .background(option.colorSwatch)
                                .border(SettingsTokens.HairlineWidth, Color.White.copy(alpha = 0.35f), RoundedCornerShape(EuthopiarRadii.xs))
                        )
                    }

                    Text(
                        text = option.title,
                        style = AppTypography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            color = SettingsTokens.TextWhite96
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                if (!option.description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    Text(
                        text = option.description,
                        style = AppGlassTypography.caption,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier.size(Dimens.spacing20),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(Dimens.spacing20)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Selected",
                            tint = SettingsTokens.TextDark,
                            modifier = Modifier.size(Dimens.iconXS)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Custom Frosted Glass Stepper (`− 10s +` and `− 18sp +`) with 48dp touch targets and tabular numerals.
 */
@Composable
fun CustomGlassStepper(
    value: Int,
    unit: String,
    onValueChange: (Int) -> Unit,
    min: Int,
    max: Int,
    step: Int = 1,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    enabled: Boolean = true
) {
    val isAmoled = LocalAmoledMode.current
    val canDecrease = enabled && value > min
    val canIncrease = enabled && value < max

    Box(
        modifier = modifier.defaultMinSize(minHeight = Dimens.minTouchTarget),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.chipHeight)
                .clip(ShapeM)
                .background(if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd, ShapeM)
                .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, ShapeM)
                .padding(horizontal = Dimens.spacing4),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = Dimens.spacing40, height = Dimens.minTouchTarget)
                        .clip(RoundedCornerShape(EuthopiarRadii.s))
                        .settingsPressable(
                            enabled = canDecrease,
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            onClickLabel = "Decrease",
                            onClick = {
                                if (canDecrease) {
                                    onValueChange(maxOf(min, value - step))
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Remove,
                        contentDescription = "Decrease",
                        tint = if (canDecrease) Color.White.copy(alpha = 0.85f) else SettingsTokens.TextWhite30,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }

                Box(
                    modifier = Modifier.widthIn(min = Dimens.spacing48),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$value$unit",
                        style = AppTypography.timeLabel.copy(
                            color = if (enabled) Color.White else SettingsTokens.TextWhite40
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }

                Box(
                    modifier = Modifier
                        .size(width = Dimens.spacing40, height = Dimens.minTouchTarget)
                        .clip(RoundedCornerShape(EuthopiarRadii.s))
                        .settingsPressable(
                            enabled = canIncrease,
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            onClickLabel = "Increase",
                            onClick = {
                                if (canIncrease) {
                                    onValueChange(minOf(max, value + step))
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Increase",
                        tint = if (canIncrease) Color.White.copy(alpha = 0.85f) else SettingsTokens.TextWhite30,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
            }
        }
    }
}

/**
 * Standard Settings Pill Button (36dp visual pill inside 48dp minimum touch target).
 */
@Composable
fun SettingsPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSolidWhite: Boolean = false,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    fillMaxWidth: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    val isAmoled = LocalAmoledMode.current

    Box(
        modifier = modifier
            .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .settingsPressable(
                enabled = enabled && !isLoading,
                onClick = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
                .height(Dimens.chipHeight)
                .clip(CircleShape)
                .then(
                    if (isSolidWhite) {
                        Modifier.background(if (enabled) Color.White else Color.White.copy(alpha = 0.5f), CircleShape)
                    } else {
                        Modifier
                            .background(if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd, CircleShape)
                            .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, CircleShape)
                    }
                )
                .padding(horizontal = Dimens.spacing16),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.iconS),
                    color = if (isSolidWhite) SettingsTokens.TextDark else Color.White,
                    strokeWidth = 1.7.dp
                )
            } else {
                Text(
                    text = text,
                    style = AppTypography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            !enabled -> SettingsTokens.TextWhite40
                            isSolidWhite -> SettingsTokens.TextDark
                            else -> SettingsTokens.TextWhite96
                        }
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Bottom "Reset Defaults" Glass Pill (40dp visual pill inside 48dp touch target).
 */
@Composable
fun SettingsResetPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null
) {
    val haptic = LocalHapticFeedback.current
    val isAmoled = LocalAmoledMode.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = Dimens.spacing24, bottom = Dimens.spacing24),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                .settingsPressable(
                    onClick = {
                        try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                        onClick()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .height(Dimens.spacing40)
                    .clip(CircleShape)
                    .background(if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd, CircleShape)
                    .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, CircleShape)
                    .padding(horizontal = Dimens.spacing20),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(Dimens.iconS)
                    )

                    Text(
                        text = text,
                        style = AppTypography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = SettingsTokens.TextWhite88
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Compact Glass Metadata Chip (e.g., "Media3", "Compose", "Multi-device", "2.0x").
 */
@Composable
fun SettingsMetadataChip(
    text: String,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null
) {
    val isAmoled = LocalAmoledMode.current
    val chipShape = RoundedCornerShape(SettingsTokens.RadiusChip)
    Box(
        modifier = modifier
            .clip(chipShape)
            .background(if (isAmoled) SettingsTokens.GlassFillAmoled else SettingsTokens.GlassFillLcd, chipShape)
            .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, chipShape)
            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing4),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = AppTypography.labelSmall.tabularNumbers().copy(color = SettingsTokens.TextWhite82),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

