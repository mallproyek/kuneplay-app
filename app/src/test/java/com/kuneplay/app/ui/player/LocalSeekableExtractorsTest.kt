package com.kuneplay.app.ui.player

import androidx.media3.common.C
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import com.kuneplay.app.download.DownloadEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File

class LocalSeekableExtractorsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `sniffContainer detects MKV, TS, FMP4, MP4, and UNKNOWN accurately from magic bytes`() {
        val mkvWithWrongExt = tempFolder.newFile("movie.mp4").apply {
            writeBytes(buildKnownSizeMkvBytes(clusterTimesMs = longArrayOf(0L), durationMs = 10_000.0))
        }
        assertEquals(ContainerType.MKV, sniffContainer(mkvWithWrongExt))

        val mkvWithTsExt = tempFolder.newFile("fake.ts").apply {
            writeBytes(buildKnownSizeMkvBytes(clusterTimesMs = longArrayOf(0L), durationMs = 10_000.0))
        }
        assertEquals(ContainerType.MKV, sniffContainer(mkvWithTsExt))

        val tsBytes = ByteArray(188 * 2).apply {
            this[0] = 0x47.toByte()
            this[188] = 0x47.toByte()
        }
        val tsFile = tempFolder.newFile("segment.bin").apply { writeBytes(tsBytes) }
        assertEquals(ContainerType.TS, sniffContainer(tsFile))

        val fmp4Bytes = buildMinimalIsoBmffBytes(includeMvexOrMoof = true)
        val fmp4File = tempFolder.newFile("cloud_fmp4.mp4").apply { writeBytes(fmp4Bytes) }
        assertEquals(ContainerType.FMP4, sniffContainer(fmp4File))

        val mp4Bytes = buildMinimalIsoBmffBytes(includeMvexOrMoof = false)
        val mp4File = tempFolder.newFile("standard.mp4").apply { writeBytes(mp4Bytes) }
        assertEquals(ContainerType.MP4, sniffContainer(mp4File))

