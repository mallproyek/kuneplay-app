package com.kuneplay.app.ui.theme

import android.os.SystemClock
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Standardized High-Fidelity Physics & Motion System for Euthopiar v1.4.0.
 * GPU-only transforms (`graphicsLayer`), asymmetric enter/exit timing, interruptible springs,
 * origin-aware popovers, and strict `LocalReduceMotion` accessibility compliance.
 */
object EuthopiarMotionTokens {
    // 1. Tactile Press Feedback (Immediate finger contact, subtle natural bounce on lift)
    const val PressScaleCard = 0.97f
    const val PressScaleLarge = 0.96f
    const val PressScaleCompact = 0.94f
    val SpringPress = spring<Float>(
        dampingRatio = 0.76f,
        stiffness = 520f
    )

    // 2. Spatial Navigation & Screen Pushes (Organic screen travel with exit parallax)
    val SpringSpatial = spring<IntOffset>(
        dampingRatio = 0.82f,
        stiffness = 380f
    )
    val SpringLateralNavigation = spring<IntOffset>(
        dampingRatio = 0.96f,
        stiffness = 430f
    )
    const val ExitParallaxFraction = 0.22f // Outgoing parent drifts smoothly with depth parity

    // 3. Fluid Toggles & Stepper Snap (GPU progress 0f..1f + legacy Dp alias)
    val SpringToggleProgress = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 460f
    )
    val SpringToggleKnob = spring<Dp>(
        dampingRatio = 0.70f,
        stiffness = 420f
    )

    // 4. Dialog, Sheet & Popover Emergence (Bloom from origin, never scale(0))
    val SpringDialogScale = spring<Float>(
        dampingRatio = 0.82f,
        stiffness = 480f
    )
    val SpringLiquidDialogEnter = spring<Float>(
        dampingRatio = 0.80f,
        stiffness = 420f
    )
    const val DialogInitialScale = 0.94f
    const val LiquidDialogInitialScale = 0.90f
    const val PopoverInitialScale = 0.94f
    const val CardRevealInitialScale = 0.97f

    // 5. Expandable Content Accordions (Zero mechanical jerk at boundary)
    val SpringAccordion = spring<IntOffset>(
        dampingRatio = 0.82f,
        stiffness = 380f
    )
    val SpringAccordionSize = spring<IntSize>(
        dampingRatio = 0.82f,
        stiffness = 380f
    )

    // 6. Micro Interactions, Sheets & Snappy Sliders
    val SpringMicro = spring<Float>(
        dampingRatio = 0.75f,
        stiffness = 600f
    )
    val SpringSheet = spring<Float>(
        dampingRatio = 0.84f,
        stiffness = 460f
    )
    val SpringSnappy = spring<Float>(
        dampingRatio = 0.80f,
        stiffness = 500f
    )

    // 7. Floating Chrome Show / Hide & Liquid Tab Motion (velocity-preserving paired springs)
    val SpringNavbarEnter = spring<Float>(
        dampingRatio = 0.80f,
        stiffness = 310f,
        visibilityThreshold = 0.001f
    )
    val SpringNavbarExit = spring<Float>(
        dampingRatio = 0.94f,
        stiffness = 260f,
        visibilityThreshold = 0.001f
    )
    val SpringNavbarLiquidSlide = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 285f
    )

    // 7b. Header Appearance & Disappear Physics (calibrated separately for Frosted diffusion vs Liquid lens)
    val SpringHeaderFrostedEnter = spring<Float>(
        dampingRatio = 0.88f,
        stiffness = 380f,
        visibilityThreshold = 0.001f
    )
    val SpringHeaderFrostedExit = spring<Float>(
        dampingRatio = 0.96f,
        stiffness = 280f,
        visibilityThreshold = 0.001f
    )
    val SpringHeaderLiquidEnter = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = 290f,
        visibilityThreshold = 0.001f
    )
    val SpringHeaderLiquidExit = spring<Float>(
        dampingRatio = 0.94f,
        stiffness = 230f,
        visibilityThreshold = 0.001f
    )

    // 8. Interactive Liquid Glass Buttons (viscoelastic droplet swell, directional rubber-band pull & recoil)
    const val LiquidButtonSwellScalePill = 1.075f
    const val LiquidButtonSwellScaleCircle = 1.15f
    val SpringLiquidButtonPress = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = 340f
    )
    val SpringLiquidButtonRelease = spring<Float>(
        dampingRatio = 0.48f,
        stiffness = 225f
    )
    val SpringLiquidDragFollow = spring<Float>(
        dampingRatio = 0.84f,
        stiffness = 780f
    )
    val SpringLiquidElasticRecoil = spring<Float>(
        dampingRatio = 0.44f,
        stiffness = 220f
    )
    val SpringLiquidIllumination = spring<Float>(
        dampingRatio = 0.94f,
        stiffness = 1200f
    )
    val SpringLiquidGlowDecay = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = 260f
    )
}

