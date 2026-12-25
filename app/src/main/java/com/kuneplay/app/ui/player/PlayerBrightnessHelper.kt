package com.kuneplay.app.ui.player

import android.content.Context
import android.content.res.Resources
import android.provider.Settings

/**
 * Pure brightness utilities for Euthopiar's video player:
 * 1. Defaults strictly to System Brightness (`BRIGHTNESS_OVERRIDE_NONE`) on entry.
 * 2. Preserves an explicit user swipe adjustment across videos for a sliding 2-hour window,
 *    then cleanly expires back to System Brightness.
 * 3. Reads modern Android 11–16 `screen_brightness_float` and OEM integer scales
 *    (`255` / `1023` / `2047` / `4095`) so the very first brightness swipe never dims abruptly.
 */
object PlayerBrightnessHelper {
    const val BRIGHTNESS_MEMORY_TTL_MS: Long = 2L * 60L * 60L * 1000L // 2 hours
    const val MIN_OVERRIDE_BRIGHTNESS: Float = 0.01f
    const val MAX_OVERRIDE_BRIGHTNESS: Float = 1.0f

    /**
     * Returns the saved player brightness override (`0.01f..1.0f`) if it was updated within
     * [BRIGHTNESS_MEMORY_TTL_MS], or `null` if expired/unset (meaning use System Brightness).
     */
    fun resolveInitialPlayerBrightness(
        savedBrightness: Float,
        savedUpdatedAtMs: Long,
        nowMs: Long,
    ): Float? {
        if (!savedBrightness.isFinite() || savedBrightness < 0f) return null
        if (savedUpdatedAtMs <= 0L) return null
        val ageMs = nowMs - savedUpdatedAtMs
        if (ageMs < 0L || ageMs > BRIGHTNESS_MEMORY_TTL_MS) return null
        return savedBrightness.coerceIn(MIN_OVERRIDE_BRIGHTNESS, MAX_OVERRIDE_BRIGHTNESS)
    }

    /**
     * Normalizes an integer `Settings.System.SCREEN_BRIGHTNESS` reading using the device's
     * OEM maximum setting (`255`, `1023`, `2047`, `4095`, etc.) instead of assuming `255`.
     */
    fun normalizeSystemBrightnessInt(rawValue: Int, oemMax: Int): Float {
        if (rawValue < 0) return 0.5f
        val effectiveMax = when {
            oemMax in 100..65_535 && rawValue <= oemMax -> oemMax
            rawValue > 2047 -> 4095
            rawValue > 1023 -> 2047
            rawValue > 255 -> 1023
            else -> 255
        }
        return (rawValue.toFloat() / effectiveMax.toFloat()).coerceIn(0.05f, 1.0f)
    }

    /**
     * Reads the device's current system brightness as a `0.05f..1.0f` fraction.
     * Prefers Android 11+ `screen_brightness_float` to avoid OEM integer scale and
     * Adaptive Brightness mismatch drops on the first gesture swipe.
     */
    fun readCurrentSystemBrightnessFraction(context: Context): Float {
        val resolver = context.contentResolver
        val floatReading = runCatching {
            Settings.System.getFloat(resolver, "screen_brightness_float", -1f)
        }.getOrDefault(-1f)
        if (floatReading.isFinite() && floatReading in 0.001f..1.0f) {
            return floatReading.coerceIn(MIN_OVERRIDE_BRIGHTNESS, MAX_OVERRIDE_BRIGHTNESS)
        }

        val rawInt = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, -1)
        }.getOrDefault(-1)
        if (rawInt < 0) return 0.5f

        val oemMax = runCatching {
            val res = Resources.getSystem()
            val id = res.getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android")
            if (id != 0) res.getInteger(id) else 255
        }.getOrDefault(255)

        return normalizeSystemBrightnessInt(rawInt, oemMax)
    }
}