        val unknownFile = tempFolder.newFile("mystery.bin").apply {
            writeBytes(ByteArray(64) { (it + 1).toByte() })
        }
        assertEquals(ContainerType.UNKNOWN, sniffContainer(unknownFile))
    }

    @Test
    fun `MkvClusterIndexer parses known-size EBML clusters without Cues and builds exact SeekPoints`() {
        val expectedOffsets = LongArray(5)
        val timesMs = longArrayOf(0L, 10_000L, 20_000L, 30_000L, 40_000L)
        val bytes = buildKnownSizeMkvBytes(
            clusterTimesMs = timesMs,
            durationMs = 45_000.0,
            outClusterOffsets = expectedOffsets
        )
        val mkvFile = tempFolder.newFile("no_cues.mkv").apply { writeBytes(bytes) }

        val index = MkvClusterIndexer.build(mkvFile)
        assertArrayEquals(expectedOffsets, index.offsets)
        assertArrayEquals(
            longArrayOf(0L, 10_000_000L, 20_000_000L, 30_000_000L, 40_000_000L),
            index.timesUs
        )
        assertEquals(45_000_000L, index.durationUs)

        val seekMap = IndexedMkvSeekMap(index)
        assertTrue(seekMap.isSeekable)
        assertEquals(45_000_000L, seekMap.durationUs)

        val seekPoints = seekMap.getSeekPoints(25_000_000L)
        assertEquals(20_000_000L, seekPoints.first.timeUs)
        assertEquals(expectedOffsets[2], seekPoints.first.position)
        assertEquals(30_000_000L, seekPoints.second.timeUs)
        assertEquals(expectedOffsets[3], seekPoints.second.position)
    }

    @Test
    fun `MkvClusterIndexer handles unknown-size cloud-remuxed Segment and Clusters cleanly`() {
        val expectedOffsets = LongArray(4)
        val timesMs = longArrayOf(0L, 8_000L, 16_000L, 24_000L)
        val bytes = buildUnknownSizeMkvBytes(
            clusterTimesMs = timesMs,
            durationMsFloat = 28_000.0f,
            largeMiddlePayloadBytes = 270 * 1024,
            outClusterOffsets = expectedOffsets
        )
        val mkvFile = tempFolder.newFile("cloud_unknown_size.mkv").apply { writeBytes(bytes) }

        val index = MkvClusterIndexer.build(mkvFile)
        assertArrayEquals(expectedOffsets, index.offsets)
        assertArrayEquals(
            longArrayOf(0L, 8_000_000L, 16_000_000L, 24_000_000L),
            index.timesUs
        )
        assertEquals(28_000_000L, index.durationUs)
    }

    @Test
    fun `getOrBuildMkvIndex caches sidecar file and invalidates when source file changes`() {
        val initialOffsets = LongArray(3)
        val mkvFile = tempFolder.newFile("cached_movie.mkv").apply {
            writeBytes(buildKnownSizeMkvBytes(longArrayOf(0L, 10_000L, 20_000L), durationMs = 25_000.0, outClusterOffsets = initialOffsets))
        }
        val sidecar = File(mkvFile.parentFile, "${mkvFile.name}.mkv.idx")
        assertFalse(sidecar.exists())

        val firstIndex = getOrBuildMkvIndex(mkvFile)
        assertTrue("Sidecar index must be created", sidecar.exists())
        assertEquals(3, firstIndex.offsets.size)
        assertArrayEquals(initialOffsets, firstIndex.offsets)

        // Write a distinct cached index into sidecar while preserving matching file length/timestamp to verify cache hit
        val sentinelOffsets = longArrayOf(111L, 222L, 333L)
        val sentinelTimes = longArrayOf(0L, 5_000_000L, 10_000_000L)
        DataOutputStream(sidecar.outputStream().buffered()).use { dos ->
            dos.writeInt(0x4D4B5649)
            dos.writeInt(1)
            dos.writeLong(mkvFile.length())
            dos.writeLong(mkvFile.lastModified())
            dos.writeLong(25_000_000L)
            dos.writeInt(sentinelOffsets.size)
            for (off in sentinelOffsets) dos.writeLong(off)
            for (t in sentinelTimes) dos.writeLong(t)
        }
        val cachedHit = getOrBuildMkvIndex(mkvFile)
        assertArrayEquals(sentinelOffsets, cachedHit.offsets)

        // Mutate source file size & lastModified -> sidecar cache must invalidate and rebuild 5 clusters
        val updatedOffsets = LongArray(5)
        mkvFile.writeBytes(
            buildKnownSizeMkvBytes(
                longArrayOf(0L, 10_000L, 20_000L, 30_000L, 40_000L),
                durationMs = 45_000.0,
                outClusterOffsets = updatedOffsets
            )
        )
        mkvFile.setLastModified(System.currentTimeMillis() + 5_000L)

        val rebuiltIndex = getOrBuildMkvIndex(mkvFile)
        assertEquals(5, rebuiltIndex.offsets.size)
        assertArrayEquals(updatedOffsets, rebuiltIndex.offsets)

        // Corrupt sidecar -> must automatically recover and rebuild cleanly
        sidecar.writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
        val recoveredIndex = getOrBuildMkvIndex(mkvFile)
        assertEquals(5, recoveredIndex.offsets.size)
        assertArrayEquals(updatedOffsets, recoveredIndex.offsets)
    }

    @Test
    fun `isGenuineSeekMap passes valid seek maps and rejects unseekable or zero-offset-only fake seek maps`() {
        assertFalse(isGenuineSeekMap(SeekMap.Unseekable(60_000_000L), 1_000_000L))
        assertFalse(
            isGenuineSeekMap(
                object : SeekMap {
                    override fun isSeekable() = true
                    override fun getDurationUs() = C.TIME_UNSET
                    override fun getSeekPoints(timeUs: Long) = SeekMap.SeekPoints(SeekPoint(0L, 100L))
                },
                1_000_000L
            )
        )

        val zeroOffsetFakeMap = object : SeekMap {
            override fun isSeekable() = true
            override fun getDurationUs() = 60_000_000L
            override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
                val pt = SeekPoint(0L, 0L)
                return SeekMap.SeekPoints(pt, pt)
            }
        }
        assertFalse(isGenuineSeekMap(zeroOffsetFakeMap, 500_000L))

        val genuineMap = object : SeekMap {
            override fun isSeekable() = true
            override fun getDurationUs() = 60_000_000L
            override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
                val pos = if (timeUs > 0L) (timeUs / 60L) else 0L
                val pt = SeekPoint(timeUs, pos)
                return SeekMap.SeekPoints(pt, pt)
            }
        }
        assertTrue(isGenuineSeekMap(genuineMap, 500_000L))

        val mkvIndex = MkvClusterIndex(
            offsets = longArrayOf(128L, 128_000L, 256_000L),
            timesUs = longArrayOf(0L, 10_000_000L, 20_000_000L),
            durationUs = 30_000_000L
        )
        assertTrue(isGenuineSeekMap(IndexedMkvSeekMap(mkvIndex), 500_000L))
    }

    @Test
    fun `normalizeDownloadedHlsPlaylistToVod converts EVENT playlists to VOD and appends ENDLIST`() {
        val eventPlaylist = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-TARGETDURATION:10
            #EXT-X-PLAYLIST-TYPE:EVENT
            #EXT-X-START:TIME-OFFSET=-12.5,PRECISE=YES
            #EXTINF:10.0,
            seg_00000.ts
            #EXTINF:10.0,
            seg_00001.ts
        """.trimIndent()

        val normalizedEvent = DownloadEngine.normalizeDownloadedHlsPlaylistToVod(eventPlaylist)
        assertTrue(normalizedEvent.contains("#EXT-X-PLAYLIST-TYPE:VOD"))
        assertFalse(normalizedEvent.contains("EVENT", ignoreCase = true))
        assertFalse(normalizedEvent.contains("TIME-OFFSET=-12.5"))
        assertTrue(normalizedEvent.trimEnd().endsWith("#EXT-X-ENDLIST"))

        // Idempotent when called twice
        assertEquals(normalizedEvent, DownloadEngine.normalizeDownloadedHlsPlaylistToVod(normalizedEvent))

        val missingTypePlaylist = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6.0,\nseg_00000.ts"
        val normalizedMissing = DownloadEngine.normalizeDownloadedHlsPlaylistToVod(missingTypePlaylist)
        val lines = normalizedMissing.trimEnd().lines()
        assertEquals("#EXTM3U", lines[0])
        assertEquals("#EXT-X-PLAYLIST-TYPE:VOD", lines[1])
        assertEquals("#EXT-X-ENDLIST", lines.last())
    }

    // ---- Binary Test Fixture Builders ----

    private fun buildMinimalIsoBmffBytes(includeMvexOrMoof: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeBox(fourCc: String, payloadSize: Int) {
            val total = 8 + payloadSize
            out.write((total ushr 24) and 0xFF)
            out.write((total ushr 16) and 0xFF)
            out.write((total ushr 8) and 0xFF)
            out.write(total and 0xFF)
            out.write(fourCc.toByteArray(Charsets.US_ASCII))
            out.write(ByteArray(payloadSize))
        }
        writeBox("ftyp", 16)
        writeBox("moov", 24)
        if (includeMvexOrMoof) {
            writeBox("moof", 32)
        } else {
            writeBox("mdat", 32)
        }
        return out.toByteArray()
    }

    private fun buildKnownSizeMkvBytes(
        clusterTimesMs: LongArray,
        durationMs: Double,
        outClusterOffsets: LongArray? = null
    ): ByteArray {
        val ebmlBody = ByteArrayOutputStream().apply {
            // DocTypeVersion 0x4287 = 4
            write(byteArrayOf(0x42, 0x87.toByte(), 0x81.toByte(), 0x04))
        }.toByteArray()

        val infoBody = ByteArrayOutputStream().apply {
            // TimestampScale 0x2AD7B1 = 1_000_000 (4 bytes: 00 0F 42 40)
            write(byteArrayOf(0x2A, 0xD7.toByte(), 0xB1.toByte(), 0x84.toByte(), 0x00, 0x0F, 0x42, 0x40))
            // Duration 0x4489 = 8-byte double
            write(byteArrayOf(0x44, 0x89.toByte(), 0x88.toByte()))
            val bits = java.lang.Double.doubleToLongBits(durationMs)
            for (shift in 56 downTo 0 step 8) {
                write(((bits ushr shift) and 0xFFL).toInt())
            }
        }.toByteArray()

        val tracksBody = ByteArray(16) { 0x11 }

        val segmentBody = ByteArrayOutputStream()
        // Info
        segmentBody.write(byteArrayOf(0x15, 0x49, 0xA9.toByte(), 0x66))
        segmentBody.write(encodeVintSize(infoBody.size.toLong()))
        segmentBody.write(infoBody)
        // Tracks
        segmentBody.write(byteArrayOf(0x16, 0x54, 0xAE.toByte(), 0x6B))
        segmentBody.write(encodeVintSize(tracksBody.size.toLong()))
        segmentBody.write(tracksBody)

        val relClusterOffsets = LongArray(clusterTimesMs.size)
        for (i in clusterTimesMs.indices) {
            relClusterOffsets[i] = segmentBody.size().toLong()
            val clusterPayload = ByteArrayOutputStream().apply {
                // Cluster Timestamp 0xE7 (4-byte unsigned)
                write(byteArrayOf(0xE7.toByte(), 0x84.toByte()))
                val ts = clusterTimesMs[i]
                write(((ts ushr 24) and 0xFFL).toInt())
                write(((ts ushr 16) and 0xFFL).toInt())
                write(((ts ushr 8) and 0xFFL).toInt())
                write((ts and 0xFFL).toInt())
                // SimpleBlock dummy element 0xA3
                write(byteArrayOf(0xA3.toByte(), 0x90.toByte()))
                write(ByteArray(16) { 0x55 })
            }.toByteArray()
            segmentBody.write(byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75))
            segmentBody.write(encodeVintSize(clusterPayload.size.toLong()))
            segmentBody.write(clusterPayload)
        }

        val segmentPayload = segmentBody.toByteArray()
        val segSizeVint = encodeVintSize(segmentPayload.size.toLong())

        val full = ByteArrayOutputStream()
        full.write(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()))
        full.write(encodeVintSize(ebmlBody.size.toLong()))
        full.write(ebmlBody)

        full.write(byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67))
        full.write(segSizeVint)
        val segmentDataStart = full.size().toLong()
        full.write(segmentPayload)

        if (outClusterOffsets != null) {
            for (i in relClusterOffsets.indices) {
                outClusterOffsets[i] = segmentDataStart + relClusterOffsets[i]
            }
        }
        return full.toByteArray()
    }

    private fun buildUnknownSizeMkvBytes(
        clusterTimesMs: LongArray,
        durationMsFloat: Float,
        largeMiddlePayloadBytes: Int,
        outClusterOffsets: LongArray
    ): ByteArray {
        val unknownSizeVint = byteArrayOf(
            0x01, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()
        )
        val ebmlBody = byteArrayOf(0x42, 0x87.toByte(), 0x81.toByte(), 0x04)

        val infoBody = ByteArrayOutputStream().apply {
            // TimestampScale 0x2AD7B1 = 1_000_000
            write(byteArrayOf(0x2A, 0xD7.toByte(), 0xB1.toByte(), 0x84.toByte(), 0x00, 0x0F, 0x42, 0x40))
            // Duration 0x4489 = 4-byte float
            write(byteArrayOf(0x44, 0x89.toByte(), 0x84.toByte()))
            val bits = java.lang.Float.floatToIntBits(durationMsFloat)
            for (shift in 24 downTo 0 step 8) {
                write((bits ushr shift) and 0xFF)
            }
        }.toByteArray()

        val out = ByteArrayOutputStream()
        // EBML
        out.write(byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()))
        out.write(encodeVintSize(ebmlBody.size.toLong()))
        out.write(ebmlBody)
        // Unknown-size Segment
        out.write(byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67))
        out.write(unknownSizeVint)
        // Known-size Info
        out.write(byteArrayOf(0x15, 0x49, 0xA9.toByte(), 0x66))
        out.write(encodeVintSize(infoBody.size.toLong()))
        out.write(infoBody)

        for (i in clusterTimesMs.indices) {
            outClusterOffsets[i] = out.size().toLong()
            out.write(byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75))
            out.write(unknownSizeVint)
            // Cluster Timestamp 0xE7
            out.write(byteArrayOf(0xE7.toByte(), 0x84.toByte()))
            val ts = clusterTimesMs[i]
            out.write(((ts ushr 24) and 0xFFL).toInt())
            out.write(((ts ushr 16) and 0xFFL).toInt())
            out.write(((ts ushr 8) and 0xFFL).toInt())
            out.write((ts and 0xFFL).toInt())

            val payloadLen = if (i == 1) largeMiddlePayloadBytes else 64
            val payload = ByteArray(payloadLen) { 0x22 }
            if (i == 1 && payloadLen > 32) {
                // Inject a decoy 0x1F43B675 inside payload (NOT followed by valid Cluster timestamp child)
                val decoyAt = payloadLen - 32
                payload[decoyAt] = 0x1F
                payload[decoyAt + 1] = 0x43
                payload[decoyAt + 2] = 0xB6.toByte()
                payload[decoyAt + 3] = 0x75
                payload[decoyAt + 4] = 0x88.toByte()
                payload[decoyAt + 5] = 0x99.toByte()
            }
            out.write(payload)
        }
        return out.toByteArray()
    }

    private fun encodeVintSize(size: Long): ByteArray {
        return when {
            size < 0x7FL -> byteArrayOf((0x80L or size).toByte())
            size < 0x3FFFL -> byteArrayOf(
                (0x40L or (size ushr 8)).toByte(),
                (size and 0xFFL).toByte()
            )
            else -> byteArrayOf(
                (0x10L or ((size ushr 24) and 0x0FL)).toByte(),
                ((size ushr 16) and 0xFFL).toByte(),
                ((size ushr 8) and 0xFFL).toByte(),
                (size and 0xFFL).toByte()
            )
        }
    }
}