object Motion {
    // Preserved test-contract durations
    const val DurationMicro = 120
    const val DurationStandard = 220
    const val DurationEmphasized = 360
    const val DurationSharedElement = 500
    const val DurationHero = 500

    // Asymmetric phase durations (crisp <=300ms controls & sheets)
    const val DurationSnap = 100
    const val DurationFast = 150
    const val DurationEnter = 220
    const val DurationExit = 150
    const val DurationPopoverEnter = 180
    const val DurationPopoverExit = 130
    const val DurationSheetEnter = 260
    const val DurationSheetExit = 180
    const val DurationStaggerStep = 36
    const val MaxStaggerIndex = 6

    val StandardEasing = FastOutSlowInEasing
    val EmphasizedDecelerateEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EaseOutQuint = CubicBezierEasing(0.23f, 1.0f, 0.32f, 1.0f)
    val DrawerCurve = CubicBezierEasing(0.32f, 0.72f, 0.0f, 1.0f)
}

val AppleDecelCurve = CubicBezierEasing(0.12f, 0.98f, 0.24f, 1.0f)
val HudExitEasing = CubicBezierEasing(0.40f, 0.0f, 1.0f, 1.0f)

/**
 * Ordered top-level navigation tabs for pair-specific transition choreography.
 */
enum class NavbarTabId(val index: Int) {
    HOME(0),
    SEARCH(1),
    LIBRARY(2),
    PROFILE(3)
}

/**
 * Resolves a Compose Navigation route string to its canonical [NavbarTabId], or `null` for non-tab routes.
 */
fun navbarTabIdForRoute(route: String?): NavbarTabId? {
    if (route == null) return null
    val base = route.substringBefore('?')
    return when (base) {
        "home" -> NavbarTabId.HOME
        "search" -> NavbarTabId.SEARCH
        "library" -> NavbarTabId.LIBRARY
        "profile", "settings" -> NavbarTabId.PROFILE
        else -> null
    }
}

/**
 * Spatial & depth choreography profile for a single directed `(from -> to)` tab shift.
 */
data class TabTransitionSpec(
    val enterOffsetXFraction: Float,
    val enterOffsetYFraction: Float,
    val enterInitialScale: Float,
    val enterDampingRatio: Float,
    val enterStiffness: Float,
    val enterFadeDurationMs: Int,
    val exitOffsetXFraction: Float,
    val exitOffsetYFraction: Float,
    val exitTargetScale: Float,
    val exitDampingRatio: Float,
    val exitStiffness: Float,
    val exitFadeDurationMs: Int
)

/**
 * Canonical navigation transition specs eliminating per-route duplicated animations in AppNavHost
 * and defining distinct high-fidelity spatial/depth choreography for all 12 directed navbar tab pairs.
 */
object EuthopiarNavTransitions {

