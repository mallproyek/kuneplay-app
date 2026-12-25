package com.kuneplay.app.ui.theme

import android.content.Context
import android.graphics.BlurMaskFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kuneplay.app.data.preferences.GlassStyle
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.tanh

/**
 * Stable snapshot-backed state holder for the active overhead key-light direction in Apple Liquid Glass.
 * Read exclusively inside draw phases so handheld tilt updates never trigger UI recompositions.
 */
@Stable
class LiquidLightState(
    initialDirection: Offset = Offset(
        EuthopiarLiquidGlassTokens.KeyLightDirX,
        EuthopiarLiquidGlassTokens.KeyLightDirY
    )
) {
    var direction: Offset by mutableStateOf(initialDirection)
        internal set
}

val LocalLiquidLightState = staticCompositionLocalOf { LiquidLightState() }

/**
 * Subscribes safely to device gravity/accelerometer tilt when Liquid Glass is active so perimeter
 * catchlights subtly shift as the user tilts their phone without triggering recompositions.
 * Caps updates to ~30 Hz and gracefully falls back when sensors are unavailable or disabled.
 */
@Composable
fun rememberLiquidTiltLightState(enabled: Boolean): LiquidLightState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val defaultDir = remember {
        Offset(EuthopiarLiquidGlassTokens.KeyLightDirX, EuthopiarLiquidGlassTokens.KeyLightDirY)
    }
    val lightState = remember { LiquidLightState(defaultDir) }

    DisposableEffect(context, lifecycleOwner, enabled, defaultDir) {
        if (!enabled) {
            lightState.direction = defaultDir
            return@DisposableEffect onDispose {}
        }

        val sensorManager = runCatching {
            context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        }.getOrNull()
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose {}
        }

        var filteredRoll = 0f
        var filteredPitch = 0f
        var lastEmitted = defaultDir
        var lastEmitMs = 0L
        var isRegistered = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val values = event?.values ?: return
                if (values.size < 3) return
                val nowMs = SystemClock.elapsedRealtime()
                if (nowMs - lastEmitMs < 33L) return

                val gx = values[0]
                val gy = values[1]
                val gz = values[2].let { if (abs(it) < 0.25f) 0.25f else it }
                val rawRoll = atan2(gx, abs(gz))
                val rawPitch = atan2(gy, abs(gz))
                filteredRoll += (rawRoll - filteredRoll) * 0.14f
                filteredPitch += (rawPitch - filteredPitch) * 0.14f

                val next = EuthopiarLiquidGlassTokens.computeTiltedLightDirection(filteredRoll, filteredPitch)
                if (abs(next.x - lastEmitted.x) > 0.020f || abs(next.y - lastEmitted.y) > 0.020f) {
                    lastEmitted = next
                    lastEmitMs = nowMs
                    lightState.direction = next
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun registerSensor() {
            if (!isRegistered) {
                isRegistered = runCatching {
                    sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                }.getOrDefault(false)
            }
        }

        fun unregisterSensor() {
            if (isRegistered) {
                isRegistered = false
                runCatching { sensorManager.unregisterListener(listener) }
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> registerSensor()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregisterSensor()
                else -> Unit
            }
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            registerSensor()
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregisterSensor()
            lightState.direction = defaultDir
        }
    }

    return lightState
}

/**
 * Immutable GPU transform output computed by [LiquidDropletPhysics] for viscoelastic Liquid Glass buttons.
 */
@Immutable
data class LiquidDropletTransform(
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
    val rotationX: Float,
    val rotationY: Float,
    val pivotX: Float,
    val pivotY: Float
)

/**
 * Pure physics model for Apple iOS 26 viscoelastic Liquid Glass droplet deformation:
 * - Hyperbolic tangent rubber-band resistance for directional finger pull
 * - Volume-preserving anisotropic squash & stretch (stretching along pull axis thins orthogonal axis)
 * - Subtle 3D optical lens tilt toward touch contact and drag momentum
 * - Surface-tension pivot lag opposite the pull direction so the leading edge stretches toward the finger
 */
object LiquidDropletPhysics {
    const val MaxDirectionalStretch: Float = 0.115f
    const val OrthogonalSquashRatio: Float = 0.42f
    const val MaxOffCenterEdgeStretch: Float = 0.028f
    const val MaxTiltDegrees: Float = 6.2f

    /**
     * Smooth asymptotic rubber-band resistance (`maxPull * tanh(delta / maxPull)`):
     * tracks 1:1 near zero and stiffens organically like droplet surface tension as drag grows.
     */
    fun rubberBand(deltaPx: Float, maxPullPx: Float): Float {
        if (maxPullPx <= 0f) return 0f
        return maxPullPx * tanh((deltaPx / maxPullPx).toDouble()).toFloat()
    }

    /**
     * Normalizes a raw finger drag delta into `[-1f, 1f]` per axis through hyperbolic rubber-banding.
     */
    fun normalizeDragPull(deltaPx: Offset, maxPullPx: Float): Offset {
        if (maxPullPx <= 0f) return Offset.Zero
        return Offset(
            x = tanh((deltaPx.x / maxPullPx).toDouble()).toFloat(),
            y = tanh((deltaPx.y / maxPullPx).toDouble()).toFloat()
        )
    }

