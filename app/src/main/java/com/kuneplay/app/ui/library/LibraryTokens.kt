package com.kuneplay.app.ui.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppHeadingFontFamily
import com.kuneplay.app.ui.theme.AppSmallFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.GoldAccent
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.tabularNumbers

object LibraryColors {
    val Background = EuthopiarColors.Background
    val Surface = EuthopiarColors.SurfaceLow
    val SurfaceAlt = EuthopiarColors.SurfaceMid
    val Crimson = Accent
    val Gold = GoldAccent
    val TextWhite = TextPrimary
    val TextMutedReadable = Color(0xFF9A9BA8)
    val TextMutedDecorative = Color(0xFF6B6C78)
    val Hairline = EuthopiarColors.HairlineDivider
    val ImageOverlay = EuthopiarColors.Background.copy(alpha = 0.55f)

    val GlassFill = EuthopiarColors.SurfaceSubtle
    val GlassFallback = EuthopiarColors.GlassFallbackDark
    val GlassBorder = EuthopiarGlassTokens.HairlineBorder
    val GlassBorderActive = EuthopiarColors.HairlineBorderActive
    val TextMuted55 = EuthopiarColors.TextWhite54
    val TextMuted45 = EuthopiarColors.TextWhite45
    val ProgressTrack = Color.White.copy(alpha = 0.14f)
    val ProgressFill = Color.White.copy(alpha = 0.85f)

    val HazeIndigo = EuthopiarColors.AmbientIndigo
    val HazeRose = EuthopiarColors.AmbientRose
    val HazeViolet = EuthopiarColors.AmbientViolet
    val HazeTeal = EuthopiarColors.AmbientTeal
}

object LibraryTypography {
    // Screen title "Library": 30sp, Medium, tight tracking
    val screenTitle: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.04).em,
            color = LibraryColors.TextWhite
        )

    // Storage hero numeral: 54sp, Medium, very tight tracking, tabular figures
    val storageHeroNumeral: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 54.sp,
            lineHeight = 58.sp,
            letterSpacing = (-0.05).em,
            color = LibraryColors.TextWhite
        ).tabularNumbers()

    val storageHeroUnit: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 18.sp,
            color = LibraryColors.TextMutedReadable
        )

    // Row file size numeral: 22sp, Medium, tight tracking, tabular figures
    val rowSizeNumeral: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            letterSpacing = (-0.04).em,
            color = LibraryColors.TextWhite
        ).tabularNumbers()

    val rowSizeUnit: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = LibraryColors.TextMutedReadable
        )

    // Row title: 15sp Medium
    val rowTitle: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = (-0.02).em,
            color = LibraryColors.TextWhite
        )

    // Row sub-line: 12sp muted
    val rowSubline: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = LibraryColors.TextMutedReadable
        ).tabularNumbers()

    // Poster grid title: 13sp Medium
    val gridTitle: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            letterSpacing = (-0.02).em,
            color = LibraryColors.TextWhite
        )

    // Poster grid sub-line: 11sp muted
    val gridSubline: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            color = LibraryColors.TextMutedReadable
        ).tabularNumbers()

    // Section labels: 11sp muted
    val sectionLabel: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = LibraryColors.TextMutedReadable
        )

    // Tab labels: 13sp, Medium when selected, Normal when unselected
    val tabSelected: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            letterSpacing = (-0.01).em,
            color = LibraryColors.TextWhite
        )

    val tabUnselected: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            letterSpacing = (-0.01).em,
            color = LibraryColors.TextMutedReadable
        )

    // Continue card title: 28sp Medium tight tracking
    val continueCardTitle: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 28.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.04).em,
            color = LibraryColors.TextWhite
        )

    // Playlist banner title: 20sp Medium tight tracking
    val playlistBannerTitle: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 20.sp,
            lineHeight = 24.sp,
            letterSpacing = (-0.03).em,
            color = LibraryColors.TextWhite
        )

    // Page headline ("Library"): 34sp, medium, tight line height
    val pageHeadline: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 34.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.03).em,
            color = TextPrimary
        )

    // Storage hero numeral 64sp medium, tabular figures
    val storageHeroNumeral64: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 64.sp,
            lineHeight = 64.sp,
            letterSpacing = (-0.03).em,
            color = TextPrimary
        ).tabularNumbers()

    val storageHeroUnit18: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            color = EuthopiarColors.TextWhite54
        )

    // Calm sentence-case section label (11sp, readable 54% contrast, no excessive uppercase tracking)
    val sectionLabel11: TextStyle
        get() = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = EuthopiarColors.TextWhite54
        )

    // Title 15sp Medium
    val title15: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            color = TextPrimary
        )

    // Title 14sp
    val title14: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            color = TextPrimary
        )

    // Metadata 11.5sp, 54% white, tabular figures
    val metadata11: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 11.5.sp,
            lineHeight = 15.sp,
            color = EuthopiarColors.TextWhite54
        ).tabularNumbers()

    // Tab labels 14sp
    val tab14Active: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            color = TextPrimary
        )

    val tab14Inactive: TextStyle
        get() = TextStyle(
            fontFamily = AppFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            color = EuthopiarColors.TextWhite54
        )

    // Continue card title 26sp
    val continueCardTitle26: TextStyle
        get() = TextStyle(
            fontFamily = AppHeadingFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 26.sp,
            lineHeight = 28.sp,
            letterSpacing = (-0.03).em,
            color = TextPrimary
        )
}

object LibraryDimens {
    val hairline = Dimens.HairlineWidth
    val underlineHeight = Dimens.spacing2
    val minTouchTarget = Dimens.minTouchTarget
    val progressBarHeight = Dimens.spacing2
    val toggleWidth = 34.dp
    val toggleHeight = 20.dp
    val toggleKnobSize = 16.dp
    val dropdownHeight = 32.dp
    val dropdownRadius = EuthopiarRadii.m
    val chipRadius = EuthopiarRadii.s
    val controlRadius = EuthopiarRadii.card
    val iconTileRadius = 14.dp
    val storageMeterHeight = Dimens.spacing4
    val progressRingSize = 32.dp
    val progressRingStroke = Dimens.spacing2
    val badgeDiscSize = 24.dp
    val selectCircleSize = 24.dp
    val rowThumbWidth = 40.dp
    val rowThumbHeight = 60.dp
    val rowThumbRadius = EuthopiarRadii.s
    val posterCornerRadius = EuthopiarRadii.s
    val continueCardHeight = 148.dp
    val continueCardRadius = EuthopiarRadii.card
    val bannerHeight = 210.dp
    val bannerRadius = EuthopiarRadii.m
    val detailMosaicHeight = 220.dp
    val detailThumbWidth = 36.dp
    val detailThumbHeight = 52.dp
    val detailThumbRadius = EuthopiarRadii.xs
}

/**
 * Sanitizes titles across Library tabs by replacing '+' with space and trimming whitespace.
 */
fun sanitizeTitle(title: String?): String {
    if (title.isNullOrBlank()) return ""
    return title.replace('+', ' ').trim().replace(Regex("\\s+"), " ")
}
