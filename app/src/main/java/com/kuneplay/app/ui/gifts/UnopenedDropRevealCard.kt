package com.kuneplay.app.ui.gifts

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.core.gifts.GiftGrantRecord
import com.kuneplay.app.ui.components.PrimaryButton
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.adaptiveGlassSurface
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

private val DropSheetShape = RoundedCornerShape(24.dp)

/**
 * Clean v5 sealed-drop sheet with a scroll-safe 0.6s press-and-hold fill bar.
 * Reads animation progress purely in draw/graphicsLayer phases for zero per-frame recomposition,
 * and falls back cleanly to single-tap unwrap when Reduce Motion is enabled.
 */
@Composable
internal fun UnopenedDropRevealCard(
    grant: GiftGrantRecord,
    isUnwrapping: Boolean,
    hazeState: HazeState?,
    onChooseRewards: () -> Unit,
    onRequestUnwrap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val accent = remember(grant.categoryEnum, grant.presentation.accentHex) {
        categoryAccentColor(grant.categoryEnum, grant.presentation.accentHex)
    }
    val holdProgress = remember(grant.id) { Animatable(0f) }
    var isHolding by remember(grant.id) { mutableStateOf(false) }
    var didFireCommit by remember(grant.id) { mutableStateOf(false) }
    val latestOnUnwrap by rememberUpdatedState(onRequestUnwrap)
    val latestIsUnwrapping by rememberUpdatedState(isUnwrapping)

    val invertBarText by remember(grant.id) {
        derivedStateOf { isUnwrapping || holdProgress.value >= 0.50f }
    }

    LaunchedEffect(isUnwrapping) {
        if (!isUnwrapping && didFireCommit) {
            didFireCommit = false
            if (reduceMotion) holdProgress.snapTo(0f)
            else holdProgress.animateTo(0f, tween(260, easing = Motion.EaseOutQuint))
        }
    }

    val barScale by animateFloatAsState(
        targetValue = if (isHolding && !isUnwrapping) 0.975f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "dropHoldScale",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(DropSheetShape)
            .background(if (isAmoled) Color(0xFF0A0B0F) else Color.White.copy(alpha = 0.045f))
            .adaptiveGlassSurface(
                shape = DropSheetShape,
                cornerRadius = 24.dp,
                hazeState = hazeState,
                appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                isAmoled = isAmoled,
            )
            .drawWithContent {
                drawContent()
                val r = 24.dp.toPx()
                drawRoundRect(
                    color = accent.copy(alpha = 0.24f + 0.34f * holdProgress.value),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 0.75.dp.toPx()),
                )
            }
            .padding(16.dp),
    ) {
        Text(
            text = grant.title,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 16.5.sp,
                letterSpacing = (-0.25).sp,
                color = Color.White,
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        val note = grant.creatorNote?.trim().orEmpty()
        if (note.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = note,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = EuthopiarColors.TextWhite72,
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (grant.hasPendingChoices) {
                    "Pick the cosmetics you want to unlock."
                } else if (reduceMotion) {
                    "Tap below to open your drop."
                } else {
                    "Hold below to open your drop."
                },
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = EuthopiarColors.TextWhite72,
                ),
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (grant.hasPendingChoices) {
            PrimaryButton(
                text = "Choose Rewards",
                ambientGlowColor = accent,
                onClick = onChooseRewards,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            val actionLabel = when {
                isUnwrapping -> "Opening…"
                isHolding -> "Keep holding…"
                reduceMotion -> "Tap to open"
                else -> "Hold to open"
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .graphicsLayer {
                        scaleX = barScale
                        scaleY = barScale
                    }
                    .clip(ShapeFull)
                    .background(Color.White.copy(alpha = 0.085f))
                    .semantics {
                        role = Role.Button
                        contentDescription = actionLabel
                    }
                    .pointerInput(grant.id, reduceMotion) {
                        val slop = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (latestIsUnwrapping) return@awaitEachGesture

                            if (reduceMotion) {
                                val up = waitForUpOrCancellation()
                                if (up != null && !latestIsUnwrapping) {
                                    didFireCommit = true
                                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Throwable) {}
                                    latestOnUnwrap()
                                }
                                return@awaitEachGesture
                            }

                            isHolding = true
                            var committed = false
                            var midTicked = false
                            val fillJob = scope.launch {
                                holdProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 600, easing = Motion.EaseOutQuint),
                                ) {
                                    if (!midTicked && value >= 0.48f) {
                                        midTicked = true
                                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                                    }
                                }
                                if (holdProgress.value >= 0.99f && !latestIsUnwrapping) {
                                    committed = true
                                    didFireCommit = true
                                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Throwable) {}
                                    latestOnUnwrap()
                                }
                            }
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed || change.isConsumed) break
                                    if ((change.position - down.position).getDistance() > slop) break
                                }
                            } finally {
                                isHolding = false
                                if (!committed) {
                                    fillJob.cancel()
                                    scope.launch {
                                        holdProgress.animateTo(0f, tween(240, easing = Motion.EaseOutQuint))
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                // GPU-scaled white fill track (zero layout pass per frame)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = if (isUnwrapping) 1f else holdProgress.value.coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .background(Color.White),
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isUnwrapping) {
                        CircularProgressIndicator(
                            color = EuthopiarColors.TextDark,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = actionLabel,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.5.sp,
                            color = if (invertBarText) EuthopiarColors.TextDark else Color.White,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
