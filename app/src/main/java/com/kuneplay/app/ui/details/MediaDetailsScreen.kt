package com.kuneplay.app.ui.details

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import android.net.ConnectivityManager
import android.os.PowerManager
import androidx.compose.material.icons.Icons
import com.kuneplay.app.ui.icons.LucideIcons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeMute
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.CastConnected
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import com.kuneplay.app.download.DownloadItem
import com.kuneplay.app.download.DownloadRepository
import com.kuneplay.app.download.DownloadState
import com.kuneplay.app.ui.details.downloads.BatchDownloadState
import com.kuneplay.app.ui.details.downloads.MultiEpisodeDownloadSheet
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.details.sheets.MediaDetailsActionSheet
import com.kuneplay.app.ui.details.sheets.SheetScreen
import com.kuneplay.app.ui.library.components.AddToPlaylistSheet
import com.kuneplay.app.ui.library.sanitizeTitle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.components.VelvetAlertDialog
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import com.kuneplay.app.R
import com.kuneplay.app.core.model.CastMember
import com.kuneplay.app.core.model.MediaTrailer
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.preferences.EpisodeLayoutStyle
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.preferences.MediaDetailsLayoutStyle
import com.kuneplay.app.ui.components.AnchoredInWindowGlassPopup
import com.kuneplay.app.ui.components.AppAsyncImage
import com.kuneplay.app.ui.components.AppTabRow
import com.kuneplay.app.ui.components.EuthopiarHeaderBackdrop
import com.kuneplay.app.ui.components.EuthopiarStickyHeaderBar
import com.kuneplay.app.ui.components.HeaderGlassActionButton
import com.kuneplay.app.ui.components.LocalSnackbarController
import com.kuneplay.app.ui.components.ContentRatingBadge
import com.kuneplay.app.ui.components.ErrorState
import com.kuneplay.app.ui.components.formatImdbScoreValue
import com.kuneplay.app.ui.components.MetaLine
import com.kuneplay.app.ui.components.PosterCard
import com.kuneplay.app.ui.components.PrimaryButton
import com.kuneplay.app.ui.components.ProgressBarThin
import com.kuneplay.app.ui.components.QualityBadge
import com.kuneplay.app.ui.components.rememberPosterTint
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.components.TrailerPlayerSurface
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.adaptiveGlassSurface
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.appleFrostedEdgeIllumination
import com.kuneplay.app.ui.theme.glassElevationShadow
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppSmallFontFamily
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Background
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.Error
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarHeaderTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.GlassDefaults
import com.kuneplay.app.ui.theme.HairlineWidth
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalLiquidLightState
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.liquidBackdropSource
import com.kuneplay.app.ui.theme.liquidButtonIconMotion
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.rememberActiveScreenLiquidBackdropController
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.Outline
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.Success
import com.kuneplay.app.ui.theme.SurfaceHigh
import com.kuneplay.app.ui.theme.SurfaceLow
import com.kuneplay.app.ui.theme.SurfaceMid
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.TextSecondary
import com.kuneplay.app.ui.theme.TextWhite54
import com.kuneplay.app.ui.theme.TextWhite72
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.FastOutSlowInEasing
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalWindowDimensions
import com.kuneplay.app.ui.theme.TextTertiary
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import com.kuneplay.app.ui.util.TrimTransparentTransformation
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.kuneplay.app.ui.longpress.LocalLongPressHazeState
import android.os.Build
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaDetailsScreen(
    mediaId: String,
    provider: String? = null,
    type: String? = null,
    initialTitle: String? = null,
    initialPosterUrl: String? = null,
    initialLogoUrl: String? = null,
    depth: Int = 1,
    onBack: () -> Unit,
    onCloseToRoot: (() -> Unit)? = null,
    onPlayMedia: (detail: MediaDetail, episode: EpisodeItem?) -> Unit = { _, _ -> },
    onNavigateToMedia: ((MediaItem) -> Unit)? = null,
    onNavigateToPluginManager: (() -> Unit)? = null,
    onOpenRecommender: (() -> Unit)? = null,
    onNavigateToSearch: ((String) -> Unit)? = null,
    viewModel: MediaDetailsViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val pluginService = remember { com.kuneplay.app.app.plugin.PluginRepositoryService.getInstance(context) }
    val installedPlugins by pluginService.installedPluginsFlow.collectAsState()
    val addonRepo = remember { com.kuneplay.app.core.addons.AddonRepository.getInstance(context) }
    val addonState by addonRepo.uiState.collectAsState()
    var showNoPluginsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        com.kuneplay.app.core.p2p.P2pStreamingEngine.prewarmEngine(context)
    }

    val hasAnyStreamProviders = remember(installedPlugins, addonState.addons) {
        // Provider native Kotlin (Otakudesu/Samehadaku/Anichin/LK21) selalu tersedia tanpa plugin.
        com.kuneplay.app.core.scraper.NativeScrapers.createAll().isNotEmpty() ||
            installedPlugins.any { it.isEnabled } || addonState.addons.any { addon ->
            addon.enabled &&
                addon.manifestUrl != com.kuneplay.app.core.addons.AddonRepository.DEFAULT_CATALOG_MANIFEST_URL &&
                addon.manifestUrl != com.kuneplay.app.core.addons.AddonRepository.DEFAULT_OPENSUBTITLES_MANIFEST_URL
        }
    }

    var isNavigatingAway by remember { mutableStateOf(false) }
    val lastNavTime = remember { longArrayOf(0L) }
    val safeNavigate: (() -> Unit) -> Unit = remember {
        { action ->
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastNavTime[0] >= 500L) {
                lastNavTime[0] = now
                isNavigatingAway = true
                action()
            }
        }
    }

    val handlePlayRequest: (detail: MediaDetail, episode: EpisodeItem?) -> Unit = remember(hasAnyStreamProviders, onPlayMedia) {
        { d, ep ->
            if (!hasAnyStreamProviders) {
                showNoPluginsDialog = true
            } else {
                safeNavigate { onPlayMedia(d, ep) }
            }
        }
    }
    BackHandler(onBack = { safeNavigate(onBack) })
    val windowDims = rememberWindowDimensions()
    val parsedType = remember(type) {
        when (type?.uppercase()) {
            "TV_SERIES" -> MediaType.TV_SERIES
            "ANIME" -> MediaType.ANIME
            "LIVE_TV", "CHANNEL", "TV_CHANNEL", "LIVE" -> MediaType.LIVE_TV
            else -> MediaType.MOVIE
        }
    }

    LaunchedEffect(mediaId, provider, parsedType, initialTitle, initialPosterUrl, initialLogoUrl) {
        viewModel.loadDetails(
            mediaId = mediaId,
            provider = provider,
            type = parsedType,
            fallbackTitle = initialTitle,
            fallbackPosterUrl = initialPosterUrl,
            fallbackLogoUrl = initialLogoUrl
        )
    }

    val uiState by viewModel.uiState.collectAsState()
    val selectedSeason by viewModel.selectedSeason.collectAsState()
    val isWatchlist by viewModel.isWatchlist.collectAsState()
    val watchlistStatus by viewModel.watchlistStatus.collectAsState()
    val latestPlayback by viewModel.latestPlayback.collectAsState()
    val episodePlaybackMap by viewModel.episodePlaybackMap.collectAsState()
    val castMembers by viewModel.cast.collectAsState()
    val trailers by viewModel.trailers.collectAsState()
    val providerBranding by viewModel.providerBranding.collectAsState()
    val castDialogState by viewModel.castDialogState.collectAsState()
    val batchDownloadState by viewModel.batchDownloadState.collectAsState()
    val selectedAudioType by viewModel.selectedAudioType.collectAsState()
    val isInPlaylist by viewModel.isInPlaylist.collectAsState()
    val snackbarController = LocalSnackbarController.current
    LaunchedEffect(viewModel, snackbarController) {
        viewModel.batchNotices.collect { msg ->
            snackbarController.show(msg)
        }
    }
    val downloadRepository = remember { DownloadRepository.getInstance(context) }
    val downloads by downloadRepository.downloads.collectAsState()

    val detailsHazeState = rememberHazeState()
    val prefsRepo = remember(context) { com.kuneplay.app.data.preferences.PreferencesRepository.getInstance(context) }
    val detailsLayoutStyle by prefsRepo.mediaDetailsLayoutStyle.collectAsState(
        initial = prefsRepo.cachedMediaDetailsLayoutStyle
    )
    val episodeLayoutStyle by prefsRepo.episodeLayoutStyle.collectAsState(
        initial = prefsRepo.cachedEpisodeLayoutStyle
    )
    var isQuickSearchExpanded by remember { mutableStateOf(false) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }

    var showSeasonSheet by remember { mutableStateOf(false) }
    var selectedChunkIndex by remember(mediaId) { mutableIntStateOf(0) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var showBatchDownloadSheet by remember { mutableStateOf(false) }
    var showWatchlistSheet by remember { mutableStateOf(false) }
    var showAddToPlaylistSheet by remember { mutableStateOf(false) }
    var selectedEpisodeForPlaylist by remember { mutableStateOf<EpisodeItem?>(null) }
    var selectedRelatedMediaForPlaylist by remember { mutableStateOf<com.kuneplay.app.core.model.MediaItem?>(null) }
    var showTrailerDialog by remember { mutableStateOf(false) }
    var isTrailerOverlayMounted by remember { mutableStateOf(false) }
    var activeTrailer by remember { mutableStateOf<MediaTrailer?>(null) }
    var episodeToDownload by remember { mutableStateOf<EpisodeItem?>(null) }

    var showTvCompanionSheet by remember { mutableStateOf(false) }
    var pendingTvHandoff by remember { mutableStateOf<com.kuneplay.app.data.tv.TvHandoffPayload?>(null) }
    val tvCoroutineScope = rememberCoroutineScope()
    val tvManager = remember { com.kuneplay.app.data.tv.TvCompanionManager.getInstance(context) }
    val tvConnState by tvManager.connectionState.collectAsState()
    val connectedTv by tvManager.connectedTv.collectAsState()
    val isTvConnected = tvConnState == com.kuneplay.app.data.tv.TvConnectionState.CONNECTED
    val openPlayOnTv: (
        com.kuneplay.app.core.model.MediaDetail,
        EpisodeItem?,
        com.kuneplay.app.data.local.PlaybackHistoryEntity?,
        Boolean
    ) -> Unit = { detailItem, targetEp, resumePlayback, autoSendIfConnected ->
        val activeProfileId = com.kuneplay.app.data.profile.ProfileManager
            .getInstance(context)
            .activeProfile
            .value
            .id
            .ifBlank { "default_user" }
        val payload = com.kuneplay.app.data.tv.TvHandoffPayload(
            action = "play",
            mediaId = detailItem.id,
            title = detailItem.title,
            mediaType = detailItem.type.name,
            provider = provider,
            episodeData = targetEp?.data,
            episodeTitle = targetEp?.title,
            seasonNumber = targetEp?.seasonNumber,
            episodeNumber = targetEp?.episodeNumber,
            positionMs = resumePlayback?.currentPositionMs ?: 0L,
            durationMs = resumePlayback?.durationMs ?: 0L,
            posterUrl = detailItem.posterUrl ?: detailItem.backdropUrl,
            backdropUrl = detailItem.backdropUrl ?: detailItem.posterUrl,
            profileId = activeProfileId
        )
        val epTag = com.kuneplay.app.data.tv.TvCompanionProtocol.formatEpisodeTag(
            targetEp?.seasonNumber,
            targetEp?.episodeNumber
        )
        val handoffLabel = if (epTag != null) "${detailItem.title} · $epTag" else detailItem.title
        if (autoSendIfConnected && isTvConnected) {
            pendingTvHandoff = null
            tvCoroutineScope.launch {
                val res = tvManager.playOnTv(payload)
                if (res.isSuccess) {
                    val tvName = connectedTv?.name ?: "Kuneplay TV"
                    snackbarController.show("Playing \"$handoffLabel\" on $tvName")
                } else {
                    pendingTvHandoff = payload
                    snackbarController.show(res.exceptionOrNull()?.message ?: "Tidak dapat menghubungi Kuneplay TV")
                    showTvCompanionSheet = true
                }
            }
        } else {
            pendingTvHandoff = payload
            showTvCompanionSheet = true
        }
    }

    val connectivityManager = remember { context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }
    val isMetered = try { connectivityManager?.isActiveNetworkMetered == true } catch (_: Exception) { false }
    val powerManager = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val isPowerSaver = try { powerManager?.isPowerSaveMode == true } catch (_: Exception) { false }

    var isAmbientMuted by remember { mutableStateOf(true) }
    var isTrailerPlaybackActive by remember { mutableStateOf(false) }
    var isBackdropTrailerEnabled by remember(mediaId) { mutableStateOf(true) }
    var hasTrailerFailed by remember(mediaId) { mutableStateOf(false) }

    LaunchedEffect(mediaId, selectedSeason) {
        selectedChunkIndex = 0
    }

    LaunchedEffect(mediaId) {
        isTrailerPlaybackActive = false
        isBackdropTrailerEnabled = true
        hasTrailerFailed = false
    }

    val coroutineScope = rememberCoroutineScope()

    val isAmoled = LocalAmoledMode.current
    val screenBg = if (isAmoled) Color.Black else Background

    val rootReduceMotion = LocalReduceMotion.current

    val stage = when (uiState) {
        is MediaDetailsUiState.Loading -> MediaDetailsStage.LOADING
        is MediaDetailsUiState.Error -> MediaDetailsStage.ERROR
        is MediaDetailsUiState.Success -> MediaDetailsStage.SUCCESS
    }
    val stageCache = remember { MediaDetailsStageCache() }
    when (val current = uiState) {
        is MediaDetailsUiState.Loading -> stageCache.loading = current
        is MediaDetailsUiState.Error -> stageCache.error = current
        is MediaDetailsUiState.Success -> stageCache.success = current
    }

    CompositionLocalProvider(LocalLongPressHazeState provides detailsHazeState) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(screenBg)
        ) {
            Crossfade(
                targetState = stage to mediaId,
                animationSpec = if (rootReduceMotion) {
                    snap()
                } else {
                    tween(
                        durationMillis = Motion.DurationEnter,
                        easing = Motion.EaseOutQuint
                    )
                },
                label = "MediaDetailsTransition"
            ) { (targetStage, targetMediaId) ->
            when (targetStage) {
                MediaDetailsStage.LOADING -> {
                    val state = (uiState as? MediaDetailsUiState.Loading) ?: stageCache.loading
                    val cachedLogoFallback = remember(targetMediaId, parsedType) {
                        com.kuneplay.app.core.util.TmdbBridge.getCachedLogo(
                            targetMediaId,
                            parsedType == MediaType.TV_SERIES || parsedType == MediaType.ANIME
                        ) ?: com.kuneplay.app.core.addons.CatalogMetadataMediator.getCachedLogoUrl(targetMediaId)
                    }
                    val resolvedLogo = state?.logoUrl
                        ?: initialLogoUrl
                        ?: cachedLogoFallback
                    MediaDetailsLoadingView(
                        title = state?.title ?: initialTitle,
                        posterUrl = state?.posterUrl ?: initialPosterUrl,
                        logoUrl = resolvedLogo,
                        screenBg = screenBg,
                        onBack = onBack
                    )
                }

                MediaDetailsStage.ERROR -> {
                    val state = (uiState as? MediaDetailsUiState.Error) ?: stageCache.error
                    if (state != null) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            ErrorState(
                                error = state.error,
                                onRetry = { viewModel.retry() }
                            )
                        }
                    }
                }

                MediaDetailsStage.SUCCESS -> {
                    val state = (uiState as? MediaDetailsUiState.Success)
                        ?: stageCache.success
                        ?: return@Crossfade
                    val detail = state.detail
                    val isLiveTv = isLiveTvDetail(detail)
                    val isTv = !isLiveTv && (detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME)

                    // Target episode and resume point calculation
                    val (targetEpisodeForPlay, resumePlaybackForPlay) = remember(detail, selectedSeason, episodePlaybackMap, latestPlayback) {
                        PlaybackTargetHelper.resolveDetailsPlaybackTarget(
                            detail = detail,
                            selectedSeason = selectedSeason,
                            episodePlaybackMap = episodePlaybackMap,
                            latestPlayback = latestPlayback
                        )
                    }

                    // Episode pagination / chunking (max 20 episodes displayed at a time in the See All sheet)
                    val lazySeasonEpisodes = remember(detail.episodes, selectedSeason) {
                        detail.episodes.filter { it.seasonNumber == (selectedSeason ?: 1) }
                    }
                    val chunkSize = 20
                    val totalEpisodes = lazySeasonEpisodes.size
                    val isChunked = totalEpisodes > chunkSize
                    val chunkCount = if (isChunked) (totalEpisodes + chunkSize - 1) / chunkSize else 1
                    val safeChunkIndex = selectedChunkIndex.coerceIn(0, (chunkCount - 1).coerceAtLeast(0))

                    val episodeDownloadMap = remember(downloads, detail.id, detail.title) {
                        val byId = HashMap<String, DownloadItem>()
                        val bySeasonEp = HashMap<Pair<Int, Int>, DownloadItem>()
                        for (d in downloads) {
                            if (d.episodeId != null) byId[d.episodeId] = d
                            if (d.seasonNumber != null && d.episodeNumber != null &&
                                (d.mediaId == detail.id || d.title.contains(detail.title, ignoreCase = true))
                            ) {
                                bySeasonEp[d.seasonNumber to d.episodeNumber] = d
                            }
                        }
                        byId to bySeasonEp
                    }

                    if (windowDims.isWideViewport) {
                        // Wide Horizontal Viewport (Tablet / Foldable / Landscape Phone): Two-Column Split Layout
                        val configuration = LocalConfiguration.current
                        val areTabletOverlaysClosed = !showTrailerDialog &&
                            !isTrailerOverlayMounted &&
                            castDialogState is CastDialogState.Hidden
                        val canPlayAmbientTrailer = !hasTrailerFailed &&
                            isBackdropTrailerEnabled &&
                            !detail.trailerUrl.isNullOrBlank() &&
                            !isMetered &&
                            !isPowerSaver &&
                            areTabletOverlaysClosed &&
                            !isNavigatingAway

                        val splitPadding = if (windowDims.isCompactHeight) Dimens.spacing16 else Dimens.spacing24
                        val detailsBackdropController = rememberActiveScreenLiquidBackdropController()

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .adaptiveHorizontalSafePadding(includeRailClearance = false),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            val isCompactSplit = windowDims.widthDp < 840.dp
                            Row(
                                modifier = Modifier
                                    .widthIn(max = Dimens.maxSplitLayoutWidth)
                                    .fillMaxSize()
                                    .hazeSource(state = detailsHazeState)
                                    .liquidBackdropSource(detailsBackdropController, active = detailsBackdropController != null)
                                    .background(screenBg)
                            ) {
                                // Left Column: Artwork, Header, Play, Overview
                                val leftScrollState = rememberScrollState()
                                Column(
                                    modifier = Modifier
                                        .weight(if (isCompactSplit) 0.42f else 0.44f)
                                        .fillMaxHeight()
                                        .verticalScroll(leftScrollState)
                                        .statusBarsPadding()
                                        .navigationBarsPadding()
                                        .padding(splitPadding)
                                ) {
                                    val isKeyArtStageTablet = detailsLayoutStyle == MediaDetailsLayoutStyle.KEY_ART_STAGE
                                    var isKeyArtTabletTrailerExpanded by remember(mediaId) { mutableStateOf(false) }
                                    LaunchedEffect(
                                        isKeyArtStageTablet,
                                        isTrailerPlaybackActive,
                                        canPlayAmbientTrailer,
                                        areTabletOverlaysClosed,
                                        isNavigatingAway,
                                        isBackdropTrailerEnabled,
                                        hasTrailerFailed
                                    ) {
                                        if (!isKeyArtStageTablet || !isBackdropTrailerEnabled || hasTrailerFailed) {
                                            isKeyArtTabletTrailerExpanded = false
                                        } else if (isNavigatingAway || !areTabletOverlaysClosed) {
                                            // Keep current artwork frozen while navigating away or overlays are open
                                        } else {
                                            isKeyArtTabletTrailerExpanded = isTrailerPlaybackActive && canPlayAmbientTrailer
                                        }
                                    }
                                    val tabletHeroHeight = if (isKeyArtStageTablet) {
                                        if (windowDims.isCompactHeight) {
                                            (configuration.screenHeightDp * 0.48f).coerceIn(224f, 256f).dp
                                        } else {
                                            (configuration.screenHeightDp * 0.42f).coerceIn(280f, 360f).dp
                                        }
                                    } else null
                                    DetailsBackdropHero(
                                        backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                                        posterUrl = if (isKeyArtStageTablet) (detail.posterUrl ?: detail.backdropUrl) else null,
                                        showBackdropLayer = !isKeyArtStageTablet || isKeyArtTabletTrailerExpanded,
                                        logoUrl = detail.logoUrl,
                                        title = detail.title,
                                        titleForFallback = if (isKeyArtStageTablet) null else detail.title,
                                        trailerUrl = detail.trailerUrl,
                                        canPlayTrailer = canPlayAmbientTrailer,
                                        isMuted = isAmbientMuted,
                                        onPlaybackActive = { isTrailerPlaybackActive = it },
                                        onPlaybackError = {
                                            hasTrailerFailed = true
                                            isTrailerPlaybackActive = false
                                        },
                                        mediaId = detail.id,
                                        onHeroClick = if (!detail.trailerUrl.isNullOrBlank() && !hasTrailerFailed) {
                                            { isBackdropTrailerEnabled = !isBackdropTrailerEnabled }
                                        } else null,
                                        showMuteButton = !hasTrailerFailed && isBackdropTrailerEnabled && isTrailerPlaybackActive,
                                        onToggleMute = { isAmbientMuted = !isAmbientMuted },
                                        hasFailed = hasTrailerFailed,
                                        screenBg = screenBg,
                                        heroHeightOverride = tabletHeroHeight,
                                        strongTopScrim = isKeyArtStageTablet,
                                        captionOverlay = if (isKeyArtStageTablet) {
                                            {
                                                KeyArtStageHeroCaption(
                                                    detail = detail,
                                                    cleanTitle = sanitizeTitle(detail.title),
                                                    alphaProvider = { 1f }
                                                )
                                            }
                                        } else null
                                    )

                                    Spacer(modifier = Modifier.height(Dimens.spacing16))

                                    val handleTabletDownload: () -> Unit = {
                                        episodeToDownload = if (isTv) {
                                            targetEpisodeForPlay ?: selectedSeason?.let { s ->
                                                detail.episodes.firstOrNull { it.seasonNumber == s }
                                            } ?: detail.episodes.firstOrNull() ?: EpisodeItem(
                                                id = "${detail.id}:1:1",
                                                title = context.getString(R.string.details_episode_number, 1),
                                                seasonNumber = 1,
                                                episodeNumber = 1,
                                                data = "${detail.id}:1:1"
                                            )
                                        } else null
                                        showDownloadSheet = true
                                    }
                                    val handleTabletShare: () -> Unit = {
                                        val shareYear = if (detail.year != null && detail.year != 0) " (${detail.year})" else ""
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            setType("text/plain")
                                            putExtra(Intent.EXTRA_SUBJECT, detail.title)
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                context.getString(R.string.details_share_text, detail.title, shareYear)
                                            )
                                        }
                                        context.startActivity(
                                            Intent.createChooser(
                                                shareIntent,
                                                context.getString(R.string.details_share_chooser, detail.title)
                                            )
                                        )
                                    }
                                    val handleTabletTv: () -> Unit = {
                                        openPlayOnTv(
                                            detail,
                                            targetEpisodeForPlay,
                                            resumePlaybackForPlay,
                                            !isTv
                                        )
                                    }
                                    val resolvedTabletActions = rememberResolvedDetailsActionState(
                                        detail = detail,
                                        targetEpisode = targetEpisodeForPlay,
                                        isInWatchlist = isWatchlist,
                                        watchlistStatus = watchlistStatus,
                                        downloads = downloads,
                                        onDownload = handleTabletDownload,
                                        onShowMessage = { snackbarController.show(it) }
                                    )

                                    AnimatedContent(
                                        targetState = detailsLayoutStyle,
                                        transitionSpec = {
                                            if (rootReduceMotion) {
                                                fadeIn(snap()) togetherWith fadeOut(snap())
                                            } else {
                                                fadeIn(tween(180, easing = Motion.EaseOutQuint)) togetherWith
                                                    fadeOut(tween(120, easing = Motion.DrawerCurve))
                                            }
                                        },
                                        label = "tabletDetailsLayoutPresetTransition"
                                    ) { activeStyle ->
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            if (activeStyle == MediaDetailsLayoutStyle.CLASSIC) {
                                                DetailsTitleHeader(
                                                    title = detail.title,
                                                    logoUrl = detail.logoUrl
                                                )

                                                Spacer(modifier = Modifier.height(Dimens.spacing8))

                                                DetailsMetaBlock(detail = detail)

                                                Spacer(modifier = Modifier.height(Dimens.spacing16))

                                                DetailsActionBlock(
                                                    detail = detail,
                                                    targetEpisode = targetEpisodeForPlay,
                                                    latestPlayback = resumePlaybackForPlay,
                                                    isInWatchlist = isWatchlist,
                                                    watchlistStatus = watchlistStatus,
                                                    isInPlaylist = isInPlaylist,
                                                    downloads = downloads,
                                                    hasStreamEngine = hasAnyStreamProviders,
                                                    onPlay = { handlePlayRequest(detail, targetEpisodeForPlay) },
                                                    onWatchlist = { showWatchlistSheet = true },
                                                    onDownload = handleTabletDownload,
                                                    onShare = handleTabletShare,
                                                    onTrailer = null,
                                                    onPlaylist = { showAddToPlaylistSheet = true },
                                                    onPlayOnTv = handleTabletTv,
                                                    isTvConnected = isTvConnected,
                                                    onShowMessage = { snackbarController.show(it) }
                                                )

                                                Spacer(modifier = Modifier.height(Dimens.spacing16))

                                                ExpandableOverview(overview = detail.synopsis)
                                            } else {
                                                val actionState = remember(resumePlaybackForPlay, detail.type) {
                                                    PlaybackTargetHelper.resolveActionState(resumePlaybackForPlay, detail.type)
                                                }
                                                val resumeState = actionState as? PlaybackActionState.Resume
                                                MediaDetailsPresetBlock(
                                                    style = activeStyle,
                                                    detail = detail,
                                                    cleanTitle = sanitizeTitle(detail.title),
                                                    primaryLabel = if (isLiveTv) {
                                                        stringResource(R.string.playback_watch_live)
                                                    } else {
                                                        actionState.localizedLabel()
                                                    },
                                                    resumeProgress = if (!isLiveTv) resumeState?.progress else null,
                                                    resumeMinutesLeft = if (!isLiveTv) resumeState?.minutesLeft else null,
                                                    isInWatchlist = isWatchlist,
                                                    isInPlaylist = isInPlaylist,
                                                    isTvConnected = isTvConnected,
                                                    hasStreamEngine = hasAnyStreamProviders,
                                                    onPlay = { handlePlayRequest(detail, targetEpisodeForPlay) },
                                                    onWatchlist = { showWatchlistSheet = true },
                                                    onPlaylist = { showAddToPlaylistSheet = true },
                                                    onDownload = resolvedTabletActions.onDownloadClick,
                                                    onShare = handleTabletShare,
                                                    onPlayOnTv = handleTabletTv,
                                                    alphaProvider = { 1f },
                                                    downloadLabel = resolvedTabletActions.downloadLabel,
                                                    downloadIcon = resolvedTabletActions.downloadIcon,
                                                    isDownloadActive = resolvedTabletActions.isDownloading ||
                                                        resolvedTabletActions.isPaused ||
                                                        resolvedTabletActions.isDownloaded,
                                                    watchlistLabel = resolvedTabletActions.watchlistLabel
                                                )
                                            }
                                        }
                                    }
                                }

                                // Right Column: Continuous single-scroll v7 flow (no tab bar)
                                val rightScrollState = rememberScrollState()
                                Column(
                                    modifier = Modifier
                                        .weight(if (isCompactSplit) 0.58f else 0.56f)
                                        .fillMaxHeight()
                                        .verticalScroll(rightScrollState)
                                        .statusBarsPadding()
                                        .navigationBarsPadding()
                                        .padding(
                                            top = splitPadding,
                                            bottom = splitPadding
                                        )
                                ) {
                                    if (isTv) {
                                        EpisodeShelfSection(
                                            state = EpisodeShelfState(
                                                detail = detail,
                                                selectedSeason = selectedSeason ?: 1,
                                                seasonEpisodes = lazySeasonEpisodes,
                                                targetEpisodeId = targetEpisodeForPlay?.id,
                                                episodePlaybackMap = episodePlaybackMap,
                                                episodeDownloadMap = episodeDownloadMap,
                                                episodeLayoutStyle = episodeLayoutStyle,
                                                selectedChunkIndex = safeChunkIndex,
                                                chunkSize = chunkSize,
                                                isTvConnected = isTvConnected,
                                                connectedTvName = connectedTv?.name
                                            ),
                                            callbacks = EpisodeShelfCallbacks(
                                                onSelectChunk = { selectedChunkIndex = it },
                                                onToggleEpisodeLayout = {
                                                    val next = if (episodeLayoutStyle == EpisodeLayoutStyle.HORIZONTAL) {
                                                        EpisodeLayoutStyle.VERTICAL
                                                    } else {
                                                        EpisodeLayoutStyle.HORIZONTAL
                                                    }
                                                    coroutineScope.launch { prefsRepo.setEpisodeLayoutStyle(next) }
                                                },
                                                onSelectSeason = { showSeasonSheet = true },
                                                onOpenBatchDownload = { showBatchDownloadSheet = true },
                                                onPlayEpisode = { ep -> handlePlayRequest(detail, ep) },
                                                onDownloadEpisode = { ep ->
                                                    episodeToDownload = ep
                                                    showDownloadSheet = true
                                                },
                                                onToggleWatched = { ep -> viewModel.toggleEpisodeWatched(detail, ep) },
                                                onAddToPlaylistEpisode = { selectedEpisodeForPlaylist = it },
                                                onPlayOnTvEpisode = { ep ->
                                                    openPlayOnTv(
                                                        detail,
                                                        ep,
                                                        episodePlaybackMap[ep.seasonNumber to ep.episodeNumber],
                                                        true
                                                    )
                                                },
                                                onShowMessage = { snackbarController.show(it) }
                                            )
                                        )
                                        Spacer(modifier = Modifier.height(Dimens.spacing20))
                                    }

                                    if (trailers.isNotEmpty()) {
                                        TrailersRail(
                                            trailers = trailers,
                                            fallbackThumbUrl = detail.backdropUrl ?: detail.posterUrl,
                                            onTrailerClick = { trailer ->
                                                if (com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(
                                                        com.kuneplay.app.data.auth.ProtectedAction.PLAY_TRAILER
                                                    )
                                                ) {
                                                    activeTrailer = trailer
                                                    showTrailerDialog = true
                                                }
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(Dimens.spacing20))
                                    }

                                    if (castMembers.isNotEmpty()) {
                                        CastGallerySection(
                                            castMembers = castMembers,
                                            onCastClick = { viewModel.openCastMember(it) }
                                        )
                                        Spacer(modifier = Modifier.height(Dimens.spacing20))
                                    }

                                    AnimatedContent(
                                        targetState = detailsLayoutStyle,
                                        transitionSpec = {
                                            if (rootReduceMotion) {
                                                fadeIn(snap()) togetherWith fadeOut(snap())
                                            } else {
                                                fadeIn(tween(180, easing = Motion.EaseOutQuint)) togetherWith
                                                    fadeOut(tween(120, easing = Motion.DrawerCurve))
                                            }
                                        },
                                        label = "tabletInfoPresetTransition"
                                    ) { activeStyle ->
                                        RedesignedInformationSection(
                                            detail = detail,
                                            hazeState = null,
                                            style = activeStyle,
                                            branding = providerBranding
                                        )
                                    }

                                    MoreLikeThisSection(
                                        detail = detail,
                                        recommendations = detail.recommendations,
                                        onNavigateToMedia = onNavigateToMedia?.let { nav -> { item -> safeNavigate { nav(item) } } },
                                        onAddToPlaylistMedia = { selectedRelatedMediaForPlaylist = it },
                                        onOpenRecommender = onOpenRecommender
                                    )
                                }
                            }

                            // Tablet Floating Glass Back and Close Buttons (Fix for tablet navigation)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .statusBarsPadding()
                                    .padding(start = splitPadding, top = Dimens.spacing8)
                                    .zIndex(10f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MediaDetailsGlassIconButton(
                                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.onboarding_back),
                                        onClick = { safeNavigate(onBack) },
                                        size = 40.dp,
                                        radius = 14.dp,
                                        iconSize = 20.dp,
                                        hazeState = detailsHazeState,
                                        isOverArtwork = true
                                    )
                                    if (depth >= 3 && onCloseToRoot != null) {
                                        MediaDetailsGlassIconButton(
                                            icon = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.details_close_to_root_desc),
                                            onClick = { safeNavigate { onCloseToRoot() } },
                                            size = 40.dp,
                                            radius = 14.dp,
                                            iconSize = 20.dp,
                                            hazeState = detailsHazeState,
                                            isOverArtwork = true
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Phone: Single-Column Layout
                        val lazyListState = rememberLazyListState()
                        val configuration = LocalConfiguration.current
                        val density = LocalDensity.current
                        val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                        val statusBarInsetPx = with(density) { statusBarInset.toPx() }
                        val isKeyArtStage = detailsLayoutStyle == MediaDetailsLayoutStyle.KEY_ART_STAGE
                        val baseHeroHeight = if (isKeyArtStage) {
                            312.dp
                        } else {
                            (configuration.screenHeightDp * 0.38f).coerceIn(240f, 340f).dp
                        }
                        val baseHeroHeightPx = with(density) { baseHeroHeight.toPx() }
                        val barContentHeight = EuthopiarHeaderTokens.barHeight(windowDims.isCompactHeight)
                        val topBarHeight = statusBarInset + barContentHeight
                        val detailsBackdropController = rememberActiveScreenLiquidBackdropController()

                        var metaActionsHeightPx by remember { mutableFloatStateOf(0f) }

                        val atTopThresholdPx = (baseHeroHeightPx * 0.35f).toInt()
                        val isAtTop by remember(baseHeroHeightPx) {
                            derivedStateOf {
                                lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset < atTopThresholdPx
                            }
                        }

                        val reduceMotion = LocalReduceMotion.current

                        val areOverlaysClosed = !showTrailerDialog &&
                            !isTrailerOverlayMounted &&
                            castDialogState is CastDialogState.Hidden
                        val canPlayAmbientTrailer = !hasTrailerFailed &&
                            isBackdropTrailerEnabled &&
                            !detail.trailerUrl.isNullOrBlank() &&
                            !isMetered &&
                            !isPowerSaver &&
                            isAtTop &&
                            areOverlaysClosed &&
                            !isNavigatingAway

                        val phoneKeyArtTrailerHeight = (statusBarInset + barContentHeight + 196.dp).coerceAtLeast(276.dp)
                        val isKeyArtTrailerTarget = isKeyArtStage &&
                            !hasTrailerFailed &&
                            isBackdropTrailerEnabled &&
                            !detail.trailerUrl.isNullOrBlank() &&
                            !isMetered &&
                            !isPowerSaver &&
                            isTrailerPlaybackActive &&
                            areOverlaysClosed &&
                            !isNavigatingAway
                        var isKeyArtHeroExpandedForTrailer by remember(mediaId) { mutableStateOf(false) }
                        LaunchedEffect(
                            isKeyArtStage,
                            isKeyArtTrailerTarget,
                            isAtTop,
                            isNavigatingAway,
                            areOverlaysClosed,
                            isBackdropTrailerEnabled,
                            hasTrailerFailed
                        ) {
                            if (!isKeyArtStage || !isBackdropTrailerEnabled || hasTrailerFailed) {
                                isKeyArtHeroExpandedForTrailer = false
                            } else if (isNavigatingAway || !areOverlaysClosed || !isAtTop) {
                                // Keep hero height & artwork stable while scrolled, behind overlays, or exiting
                            } else {
                                isKeyArtHeroExpandedForTrailer = isKeyArtTrailerTarget
                            }
                        }

                        val heroHeightState = animateDpAsState(
                            targetValue = if (isKeyArtHeroExpandedForTrailer) phoneKeyArtTrailerHeight else baseHeroHeight,
                            animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.84f, stiffness = 320f),
                            label = "keyArtHeroHeight"
                        )
                        val headerFadeDistancePx = with(density) { 44.dp.toPx() }
                        val bigLogoFadeDistancePx = with(density) { 50.dp.toPx() }

                        val heroScrollAlpha by remember(density) {
                            derivedStateOf {
                                if (lazyListState.firstVisibleItemIndex > 0) {
                                    0f
                                } else {
                                    val currentHeroPx = with(density) { heroHeightState.value.toPx() }
                                    val heroFadeDistancePx = (currentHeroPx * 0.85f).coerceAtLeast(1f)
                                    val offset = lazyListState.firstVisibleItemScrollOffset.toFloat()
                                    (1f - (offset / heroFadeDistancePx)).coerceIn(0f, 1f)
                                }
                            }
                        }
                        val isHeroMostlyVisible by remember {
                            derivedStateOf { heroScrollAlpha > 0.5f }
                        }

                        val totalScrollPx by remember(density) {
                            derivedStateOf {
                                val currentHeroPx = with(density) { heroHeightState.value.toPx() }
                                val firstIndex = lazyListState.firstVisibleItemIndex
                                val firstOffset = lazyListState.firstVisibleItemScrollOffset.toFloat()
                                when {
                                    firstIndex == 0 -> firstOffset
                                    firstIndex == 1 -> currentHeroPx + firstOffset
                                    else -> currentHeroPx + metaActionsHeightPx + firstOffset
                                }
                            }
                        }

                        val topBarProgress by remember(density, isKeyArtStage) {
                            derivedStateOf {
                                val forceFull = if (isKeyArtStage) {
                                    lazyListState.firstVisibleItemIndex >= 1
                                } else {
                                    lazyListState.firstVisibleItemIndex >= 2
                                }
                                if (forceFull) {
                                    1f
                                } else {
                                    val currentHeroPx = with(density) { heroHeightState.value.toPx() }
                                    val headerStartPx = if (isKeyArtStage) {
                                        (currentHeroPx * 0.40f).coerceAtLeast(1f)
                                    } else {
                                        currentHeroPx + bigLogoFadeDistancePx
                                    }
                                    EuthopiarHeaderTokens.smootherStep(
                                        (totalScrollPx - headerStartPx) / headerFadeDistancePx
                                    )
                                }
                            }
                        }
                        val isCompactTopBarVisible by remember {
                            derivedStateOf { topBarProgress > EuthopiarHeaderTokens.GlassActivationThreshold }
                        }

                        val compactBarAlpha by remember(reduceMotion) { derivedStateOf { if (reduceMotion) (if (isCompactTopBarVisible) 1f else 0f) else topBarProgress } }
                        val isScrolled by remember {
                            derivedStateOf { topBarProgress > 0.5f }
                        }
                        val backProgress by animateFloatAsState(
                            targetValue = if (isScrolled) 1f else 0f,
                            animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
                            label = "backButtonProgress"
                        )
                        val bigLogoAlpha by remember(density, isKeyArtStage) {
                            derivedStateOf {
                                val currentHeroPx = with(density) { heroHeightState.value.toPx() }
                                if (isKeyArtStage) {
                                    if (lazyListState.firstVisibleItemIndex > 0) 0f
                                    else {
                                        val offset = lazyListState.firstVisibleItemScrollOffset.toFloat()
                                        val captionFadePx = (currentHeroPx * 0.40f).coerceAtLeast(1f)
                                        (1f - (offset / captionFadePx)).coerceIn(0f, 1f)
                                    }
                                } else {
                                    if (lazyListState.firstVisibleItemIndex >= 2) 0f
                                    else if (totalScrollPx <= currentHeroPx) 1f
                                    else (1f - (totalScrollPx - currentHeroPx) / bigLogoFadeDistancePx).coerceIn(0f, 1f)
                                }
                            }
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .hazeSource(state = detailsHazeState)
                                    .liquidBackdropSource(detailsBackdropController, active = detailsBackdropController != null)
                                    .background(screenBg)
                            ) {
                                // Persistent pinned backdrop hero container layered behind LazyColumn
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(heroHeightState.value)
                                        .graphicsLayer {
                                            alpha = heroScrollAlpha
                                            val currentHeroPx = with(density) { heroHeightState.value.toPx() }
                                            val offset = if (lazyListState.firstVisibleItemIndex == 0) {
                                                lazyListState.firstVisibleItemScrollOffset.toFloat().coerceIn(0f, currentHeroPx)
                                            } else {
                                                currentHeroPx
                                            }
                                            translationY = -offset * 0.35f
                                        }
                                ) {
                                    DetailsBackdropHero(
                                        backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                                        posterUrl = if (isKeyArtStage) (detail.posterUrl ?: detail.backdropUrl) else null,
                                        showBackdropLayer = !isKeyArtStage || isKeyArtHeroExpandedForTrailer,
                                        logoUrl = detail.logoUrl,
                                        title = detail.title,
                                        titleForFallback = if (isKeyArtStage) null else detail.title,
                                        trailerUrl = detail.trailerUrl,
                                        canPlayTrailer = canPlayAmbientTrailer,
                                        isMuted = isAmbientMuted,
                                        onPlaybackActive = { isTrailerPlaybackActive = it },
                                        onPlaybackError = {
                                            hasTrailerFailed = true
                                            isTrailerPlaybackActive = false
                                        },
                                        mediaId = detail.id,
                                        onHeroClick = null,
                                        hasFailed = hasTrailerFailed,
                                        screenBg = screenBg,
                                        heroHeightOverride = heroHeightState.value,
                                        strongTopScrim = isKeyArtStage,
                                        captionOverlay = if (isKeyArtStage) {
                                            {
                                                Box(modifier = Modifier.graphicsLayer { alpha = bigLogoAlpha }) {
                                                    KeyArtStageHeroCaption(
                                                        detail = detail,
                                                        cleanTitle = sanitizeTitle(detail.title),
                                                        alphaProvider = { 1f }
                                                    )
                                                }
                                            }
                                        } else null
                                    )
                                }

                                LazyColumn(
                                    state = lazyListState,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    // 1. Pure Transparent Hero Spacer (identical across all 4 styles so artwork stays unobstructed & clean)
                                    item(key = "hero_spacer") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(heroHeightState.value)
                                                .then(
                                                    if (!detail.trailerUrl.isNullOrBlank() && !hasTrailerFailed) {
                                                        Modifier.clickable(
                                                            interactionSource = remember { MutableInteractionSource() },
                                                            indication = null
                                                        ) {
                                                            isBackdropTrailerEnabled = !isBackdropTrailerEnabled
                                                        }
                                                    } else Modifier
                                                )
                                        )
                                    }

                                // 2. Metadata & Actions Block
                                item(key = "meta_actions") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onGloballyPositioned { coordinates ->
                                                metaActionsHeightPx = coordinates.size.height.toFloat()
                                            }
                                            .background(screenBg)
                                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing12)
                                    ) {
                                        val handleDetailsDownload: () -> Unit = {
                                            episodeToDownload = if (isTv) {
                                                targetEpisodeForPlay ?: selectedSeason?.let { s ->
                                                    detail.episodes.firstOrNull { it.seasonNumber == s }
                                                } ?: detail.episodes.firstOrNull() ?: EpisodeItem(
                                                    id = "${detail.id}:1:1",
                                                    title = context.getString(R.string.details_episode_number, 1),
                                                    seasonNumber = 1,
                                                    episodeNumber = 1,
                                                    data = "${detail.id}:1:1"
                                                )
                                            } else null
                                            showDownloadSheet = true
                                        }
                                        val handleDetailsShare: () -> Unit = {
                                            val shareYear = if (detail.year != null && detail.year != 0) " (${detail.year})" else ""
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                setType("text/plain")
                                                putExtra(Intent.EXTRA_SUBJECT, detail.title)
                                                putExtra(
                                                    Intent.EXTRA_TEXT,
                                                    context.getString(R.string.details_share_text, detail.title, shareYear)
                                                )
                                            }
                                            context.startActivity(
                                                Intent.createChooser(
                                                    shareIntent,
                                                    context.getString(R.string.details_share_chooser, detail.title)
                                                )
                                            )
                                        }
                                        val handleDetailsTv: () -> Unit = {
                                            openPlayOnTv(
                                                detail,
                                                targetEpisodeForPlay,
                                                resumePlaybackForPlay,
                                                !isTv
                                            )
                                        }

                                        val resolvedDetailsActions = rememberResolvedDetailsActionState(
                                            detail = detail,
                                            targetEpisode = targetEpisodeForPlay,
                                            isInWatchlist = isWatchlist,
                                            watchlistStatus = watchlistStatus,
                                            downloads = downloads,
                                            onDownload = handleDetailsDownload,
                                            onShowMessage = { snackbarController.show(it) }
                                        )

                                        AnimatedContent(
                                            targetState = detailsLayoutStyle,
                                            transitionSpec = {
                                                if (reduceMotion) {
                                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                                } else {
                                                    fadeIn(tween(180, easing = Motion.EaseOutQuint)) togetherWith
                                                        fadeOut(tween(120, easing = Motion.DrawerCurve))
                                                }
                                            },
                                            label = "phoneDetailsLayoutPresetTransition"
                                        ) { activeStyle ->
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                if (activeStyle == MediaDetailsLayoutStyle.CLASSIC) {
                                                    DetailsTitleHeader(
                                                        title = detail.title,
                                                        logoUrl = detail.logoUrl,
                                                        alphaProvider = { bigLogoAlpha }
                                                    )

                                                    Spacer(modifier = Modifier.height(Dimens.spacing8))

                                                    DetailsMetaBlock(
                                                        detail = detail,
                                                        hazeState = detailsHazeState
                                                    )

                                                    Spacer(modifier = Modifier.height(Dimens.spacing16))

                                                    DetailsActionBlock(
                                                        detail = detail,
                                                        targetEpisode = targetEpisodeForPlay,
                                                        latestPlayback = resumePlaybackForPlay,
                                                        isInWatchlist = isWatchlist,
                                                        watchlistStatus = watchlistStatus,
                                                        isInPlaylist = isInPlaylist,
                                                        downloads = downloads,
                                                        hasStreamEngine = hasAnyStreamProviders,
                                                        onPlay = { handlePlayRequest(detail, targetEpisodeForPlay) },
                                                        onWatchlist = { showWatchlistSheet = true },
                                                        onDownload = handleDetailsDownload,
                                                        onShare = handleDetailsShare,
                                                        onTrailer = null,
                                                        onPlaylist = { showAddToPlaylistSheet = true },
                                                        onPlayOnTv = handleDetailsTv,
                                                        isTvConnected = isTvConnected,
                                                        hazeState = detailsHazeState,
                                                        onShowMessage = { snackbarController.show(it) }
                                                    )

                                                    Spacer(modifier = Modifier.height(Dimens.spacing16))

                                                    ExpandableOverview(overview = detail.synopsis)
                                                } else {
                                                    val actionState = remember(resumePlaybackForPlay, detail.type) {
                                                        PlaybackTargetHelper.resolveActionState(resumePlaybackForPlay, detail.type)
                                                    }
                                                    val resumeState = actionState as? PlaybackActionState.Resume
                                                    MediaDetailsPresetBlock(
                                                        style = activeStyle,
                                                        detail = detail,
                                                        cleanTitle = sanitizeTitle(detail.title),
                                                        primaryLabel = if (isLiveTv) {
                                                            stringResource(R.string.playback_watch_live)
                                                        } else {
                                                            actionState.localizedLabel()
                                                        },
                                                        resumeProgress = if (!isLiveTv) resumeState?.progress else null,
                                                        resumeMinutesLeft = if (!isLiveTv) resumeState?.minutesLeft else null,
                                                        isInWatchlist = isWatchlist,
                                                        isInPlaylist = isInPlaylist,
                                                        isTvConnected = isTvConnected,
                                                        hasStreamEngine = hasAnyStreamProviders,
                                                        onPlay = { handlePlayRequest(detail, targetEpisodeForPlay) },
                                                        onWatchlist = { showWatchlistSheet = true },
                                                        onPlaylist = { showAddToPlaylistSheet = true },
                                                        onDownload = resolvedDetailsActions.onDownloadClick,
                                                        onShare = handleDetailsShare,
                                                        onPlayOnTv = handleDetailsTv,
                                                        alphaProvider = { bigLogoAlpha },
                                                        downloadLabel = resolvedDetailsActions.downloadLabel,
                                                        downloadIcon = resolvedDetailsActions.downloadIcon,
                                                        isDownloadActive = resolvedDetailsActions.isDownloading ||
                                                            resolvedDetailsActions.isPaused ||
                                                            resolvedDetailsActions.isDownloaded,
                                                        watchlistLabel = resolvedDetailsActions.watchlistLabel
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // 3. Consistent TV Episode Shelf (inline for every season length; See All opens full glass sheet)
                                if (isTv) {
                                    item(key = "episodes_shelf") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(screenBg)
                                                .padding(top = Dimens.spacing8, bottom = Dimens.spacing20)
                                        ) {
                                            EpisodeShelfSection(
                                                state = EpisodeShelfState(
                                                    detail = detail,
                                                    selectedSeason = selectedSeason ?: 1,
                                                    seasonEpisodes = lazySeasonEpisodes,
                                                    targetEpisodeId = targetEpisodeForPlay?.id,
                                                    episodePlaybackMap = episodePlaybackMap,
                                                    episodeDownloadMap = episodeDownloadMap,
                                                    episodeLayoutStyle = episodeLayoutStyle,
                                                    selectedChunkIndex = safeChunkIndex,
                                                    chunkSize = chunkSize,
                                                    isTvConnected = isTvConnected,
                                                    connectedTvName = connectedTv?.name
                                                ),
                                                callbacks = EpisodeShelfCallbacks(
                                                    onSelectChunk = { selectedChunkIndex = it },
                                                    onToggleEpisodeLayout = {
                                                        val next = if (episodeLayoutStyle == EpisodeLayoutStyle.HORIZONTAL) {
                                                            EpisodeLayoutStyle.VERTICAL
                                                        } else {
                                                            EpisodeLayoutStyle.HORIZONTAL
                                                        }
                                                        coroutineScope.launch { prefsRepo.setEpisodeLayoutStyle(next) }
                                                    },
                                                    onSelectSeason = { showSeasonSheet = true },
                                                    onOpenBatchDownload = { showBatchDownloadSheet = true },
                                                    onPlayEpisode = { ep -> handlePlayRequest(detail, ep) },
                                                    onDownloadEpisode = { ep ->
                                                        episodeToDownload = ep
                                                        showDownloadSheet = true
                                                    },
                                                    onToggleWatched = { ep -> viewModel.toggleEpisodeWatched(detail, ep) },
                                                    onAddToPlaylistEpisode = { selectedEpisodeForPlaylist = it },
                                                    onPlayOnTvEpisode = { ep ->
                                                        openPlayOnTv(
                                                            detail,
                                                            ep,
                                                            episodePlaybackMap[ep.seasonNumber to ep.episodeNumber],
                                                            true
                                                        )
                                                    },
                                                    onShowMessage = { snackbarController.show(it) }
                                                )
                                            )
                                        }
                                    }
                                }

                                // 4. Trailers Rail
                                if (trailers.isNotEmpty()) {
                                    item(key = "trailers_rail") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(screenBg)
                                                .padding(bottom = Dimens.spacing20)
                                        ) {
                                            TrailersRail(
                                                trailers = trailers,
                                                fallbackThumbUrl = detail.backdropUrl ?: detail.posterUrl,
                                                onTrailerClick = { trailer ->
                                                    if (com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(
                                                            com.kuneplay.app.data.auth.ProtectedAction.PLAY_TRAILER
                                                        )
                                                    ) {
                                                        activeTrailer = trailer
                                                        showTrailerDialog = true
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }

                                // 5. Cast Gallery
                                if (castMembers.isNotEmpty()) {
                                    item(key = "cast_rail") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(screenBg)
                                                .padding(bottom = Dimens.spacing20)
                                        ) {
                                            CastGallerySection(
                                                castMembers = castMembers,
                                                onCastClick = { viewModel.openCastMember(it) }
                                            )
                                        }
                                    }
                                }

                                // 6. Preset-Tailored Information Section
                                item(key = "information_section") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(screenBg)
                                            .padding(bottom = Dimens.spacing20)
                                    ) {
                                        AnimatedContent(
                                            targetState = detailsLayoutStyle,
                                            transitionSpec = {
                                                if (reduceMotion) {
                                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                                } else {
                                                    fadeIn(tween(180, easing = Motion.EaseOutQuint)) togetherWith
                                                        fadeOut(tween(120, easing = Motion.DrawerCurve))
                                                }
                                            },
                                            label = "phoneInfoPresetTransition"
                                        ) { activeStyle ->
                                            RedesignedInformationSection(
                                                detail = detail,
                                                hazeState = null,
                                                style = activeStyle,
                                                branding = providerBranding
                                            )
                                        }
                                    }
                                }

                                // 7. More Like This (2:3 PosterCard rail + AI Similar card)
                                item(key = "more_like_this") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(screenBg)
                                    ) {
                                        MoreLikeThisSection(
                                            detail = detail,
                                            recommendations = detail.recommendations,
                                            onNavigateToMedia = onNavigateToMedia?.let { nav -> { item -> safeNavigate { nav(item) } } },
                                            onAddToPlaylistMedia = { selectedRelatedMediaForPlaylist = it },
                                            onOpenRecommender = onOpenRecommender
                                        )
                                    }
                                }

                                // Bottom spacer
                                item(key = "bottom_spacer") {
                                    Spacer(modifier = Modifier.fillMaxWidth().height(80.dp).background(screenBg))
                                }
                            }
                        }

                            // Compact Top Bar matching Home Header frosted/liquid tokens & continuous scroll coupling
                            if (isCompactTopBarVisible) {
                                val currentCompactAlpha by rememberUpdatedState(compactBarAlpha)
                                EuthopiarStickyHeaderBar(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .zIndex(15f)
                                        .pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    if (currentCompactAlpha > 0.05f) {
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                }
                                            }
                                        },
                                    visible = true,
                                    glassFraction = { compactBarAlpha },
                                    hazeState = detailsHazeState,
                                    liquidBackdropController = detailsBackdropController,
                                    showArtworkScrim = false,
                                    horizontalBasePadding = Dimens.spacing16,
                                    includeRailClearance = false
                                ) {
                                    val targetTitleEndPad = when {
                                        isQuickSearchExpanded -> 172.dp
                                        depth >= 3 && onCloseToRoot != null -> 104.dp
                                        else -> 56.dp
                                    }
                                    val animatedTitleEndPad by animateDpAsState(
                                        targetValue = targetTitleEndPad,
                                        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.90f, stiffness = 300f),
                                        label = "compactTitleEndPad"
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(end = animatedTitleEndPad),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // Title logo art docked left so top-right Back/Search orb has clean room
                                        var isCompactLogoFailed by remember(detail.logoUrl) { mutableStateOf(false) }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .graphicsLayer { alpha = compactBarAlpha }
                                        ) {
                                            val compactLogoRequest = rememberSharedClearLogoRequest(detail.logoUrl, crossfadeMs = 200)
                                            if (compactLogoRequest != null && !isCompactLogoFailed) {
                                                AsyncImage(
                                                    model = compactLogoRequest,
                                                    contentDescription = detail.title,
                                                    onError = { isCompactLogoFailed = true },
                                                    modifier = Modifier
                                                        .height(28.dp)
                                                        .widthIn(max = 180.dp),
                                                    contentScale = ContentScale.Fit,
                                                    alignment = Alignment.CenterStart
                                                )
                                            } else {
                                                Text(
                                                    text = sanitizeTitle(detail.title),
                                                    style = TextStyle(
                                                        fontFamily = AppFontFamily,
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        letterSpacing = (-0.2).sp,
                                                        color = Color.White
                                                    ),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Top-Left Ambient Trailer Mute Orb (mirrors Back orb tokens & motion)
                            val dockedTopOffsetPx = with(density) {
                                ((barContentHeight - Dimens.minTouchTarget).value * 0.5f).coerceAtLeast(0f).dp.toPx()
                            }
                            val floatLiftPx = with(density) { 4.dp.toPx() }
                            AnimatedVisibility(
                                visible = !hasTrailerFailed && isBackdropTrailerEnabled && isTrailerPlaybackActive && isAtTop && isHeroMostlyVisible && !isScrolled,
                                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) + scaleIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint), initialScale = 0.90f),
                                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve)) + scaleOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve), targetScale = 0.90f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .statusBarsPadding()
                                    .graphicsLayer {
                                        val bp = backProgress
                                        translationY = dockedTopOffsetPx + floatLiftPx * (1f - bp)
                                    }
                                    .adaptiveHorizontalSafePadding(baseStart = 16.dp, includeRailClearance = false)
                                    .zIndex(24f)
                            ) {
                                LiquidMuteOrb(
                                    isMuted = isAmbientMuted,
                                    onToggle = { isAmbientMuted = !isAmbientMuted },
                                    hazeState = detailsHazeState,
                                    isOverArtwork = !isScrolled,
                                    scrollDockFraction = topBarProgress
                                )
                            }

                            // Top-Right Persistent Back Orb -> Hold 0.32s Morphs to 4x (160dp) Liquid Search Pill
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .statusBarsPadding()
                                    .graphicsLayer {
                                        val bp = backProgress
                                        val s = 1f - (0.06f * bp)
                                        translationY = dockedTopOffsetPx + floatLiftPx * (1f - bp)
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .adaptiveHorizontalSafePadding(baseEnd = 16.dp, includeRailClearance = false)
                                    .zIndex(25f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AnimatedVisibility(
                                    visible = depth >= 3 && onCloseToRoot != null && !isQuickSearchExpanded,
                                    enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) + scaleIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint), initialScale = 0.90f),
                                    exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve)) + scaleOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve), targetScale = 0.90f)
                                ) {
                                    if (onCloseToRoot != null) {
                                        MediaDetailsGlassIconButton(
                                            icon = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.details_close_to_root_desc),
                                            onClick = { safeNavigate { onCloseToRoot() } },
                                            size = 40.dp,
                                            radius = 20.dp,
                                            iconSize = 18.dp,
                                            hazeState = detailsHazeState,
                                            isOverArtwork = !isScrolled,
                                            scrollDockFraction = topBarProgress
                                        )
                                    }
                                }
                                MediaDetailsBackSearchOrb(
                                    onBack = { safeNavigate(onBack) },
                                    onSearchSubmit = { q ->
                                        onNavigateToSearch?.invoke(q)
                                    },
                                    onExpandedChanged = { expanded ->
                                        isQuickSearchExpanded = expanded
                                    },
                                    hazeState = detailsHazeState,
                                    isOverArtwork = !isScrolled,
                                    scrollDockFraction = topBarProgress
                                )
                            }
                        }
                    }
                }
            }
        }

        val successDetail = (uiState as? MediaDetailsUiState.Success)?.detail

        if (showNoPluginsDialog) {
            NoStreamingEngineDialog(
                onDismiss = { showNoPluginsDialog = false },
                onNavigateToPlugins = {
                    showNoPluginsDialog = false
                    onNavigateToPluginManager?.invoke()
                },
                hazeState = detailsHazeState
            )
        }

        // Season Selector Sheet (Frosted Glass, Fix 2)
        if (showSeasonSheet && successDetail != null) {
            val detail = successDetail
            val availableSeasons = remember(detail.episodes) {
                detail.episodes.map { it.seasonNumber }.distinct().sorted()
            }
            Box(modifier = Modifier.fillMaxSize().zIndex(40f)) {
                SeasonSheet(
                    seriesTitle = detail.title,
                    availableSeasons = availableSeasons,
                    selectedSeason = selectedSeason ?: availableSeasons.firstOrNull() ?: 1,
                    episodes = detail.episodes,
                    onSelectSeason = { seasonNum ->
                        viewModel.selectSeason(seasonNum)
                    },
                    onDismiss = {
                        showSeasonSheet = false
                    },
                    hazeState = detailsHazeState
                )
            }
        }

        // Download Quality Bottom Sheet
        if (showDownloadSheet && successDetail != null) {
            val detail = successDetail
            DownloadQualitySheet(
                detail = detail,
                episode = episodeToDownload,
                provider = provider,
                onDismiss = {
                    showDownloadSheet = false
                    episodeToDownload = null
                },
                onDownloadStarted = { msg -> snackbarController.show(msg) }
            )
        }

        // Series Multi-Episode Batch Download Sheet
        if (showBatchDownloadSheet && successDetail != null) {
            val detail = successDetail
            MultiEpisodeDownloadSheet(
                detail = detail,
                initialSeason = selectedSeason ?: 1,
                episodePlaybackMap = episodePlaybackMap,
                downloads = downloads,
                batchState = batchDownloadState,
                onStartBatchDownload = { selectedEpisodes, preferredQuality, preferSameProvider ->
                    viewModel.startBatchEpisodeDownload(
                        detail = detail,
                        episodes = selectedEpisodes,
                        preferredQuality = preferredQuality,
                        preferSameProvider = preferSameProvider
                    )
                },
                onCancelBatchDownload = { viewModel.cancelBatchEpisodeDownload() },
                onDismiss = { showBatchDownloadSheet = false },
                hazeState = detailsHazeState
            )
        }

        // Watchlist Category Bottom Sheet
        if (showWatchlistSheet && successDetail != null) {
            val detail = successDetail
            val isTv = detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME
            val currentEp = if (isTv) {
                selectedSeason?.let { s ->
                    detail.episodes.firstOrNull { it.seasonNumber == s }
                } ?: detail.episodes.firstOrNull()
            } else null

            MediaDetailsActionSheet(
                mediaId = detail.id,
                title = detail.title,
                posterUrl = detail.posterUrl ?: detail.backdropUrl,
                backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                isTvSeries = isTv,
                year = detail.year,
                provider = provider,
                seasonNumber = currentEp?.seasonNumber,
                episodeNumber = currentEp?.episodeNumber,
                episodeTitle = currentEp?.title,
                episodeData = currentEp?.data,
                initialScreen = SheetScreen.WATCHLIST_CATEGORY,
                watchlistStatus = watchlistStatus,
                hazeState = detailsHazeState,
                onSelectWatchlistCategory = { statusKey, label ->
                    val isMove = !watchlistStatus.isNullOrBlank() && watchlistStatus != statusKey
                    val toastMsg = if (isMove) {
                        context.getString(R.string.home_moved_to_status, label)
                    } else {
                        context.getString(R.string.home_added_to_status, label)
                    }
                    viewModel.setWatchlistCategory(statusKey) { err -> snackbarController.show(err) }
                    snackbarController.show(toastMsg)
                },
                onRemoveFromWatchlist = {
                    val previousStatus = watchlistStatus ?: "TO_BE_WATCHED"
                    viewModel.setWatchlistCategory("REMOVE") { err -> snackbarController.show(err) }
                    snackbarController.show(
                        message = context.getString(R.string.home_removed_from_watchlist),
                        actionLabel = context.getString(R.string.action_undo),
                        durationMillis = 4000L
                    ) {
                        viewModel.setWatchlistCategory(previousStatus) { err -> snackbarController.show(err) }
                    }
                },
                onPlaylistAction = { msg -> snackbarController.show(msg) },
                onDismiss = { showWatchlistSheet = false }
            )
        }

        // Euthopiar TV Companion Sheet
        if (showTvCompanionSheet) {
            com.kuneplay.app.ui.tv.TvCompanionSheet(
                pendingHandoff = pendingTvHandoff,
                availableEpisodes = successDetail?.episodes.orEmpty(),
                episodePlaybackMap = episodePlaybackMap,
                onHandoffSent = { pendingTvHandoff = null },
                onDismiss = { showTvCompanionSheet = false }
            )
        }

        // Playlist Bottom Sheet
        if (showAddToPlaylistSheet && successDetail != null) {
            val detail = successDetail
            val isTv = detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME
            val currentEp = if (isTv) {
                selectedSeason?.let { s ->
                    detail.episodes.firstOrNull { it.seasonNumber == s }
                } ?: detail.episodes.firstOrNull()
            } else null

            AddToPlaylistSheet(
                mediaId = detail.id,
                title = detail.title,
                posterUrl = detail.posterUrl ?: detail.backdropUrl,
                backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                isTvSeries = isTv,
                year = detail.year,
                provider = provider,
                seasonNumber = currentEp?.seasonNumber,
                episodeNumber = currentEp?.episodeNumber,
                episodeTitle = currentEp?.title,
                episodeData = currentEp?.data,
                hazeState = detailsHazeState,
                onDismiss = { showAddToPlaylistSheet = false },
                onPlaylistAction = { msg -> snackbarController.show(msg) }
            )
        }

        if (selectedEpisodeForPlaylist != null && successDetail != null) {
            val ep = selectedEpisodeForPlaylist!!
            val detail = successDetail
            AddToPlaylistSheet(
                mediaId = detail.id,
                title = detail.title,
                posterUrl = detail.posterUrl ?: detail.backdropUrl,
                backdropUrl = detail.backdropUrl ?: detail.posterUrl,
                isTvSeries = true,
                year = detail.year,
                provider = provider,
                seasonNumber = ep.seasonNumber,
                episodeNumber = ep.episodeNumber,
                episodeTitle = ep.title,
                episodeData = ep.data ?: "${detail.id}:${ep.seasonNumber}:${ep.episodeNumber}",
                hazeState = detailsHazeState,
                onDismiss = { selectedEpisodeForPlaylist = null },
                onPlaylistAction = { msg -> snackbarController.show(msg) }
            )
        }

        if (selectedRelatedMediaForPlaylist != null) {
            val related = selectedRelatedMediaForPlaylist!!
            AddToPlaylistSheet(
                mediaId = related.id,
                title = related.title,
                posterUrl = related.posterUrl ?: related.backdropUrl,
                backdropUrl = related.backdropUrl ?: related.posterUrl,
                isTvSeries = related.type == MediaType.TV_SERIES,
                year = related.year,
                provider = related.provider,
                hazeState = detailsHazeState,
                onDismiss = { selectedRelatedMediaForPlaylist = null },
                onPlaylistAction = { msg -> snackbarController.show(msg) }
            )
        }

        // Cast Member Frosted Glass Dialog
        CastMemberDialog(
            state = castDialogState,
            hazeState = detailsHazeState,
            onDismiss = { viewModel.dismissCastDialog() },
            onRetry = { viewModel.retryCastMember() },
            onSelectTitle = { item ->
                onNavigateToMedia?.let { nav -> safeNavigate { nav(item) } }
            }
        )

        // Full Trailer Interactive In-Window Overlay
        AnimatedVisibility(
            visible = showTrailerDialog && successDetail != null,
            enter = if (rootReduceMotion) {
                fadeIn(snap())
            } else {
                fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                    scaleIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint), initialScale = 0.96f)
            },
            exit = if (rootReduceMotion) {
                fadeOut(snap())
            } else {
                fadeOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve)) +
                    scaleOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve), targetScale = 0.96f)
            },
            modifier = Modifier.zIndex(100f)
        ) {
            val trailerDetail = successDetail
            val tUrl = activeTrailer?.url ?: trailerDetail?.trailerUrl
            val tThumb = activeTrailer?.thumbnailUrl ?: trailerDetail?.backdropUrl ?: trailerDetail?.posterUrl
            val tDisplayTitle = activeTrailer?.title?.takeIf { it.isNotBlank() } ?: trailerDetail?.title.orEmpty()
            if (trailerDetail != null && !tUrl.isNullOrBlank()) {
                val context = LocalContext.current
                val configuration = LocalConfiguration.current
                val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                val activity = remember(context) {
                    var c: Context? = context
                    while (c is ContextWrapper) {
                        if (c is Activity) break
                        c = c.baseContext
                    }
                    c as? Activity
                }

                var isForcedLandscape by remember { mutableStateOf(false) }
                var isChromeVisible by remember { mutableStateOf(true) }
                val dragOffsetAnim = remember { Animatable(0f) }
                val dragOffsetRef = remember { FloatArray(1) }
                val overlayScope = rememberCoroutineScope()

                fun closeTrailerOverlay() {
                    // Keep activeTrailer and requestedOrientation intact during exit fade
                    showTrailerDialog = false
                }

                DisposableEffect(Unit) {
                    isTrailerOverlayMounted = true
                    onDispose {
                        isTrailerOverlayMounted = false
                        if (isForcedLandscape) {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        }
                    }
                }

                BackHandler { closeTrailerOverlay() }

                val uiBlurEnabled = LocalUiBlurEnabled.current
                val isLiquidTrailer = LocalGlassStyle.current == GlassStyle.LIQUID
                val canBlurTrailer = uiBlurEnabled &&
                    !context.isLowEndHardware() &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                val trailerBackdropColor = if (isAmoled) Color.Black else EuthopiarColors.Background

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .draggable(
                            orientation = Orientation.Vertical,
                            state = rememberDraggableState { delta ->
                                val cur = dragOffsetRef[0]
                                val next = (cur + if (cur + delta < 0f) delta * 0.18f else delta).coerceAtLeast(-24f)
                                dragOffsetRef[0] = next
                                overlayScope.launch { dragOffsetAnim.snapTo(next) }
                            },
                            onDragStarted = {
                                dragOffsetRef[0] = dragOffsetAnim.value
                                overlayScope.launch { dragOffsetAnim.stop() }
                            },
                            onDragStopped = { velocity ->
                                val cur = dragOffsetRef[0]
                                val projected = cur + velocity * 0.15f
                                if (cur > 140f || (cur > 28f && velocity > 900f) || projected > 240f) {
                                    closeTrailerOverlay()
                                } else {
                                    overlayScope.launch {
                                        dragOffsetAnim.animateTo(
                                            targetValue = 0f,
                                            initialVelocity = velocity,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioLowBouncy,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        ) {
                                            dragOffsetRef[0] = value
                                        }
                                    }
                                }
                            }
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { closeTrailerOverlay() }
                        )
                ) {
                    // Constant Haze/fallback backdrop dimmed via GPU graphicsLayer alpha outside hazeEffect
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                val progress = (dragOffsetAnim.value / 600f).coerceIn(0f, 1f)
                                alpha = 1f - progress * 0.4f
                            }
                            .then(
                                if (canBlurTrailer) {
                                    Modifier.hazeEffect(state = detailsHazeState) {
                                        backgroundColor = trailerBackdropColor
                                        blurRadius = if (isLiquidTrailer) {
                                            EuthopiarLiquidGlassTokens.OverlayCrystalBlurRadius
                                        } else {
                                            EuthopiarGlassTokens.AppleFrostBlurRadius
                                        }
                                        tints = if (isLiquidTrailer) {
                                            EuthopiarLiquidGlassTokens.crystalHazeTints(
                                                isAmoled = isAmoled,
                                                variant = LiquidGlassVariant.DARK_CRYSTAL
                                            )
                                        } else {
                                            EuthopiarGlassTokens.appleDarkTints(
                                                material = EuthopiarGlassTokens.AppleHazeMaterial.THICK,
                                                isAmoled = isAmoled,
                                                customFill = trailerBackdropColor.copy(alpha = 0.84f)
                                            )
                                        }
                                        noiseFactor = if (isLiquidTrailer) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                                        fallbackTint = HazeTint(EuthopiarGlassTokens.fallbackFill(isAmoled))
                                    }
                                } else {
                                    Modifier.background(trailerBackdropColor.copy(alpha = 0.94f))
                                }
                            )
                    )
                    // Floating 16:9 Cinema Frame
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = if (isLandscape) {
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val offset = dragOffsetAnim.value
                                        val progress = (offset / 600f).coerceIn(0f, 1f)
                                        val cardScale = 1f - (progress * 0.06f)
                                        translationY = offset
                                        scaleX = cardScale
                                        scaleY = cardScale
                                    }
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .aspectRatio(16f / 9f)
                                    .graphicsLayer {
                                        val offset = dragOffsetAnim.value
                                        val progress = (offset / 600f).coerceIn(0f, 1f)
                                        val cardScale = 1f - (progress * 0.06f)
                                        translationY = offset
                                        scaleX = cardScale
                                        scaleY = cardScale
                                    }
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { /* prevent backdrop dismissal when clicking video frame */ }
                            )
                        ) {
                            TrailerPlayerSurface(
                                trailerUrl = tUrl,
                                startMuted = false,
                                autoPlay = true,
                                posterUrl = tThumb,
                                showBuiltInTopChrome = false,
                                isFullscreen = isLandscape || isForcedLandscape,
                                onToggleFullscreen = {
                                    val target = if (isLandscape || isForcedLandscape) {
                                        isForcedLandscape = false
                                        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                    } else {
                                        isForcedLandscape = true
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    }
                                    activity?.requestedOrientation = target
                                },
                                onControlsVisibilityChanged = { visible -> isChromeVisible = visible },
                                onPlaybackFailure = {
                                    snackbarController.show(context.getString(R.string.details_trailer_unavailable))
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    // Auto-Hiding Frosted Glass Top Bar
                    AnimatedVisibility(
                        visible = isChromeVisible,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(220)),
                        modifier = Modifier.align(Alignment.TopCenter)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .adaptiveHorizontalSafePadding(baseStart = 16.dp, baseEnd = 16.dp, includeRailClearance = false)
                                .padding(vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left Side (Logo or Clean Title)
                            var isTrailerLogoFailed by remember(trailerDetail.logoUrl) { mutableStateOf(false) }
                            val trailerHeaderLogoRequest = rememberSharedClearLogoRequest(trailerDetail.logoUrl, crossfadeMs = 200)
                            if (activeTrailer == null && trailerHeaderLogoRequest != null && !isTrailerLogoFailed) {
                                AsyncImage(
                                    model = trailerHeaderLogoRequest,
                                    contentDescription = trailerDetail.title,
                                    onError = { isTrailerLogoFailed = true },
                                    modifier = Modifier
                                        .heightIn(max = 32.dp)
                                        .widthIn(max = 180.dp),
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.CenterStart
                                )
                            } else {
                                Text(
                                    text = sanitizeTitle(tDisplayTitle),
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = (-0.2).sp,
                                        color = Color.White
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            // Right Side (Glass Action Buttons, Arrangement.spacedBy(10.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MediaDetailsGlassIconButton(
                                    icon = Icons.Outlined.OpenInNew,
                                    contentDescription = stringResource(R.string.details_open_trailer_external_desc),
                                    onClick = {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(tUrl)))
                                        } catch (_: Exception) {}
                                    },
                                    size = 40.dp,
                                    radius = 12.dp,
                                    iconSize = 18.dp,
                                    hazeState = detailsHazeState,
                                    isOverArtwork = true
                                )
                                MediaDetailsGlassIconButton(
                                    icon = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.details_close_trailer_desc),
                                    onClick = { closeTrailerOverlay() },
                                    size = 40.dp,
                                    radius = 12.dp,
                                    iconSize = 18.dp,
                                    hazeState = detailsHazeState,
                                    isOverArtwork = true
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
}


/**
 * Small frosted glass mute/unmute button for the ambient backdrop trailer.
 */
@Composable
fun FrostedMuteButton(
    isMuted: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    val isAmoled = LocalAmoledMode.current
    val muteLabel = stringResource(
        if (isMuted) R.string.details_unmute_trailer_desc else R.string.details_mute_trailer_desc
    )
    Box(
        modifier = modifier
            .sizeIn(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .pressable(
                role = Role.Button,
                onClickLabel = muteLabel,
                debounceIntervalMs = 0L,
                onClick = onToggle
            )
            .tvFocusable(shape = ShapeFull),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .adaptiveGlassSurface(
                    shape = ShapeFull,
                    cornerRadius = 18.dp,
                    hazeState = hazeState,
                    appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                    isAmoled = isAmoled
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMuted) LucideIcons.VolumeMute else LucideIcons.VolumeUp,
                contentDescription = muteLabel,
                tint = TextPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Glass surface modifier matching Fix 3:
 * - Small controls: translucent fill (white ~7%), backdrop blur ~18px, 0.5px hairline border (white ~16%).
 * - Over hero artwork: backdrop blur 16-20px, black ~36% luminance anchor + white ~6%, 1dp hairline with vertical gradient (white 32% top, 10% 1/3, 6% 2/3, 16% bottom).
 * - On plain black page: very subtle faint surface (white ~7%) with 0.5px hairline.
 */
@Composable
fun Modifier.mediaDetailsGlassSurface(
    shape: Shape = ShapeM,
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = false,
    alphaFill: Float = 0.07f
): Modifier {
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val canBlur = uiBlurEnabled &&
        !context.isLowEndHardware() &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        isOverArtwork &&
        hazeState != null

    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID

    return this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.CrystalBlurRadius
                    } else {
                        EuthopiarGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.crystalHazeTints(
                            isAmoled = isAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL
                        )
                    } else {
                        EuthopiarGlassTokens.appleDarkTints(
                            material = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                            isAmoled = isAmoled
                        )
                    }
                    noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                    fallbackTint = HazeTint(EuthopiarGlassTokens.fallbackFill(isAmoled))
                }
            } else {
                Modifier.background(
                    when {
                        isOverArtwork && isAmoled -> EuthopiarColors.GlassFallbackAmoled
                        isOverArtwork -> Color(0xFF0B0D13).copy(alpha = 0.56f)
                        isLiquidGlass && isAmoled -> EuthopiarLiquidGlassTokens.GlazeAmoled.copy(alpha = 0.44f)
                        isLiquidGlass -> EuthopiarLiquidGlassTokens.GlazeDark.copy(alpha = 0.38f)
                        isAmoled -> EuthopiarColors.SurfaceLow.copy(alpha = (alphaFill + 0.04f).coerceAtMost(0.9f))
                        else -> Color.White.copy(alpha = alphaFill)
                    },
                    shape
                )
            }
        )
        .then(
            if (isLiquidGlass) {
                Modifier.liquidGlassButtonEdgeOverlay(shape = shape, isAmoled = isAmoled)
            } else {
                Modifier.appleFrostedEdgeIllumination(
                    shape = shape,
                    isAmoled = isAmoled,
                    borderWidth = if (isOverArtwork) 0.85.dp else EuthopiarGlassTokens.HairlineWidth,
                    borderColorOverride = if (isOverArtwork) null else EuthopiarGlassTokens.HairlineBorder,
                    showBodySheen = canBlur,
                    showInnerTopGlow = canBlur && isOverArtwork
                )
            }
        )
}

