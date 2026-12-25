package com.kuneplay.app.ui.onboarding

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarRadii
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.liquidGlassButtonEdgeOverlay
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Onboarding Design Tokens & Atmosphere.
 * Delegates canonical colors, glass fills, hairlines, and radii to [ui/theme/].
 */
object OnboardingTokens {
    val DarkBackground: Color get() = EuthopiarColors.Background
    val AmoledBackground: Color get() = EuthopiarColors.AmoledBackground

    val GlassFill: Color = Color.White.copy(alpha = 0.07f)
    val GlassFillPressed: Color get() = EuthopiarColors.SurfaceElevated
    val GlassFallbackFill: Color get() = EuthopiarColors.GlassFallbackDark
    val GlassHairlineBorder: Color get() = EuthopiarColors.HairlineBorder
    val HairlineDivider: Color get() = EuthopiarColors.HairlineDivider

    // Soft Haze Atmosphere Blobs (delegating to canonical EuthopiarColors ambient tones)
    val HazeIndigo: Color get() = EuthopiarColors.AmbientIndigo
    val HazeRose: Color get() = EuthopiarColors.AmbientRose
    val HazeTeal: Color get() = EuthopiarColors.AmbientTeal

    val TextDarkButton: Color get() = EuthopiarColors.TextDark
    val TextMuted55: Color get() = EuthopiarColors.TextWhite54
    val TextMuted50: Color get() = EuthopiarColors.TextWhite54
    val TextMuted45: Color get() = EuthopiarColors.TextWhite45
    val TextMuted70: Color get() = EuthopiarColors.TextWhite72
    val TextWhite90: Color get() = EuthopiarColors.TextWhite88
    val TextWhite18: Color = Color.White.copy(alpha = 0.18f)

    val HairlineWidth: Dp get() = Dimens.HairlineWidth
}

/**
 * Draws the persistent background behind onboarding content.
 * Normal dark mode: near-black page background plus soft blurred haze blobs
 * that animate gently only when neither AMOLED nor [LocalReduceMotion] is active.
 * AMOLED mode: pure #000000 and ambient haze blobs are completely OFF.
 */
