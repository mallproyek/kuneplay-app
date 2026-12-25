package com.kuneplay.app.ui.home

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.kuneplay.app.R
import com.kuneplay.app.core.model.CatalogRow
import java.util.Locale

data class LocalizedCatalogHeader(
    val title: String,
    val subtitle: String?,
    val eyebrow: String?,
)

/**
 * Presentation-layer localizer for Home Screen catalog row titles, subtitles, and eyebrows.
 *
 * Translates English catalog metadata coming from pre-generated JSON, [TmdbBridge], and common
 * Stremio/Nuvio addons into the active Android app locale across all 8 supported languages while
 * keeping raw English row identifiers intact for tab classification and deduplication.
 */
object HomeCatalogLocalizer {

    private data class RegionNameRes(
        @StringRes val placeRes: Int,
        @StringRes val adjRes: Int,
    )

    private val REGION_LOOKUP: Map<String, RegionNameRes> = mapOf(
        "global" to RegionNameRes(R.string.catalog_region_place_global, R.string.catalog_region_adj_global),
        "india" to RegionNameRes(R.string.catalog_region_place_india, R.string.catalog_region_adj_india),
        "indian" to RegionNameRes(R.string.catalog_region_place_india, R.string.catalog_region_adj_india),
        "pan-india" to RegionNameRes(R.string.catalog_region_place_pan_india, R.string.catalog_region_adj_pan_india),
        "south india" to RegionNameRes(R.string.catalog_region_place_south_india, R.string.catalog_region_adj_south_india),
        "south indian" to RegionNameRes(R.string.catalog_region_place_south_india, R.string.catalog_region_adj_south_india),
        "north india" to RegionNameRes(R.string.catalog_region_place_north_india, R.string.catalog_region_adj_north_india),
        "north indian" to RegionNameRes(R.string.catalog_region_place_north_india, R.string.catalog_region_adj_north_india),
        "telugu" to RegionNameRes(R.string.catalog_region_place_telugu, R.string.catalog_region_adj_telugu),
        "tamil" to RegionNameRes(R.string.catalog_region_place_tamil, R.string.catalog_region_adj_tamil),
        "malayalam" to RegionNameRes(R.string.catalog_region_place_malayalam, R.string.catalog_region_adj_malayalam),
        "kannada" to RegionNameRes(R.string.catalog_region_place_kannada, R.string.catalog_region_adj_kannada),
        "united states" to RegionNameRes(R.string.catalog_region_place_us, R.string.catalog_region_adj_us),
        "united kingdom" to RegionNameRes(R.string.catalog_region_place_gb, R.string.catalog_region_adj_gb),
        "south korea" to RegionNameRes(R.string.catalog_region_place_kr, R.string.catalog_region_adj_kr),
        "south korean" to RegionNameRes(R.string.catalog_region_place_kr, R.string.catalog_region_adj_kr),
        "korean" to RegionNameRes(R.string.catalog_region_place_kr, R.string.catalog_region_adj_kr),
        "japan" to RegionNameRes(R.string.catalog_region_place_jp, R.string.catalog_region_adj_jp),
        "japanese" to RegionNameRes(R.string.catalog_region_place_jp, R.string.catalog_region_adj_jp),
        "latin america" to RegionNameRes(R.string.catalog_region_place_latam, R.string.catalog_region_adj_latam),
        "latin american" to RegionNameRes(R.string.catalog_region_place_latam, R.string.catalog_region_adj_latam),
        "brazil" to RegionNameRes(R.string.catalog_region_place_br, R.string.catalog_region_adj_br),
        "brazilian" to RegionNameRes(R.string.catalog_region_place_br, R.string.catalog_region_adj_br),
        "spain" to RegionNameRes(R.string.catalog_region_place_es, R.string.catalog_region_adj_es),
        "spanish" to RegionNameRes(R.string.catalog_region_place_es, R.string.catalog_region_adj_es),
        "france" to RegionNameRes(R.string.catalog_region_place_fr, R.string.catalog_region_adj_fr),
        "french" to RegionNameRes(R.string.catalog_region_place_fr, R.string.catalog_region_adj_fr),
        "germany" to RegionNameRes(R.string.catalog_region_place_de, R.string.catalog_region_adj_de),
        "german" to RegionNameRes(R.string.catalog_region_place_de, R.string.catalog_region_adj_de),
        "italy" to RegionNameRes(R.string.catalog_region_place_it, R.string.catalog_region_adj_it),
        "italian" to RegionNameRes(R.string.catalog_region_place_it, R.string.catalog_region_adj_it),
        "nordic" to RegionNameRes(R.string.catalog_region_place_nordic, R.string.catalog_region_adj_nordic),
        "turkey" to RegionNameRes(R.string.catalog_region_place_tr, R.string.catalog_region_adj_tr),
        "turkish" to RegionNameRes(R.string.catalog_region_place_tr, R.string.catalog_region_adj_tr),
        "arabic" to RegionNameRes(R.string.catalog_region_place_ar, R.string.catalog_region_adj_ar),
        "chinese" to RegionNameRes(R.string.catalog_region_place_zh, R.string.catalog_region_adj_zh),
        "china" to RegionNameRes(R.string.catalog_region_place_zh, R.string.catalog_region_adj_zh),
        "thailand" to RegionNameRes(R.string.catalog_region_place_th, R.string.catalog_region_adj_th),
        "thai" to RegionNameRes(R.string.catalog_region_place_th, R.string.catalog_region_adj_th),
        "indonesia" to RegionNameRes(R.string.catalog_region_place_id, R.string.catalog_region_adj_id),
        "indonesian" to RegionNameRes(R.string.catalog_region_place_id, R.string.catalog_region_adj_id),
    )

