package com.kuneplay.app.ui.recommender

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.kuneplay.app.R
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.recommender.CuratedPick
import com.kuneplay.app.data.recommender.EraFilter
import com.kuneplay.app.data.recommender.MediaFormatFilter
import com.kuneplay.app.data.recommender.RecommenderMoodState
import com.kuneplay.app.data.recommender.RecommenderSeason
import com.kuneplay.app.data.recommender.RecommenderStage
import com.kuneplay.app.data.recommender.RefinementShift
import com.kuneplay.app.data.recommender.RuntimeFilter
import com.kuneplay.app.data.recommender.UserTasteProfile
import com.kuneplay.app.ui.components.LocalSnackbarController
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalLiquidLightState
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.appleFrostedEdgeIllumination
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.tabularNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot

private enum class RecommenderVisualStage {
    COMPOSER,
    CANOPY,
    ERROR
}

/**
 * Interactive Sakura & Winter Living Canopy Recommender built natively on Euthopiar's
 * Liquid Glass & Apple Frosted Glass design system.
 *
 * - Hanging movie cards are physically welded onto live overhanging tree branches with two-way
 *   spring-tethered finger pull, real angular momentum flicks, and 3D moonlight tilt.
 * - Zero-recomposition draw-phase moonlight sheen on swaying glass placeholders -> seamless
 *   staggered in-place poster bloom (and instant restore when returning from movie Details).
 * - Zero-lag in-screen glass overlays for Similar-to, Filters, and Key Setup (no Android Dialog lag).
 * - Undoable Hide, Previous Wave history, non-destructive refinement retries, and second-tap Watch.
 */
