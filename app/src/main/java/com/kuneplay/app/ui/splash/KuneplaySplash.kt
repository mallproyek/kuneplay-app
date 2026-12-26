package com.kuneplay.app.ui.splash

import android.net.Uri
import android.view.LayoutInflater
import androidx.compose.foundation.background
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.kuneplay.app.R
import com.kuneplay.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.isActive

private const val SPLASH_REVEAL_WINDOW_MS = 350L
private const val HEADER_REVEAL_THRESHOLD = 0.35f
private const val FALLBACK_REVEAL_DURATION_MS = 220f

@Composable
fun KuneplaySplash(
    onIgnitionFinished: () -> Unit,
    modifier: Modifier = Modifier,
    prewarmedPlayer: ExoPlayer? = null
) {
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current
    val finish by rememberUpdatedState(onIgnitionFinished)

    val ownsPlayer = prewarmedPlayer == null
    val player: ExoPlayer? = remember(prewarmedPlayer) {
        prewarmedPlayer ?: runCatching {
            ExoPlayer.Builder(context.applicationContext).build().apply {
                setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
                setMediaItem(
                    MediaItem.fromUri(
                        Uri.parse("android.resource://${context.packageName}/${R.raw.kuneplay_splash}")
                    )
                )
                playWhenReady = false
                prepare()
            }
        }.getOrNull()
    }

    var isReady by remember(player) { mutableStateOf(player?.playbackState == Player.STATE_READY) }
    var isFirstFrameRendered by remember(player) { mutableStateOf(false) }
    var hasPlaybackStarted by remember(player) { mutableStateOf(false) }
    var hasPlaybackEnded by remember(player) { mutableStateOf(false) }
    var hasFinished by remember(player) { mutableStateOf(false) }
    var hasNotifiedHeader by remember(player) { mutableStateOf(false) }
    val revealProgress = remember(player) { mutableFloatStateOf(0f) }

    fun finishImmediately() {
        if (hasFinished) return
        hasFinished = true
        revealProgress.floatValue = 1f
        AppLaunchCoordinator.updateHomeRevealProgress(1f)
        AppLaunchCoordinator.notifyHeaderRevealReady()
        AppLaunchCoordinator.notifyIgnitionFinished()
        finish()
    }

    fun applyRevealProgress(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        revealProgress.floatValue = clamped
        AppLaunchCoordinator.updateHomeRevealProgress(clamped)
        if (!hasNotifiedHeader && clamped >= HEADER_REVEAL_THRESHOLD) {
            hasNotifiedHeader = true
            AppLaunchCoordinator.notifyHeaderRevealReady()
        }
    }

    fun tryStartPlayback() {
        val activePlayer = player ?: return
        if (isReady && isFirstFrameRendered && !hasPlaybackStarted && !hasFinished) {
            hasPlaybackStarted = true
            runCatching {
                activePlayer.playWhenReady = true
                activePlayer.play()
            }.onFailure { finishImmediately() }
        }
    }

    // If ExoPlayer fails to initialize or emulator software decoder stalls before first frame,
    // dismiss the black splash curtain promptly so the app preview renders immediately.
    LaunchedEffect(player) {
        if (player == null) {
            finishImmediately()
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(3_000L)
        if (!isFirstFrameRendered && !hasFinished) {
            finishImmediately()
        }
    }

    DisposableEffect(player) {
        val activePlayer = player
        if (activePlayer == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> {
                            isReady = true
                            tryStartPlayback()
                        }
                        Player.STATE_ENDED -> {
                            if (reduceMotion) {
                                finishImmediately()
                            } else {
                                hasPlaybackEnded = true
                            }
                        }
                    }
                }

                override fun onRenderedFirstFrame() {
                    isFirstFrameRendered = true
                    tryStartPlayback()
                }

                override fun onPlayerError(error: PlaybackException) {
                    finishImmediately()
                }
            }
            activePlayer.addListener(listener)
            runCatching {
                if (activePlayer.playbackState == Player.STATE_IDLE) {
                    activePlayer.prepare()
                } else if (activePlayer.playbackState == Player.STATE_READY) {
                    isReady = true
                    tryStartPlayback()
                } else if (activePlayer.playbackState == Player.STATE_ENDED) {
                    if (reduceMotion) finishImmediately() else hasPlaybackEnded = true
                }
            }.onFailure { finishImmediately() }
            onDispose {
                runCatching { activePlayer.removeListener(listener) }
                if (ownsPlayer) {
                    runCatching { activePlayer.release() }
                }
            }
        }
    }

    // Sync splash tail fade and Home reveal smoothly via AppLaunchCoordinator.
    LaunchedEffect(player, hasPlaybackStarted, hasPlaybackEnded, reduceMotion) {
        val activePlayer = player ?: return@LaunchedEffect
        if (hasFinished) return@LaunchedEffect

        if (hasPlaybackStarted && !hasPlaybackEnded && !reduceMotion) {
            while (isActive && !hasFinished && !hasPlaybackEnded) {
                val duration = activePlayer.duration
                val position = activePlayer.currentPosition
                if (duration != C.TIME_UNSET && duration > 0L) {
                    val remaining = (duration - position).coerceAtLeast(0L)
                    if (remaining <= SPLASH_REVEAL_WINDOW_MS) {
                        val frac = 1f - (remaining.toFloat() / SPLASH_REVEAL_WINDOW_MS.toFloat())
                        applyRevealProgress(maxOf(revealProgress.floatValue, frac))
                    }
                }
                withFrameNanos { }
            }
        }

        if (hasPlaybackEnded && !hasFinished) {
            if (reduceMotion) {
                finishImmediately()
                return@LaunchedEffect
            }
            val startProgress = revealProgress.floatValue
            if (startProgress >= 0.999f) {
                finishImmediately()
                return@LaunchedEffect
            }
            val startNs = System.nanoTime()
            val remainingMs = (FALLBACK_REVEAL_DURATION_MS * (1f - startProgress)).coerceAtLeast(1f)
            while (isActive && !hasFinished) {
                val done = withFrameNanos { frameNs ->
                    val elapsedMs = (frameNs - startNs) / 1_000_000f
                    val t = (elapsedMs / remainingMs).coerceIn(0f, 1f)
                    applyRevealProgress(startProgress + (1f - startProgress) * t)
                    t >= 1f
                }
                if (done) break
            }
            finishImmediately()
        }
    }

    if (player == null || hasFinished) return

    val showVideoFrame = isReady && isFirstFrameRendered

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = if (reduceMotion) 1f else (1f - revealProgress.floatValue)
            }
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.kuneplay_splash_player, null) as PlayerView)
                    .apply {
                        this.player = player
                    }
            },
            update = { view ->
                if (view.player !== player) {
                    view.player = player
                }
            }
        )

        if (!showVideoFrame) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        }
    }
}
