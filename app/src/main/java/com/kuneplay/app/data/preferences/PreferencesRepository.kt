package com.kuneplay.app.data.preferences

import android.app.ActivityManager
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.kuneplay.app.core.model.ContentRegionPreset
import com.kuneplay.app.core.sync.supabase.SupabaseSession
import com.kuneplay.app.ui.longpress.LongPressSheetStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.preferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "kuneplay_settings")

enum class CardScaleMode(
    val id: String,
    val label: String,
    val description: String,
    val verticalFactor: Float,
    val horizontalFactor: Float
) {
    FLAGSHIP("flagship", "Large (Default)", "1.74x Vertical, 1.38x Horizontal cards", 1.74f, 1.38f),
    BALANCED("balanced", "Balanced", "1.5x Vertical, 1.25x Horizontal cards", 1.5f, 1.25f),
    COMPACT("compact", "Compact (Original)", "1.0x Vertical, 1.0x Horizontal cards", 1.0f, 1.0f);

    companion object {
        fun fromId(id: String?): CardScaleMode = entries.firstOrNull { it.id == id } ?: FLAGSHIP
    }
}

enum class NavbarStyle(
    val id: String,
    val label: String,
    val description: String
) {
    FLOATING("floating", "Floating glass pill", "Rounded floating pill above the navigation bar"),
    @Deprecated("Docked style is removed; silently falls back to FLOATING")
    DOCKED("docked", "Edge-to-edge bar", "Full width docked at the bottom of the screen");

    companion object {
        fun fromId(id: String?): NavbarStyle = FLOATING
    }
}

enum class Top10Style(
    val id: String,
    val label: String,
    val description: String = ""
) {
    PosterTinted("poster_tinted", "Poster-tinted", "Dynamic poster color bleed and glowing numerals"),
    CinemaOutline("cinema_outline", "Cinema outline", "Architectural etched monochrome numerals with clean OLED contrast");

    companion object {
        fun fromId(id: String?): Top10Style = when (id) {
            CinemaOutline.id, "glass_tab" -> CinemaOutline
            else -> PosterTinted
        }
    }
}

enum class SectionLabelStyle(
    val id: String,
    val label: String,
    val description: String = ""
) {
    AccentBar("accent_bar", "Accent bar", "3dp accent colored bar beside header"),
    Eyebrow("eyebrow", "Eyebrow", "Uppercase tracking label above title"),
    RuleLine("rule_line", "Rule line", "Subtle horizontal divider extending right");

    companion object {
        fun fromId(id: String?): SectionLabelStyle = entries.firstOrNull { it.id == id } ?: AccentBar
    }
}

enum class GlassStyle(
    val id: String,
    val label: String,
    val description: String
) {
    FROSTED("frosted", "Frosted Glass", "Subtle 24dp frosted acrylic backdrop blur"),
    LIQUID("liquid", "Liquid Glass", "Optical light bending, edge refraction, and fluid lens morphing");

    companion object {
        fun fromId(id: String?): GlassStyle = entries.firstOrNull { it.id == id } ?: LIQUID
    }
}

enum class MediaDetailsLayoutStyle(
    val id: String,
    val label: String,
    val description: String
) {
    CLASSIC("classic", "Classic", "Current title header, metadata chips, and 5 action tiles"),
    MONOGRAPH("monograph", "Monograph", "Centered editorial serif rhythm with open ghost actions"),
    POSTER_LEDGER("poster_ledger", "Poster", "Flush 2:3 key art beside the title with a quiet utility strip"),
    SCREENING_ROOM("screening_room", "Screening", "Synopsis hook above Play with tonal Save and bare utility row"),
    KEY_ART_STAGE("key_art_stage", "Key-Art", "Poster hero that transitions to backdrop for trailers, plus 3-fact credits");

    companion object {
        fun fromId(id: String?): MediaDetailsLayoutStyle = when (id) {
            "centered_cinema" -> MONOGRAPH
            "poster_lockup" -> POSTER_LEDGER
            "glass_rail" -> SCREENING_ROOM
            else -> entries.firstOrNull { it.id == id } ?: MONOGRAPH
        }
    }
}

enum class EpisodeLayoutStyle(
    val id: String,
    val label: String,
    val description: String
) {
    HORIZONTAL("horizontal", "Horizontal", "Wide cards with liquid inline See all transition"),
    VERTICAL("vertical", "Vertical", "Classic stacked episode rows with descriptions");

    companion object {
        fun fromId(id: String?): EpisodeLayoutStyle =
            entries.firstOrNull { it.id == id } ?: HORIZONTAL
    }
}

/**
 * Thread-safe preferences repository backed by Jetpack DataStore Preferences.
 */
class PreferencesRepository private constructor(private val context: Context) {

    private object PreferencesKeys {
        val DEFAULT_QUALITY = stringPreferencesKey("default_quality")
        val AUTO_PLAY_NEXT_EPISODE = booleanPreferencesKey("auto_play_next_episode")
        val SEEK_INTERVAL_SECONDS = intPreferencesKey("seek_interval_seconds")
        val PLAYER_ASPECT_RATIO = stringPreferencesKey("player_aspect_ratio")
        // 1.9.2 Local-only sliding 2-hour player brightness memory (never cloud-synced)
        val PLAYER_BRIGHTNESS_OVERRIDE = floatPreferencesKey("player_brightness_override")
        val PLAYER_BRIGHTNESS_UPDATED_AT_MS = longPreferencesKey("player_brightness_updated_at_ms")
        val SUBTITLE_SIZE_SP = intPreferencesKey("subtitle_size_sp")
        val SUBTITLE_BACKGROUND_ENABLED = booleanPreferencesKey("subtitle_background_enabled")
        val SUBTITLE_COLOR = stringPreferencesKey("subtitle_color")
        val SUBTITLE_OUTLINE = booleanPreferencesKey("subtitle_outline")
        // 1.9 Caption Style, Animation & Placement Studio
        val SUBTITLE_FONT_STYLE = stringPreferencesKey("subtitle_font_style")
        val SUBTITLE_BOLD = booleanPreferencesKey("subtitle_bold")
        val SUBTITLE_EDGE_STYLE = stringPreferencesKey("subtitle_edge_style")
        val SUBTITLE_BG_STYLE = stringPreferencesKey("subtitle_bg_style")
        val SUBTITLE_BG_OPACITY = intPreferencesKey("subtitle_bg_opacity")
        val SUBTITLE_ANIMATION_STYLE = stringPreferencesKey("subtitle_animation_style")
        val SUBTITLE_VERTICAL_POSITION = stringPreferencesKey("subtitle_vertical_position")
        val SUBTITLE_HORIZONTAL_ALIGN = stringPreferencesKey("subtitle_horizontal_align")
        val SUBTITLE_VERTICAL_OFFSET_PCT = intPreferencesKey("subtitle_vertical_offset_pct")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val CUSTOM_DOWNLOAD_DIR = stringPreferencesKey("custom_download_dir")
        val FIRST_DOWNLOAD_ALERT_DISMISSED = booleanPreferencesKey("first_download_alert_dismissed")
        val REPOSITORY_URLS = stringSetPreferencesKey("repository_urls")
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val DISABLED_PLUGINS = stringSetPreferencesKey("disabled_plugins")
        val EXTRA_CONTENT_ENABLED = booleanPreferencesKey("extra_content_enabled")
        val CONTENT_REGION_PRESET = stringPreferencesKey("content_region_preset")
        val CARD_SCALE_MODE = stringPreferencesKey("card_scale_mode")
        val NAVBAR_STYLE = stringPreferencesKey("navbar_style")
        val FIRST_RUN_COMPLETED = booleanPreferencesKey("first_run_completed")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches_csv")
        val DOH_PROVIDER = stringPreferencesKey("doh_provider")
        val FAVORITE_MEDIA_IDS = stringPreferencesKey("favorite_media_ids")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val CRASH_REPORTING_ENABLED = booleanPreferencesKey("crash_reporting_enabled")
        val HIDDEN_DEFAULT_AVATAR_IDS = stringSetPreferencesKey("hidden_default_avatar_ids")
        val LIBRARY_LAST_TAB = intPreferencesKey("library_last_tab")
        val LIBRARY_OFFLINE_ONLY = booleanPreferencesKey("library_offline_only")

        // 1.1 Ecosystem & External Sync
        val TRAKT_ACCESS_TOKEN = stringPreferencesKey("trakt_access_token")
        val TRAKT_REFRESH_TOKEN = stringPreferencesKey("trakt_refresh_token")
        val TRAKT_USERNAME = stringPreferencesKey("trakt_username")
        val TRAKT_SCROBBLE_ENABLED = booleanPreferencesKey("trakt_scrobble_enabled")
        val TRAKT_CODE_VERIFIER = stringPreferencesKey("trakt_code_verifier")
        val SIMKL_ACCESS_TOKEN = stringPreferencesKey("simkl_access_token")
        val SIMKL_SCROBBLE_ENABLED = booleanPreferencesKey("simkl_scrobble_enabled")
        val SIMKL_CODE_VERIFIER = stringPreferencesKey("simkl_code_verifier")
        val TRAKT_SYNC_WATCHLIST = booleanPreferencesKey("trakt_sync_watchlist")
        val TRAKT_SYNC_PLAYBACK = booleanPreferencesKey("trakt_sync_playback")
        val TRAKT_SYNC_HISTORY = booleanPreferencesKey("trakt_sync_history")
        val TRAKT_SYNC_LISTS = booleanPreferencesKey("trakt_sync_lists")
        val SIMKL_SYNC_WATCHLIST = booleanPreferencesKey("simkl_sync_watchlist")
        val SIMKL_SYNC_HISTORY = booleanPreferencesKey("simkl_sync_history")
        val LAST_MEDIA_SYNC_TIMESTAMP = longPreferencesKey("last_media_sync_timestamp")
        val TRAKT_LAST_SYNC_TIMESTAMP = longPreferencesKey("trakt_last_sync_timestamp")
        val SIMKL_LAST_SYNC_TIMESTAMP = longPreferencesKey("simkl_last_sync_timestamp")
        val REAL_DEBRID_API_KEY = stringPreferencesKey("real_debrid_api_key")
        val ALL_DEBRID_API_KEY = stringPreferencesKey("all_debrid_api_key")
        val TORBOX_API_KEY = stringPreferencesKey("torbox_api_key")
        val ACTIVE_DEBRID_PROVIDER = stringPreferencesKey("active_debrid_provider")
        val DEBRID_ENABLED = booleanPreferencesKey("debrid_enabled")

        // 1.3 Player Automations & External Subtitles
        val AUTO_SKIP_INTRO = booleanPreferencesKey("auto_skip_intro")
        val SKIP_INTRO_DURATION_SECONDS = intPreferencesKey("skip_intro_duration_seconds")
        val SKIP_OUTRO_DURATION_SECONDS = intPreferencesKey("skip_outro_duration_seconds")
        val COUNTDOWN_NEXT_EPISODE_SECONDS = intPreferencesKey("countdown_next_episode_seconds")
        val EXTERNAL_SUBTITLES_ENABLED = booleanPreferencesKey("external_subtitles_enabled")
        val TOP_10_STYLE = stringPreferencesKey("top_10_style")
        val SECTION_LABEL_STYLE = stringPreferencesKey("section_label_style")
        val LONG_PRESS_STYLE = stringPreferencesKey("long_press_style")
        val MEDIA_REACTIONS = stringPreferencesKey("media_reactions")
        val PLAYBACK_BUFFER_SIZE_MB = intPreferencesKey("playback_buffer_size_mb")
        val HARDWARE_ACCELERATION_ENABLED = booleanPreferencesKey("hardware_acceleration_enabled")
        val PLAYER_DECODER_MODE = stringPreferencesKey("player_decoder_mode")
        val AUDIO_DECODER_MODE = stringPreferencesKey("audio_decoder_mode")
        val PREFERRED_AUDIO_LANGUAGE = stringPreferencesKey("preferred_audio_language")
        val PREFERRED_SUBTITLE_LANGUAGE = stringPreferencesKey("preferred_subtitle_language")
        val AMOLED_MODE = booleanPreferencesKey("amoled_mode")
        val APP_LANGUAGE_TAG = stringPreferencesKey("app_language_tag")
        val APP_FONT_ID = stringPreferencesKey("app_font_id")
        val USE_CONDENSED_METADATA = booleanPreferencesKey("use_condensed_metadata")
        val APP_TEXT_SCALE = stringPreferencesKey("app_text_scale")
        val CUSTOM_FONT_SCOPE = stringPreferencesKey("custom_font_scope")
        val CUSTOM_FONTS_JSON = stringPreferencesKey("custom_fonts_json")
        val DISPLAY_NORMALIZE_ENABLED = booleanPreferencesKey("display_normalize_enabled")
        val UI_BLUR_ENABLED = booleanPreferencesKey("ui_blur_enabled")
        val GLASS_STYLE = stringPreferencesKey("glass_style")
        val MEDIA_DETAILS_LAYOUT_STYLE = stringPreferencesKey("media_details_layout_style")
        val EPISODE_LAYOUT_STYLE = stringPreferencesKey("episode_layout_style")
        val LIQUID_GLASS_DEFAULT_V170_MIGRATED = booleanPreferencesKey("liquid_glass_default_v170_migrated")
        val SMART_FAILOVER_ENABLED = booleanPreferencesKey("smart_failover_enabled")
        val AUDIO_PASSTHROUGH_ENABLED = booleanPreferencesKey("audio_passthrough_enabled")

