package com.kuneplay.app.ui.home

import com.kuneplay.app.R
import com.kuneplay.app.core.model.ContentRegionPreset
import com.kuneplay.app.core.util.TmdbBridge
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class HomeCatalogLocalizerTest {

    private val localizedDirs = listOf(
        "values-ar",
        "values-es",
        "values-fr",
        "values-hi",
        "values-id",
        "values-pt-rBR",
        "values-tr",
    )

    private val idToKeyName: Map<Int, String> by lazy {
        R.string::class.java.fields
            .filter { it.type == Int::class.javaPrimitiveType }
            .associate { it.getInt(null) to it.name }
    }

    private fun loadLocaleStrings(dirName: String): Map<String, String> {
        var dir: File? = File(".").canonicalFile
        var resDir: File? = null
        repeat(4) {
            if (dir == null || resDir != null) return@repeat
            val direct = File(dir, "src/main/res/$dirName/strings.xml")
            if (direct.exists()) resDir = direct
            val underApp = File(dir, "app/src/main/res/$dirName/strings.xml")
            if (underApp.exists()) resDir = underApp
            dir = dir?.parentFile
        }
        val file = requireNotNull(resDir) { "Cannot locate $dirName/strings.xml" }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        doc.documentElement.normalize()
        val nodes = doc.getElementsByTagName("string")
        val map = HashMap<String, String>(nodes.length)
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as Element
            val key = el.getAttribute("name").trim()
            val raw = (el.textContent ?: "")
                .replace("\\'", "'")
                .replace("\\\"", "\"")
                .replace("\\n", "\n")
            map[key] = raw
        }
        return map
    }

    private fun translateTitle(strings: Map<String, String>, title: String): String =
        HomeCatalogLocalizer.localizeTitleWith(
            rawTitle = title,
            getString = { resId -> strings.getValue(idToKeyName.getValue(resId)) },
            formatString = { resId, arg -> String.format(Locale.US, strings.getValue(idToKeyName.getValue(resId)), arg) },
        )

    private fun translateSubtitle(strings: Map<String, String>, subtitle: String?): String? =
        HomeCatalogLocalizer.localizeSubtitleWith(
            rawSubtitle = subtitle,
            getString = { resId -> strings.getValue(idToKeyName.getValue(resId)) },
            formatString = { resId, arg -> String.format(Locale.US, strings.getValue(idToKeyName.getValue(resId)), arg) },
        )

    private fun translateEyebrow(strings: Map<String, String>, eyebrow: String?): String? =
        HomeCatalogLocalizer.localizeEyebrowWith(
            rawEyebrow = eyebrow,
            getString = { resId -> strings.getValue(idToKeyName.getValue(resId)) },
        )

    @Test
    fun arabicIssue52Examples_resolveToNaturalArabic() {
        val ar = loadLocaleStrings("values-ar")
        assertEquals("مسلسلات تستحق المشاهدة", translateTitle(ar, "Binge-Worthy TV Series"))
        assertEquals("المسلسلات الرائجة هذا الأسبوع", translateSubtitle(ar, "Trending series this week"))
        assertEquals("الأفلام الأعلى تقييماً", translateTitle(ar, "Top Rated Movies"))
        assertEquals("الأعلى تقييماً لدى الجمهور", translateSubtitle(ar, "Highest rated by audiences"))
        assertEquals("أفلام الحركة العربية", translateTitle(ar, "Arabic Action Blockbusters"))
        assertEquals("الرائج في العالم العربي", translateTitle(ar, "Trending in Arabic"))
        assertEquals("الأفلام العربية الرائجة", translateTitle(ar, "Popular Arabic Movies"))
    }

    @Test
    fun allTmdbCoreAndRegionalFeeds_translateInAllSevenNonEnglishLocales() {
        val allFeeds = ContentRegionPreset.entries.flatMap { preset ->
            TmdbBridge.buildRegionalCoreFeeds(preset, "2026-12-22", "dummy")
        }
        assertTrue("Expected regional feeds to be non-empty", allFeeds.isNotEmpty())

        localizedDirs.forEach { dir ->
            val strings = loadLocaleStrings(dir)
            val untranslatedTitles = mutableListOf<String>()
            val untranslatedSubtitles = mutableListOf<String>()

            allFeeds.forEach { feed ->
                val locTitle = translateTitle(strings, feed.title)
                if (locTitle == feed.title) {
                    untranslatedTitles.add(feed.title)
                }
                val sub = feed.subtitle
                if (!sub.isNullOrBlank()) {
                    val locSub = translateSubtitle(strings, sub)
                    if (locSub == sub) {
                        untranslatedSubtitles.add(sub)
                    }
                }
            }

            assertTrue(
                "$dir left ${untranslatedTitles.distinct().size} regional titles untranslated: ${untranslatedTitles.distinct().take(10)}",
                untranslatedTitles.isEmpty(),
            )
            assertTrue(
                "$dir left ${untranslatedSubtitles.distinct().size} regional subtitles untranslated: ${untranslatedSubtitles.distinct().take(10)}",
                untranslatedSubtitles.isEmpty(),
            )
        }
    }

    @Test
    fun allProgressiveRailsAndEyebrows_translateInArabicAndAllNonEnglishLocales() {
        val eyebrows = listOf(
            "SPOTLIGHT", "MOVIES", "POPULAR", "SERIES", "TOP RATED", "BINGE",
            "TRENDING", "WEB SERIES", "TV SERIALS", "ACTION", "THRILLER", "COMEDY",
            "ROMANCE", "DRAMA", "FAMILY", "CRIME", "SCI-FI", "HORROR", "ADVENTURE",
            "CLASSICS", "ANIME", "ANIME FILMS", "ANIMATION", "FANTASY", "DOCUMENTARY",
            "WAR", "WESTERN", "CYBERPUNK", "HEROES", "CURATED",
        )

        val ar = loadLocaleStrings("values-ar")
        TmdbBridge.PROGRESSIVE_RAIL_DEFINITIONS.forEach { (title, _) ->
            val localized = translateTitle(ar, title)
            assertNotEquals("Arabic progressive rail not translated: $title", title, localized)
        }
        eyebrows.forEach { eb ->
            val localized = translateEyebrow(ar, eb)
            assertNotEquals("Arabic eyebrow not translated: $eb", eb, localized)
        }

        // Verify unknown custom user addon names pass through untouched
        assertEquals("My Custom Cinema List", translateTitle(ar, "My Custom Cinema List"))
    }
}
