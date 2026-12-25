package com.kuneplay.app.data.tv

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.annotation.RequiresApi
import com.kuneplay.app.core.addons.AddonRepository
import com.kuneplay.app.data.preferences.PreferencesRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class TvCompanionManager private constructor(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val nsdLock = Any()
    private val nsdManager: NsdManager? =
        runCatching { context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager }.getOrNull()
    private val wifiManager: WifiManager? =
        runCatching { context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager }.getOrNull()
    private val connectivityManager: ConnectivityManager? =
        runCatching { context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager }.getOrNull()

    private var activeDiscoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val nsdResolveChannel = Channel<NsdServiceInfo>(capacity = Channel.UNLIMITED)
    private var nsdResolveWorkerJob: Job? = null
    private val api34Callbacks = CopyOnWriteArrayList<Any>()
    private val nsdCallbackExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "euthopiar-nsd-callback").apply { isDaemon = true }
    }

    private var discoveryTimeoutJob: Job? = null
    private var udpDiscoveryJob: Job? = null
    private var savedHostProbeJob: Job? = null

    private var activeWebSocket: WebSocket? = null
    private val socketGeneration = AtomicLong(0L)
    private var activeToken: String? = null
    private var reconnectJob: Job? = null
    private var silentConnectJob: Job? = null
    private val reconnectMutex = Mutex()
    private val manualDisconnect = AtomicBoolean(false)

    @Volatile
    private var isAppInForeground: Boolean = true

    private val _connectionState = MutableStateFlow(TvConnectionState.DISCONNECTED)
    val connectionState: StateFlow<TvConnectionState> = _connectionState.asStateFlow()

    private val _discoveredTvs = MutableStateFlow<List<TvDevice>>(emptyList())
    val discoveredTvs: StateFlow<List<TvDevice>> = _discoveredTvs.asStateFlow()

    private val _connectedTv = MutableStateFlow<TvDevice?>(null)
    val connectedTv: StateFlow<TvDevice?> = _connectedTv.asStateFlow()

    private val _savedTv = MutableStateFlow<TvDevice?>(null)
    val savedTv: StateFlow<TvDevice?> = _savedTv.asStateFlow()

    private val _nowPlaying = MutableStateFlow<TvNowPlayingState?>(null)
    val nowPlaying: StateFlow<TvNowPlayingState?> = _nowPlaying.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _remoteMode = MutableStateFlow(loadSavedRemoteMode())
    val remoteMode: StateFlow<TvRemoteMode> = _remoteMode.asStateFlow()

    private val _pairEvents = MutableSharedFlow<TvPairEvent>(extraBufferCapacity = 4)
    val pairEvents: SharedFlow<TvPairEvent> = _pairEvents.asSharedFlow()

    private var wifiNetworkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        loadSavedTv()
        registerWifiNetworkCallback()
        if (_savedTv.value != null && !manualDisconnect.get()) {
            ensureConnectedSilently()
        }
    }

    fun isManuallyDisconnected(): Boolean = manualDisconnect.get()

    fun setRemoteMode(mode: TvRemoteMode) {
        _remoteMode.value = mode
        prefs.edit().putString(KEY_REMOTE_MODE, mode.name).apply()
    }

    private fun loadSavedRemoteMode(): TvRemoteMode {
        val raw = prefs.getString(KEY_REMOTE_MODE, TvRemoteMode.DPAD.name)
        return runCatching { TvRemoteMode.valueOf(raw ?: TvRemoteMode.DPAD.name) }
            .getOrDefault(TvRemoteMode.DPAD)
    }

    private fun loadSavedTv() {
        val host = prefs.getString(KEY_TV_HOST, null)?.takeIf { it.isNotBlank() } ?: return
        val token = prefs.getString(KEY_TV_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return
        val tvId = prefs.getString(KEY_TV_ID, null)?.takeIf { it.isNotBlank() } ?: host
        val tvName = prefs.getString(KEY_TV_NAME, null)?.takeIf { it.isNotBlank() } ?: "Kuneplay TV ($host)"
        val port = prefs.getInt(KEY_TV_PORT, TvCompanionProtocol.DEFAULT_PORT)
        val wasManualDisconnect = prefs.getBoolean(KEY_MANUAL_DISCONNECTED, false)

        activeToken = token
        manualDisconnect.set(wasManualDisconnect)
        _savedTv.value = TvDevice(
            id = tvId,
            name = tvName,
            host = host,
            port = port,
            isPaired = true
        )
    }

    private fun savePairedTv(device: TvDevice, token: String, markConnected: Boolean = true) {
        prefs.edit()
            .putString(KEY_TV_ID, device.id)
            .putString(KEY_TV_NAME, device.name)
            .putString(KEY_TV_HOST, device.host)
            .putInt(KEY_TV_PORT, device.port)
            .putString(KEY_TV_TOKEN, token)
            .putBoolean(KEY_MANUAL_DISCONNECTED, !markConnected)
            .apply()
        activeToken = token
        _savedTv.value = device.copy(isPaired = true)
    }

    private fun clearSavedTv() {
        prefs.edit()
            .remove(KEY_TV_ID)
            .remove(KEY_TV_NAME)
            .remove(KEY_TV_HOST)
            .remove(KEY_TV_PORT)
            .remove(KEY_TV_TOKEN)
            .remove(KEY_MANUAL_DISCONNECTED)
            .apply()
        activeToken = null
        _savedTv.value = null
    }

    private fun registerWifiNetworkCallback() {
        val cm = connectivityManager ?: return
        runCatching {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (
                        TvCompanionStateHelper.shouldAllowAutoConnect(
                            hasSavedTv = _savedTv.value != null,
                            manualDisconnected = manualDisconnect.get(),
                            isAppInForeground = isAppInForeground
                        ) && _connectionState.value != TvConnectionState.CONNECTED
                    ) {
                        ensureConnectedSilently()
                    }
                }

                override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                    if (
                        TvCompanionStateHelper.shouldAllowAutoConnect(
                            hasSavedTv = _savedTv.value != null,
                            manualDisconnected = manualDisconnect.get(),
                            isAppInForeground = isAppInForeground
                        ) && _connectionState.value != TvConnectionState.CONNECTED
                    ) {
                        ensureConnectedSilently()
                    }
                }

                override fun onLost(network: Network) {
                    if (_savedTv.value != null && !manualDisconnect.get() && _connectionState.value == TvConnectionState.CONNECTED) {
                        _connectedTv.value = null
                        _nowPlaying.value = null
                        _connectionState.value = TvConnectionState.RECONNECTING
                    }
                }
            }
            wifiNetworkCallback = cb
            cm.registerNetworkCallback(request, cb)
        }
    }

    fun onAppForegrounded() {
        isAppInForeground = true
        val tv = _savedTv.value ?: return
        val token = activeToken?.takeIf { it.isNotBlank() } ?: return
        if (!TvCompanionStateHelper.shouldAllowAutoConnect(true, manualDisconnect.get(), isAppInForeground)) return
        if (_connectionState.value != TvConnectionState.CONNECTED) {
            ensureConnectedSilently()
        } else {
            // Confirm socket liveness quietly; if stale, reconnect immediately
            val ws = activeWebSocket
            if (ws == null) {
                openWebSocket(tv, token)
            }
        }
    }

    fun onAppBackgrounded() {
        isAppInForeground = false
        reconnectJob?.cancel()
        reconnectJob = null
        silentConnectJob?.cancel()
        silentConnectJob = null
        stopDiscovery()
    }

    fun handleIncomingPairUri(data: TvPairUriData) {
        scope.launch {
            val endpoint = "${data.host}:${data.port}"
            val res = pairWithTv(endpoint, data.pin)
            res.fold(
                onSuccess = { tv ->
                    val finalTv = if (!data.tvName.isNullOrBlank() && tv.name == "Kuneplay TV") {
                        tv.copy(name = data.tvName)
                    } else {
                        tv
                    }
                    _pairEvents.tryEmit(TvPairEvent.Paired(finalTv, autoPairedViaQr = true))
                },
                onFailure = { err ->
                    _pairEvents.tryEmit(
                        TvPairEvent.Failed(
                            message = err.message ?: "QR pairing failed",
                            hostPort = endpoint
                        )
                    )
                }
            )
        }
    }

    private fun ensureConnectedSilently() {
        val tv = _savedTv.value ?: return
        val token = activeToken ?: return
        if (manualDisconnect.get()) return
        if (_connectionState.value == TvConnectionState.CONNECTED && _connectedTv.value != null) return

        silentConnectJob?.cancel()
        silentConnectJob = scope.launch {
            reconnectMutex.withLock {
                if (manualDisconnect.get() || activeToken != token) return@withLock
                if (_connectionState.value == TvConnectionState.CONNECTED && _connectedTv.value != null) return@withLock

                if (_connectionState.value == TvConnectionState.DISCONNECTED || _connectionState.value == TvConnectionState.ERROR) {
                    _connectionState.value = TvConnectionState.RECONNECTING
                }

                val reachable = checkTvEndpointAndHealIfNeeded(tv, token)
                if (reachable != null && !manualDisconnect.get() && activeToken == token) {
                    openWebSocket(reachable, token, attempt = 0)
                } else if (isAppInForeground && !manualDisconnect.get() && activeToken == token) {
                    scheduleReconnectLoop(tv, token, attempt = 0)
                }
            }
        }
    }

    private suspend fun checkTvEndpointAndHealIfNeeded(tv: TvDevice, token: String): TvDevice? {
        when (val probe = pingEndpoint(tv.host, tv.port, token)) {
            is EndpointProbeResult.Reachable -> {
                _lastError.value = null
                return tv
            }
            is EndpointProbeResult.Unauthorized -> {
                clearSavedTv()
                _connectedTv.value = null
                _nowPlaying.value = null
                _connectionState.value = TvConnectionState.ERROR
                _lastError.value = "TV pairing expired — enter the PIN from your TV again"
                return null
            }
            is EndpointProbeResult.Unreachable -> {
                // Attempt quick UDP LAN scan to heal DHCP IP drift on same TV ID/name
                probeUdpLanTvsOnce(probeBurstCount = 2, waitMsPerBurst = 900L)
                val updated = _savedTv.value
                if (updated != null && (updated.host != tv.host || updated.port != tv.port)) {
                    if (pingEndpoint(updated.host, updated.port, token) is EndpointProbeResult.Reachable) {
                        _lastError.value = null
                        return updated
                    }
                }
                return null
            }
        }
    }

    private sealed interface EndpointProbeResult {
        data object Reachable : EndpointProbeResult
        data object Unauthorized : EndpointProbeResult
        data object Unreachable : EndpointProbeResult
    }

    private fun pingEndpoint(host: String, port: Int, token: String): EndpointProbeResult {
        return try {
            val req = Request.Builder()
                .url("http://$host:$port/api/v1/ping")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                when {
                    resp.code == 401 || resp.code == 403 -> EndpointProbeResult.Unauthorized
                    resp.isSuccessful -> EndpointProbeResult.Reachable
                    else -> EndpointProbeResult.Unreachable
                }
            }
        } catch (_: Exception) {
            EndpointProbeResult.Unreachable
        }
    }

    fun refreshDiscovery() {
        startDiscoveryInternal(durationMs = 8_000L, udpBursts = 3)
    }

    fun startContinuousDiscovery() {
        startDiscoveryInternal(durationMs = 30_000L, udpBursts = 4)
    }

    private fun startDiscoveryInternal(durationMs: Long, udpBursts: Int) {
        stopDiscovery()
        _isDiscovering.value = true

        acquireMulticastLock()
        startNsdWorkerIfNeeded()
        startNsdDiscovery()

        savedHostProbeJob = scope.launch {
            probeSavedHostDirect()
        }

        udpDiscoveryJob = scope.launch {
            probeUdpLanTvsOnce(probeBurstCount = udpBursts, waitMsPerBurst = 1_100L)
        }

        discoveryTimeoutJob = scope.launch {
            delay(durationMs)
            stopDiscovery()
        }
    }

    private fun acquireMulticastLock() {
        runCatching {
            val lock = wifiManager?.createMulticastLock("kuneplay_tv_discovery_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
        multicastLock = null
    }

    private fun startNsdWorkerIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        if (nsdResolveWorkerJob?.isActive == true) return
        nsdResolveWorkerJob = scope.launch {
            for (serviceInfo in nsdResolveChannel) {
                val mgr = nsdManager ?: continue
                withTimeoutOrNull(2_500L) {
                    resolveLegacyNsdServiceSequentially(mgr, serviceInfo)
                }
            }
        }
    }

    private fun startNsdDiscovery() {
        val manager = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                // Keep UDP discovery running even if NSD fails to start
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit

            override fun onDiscoveryStarted(serviceType: String?) {
                _isDiscovering.value = true
            }

            override fun onDiscoveryStopped(serviceType: String?) = Unit

            override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                val info = serviceInfo ?: return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    registerApi34ServiceCallback(manager, info)
                } else {
                    nsdResolveChannel.trySend(info)
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo?) {
                val lostName = serviceInfo?.serviceName ?: return
                val active = _connectedTv.value
                _discoveredTvs.value = _discoveredTvs.value.filterNot {
                    (it.id == lostName || it.name == lostName) && active?.id != it.id
                }
            }
        }

        synchronized(nsdLock) {
            activeDiscoveryListener = listener
            runCatching {
                manager.discoverServices(
                    TvCompanionProtocol.MDNS_SERVICE_TYPE,
                    NsdManager.PROTOCOL_DNS_SD,
                    listener
                )
            }.onFailure {
                activeDiscoveryListener = null
            }
        }
    }

    private fun registerApi34ServiceCallback(manager: NsdManager, info: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val cb = Api34NsdResolver.register(
            manager = manager,
            info = info,
            executor = nsdCallbackExecutor,
            onResolved = { serviceInfo, host -> handleResolvedNsdService(serviceInfo, host) }
        )
        if (cb != null) {
            api34Callbacks.add(cb)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveLegacyNsdServiceSequentially(manager: NsdManager, info: NsdServiceInfo) {
        val gate = CompletableDeferred<Unit>()
        val dispatched = runCatching {
            manager.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) {
                    gate.complete(Unit)
                }

                override fun onServiceResolved(resolved: NsdServiceInfo?) {
                    val service = resolved ?: run {
                        gate.complete(Unit)
                        return
                    }
                    val host = TvDiscoveryHelper.selectPreferredHostAddress(listOfNotNull(service.host))
                    if (host != null) {
                        handleResolvedNsdService(service, host)
                    }
                    gate.complete(Unit)
                }
            })
        }
        if (dispatched.isFailure) {
            gate.complete(Unit)
        }
        gate.await()
    }

    private fun handleResolvedNsdService(service: NsdServiceInfo, host: String) {
        val port = service.port.takeIf { it in 1..65535 } ?: TvCompanionProtocol.DEFAULT_PORT
        val attrs = runCatching { service.attributes }.getOrNull().orEmpty()
        val attrName = attrs["tv_name"]?.toString(Charsets.UTF_8)?.takeIf { it.isNotBlank() }
        val attrId = attrs["tv_id"]?.toString(Charsets.UTF_8)?.takeIf { it.isNotBlank() }
        val attrVersion = attrs["v"]?.toString(Charsets.UTF_8)?.takeIf { it.isNotBlank() }

        val tvId = attrId ?: "$host:$port"
        val tvName = attrName ?: service.serviceName?.takeIf { it.isNotBlank() } ?: "Kuneplay TV"
        upsertDiscoveredTv(
            TvDevice(
                id = tvId,
                name = tvName,
                host = host,
                port = port,
                appVersion = attrVersion,
                isPaired = false,
                lastSeenMs = System.currentTimeMillis()
            )
        )
    }

    private suspend fun probeUdpLanTvsOnce(probeBurstCount: Int, waitMsPerBurst: Long) {
        val probePayload = json.encodeToString(
            TvUdpProbePacket(
                magic = TvCompanionProtocol.UDP_DISCOVER_MAGIC,
                nonce = UUID.randomUUID().toString().take(8)
            )
        ).toByteArray(Charsets.UTF_8)

        val broadcastTargets = TvDiscoveryHelper.collectBroadcastTargets()
        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket().apply {
                broadcast = true
                reuseAddress = true
                soTimeout = 350
            }
            for (burst in 0 until probeBurstCount) {
                if (!scope.isActive) break
                for (target in broadcastTargets) {
                    runCatching {
                        socket.send(DatagramPacket(probePayload, probePayload.size, target, TvCompanionProtocol.UDP_DISCOVERY_PORT))
                    }
                }
                val listenUntil = System.currentTimeMillis() + waitMsPerBurst
                val recvBuf = ByteArray(1024)
                while (System.currentTimeMillis() < listenUntil && scope.isActive) {
                    val packet = DatagramPacket(recvBuf, recvBuf.size)
                    val received = runCatching {
                        socket.receive(packet)
                        true
                    }.getOrDefault(false)
                    if (!received) continue
                    val senderIp = packet.address?.let { addr ->
                        TvDiscoveryHelper.selectPreferredHostAddress(listOf(addr))
                    } ?: continue
                    val rawText = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val reply = runCatching { json.decodeFromString<TvUdpReplyPacket>(rawText) }.getOrNull() ?: continue
                    if (reply.magic != TvCompanionProtocol.UDP_ANNOUNCE_MAGIC) continue
                    val port = reply.port.takeIf { it in 1..65535 } ?: TvCompanionProtocol.DEFAULT_PORT
                    upsertDiscoveredTv(
                        TvDevice(
                            id = reply.tvId.ifBlank { "$senderIp:$port" },
                            name = reply.tvName.ifBlank { "Kuneplay TV" },
                            host = senderIp,
                            port = port,
                            appVersion = reply.version,
                            isPaired = false,
                            lastSeenMs = System.currentTimeMillis()
                        )
                    )
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun probeSavedHostDirect() {
        val saved = _savedTv.value ?: return
        runCatching {
            val infoReq = Request.Builder()
                .url("http://${saved.host}:${saved.port}/api/v1/info")
                .get()
                .build()
            httpClient.newCall(infoReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val info = runCatching { json.decodeFromString<TvInfoResponse>(body) }.getOrNull()
                    if (info != null && info.ok) {
                        upsertDiscoveredTv(
                            TvDevice(
                                id = info.tvId.ifBlank { saved.id },
                                name = info.tvName.ifBlank { saved.name },
                                host = saved.host,
                                port = info.port.takeIf { it in 1..65535 } ?: saved.port,
                                appVersion = info.appVersion,
                                isPaired = true,
                                lastSeenMs = System.currentTimeMillis()
                            )
                        )
                        return
                    }
                }
            }
        }
        val token = activeToken ?: return
        if (pingEndpoint(saved.host, saved.port, token) is EndpointProbeResult.Reachable) {
            upsertDiscoveredTv(saved.copy(isPaired = true, lastSeenMs = System.currentTimeMillis()))
        }
    }

    private fun upsertDiscoveredTv(device: TvDevice) {
        val reconciled = TvCompanionStateHelper.reconcileDiscoveredDeviceWithSaved(
            discovered = device,
            saved = _savedTv.value
        )
        val updatedSaved = reconciled.updatedSavedTv
        if (updatedSaved != null && !manualDisconnect.get()) {
            activeToken?.let { token ->
                val hostChanged = updatedSaved.host != _savedTv.value?.host || updatedSaved.port != _savedTv.value?.port
                savePairedTv(updatedSaved, token, markConnected = true)
                if (hostChanged && _connectionState.value != TvConnectionState.CONNECTED) {
                    openWebSocket(updatedSaved, token, attempt = 0)
                }
            }
        }

        val current = _discoveredTvs.value.toMutableList()
        val idx = current.indexOfFirst {
            it.id == reconciled.device.id || (it.host == reconciled.device.host && it.port == reconciled.device.port)
        }
        if (idx >= 0) {
            current[idx] = reconciled.device
        } else {
            current.add(reconciled.device)
        }
        _discoveredTvs.value = current
    }

    fun stopDiscovery() {
        discoveryTimeoutJob?.cancel()
        discoveryTimeoutJob = null
        udpDiscoveryJob?.cancel()
        udpDiscoveryJob = null
        savedHostProbeJob?.cancel()
        savedHostProbeJob = null

        val manager = nsdManager
        if (manager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Api34NsdResolver.unregisterAll(manager, api34Callbacks)
            api34Callbacks.clear()
        }
        synchronized(nsdLock) {
            val listener = activeDiscoveryListener
            activeDiscoveryListener = null
            if (manager != null && listener != null) {
                runCatching { manager.stopServiceDiscovery(listener) }
            }
        }
        releaseMulticastLock()
        _isDiscovering.value = false
    }

    suspend fun pairWithTv(hostInput: String, pin: String): Result<TvDevice> = withContext(Dispatchers.IO) {
        val parsedEndpoint = TvEndpointParser.parseHostPort(hostInput)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid TV IP or hostname"))
        val cleanPin = pin.trim().filter { !it.isWhitespace() }
        if (cleanPin.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter the pairing PIN shown on your TV"))
        }

        val (host, port) = parsedEndpoint
        _connectionState.value = TvConnectionState.CONNECTING
        _lastError.value = null

        try {
            val deviceModel = listOfNotNull(Build.MANUFACTURER, Build.MODEL)
                .joinToString(" ")
                .ifBlank { "Android Phone" }
            val pairReq = TvPairRequest(
                pin = cleanPin,
                deviceName = deviceModel,
                protocolVersion = TvCompanionProtocol.PROTOCOL_VERSION
            )
            val request = Request.Builder()
                .url("http://$host:$port/api/v1/pair")
                .header("Content-Type", "application/json")
                .post(json.encodeToString(pairReq).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val parsedErr = runCatching { json.decodeFromString<TvPairResponse>(raw).error }.getOrNull()
                    val msg = parsedErr ?: "TV pairing failed (HTTP ${resp.code})"
                    _connectionState.value = TvConnectionState.ERROR
                    _lastError.value = msg
                    return@withContext Result.failure(IOException(msg))
                }

                val pairResp = json.decodeFromString<TvPairResponse>(raw)
                if (!pairResp.ok || pairResp.token.isBlank()) {
                    val msg = pairResp.error ?: "Invalid pairing PIN"
                    _connectionState.value = TvConnectionState.ERROR
                    _lastError.value = msg
                    return@withContext Result.failure(IOException(msg))
                }

                val tvDevice = TvDevice(
                    id = pairResp.tvId.ifBlank { "$host:$port" },
                    name = pairResp.tvName.ifBlank { "Kuneplay TV" },
                    host = host,
                    port = port,
                    isPaired = true,
                    lastSeenMs = System.currentTimeMillis()
                )
                manualDisconnect.set(false)
                savePairedTv(tvDevice, pairResp.token, markConnected = true)
                _discoveredTvs.value = _discoveredTvs.value.map {
                    if (it.id == tvDevice.id || (it.host == host && it.port == port)) {
                        it.copy(isPaired = true, name = tvDevice.name)
                    } else it
                }
                openWebSocket(tvDevice, pairResp.token, attempt = 0)
                Result.success(tvDevice)
            }
        } catch (e: Exception) {
            val msg = e.message ?: "Unable to connect to TV at $host:$port"
            _connectionState.value = TvConnectionState.ERROR
            _lastError.value = msg
            Result.failure(IOException(msg, e))
        }
    }

    suspend fun reconnectSavedTv(): Result<TvDevice> = withContext(Dispatchers.IO) {
        val tv = _savedTv.value
            ?: return@withContext Result.failure(IllegalStateException("No previously paired TV found"))
        val token = activeToken
            ?: return@withContext Result.failure(IllegalStateException("Saved pairing token missing — please re-pair"))

        manualDisconnect.set(false)
        savePairedTv(tv, token, markConnected = true)
        val attemptGen = socketGeneration.get()
        _connectionState.value = TvConnectionState.CONNECTING
        _lastError.value = null

        val reachable = checkTvEndpointAndHealIfNeeded(tv, token)
        if (manualDisconnect.get() || activeToken != token || socketGeneration.get() != attemptGen) {
            return@withContext Result.failure(IOException("Disconnected"))
        }
        if (reachable != null) {
            openWebSocket(reachable, token, attempt = 0)
            Result.success(reachable)
        } else {
            val msg = _lastError.value ?: "Could not reach ${tv.name} on Wi-Fi"
            if (_savedTv.value != null) {
                _connectionState.value = TvConnectionState.RECONNECTING
                scheduleReconnectLoop(tv, token, attempt = 0)
            } else {
                _connectionState.value = TvConnectionState.ERROR
            }
            Result.failure(IOException(msg))
        }
    }

    private fun openWebSocket(device: TvDevice, token: String, attempt: Int = 0) {
        if (manualDisconnect.get() || activeToken != token) return
        reconnectJob?.cancel()
        val myGen = socketGeneration.incrementAndGet()
        val previousSocket = activeWebSocket
        activeWebSocket = null
        runCatching { previousSocket?.close(1000, "Replacing connection") }

        val encodedToken = URLEncoder.encode(token, "UTF-8")
        val wsReq = Request.Builder()
            .url("ws://${device.host}:${device.port}/ws?token=$encodedToken")
            .build()

        if (_connectionState.value != TvConnectionState.CONNECTED) {
            _connectionState.value = if (attempt > 0) TvConnectionState.RECONNECTING else TvConnectionState.CONNECTING
        }

        val createdSocket = httpClient.newWebSocket(wsReq, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (socketGeneration.get() != myGen) {
                    runCatching { webSocket.close(1000, "Stale socket") }
                    return
                }
                _connectedTv.value = device.copy(isPaired = true, lastSeenMs = System.currentTimeMillis())
                _connectionState.value = TvConnectionState.CONNECTED
                _lastError.value = null
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (socketGeneration.get() != myGen) return
                val env = runCatching { json.decodeFromString<TvWsEnvelope>(text) }.getOrNull() ?: return
                if (env.type == "status_update" && env.status != null) {
                    _nowPlaying.value = env.status
                } else if (!env.error.isNullOrBlank()) {
                    _lastError.value = env.error
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (socketGeneration.get() != myGen) return
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (socketGeneration.get() != myGen) return
                handleSocketClosed(myGen, device, token, attempt, errorMsg = null)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (socketGeneration.get() != myGen) return
                val code = response?.code
                if (code == 401 || code == 403) {
                    clearSavedTv()
                    _connectedTv.value = null
                    _nowPlaying.value = null
                    _connectionState.value = TvConnectionState.ERROR
                    _lastError.value = "TV pairing expired — re-enter PIN to pair again"
                    return
                }
                handleSocketClosed(myGen, device, token, attempt, errorMsg = t.message)
            }
        })
        if (socketGeneration.get() == myGen) {
            activeWebSocket = createdSocket
        } else {
            runCatching { createdSocket.close(1000, "Superseded socket") }
        }
    }

    private fun handleSocketClosed(
        gen: Long,
        device: TvDevice,
        token: String,
        attempt: Int,
        errorMsg: String?
    ) {
        if (socketGeneration.get() != gen) return
        if (manualDisconnect.get() || activeToken != token) {
            _connectedTv.value = null
            _nowPlaying.value = null
            _connectionState.value = TvConnectionState.DISCONNECTED
            return
        }

        _connectedTv.value = null
        _nowPlaying.value = null
        _connectionState.value = TvConnectionState.RECONNECTING
        if (isAppInForeground) {
            scheduleReconnectLoop(device, token, attempt)
        }
    }

    private fun scheduleReconnectLoop(device: TvDevice, token: String, attempt: Int) {
        val backoffMs = TvCompanionStateHelper.reconnectDelayMs(attempt)
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(backoffMs)
            if (!isActive || !isAppInForeground || manualDisconnect.get() || activeToken != token) {
                return@launch
            }
            // On attempt 2 and every 4th retry, probe UDP LAN in case TV changed DHCP IP
            val targetDevice = if (attempt == 2 || (attempt > 2 && attempt % 4 == 0)) {
                probeUdpLanTvsOnce(probeBurstCount = 2, waitMsPerBurst = 900L)
                _savedTv.value ?: device
            } else {
                _savedTv.value ?: device
            }
            if (!manualDisconnect.get() && activeToken == token && isAppInForeground) {
                openWebSocket(targetDevice, token, attempt + 1)
            }
        }
    }

    fun disconnect(forgetSaved: Boolean = false) {
        manualDisconnect.set(true)
        socketGeneration.incrementAndGet()
        reconnectJob?.cancel()
        reconnectJob = null
        silentConnectJob?.cancel()
        silentConnectJob = null
        runCatching { activeWebSocket?.close(1000, "User disconnected") }
        activeWebSocket = null
        _connectedTv.value = null
        _nowPlaying.value = null
        _connectionState.value = TvConnectionState.DISCONNECTED
        _lastError.value = null
        if (forgetSaved) {
            clearSavedTv()
        } else {
            prefs.edit().putBoolean(KEY_MANUAL_DISCONNECTED, true).apply()
        }
    }

    private fun resolveTargetAndToken(): Pair<TvDevice, String>? {
        val token = activeToken ?: return null
        val target = _connectedTv.value ?: _savedTv.value ?: return null
        return target to token
    }

    suspend fun playOnTv(payload: TvHandoffPayload): Result<Unit> = withContext(Dispatchers.IO) {
        val (tv, token) = resolveTargetAndToken()
            ?: return@withContext Result.failure(IllegalStateException("Pasangkan Kuneplay TV terlebih dahulu"))

        manualDisconnect.set(false)
        prefs.edit().putBoolean(KEY_MANUAL_DISCONNECTED, false).apply()

        val sanitized = TvHandoffSanitizer.sanitizeForRemoteTv(payload)
        var targetTv = tv
        var attemptErr: Exception? = null

        for (pass in 0..1) {
            try {
                val req = Request.Builder()
                    .url("http://${targetTv.host}:${targetTv.port}/api/v1/handoff")
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer $token")
                    .post(json.encodeToString(sanitized).toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) {
                        clearSavedTv()
                        _connectedTv.value = null
                        _connectionState.value = TvConnectionState.ERROR
                        return@withContext Result.failure(IOException("TV pairing expired — please re-pair with PIN"))
                    }
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(IOException("TV rejected playback handoff (HTTP ${resp.code})"))
                    }
                }
                if (_connectionState.value != TvConnectionState.CONNECTED && !manualDisconnect.get() && activeToken == token) {
                    openWebSocket(targetTv, token, attempt = 0)
                }
                return@withContext Result.success(Unit)
            } catch (e: Exception) {
                attemptErr = e
                if (pass == 0) {
                    // Heal DHCP IP drift once before reporting unreachable
                    probeUdpLanTvsOnce(probeBurstCount = 2, waitMsPerBurst = 900L)
                    val healed = _savedTv.value
                    if (healed != null && (healed.host != targetTv.host || healed.port != targetTv.port)) {
                        targetTv = healed
                        continue
                    }
                }
            }
        }
        Result.failure(IOException("Could not reach ${targetTv.name}: ${attemptErr?.message ?: "network error"}", attemptErr))
    }

    fun sendCommandAsync(command: TvRemoteCommand) {
        scope.launch {
            sendCommand(command)
        }
    }

    suspend fun sendCommand(command: TvRemoteCommand): Result<Unit> = withContext(Dispatchers.IO) {
        val (tv, token) = resolveTargetAndToken()
            ?: return@withContext Result.failure(IllegalStateException("No TV connected"))

        val envelope = json.encodeToString(TvWsEnvelope(type = "command", command = command))
        val ws = activeWebSocket
        if (ws != null && _connectionState.value == TvConnectionState.CONNECTED && ws.send(envelope)) {
            return@withContext Result.success(Unit)
        }

        return@withContext try {
            val req = Request.Builder()
                .url("http://${tv.host}:${tv.port}/api/v1/command")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $token")
                .post(json.encodeToString(command).toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    if (_connectionState.value != TvConnectionState.CONNECTED && !manualDisconnect.get()) {
                        openWebSocket(tv, token, attempt = 0)
                    }
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("TV command failed (HTTP ${resp.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "Command failed", e))
        }
    }

    suspend fun pushConfigToTv(
        includeAddons: Boolean,
        includeDebridKeys: Boolean
    ): Result<String> = withContext(Dispatchers.IO) {
        val (tv, token) = resolveTargetAndToken()
            ?: return@withContext Result.failure(IllegalStateException("Pasangkan Kuneplay TV terlebih dahulu"))

        val prefsRepo = PreferencesRepository.getInstance(context)
        val repoUrls = if (includeAddons) {
            prefsRepo.repositoryUrls.first().map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            emptyList()
        }
        val stremioUrls = if (includeAddons) {
            AddonRepository.getInstance(context).uiState.value.addons
                .map { it.manifestUrl.trim() }
                .filter { it.isNotEmpty() }
        } else {
            emptyList()
        }

        val payload = TvConfigPushPayload(
            repoUrls = repoUrls,
            stremioAddonUrls = stremioUrls,
            activeDebridProvider = if (includeDebridKeys) prefsRepo.activeDebridProvider.first() else null,
            realDebridApiKey = if (includeDebridKeys) prefsRepo.realDebridApiKey.first() else null,
            allDebridApiKey = if (includeDebridKeys) prefsRepo.allDebridApiKey.first() else null,
            torBoxApiKey = if (includeDebridKeys) prefsRepo.torBoxApiKey.first() else null,
            debridEnabled = if (includeDebridKeys) prefsRepo.debridEnabled.first() else null
        )

        try {
            val req = Request.Builder()
                .url("http://${tv.host}:${tv.port}/api/v1/config/push")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $token")
                .post(json.encodeToString(payload).toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    clearSavedTv()
                    return@withContext Result.failure(IOException("TV pairing expired — please re-pair with PIN"))
                }
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IOException("Config push failed (HTTP ${resp.code})"))
                }
            }

            val parts = mutableListOf<String>()
            if (includeAddons) {
                parts.add("${repoUrls.size} repo(s) & ${stremioUrls.size} addon(s)")
            }
            if (includeDebridKeys) {
                parts.add("Debrid keys")
            }
            val summary = if (parts.isEmpty()) "Synced config" else "Pushed ${parts.joinToString(" + ")} to ${tv.name}"
            Result.success(summary)
        } catch (e: Exception) {
            Result.failure(IOException("Could not push setup to ${tv.name}: ${e.message ?: "network error"}", e))
        }
    }

    companion object {
        private const val PREFS_NAME = "tv_companion_prefs"
        private const val KEY_TV_ID = "saved_tv_id"
        private const val KEY_TV_NAME = "saved_tv_name"
        private const val KEY_TV_HOST = "saved_tv_host"
        private const val KEY_TV_PORT = "saved_tv_port"
        private const val KEY_TV_TOKEN = "saved_tv_token"
        private const val KEY_MANUAL_DISCONNECTED = "manual_disconnected"
        private const val KEY_REMOTE_MODE = "remote_mode"

        @Volatile
        private var instance: TvCompanionManager? = null

        fun getInstance(context: Context): TvCompanionManager {
            return instance ?: synchronized(this) {
                instance ?: TvCompanionManager(context.applicationContext).also { instance = it }
            }
        }
    }
}

