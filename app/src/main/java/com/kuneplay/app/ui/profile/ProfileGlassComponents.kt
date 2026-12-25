package com.kuneplay.app.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalLiquidLightState
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberGpuToggleProgress
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * Shared design tokens for Profile & Settings delegating to canonical [EuthopiarColors],
 * [EuthopiarGlassTokens], and [Dimens]. Public property names preserved for cross-module callers.
 */
object ProfileGlassTokens {
    val BaseDarkBackground = EuthopiarColors.Background
    val AmoledBackground = EuthopiarColors.AmoledBackground

    val GlassFill = EuthopiarColors.SurfaceSubtle
    val GlassFillPressed = EuthopiarColors.SurfacePressed
    val GlassFallbackFill = EuthopiarColors.GlassFallbackDark
    val GlassFallbackFillOpaque = EuthopiarColors.SurfaceSelected

    val HairlineBorder = EuthopiarGlassTokens.HairlineBorder
    val HairlineBorderActive = EuthopiarColors.HairlineBorderActive
    val HairlineDivider = EuthopiarGlassTokens.HairlineDivider

    val SheetGlassFill = EuthopiarColors.GlassBaseDark.copy(alpha = 0.60f)
    val SheetGlassAmoledFill = EuthopiarColors.GlassAmoledBase.copy(alpha = 0.66f)
    val SheetGlassFallback = EuthopiarColors.GlassFallbackDark
    val SheetHairlineBorder = EuthopiarGlassTokens.HairlineBorder

    val TextPrimary = EuthopiarColors.TextWhite96
    val TextMuted50 = EuthopiarColors.TextWhite54
    val TextLabel45 = EuthopiarColors.TextWhite54
    val TextDarkButton = EuthopiarColors.TextDark

    val HazeIndigoBlob = EuthopiarColors.AmbientIndigo

    val HairlineWidthDp = EuthopiarGlassTokens.HairlineWidth
    val DragHandleWidth = Dimens.dragHandleWidth
    val DragHandleHeight = Dimens.dragHandleHeight
    val MinTouchTarget = Dimens.minTouchTarget

    val CachedDashedPathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
}

/**
 * Hairline divider 0.5dp white at 10% opacity.
 */
@Composable
fun HairlineDivider(
    modifier: Modifier = Modifier
) {
    HorizontalDivider(
        thickness = ProfileGlassTokens.HairlineWidthDp,
        color = ProfileGlassTokens.HairlineDivider,
        modifier = modifier
    )
}

/**
 * Neutral glass chip (e.g. "Master", "Standard", "Kids").
 */
@Composable
fun ProfileGlassChip(
    text: String,
    modifier: Modifier = Modifier,
    showLockIcon: Boolean = false
) {
    Box(
        modifier = modifier
            .height(Dimens.spacing24)
            .clip(ShapeS)
            .background(ProfileGlassTokens.GlassFill)
            .border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, ShapeS)
            .padding(horizontal = Dimens.spacing8),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
        ) {
            if (showLockIcon) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = "PIN Protected",
                    tint = Color.White,
                    modifier = Modifier.size(Dimens.iconXS)
                )
            }
            Text(
                text = text,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Glass pill button with >=48dp accessible touch wrapper and GPU spring press.
 */
@Composable
fun ProfileGlassPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    visualHeight: Dp = 36.dp,
    horizontalPadding: Dp = Dimens.spacing16,
    enabled: Boolean = true,
    fontSize: Int = 13
) {
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val lightState = LocalLiquidLightState.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(
        isPressed = pressState.isPressed,
        enabled = enabled && isLiquidGlass
    )
    val currentFill = if (isLiquidGlass) {
        Color.White.copy(alpha = 0.10f)
    } else if (isPressed) {
        ProfileGlassTokens.GlassFillPressed
    } else {
        ProfileGlassTokens.GlassFill
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .adaptiveGlassPressable(
                pressState = pressState,
                enabled = enabled,
                liquidSwellScale = 1.04f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                interactionSource = interactionSource,
                role = Role.Button,
                onClick = onClick
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .height(visualHeight)
                .clip(CircleShape)
                .background(currentFill)
                .then(
                    if (isLiquidGlass) {
                        Modifier.liquidGlassButtonEdgeOverlay(
                            shape = CircleShape,
                            isAmoled = isAmoled,
                            pressProgress = pressProgress,
                            touchNormalized = pressState.touchNormalized,
                            lightState = lightState
                        )
                    } else {
                        Modifier.border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, CircleShape)
                    }
                )
                .padding(horizontal = horizontalPadding),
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
                        tint = Color.White,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
                Text(
                    text = text,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize + 4).sp,
                        color = Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Full width solid white pill button for primary actions ("Save changes", "Create profile").
 */
@Composable
fun ProfileWhitePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true
) {
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.buttonHeight)
            .adaptiveGlassPressable(
                enabled = enabled && !isLoading,
                liquidSwellScale = 1.03f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(
                when {
                    !enabled -> Color.White.copy(alpha = 0.40f)
                    isLiquidGlass -> Color.White.copy(alpha = 0.95f)
                    else -> Color.White
                }
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(Dimens.iconM),
                color = ProfileGlassTokens.TextDarkButton,
                strokeWidth = 2.dp
            )
        } else {
            Text(
                text = text,
                style = AppGlassTypography.primaryButton.copy(fontSize = 15.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Glass toggle switch (46x28dp visual inside >=48dp touch box) driven strictly by GPU `translationX`.
 */
@Composable
fun ProfileGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val toggleProgress by rememberGpuToggleProgress(checked)
    val startPx = with(density) { 4.dp.toPx() }
    val endPx = with(density) { 20.dp.toPx() }

    val trackColor by animateColorAsState(
        targetValue = if (checked) Color.White else ProfileGlassTokens.GlassFill,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "trackColor"
    )

    val knobColor = if (checked) ProfileGlassTokens.TextDarkButton else EuthopiarColors.TextWhite45

    Box(
        modifier = modifier
            .size(width = 56.dp, height = Dimens.minTouchTarget)
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                enabled = enabled,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 28.dp)
                .clip(CircleShape)
                .background(trackColor)
                .then(
                    if (!checked) {
                        Modifier.border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, CircleShape)
                    } else Modifier
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = startPx + (endPx - startPx) * toggleProgress
                    }
                    .size(Dimens.spacing20)
                    .clip(CircleShape)
                    .background(knobColor)
            )
        }
    }
}

