package com.kuneplay.app.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Tv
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
import com.kuneplay.app.data.profile.ProfileWatchStats
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.tabularNumbers

/**
 * Compact active-profile statistics card (Fase 10):
 * total watch time, movies watched, and episodes watched — intentionally simple per spec 3.4.
 */
@Composable
fun ProfileWatchStatsCard(
    stats: ProfileWatchStats,
    modifier: Modifier = Modifier,
) {
    if (!stats.isReady || stats.isGuest) return

    val isAmoled = LocalAmoledMode.current
    val cardBg = if (isAmoled) {
        EuthopiarColors.GlassAmoledBase.copy(alpha = 0.92f)
    } else {
        EuthopiarColors.SurfaceLow.copy(alpha = 0.86f)
    }
    val hours = stats.totalWatchSeconds / 3600L
    val minutes = (stats.totalWatchSeconds % 3600L) / 60L
    val totalWatchLabel = if (hours > 0L) {
        stringResource(R.string.profile_stats_duration_hm, hours, minutes)
    } else {
        stringResource(R.string.profile_stats_duration_m, minutes)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_stats_card")
            .clip(ShapeCard)
            .background(cardBg)
            .border(
                width = EuthopiarGlassTokens.HairlineWidth,
                color = EuthopiarGlassTokens.HairlineBorder,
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
                        .background(EuthopiarColors.SurfaceElevated),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = EuthopiarColors.TextWhite72,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Spacer(modifier = Modifier.width(Dimens.spacing12))

                Text(
                    text = stringResource(R.string.profile_stats_title),
                    style = AppTypography.titleSmall.copy(
                        color = EuthopiarColors.TextWhite96,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(Dimens.spacing12))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
            ) {
                StatsTile(
                    label = stringResource(R.string.profile_stats_total_watch),
                    value = totalWatchLabel,
                    icon = Icons.Rounded.PlayCircle,
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("profile_stats_total_watch_value"),
                )
                StatsTile(
                    label = stringResource(R.string.profile_stats_movies),
                    value = stats.moviesWatched.toString(),
                    icon = Icons.Rounded.Movie,
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("profile_stats_movies_value"),
                )
                StatsTile(
                    label = stringResource(R.string.profile_stats_episodes),
                    value = stats.episodesWatched.toString(),
                    icon = Icons.Rounded.Tv,
                    modifier = Modifier
                        .weight(0.85f)
                        .testTag("profile_stats_episodes_value"),
                )
            }
        }
    }
}

@Composable
private fun StatsTile(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(ShapeCard)
            .background(EuthopiarColors.SurfaceSubtle)
            .padding(horizontal = Dimens.spacing10, vertical = Dimens.spacing12),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = EuthopiarColors.TextWhite54,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = AppGlassTypography.caption.copy(
                    color = EuthopiarColors.TextWhite54,
                    fontSize = 10.sp,
                ),
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = AppTypography.titleSmall.copy(
                color = EuthopiarColors.TextWhite96,
                fontWeight = FontWeight.SemiBold,
            ).tabularNumbers(),
            maxLines = 1,
        )
    }
}
