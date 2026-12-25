package com.kuneplay.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Forward30
import androidx.compose.material.icons.outlined.Forward5
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Replay30
import androidx.compose.material.icons.outlined.Replay5
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil3.compose.AsyncImage
import com.kuneplay.app.R
import com.kuneplay.app.ui.components.Dot
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.HairlineWidth
import com.kuneplay.app.ui.theme.ImdbGold
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.ShapeXS
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.originPopoverReveal
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.tabularNumbers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Formats milliseconds to "MM:SS" or "H:MM:SS" timecode.
 * If forceHours is true or hours > 0, formats as "H:MM:SS" (or "0:MM:SS") to ensure stable character width.
 */
fun formatTimecode(millis: Long, forceHours: Boolean = false): String {
    val totalSeconds = (millis / 1000).coerceAtLeast(0)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0 || forceHours) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}

/**
 * Top Scrim Gradient (Section 1):
 * Black ~55% at top edge fading to 0 by 30% of screen height.
 */
@Composable
fun PlayerTopGradient(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)),
        exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.35f)
                .background(PlayerTokens.TopScrim)
        )
    }
}

/**
 * Bottom Scrim Gradient (Section 1):
 * Black fading from 0 at ~50% height to ~78% at bottom edge.
 */
@Composable
fun PlayerBottomGradient(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)),
        exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .background(PlayerTokens.BottomScrim)
        )
    }
}

/**
 * Top Header (Section 3.1):
 * Left: 44 dp circle in Video-Overlay Glass, back arrow outline 22 dp.
 * 12 dp gap. Title block: title (15 sp medium), subtitle (12 sp).
 * Right: row of 44 dp circular Video-Overlay Glass buttons (10 dp gap):
 * extra button (group/watch-together), PiP, Cast, Screen Lock.
 * Outline icons only at 20 dp.
 * Motion: 200 ms ease-out (fade in + 8 dp slide down), 180 ms ease-in (fade out + 8 dp slide up).
 */
