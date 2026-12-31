package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.anyfilm.AnyFilmBackend
import com.kuneplay.app.core.anyfilm.data.model.CastMember as AnyFilmCastMember
import com.kuneplay.app.core.anyfilm.data.model.Episode as AnyFilmEpisode
import com.kuneplay.app.core.anyfilm.data.model.MovieSubject as AnyFilmMovieSubject
import com.kuneplay.app.core.anyfilm.data.model.PlayInfo as AnyFilmPlayInfo
import com.kuneplay.app.core.anyfilm.data.preferences.PreferencesManager
import com.kuneplay.app.core.anyfilm.data.repository.MovieRepository
import com.kuneplay.app.core.model.AudioReleaseType
import com.kuneplay.app.core.model.CastMember
import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamContainer
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.StreamSource
import com.kuneplay.app.core.model.SubtitleTrack
import com.kuneplay.app.core.model.UniversalPlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Adapters that expose the migrated AnyFilm 4.11 repository/network stack as Kuneplay
 * [UniversalPlugin] providers. The original Kuneplay native scrapers are retained and used
 * as fallback when the migrated backend is unavailable or returns no usable result.
 */
private const val ANYFILM_EPISODE_MARKER = "anyfilm-ep|"

private data class AnyFilmEpisodePayload(
    val subjectId: String,
    val season: Int,
    val episode: Int
)

private fun encodeAnyFilmEpisode(subjectId: String, season: Int, episode: Int): String =
    "$ANYFILM_EPISODE_MARKER$subjectId|$season|$episode"

private fun decodeAnyFilmEpisode(payload: String): AnyFilmEpisodePayload? {
    if (!payload.startsWith(ANYFILM_EPISODE_MARKER)) return null
    val raw = payload.removePrefix(ANYFILM_EPISODE_MARKER)
    val parts = raw.split('|')
    if (parts.size < 3) return null
    val episode = parts.last().toIntOrNull() ?: return null
    val season = parts[parts.size - 2].toIntOrNull() ?: return null
    val subjectId = parts.subList(0, parts.size - 2).joinToString("|").trim()
    if (subjectId.isEmpty()) return null
    return AnyFilmEpisodePayload(subjectId, season, episode)
}

private fun AnyFilmMovieSubject.toMediaItem(providerName: String, tvType: MediaType): MediaItem {
    val parsedYear = Regex("""(19|20)\d{2}""").find(year.orEmpty())?.value?.toIntOrNull()
    val episodeCount = seasonList.sumOf { it.episodeList.size }.takeIf { it > 0 }
    return MediaItem(
        id = id,
        title = name,
        url = deepLink.ifBlank { "https://anifam.net/anime/$id" },
        posterUrl = poster.takeIf { it.isNotBlank() },
        backdropUrl = backdrop?.takeIf { it.isNotBlank() } ?: poster.takeIf { it.isNotBlank() },
        type = if (isTvShow) tvType else MediaType.MOVIE,
        year = parsedYear,
        rating = rating?.takeIf { it.isNotBlank() },
        provider = providerName,
        genres = genres,
        episodeCount = episodeCount
    )
}

private fun AnyFilmCastMember.toKuneplayCast(): CastMember = CastMember(
    id = avatar.ifBlank { name },
    name = name.ifBlank { "Unknown" },
    character = role.takeIf { it.isNotBlank() },
    profileUrl = avatar.takeIf { it.isNotBlank() }
)

