package com.kuneplay.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerResolutionAndHudTest {

    @Test
    fun decodedDimensionsOverrideMisleadingBrandAndSizeStrings() {
        val badge = resolveAccurateResolutionBadge(
            decodedWidth = 1920,
            decodedHeight = 1080,
            selectedQualityHeight = 0,
            fallbackMeta = "4KHDHub 1440MB 2K"
        )
        assertEquals("1080p", badge)
    }

    @Test
    fun brandNoiseAndFileSizeDoNotTrigger4kOr1440pFallback() {
        val badge = resolveAccurateResolutionBadge(
            decodedWidth = 0,
            decodedHeight = 0,
            selectedQualityHeight = 0,
            fallbackMeta = "4KHDHub • 1080p • 1440MB"
        )
        assertEquals("1080p", badge)
    }

    @Test
    fun cinemaScope1920x800Reports1080pAnd3840x1600Reports4k() {
        assertEquals(
            "1080p",
            resolveAccurateResolutionBadge(decodedWidth = 1920, decodedHeight = 800)
        )
        assertEquals(
            "4K",
            resolveAccurateResolutionBadge(decodedWidth = 3840, decodedHeight = 1600)
        )
    }

    @Test
    fun underscoreTrackIdsStillParseCleanlyWhileBlockingBrandNoise() {
        assertEquals(720, parseResolutionHeightFromMeta("stream_720p"))
        assertEquals(1080, parseResolutionHeightFromMeta("4KHDHub_1080p_1440MB"))
    }
}
