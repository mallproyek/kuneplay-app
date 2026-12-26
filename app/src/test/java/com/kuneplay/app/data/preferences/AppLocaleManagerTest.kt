package com.kuneplay.app.data.preferences

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.kuneplay.app.ui.util.findActivity
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLocaleManagerTest {

    private lateinit var context: Context
    private lateinit var repository: PreferencesRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        repository = PreferencesRepository.getInstance(context)
        AppLocaleManager.saveTagSync(context, "")
    }

    @After
    fun tearDown() = runBlocking {
        repository.setAppLanguageTag("")
        AppLocaleManager.saveTagSync(context, "")
    }

    @Test
    fun appLanguageFromTag_resolvesAllSupportedAndFallbackCodes() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("   "))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("xx-UNKNOWN"))

        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("EN-US"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromTag("hi"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag("es"))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromTag("pt-BR"))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromTag("pt_br"))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromTag("pt"))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromTag("ar"))
        assertEquals(AppLanguage.FRENCH, AppLanguage.fromTag("fr"))
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromTag("id"))
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromTag("in"))
        assertEquals(AppLanguage.TURKISH, AppLanguage.fromTag("tr"))
    }

    @Test
    fun rtlDetection_onlyTrueForArabicAndRtlLocales() {
        assertTrue(AppLanguage.ARABIC.isRtl)
        AppLanguage.entries
            .filter { it != AppLanguage.ARABIC }
            .forEach { lang ->
                assertFalse("Expected $lang not to be RTL", lang.isRtl)
            }

        assertTrue(AppLocaleManager.isRtlLocale(Locale.forLanguageTag("ar")))
        assertFalse(AppLocaleManager.isRtlLocale(Locale.forLanguageTag("en")))
        assertFalse(AppLocaleManager.isRtlLocale(Locale.forLanguageTag("hi")))
        assertFalse(AppLocaleManager.isRtlLocale(Locale.forLanguageTag("pt-BR")))
    }

    @Test
    fun localizedContextWrapper_preservesActivityForFindActivity() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val (wrappedContext, localizedConfig) = AppLocaleManager.createLocalizedContextWrapper(
            activityContext = activity,
            tag = "ar"
        )

        assertSame(activity, wrappedContext.findActivity())
        assertEquals("id", localizedConfig.locales[0].language)
        assertFalse(AppLocaleManager.isRtlLocale(localizedConfig.locales[0]))
        assertEquals("id", wrappedContext.resources.configuration.locales[0].language)
    }

    @Test
    fun appLocaleManager_saveReadAndWrapBaseContextAlwaysEnforceIndonesian() {
        AppLocaleManager.saveTagSync(context, "hi")
        assertEquals("id", AppLocaleManager.readSavedTagSync(context))

        val wrappedHi = AppLocaleManager.wrapAttachBaseContext(context)
        assertEquals("id", wrappedHi.resources.configuration.locales[0].language)

        AppLocaleManager.saveTagSync(context, "en")
        assertEquals("id", AppLocaleManager.readSavedTagSync(context))

        AppLocaleManager.saveTagSync(context, "unsupported")
        assertEquals("id", AppLocaleManager.readSavedTagSync(context))
        assertEquals(listOf(AppLanguage.INDONESIAN), AppLocaleManager.selectableLanguages)
        assertFalse(AppLocaleManager.LANGUAGE_PICKER_ENABLED)
    }

    @Test
    fun preferencesRepository_persistsAndSyncAlwaysKeepsIndonesian() = runBlocking {
        repository.setAppLanguageTag("")
        assertEquals("id", repository.appLanguageTag.first())

        repository.setAppLanguageTag("hi")
        assertEquals("id", repository.appLanguageTag.first())

        repository.setAppLanguageTag("in")
        assertEquals("id", repository.appLanguageTag.first())

        val exported = repository.getAllSyncableSettings()
        assertEquals("id", exported["app_language_tag"])

        repository.applySyncableSettings(mapOf("app_language_tag" to "ar"))
        assertEquals("id", repository.appLanguageTag.first())

        repository.applySyncableSettings(mapOf("app_language_tag" to "unsupported-locale"))
        assertEquals("id", repository.appLanguageTag.first())
    }

    @Test
    fun localizedContextWrapper_propagatesLandscapeConfigAndUnwrapsActivityForOrientationControl() {
        val activity = Robolectric.buildActivity(Activity::class.java).create().get()
        val landscapeBase = Configuration(activity.resources.configuration).apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
            screenWidthDp = 844
            screenHeightDp = 390
        }
        val (wrappedContext, localizedConfig) = AppLocaleManager.createLocalizedContextWrapper(
            activityContext = activity,
            tag = "en",
            baseConfig = landscapeBase,
        )

        // Direct `as? Activity` fails on ContextWrapper, while `findActivity()` must always resolve the host Activity.
        assertFalse(wrappedContext is Activity)
        val resolved = wrappedContext.findActivity()
        assertSame(activity, resolved)

        resolved?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, activity.requestedOrientation)
        assertEquals(Configuration.ORIENTATION_LANDSCAPE, localizedConfig.orientation)
        assertEquals(844, localizedConfig.screenWidthDp)
        assertEquals(390, localizedConfig.screenHeightDp)
    }
}