private fun AnyFilmMovieSubject.toMediaDetail(
    providerName: String,
    tvType: MediaType,
    episodes: List<EpisodeItem>,
    fallbackItem: MediaItem
): MediaDetail {
    val audioTypes = buildSet {
        add(AudioReleaseType.SUB)
        if (dubs.any { it.equals("Dub", ignoreCase = true) }) add(AudioReleaseType.DUB)
    }
    return MediaDetail(
        id = id,
        title = name.ifBlank { fallbackItem.title },
        url = deepLink.ifBlank { fallbackItem.url },
        posterUrl = poster.takeIf { it.isNotBlank() } ?: fallbackItem.posterUrl,
        backdropUrl = backdrop?.takeIf { it.isNotBlank() } ?: poster.takeIf { it.isNotBlank() } ?: fallbackItem.backdropUrl,
        type = if (isTvShow) tvType else MediaType.MOVIE,
        year = Regex("""(19|20)\d{2}""").find(year.orEmpty())?.value?.toIntOrNull() ?: fallbackItem.year,
        synopsis = description.takeIf { it.isNotBlank() },
        genres = genres,
        duration = duration?.takeIf { it.isNotBlank() },
        episodes = episodes,
        rating = rating?.takeIf { it.isNotBlank() } ?: fallbackItem.rating,
        provider = providerName,
        cast = cast.map { it.toKuneplayCast() },
        availableAudioTypes = audioTypes
    )
}

private fun AnyFilmEpisode.toEpisodeItem(subject: AnyFilmMovieSubject, providerName: String): EpisodeItem {
    val season = seasonNumber.coerceAtLeast(0)
    val ep = episodeNumber.coerceAtLeast(0)
    val thumbnail = stillPath.takeIf { it.isNotBlank() }?.let { path ->
        if (path.startsWith("http")) path else "https://anifam.net/${path.trimStart('/')}"
    } ?: subject.poster.takeIf { it.isNotBlank() }
    return EpisodeItem(
        id = episodeId,
        title = title.ifBlank { "Episode $ep" },
        seasonNumber = season,
        episodeNumber = ep,
        data = encodeAnyFilmEpisode(subject.id, season, ep),
        thumbnail = thumbnail,
        duration = duration.takeIf { it.isNotBlank() },
        audioType = AudioReleaseType.SUB,
        availableLanguages = emptyList()
    )
}

private fun AnyFilmPlayInfo.toStreamResult(providerName: String): StreamResult {
    val subtitles = subTitleList.mapNotNull { sub ->
        val url = sub.url.trim()
        if (!url.startsWith("http")) return@mapNotNull null
        val label = sub.language.trim().ifBlank { "Subtitle" }
        SubtitleTrack(
            url = url,
            language = label,
            name = label,
            mimeType = when {
                sub.format.equals("vtt", ignoreCase = true) || url.contains(".vtt", ignoreCase = true) -> "text/vtt"
                sub.format.equals("srt", ignoreCase = true) || url.contains(".srt", ignoreCase = true) -> "application/x-subrip"
                else -> null
            }
        )
    }.distinctBy { it.url }
    val streams = streamList.mapNotNull { item ->
        val url = item.url.trim()
        if (!url.startsWith("http")) return@mapNotNull null
        val quality = item.quality.trim().ifBlank { "Auto" }
        val isHls = url.contains(".m3u8", ignoreCase = true)
        val isDash = url.contains(".mpd", ignoreCase = true)
        StreamSource(
            url = url,
            serverName = "$providerName • $quality",
            resolutionLabel = quality,
            quality = quality,
            isM3u8 = isHls,
            headers = parseCookieHeaders(item.cookie),
            addonId = providerName.lowercase().replace(" ", "_"),
            addonName = providerName,
            subtitles = subtitles,
            size = item.size.takeIf { it.isNotBlank() },
            container = when {
                isHls -> StreamContainer.HLS
                isDash -> StreamContainer.DASH
                else -> StreamContainer.AUTO
            },
            isAdaptive = isHls || isDash,
            sourceType = when {
                isHls -> "hls"
                isDash -> "dash"
                else -> null
            }
        )
    }.distinctBy { it.url }
    return StreamResult(streams = streams, subtitles = subtitles)
}

