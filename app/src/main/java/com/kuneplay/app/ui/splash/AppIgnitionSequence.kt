package com.kuneplay.app.ui.splash

import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.kuneplay.app.R
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.LocalAmoledMode
import androidx.compose.runtime.rememberUpdatedState
import com.kuneplay.app.ui.theme.LocalHapticFeedbackEnabled
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.isLowEndHardware
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.intellij.lang.annotations.Language

enum class FluteTintKind {
    SILVER_PURE,
    SILVER_SAPPHIRE,
    SILVER_CRIMSON
}

@Immutable
data class FlutedGlassBarSpec(
    val centerFraction: Float,
    val widthDp: Float,
    val phaseOffset: Float,
    val baseWeight: Float,
    val tintKind: FluteTintKind
)

@Immutable
data class VolumetricRaySpec(
    val originOffsetFraction: Float,
    val angleDeg: Float,
    val halfSpreadDeg: Float,
    val freqMultiplier: Float,
    val phaseOffset: Float,
    val intensity: Float,
    val tintKind: FluteTintKind
)

/**
 * Calm timing, multi-plane depth, optical ray/flute specs, and portal curves
 * for the v2 Fluted Glass Aperture App Ignition (tuned for locked 120fps).
 */
object AppIgnitionTokens {
    const val AwakenFloorMs: Long = 570L
    const val PostReadySettleCushionMs: Long = 160L
    const val OpticalHoldSafetyCeilingMs: Long = 8000L
    const val SlowNetworkIndicatorDelayMs: Long = 2100L
    const val SlowNetworkIndicatorFadeMs: Int = 260
    const val PortalZoomDurationMs: Int = 460
    const val PortalTouchUnlockMs: Long = 350L
    const val PortalHeaderRevealMs: Long = 90L
    const val NonHomeHoldFloorMs: Long = 500L
    const val NonHomeExitDurationMs: Int = 260
    const val ReduceMotionHoldMs: Long = 360L
    const val ReduceMotionFadeMs: Int = 180

    const val WordmarkLetterSpacingEm: Float = 0.22f
    const val ObliqueCutDegrees: Float = -2.6f
    const val ObliqueCutThicknessDp: Float = 1.35f
    const val PrismGlassOffsetDp: Float = 0.50f
    const val ApertureNotchThicknessDp: Float = 1.90f
    const val MaxPortalZoomScale: Float = 28.0f
    const val HomeRevealInitialScale: Float = 0.962f
    const val HomeRevealMaxBlurDp: Float = 7f
    const val FlutePeakAlpha: Float = 0.22f
    const val FluteSettledAlpha: Float = 0.12f
    const val RayPeakAlpha: Float = 0.23f
    const val RaySettledAlpha: Float = 0.14f

    val AwakenEase = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)
    val CurtainEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    val PortalZoomEase = CubicBezierEasing(0.36f, 0.0f, 0.14f, 1f)
    val HomeRackEase = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)

    // Diagonal overhead silver optical rays fanned cleanly across center EUTHOPIAR
    val VolumetricRays: List<VolumetricRaySpec> = listOf(
        VolumetricRaySpec(-0.14f, -13.5f, 5.4f, 1.00f, 0.00f, 0.56f, FluteTintKind.SILVER_PURE),
        VolumetricRaySpec(-0.06f, -7.5f, 6.2f, 1.37f, 0.21f, 0.80f, FluteTintKind.SILVER_SAPPHIRE),
        VolumetricRaySpec(0.00f, 4.0f, 7.4f, 1.73f, 0.44f, 1.00f, FluteTintKind.SILVER_PURE),
        VolumetricRaySpec(0.06f, 9.5f, 5.0f, 1.19f, 0.63f, 0.74f, FluteTintKind.SILVER_CRIMSON),
        VolumetricRaySpec(0.13f, 14.0f, 5.8f, 1.51f, 0.81f, 0.60f, FluteTintKind.SILVER_PURE),
        VolumetricRaySpec(-0.10f, -16.5f, 5.2f, 0.89f, 0.55f, 0.48f, FluteTintKind.SILVER_SAPPHIRE)
    )

    // Vertical reeded glass flutes modulated dynamically by crossing diagonal light rays
    val FlutedBars: List<FlutedGlassBarSpec> = listOf(
        FlutedGlassBarSpec(0.07f, 20f, 0.00f, 0.38f, FluteTintKind.SILVER_PURE),
        FlutedGlassBarSpec(0.14f, 14f, 0.12f, 0.52f, FluteTintKind.SILVER_SAPPHIRE),
        FlutedGlassBarSpec(0.22f, 22f, 0.24f, 0.68f, FluteTintKind.SILVER_PURE),
        FlutedGlassBarSpec(0.30f, 15f, 0.36f, 0.78f, FluteTintKind.SILVER_PURE),
        FlutedGlassBarSpec(0.37f, 13f, 0.48f, 0.88f, FluteTintKind.SILVER_CRIMSON),
        FlutedGlassBarSpec(0.44f, 18f, 0.57f, 0.96f, FluteTintKind.SILVER_PURE),
        FlutedGlassBarSpec(0.50f, 16f, 0.66f, 1.00f, FluteTintKind.SILVER_PURE),
        FlutedGlassBarSpec(0.56f, 18f, 0.75f, 0.96f, FluteTintKind.SILVER_SAPPHIRE),
        FlutedGlassBarSpec(0.63f, 13f, 0.84f, 0.88f, FluteTintKind.SILVER_PURE),
        FlutedGlassBarSpec(0.70f, 15f, 0.31f, 0.78f, FluteTintKind.SILVER_CRIMSON),
        FlutedGlassBarSpec(0.78f, 22f, 0.49f, 0.68f, FluteTintKind.SILVER_PURE),
        FlutedGlassBarSpec(0.86f, 14f, 0.69f, 0.52f, FluteTintKind.SILVER_PURE),
        FlutedGlassBarSpec(0.93f, 20f, 0.90f, 0.38f, FluteTintKind.SILVER_PURE)
    )
}

internal enum class AppIgnitionPhase {
    AWAKEN,
    OPTICAL_HOLD,
    PORTAL_ZOOM,
    NON_HOME_EXIT,
    FINISHED
}

internal fun evaluatePortalZoomScale(
    exitProgress: Float,
    targetMaxScale: Float = AppIgnitionTokens.MaxPortalZoomScale
): Float {
    val t = exitProgress.coerceIn(0f, 1f)
    val scaleU = (t / 0.86f).coerceIn(0f, 1f)
    val eased = AppIgnitionTokens.PortalZoomEase.transform(scaleU).coerceIn(0f, 1f)
    return 1f + (targetMaxScale - 1f) * eased
}

/**
 * Normalized instantaneous radial zoom velocity (0..1) driving directional/radial motion blur.
 */
internal fun evaluatePortalZoomVelocity(exitProgress: Float): Float {
    val t = exitProgress.coerceIn(0f, 1f)
    if (t <= 0f || t >= 1f) return 0f
    val eps = 0.02f
    val a = evaluatePortalZoomScale((t - eps).coerceAtLeast(0f), 10f)
    val b = evaluatePortalZoomScale((t + eps).coerceAtMost(1f), 10f)
    return (((b - a) / (2f * eps)) / 18f).coerceIn(0f, 1f)
}

/**
 * Opens center 'O' void over 0 -> 30% of Portal Zoom so HomeScreen emerges cleanly.
 */
