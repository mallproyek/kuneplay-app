package com.kuneplay.app.core.streak

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * Single source of truth for Fase 9 streak threshold:
 * 3 minutes (180 seconds) total watching on a single local calendar day (00:00–23:59).
 */
const val STREAK_MIN_SECONDS = 180

const val STREAK_MIN_MINUTES = STREAK_MIN_SECONDS / 60

/**
 * Sentinel profile_id used by Supabase `watch_activity` PK `(user_id, device_id, activity_date)`
 * so streak seconds are stored per account per device (across all profiles).
 */
const val ACCOUNT_WATCH_PROFILE_ID = "__account__"

/**
 * Default device_id matching Supabase migration `001_watch_activity_device_column.sql`.
 */
const val DEFAULT_WATCH_DEVICE_ID = "default_device"

/**
 * Canonical account-level watch activity entry keyed by (userId, deviceId, profileId, activityDate).
 * Streak calculation aggregates all profiles and all devices belonging to the same account per date.
 */
data class DailyWatchRecord(
    val userId: String,
    val deviceId: String,
    val profileId: String,
    val activityDate: LocalDate,
    val watchSeconds: Int,
    val sessionsCount: Int = 1,
    val lastMediaId: String? = null,
    val isSynced: Boolean = false,
    val clientUpdatedAtMs: Long = 0L,
)

/**
 * Immutable UI/domain state for viewing streaks.
 */
data class StreakState(
    val currentStreak: Int = 0,
    val longestStreak: Int = 0,
    val todaySeconds: Int = 0,
    val isTodayCompleted: Boolean = false,
    val isGuest: Boolean = false,
    val isReady: Boolean = false,
    val minSecondsRequired: Int = STREAK_MIN_SECONDS,
) {
    val todayMinutes: Int
        get() = (todaySeconds.coerceAtLeast(0) / 60).coerceAtMost(minSecondsRequired / 60)

    val todayProgressFraction: Float
        get() = if (minSecondsRequired <= 0) {
            1f
        } else {
            (todaySeconds.coerceAtLeast(0).toFloat() / minSecondsRequired.toFloat()).coerceIn(0f, 1f)
        }

    companion object {
        val Loading = StreakState(isReady = false)
        val Guest = StreakState(
            currentStreak = 0,
            longestStreak = 0,
            todaySeconds = 0,
            isTodayCompleted = false,
            isGuest = true,
            isReady = true,
        )
    }
}

object StreakDateCodec {
    private val formatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun format(date: LocalDate): String = date.format(formatter)

    fun parse(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim().take(10)
        return try {
            LocalDate.parse(trimmed, formatter)
        } catch (_: DateTimeParseException) {
            null
        }
    }
}

object StreakCalculator {

    /**
     * Rejects any date strictly after [today] in the user's local calendar.
     */
    fun isFutureDate(date: LocalDate, today: LocalDate): Boolean = date.isAfter(today)

    /**
     * Deduplicates records idempotently by (userId, deviceId, profileId, activityDate) taking
     * the maximum recorded seconds, then combines per (userId, deviceId, activityDate) using
     * `max(accountRow, sum(perProfileRows))` so legacy per-profile rows and synced `__account__`
     * rows are never double-counted, and finally sums across ALL devices per calendar date.
     * Any future date relative to [today] is strictly ignored.
     */
    fun aggregateSecondsByDate(
        records: List<DailyWatchRecord>,
        today: LocalDate,
        accountUserId: String? = null,
    ): Map<LocalDate, Int> {
        if (records.isEmpty()) return emptyMap()

        data class ProfileRecordKey(
            val userId: String,
            val deviceId: String,
            val profileId: String,
            val date: LocalDate,
        )

        data class DeviceDateKey(
            val userId: String,
            val deviceId: String,
            val date: LocalDate,
        )

        val dedupedMax = HashMap<ProfileRecordKey, Int>()
        for (record in records) {
            if (accountUserId != null && record.userId != accountUserId) continue
            if (record.userId.isBlank()) continue
            if (isFutureDate(record.activityDate, today)) continue
            val safeSeconds = record.watchSeconds.coerceAtLeast(0)
            if (safeSeconds == 0) continue

            val key = ProfileRecordKey(
                userId = record.userId,
                deviceId = record.deviceId.trim().ifBlank { DEFAULT_WATCH_DEVICE_ID },
                profileId = record.profileId.trim().ifBlank { ACCOUNT_WATCH_PROFILE_ID },
                date = record.activityDate,
            )
            val prev = dedupedMax[key] ?: 0
            if (safeSeconds > prev) {
                dedupedMax[key] = safeSeconds
            }
        }

        val accountRowByDeviceDate = HashMap<DeviceDateKey, Int>()
        val perProfileSumByDeviceDate = HashMap<DeviceDateKey, Long>()
        for ((key, seconds) in dedupedMax) {
            val deviceDateKey = DeviceDateKey(key.userId, key.deviceId, key.date)
            if (key.profileId == ACCOUNT_WATCH_PROFILE_ID) {
                val prev = accountRowByDeviceDate[deviceDateKey] ?: 0
                if (seconds > prev) {
                    accountRowByDeviceDate[deviceDateKey] = seconds
                }
            } else {
                perProfileSumByDeviceDate[deviceDateKey] =
                    (perProfileSumByDeviceDate[deviceDateKey] ?: 0L) + seconds.toLong()
            }
        }

        val allDeviceDateKeys = HashSet<DeviceDateKey>()
        allDeviceDateKeys.addAll(accountRowByDeviceDate.keys)
        allDeviceDateKeys.addAll(perProfileSumByDeviceDate.keys)

        val totalsByDate = HashMap<LocalDate, Int>()
        for (ddKey in allDeviceDateKeys) {
            val accountSeconds = (accountRowByDeviceDate[ddKey] ?: 0).toLong()
            val legacySumSeconds = perProfileSumByDeviceDate[ddKey] ?: 0L
            val deviceSeconds = maxOf(accountSeconds, legacySumSeconds)
            val prevTotal = (totalsByDate[ddKey.date] ?: 0).toLong()
            totalsByDate[ddKey.date] = (prevTotal + deviceSeconds)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
        }
        return totalsByDate
    }