@Composable
fun RecommenderScreen(
    onBack: () -> Unit,
    onMediaClick: (MediaItem) -> Unit,
    viewModel: RecommenderViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val snackbar = LocalSnackbarController.current

    val vaultState by viewModel.vaultState.collectAsState()
    val tasteProfile by viewModel.tasteProfile.collectAsState()
    val bookmarkedIds by viewModel.bookmarkedIds.collectAsState()
    val moodState by viewModel.moodState.collectAsState()
    val stage by viewModel.stage.collectAsState()
    val isFetching by viewModel.isFetching.collectAsState()
    val curatedPicks by viewModel.curatedPicks.collectAsState()
    val waveVersion by viewModel.waveVersion.collectAsState()
    val canGoToPreviousWave by viewModel.canGoToPreviousWave.collectAsState()
    val transientError by viewModel.transientError.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val errorNeedsKeySetup by viewModel.errorNeedsKeySetup.collectAsState()
    val activeCardIndex by viewModel.activeCardIndex.collectAsState()

    val seedQuery by viewModel.seedQuery.collectAsState()
    val seedResults by viewModel.seedResults.collectAsState()
    val isSearchingSeeds by viewModel.isSearchingSeeds.collectAsState()
    val isVerifyingKey by viewModel.isVerifyingKey.collectAsState()
    val isRefreshingModels by viewModel.isRefreshingModels.collectAsState()
    val keyError by viewModel.keyError.collectAsState()
    val keyStatusBanner by viewModel.keyStatusBanner.collectAsState()

    var showKeySheet by remember { mutableStateOf(false) }
    var showSeedSheet by remember { mutableStateOf(false) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var findAfterKeyConnected by remember { mutableStateOf(false) }
    var activePosterAccent by remember { mutableStateOf<Color?>(null) }

    var canopyZoneTopPx by remember { mutableFloatStateOf(0f) }
    var canopyZoneBottomPx by remember { mutableFloatStateOf(0f) }

    val activeSeason = vaultState.season
    val simulation = rememberOrganicCinemaSimulation()
    val frameTick = remember { mutableLongStateOf(0L) }
    val anyModalOpen = showKeySheet || showSeedSheet || showFiltersSheet

    LaunchedEffect(Unit) {
        viewModel.consumePendingLaunchIfAny()
    }

    // Non-destructive refinement error banner: keeps existing 6 movies intact and offers 1-tap Retry
    LaunchedEffect(transientError) {
        val msg = transientError ?: return@LaunchedEffect
        viewModel.consumeTransientError()
        snackbar.show(
            message = msg,
            actionLabel = context.getString(R.string.action_retry),
            durationMillis = 4800L
        ) {
            simulation.triggerSweepGust(1.0f, -1f, boostFrameRate = true)
            viewModel.retryLastRequest()
        }
    }

    // Welcoming organic wind arrival & crisp top-chrome fade (skip replay when returning from Details!)
    val returningToActiveWave = waveVersion > 0 && waveVersion <= viewModel.lastAnimatedWaveVersion && stage == RecommenderStage.RESULTS
    val chromeAnim = remember { Animatable(if (reduceMotion || returningToActiveWave) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduceMotion && !returningToActiveWave) {
            simulation.triggerSweepGust(intensity = 0.88f, directionSign = -1f)
            chromeAnim.animateTo(1f, tween(durationMillis = 320, easing = Motion.EaseOutQuint))
        } else {
            chromeAnim.snapTo(1f)
        }
    }

    LaunchedEffect(waveVersion) {
        if (!reduceMotion && waveVersion > 0 && waveVersion > viewModel.lastAnimatedWaveVersion) {
            simulation.triggerSweepGust(intensity = 0.78f, directionSign = -1f)
        }
    }

    BackHandler(enabled = !anyModalOpen) {
        when {
            isFetching -> viewModel.cancelLoading()
            stage == RecommenderStage.RESULTS -> viewModel.returnToComposer()
            stage == RecommenderStage.ERROR -> viewModel.returnToComposer()
            else -> onBack()
        }
    }

    val focusedPick = curatedPicks.getOrNull(activeCardIndex)
    LaunchedEffect(stage, focusedPick?.uid) {
        if (stage != RecommenderStage.RESULTS || focusedPick == null) {
            activePosterAccent = null
            return@LaunchedEffect
        }
        val fallbackHex = parseOptionalHexColor(focusedPick.accentHex)
        val url = focusedPick.mediaItem.posterUrl ?: focusedPick.mediaItem.backdropUrl
        if (url.isNullOrBlank()) {
            activePosterAccent = fallbackHex
            return@LaunchedEffect
        }
        val extracted = withContext(Dispatchers.IO) {
            try {
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .size(96, 144)
                    .allowHardware(false)
                    .build()
                val res = context.imageLoader.execute(req)
                if (res is SuccessResult) {
                    val palette = Palette.from(res.image.toBitmap()).maximumColorCount(12).generate()
                    val swatch = palette.mutedSwatch
                        ?: palette.lightMutedSwatch
                        ?: palette.dominantSwatch
                    swatch?.rgb?.let { Color(it) }
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
        activePosterAccent = extracted ?: fallbackHex
    }

    val vignetteSky by animateColorAsState(
        targetValue = when {
            isAmoled && activeSeason == RecommenderSeason.WINTER -> Color(0xFF03060B)
            isAmoled -> Color(0xFF050408)
            activeSeason == RecommenderSeason.WINTER -> Color(0xFF060B12)
            else -> Color(0xFF09070E)
        },
        animationSpec = if (reduceMotion) snap() else tween(650),
        label = "SeasonVignette"
    )

    val visualStage = when {
        stage == RecommenderStage.ERROR -> RecommenderVisualStage.ERROR
        isFetching || (stage == RecommenderStage.RESULTS && curatedPicks.isNotEmpty()) -> RecommenderVisualStage.CANOPY
        else -> RecommenderVisualStage.COMPOSER
    }
    val showCanopyFilaments = visualStage == RecommenderVisualStage.CANOPY
    val activeHangingCount = when {
        !showCanopyFilaments -> 0
        isFetching -> 6
        else -> curatedPicks.size.coerceAtMost(6)
    }

    CompositionLocalProvider(LocalRecommenderSeason provides activeSeason) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(vignetteSky)
        ) {
            // Zero-Haze canopy canvas layer: calm pacing by default, brief 120fps burst on user gestures, paused while sheets open
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
            OrganicMotionBackground(
                simulation = simulation,
                frameTick = frameTick,
                season = activeSeason,
                warmth = moodState.warmth,
                pace = moodState.pace,
                isGathering = isFetching,
                posterAccentColor = activePosterAccent,
                hangingPickCount = activeHangingCount,
                focusedPickIndex = if (showCanopyFilaments && !isFetching) activeCardIndex else -1,
                canopyTopPx = canopyZoneTopPx,
                canopyBottomPx = canopyZoneBottomPx,
                isAmoled = isAmoled,
                isPaused = anyModalOpen,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to vignetteSky.copy(alpha = 0.40f),
                            0.22f to Color.Transparent,
                            0.74f to Color.Transparent,
                            1.0f to vignetteSky.copy(alpha = 0.72f)
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Top Chrome
            val chromeProgress = chromeAnim.value
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = chromeProgress
                        translationY = (1f - chromeProgress) * (-8f)
                    }
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                RecommenderGlassIconTile(
                    onClick = {
                        when {
                            isFetching -> viewModel.cancelLoading()
                            stage == RecommenderStage.RESULTS -> viewModel.returnToComposer()
                            stage == RecommenderStage.ERROR -> viewModel.returnToComposer()
                            else -> onBack()
                        }
                    },
                    hazeState = null,
                    size = 42.dp,
                    cornerRadius = 13.dp,
                    onClickLabel = stringResource(R.string.onboarding_back)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.onboarding_back),
                        tint = EuthopiarColors.TextWhite96,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SeasonGlassToggle(
                        activeSeason = activeSeason,
                        onSelect = { next ->
                            if (next != activeSeason) {
                                try {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } catch (_: Exception) {}
                                simulation.triggerSweepGust(
                                    intensity = 1.1f,
                                    directionSign = if (next == RecommenderSeason.WINTER) -1f else 1f,
                                    boostFrameRate = true
                                )
                                viewModel.setSeason(next)
                            }
                        }
                    )

                    if (visualStage == RecommenderVisualStage.CANOPY && !isFetching) {
                        // Subtle Previous Wave step-back tile when user has refined at least once
                        if (canGoToPreviousWave) {
                            val prevPicksDesc = stringResource(R.string.recommender_previous_picks)
                            RecommenderGlassIconTile(
                                onClick = {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Exception) {}
                                    if (viewModel.goToPreviousWave()) {
                                        simulation.triggerSweepGust(0.85f, 1f, boostFrameRate = true)
                                    }
                                },
                                hazeState = null,
                                size = 42.dp,
                                cornerRadius = 13.dp,
                                onClickLabel = prevPicksDesc
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Undo,
                                    contentDescription = prevPicksDesc,
                                    tint = EuthopiarColors.TextWhite88,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        RecommenderGlassButton(
                            onClick = {
                                simulation.triggerSweepGust(0.65f, 1f, boostFrameRate = true)
                                viewModel.returnToComposer()
                            },
                            hazeState = null,
                            height = 42.dp,
                            cornerRadius = 13.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            onClickLabel = stringResource(R.string.recommender_adjust_mood_desc)
                        ) {
                            Text(
                                text = stringResource(R.string.recommender_adjust),
                                style = AppTypography.labelMedium.copy(
                                    color = EuthopiarColors.TextWhite96,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    } else {
                        RecommenderGlassIconTile(
                            onClick = {
                                findAfterKeyConnected = false
                                viewModel.clearKeyFeedback()
                                showKeySheet = true
                            },
                            hazeState = null,
                            size = 42.dp,
                            cornerRadius = 13.dp,
                            onClickLabel = stringResource(R.string.recommender_api_key_settings_desc)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Key,
                                contentDescription = stringResource(R.string.recommender_api_key_desc),
                                tint = EuthopiarColors.TextWhite88,
                                modifier = Modifier.size(18.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (vaultState.hasKey) Color(0xFF7CC490) else Color(0xFFE3B26F))
                            )
                        }
                    }
                }
            }

            // Unbroken Stage Flow (clip = false so swinging hanging cards NEVER clip!)
            AnimatedContent(
                targetState = visualStage,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                transitionSpec = {
                    val enter = if (reduceMotion) {
                        fadeIn(snap())
                    } else {
                        fadeIn(tween(260, easing = Motion.EaseOutQuint)) +
                            scaleIn(initialScale = 0.965f, animationSpec = tween(280, easing = Motion.EaseOutQuint))
                    }
                    val exit = if (reduceMotion) {
                        fadeOut(snap())
                    } else {
                        fadeOut(tween(170, easing = Motion.EaseOutQuint)) +
                            scaleOut(targetScale = 0.965f, animationSpec = tween(170))
                    }
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "RecommenderVisualStage"
            ) { activeStage ->
                when (activeStage) {
                    RecommenderVisualStage.COMPOSER -> {
                        ComposerStage(
                            season = activeSeason,
                            moodState = moodState,
                            hasKey = vaultState.hasKey,
                            onMoodChanged = { w, p, rootX, rootY, dx, dy ->
                                viewModel.updateMoodField(w, p)
                                if (!reduceMotion) {
                                    simulation.injectInteractiveWind(rootX, rootY, dx * 0.70f, dy * 0.70f)
                                }
                            },
                            onSkyWindDrag = { rootX, rootY, dx, dy ->
                                if (!reduceMotion) {
                                    simulation.injectInteractiveWind(rootX, rootY, dx, dy)
                                }
                            },
                            onSkyTap = { rootX, rootY ->
                                if (!reduceMotion) {
                                    simulation.releaseTapBurst(rootX, rootY)
                                }
                            },
                            onWhisperChanged = viewModel::setWhisperPrompt,
                            onOpenSeeds = {
                                viewModel.clearSeedSearch()
                                showSeedSheet = true
                            },
                            onOpenFilters = { showFiltersSheet = true },
                            onPrimaryAction = {
                                try {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                } catch (_: Exception) {}
                                if (vaultState.hasKey) {
                                    simulation.triggerSweepGust(1.15f, -1f, boostFrameRate = true)
                                    viewModel.findRecommendations()
                                } else {
                                    findAfterKeyConnected = true
                                    viewModel.clearKeyFeedback()
                                    showKeySheet = true
                                }
                            }
                        )
                    }

                    RecommenderVisualStage.CANOPY -> {
                        CanopyShowcaseStage(
                            picks = curatedPicks.take(6),
                            waveVersion = waveVersion,
                            alreadyAnimatedWave = waveVersion <= viewModel.lastAnimatedWaveVersion,
                            onWaveBloomFinished = { viewModel.markWaveAnimated(waveVersion) },
                            activeIndex = activeCardIndex.coerceIn(0, (curatedPicks.size - 1).coerceAtLeast(0)),
                            bookmarkedIds = bookmarkedIds,
                            isFetching = isFetching,
                            season = activeSeason,
                            simulation = simulation,
                            frameTick = frameTick,
                            onCanopyBoundsChanged = { topPx, bottomPx ->
                                canopyZoneTopPx = topPx
                                canopyZoneBottomPx = bottomPx
                            },
                            onSelectPick = { idx ->
                                try {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } catch (_: Exception) {}
                                if (!reduceMotion) {
                                    val dir = if (idx >= activeCardIndex) -0.75f else 0.75f
                                    simulation.pluckHangingCard(idx, dir)
                                }
                                viewModel.setActiveCardIndex(idx)
                            },
                            onOpenSelectedPick = { pick ->
                                try {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                } catch (_: Exception) {}
                                onMediaClick(pick.mediaItem)
                            },
                            onBeginCardDrag = { idx ->
                                if (!reduceMotion) simulation.beginCardDrag(idx)
                            },
                            onUpdateCardDrag = { idx, totalDx, totalDy, stepDx, stepDy ->
                                if (!reduceMotion) {
                                    simulation.updateCardDrag(idx, totalDx, totalDy, stepDx, stepDy)
                                }
                            },
                            onReleaseCardDrag = { idx, velXPxPerSec ->
                                if (!reduceMotion) {
                                    simulation.releaseCardDrag(idx, velXPxPerSec)
                                }
                            },
                            onWindSwipe = { rootX, rootY, dx, dy ->
                                if (!reduceMotion) {
                                    simulation.injectInteractiveWind(rootX, rootY, dx * 1.1f, dy * 1.1f)
                                }
                            },
                            onSkyTap = { rootX, rootY ->
                                if (!reduceMotion) {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Exception) {}
                                    simulation.releaseTapBurst(rootX, rootY)
                                }
                            },
                            onCancelFetching = {
                                simulation.triggerSweepGust(0.6f, 1f, boostFrameRate = true)
                                viewModel.cancelLoading()
                            },
                            onOpenMedia = onMediaClick,
                            onToggleBookmark = { item ->
                                viewModel.toggleBookmark(item) { added ->
                                    snackbar.show(
                                        message = if (added) {
                                            context.getString(R.string.recommender_saved_toast, item.title)
                                        } else {
                                            context.getString(R.string.home_removed_from_watchlist)
                                        },
                                        durationMillis = 2400L
                                    )
                                }
                            },
                            onMoreLikeThis = { pick ->
                                simulation.triggerSweepGust(1.15f, -1f, boostFrameRate = true)
                                viewModel.findMoreLikePick(pick)
                            },
                            onDismissPick = { pick ->
                                viewModel.dismissPick(pick)
                                snackbar.show(
                                    message = context.getString(R.string.recommender_hidden_toast, pick.mediaItem.title),
                                    actionLabel = context.getString(R.string.action_undo),
                                    durationMillis = 4200L
                                ) {
                                    viewModel.undoLastDismiss()
                                }
                            },
                            onRefine = { shift ->
                                try {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } catch (_: Exception) {}
                                simulation.triggerSweepGust(
                                    intensity = 1.15f,
                                    directionSign = if (shift == RefinementShift.WARMER) 1f else -1f,
                                    boostFrameRate = true
                                )
                                viewModel.findRecommendations(refinementShift = shift)
                            }
                        )
                    }

                    RecommenderVisualStage.ERROR -> {
                        ErrorStage(
                            message = errorMessage ?: stringResource(R.string.recommender_generic_error),
                            needsKeySetup = errorNeedsKeySetup,
                            onRetry = {
                                simulation.triggerSweepGust(0.95f, -1f, boostFrameRate = true)
                                viewModel.findRecommendations()
                            },
                            onOpenKeySetup = {
                                findAfterKeyConnected = true
                                viewModel.clearKeyFeedback()
                                showKeySheet = true
                            },
                            onBackToComposer = viewModel::returnToComposer
                        )
                    }
                }
            }
        }

        // Zero-lag in-screen glass sheets (inherits live seasonal atmospheric tint without Dialog jank)
        if (showKeySheet) {
            GeminiKeySetupSheet(
                vaultState = vaultState,
                isVerifying = isVerifyingKey,
                isRefreshingModels = isRefreshingModels,
                errorMessage = keyError,
                statusBanner = keyStatusBanner,
                onVerifyAndSave = { key ->
                    viewModel.verifyAndSaveKey(key) {
                        if (findAfterKeyConnected) {
                            findAfterKeyConnected = false
                            showKeySheet = false
                            simulation.triggerSweepGust(1.1f, -1f, boostFrameRate = true)
                            viewModel.findRecommendations()
                        }
                    }
                },
                onRefreshModels = viewModel::refreshModels,
                onSelectModel = viewModel::selectModel,
                onClearKey = viewModel::clearSavedKey,
                onClearFeedback = viewModel::clearKeyFeedback,
                onDismiss = {
                    findAfterKeyConnected = false
                    showKeySheet = false
                },
                useInlineOverlay = true
            )
        }

        if (showSeedSheet) {
            SeedPickerSheet(
                query = seedQuery,
                searchResults = seedResults,
                isSearching = isSearchingSeeds,
                selectedSeeds = moodState.seeds,
                historySuggestions = tasteProfile.quickSeedSuggestions,
                onQueryChange = viewModel::onSeedQueryChange,
                onAddSeed = { seed ->
                    viewModel.addSeed(seed)
                    simulation.triggerSweepGust(0.55f, -1f, boostFrameRate = true)
                },
                onRemoveSeed = viewModel::removeSeed,
                onDismiss = { showSeedSheet = false },
                useInlineOverlay = true
            )
        }

        if (showFiltersSheet) {
            MoodFiltersSheet(
                moodState = moodState,
                tasteProfile = tasteProfile,
                useInlineOverlay = true,
                onFormatSelected = viewModel::setFormat,
                onEraSelected = viewModel::setEra,
                onRuntimeSelected = viewModel::setRuntime,
                onMindBendChanged = viewModel::updateMindBend,
                onDiscoveryChanged = viewModel::updateDiscoveryDepth,
                onBlendHistoryChanged = viewModel::setBlendWatchHistory,
                onExcludeWatchedChanged = viewModel::setExcludeAlreadyWatched,
                onReset = viewModel::resetFilters,
                onDismiss = { showFiltersSheet = false }
            )
        }
        }
    }
}

/**
 * Architectural spring-sliding Sakura <-> Winter glass switch (zero capsule pills).
 */
@Composable
private fun SeasonGlassToggle(
    activeSeason: RecommenderSeason,
    onSelect: (RecommenderSeason) -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val isSakura = activeSeason == RecommenderSeason.SAKURA

    val slideProgress by animateFloatAsState(
        targetValue = if (isSakura) 0f else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringNavbarLiquidSlide,
        label = "seasonSlide"
    )
    val plateTint by animateColorAsState(
        targetValue = if (isSakura) Color(0xFFF3C6D4).copy(alpha = 0.24f) else Color(0xFFAED4F0).copy(alpha = 0.24f),
        animationSpec = if (reduceMotion) snap() else tween(220),
        label = "seasonPlateTint"
    )
    val plateRim by animateColorAsState(
        targetValue = if (isSakura) Color(0xFFFFDCE7).copy(alpha = 0.42f) else Color(0xFFDEF0FF).copy(alpha = 0.42f),
        animationSpec = if (reduceMotion) snap() else tween(220),
        label = "seasonPlateRim"
    )

    val trackShape = RoundedCornerShape(13.dp)
    val plateShape = RoundedCornerShape(10.dp)
    val cellSize = 36.dp
    val cellPx = with(density) { cellSize.toPx() }

    Box(
        modifier = Modifier
            .height(42.dp)
            .width(cellSize * 2 + 6.dp)
            .recommenderAtmosphericGlass(
                shape = trackShape,
                cornerRadius = 13.dp,
                season = activeSeason,
                variant = LiquidGlassVariant.DARK_CRYSTAL
            )
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(cellSize)
                .graphicsLayer {
                    translationX = slideProgress * cellPx
                }
                .clip(plateShape)
                .background(plateTint)
                .border(0.6.dp, plateRim, plateShape)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .size(cellSize)
                    .clip(plateShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClickLabel = stringResource(R.string.recommender_season_sakura),
                        onClick = { onSelect(RecommenderSeason.SAKURA) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocalFlorist,
                    contentDescription = stringResource(R.string.recommender_season_sakura),
                    tint = if (isSakura) Color(0xFFFFDCE7) else EuthopiarColors.TextWhite45,
                    modifier = Modifier.size(17.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(cellSize)
                    .clip(plateShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClickLabel = stringResource(R.string.recommender_season_winter),
                        onClick = { onSelect(RecommenderSeason.WINTER) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.AcUnit,
                    contentDescription = stringResource(R.string.recommender_season_winter),
                    tint = if (!isSakura) Color(0xFFDEF0FF) else EuthopiarColors.TextWhite45,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

// ============================================================================
// STAGE 1: STAGGERED COMPOSER WITH LIVING TACTILE MOOD PAD
// ============================================================================

@Composable
private fun rememberStaggerProgress(index: Int): Float {
    val reduceMotion = LocalReduceMotion.current
    val anim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            anim.snapTo(1f)
        } else {
            delay(index * 45L)
            anim.animateTo(1f, tween(durationMillis = 280, easing = Motion.EaseOutQuint))
        }
    }
    return anim.value
}

private fun Modifier.staggerReveal(progress: Float, travelPx: Float): Modifier = graphicsLayer {
    val p = progress.coerceIn(0f, 1f)
    alpha = p
    translationY = (1f - p) * travelPx
    val s = 0.975f + 0.025f * p
    scaleX = s
    scaleY = s
}

@Composable
private fun ComposerStage(
    season: RecommenderSeason,
    moodState: RecommenderMoodState,
    hasKey: Boolean,
    onMoodChanged: (warmth: Float, pace: Float, rootX: Float, rootY: Float, dx: Float, dy: Float) -> Unit,
    onSkyWindDrag: (rootX: Float, rootY: Float, dx: Float, dy: Float) -> Unit,
    onSkyTap: (rootX: Float, rootY: Float) -> Unit,
    onWhisperChanged: (String) -> Unit,
    onOpenSeeds: () -> Unit,
    onOpenFilters: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val travelPx = with(density) { 12.dp.toPx() }
    var stageLeftInRoot by remember { mutableFloatStateOf(0f) }
    var stageTopInRoot by remember { mutableFloatStateOf(0f) }

    val p0 = rememberStaggerProgress(0)
    val p1 = rememberStaggerProgress(1)
    val p2 = rememberStaggerProgress(2)
    val p3 = rememberStaggerProgress(3)
    val p4 = rememberStaggerProgress(4)

    val primaryLabel = when {
        !hasKey -> stringResource(R.string.recommender_connect_google_key)
        moodState.format == MediaFormatFilter.MOVIES -> stringResource(R.string.recommender_find_movies)
        moodState.format == MediaFormatFilter.SERIES -> stringResource(R.string.recommender_find_series)
        moodState.format == MediaFormatFilter.ANIME -> stringResource(R.string.recommender_find_anime)
        else -> stringResource(R.string.recommender_find_something)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                stageLeftInRoot = bounds.left
                stageTopInRoot = bounds.top
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onSkyTap(offset.x + stageLeftInRoot, offset.y + stageTopInRoot)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    onSkyWindDrag(
                        change.position.x + stageLeftInRoot,
                        change.position.y + stageTopInRoot,
                        dragAmount,
                        0f
                    )
                }
            },
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = Dimens.maxContentWidth)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.spacing24, vertical = Dimens.spacing12),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing20)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = stringResource(R.string.recommender_composer_headline),
                style = AppTypography.displaySmall.copy(
                    fontSize = 30.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EuthopiarColors.TextWhite96,
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.72f),
                        offset = Offset(0f, 3f),
                        blurRadius = 12f
                    )
                ),
                modifier = Modifier.staggerReveal(p0, travelPx)
            )

            CalmGlassMoodPad(
                season = season,
                warmth = moodState.warmth,
                pace = moodState.pace,
                onChanged = onMoodChanged,
                modifier = Modifier.staggerReveal(p1, travelPx)
            )

            // Architectural glass vibe input with quick one-tap clear button
            val inputShape = RoundedCornerShape(15.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .staggerReveal(p2, travelPx)
                    .recommenderAtmosphericGlass(
                        shape = inputShape,
                        cornerRadius = 15.dp
                    )
                    .padding(start = 16.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (moodState.whisperPrompt.isEmpty()) {
                        Text(
                            text = stringResource(R.string.recommender_whisper_placeholder),
                            style = AppTypography.bodyMedium.copy(
                                fontSize = 14.sp,
                                color = EuthopiarColors.TextWhite54
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = moodState.whisperPrompt,
                        onValueChange = onWhisperChanged,
                        singleLine = true,
                        textStyle = AppTypography.bodyMedium.copy(
                            fontSize = 14.5.sp,
                            color = EuthopiarColors.TextWhite96
                        ),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (moodState.whisperPrompt.isNotEmpty()) {
                    RecommenderGlassIconTile(
                        onClick = { onWhisperChanged("") },
                        hazeState = null,
                        size = 30.dp,
                        cornerRadius = 9.dp,
                        onClickLabel = stringResource(R.string.recommender_clear_vibe_desc)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_clear),
                            tint = EuthopiarColors.TextWhite72,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Unified Split Glass Bar (Similar to… | Filters)
            val splitBarShape = RoundedCornerShape(15.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .staggerReveal(p3, travelPx)
                    .recommenderAtmosphericGlass(
                        shape = splitBarShape,
                        cornerRadius = 15.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topStart = 15.dp, bottomStart = 15.dp))
                        .adaptiveGlassPressable(
                            liquidSwellScale = 1.025f,
                            frostedScaleDown = 0.975f,
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.recommender_pick_similar_desc),
                            onClick = onOpenSeeds
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (moodState.seeds.isEmpty()) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = EuthopiarColors.TextWhite82,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = stringResource(R.string.recommender_similar_to),
                            style = AppTypography.labelLarge.copy(
                                fontSize = 13.5.sp,
                                color = EuthopiarColors.TextWhite96
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                            moodState.seeds.take(3).forEach { seed ->
                                Box(
                                    modifier = Modifier
                                        .size(width = 20.dp, height = 28.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF1D222B))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                                ) {
                                    if (!seed.posterUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(seed.posterUrl)
                                                .size(64, 96)
                                                .crossfade(true)
                                                .build(),
                                            contentDescription = seed.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.matchParentSize()
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = if (moodState.seeds.size == 1) {
                                moodState.seeds.first().title
                            } else {
                                stringResource(R.string.recommender_seeds_count, moodState.seeds.size)
                            },
                            style = AppTypography.labelLarge.copy(
                                fontSize = 13.sp,
                                color = EuthopiarColors.TextWhite96
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .width(Dimens.HairlineWidth)
                        .height(24.dp)
                        .background(EuthopiarColors.HairlineDivider)
                )

                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(topEnd = 15.dp, bottomEnd = 15.dp))
                        .adaptiveGlassPressable(
                            liquidSwellScale = 1.03f,
                            frostedScaleDown = 0.97f,
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.recommender_open_filters_desc),
                            onClick = onOpenFilters
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        tint = EuthopiarColors.TextWhite88,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (moodState.activeFilterCount > 0) {
                            stringResource(R.string.recommender_filters_count, moodState.activeFilterCount)
                        } else {
                            stringResource(R.string.recommender_filters)
                        },
                        style = AppTypography.labelLarge.copy(
                            fontSize = 13.5.sp,
                            color = EuthopiarColors.TextWhite96
                        ).tabularNumbers()
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .staggerReveal(p4, travelPx)
                    .padding(bottom = Dimens.spacing8),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecommenderGlassButton(
                    onClick = onPrimaryAction,
                    height = 54.dp,
                    cornerRadius = 16.dp,
                    variant = LiquidGlassVariant.PROMINENT_LIGHT,
                    modifier = Modifier.fillMaxWidth(),
                    onClickLabel = primaryLabel
                ) {
                    Text(
                        text = primaryLabel,
                        style = AppTypography.labelLarge.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0A0B0E)
                        )
                    )
                }

                // Quiet upfront cue for first-time users without a saved key (Option 5A)
                if (!hasKey) {
                    Text(
                        text = stringResource(R.string.recommender_key_cue),
                        style = AppTypography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            color = EuthopiarColors.TextWhite54
                        ),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun CalmGlassMoodPad(
    season: RecommenderSeason,
    warmth: Float,
    pace: Float,
    onChanged: (warmth: Float, pace: Float, rootX: Float, rootY: Float, dx: Float, dy: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    var padLeftInRoot by remember { mutableFloatStateOf(0f) }
    var padTopInRoot by remember { mutableFloatStateOf(0f) }
    var lastQuad by remember { mutableIntStateOf(-1) }
    var tapPulseSeq by remember { mutableIntStateOf(0) }

    val visualWarmth by animateFloatAsState(
        targetValue = warmth,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 520f),
        label = "moodPadWarmth"
    )
    val visualPace by animateFloatAsState(
        targetValue = pace,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 520f),
        label = "moodPadPace"
    )

    val rippleAnim = remember { Animatable(1f) }
    LaunchedEffect(tapPulseSeq) {
        if (tapPulseSeq > 0 && !reduceMotion) {
            rippleAnim.snapTo(0f)
            rippleAnim.animateTo(1f, tween(durationMillis = 420, easing = Motion.EaseOutQuint))
        }
    }

    fun updateFromOffset(offset: Offset, dragDelta: Offset, isTap: Boolean = false) {
        if (padSize.width <= 0 || padSize.height <= 0) return
        val w = (offset.x / padSize.width.toFloat()).coerceIn(0f, 1f)
        val p = (1f - (offset.y / padSize.height.toFloat())).coerceIn(0f, 1f)
        val q = (if (w > 0.5f) 1 else 0) + (if (p > 0.5f) 2 else 0)
        if (q != lastQuad || isTap) {
            lastQuad = q
            if (isTap) tapPulseSeq++
            try {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            } catch (_: Exception) {}
        }
        onChanged(w, p, offset.x + padLeftInRoot, offset.y + padTopInRoot, dragDelta.x, dragDelta.y)
    }

    val orbColor = if (season == RecommenderSeason.WINTER) {
        androidx.compose.ui.graphics.lerp(Color(0xFF6B9EC4), Color(0xFFDDF0FF), visualWarmth)
    } else {
        androidx.compose.ui.graphics.lerp(Color(0xFF9F6E88), Color(0xFFF8CFD9), visualWarmth)
    }

    val fastAlpha = (0.54f + ((visualPace - 0.5f) * 2f).coerceIn(0f, 1f) * 0.44f)
    val slowAlpha = (0.54f + ((0.5f - visualPace) * 2f).coerceIn(0f, 1f) * 0.44f)
    val lightAlpha = (0.54f + ((visualWarmth - 0.5f) * 2f).coerceIn(0f, 1f) * 0.44f)
    val darkAlpha = (0.54f + ((0.5f - visualWarmth) * 2f).coerceIn(0f, 1f) * 0.44f)
    val axisLabelShadow = Shadow(
        color = Color.Black.copy(alpha = 0.65f),
        offset = Offset(0f, 1.5f),
        blurRadius = 6f
    )

    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                padLeftInRoot = bounds.left
                padTopInRoot = bounds.top
            }
            .recommenderAtmosphericGlass(
                shape = shape,
                cornerRadius = 22.dp
            )
            .onSizeChanged { padSize = it }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    updateFromOffset(offset, Offset(24f, -10f), isTap = true)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    updateFromOffset(change.position, dragAmount)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pad = 22.dp.toPx()
            val px = (visualWarmth * size.width).coerceIn(pad, size.width - pad)
            val py = ((1f - visualPace) * size.height).coerceIn(pad, size.height - pad)

            val hair = Color.White.copy(alpha = 0.065f)
            drawLine(
                color = hair,
                start = Offset(size.width * 0.5f, 34.dp.toPx()),
                end = Offset(size.width * 0.5f, size.height - 34.dp.toPx()),
                strokeWidth = 0.6.dp.toPx()
            )
            drawLine(
                color = hair,
                start = Offset(50.dp.toPx(), size.height * 0.5f),
                end = Offset(size.width - 50.dp.toPx(), size.height * 0.5f),
                strokeWidth = 0.6.dp.toPx()
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        orbColor.copy(alpha = 0.30f),
                        orbColor.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(px, py),
                    radius = size.width * 0.44f
                ),
                center = Offset(px, py),
                radius = size.width * 0.44f
            )

            val rp = rippleAnim.value
            if (rp < 0.99f) {
                drawCircle(
                    color = orbColor.copy(alpha = (1f - rp) * 0.42f),
                    radius = (14f + rp * 34f).dp.toPx(),
                    center = Offset(px, py),
                    style = Stroke(width = (1.4f * (1f - rp * 0.5f)).dp.toPx())
                )
            }

            drawCircle(
                color = orbColor.copy(alpha = 0.24f),
                radius = 22.dp.toPx(),
                center = Offset(px, py)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.86f),
                radius = 12.dp.toPx(),
                center = Offset(px, py),
                style = Stroke(width = 1.4.dp.toPx())
            )
            drawCircle(
                color = Color(0xFFFFFAF7),
                radius = 5.5.dp.toPx(),
                center = Offset(px, py)
            )
        }

        Text(
            text = stringResource(R.string.recommender_pad_fast),
            style = AppTypography.labelSmall.copy(
                color = Color.White.copy(alpha = fastAlpha),
                shadow = axisLabelShadow
            ),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 13.dp)
        )
        Text(
            text = stringResource(R.string.recommender_pad_slow),
            style = AppTypography.labelSmall.copy(
                color = Color.White.copy(alpha = slowAlpha),
                shadow = axisLabelShadow
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 13.dp)
        )
        Text(
            text = stringResource(R.string.recommender_pad_dark),
            style = AppTypography.labelSmall.copy(
                color = Color.White.copy(alpha = darkAlpha),
                shadow = axisLabelShadow
            ),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 15.dp)
        )
        Text(
            text = stringResource(R.string.recommender_pad_light),
            style = AppTypography.labelSmall.copy(
                color = Color.White.copy(alpha = lightAlpha),
                shadow = axisLabelShadow
            ),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 15.dp)
        )
    }
}

