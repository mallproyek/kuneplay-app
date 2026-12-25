package com.kuneplay.app.ui.settings.plugins

import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberGpuToggleProgress
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch

/**
 * Standard Design Tokens for the Plugins & Addons subsystem.
 * Delegates internally to canonical `ui/theme/` tokens while preserving public tested API fields.
 */
object PluginsGlassTokens {
    val BaseDarkBackground = EuthopiarColors.Background
    val AmoledBackground = EuthopiarColors.AmoledBackground

    val GlassFill = Color.White.copy(alpha = 0.07f)
    val GlassFillPressed = EuthopiarColors.SurfaceElevated
    val GlassFillDisabled = EuthopiarColors.SurfaceDisabled

    val HairlineBorder = EuthopiarColors.HairlineBorder
    val HairlineDivider = EuthopiarColors.HairlineDivider

    val SheetGlassFill = EuthopiarColors.GlassBaseDark.copy(alpha = 0.60f)
    val SheetGlassFallback = EuthopiarColors.GlassFallbackDark
    val SheetGlassAmoledFill = EuthopiarColors.GlassAmoledBase.copy(alpha = 0.66f)

    val DialogGlassFill = EuthopiarColors.GlassBaseDark.copy(alpha = 0.60f)
    val DialogGlassFallback = EuthopiarColors.GlassFallbackDark
    val DialogGlassAmoledFill = EuthopiarColors.GlassAmoledBase.copy(alpha = 0.66f)

    val TextPrimary = Color.White
    val TextSecondary = Color.White.copy(alpha = 0.55f)
    val TextTertiary = EuthopiarColors.TextWhite45
    val TextSheetBody = Color.White.copy(alpha = 0.62f)
    val TextDark = EuthopiarColors.TextDark

    val HairlineWidth = Dimens.HairlineWidth

    val RadiusTiny = EuthopiarRadii.s
    val RadiusInput = EuthopiarRadii.m
    val RadiusIcon = 13.dp
    val RadiusProviderIcon = EuthopiarRadii.card
    val RadiusSheet = EuthopiarRadii.sheet
    val RadiusDialog = EuthopiarRadii.dialog
    val RadiusPill = 999.dp
}

/**
 * Checks if the device has low RAM to eliminate background blurs cleanly.
 */
fun Context.isLowEndDevice(): Boolean = isLowEndHardware()

/**
 * Large-surface glass modifier (compact top bar, bottom sheets, dialogs).
 * Supports Haze background blur where supported, with AMOLED and low-end fallbacks.
 * Never double-paints an opaque fill on top of [hazeEffect].
 */
fun Modifier.pluginsGlassSurface(
    shape: Shape = RoundedCornerShape(PluginsGlassTokens.RadiusSheet),
    border: Boolean = true,
    hazeState: HazeState? = null,
    isSheetOrDialog: Boolean = false
): Modifier = composed {
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isLowEnd = LocalContext.current.isLowEndHardware()
    val canBlur = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null

    val tintColor = when {
        isSheetOrDialog && !isLowEnd && uiBlurEnabled && isLiquidGlass && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isAmoled) EuthopiarLiquidGlassTokens.GlazeAmoled.copy(alpha = 0.56f)
            else EuthopiarLiquidGlassTokens.GlazeDark.copy(alpha = 0.48f)
        }
        isSheetOrDialog -> EuthopiarGlassTokens.sheetWindowFill(
            isAmoled = isAmoled,
            blurEnabled = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        )
        isAmoled -> EuthopiarColors.SurfaceSubtle
        else -> PluginsGlassTokens.GlassFill
    }
    val fallback = if (isSheetOrDialog) {
        EuthopiarGlassTokens.sheetWindowFill(
            isAmoled = isAmoled,
            blurEnabled = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        )
    } else if (isAmoled) {
        EuthopiarColors.GlassFallbackAmoled
    } else {
        EuthopiarColors.GlassFallbackDark
    }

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
                            material = if (isSheetOrDialog) {
                                EuthopiarGlassTokens.AppleHazeMaterial.REGULAR
                            } else {
                                EuthopiarGlassTokens.AppleHazeMaterial.THIN
                            },
                            isAmoled = isAmoled
                        )
                    }
                    noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                    fallbackTint = HazeTint(fallback)
                }
            } else {
                Modifier.background(if (!uiBlurEnabled || isLowEnd || isSheetOrDialog) fallback else tintColor, shape)
            }
        )
        .then(
            when {
                isLiquidGlass && border -> Modifier.liquidGlassButtonEdgeOverlay(shape = shape, isAmoled = isAmoled)
                border -> Modifier.border(PluginsGlassTokens.HairlineWidth, PluginsGlassTokens.HairlineBorder, shape)
                else -> Modifier
            }
        )
}

