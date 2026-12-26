package com.kuneplay.app.ui.settings.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kuneplay.app.R
import com.kuneplay.app.core.model.ContentRegionPreset
import com.kuneplay.app.data.preferences.AppLanguage
import com.kuneplay.app.data.preferences.CardScaleMode
import com.kuneplay.app.data.preferences.EpisodeLayoutStyle
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.data.preferences.MediaDetailsLayoutStyle
import com.kuneplay.app.data.preferences.SectionLabelStyle
import com.kuneplay.app.data.preferences.Top10Style
import com.kuneplay.app.ui.components.EuthopiarGlassDialog
import com.kuneplay.app.ui.longpress.LongPressSheetStyle
import com.kuneplay.app.ui.settings.components.*
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppSmallFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

/**
 * Redesigned "Appearance" Settings Screen (formerly "Appearance & Interface").
 *
 * Strict High-Fidelity Design Specifications:
 * - Editorial Top Bar with 40x40dp glass back button & crossfading collapsed title.
 * - Bold 32sp Medium headline ("Appearance").
 * - Upgraded "LIVE INTERFACE STAGE" preview card:
 *   - Architectural glass frame (20dp corners, 5% white glass fill, 18dp blur).
 *   - Live section title preview reacting to Accent bar / Eyebrow / Rule line (pure white accent bar, never yellow).
 *   - 3-Poster miniature row with live width/height resizing matching Flagship / Balanced / Compact.
 *   - Live Top 10 rank reactivity ("01", "02", "03" tabular numerals with white glow or glass corner badge).
 * - Section 1: HOME CATALOG & SCALING with 3 Monochrome Segmented Pill Rows (no red borders or fills).
 * - Section 2: CARDS & MICRO-INTERACTIONS with Frosted Glass Floating Popover for Long-Press style,
 *   and Custom Glass Toggles (48x28dp) for Reduce Motion and AMOLED True Black.
 * - Bottom "Reset interface defaults" glass pill wired to shared Glass Confirmation Dialog.
 * - 100% monochrome design language, 98% press scale on all interactive elements.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceSettingsPage(
    onBack: () -> Unit,
    onOpenCatalogRegions: () -> Unit = {},
    onOpenTypography: () -> Unit = {},
    viewModel: AppearanceSettingsViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current

    val contentRegionPresets by viewModel.contentRegionPresets.collectAsState()
    val cardScale by viewModel.cardScaleMode.collectAsState()
    val top10Style by viewModel.top10Style.collectAsState()
    val sectionLabelStyle by viewModel.sectionLabelStyle.collectAsState()
    val longPressStyle by viewModel.longPressStyle.collectAsState()
    val reduceMotion by viewModel.reduceMotion.collectAsState()
    val hapticFeedbackEnabled by viewModel.hapticFeedbackEnabled.collectAsState()
    val amoledMode by viewModel.amoledMode.collectAsState()
    val uiBlurEnabled by viewModel.uiBlurEnabled.collectAsState()
    val glassStyle by viewModel.glassStyle.collectAsState()
    val mediaDetailsLayoutStyle by viewModel.mediaDetailsLayoutStyle.collectAsState()
    val episodeLayoutStyle by viewModel.episodeLayoutStyle.collectAsState()
    val appLanguageTag by viewModel.appLanguageTag.collectAsState()

    var showResetDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    val activeLanguage = AppLanguage.fromTag(appLanguageTag)
    val languageSummary = if (activeLanguage == AppLanguage.SYSTEM) {
        stringResource(R.string.language_system_default)
    } else {
        activeLanguage.nativeName
    }

    SettingsScaffold(
        title = stringResource(R.string.settings_appearance_title),
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->

        // Upgraded Top Preview Card — "LIVE INTERFACE STAGE"
        LiveInterfaceStageCard(
            cardScale = cardScale,
            top10Style = top10Style,
            sectionLabelStyle = sectionLabelStyle,
            hazeState = hazeState
        )

        // Section 1: Home Catalog & Scaling
        OpenSettingsSectionHeader(title = stringResource(R.string.settings_appearance_section_catalog))

        if (com.kuneplay.app.data.preferences.AppLocaleManager.LANGUAGE_PICKER_ENABLED) {
            OpenSettingsRow(
                title = stringResource(R.string.settings_app_language_title),
                subtitle = stringResource(R.string.settings_app_language_subtitle),
                onClick = { showLanguageDialog = true },
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = languageSummary,
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = SettingsTokens.TextWhite72
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 148.dp)
                        )
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = SettingsTokens.TextWhite42,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )
        }

        val regionSummary = remember(contentRegionPresets) {
            ContentRegionPreset.formatSelectionSummary(contentRegionPresets)
        }
        val multiRegionSubtitle = stringResource(R.string.settings_catalog_regions_multi_subtitle, contentRegionPresets.size)
        val regionSubtitle = remember(contentRegionPresets, multiRegionSubtitle) {
            if (contentRegionPresets.size <= 1) {
                contentRegionPresets.firstOrNull()?.subtitle ?: ContentRegionPreset.GLOBAL.subtitle
            } else {
                multiRegionSubtitle
            }
        }

        OpenSettingsRow(
            title = stringResource(R.string.settings_catalog_regions_title),
            subtitle = regionSubtitle,
            onClick = onOpenCatalogRegions,
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = regionSummary,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = SettingsTokens.TextWhite72
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 148.dp)
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        )

        val typoContext = androidx.compose.ui.platform.LocalContext.current
        val typoPrefs = remember(typoContext) { com.kuneplay.app.data.preferences.PreferencesRepository.getInstance(typoContext) }
        val typoSync = remember(typoContext) { com.kuneplay.app.data.preferences.AppFontManager.readSyncState(typoContext) }
        val typoState by typoPrefs.typographyState.collectAsState(initial = typoSync)

        OpenSettingsRow(
            title = stringResource(R.string.settings_typography_title),
            subtitle = stringResource(R.string.settings_typography_row_subtitle),
            onClick = onOpenTypography,
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = typoState.activeSummaryLabel(),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = SettingsTokens.TextWhite72
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 148.dp)
                    )
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = SettingsTokens.TextWhite42,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        )

        // 1. Poster Card Scale Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        text = stringResource(R.string.settings_card_scale_title),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp,
                            lineHeight = 19.sp,
                            color = SettingsTokens.TextWhite96
                        )
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = cardScale.description,
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = SettingsTokens.TextWhite54
                        )
                    )
                }

                SettingsMetadataChip(
                    text = "${cardScale.verticalFactor}x",
                    hazeState = hazeState
                )
            }

            MonochromeSegmentedPillRow(
                options = CardScaleMode.entries,
                selected = cardScale,
                onSelected = { viewModel.setCardScaleMode(it) },
                hazeState = hazeState,
                labelProvider = { it.name.lowercase().replaceFirstChar { char -> char.uppercase() } }
            )
        }

        // 2. Section Header Style Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_section_header_style_title),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        color = SettingsTokens.TextWhite96
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_section_header_style_subtitle),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = SettingsTokens.TextWhite54
                    )
                )
            }

            MonochromeSegmentedPillRow(
                options = SectionLabelStyle.entries,
                selected = sectionLabelStyle,
                onSelected = { viewModel.setSectionLabelStyle(it) },
                hazeState = hazeState,
                labelProvider = { it.label }
            )
        }

        // 3. Top 10 Row Styling Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_top10_style_title),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        color = SettingsTokens.TextWhite96
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = top10Style.description,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = SettingsTokens.TextWhite54
                    )
                )
            }

            MonochromeSegmentedPillRow(
                options = Top10Style.entries,
                selected = top10Style,
                onSelected = { viewModel.setTop10Style(it) },
                hazeState = hazeState,
                labelProvider = { it.label }
            )
        }

        // 4. Media Details Layout Preset Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_details_layout_title),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        color = SettingsTokens.TextWhite96
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = mediaDetailsLayoutStyle.description,
                    style = TextStyle(
                        fontFamily = AppSmallFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        letterSpacing = 0.15.sp,
                        color = SettingsTokens.TextWhite54
                    )
                )
            }

            val layoutAmoled = LocalAmoledMode.current
            val layoutReduce = LocalReduceMotion.current

            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.spacing12),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(MediaDetailsLayoutStyle.entries, key = { it.id }) { option ->
                    DetailsPresetWireframeCard(
                        style = option,
                        selected = option == mediaDetailsLayoutStyle,
                        isAmoled = layoutAmoled,
                        reduceMotion = layoutReduce,
                        onClick = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                            viewModel.setMediaDetailsLayoutStyle(option)
                        }
                    )
                }
            }
        }

        // Episodes Layout: sleek 2-up schematic picker
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.details_episodes_layout_title),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        color = SettingsTokens.TextWhite96
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = episodeLayoutStyle.description,
                    style = TextStyle(
                        fontFamily = AppSmallFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        letterSpacing = 0.15.sp,
                        color = SettingsTokens.TextWhite54
                    )
                )
            }
            val epAmoled = LocalAmoledMode.current
            val epReduce = LocalReduceMotion.current
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Dimens.spacing12),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EpisodeLayoutStyle.entries.forEach { option ->
                    EpisodeLayoutWireframeCard(
                        style = option,
                        selected = option == episodeLayoutStyle,
                        isAmoled = epAmoled,
                        reduceMotion = epReduce,
                        onClick = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                            viewModel.setEpisodeLayoutStyle(option)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Section 2: Cards & Micro-Interactions
        OpenSettingsSectionHeader(title = stringResource(R.string.settings_appearance_section_cards))

        // Glass material selector: Classic Frosted vs Apple Liquid Glass
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_glass_material_title),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        color = SettingsTokens.TextWhite96
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (!uiBlurEnabled) {
                        stringResource(R.string.settings_glass_blur_off_hint)
                    } else {
                        glassStyle.description
                    },
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = SettingsTokens.TextWhite54
                    )
                )
            }

            MonochromeSegmentedPillRow(
                options = GlassStyle.entries,
                selected = glassStyle,
                onSelected = { viewModel.setGlassStyle(it) },
                hazeState = hazeState,
                labelProvider = { it.label }
            )
        }

        // Long-press preview style selector: Glass menu vs Trailer card (1-tap inline segmented pill)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
                .padding(vertical = 15.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_long_press_preview_title),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        color = SettingsTokens.TextWhite96
                    )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = longPressStyle.description,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = SettingsTokens.TextWhite54
                    )
                )
            }

            MonochromeSegmentedPillRow(
                options = LongPressSheetStyle.entries,
                selected = longPressStyle,
                onSelected = { viewModel.setLongPressStyle(it) },
                hazeState = hazeState,
                labelProvider = { it.displayName }
            )
        }

        OpenSettingsToggleRow(
            title = stringResource(R.string.settings_reduce_motion_title),
            subtitle = stringResource(R.string.settings_reduce_motion_appearance_subtitle),
            checked = reduceMotion,
            onCheckedChange = { viewModel.setReduceMotion(it) },
            hazeState = hazeState
        )

        OpenSettingsToggleRow(
            title = stringResource(R.string.settings_haptic_feedback_title),
            subtitle = stringResource(R.string.settings_haptic_feedback_subtitle),
            checked = hapticFeedbackEnabled,
            onCheckedChange = { viewModel.setHapticFeedbackEnabled(it) },
            hazeState = hazeState
        )

        OpenSettingsToggleRow(
            title = stringResource(R.string.settings_glass_blur_title),
            subtitle = stringResource(R.string.settings_glass_blur_subtitle),
            checked = uiBlurEnabled,
            onCheckedChange = { viewModel.setUiBlurEnabled(it) },
            hazeState = hazeState
        )

        OpenSettingsToggleRow(
            title = stringResource(R.string.settings_amoled_title),
            subtitle = stringResource(R.string.settings_amoled_subtitle),
            checked = amoledMode,
            onCheckedChange = { viewModel.setAmoledMode(it) },
            hazeState = hazeState
        )

        // Bottom "Reset interface defaults" pill
        SettingsResetPill(
            text = stringResource(R.string.settings_appearance_reset_pill),
            onClick = { showResetDialog = true },
            hazeState = hazeState
        )

        if (com.kuneplay.app.data.preferences.AppLocaleManager.LANGUAGE_PICKER_ENABLED && showLanguageDialog) {
            AppLanguagePickerDialog(
                selectedTag = appLanguageTag,
                onSelect = { chosen ->
                    viewModel.setAppLanguageTag(chosen.tag)
                    showLanguageDialog = false
                },
                onDismiss = { showLanguageDialog = false },
                hazeState = hazeState
            )
        }

        // Shared Glass Confirmation Dialog
        if (showResetDialog) {
            EuthopiarGlassDialog(
                title = stringResource(R.string.settings_appearance_reset_title),
                message = stringResource(R.string.settings_appearance_reset_message),
                confirmText = stringResource(R.string.settings_appearance_reset_confirm),
                dismissText = stringResource(R.string.action_cancel),
                onConfirm = {
                    try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    viewModel.resetDefaults()
                    showResetDialog = false
                },
                onDismiss = { showResetDialog = false }
            )
        }
    }
}

/**
 * Architectural Glass Stage Card — "LIVE INTERFACE STAGE"
 */