    /**
     * Returns a bespoke [TabTransitionSpec] for each of the 12 ordered `(from != to)` navbar pairs
     * (and a crisp settle fallback if `from == to`), honoring spatial distance, destination weight,
     * and directionality.
     */
    fun tabTransitionFor(from: NavbarTabId, to: NavbarTabId): TabTransitionSpec = when (from to to) {
        // 1 & 2: Home <-> Search (Focused discovery lens emergence vs returning to flagship stage)
        NavbarTabId.HOME to NavbarTabId.SEARCH -> TabTransitionSpec(
            enterOffsetXFraction = 0.22f,
            enterOffsetYFraction = 0.014f,
            enterInitialScale = 0.955f,
            enterDampingRatio = 0.84f,
            enterStiffness = 420f,
            enterFadeDurationMs = 210,
            exitOffsetXFraction = -0.14f,
            exitOffsetYFraction = 0f,
            exitTargetScale = 0.94f,
            exitDampingRatio = 0.88f,
            exitStiffness = 380f,
            exitFadeDurationMs = 150
        )
        NavbarTabId.SEARCH to NavbarTabId.HOME -> TabTransitionSpec(
            enterOffsetXFraction = -0.18f,
            enterOffsetYFraction = 0f,
            enterInitialScale = 0.935f,
            enterDampingRatio = 0.84f,
            enterStiffness = 400f,
            enterFadeDurationMs = 230,
            exitOffsetXFraction = 0.24f,
            exitOffsetYFraction = 0.012f,
            exitTargetScale = 0.975f,
            exitDampingRatio = 0.90f,
            exitStiffness = 420f,
            exitFadeDurationMs = 145
        )

        // 3 & 4: Home <-> Library (Wide sweeping two-tab carousel glide across shelves)
        NavbarTabId.HOME to NavbarTabId.LIBRARY -> TabTransitionSpec(
            enterOffsetXFraction = 0.34f,
            enterOffsetYFraction = 0f,
            enterInitialScale = 0.97f,
            enterDampingRatio = 0.80f,
            enterStiffness = 350f,
            enterFadeDurationMs = 240,
            exitOffsetXFraction = -0.18f,
            exitOffsetYFraction = 0f,
            exitTargetScale = 0.955f,
            exitDampingRatio = 0.86f,
            exitStiffness = 350f,
            exitFadeDurationMs = 160
        )
        NavbarTabId.LIBRARY to NavbarTabId.HOME -> TabTransitionSpec(
            enterOffsetXFraction = -0.32f,
            enterOffsetYFraction = 0f,
            enterInitialScale = 0.955f,
            enterDampingRatio = 0.80f,
            enterStiffness = 350f,
            enterFadeDurationMs = 240,
            exitOffsetXFraction = 0.22f,
            exitOffsetYFraction = 0f,
            exitTargetScale = 0.965f,
            exitDampingRatio = 0.88f,
            exitStiffness = 360f,
            exitFadeDurationMs = 155
        )

        // 5 & 6: Home <-> Profile (Full-span horizon sweep with elevated deck lift)
        NavbarTabId.HOME to NavbarTabId.PROFILE -> TabTransitionSpec(
            enterOffsetXFraction = 0.40f,
            enterOffsetYFraction = 0.035f,
            enterInitialScale = 0.94f,
            enterDampingRatio = 0.82f,
            enterStiffness = 330f,
            enterFadeDurationMs = 250,
            exitOffsetXFraction = -0.20f,
            exitOffsetYFraction = -0.024f,
            exitTargetScale = 0.92f,
            exitDampingRatio = 0.88f,
            exitStiffness = 330f,
            exitFadeDurationMs = 165
        )
        NavbarTabId.PROFILE to NavbarTabId.HOME -> TabTransitionSpec(
            enterOffsetXFraction = -0.38f,
            enterOffsetYFraction = -0.028f,
            enterInitialScale = 0.92f,
            enterDampingRatio = 0.82f,
            enterStiffness = 340f,
            enterFadeDurationMs = 245,
            exitOffsetXFraction = 0.28f,
            exitOffsetYFraction = 0.032f,
            exitTargetScale = 0.955f,
            exitDampingRatio = 0.90f,
            exitStiffness = 350f,
            exitFadeDurationMs = 160
        )

        // 7 & 8: Search <-> Library (Brisk adjacent utility deck lateral hand-off)
        NavbarTabId.SEARCH to NavbarTabId.LIBRARY -> TabTransitionSpec(
            enterOffsetXFraction = 0.26f,
            enterOffsetYFraction = 0f,
            enterInitialScale = 0.985f,
            enterDampingRatio = 0.82f,
            enterStiffness = 440f,
            enterFadeDurationMs = 200,
            exitOffsetXFraction = -0.14f,
            exitOffsetYFraction = 0f,
            exitTargetScale = 0.98f,
            exitDampingRatio = 0.86f,
            exitStiffness = 440f,
            exitFadeDurationMs = 135
        )
        NavbarTabId.LIBRARY to NavbarTabId.SEARCH -> TabTransitionSpec(
            enterOffsetXFraction = -0.26f,
            enterOffsetYFraction = 0f,
            enterInitialScale = 0.985f,
            enterDampingRatio = 0.82f,
            enterStiffness = 440f,
            enterFadeDurationMs = 200,
            exitOffsetXFraction = 0.14f,
            exitOffsetYFraction = 0f,
            exitTargetScale = 0.98f,
            exitDampingRatio = 0.86f,
            exitStiffness = 440f,
            exitFadeDurationMs = 135
        )

        // 9 & 10: Search <-> Profile (Two-step diagonal depth shift between Query & Control Hub)
        NavbarTabId.SEARCH to NavbarTabId.PROFILE -> TabTransitionSpec(
            enterOffsetXFraction = 0.32f,
            enterOffsetYFraction = 0.022f,
            enterInitialScale = 0.96f,
            enterDampingRatio = 0.80f,
            enterStiffness = 360f,
            enterFadeDurationMs = 225,
            exitOffsetXFraction = -0.16f,
            exitOffsetYFraction = -0.012f,
            exitTargetScale = 0.95f,
            exitDampingRatio = 0.88f,
            exitStiffness = 360f,
            exitFadeDurationMs = 150
        )
        NavbarTabId.PROFILE to NavbarTabId.SEARCH -> TabTransitionSpec(
            enterOffsetXFraction = -0.32f,
            enterOffsetYFraction = -0.014f,
            enterInitialScale = 0.955f,
            enterDampingRatio = 0.80f,
            enterStiffness = 360f,
            enterFadeDurationMs = 220,
            exitOffsetXFraction = 0.18f,
            exitOffsetYFraction = 0.020f,
            exitTargetScale = 0.965f,
            exitDampingRatio = 0.88f,
            exitStiffness = 360f,
            exitFadeDurationMs = 145
        )

        // 11 & 12: Library <-> Profile (Anchored sheet push into Console vs shelf pull forward)
        NavbarTabId.LIBRARY to NavbarTabId.PROFILE -> TabTransitionSpec(
            enterOffsetXFraction = 0.20f,
            enterOffsetYFraction = 0.024f,
            enterInitialScale = 0.975f,
            enterDampingRatio = 0.84f,
            enterStiffness = 390f,
            enterFadeDurationMs = 210,
            exitOffsetXFraction = -0.12f,
            exitOffsetYFraction = 0f,
            exitTargetScale = 0.965f,
            exitDampingRatio = 0.88f,
            exitStiffness = 390f,
            exitFadeDurationMs = 145
        )
        NavbarTabId.PROFILE to NavbarTabId.LIBRARY -> TabTransitionSpec(
            enterOffsetXFraction = -0.20f,
            enterOffsetYFraction = 0f,
            enterInitialScale = 0.97f,
            enterDampingRatio = 0.84f,
            enterStiffness = 390f,
            enterFadeDurationMs = 210,
            exitOffsetXFraction = 0.14f,
            exitOffsetYFraction = 0.022f,
            exitTargetScale = 0.97f,
            exitDampingRatio = 0.88f,
            exitStiffness = 390f,
            exitFadeDurationMs = 145
        )

        else -> TabTransitionSpec(
            enterOffsetXFraction = 0f,
            enterOffsetYFraction = 0f,
            enterInitialScale = 0.985f,
            enterDampingRatio = 0.86f,
            enterStiffness = 440f,
            enterFadeDurationMs = 180,
            exitOffsetXFraction = 0f,
            exitOffsetYFraction = 0f,
            exitTargetScale = 0.985f,
            exitDampingRatio = 0.90f,
            exitStiffness = 440f,
            exitFadeDurationMs = 140
        )
    }

