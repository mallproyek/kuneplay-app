package com.kuneplay.app

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.kuneplay.app.core.sync.simkl.SimklClient
import com.kuneplay.app.data.preferences.AppLocaleManager
import com.kuneplay.app.data.preferences.PreferencesRepository
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.compose.material3.MaterialTheme
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.kuneplay.app.core.registry.PluginRegistry
import com.kuneplay.app.ui.navigation.AppNavHost
import com.kuneplay.app.ui.player.PipController
import com.kuneplay.app.ui.splash.KuneplaySplash
import com.kuneplay.app.ui.theme.EuthopiarTheme

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_PIP_PLAY_PAUSE = "com.kuneplay.app.PIP_PLAY_PAUSE"
        const val ACTION_PIP_REWIND = "com.kuneplay.app.PIP_REWIND"
        const val ACTION_PIP_FAST_FORWARD = "com.kuneplay.app.PIP_FAST_FORWARD"

        private var hasShownSplashInProcess: Boolean = false
        private var pendingCredentialCallback: ((Boolean) -> Unit)? = null
        @Volatile
        private var lastHandledOAuthCode: String? = null

        fun launchDeviceCredential(activity: Activity, intent: Intent, onResult: (Boolean) -> Unit) {
            val mainActivity = activity as? MainActivity
            if (mainActivity != null) {
                pendingCredentialCallback = onResult
                mainActivity.deviceCredentialLauncher.launch(intent)
            } else {
                onResult(false)
            }
        }
    }

    private val deviceCredentialLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val isSuccess = result.resultCode == Activity.RESULT_OK
            val cb = pendingCredentialCallback
            pendingCredentialCallback = null
            cb?.invoke(isSuccess)
        }

    private var splashPlayer: ExoPlayer? = null

    private fun prepareSplashPlayerIfNeeded() {
        if (splashPlayer != null) return
        splashPlayer = runCatching {
            ExoPlayer.Builder(applicationContext)
                .build()
                .apply {
                    setAudioAttributes(AudioAttributes.DEFAULT, /* handleAudioFocus = */ false)
                    setMediaItem(
                        MediaItem.fromUri(
                            Uri.parse("android.resource://$packageName/${R.raw.kuneplay_splash}")
                        )
                    )
                    playWhenReady = false
                    prepare()
                }
        }.getOrNull()
    }

    private fun releaseSplashPlayer() {
        runCatching { splashPlayer?.release() }
        splashPlayer = null
    }

    private val requestNotificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // Notification permission granted or dismissed
        }

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_PLAY_PAUSE -> {
                    PipController.onTogglePlayPause?.invoke()
                    val newIsPlaying = PipController.isPlaying()
                    updatePipActions(newIsPlaying)
                }
                ACTION_PIP_REWIND -> {
                    val delta = PipController.seekIntervalMs
                    PipController.onSeekRelative?.invoke(-delta)
                }
                ACTION_PIP_FAST_FORWARD -> {
                    val delta = PipController.seekIntervalMs
                    PipController.onSeekRelative?.invoke(delta)
                }
            }
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocaleManager.wrapAttachBaseContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleDeepLink(intent)
        enableEdgeToEdge()

        val pipSupported = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        PipController.setPipSupported(pipSupported)
        PipController.onRequestPip = { enterPipMode() }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                lifecycleScope.launch {
                    var waitedMs = 0L
                    while (com.kuneplay.app.ui.splash.AppLaunchCoordinator.isIgnitionActive.value && waitedMs < 6_000L) {
                        kotlinx.coroutines.delay(50L)
                        waitedMs += 50L
                    }
                    kotlinx.coroutines.delay(350L)
                    runCatching {
                        requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        }

        // Register PiP action receiver
        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_REWIND)
            addAction(ACTION_PIP_FAST_FORWARD)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(this, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(pipReceiver, filter)
        }

        val isWarmStart = savedInstanceState != null || hasShownSplashInProcess
        if (!isWarmStart) {
            com.kuneplay.app.ui.splash.AppLaunchCoordinator.reset()
            prepareSplashPlayerIfNeeded()
        } else {
            // Guarantees Home/PIN/Onboarding are immediately visible after process-restored starts
            // where savedInstanceState != null skips AppIgnitionSequence.
            hasShownSplashInProcess = true
            com.kuneplay.app.ui.splash.AppLaunchCoordinator.notifyIgnitionFinished()
        }

        // Ordered startup reconciliation: wait until Home hydrates (or max 5s) so startup network &
        // Room bandwidth stay dedicated to Home catalog & posters, then pull cloud tombstones first,
        // followed by Trakt & Simkl sync.
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                PreferencesRepository.getInstance(applicationContext).ensureLiquidGlassDefaultV170()
            } catch (_: Exception) {}
            withTimeoutOrNull(5_000L) {
                com.kuneplay.app.ui.splash.AppLaunchCoordinator.isHomeDataReady.first { it }
            }
            delay(1_500L)
            try {
                com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(applicationContext).syncAll()
            } catch (_: Exception) {}
            try {
                com.kuneplay.app.data.sync.MediaSyncManager.getInstance(applicationContext).syncAll()
            } catch (_: Exception) {}
        }
        setContent {
            val preferencesRepository = remember { PreferencesRepository.getInstance(applicationContext) }
            val selectedLanguageTag by preferencesRepository.appLanguageTag.collectAsState(
                initial = AppLocaleManager.readSavedTagSync(this@MainActivity)
            )
            androidx.compose.runtime.LaunchedEffect(selectedLanguageTag) {
                com.kuneplay.app.core.addons.CatalogMetadataMediator.updateLocaleAndRegion(
                    appLanguageTag = selectedLanguageTag,
                    regionPresets = com.kuneplay.app.core.util.TmdbBridge.activeRegionPresets
                )
            }
            val baseConfig = LocalConfiguration.current
            val (localizedContext, localizedConfig) = remember(selectedLanguageTag, baseConfig) {
                AppLocaleManager.createLocalizedContextWrapper(
                    activityContext = this@MainActivity,
                    tag = selectedLanguageTag,
                    baseConfig = baseConfig,
                )
            }
            val resolvedLocale = remember(selectedLanguageTag, baseConfig) {
                AppLocaleManager.resolveLocale(this@MainActivity, selectedLanguageTag)
            }
            val resolvedLayoutDir = if (AppLocaleManager.isRtlLocale(resolvedLocale)) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }

            CompositionLocalProvider(
                androidx.compose.ui.platform.LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                LocalLayoutDirection provides resolvedLayoutDir,
            ) {
                EuthopiarTheme {
                    var showSplash by rememberSaveable { mutableStateOf(!isWarmStart) }

                    androidx.compose.runtime.LaunchedEffect(showSplash) {
                        if (!showSplash) {
                            hasShownSplashInProcess = true
                            releaseSplashPlayer()
                            com.kuneplay.app.ui.splash.AppLaunchCoordinator.notifyIgnitionFinished()
                        } else {
                            // Safety watchdog prevents any OS/emulator frame stall from holding a black splash curtain.
                            delay(minOf(com.kuneplay.app.ui.splash.AppIgnitionTokens.OpticalHoldSafetyCeilingMs + 2_500L, 4_500L))
                            hasShownSplashInProcess = true
                            releaseSplashPlayer()
                            com.kuneplay.app.ui.splash.AppLaunchCoordinator.notifyIgnitionFinished()
                            showSplash = false
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        AppNavHost(registry = PluginRegistry.Default)

                        if (showSplash) {
                            KuneplaySplash(
                                prewarmedPlayer = splashPlayer,
                                onIgnitionFinished = {
                                    hasShownSplashInProcess = true
                                    releaseSplashPlayer()
                                    showSplash = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        PipController.onRequestPip = { enterPipMode() }
        com.kuneplay.app.data.tv.TvCompanionManager.getInstance(applicationContext).onAppForegrounded()
        lifecycleScope.launch(Dispatchers.IO) {
            if (com.kuneplay.app.ui.splash.AppLaunchCoordinator.isIgnitionActive.value) {
                com.kuneplay.app.ui.splash.AppLaunchCoordinator.isIgnitionActive.first { !it }
                delay(250L)
            }
            com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(applicationContext).syncAll()
        }
    }

    override fun onStop() {
        super.onStop()
        com.kuneplay.app.data.tv.TvCompanionManager.getInstance(applicationContext).onAppBackgrounded()
        com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(applicationContext).flushPendingChangesAsync()
    }

    fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
                try {
                    val params = buildPipParams(PipController.isPlaying())
                    enterPictureInPictureMode(params)
                } catch (e: Exception) {
                    android.util.Log.e("MainActivity", "Failed to enter PiP: ${e.message}", e)
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (PipController.isPlaying()) {
            enterPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PipController.setInPipMode(isInPictureInPictureMode)
        if (isInPictureInPictureMode) {
            updatePipActions(PipController.isPlaying())
        } else if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            PipController.onPipDismissed?.invoke()
        }
    }

    fun updatePipActions(isPlaying: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
                try {
                    setPictureInPictureParams(buildPipParams(isPlaying))
                } catch (e: Exception) {
                    android.util.Log.e("MainActivity", "Failed to update PiP params: ${e.message}", e)
                }
            }
        }
    }

    fun disableAutoPip() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Api31PipHelper.disableAutoPip(this)
        }
    }

    private fun buildPipParams(isPlaying: Boolean): PictureInPictureParams {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            throw UnsupportedOperationException("PiP requires Android 8.0+")
        }

        val actions = mutableListOf<RemoteAction>()

        // 1. Rewind 10s
        val rewindIntent = PendingIntent.getBroadcast(
            this,
            1,
            Intent(ACTION_PIP_REWIND).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        actions.add(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_rew),
                "Rewind",
                "Rewind 10 seconds",
                rewindIntent
            )
        )

        // 2. Play / Pause
        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseTitle = if (isPlaying) "Pause" else "Play"
        val playPauseIntent = PendingIntent.getBroadcast(
            this,
            2,
            Intent(ACTION_PIP_PLAY_PAUSE).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        actions.add(
            RemoteAction(
                Icon.createWithResource(this, playPauseIcon),
                playPauseTitle,
                playPauseTitle,
                playPauseIntent
            )
        )

        // 3. Fast Forward 10s
        val ffIntent = PendingIntent.getBroadcast(
            this,
            3,
            Intent(ACTION_PIP_FAST_FORWARD).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        actions.add(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_media_ff),
                "Fast Forward",
                "Forward 10 seconds",
                ffIntent
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(actions)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Api31PipHelper.configureAutoEnter(builder)
        }

        return builder.build()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        val uri = intent?.data ?: return
        com.kuneplay.app.data.tv.TvPairUriParser.parse(uri.toString())?.let { pairData ->
            intent.data = null
            com.kuneplay.app.data.tv.TvCompanionManager.getInstance(applicationContext)
                .handleIncomingPairUri(pairData)
            return
        }
        val giftOrDonationHosts = setOf("gift", "donate", "support", "supporters")
        val normalizedHost = uri.host?.lowercase(java.util.Locale.ROOT).orEmpty()
        val normalizedPath = uri.path?.lowercase(java.util.Locale.ROOT).orEmpty()
        val isCustomGiftUri = uri.scheme?.equals("kuneplay", ignoreCase = true) == true &&
            normalizedHost in giftOrDonationHosts
        val configuredGiftHost = runCatching {
            val raw = com.kuneplay.app.core.BuildConfig.GIFT_WORKER_BASE_URL.trim()
            if (raw.isBlank()) "" else java.net.URI(raw).host.orEmpty()
        }.getOrDefault("")
        val isGiftOrDonationPath = giftOrDonationHosts.any { segment ->
            normalizedPath == "/$segment" || normalizedPath.startsWith("/$segment/")
        }
        val isWebGiftUri = uri.scheme?.equals("https", ignoreCase = true) == true &&
            configuredGiftHost.isNotBlank() &&
            uri.host.equals(configuredGiftHost, ignoreCase = true) &&
            isGiftOrDonationPath
        val isPasswordResetUri = uri.scheme?.equals("kuneplay", ignoreCase = true) == true &&
            uri.host.equals("auth", ignoreCase = true) &&
            uri.path?.startsWith("/reset-password") == true
        if (isPasswordResetUri) {
            intent.data = null
            // Supabase sends recovery tokens either in URL fragment (#access_token=...) or query params (?token_hash=...).
            val fragmentParams = uri.encodedFragment.orEmpty()
                .split("&")
                .mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) null else {
                        val k = java.net.URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                        val v = java.net.URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                        k to v
                    }
                }
                .toMap()
            val errorDesc = fragmentParams["error_description"] ?: uri.getQueryParameter("error_description")
            if (!errorDesc.isNullOrBlank()) {
                com.kuneplay.app.data.auth.AuthAccessGate.setStatusBanner(
                    "Tautan reset kata sandi tidak valid atau sudah kedaluwarsa. Silakan minta tautan baru."
                )
                return
            }
            val accessToken = fragmentParams["access_token"] ?: uri.getQueryParameter("access_token")
            val refreshToken = fragmentParams["refresh_token"] ?: uri.getQueryParameter("refresh_token")
            val expiresIn = (fragmentParams["expires_in"] ?: uri.getQueryParameter("expires_in"))?.toLongOrNull() ?: 3600L
            val tokenHash = uri.getQueryParameter("token_hash") ?: fragmentParams["token_hash"]
            lifecycleScope.launch(Dispatchers.IO) {
                val res = com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
                    .getInstance(applicationContext)
                    .handleRecoveryDeepLink(
                        accessToken = accessToken,
                        refreshToken = refreshToken,
                        expiresIn = expiresIn,
                        tokenHash = tokenHash
                    )
                if (res.isFailure) {
                    com.kuneplay.app.data.auth.AuthAccessGate.setStatusBanner(
                        res.exceptionOrNull()?.message
                            ?: "Tautan reset kata sandi tidak valid atau sudah kedaluwarsa."
                    )
                }
            }
            return
        }

        if (isCustomGiftUri || isWebGiftUri) {
            intent.data = null
            if (!com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(
                    com.kuneplay.app.data.auth.ProtectedAction.EDIT_SETTINGS
                )
            ) {
                return
            }
            if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                return
            }
            val rawSeg = uri.pathSegments
                ?.lastOrNull { !it.equals("gift", ignoreCase = true) && it.isNotBlank() }
                ?: uri.getQueryParameter("code")
                ?: ""
            val normalizedCode = com.kuneplay.app.core.gifts.CosmeticSanitizer.normalizeGiftCode(rawSeg)
            val gm = com.kuneplay.app.data.gifts.GiftManager.getInstance(applicationContext)
            lifecycleScope.launch(Dispatchers.IO) {
                if (normalizedCode.isNotBlank()) {
                    gm.stashPendingGiftCode(normalizedCode)
                    val syncMgr = com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(applicationContext)
                    val uid = syncMgr.sessionFlow.value?.userId
                    if (!uid.isNullOrBlank()) {
                        gm.redeemCodeOrStash(syncMgr.giftClient, normalizedCode, uid)
                    }
                }
                gm.requestOpenGiftBox(normalizedCode.ifBlank { null })
            }
            return
        }
        if (uri.scheme?.equals("kuneplay", ignoreCase = true) == true &&
            uri.host.equals("auth", ignoreCase = true) &&
            uri.path?.startsWith("/simkl") == true
        ) {
            if (!com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(
                    com.kuneplay.app.data.auth.ProtectedAction.EDIT_SETTINGS
                )
            ) {
                intent.data = null
                return
            }
            val code = uri.getQueryParameter("code")
            if (!code.isNullOrBlank() && lastHandledOAuthCode != "simkl:$code") {
                lastHandledOAuthCode = "simkl:$code"
                intent.data = null
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        val prefs = PreferencesRepository.getInstance(applicationContext)
                        val syncVerifier = applicationContext.getSharedPreferences("simkl_auth_prefs", Context.MODE_PRIVATE)
                            .getString("pending_code_verifier", null)
                        val storedVerifier = prefs.simklCodeVerifier.firstOrNull()?.ifBlank { null }
                        val verifier = syncVerifier ?: storedVerifier ?: SimklClient.getInstance().pendingCodeVerifier
                        val result = SimklClient.getInstance().exchangeCodeForToken(code, codeVerifier = verifier)
                        result.fold(
                            onSuccess = { tokenResp ->
                                if (tokenResp.accessToken.isNotBlank()) {
                                    prefs.setSimklAuth(tokenResp.accessToken)
                                    prefs.setSimklScrobbleEnabled(true)
                                    prefs.clearSimklCodeVerifier()
                                    applicationContext.getSharedPreferences("simkl_auth_prefs", Context.MODE_PRIVATE).edit().clear().commit()
                                    com.kuneplay.app.data.sync.MediaSyncManager.getInstance(applicationContext).syncSimklNow()
                                }
                            },
                            onFailure = { err ->
                                android.util.Log.e("MainActivity", "Simkl token exchange failed: ${err.message}", err)
                            }
                        )
                    } catch (e: Exception) {
                        android.util.Log.e("MainActivity", "Simkl OAuth error: ${e.message}", e)
                    }
                }
            }
        }

        val isTrakt = (uri.scheme?.equals("kuneplay", ignoreCase = true) == true &&
            uri.host.equals("auth", ignoreCase = true) &&
            uri.path?.startsWith("/trakt") == true) ||
            (uri.scheme?.equals("http", ignoreCase = true) == true &&
            uri.host?.equals("localhost", ignoreCase = true) == true)

        if (isTrakt) {
            if (!com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(
                    com.kuneplay.app.data.auth.ProtectedAction.EDIT_SETTINGS
                )
            ) {
                intent.data = null
                return
            }
            val oauthError = uri.getQueryParameter("error")
            if (!oauthError.isNullOrBlank()) {
                val errorDesc = uri.getQueryParameter("error_description")
                android.util.Log.w("MainActivity", "Trakt OAuth returned error: $oauthError ($errorDesc)")
                intent.data = null
                return
            }
            val code = uri.getQueryParameter("code")
            if (!code.isNullOrBlank() && lastHandledOAuthCode != "trakt:$code") {
                lastHandledOAuthCode = "trakt:$code"
                intent.data = null
                lifecycleScope.launch(Dispatchers.IO) {
                    try {
                        val prefs = PreferencesRepository.getInstance(applicationContext)
                        val syncVerifier = applicationContext.getSharedPreferences("trakt_auth_prefs", Context.MODE_PRIVATE)
                            .getString("pending_code_verifier", null)
                        val storedVerifier = prefs.traktCodeVerifier.firstOrNull()?.ifBlank { null }
                        val verifier = syncVerifier ?: storedVerifier ?: com.kuneplay.app.core.sync.trakt.TraktClient.getInstance().pendingCodeVerifier
                        val result = com.kuneplay.app.core.sync.trakt.TraktClient.getInstance().exchangeCodeForToken(code, codeVerifier = verifier)
                        result.fold(
                            onSuccess = { tokenResp ->
                                if (tokenResp.accessToken.isNotBlank()) {
                                    val profile = com.kuneplay.app.core.sync.trakt.TraktClient.getInstance().getUserProfile(tokenResp.accessToken).getOrNull()
                                    val username = profile?.username?.ifBlank { "Trakt User" } ?: "Trakt User"
                                    prefs.setTraktAuth(tokenResp.accessToken, tokenResp.refreshToken, username)
                                    prefs.setTraktScrobbleEnabled(true)
                                    prefs.clearTraktCodeVerifier()
                                    applicationContext.getSharedPreferences("trakt_auth_prefs", Context.MODE_PRIVATE).edit().clear().commit()
                                    com.kuneplay.app.data.sync.MediaSyncManager.getInstance(applicationContext).syncTraktNow()
                                }
                            },
                            onFailure = { err ->
                                android.util.Log.e("MainActivity", "Trakt token exchange failed: ${err.message}", err)
                            }
                        )
                    } catch (e: Exception) {
                        android.util.Log.e("MainActivity", "Trakt OAuth error: ${e.message}", e)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        releaseSplashPlayer()
        super.onDestroy()
        try {
            unregisterReceiver(pipReceiver)
        } catch (_: Exception) {}
        PipController.onRequestPip = null
        PipController.clearCallbacks()
    }
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private object Api31PipHelper {
    fun disableAutoPip(activity: Activity) {
        runCatching {
            activity.setPictureInPictureParams(
                PictureInPictureParams.Builder()
                    .setAutoEnterEnabled(false)
                    .build()
            )
        }
    }

    fun configureAutoEnter(builder: PictureInPictureParams.Builder) {
        builder.setAutoEnterEnabled(true)
        builder.setSeamlessResizeEnabled(true)
    }
}
