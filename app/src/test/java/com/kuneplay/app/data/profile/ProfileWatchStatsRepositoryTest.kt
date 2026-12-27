package com.kuneplay.app.data.profile

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.kuneplay.app.core.streak.DEFAULT_WATCH_DEVICE_ID
import com.kuneplay.app.core.streak.StreakDateCodec
import com.kuneplay.app.core.sync.supabase.CloudProfileWatchActivityItem
import com.kuneplay.app.data.local.AppDatabase
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
class ProfileWatchStatsRepositoryTest {

    private lateinit var db: AppDatabase

    private class FakeRemoteClient : ProfileWatchActivityRemoteClient {
        var shouldFailPush: Boolean = false
        var shouldFailPull: Boolean = false
        val pushedBatches = mutableListOf<List<CloudProfileWatchActivityItem>>()
        val serverRows = linkedMapOf<String, CloudProfileWatchActivityItem>()

        private fun key(item: CloudProfileWatchActivityItem) =
            "${item.userId}::${item.profileId}::${item.deviceId}::${item.activityDate}"

        override suspend fun pushBatch(items: List<CloudProfileWatchActivityItem>): Result<Unit> {
            if (shouldFailPush) return Result.failure(IOException("offline"))
            pushedBatches.add(items)
            for (item in items) {
                val k = key(item)
                val existing = serverRows[k]
                serverRows[k] = if (existing == null) item else item.copy(
                    watchSeconds = maxOf(existing.watchSeconds, item.watchSeconds),
                    clientUpdatedAtMs = maxOf(existing.clientUpdatedAtMs, item.clientUpdatedAtMs),
                )
            }
            return Result.success(Unit)
        }

        override suspend fun pullAll(userId: String): Result<List<CloudProfileWatchActivityItem>> {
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
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun buildRepo(
        deviceId: String = "device-phone",
        today: LocalDate,
        remote: FakeRemoteClient = FakeRemoteClient(),
        isGuest: Boolean = false,
        userId: String? = "user-1",
    ) = ProfileWatchStatsRepository(
        dao = db.profileWatchActivityDao(),
        playbackHistoryDao = db.playbackHistoryDao(),
        deviceIdProvider = { deviceId },
        todayProvider = { today },
        remoteClientProvider = { remote },
        isGuestProvider = { isGuest },
        activeUserIdProvider = { if (isGuest) null else userId },
        ioDispatcher = Dispatchers.Unconfined,
    )

    @Test
    fun `ticks accumulate per active profile and flush every 30 seconds`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val repo = buildRepo(today = today)

        repeat(2) {
            repo.recordPlaybackTick(
                elapsedSeconds = 10,
                profileId = "main",
                mediaId = "movie-1",
                isPlaying = true,
                isTrailer = false,
                activityDate = today,
                nowToday = today,
            )
        }
        assertEquals(20L, repo.observeStats("main").first().totalWatchSeconds)
        assertEquals(0, db.profileWatchActivityDao().getAllForUser("user-1").size)

        // Third tick reaches flush threshold (30s) in memory
        repo.recordPlaybackTick(
            elapsedSeconds = 10,
            profileId = "main",
            mediaId = "movie-1",
            isPlaying = true,
            isTrailer = false,
            activityDate = today,
            nowToday = today,
        )
        assertEquals(30L, repo.observeStats("main").first().totalWatchSeconds)

        repo.flushPendingToDb(triggerSync = false)
        val rows = db.profileWatchActivityDao().getAllForUser("user-1")
        assertEquals(1, rows.size)
        assertEquals(30, rows.first().watchSeconds)
        assertEquals("main", rows.first().profileId)
        assertEquals("2026-12-26", rows.first().activityDate)
        assertFalse(rows.first().isSynced)

        // Flush again with no pending buffer is a no-op (no double count)
        repo.flushPendingToDb(triggerSync = false)
        assertEquals(30, db.profileWatchActivityDao().getById(rows.first().id)?.watchSeconds)
        assertEquals(30L, repo.observeStats("main").first().totalWatchSeconds)
    }