    /**
     * Evaluates anisotropic scale, directional translation, 3D tilt, and surface-tension pivot.
     */
    fun computeTransform(
        pressProgress: Float,
        pullNormalized: Offset,
        touchNormalized: Offset,
        baseSwell: Float,
        maxTranslatePx: Float
    ): LiquidDropletTransform {
        val touchDx = (touchNormalized.x - 0.5f).coerceIn(-0.5f, 0.5f)
        val touchDy = (touchNormalized.y - 0.5f).coerceIn(-0.5f, 0.5f)
        val pressClamped = pressProgress.coerceIn(0f, 1.2f)
        val swell = 1f + (baseSwell - 1f) * pressProgress

        val pullX = pullNormalized.x.coerceIn(-1.35f, 1.35f)
        val pullY = pullNormalized.y.coerceIn(-1.35f, 1.35f)
        val absX = abs(pullX)
        val absY = abs(pullY)

        // Volume-preserving anisotropic stretch: elongation along drag axis subtly thins orthogonal axis
        val stretchX = (MaxDirectionalStretch * absX) -
            (MaxDirectionalStretch * OrthogonalSquashRatio * absY) +
            (MaxOffCenterEdgeStretch * abs(touchDx) * pressClamped) -
            (MaxOffCenterEdgeStretch * OrthogonalSquashRatio * abs(touchDy) * pressClamped)
        val stretchY = (MaxDirectionalStretch * absY) -
            (MaxDirectionalStretch * OrthogonalSquashRatio * absX) +
            (MaxOffCenterEdgeStretch * abs(touchDy) * pressClamped) -
            (MaxOffCenterEdgeStretch * OrthogonalSquashRatio * abs(touchDx) * pressClamped)

        val scaleX = (swell * (1f + stretchX)).coerceIn(0.88f, 1.32f)
        val scaleY = (swell * (1f + stretchY)).coerceIn(0.88f, 1.32f)

        val translationX = (pullX * maxTranslatePx) + (touchDx * maxTranslatePx * 0.28f * pressClamped)
        val translationY = (pullY * maxTranslatePx) + (touchDy * maxTranslatePx * 0.28f * pressClamped)

        // 3D lens tilt: right pull/contact tips +Y; downward pull/contact tips -X
        val rotationY = ((touchDx * 5.0f * pressClamped) + (pullX * 4.5f)).coerceIn(-MaxTiltDegrees, MaxTiltDegrees)
        val rotationX = -((touchDy * 5.0f * pressClamped) + (pullY * 4.5f)).coerceIn(-MaxTiltDegrees, MaxTiltDegrees)

        // Trailing-edge surface tension anchor: pivot shifts slightly opposite drag pull
        val pivotX = (0.5f - pullX * 0.26f + touchDx * 0.18f * pressClamped).coerceIn(0.18f, 0.82f)
        val pivotY = (0.5f - pullY * 0.26f + touchDy * 0.18f * pressClamped).coerceIn(0.18f, 0.82f)

        return LiquidDropletTransform(
            scaleX = scaleX,
            scaleY = scaleY,
            translationX = translationX,
            translationY = translationY,
            rotationX = rotationX,
            rotationY = rotationY,
            pivotX = pivotX,
            pivotY = pivotY
        )
    }
}

/**
 * Coordinates interactive Liquid Glass / Apple Frosted button touch optics & directional pull state:
 * - [touchNormalized]: live finger contact `[0..1, 0..1]` for radial highlight bloom
 * - [pullNormalized]: rubber-banded directional finger pull `[-1..1, -1..1]` driving viscoelastic stretch
 * - [springPullNormalized]: spring-smoothed live pull vector (with elastic recoil) read inside draw phase
 */
@Stable
class LiquidPressState internal constructor() {
    var isPressed by mutableStateOf(false)
        internal set

    var touchNormalized by mutableStateOf(Offset(0.5f, 0.5f))
        internal set

    var pullNormalized by mutableStateOf(Offset.Zero)
        internal set

    var springPullNormalized by mutableStateOf(Offset.Zero)
        internal set

    internal fun onPressStart(normalizedOffset: Offset) {
        touchNormalized = normalizedOffset
        pullNormalized = Offset.Zero
        isPressed = true
    }

    internal fun onTouchMove(normalizedOffset: Offset, dragPullNormalized: Offset = Offset.Zero) {
        touchNormalized = normalizedOffset
        pullNormalized = dragPullNormalized
    }

    internal fun onPressEnd() {
        isPressed = false
        pullNormalized = Offset.Zero
    }
}

@Composable
fun rememberLiquidPressState(): LiquidPressState {
    return remember { LiquidPressState() }
}

/**
 * Animates interactive press shine with fast finger-contact bloom ([SpringLiquidIllumination])
 * and lush optical glow decay on release ([SpringLiquidGlowDecay]) synced to the elastic release bounce.
 */
@Composable
fun animateLiquidPressProgress(
    isPressed: Boolean,
    enabled: Boolean = true
): Float {
    val reduceMotion = LocalReduceMotion.current
    val active = isPressed && enabled
    val progress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            active -> EuthopiarMotionTokens.SpringLiquidIllumination
            else -> EuthopiarMotionTokens.SpringLiquidGlowDecay
        },
        label = "liquidButtonPressProgress"
    )
    return progress
}

/**
 * Material-aware press modifier that strictly separates Liquid Glass and Frosted Glass interaction physics:
 * - [GlassStyle.LIQUID]: Elastic droplet swell + finger-tracked drag pull + luminous radial press shine.
 * - [GlassStyle.FROSTED]: Calm, matte tactile press-in (`scaleDown`) without elastic swell.
 */
