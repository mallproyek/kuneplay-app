package com.kuneplay.app.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.kuneplay.app.ui.components.LocalActiveHazeState
import com.kuneplay.app.ui.components.LocalHazeMaxSourceZIndex
import dev.chrisbanes.haze.HazeArea
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Returns `true` when [view] belongs to a separate OS window (such as a Compose Dialog,
 * ModalBottomSheet, or Popup) rather than the root Activity window.
 */
internal fun isHostedInSeparateWindow(view: View): Boolean {
    if (view is DialogWindowProvider || view.javaClass.name.contains("Popup")) {
        return true
    }
    return generateSequence(view.parent) { it.parent }
        .any { it is DialogWindowProvider || it.javaClass.name.contains("Popup") }
}

/**
 * Remembers whether the current composition lives inside a separate OS window rather than the
 * root Activity window.
 */
@Composable
internal fun rememberIsHostedInSeparateWindow(): Boolean {
    val view = LocalView.current
    return remember(view) { isHostedInSeparateWindow(view) }
}

@Volatile
private var cachedIsLowEndHardware: Boolean? = null

/**
 * Shared low-end hardware heuristic used to gracefully downgrade heavy backdrop blur
 * to high-contrast calibrated dark fills on RAM-constrained devices.
 * Cached once per process to avoid repeated Binder IPC inside Compose modifiers.
 */
fun Context.isLowEndHardware(): Boolean {
    cachedIsLowEndHardware?.let { return it }
    val result = try {
        val am = applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.isLowRamDevice == true
    } catch (_: Throwable) {
        false
    }
    cachedIsLowEndHardware = result
    return result
}

/**
 * Gold-standard frosted glassmorphism tokens centralized as the sole source of truth for
 * floating navigation, player HUD overlays, modal sheets, dialogs, and popovers.
 */
object EuthopiarGlassTokens {
    val BlurRadius: Dp = 24.dp
    val BlurRadiusCompact: Dp = 18.dp
    val RadiusDialog: Dp = EuthopiarRadii.dialog
    val RadiusSheet: Dp = EuthopiarRadii.sheet
    val RadiusPill: Dp = EuthopiarRadii.pill

    val HairlineWidth: Dp = Dimens.HairlineWidth
    val HairlineBorder: Color = EuthopiarColors.HairlineBorder
    val HairlineDivider: Color = EuthopiarColors.HairlineDivider

    const val ScrimAlpha: Float = 0.65f
    const val NoiseFactor: Float = 0.045f
    const val AppleFrostNoiseFactor: Float = 0.022f

    // Translucent frosted fills when blur material is enabled; opaque fallback when disabled
    val BaseDark: Color = EuthopiarColors.GlassBaseDark
    val TextDark: Color = EuthopiarColors.TextDark

