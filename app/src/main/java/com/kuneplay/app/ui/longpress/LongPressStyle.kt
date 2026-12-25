package com.kuneplay.app.ui.longpress

/**
 * Curated visual and interactive styles for the media item long-press preview.
 */
enum class LongPressSheetStyle(
    val id: String,
    val displayName: String,
    val description: String
) {
    GLASS_MENU(
        id = "glass_menu",
        displayName = "Glass menu",
        description = "Floating cinema poster fly-out with optical glass context menu"
    ),
    TRAILER_CARD(
        id = "trailer_card",
        displayName = "Trailer card",
        description = "Inline 16:9 trailer preview sheet with quick actions"
    );

    companion object {
        fun fromId(id: String?): LongPressSheetStyle = when (id) {
            TRAILER_CARD.id -> TRAILER_CARD
            else -> GLASS_MENU
        }
    }
}
