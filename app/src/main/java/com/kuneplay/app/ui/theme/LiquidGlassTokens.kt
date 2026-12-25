package com.kuneplay.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeTint
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Optical geometry presets for Apple Liquid Glass surfaces.
 */
enum class LiquidGlassPreset {
    /** Primary floating navigation bar or bottom capsule (~64dp height, fluid edge lens). */
    FLOATING_CHROME,
    /** Compact floating pills, action buttons, and search/filter chips. */
    COMPACT_PILL,
    /** Vertical tablet/TV navigation rail with tall vertical refraction edges. */
    RAIL,
    /** Top-docked sticky header bar: bends scrolling backdrop light cleanly along its bottom meniscus. */
    HEADER_BAR
}

/**
 * Surface material tone variant for Liquid Glass buttons and capsules.
 */
enum class LiquidGlassVariant {
    /** Clear dark optical crystal (secondary pills, circular icon droplets). */
    DARK_CRYSTAL,
    /** High-prominence pearl liquid crystal (primary CTA like Hero Play while keeping ink legibility). */
    PROMINENT_LIGHT
}

/**
 * Resolved optical shader parameters for a [LiquidGlassPreset].
 */
@Immutable
data class LiquidGlassSpec(
    val refractionHeight: Dp,
    val refractionAmount: Dp,
    val pressRefractionBoost: Dp,
    val opticalBlurRadius: Dp,
    val hardwarePreBlurRadius: Dp = 1.6.dp,
    val dispersion: Float,
    val depthEffect: Float,
    val strokeWidth: Dp,
    val strokeBlurRadius: Dp
)

/**
 * Centralized Apple Liquid Glass design tokens for floating capsules, rails, and interactive buttons.
 * Top-docked headers use dedicated smoked-grey tokens in [EuthopiarHeaderLiquidTokens].
 */
object EuthopiarLiquidGlassTokens {
    // Backdrop Vibrancy ColorMatrix (clean Apple luminance-preserving transmission without oversaturating posters)
    const val VibrancySaturation: Float = 1.20f
    const val VibrancyContrast: Float = 1.04f
    const val VibrancyBrightness: Float = 4f

    // Primary Key Light Direction (~10:30 o'clock overhead-left; paired in shader with 4:30 counter-TIR bounce)
    const val KeyLightDirX: Float = -0.58f
    const val KeyLightDirY: Float = -0.815f
    const val KeyLightFalloff: Float = 1.85f
    const val CounterLightScale: Float = 0.52f
    const val CounterLightFalloff: Float = 2.25f
    const val AmbientPerimeterRim: Float = 0.08f

    // Liquid Glass v2 Tilt-Reactive Specular & Backdrop-Adaptive Optical Constants
    const val TiltLightMaxRadians: Float = 0.34f
    const val AdaptiveBrightDarken: Float = 0.14f
    const val AdaptiveDarkLift: Float = 0.028f
    const val InnerRimColorBleed: Float = 0.22f
    const val CornerSpecularBoost: Float = 0.42f

    // Liquid Glass v2.5 Prismatic Grazing Caustics & Tap Refractive Ripple
    const val PrismaticCausticChrome: Float = 0.20f
    const val PrismaticCausticPill: Float = 0.14f
    const val TapRippleMaxPullPx: Float = 4.2f
    const val TapRippleDurationMs: Int = 340

    // Rim Specular & Overhead Ambient Surface Sheen
    const val HighlightAlphaBaseDark: Float = 0.56f
    const val HighlightAlphaBaseAmoled: Float = 0.48f
    const val HighlightAlphaPressBoost: Float = 0.24f
    const val HighlightAlphaMax: Float = 0.88f
    const val SheenTopAlpha: Float = 0.035f
    const val SheenMidAlpha: Float = 0.010f

