package com.kuneplay.app.ui.player

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayerPlaybackSeekingTest {

    @Test
    fun testSeekableExtractorsFactoryProducesValidExtractors() {
        val factory = SeekableExtractorsFactory(durationUs = 60_000_000L, file = null)
        val extractors = factory.createExtractors()
        assertTrue("Extractors must not be empty", extractors.isNotEmpty())

        // Verify all extractors are wrapped in ForcedSeekableExtractorWrapper
        extractors.forEach { extractor ->
            assertTrue(
                "Extractor should be ForcedSeekableExtractorWrapper",
                extractor is ForcedSeekableExtractorWrapper
            )
        }
    }

    @Test
    fun testPlayerViewModelSeekingAndScrubbing() {
        val application = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = PlayerViewModel(application)

        // Initial state verification
        assertEquals(0L, viewModel.uiState.value.currentPositionMs)
        assertFalse(viewModel.uiState.value.isScrubbing)

        // 1. Scrub start
        viewModel.onScrubStart(15_000L)
        assertTrue(viewModel.uiState.value.isScrubbing)
        assertEquals(15_000L, viewModel.uiState.value.scrubPositionMs)

        // 2. Scrub progress
        viewModel.onScrubProgress(25_000L)
        assertEquals(25_000L, viewModel.uiState.value.scrubPositionMs)

        // 3. Scrub end -> triggers seekTo
        viewModel.onScrubEnd(25_000L)
        assertFalse(viewModel.uiState.value.isScrubbing)
        assertEquals(25_000L, viewModel.uiState.value.currentPositionMs)

        // 4. Relative seek forward +10s
        viewModel.seekRelative(10_000L)
        assertEquals(35_000L, viewModel.uiState.value.currentPositionMs)

        // 5. Relative seek rewind -20s
        viewModel.seekRelative(-20_000L)
        assertEquals(15_000L, viewModel.uiState.value.currentPositionMs)

        // 6. Absolute seekTo
        viewModel.seekTo(50_000L)
        assertEquals(50_000L, viewModel.uiState.value.currentPositionMs)

        // Clean up
        viewModel.onExitPlayer()
    }

    @Test
    fun testRapidDoubleTapSeekAccumulatesWithoutStalePositionRace() {
        val application = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val viewModel = PlayerViewModel(application)

        // Rapid double taps in succession (+10s, +10s, +10s)
        viewModel.seekRelative(10_000L)
        assertEquals(10_000L, viewModel.uiState.value.currentPositionMs)

        viewModel.seekRelative(10_000L)
        assertEquals(20_000L, viewModel.uiState.value.currentPositionMs)

        viewModel.seekRelative(10_000L)
        assertEquals(30_000L, viewModel.uiState.value.currentPositionMs)

        // Absolute seek overrides pending accumulator
        viewModel.seekTo(5_000L)
        assertEquals(5_000L, viewModel.uiState.value.currentPositionMs)

        viewModel.onExitPlayer()
    }

    @Test
    fun testPipControllerIsInPipModeHelper() {
        PipController.setInPipMode(true)
        assertTrue("PipController.isInPipMode() should return true", PipController.isInPipMode())

        PipController.setInPipMode(false)
        assertFalse("PipController.isInPipMode() should return false", PipController.isInPipMode())
    }

    @Test
    fun testVideoQualityOptionProperties() {
        val autoOption = VideoQualityOption(id = "auto", label = "Auto (Adaptive)", isAuto = true)
        assertTrue(autoOption.isAuto)
        assertEquals(-1, autoOption.groupIndex)
        assertEquals(-1, autoOption.trackIndex)
        assertNull(autoOption.bitrate)

        val trackOption = VideoQualityOption(
            id = "video_0_1",
            label = "1080p (6.5 Mbps)",
            height = 1080,
            bitrate = 6_500_000,
            groupIndex = 0,
            trackIndex = 1,
            isAuto = false
        )
        assertFalse(trackOption.isAuto)
        assertEquals(1080, trackOption.height)
        assertEquals(6_500_000, trackOption.bitrate)
        assertEquals(0, trackOption.groupIndex)
        assertEquals(1, trackOption.trackIndex)
    }
}
