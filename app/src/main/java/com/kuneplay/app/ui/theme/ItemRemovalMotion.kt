package com.kuneplay.app.ui.theme

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as PlatformRenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Motion tokens and optical primitives for the Ultra-Calm Rack-Recede removal & undo system.
 * Preserves AMOLED luminance discipline and decouples card chrome (border/pills/metadata) from
 * artwork optical recede so neighbor cards reflow smoothly without bright flashes or 3D overshoot.
 */
object QuietRecedeMotionTokens {
    const val DialogHandoffMs: Long = 60L
    const val ExitDurationMs: Int = 260
    const val ReflowCommitOffsetMs: Long = 185L

    const val RestoreDurationMs: Int = 280
    const val RestoreHoldMs: Long = 40L
    const val RestoreCleanupDelayMs: Long = 320L

    const val ClearAllStaggerMs: Long = 32L
    const val ClearAllCollapseDelayMs: Long = 165L
    const val ClearAllMaxVisibleCardsStaggered: Int = 4

    const val BatchPerItemStaggerMs: Long = 18L
    const val BatchMaxStaggerBudgetMs: Long = 55L

    const val ReduceMotionFadeMs: Int = 150
    const val CountBadgeDurationMs: Int = 200

    const val RecedeScale: Float = 0.945f
    const val RestoreStartScale: Float = 0.95f
    const val MaxOpticalBlurDp: Float = 7f
    const val CalmLuma: Float = 0.78f
    const val CalmSaturation: Float = 0.80f
    const val RestoreStartLuma: Float = 0.80f
    const val RestoreStartSaturation: Float = 0.82f
    const val MetadataDriftDp: Float = 3f

    private const val HairlineReleaseEndMs: Float = 100f
    private const val BadgeReleaseEndMs: Float = 115f
    private const val MetadataReleaseEndMs: Float = 130f
    private const val BlurStartMs: Float = 20f
    private const val CalmEndMs: Float = 240f
    private const val AlphaFadeStartMs: Float = 30f
    private const val ShelfHeaderFadeStartMs: Float = 70f
    private const val ShelfHeaderFadeEndMs: Float = 210f

    internal val HairlineEndFraction: Float = HairlineReleaseEndMs / ExitDurationMs
    internal val BadgeEndFraction: Float = BadgeReleaseEndMs / ExitDurationMs
    internal val MetadataEndFraction: Float = MetadataReleaseEndMs / ExitDurationMs
    internal val BlurStartFraction: Float = BlurStartMs / ExitDurationMs
    internal val CalmEndFraction: Float = CalmEndMs / ExitDurationMs
    internal val AlphaStartFraction: Float = AlphaFadeStartMs / ExitDurationMs

    internal val RestoreHoldFraction: Float = RestoreHoldMs.toFloat() / RestoreDurationMs
    internal val RestoreBadgeStartFraction: Float = 80f / RestoreDurationMs
    internal val RestoreBadgeEndFraction: Float = 240f / RestoreDurationMs
    internal val RestoreMetaStartFraction: Float = 120f / RestoreDurationMs
    internal val RestoreMetaEndFraction: Float = 260f / RestoreDurationMs
    internal val RestoreHairlineStartFraction: Float = 140f / RestoreDurationMs

    const val ShelfHeaderFadeStartDelayMs: Long = ShelfHeaderFadeStartMs.toLong()
    const val ShelfHeaderFadeDurationMs: Int = (ShelfHeaderFadeEndMs - ShelfHeaderFadeStartMs).toInt()

    val HairlineFadeEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val RecedeEasing = CubicBezierEasing(0.32f, 0f, 0.2f, 1f)
    val AlphaFadeEasing = CubicBezierEasing(0.35f, 0f, 0.85f, 1f)
    val RestoreEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

    val RowPlacementSpring: SpringSpec<IntOffset> = spring(
        dampingRatio = 0.96f,
        stiffness = 290f
    )

