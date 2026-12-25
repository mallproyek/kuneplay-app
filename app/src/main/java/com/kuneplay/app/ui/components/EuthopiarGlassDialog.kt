package com.kuneplay.app.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.HudExitEasing
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalLiquidLightState
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.glassElevationShadow
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.liquidGlassPressable
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.launch

/**
 * Universal Frosted-Glass Alert & Confirmation Dialog for Euthopiar.
 *
 * Strictly adheres to the UpdateInfoDialog gold-standard formula:
 * - Scrim: Full-screen black at 65% opacity.
 * - Card: Max width 380dp, 16dp horizontal margin, 28dp corner radius.
 * - Surface: Dark frosted obsidian glass (blur 24dp Haze, 0.5dp hairline border @ 16% white).
 * - Inner padding: 24dp all around.
 * - Icon tile (optional): 44x44dp rounded square, 13dp radius, glass fill (white 7%) with 0.5dp hairline (white 16%).
 * - Headline: 20sp Bold, 96% white, line height 24sp.
 * - Body: 13.5sp Normal, 72% white, line height 19sp.
 * - Item row (optional): Bounded between two 0.5dp hairlines (white 10%) with 12dp vertical padding.
 * - Buttons: 48dp height pills (CircleShape), 12dp gap.
 *   - Cancel on the LEFT: Solid white pill, dark text (#0B0B0F), initial D-pad focus.
 *   - Confirm on the RIGHT: Frosted glass pill, 0.5dp hairline, white text. NEVER RED.
 *   - Single-button info mode: Full-width solid white pill when dismissText is null or blank.
 */
