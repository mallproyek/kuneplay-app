package com.kuneplay.app.ui.settings.pages

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.kuneplay.app.ui.player.subtitles.AnimatedCaptionCue
import com.kuneplay.app.ui.player.subtitles.CaptionAnimationStyle
import com.kuneplay.app.ui.player.subtitles.CaptionBackgroundStyle
import com.kuneplay.app.ui.player.subtitles.CaptionEdgeStyle
import com.kuneplay.app.ui.player.subtitles.CaptionFontStyle
import com.kuneplay.app.ui.player.subtitles.CaptionHorizontalAlign
import com.kuneplay.app.ui.player.subtitles.CaptionStyleConfig
import com.kuneplay.app.ui.player.subtitles.CaptionVerticalPosition
import com.kuneplay.app.ui.player.subtitles.SubtitlePreset
import com.kuneplay.app.ui.theme.SubtitleColors
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kuneplay.app.ui.components.EuthopiarGlassDialog
import com.kuneplay.app.ui.settings.components.*
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.ShapeM
import com.kuneplay.app.ui.theme.ShapeS
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState

/**
 * Redesigned "Playback" Settings Screen (formerly "Playback & Subtitles").
 *
 * Strict High-Fidelity Design Specifications:
 * - Editorial Top Bar with 40x40dp glass back button & crossfading collapsed title.
 * - Bold 32sp Medium headline ("Playback").
 * - Upgraded "LIVE CINEMA & CAPTION STAGE" preview card:
 *   - Architectural glass container with resolution badge and GPU HW ACCEL indicator (monochrome glass chips).
 *   - Live caption viewport centered with sample dialogue reacting live to size, color, background box, and shadow outline.
 *   - Bottom telemetry with 2dp animated buffer meter and live seek readout chip.
 * - Section 1: STREAMING & QUALITY with Frosted Glass Dropdowns, Monochrome Segmented Buffer Row, and HW Acceleration toggle.
 * - Section 2: CONTROLS & AUTOMATIONS with Seek Interval popover, Auto-play toggle, Custom Glass Steppers, and smooth auto-skip sub-rows.
 * - Section 3: SUBTITLES & CAPTIONS with font size stepper, color dropdown with swatches, and high-contrast toggles.
 * - Bottom "Reset playback defaults" glass pill wired to shared Glass Confirmation Dialog.
 * - 100% monochrome design language, 98% press scale on all interactive elements.
 */