// ============================================================================
// STAGE 2: UNIFIED LIVING CANOPY — BRANCH-WELDED HANGING CRYSTAL FRAMES & BLOOMS
// ============================================================================

@Composable
private fun CanopyShowcaseStage(
    picks: List<CuratedPick>,
    waveVersion: Int,
    alreadyAnimatedWave: Boolean,
    onWaveBloomFinished: () -> Unit,
    activeIndex: Int,
    bookmarkedIds: Set<String>,
    isFetching: Boolean,
    season: RecommenderSeason,
    simulation: OrganicCinemaSimulation,
    frameTick: MutableLongState,
    onCanopyBoundsChanged: (topPx: Float, bottomPx: Float) -> Unit,
    onSelectPick: (Int) -> Unit,
    onOpenSelectedPick: (CuratedPick) -> Unit,
    onBeginCardDrag: (slotIndex: Int) -> Unit,
    onUpdateCardDrag: (slotIndex: Int, totalDx: Float, totalDy: Float, stepDx: Float, stepDy: Float) -> Unit,
    onReleaseCardDrag: (slotIndex: Int, velXPxPerSec: Float) -> Unit,
    onWindSwipe: (rootX: Float, rootY: Float, dx: Float, dy: Float) -> Unit,
    onSkyTap: (rootX: Float, rootY: Float) -> Unit,
    onCancelFetching: () -> Unit,
    onOpenMedia: (MediaItem) -> Unit,
    onToggleBookmark: (MediaItem) -> Unit,
    onMoreLikeThis: (CuratedPick) -> Unit,
    onDismissPick: (CuratedPick) -> Unit,
    onRefine: (RefinementShift) -> Unit
) {
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    val isCompactHeight = LocalConfiguration.current.screenHeightDp < 600

    var zoneLeftInRoot by remember { mutableFloatStateOf(0f) }
    var zoneTopInRoot by remember { mutableFloatStateOf(0f) }
    var zoneHeightPx by remember { mutableFloatStateOf(1f) }
    val activePick = picks.getOrNull(activeIndex)

    var lastCardIndex by remember { mutableIntStateOf(activeIndex) }
    val slideDirection = if (activeIndex >= lastCardIndex) 1 else -1
    LaunchedEffect(activeIndex) {
        lastCardIndex = activeIndex
    }

    // Draw-phase-only State<Float> -> ZERO recompositions/sec across all 6 hanging slots during loading!
    val sheenPhaseState = if (isFetching && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "canopyMoonlightSheen")
        transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1850, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sheenPos"
        )
    } else {
        null
    }

    var gatheringStep by remember(isFetching) { mutableIntStateOf(0) }
    LaunchedEffect(isFetching) {
        if (isFetching) {
            gatheringStep = 0
            delay(2300L)
            gatheringStep = 1
            delay(3000L)
            gatheringStep = 2
        }
    }

    // Mark wave as animated once the staggered cascade settles so returning from Details is instant
    LaunchedEffect(waveVersion, isFetching) {
        if (!isFetching && picks.isNotEmpty() && !alreadyAnimatedWave) {
            delay(picks.size * 68L + 360L)
            onWaveBloomFinished()
        }
    }

    val reservedDockHeight = if (isCompactHeight) 186.dp else 238.dp

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .zIndex(2f)
                .onGloballyPositioned { coords ->
                    val bounds = coords.boundsInRoot()
                    zoneLeftInRoot = bounds.left
                    zoneTopInRoot = bounds.top
                    zoneHeightPx = bounds.height.coerceAtLeast(1f)
                    onCanopyBoundsChanged(bounds.top, bounds.bottom)
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        onSkyTap(offset.x + zoneLeftInRoot, offset.y + zoneTopInRoot)
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onWindSwipe(
                            change.position.x + zoneLeftInRoot,
                            change.position.y + zoneTopInRoot,
                            dragAmount.x,
                            dragAmount.y
                        )
                    }
                }
        ) {
            val zoneHeightDp = with(density) { zoneHeightPx.toDp() }
            val posterHeightDp = (zoneHeightDp * 0.295f).coerceIn(78.dp, 120.dp)
            val posterWidthDp = (posterHeightDp * 0.67f).coerceIn(54.dp, 84.dp)
            val posterWidthPx = with(density) { posterWidthDp.toPx() }
            val slotCount = if (isFetching) 6 else picks.size.coerceAtMost(6)

            for (index in 0 until slotCount) {
                val pick = if (isFetching) null else picks.getOrNull(index)
                val isSelected = !isFetching && index == activeIndex

                HangingBranchSlot(
                    slotIndex = index,
                    pick = pick,
                    waveVersion = waveVersion,
                    alreadyAnimatedWave = alreadyAnimatedWave,
                    isFetching = isFetching,
                    isSelected = isSelected,
                    sheenPhaseProvider = { sheenPhaseState?.value ?: -1f },
                    season = season,
                    anchor = simulation.hangingAnchors[index],
                    frameTick = frameTick,
                    zoneTopInRoot = zoneTopInRoot,
                    posterWidthPx = posterWidthPx,
                    onTap = {
                        if (isSelected && pick != null) {
                            onOpenSelectedPick(pick)
                        } else {
                            onSelectPick(index)
                        }
                    },
                    onBeginDrag = { onBeginCardDrag(index) },
                    onUpdateDrag = { totalDx, totalDy, stepDx, stepDy ->
                        onUpdateCardDrag(index, totalDx, totalDy, stepDx, stepDy)
                    },
                    onReleaseDrag = { velX ->
                        onReleaseCardDrag(index, velX)
                    },
                    onBloomPulse = {
                        if (!reduceMotion) {
                            simulation.pluckHangingCard(index, -0.55f - (index % 3) * 0.12f)
                        }
                    },
                    modifier = Modifier
                        .zIndex(if (isSelected) 3f else 1f)
                        .size(width = posterWidthDp, height = posterHeightDp)
                )
            }
        }

        // LOWER DOCK AREA: Matched reserved height eliminates layout jump between Gathering and Results!
        AnimatedContent(
            targetState = isFetching || activePick == null,
            transitionSpec = {
                val enter = if (reduceMotion) {
                    fadeIn(snap())
                } else {
                    fadeIn(tween(260, easing = Motion.EaseOutQuint)) +
                        scaleIn(initialScale = 0.97f, animationSpec = tween(260, easing = Motion.EaseOutQuint))
                }
                val exit = if (reduceMotion) {
                    fadeOut(snap())
                } else {
                    fadeOut(tween(160))
                }
                enter togetherWith exit
            },
            label = "CanopyBottomDock"
        ) { showingGatheringDock ->
            if (showingGatheringDock) {
                val caption = when (gatheringStep) {
                    0 -> stringResource(R.string.recommender_curating_step0)
                    1 -> stringResource(R.string.recommender_curating_step1)
                    else -> stringResource(R.string.recommender_curating_step2)
                }
                val shimmerTint = if (season == RecommenderSeason.WINTER) Color(0xFFCDE7FF) else Color(0xFFFFD6E4)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(reservedDockHeight)
                        .padding(horizontal = Dimens.spacing24),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
                ) {
                    AnimatedContent(
                        targetState = caption,
                        transitionSpec = {
                            fadeIn(tween(340, easing = Motion.EaseOutQuint)) togetherWith fadeOut(tween(200))
                        },
                        label = "gatheringCaption"
                    ) { text ->
                        Text(
                            text = text,
                            style = AppTypography.titleSmall.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = EuthopiarColors.TextWhite88
                            ),
                            textAlign = TextAlign.Center
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(88.dp)
                            .height(1.5.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to Color.Transparent,
                                    0.5f to shimmerTint.copy(alpha = 0.65f),
                                    1.0f to Color.Transparent
                                )
                            )
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    val cancelLabel = stringResource(R.string.action_cancel)
                    RecommenderGlassButton(
                        onClick = onCancelFetching,
                        hazeState = null,
                        height = 38.dp,
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        onClickLabel = cancelLabel
                    ) {
                        Text(
                            text = cancelLabel,
                            style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite82)
                        )
                    }
                }
            } else if (activePick != null) {
                var swipeAccum by remember(activePick.uid) { mutableFloatStateOf(0f) }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.spacing16)
                            .pointerInput(picks.size, activeIndex) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (swipeAccum < -70f && activeIndex < picks.lastIndex) {
                                            onSelectPick(activeIndex + 1)
                                        } else if (swipeAccum > 70f && activeIndex > 0) {
                                            onSelectPick(activeIndex - 1)
                                        }
                                        swipeAccum = 0f
                                    },
                                    onDragCancel = { swipeAccum = 0f },
                                    onHorizontalDrag = { _, dragAmount ->
                                        swipeAccum += dragAmount
                                    }
                                )
                            }
                    ) {
                        AnimatedContent(
                            targetState = activePick,
                            transitionSpec = {
                                if (reduceMotion) {
                                    fadeIn(snap()) togetherWith fadeOut(snap())
                                } else {
                                    (fadeIn(tween(220, easing = Motion.EaseOutQuint)) +
                                        slideInHorizontally(tween(240, easing = Motion.EaseOutQuint)) { slideDirection * (it / 16) }) togetherWith
                                        (fadeOut(tween(140)) +
                                            slideOutHorizontally(tween(140)) { -slideDirection * (it / 20) })
                                }
                            },
                            label = "FocusedPickGlassCard"
                        ) { pick ->
                            FocusedPickGlassPanel(
                                pick = pick,
                                pickIndex = activeIndex,
                                totalPicks = picks.size,
                                isBookmarked = pick.mediaItem.id in bookmarkedIds,
                                isCompactHeight = isCompactHeight,
                                onWatch = { onOpenMedia(pick.mediaItem) },
                                onToggleBookmark = { onToggleBookmark(pick.mediaItem) },
                                onMoreLikeThis = { onMoreLikeThis(pick) },
                                onDismiss = { onDismissPick(pick) }
                            )
                        }
                    }

                    RefinementGlassDock(
                        isRefreshing = isFetching,
                        onRefine = onRefine,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = Dimens.spacing16,
                                vertical = if (isCompactHeight) Dimens.spacing8 else Dimens.spacing12
                            )
                    )
                }
            }
        }
    }
}

