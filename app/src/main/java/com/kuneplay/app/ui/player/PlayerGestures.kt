package com.kuneplay.app.ui.player

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.NavigateBefore
import androidx.compose.material.icons.automirrored.outlined.NavigateNext
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.HairlineWidth
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.util.findActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

private enum class DragMode { NONE, BRIGHTNESS, VOLUME }

/**
 * PlayerGestureOverlay: Master gesture matrix implementing:
 * 1. Double-Tap Seek Accumulation & Exit Sequencing State Machine (Section 4.1 & 3.2).
 * 2. Pinch-to-Zoom Gesture Hysteresis, Rubber-Banded Scale & Spring Handoff (Section 4.2 & 3.3).
 * 3. Volume Slider IPC Rate Limiting (48ms window), Fluid Spring & Icon Morphing (Section 3.4).
 * 4. Hold to 2x Speed with video overlay pill.
 */
@Composable
fun PlayerGestureOverlay(
    controlsVisible: Boolean,
    isHolding2x: Boolean,
    isGesturesPaused: Boolean = false,
    isScreenLocked: Boolean = false,
    currentAspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    fillScale: Float = 1.28f,
    onHold2xStart: () -> Unit,
    onHold2xEnd: () -> Unit,
    onSingleTap: () -> Unit,
    onDoubleTapSeek: (deltaMs: Long) -> Unit,
    onPinchAspect: (mode: AspectRatioMode, label: String) -> Unit = { _, _ -> },
    onPinchBadgeLabel: (label: String) -> Unit = {},
    onPinchScaleChanged: (scale: Float) -> Unit = {},
    onPinchGestureActiveChanged: (Boolean) -> Unit = {},
    onLockedScreenTap: () -> Unit = {},
    onBrightnessAdjusted: (Float) -> Unit = {},
    seekIntervalSeconds: Int = 10,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val haptic = LocalHapticFeedback.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
    val screenHeightPx = with(density) { configuration.screenHeightDp.dp.toPx() }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    // HUD State
    var hudVisible by remember { mutableStateOf(false) }
    var isVolumeHud by remember { mutableStateOf(false) }
    var hudPercentage by remember { mutableIntStateOf(50) }
    var hudDismissJob by remember { mutableStateOf<Job?>(null) }
    var lastHapticThreshold by remember { mutableIntStateOf(-1) }

    // Double-Tap Seek State Machine Registers (Section 4.1)
    var internalAccumSeconds by remember { mutableIntStateOf(0) }
    var displayFrozenSeconds by remember { mutableIntStateOf(0) }
    var currentSign by remember { mutableIntStateOf(0) }
    var tapCount by remember { mutableIntStateOf(0) }
    var rippleAnchor by remember { mutableStateOf(Offset.Zero) }
    val waveProgress = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(0f) }
    val textScale = remember { Animatable(1.0f) }
    var holdTimerJob by remember { mutableStateOf<Job?>(null) }
    var exitAnimJob by remember { mutableStateOf<Job?>(null) }
    var textBounceJob by remember { mutableStateOf<Job?>(null) }

    val displayString = remember(displayFrozenSeconds) {
        if (displayFrozenSeconds == 0) ""
        else "${if (displayFrozenSeconds > 0) "+" else "-"}${abs(displayFrozenSeconds)}s"
    }

    // Tap coordination state
    val currentControlsVisible by rememberUpdatedState(controlsVisible)
    val currentOnSingleTap by rememberUpdatedState(onSingleTap)
    val currentOnDoubleTapSeek by rememberUpdatedState(onDoubleTapSeek)
    val currentOnHold2xStart by rememberUpdatedState(onHold2xStart)
    val currentOnHold2xEnd by rememberUpdatedState(onHold2xEnd)
    val currentFillScale by rememberUpdatedState(fillScale)
    val currentOnPinchAspect by rememberUpdatedState(onPinchAspect)
    val currentOnPinchBadgeLabel by rememberUpdatedState(onPinchBadgeLabel)
    val currentOnPinchScaleChanged by rememberUpdatedState(onPinchScaleChanged)
    val currentOnPinchGestureActiveChanged by rememberUpdatedState(onPinchGestureActiveChanged)
    val currentOnLockedScreenTap by rememberUpdatedState(onLockedScreenTap)
    val currentOnBrightnessAdjusted by rememberUpdatedState(onBrightnessAdjusted)

    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapOffset by remember { mutableStateOf(Offset.Zero) }
    var pendingSingleTapJob by remember { mutableStateOf<Job?>(null) }

    // Volume IPC Rate Limiter State (Section 3.4)
    var lastSentVolume by remember { mutableIntStateOf(-1) }
    var lastIpcTimeMs by remember { mutableLongStateOf(0L) }

    // Drag tracking
    var currentDragMode by remember { mutableStateOf(DragMode.NONE) }
    var dragVolumeAcc by remember { mutableFloatStateOf(0f) }
    var dragBrightnessAcc by remember { mutableFloatStateOf(0.5f) }

    // Pinch-to-zoom interactive state (Section 4.2)
    var initialPinchDist by remember { mutableFloatStateOf(-1f) }
    var activePinchStartMode by remember { mutableStateOf(AspectRatioMode.FIT) }
    var pendingPinchMode by remember { mutableStateOf(AspectRatioMode.FIT) }
    var isPinchActive by remember { mutableStateOf(false) }
    var isPinchGestureActive by remember { mutableStateOf(false) }
    var justFinishedPinch by remember { mutableStateOf(false) }
    var interactiveSurfaceScale by remember { mutableFloatStateOf(1.0f) }

    fun handlePinchRelease() {
        if (!isPinchActive) return
        isPinchActive = false
        initialPinchDist = -1f
        justFinishedPinch = true
        scope.launch {
            delay(350L)
            justFinishedPinch = false
        }
        val finalMode = pendingPinchMode
        val targetScale = if (finalMode == AspectRatioMode.ZOOM) currentFillScale else 1.0f
        val isZoomingOut = finalMode == AspectRatioMode.FIT

        // Critical damping (1.0f) for zoom out: lands squarely on 1.0f with zero overshoot or black-bar flicker!
        // Organic damping (0.82f) for zoom in: confident outward unfurl where overshoot is clipped off-screen.
        val springSpec = if (isZoomingOut) {
            spring<Float>(
                stiffness = 650f,
                dampingRatio = Spring.DampingRatioNoBouncy
            )
        } else {
            spring<Float>(
                stiffness = 650f,
                dampingRatio = 0.82f
            )
        }

        scope.launch {
            if (reduceMotion) {
                interactiveSurfaceScale = targetScale
            } else {
                val anim = Animatable(interactiveSurfaceScale)
                anim.animateTo(
                    targetValue = targetScale,
                    animationSpec = springSpec
                ) {
                    interactiveSurfaceScale = this.value
                    currentOnPinchScaleChanged(this.value)
                }
            }
            currentOnPinchAspect(finalMode, if (finalMode == AspectRatioMode.ZOOM) "Fill Screen" else "Fit to Screen")
            currentOnPinchScaleChanged(targetScale)
            currentOnPinchGestureActiveChanged(false)
        }
    }

    fun triggerHud(isVol: Boolean, percent: Int) {
        isVolumeHud = isVol
        val clamped = percent.coerceIn(0, 100)
        hudPercentage = clamped
        hudVisible = true
        hudDismissJob?.cancel()
        hudDismissJob = scope.launch {
            delay(PlayerTokens.HudIdleTimeoutMs)
            hudVisible = false
        }
        val threshold = when {
            clamped == 0 -> 0
            clamped == 100 -> 100
            else -> -1
        }
        if (threshold != -1 && threshold != lastHapticThreshold) {
            lastHapticThreshold = threshold
            try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
        } else if (threshold == -1) {
            lastHapticThreshold = -1
        }
    }

    fun handleDoubleTapSeek(sigma: Int, tapPos: Offset) {
        holdTimerJob?.cancel()
        exitAnimJob?.cancel()

        if (currentSign != 0 && currentSign != sigma) {
            internalAccumSeconds = 0
            tapCount = 1
        } else {
            tapCount += 1
        }
        currentSign = sigma
        internalAccumSeconds += (sigma * seekIntervalSeconds)
        displayFrozenSeconds = internalAccumSeconds

        try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
        currentOnDoubleTapSeek(sigma * seekIntervalSeconds * 1000L)

        if (tapCount == 1) {
            rippleAnchor = tapPos
            scope.launch {
                overlayAlpha.snapTo(1.0f)
                if (reduceMotion) {
                    waveProgress.snapTo(1.0f)
                } else {
                    waveProgress.snapTo(0.0f)
                    waveProgress.animateTo(
                        targetValue = 1.0f,
                        animationSpec = tween(
                            durationMillis = PlayerMotionMath.T_WAVE_MS.toInt(),
                            easing = PlayerTokens.EaseOut
                        )
                    )
                }
            }
        } else {
            val tauCurr = waveProgress.value
            val tauNew = PlayerMotionMath.reanchorWaveProgress(tauCurr)
            rippleAnchor = PlayerMotionMath.smoothAnchorCenter(rippleAnchor, tapPos)
            val speedFactor = PlayerMotionMath.wavePropagationSpeedFactor(tapCount)
            val remainingMs = ((PlayerMotionMath.T_WAVE_MS * (1.0f - tauNew)) / speedFactor).toLong().coerceIn(120L, 550L)

            scope.launch {
                overlayAlpha.snapTo(1.0f)
                if (reduceMotion) {
                    waveProgress.snapTo(1.0f)
                } else {
                    waveProgress.snapTo(tauNew)
                    waveProgress.animateTo(
                        targetValue = 1.0f,
                        animationSpec = tween(
                            durationMillis = remainingMs.toInt(),
                            easing = PlayerTokens.EaseOut
                        )
                    )
                }
            }
        }

        // Text Scale Pop Impulse S(n)
        textBounceJob?.cancel()
        textBounceJob = scope.launch {
            if (reduceMotion) {
                textScale.snapTo(1.0f)
            } else {
                val sAmp = minOf(0.32f, 0.18f + 0.035f * ln(tapCount.toFloat()))
                textScale.snapTo(1.0f + sAmp)
                textScale.animateTo(
                    targetValue = 1.0f,
                    animationSpec = spring(dampingRatio = PlayerMotionMath.TEXT_BOUNCE_ZETA, stiffness = PlayerMotionMath.TEXT_BOUNCE_K)
                )
            }
        }

        // Hold timer: 650ms before entering exit fade
        holdTimerJob = scope.launch {
            delay(PlayerMotionMath.HOLD_WINDOW_MS)
            // Transition to EXITING_FADE: DO NOT mutate displayFrozenSeconds!
            exitAnimJob = launch {
                overlayAlpha.animateTo(
                    targetValue = 0.0f,
                    animationSpec = tween(
                        durationMillis = if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerMotionMath.T_FADE_MS.toInt(),
                        easing = PlayerTokens.EaseIn
                    )
                )
                // Transition to CLEANUP_RESET
                internalAccumSeconds = 0
                displayFrozenSeconds = 0
                tapCount = 0
                currentSign = 0
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(screenWidthPx, screenHeightPx, isGesturesPaused, isScreenLocked) {
                if (isGesturesPaused) return@pointerInput

                if (isScreenLocked) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                currentOnLockedScreenTap()
                                break
                            }
                        }
                    }
                    return@pointerInput
                }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    val edgeGuardPx = with(density) { 24.dp.toPx() }
                    if (startPos.x < edgeGuardPx || startPos.x > (screenWidthPx - edgeGuardPx)) {
                        return@awaitEachGesture
                    }

                    val isLeftThird = startPos.x < (screenWidthPx / 3f)
                    val isRightThird = startPos.x > (screenWidthPx * 2f / 3f)
                    val isBrightnessDragZone = isLeftThird
                    val isVolumeDragZone = isRightThird

                    val touchSlop = viewConfiguration.touchSlop
                    val minVerticalDragSlop = touchSlop * 2.5f
                    val preHoldMoveSlop = touchSlop * 2.5f
                    var isDragging = false
                    var isHold2xActive = false
                    var hasMovedBeyondHoldSlop = false
                    var lastY = startPos.y

                    var holdJob: Job? = null
                    if (!currentControlsVisible) {
                        holdJob = scope.launch {
                            delay(300)
                            if (!isDragging && !isPinchActive && !hasMovedBeyondHoldSlop) {
                                isHold2xActive = true
                                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                currentOnHold2xStart()
                            }
                        }
                    }

                    try {
                        while (true) {
                            val event = awaitPointerEvent()

                            // 1. Two-Finger Pinch Gesture (Section 4.2)
                            val pressedPointers = event.changes.filter { it.pressed }
                            if (pressedPointers.size >= 2) {
                                holdJob?.cancel()
                                if (isHold2xActive) {
                                    isHold2xActive = false
                                    currentOnHold2xEnd()
                                }
                                val p0 = pressedPointers[0].position
                                val p1 = pressedPointers[1].position
                                val dist = (p0 - p1).getDistance()

                                pressedPointers[0].consume()
                                pressedPointers[1].consume()

                                if (!isPinchActive) {
                                    if (abs(dist - initialPinchDist) > touchSlop || initialPinchDist <= 0f) {
                                        initialPinchDist = dist
                                        activePinchStartMode = currentAspectRatioMode
                                        pendingPinchMode = activePinchStartMode
                                        isPinchActive = true
                                        currentOnPinchGestureActiveChanged(true)
                                        val startScale = if (activePinchStartMode == AspectRatioMode.ZOOM) currentFillScale else 1.0f
                                        interactiveSurfaceScale = startScale
                                        currentOnPinchScaleChanged(startScale)
                                        currentOnPinchBadgeLabel(if (activePinchStartMode == AspectRatioMode.ZOOM) "Fill Screen" else "Fit to Screen")
                                    }
                                } else {
                                    val r = if (initialPinchDist > 0f) dist / initialPinchDist else 1.0f
                                    val startScale = if (activePinchStartMode == AspectRatioMode.ZOOM) currentFillScale else 1.0f
                                    val rawScale = startScale * r
                                    val surfaceScale = if (activePinchStartMode == AspectRatioMode.ZOOM) {
                                        // Squeezing IN from ZOOM: smoothly scale from currentFillScale down to 1.0f.
                                        // Dock solidly at 1.0f so the video never collapses into an ugly floating rectangle!
                                        if (rawScale < 1.0f) {
                                            1.0f - 0.015f * kotlin.math.tanh((1.0f - rawScale) / 0.15f)
                                        } else if (rawScale > currentFillScale) {
                                            currentFillScale + PlayerMotionMath.DELTA_S_MAX * kotlin.math.tanh((rawScale - currentFillScale) / 0.35f)
                                        } else {
                                            rawScale
                                        }
                                    } else {
                                        PlayerMotionMath.rubberBandedVideoScale(
                                            pinchRatio = r,
                                            committedScale = startScale,
                                            sFit = 1.0f,
                                            sFill = currentFillScale
                                        )
                                    }
                                    interactiveSurfaceScale = surfaceScale
                                    currentOnPinchScaleChanged(surfaceScale)

                                    val targetMode = PlayerMotionMath.evaluatePinchHysteresis(
                                        startMode = activePinchStartMode,
                                        surfaceScale = surfaceScale,
                                        pinchRatio = r,
                                        sFit = 1.0f,
                                        sFill = currentFillScale
                                    )

                                    if (targetMode != pendingPinchMode) {
                                        pendingPinchMode = targetMode
                                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                        currentOnPinchBadgeLabel(if (targetMode == AspectRatioMode.ZOOM) "Fill Screen" else "Fit to Screen")
                                    }
                                }
                            } else if (isPinchActive) {
                                handlePinchRelease()
                                break
                            }

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break

                            // Pointer Release
                            if (!change.pressed) {
                                holdJob?.cancel()

                                if (isHold2xActive) {
                                    isHold2xActive = false
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                    currentOnHold2xEnd()
                                    change.consume()
                                    break
                                }

                                // Pinch Release Handoff (Section 4.2 Settling Spring)
                                if (isPinchActive) {
                                    handlePinchRelease()
                                    break
                                }

                                if (!isDragging && !justFinishedPinch) {
                                    val now = System.currentTimeMillis()
                                    val tapX = change.position.x
                                    val isLeftHalf = tapX < (screenWidthPx * 0.5f)

                                    val isOngoingSeek = overlayAlpha.value > 0.05f || internalAccumSeconds != 0
                                    if (isOngoingSeek) {
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = null
                                        val sigma = if (isLeftHalf) -1 else 1
                                        handleDoubleTapSeek(sigma, change.position)
                                    } else if (!currentControlsVisible) {
                                        val isDoubleTap = (now - lastTapTime < 300L) &&
                                                ((change.position - lastTapOffset).getDistance() < touchSlop * 2)

                                        if (isDoubleTap) {
                                            pendingSingleTapJob?.cancel()
                                            pendingSingleTapJob = null
                                            lastTapTime = 0L
                                            val sigma = if (isLeftHalf) -1 else 1
                                            handleDoubleTapSeek(sigma, change.position)
                                        } else {
                                            lastTapTime = now
                                            lastTapOffset = change.position
                                            pendingSingleTapJob?.cancel()
                                            pendingSingleTapJob = scope.launch {
                                                delay(300L)
                                                currentOnSingleTap()
                                            }
                                        }
                                    } else {
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = null
                                        lastTapTime = 0L
                                        currentOnSingleTap()
                                    }
                                } else {
                                    // Terminal volume flush on drag gesture release (Section 3.4)
                                    if (currentDragMode == DragMode.VOLUME) {
                                        val finalVol = dragVolumeAcc.roundToInt().coerceIn(0, maxVolume)
                                        val now = System.currentTimeMillis()
                                        if (PlayerMotionMath.shouldDispatchVolumeIpc(finalVol, lastSentVolume, now, lastIpcTimeMs, maxVolume, isGestureRelease = true)) {
                                            lastSentVolume = finalVol
                                            lastIpcTimeMs = now
                                            scope.launch(Dispatchers.Default) {
                                                try { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, finalVol, 0) } catch (_: Exception) {}
                                            }
                                        }
                                    }
                                    currentDragMode = DragMode.NONE
                                    isDragging = false
                                }
                                break
                            }

                            // Lock hold-to-2x once active so finger drift never cancels it or triggers sliders
                            if (isHold2xActive) {
                                change.consume()
                                continue
                            }

                            if (!isDragging && (change.position - startPos).getDistance() > preHoldMoveSlop) {
                                hasMovedBeyondHoldSlop = true
                                holdJob?.cancel()
                            }

                            val totalDeltaX = abs(change.position.x - startPos.x)
                            val totalDeltaY = abs(change.position.y - startPos.y)
                            val canInitiateDrag = !currentControlsVisible && !isPinchActive && !isHold2xActive && (isBrightnessDragZone || isVolumeDragZone)

                            if (!isDragging && canInitiateDrag && totalDeltaY > minVerticalDragSlop && totalDeltaY > (totalDeltaX * 1.8f)) {
                                holdJob?.cancel()
                                isDragging = true
                                currentDragMode = if (isBrightnessDragZone) DragMode.BRIGHTNESS else DragMode.VOLUME

                                if (currentDragMode == DragMode.BRIGHTNESS) {
                                    val win = activity?.window
                                    val current = win?.attributes?.screenBrightness ?: -1f
                                    dragBrightnessAcc = if (current < 0f) {
                                        PlayerBrightnessHelper.readCurrentSystemBrightnessFraction(context)
                                    } else {
                                        current
                                    }
                                    dragBrightnessAcc = dragBrightnessAcc.coerceIn(
                                        PlayerBrightnessHelper.MIN_OVERRIDE_BRIGHTNESS,
                                        PlayerBrightnessHelper.MAX_OVERRIDE_BRIGHTNESS,
                                    )
                                    triggerHud(false, (dragBrightnessAcc * 100).roundToInt())
                                } else {
                                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    dragVolumeAcc = curVol.toFloat()
                                    lastSentVolume = curVol
                                    lastIpcTimeMs = System.currentTimeMillis()
                                    val pct = ((dragVolumeAcc / maxVolume) * 100).toInt()
                                    triggerHud(true, pct)
                                }
                                lastY = change.position.y
                            }

                            if (isDragging) {
                                change.consume()
                                val dragAmount = change.position.y - lastY
                                lastY = change.position.y
                                val deltaFraction = -dragAmount / (screenHeightPx * 0.9f)

                                if (currentDragMode == DragMode.BRIGHTNESS) {
                                    dragBrightnessAcc = (dragBrightnessAcc + deltaFraction).coerceIn(
                                        PlayerBrightnessHelper.MIN_OVERRIDE_BRIGHTNESS,
                                        PlayerBrightnessHelper.MAX_OVERRIDE_BRIGHTNESS,
                                    )
                                    activity?.let { act ->
                                        val lp = act.window.attributes
                                        lp.screenBrightness = dragBrightnessAcc
                                        act.window.attributes = lp
                                    }
                                    triggerHud(false, (dragBrightnessAcc * 100).roundToInt())
                                } else if (currentDragMode == DragMode.VOLUME) {
                                    val deltaVol = deltaFraction * maxVolume
                                    dragVolumeAcc = (dragVolumeAcc + deltaVol).coerceIn(0f, maxVolume.toFloat())
                                    val targetVolInt = dragVolumeAcc.roundToInt().coerceIn(0, maxVolume)
                                    val now = System.currentTimeMillis()

                                    // Binder IPC Rate Limiting (Section 3.4)
                                    if (PlayerMotionMath.shouldDispatchVolumeIpc(targetVolInt, lastSentVolume, now, lastIpcTimeMs, maxVolume, isGestureRelease = false)) {
                                        lastSentVolume = targetVolInt
                                        lastIpcTimeMs = now
                                        scope.launch(Dispatchers.Default) {
                                            try { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolInt, 0) } catch (_: Exception) {}
                                        }
                                    }

                                    val pct = ((dragVolumeAcc / maxVolume) * 100).toInt()
                                    triggerHud(true, pct)
                                }
                            }
                        }
                    } finally {
                        holdJob?.cancel()
                        if (isDragging && currentDragMode == DragMode.BRIGHTNESS) {
                            currentOnBrightnessAdjusted(dragBrightnessAcc)
                        }
                        if (isHold2xActive) {
                            isHold2xActive = false
                            currentOnHold2xEnd()
                        }
                    }
                }
            }
    ) {
        // Double-Tap Seek Ripple Overlay (Left half)
        if (overlayAlpha.value > 0.001f && currentSign < 0) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.5f)
                    .align(Alignment.CenterStart)
            ) {
                SeekRippleOverlay(
                    isForward = false,
                    rippleAnchor = rippleAnchor,
                    waveProgress = waveProgress.value,
                    overlayAlpha = overlayAlpha.value,
                    textScale = textScale.value,
                    displayString = displayString
                )
            }
        }

        // Double-Tap Seek Ripple Overlay (Right half)
        if (overlayAlpha.value > 0.001f && currentSign > 0) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.5f)
                    .align(Alignment.CenterEnd)
            ) {
                SeekRippleOverlay(
                    isForward = true,
                    rippleAnchor = rippleAnchor,
                    waveProgress = waveProgress.value,
                    overlayAlpha = overlayAlpha.value,
                    textScale = textScale.value,
                    displayString = displayString
                )
            }
        }

        // Vertical Sliders (Brightness left, Volume right) with kinetic edge slide and cutout avoidance
        AnimatedVisibility(
            visible = hudVisible,
            enter = if (reduceMotion) {
                fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
            } else {
                (if (isVolumeHud) {
                    slideInHorizontally(initialOffsetX = { it / 2 }, animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.72f))
                } else {
                    slideInHorizontally(initialOffsetX = { -it / 2 }, animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.72f))
                }) + fadeIn(tween(PlayerTokens.HudEnterMs))
            },
            exit = if (reduceMotion) {
                fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
            } else {
                (if (isVolumeHud) {
                    slideOutHorizontally(targetOffsetX = { it / 2 }, animationSpec = tween(PlayerTokens.HudExitMs, easing = PlayerTokens.EaseIn))
                } else {
                    slideOutHorizontally(targetOffsetX = { -it / 2 }, animationSpec = tween(PlayerTokens.HudExitMs, easing = PlayerTokens.EaseIn))
                }) + fadeOut(tween(PlayerTokens.HudExitMs, easing = PlayerTokens.EaseIn))
            },
            modifier = Modifier
                .align(if (isVolumeHud) Alignment.CenterEnd else Alignment.CenterStart)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = Dimens.spacing20)
        ) {
            VerticalSliderCapsule(
                isVolume = isVolumeHud,
                percentage = hudPercentage
            )
        }

        // Top-center 2x Speed Pill
        AnimatedVisibility(
            visible = isHolding2x,
            enter = if (reduceMotion) {
                fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
            } else {
                fadeIn(tween(PlayerTokens.Pill2XEnterMs, easing = PlayerTokens.EaseOut)) +
                    scaleIn(
                        initialScale = 0.94f,
                        animationSpec = tween(PlayerTokens.Pill2XEnterMs, easing = PlayerTokens.EaseOut)
                    ) +
                    slideInVertically(
                        initialOffsetY = { -with(density) { 6.dp.roundToPx() } },
                        animationSpec = tween(PlayerTokens.Pill2XEnterMs, easing = PlayerTokens.EaseOut)
                    )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
            } else {
                fadeOut(tween(PlayerTokens.Pill2XExitMs, easing = PlayerTokens.EaseIn)) +
                    scaleOut(
                        targetScale = 0.94f,
                        animationSpec = tween(PlayerTokens.Pill2XExitMs, easing = PlayerTokens.EaseIn)
                    ) +
                    slideOutVertically(
                        targetOffsetY = { -with(density) { 6.dp.roundToPx() } },
                        animationSpec = tween(PlayerTokens.Pill2XExitMs, easing = PlayerTokens.EaseIn)
                    )
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                .padding(top = if (controlsVisible) 64.dp else 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = LucideIcons.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "2x",
                        style = PlayerTokens.PillText.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Vertical Slider Capsule (Section 3.4).
 * Tracks volume/brightness through critically damped second-order spring (k = 1200, zeta = 1.0)
 * rendered strictly on GPU layers (`scaleY` with bottom transform origin).
 */
@Composable
fun VerticalSliderCapsule(
    isVolume: Boolean,
    percentage: Int
) {
    val reduceMotion = LocalReduceMotion.current
    val targetFill = (percentage / 100f).coerceIn(0f, 1f)
    val animatedFill by animateFloatAsState(
        targetValue = targetFill,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            spring(dampingRatio = PlayerMotionMath.SPRING_VOLUME_ZETA, stiffness = PlayerMotionMath.SPRING_VOLUME_K)
        },
        label = "capsuleFill"
    )

    val weights = PlayerMotionMath.computeVolumeIconWeights(animatedFill)
    val iconTint = androidx.compose.ui.graphics.lerp(Color.White, PlayerTokens.LabelDark, weights.tintProgress)
    val capsuleShape = RoundedCornerShape(EuthopiarRadii.pill)

    Box(
        modifier = Modifier
            .width(Dimens.spacing48)
            .height(120.dp)
            .clip(capsuleShape)
            .background(PlayerTokens.LowEndFallbackFill)
            .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, capsuleShape),
        contentAlignment = Alignment.BottomCenter
    ) {
        // GPU-scaled liquid fill rising from bottom (zero per-frame layout pass)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleY = animatedFill
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .background(EuthopiarColors.TextWhite88)
        )

        // Outline icon inside at bottom
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Dimens.spacing12),
            contentAlignment = Alignment.Center
        ) {
            if (isVolume) {
                Box(contentAlignment = Alignment.Center) {
                    if (weights.alphaMute > 0.01f) {
                        Icon(
                            imageVector = LucideIcons.VolumeMute,
                            contentDescription = "Mute",
                            tint = iconTint,
                            modifier = Modifier
                                .size(Dimens.iconM)
                                .graphicsLayer {
                                    alpha = weights.alphaMute
                                    scaleX = weights.scaleMute
                                    scaleY = weights.scaleMute
                                }
                        )
                    }
                    if (weights.alphaDown > 0.01f) {
                        Icon(
                            imageVector = LucideIcons.VolumeDown,
                            contentDescription = "Volume Down",
                            tint = iconTint,
                            modifier = Modifier
                                .size(Dimens.iconM)
                                .graphicsLayer {
                                    alpha = weights.alphaDown
                                    scaleX = weights.scaleDown
                                    scaleY = weights.scaleDown
                                }
                        )
                    }
                    if (weights.alphaUp > 0.01f) {
                        Icon(
                            imageVector = LucideIcons.VolumeUp,
                            contentDescription = "Volume Up",
                            tint = iconTint,
                            modifier = Modifier
                                .size(Dimens.iconM)
                                .graphicsLayer {
                                    alpha = weights.alphaUp
                                    scaleX = weights.scaleUp
                                    scaleY = weights.scaleUp
                                }
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Outlined.LightMode,
                    contentDescription = "Brightness",
                    tint = iconTint,
                    modifier = Modifier.size(Dimens.iconM)
                )
            }
        }
    }
}

