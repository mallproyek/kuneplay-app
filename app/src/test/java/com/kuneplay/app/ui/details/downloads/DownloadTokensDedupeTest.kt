package com.kuneplay.app.ui.details.downloads

import com.kuneplay.app.core.streams.StreamItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadTokensDedupeTest {

    @Test
    fun deduplicateDownloadStreams_collapsesSameTorrentAcrossAddonsAndMergesTrackers() {
        val hash = "0123456789abcdef0123456789abcdef01234567"
        val lowSeedTorrentio = StreamItem(
            name = "Show S01E01 1080p",
            quality = "1080p",
            size = "1.50 GB",
            seeders = 110,
            addonName = "Torrentio",
            addonId = "torrentio",
            infoHash = hash,
            fileIdx = 2,
            trackers = listOf("udp://tracker.a:1337", "udp://tracker.shared:80")
        )
        val highSeedComet = StreamItem(
            name = "Show S01E01 1080p",
            quality = "1080p",
            size = "1.50 GB",
            seeders = 165,
            addonName = "Comet",
            addonId = "comet",
            infoHash = hash.uppercase(),
            fileIdx = 2,
            trackers = listOf("udp://tracker.shared:80", "udp://tracker.b:6969")
        )
        val differentFileIdx = highSeedComet.copy(fileIdx = 3, addonId = "mediafusion")

        val deduped = DownloadTokens.deduplicateDownloadStreams(
            listOf(lowSeedTorrentio, highSeedComet, differentFileIdx)
        )

        assertEquals(2, deduped.size)
        val merged = deduped.first()
        assertEquals("comet", merged.addonId)
        assertEquals(165, merged.seeders)
        assertTrue(merged.trackers.containsAll(listOf("udp://tracker.a:1337", "udp://tracker.shared:80", "udp://tracker.b:6969")))
        assertEquals(3, merged.trackers.size)
    }

    @Test
    fun deduplicateDownloadStreams_keepsTorrentAndDirectHttpDistinct() {
        val torrent = StreamItem(
            name = "Movie 1080p",
            quality = "1080p",
            size = "2.10 GB",
            seeders = 140,
            addonName = "Torrentio",
            addonId = "torrentio",
            infoHash = "abcdef0123456789abcdef0123456789abcdef01"
        )
        val direct = StreamItem(
            name = "Movie 1080p",
            quality = "1080p",
            size = "2.10 GB",
            addonName = "DirectCDN",
            addonId = "direct_cdn",
            url = "https://cdn.example.com/movie.mkv?token=abc"
        )

        val deduped = DownloadTokens.deduplicateDownloadStreams(listOf(torrent, direct))
        assertEquals(2, deduped.size)
    }

    @Test
    fun rankAndPartitionStreams_excludesDuplicateIdentityFromRemaining() {
        val hash = "fedcba9876543210fedcba9876543210fedcba98"
        val heroCandidate = StreamItem(
            name = "Movie 4K",
            quality = "2160p",
            size = "8.00 GB",
            seeders = 200,
            addonName = "Torrentio",
            addonId = "torrentio",
            infoHash = hash,
            fileIdx = 0
        )
        val dupCopy = heroCandidate.copy(addonId = "comet", addonName = "Comet", seeders = 150)
        val direct = StreamItem(
            name = "Movie 1080p",
            quality = "1080p",
            size = "2.50 GB",
            addonName = "Direct",
            addonId = "direct",
            url = "https://cdn.example.com/movie.mp4"
        )

        val ranked = DownloadTokens.rankAndPartitionStreams(listOf(heroCandidate, dupCopy, direct))
        assertEquals("torrentio", ranked.hero?.addonId)
        assertEquals(listOf("direct"), ranked.remaining.map { it.addonId })
    }
}