    fun isLateralChildRoute(route: String?): Boolean {
        val base = route?.substringBefore('?') ?: return false
        return base.startsWith("settings/") || base.startsWith("details")
    }

    fun tabEnter(
        fromRoute: String?,
        toRoute: String?,
        reduceMotion: Boolean,
        isLiquidGlass: Boolean = false,
        isRtl: Boolean = false
    ): EnterTransition {
        val fromTab = navbarTabIdForRoute(fromRoute)
        val toTab = navbarTabIdForRoute(toRoute)
        if (fromTab == null && toTab != null && isLateralChildRoute(fromRoute)) {
            return lateralPopEnter(reduceMotion, isRtl = isRtl)
        }
        if (fromTab == null || toTab == null) return fadeThroughEnter(reduceMotion)
        if (reduceMotion) return fadeIn(snap())

        val spec = tabTransitionFor(fromTab, toTab)
        val rtlSign = if (isRtl) -1f else 1f
        val damping = if (isLiquidGlass) (spec.enterDampingRatio * 0.93f).coerceAtLeast(0.72f) else spec.enterDampingRatio
        val intOffsetSpec = spring<IntOffset>(dampingRatio = damping, stiffness = spec.enterStiffness)
        val scaleSpec = spring<Float>(dampingRatio = damping, stiffness = spec.enterStiffness)

        var transition = fadeIn(tween(spec.enterFadeDurationMs, easing = Motion.EaseOutQuint))
        if (spec.enterOffsetXFraction != 0f) {
            transition += slideInHorizontally(animationSpec = intOffsetSpec) { w ->
                (w * spec.enterOffsetXFraction * rtlSign).toInt()
            }
        }
        if (spec.enterOffsetYFraction != 0f) {
            transition += slideInVertically(animationSpec = intOffsetSpec) { h ->
                (h * spec.enterOffsetYFraction).toInt()
            }
        }
        if (spec.enterInitialScale < 0.999f) {
            transition += scaleIn(
                initialScale = spec.enterInitialScale,
                animationSpec = scaleSpec
            )
        }
        return transition
    }

