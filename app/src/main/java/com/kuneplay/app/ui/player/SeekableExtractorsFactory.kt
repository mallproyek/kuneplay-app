package com.kuneplay.app.ui.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.RandomAccessFile

enum class ContainerType { TS, FMP4, MP4, MKV, UNKNOWN }

private const val MKV_INDEX_MAGIC = 0x4D4B5649
private const val MKV_INDEX_VERSION = 1

/**
 * Sniffs the real container format from header bytes without full-file scans.
 */
fun sniffContainer(file: File): ContainerType {
    if (!file.exists() || file.length() < 16) return ContainerType.UNKNOWN
    return try {
        val b = ByteArray(380)
        val n = file.inputStream().use { it.read(b) }
        if (n < 8) return ContainerType.UNKNOWN
        when {
            b[0] == 0x1A.toByte() && b[1] == 0x45.toByte() && b[2] == 0xDF.toByte() && b[3] == 0xA3.toByte() -> {
                ContainerType.MKV
            }
            (n >= 189 && b[0] == 0x47.toByte() && b[188] == 0x47.toByte()) ||
                file.name.endsWith(".ts", ignoreCase = true) ||
                b[0] == 0x47.toByte() -> {
                ContainerType.TS
            }
            String(b, 4, 4, Charsets.ISO_8859_1) in setOf("ftyp", "styp", "moov") -> {
                val headLen = minOf(65_536L, file.length()).toInt()
                val headBuf = if (headLen <= n) {
                    b
                } else {
                    ByteArray(headLen).also { buf ->
                        file.inputStream().use { ins ->
                            var readTotal = 0
                            while (readTotal < headLen) {
                                val r = ins.read(buf, readTotal, headLen - readTotal)
                                if (r <= 0) break
                                readTotal += r
                            }
                        }
                    }
                }
                if (containsFourCc(headBuf, headLen, "moof") || containsFourCc(headBuf, headLen, "mvex")) {
                    ContainerType.FMP4
                } else {
                    ContainerType.MP4
                }
            }
            else -> ContainerType.UNKNOWN
        }
    } catch (_: Throwable) {
        ContainerType.UNKNOWN
    }
}

private fun containsFourCc(buf: ByteArray, length: Int, fourCc: String): Boolean {
    if (length < 4 || fourCc.length != 4) return false
    val c0 = fourCc[0].code.toByte()
    val c1 = fourCc[1].code.toByte()
    val c2 = fourCc[2].code.toByte()
    val c3 = fourCc[3].code.toByte()
    for (i in 0..(length - 4)) {
        if (buf[i] == c0 && buf[i + 1] == c1 && buf[i + 2] == c2 && buf[i + 3] == c3) {
            return true
        }
    }
    return false
}

/**
 * Verifies whether a [SeekMap] is genuinely seekable (rejects unseekable maps and
 * degenerate single-point maps that snap non-zero seeks back to byte offset 0).
 */
internal fun isGenuineSeekMap(seekMap: SeekMap, fileLengthBytes: Long): Boolean {
    if (!seekMap.isSeekable) return false
    val durUs = seekMap.durationUs
    if (durUs == C.TIME_UNSET || durUs <= 0L) return false
    if (fileLengthBytes > 64L * 1024L && durUs >= 4_000_000L) {
        val mid = seekMap.getSeekPoints(durUs / 2L)
        if (mid.first.position <= 0L && mid.second.position <= 0L) return false
    }
    return true
}

/**
 * Matroska / WebM Seek Index: byte offsets aligned to Cluster headers (0x1F43B675) and timestamps.
 */
class MkvClusterIndex(val offsets: LongArray, val timesUs: LongArray, val durationUs: Long)

object MkvClusterIndexer {
    private const val ID_EBML = 0x1A45DFA3L
    private const val ID_SEGMENT = 0x18538067L
    private const val ID_INFO = 0x1549A966L
    private const val ID_TIMESTAMP_SCALE = 0x2AD7B1L
    private const val ID_DURATION = 0x4489L
    private const val ID_CLUSTER = 0x1F43B675L
    private const val ID_CLUSTER_TIMESTAMP = 0xE7L
    private const val ID_POSITION = 0xA7L
    private const val ID_PREV_SIZE = 0xABL
    private const val ID_VOID = 0xECL

    private const val VINT_UNKNOWN_SIZE = -1L
    private const val VINT_INVALID = -2L
    private const val SCAN_BUFFER_BYTES = 256 * 1024
    private const val SCAN_CARRY_BYTES = 48

    private class IndexBuilder(private val minGapUs: Long) {
        var timestampScaleNs: Long = 1_000_000L
        var rawDurationTicks: Double? = null
        val offs = ArrayList<Long>()
        val times = ArrayList<Long>()
        private var lastKeptTimeUs: Long = Long.MIN_VALUE
        var maxClusterTimeUs: Long = Long.MIN_VALUE
        private var lastClusterOffset: Long = -1L
        private var lastClusterTimeUs: Long = -1L

