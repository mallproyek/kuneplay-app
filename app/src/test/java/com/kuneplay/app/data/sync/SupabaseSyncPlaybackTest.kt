package com.kuneplay.app.data.sync

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.data.local.AppDatabase
import com.kuneplay.app.data.local.PlaybackHistoryDao
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import com.kuneplay.app.data.sync.supabase.SyncEfficiencyPolicy
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SupabaseSyncPlaybackTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: PlaybackHistoryDao

    @Before
    fun setUp() {
        val context: Application = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.playbackHistoryDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun makeEntity(
        profileId: String = "default_user",
        provider: String = "tmdb",
        mediaId: String = "100",
        season: Int? = 1,
        episode: Int? = 1,
        posMs: Long = 120_000L,
        durMs: Long = 2_400_000L,
        isCompleted: Boolean = false,
        isDismissed: Boolean = false,
        isDeleted: Boolean = false,
        isDirty: Boolean = false,
        lastWatchedTimestamp: Long = 1_700_000_000_000L,
        clientUpdatedAtMs: Long = 1_700_000_000_000L
    ) = PlaybackHistoryEntity(
        id = PlaybackHistoryEntity.buildId(provider, mediaId, season, episode, profileId),
        mediaId = mediaId,
        profileId = profileId,
        title = "Show $mediaId",
        episodeTitle = if (season != null) "S${season}E${episode}" else null,
        seasonNumber = season,
        episodeNumber = episode,
        posterUrl = null,
        backdropUrl = null,
        currentPositionMs = posMs,
        durationMs = durMs,
        isCompleted = isCompleted,
        lastWatchedTimestamp = lastWatchedTimestamp,
        provider = provider,
        mediaType = if (season != null) "TV_SERIES" else "MOVIE",
        isDismissedFromContinueWatching = isDismissed,
        isDirty = isDirty,
        isDeleted = isDeleted,
        clientUpdatedAtMs = clientUpdatedAtMs
    )

    @Test
    fun migratedRowWithZeroClientTimestampRejectsOlderRemoteRow() {
        val newerWatchTs = 1_700_050_000_000L
        val olderRemoteTs = 1_700_000_000_000L

        val effectiveLocalTs = SyncEfficiencyPolicy.effectiveLocalTimestampMs(
            clientUpdatedAtMs = 0L,
            lastWatchedTimestamp = newerWatchTs
        )
        assertEquals(newerWatchTs, effectiveLocalTs)

        assertFalse(
            SyncEfficiencyPolicy.shouldApplyRemotePlayback(
                localIsDirty = false,
                localIsDeleted = false,
                localIsDismissed = false,
                localClientUpdatedAtMs = effectiveLocalTs,
                localPositionMs = 900_000L,
                remoteIsDeleted = false,
                remoteIsDismissed = false,
                remoteLastWatchedTs = olderRemoteTs,
                remotePositionMs = 100_000L
            )
        )

        // Preserving watch timestamp on remote dismiss/delete prevents flattening episode order
        assertEquals(
            newerWatchTs,
            SyncEfficiencyPolicy.preservedWatchTimestampForRemote(
                localLastWatchedTimestamp = newerWatchTs,
                remoteLastWatchedTimestamp = olderRemoteTs + 60_000L,
                remoteIsDismissed = true,
                remoteIsDeleted = false
            )
        )
    }

    @Test
    fun clearContinueWatchingLeavesCompletedAndDeletedRowsCleanAndPreservesWatchTimestamps() = runBlocking {
        val active = makeEntity(mediaId = "active_show", isCompleted = false, isDeleted = false, lastWatchedTimestamp = 2_000L, clientUpdatedAtMs = 2_000L)
        val completed = makeEntity(mediaId = "done_show", isCompleted = true, isDeleted = false, lastWatchedTimestamp = 1_000L, clientUpdatedAtMs = 1_000L)
        val deleted = makeEntity(mediaId = "deleted_show", isCompleted = false, isDeleted = true, lastWatchedTimestamp = 500L, clientUpdatedAtMs = 500L)
        dao.upsertBatch(listOf(active, completed, deleted))

        val affectedIds = dao.getActiveContinueWatchingIds(provider = null, profileId = "default_user")
        assertEquals(listOf(active.id), affectedIds)

        dao.clearContinueWatching(provider = null, profileId = "default_user", now = 9_000L)

        val updatedActive = dao.getRawById(active.id)!!
        val updatedCompleted = dao.getRawById(completed.id)!!
        val updatedDeleted = dao.getRawById(deleted.id)!!

        assertTrue(updatedActive.isDismissedFromContinueWatching)
        assertTrue(updatedActive.isDirty)
        assertEquals(2_000L, updatedActive.lastWatchedTimestamp)
        assertEquals(9_000L, updatedActive.clientUpdatedAtMs)

        assertFalse(updatedCompleted.isDirty)
        assertFalse(updatedCompleted.isDismissedFromContinueWatching)
        assertEquals(1_000L, updatedCompleted.lastWatchedTimestamp)

        assertFalse(updatedDeleted.isDirty)
        assertFalse(updatedDeleted.isDismissedFromContinueWatching)
        assertEquals(500L, updatedDeleted.lastWatchedTimestamp)

        // Targeted undo restores only dismissed IDs without touching watch timestamp
        dao.undismissByIds(affectedIds, now = 10_000L)
        val restored = dao.getRawById(active.id)!!
        assertFalse(restored.isDismissedFromContinueWatching)
        assertEquals(2_000L, restored.lastWatchedTimestamp)
    }

    @Test
    fun rejectedLegacyDirtyRowMatchesNormalizedKeyAndClearsCleanly() = runBlocking {
        val legacyRow = PlaybackHistoryEntity(
            id = "legacy_primary_profile_TMDB_550",
            mediaId = "550",
            profileId = "primary_profile",
            title = "Fight Club",
            episodeTitle = null,
            seasonNumber = null,
            episodeNumber = null,
            posterUrl = null,
            backdropUrl = null,
            currentPositionMs = 500_000L,
            durationMs = 8_000_000L,
            isCompleted = false,
            lastWatchedTimestamp = 1_700_000_000_000L,
            provider = "TMDB",
            mediaType = "MOVIE",
            isDirty = true,
            clientUpdatedAtMs = 1_700_000_000_000L
        )
        dao.upsert(legacyRow)

        val pushedKey = SyncEfficiencyPolicy.normalizePlaybackKey(
            legacyRow.profileId,
            legacyRow.provider ?: "default",
            legacyRow.mediaId
        )
        val remoteNormalizedKey = SyncEfficiencyPolicy.normalizePlaybackKey(
            profileId = "default_user",
            provider = "tmdb",
            mediaId = "550"
        )
        assertEquals(pushedKey, remoteNormalizedKey)

        dao.markCleanExact(legacyRow.id, legacyRow.clientUpdatedAtMs)
        assertFalse(dao.getRawById(legacyRow.id)!!.isDirty)
    }

    @Test
    fun multiProfileIdsAndLatestQueriesStayStrictlyIsolated() = runBlocking {
        val defaultId = PlaybackHistoryEntity.buildId("tmdb", "1396", 1, 1, "default_user")
        val kidsId = PlaybackHistoryEntity.buildId("tmdb", "1396", 1, 1, "kids_profile")
        assertTrue(defaultId != kidsId)

        val defaultRow = makeEntity(profileId = "default_user", mediaId = "1396", posMs = 1_500_000L, lastWatchedTimestamp = 5_000L)
        dao.upsert(defaultRow)

        val kidsLatest = dao.observeLatestPlaybackForMedia("1396", "tmdb", "kids_profile").first()
        val kidsFallback = dao.getProgressForMediaAnyProvider("1396", 1, 1, "kids_profile")
        assertNull(kidsLatest)
        assertNull(kidsFallback)

        // Direct lookup returns default_user row, so profileId check blocks cross-profile leak
        val direct = dao.getProgress(defaultId)
        assertTrue(direct != null && direct.profileId != "kids_profile")
    }

    @Test
    fun rapidClearAndUndoSerializedWithMutexPreventsLostUndo() = runBlocking {
        val show1 = makeEntity(mediaId = "s1", lastWatchedTimestamp = 1_000L, clientUpdatedAtMs = 1_000L)
        val show2 = makeEntity(mediaId = "s2", lastWatchedTimestamp = 2_000L, clientUpdatedAtMs = 2_000L)
        dao.upsertBatch(listOf(show1, show2))

        val mutex = Mutex()
        var affectedIds: List<String> = emptyList()

        val clearJob = async {
            mutex.withLock {
                affectedIds = withContext(NonCancellable) {
                    val ids = dao.getActiveContinueWatchingIds(null, "default_user")
                    delay(40L)
                    dao.clearContinueWatching(null, "default_user", now = 5_000L)
                    ids
                }
            }
        }
        delay(10L)
        val undoJob = async {
            clearJob.cancel()
            mutex.withLock {
                if (affectedIds.isNotEmpty()) {
                    dao.undismissByIds(affectedIds, now = 6_000L)
                }
            }
        }

        runCatching { clearJob.await() }
        undoJob.await()

        assertFalse(dao.getRawById(show1.id)!!.isDismissedFromContinueWatching)
        assertFalse(dao.getRawById(show2.id)!!.isDismissedFromContinueWatching)
    }

    @Test
    fun observeLatestPlaybackForMediaPrefersNewerTimestampOverMatchingProvider() = runBlocking {
        val olderMatching = makeEntity(
            provider = "tmdb",
            mediaId = "77169",
            season = 2,
            episode = 5,
            lastWatchedTimestamp = 1_000L,
            clientUpdatedAtMs = 1_000L
        )
        val newerOtherProvider = makeEntity(
            provider = "stremio_addon",
            mediaId = "77169",
            season = 3,
            episode = 2,
            lastWatchedTimestamp = 2_000L,
            clientUpdatedAtMs = 2_000L
        )
        dao.upsertBatch(listOf(olderMatching, newerOtherProvider))

        val latest = dao.observeLatestPlaybackForMedia("77169", provider = "tmdb", profileId = "default_user").first()
        assertEquals(3, latest?.seasonNumber)
        assertEquals(2, latest?.episodeNumber)
    }
}