    private val EXACT_TITLE_RES: Map<String, Int> = mapOf(
        // Global Core Feeds
        "trending today" to R.string.catalog_title_trending_today,
        "trending movies" to R.string.catalog_title_trending_movies,
        "popular movies" to R.string.catalog_title_popular_movies,
        "popular tv shows" to R.string.catalog_title_popular_tv_shows,
        "top rated movies" to R.string.catalog_title_top_rated_movies,
        "binge-worthy tv series" to R.string.catalog_title_binge_worthy_tv,

        // Anime Feeds
        "trending anime series" to R.string.catalog_title_trending_anime,
        "top rated anime series" to R.string.catalog_title_top_rated_anime,
        "popular anime movies" to R.string.catalog_title_popular_anime_movies,
        "action & shonen anime" to R.string.catalog_title_action_shonen_anime,
        "fantasy & sci-fi anime" to R.string.catalog_title_fantasy_scifi_anime,
        "comedy & slice of life anime" to R.string.catalog_title_comedy_sol_anime,
        "critically acclaimed anime films" to R.string.catalog_title_acclaimed_anime_films,

        // Progressive / Curated Genre Rails (38)
        "action & adventure" to R.string.catalog_prog_action_adventure,
        "sci-fi universes" to R.string.catalog_prog_scifi_universes,
        "mind-bending thrillers" to R.string.catalog_prog_mind_bending_thrillers,
        "horror nights" to R.string.catalog_prog_horror_nights,
        "comedy hits" to R.string.catalog_prog_comedy_hits,
        "animation spotlight" to R.string.catalog_prog_animation_spotlight,
        "crime mysteries" to R.string.catalog_prog_crime_mysteries,
        "epic fantasy & magic" to R.string.catalog_prog_epic_fantasy,
        "romantic stories" to R.string.catalog_prog_romantic_stories,
        "documentaries" to R.string.catalog_prog_documentaries,
        "korean dramas & cinema" to R.string.catalog_prog_korean_dramas,
        "anime series" to R.string.catalog_prog_anime_series,
        "japanese cinema" to R.string.catalog_prog_japanese_cinema,
        "bollywood & indian hits" to R.string.catalog_prog_bollywood_indian,
        "spanish cinema" to R.string.catalog_prog_spanish_cinema,
        "french cinema" to R.string.catalog_prog_french_cinema,
        "sci-fi & fantasy tv" to R.string.catalog_prog_scifi_fantasy_tv,
        "action & adventure tv" to R.string.catalog_prog_action_adventure_tv,
        "drama series" to R.string.catalog_prog_drama_series,
        "comedy tv series" to R.string.catalog_prog_comedy_tv_series,
        "family movie night" to R.string.catalog_prog_family_movie_night,
        "war & military" to R.string.catalog_prog_war_military,
        "historical epics" to R.string.catalog_prog_historical_epics,
        "musical & dance" to R.string.catalog_prog_musical_dance,
        "western classics" to R.string.catalog_prog_western_classics,
        "cyberpunk & tech" to R.string.catalog_prog_cyberpunk_tech,
        "superheroes & comics" to R.string.catalog_prog_superheroes_comics,
        "post-apocalyptic survival" to R.string.catalog_prog_post_apocalyptic,
        "space exploration" to R.string.catalog_prog_space_exploration,
        "heist & con artists" to R.string.catalog_prog_heist_con,
        "martial arts legends" to R.string.catalog_prog_martial_arts,
        "time travel" to R.string.catalog_prog_time_travel,
        "vampires & werewolves" to R.string.catalog_prog_vampires_werewolves,
        "coming of age" to R.string.catalog_prog_coming_of_age,
        "a24 indie spotlight" to R.string.catalog_prog_a24_indie,
        "critically acclaimed" to R.string.catalog_prog_critically_acclaimed,
        "blockbuster legends" to R.string.catalog_prog_blockbuster_legends,
        "hidden gems" to R.string.catalog_prog_hidden_gems,

        // India / South India Named Rails
        "bollywood hits" to R.string.catalog_in_bollywood_hits,
        "telugu cinema" to R.string.catalog_in_telugu_cinema,
        "telugu blockbusters" to R.string.catalog_in_telugu_blockbusters,
        "tamil cinema" to R.string.catalog_in_tamil_cinema,
        "malayalam cinema" to R.string.catalog_in_malayalam_cinema,
        "kannada cinema" to R.string.catalog_in_kannada_cinema,
        "indian action & masala" to R.string.catalog_in_action_masala,
        "indian thrillers & mysteries" to R.string.catalog_in_thrillers_mysteries,
        "indian romantic hits" to R.string.catalog_in_romantic_hits,
        "indian family drama" to R.string.catalog_in_family_drama,
        "indian crime & detective series" to R.string.catalog_in_crime_detective,
        "indian sci-fi & mythology" to R.string.catalog_in_scifi_mythology,
        "south indian action hits" to R.string.catalog_in_south_action_hits,
        "south indian thrillers" to R.string.catalog_in_south_thrillers,

        // Common Stremio / Addon Rail Names
        "popular" to R.string.catalog_title_popular_movies,
        "popular - movie" to R.string.catalog_title_popular_movies,
        "popular - movies" to R.string.catalog_title_popular_movies,
        "popular - series" to R.string.catalog_addon_popular_series,
        "popular series" to R.string.catalog_addon_popular_series,
        "popular anime" to R.string.catalog_addon_popular_anime,
        "top" to R.string.catalog_title_top_rated_movies,
        "top - movie" to R.string.catalog_title_top_rated_movies,
        "top - movies" to R.string.catalog_title_top_rated_movies,
        "top movies" to R.string.catalog_title_top_rated_movies,
        "top - series" to R.string.catalog_addon_top_series,
        "top series" to R.string.catalog_addon_top_series,
        "top rated series" to R.string.catalog_addon_top_series,
        "featured" to R.string.catalog_addon_featured,
        "new" to R.string.catalog_addon_new_releases,
        "new releases" to R.string.catalog_addon_new_releases,
        "trending" to R.string.catalog_title_trending_today,
        "trending now" to R.string.home_trending,
    )

