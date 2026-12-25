package com.kuneplay.app.ui.theme

import android.app.Activity
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.core.view.WindowCompat
import com.kuneplay.app.data.preferences.AppFontManager
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.preferences.PreferencesRepository
import com.kuneplay.app.data.preferences.TypographyPreferencesState
import com.kuneplay.app.ui.util.findActivity
import kotlinx.coroutines.flow.flowOf

private val DarkColorScheme = darkColorScheme(
    primary = TextPrimary,
    onPrimary = Background,
    primaryContainer = SurfaceHigh,
    onPrimaryContainer = TextPrimary,
    secondary = TextPrimary,
    onSecondary = Background,
    secondaryContainer = SurfaceLow,
    onSecondaryContainer = TextPrimary,
    tertiary = Accent,
    background = Background,
    onBackground = TextPrimary,
    surface = SurfaceLow,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceMid,
    onSurfaceVariant = TextSecondary,
    outline = Outline,
    error = Error
)

fun androidx.compose.material3.ColorScheme.toAmoled(): androidx.compose.material3.ColorScheme {
    return this.copy(
        background = androidx.compose.ui.graphics.Color.Black,
        surface = androidx.compose.ui.graphics.Color.Black,
        surfaceVariant = androidx.compose.ui.graphics.Color(0xFF0A0A0A)
    )
}

@Composable
fun rememberReduceMotion(): Boolean = LocalReduceMotion.current

@Composable
fun EuthopiarTheme(
    amoled: Boolean? = null,
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val context = LocalContext.current

    val userReduceMotion by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).reduceMotion
        } catch (_: Exception) {
            flowOf(false)
        }
    }.collectAsState(initial = false)

    val systemReduceMotion = remember(context) {
        try {
            val durationScale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            val transitionScale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.TRANSITION_ANIMATION_SCALE,
                1f
            )
            durationScale == 0f || transitionScale == 0f
        } catch (_: Exception) {
            false
        }
    }

    val reduceMotion = userReduceMotion || systemReduceMotion

    val preferenceAmoled by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).amoledMode
        } catch (_: Exception) {
            flowOf(true)
        }
    }.collectAsState(initial = true)

    val preferenceUiBlur by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).uiBlurEnabled
        } catch (_: Exception) {
            flowOf(true)
        }
    }.collectAsState(initial = true)

    val preferenceGlassStyle by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).glassStyle
        } catch (_: Exception) {
            flowOf(GlassStyle.LIQUID)
        }
    }.collectAsState(initial = GlassStyle.LIQUID)

    val preferenceHapticsEnabled by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).hapticFeedbackEnabled
        } catch (_: Exception) {
            flowOf(true)
        }
    }.collectAsState(initial = true)

    val initialTypographyState = remember(context) {
        try {
            AppFontManager.readSyncState(context.applicationContext)
        } catch (_: Exception) {
            TypographyPreferencesState()
        }
    }
    val typographyState by remember(context) {
        try {
            PreferencesRepository.getInstance(context.applicationContext).typographyState
        } catch (_: Exception) {
            flowOf(initialTypographyState)
        }
    }.collectAsState(initial = initialTypographyState)

    remember(typographyState) {
        try {
            AppFontManager.applyTypography(context.applicationContext, typographyState)
        } catch (_: Exception) {
            false
        }
    }

    val baseDensity = LocalDensity.current
    val effectiveDensity = remember(baseDensity, typographyState.textScale, typographyState.displayNormalizeEnabled) {
        val sysScale = if (typographyState.displayNormalizeEnabled) {
            baseDensity.fontScale.coerceIn(0.92f, 1.15f)
        } else {
            baseDensity.fontScale.coerceIn(0.85f, 1.6f)
        }
        Density(
            density = baseDensity.density,
            fontScale = (sysScale * typographyState.textScale.factor).coerceIn(0.82f, 1.65f)
        )
    }
    // Observe fontGeneration so MaterialTheme.typography recomputes live on font switch.
    val windowDimensions = rememberWindowDimensions()
    val fontGen = AppFontRuntime.fontGeneration
    val resolvedTypography = remember(windowDimensions.isTV, fontGen) {
        AdaptiveTypography.getTypography(windowDimensions.isTV)
    }

    val platformHaptics = LocalHapticFeedback.current
    val effectiveHaptics = remember(preferenceHapticsEnabled, platformHaptics) {
        if (preferenceHapticsEnabled) {
            platformHaptics
        } else {
            object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
            }
        }
    }

    val isAmoled = amoled ?: preferenceAmoled
    val colorScheme = if (isAmoled) DarkColorScheme.toAmoled() else DarkColorScheme

    val surfaces = remember(isAmoled, preferenceUiBlur) {
        if (isAmoled) {
            AppSurfaces(
                scrim = androidx.compose.ui.graphics.Color(0xCC000000),
                glassTint = if (preferenceUiBlur) androidx.compose.ui.graphics.Color(0xA607080C) else androidx.compose.ui.graphics.Color(0xF0050507),
                outline = androidx.compose.ui.graphics.Color(0x33FFFFFF),
                isAmoled = true
            )
        } else {
            AppSurfaces(
                scrim = OverlayScrim,
                glassTint = if (preferenceUiBlur) GlassSurfaceNavbar else androidx.compose.ui.graphics.Color(0xEC101219),
                outline = Outline,
                isAmoled = false
            )
        }
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false
            }
        }
    }

    CompositionLocalProvider(
        LocalReduceMotion provides reduceMotion,
        LocalAmoledMode provides isAmoled,
        LocalUiBlurEnabled provides preferenceUiBlur,
        LocalGlassStyle provides preferenceGlassStyle,
        LocalHapticFeedbackEnabled provides preferenceHapticsEnabled,
        LocalHapticFeedback provides effectiveHaptics,
        LocalAppSurfaces provides surfaces,
        LocalWindowDimensions provides windowDimensions,
        LocalDensity provides effectiveDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = resolvedTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
