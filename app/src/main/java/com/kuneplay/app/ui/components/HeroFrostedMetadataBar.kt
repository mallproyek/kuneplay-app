package com.kuneplay.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.RottenTomatoesFresh
import com.kuneplay.app.ui.theme.RottenTomatoesRotten
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

private data class HeroChipData(
    val iconRes: Int,
    val text: String,
    val contentDescription: String?,
    val iconTint: Color = Color.White.copy(alpha = 0.88f),
    val textWeight: FontWeight = FontWeight.Medium,
    val isFullColorBadge: Boolean = false
)

/**
 * Pill-free editorial Hero Metadata row placed directly under the title logo.
 *
 * Renders inline metadata with crisp typography drop shadows so icons and scores stay readable
 * over bright posters on both AMOLED and non-AMOLED displays without glass boxes or muddy blurs.
 */
@Composable
fun HeroMetadataChips(
    year: Int?,
    type: MediaType?,
    quality: String?,
    contentRating: String?,
    imdbRating: String?,
    rottenTomatoesRating: String?,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null
) {
    val localizedTypeLabel = when (type) {
        MediaType.MOVIE -> stringResource(R.string.media_type_movie)
        MediaType.TV_SERIES -> stringResource(R.string.media_type_series)
        MediaType.ANIME -> stringResource(R.string.media_type_anime)
        MediaType.LIVE_TV -> stringResource(R.string.media_type_live_tv)
        null -> null
    }

    val items = remember(year, type, localizedTypeLabel, quality, contentRating, imdbRating, rottenTomatoesRating) {
        buildList {
            year?.let { y ->
                add(
                    HeroChipData(
                        iconRes = R.drawable.ic_year_calendar,
                        text = "$y",
                        contentDescription = "$y"
                    )
                )
            }

            type?.let { t ->
                val iconRes = when (t) {
                    MediaType.MOVIE -> R.drawable.ic_type_movie_clapperboard
                    MediaType.TV_SERIES -> R.drawable.ic_type_tv_monitor
                    MediaType.ANIME -> R.drawable.ic_type_tv_monitor
                    else -> R.drawable.ic_type_movie_clapperboard
                }
                val label = localizedTypeLabel ?: t.name.replace("_", " ")
                add(
                    HeroChipData(
                        iconRes = iconRes,
                        text = label,
                        contentDescription = label
                    )
                )
            }

            if (!contentRating.isNullOrBlank()) {
                add(
                    HeroChipData(
                        iconRes = R.drawable.ic_age_rating_shield,
                        text = contentRating.trim(),
                        contentDescription = "Content rating $contentRating",
                        textWeight = FontWeight.SemiBold
                    )
                )
            }

            val formattedImdbScore = formatImdbScoreValue(imdbRating)
            if (formattedImdbScore != null) {
                add(
                    HeroChipData(
                        iconRes = R.drawable.ic_imdb_logo_badge,
                        text = "$formattedImdbScore/10",
                        contentDescription = "IMDb rating $formattedImdbScore out of 10",
                        textWeight = FontWeight.SemiBold,
                        isFullColorBadge = true
                    )
                )
            }

            if (!rottenTomatoesRating.isNullOrBlank()) {
                val trimmedRt = rottenTomatoesRating.trim()
                val cleanRt = if (trimmedRt.endsWith("%")) trimmedRt else "$trimmedRt%"
                val scoreInt = trimmedRt.replace("%", "").toIntOrNull() ?: 0
                val rtColor = if (scoreInt >= 60) RottenTomatoesFresh else RottenTomatoesRotten
                add(
                    HeroChipData(
                        iconRes = R.drawable.ic_rating_tomato,
                        text = cleanRt,
                        contentDescription = "Rotten Tomatoes score $cleanRt",
                        iconTint = rtColor,
                        textWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }

    if (items.isEmpty()) return

    HeroMetadataChipsLayout(
        chips = items,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroMetadataChipsLayout(
    chips: List<HeroChipData>,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val shadowOffsetY = with(density) { 1.dp.toPx() }
    val textShadow = remember(shadowOffsetY) {
        Shadow(
            color = Color.Black.copy(alpha = 0.65f),
            offset = Offset(0f, shadowOffsetY),
            blurRadius = 5f
        )
    }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        chips.forEachIndexed { index, chip ->
            if (index > 0) {
                Text(
                    text = "·",
                    style = AppTypography.badge.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.48f),
                        shadow = textShadow
                    ),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clearAndSetSemantics {}
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {
                    if (chip.contentDescription != null) {
                        this.contentDescription = chip.contentDescription
                    }
                }
            ) {
                if (chip.isFullColorBadge) {
                    Image(
                        painter = painterResource(chip.iconRes),
                        contentDescription = null,
                        modifier = Modifier
                            .height(13.dp)
                            .aspectRatio(256f / 129f)
                            .clip(RoundedCornerShape(2.dp))
                    )
                } else {
                    Icon(
                        painter = painterResource(chip.iconRes),
                        contentDescription = null,
                        tint = chip.iconTint,
                        modifier = Modifier.size(13.5.dp)
                    )
                }

                Text(
                    text = chip.text,
                    style = AppTypography.badge.tabularNumbers().copy(
                        fontSize = 12.sp,
                        fontWeight = chip.textWeight,
                        letterSpacing = (-0.01).em,
                        color = Color.White.copy(alpha = 0.94f),
                        shadow = textShadow
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