        fun recordCluster(offset: Long, rawTicks: Long) {
            if (rawTicks < 0L) return
            val timeUs = (rawTicks * timestampScaleNs) / 1000L
            if (timeUs > maxClusterTimeUs) {
                maxClusterTimeUs = timeUs
            }
            if (offs.isEmpty()) {
                offs += offset
                times += timeUs
                lastKeptTimeUs = timeUs
            } else if (offset > offs.last() && timeUs >= times.last()) {
                if (timeUs - lastKeptTimeUs >= minGapUs) {
                    offs += offset
                    times += timeUs
                    lastKeptTimeUs = timeUs
                }
            }
            if (offset > lastClusterOffset && (lastClusterTimeUs < 0L || timeUs >= lastClusterTimeUs)) {
                lastClusterOffset = offset
                lastClusterTimeUs = timeUs
            }
        }

        fun buildIndex(fallbackDurationUs: Long): MkvClusterIndex {
            if (lastClusterOffset >= 0L && lastClusterTimeUs >= 0L && offs.isNotEmpty()) {
                if (lastClusterOffset > offs.last() && lastClusterTimeUs >= times.last()) {
                    offs += lastClusterOffset
                    times += lastClusterTimeUs
                }
            }
            val parsedDurUs = rawDurationTicks?.let { rawDur ->
                if (rawDur.isFinite() && rawDur > 0.0) {
                    (rawDur * timestampScaleNs.toDouble() / 1000.0).toLong()
                } else {
                    0L
                }
            } ?: 0L
            val maxClusterPadUs = if (maxClusterTimeUs >= 0L) maxClusterTimeUs + 2_000_000L else 0L
            val finalDurUs = maxOf(parsedDurUs, maxClusterPadUs, fallbackDurationUs.coerceAtLeast(0L))
            return MkvClusterIndex(offs.toLongArray(), times.toLongArray(), finalDurUs)
        }
    }

