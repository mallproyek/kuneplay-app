package com.kuneplay.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalHapticFeedbackEnabled
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Snapping horizontal wheel selector of text labels.
 *
 * Visual & Interactive Spec:
 * - Centered label: 20sp, SemiBold, alpha 1.0, with a subtle 3.5dp white indicator dot.
 * - Neighbors: smooth scale (0.72x) and alpha fade (0.42x) interpolated continuously via graphicsLayer.
 * - Optional top/bottom 0.5dp gradient hairlines framing the band.
 * - Snaps smoothly using rememberSnapFlingBehavior with SnapPosition.Center.
 * - Content padding enables first and last items to reach exact center.
 * - Haptic feedback: one soft tick per centered index change during scrolling.
 * - Settled callback: onSelected is invoked only once a user-initiated scroll has settled.
 */
@Composable
fun SnapWheelSelector(
    options: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showBoundaryHairlines: Boolean = true
) {
    if (options.isEmpty()) return

    val itemWidth = 104.dp
    val density = LocalDensity.current
    val itemWidthPx = with(density) { itemWidth.toPx() }
    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val hapticFeedback = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticFeedbackEnabled.current
    val view = LocalView.current

    val initialIndex = remember { selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)) }
    val lazyListState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val snapFlingBehavior = rememberSnapFlingBehavior(
        lazyListState = lazyListState,
        snapPosition = SnapPosition.Center
    )

    // Compute the centered item index from lazyListState.layoutInfo inside derivedStateOf
    val centeredIndex by remember(lazyListState, options.size) {
        derivedStateOf {
            val layoutInfo = lazyListState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) return@derivedStateOf selectedIndex.coerceIn(0, options.size - 1)

            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
            visibleItems.minByOrNull { item ->
                val itemCenter = item.offset + item.size / 2f
                abs(itemCenter - viewportCenter)
            }?.index ?: selectedIndex.coerceIn(0, options.size - 1)
        }
    }

    // Haptics: trigger one soft tick per index change during scrolling (no repeats)
    var lastHapticIndex by remember { mutableIntStateOf(selectedIndex) }
    LaunchedEffect(centeredIndex, lazyListState.isScrollInProgress) {
        if (lazyListState.isScrollInProgress && centeredIndex != lastHapticIndex) {
            lastHapticIndex = centeredIndex
            if (hapticsEnabled) {
                if (android.os.Build.VERSION.SDK_INT >= 34) {
                    try {
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.SEGMENT_TICK)
                    } catch (_: Throwable) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                } else {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
    }

    // Call onSelected only once a USER-INITIATED scroll has settled on a new index
    var hasUserScrolled by remember { mutableStateOf(false) }
    var hasUserInteracted by remember { mutableStateOf(false) }
    var previousOptionsSize by remember { mutableIntStateOf(options.size) }
    var isProgrammaticScroll by remember { mutableStateOf(false) }

    LaunchedEffect(lazyListState.isScrollInProgress) {
        if (lazyListState.isScrollInProgress) {
            if (!isProgrammaticScroll) {
                hasUserScrolled = true
                hasUserInteracted = true
            }
        } else if (hasUserScrolled) {
            hasUserScrolled = false
            val settled = centeredIndex
            if (settled in options.indices && settled != selectedIndex) {
                onSelected(settled)
            }
        }
    }

    // External selectedIndex or options-list changes: snap cleanly on first load before user input
    LaunchedEffect(selectedIndex, options.size) {
        if (selectedIndex !in options.indices) {
            previousOptionsSize = options.size
            return@LaunchedEffect
        }
        val optionsCountChanged = options.size != previousOptionsSize
        previousOptionsSize = options.size

        if (!hasUserInteracted || optionsCountChanged) {
            if (centeredIndex != selectedIndex || optionsCountChanged) {
                isProgrammaticScroll = true
                try {
                    lastHapticIndex = selectedIndex
                    lazyListState.scrollToItem(selectedIndex)
                } finally {
                    isProgrammaticScroll = false
                }
            }
            return@LaunchedEffect
        }

        if (centeredIndex == selectedIndex) return@LaunchedEffect
        if (lazyListState.isScrollInProgress) return@LaunchedEffect

        isProgrammaticScroll = true
        try {
            val layoutInfo = lazyListState.layoutInfo
            val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
            val delta = if (itemInfo != null) {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                val itemCenter = itemInfo.offset + itemInfo.size / 2f
                itemCenter - viewportCenter
            } else {
                (selectedIndex - centeredIndex) * itemWidthPx
            }

            if (abs(delta) > 1f) {
                if (reduceMotion) {
                    lazyListState.scrollBy(delta)
                } else {
                    lazyListState.animateScrollBy(delta)
                }
            }
        } finally {
            isProgrammaticScroll = false
        }
    }

    val hairlineModifier = if (showBoundaryHairlines) {
        Modifier.drawWithCache {
            val strokePx = Dimens.HairlineWidth.toPx().coerceAtLeast(1f)
            val hairlineBrush = Brush.horizontalGradient(
                0.0f to Color.Transparent,
                0.15f to Color.White.copy(alpha = 0.12f),
                0.5f to Color.White.copy(alpha = 0.18f),
                0.85f to Color.White.copy(alpha = 0.12f),
                1.0f to Color.Transparent
            )
            onDrawBehind {
                drawLine(
                    brush = hairlineBrush,
                    start = Offset(0f, strokePx * 0.5f),
                    end = Offset(size.width, strokePx * 0.5f),
                    strokeWidth = strokePx
                )
                drawLine(
                    brush = hairlineBrush,
                    start = Offset(0f, size.height - strokePx * 0.5f),
                    end = Offset(size.width, size.height - strokePx * 0.5f),
                    strokeWidth = strokePx
                )
            }
        }
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .then(hairlineModifier),
        contentAlignment = Alignment.Center
    ) {
        val halfViewport = maxWidth / 2f
        val halfItem = itemWidth / 2f
        val horizontalPadding = (halfViewport - halfItem).coerceAtLeast(0.dp)

        LazyRow(
            state = lazyListState,
            flingBehavior = snapFlingBehavior,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(
                items = options,
                key = { _, option -> option }
            ) { index, option ->
                val itemInteractionSource = remember { MutableInteractionSource() }
                val isItemPressed by itemInteractionSource.collectIsPressedAsState()
                val pressScale by animateFloatAsState(
                    targetValue = if (isItemPressed && !reduceMotion) 0.95f else 1f,
                    animationSpec = EuthopiarMotionTokens.SpringPress,
                    label = "wheelPress"
                )

                Box(
                    modifier = Modifier
                        .width(itemWidth)
                        .fillMaxHeight()
                        .semantics {
                            this.role = Role.Tab
                            this.selected = (index == selectedIndex)
                            this.contentDescription = option
                        }
                        .clickable(
                            interactionSource = itemInteractionSource,
                            indication = null
                        ) {
                            if (index != selectedIndex) {
                                hasUserInteracted = true
                                onSelected(index)
                                coroutineScope.launch {
                                    isProgrammaticScroll = true
                                    try {
                                        val itemInfo = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                                        if (itemInfo != null) {
                                            val viewportCenter = (lazyListState.layoutInfo.viewportStartOffset + lazyListState.layoutInfo.viewportEndOffset) / 2f
                                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                            val delta = itemCenter - viewportCenter
                                            if (reduceMotion) {
                                                lazyListState.scrollBy(delta)
                                            } else {
                                                lazyListState.animateScrollBy(delta)
                                            }
                                        } else {
                                            lazyListState.animateScrollToItem(index)
                                        }
                                    } finally {
                                        isProgrammaticScroll = false
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .graphicsLayer {
                                val layoutInfo = lazyListState.layoutInfo
                                val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                                if (itemInfo != null) {
                                    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                                    val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                    val dist = abs(itemCenter - viewportCenter)
                                    val maxDist = itemInfo.size.toFloat().coerceAtLeast(1f)
                                    val frac = (dist / maxDist).coerceIn(0f, 1f)

                                    val scale = 1.0f - (1.0f - 0.72f) * frac
                                    val computedAlpha = 1.0f - (1.0f - 0.42f) * frac

                                    scaleX = scale * pressScale
                                    scaleY = scale * pressScale
                                    alpha = computedAlpha
                                } else {
                                    scaleX = 0.72f * pressScale
                                    scaleY = 0.72f * pressScale
                                    alpha = 0.42f
                                }
                            }
                    ) {
                        Text(
                            text = option,
                            style = TextStyle(
                                fontFamily = com.kuneplay.app.ui.theme.AppFontFamily,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            ),
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(3.5.dp)
                                .graphicsLayer {
                                    val layoutInfo = lazyListState.layoutInfo
                                    val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                                    if (itemInfo != null) {
                                        val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                                        val itemCenter = itemInfo.offset + itemInfo.size / 2f
                                        val dist = abs(itemCenter - viewportCenter)
                                        val maxDist = itemInfo.size.toFloat().coerceAtLeast(1f)
                                        val dotFrac = (dist / (maxDist * 0.35f)).coerceIn(0f, 1f)
                                        alpha = 1.0f - dotFrac
                                        val dotScale = 0.65f + 0.35f * (1.0f - dotFrac)
                                        scaleX = dotScale
                                        scaleY = dotScale
                                    } else {
                                        alpha = 0f
                                        scaleX = 0.65f
                                        scaleY = 0.65f
                                    }
                                }
                                .background(Color.White, CircleShape)
                        )
                    }
                }
            }
        }
    }
}