fun Modifier.adaptiveGlassPressable(
    pressState: LiquidPressState? = null,
    enabled: Boolean = true,
    liquidSwellScale: Float = EuthopiarMotionTokens.LiquidButtonSwellScalePill,
    frostedScaleDown: Float = EuthopiarMotionTokens.PressScaleLarge,
    pressedAlpha: Float = 1.0f,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    interactionSource: MutableInteractionSource? = null,
    debounceIntervalMs: Long = 300L,
    onClick: () -> Unit
): Modifier = composed {
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    if (isLiquidGlass) {
        val activePressState = pressState ?: rememberLiquidPressState()
        this.liquidGlassPressable(
            pressState = activePressState,
            enabled = enabled,
            swellScale = liquidSwellScale,
            pressedAlpha = pressedAlpha,
            role = role,
            onClickLabel = onClickLabel,
            interactionSource = interactionSource,
            debounceIntervalMs = debounceIntervalMs,
            onClick = onClick
        )
    } else {
        this.pressable(
            enabled = enabled,
            scaleDown = frostedScaleDown,
            pressedAlpha = pressedAlpha,
            interactionSource = interactionSource,
            role = role,
            onClickLabel = onClickLabel,
            debounceIntervalMs = debounceIntervalMs,
            onClick = onClick
        )
    }
}

/**
 * Viscoelastic Apple iOS/iPadOS 26 interactive Liquid Glass droplet press modifier:
 * - On touch down: swells organically (`1.075x` pills / `1.15x` circles) and tips subtly toward contact
 * - On directional finger drag: stretches anisotropically along pull axis while thinning orthogonally
 *   (volume-preserving surface tension) with hyperbolic rubber-band resistance
 * - On release: snaps back with coupled 2D underdamped liquid recoil ([SpringLiquidElasticRecoil])
 * - Drives finger-tracked radial shine & leading-edge caustic flow via [LiquidPressState]
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.liquidGlassPressable(
    pressState: LiquidPressState,
    enabled: Boolean = true,
    swellScale: Float = EuthopiarMotionTokens.LiquidButtonSwellScalePill,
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

    val pressFloat by animateFloatAsState(
        targetValue = if (pressState.isPressed && enabled && !reduceMotion) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            pressState.isPressed -> EuthopiarMotionTokens.SpringLiquidButtonPress
            else -> EuthopiarMotionTokens.SpringLiquidButtonRelease
        },
        label = "liquidButtonSwellScale"
    )

    val pullXAnim = remember(pressState) { Animatable(0f) }
    val pullYAnim = remember(pressState) { Animatable(0f) }

    LaunchedEffect(pressState.isPressed, pressState.pullNormalized, enabled, reduceMotion) {
        if (reduceMotion || !enabled) {
            pullXAnim.snapTo(0f)
            pullYAnim.snapTo(0f)
            pressState.springPullNormalized = Offset.Zero
            return@LaunchedEffect
        }
        val target = if (pressState.isPressed) pressState.pullNormalized else Offset.Zero
        val spec = if (pressState.isPressed) {
            EuthopiarMotionTokens.SpringLiquidDragFollow
        } else {
            EuthopiarMotionTokens.SpringLiquidElasticRecoil
        }
        launch(start = CoroutineStart.UNDISPATCHED) {
            pullXAnim.animateTo(target.x, animationSpec = spec) {
                pressState.springPullNormalized = Offset(value, pullYAnim.value)
            }
        }
        launch(start = CoroutineStart.UNDISPATCHED) {
            pullYAnim.animateTo(target.y, animationSpec = spec) {
                pressState.springPullNormalized = Offset(pullXAnim.value, value)
            }
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (pressState.isPressed && enabled) pressedAlpha else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringLiquidGlowDecay,
        label = "liquidButtonAlpha"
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

    val isActivePhysics by remember(pressState) {
        derivedStateOf { pressState.isPressed || pressFloat > 0.003f }
    }

    this
        .zIndex(if (isActivePhysics) 12f else 0f)
        .graphicsLayer {
            clip = false
            if (!reduceMotion) {
                val transform = LiquidDropletPhysics.computeTransform(
                    pressProgress = pressFloat,
                    pullNormalized = Offset(pullXAnim.value, pullYAnim.value),
                    touchNormalized = pressState.touchNormalized,
                    baseSwell = swellScale,
                    maxTranslatePx = 8.dp.toPx()
                )
                scaleX = transform.scaleX
                scaleY = transform.scaleY
                translationX = transform.translationX
                translationY = transform.translationY
                rotationX = transform.rotationX
                rotationY = transform.rotationY
                cameraDistance = 12f * density
                transformOrigin = TransformOrigin(
                    pivotFractionX = transform.pivotX,
                    pivotFractionY = transform.pivotY
                )
            }
            this.alpha = alpha
        }
        .then(
            if (onLongClick != null) {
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
        )
        .pointerInput(enabled, pressState) {
            if (!enabled) return@pointerInput
            val exitSlopPx = 42.dp.toPx()
            val rubberBandRadiusPx = 28.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.coerceAtLeast(1).toFloat()
                val h = size.height.coerceAtLeast(1).toFloat()
                val downPos = down.position
                pressState.onPressStart(
                    Offset(
                        x = (downPos.x / w).coerceIn(0f, 1f),
                        y = (downPos.y / h).coerceIn(0f, 1f)
                    )
                )
                try {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                } catch (_: Throwable) {
                }

                try {
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Final)
                        val active = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!active.pressed) break
                        if (active.positionChanged() && active.isConsumed) break
                        val px = active.position.x
                        val py = active.position.y
                        val dragDelta = active.position - downPos
                        if (px < -exitSlopPx || px > w + exitSlopPx ||
                            py < -exitSlopPx || py > h + exitSlopPx ||
                            hypot(dragDelta.x.toDouble(), dragDelta.y.toDouble()) > exitSlopPx * 1.45
                        ) {
                            break
                        }
                        val normalizedPull = LiquidDropletPhysics.normalizeDragPull(
                            deltaPx = dragDelta,
                            maxPullPx = rubberBandRadiusPx
                        )
                        pressState.onTouchMove(
                            normalizedOffset = Offset(
                                x = (px / w).coerceIn(0f, 1f),
                                y = (py / h).coerceIn(0f, 1f)
                            ),
                            dragPullNormalized = normalizedPull
                        )
                    }
                } finally {
                    pressState.onPressEnd()
                }
            }
        }
}

/**
 * Draws zero-allocation Gaussian ambient + contact optical shadows beneath floating glass pills, bars,
 * and modal dialogs. Uses a persistent [Modifier.Node] with cached [BlurMaskFilter] masks so press and
 * dialog spring animations allocate zero native objects per frame.
 */
