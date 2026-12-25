package com.kuneplay.app.ui.walkthrough

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kuneplay.app.ui.components.LocalHazeMaxSourceZIndex
import com.kuneplay.app.ui.components.registerAsOverlayHazeSource
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Interactive Spotlight Walkthrough Overlay.
 *
 * - Aperture dissolve-and-bloom with GPU `graphicsLayer` card emergence.
 * - Uses canonical [euthopiarGlassCard] (respecting [LocalUiBlurEnabled], low-end RAM, and AMOLED).
 * - Strict 48dp touch targets, sentence-case calm copy, tabular step indicator, and [LocalReduceMotion].
 */
@Composable
fun SpotlightWalkthroughOverlay(
    coordinator: WalkthroughCoordinator = WalkthroughCoordinator.instance,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier
) {
    val step by coordinator.currentStep.collectAsState()
    val isSkippable by coordinator.isSkippable.collectAsState()
    val rawTargetHighlight by coordinator.targetHighlight.collectAsState()
    val context = LocalContext.current
    val density = LocalDensity.current
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current

    var targetTimeoutReached by remember(step) { mutableStateOf(false) }
    LaunchedEffect(step, rawTargetHighlight) {
        if (step != WalkthroughStep.NONE && rawTargetHighlight == null) {
            delay(1500L)
            targetTimeoutReached = true
        } else {
            targetTimeoutReached = false
        }
    }

    // Safely handle physical back buttons and gestures during walkthrough
    BackHandler(enabled = step != WalkthroughStep.NONE) {
        when (step) {
            WalkthroughStep.STEP_3_INSTALL_REPO -> coordinator.stepBack()
            WalkthroughStep.STEP_2_PLUGINS_TILE -> coordinator.stepBack()
            WalkthroughStep.STEP_1_PROFILE -> {
                if (isSkippable || targetTimeoutReached) {
                    coordinator.skip(context)
                }
            }
            WalkthroughStep.NONE -> {}
        }
    }

    var displayedStep by remember { mutableStateOf(step) }
    if (step != WalkthroughStep.NONE) {
        displayedStep = step
    }

    val overlayAlpha by animateFloatAsState(
        targetValue = if (step != WalkthroughStep.NONE) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            step != WalkthroughStep.NONE -> tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)
            else -> tween(Motion.DurationExit, easing = Motion.EaseOutQuint)
        },
        label = "spotlightOverlayAlpha"
    )

    if (step == WalkthroughStep.NONE && overlayAlpha <= 0.01f) return

    // Track the overlay's root position to offset targets with sub-pixel precision
    var overlayPositionInRoot by remember { mutableStateOf(Offset.Zero) }

    // Pulsing halo alpha only when active and motion is enabled
    val pulseAlpha: Float
    if (!reduceMotion && step != WalkthroughStep.NONE) {
        val infiniteTransition = rememberInfiniteTransition(label = "walkthroughHalo")
        val animatedPulse by infiniteTransition.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.90f,
            animationSpec = infiniteRepeatable(
                animation = tween(1000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulseAlpha"
        )
        pulseAlpha = animatedPulse
    } else {
        pulseAlpha = 0.72f
    }

    // Calculate local coordinates of target relative to this overlay
    val localTarget = remember(rawTargetHighlight, overlayPositionInRoot) {
        rawTargetHighlight?.let { target ->
            val rootRect = target.bounds
            val localRect = Rect(
                left = rootRect.left - overlayPositionInRoot.x,
                top = rootRect.top - overlayPositionInRoot.y,
                right = rootRect.right - overlayPositionInRoot.x,
                bottom = rootRect.bottom - overlayPositionInRoot.y
            )
            target.copy(bounds = localRect)
        }
    }

    // Active settled target: only updates when layout is settled to prevent coordinate jitter
    var activeTarget by remember { mutableStateOf<WalkthroughHighlight?>(null) }
    val cutoutAlpha = remember { Animatable(0f) }
    val apertureScale = remember { Animatable(EuthopiarMotionTokens.PopoverInitialScale) }

    LaunchedEffect(localTarget, step) {
        if (localTarget == null) {
            if (reduceMotion) {
                cutoutAlpha.snapTo(0f)
            } else {
                cutoutAlpha.animateTo(0f, tween(Motion.DurationPopoverExit, easing = Motion.EaseOutQuint))
            }
            activeTarget = null
        } else {
            if (!reduceMotion) {
                delay(80)
            }
            activeTarget = localTarget

            if (reduceMotion) {
                apertureScale.snapTo(1.0f)
                cutoutAlpha.snapTo(1f)
            } else {
                apertureScale.snapTo(EuthopiarMotionTokens.PopoverInitialScale)
                launch {
                    apertureScale.animateTo(
                        targetValue = 1.0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 420f)
                    )
                }
                cutoutAlpha.animateTo(1f, tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
            }
        }
    }

    CompositionLocalProvider(LocalHazeMaxSourceZIndex provides 6f) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .zIndex(9999f)
                .registerAsOverlayHazeSource(hazeState = hazeState, zIndex = 6f)
                .graphicsLayer {
                    alpha = overlayAlpha
                }
                .onGloballyPositioned { coords ->
                    overlayPositionInRoot = coords.positionInRoot()
                }
        ) {
        val screenHeightPx = constraints.maxHeight.toFloat()
        val target = activeTarget

        // 1. Hardware-Accelerated Scrim with Aperture Bloom & Scaled Halo
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawRect(color = Color.Black.copy(alpha = 0.82f))

                    val alpha = cutoutAlpha.value
                    val scale = apertureScale.value
                    if (target != null && alpha > 0.01f) {
                        val center = target.bounds.center
                        val w = target.bounds.width * scale
                        val h = target.bounds.height * scale
                        val scaledRect = Rect(
                            left = center.x - (w / 2f),
                            top = center.y - (h / 2f),
                            right = center.x + (w / 2f),
                            bottom = center.y + (h / 2f)
                        )
                        val cornerRadius = CornerRadius(
                            target.cornerRadiusPx * scale,
                            target.cornerRadiusPx * scale
                        )

                        // Clear cutout window
                        drawRoundRect(
                            color = Color.Transparent,
                            topLeft = scaledRect.topLeft,
                            size = scaledRect.size,
                            cornerRadius = cornerRadius,
                            blendMode = BlendMode.Clear
                        )

                        // Crisp halo tracing the blooming perimeter
                        drawRoundRect(
                            color = Color.White.copy(alpha = pulseAlpha * alpha),
                            topLeft = scaledRect.topLeft,
                            size = scaledRect.size,
                            cornerRadius = cornerRadius,
                            style = Stroke(width = Dimens.StrokeWidthEmphasized.toPx())
                        )
                    }
                }
        )

        // 2. Background Touch Blocker
        val tolerancePx = with(density) { Dimens.spacing8.toPx() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(1f)
                .pointerInput(target) {
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                        val inHole = target != null && (
                            down.position.x >= (target.bounds.left - tolerancePx) &&
                            down.position.x <= (target.bounds.right + tolerancePx) &&
                            down.position.y >= (target.bounds.top - tolerancePx) &&
                            down.position.y <= (target.bounds.bottom + tolerancePx)
                        )
                        if (!inHole) {
                            down.consume()
                        }
                    }
                }
        )

        // 3. Highlight Click Handler (For Step 1 Profile & Step 2 Plugins)
        if (target != null && !target.isInteractive && cutoutAlpha.value > 0.4f) {
            val hb = target.bounds
            with(density) {
                Box(
                    modifier = Modifier
                        .zIndex(2f)
                        .offset {
                            IntOffset(
                                hb.left.roundToInt(),
                                hb.top.roundToInt()
                            )
                        }
                        .size(
                            width = hb.width.toDp(),
                            height = hb.height.toDp()
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                coordinator.onTargetTapped(step)
                            }
                        )
                )
            }
        }

        // 4. Floating Glass Guidance Card with GPU Entrance
        val effectiveStep = if (step != WalkthroughStep.NONE) step else displayedStep
        val cardData = when (effectiveStep) {
            WalkthroughStep.STEP_1_PROFILE -> WalkthroughCardData(
                stepLabel = "Step 1 of 3",
                title = "Add your sources",
                description = "Open your Profile to link community streaming providers.",
                isFinalStep = false
            )
            WalkthroughStep.STEP_2_PLUGINS_TILE -> WalkthroughCardData(
                stepLabel = "Step 2 of 3",
                title = "Plugins & scrapers",
                description = "Tap Plugins & Scrapers to manage repositories and active providers.",
                isFinalStep = false
            )
            WalkthroughStep.STEP_3_INSTALL_REPO -> WalkthroughCardData(
                stepLabel = "Step 3 of 3",
                title = "Install a repository",
                description = "Paste a repository link or sync the official repositories below to load providers.",
                isFinalStep = true
            )
            WalkthroughStep.NONE -> null
        }

        if (cardData != null) {
            val windowDims = rememberWindowDimensions()
            val isCutoutNearBottom = (target?.bounds?.top ?: (screenHeightPx / 2f)) > (screenHeightPx * 0.45f)
            val cardShape = RoundedCornerShape(EuthopiarRadii.pill)
            val liftPx = with(density) { Dimens.spacing12.toPx() } * if (isCutoutNearBottom) -1f else 1f

            // Safe insets respecting notches, navigation bars, and side rail
            val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val topSafePadding = if (windowDims.isCompactHeight) {
                maxOf(Dimens.spacing16, statusBarInset + Dimens.spacing8)
            } else {
                maxOf(Dimens.spacing64, statusBarInset + Dimens.spacing20)
            }
            val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val bottomSafePadding = if (windowDims.isCompactHeight) {
                maxOf(Dimens.spacing16, navBarInset + Dimens.spacing8)
            } else {
                maxOf(Dimens.spacing24, navBarInset + Dimens.spacing16)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(10f)
                    .adaptiveHorizontalSafePadding(
                        baseStart = Dimens.spacing16,
                        baseEnd = Dimens.spacing16,
                        includeRailClearance = true
                    )
                    .padding(
                        top = if (isCutoutNearBottom) topSafePadding else Dimens.spacing16,
                        bottom = if (isCutoutNearBottom) Dimens.spacing16 else bottomSafePadding
                    ),
                contentAlignment = if (isCutoutNearBottom) Alignment.TopCenter else Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = Dimens.maxDialogWidth)
                        .fillMaxWidth()
                        .heightIn(max = windowDims.dialogMaxHeight(verticalMargin = Dimens.spacing48))
                        .graphicsLayer {
                            if (!reduceMotion) {
                                val t = overlayAlpha
                                val s = EuthopiarMotionTokens.CardRevealInitialScale +
                                    (1f - EuthopiarMotionTokens.CardRevealInitialScale) * t
                                scaleX = s
                                scaleY = s
                                translationY = (1f - t) * liftPx
                                transformOrigin = TransformOrigin(0.5f, if (isCutoutNearBottom) 0f else 1f)
                            }
                        }
                        .euthopiarGlassCard(
                            shape = cardShape,
                            hazeState = hazeState,
                            isAmoled = isAmoled,
                            useSpecularBrush = true
                        )
                        .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing20)
                ) {
                    AnimatedContent(
                        targetState = cardData,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn(snap()).togetherWith(fadeOut(snap()))
                            } else {
                                (fadeIn(animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                                    slideInVertically(animationSpec = EuthopiarMotionTokens.SpringSpatial) { (it * 0.12f).roundToInt() })
                                    .togetherWith(
                                        fadeOut(animationSpec = tween(Motion.DurationExit, easing = Motion.EaseOutQuint)) +
                                            slideOutVertically(animationSpec = tween(Motion.DurationExit, easing = Motion.EaseOutQuint)) { (-it * 0.08f).roundToInt() }
                                    )
                            }
                        },
                        label = "walkthroughCardContent"
                    ) { data ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.Start
                        ) {
                            // Header Row: Tabular Step Pill + Skip Action
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clip(CircleShape)
                                        .background(EuthopiarColors.SurfaceElevated)
                                        .border(
                                            width = Dimens.HairlineWidth,
                                            color = EuthopiarColors.HairlineBorder,
                                            shape = CircleShape
                                        )
                                        .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing4)
                                ) {
                                    Text(
                                        text = data.stepLabel,
                                        style = AppTypography.labelSmall.tabularNumbers().copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (isSkippable || targetTimeoutReached) {
                                    Box(
                                        modifier = Modifier
                                            .defaultMinSize(
                                                minWidth = Dimens.minTouchTarget,
                                                minHeight = Dimens.minTouchTarget
                                            )
                                            .clip(RoundedCornerShape(EuthopiarRadii.s))
                                            .pressable(
                                                onClickLabel = "Skip walkthrough",
                                                onClick = { coordinator.skip(context) }
                                            )
                                            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Skip",
                                            style = AppGlassTypography.caption.copy(
                                                fontWeight = FontWeight.Medium,
                                                color = EuthopiarColors.TextWhite72
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(Dimens.spacing12))

                            Text(
                                text = data.title,
                                style = AppGlassTypography.sheetTitle,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(modifier = Modifier.height(Dimens.spacing8))

                            Text(
                                text = data.description,
                                style = AppGlassTypography.body
                            )

                            if (data.isFinalStep) {
                                Spacer(modifier = Modifier.height(Dimens.spacing20))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(Dimens.buttonHeight)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .pressable(
                                            onClickLabel = "Finish walkthrough",
                                            onClick = { coordinator.complete(context) }
                                        )
                                        .padding(horizontal = Dimens.spacing16),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Finish setup",
                                        style = AppGlassTypography.primaryButton,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

private data class WalkthroughCardData(
    val stepLabel: String,
    val title: String,
    val description: String,
    val isFinalStep: Boolean
)
