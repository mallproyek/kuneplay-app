package com.kuneplay.app.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.pressable
import dev.chrisbanes.haze.HazeState

/**
 * 1. STEP PROGRESS BAR
 * Equal segments across the content width, 2 dp tall, 4 dp gap, fully rounded.
 * GPU-scaled via [graphicsLayer] (no fractional layout thrashing) and honors [LocalReduceMotion].
 */
@Composable
fun OnboardingProgressBar(
    currentStep: Int,
    totalSteps: Int = 5,
    modifier: Modifier = Modifier,
) {
    val stepDescription = stringResource(R.string.onboarding_step_progress, currentStep, totalSteps)
    val reduceMotion = LocalReduceMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.spacing2)
            .semantics {
                this.contentDescription = stepDescription
                this.stateDescription = stepDescription
            },
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 1..totalSteps) {
            val fillFraction by animateFloatAsState(
                targetValue = if (i <= currentStep) 1f else 0f,
                animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
                label = "progressSegmentFill_$i"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(EuthopiarColors.SurfaceSelected),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = fillFraction.coerceIn(0f, 1f)
                            transformOrigin = TransformOrigin(if (isRtl) 1f else 0f, 0.5f)
                            alpha = if (fillFraction > 0.01f) 1f else 0f
                        }
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
    }
}

/**
 * 2. TOP ROW (48 dp touch-safe height):
 * - Page 1 (Welcome): Skip chip on right.
 * - Pages 2 & 3: Glass back button on left and Skip chip on right.
 */
@Composable
fun OnboardingTopRow(
    showBackButton: Boolean,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.minTouchTarget),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBackButton) {
            OnboardingBackButton(
                onClick = onBack,
                hazeState = hazeState,
                isAmoled = isAmoled,
            )
        } else if (leadingContent != null) {
            leadingContent()
        } else {
            Spacer(modifier = Modifier.size(Dimens.minTouchTarget))
        }

        OnboardingSkipChip(
            onClick = onSkip,
            hazeState = hazeState,
            isAmoled = isAmoled,
        )
    }
}

/**
 * Monochrome glass language selector chip used on Page 1 of onboarding.
 */
@Composable
fun OnboardingLanguageChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) EuthopiarMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "languageChipScale",
    )
    val actionDesc = stringResource(R.string.language_picker_button_desc)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = actionDesc,
                onClick = onClick,
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier
                .height(Dimens.spacing32)
                .onboardingGlassSurface(
                    shape = CircleShape,
                    hazeState = hazeState,
                    isAmoled = isAmoled,
                )
                .padding(horizontal = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Language,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(Dimens.iconXS),
            )
            Text(
                text = label,
                style = AppTypography.labelMedium.copy(color = Color.White),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Glass back button: 40 dp visual circle inside 48 dp touch target, 0.5 dp hairline border.
 */
@Composable
fun OnboardingBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) EuthopiarMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "backPressScale",
    )

    val backLabel = stringResource(R.string.onboarding_back)
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = backLabel,
                onClick = onClick,
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(Dimens.spacing40)
                .onboardingGlassSurface(
                    shape = CircleShape,
                    hazeState = hazeState,
                    isAmoled = isAmoled,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = backLabel,
                tint = Color.White,
                modifier = Modifier.size(Dimens.iconM),
            )
        }
    }
}

/**
 * Skip chip: 32 dp visual glass pill inside 48 dp minimum touch target.
 */