    val SpecularBorderBrush: Brush = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = 0.28f),
            Color.White.copy(alpha = 0.12f),
            Color.White.copy(alpha = 0.18f)
        )
    )

    /** Apple iOS/iPadOS CoreUI silky cloud diffusion radius (`36.dp`) calibrated against Spotlight & Control Center. */
    val AppleFrostBlurRadius: Dp = 36.dp

    /**
     * Apple iOS/iPadOS dark-mode material thickness tiers calibrated for vibrant translucent saturation:
     * keeps underlying blues/teals/artwork hues glowing vividly instead of smothering under chalky grey Overlay.
     */
    enum class AppleHazeMaterial {
        ULTRA_THIN,
        THIN,
        REGULAR,
        THICK
    }

    /**
     * Calibrated 2-layer Apple Spotlight-style dark Haze tint stack:
     * 1. Soft partial-alpha cool vibrancy lift (`Overlay`, preserving backdrop chroma without muddying shadows)
     * 2. Translucent obsidian-quartz tint leaving underlying backdrop hues glowing deeply
     */
    fun appleDarkFillColor(
        material: AppleHazeMaterial,
        isAmoled: Boolean = false
    ): Color = when (material) {
        AppleHazeMaterial.ULTRA_THIN -> if (isAmoled) {
            Color(0xFF0E1017).copy(alpha = 0.24f)
        } else {
            Color(0xFF141824).copy(alpha = 0.18f)
        }
        AppleHazeMaterial.THIN -> if (isAmoled) {
            Color(0xFF0E1017).copy(alpha = 0.36f)
        } else {
            Color(0xFF151924).copy(alpha = 0.28f)
        }
        AppleHazeMaterial.REGULAR -> if (isAmoled) {
            Color(0xFF0C0E14).copy(alpha = 0.66f)
        } else {
            Color(0xFF141720).copy(alpha = 0.56f)
        }
        AppleHazeMaterial.THICK -> if (isAmoled) {
            Color(0xFF090B10).copy(alpha = 0.82f)
        } else {
            Color(0xFF11131B).copy(alpha = 0.74f)
        }
    }

    fun appleDarkTints(
        material: AppleHazeMaterial,
        isAmoled: Boolean = false,
        customFill: Color? = null
    ): List<HazeTint> {
        val overlayColor = when (material) {
            AppleHazeMaterial.ULTRA_THIN -> Color(0xFFC8D2E8).copy(alpha = 0.18f)
            AppleHazeMaterial.THIN -> Color(0xFFC4CEE2).copy(alpha = 0.20f)
            AppleHazeMaterial.REGULAR -> Color(0xFFB4BED2).copy(alpha = 0.20f)
            AppleHazeMaterial.THICK -> Color(0xFFA2ACC0).copy(alpha = 0.16f)
        }
        val fillColor = customFill ?: appleDarkFillColor(material, isAmoled)
        return listOf(
            HazeTint(
                color = overlayColor,
                blendMode = androidx.compose.ui.graphics.BlendMode.Overlay
            ),
            HazeTint(color = fillColor)
        )
    }

    fun cardFill(isAmoled: Boolean): Color =
        if (isAmoled) EuthopiarColors.GlassAmoledBase.copy(alpha = 0.60f)
        else BaseDark.copy(alpha = 0.54f)

    fun chromeFill(isAmoled: Boolean): Color =
        if (isAmoled) EuthopiarColors.GlassAmoledBase.copy(alpha = 0.72f)
        else BaseDark.copy(alpha = 0.66f)

    fun resolveSheetContainerColor(
        isLiquidGlass: Boolean,
        isAmoled: Boolean,
        blurEnabled: Boolean
    ): Color = if (isLiquidGlass && blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        EuthopiarLiquidGlassTokens.sheetWindowFill(isAmoled = isAmoled, blurEnabled = true)
    } else {
        sheetWindowFill(isAmoled = isAmoled, blurEnabled = blurEnabled)
    }

    fun sheetWindowFill(isAmoled: Boolean, blurEnabled: Boolean): Color =
        if (blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (isAmoled) EuthopiarColors.GlassAmoledBase.copy(alpha = 0.66f)
            else BaseDark.copy(alpha = 0.60f)
        } else {
            fallbackFill(isAmoled)
        }

    fun fallbackFill(isAmoled: Boolean): Color =
        if (isAmoled) EuthopiarColors.GlassFallbackAmoled else EuthopiarColors.GlassFallbackDark

    fun backdropBaseColor(isAmoled: Boolean): Color =
        if (isAmoled) EuthopiarColors.AmoledBackground else EuthopiarColors.Background

    // Text colors (delegating to canonical EuthopiarColors)
    val TextWhite96: Color get() = EuthopiarColors.TextWhite96
    val TextWhite82: Color get() = EuthopiarColors.TextWhite82
    val TextWhite72: Color get() = EuthopiarColors.TextWhite72
    val TextWhite54: Color get() = EuthopiarColors.TextWhite54
    val TextWhite42: Color get() = EuthopiarColors.TextWhite42

    // Typography styles (delegating to AppGlassTypography)
    val HeaderTitle: TextStyle get() = AppGlassTypography.sheetTitle
    val HeaderSubtitle: TextStyle get() = AppGlassTypography.sheetSubtitle
    val SectionHeader: TextStyle get() = AppGlassTypography.sectionTitle
    val BodyText: TextStyle get() = AppGlassTypography.body
    val PrimaryButtonText: TextStyle get() = AppGlassTypography.primaryButton
    val SecondaryButtonText: TextStyle get() = AppGlassTypography.secondaryButton
}

