package com.kuneplay.app.ui.components

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import com.kuneplay.app.R
import com.kuneplay.app.core.addons.CatalogMetadataMediator
import com.kuneplay.app.core.repository.ProviderRepository
import com.kuneplay.app.core.util.TmdbBridge
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.LocalHapticFeedbackEnabled
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.ItemRemovalVisualState
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.QuietRecedeMotionTokens
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.SurfaceLow
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.performQuietRemovalHaptic
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.quietRecedeArtworkEffect
import com.kuneplay.app.ui.theme.rememberAdaptiveHorizontalPadding
import com.kuneplay.app.ui.theme.rememberQuietRecedeFrame
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import com.kuneplay.app.ui.util.TrimTransparentTransformation

/**
 * Editorial Netflix / Apple TV style Continue Watching Row.
 * Uses 16:9 widescreen cards with centered bottom ClearLogo or title fallback,
 * inline episode/remaining-time micro row, and a detached in-card white progress line.
 */
@Composable
fun ContinueWatchingRow(
    items: List<PlaybackHistoryEntity>,
    onItemClick: (PlaybackHistoryEntity) -> Unit,
    onDeleteItem: ((PlaybackHistoryEntity) -> Unit)? = null,
    onClearAll: (() -> Unit)? = null,
    sectionLabelStyle: com.kuneplay.app.data.preferences.SectionLabelStyle = com.kuneplay.app.data.preferences.SectionLabelStyle.AccentBar,
    removalStates: Map<String, ItemRemovalVisualState> = emptyMap(),
    isClearingAll: Boolean = false,
    onClearAllWithVisibleIds: ((List<String>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    var itemToDelete by remember { mutableStateOf<PlaybackHistoryEntity?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    val windowDimensions = rememberWindowDimensions()
    val scaleMode = LocalCardScaleMode.current
    val horizontalGap = CardDimensions.horizontalCardGap(scaleMode)
    val bottomPadding = CardDimensions.railBottomSpacing(scaleMode)
    val reduceMotion = LocalReduceMotion.current
    val view = LocalView.current
    val hapticsEnabled = LocalHapticFeedbackEnabled.current

    val continueWatchingState = androidx.compose.runtime.saveable.rememberSaveable(
        "continue_watching_row",
        saver = androidx.compose.foundation.lazy.LazyListState.Saver
    ) {
        androidx.compose.foundation.lazy.LazyListState()
    }

    val headerAlpha by animateFloatAsState(
        targetValue = if (isClearingAll) 0f else 1f,
        animationSpec = if (reduceMotion) {
            tween(durationMillis = QuietRecedeMotionTokens.ReduceMotionFadeMs, easing = LinearOutSlowInEasing)
        } else {
            tween(
                durationMillis = QuietRecedeMotionTokens.ShelfHeaderFadeDurationMs,
                delayMillis = (QuietRecedeMotionTokens.DialogHandoffMs + QuietRecedeMotionTokens.ShelfHeaderFadeStartDelayMs).toInt(),
                easing = QuietRecedeMotionTokens.AlphaFadeEasing
            )
        },
        label = "continueWatchingHeaderAlpha"
    )

    val hasClearAction = onClearAll != null || onClearAllWithVisibleIds != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding)
    ) {
        SectionHeader(
            title = stringResource(R.string.home_continue_watching),
            style = sectionLabelStyle,
            actionLabel = if (hasClearAction) {
                stringResource(R.string.action_clear)
            } else {
                stringResource(R.string.action_see_all)
            },
            onSeeAll = if (hasClearAction) { { showClearAllDialog = true } } else null,
            modifier = if (isClearingAll || headerAlpha < 0.999f) {
                Modifier.graphicsLayer { alpha = headerAlpha }
            } else {
                Modifier
            }
        )

        LazyRow(
            state = continueWatchingState,
            contentPadding = rememberAdaptiveHorizontalPadding(
                baseStart = windowDimensions.horizontalMargin,
                baseEnd = windowDimensions.horizontalMargin
            ),
            horizontalArrangement = Arrangement.spacedBy(horizontalGap),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                items = items,
                key = { it.id }
            ) { item ->
                val visualState = removalStates[item.id] ?: ItemRemovalVisualState.Idle
                ContinueWatchingCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongClick = { itemToDelete = item },
                    visualState = visualState,
                    modifier = Modifier.animateItem(
                        fadeInSpec = null,
                        fadeOutSpec = null,
                        placementSpec = when {
                            isClearingAll -> null
                            reduceMotion -> QuietRecedeMotionTokens.ReduceMotionPlacementSpec
                            else -> QuietRecedeMotionTokens.RowPlacementSpring
                        }
                    )
                )
            }
        }
    }

    itemToDelete?.let { item ->
        val metadata = if (item.seasonNumber != null && item.episodeNumber != null) {
            stringResource(R.string.home_cw_season_episode_full, item.seasonNumber, item.episodeNumber)
        } else {
            val rawType = item.mediaType?.lowercase()
            when {
                rawType == null || rawType.contains("movie") -> stringResource(R.string.media_type_movie)
                rawType.contains("anime") -> stringResource(R.string.media_type_anime)
                rawType.contains("tv") || rawType.contains("series") -> stringResource(R.string.media_type_series)
                else -> item.mediaType.replaceFirstChar { it.uppercase() }
            }
        }
        EuthopiarGlassDialog(
            onDismissRequest = { itemToDelete = null },
            title = stringResource(R.string.home_cw_remove_title),
            message = stringResource(R.string.home_cw_remove_message, item.title),
            confirmText = stringResource(R.string.action_remove),
            dismissText = stringResource(R.string.action_cancel),
            icon = LucideIcons.EyeOff,
            isDestructive = true,
            itemPreview = {
                EuthopiarDialogSingleItemRow(
                    title = item.title,
                    metadata = metadata,
                    posterUrl = item.posterUrl
                )
            },
            onConfirm = {
                performQuietRemovalHaptic(view, enabled = hapticsEnabled)
                onDeleteItem?.invoke(item)
                itemToDelete = null
            },
            onDismiss = { itemToDelete = null }
        )
    }

    if (showClearAllDialog) {
        EuthopiarGlassDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = stringResource(R.string.home_cw_clear_title),
            message = stringResource(R.string.home_cw_clear_message),
            confirmText = stringResource(R.string.action_clear_all),
            dismissText = stringResource(R.string.action_cancel),
            icon = LucideIcons.EyeOff,
            isDestructive = true,
            onConfirm = {
                performQuietRemovalHaptic(view, enabled = hapticsEnabled)
                val visibleIds = continueWatchingState.layoutInfo.visibleItemsInfo
                    .mapNotNull { it.key as? String }
                if (onClearAllWithVisibleIds != null) {
                    onClearAllWithVisibleIds(visibleIds)
                } else {
                    onClearAll?.invoke()
                }
                showClearAllDialog = false
            },
            onDismiss = { showClearAllDialog = false }
        )
    }
}

