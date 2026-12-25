package com.kuneplay.app.ui.onboarding

import com.kuneplay.app.data.preferences.CardScaleMode
import com.kuneplay.app.data.preferences.GlassStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingDefaultsTest {

    @Test
    fun `onboarding flow defines 5 categorized steps and expected quality options`() {
        assertEquals(5, OnboardingDefaults.TOTAL_STEPS)
        assertEquals(listOf("Auto", "4K", "1080p", "720p"), OnboardingDefaults.QUALITY_OPTIONS)
    }

    @Test
    fun `normalizeQuality preserves supported options and falls back to Auto`() {
        assertEquals("Auto", OnboardingDefaults.normalizeQuality(null))
        assertEquals("Auto", OnboardingDefaults.normalizeQuality(""))
        assertEquals("Auto", OnboardingDefaults.normalizeQuality("480p"))
        assertEquals("4K", OnboardingDefaults.normalizeQuality("4K"))
        assertEquals("1080p", OnboardingDefaults.normalizeQuality(" 1080p "))
        assertEquals("720p", OnboardingDefaults.normalizeQuality("720p"))
    }

    @Test
    fun `glass style and card scale defaults match look and feel controls`() {
        assertEquals(GlassStyle.LIQUID, GlassStyle.fromId(null))
        assertEquals(GlassStyle.FROSTED, GlassStyle.fromId(GlassStyle.FROSTED.id))
        assertEquals(setOf(GlassStyle.LIQUID, GlassStyle.FROSTED), GlassStyle.entries.toSet())
        assertEquals(CardScaleMode.FLAGSHIP, CardScaleMode.fromId(null))
    }
}