/**
 * Single branch-welded hanging slot with:
 * - Zero-recomposition draw-phase moonlight crystal sheen while loading.
 * - Direct spring-tethered finger pull + real `VelocityTracker` momentum flick + 3D `rotationY` twist.
 * - Single unified `graphicsLayer { clip = false }` (zero edge clipping on hold or swing).
 * - First tap selects; tapping an already-selected card opens Watch/Details immediately (Option 3A).
 */
@Composable
private fun HangingBranchSlot(
    slotIndex: Int,
    pick: CuratedPick?,
    waveVersion: Int,
    alreadyAnimatedWave: Boolean,
    isFetching: Boolean,
    isSelected: Boolean,
    sheenPhaseProvider: () -> Float,
    season: RecommenderSeason,
    anchor: HangingPickAnchor,
    frameTick: MutableLongState,
    zoneTopInRoot: Float,
    posterWidthPx: Float,
    onTap: () -> Unit,
    onBeginDrag: () -> Unit,
    onUpdateDrag: (totalDx: Float, totalDy: Float, stepDx: Float, stepDy: Float) -> Unit,
    onReleaseDrag: (velXPxPerSec: Float) -> Unit,
    onBloomPulse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isAmoled = LocalAmoledMode.current
    val lightState = LocalLiquidLightState.current
    val frameShape = RoundedCornerShape(12.dp)

    var isHeld by remember { mutableStateOf(false) }

    val startRevealed = pick != null && !isFetching && (reduceMotion || alreadyAnimatedWave)
    val posterReveal = remember { Animatable(if (startRevealed) 1f else 0f) }
    val bloomFlash = remember { Animatable(0f) }

    LaunchedEffect(waveVersion, isFetching, pick?.uid, reduceMotion) {
        if (isFetching || pick == null) {
            if (reduceMotion) {
                posterReveal.snapTo(0f)
            } else {
                posterReveal.animateTo(0f, tween(durationMillis = 180, easing = Motion.EaseOutQuint))
            }
        } else if (reduceMotion || alreadyAnimatedWave) {
            posterReveal.snapTo(1f)
            bloomFlash.snapTo(0f)
        } else {
            posterReveal.snapTo(0f)
            delay(slotIndex * 68L)
            onBloomPulse()
            bloomFlash.snapTo(0.34f)
            posterReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 320, easing = Motion.EaseOutQuint)
            )
            bloomFlash.animateTo(0f, tween(durationMillis = 340, easing = Motion.EaseOutQuint))
        }
    }

    val focusScale by animateFloatAsState(
        targetValue = when {
            isFetching -> 0.96f
            isSelected -> 1.065f
            else -> 0.92f
        },
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 380f),
        label = "slotFocusScale_$slotIndex"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isHeld) 0.965f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 105, easing = Motion.EaseOutQuint),
        label = "slotPressScale_$slotIndex"
    )
    val slotAlpha by animateFloatAsState(
        targetValue = when {
            isFetching -> 0.92f
            isSelected -> 1.0f
            else -> 0.72f
        },
        animationSpec = tween(220),
        label = "slotAlpha_$slotIndex"
    )

    val seasonHighlight = if (season == RecommenderSeason.WINTER) Color(0xFFD8EEFF) else Color(0xFFFFDCE8)
    val slotNormX = when (slotIndex % 3) {
        0 -> 0.20f
        1 -> 0.50f
        else -> 0.80f
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                clip = false
                val _t = frameTick.longValue
                if (_t >= 0L && anchor.active) {
                    translationX = anchor.hookX - posterWidthPx * 0.5f
                    translationY = (anchor.hookY - zoneTopInRoot).coerceAtLeast(2f)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    rotationZ = anchor.swayDeg
                    rotationY = anchor.tiltYDeg
                    cameraDistance = 14f * density
                    val revealLift = if (isFetching) 1f else (0.96f + 0.04f * posterReveal.value)
                    val s = focusScale * pressScale * revealLift
                    scaleX = s
                    scaleY = s
                    alpha = slotAlpha
                } else {
                    alpha = 0f
                }
            }
            .pointerInput(isFetching, pick?.uid, isSelected) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isHeld = true
                    var totalDist = 0f
                    var totalDx = 0f
                    var totalDy = 0f
                    var wasDragged = false
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, Offset.Zero)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val delta = change.positionChange()
                            if (delta != Offset.Zero) {
                                totalDx += delta.x
                                totalDy += delta.y
                                totalDist += hypot(delta.x, delta.y)
                                tracker.addPosition(change.uptimeMillis, Offset(totalDx, totalDy))
                                if (!wasDragged && totalDist > 12f) {
                                    wasDragged = true
                                    onBeginDrag()
                                }
                                if (wasDragged) {
                                    change.consume()
                                    onUpdateDrag(totalDx, totalDy, delta.x, delta.y)
                                }
                            }
                        }
                    } finally {
                        isHeld = false
                        if (wasDragged) {
                            val velX = try {
                                tracker.calculateVelocity().x
                            } catch (_: Exception) {
                                0f
                            }
                            onReleaseDrag(velX)
                        }
                    }
                    if (!wasDragged && !isFetching && pick != null) {
                        onTap()
                    }
                }
            }
            .clip(frameShape)
            .background(
                if (isFetching) {
                    Color(0xFF10131C).copy(alpha = 0.44f)
                } else {
                    Color(0xFF0E1016)
                }
            )
            .then(
                if (isSelected && !isFetching) {
                    Modifier.border(
                        width = 1.25.dp,
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.90f),
                            0.45f to seasonHighlight.copy(alpha = 0.58f),
                            1.0f to Color.White.copy(alpha = 0.24f)
                        ),
                        shape = frameShape
                    )
                } else if (isFetching) {
                    Modifier.border(
                        width = 0.75.dp,
                        brush = Brush.verticalGradient(
                            0.0f to seasonHighlight.copy(alpha = 0.36f),
                            1.0f to Color.White.copy(alpha = 0.10f)
                        ),
                        shape = frameShape
                    )
                } else if (isLiquidGlass) {
                    Modifier.liquidGlassButtonEdgeOverlay(
                        shape = frameShape,
                        isAmoled = isAmoled,
                        variant = LiquidGlassVariant.DARK_CRYSTAL,
                        pressProgress = 0f,
                        lightState = lightState
                    )
                } else {
                    Modifier.appleFrostedEdgeIllumination(
                        shape = frameShape,
                        isAmoled = isAmoled,
                        borderWidth = 0.7.dp,
                        showBodySheen = false,
                        showInnerTopGlow = true
                    )
                }
            )
    ) {
        // 1. Zero-recomposition draw-phase moonlight crystal sheen while gathering!
        if (isFetching || posterReveal.value < 0.99f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val phase = sheenPhaseProvider()
                val prox = (1f - (abs(phase - slotNormX) / 0.38f)).coerceIn(0f, 1f)
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.05f + prox * 0.15f),
                            seasonHighlight.copy(alpha = 0.03f + prox * 0.22f),
                            Color.Transparent
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    )
                )
            }
        }

        // 2. Real HD Movie Poster (or refined editorial typographic fallback if poster URL missing)
        if (pick != null) {
            val item = pick.mediaItem
            val artwork = item.posterUrl ?: item.backdropUrl
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = posterReveal.value.coerceIn(0f, 1f) }
            ) {
                if (!artwork.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(artwork)
                            .size(240, 360)
                            .crossfade(true)
                            .build(),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Editorial fallback card when TMDB title has no poster artwork
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to seasonHighlight.copy(alpha = 0.18f),
                                    0.55f to Color(0xFF141821),
                                    1.0f to Color(0xFF0B0D12)
                                )
                            )
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.year?.toString().orEmpty(),
                            style = AppTypography.labelSmall.copy(
                                fontSize = 11.sp,
                                color = seasonHighlight.copy(alpha = 0.62f)
                            ).tabularNumbers()
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.56f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.86f)
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 7.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = item.title,
                        style = AppTypography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EuthopiarColors.TextWhite96
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                item.rating?.takeIf { it != "0.0" }?.let { score ->
                    val tagShape = RoundedCornerShape(6.dp)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .clip(tagShape)
                            .background(Color.Black.copy(alpha = 0.68f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.16f), tagShape)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "★ $score",
                            style = AppTypography.labelSmall.copy(
                                fontSize = 8.8.sp,
                                color = EuthopiarColors.TextWhite96
                            ).tabularNumbers()
                        )
                    }
                }
            }
        }

        // 3. Soft moonlight sheen flash as each poster blooms in
        if (bloomFlash.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(seasonHighlight.copy(alpha = bloomFlash.value))
            )
        }
    }
}

