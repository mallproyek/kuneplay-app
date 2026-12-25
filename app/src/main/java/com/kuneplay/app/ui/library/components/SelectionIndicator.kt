package com.kuneplay.app.ui.library.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.kuneplay.app.ui.library.LibraryDimens
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion

/**
 * Circular multi-select indicator rendered strictly via GPU compositor layers.
 * - Unselected: 0.5dp hairline circle over obsidian depth.
 * - Selected: solid white disc with high-contrast dark check.
 */
@Composable
fun SelectionIndicator(
    isSelected: Boolean,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0.92f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringMicro,
        label = "selectSpring"
    )

    val animatedBg by animateColorAsState(
        targetValue = if (isSelected) Color.White else EuthopiarColors.Background.copy(alpha = 0.65f),
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "selectBg"
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.35f),
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationExit, easing = Motion.EaseOutQuint),
        label = "selectBorder"
    )
    val checkAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationSnap, easing = Motion.EaseOutQuint),
        label = "checkAlpha"
    )

    Box(
        modifier = modifier
            .size(LibraryDimens.selectCircleSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(animatedBg)
            .border(EuthopiarGlassTokens.HairlineWidth, animatedBorderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (checkAlpha > 0f) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = "Selected",
                tint = EuthopiarColors.TextDark,
                modifier = Modifier
                    .size(Dimens.iconS)
                    .graphicsLayer { alpha = checkAlpha }
            )
        }
    }
}