fun Modifier.glassElevationShadow(
    cornerRadius: Dp = EuthopiarRadii.pill,
    elevationAlpha: Float = 0.22f,
    pressProgress: Float = 0f,
    ambientBlur: Dp = 12.dp,
    ambientDrop: Dp = 5.dp,
    contactBlur: Dp = 3.5.dp,
    contactDrop: Dp = 1.5.dp
): Modifier = this then GlassElevationShadowElement(
    cornerRadius = cornerRadius,
    elevationAlpha = elevationAlpha,
    pressProgress = pressProgress,
    ambientBlur = ambientBlur,
    ambientDrop = ambientDrop,
    contactBlur = contactBlur,
    contactDrop = contactDrop
)

private data class GlassElevationShadowElement(
    val cornerRadius: Dp,
    val elevationAlpha: Float,
    val pressProgress: Float,
    val ambientBlur: Dp,
    val ambientDrop: Dp,
    val contactBlur: Dp,
    val contactDrop: Dp
) : ModifierNodeElement<GlassElevationShadowNode>() {
    override fun create(): GlassElevationShadowNode = GlassElevationShadowNode(
        cornerRadius = cornerRadius,
        elevationAlpha = elevationAlpha,
        pressProgress = pressProgress,
        ambientBlur = ambientBlur,
        ambientDrop = ambientDrop,
        contactBlur = contactBlur,
        contactDrop = contactDrop
    )

    override fun update(node: GlassElevationShadowNode) {
        node.updateParams(
            cornerRadius = cornerRadius,
            elevationAlpha = elevationAlpha,
            pressProgress = pressProgress,
            ambientBlur = ambientBlur,
            ambientDrop = ambientDrop,
            contactBlur = contactBlur,
            contactDrop = contactDrop
        )
    }
}

