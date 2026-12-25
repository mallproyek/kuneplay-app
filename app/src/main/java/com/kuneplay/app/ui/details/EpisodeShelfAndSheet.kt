package com.kuneplay.app.ui.details

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.outlined.CastConnected
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.preferences.EpisodeLayoutStyle
import com.kuneplay.app.download.DownloadItem
import com.kuneplay.app.download.DownloadRepository
import com.kuneplay.app.download.DownloadState
import com.kuneplay.app.ui.components.AnchoredInWindowGlassPopup
import com.kuneplay.app.ui.components.AppAsyncImage
import com.kuneplay.app.ui.components.formatImdbScoreValue
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.TextTertiary
import com.kuneplay.app.ui.theme.TextWhite54
import com.kuneplay.app.ui.theme.TextWhite72
import com.kuneplay.app.ui.theme.adaptiveGlassSurface
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val HorizCardWidth = 240.dp
private val HorizThumbHeight = 135.dp
private val HorizCardGap = 12.dp
private val HorizFooterGap = 7.dp
private val HorizFooterHeight = 46.dp
private val HorizCardTotalHeight = HorizThumbHeight + HorizFooterGap + HorizFooterHeight
private val VertThumbWidth = 128.dp
private val VertThumbHeight = 72.dp
private val VertRowVerticalPad = 10.dp
private val VertRowHeight = VertThumbHeight + VertRowVerticalPad * 2
private const val ThumbMorphScale = 128f / 240f
private const val HorizThumbCornerDp = 12f
private const val VertThumbCornerDp = 10f

private enum class EpisodeMorphStyle {
    /** "See all" / "Show less": staggered waterfall peel with gentle Y jelly bounce. */
    WATERFALL_JELLY,
    /** Layout toggle button: cohesive sweeping ribbon fan arc with slight card tilt & zero bounce. */
    RIBBON_FAN
}

private fun formatEpisodeTimeLeft(playback: PlaybackHistoryEntity?): String? {
    if (playback == null || playback.durationMs <= 0L || playback.isCompleted) return null
    val remainingMs = (playback.durationMs - playback.currentPositionMs).coerceAtLeast(0L)
    if (remainingMs <= 0L) return null
    val totalMinutes = (remainingMs / 60_000L).toInt()
    return when {
        totalMinutes < 1 -> "<1m left"
        totalMinutes < 60 -> "${totalMinutes}m left"
        else -> {
            val h = totalMinutes / 60
            val m = totalMinutes % 60
            if (m == 0) "${h}h left" else "${h}h ${m}m left"
        }
    }
}

private fun cleanEpisodeTitle(episode: EpisodeItem, fallback: String): String {
    val rawTitle = episode.title.trim()
    return when {
        rawTitle.matches(Regex("""^(?:Episode\s+)?${episode.episodeNumber}[:.\s\-]+.*""", RegexOption.IGNORE_CASE)) -> rawTitle
        rawTitle.isBlank() -> fallback
        else -> "${episode.episodeNumber}. $rawTitle"
    }
}

private class MorphSnapshot(
    val items: List<EpisodeItem>,
    val startXById: Map<String, Float>,
    val fromVertical: Boolean,
    val style: EpisodeMorphStyle,
    val epoch: Int,
    val returnShelfIndex: Int,
    val returnShelfOffsetPx: Int
)

private class MorphCardAnimState(
    startP: Float
) {
    val progress = Animatable(startP)
}

private class MorphCardGeometry(
    val startX: Float,
    val endX: Float,
    val startY: Float,
    val endY: Float,
    val isEven: Boolean
)

/**
 * Dual-mode Episode section for TV/Anime on Media Details:
 * - Unboxed, large typographic Season selector & See all / Show less controls (zero outer borders, >=48dp touch area).
 * - Season poster (`2:3`) and yellow IMDb score badge overlaid cleanly upon the `16:9` episode thumbnail.
 * - Two DISTINCT liquid transitions:
 *   1. `See all` / `Show less` -> staggered **Waterfall Jelly** cascade (`dampingRatio 0.66` Y settle + velocity `tanh` squash).
 *   2. Layout toggle (`Horizontal` <-> `Vertical`) -> simultaneous **Ribbon Fan** sweep (diagonal curve + gentle card tilt, zero bounce).
 * - Zero pop-in/refresh on settle: Download & 3-dot buttons stay mounted inside the same live `key(episode.id)` node
 *   throughout the entire morph and into the resting vertical list.
 * - Strictly ONE horizontal `2.dp` playback progress bar per episode (downloads report status via icon + `%` text).
 */
data class EpisodeShelfState(
    val detail: MediaDetail,
    val selectedSeason: Int,
    val seasonEpisodes: List<EpisodeItem>,
    val targetEpisodeId: String?,
    val episodePlaybackMap: Map<Pair<Int, Int>, PlaybackHistoryEntity>,
    val episodeDownloadMap: Pair<Map<String, DownloadItem>, Map<Pair<Int, Int>, DownloadItem>>,
    val episodeLayoutStyle: EpisodeLayoutStyle = EpisodeLayoutStyle.HORIZONTAL,
    val selectedChunkIndex: Int = 0,
    val chunkSize: Int = 20,
    val isTvConnected: Boolean = false,
    val connectedTvName: String? = null
)

data class EpisodeShelfCallbacks(
    val onSelectChunk: (Int) -> Unit = {},
    val onToggleEpisodeLayout: () -> Unit = {},
    val onSelectSeason: () -> Unit,
    val onOpenBatchDownload: () -> Unit = {},
    val onPlayEpisode: (EpisodeItem) -> Unit,
    val onDownloadEpisode: (EpisodeItem) -> Unit,
    val onToggleWatched: (EpisodeItem) -> Unit,
    val onAddToPlaylistEpisode: (EpisodeItem) -> Unit,
    val onPlayOnTvEpisode: ((EpisodeItem) -> Unit)? = null,
    val onShowMessage: (String) -> Unit = {}
)

/**
 * Wraps EpisodeShelfSection parameters into state/callback structs so DEX register pressure
 * stays well below 255 on Android 16 (API 36) ART bytecode verification (fixes VerifyError).
 */
