package com.kuneplay.app.ui.player

/**
 * Pure session-level playback progress guard enforcing invariants I1–I4 from the Issue #47 audit:
 * - Never persist or scrobble passive playback before a requested resume/seek actually lands.
 * - Never allow non-seekable / Range-failing cloud sources to overwrite canonical progress to 0:05.
 * - Never allow bogus short/discontinuation clips to save progress, mark complete, or trigger Up Next.
 * - Keep plausible shorter cuts safe (clamp seek target, require >=30s continuous play before completion).
 * - Keep cold-reopen -10s rewind strictly at restore time (never drift stored DB position backward).
 */
enum class ResumeGuardPhase {
    IDLE,
    SEEKING_RESUME,
    SEEKING_USER,
    LANDED,
    BLOCKED_UNSEEKABLE,
    BLOCKED_BOGUS_SHORT
}

enum class ClipDurationClass {
    NORMAL,
    PLAUSIBLE_SHORTER_CUT,
    BOGUS_SHORT
}

class SessionResumeGuard {
    var canonicalProgressMs: Long = 0L
        private set
    var expectedDurationMs: Long = 0L
        private set
    var coldResumeTargetMs: Long? = null
        private set
    var activeSeekTargetMs: Long? = null
        private set
    var phase: ResumeGuardPhase = ResumeGuardPhase.IDLE
        private set
    var clipClass: ClipDurationClass = ClipDurationClass.NORMAL
        private set
    var sourceContinuousPlayMs: Long = 0L
        private set
    var requiresContinuousPlayBeforeComplete: Boolean = false
        private set

    fun beginSession(
        savedPositionMs: Long,
        savedDurationMs: Long,
        metadataDurationMs: Long
    ) {
        val safeSaved = savedPositionMs.coerceAtLeast(0L)
        canonicalProgressMs = safeSaved
        expectedDurationMs = maxOf(savedDurationMs.coerceAtLeast(0L), metadataDurationMs.coerceAtLeast(0L))
        coldResumeTargetMs = if (safeSaved >= COLD_RESUME_BUFFER_MIN_MS) {
            (safeSaved - COLD_RESUME_REWIND_MS).coerceAtLeast(0L)
        } else {
            safeSaved.takeIf { it > 5_000L }
        }
        activeSeekTargetMs = coldResumeTargetMs
        phase = if (coldResumeTargetMs != null) ResumeGuardPhase.SEEKING_RESUME else ResumeGuardPhase.LANDED
        clipClass = ClipDurationClass.NORMAL
        sourceContinuousPlayMs = 0L
        requiresContinuousPlayBeforeComplete = false
    }

    fun updateExpectedDurationMs(metadataDurationMs: Long) {
        val candidate = metadataDurationMs.coerceAtLeast(0L)
        if (candidate > expectedDurationMs) {
            expectedDurationMs = candidate
        }
    }

    fun prepareSourceSwitch(requestedTargetMs: Long?) {
        sourceContinuousPlayMs = 0L
        clipClass = ClipDurationClass.NORMAL
        val target = requestedTargetMs?.takeIf { it > 5_000L }
        if (target != null && target > canonicalProgressMs) {
            canonicalProgressMs = target
        }
        coldResumeTargetMs = null
        activeSeekTargetMs = target
        phase = if (target != null) ResumeGuardPhase.SEEKING_RESUME else ResumeGuardPhase.LANDED
        requiresContinuousPlayBeforeComplete = false
    }

    fun classifyActiveDuration(
        actualDurationMs: Long,
        isLiveOrOffline: Boolean
    ): ClipDurationClass {
        if (isLiveOrOffline || actualDurationMs <= 0L) {
            clipClass = ClipDurationClass.NORMAL
            return clipClass
        }
        val expected = expectedDurationMs
        val isBogus = StreamDurationGuard.isSuspiciouslyShortDuration(
            actualDurationMs = actualDurationMs,
            expectedDurationMs = expected,
            isLiveOrOffline = false
        )
        if (isBogus) {
            clipClass = ClipDurationClass.BOGUS_SHORT
            phase = ResumeGuardPhase.BLOCKED_BOGUS_SHORT
            return clipClass
        }
        if (expected >= 5 * 60_000L && actualDurationMs < (expected * 0.95).toLong()) {
            clipClass = ClipDurationClass.PLAUSIBLE_SHORTER_CUT
            requiresContinuousPlayBeforeComplete = true
            return clipClass
        }
        clipClass = ClipDurationClass.NORMAL
        requiresContinuousPlayBeforeComplete = false
        return clipClass
    }