private class GlassElevationShadowNode(
    private var cornerRadius: Dp,
    private var elevationAlpha: Float,
    private var pressProgress: Float,
    private var ambientBlur: Dp,
    private var ambientDrop: Dp,
    private var contactBlur: Dp,
    private var contactDrop: Dp
) : Modifier.Node(), DrawModifierNode {

    private val ambientPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val contactPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private var cachedAmbientBlurPx = -1f
    private var cachedContactBlurPx = -1f

    override fun onAttach() {
        cachedAmbientBlurPx = -1f
        cachedContactBlurPx = -1f
    }

    fun updateParams(
        cornerRadius: Dp,
        elevationAlpha: Float,
        pressProgress: Float,
        ambientBlur: Dp,
        ambientDrop: Dp,
        contactBlur: Dp,
        contactDrop: Dp
    ) {
        if (this.cornerRadius == cornerRadius &&
            this.elevationAlpha == elevationAlpha &&
            this.pressProgress == pressProgress &&
            this.ambientBlur == ambientBlur &&
            this.ambientDrop == ambientDrop &&
            this.contactBlur == contactBlur &&
            this.contactDrop == contactDrop
        ) {
            return
        }
        this.cornerRadius = cornerRadius
        this.elevationAlpha = elevationAlpha
        this.pressProgress = pressProgress
        this.ambientBlur = ambientBlur
        this.ambientDrop = ambientDrop
        this.contactBlur = contactBlur
        this.contactDrop = contactDrop
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val w = size.width
        val h = size.height
        if (w >= 2f && h >= 2f && elevationAlpha > 0.002f) {
            val t = pressProgress.coerceIn(0f, 1f)
            val rPx = cornerRadius.toPx().coerceAtMost(h * 0.5f)
            val aBlurPx = ambientBlur.toPx().coerceAtLeast(1f)
            val cBlurPx = contactBlur.toPx().coerceAtLeast(1f)
            if (cachedAmbientBlurPx != aBlurPx) {
                cachedAmbientBlurPx = aBlurPx
                ambientPaint.maskFilter = BlurMaskFilter(aBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
            if (cachedContactBlurPx != cBlurPx) {
                cachedContactBlurPx = cBlurPx
                contactPaint.maskFilter = BlurMaskFilter(cBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
            val spreadPx = 1.8.dp.toPx() * t
            val aDropPx = ambientDrop.toPx() + 2.dp.toPx() * t
            val cDropPx = contactDrop.toPx() + 0.6.dp.toPx() * t
            ambientPaint.color = Color.Black.copy(
                alpha = (elevationAlpha * (1f + 0.35f * t)).coerceIn(0f, 0.48f)
            ).toArgb()
            contactPaint.color = Color.Black.copy(
                alpha = (elevationAlpha * 0.72f).coerceIn(0f, 0.36f)
            ).toArgb()

            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.drawRoundRect(-spreadPx, aDropPx, w + spreadPx, h + aDropPx + spreadPx, rPx, rPx, ambientPaint)
                native.drawRoundRect(-spreadPx * 0.4f, cDropPx, w + spreadPx * 0.4f, h + cDropPx + spreadPx * 0.4f, rPx, rPx, contactPaint)
            }
        }
        drawContent()
    }
}

private fun buildDualCausticRimBrush(
    widthPx: Float,
    heightPx: Float,
    topLeftAlpha: Float,
    sideAlpha: Float,
    bottomRightAlpha: Float,
    lightDir: Offset = Offset(EuthopiarLiquidGlassTokens.KeyLightDirX, EuthopiarLiquidGlassTokens.KeyLightDirY)
): Brush {
    val cx = widthPx * 0.5f
    val cy = heightPx * 0.5f
    val halfSpanX = widthPx * 0.5f
    val halfSpanY = heightPx * 0.5f
    val start = Offset(cx + lightDir.x * halfSpanX, cy + lightDir.y * halfSpanY)
    val end = Offset(cx - lightDir.x * halfSpanX, cy - lightDir.y * halfSpanY)
    return Brush.linearGradient(
        0.0f to Color.White.copy(alpha = topLeftAlpha),
        0.26f to Color.White.copy(alpha = sideAlpha),
        0.50f to Color.White.copy(alpha = (sideAlpha * 0.72f).coerceAtLeast(0.06f)),
        0.76f to Color.White.copy(alpha = sideAlpha),
        1.0f to Color.White.copy(alpha = bottomRightAlpha),
        start = start,
        end = end
    )
}

private fun ContentDrawScope.drawGlassTouchShineAndRim(
    path: Path,
    borderPx: Float,
    pressProgress: Float,
    touchNormalized: Offset,
    rimBrush: Brush,
    liftAlpha: Float,
    glowCenterAlpha: Float,
    glowMidAlpha: Float,
    rimSurgeAlpha: Float,
    baseSheenBrush: Brush? = null,
    innerTopBevelBrush: Brush? = null,
    innerBevelStrokePx: Float = 0f,
    directionalPull: Offset = Offset.Zero
) {
    val w = size.width
    val h = size.height
    val t = pressProgress.coerceIn(0f, 1f)
    val pullMag = hypot(directionalPull.x.toDouble(), directionalPull.y.toDouble()).toFloat().coerceIn(0f, 1.25f)
    val energy = maxOf(t, (pullMag * 0.72f).coerceIn(0f, 1f))
    val focusNormX = (touchNormalized.x + directionalPull.x * 0.28f).coerceIn(0f, 1f)
    val focusNormY = (touchNormalized.y + directionalPull.y * 0.28f).coerceIn(0f, 1f)
    val cx = w * focusNormX
    val cy = h * focusNormY
    val bloomRadius = (maxOf(w, h) * (0.92f + 0.14f * pullMag)).coerceAtLeast(24f)

    clipPath(path) {
        if (baseSheenBrush != null) {
            drawPath(path = path, brush = baseSheenBrush)
        }
        if (innerTopBevelBrush != null && innerBevelStrokePx > 0f) {
            drawPath(
                path = path,
                brush = innerTopBevelBrush,
                style = Stroke(width = innerBevelStrokePx)
            )
        }
        if (energy > 0.002f) {
            // Translucent glass illumination lift (keeps backdrop glow visible, never opaque paper)
            if (liftAlpha > 0f) {
                drawRect(color = Color.White.copy(alpha = liftAlpha * energy))
            }
            // Radial touch-centered liquid shine bloom tracking live finger + stretch vector
            drawRect(
                brush = Brush.radialGradient(
                    0.0f to Color.White.copy(alpha = glowCenterAlpha * energy),
                    0.42f to Color.White.copy(alpha = glowMidAlpha * energy),
                    1.0f to Color.Transparent,
                    center = Offset(cx, cy),
                    radius = bloomRadius
                )
            )
        }
    }

    drawContent()

    if (borderPx > 0f) {
        clipPath(path) {
            drawPath(
                path = path,
                color = Color.Black.copy(alpha = 0.16f),
                style = Stroke(width = borderPx * 3.1f)
            )
            drawPath(
                path = path,
                brush = rimBrush,
                style = Stroke(width = borderPx * 2f)
            )
            if (energy > 0.002f && rimSurgeAlpha > 0f) {
                // Edge lighting pools brightly along the stretched leading edge + wraps full perimeter
                val edgeFlareBrush = Brush.radialGradient(
                    0.0f to Color.White.copy(alpha = (rimSurgeAlpha * (1f + 0.28f * pullMag)).coerceAtMost(0.88f) * energy),
                    0.55f to Color.White.copy(alpha = (rimSurgeAlpha * 0.58f) * energy),
                    1.0f to Color.White.copy(alpha = (rimSurgeAlpha * 0.30f) * energy),
                    center = Offset(cx, cy),
                    radius = (maxOf(w, h) * 1.05f).coerceAtLeast(28f)
                )
                drawPath(
                    path = path,
                    brush = edgeFlareBrush,
                    style = Stroke(width = borderPx * (2.2f + 1.1f * energy))
                )
            }
        }
    }
}

/**
 * Apple Spotlight-calibrated Frosted Glass edge lighting & interactive touch illumination:
 * 1. Clean interior without milky diagonal corner smear by default ([showBodySheen] = false)
 * 2. Subtle 360° dual-caustic perimeter hairline (brighter at 10:30 & 4:30, never dead along bottom)
 * 3. Luminous radial finger-tracked touch bloom + surging perimeter rim glow on press
 */
fun Modifier.appleFrostedEdgeIllumination(
    shape: Shape,
    isAmoled: Boolean = false,
    borderWidth: Dp = 0.85.dp,
    borderColorOverride: Color? = null,
    showBodySheen: Boolean = false,
    showInnerTopGlow: Boolean = true,
    pressProgress: Float = 0f,
    touchNormalized: Offset = Offset(0.5f, 0.5f)
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    if (w < 2f || h < 2f) {
        return@drawWithCache onDrawWithContent { drawContent() }
    }

    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    val borderPx = borderWidth.toPx()

    val sheenBrush = if (showBodySheen) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isAmoled) 0.05f else 0.07f),
                Color.Transparent
            ),
            start = Offset(w * 0.12f, 0f),
            end = Offset(w * 0.60f, h * 0.52f)
        )
    } else null

    val innerTopGlowBrush = if (showInnerTopGlow && borderPx > 0f) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (isAmoled) 0.10f else 0.14f),
                Color.Transparent,
                Color.White.copy(alpha = if (isAmoled) 0.04f else 0.06f)
            ),
            startY = 0f,
            endY = h
        )
    } else null

    val rimBrush = borderColorOverride?.let { SolidColor(it) } ?: buildDualCausticRimBrush(
        widthPx = w,
        heightPx = h,
        topLeftAlpha = if (isAmoled) 0.28f else 0.36f,
        sideAlpha = if (isAmoled) 0.12f else 0.16f,
        bottomRightAlpha = if (isAmoled) 0.22f else 0.28f
    )

    val innerBevelStrokePx = 1.15.dp.toPx()

    onDrawWithContent {
        drawGlassTouchShineAndRim(
            path = path,
            borderPx = borderPx,
            pressProgress = pressProgress,
            touchNormalized = touchNormalized,
            rimBrush = rimBrush,
            liftAlpha = 0.12f,
            glowCenterAlpha = 0.40f,
            glowMidAlpha = 0.14f,
            rimSurgeAlpha = 0.42f,
            baseSheenBrush = sheenBrush,
            innerTopBevelBrush = innerTopGlowBrush,
            innerBevelStrokePx = innerBevelStrokePx
        )
    }
}

