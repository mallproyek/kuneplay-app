package com.kuneplay.app.ui.components

import android.graphics.BlurMaskFilter
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.TextPrimary

/**
 * Flagship Primary Action Button ("Play", "Resume", "Watch Live").
 * Sculpted Luminous Porcelain material intentionally distinct from translucent Liquid/Frosted Glass:
 * - High-contrast opaque pearl-ivory vertical luminance gradient for unmistakable hierarchy over any artwork
 * - Soft offset ambient cinema glow subtly borrowing the active artwork's palette
 * - Machined top specular bevel + magnetic tactile press-in (`0.965x`) with subtle 3D leverage tilt
 * - Live finger-tracked specular glint + forward Play-icon launch nudge on press
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    isAccentRed: Boolean = false,
    enabled: Boolean = true,
    isFaded: Boolean = false,
    iconSize: Dp = Dimens.iconM,
    fontSize: TextUnit = 15.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    ambientGlowColor: Color = Color.White,
    animatedLabel: Boolean = false,
    onClickLabel: String = text,
    debounceIntervalMs: Long = 300L
) {
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    var isPressed by remember { mutableStateOf(false) }
    var touchNormalized by remember { mutableStateOf(Offset(0.5f, 0.5f)) }

    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed && enabled) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            isPressed -> EuthopiarMotionTokens.SpringSnappy
            else -> EuthopiarMotionTokens.SpringPress
        },
        label = "primaryPorcelainPress"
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

    val contentColor = when {
        isFaded -> EuthopiarColors.TextWhite88
        isAccentRed -> TextPrimary
        else -> EuthopiarColors.TextDark
    }

    val surfaceBrush = remember(isAccentRed, isFaded) {
        when {
            isFaded -> Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.28f))
            )
            isAccentRed -> Brush.verticalGradient(
                listOf(lerp(Accent, Color.White, 0.08f), Accent, lerp(Accent, Color.Black, 0.14f))
            )
            else -> Brush.verticalGradient(
                0.0f to Color(0xFFFFFFFF),
                0.58f to Color(0xFFF6F8FC),
                1.0f to Color(0xFFE5E9F1)
            )
        }
    }

    val haloBaseColor = remember(ambientGlowColor, isAccentRed) {
        if (isAccentRed) {
            Accent
        } else {
            lerp(ambientGlowColor, Color.White, 0.52f)
        }
    }

    val borderModifier = if (isFaded) {
        Modifier.border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeFull)
    } else Modifier

    Row(
        modifier = modifier
            .zIndex(if (isPressed || pressProgress > 0.005f) 10f else 0f)
            .graphicsLayer {
                clip = false
                if (!reduceMotion && enabled) {
                    val p = pressProgress
                    val s = 1f - 0.035f * p
                    scaleX = s
                    scaleY = s
                    val dx = (touchNormalized.x - 0.5f).coerceIn(-0.5f, 0.5f)
                    val dy = (touchNormalized.y - 0.5f).coerceIn(-0.5f, 0.5f)
                    rotationY = dx * 3.8f * p
                    rotationX = -dy * 3.8f * p
                    cameraDistance = 12f * density
                }
            }
            .drawWithCache {
                val w = size.width
                val h = size.height
                val radiusPx = h * 0.5f
                val glowBlurPx = 15.dp.toPx().coerceAtLeast(1f)
                val contactBlurPx = 4.5.dp.toPx().coerceAtLeast(1f)
                val glowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    maskFilter = BlurMaskFilter(glowBlurPx, BlurMaskFilter.Blur.NORMAL)
                }
                val contactPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    maskFilter = BlurMaskFilter(contactBlurPx, BlurMaskFilter.Blur.NORMAL)
                }
                val glowDropPx = 4.dp.toPx()
                val contactDropPx = 1.5.dp.toPx()

                onDrawWithContent {
                    if (!isFaded && w >= 2f && h >= 2f) {
                        val p = pressProgress.coerceIn(0f, 1f)
                        val spreadPx = 2.dp.toPx() * p
                        glowPaint.color = haloBaseColor.copy(
                            alpha = (0.22f + 0.14f * p).coerceIn(0f, 0.42f)
                        ).toArgb()
                        contactPaint.color = Color.Black.copy(
                            alpha = (0.26f - 0.06f * p).coerceIn(0.14f, 0.30f)
                        ).toArgb()
                        drawIntoCanvas { canvas ->
                            val native = canvas.nativeCanvas
                            native.drawRoundRect(
                                -spreadPx,
                                glowDropPx,
                                w + spreadPx,
                                h + glowDropPx + spreadPx,
                                radiusPx,
                                radiusPx,
                                glowPaint
                            )
                            native.drawRoundRect(
                                0f,
                                contactDropPx,
                                w,
                                h + contactDropPx,
                                radiusPx,
                                radiusPx,
                                contactPaint
                            )
                        }
                    }
                    drawContent()
                }
            }
            .height(Dimens.buttonHeight)
            .defaultMinSize(minWidth = 120.dp)
            .clip(ShapeFull)
            .background(surfaceBrush)
            .then(borderModifier)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val outline = ShapeFull.createOutline(size, layoutDirection, this)
                val path = Path().apply { addOutline(outline) }
                val rimStrokePx = 0.9.dp.toPx()
                val bevelBrush = Brush.verticalGradient(
                    0.0f to Color.White.copy(alpha = if (isAccentRed) 0.36f else 0.96f),
                    0.42f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = if (isAccentRed) 0.22f else 0.10f)
                )
                onDrawWithContent {
                    val p = pressProgress.coerceIn(0f, 1f)
                    if (!isFaded && p > 0.002f && w >= 2f && h >= 2f) {
                        val cx = w * touchNormalized.x.coerceIn(0f, 1f)
                        val cy = h * touchNormalized.y.coerceIn(0f, 1f)
                        clipPath(path) {
                            // Subtle machined porcelain luster bloom tracking thumb contact
                            drawRect(
                                brush = Brush.radialGradient(
                                    0.0f to Color.White.copy(alpha = (if (isAccentRed) 0.28f else 0.48f) * p),
                                    0.55f to Color.White.copy(alpha = (if (isAccentRed) 0.10f else 0.16f) * p),
                                    1.0f to Color.Transparent,
                                    center = Offset(cx, cy),
                                    radius = (maxOf(w, h) * 0.85f).coerceAtLeast(24f)
                                )
                            )
                            if (!isAccentRed) {
                                // Micro physical depth darkening around outer edges when depressed
                                drawRect(color = Color(0xFF0A0C12).copy(alpha = 0.045f * p))
                            }
                        }
                    }
                    drawContent()
                    if (!isFaded && w >= 2f && h >= 2f) {
                        clipPath(path) {
                            drawPath(
                                path = path,
                                brush = bevelBrush,
                                style = Stroke(width = rimStrokePx * 2f)
                            )
                        }
                    }
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = onClickLabel,
                onClick = debouncedOnClick
            )
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val exitSlopPx = 28.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val h = size.height.coerceAtLeast(1).toFloat()
                    touchNormalized = Offset(
                        x = (down.position.x / w).coerceIn(0f, 1f),
                        y = (down.position.y / h).coerceIn(0f, 1f)
                    )
                    isPressed = true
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
                            if (px < -exitSlopPx || px > w + exitSlopPx ||
                                py < -exitSlopPx || py > h + exitSlopPx
                            ) {
                                break
                            }
                            touchNormalized = Offset(
                                x = (px / w).coerceIn(0f, 1f),
                                y = (py / h).coerceIn(0f, 1f)
                            )
                        }
                    } finally {
                        isPressed = false
                    }
                }
            }
            .tvFocusable(shape = ShapeFull)
            .padding(horizontal = Dimens.spacing20),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .padding(end = Dimens.spacing8)
                    .size(iconSize)
                    .graphicsLayer {
                        if (!reduceMotion && enabled) {
                            val p = pressProgress
                            translationX = 3.dp.toPx() * p
                            val s = 1f + 0.08f * p
                            scaleX = s
                            scaleY = s
                        }
                    }
            )
        }
        if (animatedLabel) {
            AnimatedContent(
                targetState = text,
                transitionSpec = {
                    val transition = if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn(tween(Motion.DurationMicro)) togetherWith fadeOut(tween(Motion.DurationMicro))
                    }
                    transition using SizeTransform(clip = false)
                },
                label = "primaryButtonLabelTransition",
                modifier = Modifier.weight(1f, fill = false)
            ) { label ->
                Text(
                    text = label,
                    style = AppTypography.labelLarge.copy(fontSize = fontSize),
                    fontWeight = fontWeight,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        if (!reduceMotion && enabled) {
                            translationX = 1.2.dp.toPx() * pressProgress
                        }
                    }
                )
            }
        } else {
            Text(
                text = text,
                style = AppTypography.labelLarge.copy(fontSize = fontSize),
                fontWeight = fontWeight,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .graphicsLayer {
                        if (!reduceMotion && enabled) {
                            translationX = 1.2.dp.toPx() * pressProgress
                        }
                    }
            )
        }
    }
}