    /**
     * Clamps a seek target to a shorter cut's safe tail when switching between different durations.
     */
    fun clampTargetForDuration(targetMs: Long, actualDurationMs: Long): Long {
        if (targetMs <= 0L) return 0L
        if (actualDurationMs <= 0L) return targetMs
        return if (targetMs >= actualDurationMs - 30_000L) {
            (actualDurationMs - 30_000L).coerceAtLeast(0L)
        } else {
            targetMs
        }
    }

    fun onSeekClampedByEngine(actualPositionMs: Long) {
        if (clipClass == ClipDurationClass.BOGUS_SHORT) return
        val target = activeSeekTargetMs ?: return
        val tol = asymmetricToleranceMs(expectedDurationMs)
        if (target > 10_000L && actualPositionMs < target - tol) {
            phase = ResumeGuardPhase.BLOCKED_UNSEEKABLE
        }
    }

    fun onUserSeekRequested(targetMs: Long) {
        if (clipClass == ClipDurationClass.BOGUS_SHORT) return
        val safeTarget = targetMs.coerceAtLeast(0L)
        coldResumeTargetMs = null
        activeSeekTargetMs = safeTarget
        phase = ResumeGuardPhase.SEEKING_USER
    }

    fun restartFromBeginning() {
        coldResumeTargetMs = null
        activeSeekTargetMs = 0L
        canonicalProgressMs = 0L
        sourceContinuousPlayMs = 0L
        requiresContinuousPlayBeforeComplete = false
        if (clipClass != ClipDurationClass.BOGUS_SHORT) {
            phase = ResumeGuardPhase.LANDED
        }
    }

    /**
     * Updates state from real playback ticks. Returns true when a transition occurred that should
     * unlock saving or notify the user of an unseekable source.
     */
    fun onPlaybackPositionObserved(
        actualPositionMs: Long,
        actualDurationMs: Long,
        isPlaying: Boolean,
        deltaWallMs: Long,
        hasPassedReadySettle: Boolean
    ) {
        if (clipClass == ClipDurationClass.BOGUS_SHORT) {
            phase = ResumeGuardPhase.BLOCKED_BOGUS_SHORT
            return
        }
        val refDuration = maxOf(actualDurationMs, expectedDurationMs)
        val tol = asymmetricToleranceMs(refDuration)

        if (isPlaying && deltaWallMs > 0L && phase == ResumeGuardPhase.LANDED) {
            sourceContinuousPlayMs += deltaWallMs.coerceAtMost(2_000L)
        }

        when (phase) {
            ResumeGuardPhase.IDLE -> Unit
            ResumeGuardPhase.SEEKING_RESUME -> {
                val target = activeSeekTargetMs ?: 0L
                val clampedTarget = if (actualDurationMs > 0L) clampTargetForDuration(target, actualDurationMs) else target
                if (clampedTarget <= 5_000L || actualPositionMs >= clampedTarget - tol) {
                    phase = ResumeGuardPhase.LANDED
                    // On cold -10s resume, keep canonicalProgressMs untouched until player passes it
                    if (actualPositionMs > canonicalProgressMs) {
                        canonicalProgressMs = actualPositionMs
                    }
                    activeSeekTargetMs = null
                } else if (hasPassedReadySettle && actualPositionMs < clampedTarget - tol) {
                    phase = ResumeGuardPhase.BLOCKED_UNSEEKABLE
                }
            }
            ResumeGuardPhase.SEEKING_USER -> {
                val target = activeSeekTargetMs ?: 0L
                val clampedTarget = if (actualDurationMs > 0L) clampTargetForDuration(target, actualDurationMs) else target
                if (target <= 5_000L && actualPositionMs <= 10_000L) {
                    canonicalProgressMs = actualPositionMs.coerceAtLeast(0L)
                    activeSeekTargetMs = null
                    phase = ResumeGuardPhase.LANDED
                } else if (actualPositionMs >= clampedTarget - tol) {
                    canonicalProgressMs = actualPositionMs
                    activeSeekTargetMs = null
                    phase = ResumeGuardPhase.LANDED
                } else if (hasPassedReadySettle && target > 10_000L && actualPositionMs < clampedTarget - tol) {
                    phase = ResumeGuardPhase.BLOCKED_UNSEEKABLE
                }
            }
            ResumeGuardPhase.BLOCKED_UNSEEKABLE -> {
                // Only recover automatically if the user/engine actually reaches near canonicalProgressMs
                if (canonicalProgressMs <= 5_000L || actualPositionMs >= canonicalProgressMs - tol) {
                    phase = ResumeGuardPhase.LANDED
                    if (actualPositionMs > canonicalProgressMs) {
                        canonicalProgressMs = actualPositionMs
                    }
                    activeSeekTargetMs = null
                }
            }
            ResumeGuardPhase.LANDED -> {
                if (actualPositionMs > canonicalProgressMs) {
                    canonicalProgressMs = actualPositionMs
                }
            }
            ResumeGuardPhase.BLOCKED_BOGUS_SHORT -> Unit
        }
    }