/**
 * Monochromatic Glass Chip (Fix 4):
 * 24dp tall, 8dp radius (not fully rounded), 8dp horizontal padding, 12sp medium white text.
 * No yellow badge, no red tomato, no logos, no colors.
 */
@Composable
fun MediaDetailsGlassChip(
    text: String,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    Box(
        modifier = modifier
            .height(24.dp)
            .mediaDetailsGlassSurface(
                shape = ShapeS,
                hazeState = hazeState,
                alphaFill = 0.07f
            )
            .padding(horizontal = Dimens.spacing8),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp,
                color = TextPrimary
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Header circle Back / Close button aligned to Home Header glass tokens.
 */
@Composable
fun MediaDetailsGlassIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    radius: Dp = 20.dp,
    iconSize: Dp = 20.dp,
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = false,
    scrollDockFraction: Float? = null
) {
    val reduceMotion = LocalReduceMotion.current
    HeaderGlassActionButton(
        onClickLabel = contentDescription.orEmpty(),
        onClick = onClick,
        modifier = modifier,
        floatingOverArtwork = isOverArtwork,
        hazeState = hazeState,
        reduceMotion = reduceMotion,
        size = size,
        cornerRadius = radius,
        scrollDockFraction = scrollDockFraction
    ) { pressProgress ->
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = 0.96f),
            modifier = Modifier
                .size(iconSize)
                .liquidButtonIconMotion(
                    pressProgress = pressProgress,
                    nudgeX = if (icon == Icons.AutoMirrored.Filled.ArrowBack) (-2).dp else 0.dp,
                    scaleBoost = 0.16f,
                    reduceMotion = reduceMotion
                )
        )
    }
}

