package com.kuneplay.app.ui.library.components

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.download.DownloadItem
import com.kuneplay.app.ui.components.AppAsyncImage
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.library.LibraryColors
import com.kuneplay.app.ui.library.LibraryDimens
import com.kuneplay.app.ui.library.LibraryTypography
import com.kuneplay.app.ui.library.sanitizeTitle
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.appleFrostedEdgeIllumination
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.playButtonSpringPress
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers

/**
 * Editorial Continue Watching card:
 * - Wide card with concentric corners (16dp outer, 8dp inner chip with 8-12dp inset), backdrop image, dark scrim
 * - Top-left: small glass chip with remaining time (11sp tabular)
 * - Bottom-left: title (26sp medium) with episode info under it in muted text
 * - Bottom-right: solid white play circle (40dp visual inside 48dp touch box)
 * - Along bottom edge: thin 2dp GPU-scaled progress bar
 */
@Composable
fun ContinueWatchingCard(
    historyItem: PlaybackHistoryEntity,
    downloadItem: DownloadItem?,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    onCardClick: () -> Unit = onPlay
) {
    val reduceMotion = LocalReduceMotion.current
    val isAnime = historyItem.mediaType?.contains("anime", ignoreCase = true) == true
    val isTv = historyItem.seasonNumber != null || historyItem.episodeNumber != null ||
        historyItem.mediaType?.contains("tv", ignoreCase = true) == true ||
        historyItem.mediaType?.contains("series", ignoreCase = true) == true ||
        isAnime
    val isSeries = isTv && (historyItem.seasonNumber != null || historyItem.episodeNumber != null || !historyItem.mediaType.equals("movie", ignoreCase = true))

    val effectiveDurationMs = if (historyItem.durationMs > 0L) {
        historyItem.durationMs
    } else {
        if (isSeries) 50L * 60000L else 110L * 60000L
    }

    val progress = if (effectiveDurationMs > 0L) {
        (historyItem.currentPositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "continueCardProgress"
    )

    val remainingMs = (effectiveDurationMs - historyItem.currentPositionMs).coerceAtLeast(0L)
    val remainingMinutes = (remainingMs / (1000 * 60)).coerceAtLeast(1)
    val remainingText = if (remainingMinutes >= 60) {
        val h = remainingMinutes / 60
        val m = remainingMinutes % 60
        "${h}h ${m}m left"
    } else {
        "${remainingMinutes}m left"
    }

    val epInfo = when {
        historyItem.seasonNumber != null && historyItem.episodeNumber != null -> "S${historyItem.seasonNumber}:E${historyItem.episodeNumber}"
        historyItem.seasonNumber != null -> "Season ${historyItem.seasonNumber}"
        historyItem.episodeNumber != null -> "Ep ${historyItem.episodeNumber}"
        else -> if (isSeries) "Series" else "Movie"
    }

    val displaySubtitle = buildString {
        append(epInfo)
        historyItem.episodeTitle?.takeIf { it.isNotBlank() }?.let {
            append(" · ${sanitizeTitle(it)}")
        }
    }

    val cardA11y = "Continue watching ${historyItem.title}, $remainingText, $displaySubtitle"

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(Dimens.backdropAspectRatio)
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleCard,
                role = Role.Button,
                onClickLabel = "View ${historyItem.title} details",
                onClick = onCardClick
            )
            .clip(ShapeCard)
            .background(LibraryColors.Surface)
            .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeCard)
            .semantics(mergeDescendants = true) {
                contentDescription = cardA11y
            }
    ) {
        // Backdrop image
        val imageUrl = historyItem.backdropUrl ?: historyItem.posterUrl
        AppAsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            titleForFallback = sanitizeTitle(historyItem.title),
            modifier = Modifier.fillMaxSize()
        )

        // Dark gradient overlay at bottom for strong readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            EuthopiarColors.Background.copy(alpha = 0.35f),
                            EuthopiarColors.Background.copy(alpha = 0.60f),
                            EuthopiarColors.Background.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        // Top row: remaining-time chip + optional offline badge without collision
        val isAmoledChip = LocalAmoledMode.current
        val isLiquidChip = LocalGlassStyle.current == GlassStyle.LIQUID
        val chipBg = if (isLiquidChip) {
            EuthopiarLiquidGlassTokens.glazeFill(isAmoledChip).copy(alpha = 0.56f)
        } else {
            EuthopiarGlassTokens.chromeFill(isAmoledChip)
        }
        val chipEdge = if (isLiquidChip) {
            Modifier.liquidGlassButtonEdgeOverlay(shape = ShapeS, isAmoled = isAmoledChip)
        } else {
            Modifier.appleFrostedEdgeIllumination(
                shape = ShapeS,
                isAmoled = isAmoledChip,
                borderWidth = EuthopiarGlassTokens.HairlineWidth,
                borderColorOverride = EuthopiarGlassTokens.HairlineBorder,
                showBodySheen = true,
                showInnerTopGlow = true
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart)
                .padding(Dimens.spacing12),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .clip(ShapeS)
                    .background(chipBg)
                    .then(chipEdge)
                    .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4)
            ) {
                Text(
                    text = "Continue · $remainingText",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        color = Color.White
                    ).tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (downloadItem != null) {
                Spacer(modifier = Modifier.width(Dimens.spacing8))
                OfflinePosterBadge(downloadItem = downloadItem)
            }
        }

        // Bottom section with Title, Episode Info, and Solid White Play Circle (48dp touch wrapper)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(start = Dimens.spacing16, end = Dimens.spacing12, bottom = Dimens.spacing12),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = Dimens.spacing12, bottom = Dimens.spacing4)
            ) {
                Text(
                    text = sanitizeTitle(historyItem.title),
                    style = LibraryTypography.continueCardTitle26,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = displaySubtitle,
                    style = LibraryTypography.rowSubline.copy(color = EuthopiarColors.TextWhite54),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .size(Dimens.minTouchTarget)
                    .playButtonSpringPress(
                        role = Role.Button,
                        onClickLabel = "Play",
                        onClick = onPlay
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(Dimens.spacing40)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = LucideIcons.Play,
                        contentDescription = null,
                        tint = EuthopiarColors.TextDark,
                        modifier = Modifier.size(Dimens.iconL)
                    )
                }
            }
        }

        // Along very bottom edge: thin 2dp GPU-scaled progress bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(LibraryDimens.progressBarHeight)
                .align(Alignment.BottomStart)
                .background(LibraryColors.ProgressTrack)
        ) {
            if (animatedProgress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = animatedProgress
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .background(LibraryColors.ProgressFill)
                )
            }
        }
    }
}