        // 1.4 Application Update Preferences
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val INCLUDE_PRERELEASES = booleanPreferencesKey("include_prereleases")
        val SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")
        val LAST_UPDATE_CHECK_TIMESTAMP = longPreferencesKey("last_update_check_timestamp")

        // 1.5 Support & Donation Preferences
        val LAST_DONATION_PROMPT_TIMESTAMP = longPreferencesKey("last_donation_prompt_timestamp")
        val LAST_APP_VERSION = stringPreferencesKey("last_app_version")
        val LAST_APP_VERSION_CODE = intPreferencesKey("last_app_version_code")
        val WALKTHROUGH_COMPLETED_VERSION = stringPreferencesKey("walkthrough_completed_version")

        // 1.6 Supabase Cloud Sync
        val SUPABASE_ACCESS_TOKEN = stringPreferencesKey("supabase_access_token")
        val SUPABASE_REFRESH_TOKEN = stringPreferencesKey("supabase_refresh_token")
        val SUPABASE_EXPIRES_IN = longPreferencesKey("supabase_expires_in")
        val SUPABASE_EXPIRES_AT = longPreferencesKey("supabase_expires_at")
        val SUPABASE_USER_ID = stringPreferencesKey("supabase_user_id")
        val SUPABASE_USER_EMAIL = stringPreferencesKey("supabase_user_email")
        val SUPABASE_USER_DISPLAY_NAME = stringPreferencesKey("supabase_user_display_name")
        val SUPABASE_USER_AVATAR = stringPreferencesKey("supabase_user_avatar")
        val SUPABASE_LAST_SYNC_TIMESTAMP = longPreferencesKey("supabase_last_sync_timestamp")
        val SUPABASE_LAST_SYNCED_USER_ID = stringPreferencesKey("supabase_last_synced_user_id")
        val SUPABASE_PLAYBACK_WATERMARK = stringPreferencesKey("supabase_playback_watermark")
        val SUPABASE_WATCHLIST_WATERMARK = stringPreferencesKey("supabase_watchlist_watermark")
        val SUPABASE_PLAYLISTS_WATERMARK = stringPreferencesKey("supabase_playlists_watermark")
        val SUPABASE_ADDONS_WATERMARK = stringPreferencesKey("supabase_addons_watermark")
        val SUPABASE_SYNC_ADDONS = booleanPreferencesKey("supabase_sync_addons")
        val SUPABASE_PENDING_DELETED_ADDON_URLS = stringSetPreferencesKey("supabase_pending_deleted_addon_urls")
        val SUPABASE_CLOUD_SYNC_ENABLED = booleanPreferencesKey("supabase_cloud_sync_enabled")
        val SUPABASE_SYNC_PLAYBACK = booleanPreferencesKey("supabase_sync_playback")
        val SUPABASE_SYNC_WATCHLIST = booleanPreferencesKey("supabase_sync_watchlist")
        val SUPABASE_SYNC_PLAYLISTS = booleanPreferencesKey("supabase_sync_playlists")
        val SUPABASE_SYNC_SETTINGS = booleanPreferencesKey("supabase_sync_settings")
        val SUPABASE_LAST_PULL_TIMESTAMP = longPreferencesKey("supabase_last_pull_timestamp")
        val SUPABASE_HASH_PROFILES = stringPreferencesKey("supabase_hash_profiles")
        val SUPABASE_HASH_SETTINGS = stringPreferencesKey("supabase_hash_settings")
        val SUPABASE_HASH_ADDONS = stringPreferencesKey("supabase_hash_addons")
        val SUPABASE_HASH_PLAYLISTS = stringPreferencesKey("supabase_hash_playlists")
        val IS_GUEST_MODE = booleanPreferencesKey("auth_is_guest_mode")