/**
 * 16:9 Backdrop Hero with clean bottom dissolve and ambient trailer player.
 * Dark bottom fade and dark HUD scrim are drawn INSIDE the layer the glass blurs (Fix 3).
 */
@Composable
private fun DetailsBackdropHero(
    backdropUrl: String?,
    logoUrl: String?,
    title: String,
    trailerUrl: String? = null,
    canPlayTrailer: Boolean = false,
    isMuted: Boolean = true,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    mediaId: String? = null,
    onHeroClick: (() -> Unit)? = null,
    showMuteButton: Boolean = false,
    onToggleMute: () -> Unit = {},
    hasFailed: Boolean = false,
    screenBg: Color = Color.Black,
    heroHeightOverride: Dp? = null,
    strongTopScrim: Boolean = false,
    captionOverlay: (@Composable () -> Unit)? = null,
    posterUrl: String? = null,
    showBackdropLayer: Boolean = true,
    titleForFallback: String? = title,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val windowDimensions = LocalWindowDimensions.current
    val reduceMotion = LocalReduceMotion.current
    val heroHeight = heroHeightOverride ?: if (windowDimensions.isCompactHeight) {
        (configuration.screenHeightDp * 0.45f).coerceIn(150f, 200f).dp
    } else {
        (configuration.screenHeightDp * 0.38f).coerceIn(240f, 340f).dp
    }

    val baseArtworkUrl = posterUrl?.takeIf { it.isNotBlank() } ?: backdropUrl?.takeIf { it.isNotBlank() }
    val overlayBackdropUrl = backdropUrl?.takeIf { it.isNotBlank() && it != baseArtworkUrl }
    var isOverlayBackdropLoaded by remember(overlayBackdropUrl) { mutableStateOf(false) }
    val backdropLayerAlpha by animateFloatAsState(
        targetValue = if (showBackdropLayer && overlayBackdropUrl != null && isOverlayBackdropLoaded) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 500, easing = Motion.EaseOutQuint),
        label = "heroBackdropLayerAlpha"
    )

    val heroArtworkHazeState = remember { HazeState() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
            .background(screenBg)
            .then(
                if (onHeroClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onHeroClick() }
                } else Modifier
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (showMuteButton) Modifier.hazeSource(state = heroArtworkHazeState) else Modifier)
        ) {
            // Base artwork stays mounted underneath (poster for Key Art, backdrop otherwise)
            if (baseArtworkUrl != null) {
                if (titleForFallback == null) {
                    val baseRequest = remember(baseArtworkUrl, context) {
                        ImageRequest.Builder(context)
                            .data(baseArtworkUrl)
                            .crossfade(220)
                            .build()
                    }
                    AsyncImage(
                        model = baseRequest,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AppAsyncImage(
                        model = baseArtworkUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        titleForFallback = titleForFallback,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (!titleForFallback.isNullOrBlank()) {
                AppAsyncImage(
                    model = null,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    titleForFallback = titleForFallback,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Independent landscape backdrop layer crossfades smoothly without SurfaceLow flash
            if (overlayBackdropUrl != null) {
                val overlayRequest = remember(overlayBackdropUrl, context) {
                    ImageRequest.Builder(context)
                        .data(overlayBackdropUrl)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = overlayRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { isOverlayBackdropLoaded = true },
                    onError = { isOverlayBackdropLoaded = false },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = backdropLayerAlpha }
                )
            }

            // Ambient Backdrop Trailer Player
            if (!trailerUrl.isNullOrBlank() && !hasFailed) {
                AmbientBackdropPlayer(
                    trailerUrl = trailerUrl,
                    canPlay = canPlayTrailer,
                    isMuted = isMuted,
                    onPlaybackActive = onPlaybackActive,
                    onPlaybackError = onPlaybackError,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // dp-based gradient dissolve into screenBg so video window stays clear at every hero height
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val h = size.height.coerceAtLeast(1f)
                        val isKeyArtPosterVisible = !posterUrl.isNullOrBlank() && !showBackdropLayer
                        val topEnd = ((if (strongTopScrim) 76.dp else 60.dp).toPx() / h).coerceIn(0f, 0.45f)
                        val bottomStart = (1f - (if (isKeyArtPosterVisible) 96.dp else if (captionOverlay != null) 116.dp else 108.dp).toPx() / h).coerceIn(topEnd, 1f)
                        val bottomMid = (1f - (if (isKeyArtPosterVisible) 44.dp else 58.dp).toPx() / h).coerceIn(bottomStart, 1f)
                        val bottomLow = (1f - (if (isKeyArtPosterVisible) 18.dp else 24.dp).toPx() / h).coerceIn(bottomMid, 1f)
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Black.copy(alpha = if (strongTopScrim) 0.62f else 0.46f),
                                    topEnd to Color.Transparent,
                                    bottomStart to Color.Transparent,
                                    bottomMid to screenBg.copy(alpha = if (isKeyArtPosterVisible) 0.48f else 0.58f),
                                    bottomLow to screenBg.copy(alpha = if (isKeyArtPosterVisible) 0.84f else 0.88f),
                                    1.0f to screenBg
                                )
                            )
                        )
                    }
            )
        }

        if (captionOverlay != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing16, vertical = 12.dp)
            ) {
                captionOverlay()
            }
        }

        // Frosted / Liquid Mute Button overlay (TopEnd when captionOverlay is present so they never overlap)
        AnimatedVisibility(
            visible = showMuteButton,
            enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) + scaleIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint), initialScale = 0.90f),
            exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve)) + scaleOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve), targetScale = 0.90f),
            modifier = if (captionOverlay != null) {
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = Dimens.spacing8, end = Dimens.spacing8)
            } else {
                Modifier
                    .align(Alignment.BottomEnd)
                    .adaptiveHorizontalSafePadding(baseEnd = Dimens.spacing16, includeRailClearance = false)
                    .padding(bottom = Dimens.spacing16)
            }
        ) {
            FrostedMuteButton(
                isMuted = isMuted,
                onToggle = onToggleMute,
                hazeState = heroArtworkHazeState
            )
        }
    }
}