/**
 * Glossy optical Liquid Glass surface overlay for inline non-nested buttons (`HeroCarousel`, Header droplets):
 * renders 360° dual-caustic crystal rim catchlights, curved interior bevel, and finger-tracked translucent
 * radial shine + rim flare on press (no opaque white wash).
 */
fun Modifier.liquidGlassButtonEdgeOverlay(
    shape: Shape,
    isAmoled: Boolean = false,
    variant: LiquidGlassVariant = LiquidGlassVariant.DARK_CRYSTAL,
    pressProgress: Float = 0f,
    touchNormalized: Offset = Offset(0.5f, 0.5f),
    lightDir: Offset = Offset(EuthopiarLiquidGlassTokens.KeyLightDirX, EuthopiarLiquidGlassTokens.KeyLightDirY),
    lightState: LiquidLightState? = null,
    pressState: LiquidPressState? = null
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    if (w < 2f || h < 2f) {
        return@drawWithCache onDrawWithContent { drawContent() }
    }

    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    val strokePx = 1.05.dp.toPx()
    val bevelPx = 1.9.dp.toPx()
    val isProminent = variant == LiquidGlassVariant.PROMINENT_LIGHT

    val specularSheen = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isProminent) 0.10f else 0.055f),
            Color.Transparent
        ),
        start = Offset(w * 0.12f, 0f),
        end = Offset(w * 0.62f, h * 0.65f)
    )

    val topLeftAlpha = if (isProminent) 0.96f else if (isAmoled) 0.64f else 0.74f
    val sideAlpha = if (isProminent) 0.48f else 0.22f
    val bottomRightAlpha = if (isProminent) 0.80f else if (isAmoled) 0.46f else 0.54f
    var cachedRimDir = Offset.Unspecified
    var cachedRimBrush: Brush? = null

    val innerLensArc = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isProminent) 0.36f else 0.24f),
            Color.Transparent,
            Color.White.copy(alpha = if (isProminent) 0.16f else 0.11f)
        ),
        startY = 0f,
        endY = h
    )

    onDrawWithContent {
        val activeDir = lightState?.direction ?: lightDir
        val crystalRim = if (cachedRimBrush != null && cachedRimDir == activeDir) {
            cachedRimBrush!!
        } else {
            buildDualCausticRimBrush(
                widthPx = w,
                heightPx = h,
                topLeftAlpha = topLeftAlpha,
                sideAlpha = sideAlpha,
                bottomRightAlpha = bottomRightAlpha,
                lightDir = activeDir
            ).also {
                cachedRimDir = activeDir
                cachedRimBrush = it
            }
        }
        val liveTouch = pressState?.touchNormalized ?: touchNormalized
        val livePull = pressState?.springPullNormalized ?: Offset.Zero
        drawGlassTouchShineAndRim(
            path = path,
            borderPx = strokePx,
            pressProgress = pressProgress,
            touchNormalized = liveTouch,
            rimBrush = crystalRim,
            liftAlpha = if (isProminent) 0.10f else EuthopiarLiquidGlassTokens.PressGlassLiftAlpha,
            glowCenterAlpha = if (isProminent) 0.30f else EuthopiarLiquidGlassTokens.TouchGlowCenterAlpha,
            glowMidAlpha = if (isProminent) 0.10f else EuthopiarLiquidGlassTokens.TouchGlowMidAlpha,
            rimSurgeAlpha = if (isProminent) 0.28f else EuthopiarLiquidGlassTokens.TouchRimBoostAlpha,
            baseSheenBrush = specularSheen,
            innerTopBevelBrush = innerLensArc,
            innerBevelStrokePx = bevelPx,
            directionalPull = livePull
        )
    }
}

