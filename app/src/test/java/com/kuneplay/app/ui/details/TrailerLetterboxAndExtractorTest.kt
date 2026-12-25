package com.kuneplay.app.ui.details

import com.kuneplay.app.core.trailer.InAppYouTubeExtractor
import com.kuneplay.app.core.trailer.TrailerPlaybackResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailerLetterboxAndExtractorTest {

    @Test
    fun testLetterboxDetectorCalculations() {
        assertEquals(1.0f, LetterboxDetector.zoomFor(0f), 0.001f)
        assertEquals(1.25f, LetterboxDetector.zoomFor(0.10f), 0.001f)
        assertTrue(LetterboxDetector.isSampleWindowOver(30_000L, 100_000L))
        assertFalse(LetterboxDetector.isSampleWindowOver(10_000L, 100_000L))
    }

    @Test
    fun testLetterboxTrackerStability() {
        val tracker = LetterboxTracker()
        assertNull(tracker.onSample(0.12f))
        assertNull(tracker.onSample(0.12f))
        assertNull(tracker.onSample(0.12f))
        val zoom = tracker.onSample(0.12f)
        assertNotNull("After 4 stable samples, zoom must be calculated", zoom)
        assertTrue("Zoom should be greater than 1 for letterboxed content", zoom!! > 1.0f)
    }

    @Test
    fun testInAppYouTubeExtractorVideoIdExtraction() {
        val extractor = InAppYouTubeExtractor()
        assertEquals("dQw4w9WgXcQ", extractor.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractor.extractVideoId("https://youtu.be/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractor.extractVideoId("https://www.youtube.com/embed/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractor.extractVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", extractor.extractVideoId("dQw4w9WgXcQ"))
    }

    @Test
    fun testTrailerCacheInvalidationHandlesEdgeUrls() {
        TrailerPlaybackResolver.invalidateCache("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        TrailerPlaybackResolver.invalidateCache("https://youtu.be/dQw4w9WgXcQ")
        TrailerPlaybackResolver.invalidateCache("")
        TrailerPlaybackResolver.clearCache()
    }

    @Test
    fun testLetterboxTrackerResolveSampleHandlesFullFrameAndBars() {
        val fullFrame = LetterboxTracker()
        assertNull(fullFrame.resolveSample(0f))
        assertNull(fullFrame.resolveSample(0f))
        assertEquals(1.0f, fullFrame.resolveSample(0f)!!, 0.001f)

        val boxed = LetterboxTracker()
        assertNull(boxed.resolveSample(0.12f))
        assertNull(boxed.resolveSample(0.12f))
        val zoom = boxed.resolveSample(0.12f)
        assertNotNull("After 3 stable samples, pre-reveal zoom must resolve", zoom)
        assertTrue("Expected zoom > 1.2 for 12% bars", zoom!! > 1.2f)
    }

    @Test
    fun testTrailerLetterboxCacheStoresAndClears() {
        TrailerLetterboxCache.clear()
        assertNull(TrailerLetterboxCache.get("https://youtu.be/abc"))
        TrailerLetterboxCache.put("https://youtu.be/abc", 1.33f)
        assertEquals(1.33f, TrailerLetterboxCache.get("https://youtu.be/abc")!!, 0.001f)
        TrailerLetterboxCache.put("https://youtu.be/bad", 0.5f)
        assertNull(TrailerLetterboxCache.get("https://youtu.be/bad"))
        TrailerLetterboxCache.remove("https://youtu.be/abc")
        assertNull(TrailerLetterboxCache.get("https://youtu.be/abc"))
    }
}
