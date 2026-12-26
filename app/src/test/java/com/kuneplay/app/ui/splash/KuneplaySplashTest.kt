package com.kuneplay.app.ui.splash

import android.content.Context
import android.provider.Settings
import androidx.compose.ui.graphics.PathFillType
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KuneplaySplashTest {

    @Test
    fun logo_paths_parse_with_even_odd_fill_and_expected_letter_counts() {
        assertEquals(1024f, KuneplayLogoPaths.VIEWPORT, 0.001f)
        assertEquals(8, KuneplayLogoPaths.WORDMARK.size)
        assertEquals(9, KuneplayLogoPaths.DESCRIPTOR.size)

        val monogram = parseEvenOddLogoPath(KuneplayLogoPaths.MONOGRAM.d)
        assertEquals(PathFillType.EvenOdd, monogram.fillType)
        assertFalse(monogram.isEmpty)

        KuneplayLogoPaths.WORDMARK.forEach { letter ->
            val path = parseEvenOddLogoPath(letter.d)
            assertEquals(PathFillType.EvenOdd, path.fillType)
            assertFalse(path.isEmpty)
        }
        KuneplayLogoPaths.DESCRIPTOR.forEach { letter ->
            val path = parseEvenOddLogoPath(letter.d)
            assertEquals(PathFillType.EvenOdd, path.fillType)
            assertFalse(path.isEmpty)
        }
    }

    @Test
    fun timeline_matches_monogram_wordmark_descriptor_and_hold_sequence() {
        // Total ~1.6s (1.3s animated + 0.3s hold)
        assertEquals(1600f, SPLASH_TOTAL_DURATION_MS, 0.001f)
        assertEquals(300f, SPLASH_HOLD_DURATION_MS, 0.001f)

        // Monogram K: 0..600ms ease-out
        assertEquals(0f, computeMonogramRevealFraction(0f), 0.001f)
        val monoMid = computeMonogramRevealFraction(300f)
        assertTrue("Expected ease-out > 0.5 at midpoint, got $monoMid", monoMid > 0.5f && monoMid < 1f)
        assertEquals(1f, computeMonogramRevealFraction(600f), 0.001f)

        // Wordmark "Kuneplay": starts at 600ms, 45ms stagger
        assertEquals(0f, computeWordmarkLetterFrame(599f, 0).alpha, 0.001f)
        assertEquals(1f, computeWordmarkLetterFrame(599f, 0).riseFraction, 0.001f)
        assertEquals(0f, computeWordmarkLetterFrame(644f, 1).alpha, 0.001f)
        assertTrue(computeWordmarkLetterFrame(645f, 0).alpha > computeWordmarkLetterFrame(645f, 1).alpha)
        assertTrue(computeWordmarkLetterFrame(660f, 1).alpha > 0f)
        for (i in 0 until 8) {
            val held = computeWordmarkLetterFrame(1300f, i)
            assertEquals(1f, held.alpha, 0.001f)
            assertEquals(0f, held.riseFraction, 0.001f)
        }

        // Descriptor "STREAMING": starts at 900ms, 30ms stagger
        assertEquals(0f, computeDescriptorLetterAlpha(899f, 0), 0.001f)
        assertEquals(0f, computeDescriptorLetterAlpha(929f, 1), 0.001f)
        assertTrue(computeDescriptorLetterAlpha(960f, 0) > computeDescriptorLetterAlpha(960f, 8))
        for (i in 0 until 9) {
            assertEquals(1f, computeDescriptorLetterAlpha(1300f, i), 0.001f)
            assertEquals(1f, computeDescriptorLetterAlpha(1600f, i), 0.001f)
        }
    }

    @Test
    fun respects_android_animator_duration_scale_zero() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        assertTrue(isAnimatorDurationDisabled(context))

        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        assertFalse(isAnimatorDurationDisabled(context))
    }
}