internal fun evaluatePortalHoleCoverage(exitProgress: Float): Float {
    val t = exitProgress.coerceIn(0f, 1f)
    val openU = (t / 0.30f).coerceIn(0f, 1f)
    return AppIgnitionTokens.HomeRackEase.transform(openU).coerceIn(0f, 1f)
}

internal fun evaluateFluteEnvelope(
    awakenProgress: Float,
    exitProgress: Float
): Float {
    val a = awakenProgress.coerceIn(0f, 1f)
    val wakeIn = AppIgnitionTokens.CurtainEase.transform((a / 0.34f).coerceIn(0f, 1f))
    val settleDown = ((a - 0.32f) / 0.68f).coerceIn(0f, 1f)
    val peakToRest = AppIgnitionTokens.FlutePeakAlpha +
        (AppIgnitionTokens.FluteSettledAlpha - AppIgnitionTokens.FlutePeakAlpha) *
        AppIgnitionTokens.AwakenEase.transform(settleDown)
    val exitFade = 1f - (exitProgress.coerceIn(0f, 1f) / 0.28f).coerceIn(0f, 1f)
    return (wakeIn * peakToRest * exitFade).coerceIn(0f, AppIgnitionTokens.FlutePeakAlpha)
}

internal fun evaluateRayEnvelope(
    awakenProgress: Float,
    exitProgress: Float
): Float {
    val a = awakenProgress.coerceIn(0f, 1f)
    val wakeIn = AppIgnitionTokens.CurtainEase.transform((a / 0.30f).coerceIn(0f, 1f))
    val settleDown = ((a - 0.30f) / 0.70f).coerceIn(0f, 1f)
    val peakToRest = AppIgnitionTokens.RayPeakAlpha +
        (AppIgnitionTokens.RaySettledAlpha - AppIgnitionTokens.RayPeakAlpha) *
        AppIgnitionTokens.AwakenEase.transform(settleDown)
    val exitFade = 1f - (exitProgress.coerceIn(0f, 1f) / 0.28f).coerceIn(0f, 1f)
    return (wakeIn * peakToRest * exitFade).coerceIn(0f, AppIgnitionTokens.RayPeakAlpha)
}

internal fun evaluateRayFieldAt(
    xFraction: Float,
    elapsedSec: Float
): Float {
    var accum = 0f
    AppIgnitionTokens.VolumetricRays.forEach { ray ->
        val rayCenterAtMid = 0.5f + ray.originOffsetFraction -
            sin((ray.angleDeg + sin(elapsedSec * ray.freqMultiplier + ray.phaseOffset * 6.283f) * 1.4f) * PI / 180.0).toFloat() * 0.46f
        val dist = abs(xFraction - rayCenterAtMid)
        val halfW = (ray.halfSpreadDeg / 45f).coerceAtLeast(0.06f)
        if (dist < halfW) {
            val falloff = 1f - (dist / halfW)
            val breath = 0.65f + 0.35f * sin(elapsedSec * ray.freqMultiplier * 1.15f + ray.phaseOffset * 6.283f)
            accum += falloff * falloff * ray.intensity * breath
        }
    }
    return accum.coerceIn(0f, 1f)
}

internal fun computeHomeRevealProgress(exitProgress: Float): Float {
    val t = exitProgress.coerceIn(0f, 1f)
    val revealU = ((t - 0.06f) / 0.82f).coerceIn(0f, 1f)
    return AppIgnitionTokens.HomeRackEase.transform(revealU).coerceIn(0f, 1f)
}

internal fun computeTargetPortalZoomScale(
    screenWidthPx: Float,
    screenHeightPx: Float,
    oInnerMinRadiusPx: Float
): Float {
    val halfDiag = hypot(screenWidthPx.toDouble(), screenHeightPx.toDouble()).toFloat() * 0.5f
    val minR = oInnerMinRadiusPx.coerceAtLeast(8f)
    return maxOf(AppIgnitionTokens.MaxPortalZoomScale, (halfDiag / minR) * 1.12f)
}

// Fast elliptical SDF with cohesive velocity-softened single silver-glass iris ring (zero bullseye splits or notches)
@Language("AGSL")
private const val O_APERTURE_PORTAL_AGSL = """
uniform float2 uCenter;
uniform float2 uInvRadii;
uniform float uMinScaledR;
uniform float uStrokeHalf;
uniform float uHoleOpen;
uniform float uFeatherPx;
uniform float uBlurSpan;
uniform float uRimAlpha;
uniform float uScrimAlpha;

half4 main(float2 fragCoord) {
    float2 p = fragCoord - uCenter;
    float2 q = p * uInvRadii;
    float dist = (length(q) - 1.0) * uMinScaledR;

    float softHalf = uStrokeHalf + uBlurSpan * 0.90;
    float innerEdge = -softHalf;
    float clearBound = innerEdge - uFeatherPx - 4.0;
    if (dist < clearBound) {
        return half4(0.0, 0.0, 0.0, half((1.0 - clamp(uHoleOpen, 0.0, 1.0)) * uScrimAlpha));
    }

    float outerRimBound = softHalf * 1.55 + uFeatherPx + 2.0;
    if (dist > outerRimBound) {
        return half4(0.0, 0.0, 0.0, half(uScrimAlpha));
    }

    float openMask = smoothstep(innerEdge - uFeatherPx, innerEdge + 4.0, dist);
    float bgAlpha = mix(1.0, openMask, uHoleOpen) * uScrimAlpha;

    if (uRimAlpha <= 0.005) {
        return half4(0.0, 0.0, 0.0, half(bgAlpha));
    }

    float prismShift = min(uBlurSpan * 0.22, softHalf * 0.34);
    float wInner = 1.0 - smoothstep(0.0, softHalf * 1.35, abs(dist - prismShift));
    float wMid   = 1.0 - smoothstep(0.0, softHalf * 1.20, abs(dist));
    float wOuter = 1.0 - smoothstep(0.0, softHalf * 1.35, abs(dist + prismShift));

    half3 ringRgb = (
        half3(0.58, 0.78, 1.00) * half(wInner * 0.20) +
        half3(0.95, 0.97, 1.00) * half(wMid   * 1.00) +
        half3(0.90, 0.14, 0.20) * half(wOuter * 0.14)
    ) * half(0.76 * uRimAlpha);

    float ringAlpha = clamp(wMid * 0.82 * uRimAlpha, 0.0, 1.0);
    half outAlpha = half(clamp(max(bgAlpha, ringAlpha), 0.0, 1.0));
    return half4(clamp(ringRgb, half3(0.0), half3(outAlpha)), outAlpha);
}
"""

private data class SlicedWordmarkGeometry(
    val leftAndroidPath: AndroidPath,
    val centerOAndroidPath: AndroidPath,
    val rightAndroidPath: AndroidPath,
    val leftPath: Path,
    val centerOPath: Path,
    val rightPath: Path,
    val combinedCutPath: Path,
    val seamLipPath: Path,
    val oCenter: Offset,
    val oRadii: Size,
    val oStrokeHalf: Float,
    val oInnerMinRadius: Float,
    val wordBounds: Rect
)

/**
 * v2 Fluted Glass Aperture App Ignition tuned for locked 120fps:
 * - Zero Compose recompositions via snapshot-backed AppLaunchCoordinator FloatStates.
 * - Zero dynamic BlurMaskFilter path misses (soft hardware rotated ray gradients instead).
 * - Early-out analytical AGSL 'O' portal on API 33+ and feathered DstOut fallback on API 26-32.
 */
