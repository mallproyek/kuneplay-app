package com.kuneplay.app.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

/**
 * Shared styling constants for frosted-glass floating chrome (FloatingNavbar and Hero "More Details" pill).
 * Delegates blur, noise, specular borders, and AMOLED-aware fallbacks to [EuthopiarGlassTokens].
 */
object GlassDefaults {
    val BlurRadius: Dp = EuthopiarGlassTokens.BlurRadius
    const val TintAlpha: Float = 0.08f
    val TintColor: Color = Color.White.copy(alpha = TintAlpha)
    const val NoiseFactor: Float = EuthopiarGlassTokens.NoiseFactor

    val BorderBrush: Brush = EuthopiarGlassTokens.SpecularBorderBrush

    val NavbarFallbackColor: Color = EuthopiarColors.GlassBaseDark.copy(alpha = 0.88f)
    val NavbarAmoledFallbackColor: Color = EuthopiarColors.GlassAmoledBase.copy(alpha = 0.94f)
    val PillFallbackColor: Color = Color.White.copy(alpha = 0.16f)

    fun navbarFallback(isAmoled: Boolean): Color =
        if (isAmoled) NavbarAmoledFallbackColor else NavbarFallbackColor

    /**
     * Apple-calibrated dark frosted chrome tint stack (2-layer Overlay vibrancy + charcoal fill).
     */
    fun appleNavbarTints(isAmoled: Boolean): List<dev.chrisbanes.haze.HazeTint> =
        EuthopiarGlassTokens.appleDarkTints(
            material = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
            isAmoled = isAmoled
        )

    fun appleChromeTints(
        material: EuthopiarGlassTokens.AppleHazeMaterial,
        isAmoled: Boolean
    ): List<dev.chrisbanes.haze.HazeTint> =
        EuthopiarGlassTokens.appleDarkTints(material = material, isAmoled = isAmoled)
}
