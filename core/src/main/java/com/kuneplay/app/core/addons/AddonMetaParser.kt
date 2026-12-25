package com.kuneplay.app.core.addons

import com.kuneplay.app.core.model.CastMember
import com.kuneplay.app.core.model.EpisodeItem
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaTrailer
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.util.TmdbMediaExtrasClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object AddonMetaParser {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun parse(
        payload: String,
        id: String = "",
        type: String = "movie",
        addonName: String = "Stremio"
    ): MediaDetail? = parseMeta(payload, addonName)

    fun parseMeta(
        payload: String,
        addonName: String = "Stremio"
    ): MediaDetail? {
        return try {
            val parsedElement = try {
                json.parseToJsonElement(payload)
            } catch (_: Exception) {
                return null
            }
            val root = parsedElement as? JsonObject ?: return null
            val meta = root["meta"] as? JsonObject ?: return null

            val id = meta.string("id")?.trim() ?: return null
            val rawType = meta.string("type") ?: "movie"
            val name = meta.string("name") ?: meta.string("title") ?: id
            val description = meta.string("description") ?: meta.string("overview")

            val year = meta.string("year")?.take(4)?.toIntOrNull()
                ?: meta.string("releaseInfo")?.take(4)?.toIntOrNull()
                ?: meta.string("released")?.take(4)?.toIntOrNull()

            val imdbRating = meta.string("imdbRating") ?: meta.string("rating")
            val poster = meta.string("poster")
            val background = meta.string("background")
                ?: meta.string("banner")
                ?: meta.string("landscapePoster")
            val logo = meta.string("logo")

            val genres = meta.parseAddonGenres()
            val contentRating = meta.parseAddonContentRating()

            val runtime = meta.string("runtime")

            val directors = (meta["director"] as? JsonArray)?.mapNotNull {
                (it as? JsonPrimitive)?.takeUnless { p -> p is kotlinx.serialization.json.JsonNull }?.contentOrNull?.trim()
            }?.filter { it.isNotBlank() }
                ?: (meta["directors"] as? JsonArray)?.mapNotNull {
                    (it as? JsonPrimitive)?.takeUnless { p -> p is kotlinx.serialization.json.JsonNull }?.contentOrNull?.trim()
                }?.filter { it.isNotBlank() }
                ?: meta.string("director")?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }
                ?: emptyList()

            val appExtrasCast = ((meta["app_extras"] as? JsonObject)?.get("cast") as? JsonArray)?.mapNotNull { elem ->
                (elem as? JsonObject)?.toCastMember()
            }?.takeIf { it.isNotEmpty() }

            val castMembers = appExtrasCast ?: (meta["cast"] as? JsonArray)?.mapNotNull { elem ->
                when (elem) {
                    is JsonObject -> elem.toCastMember()
                    is JsonPrimitive -> {
                        if (elem is kotlinx.serialization.json.JsonNull) return@mapNotNull null
                        val actorName = elem.contentOrNull?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) } ?: return@mapNotNull null
                        CastMember(
                            id = actorName,
                            name = actorName
                        )
                    }
                    else -> null
                }
            } ?: emptyList()

            val parsedTrailers = mutableListOf<MediaTrailer>()
            val seenTrailerKeys = HashSet<String>()
            fun addTrailerCandidate(
                rawSource: String?,
                rawType: String? = null,
                rawTitle: String? = null
            ) {
                val s = rawSource?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) } ?: return
                val fullUrl = if (s.startsWith("http://") || s.startsWith("https://")) s
                else "https://www.youtube.com/watch?v=$s"
                val ytKey = TmdbMediaExtrasClient.extractYoutubeKey(s)
                val dedupeKey = ytKey ?: fullUrl
                if (!seenTrailerKeys.add(dedupeKey)) return
                val normalizedType = rawType?.trim()?.takeIf { it.isNotBlank() } ?: "Trailer"
                val fallbackIndex = parsedTrailers.count { (it.type ?: "Trailer").equals(normalizedType, ignoreCase = true) } + 1
                val displayTitle = rawTitle?.trim()?.takeIf { it.isNotBlank() }
                    ?: if (fallbackIndex == 1) normalizedType else "$normalizedType $fallbackIndex"
                parsedTrailers.add(
                    MediaTrailer(
                        id = dedupeKey,
                        url = fullUrl,
                        title = displayTitle,
                        type = normalizedType,
                        thumbnailUrl = ytKey?.let(TmdbMediaExtrasClient::youtubeThumbnailUrl),
                        youtubeKey = ytKey
                    )
                )
            }

            (meta["trailers"] as? JsonArray)?.forEach { elem ->
                when (elem) {
                    is JsonObject -> addTrailerCandidate(
                        rawSource = elem.string("source") ?: elem.string("url"),
                        rawType = elem.string("type"),
                        rawTitle = elem.string("name") ?: elem.string("title")
                    )
                    is JsonPrimitive -> if (elem !is kotlinx.serialization.json.JsonNull) {
                        addTrailerCandidate(elem.contentOrNull)
                    }
                    else -> Unit
                }
            }
            (meta["trailerStreams"] as? JsonArray)?.forEach { elem ->
                val obj = elem as? JsonObject ?: return@forEach
                addTrailerCandidate(
                    rawSource = obj.string("ytId") ?: obj.string("source") ?: obj.string("url"),
                    rawType = obj.string("type") ?: "Trailer",
                    rawTitle = obj.string("title") ?: obj.string("name")
                )
            }
            if (parsedTrailers.isEmpty()) {
                meta.string("trailer")?.let { addTrailerCandidate(it) }
            }
            val trailerUrl = parsedTrailers.firstOrNull()?.url

            val hintsObj = meta["behaviorHints"] as? JsonObject
            val defaultVideoId = hintsObj?.string("defaultVideoId")
            val videosArr = (meta["videos"] as? JsonArray)?.filterIsInstance<JsonObject>() ?: emptyList()

            val isVodId = id.startsWith("tt", ignoreCase = true) ||
                id.all { it.isDigit() } ||
                listOf("tmdb:", "imdb:", "kitsu:", "anilist:", "mal:", "jikan:", "tmdb/").any { id.startsWith(it, ignoreCase = true) }

            val hasLiveHint = hintsObj?.boolean("isLive") == true ||
                hintsObj?.string("type")?.equals("channel", ignoreCase = true) == true ||
                hintsObj?.string("type")?.equals("live", ignoreCase = true) == true

            val isLiveTv = hasLiveHint ||
                rawType.equals("channel", ignoreCase = true) ||
                rawType.equals("tv_channel", ignoreCase = true) ||
                rawType.equals("live", ignoreCase = true) ||
                rawType.equals("livestream", ignoreCase = true) ||
                (rawType.equals("tv", ignoreCase = true) && !isVodId && videosArr.isEmpty())

            val hasEpisodeVideos = !isLiveTv && (
                videosArr.size > 1 ||
                videosArr.any { v ->
                    v.int("episode") != null ||
                        v.int("number") != null ||
                        v.int("season") != null ||
                        ((v.string("id")?.trim()?.equals(id, ignoreCase = true) == false) && defaultVideoId == null)
                }
            )

            val mediaType = when {
                isLiveTv -> MediaType.LIVE_TV
                rawType.equals("series", ignoreCase = true) || rawType.equals("tv", ignoreCase = true) -> MediaType.TV_SERIES
                rawType.equals("anime", ignoreCase = true) -> MediaType.ANIME
                hasEpisodeVideos -> MediaType.TV_SERIES
                else -> MediaType.MOVIE
            }

            val parsedEpisodes = videosArr.mapIndexedNotNull { index, vObj ->
                val videoId = vObj.string("id")?.trim() ?: return@mapIndexedNotNull null
                val epNum = vObj.int("episode") ?: vObj.int("number") ?: (index + 1)
                val sNum = vObj.int("season") ?: 1
                val epTitle = vObj.string("title") ?: vObj.string("name") ?: "Episode $epNum"
                val epThumbnail = vObj.string("thumbnail") ?: vObj.string("poster")
                val epOverview = vObj.string("overview") ?: vObj.string("description")
                val epRating = vObj.ratingString("imdbRating")
                    ?: vObj.ratingString("imdb_rating")
                    ?: vObj.ratingString("rating")
                    ?: vObj.ratingString("vote_average")
                val epDuration = vObj.string("runtime") ?: vObj.string("duration")
                EpisodeItem(
                    id = videoId,
                    title = epTitle,
                    seasonNumber = sNum,
                    episodeNumber = epNum,
                    data = videoId,
                    thumbnail = epThumbnail,
                    description = epOverview,
                    duration = epDuration,
                    rating = epRating
                )
            }

            val finalEpisodes = if (parsedEpisodes.isEmpty() && (isLiveTv || !defaultVideoId.isNullOrBlank() || mediaType == MediaType.MOVIE || mediaType == MediaType.LIVE_TV)) {
                val targetId = defaultVideoId ?: id
                listOf(
                    EpisodeItem(
                        id = targetId,
                        title = name,
                        seasonNumber = if (mediaType == MediaType.LIVE_TV) 0 else 1,
                        episodeNumber = 1,
                        data = targetId,
                        thumbnail = poster ?: background,
                        description = description
                    )
                )
            } else {
                parsedEpisodes
            }

            val imdbId = if (id.startsWith("tt")) id else meta.string("imdb_id") ?: meta.string("imdbId")

            // Record TMDB <-> IMDb ID mapping from Nuvio meta.links so downstream extras/branding
            // never burn a Cloudflare /3/find/tt... lookup.
            val linkedTmdbId = extractTmdbIdFromLinks(meta)
            if (!linkedTmdbId.isNullOrBlank() && !imdbId.isNullOrBlank()) {
                runCatching {
                    com.kuneplay.app.core.util.TmdbBridge.recordIdMapping(
                        tmdbId = linkedTmdbId,
                        imdbId = imdbId,
                        isTv = mediaType == MediaType.TV_SERIES || mediaType == MediaType.ANIME
                    )
                }
            }

            val seasonPosters = parseSeasonPosters(meta, videosArr)

            MediaDetail(
                id = id,
                title = name,
                url = "stremio_type:$rawType",
                posterUrl = poster,
                backdropUrl = background,
                type = mediaType,
                year = year,
                synopsis = description,
                genres = genres,
                duration = runtime,
                episodes = finalEpisodes,
                rating = imdbRating,
                contentRating = contentRating,
                provider = addonName,
                cast = castMembers,
                logoUrl = logo,
                imdbId = imdbId,
                trailerUrl = trailerUrl,
                trailers = parsedTrailers,
                directors = directors,
                seasonPosters = seasonPosters
            )
        } catch (e: Exception) {
            try {
                android.util.Log.w("AddonMetaParser", "Failed to parse meta: ${e.message}", e)
            } catch (_: Throwable) {}
            null
        }
    }

    private fun JsonObject.ratingString(name: String): String? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is kotlinx.serialization.json.JsonNull) return null
        val raw = primitive.contentOrNull?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?: return null
        val parsed = raw.substringBefore('/').trim().toDoubleOrNull() ?: return null
        if (parsed <= 0.0 || parsed > 10.0) return null
        return String.format(java.util.Locale.US, "%.1f", parsed)
    }

    private val TMDB_LINK_ID_REGEX = Regex("""themoviedb\.org/(?:movie|tv)/(\d+)""", RegexOption.IGNORE_CASE)

    private fun extractTmdbIdFromLinks(meta: JsonObject): String? {
        val links = meta["links"] as? JsonArray ?: return null
        for (elem in links) {
            val obj = elem as? JsonObject ?: continue
            val url = obj.string("url") ?: continue
            val match = TMDB_LINK_ID_REGEX.find(url)
            if (match != null) {
                return match.groupValues[1]
            }
        }
        return null
    }

    private fun parseSeasonPosters(meta: JsonObject, videosArr: List<JsonObject>): Map<Int, String> {
        val map = LinkedHashMap<Int, String>()

        // 1. Explicit Stremio seasons array (e.g. Cinemeta / custom addons)
        val seasonsArr = meta["seasons"] as? JsonArray
        if (seasonsArr != null) {
            for (elem in seasonsArr) {
                val obj = elem as? JsonObject ?: continue
                val sNum = obj.int("season") ?: obj.int("seasonNumber") ?: obj.int("season_number") ?: continue
                val poster = obj.string("poster") ?: obj.string("posterUrl") ?: continue
                if (sNum > 0) map[sNum] = poster
            }
        }

        // 2. Nuvio app_extras.seasonPosters (1-indexed array of poster URLs)
        val appExtrasSeasonPosters = (meta["app_extras"] as? JsonObject)?.get("seasonPosters") as? JsonArray
        if (appExtrasSeasonPosters != null) {
            appExtrasSeasonPosters.forEachIndexed { idx, elem ->
                val sNum = idx + 1
                if (map.containsKey(sNum)) return@forEachIndexed
                when (elem) {
                    is JsonPrimitive -> {
                        if (elem !is kotlinx.serialization.json.JsonNull) {
                            val url = elem.contentOrNull?.trim()
                            if (!url.isNullOrBlank() && !url.equals("null", ignoreCase = true)) {
                                map[sNum] = url
                            }
                        }
                    }
                    is JsonObject -> {
                        val explicitSeason = elem.int("season") ?: elem.int("seasonNumber") ?: elem.int("season_number") ?: sNum
                        val url = elem.string("poster") ?: elem.string("posterUrl") ?: elem.string("url")
                        if (explicitSeason > 0 && !url.isNullOrBlank() && !map.containsKey(explicitSeason)) {
                            map[explicitSeason] = url
                        }
                    }
                    else -> Unit
                }
            }
        }

        // 3. Per-video seasonPoster field emitted by Nuvio Catalog
        for (vObj in videosArr) {
            val sNum = vObj.int("season") ?: continue
            if (sNum <= 0 || map.containsKey(sNum)) continue
            val poster = vObj.string("seasonPoster") ?: vObj.string("season_poster") ?: continue
            map[sNum] = poster
        }

        return map
    }

    private fun JsonObject.string(name: String): String? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is kotlinx.serialization.json.JsonNull) return null
        if (!primitive.isString && primitive.content.equals("null", ignoreCase = true)) return null
        val content = primitive.contentOrNull?.trim()
        return if (content.isNullOrBlank()) null else content
    }

    private fun JsonObject.int(name: String): Int? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is kotlinx.serialization.json.JsonNull) return null
        return primitive.intOrNull ?: primitive.contentOrNull?.toIntOrNull()
    }

    private fun JsonObject.boolean(name: String): Boolean? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is kotlinx.serialization.json.JsonNull) return null
        return primitive.booleanOrNull ?: primitive.contentOrNull?.toBooleanStrictOrNull()
    }

    private fun JsonObject.double(name: String): Double? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is kotlinx.serialization.json.JsonNull) return null
        return primitive.doubleOrNull ?: primitive.contentOrNull?.toDoubleOrNull()
    }

    private fun JsonObject.toCastMember(): CastMember? {
        val actorName = addonString("name") ?: addonString("actor") ?: return null
        val actorId = addonString("id") ?: actorName
        return CastMember(
            id = actorId,
            name = actorName,
            character = addonString("character"),
            profileUrl = addonString("photo")
                ?: addonString("profileUrl")
                ?: addonString("image")
        )
    }

    private fun JsonObject.stringList(name: String): List<String> =
        (this[name] as? JsonArray)?.mapNotNull {
            val p = it as? JsonPrimitive ?: return@mapNotNull null
            if (p is kotlinx.serialization.json.JsonNull || (!p.isString && p.content.equals("null", ignoreCase = true))) null
            else p.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() }
        } ?: emptyList()
}
