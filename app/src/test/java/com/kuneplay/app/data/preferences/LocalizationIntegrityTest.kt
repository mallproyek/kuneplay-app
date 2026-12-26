package com.kuneplay.app.data.preferences

import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class LocalizationIntegrityTest {

    private data class ParsedStringResource(
        val key: String,
        val value: String,
        val translatable: Boolean,
    )

    private val localizedDirectories = listOf(
        "values-hi",
        "values-es",
        "values-pt-rBR",
        "values-ar",
        "values-fr",
        "values-id",
        "values-tr",
    )

    private val formatTokenRegex = Regex("""%%|%[0-9]+\$[sd]""")

    private val brandOrTechExactTokens = setOf(
        "kuneplay",
        "euthopiar",
        "amoled",
        "4k",
        "1080p",
        "720p",
        "auto",
        "wi-fi",
        "pin",
        "dns",
        "trakt",
        "simkl",
        "google",
        "sakura",
        "hdr",
        "p2p",
        "tv",
        "imdb",
        "rt",
        "vlc",
        "mpv",
        "gemini",
        "google ai studio",
        "real-debrid",
        "alldebrid",
        "torbox",
        "tmdb",
        "16:9",
    )

    @Test
    fun allLocalizedStringsFiles_parseAsValidXmlWithZeroDuplicateKeys() {
        val resDir = resolveResDir()
        parseStringsFile(File(resDir, "values/strings.xml"))
        localizedDirectories.forEach { dir ->
            val file = File(resDir, "$dir/strings.xml")
            assertTrue("Missing translation file: ${file.path}", file.exists())
            parseStringsFile(file)
        }
    }

    @Test
    fun allLocalizedStringsFiles_cover100PercentOfTranslatableKeysWithNonBlankText() {
        val resDir = resolveResDir()
        val defaultEntries = parseStringsFile(File(resDir, "values/strings.xml"))
        val expectedTranslatableKeys = defaultEntries
            .filter { it.translatable }
            .map { it.key }
            .toSet()

        assertTrue("Expected translatable keys to be non-empty", expectedTranslatableKeys.isNotEmpty())

        localizedDirectories.forEach { dir ->
            val localizedEntries = parseStringsFile(File(resDir, "$dir/strings.xml"))
            val localizedMap = localizedEntries.associateBy { it.key }

            val missingKeys = expectedTranslatableKeys - localizedMap.keys
            val extraOrOrphanKeys = localizedMap.keys - expectedTranslatableKeys
            val blankKeys = localizedEntries
                .filter { it.value.trim().isEmpty() }
                .map { it.key }

            assertTrue(
                "$dir is missing ${missingKeys.size} keys: ${missingKeys.take(10)}",
                missingKeys.isEmpty(),
            )
            assertTrue(
                "$dir contains ${extraOrOrphanKeys.size} extra/orphan keys: ${extraOrOrphanKeys.take(10)}",
                extraOrOrphanKeys.isEmpty(),
            )
            assertTrue(
                "$dir contains blank values for keys: ${blankKeys.take(10)}",
                blankKeys.isEmpty(),
            )
            assertEquals(
                "$dir translatable key count mismatch",
                expectedTranslatableKeys.size,
                localizedMap.size,
            )
        }
    }

    @Test
    fun allLocalizedStringsFiles_preserveExactFormatSpecifierParity() {
        val resDir = resolveResDir()
        val defaultMap = parseStringsFile(File(resDir, "values/strings.xml"))
            .filter { it.translatable }
            .associateBy { it.key }

        localizedDirectories.forEach { dir ->
            val localizedMap = parseStringsFile(File(resDir, "$dir/strings.xml")).associateBy { it.key }
            defaultMap.forEach { (key, defaultEntry) ->
                val localizedEntry = localizedMap.getValue(key)
                val expectedTokens = extractFormatSpecifiers(defaultEntry.value)
                val actualTokens = extractFormatSpecifiers(localizedEntry.value)

                assertEquals(
                    "Format specifier mismatch in $dir for key '$key': default='${defaultEntry.value}' vs localized='${localizedEntry.value}'",
                    expectedTokens,
                    actualTokens,
                )

                val strayPercentRemaining = formatTokenRegex.replace(localizedEntry.value, "")
                assertTrue(
                    "Unescaped '%' found in $dir for key '$key': '${localizedEntry.value}'",
                    !strayPercentRemaining.contains('%'),
                )

                if (expectedTokens.isNotEmpty()) {
                    verifyStringFormatDoesNotThrow(dir, key, localizedEntry.value, expectedTokens)
                }
            }
        }
    }

    @Test
    fun allLocalizedStringsFiles_containGenuineNativeTranslations() {
        val resDir = resolveResDir()
        val defaultMap = parseStringsFile(File(resDir, "values/strings.xml"))
            .filter { it.translatable }
            .associateBy { it.key }

        localizedDirectories.forEach { dir ->
            val localizedMap = parseStringsFile(File(resDir, "$dir/strings.xml")).associateBy { it.key }
            var evaluatedCount = 0
            var translatedCount = 0

            defaultMap.forEach { (key, defaultEntry) ->
                if (isExcludedFromNativeCheck(defaultEntry.value)) return@forEach
                evaluatedCount++
                val localizedValue = localizedMap.getValue(key).value
                if (normalizeForComparison(localizedValue) != normalizeForComparison(defaultEntry.value)) {
                    translatedCount++
                }
            }

            assertTrue("No eligible strings evaluated in $dir", evaluatedCount > 0)
            val ratio = translatedCount.toDouble() / evaluatedCount.toDouble()
            val percent = ratio * 100.0
            println(
                String.format(
                    Locale.US,
                    "Localization check %s: total=%d, evaluated=%d, nativeTranslated=%d (%.2f%%)",
                    dir,
                    localizedMap.size,
                    evaluatedCount,
                    translatedCount,
                    percent,
                ),
            )
            assertTrue(
                "$dir native translation ratio too low: ${String.format(Locale.US, "%.2f%%", percent)} ($translatedCount/$evaluatedCount)",
                ratio >= 0.85,
            )
        }
    }

    @Test
    fun localesConfigXml_listsEveryNonSystemAppLanguageTag() {
        val resDir = resolveResDir()
        val configFile = File(resDir, "xml/locales_config.xml")
        assertTrue("Missing locales_config.xml at ${configFile.path}", configFile.exists())

        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(configFile)
        doc.documentElement.normalize()

        val localeNodes = doc.getElementsByTagName("locale")
        val xmlTags = mutableListOf<String>()
        for (i in 0 until localeNodes.length) {
            val el = localeNodes.item(i) as Element
            val attr = el.getAttribute("android:name").trim()
            assertTrue("Blank android:name on <locale> at index $i", attr.isNotEmpty())
            xmlTags.add(attr)
        }

        val expectedTags = if (AppLocaleManager.LANGUAGE_PICKER_ENABLED) {
            AppLanguage.entries
                .filter { it != AppLanguage.SYSTEM }
                .map { it.tag }
        } else {
            AppLocaleManager.selectableLanguages.map { it.tag }
        }

        assertEquals(
            "Duplicate tags in locales_config.xml",
            xmlTags.size,
            xmlTags.toSet().size,
        )
        assertEquals(
            "locales_config.xml tags must match active AppLocaleManager languages",
            expectedTags.toSet(),
            xmlTags.toSet(),
        )
    }

    private fun resolveResDir(): File {
        var dir: File? = File(".").canonicalFile
        repeat(4) {
            if (dir == null) return@repeat
            val direct = File(dir, "src/main/res")
            if (File(direct, "values/strings.xml").exists()) return direct
            val underApp = File(dir, "app/src/main/res")
            if (File(underApp, "values/strings.xml").exists()) return underApp
            dir = dir?.parentFile
        }
        error("Could not locate app/src/main/res from working directory ${File(".").canonicalPath}")
    }

    private fun parseStringsFile(file: File): List<ParsedStringResource> {
        val doc = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(file)
        doc.documentElement.normalize()

        val nodes = doc.getElementsByTagName("string")
        val seenKeys = HashSet<String>(nodes.length)
        val entries = ArrayList<ParsedStringResource>(nodes.length)

        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as Element
            val key = element.getAttribute("name").trim()
            assertTrue("Blank string key in ${file.path} at index $i", key.isNotEmpty())
            assertTrue("Duplicate string key '$key' in ${file.path}", seenKeys.add(key))
            val translatableAttr = element.getAttribute("translatable").trim()
            val translatable = !translatableAttr.equals("false", ignoreCase = true)
            entries.add(
                ParsedStringResource(
                    key = key,
                    value = element.textContent ?: "",
                    translatable = translatable,
                ),
            )
        }
        return entries
    }

    private fun extractFormatSpecifiers(raw: String): List<String> =
        formatTokenRegex.findAll(raw)
            .map { it.value }
            .sorted()
            .toList()

    private fun verifyStringFormatDoesNotThrow(
        dir: String,
        key: String,
        raw: String,
        tokens: List<String>,
    ) {
        val positionalMax = tokens
            .filter { it != "%%" }
            .maxOfOrNull { token -> token.substringAfter('%').substringBefore('$').toInt() }
            ?: 0
        if (positionalMax == 0) {
            String.format(Locale.US, raw)
            return
        }
        val args = Array<Any>(positionalMax) { idx ->
            val posPrefix = "%${idx + 1}\$"
            val matchingToken = tokens.firstOrNull { it.startsWith(posPrefix) }
            if (matchingToken?.endsWith("d") == true) 42 else "Sample"
        }
        try {
            String.format(Locale.US, raw, *args)
        } catch (t: Throwable) {
            throw AssertionError(
                "String.format failed for $dir key '$key' ('$raw'): ${t.message}",
                t,
            )
        }
    }

    private fun isExcludedFromNativeCheck(raw: String): Boolean {
        val normalized = normalizeForComparison(raw)
        if (normalized.length <= 3) return true
        if (normalized.lowercase(Locale.US) in brandOrTechExactTokens) return true

        val stripped = formatTokenRegex.replace(normalized, "")
            .replace(Regex("""[0-9\s·/:–\-"'().!?]+"""), "")
            .lowercase(Locale.US)
        if (stripped.length <= 3) return true
        if (stripped in brandOrTechExactTokens) return true

        // Short format badges such as "IMDb %1$s", "RT %1$s", "Resume S%1$d E%2$d"
        val nonTokenWords = formatTokenRegex.replace(normalized, " ")
            .split(Regex("""[\s·/:–\-()]+"""))
            .filter { it.isNotBlank() }
        if (nonTokenWords.isNotEmpty() && nonTokenWords.all { word ->
                val lower = word.lowercase(Locale.US)
                lower.length <= 2 || lower in brandOrTechExactTokens
            }
        ) {
            return true
        }
        return false
    }

    private fun normalizeForComparison(raw: String): String =
        raw.replace("\\'", "'")
            .replace("\\\"", "\"")
            .replace("\\n", "\n")
            .trim()
}
