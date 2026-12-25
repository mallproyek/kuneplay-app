package com.kuneplay.app.core.addons

import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ParsedCatalogResponse(
    val items: List<MediaItem>,
    val rawItemCount: Int,
    val nextSkip: Int? = null
)

object HomeCatalogParser {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    fun parseCatalog(
        payload: String,
        addonName: String = "Stremio",
        maxItems: Int? = null
    ): List<MediaItem> {
        return parseCatalogResponse(
            payload = payload,
            addonName = addonName,
            maxItems = maxItems
        ).items
    }

    fun parseCatalogResponse(
        payload: String,
        addonName: String = "Stremio",
        currentSkip: Int? = null,
        maxItems: Int? = null
    ): ParsedCatalogResponse {
        val root = try {
            json.parseToJsonElement(payload) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: return ParsedCatalogResponse(emptyList(), 0, null)

        val metas = root.array("metas")
        val parsedItems = buildList {
            val seenKeys = mutableSetOf<String>()
            for (element in metas) {
                if (maxItems != null && size >= maxItems) break

                val meta = element as? JsonObject ?: continue
                val id = meta.string("id")
                val typeStr = meta.string("type") ?: "movie"
                val rawName = meta.string("name") ?: meta.string("title")
                val posterPreview = meta.string("poster")

                if (id.isNullOrBlank() || rawName.isNullOrBlank()) {
                    continue
                }
                val cleanName = rawName.replace('\u2800', ' ').trim()
                if (cleanName.isBlank() && posterPreview.isNullOrBlank()) {
                    continue
                }
                val name = cleanName

                val hintsObj = meta["behaviorHints"] as? JsonObject
                val isLiveHint = hintsObj?.boolean("isLive") == true ||
                    hintsObj?.string("type")?.equals("channel", ignoreCase = true) == true ||
                    hintsObj?.string("type")?.equals("live", ignoreCase = true) == true

                val isVodId = id.startsWith("tt", ignoreCase = true) ||
                    id.all { it.isDigit() } ||
                    listOf("tmdb:", "imdb:", "kitsu:", "anilist:", "mal:", "jikan:", "tmdb/").any { id.startsWith(it, ignoreCase = true) }

                val isLiveTv = typeStr.equals("channel", ignoreCase = true) ||
                    typeStr.equals("live", ignoreCase = true) ||
                    typeStr.equals("tv_channel", ignoreCase = true) ||
                    isLiveHint ||
                    (typeStr.equals("tv", ignoreCase = true) && !isVodId)

                val mediaType = when {
                    isLiveTv -> MediaType.LIVE_TV
                    typeStr.equals("series", ignoreCase = true) || typeStr.equals("tv", ignoreCase = true) -> MediaType.TV_SERIES
                    typeStr.equals("anime", ignoreCase = true) -> MediaType.ANIME
                    else -> MediaType.MOVIE
                }

                val landscapePoster = meta.string("landscapePoster")?.takeIf { it.isNotBlank() }
                val poster = meta.string("poster")
                val backdrop = meta.string("banner") ?: meta.string("background") ?: landscapePoster
                val logo = meta.string("logo")
                val year = meta.string("releaseInfo")?.take(4)?.toIntOrNull()
                    ?: meta.string("year")?.take(4)?.toIntOrNull()
                    ?: meta.string("released")?.take(4)?.toIntOrNull()
                val rating = meta.addonString("imdbRating") ?: meta.addonString("rating")
                val parsedGenres = meta.parseAddonGenres()
                val parsedContentRating = meta.parseAddonContentRating()

                val stableKey = "$typeStr:$id"
                if (seenKeys.add(stableKey)) {
                    add(
                        MediaItem(
                            id = id,
                            title = name,
                            url = "stremio_type:$typeStr",
                            posterUrl = poster,
                            backdropUrl = backdrop,
                            type = mediaType,
                            year = year,
                            rating = rating,
                            provider = addonName,
                            logoUrl = logo,
                            contentRating = parsedContentRating,
                            genres = parsedGenres
                        )
                    )
                }
            }
        }

        val nextSkip = if (metas.size > 0) {
            (currentSkip ?: 0) + metas.size
        } else {
            null
        }

        return ParsedCatalogResponse(
            items = parsedItems,
            rawItemCount = metas.size,
            nextSkip = nextSkip
        )
    }

    private fun JsonObject.string(name: String): String? = addonString(name)

    private fun JsonObject.boolean(name: String): Boolean? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is kotlinx.serialization.json.JsonNull) return null
        return primitive.booleanOrNull ?: primitive.contentOrNull?.toBooleanStrictOrNull()
    }

    private fun JsonObject.int(name: String): Int? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is kotlinx.serialization.json.JsonNull) return null
        return primitive.intOrNull ?: primitive.contentOrNull?.toIntOrNull()
    }

    private fun JsonObject.array(name: String): JsonArray =
        this[name] as? JsonArray ?: JsonArray(emptyList())
}

internal fun JsonObject.addonString(name: String): String? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    if (primitive is kotlinx.serialization.json.JsonNull) return null
    val content = primitive.contentOrNull?.trim() ?: return null
    if (content.isBlank() || content.equals("null", ignoreCase = true)) return null
    return content
}

internal fun JsonObject.parseAddonGenres(): List<String> = buildList {
    fun addFromElem(elem: kotlinx.serialization.json.JsonElement?) {
        when (elem) {
            is JsonArray -> {
                for (it in elem) {
                    val p = it as? JsonPrimitive
                    val s = if (p != null && p !is kotlinx.serialization.json.JsonNull) p.contentOrNull?.trim() else null
                    if (!s.isNullOrBlank() && !s.equals("null", ignoreCase = true)) add(s)
                }
            }
            is JsonPrimitive -> {
                if (elem !is kotlinx.serialization.json.JsonNull) {
                    elem.contentOrNull?.split(",")?.forEach {
                        val s = it.trim()
                        if (s.isNotBlank() && !s.equals("null", ignoreCase = true)) add(s)
                    }
                }
            }
            else -> {}
        }
    }
    addFromElem(this@parseAddonGenres["genres"])
    addFromElem(this@parseAddonGenres["genre"])
}.distinct()

internal fun JsonObject.parseAddonContentRating(): String? =
    addonString("ageRating") ?: addonString("contentRating") ?: addonString("certification")
