package com.kuneplay.app.core.util

import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.ContentRegionPreset
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class MultiRegionCatalogTest {

    @Before
    fun setUp() {
        TmdbBridge.clearCachesForTesting()
        TmdbBridge.activeRegionPresets = listOf(ContentRegionPreset.GLOBAL)
    }

    @After
    fun tearDown() {
        TmdbBridge.clearCachesForTesting()
        TmdbBridge.activeRegionPresets = listOf(ContentRegionPreset.GLOBAL)
    }

    @Test
    fun allPresetsHaveUniqueIdsAndValidShortCodes() {
        val entries = ContentRegionPreset.entries
        assertEquals(24, entries.size)
        assertEquals(entries.size, entries.map { it.id }.distinct().size)
        entries.forEach { preset ->
            assertTrue("Blank displayName for ${preset.id}", preset.displayName.isNotBlank())
            assertTrue("Blank cleanName for ${preset.id}", preset.cleanName.isNotBlank())
            assertTrue("Blank subtitle for ${preset.id}", preset.subtitle.isNotBlank())
            val code = ContentRegionPreset.shortCode(preset)
            assertEquals("Expected 2-letter code for ${preset.id}", 2, code.length)
            assertEquals(code.uppercase(), code)
        }
    }

    @Test
    fun parseEncodeAndToggleSelectionEnforceBoundsAndFallback() {
        // Legacy fallback when CSV is absent
        assertEquals(
            listOf(ContentRegionPreset.SOUTH_KOREA),
            ContentRegionPreset.parseList(null, fallbackSingleId = ContentRegionPreset.SOUTH_KOREA.id)
        )

        // Round-trip + dedupe + max cap of 4
        val csv = "kr,jp,fr,de,it,kr,unknown_id"
        val parsed = ContentRegionPreset.parseList(csv)
        assertEquals(
            listOf(
                ContentRegionPreset.SOUTH_KOREA,
                ContentRegionPreset.JAPAN,
                ContentRegionPreset.FRANCE,
                ContentRegionPreset.GERMANY
            ),
            parsed
        )
        assertEquals("kr,jp,fr,de", ContentRegionPreset.encodeList(parsed))

        // Toggle selection enforces min 1 and max 4
        var selection = listOf(ContentRegionPreset.GLOBAL)
        // Cannot remove the only selected preset
        assertEquals(selection, ContentRegionPreset.toggleSelection(selection, ContentRegionPreset.GLOBAL))

        selection = ContentRegionPreset.toggleSelection(selection, ContentRegionPreset.SOUTH_KOREA)
        selection = ContentRegionPreset.toggleSelection(selection, ContentRegionPreset.JAPAN)
        selection = ContentRegionPreset.toggleSelection(selection, ContentRegionPreset.FRANCE)
        assertEquals(4, selection.size)

        // 5th distinct region is ignored while at cap
        val capped = ContentRegionPreset.toggleSelection(selection, ContentRegionPreset.BRAZIL)
        assertEquals(selection, capped)

        // Removing an existing region works cleanly
        val removed = ContentRegionPreset.toggleSelection(selection, ContentRegionPreset.GLOBAL)
        assertEquals(
            listOf(
                ContentRegionPreset.SOUTH_KOREA,
                ContentRegionPreset.JAPAN,
                ContentRegionPreset.FRANCE
            ),
            removed
        )
    }

    @Test
    fun formatSelectionSummaryFormatsSingleDoubleAndMultiCleanly() {
        assertEquals(
            "Global",
            ContentRegionPreset.formatSelectionSummary(listOf(ContentRegionPreset.GLOBAL))
        )
        assertEquals(
            "South Korea · Japan",
            ContentRegionPreset.formatSelectionSummary(
                listOf(ContentRegionPreset.SOUTH_KOREA, ContentRegionPreset.JAPAN)
            )
        )
        assertEquals(
            "South Korea + 2",
            ContentRegionPreset.formatSelectionSummary(
                listOf(
                    ContentRegionPreset.SOUTH_KOREA,
                    ContentRegionPreset.JAPAN,
                    ContentRegionPreset.FRANCE
                )
            )
        )
    }

    @Test
    fun mergeMultiRegionCatalogRowsInterleavesDeduplicatesAndBoundsCounts() {
        fun makeRows(regionTag: String, rowCount: Int, itemsPerRow: Int): List<CatalogRow> {
            return (1..rowCount).map { r ->
                val title = if (r == 2) "Shared Spotlight" else "$regionTag Row $r"
                val items = (1..itemsPerRow).map { i ->
                    // Deliberately duplicate item #1 inside the same row
                    val itemId = if (i == 2) "${regionTag}_${r}_1" else "${regionTag}_${r}_$i"
                    MediaItem(
                        id = itemId,
                        title = "$regionTag Title $r-$i",
                        url = "https://tmdb/$itemId",
                        posterUrl = "https://img/$itemId.jpg",
                        type = MediaType.MOVIE
                    )
                }
                CatalogRow(title = title, items = items)
            }
        }

        val regionLists = listOf(
            makeRows("KR", rowCount = 16, itemsPerRow = 28),
            makeRows("JP", rowCount = 16, itemsPerRow = 28),
            makeRows("FR", rowCount = 16, itemsPerRow = 28),
            makeRows("BR", rowCount = 16, itemsPerRow = 28)
        )

        val merged = TmdbBridge.mergeMultiRegionCatalogRows(regionLists)

        // Strictly bounded: never grows past MAX_MULTI_REGION_ROWS even with 4 regions x 16 rows
        assertEquals(TmdbBridge.MAX_MULTI_REGION_ROWS, merged.size)

        // Round-robin interleaving: top row from each of the 4 regions appears first
        assertEquals(listOf("KR Row 1", "JP Row 1", "FR Row 1", "BR Row 1"), merged.take(4).map { it.title })

        // Shared row title appears only once across regions
        assertEquals(1, merged.count { it.title == "Shared Spotlight" })

        // Every row has unique items and is strictly capped at MAX_MULTI_REGION_ITEMS_PER_ROW
        merged.forEach { row ->
            assertTrue("Row ${row.title} exceeded item cap", row.items.size <= TmdbBridge.MAX_MULTI_REGION_ITEMS_PER_ROW)
            assertEquals("Duplicate items found in ${row.title}", row.items.size, row.items.map { it.id }.distinct().size)
        }
    }

    @Test
    fun mergeMultiRegionTopTenInterleavesDeduplicatesAndCapsAtTen() {
        fun makeTopTen(prefix: String, sharedFirstId: String? = null): List<MediaItem> {
            return (1..10).map { idx ->
                val id = if (idx == 1 && sharedFirstId != null) sharedFirstId else "${prefix}_$idx"
                MediaItem(id = id, title = "Title $id", url = "https://tmdb/$id", posterUrl = "https://img/$id.jpg", type = MediaType.MOVIE)
            }
        }

        val merged = TmdbBridge.mergeMultiRegionTopTen(
            listOf(
                makeTopTen("kr", sharedFirstId = "shared_1"),
                makeTopTen("jp", sharedFirstId = "shared_1"),
                makeTopTen("es"),
                makeTopTen("fr")
            )
        )

        assertEquals(10, merged.size)
        assertEquals(10, merged.map { it.id }.distinct().size)
        // Rank 1 items interleaved with shared_1 deduplicated
        assertEquals(listOf("shared_1", "es_1", "fr_1", "kr_2"), merged.take(4).map { it.id })
    }

    @Test
    fun fetchHomeCatalogForRegionsUsesStaticCdnAndBoundsMergedFeed() = runBlocking {
        val requestedUrls = CopyOnWriteArrayList<String>()
        TmdbBridge.configureStaticCatalog("https://cdn.euthopiar.test/catalogs")

        fun buildStaticBundleJson(prefix: String): String {
            val rowsJson = (1..10).joinToString(",") { r ->
                val itemsJson = (1..5).joinToString(",") { i ->
                    """{"id":"${prefix}_${r}_$i","title":"$prefix $r-$i","url":"https://tmdb/${prefix}_${r}_$i","posterUrl":"https://img/$prefix.jpg","type":"MOVIE"}"""
                }
                """{"title":"$prefix Row $r","items":[$itemsJson]}"""
            }
            return """{"generatedAtMs":${System.currentTimeMillis()},"rows":[$rowsJson],"soapIds":[]}"""
        }

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                requestedUrls.add(url)
                val body = when {
                    url.endsWith("/home_kr.json") -> buildStaticBundleJson("Korea")
                    url.endsWith("/home_jp.json") -> buildStaticBundleJson("Japan")
                    url.endsWith("/home_fr.json") -> buildStaticBundleJson("France")
                    else -> """{"generatedAtMs":0,"rows":[],"soapIds":[]}"""
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val rows = TmdbBridge.fetchHomeCatalogForRegions(
            client = mockClient,
            presets = listOf(
                ContentRegionPreset.SOUTH_KOREA,
                ContentRegionPreset.JAPAN,
                ContentRegionPreset.FRANCE
            ),
            apiKey = ""
        )

        assertEquals(TmdbBridge.MAX_MULTI_REGION_ROWS, rows.size)
        assertEquals(listOf("Korea Row 1", "Japan Row 1", "France Row 1"), rows.take(3).map { it.title })
        assertTrue(requestedUrls.all { it.startsWith("https://cdn.euthopiar.test/catalogs/") })
        assertFalse(requestedUrls.any { it.contains("euthopiar-vault") })
    }
}