@Composable
fun PlayerTopBar(
    visible: Boolean,
    isScrubbing: Boolean,
    title: String,
    subtitle: String?,
    isTvSeries: Boolean,
    isLiveStream: Boolean = false,
    seasonNumber: Int?,
    episodeNumber: Int?,
    isEpisodeSelectorOpen: Boolean = false,
    isOfflinePlayback: Boolean = false,
    selectedServer: ServerSourceOption? = null,
    isScreenLocked: Boolean = false,
    onToggleLock: (() -> Unit)? = null,
    onServerClick: () -> Unit = {},
    onToggleEpisodeSelector: () -> Unit = {},
    onAudioSubtitlesClick: () -> Unit = {},
    onCastClick: () -> Unit = {},
    onOverflowClick: () -> Unit = {},
    isPipSupported: Boolean = false,
    onEnterPip: (() -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    val scrubAlpha by animateFloatAsState(
        targetValue = if (isScrubbing) 0.04f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(150),
        label = "topBarScrubAlpha"
    )

    val enterTransition = remember(reduceMotion, density) {
        if (reduceMotion) {
            fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            val slidePx = with(density) { PlayerTokens.ControlsSlideOffset.roundToPx() }
            slideInVertically(
                initialOffsetY = { -slidePx },
                animationSpec = tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)
            ) + fadeIn(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut))
        }
    }

    val exitTransition = remember(reduceMotion, density) {
        if (reduceMotion) {
            fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
        } else {
            val slidePx = with(density) { PlayerTokens.ControlsSlideOffset.roundToPx() }
            slideOutVertically(
                targetOffsetY = { -slidePx },
                animationSpec = tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)
            ) + fadeOut(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn))
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(horizontal = Dimens.spacing24, vertical = Dimens.spacing12)
                .graphicsLayer { alpha = scrubAlpha },
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Back button (44dp visual glass circle inside 48dp hit target)
            val backPressState = rememberLiquidPressState()
            val backPressProgress = animateLiquidPressProgress(backPressState.isPressed)
            Box(
                modifier = Modifier
                    .size(Dimens.minTouchTarget)
                    .playerPressable(
                        pressState = backPressState,
                        liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                        role = Role.Button,
                        onClickLabel = "Back",
                        onClick = onBack
                    )
                    .tvFocusable(shape = PlayerTokens.RadiusCircle),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(PlayerTokens.SizeHeaderButton)
                        .videoOverlayGlass(
                            shape = PlayerTokens.RadiusCircle,
                            pressState = backPressState,
                            pressProgress = backPressProgress
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.onboarding_back),
                        tint = Color.White,
                        modifier = Modifier.size(PlayerTokens.IconBackArrow)
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            // Title block (15 sp medium, 12 sp subtitle)
            Column(
                modifier = Modifier.weight(1f, fill = true)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = PlayerTokens.HeaderTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isLiveStream) {
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Box(
                            modifier = Modifier
                                .clip(PlayerTokens.RadiusPill)
                                .background(Accent)
                                .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2)
                        ) {
                            Text(
                                text = stringResource(R.string.player_live_badge),
                                color = Color.White,
                                style = AppTypography.badge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Subtitle: S1 E4 / episode title / server / quality
                val metaParts = mutableListOf<String>()
                if (isTvSeries) {
                    val s = seasonNumber ?: 1
                    val e = episodeNumber ?: 1
                    metaParts.add("S$s E$e")
                }
                if (!subtitle.isNullOrBlank() && !metaParts.contains(subtitle)) {
                    metaParts.add(subtitle)
                }
                selectedServer?.serverName?.let { sName ->
                    if (sName.isNotBlank() && !metaParts.contains(sName)) {
                        metaParts.add(sName)
                    }
                }
                selectedServer?.resolutionLabel?.let { res ->
                    if (res.isNotBlank()) metaParts.add(res)
                }

                val subtitleLine = metaParts.joinToString(" — ")
                if (subtitleLine.isNotBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing2))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = subtitleLine,
                            style = PlayerTokens.HeaderSubtitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isOfflinePlayback) {
                            Spacer(modifier = Modifier.width(Dimens.spacing8))
                            Box(
                                modifier = Modifier
                                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                                    .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.DownloadDone,
                                        contentDescription = stringResource(R.string.player_offline_desc),
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconXS)
                                    )
                                    Spacer(modifier = Modifier.width(Dimens.spacing4))
                                    Text(
                                        text = stringResource(R.string.player_offline_badge),
                                        style = PlayerTokens.TooltipLabel,
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            // Right: Row of 44dp circular Video-Overlay Glass buttons inside 48dp hit targets
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                if (isPipSupported && onEnterPip != null) {
                    val pipPressState = rememberLiquidPressState()
                    val pipPressProgress = animateLiquidPressProgress(pipPressState.isPressed)
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .playerPressable(
                                pressState = pipPressState,
                                liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                                role = Role.Button,
                                onClickLabel = "Picture in Picture",
                                onClick = onEnterPip
                            )
                            .tvFocusable(shape = PlayerTokens.RadiusCircle),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(PlayerTokens.SizeHeaderButton)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusCircle,
                                    pressState = pipPressState,
                                    pressProgress = pipPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_player_pip),
                                contentDescription = stringResource(R.string.player_pip_desc),
                                tint = Color.White,
                                modifier = Modifier.size(PlayerTokens.IconHeader)
                            )
                        }
                    }
                }

                val castPressState = rememberLiquidPressState()
                val castPressProgress = animateLiquidPressProgress(castPressState.isPressed)
                val castExternalDesc = stringResource(R.string.player_cast_external_desc)
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .playerPressable(
                            pressState = castPressState,
                            liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                            role = Role.Button,
                            onClickLabel = castExternalDesc,
                            onClick = onCastClick
                        )
                        .tvFocusable(shape = PlayerTokens.RadiusCircle),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(PlayerTokens.SizeHeaderButton)
                            .videoOverlayGlass(
                                shape = PlayerTokens.RadiusCircle,
                                pressState = castPressState,
                                pressProgress = castPressProgress
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_player_cast),
                            contentDescription = castExternalDesc,
                            tint = Color.White,
                            modifier = Modifier.size(PlayerTokens.IconHeader)
                        )
                    }
                }

                if (onToggleLock != null) {
                    val lockPressState = rememberLiquidPressState()
                    val lockPressProgress = animateLiquidPressProgress(lockPressState.isPressed)
                    val lockToggleDesc = stringResource(
                        if (isScreenLocked) R.string.player_unlock_desc else R.string.player_lock_desc
                    )
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .playerPressable(
                                pressState = lockPressState,
                                liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                                role = Role.Button,
                                onClickLabel = lockToggleDesc,
                                onClick = onToggleLock
                            )
                            .tvFocusable(shape = PlayerTokens.RadiusCircle),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(PlayerTokens.SizeHeaderButton)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusCircle,
                                    pressState = lockPressState,
                                    pressProgress = lockPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(
                                    id = if (isScreenLocked) R.drawable.ic_player_unlock else R.drawable.ic_player_lock
                                ),
                                contentDescription = lockToggleDesc,
                                tint = Color.White,
                                modifier = Modifier.size(PlayerTokens.IconHeader)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Center Playback Cluster (Section 3.2 & 3.3):
 * Horizontally centered at ~43% height.
 * Three elements: Rewind 10s (56 dp glass), Play/Pause (76 dp solid white circle), Forward 10s (56 dp glass).
 * Portrait: Play 68 dp, side buttons 48 dp, gaps 32 dp.
 * Buffering: thin spinner (2.5 dp stroke, 36 dp arc, 1.1s linear), 76 dp faint outer ring. Rewind/forward dim to 40%.
 */
@Composable
fun PlayerCenterCluster(
    visible: Boolean,
    isScrubbing: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    isBuffering: Boolean,
    seekIntervalSeconds: Int,
    isLiveStream: Boolean = false,
    hasPreviousEpisode: Boolean = false,
    hasNextEpisode: Boolean = false,
    onPreviousEpisode: () -> Unit = {},
    onNextEpisode: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSeekRelative: (deltaMs: Long) -> Unit,
    onTryAnotherSource: (() -> Unit)? = null,
    playPauseFocusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    isP2p: Boolean = false,
    p2pPhaseLabel: String? = null,
    p2pPeers: Int = 0,
    p2pSeeds: Int = 0,
    p2pDownloadSpeed: Long = 0L,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.screenHeightDp > configuration.screenWidthDp
    val isSpinning = isLoading || isBuffering
    val reduceMotion = LocalReduceMotion.current

    val playSize = if (isPortrait) PlayerTokens.SizePlayPausePortrait else PlayerTokens.SizePlayPauseLandscape
    val sideSize = if (isPortrait) PlayerTokens.SizeSeekButtonPortrait else PlayerTokens.SizeSeekButtonLandscape
    val episodeNavSize = if (isPortrait) PlayerTokens.SizeEpisodeNavPortrait else PlayerTokens.SizeEpisodeNavLandscape
    val hasEpisodeNav = !isLiveStream && (hasPreviousEpisode || hasNextEpisode)
    val gap = when {
        isPortrait -> 20.dp
        hasEpisodeNav -> 32.dp
        else -> 44.dp
    }
    val epNavGap = if (isPortrait) 26.dp else 40.dp

    val scrubAlpha by animateFloatAsState(
        targetValue = if (isScrubbing) 0.04f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(150),
        label = "centerScrubAlpha"
    )

    // Delay showing buffering spinner by 300 ms to prevent flashing on sub-second stalls
    var showBufferingSpinner by remember { mutableStateOf(false) }
    LaunchedEffect(isSpinning) {
        if (isSpinning) {
            delay(PlayerTokens.BufferingDelayMs)
            showBufferingSpinner = true
        } else {
            showBufferingSpinner = false
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.ControlsShowDuration)),
        exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.ControlsHideDuration)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .wrapContentSize()
                .graphicsLayer { alpha = scrubAlpha },
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                if (!isLiveStream) {
                    if (hasPreviousEpisode) {
                        val prevPressState = rememberLiquidPressState()
                        val prevPressProgress = animateLiquidPressProgress(prevPressState.isPressed, enabled = !isSpinning)
                        val prevEpDesc = stringResource(R.string.player_prev_episode_desc)
                        val prevAlpha by animateFloatAsState(
                            targetValue = if (isSpinning) 0.40f else 0.85f,
                            animationSpec = if (reduceMotion) snap() else tween(PlayerTokens.ReduceMotionFadeInMs),
                            label = "prevEpAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .size(episodeNavSize)
                                .graphicsLayer { alpha = prevAlpha }
                                .playerPressable(
                                    enabled = !isSpinning,
                                    pressState = prevPressState,
                                    liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                                    role = Role.Button,
                                    onClickLabel = prevEpDesc,
                                    onClick = onPreviousEpisode
                                )
                                .tvFocusable(shape = PlayerTokens.RadiusCircle)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusCircle,
                                    pressState = prevPressState,
                                    pressProgress = prevPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SkipPrevious,
                                contentDescription = prevEpDesc,
                                tint = Color.White,
                                modifier = Modifier.size(PlayerTokens.IconEpisodeNav)
                            )
                        }
                        Spacer(modifier = Modifier.width(epNavGap))
                    } else if (hasNextEpisode) {
                        Spacer(modifier = Modifier.size(episodeNavSize))
                        Spacer(modifier = Modifier.width(epNavGap))
                    }

                    // Rewind 10 seconds button (56 dp circle, rotates 20 deg on tap)
                    SeekIntervalButton(
                        isForward = false,
                        size = sideSize,
                        intervalSeconds = seekIntervalSeconds,
                        dimmed = isSpinning,
                        onClick = { onSeekRelative(-seekIntervalSeconds * 1000L) }
                    )
                    Spacer(modifier = Modifier.width(gap))
                }

                // Play / Pause / Buffering Primary Button
                Box(
                    modifier = Modifier.size(playSize),
                    contentAlignment = Alignment.Center
                ) {
                    // Faint outer ring while buffering (76 dp, white 14%, 1 dp)
                    if (showBufferingSpinner) {
                        Box(
                            modifier = Modifier
                                .size(playSize)
                                .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        )
                    }

                    // Solid White Play/Pause Circle (THE ONLY solid white element)
                    val playPauseLabel = stringResource(
                        if (isPlaying) R.string.library_action_pause else R.string.details_play
                    )
                    Box(
                        modifier = Modifier
                            .size(playSize)
                            .playerPressable(
                                enabled = !showBufferingSpinner,
                                isWhiteElement = true,
                                role = Role.Button,
                                onClickLabel = playPauseLabel,
                                onClick = onTogglePlayPause
                            )
                            .tvFocusable(shape = CircleShape)
                            .then(if (playPauseFocusRequester != null) Modifier.focusRequester(playPauseFocusRequester) else Modifier)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        if (showBufferingSpinner) {
                            // Thin spinner: 2.5 dp stroke, 36 dp arc, linear 1.1s rotation
                            BufferingSpinnerArc()
                        } else {
                            // Play/Pause crossfade (160 ms with 90%->100% scale on incoming icon)
                            AnimatedContent(
                                targetState = isPlaying,
                                transitionSpec = {
                                    (fadeIn(tween(PlayerTokens.PlayPauseCrossfadeMs)) + scaleIn(tween(PlayerTokens.PlayPauseCrossfadeMs), initialScale = 0.90f))
                                        .togetherWith(fadeOut(tween(PlayerTokens.PlayPauseCrossfadeMs)))
                                },
                                label = "PlayPauseMorph"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) LucideIcons.Pause else LucideIcons.Play,
                                    contentDescription = stringResource(
                                        if (playing) R.string.library_action_pause else R.string.details_play
                                    ),
                                    tint = PlayerTokens.LabelDark,
                                    modifier = Modifier.size(PlayerTokens.IconPlayPause)
                                )
                            }
                        }
                    }
                }

                if (!isLiveStream) {
                    Spacer(modifier = Modifier.width(gap))
                    // Forward 10 seconds button (56 dp circle, rotates 20 deg on tap)
                    SeekIntervalButton(
                        isForward = true,
                        size = sideSize,
                        intervalSeconds = seekIntervalSeconds,
                        dimmed = isSpinning,
                        onClick = { onSeekRelative(seekIntervalSeconds * 1000L) }
                    )

                    if (hasNextEpisode) {
                        Spacer(modifier = Modifier.width(epNavGap))
                        val nextPressState = rememberLiquidPressState()
                        val nextPressProgress = animateLiquidPressProgress(nextPressState.isPressed, enabled = !isSpinning)
                        val nextEpDesc = stringResource(R.string.player_next_episode_desc)
                        val nextAlpha by animateFloatAsState(
                            targetValue = if (isSpinning) 0.40f else 0.85f,
                            animationSpec = if (reduceMotion) snap() else tween(PlayerTokens.ReduceMotionFadeInMs),
                            label = "nextEpAlpha"
                        )
                        Box(
                            modifier = Modifier
                                .size(episodeNavSize)
                                .graphicsLayer { alpha = nextAlpha }
                                .playerPressable(
                                    enabled = !isSpinning,
                                    pressState = nextPressState,
                                    liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                                    role = Role.Button,
                                    onClickLabel = nextEpDesc,
                                    onClick = onNextEpisode
                                )
                                .tvFocusable(shape = PlayerTokens.RadiusCircle)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusCircle,
                                    pressState = nextPressState,
                                    pressProgress = nextPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SkipNext,
                                contentDescription = nextEpDesc,
                                tint = Color.White,
                                modifier = Modifier.size(PlayerTokens.IconEpisodeNav)
                            )
                        }
                    } else if (hasPreviousEpisode) {
                        Spacer(modifier = Modifier.width(epNavGap))
                        Spacer(modifier = Modifier.size(episodeNavSize))
                    }
                }
            }

            if (showBufferingSpinner && isP2p) {
                    Spacer(modifier = Modifier.height(16.dp))
                    P2pSwarmTelemetryBadge(
                        phaseLabel = p2pPhaseLabel,
                        peers = p2pPeers,
                        seeds = p2pSeeds,
                        downloadSpeed = p2pDownloadSpeed
                    )
                }
            }
        }
    }
}