    fun build(file: File, minGapUs: Long = 1_500_000L, fallbackDurationUs: Long = 0L): MkvClusterIndex {
        if (!file.exists() || file.length() < 16L) {
            return MkvClusterIndex(LongArray(0), LongArray(0), fallbackDurationUs.coerceAtLeast(0L))
        }
        val state = IndexBuilder(minGapUs.coerceAtLeast(0L))
        try {
            RandomAccessFile(file, "r").use { raf ->
                val fileLen = raf.length()
                val segInfo = locateSegment(raf, fileLen)
                if (segInfo == null) {
                    scanClustersBuffered(raf, 0L, fileLen, state)
                    return@use
                }
                val (segDataStart, segSize) = segInfo
                val walkLimit = if (segSize > 0L) minOf(fileLen, segDataStart + segSize) else fileLen
                var pos = segDataStart
                val peekBuf = ByteArray(64)

                while (pos < walkLimit) {
                    raf.seek(pos)
                    val elemId = readVintId(raf)
                    if (elemId <= 0L) {
                        scanClustersBuffered(raf, pos, fileLen, state)
                        break
                    }
                    val elemSize = readVintSize(raf)
                    val dataStart = raf.filePointer
                    if (elemSize == VINT_INVALID) {
                        scanClustersBuffered(raf, pos + 1L, fileLen, state)
                        break
                    }

                    when (elemId) {
                        ID_INFO -> {
                            if (elemSize > 0L && dataStart + elemSize <= fileLen) {
                                parseInfo(raf, dataStart, dataStart + elemSize, state)
                                pos = dataStart + elemSize
                            } else {
                                scanClustersBuffered(raf, dataStart, fileLen, state)
                                pos = walkLimit
                            }
                        }
                        ID_CLUSTER -> {
                            val toPeek = if (elemSize >= 0L) {
                                minOf(64L, elemSize, fileLen - dataStart).toInt()
                            } else {
                                minOf(64L, fileLen - dataStart).toInt()
                            }
                            if (toPeek > 0) {
                                raf.seek(dataStart)
                                val read = raf.read(peekBuf, 0, toPeek)
                                val ts = if (read > 0) extractClusterTimestamp(peekBuf, 0, read) else null
                                if (ts != null) {
                                    state.recordCluster(pos, ts)
                                }
                            }
                            if (elemSize >= 0L && dataStart + elemSize <= fileLen) {
                                pos = dataStart + elemSize
                            } else {
                                scanClustersBuffered(raf, dataStart, fileLen, state)
                                break
                            }
                        }
                        else -> {
                            if (elemSize >= 0L && dataStart + elemSize <= fileLen) {
                                pos = dataStart + elemSize
                            } else {
                                scanClustersBuffered(raf, dataStart, fileLen, state)
                                break
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {}
        return state.buildIndex(fallbackDurationUs)
    }

    private fun locateSegment(raf: RandomAccessFile, fileLen: Long): Pair<Long, Long>? {
        var pos = 0L
        val limit = minOf(fileLen, 4096L)
        while (pos < limit) {
            raf.seek(pos)
            val id = readVintId(raf)
            if (id <= 0L) break
            val size = readVintSize(raf)
            val dataStart = raf.filePointer
            if (id == ID_SEGMENT) {
                return if (size == VINT_INVALID) null else (dataStart to size)
            }
            if (id == ID_EBML) {
                if (size >= 0L && dataStart + size <= fileLen) {
                    pos = dataStart + size
                    continue
                }
                break
            }
            if (size >= 0L && dataStart + size <= fileLen) {
                pos = dataStart + size
            } else {
                break
            }
        }
        val probeLen = minOf(fileLen, 4096L).toInt()
        if (probeLen >= 8) {
            val probe = ByteArray(probeLen)
            raf.seek(0L)
            val read = raf.read(probe, 0, probeLen)
            for (i in 0..(read - 5)) {
                if (probe[i] == 0x18.toByte() &&
                    probe[i + 1] == 0x53.toByte() &&
                    probe[i + 2] == 0x80.toByte() &&
                    probe[i + 3] == 0x67.toByte()
                ) {
                    raf.seek(i.toLong() + 4L)
                    val segSize = readVintSize(raf)
                    return if (segSize == VINT_INVALID) null else (raf.filePointer to segSize)
                }
            }
        }
        return null
    }

    private fun parseInfo(raf: RandomAccessFile, startPos: Long, endPos: Long, state: IndexBuilder) {
        var pos = startPos
        while (pos < endPos) {
            raf.seek(pos)
            val id = readVintId(raf)
            if (id <= 0L) break
            val size = readVintSize(raf)
            val dataStart = raf.filePointer
            if (size < 0L || dataStart + size > endPos) break
            when (id) {
                ID_TIMESTAMP_SCALE -> {
                    if (size in 1L..8L) {
                        val scale = readUnsignedIntFromRaf(raf, size.toInt())
                        if (scale > 0L) state.timestampScaleNs = scale
                    }
                }
                ID_DURATION -> {
                    if (size == 4L) {
                        state.rawDurationTicks = java.lang.Float.intBitsToFloat(raf.readInt()).toDouble()
                    } else if (size == 8L) {
                        state.rawDurationTicks = java.lang.Double.longBitsToDouble(raf.readLong())
                    }
                }
            }
            pos = dataStart + size
        }
    }

    private fun scanClustersBuffered(
        raf: RandomAccessFile,
        startPos: Long,
        endPos: Long,
        state: IndexBuilder
    ) {
        if (startPos >= endPos) return
        val buf = ByteArray(SCAN_BUFFER_BYTES)
        raf.seek(startPos)
        var bufFileStart = startPos
        var carry = 0
        while (bufFileStart < endPos) {
            val maxToRead = minOf((buf.size - carry).toLong(), endPos - (bufFileStart + carry)).toInt()
            if (maxToRead <= 0) break
            val n = raf.read(buf, carry, maxToRead)
            val total = carry + maxOf(0, n)
            if (total < 7) break
            val atEnd = n <= 0 || (bufFileStart + total) >= endPos
            val scanLimit = if (atEnd) total - 6 else (total - SCAN_CARRY_BYTES).coerceAtLeast(0)

            var i = 0
            while (i < scanLimit) {
                if (buf[i] == 0x1F.toByte() &&
                    buf[i + 1] == 0x43.toByte() &&
                    buf[i + 2] == 0xB6.toByte() &&
                    buf[i + 3] == 0x75.toByte()
                ) {
                    val ts = validateClusterHeaderAndExtractTimestamp(buf, i + 4, total)
                    if (ts != null) {
                        state.recordCluster(bufFileStart + i, ts)
                        i += 4
                        continue
                    }
                }
                i++
            }
            if (atEnd || scanLimit >= total) break
            val newCarry = total - scanLimit
            System.arraycopy(buf, scanLimit, buf, 0, newCarry)
            bufFileStart += scanLimit
            carry = newCarry
        }
    }

    private fun validateClusterHeaderAndExtractTimestamp(buf: ByteArray, sizeOffset: Int, limit: Int): Long? {
        val (clusterSize, vintLen) = readVintSizeFromBuffer(buf, sizeOffset, limit) ?: return null
        if (clusterSize == VINT_INVALID) return null
        if (clusterSize >= 0L && clusterSize < 3L) return null
        val payloadStart = sizeOffset + vintLen
        val childLimit = if (clusterSize >= 0L) {
            minOf(limit.toLong(), payloadStart.toLong() + clusterSize).toInt()
        } else {
            minOf(limit, payloadStart + 36)
        }
        return extractClusterTimestamp(buf, payloadStart, childLimit, strictClusterChildren = true)
    }

    private fun extractClusterTimestamp(
        buf: ByteArray,
        start: Int,
        limit: Int,
        strictClusterChildren: Boolean = false
    ): Long? {
        var pos = start
        var childrenChecked = 0
        while (pos < limit && childrenChecked < 4) {
            val (childId, idLen) = readVintIdFromBuffer(buf, pos, limit) ?: return null
            val (childSize, sizeLen) = readVintSizeFromBuffer(buf, pos + idLen, limit) ?: return null
            if (childSize < 0L) return null
            val dataStart = pos + idLen + sizeLen
            val dataEnd = dataStart.toLong() + childSize
            if (childId == ID_CLUSTER_TIMESTAMP) {
                if (childSize !in 1L..8L || dataEnd > limit.toLong()) return null
                return readUnsignedIntFromBuffer(buf, dataStart, childSize.toInt())
            }
            if (strictClusterChildren && childId != ID_POSITION && childId != ID_PREV_SIZE && childId != ID_VOID) {
                return null
            }
            if (dataEnd > limit.toLong() || dataEnd > Int.MAX_VALUE) return null
            pos = dataEnd.toInt()
            childrenChecked++
        }
        return null
    }

    private fun readVintId(raf: RandomAccessFile): Long {
        val b0 = raf.read()
        if (b0 <= 0) return -1L
        var len = 0
        for (i in 0..3) {
            if ((b0 and (0x80 shr i)) != 0) {
                len = i + 1
                break
            }
        }
        if (len == 0) return -1L
        var value = b0.toLong()
        for (k in 1 until len) {
            val next = raf.read()
            if (next < 0) return -1L
            value = (value shl 8) or next.toLong()
        }
        return value
    }

    private fun readVintSize(raf: RandomAccessFile): Long {
        val b0 = raf.read()
        if (b0 <= 0) return VINT_INVALID
        var len = 0
        var mask = 0x80
        for (i in 0..7) {
            if ((b0 and mask) != 0) {
                len = i + 1
                break
            }
            mask = mask shr 1
        }
        if (len == 0) return VINT_INVALID
        var value = (b0 and (mask - 1)).toLong()
        for (k in 1 until len) {
            val next = raf.read()
            if (next < 0) return VINT_INVALID
            value = (value shl 8) or next.toLong()
        }
        val allOnes = (1L shl (7 * len)) - 1L
        return if (value == allOnes) VINT_UNKNOWN_SIZE else value
    }

    private fun readUnsignedIntFromRaf(raf: RandomAccessFile, byteCount: Int): Long {
        var value = 0L
        for (k in 0 until byteCount) {
            val b = raf.read()
            if (b < 0) return -1L
            value = (value shl 8) or b.toLong()
        }
        return value
    }

    private fun readVintIdFromBuffer(buf: ByteArray, offset: Int, limit: Int): Pair<Long, Int>? {
        if (offset >= limit) return null
        val b0 = buf[offset].toInt() and 0xFF
        if (b0 == 0) return null
        var len = 0
        for (i in 0..3) {
            if ((b0 and (0x80 shr i)) != 0) {
                len = i + 1
                break
            }
        }
        if (len == 0 || offset + len > limit) return null
        var value = b0.toLong()
        for (k in 1 until len) {
            value = (value shl 8) or (buf[offset + k].toInt() and 0xFF).toLong()
        }
        return value to len
    }

    private fun readVintSizeFromBuffer(buf: ByteArray, offset: Int, limit: Int): Pair<Long, Int>? {
        if (offset >= limit) return null
        val b0 = buf[offset].toInt() and 0xFF
        if (b0 == 0) return null
        var len = 0
        var mask = 0x80
        for (i in 0..7) {
            if ((b0 and mask) != 0) {
                len = i + 1
                break
            }
            mask = mask shr 1
        }
        if (len == 0 || offset + len > limit) return null
        var value = (b0 and (mask - 1)).toLong()
        for (k in 1 until len) {
            value = (value shl 8) or (buf[offset + k].toInt() and 0xFF).toLong()
        }
        val allOnes = (1L shl (7 * len)) - 1L
        return (if (value == allOnes) VINT_UNKNOWN_SIZE else value) to len
    }

    private fun readUnsignedIntFromBuffer(buf: ByteArray, offset: Int, byteCount: Int): Long {
        var value = 0L
        for (k in 0 until byteCount) {
            value = (value shl 8) or (buf[offset + k].toInt() and 0xFF).toLong()
        }
        return value
    }
}

/**
 * Cached loader for [MkvClusterIndex]: scans Clusters once and saves `movie.mkv.mkv.idx`.
 */
fun getOrBuildMkvIndex(file: File, knownDurationUs: Long = 0L): MkvClusterIndex {
    val idxFile = File(file.parentFile, "${file.name}.mkv.idx")
    val fileLen = file.length()
    val fileModified = file.lastModified()
    if (idxFile.exists() && idxFile.length() >= 36L) {
        try {
            DataInputStream(idxFile.inputStream().buffered()).use { dis ->
                val magic = dis.readInt()
                val version = dis.readInt()
                val cachedLen = dis.readLong()
                val cachedModified = dis.readLong()
                val durUs = dis.readLong()
                val count = dis.readInt()
                if (magic == MKV_INDEX_MAGIC &&
                    version == MKV_INDEX_VERSION &&
                    cachedLen == fileLen &&
                    cachedModified == fileModified &&
                    count in 1..500_000 &&
                    durUs > 0L
                ) {
                    val offsets = LongArray(count)
                    val times = LongArray(count)
                    for (i in 0 until count) offsets[i] = dis.readLong()
                    for (i in 0 until count) times[i] = dis.readLong()
                    return MkvClusterIndex(offsets, times, maxOf(durUs, knownDurationUs))
                }
            }
        } catch (_: Throwable) {
            idxFile.delete()
        }
    }

    val index = MkvClusterIndexer.build(file, fallbackDurationUs = knownDurationUs)
    if (index.offsets.isNotEmpty() && index.durationUs > 0L) {
        try {
            val tmpIdx = File(file.parentFile, "${idxFile.name}.tmp")
            DataOutputStream(tmpIdx.outputStream().buffered()).use { dos ->
                dos.writeInt(MKV_INDEX_MAGIC)
                dos.writeInt(MKV_INDEX_VERSION)
                dos.writeLong(fileLen)
                dos.writeLong(fileModified)
                dos.writeLong(index.durationUs)
                dos.writeInt(index.offsets.size)
                for (off in index.offsets) dos.writeLong(off)
                for (t in index.timesUs) dos.writeLong(t)
            }
            if (!tmpIdx.renameTo(idxFile)) {
                tmpIdx.copyTo(idxFile, overwrite = true)
                tmpIdx.delete()
            }
        } catch (_: Throwable) {}
    }
    return index
}

class IndexedMkvSeekMap(private val index: MkvClusterIndex) : SeekMap {
    override fun isSeekable(): Boolean = index.offsets.isNotEmpty() && index.durationUs > 0L
    override fun getDurationUs(): Long = index.durationUs
    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (index.timesUs.isEmpty() || index.offsets.isEmpty()) {
            val pt = SeekPoint(0L, 0L)
            return SeekMap.SeekPoints(pt, pt)
        }
        val safeTimeUs = if (index.durationUs > 0L) timeUs.coerceIn(0L, index.durationUs) else timeUs.coerceAtLeast(0L)
        val raw = index.timesUs.binarySearch(safeTimeUs)
        val idx = (if (raw >= 0) raw else -raw - 2).coerceIn(0, index.timesUs.size - 1)
        val a = SeekPoint(index.timesUs[idx], index.offsets[idx])
        return if (idx + 1 < index.offsets.size) {
            SeekMap.SeekPoints(a, SeekPoint(index.timesUs[idx + 1], index.offsets[idx + 1]))
        } else {
            SeekMap.SeekPoints(a)
        }
    }
}

@OptIn(UnstableApi::class)
class IndexedMkvExtractorsFactory(
    private val file: File,
    private val knownDurationUs: Long = 0L
) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> {
        val defaultExtractors = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .createExtractors()
        return defaultExtractors.map { delegate ->
            IndexedMkvExtractorWrapper(delegate, file, knownDurationUs)
        }.toTypedArray()
    }

    override fun createExtractors(
        uri: Uri,
        responseHeaders: MutableMap<String, MutableList<String>>
    ): Array<Extractor> = createExtractors()
}

private class IndexedMkvExtractorWrapper(
    private val delegate: Extractor,
    private val file: File,
    private val knownDurationUs: Long
) : Extractor {
    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        delegate.init(object : ExtractorOutput by output {
            override fun seekMap(originalSeekMap: SeekMap) {
                val fileLengthBytes = file.length()
                if (isGenuineSeekMap(originalSeekMap, fileLengthBytes)) {
                    output.seekMap(originalSeekMap)
                    return
                }
                val nativeDur = originalSeekMap.durationUs.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                val seedDur = maxOf(knownDurationUs, nativeDur)
                val index = getOrBuildMkvIndex(file, seedDur)
                if (index.offsets.isNotEmpty() && index.durationUs > 0L) {
                    output.seekMap(IndexedMkvSeekMap(index))
                } else {
                    output.seekMap(ForcedSeekableExtractorWrapper.buildFallbackSeekMap(originalSeekMap, seedDur, fileLengthBytes, null))
                }
            }
        })
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = delegate.read(input, seekPosition)
    override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)
    override fun release() = delegate.release()
}

/**
 * MPEG-TS Seek Index: Contains packet offsets aligned to 188 bytes and corresponding timestamps.
 */
class TsIndex(val offsets: LongArray, val timesUs: LongArray, val durationUs: Long)

object TsIndexer {
    private const val P = 188

    fun build(file: File, minGapUs: Long = 2_000_000L): TsIndex {
        val offs = ArrayList<Long>()
        val times = ArrayList<Long>()
        var firstPts = -1L
        var lastPts = 0L
        var wrapBase = 0L
        var prevRaw = -1L
        var lastPat = -1L
        var lastKeyUs = Long.MIN_VALUE
        val buf = ByteArray(P * 4096)
        var base = 0L

        RandomAccessFile(file, "r").use { raf ->
            val start = findSync(raf)
            raf.seek(start)
            base = start
            while (true) {
                val readBytes = raf.read(buf)
                if (readBytes <= 0) break
                val n = readBytes - (readBytes % P)
                if (n <= 0) break
                for (o in 0 until n step P) {
                    val pos = base + o
                    if (buf[o] != 0x47.toByte()) continue
                    val pusi = (buf[o + 1].toInt() and 0x40) != 0
                    val pid = ((buf[o + 1].toInt() and 0x1F) shl 8) or (buf[o + 2].toInt() and 0xFF)
                    val afc = (buf[o + 3].toInt() shr 4) and 3
                    if (pid == 0 && pusi) {
                        lastPat = pos
                        continue
                    }
                    if (!pusi || (afc and 1) == 0) continue
                    var p = o + 4
                    var rai = false
                    if ((afc and 2) != 0) {
                        val afl = buf[p].toInt() and 0xFF
                        if (afl > 0 && p + 1 < o + P) rai = (buf[p + 1].toInt() and 0x40) != 0
                        p += 1 + afl
                    }
                    if (p + 14 > o + P) continue
                    val isVideoPes = buf[p].toInt() == 0 && buf[p + 1].toInt() == 0 && buf[p + 2].toInt() == 1 &&
                            (buf[p + 3].toInt() and 0xF0) == 0xE0
                    if (!isVideoPes || (!rai && offs.isNotEmpty()) || (buf[p + 7].toInt() and 0x80) == 0) continue
                    val raw = readPts(buf, p + 9)
                    if (prevRaw != -1L && raw + (1L shl 32) < prevRaw) wrapBase += (1L shl 33)
                    prevRaw = raw
                    val pts = raw + wrapBase
                    if (firstPts < 0) firstPts = pts
                    val tUs = (pts - firstPts) * 1_000_000L / 90_000L
                    lastPts = pts
                    if (tUs - lastKeyUs >= minGapUs || offs.isEmpty()) {
                        offs += if (lastPat >= 0 && pos - lastPat <= 10 * P) lastPat else pos
                        times += tUs
                        lastKeyUs = tUs
                    }
                }
                base += n
            }
        }
        val dur = if (lastPts > firstPts) {
            (lastPts - firstPts) * 1_000_000L / 90_000L + 2_000_000L
        } else {
            0L
        }
        return TsIndex(offs.toLongArray(), times.toLongArray(), dur)
    }

    private fun readPts(b: ByteArray, i: Int): Long =
        ((b[i].toLong() and 0x0E) shl 29) or ((b[i + 1].toLong() and 0xFF) shl 22) or
                ((b[i + 2].toLong() and 0xFE) shl 14) or ((b[i + 3].toLong() and 0xFF) shl 7) or ((b[i + 4].toLong() and 0xFE) shr 1)

    private fun findSync(raf: RandomAccessFile): Long {
        val check = ByteArray(P * 2)
        val read = raf.read(check)
        if (read >= P * 2) {
            for (i in 0 until P) {
                if (check[i] == 0x47.toByte() && check[i + P] == 0x47.toByte()) {
                    return i.toLong()
                }
            }
        }
        return 0L
    }
}

/**
 * Cached loader for TsIndex: scans once and saves movie.ts.idx for instant 0ms loads subsequently.
 */
fun getOrBuildTsIndex(file: File, knownDurationUs: Long = 0L): TsIndex {
    val idxFile = File(file.parentFile, "${file.name}.idx")
    if (idxFile.exists() && idxFile.lastModified() >= file.lastModified()) {
        try {
            DataInputStream(idxFile.inputStream().buffered()).use { dis ->
                val count = dis.readInt()
                val offsets = LongArray(count)
                val times = LongArray(count)
                for (i in 0 until count) offsets[i] = dis.readLong()
                for (i in 0 until count) times[i] = dis.readLong()
                val dur = dis.readLong()
                if (count > 0 && dur > 0) {
                    return TsIndex(offsets, times, dur)
                }
            }
        } catch (_: Throwable) {
            idxFile.delete()
        }
    }

    var index = TsIndexer.build(file)
    if (index.offsets.isEmpty() || index.durationUs <= 0L) {
        val durUs = if (index.durationUs > 0) index.durationUs else (if (knownDurationUs > 0) knownDurationUs else getTsFileDurationMs(file) * 1000L)
        val finalDurUs = if (durUs > 0) durUs else 3600_000_000L
        val numSegments = 120
        val offsets = LongArray(numSegments)
        val times = LongArray(numSegments)
        val len = file.length()
        for (i in 0 until numSegments) {
            times[i] = (finalDurUs * i) / numSegments
            var pos = (len * i) / numSegments
            pos = (pos / 188L) * 188L
            offsets[i] = pos.coerceIn(0L, (len - 188L).coerceAtLeast(0L))
        }
        index = TsIndex(offsets, times, finalDurUs)
    }

    try {
        DataOutputStream(idxFile.outputStream().buffered()).use { dos ->
            dos.writeInt(index.offsets.size)
            for (off in index.offsets) dos.writeLong(off)
            for (t in index.timesUs) dos.writeLong(t)
            dos.writeLong(index.durationUs)
        }
    } catch (_: Throwable) {}

    return index
}

class IndexedSeekMap(private val ix: TsIndex) : SeekMap {
    override fun isSeekable(): Boolean = true
    override fun getDurationUs(): Long = ix.durationUs
    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (ix.timesUs.isEmpty()) {
            val pt = SeekPoint(timeUs, 0L)
            return SeekMap.SeekPoints(pt, pt)
        }
        val idx = ix.timesUs.binarySearch(timeUs).let { if (it >= 0) it else -it - 2 }.coerceIn(0, ix.timesUs.size - 1)
        val a = SeekPoint(ix.timesUs[idx], ix.offsets[idx])
        return if (idx + 1 < ix.offsets.size) {
            SeekMap.SeekPoints(a, SeekPoint(ix.timesUs[idx + 1], ix.offsets[idx + 1]))
        } else {
            SeekMap.SeekPoints(a)
        }
    }
}

@OptIn(UnstableApi::class)
class IndexedTsExtractor(private val indexProvider: () -> TsIndex) : Extractor {
    constructor(ix: TsIndex) : this({ ix })

    private val ix: TsIndex by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { indexProvider() }

    private val delegate = TsExtractor(
        DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM
    )

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        delegate.init(object : ExtractorOutput by output {
            override fun seekMap(map: SeekMap) {
                output.seekMap(IndexedSeekMap(ix))
            }
        })
    }

    override fun read(input: ExtractorInput, pos: PositionHolder): Int = delegate.read(input, pos)

    override fun seek(position: Long, timeUs: Long) {
        val i = ix.offsets.indexOf(position).takeIf { it >= 0 }
        delegate.seek(position, if (i != null && i < ix.timesUs.size) ix.timesUs[i] else timeUs)
    }

    override fun release() = delegate.release()
}

/**
 * Scans an fMP4 file to locate byte offsets of all top-level `moof` (Movie Fragment) boxes.
 */
fun scanMoofOffsets(file: File): LongArray? {
    if (!file.exists() || file.length() < 16) return null
    return try {
        val offsets = mutableListOf<Long>()
        RandomAccessFile(file, "r").use { raf ->
            var pos = 0L
            val len = raf.length()
            val header = ByteArray(8)
            while (pos + 8 <= len) {
                raf.seek(pos)
                raf.readFully(header)
                val size = ((header[0].toLong() and 0xFF) shl 24) or
                        ((header[1].toLong() and 0xFF) shl 16) or
                        ((header[2].toLong() and 0xFF) shl 8) or
                        (header[3].toLong() and 0xFF)
                val type = String(header, 4, 4, Charsets.US_ASCII)

                val boxSize = if (size == 1L) {
                    raf.readLong()
                } else if (size == 0L) {
                    len - pos
                } else {
                    size
                }

                if (type == "moof") {
                    offsets.add(pos)
                }

                if (boxSize <= 0 || boxSize > len - pos) break
                pos += boxSize
            }
        }
        if (offsets.isNotEmpty()) offsets.toLongArray() else null
    } catch (_: Throwable) {
        null
    }
}

/**
 * Scans an MPEG-TS file to extract presentation timestamps (PTS) from the beginning
 * and end of the file, returning media duration in milliseconds.
 */
fun getTsFileDurationMs(file: File): Long {
    if (!file.exists() || file.length() < 188L * 10L) return 0L
    return try {
        RandomAccessFile(file, "r").use { raf ->
            val len = raf.length()
            val bufSize = (188 * 500).coerceAtMost(len.toInt())
            val buf = ByteArray(bufSize)

            raf.seek(0L)
            val readStart = raf.read(buf)
            val firstPts = findFirstPtsInBuffer(buf, readStart) ?: return@use 0L

            val endOffset = (len - bufSize).coerceAtLeast(0L)
            raf.seek(endOffset)
            val readEnd = raf.read(buf)
            val lastPts = findLastPtsInBuffer(buf, readEnd) ?: return@use 0L

            if (lastPts > firstPts) {
                (lastPts - firstPts) / 90L
            } else {
                0L
            }
        }
    } catch (_: Throwable) {
        0L
    }
}

private fun findFirstPtsInBuffer(buf: ByteArray, length: Int): Long? {
    var i = 0
    while (i <= length - 188) {
        if (buf[i] == 0x47.toByte()) {
            val pts = extractPtsFromTsPacket(buf, i)
            if (pts != null) return pts
            i += 188
        } else {
            i++
        }
    }
    return null
}

private fun findLastPtsInBuffer(buf: ByteArray, length: Int): Long? {
    var lastPts: Long? = null
    var i = 0
    while (i <= length - 188) {
        if (buf[i] == 0x47.toByte()) {
            val pts = extractPtsFromTsPacket(buf, i)
            if (pts != null) lastPts = pts
            i += 188
        } else {
            i++
        }
    }
    return lastPts
}

private fun extractPtsFromTsPacket(buf: ByteArray, offset: Int): Long? {
    val b1 = buf[offset + 1].toInt() and 0xFF
    val pusi = (b1 and 0x40) != 0
    if (!pusi) return null

    val b3 = buf[offset + 3].toInt() and 0xFF
    val adaptFieldControl = (b3 and 0x30) shr 4
    var payloadStart = offset + 4
    if (adaptFieldControl == 2 || adaptFieldControl == 3) {
        val adaptLength = buf[offset + 4].toInt() and 0xFF
        payloadStart = offset + 5 + adaptLength
    }
    if (payloadStart + 14 > offset + 188) return null

    if (buf[payloadStart] == 0.toByte() && buf[payloadStart + 1] == 0.toByte() && buf[payloadStart + 2] == 1.toByte()) {
        val streamId = buf[payloadStart + 3].toInt() and 0xFF
        if (streamId in 0xE0..0xEF || streamId in 0xC0..0xDF) {
            val ptsFlags = (buf[payloadStart + 7].toInt() and 0xC0) shr 6
            if (ptsFlags == 2 || ptsFlags == 3) {
                val ptsOffset = payloadStart + 9
                val p0 = buf[ptsOffset].toLong() and 0xFF
                val p1 = buf[ptsOffset + 1].toLong() and 0xFF
                val p2 = buf[ptsOffset + 2].toLong() and 0xFF
                val p3 = buf[ptsOffset + 3].toLong() and 0xFF
                val p4 = buf[ptsOffset + 4].toLong() and 0xFF
                return ((p0 and 0x0E) shl 29) or ((p1 and 0xFF) shl 22) or ((p2 and 0xFE) shl 14) or ((p3 and 0xFF) shl 7) or ((p4 and 0xFE) shr 1)
            }
        }
    }
    return null
}

/**
 * Wraps an Extractor to ensure it is always seekable for local fMP4/MP4 playback.
 */
class ForcedSeekableExtractorWrapper(
    private val delegate: Extractor,
    private val durationUs: Long,
    private val fileLengthBytesProvider: () -> Long,
    private val moofOffsetsProvider: () -> LongArray? = { null }
) : Extractor {
    constructor(
        delegate: Extractor,
        durationUs: Long,
        fileLengthBytes: Long,
        moofOffsets: LongArray? = null
    ) : this(delegate, durationUs, { fileLengthBytes }, { moofOffsets })

    override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

    override fun init(output: ExtractorOutput) {
        delegate.init(object : ExtractorOutput by output {
            override fun seekMap(originalSeekMap: SeekMap) {
                val len = fileLengthBytesProvider()
                if (isGenuineSeekMap(originalSeekMap, len)) {
                    output.seekMap(originalSeekMap)
                    return
                }
                output.seekMap(buildFallbackSeekMap(originalSeekMap, durationUs, len, moofOffsetsProvider()))
            }
        })
    }

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = delegate.read(input, seekPosition)
    override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)
    override fun release() = delegate.release()