    // Interactive Button Radial Touch Glow & Rim Illumination (translucent glass surge, never flat paper)
    const val ButtonCrystalBlurRadiusAlphaTint: Float = 0.22f
    const val PressGlassLiftAlpha: Float = 0.16f
    const val TouchGlowCenterAlpha: Float = 0.46f
    const val TouchGlowMidAlpha: Float = 0.16f
    const val TouchRimBoostAlpha: Float = 0.42f
    const val ProminentLightRestTintAlpha: Float = 0.84f
    const val ProminentLightPressedTintAlpha: Float = 0.92f

    // Optical Glaze Tints (clear dark water-crystal transmission matching iPadOS Liquid Glass)
    val GlazeDark: Color = Color(0xFF14161D).copy(alpha = 0.24f)
    val GlazeAmoled: Color = Color(0xFF0A0C12).copy(alpha = 0.30f)
    val BackdropBaseDark: Color = Color(0xFF101218)
    val BackdropBaseAmoled: Color = Color(0xFF06070B)

    // Crystal optical transmission for inline non-nested buttons (zero Frosted Haze grain in Liquid mode)
    val CrystalBlurRadius: Dp = 2.8.dp
    const val CrystalNoiseFactor: Float = 0f
    val OverlayCrystalBlurRadius: Dp = 8.dp

    // Dedicated Apple Modal / Dialog Liquid Glass tokens (crisp optical crystal clearly distinct from Frosted Haze)
    val DialogCrystalBlurRadius: Dp = 16.dp
    const val DialogCrystalNoiseFactor: Float = 0f
    const val DialogScrimAlpha: Float = 0.48f
    val DialogScrimTint: Color = Color(0xFF04060B)
    const val DialogOverlayLiftAlpha: Float = 0.16f
    const val DialogBodyGlazeDarkAlpha: Float = 0.38f
    const val DialogBodyGlazeAmoledAlpha: Float = 0.48f
    const val DialogWindowFillDarkAlpha: Float = 0.48f
    const val DialogWindowFillAmoledAlpha: Float = 0.56f
    const val SheetWindowFillDarkAlpha: Float = 0.42f
    const val SheetWindowFillAmoledAlpha: Float = 0.50f
    const val DialogRimTopLeftDark: Float = 0.64f
    const val DialogRimTopLeftAmoled: Float = 0.54f
    const val DialogRimSideAlpha: Float = 0.18f
    const val DialogRimBottomRightDark: Float = 0.44f
    const val DialogRimBottomRightAmoled: Float = 0.36f
    const val DialogInnerTopLipAlpha: Float = 0.24f
    const val DialogDomeTopAlpha: Float = 0.06f

    // API 31–32 / Disabled Fallback Haze (preserves Apple clarity when AGSL unavailable)
    val FallbackHazeTint: Color = Color(0xFF0E1016).copy(alpha = 0.38f)
    val FallbackHazeBlur: Dp = 20.dp
    const val FallbackHazeNoise: Float = 0.018f

    // Active Liquid Droplet Indicator Alphas (calm frosted rest -> glowing crystal lens while sliding/pressed)
    const val DropletRestFillAlpha: Float = 0.18f
    const val DropletActiveFillBoost: Float = 0.14f
    const val DropletRimHighlightAlpha: Float = 0.72f
    const val DropletRimLowlightAlpha: Float = 0.26f
    const val DropletUndersideShadowAlpha: Float = 0.20f

