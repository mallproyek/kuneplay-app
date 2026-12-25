package com.kuneplay.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Subtitle color presets.
 * Note: These are user content customization presets, NOT UI chrome tokens.
 */
object SubtitleColors {
    val White = Color(0xFFFFFFFF)
    val WarmCream = Color(0xFFFFF4D6)
    val Yellow = Color(0xFFFACC15)
    val Cyan = Color(0xFF38BDF8)
    val Green = Color(0xFF4ADE80)
    val Rose = Color(0xFFFFB8CE)

    val allPresets: List<Pair<String, Color>> = listOf(
        "WHITE" to White,
        "WARM_CREAM" to WarmCream,
        "YELLOW" to Yellow,
        "CYAN" to Cyan,
        "GREEN" to Green,
        "ROSE" to Rose
    )

    fun resolve(colorName: String?): Color = when (colorName?.trim()?.uppercase()) {
        "WARM_CREAM", "CREAM" -> WarmCream
        "YELLOW" -> Yellow
        "CYAN" -> Cyan
        "GREEN" -> Green
        "ROSE", "PINK" -> Rose
        else -> White
    }

    fun displayLabel(colorName: String?): String = when (colorName?.trim()?.uppercase()) {
        "WARM_CREAM", "CREAM" -> "Warm Cream"
        "YELLOW" -> "Yellow"
        "CYAN" -> "Cyan"
        "GREEN" -> "Green"
        "ROSE", "PINK" -> "Rose"
        else -> "White"
    }
}