/**
 * Hairline-divided settings row with clean icon on the left (no redundant glass tile box around icon).
 */
@Composable
fun SettingsHairlineRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val rowBgColor = if (isPressed && enabled) EuthopiarColors.SurfaceSubtle else Color.Transparent

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Dimens.spacing64)
            .pressable(
                enabled = enabled,
                scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                interactionSource = interactionSource,
                role = Role.Button,
                onClick = onClick
            )
            .background(rowBgColor)
            .padding(contentPadding)
            .tvFocusable(shape = ShapeM),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(Dimens.spacing40)
                .clip(ShapeM)
                .background(ProfileGlassTokens.GlassFill)
                .border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, ShapeM),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(Dimens.iconM)
            )
        }

        Spacer(modifier = Modifier.width(Dimens.spacing12))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(Dimens.spacing2))

            Text(
                text = subtitle,
                style = AppGlassTypography.caption,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(Dimens.spacing12))

        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = EuthopiarColors.TextWhite42,
            modifier = Modifier.size(Dimens.iconM)
        )
    }
}

/**
 * Circular add / upload button with dashed hairline border and GPU spring press.
 */
@Composable
fun DashedCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = Dimens.spacing56,
    iconSize: Dp = Dimens.iconM,
    contentDescription: String = "Add",
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .pressable(
                enabled = enabled,
                scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(ProfileGlassTokens.GlassFill)
                .drawBehind {
                    val strokeWidth = ProfileGlassTokens.HairlineWidthDp.toPx()
                    drawCircle(
                        color = Color.White.copy(alpha = 0.30f),
                        style = Stroke(
                            width = strokeWidth,
                            pathEffect = ProfileGlassTokens.CachedDashedPathEffect
                        )
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = contentDescription,
                tint = EuthopiarColors.TextWhite72,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/**
 * Avatar with thin outer ring and optional check indicator (GPU-only transitions).
 */
@Composable
fun AvatarWithThinRing(
    avatarId: String,
    modifier: Modifier = Modifier,
    avatarSize: Dp = Dimens.spacing48,
    ringGap: Dp = Dimens.spacing4,
    ringBorderWidth: Dp = EuthopiarGlassTokens.HairlineWidth,
    ringColor: Color = Color.White.copy(alpha = 0.30f),
    isSelected: Boolean = false,
    showSelectedCheck: Boolean = false,
    isAvatarOption: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val outerSize = avatarSize + (ringGap * 2)

    val targetRingColor = if (isSelected) Color.White else ringColor
    val animatedRingColor by animateColorAsState(
        targetValue = targetRingColor,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "ringColor"
    )
    val activeRingWidth = if (isSelected) Dimens.spacing2 else ringBorderWidth

    val baseMod = modifier
        .size(outerSize)
        .aspectRatio(1f)
        .then(
            if (isAvatarOption) {
                Modifier.semantics {
                    this.role = Role.RadioButton
                    this.selected = isSelected
                    this.contentDescription = if (isSelected) "Avatar option, selected" else "Avatar option, not selected"
                }
            } else Modifier
        )
        .then(
            if (onClick != null) {
                Modifier.pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                    role = if (isAvatarOption) Role.RadioButton else Role.Button,
                    onClick = onClick
                )
            } else Modifier
        )

    Box(
        modifier = baseMod,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(outerSize)
                .aspectRatio(1f)
                .clip(CircleShape)
                .border(
                    width = activeRingWidth,
                    color = animatedRingColor,
                    shape = CircleShape
                )
        )

        ProfileAvatarImage(
            avatarId = avatarId,
            size = avatarSize,
            modifier = Modifier
                .size(avatarSize)
                .aspectRatio(1f),
            borderColor = Color.Transparent,
            borderWidth = 0.dp
        )

        AnimatedVisibility(
            visible = showSelectedCheck && isSelected,
            modifier = Modifier.align(Alignment.BottomEnd),
            enter = if (reduceMotion) fadeIn(snap()) else (scaleIn(tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint), initialScale = 0.85f) + fadeIn(tween(Motion.DurationPopoverEnter))),
            exit = if (reduceMotion) fadeOut(snap()) else (scaleOut(tween(Motion.DurationPopoverExit, easing = Motion.EaseOutQuint), targetScale = 0.85f) + fadeOut(tween(Motion.DurationPopoverExit)))
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .aspectRatio(1f)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(Dimens.StrokeWidth, ProfileGlassTokens.TextDarkButton, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = ProfileGlassTokens.TextDarkButton,
                    modifier = Modifier.size(Dimens.iconXS)
                )
            }
        }
    }
}

