package com.kuneplay.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R

val JetBrainsSansFontFamily = FontFamily(
    Font(R.font.jetbrains_sans_regular, FontWeight.Normal),
    Font(R.font.jetbrains_sans_semibold, FontWeight.Medium),
    Font(R.font.jetbrains_sans_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_sans_bold, FontWeight.Bold)
)

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

val OswaldFontFamily = FontFamily(
    Font(R.font.oswald_regular, FontWeight.Normal),
    Font(R.font.oswald_medium, FontWeight.Medium),
    Font(R.font.oswald_semibold, FontWeight.SemiBold),
    Font(R.font.oswald_bold, FontWeight.Bold)
)

/**
 * Reactive runtime font state observed by all [AppHeadingFontFamily], [AppFontFamily],
 * and [AppSmallFontFamily] call sites so switching built-in or imported fonts updates
 * live without restarting the Activity or losing scroll position.
 */
object AppFontRuntime {
    var headingFontFamily: FontFamily by mutableStateOf(FontFamily.SansSerif)
        private set
    var primaryFontFamily: FontFamily by mutableStateOf(FontFamily.SansSerif)
        private set
    var metaFontFamily: FontFamily by mutableStateOf(FontFamily.SansSerif)
        private set
    var fontGeneration: Int by mutableIntStateOf(0)
        private set

    fun apply(
        heading: FontFamily,
        primary: FontFamily,
        meta: FontFamily
    ) {
        if (headingFontFamily != heading || primaryFontFamily != primary || metaFontFamily != meta) {
            headingFontFamily = heading
            primaryFontFamily = primary
            metaFontFamily = meta
            fontGeneration++
        }
    }
}

val AppHeadingFontFamily: FontFamily
    get() = AppFontRuntime.headingFontFamily

val AppFontFamily: FontFamily
    get() = AppFontRuntime.primaryFontFamily

val AppSmallFontFamily: FontFamily
    get() = AppFontRuntime.metaFontFamily

object AppTypography {
    val displayHero: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            lineHeight = 38.sp,
            color = TextPrimary
        )
    val displaySmall: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 28.sp,
            lineHeight = 34.sp,
            color = TextPrimary
        )
    val titleLarge: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 22.sp,
            lineHeight = 28.sp,
            color = TextPrimary
        )
    val headlineLarge: TextStyle
        get() = titleLarge
    val titleMedium: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            color = TextPrimary
        )
    val headlineMedium: TextStyle
        get() = titleMedium
    val titleSmall: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            color = TextPrimary
        )
    val headlineSmall: TextStyle
        get() = titleSmall
    val bodyLarge: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 24.sp,
            color = TextPrimary
        )
    val bodyMedium: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = TextSecondary
        )
    val labelLarge: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.15.sp,
            color = TextPrimary
        )
    val labelMedium: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            color = TextSecondary
        )
    val labelSmall: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.25.sp,
            color = TextTertiary
        )
    val timeLabel: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            fontFeatureSettings = "tnum",
            color = TextPrimary
        )
    val badge: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.25.sp,
            fontFeatureSettings = "tnum",
            color = TextSecondary
        )
    val numeralDisplay: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 86.sp,
            lineHeight = 86.sp,
            fontFeatureSettings = "tnum",
            color = Color.Unspecified
        )
    val bodySmall: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            color = TextSecondary
        )
}

/**
 * Applies monospaced tabular numerals ("tnum") so dynamic counters, clocks,
 * progress percentages, bitrates, and countdowns never jitter horizontally.
 */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")

/**
 * Standardized typography for modal glass dialogs, bottom sheets, and clean sentence-case section titles.
 */
object AppGlassTypography {
    val sheetTitle: TextStyle
        get() = AppTypography.titleMedium.copy(
            fontSize = 20.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            color = EuthopiarColors.TextWhite96
        )
    val sheetSubtitle: TextStyle
        get() = AppTypography.bodySmall.copy(
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Normal,
            color = EuthopiarColors.TextWhite54
        )
    val sectionTitle: TextStyle
        get() = AppTypography.titleSmall.copy(
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = EuthopiarColors.TextWhite96
        )
    val sectionLabel: TextStyle
        get() = AppTypography.labelMedium.copy(
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = EuthopiarColors.TextWhite54
        )
    val body: TextStyle
        get() = AppTypography.bodyMedium.copy(
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = EuthopiarColors.TextWhite72
        )
    val caption: TextStyle
        get() = AppTypography.bodySmall.copy(
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Normal,
            color = EuthopiarColors.TextWhite54
        )
    val primaryButton: TextStyle
        get() = AppTypography.labelLarge.copy(
            fontSize = 14.sp,
            lineHeight = 18.sp,
            color = EuthopiarColors.TextDark
        )
    val secondaryButton: TextStyle
        get() = AppTypography.labelLarge.copy(
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            color = EuthopiarColors.TextWhite82
        )
}

val Typography: Typography
    get() = Typography(
        displayLarge = AppTypography.displayHero,
        displayMedium = AppTypography.displayHero,
        displaySmall = AppTypography.titleLarge,
        headlineLarge = AppTypography.titleLarge,
        headlineMedium = AppTypography.titleMedium,
        headlineSmall = AppTypography.titleSmall,
        titleLarge = AppTypography.titleLarge,
        titleMedium = AppTypography.titleMedium,
        titleSmall = AppTypography.titleSmall,
        bodyLarge = AppTypography.bodyLarge,
        bodyMedium = AppTypography.bodyMedium,
        bodySmall = AppTypography.bodySmall,
        labelLarge = AppTypography.labelLarge,
        labelMedium = AppTypography.labelMedium,
        labelSmall = AppTypography.labelSmall
    )