@Composable
fun OnboardingSkipChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reduceMotion) EuthopiarMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "skipPressScale",
    )

    val skipLabel = stringResource(R.string.onboarding_skip)
    val skipDesc = stringResource(R.string.onboarding_skip_desc)
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = skipDesc,
                onClick = onClick,
            )
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .height(Dimens.spacing32)
                .onboardingGlassSurface(
                    shape = CircleShape,
                    hazeState = hazeState,
                    isAmoled = isAmoled,
                )
                .padding(horizontal = Dimens.spacing12),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = skipLabel,
                style = AppTypography.labelMedium.copy(
                    color = Color.White,
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * WHITE PILL (Primary action button on every page).
 * Solid white fill, near-black label (#0B0B0F), 52 dp tall, GPU press feedback.
 */
@Composable
fun OnboardingWhitePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    showArrow: Boolean = true,
    icon: ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !isLoading && !reduceMotion) EuthopiarMotionTokens.PressScaleLarge else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "onboardingPillScale",
    )

    val backgroundAlpha by animateFloatAsState(
        targetValue = if (isPressed && enabled && !isLoading) 0.88f else 1.0f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationMicro, easing = Motion.EaseOutQuint),
        label = "onboardingPillAlpha",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = backgroundAlpha))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                enabled = enabled && !isLoading,
                onClick = onClick,
            )
            .tvFocusable(shape = CircleShape)
            .padding(horizontal = Dimens.spacing16),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(Dimens.iconS),
                color = EuthopiarColors.TextDark,
                strokeWidth = Dimens.spacing2,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = text,
                    style = AppTypography.labelLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        color = EuthopiarColors.TextDark,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (showArrow) {
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                    Icon(
                        imageVector = icon ?: Icons.AutoMirrored.Outlined.ArrowForward,
                        contentDescription = null,
                        tint = EuthopiarColors.TextDark,
                        modifier = Modifier.size(Dimens.iconM),
                    )
                }
            }
        }
    }
}

/**
 * SEGMENTED CONTROL for Choice Blocks on Page 3.
 * - Outer radius 12 dp (`ShapeM`), 4 dp inner padding, concentric 8 dp (`ShapeS`) inner segments.
 * - 48 dp touch target height per segment.
 * - GPU `graphicsLayer { translationX }` sliding indicator with RTL mirroring and [LocalReduceMotion].
 */
@Composable
fun <T> OnboardingSegmentedControl(
    options: List<T>,
    selectedOption: T,
    onOptionSelected: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
) {
    val reduceMotion = LocalReduceMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val selectedIndex = options.indexOf(selectedOption).coerceAtLeast(0)
    val segmentCount = options.size.coerceAtLeast(1)
    val innerShape = EuthopiarRadii.concentricShape(EuthopiarRadii.m, Dimens.spacing4)

    var trackWidthPx by remember { mutableIntStateOf(0) }
    val thumbIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "segmentedThumbIndex"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onboardingGlassSurface(
                shape = ShapeM,
                hazeState = hazeState,
                isAmoled = isAmoled,
            )
            .padding(Dimens.spacing4),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { trackWidthPx = it.width }
        ) {
            // GPU-only sliding thumb indicator behind the options
            if (trackWidthPx > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(1f / segmentCount)
                        .height(Dimens.minTouchTarget)
                        .graphicsLayer {
                            val segW = trackWidthPx.toFloat() / segmentCount
                            val visualIdx = if (isRtl) (segmentCount - 1 - thumbIndex) else thumbIndex
                            // In RTL, Box(TopStart) starts at right edge so translationX moves leftward (-).
                            translationX = if (isRtl) -(thumbIndex * segW) else (visualIdx * segW)
                        }
                        .clip(innerShape)
                        .background(Color.White)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                options.forEach { option ->
                    val isSelected = option == selectedOption
                    val label = labelProvider(option)

                    val textColor by animateColorAsState(
                        targetValue = if (isSelected) EuthopiarColors.TextDark else EuthopiarColors.TextWhite72,
                        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationMicro),
                        label = "segmentText_${label}",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(Dimens.minTouchTarget)
                            .clip(innerShape)
                            .pressable(
                                scaleDown = EuthopiarMotionTokens.PressScaleLarge,
                                onClick = { onOptionSelected(option) }
                            )
                            .tvFocusable(shape = innerShape)
                            .padding(horizontal = Dimens.spacing8),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = AppTypography.labelMedium.copy(
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                color = textColor,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Shared pinned bottom gradient scrim + centered primary action pill with navigation inset padding.
 */
@Composable
fun OnboardingPinnedBottomBar(
    buttonText: String,
    isAmoled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
) {
    val pageBgColor = if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.4f to pageBgColor.copy(alpha = 0.85f),
                    1.0f to pageBgColor,
                ),
            )
            .navigationBarsPadding()
            .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing20, baseEnd = Dimens.spacing20, includeRailClearance = false)
            .padding(vertical = Dimens.spacing16),
        contentAlignment = Alignment.Center,
    ) {
        Box(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            OnboardingWhitePillButton(
                text = buttonText,
                isLoading = isLoading,
                onClick = onClick,
            )
        }
    }
}
