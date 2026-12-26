package com.kuneplay.app.data.preferences

import android.app.LocaleManager
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import android.text.TextUtils
import android.view.View
import androidx.compose.runtime.Immutable
import java.util.Locale

@Immutable
enum class AppLanguage(
    val tag: String,
    val nativeName: String,
    val englishName: String,
    val isRtl: Boolean = false,
) {
    SYSTEM("", "System default", "System default", false),
    ENGLISH("en", "English", "English", false),
    HINDI("hi", "हिन्दी", "Hindi", false),
    SPANISH("es", "Español", "Spanish", false),
    PORTUGUESE("pt-BR", "Português (Brasil)", "Portuguese (Brazil)", false),
    ARABIC("ar", "العربية", "Arabic", true),
    FRENCH("fr", "Français", "French", false),
    INDONESIAN("id", "Bahasa Indonesia", "Indonesian", false),
    TURKISH("tr", "Türkçe", "Turkish", false);

    companion object {
        fun fromTag(raw: String?): AppLanguage {
            val cleaned = raw?.trim()?.replace('_', '-').orEmpty()
            if (cleaned.isEmpty()) return SYSTEM
            val lower = cleaned.lowercase(Locale.ROOT)
            entries.firstOrNull { it.tag.isNotEmpty() && it.tag.equals(lower, ignoreCase = true) }
                ?.let { return it }

            return when (lower.substringBefore('-')) {
                "en" -> ENGLISH
                "hi" -> HINDI
                "es" -> SPANISH
                "pt" -> PORTUGUESE
                "ar" -> ARABIC
                "fr" -> FRENCH
                "id", "in" -> INDONESIAN
                "tr" -> TURKISH
                else -> SYSTEM
            }
        }
    }
}

object AppLocaleManager {
    const val PREFS_NAME = "kuneplay_settings"
    const val KEY_APP_LANGUAGE_TAG = "app_language_tag"
    const val DEFAULT_LANGUAGE_TAG = "id"
    const val LANGUAGE_PICKER_ENABLED = false
    val selectableLanguages: List<AppLanguage> = listOf(AppLanguage.INDONESIAN)

    fun readSavedTagSync(context: Context): String {
        return DEFAULT_LANGUAGE_TAG
    }

    fun saveTagSync(context: Context, tag: String) {
        val clean = DEFAULT_LANGUAGE_TAG
        runCatching {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_APP_LANGUAGE_TAG, clean)
                .apply()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val lm = context.getSystemService(LocaleManager::class.java)
                lm?.applicationLocales = LocaleList.forLanguageTags(clean)
            }
        }
    }

    fun resolveLocale(baseContext: Context, tag: String): Locale {
        return Locale.forLanguageTag(DEFAULT_LANGUAGE_TAG)
    }

    fun isRtlLocale(locale: Locale): Boolean {
        val rtlByApi = runCatching {
            TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL
        }.getOrDefault(false)
        return rtlByApi || locale.language.lowercase(Locale.ROOT) in setOf("ar", "he", "iw", "fa", "ur")
    }

    fun wrapAttachBaseContext(base: Context): Context {
        val locale = resolveLocale(base, DEFAULT_LANGUAGE_TAG)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }

    fun createLocalizedContextWrapper(
        activityContext: Context,
        tag: String,
        baseConfig: Configuration = activityContext.resources.configuration,
    ): Pair<Context, Configuration> {
        val locale = resolveLocale(activityContext, tag)
        val config = Configuration(baseConfig).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        val localizedResContext = activityContext.createConfigurationContext(config)
        return LocalizedActivityContextWrapper(activityContext, localizedResContext) to config
    }

    private class LocalizedActivityContextWrapper(
        activityBase: Context,
        private val localizedResourcesContext: Context,
    ) : ContextWrapper(activityBase) {
        override fun getResources(): Resources = localizedResourcesContext.resources
    }
}
