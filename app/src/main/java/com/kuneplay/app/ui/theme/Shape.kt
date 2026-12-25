package com.kuneplay.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ============================================================================
// Shape Tokens (Canonical Concentric 4dp-Grid System)
// ============================================================================
object EuthopiarRadii {
    val xs: Dp = 4.dp
    val s: Dp = 8.dp
    val m: Dp = 12.dp
    val card: Dp = 16.dp
    val l: Dp = 20.dp
    val pill: Dp = 24.dp
    val dialog: Dp = 28.dp
    val sheet: Dp = 28.dp

    /**
     * Enforces optical nested radius math: R_inner = max(4.dp, R_outer - inset).
     */
    fun concentric(outerRadius: Dp, inset: Dp): Dp = (outerRadius - inset).coerceAtLeast(xs)

    fun concentricShape(outerRadius: Dp, inset: Dp): RoundedCornerShape =
        RoundedCornerShape(concentric(outerRadius, inset))
}

val ShapeXS = RoundedCornerShape(EuthopiarRadii.xs)
val ShapeS = RoundedCornerShape(EuthopiarRadii.s)        // Posters, thumbnails, chip inners
val ShapeM = RoundedCornerShape(EuthopiarRadii.m)        // Cards, dropdowns, inputs
val ShapeCard = RoundedCornerShape(EuthopiarRadii.card)  // Elevated feature/detail cards
val ShapeL = RoundedCornerShape(EuthopiarRadii.l)        // Popovers, large containers
val ShapeDialog = RoundedCornerShape(EuthopiarRadii.dialog)
val ShapeSheet = RoundedCornerShape(
    topStart = EuthopiarRadii.sheet,
    topEnd = EuthopiarRadii.sheet
)
val ShapeFull = CircleShape                              // Pills, circular buttons
val ShapeCurvedEdgeStart = RoundedCornerShape(topStart = 110.dp, bottomStart = 110.dp)
val ShapeCurvedEdgeEnd = RoundedCornerShape(topEnd = 110.dp, bottomEnd = 110.dp)

val AppShapes = Shapes(
    small = ShapeS,
    medium = ShapeM,
    large = ShapeL
)