private fun parseCookieHeaders(raw: String): Map<String, String> {
    if (raw.isBlank()) return emptyMap()
    val headers = linkedMapOf<String, String>()
    val cookieParts = mutableListOf<String>()
    raw.split(';').forEach { part ->
        val trimmed = part.trim()
        if (trimmed.isEmpty()) return@forEach
        val idx = trimmed.indexOf('=')
        if (idx <= 0) {
            cookieParts.add(trimmed)
            return@forEach
        }
        val key = trimmed.substring(0, idx).trim()
        val value = trimmed.substring(idx + 1).trim()
        when {
            key.equals("User-Agent", ignoreCase = true) ||
                key.equals("Referer", ignoreCase = true) ||
                key.equals("Origin", ignoreCase = true) ||
                key.equals("Authorization", ignoreCase = true) ||
                key.equals("Accept", ignoreCase = true) -> headers[key] = value
            key.equals("Cookie", ignoreCase = true) -> cookieParts.add(value)
            else -> cookieParts.add("$key=$value")
        }
    }
    if (cookieParts.isNotEmpty()) {
        headers["Cookie"] = cookieParts.joinToString("; ")
    }
    return headers
}

private suspend fun resolveAnyFilmEpisodes(
    repository: MovieRepository,
    subject: AnyFilmMovieSubject,
    providerName: String
): List<EpisodeItem> {
    if (!subject.isTvShow) {
        return listOf(
            EpisodeItem(
                id = "${subject.id}:movie",
                title = subject.name,
                seasonNumber = 0,
                episodeNumber = 1,
                data = encodeAnyFilmEpisode(subject.id, 0, 0),
                thumbnail = subject.poster.takeIf { it.isNotBlank() },
                duration = subject.duration?.takeIf { it.isNotBlank() },
                audioType = AudioReleaseType.SUB
            )
        )
    }

    val seasonNumbers = subject.seasonList
        .map { it.season }
        .filter { it > 0 }
        .distinct()
        .sorted()
        .ifEmpty { (1..subject.totalSeasons.coerceAtLeast(1)).toList() }

    val result = mutableListOf<EpisodeItem>()
    for (season in seasonNumbers) {
        val episodes: List<AnyFilmEpisode> = runCatching { repository.getEpisodes(subject.id, season) }
            .getOrDefault(emptyList())
        if (episodes.isNotEmpty()) {
            episodes.forEach { ep -> result.add(ep.toEpisodeItem(subject, providerName)) }
        } else {
            // Fall back to season metadata embedded in the detail response.
            subject.seasonList.firstOrNull { it.season == season }?.episodeList?.forEach { ep ->
                result.add(
                    EpisodeItem(
                        id = "${subject.id}_S${season}_E${ep.episode}",
                        title = ep.title.ifBlank { "Episode ${ep.episode}" },
                        seasonNumber = season,
                        episodeNumber = ep.episode,
                        data = encodeAnyFilmEpisode(subject.id, season, ep.episode),
                        thumbnail = ep.stillPath.takeIf { it.isNotBlank() }?.let { path ->
                            if (path.startsWith("http")) path else "https://anifam.net/${path.trimStart('/')}"
                        } ?: subject.poster.takeIf { it.isNotBlank() },
                        duration = ep.duration.takeIf { it.isNotBlank() },
                        audioType = AudioReleaseType.SUB
                    )
                )
            }
        }
    }
    return result.sortedWith(compareBy<EpisodeItem> { it.seasonNumber }.thenBy { it.episodeNumber })
}

