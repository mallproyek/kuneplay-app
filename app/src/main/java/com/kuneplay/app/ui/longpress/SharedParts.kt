package com.kuneplay.app.ui.longpress

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import com.kuneplay.app.ui.icons.LucideIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.compositionLocalOf
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalLiquidLightState
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.appleFrostedEdgeIllumination
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import com.kuneplay.app.ui.theme.liquidGlassDialogEdgeOverlay
import com.kuneplay.app.ui.theme.liquidGlassSheetTopRim
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeSheet
import com.kuneplay.app.ui.theme.ShapeXS
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.TextWhite72
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers

import com.kuneplay.app.ui.theme.GlassDefaults
import androidx.compose.ui.graphics.Shape

/**
 * CompositionLocal holding the active HazeState covering the screen content behind the sheet.
 */
val LocalLongPressHazeState = compositionLocalOf<HazeState?> { null }

/**
 * Computes readable on-accent color from the accent's luminance (Rule 1.2).
 * Returns white for dark or saturated accents (like red), black for light accents (white, yellow).
 */
fun getOnAccentColor(accentColor: Color = Accent): Color {
    return if (accentColor.luminance() < 0.48f) Color.White else Color.Black
}

// Shared Design Tokens (unified with ui/theme/)
val LongPressSheetBackground = EuthopiarColors.SurfaceLow
val LongPressPrimaryText = TextPrimary
val LongPressSecondaryText = TextWhite72
val LongPressDivider = EuthopiarGlassTokens.HairlineDivider
val LongPressSoftButtonFill = EuthopiarColors.SurfacePressed
val LongPressDestructive = EuthopiarColors.DestructiveText
val LongPressPlaceholder = EuthopiarColors.SurfaceHigh
val LongPressSheetShape = ShapeSheet

val LongPressSheetBorder = Modifier.border(
    width = Dimens.HairlineWidth,
    color = EuthopiarGlassTokens.HairlineBorder,
    shape = LongPressSheetShape
)

/**
 * Frosted-glass modifier matching the FloatingNavbar and "More Details" hero button.
 * Uses Haze backdrop blur (24dp) when enabled and supported, with AMOLED/low-end solid fallbacks.
 */
@Composable
fun Modifier.frostedGlassSurface(
    shape: Shape = ShapeFull,
    hazeState: HazeState? = null,
    fallbackColor: Color = GlassDefaults.PillFallbackColor,
    customTint: Color = GlassDefaults.TintColor
): Modifier {
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val canBlur = uiBlurEnabled &&
        !context.isLowEndHardware() &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        hazeState != null
    val resolvedFallback = if (isAmoled) EuthopiarColors.GlassFallbackAmoled else fallbackColor

    return this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.CrystalBlurRadius
                    } else {
                        EuthopiarGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass && customTint == GlassDefaults.TintColor) {
                        EuthopiarLiquidGlassTokens.crystalHazeTints(
                            isAmoled = isAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL
                        )
                    } else {
                        EuthopiarGlassTokens.appleDarkTints(
                            material = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                            isAmoled = isAmoled,
                            customFill = if (customTint == GlassDefaults.TintColor) null else customTint
                        )
                    }
                    fallbackTint = HazeTint(resolvedFallback)
                    noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                }
            } else {
                Modifier.background(resolvedFallback, shape)
            }
        )
        .then(
            if (isLiquidGlass) {
                Modifier.liquidGlassButtonEdgeOverlay(shape = shape, isAmoled = isAmoled)
            } else {
                Modifier.border(width = Dimens.HairlineWidth, brush = GlassDefaults.BorderBrush, shape = shape)
            }
        )
}

/**
 * Calibrated optical glass container for long-press menus and preview sheets.
 * Respects the user's [GlassStyle] cleanly:
 * - [GlassStyle.LIQUID]: Clear crystal blur (16dp, zero grain) + tilt-reactive caustic rim / top meniscus.
 * - [GlassStyle.FROSTED]: Deeper frosted blur (24dp, subtle grain) + Apple Spotlight hairline edge lighting.
 */
