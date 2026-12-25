package com.kuneplay.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalLiquidLightState
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.OverlayScrim
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeXS
import com.kuneplay.app.ui.theme.TextSecondary
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.liquidGlassSheetTopRim
import com.kuneplay.app.ui.theme.rememberIsSheetDismissing

/**
 * Shared drag handle header for modal sheets: renders a luminous specular meniscus lip in
 * Liquid Glass mode and a calm hairline divider in Frosted Glass mode.
 */
@Composable
fun EuthopiarSheetDragHandle(
    modifier: Modifier = Modifier,
    isLiquidGlass: Boolean = LocalGlassStyle.current == GlassStyle.LIQUID,
    isAmoled: Boolean = LocalAmoledMode.current
) {
    val lightState = LocalLiquidLightState.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isLiquidGlass) {
                    Modifier.liquidGlassSheetTopRim(isAmoled = isAmoled, lightState = lightState)
                } else {
                    Modifier.drawBehind {
                        val strokePx = EuthopiarGlassTokens.HairlineWidth.toPx()
                        drawLine(
                            color = EuthopiarGlassTokens.HairlineBorder,
                            start = Offset(0f, strokePx * 0.5f),
                            end = Offset(size.width, strokePx * 0.5f),
                            strokeWidth = strokePx
                        )
                    }
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .padding(vertical = Dimens.spacing12)
                .width(Dimens.dragHandleWidth)
                .height(Dimens.dragHandleHeight)
                .clip(ShapeXS)
                .background(
                    if (isLiquidGlass) EuthopiarColors.TextWhite72
                    else TextSecondary.copy(alpha = 0.42f)
                )
        )
    }
}

/**
 * Standard Modal Bottom Sheet wrapping Material3 ModalBottomSheet with frosted/liquid glass window blur.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable ColumnScope.() -> Unit
) {
    BackHandler(onBack = onDismissRequest)
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val effectiveBlur = uiBlurEnabled && !isLowEnd
    val containerColor = EuthopiarGlassTokens.resolveSheetContainerColor(
        isLiquidGlass = isLiquidGlass,
        isAmoled = isAmoled,
        blurEnabled = effectiveBlur
    )

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = Dimens.maxSheetWidth,
        shape = ShapeL,
        containerColor = containerColor,
        tonalElevation = 0.dp,
        scrimColor = if (isLiquidGlass) Color.Black.copy(alpha = 0.42f) else OverlayScrim,
        dragHandle = {
            EuthopiarSheetDragHandle(
                isLiquidGlass = isLiquidGlass,
                isAmoled = isAmoled
            )
        },
        content = {
            IsolateSeparateWindowOverlayLocals {
                val isDismissingSheet = rememberIsSheetDismissing(sheetState)
                ApplyWindowBlurEffect(enabled = effectiveBlur, dismissing = isDismissingSheet)
                content()
            }
        }
    )
}
