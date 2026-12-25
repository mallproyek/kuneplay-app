package com.kuneplay.app.ui.tv

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.tv.TvPairUriData
import com.kuneplay.app.data.tv.TvPairUriParser
import com.kuneplay.app.data.tv.TvRemoteMode
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.appleFrostedEdgeIllumination
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

enum class DPadZone(val command: String) {
    UP("dpad_up"),
    DOWN("dpad_down"),
    LEFT("dpad_left"),
    RIGHT("dpad_right"),
    CENTER("dpad_center")
}

internal fun resolveDPadZone(
    dx: Float,
    dy: Float,
    centerRadiusPx: Float,
    outerRadiusPx: Float
): DPadZone? {
    val distance = hypot(dx, dy)
    if (distance > outerRadiusPx) return null
    if (distance <= centerRadiusPx) return DPadZone.CENTER

    val angleDeg = atan2(dy.toDouble(), dx.toDouble()) * (180.0 / PI)
    return when {
        angleDeg >= -45.0 && angleDeg < 45.0 -> DPadZone.RIGHT
        angleDeg >= 45.0 && angleDeg < 135.0 -> DPadZone.DOWN
        angleDeg >= -135.0 && angleDeg < -45.0 -> DPadZone.UP
        else -> DPadZone.LEFT
    }
}

@Composable
fun SculptedCircularDPad(
    onDirection: (String) -> Unit,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val coroutineScope = rememberCoroutineScope()

    val currentOnDirection by rememberUpdatedState(onDirection)
    val currentOnSelect by rememberUpdatedState(onSelect)

    val outerDiameter = 228.dp
    val centerDiameter = 84.dp
    val density = LocalDensity.current
    val centerRadiusPx = with(density) { (centerDiameter / 2).toPx() }

    var activeZone by remember { mutableStateOf<DPadZone?>(null) }
    var lastDirectionalZone by remember { mutableStateOf<DPadZone?>(null) }

    val isDirectionalActive = activeZone != null && activeZone != DPadZone.CENTER
    val wedgeAlpha by animateFloatAsState(
        targetValue = if (isDirectionalActive) 1f else 0f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(
                durationMillis = if (isDirectionalActive) 90 else 170,
                easing = Motion.EaseOutQuint
            )
        },
        label = "dpadWedgeAlpha"
    )
    val okScale by animateFloatAsState(
        targetValue = if (activeZone == DPadZone.CENTER && !reduceMotion) 0.93f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "dpadOkScale"
    )

    val ringFill = if (isLiquidGlass) Color.White.copy(alpha = 0.08f) else EuthopiarColors.SurfaceSubtle
    val edgeMod = if (isLiquidGlass) {
        Modifier.liquidGlassButtonEdgeOverlay(shape = CircleShape, isAmoled = isAmoled)
    } else {
        Modifier.appleFrostedEdgeIllumination(
            shape = CircleShape,
            isAmoled = isAmoled,
            borderWidth = EuthopiarGlassTokens.HairlineWidth,
            borderColorOverride = EuthopiarGlassTokens.HairlineBorder,
            showBodySheen = true,
            showInnerTopGlow = true
        )
    }

    Box(
        modifier = modifier
            .size(outerDiameter)
            .clip(CircleShape)
            .background(ringFill, CircleShape)
            .then(edgeMod)
            .pointerInput(centerRadiusPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val actualOuterRadiusPx = minOf(size.width, size.height) / 2f
                    val zone = resolveDPadZone(
                        dx = down.position.x - cx,
                        dy = down.position.y - cy,
                        centerRadiusPx = centerRadiusPx,
                        outerRadiusPx = actualOuterRadiusPx
                    ) ?: return@awaitEachGesture

                    down.consume()
                    activeZone = zone
                    if (zone != DPadZone.CENTER) {
                        lastDirectionalZone = zone
                    }
                    try {
                        haptic.performHapticFeedback(
                            if (zone == DPadZone.CENTER) HapticFeedbackType.LongPress
                            else HapticFeedbackType.TextHandleMove
                        )
                    } catch (_: Exception) {}

                    if (zone == DPadZone.CENTER) {
                        currentOnSelect()
                    } else {
                        currentOnDirection(zone.command)
                    }

                    val repeatJob = if (zone != DPadZone.CENTER) {
                        coroutineScope.launch {
                            delay(360L)
                            while (isActive) {
                                currentOnDirection(zone.command)
                                try {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } catch (_: Exception) {}
                                delay(130L)
                            }
                        }
                    } else null

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val pointer = event.changes.firstOrNull { it.id == down.id }
                            if (pointer == null || !pointer.pressed) break
                            pointer.consume()
                            val dist = hypot(pointer.position.x - cx, pointer.position.y - cy)
                            if (dist > actualOuterRadiusPx * 1.25f) break
                        }
                    } finally {
                        repeatJob?.cancel()
                        activeZone = null
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Illuminated active quadrant annular arc inside ring track
        Canvas(modifier = Modifier.fillMaxSize()) {
            val z = if (isDirectionalActive) activeZone else lastDirectionalZone
            if (z != null && z != DPadZone.CENTER && wedgeAlpha > 0.005f) {
                val startAngle = when (z) {
                    DPadZone.RIGHT -> -45f
                    DPadZone.DOWN -> 45f
                    DPadZone.LEFT -> 135f
                    DPadZone.UP -> -135f
                    DPadZone.CENTER -> 0f
                }
                val outerR = minOf(size.width, size.height) / 2f
                val innerR = centerRadiusPx.coerceAtMost(outerR * 0.6f)
                val trackWidth = (outerR - innerR).coerceAtLeast(1f)
                val midR = (outerR + innerR) / 2f
                drawArc(
                    color = Color.White.copy(alpha = 0.14f * wedgeAlpha),
                    startAngle = startAngle,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(size.width / 2f - midR, size.height / 2f - midR),
                    size = Size(midR * 2f, midR * 2f),
                    style = Stroke(width = trackWidth, cap = StrokeCap.Butt)
                )
            }
        }

        // Directional Chevrons at N / S / E / W
        DPadChevron(
            icon = Icons.Outlined.KeyboardArrowUp,
            contentDescription = "Up",
            active = activeZone == DPadZone.UP,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp)
        )
        DPadChevron(
            icon = Icons.Outlined.KeyboardArrowDown,
            contentDescription = "Down",
            active = activeZone == DPadZone.DOWN,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp)
        )
        DPadChevron(
            icon = Icons.Outlined.KeyboardArrowLeft,
            contentDescription = "Left",
            active = activeZone == DPadZone.LEFT,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 18.dp)
        )
        DPadChevron(
            icon = Icons.Outlined.KeyboardArrowRight,
            contentDescription = "Right",
            active = activeZone == DPadZone.RIGHT,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 18.dp)
        )

        // Elevated White OK Core
        Box(
            modifier = Modifier
                .size(centerDiameter)
                .graphicsLayer {
                    scaleX = okScale
                    scaleY = okScale
                }
                .clip(CircleShape)
                .background(Color.White, CircleShape)
                .border(1.dp, Color.Black.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "OK",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = EuthopiarColors.TextDark
                )
            )
        }
    }
}

