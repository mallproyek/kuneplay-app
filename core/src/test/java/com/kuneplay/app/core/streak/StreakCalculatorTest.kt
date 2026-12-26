package com.kuneplay.app.core.streak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StreakCalculatorTest {

    private val accountId = "user-123"
    private val today = LocalDate.of(2026, 12, 26)

    private fun record(
        date: LocalDate,
        seconds: Int,
        userId: String = accountId,
        deviceId: String = "device-a",
        profileId: String = "profile-1",
    ) = DailyWatchRecord(
        userId = userId,
        deviceId = deviceId,
        profileId = profileId,
        activityDate = date,
        watchSeconds = seconds,
    )

    @Test
    fun `threshold uses single 180 second constant boundary`() {
        assertEquals(180, STREAK_MIN_SECONDS)
        assertEquals(3, STREAK_MIN_MINUTES)

        val under = StreakCalculator.computeStreak(
            records = listOf(record(today, STREAK_MIN_SECONDS - 1)),
            today = today,
            accountUserId = accountId,
            isGuest = false,
        )
        assertEquals(0, under.currentStreak)
        assertEquals(0, under.longestStreak)
        assertFalse(under.isTodayCompleted)
        assertEquals(179, under.todaySeconds)

        val exact = StreakCalculator.computeStreak(
            records = listOf(record(today, STREAK_MIN_SECONDS)),
            today = today,
            accountUserId = accountId,
            isGuest = false,
        )
        assertEquals(1, exact.currentStreak)
        assertEquals(1, exact.longestStreak)
        assertTrue(exact.isTodayCompleted)
        assertEquals(STREAK_MIN_MINUTES, exact.todayMinutes)
        assertEquals(1f, exact.todayProgressFraction, 0.0001f)
    }

    @Test
    fun `consecutive days increment streak and yesterday keeps streak alive today`() {
        val records = listOf(
            record(today.minusDays(4), 180),
            record(today.minusDays(3), 240),
            record(today.minusDays(2), 300),
            record(today.minusDays(1), 180),
            record(today, 200),
        )
        val state = StreakCalculator.computeStreak(records, today, accountId, isGuest = false)
        assertEquals(5, state.currentStreak)
        assertEquals(5, state.longestStreak)
        assertTrue(state.isTodayCompleted)

        // Yesterday qualified, today only 60s -> streak still alive at 4 until 23:59
        val inProgressToday = StreakCalculator.computeStreak(
            records = records.dropLast(1) + record(today, 60),
            today = today,
            accountUserId = accountId,
            isGuest = false,
        )
        assertEquals(4, inProgressToday.currentStreak)
        assertEquals(4, inProgressToday.longestStreak)
        assertFalse(inProgressToday.isTodayCompleted)
        assertEquals(60, inProgressToday.todaySeconds)
        assertEquals(1, inProgressToday.todayMinutes)
    }

    @Test
    fun `missed day resets current streak to zero while preserving longest and next day counts as one`() {
        val beforeNextDay = listOf(
            record(today.minusDays(5), 200),
            record(today.minusDays(4), 200),
            record(today.minusDays(3), 200),
            record(today.minusDays(2), 200),
            // yesterday (today - 1) missed completely
        )
        val resetState = StreakCalculator.computeStreak(beforeNextDay, today, accountId, isGuest = false)
        assertEquals(0, resetState.currentStreak)
        assertEquals(4, resetState.longestStreak)
        assertFalse(resetState.isTodayCompleted)

        val resumedState = StreakCalculator.computeStreak(
            records = beforeNextDay + record(today, 180),
            today = today,
            accountUserId = accountId,
            isGuest = false,
        )
        assertEquals(1, resumedState.currentStreak)
        assertEquals(4, resumedState.longestStreak)
        assertTrue(resumedState.isTodayCompleted)
    }

    @Test
    fun `two devices on same account profile and date sum once and duplicate pulls are idempotent`() {
        val records = listOf(
            record(today, 90, deviceId = "phone", profileId = "main"),
            record(today, 90, deviceId = "tablet", profileId = "main"),
            // Duplicate smaller/equal entries simulating repeated pulls must NOT double-count
            record(today, 60, deviceId = "phone", profileId = "main"),
            record(today, 90, deviceId = "tablet", profileId = "main"),
        )
        val state = StreakCalculator.computeStreak(records, today, accountId, isGuest = false)
        assertEquals(180, state.todaySeconds)
        assertTrue(state.isTodayCompleted)
        assertEquals(1, state.currentStreak)
        assertEquals(1, state.longestStreak)
    }

    @Test
    fun `multiple profiles belonging to the same account combine per date`() {
        val records = listOf(
            record(today, 100, deviceId = "phone", profileId = "profile_1"),
            record(today, 80, deviceId = "phone", profileId = "profile_2"),
            // Another account's activity must be excluded
            record(today, 600, userId = "other-user", deviceId = "phone", profileId = "profile_1"),
        )
        val state = StreakCalculator.computeStreak(records, today, accountId, isGuest = false)
        assertEquals(180, state.todaySeconds)
        assertTrue(state.isTodayCompleted)
        assertEquals(1, state.currentStreak)
    }

    @Test
    fun `future dates are strictly ignored`() {
        val records = listOf(
            record(today.minusDays(1), 180),
            record(today.plusDays(1), 600),
            record(today.plusDays(5), 600),
        )
        assertTrue(StreakCalculator.isFutureDate(today.plusDays(1), today))
        assertFalse(StreakCalculator.isFutureDate(today, today))

        val totals = StreakCalculator.aggregateSecondsByDate(records, today, accountId)
        assertFalse(totals.containsKey(today.plusDays(1)))
        assertFalse(totals.containsKey(today.plusDays(5)))

        val state = StreakCalculator.computeStreak(records, today, accountId, isGuest = false)
        assertEquals(1, state.currentStreak)
        assertEquals(1, state.longestStreak)
        assertFalse(state.isTodayCompleted)
    }

    @Test
    fun `guest user always receives guest empty state`() {
        val records = listOf(
            record(today.minusDays(1), 600),
            record(today, 600),
        )
        val state = StreakCalculator.computeStreak(records, today, accountId, isGuest = true)
        assertEquals(StreakState.Guest, state)
        assertTrue(state.isGuest)
        assertTrue(state.isReady)
        assertEquals(0, state.currentStreak)
        assertEquals(0, state.longestStreak)
        assertEquals(0, state.todaySeconds)
        assertFalse(state.isTodayCompleted)
    }

    @Test
    fun `account sentinel row and legacy per-profile rows on same device do not double count`() {
        val records = listOf(
            record(today, 100, deviceId = "phone", profileId = "profile_1"),
            record(today, 80, deviceId = "phone", profileId = "profile_2"),
            record(today, 180, deviceId = "phone", profileId = ACCOUNT_WATCH_PROFILE_ID),
            // Separate device still adds normally
            record(today, 60, deviceId = "tablet", profileId = ACCOUNT_WATCH_PROFILE_ID),
        )
        val state = StreakCalculator.computeStreak(records, today, accountId, isGuest = false)
        assertEquals(240, state.todaySeconds)
        assertTrue(state.isTodayCompleted)
    }
}
