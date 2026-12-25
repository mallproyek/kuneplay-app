package com.kuneplay.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalWindowDimensions
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.TextPrimary

/**
 * Flagship TV focus modifier providing:
 * - Proper modifier ordering: zIndex, onFocusChanged, optional D-pad click, focusable, GPU graphicsLayer scale, and focus ring
 * - Spring-animated scale with zIndex elevation so scaled cards never clip under siblings
 * - Respects LocalReduceMotion
 * - Crisp 2dp focus ring when focused (zero glow shadow slop)
 * - Full D-pad Center / Enter click event forwarding
 * - Zero overhead on touch-mode phones/tablets: short-circuits immediately unless on TV or keyboard/D-pad input.
 */
fun Modifier.tvFocusable(
    shape: Shape = ShapeS,
    focusedScale: Float = 1.05f,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    focusedBorderColor: Color = TextPrimary
): Modifier = composed {
    if (!LocalWindowDimensions.current.isTV && LocalInputModeManager.current.inputMode == InputMode.Touch) {
        return@composed this
    }
    var isFocused by remember { mutableStateOf(false) }
    val reduceMotion = LocalReduceMotion.current

    val scale by animateFloatAsState(
        targetValue = if (isFocused && !reduceMotion) focusedScale else 1f,
        animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringSnappy,
        label = "tvFocusScale"
    )

    this
        .zIndex(if (isFocused) 1f else 0f)
        .onFocusChanged { isFocused = it.isFocused }
        .then(
            if (onClick != null) {
                Modifier.onKeyEvent { event ->
                    if (event.nativeKeyEvent.action == android.view.KeyEvent.ACTION_UP &&
                        (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter)
                    ) {
                        onClick()
                        true
                    } else false
                }
            } else Modifier
        )
        .focusable(enabled = enabled)
        .graphicsLayer {
            clip = false
            scaleX = scale
            scaleY = scale
        }
        .then(
            if (isFocused) {
                Modifier.border(2.dp, focusedBorderColor, shape)
            } else {
                Modifier
            }
        )
}