    @Test
    fun `stats are scoped to the active profile only`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val repo = buildRepo(today = today)

        repo.recordPlaybackTick(10, "main", "m1", true, false, activityDate = today, nowToday = today)
        repo.recordPlaybackTick(10, "kids", "m2", true, false, activityDate = today, nowToday = today)
        repo.flushPendingToDb(triggerSync = false)

        assertEquals(10L, repo.observeStats("main").first().totalWatchSeconds)
        assertEquals(10L, repo.observeStats("kids").first().totalWatchSeconds)
        assertEquals(0L, repo.observeStats("other").first().totalWatchSeconds)
    }

    @Test
    fun `movies and episodes are counted once only when completed and not deleted`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val historyDao = db.playbackHistoryDao()
        fun row(
            id: String,
            mediaId: String,
            profileId: String = "main",
            season: Int? = null,
            episode: Int? = null,
            mediaType: String? = "MOVIE",
            completed: Boolean = true,
            deleted: Boolean = false,
        ) = PlaybackHistoryEntity(
            id = id,
            mediaId = mediaId,
            title = mediaId,
            episodeTitle = null,
            seasonNumber = season,
            episodeNumber = episode,
            posterUrl = null,
            backdropUrl = null,
            currentPositionMs = 0L,
            durationMs = 1000L,
            isCompleted = completed,
            provider = "test",
            mediaType = mediaType,
            profileId = profileId,
            isDeleted = deleted,
        )
        historyDao.upsertBatch(
            listOf(
                row("h1", "movie_1"),
                row("h1-duplicate", "movie_1"), // duplicate completed movie counts once
                row("h2", "movie_2", completed = false), // unfinished not counted
                row("h3", "movie_3", deleted = true), // tombstone not counted
                row("h4", "other_movie", profileId = "kids"), // other profile not counted
                row("h5", "series_1", season = 1, episode = 1, mediaType = "TV_SERIES"),
                row("h6", "series_1", season = 1, episode = 2, mediaType = "TV_SERIES"),
                row("h7", "series_1", season = 1, episode = 2, mediaType = "TV_SERIES"), // duplicate episode
                row("h8", "series_1", season = 2, episode = 1, mediaType = "TV_SERIES", completed = false),
            )
        )
        val repo = buildRepo(today = today)
        val stats = repo.observeStats("main").first()
        assertEquals(1, stats.moviesWatched)
        assertEquals(2, stats.episodesWatched)
        assertTrue(stats.isReady)
        assertFalse(stats.isGuest)
    }

    @Test
    fun `guest mode records nothing and reports guest stats`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val repo = buildRepo(today = today, isGuest = true, userId = null)

        repo.recordPlaybackTick(10, "main", "m1", true, false, isGuest = true, activityDate = today, nowToday = today)
        repo.recordPlaybackTick(10, "main", "m1", true, false, activityDate = today, nowToday = today)
        repo.flushPendingToDb(triggerSync = false)
        assertEquals(0, db.profileWatchActivityDao().getAllForUser("user-1").size)

        val stats = repo.observeStats("main").first()
        assertTrue(stats.isGuest)
        assertEquals(0L, stats.totalWatchSeconds)
    }

    @Test
    fun `ticks are ignored for trailing conditions and clamped to 1 through 10 seconds`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val tomorrow = today.plusDays(1)
        val repo = buildRepo(today = today)

        repo.recordPlaybackTick(5, "main", "m1", isPlaying = false, isTrailer = false, activityDate = today, nowToday = today)
        repo.recordPlaybackTick(5, "main", "m1", isPlaying = true, isTrailer = true, activityDate = today, nowToday = today)
        repo.recordPlaybackTick(5, "main", "m1", isPlaying = true, isTrailer = false, activityDate = tomorrow, nowToday = today)
        repo.recordPlaybackTick(0, "main", "m1", isPlaying = true, isTrailer = false, activityDate = today, nowToday = today)
        assertEquals(0L, repo.observeStats("main").first().totalWatchSeconds)

        repo.recordPlaybackTick(60, "main", "m1", isPlaying = true, isTrailer = false, activityDate = today, nowToday = today)
        assertEquals(10L, repo.observeStats("main").first().totalWatchSeconds)
        repo.flushPendingToDb(triggerSync = false)
        assertEquals(10, db.profileWatchActivityDao().getAllForUser("user-1").first().watchSeconds)
    }

    @Test
    fun `future dates are ignored on flush and remote pull`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val tomorrowStr = StreakDateCodec.format(today.plusDays(1))
        val remote = FakeRemoteClient()
        remote.serverRows["user-1::main::device-tablet::$tomorrowStr"] = CloudProfileWatchActivityItem(
            userId = "user-1",
            profileId = "main",
            deviceId = "device-tablet",
            activityDate = tomorrowStr,
            watchSeconds = 600,
            clientUpdatedAtMs = 100L,
        )
        val repo = buildRepo(today = today, remote = remote)
        assertTrue(repo.syncWithSupabase("user-1").isSuccess)
        assertEquals(0, db.profileWatchActivityDao().getAllForUser("user-1").size)
        assertEquals(0L, repo.observeStats("main").first().totalWatchSeconds)
    }

    @Test
    fun `sync merges devices with max per bucket without overwrite and keeps dirty rows on failure`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val todayStr = StreakDateCodec.format(today)
        val remote = FakeRemoteClient()
        remote.serverRows["user-1::main::device-tablet::$todayStr"] = CloudProfileWatchActivityItem(
            userId = "user-1",
            profileId = "main",
            deviceId = "device-tablet",
            activityDate = todayStr,
            watchSeconds = 90,
            clientUpdatedAtMs = 100L,
        )
        val repo = buildRepo(deviceId = "device-phone", today = today, remote = remote)
        repeat(3) {
            repo.recordPlaybackTick(10, "main", "m1", true, false, activityDate = today, nowToday = today)
        }
        repo.flushPendingToDb(triggerSync = false)

        // Offline sync fails -> row stays unsynced
        remote.shouldFailPush = true
        remote.shouldFailPull = true
        assertTrue(repo.syncWithSupabase("user-1").isFailure)
        assertFalse(db.profileWatchActivityDao().getAllForUser("user-1").first().isSynced)

        // Online sync pushes local and pulls older remote device row
        remote.shouldFailPush = false
        remote.shouldFailPull = false
        assertTrue(repo.syncWithSupabase("user-1").isSuccess)
        val rows = db.profileWatchActivityDao().getAllForUser("user-1")
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.isSynced })
        assertEquals(120L, repo.observeStats("main").first().totalWatchSeconds)

        // Repeated sync is idempotent
        assertTrue(repo.syncWithSupabase("user-1").isSuccess)
        assertEquals(120L, repo.observeStats("main").first().totalWatchSeconds)

        // Server with larger value wins via max merge
        remote.serverRows["user-1::main::device-phone::$todayStr"] = CloudProfileWatchActivityItem(
            userId = "user-1",
            profileId = "main",
            deviceId = "device-phone",
            activityDate = todayStr,
            watchSeconds = 300,
            clientUpdatedAtMs = 500L,
        )
        assertTrue(repo.syncWithSupabase("user-1").isSuccess)
        assertEquals(390L, repo.observeStats("main").first().totalWatchSeconds)
    }

    @Test
    fun `pending buffer is cleared on sign out and user switch`() = runBlocking {
        val today = LocalDate.of(2026, 12, 26)
        val repo = buildRepo(today = today)
        repo.recordPlaybackTick(10, "main", "m1", true, false, activityDate = today, nowToday = today)
        assertEquals(10L, repo.observeStats("main").first().totalWatchSeconds)

        repo.updateSessionContext(userId = "user-1", isGuest = true)
        assertEquals(0L, repo.observeStats("main").first().totalWatchSeconds)
        repo.updateSessionContext(userId = "user-1", isGuest = false)
        assertEquals(0L, repo.observeStats("main").first().totalWatchSeconds)
    }
}
