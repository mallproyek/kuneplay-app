package com.kuneplay.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.request.crossfade
import com.kuneplay.app.app.plugin.PluginRepositoryService
import com.kuneplay.app.core.network.DohDns
import com.kuneplay.app.core.registry.PluginRegistry
import com.kuneplay.app.core.util.AppSessionManager
import com.kuneplay.app.data.preferences.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okio.Path.Companion.toOkioPath
import java.util.concurrent.TimeUnit

class KuneplayApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        val isDebuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (isDebuggable) {
            com.kuneplay.app.core.network.VaultCallTelemetry.enabled = true
            try {
                val filter = android.content.IntentFilter().apply {
                    addAction("com.kuneplay.app.DEBUG_DUMP_CF_SPIKES")
                    addAction("com.kuneplay.app.DEBUG_RESET_CF_SPIKES")
                }
                val receiver = object : android.content.BroadcastReceiver() {
                    override fun onReceive(ctx: Context?, intent: android.content.Intent?) {
                        when (intent?.action) {
                            "com.kuneplay.app.DEBUG_DUMP_CF_SPIKES" ->
                                com.kuneplay.app.core.network.VaultCallTelemetry.dumpSummary(
                                    intent.getStringExtra("label") ?: "manual"
                                )
                            "com.kuneplay.app.DEBUG_RESET_CF_SPIKES" ->
                                com.kuneplay.app.core.network.VaultCallTelemetry.reset(
                                    intent.getStringExtra("label") ?: "manual"
                                )
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    registerReceiver(receiver, filter)
                }
            } catch (_: Throwable) {}
        }
        com.kuneplay.app.data.telemetry.AppCrashReporter.install(this)
        com.kuneplay.app.data.preferences.AppFontManager.restoreSync(this)
        if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
            com.kuneplay.app.data.gifts.OfficialVaultBootstrap.registerIfPresent(this)
        }
        // Lightweight non-blocking reference wiring on main thread
        com.kuneplay.app.core.util.TmdbBridge.initDiskCache(cacheDir)
        com.kuneplay.app.core.util.TmdbMediaExtrasClient.initDiskCache(cacheDir)
        com.kuneplay.app.core.util.TmdbBridge.configureStaticCatalog(com.kuneplay.app.core.BuildConfig.STATIC_CATALOG_BASE_URL)
        com.kuneplay.app.core.js.JsPluginStorage.getInstance(this)
        com.kuneplay.app.core.addons.AddonRepository.getInstance(this)
        com.kuneplay.app.core.p2p.P2pStreamingEngine.initialize(this)
        com.kuneplay.app.core.browser.HeadlessWebResolver.getInstance(this)

        val appScope = CoroutineScope(Dispatchers.IO)

        // Offload blocking SharedPreferences, 50MB OkHttp disk cache creation, DNS prefetch,
        // and companion network callback registration off the cold-start UI thread
        appScope.launch {
            try {
                val prefs = getSharedPreferences("kuneplay_session", Context.MODE_PRIVATE)
                val nextIndex = prefs.getInt("launch_session_index", 0) + 1
                prefs.edit().putInt("launch_session_index", nextIndex).apply()
                AppSessionManager.initialize(nextIndex)
            } catch (_: Exception) {}

            try {
                DohDns.initHttpCache(cacheDir)
                val prefetchHosts = buildList {
                    add("catalog.nuvio.tv")
                    add("v3.sg.media-imdb.com")
                    listOf(
                        com.kuneplay.app.core.BuildConfig.TMDB_PROXY_BASE_URL,
                        com.kuneplay.app.core.BuildConfig.STATIC_CATALOG_BASE_URL
                    ).forEach { raw ->
                        val h = runCatching {
                            if (raw.isBlank()) "" else java.net.URI(raw.trim()).host.orEmpty()
                        }.getOrDefault("")
                        if (h.isNotBlank()) add(h)
                    }
                    add("image.tmdb.org")
                    add("api.themoviedb.org")
                    add("graphql.anilist.co")
                }.distinct().toTypedArray()
                DohDns.DEFAULT.prefetch(*prefetchHosts)
            } catch (_: Exception) {}

            try {
                com.kuneplay.app.core.p2p.P2pSettingsRepository.initialize(this@KuneplayApp)
            } catch (_: Exception) {}

            try {
                com.kuneplay.app.data.tv.TvCompanionManager.getInstance(this@KuneplayApp)
            } catch (_: Exception) {}

            try {
                val crashEnabled = PreferencesRepository.getInstance(this@KuneplayApp).crashReportingEnabled.first()
                com.kuneplay.app.data.telemetry.AppCrashReporter.setEnabledSync(this@KuneplayApp, crashEnabled)
                if (crashEnabled && com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                    com.kuneplay.app.data.telemetry.AppCrashReporter.flushPendingAsync(this@KuneplayApp)
                }
            } catch (_: Exception) {}
        }

