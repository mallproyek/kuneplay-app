package com.kuneplay.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionResumeGuardTest {

    private val fortyFiveMinutesMs = 45 * 60_000L
    private val fortyEightMinutesMs = 48 * 60_000L
    private val fortyMinutesMs = 40 * 60_000L
    private val twentyFiveMinutesMs = 25 * 60_000L

    @Test
    fun nonSeekableSourceClampedToStartBlocksAllSavesScrobblesAndCompletion() {
        val guard = SessionResumeGuard()
        guard.beginSession(
            savedPositionMs = twentyFiveMinutesMs,
            savedDurationMs = fortyFiveMinutesMs,
            metadataDurationMs = fortyFiveMinutesMs
        )
        assertEquals(ResumeGuardPhase.SEEKING_RESUME, guard.phase)
        assertEquals(twentyFiveMinutesMs - 10_000L, guard.coldResumeTargetMs)

        // Engine clamps deferred seek back to 0:05
        guard.onSeekClampedByEngine(actualPositionMs = 5_000L)
        assertEquals(ResumeGuardPhase.BLOCKED_UNSEEKABLE, guard.phase)

        guard.onPlaybackPositionObserved(
            actualPositionMs = 15_000L,
            actualDurationMs = fortyFiveMinutesMs,
            isPlaying = true,
            deltaWallMs = 1_000L,
            hasPassedReadySettle = true
        )
        assertEquals(ResumeGuardPhase.BLOCKED_UNSEEKABLE, guard.phase)
        assertEquals(twentyFiveMinutesMs, guard.canonicalProgressMs)
        assertFalse(guard.canPersistProgress(15_000L))
        assertFalse(guard.canTriggerScrobble("start"))
        assertFalse(guard.canTriggerScrobble("pause"))
        assertFalse(guard.canTriggerScrobble("stop"))
        assertFalse(guard.canMarkCompleted(15_000L, fortyFiveMinutesMs))
        assertFalse(guard.canTriggerUpNextOrAutoAdvance())
    }

    @Test
    fun postSettleUnseekableDetectionBlocksEvenWithoutSeekClampedSignal() {
        val guard = SessionResumeGuard()
        guard.beginSession(
            savedPositionMs = twentyFiveMinutesMs,
            savedDurationMs = fortyFiveMinutesMs,
            metadataDurationMs = fortyFiveMinutesMs
        )
        guard.onPlaybackPositionObserved(
            actualPositionMs = 2_000L,
            actualDurationMs = fortyFiveMinutesMs,
            isPlaying = true,
            deltaWallMs = 500L,
            hasPassedReadySettle = true
        )
        assertEquals(ResumeGuardPhase.BLOCKED_UNSEEKABLE, guard.phase)
        assertFalse(guard.canPersistProgress(2_000L))
    }

    @Test
    fun vbrOvershootSeekUnlocksLandedWithAsymmetricTolerance() {
        val guard = SessionResumeGuard()
        guard.beginSession(
            savedPositionMs = twentyFiveMinutesMs,
            savedDurationMs = fortyFiveMinutesMs,
            metadataDurationMs = fortyFiveMinutesMs
        )

        // VBR byte-estimate overshoots 25:00 target to 25:45 (+45s)
        val landedPosMs = twentyFiveMinutesMs + 45_000L
        guard.onPlaybackPositionObserved(
            actualPositionMs = landedPosMs,
            actualDurationMs = fortyFiveMinutesMs,
            isPlaying = true,
            deltaWallMs = 500L,
            hasPassedReadySettle = true
        )

        assertEquals(ResumeGuardPhase.LANDED, guard.phase)
        assertEquals(landedPosMs, guard.canonicalProgressMs)
        assertTrue(guard.canPersistProgress(landedPosMs))
        assertTrue(guard.canTriggerScrobble("pause"))
    }

    @Test
    fun shorterCutClampsTargetDefersCompletionUntilThirtySecondsContinuousPlay() {
        val guard = SessionResumeGuard()
        guard.beginSession(
            savedPositionMs = 42 * 60_000L,
            savedDurationMs = fortyEightMinutesMs,
            metadataDurationMs = fortyEightMinutesMs
        )
        guard.prepareSourceSwitch(requestedTargetMs = 42 * 60_000L)

        val clipClass = guard.classifyActiveDuration(
            actualDurationMs = fortyMinutesMs,
            isLiveOrOffline = false
        )
        assertEquals(ClipDurationClass.PLAUSIBLE_SHORTER_CUT, clipClass)
        assertTrue(guard.requiresContinuousPlayBeforeComplete)

        val clampedTarget = guard.clampTargetForDuration(42 * 60_000L, fortyMinutesMs)
        assertEquals(fortyMinutesMs - 30_000L, clampedTarget)

        // Land at clamped tail (39:30 / 40:00 = 98.75%)
        guard.onPlaybackPositionObserved(
            actualPositionMs = clampedTarget,
            actualDurationMs = fortyMinutesMs,
            isPlaying = true,
            deltaWallMs = 500L,
            hasPassedReadySettle = true
        )
        assertEquals(ResumeGuardPhase.LANDED, guard.phase)
        assertFalse(guard.canMarkCompleted(clampedTarget, fortyMinutesMs))
        assertFalse(guard.canTriggerScrobble("stop"))
        assertFalse(guard.canTriggerUpNextOrAutoAdvance())

        // Accumulate 30 seconds of continuous playback in realistic 1s ticks
        repeat(30) {
            guard.onPlaybackPositionObserved(
                actualPositionMs = clampedTarget + (it + 1) * 1_000L.coerceAtMost(29_000L),
                actualDurationMs = fortyMinutesMs,
                isPlaying = true,
                deltaWallMs = 1_000L,
                hasPassedReadySettle = false
            )
        }
        assertTrue(guard.sourceContinuousPlayMs >= SessionResumeGuard.SHORTER_CUT_COMPLETE_PLAY_MS)
        assertTrue(guard.canMarkCompleted(fortyMinutesMs - 5_000L, fortyMinutesMs))
        assertTrue(guard.canTriggerScrobble("stop"))
        assertTrue(guard.canTriggerUpNextOrAutoAdvance())
    }

    @Test
    fun bogusNoticeClipBlocksEverythingEvenAfterFirstFailover() {
        val guard = SessionResumeGuard()
        guard.beginSession(
            savedPositionMs = twentyFiveMinutesMs,
            savedDurationMs = fortyFiveMinutesMs,
            metadataDurationMs = fortyFiveMinutesMs
        )
        // Simulate first failover into a 22s discontinuation notice clip
        guard.prepareSourceSwitch(requestedTargetMs = twentyFiveMinutesMs)
        val clipClass = guard.classifyActiveDuration(actualDurationMs = 22_000L, isLiveOrOffline = false)

        assertEquals(ClipDurationClass.BOGUS_SHORT, clipClass)
        assertEquals(ResumeGuardPhase.BLOCKED_BOGUS_SHORT, guard.phase)
        assertFalse(guard.canPersistProgress(22_000L))
        assertFalse(guard.canMarkCompleted(22_000L, 22_000L))
        assertFalse(guard.canTriggerScrobble("start"))
        assertFalse(guard.canTriggerScrobble("pause"))
        assertFalse(guard.canTriggerScrobble("stop"))
        assertFalse(guard.canTriggerUpNextOrAutoAdvance())

        // Even restarting or observing ticks must stay blocked on a bogus clip
        guard.restartFromBeginning()
        assertEquals(ResumeGuardPhase.BLOCKED_BOGUS_SHORT, guard.phase)
        guard.onPlaybackPositionObserved(
            actualPositionMs = 20_000L,
            actualDurationMs = 22_000L,
            isPlaying = true,
            deltaWallMs = 1_000L,
            hasPassedReadySettle = true
        )
        assertFalse(guard.canPersistProgress(20_000L))

        // Mid-length suspicious clip (< 50% of 45m runtime) is also rejected
        assertTrue(
            StreamDurationGuard.isSuspiciouslyShortDuration(
                actualDurationMs = 15 * 60_000L,
                expectedDurationMs = fortyFiveMinutesMs,
                isLiveOrOffline = false
            )
        )
    }

    @Test
    fun coldReopenRewindDoesNotDriftStoredPositionBackwardOnEarlyExit() {
        val guard = SessionResumeGuard()
        guard.beginSession(
            savedPositionMs = twentyFiveMinutesMs,
            savedDurationMs = fortyFiveMinutesMs,
            metadataDurationMs = fortyFiveMinutesMs
        )
        assertEquals(twentyFiveMinutesMs - 10_000L, guard.coldResumeTargetMs)

        // Landing at 24:50 unlocks LANDED while keeping canonicalProgressMs at 25:00
        guard.onPlaybackPositionObserved(
            actualPositionMs = twentyFiveMinutesMs - 10_000L,
            actualDurationMs = fortyFiveMinutesMs,
            isPlaying = true,
            deltaWallMs = 500L,
            hasPassedReadySettle = true
        )
        assertEquals(ResumeGuardPhase.LANDED, guard.phase)
        assertEquals(twentyFiveMinutesMs, guard.canonicalProgressMs)

        // Exiting at 24:50 or 24:56 must not overwrite 25:00 backward
        assertFalse(guard.canPersistProgress(twentyFiveMinutesMs - 10_000L))
        assertFalse(guard.canPersistProgress(twentyFiveMinutesMs - 4_000L))

        // Once user reaches 25:00+, saving resumes normally
        assertTrue(guard.canPersistProgress(twentyFiveMinutesMs))
        assertTrue(guard.canPersistProgress(twentyFiveMinutesMs + 5_000L))

        // Short saved progress (< 20s) does not apply a -10s rewind
        val shortGuard = SessionResumeGuard()
        shortGuard.beginSession(savedPositionMs = 8_000L, savedDurationMs = fortyFiveMinutesMs, metadataDurationMs = 0L)
        assertEquals(8_000L, shortGuard.coldResumeTargetMs)
    }

    @Test
    fun restartFromBeginningAndManualBackwardScrubUnlockOnlyWhenConfirmed() {
        val guard = SessionResumeGuard()
        guard.beginSession(
            savedPositionMs = twentyFiveMinutesMs,
            savedDurationMs = fortyFiveMinutesMs,
            metadataDurationMs = fortyFiveMinutesMs
        )
        guard.onSeekClampedByEngine(actualPositionMs = 2_000L)
        assertEquals(ResumeGuardPhase.BLOCKED_UNSEEKABLE, guard.phase)

        // Failed manual scrub to 10:00 that stays stuck at 0:02 must stay blocked
        guard.onUserSeekRequested(10 * 60_000L)
        assertEquals(ResumeGuardPhase.SEEKING_USER, guard.phase)
        guard.onPlaybackPositionObserved(
            actualPositionMs = 2_000L,
            actualDurationMs = fortyFiveMinutesMs,
            isPlaying = true,
            deltaWallMs = 500L,
            hasPassedReadySettle = true
        )
        assertEquals(ResumeGuardPhase.BLOCKED_UNSEEKABLE, guard.phase)
        assertEquals(twentyFiveMinutesMs, guard.canonicalProgressMs)
        assertFalse(guard.canPersistProgress(2_000L))

        // Confirmed manual backward scrub to 5:00 unlocks and lowers canonical progress
        guard.onUserSeekRequested(5 * 60_000L)
        guard.onPlaybackPositionObserved(
            actualPositionMs = 5 * 60_000L,
            actualDurationMs = fortyFiveMinutesMs,
            isPlaying = true,
            deltaWallMs = 500L,
            hasPassedReadySettle = true
        )
        assertEquals(ResumeGuardPhase.LANDED, guard.phase)
        assertEquals(5 * 60_000L, guard.canonicalProgressMs)
        assertTrue(guard.canPersistProgress(5 * 60_000L))

        // Explicit restartFromBeginning resets canonical progress to 0 and unlocks saves
        guard.restartFromBeginning()
        assertEquals(ResumeGuardPhase.LANDED, guard.phase)
        assertEquals(0L, guard.canonicalProgressMs)
        assertTrue(guard.canPersistProgress(5_000L))
    }

    @Test
    fun switchingThroughBrokenServerPreservesCanonicalPositionForThirdServer() {
        val guard = SessionResumeGuard()
        guard.beginSession(
            savedPositionMs = twentyFiveMinutesMs,
            savedDurationMs = fortyFiveMinutesMs,
            metadataDurationMs = fortyFiveMinutesMs
        )
        // Server A lands at 25:00
        guard.onPlaybackPositionObserved(
            actualPositionMs = twentyFiveMinutesMs,
            actualDurationMs = fortyFiveMinutesMs,
            isPlaying = true,
            deltaWallMs = 500L,
            hasPassedReadySettle = true
        )
        // Switch to broken Server B that starts at 0:02 and cannot seek
        guard.prepareSourceSwitch(requestedTargetMs = twentyFiveMinutesMs)
        guard.onSeekClampedByEngine(actualPositionMs = 2_000L)
        assertEquals(ResumeGuardPhase.BLOCKED_UNSEEKABLE, guard.phase)

        // Switching from broken Server B (liveProgress = 0:02) to Server C must keep 25:00
        val resumeForServerC = guard.resolveResumePositionForSwitch(
            pendingSeekTargetMs = null,
            playerPositionMs = 2_000L,
            liveProgressMs = 2_000L
        )
        assertEquals(twentyFiveMinutesMs, resumeForServerC)

        // Late metadata update must not clobber active LANDED or BLOCKED_BOGUS_SHORT state
        guard.updateExpectedDurationMs(fortyEightMinutesMs)
        assertEquals(fortyEightMinutesMs, guard.expectedDurationMs)
        assertEquals(ResumeGuardPhase.BLOCKED_UNSEEKABLE, guard.phase)
    }
}
