package com.kuneplay.app.core.gifts

import kotlin.math.max

data class ClockAnchor(
    val lastKnownServerNowMs: Long = 0L,
    val lastKnownWallMs: Long = 0L,
    val lastElapsedRealtimeMs: Long = 0L,
)

data class ClockEvaluation(
    val effectiveNowMs: Long,
    val isClockTampered: Boolean,
    val isOfflineGraceExpired: Boolean,
    val needsServerRefresh: Boolean,
)

object GiftClockGuard {
    const val ROLLBACK_TOLERANCE_MS = 2 * 60 * 1000L

    fun evaluate(
        anchor: ClockAnchor,
        currentWallMs: Long,
        currentElapsedRealtimeMs: Long,
        receiptIatMs: Long,
        receiptRefreshAfterMs: Long?,
        receiptExpMs: Long?,
    ): ClockEvaluation {
        val wallRolledBack =
            (anchor.lastKnownWallMs > 0L && currentWallMs + ROLLBACK_TOLERANCE_MS < anchor.lastKnownWallMs) ||
                (receiptIatMs > 0L && currentWallMs + ROLLBACK_TOLERANCE_MS < receiptIatMs)

        val monotonicEstimate = if (
            anchor.lastKnownServerNowMs > 0L &&
            anchor.lastElapsedRealtimeMs > 0L &&
            currentElapsedRealtimeMs >= anchor.lastElapsedRealtimeMs
        ) {
            anchor.lastKnownServerNowMs + (currentElapsedRealtimeMs - anchor.lastElapsedRealtimeMs)
        } else {
            0L
        }

        val effectiveNowMs = max(
            currentWallMs,
            max(monotonicEstimate, max(anchor.lastKnownServerNowMs, receiptIatMs))
        )

        val offlineExpired = receiptExpMs != null && effectiveNowMs >= receiptExpMs
        val needsRefresh = offlineExpired ||
            wallRolledBack ||
            (receiptRefreshAfterMs != null && effectiveNowMs >= receiptRefreshAfterMs)

        return ClockEvaluation(
            effectiveNowMs = effectiveNowMs,
            isClockTampered = wallRolledBack,
            isOfflineGraceExpired = offlineExpired,
            needsServerRefresh = needsRefresh,
        )
    }
}