@Composable
private fun DPadChevron(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val tint by animateColorAsState(
        targetValue = if (active) Color.White else EuthopiarColors.TextWhite88,
        animationSpec = if (reduceMotion) snap() else tween(110, easing = Motion.EaseOutQuint),
        label = "dpadChevronTint"
    )
    val scale by animateFloatAsState(
        targetValue = if (active && !reduceMotion) 1.12f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "dpadChevronScale"
    )
    Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(28.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    )
}

@Composable
fun GestureTrackpadSurface(
    onDirection: (String) -> Unit,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val density = LocalDensity.current
    val stepPx = with(density) { 44.dp.toPx() }

    val currentOnDirection by rememberUpdatedState(onDirection)
    val currentOnSelect by rememberUpdatedState(onSelect)

    var lastPulseDirection by remember { mutableStateOf<DPadZone?>(null) }
    val shape = RoundedCornerShape(28.dp)
    val fill = if (isLiquidGlass) Color.White.copy(alpha = 0.08f) else EuthopiarColors.SurfaceSubtle
    val edgeMod = if (isLiquidGlass) {
        Modifier.liquidGlassButtonEdgeOverlay(shape = shape, isAmoled = isAmoled)
    } else {
        Modifier.appleFrostedEdgeIllumination(
            shape = shape,
            isAmoled = isAmoled,
            borderWidth = EuthopiarGlassTokens.HairlineWidth,
            borderColorOverride = EuthopiarGlassTokens.HairlineBorder,
            showBodySheen = true,
            showInnerTopGlow = true
        )
    }

    LaunchedEffect(lastPulseDirection) {
        if (lastPulseDirection != null) {
            delay(180L)
            lastPulseDirection = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(228.dp)
            .clip(shape)
            .background(fill, shape)
            .then(edgeMod)
            .pointerInput(stepPx) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val downPos = down.position
                    var movedBeyondSlop = false
                    var accX = 0f
                    var accY = 0f

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val pointer = event.changes.firstOrNull { it.id == down.id }
                        if (pointer == null || !pointer.pressed) break
                        val delta = pointer.positionChange()
                        pointer.consume()

                        if (!movedBeyondSlop) {
                            val totalDx = pointer.position.x - downPos.x
                            val totalDy = pointer.position.y - downPos.y
                            if (hypot(totalDx, totalDy) > touchSlop) {
                                movedBeyondSlop = true
                                accX = totalDx
                                accY = totalDy
                            }
                        } else {
                            accX += delta.x
                            accY += delta.y
                        }

                        if (movedBeyondSlop) {
                            while (abs(accX) >= stepPx || abs(accY) >= stepPx) {
                                if (abs(accX) >= abs(accY)) {
                                    if (accX > 0f) {
                                        accX -= stepPx
                                        lastPulseDirection = DPadZone.RIGHT
                                        currentOnDirection(DPadZone.RIGHT.command)
                                    } else {
                                        accX += stepPx
                                        lastPulseDirection = DPadZone.LEFT
                                        currentOnDirection(DPadZone.LEFT.command)
                                    }
                                    accY *= 0.35f
                                } else {
                                    if (accY > 0f) {
                                        accY -= stepPx
                                        lastPulseDirection = DPadZone.DOWN
                                        currentOnDirection(DPadZone.DOWN.command)
                                    } else {
                                        accY += stepPx
                                        lastPulseDirection = DPadZone.UP
                                        currentOnDirection(DPadZone.UP.command)
                                    }
                                    accX *= 0.35f
                                }
                                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                            }
                        }
                    }

                    if (!movedBeyondSlop) {
                        lastPulseDirection = DPadZone.CENTER
                        try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                        currentOnSelect()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Minimal directional affordance micro-dots
        TrackpadPulseDot(
            active = lastPulseDirection == DPadZone.UP,
            baseSize = 4.dp,
            activeSize = 6.dp,
            inactiveColor = EuthopiarColors.TextWhite42,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 14.dp)
        )
        TrackpadPulseDot(
            active = lastPulseDirection == DPadZone.DOWN,
            baseSize = 4.dp,
            activeSize = 6.dp,
            inactiveColor = EuthopiarColors.TextWhite42,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
        )
        TrackpadPulseDot(
            active = lastPulseDirection == DPadZone.LEFT,
            baseSize = 4.dp,
            activeSize = 6.dp,
            inactiveColor = EuthopiarColors.TextWhite42,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp)
        )
        TrackpadPulseDot(
            active = lastPulseDirection == DPadZone.RIGHT,
            baseSize = 4.dp,
            activeSize = 6.dp,
            inactiveColor = EuthopiarColors.TextWhite42,
            reduceMotion = reduceMotion,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
        )
        TrackpadPulseDot(
            active = lastPulseDirection == DPadZone.CENTER,
            baseSize = 7.dp,
            activeSize = 12.dp,
            inactiveColor = Color.White.copy(alpha = 0.22f),
            reduceMotion = reduceMotion
        )
    }
}

