package com.kuneplay.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.kuneplay.app.R
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.data.preferences.CardScaleMode
import com.kuneplay.app.ui.library.sanitizeTitle
import com.kuneplay.app.ui.theme.AppHeadingFontFamily
import com.kuneplay.app.ui.theme.AppSmallFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.SurfaceLow
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import java.util.Locale

/**
 * Formats a raw rating string (e.g. "8.4", "8.37", "7.9/10") into a normalized
 * single-decimal score out of 10 (e.g. "8.4"), or null if absent/zero.
 */
fun formatImdbScoreValue(rawRating: String?): String? {
    if (rawRating.isNullOrBlank()) return null
    val cleaned = rawRating.trim()
        .removeSuffix("/10")
        .removePrefix("★")
        .trim()
    val numeric = cleaned.toDoubleOrNull() ?: return null
    if (numeric <= 0.0 || numeric > 10.0) return null
    return String.format(Locale.US, "%.1f", numeric)
}

/**
 * Approved Split Ledger caption rendered below vertical catalog cards across all 3 sizes:
 *
 *   Title (up to 2 lines,    |  [IMDb]
 *   baseline-aligned)        |   8.4
 *
 * Uses a 0.5dp hairline divider and stacks the real IMDb logo badge cleanly above the
 * tabular-nums score so long titles never get squeezed into illegible fragments like "The Hun...".
 */
@Composable
fun MediaCardTitleAndRatingRow(
    title: String,
    rawRating: String?,
    scaleMode: CardScaleMode,
    modifier: Modifier = Modifier
) {
    val scoreValue = remember(rawRating) { formatImdbScoreValue(rawRating) }
    val titleFontSize = CardDimensions.titleFontSize(scaleMode)
    val titleLineHeight = CardDimensions.titleLineHeight(scaleMode)
    val ratingFontSize = CardDimensions.ratingFontSize(scaleMode)
    val imdbLogoHeight = CardDimensions.imdbLogoHeight(scaleMode)
    val dividerGap = when (scaleMode) {
        CardScaleMode.COMPACT -> 6.dp
        CardScaleMode.BALANCED -> 7.dp
        CardScaleMode.FLAGSHIP -> 8.dp
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = title,
            style = TextStyle(
                fontFamily = AppHeadingFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = titleFontSize,
                lineHeight = titleLineHeight,
                letterSpacing = (-0.015).em,
                color = TextPrimary,
                platformStyle = PlatformTextStyle(includeFontPadding = false)
            ),
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        if (scoreValue != null) {
            Spacer(modifier = Modifier.width(dividerGap))

            Box(
                modifier = Modifier
                    .width(Dimens.HairlineWidth)
                    .fillMaxHeight()
                    .padding(vertical = 1.dp)
                    .background(EuthopiarColors.HairlineDivider)
            )

            Spacer(modifier = Modifier.width(dividerGap))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxHeight()
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_imdb_logo_badge),
                    contentDescription = "IMDb",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(imdbLogoHeight)
                        .aspectRatio(256f / 129f)
                        .clip(RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.height(2.5.dp))
                Text(
                    text = scoreValue,
                    style = TextStyle(
                        fontFamily = AppSmallFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = ratingFontSize,
                        lineHeight = ratingFontSize,
                        letterSpacing = 0.01.em,
                        color = Color.White.copy(alpha = 0.96f),
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Artwork-first vertical 2:3 catalog card with phone-width normalization, subtle top
 * catchlight rim illumination, tactile GPU press feedback, and the Split Ledger caption.
 */
@Composable
fun MediaCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val scaleMode = LocalCardScaleMode.current
    val windowDimensions = rememberWindowDimensions()
    val cardWidth = CardDimensions.verticalWidth(scaleMode, windowDimensions.widthDp)
    val cardShape = RoundedCornerShape(CardDimensions.posterCornerRadius(scaleMode))
    val titleTopGap = CardDimensions.titleTopSpacing(scaleMode)
    val badgePadding = if (scaleMode == CardScaleMode.COMPACT) 6.dp else Dimens.spacing8

    val typeLabel = when (item.type) {
        MediaType.MOVIE -> stringResource(R.string.media_type_movie)
        MediaType.TV_SERIES -> stringResource(R.string.media_type_series)
        MediaType.ANIME -> stringResource(R.string.media_type_anime)
        MediaType.LIVE_TV -> stringResource(R.string.media_type_live_tv)
    }
    val cleanTitle = remember(item.title) { sanitizeTitle(item.title) }
    val formattedScore = remember(item.rating) { formatImdbScoreValue(item.rating) }
    val imdbA11y = formattedScore?.let { stringResource(R.string.media_card_imdb_a11y, it) }
    val a11yDescription = buildList {
        add(cleanTitle)
        imdbA11y?.let { add(it) }
        item.year?.let { add(it.toString()) }
        add(typeLabel)
    }.joinToString(", ")

    Column(
        modifier = modifier
            .width(cardWidth)
            .semantics(mergeDescendants = true) {
                contentDescription = a11yDescription
            }
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleCard,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .tvFocusable(shape = cardShape)
    ) {
        // 2:3 Poster with subtle top catchlight rim matching PosterCard.kt
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(Dimens.posterAspectRatio)
                .clip(cardShape)
                .background(SurfaceLow)
                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineDividerSubtle, cardShape)
                .drawWithCache {
                    val outline = cardShape.createOutline(size, layoutDirection, this)
                    val path = Path().apply { addOutline(outline) }
                    val strokePx = 0.85.dp.toPx()
                    val topCatchlight = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.14f),
                        0.26f to Color.White.copy(alpha = 0.02f),
                        1.0f to Color.Transparent
                    )
                    onDrawWithContent {
                        drawContent()
                        clipPath(path) {
                            drawPath(
                                path = path,
                                brush = topCatchlight,
                                style = Stroke(width = strokePx * 2f)
                            )
                        }
                    }
                }
        ) {
            AppAsyncImage(
                model = item.posterUrl ?: item.backdropUrl,
                contentDescription = null, // decorative - merged in parent semantics
                contentScale = ContentScale.Crop,
                titleForFallback = cleanTitle,
                modifier = Modifier.fillMaxSize()
            )

            ReleaseStatusBadge(
                status = item.releaseStatus,
                releaseDate = item.releaseDate,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(badgePadding)
            )
        }

        Spacer(modifier = Modifier.height(titleTopGap))

        // Split Ledger caption with real IMDb badge tag
        MediaCardTitleAndRatingRow(
            title = cleanTitle,
            rawRating = item.rating,
            scaleMode = scaleMode
        )
    }
}