/**
 * 20-degree feedback rotation on seek button taps.
 */
@Composable
private fun SeekIntervalButton(
    isForward: Boolean,
    size: androidx.compose.ui.unit.Dp,
    intervalSeconds: Int,
    dimmed: Boolean,
    onClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }
    val reduceMotion = LocalReduceMotion.current

    val icon = when (intervalSeconds) {
        5 -> if (isForward) Icons.Outlined.Forward5 else Icons.Outlined.Replay5
        30 -> if (isForward) Icons.Outlined.Forward30 else Icons.Outlined.Replay30
        else -> if (isForward) Icons.Outlined.Forward10 else Icons.Outlined.Replay10
    }

    val alpha by animateFloatAsState(
        targetValue = if (dimmed) 0.40f else 1f,
        animationSpec = if (reduceMotion) snap() else tween(PlayerTokens.BufferingFadeMs),
        label = "seekDimmedAlpha"
    )

    val labelText = stringResource(
        if (isForward) R.string.player_forward_seconds_desc else R.string.player_rewind_seconds_desc,
        intervalSeconds
    )
    val shortLabel = if (isForward) "Forward ${intervalSeconds}s" else "Rewind ${intervalSeconds}s"

    val seekPressState = rememberLiquidPressState()
    val seekPressProgress = animateLiquidPressProgress(seekPressState.isPressed, enabled = !dimmed)

    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                clip = false
                this.alpha = alpha
            }
            .playerPressable(
                enabled = !dimmed,
                pressState = seekPressState,
                liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                role = Role.Button,
                onClickLabel = labelText,
                onClick = {
                    if (!reduceMotion) {
                        scope.launch {
                            val targetDeg = if (isForward) PlayerTokens.SeekRotateDegrees else -PlayerTokens.SeekRotateDegrees
                            rotation.animateTo(targetDeg, tween(100, easing = PlayerTokens.EaseOut))
                            rotation.animateTo(0f, tween(100, easing = PlayerTokens.EaseIn))
                        }
                    }
                    onClick()
                }
            )
            .tvFocusable(shape = PlayerTokens.RadiusCircle)
            .videoOverlayGlass(
                shape = PlayerTokens.RadiusCircle,
                pressState = seekPressState,
                pressProgress = seekPressProgress
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = shortLabel,
            tint = Color.White,
            modifier = Modifier
                .size(PlayerTokens.IconSeekButton)
                .graphicsLayer { rotationZ = rotation.value }
        )
    }
}

/**
 * Thin buffering spinner (2.5 dp stroke, 36 dp arc, 1.1s linear rotation).
 */
