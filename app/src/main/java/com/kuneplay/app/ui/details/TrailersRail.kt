package com.kuneplay.app.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.core.model.MediaTrailer
import com.kuneplay.app.ui.components.AppAsyncImage
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.TextTertiary
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers

@Composable
fun TrailersRail(
    trailers: List<MediaTrailer>,
    fallbackThumbUrl: String?,
    onTrailerClick: (MediaTrailer) -> Unit,
    modifier: Modifier = Modifier
) {
    if (trailers.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing16, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.details_trailers_header),
                style = AppTypography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.semantics { heading() }
            )
            if (trailers.size > 1) {
                Text(
                    text = trailers.size.toString(),
                    style = AppTypography.labelSmall.copy(fontSize = 11.5.sp).tabularNumbers(),
                    color = TextTertiary
                )
            }
        }

        Spacer(modifier = Modifier.height(Dimens.spacing8))

        LazyRow(
            contentPadding = PaddingValues(horizontal = Dimens.spacing16),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = trailers,
                key = { it.id }
            ) { trailer ->
                TrailerThumbnailCard(
                    trailer = trailer,
                    fallbackThumbUrl = fallbackThumbUrl,
                    onClick = { onTrailerClick(trailer) }
                )
            }
        }
    }
}

@Composable
private fun TrailerThumbnailCard(
    trailer: MediaTrailer,
    fallbackThumbUrl: String?,
    onClick: () -> Unit
) {
    val cardShape = RoundedCornerShape(12.dp)
    val thumbUrl = trailer.thumbnailUrl ?: fallbackThumbUrl
    val showTypeSubtitle = remember(trailer.title, trailer.type) {
        val t = trailer.type?.trim().orEmpty()
        t.isNotEmpty() && !trailer.title.trim().equals(t, ignoreCase = true) &&
            !trailer.title.contains(t, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .width(212.dp)
            .pressable(
                onClick = onClick,
                role = Role.Button,
                onClickLabel = trailer.title
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(cardShape)
                .background(Color(0xFF141418))
                .border(0.5.dp, Color.White.copy(alpha = 0.14f), cardShape),
            contentAlignment = Alignment.Center
        ) {
            AppAsyncImage(
                model = thumbUrl,
                contentDescription = trailer.title,
                contentScale = ContentScale.Crop,
                titleForFallback = trailer.title,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(7.dp))

        // Fixed footer height keeps every trailer card and the rail area rock-solid across 1-line/2-line titles and async title updates
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            verticalArrangement = Arrangement.Top
        ) {
            Text(
                text = trailer.title,
                style = AppTypography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (showTypeSubtitle) trailer.type.orEmpty() else "",
                style = AppTypography.labelSmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                ),
                color = TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
