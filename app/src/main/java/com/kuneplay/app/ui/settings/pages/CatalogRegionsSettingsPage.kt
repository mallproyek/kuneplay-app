package com.kuneplay.app.ui.settings.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kuneplay.app.core.model.ContentRegionPreset
import com.kuneplay.app.ui.settings.components.OpenSettingsSectionHeader
import com.kuneplay.app.ui.settings.components.SettingsScaffold
import com.kuneplay.app.ui.settings.components.SettingsTokens
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers

private data class CatalogRegionGroup(
    val title: String,
    val presets: List<ContentRegionPreset>
)

private val CatalogRegionGroups = listOf(
    CatalogRegionGroup(
        title = "Worldwide",
        presets = listOf(ContentRegionPreset.GLOBAL)
    ),
    CatalogRegionGroup(
        title = "India",
        presets = listOf(
            ContentRegionPreset.INDIA_ALL,
            ContentRegionPreset.NORTH_INDIA_HINDI,
            ContentRegionPreset.SOUTH_INDIA_ALL,
            ContentRegionPreset.SOUTH_INDIA_TELUGU,
            ContentRegionPreset.SOUTH_INDIA_TAMIL,
            ContentRegionPreset.SOUTH_INDIA_MALAYALAM,
            ContentRegionPreset.SOUTH_INDIA_KANNADA
        )
    ),
    CatalogRegionGroup(
        title = "East & Southeast Asia",
        presets = listOf(
            ContentRegionPreset.SOUTH_KOREA,
            ContentRegionPreset.JAPAN,
            ContentRegionPreset.CHINESE,
            ContentRegionPreset.THAILAND,
            ContentRegionPreset.INDONESIA
        )
    ),
    CatalogRegionGroup(
        title = "Americas & Middle East",
        presets = listOf(
            ContentRegionPreset.UNITED_STATES,
            ContentRegionPreset.SPANISH_LATAM,
            ContentRegionPreset.BRAZIL,
            ContentRegionPreset.ARABIC_MENA
        )
    ),
    CatalogRegionGroup(
        title = "Europe & Turkey",
        presets = listOf(
            ContentRegionPreset.UNITED_KINGDOM,
            ContentRegionPreset.SPAIN,
            ContentRegionPreset.FRANCE,
            ContentRegionPreset.GERMANY,
            ContentRegionPreset.ITALY,
            ContentRegionPreset.NORDIC,
            ContentRegionPreset.TURKEY
        )
    )
)