@Composable
fun BufferingSpinnerArc(
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val angle = if (reduceMotion) {
        0f
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "bufferingSpinner")
        val anim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(PlayerTokens.BufferingCycleMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "spinnerAngle"
        )
        anim
    }

    Canvas(modifier = modifier.size(36.dp)) {
        drawArc(
            color = PlayerTokens.LabelDark,
            startAngle = angle,
            sweepAngle = 270f,
            useCenter = false,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Centered 56 dp Video-Overlay Glass Spinner for hidden controls buffering and startup.
 */
@Composable
fun BufferingSpinner(
    isStartup: Boolean = false,
    onTryAnotherSource: (() -> Unit)? = null,
    isP2p: Boolean = false,
    p2pPhaseLabel: String? = null,
    p2pPeers: Int = 0,
    p2pSeeds: Int = 0,
    p2pDownloadSpeed: Long = 0L,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(Dimens.spacing56)
                .videoOverlayGlass(shape = PlayerTokens.RadiusCircle),
            contentAlignment = Alignment.Center
        ) {
            val angle = if (reduceMotion) {
                0f
            } else {
                val infiniteTransition = rememberInfiniteTransition(label = "glassSpinner")
                val anim by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(PlayerTokens.BufferingCycleMs, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "glassSpinnerAngle"
                )
                anim
            }

            Canvas(modifier = Modifier.size(36.dp)) {
                drawArc(
                    color = Color.White.copy(alpha = 0.90f),
                    startAngle = angle,
                    sweepAngle = 270f,
                    useCenter = false,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        if (isP2p) {
            Spacer(modifier = Modifier.height(Dimens.spacing12))
            P2pSwarmTelemetryBadge(
                phaseLabel = p2pPhaseLabel,
                peers = p2pPeers,
                seeds = p2pSeeds,
                downloadSpeed = p2pDownloadSpeed
            )
        }
    }
}

@Composable
fun P2pSwarmTelemetryBadge(
    phaseLabel: String?,
    peers: Int,
    seeds: Int,
    downloadSpeed: Long,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .widthIn(max = 320.dp)
            .videoOverlayGlass(shape = PlayerTokens.RadiusSmall)
            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
        ) {
            val phase = phaseLabel ?: stringResource(R.string.player_torrent_searching)
            Text(
                text = phase,
                style = PlayerTokens.RowMeta.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                ),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val speedStr = com.kuneplay.app.core.p2p.formatP2pSpeed(downloadSpeed)
            Text(
                text = stringResource(R.string.player_torrent_peers_status, peers, seeds, speedStr),
                style = PlayerTokens.RowMeta.copy(fontSize = 11.sp).tabularNumbers(),
                color = EuthopiarColors.TextWhite72,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Liquid Scrubber / Timeline (Section 3.4).
 * Full width between 24 dp side margins (plus insets).
 * Track: 3 dp (grows to 5 dp when touching).
 * Knob: 12 dp white circle (grows to 16 dp when touching).
 * Touch area: 44 dp tall.
 * Tap jumps, drag scrubs and commits on release.
 */
@Composable
fun PlayerScrubber(
    currentPositionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    showRemainingTime: Boolean = true,
    onToggleRemainingTime: () -> Unit = {},
    onScrubStart: (positionMs: Long) -> Unit,
    onScrubProgress: (positionMs: Long) -> Unit,
    onScrubEnd: (positionMs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val effectiveDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val currentEffectiveDuration by rememberUpdatedState(effectiveDuration)
    val currentOnScrubStart by rememberUpdatedState(onScrubStart)
    val currentOnScrubProgress by rememberUpdatedState(onScrubProgress)
    val currentOnScrubEnd by rememberUpdatedState(onScrubEnd)

    val activeFraction = if (isDragging) dragFraction else (currentPositionMs.toFloat() / effectiveDuration).coerceIn(0f, 1f)
    val displayPositionMs = if (isDragging) (dragFraction * effectiveDuration).toLong() else (if (isScrubbing) scrubPositionMs else currentPositionMs)
    val bufferedFraction = (bufferedPositionMs.toFloat() / effectiveDuration).coerceIn(0f, 1f)

    val reduceMotion = LocalReduceMotion.current
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 6.dp else 4.dp,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "timelineTrackHeight"
    )
    val knobSize by animateDpAsState(
        targetValue = if (isDragging) Dimens.spacing16 else Dimens.spacing12,
        animationSpec = if (reduceMotion) snap() else spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "timelineKnobSize"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(PlayerTokens.TouchTargetMin),
        contentAlignment = Alignment.CenterStart
    ) {
        var componentWidthPx by remember { mutableFloatStateOf(0f) }
        var bubbleWidthPx by remember { mutableFloatStateOf(0f) }

        // Dynamic Floating Seek Bubble: tracks thumb position horizontally
        AnimatedVisibility(
            visible = isDragging && componentWidthPx > 0f,
            enter = if (reduceMotion) {
                fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
            } else {
                fadeIn(tween(PlayerTokens.ScrubBadgeEnterMs)) + scaleIn(
                    initialScale = 0.85f,
                    animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMedium)
                )
            },
            exit = if (reduceMotion) {
                fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
            } else {
                fadeOut(tween(PlayerTokens.ScrubBadgeExitMs)) + scaleOut(targetScale = 0.85f)
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .graphicsLayer {
                    val halfWidth = if (bubbleWidthPx > 0f) bubbleWidthPx / 2f else 50.dp.toPx()
                    val thumbXPx = activeFraction * componentWidthPx
                    val minX = 0f
                    val maxX = (componentWidthPx - (if (bubbleWidthPx > 0f) bubbleWidthPx else 100.dp.toPx())).coerceAtLeast(minX)
                    translationX = (thumbXPx - halfWidth).coerceIn(minX, maxX)
                    translationY = (-56).dp.toPx()
                }
        ) {
            val deltaMs = displayPositionMs - currentPositionMs
            val deltaSign = if (deltaMs >= 0) "+" else "-"
            val hasHours = effectiveDuration >= 3600_000L
            val deltaFormatted = "$deltaSign${formatTimecode(Math.abs(deltaMs), forceHours = hasHours)}"

            Box(
                modifier = Modifier
                    .onSizeChanged { bubbleWidthPx = it.width.toFloat() }
                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                    .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = formatTimecode(displayPositionMs, forceHours = hasHours),
                        style = PlayerTokens.ScrubBadgeTime
                    )
                    Text(
                        text = deltaFormatted,
                        style = PlayerTokens.ScrubBadgeOffset
                    )
                }
            }
        }

        val progressDesc = stringResource(
            R.string.player_progress_desc,
            formatTimecode(displayPositionMs),
            formatTimecode(effectiveDuration)
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(PlayerTokens.TouchTargetMin)
                .onSizeChanged { componentWidthPx = it.width.toFloat() }
                .semantics {
                    this.progressBarRangeInfo = ProgressBarRangeInfo(activeFraction, 0f..1f)
                    this.contentDescription = progressDesc
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        isDragging = true
                        val w = size.width.toFloat()
                        dragFraction = if (w > 0f) (down.position.x / w).coerceIn(0f, 1f) else 0f
                        val dur = currentEffectiveDuration
                        val initialTarget = (dragFraction * dur).toLong()
                        currentOnScrubStart(initialTarget)
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            change.consume()
                            val currentW = size.width.toFloat()
                            dragFraction = if (currentW > 0f) (change.position.x / currentW).coerceIn(0f, 1f) else 0f
                            val currentTarget = (dragFraction * currentEffectiveDuration).toLong()
                            currentOnScrubProgress(currentTarget)
                        }

                        isDragging = false
                        val finalTarget = (dragFraction * currentEffectiveDuration).toLong()
                        currentOnScrubEnd(finalTarget)
                    }
                }
        ) {
            val width = size.width
            val centerY = size.height / 2f
            val h = trackHeight.toPx()
            val radius = CornerRadius(h / 2f, h / 2f)

            // Unplayed track (white 18%)
            drawRoundRect(
                color = PlayerTokens.TrackUnplayed,
                topLeft = Offset(0f, centerY - h / 2f),
                size = Size(width, h),
                cornerRadius = radius
            )

            // Buffered range (white 32%)
            if (bufferedFraction > 0f) {
                drawRoundRect(
                    color = PlayerTokens.TrackBuffered,
                    topLeft = Offset(0f, centerY - h / 2f),
                    size = Size(width * bufferedFraction, h),
                    cornerRadius = radius
                )
            }

            // Played range (white 90%)
            val playedWidth = (width * activeFraction).coerceIn(0f, width)
            if (playedWidth > 0f) {
                drawRoundRect(
                    color = PlayerTokens.TrackPlayed,
                    topLeft = Offset(0f, centerY - h / 2f),
                    size = Size(playedWidth, h),
                    cornerRadius = radius
                )
            }

            // Knob: 12 dp white circle (grows to 16 dp)
            val knobR = knobSize.toPx() / 2f
            val knobX = playedWidth.coerceIn(knobR, width - knobR)
            drawCircle(
                color = Color.White,
                radius = knobR,
                center = Offset(knobX, centerY)
            )
        }
    }
}

/**
 * Expandable Action Dock (Section 3.5 & 3.6).
 * Beneath timeline (8 dp gap), 44 dp tall, bare outline icons at 22 dp in 40 dp targets on bottom scrim.
 * Dedicated separate buttons for Audio and Subtitles. Speed & Fit removed (available above timeline).
 * Expander chevron in 32 dp glass circle. Timecode pinned at far right.
 */
@Composable
fun PlayerActionDock(
    isTvSeries: Boolean,
    activeSidePanel: PlayerSidePanelType,
    isEpisodeSelectorOpen: Boolean = false,
    onOpenEpisodes: () -> Unit,
    onOpenSources: () -> Unit,
    onOpenAudio: () -> Unit = {},
    onOpenSubtitles: () -> Unit = {},
    onOpenAudioSubtitles: (() -> Unit)? = null,
    onOpenQuality: (() -> Unit)? = null,
    selectedQuality: VideoQualityOption? = null,
    onOpenTuning: () -> Unit,
    onOpenPip: (() -> Unit)? = null,
    onOpenCast: (() -> Unit)? = null,
    onOpenExternalPlayer: (() -> Unit)? = null,
    onOpenInfo: (() -> Unit)? = null,
    sleepTimerRemainingSeconds: Int? = null,
    currentPositionMs: Long = 0L,
    durationMs: Long = 0L,
    subtitlesActive: Boolean = false,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }
    val reduceMotion = LocalReduceMotion.current

    // Chevron rotation 180 degrees via fluid rotational spring
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "dockChevronRotate"
    )

    // Timecode format: elapsed / total or elapsed / -remaining
    val effectiveDuration = durationMs.coerceAtLeast(1L)
    val remainingMs = (effectiveDuration - currentPositionMs).coerceAtLeast(0L)
    val hasHours = effectiveDuration >= 3600_000L

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(PlayerTokens.TouchTargetMin),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clipToBounds()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing2)
        ) {
            // 1. Audio Button
            DockBareIcon(
                iconRes = R.drawable.ic_player_audio,
                contentDescription = stringResource(R.string.player_audio_tracks_desc),
                hasDot = activeSidePanel == PlayerSidePanelType.AUDIO,
                onClick = {
                    isExpanded = false
                    if (onOpenAudioSubtitles != null) onOpenAudioSubtitles() else onOpenAudio()
                }
            )

            // 2. Subtitles Button
            DockBareIcon(
                iconRes = R.drawable.ic_player_subtitles,
                contentDescription = stringResource(R.string.player_subtitles_desc),
                hasDot = activeSidePanel == PlayerSidePanelType.SUBTITLES || subtitlesActive,
                onClick = {
                    isExpanded = false
                    if (onOpenAudioSubtitles != null) onOpenAudioSubtitles() else onOpenSubtitles()
                }
            )

            // Video Quality Button
            if (onOpenQuality != null) {
                val (qIcon, _) = resolveQualityIconAndLabel(selectedQuality)
                DockBareIcon(
                    iconRes = qIcon,
                    contentDescription = stringResource(R.string.player_video_quality_desc),
                    hasDot = activeSidePanel == PlayerSidePanelType.VIDEO_QUALITY,
                    onClick = {
                        isExpanded = false
                        onOpenQuality()
                    }
                )
            }

            // 3. Sources ("Stream") Button
            DockBareIcon(
                iconRes = R.drawable.ic_player_sources,
                contentDescription = stringResource(R.string.player_stream_sources_desc),
                hasDot = activeSidePanel == PlayerSidePanelType.SOURCES,
                onClick = {
                    isExpanded = false
                    onOpenSources()
                }
            )

            // 4. Episodes (TV Series only, hidden for movies)
            if (isTvSeries) {
                DockBareIcon(
                    iconRes = R.drawable.ic_player_episodes,
                    contentDescription = stringResource(R.string.player_episodes),
                    hasDot = isEpisodeSelectorOpen,
                    onClick = {
                        isExpanded = false
                        onOpenEpisodes()
                    }
                )
            }

            // 5. Settings / Tuning
            DockBareIcon(
                iconRes = R.drawable.ic_player_tuning,
                contentDescription = stringResource(R.string.player_settings_desc),
                hasDot = activeSidePanel == PlayerSidePanelType.SETTINGS ||
                        activeSidePanel == PlayerSidePanelType.SLEEP_TIMER,
                onClick = {
                    isExpanded = false
                    onOpenTuning()
                }
            )

            // Expanded items with crisp asymmetric animation
            AnimatedVisibility(
                visible = isExpanded,
                enter = if (reduceMotion) {
                    fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
                } else {
                    expandHorizontally(
                        animationSpec = tween(PlayerTokens.DockExpandDurationMs, easing = PlayerTokens.EaseOut)
                    ) + fadeIn(tween(PlayerTokens.DockExpandDurationMs, easing = PlayerTokens.EaseOut))
                },
                exit = if (reduceMotion) {
                    fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
                } else {
                    shrinkHorizontally(
                        animationSpec = tween(PlayerTokens.DockCollapseDurationMs, easing = PlayerTokens.EaseIn)
                    ) + fadeOut(tween(PlayerTokens.DockCollapseDurationMs, easing = PlayerTokens.EaseIn))
                }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing2)
                ) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = Dimens.spacing4)
                            .width(HairlineWidth)
                            .height(Dimens.spacing20)
                            .background(EuthopiarColors.HairlineBorder)
                    )

                    if (onOpenPip != null) {
                        DockBareIcon(
                            iconRes = R.drawable.ic_player_pip,
                            contentDescription = stringResource(R.string.player_pip_desc),
                            hasDot = false,
                            onClick = onOpenPip
                        )
                    }

                    if (onOpenExternalPlayer != null) {
                        DockBareIcon(
                            iconRes = R.drawable.ic_player_external,
                            contentDescription = stringResource(R.string.player_open_external_desc),
                            hasDot = false,
                            onClick = onOpenExternalPlayer
                        )
                    }

                    if (onOpenCast != null) {
                        DockBareIcon(
                            iconRes = R.drawable.ic_player_cast,
                            contentDescription = stringResource(R.string.player_cast_device_desc),
                            hasDot = false,
                            onClick = onOpenCast
                        )
                    }

                    if (onOpenInfo != null) {
                        DockBareIcon(
                            icon = Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.player_info_desc),
                            hasDot = false,
                            onClick = onOpenInfo
                        )
                    }
                }
            }

            // Expander Chevron inside 32 dp Video-Overlay Glass circle in 48 dp touch target
            val expanderPressState = rememberLiquidPressState()
            val expanderPressProgress = animateLiquidPressProgress(expanderPressState.isPressed)
            Box(
                modifier = Modifier
                    .size(PlayerTokens.TouchTargetMin)
                    .playerPressable(
                        pressState = expanderPressState,
                        liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                        role = Role.Button,
                        onClickLabel = if (isExpanded) "Collapse dock" else "Expand dock",
                        onClick = { isExpanded = !isExpanded }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(PlayerTokens.SizeExpanderCircle)
                        .videoOverlayGlass(
                            shape = PlayerTokens.RadiusCircle,
                            pressState = expanderPressState,
                            pressProgress = expanderPressProgress
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(Dimens.iconM)
                            .graphicsLayer { rotationZ = chevronRotation }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(Dimens.spacing8))

        // Pinned Timecode at right end of the dock row (13 sp regular tabular, 48dp touch height)
        Box(
            modifier = Modifier
                .heightIn(min = Dimens.minTouchTarget)
                .playerPressable(
                    role = Role.Button,
                    onClickLabel = "Toggle elapsed / remaining time",
                    onClick = { showRemainingTime = !showRemainingTime }
                ),
            contentAlignment = Alignment.CenterEnd
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = formatTimecode(currentPositionMs, forceHours = hasHours),
                    style = PlayerTokens.Timecode,
                    textAlign = TextAlign.End,
                    maxLines = 1
                )
                Text(
                    text = " / ",
                    style = PlayerTokens.Timecode.copy(color = Color.White.copy(alpha = 0.50f)),
                    maxLines = 1
                )
                Text(
                    text = if (showRemainingTime) "-${formatTimecode(remainingMs, forceHours = hasHours)}" else formatTimecode(effectiveDuration, forceHours = hasHours),
                    style = PlayerTokens.Timecode,
                    textAlign = TextAlign.Start,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Bare Outline Dock Icon (48dp touch target, 22dp outline icon).
 * Shows a 4dp white dot underneath for active states.
 * Long press shows an unclipped Popup tooltip pill for 1.5s.
 */
@Composable
private fun DockBareIcon(
    icon: ImageVector? = null,
    iconRes: Int? = null,
    contentDescription: String,
    hasDot: Boolean = false,
    onClick: () -> Unit
) {
    var showTooltip by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .size(Dimens.minTouchTarget)
            .semantics {
                this.contentDescription = contentDescription
            }
            .playerPressable(
                role = Role.Button,
                onClickLabel = contentDescription,
                onLongClick = {
                    showTooltip = true
                    scope.launch {
                        delay(1500L)
                        showTooltip = false
                    }
                },
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(id = iconRes),
                    contentDescription = contentDescription,
                    tint = Color.White,
                    modifier = Modifier.size(PlayerTokens.IconDock)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = Color.White,
                    modifier = Modifier.size(PlayerTokens.IconDock)
                )
            }

            if (hasDot) {
                Spacer(modifier = Modifier.height(Dimens.spacing2))
                Box(
                    modifier = Modifier
                        .size(PlayerTokens.SizeActiveDot)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }

        if (showTooltip) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, with(density) { (-40).dp.roundToPx() }),
                onDismissRequest = { showTooltip = false },
                properties = PopupProperties(focusable = false)
            ) {
                Box(
                    modifier = Modifier
                        .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                        .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4)
                ) {
                    Text(
                        text = contentDescription,
                        style = PlayerTokens.TooltipLabel,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Modern Bottom Controls (Section 3.4 & 3.5).
 */
@Composable
fun PlayerBottomControls(
    visible: Boolean,
    isScrubbing: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    bufferedPositionMs: Long,
    scrubPositionMs: Long,
    playbackSpeed: Float,
    isTvSeries: Boolean,
    isLiveStream: Boolean = false,
    hasNextEpisode: Boolean,
    mediaTitle: String = "",
    episodeTitle: String? = null,
    seasonNumber: Int? = null,
    episodeNumber: Int? = null,
    serverName: String? = null,
    logoUrl: String? = null,
    genres: List<String> = emptyList(),
    rating: String? = null,
    contentRating: String? = null,
    showRemainingTime: Boolean = true,
    aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    videoDecoderMode: VideoDecoderMode = VideoDecoderMode.AUTO,
    activeVideoDecoderName: String? = null,
    selectedServer: ServerSourceOption? = null,
    selectedQuality: VideoQualityOption? = null,
    availableServers: List<ServerSourceOption> = emptyList(),
    activeSidePanel: PlayerSidePanelType = PlayerSidePanelType.NONE,
    isEpisodeSelectorOpen: Boolean = false,
    sleepTimerRemainingSeconds: Int? = null,
    onToggleRemainingTime: () -> Unit = {},
    onScrubStart: (positionMs: Long) -> Unit,
    onScrubProgress: (positionMs: Long) -> Unit,
    onScrubEnd: (positionMs: Long) -> Unit,
    onOpenEpisodes: (() -> Unit)? = null,
    onOpenSources: (() -> Unit)? = null,
    onSelectServer: ((ServerSourceOption) -> Unit)? = null,
    onOpenSpeed: () -> Unit,
    onOpenAudioSubtitles: () -> Unit,
    onOpenQuality: (() -> Unit)? = null,
    onOpenAudio: (() -> Unit)? = null,
    onOpenSubtitles: (() -> Unit)? = null,
    onOpenExternalPlayer: (() -> Unit)? = null,
    onEnterPip: (() -> Unit)? = null,
    onOpenCast: (() -> Unit)? = null,
    onCycleAspectRatio: (() -> Unit)? = null,
    onSelectAspectRatio: ((AspectRatioMode) -> Unit)? = null,
    onSelectVideoDecoderMode: ((VideoDecoderMode) -> Unit)? = null,
    onSelectSpeed: ((Float) -> Unit)? = null,
    onLockScreen: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onNextEpisode: () -> Unit,
    subtitlesActive: Boolean = false,
    hideRightQuickPills: Boolean = false,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current

    var isSpeedExpanded by remember { mutableStateOf(false) }
    var isAspectExpanded by remember { mutableStateOf(false) }
    var isDecoderExpanded by remember { mutableStateOf(false) }

    val enterTransition = remember(reduceMotion, density) {
        if (reduceMotion) {
            fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            val slidePx = with(density) { PlayerTokens.ControlsSlideOffset.roundToPx() }
            slideInVertically(
                initialOffsetY = { slidePx },
                animationSpec = tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)
            ) + fadeIn(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut))
        }
    }

    val exitTransition = remember(reduceMotion, density) {
        if (reduceMotion) {
            fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
        } else {
            val slidePx = with(density) { PlayerTokens.ControlsSlideOffset.roundToPx() }
            slideOutVertically(
                targetOffsetY = { slidePx },
                animationSpec = tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)
            ) + fadeOut(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn))
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                .padding(start = Dimens.spacing24, end = Dimens.spacing24, top = Dimens.spacing2, bottom = 0.dp)
        ) {
            val bottomScrubAlpha by animateFloatAsState(
                targetValue = if (isScrubbing) 0.04f else 1f,
                animationSpec = if (reduceMotion) snap() else tween(150),
                label = "bottomMetadataScrubAlpha"
            )

            // Compact single-line strip above timeline: minimal metadata on left, Fit & Speed on right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 36.dp)
                    .padding(horizontal = Dimens.spacing4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val hasRating = !rating.isNullOrBlank()
                val hasContentRating = !contentRating.isNullOrBlank()
                val topGenres = genres.filter { it.isNotBlank() }.take(2)
                val hasGenres = topGenres.isNotEmpty()
                val hasLogo = !logoUrl.isNullOrBlank()

                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = Dimens.spacing12)
                        .graphicsLayer { alpha = bottomScrubAlpha },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    if (hasLogo) {
                        AsyncImage(
                            model = logoUrl,
                            contentDescription = mediaTitle,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .heightIn(min = 18.dp, max = 26.dp)
                                .widthIn(max = 132.dp),
                            alignment = Alignment.CenterStart
                        )
                    }

                    if (hasContentRating) {
                        Box(
                            modifier = Modifier
                                .clip(ShapeXS)
                                .border(HairlineWidth, Color.White.copy(alpha = 0.36f), ShapeXS)
                                .background(EuthopiarColors.SurfacePressed)
                                .padding(horizontal = 6.dp, vertical = Dimens.spacing2)
                        ) {
                            Text(
                                text = contentRating!!,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                    color = Color.White,
                                    shadow = PlayerTokens.VideoTextShadow
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (hasRating) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = ImdbGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = rating!!,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                    color = EuthopiarColors.TextWhite96,
                                    shadow = PlayerTokens.VideoTextShadow
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (!hasLogo && hasGenres) {
                        if (hasContentRating || hasRating) {
                            Dot()
                        }
                        Text(
                            text = topGenres.joinToString(", "),
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                                color = EuthopiarColors.TextWhite82,
                                shadow = PlayerTokens.VideoTextShadow
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !hideRightQuickPills,
                    enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else 160)),
                    exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else 120))
                ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = Dimens.spacing4),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                ) {
                    // Quick Aspect Ratio Expandable Accordion
                    val aspectLabel = when (aspectRatioMode) {
                        AspectRatioMode.FIT -> "Fit"
                        AspectRatioMode.ZOOM -> "Fill"
                        AspectRatioMode.FIXED_16_9 -> "16:9"
                        AspectRatioMode.STRETCH -> "Stretch"
                    }
                    val aspectPressState = rememberLiquidPressState()
                    val aspectPressProgress = animateLiquidPressProgress(
                        isPressed = aspectPressState.isPressed,
                        enabled = !isAspectExpanded
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .then(
                                if (isAspectExpanded) Modifier
                                else Modifier.playerPressable(
                                    pressState = aspectPressState,
                                    role = Role.Button,
                                    onClickLabel = "Aspect Ratio: $aspectLabel",
                                    onClick = {
                                        if (onSelectAspectRatio != null) {
                                            isSpeedExpanded = false
                                            isDecoderExpanded = false
                                            isAspectExpanded = true
                                        } else {
                                            onCycleAspectRatio?.invoke()
                                        }
                                    }
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusPill,
                                    pressState = if (isAspectExpanded) null else aspectPressState,
                                    pressProgress = if (isAspectExpanded) 0f else aspectPressProgress
                                )
                                .then(
                                    if (reduceMotion) Modifier
                                    else Modifier.animateContentSize(tween(durationMillis = 200, easing = PlayerTokens.EaseOut))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isAspectExpanded) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = Dimens.spacing4),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(Dimens.spacing24)
                                            .playerPressable(
                                                liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                                                role = Role.Button,
                                                onClickLabel = stringResource(R.string.player_collapse_aspect_desc)
                                            ) {
                                                isAspectExpanded = false
                                            }
                                            .clip(CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = LucideIcons.AspectRatio,
                                            contentDescription = stringResource(R.string.player_aspect_ratio_desc),
                                            tint = Color.White,
                                            modifier = Modifier.size(Dimens.iconS)
                                        )
                                    }
                                    val modes = listOf(
                                        AspectRatioMode.FIT to stringResource(R.string.player_aspect_fit),
                                        AspectRatioMode.ZOOM to stringResource(R.string.player_aspect_fill),
                                        AspectRatioMode.FIXED_16_9 to "16:9",
                                        AspectRatioMode.STRETCH to stringResource(R.string.player_aspect_stretch)
                                    )
                                    modes.forEach { (mode, label) ->
                                        val isSelected = aspectRatioMode == mode
                                        Box(
                                            modifier = Modifier
                                                .height(Dimens.spacing24)
                                                .playerPressable(
                                                    isWhiteElement = isSelected,
                                                    role = Role.Button,
                                                    onClickLabel = label
                                                ) {
                                                    onSelectAspectRatio?.invoke(mode) ?: onCycleAspectRatio?.invoke()
                                                    isAspectExpanded = false
                                                }
                                                .clip(PlayerTokens.RadiusPill)
                                                .background(if (isSelected) Color.White else Color.Transparent)
                                                .padding(horizontal = Dimens.spacing8),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isSelected) PlayerTokens.LabelDark else EuthopiarColors.TextWhite82,
                                                style = PlayerTokens.PillText.copy(
                                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                ),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = Dimens.spacing12)
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.AspectRatio,
                                        contentDescription = stringResource(R.string.player_aspect_ratio_desc),
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconS)
                                    )
                                    Spacer(modifier = Modifier.width(Dimens.spacing4))
                                    Text(
                                        text = aspectLabel,
                                        color = Color.White,
                                        style = PlayerTokens.PillText,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // Quick Speed Expandable Accordion
                    val speedLabel = if (playbackSpeed == 1.0f) stringResource(R.string.player_speed) else "${playbackSpeed}x"
                    val speedPressState = rememberLiquidPressState()
                    val speedPressProgress = animateLiquidPressProgress(
                        isPressed = speedPressState.isPressed,
                        enabled = !isSpeedExpanded
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .then(
                                if (isSpeedExpanded) Modifier
                                else Modifier.playerPressable(
                                    pressState = speedPressState,
                                    role = Role.Button,
                                    onClickLabel = "Speed",
                                    onClick = {
                                        if (onSelectSpeed != null) {
                                            isAspectExpanded = false
                                            isDecoderExpanded = false
                                            isSpeedExpanded = true
                                        } else {
                                            onOpenSpeed()
                                        }
                                    }
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusPill,
                                    pressState = if (isSpeedExpanded) null else speedPressState,
                                    pressProgress = if (isSpeedExpanded) 0f else speedPressProgress
                                )
                                .then(
                                    if (reduceMotion) Modifier
                                    else Modifier.animateContentSize(tween(durationMillis = 200, easing = PlayerTokens.EaseOut))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSpeedExpanded) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = Dimens.spacing4),
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(Dimens.spacing24)
                                            .playerPressable(
                                                liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                                                role = Role.Button,
                                                onClickLabel = "Collapse Speed"
                                            ) {
                                                isSpeedExpanded = false
                                            }
                                            .clip(CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = LucideIcons.Speed,
                                            contentDescription = stringResource(R.string.player_speed),
                                            tint = Color.White,
                                            modifier = Modifier.size(Dimens.iconS)
                                        )
                                    }
                                    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                                    speeds.forEach { spd ->
                                        val isSelected = playbackSpeed == spd
                                        val label = if (spd == 1.0f) "1x" else "${spd}x"
                                        Box(
                                            modifier = Modifier
                                                .height(Dimens.spacing24)
                                                .playerPressable(
                                                    isWhiteElement = isSelected,
                                                    role = Role.Button,
                                                    onClickLabel = label
                                                ) {
                                                    onSelectSpeed?.invoke(spd) ?: onOpenSpeed()
                                                    isSpeedExpanded = false
                                                }
                                                .clip(PlayerTokens.RadiusPill)
                                                .background(if (isSelected) Color.White else Color.Transparent)
                                                .padding(horizontal = Dimens.spacing8),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isSelected) PlayerTokens.LabelDark else EuthopiarColors.TextWhite82,
                                                style = PlayerTokens.PillText,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = Dimens.spacing12)
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.Speed,
                                        contentDescription = stringResource(R.string.player_speed),
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconS)
                                    )
                                    Spacer(modifier = Modifier.width(Dimens.spacing4))
                                    Text(
                                        text = speedLabel,
                                        color = Color.White,
                                        style = PlayerTokens.PillText,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // Quick HW / SW Video Decoder Expandable Accordion
                    if (onSelectVideoDecoderMode != null) {
                        val isRunningSoftware = videoDecoderMode == VideoDecoderMode.SOFTWARE ||
                            (activeVideoDecoderName != null && VideoDecoderSelectorPolicy.isSoftwareCodecName(activeVideoDecoderName))
                        val decoderCollapsedLabel = when {
                            videoDecoderMode == VideoDecoderMode.SOFTWARE -> "SW"
                            videoDecoderMode == VideoDecoderMode.HARDWARE -> "HW"
                            isRunningSoftware -> "SW"
                            else -> "HW"
                        }
                        val decoderPressState = rememberLiquidPressState()
                        val decoderPressProgress = animateLiquidPressProgress(
                            isPressed = decoderPressState.isPressed,
                            enabled = !isDecoderExpanded
                        )
                        val decoderClickDesc = stringResource(R.string.player_decoder_desc, decoderCollapsedLabel)
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .then(
                                    if (isDecoderExpanded) Modifier
                                    else Modifier.playerPressable(
                                        pressState = decoderPressState,
                                        role = Role.Button,
                                        onClickLabel = decoderClickDesc,
                                        onClick = {
                                            isAspectExpanded = false
                                            isSpeedExpanded = false
                                            isDecoderExpanded = true
                                        }
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(30.dp)
                                    .videoOverlayGlass(
                                        shape = PlayerTokens.RadiusPill,
                                        pressState = if (isDecoderExpanded) null else decoderPressState,
                                        pressProgress = if (isDecoderExpanded) 0f else decoderPressProgress
                                    )
                                    .then(
                                        if (reduceMotion) Modifier
                                        else Modifier.animateContentSize(tween(durationMillis = 200, easing = PlayerTokens.EaseOut))
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isDecoderExpanded) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = Dimens.spacing4),
                                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                                    ) {
                                        val decoderModes = listOf(
                                            VideoDecoderMode.AUTO to stringResource(R.string.player_decoder_auto),
                                            VideoDecoderMode.HARDWARE to "HW",
                                            VideoDecoderMode.SOFTWARE to "SW"
                                        )
                                        decoderModes.forEach { (mode, label) ->
                                            val isSelected = videoDecoderMode == mode
                                            Box(
                                                modifier = Modifier
                                                    .height(Dimens.spacing24)
                                                    .playerPressable(
                                                        isWhiteElement = isSelected,
                                                        role = Role.Button,
                                                        onClickLabel = mode.label
                                                    ) {
                                                        onSelectVideoDecoderMode(mode)
                                                        isDecoderExpanded = false
                                                    }
                                                    .clip(PlayerTokens.RadiusPill)
                                                    .background(if (isSelected) Color.White else Color.Transparent)
                                                    .padding(horizontal = Dimens.spacing8),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = if (isSelected) PlayerTokens.LabelDark else EuthopiarColors.TextWhite82,
                                                    style = PlayerTokens.PillText.copy(
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                                    ),
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = Dimens.spacing12)
                                    ) {
                                        if (isRunningSoftware) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                            )
                                        }
                                        Text(
                                            text = decoderCollapsedLabel,
                                            color = Color.White,
                                            style = PlayerTokens.PillText,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }
            Spacer(modifier = Modifier.height(Dimens.spacing2))

            // Timeline / Live Indicator
            if (isLiveStream) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(PlayerTokens.TouchTargetMin),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(PlayerTokens.RadiusPill)
                            .background(Accent.copy(alpha = 0.20f))
                            .border(Dimens.StrokeWidth, Accent.copy(alpha = 0.60f), PlayerTokens.RadiusPill)
                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing4)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(Dimens.spacing8)
                                    .clip(CircleShape)
                                    .background(Accent)
                            )
                            Spacer(modifier = Modifier.width(Dimens.spacing8))
                            Text(
                                text = stringResource(R.string.player_live_badge),
                                color = Color.White,
                                style = AppTypography.badge,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            } else {
                PlayerScrubber(
                    currentPositionMs = currentPositionMs,
                    durationMs = durationMs,
                    bufferedPositionMs = bufferedPositionMs,
                    isScrubbing = isScrubbing,
                    scrubPositionMs = scrubPositionMs,
                    showRemainingTime = showRemainingTime,
                    onToggleRemainingTime = onToggleRemainingTime,
                    onScrubStart = onScrubStart,
                    onScrubProgress = onScrubProgress,
                    onScrubEnd = onScrubEnd,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(1.dp))

            // Action Dock
            PlayerActionDock(
                isTvSeries = isTvSeries,
                activeSidePanel = activeSidePanel,
                isEpisodeSelectorOpen = isEpisodeSelectorOpen,
                onOpenEpisodes = { onOpenEpisodes?.invoke() },
                onOpenSources = { onOpenSources?.invoke() },
                onOpenQuality = onOpenQuality,
                selectedQuality = selectedQuality,
                onOpenAudio = { onOpenAudio?.invoke() ?: onOpenAudioSubtitles() },
                onOpenSubtitles = { onOpenSubtitles?.invoke() ?: onOpenAudioSubtitles() },
                onOpenTuning = onOpenSettings,
                onOpenPip = onEnterPip,
                onOpenCast = onOpenCast,
                onOpenExternalPlayer = onOpenExternalPlayer,
                sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                subtitlesActive = subtitlesActive,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Screen Unlock Circle (48dp Video-Overlay Glass circle).
 */
@Composable
fun PlayerUnlockCircle(
    visible: Boolean,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    var isUnlockedState by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.ControlsShowDuration)),
        exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.ControlsHideDuration)),
        modifier = modifier
    ) {
        val unlockPressState = rememberLiquidPressState()
        val unlockPressProgress = animateLiquidPressProgress(unlockPressState.isPressed)
        val unlockPlayerDesc = stringResource(R.string.player_unlock_desc)
        Box(
            modifier = Modifier
                .size(PlayerTokens.SizeLockCircle)
                .playerPressable(
                    pressState = unlockPressState,
                    liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                    role = Role.Button,
                    onClickLabel = unlockPlayerDesc,
                    onClick = {
                        isUnlockedState = true
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                        scope.launch {
                            delay(150L)
                            onUnlocked()
                            isUnlockedState = false
                        }
                    }
                )
                .tvFocusable(shape = PlayerTokens.RadiusCircle)
                .videoOverlayGlass(
                    shape = PlayerTokens.RadiusCircle,
                    pressState = unlockPressState,
                    pressProgress = unlockPressProgress
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isUnlockedState) LucideIcons.Unlock else LucideIcons.Lock,
                contentDescription = stringResource(R.string.player_unlock_short),
                tint = Color.White,
                modifier = Modifier.size(PlayerTokens.IconHeader)
            )
        }
    }
}