/**
 * SeekRippleOverlay (Section 3.2 & 4.1).
 * Restores radial shockwave expansion via Canvas + GPU-transformed chevrons and underdamped text bounce.
 */
@Composable
private fun SeekRippleOverlay(
    isForward: Boolean,
    rippleAnchor: Offset,
    waveProgress: Float,
    overlayAlpha: Float,
    textScale: Float,
    displayString: String
) {
    if (overlayAlpha <= 0.001f || displayString.isEmpty()) return

    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    val chevronCycleProgress = if (reduceMotion) {
        0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "chevrons")
        val anim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = PlayerMotionMath.T_CHEVRON_CYCLE_S,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "chevronTime"
        )
        anim
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        if (!reduceMotion) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val halfWidth = size.width
                val fullWidth = halfWidth * 2f
                val localAnchorX = if (isForward) {
                    (rippleAnchor.x - halfWidth).coerceIn(0f, halfWidth)
                } else {
                    rippleAnchor.x.coerceIn(0f, halfWidth)
                }
                val rMin = PlayerMotionMath.computeRMin(fullWidth, size.height)
                val rMax = PlayerMotionMath.computeRMax(
                    tapX = rippleAnchor.x,
                    tapY = rippleAnchor.y,
                    width = fullWidth,
                    height = size.height,
                    isForward = isForward
                )
                val radius = PlayerMotionMath.radialExpansion(waveProgress, rMin, rMax)
                val waveAlpha = PlayerMotionMath.alphaDecay(waveProgress, aPeak = 0.14f) * overlayAlpha
                if (waveAlpha > 0.002f) {
                    drawCircle(
                        color = Color.White.copy(alpha = waveAlpha),
                        radius = radius,
                        center = Offset(localAnchorX, rippleAnchor.y.coerceIn(0f, size.height))
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                alpha = overlayAlpha
            }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((-4).dp)
            ) {
                for (idx in 0 until 3) {
                    val rawChevronAlpha = if (reduceMotion) 0.85f else PlayerMotionMath.chevronOpacity(idx, chevronCycleProgress, isForward)
                    val chevronAlpha = rawChevronAlpha * overlayAlpha
                    val chevronOffsetPx = if (reduceMotion) 0f else with(density) {
                        PlayerMotionMath.chevronMicroTranslationDp(rawChevronAlpha, isForward).dp.toPx()
                    }
                    Icon(
                        imageVector = if (isForward) Icons.AutoMirrored.Outlined.NavigateNext else Icons.AutoMirrored.Outlined.NavigateBefore,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(Dimens.iconL)
                            .graphicsLayer {
                                translationX = chevronOffsetPx
                                alpha = chevronAlpha
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing4))

            Text(
                text = displayString,
                style = PlayerTokens.Timecode.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                ),
                modifier = Modifier.graphicsLayer {
                    scaleX = textScale
                    scaleY = textScale
                }
            )
        }
    }
}