internal fun resolveWindowBlurRadiusPx(
    enabled: Boolean,
    dismissing: Boolean,
    requestedBlurPx: Int,
    isLiquidGlass: Boolean
): Int {
    if (!enabled || dismissing || requestedBlurPx <= 0) return 0
    return if (isLiquidGlass) (requestedBlurPx * 0.68f).toInt().coerceAtLeast(30) else requestedBlurPx
}

private fun applyWindowBlurAttributes(window: Window, targetBlurPx: Int) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    Api31WindowBlur.apply(window, targetBlurPx)
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
private object Api31WindowBlur {
    fun apply(window: Window, targetBlurPx: Int) {
        runCatching {
            val lp = window.attributes
            if (targetBlurPx > 0) {
                if (lp.windowAnimations != 0) {
                    window.setWindowAnimations(0)
                }
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setDimAmount(0f)
                window.setBackgroundBlurRadius(targetBlurPx)
                lp.blurBehindRadius = targetBlurPx
                window.attributes = lp
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setBackgroundBlurRadius(0)
                lp.blurBehindRadius = 0
                window.attributes = lp
            }
        }
    }
}

/**
 * Tracks when a Material3 [SheetState] begins dismissing so window blur clears synchronously
 * instead of lingering until the slide-out completes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberIsSheetDismissing(sheetState: SheetState): Boolean {
    var hasOpened by remember(sheetState) { mutableStateOf(false) }
    if (sheetState.targetValue != SheetValue.Hidden || sheetState.currentValue != SheetValue.Hidden) {
        hasOpened = true
    }
    return hasOpened && sheetState.targetValue == SheetValue.Hidden
}

/**
 * Applies OS-level Android 12+ background blur behind standalone Dialog / ModalBottomSheet windows,
 * clearing window blur immediately on [dismissing] or disposal so there is no post-dismiss lag.
 */
@Composable
fun ApplyWindowBlurEffect(
    enabled: Boolean = LocalUiBlurEnabled.current,
    blurRadiusPx: Int = 76,
    dismissing: Boolean = false
) {
    val view = LocalView.current
    val isLowEnd = LocalContext.current.isLowEndHardware()
    val isLiquidGlass = LocalGlassStyle.current == com.kuneplay.app.data.preferences.GlassStyle.LIQUID
    val targetBlurPx = resolveWindowBlurRadiusPx(
        enabled = enabled && !isLowEnd,
        dismissing = dismissing,
        requestedBlurPx = blurRadiusPx,
        isLiquidGlass = isLiquidGlass
    )
    DisposableEffect(view, targetBlurPx) {
        val window = (view.parent as? DialogWindowProvider)?.window
            ?: generateSequence(view.parent) { it.parent }
                .filterIsInstance<DialogWindowProvider>()
                .firstOrNull()?.window
        if (window != null) {
            applyWindowBlurAttributes(window, targetBlurPx)
        }
        onDispose {
            if (window != null) {
                applyWindowBlurAttributes(window, 0)
            }
        }
    }
}

/**
 * Standard modifier for modal glass cards (Dialogs, Popovers & Sheets) adhering to frosted blur material.
 * Automatically honors [LocalUiBlurEnabled], [LocalAmoledMode], API >= 31 gate, and low-end RAM fallback
 * without double-painting opaque fills over the Haze effect.
 */
/**
 * Dedicated Apple-calibrated Haze blur tokens for top-docked headers (`TopHeaderBar`).
 * Uses silky 36dp [AppleFrostBlurRadius] with color-only smoked cool-grey tints (zero `HazeProgressive`
 * brush issues on API 36) paired with bottom-only cool-grey edge illumination.
 */