/**
 * Aspect Ratio & Quality HUD Pill Badge.
 * GPU-only positioning (`graphicsLayer { translationY; scaleX; scaleY; alpha }`),
 * zero layout-thrashing Dp animations, and full `LocalReduceMotion` support.
 */
@Composable
fun PinchAspectBadge(
    label: String?,
    controlsVisible: Boolean = false,
    onDismissed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    var currentDisplayLabel by remember { mutableStateOf<String?>(null) }
    val badgeAlpha = remember { Animatable(0.0f) }
    val badgeScale = remember { Animatable(0.92f) }
    val badgeOffsetY = remember { Animatable(-12f) }
    var dismissJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(label, reduceMotion) {
        if (!label.isNullOrBlank()) {
            dismissJob?.cancel()
            val isFirstEnter = currentDisplayLabel == null
            currentDisplayLabel = label

            if (reduceMotion) {
                badgeScale.snapTo(1.0f)
                badgeOffsetY.snapTo(0.0f)
                badgeAlpha.animateTo(1.0f, tween(PlayerTokens.ReduceMotionFadeInMs))
            } else if (isFirstEnter) {
                badgeAlpha.snapTo(0.0f)
                badgeScale.snapTo(0.92f)
                badgeOffsetY.snapTo(-12f)
                launch {
                    badgeAlpha.animateTo(1.0f, tween(140, easing = FastOutSlowInEasing))
                }
                launch {
                    badgeOffsetY.animateTo(
                        targetValue = 0.0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 650f)
                    )
                }
                launch {
                    badgeScale.animateTo(
                        targetValue = 1.0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 650f)
                    )
                }
            } else {
                launch {
                    badgeScale.animateTo(
                        targetValue = 1.04f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 750f)
                    )
                    badgeScale.animateTo(
                        targetValue = 1.0f,
                        animationSpec = spring(dampingRatio = 0.76f, stiffness = 650f)
                    )
                }
            }

            val holdDuration = when {
                label.contains("4K", ignoreCase = true) ||
                label.contains("1080", ignoreCase = true) ||
                label.contains("720", ignoreCase = true) ||
                label.contains("HD", ignoreCase = true) ||
                label.contains("Auto", ignoreCase = true) ||
                label.contains("SD", ignoreCase = true) -> 2400L
                else -> PlayerMotionMath.BADGE_DEBOUNCE_HOLD_MS
            }

            dismissJob = launch {
                delay(holdDuration)
                try {
                    if (reduceMotion) {
                        badgeAlpha.animateTo(0.0f, tween(PlayerTokens.ReduceMotionFadeOutMs))
                    } else {
                        launch {
                            badgeScale.animateTo(
                                targetValue = 0.92f,
                                animationSpec = tween(
                                    durationMillis = 180,
                                    easing = PlayerTokens.EaseIn
                                )
                            )
                        }
                        launch {
                            badgeOffsetY.animateTo(
                                targetValue = -6f,
                                animationSpec = tween(
                                    durationMillis = 180,
                                    easing = PlayerTokens.EaseIn
                                )
                            )
                        }
                        badgeAlpha.animateTo(
                            targetValue = 0.0f,
                            animationSpec = tween(
                                durationMillis = 180,
                                easing = PlayerTokens.EaseIn
                            )
                        )
                    }
                } finally {
                    withContext(NonCancellable) {
                        badgeAlpha.snapTo(0.0f)
                        currentDisplayLabel = null
                        onDismissed()
                    }
                }
            }
        } else {
            dismissJob?.cancel()
            if (badgeAlpha.value > 0.01f) {
                try {
                    badgeAlpha.animateTo(
                        targetValue = 0.0f,
                        animationSpec = tween(
                            durationMillis = if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else 160,
                            easing = PlayerTokens.EaseIn
                        )
                    )
                } finally {
                    withContext(NonCancellable) {
                        badgeAlpha.snapTo(0.0f)
                        currentDisplayLabel = null
                        onDismissed()
                    }
                }
            } else {
                badgeAlpha.snapTo(0.0f)
                currentDisplayLabel = null
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            dismissJob?.cancel()
        }
    }

    if (badgeAlpha.value > 0.01f && !currentDisplayLabel.isNullOrBlank()) {
        val windowInsets = WindowInsets.displayCutout
        val statusInsets = WindowInsets.statusBars
        val baseTopDp = with(density) {
            maxOf(windowInsets.getTop(density), statusInsets.getTop(density), Dimens.spacing16.roundToPx()).toDp()
        }
        val targetShiftPx = with(density) { (if (controlsVisible) Dimens.spacing56 else 0.dp).toPx() }
        val animatedShiftPx by animateFloatAsState(
            targetValue = targetShiftPx,
            animationSpec = if (reduceMotion) snap() else spring(stiffness = 650f, dampingRatio = 0.76f),
            label = "badgeTopShiftPx"
        )
        val horizontalShiftPx = PlayerMotionMath.calculateBadgeCenterHorizontalShift(
            windowInsets.getLeft(density, androidx.compose.ui.unit.LayoutDirection.Ltr).toFloat(),
            windowInsets.getRight(density, androidx.compose.ui.unit.LayoutDirection.Ltr).toFloat()
        )

        val raw = currentDisplayLabel?.trim() ?: ""
        val rawUpper = raw.uppercase()

        val (badgeIconRes, formattedLabel) = when {
            rawUpper.contains("FIT") -> {
                R.drawable.ic_player_aspect to stringResource(R.string.player_aspect_fit_badge)
            }
            rawUpper.contains("FILL") || rawUpper.contains("ZOOM") -> {
                R.drawable.ic_player_aspect to stringResource(R.string.player_aspect_fill_badge)
            }
            rawUpper.contains("16:9") -> {
                R.drawable.ic_player_aspect_styled to stringResource(R.string.player_aspect_16_9_badge)
            }
            rawUpper.contains("STRETCH") -> {
                R.drawable.ic_player_aspect to stringResource(R.string.player_aspect_stretch_badge)
            }
            rawUpper.contains("4K") || rawUpper.contains("2160") -> {
                R.drawable.ic_quality_4k to raw
            }
            rawUpper.contains("1440") || rawUpper.contains("2K") -> {
                R.drawable.ic_quality_2k to raw
            }
            rawUpper.contains("1080") || rawUpper.contains("FHD") -> {
                R.drawable.ic_quality_fhd to raw
            }
            rawUpper.contains("720") || rawUpper.contains("HD") -> {
                R.drawable.ic_quality_hd to raw
            }
            rawUpper.contains("480") || rawUpper.contains("SD") -> {
                R.drawable.ic_quality_sd to raw
            }
            rawUpper.contains("AUTO") || rawUpper.contains("ADAPTIVE") -> {
                R.drawable.ic_quality_all to raw
            }
            else -> {
                R.drawable.ic_player_aspect to raw
            }
        }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = baseTopDp + Dimens.spacing16),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = badgeScale.value
                        scaleY = badgeScale.value
                        translationX = horizontalShiftPx
                        translationY = badgeOffsetY.value.dp.toPx() + animatedShiftPx
                        alpha = badgeAlpha.value
                    }
                    .height(Dimens.chipHeight)
                    .widthIn(max = 320.dp)
                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                    .padding(horizontal = Dimens.spacing16),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = formattedLabel,
                    transitionSpec = {
                        if (reduceMotion) {
                            fadeIn(snap()) togetherWith fadeOut(snap())
                        } else {
                            (fadeIn(animationSpec = tween(140, easing = FastOutSlowInEasing)) +
                                scaleIn(initialScale = 0.94f, animationSpec = tween(140, easing = FastOutSlowInEasing)))
                                .togetherWith(
                                    fadeOut(animationSpec = tween(100, easing = LinearEasing)) +
                                        scaleOut(targetScale = 0.94f, animationSpec = tween(100, easing = LinearEasing))
                                )
                        }
                    },
                    label = "UnifiedHudBadgeContent"
                ) { textLabel ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                    ) {
                        Icon(
                            painter = painterResource(id = badgeIconRes),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(Dimens.iconS)
                        )
                        Text(
                            text = textLabel,
                            style = PlayerTokens.AspectPillText.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Resume Notice Snackbar restyled with Video-Overlay Glass and white pill action.
 */
@Composable
fun ResumeNoticeSnackbar(
    resumeNotice: String?,
    onStartOver: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    AnimatedVisibility(
        visible = resumeNotice != null,
        enter = if (reduceMotion) {
            fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            fadeIn(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)) +
                slideInVertically(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)) { it / 2 }
        },
        exit = if (reduceMotion) {
            fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
        } else {
            fadeOut(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)) +
                slideOutVertically(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)) { it / 2 }
        },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                .padding(start = Dimens.spacing16, end = Dimens.spacing8, top = Dimens.spacing4, bottom = Dimens.spacing4),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = resumeNotice ?: "",
                style = PlayerTokens.RowTitle.copy(fontSize = 13.sp).tabularNumbers(),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(Dimens.spacing12))
            val startOverLabel = stringResource(R.string.player_start_over)
            Box(
                modifier = Modifier
                    .heightIn(min = Dimens.minTouchTarget)
                    .playerPressable(
                        isWhiteElement = true,
                        role = Role.Button,
                        onClickLabel = startOverLabel,
                        onClick = onStartOver
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing4),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = startOverLabel,
                        style = PlayerTokens.PillText,
                        color = PlayerTokens.LabelDark,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