@Composable
fun Modifier.longPressOpticalGlassSurface(
    shape: Shape,
    hazeState: HazeState?,
    isAmoled: Boolean = LocalAmoledMode.current,
    isBottomSheet: Boolean = false
): Modifier {
    val context = LocalContext.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val lightState = LocalLiquidLightState.current
    val resolvedHaze = hazeState ?: com.kuneplay.app.ui.components.LocalActiveHazeState.current
    val canBlur = uiBlurEnabled &&
        !context.isLowEndHardware() &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        resolvedHaze != null

    val fallbackColor = if (isAmoled) {
        EuthopiarColors.GlassFallbackAmoled
    } else {
        EuthopiarColors.GlassFallbackDark
    }

    return this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = resolvedHaze!!) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.DialogCrystalBlurRadius
                    } else {
                        EuthopiarGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.dialogHazeTints(isAmoled)
                    } else {
                        EuthopiarGlassTokens.appleDarkTints(
                            material = EuthopiarGlassTokens.AppleHazeMaterial.REGULAR,
                            isAmoled = isAmoled
                        )
                    }
                    noiseFactor = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.DialogCrystalNoiseFactor
                    } else {
                        EuthopiarGlassTokens.AppleFrostNoiseFactor
                    }
                    fallbackTint = HazeTint(fallbackColor)
                }
            } else {
                Modifier.background(fallbackColor, shape)
            }
        )
        .then(
            when {
                isLiquidGlass && isBottomSheet -> Modifier.liquidGlassSheetTopRim(
                    isAmoled = isAmoled,
                    lightState = lightState
                )
                isLiquidGlass -> Modifier.liquidGlassDialogEdgeOverlay(
                    shape = shape,
                    isAmoled = isAmoled,
                    lightState = lightState
                )
                else -> Modifier.appleFrostedEdgeIllumination(
                    shape = shape,
                    isAmoled = isAmoled,
                    borderWidth = 0.85.dp,
                    showBodySheen = false,
                    showInnerTopGlow = canBlur
                )
            }
        )
}

/**
 * Standard drag handle: 36 x 4 dp, white @ 60% (Rule 1.3), 8 dp from the top.
 */
@Composable
fun SheetDragHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(top = 8.dp, bottom = 12.dp)
            .size(width = 36.dp, height = 4.dp)
            .clip(ShapeFull)
            .background(Color.White.copy(alpha = 0.60f))
    )
}

/**
 * 40 dp gradient scrim at the very top of sheets that start with an image (A and D),
 * black at 35% fading to transparent, so the handle never vanishes into the picture (Rule 1.3).
 */
@Composable
fun ImageTopScrim(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.35f),
                        Color.Transparent
                    )
                )
            )
    )
}

/**
 * Primary action pill (Play / Resume):
 * 48 dp (or 52 dp) tall, full-width or custom width, pure solid White background,
 * with pure Black label and play icon for optimal contrast and clean streaming-app aesthetic.
 */