    private val EXACT_SUBTITLE_RES: Map<String, Int> = mapOf(
        // Global Core
        "top trending titles today" to R.string.catalog_sub_trending_today,
        "most popular movies this week" to R.string.catalog_sub_trending_movies,
        "global box office hits" to R.string.catalog_sub_popular_movies,
        "top television & web series" to R.string.catalog_sub_popular_tv_shows,
        "highest rated by audiences" to R.string.catalog_sub_top_rated_movies,
        "trending series this week" to R.string.catalog_sub_binge_worthy_tv,

        // Anime
        "most popular anime series right now" to R.string.catalog_sub_trending_anime,
        "highest rated anime by viewers" to R.string.catalog_sub_top_rated_anime,
        "trending japanese animated feature films" to R.string.catalog_sub_popular_anime_movies,
        "high-energy battles & adventure" to R.string.catalog_sub_action_shonen_anime,
        "isekai, magic & futuristic worlds" to R.string.catalog_sub_fantasy_scifi_anime,
        "lighthearted laughs & everyday stories" to R.string.catalog_sub_comedy_sol_anime,
        "masterpieces of japanese animation" to R.string.catalog_sub_acclaimed_anime_films,

        // Static Regional Subtitles
        "daily broadcast serials & television shows" to R.string.catalog_tpl_sub_tv_serials,
        "popular broadcast television serials & daily soaps" to R.string.catalog_tpl_sub_tv_serials,
        "suspenseful mysteries & investigations" to R.string.catalog_tpl_sub_thrillers_suspense,
        "best comedies & lighthearted entertainment" to R.string.catalog_tpl_sub_comedy_hits,
        "popular comedy movies" to R.string.catalog_tpl_sub_comedy_hits,
        "love & romantic relationships" to R.string.catalog_tpl_sub_romantic_stories,
        "powerful narratives & character drama" to R.string.catalog_tpl_sub_drama,
        "entertaining stories for everyone" to R.string.catalog_tpl_sub_family_entertainment,
        "dark mysteries & detective cases" to R.string.catalog_tpl_sub_crime_mystery,
        "dark crime sagas & investigative thrillers" to R.string.catalog_tpl_sub_crime_mystery,
        "speculative fiction & adventures" to R.string.catalog_tpl_sub_scifi_fantasy,
        "spine-chilling terror & supernatural mysteries" to R.string.catalog_tpl_sub_horror_supernatural,
        "spine-chilling thrillers & paranormal stories" to R.string.catalog_tpl_sub_horror_supernatural,
        "exciting journeys & quest sagas" to R.string.catalog_tpl_sub_adventure_epic,
        "timeless cinematic masterworks" to R.string.catalog_tpl_sub_all_time_classics,

        // India / South India Specific Subtitles
        "bollywood & hindi blockbusters" to R.string.catalog_in_sub_bollywood_hits,
        "trending regional blockbusters" to R.string.catalog_in_sub_trending_regional,
        "pan-india trending releases" to R.string.catalog_in_sub_pan_india,
        "high-octane mass action" to R.string.catalog_in_sub_high_octane,
        "high energy action entertainers" to R.string.catalog_in_sub_high_octane,
        "edge-of-the-seat suspense & crime" to R.string.catalog_in_sub_edge_suspense,
        "suspense & crime investigations" to R.string.catalog_in_sub_edge_suspense,
        "laugh-out-loud regional entertainers" to R.string.catalog_in_sub_laugh_entertainers,
        "heartwarming love & romance" to R.string.catalog_in_sub_heartwarming_love,
        "memorable love stories & romantic cinema" to R.string.catalog_in_sub_heartwarming_love,
        "clean family drama & emotional stories" to R.string.catalog_in_sub_clean_family,
        "family sagas & emotional drama" to R.string.catalog_in_sub_clean_family,
        "detective stories & investigations" to R.string.catalog_in_sub_detective_stories,
        "speculative fiction & visual spectacles" to R.string.catalog_in_sub_speculative_visuals,
        "epic mythologies & speculative science fiction" to R.string.catalog_in_sub_epic_mythology,
    )

