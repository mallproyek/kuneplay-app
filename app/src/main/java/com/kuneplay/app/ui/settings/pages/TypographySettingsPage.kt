package com.kuneplay.app.ui.settings.pages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.data.preferences.AppFontManager
import com.kuneplay.app.data.preferences.AppFontPreset
import com.kuneplay.app.data.preferences.AppTextScale
import com.kuneplay.app.data.preferences.CustomFontRecord
import com.kuneplay.app.data.preferences.CustomFontScope
import com.kuneplay.app.data.preferences.FontImportResult
import com.kuneplay.app.data.preferences.PreferencesRepository
import com.kuneplay.app.data.preferences.TypographyPreferencesState
import com.kuneplay.app.ui.components.EuthopiarGlassDialog
import com.kuneplay.app.ui.settings.components.CustomGlassToggle
import com.kuneplay.app.ui.settings.components.OpenSettingsSectionHeader
import com.kuneplay.app.ui.settings.components.SettingsScaffold
import com.kuneplay.app.ui.settings.components.SettingsTokens
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppHeadingFontFamily
import com.kuneplay.app.ui.theme.AppSmallFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.pressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun TypographySettingsPage(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { PreferencesRepository.getInstance(context) }

    val initial = remember(context) { AppFontManager.readSyncState(context) }
    val state by prefs.typographyState.collectAsState(initial = initial)

    var isImporting by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    var showResetDialog by remember { mutableStateOf(false) }
    var fallbackAlertShown by remember { mutableStateOf(false) }

    fun updateState(next: TypographyPreferencesState) {
        AppFontManager.applyTypography(context, next)
        scope.launch {
            prefs.setTypographyState(next)
        }
    }

    LaunchedEffect(state.selectedFontId, state.customFonts.size) {
        if (state.activeCustomFont != null && !fallbackAlertShown) {
            val fellBack = AppFontManager.applyTypography(context, state)
            if (fellBack) {
                fallbackAlertShown = true
                importError = "Saved custom font could not be loaded. Reverted safely to Cinema Mix."
                updateState(state.copy(selectedFontId = AppFontPreset.CINEMA_MIX.id, useCondensedMetadata = true))
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importError = null
        isImporting = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                AppFontManager.importCustomFont(context, uri)
            }
            isImporting = false
            when (result) {
                is FontImportResult.Success -> {
                    val updatedList = listOf(result.record) + state.customFonts.filterNot { it.id == result.record.id }
                    updateState(
                        state.copy(
                            selectedFontId = result.record.id,
                            customFonts = updatedList
                        )
                    )
                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                }
                is FontImportResult.Failure -> {
                    importError = result.message
                }
            }
        }
    }

    SettingsScaffold(
        title = stringResource(R.string.settings_typography_title),
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->

        Text(
            text = stringResource(R.string.settings_typography_subtitle),
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = SettingsTokens.TextWhite54
            ),
            modifier = Modifier.padding(bottom = 14.dp)
        )

        TypographyLiveStageCard(state = state)

        OpenSettingsSectionHeader(title = "Built-in library")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, 0f),
                        end = Offset(size.width, 0f),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                    drawLine(
                        color = SettingsTokens.HairlineDivider,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = SettingsTokens.HairlineWidth.toPx()
                    )
                }
        ) {
            AppFontPreset.entries.forEachIndexed { index, preset ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = SettingsTokens.HairlineWidth,
                        color = Color.White.copy(alpha = 0.08f)
                    )
                }
                val selected = state.selectedFontId == preset.id
                FontLibraryRow(
                    title = preset.label,
                    tag = preset.tag,
                    description = preset.description,
                    previewFamily = preset.toFontFamily(),
                    selected = selected,
                    onClick = {
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                        importError = null
                        updateState(
                            state.copy(
                                selectedFontId = preset.id,
                                useCondensedMetadata = preset.defaultUseOswald
                            )
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        OpenSettingsSectionHeader(title = "Pairing & scale")

        // Condensed metadata font toggle (Oswald)
        TypographySwitchRow(
            title = "Condensed metadata font",
            subtitle = "Use Oswald for ratings, badges, and timestamps",
            checked = state.useCondensedMetadata,
            onCheckedChange = { enabled ->
                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                updateState(state.copy(useCondensedMetadata = enabled))
            },
            hazeState = hazeState
        )

        // Normalize cross-device sizing toggle
        TypographySwitchRow(
            title = "Normalize phone scaling",
            subtitle = "Keeps cards and pills consistent across different Android display sizes",
            checked = state.displayNormalizeEnabled,
            onCheckedChange = { enabled ->
                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                updateState(state.copy(displayNormalizeEnabled = enabled))
            },
            hazeState = hazeState
        )

        // App text size segmented control
        TypographySegmentedRow(
            title = "App text size",
            subtitle = "Scales titles, metadata, and body copy independently of Android defaults",
            options = AppTextScale.entries,
            selected = state.textScale,
            labelOf = { it.label },
            onSelect = { scale ->
                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                updateState(state.copy(textScale = scale))
            }
        )

        // Custom font scope segmented control
        TypographySegmentedRow(
            title = "Apply custom font to",
            subtitle = "Choose whether imported files replace headings, body copy, or the whole app",
            options = CustomFontScope.entries,
            selected = state.customFontScope,
            labelOf = { it.label },
            onSelect = { scopeOpt ->
                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                updateState(state.copy(customFontScope = scopeOpt))
            }
        )

        Spacer(modifier = Modifier.height(6.dp))
        OpenSettingsSectionHeader(title = "Custom font file")

        // Upload dropzone button
        val zoneShape = RoundedCornerShape(16.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(zoneShape)
                .background(Color.White.copy(alpha = 0.035f))
                .border(0.75.dp, Color.White.copy(alpha = 0.22f), zoneShape)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCard,
                    onClick = {
                        if (!isImporting) {
                            fontPicker.launch(
                                arrayOf(
                                    "font/ttf",
                                    "font/otf",
                                    "application/x-font-ttf",
                                    "application/x-font-opentype",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        }
                    }
                )
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isImporting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 1.8.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isImporting) "Validating font file…" else "Import .ttf or .otf",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.5.sp,
                            color = SettingsTokens.TextWhite96
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Stored privately in app storage · 8 MB max",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 11.sp,
                            color = SettingsTokens.TextWhite54
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.White)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Choose",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.5.sp,
                        color = Color(0xFF08080B)
                    )
                )
            }
        }

        // Validation Error Alert
        if (!importError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(EuthopiarColors.Error.copy(alpha = 0.12f))
                    .border(0.5.dp, EuthopiarColors.Error.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = Color(0xFFFF8F88),
                    modifier = Modifier.size(16.dp).padding(top = 1.dp)
                )
                Text(
                    text = importError.orEmpty(),
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = Color(0xFFFFB0AA)
                    )
                )
            }
        }

        // Single-weight advisory for active custom font
        val activeCustom = state.activeCustomFont
        if (activeCustom != null && activeCustom.isSingleWeight) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(EuthopiarColors.Warning.copy(alpha = 0.11f))
                    .border(0.5.dp, EuthopiarColors.Warning.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = Color(0xFFFFC96B),
                    modifier = Modifier.size(16.dp).padding(top = 1.dp)
                )
                Text(
                    text = "Single static weight detected. Bold headings use synthesized weight; variable TTF/OTF files look sharpest.",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        color = Color(0xFFFFDA95)
                    )
                )
            }
        }

        // Saved custom font list
        if (state.customFonts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            ) {
                state.customFonts.forEachIndexed { index, record ->
                    if (index > 0) {
                        HorizontalDivider(
                            thickness = SettingsTokens.HairlineWidth,
                            color = Color.White.copy(alpha = 0.08f)
                        )
                    }
                    SavedCustomFontRow(
                        record = record,
                        isActive = state.selectedFontId == record.id,
                        onActivate = {
                            importError = null
                            updateState(state.copy(selectedFontId = record.id))
                        },
                        onDelete = {
                            AppFontManager.deleteCustomFontFile(context, record)
                            val remaining = state.customFonts.filterNot { it.id == record.id }
                            val fallbackId = if (state.selectedFontId == record.id) {
                                AppFontPreset.CINEMA_MIX.id
                            } else {
                                state.selectedFontId
                            }
                            updateState(state.copy(selectedFontId = fallbackId, customFonts = remaining))
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Jika file font yang diimpor hilang atau tidak terbaca saat dibuka, Kuneplay otomatis kembali ke font sistem tanpa crash.",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = SettingsTokens.TextWhite54
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.03f))
                .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.055f))
                .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCard,
                    role = Role.Button,
                    onClick = { showResetDialog = true }
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Reset typography defaults",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = SettingsTokens.TextWhite88
                )
            )
        }

        if (showResetDialog) {
            EuthopiarGlassDialog(
                title = "Reset typography?",
                message = "Restores Device System font, phone scale normalization, and Standard text size. Imported font files stay saved until deleted.",
                confirmText = "Reset",
                dismissText = "Cancel",
                hazeState = hazeState,
                onConfirm = {
                    showResetDialog = false
                    importError = null
                    updateState(
                        TypographyPreferencesState(
                            selectedFontId = AppFontPreset.DEVICE_SYSTEM.id,
                            useCondensedMetadata = false,
                            textScale = AppTextScale.STANDARD,
                            customFontScope = CustomFontScope.WHOLE_APP,
                            customFonts = state.customFonts,
                            displayNormalizeEnabled = true
                        )
                    )
                },
                onDismiss = { showResetDialog = false }
            )
        }
    }
}