@Composable
private fun LiveInterfaceStageCard(
    cardScale: CardScaleMode,
    top10Style: Top10Style,
    sectionLabelStyle: SectionLabelStyle,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current

    // Animated poster dimensions based on scale mode
    val targetWidth = when (cardScale) {
        CardScaleMode.FLAGSHIP -> 64.dp
        CardScaleMode.BALANCED -> 56.dp
        CardScaleMode.COMPACT -> 48.dp
    }
    val targetHeight = when (cardScale) {
        CardScaleMode.FLAGSHIP -> 90.dp
        CardScaleMode.BALANCED -> 78.dp
        CardScaleMode.COMPACT -> 68.dp
    }

    val animatedWidth by animateDpAsState(
        targetValue = targetWidth,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "posterWidth"
    )
    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "posterHeight"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeL)
            .background(EuthopiarColors.SurfaceLow)
            .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeL)
            .padding(Dimens.spacing16)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            // Header Row: Preview label + Active Scale Preset Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_live_preview),
                    style = AppGlassTypography.sectionLabel.copy(color = EuthopiarColors.TextWhite45)
                )

                SettingsMetadataChip(
                    text = "${cardScale.name.lowercase().replaceFirstChar { it.uppercase() }} (${cardScale.verticalFactor}x)",
                    hazeState = hazeState
                )
            }

            // Live Section Title Preview ("Trending movies")
            AnimatedContent(
                targetState = sectionLabelStyle,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        fadeIn(tween(Motion.DurationPopoverEnter, easing = Motion.EaseOutQuint)) togetherWith
                            fadeOut(tween(Motion.DurationPopoverExit))
                    }
                },
                label = "sectionLabelPreview"
            ) { style ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (style) {
                        SectionLabelStyle.AccentBar -> {
                            // 2dp wide by 12dp tall pure white vertical pill bar (#FFFFFF, never yellow)
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(12.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                            Text(
                                text = stringResource(R.string.settings_preview_trending_movies),
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp,
                                    color = Color.White.copy(alpha = 0.95f)
                                )
                            )
                        }
                        SectionLabelStyle.Eyebrow -> {
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_preview_trending_movies_upper),
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        letterSpacing = (10 * 0.09).sp,
                                        color = Color.White.copy(alpha = 0.60f)
                                    )
                                )
                            }
                        }
                        SectionLabelStyle.RuleLine -> {
                            Text(
                                text = stringResource(R.string.settings_preview_trending_movies),
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp,
                                    color = Color.White.copy(alpha = 0.95f)
                                )
                            )
                            HorizontalDivider(
                                thickness = SettingsTokens.HairlineWidth,
                                color = Color.White.copy(alpha = 0.16f),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Live 3-Poster Miniature Row
            LiveInterfaceMiniPosterRow(
                animatedWidth = animatedWidth,
                animatedHeight = animatedHeight,
                top10Style = top10Style,
            )
        }
    }
}

