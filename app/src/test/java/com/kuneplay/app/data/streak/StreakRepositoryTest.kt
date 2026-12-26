package com.kuneplay.app.data.streak

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.core.streak.STREAK_MIN_SECONDS
import com.kuneplay.app.core.streak.StreakDateCodec
import com.kuneplay.app.core.streak.StreakState
import com.kuneplay.app.core.sync.supabase.CloudWatchActivityItem
import com.kuneplay.app.data.local.AppDatabase
import com.kuneplay.app.data.local.WatchActivityDao
import com.kuneplay.app.data.local.WatchActivityEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StreakRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: WatchActivityDao

    private class FakeRemoteClient : WatchActivityRemoteClient {
        var shouldFailPush: Boolean = false
        var shouldFailPull: Boolean = false
        var throwOnSync: Boolean = false
        val pushedBatches = mutableListOf<List<CloudWatchActivityItem>>()
        val serverRows = linkedMapOf<String, CloudWatchActivityItem>()

        private fun key(item: CloudWatchActivityItem) =
            "${item.userId}::${item.deviceId}::${item.profileId}::${item.activityDate}"

        override suspend fun pushBatch(items: List<CloudWatchActivityItem>): Result<Unit> {
            if (throwOnSync) throw IOException("simulated socket crash")
            if (shouldFailPush) return Result.failure(IOException("offline"))
            pushedBatches.add(items)
            for (item in items) {
                val k = key(item)
                val existing = serverRows[k]
                if (existing == null || item.watchSeconds > existing.watchSeconds) {
                    serverRows[k] = if (existing == null) item else item.copy(
                        watchSeconds = maxOf(existing.watchSeconds, item.watchSeconds),
                        sessionsCount = maxOf(existing.sessionsCount, item.sessionsCount),
                    )
                }
            }
            return Result.success(Unit)
        }

        override suspend fun pullAll(userId: String): Result<List<CloudWatchActivityItem>> {
            if (throwOnSync) throw IOException("simulated socket crash")
            if (shouldFailPull) return Result.failure(IOException("offline"))
            return Result.success(serverRows.values.filter { it.userId == userId })
        }
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.watchActivityDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun buildRepo(
        deviceId: String = "device-phone",
        todayRef: () -> LocalDate,
        remote: FakeRemoteClient = FakeRemoteClient(),
        isGuest: Boolean = false,
        userId: String? = "user-1",
    ) = StreakRepository(
        dao = dao,
        deviceIdProvider = { deviceId },
        todayProvider = todayRef,
        clockMsProvider = { System.currentTimeMillis() },
        remoteClientProvider = { remote },
        isGuestProvider = { isGuest },
        activeUserIdProvider = { if (isGuest) null else userId },
        ioDispatcher = Dispatchers.Unconfined,
    )

    @Test
    fun `offline recording stays unsynced until accepted and preserves original watch date`() = runBlocking {
        var currentDate = LocalDate.of(2026, 12, 24)
        val remote = FakeRemoteClient().apply {
            shouldFailPush = true
            shouldFailPull = true
        }
        val repo = buildRepo(todayRef = { currentDate }, remote = remote)

        // Watched 3 minutes on Dec 24 while offline
        repeat(18) {
            repo.recordPlaybackTick(
                elapsedSeconds = 10,
                profileId = "main",
                mediaId = "movie-offline-1",
                isPlaying = true,
                isTrailer = false,
                activityDate = currentDate,
                nowToday = currentDate,
            )
        }
        repo.flushPendingToDb(triggerSync = false)

        val offlineRows = dao.getAllForUser("user-1")
        assertEquals(1, offlineRows.size)
        assertEquals("2026-12-24", offlineRows.first().activityDate)
        assertEquals(STREAK_MIN_SECONDS, offlineRows.first().watchSeconds)
        assertFalse(offlineRows.first().isSynced)

        // Sync fails while still offline -> row MUST stay unsynced
        val failedSync = repo.syncWithSupabase("user-1")
        assertTrue(failedSync.isFailure)
        assertFalse(dao.getAllForUser("user-1").first().isSynced)

        // Next day (Dec 25) device comes back online and syncs
        currentDate = LocalDate.of(2026, 12, 25)
        remote.shouldFailPush = false
        remote.shouldFailPull = false

        val okSync = repo.syncWithSupabase("user-1")
        assertTrue(okSync.isSuccess)

        val syncedRows = dao.getAllForUser("user-1")
        assertEquals(1, syncedRows.size)
        assertEquals("2026-12-24", syncedRows.first().activityDate) // watch date, NOT Dec 25 sync date
        assertTrue(syncedRows.first().isSynced)

        assertEquals(1, remote.pushedBatches.size)
        assertEquals("2026-12-24", remote.pushedBatches.first().first().activityDate)

        // Since Dec 24 is yesterday relative to Dec 25, streak is alive at 1, today not yet completed
        val state = repo.refreshState()
        assertEquals(1, state.currentStreak)
        assertEquals(1, state.longestStreak)
        assertFalse(state.isTodayCompleted)
    }

    @Test
    fun `two devices merge per date without overwrite and repeated pulls are idempotent`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val todayStr = StreakDateCodec.format(today)
        val remote = FakeRemoteClient()
        // Seed server with tablet watch time (90s) for the SAME account & profile
        remote.serverRows["user-1::device-tablet::main::$todayStr"] = CloudWatchActivityItem(
            userId = "user-1",
            deviceId = "device-tablet",
            profileId = "main",
            activityDate = todayStr,
            watchSeconds = 90,
            sessionsCount = 1,
            clientUpdatedAtMs = 100L,
        )

        val repo = buildRepo(deviceId = "device-phone", todayRef = { today }, remote = remote)
        repeat(9) {
            repo.recordPlaybackTick(
                elapsedSeconds = 10,
                profileId = "main",
                mediaId = "show-1",
                isPlaying = true,
                isTrailer = false,
                activityDate = today,
                nowToday = today,
            )
        }
        assertTrue(repo.syncWithSupabase("user-1").isSuccess)
        // Second sync must be idempotent (no double-count)
        assertTrue(repo.syncWithSupabase("user-1").isSuccess)

        val state = repo.refreshState()
        assertEquals(180, state.todaySeconds)
        assertTrue(state.isTodayCompleted)
        assertEquals(1, state.currentStreak)
        assertEquals(1, state.longestStreak)
        assertEquals(2, dao.getAllForUser("user-1").size)
    }

    @Test
    fun `future dates are rejected on local tick and ignored on remote pull`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val tomorrow = today.plusDays(1)
        val remote = FakeRemoteClient()
        remote.serverRows["user-1::device-tablet::main::${StreakDateCodec.format(tomorrow)}"] =
            CloudWatchActivityItem(
                userId = "user-1",
                deviceId = "device-tablet",
                profileId = "main",
                activityDate = StreakDateCodec.format(tomorrow),
                watchSeconds = 600,
                sessionsCount = 2,
                clientUpdatedAtMs = 100L,
            )

        val repo = buildRepo(todayRef = { today }, remote = remote)
        repo.recordPlaybackTick(
            elapsedSeconds = 10,
            profileId = "main",
            mediaId = "movie-future",
            isPlaying = true,
            isTrailer = false,
            activityDate = tomorrow,
            nowToday = today,
        )
        repo.flushPendingToDb(triggerSync = false)
        assertTrue(repo.syncWithSupabase("user-1").isSuccess)

        assertTrue(dao.getAllForUser("user-1").isEmpty())
        val state = repo.refreshState()
        assertEquals(0, state.currentStreak)
        assertEquals(0, state.longestStreak)
        assertEquals(0, state.todaySeconds)
    }

    @Test
    fun `guest mode records nothing and exposes guest state`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val remote = FakeRemoteClient()
        val repo = buildRepo(todayRef = { today }, remote = remote, isGuest = true, userId = null)

        repeat(20) {
            repo.recordPlaybackTick(
                elapsedSeconds = 10,
                profileId = "guest_profile",
                mediaId = "movie-1",
                isPlaying = true,
                isTrailer = false,
                activityDate = today,
                nowToday = today,
            )
        }
        repo.flushPendingToDb(triggerSync = true)
        repo.syncWithSupabase(null)

        assertEquals(StreakState.Guest, repo.refreshState())
        assertTrue(dao.getAllForUser("user-1").isEmpty())
        assertTrue(remote.pushedBatches.isEmpty())
    }

    @Test
    fun `trailers and paused playback do not count toward streak`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val repo = buildRepo(todayRef = { today })

        repeat(20) {
            repo.recordPlaybackTick(
                elapsedSeconds = 10,
                profileId = "main",
                mediaId = "trailer-1",
                isPlaying = true,
                isTrailer = true,
                activityDate = today,
                nowToday = today,
            )
            repo.recordPlaybackTick(
                elapsedSeconds = 10,
                profileId = "main",
                mediaId = "movie-1",
                isPlaying = false,
                isTrailer = false,
                activityDate = today,
                nowToday = today,
            )
        }
        repo.flushPendingToDb(triggerSync = false)
        assertTrue(dao.getAllForUser("user-1").isEmpty())
        assertEquals(0, repo.refreshState().todaySeconds)
    }

    @Test
    fun `live pending seconds update streak state immediately without writing to room every second`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val repo = buildRepo(todayRef = { today })
        repo.startObserving()

        // 5 seconds is below FLUSH_INTERVAL_SECONDS (30s)
        repo.recordPlaybackTick(
            elapsedSeconds = 5,
            profileId = "main",
            mediaId = "movie-live",
            isPlaying = true,
            isTrailer = false,
            activityDate = today,
            nowToday = today,
        )
        delay(20)

        assertEquals(5, repo.streakState.value.todaySeconds)
        assertTrue(dao.getAllForUser("user-1").isEmpty())
    }

    @Test
    fun `network exception during sync is swallowed safely without crashing`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val remote = FakeRemoteClient().apply { throwOnSync = true }
        val repo = buildRepo(todayRef = { today }, remote = remote)

        dao.upsert(
            WatchActivityEntity(
                id = WatchActivityEntity.buildId("user-1", "device-phone", "main", StreakDateCodec.format(today)),
                userId = "user-1",
                deviceId = "device-phone",
                profileId = "main",
                activityDate = StreakDateCodec.format(today),
                watchSeconds = 180,
                isSynced = false,
            )
        )

        val result = repo.syncWithSupabase("user-1")
        assertTrue(result.isFailure)
        assertFalse(dao.getAllForUser("user-1").first().isSynced)
    }

    @Test
    fun `legacy per-profile local rows push merged as __account__ and do not double count after pull`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val todayStr = StreakDateCodec.format(today)
        val remote = FakeRemoteClient()
        val repo = buildRepo(deviceId = "device-phone", todayRef = { today }, remote = remote)

        dao.upsertAll(
            listOf(
                WatchActivityEntity(
                    id = WatchActivityEntity.buildId("user-1", "device-phone", "profile_1", todayStr),
                    userId = "user-1",
                    deviceId = "device-phone",
                    profileId = "profile_1",
                    activityDate = todayStr,
                    watchSeconds = 100,
                    isSynced = false,
                    clientUpdatedAtMs = 1000L,
                ),
                WatchActivityEntity(
                    id = WatchActivityEntity.buildId("user-1", "device-phone", "profile_2", todayStr),
                    userId = "user-1",
                    deviceId = "device-phone",
                    profileId = "profile_2",
                    activityDate = todayStr,
                    watchSeconds = 80,
                    isSynced = false,
                    clientUpdatedAtMs = 2000L,
                ),
            )
        )

        assertTrue(repo.syncWithSupabase("user-1").isSuccess)
        assertEquals(1, remote.pushedBatches.size)
        assertEquals(1, remote.pushedBatches.first().size)
        val pushed = remote.pushedBatches.first().first()
        assertEquals("__account__", pushed.profileId)
        assertEquals("device-phone", pushed.deviceId)
        assertEquals(180, pushed.watchSeconds)

        // All local rows marked synced and NO double counting after pull
        assertTrue(dao.getAllForUser("user-1").all { it.isSynced })
        val state = repo.refreshState()
        assertEquals(180, state.todaySeconds)
        assertTrue(state.isTodayCompleted)
    }
}