/**
 * Standard glass row modifier without blur (for list rows, chips, toggles).
 */
fun Modifier.pluginsRowGlass(
    shape: Shape = RoundedCornerShape(PluginsGlassTokens.RadiusIcon),
    border: Boolean = true
): Modifier = this
    .clip(shape)
    .background(PluginsGlassTokens.GlassFill, shape)
    .then(
        if (border) Modifier.border(PluginsGlassTokens.HairlineWidth, PluginsGlassTokens.HairlineBorder, shape)
        else Modifier
    )

/**
 * Tactile spring press feedback delegating to canonical [Modifier.pressable] in `ui/theme/Motion.kt`.
 */
fun Modifier.pluginsPressable(
    enabled: Boolean = true,
    scaleDown: Float = EuthopiarMotionTokens.PressScaleLarge,
    pressedAlpha: Float = 0.90f,
    role: Role? = Role.Button,
    onClick: () -> Unit
): Modifier = pressable(
    enabled = enabled,
    scaleDown = scaleDown,
    pressedAlpha = pressedAlpha,
    role = role,
    onClick = onClick
)

/**
 * 0.5dp Hairline Divider.
 */
@Composable
fun PluginsHairlineDivider(
    modifier: Modifier = Modifier,
    color: Color = PluginsGlassTokens.HairlineDivider
) {
    HorizontalDivider(
        modifier = modifier,
        thickness = PluginsGlassTokens.HairlineWidth,
        color = color
    )
}

/**
 * 48x28dp Custom Glass Toggle Switch driven purely by GPU `graphicsLayer { translationX }`.
 */
@Composable
fun PluginsGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colorSpec = if (reduceMotion) snap<Color>() else tween<Color>(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint)

    val trackBg by animateColorAsState(
        targetValue = if (checked) Color.White else PluginsGlassTokens.GlassFill,
        animationSpec = colorSpec,
        label = "pluginsToggleTrackBg"
    )
    val knobColor by animateColorAsState(
        targetValue = if (checked) PluginsGlassTokens.TextDark else Color.White.copy(alpha = 0.60f),
        animationSpec = colorSpec,
        label = "pluginsToggleKnobColor"
    )

    val knobProgress by rememberGpuToggleProgress(checked)
    val knobTravelPx = with(density) { Dimens.spacing20.toPx() }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .pluginsPressable(enabled = enabled, scaleDown = 1f, role = Role.Switch) {
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = Dimens.spacing48, height = 28.dp)
                .clip(CircleShape)
                .background(trackBg)
                .then(
                    if (!checked) Modifier.border(
                        PluginsGlassTokens.HairlineWidth,
                        PluginsGlassTokens.HairlineBorder,
                        CircleShape
                    ) else Modifier
                )
                .padding(horizontal = Dimens.spacing4),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        val sign = if (isRtl) -1f else 1f
                        translationX = sign * knobProgress * knobTravelPx
                    }
                    .size(Dimens.spacing20)
                    .clip(CircleShape)
                    .background(knobColor)
            )
        }
    }
}

/**
 * Primary Solid White Pill Button inside a 48dp minimum touch target.
 */
