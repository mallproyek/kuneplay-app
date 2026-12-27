package com.kuneplay.app.ui.settings.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.ui.settings.components.OpenSettingsRow
import com.kuneplay.app.ui.settings.components.OpenSettingsSectionHeader
import com.kuneplay.app.ui.settings.components.SettingsScaffold
import com.kuneplay.app.ui.settings.components.SettingsTokens
import com.kuneplay.app.ui.theme.AppFontFamily

@Composable
private fun SettingsInfoNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = SettingsTokens.TextWhite54,
        ),
        modifier = modifier.padding(top = 14.dp, bottom = 8.dp),
    )
}

/**
 * Fase 10 framework page — notification category controls arrive in Fase 11.
 */
@Composable
fun NotificationsSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsScaffold(
        title = stringResource(R.string.settings_page_notifications_title),
        onBack = onBack,
        modifier = modifier,
    ) { _ ->
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsInfoNote(stringResource(R.string.settings_notifications_phase_note))
            OpenSettingsSectionHeader(title = stringResource(R.string.settings_notifications_section_categories))
            OpenSettingsRow(
                title = stringResource(R.string.settings_notifications_row_system_title),
                subtitle = stringResource(R.string.settings_notifications_row_system_subtitle),
                enabled = false,
            )
            OpenSettingsRow(
                title = stringResource(R.string.settings_notifications_row_streak_title),
                subtitle = stringResource(R.string.settings_notifications_row_streak_subtitle),
                enabled = false,
            )
            OpenSettingsRow(
                title = stringResource(R.string.settings_notifications_row_content_title),
                subtitle = stringResource(R.string.settings_notifications_row_content_subtitle),
                enabled = false,
            )
            OpenSettingsRow(
                title = stringResource(R.string.settings_notifications_row_recommendations_title),
                subtitle = stringResource(R.string.settings_notifications_row_recommendations_subtitle),
                enabled = false,
            )
            OpenSettingsRow(
                title = stringResource(R.string.settings_notifications_row_assistant_title),
                subtitle = stringResource(R.string.settings_notifications_row_assistant_subtitle),
                enabled = false,
            )
            OpenSettingsRow(
                title = stringResource(R.string.settings_notifications_row_account_title),
                subtitle = stringResource(R.string.settings_notifications_row_account_subtitle),
                enabled = false,
            )
        }
    }
}

/**
 * Fase 10 framework page — Kai & Yura Assistant settings arrive in Fase 12.
 */
@Composable
fun AssistantSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsScaffold(
        title = stringResource(R.string.settings_page_assistant_title),
        onBack = onBack,
        modifier = modifier,
    ) { _ ->
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsInfoNote(stringResource(R.string.settings_assistant_phase_note))
            OpenSettingsSectionHeader(title = stringResource(R.string.settings_assistant_section_preferences))
            OpenSettingsRow(
                title = stringResource(R.string.settings_assistant_row_voice_title),
                subtitle = stringResource(R.string.settings_assistant_row_voice_subtitle),
                enabled = false,
            )
            OpenSettingsRow(
                title = stringResource(R.string.settings_assistant_row_language_title),
                subtitle = stringResource(R.string.settings_assistant_row_language_subtitle),
                enabled = false,
            )
            OpenSettingsRow(
                title = stringResource(R.string.settings_assistant_row_history_title),
                subtitle = stringResource(R.string.settings_assistant_row_history_subtitle),
                enabled = false,
            )
        }
    }
}

/**
 * Privacy summary page; keeps the existing local-first guarantees accessible as its own category.
 */
@Composable
fun PrivacySettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsScaffold(
        title = stringResource(R.string.settings_page_privacy_title),
        onBack = onBack,
        modifier = modifier,
    ) { _ ->
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsInfoNote(stringResource(R.string.settings_privacy_note))
            OpenSettingsSectionHeader(title = stringResource(R.string.settings_privacy_section_guarantees))
            OpenSettingsRow(
                title = stringResource(R.string.settings_privacy_row_local_title),
                subtitle = stringResource(R.string.settings_privacy_row_local_subtitle),
                enabled = false,
            )
            OpenSettingsRow(
                title = stringResource(R.string.settings_privacy_row_tracking_title),
                subtitle = stringResource(R.string.settings_privacy_row_tracking_subtitle),
                enabled = false,
            )
            OpenSettingsRow(
                title = stringResource(R.string.settings_privacy_row_sync_title),
                subtitle = stringResource(R.string.settings_privacy_row_sync_subtitle),
                enabled = false,
            )
        }
    }
}

/**
 * Language page; reflects the current single-language state (Bahasa Indonesia).
 */
@Composable
fun LanguageSettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsScaffold(
        title = stringResource(R.string.settings_page_language_title),
        onBack = onBack,
        modifier = modifier,
    ) { _ ->
        Column(modifier = Modifier.fillMaxWidth()) {
            SettingsInfoNote(stringResource(R.string.settings_language_only_note))
            OpenSettingsSectionHeader(title = stringResource(R.string.settings_language_section_current))
            OpenSettingsRow(
                title = stringResource(R.string.settings_app_language_title),
                subtitle = stringResource(R.string.settings_language_current_value),
                enabled = false,
            )
        }
    }
}
