package com.kuneplay.app.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.core.streak.StreakState
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.adaptiveGlassSurface
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

/**
 * Compact liquid glass streak card displayed at the top of the Home content list (Fase 9).
 * Uses ONLY existing design tokens (Accent = #E50914, EuthopiarColors, ShapeCard).
 */
@Composable
fun HomeStreakCard(
    state: StreakState,
    onOpenProfile: () -> Unit,
    onOpenLogin: () -> Unit,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
) {
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current

    if (!state.isReady) {
        HomeStreakPlaceholder(
            isAmoled = isAmoled,
            hazeState = hazeState,
            modifier = modifier,
        )
        return
    }

    if (state.isGuest) {
        HomeStreakGuestCard(
            onClick = onOpenLogin,
            isAmoled = isAmoled,
            hazeState = hazeState,
            modifier = modifier,
        )
        return
    }

    val minMinutes = (state.minSecondsRequired / 60).coerceAtLeast(1)
    val pressState = rememberLiquidPressState()
    val animatedProgress by animateFloatAsState(
        targetValue = state.todayProgressFraction,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint)
        },
        label = "homeStreakProgress",
    )

    val titleText = if (state.currentStreak > 0) {
        stringResource(R.string.streak_days_consecutive, state.currentStreak)
    } else {
        stringResource(R.string.streak_start_prompt, minMinutes)
    }
    val progressLabel = if (state.isTodayCompleted) {
        stringResource(R.string.streak_progress_done, minMinutes, minMinutes)
    } else {
        stringResource(R.string.streak_progress_label, state.todayMinutes, minMinutes)
    }
    val longestLabel = stringResource(R.string.streak_longest_label, state.longestStreak)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .testTag("home_streak_card")
            .adaptiveGlassSurface(
                shape = ShapeCard,
                cornerRadius = 16.dp,
                hazeState = hazeState,
                appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                isAmoled = isAmoled,
                pressState = pressState,
            )
            .border(
                width = EuthopiarGlassTokens.HairlineWidth,
                color = if (state.isTodayCompleted) {
                    Accent.copy(alpha = 0.45f)
                } else {
                    EuthopiarColors.HairlineBorder
                },
                shape = ShapeCard,
            )
            .adaptiveGlassPressable(
                pressState = pressState,
                enabled = true,
                role = Role.Button,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleCard,
                onClickLabel = titleText,
                onClick = onOpenProfile,
            )
            .tvFocusable(shape = ShapeCard)
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isTodayCompleted) {
                                Accent.copy(alpha = 0.16f)
                            } else {
                                EuthopiarColors.SurfaceElevated
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalFireDepartment,
                        contentDescription = stringResource(
                            if (state.isTodayCompleted) {
                                R.string.streak_header_cd_active
                            } else {
                                R.string.streak_header_cd_inactive
                            }
                        ),
                        tint = if (state.isTodayCompleted) Accent else EuthopiarColors.TextWhite54,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.spacing12))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = titleText,
                        style = AppTypography.bodyMedium.copy(
                            color = EuthopiarColors.TextWhite96,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = longestLabel,
                        style = AppTypography.labelSmall.copy(
                            color = EuthopiarColors.TextWhite54,
                            fontSize = 11.sp,
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.spacing8))

                if (state.isTodayCompleted) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Accent)
                            .testTag("home_streak_completed_check"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = LucideIcons.Check,
                            contentDescription = progressLabel,
                            tint = EuthopiarColors.TextWhite96,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                } else {
                    Text(
                        text = progressLabel,
                        style = AppTypography.labelSmall.copy(
                            color = EuthopiarColors.TextWhite72,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                        ).tabularNumbers(),
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing8))

            // Progress bar row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(ShapeFull)
                        .background(EuthopiarColors.SurfaceElevated),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(ShapeFull)
                            .background(Accent),
                    )
                }
                if (state.isTodayCompleted) {
                    Text(
                        text = progressLabel,
                        style = AppTypography.labelSmall.copy(
                            color = Accent,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                        ).tabularNumbers(),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeStreakGuestCard(
    onClick: () -> Unit,
    isAmoled: Boolean,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
) {
    val pressState = rememberLiquidPressState()
    val ctaText = stringResource(R.string.streak_guest_cta)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.minTouchTarget)
            .testTag("home_streak_guest_card")
            .adaptiveGlassSurface(
                shape = ShapeCard,
                cornerRadius = 16.dp,
                hazeState = hazeState,
                appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                isAmoled = isAmoled,
                pressState = pressState,
            )
            .border(
                width = EuthopiarGlassTokens.HairlineWidth,
                color = EuthopiarColors.HairlineBorder,
                shape = ShapeCard,
            )
            .adaptiveGlassPressable(
                pressState = pressState,
                enabled = true,
                role = Role.Button,
                frostedScaleDown = EuthopiarMotionTokens.PressScaleCard,
                onClickLabel = ctaText,
                onClick = onClick,
            )
            .tvFocusable(shape = ShapeCard)
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = Accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(Dimens.spacing8))
            Text(
                text = ctaText,
                style = AppTypography.bodyMedium.copy(
                    color = EuthopiarColors.TextWhite96,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = LucideIcons.ChevronRight,
                contentDescription = null,
                tint = EuthopiarColors.TextWhite54,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun HomeStreakPlaceholder(
    isAmoled: Boolean,
    hazeState: HazeState?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .testTag("home_streak_placeholder")
            .adaptiveGlassSurface(
                shape = ShapeCard,
                cornerRadius = 16.dp,
                hazeState = hazeState,
                appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                isAmoled = isAmoled,
            )
            .border(
                width = EuthopiarGlassTokens.HairlineWidth,
                color = EuthopiarColors.HairlineDivider,
                shape = ShapeCard,
            )
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing8),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(EuthopiarColors.SurfaceSubtle),
                )
                Spacer(modifier = Modifier.width(Dimens.spacing12))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        modifier = Modifier
                            .width(148.dp)
                            .height(12.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(EuthopiarColors.SurfaceSubtle),
                    )
                    Box(
                        modifier = Modifier
                            .width(88.dp)
                            .height(9.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(EuthopiarColors.SurfaceDisabled),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(ShapeFull)
                    .background(EuthopiarColors.SurfaceDisabled),
            )
        }
    }
}