    fun crystalHazeTints(
        isAmoled: Boolean,
        variant: LiquidGlassVariant = LiquidGlassVariant.DARK_CRYSTAL,
        pressProgress: Float = 0f
    ): List<HazeTint> {
        val t = pressProgress.coerceIn(0f, 1f)
        return when (variant) {
            LiquidGlassVariant.PROMINENT_LIGHT -> listOf(
                HazeTint(Color.White.copy(alpha = ProminentLightRestTintAlpha + (ProminentLightPressedTintAlpha - ProminentLightRestTintAlpha) * t))
            )
            LiquidGlassVariant.DARK_CRYSTAL -> listOf(
                HazeTint(
                    color = Color(0xFFC4CEE2).copy(alpha = 0.24f + 0.14f * t),
                    blendMode = androidx.compose.ui.graphics.BlendMode.Overlay
                ),
                HazeTint(
                    color = if (isAmoled) {
                        Color(0xFF0B0E16).copy(alpha = (0.28f - 0.08f * t).coerceAtLeast(0.14f))
                    } else {
                        Color(0xFF121622).copy(alpha = (ButtonCrystalBlurRadiusAlphaTint - 0.06f * t).coerceAtLeast(0.12f))
                    }
                )
            )
        }
    }

    fun dialogHazeTints(isAmoled: Boolean): List<HazeTint> = listOf(
        HazeTint(
            color = Color(0xFFBCC8E0).copy(alpha = DialogOverlayLiftAlpha),
            blendMode = androidx.compose.ui.graphics.BlendMode.Overlay
        ),
        HazeTint(
            color = if (isAmoled) {
                Color(0xFF0A0D14).copy(alpha = DialogBodyGlazeAmoledAlpha)
            } else {
                Color(0xFF111520).copy(alpha = DialogBodyGlazeDarkAlpha)
            }
        )
    )

    fun sheetWindowFill(isAmoled: Boolean, blurEnabled: Boolean): Color =
        if (blurEnabled) {
            if (isAmoled) Color(0xFF0A0D14).copy(alpha = SheetWindowFillAmoledAlpha)
            else Color(0xFF121622).copy(alpha = SheetWindowFillDarkAlpha)
        } else {
            if (isAmoled) EuthopiarColors.GlassFallbackAmoled else EuthopiarColors.GlassFallbackDark
        }

    fun dialogWindowFill(isAmoled: Boolean, blurEnabled: Boolean): Color =
        if (blurEnabled) {
            if (isAmoled) Color(0xFF0A0D14).copy(alpha = DialogWindowFillAmoledAlpha)
            else Color(0xFF121622).copy(alpha = DialogWindowFillDarkAlpha)
        } else {
            if (isAmoled) EuthopiarColors.GlassFallbackAmoled else EuthopiarColors.GlassFallbackDark
        }

    fun glazeFill(
        isAmoled: Boolean,
        variant: LiquidGlassVariant = LiquidGlassVariant.DARK_CRYSTAL,
        pressProgress: Float = 0f
    ): Color = when (variant) {
        LiquidGlassVariant.DARK_CRYSTAL -> if (isAmoled) GlazeAmoled else GlazeDark
        LiquidGlassVariant.PROMINENT_LIGHT -> Color.White.copy(
            alpha = ProminentLightRestTintAlpha + (ProminentLightPressedTintAlpha - ProminentLightRestTintAlpha) * pressProgress.coerceIn(0f, 1f)
        )
    }

    fun backdropBaseFill(isAmoled: Boolean): Color = if (isAmoled) BackdropBaseAmoled else BackdropBaseDark

    fun highlightAlpha(isAmoled: Boolean, pressProgress: Float = 0f): Float {
        val base = if (isAmoled) HighlightAlphaBaseAmoled else HighlightAlphaBaseDark
        return (base + HighlightAlphaPressBoost * pressProgress.coerceIn(0f, 1f))
            .coerceAtMost(HighlightAlphaMax)
    }

    fun computeTiltedLightDirection(rollRad: Float, pitchRad: Float): Offset {
        val delta = (rollRad * 0.55f + pitchRad * 0.30f).coerceIn(-TiltLightMaxRadians, TiltLightMaxRadians)
        val c = cos(delta)
        val s = sin(delta)
        val rx = KeyLightDirX * c - KeyLightDirY * s
        val ry = KeyLightDirX * s + KeyLightDirY * c
        val len = hypot(rx, ry).coerceAtLeast(1e-4f)
        return Offset(rx / len, ry / len)
    }

