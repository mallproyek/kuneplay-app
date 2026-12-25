package com.kuneplay.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerBrightnessHelperTest {

    @Test
    fun `resolveInitialPlayerBrightness returns null when unset or negative`() {
        val now = 1_700_000_000_000L
        assertNull(PlayerBrightnessHelper.resolveInitialPlayerBrightness(-1f, now - 1000L, now))
        assertNull(PlayerBrightnessHelper.resolveInitialPlayerBrightness(0.6f, 0L, now))
        assertNull(PlayerBrightnessHelper.resolveInitialPlayerBrightness(Float.NaN, now - 1000L, now))
    }

    @Test
    fun `resolveInitialPlayerBrightness restores override within sliding 2 hour window`() {
        val now = 1_700_000_000_000L
        val halfHourAgo = now - (30L * 60L * 1000L)
        val exactBoundary = now - PlayerBrightnessHelper.BRIGHTNESS_MEMORY_TTL_MS

        assertEquals(
            0.78f,
            PlayerBrightnessHelper.resolveInitialPlayerBrightness(0.78f, halfHourAgo, now)!!,
            0.0001f,
        )
        assertEquals(
            0.42f,
            PlayerBrightnessHelper.resolveInitialPlayerBrightness(0.42f, exactBoundary, now)!!,
            0.0001f,
        )
    }

    @Test
    fun `resolveInitialPlayerBrightness expires cleanly after 2 hours or clock rollback`() {
        val now = 1_700_000_000_000L
        val justExpired = now - PlayerBrightnessHelper.BRIGHTNESS_MEMORY_TTL_MS - 1L
        val futureClockRollback = now + 60_000L

        assertNull(PlayerBrightnessHelper.resolveInitialPlayerBrightness(0.85f, justExpired, now))
        assertNull(PlayerBrightnessHelper.resolveInitialPlayerBrightness(0.85f, futureClockRollback, now))
    }

    @Test
    fun `resolveInitialPlayerBrightness clamps extreme override bounds safely`() {
        val now = 1_700_000_000_000L
        assertEquals(
            PlayerBrightnessHelper.MIN_OVERRIDE_BRIGHTNESS,
            PlayerBrightnessHelper.resolveInitialPlayerBrightness(0.0f, now - 1000L, now)!!,
            0.0001f,
        )
        assertEquals(
            1.0f,
            PlayerBrightnessHelper.resolveInitialPlayerBrightness(1.4f, now - 1000L, now)!!,
            0.0001f,
        )
    }

    @Test
    fun `normalizeSystemBrightnessInt handles 255, 1023, and 4095 OEM scales accurately`() {
        assertEquals(0.50f, PlayerBrightnessHelper.normalizeSystemBrightnessInt(128, 255), 0.01f)
        assertEquals(0.50f, PlayerBrightnessHelper.normalizeSystemBrightnessInt(512, 1023), 0.01f)
        assertEquals(0.50f, PlayerBrightnessHelper.normalizeSystemBrightnessInt(2048, 4095), 0.01f)
        // If OEM max query fails (255) on a 4095 Xiaomi/OnePlus device, infer 4095 instead of saturating to 1.0
        assertEquals(0.75f, PlayerBrightnessHelper.normalizeSystemBrightnessInt(3071, 255), 0.01f)
        assertEquals(0.50f, PlayerBrightnessHelper.normalizeSystemBrightnessInt(-1, 255), 0.001f)
    }
}
