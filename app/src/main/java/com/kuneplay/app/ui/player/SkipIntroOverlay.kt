package com.kuneplay.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.HairlineWidth
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import kotlin.math.roundToInt

/**
 * Floating Skip Intro / Skip Outro capsule with a 6-second perimeter countdown line.
 * Compact 36dp visual pill centered inside a 48dp accessible hit box, outline icons,
 * tabular countdown numerals, and Reduce Motion support.
 */
@Composable
fun SkipIntroOverlay(
    visible: Boolean,
    isOutro: Boolean = false,
    skipLabel: String = if (isOutro) "Skip Outro" else "Skip Intro",
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val animProgress = remember { Animatable(1f) }
    val reduceMotion = LocalReduceMotion.current

    LaunchedEffect(visible) {
        if (visible) {
            animProgress.snapTo(1f)
            animProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 6000, easing = LinearEasing)
            )
            onDismiss()
        }
    }

    val remainingSeconds = (animProgress.value * 6f).roundToInt().coerceIn(0, 6)

    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) {
            fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            fadeIn(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)) +
                slideInHorizontally(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)) { -it / 2 }
        },
        exit = if (reduceMotion) {
            fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
        } else {
            fadeOut(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)) +
                slideOutHorizontally(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)) { -it / 2 }
        },
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.heightIn(min = Dimens.minTouchTarget),
            contentAlignment = Alignment.Center
        ) {
            val skipPressState = rememberLiquidPressState()
            val skipPressProgress = animateLiquidPressProgress(skipPressState.isPressed)
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .widthIn(max = 260.dp)
                    .playerPressable(
                        pressState = skipPressState,
                        role = Role.Button,
                        onClickLabel = skipLabel
                    ) { onSkip() }
                    .videoOverlayGlass(
                        shape = CircleShape,
                        pressState = skipPressState,
                        pressProgress = skipPressProgress
                    )
                    .drawWithContent {
                        drawContent()

                        val strokeWidth = Dimens.StrokeWidthEmphasized.toPx()
                        if (size.width > strokeWidth && size.height > strokeWidth) {
                            val halfStroke = strokeWidth / 2f
                            val arcW = size.width - strokeWidth
                            val arcH = size.height - strokeWidth
                            val cornerRadius = CornerRadius(arcH / 2f, arcH / 2f)

                            val perimeterPath = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        rect = Rect(Offset(halfStroke, halfStroke), Size(arcW, arcH)),
                                        cornerRadius = cornerRadius
                                    )
                                )
                            }

                            drawPath(
                                path = perimeterPath,
                                color = EuthopiarColors.HairlineBorder,
                                style = Stroke(width = strokeWidth)
                            )

                            if (animProgress.value > 0.005f) {
                                val pathMeasure = PathMeasure().apply {
                                    setPath(perimeterPath, forceClosed = true)
                                }
                                val activeLength = pathMeasure.length * animProgress.value
                                val activePath = Path()
                                pathMeasure.getSegment(0f, activeLength, activePath, startWithMoveTo = true)
                                drawPath(
                                    path = activePath,
                                    color = Color.White.copy(alpha = 0.90f),
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                        }
                    }
                    .padding(start = Dimens.spacing12, end = Dimens.spacing4),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = LucideIcons.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(Dimens.iconS)
                    )

                    Text(
                        text = skipLabel,
                        style = PlayerTokens.RowTitle.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(EuthopiarColors.HairlineBorder)
                            .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2)
                    ) {
                        Text(
                            text = "${remainingSeconds.coerceAtLeast(1)}s",
                            style = PlayerTokens.PillText.copy(fontSize = 11.sp),
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Spacer(
                        modifier = Modifier
                            .width(HairlineWidth)
                            .height(Dimens.spacing16)
                            .background(EuthopiarColors.HairlineBorder)
                    )

                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .playerPressable(
                                role = Role.Button,
                                onClickLabel = "Dismiss",
                                onClick = onDismiss
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.iconM)
                                .clip(CircleShape)
                                .background(EuthopiarColors.SurfacePressed),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss",
                                tint = EuthopiarColors.TextWhite82,
                                modifier = Modifier.size(Dimens.iconXS)
                            )
                        }
                    }
                }
            }
        }
    }
}
