package com.kuneplay.app.ui.settings.models

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.kuneplay.app.R
import com.kuneplay.app.data.profile.UserProfile

enum class SettingsCategory(
    @StringRes val titleRes: Int,
    val icon: ImageVector,
    @StringRes val descriptionRes: Int
) {
    Account(
        titleRes = R.string.settings_cat_account_title,
        icon = Icons.Outlined.AccountCircle,
        descriptionRes = R.string.settings_cat_account_desc
    ),
    Appearance(
        titleRes = R.string.settings_cat_appearance_title,
        icon = Icons.Outlined.Palette,
        descriptionRes = R.string.settings_cat_appearance_desc
    ),
    Playback(
        titleRes = R.string.settings_cat_playback_title,
        icon = Icons.Outlined.PlayArrow,
        descriptionRes = R.string.settings_cat_playback_desc
    ),
    Downloads(
        titleRes = R.string.settings_cat_downloads_title,
        icon = Icons.Outlined.Download,
        descriptionRes = R.string.settings_cat_downloads_desc
    ),
    Notifications(
        titleRes = R.string.settings_cat_notifications_title,
        icon = Icons.Outlined.Notifications,
        descriptionRes = R.string.settings_cat_notifications_desc
    ),
    Assistant(
        titleRes = R.string.settings_cat_assistant_title,
        icon = Icons.Outlined.AutoAwesome,
        descriptionRes = R.string.settings_cat_assistant_desc
    ),
    Ecosystem(
        titleRes = R.string.settings_cat_ecosystem_title,
        icon = Icons.Outlined.Extension,
        descriptionRes = R.string.settings_cat_ecosystem_desc
    ),
    Privacy(
        titleRes = R.string.settings_cat_privacy_title,
        icon = Icons.Outlined.Security,
        descriptionRes = R.string.settings_cat_privacy_desc
    ),
    Language(
        titleRes = R.string.settings_cat_language_title,
        icon = Icons.Outlined.Translate,
        descriptionRes = R.string.settings_cat_language_desc
    ),
    Storage(
        titleRes = R.string.settings_cat_storage_title,
        icon = Icons.Outlined.Storage,
        descriptionRes = R.string.settings_cat_storage_desc
    ),
    About(
        titleRes = R.string.settings_section_about,
        icon = Icons.Outlined.Info,
        descriptionRes = R.string.settings_cat_about_desc
    ),
    // Legacy groups retained for source compatibility with older search entries/tests.
    General(
        titleRes = R.string.settings_cat_general_title,
        icon = Icons.Outlined.Settings,
        descriptionRes = R.string.settings_cat_general_desc
    ),
    Advanced(
        titleRes = R.string.settings_cat_advanced_title,
        icon = Icons.Outlined.Storage,
        descriptionRes = R.string.settings_cat_advanced_desc
    ),
}

enum class SettingsPage(
    val route: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val category: SettingsCategory,
    val icon: ImageVector
) {
    Playback(
        route = "settings/playback",
        titleRes = R.string.settings_page_playback_title,
        subtitleRes = R.string.settings_page_playback_subtitle,
        category = SettingsCategory.Playback,
        icon = Icons.Outlined.PlayArrow
    ),
    Appearance(
        route = "settings/appearance",
        titleRes = R.string.settings_appearance_title,
        subtitleRes = R.string.settings_page_appearance_subtitle,
        category = SettingsCategory.Appearance,
        icon = Icons.Outlined.Tune
    ),
    Downloads(
        route = "settings/downloads",
        titleRes = R.string.settings_page_downloads_title,
        subtitleRes = R.string.settings_page_downloads_subtitle,
        category = SettingsCategory.Downloads,
        icon = Icons.Outlined.Download
    ),
    Notifications(
        route = "settings/notifications",
        titleRes = R.string.settings_page_notifications_title,
        subtitleRes = R.string.settings_page_notifications_subtitle,
        category = SettingsCategory.Notifications,
        icon = Icons.Outlined.Notifications
    ),
    Assistant(
        route = "settings/assistant",
        titleRes = R.string.settings_page_assistant_title,
        subtitleRes = R.string.settings_page_assistant_subtitle,
        category = SettingsCategory.Assistant,
        icon = Icons.Outlined.AutoAwesome
    ),
    Integrations(
        route = "settings/integrations",
        titleRes = R.string.settings_page_integrations_title,
        subtitleRes = R.string.settings_page_integrations_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = Icons.Outlined.Cable
    ),
    Plugins(
        route = "settings/plugins",
        titleRes = R.string.settings_page_plugins_title,
        subtitleRes = R.string.settings_page_plugins_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = Icons.Outlined.Extension
    ),
    TvCompanion(
        route = "settings/tv_companion",
        titleRes = R.string.settings_page_tv_title,
        subtitleRes = R.string.settings_page_tv_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = Icons.Outlined.Tv
    ),
    Gifts(
        route = "settings/gifts",
        titleRes = R.string.settings_page_gifts_title,
        subtitleRes = R.string.settings_page_gifts_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = Icons.Outlined.CardGiftcard
    ),
    Supporters(
        route = "settings/supporters",
        titleRes = R.string.settings_page_supporters_title,
        subtitleRes = R.string.settings_page_supporters_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = Icons.Outlined.Coffee
    ),
    Privacy(
        route = "settings/privacy",
        titleRes = R.string.settings_page_privacy_title,
        subtitleRes = R.string.settings_page_privacy_subtitle,
        category = SettingsCategory.Privacy,
        icon = Icons.Outlined.Security
    ),
    Language(
        route = "settings/language",
        titleRes = R.string.settings_page_language_title,
        subtitleRes = R.string.settings_page_language_subtitle,
        category = SettingsCategory.Language,
        icon = Icons.Outlined.Translate
    ),
    Storage(
        route = "settings/storage",
        titleRes = R.string.settings_storage_cache_title,
        subtitleRes = R.string.settings_page_storage_subtitle,
        category = SettingsCategory.Storage,
        icon = Icons.Outlined.Storage
    ),
    HelpFeedback(
        route = "settings/help_feedback",
        titleRes = R.string.settings_page_help_feedback_title,
        subtitleRes = R.string.settings_page_help_feedback_subtitle,
        category = SettingsCategory.About,
        icon = Icons.Outlined.SupportAgent
    ),
    Updates(
        route = "settings/updates",
        titleRes = R.string.settings_page_updates_title,
        subtitleRes = R.string.settings_page_updates_subtitle,
        category = SettingsCategory.About,
        icon = Icons.Outlined.SystemUpdateAlt
    ),
    About(
        route = "settings/about",
        titleRes = R.string.settings_page_about_title,
        subtitleRes = R.string.settings_page_about_subtitle,
        category = SettingsCategory.About,
        icon = Icons.Outlined.Info
    );

    companion object {
        fun fromRoute(route: String?): SettingsPage? = entries.firstOrNull { it.route == route }
    }
}

fun SettingsPage.isVisibleFor(profile: UserProfile): Boolean {
    if (profile.isKids) {
        return this != SettingsPage.Integrations &&
               this != SettingsPage.Plugins &&
               this != SettingsPage.TvCompanion
    }
    return true
}

data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val description: String,
    val category: SettingsCategory,
    val page: SettingsPage,
    val keywords: List<String>,
    val icon: ImageVector
) {
    val searchableText: String = (listOf(title, description, category.name, page.name) + keywords)
        .joinToString(" ")
        .lowercase()
}