    private val EXACT_EYEBROW_RES: Map<String, Int> = mapOf(
        "spotlight" to R.string.catalog_eyebrow_spotlight,
        "movies" to R.string.catalog_eyebrow_movies,
        "movie" to R.string.catalog_eyebrow_movies,
        "popular" to R.string.catalog_eyebrow_popular,
        "series" to R.string.catalog_eyebrow_series,
        "tv" to R.string.catalog_eyebrow_series,
        "top rated" to R.string.catalog_eyebrow_top_rated,
        "binge" to R.string.catalog_eyebrow_binge,
        "trending" to R.string.catalog_eyebrow_trending,
        "web series" to R.string.catalog_eyebrow_web_series,
        "tv serials" to R.string.catalog_eyebrow_tv_serials,
        "action" to R.string.catalog_eyebrow_action,
        "thriller" to R.string.catalog_eyebrow_thriller,
        "comedy" to R.string.catalog_eyebrow_comedy,
        "romance" to R.string.catalog_eyebrow_romance,
        "drama" to R.string.catalog_eyebrow_drama,
        "family" to R.string.catalog_eyebrow_family,
        "crime" to R.string.catalog_eyebrow_crime,
        "sci-fi" to R.string.catalog_eyebrow_scifi,
        "horror" to R.string.catalog_eyebrow_horror,
        "adventure" to R.string.catalog_eyebrow_adventure,
        "classics" to R.string.catalog_eyebrow_classics,
        "anime" to R.string.catalog_eyebrow_anime,
        "anime films" to R.string.catalog_eyebrow_anime_films,
        "animation" to R.string.catalog_eyebrow_animation,
        "fantasy" to R.string.catalog_eyebrow_fantasy,
        "documentary" to R.string.catalog_eyebrow_documentary,
        "war" to R.string.catalog_eyebrow_war,
        "western" to R.string.catalog_eyebrow_western,
        "cyberpunk" to R.string.catalog_eyebrow_cyberpunk,
        "heroes" to R.string.catalog_eyebrow_heroes,
        "curated" to R.string.catalog_eyebrow_curated,
    )

