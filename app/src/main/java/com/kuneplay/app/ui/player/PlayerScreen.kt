package com.kuneplay.app.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.KeyEvent as AndroidKeyEvent
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.FrameLayout
import com.kuneplay.app.MainActivity
import com.kuneplay.app.data.preferences.PreferencesRepository
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.WifiOff
import com.kuneplay.app.ui.icons.LucideIcons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.kuneplay.app.ui.components.AppAsyncImage
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.ui.player.subtitles.AnimatedCaptionCue
import com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig
import com.kuneplay.app.ui.player.subtitles.CaptionVerticalPosition
import com.kuneplay.app.ui.player.subtitles.SubtitlePreset
import com.kuneplay.app.ui.player.subtitles.resolveEffectiveCaptionAlignment
import com.kuneplay.app.ui.components.PrimaryButton
import com.kuneplay.app.ui.components.SecondaryButton
import com.kuneplay.app.ui.components.VelvetAlertDialog
import com.kuneplay.app.ui.components.ErrorState
import com.kuneplay.app.ui.util.UserError
import com.kuneplay.app.ui.util.findActivity
import androidx.compose.ui.res.stringResource
import com.kuneplay.app.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.ui.theme.*
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PlayerScreen(
    mediaId: String,
    provider: String? = null,
    type: String? = null,
    episodeData: String? = null,
    mediaTitle: String? = null,
    episodeTitle: String? = null,
    initialSeason: Int? = null,
    initialEpisode: Int? = null,
    onBack: () -> Unit,
    onNavigateToPluginManager: (() -> Unit)? = null,
    viewModel: PlayerViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val preferencesRepository = remember(context) { PreferencesRepository.getInstance(context.applicationContext) }
    val activeBrightnessOverrideRef = remember { AtomicReference<Float?>(null) }
    val uiState by viewModel.uiState.collectAsState()
    val isInPip by PipController.isInPipMode.collectAsState()
    val isPipSupported by PipController.isPipSupported.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    var showUnlockButton by remember { mutableStateOf(false) }
    var unlockDismissJob by remember { mutableStateOf<Job?>(null) }
    var showCastPickerSheet by remember { mutableStateOf(false) }
    var showTvCompanionSheet by remember { mutableStateOf(false) }
    var preselectedTvForSheet by remember { mutableStateOf<com.kuneplay.app.data.tv.TvDevice?>(null) }
    var showRemainingTime by remember { mutableStateOf(true) }
    val playerFocusRequester = remember { FocusRequester() }

    val exoPlayer = remember(uiState.playerInstanceVersion) { viewModel.getPlayer() }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }

    DisposableEffect(exoPlayer) {
        if (exoPlayer == null) return@DisposableEffect onDispose {}
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }
        }
        exoPlayer.addListener(listener)
        val curSize = exoPlayer.videoSize
        if (curSize.width > 0 && curSize.height > 0) {
            videoWidth = curSize.width
            videoHeight = curSize.height
        }
        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    val displayMetrics = androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics
    val screenW = displayMetrics.widthPixels.toFloat()
    val screenH = displayMetrics.heightPixels.toFloat()
    val screenAspect = if (screenH > 0f) maxOf(screenW, screenH) / minOf(screenW, screenH) else (16f / 9f)
    val videoAspect = if (videoWidth > 0 && videoHeight > 0) videoWidth.toFloat() / videoHeight.toFloat() else (16f / 9f)
    val fillScale = if (videoAspect > 0f && screenAspect > 0f) {
        maxOf(screenAspect / videoAspect, videoAspect / screenAspect).coerceIn(1.08f, 2.2f)
    } else {
        1.28f
    }

    var isPinchGestureInProgress by remember { mutableStateOf(false) }
    var videoSurfaceScale by remember {
        mutableFloatStateOf(if (uiState.aspectRatioMode == AspectRatioMode.ZOOM) fillScale else 1.0f)
    }

    LaunchedEffect(uiState.aspectRatioMode, fillScale) {
        if (!isPinchGestureInProgress) {
            val targetScale = when (uiState.aspectRatioMode) {
                AspectRatioMode.ZOOM -> fillScale
                else -> 1.0f
            }
            if (kotlin.math.abs(videoSurfaceScale - targetScale) > 0.005f) {
                val isZoomingOut = targetScale <= 1.01f
                val anim = Animatable(videoSurfaceScale)
                anim.animateTo(
                    targetValue = targetScale,
                    animationSpec = if (isZoomingOut) {
                        spring<Float>(stiffness = 650f, dampingRatio = Spring.DampingRatioNoBouncy)
                    } else {
                        spring<Float>(stiffness = 650f, dampingRatio = 0.82f)
                    }
                ) {
                    videoSurfaceScale = this.value
                }
            } else {
                videoSurfaceScale = targetScale
            }
        }
    }
    val playPauseFocusRequester = remember { FocusRequester() }
    val windowDimensions = com.kuneplay.app.ui.theme.rememberWindowDimensions()

    fun triggerShowUnlockButton() {
        showUnlockButton = true
        unlockDismissJob?.cancel()
        unlockDismissJob = coroutineScope.launch {
            delay(3500L)
            showUnlockButton = false
        }
    }

    val handleBackNavigation: () -> Unit = {
        when {
            showTvCompanionSheet -> showTvCompanionSheet = false
            showCastPickerSheet -> showCastPickerSheet = false
            uiState.isEpisodeSelectorOpen -> viewModel.setEpisodeSelectorOpen(false)
            uiState.activeSidePanel != PlayerSidePanelType.NONE -> viewModel.closeSidePanel()
            uiState.isScreenLocked -> triggerShowUnlockButton()
            else -> onBack()
        }
    }

    LaunchedEffect(Unit) {
        playerFocusRequester.requestFocus()
    }

    LaunchedEffect(windowDimensions.isTV, uiState.controlsVisible) {
        if (windowDimensions.isTV && uiState.controlsVisible) {
            delay(100L)
            try {
                playPauseFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(showCastPickerSheet, showTvCompanionSheet, uiState.activeSidePanel, uiState.isEpisodeSelectorOpen) {
        if (!showCastPickerSheet && !showTvCompanionSheet && uiState.activeSidePanel == PlayerSidePanelType.NONE && !uiState.isEpisodeSelectorOpen) {
            playerFocusRequester.requestFocus()
        }
    }

    LaunchedEffect(isInPip) {
        if (isInPip) {
            viewModel.closeSidePanel()
            viewModel.setEpisodeSelectorOpen(false)
        }
    }

    // Intercept hardware / gesture back button:
    // First Back hides open sheets, panels or controls; second exits.
    BackHandler {
        handleBackNavigation()
    }

    // Register PiP callbacks with PipController
    DisposableEffect(viewModel, uiState.isPlaying, uiState.seekIntervalSeconds) {
        PipController.onTogglePlayPause = { viewModel.togglePlayPause() }
        PipController.onSeekRelative = { deltaMs -> viewModel.seekRelative(deltaMs) }
        PipController.onPipDismissed = { viewModel.onPipDismissed() }
        PipController.seekIntervalMs = uiState.seekIntervalSeconds * 1000L
        PipController.isPlaying = { uiState.isPlaying }
        (activity as? MainActivity)?.updatePipActions(uiState.isPlaying)
        onDispose {
            PipController.clearCallbacks()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                if (!PipController.isInPipMode()) {
                    viewModel.onAppStoppedWhileVisible()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Restore recent (<= 2h) manual player brightness override if present; otherwise stay on System Brightness
    LaunchedEffect(activity) {
        val window = activity?.window ?: return@LaunchedEffect
        val (savedBrightness, savedUpdatedAtMs) = preferencesRepository.getSavedPlayerBrightness()
        val restored = PlayerBrightnessHelper.resolveInitialPlayerBrightness(
            savedBrightness = savedBrightness,
            savedUpdatedAtMs = savedUpdatedAtMs,
            nowMs = System.currentTimeMillis(),
        )
        if (restored != null) {
            activeBrightnessOverrideRef.set(restored)
            val lp = window.attributes
            lp.screenBrightness = restored
            window.attributes = lp
        } else {
            activeBrightnessOverrideRef.set(null)
            if (savedBrightness >= 0f || savedUpdatedAtMs > 0L) {
                preferencesRepository.clearSavedPlayerBrightness()
            }
        }
    }

    // Forced Immersive Landscape Setup & Teardown (pure #000000 AMOLED canvas including cutout band)
    DisposableEffect(activity) {
        val window = activity?.window
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val originalWindowBg = window?.decorView?.background
        val originalCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && window != null) {
            window.attributes.layoutInDisplayCutoutMode
        } else {
            0
        }

        // Lock landscape & Keep screen on
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Hide status & navigation bars (immersive sticky) + extend pure black into display cutout
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val lp = window.attributes
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                window.attributes = lp
            }
            WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        onDispose {
            // Sliding 2-hour TTL: refresh timestamp on exit if an explicit override was used during playback
            val lastUsedOverride = activeBrightnessOverrideRef.get()
            if (lastUsedOverride != null) {
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    runCatching {
                        preferencesRepository.setSavedPlayerBrightness(
                            brightness = lastUsedOverride,
                            updatedAtMs = System.currentTimeMillis(),
                        )
                    }
                }
            }
            // Restore original orientation and System Brightness for the rest of the app
            activity?.requestedOrientation = originalOrientation
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (window != null) {
                val lp = window.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    lp.layoutInDisplayCutoutMode = originalCutoutMode
                }
                window.attributes = lp
                if (originalWindowBg != null) {
                    window.setBackgroundDrawable(originalWindowBg)
                }
                WindowCompat.setDecorFitsSystemWindows(window, true)
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Load stream on initial launch or key parameter changes
    LaunchedEffect(mediaId, episodeData) {
        val mediaType = try {
            if (type != null) MediaType.valueOf(type) else MediaType.MOVIE
        } catch (e: Exception) {
            MediaType.MOVIE
        }
        viewModel.loadStream(
            mediaId = mediaId,
            episodeData = episodeData,
            provider = provider,
            type = mediaType,
            title = mediaTitle,
            epTitle = episodeTitle,
            season = initialSeason,
            episode = initialEpisode
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.onExitPlayer()
            (activity as? MainActivity)?.disableAutoPip()
        }
    }

    val playerHazeState = rememberHazeState()

    CompositionLocalProvider(LocalPlayerHazeState provides playerHazeState) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(playerFocusRequester)
            .focusable()
            .onKeyEvent { event ->
                val keyCode = event.nativeKeyEvent.keyCode
                val isDown = event.type == KeyEventType.KeyDown
                val isUp = event.type == KeyEventType.KeyUp

                val isSeekLeft = event.key == Key.DirectionLeft || keyCode == AndroidKeyEvent.KEYCODE_DPAD_LEFT
                val isSeekRight = event.key == Key.DirectionRight || keyCode == AndroidKeyEvent.KEYCODE_DPAD_RIGHT
                val isUpKey = event.key == Key.DirectionUp || keyCode == AndroidKeyEvent.KEYCODE_DPAD_UP
                val isDownKey = event.key == Key.DirectionDown || keyCode == AndroidKeyEvent.KEYCODE_DPAD_DOWN
                val isPlayPauseKey = event.key == Key.DirectionCenter ||
                        keyCode == AndroidKeyEvent.KEYCODE_DPAD_CENTER ||
                        event.key == Key.Enter || keyCode == AndroidKeyEvent.KEYCODE_ENTER ||
                        event.key == Key.NumPadEnter || keyCode == AndroidKeyEvent.KEYCODE_NUMPAD_ENTER ||
                        event.key == Key.Spacebar || keyCode == AndroidKeyEvent.KEYCODE_SPACE ||
                        event.key == Key.MediaPlayPause || keyCode == AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
                        keyCode == AndroidKeyEvent.KEYCODE_HEADSETHOOK
                val isMediaPlay = event.key == Key.MediaPlay || keyCode == AndroidKeyEvent.KEYCODE_MEDIA_PLAY
                val isMediaPause = event.key == Key.MediaPause || keyCode == AndroidKeyEvent.KEYCODE_MEDIA_PAUSE
                val isMediaStop = event.key == Key.MediaStop || keyCode == AndroidKeyEvent.KEYCODE_MEDIA_STOP
                val isFastForward = event.key == Key.MediaFastForward ||
                        keyCode == AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD ||
                        keyCode == AndroidKeyEvent.KEYCODE_MEDIA_STEP_FORWARD
                val isRewind = event.key == Key.MediaRewind ||
                        keyCode == AndroidKeyEvent.KEYCODE_MEDIA_REWIND ||
                        keyCode == AndroidKeyEvent.KEYCODE_MEDIA_STEP_BACKWARD
                val isNextKey = event.key == Key.MediaNext || keyCode == AndroidKeyEvent.KEYCODE_MEDIA_NEXT
                val isPrevKey = event.key == Key.MediaPrevious || keyCode == AndroidKeyEvent.KEYCODE_MEDIA_PREVIOUS
                val isBackOrEscape = event.key == Key.Escape || keyCode == AndroidKeyEvent.KEYCODE_ESCAPE ||
                        event.key == Key.Back || keyCode == AndroidKeyEvent.KEYCODE_BACK

                if (isUp) {
                    return@onKeyEvent isSeekLeft || isSeekRight || isUpKey || isDownKey ||
                            isPlayPauseKey || isMediaPlay || isMediaPause || isMediaStop ||
                            isFastForward || isRewind || isNextKey || isPrevKey || isBackOrEscape
                }

                if (!isDown) return@onKeyEvent false

                if (isBackOrEscape) {
                    handleBackNavigation()
                    return@onKeyEvent true
                }

                if (uiState.isScreenLocked) {
                    if (isSeekLeft || isSeekRight || isUpKey || isDownKey || isPlayPauseKey ||
                        isMediaPlay || isMediaPause || isMediaStop || isFastForward ||
                        isRewind || isNextKey || isPrevKey
                    ) {
                        triggerShowUnlockButton()
                        return@onKeyEvent true
                    }
                    return@onKeyEvent false
                }

                val baseStepMs = (uiState.seekIntervalSeconds * 1000L).coerceAtLeast(5000L)
                val multiplier = when {
                    event.nativeKeyEvent.repeatCount >= 10 -> 4L
                    event.nativeKeyEvent.repeatCount >= 5 -> 2L
                    else -> 1L
                }
                val seekDeltaMs = baseStepMs * multiplier

                when {
                    isSeekLeft -> {
                        viewModel.seekRelative(-seekDeltaMs)
                        viewModel.showControls()
                        true
                    }
                    isSeekRight -> {
                        viewModel.seekRelative(seekDeltaMs)
                        viewModel.showControls()
                        true
                    }
                    isUpKey -> {
                        if (!uiState.controlsVisible) {
                            viewModel.showControls()
                        }
                        true
                    }
                    isDownKey -> {
                        if (uiState.controlsVisible) {
                            viewModel.hideControls()
                            true
                        } else {
                            false
                        }
                    }
                    isPlayPauseKey -> {
                        viewModel.togglePlayPause()
                        true
                    }
                    isMediaPlay -> {
                        viewModel.play()
                        true
                    }
                    isMediaPause -> {
                        viewModel.pause()
                        true
                    }
                    isMediaStop -> {
                        viewModel.pause()
                        true
                    }
                    isFastForward -> {
                        viewModel.seekRelative(baseStepMs)
                        viewModel.showControls()
                        true
                    }
                    isRewind -> {
                        viewModel.seekRelative(-baseStepMs)
                        viewModel.showControls()
                        true
                    }
                    isNextKey -> {
                        if (uiState.hasNextEpisode) {
                            viewModel.playNextEpisode()
                        }
                        true
                    }
                    isPrevKey -> {
                        if (uiState.hasPrevEpisode) {
                            viewModel.playPrevEpisode()
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        // Multi-episode check supporting both TV series and episodic anime
        val isMultiEpisode = uiState.mediaType == MediaType.TV_SERIES ||
            (uiState.mediaType == MediaType.ANIME && (uiState.seasonNumber != null || uiState.availableEpisodes.isNotEmpty()))
        val isEpisodeOverlayActive = isMultiEpisode && uiState.isEpisodeSelectorOpen && !uiState.isScreenLocked
        val anyPlayerOverlayVisible = !isInPip && (
            (uiState.controlsVisible && !uiState.isScreenLocked) ||
                isEpisodeOverlayActive ||
                uiState.activeSidePanel != PlayerSidePanelType.NONE ||
                uiState.isBuffering ||
                uiState.isLoading ||
                showUnlockButton ||
                uiState.isFastForwarding2x ||
                uiState.showSkipIntro ||
                uiState.showSkipOutro ||
                uiState.showUpNextCard ||
                uiState.resumeNotice != null ||
                uiState.failoverNotice != null ||
                !uiState.pinchAspectToast.isNullOrBlank() ||
                !uiState.qualityIndicatorToast.isNullOrBlank()
            )
        var keepPlayerHazeSource by remember { mutableStateOf(anyPlayerOverlayVisible) }
        LaunchedEffect(anyPlayerOverlayVisible) {
            if (anyPlayerOverlayVisible) {
                keepPlayerHazeSource = true
            } else {
                // Keep Haze alive through HUD fade-out transition, then disable during clean fullscreen playback
                delay(340L)
                keepPlayerHazeSource = false
            }
        }

        // Video backdrop + TextureView source captured by LocalPlayerHazeState ONLY when an overlay needs live video glass
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (keepPlayerHazeSource) Modifier.hazeSource(state = playerHazeState) else Modifier)
        ) {
        // Layer 0: Startup Backdrop
        val showBackdrop = (!uiState.isPlaying && uiState.currentPositionMs == 0L) || uiState.isLoading
        if (showBackdrop && !uiState.backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = uiState.backdropUrl,
                contentDescription = null, // decorative
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.35f }
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.50f))
            )
        }

        // Layer 1: ExoPlayer Video Surface (TextureView so Compose Haze & AGSL Liquid Glass capture video frames)
        if (exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx)
                        .inflate(R.layout.euthopiar_player_view, FrameLayout(ctx), false) as PlayerView).apply {
                        this.player = exoPlayer
                        useController = false
                        subtitleView?.visibility = android.view.View.GONE
                        resizeMode = when (uiState.aspectRatioMode) {
                            AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            AspectRatioMode.FIXED_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        }
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                    if (view.subtitleView?.visibility != android.view.View.GONE) {
                        view.subtitleView?.visibility = android.view.View.GONE
                    }
                    val targetResizeMode = when (uiState.aspectRatioMode) {
                        AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        AspectRatioMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        AspectRatioMode.FIXED_16_9 -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                    }
                    if (view.resizeMode != targetResizeMode) {
                        view.resizeMode = targetResizeMode
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .graphicsLayer {
                        val s = if (isInPip) 1.0f else videoSurfaceScale
                        scaleX = s
                        scaleY = s
                    }
            )
        }

        // Slight 25% black dim when video is paused
        if (!uiState.isPlaying && !uiState.isLoading && !uiState.isBuffering && !isInPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.25f))
            )
        }
        }

        if (!isInPip) {
            // Layer 2: Gesture Detection Matrix (Taps, Pinch Zoom, Double-Tap Seek, Brightness & Volume Swipes, Hold to 2X)
            val isGesturesPaused = isEpisodeOverlayActive || uiState.activeSidePanel != PlayerSidePanelType.NONE
            PlayerGestureOverlay(
                controlsVisible = uiState.controlsVisible,
                isHolding2x = uiState.isFastForwarding2x,
                isGesturesPaused = isGesturesPaused,
                isScreenLocked = uiState.isScreenLocked,
                currentAspectRatioMode = uiState.aspectRatioMode,
                fillScale = fillScale,
                onHold2xStart = { viewModel.onHold2xStart() },
                onHold2xEnd = { viewModel.onHold2xEnd() },
                onSingleTap = { viewModel.toggleControls() },
                onDoubleTapSeek = { deltaMs -> viewModel.seekRelative(deltaMs) },
                onPinchAspect = { mode, label -> viewModel.triggerPinchAspect(mode, label) },
                onPinchBadgeLabel = { label -> viewModel.showPinchBadge(label) },
                onPinchScaleChanged = { scale -> videoSurfaceScale = scale },
                onPinchGestureActiveChanged = { active -> isPinchGestureInProgress = active },
                onLockedScreenTap = { triggerShowUnlockButton() },
                onBrightnessAdjusted = { newLevel ->
                    activeBrightnessOverrideRef.set(newLevel)
                    coroutineScope.launch(Dispatchers.IO) {
                        runCatching {
                            preferencesRepository.setSavedPlayerBrightness(
                                brightness = newLevel,
                                updatedAtMs = System.currentTimeMillis(),
                            )
                        }
                    }
                },
                seekIntervalSeconds = uiState.seekIntervalSeconds,
                modifier = Modifier.fillMaxSize()
            )

            // Layer 3: Isolated Leaf Subtitle Overlay (collects cues locally so root PlayerScreen never recomposes per cue)
            PlayerSubtitleLayer(
                viewModel = viewModel,
                isEpisodeOverlayActive = isEpisodeOverlayActive,
                controlsVisible = uiState.controlsVisible && !isEpisodeOverlayActive,
                captionStyle = uiState.captionStyle,
                hasResumeNotice = uiState.resumeNotice != null && !isEpisodeOverlayActive,
                modifier = Modifier.fillMaxSize()
            )

            // Layer 4: Playback Error Screen (safe/primary = solid white pill, secondary = glass pill)
            val activeError = uiState.userError ?: uiState.errorMessage?.let { UserError.SourceUnavailable }
            if (activeError != null && !uiState.isLoading && !uiState.isBuffering && !uiState.isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.92f))
                        .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                        .padding(Dimens.spacing32),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.widthIn(max = 520.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WifiOff,
                            contentDescription = null,
                            tint = EuthopiarColors.TextWhite72,
                            modifier = Modifier.size(Dimens.spacing48)
                        )
                        Spacer(modifier = Modifier.height(Dimens.spacing16))
                        Text(
                            text = if (activeError is UserError.NoSources) "No Stream Providers Installed" else stringResource(R.string.error_source_failed_title),
                            style = PlayerTokens.SheetHeadline.copy(fontSize = 20.sp, lineHeight = 24.sp),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(Dimens.spacing8))
                        Text(
                            text = if (activeError is UserError.NoSources) "Install a provider plugin or Stremio addon in settings to stream content." else stringResource(R.string.error_source_failed_hint),
                            style = PlayerTokens.HeaderSubtitle,
                            color = EuthopiarColors.TextWhite72,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(Dimens.spacing24))
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)) {
                            Box(
                                modifier = Modifier
                                    .height(Dimens.buttonHeight)
                                    .playerPressable(
                                        isWhiteElement = true,
                                        role = Role.Button,
                                        onClick = {
                                            if (uiState.isOfflinePlayback && uiState.videoDecoderMode != VideoDecoderMode.SOFTWARE) {
                                                viewModel.setVideoDecoderMode(VideoDecoderMode.SOFTWARE)
                                            } else if (activeError is UserError.NoSources && onNavigateToPluginManager != null) {
                                                onNavigateToPluginManager()
                                            } else if (uiState.availableServers.isNotEmpty() && !uiState.isOfflinePlayback) {
                                                viewModel.openSidePanel(PlayerSidePanelType.SOURCES)
                                            } else {
                                                viewModel.retry()
                                            }
                                        }
                                    )
                                    .clip(PlayerTokens.RadiusPill)
                                    .background(Color.White)
                                    .padding(horizontal = Dimens.spacing20),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when {
                                        uiState.isOfflinePlayback && uiState.videoDecoderMode != VideoDecoderMode.SOFTWARE -> "Play with SW Decoder"
                                        activeError is UserError.NoSources && onNavigateToPluginManager != null -> "Open Addons / Plugins"
                                        uiState.isOfflinePlayback -> "Retry Playback"
                                        else -> stringResource(R.string.action_try_another_source)
                                    },
                                    style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                                    color = PlayerTokens.LabelDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!uiState.isOfflinePlayback && uiState.videoDecoderMode != VideoDecoderMode.SOFTWARE) {
                                val swFallbackPressState = rememberLiquidPressState()
                                val swFallbackPressProgress = animateLiquidPressProgress(swFallbackPressState.isPressed)
                                Box(
                                    modifier = Modifier
                                        .height(Dimens.buttonHeight)
                                        .playerPressable(
                                            pressState = swFallbackPressState,
                                            role = Role.Button,
                                            onClickLabel = "Try Software Decoder",
                                            onClick = { viewModel.setVideoDecoderMode(VideoDecoderMode.SOFTWARE) }
                                        )
                                        .videoOverlayGlass(
                                            shape = PlayerTokens.RadiusPill,
                                            pressState = swFallbackPressState,
                                            pressProgress = swFallbackPressProgress
                                        )
                                        .padding(horizontal = Dimens.spacing16),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Try SW",
                                        style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            val goBackPressState = rememberLiquidPressState()
                            val goBackPressProgress = animateLiquidPressProgress(goBackPressState.isPressed)
                            Box(
                                modifier = Modifier
                                    .height(Dimens.buttonHeight)
                                    .playerPressable(
                                        pressState = goBackPressState,
                                        role = Role.Button,
                                        onClick = onBack
                                    )
                                    .videoOverlayGlass(
                                        shape = PlayerTokens.RadiusPill,
                                        pressState = goBackPressState,
                                        pressProgress = goBackPressProgress
                                    )
                                    .padding(horizontal = Dimens.spacing20),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.action_go_back),
                                    style = PlayerTokens.RowTitle.copy(fontSize = 14.sp),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Layer 5: Top & Bottom Soft Gradients (yield cleanly whenever Cinema Episode Carousel is open)
            val showHud = uiState.controlsVisible && !uiState.isScreenLocked && !isEpisodeOverlayActive
            PlayerTopGradient(
                visible = showHud,
                modifier = Modifier.align(Alignment.TopCenter)
            )
            PlayerBottomGradient(
                visible = showHud,
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            // Layer 6: Top Bar
            PlayerTopBar(
                visible = showHud,
                isScrubbing = uiState.isScrubbing,
                title = uiState.mediaTitle,
                subtitle = uiState.episodeTitle,
                isTvSeries = isMultiEpisode,
                isLiveStream = uiState.isLiveStream,
                seasonNumber = uiState.seasonNumber,
                episodeNumber = uiState.episodeNumber,
                isEpisodeSelectorOpen = uiState.isEpisodeSelectorOpen,
                isOfflinePlayback = uiState.isOfflinePlayback,
                selectedServer = uiState.selectedServer,
                isScreenLocked = uiState.isScreenLocked,
                onToggleLock = { viewModel.setScreenLocked(!uiState.isScreenLocked) },
                onToggleEpisodeSelector = { viewModel.toggleEpisodeSelector() },
                onAudioSubtitlesClick = { viewModel.openSidePanel(PlayerSidePanelType.AUDIO_SUBTITLES) },
                onCastClick = { showCastPickerSheet = true },
                onOverflowClick = { viewModel.openSidePanel(PlayerSidePanelType.SETTINGS) },
                isPipSupported = isPipSupported,
                onEnterPip = {
                    val mainAct = activity as? MainActivity
                    if (mainAct != null) {
                        mainAct.enterPipMode()
                    } else {
                        PipController.requestPip()
                    }
                },
                onBack = {
                    handleBackNavigation()
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Active HUD Toast: Yield TopCenter to FailoverPill when active; Aspect ratio pinch takes next priority.
            // Quality toast only appears on explicit manual quality change or adaptive step-down.
            val activeHudToast = when {
                isEpisodeOverlayActive -> null
                uiState.isFastForwarding2x -> null
                uiState.failoverNotice != null -> null
                !uiState.pinchAspectToast.isNullOrBlank() -> uiState.pinchAspectToast
                !uiState.qualityIndicatorToast.isNullOrBlank() -> uiState.qualityIndicatorToast
                else -> null
            }

            // Layer 7: Center Cluster (optically centered at ~44% height in landscape)
            val playerConfig = androidx.compose.ui.platform.LocalConfiguration.current
            val isLandscapePlayer = playerConfig.screenWidthDp > playerConfig.screenHeightDp
            val isCompactLandscapeHeight = playerConfig.screenHeightDp < 360
            val density = LocalDensity.current
            val isOutro = uiState.showSkipOutro
            val isIntroOrOutroVisible = (uiState.showSkipIntro || uiState.showSkipOutro) &&
                !uiState.isScreenLocked && !uiState.isLiveStream && !isEpisodeOverlayActive
            val skipDockTopEnd = isCompactLandscapeHeight && showHud
            val skipAlignment = when {
                skipDockTopEnd -> Alignment.TopEnd
                isOutro && uiState.showUpNextCard -> Alignment.BottomStart
                else -> Alignment.BottomEnd
            }
            val rightOverlayActive = (isIntroOrOutroVisible && skipAlignment == Alignment.BottomEnd) ||
                (uiState.showUpNextCard && !uiState.isLiveStream)

            PlayerCenterCluster(
                visible = showHud && !uiState.isScreenLocked,
                isScrubbing = uiState.isScrubbing,
                isPlaying = uiState.isPlaying,
                isLoading = uiState.isLoading,
                isBuffering = uiState.isBuffering,
                seekIntervalSeconds = uiState.seekIntervalSeconds,
                isLiveStream = uiState.isLiveStream,
                hasPreviousEpisode = isMultiEpisode && uiState.hasPrevEpisode,
                hasNextEpisode = isMultiEpisode && uiState.hasNextEpisode,
                onPreviousEpisode = { viewModel.playPrevEpisode() },
                onNextEpisode = { viewModel.playNextEpisode() },
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onSeekRelative = { deltaMs -> viewModel.seekRelative(deltaMs) },
                onTryAnotherSource = { viewModel.openSidePanel(PlayerSidePanelType.SOURCES) },
                playPauseFocusRequester = playPauseFocusRequester,
                isP2p = uiState.isP2pStream,
                p2pPhaseLabel = uiState.p2pPhaseLabel,
                p2pPeers = uiState.p2pPeers,
                p2pSeeds = uiState.p2pSeeds,
                p2pDownloadSpeed = uiState.p2pDownloadSpeed,
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        translationY = if (isLandscapePlayer) with(density) { (-14).dp.toPx() } else 0f
                    }
            )

            // Layer 7.5: Standalone Centered 56 dp Glass Buffering Spinner (Section 3.3)
            // When controls are hidden and video is buffering/loading
            if (!showHud && !isEpisodeOverlayActive && (uiState.isBuffering || uiState.isLoading) && !uiState.isScreenLocked) {
                BufferingSpinner(
                    isStartup = uiState.isLoading,
                    onTryAnotherSource = { viewModel.openSidePanel(PlayerSidePanelType.SOURCES) },
                    isP2p = uiState.isP2pStream,
                    p2pPhaseLabel = uiState.p2pPhaseLabel,
                    p2pPeers = uiState.p2pPeers,
                    p2pSeeds = uiState.p2pSeeds,
                    p2pDownloadSpeed = uiState.p2pDownloadSpeed,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Layer 8: Isolated Leaf Bottom Controls (collects high-frequency playbackProgress locally!)
            PlayerBottomControlsWithProgress(
                viewModel = viewModel,
                visible = showHud,
                isScrubbing = uiState.isScrubbing,
                scrubPositionMs = uiState.scrubPositionMs,
                playbackSpeed = uiState.playbackSpeed,
                isTvSeries = isMultiEpisode,
                isLiveStream = uiState.isLiveStream,
                hasNextEpisode = uiState.hasNextEpisode,
                mediaTitle = uiState.mediaTitle,
                episodeTitle = uiState.episodeTitle,
                seasonNumber = uiState.seasonNumber,
                episodeNumber = uiState.episodeNumber,
                serverName = uiState.selectedServer?.serverName,
                logoUrl = uiState.logoUrl,
                genres = uiState.genres,
                rating = uiState.rating,
                contentRating = uiState.contentRating,
                showRemainingTime = showRemainingTime,
                aspectRatioMode = uiState.aspectRatioMode,
                videoDecoderMode = uiState.videoDecoderMode,
                activeVideoDecoderName = uiState.activeVideoDecoderName,
                selectedServer = uiState.selectedServer,
                selectedQuality = uiState.selectedQuality,
                availableServers = uiState.availableServers,
                activeSidePanel = uiState.activeSidePanel,
                isEpisodeSelectorOpen = uiState.isEpisodeSelectorOpen,
                sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
                onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
                onScrubStart = { pos -> viewModel.onScrubStart(pos) },
                onScrubProgress = { pos -> viewModel.onScrubProgress(pos) },
                onScrubEnd = { pos -> viewModel.onScrubEnd(pos) },
                onOpenEpisodes = {
                    viewModel.closeSidePanel()
                    viewModel.setEpisodeSelectorOpen(true)
                },
                onOpenSources = { viewModel.openSidePanel(PlayerSidePanelType.SOURCES) },
                onSelectServer = { server -> viewModel.selectServer(server) },
                onOpenSpeed = { viewModel.openSidePanel(PlayerSidePanelType.SPEED) },
                onOpenAudioSubtitles = { viewModel.openSidePanel(PlayerSidePanelType.AUDIO) },
                onOpenAudio = { viewModel.openSidePanel(PlayerSidePanelType.AUDIO) },
                onOpenSubtitles = { viewModel.openSidePanel(PlayerSidePanelType.SUBTITLES) },
                onOpenQuality = { viewModel.openSidePanel(PlayerSidePanelType.VIDEO_QUALITY) },
                onEnterPip = {
                    if (isPipSupported) {
                        try {
                            PipController.onRequestPip?.invoke() ?: (activity as? MainActivity)?.enterPipMode()
                        } catch (_: Exception) {}
                    }
                },
                onOpenCast = { showCastPickerSheet = true },
                onOpenExternalPlayer = { showCastPickerSheet = true },
                onCycleAspectRatio = { viewModel.cycleAspectRatio() },
                onSelectAspectRatio = { mode -> viewModel.setAspectRatio(mode) },
                onSelectVideoDecoderMode = { mode -> viewModel.setVideoDecoderMode(mode) },
                onSelectSpeed = { speed -> viewModel.setPlaybackSpeed(speed) },
                onLockScreen = { viewModel.setScreenLocked(true) },
                onOpenSettings = { viewModel.openSidePanel(PlayerSidePanelType.SETTINGS) },
                onNextEpisode = { viewModel.playNextEpisode() },
                subtitlesActive = uiState.selectedSubtitle.id != "off" && !uiState.selectedSubtitle.label.equals("Off", ignoreCase = true),
                hideRightQuickPills = rightOverlayActive,
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            // Layer 9.5: Unlock Button
            PlayerUnlockCircle(
                visible = uiState.isScreenLocked && showUnlockButton,
                onUnlocked = {
                    viewModel.setScreenLocked(false)
                    showUnlockButton = false
                },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                    .padding(start = 24.dp)
            )

            // Layer 10: Top HUD Indicator (Aspect Ratio & Quality Badge)
            PinchAspectBadge(
                label = activeHudToast,
                controlsVisible = showHud,
                onDismissed = {
                    viewModel.dismissQualityIndicator()
                    viewModel.dismissAspectToast()
                },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Layer 10.5: Frameless Cinema Episode & Season Carousel (smoothly replaces HUD with zero overlap)
            if (isMultiEpisode) {
                EpisodeSelectorPanel(
                    isOpen = isEpisodeOverlayActive,
                    currentSeason = uiState.seasonNumber,
                    currentEpisode = uiState.episodeNumber,
                    selectedSeasonInPanel = uiState.selectedSeasonForSelector,
                    availableSeasons = uiState.availableSeasons,
                    episodes = uiState.availableEpisodes,
                    playbackMap = uiState.episodePlaybackMap,
                    fallbackBackdropUrl = uiState.backdropUrl,
                    isLoading = uiState.isEpisodesLoading,
                    onSeasonSelect = { season -> viewModel.selectSeasonInSelector(season) },
                    onEpisodeSelect = { ep -> viewModel.selectEpisode(ep) },
                    onDismiss = { viewModel.setEpisodeSelectorOpen(false) },
                    onInteraction = { viewModel.resetAutoHideTimer() },
                    seriesTitle = uiState.mediaTitle,
                    modifier = Modifier.fillMaxSize().zIndex(22f)
                )
            }

            // Layer 11: Side Panel for Choices (Speed, Audio & Subtitles, Settings, Sleep Timer)
            PlayerSidePanel(
                activePanel = uiState.activeSidePanel,
                playbackSpeed = uiState.playbackSpeed,
                onSelectSpeed = { speed -> viewModel.setPlaybackSpeed(speed) },
                audioTracks = uiState.availableAudioTracks,
                selectedAudioTrack = uiState.selectedAudioTrack,
                onSelectAudioTrack = { track -> viewModel.selectAudioTrack(track) },
                dialogueBoostLevel = uiState.dialogueBoostLevel,
                onSelectDialogueBoost = { boost -> viewModel.setDialogueBoostLevel(boost) },
                isNightModeDrcEnabled = uiState.isNightModeDrcEnabled,
                onToggleNightModeDrc = { enabled -> viewModel.setNightModeDrc(enabled) },
                selectedSleepTimer = uiState.selectedSleepTimer,
                sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
                onSelectSleepTimer = { opt -> viewModel.setSleepTimer(opt) },
                subtitles = uiState.availableSubtitles,
                selectedSubtitle = uiState.selectedSubtitle,
                onSelectSubtitle = { sub -> viewModel.selectSubtitle(sub) },
                subtitleOffsetMs = uiState.subtitleOffsetMs,
                onAdjustSubtitleOffset = { delta -> viewModel.adjustSubtitleOffset(delta) },
                onResetSubtitleOffset = { viewModel.resetSubtitleOffset() },
                isSearchingExternalSubtitles = uiState.isSearchingExternalSubtitles,
                onSearchExternalSubtitles = { viewModel.searchExternalSubtitles() },
                subtitleSizeSp = uiState.subtitleSizeSp,
                subtitleColor = uiState.subtitleColor,
                subtitleBackgroundEnabled = uiState.subtitleBackgroundEnabled,
                subtitleOutline = uiState.subtitleOutline,
                captionStyle = uiState.captionStyle,
                onApplySubtitlePreset = { preset -> viewModel.applySubtitlePreset(preset) },
                onSubtitleSizeChange = { size -> viewModel.setSubtitleSize(size) },
                onSubtitleColorChange = { color -> viewModel.setSubtitleColor(color) },
                onCaptionFontStyleChange = { style -> viewModel.setCaptionFontStyle(style) },
                onCaptionBoldChange = { bold -> viewModel.setCaptionBold(bold) },
                onCaptionEdgeStyleChange = { edge -> viewModel.setCaptionEdgeStyle(edge) },
                onCaptionBackgroundStyleChange = { bg -> viewModel.setCaptionBackgroundStyle(bg) },
                onCaptionBackgroundOpacityChange = { op -> viewModel.setCaptionBackgroundOpacity(op) },
                onCaptionAnimationStyleChange = { anim -> viewModel.setCaptionAnimationStyle(anim) },
                onCaptionVerticalPositionChange = { pos -> viewModel.setCaptionVerticalPosition(pos) },
                onCaptionHorizontalAlignChange = { align -> viewModel.setCaptionHorizontalAlign(align) },
                onCaptionVerticalOffsetChange = { pct -> viewModel.setCaptionVerticalOffsetPercent(pct) },
                onResetCaptionStyle = { viewModel.resetCaptionStyleDefaults() },
                isSearchingStreams = uiState.isSearchingStreams,
                servers = uiState.availableServers,
                selectedServer = uiState.selectedServer,
                onSelectServer = { server ->
                    viewModel.selectServer(server)
                    viewModel.closeSidePanel()
                },
                qualities = uiState.availableQualities,
                selectedQuality = uiState.selectedQuality,
                onSelectQuality = { q -> viewModel.selectQuality(q) },
                aspectRatioMode = uiState.aspectRatioMode,
                onSelectAspectRatio = { ar -> viewModel.setAspectRatio(ar) },
                videoDecoderMode = uiState.videoDecoderMode,
                activeVideoDecoderName = uiState.activeVideoDecoderName,
                onSelectVideoDecoderMode = { mode -> viewModel.setVideoDecoderMode(mode) },
                audioDecoderMode = uiState.audioDecoderMode,
                activeAudioDecoderName = uiState.activeAudioDecoderName,
                onSelectAudioDecoderMode = { mode -> viewModel.setAudioDecoderMode(mode) },
                onOpenSleepTimer = { viewModel.openSidePanel(PlayerSidePanelType.SLEEP_TIMER) },
                isPipSupported = isPipSupported,
                onEnterPip = {
                    PipController.onRequestPip?.invoke() ?: (activity as? MainActivity)?.enterPipMode()
                },
                onLockScreen = { viewModel.setScreenLocked(true) },
                seekIntervalSeconds = uiState.seekIntervalSeconds,
                onSelectSeekInterval = { sec -> viewModel.setSeekInterval(sec) },
                smartFailoverEnabled = uiState.smartFailoverEnabled,
                onToggleSmartFailover = { enabled -> viewModel.setSmartFailoverEnabled(enabled) },
                onDismiss = { viewModel.closeSidePanel() },
                onInteraction = { viewModel.resetAutoHideTimer() },
                modifier = Modifier.zIndex(20f)
            )

            val controlsVisible = showHud
            val reduceMotion = LocalReduceMotion.current
            val targetLiftPx = with(density) { (if (controlsVisible && !uiState.isScreenLocked) -74.dp else 0.dp).toPx() }
            val overlayLiftPx by animateFloatAsState(
                targetValue = targetLiftPx,
                animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.80f, stiffness = 400f),
                label = "overlayLiftPx"
            )

            // Layer 11.5: Up Next Episode Countdown Card
            UpNextCountdownCard(
                visible = uiState.showUpNextCard && !uiState.isLiveStream && !isEpisodeOverlayActive,
                nextEpisode = uiState.upNextEpisode,
                countdownSeconds = uiState.upNextCountdownSeconds,
                onPlayNow = { viewModel.playUpNextNow() },
                onDismiss = { viewModel.dismissUpNextCard() },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(end = Dimens.spacing20, bottom = Dimens.spacing24)
                    .graphicsLayer { translationY = overlayLiftPx }
                    .zIndex(18f)
            )

            // Layer 12: Transient Frosted Glass Resume Notice Snackbar
            ResumeNoticeSnackbar(
                resumeNotice = if (isEpisodeOverlayActive) null else uiState.resumeNotice,
                onStartOver = {
                    viewModel.restartFromBeginning()
                    viewModel.dismissResumeNotice()
                },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(start = Dimens.spacing24, bottom = Dimens.spacing24)
                    .graphicsLayer { translationY = overlayLiftPx }
            )

            // Layer 12.5: In-Player Automatic Failover Notification Pill
            FailoverPill(
                notice = if (!uiState.isFastForwarding2x && !isEpisodeOverlayActive) uiState.failoverNotice else null,
                controlsVisible = showHud,
                onDismiss = { viewModel.dismissFailoverNotice() },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(19f)
            )

            // Layer 12.6: Pre-Play Quality Conflict Alert Dialog
            uiState.qualityConflictNotice?.let { conflict ->
                val reqMbps = (conflict.requiredBitrateBps / 1_000_000L).coerceAtLeast(1)
                val estMbps = (conflict.estimatedBitrateBps / 1_000_000L).coerceAtLeast(1)
                VelvetAlertDialog(
                    onDismissRequest = { viewModel.dismissQualityConflictNotice() },
                    title = stringResource(R.string.player_bandwidth_warning_title),
                    message = stringResource(
                        R.string.player_bandwidth_warning_msg,
                        conflict.requestedQuality,
                        reqMbps,
                        estMbps
                    ),
                    confirmText = stringResource(R.string.player_switch_to_quality, conflict.recommendedQuality),
                    dismissText = stringResource(R.string.player_continue_anyway),
                    icon = Icons.Outlined.WifiOff,
                    onConfirm = { viewModel.confirmSwitchToRecommendedQuality() },
                    onDismiss = { viewModel.continueAnywayWithConflictQuality() }
                )
            }

            // Layer 13: Toast Message
            AnimatedVisibility(
                visible = uiState.toastMessage != null,
                enter = if (reduceMotion) {
                    fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
                } else {
                    fadeIn(tween(PlayerTokens.HudEnterMs, easing = PlayerTokens.EaseOut)) +
                        slideInVertically(tween(PlayerTokens.HudEnterMs, easing = PlayerTokens.EaseOut)) { -it / 2 }
                },
                exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.HudExitMs)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(top = Dimens.spacing72, start = Dimens.spacing16, end = Dimens.spacing16)
            ) {
                uiState.toastMessage?.let { msg ->
                    Box(
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                            .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing8)
                    ) {
                        Text(
                            text = msg,
                            style = AppTypography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Layer 13.5: Skip Intro / Skip Outro Floating Overlay (with 6s perimeter countdown)
            val extraStackShiftPx = with(density) {
                (if (!skipDockTopEnd && skipAlignment == Alignment.BottomEnd && uiState.showUpNextCard) -68.dp else 0.dp).toPx()
            }

            SkipIntroOverlay(
                visible = isIntroOrOutroVisible,
                isOutro = isOutro,
                skipLabel = if (isOutro) stringResource(R.string.player_skip_outro) else uiState.skipIntroLabel,
                onSkip = {
                    if (isOutro) viewModel.skipOutro() else viewModel.skipIntro()
                },
                onDismiss = { viewModel.dismissSkipIntro() },
                modifier = Modifier
                    .align(skipAlignment)
                    .then(if (skipDockTopEnd) Modifier.statusBarsPadding() else Modifier.navigationBarsPadding())
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                    .padding(
                        top = if (skipDockTopEnd) Dimens.spacing64 else 0.dp,
                        start = if (skipAlignment == Alignment.BottomStart) Dimens.spacing24 else 0.dp,
                        end = if (skipAlignment == Alignment.BottomEnd || skipDockTopEnd) Dimens.spacing24 else 0.dp,
                        bottom = if (skipDockTopEnd) 0.dp else Dimens.spacing24
                    )
                    .graphicsLayer {
                        translationY = if (skipDockTopEnd) 0f else overlayLiftPx + extraStackShiftPx
                    }
                    .zIndex(18f)
            )

            // Layer 14: Cast & External Playback Picker Sheet & Euthopiar TV Companion
            if (showCastPickerSheet || showTvCompanionSheet) {
                val companionContext = androidx.compose.ui.platform.LocalContext.current
                val activeStreamSource = uiState.selectedServer?.streamSource
                val activeSub = uiState.selectedSubtitle.takeIf { it.id != "off" && !it.url.isNullOrBlank() }
                val activeProfileId = com.kuneplay.app.data.profile.ProfileManager
                    .getInstance(companionContext)
                    .activeProfile
                    .value
                    .id
                    .ifBlank { "default_user" }
                val liveProgress = viewModel.playbackProgress.value
                val currentHandoffContext = com.kuneplay.app.data.tv.TvHandoffPayload(
                    action = "play",
                    mediaId = mediaId,
                    title = uiState.mediaTitle,
                    mediaType = uiState.mediaType.name,
                    provider = provider ?: uiState.providerName,
                    episodeData = episodeData,
                    episodeTitle = uiState.episodeTitle,
                    seasonNumber = uiState.seasonNumber,
                    episodeNumber = uiState.episodeNumber,
                    positionMs = liveProgress.currentPositionMs.takeIf { it > 0L } ?: uiState.currentPositionMs,
                    durationMs = liveProgress.durationMs.takeIf { it > 0L } ?: uiState.durationMs,
                    posterUrl = uiState.backdropUrl,
                    backdropUrl = uiState.backdropUrl,
                    streamUrl = activeStreamSource?.url,
                    streamHeaders = activeStreamSource?.headers ?: emptyMap(),
                    isM3u8 = activeStreamSource?.isM3u8 ?: false,
                    subtitleUrl = activeSub?.url,
                    subtitleLabel = activeSub?.label,
                    profileId = activeProfileId
                )

                if (showCastPickerSheet) {
                    CastPickerSheet(
                        streamSource = activeStreamSource,
                        mediaTitle = uiState.mediaTitle,
                        handoffContext = currentHandoffContext,
                        onPlaybackHandedOffToTv = { viewModel.pause() },
                        onOpenTvRemote = { tv ->
                            preselectedTvForSheet = tv
                            showCastPickerSheet = false
                            showTvCompanionSheet = true
                        },
                        onDismiss = { showCastPickerSheet = false }
                    )
                }

                if (showTvCompanionSheet) {
                    com.kuneplay.app.ui.tv.TvCompanionSheet(
                        pendingHandoff = currentHandoffContext,
                        preselectedTv = preselectedTvForSheet,
                        onHandoffSent = { viewModel.pause() },
                        onDismiss = {
                            preselectedTvForSheet = null
                            showTvCompanionSheet = false
                        }
                    )
                }
            }
        }
    }
    }
}

/**
 * Modern Subtitle Overlay with customizable typography, GPU-only cue animations,
 * precision viewport-relative placement, and smooth HUD collision avoidance.
 */
@Composable
private fun SubtitleOverlay(
    text: String?,
    alignment: Alignment = Alignment.BottomCenter,
    controlsVisible: Boolean,
    captionStyle: CaptionStyleConfig = CaptionStyleConfig(),
    hasResumeNotice: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isTop = alignment == Alignment.TopCenter || alignment == Alignment.TopStart || alignment == Alignment.TopEnd
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    val targetBottomShiftPx = with(density) {
        when {
            controlsVisible && hasResumeNotice -> -112.dp
            controlsVisible -> -68.dp
            hasResumeNotice -> -44.dp
            else -> 0.dp
        }.toPx()
    }
    val bottomShiftPx by animateFloatAsState(
        targetValue = targetBottomShiftPx,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationStandard, easing = Motion.EaseOutQuint),
        label = "subBottomShiftPx"
    )
    val targetTopShiftPx = with(density) { (if (controlsVisible) 56.dp else 0.dp).toPx() }
    val topShiftPx by animateFloatAsState(
        targetValue = targetTopShiftPx,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationStandard, easing = Motion.EaseOutQuint),
        label = "subTopShiftPx"
    )

    val cleanText = remember(text) {
        if (text.isNullOrBlank()) ""
        else SubtitleParser.sanitizeSubtitleText(text)
    }

    val effectiveTextAlign = when (alignment) {
        Alignment.TopStart, Alignment.CenterStart, Alignment.BottomStart -> TextAlign.Start
        Alignment.TopEnd, Alignment.CenterEnd, Alignment.BottomEnd -> TextAlign.End
        else -> TextAlign.Center
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val userOffsetFraction = captionStyle.safeVerticalOffsetPercent / 100f
        val lowerThirdExtra = if (!isTop && captionStyle.verticalPosition == CaptionVerticalPosition.LOWER_THIRD) 0.14f else 0f
        val userVerticalShiftPx = (viewportHeightPx * (userOffsetFraction + lowerThirdExtra).coerceAtMost(0.54f))
        val effectiveShiftPx = if (isTop) {
            userVerticalShiftPx + topShiftPx
        } else {
            -userVerticalShiftPx + bottomShiftPx
        }

        AnimatedVisibility(
            visible = cleanText.isNotBlank(),
            enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else 110)),
            exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else 110)),
            modifier = Modifier
                .align(alignment)
                .padding(
                    start = Dimens.spacing32,
                    end = Dimens.spacing32,
                    top = if (isTop) Dimens.spacing16 else 0.dp,
                    bottom = if (!isTop) Dimens.spacing16 else 0.dp
                )
                .graphicsLayer {
                    translationY = effectiveShiftPx
                }
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = alignment
            ) {
                AnimatedCaptionCue(
                    text = cleanText,
                    config = captionStyle,
                    textAlign = effectiveTextAlign
                )
            }
        }
    }
}