internal data class ReconciledTvResult(
    val device: TvDevice,
    val updatedSavedTv: TvDevice?
)

internal object TvCompanionStateHelper {

    private val BACKOFF_SCHEDULE_MS = longArrayOf(1_500L, 3_000L, 6_000L, 12_000L, 25_000L, 30_000L)

    fun reconnectDelayMs(attempt: Int): Long {
        val idx = attempt.coerceIn(0, BACKOFF_SCHEDULE_MS.lastIndex)
        return BACKOFF_SCHEDULE_MS[idx]
    }

    fun shouldAcceptSocketEvent(activeGeneration: Long, eventGeneration: Long): Boolean =
        activeGeneration == eventGeneration

    fun shouldAllowAutoConnect(
        hasSavedTv: Boolean,
        manualDisconnected: Boolean,
        isAppInForeground: Boolean
    ): Boolean = hasSavedTv && !manualDisconnected && isAppInForeground

    /**
     * Matches discovered LAN TV against the currently saved paired TV so DHCP IP shifts update
     * seamlessly without prompting the user to re-pair.
     */
    fun reconcileDiscoveredDeviceWithSaved(
        discovered: TvDevice,
        saved: TvDevice?
    ): ReconciledTvResult {
        if (saved == null) {
            return ReconciledTvResult(device = discovered, updatedSavedTv = null)
        }
        val matchesSameTv =
            (discovered.id.isNotBlank() && discovered.id == saved.id) ||
                (discovered.host == saved.host && discovered.port == saved.port) ||
                (saved.id.contains(':') && discovered.name.equals(saved.name, ignoreCase = true))
        if (!matchesSameTv) {
            return ReconciledTvResult(device = discovered, updatedSavedTv = null)
        }
        val pairedDiscovered = discovered.copy(isPaired = true)
        val mergedSaved = saved.copy(
            id = discovered.id.ifBlank { saved.id },
            name = discovered.name.ifBlank { saved.name },
            host = discovered.host,
            port = discovered.port,
            appVersion = discovered.appVersion ?: saved.appVersion,
            isPaired = true,
            lastSeenMs = discovered.lastSeenMs
        )
        return ReconciledTvResult(device = pairedDiscovered, updatedSavedTv = mergedSaved)
    }
}