@Composable
private fun LiveInterfaceMiniPosterRow(
    animatedWidth: androidx.compose.ui.unit.Dp,
    animatedHeight: androidx.compose.ui.unit.Dp,
    top10Style: Top10Style,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val rankAlphas = listOf(0.92f, 0.60f, 0.35f)
        val rankLabels = listOf("01", "02", "03")

        for (i in 0 until 3) {
            Box(
                modifier = Modifier
                    .width(animatedWidth)
                    .height(animatedHeight)
                    .clip(ShapeM)
                    .drawWithCache {
                        val posterGradient = Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = 0.11f),
                            1.0f to Color.White.copy(alpha = 0.03f),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height)
                        )
                        onDrawBehind {
                            drawRect(brush = posterGradient)
                        }
                    }
                    .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeM),
                contentAlignment = Alignment.BottomStart
            ) {
                if (top10Style == Top10Style.PosterTinted) {
                    val density = LocalDensity.current
                    val glowRadiusPx = with(density) { 36.dp.toPx() }
                    val glowCenterX = with(density) { 16.dp.toPx() }
                    val glowCenterYOffset = with(density) { 14.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        0.0f to Color.White.copy(alpha = 0.20f),
                                        1.0f to Color.Transparent,
                                        center = Offset(glowCenterX, size.height - glowCenterYOffset),
                                        radius = glowRadiusPx
                                    )
                                )
                            }
                    )
                    Text(
                        text = rankLabels[i],
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 18.sp,
                            lineHeight = 20.sp,
                            fontFeatureSettings = "tnum",
                            color = Color.White.copy(alpha = rankAlphas[i])
                        ),
                        modifier = Modifier.padding(start = 5.dp, bottom = 3.dp)
                    )
                } else {
                    val density = LocalDensity.current
                    val miniStrokePx = with(density) { 1.35.dp.toPx() }
                    val outlineBrush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.90f),
                        0.65f to Color(0xFFC8D2E3).copy(alpha = 0.48f),
                        1.0f to Color(0xFF7B859A).copy(alpha = 0.22f)
                    )
                    Box(modifier = Modifier.padding(start = 5.dp, bottom = 3.dp)) {
                        Text(
                            text = rankLabels[i],
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp,
                                lineHeight = 22.sp,
                                fontFeatureSettings = "tnum",
                                drawStyle = Stroke(width = miniStrokePx * 2f, join = StrokeJoin.Round),
                                brush = outlineBrush
                            )
                        )
                        Text(
                            text = rankLabels[i],
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp,
                                lineHeight = 22.sp,
                                fontFeatureSettings = "tnum",
                                color = Color(0xFF0A0C12).copy(alpha = 0.85f)
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailsPresetWireframeCard(
    style: MediaDetailsLayoutStyle,
    selected: Boolean,
    isAmoled: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color.White else SettingsTokens.HairlineBorder,
        animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
        label = "presetBorder"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0.64f,
        animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
        label = "presetAlpha"
    )
    val frameBg = if (isAmoled) Color(0xFF0A0A0E) else Color(0xFF13151B)
    val shape = RoundedCornerShape(14.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .graphicsLayer { alpha = cardAlpha }
            .pressable(scaleDown = 0.95f, role = Role.RadioButton, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .clip(shape)
                .background(frameBg)
                .border(if (selected) 1.2.dp else 0.5.dp, borderColor, shape)
                .padding(7.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val heroH = if (style == MediaDetailsLayoutStyle.KEY_ART_STAGE) 60.dp else 40.dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroH)
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.05f))
                            )
                        )
                ) {
                    if (style == MediaDetailsLayoutStyle.KEY_ART_STAGE) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(Modifier.width(42.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.90f)))
                            Box(Modifier.width(30.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.42f)))
                        }
                    }
                }

                when (style) {
                    MediaDetailsLayoutStyle.CLASSIC -> {
                        Box(Modifier.width(48.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            repeat(3) { Box(Modifier.width(16.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.18f))) }
                        }
                        Box(Modifier.fillMaxWidth().height(11.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            repeat(5) { Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.26f))) }
                        }
                    }
                    MediaDetailsLayoutStyle.MONOGRAPH -> {
                        Box(Modifier.align(Alignment.CenterHorizontally).width(50.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.88f)))
                        Box(Modifier.align(Alignment.CenterHorizontally).width(34.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.36f)))
                        Box(Modifier.fillMaxWidth().height(11.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            repeat(5) { Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.34f))) }
                        }
                    }
                    MediaDetailsLayoutStyle.POSTER_LEDGER -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(20.dp).height(30.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.32f)))
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.width(42.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
                                Box(Modifier.width(30.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.36f)))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                            repeat(2) {
                                Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.22f)))
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.14f)))
                    }
                    MediaDetailsLayoutStyle.SCREENING_ROOM -> {
                        Box(Modifier.width(50.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.86f)))
                        Box(Modifier.fillMaxWidth(0.92f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.30f)))
                        Box(Modifier.fillMaxWidth(0.72f).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).height(11.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                            Box(Modifier.size(11.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)))
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            repeat(4) { Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.34f))) }
                        }
                    }
                    MediaDetailsLayoutStyle.KEY_ART_STAGE -> {
                        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.92f)))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            repeat(5) { Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.34f))) }
                        }
                        Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.78f).height(2.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            repeat(3) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Box(Modifier.width(14.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.72f)))
                                    Box(Modifier.width(10.dp).height(2.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = style.label,
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                letterSpacing = 0.25.sp,
                color = if (selected) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite54
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EpisodeLayoutWireframeCard(
    style: EpisodeLayoutStyle,
    selected: Boolean,
    isAmoled: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) Color.White else SettingsTokens.HairlineBorder,
        animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
        label = "epCardBorder"
    )
    val cardAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0.64f,
        animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
        label = "epCardAlpha"
    )
    val frameBg = if (isAmoled) Color(0xFF0A0A0E) else Color(0xFF13151B)
    val shape = RoundedCornerShape(14.dp)

    Column(
        modifier = modifier
            .graphicsLayer { alpha = cardAlpha }
            .clip(shape)
            .background(frameBg)
            .border(if (selected) 1.2.dp else 0.5.dp, borderColor, shape)
            .pressable(scaleDown = 0.96f, role = Role.RadioButton, onClick = onClick)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(34.dp).height(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.72f)))
            Box(Modifier.width(20.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
        }

        if (style == EpisodeLayoutStyle.HORIZONTAL) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                repeat(2) { idx ->
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color.White.copy(alpha = if (idx == 0) 0.22f else 0.14f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(start = 3.dp, bottom = 4.dp)
                                    .size(width = 8.dp, height = 12.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.52f))
                            )
                            if (idx == 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth(0.55f)
                                        .height(1.5.dp)
                                        .background(Color.White)
                                )
                            }
                        }
                        Box(Modifier.fillMaxWidth(0.75f).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                repeat(3) { idx ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 24.dp, height = 13.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = if (idx == 0) 0.26f else 0.15f))
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Box(Modifier.width(44.dp).height(3.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.65f)))
                            Box(Modifier.width(28.dp).height(2.5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.28f)))
                        }
                    }
                }
            }
        }

        Text(
            text = stringResource(
                if (style == EpisodeLayoutStyle.HORIZONTAL) {
                    R.string.details_episodes_layout_horizontal
                } else {
                    R.string.details_episodes_layout_vertical
                }
            ),
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                letterSpacing = 0.2.sp,
                color = if (selected) SettingsTokens.TextWhite96 else SettingsTokens.TextWhite54
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
