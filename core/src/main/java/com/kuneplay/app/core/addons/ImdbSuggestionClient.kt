package com.kuneplay.app.core.addons

import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.util.FuzzySearchMatcher
import com.kuneplay.app.core.util.TmdbBridge
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

data class ImdbSuggestionResult(
    val items: List<MediaItem>,
    val suggestedQuery: String?
)

/**
 * Zero-Cloudflare typo-tolerant and space-insensitive title resolver backed by IMDb's public
 * static suggestion CDN (`v3.sg.media-imdb.com/suggestion`).
 *
 * Used when primary catalog search (Nuvio) returns no matching titles for misspelled or
 * concatenated queries (e.g. "breakingbad", "braking bad", "avngers", "interstelar", "3idiots").
 */
object ImdbSuggestionClient {

    private const val SUGGESTION_TIMEOUT_MS = 3_200L
    private const val MAX_QUERY_LENGTH = 48
    private val json = Json { ignoreUnknownKeys = true }

    private val ALLOWED_MOVIE_QIDS = setOf("movie", "tvmovie", "tvspecial")
    private val ALLOWED_SERIES_QIDS = setOf("tvseries", "tvminiseries")

    fun buildSuggestionUrl(rawQuery: String): String? {
        val folded = FuzzySearchMatcher.foldDiacritics(rawQuery)
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_QUERY_LENGTH)
        if (folded.length < 2) return null

        val first = folded.firstOrNull { it in 'a'..'z' || it in '0'..'9' } ?: '_'
        val encoded = URLEncoder.encode(folded, "UTF-8").replace("+", "%20")
        return "https://v3.sg.media-imdb.com/suggestion/$first/$encoded.json"
    }

    suspend fun suggest(
        rawQuery: String,
        httpGet: suspend (String) -> AddonHttpResult
    ): ImdbSuggestionResult {
        val url = buildSuggestionUrl(rawQuery) ?: return ImdbSuggestionResult(emptyList(), null)
        val outcome = try {
            withTimeoutOrNull(SUGGESTION_TIMEOUT_MS) {
                httpGet(url)
            } ?: AddonHttpResult(0, "")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            AddonHttpResult(0, "")
        }
        if (outcome.statusCode !in 200..299 || outcome.body.isBlank()) {
            return ImdbSuggestionResult(emptyList(), null)
        }
        return parseSuggestions(outcome.body, rawQuery)
    }

    internal fun parseSuggestions(payload: String, originalQuery: String): ImdbSuggestionResult {
        val root = runCatching { json.parseToJsonElement(payload) as? JsonObject }.getOrNull()
            ?: return ImdbSuggestionResult(emptyList(), null)
        val entries = root["d"] as? JsonArray ?: return ImdbSuggestionResult(emptyList(), null)

        val items = ArrayList<MediaItem>(8)
        val seenIds = HashSet<String>()

        for (elem in entries) {
            val obj = elem as? JsonObject ?: continue
            val id = obj.cleanString("id") ?: continue
            if (!id.startsWith("tt", ignoreCase = true)) continue
            if (!seenIds.add(id.lowercase(Locale.US))) continue

            val title = obj.cleanString("l") ?: continue
            val qid = obj.cleanString("qid")?.lowercase(Locale.US)
                ?: obj.cleanString("q")?.lowercase(Locale.US)?.replace(" ", "")
                ?: ""

            val mediaType = when {
                qid in ALLOWED_SERIES_QIDS -> MediaType.TV_SERIES
                qid in ALLOWED_MOVIE_QIDS -> MediaType.MOVIE
                else -> continue
            }

            val rawImageUrl = (obj["i"] as? JsonObject)?.cleanString("imageUrl")
            val posterUrl = rawImageUrl?.let(::resizeAmazonPosterUrl)
            val year = (obj["y"] as? JsonPrimitive)?.intOrNull
                ?: obj.cleanString("yr")?.take(4)?.toIntOrNull()
            val stremioType = if (mediaType == MediaType.TV_SERIES) "series" else "movie"

            items.add(
                MediaItem(
                    id = id,
                    title = title,
                    url = "stremio_type:$stremioType",
                    posterUrl = posterUrl,
                    backdropUrl = null,
                    type = mediaType,
                    year = year,
                    rating = null,
                    provider = "IMDb"
                )
            )
            if (items.size >= 10) break
        }

        if (items.isEmpty()) return ImdbSuggestionResult(emptyList(), null)

        val normOrig = FuzzySearchMatcher.normalize(originalQuery)
        val compactOrig = FuzzySearchMatcher.compact(originalQuery)

        // Pick the best canonical title for automatic Nuvio re-query:
        // prefer the highest fuzzy-match title among the top 4 IMDb hits (falls back to #1 IMDb rank).
        val topCandidates = items.take(4)
        val bestCandidate = topCandidates
            .withIndex()
            .maxWithOrNull(
                compareBy<IndexedValue<MediaItem>> { FuzzySearchMatcher.matchTier(it.value.title, originalQuery) }
                    .thenBy { -it.index }
            )?.value ?: items.first()

        val normCandidate = FuzzySearchMatcher.normalize(bestCandidate.title)
        val suggestedQuery = if (normCandidate.isNotBlank() && normCandidate != normOrig) {
            bestCandidate.title
        } else if (compactOrig.isNotBlank() && normCandidate != normOrig) {
            bestCandidate.title
        } else {
            null
        }

        return ImdbSuggestionResult(
            items = items,
            suggestedQuery = suggestedQuery
        )
    }

    private fun resizeAmazonPosterUrl(url: String): String {
        return if (url.contains("._V1_.")) {
            url.replace("._V1_.", "._V1_UX500_.")
        } else {
            url
        }
    }

    private fun JsonObject.cleanString(name: String): String? {
        val primitive = this[name] as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        val content = primitive.contentOrNull?.trim() ?: return null
        return if (content.isBlank() || content.equals("null", ignoreCase = true)) null else content
    }
}
