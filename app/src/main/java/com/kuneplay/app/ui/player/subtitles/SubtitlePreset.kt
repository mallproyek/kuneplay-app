package com.kuneplay.app.ui.player.subtitles

/**
 * Curated 1-tap cinema caption presets combining typography, color, edge legibility,
 * backdrop style, and subtle motion without touching user placement preferences.
 */
enum class SubtitlePreset(
    val id: String,
    val label: String,
    val sizeSp: Int,
    val color: String,
    val fontStyle: CaptionFontStyle,
    val isBold: Boolean,
    val edgeStyle: CaptionEdgeStyle,
    val backgroundStyle: CaptionBackgroundStyle,
    val backgroundOpacityPercent: Int,
    val animationStyle: CaptionAnimationStyle
) {
    DEFAULT(
        id = "default",
        label = "Cinema",
        sizeSp = 18,
        color = "WHITE",
        fontStyle = CaptionFontStyle.SANS,
        isBold = true,
        edgeStyle = CaptionEdgeStyle.DROP_SHADOW,
        backgroundStyle = CaptionBackgroundStyle.NONE,
        backgroundOpacityPercent = 60,
        animationStyle = CaptionAnimationStyle.FADE
    ),
    NETFLIX(
        id = "netflix",
        label = "Netflix",
        sizeSp = 20,
        color = "YELLOW",
        fontStyle = CaptionFontStyle.CONDENSED,
        isBold = true,
        edgeStyle = CaptionEdgeStyle.CRISP_OUTLINE,
        backgroundStyle = CaptionBackgroundStyle.NONE,
        backgroundOpacityPercent = 60,
        animationStyle = CaptionAnimationStyle.FADE
    ),
    APPLE_GLASS(
        id = "apple_glass",
        label = "Apple Glass",
        sizeSp = 18,
        color = "WHITE",
        fontStyle = CaptionFontStyle.SANS,
        isBold = false,
        edgeStyle = CaptionEdgeStyle.DROP_SHADOW,
        backgroundStyle = CaptionBackgroundStyle.GLASS_PILL,
        backgroundOpacityPercent = 58,
        animationStyle = CaptionAnimationStyle.SLIDE_UP
    ),
    ANIME_CRISP(
        id = "anime_crisp",
        label = "Anime Crisp",
        sizeSp = 20,
        color = "WHITE",
        fontStyle = CaptionFontStyle.SANS,
        isBold = true,
        edgeStyle = CaptionEdgeStyle.CRISP_OUTLINE,
        backgroundStyle = CaptionBackgroundStyle.NONE,
        backgroundOpacityPercent = 60,
        animationStyle = CaptionAnimationStyle.FADE
    ),
    HIGH_CONTRAST(
        id = "high_contrast",
        label = "High Contrast",
        sizeSp = 22,
        color = "YELLOW",
        fontStyle = CaptionFontStyle.SANS,
        isBold = true,
        edgeStyle = CaptionEdgeStyle.CRISP_OUTLINE,
        backgroundStyle = CaptionBackgroundStyle.SOLID_BOX,
        backgroundOpacityPercent = 88,
        animationStyle = CaptionAnimationStyle.NONE
    );

    val backgroundEnabled: Boolean
        get() = backgroundStyle != CaptionBackgroundStyle.NONE

    val outline: Boolean
        get() = edgeStyle != CaptionEdgeStyle.NONE

    fun toConfigPreservingPlacement(current: CaptionStyleConfig): CaptionStyleConfig =
        current.copy(
            fontSizeSp = sizeSp,
            color = color,
            fontStyle = fontStyle,
            isBold = isBold,
            edgeStyle = edgeStyle,
            backgroundStyle = backgroundStyle,
            backgroundOpacityPercent = backgroundOpacityPercent,
            animationStyle = animationStyle
        )

    companion object {
        fun matchingPreset(config: CaptionStyleConfig): SubtitlePreset? =
            entries.firstOrNull {
                it.sizeSp == config.safeFontSizeSp &&
                    it.color.equals(config.color, ignoreCase = true) &&
                    it.fontStyle == config.fontStyle &&
                    it.isBold == config.isBold &&
                    it.edgeStyle == config.edgeStyle &&
                    it.backgroundStyle == config.backgroundStyle &&
                    (it.backgroundStyle == CaptionBackgroundStyle.NONE ||
                        it.backgroundOpacityPercent == config.safeBackgroundOpacityPercent) &&
                    it.animationStyle == config.animationStyle
            }

        fun matchingPreset(
            sizeSp: Int,
            color: String,
            backgroundEnabled: Boolean,
            outline: Boolean
        ): SubtitlePreset? = entries.firstOrNull {
            it.sizeSp == sizeSp &&
                it.color.equals(color, ignoreCase = true) &&
                it.backgroundEnabled == backgroundEnabled &&
                it.outline == outline
        }
    }
}