@Composable
fun EuthopiarGlassDialog(
    title: String,
    message: String = "",
    confirmText: String = "Confirm",
    dismissText: String? = "Cancel",
    icon: ImageVector? = null,
    isDestructive: Boolean = false,
    itemPreview: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    useInWindowHost: Boolean = true,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit = {},
    onDismissRequest: () -> Unit = onDismiss,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val cancelFocusRequester = remember { FocusRequester() }
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val density = LocalDensity.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }

    val dialogProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isDismissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            dialogProgress.snapTo(1f)
        } else {
            dialogProgress.animateTo(
                targetValue = 1f,
                animationSpec = if (isLiquidGlass) {
                    EuthopiarMotionTokens.SpringLiquidDialogEnter
                } else {
                    EuthopiarMotionTokens.SpringDialogScale
                }
            )
        }
        try {
            cancelFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    val dismissWithAnim: (() -> Unit) -> Unit = { action ->
        if (!isDismissing) {
            isDismissing = true
            if (reduceMotion) {
                action()
            } else {
                coroutineScope.launch {
                    dialogProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = Motion.DurationExit, easing = HudExitEasing)
                    )
                    action()
                }
            }
        }
    }

    val animValue = dialogProgress.value.coerceIn(0f, 1.05f)
    val initialScale = if (isLiquidGlass) {
        EuthopiarMotionTokens.LiquidDialogInitialScale
    } else {
        EuthopiarMotionTokens.DialogInitialScale
    }
    val cardScale = if (reduceMotion) 1f else initialScale + (1f - initialScale) * animValue
    val cardTranslationY = if (reduceMotion || !isLiquidGlass) 0f else {
        (1f - animValue).coerceIn(0f, 1f) * with(density) { 12.dp.toPx() }
    }
    val cardAlpha = if (reduceMotion) 1f else animValue.coerceIn(0f, 1f)
    val targetScrimAlpha = if (isLiquidGlass) {
        EuthopiarLiquidGlassTokens.DialogScrimAlpha
    } else {
        EuthopiarGlassTokens.ScrimAlpha
    }
    val scrimColor = if (isLiquidGlass) EuthopiarLiquidGlassTokens.DialogScrimTint else Color.Black
    val scrimAlpha = if (reduceMotion) targetScrimAlpha else {
        (targetScrimAlpha * animValue).coerceIn(0f, targetScrimAlpha)
    }

    val renderModalBody: @Composable (HazeState?) -> Unit = { activeHazeState ->
        val cardShape = ShapeDialog
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissWithAnim(onDismissRequest) }
                ),
            contentAlignment = Alignment.Center
        ) {
            val windowDims = rememberWindowDimensions()
            Box(
                modifier = modifier
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16, includeRailClearance = false)
                    .widthIn(max = Dimens.maxDialogWidth)
                    .fillMaxWidth()
                    .heightIn(max = windowDims.dialogMaxHeight())
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                        translationY = cardTranslationY
                        alpha = cardAlpha
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {} // Intercept clicks inside card
                    )
                    .glassElevationShadow(
                        cornerRadius = EuthopiarGlassTokens.RadiusDialog,
                        elevationAlpha = if (isLiquidGlass) 0.36f else 0.24f,
                        ambientBlur = 20.dp,
                        ambientDrop = 10.dp
                    )
                    .euthopiarGlassCard(
                        shape = cardShape,
                        hazeState = activeHazeState ?: hazeState,
                        isAmoled = isAmoled,
                        blurRadius = EuthopiarGlassTokens.AppleFrostBlurRadius,
                        useSpecularBrush = true
                    )
                    .padding(Dimens.spacing24)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    // Optional Icon Tile: 44x44dp, ShapeM, 20dp icon
                    if (icon != null) {
                        val iconBorderModifier = if (isLiquidGlass) {
                            Modifier
                                .background(Color.White.copy(alpha = 0.08f))
                                .border(
                                    0.75.dp,
                                    Brush.linearGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.28f),
                                            Color.White.copy(alpha = 0.08f)
                                        )
                                    ),
                                    ShapeM
                                )
                        } else {
                            Modifier
                                .background(EuthopiarColors.SurfaceSubtle)
                                .border(
                                    Dimens.HairlineWidth,
                                    EuthopiarColors.HairlineBorder,
                                    ShapeM
                                )
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(ShapeM)
                                .then(iconBorderModifier),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = EuthopiarColors.TextWhite96,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                        }
                        Spacer(modifier = Modifier.height(Dimens.spacing16))
                    }

                    Text(
                        text = title,
                        style = AppGlassTypography.sheetTitle,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (message.isNotBlank()) {
                        Spacer(modifier = Modifier.height(Dimens.spacing8))
                        Text(
                            text = message,
                            style = AppGlassTypography.body
                        )
                    }

                    if (itemPreview != null) {
                        Spacer(modifier = Modifier.height(Dimens.spacing16))
                        itemPreview()
                        Spacer(modifier = Modifier.height(Dimens.spacing20))
                    } else {
                        Spacer(modifier = Modifier.height(Dimens.spacing20))
                    }

                    // Action Buttons: 48dp height pills, 12dp gap
                    val hasDismiss = !dismissText.isNullOrBlank()
                    val lightState = LocalLiquidLightState.current
                    if (hasDismiss) {
                        val cancelPressState = rememberLiquidPressState()
                        val confirmPressState = rememberLiquidPressState()
                        val confirmPressProgress = animateLiquidPressProgress(
                            confirmPressState.isPressed,
                            enabled = isLiquidGlass
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                        ) {
                            // Safe Solid White Cancel Pill on the LEFT (initial D-pad focus)
                            val cancelPressModifier = if (isLiquidGlass) {
                                Modifier.liquidGlassPressable(
                                    pressState = cancelPressState,
                                    swellScale = 1.03f,
                                    onClickLabel = dismissText,
                                    onClick = { dismissWithAnim(onDismiss) }
                                )
                            } else {
                                Modifier.pressable(
                                    scaleDown = 0.98f,
                                    onClickLabel = dismissText,
                                    onClick = {
                                        try {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        } catch (_: Exception) {}
                                        dismissWithAnim(onDismiss)
                                    }
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(Dimens.buttonHeight)
                                    .focusRequester(cancelFocusRequester)
                                    .clip(ShapeFull)
                                    .background(if (isLiquidGlass) Color.White.copy(alpha = 0.95f) else Color.White)
                                    .then(
                                        if (isLiquidGlass) {
                                            Modifier.border(
                                                0.5.dp,
                                                Brush.verticalGradient(
                                                    listOf(Color.White, Color.White.copy(alpha = 0.72f))
                                                ),
                                                ShapeFull
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .then(cancelPressModifier)
                                    .tvFocusable(shape = ShapeFull, focusedScale = 1.02f)
                                    .padding(horizontal = Dimens.spacing12),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = dismissText!!,
                                    style = AppGlassTypography.primaryButton,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // Frosted / Liquid Crystal Action Pill on the RIGHT (strictly NEVER red)
                            val confirmPressModifier = if (isLiquidGlass) {
                                Modifier.liquidGlassPressable(
                                    pressState = confirmPressState,
                                    swellScale = 1.03f,
                                    onClickLabel = confirmText,
                                    onClick = { dismissWithAnim(onConfirm) }
                                )
                            } else {
                                Modifier.pressable(
                                    scaleDown = 0.98f,
                                    onClickLabel = confirmText,
                                    onClick = {
                                        try {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        } catch (_: Exception) {}
                                        dismissWithAnim(onConfirm)
                                    }
                                )
                            }
                            val confirmSurfaceModifier = if (isLiquidGlass) {
                                Modifier
                                    .background(Color.White.copy(alpha = 0.11f))
                                    .liquidGlassButtonEdgeOverlay(
                                        shape = ShapeFull,
                                        isAmoled = isAmoled,
                                        pressProgress = confirmPressProgress,
                                        touchNormalized = confirmPressState.touchNormalized,
                                        lightState = lightState
                                    )
                            } else {
                                Modifier
                                    .background(EuthopiarColors.SurfaceSubtle)
                                    .border(
                                        Dimens.HairlineWidth,
                                        EuthopiarColors.HairlineBorder,
                                        ShapeFull
                                    )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(Dimens.buttonHeight)
                                    .clip(ShapeFull)
                                    .then(confirmSurfaceModifier)
                                    .then(confirmPressModifier)
                                    .tvFocusable(shape = ShapeFull, focusedScale = 1.02f)
                                    .padding(horizontal = Dimens.spacing12),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = confirmText,
                                    style = AppGlassTypography.secondaryButton,
                                    color = EuthopiarColors.TextWhite96,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        // Single-button information-only mode: full-width solid white pill
                        val singlePressState = rememberLiquidPressState()
                        val singlePressModifier = if (isLiquidGlass) {
                            Modifier.liquidGlassPressable(
                                pressState = singlePressState,
                                swellScale = 1.03f,
                                onClickLabel = confirmText,
                                onClick = { dismissWithAnim(onConfirm) }
                            )
                        } else {
                            Modifier.pressable(
                                scaleDown = 0.98f,
                                onClickLabel = confirmText,
                                onClick = {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Exception) {}
                                    dismissWithAnim(onConfirm)
                                }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Dimens.buttonHeight)
                                .focusRequester(cancelFocusRequester)
                                .clip(ShapeFull)
                                .background(if (isLiquidGlass) Color.White.copy(alpha = 0.95f) else Color.White)
                                .then(
                                    if (isLiquidGlass) {
                                        Modifier.border(
                                            0.5.dp,
                                            Brush.verticalGradient(
                                                listOf(Color.White, Color.White.copy(alpha = 0.72f))
                                            ),
                                            ShapeFull
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(singlePressModifier)
                                .tvFocusable(shape = ShapeFull, focusedScale = 1.02f)
                                .padding(horizontal = Dimens.spacing16),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = confirmText,
                                style = AppGlassTypography.primaryButton,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    val overlayHost = if (useInWindowHost) rememberWindowSafeGlassOverlayHost() else null
    val overlayKey = remember { Any() }

    if (overlayHost != null) {
        BackHandler { dismissWithAnim(onDismissRequest) }
        RegisterInWindowGlassOverlay(
            host = overlayHost,
            key = overlayKey,
            visible = true
        ) { hostHaze ->
            renderModalBody(hostHaze)
        }
    } else {
        Dialog(
            onDismissRequest = { dismissWithAnim(onDismissRequest) },
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                usePlatformDefaultWidth = false
            )
        ) {
            IsolateSeparateWindowOverlayLocals {
                ApplyWindowBlurEffect(
                    enabled = uiBlurEnabled && !isLowEnd,
                    blurRadiusPx = 76,
                    dismissing = isDismissing
                )
                renderModalBody(null)
            }
        }
    }
}

/**
 * Item row bounded by two 0.5dp hairlines (white 10%) with 12dp vertical padding.
 * Displays a single poster preview (36x52dp, 8dp radius), title, and metadata.
 */
@Composable
fun EuthopiarDialogSingleItemRow(
    title: String,
    metadata: String? = null,
    posterUrl: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.HairlineWidth)
                .background(EuthopiarColors.HairlineDivider)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AppAsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 36.dp, height = 52.dp)
                        .clip(ShapeS)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 52.dp)
                        .clip(ShapeS)
                        .background(EuthopiarColors.SurfaceSubtle)
                        .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeS),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.Film,
                        contentDescription = null,
                        tint = EuthopiarColors.TextWhite54,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = AppTypography.labelLarge,
                    color = EuthopiarColors.TextWhite96,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!metadata.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing2))
                    Text(
                        text = metadata,
                        style = AppGlassTypography.caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.HairlineWidth)
                .background(EuthopiarColors.HairlineDivider)
        )
    }
}

/**
 * Item row bounded by two 0.5dp hairlines (white 10%) with 12dp vertical padding.
 * Displays up to 3 overlapping posters (28x40dp, 8dp radius) and a summary label.
 */
@Composable
fun EuthopiarDialogMultiItemRow(
    posterUrls: List<String>,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.HairlineWidth)
                .background(EuthopiarColors.HairlineDivider)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val displayPosters = posterUrls.take(3)
            val stackWidth = if (displayPosters.isNotEmpty()) {
                (28 + (displayPosters.size - 1) * 16).dp
            } else {
                28.dp
            }
            Box(
                modifier = Modifier.size(width = stackWidth, height = 40.dp)
            ) {
                displayPosters.forEachIndexed { index, url ->
                    Box(
                        modifier = Modifier
                            .padding(start = (index * 16).dp)
                            .size(width = 28.dp, height = 40.dp)
                            .clip(ShapeS)
                            .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeS)
                    ) {
                        AppAsyncImage(
                            model = url,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Text(
                text = label,
                style = AppTypography.labelLarge,
                color = EuthopiarColors.TextWhite96,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.HairlineWidth)
                .background(EuthopiarColors.HairlineDivider)
        )
    }
}