    fun canPersistProgress(posMs: Long, isExplicitUserSave: Boolean = false): Boolean {
        if (clipClass == ClipDurationClass.BOGUS_SHORT) return false
        if (phase != ResumeGuardPhase.LANDED) return false
        if (posMs <= 0L) return false
        if (!isExplicitUserSave && canonicalProgressMs > 10_000L && posMs < canonicalProgressMs) {
            return false
        }
        return true
    }

    fun canTriggerScrobble(action: String): Boolean {
        if (clipClass == ClipDurationClass.BOGUS_SHORT) return false
        if (phase != ResumeGuardPhase.LANDED) return false
        if (action == "stop" && requiresContinuousPlayBeforeComplete && sourceContinuousPlayMs < SHORTER_CUT_COMPLETE_PLAY_MS) {
            return false
        }
        return true
    }

    fun canMarkCompleted(posMs: Long, durationMs: Long): Boolean {
        if (clipClass == ClipDurationClass.BOGUS_SHORT) return false
        if (phase != ResumeGuardPhase.LANDED) return false
        if (durationMs <= 0L) return false
        if (requiresContinuousPlayBeforeComplete && sourceContinuousPlayMs < SHORTER_CUT_COMPLETE_PLAY_MS) {
            return false
        }
        return posMs.toFloat() / durationMs.toFloat() >= COMPLETION_RATIO
    }

    fun canTriggerUpNextOrAutoAdvance(): Boolean {
        if (clipClass == ClipDurationClass.BOGUS_SHORT) return false
        if (phase != ResumeGuardPhase.LANDED) return false
        if (requiresContinuousPlayBeforeComplete && sourceContinuousPlayMs < SHORTER_CUT_COMPLETE_PLAY_MS) {
            return false
        }
        return true
    }

    fun resolveResumePositionForSwitch(
        pendingSeekTargetMs: Long?,
        playerPositionMs: Long?,
        liveProgressMs: Long
    ): Long {
        if (phase != ResumeGuardPhase.LANDED || clipClass == ClipDurationClass.BOGUS_SHORT) {
            return canonicalProgressMs.coerceAtLeast(0L)
        }
        return (
            pendingSeekTargetMs?.takeIf { it > 0L }
                ?: playerPositionMs?.takeIf { it > 0L }
                ?: liveProgressMs.takeIf { it > 0L }
                ?: canonicalProgressMs
            ).coerceAtLeast(0L)
    }

    fun recordConfirmedPosition(posMs: Long) {
        if (phase == ResumeGuardPhase.LANDED && posMs > canonicalProgressMs) {
            canonicalProgressMs = posMs
        }
    }

    companion object {
        const val COLD_RESUME_BUFFER_MIN_MS = 20_000L
        const val COLD_RESUME_REWIND_MS = 10_000L
        const val BACKWARD_DRIFT_GUARD_MS = 10_000L
        const val SHORTER_CUT_COMPLETE_PLAY_MS = 30_000L
        const val COMPLETION_RATIO = 0.90f

        fun asymmetricToleranceMs(durationMs: Long): Long {
            if (durationMs <= 0L) return 20_000L
            return ((durationMs * 3L) / 100L).coerceIn(20_000L, 60_000L)
        }
    }
}