@Composable
fun ContinueWatchingCard(
    item: PlaybackHistoryEntity,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    visualState: ItemRemovalVisualState = ItemRemovalVisualState.Idle,
    modifier: Modifier = Modifier
) {
    val scaleMode = LocalCardScaleMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val recedeFrame = rememberQuietRecedeFrame(visualState = visualState)
    val windowDimensions = rememberWindowDimensions()
    val cardWidth = CardDimensions.horizontalWidth(scaleMode, windowDimensions.widthDp)

    val progress = if (item.durationMs > 0) {
        (item.currentPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val isAnime = item.mediaType?.contains("anime", ignoreCase = true) == true
    val isTv = item.seasonNumber != null || item.episodeNumber != null ||
        item.mediaType?.contains("tv", ignoreCase = true) == true ||
        item.mediaType?.contains("series", ignoreCase = true) == true ||
        isAnime

    val initialLogo = remember(item.mediaId, isTv) {
        TmdbBridge.getCachedLogo(item.mediaId, isTv)
            ?: CatalogMetadataMediator.getCachedLogoUrl(item.mediaId)
    }
    var resolvedLogoUrl by remember(item.mediaId) { mutableStateOf(initialLogo) }
    var logoLoadFailed by remember(item.mediaId) { mutableStateOf(false) }
    LaunchedEffect(item.mediaId, isTv) {
        if (resolvedLogoUrl.isNullOrBlank()) {
            resolvedLogoUrl = ProviderRepository.Default
                .resolveLogoUrlZeroCloudflare(item.mediaId, isTv)
        }
    }

    val episodeLabel = when {
        item.seasonNumber != null && item.episodeNumber != null -> "S${item.seasonNumber} · E${item.episodeNumber}"
        item.seasonNumber != null -> stringResource(R.string.details_season_number, item.seasonNumber)
        item.episodeNumber != null -> stringResource(R.string.home_cw_episode_short, item.episodeNumber)
        else -> null
    }

    val timeLeftLabel = if (item.durationMs > 0L) {
        val remainingMs = (item.durationMs - item.currentPositionMs).coerceAtLeast(0L)
        val totalMinutesLeft = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        if (totalMinutesLeft >= 60) {
            val hrs = totalMinutesLeft / 60
            val mins = totalMinutesLeft % 60
            if (mins == 0) {
                stringResource(R.string.home_cw_hours_left, hrs)
            } else {
                stringResource(R.string.home_cw_hours_minutes_left, hrs, mins)
            }
        } else {
            stringResource(R.string.hero_minutes_left, totalMinutesLeft)
        }
    } else {
        null
    }

    val titleShadowOffset = with(density) { 1.5.dp.toPx() }
    val titleShadow = remember(titleShadowOffset) {
        Shadow(
            color = Color.Black.copy(alpha = 0.75f),
            offset = Offset(0f, titleShadowOffset),
            blurRadius = 5f
        )
    }
    val metaShadowOffset = with(density) { 1.dp.toPx() }
    val metaShadow = remember(metaShadowOffset) {
        Shadow(
            color = Color.Black.copy(alpha = 0.70f),
            offset = Offset(0f, metaShadowOffset),
            blurRadius = 4f
        )
    }

    Box(
        modifier = modifier
            .width(cardWidth)
            .aspectRatio(Dimens.backdropAspectRatio)
            .pressable(
                enabled = visualState is ItemRemovalVisualState.Idle,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .tvFocusable(shape = ShapeM)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .quietRecedeArtworkEffect(
                    frame = recedeFrame,
                    blurEnabled = uiBlurEnabled,
                    isLowEnd = isLowEnd
                )
                .clip(ShapeM)
                .background(SurfaceLow)
        ) {
            AppAsyncImage(
                model = item.backdropUrl ?: item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                titleForFallback = item.title,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Smooth bottom cinema gradient scrim for legibility across bright & dark frames
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (recedeFrame.isActive) {
                        Modifier.graphicsLayer { alpha = recedeFrame.hairlineAlpha }
                    } else {
                        Modifier
                    }
                )
                .clip(ShapeM)
                .drawWithCache {
                    val scrimBrush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.34f to Color.Transparent,
                        0.68f to Color.Black.copy(alpha = 0.50f),
                        1.0f to Color.Black.copy(alpha = 0.88f)
                    )
                    onDrawBehind {
                        drawRect(brush = scrimBrush)
                    }
                }
        )

        // Crisp 0.5dp hairline border decoupled from artwork blur/scale
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (recedeFrame.isActive) {
                        Modifier.graphicsLayer { alpha = recedeFrame.hairlineAlpha }
                    } else {
                        Modifier
                    }
                )
                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineDividerSubtle, ShapeM)
        )

        // Centered bottom ClearLogo / fallback title + inline meta + detached white progress line
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(ShapeM)
                .then(
                    if (recedeFrame.isActive) {
                        Modifier.graphicsLayer { alpha = recedeFrame.badgeAlpha }
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 10.dp, vertical = 9.dp)
        ) {
            if (!resolvedLogoUrl.isNullOrBlank() && !logoLoadFailed) {
                val logoRequest = remember(resolvedLogoUrl, context) {
                    ImageRequest.Builder(context)
                        .data(resolvedLogoUrl)
                        .crossfade(true)
                        .transformations(TrimTransparentTransformation())
                        .build()
                }
                AsyncImage(
                    model = logoRequest,
                    contentDescription = item.title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    onError = { logoLoadFailed = true },
                    modifier = Modifier
                        .heightIn(min = 18.dp, max = 30.dp)
                        .widthIn(max = cardWidth * 0.72f)
                )
            } else {
                Text(
                    text = item.title,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = AppTypography.titleSmall.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.01).em,
                        color = Color.White,
                        shadow = titleShadow
                    )
                )
            }

            if (episodeLabel != null || timeLeftLabel != null || progress > 0f) {
                Spacer(modifier = Modifier.height(7.dp))
            }

            if (episodeLabel != null || timeLeftLabel != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (episodeLabel != null) {
                        Text(
                            text = episodeLabel,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.5.sp,
                                color = Color.White.copy(alpha = 0.80f),
                                shadow = metaShadow
                            ).tabularNumbers(),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    if (timeLeftLabel != null) {
                        Text(
                            text = timeLeftLabel,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.5.sp,
                                color = Color.White.copy(alpha = 0.84f),
                                shadow = metaShadow
                            ).tabularNumbers(),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (progress > 0f) {
                if (episodeLabel != null || timeLeftLabel != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.24f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.94f))
                    )
                }
            }
        }
    }
}