/**
 * Cinematic loading view with content logo (or clean title + calm progress fallback),
 * motion-safe breathing animation, atmospheric backdrop, and escapable back button.
 */
@Composable
private fun MediaDetailsLoadingView(
    title: String?,
    posterUrl: String?,
    logoUrl: String?,
    screenBg: Color,
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val cleanTitle = remember(title) { title?.let { sanitizeTitle(it) }.orEmpty() }

    val breatheAlpha: Float
    val breatheScale: Float
    if (reduceMotion) {
        breatheAlpha = 1f
        breatheScale = 1f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "LoadingBreathe")
        breatheAlpha = infiniteTransition.animateFloat(
            initialValue = 0.82f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = EaseInOutCubic),
                repeatMode = RepeatMode.Reverse
            ),
            label = "BreatheAlpha"
        ).value
        breatheScale = infiniteTransition.animateFloat(
            initialValue = 0.985f,
            targetValue = 1.015f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = EaseInOutCubic),
                repeatMode = RepeatMode.Reverse
            ),
            label = "BreatheScale"
        ).value
    }

    val loadingBackdropHaze = remember { HazeState() }

    Box(
        modifier = modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = loadingBackdropHaze)
                .background(screenBg)
        ) {
        // 1. Atmospheric Ambient Backdrop (Dimmed & Scrimmed)
        if (!posterUrl.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(posterUrl)
                    .crossfade(250)
                    .build(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.16f },
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                screenBg.copy(alpha = 0.82f),
                                screenBg.copy(alpha = 0.94f),
                                screenBg
                            )
                        )
                    )
            )
        }
        }

        // 2. Optical Center Breathing Content Custom Logo (with title/spinner fallback)
        var isLogoFailed by remember(logoUrl) { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .padding(horizontal = Dimens.spacing32)
                .graphicsLayer {
                    scaleX = breatheScale
                    scaleY = breatheScale
                    alpha = breatheAlpha
                },
            contentAlignment = Alignment.Center
        ) {
            if (!logoUrl.isNullOrBlank() && !isLogoFailed) {
                Box(
                    modifier = Modifier
                        .size(width = 300.dp, height = 130.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.04f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                val loadingLogoRequest = rememberSharedClearLogoRequest(logoUrl, crossfadeMs = 260)
                AsyncImage(
                    model = loadingLogoRequest,
                    contentDescription = cleanTitle,
                    onError = { isLogoFailed = true },
                    modifier = Modifier
                        .heightIn(min = 40.dp, max = 76.dp)
                        .widthIn(max = 260.dp),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing16)
                ) {
                    if (cleanTitle.isNotBlank()) {
                        Text(
                            text = cleanTitle,
                            style = AppTypography.headlineMedium,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = TextWhite72,
                        trackColor = Color.White.copy(alpha = 0.14f)
                    )
                }
            }
        }

        // 3. Persistent escapable Back Button during slow metadata/provider loads
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(top = Dimens.spacing8)
                .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, includeRailClearance = false)
                .zIndex(10f)
        ) {
            MediaDetailsGlassIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.onboarding_back),
                onClick = onBack,
                hazeState = loadingBackdropHaze,
                size = 40.dp,
                radius = 14.dp,
                iconSize = 20.dp,
                isOverArtwork = true
            )
        }
    }
}

