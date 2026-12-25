package com.kuneplay.app.ui.recommender

import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.recommender.RecommenderSeason
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LiquidPressState
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalLiquidLightState
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.appleFrostedEdgeIllumination
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import dev.chrisbanes.haze.HazeState

internal val LocalRecommenderSeason = compositionLocalOf { RecommenderSeason.SAKURA }

/**
 * Zero-Haze, 100% app-linked Liquid & Apple Frosted Glass surface for Discover / Recommender.
 * Dynamically follows [LocalGlassStyle], [LocalAmoledMode], [LocalLiquidLightState], and the
 * active [RecommenderSeason] tint without per-frame backdrop blur overhead.
 */
@Composable
fun Modifier.recommenderAtmosphericGlass(
    shape: Shape,
    @Suppress("UNUSED_PARAMETER") cornerRadius: Dp,
    season: RecommenderSeason = LocalRecommenderSeason.current,
    variant: LiquidGlassVariant = LiquidGlassVariant.DARK_CRYSTAL,
    elevated: Boolean = false,
    pressProgress: Float = 0f,
    touchPointNormalized: Offset = Offset(0.5f, 0.5f),
    pressState: LiquidPressState? = null
): Modifier {
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isAmoled = LocalAmoledMode.current
    val lightState = LocalLiquidLightState.current
    val seasonAccent = if (season == RecommenderSeason.WINTER) {
        Color(0xFF9AC8EB)
    } else {
        Color(0xFFE8A4BC)
    }

    val fillBrush = remember(isLiquidGlass, isAmoled, season, variant, elevated) {
        if (variant == LiquidGlassVariant.PROMINENT_LIGHT) {
            if (isLiquidGlass) {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.90f),
                        Color(0xFFF3F6FB).copy(alpha = 0.98f)
                    )
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.90f),
                        Color(0xFFECEFF5).copy(alpha = 0.96f)
                    )
                )
            }
        } else if (isLiquidGlass) {
            val baseDark = if (isAmoled) Color(0xFF05070B) else Color(0xFF0A0D14)
            val baseAlpha = if (elevated) 0.78f else 0.62f
            val topTint = lerp(baseDark, seasonAccent, 0.07f).copy(alpha = baseAlpha)
            val bottomTint = baseDark.copy(alpha = (baseAlpha + 0.06f).coerceAtMost(0.92f))
            Brush.verticalGradient(colors = listOf(topTint, bottomTint))
        } else {
            val baseMatte = if (isAmoled) Color(0xFF090B10) else Color(0xFF121620)
            val baseAlpha = if (elevated) 0.88f else 0.76f
            val topVeil = lerp(baseMatte, seasonAccent, 0.05f).copy(alpha = baseAlpha)
            val bottomVeil = baseMatte.copy(alpha = (baseAlpha + 0.05f).coerceAtMost(0.94f))
            Brush.verticalGradient(colors = listOf(topVeil, bottomVeil))
        }
    }

    val base = this
        .clip(shape)
        .background(brush = fillBrush, shape = shape)

    return if (isLiquidGlass) {
        base.liquidGlassButtonEdgeOverlay(
            shape = shape,
            isAmoled = isAmoled,
            variant = variant,
            pressProgress = pressProgress,
            touchNormalized = touchPointNormalized,
            lightState = lightState,
            pressState = pressState
        )
    } else {
        base.appleFrostedEdgeIllumination(
            shape = shape,
            isAmoled = isAmoled,
            borderWidth = 0.85.dp,
            showBodySheen = true,
            showInnerTopGlow = true,
            pressProgress = pressProgress,
            touchNormalized = touchPointNormalized
        )
    }
}

/**
 * Architectural squircle adaptive Liquid Glass / Apple Frosted Glass action surface.
 * Replaces generic capsule pills with crisp continuous-radius geometry (14dp default),
 * weighted viscoelastic droplet swell in Liquid Glass mode, and matte hairline press in Frosted mode.
 */
