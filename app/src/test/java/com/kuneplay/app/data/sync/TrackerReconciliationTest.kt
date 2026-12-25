package com.kuneplay.app.data.sync

import com.kuneplay.app.data.local.PlaybackHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackerReconciliationTest {

    private fun makeRow(
        mediaId: String = "77169",
        provider: String = "tmdb",
        season: Int? = 3,
        episode: Int? = 2,
        positionMs: Long = 900_000L,
        isCompleted: Boolean = false,
        isDismissed: Boolean = false,
        isDeleted: Boolean = false,
        lastWatchedTimestamp: Long = 1_700_000_000_000L,
        clientUpdatedAtMs: Long = 1_700_000_000_000L
    ) = PlaybackHistoryEntity(
        id = PlaybackHistoryEntity.buildId(provider, mediaId, season, episode, "default_user"),
        mediaId = mediaId,
        profileId = "default_user",
        title = "Cobra Kai",
        episodeTitle = "Ep $episode",
        seasonNumber = season,
        episodeNumber = episode,
        posterUrl = null,
        backdropUrl = null,
        currentPositionMs = positionMs,
        durationMs = 2_400_000L,
        lastWatchedTimestamp = lastWatchedTimestamp,
        isCompleted = isCompleted,
        provider = provider,
        mediaType = "TV_SERIES",
        isDismissedFromContinueWatching = isDismissed,
        isDirty = true,
        isDeleted = isDeleted,
        clientUpdatedAtMs = clientUpdatedAtMs
    )

    @Test
    fun laterLocalEpisodeBlocksOlderTraktEpisodeRollback() {
        val localS3E2 = makeRow(
            season = 3,
            episode = 2,
            isCompleted = false,
            lastWatchedTimestamp = 1_700_000_100_000L,
            clientUpdatedAtMs = 1_700_000_100_000L
        )
        val staleRemoteS2E5Ts = 1_700_000_000_000L

        assertTrue(
            TrackerReconciliationPolicy.hasNewerOrLaterEpisodeLocally(
                localRowsForShow = listOf(localS3E2),
                remoteSeason = 2,
                remoteEpisode = 5,
                remoteEventTsMs = staleRemoteS2E5Ts
            )
        )
    }

    @Test
    fun completedLaterEpisodeFromYearAgoAllowsNewerRewatch() {
        val oneYearMs = 365L * 24 * 60 * 60_000L
        val now = 1_750_000_000_000L
        val completedS5E10 = makeRow(
            season = 5,
            episode = 10,
            isCompleted = true,
            lastWatchedTimestamp = now - oneYearMs,
            clientUpdatedAtMs = now - oneYearMs
        )

        // Newer rewatch of S1E3 must NOT be blocked just because S5E10 was completed a year ago
        assertFalse(
            TrackerReconciliationPolicy.hasNewerOrLaterEpisodeLocally(
                localRowsForShow = listOf(completedS5E10),
                remoteSeason = 1,
                remoteEpisode = 3,
                remoteEventTsMs = now
            )
        )
        // MediaSyncManager passes episode-matched rows (empty for S1E3) to decidePlaybackPull
        assertEquals(
            TrackerReconciliationPolicy.PlaybackPullAction.APPLY_REMOTE,
            TrackerReconciliationPolicy.decidePlaybackPull(
                localRowsForMedia = emptyList(),
                remoteEventTsMs = now,
                remoteIsCompleted = false,
                isSyntheticPlaceholder = false
            )
        )
    }

    @Test
    fun historyPullPreservesWatchedEpochWithoutInflatingToNow() {
        val oldWatchedEpoch = 1_650_000_000_000L
        val preserved = TrackerReconciliationPolicy.preserveClientTimestamp(
            existingClientUpdatedAtMs = 0L,
            remoteWatchedEpochMs = oldWatchedEpoch
        )
        assertEquals(oldWatchedEpoch, preserved)

        // Existing newer metadata timestamp stays intact instead of jumping to current wall clock
        val existingNewerTs = 1_680_000_000_000L
        assertEquals(
            existingNewerTs,
            TrackerReconciliationPolicy.preserveClientTimestamp(
                existingClientUpdatedAtMs = existingNewerTs,
                remoteWatchedEpochMs = oldWatchedEpoch
            )
        )
    }

    @Test
    fun clockSkewGuardProtectsLocalDismissalAndDeletionWhenDeviceTrailsServer() {
        val localDismissTs = 1_700_000_000_000L
        val serverEvent3sAhead = localDismissTs + 3_000L
        val serverEvent6sAhead = localDismissTs + 6_000L

        val dismissedRow = makeRow(
            season = 2,
            episode = 5,
            isDismissed = true,
            lastWatchedTimestamp = localDismissTs - 60_000L,
            clientUpdatedAtMs = localDismissTs
        )
        assertEquals(
            TrackerReconciliationPolicy.PlaybackPullAction.SKIP_LOCAL_DELETED_OR_DISMISSED,
            TrackerReconciliationPolicy.decidePlaybackPull(
                localRowsForMedia = listOf(dismissedRow),
                remoteEventTsMs = serverEvent3sAhead,
                remoteIsCompleted = false,
                isSyntheticPlaceholder = false
            )
        )
        assertEquals(
            TrackerReconciliationPolicy.PlaybackPullAction.APPLY_REMOTE,
            TrackerReconciliationPolicy.decidePlaybackPull(
                localRowsForMedia = listOf(dismissedRow),
                remoteEventTsMs = serverEvent6sAhead,
                remoteIsCompleted = false,
                isSyntheticPlaceholder = false
            )
        )

        val deletedRow = makeRow(
            season = 2,
            episode = 5,
            isDeleted = true,
            lastWatchedTimestamp = localDismissTs - 60_000L,
            clientUpdatedAtMs = localDismissTs
        )
        assertEquals(
            TrackerReconciliationPolicy.PlaybackPullAction.SKIP_LOCAL_DELETED_OR_DISMISSED,
            TrackerReconciliationPolicy.decidePlaybackPull(
                localRowsForMedia = listOf(deletedRow),
                remoteEventTsMs = serverEvent3sAhead,
                remoteIsCompleted = false,
                isSyntheticPlaceholder = false
            )
        )
    }
}