        // 1.7 Stream Source Policy & Smart Cache Management
        val P2P_STREAMS_ENABLED = booleanPreferencesKey("p2p_streams_enabled")
        val AUTO_CACHE_CLEANUP_ENABLED = booleanPreferencesKey("auto_cache_cleanup_enabled")
        val MAX_CACHE_LIMIT_MB = intPreferencesKey("max_cache_limit_mb")
        val CACHE_RETENTION_DAYS = intPreferencesKey("cache_retention_days")
        val AUTO_CLEAR_P2P_ON_EXIT = booleanPreferencesKey("auto_clear_p2p_on_exit")
        val LAST_CACHE_CLEANUP_TIMESTAMP = longPreferencesKey("last_cache_cleanup_timestamp")
        val LAST_CACHE_RECLAIMED_BYTES = longPreferencesKey("last_cache_reclaimed_bytes")
        val CONTENT_REGION_PRESETS = stringPreferencesKey("content_region_presets")
    }
    val dohProvider: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.DOH_PROVIDER] ?: "CLOUDFLARE"
        }
        .distinctUntilChanged()

    suspend fun setDohProvider(provider: String) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.DOH_PROVIDER] = provider
        }
    }

    val p2pStreamsEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.P2P_STREAMS_ENABLED] ?: true
        }
        .distinctUntilChanged()

    suspend fun setP2pStreamsEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.P2P_STREAMS_ENABLED] = enabled
        }
    }

    val autoCacheCleanupEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.AUTO_CACHE_CLEANUP_ENABLED] ?: true
        }
        .distinctUntilChanged()

    suspend fun setAutoCacheCleanupEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_CACHE_CLEANUP_ENABLED] = enabled
        }
    }

    val maxCacheLimitMb: Flow<Int> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            (preferences[PreferencesKeys.MAX_CACHE_LIMIT_MB] ?: 500).coerceIn(250, 2048)
        }
        .distinctUntilChanged()

    suspend fun setMaxCacheLimitMb(limitMb: Int) {
        val clamped = limitMb.coerceIn(250, 2048)
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.MAX_CACHE_LIMIT_MB] = clamped
        }
    }

    val cacheRetentionDays: Flow<Int> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            (preferences[PreferencesKeys.CACHE_RETENTION_DAYS] ?: 7).coerceIn(1, 90)
        }
        .distinctUntilChanged()

    suspend fun setCacheRetentionDays(days: Int) {
        val clamped = days.coerceIn(1, 90)
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.CACHE_RETENTION_DAYS] = clamped
        }
    }

    val autoClearP2pOnExit: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.AUTO_CLEAR_P2P_ON_EXIT] ?: true
        }
        .distinctUntilChanged()

    suspend fun setAutoClearP2pOnExit(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_CLEAR_P2P_ON_EXIT] = enabled
        }
    }

    val lastCacheCleanupTimestamp: Flow<Long> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.LAST_CACHE_CLEANUP_TIMESTAMP] ?: 0L
        }
        .distinctUntilChanged()

    val lastCacheReclaimedBytes: Flow<Long> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.LAST_CACHE_RECLAIMED_BYTES] ?: 0L
        }
        .distinctUntilChanged()

    suspend fun recordCacheCleanupResult(timestampMs: Long, reclaimedBytes: Long) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_CACHE_CLEANUP_TIMESTAMP] = timestampMs
            if (reclaimedBytes >= 0L) {
                preferences[PreferencesKeys.LAST_CACHE_RECLAIMED_BYTES] = reclaimedBytes
            }
        }
    }

    val defaultQuality: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.DEFAULT_QUALITY] ?: "Auto"
        }

    val autoPlayNextEpisode: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.AUTO_PLAY_NEXT_EPISODE] ?: true
        }

    val seekIntervalSeconds: Flow<Int> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SEEK_INTERVAL_SECONDS] ?: 10
        }

    val playerAspectRatio: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.PLAYER_ASPECT_RATIO] ?: "FIT"
        }

    val subtitleSizeSp: Flow<Int> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUBTITLE_SIZE_SP] ?: 18
        }

    val subtitleBackgroundEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUBTITLE_BACKGROUND_ENABLED] ?: true
        }

    val wifiOnlyDownloads: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.WIFI_ONLY_DOWNLOADS] ?: false
        }

    val customDownloadDir: Flow<String?> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.CUSTOM_DOWNLOAD_DIR]
        }

    val firstDownloadAlertDismissed: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.FIRST_DOWNLOAD_ALERT_DISMISSED] ?: false
        }

    val repositoryUrls: Flow<Set<String>> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.REPOSITORY_URLS] ?: emptySet()
        }

    val activeProvider: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.ACTIVE_PROVIDER] ?: ""
        }

    val disabledPlugins: Flow<Set<String>> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.DISABLED_PLUGINS] ?: emptySet()
        }

    val extraContentEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.EXTRA_CONTENT_ENABLED] ?: false
        }

    val contentRegionPresets: Flow<List<ContentRegionPreset>> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            ContentRegionPreset.parseList(
                rawCsv = preferences[PreferencesKeys.CONTENT_REGION_PRESETS],
                fallbackSingleId = preferences[PreferencesKeys.CONTENT_REGION_PRESET]
            )
        }
        .distinctUntilChanged()

    val contentRegionPreset: Flow<ContentRegionPreset> = contentRegionPresets
        .map { it.firstOrNull() ?: ContentRegionPreset.GLOBAL }
        .distinctUntilChanged()

    suspend fun setContentRegionPreset(preset: ContentRegionPreset) {
        setContentRegionPresets(listOf(preset))
    }

    suspend fun setContentRegionPresets(presets: List<ContentRegionPreset>) {
        val normalized = presets.distinct()
            .take(ContentRegionPreset.MAX_SELECTED_REGIONS)
            .ifEmpty { listOf(ContentRegionPreset.GLOBAL) }
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.CONTENT_REGION_PRESET] = normalized.first().id
            preferences[PreferencesKeys.CONTENT_REGION_PRESETS] = ContentRegionPreset.encodeList(normalized)
        }
        com.kuneplay.app.core.util.TmdbBridge.activeRegionPresets = normalized
        com.kuneplay.app.core.addons.CatalogMetadataMediator.updateLocaleAndRegion(
            appLanguageTag = AppLocaleManager.readSavedTagSync(context),
            regionPresets = normalized
        )
    }

    val cardScaleMode: Flow<CardScaleMode> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            CardScaleMode.fromId(preferences[PreferencesKeys.CARD_SCALE_MODE])
        }

    val subtitleColor: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUBTITLE_COLOR] ?: "WHITE"
        }

    val subtitleOutline: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUBTITLE_OUTLINE] ?: true
        }

    val captionStyleConfig: Flow<com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig> =
        context.preferencesDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .map { preferences ->
                val legacyBgEnabled = preferences[PreferencesKeys.SUBTITLE_BACKGROUND_ENABLED] ?: false
                val legacyOutline = preferences[PreferencesKeys.SUBTITLE_OUTLINE] ?: true
                val edgeStyle = preferences[PreferencesKeys.SUBTITLE_EDGE_STYLE]
                    ?.let { com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.fromId(it) }
                    ?: if (legacyOutline) {
                        com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.DROP_SHADOW
                    } else {
                        com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.NONE
                    }
                val bgStyle = preferences[PreferencesKeys.SUBTITLE_BG_STYLE]
                    ?.let { com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.fromId(it) }
                    ?: if (legacyBgEnabled) {
                        com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.SOFT_PILL
                    } else {
                        com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.NONE
                    }
                com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig(
                    fontSizeSp = (preferences[PreferencesKeys.SUBTITLE_SIZE_SP] ?: 18)
                        .coerceIn(
                            com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig.MIN_FONT_SIZE_SP,
                            com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig.MAX_FONT_SIZE_SP
                        ),
                    color = preferences[PreferencesKeys.SUBTITLE_COLOR] ?: "WHITE",
                    fontStyle = com.kuneplay.app.ui.player.subtitles.CaptionFontStyle.fromId(
                        preferences[PreferencesKeys.SUBTITLE_FONT_STYLE]
                    ),
                    isBold = preferences[PreferencesKeys.SUBTITLE_BOLD] ?: true,
                    edgeStyle = edgeStyle,
                    backgroundStyle = bgStyle,
                    backgroundOpacityPercent = (preferences[PreferencesKeys.SUBTITLE_BG_OPACITY] ?: 60)
                        .coerceIn(0, 100),
                    animationStyle = com.kuneplay.app.ui.player.subtitles.CaptionAnimationStyle.fromId(
                        preferences[PreferencesKeys.SUBTITLE_ANIMATION_STYLE]
                    ),
                    verticalPosition = com.kuneplay.app.ui.player.subtitles.CaptionVerticalPosition.fromId(
                        preferences[PreferencesKeys.SUBTITLE_VERTICAL_POSITION]
                    ),
                    horizontalAlign = com.kuneplay.app.ui.player.subtitles.CaptionHorizontalAlign.fromId(
                        preferences[PreferencesKeys.SUBTITLE_HORIZONTAL_ALIGN]
                    ),
                    verticalOffsetPercent = (preferences[PreferencesKeys.SUBTITLE_VERTICAL_OFFSET_PCT] ?: 6)
                        .coerceIn(0, com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig.MAX_VERTICAL_OFFSET_PERCENT)
                )
            }
            .distinctUntilChanged()

    val recentSearches: Flow<List<String>> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            val raw = preferences[PreferencesKeys.RECENT_SEARCHES] ?: ""
            if (raw.isBlank()) emptyList()
            else raw.split("\u001F").filter { it.isNotBlank() }
        }

    suspend fun setCardScaleMode(mode: CardScaleMode) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.CARD_SCALE_MODE] = mode.id
        }
    }

    suspend fun setSubtitleColor(colorName: String) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_COLOR] = colorName.trim().uppercase()
        }
    }

    suspend fun setSubtitleOutline(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_OUTLINE] = enabled
            val currentEdge = preferences[PreferencesKeys.SUBTITLE_EDGE_STYLE]
                ?.let { com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.fromId(it) }
            preferences[PreferencesKeys.SUBTITLE_EDGE_STYLE] = if (enabled) {
                if (currentEdge == null || currentEdge == com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.NONE) {
                    com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.DROP_SHADOW.id
                } else {
                    currentEdge.id
                }
            } else {
                com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.NONE.id
            }
        }
    }

    suspend fun setCaptionFontStyle(style: com.kuneplay.app.ui.player.subtitles.CaptionFontStyle) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_FONT_STYLE] = style.id
        }
    }

    suspend fun setCaptionBold(bold: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_BOLD] = bold
        }
    }

    suspend fun setCaptionEdgeStyle(style: com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_EDGE_STYLE] = style.id
            preferences[PreferencesKeys.SUBTITLE_OUTLINE] =
                style != com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.NONE
        }
    }

    suspend fun setCaptionBackgroundStyle(style: com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_BG_STYLE] = style.id
            preferences[PreferencesKeys.SUBTITLE_BACKGROUND_ENABLED] =
                style != com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.NONE
        }
    }

    suspend fun setCaptionBackgroundOpacity(opacityPercent: Int) {
        val clamped = opacityPercent.coerceIn(0, 100)
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_BG_OPACITY] = clamped
        }
    }

    suspend fun setCaptionAnimationStyle(style: com.kuneplay.app.ui.player.subtitles.CaptionAnimationStyle) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_ANIMATION_STYLE] = style.id
        }
    }

    suspend fun setCaptionVerticalPosition(position: com.kuneplay.app.ui.player.subtitles.CaptionVerticalPosition) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_VERTICAL_POSITION] = position.id
        }
    }

    suspend fun setCaptionHorizontalAlign(align: com.kuneplay.app.ui.player.subtitles.CaptionHorizontalAlign) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_HORIZONTAL_ALIGN] = align.id
        }
    }

    suspend fun setCaptionVerticalOffsetPercent(offsetPercent: Int) {
        val clamped = offsetPercent.coerceIn(
            0,
            com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig.MAX_VERTICAL_OFFSET_PERCENT
        )
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_VERTICAL_OFFSET_PCT] = clamped
        }
    }

    suspend fun applyCaptionPreset(preset: com.kuneplay.app.ui.player.subtitles.SubtitlePreset) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_SIZE_SP] = preset.sizeSp
            preferences[PreferencesKeys.SUBTITLE_COLOR] = preset.color
            preferences[PreferencesKeys.SUBTITLE_FONT_STYLE] = preset.fontStyle.id
            preferences[PreferencesKeys.SUBTITLE_BOLD] = preset.isBold
            preferences[PreferencesKeys.SUBTITLE_EDGE_STYLE] = preset.edgeStyle.id
            preferences[PreferencesKeys.SUBTITLE_OUTLINE] = preset.outline
            preferences[PreferencesKeys.SUBTITLE_BG_STYLE] = preset.backgroundStyle.id
            preferences[PreferencesKeys.SUBTITLE_BACKGROUND_ENABLED] = preset.backgroundEnabled
            preferences[PreferencesKeys.SUBTITLE_BG_OPACITY] = preset.backgroundOpacityPercent
            preferences[PreferencesKeys.SUBTITLE_ANIMATION_STYLE] = preset.animationStyle.id
        }
    }

    suspend fun resetCaptionStyleDefaults() {
        val def = com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig()
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_SIZE_SP] = def.fontSizeSp
            preferences[PreferencesKeys.SUBTITLE_COLOR] = def.color
            preferences[PreferencesKeys.SUBTITLE_FONT_STYLE] = def.fontStyle.id
            preferences[PreferencesKeys.SUBTITLE_BOLD] = def.isBold
            preferences[PreferencesKeys.SUBTITLE_EDGE_STYLE] = def.edgeStyle.id
            preferences[PreferencesKeys.SUBTITLE_OUTLINE] = def.outlineEnabled
            preferences[PreferencesKeys.SUBTITLE_BG_STYLE] = def.backgroundStyle.id
            preferences[PreferencesKeys.SUBTITLE_BACKGROUND_ENABLED] = def.backgroundEnabled
            preferences[PreferencesKeys.SUBTITLE_BG_OPACITY] = def.backgroundOpacityPercent
            preferences[PreferencesKeys.SUBTITLE_ANIMATION_STYLE] = def.animationStyle.id
            preferences[PreferencesKeys.SUBTITLE_VERTICAL_POSITION] = def.verticalPosition.id
            preferences[PreferencesKeys.SUBTITLE_HORIZONTAL_ALIGN] = def.horizontalAlign.id
            preferences[PreferencesKeys.SUBTITLE_VERTICAL_OFFSET_PCT] = def.verticalOffsetPercent
        }
    }

    suspend fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        context.preferencesDataStore.edit { preferences ->
            val raw = preferences[PreferencesKeys.RECENT_SEARCHES] ?: ""
            val current = raw.split("\u001F").filter { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
            val updated = listOf(trimmed) + current.take(9)
            preferences[PreferencesKeys.RECENT_SEARCHES] = updated.joinToString("\u001F")
        }
    }

    suspend fun removeRecentSearch(query: String) {
        context.preferencesDataStore.edit { preferences ->
            val raw = preferences[PreferencesKeys.RECENT_SEARCHES] ?: ""
            val current = raw.split("\u001F").filter { it.isNotBlank() && !it.equals(query.trim(), ignoreCase = true) }
            preferences[PreferencesKeys.RECENT_SEARCHES] = current.joinToString("\u001F")
        }
    }

    suspend fun clearRecentSearches() {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.RECENT_SEARCHES] = ""
        }
    }

    suspend fun restoreRecentSearches(items: List<String>) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.RECENT_SEARCHES] = items.joinToString("\u001F")
        }
    }

    /**
     * Profile-aware recent searches stream.
     * Falls back to default recent searches if profile-specific recents do not exist yet.
     */
    fun recentSearchesForProfile(profileId: String): Flow<List<String>> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            val profileKey = stringPreferencesKey("recent_searches_csv_$profileId")
            val raw = preferences[profileKey] ?: preferences[PreferencesKeys.RECENT_SEARCHES] ?: ""
            if (raw.isBlank()) emptyList()
            else raw.split("\u001F").filter { it.isNotBlank() }
        }

    suspend fun addRecentSearchForProfile(profileId: String, query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        context.preferencesDataStore.edit { preferences ->
            val profileKey = stringPreferencesKey("recent_searches_csv_$profileId")
            val raw = preferences[profileKey] ?: preferences[PreferencesKeys.RECENT_SEARCHES] ?: ""
            val current = raw.split("\u001F").filter { it.isNotBlank() && !it.equals(trimmed, ignoreCase = true) }
            val updated = listOf(trimmed) + current.take(9)
            val joined = updated.joinToString("\u001F")
            preferences[profileKey] = joined
            preferences[PreferencesKeys.RECENT_SEARCHES] = joined
        }
    }

    suspend fun removeRecentSearchForProfile(profileId: String, query: String) {
        context.preferencesDataStore.edit { preferences ->
            val profileKey = stringPreferencesKey("recent_searches_csv_$profileId")
            val raw = preferences[profileKey] ?: preferences[PreferencesKeys.RECENT_SEARCHES] ?: ""
            val current = raw.split("\u001F").filter { it.isNotBlank() && !it.equals(query.trim(), ignoreCase = true) }
            val joined = current.joinToString("\u001F")
            preferences[profileKey] = joined
            preferences[PreferencesKeys.RECENT_SEARCHES] = joined
        }
    }

    suspend fun clearRecentSearchesForProfile(profileId: String) {
        context.preferencesDataStore.edit { preferences ->
            val profileKey = stringPreferencesKey("recent_searches_csv_$profileId")
            preferences[profileKey] = ""
            preferences[PreferencesKeys.RECENT_SEARCHES] = ""
        }
    }

    suspend fun restoreRecentSearchesForProfile(profileId: String, items: List<String>) {
        context.preferencesDataStore.edit { preferences ->
            val profileKey = stringPreferencesKey("recent_searches_csv_$profileId")
            val joined = items.joinToString("\u001F")
            preferences[profileKey] = joined
            preferences[PreferencesKeys.RECENT_SEARCHES] = joined
        }
    }

    suspend fun setDefaultQuality(quality: String) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.DEFAULT_QUALITY] = quality
        }
    }

    suspend fun setAutoPlayNextEpisode(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_PLAY_NEXT_EPISODE] = enabled
        }
    }

    suspend fun setSeekIntervalSeconds(seconds: Int) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SEEK_INTERVAL_SECONDS] = seconds
        }
    }

    suspend fun setPlayerAspectRatio(modeName: String) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYER_ASPECT_RATIO] = modeName
        }
    }

    suspend fun setSubtitleSizeSp(sizeSp: Int) {
        val clamped = sizeSp.coerceIn(
            com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig.MIN_FONT_SIZE_SP,
            com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig.MAX_FONT_SIZE_SP
        )
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_SIZE_SP] = clamped
        }
    }

    suspend fun setSubtitleBackgroundEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUBTITLE_BACKGROUND_ENABLED] = enabled
            val currentBg = preferences[PreferencesKeys.SUBTITLE_BG_STYLE]
                ?.let { com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.fromId(it) }
            preferences[PreferencesKeys.SUBTITLE_BG_STYLE] = if (enabled) {
                if (currentBg == null || currentBg == com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.NONE) {
                    com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.SOFT_PILL.id
                } else {
                    currentBg.id
                }
            } else {
                com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.NONE.id
            }
        }
    }

    suspend fun setWifiOnlyDownloads(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.WIFI_ONLY_DOWNLOADS] = enabled
        }
    }

    suspend fun setCustomDownloadDir(path: String?) {
        context.preferencesDataStore.edit { preferences ->
            if (path.isNullOrBlank()) {
                preferences.remove(PreferencesKeys.CUSTOM_DOWNLOAD_DIR)
            } else {
                preferences[PreferencesKeys.CUSTOM_DOWNLOAD_DIR] = path
            }
        }
    }

    suspend fun setFirstDownloadAlertDismissed(dismissed: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.FIRST_DOWNLOAD_ALERT_DISMISSED] = dismissed
        }
    }

    suspend fun addRepositoryUrl(url: String) {
        context.preferencesDataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.REPOSITORY_URLS] ?: emptySet()
            preferences[PreferencesKeys.REPOSITORY_URLS] = current + url
        }
    }

    suspend fun removeRepositoryUrl(url: String) {
        context.preferencesDataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.REPOSITORY_URLS] ?: emptySet()
            preferences[PreferencesKeys.REPOSITORY_URLS] = current - url
        }
    }

    suspend fun setRepositoryUrls(urls: Set<String>) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.REPOSITORY_URLS] = urls
        }
    }

    suspend fun setActiveProvider(provider: String) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.ACTIVE_PROVIDER] = provider
        }
    }

    suspend fun setPluginDisabled(pluginName: String, disabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            val current = (preferences[PreferencesKeys.DISABLED_PLUGINS] ?: emptySet()).toMutableSet()
            if (disabled) {
                current.add(pluginName)
            } else {
                current.removeAll { it.equals(pluginName, ignoreCase = true) }
            }
            preferences[PreferencesKeys.DISABLED_PLUGINS] = current
        }
        runCatching { com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(context).scheduleSync() }
    }

    suspend fun setExtraContentEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.EXTRA_CONTENT_ENABLED] = enabled
        }
    }

    // Trakt Preferences
    val traktAccessToken: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.TRAKT_ACCESS_TOKEN] ?: "" }.distinctUntilChanged()
    val traktRefreshToken: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.TRAKT_REFRESH_TOKEN] ?: "" }.distinctUntilChanged()
    val traktUsername: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.TRAKT_USERNAME] ?: "" }.distinctUntilChanged()
    val traktScrobbleEnabled: Flow<Boolean> = context.preferencesDataStore.data.map { it[PreferencesKeys.TRAKT_SCROBBLE_ENABLED] ?: true }.distinctUntilChanged()

    suspend fun setTraktAuth(accessToken: String, refreshToken: String, username: String) {
        context.preferencesDataStore.edit { prefs ->
            prefs[PreferencesKeys.TRAKT_ACCESS_TOKEN] = accessToken
            prefs[PreferencesKeys.TRAKT_REFRESH_TOKEN] = refreshToken
            prefs[PreferencesKeys.TRAKT_USERNAME] = username
        }
    }

    suspend fun clearTraktAuth() {
        context.preferencesDataStore.edit { prefs ->
            prefs.remove(PreferencesKeys.TRAKT_ACCESS_TOKEN)
            prefs.remove(PreferencesKeys.TRAKT_REFRESH_TOKEN)
            prefs.remove(PreferencesKeys.TRAKT_USERNAME)
            prefs[PreferencesKeys.TRAKT_LAST_SYNC_TIMESTAMP] = 0L
        }
    }

    suspend fun setTraktScrobbleEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.TRAKT_SCROBBLE_ENABLED] = enabled }
    }


    val traktCodeVerifier: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.TRAKT_CODE_VERIFIER] ?: "" }.distinctUntilChanged()

    suspend fun setTraktCodeVerifier(verifier: String) {
        context.preferencesDataStore.edit { it[PreferencesKeys.TRAKT_CODE_VERIFIER] = verifier }
    }

    suspend fun clearTraktCodeVerifier() {
        context.preferencesDataStore.edit { it.remove(PreferencesKeys.TRAKT_CODE_VERIFIER) }
    }

    // Simkl Preferences
    val simklAccessToken: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.SIMKL_ACCESS_TOKEN] ?: "" }.distinctUntilChanged()
    val simklScrobbleEnabled: Flow<Boolean> = context.preferencesDataStore.data.map { it[PreferencesKeys.SIMKL_SCROBBLE_ENABLED] ?: true }.distinctUntilChanged()

    suspend fun setSimklAuth(token: String) {
        context.preferencesDataStore.edit { it[PreferencesKeys.SIMKL_ACCESS_TOKEN] = token }
    }

    suspend fun clearSimklAuth() {
        context.preferencesDataStore.edit { prefs ->
            prefs.remove(PreferencesKeys.SIMKL_ACCESS_TOKEN)
            prefs[PreferencesKeys.SIMKL_LAST_SYNC_TIMESTAMP] = 0L
        }
    }

    suspend fun setSimklScrobbleEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.SIMKL_SCROBBLE_ENABLED] = enabled }
    }

    val simklCodeVerifier: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.SIMKL_CODE_VERIFIER] ?: "" }.distinctUntilChanged()

    suspend fun setSimklCodeVerifier(verifier: String) {
        context.preferencesDataStore.edit { it[PreferencesKeys.SIMKL_CODE_VERIFIER] = verifier }
    }

    suspend fun clearSimklCodeVerifier() {
        context.preferencesDataStore.edit { it.remove(PreferencesKeys.SIMKL_CODE_VERIFIER) }
    }

    // Media Sync Customization Preferences (Trakt & Simkl)
    val traktSyncWatchlist: Flow<Boolean> = context.preferencesDataStore.data.map {
        it[PreferencesKeys.TRAKT_SYNC_WATCHLIST] ?: true
    }.distinctUntilChanged()

    suspend fun setTraktSyncWatchlist(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.TRAKT_SYNC_WATCHLIST] = enabled }
    }

    val traktSyncPlayback: Flow<Boolean> = context.preferencesDataStore.data.map {
        it[PreferencesKeys.TRAKT_SYNC_PLAYBACK] ?: true
    }.distinctUntilChanged()

    suspend fun setTraktSyncPlayback(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.TRAKT_SYNC_PLAYBACK] = enabled }
    }

    val traktSyncHistory: Flow<Boolean> = context.preferencesDataStore.data.map {
        it[PreferencesKeys.TRAKT_SYNC_HISTORY] ?: true
    }.distinctUntilChanged()

    suspend fun setTraktSyncHistory(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.TRAKT_SYNC_HISTORY] = enabled }
    }

    val traktSyncLists: Flow<Boolean> = context.preferencesDataStore.data.map {
        it[PreferencesKeys.TRAKT_SYNC_LISTS] ?: true
    }.distinctUntilChanged()

    suspend fun setTraktSyncLists(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.TRAKT_SYNC_LISTS] = enabled }
    }

    val simklSyncWatchlist: Flow<Boolean> = context.preferencesDataStore.data.map {
        it[PreferencesKeys.SIMKL_SYNC_WATCHLIST] ?: true
    }.distinctUntilChanged()

    suspend fun setSimklSyncWatchlist(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.SIMKL_SYNC_WATCHLIST] = enabled }
    }

    val simklSyncHistory: Flow<Boolean> = context.preferencesDataStore.data.map {
        it[PreferencesKeys.SIMKL_SYNC_HISTORY] ?: true
    }.distinctUntilChanged()

    suspend fun setSimklSyncHistory(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.SIMKL_SYNC_HISTORY] = enabled }
    }

    val lastMediaSyncTimestamp: Flow<Long> = context.preferencesDataStore.data.map {
        it[PreferencesKeys.LAST_MEDIA_SYNC_TIMESTAMP] ?: 0L
    }.distinctUntilChanged()

    suspend fun setLastMediaSyncTimestamp(timestamp: Long) {
        context.preferencesDataStore.edit { it[PreferencesKeys.LAST_MEDIA_SYNC_TIMESTAMP] = timestamp }
    }

    val traktLastSyncTimestamp: Flow<Long> = context.preferencesDataStore.data.map {
        it[PreferencesKeys.TRAKT_LAST_SYNC_TIMESTAMP] ?: 0L
    }.distinctUntilChanged()

    suspend fun setTraktLastSyncTimestamp(timestamp: Long) {
        context.preferencesDataStore.edit { it[PreferencesKeys.TRAKT_LAST_SYNC_TIMESTAMP] = timestamp }
    }

    val simklLastSyncTimestamp: Flow<Long> = context.preferencesDataStore.data.map {
        it[PreferencesKeys.SIMKL_LAST_SYNC_TIMESTAMP] ?: 0L
    }.distinctUntilChanged()

    suspend fun setSimklLastSyncTimestamp(timestamp: Long) {
        context.preferencesDataStore.edit { it[PreferencesKeys.SIMKL_LAST_SYNC_TIMESTAMP] = timestamp }
    }

    // Debrid Preferences
    val realDebridApiKey: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.REAL_DEBRID_API_KEY] ?: "" }.distinctUntilChanged()
    val allDebridApiKey: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.ALL_DEBRID_API_KEY] ?: "" }.distinctUntilChanged()
    val torBoxApiKey: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.TORBOX_API_KEY] ?: "" }.distinctUntilChanged()
    val activeDebridProvider: Flow<String> = context.preferencesDataStore.data.map { it[PreferencesKeys.ACTIVE_DEBRID_PROVIDER] ?: "NONE" }.distinctUntilChanged()
    val debridEnabled: Flow<Boolean> = context.preferencesDataStore.data.map { it[PreferencesKeys.DEBRID_ENABLED] ?: false }.distinctUntilChanged()

    suspend fun setRealDebridApiKey(key: String) {
        context.preferencesDataStore.edit { it[PreferencesKeys.REAL_DEBRID_API_KEY] = key }
    }

    suspend fun setAllDebridApiKey(key: String) {
        context.preferencesDataStore.edit { it[PreferencesKeys.ALL_DEBRID_API_KEY] = key }
    }

    suspend fun setTorBoxApiKey(key: String) {
        context.preferencesDataStore.edit { it[PreferencesKeys.TORBOX_API_KEY] = key }
    }

    suspend fun setActiveDebridProvider(provider: String) {
        context.preferencesDataStore.edit { it[PreferencesKeys.ACTIVE_DEBRID_PROVIDER] = provider }
    }

    suspend fun setDebridEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.DEBRID_ENABLED] = enabled }
    }


    // Player Automations Preferences
    val autoSkipIntro: Flow<Boolean> = context.preferencesDataStore.data.map { it[PreferencesKeys.AUTO_SKIP_INTRO] ?: false }.distinctUntilChanged()
    val skipIntroDurationSeconds: Flow<Int> = context.preferencesDataStore.data.map { it[PreferencesKeys.SKIP_INTRO_DURATION_SECONDS] ?: 85 }.distinctUntilChanged()
    val skipOutroDurationSeconds: Flow<Int> = context.preferencesDataStore.data.map { it[PreferencesKeys.SKIP_OUTRO_DURATION_SECONDS] ?: 90 }.distinctUntilChanged()
    val countdownNextEpisodeSeconds: Flow<Int> = context.preferencesDataStore.data.map { it[PreferencesKeys.COUNTDOWN_NEXT_EPISODE_SECONDS] ?: 10 }.distinctUntilChanged()
    val externalSubtitlesEnabled: Flow<Boolean> = context.preferencesDataStore.data.map { it[PreferencesKeys.EXTERNAL_SUBTITLES_ENABLED] ?: true }.distinctUntilChanged()

    suspend fun setAutoSkipIntro(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.AUTO_SKIP_INTRO] = enabled }
    }

    suspend fun setSkipIntroDurationSeconds(seconds: Int) {
        context.preferencesDataStore.edit { it[PreferencesKeys.SKIP_INTRO_DURATION_SECONDS] = seconds }
    }

    suspend fun setSkipOutroDurationSeconds(seconds: Int) {
        context.preferencesDataStore.edit { it[PreferencesKeys.SKIP_OUTRO_DURATION_SECONDS] = seconds }
    }

    suspend fun setCountdownNextEpisodeSeconds(seconds: Int) {
        context.preferencesDataStore.edit { it[PreferencesKeys.COUNTDOWN_NEXT_EPISODE_SECONDS] = seconds }
    }

    suspend fun setExternalSubtitlesEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { it[PreferencesKeys.EXTERNAL_SUBTITLES_ENABLED] = enabled }
    }

    val navbarStyle: Flow<NavbarStyle> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            NavbarStyle.fromId(preferences[PreferencesKeys.NAVBAR_STYLE])
        }
        .distinctUntilChanged()

    suspend fun setNavbarStyle(style: NavbarStyle) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.NAVBAR_STYLE] = style.id
        }
    }

    val top10Style: Flow<Top10Style> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            Top10Style.fromId(preferences[PreferencesKeys.TOP_10_STYLE])
        }
        .distinctUntilChanged()

    suspend fun setTop10Style(style: Top10Style) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.TOP_10_STYLE] = style.id
        }
    }

    val sectionLabelStyle: Flow<SectionLabelStyle> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            SectionLabelStyle.fromId(preferences[PreferencesKeys.SECTION_LABEL_STYLE])
        }
        .distinctUntilChanged()

    suspend fun setSectionLabelStyle(style: SectionLabelStyle) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SECTION_LABEL_STYLE] = style.id
        }
    }

    val longPressStyle: Flow<LongPressSheetStyle> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            LongPressSheetStyle.fromId(preferences[PreferencesKeys.LONG_PRESS_STYLE])
        }
        .distinctUntilChanged()

    suspend fun setLongPressStyle(style: LongPressSheetStyle) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.LONG_PRESS_STYLE] = style.id
        }
    }

    val mediaReactions: Flow<Map<String, String>> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            val raw = preferences[PreferencesKeys.MEDIA_REACTIONS] ?: ""
            if (raw.isBlank()) {
                emptyMap()
            } else {
                raw.split(";").mapNotNull { entry ->
                    val parts = entry.split("=")
                    if (parts.size == 2 && parts[0].isNotBlank()) parts[0] to parts[1] else null
                }.toMap()
            }
        }
        .distinctUntilChanged()

    suspend fun setMediaReaction(mediaId: String, reaction: String?) {
        context.preferencesDataStore.edit { preferences ->
            val raw = preferences[PreferencesKeys.MEDIA_REACTIONS] ?: ""
            val current = if (raw.isBlank()) {
                mutableMapOf()
            } else {
                raw.split(";").mapNotNull { entry ->
                    val parts = entry.split("=")
                    if (parts.size == 2 && parts[0].isNotBlank()) parts[0] to parts[1] else null
                }.toMap().toMutableMap()
            }
            if (reaction != null && reaction != "none") {
                current[mediaId] = reaction
            } else {
                current.remove(mediaId)
            }
            preferences[PreferencesKeys.MEDIA_REACTIONS] = current.entries.joinToString(";") { "${it.key}=${it.value}" }
        }
        com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(context).scheduleSync()
    }

    val reduceMotion: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.REDUCE_MOTION] ?: false
        }
        .distinctUntilChanged()

    suspend fun setReduceMotion(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.REDUCE_MOTION] = enabled
        }
    }

    val hapticFeedbackEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] ?: true
        }
        .distinctUntilChanged()

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] = enabled
        }
    }

    val crashReportingEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.CRASH_REPORTING_ENABLED] ?: true
        }

    suspend fun setCrashReportingEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.CRASH_REPORTING_ENABLED] = enabled
        }
    }

    val hiddenDefaultAvatarIds: Flow<Set<String>> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.HIDDEN_DEFAULT_AVATAR_IDS] ?: emptySet()
        }
        .distinctUntilChanged()

    suspend fun setDefaultAvatarHidden(avatarId: String, hidden: Boolean) {
        val clean = avatarId.trim()
        if (clean.isBlank()) return
        context.preferencesDataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.HIDDEN_DEFAULT_AVATAR_IDS] ?: emptySet()
            preferences[PreferencesKeys.HIDDEN_DEFAULT_AVATAR_IDS] = if (hidden) current + clean else current - clean
        }
        com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(context).scheduleSync()
    }

    suspend fun resetHiddenDefaultAvatars() {
        context.preferencesDataStore.edit { preferences ->
            preferences.remove(PreferencesKeys.HIDDEN_DEFAULT_AVATAR_IDS)
        }
        com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(context).scheduleSync()
    }

    val uiBlurEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            resolveUiBlurEnabledPreference(
                storedBlurEnabled = preferences[PreferencesKeys.UI_BLUR_ENABLED],
                migratedToV170Default = preferences[PreferencesKeys.LIQUID_GLASS_DEFAULT_V170_MIGRATED] == true
            )
        }
        .distinctUntilChanged()

    suspend fun setUiBlurEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.UI_BLUR_ENABLED] = enabled
            preferences[PreferencesKeys.LIQUID_GLASS_DEFAULT_V170_MIGRATED] = true
        }
    }

    val glassStyle: Flow<GlassStyle> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            resolveGlassStylePreference(
                storedStyleId = preferences[PreferencesKeys.GLASS_STYLE],
                migratedToV170Default = preferences[PreferencesKeys.LIQUID_GLASS_DEFAULT_V170_MIGRATED] == true
            )
        }
        .distinctUntilChanged()

    suspend fun setGlassStyle(style: GlassStyle) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.GLASS_STYLE] = style.id
            preferences[PreferencesKeys.LIQUID_GLASS_DEFAULT_V170_MIGRATED] = true
        }
    }

    @Volatile
    var cachedMediaDetailsLayoutStyle: MediaDetailsLayoutStyle = MediaDetailsLayoutStyle.MONOGRAPH
        private set

    val mediaDetailsLayoutStyle: Flow<MediaDetailsLayoutStyle> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            MediaDetailsLayoutStyle.fromId(preferences[PreferencesKeys.MEDIA_DETAILS_LAYOUT_STYLE]).also {
                cachedMediaDetailsLayoutStyle = it
            }
        }
        .distinctUntilChanged()

    suspend fun setMediaDetailsLayoutStyle(style: MediaDetailsLayoutStyle) {
        cachedMediaDetailsLayoutStyle = style
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.MEDIA_DETAILS_LAYOUT_STYLE] = style.id
        }
    }

    @Volatile
    var cachedEpisodeLayoutStyle: EpisodeLayoutStyle = EpisodeLayoutStyle.HORIZONTAL
        private set

    val episodeLayoutStyle: Flow<EpisodeLayoutStyle> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            EpisodeLayoutStyle.fromId(preferences[PreferencesKeys.EPISODE_LAYOUT_STYLE]).also {
                cachedEpisodeLayoutStyle = it
            }
        }

    suspend fun setEpisodeLayoutStyle(style: EpisodeLayoutStyle) {
        cachedEpisodeLayoutStyle = style
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.EPISODE_LAYOUT_STYLE] = style.id
        }
    }

    /**
     * One-time upgrade migration for v1.7.0: sets [GlassStyle.LIQUID] and [uiBlurEnabled] = true
     * as the active appearance defaults even for existing users upgrading from <= 1.6.0 whose
     * DataStore previously stored "frosted" or blur disabled. Subsequent user changes are preserved.
     */
    suspend fun ensureLiquidGlassDefaultV170(): Boolean {
        var didMigrate = false
        context.preferencesDataStore.edit { preferences ->
            if (preferences[PreferencesKeys.LIQUID_GLASS_DEFAULT_V170_MIGRATED] != true) {
                preferences[PreferencesKeys.GLASS_STYLE] = GlassStyle.LIQUID.id
                preferences[PreferencesKeys.UI_BLUR_ENABLED] = true
                preferences[PreferencesKeys.LIQUID_GLASS_DEFAULT_V170_MIGRATED] = true
                didMigrate = true
            }
        }
        return didMigrate
    }

    val firstRunCompleted: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.FIRST_RUN_COMPLETED] ?: false
        }
        .distinctUntilChanged()

    suspend fun setFirstRunCompleted(completed: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.FIRST_RUN_COMPLETED] = completed
        }
    }

    val favoriteMediaIds: Flow<Set<String>> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            val raw = preferences[PreferencesKeys.FAVORITE_MEDIA_IDS] ?: ""
            if (raw.isBlank()) emptySet() else raw.split(",").filter { it.isNotBlank() }.toSet()
        }
        .distinctUntilChanged()

    suspend fun toggleFavorite(mediaId: String) {
        context.preferencesDataStore.edit { preferences ->
            val raw = preferences[PreferencesKeys.FAVORITE_MEDIA_IDS] ?: ""
            val current = if (raw.isBlank()) emptySet() else raw.split(",").filter { it.isNotBlank() }.toSet()
            val updated = if (mediaId in current) current - mediaId else current + mediaId
            preferences[PreferencesKeys.FAVORITE_MEDIA_IDS] = updated.joinToString(",")
        }
        com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(context).scheduleSync()
    }

    suspend fun setFavorite(mediaId: String, isFavorite: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            val raw = preferences[PreferencesKeys.FAVORITE_MEDIA_IDS] ?: ""
            val current = if (raw.isBlank()) emptySet() else raw.split(",").filter { it.isNotBlank() }.toSet()
            val updated = if (isFavorite) current + mediaId else current - mediaId
            preferences[PreferencesKeys.FAVORITE_MEDIA_IDS] = updated.joinToString(",")
        }
        com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(context).scheduleSync()
    }

    suspend fun setFavoritesBatch(mediaIds: Collection<String>, isFavorite: Boolean) {
        if (mediaIds.isEmpty()) return
        context.preferencesDataStore.edit { preferences ->
            val raw = preferences[PreferencesKeys.FAVORITE_MEDIA_IDS] ?: ""
            val current = if (raw.isBlank()) emptySet() else raw.split(",").filter { it.isNotBlank() }.toSet()
            val updated = if (isFavorite) current + mediaIds else current - mediaIds
            preferences[PreferencesKeys.FAVORITE_MEDIA_IDS] = updated.joinToString(",")
        }
        com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(context).scheduleSync()
    }

    val playbackBufferSizeMb: Flow<Int> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.PLAYBACK_BUFFER_SIZE_MB] ?: 50
        }
        .distinctUntilChanged()

    suspend fun setPlaybackBufferSizeMb(sizeMb: Int) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYBACK_BUFFER_SIZE_MB] = sizeMb
        }
    }

    val hardwareAccelerationEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.HARDWARE_ACCELERATION_ENABLED] ?: true
        }
        .distinctUntilChanged()

    suspend fun setHardwareAccelerationEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.HARDWARE_ACCELERATION_ENABLED] = enabled
            preferences[PreferencesKeys.PLAYER_DECODER_MODE] = if (enabled) "AUTO" else "SOFTWARE"
        }
    }

    val playerDecoderMode: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            val explicit = preferences[PreferencesKeys.PLAYER_DECODER_MODE]
            val hwEnabled = preferences[PreferencesKeys.HARDWARE_ACCELERATION_ENABLED] ?: true
            com.kuneplay.app.ui.player.VideoDecoderMode.fromPreference(explicit, hwEnabled).prefValue
        }
        .distinctUntilChanged()

    suspend fun setPlayerDecoderMode(mode: String) {
        val normalized = com.kuneplay.app.ui.player.VideoDecoderMode.fromPreference(mode).prefValue
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.PLAYER_DECODER_MODE] = normalized
            preferences[PreferencesKeys.HARDWARE_ACCELERATION_ENABLED] = normalized != "SOFTWARE"
        }
    }

    val audioDecoderMode: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            com.kuneplay.app.ui.player.AudioDecoderMode.fromPreference(
                preferences[PreferencesKeys.AUDIO_DECODER_MODE]
            ).prefValue
        }
        .distinctUntilChanged()

    suspend fun setAudioDecoderMode(mode: String) {
        val normalized = com.kuneplay.app.ui.player.AudioDecoderMode.fromPreference(mode).prefValue
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.AUDIO_DECODER_MODE] = normalized
        }
    }

    val preferredAudioLanguage: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.PREFERRED_AUDIO_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "en"
        }
        .distinctUntilChanged()

    suspend fun setPreferredAudioLanguage(code: String) {
        val normalized = code.trim().lowercase().ifBlank { "en" }
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.PREFERRED_AUDIO_LANGUAGE] = normalized
        }
    }

    val preferredSubtitleLanguage: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.PREFERRED_SUBTITLE_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "en"
        }
        .distinctUntilChanged()

    suspend fun setPreferredSubtitleLanguage(code: String) {
        val normalized = code.trim().lowercase().ifBlank { "en" }
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.PREFERRED_SUBTITLE_LANGUAGE] = normalized
        }
    }

    val libraryLastTab: Flow<Int> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.LIBRARY_LAST_TAB] ?: 1
        }
        .distinctUntilChanged()

    suspend fun setLibraryLastTab(tabIndex: Int) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.LIBRARY_LAST_TAB] = tabIndex.coerceIn(0, 2)
        }
    }

    val libraryOfflineOnly: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.LIBRARY_OFFLINE_ONLY] ?: false
        }
        .distinctUntilChanged()

    suspend fun setLibraryOfflineOnly(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.LIBRARY_OFFLINE_ONLY] = enabled
        }
    }

    val amoledMode: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.AMOLED_MODE] ?: true
        }
        .distinctUntilChanged()

    suspend fun setAmoledMode(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.AMOLED_MODE] = enabled
        }
    }

    val appLanguageTag: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { _ ->
            AppLocaleManager.DEFAULT_LANGUAGE_TAG
        }
        .distinctUntilChanged()

    suspend fun setAppLanguageTag(tag: String) {
        val clean = AppLocaleManager.DEFAULT_LANGUAGE_TAG
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_LANGUAGE_TAG] = clean
        }
        AppLocaleManager.saveTagSync(context, clean)
        com.kuneplay.app.core.addons.CatalogMetadataMediator.updateLocaleAndRegion(
            appLanguageTag = clean,
            regionPresets = com.kuneplay.app.core.util.TmdbBridge.activeRegionPresets
        )
    }

    val typographyState: Flow<TypographyPreferencesState> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            val sync = AppFontManager.readSyncState(context)
            TypographyPreferencesState(
                selectedFontId = preferences[PreferencesKeys.APP_FONT_ID] ?: sync.selectedFontId,
                useCondensedMetadata = preferences[PreferencesKeys.USE_CONDENSED_METADATA] ?: sync.useCondensedMetadata,
                textScale = AppTextScale.fromId(preferences[PreferencesKeys.APP_TEXT_SCALE] ?: sync.textScale.id),
                customFontScope = CustomFontScope.fromId(preferences[PreferencesKeys.CUSTOM_FONT_SCOPE] ?: sync.customFontScope.id),
                customFonts = AppFontManager.decodeRecords(preferences[PreferencesKeys.CUSTOM_FONTS_JSON] ?: AppFontManager.encodeRecords(sync.customFonts)),
                displayNormalizeEnabled = preferences[PreferencesKeys.DISPLAY_NORMALIZE_ENABLED] ?: sync.displayNormalizeEnabled
            )
        }
        .distinctUntilChanged()

    suspend fun setTypographyState(state: TypographyPreferencesState) {
        AppFontManager.saveSyncState(context, state)
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.APP_FONT_ID] = state.selectedFontId
            preferences[PreferencesKeys.USE_CONDENSED_METADATA] = state.useCondensedMetadata
            preferences[PreferencesKeys.APP_TEXT_SCALE] = state.textScale.id
            preferences[PreferencesKeys.CUSTOM_FONT_SCOPE] = state.customFontScope.id
            preferences[PreferencesKeys.CUSTOM_FONTS_JSON] = AppFontManager.encodeRecords(state.customFonts)
            preferences[PreferencesKeys.DISPLAY_NORMALIZE_ENABLED] = state.displayNormalizeEnabled
        }
        AppFontManager.applyTypography(context, state)
    }

    val smartFailoverEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SMART_FAILOVER_ENABLED] ?: false
        }
        .distinctUntilChanged()

    suspend fun setSmartFailoverEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SMART_FAILOVER_ENABLED] = enabled
        }
    }

    val audioPassthroughEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.AUDIO_PASSTHROUGH_ENABLED] ?: false
        }
        .distinctUntilChanged()

    suspend fun setAudioPassthroughEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.AUDIO_PASSTHROUGH_ENABLED] = enabled
        }
    }

    val autoCheckUpdates: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.AUTO_CHECK_UPDATES] ?: false
        }
        .distinctUntilChanged()

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.AUTO_CHECK_UPDATES] = enabled
        }
    }

    val includePrereleases: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.INCLUDE_PRERELEASES] ?: false
        }
        .distinctUntilChanged()

    suspend fun setIncludePrereleases(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.INCLUDE_PRERELEASES] = enabled
        }
    }

    val skippedUpdateVersion: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SKIPPED_UPDATE_VERSION] ?: ""
        }
        .distinctUntilChanged()

    suspend fun setSkippedUpdateVersion(version: String) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SKIPPED_UPDATE_VERSION] = version
        }
    }

    val lastUpdateCheckTimestamp: Flow<Long> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.LAST_UPDATE_CHECK_TIMESTAMP] ?: 0L
        }
        .distinctUntilChanged()

    suspend fun setLastUpdateCheckTimestamp(timestampMs: Long) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_UPDATE_CHECK_TIMESTAMP] = timestampMs
        }
    }

    val lastDonationPromptTimestamp: Flow<Long> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.LAST_DONATION_PROMPT_TIMESTAMP] ?: 0L
        }
        .distinctUntilChanged()

    suspend fun setLastDonationPromptTimestamp(timestampMs: Long) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_DONATION_PROMPT_TIMESTAMP] = timestampMs
        }
    }

    val lastAppVersion: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.LAST_APP_VERSION] ?: ""
        }
        .distinctUntilChanged()

    suspend fun setLastAppVersion(version: String) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_APP_VERSION] = version
        }
    }

    val lastAppVersionCode: Flow<Int> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.LAST_APP_VERSION_CODE] ?: 0
        }
        .distinctUntilChanged()

    suspend fun setLastAppVersionCode(versionCode: Int) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.LAST_APP_VERSION_CODE] = versionCode
        }
    }

    val walkthroughCompletedVersion: Flow<String> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.WALKTHROUGH_COMPLETED_VERSION] ?: ""
        }
        .distinctUntilChanged()

    suspend fun setWalkthroughCompletedVersion(version: String) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.WALKTHROUGH_COMPLETED_VERSION] = version
        }
    }

    val supabaseSession: Flow<SupabaseSession?> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            val token = preferences[PreferencesKeys.SUPABASE_ACCESS_TOKEN]
            val refresh = preferences[PreferencesKeys.SUPABASE_REFRESH_TOKEN]
            val userId = preferences[PreferencesKeys.SUPABASE_USER_ID]
            if (token != null && refresh != null && userId != null) {
                SupabaseSession(
                    accessToken = token,
                    refreshToken = refresh,
                    expiresIn = preferences[PreferencesKeys.SUPABASE_EXPIRES_IN] ?: 3600L,
                    expiresAtMs = preferences[PreferencesKeys.SUPABASE_EXPIRES_AT] ?: (System.currentTimeMillis() + 3600_000L),
                    userId = userId,
                    email = preferences[PreferencesKeys.SUPABASE_USER_EMAIL],
                    displayName = preferences[PreferencesKeys.SUPABASE_USER_DISPLAY_NAME],
                    avatarUrl = preferences[PreferencesKeys.SUPABASE_USER_AVATAR]
                )
            } else null
        }
        .distinctUntilChanged()

    suspend fun setSupabaseSession(session: SupabaseSession?) {
        context.preferencesDataStore.edit { preferences ->
            if (session != null) {
                preferences[PreferencesKeys.SUPABASE_ACCESS_TOKEN] = session.accessToken
                preferences[PreferencesKeys.SUPABASE_REFRESH_TOKEN] = session.refreshToken
                preferences[PreferencesKeys.SUPABASE_EXPIRES_IN] = session.expiresIn
                preferences[PreferencesKeys.SUPABASE_EXPIRES_AT] = session.expiresAtMs
                preferences[PreferencesKeys.SUPABASE_USER_ID] = session.userId
                val email = session.email
                if (email != null) preferences[PreferencesKeys.SUPABASE_USER_EMAIL] = email else preferences.remove(PreferencesKeys.SUPABASE_USER_EMAIL)
                val displayName = session.displayName
                if (displayName != null) preferences[PreferencesKeys.SUPABASE_USER_DISPLAY_NAME] = displayName else preferences.remove(PreferencesKeys.SUPABASE_USER_DISPLAY_NAME)
                val avatarUrl = session.avatarUrl
                if (avatarUrl != null) preferences[PreferencesKeys.SUPABASE_USER_AVATAR] = avatarUrl else preferences.remove(PreferencesKeys.SUPABASE_USER_AVATAR)
                preferences[PreferencesKeys.SUPABASE_LAST_SYNCED_USER_ID] = session.userId
            } else {
                preferences.remove(PreferencesKeys.SUPABASE_ACCESS_TOKEN)
                preferences.remove(PreferencesKeys.SUPABASE_REFRESH_TOKEN)
                preferences.remove(PreferencesKeys.SUPABASE_EXPIRES_IN)
                preferences.remove(PreferencesKeys.SUPABASE_EXPIRES_AT)
                preferences.remove(PreferencesKeys.SUPABASE_USER_ID)
                preferences.remove(PreferencesKeys.SUPABASE_USER_EMAIL)
                preferences.remove(PreferencesKeys.SUPABASE_USER_DISPLAY_NAME)
                preferences.remove(PreferencesKeys.SUPABASE_USER_AVATAR)
            }
        }
    }

    suspend fun clearSupabaseSession() {
        setSupabaseSession(null)
        clearSupabaseSyncCache()
    }

    val isGuestMode: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.IS_GUEST_MODE] ?: false
        }
        .distinctUntilChanged()

    suspend fun setGuestMode(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.IS_GUEST_MODE] = enabled
        }
    }

    val supabaseLastPullTimestamp: Flow<Long> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_LAST_PULL_TIMESTAMP] ?: 0L
        }
        .distinctUntilChanged()

    suspend fun setSupabaseLastPullTimestamp(timestamp: Long) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUPABASE_LAST_PULL_TIMESTAMP] = timestamp
        }
    }

    val supabaseHashProfiles: Flow<String?> = context.preferencesDataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[PreferencesKeys.SUPABASE_HASH_PROFILES] }
        .distinctUntilChanged()

    suspend fun setSupabaseHashProfiles(hash: String?) {
        context.preferencesDataStore.edit { prefs ->
            if (hash != null) prefs[PreferencesKeys.SUPABASE_HASH_PROFILES] = hash
            else prefs.remove(PreferencesKeys.SUPABASE_HASH_PROFILES)
        }
    }

    val supabaseHashSettings: Flow<String?> = context.preferencesDataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[PreferencesKeys.SUPABASE_HASH_SETTINGS] }
        .distinctUntilChanged()

    suspend fun setSupabaseHashSettings(hash: String?) {
        context.preferencesDataStore.edit { prefs ->
            if (hash != null) prefs[PreferencesKeys.SUPABASE_HASH_SETTINGS] = hash
            else prefs.remove(PreferencesKeys.SUPABASE_HASH_SETTINGS)
        }
    }

    val supabaseHashAddons: Flow<String?> = context.preferencesDataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[PreferencesKeys.SUPABASE_HASH_ADDONS] }
        .distinctUntilChanged()

    suspend fun setSupabaseHashAddons(hash: String?) {
        context.preferencesDataStore.edit { prefs ->
            if (hash != null) prefs[PreferencesKeys.SUPABASE_HASH_ADDONS] = hash
            else prefs.remove(PreferencesKeys.SUPABASE_HASH_ADDONS)
        }
    }

    val supabaseHashPlaylists: Flow<String?> = context.preferencesDataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { it[PreferencesKeys.SUPABASE_HASH_PLAYLISTS] }
        .distinctUntilChanged()

    suspend fun setSupabaseHashPlaylists(hash: String?) {
        context.preferencesDataStore.edit { prefs ->
            if (hash != null) prefs[PreferencesKeys.SUPABASE_HASH_PLAYLISTS] = hash
            else prefs.remove(PreferencesKeys.SUPABASE_HASH_PLAYLISTS)
        }
    }

    suspend fun clearSupabaseSyncCache() {
        context.preferencesDataStore.edit { prefs ->
            prefs.remove(PreferencesKeys.SUPABASE_LAST_PULL_TIMESTAMP)
            prefs.remove(PreferencesKeys.SUPABASE_HASH_PROFILES)
            prefs.remove(PreferencesKeys.SUPABASE_HASH_SETTINGS)
            prefs.remove(PreferencesKeys.SUPABASE_HASH_ADDONS)
            prefs.remove(PreferencesKeys.SUPABASE_HASH_PLAYLISTS)
        }
    }

    val supabaseLastSyncTimestamp: Flow<Long> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_LAST_SYNC_TIMESTAMP] ?: 0L
        }
        .distinctUntilChanged()

    suspend fun setSupabaseLastSyncTimestamp(timestamp: Long) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUPABASE_LAST_SYNC_TIMESTAMP] = timestamp
        }
    }

    val supabaseCloudSyncEnabled: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_CLOUD_SYNC_ENABLED] ?: true
        }
        .distinctUntilChanged()

    suspend fun setSupabaseCloudSyncEnabled(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUPABASE_CLOUD_SYNC_ENABLED] = enabled
        }
    }

    val supabaseLastSyncedUserId: Flow<String?> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_LAST_SYNCED_USER_ID]
        }
        .distinctUntilChanged()

    suspend fun setSupabaseLastSyncedUserId(userId: String?) {
        context.preferencesDataStore.edit { preferences ->
            if (userId != null) preferences[PreferencesKeys.SUPABASE_LAST_SYNCED_USER_ID] = userId else preferences.remove(PreferencesKeys.SUPABASE_LAST_SYNCED_USER_ID)
        }
    }

    val supabasePlaybackWatermark: Flow<String?> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_PLAYBACK_WATERMARK]
        }
        .distinctUntilChanged()

    suspend fun setSupabasePlaybackWatermark(watermark: String?) {
        context.preferencesDataStore.edit { preferences ->
            if (watermark != null) preferences[PreferencesKeys.SUPABASE_PLAYBACK_WATERMARK] = watermark else preferences.remove(PreferencesKeys.SUPABASE_PLAYBACK_WATERMARK)
        }
    }

    val supabaseWatchlistWatermark: Flow<String?> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_WATCHLIST_WATERMARK]
        }
        .distinctUntilChanged()

    suspend fun setSupabaseWatchlistWatermark(watermark: String?) {
        context.preferencesDataStore.edit { preferences ->
            if (watermark != null) preferences[PreferencesKeys.SUPABASE_WATCHLIST_WATERMARK] = watermark else preferences.remove(PreferencesKeys.SUPABASE_WATCHLIST_WATERMARK)
        }
    }

    val supabasePlaylistsWatermark: Flow<String?> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_PLAYLISTS_WATERMARK]
        }
        .distinctUntilChanged()

    suspend fun setSupabasePlaylistsWatermark(watermark: String?) {
        context.preferencesDataStore.edit { preferences ->
            if (watermark != null) preferences[PreferencesKeys.SUPABASE_PLAYLISTS_WATERMARK] = watermark else preferences.remove(PreferencesKeys.SUPABASE_PLAYLISTS_WATERMARK)
        }
    }

    val supabaseSyncPlayback: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_PLAYBACK] ?: true
        }
        .distinctUntilChanged()

    suspend fun setSupabaseSyncPlayback(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_PLAYBACK] = enabled
        }
    }

    val supabaseSyncWatchlist: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_WATCHLIST] ?: true
        }
        .distinctUntilChanged()

    suspend fun setSupabaseSyncWatchlist(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_WATCHLIST] = enabled
        }
    }

    val supabaseSyncPlaylists: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_PLAYLISTS] ?: true
        }
        .distinctUntilChanged()

    suspend fun setSupabaseSyncPlaylists(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_PLAYLISTS] = enabled
        }
    }

    val supabaseSyncSettings: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_SETTINGS] ?: true
        }
        .distinctUntilChanged()

    suspend fun setSupabaseSyncSettings(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_SETTINGS] = enabled
        }
    }

    val supabaseAddonsWatermark: Flow<String?> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_ADDONS_WATERMARK]
        }
        .distinctUntilChanged()

    suspend fun setSupabaseAddonsWatermark(watermark: String?) {
        context.preferencesDataStore.edit { preferences ->
            if (watermark != null) preferences[PreferencesKeys.SUPABASE_ADDONS_WATERMARK] = watermark else preferences.remove(PreferencesKeys.SUPABASE_ADDONS_WATERMARK)
        }
    }

    val supabaseSyncAddons: Flow<Boolean> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_ADDONS] ?: true
        }
        .distinctUntilChanged()

    suspend fun setSupabaseSyncAddons(enabled: Boolean) {
        context.preferencesDataStore.edit { preferences ->
            preferences[PreferencesKeys.SUPABASE_SYNC_ADDONS] = enabled
        }
    }

    val supabasePendingDeletedAddonUrls: Flow<Set<String>> = context.preferencesDataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[PreferencesKeys.SUPABASE_PENDING_DELETED_ADDON_URLS] ?: emptySet()
        }
        .distinctUntilChanged()

    suspend fun addPendingDeletedAddonUrl(url: String, addonType: String? = null) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        val norm = com.kuneplay.app.core.addons.AddonRepository.normalizeAddonUrl(trimmed)
        val entry = if (!addonType.isNullOrBlank()) "$addonType|$trimmed" else trimmed
        context.preferencesDataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.SUPABASE_PENDING_DELETED_ADDON_URLS] ?: emptySet()
            val filtered = current.filterNot { existing ->
                val rawUrl = existing.substringAfter('|', existing).trim()
                rawUrl == trimmed || com.kuneplay.app.core.addons.AddonRepository.normalizeAddonUrl(rawUrl) == norm
            }.toSet()
            preferences[PreferencesKeys.SUPABASE_PENDING_DELETED_ADDON_URLS] = filtered + entry
        }
    }

    suspend fun removePendingDeletedAddonUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        val norm = com.kuneplay.app.core.addons.AddonRepository.normalizeAddonUrl(trimmed)
        context.preferencesDataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.SUPABASE_PENDING_DELETED_ADDON_URLS] ?: emptySet()
            val filtered = current.filterNot { existing ->
                val rawUrl = existing.substringAfter('|', existing).trim()
                rawUrl == trimmed || com.kuneplay.app.core.addons.AddonRepository.normalizeAddonUrl(rawUrl) == norm
            }.toSet()
            preferences[PreferencesKeys.SUPABASE_PENDING_DELETED_ADDON_URLS] = filtered
        }
    }

    suspend fun clearPendingDeletedAddonUrls(urls: Set<String>) {
        if (urls.isEmpty()) return
        context.preferencesDataStore.edit { preferences ->
            val current = preferences[PreferencesKeys.SUPABASE_PENDING_DELETED_ADDON_URLS] ?: emptySet()
            preferences[PreferencesKeys.SUPABASE_PENDING_DELETED_ADDON_URLS] = current - urls
        }
    }

    suspend fun getAllSyncableSettings(): Map<String, String> {
        val prefs = context.preferencesDataStore.data.first()
        val result = mutableMapOf<String, String>()
        prefs[PreferencesKeys.CARD_SCALE_MODE]?.let { result["card_scale_mode"] = it }
        prefs[PreferencesKeys.NAVBAR_STYLE]?.let { result["navbar_style"] = it }
        prefs[PreferencesKeys.TOP_10_STYLE]?.let { result["top_10_style"] = it }
        prefs[PreferencesKeys.SECTION_LABEL_STYLE]?.let { result["section_label_style"] = it }
        prefs[PreferencesKeys.LONG_PRESS_STYLE]?.let { result["long_press_style"] = it }
        prefs[PreferencesKeys.CONTENT_REGION_PRESET]?.let { result["content_region_preset"] = it }
        prefs[PreferencesKeys.CONTENT_REGION_PRESETS]?.let { result["content_region_presets"] = it }
        prefs[PreferencesKeys.AMOLED_MODE]?.let { result["amoled_mode"] = it.toString() }
        result["app_language_tag"] = AppLocaleManager.DEFAULT_LANGUAGE_TAG
        val migratedV170 = prefs[PreferencesKeys.LIQUID_GLASS_DEFAULT_V170_MIGRATED] == true
        val effectiveUiBlur = resolveUiBlurEnabledPreference(
            storedBlurEnabled = prefs[PreferencesKeys.UI_BLUR_ENABLED],
            migratedToV170Default = migratedV170
        )
        result["ui_blur_enabled"] = effectiveUiBlur.toString()
        val effectiveGlassStyle = resolveGlassStylePreference(
            storedStyleId = prefs[PreferencesKeys.GLASS_STYLE],
            migratedToV170Default = migratedV170
        )
        result["glass_style"] = effectiveGlassStyle.id
        result["glass_style_default_epoch"] = LIQUID_GLASS_DEFAULT_EPOCH
        prefs[PreferencesKeys.DEFAULT_QUALITY]?.let { result["default_quality"] = it }
        prefs[PreferencesKeys.AUTO_PLAY_NEXT_EPISODE]?.let { result["auto_play_next_episode"] = it.toString() }
        prefs[PreferencesKeys.SEEK_INTERVAL_SECONDS]?.let { result["seek_interval_seconds"] = it.toString() }
        prefs[PreferencesKeys.AUTO_SKIP_INTRO]?.let { result["auto_skip_intro"] = it.toString() }
        prefs[PreferencesKeys.SKIP_INTRO_DURATION_SECONDS]?.let { result["skip_intro_duration_seconds"] = it.toString() }
        prefs[PreferencesKeys.SKIP_OUTRO_DURATION_SECONDS]?.let { result["skip_outro_duration_seconds"] = it.toString() }
        prefs[PreferencesKeys.COUNTDOWN_NEXT_EPISODE_SECONDS]?.let { result["countdown_next_episode_seconds"] = it.toString() }
        prefs[PreferencesKeys.SUBTITLE_SIZE_SP]?.let { result["subtitle_size_sp"] = it.toString() }
        prefs[PreferencesKeys.SUBTITLE_COLOR]?.let { result["subtitle_color"] = it }
        prefs[PreferencesKeys.SUBTITLE_OUTLINE]?.let { result["subtitle_outline"] = it.toString() }
        prefs[PreferencesKeys.SUBTITLE_BACKGROUND_ENABLED]?.let { result["subtitle_background_enabled"] = it.toString() }
        prefs[PreferencesKeys.SUBTITLE_FONT_STYLE]?.let { result["subtitle_font_style"] = it }
        prefs[PreferencesKeys.SUBTITLE_BOLD]?.let { result["subtitle_bold"] = it.toString() }
        prefs[PreferencesKeys.SUBTITLE_EDGE_STYLE]?.let { result["subtitle_edge_style"] = it }
        prefs[PreferencesKeys.SUBTITLE_BG_STYLE]?.let { result["subtitle_bg_style"] = it }
        prefs[PreferencesKeys.SUBTITLE_BG_OPACITY]?.let { result["subtitle_bg_opacity"] = it.toString() }
        prefs[PreferencesKeys.SUBTITLE_ANIMATION_STYLE]?.let { result["subtitle_animation_style"] = it }
        prefs[PreferencesKeys.SUBTITLE_VERTICAL_POSITION]?.let { result["subtitle_vertical_position"] = it }
        prefs[PreferencesKeys.SUBTITLE_HORIZONTAL_ALIGN]?.let { result["subtitle_horizontal_align"] = it }
        prefs[PreferencesKeys.SUBTITLE_VERTICAL_OFFSET_PCT]?.let { result["subtitle_vertical_offset_pct"] = it.toString() }
        prefs[PreferencesKeys.EXTERNAL_SUBTITLES_ENABLED]?.let { result["external_subtitles_enabled"] = it.toString() }
        prefs[PreferencesKeys.HARDWARE_ACCELERATION_ENABLED]?.let { result["hardware_acceleration_enabled"] = it.toString() }
        prefs[PreferencesKeys.AUDIO_DECODER_MODE]?.let { result["audio_decoder_mode"] = it }
        prefs[PreferencesKeys.PREFERRED_AUDIO_LANGUAGE]?.let { result["preferred_audio_language"] = it }
        prefs[PreferencesKeys.PREFERRED_SUBTITLE_LANGUAGE]?.let { result["preferred_subtitle_language"] = it }
        prefs[PreferencesKeys.SMART_FAILOVER_ENABLED]?.let { result["smart_failover_enabled"] = it.toString() }
        prefs[PreferencesKeys.AUDIO_PASSTHROUGH_ENABLED]?.let { result["audio_passthrough_enabled"] = it.toString() }
        prefs[PreferencesKeys.WIFI_ONLY_DOWNLOADS]?.let { result["wifi_only_downloads"] = it.toString() }
        prefs[PreferencesKeys.P2P_STREAMS_ENABLED]?.let { result["p2p_streams_enabled"] = it.toString() }
        prefs[PreferencesKeys.AUTO_CACHE_CLEANUP_ENABLED]?.let { result["auto_cache_cleanup_enabled"] = it.toString() }
        prefs[PreferencesKeys.MAX_CACHE_LIMIT_MB]?.let { result["max_cache_limit_mb"] = it.toString() }
        prefs[PreferencesKeys.CACHE_RETENTION_DAYS]?.let { result["cache_retention_days"] = it.toString() }
        prefs[PreferencesKeys.AUTO_CLEAR_P2P_ON_EXIT]?.let { result["auto_clear_p2p_on_exit"] = it.toString() }
        prefs[PreferencesKeys.EXTRA_CONTENT_ENABLED]?.let { result["extra_content_enabled"] = it.toString() }
        prefs[PreferencesKeys.REDUCE_MOTION]?.let { result["reduce_motion"] = it.toString() }
        prefs[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED]?.let { result["haptic_feedback_enabled"] = it.toString() }
        prefs[PreferencesKeys.MEDIA_DETAILS_LAYOUT_STYLE]?.let { result["media_details_layout_style"] = it }
        prefs[PreferencesKeys.EPISODE_LAYOUT_STYLE]?.let { result["episode_layout_style"] = it }
        result["hidden_default_avatar_ids"] = (prefs[PreferencesKeys.HIDDEN_DEFAULT_AVATAR_IDS] ?: emptySet()).sorted().joinToString(",")
        result["favorite_media_ids"] = prefs[PreferencesKeys.FAVORITE_MEDIA_IDS] ?: ""
        result["media_reactions"] = prefs[PreferencesKeys.MEDIA_REACTIONS] ?: ""
        prefs[PreferencesKeys.ACTIVE_PROVIDER]?.let { if (it.isNotBlank()) result["active_provider"] = it }
        prefs[PreferencesKeys.REPOSITORY_URLS]?.let { urls ->
            if (urls.isNotEmpty()) result["repository_urls"] = urls.joinToString(",")
        }
        result["disabled_plugins"] = (prefs[PreferencesKeys.DISABLED_PLUGINS] ?: emptySet()).sorted().joinToString(",")
        return result
    }

    suspend fun applySyncableSettings(
        settings: Map<String, String>,
        isInitialRestore: Boolean = false
    ) {
        context.preferencesDataStore.edit { prefs ->
            settings["card_scale_mode"]?.let { prefs[PreferencesKeys.CARD_SCALE_MODE] = it }
            settings["navbar_style"]?.let { prefs[PreferencesKeys.NAVBAR_STYLE] = it }
            settings["top_10_style"]?.let { prefs[PreferencesKeys.TOP_10_STYLE] = it }
            settings["section_label_style"]?.let { prefs[PreferencesKeys.SECTION_LABEL_STYLE] = it }
            settings["long_press_style"]?.let { prefs[PreferencesKeys.LONG_PRESS_STYLE] = it }
            val syncedPresetsCsv = settings["content_region_presets"]
            val syncedSinglePreset = settings["content_region_preset"]
            if (!syncedPresetsCsv.isNullOrBlank() || !syncedSinglePreset.isNullOrBlank()) {
                val parsed = ContentRegionPreset.parseList(syncedPresetsCsv, syncedSinglePreset)
                prefs[PreferencesKeys.CONTENT_REGION_PRESET] = parsed.first().id
                prefs[PreferencesKeys.CONTENT_REGION_PRESETS] = ContentRegionPreset.encodeList(parsed)
                com.kuneplay.app.core.util.TmdbBridge.activeRegionPresets = parsed
            }
            settings["amoled_mode"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.AMOLED_MODE] = it }
            settings["app_language_tag"]?.let { _ ->
                val cleanTag = AppLocaleManager.DEFAULT_LANGUAGE_TAG
                prefs[PreferencesKeys.APP_LANGUAGE_TAG] = cleanTag
                AppLocaleManager.saveTagSync(context, cleanTag)
            }
            com.kuneplay.app.core.addons.CatalogMetadataMediator.updateLocaleAndRegion(
                appLanguageTag = AppLocaleManager.readSavedTagSync(context),
                regionPresets = com.kuneplay.app.core.util.TmdbBridge.activeRegionPresets
            )
            val resolvedSyncBlur = resolveSyncableUiBlurEnabled(
                incomingBlurEnabled = settings["ui_blur_enabled"]?.toBooleanStrictOrNull(),
                incomingEpoch = settings["glass_style_default_epoch"]
            )
            if (resolvedSyncBlur != null) {
                prefs[PreferencesKeys.UI_BLUR_ENABLED] = resolvedSyncBlur
            }
            val resolvedSyncGlass = resolveSyncableGlassStyle(
                incomingStyleId = settings["glass_style"],
                incomingEpoch = settings["glass_style_default_epoch"]
            )
            if (resolvedSyncGlass != null) {
                prefs[PreferencesKeys.GLASS_STYLE] = resolvedSyncGlass.id
                prefs[PreferencesKeys.LIQUID_GLASS_DEFAULT_V170_MIGRATED] = true
            }
            settings["default_quality"]?.let { prefs[PreferencesKeys.DEFAULT_QUALITY] = it }
            settings["auto_play_next_episode"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.AUTO_PLAY_NEXT_EPISODE] = it }
            settings["seek_interval_seconds"]?.toIntOrNull()?.let { prefs[PreferencesKeys.SEEK_INTERVAL_SECONDS] = it }
            settings["auto_skip_intro"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.AUTO_SKIP_INTRO] = it }
            settings["skip_intro_duration_seconds"]?.toIntOrNull()?.let { prefs[PreferencesKeys.SKIP_INTRO_DURATION_SECONDS] = it }
            settings["skip_outro_duration_seconds"]?.toIntOrNull()?.let { prefs[PreferencesKeys.SKIP_OUTRO_DURATION_SECONDS] = it }
            settings["countdown_next_episode_seconds"]?.toIntOrNull()?.let { prefs[PreferencesKeys.COUNTDOWN_NEXT_EPISODE_SECONDS] = it }
            settings["subtitle_size_sp"]?.toIntOrNull()?.let {
                prefs[PreferencesKeys.SUBTITLE_SIZE_SP] = it.coerceIn(
                    com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig.MIN_FONT_SIZE_SP,
                    com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig.MAX_FONT_SIZE_SP
                )
            }
            settings["subtitle_color"]?.let { prefs[PreferencesKeys.SUBTITLE_COLOR] = it.trim().uppercase() }
            settings["subtitle_outline"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.SUBTITLE_OUTLINE] = it }
            settings["subtitle_background_enabled"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.SUBTITLE_BACKGROUND_ENABLED] = it }
            settings["subtitle_font_style"]?.let {
                prefs[PreferencesKeys.SUBTITLE_FONT_STYLE] = com.kuneplay.app.ui.player.subtitles.CaptionFontStyle.fromId(it).id
            }
            settings["subtitle_bold"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.SUBTITLE_BOLD] = it }
            settings["subtitle_edge_style"]?.let {
                val edge = com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.fromId(it)
                prefs[PreferencesKeys.SUBTITLE_EDGE_STYLE] = edge.id
                prefs[PreferencesKeys.SUBTITLE_OUTLINE] = edge != com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle.NONE
            }
            settings["subtitle_bg_style"]?.let {
                val bg = com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.fromId(it)
                prefs[PreferencesKeys.SUBTITLE_BG_STYLE] = bg.id
                prefs[PreferencesKeys.SUBTITLE_BACKGROUND_ENABLED] = bg != com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle.NONE
            }
            settings["subtitle_bg_opacity"]?.toIntOrNull()?.let {
                prefs[PreferencesKeys.SUBTITLE_BG_OPACITY] = it.coerceIn(0, 100)
            }
            settings["subtitle_animation_style"]?.let {
                prefs[PreferencesKeys.SUBTITLE_ANIMATION_STYLE] = com.kuneplay.app.ui.player.subtitles.CaptionAnimationStyle.fromId(it).id
            }
            settings["subtitle_vertical_position"]?.let {
                prefs[PreferencesKeys.SUBTITLE_VERTICAL_POSITION] = com.kuneplay.app.ui.player.subtitles.CaptionVerticalPosition.fromId(it).id
            }
            settings["subtitle_horizontal_align"]?.let {
                prefs[PreferencesKeys.SUBTITLE_HORIZONTAL_ALIGN] = com.kuneplay.app.ui.player.subtitles.CaptionHorizontalAlign.fromId(it).id
            }
            settings["subtitle_vertical_offset_pct"]?.toIntOrNull()?.let {
                prefs[PreferencesKeys.SUBTITLE_VERTICAL_OFFSET_PCT] = it.coerceIn(
                    0,
                    com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig.MAX_VERTICAL_OFFSET_PERCENT
                )
            }
            settings["external_subtitles_enabled"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.EXTERNAL_SUBTITLES_ENABLED] = it }
            settings["hardware_acceleration_enabled"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.HARDWARE_ACCELERATION_ENABLED] = it }
            settings["audio_decoder_mode"]?.let {
                prefs[PreferencesKeys.AUDIO_DECODER_MODE] = com.kuneplay.app.ui.player.AudioDecoderMode.fromPreference(it).prefValue
            }
            settings["preferred_audio_language"]?.takeIf { it.isNotBlank() }?.let {
                prefs[PreferencesKeys.PREFERRED_AUDIO_LANGUAGE] = it.trim().lowercase()
            }
            settings["preferred_subtitle_language"]?.takeIf { it.isNotBlank() }?.let {
                prefs[PreferencesKeys.PREFERRED_SUBTITLE_LANGUAGE] = it.trim().lowercase()
            }
            settings["smart_failover_enabled"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.SMART_FAILOVER_ENABLED] = it }
            settings["audio_passthrough_enabled"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.AUDIO_PASSTHROUGH_ENABLED] = it }
            settings["wifi_only_downloads"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.WIFI_ONLY_DOWNLOADS] = it }
            settings["p2p_streams_enabled"]?.toBooleanStrictOrNull()?.let { enabled ->
                prefs[PreferencesKeys.P2P_STREAMS_ENABLED] = enabled
                com.kuneplay.app.core.p2p.P2pSettingsRepository.ensureLoaded()
                com.kuneplay.app.core.p2p.P2pSettingsRepository.setP2pEnabled(enabled)
            }
            settings["auto_cache_cleanup_enabled"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.AUTO_CACHE_CLEANUP_ENABLED] = it }
            settings["max_cache_limit_mb"]?.toIntOrNull()?.let { prefs[PreferencesKeys.MAX_CACHE_LIMIT_MB] = it.coerceIn(250, 2048) }
            settings["cache_retention_days"]?.toIntOrNull()?.let { prefs[PreferencesKeys.CACHE_RETENTION_DAYS] = it.coerceIn(1, 90) }
            settings["auto_clear_p2p_on_exit"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.AUTO_CLEAR_P2P_ON_EXIT] = it }
            settings["extra_content_enabled"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.EXTRA_CONTENT_ENABLED] = it }
            settings["reduce_motion"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.REDUCE_MOTION] = it }
            settings["haptic_feedback_enabled"]?.toBooleanStrictOrNull()?.let { prefs[PreferencesKeys.HAPTIC_FEEDBACK_ENABLED] = it }
            settings["media_details_layout_style"]?.let {
                prefs[PreferencesKeys.MEDIA_DETAILS_LAYOUT_STYLE] = MediaDetailsLayoutStyle.fromId(it).id
            }
            settings["episode_layout_style"]?.let {
                prefs[PreferencesKeys.EPISODE_LAYOUT_STYLE] = EpisodeLayoutStyle.fromId(it).id
            }

            settings["favorite_media_ids"]?.let { remoteFavsRaw ->
                if (isInitialRestore) {
                    val localFavsRaw = prefs[PreferencesKeys.FAVORITE_MEDIA_IDS] ?: ""
                    val mergedFavs = (localFavsRaw.split(",") + remoteFavsRaw.split(","))
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .toSet()
                    prefs[PreferencesKeys.FAVORITE_MEDIA_IDS] = mergedFavs.joinToString(",")
                } else {
                    prefs[PreferencesKeys.FAVORITE_MEDIA_IDS] = remoteFavsRaw
                }
            }

            settings["media_reactions"]?.let { remoteReactions ->
                if (isInitialRestore) {
                    if (remoteReactions.isNotBlank()) {
                        val localRaw = prefs[PreferencesKeys.MEDIA_REACTIONS] ?: ""
                        val mergedMap = mutableMapOf<String, String>()
                        localRaw.split(";").forEach { entry ->
                            val parts = entry.split("=")
                            if (parts.size == 2 && parts[0].isNotBlank()) mergedMap[parts[0]] = parts[1]
                        }
                        remoteReactions.split(";").forEach { entry ->
                            val parts = entry.split("=")
                            if (parts.size == 2 && parts[0].isNotBlank()) mergedMap[parts[0]] = parts[1]
                        }
                        prefs[PreferencesKeys.MEDIA_REACTIONS] = mergedMap.entries.joinToString(";") { "${it.key}=${it.value}" }
                    }
                } else {
                    prefs[PreferencesKeys.MEDIA_REACTIONS] = remoteReactions
                }
            }

            settings["active_provider"]?.let { if (it.isNotBlank()) prefs[PreferencesKeys.ACTIVE_PROVIDER] = it }

            if (isInitialRestore) {
                settings["repository_urls"]?.let { remoteUrlsCsv ->
                    val remoteUrls = remoteUrlsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                    if (remoteUrls.isNotEmpty()) {
                        val currentUrls = prefs[PreferencesKeys.REPOSITORY_URLS] ?: emptySet()
                        prefs[PreferencesKeys.REPOSITORY_URLS] = currentUrls + remoteUrls
                    }
                }
            }

            settings["disabled_plugins"]?.let { remoteDisabledCsv ->
                val remoteDisabled = remoteDisabledCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                prefs[PreferencesKeys.DISABLED_PLUGINS] = remoteDisabled
            }

            settings["hidden_default_avatar_ids"]?.let { hiddenCsv ->
                val hiddenIds = hiddenCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                prefs[PreferencesKeys.HIDDEN_DEFAULT_AVATAR_IDS] = hiddenIds
            }
        }
    }

    suspend fun getSavedPlayerBrightness(): Pair<Float, Long> {
        val prefs = context.preferencesDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()
        val level = prefs[PreferencesKeys.PLAYER_BRIGHTNESS_OVERRIDE] ?: -1f
        val updatedAtMs = prefs[PreferencesKeys.PLAYER_BRIGHTNESS_UPDATED_AT_MS] ?: 0L
        return level to updatedAtMs
    }

    suspend fun setSavedPlayerBrightness(brightness: Float, updatedAtMs: Long = System.currentTimeMillis()) {
        val clamped = brightness.coerceIn(0.01f, 1.0f)
        context.preferencesDataStore.edit { prefs ->
            prefs[PreferencesKeys.PLAYER_BRIGHTNESS_OVERRIDE] = clamped
            prefs[PreferencesKeys.PLAYER_BRIGHTNESS_UPDATED_AT_MS] = updatedAtMs
        }
    }

    suspend fun clearSavedPlayerBrightness() {
        context.preferencesDataStore.edit { prefs ->
            prefs.remove(PreferencesKeys.PLAYER_BRIGHTNESS_OVERRIDE)
            prefs.remove(PreferencesKeys.PLAYER_BRIGHTNESS_UPDATED_AT_MS)
        }
    }

    companion object {
        internal const val LIQUID_GLASS_DEFAULT_EPOCH = "1.7.0"

        internal fun resolveGlassStylePreference(
            storedStyleId: String?,
            migratedToV170Default: Boolean
        ): GlassStyle = if (!migratedToV170Default) {
            GlassStyle.LIQUID
        } else {
            GlassStyle.fromId(storedStyleId)
        }

        internal fun resolveUiBlurEnabledPreference(
            storedBlurEnabled: Boolean?,
            migratedToV170Default: Boolean
        ): Boolean = if (!migratedToV170Default) {
            true
        } else {
            storedBlurEnabled ?: true
        }

        internal fun resolveSyncableGlassStyle(
            incomingStyleId: String?,
            incomingEpoch: String?
        ): GlassStyle? {
            if (incomingStyleId.isNullOrBlank()) return null
            return if (incomingEpoch == LIQUID_GLASS_DEFAULT_EPOCH) {
                GlassStyle.fromId(incomingStyleId)
            } else {
                // Pre-1.7.0 cloud backups defaulted to Frosted; promote to Liquid Glass on 1.7.0+
                GlassStyle.LIQUID
            }
        }

        internal fun resolveSyncableUiBlurEnabled(
            incomingBlurEnabled: Boolean?,
            incomingEpoch: String?
        ): Boolean? {
            return if (incomingEpoch == LIQUID_GLASS_DEFAULT_EPOCH) {
                incomingBlurEnabled
            } else {
                // Pre-1.7.0 upgrades promote glass blur ON by default alongside Liquid Glass
                true
            }
        }

        @Volatile
        private var instance: PreferencesRepository? = null

        fun getInstance(context: Context): PreferencesRepository {
            return instance ?: synchronized(this) {
                instance ?: PreferencesRepository(context.applicationContext).also { instance = it }
            }
        }

        fun getMaxSupportedBufferSizeMb(context: Context): Int {
            val actMan = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            actMan?.getMemoryInfo(memInfo)
            val totalRamGb = memInfo.totalMem / (1024L * 1024L * 1024L)
            return when {
                totalRamGb <= 2 -> 25
                totalRamGb <= 4 -> 50
                else -> 100
            }
        }
    }
}
