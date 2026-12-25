package com.kuneplay.app.ui.splash

import android.net.Uri
import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.kuneplay.app.R

@Composable
fun KuneplaySplash(onIgnitionFinished: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val finish by rememberUpdatedState(onIgnitionFinished)
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(
                Uri.parse("android.resource://${context.packageName}/${R.raw.kuneplay_splash}")
            ))
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        fun done() {
            AppLaunchCoordinator.notifyIgnitionFinished()
            finish()
        }
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) done()
            }
            override fun onPlayerError(error: PlaybackException) = done()
        }
        player.addListener(listener)
        player.prepare()
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    Box(modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                (LayoutInflater.from(ctx).inflate(R.layout.kuneplay_splash_player, null) as PlayerView)
                    .apply { this.player = player }
            }
        )
    }
}
