package com.kuneplay.app.ui.details.downloads

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.Motion

/**
 * Editorial text-only tabs row:
 * - Tabs: "All", "P2P", "Direct" (13sp Medium), minimum 48dp touch height.
 * - Underline animates x-offset and width purely in GPU draw phase (`drawBehind`).
 * - 0.5dp hairline under full tab row, 1.5dp white underline on top.
 */
@Composable
fun DownloadTabs(
    tabs: List<DownloadTab>,
    selectedTab: DownloadTab,
    onTabSelected: (DownloadTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = isReduceMotion()

    var tabBounds by remember { mutableStateOf(mapOf<DownloadTab, Pair<Float, Float>>()) }

    val currentBounds = tabBounds[selectedTab] ?: Pair(0f, 0f)

    val animatedIndicatorOffset by animateFloatAsState(
        targetValue = currentBounds.first,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "tabIndicatorOffset"
    )

    val animatedIndicatorWidth by animateFloatAsState(
        targetValue = currentBounds.second,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "tabIndicatorWidth"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = DownloadTokens.tabGapAbove, bottom = DownloadTokens.tabGapBelow)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DownloadTokens.tabSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) DownloadTokens.textPrimary else DownloadTokens.textMuted,
                    animationSpec = if (reduceMotion) snap() else tween(
                        durationMillis = DownloadTokens.TAB_TEXT_COLOR_DURATION_MS,
                        easing = Motion.EaseOutQuint
                    ),
                    label = "tabTextColor_${tab.name}"
                )

                Box(
                    modifier = Modifier
                        .heightIn(min = Dimens.minTouchTarget)
                        .onGloballyPositioned { coordinates ->
                            val parent = coordinates.parentLayoutCoordinates
                            if (parent != null) {
                                val pos = coordinates.positionInParent()
                                val w = coordinates.size.width.toFloat()
                                val current = tabBounds[tab]
                                if (current == null || current.first != pos.x || current.second != w) {
                                    tabBounds = tabBounds + (tab to Pair(pos.x, w))
                                }
                            }
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onTabSelected(tab) }
                        )
                        .semantics {
                            this.role = Role.Tab
                            this.selected = isSelected
                        }
                        .padding(bottom = DownloadTokens.tabPaddingBottom),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Text(
                        text = tab.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = AppTypography.bodySmall.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = textColor
                        )
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(DownloadTokens.tabUnderlineHeight)
                .drawBehind {
                    drawRect(
                        color = DownloadTokens.hairline,
                        topLeft = Offset(0f, size.height - DownloadTokens.hairlineHeight.toPx()),
                        size = Size(size.width, DownloadTokens.hairlineHeight.toPx())
                    )
                    if (animatedIndicatorWidth > 0f) {
                        drawRect(
                            color = Color.White,
                            topLeft = Offset(animatedIndicatorOffset, 0f),
                            size = Size(animatedIndicatorWidth, size.height)
                        )
                    }
                }
        )
    }
}