@Composable
fun AppIgnitionSequence(
    onIgnitionFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val context = LocalContext.current
    val view = LocalView.current
    val hapticsEnabled by rememberUpdatedState(LocalHapticFeedbackEnabled.current)
    val density = LocalDensity.current

    val baseBg = if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background
    val typeface = remember(context) {
        try {
            ResourcesCompat.getFont(context, R.font.jetbrains_sans_semibold) ?: Typeface.DEFAULT_BOLD
        } catch (_: Exception) {
            Typeface.DEFAULT_BOLD
        }
    }

    if (reduceMotion) {
        val alphaAnim = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            AppLaunchCoordinator.notifyHeaderRevealReady()
            AppLaunchCoordinator.updateHomeRevealProgress(1f)
            alphaAnim.animateTo(1f, tween(durationMillis = 160, easing = LinearEasing))
            val holdFloorJob = launch { delay(AppIgnitionTokens.ReduceMotionHoldMs) }
            withTimeoutOrNull(AppIgnitionTokens.OpticalHoldSafetyCeilingMs) {
                combine(
                    AppLaunchCoordinator.isHomeDataReady,
                    AppLaunchCoordinator.destinationMode
                ) { homeReady, mode ->
                    homeReady || mode == LaunchDestinationMode.ONBOARDING || mode == LaunchDestinationMode.PIN_LOCK
                }.first { it }
            }
            holdFloorJob.join()
            alphaAnim.animateTo(
                0f,
                tween(durationMillis = AppIgnitionTokens.ReduceMotionFadeMs, easing = LinearEasing)
            )
            AppLaunchCoordinator.notifyIgnitionFinished()
            onIgnitionFinished()
        }

        Box(
            modifier = modifier
                .fillMaxSize()
                .background(baseBg)
                .graphicsLayer { alpha = alphaAnim.value }
                .drawWithCache {
                    val geom = buildWordmarkGeometry(
                        size = size,
                        densityPx = density.density,
                        typeface = typeface
                    )
                    val staticSilverBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFF4F7FF),
                            Color(0xFFC5D0E2),
                            Color(0xFF90A0B8)
                        ),
                        startY = geom.wordBounds.top,
                        endY = geom.wordBounds.bottom
                    )
                    onDrawBehind {
                        drawPath(geom.combinedCutPath, brush = staticSilverBrush)
                    }
                }
        )
        return
    }

    val phaseState = remember { mutableStateOf(AppIgnitionPhase.AWAKEN) }
    var isTouchUnlocked by remember { mutableStateOf(false) }

    val awakenProgress = remember { mutableFloatStateOf(0f) }
    val driftProgress = remember { mutableFloatStateOf(0f) }
    val portalZoomProgress = remember { mutableFloatStateOf(0f) }
    val nonHomeExitProgress = remember { mutableFloatStateOf(0f) }
    val slowLoaderAlpha = remember { mutableFloatStateOf(0f) }
    val elapsedSecState = remember { mutableFloatStateOf(0f) }
    val shimmerPhase = remember { mutableFloatStateOf(0.14f) }

    LaunchedEffect(Unit) {
        val startNs = System.nanoTime()
        var keepClock = true
        val clockJob = launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
            var lastNs = System.nanoTime()
            while (isActive && keepClock) {
                androidx.compose.runtime.withFrameNanos { frameNs ->
                    val dtSec = ((frameNs - lastNs).coerceIn(0L, 64_000_000L)) / 1_000_000_000f
                    lastNs = frameNs
                    elapsedSecState.floatValue += dtSec
                    shimmerPhase.floatValue = (shimmerPhase.floatValue + dtSec * 0.58f) % 1f
                    val totalElapsedMs = (frameNs - startNs) / 1_000_000f
                    awakenProgress.floatValue = (totalElapsedMs / 440f).coerceIn(0f, 1f)
                    if (totalElapsedMs >= 440f && phaseState.value == AppIgnitionPhase.AWAKEN) {
                        phaseState.value = AppIgnitionPhase.OPTICAL_HOLD
                    }
                    driftProgress.floatValue = ((totalElapsedMs - 440f) / 130f).coerceIn(0f, 1f)
                    if (totalElapsedMs >= AppIgnitionTokens.SlowNetworkIndicatorDelayMs &&
                        phaseState.value == AppIgnitionPhase.OPTICAL_HOLD
                    ) {
                        val slowT = ((totalElapsedMs - AppIgnitionTokens.SlowNetworkIndicatorDelayMs) /
                            AppIgnitionTokens.SlowNetworkIndicatorFadeMs).coerceIn(0f, 1f)
                        slowLoaderAlpha.floatValue = 0.72f * AppIgnitionTokens.CurtainEase.transform(slowT)
                    }
                }
            }
        }

        val hapticTickJob = launch {
            delay(380L)
            performCalmIgnitionTick(view, isRise = false, enabled = hapticsEnabled)
        }

        withTimeoutOrNull(AppIgnitionTokens.OpticalHoldSafetyCeilingMs) {
            combine(
                AppLaunchCoordinator.isHomeDataReady,
                AppLaunchCoordinator.destinationMode
            ) { homeReady, mode ->
                homeReady || mode == LaunchDestinationMode.ONBOARDING || mode == LaunchDestinationMode.PIN_LOCK
            }.first { it }
        }

        val readyTimestampNs = System.nanoTime()
        val resolvedMode = AppLaunchCoordinator.destinationMode.value
        val isNonHome = resolvedMode == LaunchDestinationMode.ONBOARDING ||
            resolvedMode == LaunchDestinationMode.PIN_LOCK

        val elapsedSinceStartMs = (readyTimestampNs - startNs) / 1_000_000L
        val requiredFloorMs = if (isNonHome) {
            AppIgnitionTokens.NonHomeHoldFloorMs
        } else {
            AppIgnitionTokens.AwakenFloorMs
        }
        // Guarantee at least 140ms cushion after HomeUiState.Success so initial LazyColumn/Hero inflate finishes behind curtain
        val extraPostReadyCushion = if (!isNonHome && elapsedSinceStartMs >= requiredFloorMs - 140L) {
            AppIgnitionTokens.PostReadySettleCushionMs
        } else {
            0L
        }
        val waitMs = maxOf(requiredFloorMs - elapsedSinceStartMs, extraPostReadyCushion).coerceAtLeast(0L)
        if (waitMs > 0L) {
            delay(waitMs)
        }

        awakenProgress.floatValue = 1f
        hapticTickJob.cancel()

        if (isNonHome) {
            phaseState.value = AppIgnitionPhase.NON_HOME_EXIT
            AppLaunchCoordinator.updateHomeRevealProgress(1f)
            AppLaunchCoordinator.notifyHeaderRevealReady()
            isTouchUnlocked = true
            val exitStartNs = System.nanoTime()
            val exitDurMs = AppIgnitionTokens.NonHomeExitDurationMs.toFloat()
            while (isActive) {
                val done = androidx.compose.runtime.withFrameNanos { frameNs ->
                    val frac = ((frameNs - exitStartNs) / 1_000_000f / exitDurMs).coerceIn(0f, 1f)
                    nonHomeExitProgress.floatValue = AppIgnitionTokens.AwakenEase.transform(frac)
                    frac >= 1f
                }
                if (done) break
            }
            nonHomeExitProgress.floatValue = 1f
        } else {
            phaseState.value = AppIgnitionPhase.PORTAL_ZOOM
            performCalmIgnitionTick(view, isRise = true, enabled = hapticsEnabled)

            val headerJob = launch {
                delay(AppIgnitionTokens.PortalHeaderRevealMs)
                AppLaunchCoordinator.notifyHeaderRevealReady()
            }
            val touchJob = launch {
                delay(AppIgnitionTokens.PortalTouchUnlockMs)
                isTouchUnlocked = true
            }

            val zoomStartNs = System.nanoTime()
            val durMs = AppIgnitionTokens.PortalZoomDurationMs.toFloat()
            while (isActive) {
                val done = androidx.compose.runtime.withFrameNanos { frameNs ->
                    val frac = ((frameNs - zoomStartNs) / 1_000_000f / durMs).coerceIn(0f, 1f)
                    portalZoomProgress.floatValue = frac
                    AppLaunchCoordinator.updateHomeRevealProgress(computeHomeRevealProgress(frac))
                    frac >= 1f
                }
                if (done) break
            }
            portalZoomProgress.floatValue = 1f
            AppLaunchCoordinator.updateHomeRevealProgress(1f)
            headerJob.cancel()
            touchJob.cancel()
        }

        keepClock = false
        clockJob.cancel()
        phaseState.value = AppIgnitionPhase.FINISHED
        AppLaunchCoordinator.notifyIgnitionFinished()
        onIgnitionFinished()
    }

    val blockInputModifier = if (!isTouchUnlocked) {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitPointerEvent()
            }
        }
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .then(blockInputModifier)
    ) {
        val densityPx = density.density

        val portalShaderHolder: PortalShaderRenderer? = remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Api33PortalShaderFactory.createOrNull(O_APERTURE_PORTAL_AGSL)
            } else {
                null
            }
        }
        var portalShaderFailed by remember { mutableStateOf(false) }

        // Compute sliced EUTHOPIAR geometry ONCE per viewport size & share across Plane 2A and Plane 2B.
        val containerSize = remember(constraints.maxWidth, constraints.maxHeight) {
            Size(
                width = constraints.maxWidth.toFloat().coerceAtLeast(100f),
                height = constraints.maxHeight.toFloat().coerceAtLeast(60f)
            )
        }
        val sharedGeom = remember(containerSize, densityPx, typeface) {
            buildWordmarkGeometry(size = containerSize, densityPx = densityPx, typeface = typeface)
        }

        // Plane 2B: Owns #000000 backdrop + fast early-out AGSL / Radial DstOut 'O' Iris Portal
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val phase = phaseState.value
                    if (phase == AppIgnitionPhase.NON_HOME_EXIT) {
                        val f = nonHomeExitProgress.floatValue
                        val s = 1f + 0.035f * f
                        scaleX = s
                        scaleY = s
                        alpha = (1f - f).coerceIn(0f, 1f)
                    } else if ((Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || portalShaderHolder == null || portalShaderFailed) && phase == AppIgnitionPhase.PORTAL_ZOOM) {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                }
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val geom = if (w == containerSize.width && h == containerSize.height) {
                        sharedGeom
                    } else {
                        buildWordmarkGeometry(size = size, densityPx = densityPx, typeface = typeface)
                    }
                    val targetMaxScale = computeTargetPortalZoomScale(w, h, geom.oInnerMinRadius)
                    val oMidRadius = maxOf(geom.oRadii.width, geom.oRadii.height)

                    onDrawBehind {
                        val phase = phaseState.value
                        val z = if (phase == AppIgnitionPhase.PORTAL_ZOOM || phase == AppIgnitionPhase.FINISHED) {
                            portalZoomProgress.floatValue
                        } else {
                            0f
                        }

                        if (z <= 0.0005f || phase == AppIgnitionPhase.NON_HOME_EXIT) {
                            drawRect(color = baseBg)
                            return@onDrawBehind
                        }

                        val zoomScale = evaluatePortalZoomScale(z, targetMaxScale)
                        val vel = evaluatePortalZoomVelocity(z)
                        val holeOpen = evaluatePortalHoleCoverage(z)
                        val rimAlpha = if (z < 0.05f) {
                            (z / 0.05f).coerceIn(0f, 1f)
                        } else {
                            (1f - ((z - 0.16f) / 0.28f).coerceIn(0f, 1f))
                        }
                        val scrimAlpha = 1f - ((z - 0.58f) / 0.42f).coerceIn(0f, 1f)

                        val usePortalShader = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            portalShaderHolder != null &&
                            !portalShaderFailed

                        var drewPortalShader = false
                        if (usePortalShader) {
                            drewPortalShader = portalShaderHolder!!.draw(
                                scope = this,
                                oCenter = geom.oCenter,
                                oRadii = geom.oRadii,
                                oStrokeHalf = geom.oStrokeHalf,
                                zoom = zoomScale,
                                velocity = vel,
                                holeOpen = holeOpen,
                                rimAlpha = rimAlpha,
                                scrimAlpha = scrimAlpha
                            )
                            if (!drewPortalShader) {
                                portalShaderFailed = true
                            }
                        }

                        if (!drewPortalShader) {
                            if (scrimAlpha > 0.005f) {
                                drawRect(color = baseBg, alpha = scrimAlpha)
                                if (holeOpen > 0.005f) {
                                    val irisR = (oMidRadius * zoomScale * 1.15f).coerceAtLeast(16f)
                                    drawCircle(
                                        brush = Brush.radialGradient(
                                            0.0f to Color.Black,
                                            0.66f to Color.Black,
                                            1.0f to Color.Transparent,
                                            center = geom.oCenter,
                                            radius = irisR
                                        ),
                                        radius = irisR,
                                        center = geom.oCenter,
                                        alpha = holeOpen,
                                        blendMode = BlendMode.DstOut
                                    )
                                }
                            }

                            if (rimAlpha > 0.01f && zoomScale <= 5.5f) {
                                withTransform({ scale(zoomScale, zoomScale, pivot = geom.oCenter) }) {
                                    drawPath(
                                        path = geom.centerOPath,
                                        color = Color(0xFFEEF4FF),
                                        alpha = rimAlpha * 0.85f
                                    )
                                }
                                val trailScale1 = (zoomScale * 0.985f).coerceAtLeast(1f)
                                val trailScale2 = (zoomScale * 0.972f).coerceAtLeast(1f)
                                withTransform({ scale(trailScale1, trailScale1, pivot = geom.oCenter) }) {
                                    drawPath(
                                        path = geom.centerOPath,
                                        color = Color(0xFFDCE6F7),
                                        alpha = rimAlpha * vel * 0.28f
                                    )
                                }
                                withTransform({ scale(trailScale2, trailScale2, pivot = geom.oCenter) }) {
                                    drawPath(
                                        path = geom.centerOPath,
                                        color = Color(0xFFE50914),
                                        alpha = rimAlpha * vel * 0.10f
                                    )
                                }
                            }
                        }
                    }
                }
        )

        // Plane 0 & 1: Non-glass hardware shimmering vertical lines + overhead sunbeams (zero AGSL glass shader over #000000)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val phase = phaseState.value
                    val z = if (phase == AppIgnitionPhase.PORTAL_ZOOM || phase == AppIgnitionPhase.FINISHED) {
                        portalZoomProgress.floatValue
                    } else {
                        0f
                    }
                    alpha = when {
                        phase == AppIgnitionPhase.NON_HOME_EXIT -> (1f - nonHomeExitProgress.floatValue).coerceIn(0f, 1f)
                        z > 0.0005f -> (1f - (z / 0.28f).coerceIn(0f, 1f))
                        else -> 1f
                    }
                }
                .drawWithCache {
                    val w = size.width
                    val h = size.height

                    val beamBrush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF9EB6DC).copy(alpha = 0.14f),
                            Color(0xFFEEF4FF).copy(alpha = 0.24f),
                            Color(0xFF9EB6DC).copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        start = Offset(w * 0.20f, -h * 0.15f),
                        end = Offset(w * 0.84f, h * 0.85f)
                    )
                    val rayShaftBrush = Brush.radialGradient(
                        0.00f to Color(0xFFF0F6FF).copy(alpha = 0.34f),
                        0.32f to Color(0xFF9AB7E4).copy(alpha = 0.15f),
                        0.72f to Color(0xFF1A2538).copy(alpha = 0.05f),
                        1.00f to Color.Transparent,
                        center = Offset.Zero,
                        radius = 1f
                    )

                    // Pre-cached 2D vertical reed brushes (radius = 1f, stretched via GPU matrix cleanly at native DPI)
                    val pureReedBrush = Brush.radialGradient(
                        0.00f to Color(0xFFF5F8FF),
                        0.26f to Color(0xFFA6BAD8).copy(alpha = 0.64f),
                        0.60f to Color(0xFF283750).copy(alpha = 0.20f),
                        1.00f to Color.Transparent,
                        center = Offset.Zero,
                        radius = 1f
                    )
                    val sapphireReedBrush = Brush.radialGradient(
                        0.00f to Color(0xFFF2F7FF),
                        0.26f to Color(0xFF79AEFF).copy(alpha = 0.62f),
                        0.60f to Color(0xFF192B4A).copy(alpha = 0.22f),
                        1.00f to Color.Transparent,
                        center = Offset.Zero,
                        radius = 1f
                    )
                    val crimsonReedBrush = Brush.radialGradient(
                        0.00f to Color(0xFFF5F6FF),
                        0.26f to Color(0xFFE52836).copy(alpha = 0.44f),
                        0.60f to Color(0xFF2E1622).copy(alpha = 0.20f),
                        1.00f to Color.Transparent,
                        center = Offset.Zero,
                        radius = 1f
                    )
                    val shimmerSpecBrush = Brush.radialGradient(
                        0.00f to Color(0xFFFFFFFF),
                        0.34f to Color(0xFFD6E6FF).copy(alpha = 0.56f),
                        1.00f to Color.Transparent,
                        center = Offset.Zero,
                        radius = 1f
                    )

                    val solarGlowRadius = (w * 0.46f).coerceAtLeast(160.dp.toPx())
                    val solarVeilBrush = Brush.radialGradient(
                        0.00f to Color.White.copy(alpha = 0.16f),
                        0.40f to Color(0xFF9AB7E4).copy(alpha = 0.06f),
                        1.00f to Color.Transparent,
                        center = Offset.Zero,
                        radius = solarGlowRadius
                    )

                    onDrawBehind {
                        val phase = phaseState.value
                        val z = if (phase == AppIgnitionPhase.PORTAL_ZOOM || phase == AppIgnitionPhase.FINISHED) {
                            portalZoomProgress.floatValue
                        } else {
                            0f
                        }
                        if (z >= 0.28f || (phase == AppIgnitionPhase.NON_HOME_EXIT && nonHomeExitProgress.floatValue >= 0.99f)) {
                            return@onDrawBehind
                        }

                        val a = awakenProgress.value
                        val wakeEased = AppIgnitionTokens.AwakenEase.transform(a.coerceIn(0f, 1f))
                        val tSec = elapsedSecState.floatValue
                        val sweep = shimmerPhase.floatValue
                        val fluteEnv = evaluateFluteEnvelope(a, z)
                        val rayEnv = evaluateRayEnvelope(a, z)
                        val flareEnv = (wakeEased * (1f - (z / 0.24f).coerceIn(0f, 1f))).coerceIn(0f, 1f)

                        // Overhead soft diagonal volumetric beam + breathing ray shafts
                        if (rayEnv > 0.002f) {
                            val rayBreath = 0.80f + 0.20f * sin(tSec * 1.15f)
                            drawRect(
                                brush = beamBrush,
                                alpha = (rayEnv * rayBreath * 0.85f).coerceIn(0f, 0.24f)
                            )
                            val apexX = w * (0.38f + 0.04f * sin(tSec * 0.55f))
                            val shaftY = h * 0.28f
                            val shaftRx = w * 0.20f
                            val shaftRy = h * 0.58f
                            withTransform({
                                translate(left = apexX, top = shaftY)
                                rotate(degrees = -8.5f + 2.2f * sin(tSec * 0.70f), pivot = Offset.Zero)
                                scale(scaleX = shaftRx, scaleY = shaftRy, pivot = Offset.Zero)
                            }) {
                                drawCircle(
                                    brush = rayShaftBrush,
                                    radius = 1f,
                                    center = Offset.Zero,
                                    alpha = (rayEnv * 1.15f).coerceIn(0f, 0.34f)
                                )
                            }
                        }

                        // 13 crisp native-resolution shimmering vertical light lines (zero glassmorphism shader)
                        if (fluteEnv > 0.002f) {
                            val zoomRatio = (z / 0.28f).coerceIn(0f, 1f)
                            val reachHalfH = h * (0.28f + 0.26f * wakeEased)
                            val baseCenterY = h * 0.50f
                            val lineNormScale = (fluteEnv / AppIgnitionTokens.FlutePeakAlpha).coerceIn(0f, 1.15f)

                            AppIgnitionTokens.FlutedBars.forEach { bar ->
                                val u = 0.5f + (bar.centerFraction - 0.5f) * (1f + 0.28f * zoomRatio)
                                if (u in 0.02f..0.98f) {
                                    val centerPartFade = if (z > 0.001f) {
                                        ((abs(u - 0.50f) - zoomRatio * 0.44f) / 0.16f).coerceIn(0f, 1f)
                                    } else {
                                        1f
                                    }
                                    val hReveal = ((wakeEased - abs(u - 0.50f) * 0.48f) / 0.55f).coerceIn(0f, 1f)
                                    val edgeFade = minOf(
                                        ((u - 0.02f) / 0.18f).coerceIn(0f, 1f),
                                        ((0.98f - u) / 0.18f).coerceIn(0f, 1f)
                                    )
                                    if (centerPartFade > 0.004f && hReveal > 0.004f && edgeFade > 0.004f) {
                                        // Outward traveling harmonic shimmer wave + synchronized sweep catchlight
                                        val waveArg = tSec * 2.4f - abs(u - 0.50f) * 7.8f + bar.phaseOffset * 6.283185f
                                        val reedPulse = 0.46f + 0.54f * sin(waveArg)
                                        val dSweep = u - sweep
                                        val sweepCatchlight = kotlin.math.exp((-dSweep * dSweep * 24f).toDouble()).toFloat()
                                        val raySample = evaluateRayFieldAt(u, tSec)

                                        val lineAlpha = (
                                            lineNormScale *
                                                bar.baseWeight *
                                                edgeFade *
                                                hReveal *
                                                centerPartFade *
                                                (0.24f + 0.22f * reedPulse + 0.18f * raySample + 0.26f * sweepCatchlight)
                                            ).coerceIn(0f, 0.58f)

                                        if (lineAlpha > 0.004f) {
                                            val barX = u * w
                                            val barHalfW = (bar.widthDp * 0.58f).dp.toPx()
                                            val lineHalfH = reachHalfH * (0.86f + 0.14f * reedPulse)
                                            val reedBrush = when (bar.tintKind) {
                                                FluteTintKind.SILVER_PURE -> pureReedBrush
                                                FluteTintKind.SILVER_SAPPHIRE -> sapphireReedBrush
                                                FluteTintKind.SILVER_CRIMSON -> crimsonReedBrush
                                            }
                                            withTransform({
                                                translate(left = barX, top = baseCenterY)
                                                scale(scaleX = barHalfW, scaleY = lineHalfH, pivot = Offset.Zero)
                                            }) {
                                                drawCircle(
                                                    brush = reedBrush,
                                                    radius = 1f,
                                                    center = Offset.Zero,
                                                    alpha = lineAlpha
                                                )
                                            }

                                            // Traveling solar shimmer core gliding across the vertical lines
                                            val glintAlpha = (
                                                lineNormScale *
                                                    bar.baseWeight *
                                                    edgeFade *
                                                    centerPartFade *
                                                    (sweepCatchlight * 0.48f + maxOf(0f, reedPulse - 0.72f) * 0.55f) *
                                                    flareEnv
                                                ).coerceIn(0f, 0.62f)
                                            if (glintAlpha > 0.006f) {
                                                val glintY = h * (0.495f - 0.05f * (u - 0.5f) - 0.025f * sin(sweep * 6.283185f))
                                                withTransform({
                                                    translate(left = barX, top = glintY)
                                                    scale(scaleX = barHalfW * 0.44f, scaleY = lineHalfH * 0.34f, pivot = Offset.Zero)
                                                }) {
                                                    drawCircle(
                                                        brush = shimmerSpecBrush,
                                                        radius = 1f,
                                                        center = Offset.Zero,
                                                        alpha = glintAlpha
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (flareEnv > 0.02f) {
                            val fx = w * (0.44f + 0.09f * sin((sweep * 2f * PI).toFloat()))
                            val fy = h * 0.495f
                            withTransform({
                                translate(left = fx, top = fy)
                                scale(scaleX = 1.6f, scaleY = 0.42f, pivot = Offset.Zero)
                            }) {
                                drawCircle(
                                    brush = solarVeilBrush,
                                    radius = solarGlowRadius,
                                    center = Offset.Zero,
                                    alpha = flareEnv
                                )
                            }
                        }
                    }
                }
        )

        // Plane 2A: Wordmark strip reusing single pre-built wordmark geometry without RenderEffect churn
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val phase = phaseState.value
                    val z = if (phase == AppIgnitionPhase.PORTAL_ZOOM || phase == AppIgnitionPhase.FINISHED) {
                        portalZoomProgress.floatValue
                    } else {
                        0f
                    }
                    if (z >= 0.42f || phase == AppIgnitionPhase.NON_HOME_EXIT) {
                        alpha = 0f
                        return@graphicsLayer
                    }
                    val a = awakenProgress.value
                    val drift = driftProgress.floatValue
                    val wakeRaw = ((a - 0.14f) / 0.66f).coerceIn(0f, 1f)
                    val wakeEased = AppIgnitionTokens.AwakenEase.transform(wakeRaw)
                    val wakeScale = if (z > 0.0005f) {
                        1.022f
                    } else {
                        0.965f + 0.035f * wakeEased + 0.022f * AppIgnitionTokens.CurtainEase.transform(drift)
                    }
                    scaleX = wakeScale
                    scaleY = wakeScale
                }
                .drawWithCache {
                    val fullW = size.width
                    val geom = if (fullW == containerSize.width && size.height == containerSize.height) {
                        sharedGeom
                    } else {
                        buildWordmarkGeometry(
                            size = Size(fullW, size.height),
                            densityPx = densityPx,
                            typeface = typeface
                        )
                    }
                    val targetMaxScale = computeTargetPortalZoomScale(fullW, constraints.maxHeight.toFloat(), geom.oInnerMinRadius)

                    val sweepSpan = (geom.wordBounds.width * 0.50f).coerceAtLeast(88.dp.toPx())
                    val sweepShader = android.graphics.LinearGradient(
                        0f,
                        geom.wordBounds.top,
                        sweepSpan,
                        geom.wordBounds.bottom,
                        intArrayOf(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.argb(72, 121, 174, 255),
                            android.graphics.Color.argb(242, 248, 251, 255),
                            android.graphics.Color.argb(78, 229, 9, 20),
                            android.graphics.Color.argb(95, 212, 224, 244),
                            android.graphics.Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.24f, 0.50f, 0.68f, 0.84f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    val baseFillShader = android.graphics.LinearGradient(
                        0f,
                        geom.wordBounds.top,
                        0f,
                        geom.wordBounds.bottom,
                        intArrayOf(
                            android.graphics.Color.argb(238, 244, 248, 255),
                            android.graphics.Color.argb(218, 205, 218, 236),
                            android.graphics.Color.argb(188, 146, 162, 188),
                            android.graphics.Color.argb(208, 178, 194, 218)
                        ),
                        null,
                        Shader.TileMode.CLAMP
                    )
                    val sweepMatrix = AndroidMatrix()
                    val basePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                        shader = baseFillShader
                        style = AndroidPaint.Style.FILL
                    }
                    val sweepPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                        shader = sweepShader
                        style = AndroidPaint.Style.FILL
                    }
                    val darkUnderlayPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.argb(145, 0, 0, 0)
                        style = AndroidPaint.Style.FILL
                    }

                    onDrawBehind {
                        val phase = phaseState.value
                        val a = awakenProgress.value
                        val drift = driftProgress.floatValue
                        val z = if (phase == AppIgnitionPhase.PORTAL_ZOOM || phase == AppIgnitionPhase.FINISHED) {
                            portalZoomProgress.floatValue
                        } else {
                            0f
                        }

                        if (z >= 0.42f || phase == AppIgnitionPhase.NON_HOME_EXIT) return@onDrawBehind

                        val wakeRaw = ((a - 0.14f) / 0.66f).coerceIn(0f, 1f)
                        val wakeEased = AppIgnitionTokens.AwakenEase.transform(wakeRaw)

                        val wingFade = (1f - (z / 0.20f).coerceIn(0f, 1f)).let { it * it }
                        val wingParallaxScale = 1f + 0.45f * (z / 0.20f).coerceIn(0f, 1f)
                        val wingDx = 42.dp.toPx() * AppIgnitionTokens.PortalZoomEase.transform((z / 0.20f).coerceIn(0f, 1f))

                        val centerZoom = evaluatePortalZoomScale(z, targetMaxScale)
                        val oHandOffFade = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && portalShaderHolder != null && !portalShaderFailed) {
                            1f - ((centerZoom - 1.02f) / 0.85f).coerceIn(0f, 1f)
                        } else if (z > 0.0005f) {
                            0f
                        } else {
                            1f
                        }

                        val totalWordWidth = geom.wordBounds.width + sweepSpan
                        val shimmerPos = if (phase == AppIgnitionPhase.AWAKEN && a < 0.85f) {
                            AppIgnitionTokens.AwakenEase.transform(wakeRaw)
                        } else {
                            shimmerPhase.floatValue
                        }
                        val sweepLeft = geom.wordBounds.left - sweepSpan + totalWordWidth * shimmerPos
                        sweepMatrix.setTranslate(sweepLeft, 0f)
                        sweepShader.setLocalMatrix(sweepMatrix)

                        val drawWordmarkPart: (AndroidPath, Float, Float, Float) -> Unit =
                            { nativePath, groupAlpha, dx, localScale ->
                                if (groupAlpha > 0.005f) {
                                    withTransform({
                                        if (dx != 0f) translate(left = dx, top = 0f)
                                        if (localScale != 1f) scale(localScale, localScale, pivot = geom.oCenter)
                                    }) {
                                        drawIntoCanvas { canvas ->
                                            val nc = canvas.nativeCanvas
                                            darkUnderlayPaint.alpha = (groupAlpha * 145f).toInt().coerceIn(0, 255)
                                            nc.save()
                                            nc.translate(0f, 1.5f * densityPx)
                                            nc.drawPath(nativePath, darkUnderlayPaint)
                                            nc.restore()

                                            basePaint.alpha = (groupAlpha * 218f).toInt().coerceIn(0, 255)
                                            nc.drawPath(nativePath, basePaint)

                                            sweepPaint.alpha = (groupAlpha * 230f).toInt().coerceIn(0, 255)
                                            nc.drawPath(nativePath, sweepPaint)
                                        }
                                    }
                                }
                            }

                        drawWordmarkPart(geom.leftAndroidPath, wakeEased * wingFade, -wingDx, wingParallaxScale)
                        drawWordmarkPart(geom.rightAndroidPath, wakeEased * wingFade, +wingDx, wingParallaxScale)
                        drawWordmarkPart(
                            geom.centerOAndroidPath,
                            wakeEased * oHandOffFade,
                            0f,
                            if (z > 0.0005f) (centerZoom / 1.022f).coerceAtLeast(1f) else 1f
                        )

                        val seamAlpha = wakeEased * wingFade * 0.44f
                        if (seamAlpha > 0.01f) {
                            drawPath(
                                path = geom.seamLipPath,
                                color = Color(0xFFEEF4FF),
                                alpha = seamAlpha
                            )
                        }

                        val loaderA = slowLoaderAlpha.floatValue * wingFade
                        if (loaderA > 0.01f) {
                            val barW = 44.dp.toPx()
                            val barH = 1.5.dp.toPx()
                            val barLeft = (fullW - barW) / 2f
                            val barTop = geom.wordBounds.bottom + 24.dp.toPx()
                            drawRoundRect(
                                color = Color(0xFF2A3444),
                                topLeft = Offset(barLeft, barTop),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(barH / 2f),
                                alpha = loaderA * 0.85f
                            )
                            val glintW = barW * 0.42f
                            val glintX = barLeft + (barW - glintW) *
                                (0.5f + 0.5f * cos((shimmerPhase.floatValue * 2f * PI).toFloat()))
                            drawRoundRect(
                                color = Color(0xFFE4ECF8),
                                topLeft = Offset(glintX, barTop),
                                size = Size(glintW, barH),
                                cornerRadius = CornerRadius(barH / 2f),
                                alpha = loaderA
                            )
                        }
                    }
                }
        )
    }
}

