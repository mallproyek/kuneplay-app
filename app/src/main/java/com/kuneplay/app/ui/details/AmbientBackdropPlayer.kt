package com.kuneplay.app.ui.details

import android.content.Context
import android.graphics.Matrix
import android.os.SystemClock
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import com.kuneplay.app.ui.theme.Motion
import kotlin.math.abs
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import com.kuneplay.app.core.trailer.TrailerExtractionPlatform
import com.kuneplay.app.core.trailer.TrailerPlaybackResolver
import com.kuneplay.app.core.trailer.TrailerPlaybackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Native Media3 ExoPlayer TextureView ambient backdrop trailer player.
 *
 * Plays raw YouTube video/audio streams natively extracted via InnerTube with
 * zero YouTube overlays, automatic letterbox black-bar zoom compensation,
 * chunked range anti-throttling, and seamless crossfade only after onRenderedFirstFrame().
 */
@Composable
fun AmbientBackdropPlayer(
    trailerUrl: String,
    canPlay: Boolean,
    isMuted: Boolean = true,
    onPlaybackActive: (Boolean) -> Unit = {},
    onPlaybackError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (trailerUrl.isBlank()) return

    val currentOnPlaybackError by rememberUpdatedState(onPlaybackError)
    var playbackSource by remember(trailerUrl) { mutableStateOf<TrailerPlaybackSource?>(null) }

    LaunchedEffect(trailerUrl) {
        val resolved = withContext(Dispatchers.IO) {
            TrailerPlaybackResolver.resolveFromYouTubeUrl(trailerUrl)
        }
        if (resolved == null) {
            currentOnPlaybackError()
        } else {
            playbackSource = resolved
        }
    }

    val source = playbackSource
    if (source != null) {
        AmbientBackdropPlayerSurface(
            source = source,
            trailerUrl = trailerUrl,
            canPlay = canPlay,
            isMuted = isMuted,
            onPlaybackActive = onPlaybackActive,
            onPlaybackError = onPlaybackError,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun AmbientBackdropPlayerSurface(
    source: TrailerPlaybackSource,
    trailerUrl: String,
    canPlay: Boolean,
    isMuted: Boolean,
    onPlaybackActive: (Boolean) -> Unit,
    onPlaybackError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestCanPlay = rememberUpdatedState(canPlay)
    val latestOnPlaybackActive = rememberUpdatedState(onPlaybackActive)
    val latestOnPlaybackError = rememberUpdatedState(onPlaybackError)

    var playerContainer by remember { mutableStateOf<HeroTrailerTextureContainer?>(null) }
    var hasRenderedFirstFrame by remember(source) { mutableStateOf(false) }

    val exoPlayer = remember(source) {
        val dataSourceFactory = YoutubeChunkedDataSourceFactory(TrailerExtractionPlatform.defaultHeaders)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                val audioUrl = source.audioUrl
                if (!audioUrl.isNullOrBlank()) {
                    val videoSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(source.videoUrl))
                    val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(audioUrl))
                    setMediaSource(MergingMediaSource(videoSource, audioSource))
                } else {
                    setMediaItem(MediaItem.fromUri(source.videoUrl))
                }
                repeatMode = Player.REPEAT_MODE_OFF
                volume = if (isMuted) 0f else 1f
                playWhenReady = canPlay
                prepare()
            }
    }

    val reduceMotion = com.kuneplay.app.ui.theme.LocalReduceMotion.current
    val cachedZoom = remember(trailerUrl) { TrailerLetterboxCache.get(trailerUrl) }
    var isZoomReady by remember(exoPlayer, trailerUrl) { mutableStateOf(cachedZoom != null) }
    var hasDetectedZoom by remember(exoPlayer, trailerUrl) { mutableStateOf(cachedZoom != null) }
    val letterboxZoomAnim = remember(exoPlayer, trailerUrl) { Animatable(cachedZoom ?: 1f) }
    val latestIsZoomReady = rememberUpdatedState(isZoomReady)

    // Stay hidden behind the backdrop artwork until zoom is resolved so the first visible frame is already framed
    val isPlayerVisible = hasRenderedFirstFrame && canPlay && isZoomReady
    val playerAlpha by animateFloatAsState(
        targetValue = if (isPlayerVisible) 1f else 0f,
        animationSpec = when {
            reduceMotion -> snap()
            isPlayerVisible -> tween(durationMillis = 500)
            else -> tween(durationMillis = 150, easing = Motion.EaseOutQuint)
        },
        label = "ambientPlayerAlpha",
    )

    DisposableEffect(exoPlayer, lifecycleOwner) {
        fun detachVideoSurface() {
            playerContainer?.detachPlayer(exoPlayer)
        }

        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                playerContainer?.setVideoSize(videoSize)
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
                if (exoPlayer.isPlaying && latestCanPlay.value && latestIsZoomReady.value) {
                    latestOnPlaybackActive.value(true)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                latestOnPlaybackActive.value(
                    isPlaying && hasRenderedFirstFrame && latestCanPlay.value && latestIsZoomReady.value
                )
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    exoPlayer.seekTo(0)
                    if (latestCanPlay.value) {
                        exoPlayer.play()
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                detachVideoSurface()
                TrailerPlaybackResolver.invalidateCache(trailerUrl)
                TrailerLetterboxCache.remove(trailerUrl)
                latestOnPlaybackActive.value(false)
                latestOnPlaybackError.value()
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (latestCanPlay.value) {
                        playerContainer?.attachPlayer(exoPlayer)
                        exoPlayer.play()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    exoPlayer.pause()
                    detachVideoSurface()
                    latestOnPlaybackActive.value(false)
                }
                else -> Unit
            }
        }

        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
            detachVideoSurface()
            latestOnPlaybackActive.value(false)
            exoPlayer.stop()
            exoPlayer.release()
            playerContainer = null
        }
    }

    LaunchedEffect(exoPlayer, canPlay) {
        exoPlayer.playWhenReady = canPlay
        if (canPlay) {
            playerContainer?.attachPlayer(exoPlayer)
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                exoPlayer.prepare()
            }
            exoPlayer.play()
            if (hasRenderedFirstFrame && isZoomReady) {
                latestOnPlaybackActive.value(true)
            }
        } else {
            exoPlayer.pause()
            latestOnPlaybackActive.value(false)
        }
    }

    LaunchedEffect(exoPlayer, isMuted, reduceMotion) {
        val target = if (isMuted) 0f else 1f
        if (reduceMotion) {
            exoPlayer.volume = target
            return@LaunchedEffect
        }
        val start = exoPlayer.volume.coerceIn(0f, 1f)
        if (abs(start - target) < 0.001f) {
            exoPlayer.volume = target
            return@LaunchedEffect
        }
        val ramp = Animatable(start)
        ramp.animateTo(
            targetValue = target,
            animationSpec = tween(durationMillis = 100, easing = Motion.EaseOutQuint)
        ) {
            exoPlayer.volume = value.coerceIn(0f, 1f)
        }
    }

    LaunchedEffect(exoPlayer, hasRenderedFirstFrame, lifecycleOwner, trailerUrl) {
        if (!hasRenderedFirstFrame || hasDetectedZoom) return@LaunchedEffect
        val tracker = LetterboxTracker()
        val sampler = LetterboxSampler()
        val preRevealStartMs = SystemClock.elapsedRealtime()
        try {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    val waitMs = if (!isZoomReady) 120L else LetterboxDetector.SAMPLE_INTERVAL_MS
                    delay(waitMs)
                    if (!isZoomReady && SystemClock.elapsedRealtime() - preRevealStartMs >= 1_600L) {
                        isZoomReady = true
                        if (exoPlayer.isPlaying && latestCanPlay.value) {
                            latestOnPlaybackActive.value(true)
                        }
                    }
                    if (LetterboxDetector.isSampleWindowOver(exoPlayer.currentPosition, exoPlayer.duration)) {
                        if (!isZoomReady) {
                            isZoomReady = true
                            if (exoPlayer.isPlaying && latestCanPlay.value) {
                                latestOnPlaybackActive.value(true)
                            }
                        }
                        break
                    }
                    if (!exoPlayer.isPlaying) continue
                    val textureView = playerContainer?.textureView ?: continue
                    val bar = sampler.sample(textureView) ?: continue
                    val resolvedZoom = tracker.resolveSample(bar) ?: continue
                    TrailerLetterboxCache.put(trailerUrl, resolvedZoom)
                    hasDetectedZoom = true
                    if (!isZoomReady || reduceMotion) {
                        letterboxZoomAnim.snapTo(resolvedZoom)
                        isZoomReady = true
                        if (exoPlayer.isPlaying && latestCanPlay.value) {
                            latestOnPlaybackActive.value(true)
                        }
                    } else {
                        letterboxZoomAnim.animateTo(
                            targetValue = resolvedZoom,
                            animationSpec = tween(durationMillis = 260, easing = Motion.EaseOutQuint)
                        )
                    }
                    break
                }
            }
        } finally {
            sampler.release()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .graphicsLayer {
                    scaleX = letterboxZoomAnim.value
                    scaleY = letterboxZoomAnim.value
                    alpha = playerAlpha
                },
            factory = { viewContext ->
                HeroTrailerTextureContainer(viewContext).apply {
                    layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    attachPlayer(exoPlayer)
                    playerContainer = this
                }
            },
            update = { container ->
                playerContainer = container
                if (canPlay) {
                    container.attachPlayer(exoPlayer)
                }
            }
        )
    }
}

