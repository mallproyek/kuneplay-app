package com.kuneplay.app.ui.player

import com.kuneplay.app.core.streams.StreamItem
import com.kuneplay.app.ui.details.downloads.BatchPreferredQuality
import com.kuneplay.app.ui.details.downloads.DownloadTokens
import com.kuneplay.app.ui.details.downloads.toKeyedStreamItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityPreferenceTest {

    @Test
    fun qualityPreferenceHeight_mapsAllSupportedResolutions() {
        assertEquals(360, qualityPreferenceHeight("360p"))
        assertEquals(480, qualityPreferenceHeight("480p"))
        assertEquals(720, qualityPreferenceHeight("720p"))
        assertEquals(1080, qualityPreferenceHeight("1080p"))
        assertEquals(1440, qualityPreferenceHeight("1440p"))
        assertEquals(1440, qualityPreferenceHeight("2K"))
        assertEquals(2160, qualityPreferenceHeight("4K"))
        assertEquals(2160, qualityPreferenceHeight("2160p"))
        assertEquals(1080, qualityPreferenceHeight("Auto"))

        assertNull(explicitQualityPreferenceHeight("Auto"))
        assertNull(explicitQualityPreferenceHeight(""))
        assertEquals(480, explicitQualityPreferenceHeight("480p"))
    }

    @Test
    fun streamHeightFromMetadata_respectsExplicitNumbersOverNoiseTags() {
        assertEquals(480, streamHeightFromMetadata("480p HDTV"))
        assertEquals(480, streamHeightFromMetadata("480p HDRip"))
        assertEquals(480, streamHeightFromMetadata("480p HDR"))
        assertEquals(480, streamHeightFromMetadata("HDR", fallbackName = "Show.S01E01.480p.WEB"))
        assertEquals(1080, streamHeightFromMetadata("1080p SDR"))
        assertEquals(1080, streamHeightFromMetadata(null, fallbackName = "4KHDHub.1080p.WEB-DL"))
        assertEquals(0, streamHeightFromMetadata(null, fallbackName = "Movie.1440MB.2kbps.AAC"))
        assertEquals(720, streamHeightFromMetadata("HD"))
        assertEquals(480, streamHeightFromMetadata("SD"))
        assertEquals(2160, streamHeightFromMetadata("4K HDR"))
    }

    @Test
    fun batchQuality_initializesFromDefaultQuality() {
        assertEquals(BatchPreferredQuality.Q_480P, BatchPreferredQuality.fromDefaultQuality("480p"))
        assertEquals(BatchPreferredQuality.Q_720P, BatchPreferredQuality.fromDefaultQuality("720p"))
        assertEquals(BatchPreferredQuality.Q_1080P, BatchPreferredQuality.fromDefaultQuality("1080p"))
        assertEquals(BatchPreferredQuality.BEST, BatchPreferredQuality.fromDefaultQuality("Auto"))
    }

    private fun torrent(name: String, quality: String, seeds: Int) = StreamItem(
        name = name,
        quality = quality,
        seeders = seeds,
        sourceName = "Torrentio",
        addonName = "Torrentio",
        addonId = "t-$name",
        magnetUrl = "magnet:?xt=urn:btih:$name"
    )

    private fun direct(name: String, quality: String) = StreamItem(
        name = name,
        quality = quality,
        sourceName = "SuperStream",
        addonName = "SuperStream",
        addonId = "d-$name",
        url = "https://cdn.example.com/$name.mp4"
    )

    @Test
    fun downloadHero_honorsPreferredQualityPool_andFallsBackWhenMissing() {
        val hd = torrent("a.1080p", "1080p", 500)
        val sdLow = torrent("b.480p", "480p", 20)
        val sdBetter = torrent("c.480p", "480p", 90)

        val rankedPreferred = DownloadTokens.rankAndPartitionStreams(
            listOf(hd, sdLow, sdBetter),
            preferredHeight = 480
        )
        assertEquals(sdBetter, rankedPreferred.hero)
        assertEquals(listOf(hd, sdLow), rankedPreferred.remaining)

        val hd2 = torrent("d.720p", "720p", 20)
        val rankedFallback = DownloadTokens.rankAndPartitionStreams(
            listOf(hd2, hd),
            preferredHeight = 480
        )
        assertEquals(hd, rankedFallback.hero)
    }

    @Test
    fun downloadHero_withPreferredQuality_stillPrefersDirectOverLowSeedTorrent() {
        val sdDeadTorrent = torrent("dead.480p", "480p", 3)
        val sdDirect = direct("fast.480p", "480p")
        val hdHealthyTorrent = torrent("fast.1080p", "1080p", 400)

        val ranked = DownloadTokens.rankAndPartitionStreams(
            listOf(sdDeadTorrent, sdDirect, hdHealthyTorrent),
            preferredHeight = 480
        )

        assertEquals(sdDirect, ranked.hero)
        assertEquals(listOf(hdHealthyTorrent, sdDeadTorrent), ranked.remaining)
    }

    @Test
    fun downloadTokens_parseStreamSizeAndResolutionAndEstimates() {
        val p1 = DownloadTokens.parseStreamSize("11.98 GB")
        assertEquals(11.98, p1.numericValue, 0.001)
        assertEquals("11.98", p1.formattedNumeral)
        assertEquals("GB", p1.unit)

        val p2 = DownloadTokens.parseStreamSize("1,250 MB")
        assertEquals(1250.0, p2.numericValue, 0.001)
        assertEquals("MB", p2.unit)

        assertEquals("4K 2160p", DownloadTokens.extractResolution("4K UHD"))
        assertEquals("1080p", DownloadTokens.extractResolution("FHD"))
        assertEquals("720p", DownloadTokens.extractResolution("HD"))
        assertNull(DownloadTokens.extractResolution("HDR"))
        assertEquals("4K 2160p", DownloadTokens.extractResolution("4KHDR"))

        assertEquals("9.00 GB", DownloadTokens.calculateEstimatedStreamSize(120, "4K 2160p"))
        assertEquals("4.40 GB", DownloadTokens.calculateEstimatedStreamSize(120, "1080p"))
        assertEquals("204 MB", DownloadTokens.calculateEstimatedStreamSize(20, "480p"))

        val uniform = listOf(torrent("a", "1080p", 50), direct("b", "1080p"))
        assertEquals("1080p", DownloadTokens.parseCommonResolution(uniform))
        val mixed = listOf(torrent("a", "4K 2160p", 50), direct("b", "1080p"))
        assertNull(DownloadTokens.parseCommonResolution(mixed))

        val rankedEmpty = DownloadTokens.rankAndPartitionStreams(emptyList())
        assertNull(rankedEmpty.hero)
        assertTrue(rankedEmpty.remaining.isEmpty())
    }

    @Test
    fun stableStreamKeys_remainUniqueAcrossDuplicateStreams() {
        val base = torrent("dup", "1080p", 100)
        val noUrl = base.copy(magnetUrl = null, url = null, name = "Same", title = "Same")
        val keyed = listOf(base.copy(), base.copy(), noUrl.copy(), noUrl.copy()).toKeyedStreamItems()
        assertEquals(4, keyed.size)
        assertEquals(4, keyed.map { it.key }.distinct().size)
    }
}
