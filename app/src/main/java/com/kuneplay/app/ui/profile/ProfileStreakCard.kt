package com.kuneplay.app.ui.profile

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.core.streak.StreakState
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.tabularNumbers

/**
 * Profile/Settings streak summary showing current streak, longest streak, and today's progress (Fase 9).
 */
@Composable
fun ProfileStreakCard(
    state: StreakState,
    modifier: Modifier = Modifier,
) {
    if (state.isGuest || !state.isReady) return

    val isAmoled = LocalAmoledMode.current
    val minMinutes = (state.minSecondsRequired / 60).coerceAtLeast(1)
    val cardBg = if (isAmoled) {
        EuthopiarColors.GlassAmoledBase.copy(alpha = 0.92f)
    } else {
        EuthopiarColors.SurfaceLow.copy(alpha = 0.86f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_streak_card")
            .clip(ShapeCard)
            .background(cardBg)
            .border(
                width = EuthopiarGlassTokens.HairlineWidth,
                color = if (state.isTodayCompleted) Accent.copy(alpha = 0.45f) else EuthopiarGlassTokens.HairlineBorder,
                shape = ShapeCard,
            )
            .padding(Dimens.spacing16),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isTodayCompleted) Accent.copy(alpha = 0.16f) else EuthopiarColors.SurfaceElevated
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
                        modifier = Modifier.size(18.dp),
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.spacing12))

                Text(
                    text = stringResource(R.string.streak_profile_title),
                    style = AppTypography.titleSmall.copy(
                        color = EuthopiarColors.TextWhite96,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.weight(1f),
                )

                if (state.isTodayCompleted) {
                    Icon(
                        imageVector = LucideIcons.Check,
                        contentDescription = stringResource(R.string.streak_progress_done, minMinutes, minMinutes),
                        tint = Accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = if (state.isTodayCompleted) {
                        stringResource(R.string.streak_progress_done, minMinutes, minMinutes)
                    } else {
                        stringResource(R.string.streak_progress_label, state.todayMinutes, minMinutes)
                    },
                    style = AppGlassTypography.caption.copy(
                        color = if (state.isTodayCompleted) Accent else EuthopiarColors.TextWhite72,
                        fontSize = 11.sp,
                    ).tabularNumbers(),
                )
            }

            Spacer(modifier = Modifier.height(Dimens.spacing12))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(ShapeCard)
                        .background(EuthopiarColors.SurfaceSubtle)
                        .padding(Dimens.spacing12),
                ) {
                    Text(
                        text = stringResource(R.string.streak_profile_current),
                        style = AppGlassTypography.caption.copy(
                            color = EuthopiarColors.TextWhite54,
                            fontSize = 11.sp,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.streak_profile_days_value, state.currentStreak),
                        style = AppTypography.titleMedium.copy(
                            color = EuthopiarColors.TextWhite96,
                            fontWeight = FontWeight.SemiBold,
                        ).tabularNumbers(),
                        modifier = Modifier.testTag("profile_streak_current_value"),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(ShapeCard)
                        .background(EuthopiarColors.SurfaceSubtle)
                        .padding(Dimens.spacing12),
                ) {
                    Text(
                        text = stringResource(R.string.streak_profile_longest),
                        style = AppGlassTypography.caption.copy(
                            color = EuthopiarColors.TextWhite54,
                            fontSize = 11.sp,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.streak_profile_days_value, state.longestStreak),
                        style = AppTypography.titleMedium.copy(
                            color = EuthopiarColors.TextWhite96,
                            fontWeight = FontWeight.SemiBold,
                        ).tabularNumbers(),
                        modifier = Modifier.testTag("profile_streak_longest_value"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(Dimens.spacing12))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(ShapeFull)
                    .background(EuthopiarColors.SurfaceElevated),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(state.todayProgressFraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(ShapeFull)
                        .background(Accent),
                )
            }
        }
    }
}