/**
 * Title Header: Clear PNG logo or styled heading title (medium weight, no bold).
 */
@Composable
private fun DetailsTitleHeader(
    title: String,
    logoUrl: String?,
    modifier: Modifier = Modifier,
    alphaProvider: () -> Float = { 1f }
) {
    val cleanTitle = remember(title) { sanitizeTitle(title) }
    var isLogoFailed by remember(logoUrl) { mutableStateOf(false) }
    val titleLogoRequest = rememberSharedClearLogoRequest(logoUrl, crossfadeMs = 220)
    Box(
        modifier = modifier.graphicsLayer { this.alpha = alphaProvider() }
    ) {
        if (titleLogoRequest != null && !isLogoFailed) {
            AsyncImage(
                model = titleLogoRequest,
                contentDescription = cleanTitle,
                onError = { isLogoFailed = true },
                modifier = Modifier
                    .heightIn(min = 40.dp, max = 64.dp)
                    .widthIn(max = 260.dp),
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart
            )
        } else {
            Text(
                text = cleanTitle,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White
                ),
                modifier = Modifier.semantics { heading() }
            )
        }
    }
}

/**
 * Metadata Block (Fix 4):
 * Line 1: Meta text items (year · seasons/duration · genres)
 * Line 2: One wrapping row directly under the metadata line and above the Play button,
 * containing four plain glass chips: content rating (TV-14), quality (4K), IMDb 7.0, RT 72%.
 * Chips: 24dp tall, 8dp radius, 8dp horizontal padding, 12sp medium white text, 6dp gaps.
 * No yellow badge, no red tomato, no logos, no colors. Hide any chip whose data is missing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsMetaBlock(
    detail: MediaDetail,
    hazeState: HazeState? = null
) {
    val isLiveTv = isLiveTvDetail(detail)
    val isTv = !isLiveTv && (detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME)
    val liveTvLabel = stringResource(R.string.search_type_live_tv)
    val totalSeasons = if (isTv) resolveDisplaySeasonCount(detail) else 0
    val seasonsLabel = if (totalSeasons > 1) {
        stringResource(R.string.details_seasons_many, totalSeasons)
    } else if (totalSeasons == 1) {
        stringResource(R.string.details_season_one)
    } else null
    val metaTextItems = remember(detail, isLiveTv, liveTvLabel, seasonsLabel) {
        buildList {
            if (isLiveTv) {
                add(liveTvLabel)
            } else {
                detail.year?.let { if (it > 0) add("$it") }
                val durationOrSeasons = if (isTv && detail.episodes.isNotEmpty()) {
                    seasonsLabel
                } else {
                    detail.duration
                }
                durationOrSeasons?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            if (detail.genres.isNotEmpty()) {
                add(detail.genres.take(2).joinToString(", "))
            }
        }
    }

    val contentRating = detail.contentRating?.takeIf { it.isNotBlank() }
    val qualityLabel = when {
        detail.episodes.any { it.title.contains("4K", ignoreCase = true) } || detail.title.contains("4K", ignoreCase = true) -> "4K"
        detail.episodes.any { it.title.contains("1080", ignoreCase = true) } || detail.title.contains("1080", ignoreCase = true) -> "1080p"
        !isLiveTv && (detail.episodes.isNotEmpty() || detail.type == MediaType.MOVIE) -> "HD"
        else -> null
    }

    val imdbRating = remember(detail.rating) { formatImdbScoreValue(detail.rating) }
    val rtScore = detail.rottenTomatoesRating?.takeIf { it.isNotBlank() }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Line 1: Metadata line
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
            modifier = Modifier.fillMaxWidth()
        ) {
            metaTextItems.forEachIndexed { index, item ->
                if (index > 0) {
                    Text(
                        text = "·",
                        style = AppTypography.labelSmall,
                        color = TextWhite54,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
                Text(
                    text = item,
                    style = AppTypography.labelSmall.tabularNumbers(),
                    color = TextWhite54,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }

        // Line 2: One wrapping row directly under the metadata line and above the Play button
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            if (!contentRating.isNullOrBlank()) {
                MediaDetailsGlassChip(
                    text = contentRating,
                    hazeState = hazeState
                )
            }
            if (!qualityLabel.isNullOrBlank()) {
                MediaDetailsGlassChip(
                    text = qualityLabel,
                    hazeState = hazeState
                )
            }
            if (!imdbRating.isNullOrBlank()) {
                ImdbGlassBadgeChip(
                    rawRating = detail.rating,
                    hazeState = hazeState
                )
            }
            if (!rtScore.isNullOrBlank()) {
                val formattedRt = if (rtScore.endsWith("%")) rtScore else "$rtScore%"
                MediaDetailsGlassChip(
                    text = stringResource(R.string.details_rt_badge, formattedRt),
                    hazeState = hazeState
                )
            }
        }
    }
}

/**
 * Action Block (Fix 4, Fix 5):
 * - Primary Play Pill (white).
 * - Thin progress bar if resume.
 * - Old separate rating row below Play button is REMOVED.
 * - Five equal columns. Each is a glass rounded square: 46x46dp, 15dp radius, outline icon 20dp in white.
 * - Label under it: 11sp, white 70%, regular weight. Full white at medium weight for active states (no bold).
 * - State indicators: small white dot on Playlist tile, checked bookmark on Watchlist tile.
 */