abstract class AnyFilmBackendProvider(
    override val name: String,
    private val preferenceProvider: String,
    override val mainUrl: String,
    override val supportedTypes: Set<MediaType>,
    private val tvMediaType: MediaType
) : UniversalPlugin {
    protected fun repositoryOrNull(): MovieRepository? =
        AnyFilmBackend.repositoryOrNull(preferenceProvider)

    override suspend fun getHomeCatalog(): List<CatalogRow> = withContext(Dispatchers.IO) {
        val repository = repositoryOrNull() ?: return@withContext emptyList()
        val items = runCatching { repository.getTrending(page = 1, pageSize = 20) }
            .getOrDefault(emptyList())
            .map { it.toMediaItem(name, tvMediaType) }
        if (items.isEmpty()) emptyList() else listOf(
            CatalogRow(
                title = "Trending",
                items = items,
                subtitle = name,
                eyebrow = name.uppercase()
            )
        )
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val keyword = query.trim()
        if (keyword.isEmpty()) return@withContext emptyList()
        val repository = repositoryOrNull() ?: return@withContext emptyList()
        runCatching { repository.search(keyword, page = 1) }
            .getOrDefault(emptyList())
            .map { it.toMediaItem(name, tvMediaType) }
    }

    protected suspend fun loadBackendDetail(mediaItem: MediaItem): MediaDetail? =
        withContext(Dispatchers.IO) {
            val repository = repositoryOrNull() ?: return@withContext null
            val subject = runCatching { repository.getDetail(mediaItem.id) }.getOrNull()
                ?: return@withContext null
            val episodes = runCatching { resolveAnyFilmEpisodes(repository, subject, name) }
                .getOrDefault(emptyList())
            if (subject.isTvShow && episodes.isEmpty()) return@withContext null
            subject.toMediaDetail(name, tvMediaType, episodes, mediaItem)
        }

    protected suspend fun loadBackendStreams(episodeData: String): StreamResult? =
        withContext(Dispatchers.IO) {
            val payload = decodeAnyFilmEpisode(episodeData) ?: return@withContext null
            val repository = repositoryOrNull() ?: return@withContext null
            val playInfo = runCatching {
                repository.getPlayInfo(
                    subjectId = payload.subjectId,
                    season = payload.season,
                    episode = payload.episode
                )
            }.getOrNull() ?: return@withContext null
            val result = playInfo.toStreamResult(name)
            if (result.streams.isEmpty()) null else result
        }
}

class AnyFilmMovieBoxProvider : AnyFilmBackendProvider(
    name = MovieBoxConstants.PROVIDER_NAME,
    preferenceProvider = PreferencesManager.PROVIDER_MOVIEBOX,
    mainUrl = "https://moviebox.ph",
    supportedTypes = setOf(MediaType.MOVIE, MediaType.TV_SERIES, MediaType.ANIME),
    tvMediaType = MediaType.TV_SERIES
) {
    private val fallback = MovieBoxScraper()

    override suspend fun getHomeCatalog(): List<CatalogRow> {
        val primary = runCatching { super.getHomeCatalog() }.getOrDefault(emptyList())
        return if (primary.isNotEmpty()) primary else fallback.getHomeCatalog()
    }

    override suspend fun search(query: String): List<MediaItem> {
        val primary = runCatching { super.search(query) }.getOrDefault(emptyList())
        val items = if (primary.isNotEmpty()) primary else fallback.search(query).map { it.copy(provider = name) }
        NativeScrapers.recordSearchResults(name, query, items)
        return items
    }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail {
        val primary = runCatching { loadBackendDetail(mediaItem) }.getOrNull()
        return primary ?: fallback.getDetails(mediaItem)
    }

    override suspend fun getStreamLinks(episodeData: String): StreamResult {
        val primary = runCatching { loadBackendStreams(episodeData) }.getOrNull()
        if (primary != null && primary.streams.isNotEmpty()) {
            val validated = NativeScrapers.validateStreams(primary)
            if (validated.streams.isNotEmpty()) return validated
        }
        return NativeScrapers.validateStreams(fallback.getStreams(episodeData))
    }
}