@Composable
fun PrimaryPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    icon: ImageVector = LucideIcons.Play
) {
    Row(
        modifier = modifier
            .height(height)
            .clip(ShapeFull)
            .background(Color.White)
            .pressable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.Black,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = Color.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

/**
 * Circular secondary action button (Watchlist, Like, Share, Download):
 * 52 dp circle with soft button fill (12% white), 22 dp icon, 11 sp label underneath.
 * When active, circle background becomes Accent and icon becomes on-accent (Rule 1.2).
 */
@Composable
fun CircleAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    contentDescription: String = label
) {
    Column(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val onAccent = getOnAccentColor(Accent)
        val bg = if (isActive) Accent else LongPressSoftButtonFill
        val tint = if (isActive) onAccent else Color.White

        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal,
            color = LongPressSecondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Metadata line: Year, Type, Certificate chip (1dp outline white @ 40%), HD chip.
 */
@Composable
fun MetaRow(
    item: SheetItem,
    modifier: Modifier = Modifier,
    extraMeta: String? = null
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val parts = mutableListOf<String>()
        if (item.year != null && item.year > 0) parts.add(item.year.toString())
        parts.add(if (item.type == MediaType.TV_SERIES) "Series" else "Movie")
        if (!extraMeta.isNullOrBlank()) parts.add(extraMeta)

        Text(
            text = parts.joinToString(" · "),
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 12.sp,
                color = LongPressSecondaryText
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )

        val cert = item.certificate
        if (!cert.isNullOrBlank()) {
            MetaChip(text = cert)
        }

        if (item.isHd) {
            MetaChip(text = "HD")
        }
    }
}

/**
 * Hairline outline meta chip: 4 dp corners, 10 sp tabular text.
 */
@Composable
fun MetaChip(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .border(
                width = Dimens.HairlineWidth,
                color = Color.White.copy(alpha = 0.40f),
                shape = ShapeXS
            )
            .padding(horizontal = Dimens.spacing8, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.85f)
            ).tabularNumbers(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Thin progress bar: 3 dp tall, white @ 20% track, Accent fill.
 */
@Composable
fun ThinProgress(
    progressPercent: Int,
    modifier: Modifier = Modifier
) {
    val fraction = (progressPercent / 100f).coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(ShapeFull)
            .background(Color.White.copy(alpha = 0.20f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(3.dp)
                .clip(ShapeFull)
                .background(Accent)
        )
    }
}

/**
 * Animated Watchlist icon: crisp upright Plus <-> Check crossfade + scale morph.
 */
@Composable
fun WatchlistIcon(
    inWatchlist: Boolean,
    tint: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    AnimatedContent(
        targetState = inWatchlist,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(snap()) togetherWith fadeOut(snap())
            } else {
                (fadeIn(animationSpec = tween(Motion.DurationFast)) +
                    scaleIn(initialScale = 0.72f, animationSpec = tween(Motion.DurationFast, easing = Motion.EaseOutQuint)))
                    .togetherWith(
                        fadeOut(animationSpec = tween(Motion.DurationExit)) +
                            scaleOut(targetScale = 0.72f, animationSpec = tween(Motion.DurationExit))
                    )
            }
        },
        label = "WatchlistIconCrossfade",
        modifier = modifier
    ) { active ->
        Icon(
            imageVector = if (active) Icons.Outlined.Check else Icons.Outlined.Add,
            contentDescription = if (active) "Remove from watchlist" else "Add to watchlist",
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * Shared full-screen background scrim (Rule 1.1):
 * - Draws full-screen Haze surface over the home screen container when enabled & supported.
 * - Falls back to dark solid scrim on older Android, low-end devices, or when blur is off.
 * - Tapping the scrim dismisses the sheet.
 */
@Composable
fun SharedScrim(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrimAlpha: Float = 0.76f,
    progress: Float = 1f,
    hazeState: HazeState? = LocalLongPressHazeState.current
) {
    val context = LocalContext.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val resolvedHazeState = hazeState ?: com.kuneplay.app.ui.components.LocalActiveHazeState.current
    val clampedProgress = progress.coerceIn(0f, 1f)
    val isBlurSupported = uiBlurEnabled &&
        !context.isLowEndHardware() &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        resolvedHazeState != null
    val fallbackAlpha = if (isAmoled) 0.90f else 0.85f
    val blurDimAlpha = if (isLiquidGlass) {
        (scrimAlpha * 0.48f).coerceIn(0.28f, 0.44f)
    } else {
        (scrimAlpha * 0.66f).coerceIn(0.42f, 0.60f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = clampedProgress
            }
            .then(
                if (isBlurSupported) {
                    Modifier.hazeEffect(state = resolvedHazeState!!) {
                        backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                        blurRadius = if (isLiquidGlass) {
                            EuthopiarLiquidGlassTokens.OverlayCrystalBlurRadius
                        } else {
                            EuthopiarGlassTokens.AppleFrostBlurRadius
                        }
                        tints = listOf(HazeTint(Color.Black.copy(alpha = blurDimAlpha)))
                        noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.AppleFrostNoiseFactor
                        fallbackTint = HazeTint(Color.Black.copy(alpha = fallbackAlpha))
                    }
                } else {
                    Modifier.background(Color.Black.copy(alpha = fallbackAlpha))
                }
            )
            .pointerInput(Unit) {
                detectTapGestures { onDismiss() }
            }
    )
}