@Composable
fun RecommenderGlassButton(
    onClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
    height: Dp = 46.dp,
    cornerRadius: Dp = 14.dp,
    shape: Shape = RoundedCornerShape(cornerRadius),
    variant: LiquidGlassVariant = LiquidGlassVariant.DARK_CRYSTAL,
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClickLabel: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(isPressed = pressState.isPressed, enabled = enabled)

    Box(
        modifier = modifier
            .height(height)
            .adaptiveGlassPressable(
                pressState = pressState,
                enabled = enabled,
                liquidSwellScale = 1.042f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                role = role,
                onClickLabel = onClickLabel,
                onClick = onClick
            )
            .recommenderAtmosphericGlass(
                shape = shape,
                cornerRadius = cornerRadius,
                variant = variant,
                pressProgress = pressProgress,
                touchPointNormalized = pressState.touchNormalized,
                pressState = pressState
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Architectural squircle adaptive Liquid Glass / Apple Frosted Glass icon tile (13dp radius).
 * Matches Euthopiar's Search & Dialog glass icon tiles with precision specular rim lighting.
 */
@Composable
fun RecommenderGlassIconTile(
    onClick: () -> Unit,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    cornerRadius: Dp = 13.dp,
    variant: LiquidGlassVariant = LiquidGlassVariant.DARK_CRYSTAL,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(isPressed = pressState.isPressed, enabled = enabled)
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .size(size)
            .adaptiveGlassPressable(
                pressState = pressState,
                enabled = enabled,
                liquidSwellScale = 1.08f,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleCompact,
                role = Role.Button,
                onClickLabel = onClickLabel,
                onClick = onClick
            )
            .recommenderAtmosphericGlass(
                shape = shape,
                cornerRadius = cornerRadius,
                variant = variant,
                pressProgress = pressProgress,
                touchPointNormalized = pressState.touchNormalized,
                pressState = pressState
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * Architectural sliding segmented glass bar (Apple/Braun-inspired continuous track with
 * a spring-gliding active glass plate and crisp 0.5dp rim — zero pill chip clutter).
 */
@Composable
fun <T> RecommenderSegmentedGlassBar(
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    trackCornerRadius: Dp = 13.dp,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null
) {
    if (options.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val selectedIdx = options.indexOf(selected).coerceAtLeast(0)

    val animatedIndex by animateFloatAsState(
        targetValue = selectedIdx.toFloat(),
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringNavbarLiquidSlide,
        label = "segmentedSlideIndex"
    )

    val trackShape = RoundedCornerShape(trackCornerRadius)
    val innerRadius = (trackCornerRadius - 3.dp).coerceAtLeast(8.dp)
    val plateShape = RoundedCornerShape(innerRadius)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .recommenderAtmosphericGlass(
                shape = trackShape,
                cornerRadius = trackCornerRadius,
                variant = LiquidGlassVariant.DARK_CRYSTAL
            )
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / options.size.toFloat()
        val segmentWidthPx = with(density) { segmentWidth.toPx() }

        // Sliding luminous glass selection plate
        Box(
            modifier = Modifier
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = animatedIndex * segmentWidthPx
                }
                .clip(plateShape)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.94f),
                        1.0f to Color(0xFFE7EAF0).copy(alpha = 0.88f)
                    )
                )
                .border(0.6.dp, Color.White.copy(alpha = 0.95f), plateShape)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { idx, opt ->
                val active = idx == selectedIdx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(plateShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.RadioButton,
                            onClickLabel = optionLabel(opt),
                            onClick = {
                                if (!active) {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Exception) {}
                                    onSelect(opt)
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = optionLabel(opt),
                        style = AppTypography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Color(0xFF0A0B0E) else EuthopiarColors.TextWhite72
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Adaptive modal container:
 * - When [inlineHazeState] is provided (inside RecommenderScreen), renders as a zero-lag in-hierarchy
 *   glass overlay reusing the live [inlineHazeState] (ZERO Android Dialog window spawn or SurfaceFlinger hitch!).
 * - When [inlineHazeState] is null (standalone callers like Settings), uses the hardened [RecommenderGlassModal].
 */
@Composable
fun RecommenderAdaptiveSheet(
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER") inlineHazeState: HazeState? = null,
    useInlineOverlay: Boolean = inlineHazeState != null,
    scrollable: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(Dimens.spacing20),
    content: @Composable ColumnScope.() -> Unit
) {
    if (useInlineOverlay) {
        RecommenderInlineGlassOverlay(
            onDismiss = onDismiss,
            scrollable = scrollable,
            contentPadding = contentPadding,
            content = content
        )
    } else {
        RecommenderGlassModal(
            onDismiss = onDismiss,
            scrollable = scrollable,
            contentPadding = contentPadding,
            content = content
        )
    }
}

/**
 * Zero-lag in-screen glass sheet rendered directly inside the screen hierarchy.
 * Uses [recommenderAtmosphericGlass] (zero Haze blur passes) while honoring `WindowInsets.safeDrawing`
 * (notch, Dynamic Island, navigation bar, and soft keyboard).
 */
@Composable
fun RecommenderInlineGlassOverlay(
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    scrollable: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(Dimens.spacing20),
    content: @Composable ColumnScope.() -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val density = LocalDensity.current
    val slidePx = with(density) { 18.dp.toPx() }

    BackHandler(onBack = onDismiss)

    val anim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduceMotion) {
            anim.snapTo(1f)
        } else {
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 200, easing = Motion.EaseOutQuint)
            )
        }
    }

    val scrimColor = if (isLiquidGlass) {
        EuthopiarLiquidGlassTokens.DialogScrimTint.copy(alpha = EuthopiarLiquidGlassTokens.DialogScrimAlpha * 0.92f)
    } else {
        Color.Black.copy(alpha = EuthopiarGlassTokens.ScrimAlpha * 0.92f)
    }
    val progress = anim.value.coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(30f)
            .background(scrimColor.copy(alpha = scrimColor.alpha * progress))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing16),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = Dimens.maxSheetWidth)
                .fillMaxWidth()
                .graphicsLayer {
                    val s = if (reduceMotion) 1f else 0.955f + 0.045f * progress
                    scaleX = s
                    scaleY = s
                    translationY = if (reduceMotion) 0f else (1f - progress) * slidePx
                    alpha = progress
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .recommenderAtmosphericGlass(
                    shape = ShapeDialog,
                    cornerRadius = EuthopiarRadii.dialog,
                    elevated = true
                )
                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Authentic Euthopiar Modal Glass Dialog matching [EuthopiarGlassDialog] in both Liquid Glass
 * and Apple Frosted Glass, hardened for modern Android edge-to-edge devices:
 * - Full-bleed dim scrim across notch / punch-hole / Dynamic Island (`SHORT_EDGES`).
 * - `SOFT_INPUT_ADJUST_RESIZE` + `WindowInsets.safeDrawing` ensures the modal card NEVER
 *   collides with camera cutouts, Dynamic Islands, gesture nav bars, or the soft keyboard.
 */
@Composable
fun RecommenderGlassModal(
    onDismiss: () -> Unit,
    scrollable: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(Dimens.spacing20),
    content: @Composable ColumnScope.() -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isAmoled = LocalAmoledMode.current

    val anim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduceMotion) {
            anim.snapTo(1f)
        } else {
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 210, easing = Motion.EaseOutQuint)
            )
        }
    }

    val scrimColor = if (isLiquidGlass) {
        EuthopiarLiquidGlassTokens.DialogScrimTint.copy(alpha = EuthopiarLiquidGlassTokens.DialogScrimAlpha)
    } else {
        Color.Black.copy(alpha = EuthopiarGlassTokens.ScrimAlpha)
    }

    val progress = anim.value.coerceIn(0f, 1f)
    val initialScale = 0.95f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
                ?: generateSequence(view.parent) { it.parent }
                    .filterIsInstance<DialogWindowProvider>()
                    .firstOrNull()?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                @Suppress("DEPRECATION")
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val attrs = window.attributes
                    if (attrs.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES) {
                        attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        window.attributes = attrs
                    }
                }
            }
            onDispose {}
        }

        ApplyWindowBlurEffect()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor.copy(alpha = scrimColor.alpha * progress.coerceIn(0f, 1f)))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing16),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.maxSheetWidth)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val s = if (reduceMotion) 1f else initialScale + (1f - initialScale) * progress
                        scaleX = s
                        scaleY = s
                        alpha = progress.coerceIn(0f, 1f)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .recommenderAtmosphericGlass(
                        shape = ShapeDialog,
                        cornerRadius = EuthopiarRadii.dialog,
                        elevated = true
                    )
                    .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(contentPadding),
                content = content
            )
        }
    }
}
