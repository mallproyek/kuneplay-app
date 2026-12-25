package com.kuneplay.app.ui.player.subtitles

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign

@Immutable
enum class CaptionFontStyle(val id: String, val label: String, val shortLabel: String) {
    SANS("sans", "Clean Sans", "Sans"),
    SERIF("serif", "Cinema Serif", "Serif"),
    CONDENSED("condensed", "Condensed", "Cond."),
    MONO("mono", "Typewriter", "Mono");

    companion object {
        fun fromId(id: String?): CaptionFontStyle =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: SANS
    }
}

@Immutable
enum class CaptionEdgeStyle(val id: String, val label: String, val shortLabel: String) {
    NONE("none", "None", "None"),
    DROP_SHADOW("drop_shadow", "Soft Shadow", "Shadow"),
    CRISP_OUTLINE("crisp_outline", "Crisp Outline", "Outline"),
    SOFT_GLOW("soft_glow", "Soft Glow", "Glow");

    companion object {
        fun fromId(id: String?): CaptionEdgeStyle =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: DROP_SHADOW
    }
}

@Immutable
enum class CaptionBackgroundStyle(val id: String, val label: String, val shortLabel: String) {
    NONE("none", "Transparent", "None"),
    SOFT_PILL("soft_pill", "Dark Pill", "Pill"),
    GLASS_PILL("glass_pill", "Glass Pill", "Glass"),
    SOLID_BOX("solid_box", "Solid Box", "Box");

    companion object {
        fun fromId(id: String?): CaptionBackgroundStyle =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: NONE
    }
}

@Immutable
enum class CaptionAnimationStyle(val id: String, val label: String, val shortLabel: String) {
    NONE("none", "Off", "Off"),
    FADE("fade", "Soft Fade", "Fade"),
    SLIDE_UP("slide_up", "Slide Up", "Slide"),
    SCALE_POP("scale_pop", "Soft Pop", "Pop"),
    OPTICAL_FOCUS("optical_focus", "Cinema Focus", "Focus"),
    SMOOTH_WIPE("smooth_wipe", "Smooth Wipe", "Wipe");

    companion object {
        fun fromId(id: String?): CaptionAnimationStyle =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: FADE
    }
}

@Immutable
enum class CaptionVerticalPosition(val id: String, val label: String, val shortLabel: String) {
    BOTTOM("bottom", "Bottom", "Bottom"),
    LOWER_THIRD("lower_third", "Lower Third", "Lower"),
    TOP("top", "Top", "Top");

    companion object {
        fun fromId(id: String?): CaptionVerticalPosition =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: BOTTOM
    }
}

@Immutable
enum class CaptionHorizontalAlign(val id: String, val label: String) {
    START("start", "Left"),
    CENTER("center", "Center"),
    END("end", "Right");

    fun toTextAlign(): TextAlign = when (this) {
        START -> TextAlign.Start
        CENTER -> TextAlign.Center
        END -> TextAlign.End
    }

    companion object {
        fun fromId(id: String?): CaptionHorizontalAlign =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: CENTER
    }
}

@Immutable
data class CaptionStyleConfig(
    val fontSizeSp: Int = 18,
    val color: String = "WHITE",
    val fontStyle: CaptionFontStyle = CaptionFontStyle.SANS,
    val isBold: Boolean = true,
    val edgeStyle: CaptionEdgeStyle = CaptionEdgeStyle.DROP_SHADOW,
    val backgroundStyle: CaptionBackgroundStyle = CaptionBackgroundStyle.NONE,
    val backgroundOpacityPercent: Int = 60,
    val animationStyle: CaptionAnimationStyle = CaptionAnimationStyle.FADE,
    val verticalPosition: CaptionVerticalPosition = CaptionVerticalPosition.BOTTOM,
    val horizontalAlign: CaptionHorizontalAlign = CaptionHorizontalAlign.CENTER,
    val verticalOffsetPercent: Int = 6
) {
    val safeFontSizeSp: Int
        get() = fontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP)

    val safeBackgroundOpacityPercent: Int
        get() = backgroundOpacityPercent.coerceIn(0, 100)

    val safeVerticalOffsetPercent: Int
        get() = verticalOffsetPercent.coerceIn(0, MAX_VERTICAL_OFFSET_PERCENT)

    val backgroundEnabled: Boolean
        get() = backgroundStyle != CaptionBackgroundStyle.NONE && safeBackgroundOpacityPercent > 0

    val outlineEnabled: Boolean
        get() = edgeStyle != CaptionEdgeStyle.NONE

    companion object {
        const val MIN_FONT_SIZE_SP = 12
        const val MAX_FONT_SIZE_SP = 34
        const val MAX_VERTICAL_OFFSET_PERCENT = 40
    }
}

/**
 * Resolves the effective Compose [Alignment] for a caption cue.
 * - When the user leaves placement at default (`BOTTOM` + `CENTER`), embedded ASS/SSA cues
 *   with explicit screen alignment (such as top-screen anime signs `{\an8}`) are respected.
 * - When the user explicitly selects `TOP`, `LOWER_THIRD`, `START`, or `END`, their chosen
 *   placement takes precedence cleanly.
 */
fun resolveEffectiveCaptionAlignment(
    config: CaptionStyleConfig,
    cueAlignment: Alignment?
): Alignment {
    val isDefaultPlacement =
        config.verticalPosition == CaptionVerticalPosition.BOTTOM &&
            config.horizontalAlign == CaptionHorizontalAlign.CENTER
    if (isDefaultPlacement && cueAlignment != null) {
        return cueAlignment
    }
    return when (config.verticalPosition) {
        CaptionVerticalPosition.TOP -> when (config.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.TopStart
            CaptionHorizontalAlign.CENTER -> Alignment.TopCenter
            CaptionHorizontalAlign.END -> Alignment.TopEnd
        }
        CaptionVerticalPosition.BOTTOM,
        CaptionVerticalPosition.LOWER_THIRD -> when (config.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.BottomStart
            CaptionHorizontalAlign.CENTER -> Alignment.BottomCenter
            CaptionHorizontalAlign.END -> Alignment.BottomEnd
        }
    }
}