internal object TvDiscoveryHelper {

    fun selectPreferredHostAddress(addresses: List<InetAddress>): String? {
        val ipv4 = addresses.firstOrNull { addr ->
            addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress
        }?.hostAddress?.takeIf { it.isNotBlank() }
        if (ipv4 != null) return ipv4

        return addresses.firstOrNull { addr ->
            val raw = addr.hostAddress?.substringBefore('%').orEmpty()
            !addr.isLoopbackAddress && !addr.isLinkLocalAddress && !raw.startsWith("fe80:", ignoreCase = true)
        }?.hostAddress?.substringBefore('%')?.takeIf { it.isNotBlank() }
    }

    fun collectBroadcastTargets(): List<InetAddress> {
        val targets = LinkedHashSet<InetAddress>()
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (iface in ifaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (ifaceAddr in iface.interfaceAddresses) {
                    val bcast = ifaceAddr.broadcast ?: continue
                    if (bcast is Inet4Address && !bcast.isLoopbackAddress) {
                        targets.add(bcast)
                    }
                }
            }
        }
        runCatching { targets.add(InetAddress.getByName("255.255.255.255")) }
        return targets.toList()
    }
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private object Api34NsdResolver {
    fun register(
        manager: NsdManager,
        info: NsdServiceInfo,
        executor: java.util.concurrent.Executor,
        onResolved: (NsdServiceInfo, String) -> Unit
    ): Any? = runCatching {
        val cb = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit

            override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                val host = TvDiscoveryHelper.selectPreferredHostAddress(serviceInfo.hostAddresses) ?: return
                onResolved(serviceInfo, host)
            }

            override fun onServiceLost() = Unit

            override fun onServiceInfoCallbackUnregistered() = Unit
        }
        manager.registerServiceInfoCallback(info, executor, cb)
        cb
    }.getOrNull()

    fun unregisterAll(manager: NsdManager, callbacks: Iterable<Any>) {
        callbacks.forEach { cb ->
            runCatching {
                @Suppress("UNCHECKED_CAST")
                manager.unregisterServiceInfoCallback(cb as NsdManager.ServiceInfoCallback)
            }
        }
    }
}
