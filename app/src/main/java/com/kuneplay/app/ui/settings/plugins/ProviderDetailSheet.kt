package com.kuneplay.app.ui.settings.plugins

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.core.model.PluginManifest
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.components.LocalActiveHazeState
import com.kuneplay.app.ui.settings.PluginManagerViewModel
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeCard
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.ShapeSheet
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.tabularNumbers

/**
 * Screen 3: Provider Detail Bottom Sheet.
 * High-performance frosted glass sheet with spring physics, full description with expander,
 * supported types chips, provider health latency probe, and pinned monochrome action button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderDetailSheet(
    plugin: PluginManifest,
    isInstalled: Boolean,
    isInstalling: Boolean,
    isTesting: Boolean,
    health: PluginManagerViewModel.PluginHealth?,
    onTest: () -> Unit,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER") hazeState: dev.chrisbanes.haze.HazeState? = null
) {
    val haptic = LocalHapticFeedback.current
    val isAmoled = LocalAmoledMode.current
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val reduceMotion = LocalReduceMotion.current
    val isLowEnd = LocalContext.current.isLowEndHardware()
    val effectiveBlur = uiBlurEnabled && !isLowEnd

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isDescriptionExpanded by remember { mutableStateOf(false) }
    var showUninstallConfirm by remember { mutableStateOf(false) }

    val containerBg = EuthopiarGlassTokens.resolveSheetContainerColor(
        isLiquidGlass = isLiquidGlass,
        isAmoled = isAmoled,
        blurEnabled = effectiveBlur
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = Dimens.maxSheetWidth,
        shape = ShapeSheet,
        containerColor = containerBg,
        tonalElevation = 0.dp,
        scrimColor = if (isLiquidGlass) Color.Black.copy(alpha = 0.42f) else Color.Black.copy(alpha = EuthopiarGlassTokens.ScrimAlpha),
        dragHandle = {
            com.kuneplay.app.ui.components.EuthopiarSheetDragHandle(
                isLiquidGlass = isLiquidGlass,
                isAmoled = isAmoled
            )
        }
    ) {
        com.kuneplay.app.ui.components.IsolateSeparateWindowOverlayLocals {
        val isDismissingSheet = com.kuneplay.app.ui.theme.rememberIsSheetDismissing(sheetState)
        ApplyWindowBlurEffect(enabled = effectiveBlur, dismissing = isDismissingSheet)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing20, baseEnd = Dimens.spacing20, includeRailClearance = false)
                .padding(vertical = Dimens.spacing8)
        ) {
            // Scrollable Content
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing16)
            ) {
                // Header: 52dp glass tile with 24dp outline icon, Name 26sp medium, Meta line
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing16),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .pluginsRowGlass(shape = ShapeCard),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Extension,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.90f),
                            modifier = Modifier.size(Dimens.iconL)
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                    ) {
                        Text(
                            text = plugin.name,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                color = Color.White,
                                fontSize = 24.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        val authorStr = if (plugin.author.isNotBlank()) " by ${plugin.author}" else ""
                        val versionStr = "v${plugin.versionName.ifBlank { plugin.version.toString() }}$authorStr"
                        Text(
                            text = versionStr,
                            style = AppGlassTypography.caption.tabularNumbers().copy(
                                color = PluginsGlassTokens.TextSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Description (Clamped to 6 lines with More/Less expander)
                if (plugin.description.isNotBlank()) {
                    Column(
                        modifier = Modifier.animateContentSize(
                            animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.84f, stiffness = 400f)
                        ),
                        verticalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                    ) {
                        Text(
                            text = plugin.description,
                            style = AppGlassTypography.body.copy(color = PluginsGlassTokens.TextSheetBody),
                            maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 6,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (plugin.description.length > 200) {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                    .pluginsPressable(scaleDown = 0.98f) {
                                        isDescriptionExpanded = !isDescriptionExpanded
                                    },
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = if (isDescriptionExpanded) "Show less" else "More",
                                    style = AppTypography.labelLarge.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White
                                    )
                                )
                            }
                        }
                    }
                }

                // Supports Section
                if (plugin.supportedTypes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                        Text(
                            text = "Supports",
                            style = AppGlassTypography.sectionLabel
                        )

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                            verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                        ) {
                            plugin.supportedTypes.forEach { type ->
                                Box(
                                    modifier = Modifier
                                        .height(28.dp)
                                        .clip(ShapeS)
                                        .background(PluginsGlassTokens.GlassFill)
                                        .border(
                                            PluginsGlassTokens.HairlineWidth,
                                            PluginsGlassTokens.HairlineBorder,
                                            ShapeS
                                        )
                                        .padding(horizontal = Dimens.spacing12),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = type,
                                        style = AppTypography.labelMedium.copy(color = Color.White),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Provider Health Latency Probe Row
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                    PluginsHairlineDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = Dimens.minTouchTarget),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = Dimens.spacing12),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Speed,
                                contentDescription = null,
                                tint = EuthopiarColors.TextWhite72,
                                modifier = Modifier.size(Dimens.iconM)
                            )

                            if (health != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                                ) {
                                    if (health.isWorking) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.85f),
                                            modifier = Modifier.size(Dimens.iconS)
                                        )
                                        Text(
                                            text = health.message,
                                            style = AppTypography.bodySmall.tabularNumbers().copy(
                                                fontWeight = FontWeight.Normal,
                                                color = Color.White.copy(alpha = 0.85f)
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.ErrorOutline,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.60f),
                                            modifier = Modifier.size(Dimens.iconS)
                                        )
                                        Text(
                                            text = "Not responding",
                                            style = AppTypography.bodySmall.copy(
                                                fontWeight = FontWeight.Normal,
                                                color = Color.White.copy(alpha = 0.60f)
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "Diagnostic probe",
                                    style = AppTypography.bodySmall.copy(
                                        fontWeight = FontWeight.Normal,
                                        color = EuthopiarColors.TextWhite72
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Test / Retest Button (48dp touch wrapper)
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = Dimens.minTouchTarget)
                                .pluginsPressable(enabled = !isTesting, scaleDown = 0.98f) {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                    onTest()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(PluginsGlassTokens.GlassFill)
                                    .border(
                                        PluginsGlassTokens.HairlineWidth,
                                        PluginsGlassTokens.HairlineBorder,
                                        CircleShape
                                    )
                                    .padding(horizontal = Dimens.spacing12),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(Dimens.iconXS),
                                        strokeWidth = 2.dp,
                                        color = Color.White
                                    )
                                } else {
                                    Text(
                                        text = if (health != null) "Retest" else "Test",
                                        style = AppTypography.labelMedium.copy(color = Color.White),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    PluginsHairlineDivider()
                }

                Spacer(modifier = Modifier.height(Dimens.spacing4))
            }

            // Pinned Bottom Action Button
            Crossfade(
                targetState = isInstalled,
                animationSpec = if (reduceMotion) snap() else tween(durationMillis = Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint),
                label = "providerActionCrossfade",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.spacing12)
            ) { installed ->
                if (installed) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.buttonHeight)
                            .clip(CircleShape)
                            .background(PluginsGlassTokens.GlassFill)
                            .border(
                                PluginsGlassTokens.HairlineWidth,
                                PluginsGlassTokens.HairlineBorder,
                                CircleShape
                            )
                            .pluginsPressable(scaleDown = 0.98f, onClick = { showUninstallConfirm = true }),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                            Text(
                                text = "Uninstall provider",
                                style = AppGlassTypography.secondaryButton.copy(color = Color.White),
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(Dimens.buttonHeight)
                            .clip(CircleShape)
                            .background(Color.White)
                            .pluginsPressable(enabled = !isInstalling, scaleDown = 0.98f, onClick = onInstall),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isInstalling) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(Dimens.iconS),
                                    strokeWidth = 2.dp,
                                    color = PluginsGlassTokens.TextDark
                                )
                                Text(
                                    text = "Installing...",
                                    style = AppGlassTypography.primaryButton,
                                    maxLines = 1
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    tint = PluginsGlassTokens.TextDark,
                                    modifier = Modifier.size(Dimens.iconM)
                                )
                                Text(
                                    text = "Install provider",
                                    style = AppGlassTypography.primaryButton,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showUninstallConfirm) {
        PluginsSharedGlassDialog(
            title = "Uninstall ${plugin.name}?",
            message = "This provider will be removed from your stream aggregator and will no longer query for links.",
            confirmText = "Uninstall",
            dismissText = "Cancel",
            onConfirm = {
                showUninstallConfirm = false
                onUninstall()
            },
            onDismiss = { showUninstallConfirm = false },
            itemPreview = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .pluginsRowGlass(shape = RoundedCornerShape(PluginsGlassTokens.RadiusIcon))
                        .padding(Dimens.spacing12),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = plugin.name,
                            style = AppTypography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "v${plugin.versionName.ifBlank { plugin.version.toString() }}",
                            style = AppGlassTypography.caption.tabularNumbers().copy(
                                color = PluginsGlassTokens.TextSecondary
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        )
    }
}