private enum class MediaDetailsStage {
    LOADING,
    ERROR,
    SUCCESS
}

private class MediaDetailsStageCache {
    var loading: MediaDetailsUiState.Loading? = null
    var error: MediaDetailsUiState.Error? = null
    var success: MediaDetailsUiState.Success? = null
}

private data class ResolvedDetailsActionState(
    val downloadLabel: String,
    val downloadIcon: ImageVector,
    val isDownloading: Boolean,
    val isPaused: Boolean,
    val isDownloaded: Boolean,
    val isDownloadFailed: Boolean,
    val progressFraction: Float,
    val watchlistLabel: String,
    val onDownloadClick: () -> Unit
)

@Composable
private fun rememberResolvedDetailsActionState(
    detail: MediaDetail,
    targetEpisode: EpisodeItem?,
    isInWatchlist: Boolean,
    watchlistStatus: String?,
    downloads: List<DownloadItem>,
    onDownload: () -> Unit,
    onShowMessage: (String) -> Unit
): ResolvedDetailsActionState {
    val context = LocalContext.current
    val isLiveTv = isLiveTvDetail(detail)
    val isTv = !isLiveTv && (detail.type == MediaType.TV_SERIES || detail.type == MediaType.ANIME || detail.episodes.isNotEmpty())

    val mediaDownload = remember(downloads, detail.id, detail.title) {
        downloads.firstOrNull {
            (it.mediaId == detail.id || it.title.equals(detail.title, ignoreCase = true)) && it.episodeId == null
        }
    }

    val seriesDownloads = remember(downloads, detail.id, detail.title, detail.episodes, isTv) {
        if (!isTv) emptyList()
        else downloads.filter { item ->
            item.mediaId == detail.id ||
                item.title.contains(detail.title, ignoreCase = true) ||
                detail.episodes.any { ep -> ep.id == item.episodeId }
        }
    }

    val activeDownloadingEp = remember(seriesDownloads) {
        seriesDownloads.firstOrNull { it.state == DownloadState.DOWNLOADING || it.state == DownloadState.QUEUED }
    }
    val activePausedEp = remember(seriesDownloads) {
        seriesDownloads.firstOrNull { it.state == DownloadState.PAUSED }
    }
    val activeFailedEp = remember(seriesDownloads) {
        seriesDownloads.firstOrNull { it.state == DownloadState.FAILED }
    }
    val targetEpDownload = remember(seriesDownloads, targetEpisode) {
        if (targetEpisode == null) null
        else seriesDownloads.firstOrNull {
            it.episodeId == targetEpisode.id ||
                (it.seasonNumber == targetEpisode.seasonNumber && it.episodeNumber == targetEpisode.episodeNumber)
        }
    }

    val (resolvedDownloadState, resolvedProgressFraction) = remember(
        isTv, mediaDownload, seriesDownloads, activeDownloadingEp, activePausedEp, activeFailedEp, targetEpDownload
    ) {
        if (isTv) {
            when {
                activeDownloadingEp != null -> {
                    val p = (activeDownloadingEp.progressPercentage / 100f).coerceIn(0f, 1f)
                    DownloadState.DOWNLOADING to p
                }
                activePausedEp != null -> {
                    val p = (activePausedEp.progressPercentage / 100f).coerceIn(0f, 1f)
                    DownloadState.PAUSED to p
                }
                targetEpDownload != null -> {
                    val p = (targetEpDownload.progressPercentage / 100f).coerceIn(0f, 1f)
                    targetEpDownload.state to p
                }
                activeFailedEp != null -> {
                    DownloadState.FAILED to 0f
                }
                seriesDownloads.isNotEmpty() && seriesDownloads.all { it.state == DownloadState.COMPLETED } -> {
                    DownloadState.COMPLETED to 1f
                }
                else -> null to 0f
            }
        } else {
            if (mediaDownload != null) {
                val p = (mediaDownload.progressPercentage / 100f).coerceIn(0f, 1f)
                mediaDownload.state to p
            } else {
                null to 0f
            }
        }
    }

    val isDownloading = resolvedDownloadState == DownloadState.DOWNLOADING || resolvedDownloadState == DownloadState.QUEUED
    val isPaused = resolvedDownloadState == DownloadState.PAUSED
    val isDownloaded = resolvedDownloadState == DownloadState.COMPLETED
    val isDownloadFailed = resolvedDownloadState == DownloadState.FAILED

    val downloadLabel = when {
        isDownloaded -> stringResource(R.string.details_downloaded)
        isDownloading -> stringResource(R.string.details_downloading)
        isPaused -> stringResource(R.string.library_status_paused)
        isDownloadFailed -> stringResource(R.string.action_retry)
        else -> stringResource(R.string.details_download)
    }
    val downloadIcon = when {
        isDownloaded -> Icons.Outlined.Check
        isDownloading -> LucideIcons.Pause
        isPaused -> LucideIcons.Play
        isDownloadFailed -> Icons.Outlined.Refresh
        else -> Icons.Outlined.Download
    }
    val watchlistLabel = when {
        !isInWatchlist -> stringResource(R.string.details_add_to_watchlist)
        watchlistStatus == "WATCHING" -> stringResource(R.string.details_status_watching)
        watchlistStatus == "COMPLETED" -> stringResource(R.string.details_status_completed)
        watchlistStatus == "TO_BE_WATCHED" -> stringResource(R.string.details_status_to_watch)
        else -> stringResource(R.string.details_status_saved)
    }

    val handleDownloadClick: () -> Unit = {
        val downloadRepo = DownloadRepository.getInstance(context)
        when {
            isLiveTv -> {
                onShowMessage(context.getString(R.string.details_live_no_download))
            }
            isDownloading -> {
                val activeItem = if (isTv) activeDownloadingEp else mediaDownload
                if (activeItem != null) downloadRepo.pauseDownload(activeItem.id)
            }
            isPaused -> {
                val pausedItem = if (isTv) (activePausedEp ?: targetEpDownload) else mediaDownload
                if (pausedItem != null) downloadRepo.resumeDownload(pausedItem.id)
            }
            isDownloadFailed -> {
                val failedItem = if (isTv) (activeFailedEp ?: targetEpDownload) else mediaDownload
                if (failedItem != null) downloadRepo.resumeDownload(failedItem.id) else onDownload()
            }
            isDownloaded -> {
                onShowMessage(context.getString(R.string.details_already_downloaded))
            }
            else -> onDownload()
        }
    }

    return ResolvedDetailsActionState(
        downloadLabel = downloadLabel,
        downloadIcon = downloadIcon,
        isDownloading = isDownloading,
        isPaused = isPaused,
        isDownloaded = isDownloaded,
        isDownloadFailed = isDownloadFailed,
        progressFraction = resolvedProgressFraction,
        watchlistLabel = watchlistLabel,
        onDownloadClick = handleDownloadClick
    )
}