/**
 * Refined Apple Modal / Dialog Liquid Glass edge illumination:
 * - Subtle top-28% overhead Fresnel dome (zero milky diagonal body smear).
 * - Whisper-thin 1.0dp inner top specular meniscus lip.
 * - Delicate 0.90dp tilt-reactive dual-caustic perimeter hairline with subtle cool-ice / warm-pearl
 *   corner tinting and crisp 0.55dp dark optical contrast edge.
 */
fun Modifier.liquidGlassDialogEdgeOverlay(
    shape: Shape,
    isAmoled: Boolean = false,
    lightState: LiquidLightState? = null,
    isSeparateWindow: Boolean = false
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    if (w < 2f || h < 2f) {
        return@drawWithCache onDrawWithContent { drawContent() }
    }

    val outline = shape.createOutline(size, layoutDirection, this)
    val path = Path().apply { addOutline(outline) }
    val rimStrokePx = 1.05.dp.toPx()
    val innerLipPx = 1.55.dp.toPx()
    val darkEdgePx = 0.55.dp.toPx()

    val domeBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(
                alpha = if (isSeparateWindow) {
                    EuthopiarLiquidGlassTokens.DialogDomeTopAlpha + 0.025f
                } else {
                    EuthopiarLiquidGlassTokens.DialogDomeTopAlpha
                }
            ),
            Color.Transparent
        ),
        startY = 0f,
        endY = (h * 0.30f).coerceAtLeast(1f)
    )

    val innerMeniscusBrush = Brush.verticalGradient(
        0.0f to Color.White.copy(
            alpha = if (isAmoled) {
                EuthopiarLiquidGlassTokens.DialogInnerTopLipAlpha * 0.88f
            } else {
                EuthopiarLiquidGlassTokens.DialogInnerTopLipAlpha
            }
        ),
        0.22f to Color.Transparent,
        0.84f to Color.Transparent,
        1.0f to Color.White.copy(alpha = if (isAmoled) 0.08f else 0.12f),
        startY = 0f,
        endY = h
    )

    val topLeftAlpha = if (isAmoled) {
        EuthopiarLiquidGlassTokens.DialogRimTopLeftAmoled
    } else {
        EuthopiarLiquidGlassTokens.DialogRimTopLeftDark
    }
    val sideAlpha = EuthopiarLiquidGlassTokens.DialogRimSideAlpha
    val bottomRightAlpha = if (isAmoled) {
        EuthopiarLiquidGlassTokens.DialogRimBottomRightAmoled
    } else {
        EuthopiarLiquidGlassTokens.DialogRimBottomRightDark
    }
    var cachedRimDir = Offset.Unspecified
    var cachedDialogRimBrush: Brush? = null

    onDrawWithContent {
        val dir = lightState?.direction ?: Offset(
            EuthopiarLiquidGlassTokens.KeyLightDirX,
            EuthopiarLiquidGlassTokens.KeyLightDirY
        )
        val dialogRimBrush = if (cachedDialogRimBrush != null && cachedRimDir == dir) {
            cachedDialogRimBrush!!
        } else {
            val cx = w * 0.5f
            val cy = h * 0.5f
            val rimStart = Offset(cx + dir.x * cx, cy + dir.y * cy)
            val rimEnd = Offset(cx - dir.x * cx, cy - dir.y * cy)
            Brush.linearGradient(
                0.00f to Color(0xFFDCEBFF).copy(alpha = topLeftAlpha),
                0.22f to Color.White.copy(alpha = sideAlpha * 1.15f),
                0.50f to Color.White.copy(alpha = sideAlpha * 0.70f),
                0.78f to Color.White.copy(alpha = sideAlpha),
                1.00f to Color(0xFFF3E8FF).copy(alpha = bottomRightAlpha),
                start = rimStart,
                end = rimEnd
            ).also {
                cachedRimDir = dir
                cachedDialogRimBrush = it
            }
        }

        clipPath(path) {
            drawPath(path = path, brush = domeBrush)
            drawPath(
                path = path,
                brush = innerMeniscusBrush,
                style = Stroke(width = innerLipPx * 2f)
            )
        }

        drawContent()

        clipPath(path) {
            drawPath(
                path = path,
                color = Color.Black.copy(alpha = 0.24f),
                style = Stroke(width = rimStrokePx * 2f + darkEdgePx * 2f)
            )
            drawPath(
                path = path,
                brush = dialogRimBrush,
                style = Stroke(width = rimStrokePx * 2f)
            )
        }
    }
}