@Composable
private fun TrackpadPulseDot(
    active: Boolean,
    baseSize: androidx.compose.ui.unit.Dp,
    activeSize: androidx.compose.ui.unit.Dp,
    inactiveColor: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val dotColor by animateColorAsState(
        targetValue = if (active) Color.White else inactiveColor,
        animationSpec = if (reduceMotion) snap() else tween(140, easing = Motion.EaseOutQuint),
        label = "trackpadDotColor"
    )
    val scale by animateFloatAsState(
        targetValue = if (active && !reduceMotion) (activeSize / baseSize) else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "trackpadDotScale"
    )
    Box(
        modifier = modifier
            .size(baseSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(dotColor)
    )
}

@Composable
fun TvRemoteModeToggle(
    mode: TvRemoteMode,
    onModeSelected: (TvRemoteMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val options = listOf(TvRemoteMode.DPAD to "D-Pad", TvRemoteMode.TOUCHPAD to "Touchpad")

    Row(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(EuthopiarColors.SurfaceSubtle)
            .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, CircleShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (itemMode, label) ->
            val selected = mode == itemMode
            val bg by animateColorAsState(
                targetValue = if (selected) Color.White else Color.Transparent,
                animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                label = "remoteModeBg"
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(bg, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = { onModeSelected(itemMode) }
                    )
                    .padding(horizontal = Dimens.spacing16),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = if (selected) EuthopiarColors.TextDark else EuthopiarColors.TextWhite72
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun TvVolumeRockerBar(
    onCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val fill = if (isLiquidGlass) Color.White.copy(alpha = 0.08f) else EuthopiarColors.SurfaceSubtle
    val edgeMod = if (isLiquidGlass) {
        Modifier.liquidGlassButtonEdgeOverlay(shape = CircleShape, isAmoled = isAmoled)
    } else {
        Modifier.appleFrostedEdgeIllumination(
            shape = CircleShape,
            isAmoled = isAmoled,
            borderWidth = EuthopiarGlassTokens.HairlineWidth,
            borderColorOverride = EuthopiarGlassTokens.HairlineBorder,
            showBodySheen = true,
            showInnerTopGlow = true
        )
    }

    Row(
        modifier = modifier
            .height(52.dp)
            .clip(CircleShape)
            .background(fill, CircleShape)
            .then(edgeMod),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RepeatableVolumeSegment(
            icon = LucideIcons.VolumeDown,
            label = "Vol -",
            contentDescription = "Volume Down",
            repeatable = true,
            onTrigger = { onCommand("volume_down") },
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
        Box(
            modifier = Modifier
                .width(EuthopiarGlassTokens.HairlineWidth)
                .height(22.dp)
                .background(EuthopiarGlassTokens.HairlineDivider)
        )
        RepeatableVolumeSegment(
            icon = LucideIcons.VolumeMute,
            label = "Mute",
            contentDescription = "Mute TV",
            repeatable = false,
            onTrigger = { onCommand("volume_mute") },
            modifier = Modifier.weight(0.9f).fillMaxHeight()
        )
        Box(
            modifier = Modifier
                .width(EuthopiarGlassTokens.HairlineWidth)
                .height(22.dp)
                .background(EuthopiarGlassTokens.HairlineDivider)
        )
        RepeatableVolumeSegment(
            icon = LucideIcons.VolumeUp,
            label = "Vol +",
            contentDescription = "Volume Up",
            repeatable = true,
            onTrigger = { onCommand("volume_up") },
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
    }
}

@Composable
private fun RepeatableVolumeSegment(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    repeatable: Boolean,
    onTrigger: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .background(if (pressed) Color.White.copy(alpha = 0.12f) else Color.Transparent)
            .pointerInput(repeatable) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                    onTrigger()
                    val job = if (repeatable) {
                        coroutineScope.launch {
                            delay(320L)
                            while (isActive) {
                                onTrigger()
                                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                delay(140L)
                            }
                        }
                    } else null
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val p = event.changes.firstOrNull { it.id == down.id }
                            if (p == null || !p.pressed) break
                            p.consume()
                        }
                    } finally {
                        job?.cancel()
                        pressed = false
                    }
                }
            },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(Dimens.iconS)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp,
                color = EuthopiarColors.TextWhite88
            ),
            maxLines = 1
        )
    }
}