@Composable
fun CatalogRegionsSettingsPage(
    onBack: () -> Unit,
    viewModel: AppearanceSettingsViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current
    val selectedPresets by viewModel.contentRegionPresets.collectAsState()
    var searchQuery by remember { mutableStateOf("") }

    val atMax = selectedPresets.size >= ContentRegionPreset.MAX_SELECTED_REGIONS
    val isCustomized = selectedPresets != listOf(ContentRegionPreset.GLOBAL)
    val trimmedQuery = searchQuery.trim()

    val filteredPresets = remember(trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            emptyList()
        } else {
            val q = trimmedQuery.lowercase()
            ContentRegionPreset.entries.filter { preset ->
                preset.displayName.lowercase().contains(q) ||
                    preset.cleanName.lowercase().contains(q) ||
                    preset.subtitle.lowercase().contains(q) ||
                    preset.countryGroup.lowercase().contains(q) ||
                    ContentRegionPreset.shortCode(preset).lowercase().contains(q)
            }
        }
    }

    SettingsScaffold(
        title = "Catalog regions",
        onBack = onBack,
        modifier = modifier
    ) { _ ->
        // Concise explanatory lead & live slot counter
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Blend up to ${ContentRegionPreset.MAX_SELECTED_REGIONS} regions on Home without adding extra rows.",
                style = AppGlassTypography.body.copy(
                    fontSize = 13.sp,
                    color = SettingsTokens.TextWhite54
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )
            Text(
                text = "${selectedPresets.size}/${ContentRegionPreset.MAX_SELECTED_REGIONS}",
                style = AppTypography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = if (atMax) Color.White else SettingsTokens.TextWhite72
                ).tabularNumbers()
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Active blend strip (removable pills + quiet reset action)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(
                    animationSpec = if (reduceMotion) snap() else tween(Motion.DurationMicro, easing = Motion.EaseOutQuint)
                )
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            selectedPresets.forEach { preset ->
                val canRemove = selectedPresets.size > 1
                Row(
                    modifier = Modifier
                        .clip(ShapeFull)
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(SettingsTokens.HairlineWidth, Color.White.copy(alpha = 0.24f), ShapeFull)
                        .then(
                            if (canRemove) {
                                Modifier.adaptiveGlassPressable(
                                    liquidSwellScale = 1.04f,
                                    frostedScaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                    role = Role.Button,
                                    onClickLabel = "Remove ${preset.cleanName}",
                                    onClick = {
                                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                        viewModel.toggleContentRegionPreset(preset)
                                    }
                                )
                            } else {
                                Modifier
                            }
                        )
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = preset.cleanName,
                        style = AppTypography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        ),
                        maxLines = 1
                    )
                    if (canRemove) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Remove ${preset.cleanName}",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isCustomized,
                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(Motion.DurationMicro)),
                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(Motion.DurationMicro))
            ) {
                Box(
                    modifier = Modifier
                        .clip(ShapeFull)
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClickLabel = "Reset to Global",
                            onClick = {
                                try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                                viewModel.setContentRegionPresets(listOf(ContentRegionPreset.GLOBAL))
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Reset",
                        style = AppTypography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            color = SettingsTokens.TextWhite54
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Quiet inline search filter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(ShapeM)
                .background(EuthopiarColors.SurfaceSubtle)
                .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, ShapeM)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = SettingsTokens.TextWhite54,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search countries or languages",
                        style = AppTypography.bodyMedium.copy(
                            fontSize = 14.sp,
                            color = SettingsTokens.TextWhite42
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    cursorBrush = SolidColor(Color.White),
                    textStyle = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.sp,
                        color = SettingsTokens.TextWhite96
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (searchQuery.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .pressable(
                            scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                            role = Role.Button,
                            onClickLabel = "Clear search",
                            onClick = { searchQuery = "" }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear search",
                        tint = SettingsTokens.TextWhite72,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (trimmedQuery.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            if (filteredPresets.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No regions match \"$trimmedQuery\"",
                        style = AppTypography.bodyMedium.copy(color = SettingsTokens.TextWhite72)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(ShapeFull)
                            .background(EuthopiarColors.SurfaceSubtle)
                            .border(SettingsTokens.HairlineWidth, SettingsTokens.HairlineBorder, ShapeFull)
                            .pressable(
                                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                                role = Role.Button,
                                onClick = { searchQuery = "" }
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Clear filter",
                            style = AppTypography.labelSmall.copy(color = Color.White)
                        )
                    }
                }
            } else {
                OpenSettingsSectionHeader(title = "Matches (${filteredPresets.size})")
                filteredPresets.forEach { preset ->
                    CatalogRegionRow(
                        preset = preset,
                        isSelected = preset in selectedPresets,
                        atMax = atMax,
                        reduceMotion = reduceMotion,
                        onToggle = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                            viewModel.toggleContentRegionPreset(preset)
                        }
                    )
                }
            }
        } else {
            CatalogRegionGroups.forEach { group ->
                OpenSettingsSectionHeader(title = group.title)
                group.presets.forEach { preset ->
                    CatalogRegionRow(
                        preset = preset,
                        isSelected = preset in selectedPresets,
                        atMax = atMax,
                        reduceMotion = reduceMotion,
                        onToggle = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                            viewModel.toggleContentRegionPreset(preset)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogRegionRow(
    preset: ContentRegionPreset,
    isSelected: Boolean,
    atMax: Boolean,
    reduceMotion: Boolean,
    onToggle: () -> Unit
) {
    val isDisabled = atMax && !isSelected
    val checkBg by animateColorAsState(
        targetValue = if (isSelected) Color.White else Color.Transparent,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationMicro, easing = Motion.EaseOutQuint),
        label = "regionCheckBg_${preset.id}"
    )
    val checkBorder by animateColorAsState(
        targetValue = if (isSelected) Color.White else Color.White.copy(alpha = 0.28f),
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationMicro, easing = Motion.EaseOutQuint),
        label = "regionCheckBorder_${preset.id}"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .alpha(if (isDisabled) 0.38f else 1f)
            .drawBehind {
                drawLine(
                    color = SettingsTokens.HairlineDivider,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, size.height),
                    strokeWidth = SettingsTokens.HairlineWidth.toPx()
                )
            }
            .then(
                if (!isDisabled) {
                    Modifier.pressable(
                        scaleDown = 0.99f,
                        role = Role.Checkbox,
                        onClickLabel = preset.displayName,
                        onClick = onToggle
                    )
                } else {
                    Modifier
                }
            )
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = ContentRegionPreset.shortCode(preset),
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 11.sp,
                letterSpacing = 0.6.sp,
                color = if (isSelected) Color.White else SettingsTokens.TextWhite42
            ).tabularNumbers(),
            modifier = Modifier.width(28.dp)
        )

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = preset.displayName,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    color = if (isSelected) Color.White else SettingsTokens.TextWhite96
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = preset.subtitle,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = if (isSelected) SettingsTokens.TextWhite72 else SettingsTokens.TextWhite54
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(checkBg)
                .border(
                    width = if (isSelected) 0.dp else 1.dp,
                    color = checkBorder,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = "Selected",
                    tint = EuthopiarColors.TextDark,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}
