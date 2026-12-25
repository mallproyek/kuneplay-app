package com.kuneplay.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kuneplay.app.ui.theme.*

/**
 * Standard token-based Tab Row:
 * - Left-aligned labels spaced 20dp apart with 16dp horizontal padding and >=48dp touch height.
 * - GPU Canvas sliding 1.5dp underline (zero per-frame relayout) honoring LocalReduceMotion.
 * - 0.5dp hairline divider sitting below the underline across full width.
 */
@Composable
fun AppTabRow(
    tabs: List<String>,
    selectedTabIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
    contentColor: Color = Color.White,
    indicatorColor: Color = Color.White
) {
    val density = LocalDensity.current
    val tabOffsetsPx = remember { mutableStateMapOf<Int, Float>() }
    val tabWidthsPx = remember { mutableStateMapOf<Int, Float>() }

    val activeOffsetPx = tabOffsetsPx[selectedTabIndex] ?: 0f
    val activeWidthPx = tabWidthsPx[selectedTabIndex] ?: 0f
    var hasMeasured by remember { mutableStateOf(false) }

    LaunchedEffect(activeWidthPx) {
        if (activeWidthPx > 0f) {
            hasMeasured = true
        }
    }

    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current

    val animatedOffsetPx by animateFloatAsState(
        targetValue = activeOffsetPx,
        animationSpec = if (reduceMotion || !hasMeasured) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "tabIndicatorOffsetPx"
    )
    val animatedWidthPx by animateFloatAsState(
        targetValue = activeWidthPx,
        animationSpec = if (reduceMotion || !hasMeasured) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "tabIndicatorWidthPx"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor)
    ) {
        val tabScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(tabScrollState)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.spacing16),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing20)
            ) {
                tabs.forEachIndexed { index, title ->
                    val isSelected = selectedTabIndex == index
                    val interactionSource = remember { MutableInteractionSource() }
                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) contentColor else EuthopiarColors.TextWhite54,
                        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint),
                        label = "tabTextColor_$index"
                    )

                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
                            .onGloballyPositioned { coordinates ->
                                val pos = coordinates.positionInParent()
                                tabOffsetsPx[index] = pos.x
                                tabWidthsPx[index] = coordinates.size.width.toFloat()
                            }
                            .tvFocusable(shape = ShapeS, focusedScale = 1.02f)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    } catch (_: Throwable) {}
                                    onTabSelected(index)
                                }
                            )
                            .semantics {
                                this.role = Role.Tab
                                this.selected = isSelected
                            }
                            .padding(vertical = Dimens.spacing12),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = title,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = AppTypography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                color = textColor
                            )
                        )
                    }
                }
            }

            // GPU-rendered active indicator line resting directly on top of the hairline divider
            val indicatorHeightPx = with(density) { Dimens.StrokeWidthEmphasized.toPx() }
            val startPadPx = with(density) { Dimens.spacing16.toPx() }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.StrokeWidthEmphasized)
            ) {
                if (animatedWidthPx > 0f) {
                    drawRoundRect(
                        color = indicatorColor,
                        topLeft = Offset(startPadPx + animatedOffsetPx, 0f),
                        size = Size(animatedWidthPx, indicatorHeightPx),
                        cornerRadius = CornerRadius(indicatorHeightPx / 2f, indicatorHeightPx / 2f)
                    )
                }
            }
        }

        // Full-width 0.5dp hairline divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.HairlineWidth)
                .background(EuthopiarColors.HairlineDivider)
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0B0B0F)
@Composable
private fun AppTabRowPreview() {
    AppTabRow(
        tabs = listOf("Episodes", "More Like This", "Details"),
        selectedTabIndex = 0,
        onTabSelected = {}
    )
}