object EuthopiarHeaderHazeTokens {
    val BlurRadius: Dp = EuthopiarGlassTokens.AppleFrostBlurRadius
    const val NoiseFactor: Float = EuthopiarGlassTokens.AppleFrostNoiseFactor
    val BottomGlowHeight: Dp = 6.dp
    val BottomRimWidth: Dp = 0.75.dp
    const val BottomGlowAlpha: Float = 0.08f
    val BottomGlowColor: Color = Color(0xFF9BA2B2)
    const val ProgressiveFeatherStartIntensity: Float = 1.0f
    const val ProgressiveFeatherEndIntensity: Float = 0.12f

    /** Calibration for diffuse matte appear/disappear motion in Frosted Glass headers. */
    val Motion: HeaderMotionSpec get() = EuthopiarHeaderTokens.FrostedMotion

    fun fallbackColor(isAmoled: Boolean): Color =
        if (isAmoled) EuthopiarColors.GlassAmoledBase.copy(alpha = 0.94f)
        else EuthopiarColors.GlassBaseDark.copy(alpha = 0.88f)

    fun tints(isAmoled: Boolean): List<HazeTint> = listOf(
        HazeTint(
            color = Color(0xFFA6AEBF).copy(alpha = 0.16f),
            blendMode = androidx.compose.ui.graphics.BlendMode.Overlay
        ),
        HazeTint(
            color = if (isAmoled) {
                Color(0xFF0C0E14).copy(alpha = 0.56f)
            } else {
                Color(0xFF151822).copy(alpha = 0.48f)
            }
        )
    )

    /**
     * Kept as a color-only HazeTint list because Brush tints with `HazeProgressive` disable
     * background blur on Android API 36; returns the exact smoked grey [tints] stack.
     */
    fun progressiveTints(isAmoled: Boolean): List<HazeTint> = tints(isAmoled)

    fun bottomRimBrush(isAmoled: Boolean): Brush = Brush.horizontalGradient(
        0.0f to Color(0xFFA8AFBD).copy(alpha = if (isAmoled) 0.12f else 0.16f),
        0.30f to Color(0xFFA8AFBD).copy(alpha = if (isAmoled) 0.24f else 0.30f),
        0.70f to Color(0xFFA8AFBD).copy(alpha = if (isAmoled) 0.20f else 0.26f),
        1.0f to Color(0xFFA8AFBD).copy(alpha = if (isAmoled) 0.10f else 0.14f)
    )
}

enum class GlassSurfaceRole {
    /** Large modal dialogs, alert cards, bottom sheets, and popovers. */
    MODAL_DIALOG,
    /** Compact floating pills, snackbars, and small interactive chips. */
    COMPACT_PILL
}