    val GridPlacementSpring: SpringSpec<IntOffset> = spring(
        dampingRatio = 0.96f,
        stiffness = 285f
    )

    val ShelfCollapseSpring: SpringSpec<IntSize> = spring(
        dampingRatio = 1.0f,
        stiffness = 300f
    )

    val ShelfExpandSpring: SpringSpec<IntSize> = spring(
        dampingRatio = 1.0f,
        stiffness = 280f
    )

    val ReduceMotionPlacementSpec: TweenSpec<IntOffset> = tween(
        durationMillis = 160,
        easing = FastOutSlowInEasing
    )

    val ReduceMotionShelfSpec: TweenSpec<IntSize> = tween(
        durationMillis = ReduceMotionFadeMs,
        easing = FastOutSlowInEasing
    )
}

sealed interface ItemRemovalVisualState {
    data object Idle : ItemRemovalVisualState
    data class Exiting(val transactionId: Long, val staggerDelayMs: Long = 0L) : ItemRemovalVisualState
    data class Restoring(val transactionId: Long, val staggerDelayMs: Long = 0L) : ItemRemovalVisualState
}

@Immutable
data class QuietRecedeFrame(
    val artworkScale: Float = 1f,
    val artworkAlpha: Float = 1f,
    val artworkBlurDp: Float = 0f,
    val calmFraction: Float = 0f,
    val hairlineAlpha: Float = 1f,
    val badgeAlpha: Float = 1f,
    val metadataAlpha: Float = 1f,
    val metadataOffsetYDpx: Float = 0f,
    val isActive: Boolean = false
) {
    companion object {
        val Idle = QuietRecedeFrame()
    }
}

/**
 * Assigns bounded reading-order staggers for visible items in a batch removal while keeping
 * off-screen targets at 0ms so they never inflate the reflow commit budget.
 */
fun computeBatchExitStaggers(
    targetIds: Set<String>,
    visibleIdsInOrder: List<String>,
    perItemCapMs: Long = QuietRecedeMotionTokens.BatchPerItemStaggerMs,
    totalBudgetMs: Long = QuietRecedeMotionTokens.BatchMaxStaggerBudgetMs
): Map<String, Long> {
    if (targetIds.isEmpty()) return emptyMap()
    val visibleTargets = visibleIdsInOrder
        .asSequence()
        .filter { it in targetIds }
        .distinct()
        .toList()

    val result = targetIds.associateWith { 0L }.toMutableMap()
    if (visibleTargets.size <= 1) return result

    val stepMs = minOf(
        perItemCapMs.coerceAtLeast(0L),
        totalBudgetMs.coerceAtLeast(0L) / (visibleTargets.size - 1)
    )
    visibleTargets.forEachIndexed { index, id ->
        result[id] = index * stepMs
    }
    return result
}

/**
 * Computes left-to-right staggers for visible items in a clear-all row sweep, capped so trailing
 * off-screen items collapse concurrently without delaying the shelf shrink.
 */
fun computeClearAllExitStaggers(
    allIdsInOrder: List<String>,
    visibleIdsInOrder: List<String>,
    stepMs: Long = QuietRecedeMotionTokens.ClearAllStaggerMs,
    maxVisibleStaggered: Int = QuietRecedeMotionTokens.ClearAllMaxVisibleCardsStaggered
): Map<String, Long> {
    if (allIdsInOrder.isEmpty()) return emptyMap()
    val visibleSet = visibleIdsInOrder.distinct().take(maxVisibleStaggered.coerceAtLeast(1))
    val result = allIdsInOrder.associateWith { 0L }.toMutableMap()
    visibleSet.forEachIndexed { index, id ->
        if (id in result) {
            result[id] = index * stepMs.coerceAtLeast(0L)
        }
    }
    return result
}