    private data class TemplateRule(
        val regex: Regex,
        @StringRes val templateRes: Int,
        val usePlaceForm: Boolean = false,
    )

    private val REGIONAL_TITLE_RULES: List<TemplateRule> = listOf(
        TemplateRule(Regex("^trending in (.+)$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_trending_in, usePlaceForm = true),
        TemplateRule(Regex("^popular (.+) movies$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_popular_movies),
        TemplateRule(Regex("^popular (.+) web series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_popular_web_series),
        TemplateRule(Regex("^trending (.+) web series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_trending_series),
        TemplateRule(Regex("^trending (.+) series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_trending_series),
        TemplateRule(Regex("^popular (.+) series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_popular_series),
        TemplateRule(Regex("^top rated (.+) series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_top_rated_series),
        TemplateRule(Regex("^(.+) television serials$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_tv_serials),
        TemplateRule(Regex("^top rated (.+) cinema$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_top_rated_cinema),
        TemplateRule(Regex("^(.+) action blockbusters$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_action_blockbusters),
        TemplateRule(Regex("^(.+) thrillers & suspense$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_thrillers_suspense),
        TemplateRule(Regex("^(.+) comedy hits$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_comedy_hits),
        TemplateRule(Regex("^(.+) romantic stories$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_romantic_stories),
        TemplateRule(Regex("^(.+) family entertainment$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_family_entertainment),
        TemplateRule(Regex("^(.+) crime & mystery$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_crime_mystery),
        TemplateRule(Regex("^(.+) sci-fi & fantasy$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_scifi_fantasy),
        TemplateRule(Regex("^(.+) horror & supernatural$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_horror_supernatural),
        TemplateRule(Regex("^(.+) adventure & epic stories$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_adventure_epic),
        TemplateRule(Regex("^all-time (.+) classics$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_all_time_classics),
        TemplateRule(Regex("^(.+) drama$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_drama),
    )

    private val REGIONAL_SUBTITLE_RULES: List<TemplateRule> = listOf(
        TemplateRule(Regex("^top trending (.+) releases$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_trending_in, usePlaceForm = true),
        TemplateRule(Regex("^most watched (.+) films$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_popular_movies),
        TemplateRule(Regex("^top rated (.+) ott originals & web series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_popular_web_series),
        TemplateRule(Regex("^trending (.+) ott originals & web series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_popular_web_series),
        TemplateRule(Regex("^trending (.+) web series right now$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_trending_series),
        TemplateRule(Regex("^trending (.+) series right now$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_trending_series),
        TemplateRule(Regex("^top rated (.+) television & series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_popular_series),
        TemplateRule(Regex("^highest rated (.+) web & tv series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_top_rated_series),
        TemplateRule(Regex("^highest rated (.+) series$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_top_rated_series),
        TemplateRule(Regex("^critically acclaimed (.+) titles$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_top_rated_cinema),
        TemplateRule(Regex("^critically acclaimed (.+) (?:films|cinema)$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_top_rated_cinema),
        TemplateRule(Regex("^all-time highest rated (.+) films$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_top_rated_cinema),
        TemplateRule(Regex("^highest rated (.+) movies$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_top_rated_cinema),
        TemplateRule(Regex("^action & thrillers from (.+)$", RegexOption.IGNORE_CASE), R.string.catalog_tpl_sub_action_blockbusters, usePlaceForm = true),
    )

    private val STATIC_REGIONAL_SUBTITLE_OVERRIDES: Map<String, Pair<Int, Pair<String, Boolean>>> = mapOf(
        "tollywood blockbusters & releases" to (R.string.catalog_tpl_sub_popular_movies to ("telugu" to false)),
        "top telugu cinema & action hits" to (R.string.catalog_tpl_sub_popular_movies to ("telugu" to false)),
        "kollywood celebrated cinema" to (R.string.catalog_tpl_sub_popular_movies to ("tamil" to false)),
        "kollywood blockbusters & stories" to (R.string.catalog_tpl_sub_popular_movies to ("tamil" to false)),
        "sandalwood hits & mass cinema" to (R.string.catalog_tpl_sub_popular_movies to ("kannada" to false)),
        "regional ott originals & streaming series" to (R.string.catalog_tpl_sub_popular_web_series to ("south indian" to false)),
    )

    private fun resolveRegionDisplay(
        rawRegion: String,
        usePlaceForm: Boolean,
        resolver: (Int) -> String,
    ): String? {
        val key = rawRegion.trim().lowercase(Locale.US)
        val res = REGION_LOOKUP[key] ?: return null
        return resolver(if (usePlaceForm) res.placeRes else res.adjRes)
    }

    internal fun localizeTitleWith(
        rawTitle: String,
        getString: (Int) -> String,
        formatString: (Int, String) -> String,
    ): String {
        val trimmed = rawTitle.trim()
        if (trimmed.isEmpty()) return rawTitle
        val lower = trimmed.lowercase(Locale.US)

        EXACT_TITLE_RES[lower]?.let { return getString(it) }

        for (rule in REGIONAL_TITLE_RULES) {
            val match = rule.regex.matchEntire(trimmed) ?: continue
            val regionToken = match.groupValues[1]
            val localizedRegion = resolveRegionDisplay(regionToken, rule.usePlaceForm, getString) ?: continue
            return formatString(rule.templateRes, localizedRegion)
        }
        return rawTitle
    }

    internal fun localizeSubtitleWith(
        rawSubtitle: String?,
        getString: (Int) -> String,
        formatString: (Int, String) -> String,
    ): String? {
        val trimmed = rawSubtitle?.trim() ?: return null
        if (trimmed.isEmpty()) return rawSubtitle
        val lower = trimmed.lowercase(Locale.US)

        EXACT_SUBTITLE_RES[lower]?.let { return getString(it) }

        STATIC_REGIONAL_SUBTITLE_OVERRIDES[lower]?.let { (tplRes, regionSpec) ->
            val localizedRegion = resolveRegionDisplay(regionSpec.first, regionSpec.second, getString)
            if (localizedRegion != null) return formatString(tplRes, localizedRegion)
        }

        for (rule in REGIONAL_SUBTITLE_RULES) {
            val match = rule.regex.matchEntire(trimmed) ?: continue
            val regionToken = match.groupValues[1]
            val localizedRegion = resolveRegionDisplay(regionToken, rule.usePlaceForm, getString) ?: continue
            return formatString(rule.templateRes, localizedRegion)
        }
        return rawSubtitle
    }

    internal fun localizeEyebrowWith(
        rawEyebrow: String?,
        getString: (Int) -> String,
    ): String? {
        val trimmed = rawEyebrow?.trim() ?: return null
        if (trimmed.isEmpty()) return rawEyebrow
        val lower = trimmed.lowercase(Locale.US)
        EXACT_EYEBROW_RES[lower]?.let { return getString(it) }
        return rawEyebrow
    }

    fun localizeTitle(context: Context, rawTitle: String): String =
        localizeTitleWith(
            rawTitle = rawTitle,
            getString = { context.getString(it) },
            formatString = { id, arg -> context.getString(id, arg) },
        )

    fun localizeSubtitle(context: Context, rawSubtitle: String?): String? =
        localizeSubtitleWith(
            rawSubtitle = rawSubtitle,
            getString = { context.getString(it) },
            formatString = { id, arg -> context.getString(id, arg) },
        )

    fun localizeEyebrow(context: Context, rawEyebrow: String?): String? =
        localizeEyebrowWith(
            rawEyebrow = rawEyebrow,
            getString = { context.getString(it) },
        )

    fun localizeHeader(context: Context, row: CatalogRow): LocalizedCatalogHeader =
        LocalizedCatalogHeader(
            title = localizeTitle(context, row.title),
            subtitle = localizeSubtitle(context, row.subtitle),
            eyebrow = localizeEyebrow(context, row.eyebrow),
        )
}

@Composable
fun rememberLocalizedCatalogHeader(row: CatalogRow): LocalizedCatalogHeader {
    val context = LocalContext.current
    val localeKey = LocalConfiguration.current.locales.toLanguageTags()
    return remember(localeKey, row.title, row.subtitle, row.eyebrow) {
        HomeCatalogLocalizer.localizeHeader(context, row)
    }
}