@Composable
private fun RefinementGlassDock(
    isRefreshing: Boolean,
    onRefine: (RefinementShift) -> Unit,
    modifier: Modifier = Modifier
) {
    val dockShape = RoundedCornerShape(15.dp)
    val shifts = RefinementShift.entries

    Row(
        modifier = modifier
            .height(44.dp)
            .recommenderAtmosphericGlass(
                shape = dockShape,
                cornerRadius = 15.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        shifts.forEachIndexed { idx, shift ->
            val weight = when (shift) {
                RefinementShift.DEEPER_CUTS -> 1.28f
                RefinementShift.FRESH_WAVE -> 1.06f
                else -> 0.92f
            }
            val cellShape = when (idx) {
                0 -> RoundedCornerShape(topStart = 15.dp, bottomStart = 15.dp)
                shifts.lastIndex -> RoundedCornerShape(topEnd = 15.dp, bottomEnd = 15.dp)
                else -> RoundedCornerShape(0.dp)
            }

            Box(
                modifier = Modifier
                    .weight(weight)
                    .fillMaxHeight()
                    .clip(cellShape)
                    .adaptiveGlassPressable(
                        enabled = !isRefreshing,
                        liquidSwellScale = 1.035f,
                        frostedScaleDown = 0.965f,
                        role = Role.Button,
                        onClickLabel = shift.label,
                        onClick = { onRefine(shift) }
                    )
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = shift.label,
                    style = AppTypography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isRefreshing) EuthopiarColors.TextWhite38 else EuthopiarColors.TextWhite96
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (idx < shifts.lastIndex) {
                Box(
                    modifier = Modifier
                        .width(Dimens.HairlineWidth)
                        .height(20.dp)
                        .background(EuthopiarColors.HairlineDivider)
                )
            }
        }
    }
}

@Composable
private fun FocusedPickGlassPanel(
    pick: CuratedPick,
    pickIndex: Int,
    totalPicks: Int,
    isBookmarked: Boolean,
    isCompactHeight: Boolean,
    onWatch: () -> Unit,
    onToggleBookmark: () -> Unit,
    onMoreLikeThis: () -> Unit,
    onDismiss: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val item = pick.mediaItem
    val panelShape = RoundedCornerShape(22.dp)

    val bookmarkPop = remember { Animatable(1f) }
    LaunchedEffect(isBookmarked) {
        if (!reduceMotion) {
            bookmarkPop.snapTo(0.84f)
            bookmarkPop.animateTo(1f, spring(dampingRatio = 0.48f, stiffness = 520f))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .recommenderAtmosphericGlass(
                shape = panelShape,
                cornerRadius = 22.dp,
                elevated = true
            )
            .padding(
                horizontal = 18.dp,
                vertical = if (isCompactHeight) 12.dp else 15.dp
            ),
        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp)
    ) {
        // Subtle architectural hairline progress ticks (silently signals swipeable picks — zero pills!)
        if (totalPicks > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until totalPicks) {
                    val active = i == pickIndex
                    val tickWidth by animateDpAsState(
                        targetValue = if (active) 22.dp else 8.dp,
                        animationSpec = if (reduceMotion) snap() else tween(200, easing = Motion.EaseOutQuint),
                        label = "pickTickWidth_$i"
                    )
                    Box(
                        modifier = Modifier
                            .width(tickWidth)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color.White.copy(alpha = if (active) 0.85f else 0.22f))
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val typeLabel = when (item.type) {
                    MediaType.TV_SERIES -> stringResource(R.string.search_type_series)
                    MediaType.ANIME -> stringResource(R.string.search_type_anime)
                    else -> stringResource(R.string.library_type_movie)
                }
                val meta = listOfNotNull(
                    item.year?.toString(),
                    typeLabel,
                    item.rating?.takeIf { it != "0.0" }?.let { "★ $it" },
                    "${pickIndex + 1}/$totalPicks"
                ).joinToString(" · ")

                Text(
                    text = meta,
                    style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite54).tabularNumbers()
                )
                Text(
                    text = item.title,
                    style = AppTypography.titleMedium.copy(
                        fontSize = if (isCompactHeight) 17.sp else 19.sp,
                        lineHeight = if (isCompactHeight) 21.sp else 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EuthopiarColors.TextWhite96
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Clear "Not interested / Hide" icon (paired with Undo toast so accidental taps are reversible!)
            RecommenderGlassIconTile(
                onClick = onDismiss,
                hazeState = null,
                size = 34.dp,
                cornerRadius = 10.dp,
                onClickLabel = stringResource(R.string.recommender_hide_title_desc, item.title)
            ) {
                Icon(
                    imageVector = Icons.Outlined.VisibilityOff,
                    contentDescription = stringResource(R.string.recommender_hide_desc),
                    tint = EuthopiarColors.TextWhite72,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        Text(
            text = pick.reason,
            style = AppTypography.bodyMedium.copy(
                fontSize = 13.5.sp,
                lineHeight = 18.5.sp,
                color = EuthopiarColors.TextWhite82
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(1.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RecommenderGlassButton(
                onClick = onWatch,
                hazeState = null,
                height = if (isCompactHeight) 42.dp else 46.dp,
                cornerRadius = 13.dp,
                variant = LiquidGlassVariant.PROMINENT_LIGHT,
                modifier = Modifier.weight(1f),
                onClickLabel = stringResource(R.string.recommender_watch_title_desc, item.title)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF0A0B0E),
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = stringResource(R.string.recommender_watch),
                        style = AppTypography.labelLarge.copy(
                            color = Color(0xFF0A0B0E),
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1
                    )
                }
            }

            RecommenderGlassIconTile(
                onClick = onToggleBookmark,
                hazeState = null,
                size = if (isCompactHeight) 42.dp else 46.dp,
                cornerRadius = 13.dp,
                onClickLabel = stringResource(
                    if (isBookmarked) R.string.recommender_remove_bookmark_desc
                    else R.string.recommender_save_watchlist_desc
                )
            ) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.recommender_save_desc),
                    tint = EuthopiarColors.TextWhite96,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            scaleX = bookmarkPop.value
                            scaleY = bookmarkPop.value
                        }
                )
            }

            RecommenderGlassButton(
                onClick = onMoreLikeThis,
                hazeState = null,
                height = if (isCompactHeight) 42.dp else 46.dp,
                cornerRadius = 13.dp,
                contentPadding = PaddingValues(horizontal = 14.dp),
                onClickLabel = stringResource(R.string.recommender_more_like_title_desc, item.title)
            ) {
                Text(
                    text = stringResource(R.string.details_tab_more_like_this),
                    style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite96),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ============================================================================
// ZERO-LAG IN-SCREEN LIQUID / FROSTED GLASS FILTERS SHEET
// ============================================================================

@Composable
private fun MoodFiltersSheet(
    moodState: RecommenderMoodState,
    tasteProfile: UserTasteProfile,
    useInlineOverlay: Boolean = true,
    onFormatSelected: (MediaFormatFilter) -> Unit,
    onEraSelected: (EraFilter) -> Unit,
    onRuntimeSelected: (RuntimeFilter) -> Unit,
    onMindBendChanged: (Float) -> Unit,
    onDiscoveryChanged: (Float) -> Unit,
    onBlendHistoryChanged: (Boolean) -> Unit,
    onExcludeWatchedChanged: (Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    RecommenderAdaptiveSheet(
        onDismiss = onDismiss,
        useInlineOverlay = useInlineOverlay
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing20)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.recommender_filters),
                    style = AppTypography.titleMedium.copy(fontSize = 19.sp, color = EuthopiarColors.TextWhite96)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (moodState.activeFilterCount > 0) {
                        RecommenderGlassButton(
                            onClick = onReset,
                            hazeState = null,
                            height = 36.dp,
                            cornerRadius = 10.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            onClickLabel = stringResource(R.string.recommender_reset_filters_desc)
                        ) {
                            Text(
                                text = stringResource(R.string.recommender_reset),
                                style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite82)
                            )
                        }
                    }
                    val closeLabel = stringResource(R.string.recommender_close)
                    RecommenderGlassIconTile(
                        onClick = onDismiss,
                        hazeState = null,
                        size = 36.dp,
                        cornerRadius = 11.dp,
                        onClickLabel = closeLabel
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = closeLabel,
                            tint = EuthopiarColors.TextWhite88,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            val formatLabelMap = MediaFormatFilter.entries.associateWith { stringResource(it.labelRes) }
            FilterSegmentedGroup(
                label = stringResource(R.string.recommender_filter_format),
                options = MediaFormatFilter.entries,
                selected = moodState.format,
                optionLabel = { formatLabelMap[it] ?: it.label },
                onSelect = onFormatSelected
            )

            val anyLabel = stringResource(R.string.recommender_filter_any)
            val eraLabelMap = EraFilter.entries.associateWith {
                if (it == EraFilter.ANY) anyLabel else it.labelRes?.let { res -> stringResource(res) } ?: it.label
            }
            FilterSegmentedGroup(
                label = stringResource(R.string.recommender_filter_era),
                options = EraFilter.entries,
                selected = moodState.era,
                optionLabel = { eraLabelMap[it] ?: it.label },
                onSelect = onEraSelected
            )

            val runtimeLabelMap = RuntimeFilter.entries.associateWith {
                if (it == RuntimeFilter.ANY) anyLabel else stringResource(it.labelRes)
            }
            FilterSegmentedGroup(
                label = stringResource(R.string.recommender_filter_length),
                options = RuntimeFilter.entries,
                selected = moodState.runtime,
                optionLabel = { runtimeLabelMap[it] ?: it.label },
                onSelect = onRuntimeSelected
            )

            QuietSliderRow(
                left = stringResource(R.string.recommender_slider_grounded),
                right = stringResource(R.string.recommender_slider_mind_bending),
                value = moodState.mindBend,
                onValueChange = onMindBendChanged
            )

            QuietSliderRow(
                left = stringResource(R.string.recommender_slider_well_known),
                right = stringResource(R.string.recommender_slider_hidden_gems),
                value = moodState.discoveryDepth,
                onValueChange = onDiscoveryChanged
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimens.HairlineWidth)
                    .background(EuthopiarColors.HairlineDividerSubtle)
            )

            val count = tasteProfile.totalHistorySignals
            QuietSwitchRow(
                title = stringResource(R.string.recommender_use_history_title),
                subtitle = when {
                    count == 1 -> stringResource(R.string.recommender_history_one_title)
                    count > 1 -> stringResource(R.string.recommender_history_many_titles, count)
                    else -> stringResource(R.string.recommender_history_learns_subtitle)
                },
                checked = moodState.blendWatchHistory,
                onCheckedChange = onBlendHistoryChanged
            )

            QuietSwitchRow(
                title = stringResource(R.string.recommender_hide_watched_title),
                subtitle = stringResource(R.string.recommender_hide_watched_subtitle),
                checked = moodState.excludeAlreadyWatched,
                onCheckedChange = onExcludeWatchedChanged
            )
        }
    }
}

@Composable
private fun <T> FilterSegmentedGroup(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite54)
        )
        RecommenderSegmentedGlassBar(
            options = options,
            selected = selected,
            optionLabel = optionLabel,
            onSelect = onSelect,
            height = 40.dp,
            trackCornerRadius = 12.dp
        )
    }
}

