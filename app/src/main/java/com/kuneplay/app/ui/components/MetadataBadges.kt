package com.kuneplay.app.ui.components

import android.os.Build
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import java.util.Locale

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import com.kuneplay.app.ui.icons.LucideIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kuneplay.app.core.model.MediaType
import com.kuneplay.app.core.model.ReleaseStatus
import com.kuneplay.app.download.DownloadState
import com.kuneplay.app.ui.theme.*

/**
 * Calm, token-driven badge for metadata tags across Euthopiar.
 * Follows the design system rule: ShapeS, SurfaceHigh background, and AppTypography.badge in TextSecondary.
 * No custom borders, no gold/4K glow.
 */
@Composable
fun FrostedBadge(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = TextSecondary,
    textColor: Color = TextSecondary,
    backgroundColor: Color = SurfaceHigh,
    borderColor: Color = Color.Transparent
) {
    Box(
        modifier = modifier
            .clip(ShapeS)
            .background(backgroundColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(Dimens.HairlineWidth, borderColor, ShapeS)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing2),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null, // decorative - badge text conveys meaning
                    tint = iconTint,
                    modifier = Modifier.size(Dimens.iconXS)
                )
            }
            Text(
                text = text,
                style = AppTypography.badge,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Quality Badge (e.g. "4K", "HD", "HDR").
 * Strictly text-only, ShapeS, SurfaceHigh, TextSecondary, no gold/glow.
 */
@Composable
fun QualityBadge(
    quality: String,
    modifier: Modifier = Modifier
) {
    FrostedBadge(
        text = quality,
        modifier = modifier
    )
}

/**
 * Content Rating Badge (e.g. "TV-MA", "PG-13", "18+").
 */
@Composable
fun ContentRatingBadge(
    contentRating: String,
    modifier: Modifier = Modifier
) {
    FrostedBadge(
        text = contentRating,
        modifier = modifier
    )
}

/**
 * Helper to format release dates into short readable format (e.g. "Oct 31").
 */
fun formatShortReleaseDate(rawDate: String?): String {
    if (rawDate.isNullOrBlank()) return "Soon"
    val clean = rawDate.trim()
    return try {
        val parsed = java.time.LocalDate.parse(clean)
        val month = parsed.month.name.take(3).lowercase(Locale.ROOT)
            .replaceFirstChar { it.titlecase(Locale.ROOT) }
        val day = parsed.dayOfMonth
        "$month $day"
    } catch (_: Exception) {
        val parts = clean.split("-")
        if (parts.size >= 3) {
            val mNum = parts[1].toIntOrNull() ?: 1
            val day = parts[2].toIntOrNull() ?: 1
            val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
            val mStr = months.getOrElse(mNum - 1) { "Soon" }
            "$mStr $day"
        } else {
            clean
        }
    }
}

/**
 * Calm frosted-glass release status pill ("In Cinemas" or "Coming Soon" / date).
 * Static high-contrast chrome without continuous idle animation loops.
 */
@Composable
fun ReleaseStatusBadge(
    status: ReleaseStatus?,
    modifier: Modifier = Modifier,
    releaseDate: String? = null,
    posterUrl: String? = null,
    itemId: String? = null,
    hazeState: HazeState? = null
) {
    if (status != ReleaseStatus.IN_CINEMAS && status != ReleaseStatus.UPCOMING) return

    val context = LocalContext.current
    val isCinemas = status == ReleaseStatus.IN_CINEMAS
    val cardScale = LocalCardScaleMode.current
    val isCompactCard = cardScale == com.kuneplay.app.data.preferences.CardScaleMode.COMPACT
    val pillShape = CircleShape
    val badgePadH = if (isCompactCard) 6.dp else if (cardScale == com.kuneplay.app.data.preferences.CardScaleMode.BALANCED) 7.dp else Dimens.spacing8
    val badgePadV = if (isCompactCard) 2.5.dp else 3.dp
    val badgeTextSp = if (isCompactCard) 9.5.sp else if (cardScale == com.kuneplay.app.data.preferences.CardScaleMode.BALANCED) 10.sp else 10.5.sp
    val dotSize = if (isCompactCard) 5.dp else 5.5.dp
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val isLiquidGlass = com.kuneplay.app.ui.theme.LocalGlassStyle.current == com.kuneplay.app.data.preferences.GlassStyle.LIQUID
    val isUsingHaze = uiBlurEnabled && !isLowEnd && hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val fallbackScrim = EuthopiarGlassTokens.fallbackFill(isAmoled)
    val glassFill = EuthopiarGlassTokens.chromeFill(isAmoled)

    val formattedDate = remember(releaseDate) {
        formatShortReleaseDate(releaseDate)
    }

    val surfaceModifier = modifier
        .clip(pillShape)
        .then(
            if (isUsingHaze) {
                Modifier.hazeEffect(state = hazeState!!) {
                    backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                    blurRadius = if (isLiquidGlass) {
                        com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens.CrystalBlurRadius
                    } else {
                        EuthopiarGlassTokens.AppleFrostBlurRadius
                    }
                    tints = if (isLiquidGlass) {
                        com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens.crystalHazeTints(
                            isAmoled = isAmoled,
                            variant = com.kuneplay.app.ui.theme.LiquidGlassVariant.DARK_CRYSTAL
                        )
                    } else {
                        EuthopiarGlassTokens.appleDarkTints(
                            material = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                            isAmoled = isAmoled
                        )
                    }
                    noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.NoiseFactor
                    fallbackTint = HazeTint(fallbackScrim)
                }
            } else {
                Modifier.background(fallbackScrim)
            }
        )
        .then(
            if (isLiquidGlass) {
                Modifier.liquidGlassButtonEdgeOverlay(
                    shape = pillShape,
                    isAmoled = isAmoled
                )
            } else {
                Modifier.appleFrostedEdgeIllumination(
                    shape = pillShape,
                    isAmoled = isAmoled,
                    borderWidth = 0.85.dp,
                    showBodySheen = isUsingHaze,
                    showInnerTopGlow = isUsingHaze
                )
            }
        )
        .padding(horizontal = badgePadH, vertical = badgePadV)

    Box(
        modifier = surfaceModifier,
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isCompactCard) 3.5.dp else Dimens.spacing4)
        ) {
            if (isCinemas) {
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(EuthopiarColors.Error)
                )
                Text(
                    text = androidx.compose.ui.res.stringResource(com.kuneplay.app.R.string.badge_in_cinemas),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = badgeTextSp,
                        fontWeight = FontWeight.SemiBold,
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Icon(
                    imageVector = LucideIcons.Clock,
                    contentDescription = null,
                    tint = EuthopiarColors.TextWhite88,
                    modifier = Modifier.size(if (isCompactCard) 10.dp else Dimens.iconXS)
                )
                Text(
                    text = if (formattedDate == "Soon") {
                        androidx.compose.ui.res.stringResource(com.kuneplay.app.R.string.badge_coming_soon)
                    } else {
                        formattedDate
                    },
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = badgeTextSp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Formats a concise primary › subserver hierarchy title for source rows and player sheets.
 */
fun formatServerHierarchyTitle(
    primaryServer: String?,
    subServer: String?,
    fallbackName: String
): String {
    val primary = primaryServer?.trim()?.takeIf { it.isNotBlank() }
    val sub = subServer?.trim()?.takeIf { it.isNotBlank() && !it.equals(primary, ignoreCase = true) }
    return when {
        primary != null && sub != null -> "$primary › $sub"
        primary != null -> primary
        else -> fallbackName
    }
}

/**
 * Compact monochrome technical pill for stream metadata (container, codec, HDR, language).
 */
@Composable
fun StreamMetadataPill(
    text: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false
) {
    FrostedBadge(
        text = text,
        textColor = if (emphasized) TextPrimary else TextSecondary,
        backgroundColor = if (emphasized) EuthopiarColors.SurfaceSelected else SurfaceHigh,
        borderColor = if (emphasized) EuthopiarColors.HairlineBorderActive else EuthopiarColors.HairlineBorder,
        modifier = modifier
    )
}
