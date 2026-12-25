package com.kuneplay.app.data.recommender

import androidx.compose.runtime.Immutable

/**
 * Context payload passed from Search or Media Details when jumping into the AI Recommender.
 */
@Immutable
data class PendingRecommenderLaunch(
    val seed: SeedMediaItem? = null,
    val whisperPrompt: String? = null,
    val autoCurate: Boolean = false,
)

/**
 * Single-consumption atomic launch handoff holder for cross-screen AI Recommender jumps.
 */
object RecommenderLaunchIntent {
    private val lock = Any()

    @Volatile
    private var pending: PendingRecommenderLaunch? = null

    fun setPending(launch: PendingRecommenderLaunch) {
        synchronized(lock) {
            pending = launch
        }
    }

    fun consumePending(): PendingRecommenderLaunch? =
        synchronized(lock) {
            val current = pending
            pending = null
            current
        }

    fun clear() {
        synchronized(lock) {
            pending = null
        }
    }
}