@Composable
private fun QuietSliderRow(
    left: String,
    right: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = left, style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite54))
            Text(text = right, style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite54))
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White.copy(alpha = 0.60f),
                inactiveTrackColor = Color.White.copy(alpha = 0.14f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        )
    }
}

@Composable
private fun QuietSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(text = title, style = AppTypography.labelLarge.copy(fontSize = 14.sp, color = EuthopiarColors.TextWhite96))
            Text(text = subtitle, style = AppTypography.labelSmall.copy(color = EuthopiarColors.TextWhite54))
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0A0B0E),
                checkedTrackColor = Color.White,
                uncheckedThumbColor = EuthopiarColors.TextWhite72,
                uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
                uncheckedBorderColor = EuthopiarColors.HairlineDivider
            )
        )
    }
}

// ============================================================================
// LIQUID / FROSTED GLASS ERROR RECOVERY
// ============================================================================

@Composable
private fun ErrorStage(
    message: String,
    needsKeySetup: Boolean,
    onRetry: () -> Unit,
    onOpenKeySetup: () -> Unit,
    onBackToComposer: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacing24),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = Dimens.maxDialogWidth)
                .fillMaxWidth()
                .recommenderAtmosphericGlass(
                    shape = ShapeL,
                    cornerRadius = EuthopiarRadii.l,
                    elevated = true
                )
                .padding(Dimens.spacing24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.recommender_error_title),
                style = AppTypography.titleMedium.copy(color = EuthopiarColors.TextWhite96)
            )
            Text(
                text = message,
                style = AppTypography.bodyMedium.copy(fontSize = 13.5.sp, color = EuthopiarColors.TextWhite72),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (needsKeySetup) {
                    RecommenderGlassButton(
                        onClick = onOpenKeySetup,
                        hazeState = null,
                        height = 46.dp,
                        cornerRadius = 13.dp,
                        variant = LiquidGlassVariant.PROMINENT_LIGHT,
                        modifier = Modifier.weight(1f),
                        onClickLabel = stringResource(R.string.recommender_key_settings_desc)
                    ) {
                        Text(
                            text = stringResource(R.string.recommender_key_and_models),
                            style = AppTypography.labelLarge.copy(color = Color(0xFF0A0B0E))
                        )
                    }
                }

                val tryAgainLabel = stringResource(R.string.search_try_again)
                RecommenderGlassButton(
                    onClick = onRetry,
                    hazeState = null,
                    height = 46.dp,
                    cornerRadius = 13.dp,
                    variant = if (needsKeySetup) LiquidGlassVariant.DARK_CRYSTAL else LiquidGlassVariant.PROMINENT_LIGHT,
                    modifier = Modifier.weight(1f),
                    onClickLabel = tryAgainLabel
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = if (needsKeySetup) EuthopiarColors.TextWhite96 else Color(0xFF0A0B0E),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = tryAgainLabel,
                            style = AppTypography.labelLarge.copy(
                                color = if (needsKeySetup) EuthopiarColors.TextWhite96 else Color(0xFF0A0B0E)
                            )
                        )
                    }
                }
            }

            val backLabel = stringResource(R.string.onboarding_back)
            RecommenderGlassButton(
                onClick = onBackToComposer,
                hazeState = null,
                height = 38.dp,
                cornerRadius = 11.dp,
                contentPadding = PaddingValues(horizontal = 20.dp),
                onClickLabel = backLabel
            ) {
                Text(
                    text = backLabel,
                    style = AppTypography.labelMedium.copy(color = EuthopiarColors.TextWhite72)
                )
            }
        }
    }
}

private fun parseOptionalHexColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    return try {
        Color(android.graphics.Color.parseColor(hex.trim()))
    } catch (_: Exception) {
        null
    }
}