fun maxVisibleExitStaggerMs(staggers: Map<String, Long>): Long =
    staggers.values.maxOrNull() ?: 0L

/**
 * Samples the exit timeline at normalized linear progress [linearProgress] (0f..1f).
 */
fun evaluateQuietRecedeExit(
    linearProgress: Float,
    reduceMotion: Boolean = false
): QuietRecedeFrame {
    val t = linearProgress.coerceIn(0f, 1f)
    if (t <= 0f) return QuietRecedeFrame.Idle
    if (reduceMotion) {
        val fadeAlpha = 1f - LinearOutSlowInEasing.transform(t)
        return QuietRecedeFrame(
            artworkScale = 1f,
            artworkAlpha = fadeAlpha,
            artworkBlurDp = 0f,
            calmFraction = 0f,
            hairlineAlpha = fadeAlpha,
            badgeAlpha = fadeAlpha,
            metadataAlpha = fadeAlpha,
            metadataOffsetYDpx = 0f,
            isActive = true
        )
    }

    val hairlineU = ((t / QuietRecedeMotionTokens.HairlineEndFraction)).coerceIn(0f, 1f)
    val badgeU = ((t / QuietRecedeMotionTokens.BadgeEndFraction)).coerceIn(0f, 1f)
    val metadataU = ((t / QuietRecedeMotionTokens.MetadataEndFraction)).coerceIn(0f, 1f)
    val calmU = ((t / QuietRecedeMotionTokens.CalmEndFraction)).coerceIn(0f, 1f)
    val blurU = ((t - QuietRecedeMotionTokens.BlurStartFraction) /
        (1f - QuietRecedeMotionTokens.BlurStartFraction)).coerceIn(0f, 1f)
    val alphaU = ((t - QuietRecedeMotionTokens.AlphaStartFraction) /
        (1f - QuietRecedeMotionTokens.AlphaStartFraction)).coerceIn(0f, 1f)

    val hairlineAlpha = 1f - QuietRecedeMotionTokens.HairlineFadeEasing.transform(hairlineU)
    val badgeAlpha = 1f - QuietRecedeMotionTokens.HairlineFadeEasing.transform(badgeU)
    val metadataEased = QuietRecedeMotionTokens.HairlineFadeEasing.transform(metadataU)
    val recedeEased = QuietRecedeMotionTokens.RecedeEasing.transform(t)
    val blurEased = QuietRecedeMotionTokens.RecedeEasing.transform(blurU)
    val calmEased = QuietRecedeMotionTokens.RecedeEasing.transform(calmU)
    val alphaEased = QuietRecedeMotionTokens.AlphaFadeEasing.transform(alphaU)

    return QuietRecedeFrame(
        artworkScale = 1f - (1f - QuietRecedeMotionTokens.RecedeScale) * recedeEased,
        artworkAlpha = 1f - alphaEased,
        artworkBlurDp = QuietRecedeMotionTokens.MaxOpticalBlurDp * blurEased,
        calmFraction = calmEased,
        hairlineAlpha = hairlineAlpha,
        badgeAlpha = badgeAlpha,
        metadataAlpha = 1f - metadataEased,
        metadataOffsetYDpx = QuietRecedeMotionTokens.MetadataDriftDp * metadataEased,
        isActive = true
    )
}

/**
 * Samples the restore/undo timeline at normalized linear progress [linearProgress] (0f..1f).
 */
