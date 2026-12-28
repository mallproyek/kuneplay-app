package com.kuneplay.app.core.scraper

import com.kuneplay.app.core.model.CatalogRow
import com.kuneplay.app.core.model.MediaDetail
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.StreamResult
import com.kuneplay.app.core.model.UniversalPlugin
import com.kuneplay.app.core.registry.PluginRegistry

/**
 * Provider native Kotlin untuk sumber Indonesia:
 * - Otakudesu (anime)
 * - Samehadaku (anime)
 * - Anichin (donghua)
 * - LK21 + Nontondrama (film Indonesia/luar & drama Asia/Barat)
 */
class AnimestreamProvider(
    override val name: String,
    override val mainUrl: String,
    override val supportedTypes: Set<MediaType>,
    private val defaultType: MediaType = MediaType.ANIME
) : UniversalPlugin {
    private val scraper = AnimestreamScraper(
        providerName = name,
        baseUrl = mainUrl,
        defaultType = defaultType
    )

    override suspend fun getHomeCatalog(): List<CatalogRow> = scraper.getHomeCatalog()

    override suspend fun search(query: String): List<MediaItem> =
        scraper.search(query).map { it.copy(provider = name) }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
        scraper.getDetails(mediaItem)

    override suspend fun getStreamLinks(episodeData: String): StreamResult =
        scraper.getStreams(episodeData)
}

class Lk21Provider : UniversalPlugin {
    private val scraper = Lk21Scraper()

    override val name: String = "LK21"
    override val mainUrl: String = Lk21Scraper.LK_BASE
    override val supportedTypes: Set<MediaType> = setOf(MediaType.MOVIE, MediaType.TV_SERIES)

    override suspend fun getHomeCatalog(): List<CatalogRow> = scraper.getHomeCatalog()

    override suspend fun search(query: String): List<MediaItem> =
        scraper.search(query).map { it.copy(provider = name) }

    override suspend fun getDetails(mediaItem: MediaItem): MediaDetail =
        scraper.getDetails(mediaItem)

    override suspend fun getStreamLinks(episodeData: String): StreamResult =
        scraper.getStreams(episodeData)
}

object NativeScrapers {
    fun createAll(): List<UniversalPlugin> = listOf(
        AnimestreamProvider(
            name = "Otakudesu",
            mainUrl = "https://otakudesu.li",
            supportedTypes = setOf(MediaType.ANIME),
            defaultType = MediaType.ANIME
        ),
        AnimestreamProvider(
            name = "Samehadaku",
            mainUrl = "https://samehadaku.li",
            supportedTypes = setOf(MediaType.ANIME),
            defaultType = MediaType.ANIME
        ),
        AnimestreamProvider(
            name = "Anichin",
            mainUrl = "https://anichin.moe",
            supportedTypes = setOf(MediaType.ANIME, MediaType.TV_SERIES),
            defaultType = MediaType.ANIME
        ),
        Lk21Provider()
    )

    fun registerAll(registry: PluginRegistry = PluginRegistry.Default) {
        createAll().forEach { registry.registerPlugin(it) }
    }
}