@Composable
private fun TypographyLiveStageCard(state: TypographyPreferencesState) {
    val stageShape = RoundedCornerShape(20.dp)
    val specimens = remember {
        listOf(
            Triple("The Last Meridian", "8.7", listOf(Color(0xFF473322), Color(0xFF15100C))),
            Triple("Dusk Ferry", "8.2", listOf(Color(0xFF233240), Color(0xFF0E1218))),
            Triple("Red Maple Keep", "9.1", listOf(Color(0xFF3E2225), Color(0xFF121014)))
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(stageShape)
            .background(Color.White.copy(alpha = 0.045f))
            .border(0.5.dp, Color.White.copy(alpha = 0.13f), stageShape)
            .padding(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LIVE INTERFACE STAGE",
                style = TextStyle(
                    fontFamily = AppSmallFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 0.08.em,
                    color = Color.White.copy(alpha = 0.48f)
                )
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                    .padding(horizontal = 8.dp, vertical = 2.5.dp)
            ) {
                Text(
                    text = state.activeSummaryLabel(),
                    style = TextStyle(
                        fontFamily = AppSmallFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 0.02.em,
                        color = Color.White.copy(alpha = 0.85f)
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(11.dp))

        // 3-card 2:3 mini rail mirroring Split Ledger cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            specimens.forEach { (title, score, tones) ->
                Column(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(Dimens.posterAspectRatio)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.verticalGradient(tones))
                            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = title,
                            style = TextStyle(
                                fontFamily = AppHeadingFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                letterSpacing = (-0.01).em,
                                color = Color.White.copy(alpha = 0.94f),
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            minLines = 2,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .width(0.5.dp)
                                .fillMaxHeight()
                                .background(EuthopiarColors.HairlineDivider)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_imdb_logo_badge),
                                contentDescription = "IMDb",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .height(7.5.dp)
                                    .aspectRatio(256f / 129f)
                                    .clip(RoundedCornerShape(1.5.dp))
                            )
                            Spacer(modifier = Modifier.height(1.5.dp))
                            Text(
                                text = score,
                                style = TextStyle(
                                    fontFamily = AppSmallFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 9.5.sp,
                                    lineHeight = 9.5.sp,
                                    color = Color.White.copy(alpha = 0.94f),
                                    fontFeatureSettings = "tnum",
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                )
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(11.dp))
        HorizontalDivider(thickness = SettingsTokens.HairlineWidth, color = Color.White.copy(alpha = 0.10f))
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "The Architecture of Silence",
                style = TextStyle(
                    fontFamily = AppHeadingFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp,
                    letterSpacing = (-0.015).em,
                    color = Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("4K", "HDR").forEach { tag ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.09f))
                            .padding(horizontal = 5.5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = tag,
                            style = TextStyle(
                                fontFamily = AppSmallFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.04.em,
                                color = Color.White.copy(alpha = 0.78f),
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "An archivist reconstructs a demolished wing from cassette logs, uncovering who erased the final floor.",
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = Color.White.copy(alpha = 0.64f)
            )
        )
    }
}

@Composable
private fun FontLibraryRow(
    title: String,
    tag: String,
    description: String,
    previewFamily: FontFamily,
    selected: Boolean,
    onClick: () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val dotColor by animateColorAsState(
        targetValue = if (selected) Color.White else Color.Transparent,
        animationSpec = if (reduceMotion) snap() else tween(160, easing = Motion.EaseOutQuint),
        label = "fontRadioFill"
    )
    val ringColor by animateColorAsState(
        targetValue = if (selected) Color.White else Color.White.copy(alpha = 0.28f),
        animationSpec = if (reduceMotion) snap() else tween(160, easing = Motion.EaseOutQuint),
        label = "fontRadioRing"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = title,
                    style = TextStyle(
                        fontFamily = previewFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = SettingsTokens.TextWhite96
                    )
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                ) {
                    Text(
                        text = tag.uppercase(),
                        style = TextStyle(
                            fontFamily = AppSmallFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 9.sp,
                            letterSpacing = 0.05.em,
                            color = Color.White.copy(alpha = 0.60f)
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 11.5.sp,
                    color = SettingsTokens.TextWhite54
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(dotColor)
                .border(1.5.dp, ringColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF08080B))
                )
            }
        }
    }
}