fun evaluateQuietRecedeRestore(
    linearProgress: Float,
    reduceMotion: Boolean = false
): QuietRecedeFrame {
    val t = linearProgress.coerceIn(0f, 1f)
    if (t >= 1f) return QuietRecedeFrame.Idle
    if (reduceMotion) {
        val fadeAlpha = LinearOutSlowInEasing.transform(t)
        return QuietRecedeFrame(
            artworkScale = 1f,
            artworkAlpha = fadeAlpha,
            artworkBlurDp = 0f,
            calmFraction = 0f,
            hairlineAlpha = fadeAlpha,
            badgeAlpha = fadeAlpha,
            metadataAlpha = fadeAlpha,
            metadataOffsetYDpx = 0f,
            isActive = true
        )
    }

    val rackU = ((t - QuietRecedeMotionTokens.RestoreHoldFraction) /
        (1f - QuietRecedeMotionTokens.RestoreHoldFraction)).coerceIn(0f, 1f)
    val badgeU = ((t - QuietRecedeMotionTokens.RestoreBadgeStartFraction) /
        (QuietRecedeMotionTokens.RestoreBadgeEndFraction - QuietRecedeMotionTokens.RestoreBadgeStartFraction)).coerceIn(0f, 1f)
    val metaU = ((t - QuietRecedeMotionTokens.RestoreMetaStartFraction) /
        (QuietRecedeMotionTokens.RestoreMetaEndFraction - QuietRecedeMotionTokens.RestoreMetaStartFraction)).coerceIn(0f, 1f)
    val hairlineU = ((t - QuietRecedeMotionTokens.RestoreHairlineStartFraction) /
        (1f - QuietRecedeMotionTokens.RestoreHairlineStartFraction)).coerceIn(0f, 1f)

    val rackEased = QuietRecedeMotionTokens.RestoreEase.transform(rackU).coerceIn(0f, 1f)
    val badgeEased = QuietRecedeMotionTokens.RestoreEase.transform(badgeU).coerceIn(0f, 1f)
    val metaEased = QuietRecedeMotionTokens.RestoreEase.transform(metaU).coerceIn(0f, 1f)
    val hairlineEased = QuietRecedeMotionTokens.RestoreEase.transform(hairlineU).coerceIn(0f, 1f)

    val scale = (QuietRecedeMotionTokens.RestoreStartScale +
        (1f - QuietRecedeMotionTokens.RestoreStartScale) * rackEased).coerceAtMost(1f)

    return QuietRecedeFrame(
        artworkScale = scale,
        artworkAlpha = rackEased,
        artworkBlurDp = QuietRecedeMotionTokens.MaxOpticalBlurDp * (1f - rackEased),
        calmFraction = 0.9f * (1f - rackEased),
        hairlineAlpha = hairlineEased,
        badgeAlpha = badgeEased,
        metadataAlpha = metaEased,
        metadataOffsetYDpx = QuietRecedeMotionTokens.MetadataDriftDp * (1f - metaEased),
        isActive = true
    )
}

@Composable
fun rememberQuietRecedeFrame(
    visualState: ItemRemovalVisualState,
    handoffDelayMs: Long = QuietRecedeMotionTokens.DialogHandoffMs,
    reduceMotion: Boolean = LocalReduceMotion.current
): QuietRecedeFrame {
    if (visualState is ItemRemovalVisualState.Idle) {
        return QuietRecedeFrame.Idle
    }

    val progress = remember(visualState) { Animatable(0f) }

    LaunchedEffect(visualState, reduceMotion) {
        when (visualState) {
            is ItemRemovalVisualState.Idle -> Unit
            is ItemRemovalVisualState.Exiting -> {
                val totalDelay = if (reduceMotion) {
                    0L
                } else {
                    handoffDelayMs.coerceAtLeast(0L) + visualState.staggerDelayMs.coerceAtLeast(0L)
                }
                if (totalDelay > 0L) delay(totalDelay)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (reduceMotion) {
                            QuietRecedeMotionTokens.ReduceMotionFadeMs
                        } else {
                            QuietRecedeMotionTokens.ExitDurationMs
                        },
                        easing = LinearEasing
                    )
                )
            }
            is ItemRemovalVisualState.Restoring -> {
                val stagger = if (reduceMotion) 0L else visualState.staggerDelayMs.coerceAtLeast(0L)
                if (stagger > 0L) delay(stagger)
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = if (reduceMotion) {
                            QuietRecedeMotionTokens.ReduceMotionFadeMs
                        } else {
                            QuietRecedeMotionTokens.RestoreDurationMs
                        },
                        easing = LinearEasing
                    )
                )
            }
        }
    }

    return when (visualState) {
        is ItemRemovalVisualState.Idle -> QuietRecedeFrame.Idle
        is ItemRemovalVisualState.Exiting -> evaluateQuietRecedeExit(progress.value, reduceMotion)
        is ItemRemovalVisualState.Restoring -> evaluateQuietRecedeRestore(progress.value, reduceMotion)
    }
}

