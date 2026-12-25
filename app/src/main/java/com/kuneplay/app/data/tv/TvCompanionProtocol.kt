package com.kuneplay.app.data.tv

import kotlinx.serialization.Serializable
import java.net.URI

object TvCompanionProtocol {
    const val PROTOCOL_VERSION: Int = 2
    const val MDNS_SERVICE_TYPE: String = "_euthopiar._tcp."
    const val DEFAULT_PORT: Int = 47831
    const val UDP_DISCOVERY_PORT: Int = 47832
    const val UDP_DISCOVER_MAGIC: String = "EUTHOPIAR_DISCOVER_V1"
    const val UDP_ANNOUNCE_MAGIC: String = "EUTHOPIAR_TV_V1"
    const val QR_URI_SCHEME: String = "euthopiar-tv"
    const val QR_URI_HOST: String = "pair"

    fun formatEpisodeTag(seasonNumber: Int?, episodeNumber: Int?): String? {
        val e = episodeNumber?.takeIf { it > 0 } ?: return null
        val s = seasonNumber?.takeIf { it > 0 }
        return if (s != null) "S$s E$e" else "E$e"
    }
}

enum class TvConnectionState {
    DISCONNECTED,
    CONNECTING,
    RECONNECTING,
    CONNECTED,
    ERROR
}

enum class TvRemoteMode {
    DPAD,
    TOUCHPAD
}

@Serializable
data class TvDevice(
    val id: String,
    val name: String,
    val host: String,
    val port: Int = TvCompanionProtocol.DEFAULT_PORT,
    val appVersion: String? = null,
    val isPaired: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis()
)

@Serializable
data class TvPairRequest(
    val pin: String,
    val deviceName: String,
    val protocolVersion: Int = TvCompanionProtocol.PROTOCOL_VERSION
)

@Serializable
data class TvPairResponse(
    val ok: Boolean = false,
    val token: String = "",
    val tvId: String = "",
    val tvName: String = "",
    val error: String? = null
)

@Serializable
data class TvHandoffPayload(
    val action: String = "play",
    val mediaId: String,
    val title: String,
    val mediaType: String,
    val provider: String? = null,
    val episodeData: String? = null,
    val episodeTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val streamUrl: String? = null,
    val streamHeaders: Map<String, String> = emptyMap(),
    val isM3u8: Boolean = false,
    val subtitleUrl: String? = null,
    val subtitleLabel: String? = null,
    val profileId: String = "default_user"
)

@Serializable
data class TvRemoteCommand(
    val command: String,
    val valueMs: Long? = null,
    val text: String? = null,
    val key: String? = null
)

@Serializable
data class TvNowPlayingState(
    val isPlaying: Boolean = false,
    val mediaId: String? = null,
    val title: String? = null,
    val episodeTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val posterUrl: String? = null,
    val activeInputFocused: Boolean = false,
    val currentInputHint: String? = null
)

@Serializable
data class TvConfigPushPayload(
    val repoUrls: List<String> = emptyList(),
    val stremioAddonUrls: List<String> = emptyList(),
    val activeDebridProvider: String? = null,
    val realDebridApiKey: String? = null,
    val allDebridApiKey: String? = null,
    val torBoxApiKey: String? = null,
    val debridEnabled: Boolean? = null
)

@Serializable
data class TvWsEnvelope(
    val type: String,
    val status: TvNowPlayingState? = null,
    val command: TvRemoteCommand? = null,
    val error: String? = null
)

@Serializable
data class TvUdpProbePacket(
    val magic: String = TvCompanionProtocol.UDP_DISCOVER_MAGIC,
    val nonce: String = ""
)

@Serializable
data class TvUdpReplyPacket(
    val magic: String = "",
    val tvId: String = "",
    val tvName: String = "",
    val port: Int = TvCompanionProtocol.DEFAULT_PORT,
    val version: String? = null,
    val protocolVersion: Int = 1
)

@Serializable
data class TvInfoResponse(
    val ok: Boolean = false,
    val tvId: String = "",
    val tvName: String = "",
    val port: Int = TvCompanionProtocol.DEFAULT_PORT,
    val appVersion: String? = null,
    val protocolVersion: Int = 1
)

data class TvPairUriData(
    val host: String,
    val port: Int,
    val pin: String,
    val tvName: String? = null
)

sealed interface TvPairEvent {
    data class Paired(val tv: TvDevice, val autoPairedViaQr: Boolean) : TvPairEvent
    data class Failed(val message: String, val hostPort: String?) : TvPairEvent
}