    companion object {
        internal fun buildFallbackSeekMap(
            originalSeekMap: SeekMap,
            durationUs: Long,
            fileLengthBytes: Long,
            moofs: LongArray?
        ): SeekMap {
            val finalDurationUs = if (originalSeekMap.durationUs > 0L && originalSeekMap.durationUs != C.TIME_UNSET) {
                originalSeekMap.durationUs
            } else if (durationUs > 0L) {
                durationUs
            } else {
                C.TIME_UNSET
            }

            return object : SeekMap {
                override fun isSeekable(): Boolean = true
                override fun getDurationUs(): Long = finalDurationUs

                override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
                    if (fileLengthBytes <= 0L || finalDurationUs <= 0L) {
                        val pt = SeekPoint(timeUs, 0L)
                        return SeekMap.SeekPoints(pt, pt)
                    }

                    val safeTimeUs = timeUs.coerceIn(0L, finalDurationUs)
                    val fraction = safeTimeUs.toDouble() / finalDurationUs.toDouble()

                    val position = if (moofs != null && moofs.isNotEmpty()) {
                        val index = ((moofs.size - 1) * fraction).toInt().coerceIn(0, moofs.size - 1)
                        moofs[index]
                    } else {
                        val pos = (fraction * fileLengthBytes).toLong()
                        pos.coerceIn(0L, fileLengthBytes - 1L)
                    }

                    val pt = SeekPoint(safeTimeUs, position)
                    return SeekMap.SeekPoints(pt, pt)
                }
            }
        }
    }
}

/**
 * Custom ExtractorsFactory for local playback that lazily ensures extractors produce
 * a genuine seekable SeekMap without performing heavy disk scans on the Main thread.
 */
@OptIn(UnstableApi::class)
class SeekableExtractorsFactory(
    private val durationUs: Long,
    private val file: File?
) : ExtractorsFactory {
    private val fileLengthBytes: Long by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { file?.length() ?: 0L }
    private val moofOffsets: LongArray? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { file?.let { scanMoofOffsets(it) } }

    override fun createExtractors(): Array<Extractor> {
        val defaultFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
                        DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                        DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS or
                        DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM
            )
            .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE)

        return defaultFactory.createExtractors().map {
            ForcedSeekableExtractorWrapper(it, durationUs, { fileLengthBytes }, { moofOffsets })
        }.toTypedArray()
    }

    override fun createExtractors(uri: Uri, responseHeaders: MutableMap<String, MutableList<String>>): Array<Extractor> {
        return createExtractors()
    }
}