@Composable
fun PluginsWhitePillButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .pluginsPressable(enabled = enabled && !isLoading, scaleDown = EuthopiarMotionTokens.PressScaleCard, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.spacing40)
                .clip(CircleShape)
                .background(if (enabled) Color.White else Color.White.copy(alpha = 0.40f))
                .padding(horizontal = Dimens.spacing20),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Dimens.iconS),
                        strokeWidth = 2.dp,
                        color = PluginsGlassTokens.TextDark
                    )
                } else if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = PluginsGlassTokens.TextDark,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
                Text(
                    text = text,
                    style = AppGlassTypography.primaryButton,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Secondary Glass Pill Button inside a 48dp minimum touch target.
 */
@Composable
fun PluginsGlassPillButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = Dimens.minTouchTarget)
            .pluginsPressable(enabled = enabled && !isLoading, scaleDown = EuthopiarMotionTokens.PressScaleCard, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.spacing40)
                .clip(CircleShape)
                .background(PluginsGlassTokens.GlassFill)
                .border(
                    PluginsGlassTokens.HairlineWidth,
                    PluginsGlassTokens.HairlineBorder,
                    CircleShape
                )
                .padding(horizontal = Dimens.spacing20),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Dimens.iconS),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
                Text(
                    text = text,
                    style = AppGlassTypography.secondaryButton.copy(color = Color.White),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 40dp Circle Button inside a 48dp touch target.
 */
@Composable
fun PluginsGlassCircleButton(
    icon: ImageVector,
    onClick: () -> Unit,
    contentDescription: String?,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    isWhite: Boolean = false,
    size: Dp = Dimens.spacing40,
    modifier: Modifier = Modifier
) {
    val bg = if (isWhite) Color.White else PluginsGlassTokens.GlassFill
    val iconTint = if (isWhite) PluginsGlassTokens.TextDark else Color.White

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .pluginsPressable(
                enabled = enabled && !isLoading,
                scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(bg)
                .then(
                    if (!isWhite) Modifier.border(
                        PluginsGlassTokens.HairlineWidth,
                        PluginsGlassTokens.HairlineBorder,
                        CircleShape
                    ) else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.iconM),
                    strokeWidth = 2.dp,
                    color = iconTint
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(Dimens.iconM)
                )
            }
        }
    }
}

/**
 * 48dp Glass Input Field with 12dp radius, Paste glass pill, and Clear button (48dp touch targets).
 */