@Composable
private fun DetailsActionBlock(
    detail: MediaDetail,
    targetEpisode: EpisodeItem?,
    latestPlayback: PlaybackHistoryEntity?,
    isInWatchlist: Boolean,
    watchlistStatus: String? = null,
    isInPlaylist: Boolean = false,
    downloads: List<DownloadItem> = emptyList(),
    hasStreamEngine: Boolean = true,
    onPlay: () -> Unit,
    onWatchlist: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
    onTrailer: (() -> Unit)? = null,
    onPlaylist: (() -> Unit)? = null,
    onPlayOnTv: (() -> Unit)? = null,
    isTvConnected: Boolean = false,
    hazeState: HazeState? = null,
    onShowMessage: (String) -> Unit = {}
) {
    val isLiveTv = isLiveTvDetail(detail)
    val actionState = remember(latestPlayback, detail.type) {
        PlaybackTargetHelper.resolveActionState(latestPlayback, detail.type)
    }

    val playFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val windowDimensions = rememberWindowDimensions()

    LaunchedEffect(windowDimensions.isTV, detail.id) {
        if (windowDimensions.isTV) {
            kotlinx.coroutines.delay(120)
            try {
                playFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val resolvedActions = rememberResolvedDetailsActionState(
        detail = detail,
        targetEpisode = targetEpisode,
        isInWatchlist = isInWatchlist,
        watchlistStatus = watchlistStatus,
        downloads = downloads,
        onDownload = onDownload,
        onShowMessage = onShowMessage
    )
    val isDownloading = resolvedActions.isDownloading
    val isPaused = resolvedActions.isPaused
    val isDownloaded = resolvedActions.isDownloaded
    val resolvedProgressFraction = resolvedActions.progressFraction
    val downloadLabel = resolvedActions.downloadLabel
    val downloadIcon = resolvedActions.downloadIcon
    val handleDownloadClick = resolvedActions.onDownloadClick

    val primaryAmbientGlow = rememberPosterTint(
        itemId = detail.id,
        imageUrl = detail.backdropUrl ?: detail.posterUrl,
        fallbackColor = Color.White
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        val primaryLabel = if (isLiveTv) {
            stringResource(R.string.playback_watch_live)
        } else {
            actionState.localizedLabel()
        }
        PrimaryButton(
            text = primaryLabel,
            icon = LucideIcons.Play,
            onClick = onPlay,
            isFaded = !hasStreamEngine,
            ambientGlowColor = primaryAmbientGlow,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(playFocusRequester)
        )

        if (!isLiveTv && actionState is PlaybackActionState.Resume) {
            Spacer(modifier = Modifier.height(Dimens.spacing8))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                modifier = Modifier.fillMaxWidth()
            ) {
                ProgressBarThin(
                    progress = actionState.progress,
                    modifier = Modifier.weight(1f),
                    color = Color.White.copy(alpha = 0.85f),
                    trackColor = Color.White.copy(alpha = 0.14f)
                )
                Text(
                    text = stringResource(R.string.hero_minutes_left, actionState.minutesLeft),
                    style = AppTypography.timeLabel.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    color = Color.White.copy(alpha = 0.60f)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        val watchlistLabel = resolvedActions.watchlistLabel
        val playlistButtonLabel = stringResource(R.string.details_playlist)
        val shareButtonLabel = stringResource(R.string.details_share)
        val tvButtonLabel = stringResource(if (isTvConnected) R.string.details_on_tv else R.string.details_tv)
        val watchlistIcon = if (isInWatchlist) Icons.Outlined.Check else LucideIcons.Bookmark

        // Action Buttons Row: 5 equal columns, glass rounded squares (up to 46x46dp, 15dp radius)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isTightActionRow = maxWidth < 310.dp
            if (isTightActionRow) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    val tightModifier = Modifier.widthIn(min = 56.dp, max = 72.dp)
                    ActionButtonItem(
                        icon = watchlistIcon,
                        label = watchlistLabel,
                        onClick = onWatchlist,
                        isActive = isInWatchlist,
                        hazeState = hazeState,
                        modifier = tightModifier
                    )
                    if (onPlaylist != null) {
                        ActionButtonItem(
                            icon = Icons.Outlined.PlaylistAdd,
                            label = playlistButtonLabel,
                            onClick = onPlaylist,
                            showDot = isInPlaylist,
                            isActive = isInPlaylist,
                            hazeState = hazeState,
                            modifier = tightModifier
                        )
                    }
                    if (!isLiveTv) {
                        ActionButtonItem(
                            icon = downloadIcon,
                            label = downloadLabel,
                            onClick = handleDownloadClick,
                            isActive = isDownloaded || isDownloading || isPaused,
                            isDownloading = isDownloading,
                            isPaused = isPaused,
                            downloadProgress = resolvedProgressFraction,
                            hazeState = hazeState,
                            modifier = tightModifier
                        )
                    }
                    ActionButtonItem(
                        icon = Icons.Outlined.Share,
                        label = shareButtonLabel,
                        onClick = onShare,
                        hazeState = hazeState,
                        modifier = tightModifier
                    )
                    if (onPlayOnTv != null) {
                        ActionButtonItem(
                            icon = if (isTvConnected) Icons.Outlined.CastConnected else Icons.Outlined.Tv,
                            label = tvButtonLabel,
                            onClick = onPlayOnTv,
                            isActive = isTvConnected,
                            showDot = isTvConnected,
                            hazeState = hazeState,
                            modifier = tightModifier
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    ActionButtonItem(
                        icon = watchlistIcon,
                        label = watchlistLabel,
                        onClick = onWatchlist,
                        isActive = isInWatchlist,
                        hazeState = hazeState,
                        modifier = Modifier.weight(1f)
                    )
                    if (onPlaylist != null) {
                        ActionButtonItem(
                            icon = Icons.Outlined.PlaylistAdd,
                            label = playlistButtonLabel,
                            onClick = onPlaylist,
                            showDot = isInPlaylist,
                            isActive = isInPlaylist,
                            hazeState = hazeState,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!isLiveTv) {
                        ActionButtonItem(
                            icon = downloadIcon,
                            label = downloadLabel,
                            onClick = handleDownloadClick,
                            isActive = isDownloaded || isDownloading || isPaused,
                            isDownloading = isDownloading,
                            isPaused = isPaused,
                            downloadProgress = resolvedProgressFraction,
                            hazeState = hazeState,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    ActionButtonItem(
                        icon = Icons.Outlined.Share,
                        label = shareButtonLabel,
                        onClick = onShare,
                        hazeState = hazeState,
                        modifier = Modifier.weight(1f)
                    )
                    if (onPlayOnTv != null) {
                        ActionButtonItem(
                            icon = if (isTvConnected) Icons.Outlined.CastConnected else Icons.Outlined.Tv,
                            label = tvButtonLabel,
                            onClick = onPlayOnTv,
                            isActive = isTvConnected,
                            showDot = isTvConnected,
                            hazeState = hazeState,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionButtonItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    isDownloading: Boolean = false,
    isPaused: Boolean = false,
    downloadProgress: Float = 0f,
    showDot: Boolean = false,
    hazeState: HazeState? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val pressState = rememberLiquidPressState()
    val pressProgress = animateLiquidPressProgress(
        isPressed = pressState.isPressed,
        enabled = true
    )

    val animatedProgress by animateFloatAsState(
        targetValue = downloadProgress.coerceIn(0f, 1f),
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "actionDownloadProgress"
    )

    val tileShape = ShapeCard

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            val tileSize = minOf(46.dp, maxWidth)
            Box(
                modifier = Modifier
                    .size(tileSize)
                    .adaptiveGlassPressable(
                        pressState = pressState,
                        enabled = true,
                        liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                        frostedScaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        onClickLabel = label,
                        onClick = onClick
                    )
                    .tvFocusable(shape = tileShape)
                    .glassElevationShadow(cornerRadius = 15.dp, elevationAlpha = if (isActive) 0.20f else 0.14f)
                    .adaptiveGlassSurface(
                        shape = tileShape,
                        cornerRadius = 15.dp,
                        hazeState = hazeState,
                        appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                        pressProgress = pressProgress,
                        isAmoled = isAmoled,
                        variant = LiquidGlassVariant.DARK_CRYSTAL,
                        touchPointNormalized = pressState.touchNormalized,
                        pressState = pressState
                    )
                    .then(
                        if (isActive) {
                            Modifier.background(Color.White.copy(alpha = 0.08f), tileShape)
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {

            if (isDownloading) {
                Box(contentAlignment = Alignment.Center) {
                    if (downloadProgress <= 0.001f) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round
                        )
                    } else {
                        CircularProgressIndicator(
                            progress = { animatedProgress.coerceAtLeast(0.04f) },
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.dp,
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.2f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                    Icon(
                        imageVector = LucideIcons.Pause,
                        contentDescription = stringResource(R.string.library_action_pause),
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            } else if (isPaused) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { animatedProgress.coerceAtLeast(0.04f) },
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = Color.White.copy(alpha = 0.5f),
                        trackColor = Color.White.copy(alpha = 0.2f),
                        strokeCap = StrokeCap.Round
                    )
                    Icon(
                        imageVector = LucideIcons.Play,
                        contentDescription = stringResource(R.string.details_resume),
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                }
            } else {
                AnimatedContent(
                    targetState = icon,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            (scaleIn(tween(Motion.DurationFast, easing = Motion.EaseOutQuint), initialScale = 0.95f) +
                                fadeIn(tween(Motion.DurationFast)))
                                .togetherWith(
                                    scaleOut(tween(Motion.DurationExit, easing = Motion.DrawerCurve), targetScale = 0.95f) +
                                        fadeOut(tween(Motion.DurationExit))
                                )
                        }
                    },
                    label = "actionIconAnim"
                ) { targetIcon ->
                    Icon(
                        imageVector = targetIcon,
                        contentDescription = label,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (showDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 6.dp, end = 6.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = label,
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontSize = 11.sp,
                fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                letterSpacing = 0.2.sp,
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.70f)
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Expandable Synopsis Block (medium font weight, no bold).
 */
@Composable
private fun ExpandableOverview(overview: String?) {
    if (overview.isNullOrBlank()) return
    val reduceMotion = LocalReduceMotion.current
    var expanded by remember(overview) { mutableStateOf(false) }
    var canExpand by remember(overview) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = overview,
            style = AppTypography.bodyLarge,
            color = TextWhite72,
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { textLayoutResult ->
                if (!expanded) {
                    canExpand = textLayoutResult.hasVisualOverflow || textLayoutResult.lineCount > 3
                }
            },
            modifier = Modifier.animateContentSize(
                animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringAccordionSize
            )
        )
        if (canExpand) {
            Box(
                modifier = Modifier
                    .heightIn(min = Dimens.minTouchTarget)
                    .pressable { expanded = !expanded },
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = stringResource(if (expanded) R.string.details_less else R.string.details_more),
                    style = AppTypography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary
                )
            }
        }
    }
}

/**
 * Episodes Tab Content (Fix 6):
 * - Season dropdown: 34dp tall visually (48dp tap target), 12dp radius, 13sp text, outline chevron icon.
 * - Right side: episode count for selected season in 11sp muted.
 * - Hairline under season control row.
 * - Episode rows: 104x60dp thumbnail (10dp radius, 0.5px hairline border, 2dp progress bar, tiny outline check when watched).
 * - Title: 15sp, Medium weight (not bold), single line with ellipsis.
 * - Description: 12sp, white 62%, line height 1.4, clamped to 2 lines, smooth expand/collapse.
 * - Glass download tile (32x32dp, 11dp radius, 16dp icon) + 40dp overflow menu.
 * - Hairline between every row and after the last one. Vertical padding 12dp.
 */
@Composable
private fun EpisodesTabContent(
    selectedSeason: Int,
    episodeCount: Int,
    onSelectSeason: () -> Unit,
    hazeState: HazeState? = null,
    chunkCount: Int = 1,
    selectedChunkIndex: Int = 0,
    chunkSize: Int = 20,
    onSelectChunk: (Int) -> Unit = {},
    batchDownloadState: BatchDownloadState = BatchDownloadState(),
    onOpenBatchDownload: (() -> Unit)? = null
) {
    val reduceMotion = LocalReduceMotion.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        val isCompactHeader = maxWidth < 340.dp
        Column(modifier = Modifier.fillMaxWidth()) {
            // Season control row — FlowRow cleanly prevents collision on narrow horizontal split panes
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                // Glass dropdown
                val dropdownInteractionSource = remember { MutableInteractionSource() }
                val isDropdownPressed by dropdownInteractionSource.collectIsPressedAsState()
                val dropdownHaptic = LocalHapticFeedback.current
                val dropdownScale by animateFloatAsState(
                    targetValue = if (isDropdownPressed && !reduceMotion) 0.96f else 1f,
                    animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
                    label = "dropdownScale"
                )

                Box(
                    modifier = Modifier
                        .height(Dimens.minTouchTarget)
                        .graphicsLayer {
                            scaleX = dropdownScale
                            scaleY = dropdownScale
                        }
                        .clickable(
                            interactionSource = dropdownInteractionSource,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "Select season, currently Season $selectedSeason",
                            onClick = {
                                try {
                                    dropdownHaptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                } catch (_: Throwable) {}
                                onSelectSeason()
                            }
                        ),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .mediaDetailsGlassSurface(
                                shape = ShapeM,
                                hazeState = hazeState,
                                alphaFill = 0.08f
                            )
                            .padding(horizontal = Dimens.spacing12),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                        ) {
                            AnimatedContent(
                                targetState = selectedSeason,
                                transitionSpec = {
                                    if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                                    else fadeIn(tween(Motion.DurationFast)) togetherWith fadeOut(tween(Motion.DurationFast))
                                },
                                label = "seasonLabelCrossfade"
                            ) { s ->
                                Text(
                                    text = stringResource(R.string.details_season_number, s),
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary
                                    ).tabularNumbers(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Icon(
                                imageVector = Icons.Outlined.KeyboardArrowDown,
                                contentDescription = null,
                                tint = TextPrimary.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = episodeCount,
                    transitionSpec = {
                        if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                        else fadeIn(tween(Motion.DurationFast)) togetherWith fadeOut(tween(Motion.DurationFast))
                    },
                    label = "epCountCrossfade"
                ) { count ->
                    Text(
                        text = if (onOpenBatchDownload != null) {
                            if (count == 1) {
                                stringResource(R.string.details_ep_one_short)
                            } else {
                                stringResource(R.string.details_ep_many_short, count)
                            }
                        } else {
                            if (count == 1) {
                                stringResource(R.string.details_episodes_one)
                            } else {
                                stringResource(R.string.details_episodes_many, count)
                            }
                        },
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal,
                            color = TextWhite54
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (onOpenBatchDownload != null) {
                val batchInteractionSource = remember { MutableInteractionSource() }
                val isBatchPressed by batchInteractionSource.collectIsPressedAsState()
                val batchHaptic = LocalHapticFeedback.current
                val batchScale by animateFloatAsState(
                    targetValue = if (isBatchPressed && !reduceMotion) 0.96f else 1f,
                    animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
                    label = "batchDownloadScale"
                )

                val downloadMultipleDesc = stringResource(R.string.details_download_multiple_desc)
                Box(
                    modifier = Modifier
                        .height(Dimens.minTouchTarget)
                        .graphicsLayer {
                            scaleX = batchScale
                            scaleY = batchScale
                        }
                        .clickable(
                            interactionSource = batchInteractionSource,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = downloadMultipleDesc,
                            onClick = {
                                try {
                                    batchHaptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                } catch (_: Throwable) {}
                                onOpenBatchDownload()
                            }
                        ),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .mediaDetailsGlassSurface(
                                shape = ShapeM,
                                hazeState = hazeState,
                                alphaFill = 0.08f
                            )
                            .padding(horizontal = Dimens.spacing12),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                        ) {
                            if (batchDownloadState.isRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 1.75.dp,
                                    color = TextPrimary,
                                    trackColor = Color.White.copy(alpha = 0.2f)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    tint = TextPrimary.copy(alpha = 0.90f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = if (batchDownloadState.isRunning && batchDownloadState.totalCount > 0) {
                                    stringResource(
                                        R.string.details_resolving_count,
                                        batchDownloadState.processedCount,
                                        batchDownloadState.totalCount
                                    )
                                } else if (batchDownloadState.isRunning) {
                                    stringResource(R.string.details_resolving)
                                } else if (isCompactHeader) {
                                    stringResource(R.string.details_download_all)
                                } else {
                                    stringResource(R.string.details_download_episodes)
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary
                                ).tabularNumbers()
                            )
                        }
                    }
                }
            }
        }

        // Frosted range pills for seasons with > 20 episodes
        if (chunkCount > 1) {
            Spacer(modifier = Modifier.height(Dimens.spacing4))
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.spacing4),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                items(chunkCount) { chunkIdx ->
                    val startEp = chunkIdx * chunkSize + 1
                    val endEp = minOf((chunkIdx + 1) * chunkSize, episodeCount)
                    val isSelected = chunkIdx == selectedChunkIndex
                    val pillLabel = "Episodes $startEp–$endEp"

                    Box(
                        modifier = Modifier
                            .heightIn(min = Dimens.minTouchTarget)
                            .mediaDetailsGlassSurface(
                                shape = ShapeM,
                                hazeState = hazeState,
                                alphaFill = if (isSelected) 0.22f else 0.08f
                            )
                            .then(
                                if (isSelected) {
                                    Modifier.border(
                                        width = Dimens.HairlineWidth,
                                        brush = Brush.verticalGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.60f),
                                                Color.White.copy(alpha = 0.20f)
                                            )
                                        ),
                                        shape = ShapeM
                                    )
                                } else Modifier
                            )
                            .pressable {
                                onSelectChunk(chunkIdx)
                            }
                            .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = pillLabel,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) TextPrimary else TextWhite72
                            ).tabularNumbers(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Hairline under season control row (0.5dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(Dimens.HairlineWidth)
                .background(EuthopiarGlassTokens.HairlineDivider)
        )

        Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
internal fun EpisodesPaginationButtons(
    safeChunkIndex: Int,
    chunkCount: Int,
    chunkSize: Int,
    totalEpisodes: Int,
    hazeState: HazeState? = null,
    onSelectChunk: (Int) -> Unit,
    onScrolled: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (chunkCount <= 1) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (safeChunkIndex > 0) {
            val prevStart = (safeChunkIndex - 1) * chunkSize + 1
            val prevEnd = safeChunkIndex * chunkSize
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Dimens.minTouchTarget)
                    .mediaDetailsGlassSurface(
                        shape = ShapeM,
                        hazeState = hazeState,
                        alphaFill = 0.08f
                    )
                    .pressable {
                        onSelectChunk(safeChunkIndex - 1)
                        onScrolled()
                    }
                    .padding(horizontal = Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.details_prev_episodes_range, prevStart, prevEnd),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (safeChunkIndex < chunkCount - 1) {
            val nextStart = (safeChunkIndex + 1) * chunkSize + 1
            val nextEnd = minOf((safeChunkIndex + 2) * chunkSize, totalEpisodes)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(Dimens.minTouchTarget)
                    .mediaDetailsGlassSurface(
                        shape = ShapeM,
                        hazeState = hazeState,
                        alphaFill = 0.12f
                    )
                    .border(
                        width = Dimens.HairlineWidth,
                        brush = Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.15f)
                            )
                        ),
                        shape = ShapeM
                    )
                    .pressable {
                        onSelectChunk(safeChunkIndex + 1)
                        onScrolled()
                    }
                    .padding(horizontal = Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    Text(
                        text = stringResource(R.string.details_next_episodes_range, nextStart, nextEnd),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeRowItem(
    episode: EpisodeItem,
    detail: MediaDetail,
    progress: Float,
    isWatched: Boolean,
    isExpanded: Boolean,
    downloadItem: DownloadItem? = null,
    staggerIndex: Int,
    hazeState: HazeState?,
    onRowClick: () -> Unit,
    onPlayClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onToggleWatched: () -> Unit,
    onAddToPlaylist: () -> Unit,
    isTvConnected: Boolean = false,
    connectedTvName: String? = null,
    onPlayOnTvEpisode: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val rowInteractionSource = remember { MutableInteractionSource() }
    val isRowPressed by rowInteractionSource.collectIsPressedAsState()

    val rowScale by animateFloatAsState(
        targetValue = if (isRowPressed && !reduceMotion) 0.96f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringPress,
        label = "epRowScale"
    )

    var showOptions by remember { mutableStateOf(false) }

    // Stagger animation for first 8 rows on enter
    val enterAnimProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(episode.id) {
        if (!reduceMotion && staggerIndex < 8) {
            delay(staggerIndex * Motion.DurationStaggerStep.toLong())
            enterAnimProgress.animateTo(1f, animationSpec = tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
        } else {
            enterAnimProgress.snapTo(1f)
        }
    }

    // 80ms delayed fade for expanded description
    val descFadeAlpha by animateFloatAsState(
        targetValue = if (isExpanded) 1f else 0.85f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(
                durationMillis = if (isExpanded) Motion.DurationFast else Motion.DurationExit,
                delayMillis = if (isExpanded) 80 else 0,
                easing = Motion.EaseOutQuint
            )
        },
        label = "descFadeAnim"
    )

    // Episode download state
    val epDownloadState = downloadItem?.state
    val epDownloadProgress = if (downloadItem != null && downloadItem.progressPercentage > 0f) {
        (downloadItem.progressPercentage / 100f).coerceIn(0f, 1f)
    } else 0f
    val isEpDownloading = epDownloadState == DownloadState.DOWNLOADING || epDownloadState == DownloadState.QUEUED
    val isEpPaused = epDownloadState == DownloadState.PAUSED
    val isEpDownloaded = epDownloadState == DownloadState.COMPLETED
    val isEpDownloadFailed = epDownloadState == DownloadState.FAILED

    val animatedEpProgress by animateFloatAsState(
        targetValue = epDownloadProgress,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
        label = "epProgress"
    )

    val epDownloadIcon = when {
        isEpDownloaded -> Icons.Outlined.Check
        isEpDownloadFailed -> Icons.Outlined.Refresh
        else -> Icons.Outlined.Download
    }

    // Clean title to avoid "1. 1. Title" or duplicate numbering
    val rawTitle = episode.title.trim()
    val episodeNumberFallback = stringResource(R.string.details_episode_number, episode.episodeNumber)
    val displayTitle = remember(episode.episodeNumber, rawTitle, episodeNumberFallback) {
        if (rawTitle.matches(Regex("""^(?:Episode\s+)?${episode.episodeNumber}[:.\s\-]+.*""", RegexOption.IGNORE_CASE))) {
            rawTitle
        } else if (rawTitle.isBlank()) {
            episodeNumberFallback
        } else {
            "${episode.episodeNumber}. $rawTitle"
        }
    }

    val isNarrowRow = LocalConfiguration.current.screenWidthDp < 360
    val thumbWidth = if (isNarrowRow) 84.dp else 104.dp
    val thumbHeight = if (isNarrowRow) 48.dp else 60.dp
    val thumbGap = if (isNarrowRow) Dimens.spacing8 else Dimens.spacing12
    val actionsGap = if (isNarrowRow) Dimens.spacing2 else Dimens.spacing4
    val downloadTapWidth = Dimens.minTouchTarget
    val overflowTapWidth = Dimens.minTouchTarget

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = rowScale
                scaleY = rowScale
                val enterP = enterAnimProgress.value
                translationY = (1f - enterP) * 10f
                alpha = enterP
            }
            .background(if (isRowPressed) Color.White.copy(alpha = 0.06f) else Color.Transparent)
            .clickable(
                interactionSource = rowInteractionSource,
                indication = null,
                onClick = onRowClick
            )
            .padding(vertical = 12.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Thumbnail: responsive up to 104x60dp, 10dp radius, with a 0.5px hairline border
                val playEpDesc = stringResource(R.string.details_play_episode_desc, episode.episodeNumber)
                Box(
                    modifier = Modifier
                        .size(width = thumbWidth, height = thumbHeight)
                        .clip(RoundedCornerShape(10.dp))
                        .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                        .background(Color(0xFF0F101A))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClickLabel = playEpDesc,
                            onClick = onPlayClick
                        )
                ) {
                    AppAsyncImage(
                        model = episode.thumbnail ?: detail.backdropUrl ?: detail.posterUrl,
                        contentDescription = episode.title,
                        contentScale = ContentScale.Crop,
                        titleForFallback = stringResource(R.string.details_episode_fallback_short, episode.episodeNumber),
                        modifier = Modifier.fillMaxSize()
                    )

                    // 2 dp white progress line runs along bottom edge
                    if (progress > 0f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(progress)
                                .height(2.dp)
                                .background(Color.White.copy(alpha = 0.90f))
                        )
                    }

                    // Watched indicator: crisp frosted check chip (zero per-row Haze GPU blur)
                    if (isWatched) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xB80E1017))
                                .border(0.5.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Check,
                                contentDescription = stringResource(R.string.details_watched_desc),
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(thumbGap))

                // Title and Description
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = displayTitle,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontSize = if (isNarrowRow) 14.sp else 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isWatched) TextWhite72 else TextPrimary
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    val epDuration = episode.duration
                    if (!epDuration.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = epDuration,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White.copy(alpha = if (isWatched) 0.50f else 0.60f)
                            ).tabularNumbers(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val epDescription = episode.description
                    if (!epDescription.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = epDescription,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 16.8.sp,
                                fontWeight = FontWeight.Normal,
                                color = Color.White.copy(alpha = (if (isWatched) 0.50f else 0.62f) * descFadeAlpha)
                            ),
                            maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.animateContentSize(
                                animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 400f)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.width(actionsGap))

                if (isTvConnected && onPlayOnTvEpisode != null) {
                    Box(
                        modifier = Modifier
                            .size(width = 40.dp, height = 48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClickLabel = "Putar episode di ${connectedTvName ?: "Kuneplay TV"}",
                                onClick = onPlayOnTvEpisode
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .mediaDetailsGlassSurface(
                                    shape = RoundedCornerShape(11.dp),
                                    hazeState = hazeState,
                                    alphaFill = 0.12f
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CastConnected,
                                contentDescription = "Play on TV",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Right side: glass download tile (32 by 32 dp, 11 dp radius, outline icon at 16 dp)
                val handleEpDownloadClick: () -> Unit = {
                    val downloadRepo = DownloadRepository.getInstance(context)
                    when {
                        isEpDownloading && downloadItem != null -> downloadRepo.pauseDownload(downloadItem.id)
                        isEpPaused && downloadItem != null -> downloadRepo.resumeDownload(downloadItem.id)
                        isEpDownloadFailed && downloadItem != null -> downloadRepo.resumeDownload(downloadItem.id)
                        isEpDownloaded -> {
                            onShowMessage(context.getString(R.string.details_episode_downloaded_msg))
                        }
                        else -> onDownloadClick()
                    }
                }

                EpisodeRowDownloadActionTile(
                    epDownloadProgress = epDownloadProgress,
                    animatedEpProgress = animatedEpProgress,
                    isEpDownloading = isEpDownloading,
                    isEpPaused = isEpPaused,
                    isEpDownloaded = isEpDownloaded,
                    isEpDownloadFailed = isEpDownloadFailed,
                    epDownloadIcon = epDownloadIcon,
                    downloadTapWidth = downloadTapWidth,
                    hazeState = hazeState,
                    reduceMotion = reduceMotion,
                    onClick = handleEpDownloadClick,
                )

                // Overflow menu icon as a small outline three-dot button with accessible tap area
                var overflowBounds by remember { mutableStateOf<Rect?>(null) }
                val isAmoledOptions = LocalAmoledMode.current
                val densityOptions = LocalDensity.current
                val epOptionsDesc = stringResource(R.string.details_episode_options_desc)
                Box(
                    modifier = Modifier
                        .size(width = overflowTapWidth, height = 48.dp)
                        .onGloballyPositioned { overflowBounds = it.boundsInRoot() }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClickLabel = epOptionsDesc,
                            onClick = { showOptions = true }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = epOptionsDesc,
                        tint = Color.White.copy(alpha = 0.70f),
                        modifier = Modifier.size(18.dp)
                    )

                    AnchoredInWindowGlassPopup(
                        overlayKey = "episode_options_${episode.id}",
                        visible = showOptions,
                        triggerBoundsInRoot = overflowBounds,
                        alignment = Alignment.TopEnd,
                        verticalOffsetPx = with(densityOptions) { Dimens.spacing40.roundToPx() },
                        onDismissRequest = { showOptions = false }
                    ) { inWindowHaze ->
                        Column(
                            modifier = Modifier
                                .width(IntrinsicSize.Max)
                                .widthIn(min = 196.dp, max = 260.dp)
                                .euthopiarGlassCard(
                                    shape = RoundedCornerShape(14.dp),
                                    hazeState = inWindowHaze,
                                    isAmoled = isAmoledOptions,
                                    useSpecularBrush = true
                                )
                                .padding(vertical = Dimens.spacing4)
                        ) {
                            if (onPlayOnTvEpisode != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                        .pressable(scaleDown = 0.98f, role = Role.Button) {
                                            showOptions = false
                                            onPlayOnTvEpisode()
                                        }
                                        .padding(horizontal = Dimens.spacing16),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CastConnected,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconM)
                                    )
                                    Text(
                                        text = "Play on ${connectedTvName ?: "TV"}",
                                        style = AppTypography.bodyMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                    .pressable(scaleDown = 0.98f, role = Role.Button) {
                                        showOptions = false
                                        onToggleWatched()
                                    }
                                    .padding(horizontal = Dimens.spacing16),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                            ) {
                                Icon(
                                    imageVector = if (isWatched) Icons.Filled.CheckCircleOutline else Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = if (isWatched) Color.White.copy(alpha = 0.70f) else Color.White,
                                    modifier = Modifier.size(Dimens.iconM)
                                )
                                Text(
                                    text = stringResource(
                                        if (isWatched) R.string.details_mark_unwatched else R.string.details_mark_watched
                                    ),
                                    style = AppTypography.bodyMedium,
                                    color = Color.White
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                    .pressable(scaleDown = 0.98f, role = Role.Button) {
                                        showOptions = false
                                        onAddToPlaylist()
                                    }
                                    .padding(horizontal = Dimens.spacing16),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlaylistAdd,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(Dimens.iconM)
                                )
                                Text(
                                    text = stringResource(R.string.details_add_to_playlist_ellipsis),
                                    style = AppTypography.bodyMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Play action button inside expanded area (Fix 6 requirement)
            if (isExpanded) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = thumbWidth + thumbGap),
                    horizontalArrangement = Arrangement.Start
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .mediaDetailsGlassSurface(
                                shape = RoundedCornerShape(10.dp),
                                hazeState = null,
                                alphaFill = 0.14f
                            )
                            .pressable(onClick = onPlayClick)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = LucideIcons.Play,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (progress > 0f && !isWatched) {
                                    stringResource(R.string.details_resume_episode_pct, (progress * 100).toInt())
                                } else {
                                    stringResource(R.string.details_play_episode)
                                },
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary
                                ).tabularNumbers(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRowDownloadActionTile(
    epDownloadProgress: Float,
    animatedEpProgress: Float,
    isEpDownloading: Boolean,
    isEpPaused: Boolean,
    isEpDownloaded: Boolean,
    isEpDownloadFailed: Boolean,
    epDownloadIcon: androidx.compose.ui.graphics.vector.ImageVector,
    downloadTapWidth: androidx.compose.ui.unit.Dp,
    hazeState: HazeState?,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val epDownloadA11yLabel = when {
        isEpDownloaded -> stringResource(R.string.details_episode_downloaded_desc)
        isEpDownloading -> stringResource(R.string.details_episode_downloading_pct, (animatedEpProgress * 100).toInt())
        isEpPaused -> stringResource(R.string.details_episode_paused_pct, (animatedEpProgress * 100).toInt())
        isEpDownloadFailed -> stringResource(R.string.details_episode_retry_desc)
        else -> stringResource(R.string.details_episode_download_desc)
    }

    Box(
        modifier = Modifier
            .size(width = downloadTapWidth, height = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = epDownloadA11yLabel,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .mediaDetailsGlassSurface(
                    shape = RoundedCornerShape(11.dp),
                    hazeState = hazeState,
                    alphaFill = if (isEpDownloaded) 0.16f else 0.08f
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isEpDownloading) {
                Box(contentAlignment = Alignment.Center) {
                    if (epDownloadProgress <= 0.001f) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 1.75.dp,
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.20f),
                            strokeCap = StrokeCap.Round
                        )
                    } else {
                        CircularProgressIndicator(
                            progress = { animatedEpProgress.coerceAtLeast(0.04f) },
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 1.75.dp,
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.20f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                    Icon(
                        imageVector = LucideIcons.Pause,
                        contentDescription = stringResource(R.string.library_action_pause),
                        tint = Color.White,
                        modifier = Modifier.size(9.dp)
                    )
                }
            } else if (isEpPaused) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { animatedEpProgress.coerceAtLeast(0.04f) },
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 1.75.dp,
                        color = Color.White.copy(alpha = 0.50f),
                        trackColor = Color.White.copy(alpha = 0.20f),
                        strokeCap = StrokeCap.Round
                    )
                    Icon(
                        imageVector = LucideIcons.Play,
                        contentDescription = stringResource(R.string.details_resume),
                        tint = Color.White,
                        modifier = Modifier.size(10.dp)
                    )
                }
            } else {
                AnimatedContent(
                    targetState = epDownloadIcon,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (scaleIn(tween(160), initialScale = 0.94f) + fadeIn(tween(160)))
                                .togetherWith(scaleOut(tween(140), targetScale = 0.94f) + fadeOut(tween(140)))
                        }
                    },
                    label = "epDownloadIconAnim"
                ) { targetIcon ->
                    Icon(
                        imageVector = targetIcon,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (isEpDownloaded) 1f else 0.90f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CastGallerySection(
    castMembers: List<CastMember>,
    onCastClick: (CastMember) -> Unit
) {
    if (castMembers.isEmpty()) return
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.details_cast_and_crew),
            style = AppTypography.titleMedium,
            color = TextPrimary,
            modifier = Modifier
                .padding(horizontal = Dimens.spacing16)
                .padding(bottom = Dimens.spacing8)
                .semantics { heading() }
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = Dimens.spacing16),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(castMembers, key = { index, it -> "${it.name}_${it.character}_$index" }) { _, cast ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(80.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .pressable(
                            onClick = { onCastClick(cast) },
                            role = Role.Button,
                            onClickLabel = cast.name
                        )
                        .padding(vertical = 4.dp)
                ) {
                    AppAsyncImage(
                        model = cast.profileUrl,
                        contentDescription = cast.name,
                        contentScale = ContentScale.Crop,
                        titleForFallback = cast.name,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    )
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    // Fixed footer height keeps Cast rail height identical whether character text exists or not
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Top
                    ) {
                        Text(
                            text = cast.name,
                            style = AppTypography.labelSmall.copy(lineHeight = 14.sp),
                            fontWeight = FontWeight.Medium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = cast.character.orEmpty(),
                            style = AppTypography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
                            color = TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
