package com.kuneplay.app.data.profile

import android.content.Context
import android.util.Log
import com.kuneplay.app.core.streak.DEFAULT_WATCH_DEVICE_ID
import com.kuneplay.app.core.streak.StreakCalculator
import com.kuneplay.app.core.streak.StreakDateCodec
import com.kuneplay.app.core.sync.supabase.CloudProfileWatchActivityItem
import com.kuneplay.app.data.auth.AuthAccessGate
import com.kuneplay.app.data.auth.AuthMode
import com.kuneplay.app.data.local.AppDatabase
import com.kuneplay.app.data.local.PlaybackHistoryDao
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.local.ProfileWatchActivityDao
import com.kuneplay.app.data.local.ProfileWatchActivityEntity
import com.kuneplay.app.data.streak.StreakRepository
import com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Compact statistics for the currently active profile (Fase 10).
 * Intentionally basic per master spec 3.4: total watch time, movies, episodes.
 */
data class ProfileWatchStats(
    val totalWatchSeconds: Long = 0L,
    val moviesWatched: Int = 0,
    val episodesWatched: Int = 0,
    val isReady: Boolean = false,
    val isGuest: Boolean = false,
) {
    val totalWatchMinutes: Long get() = totalWatchSeconds / 60L
}

/**
 * Abstraction over Supabase `profile_watch_activity` calls for deterministic offline/online tests.
 */
interface ProfileWatchActivityRemoteClient {
    suspend fun pushBatch(items: List<CloudProfileWatchActivityItem>): Result<Unit>
    suspend fun pullAll(userId: String): Result<List<CloudProfileWatchActivityItem>>
}

internal data class PendingProfileWatchBuffer(
    val userId: String,
    val profileId: String,
    val deviceId: String,
    val date: LocalDate,
    val seconds: Int,
)

/**
 * Local-first per-profile watch time repository (Fase 10, Opsi A).
 *
 * Mirrors [StreakRepository] guarantees without touching the account-level streak data:
 * - playback ticks accumulate in memory (no DB writes per second);
 * - Room is the local source of truth and rows are marked `isSynced = true` only after Supabase accepts;
 * - sync merges idempotently with `max(local, remote)` per `(userId, profileId, deviceId, activityDate)`;
 * - guest mode records nothing and reports [ProfileWatchStats.isGuest].
 */