@Composable
fun PluginsGlassInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onPaste: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(Dimens.spacing48)
            .clip(ShapeM)
            .background(PluginsGlassTokens.GlassFill)
            .border(
                PluginsGlassTokens.HairlineWidth,
                PluginsGlassTokens.HairlineBorder,
                ShapeM
            )
            .padding(start = Dimens.spacing16, end = Dimens.spacing4),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = AppTypography.bodyMedium.copy(color = PluginsGlassTokens.TextTertiary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = AppTypography.bodyMedium.copy(color = Color.White),
                    cursorBrush = SolidColor(Color.White),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (value.isNotEmpty() && onClear != null) {
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .pluginsPressable(scaleDown = EuthopiarMotionTokens.PressScaleCompact, onClick = onClear),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear",
                        tint = PluginsGlassTokens.TextSecondary,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
            } else if (value.isEmpty() && onPaste != null) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
                        .pluginsPressable(scaleDown = EuthopiarMotionTokens.PressScaleCard, onClick = onPaste)
                        .padding(horizontal = Dimens.spacing4),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(PluginsGlassTokens.GlassFill)
                            .border(
                                PluginsGlassTokens.HairlineWidth,
                                PluginsGlassTokens.HairlineBorder,
                                CircleShape
                            )
                            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing4)
                    ) {
                        Text(
                            text = "Paste",
                            style = AppTypography.labelSmall.copy(color = Color.White),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

enum class InstallButtonState {
    EMPTY,
    READY,
    BUSY
}

/**
 * "Install repository" or "Install addon" button with GPU `graphicsLayer { translationX }` nudge
 * and `LocalReduceMotion` support.
 */
@Composable
fun PluginsInstallButton(
    state: InstallButtonState,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val nudgeOffset = remember { Animatable(0f) }
    val nudgeDistancePx = with(density) { Dimens.spacing4.toPx() }

    val isReady = state == InstallButtonState.READY
    val isBusy = state == InstallButtonState.BUSY

    val bg = when (state) {
        InstallButtonState.READY -> Color.White
        InstallButtonState.BUSY -> Color.White
        InstallButtonState.EMPTY -> PluginsGlassTokens.GlassFillDisabled
    }

    val textColor = when (state) {
        InstallButtonState.READY, InstallButtonState.BUSY -> PluginsGlassTokens.TextDark
        InstallButtonState.EMPTY -> PluginsGlassTokens.TextTertiary
    }

    Box(
        modifier = modifier
            .graphicsLayer { translationX = nudgeOffset.value }
            .fillMaxWidth()
            .height(Dimens.buttonHeight)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (!isReady && !isBusy) Modifier.border(
                    PluginsGlassTokens.HairlineWidth,
                    EuthopiarColors.HairlineDividerSubtle,
                    CircleShape
                ) else Modifier
            )
            .pluginsPressable(
                enabled = true,
                scaleDown = EuthopiarMotionTokens.PressScaleCard,
                onClick = {
                    if (state == InstallButtonState.EMPTY) {
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                        if (!reduceMotion) {
                            scope.launch {
                                nudgeOffset.animateTo(nudgeDistancePx, tween(50, easing = Motion.EaseOutQuint))
                                nudgeOffset.animateTo(-nudgeDistancePx, tween(65, easing = Motion.EaseOutQuint))
                                nudgeOffset.animateTo(nudgeDistancePx * 0.5f, tween(50, easing = Motion.EaseOutQuint))
                                nudgeOffset.animateTo(0f, EuthopiarMotionTokens.SpringMicro)
                            }
                        }
                    } else if (isReady) {
                        onClick()
                    }
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Dimens.iconS),
                    strokeWidth = 2.dp,
                    color = PluginsGlassTokens.TextDark
                )
                Text(
                    text = "Installing...",
                    style = AppGlassTypography.primaryButton,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    text = label,
                    style = AppGlassTypography.primaryButton.copy(color = textColor),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Unified Glass Confirmation Dialog (centered at max 360dp, 28dp corners, 65% scrim).
 */
@Composable
fun PluginsSharedGlassDialog(
    title: String,
    message: String,
    confirmText: String,
    dismissText: String = "Cancel",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    itemPreview: (@Composable () -> Unit)? = null
) {
    com.kuneplay.app.ui.components.EuthopiarGlassDialog(
        title = title,
        message = message,
        confirmText = confirmText,
        dismissText = dismissText,
        itemPreview = itemPreview,
        onConfirm = onConfirm,
        onDismiss = onDismiss
    )
}

sealed class StatusDialogState {
    object Installing : StatusDialogState()
    data class Success(val message: String) : StatusDialogState()
    data class Error(val message: String, val onRetry: (() -> Unit)? = null) : StatusDialogState()
}

/**
 * In-place Installation Status Dialog honoring `LocalReduceMotion`, `LocalUiBlurEnabled`,
 * `LocalAmoledMode`, and 48dp touch targets.
 */
@Composable
fun PluginsInstallStatusDialog(
    state: StatusDialogState,
    onDismiss: () -> Unit
) {
    val isBusy = state is StatusDialogState.Installing
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    var dialogVisible by remember { mutableStateOf(reduceMotion) }
    LaunchedEffect(Unit) { dialogVisible = true }

    val scrimAlpha by animateFloatAsState(
        targetValue = if (dialogVisible) EuthopiarGlassTokens.ScrimAlpha else 0f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint),
        label = "statusScrim"
    )
    val cardScale by animateFloatAsState(
        targetValue = if (dialogVisible) 1f else EuthopiarMotionTokens.DialogInitialScale,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringDialogScale,
        label = "statusCardScale"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (dialogVisible) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint),
        label = "statusCardAlpha"
    )

    Dialog(
        onDismissRequest = { onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = !isBusy,
            usePlatformDefaultWidth = false
        )
    ) {
        ApplyWindowBlurEffect(enabled = uiBlurEnabled, blurRadiusPx = 48, dismissing = !dialogVisible)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!isBusy) onDismiss() }
                ),
            contentAlignment = Alignment.Center
        ) {
            val windowDims = rememberWindowDimensions()
            Box(
                modifier = Modifier
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing24, baseEnd = Dimens.spacing24, includeRailClearance = false)
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .heightIn(max = windowDims.dialogMaxHeight())
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = cardAlpha
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .euthopiarGlassCard(
                        shape = RoundedCornerShape(PluginsGlassTokens.RadiusDialog),
                        hazeState = null,
                        isAmoled = isAmoled
                    )
                    .padding(Dimens.spacing24)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing16)
                ) {
                    when (state) {
                        StatusDialogState.Installing -> {
                            CircularProgressIndicator(
                                modifier = Modifier.size(Dimens.iconXL),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )

                            Text(
                                text = "Installing...",
                                style = AppTypography.titleMedium.copy(color = Color.White),
                                textAlign = TextAlign.Center
                            )

                            Text(
                                text = "Fetching manifest and resolving sources.",
                                style = AppGlassTypography.body.copy(color = PluginsGlassTokens.TextSecondary),
                                textAlign = TextAlign.Center
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.buttonHeight)
                                    .clip(CircleShape)
                                    .background(PluginsGlassTokens.GlassFill)
                                    .border(
                                        PluginsGlassTokens.HairlineWidth,
                                        PluginsGlassTokens.HairlineBorder,
                                        CircleShape
                                    )
                                    .pluginsPressable(scaleDown = EuthopiarMotionTokens.PressScaleCard, onClick = onDismiss),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Cancel",
                                    style = AppGlassTypography.secondaryButton.copy(color = Color.White),
                                    maxLines = 1
                                )
                            }
                        }

                        is StatusDialogState.Success -> {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(Dimens.iconXL)
                            )

                            Text(
                                text = "Installation complete",
                                style = AppTypography.titleMedium.copy(color = Color.White),
                                textAlign = TextAlign.Center
                            )

                            Text(
                                text = state.message,
                                style = AppGlassTypography.body.copy(color = PluginsGlassTokens.TextSecondary),
                                textAlign = TextAlign.Center
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.buttonHeight)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .pluginsPressable(scaleDown = EuthopiarMotionTokens.PressScaleCard, onClick = onDismiss),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Done",
                                    style = AppGlassTypography.primaryButton,
                                    maxLines = 1
                                )
                            }
                        }

                        is StatusDialogState.Error -> {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(Dimens.iconXL)
                            )

                            Text(
                                text = "Installation failed",
                                style = AppTypography.titleMedium.copy(color = Color.White),
                                textAlign = TextAlign.Center
                            )

                            Text(
                                text = state.message,
                                style = AppGlassTypography.body.copy(color = PluginsGlassTokens.TextSecondary),
                                textAlign = TextAlign.Center
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                            ) {
                                if (state.onRetry != null) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(Dimens.buttonHeight)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                            .pluginsPressable(scaleDown = EuthopiarMotionTokens.PressScaleCard, onClick = state.onRetry),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Retry",
                                            style = AppGlassTypography.primaryButton,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(Dimens.buttonHeight)
                                        .clip(CircleShape)
                                        .background(PluginsGlassTokens.GlassFill)
                                        .border(
                                            PluginsGlassTokens.HairlineWidth,
                                            PluginsGlassTokens.HairlineBorder,
                                            CircleShape
                                        )
                                        .pluginsPressable(scaleDown = EuthopiarMotionTokens.PressScaleCard, onClick = onDismiss),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Close",
                                        style = AppGlassTypography.secondaryButton.copy(color = Color.White),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 1.6s Shimmer skeleton animation modifier using `drawWithCache` and `LocalReduceMotion`.
 */
fun Modifier.pluginsShimmer(): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion) {
        return@composed this.background(Color.White.copy(alpha = 0.06f))
    }

    val transition = rememberInfiniteTransition(label = "pluginsShimmerTransition")
    val translateAnim by transition.animateFloat(
        initialValue = -300f,
        targetValue = 600f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pluginsShimmerAnim"
    )

    this.drawWithCache {
        val brush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.04f),
                Color.White.copy(alpha = 0.12f),
                Color.White.copy(alpha = 0.04f)
            ),
            start = Offset(translateAnim, 0f),
            end = Offset(translateAnim + 300f, 300f)
        )
        onDrawBehind {
            drawRect(brush)
        }
    }
}

