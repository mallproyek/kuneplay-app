package com.kuneplay.app.ui.details

import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.data.local.PlaybackHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackTargetLiveTvTest {

    @Test
    fun resolveActionState_returnsWatchLiveForLiveTv() {
        val history = PlaybackHistoryEntity(
            id = "default_user::default::live:stream1",
            mediaId = "live:stream1",
            title = "Sky News Live",
            episodeTitle = null,
            seasonNumber = null,
            episodeNumber = null,
            posterUrl = null,
            backdropUrl = null,
            mediaType = "LIVE_TV",
            currentPositionMs = 120_000L,
            durationMs = 0L,
            lastWatchedTimestamp = 1000L,
            isCompleted = false
        )

        val actionState = PlaybackTargetHelper.resolveActionState(
            history = history,
            mediaType = MediaType.LIVE_TV
        )

        assertTrue(actionState is PlaybackActionState.Play)
        assertEquals("Watch Live", actionState.label)
    }

    @Test
    fun resolveDetailsPlaybackTarget_returnsSingleLiveTargetWithoutResumePoint() {
        val liveDetail = MediaDetail(
            id = "live:espn",
            title = "ESPN Live",
            url = "stremio_type:channel",
            posterUrl = "https://example.com/espn.png",
            backdropUrl = null,
            type = MediaType.LIVE_TV,
            year = null,
            synopsis = "24/7 Live Sports",
            episodes = listOf(
                EpisodeItem(
                    id = "live:espn:stream",
                    title = "ESPN Live",
                    seasonNumber = 1,
                    episodeNumber = 1,
                    data = "live:espn:stream"
                )
            )
        )

        val (targetEp, resumeHistory) = PlaybackTargetHelper.resolveDetailsPlaybackTarget(
            detail = liveDetail,
            selectedSeason = 1,
            episodePlaybackMap = emptyMap(),
            latestPlayback = null
        )

        assertEquals("live:espn:stream", targetEp?.id)
        assertNull("Live TV channels must never have a resume history point", resumeHistory)
    }

    @Test
    fun resolveActionState_returnsPlayForNewMovie() {
        val actionState = PlaybackTargetHelper.resolveActionState(null, MediaType.MOVIE)
        assertTrue("Item without history should resolve to Play", actionState is PlaybackActionState.Play)
        assertEquals("Play", actionState.label)
    }

    @Test
    fun resolveActionState_returnsResumeForMovieInProgress() {
        val history = PlaybackHistoryEntity(
            id = "default_user::test::101",
            mediaId = "101",
            title = "Test Movie",
            episodeTitle = null,
            seasonNumber = null,
            episodeNumber = null,
            posterUrl = null,
            backdropUrl = null,
            currentPositionMs = 60_000L * 30,
            durationMs = 60_000L * 90
        )

        val actionState = PlaybackTargetHelper.resolveActionState(history, MediaType.MOVIE)
        assertTrue("Item with progress must resolve to Resume", actionState is PlaybackActionState.Resume)
        val resumeState = actionState as PlaybackActionState.Resume
        assertEquals("Resume", resumeState.label)
        assertEquals(60, resumeState.minutesLeft)
        assertEquals(0.333f, resumeState.progress, 0.01f)
    }

    @Test
    fun resolveActionState_returnsResumeWithEpisodeForSeries() {
        val history = PlaybackHistoryEntity(
            id = "default_user::test::202_s1_e1",
            mediaId = "202",
            title = "Visionquest",
            episodeTitle = "Pilot",
            seasonNumber = 1,
            episodeNumber = 1,
            posterUrl = null,
            backdropUrl = null,
            currentPositionMs = 60_000L * 15,
            durationMs = 60_000L * 67
        )

        val actionState = PlaybackTargetHelper.resolveActionState(history, MediaType.TV_SERIES)
        assertTrue(actionState is PlaybackActionState.Resume)
        val resumeState = actionState as PlaybackActionState.Resume
        assertEquals("Resume S1 E1", resumeState.label)
        assertEquals(52, resumeState.minutesLeft)
    }
}