        // Critical startup path: initialize plugins & restore active provider immediately
        appScope.launch {
            try {
                com.kuneplay.app.core.js.JsPluginStorage.getInstance(this@KuneplayApp).initialize()
                com.kuneplay.app.core.addons.AddonRepository.getInstance(this@KuneplayApp).initialize()
            } catch (_: Exception) {}

            try {
                val savedProvider = PreferencesRepository.getInstance(this@KuneplayApp).activeProvider.first()
                if (savedProvider.isNotBlank()) {
                    PluginRegistry.Default.setActivePlugin(savedProvider)
                }
            } catch (_: Exception) {}

            try {
                PluginRepositoryService.getInstance(this@KuneplayApp).initializePlugins()
            } catch (_: Exception) {}

            try {
                com.kuneplay.app.core.anyfilm.AnyFilmBackend.initialize(this@KuneplayApp)
            } catch (_: Exception) {}

            try {
                com.kuneplay.app.core.scraper.NativeScrapers.registerAll()
            } catch (_: Exception) {}

            try {
                val prefsRepo = PreferencesRepository.getInstance(this@KuneplayApp)
                val savedProvider = prefsRepo.activeProvider.first()
                if (savedProvider.isNotBlank() && PluginRegistry.Default.getPlugin(savedProvider) != null) {
                    PluginRegistry.Default.setActivePlugin(savedProvider)
                } else {
                    val firstPublic = PluginRepositoryService.getInstance(this@KuneplayApp)
                        .getInstalledPublicPlugins()
                        .firstOrNull { it.isEnabled }
                    if (firstPublic != null) {
                        PluginRegistry.Default.setActivePlugin(firstPublic.name)
                        prefsRepo.setActiveProvider(firstPublic.name)
                    }
                }
            } catch (_: Exception) {}

            // Non-blocking plugin auto-update check after startup settles
            launch {
                delay(6_000L)
                try {
                    val updated = PluginRepositoryService.getInstance(this@KuneplayApp)
                        .checkAndAutoUpdatePlugins(installNewFromRepos = false)
                    if (updated > 0) {
                        android.util.Log.i("KuneplayApp", "Auto-updated $updated provider plugin(s) on launch")
                    }
                } catch (e: Exception) {
                    android.util.Log.w("KuneplayApp", "Startup plugin auto-update error: ${e.message}")
                }
            }
        }

        // Independent preference observers (P2P policy & Debrid) — never block plugin init
        appScope.launch {
            try {
                val prefsRepo = PreferencesRepository.getInstance(this@KuneplayApp)
                launch {
                    prefsRepo.p2pStreamsEnabled.collect { enabled ->
                        com.kuneplay.app.core.p2p.P2pSettingsRepository.setP2pEnabled(enabled)
                    }
                }
                launch {
                    kotlinx.coroutines.flow.combine(
                        prefsRepo.debridEnabled,
                        prefsRepo.activeDebridProvider,
                        prefsRepo.realDebridApiKey,
                        prefsRepo.allDebridApiKey,
                        prefsRepo.torBoxApiKey
                    ) { enabled, provider, rdKey, adKey, tbKey ->
                        if (!enabled) {
                            com.kuneplay.app.core.debrid.DebridManager.getInstance().setActiveProviders(emptyList())
                            return@combine
                        }
                        val pType = com.kuneplay.app.core.debrid.DebridProviderType.fromId(provider)
                        val key = when (pType) {
                            com.kuneplay.app.core.debrid.DebridProviderType.REAL_DEBRID -> rdKey
                            com.kuneplay.app.core.debrid.DebridProviderType.ALL_DEBRID -> adKey
                            com.kuneplay.app.core.debrid.DebridProviderType.TORBOX -> tbKey
                            com.kuneplay.app.core.debrid.DebridProviderType.NONE -> ""
                        }
                        if (pType != com.kuneplay.app.core.debrid.DebridProviderType.NONE && key.isNotBlank()) {
                            com.kuneplay.app.core.debrid.DebridManager.getInstance().setActiveProviders(
                                listOf(com.kuneplay.app.core.debrid.DebridManager.ActiveDebridProvider(pType, true))
                            )
                        } else {
                            com.kuneplay.app.core.debrid.DebridManager.getInstance().setActiveProviders(emptyList())
                        }
                    }.collect { }
                }
            } catch (_: Exception) {}
        }

        // Deferred pre-warm for Discover Sakura/Winter botanical atlas after startup completes
        CoroutineScope(Dispatchers.Default).launch {
            delay(2_500L)
            try {
                com.kuneplay.app.ui.recommender.SeasonalBotanicalAtlas.preloadAsync()
            } catch (_: Exception) {}
        }

        // Deferred smart cache maintenance: runs well after Home catalog & posters finish hydrating
        // so it NEVER competes with startup disk I/O or network fetches.
        appScope.launch {
            delay(20_000L)
            try {
                com.kuneplay.app.data.cache.AppCacheManager.runAutomaticMaintenance(this@KuneplayApp)
            } catch (_: Exception) {}
        }
    }

    private val imageHttpClient by lazy {
        DohDns.sharedBaseClient.newBuilder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .dispatcher(
                okhttp3.Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 20
                }
            )
            .addInterceptor { chain ->
                val orig = chain.request()
                val req = if (orig.header("User-Agent") == null) {
                    orig.newBuilder()
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                        )
                        .build()
                } else {
                    orig
                }
                try {
                    val response = chain.proceed(req)
                    if (!response.isSuccessful && (response.code == 429 || response.code in 500..599)) {
                        response.close()
                        chain.proceed(req)
                    } else {
                        response
                    }
                } catch (e: java.io.IOException) {
                    if (chain.call().isCanceled()) throw e
                    chain.proceed(req)
                }
            }
            .build()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { imageHttpClient }
                    )
                )
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(com.kuneplay.app.data.cache.AppCacheManager.getCoilDiskCacheCapBytes(this))
                    .build()
            }
            .apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    allowHardware(true)
                } else {
                    bitmapConfig(Bitmap.Config.ARGB_8888)
                    allowHardware(false)
                }
            }
            .crossfade(220)
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Coil 3 trims memory proportionally on routine trim events.
        // Only clear the entire bitmap cache under extreme background eviction pressure
        // so browsing between Home, Details, Search, and Library never forces poster reloads.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) {
            runCatching {
                coil3.SingletonImageLoader.get(this).memoryCache?.clear()
            }
        }
    }
}