@Composable
private fun TypographySwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    hazeState: dev.chrisbanes.haze.HazeState?
) {
    Row(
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
            .padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {
            Text(
                text = title,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp,
                    color = SettingsTokens.TextWhite96
                )
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = SettingsTokens.TextWhite54
                )
            )
        }
        CustomGlassToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            hazeState = hazeState
        )
    }
}

@Composable
private fun <T> TypographySegmentedRow(
    title: String,
    subtitle: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit
) {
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
            .padding(vertical = 13.dp)
    ) {
        Text(
            text = title,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.5.sp,
                color = SettingsTokens.TextWhite96
            )
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = TextStyle(
                fontFamily = AppFontFamily,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = SettingsTokens.TextWhite54
            )
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.055f))
                .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEach { option ->
                val isActive = option == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (isActive) Color.White else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onSelect(option) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelOf(option),
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 12.sp,
                            color = if (isActive) Color(0xFF08080B) else Color.White.copy(alpha = 0.64f)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedCustomFontRow(
    record: CustomFontRecord,
    isActive: Boolean,
    onActivate: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = record.displayName,
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = SettingsTokens.TextWhite96
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = record.summaryLine,
                style = TextStyle(
                    fontFamily = AppSmallFontFamily,
                    fontSize = 10.5.sp,
                    color = SettingsTokens.TextWhite54,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (isActive) Color.White else Color.White.copy(alpha = 0.06f))
                    .border(
                        0.5.dp,
                        if (isActive) Color.White else Color.White.copy(alpha = 0.16f),
                        RoundedCornerShape(7.dp)
                    )
                    .clickable(onClick = onActivate)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isActive) "Active" else "Use",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        color = if (isActive) Color(0xFF08080B) else Color.White.copy(alpha = 0.88f)
                    )
                )
            }

            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(EuthopiarColors.Error.copy(alpha = 0.10f))
                    .border(0.5.dp, EuthopiarColors.Error.copy(alpha = 0.24f), RoundedCornerShape(7.dp))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Delete font",
                    tint = Color(0xFFFF8B84),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