    fun tabExit(
        fromRoute: String?,
        toRoute: String?,
        reduceMotion: Boolean,
        isLiquidGlass: Boolean = false,
        isRtl: Boolean = false
    ): ExitTransition {
        val fromTab = navbarTabIdForRoute(fromRoute)
        val toTab = navbarTabIdForRoute(toRoute)
        if (fromTab != null && toTab == null && isLateralChildRoute(toRoute)) {
            return lateralPushExit(reduceMotion, isRtl = isRtl)
        }
        if (fromTab == null || toTab == null) return fadeThroughExit(reduceMotion)
        if (reduceMotion) return fadeOut(snap())

        val spec = tabTransitionFor(fromTab, toTab)
        val rtlSign = if (isRtl) -1f else 1f
        val damping = if (isLiquidGlass) (spec.exitDampingRatio * 0.95f).coerceAtLeast(0.76f) else spec.exitDampingRatio
        val intOffsetSpec = spring<IntOffset>(dampingRatio = damping, stiffness = spec.exitStiffness)
        val scaleSpec = spring<Float>(dampingRatio = damping, stiffness = spec.exitStiffness)

        var transition = fadeOut(tween(spec.exitFadeDurationMs, easing = Motion.EaseOutQuint))
        if (spec.exitOffsetXFraction != 0f) {
            transition += slideOutHorizontally(animationSpec = intOffsetSpec) { w ->
                (w * spec.exitOffsetXFraction * rtlSign).toInt()
            }
        }
        if (spec.exitOffsetYFraction != 0f) {
            transition += slideOutVertically(animationSpec = intOffsetSpec) { h ->
                (h * spec.exitOffsetYFraction).toInt()
            }
        }
        if (spec.exitTargetScale < 0.999f) {
            transition += scaleOut(
                targetScale = spec.exitTargetScale,
                animationSpec = scaleSpec
            )
        }
        return transition
    }

