package com.kuneplay.app.ui.player.subtitles

import android.content.Context
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.data.preferences.PreferencesRepository
import com.kuneplay.app.ui.theme.SubtitleColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CaptionStyleConfigTest {

    private lateinit var repository: PreferencesRepository

    @Before
    fun setup() {
        val context: Context = ApplicationProvider.getApplicationContext()
        repository = PreferencesRepository.getInstance(context)
        runBlocking { repository.resetCaptionStyleDefaults() }
    }

    @Test
    fun allPresetsRoundTripThroughMatchingPresetAndPreservePlacement() {
        val customPlacement = CaptionStyleConfig(
            verticalPosition = CaptionVerticalPosition.TOP,
            horizontalAlign = CaptionHorizontalAlign.START,
            verticalOffsetPercent = 24
        )
        SubtitlePreset.entries.forEach { preset ->
            val applied = preset.toConfigPreservingPlacement(customPlacement)
            assertEquals(preset, SubtitlePreset.matchingPreset(applied))
            assertEquals(CaptionVerticalPosition.TOP, applied.verticalPosition)
            assertEquals(CaptionHorizontalAlign.START, applied.horizontalAlign)
            assertEquals(24, applied.verticalOffsetPercent)
        }
        val bespoke = CaptionStyleConfig(fontSizeSp = 27, color = "ROSE")
        assertNull(SubtitlePreset.matchingPreset(bespoke))
    }

    @Test
    fun resolveEffectiveCaptionAlignmentRespectsEmbeddedAssWhenDefaultAndOverridesWhenExplicit() {
        val defaultPlacement = CaptionStyleConfig()
        assertEquals(
            Alignment.TopCenter,
            resolveEffectiveCaptionAlignment(defaultPlacement, Alignment.TopCenter)
        )
        assertEquals(
            Alignment.BottomCenter,
            resolveEffectiveCaptionAlignment(defaultPlacement, null)
        )

        val explicitTopRight = CaptionStyleConfig(
            verticalPosition = CaptionVerticalPosition.TOP,
            horizontalAlign = CaptionHorizontalAlign.END
        )
        assertEquals(
            Alignment.TopEnd,
            resolveEffectiveCaptionAlignment(explicitTopRight, Alignment.BottomStart)
        )

        val explicitLowerLeft = CaptionStyleConfig(
            verticalPosition = CaptionVerticalPosition.LOWER_THIRD,
            horizontalAlign = CaptionHorizontalAlign.START
        )
        assertEquals(
            Alignment.BottomStart,
            resolveEffectiveCaptionAlignment(explicitLowerLeft, Alignment.TopCenter)
        )
        assertEquals(TextAlign.Start, CaptionHorizontalAlign.START.toTextAlign())
        assertEquals(TextAlign.Center, CaptionHorizontalAlign.CENTER.toTextAlign())
        assertEquals(TextAlign.End, CaptionHorizontalAlign.END.toTextAlign())
    }

    @Test
    fun subtitleColorsResolveAllSixPresetsAndFallbackSafely() {
        assertEquals(6, SubtitleColors.allPresets.size)
        assertEquals(SubtitleColors.White, SubtitleColors.resolve("white"))
        assertEquals(SubtitleColors.WarmCream, SubtitleColors.resolve("WARM_CREAM"))
        assertEquals(SubtitleColors.Yellow, SubtitleColors.resolve("YELLOW"))
        assertEquals(SubtitleColors.Cyan, SubtitleColors.resolve("cyan"))
        assertEquals(SubtitleColors.Green, SubtitleColors.resolve("GREEN"))
        assertEquals(SubtitleColors.Rose, SubtitleColors.resolve("ROSE"))
        assertEquals(SubtitleColors.White, SubtitleColors.resolve("UNKNOWN_HEX"))
    }

    @Test
    fun configClampsOutOfRangeNumericValuesSafely() {
        val extremeLow = CaptionStyleConfig(
            fontSizeSp = 4,
            backgroundOpacityPercent = -20,
            verticalOffsetPercent = -10
        )
        assertEquals(CaptionStyleConfig.MIN_FONT_SIZE_SP, extremeLow.safeFontSizeSp)
        assertEquals(0, extremeLow.safeBackgroundOpacityPercent)
        assertEquals(0, extremeLow.safeVerticalOffsetPercent)

        val extremeHigh = CaptionStyleConfig(
            fontSizeSp = 99,
            backgroundOpacityPercent = 180,
            verticalOffsetPercent = 95
        )
        assertEquals(CaptionStyleConfig.MAX_FONT_SIZE_SP, extremeHigh.safeFontSizeSp)
        assertEquals(100, extremeHigh.safeBackgroundOpacityPercent)
        assertEquals(CaptionStyleConfig.MAX_VERTICAL_OFFSET_PERCENT, extremeHigh.safeVerticalOffsetPercent)
    }

    @Test
    fun preferencesRepositoryPersistsClampsPresetsAndSyncsAllCaptionSettings() = runBlocking {
        // Set full custom style + placement + animation
        repository.setSubtitleSizeSp(50) // clamps to 34
        repository.setSubtitleColor("warm_cream")
        repository.setCaptionFontStyle(CaptionFontStyle.SERIF)
        repository.setCaptionBold(false)
        repository.setCaptionEdgeStyle(CaptionEdgeStyle.CRISP_OUTLINE)
        repository.setCaptionBackgroundStyle(CaptionBackgroundStyle.GLASS_PILL)
        repository.setCaptionBackgroundOpacity(74)
        repository.setCaptionAnimationStyle(CaptionAnimationStyle.OPTICAL_FOCUS)
        repository.setCaptionVerticalPosition(CaptionVerticalPosition.TOP)
        repository.setCaptionHorizontalAlign(CaptionHorizontalAlign.END)
        repository.setCaptionVerticalOffsetPercent(88) // clamps to 40

        val saved = repository.captionStyleConfig.first()
        assertEquals(34, saved.fontSizeSp)
        assertEquals("WARM_CREAM", saved.color)
        assertEquals(CaptionFontStyle.SERIF, saved.fontStyle)
        assertFalse(saved.isBold)
        assertEquals(CaptionEdgeStyle.CRISP_OUTLINE, saved.edgeStyle)
        assertEquals(CaptionBackgroundStyle.GLASS_PILL, saved.backgroundStyle)
        assertEquals(74, saved.backgroundOpacityPercent)
        assertEquals(CaptionAnimationStyle.OPTICAL_FOCUS, saved.animationStyle)
        assertEquals(CaptionVerticalPosition.TOP, saved.verticalPosition)
        assertEquals(CaptionHorizontalAlign.END, saved.horizontalAlign)
        assertEquals(40, saved.verticalOffsetPercent)
        assertTrue(saved.backgroundEnabled)
        assertTrue(saved.outlineEnabled)

        // Cloud sync export + reset + re-import round-trip
        val exported = repository.getAllSyncableSettings()
        repository.resetCaptionStyleDefaults()
        assertEquals(CaptionStyleConfig(), repository.captionStyleConfig.first())

        repository.applySyncableSettings(exported)
        val restored = repository.captionStyleConfig.first()
        assertEquals(saved, restored)

        // Applying a 1-tap preset updates visuals while preserving user placement!
        repository.applyCaptionPreset(SubtitlePreset.APPLE_GLASS)
        val afterPreset = repository.captionStyleConfig.first()
        assertEquals(SubtitlePreset.APPLE_GLASS, SubtitlePreset.matchingPreset(afterPreset))
        assertEquals(CaptionVerticalPosition.TOP, afterPreset.verticalPosition)
        assertEquals(CaptionHorizontalAlign.END, afterPreset.horizontalAlign)
        assertEquals(40, afterPreset.verticalOffsetPercent)

        // Legacy setters remain bidirectionally synced
        repository.setSubtitleBackgroundEnabled(false)
        assertEquals(CaptionBackgroundStyle.NONE, repository.captionStyleConfig.first().backgroundStyle)
        repository.setSubtitleOutline(false)
        assertEquals(CaptionEdgeStyle.NONE, repository.captionStyleConfig.first().edgeStyle)

        // Leave defaults clean for downstream tests
        repository.resetCaptionStyleDefaults()
    }
}