/**
 * Applies GPU-only scale, opacity, optical defocus blur (API 31+ when UI blur is enabled and
 * hardware allows), and subtle luminance/saturation calm strictly to the artwork layer.
 */
@Composable
fun Modifier.quietRecedeArtworkEffect(
    frame: QuietRecedeFrame,
    blurEnabled: Boolean = LocalUiBlurEnabled.current,
    isLowEnd: Boolean = false
): Modifier {
    if (!frame.isActive) return this

    val density = LocalDensity.current
    val canHardwareBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurEnabled && !isLowEnd
    val blurPx = with(density) { frame.artworkBlurDp.dp.toPx() }
    val luma = 1f - (1f - QuietRecedeMotionTokens.CalmLuma) * frame.calmFraction
    val sat = 1f - (1f - QuietRecedeMotionTokens.CalmSaturation) * frame.calmFraction

    val platformEffect: RenderEffect? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (blurPx >= 0.5f || frame.calmFraction > 0.005f)) {
        buildOpticalRenderEffect(
            blurPx = if (canHardwareBlur && blurPx >= 0.5f) blurPx else 0f,
            saturation = sat,
            luminance = luma
        )
    } else {
        null
    }

    val fallbackDimAlpha = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && frame.calmFraction > 0.005f) {
        (1f - luma).coerceIn(0f, 0.35f) * frame.artworkAlpha
    } else {
        0f
    }

    return this
        .graphicsLayer {
            transformOrigin = TransformOrigin.Center
            scaleX = frame.artworkScale
            scaleY = frame.artworkScale
            alpha = frame.artworkAlpha
            renderEffect = platformEffect
        }
        .then(
            if (fallbackDimAlpha > 0.001f) {
                Modifier.drawWithContent {
                    drawContent()
                    drawRect(Color.Black.copy(alpha = fallbackDimAlpha))
                }
            } else {
                Modifier
            }
        )
}

private fun buildOpticalRenderEffect(
    blurPx: Float,
    saturation: Float,
    luminance: Float
): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    return Api31RemovalRenderEffect.build(blurPx, saturation, luminance)
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private object Api31RemovalRenderEffect {
    fun build(
        blurPx: Float,
        saturation: Float,
        luminance: Float
    ): RenderEffect {
        val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
        val lumaMatrix = ColorMatrix().apply { setScale(luminance, luminance, luminance, 1f) }
        satMatrix.postConcat(lumaMatrix)

        val colorEffect = PlatformRenderEffect.createColorFilterEffect(
            ColorMatrixColorFilter(satMatrix)
        )
        return if (blurPx >= 0.5f) {
            val blurEffect = PlatformRenderEffect.createBlurEffect(
                blurPx,
                blurPx,
                Shader.TileMode.DECAL
            )
            PlatformRenderEffect.createChainEffect(blurEffect, colorEffect).asComposeRenderEffect()
        } else {
            colorEffect.asComposeRenderEffect()
        }
    }
}

fun performQuietRemovalHaptic(view: View, enabled: Boolean = true) {
    if (!enabled) return
    val constant = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 -> HapticFeedbackConstants.TEXT_HANDLE_MOVE
        else -> HapticFeedbackConstants.CLOCK_TICK
    }
    view.performHapticFeedback(constant)
}