    fun specFor(preset: LiquidGlassPreset): LiquidGlassSpec = when (preset) {
        LiquidGlassPreset.FLOATING_CHROME -> LiquidGlassSpec(
            refractionHeight = 22.dp,
            refractionAmount = 26.dp,
            pressRefractionBoost = 5.0.dp,
            opticalBlurRadius = 11.dp,
            hardwarePreBlurRadius = 1.8.dp,
            dispersion = 0.22f,
            depthEffect = 0.26f,
            strokeWidth = 0.90.dp,
            strokeBlurRadius = 0.38.dp
        )
        LiquidGlassPreset.COMPACT_PILL -> LiquidGlassSpec(
            refractionHeight = 14.dp,
            refractionAmount = 16.dp,
            pressRefractionBoost = 3.5.dp,
            opticalBlurRadius = 8.5.dp,
            hardwarePreBlurRadius = 1.6.dp,
            dispersion = 0.16f,
            depthEffect = 0.20f,
            strokeWidth = 0.85.dp,
            strokeBlurRadius = 0.34.dp
        )
        LiquidGlassPreset.RAIL -> LiquidGlassSpec(
            refractionHeight = 20.dp,
            refractionAmount = 24.dp,
            pressRefractionBoost = 4.0.dp,
            opticalBlurRadius = 11.dp,
            hardwarePreBlurRadius = 2.0.dp,
            dispersion = 0.19f,
            depthEffect = 0.24f,
            strokeWidth = 0.90.dp,
            strokeBlurRadius = 0.38.dp
        )
        LiquidGlassPreset.HEADER_BAR -> LiquidGlassSpec(
            refractionHeight = 20.dp,
            refractionAmount = 24.dp,
            pressRefractionBoost = 0.dp,
            opticalBlurRadius = 11.dp,
            hardwarePreBlurRadius = 2.2.dp,
            dispersion = 0.16f,
            depthEffect = 0.16f,
            strokeWidth = 0.85.dp,
            strokeBlurRadius = 0.34.dp
        )
    }
}

/**
 * Dedicated Liquid Glass tokens for top-docked header bars (`TopHeaderBar`).
 * Uses a smoked cool-grey tint and bottom-directed (`0, +1`) grey specular meniscus rim (zero catchlight
 * along `y = 0`) paired with subtle bottom-edge optical refraction and clear water-glass diffusion.
 */
object EuthopiarHeaderLiquidTokens {
    val Preset: LiquidGlassPreset = LiquidGlassPreset.HEADER_BAR
    val GlazeDark: Color = Color(0xFF161922).copy(alpha = 0.26f)
    val GlazeAmoled: Color = Color(0xFF0D0F16).copy(alpha = 0.32f)
    val BackdropBaseDark: Color = Color(0xFF101218)
    val BackdropBaseAmoled: Color = Color(0xFF06070B)
    val RimColor: Color = Color(0xFFB4BCCB)
    val BottomSheenColor: Color = Color(0xFF9EA6B6).copy(alpha = 0.05f)
    const val BottomRimAlphaDark: Float = 0.38f
    const val BottomRimAlphaAmoled: Float = 0.32f
    const val BottomRimFalloff: Float = 1.65f

    /** Calibration for optical meniscus appear/disappear motion in Liquid Glass headers. */
    val Motion: HeaderMotionSpec get() = EuthopiarHeaderTokens.LiquidMotion

    fun glazeFill(isAmoled: Boolean): Color = if (isAmoled) GlazeAmoled else GlazeDark

    fun backdropBaseFill(isAmoled: Boolean): Color = if (isAmoled) BackdropBaseAmoled else BackdropBaseDark

    fun rimAlpha(isAmoled: Boolean): Float = if (isAmoled) BottomRimAlphaAmoled else BottomRimAlphaDark
}