@Composable
fun EpisodeShelfSection(
    state: EpisodeShelfState,
    callbacks: EpisodeShelfCallbacks,
    modifier: Modifier = Modifier
) {
    val detail = state.detail
    val selectedSeason = state.selectedSeason
    val seasonEpisodes = state.seasonEpisodes
    val targetEpisodeId = state.targetEpisodeId
    val episodePlaybackMap = state.episodePlaybackMap
    val episodeDownloadMap = state.episodeDownloadMap
    val episodeLayoutStyle = state.episodeLayoutStyle
    val selectedChunkIndex = state.selectedChunkIndex
    val chunkSize = state.chunkSize
    val isTvConnected = state.isTvConnected
    val connectedTvName = state.connectedTvName
    val onSelectChunk = callbacks.onSelectChunk
    val onToggleEpisodeLayout = callbacks.onToggleEpisodeLayout
    val onSelectSeason = callbacks.onSelectSeason
    val onOpenBatchDownload = callbacks.onOpenBatchDownload
    val onPlayEpisode = callbacks.onPlayEpisode
    val onDownloadEpisode = callbacks.onDownloadEpisode
    val onToggleWatched = callbacks.onToggleWatched
    val onAddToPlaylistEpisode = callbacks.onAddToPlaylistEpisode
    val onPlayOnTvEpisode = callbacks.onPlayOnTvEpisode
    val onShowMessage = callbacks.onShowMessage
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val reduceMotion = LocalReduceMotion.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    // Optimistic local copy so Layout Toggle fires synchronously on Frame 0 (zero DataStore lag)
    var localLayoutStyle by remember(detail.id, selectedSeason) { mutableStateOf(episodeLayoutStyle) }
    var isSeeAllExpanded by remember(detail.id, selectedSeason) { mutableStateOf(false) }
    var hasInitialShelfScroll by remember(detail.id, selectedSeason) { mutableStateOf(false) }
    var manualChunkOverride by remember(detail.id, selectedSeason) { mutableStateOf(false) }
    var activeMorph by remember(detail.id, selectedSeason) { mutableStateOf<MorphSnapshot?>(null) }
    var morphEpoch by remember(detail.id, selectedSeason) { mutableIntStateOf(0) }
    var lastSyncedLayoutProp by remember(detail.id, selectedSeason) { mutableStateOf(episodeLayoutStyle) }

    var expandedDescEpId by remember(detail.id, selectedSeason, selectedChunkIndex) { mutableStateOf<String?>(null) }
    var containerWidthPx by remember { mutableStateOf(0f) }
    var pinnedStartIndex by remember(detail.id, selectedSeason) { mutableIntStateOf(0) }
    var pinnedReturnShelfIndex by remember(detail.id, selectedSeason) { mutableIntStateOf(0) }
    var pinnedReturnShelfOffsetPx by remember(detail.id, selectedSeason) { mutableIntStateOf(0) }
    var pendingShelfRestore by remember(detail.id, selectedSeason) { mutableStateOf<Pair<Int, Int>?>(null) }
    var pendingChunkIndex by remember(detail.id, selectedSeason) { mutableStateOf<Int?>(null) }

    val showVertical = (localLayoutStyle == EpisodeLayoutStyle.VERTICAL) || isSeeAllExpanded
    val isMorphing = activeMorph != null

    val seasonPosterUrl = detail.seasonPosters[selectedSeason] ?: detail.posterUrl ?: detail.backdropUrl

    val targetIndex = remember(seasonEpisodes, targetEpisodeId) {
        if (targetEpisodeId == null) 0
        else seasonEpisodes.indexOfFirst { it.id == targetEpisodeId }.coerceAtLeast(0)
    }
    val shelfEpisodes = remember(seasonEpisodes, targetIndex) {
        if (seasonEpisodes.size <= 24) seasonEpisodes
        else {
            val end = ((targetIndex - 2).coerceAtLeast(0) + 24).coerceAtMost(seasonEpisodes.size)
            val start = (end - 24).coerceAtLeast(0)
            seasonEpisodes.subList(start, end)
        }
    }
    val shelfTargetIndex = remember(shelfEpisodes, targetEpisodeId) {
        if (targetEpisodeId == null) 0
        else shelfEpisodes.indexOfFirst { it.id == targetEpisodeId }.coerceAtLeast(0)
    }

    // Auto-scroll to active episode ONCE per show/season load — never yank scroll on toggle/collapse!
    LaunchedEffect(detail.id, selectedSeason, shelfEpisodes.size) {
        if (!hasInitialShelfScroll && !showVertical && shelfEpisodes.isNotEmpty()) {
            if (shelfTargetIndex in shelfEpisodes.indices) {
                listState.scrollToItem(shelfTargetIndex)
            }
            hasInitialShelfScroll = true
        }
    }

    LaunchedEffect(pendingShelfRestore, showVertical, isMorphing) {
        val target = pendingShelfRestore
        if (target != null && !showVertical && !isMorphing) {
            if (target.first in shelfEpisodes.indices) {
                listState.scrollToItem(target.first, target.second.coerceAtLeast(0))
            }
            pendingShelfRestore = null
        }
    }

    val chunkCount = if (seasonEpisodes.size > chunkSize) (seasonEpisodes.size + chunkSize - 1) / chunkSize else 1
    val safeChunk = selectedChunkIndex.coerceIn(0, (chunkCount - 1).coerceAtLeast(0))
    val displayedVerticalEpisodes = remember(seasonEpisodes, safeChunk, chunkCount, chunkSize, manualChunkOverride, pinnedStartIndex, showVertical) {
        if (!manualChunkOverride && pinnedStartIndex > 0 && pinnedStartIndex < seasonEpisodes.size) {
            val end = minOf(pinnedStartIndex + chunkSize, seasonEpisodes.size)
            seasonEpisodes.subList(pinnedStartIndex, end)
        } else if (chunkCount <= 1) {
            seasonEpisodes
        } else {
            val start = safeChunk * chunkSize
            seasonEpisodes.subList(start, minOf(start + chunkSize, seasonEpisodes.size))
        }
    }

    val horizPadPx = with(density) { Dimens.spacing16.toPx() }
    val horizCardWPx = with(density) { HorizCardWidth.toPx() }
    val horizGapPx = with(density) { HorizCardGap.toPx() }
    val vertRowHPx = with(density) { VertRowHeight.toPx() }
    val stridePx = horizCardWPx + horizGapPx

    fun buildMorphSnapshot(
        fromVertical: Boolean,
        style: EpisodeMorphStyle
    ): MorphSnapshot {
        val visibleInfo = listState.layoutInfo.visibleItemsInfo
        val startXMap = HashMap<String, Float>()
        if (!fromVertical && visibleInfo.isNotEmpty()) {
            val firstVis = visibleInfo.first()
            val firstEp = shelfEpisodes.getOrNull(firstVis.index) ?: shelfEpisodes.first()
            val overallIdx = seasonEpisodes.indexOfFirst { it.id == firstEp.id }.coerceAtLeast(0)
            val safePositiveOffset = (-firstVis.offset).coerceAtLeast(0)
            pinnedStartIndex = overallIdx
            pinnedReturnShelfIndex = firstVis.index
            pinnedReturnShelfOffsetPx = safePositiveOffset
            manualChunkOverride = false

            visibleInfo.forEach { info ->
                shelfEpisodes.getOrNull(info.index)?.let { ep ->
                    // LazyRow contentPadding start puts offset=0 right at horizPadPx
                    startXMap[ep.id] = horizPadPx + info.offset.toFloat()
                }
            }
            val end = minOf(overallIdx + chunkSize, seasonEpisodes.size)
            val items = seasonEpisodes.subList(overallIdx, end)
            val anchorX = startXMap[firstEp.id] ?: horizPadPx
            items.forEachIndexed { i, ep ->
                if (!startXMap.containsKey(ep.id)) {
                    startXMap[ep.id] = anchorX + i * stridePx
                }
            }
            morphEpoch += 1
            return MorphSnapshot(
                items = items,
                startXById = startXMap,
                fromVertical = false,
                style = style,
                epoch = morphEpoch,
                returnShelfIndex = firstVis.index,
                returnShelfOffsetPx = safePositiveOffset
            )
        } else {
            // Vertical -> Horizontal: collapse the exact currently shown vertical rows right back into horizontal slots!
            val items = displayedVerticalEpisodes.ifEmpty { shelfEpisodes.take(chunkSize) }
            items.forEachIndexed { i, ep ->
                startXMap[ep.id] = horizPadPx + i * stridePx
            }
            val retIdx = if (shelfEpisodes.isNotEmpty() && items.isNotEmpty()) {
                shelfEpisodes.indexOfFirst { it.id == items.first().id }.coerceAtLeast(0)
            } else pinnedReturnShelfIndex
            morphEpoch += 1
            return MorphSnapshot(
                items = items,
                startXById = startXMap,
                fromVertical = true,
                style = style,
                epoch = morphEpoch,
                returnShelfIndex = retIdx,
                returnShelfOffsetPx = 0
            )
        }
    }

    fun triggerMorph(nextVertical: Boolean, style: EpisodeMorphStyle) {
        if (seasonEpisodes.isEmpty()) return
        expandedDescEpId = null
        if (reduceMotion) {
            activeMorph = null
            return
        }
        val existing = activeMorph
        if (existing != null) {
            // Mid-flight interruption: keep the SAME live snapshot items & animatables, just flip epoch to retarget!
            morphEpoch += 1
            activeMorph = MorphSnapshot(
                items = existing.items,
                startXById = existing.startXById,
                fromVertical = !nextVertical,
                style = style,
                epoch = existing.epoch,
                returnShelfIndex = existing.returnShelfIndex,
                returnShelfOffsetPx = existing.returnShelfOffsetPx
            )
        } else {
            activeMorph = buildMorphSnapshot(fromVertical = !nextVertical, style = style)
        }
    }

    // Sync external Appearance setting changes cleanly (ignored when we already applied optimistically)
    LaunchedEffect(episodeLayoutStyle) {
        if (episodeLayoutStyle != lastSyncedLayoutProp) {
            lastSyncedLayoutProp = episodeLayoutStyle
            if (episodeLayoutStyle != localLayoutStyle) {
                val prevVert = showVertical
                localLayoutStyle = episodeLayoutStyle
                if (episodeLayoutStyle == EpisodeLayoutStyle.HORIZONTAL) {
                    isSeeAllExpanded = false
                }
                val nextVert = (episodeLayoutStyle == EpisodeLayoutStyle.VERTICAL) || isSeeAllExpanded
                if (nextVert != prevVert) {
                    triggerMorph(nextVertical = nextVert, style = EpisodeMorphStyle.RIBBON_FAN)
                }
            }
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isSeeAllExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.68f, stiffness = 250f),
        label = "seeAllChevron"
    )
    val layoutIconRotation by animateFloatAsState(
        targetValue = if (localLayoutStyle == EpisodeLayoutStyle.VERTICAL) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.72f, stiffness = 290f),
        label = "layoutToggleRotate"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        EpisodeShelfHeaderRow(
            selectedSeason = selectedSeason,
            episodeCount = seasonEpisodes.size,
            localLayoutStyle = localLayoutStyle,
            isSeeAllExpanded = isSeeAllExpanded,
            reduceMotion = reduceMotion,
            chevronRotation = chevronRotation,
            layoutIconRotation = layoutIconRotation,
            onSelectSeason = {
                try {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                } catch (_: Throwable) {}
                onSelectSeason()
            },
            onToggleLayout = {
                try {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                } catch (_: Throwable) {}
                val prevVert = showVertical
                val nextStyle = if (localLayoutStyle == EpisodeLayoutStyle.HORIZONTAL) {
                    EpisodeLayoutStyle.VERTICAL
                } else {
                    EpisodeLayoutStyle.HORIZONTAL
                }
                localLayoutStyle = nextStyle
                if (nextStyle == EpisodeLayoutStyle.HORIZONTAL) {
                    isSeeAllExpanded = false
                }
                val nextVert = (nextStyle == EpisodeLayoutStyle.VERTICAL) || isSeeAllExpanded
                if (nextVert != prevVert) {
                    triggerMorph(nextVertical = nextVert, style = EpisodeMorphStyle.RIBBON_FAN)
                }
                onToggleEpisodeLayout()
            },
            onToggleSeeAll = {
                try {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                } catch (_: Throwable) {}
                val nextExpanded = !isSeeAllExpanded
                isSeeAllExpanded = nextExpanded
                triggerMorph(nextVertical = nextExpanded, style = EpisodeMorphStyle.WATERFALL_JELLY)
            },
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (seasonEpisodes.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(HorizCardTotalHeight)
                    .padding(horizontal = Dimens.spacing16),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = stringResource(R.string.details_no_episodes_season),
                    style = AppTypography.bodySmall.copy(color = TextWhite54)
                )
            }
            return@Column
        }

        EpisodeShelfChunkPillsRow(
            visible = showVertical && chunkCount > 1,
            chunkCount = chunkCount,
            chunkSize = chunkSize,
            totalEpisodes = seasonEpisodes.size,
            safeChunk = safeChunk,
            isAmoled = isAmoled,
            reduceMotion = reduceMotion,
            onPickChunk = { idx ->
                if (isMorphing) {
                    pendingChunkIndex = idx
                } else {
                    manualChunkOverride = true
                    onSelectChunk(idx)
                }
            },
        )

        // Single unified stage: LazyRow when collapsed & idle; persistent morph/vertical stage when expanded or transitioning
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { containerWidthPx = it.width.toFloat() }
        ) {
            if (!showVertical && !isMorphing) {
                LazyRow(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = Dimens.spacing16),
                    horizontalArrangement = Arrangement.spacedBy(HorizCardGap),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(HorizCardTotalHeight)
                ) {
                    itemsIndexed(
                        items = shelfEpisodes,
                        key = { idx, ep -> "${ep.id}_shelf_$idx" }
                    ) { _, episode ->
                        val playback = episodePlaybackMap[episode.seasonNumber to episode.episodeNumber]
                        val progress = if (playback != null && playback.durationMs > 0) {
                            (playback.currentPositionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val isWatched = playback?.isCompleted == true ||
                            (playback != null && playback.durationMs > 0 && playback.currentPositionMs >= (playback.durationMs * 0.9f).toLong())
                        val isCurrent = episode.id == targetEpisodeId && !isWatched
                        val epDownload = episodeDownloadMap.first[episode.id]
                            ?: episodeDownloadMap.second[episode.seasonNumber to episode.episodeNumber]

                        EpisodeShelfCard(
                            episode = episode,
                            detail = detail,
                            seasonPosterUrl = seasonPosterUrl,
                            progress = progress,
                            timeLeftLabel = if (!isWatched && progress > 0f) formatEpisodeTimeLeft(playback) else null,
                            isWatched = isWatched,
                            isCurrent = isCurrent,
                            downloadItem = epDownload,
                            onPlay = { onPlayEpisode(episode) },
                            onDownload = { onDownloadEpisode(episode) },
                            onToggleWatched = { onToggleWatched(episode) },
                            onAddToPlaylist = { onAddToPlaylistEpisode(episode) },
                            onPlayOnTv = if (isTvConnected && onPlayOnTvEpisode != null) {
                                { onPlayOnTvEpisode(episode) }
                            } else null,
                            connectedTvName = connectedTvName,
                            onShowMessage = onShowMessage
                        )
                    }
                }
            } else {
                EpisodeShelfMorphOrVerticalStage(
                    state = state,
                    callbacks = callbacks,
                    activeMorph = activeMorph,
                    morphEpoch = morphEpoch,
                    showVertical = showVertical,
                    isMorphing = isMorphing,
                    isLowEnd = isLowEnd,
                    isAmoled = isAmoled,
                    reduceMotion = reduceMotion,
                    seasonPosterUrl = seasonPosterUrl,
                    displayedVerticalEpisodes = displayedVerticalEpisodes,
                    shelfEpisodes = shelfEpisodes,
                    listState = listState,
                    containerWidthPx = containerWidthPx,
                    horizPadPx = horizPadPx,
                    stridePx = stridePx,
                    vertRowHPx = vertRowHPx,
                    expandedDescEpId = expandedDescEpId,
                    onToggleExpandedDesc = { epId ->
                        expandedDescEpId = if (expandedDescEpId == epId) null else epId
                    },
                    onMorphFinishedCollapse = {
                        pendingChunkIndex = null
                        pendingShelfRestore = null
                        activeMorph = null
                    },
                    onMorphFinishedExpand = {
                        val queuedChunk = pendingChunkIndex
                        if (queuedChunk != null) {
                            pendingChunkIndex = null
                            manualChunkOverride = true
                            pinnedStartIndex = 0
                            expandedDescEpId = null
                            onSelectChunk(queuedChunk)
                        }
                        activeMorph = null
                    },
                    onClearActiveMorph = { activeMorph = null },
                )
            }
        }

        EpisodeShelfBatchFooterRow(
            seasonEpisodes = seasonEpisodes,
            episodeDownloadMap = episodeDownloadMap,
            onOpenBatchDownload = onOpenBatchDownload,
        )
    }
}