@Composable
fun TvPinOtpInput(
    pin: String,
    onPinChange: (String) -> Unit,
    onComplete: (String) -> Unit,
    onQrUriPasted: (TvPairUriData) -> Unit,
    autoFocus: Boolean = true,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            delay(120L)
            runCatching { focusRequester.requestFocus() }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { runCatching { focusRequester.requestFocus() } }
            )
    ) {
        // Hidden input field captures keyboard + paste cleanly
        BasicTextField(
            value = pin,
            onValueChange = { raw ->
                val uriParsed = TvPairUriParser.parse(raw)
                if (uriParsed != null) {
                    onQrUriPasted(uriParsed)
                    return@BasicTextField
                }
                val digits = raw.filter { it.isDigit() }.take(6)
                onPinChange(digits)
                if (digits.length == 6 && digits != pin) {
                    onComplete(digits)
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (pin.length == 6) onComplete(pin)
                }
            ),
            cursorBrush = SolidColor(Color.Transparent),
            modifier = Modifier
                .size(1.dp)
                .alpha(0f)
                .focusRequester(focusRequester)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (index in 0 until 6) {
                if (index == 3) {
                    Spacer(modifier = Modifier.width(Dimens.spacing4))
                }
                val ch = pin.getOrNull(index)?.toString().orEmpty()
                val isCurrent = index == pin.length.coerceAtMost(5)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (ch.isNotEmpty()) Color.White.copy(alpha = 0.11f) else EuthopiarColors.SurfaceSubtle)
                        .border(
                            width = if (isCurrent) Dimens.StrokeWidth else EuthopiarGlassTokens.HairlineWidth,
                            color = if (isCurrent) EuthopiarColors.HairlineBorderActive else EuthopiarGlassTokens.HairlineBorder,
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ch.ifEmpty { "·" },
                        style = TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp,
                            color = if (ch.isNotEmpty()) Color.White else EuthopiarColors.TextWhite38
                        ).tabularNumbers()
                    )
                }
            }
        }
    }
}