@Composable
fun UpNextCountdownCard(
    visible: Boolean,
    nextEpisode: EpisodeItem?,
    countdownSeconds: Int,
    onPlayNow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    AnimatedVisibility(
        visible = visible && nextEpisode != null,
        enter = if (reduceMotion) {
            fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            fadeIn(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)) +
                slideInHorizontally(tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut)) { it / 2 }
        },
        exit = if (reduceMotion) {
            fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
        } else {
            fadeOut(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)) +
                slideOutHorizontally(tween(PlayerTokens.ControlsHideDuration, easing = PlayerTokens.EaseIn)) { it / 2 }
        },
        modifier = modifier
    ) {
        if (nextEpisode == null) return@AnimatedVisibility

        Box(
            modifier = Modifier
                .width(320.dp)
                .videoOverlayGlass(PlayerTokens.RadiusMedium)
                .padding(Dimens.spacing16)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.player_up_next_in, countdownSeconds),
                        color = EuthopiarColors.TextWhite72,
                        style = PlayerTokens.SheetSubtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val dismissNextPressState = rememberLiquidPressState()
                    val dismissNextPressProgress = animateLiquidPressProgress(dismissNextPressState.isPressed)
                    val dismissUpNextDesc = stringResource(R.string.player_dismiss_up_next_desc)
                    Box(
                        modifier = Modifier
                            .size(Dimens.minTouchTarget)
                            .playerPressable(
                                pressState = dismissNextPressState,
                                liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                                role = Role.Button,
                                onClickLabel = dismissUpNextDesc
                            ) { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(Dimens.iconL)
                                .videoOverlayGlass(
                                    shape = CircleShape,
                                    pressState = dismissNextPressState,
                                    pressProgress = dismissNextPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.player_dismiss_desc),
                                tint = EuthopiarColors.TextWhite72,
                                modifier = Modifier.size(Dimens.iconS)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.spacing8))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 80.dp, height = 45.dp)
                            .clip(ShapeS)
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(HairlineWidth, PlayerTokens.StandardGlassBorder, ShapeS)
                    ) {
                        AppAsyncImage(
                            model = nextEpisode.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            titleForFallback = stringResource(R.string.details_episode_fallback_short, nextEpisode.episodeNumber),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.width(Dimens.spacing12))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "S${nextEpisode.seasonNumber} E${nextEpisode.episodeNumber}",
                            color = EuthopiarColors.TextWhite72,
                            style = PlayerTokens.RowMeta,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = nextEpisode.title.ifBlank {
                                stringResource(R.string.details_episode_number, nextEpisode.episodeNumber)
                            },
                            color = Color.White,
                            style = PlayerTokens.RowTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Dimens.spacing12))

                // Solid white primary pill (48dp height)
                val playNowLabel = stringResource(R.string.player_play_now)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(Dimens.buttonHeight)
                        .playerPressable(
                            isWhiteElement = true,
                            role = Role.Button,
                            onClickLabel = playNowLabel
                        ) {
                            onPlayNow()
                        }
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = LucideIcons.Play,
                            contentDescription = null,
                            tint = PlayerTokens.LabelDark,
                            modifier = Modifier.size(Dimens.iconM)
                        )
                        Spacer(modifier = Modifier.width(Dimens.spacing8))
                        Text(
                            text = playNowLabel,
                            color = PlayerTokens.LabelDark,
                            style = AppTypography.labelLarge.copy(fontWeight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerSubtitleLayer(
    viewModel: PlayerViewModel,
    isEpisodeOverlayActive: Boolean,
    controlsVisible: Boolean,
    captionStyle: CaptionStyleConfig,
    hasResumeNotice: Boolean,
    modifier: Modifier = Modifier
) {
    val subtitleText by viewModel.currentSubtitleText.collectAsState()
    val currentCue by viewModel.currentSubtitleCue.collectAsState()
    val alignment = resolveEffectiveCaptionAlignment(captionStyle, currentCue?.alignment)
    Box(modifier = modifier) {
        SubtitleOverlay(
            text = if (isEpisodeOverlayActive) null else (currentCue?.text ?: subtitleText),
            alignment = alignment,
            controlsVisible = controlsVisible,
            captionStyle = captionStyle,
            hasResumeNotice = hasResumeNotice,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun PlayerBottomControlsWithProgress(
    viewModel: PlayerViewModel,
    visible: Boolean,
    isScrubbing: Boolean,
    scrubPositionMs: Long,
    playbackSpeed: Float,
    isTvSeries: Boolean,
    isLiveStream: Boolean,
    hasNextEpisode: Boolean,
    mediaTitle: String,
    episodeTitle: String?,
    seasonNumber: Int?,
    episodeNumber: Int?,
    serverName: String?,
    logoUrl: String?,
    genres: List<String>,
    rating: String?,
    contentRating: String?,
    showRemainingTime: Boolean,
    aspectRatioMode: AspectRatioMode,
    videoDecoderMode: VideoDecoderMode,
    activeVideoDecoderName: String?,
    selectedServer: ServerSourceOption?,
    selectedQuality: VideoQualityOption,
    availableServers: List<ServerSourceOption>,
    activeSidePanel: PlayerSidePanelType,
    isEpisodeSelectorOpen: Boolean,
    sleepTimerRemainingSeconds: Int?,
    onToggleRemainingTime: () -> Unit,
    onScrubStart: (Long) -> Unit,
    onScrubProgress: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    onOpenEpisodes: () -> Unit,
    onOpenSources: () -> Unit,
    onSelectServer: (ServerSourceOption) -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAudioSubtitles: () -> Unit,
    onOpenAudio: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onOpenQuality: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenCast: () -> Unit,
    onOpenExternalPlayer: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onSelectVideoDecoderMode: (VideoDecoderMode) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onLockScreen: () -> Unit,
    onOpenSettings: () -> Unit,
    onNextEpisode: () -> Unit,
    subtitlesActive: Boolean,
    hideRightQuickPills: Boolean,
    modifier: Modifier = Modifier
) {
    // Only subscribe to the 20-50Hz progress stream while HUD is visible (or during scrubbing)
    val progress = if (visible || isScrubbing) {
        viewModel.playbackProgress.collectAsState().value
    } else {
        remember(visible) { viewModel.playbackProgress.value }
    }
    PlayerBottomControls(
        visible = visible,
        isScrubbing = isScrubbing,
        currentPositionMs = progress.currentPositionMs,
        durationMs = progress.durationMs,
        bufferedPositionMs = progress.bufferedPositionMs,
        scrubPositionMs = scrubPositionMs,
        playbackSpeed = playbackSpeed,
        isTvSeries = isTvSeries,
        isLiveStream = isLiveStream,
        hasNextEpisode = hasNextEpisode,
        mediaTitle = mediaTitle,
        episodeTitle = episodeTitle,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        serverName = serverName,
        logoUrl = logoUrl,
        genres = genres,
        rating = rating,
        contentRating = contentRating,
        showRemainingTime = showRemainingTime,
        aspectRatioMode = aspectRatioMode,
        videoDecoderMode = videoDecoderMode,
        activeVideoDecoderName = activeVideoDecoderName,
        selectedServer = selectedServer,
        selectedQuality = selectedQuality,
        availableServers = availableServers,
        activeSidePanel = activeSidePanel,
        isEpisodeSelectorOpen = isEpisodeSelectorOpen,
        sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
        onToggleRemainingTime = onToggleRemainingTime,
        onScrubStart = onScrubStart,
        onScrubProgress = onScrubProgress,
        onScrubEnd = onScrubEnd,
        onOpenEpisodes = onOpenEpisodes,
        onOpenSources = onOpenSources,
        onSelectServer = onSelectServer,
        onOpenSpeed = onOpenSpeed,
        onOpenAudioSubtitles = onOpenAudioSubtitles,
        onOpenAudio = onOpenAudio,
        onOpenSubtitles = onOpenSubtitles,
        onOpenQuality = onOpenQuality,
        onEnterPip = onEnterPip,
        onOpenCast = onOpenCast,
        onOpenExternalPlayer = onOpenExternalPlayer,
        onCycleAspectRatio = onCycleAspectRatio,
        onSelectAspectRatio = onSelectAspectRatio,
        onSelectVideoDecoderMode = onSelectVideoDecoderMode,
        onSelectSpeed = onSelectSpeed,
        onLockScreen = onLockScreen,
        onOpenSettings = onOpenSettings,
        onNextEpisode = onNextEpisode,
        subtitlesActive = subtitlesActive,
        hideRightQuickPills = hideRightQuickPills,
        modifier = modifier
    )
}