fun Modifier.euthopiarGlassCard(
    shape: Shape = RoundedCornerShape(EuthopiarGlassTokens.RadiusDialog),
    hazeState: HazeState? = null,
    isAmoled: Boolean? = null,
    borderWidth: Dp = EuthopiarGlassTokens.HairlineWidth,
    borderColor: Color = EuthopiarGlassTokens.HairlineBorder,
    blurRadius: Dp = EuthopiarGlassTokens.AppleFrostBlurRadius,
    useSpecularBrush: Boolean = false,
    cornerRadius: Dp = EuthopiarGlassTokens.RadiusDialog,
    useLiveRefraction: Boolean = false,
    pressProgress: Float = 0f,
    surfaceRole: GlassSurfaceRole = GlassSurfaceRole.MODAL_DIALOG,
    useLocalActiveHaze: Boolean = true
): Modifier = composed {
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val resolvedAmoled = isAmoled ?: LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == com.kuneplay.app.data.preferences.GlassStyle.LIQUID
    val isDialogRole = surfaceRole == GlassSurfaceRole.MODAL_DIALOG
    val inSeparateWindow = rememberIsHostedInSeparateWindow()
    // Never sample Activity-window HazeState across separate OS Dialog/Popup windows (would block
    // ApplyWindowBlurEffect with opaque backdropBaseColor or draw stale/missing window pixels).
    val resolvedHazeState = when {
        inSeparateWindow -> null
        hazeState != null -> hazeState
        useLocalActiveHaze -> LocalActiveHazeState.current
        else -> null
    }
    val maxSourceZIndex = if (inSeparateWindow) null else LocalHazeMaxSourceZIndex.current
    val canDrawAreaFilter = remember(maxSourceZIndex) {
        maxSourceZIndex?.let { limit ->
            { area: HazeArea -> area.zIndex < limit }
        }
    }
    val isLowEnd = LocalContext.current.isLowEndHardware()
    val canUseLiveAgsl = isLiquidGlass &&
        useLiveRefraction &&
        !inSeparateWindow &&
        uiBlurEnabled &&
        !isLowEnd &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        LocalLiquidBackdropController.current != null

    if (canUseLiveAgsl) {
        return@composed this.liquidGlassBackdrop(
            shape = shape,
            cornerRadius = cornerRadius,
            preset = if (isDialogRole) LiquidGlassPreset.FLOATING_CHROME else LiquidGlassPreset.COMPACT_PILL,
            pressProgress = pressProgress
        )
    }

    val fallback = if (inSeparateWindow && uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isLiquidGlass && isDialogRole) {
            EuthopiarLiquidGlassTokens.dialogWindowFill(isAmoled = resolvedAmoled, blurEnabled = true)
        } else {
            EuthopiarGlassTokens.sheetWindowFill(isAmoled = resolvedAmoled, blurEnabled = true)
        }
    } else {
        EuthopiarGlassTokens.fallbackFill(resolvedAmoled)
    }
    val canBlur = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && resolvedHazeState != null
    val resolvedBorderWidth = if (useSpecularBrush && borderWidth <= EuthopiarGlassTokens.HairlineWidth) {
        0.85.dp
    } else {
        borderWidth
    }

    this
        .clip(shape)
        .then(
            if (canBlur) {
                Modifier.hazeEffect(state = resolvedHazeState!!) {
                    if (canDrawAreaFilter != null) {
                        canDrawArea = canDrawAreaFilter
                    }
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(resolvedAmoled)
                    this.blurRadius = when {
                        isLiquidGlass && isDialogRole -> EuthopiarLiquidGlassTokens.DialogCrystalBlurRadius
                        isLiquidGlass -> EuthopiarLiquidGlassTokens.OverlayCrystalBlurRadius
                        else -> blurRadius
                    }
                    tints = when {
                        isLiquidGlass && isDialogRole -> EuthopiarLiquidGlassTokens.dialogHazeTints(resolvedAmoled)
                        isLiquidGlass -> EuthopiarLiquidGlassTokens.crystalHazeTints(
                            isAmoled = resolvedAmoled,
                            variant = LiquidGlassVariant.DARK_CRYSTAL,
                            pressProgress = pressProgress
                        )
                        else -> EuthopiarGlassTokens.appleDarkTints(
                            material = EuthopiarGlassTokens.AppleHazeMaterial.REGULAR,
                            isAmoled = resolvedAmoled
                        )
                    }
                    noiseFactor = when {
                        isLiquidGlass && isDialogRole -> EuthopiarLiquidGlassTokens.DialogCrystalNoiseFactor
                        isLiquidGlass -> EuthopiarLiquidGlassTokens.CrystalNoiseFactor
                        else -> EuthopiarGlassTokens.AppleFrostNoiseFactor
                    }
                    fallbackTint = HazeTint(fallback)
                }
            } else {
                Modifier.background(fallback, shape)
            }
        )
        .then(
            if (isLiquidGlass) {
                if (isDialogRole) {
                    Modifier.liquidGlassDialogEdgeOverlay(
                        shape = shape,
                        isAmoled = resolvedAmoled,
                        lightState = LocalLiquidLightState.current,
                        isSeparateWindow = inSeparateWindow
                    )
                } else {
                    Modifier.liquidGlassButtonEdgeOverlay(
                        shape = shape,
                        isAmoled = resolvedAmoled,
                        pressProgress = pressProgress,
                        lightState = LocalLiquidLightState.current
                    )
                }
            } else {
                Modifier.appleFrostedEdgeIllumination(
                    shape = shape,
                    isAmoled = resolvedAmoled,
                    borderWidth = resolvedBorderWidth,
                    borderColorOverride = if (useSpecularBrush) null else borderColor,
                    showBodySheen = false,
                    showInnerTopGlow = canBlur || inSeparateWindow
                )
            }
        )
}
