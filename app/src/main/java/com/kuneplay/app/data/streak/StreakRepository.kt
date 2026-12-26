package com.kuneplay.app.data.streak

import android.content.Context
import android.util.Log
import com.kuneplay.app.core.streak.ACCOUNT_WATCH_PROFILE_ID
import com.kuneplay.app.core.streak.DEFAULT_WATCH_DEVICE_ID
import com.kuneplay.app.core.streak.DailyWatchRecord
import com.kuneplay.app.core.streak.STREAK_MIN_SECONDS
import com.kuneplay.app.core.streak.StreakCalculator
import com.kuneplay.app.core.streak.StreakDateCodec
import com.kuneplay.app.core.streak.StreakState
import com.kuneplay.app.core.sync.supabase.CloudWatchActivityItem
import com.kuneplay.app.data.auth.AuthAccessGate
import com.kuneplay.app.data.auth.AuthMode
import com.kuneplay.app.data.local.AppDatabase
import com.kuneplay.app.data.local.WatchActivityDao
import com.kuneplay.app.data.local.WatchActivityEntity
import com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID

/**
 * Abstraction over Supabase watch_activity calls for deterministic offline/online unit testing.
 */
interface WatchActivityRemoteClient {
    suspend fun pushBatch(items: List<CloudWatchActivityItem>): Result<Unit>
    suspend fun pullAll(userId: String): Result<List<CloudWatchActivityItem>>
}

internal data class PendingWatchBuffer(
    val userId: String,
    val deviceId: String,
    val profileId: String,
    val date: LocalDate,
    val seconds: Int,
    val lastMediaId: String?,
    val isNewSession: Boolean,
)

/**
 * Account-level, local-first watching streak repository (Fase 9).
 *
 * Performance & reliability guarantees:
 * - Playback ticks accumulate purely in memory (ZERO database writes per second).
 * - UI state updates live via [StateFlow] combining Room rows + in-memory pending seconds.
 * - Flushes to Room every [FLUSH_INTERVAL_SECONDS]s, when crossing [STREAK_MIN_SECONDS], or on pause/end/exit.
 * - Records on-device first (online or offline); marks rows `isSynced = true` ONLY after Supabase accepts.
 * - Never throws into the player path if network or Supabase fails.
 * - Guest mode records nothing and always exposes [StreakState.Guest].
 */
