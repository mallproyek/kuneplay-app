package com.kuneplay.app.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ContentRegionPreset(
    val id: String,
    val countryGroup: String,
    val displayName: String,
    val subtitle: String,
    val regionCode: String?,
    val originCountry: String?,
    val originalLanguages: String?,
    val cleanName: String = displayName.replace(Regex("\\s*\\([^)]*\\)"), "").trim()
) {
    GLOBAL("global", "Global", "Global (Default)", "Worldwide trending movies & series", null, null, null, "Global"),
    INDIA_ALL("india_all", "India", "Pan-India (All)", "Hindi, Telugu, Tamil, Malayalam, Kannada & regional hits", "IN", "IN", "hi|te|ta|ml|kn|bn|mr|pa", "Pan-India"),
    SOUTH_INDIA_ALL("south_india_all", "India (South)", "South India (All)", "Telugu, Tamil, Malayalam & Kannada cinema & series", "IN", "IN", "te|ta|ml|kn", "South India"),
    SOUTH_INDIA_TELUGU("south_india_te", "India (South)", "Telugu (Tollywood)", "Telugu blockbusters, theatrical releases & web series", "IN", "IN", "te", "Telugu"),
    SOUTH_INDIA_TAMIL("south_india_ta", "India (South)", "Tamil (Kollywood)", "Tamil cinema, theatrical releases & web series", "IN", "IN", "ta", "Tamil"),
    SOUTH_INDIA_MALAYALAM("south_india_ml", "India (South)", "Malayalam (Mollywood)", "Critically acclaimed Malayalam cinema & series", "IN", "IN", "ml", "Malayalam"),
    SOUTH_INDIA_KANNADA("south_india_kn", "India (South)", "Kannada (Sandalwood)", "Kannada blockbusters, theatrical releases & series", "IN", "IN", "kn", "Kannada"),
    NORTH_INDIA_HINDI("north_india_hi", "India (North)", "North India (Hindi / Punjabi)", "Bollywood, Hindi & Punjabi movies and series", "IN", "IN", "hi|pa", "North India"),
    UNITED_STATES("us", "Americas", "United States", "Hollywood & US network releases", "US", "US", "en", "United States"),
    UNITED_KINGDOM("gb", "Europe", "United Kingdom", "British cinema & television", "GB", "GB", "en", "United Kingdom"),
    SOUTH_KOREA("kr", "Asia", "South Korea", "K-Dramas & Korean cinema", "KR", "KR", "ko", "South Korea"),
    JAPAN("jp", "Asia", "Japan", "Japanese cinema, anime & live-action", "JP", "JP", "ja", "Japan"),
    SPANISH_LATAM("es_latam", "Americas", "Latin America (Spanish)", "Mexican, Colombian & Latin American films & series", "MX", "MX", "es", "Latin America"),
    BRAZIL("br", "Americas", "Brazil", "Brazilian cinema, thrillers & originals", "BR", "BR", "pt", "Brazil"),
    SPAIN("es", "Europe", "Spain", "Spanish cinema & acclaimed drama series", "ES", "ES", "es", "Spain"),
    FRANCE("fr", "Europe", "France", "French cinema, thrillers & arthouse", "FR", "FR", "fr", "France"),
    GERMANY("de", "Europe", "Germany", "German cinema & prestige television", "DE", "DE", "de", "Germany"),
    ITALY("it", "Europe", "Italy", "Italian cinema & crime drama", "IT", "IT", "it", "Italy"),
    NORDIC("nordic", "Europe", "Nordic (Scandinavia)", "Swedish, Norwegian, Danish & Finnish cinema", "SE", "SE", "sv|no|da|fi", "Nordic"),
    TURKEY("tr", "Europe", "Turkey", "Turkish cinema & drama series", "TR", "TR", "tr", "Turkey"),
    ARABIC_MENA("ar", "Middle East & Africa", "Arabic & Middle East", "Egyptian, Levantine & Gulf films & series", "EG", "EG", "ar", "Arabic"),
    CHINESE("zh", "Asia", "Chinese Cinema", "Mandarin, Cantonese & Hong Kong films & series", "CN", "CN", "zh|cn", "Chinese"),
    THAILAND("th", "Asia", "Thailand", "Thai cinema, horror & drama series", "TH", "TH", "th", "Thailand"),
    INDONESIA("id", "Asia", "Indonesia", "Indonesian action, horror & regional hits", "ID", "ID", "id", "Indonesia");

    val isIndianRegion: Boolean get() = regionCode == "IN" || countryGroup.startsWith("India")

    companion object {
        const val MAX_SELECTED_REGIONS: Int = 4

        fun fromId(id: String?): ContentRegionPreset = entries.firstOrNull { it.id == id } ?: GLOBAL

        fun parseList(rawCsv: String?, fallbackSingleId: String? = null): List<ContentRegionPreset> {
            val parsed = rawCsv
                ?.split(",")
                ?.mapNotNull { token ->
                    val trimmed = token.trim()
                    if (trimmed.isEmpty()) null else entries.firstOrNull { it.id == trimmed }
                }
                ?.distinct()
                ?.take(MAX_SELECTED_REGIONS)
                .orEmpty()
            return if (parsed.isNotEmpty()) parsed else listOf(fromId(fallbackSingleId))
        }

        fun encodeList(presets: List<ContentRegionPreset>): String {
            val normalized = presets.distinct().take(MAX_SELECTED_REGIONS).ifEmpty { listOf(GLOBAL) }
            return normalized.joinToString(",") { it.id }
        }

        fun formatSelectionSummary(presets: List<ContentRegionPreset>): String {
            val normalized = presets.distinct().ifEmpty { listOf(GLOBAL) }
            return when (normalized.size) {
                1 -> normalized.first().cleanName
                2 -> "${normalized[0].cleanName} · ${normalized[1].cleanName}"
                else -> "${normalized[0].cleanName} + ${normalized.size - 1}"
            }
        }

        fun toggleSelection(
            current: List<ContentRegionPreset>,
            preset: ContentRegionPreset
        ): List<ContentRegionPreset> {
            val normalized = current.distinct().take(MAX_SELECTED_REGIONS).ifEmpty { listOf(GLOBAL) }
            return when {
                preset in normalized -> {
                    if (normalized.size <= 1) normalized else normalized.filterNot { it == preset }
                }
                normalized.size >= MAX_SELECTED_REGIONS -> normalized
                else -> normalized + preset
            }
        }

        fun shortCode(preset: ContentRegionPreset): String = when (preset) {
            GLOBAL -> "GL"
            INDIA_ALL -> "IN"
            SOUTH_INDIA_ALL -> "IN"
            SOUTH_INDIA_TELUGU -> "TE"
            SOUTH_INDIA_TAMIL -> "TA"
            SOUTH_INDIA_MALAYALAM -> "ML"
            SOUTH_INDIA_KANNADA -> "KN"
            NORTH_INDIA_HINDI -> "HI"
            UNITED_STATES -> "US"
            UNITED_KINGDOM -> "UK"
            SOUTH_KOREA -> "KR"
            JAPAN -> "JP"
            SPANISH_LATAM -> "LA"
            BRAZIL -> "BR"
            SPAIN -> "ES"
            FRANCE -> "FR"
            GERMANY -> "DE"
            ITALY -> "IT"
            NORDIC -> "NO"
            TURKEY -> "TR"
            ARABIC_MENA -> "AR"
            CHINESE -> "ZH"
            THAILAND -> "TH"
            INDONESIA -> "ID"
        }
    }
}
