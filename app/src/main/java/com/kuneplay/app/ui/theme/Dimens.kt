package com.kuneplay.app.ui.theme

import androidx.compose.ui.unit.dp

// ============================================================================
// Spacing & Layout Dimension Tokens
// ============================================================================
object Dimens {
    // Spacing scale (strict 4dp/8dp grid; spacing2 reserved for micro hairline/indicator offsets)
    val spacing2 = 2.dp
    val spacing4 = 4.dp
    val spacing8 = 8.dp
    val spacing12 = 12.dp
    val spacing16 = 16.dp
    val spacing20 = 20.dp
    val spacing24 = 24.dp
    val spacing32 = 32.dp
    val spacing40 = 40.dp
    val spacing48 = 48.dp
    val spacing56 = 56.dp
    val spacing64 = 64.dp
    val spacing72 = 72.dp
    val spacing96 = 96.dp

    // Screen horizontal margins
    val screenHorizontalMarginPhone = 16.dp
    val screenHorizontalMarginTablet = 24.dp
    val screenHorizontalMarginExpandedTablet = 32.dp
    val screenHorizontalMarginTV = 48.dp
    fun tvHorizontalMargin(screenWidth: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp =
        maxOf(48.dp, screenWidth * 0.05f)

    // Adaptive horizontal / tablet layout bounds
    val maxSheetWidth = 560.dp
    val maxDialogWidth = 420.dp
    val maxContentWidth = 760.dp
    val maxWideContentWidth = 820.dp
    val maxSplitLayoutWidth = 1280.dp

    // Poster & Grid geometry
    val posterGap = 8.dp
    val posterWidthCompact = 128.dp
    val posterAspectRatio = 2f / 3f
    val backdropAspectRatio = 16f / 9f

    // Min touch target & component heights
    val minTouchTarget = 48.dp
    val buttonHeight = 48.dp
    val chipHeight = 36.dp
    val toggleWidth = 44.dp
    val toggleHeight = 24.dp
    val toggleKnobSize = 18.dp
    val dragHandleWidth = 36.dp
    val dragHandleHeight = 4.dp
    val navBarHeight = 62.dp
    val bottomClearanceFloating = 88.dp
    val bottomClearanceDocked = 74.dp
    val navRailWidth = 72.dp
    val navRailWidthCompact = 64.dp
    val navRailWidthTablet = 84.dp
    val navRailTabletFloatingWidth = 76.dp
    val navRailOuterMargin = 12.dp

    // Unified Hairline & Stroke constants
    val HairlineWidth = 0.5.dp
    val StrokeWidth = 1.dp
    val StrokeWidthEmphasized = 1.5.dp

    // Icon size scale (4dp grid)
    val iconXS = 12.dp
    val iconS = 16.dp
    val iconM = 20.dp
    val iconL = 24.dp
    val iconXL = 32.dp
}

// Top-level aliases for convenient direct access
val HairlineWidth = Dimens.HairlineWidth
val iconXS = Dimens.iconXS
val iconS = Dimens.iconS
val iconM = Dimens.iconM
val iconL = Dimens.iconL
val iconXL = Dimens.iconXL