    /**
     * Computes account-level streak state from local + synced records.
     *
     * Rules:
     * - Guest accounts have no streak ([StreakState.Guest]).
     * - A calendar day qualifies when combined seconds across all profiles & devices >= [minSecondsRequired].
     * - Consecutive qualifying days increment [StreakState.currentStreak].
     * - Missing a full day resets [StreakState.currentStreak] to 0; [StreakState.longestStreak] is preserved.
     * - Future dates (> [today]) are strictly ignored.
     * - If yesterday qualified and today has not yet reached [minSecondsRequired], the active streak
     *   stays alive until today ends at 23:59.
     */
    fun computeStreak(
        records: List<DailyWatchRecord>,
        today: LocalDate,
        accountUserId: String?,
        isGuest: Boolean,
        minSecondsRequired: Int = STREAK_MIN_SECONDS,
    ): StreakState {
        if (isGuest || accountUserId.isNullOrBlank()) {
            return StreakState.Guest
        }

        val totalsByDate = aggregateSecondsByDate(
            records = records,
            today = today,
            accountUserId = accountUserId,
        )
        val todaySeconds = totalsByDate[today] ?: 0
        val isTodayCompleted = todaySeconds >= minSecondsRequired

        val qualifyingDates = totalsByDate.entries
            .asSequence()
            .filter { (_, secs) -> secs >= minSecondsRequired }
            .map { (date, _) -> date }
            .sorted()
            .toList()

        if (qualifyingDates.isEmpty()) {
            return StreakState(
                currentStreak = 0,
                longestStreak = 0,
                todaySeconds = todaySeconds,
                isTodayCompleted = false,
                isGuest = false,
                isReady = true,
                minSecondsRequired = minSecondsRequired,
            )
        }

        // Longest streak across all qualifying dates
        var longest = 1
        var run = 1
        for (i in 1 until qualifyingDates.size) {
            if (qualifyingDates[i] == qualifyingDates[i - 1].plusDays(1)) {
                run++
                if (run > longest) longest = run
            } else if (qualifyingDates[i] != qualifyingDates[i - 1]) {
                run = 1
            }
        }

        // Current streak anchored at today (if qualified) or yesterday (still in progress today)
        val qualifyingSet = qualifyingDates.toHashSet()
        val anchor: LocalDate? = when {
            isTodayCompleted -> today
            today.minusDays(1) in qualifyingSet -> today.minusDays(1)
            else -> null
        }

        var current = 0
        if (anchor != null) {
            var cursor: LocalDate = anchor
            while (cursor in qualifyingSet) {
                current++
                cursor = cursor.minusDays(1)
            }
        }

        return StreakState(
            currentStreak = current,
            longestStreak = maxOf(longest, current),
            todaySeconds = todaySeconds,
            isTodayCompleted = isTodayCompleted,
            isGuest = false,
            isReady = true,
            minSecondsRequired = minSecondsRequired,
        )
    }
}
