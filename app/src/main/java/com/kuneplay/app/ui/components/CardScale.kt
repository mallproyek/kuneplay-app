package com.kuneplay.app.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.data.preferences.CardScaleMode

val LocalCardScaleMode = compositionLocalOf { CardScaleMode.FLAGSHIP }

object CardDimensions {
    private const val CanonicalPhoneWidthDp = 412f

    val BaseVerticalCardWidth: Dp = 135.dp
    val BaseHorizontalCardWidth: Dp = 230.dp
    val BaseHorizontalCardHeight: Dp = 130.dp

    /**
     * Normalizes card geometry around a 412dp phone baseline so narrower OEM devices
     * (e.g. 360dp Samsung/Xiaomi defaults) keep the exact same calm proportions and
     * cards-per-row density as 412dp+ flagship phones.
     */
    fun phoneWidthScaleFactor(screenWidthDp: Dp): Float {
        if (screenWidthDp >= 600.dp) return 1.0f
        return (screenWidthDp.value / CanonicalPhoneWidthDp).coerceIn(0.84f, 1.06f)
    }

    fun verticalWidth(mode: CardScaleMode): Dp = (135f * mode.verticalFactor).dp
    fun verticalWidth(mode: CardScaleMode, screenWidthDp: Dp): Dp =
        (135f * mode.verticalFactor * phoneWidthScaleFactor(screenWidthDp)).dp

    fun horizontalWidth(mode: CardScaleMode): Dp = (230f * mode.horizontalFactor).dp
    fun horizontalWidth(mode: CardScaleMode, screenWidthDp: Dp): Dp =
        (230f * mode.horizontalFactor * phoneWidthScaleFactor(screenWidthDp)).dp

    fun horizontalHeight(mode: CardScaleMode): Dp = (130f * mode.horizontalFactor).dp
    fun horizontalHeight(mode: CardScaleMode, screenWidthDp: Dp): Dp =
        (130f * mode.horizontalFactor * phoneWidthScaleFactor(screenWidthDp)).dp

    /**
     * Horizontal gap between vertical 2:3 content cards across the 3 card sizes.
     */
    fun posterGap(mode: CardScaleMode): Dp = when (mode) {
        CardScaleMode.COMPACT -> 10.dp
        CardScaleMode.BALANCED -> 12.dp
        CardScaleMode.FLAGSHIP -> 14.dp
    }

    /**
     * Horizontal gap between 16:9 widescreen Continue Watching cards across the 3 card sizes.
     */
    fun horizontalCardGap(mode: CardScaleMode): Dp = when (mode) {
        CardScaleMode.COMPACT -> 12.dp
        CardScaleMode.BALANCED -> 14.dp
        CardScaleMode.FLAGSHIP -> 16.dp
    }

    /**
     * Horizontal gap between Top 10 rank cards across the 3 card sizes.
     */
    fun topTenCardGap(mode: CardScaleMode): Dp = when (mode) {
        CardScaleMode.COMPACT -> 14.dp
        CardScaleMode.BALANCED -> 16.dp
        CardScaleMode.FLAGSHIP -> 18.dp
    }

    /**
     * Corner radius for vertical 2:3 posters scaled proportionally to card size.
     */
    fun posterCornerRadius(mode: CardScaleMode): Dp = when (mode) {
        CardScaleMode.COMPACT -> 9.dp
        CardScaleMode.BALANCED -> 11.dp
        CardScaleMode.FLAGSHIP -> 12.dp
    }

    /**
     * Vertical spacing between the bottom edge of a card poster and its Split Ledger row.
     */
    fun titleTopSpacing(mode: CardScaleMode): Dp = when (mode) {
        CardScaleMode.COMPACT -> 7.dp
        CardScaleMode.BALANCED -> 8.dp
        CardScaleMode.FLAGSHIP -> 9.dp
    }

    /**
     * Dynamic title font size below content cards across the 3 card sizes.
     */
    fun titleFontSize(mode: CardScaleMode): TextUnit = when (mode) {
        CardScaleMode.COMPACT -> 12.5.sp
        CardScaleMode.BALANCED -> 14.sp
        CardScaleMode.FLAGSHIP -> 15.5.sp
    }

    /**
     * Tight optical title line height so 2-line titles stay compact and baseline-aligned.
     */
    fun titleLineHeight(mode: CardScaleMode): TextUnit = when (mode) {
        CardScaleMode.COMPACT -> 15.5.sp
        CardScaleMode.BALANCED -> 17.5.sp
        CardScaleMode.FLAGSHIP -> 19.5.sp
    }

    /**
     * Dynamic font size for the tabular IMDb score in the right ledger column.
     */
    fun ratingFontSize(mode: CardScaleMode): TextUnit = when (mode) {
        CardScaleMode.COMPACT -> 12.5.sp
        CardScaleMode.BALANCED -> 13.5.sp
        CardScaleMode.FLAGSHIP -> 14.5.sp
    }

    /**
     * Dynamic height for the IMDb logo tag in the right ledger column.
     */
    fun imdbLogoHeight(mode: CardScaleMode): Dp = when (mode) {
        CardScaleMode.COMPACT -> 9.5.dp
        CardScaleMode.BALANCED -> 10.5.dp
        CardScaleMode.FLAGSHIP -> 11.5.dp
    }

    /**
     * Top spacing above a catalogue section header (inter-rail visual separation).
     */
    fun railTopSpacing(mode: CardScaleMode): Dp = when (mode) {
        CardScaleMode.COMPACT -> 16.dp
        CardScaleMode.BALANCED -> 20.dp
        CardScaleMode.FLAGSHIP -> 24.dp
    }

    /**
     * Bottom breathing room at the foot of each catalogue rail.
     */
    fun railBottomSpacing(mode: CardScaleMode): Dp = when (mode) {
        CardScaleMode.COMPACT -> 6.dp
        CardScaleMode.BALANCED -> 8.dp
        CardScaleMode.FLAGSHIP -> 10.dp
    }

    /**
     * Tight grouping space between a catalogue SectionHeader and its cards immediately below.
     */
    fun headerToCardsSpacing(mode: CardScaleMode): Dp = when (mode) {
        CardScaleMode.COMPACT -> 9.dp
        CardScaleMode.BALANCED -> 11.dp
        CardScaleMode.FLAGSHIP -> 13.dp
    }

    /**
     * Dynamic catalogue section header title font size across the 3 card sizes.
     */
    fun sectionTitleFontSize(mode: CardScaleMode): TextUnit = when (mode) {
        CardScaleMode.COMPACT -> 18.5.sp
        CardScaleMode.BALANCED -> 20.sp
        CardScaleMode.FLAGSHIP -> 21.5.sp
    }

    /**
     * Dynamic catalogue section header subtitle font size across the 3 card sizes.
     */
    fun sectionSubtitleFontSize(mode: CardScaleMode): TextUnit = when (mode) {
        CardScaleMode.COMPACT -> 11.5.sp
        CardScaleMode.BALANCED -> 12.sp
        CardScaleMode.FLAGSHIP -> 12.5.sp
    }

    /**
     * Dynamic accent bar height on SectionHeader (AccentBar style) across the 3 card sizes.
     */
    fun sectionAccentBarHeight(mode: CardScaleMode, hasSubtitle: Boolean): Dp = when (mode) {
        CardScaleMode.COMPACT -> if (hasSubtitle) 34.dp else 19.dp
        CardScaleMode.BALANCED -> if (hasSubtitle) 37.dp else 21.dp
        CardScaleMode.FLAGSHIP -> if (hasSubtitle) 40.dp else 23.dp
    }
}