/**
 * Glass Toast Notification Pill honoring `LocalAmoledMode` and `LocalReduceMotion`.
 */
@Composable
fun PluginsGlassToast(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.CheckCircle
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    LaunchedEffect(message) {
        if (!message.isNullOrBlank()) {
            kotlinx.coroutines.delay(2500)
            onDismiss()
        }
    }

    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = if (reduceMotion) fadeIn(snap()) else slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)
        ) + fadeIn(tween(Motion.DurationPopoverEnter)),
        exit = if (reduceMotion) fadeOut(snap()) else slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(Motion.DurationExit, easing = Motion.EaseOutQuint)
        ) + fadeOut(tween(Motion.DurationExit)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = Dimens.spacing24, vertical = Dimens.spacing20)
                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                .clip(CircleShape)
                .background(EuthopiarGlassTokens.fallbackFill(isAmoled))
                .border(
                    PluginsGlassTokens.HairlineWidth,
                    PluginsGlassTokens.HairlineBorder,
                    CircleShape
                )
                .pluginsPressable(scaleDown = EuthopiarMotionTokens.PressScaleCard, onClick = onDismiss)
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(Dimens.iconS)
                )
                Text(
                    text = message ?: "",
                    style = AppTypography.labelMedium.copy(color = Color.White),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}