class ProfileWatchStatsRepository internal constructor(
    private val dao: ProfileWatchActivityDao,
    private val playbackHistoryDao: PlaybackHistoryDao,
    private val deviceIdProvider: () -> String,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
    private val clockMsProvider: () -> Long = { System.currentTimeMillis() },
    private val remoteClientProvider: () -> ProfileWatchActivityRemoteClient? = { null },
    private val isGuestProvider: () -> Boolean = { AuthAccessGate.isGuestMode() },
    private val activeUserIdProvider: () -> String? = { null },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val flushMutex = Mutex()
    private val syncMutex = Mutex()

    private val _activeUserId = MutableStateFlow(activeUserIdProvider()?.takeIf { it.isNotBlank() })
    private val _isGuest = MutableStateFlow(isGuestProvider())
    private val _pendingBuffers = MutableStateFlow<Map<String, PendingProfileWatchBuffer>>(emptyMap())

    @Volatile
    private var observerStarted = false

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeStats(profileId: String): Flow<ProfileWatchStats> {
        val safeProfileId = profileId.trim().ifBlank { "default_user" }
        return combine(_activeUserId, _isGuest) { uid, guest -> uid to guest }
            .distinctUntilChanged()
            .flatMapLatest { (uid, guest) ->
                if (guest || uid.isNullOrBlank()) {
                    flowOf(ProfileWatchStats(isReady = true, isGuest = true))
                } else {
                    combine(
                        dao.observeForProfile(uid, safeProfileId).catch { emit(emptyList()) },
                        playbackHistoryDao.observeForProfile(safeProfileId).catch { emit(emptyList()) },
                        _pendingBuffers,
                    ) { rows, history, pending ->
                        computeStats(
                            userId = uid,
                            profileId = safeProfileId,
                            dbRows = rows,
                            history = history,
                            pending = pending,
                            today = todayProvider(),
                        )
                    }
                }
            }
    }

    fun startObserving() {
        if (observerStarted) return
        observerStarted = true
    }

    fun updateSessionContext(userId: String?, isGuest: Boolean) {
        val cleanUid = if (isGuest) null else userId?.takeIf { it.isNotBlank() }
        val prevUid = _activeUserId.value
        _isGuest.value = isGuest
        _activeUserId.value = cleanUid
        if (isGuest || cleanUid == null) {
            _pendingBuffers.value = emptyMap()
        } else if (prevUid != null && prevUid != cleanUid) {
            _pendingBuffers.value = emptyMap()
        }
    }

    /**
     * Lightweight playback tick called from the player ticker during valid non-guest, non-trailer playback.
     * Accumulates in memory and flushes to Room every [FLUSH_INTERVAL_SECONDS]s or on pause/exit.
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
        if (StreakCalculator.isFutureDate(activityDate, nowToday)) return

        val safeDelta = elapsedSeconds.coerceIn(1, MAX_SINGLE_TICK_SECONDS)
        val safeDeviceId = deviceIdProvider().trim().ifBlank { DEFAULT_WATCH_DEVICE_ID }
        val safeProfileId = profileId.trim().ifBlank { "default_user" }
        val dateStr = StreakDateCodec.format(activityDate)
        val key = ProfileWatchActivityEntity.buildId(uid, safeProfileId, safeDeviceId, dateStr)

        if (_activeUserId.value != uid || _isGuest.value) {
            updateSessionContext(uid, isGuest = false)
        }

        var shouldFlush = false
        _pendingBuffers.update { current ->
            val existing = current[key]
            val newSeconds = (existing?.seconds ?: 0) + safeDelta
            if (newSeconds >= FLUSH_INTERVAL_SECONDS) {
                shouldFlush = true
            }
            current + (
                key to PendingProfileWatchBuffer(
                    userId = uid,
                    profileId = safeProfileId,
                    deviceId = safeDeviceId,
                    date = activityDate,
                    seconds = newSeconds,
                )
            )
        }

        if (shouldFlush && observerStarted) {
            scope.launch {
                runCatching { flushPendingToDb(triggerSync = false) }
            }
        }
    }

    /**
     * Persists buffered per-profile seconds to Room as `isSynced = false`.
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
                        ProfileWatchActivityEntity(
                            id = id,
                            userId = buffer.userId,
                            profileId = buffer.profileId,
                            deviceId = buffer.deviceId,
                            activityDate = dateStr,
                            watchSeconds = buffer.seconds,
                            isSynced = false,
                            clientUpdatedAtMs = nowMs,
                        )
                    } else {
                        existing.copy(
                            watchSeconds = existing.watchSeconds + buffer.seconds,
                            isSynced = false,
                            clientUpdatedAtMs = maxOf(existing.clientUpdatedAtMs + 1L, nowMs),
                        )
                    }
                    dao.upsert(updated)
                    flushedUserIds.add(buffer.userId)
                } catch (e: Throwable) {
                    Log.w(TAG, "Failed to flush profile_watch_activity locally: ${e.message}")
                    _pendingBuffers.update { current ->
                        val prev = current[id]
                        val merged = if (prev == null) buffer else prev.copy(seconds = prev.seconds + buffer.seconds)
                        current + (id to merged)
                    }
                }
            }
        }

        if (triggerSync && flushedUserIds.isNotEmpty() && !_isGuest.value) {
            flushedUserIds.forEach { uid ->
                runCatching { syncWithSupabase(uid) }
            }
        }
    }

    /**
     * Local-first idempotent sync for per-profile watch seconds.
     */
    suspend fun syncWithSupabase(
        userId: String? = _activeUserId.value ?: activeUserIdProvider(),
        remoteOverride: ProfileWatchActivityRemoteClient? = null,
    ): Result<Unit> = withContext(ioDispatcher) {
        if (_isGuest.value || isGuestProvider()) {
            return@withContext Result.success(Unit)
        }
        val uid = userId?.takeIf { it.isNotBlank() } ?: return@withContext Result.success(Unit)
        val remote = remoteOverride ?: remoteClientProvider() ?: return@withContext Result.success(Unit)

        syncMutex.withLock {
            try {
                flushPendingToDb(triggerSync = false)

                val today = todayProvider()
                val unsyncedRows = dao.getUnsyncedForUser(uid).filter { row ->
                    val parsed = StreakDateCodec.parse(row.activityDate)
                    parsed != null && !StreakCalculator.isFutureDate(parsed, today)
                }

                var pushError: Throwable? = null
                if (unsyncedRows.isNotEmpty()) {
                    val payload = unsyncedRows.map { row ->
                        CloudProfileWatchActivityItem(
                            userId = row.userId,
                            profileId = row.profileId,
                            deviceId = row.deviceId,
                            activityDate = row.activityDate,
                            watchSeconds = row.watchSeconds.coerceAtLeast(0),
                            clientUpdatedAtMs = row.clientUpdatedAtMs,
                        )
                    }
                    val pushResult = remote.pushBatch(payload)
                    if (pushResult.isSuccess) {
                        for (row in unsyncedRows) {
                            dao.markSyncedIfUnchanged(row.id, row.clientUpdatedAtMs)
                        }
                    } else {
                        pushError = pushResult.exceptionOrNull()
                        Log.w(TAG, "profile_watch_activity push failed; keeping rows dirty: ${pushError?.message}")
                    }
                }

                val pullResult = remote.pullAll(uid)
                if (pullResult.isSuccess) {
                    val remoteItems = pullResult.getOrNull().orEmpty()
                    val toUpsert = ArrayList<ProfileWatchActivityEntity>()
                    for (item in remoteItems) {
                        if (item.userId != uid) continue
                        val parsedDate = StreakDateCodec.parse(item.activityDate) ?: continue
                        if (StreakCalculator.isFutureDate(parsedDate, today)) continue
                        val safeDevice = item.deviceId.trim().ifBlank { DEFAULT_WATCH_DEVICE_ID }
                        val safeProfile = item.profileId.trim().ifBlank { "default_user" }
                        val safeDate = StreakDateCodec.format(parsedDate)
                        val id = ProfileWatchActivityEntity.buildId(uid, safeProfile, safeDevice, safeDate)
                        val existing = dao.getById(id)
                        val remoteSeconds = item.watchSeconds.coerceAtLeast(0)

                        if (existing == null) {
                            if (remoteSeconds > 0) {
                                toUpsert.add(
                                    ProfileWatchActivityEntity(
                                        id = id,
                                        userId = uid,
                                        profileId = safeProfile,
                                        deviceId = safeDevice,
                                        activityDate = safeDate,
                                        watchSeconds = remoteSeconds,
                                        isSynced = true,
                                        clientUpdatedAtMs = item.clientUpdatedAtMs,
                                    )
                                )
                            }
                        } else {
                            val mergedSeconds = maxOf(existing.watchSeconds, remoteSeconds)
                            val keepDirty = !existing.isSynced && existing.watchSeconds > remoteSeconds
                            if (mergedSeconds != existing.watchSeconds || (!keepDirty && !existing.isSynced)) {
                                toUpsert.add(
                                    existing.copy(
                                        watchSeconds = mergedSeconds,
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
                    Log.w(TAG, "profile_watch_activity pull failed: ${pushError?.message}")
                }

                if (pushError != null) Result.failure(pushError) else Result.success(Unit)
            } catch (e: Throwable) {
                Log.w(TAG, "profile_watch_activity sync skipped safely: ${e.message}")
                Result.failure(e)
            }
        }
    }

    fun onSignOut() {
        updateSessionContext(userId = null, isGuest = AuthAccessGate.isGuestMode())
    }

    private fun computeStats(
        userId: String,
        profileId: String,
        dbRows: List<ProfileWatchActivityEntity>,
        history: List<PlaybackHistoryEntity>,
        pending: Map<String, PendingProfileWatchBuffer>,
        today: LocalDate,
    ): ProfileWatchStats {
        var totalSeconds = 0L
        for (row in dbRows) {
            if (row.userId != userId || row.profileId != profileId) continue
            val parsed = StreakDateCodec.parse(row.activityDate)
            if (parsed != null && StreakCalculator.isFutureDate(parsed, today)) continue
            totalSeconds += row.watchSeconds.coerceAtLeast(0).toLong()
        }
        for (buffer in pending.values) {
            if (buffer.userId != userId || buffer.profileId != profileId) continue
            if (StreakCalculator.isFutureDate(buffer.date, today)) continue
            totalSeconds += buffer.seconds.coerceAtLeast(0).toLong()
        }

        val movieIds = HashSet<String>()
        val episodeKeys = HashSet<Triple<String, Int, Int>>()
        for (row in history) {
            if (row.profileId != profileId || row.isDeleted || !row.isCompleted) continue
            if (isEpisodeRow(row)) {
                episodeKeys.add(Triple(row.mediaId, row.seasonNumber ?: 0, row.episodeNumber ?: 0))
            } else {
                movieIds.add(row.mediaId)
            }
        }

        return ProfileWatchStats(
            totalWatchSeconds = totalSeconds,
            moviesWatched = movieIds.size,
            episodesWatched = episodeKeys.size,
            isReady = true,
            isGuest = false,
        )
    }

    private fun isEpisodeRow(row: PlaybackHistoryEntity): Boolean {
        if (row.episodeNumber != null || row.seasonNumber != null) return true
        val type = row.mediaType.orEmpty()
        return type.contains("TV", ignoreCase = true) || type.contains("ANIME", ignoreCase = true)
    }

    companion object {
        private const val TAG = "ProfileWatchStatsRepo"
        internal const val FLUSH_INTERVAL_SECONDS = 30
        internal const val MAX_SINGLE_TICK_SECONDS = 10

        @Volatile
        private var instance: ProfileWatchStatsRepository? = null

        fun getInstance(context: Context): ProfileWatchStatsRepository {
            return instance ?: synchronized(this) {
                instance ?: buildDefault(context.applicationContext).also { repo ->
                    instance = repo
                    repo.startObserving()
                }
            }
        }

        private fun buildDefault(appContext: Context): ProfileWatchStatsRepository {
            val db = AppDatabase.getInstance(appContext)
            val syncManager = SupabaseSyncManager.getInstance(appContext)
            val deviceId = StreakRepository.getOrCreateDeviceId(appContext)
            val repo = ProfileWatchStatsRepository(
                dao = db.profileWatchActivityDao(),
                playbackHistoryDao = db.playbackHistoryDao(),
                deviceIdProvider = { deviceId },
                remoteClientProvider = {
                    if (!syncManager.isConfigured() || !AuthAccessGate.canSyncToCloud()) {
                        null
                    } else {
                        object : ProfileWatchActivityRemoteClient {
                            override suspend fun pushBatch(items: List<CloudProfileWatchActivityItem>): Result<Unit> =
                                syncManager.upsertProfileWatchActivityBatch(items)

                            override suspend fun pullAll(userId: String): Result<List<CloudProfileWatchActivityItem>> =
                                syncManager.pullProfileWatchActivity(userId)
                        }
                    }
                },
                isGuestProvider = { AuthAccessGate.isGuestMode() },
                activeUserIdProvider = { syncManager.sessionFlow.value?.userId },
            )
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