/**
 * Reusable frosted glass confirmation dialog adhering to [EuthopiarGlassTokens] and GPU dialog physics.
 * Honors [isDestructive], [LocalUiBlurEnabled], [LocalAmoledMode], low-end RAM fallback, and [LocalReduceMotion].
 */
@Composable
fun GlassConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancelText: String = "Cancel",
    isDestructive: Boolean = false,
    onCancelAction: (() -> Unit)? = null,
    hazeState: HazeState? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val dialogAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            dialogAnim.animateTo(
                targetValue = 1f,
                animationSpec = EuthopiarMotionTokens.SpringDialogScale
            )
        } else {
            dialogAnim.snapTo(1f)
        }
    }

    fun animateDismiss(action: () -> Unit) {
        if (isClosing) return
        isClosing = true
        coroutineScope.launch {
            if (!reduceMotion) {
                dialogAnim.animateTo(0f, tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
            }
            action()
        }
    }

    val animVal = dialogAnim.value
    val scrimAlpha = if (reduceMotion) EuthopiarGlassTokens.ScrimAlpha else (EuthopiarGlassTokens.ScrimAlpha * animVal).coerceIn(0f, EuthopiarGlassTokens.ScrimAlpha)
    val cardScale = if (reduceMotion) 1f else EuthopiarMotionTokens.DialogInitialScale + (1f - EuthopiarMotionTokens.DialogInitialScale) * animVal
    val cardTranslationY = if (reduceMotion) 0f else (1f - animVal) * 24f

    Dialog(
        onDismissRequest = { animateDismiss(onDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.kuneplay.app.ui.components.IsolateSeparateWindowOverlayLocals {
            ApplyWindowBlurEffect(dismissing = isClosing)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { animateDismiss(onDismiss) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16, includeRailClearance = false)
                        .widthIn(max = Dimens.maxDialogWidth)
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = animVal.coerceIn(0f, 1f)
                            scaleX = cardScale
                            scaleY = cardScale
                            translationY = cardTranslationY
                        }
                        .euthopiarGlassCard(
                            shape = ShapeDialog,
                            hazeState = null
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(Dimens.spacing24)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = title,
                            style = AppGlassTypography.sheetTitle,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing8))

                        Text(
                            text = message,
                            style = AppGlassTypography.body,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing24))

                        if (isDestructive) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.buttonHeight)
                                    .pressable(
                                        scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                                        role = Role.Button,
                                        onClick = { animateDismiss(onConfirm) }
                                    )
                                    .clip(CircleShape)
                                    .background(EuthopiarColors.DestructiveSurface)
                                    .border(
                                        EuthopiarGlassTokens.HairlineWidth,
                                        EuthopiarColors.Error.copy(alpha = 0.40f),
                                        CircleShape
                                    )
                                    .tvFocusable(shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = confirmText,
                                    style = AppGlassTypography.primaryButton.copy(
                                        fontSize = 15.sp,
                                        color = EuthopiarColors.DestructiveText
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            ProfileWhitePillButton(
                                text = confirmText,
                                onClick = { animateDismiss(onConfirm) }
                            )
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing8))

                        ProfileGlassPill(
                            text = cancelText,
                            onClick = { animateDismiss(onCancelAction ?: onDismiss) },
                            visualHeight = Dimens.spacing40,
                            fontSize = 14
                        )
                    }
                }
            }
        }
    }
}
