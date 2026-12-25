package com.kuneplay.app.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val PlayerTopScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.00f to Color.Black.copy(alpha = 0.64f),
        0.40f to Color.Black.copy(alpha = 0.38f),
        0.70f to Color.Black.copy(alpha = 0.14f),
        1.00f to Color.Transparent
    )
)

val PlayerBottomScrim = Brush.verticalGradient(
    colorStops = arrayOf(
        0.00f to Color.Transparent,
        0.30f to Color.Black.copy(alpha = 0.20f),
        0.65f to Color.Black.copy(alpha = 0.60f),
        1.00f to Color.Black.copy(alpha = 0.88f)
    )
)
