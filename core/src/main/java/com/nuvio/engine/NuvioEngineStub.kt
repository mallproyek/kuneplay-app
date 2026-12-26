package com.nuvio.engine

import java.io.Closeable
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NuvioTorrentProfile {
    Soft,
    Balanced,
    Fast,
}

enum class NuvioUploadMode {
    Disabled,
    Unlimited,
}

enum class NuvioEventType {
    TorrentError,
    StreamStopped,
}

data class NuvioEngineConfig(
    val dataDirectory: File,
    val cacheDirectory: File,
    val diskCacheCapacityBytes: Long,
    val torrentProfile: NuvioTorrentProfile,
    val uploadMode: NuvioUploadMode,
    val streamInactivityTimeoutMilliseconds: Long = 0L,
)

data class NuvioTorrentFile(
    val index: Int,
    val offset: Long,
    val size: Long,
    val path: String,
    val pathTruncated: Boolean = false,
)

data class NuvioStream(
    val id: String,
    val url: String,
    val fileIndex: Int,
    val fileSize: Long,
)

data class NuvioEngineStats(
    val diskCacheUsedBytes: Long = 0L,
    val diskCacheProtectedBytes: Long = 0L,
    val diskCacheReclaimedBytes: Long = 0L,
    val totalPayloadDownloadBytes: Long = 0L,
    val downloadRateBytesPerSecond: Long = 0L,
    val uploadRateBytesPerSecond: Long = 0L,
    val connectedPeers: Int = 0,
    val connectedSeeds: Int = 0,
)

data class NuvioStreamStats(
    val contiguousReadyBytes: Long = 0L,
    val bufferProgress: Float = 0f,
    val fileProgress: Float = 0f,
    val verifiedFileBytes: Long = 0L,
    val deliveredBytes: Long = 0L,
)

data class NuvioEngineEvent(
    val type: NuvioEventType,
    val sequence: Long = 0L,
    val requestId: Long = 0L,
    val droppedEvents: Long = 0L,
    val torrentId: String? = null,
    val streamId: String? = null,
    val fileIndex: Int? = null,
    val fileSize: Long = 0L,
    val message: String? = null,
)

/**
 * Compatibility stub replacing the missing `lib-nuvio-engine-android-0.1.6.aar` binary.
 * Non-P2P streaming, catalog browsing, downloads, and UI remain unaffected.
 */
class NuvioEngine private constructor() : Closeable {
    private val _stats = MutableStateFlow(NuvioEngineStats())
    val stats: StateFlow<NuvioEngineStats> = _stats.asStateFlow()

    private val _events = MutableSharedFlow<NuvioEngineEvent>(extraBufferCapacity = 1)
    val events: Flow<NuvioEngineEvent> = _events.asSharedFlow()

    suspend fun addMagnet(magnetUri: String): String {
        throw UnsupportedOperationException(UNAVAILABLE_MESSAGE)
    }

    suspend fun files(torrentId: String): List<NuvioTorrentFile> = emptyList()

    suspend fun prepareStream(
        torrentId: String,
        fileIndex: Int? = null,
        filenameHint: String? = null,
    ): NuvioStream {
        throw UnsupportedOperationException(UNAVAILABLE_MESSAGE)
    }

    fun currentStreamStats(streamId: String): NuvioStreamStats? = null

    suspend fun stopStream(streamId: String) = Unit

    suspend fun removeTorrent(torrentId: String) = Unit

    fun reclaimDiskCache(targetBytes: Long) = Unit

    fun shutdown() = Unit

    override fun close() = Unit

    companion object {
        const val version: String = "0.1.6-stub"
        const val protocolBackendVersion: String = "unavailable"
        private const val UNAVAILABLE_MESSAGE =
            "P2P torrent engine (lib-nuvio-engine-android-0.1.6.aar) is not bundled in this build."

        fun create(config: NuvioEngineConfig): NuvioEngine = NuvioEngine()
    }
}