object TvPairUriParser {
    /**
     * Parses QR pairing deep links of the form:
     * euthopiar-tv://pair?host=192.168.1.42&port=47831&pin=123456[&name=Living%20Room%20TV]
     */
    fun parse(rawUri: String?): TvPairUriData? {
        val raw = rawUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        if (!uri.scheme.equals(TvCompanionProtocol.QR_URI_SCHEME, ignoreCase = true)) return null
        if (!uri.host.equals(TvCompanionProtocol.QR_URI_HOST, ignoreCase = true)) return null
        val params = parseQuery(uri.rawQuery.orEmpty())
        val host = params["host"]?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val port = params["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: TvCompanionProtocol.DEFAULT_PORT
        val pin = params["pin"]?.filter { it.isDigit() }?.takeIf { it.length == 6 } ?: return null
        val endpoint = TvEndpointParser.parseHostPort("$host:$port") ?: return null
        val name = params["name"]?.trim()?.takeIf { it.isNotBlank() }
        return TvPairUriData(host = endpoint.first, port = endpoint.second, pin = pin, tvName = name)
    }

    private fun parseQuery(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        rawQuery.split('&').forEach { part ->
            if (part.isBlank()) return@forEach
            val idx = part.indexOf('=')
            val k = if (idx >= 0) part.substring(0, idx) else part
            val v = if (idx >= 0) part.substring(idx + 1) else ""
            val dk = runCatching { java.net.URLDecoder.decode(k, "UTF-8") }.getOrDefault(k)
            val dv = runCatching { java.net.URLDecoder.decode(v, "UTF-8") }.getOrDefault(v)
            if (dk.isNotBlank()) out[dk] = dv
        }
        return out
    }
}

object TvHandoffSanitizer {

    fun isLocalOnlyUrl(url: String?): Boolean {
        val raw = url?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        val lower = raw.lowercase()
        if (lower.startsWith("file://") || lower.startsWith("content://") || raw.startsWith("/")) {
            return true
        }
        val host = runCatching { URI(raw).host }.getOrNull()?.lowercase()?.trim('[', ']')
        if (host != null) {
            return host == "127.0.0.1" ||
                host == "localhost" ||
                host == "0.0.0.0" ||
                host == "::1" ||
                host.startsWith("127.")
        }
        return false
    }

    fun sanitizeForRemoteTv(payload: TvHandoffPayload): TvHandoffPayload {
        val cleanStreamUrl = if (isLocalOnlyUrl(payload.streamUrl)) null else payload.streamUrl?.trim()?.ifBlank { null }
        val cleanSubUrl = if (isLocalOnlyUrl(payload.subtitleUrl)) null else payload.subtitleUrl?.trim()?.ifBlank { null }
        return payload.copy(
            streamUrl = cleanStreamUrl,
            streamHeaders = if (cleanStreamUrl != null) payload.streamHeaders else emptyMap(),
            isM3u8 = if (cleanStreamUrl != null) payload.isM3u8 else false,
            subtitleUrl = cleanSubUrl,
            subtitleLabel = if (cleanSubUrl != null) payload.subtitleLabel else null
        )
    }
}

object TvEndpointParser {

    fun parseHostPort(
        rawInput: String,
        defaultPort: Int = TvCompanionProtocol.DEFAULT_PORT
    ): Pair<String, Int>? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        val withScheme = if (trimmed.contains("://")) trimmed else "http://$trimmed"
        val parsed = runCatching { URI(withScheme) }.getOrNull() ?: return null
        val host = parsed.host?.trim()?.trim('[', ']')?.takeIf { it.isNotBlank() } ?: return null
        if (host.any { it.isWhitespace() }) return null

        val port = if (parsed.port in 1..65535) {
            parsed.port
        } else if (parsed.port == -1) {
            defaultPort
        } else {
            return null
        }

        // Reject malformed explicit port suffixes that URI.port left as -1 (e.g., "192.168.1.5:99999")
        val afterHost = trimmed
            .substringAfter("://", trimmed)
            .substringBefore("/")
        val colonIdx = afterHost.lastIndexOf(':')
        if (colonIdx >= 0 && !afterHost.endsWith("]")) {
            val portStr = afterHost.substring(colonIdx + 1)
            val explicitPort = portStr.toIntOrNull() ?: return null
            if (explicitPort !in 1..65535) return null
        }

        return host to port
    }
}