@Composable
private fun EpisodeShelfHeaderRow(
    selectedSeason: Int,
    episodeCount: Int,
    localLayoutStyle: EpisodeLayoutStyle,
    isSeeAllExpanded: Boolean,
    reduceMotion: Boolean,
    chevronRotation: Float,
    layoutIconRotation: Float,
    onSelectSeason: () -> Unit,
    onToggleLayout: () -> Unit,
    onToggleSeeAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing16),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .pressable(
                    scaleDown = 0.96f,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.details_season_number, selectedSeason),
                    onClick = onSelectSeason
                )
                .padding(end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = stringResource(R.string.details_season_number, selectedSeason),
                    style = AppTypography.titleMedium.copy(
                        fontSize = 22.sp,
                        lineHeight = 25.sp,
                        letterSpacing = (-0.35).sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.semantics { heading() }
                )
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextPrimary.copy(alpha = 0.64f),
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .height(1.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.36f))
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = if (episodeCount == 1) {
                    stringResource(R.string.details_episodes_one)
                } else {
                    stringResource(R.string.details_episodes_many, episodeCount)
                },
                style = AppTypography.labelSmall.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.35.sp,
                    color = TextTertiary
                ).tabularNumbers(),
                maxLines = 1,
                softWrap = false
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .pressable(
                        scaleDown = 0.92f,
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.details_episodes_layout_title),
                        onClick = onToggleLayout
                    ),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = localLayoutStyle,
                    transitionSpec = {
                        if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                        else fadeIn(tween(150)) togetherWith fadeOut(tween(100))
                    },
                    modifier = Modifier.graphicsLayer { rotationZ = layoutIconRotation },
                    label = "epLayoutToggleIcon"
                ) { style ->
                    Icon(
                        imageVector = if (style == EpisodeLayoutStyle.HORIZONTAL) {
                            Icons.Outlined.ViewStream
                        } else {
                            Icons.Outlined.ViewCarousel
                        },
                        contentDescription = stringResource(R.string.details_episodes_layout_title),
                        tint = TextPrimary.copy(alpha = 0.78f),
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            if (localLayoutStyle == EpisodeLayoutStyle.HORIZONTAL && episodeCount > 0) {
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(16.dp)
                        .background(Color.White.copy(alpha = 0.16f))
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .pressable(
                            scaleDown = 0.94f,
                            role = Role.Button,
                            onClickLabel = stringResource(
                                if (isSeeAllExpanded) R.string.details_show_less else R.string.details_see_all
                            ),
                            onClick = onToggleSeeAll
                        )
                        .padding(start = 12.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    AnimatedContent(
                        targetState = isSeeAllExpanded,
                        transitionSpec = {
                            if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                            else fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                        },
                        label = "seeAllLabel"
                    ) { expanded ->
                        Text(
                            text = stringResource(if (expanded) R.string.details_show_less else R.string.details_see_all),
                            style = AppTypography.labelLarge.copy(
                                fontSize = 13.5.sp,
                                letterSpacing = 0.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextPrimary.copy(alpha = 0.92f)
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = null,
                        tint = TextPrimary.copy(alpha = 0.80f),
                        modifier = Modifier
                            .size(17.dp)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeShelfChunkPillsRow(
    visible: Boolean,
    chunkCount: Int,
    chunkSize: Int,
    totalEpisodes: Int,
    safeChunk: Int,
    isAmoled: Boolean,
    reduceMotion: Boolean,
    onPickChunk: (Int) -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(180)) + expandVertically(spring(dampingRatio = 0.84f, stiffness = 280f)),
        exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(120)) + shrinkVertically(spring(dampingRatio = 0.90f, stiffness = 340f))
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            contentPadding = PaddingValues(horizontal = Dimens.spacing16),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(chunkCount) { idx ->
                val startEp = idx * chunkSize + 1
                val endEp = minOf((idx + 1) * chunkSize, totalEpisodes)
                val isSelected = idx == safeChunk
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .adaptiveGlassSurface(
                            shape = CircleShape,
                            cornerRadius = 18.dp,
                            hazeState = null,
                            pressProgress = if (isSelected) 0.7f else 0f,
                            appleHazeMaterial = if (isSelected) {
                                EuthopiarGlassTokens.AppleHazeMaterial.REGULAR
                            } else {
                                EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN
                            },
                            isAmoled = isAmoled
                        )
                        .pressable(scaleDown = 0.95f, role = Role.Tab) { onPickChunk(idx) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$startEp–$endEp",
                        style = AppTypography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) TextPrimary else TextWhite72
                        ).tabularNumbers(),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeShelfMorphOrVerticalStage(
    state: EpisodeShelfState,
    callbacks: EpisodeShelfCallbacks,
    activeMorph: MorphSnapshot?,
    morphEpoch: Int,
    showVertical: Boolean,
    isMorphing: Boolean,
    isLowEnd: Boolean,
    isAmoled: Boolean,
    reduceMotion: Boolean,
    seasonPosterUrl: String?,
    displayedVerticalEpisodes: List<EpisodeItem>,
    shelfEpisodes: List<EpisodeItem>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    containerWidthPx: Float,
    horizPadPx: Float,
    stridePx: Float,
    vertRowHPx: Float,
    expandedDescEpId: String?,
    onToggleExpandedDesc: (String) -> Unit,
    onMorphFinishedCollapse: () -> Unit,
    onMorphFinishedExpand: () -> Unit,
    onClearActiveMorph: () -> Unit,
) {
    val density = LocalDensity.current
    val snap = activeMorph
    val morphItems = snap?.items ?: displayedVerticalEpisodes
    val morphEpochKey = snap?.epoch ?: -1
    val liveWaveCap = if (isLowEnd) 5 else 8
    val liveCount = minOf(morphItems.size, liveWaveCap)

    val geoms = remember(state.detail.id, state.selectedSeason, morphEpochKey, vertRowHPx, horizPadPx, stridePx) {
        val startMap = snap?.startXById.orEmpty()
        List(morphItems.size) { i ->
            val ep = morphItems[i]
            MorphCardGeometry(
                startX = startMap[ep.id] ?: (horizPadPx + i * stridePx),
                endX = horizPadPx,
                startY = 0f,
                endY = i * vertRowHPx,
                isEven = (i % 2 == 0)
            )
        }
    }
    val initialP = if (snap?.fromVertical == true) 1f else if (snap != null) 0f else if (showVertical) 1f else 0f
    val morphAnims = remember(state.detail.id, state.selectedSeason, morphEpochKey, liveCount) {
        List(liveCount) { MorphCardAnimState(initialP) }
    }
    val restingHeightPx = if (showVertical) {
        morphItems.size * vertRowHPx
    } else {
        with(density) { HorizCardTotalHeight.toPx() }
    }
    val startHeightPx = if (snap?.fromVertical == true) {
        morphItems.size * vertRowHPx
    } else if (snap != null) {
        with(density) { HorizCardTotalHeight.toPx() }
    } else {
        restingHeightPx
    }
    val heightAnim = remember(state.detail.id, state.selectedSeason, morphEpochKey) {
        Animatable(startHeightPx)
    }
    val tailAlphaAnim = remember(state.detail.id, state.selectedSeason, morphEpochKey) {
        Animatable(initialP)
    }

    LaunchedEffect(snap?.epoch, morphEpoch, showVertical) {
        val currentSnap = activeMorph ?: return@LaunchedEffect
        if (reduceMotion) {
            onClearActiveMorph()
            return@LaunchedEffect
        }

        val isRibbon = currentSnap.style == EpisodeMorphStyle.RIBBON_FAN
        val pSpec = if (isRibbon) {
            spring<Float>(dampingRatio = 0.84f, stiffness = 265f)
        } else {
            spring<Float>(dampingRatio = 0.66f, stiffness = 205f)
        }
        val hSpec = if (isRibbon) {
            spring<Float>(dampingRatio = 0.84f, stiffness = 250f)
        } else {
            spring<Float>(dampingRatio = 0.80f, stiffness = 210f)
        }
        val targetP = if (showVertical) 1f else 0f
        val targetH = if (showVertical) {
            morphItems.size * vertRowHPx
        } else {
            with(density) { HorizCardTotalHeight.toPx() }
        }
        val isReversal = morphEpoch != currentSnap.epoch

        coroutineScope {
            launch { heightAnim.animateTo(targetH, hSpec) }
            if (morphItems.size > liveCount) {
                launch { tailAlphaAnim.animateTo(targetP, tween(if (showVertical) 240 else 150)) }
            }
            morphAnims.forEachIndexed { i, anim ->
                val staggerMs = if (isRibbon) {
                    i * 10L
                } else if (showVertical) {
                    i * 36L
                } else {
                    (liveCount - 1 - i).coerceAtLeast(0) * 24L
                }
                launch {
                    if (!isReversal && staggerMs > 0L) delay(staggerMs)
                    anim.progress.animateTo(targetP, pSpec)
                }
            }
        }

        if (!showVertical) {
            if (currentSnap.returnShelfIndex in shelfEpisodes.indices) {
                listState.scrollToItem(
                    currentSnap.returnShelfIndex,
                    currentSnap.returnShelfOffsetPx.coerceAtLeast(0)
                )
            }
            onMorphFinishedCollapse()
        } else {
            onMorphFinishedExpand()
        }
    }

    val contentW = with(density) { (containerWidthPx - horizPadPx * 2f).coerceAtLeast(220f).toDp() }
    val ribbonFanPx = with(density) { 32.dp.toPx() }

    if (!isMorphing && showVertical) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing16)
        ) {
            morphItems.forEachIndexed { idx, episode ->
                key(episode.id) {
                    val playback = state.episodePlaybackMap[episode.seasonNumber to episode.episodeNumber]
                    val progress = if (playback != null && playback.durationMs > 0) {
                        (playback.currentPositionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val isWatched = playback?.isCompleted == true ||
                        (playback != null && playback.durationMs > 0 && playback.currentPositionMs >= (playback.durationMs * 0.9f).toLong())
                    val isCurrent = episode.id == state.targetEpisodeId && !isWatched
                    val epDownload = state.episodeDownloadMap.first[episode.id]
                        ?: state.episodeDownloadMap.second[episode.seasonNumber to episode.episodeNumber]

                    UnifiedEpisodeMorphCard(
                        episode = episode,
                        detail = state.detail,
                        seasonPosterUrl = seasonPosterUrl,
                        progress = progress,
                        timeLeftLabel = if (!isWatched && progress > 0f) formatEpisodeTimeLeft(playback) else null,
                        isWatched = isWatched,
                        isCurrent = isCurrent,
                        downloadItem = epDownload,
                        morphProgress = 1f,
                        rowWidth = contentW,
                        isExpandedDesc = expandedDescEpId == episode.id,
                        showDivider = idx < morphItems.lastIndex,
                        interactive = true,
                        onRowClick = { onToggleExpandedDesc(episode.id) },
                        onPlay = { callbacks.onPlayEpisode(episode) },
                        onDownload = { callbacks.onDownloadEpisode(episode) },
                        onToggleWatched = { callbacks.onToggleWatched(episode) },
                        onAddToPlaylist = { callbacks.onAddToPlaylistEpisode(episode) },
                        onPlayOnTv = if (state.isTvConnected && callbacks.onPlayOnTvEpisode != null) {
                            { callbacks.onPlayOnTvEpisode.invoke(episode) }
                        } else null,
                        connectedTvName = state.connectedTvName,
                        onShowMessage = callbacks.onShowMessage,
                        isAmoled = isAmoled,
                        useColumnLayout = true
                    )
                }
            }
        }
    } else {
        val isRibbon = snap?.style == EpisodeMorphStyle.RIBBON_FAN
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val h = heightAnim.value.roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                    layout(placeable.width, h) {
                        placeable.placeRelative(0, 0)
                    }
                }
        ) {
            morphItems.forEachIndexed { idx, episode ->
                key(episode.id) {
                    val geom = geoms[idx]
                    val anim = morphAnims.getOrNull(idx)
                    val playback = state.episodePlaybackMap[episode.seasonNumber to episode.episodeNumber]
                    val watchProgress = if (playback != null && playback.durationMs > 0) {
                        (playback.currentPositionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val isWatched = playback?.isCompleted == true ||
                        (playback != null && playback.durationMs > 0 && playback.currentPositionMs >= (playback.durationMs * 0.9f).toLong())
                    val isCurrent = episode.id == state.targetEpisodeId && !isWatched
                    val epDownload = state.episodeDownloadMap.first[episode.id]
                        ?: state.episodeDownloadMap.second[episode.seasonNumber to episode.episodeNumber]

                    PrebakedGpuMorphCard(
                        episode = episode,
                        detail = state.detail,
                        seasonPosterUrl = seasonPosterUrl,
                        progress = watchProgress,
                        timeLeftLabel = if (!isWatched && watchProgress > 0f) formatEpisodeTimeLeft(playback) else null,
                        isWatched = isWatched,
                        isCurrent = isCurrent,
                        downloadItem = epDownload,
                        rowWidth = contentW,
                        showDivider = idx < morphItems.lastIndex,
                        progressProvider = if (anim != null) {
                            { anim.progress.value }
                        } else {
                            { if (showVertical) 1f else 0f }
                        },
                        velocityProvider = if (anim != null) {
                            { anim.progress.velocity }
                        } else {
                            { 0f }
                        },
                        alphaOverrideProvider = if (anim == null) {
                            { tailAlphaAnim.value }
                        } else null,
                        geom = geom,
                        isRibbon = isRibbon,
                        ribbonFanPx = ribbonFanPx
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeShelfBatchFooterRow(
    seasonEpisodes: List<EpisodeItem>,
    episodeDownloadMap: Pair<Map<String, DownloadItem>, Map<Pair<Int, Int>, DownloadItem>>,
    onOpenBatchDownload: () -> Unit,
) {
    val seasonStats = remember(seasonEpisodes, episodeDownloadMap) {
        var offline = 0
        var active = 0
        seasonEpisodes.forEach { ep ->
            val item = episodeDownloadMap.first[ep.id] ?: episodeDownloadMap.second[ep.seasonNumber to ep.episodeNumber]
            when (item?.state) {
                DownloadState.COMPLETED -> offline++
                DownloadState.DOWNLOADING, DownloadState.QUEUED, DownloadState.PAUSED -> active++
                else -> Unit
            }
        }
        offline to active
    }
    Spacer(modifier = Modifier.height(6.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing16)
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.08f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp)
                .pressable(scaleDown = 0.98f, role = Role.Button, onClick = onOpenBatchDownload)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DownloadForOffline,
                    contentDescription = null,
                    tint = TextWhite54,
                    modifier = Modifier.size(16.dp)
                )
                val offlineLabel = stringResource(R.string.details_offline_short).lowercase()
                val activeLabel = stringResource(R.string.details_active_short)
                val batchStatus = remember(seasonStats, offlineLabel, activeLabel) {
                    buildList {
                        if (seasonStats.second > 0) add("${seasonStats.second} $activeLabel")
                        if (seasonStats.first > 0) add("${seasonStats.first} $offlineLabel")
                    }.joinToString("  ")
                }
                Text(
                    text = stringResource(R.string.details_download_episodes),
                    style = AppTypography.labelMedium.copy(
                        fontSize = 12.5.sp,
                        letterSpacing = 0.25.sp,
                        color = TextWhite72
                    )
                )
                if (batchStatus.isNotEmpty()) {
                    Text(
                        text = batchStatus,
                        style = AppTypography.labelSmall.copy(
                            fontSize = 11.sp,
                            color = TextTertiary
                        ).tabularNumbers()
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.details_select),
                    style = AppTypography.labelSmall.copy(
                        fontSize = 12.sp,
                        letterSpacing = 0.3.sp,
                        color = TextWhite54
                    )
                )
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = TextWhite54,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Zero-recomposition, GPU-matrix-only morphing card used exclusively during active transitions.
 * Thumbnail stays pre-baked at 240x135dp and scales uniformly (`1.0f -> 0.4833f`) inside `graphicsLayer {}`
 * with zero per-frame measure/layout/clip-path churn — locked 60fps even on low-end devices.
 */
@Composable
private fun PrebakedGpuMorphCard(
    episode: EpisodeItem,
    detail: MediaDetail,
    seasonPosterUrl: String?,
    progress: Float,
    timeLeftLabel: String? = null,
    isWatched: Boolean,
    isCurrent: Boolean,
    downloadItem: DownloadItem?,
    rowWidth: androidx.compose.ui.unit.Dp,
    showDivider: Boolean,
    progressProvider: () -> Float,
    velocityProvider: () -> Float,
    alphaOverrideProvider: (() -> Float)?,
    geom: MorphCardGeometry,
    isRibbon: Boolean,
    ribbonFanPx: Float
) {
    val density = LocalDensity.current
    val vertPadPx = with(density) { VertRowVerticalPad.toPx() }
    val horizCardWPx = with(density) { HorizCardWidth.toPx() }
    val horizThumbHPx = with(density) { HorizThumbHeight.toPx() }
    val vertThumbWPx = with(density) { VertThumbWidth.toPx() }
    val horizFooterTopPx = with(density) { (HorizThumbHeight + HorizFooterGap).toPx() }
    val vertMetaLeftPx = with(density) { (VertThumbWidth + 12.dp).toPx() }
    val dividerY = with(density) { (VertRowHeight - 0.5.dp).toPx() }
    val pad8Px = with(density) { 8.dp.toPx() }
    val pad6Px = with(density) { 6.dp.toPx() }
    val pad5Px = with(density) { 5.dp.toPx() }
    val gap3Px = with(density) { 3.dp.toPx() }
    val gap2Px = with(density) { 2.dp.toPx() }
    val horizStartPadPx = with(density) { (if (!seasonPosterUrl.isNullOrBlank()) 44.dp else 8.dp).toPx() }
    val check18Px = with(density) { 18.dp.toPx() }
    val poster42Px = with(density) { 42.dp.toPx() }
    val bar2Px = with(density) { 2.dp.toPx() }
    val baseTrackWPx = with(density) { (VertThumbWidth - 12.dp).toPx() }
    val timeLabelBoxHPx = with(density) { 14.dp.toPx() }

    val fallbackTitle = stringResource(R.string.details_episode_number, episode.episodeNumber)
    val displayTitle = remember(episode.episodeNumber, episode.title, fallbackTitle) {
        cleanEpisodeTitle(episode, fallbackTitle)
    }
    val cleanSummary = remember(episode.description) {
        episode.description?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotBlank() }
    }
    val imdbScore = remember(episode.rating) { formatImdbScoreValue(episode.rating) }
    val dlState = downloadItem?.state
    val isDownloading = dlState == DownloadState.DOWNLOADING || dlState == DownloadState.QUEUED
    val isDownloaded = dlState == DownloadState.COMPLETED
    val offlineLabel = stringResource(R.string.details_offline_short)
    val metaSuffix = remember(episode.duration, dlState, downloadItem?.progressPercentage, offlineLabel) {
        buildMetaSuffix(episode.duration, downloadItem, offlineLabel)
    }
    val dlIcon = resolveDownloadIcon(dlState)

    Box(
        modifier = Modifier
            .graphicsLayer {
                val t = progressProvider()
                val tc = t.coerceIn(0f, 1f)
                val easedX = if (isRibbon) tc else (1f - (1f - tc) * (1f - tc) * (1f - tc))
                val fanArc = if (isRibbon) sin(tc * PI).toFloat() else 0f
                val extraFanX = if (isRibbon) (if (geom.isEven) 1f else -1f) * ribbonFanPx * fanArc else 0f
                translationX = geom.startX + (geom.endX - geom.startX) * easedX + extraFanX
                translationY = geom.startY + (geom.endY - geom.startY) * t
                transformOrigin = TransformOrigin(0.24f, 0.34f)
                if (isRibbon) {
                    rotationZ = (if (geom.isEven) 2.8f else -2.8f) * fanArc
                    scaleX = 1f
                    scaleY = 1f
                } else {
                    val jelly = (tanh(velocityProvider() / 5.5) * 0.042).toFloat()
                    rotationZ = 0f
                    scaleX = 1f + jelly
                    scaleY = 1f - jelly
                }
                if (alphaOverrideProvider != null) {
                    alpha = alphaOverrideProvider().coerceIn(0f, 1f)
                }
            }
            .width(rowWidth)
            .height(HorizCardTotalHeight)
    ) {
        // Pre-baked 240x135dp artwork scaled uniformly via GPU matrix ONLY (exact 16:9 -> 128x72dp).
        // Compensate unscaled corner radius inside graphicsLayer so rendered corners interpolate 12dp -> 10dp with zero settle snap.
        val morphCornerRadiusDpProvider = remember(progressProvider) {
            {
                val tc = progressProvider().coerceIn(0f, 1f)
                val s = 1f + (ThumbMorphScale - 1f) * tc
                val screenRadiusDp = HorizThumbCornerDp + (VertThumbCornerDp - HorizThumbCornerDp) * tc
                screenRadiusDp / s
            }
        }
        EpisodeThumbnailFrame(
            episode = episode,
            detail = detail,
            seasonPosterUrl = seasonPosterUrl,
            displayTitle = displayTitle,
            progress = progress,
            timeLeftLabel = timeLeftLabel,
            isWatched = isWatched,
            isCurrent = isCurrent,
            cornerRadius = HorizThumbCornerDp.dp,
            cornerRadiusDpProvider = morphCornerRadiusDpProvider,
            seasonPosterAlphaProvider = { 0f },
            compactRatingChip = false,
            showOverlays = false,
            modifier = Modifier
                .size(width = HorizCardWidth, height = HorizThumbHeight)
                .graphicsLayer {
                    val tc = progressProvider().coerceIn(0f, 1f)
                    val s = 1f + (ThumbMorphScale - 1f) * tc
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = s
                    scaleY = s
                    translationY = vertPadPx * tc
                }
        )

        // Unscaled IMDb badge riding top-left at crisp native size (1.15x -> 1.0x)
        if (imdbScore != null) {
            EpisodeImdbBadge(
                score = imdbScore,
                compact = true,
                modifier = Modifier.graphicsLayer {
                    val tc = progressProvider().coerceIn(0f, 1f)
                    val pad = pad8Px + (pad5Px - pad8Px) * tc
                    val badgeScale = 1.15f + (1f - 1.15f) * tc
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = pad
                    translationY = vertPadPx * tc + pad
                    scaleX = badgeScale
                    scaleY = badgeScale
                }
            )
        }

        // Unscaled watched check tracking the live top-right thumbnail corner (1.11x -> 1.0x)
        if (isWatched) {
            EpisodeWatchedChip(
                compact = true,
                modifier = Modifier.graphicsLayer {
                    val tc = progressProvider().coerceIn(0f, 1f)
                    val s = 1f + (ThumbMorphScale - 1f) * tc
                    val pad = pad8Px + (pad5Px - pad8Px) * tc
                    val chipScale = 1.11f + (1f - 1.11f) * tc
                    transformOrigin = TransformOrigin(1f, 0f)
                    translationX = horizCardWPx * s - pad - check18Px
                    translationY = vertPadPx * tc + pad
                    scaleX = chipScale
                    scaleY = chipScale
                }
            )
        }

        // Unscaled season poster fading cleanly out inside bottom-left during horizontal -> vertical
        if (!seasonPosterUrl.isNullOrBlank()) {
            EpisodeSeasonPosterOverlay(
                seasonPosterUrl = seasonPosterUrl,
                displayTitle = displayTitle,
                modifier = Modifier.graphicsLayer {
                    val tc = progressProvider().coerceIn(0f, 1f)
                    val s = 1f + (ThumbMorphScale - 1f) * tc
                    val a = (1f - (tc / 0.42f)).coerceIn(0f, 1f)
                    val pScale = 0.88f + 0.12f * a
                    transformOrigin = TransformOrigin(0f, 1f)
                    translationX = pad8Px
                    translationY = vertPadPx * tc + horizThumbHPx * s - pad8Px - poster42Px
                    alpha = a
                    scaleX = pScale
                    scaleY = pScale
                }
            )
        }

        // Unscaled single progress bar + time-left tracking the live bottom thumbnail edge
        if (!isWatched && progress > 0f) {
            val clampedProgress = progress.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .width(VertThumbWidth - 12.dp)
                    .height(2.dp)
                    .graphicsLayer {
                        val tc = progressProvider().coerceIn(0f, 1f)
                        val s = 1f + (ThumbMorphScale - 1f) * tc
                        val xStart = horizStartPadPx + (pad6Px - horizStartPadPx) * tc
                        val endPad = pad8Px + (pad6Px - pad8Px) * tc
                        val xEnd = horizCardWPx * s - endPad
                        val bottomPad = pad8Px + (pad5Px - pad8Px) * tc
                        transformOrigin = TransformOrigin(0f, 1f)
                        translationX = xStart
                        translationY = vertPadPx * tc + horizThumbHPx * s - bottomPad - bar2Px
                        scaleX = ((xEnd - xStart) / baseTrackWPx).coerceAtLeast(0.01f)
                        scaleY = 1.25f + (1f - 1.25f) * tc
                    }
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.24f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(clampedProgress)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.94f))
                )
            }
            if (timeLeftLabel != null) {
                Box(
                    modifier = Modifier
                        .width(VertThumbWidth)
                        .height(14.dp)
                        .graphicsLayer {
                            val tc = progressProvider().coerceIn(0f, 1f)
                            val s = 1f + (ThumbMorphScale - 1f) * tc
                            val endPad = pad8Px + (pad6Px - pad8Px) * tc
                            val xEnd = horizCardWPx * s - endPad
                            val bottomPad = pad8Px + (pad5Px - pad8Px) * tc
                            val trackScaleY = 1.25f + (1f - 1.25f) * tc
                            val gap = gap3Px + (gap2Px - gap3Px) * tc
                            val labelScale = 1.16f + (1f - 1.16f) * tc
                            transformOrigin = TransformOrigin(1f, 1f)
                            translationX = xEnd - vertThumbWPx
                            translationY = vertPadPx * tc + horizThumbHPx * s - bottomPad - bar2Px - bar2Px * (trackScaleY - 1f) - gap - timeLabelBoxHPx
                            scaleX = labelScale
                            scaleY = labelScale
                        },
                    contentAlignment = Alignment.BottomEnd
                ) {
                    Text(
                        text = timeLeftLabel,
                        style = AppTypography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.90f),
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.80f),
                                offset = Offset(0f, 1f),
                                blurRadius = 4f
                            )
                        ).tabularNumbers(),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Pre-composed horizontal footer slides & fades strictly in GPU layer
        Box(
            modifier = Modifier
                .width(HorizCardWidth)
                .height(HorizFooterHeight)
                .graphicsLayer {
                    val tc = progressProvider().coerceIn(0f, 1f)
                    translationY = horizFooterTopPx + tc * 10f
                    alpha = (1f - (tc / 0.36f)).coerceIn(0f, 1f)
                }
        ) {
            EpisodeFooterRow(
                displayTitle = displayTitle,
                metaSuffix = metaSuffix,
                isWatched = isWatched,
                isDownloading = isDownloading,
                dlIcon = dlIcon,
                isDownloaded = isDownloaded,
                onDownload = {},
                overflowContent = {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = null,
                        tint = TextWhite72,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
        }

        // Pre-composed vertical metadata row (title + summary + meta + Download & 3-dot!) slides & fades strictly in GPU layer
        Row(
            modifier = Modifier
                .width((rowWidth - VertThumbWidth - 12.dp).coerceAtLeast(100.dp))
                .height(VertThumbHeight)
                .graphicsLayer {
                    val tc = progressProvider().coerceIn(0f, 1f)
                    val a = ((tc - 0.16f) / 0.52f).coerceIn(0f, 1f)
                    translationX = vertMetaLeftPx + 12f * (1f - a)
                    translationY = vertPadPx
                    alpha = a
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            EpisodeVerticalMetaColumn(
                displayTitle = displayTitle,
                summary = cleanSummary,
                showSummary = true,
                metaSuffix = metaSuffix,
                isWatched = isWatched,
                isDownloading = isDownloading,
                modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = dlIcon,
                    contentDescription = null,
                    tint = if (isDownloaded || isDownloading) Color.White else TextWhite72,
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = null,
                    tint = TextWhite72,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier
                    .width(rowWidth)
                    .graphicsLayer {
                        val tc = progressProvider().coerceIn(0f, 1f)
                        translationY = dividerY
                        alpha = ((tc - 0.30f) / 0.55f).coerceIn(0f, 1f)
                    }
            )
        }
    }
}

/**
 * Shared live card used across both live morphing (`morphProgress ∈ [0, 1]`) and settled vertical rest (`morphProgress == 1f`).
 * Renders Download + 3-dot buttons, season poster overlay, IMDb badge overlay, and single progress line identically
 * across every frame — eliminating the button pop-in/refresh glitch when morph animations complete.
 */
@Composable
private fun UnifiedEpisodeMorphCard(
    episode: EpisodeItem,
    detail: MediaDetail,
    seasonPosterUrl: String?,
    progress: Float,
    timeLeftLabel: String? = null,
    isWatched: Boolean,
    isCurrent: Boolean,
    downloadItem: DownloadItem?,
    morphProgress: Float,
    rowWidth: androidx.compose.ui.unit.Dp,
    isExpandedDesc: Boolean,
    showDivider: Boolean,
    interactive: Boolean,
    onRowClick: () -> Unit,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onToggleWatched: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onPlayOnTv: (() -> Unit)?,
    connectedTvName: String?,
    onShowMessage: (String) -> Unit,
    isAmoled: Boolean,
    useColumnLayout: Boolean
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    var showOptions by remember { mutableStateOf(false) }
    var overflowBounds by remember { mutableStateOf<Rect?>(null) }

    val fallbackTitle = stringResource(R.string.details_episode_number, episode.episodeNumber)
    val displayTitle = remember(episode.episodeNumber, episode.title, fallbackTitle) {
        cleanEpisodeTitle(episode, fallbackTitle)
    }
    val cleanSummary = remember(episode.description) {
        episode.description?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotBlank() }
    }
    val dlState = downloadItem?.state
    val isDownloading = dlState == DownloadState.DOWNLOADING || dlState == DownloadState.QUEUED
    val isPaused = dlState == DownloadState.PAUSED
    val isDownloaded = dlState == DownloadState.COMPLETED
    val isFailed = dlState == DownloadState.FAILED
    val offlineLabel = stringResource(R.string.details_offline_short)
    val metaSuffix = remember(episode.duration, dlState, downloadItem?.progressPercentage, offlineLabel) {
        buildMetaSuffix(episode.duration, downloadItem, offlineLabel)
    }
    val handleDlClick: () -> Unit = {
        val repo = DownloadRepository.getInstance(context)
        when {
            isDownloading && downloadItem != null -> repo.pauseDownload(downloadItem.id)
            isPaused && downloadItem != null -> repo.resumeDownload(downloadItem.id)
            isFailed && downloadItem != null -> repo.resumeDownload(downloadItem.id)
            isDownloaded -> onShowMessage(context.getString(R.string.details_episode_downloaded_msg))
            else -> onDownload()
        }
    }

    val p = morphProgress.coerceIn(0f, 1f)
    val thumbW = HorizCardWidth + (VertThumbWidth - HorizCardWidth) * p
    val thumbH = HorizThumbHeight + (VertThumbHeight - HorizThumbHeight) * p
    val thumbRadius = 12.dp + (10.dp - 12.dp) * p
    val topOffset = VertRowVerticalPad * p
    val posterAlpha = (1f - (p / 0.55f)).coerceIn(0f, 1f)
    val horizFooterAlpha = (1f - (p / 0.36f)).coerceIn(0f, 1f)
    val vertMetaAlpha = ((p - 0.16f) / 0.52f).coerceIn(0f, 1f)
    val dlIcon = resolveDownloadIcon(dlState)

    val cardContent: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .width(if (useColumnLayout) rowWidth else if (p < 0.01f) HorizCardWidth else rowWidth)
                .then(
                    if (useColumnLayout) {
                        Modifier.height(VertRowHeight)
                    } else {
                        Modifier
                    }
                )
        ) {
            // Solid 16:9 Episode Thumbnail with IN-THUMBNAIL Season Poster & IMDb Rating overlays
            EpisodeThumbnailFrame(
                episode = episode,
                detail = detail,
                seasonPosterUrl = seasonPosterUrl,
                displayTitle = displayTitle,
                progress = progress,
                timeLeftLabel = timeLeftLabel,
                isWatched = isWatched,
                isCurrent = isCurrent,
                cornerRadius = 10.dp,
                seasonPosterAlphaProvider = { 0f },
                compactRatingChip = true,
                modifier = Modifier
                    .offset(y = VertRowVerticalPad)
                    .size(width = VertThumbWidth, height = VertThumbHeight)
                    .clickable(role = Role.Button, onClick = onPlay)
            )

            // Horizontal footer (with Download & 3-dot!) smoothly yields to vertical row metadata (with Download & 3-dot!)
            if (horizFooterAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .offset(y = HorizThumbHeight + HorizFooterGap)
                        .width(HorizCardWidth)
                        .height(HorizFooterHeight)
                        .graphicsLayer {
                            alpha = horizFooterAlpha
                            translationY = p * 10f
                        }
                ) {
                    EpisodeFooterRow(
                        displayTitle = displayTitle,
                        metaSuffix = metaSuffix,
                        isWatched = isWatched,
                        isDownloading = isDownloading,
                        dlIcon = dlIcon,
                        isDownloaded = isDownloaded,
                        onDownload = {},
                        overflowContent = {
                            Icon(
                                imageVector = Icons.Outlined.MoreVert,
                                contentDescription = null,
                                tint = TextWhite72,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            if (vertMetaAlpha > 0.01f) {
                Row(
                    modifier = Modifier
                        .offset(x = VertThumbWidth + 12.dp, y = VertRowVerticalPad)
                        .width((rowWidth - VertThumbWidth - 12.dp).coerceAtLeast(100.dp))
                        .height(VertThumbHeight)
                        .graphicsLayer {
                            alpha = vertMetaAlpha
                            translationX = 12f * (1f - vertMetaAlpha)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EpisodeVerticalMetaColumn(
                        displayTitle = displayTitle,
                        summary = cleanSummary,
                        showSummary = !isExpandedDesc,
                        metaSuffix = metaSuffix,
                        isWatched = isWatched,
                        isDownloading = isDownloading,
                        modifier = Modifier.weight(1f)
                    )

                    // Download & 3-dot buttons stay ALWAYS present during the morph (ZERO pop-in on settle!)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (interactive) {
                                    Modifier.clickable(role = Role.Button, onClick = handleDlClick)
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = dlIcon,
                            contentDescription = stringResource(R.string.details_episode_download_desc),
                            tint = if (isDownloaded || isDownloading) Color.White else TextWhite72,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .onGloballyPositioned { overflowBounds = it.boundsInRoot() }
                            .clip(RoundedCornerShape(8.dp))
                            .then(
                                if (interactive) {
                                    Modifier.pressable(scaleDown = 0.94f, role = Role.Button) { showOptions = true }
                                } else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.details_episode_options_desc),
                            tint = TextWhite72,
                            modifier = Modifier.size(16.dp)
                        )
                        if (interactive) {
                            AnchoredInWindowGlassPopup(
                                overlayKey = "inline_ep_options_${episode.id}",
                                visible = showOptions,
                                triggerBoundsInRoot = overflowBounds,
                                alignment = Alignment.TopEnd,
                                verticalOffsetPx = with(density) { 32.dp.roundToPx() },
                                onDismissRequest = { showOptions = false }
                            ) { inWindowHaze ->
                                EpisodeOptionsMenu(
                                    isWatched = isWatched,
                                    onPlayOnTv = onPlayOnTv?.let { handler -> { showOptions = false; handler() } },
                                    connectedTvName = connectedTvName,
                                    onToggleWatched = { showOptions = false; onToggleWatched() },
                                    onAddToPlaylist = { showOptions = false; onAddToPlaylist() },
                                    hazeState = inWindowHaze,
                                    isAmoled = isAmoled
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (useColumnLayout) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onRowClick)
                .animateContentSize(animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.86f, stiffness = 400f))
        ) {
            cardContent()
            if (isExpandedDesc && !episode.description.isNullOrBlank()) {
                Text(
                    text = episode.description!!,
                    style = AppTypography.bodyMedium.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = TextWhite72
                    ),
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }
            if (showDivider) {
                HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.08f))
            }
        }
    } else {
        Box {
            cardContent()
            if (showDivider && vertMetaAlpha > 0.25f) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = Color.White.copy(alpha = 0.08f * vertMetaAlpha),
                    modifier = Modifier
                        .offset(y = VertRowHeight - 0.5.dp)
                        .width(rowWidth)
                )
            }
        }
    }
}

@Composable
private fun EpisodeShelfCard(
    episode: EpisodeItem,
    detail: MediaDetail,
    seasonPosterUrl: String?,
    progress: Float,
    timeLeftLabel: String? = null,
    isWatched: Boolean,
    isCurrent: Boolean,
    downloadItem: DownloadItem?,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onToggleWatched: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onPlayOnTv: (() -> Unit)?,
    connectedTvName: String?,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val density = LocalDensity.current
    var showOptions by remember { mutableStateOf(false) }
    var overflowBounds by remember { mutableStateOf<Rect?>(null) }

    val fallbackTitle = stringResource(R.string.details_episode_number, episode.episodeNumber)
    val displayTitle = remember(episode.episodeNumber, episode.title, fallbackTitle) {
        cleanEpisodeTitle(episode, fallbackTitle)
    }

    val dlState = downloadItem?.state
    val isDownloading = dlState == DownloadState.DOWNLOADING || dlState == DownloadState.QUEUED
    val isPaused = dlState == DownloadState.PAUSED
    val isDownloaded = dlState == DownloadState.COMPLETED
    val isFailed = dlState == DownloadState.FAILED
    val offlineLabel = stringResource(R.string.details_offline_short)
    val metaSuffix = remember(episode.duration, dlState, downloadItem?.progressPercentage, offlineLabel) {
        buildMetaSuffix(episode.duration, downloadItem, offlineLabel)
    }

    val handleDlClick: () -> Unit = {
        val repo = DownloadRepository.getInstance(context)
        when {
            isDownloading && downloadItem != null -> repo.pauseDownload(downloadItem.id)
            isPaused && downloadItem != null -> repo.resumeDownload(downloadItem.id)
            isFailed && downloadItem != null -> repo.resumeDownload(downloadItem.id)
            isDownloaded -> onShowMessage(context.getString(R.string.details_episode_downloaded_msg))
            else -> onDownload()
        }
    }

    Column(
        modifier = Modifier
            .width(HorizCardWidth)
            .height(HorizCardTotalHeight)
            .clip(RoundedCornerShape(12.dp))
            .pressable(scaleDown = 0.97f, role = Role.Button, onClick = onPlay)
    ) {
        EpisodeThumbnailFrame(
            episode = episode,
            detail = detail,
            seasonPosterUrl = seasonPosterUrl,
            displayTitle = displayTitle,
            progress = progress,
            timeLeftLabel = timeLeftLabel,
            isWatched = isWatched,
            isCurrent = isCurrent,
            cornerRadius = HorizThumbCornerDp.dp,
            seasonPosterAlphaProvider = { 1f },
            compactRatingChip = false,
            modifier = Modifier
                .width(HorizCardWidth)
                .height(HorizThumbHeight)
        )

        Spacer(modifier = Modifier.height(HorizFooterGap))

        EpisodeFooterRow(
            displayTitle = displayTitle,
            metaSuffix = metaSuffix,
            isWatched = isWatched,
            isDownloading = isDownloading,
            dlIcon = resolveDownloadIcon(dlState),
            isDownloaded = isDownloaded,
            onDownload = handleDlClick,
            overflowContent = {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .onGloballyPositioned { overflowBounds = it.boundsInRoot() }
                        .clip(RoundedCornerShape(7.dp))
                        .pressable(scaleDown = 0.94f, role = Role.Button) { showOptions = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.details_episode_options_desc),
                        tint = TextWhite72,
                        modifier = Modifier.size(16.dp)
                    )
                    AnchoredInWindowGlassPopup(
                        overlayKey = "shelf_ep_options_${episode.id}",
                        visible = showOptions,
                        triggerBoundsInRoot = overflowBounds,
                        alignment = Alignment.TopEnd,
                        verticalOffsetPx = with(density) { 28.dp.roundToPx() },
                        onDismissRequest = { showOptions = false }
                    ) { inWindowHaze ->
                        EpisodeOptionsMenu(
                            isWatched = isWatched,
                            onPlayOnTv = onPlayOnTv?.let { handler -> { showOptions = false; handler() } },
                            connectedTvName = connectedTvName,
                            onToggleWatched = { showOptions = false; onToggleWatched() },
                            onAddToPlaylist = { showOptions = false; onAddToPlaylist() },
                            hazeState = inWindowHaze,
                            isAmoled = isAmoled
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun EpisodeVerticalMetaColumn(
    displayTitle: String,
    summary: String?,
    showSummary: Boolean,
    metaSuffix: String,
    isWatched: Boolean,
    isDownloading: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.Center) {
        Text(
            text = displayTitle,
            style = AppTypography.bodyMedium.copy(
                fontSize = 13.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                color = if (isWatched) TextWhite72 else TextPrimary
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (showSummary && !summary.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = summary,
                style = AppTypography.bodyMedium.copy(
                    fontSize = 11.sp,
                    lineHeight = 13.5.sp,
                    color = TextWhite54
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (metaSuffix.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = metaSuffix,
                style = AppTypography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    color = if (isDownloading) Color.White.copy(alpha = 0.86f) else TextTertiary
                ).tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EpisodeImdbBadge(
    score: String,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val badgeShape = RoundedCornerShape(if (compact) 5.dp else 6.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp),
        modifier = modifier
            .clip(badgeShape)
            .background(Color(0xC20E1017))
            .border(0.5.dp, Color.White.copy(alpha = 0.22f), badgeShape)
            .padding(
                horizontal = if (compact) 5.dp else 6.dp,
                vertical = if (compact) 2.dp else 3.dp
            )
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_imdb_logo_badge),
            contentDescription = "IMDb",
            modifier = Modifier.height(if (compact) 8.dp else 9.5.dp),
            contentScale = ContentScale.Fit
        )
        Text(
            text = score,
            style = AppTypography.labelSmall.copy(
                fontSize = if (compact) 9.5.sp else 11.sp,
                lineHeight = if (compact) 11.sp else 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            ).tabularNumbers(),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun EpisodeWatchedChip(
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(if (compact) 18.dp else 20.dp)
            .clip(CircleShape)
            .background(Color(0xC20E1017))
            .border(0.5.dp, Color.White.copy(alpha = 0.24f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Check,
            contentDescription = stringResource(R.string.details_watched_desc),
            tint = Color.White,
            modifier = Modifier.size(if (compact) 11.dp else 12.dp)
        )
    }
}

@Composable
private fun EpisodeSeasonPosterOverlay(
    seasonPosterUrl: String,
    displayTitle: String,
    modifier: Modifier = Modifier
) {
    val posterShape = RoundedCornerShape(5.dp)
    Box(
        modifier = modifier
            .size(width = 28.dp, height = 42.dp)
            .clip(posterShape)
            .background(Color(0xFF0E1017))
            .border(0.6.dp, Color.White.copy(alpha = 0.30f), posterShape)
    ) {
        AppAsyncImage(
            model = seasonPosterUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            titleForFallback = displayTitle,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * 16:9 Episode thumbnail carrying the Season Poster (bottom-left, above the single 2dp progress bar)
 * and the yellow IMDb score badge (top-left) cleanly ON the thumbnail artwork.
 */
@Composable
private fun EpisodeThumbnailFrame(
    episode: EpisodeItem,
    detail: MediaDetail,
    seasonPosterUrl: String?,
    displayTitle: String,
    progress: Float,
    timeLeftLabel: String? = null,
    isWatched: Boolean,
    isCurrent: Boolean,
    cornerRadius: androidx.compose.ui.unit.Dp,
    seasonPosterAlphaProvider: () -> Float,
    compactRatingChip: Boolean,
    showOverlays: Boolean = true,
    cornerRadiusDpProvider: (() -> Float)? = null,
    modifier: Modifier = Modifier
) {
    val thumbShape = if (cornerRadiusDpProvider == null) RoundedCornerShape(cornerRadius) else null
    val score = remember(episode.rating) { formatImdbScoreValue(episode.rating) }

    Box(
        modifier = modifier
            .then(
                if (cornerRadiusDpProvider != null) {
                    Modifier.graphicsLayer {
                        shape = RoundedCornerShape(cornerRadiusDpProvider().dp)
                        clip = true
                    }
                } else {
                    Modifier.clip(thumbShape!!)
                }
            )
            .background(Color(0xFF14141A))
            .then(
                if (isCurrent) {
                    if (cornerRadiusDpProvider != null) {
                        Modifier.drawWithContent {
                            drawContent()
                            val strokePx = 1.dp.toPx()
                            val halfStroke = strokePx * 0.5f
                            val rPx = (cornerRadiusDpProvider().dp.toPx() - halfStroke).coerceAtLeast(0f)
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.72f),
                                topLeft = Offset(halfStroke, halfStroke),
                                size = Size(size.width - strokePx, size.height - strokePx),
                                cornerRadius = CornerRadius(rPx, rPx),
                                style = Stroke(width = strokePx)
                            )
                        }
                    } else {
                        Modifier.border(1.dp, Color.White.copy(alpha = 0.72f), thumbShape!!)
                    }
                } else {
                    Modifier
                }
            )
    ) {
        AppAsyncImage(
            model = episode.thumbnail ?: seasonPosterUrl ?: detail.backdropUrl ?: detail.posterUrl,
            contentDescription = displayTitle,
            contentScale = ContentScale.Crop,
            titleForFallback = stringResource(R.string.details_episode_fallback_short, episode.episodeNumber),
            modifier = Modifier.fillMaxSize()
        )

        // Subtle dark edge scrim so overlaid badges, season poster, and 2dp progress line stay crisp on bright frames
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(if (compactRatingChip) 26.dp else 54.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))
                    )
                )
        )

        if (showOverlays) {
            // Top-left: Yellow IMDb badge + tabular Oswald score ON thumbnail when available
            if (score != null) {
                EpisodeImdbBadge(
                    score = score,
                    compact = compactRatingChip,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(if (compactRatingChip) 5.dp else 8.dp)
                )
            }

            // Bottom-left: Miniature 2:3 Season Poster overlaid ON the thumbnail (aligned flush beside progress bar)
            if (!compactRatingChip && !seasonPosterUrl.isNullOrBlank()) {
                EpisodeSeasonPosterOverlay(
                    seasonPosterUrl = seasonPosterUrl,
                    displayTitle = displayTitle,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 8.dp, bottom = 8.dp)
                        .graphicsLayer {
                            val a = seasonPosterAlphaProvider().coerceIn(0f, 1f)
                            alpha = a
                            scaleX = 0.85f + 0.15f * a
                            scaleY = 0.85f + 0.15f * a
                        }
                )
            }

            // Top-right: Watched check chip
            if (isWatched) {
                EpisodeWatchedChip(
                    compact = compactRatingChip,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(if (compactRatingChip) 5.dp else 8.dp)
                )
            }

            // Strictly ONE progress timeline — Home Continue Watching style: detached white line + time left
            if (!isWatched && progress > 0f) {
                val startPad = if (!compactRatingChip && !seasonPosterUrl.isNullOrBlank()) 44.dp else if (compactRatingChip) 6.dp else 8.dp
                val endPad = if (compactRatingChip) 6.dp else 8.dp
                val bottomPad = if (compactRatingChip) 5.dp else 8.dp
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(start = startPad, end = endPad, bottom = bottomPad),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(if (compactRatingChip) 2.dp else 3.dp)
                ) {
                    if (timeLeftLabel != null) {
                        Text(
                            text = timeLeftLabel,
                            style = AppTypography.labelSmall.copy(
                                fontSize = if (compactRatingChip) 9.sp else 10.5.sp,
                                lineHeight = if (compactRatingChip) 10.sp else 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White.copy(alpha = 0.90f),
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.80f),
                                    offset = Offset(0f, 1f),
                                    blurRadius = 4f
                                )
                            ).tabularNumbers(),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (compactRatingChip) 2.dp else 2.5.dp)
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
}

@Composable
private fun EpisodeFooterRow(
    displayTitle: String,
    metaSuffix: String,
    isWatched: Boolean,
    isDownloading: Boolean,
    dlIcon: androidx.compose.ui.graphics.vector.ImageVector,
    isDownloaded: Boolean,
    onDownload: () -> Unit,
    overflowContent: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(HorizFooterHeight),
        verticalArrangement = Arrangement.Top
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = displayTitle,
                style = AppTypography.bodyMedium.copy(
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isWatched) TextWhite72 else TextPrimary
                ).tabularNumbers(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(role = Role.Button, onClick = onDownload),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = dlIcon,
                    contentDescription = stringResource(R.string.details_episode_download_desc),
                    tint = if (isDownloaded || isDownloading) Color.White else TextWhite72,
                    modifier = Modifier.size(15.dp)
                )
            }
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                overflowContent()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (metaSuffix.isNotBlank()) {
                Text(
                    text = metaSuffix,
                    style = AppTypography.labelSmall.copy(
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = if (isDownloading) Color.White.copy(alpha = 0.86f) else TextTertiary
                    ).tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun resolveDownloadIcon(dlState: DownloadState?): androidx.compose.ui.graphics.vector.ImageVector = when (dlState) {
    DownloadState.COMPLETED -> Icons.Outlined.Check
    DownloadState.DOWNLOADING, DownloadState.QUEUED -> LucideIcons.Pause
    DownloadState.PAUSED -> LucideIcons.Play
    DownloadState.FAILED -> Icons.Outlined.Refresh
    else -> Icons.Outlined.Download
}

private fun buildMetaSuffix(
    duration: String?,
    downloadItem: DownloadItem?,
    offlineLabel: String
): String {
    val dlState = downloadItem?.state
    val isDownloading = dlState == DownloadState.DOWNLOADING || dlState == DownloadState.QUEUED
    val isPaused = dlState == DownloadState.PAUSED
    val isDownloaded = dlState == DownloadState.COMPLETED
    val dlPct = downloadItem?.progressPercentage?.toInt()?.coerceIn(0, 100) ?: 0
    return buildList {
        duration?.takeIf { it.isNotBlank() }?.let { add(it) }
        when {
            isDownloaded -> add(offlineLabel)
            isDownloading || isPaused -> add("$dlPct%")
        }
    }.joinToString("  ")
}

@Composable
private fun EpisodeOptionsMenu(
    isWatched: Boolean,
    onPlayOnTv: (() -> Unit)?,
    connectedTvName: String?,
    onToggleWatched: () -> Unit,
    onAddToPlaylist: () -> Unit,
    hazeState: HazeState?,
    isAmoled: Boolean
) {
    Column(
        modifier = Modifier
            .width(IntrinsicSize.Max)
            .widthIn(min = 204.dp, max = 264.dp)
            .euthopiarGlassCard(
                shape = RoundedCornerShape(16.dp),
                hazeState = hazeState,
                isAmoled = isAmoled,
                useSpecularBrush = true
            )
            .padding(vertical = 6.dp)
    ) {
        if (onPlayOnTv != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                    .pressable(scaleDown = 0.98f, role = Role.Button, onClick = onPlayOnTv)
                    .padding(horizontal = Dimens.spacing16),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
            ) {
                Icon(Icons.Outlined.CastConnected, null, tint = Color.White, modifier = Modifier.size(Dimens.iconM))
                Text(
                    text = "Play on ${connectedTvName ?: "TV"}",
                    style = AppTypography.bodyMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.08f))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                .pressable(scaleDown = 0.98f, role = Role.Button, onClick = onToggleWatched)
                .padding(horizontal = Dimens.spacing16),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            Icon(
                imageVector = if (isWatched) Icons.Filled.CheckCircleOutline else Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = if (isWatched) TextWhite72 else Color.White,
                modifier = Modifier.size(Dimens.iconM)
            )
            Text(
                text = stringResource(if (isWatched) R.string.details_mark_unwatched else R.string.details_mark_watched),
                style = AppTypography.bodyMedium,
                color = Color.White
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.08f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                .pressable(scaleDown = 0.98f, role = Role.Button, onClick = onAddToPlaylist)
                .padding(horizontal = Dimens.spacing16),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            Icon(Icons.Outlined.PlaylistAdd, null, tint = Color.White, modifier = Modifier.size(Dimens.iconM))
            Text(
                text = stringResource(R.string.details_add_to_playlist_ellipsis),
                style = AppTypography.bodyMedium,
                color = Color.White
            )
        }
    }
}