    fun lateralPushEnter(reduceMotion: Boolean, isRtl: Boolean = false): EnterTransition =
        if (reduceMotion) fadeIn(snap())
        else slideInHorizontally(
            animationSpec = EuthopiarMotionTokens.SpringLateralNavigation,
            initialOffsetX = { fullWidth -> if (isRtl) -fullWidth else fullWidth }
        ) + fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint), initialAlpha = 0.92f)

    fun lateralPushExit(reduceMotion: Boolean, isRtl: Boolean = false): ExitTransition =
        if (reduceMotion) fadeOut(snap())
        else slideOutHorizontally(
            animationSpec = EuthopiarMotionTokens.SpringLateralNavigation,
            targetOffsetX = { fullWidth ->
                val parallax = (fullWidth * EuthopiarMotionTokens.ExitParallaxFraction).toInt()
                if (isRtl) parallax else -parallax
            }
        ) + fadeOut(tween(240, easing = Motion.EaseOutQuint), targetAlpha = 0.30f)

    fun lateralPopEnter(reduceMotion: Boolean, isRtl: Boolean = false): EnterTransition =
        if (reduceMotion) fadeIn(snap())
        else slideInHorizontally(
            animationSpec = EuthopiarMotionTokens.SpringLateralNavigation,
            initialOffsetX = { fullWidth ->
                val parallax = (fullWidth * EuthopiarMotionTokens.ExitParallaxFraction).toInt()
                if (isRtl) parallax else -parallax
            }
        ) + fadeIn(tween(240, easing = Motion.EaseOutQuint), initialAlpha = 0.30f)

    fun lateralPopExit(reduceMotion: Boolean, isRtl: Boolean = false): ExitTransition =
        if (reduceMotion) fadeOut(snap())
        else slideOutHorizontally(
            animationSpec = EuthopiarMotionTokens.SpringLateralNavigation,
            targetOffsetX = { fullWidth -> if (isRtl) -fullWidth else fullWidth }
        ) + fadeOut(tween(210, delayMillis = 30, easing = Motion.EaseOutQuint))

    fun fadeThroughEnter(reduceMotion: Boolean): EnterTransition =
        if (reduceMotion) fadeIn(snap())
        else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
            scaleIn(
                initialScale = 0.98f,
                animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)
            )

    fun fadeThroughExit(reduceMotion: Boolean): ExitTransition =
        if (reduceMotion) fadeOut(snap())
        else fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint)) +
            scaleOut(
                targetScale = 0.98f,
                animationSpec = tween(Motion.DurationExit, easing = Motion.EaseOutQuint)
            )
}

/**
 * Animates a GPU-ready 0f..1f toggle knob progress respecting [LocalReduceMotion].
 */
@Composable
fun rememberGpuToggleProgress(checked: Boolean): State<Float> {
    val reduceMotion = LocalReduceMotion.current
    return animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringToggleProgress,
        label = "gpuToggleProgress"
    )
}

/**
 * GPU-only one-shot staggered entrance (`alpha` + `translationY` + subtle `0.97f -> 1f` scale).
 * Tracks animated [key] entries in [revealedKeys] so scrolling backward in Lazy containers
 * never re-flashes already visible content. Always honors [LocalReduceMotion].
 */
fun Modifier.gpuStaggeredEntrance(
    key: Any,
    index: Int,
    revealedKeys: MutableSet<Any>? = null,
    translateY: Dp = 12.dp
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val startOffsetPx = with(density) { translateY.toPx() }
    val alreadyRevealed = revealedKeys?.contains(key) == true

    if (reduceMotion || alreadyRevealed) {
        LaunchedEffect(key) { revealedKeys?.add(key) }
        return@composed this
    }

    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        val clampedIndex = index.coerceIn(0, Motion.MaxStaggerIndex)
        if (clampedIndex > 0) {
            delay((clampedIndex * Motion.DurationStaggerStep).toLong())
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = Motion.DurationEnter,
                easing = Motion.EaseOutQuint
            )
        )
        revealedKeys?.add(key)
    }

    graphicsLayer {
        val t = progress.value
        alpha = t
        val inv = 1f - t
        translationY = inv * startOffsetPx
        val s = EuthopiarMotionTokens.CardRevealInitialScale + (1f - EuthopiarMotionTokens.CardRevealInitialScale) * t
        scaleX = s
        scaleY = s
    }
}