class StreakRepository internal constructor(
    private val dao: WatchActivityDao,
    private val deviceIdProvider: () -> String,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val clockMsProvider: () -> Long = { System.currentTimeMillis() },
    private val remoteClientProvider: () -> WatchActivityRemoteClient? = { null },
    private val isGuestProvider: () -> Boolean = { AuthAccessGate.isGuestMode() },
    private val activeUserIdProvider: () -> String? = { null },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val flushMutex = Mutex()
    private val syncMutex = Mutex()

    private val _activeUserId = MutableStateFlow(activeUserIdProvider()?.takeIf { it.isNotBlank() })
    private val _isGuest = MutableStateFlow(isGuestProvider())
    private val _pendingBuffers = MutableStateFlow<Map<String, PendingWatchBuffer>>(emptyMap())
    private val _streakState = MutableStateFlow(
        if (isGuestProvider()) StreakState.Guest else StreakState.Loading
    )
    val streakState: StateFlow<StreakState> = _streakState.asStateFlow()

    @Volatile
    private var lastObservedDate: LocalDate = todayProvider()

    @Volatile
    private var observerStarted = false

    @Volatile
    private var activeSessionMarkedForKey: String? = null

    @Volatile
    private var lastDbRows: List<WatchActivityEntity> = emptyList()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun startObserving() {
        if (observerStarted) return
        observerStarted = true
        scope.launch {
            val sessionFlow = combine(_activeUserId, _isGuest) { uid, guest -> uid to guest }
                .distinctUntilChanged()

            sessionFlow.flatMapLatest { (uid, guest) ->
                if (guest || uid.isNullOrBlank()) {
                    lastDbRows = emptyList()
                    flowOf(Triple(uid, guest, emptyList<WatchActivityEntity>()))
                } else {
                    dao.observeForUser(uid)
                        .catch { emit(emptyList()) }
                        .map { rows ->
                            if (_activeUserId.value == uid) {
                                lastDbRows = rows
                            }
                            Triple(uid, guest, rows)
                        }
                }
            }.combine(_pendingBuffers) { (uid, guest, dbRows), pending ->
                computeMergedState(
                    dbRows = dbRows,
                    pending = pending,
                    userId = uid,
                    isGuest = guest,
                    today = todayProvider(),
                )
            }.collectLatest { state ->
                _streakState.value = state
            }
        }
    }

    fun updateSessionContext(userId: String?, isGuest: Boolean) {
        val cleanUid = if (isGuest) null else userId?.takeIf { it.isNotBlank() }
        val prevUid = _activeUserId.value
        _isGuest.value = isGuest
        _activeUserId.value = cleanUid
        if (isGuest || cleanUid == null) {
            _pendingBuffers.value = emptyMap()
            lastDbRows = emptyList()
            activeSessionMarkedForKey = null
            _streakState.value = StreakState.Guest
        } else if (prevUid != null && prevUid != cleanUid) {
            _pendingBuffers.value = emptyMap()
            lastDbRows = emptyList()
            activeSessionMarkedForKey = null
            _streakState.value = StreakState.Loading
        }
    }

    /**
     * Refresh the UI state cleanly (e.g., after crossing midnight or in unit tests without collector delay).
     */
    suspend fun refreshState(): StreakState = withContext(ioDispatcher) {
        val uid = _activeUserId.value
        val guest = _isGuest.value
        if (guest || uid.isNullOrBlank()) {
            val state = StreakState.Guest
            _streakState.value = state
            return@withContext state
        }
        val dbRows = runCatching { dao.getAllForUser(uid) }.getOrDefault(emptyList())
        if (_activeUserId.value == uid) {
            lastDbRows = dbRows
        }
        val state = computeMergedState(
            dbRows = dbRows,
            pending = _pendingBuffers.value,
            userId = uid,
            isGuest = false,
            today = todayProvider(),
        )
        _streakState.value = state
        state
    }

    /**
     * Lightweight playback tick called from the player ticker only during actual valid playback.
     * Accumulates strictly in memory; flushes to Room every [FLUSH_INTERVAL_SECONDS]s or on milestone.
     *
     * Never writes to Room every second and never throws.
     */
    fun recordPlaybackTick(
        elapsedSeconds: Int,
        profileId: String,
        mediaId: String?,
        isPlaying: Boolean,
        isTrailer: Boolean,
        isGuest: Boolean = _isGuest.value || isGuestProvider(),
        userId: String? = _activeUserId.value ?: activeUserIdProvider(),
        activityDate: LocalDate = todayProvider(),
        nowToday: LocalDate = todayProvider(),
    ) {
        if (isGuest || !isPlaying || isTrailer || elapsedSeconds <= 0) return
        val uid = userId?.takeIf { it.isNotBlank() } ?: return
        // Reject future dates strictly
        if (StreakCalculator.isFutureDate(activityDate, nowToday)) return

        val safeDelta = elapsedSeconds.coerceIn(1, MAX_SINGLE_TICK_SECONDS)
        val safeDeviceId = deviceIdProvider().trim().ifBlank { DEFAULT_WATCH_DEVICE_ID }
        // Store at account level (__account__) so multi-profile watching on the same device
        // matches Supabase PK (user_id, device_id, activity_date) directly.
        val safeProfileId = ACCOUNT_WATCH_PROFILE_ID
        val dateStr = StreakDateCodec.format(activityDate)
        val key = WatchActivityEntity.buildId(uid, safeDeviceId, safeProfileId, dateStr)

        if (_activeUserId.value != uid || _isGuest.value) {
            updateSessionContext(uid, isGuest = false)
        }
        lastObservedDate = activityDate

        val prevState = _streakState.value
        val wasTodayCompleted = prevState.isTodayCompleted

        var shouldFlush = false
        var crossedMilestone = false
        _pendingBuffers.update { current ->
            val existing = current[key]
            val newSeconds = (existing?.seconds ?: 0) + safeDelta
            val isNewSession = existing?.isNewSession ?: (activeSessionMarkedForKey != key)
            activeSessionMarkedForKey = key
            if (newSeconds >= FLUSH_INTERVAL_SECONDS) {
                shouldFlush = true
            }
            if (!wasTodayCompleted && (prevState.todaySeconds + safeDelta) >= STREAK_MIN_SECONDS) {
                shouldFlush = true
                crossedMilestone = true
            }
            current + (
                key to PendingWatchBuffer(
                    userId = uid,
                    deviceId = safeDeviceId,
                    profileId = safeProfileId,
                    date = activityDate,
                    seconds = newSeconds,
                    lastMediaId = mediaId ?: existing?.lastMediaId,
                    isNewSession = isNewSession,
                )
            )
        }

        // Reflect in-memory pending seconds immediately in UI without writing to Room every second
        _streakState.value = computeMergedState(
            dbRows = lastDbRows,
            pending = _pendingBuffers.value,
            userId = uid,
            isGuest = false,
            today = nowToday,
        )

        if (shouldFlush && observerStarted) {
            scope.launch {
                runCatching {
                    flushPendingToDb(triggerSync = crossedMilestone)
                }
            }
        }
    }

    /**
     * Persists any in-memory buffered watch seconds to Room (local-first, `isSynced = false`).
     * Optionally attempts a safe background sync to Supabase afterward.
     */
    suspend fun flushPendingToDb(triggerSync: Boolean = false): Unit = withContext(ioDispatcher) {
        if (_isGuest.value) {
            _pendingBuffers.value = emptyMap()
            return@withContext
        }
        val flushedUserIds = LinkedHashSet<String>()
        flushMutex.withLock {
            val snapshot = _pendingBuffers.value
            if (snapshot.isEmpty()) return@withLock
            _pendingBuffers.value = emptyMap()

            val today = todayProvider()
            val nowMs = clockMsProvider()

            for ((id, buffer) in snapshot) {
                if (StreakCalculator.isFutureDate(buffer.date, today)) continue
                if (buffer.seconds <= 0 || buffer.userId.isBlank()) continue
                val dateStr = StreakDateCodec.format(buffer.date)
                try {
                    val existing = dao.getById(id)
                    val updated = if (existing == null) {
                        WatchActivityEntity(
                            id = id,
                            userId = buffer.userId,
                            deviceId = buffer.deviceId,
                            profileId = buffer.profileId,
                            activityDate = dateStr,
                            watchSeconds = buffer.seconds,
                            sessionsCount = 1,
                            lastMediaId = buffer.lastMediaId,
                            isSynced = false,
                            clientUpdatedAtMs = nowMs,
                        )
                    } else {
                        existing.copy(
                            watchSeconds = existing.watchSeconds + buffer.seconds,
                            sessionsCount = existing.sessionsCount + if (buffer.isNewSession) 1 else 0,
                            lastMediaId = buffer.lastMediaId ?: existing.lastMediaId,
                            isSynced = false,
                            clientUpdatedAtMs = maxOf(existing.clientUpdatedAtMs + 1L, nowMs),
                        )
                    }
                    dao.upsert(updated)
                    flushedUserIds.add(buffer.userId)
                } catch (e: Throwable) {
                    Log.w(TAG, "Failed to flush watch_activity locally: ${e.message}")
                    // Re-queue safely so seconds are not lost on transient error
                    _pendingBuffers.update { current ->
                        val prev = current[id]
                        val merged = if (prev == null) buffer else prev.copy(seconds = prev.seconds + buffer.seconds)
                        current + (id to merged)
                    }
                }
            }
        }

        if (flushedUserIds.isNotEmpty()) {
            refreshState()
        }

        if (triggerSync && flushedUserIds.isNotEmpty() && !_isGuest.value) {
            flushedUserIds.forEach { uid ->
                runCatching { syncWithSupabase(uid) }
            }
        }
    }

    /**
     * Local-first, idempotent sync with Supabase:
     * 1. Flushes any in-memory buffer for the current user to Room first.
     * 2. Uploads unsynced non-future rows to Supabase using their ORIGINAL watch date (not sync date).
     * 3. Marks rows `isSynced = true` ONLY after Supabase accepts the batch.
     * 4. Pulls remote rows across all profiles and devices, rejects future dates, and merges idempotently
     *    using `max(local, remote)` per `(userId, deviceId, profileId, activityDate)`.
     *
     * Never throws on network or Supabase errors.
     */
    suspend fun syncWithSupabase(
        userId: String? = _activeUserId.value ?: activeUserIdProvider(),
        remoteOverride: WatchActivityRemoteClient? = null,
    ): Result<Unit> = withContext(ioDispatcher) {
        if (_isGuest.value || isGuestProvider()) {
            return@withContext Result.success(Unit)
        }
        val uid = userId?.takeIf { it.isNotBlank() } ?: return@withContext Result.success(Unit)
        val remote = remoteOverride ?: remoteClientProvider() ?: return@withContext Result.success(Unit)

        syncMutex.withLock {
            try {
                // Flush local in-memory buffer first so offline/recent playback is included
                flushPendingToDb(triggerSync = false)

                val today = todayProvider()
                val unsyncedRows = dao.getUnsyncedForUser(uid)
                    .filter { row ->
                        val parsed = StreakDateCodec.parse(row.activityDate)
                        parsed != null && !StreakCalculator.isFutureDate(parsed, today)
                    }

                var pushError: Throwable? = null
                if (unsyncedRows.isNotEmpty()) {
                    val allLocalRows = dao.getAllForUser(uid)
                        .filter { row ->
                            val parsed = StreakDateCodec.parse(row.activityDate)
                            parsed != null && !StreakCalculator.isFutureDate(parsed, today)
                        }
                    val dirtyDeviceDates = unsyncedRows
                        .map { "${it.userId}::${it.deviceId.trim().ifBlank { DEFAULT_WATCH_DEVICE_ID }}::${it.activityDate}" }
                        .toHashSet()
                    val payload = allLocalRows
                        .groupBy { "${it.userId}::${it.deviceId.trim().ifBlank { DEFAULT_WATCH_DEVICE_ID }}::${it.activityDate}" }
                        .filterKeys { it in dirtyDeviceDates }
                        .values
                        .map { group ->
                            val accountRows = group.filter { it.profileId == ACCOUNT_WATCH_PROFILE_ID }
                            val legacyRows = group.filter { it.profileId != ACCOUNT_WATCH_PROFILE_ID }
                            val accountSeconds = accountRows.maxOfOrNull { it.watchSeconds.coerceAtLeast(0) } ?: 0
                            val legacySeconds = legacyRows.sumOf { it.watchSeconds.coerceAtLeast(0).toLong() }
                                .coerceAtMost(Int.MAX_VALUE.toLong())
                                .toInt()
                            val accountSessions = accountRows.maxOfOrNull { it.sessionsCount.coerceAtLeast(0) } ?: 0
                            val legacySessions = legacyRows.sumOf { it.sessionsCount.coerceAtLeast(0).toLong() }
                                .coerceAtMost(Int.MAX_VALUE.toLong())
                                .toInt()
                            val latest = group.maxBy { it.clientUpdatedAtMs }
                            CloudWatchActivityItem(
                                userId = uid,
                                deviceId = latest.deviceId.trim().ifBlank { DEFAULT_WATCH_DEVICE_ID },
                                profileId = ACCOUNT_WATCH_PROFILE_ID,
                                activityDate = latest.activityDate,
                                watchSeconds = maxOf(accountSeconds, legacySeconds),
                                sessionsCount = maxOf(accountSessions, legacySessions),
                                lastMediaId = latest.lastMediaId,
                                clientUpdatedAtMs = group.maxOf { it.clientUpdatedAtMs },
                            )
                        }
                    val pushResult = remote.pushBatch(payload)
                    if (pushResult.isSuccess) {
                        // Mark synced ONLY after Supabase accepted the upload
                        for (row in unsyncedRows) {
                            dao.markSyncedIfUnchanged(row.id, row.clientUpdatedAtMs)
                        }
                    } else {
                        pushError = pushResult.exceptionOrNull()
                        Log.w(TAG, "watch_activity push failed; keeping rows dirty: ${pushError?.message}")
                    }
                }

                // Pull & merge across all devices for this account (normalized to __account__)
                val pullResult = remote.pullAll(uid)
                if (pullResult.isSuccess) {
                    val remoteItems = pullResult.getOrNull().orEmpty()
                    val toUpsert = ArrayList<WatchActivityEntity>()
                    for (item in remoteItems) {
                        if (item.userId != uid) continue
                        val parsedDate = StreakDateCodec.parse(item.activityDate) ?: continue
                        if (StreakCalculator.isFutureDate(parsedDate, today)) continue
                        val safeDevice = item.deviceId.trim().ifBlank { DEFAULT_WATCH_DEVICE_ID }
                        val safeProfile = ACCOUNT_WATCH_PROFILE_ID
                        val safeDate = StreakDateCodec.format(parsedDate)
                        val id = WatchActivityEntity.buildId(uid, safeDevice, safeProfile, safeDate)
                        val existing = dao.getById(id)
                        val remoteSeconds = item.watchSeconds.coerceAtLeast(0)
                        val remoteSessions = item.sessionsCount.coerceAtLeast(0)

                        if (existing == null) {
                            toUpsert.add(
                                WatchActivityEntity(
                                    id = id,
                                    userId = uid,
                                    deviceId = safeDevice,
                                    profileId = safeProfile,
                                    activityDate = safeDate,
                                    watchSeconds = remoteSeconds,
                                    sessionsCount = remoteSessions,
                                    lastMediaId = item.lastMediaId,
                                    isSynced = true,
                                    clientUpdatedAtMs = item.clientUpdatedAtMs,
                                )
                            )
                        } else {
                            val mergedSeconds = maxOf(existing.watchSeconds, remoteSeconds)
                            val mergedSessions = maxOf(existing.sessionsCount, remoteSessions)
                            val keepDirty = !existing.isSynced && existing.watchSeconds > remoteSeconds
                            if (mergedSeconds != existing.watchSeconds ||
                                mergedSessions != existing.sessionsCount ||
                                (!keepDirty && !existing.isSynced)
                            ) {
                                toUpsert.add(
                                    existing.copy(
                                        watchSeconds = mergedSeconds,
                                        sessionsCount = mergedSessions,
                                        lastMediaId = if (item.clientUpdatedAtMs >= existing.clientUpdatedAtMs) {
                                            item.lastMediaId ?: existing.lastMediaId
                                        } else {
                                            existing.lastMediaId
                                        },
                                        isSynced = !keepDirty,
                                        clientUpdatedAtMs = maxOf(existing.clientUpdatedAtMs, item.clientUpdatedAtMs),
                                    )
                                )
                            }
                        }
                    }
                    if (toUpsert.isNotEmpty()) {
                        dao.upsertAll(toUpsert)
                    }
                } else if (pushError == null) {
                    pushError = pullResult.exceptionOrNull()
                    Log.w(TAG, "watch_activity pull failed: ${pushError?.message}")
                }

                refreshState()
                if (pushError != null) Result.failure(pushError) else Result.success(Unit)
            } catch (e: Throwable) {
                Log.w(TAG, "watch_activity sync skipped safely: ${e.message}")
                Result.failure(e)
            }
        }
    }

    /**
     * Resets session state on logout without deleting persisted unsynced offline rows for that account.
     */
    fun onSignOut() {
        updateSessionContext(userId = null, isGuest = AuthAccessGate.isGuestMode())
    }

    fun resetActiveSessionFlag() {
        activeSessionMarkedForKey = null
    }

    private fun computeMergedState(
        dbRows: List<WatchActivityEntity>,
        pending: Map<String, PendingWatchBuffer>,
        userId: String?,
        isGuest: Boolean,
        today: LocalDate,
    ): StreakState {
        if (isGuest || userId.isNullOrBlank()) {
            return StreakState.Guest
        }
        val combined = ArrayList<DailyWatchRecord>(dbRows.size + pending.size)
        val secondsByKey = HashMap<String, DailyWatchRecord>(dbRows.size + pending.size)

        for (entity in dbRows) {
            if (entity.userId != userId) continue
            val domain = entity.toDomainOrNull() ?: continue
            secondsByKey[entity.id] = domain
        }

        for ((id, buffer) in pending) {
            if (buffer.userId != userId) continue
            if (StreakCalculator.isFutureDate(buffer.date, today)) continue
            val existing = secondsByKey[id]
            secondsByKey[id] = if (existing == null) {
                DailyWatchRecord(
                    userId = buffer.userId,
                    deviceId = buffer.deviceId,
                    profileId = buffer.profileId,
                    activityDate = buffer.date,
                    watchSeconds = buffer.seconds,
                    sessionsCount = 1,
                    lastMediaId = buffer.lastMediaId,
                    isSynced = false,
                )
            } else {
                existing.copy(watchSeconds = existing.watchSeconds + buffer.seconds)
            }
        }

        combined.addAll(secondsByKey.values)
        return StreakCalculator.computeStreak(
            records = combined,
            today = today,
            accountUserId = userId,
            isGuest = false,
            minSecondsRequired = STREAK_MIN_SECONDS,
        )
    }

    companion object {
        private const val TAG = "StreakRepository"
        private const val PREFS_NAME = "kuneplay_watch_streak_prefs"
        private const val KEY_DEVICE_ID = "device_id"
        internal const val FLUSH_INTERVAL_SECONDS = 30
        internal const val MAX_SINGLE_TICK_SECONDS = 10

        @Volatile
        private var instance: StreakRepository? = null

        fun getOrCreateDeviceId(context: Context): String {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existing = prefs.getString(KEY_DEVICE_ID, null)?.trim()
            if (!existing.isNullOrBlank()) return existing
            val generated = "android_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
            return generated
        }

        fun getInstance(context: Context): StreakRepository {
            return instance ?: synchronized(this) {
                instance ?: buildDefault(context.applicationContext).also { repo ->
                    instance = repo
                    repo.startObserving()
                }
            }
        }

        private fun buildDefault(appContext: Context): StreakRepository {
            val dao = AppDatabase.getInstance(appContext).watchActivityDao()
            val syncManager = SupabaseSyncManager.getInstance(appContext)
            val deviceId = getOrCreateDeviceId(appContext)
            val repo = StreakRepository(
                dao = dao,
                deviceIdProvider = { deviceId },
                remoteClientProvider = {
                    if (!syncManager.isConfigured() || !AuthAccessGate.canSyncToCloud()) {
                        null
                    } else {
                        object : WatchActivityRemoteClient {
                            override suspend fun pushBatch(items: List<CloudWatchActivityItem>): Result<Unit> =
                                syncManager.upsertWatchActivityBatch(items)

                            override suspend fun pullAll(userId: String): Result<List<CloudWatchActivityItem>> =
                                syncManager.pullWatchActivity(userId)
                        }
                    }
                },
                isGuestProvider = { AuthAccessGate.isGuestMode() },
                activeUserIdProvider = { syncManager.sessionFlow.value?.userId },
            )
            // Observe auth & Supabase session changes asynchronously (never blocks cold start)
            repo.scope.launch {
                combine(
                    AuthAccessGate.authMode,
                    syncManager.sessionFlow
                ) { mode, session ->
                    Triple(mode, session?.userId, mode == AuthMode.GUEST)
                }.collectLatest { (mode, uid, isGuest) ->
                    val effectiveGuest = isGuest || mode == AuthMode.SIGNED_OUT
                    repo.updateSessionContext(
                        userId = if (mode == AuthMode.AUTHENTICATED) uid else null,
                        isGuest = effectiveGuest,
                    )
                    if (mode == AuthMode.AUTHENTICATED && !uid.isNullOrBlank()) {
                        runCatching { repo.syncWithSupabase(uid) }
                    }
                }
            }
            return repo
        }
    }
}