@Composable
fun PlaybackSettingsPage(
    onBack: () -> Unit,
    viewModel: PlaybackSettingsViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val reduceMotion = LocalReduceMotion.current

    val defaultQuality by viewModel.defaultQuality.collectAsState()
    val autoPlayNext by viewModel.autoPlayNext.collectAsState()
    val autoSkipIntro by viewModel.autoSkipIntro.collectAsState()
    val skipIntroDuration by viewModel.skipIntroDuration.collectAsState()
    val skipOutroDuration by viewModel.skipOutroDuration.collectAsState()
    val countdownDuration by viewModel.countdownDuration.collectAsState()
    val seekInterval by viewModel.seekInterval.collectAsState()
    val subtitleSize by viewModel.subtitleSize.collectAsState()
    val captionStyle by viewModel.captionStyle.collectAsState()
    val externalSubtitlesEnabled by viewModel.externalSubtitlesEnabled.collectAsState()
    val bufferSizeMb by viewModel.bufferSizeMb.collectAsState()
    val hardwareAccel by viewModel.hardwareAcceleration.collectAsState()
    val smartFailover by viewModel.smartFailover.collectAsState()
    val audioPassthrough by viewModel.audioPassthrough.collectAsState()
    val audioDecoderMode by viewModel.audioDecoderMode.collectAsState()
    val preferredAudioLanguage by viewModel.preferredAudioLanguage.collectAsState()
    val preferredSubtitleLanguage by viewModel.preferredSubtitleLanguage.collectAsState()
    val p2pStreamsEnabled by viewModel.p2pStreamsEnabled.collectAsState()

    var showResetDialog by remember { mutableStateOf(false) }
    var captionReplayKey by remember { mutableIntStateOf(0) }

    val qualityOptions = remember {
        listOf(
            PopoverOption("Auto", "Auto", "Adaptive resolution based on connection"),
            PopoverOption("1080p", "1080p FHD", "High-definition for Wi-Fi"),
            PopoverOption("720p", "720p HD", "Balanced for data saving"),
            PopoverOption("480p", "480p SD", "Low bandwidth on mobile")
        )
    }

    val audioDecoderOptions = remember { com.kuneplay.app.ui.player.AudioDecoderMode.entries }

    val preferredAudioOptions = remember {
        com.kuneplay.app.ui.player.PlaybackLanguageOptions.audioLanguages.map { (code, label) ->
            PopoverOption(code, label, if (code == "auto") "Use stream default track" else "Prefer $label audio when available")
        }
    }

    val preferredSubtitleOptions = remember {
        com.kuneplay.app.ui.player.PlaybackLanguageOptions.subtitleLanguages.map { (code, label) ->
            val desc = when (code) {
                "off" -> "Keep subtitles off unless manually turned on"
                "auto" -> "Use stream default subtitle track"
                else -> "Prefer $label subtitles; stay off if unavailable"
            }
            PopoverOption(code, label, desc)
        }
    }

    val seekOptions = remember {
        listOf(
            PopoverOption(5, "5 Seconds", "Precise scrub for short jumps"),
            PopoverOption(10, "10 Seconds", "Default double-tap jump"),
            PopoverOption(15, "15 Seconds", "Quick scene skip"),
            PopoverOption(30, "30 Seconds", "Extended jump")
        )
    }

    val fontOptions = remember {
        listOf(
            PopoverOption(CaptionFontStyle.SANS, "Clean Sans", "Modern crisp movie subtitles"),
            PopoverOption(CaptionFontStyle.SERIF, "Cinema Serif", "Classic arthouse editorial look"),
            PopoverOption(CaptionFontStyle.CONDENSED, "Condensed", "Bold tight theatrical style"),
            PopoverOption(CaptionFontStyle.MONO, "Typewriter", "Clean closed-caption mono")
        )
    }

    val edgeOptions = remember {
        listOf(
            PopoverOption(CaptionEdgeStyle.NONE, "None", "No shadow or border around text"),
            PopoverOption(CaptionEdgeStyle.DROP_SHADOW, "Soft Shadow", "Subtle cinema drop shadow"),
            PopoverOption(CaptionEdgeStyle.CRISP_OUTLINE, "Crisp Outline", "Sharp black outline for bright scenes"),
            PopoverOption(CaptionEdgeStyle.SOFT_GLOW, "Soft Glow", "Wide dark halo behind dialogue")
        )
    }

    val backgroundOptions = remember {
        listOf(
            PopoverOption(CaptionBackgroundStyle.NONE, "Transparent", "No box behind caption text"),
            PopoverOption(CaptionBackgroundStyle.SOFT_PILL, "Dark Pill", "Rounded smoked pill behind lines"),
            PopoverOption(CaptionBackgroundStyle.GLASS_PILL, "Glass Pill", "Translucent cinema glass with rim"),
            PopoverOption(CaptionBackgroundStyle.SOLID_BOX, "Solid Box", "High-contrast matte cinema bar")
        )
    }

    val animationOptions = remember {
        listOf(
            PopoverOption(CaptionAnimationStyle.NONE, "Off", "Instant swap with no transition"),
            PopoverOption(CaptionAnimationStyle.FADE, "Soft Fade", "Gentle cinema crossfade"),
            PopoverOption(CaptionAnimationStyle.SLIDE_UP, "Slide Up", "Smooth upward glide into view"),
            PopoverOption(CaptionAnimationStyle.SCALE_POP, "Soft Pop", "Subtle focus-in lift"),
            PopoverOption(CaptionAnimationStyle.OPTICAL_FOCUS, "Cinema Focus", "Gentle settle from slightly larger"),
            PopoverOption(CaptionAnimationStyle.SMOOTH_WIPE, "Smooth Wipe", "Clean left-to-right reveal")
        )
    }

    val bufferOptions = remember { listOf(25, 50, 75, 100) }

    SettingsScaffold(
        title = "Playback",
        onBack = onBack,
        modifier = modifier
    ) { hazeState ->

        // Upgraded Top Preview Card — "LIVE CINEMA & CAPTION STAGE"
        LiveCinemaCaptionStageCard(
            quality = defaultQuality,
            hardwareAcceleration = hardwareAccel,
            captionStyle = captionStyle,
            replayKey = captionReplayKey,
            onReplay = { captionReplayKey++ },
            bufferSizeMb = bufferSizeMb,
            seekInterval = seekInterval,
            hazeState = hazeState
        )

        // Section 1: Streaming & Quality
        OpenSettingsSectionHeader(title = "Streaming & Quality")

        // 1. Default Stream Quality Row
        OpenSettingsRow(
            title = "Default stream quality",
            subtitle = "Preferred video resolution when playback begins",
            trailingContent = {
                FrostedGlassDropdown(
                    options = qualityOptions,
                    selected = defaultQuality,
                    onSelected = { viewModel.setDefaultQuality(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 2. Video Buffer Size Row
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
                        text = "Video buffer size",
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
                        text = "Pre-loads forward video stream into memory",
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
                    text = "${bufferSizeMb} MB",
                    hazeState = hazeState
                )
            }

            MonochromeSegmentedPillRow(
                options = bufferOptions,
                selected = bufferSizeMb,
                onSelected = { viewModel.setBufferSizeMb(it) },
                hazeState = hazeState,
                labelProvider = { "${it}M" },
                isAllowed = { it <= viewModel.maxSupportedBufferSizeMb }
            )
        }

        // 3. Hardware Video Acceleration Row
        OpenSettingsToggleRow(
            title = "Hardware video acceleration",
            titleBadge = {
                SettingsMetadataChip(
                    text = "Restart required",
                    hazeState = hazeState
                )
            },
            subtitle = "Enables GPU surface decoding for 4K & HEVC",
            checked = hardwareAccel,
            onCheckedChange = { viewModel.setHardwareAcceleration(it) },
            hazeState = hazeState
        )

        // 4. Smart Stream Failover Row
        OpenSettingsToggleRow(
            title = "Smart stream failover",
            subtitle = "Switch to backup streams on stalls or dead links",
            checked = smartFailover,
            onCheckedChange = { viewModel.setSmartFailover(it) },
            hazeState = hazeState
        )

        // 5. Audio Passthrough Row
        OpenSettingsToggleRow(
            title = "Audio passthrough",
            subtitle = "Send Dolby and DTS audio directly to receivers",
            checked = audioPassthrough,
            onCheckedChange = { viewModel.setAudioPassthrough(it) },
            hazeState = hazeState
        )

        // 5b. Audio Decoder Engine Row (Auto / System / FFmpeg)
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
            Text(
                text = "Audio decoder",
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
                text = "FFmpeg decodes AC3, EAC3, DTS, TrueHD & multi-channel tracks",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 12.sp,
                    color = SettingsTokens.TextWhite54
                )
            )
            Spacer(modifier = Modifier.height(10.dp))
            MonochromeSegmentedPillRow(
                options = audioDecoderOptions,
                selected = audioDecoderMode,
                onSelected = { viewModel.setAudioDecoderMode(it) },
                hazeState = hazeState,
                labelProvider = { it.label }
            )
        }

        // 5c. Default Audio Language Row
        OpenSettingsRow(
            title = "Default audio language",
            subtitle = "Preferred audio track when multiple languages exist",
            trailingContent = {
                FrostedGlassDropdown(
                    options = preferredAudioOptions,
                    selected = preferredAudioLanguage,
                    onSelected = { viewModel.setPreferredAudioLanguage(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 6. Allow P2P Torrent Streams Row
        OpenSettingsToggleRow(
            title = "Allow P2P torrent streams",
            subtitle = "Include BitTorrent and magnet sources",
            checked = p2pStreamsEnabled,
            onCheckedChange = { viewModel.setP2pStreamsEnabled(it) },
            hazeState = hazeState
        )

        // Section 2: Controls & Automations
        OpenSettingsSectionHeader(title = "Controls & Automations")

        // 1. Seek Interval Row
        OpenSettingsRow(
            title = "Seek interval",
            subtitle = "Double tap to forward / rewind interval",
            trailingContent = {
                val currentSeekOption = seekOptions.firstOrNull { it.value == seekInterval }
                FrostedGlassDropdown(
                    options = seekOptions,
                    selected = seekInterval,
                    onSelected = { viewModel.setSeekInterval(it) },
                    hazeState = hazeState,
                    popoverWidth = 230.dp
                )
            }
        )

        // 2. Auto-Play Next Episode Row
        OpenSettingsToggleRow(
            title = "Auto-play next episode",
            subtitle = "Plays the subsequent chapter automatically",
            checked = autoPlayNext,
            onCheckedChange = { viewModel.setAutoPlayNext(it) },
            hazeState = hazeState
        )

        // 3. Next Episode Countdown Row
        OpenSettingsRow(
            title = "Next episode countdown",
            subtitle = "Seconds before next episode automatically starts",
            enabled = autoPlayNext,
            modifier = Modifier.alpha(if (autoPlayNext) 1f else 0.45f),
            trailingContent = {
                CustomGlassStepper(
                    value = countdownDuration,
                    unit = "s",
                    onValueChange = { viewModel.setCountdownDuration(it) },
                    min = 3,
                    max = 30,
                    step = 1,
                    enabled = autoPlayNext,
                    hazeState = hazeState
                )
            }
        )

        // 4. Auto-Skip Intro Row
        OpenSettingsToggleRow(
            title = "Auto-skip intro",
            subtitle = "Jumps past opening sequence automatically",
            checked = autoSkipIntro,
            onCheckedChange = { viewModel.setAutoSkipIntro(it) },
            hazeState = hazeState
        )

        // Sub-settings for Auto-Skip Intro (smooth spring expand/collapse)
        AnimatedVisibility(
            visible = autoSkipIntro,
            enter = if (reduceMotion) fadeIn(snap()) else expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) + fadeIn(tween(Motion.DurationEnter)),
            exit = if (reduceMotion) fadeOut(snap()) else shrinkVertically(tween(Motion.DurationExit)) + fadeOut(tween(Motion.DurationExit))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                OpenSettingsRow(
                    title = "Intro duration",
                    subtitle = "Seconds skipped on opening theme",
                    trailingContent = {
                        CustomGlassStepper(
                            value = skipIntroDuration,
                            unit = "s",
                            onValueChange = { viewModel.setSkipIntroDuration(it) },
                            min = 10,
                            max = 180,
                            step = 5,
                            hazeState = hazeState
                        )
                    }
                )

                OpenSettingsRow(
                    title = "Outro duration",
                    subtitle = "Seconds skipped at end credits",
                    trailingContent = {
                        CustomGlassStepper(
                            value = skipOutroDuration,
                            unit = "s",
                            onValueChange = { viewModel.setSkipOutroDuration(it) },
                            min = 10,
                            max = 180,
                            step = 5,
                            hazeState = hazeState
                        )
                    }
                )
            }
        }

        // Section 3: Subtitles & Captions
        OpenSettingsSectionHeader(title = "Subtitles & Captions")

        // 0. Quick 1-Tap Presets Strip
        val matchedPreset = remember(captionStyle) { SubtitlePreset.matchingPreset(captionStyle) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            Text(
                text = "Quick presets",
                style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                color = EuthopiarColors.TextWhite96
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
            ) {
                SubtitlePreset.entries.forEach { preset ->
                    val active = matchedPreset == preset
                    SettingsCaptionChip(
                        label = preset.label,
                        selected = active,
                        onClick = {
                            try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                            viewModel.applyCaptionPreset(preset)
                            captionReplayKey++
                        }
                    )
                }
            }
        }

        // 1. Caption Font Size Row
        OpenSettingsRow(
            title = "Caption font size",
            subtitle = "Display scale for dialogue text",
            trailingContent = {
                CustomGlassStepper(
                    value = subtitleSize,
                    unit = "sp",
                    onValueChange = { viewModel.setSubtitleSize(it) },
                    min = CaptionStyleConfig.MIN_FONT_SIZE_SP,
                    max = CaptionStyleConfig.MAX_FONT_SIZE_SP,
                    step = 2,
                    hazeState = hazeState
                )
            }
        )

        // 2. Font Style Row
        OpenSettingsRow(
            title = "Caption font",
            subtitle = "Typography style for dialogue lines",
            trailingContent = {
                FrostedGlassDropdown(
                    options = fontOptions,
                    selected = captionStyle.fontStyle,
                    onSelected = { viewModel.setCaptionFontStyle(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 3. Bold Weight Toggle
        OpenSettingsToggleRow(
            title = "Bold caption text",
            subtitle = "Makes dialogue thicker and easier to scan",
            checked = captionStyle.isBold,
            onCheckedChange = { viewModel.setCaptionBold(it) },
            hazeState = hazeState
        )

        // 4. Text Color Swatches Row (6 cinema colors)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Text color",
                    style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    color = EuthopiarColors.TextWhite96
                )
                Text(
                    text = SubtitleColors.displayLabel(captionStyle.color),
                    style = AppTypography.labelSmall,
                    color = EuthopiarColors.TextWhite54
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubtitleColors.allPresets.forEach { (key, color) ->
                    val selected = captionStyle.color.equals(key, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.RadioButton,
                                onClickLabel = SubtitleColors.displayLabel(key),
                                onClick = {
                                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                                    viewModel.setSubtitleColor(key)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (selected) 32.dp else 26.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selected) 2.2.dp else 0.75.dp,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }
        }

        // 5. Text Edge / Outline Style Row
        OpenSettingsRow(
            title = "Text edge & outline",
            subtitle = "Crisp outline or shadow for bright scenes",
            trailingContent = {
                FrostedGlassDropdown(
                    options = edgeOptions,
                    selected = captionStyle.edgeStyle,
                    onSelected = { viewModel.setCaptionEdgeStyle(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 6. Background Style + Conditional Opacity Slider
        OpenSettingsRow(
            title = "Caption background",
            subtitle = "Pill, cinema glass, or solid box behind text",
            trailingContent = {
                FrostedGlassDropdown(
                    options = backgroundOptions,
                    selected = captionStyle.backgroundStyle,
                    onSelected = { viewModel.setCaptionBackgroundStyle(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        AnimatedVisibility(
            visible = captionStyle.backgroundStyle != CaptionBackgroundStyle.NONE,
            enter = if (reduceMotion) fadeIn(snap()) else expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) + fadeIn(tween(Motion.DurationEnter)),
            exit = if (reduceMotion) fadeOut(snap()) else shrinkVertically(tween(Motion.DurationExit)) + fadeOut(tween(Motion.DurationExit))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Dimens.spacing8),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Background opacity",
                        style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        color = EuthopiarColors.TextWhite88
                    )
                    Text(
                        text = "${captionStyle.safeBackgroundOpacityPercent}%",
                        style = AppTypography.labelMedium.tabularNumbers(),
                        color = EuthopiarColors.TextWhite72
                    )
                }
                Slider(
                    value = captionStyle.safeBackgroundOpacityPercent.toFloat(),
                    onValueChange = { viewModel.setCaptionBackgroundOpacity(it.toInt().coerceIn(15, 95)) },
                    valueRange = 15f..95f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White.copy(alpha = 0.78f),
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 7. Caption Animation Row (auto-replays live preview stage on change!)
        OpenSettingsRow(
            title = "Caption animation",
            subtitle = "Smooth transition whenever a new line appears",
            trailingContent = {
                FrostedGlassDropdown(
                    options = animationOptions,
                    selected = captionStyle.animationStyle,
                    onSelected = {
                        viewModel.setCaptionAnimationStyle(it)
                        captionReplayKey++
                    },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // 8. Caption Placement: Vertical Zone + Horizontal Alignment + Height Slider
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacing12)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Caption position",
                    style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    color = EuthopiarColors.TextWhite96
                )
                SettingsCaptionSegmentedRow(
                    options = CaptionVerticalPosition.entries,
                    selected = captionStyle.verticalPosition,
                    labelFor = { it.label },
                    onSelect = {
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                        viewModel.setCaptionVerticalPosition(it)
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Horizontal alignment",
                    style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                    color = EuthopiarColors.TextWhite96
                )
                SettingsCaptionSegmentedRow(
                    options = CaptionHorizontalAlign.entries,
                    selected = captionStyle.horizontalAlign,
                    labelFor = { it.label },
                    onSelect = {
                        try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Exception) {}
                        viewModel.setCaptionHorizontalAlign(it)
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (captionStyle.verticalPosition == CaptionVerticalPosition.TOP) {
                            "Distance from top"
                        } else {
                            "Height from bottom"
                        },
                        style = AppTypography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium),
                        color = EuthopiarColors.TextWhite96
                    )
                    Text(
                        text = "${captionStyle.safeVerticalOffsetPercent}%",
                        style = AppTypography.labelMedium.tabularNumbers(),
                        color = EuthopiarColors.TextWhite72
                    )
                }
                Text(
                    text = "Nudge captions into black letterbox bars or above hardcoded text",
                    style = AppTypography.bodySmall,
                    color = EuthopiarColors.TextWhite54
                )
                Slider(
                    value = captionStyle.safeVerticalOffsetPercent.toFloat(),
                    onValueChange = { viewModel.setCaptionVerticalOffsetPercent((it / 2f).toInt() * 2) },
                    valueRange = 0f..CaptionStyleConfig.MAX_VERTICAL_OFFSET_PERCENT.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White.copy(alpha = 0.78f),
                        inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 9. External Online Subtitles Row
        OpenSettingsToggleRow(
            title = "External online subtitles",
            subtitle = "Auto-downloads OpenSubtitles & SubDL matching tracks",
            checked = externalSubtitlesEnabled,
            onCheckedChange = { viewModel.setExternalSubtitlesEnabled(it) },
            hazeState = hazeState
        )

        // 10. Default Subtitle Language Row
        OpenSettingsRow(
            title = "Default subtitle language",
            subtitle = "Preferred subtitle language (stays off if unavailable)",
            trailingContent = {
                FrostedGlassDropdown(
                    options = preferredSubtitleOptions,
                    selected = preferredSubtitleLanguage,
                    onSelected = { viewModel.setPreferredSubtitleLanguage(it) },
                    hazeState = hazeState,
                    popoverWidth = 240.dp
                )
            }
        )

        // Bottom "Reset playback defaults" pill
        SettingsResetPill(
            text = "Reset playback defaults",
            onClick = { showResetDialog = true },
            hazeState = hazeState
        )

        // Shared Glass Confirmation Dialog
        if (showResetDialog) {
            EuthopiarGlassDialog(
                title = "Reset playback defaults?",
                message = "This will return video stream quality, buffer memory allocation, seek jump intervals, countdown automations, and closed-caption styles to their original defaults.",
                confirmText = "Reset defaults",
                dismissText = "Cancel",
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
 * Cinema Viewport Glass Card — "LIVE CINEMA & CAPTION STAGE"
 * Reflects live typography, color, outline, backdrop, animation replay, and placement inside a 16:9 frame.
 */
@Composable
private fun LiveCinemaCaptionStageCard(
    quality: String,
    hardwareAcceleration: Boolean,
    captionStyle: CaptionStyleConfig,
    replayKey: Int,
    onReplay: () -> Unit,
    bufferSizeMb: Int,
    seekInterval: Int,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    // Smooth buffer progress fraction
    val targetBufferProgress = (bufferSizeMb.coerceIn(0, 100) / 100f)
    val animatedBufferProgress by animateFloatAsState(
        targetValue = targetBufferProgress,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.85f, stiffness = 400f),
        label = "bufferProgress"
    )

    // Hardware acceleration chip opacity
    val hwChipAlpha by animateFloatAsState(
        targetValue = if (hardwareAcceleration) 1f else 0.38f,
        animationSpec = if (reduceMotion) snap() else tween(Motion.DurationPopoverEnter),
        label = "hwChipAlpha"
    )

    val previewLine = if (replayKey % 2 == 0) {
        "\"I'm going to make him an offer he can't refuse.\""
    } else {
        "\"We'll always have Paris.\""
    }

    val stageAlignment = when (captionStyle.verticalPosition) {
        CaptionVerticalPosition.TOP -> when (captionStyle.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.TopStart
            CaptionHorizontalAlign.CENTER -> Alignment.TopCenter
            CaptionHorizontalAlign.END -> Alignment.TopEnd
        }
        CaptionVerticalPosition.LOWER_THIRD,
        CaptionVerticalPosition.BOTTOM -> when (captionStyle.horizontalAlign) {
            CaptionHorizontalAlign.START -> Alignment.BottomStart
            CaptionHorizontalAlign.CENTER -> Alignment.BottomCenter
            CaptionHorizontalAlign.END -> Alignment.BottomEnd
        }
    }
    val isTop = captionStyle.verticalPosition == CaptionVerticalPosition.TOP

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
            LiveCinemaTopTelemetryRow(
                quality = quality,
                hwChipAlpha = hwChipAlpha,
                hazeState = hazeState,
                onReplay = onReplay,
            )

            // Center Live Interactive Cinema Caption Viewport (142dp dark cinema frame with live placement!)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(142.dp)
                    .clip(ShapeM)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0A0C12),
                                Color(0xFF171C28),
                                Color(0xFF0D1017)
                            )
                        )
                    )
                    .border(
                        Dimens.HairlineWidth,
                        EuthopiarColors.HairlineDividerSubtle,
                        ShapeM
                    )
                    .padding(horizontal = Dimens.spacing12, vertical = Dimens.spacing8)
            ) {
                val frameHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val baseFraction = captionStyle.safeVerticalOffsetPercent / 100f
                val lowerThirdBonus = if (captionStyle.verticalPosition == CaptionVerticalPosition.LOWER_THIRD) 0.14f else 0f
                val shiftPx = frameHeightPx * (baseFraction + lowerThirdBonus).coerceAtMost(0.50f)

                AnimatedCaptionCue(
                    text = previewLine,
                    config = captionStyle,
                    fontSizeOverrideSp = (captionStyle.safeFontSizeSp * 0.85f).toInt().coerceIn(12, 26),
                    maxLines = 2,
                    replayKey = replayKey,
                    modifier = Modifier
                        .align(stageAlignment)
                        .graphicsLayer {
                            translationY = if (isTop) shiftPx else -shiftPx
                        }
                )
            }

            LiveCinemaBottomTelemetryRow(
                animatedBufferProgress = animatedBufferProgress,
                bufferSizeMb = bufferSizeMb,
                seekInterval = seekInterval,
            )
        }
    }
}

@Composable
private fun LiveCinemaTopTelemetryRow(
    quality: String,
    hwChipAlpha: Float,
    hazeState: HazeState,
    onReplay: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SettingsMetadataChip(
            text = if (quality == "Auto") "Auto (1080p)" else "$quality HD",
            hazeState = hazeState
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            Row(
                modifier = Modifier
                    .clip(ShapeS)
                    .background(EuthopiarColors.SurfaceMid)
                    .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeS)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Replay caption animation",
                        onClick = onReplay
                    )
                    .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = EuthopiarColors.TextWhite88,
                    modifier = Modifier.size(Dimens.iconXS)
                )
                Text(
                    text = "Replay",
                    style = AppTypography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = EuthopiarColors.TextWhite82
                    )
                )
            }

            Box(
                modifier = Modifier
                    .graphicsLayer { alpha = hwChipAlpha }
                    .clip(ShapeS)
                    .background(EuthopiarColors.SurfaceMid)
                    .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeS)
                    .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = EuthopiarColors.TextWhite96,
                        modifier = Modifier.size(Dimens.iconXS)
                    )
                    Text(
                        text = "HW Accel",
                        style = AppTypography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            color = EuthopiarColors.TextWhite82
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveCinemaBottomTelemetryRow(
    animatedBufferProgress: Float,
    bufferSizeMb: Int,
    seekInterval: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
        ) {
            Text(
                text = "Buffer",
                style = AppGlassTypography.sectionLabel.copy(
                    color = EuthopiarColors.TextWhite45
                )
            )

            Box(
                modifier = Modifier
                    .width(Dimens.spacing56)
                    .height(Dimens.spacing2)
                    .clip(CircleShape)
                    .background(EuthopiarColors.HairlineBorder)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = animatedBufferProgress
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .clip(CircleShape)
                        .background(EuthopiarColors.TextWhite88)
                )
            }

            Text(
                text = "$bufferSizeMb MB",
                style = AppTypography.labelSmall.copy(
                    fontWeight = FontWeight.Medium,
                    color = EuthopiarColors.TextWhite88
                ).tabularNumbers()
            )
        }

        Box(
            modifier = Modifier
                .clip(ShapeS)
                .background(EuthopiarColors.SurfaceMid)
                .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, ShapeS)
                .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing4)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = EuthopiarColors.TextWhite72,
                    modifier = Modifier.size(Dimens.iconXS)
                )
                Text(
                    text = "Seek ±${seekInterval}s",
                    style = AppTypography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = EuthopiarColors.TextWhite82
                    ).tabularNumbers()
                )
            }
        }
    }
}

@Composable
private fun SettingsCaptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(shape)
            .background(if (selected) Color.White else EuthopiarColors.SurfaceMid)
            .border(
                width = Dimens.HairlineWidth,
                color = if (selected) Color.White else EuthopiarColors.HairlineBorder,
                shape = shape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = AppTypography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) Color(0xFF0A0B0E) else EuthopiarColors.TextWhite88
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun <T> SettingsCaptionSegmentedRow(
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    val trackShape = RoundedCornerShape(12.dp)
    val cellShape = RoundedCornerShape(9.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(EuthopiarColors.SurfaceLow)
            .border(Dimens.HairlineWidth, EuthopiarColors.HairlineBorder, trackShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(cellShape)
                    .background(if (active) Color.White else Color.Transparent)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClickLabel = labelFor(option),
                        onClick = { onSelect(option) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelFor(option),
                    style = AppTypography.labelMedium.copy(
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) Color(0xFF0A0B0E) else EuthopiarColors.TextWhite72
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