/**
 * Specular top-edge meniscus highlight for modal bottom sheets in Liquid Glass mode.
 * Draws a crisp curved optical top rim and delicate top Fresnel dome without extra layer allocations.
 */
fun Modifier.liquidGlassSheetTopRim(
    isAmoled: Boolean = false,
    lightState: LiquidLightState? = null
): Modifier = drawWithCache {
    val w = size.width
    val h = size.height
    if (w < 2f || h < 2f) {
        return@drawWithCache onDrawWithContent { drawContent() }
    }
    val strokePx = 1.05.dp.toPx()
    val domeHeight = h.coerceAtMost(36.dp.toPx())
    val domeBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isAmoled) 0.065f else 0.09f),
            Color.Transparent
        ),
        startY = 0f,
        endY = domeHeight
    )

    onDrawWithContent {
        val dirX = (lightState?.direction?.x ?: EuthopiarLiquidGlassTokens.KeyLightDirX).coerceIn(-0.85f, 0.85f)
        val peakFraction = (0.5f + dirX * 0.34f).coerceIn(0.14f, 0.86f)
        val topRimBrush = Brush.horizontalGradient(
            0.00f to Color(0xFFDCEBFF).copy(alpha = if (isAmoled) 0.20f else 0.28f),
            peakFraction to Color(0xFFEAF3FF).copy(alpha = if (isAmoled) 0.56f else 0.68f),
            1.00f to Color(0xFFF3E8FF).copy(alpha = if (isAmoled) 0.18f else 0.26f)
        )
        drawRect(brush = domeBrush, size = Size(w, domeHeight))
        drawContent()
        drawLine(
            brush = topRimBrush,
            start = Offset(0f, strokePx * 0.5f),
            end = Offset(w, strokePx * 0.5f),
            strokeWidth = strokePx
        )
    }
}

/**
 * Dedicated bottom-edge-only illumination & specular rim catchlight for top-docked headers (`TopHeaderBar`).
 * Top edge flush with status bar stays dark/clean (`y = 0`); ONLY the bottom boundary catching scrolling
 * content glows and shows a crisp liquid/frosted bottom bevel line.
 */
fun Modifier.headerBottomEdgeIllumination(
    glowColor: Color = Color(0xFF9096A4),
    glowAlpha: Float,
    glowHeight: Dp,
    rimBrush: Brush,
    rimWidth: Dp
): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    if (w < 2f || h < 2f) return@drawBehind
    val glowH = glowHeight.toPx().coerceAtMost(h * 0.55f).coerceAtLeast(1f)
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                glowColor.copy(alpha = glowAlpha * 0.40f),
                glowColor.copy(alpha = glowAlpha)
            ),
            startY = (h - glowH).coerceAtLeast(0f),
            endY = h
        ),
        topLeft = Offset(0f, (h - glowH).coerceAtLeast(0f)),
        size = Size(w, glowH)
    )
    val strokeW = rimWidth.toPx()
    val lineY = (h - strokeW * 0.5f).coerceAtLeast(0f)
    drawLine(
        brush = rimBrush,
        start = Offset(0f, lineY),
        end = Offset(w, lineY),
        strokeWidth = strokeW
    )
}

/**
 * GPU-composited button icon micro-motion while [pressProgress] is active (`0f..1f`),
 * signaling selection without triggering text/layout re-measurement.
 */
fun Modifier.liquidButtonIconMotion(
    pressProgress: Float,
    nudgeX: Dp = 0.dp,
    nudgeY: Dp = 0.dp,
    rotationDeg: Float = 0f,
    scaleBoost: Float = 0.16f,
    reduceMotion: Boolean = false
): Modifier = graphicsLayer {
    if (reduceMotion) return@graphicsLayer
    val p = pressProgress.coerceIn(0f, 1f)
    if (p > 0.001f) {
        val s = 1f + scaleBoost * p
        scaleX = s
        scaleY = s
        translationX = nudgeX.toPx() * p
        translationY = nudgeY.toPx() * p
        rotationZ = rotationDeg * p
    }
}

/**
 * GPU-composited button title micro-motion while [pressProgress] is active (`0f..1f`),
 * keeping typography sharp and jitter-free without re-measuring text.
 */
fun Modifier.liquidButtonLabelMotion(
    pressProgress: Float,
    nudgeX: Dp = 1.5.dp,
    scaleBoost: Float = 0.03f,
    reduceMotion: Boolean = false
): Modifier = graphicsLayer {
    if (reduceMotion) return@graphicsLayer
    val p = pressProgress.coerceIn(0f, 1f)
    if (p > 0.001f) {
        val s = 1f + scaleBoost * p
        scaleX = s
        scaleY = s
        translationX = nudgeX.toPx() * p
    }
}