class AnyFilmAnifamProvider : AnyFilmBackendProvider(
    name = AnifamConstants.PROVIDER_NAME,
    preferenceProvider = PreferencesManager.PROVIDER_ANIFAM,
    mainUrl = AnifamConstants.BASE_URL,
    supportedTypes = setOf(MediaType.ANIME, MediaType.TV_SERIES),
    tvMediaType = MediaType.ANIME
) {
    private val fallback = AnifamScraper()

    override suspend fun getHomeCatalog(): List<CatalogRow> {
        val primary = runCatching { super.getHomeCatalog() }.getOrDefault(emptyList())
        return if (primary.isNotEmpty()) primary else fallback.getHomeCatalog()
    }

    override suspend fun search(query: String): List<MediaItem> {
        val primary = runCatching { super.search(query) }.getOrDefault(emptyList())
        val items = if (primary.isNotEmpty()) primary else fallback.search(query).map { it.copy(provider = name) }
        NativeScrapers.recordSearchResults(name, query, items)
        return items
    }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail {
        val primary = runCatching { loadBackendDetail(mediaItem) }.getOrNull()
        return primary ?: fallback.getDetails(mediaItem)
    }

    override suspend fun getStreamLinks(episodeData: String): StreamResult {
        val primary = runCatching { loadBackendStreams(episodeData) }.getOrNull()
        if (primary != null && primary.streams.isNotEmpty()) {
            val validated = NativeScrapers.validateStreams(primary)
            if (validated.streams.isNotEmpty()) return validated
        }
        return NativeScrapers.validateStreams(fallback.getStreams(episodeData))
    }
}

class AnyFilmCastleProvider : AnyFilmBackendProvider(
    name = "Castle",
    preferenceProvider = PreferencesManager.PROVIDER_CASTLE,
    mainUrl = "https://api.castlemov.in",
    supportedTypes = setOf(MediaType.MOVIE, MediaType.TV_SERIES, MediaType.ANIME),
    tvMediaType = MediaType.TV_SERIES
) {
    override suspend fun search(query: String): List<MediaItem> {
        val items = runCatching { super.search(query) }.getOrDefault(emptyList())
        NativeScrapers.recordSearchResults(name, query, items)
        return items
    }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail {
        return runCatching { loadBackendDetail(mediaItem) }.getOrNull() ?: MediaDetail(
            id = mediaItem.id,
            title = mediaItem.title,
            url = mediaItem.url,
            posterUrl = mediaItem.posterUrl,
            backdropUrl = mediaItem.backdropUrl,
            type = mediaItem.type,
            year = mediaItem.year,
            synopsis = null,
            provider = name
        )
    }

    override suspend fun getStreamLinks(episodeData: String): StreamResult {
        val primary = runCatching { loadBackendStreams(episodeData) }.getOrNull()
        return if (primary != null) NativeScrapers.validateStreams(primary) else StreamResult(emptyList())
    }
}

class AnyFilmMxPlayerProvider : AnyFilmBackendProvider(
    name = "MX Player",
    preferenceProvider = PreferencesManager.PROVIDER_MXPLAYER,
    mainUrl = "https://www.mxplayer.in",
    supportedTypes = setOf(MediaType.MOVIE, MediaType.TV_SERIES, MediaType.ANIME),
    tvMediaType = MediaType.TV_SERIES
) {
    override suspend fun search(query: String): List<MediaItem> {
        val items = runCatching { super.search(query) }.getOrDefault(emptyList())
        NativeScrapers.recordSearchResults(name, query, items)
        return items
    }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail {
        return runCatching { loadBackendDetail(mediaItem) }.getOrNull() ?: MediaDetail(
            id = mediaItem.id,
            title = mediaItem.title,
            url = mediaItem.url,
            posterUrl = mediaItem.posterUrl,
            backdropUrl = mediaItem.backdropUrl,
            type = mediaItem.type,
            year = mediaItem.year,
            synopsis = null,
            provider = name
        )
    }

    override suspend fun getStreamLinks(episodeData: String): StreamResult {
        val primary = runCatching { loadBackendStreams(episodeData) }.getOrNull()
        return if (primary != null) NativeScrapers.validateStreams(primary) else StreamResult(emptyList())
    }
}