/**
 * Origin-aware popover reveal modifier (`0.94f -> 1f` + `alpha`) rendered strictly on GPU layers.
 */
fun Modifier.originPopoverReveal(
    visible: Boolean,
    pivotFractionX: Float = 0.5f,
    pivotFractionY: Float = 0f
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val progress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            visible -> EuthopiarMotionTokens.SpringDialogScale
            else -> tween(Motion.DurationPopoverExit, easing = Motion.EaseOutQuint)
        },
        label = "originPopoverReveal"
    )
    graphicsLayer {
        transformOrigin = TransformOrigin(pivotFractionX, pivotFractionY)
        alpha = progress.coerceIn(0f, 1f)
        val scale = if (reduceMotion) 1f else {
            EuthopiarMotionTokens.PopoverInitialScale +
                (1f - EuthopiarMotionTokens.PopoverInitialScale) * progress
        }
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Tactile spring press scale with asymmetric physics (damped squeeze on press, lively overshoot on release).
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = EuthopiarMotionTokens.PressScaleLarge
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) pressedScale else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "pressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

val LocalReduceMotion = compositionLocalOf { false }
val LocalAmoledMode = compositionLocalOf { true }
val LocalUiBlurEnabled = compositionLocalOf { true }
val LocalHapticFeedbackEnabled = compositionLocalOf { true }

/**
 * Standard pressable modifier for consumer-grade streaming UI (recoil scale 0.96, alpha 1.0, tuned spring, haptics).
 * Exposes proper accessibility click semantics and Role.Button by default.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pressable(
    enabled: Boolean = true,
    scaleDown: Float = EuthopiarMotionTokens.PressScaleLarge,
    pressedAlpha: Float = 1.0f,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    interactionSource: MutableInteractionSource? = null,
    debounceIntervalMs: Long = 300L,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    var isPressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reduceMotion) scaleDown else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "pressScale"
    )

    val alpha by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reduceMotion) pressedAlpha else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "pressAlpha"
    )

    val actualInteractionSource = interactionSource ?: remember { MutableInteractionSource() }

    val lastClickTime = remember { longArrayOf(-100000L) }
    val debouncedOnClick = remember(onClick, debounceIntervalMs) {
        {
            val now = SystemClock.elapsedRealtime()
            if (debounceIntervalMs <= 0L || now - lastClickTime[0] >= debounceIntervalMs) {
                lastClickTime[0] = now
                onClick()
            }
        }
    }

    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = actualInteractionSource,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onLongClick = onLongClick,
            onClick = debouncedOnClick
        )
    } else {
        Modifier.clickable(
            interactionSource = actualInteractionSource,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onClick = debouncedOnClick
        )
    }

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }
        .then(clickModifier)
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                try {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                } catch (_: Throwable) {}
                waitForUpOrCancellation()
                isPressed = false
            }
        }
}

/**
 * Tactile spring physics dedicated specifically to the Primary Play button.
 * Authentic 0.96f squeeze, release spring overshoot, graphicsLayer transform, and Confirm haptic.
 * Exposes proper accessibility click semantics and Role.Button by default.
 */
fun Modifier.playButtonSpringPress(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    debounceIntervalMs: Long = 300L,
    onClick: () -> Unit
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    var isPressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !reduceMotion) EuthopiarMotionTokens.PressScaleLarge else 1f,
        animationSpec = when {
            reduceMotion -> snap()
            isPressed -> spring(dampingRatio = 0.78f, stiffness = 600f)
            else -> EuthopiarMotionTokens.SpringPress
        },
        label = "playSpring"
    )

    val lastClickTime = remember { longArrayOf(-100000L) }
    val debouncedOnClick = remember(onClick, debounceIntervalMs) {
        {
            val now = SystemClock.elapsedRealtime()
            if (debounceIntervalMs <= 0L || now - lastClickTime[0] >= debounceIntervalMs) {
                lastClickTime[0] = now
                onClick()
            }
        }
    }

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onClick = debouncedOnClick
        )
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                try {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                } catch (_: Throwable) {}
                waitForUpOrCancellation()
                isPressed = false
            }
        }
}