private class HeroTrailerTextureContainer(
    context: Context,
) : FrameLayout(context) {
    val textureView = TextureView(context)
    private val textureTransform = Matrix()
    private var videoAspectRatio = 16f / 9f
    private var attachedPlayer: ExoPlayer? = null

    init {
        clipChildren = true
        clipToPadding = true
        isFocusable = false
        addView(
            textureView,
            LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
        textureView.isFocusable = false
        textureView.isClickable = false
    }

    fun attachPlayer(player: ExoPlayer) {
        if (attachedPlayer === player) {
            updateTextureTransform()
            return
        }
        attachedPlayer?.clearVideoTextureView(textureView)
        attachedPlayer = player
        player.setVideoTextureView(textureView)
        updateTextureTransform()
    }

    fun detachPlayer(player: ExoPlayer) {
        if (attachedPlayer === player) {
            player.clearVideoTextureView(textureView)
            attachedPlayer = null
        }
    }

    fun setVideoSize(videoSize: VideoSize) {
        if (videoSize.width <= 0 || videoSize.height <= 0) return
        videoAspectRatio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
        updateTextureTransform()
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        updateTextureTransform()
    }

    private fun updateTextureTransform() {
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        if (viewWidth <= 0f || viewHeight <= 0f || videoAspectRatio <= 0f) return

        val viewAspectRatio = viewWidth / viewHeight
        textureTransform.reset()
        if (viewAspectRatio > videoAspectRatio) {
            val scaleY = viewAspectRatio / videoAspectRatio
            textureTransform.setScale(1f, scaleY, viewWidth / 2f, viewHeight / 2f)
        } else {
            val scaleX = videoAspectRatio / viewAspectRatio
            textureTransform.setScale(scaleX, 1f, viewWidth / 2f, viewHeight / 2f)
        }
        textureView.setTransform(textureTransform)
    }
}