@Composable
fun Modifier.onboardingBackground(isAmoled: Boolean = LocalAmoledMode.current): Modifier {
    val reduceMotion = LocalReduceMotion.current
    val shouldDrift = !isAmoled && !reduceMotion

    val drift1: Float
    val drift2: Float
    if (shouldDrift) {
        val infiniteTransition = rememberInfiniteTransition(label = "onboardingAmbientHaze")
        val animatedDrift1 by infiniteTransition.animateFloat(
            initialValue = -16f,
            targetValue = 18f,
            animationSpec = infiniteRepeatable(
                animation = tween(26000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "hazeDrift1",
        )
        val animatedDrift2 by infiniteTransition.animateFloat(
            initialValue = 14f,
            targetValue = -16f,
            animationSpec = infiniteRepeatable(
                animation = tween(30000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "hazeDrift2",
        )
        drift1 = animatedDrift1
        drift2 = animatedDrift2
    } else {
        drift1 = 0f
        drift2 = 0f
    }

    val baseColor = if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background

    return this
        .background(baseColor)
        .drawBehind {
            if (!isAmoled) {
                val maxDim = maxOf(size.width, size.height)

                // 1. Soft Muted Indigo Haze Blob near Upper-Right
                drawRect(
                    brush = Brush.radialGradient(
                        0.00f to OnboardingTokens.HazeIndigo.copy(alpha = 0.24f),
                        0.28f to OnboardingTokens.HazeIndigo.copy(alpha = 0.14f),
                        0.58f to OnboardingTokens.HazeIndigo.copy(alpha = 0.05f),
                        0.82f to OnboardingTokens.HazeIndigo.copy(alpha = 0.01f),
                        1.00f to Color.Transparent,
                        center = Offset(size.width * 0.90f + drift1, size.height * 0.15f + drift2),
                        radius = maxDim * 1.10f,
                    ),
                )

                // 2. Soft Muted Rose Haze Blob near Lower-Left
                drawRect(
                    brush = Brush.radialGradient(
                        0.00f to OnboardingTokens.HazeRose.copy(alpha = 0.20f),
                        0.28f to OnboardingTokens.HazeRose.copy(alpha = 0.12f),
                        0.58f to OnboardingTokens.HazeRose.copy(alpha = 0.04f),
                        0.82f to OnboardingTokens.HazeRose.copy(alpha = 0.01f),
                        1.00f to Color.Transparent,
                        center = Offset(size.width * 0.10f + drift2, size.height * 0.80f + drift1),
                        radius = maxDim * 1.05f,
                    ),
                )

                // 3. Subtle Muted Teal Haze Blob near Center-Left
                drawRect(
                    brush = Brush.radialGradient(
                        0.00f to OnboardingTokens.HazeTeal.copy(alpha = 0.18f),
                        0.32f to OnboardingTokens.HazeTeal.copy(alpha = 0.09f),
                        0.62f to OnboardingTokens.HazeTeal.copy(alpha = 0.03f),
                        1.00f to Color.Transparent,
                        center = Offset(size.width * 0.20f + drift1, size.height * 0.40f - drift2),
                        radius = maxDim * 0.90f,
                    ),
                )
            }
        }
}

/**
 * Standard frosted glass surface helper for onboarding controls & overlays.
 * Honors [LocalUiBlurEnabled], [LocalAmoledMode], [Context.isLowEndHardware], and API >= 31.
 */
fun Modifier.onboardingGlassSurface(
    shape: Shape,
    hazeState: HazeState? = null,
    isAmoled: Boolean = false,
    customFill: Color? = null,
    fallbackFill: Color? = null,
    borderAlpha: Float = 0.16f,
): Modifier = composed {
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val resolvedAmoled = isAmoled || LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val isLowEnd = LocalContext.current.isLowEndHardware()
    val resolvedFallback = fallbackFill ?: EuthopiarGlassTokens.fallbackFill(resolvedAmoled)
    val explicitTintOverride = customFill?.takeIf {
        it != OnboardingTokens.GlassFill && it != Color(0xCC0D1017)
    }
    val canBlur = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null

    this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(resolvedAmoled)
                    blurRadius = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.CrystalBlurRadius
                    } else {
                        EuthopiarGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.crystalHazeTints(
                            isAmoled = resolvedAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL
                        )
                    } else {
                        EuthopiarGlassTokens.appleDarkTints(
                            material = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                            isAmoled = resolvedAmoled,
                            customFill = explicitTintOverride
                        )
                    }
                    noiseFactor = if (isLiquidGlass) {
                        EuthopiarLiquidGlassTokens.CrystalNoiseFactor
                    } else {
                        EuthopiarGlassTokens.AppleFrostNoiseFactor
                    }
                    fallbackTint = HazeTint(resolvedFallback)
                }
            } else {
                Modifier.background(resolvedFallback, shape)
            },
        )
        .then(
            if (isLiquidGlass) {
                Modifier.liquidGlassButtonEdgeOverlay(
                    shape = shape,
                    isAmoled = resolvedAmoled
                )
            } else {
                Modifier.border(
                    width = Dimens.HairlineWidth,
                    color = Color.White.copy(alpha = borderAlpha),
                    shape = shape,
                )
            }
        )
}

/**
 * Backward compatibility extension for existing callers.
 */
fun Modifier.onboardingTwilightBackground(): Modifier = this.drawBehind {
    drawRect(color = EuthopiarColors.Background)
}

/**
 * Directional vertical specular glass sheen border for floating cards.
 */
fun Modifier.onboardingCardBorder(
    cornerRadius: Dp = EuthopiarRadii.card,
    strokeWidth: Dp = Dimens.HairlineWidth,
): Modifier = border(
    width = strokeWidth,
    color = EuthopiarColors.HairlineBorder,
    shape = RoundedCornerShape(cornerRadius),
)
