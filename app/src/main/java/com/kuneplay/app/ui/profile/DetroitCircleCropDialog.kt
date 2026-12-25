package com.kuneplay.app.ui.profile

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * Interactive Circular Crop Dialog with canonical frosted glass, tablet/landscape bounds, and GPU entrance.
 */
@Composable
fun DetroitCircleCropDialog(
    sourceBitmap: Bitmap,
    onDismissRequest: () -> Unit,
    onCropConfirmed: (Bitmap) -> Unit,
    hazeState: HazeState? = null,
) {
    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val dialogAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            dialogAnim.animateTo(1f, EuthopiarMotionTokens.SpringDialogScale)
        } else {
            dialogAnim.snapTo(1f)
        }
    }

    fun animateDismiss(action: () -> Unit = onDismissRequest) {
        if (isClosing) return
        isClosing = true
        coroutineScope.launch {
            if (!reduceMotion) {
                dialogAnim.animateTo(0f, tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
            }
            action()
        }
    }

    val sourceImageBitmap = remember(sourceBitmap) { sourceBitmap.asImageBitmap() }

    var zoomFactor by remember { mutableFloatStateOf(1.0f) }
    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }

    // Reusable Path instance to avoid per-frame heap allocations inside draw
    val maskPath = remember { Path().apply { fillType = PathFillType.EvenOdd } }

    val animVal = dialogAnim.value
    val scrimAlpha = if (reduceMotion) EuthopiarGlassTokens.ScrimAlpha else (EuthopiarGlassTokens.ScrimAlpha * animVal).coerceIn(0f, EuthopiarGlassTokens.ScrimAlpha)
    val cardScale = if (reduceMotion) 1f else EuthopiarMotionTokens.DialogInitialScale + (1f - EuthopiarMotionTokens.DialogInitialScale) * animVal
    val cardTranslationY = if (reduceMotion) 0f else (1f - animVal) * 24f

    Dialog(
        onDismissRequest = { animateDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        ApplyWindowBlurEffect(dismissing = isClosing)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { animateDismiss() }
                ),
            contentAlignment = Alignment.Center
        ) {
            val windowDims = rememberWindowDimensions()
            Box(
                modifier = Modifier
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16, includeRailClearance = false)
                    .widthIn(max = if (windowDims.isCompactHeight) 560.dp else Dimens.maxDialogWidth)
                    .fillMaxWidth()
                    .heightIn(max = windowDims.dialogMaxHeight())
                    .graphicsLayer {
                        alpha = animVal.coerceIn(0f, 1f)
                        scaleX = cardScale
                        scaleY = cardScale
                        translationY = cardTranslationY
                    }
                    .euthopiarGlassCard(
                        shape = ShapeDialog,
                        hazeState = hazeState
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    // Header Row
                    CircleCropDialogHeader(onClose = { animateDismiss() })

                    HairlineDivider()

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing16),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val srcW = sourceBitmap.width.toFloat()
                        val srcH = sourceBitmap.height.toFloat()
                        val dynamicAspectRatio = remember(srcW, srcH, windowDims.isCompactHeight) {
                            val raw = if (srcH > 0) (srcW / srcH).coerceIn(0.68f, 1.48f) else 1f
                            if (windowDims.isCompactHeight) raw.coerceAtLeast(1.35f) else raw
                        }

                        var viewportSizePx by remember { mutableStateOf(Size.Zero) }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (windowDims.isCompactHeight) Modifier.heightIn(max = 180.dp) else Modifier)
                                .aspectRatio(dynamicAspectRatio)
                                .clip(ShapeM)
                                .background(EuthopiarColors.SurfaceLow)
                                .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, ShapeM)
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        panOffsetX += dragAmount.x
                                        panOffsetY += dragAmount.y
                                    }
                                },
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                viewportSizePx = size
                                val vw = size.width
                                val vh = size.height

                                val circleRadius = min(vw, vh) * 0.39f
                                val circleCenterX = vw / 2f
                                val circleCenterY = vh / 2f

                                val baseScale = maxOf(vw / srcW, vh / srcH)
                                val currentScale = baseScale * zoomFactor
                                val drawW = srcW * currentScale
                                val drawH = srcH * currentScale

                                val maxPanX = maxOf(0f, (drawW / 2f) - circleRadius)
                                val maxPanY = maxOf(0f, (drawH / 2f) - circleRadius)

                                val clampedPanX = panOffsetX.coerceIn(-maxPanX, maxPanX)
                                val clampedPanY = panOffsetY.coerceIn(-maxPanY, maxPanY)

                                val imgLeft = circleCenterX - (drawW / 2f) + clampedPanX
                                val imgTop = circleCenterY - (drawH / 2f) + clampedPanY

                                drawImage(
                                    image = sourceImageBitmap,
                                    dstOffset = IntOffset(imgLeft.toInt(), imgTop.toInt()),
                                    dstSize = IntSize(drawW.toInt(), drawH.toInt()),
                                )

                                maskPath.reset()
                                maskPath.addRect(Rect(0f, 0f, vw, vh))
                                maskPath.addOval(
                                    Rect(
                                        circleCenterX - circleRadius,
                                        circleCenterY - circleRadius,
                                        circleCenterX + circleRadius,
                                        circleCenterY + circleRadius,
                                    )
                                )
                                drawPath(maskPath, color = EuthopiarColors.Background.copy(alpha = 0.65f))

                                drawCircle(
                                    color = Color.White.copy(alpha = 0.80f),
                                    radius = circleRadius,
                                    center = Offset(circleCenterX, circleCenterY),
                                    style = Stroke(width = 1.5.dp.toPx()),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing12))

                        CircleCropZoomAndActionControls(
                            zoomFactor = zoomFactor,
                            onZoomChange = { zoomFactor = it },
                            onReset = {
                                panOffsetX = 0f
                                panOffsetY = 0f
                                zoomFactor = 1.0f
                            },
                            onApply = {
                                val vw = if (viewportSizePx.width > 0) viewportSizePx.width else 512f
                                val vh = if (viewportSizePx.height > 0) viewportSizePx.height else 512f
                                val circleRadius = min(vw, vh) * 0.39f
                                val circleCenterX = vw / 2f
                                val circleCenterY = vh / 2f

                                val baseScale = maxOf(vw / srcW, vh / srcH)
                                val currentScale = baseScale * zoomFactor
                                val drawW = srcW * currentScale
                                val drawH = srcH * currentScale

                                val maxPanX = maxOf(0f, (drawW / 2f) - circleRadius)
                                val maxPanY = maxOf(0f, (drawH / 2f) - circleRadius)

                                val clampedPanX = panOffsetX.coerceIn(-maxPanX, maxPanX)
                                val clampedPanY = panOffsetY.coerceIn(-maxPanY, maxPanY)

                                val imgLeft = circleCenterX - (drawW / 2f) + clampedPanX
                                val imgTop = circleCenterY - (drawH / 2f) + clampedPanY

                                val srcCenterX = (circleCenterX - imgLeft) / currentScale
                                val srcCenterY = (circleCenterY - imgTop) / currentScale
                                val srcRadius = circleRadius / currentScale

                                val cropped = ImageCropUtils.cropCircularBitmap(
                                    sourceBitmap = sourceBitmap,
                                    cropCenterX = srcCenterX,
                                    cropCenterY = srcCenterY,
                                    cropRadius = srcRadius,
                                    targetOutputSize = 512,
                                )
                                animateDismiss { onCropConfirmed(cropped) }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CircleCropDialogHeader(
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = Dimens.spacing24, end = Dimens.spacing12, top = Dimens.spacing16, bottom = Dimens.spacing16),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Crop Avatar",
                style = AppGlassTypography.sheetTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(Dimens.spacing4))
            Text(
                text = "Drag to frame, adjust zoom below",
                style = AppGlassTypography.sheetSubtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(Dimens.spacing8))

        Box(
            modifier = Modifier
                .size(Dimens.minTouchTarget)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClickLabel = "Close",
                    onClick = onClose
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(EuthopiarColors.SurfaceSubtle)
                    .border(EuthopiarGlassTokens.HairlineWidth, EuthopiarGlassTokens.HairlineBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Close",
                    tint = EuthopiarColors.TextWhite72,
                    modifier = Modifier.size(Dimens.iconM),
                )
            }
        }
    }
}

@Composable
private fun CircleCropZoomAndActionControls(
    zoomFactor: Float,
    onZoomChange: (Float) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "Zoom Level",
            style = AppGlassTypography.caption.copy(fontSize = 13.sp)
        )
        Text(
            text = "${(zoomFactor * 100).toInt()}%",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = Color.White
            ).tabularNumbers()
        )
    }

    Slider(
        value = zoomFactor,
        onValueChange = onZoomChange,
        valueRange = 1.0f..3.0f,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = Color.White,
            inactiveTrackColor = Color.White.copy(alpha = 0.15f),
        ),
        modifier = Modifier.fillMaxWidth(),
    )

    Spacer(modifier = Modifier.height(Dimens.spacing12))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ProfileGlassPill(
            text = "Reset",
            onClick = onReset,
            visualHeight = Dimens.buttonHeight,
            fontSize = 14,
            modifier = Modifier.weight(1f)
        )

        ProfileWhitePillButton(
            text = "Apply Crop",
            onClick = onApply,
            modifier = Modifier.weight(1f)
        )
    }
}
