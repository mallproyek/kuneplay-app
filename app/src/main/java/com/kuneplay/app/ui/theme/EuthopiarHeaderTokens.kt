package com.kuneplay.app.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kuneplay.app.data.preferences.GlassStyle

/**
 * Calibration profile for how a header materializes and dismisses in [GlassStyle.FROSTED] vs [GlassStyle.LIQUID].
 */
@Immutable
data class HeaderMotionSpec(
    val enterSpec: SpringSpec<Float>,
    val exitSpec: SpringSpec<Float>,
    val enterTranslationDp: Dp,
    val exitTranslationDp: Dp,
    val scrollRevealParallaxDp: Dp,
    val minScaleY: Float,
    val alphaSpanStart: Float
)

/**
 * Canonical design tokens extracted from the Home Page Header (`TopHeaderBar`) for all headers across Euthopiar.
 * Unifies geometry, artwork scrim protection, smooth scroll reveal curves, and distinct
 * Frosted Glass ([EuthopiarHeaderHazeTokens]) vs Liquid Glass ([EuthopiarHeaderLiquidTokens]) appearance/disappear physics.
 */
object EuthopiarHeaderTokens {
    // Geometry & Layout
    val BarHeightRegular: Dp = 46.dp
    val BarHeightCompact: Dp = 42.dp
    val ActionButtonSize: Dp = 36.dp
    val ActionButtonCornerRadius: Dp = 18.dp
    val ActionButtonElevationAlpha: Float = 0.14f
    val DockedActionButtonFillAlpha: Float = 0.56f

    // Continuous scroll transition curve (used over hero artwork & full-bleed scrollable lists)
    val ScrollTransitionDistance: Dp = 140.dp
    const val GlassActivationThreshold: Float = 0.01f
    const val FloatingButtonsThreshold: Float = 0.45f

    // Artwork Protection Scrim (fades smoothly to transparent as glass surface activates)
    const val ArtworkScrimMaxAlpha: Float = 0.75f
    const val ArtworkScrimMidStop: Float = 0.50f
    const val ArtworkScrimMidAlphaFactor: Float = 0.40f

    // Frosted Header Motion: calm Apple CoreUI matte diffusion veil with minimal damped settle
    val FrostedMotion = HeaderMotionSpec(
        enterSpec = EuthopiarMotionTokens.SpringHeaderFrostedEnter,
        exitSpec = EuthopiarMotionTokens.SpringHeaderFrostedExit,
        enterTranslationDp = (-6).dp,
        exitTranslationDp = (-4).dp,
        scrollRevealParallaxDp = 0.5.dp,
        minScaleY = 1.0f,
        alphaSpanStart = 0.0f
    )

    // Liquid Header Motion: buoyant optical meniscus arrival & smooth aerodynamic glide-out
    val LiquidMotion = HeaderMotionSpec(
        enterSpec = EuthopiarMotionTokens.SpringHeaderLiquidEnter,
        exitSpec = EuthopiarMotionTokens.SpringHeaderLiquidExit,
        enterTranslationDp = (-12).dp,
        exitTranslationDp = (-10).dp,
        scrollRevealParallaxDp = 1.5.dp,
        minScaleY = 0.985f,
        alphaSpanStart = 0.08f
    )

    /**
     * Resolves Bar Height respecting compact landscape heights.
     */
    fun barHeight(isCompactHeight: Boolean): Dp =
        if (isCompactHeight) BarHeightCompact else BarHeightRegular

    /**
     * Returns the calibrated header appear/disappear motion spec for [glassStyle].
     */
    fun motionFor(glassStyle: GlassStyle): HeaderMotionSpec = when (glassStyle) {
        GlassStyle.LIQUID -> LiquidMotion
        GlassStyle.FROSTED -> FrostedMotion
    }

    /**
     * Ken Perlin 5th-order Smootherstep `6t^5 - 15t^4 + 10t^3` with zero slope at both endpoints.
     */
    fun smootherStep(fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f)
        return t * t * t * (t * (t * 6f - 15f) + 10f)
    }

    /**
     * Normalized scroll reveal fraction (`0f..1f`) over [distancePx] using Home header's smootherstep curve.
     */
    fun scrollRevealFraction(scrollOffsetPx: Float, distancePx: Float): Float {
        if (distancePx <= 0f) return if (scrollOffsetPx > 0f) 1f else 0f
        return smootherStep(scrollOffsetPx / distancePx)
    }

    /**
     * Computes GPU transform opacity for an animated header toggle from normalized progress `0f..1f`.
     */
    fun computeToggleAlpha(
        progress: Float,
        glassStyle: GlassStyle,
        reduceMotion: Boolean
    ): Float {
        val t = progress.coerceIn(0f, 1f)
        if (reduceMotion) return t
        val start = motionFor(glassStyle).alphaSpanStart.coerceIn(0f, 0.5f)
        val span = (1f - start).coerceAtLeast(0.1f)
        return ((t - start) / span).coerceIn(0f, 1f)
    }
}

/**
 * Animates a header visibility fraction (`0f..1f`) using the Home header's calibrated
 * Frosted vs Liquid appear and disappear spring physics.
 */
@Composable
fun animateHeaderVisibilityProgress(
    visible: Boolean,
    glassStyle: GlassStyle = LocalGlassStyle.current,
    reduceMotion: Boolean = LocalReduceMotion.current
): Float {
    val motion = EuthopiarHeaderTokens.motionFor(glassStyle)
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            visible -> motion.enterSpec
            else -> motion.exitSpec
        },
        label = "headerVisibilityProgress"
    )
    return progress
}

/**
 * Applies Home-calibrated GPU appear & disappear transforms for Frosted vs Liquid headers
 * using explicit [progress] (`0f..1f`) and active direction [isAppearing].
 */
fun Modifier.headerMotionGraphics(
    progress: Float,
    isAppearing: Boolean,
    glassStyle: GlassStyle,
    reduceMotion: Boolean
): Modifier = graphicsLayer {
    val t = progress.coerceIn(0f, 1f)
    alpha = EuthopiarHeaderTokens.computeToggleAlpha(t, glassStyle, reduceMotion)
    if (!reduceMotion && t < 0.999f) {
        val motion = EuthopiarHeaderTokens.motionFor(glassStyle)
        val travelDp = if (isAppearing) motion.enterTranslationDp else motion.exitTranslationDp
        translationY = (1f - t) * travelDp.toPx()
        if (motion.minScaleY < 1f) {
            scaleY = motion.minScaleY + (1f - motion.minScaleY) * t
            transformOrigin = TransformOrigin(0.5f, 0f)
        }
    }
}

/**
 * Subtle vertical reveal shift for continuous scroll-driven Frosted vs Liquid glass header layers
 * (`0f` = off/top -> `1f` = fully materialized meniscus).
 */
fun Modifier.headerScrollRevealTransform(
    fractionProvider: () -> Float,
    glassStyle: GlassStyle,
    reduceMotion: Boolean
): Modifier = graphicsLayer {
    val t = fractionProvider().coerceIn(0f, 1f)
    alpha = t
    if (!reduceMotion && t < 0.999f) {
        val parallaxPx = EuthopiarHeaderTokens.motionFor(glassStyle).scrollRevealParallaxDp.toPx()
        translationY = -(1f - t) * parallaxPx
    }
}
