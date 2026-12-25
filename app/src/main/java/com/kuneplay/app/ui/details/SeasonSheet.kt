package com.kuneplay.app.ui.details

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeSheet
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * Approved Frosted Glass Season Sheet:
 * - Obsidian dark 85% alpha (92% AMOLED)
 * - 24dp Haze background blur
 * - 0.5dp hairline border @ 16% white alpha
 * - 28dp top corners, 36x4dp drag handle
 * - Full-screen black scrim @ 65% opacity
 * - Pinned header: "Select season" (20sp Bold, 96% white), series name & season count (13sp Normal, 54% white)
 * - Subtle hairline divider: 0.5dp @ 10% white alpha
 * - Rows: 48dp tall with 0.5dp hairline separators
 * - Pop selection animation with 200ms close delay
 */
@Composable
fun SeasonSheet(
    seriesTitle: String,
    availableSeasons: List<Int>,
    selectedSeason: Int,
    episodes: List<EpisodeItem>,
    onSelectSeason: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val haptic = LocalHapticFeedback.current
    val configuration = LocalConfiguration.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = com.kuneplay.app.ui.theme.LocalUiBlurEnabled.current
    val density = LocalDensity.current

    val sheetProgress = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    var locallySelectedSeason by remember { mutableIntStateOf(selectedSeason) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }
    val maxSheetHeight = (configuration.screenHeightDp * 0.70f).dp
    val fallbackSlideDistancePx = with(density) { maxSheetHeight.toPx() }
    val headerOffsetPx = with(density) { Dimens.spacing8.toPx() }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            sheetProgress.snapTo(1f)
        } else {
            sheetProgress.animateTo(
                targetValue = 1f,
                animationSpec = EuthopiarMotionTokens.SpringSheet
            )
        }
    }

    fun dismissWithAnim(initialVelocityPxPerSec: Float = 0f, afterDismiss: (() -> Unit)? = null) {
        if (isDismissing) return
        isDismissing = true
        coroutineScope.launch {
            if (reduceMotion) {
                dragOffsetY.snapTo(0f)
                sheetProgress.snapTo(0f)
            } else {
                val slideDistance = (if (sheetHeightPx > 0f) sheetHeightPx else fallbackSlideDistancePx)
                    .coerceAtLeast(1f)
                // Fold dragOffsetY into sheetProgress so total translation never double-adds
                val currentTranslationY = (1f - sheetProgress.value) * slideDistance + dragOffsetY.value
                val normalizedRemaining = (1f - (currentTranslationY / slideDistance)).coerceIn(0f, 1f)
                val normalizedVelocity = -initialVelocityPxPerSec / slideDistance
                dragOffsetY.snapTo(0f)
                sheetProgress.snapTo(normalizedRemaining)
                if (normalizedRemaining > 0.001f) {
                    if (initialVelocityPxPerSec > 0f) {
                        sheetProgress.animateTo(
                            targetValue = 0f,
                            initialVelocity = normalizedVelocity,
                            animationSpec = spring(
                                dampingRatio = 1f,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                    } else {
                        sheetProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = Motion.DurationSheetExit, easing = Motion.DrawerCurve)
                        )
                    }
                }
            }
            afterDismiss?.invoke()
            onDismiss()
        }
    }

    BackHandler { dismissWithAnim() }

    val listState = rememberLazyListState()

    // Center selected season when sheet opens (never jump while exiting)
    LaunchedEffect(availableSeasons, selectedSeason) {
        if (isDismissing) return@LaunchedEffect
        val selectedIdx = availableSeasons.indexOf(selectedSeason)
        if (selectedIdx >= 0) {
            val targetIdx = (selectedIdx - 2).coerceAtLeast(0)
            listState.scrollToItem(targetIdx)
        }
    }

    val sheetShape = ShapeSheet
    val sheetFill = EuthopiarGlassTokens.cardFill(isAmoled)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissWithAnim() }
            )
    ) {
        // Scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val scrimAlpha = if (reduceMotion) {
                        EuthopiarGlassTokens.ScrimAlpha
                    } else {
                        (EuthopiarGlassTokens.ScrimAlpha * (sheetProgress.value / (250f / 340f)))
                            .coerceIn(0f, EuthopiarGlassTokens.ScrimAlpha)
                    }
                    drawRect(Color.Black.copy(alpha = scrimAlpha))
                }
        )

        // Sheet Container: GPU graphicsLayer slide up from bottom
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .adaptiveHorizontalSafePadding(includeRailClearance = false)
                .widthIn(max = Dimens.maxSheetWidth)
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .onGloballyPositioned { coordinates ->
                    sheetHeightPx = coordinates.size.height.toFloat()
                }
                .graphicsLayer {
                    val slideDistance = if (sheetHeightPx > 0f) sheetHeightPx else fallbackSlideDistancePx
                    translationY = (1f - sheetProgress.value) * slideDistance + dragOffsetY.value
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { /* prevent click through */ }
                )
                .draggable(
                    state = rememberDraggableState { delta ->
                        if (isDismissing) return@rememberDraggableState
                        coroutineScope.launch {
                            val current = dragOffsetY.value
                            val next = (current + if (current + delta < 0f) delta * 0.18f else delta)
                                .coerceAtLeast(-24f)
                            dragOffsetY.snapTo(next)
                        }
                    },
                    orientation = Orientation.Vertical,
                    onDragStarted = {
                        if (!isDismissing) {
                            coroutineScope.launch { dragOffsetY.stop() }
                        }
                    },
                    onDragStopped = { velocity ->
                        if (isDismissing) return@draggable
                        val currentDrag = dragOffsetY.value
                        // Project momentum: fast downward flick (velocity > 900f px/s) or drag > 120f dismisses
                        val projected = currentDrag + (velocity * 0.15f)
                        if (currentDrag > 120f || (currentDrag > 24f && velocity > 900f) || projected > 220f) {
                            dismissWithAnim(initialVelocityPxPerSec = velocity)
                        } else {
                            coroutineScope.launch {
                                dragOffsetY.animateTo(
                                    targetValue = 0f,
                                    initialVelocity = velocity,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    }
                )
                .euthopiarGlassCard(
                    shape = sheetShape,
                    hazeState = hazeState,
                    isAmoled = isAmoled
                )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Dimens.spacing12, bottom = Dimens.spacing8),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = Dimens.dragHandleWidth, height = Dimens.dragHandleHeight)
                            .clip(ShapeFull)
                            .background(Color.White.copy(alpha = 0.28f))
                    )
                }

                // Fixed Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = sheetProgress.value
                            alpha = if (reduceMotion) 1f else p.coerceIn(0f, 1f)
                            translationY = if (reduceMotion) 0f else (1f - p) * headerOffsetPx
                        }
                        .padding(horizontal = Dimens.spacing24)
                        .padding(bottom = Dimens.spacing12)
                ) {
                    Text(
                        text = "Select season",
                        style = EuthopiarGlassTokens.HeaderTitle,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacing4))

                    val seasonsCountText = when {
                        availableSeasons.isEmpty() -> "0 seasons"
                        availableSeasons.size == 1 -> "1 season"
                        else -> "${availableSeasons.size} seasons"
                    }
                    val displayTitle = seriesTitle.ifBlank { "Series" }
                    Text(
                        text = "$displayTitle — $seasonsCountText",
                        style = EuthopiarGlassTokens.HeaderSubtitle.tabularNumbers(),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }

                // Subtle Hairline Divider below header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(EuthopiarGlassTokens.HairlineWidth)
                        .background(EuthopiarGlassTokens.HairlineDivider)
                )

                // Scrollable Season Rows with bottom edge fade
                Box(modifier = Modifier.fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        itemsIndexed(availableSeasons, key = { _, s -> s }) { index, seasonNum ->
                            val isSelected = seasonNum == locallySelectedSeason
                            val epCount = episodes.count { it.seasonNumber == seasonNum }

                            SeasonRow(
                                seasonNumber = seasonNum,
                                episodeCount = epCount,
                                isSelected = isSelected,
                                staggerIndex = index,
                                animProgressProvider = { sheetProgress.value },
                                reduceMotion = reduceMotion,
                                onSelect = {
                                    if (!isDismissing) {
                                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                        locallySelectedSeason = seasonNum
                                        dismissWithAnim(afterDismiss = { onSelectSeason(seasonNum) })
                                    }
                                }
                            )

                            // 0.5dp hairline divider between rows
                            if (index < availableSeasons.size - 1) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(EuthopiarGlassTokens.HairlineWidth)
                                        .background(EuthopiarGlassTokens.HairlineDivider)
                                )
                            }
                        }
                    }

                    // Soft fade at bottom edge of list (70dp) showing more rows are below
                    if (listState.canScrollForward) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(70.dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, sheetFill.copy(alpha = 0.85f))
                                    )
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonRow(
    seasonNumber: Int,
    episodeCount: Int,
    isSelected: Boolean,
    staggerIndex: Int,
    animProgressProvider: () -> Float,
    reduceMotion: Boolean,
    onSelect: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scaleAnim by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) EuthopiarMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "rowScale"
    )

    val checkScale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.92f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringMicro,
        label = "checkScale"
    )

    // Staggered enter: first 6 rows fade & rise 10dp with 40ms stagger
    val staggerDelay = (staggerIndex.coerceAtMost(6) * 0.06f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .graphicsLayer {
                scaleX = scaleAnim
                scaleY = scaleAnim
                val rowProgress = ((animProgressProvider() - staggerDelay) / (1f - staggerDelay)).coerceIn(0f, 1f)
                alpha = if (reduceMotion) 1f else rowProgress
                translationY = if (reduceMotion) 0f else (1f - rowProgress) * 10f
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onSelect
            )
            .background(if (isPressed) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .padding(horizontal = Dimens.spacing24),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // "Season X" on the left (15.5sp, semi-bold if selected)
            Text(
                text = "Season $seasonNumber",
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
                style = AppTypography.bodyLarge.copy(
                    fontSize = 15.5.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) TextPrimary else EuthopiarGlassTokens.TextWhite82
                ).tabularNumbers()
            )

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
            ) {
                // Episode count in 12sp muted
                Text(
                    text = "$episodeCount ${if (episodeCount == 1) "episode" else "episodes"}",
                    maxLines = 1,
                    style = AppTypography.bodySmall.copy(
                        fontWeight = FontWeight.Normal,
                        color = EuthopiarGlassTokens.TextWhite54
                    ).tabularNumbers()
                )

                // Fixed 22dp slot: solid white circle with dark check for selected, empty reserved for unselected
                Box(
                    modifier = Modifier.size(22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = checkScale
                                    scaleY = checkScale
                                }
                                .clip(ShapeFull)
                                .background(TextPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = "Selected",
                                tint = EuthopiarGlassTokens.TextDark,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