private interface PortalShaderRenderer {
    fun draw(
        scope: androidx.compose.ui.graphics.drawscope.DrawScope,
        oCenter: Offset,
        oRadii: Size,
        oStrokeHalf: Float,
        zoom: Float,
        velocity: Float,
        holeOpen: Float,
        rimAlpha: Float,
        scrimAlpha: Float
    ): Boolean
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object Api33PortalShaderFactory {
    fun createOrNull(agsl: String): PortalShaderRenderer? =
        runCatching { Api33PortalShaderRenderer(RuntimeShader(agsl)) }.getOrNull()
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class Api33PortalShaderRenderer(
    private val shader: RuntimeShader
) : PortalShaderRenderer {
    private val brush = ShaderBrush(shader)

    override fun draw(
        scope: androidx.compose.ui.graphics.drawscope.DrawScope,
        oCenter: Offset,
        oRadii: Size,
        oStrokeHalf: Float,
        zoom: Float,
        velocity: Float,
        holeOpen: Float,
        rimAlpha: Float,
        scrimAlpha: Float
    ): Boolean = runCatching {
        val safeZoom = zoom.coerceAtLeast(1f)
        val scaledRx = (oRadii.width.coerceAtLeast(8f)) * safeZoom
        val scaledRy = (oRadii.height.coerceAtLeast(8f)) * safeZoom
        val minScaledR = minOf(scaledRx, scaledRy)
        val zoomNorm = ((safeZoom - 1f) / 10f).coerceIn(0f, 1f)
        val scaledStroke = oStrokeHalf.coerceAtLeast(2f) * (1f + ((safeZoom * 0.16f) - 1f) * zoomNorm)
        val featherPx = 20f + (150f - 20f) * zoomNorm
        val blurSpan = velocity.coerceIn(0f, 1f) * (4f + (14f - 4f) * zoomNorm)

        shader.setFloatUniform("uCenter", oCenter.x, oCenter.y)
        shader.setFloatUniform("uInvRadii", 1f / scaledRx, 1f / scaledRy)
        shader.setFloatUniform("uMinScaledR", minScaledR)
        shader.setFloatUniform("uStrokeHalf", scaledStroke)
        shader.setFloatUniform("uHoleOpen", holeOpen.coerceIn(0f, 1f))
        shader.setFloatUniform("uFeatherPx", featherPx)
        shader.setFloatUniform("uBlurSpan", blurSpan)
        shader.setFloatUniform("uRimAlpha", rimAlpha.coerceIn(0f, 1f))
        shader.setFloatUniform("uScrimAlpha", scrimAlpha.coerceIn(0f, 1f))
        scope.drawRect(brush = brush)
    }.isSuccess
}

private fun buildWordmarkGeometry(
    size: Size,
    densityPx: Float,
    typeface: Typeface
): SlicedWordmarkGeometry {
    val w = size.width.coerceAtLeast(100f)
    val h = size.height.coerceAtLeast(60f)

    val masterPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = 720f
        letterSpacing = AppIgnitionTokens.WordmarkLetterSpacingEm
    }

    val text = "EUTHOPIAR"
    val xO = masterPaint.measureText(text, 0, 4)
    val xP = masterPaint.measureText(text, 0, 5)

    val masterLeft = AndroidPath().also { masterPaint.getTextPath(text, 0, 4, 0f, 0f, it) }
    val masterO = AndroidPath().also { masterPaint.getTextPath(text, 4, 5, xO, 0f, it) }
    val masterRight = AndroidPath().also { masterPaint.getTextPath(text, 5, 9, xP, 0f, it) }

    val unionBounds = RectF()
    val tmp = RectF()
    masterLeft.computeBounds(tmp, true); unionBounds.union(tmp)
    masterO.computeBounds(tmp, true); unionBounds.union(tmp)
    masterRight.computeBounds(tmp, true); unionBounds.union(tmp)

    val targetWordWidthPx = minOf(w * 0.64f, 286f * densityPx)
    val uniformScale = targetWordWidthPx / unionBounds.width().coerceAtLeast(1f)
    val centerX = w / 2f
    val centerY = h / 2f
    val dx = centerX - unionBounds.centerX() * uniformScale
    val dy = centerY - unionBounds.centerY() * uniformScale

    val worldMatrix = AndroidMatrix().apply {
        setScale(uniformScale, uniformScale)
        postTranslate(dx, dy)
    }

    val worldLeft = AndroidPath(masterLeft).apply { transform(worldMatrix) }
    val worldO = AndroidPath(masterO).apply { transform(worldMatrix) }
    val worldRight = AndroidPath(masterRight).apply { transform(worldMatrix) }

    val worldBoundsRectF = RectF()
    worldLeft.computeBounds(tmp, true); worldBoundsRectF.union(tmp)
    worldO.computeBounds(tmp, true); worldBoundsRectF.union(tmp)
    worldRight.computeBounds(tmp, true); worldBoundsRectF.union(tmp)

    val oWorldBounds = RectF().also { worldO.computeBounds(it, true) }
    val oCenter = Offset(oWorldBounds.centerX(), oWorldBounds.centerY())

    val (oMidRx, oMidRy, oStrokeHalf, innerMinR) = measureOContours(worldO, oWorldBounds)

    val cutY = worldBoundsRectF.top + worldBoundsRectF.height() * 0.50f
    val halfCut = (AppIgnitionTokens.ObliqueCutThicknessDp * densityPx) / 2f
    val offsetPx = AppIgnitionTokens.PrismGlassOffsetDp * densityPx

    val aboveMask = rotatedBandPath(
        pivotX = centerX,
        pivotY = cutY,
        angleDeg = AppIgnitionTokens.ObliqueCutDegrees,
        top = -2000f,
        bottom = -halfCut,
        halfSpan = 2000f
    )
    val belowMask = rotatedBandPath(
        pivotX = centerX,
        pivotY = cutY,
        angleDeg = AppIgnitionTokens.ObliqueCutDegrees,
        top = halfCut,
        bottom = 2000f,
        halfSpan = 2000f
    )

    val slicedLeft = sliceAndShearPath(worldLeft, aboveMask, belowMask, offsetPx)
    val slicedRight = sliceAndShearPath(worldRight, aboveMask, belowMask, offsetPx)
    val slicedO = sliceAndShearPath(worldO, aboveMask, belowMask, offsetPx)

    val lipStrip = rotatedBandPath(
        pivotX = centerX,
        pivotY = cutY,
        angleDeg = AppIgnitionTokens.ObliqueCutDegrees,
        top = -halfCut - 0.65f * densityPx,
        bottom = -halfCut,
        halfSpan = worldBoundsRectF.width() * 0.54f
    )
    val seamLip = AndroidPath(slicedLeft).apply {
        op(slicedRight, AndroidPath.Op.UNION)
        op(slicedO, AndroidPath.Op.UNION)
        op(lipStrip, AndroidPath.Op.INTERSECT)
    }

    val combined = AndroidPath(slicedLeft).apply {
        op(slicedO, AndroidPath.Op.UNION)
        op(slicedRight, AndroidPath.Op.UNION)
    }

    return SlicedWordmarkGeometry(
        leftAndroidPath = slicedLeft,
        centerOAndroidPath = slicedO,
        rightAndroidPath = slicedRight,
        leftPath = slicedLeft.asComposePath(),
        centerOPath = slicedO.asComposePath(),
        rightPath = slicedRight.asComposePath(),
        combinedCutPath = combined.asComposePath(),
        seamLipPath = seamLip.asComposePath(),
        oCenter = oCenter,
        oRadii = Size(oMidRx, oMidRy),
        oStrokeHalf = oStrokeHalf,
        oInnerMinRadius = innerMinR,
        wordBounds = Rect(
            left = worldBoundsRectF.left,
            top = worldBoundsRectF.top,
            right = worldBoundsRectF.right,
            bottom = worldBoundsRectF.bottom
        )
    )
}

private data class OContourMetrics(
    val midRx: Float,
    val midRy: Float,
    val strokeHalf: Float,
    val innerMinR: Float
)

private fun measureOContours(oPath: AndroidPath, oBounds: RectF): OContourMetrics {
    val boxes = mutableListOf<RectF>()
    val pm = PathMeasure(oPath, false)
    val contourPath = AndroidPath()
    do {
        val len = pm.length
        if (len > 1f) {
            contourPath.reset()
            if (pm.getSegment(0f, len, contourPath, true)) {
                contourPath.close()
                val rect = RectF()
                contourPath.computeBounds(rect, true)
                boxes += rect
            }
        }
    } while (pm.nextContour())

    if (boxes.size >= 2) {
        val sorted = boxes.sortedBy { it.width() * it.height() }
        val inner = sorted.first()
        val outer = sorted.last()
        val innerRx = inner.width() * 0.5f
        val innerRy = inner.height() * 0.5f
        val outerRx = outer.width() * 0.5f
        val outerRy = outer.height() * 0.5f
        return OContourMetrics(
            midRx = (innerRx + outerRx) * 0.5f,
            midRy = (innerRy + outerRy) * 0.5f,
            strokeHalf = ((outerRx - innerRx + outerRy - innerRy) * 0.25f).coerceAtLeast(2f),
            innerMinR = minOf(innerRx, innerRy).coerceAtLeast(6f)
        )
    }

    val outerRx = oBounds.width() * 0.5f
    val outerRy = oBounds.height() * 0.5f
    val strokeH = (minOf(outerRx, outerRy) * 0.22f).coerceAtLeast(2f)
    return OContourMetrics(
        midRx = outerRx - strokeH,
        midRy = outerRy - strokeH,
        strokeHalf = strokeH,
        innerMinR = (minOf(outerRx, outerRy) - strokeH * 2f).coerceAtLeast(6f)
    )
}

private fun rotatedBandPath(
    pivotX: Float,
    pivotY: Float,
    angleDeg: Float,
    top: Float,
    bottom: Float,
    halfSpan: Float
): AndroidPath {
    val rectPath = AndroidPath().apply {
        addRect(-halfSpan, top, halfSpan, bottom, AndroidPath.Direction.CW)
    }
    val matrix = AndroidMatrix().apply {
        setRotate(angleDeg)
        postTranslate(pivotX, pivotY)
    }
    rectPath.transform(matrix)
    return rectPath
}

private fun sliceAndShearPath(
    source: AndroidPath,
    aboveMask: AndroidPath,
    belowMask: AndroidPath,
    horizontalOffsetPx: Float
): AndroidPath {
    val upper = AndroidPath(source).apply { op(aboveMask, AndroidPath.Op.INTERSECT) }
    val lower = AndroidPath(source).apply { op(belowMask, AndroidPath.Op.INTERSECT) }
    val upperShift = AndroidMatrix().apply { setTranslate(horizontalOffsetPx, 0f) }
    val lowerShift = AndroidMatrix().apply { setTranslate(-horizontalOffsetPx, 0f) }
    upper.transform(upperShift)
    lower.transform(lowerShift)
    return AndroidPath(upper).apply {
        op(lower, AndroidPath.Op.UNION)
    }
}

private fun performCalmIgnitionTick(
    view: View,
    isRise: Boolean,
    enabled: Boolean = true
) {
    if (!enabled) return
    try {
        val constant = when {
            isRise && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> HapticFeedbackConstants.CONFIRM
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1 -> HapticFeedbackConstants.TEXT_HANDLE_MOVE
            else -> HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(constant)
    } catch (_: Exception) {
    }
}
