package com.kuneplay.app.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.ui.components.tvFocusable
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
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.HairlineWidth
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.tabularNumbers

enum class PlayerSidePanelType {
    NONE,
    SPEED,
    AUDIO_SUBTITLES,
    AUDIO,
    SUBTITLES,
    SETTINGS,
    SLEEP_TIMER,
    SOURCES,
    VIDEO_QUALITY
}

enum class SidePanelTab(val label: String) {
    AUDIO_SUBTITLES("Audio & Subtitles"),
    VIDEO_QUALITY("Video Quality"),
    STREAM_SOURCES("Stream Sources"),
    SPEED("Speed"),
    SLEEP_TIMER("Sleep Timer")
}

/**
 * Landscape Side Panel (Section 4.1).
 *
 * - Right-edge drawer: 360 dp width (or 45% screen width if narrow), full height, respecting insets.
 * - Sheet glass from tokens, hairline on left edge, 28 dp corners on the two left corners.
 * - Video remains visible to the left with a 30% black scrim over it (tap scrim or back closes).
 * - Header: scrollable tab row (13 sp medium) with 2 dp white underline for selected tab.
 * - Content: hairline-divided rows (>= 56 dp height, 16 dp side padding), no boxed rows.
 * - Selected row shows a 20 dp solid white circle with dark check on the right.
 * - Section labels: 11 sp uppercase, wide spacing, white 45%.
 * - Motion: enter 40 dp slide in + fade (320 ms ease-out), scrim in 240 ms; exit 240 ms ease-in.
 * - Tab crossfade: 180 ms. Row stagger: 40 ms for first 6 rows.
 */
@Composable
fun PlayerSidePanel(
    activePanel: PlayerSidePanelType,
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    audioTracks: List<AudioTrackOption>,
    selectedAudioTrack: AudioTrackOption,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    dialogueBoostLevel: DialogueBoostLevel = DialogueBoostLevel.OFF,
    onSelectDialogueBoost: (DialogueBoostLevel) -> Unit = {},
    isNightModeDrcEnabled: Boolean = false,
    onToggleNightModeDrc: (Boolean) -> Unit = {},
    selectedSleepTimer: SleepTimerOption = SleepTimerOption.OFF,
    sleepTimerRemainingSeconds: Int? = null,
    onSelectSleepTimer: (SleepTimerOption) -> Unit = {},
    subtitles: List<SubtitleOption>,
    selectedSubtitle: SubtitleOption,
    onSelectSubtitle: (SubtitleOption) -> Unit,
    subtitleOffsetMs: Long = 0L,
    onAdjustSubtitleOffset: (Long) -> Unit = {},
    onResetSubtitleOffset: () -> Unit = {},
    isSearchingExternalSubtitles: Boolean = false,
    onSearchExternalSubtitles: () -> Unit = {},
    subtitleSizeSp: Int = 18,
    subtitleColor: String = "WHITE",
    subtitleBackgroundEnabled: Boolean = false,
    subtitleOutline: Boolean = true,
    captionStyle: CaptionStyleConfig = CaptionStyleConfig(
        fontSizeSp = subtitleSizeSp,
        color = subtitleColor
    ),
    onApplySubtitlePreset: (SubtitlePreset) -> Unit = {},
    onSubtitleSizeChange: (Int) -> Unit = {},
    onSubtitleColorChange: (String) -> Unit = {},
    onCaptionFontStyleChange: (CaptionFontStyle) -> Unit = {},
    onCaptionBoldChange: (Boolean) -> Unit = {},
    onCaptionEdgeStyleChange: (CaptionEdgeStyle) -> Unit = {},
    onCaptionBackgroundStyleChange: (CaptionBackgroundStyle) -> Unit = {},
    onCaptionBackgroundOpacityChange: (Int) -> Unit = {},
    onCaptionAnimationStyleChange: (CaptionAnimationStyle) -> Unit = {},
    onCaptionVerticalPositionChange: (CaptionVerticalPosition) -> Unit = {},
    onCaptionHorizontalAlignChange: (CaptionHorizontalAlign) -> Unit = {},
    onCaptionVerticalOffsetChange: (Int) -> Unit = {},
    onResetCaptionStyle: () -> Unit = {},
    isSearchingStreams: Boolean = false,
    servers: List<ServerSourceOption>,
    selectedServer: ServerSourceOption?,
    onSelectServer: (ServerSourceOption) -> Unit,
    qualities: List<VideoQualityOption>,
    selectedQuality: VideoQualityOption? = null,
    onSelectQuality: (VideoQualityOption) -> Unit,
    aspectRatioMode: AspectRatioMode = AspectRatioMode.FIT,
    onSelectAspectRatio: (AspectRatioMode) -> Unit = {},
    videoDecoderMode: VideoDecoderMode = VideoDecoderMode.AUTO,
    activeVideoDecoderName: String? = null,
    onSelectVideoDecoderMode: (VideoDecoderMode) -> Unit = {},
    audioDecoderMode: AudioDecoderMode = AudioDecoderMode.AUTO,
    activeAudioDecoderName: String? = null,
    onSelectAudioDecoderMode: (AudioDecoderMode) -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    isPipSupported: Boolean = false,
    onEnterPip: () -> Unit = {},
    onLockScreen: () -> Unit = {},
    seekIntervalSeconds: Int = 10,
    onSelectSeekInterval: (Int) -> Unit = {},
    smartFailoverEnabled: Boolean = false,
    onToggleSmartFailover: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    onInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (activePanel == PlayerSidePanelType.NONE) return

    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp.toFloat()
    val drawerWidth = PlayerMotionMath.calculateDrawerWidth(screenWidthDp).dp

    val activeTitle = when (activePanel) {
        PlayerSidePanelType.AUDIO -> "Audio Tracks"
        PlayerSidePanelType.SUBTITLES -> "Subtitles"
        PlayerSidePanelType.AUDIO_SUBTITLES -> "Audio & Subtitles"
        PlayerSidePanelType.SOURCES -> "Sources"
        PlayerSidePanelType.SPEED -> "Playback Speed"
        PlayerSidePanelType.SETTINGS -> "Player Settings"
        PlayerSidePanelType.SLEEP_TIMER -> "Sleep Timer"
        PlayerSidePanelType.VIDEO_QUALITY -> "Video Quality"
        else -> "Options"
    }

    val activeIconRes = when (activePanel) {
        PlayerSidePanelType.AUDIO -> R.drawable.ic_player_audio
        PlayerSidePanelType.SUBTITLES -> R.drawable.ic_player_subtitles
        PlayerSidePanelType.AUDIO_SUBTITLES -> R.drawable.ic_player_audio
        PlayerSidePanelType.SOURCES -> R.drawable.ic_player_sources
        PlayerSidePanelType.SPEED -> R.drawable.ic_player_speed
        PlayerSidePanelType.SETTINGS -> R.drawable.ic_player_tuning
        PlayerSidePanelType.SLEEP_TIMER -> R.drawable.ic_player_tuning
        PlayerSidePanelType.VIDEO_QUALITY -> R.drawable.ic_quality_fhd
        else -> R.drawable.ic_player_tuning
    }

    BackHandler { onDismiss() }

    Box(modifier = modifier.fillMaxSize()) {
        // Scrim over video (30% black). Tapping scrim dismisses panel.
        AnimatedVisibility(
            visible = activePanel != PlayerSidePanelType.NONE,
            enter = fadeIn(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeInMs else PlayerTokens.SidePanelScrimFadeMs)),
            exit = fadeOut(tween(if (reduceMotion) PlayerTokens.ReduceMotionFadeOutMs else PlayerTokens.SidePanelScrimFadeMs))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PlayerTokens.SidePanelScrim)
                    .pointerInput(Unit) {
                        detectTapGestures { onDismiss() }
                    }
            )
        }

        // Right-Edge Drawer
        AnimatedVisibility(
            visible = activePanel != PlayerSidePanelType.NONE,
            enter = if (reduceMotion) {
                fadeIn(tween(PlayerTokens.ReduceMotionFadeInMs))
            } else {
                slideInHorizontally(
                    initialOffsetX = { it },
                    animationSpec = tween(PlayerTokens.SidePanelEnterMs, easing = PlayerTokens.EaseOut)
                ) + fadeIn(tween(PlayerTokens.SidePanelEnterMs, easing = PlayerTokens.EaseOut))
            },
            exit = if (reduceMotion) {
                fadeOut(tween(PlayerTokens.ReduceMotionFadeOutMs))
            } else {
                slideOutHorizontally(
                    targetOffsetX = { it },
                    animationSpec = tween(PlayerTokens.SidePanelExitMs, easing = PlayerTokens.EaseIn)
                ) + fadeOut(tween(PlayerTokens.SidePanelExitMs, easing = PlayerTokens.EaseIn))
            },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Box(
                modifier = Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .sheetGlass(shape = PlayerTokens.RadiusSidePanel, border = false)
                    .sheetLeftHairline()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = Dimens.spacing16,
                                start = Dimens.spacing20,
                                end = Dimens.spacing12,
                                bottom = Dimens.spacing12
                            ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                            modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
                        ) {
                            Icon(
                                painter = painterResource(id = activeIconRes),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(Dimens.iconM)
                            )
                            Text(
                                text = activeTitle,
                                style = PlayerTokens.SheetHeadline.copy(fontSize = 20.sp, lineHeight = 24.sp),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val closePanelPressState = rememberLiquidPressState()
                        val closePanelPressProgress = animateLiquidPressProgress(closePanelPressState.isPressed)
                        Box(
                            modifier = Modifier
                                .size(Dimens.minTouchTarget)
                                .playerPressable(
                                    pressState = closePanelPressState,
                                    liquidSwellScale = EuthopiarMotionTokens.LiquidButtonSwellScaleCircle,
                                    role = Role.Button,
                                    onClickLabel = "Close",
                                    onClick = onDismiss
                                )
                                .tvFocusable(shape = PlayerTokens.RadiusCircle),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(Dimens.chipHeight)
                                    .videoOverlayGlass(
                                        shape = PlayerTokens.RadiusCircle,
                                        pressState = closePanelPressState,
                                        pressProgress = closePanelPressProgress
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Close",
                                    tint = Color.White,
                                    modifier = Modifier.size(Dimens.iconM)
                                )
                            }
                        }
                    }

                    // Hairline under header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HairlineWidth)
                            .background(EuthopiarColors.HairlineDivider)
                    )

                    // Dedicated panel content (NO global multi-tab strip!)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        when (activePanel) {
                            PlayerSidePanelType.AUDIO -> {
                                AudioOnlyTabContent(
                                    audioTracks = audioTracks,
                                    selectedAudioTrack = selectedAudioTrack,
                                    onSelectAudioTrack = onSelectAudioTrack,
                                    dialogueBoostLevel = dialogueBoostLevel,
                                    onSelectDialogueBoost = onSelectDialogueBoost,
                                    isNightModeDrcEnabled = isNightModeDrcEnabled,
                                    onToggleNightModeDrc = onToggleNightModeDrc
                                )
                            }
                            PlayerSidePanelType.SUBTITLES -> {
                                SubtitlesOnlyTabContent(
                                    subtitles = subtitles,
                                    selectedSubtitle = selectedSubtitle,
                                    onSelectSubtitle = onSelectSubtitle,
                                    subtitleOffsetMs = subtitleOffsetMs,
                                    onAdjustSubtitleOffset = onAdjustSubtitleOffset,
                                    onResetSubtitleOffset = onResetSubtitleOffset,
                                    isSearchingExternalSubtitles = isSearchingExternalSubtitles,
                                    onSearchExternalSubtitles = onSearchExternalSubtitles,
                                    captionStyle = captionStyle,
                                    onApplySubtitlePreset = onApplySubtitlePreset,
                                    onSubtitleSizeChange = onSubtitleSizeChange,
                                    onSubtitleColorChange = onSubtitleColorChange,
                                    onCaptionFontStyleChange = onCaptionFontStyleChange,
                                    onCaptionBoldChange = onCaptionBoldChange,
                                    onCaptionEdgeStyleChange = onCaptionEdgeStyleChange,
                                    onCaptionBackgroundStyleChange = onCaptionBackgroundStyleChange,
                                    onCaptionBackgroundOpacityChange = onCaptionBackgroundOpacityChange,
                                    onCaptionAnimationStyleChange = onCaptionAnimationStyleChange,
                                    onCaptionVerticalPositionChange = onCaptionVerticalPositionChange,
                                    onCaptionHorizontalAlignChange = onCaptionHorizontalAlignChange,
                                    onCaptionVerticalOffsetChange = onCaptionVerticalOffsetChange,
                                    onResetCaptionStyle = onResetCaptionStyle,
                                    onInteraction = onInteraction
                                )
                            }
                            PlayerSidePanelType.AUDIO_SUBTITLES -> {
                                AudioSubtitlesTabContent(
                                    audioTracks = audioTracks,
                                    selectedAudioTrack = selectedAudioTrack,
                                    onSelectAudioTrack = onSelectAudioTrack,
                                    subtitles = subtitles,
                                    selectedSubtitle = selectedSubtitle,
                                    onSelectSubtitle = onSelectSubtitle,
                                    subtitleOffsetMs = subtitleOffsetMs,
                                    onAdjustSubtitleOffset = onAdjustSubtitleOffset,
                                    onResetSubtitleOffset = onResetSubtitleOffset
                                )
                            }
                            PlayerSidePanelType.SOURCES -> {
                                SourcesListContent(
                                    servers = servers,
                                    selectedServer = selectedServer,
                                    isSearching = isSearchingStreams,
                                    onSelectServer = { server ->
                                        onSelectServer(server)
                                        onDismiss()
                                    }
                                )
                            }
                            PlayerSidePanelType.SPEED -> {
                                SpeedTabContent(
                                    playbackSpeed = playbackSpeed,
                                    onSelectSpeed = onSelectSpeed
                                )
                            }
                            PlayerSidePanelType.SETTINGS -> {
                                PlayerSettingsPanelContent(
                                    aspectRatioMode = aspectRatioMode,
                                    onSelectAspectRatio = onSelectAspectRatio,
                                    videoDecoderMode = videoDecoderMode,
                                    activeVideoDecoderName = activeVideoDecoderName,
                                    onSelectVideoDecoderMode = onSelectVideoDecoderMode,
                                    audioDecoderMode = audioDecoderMode,
                                    activeAudioDecoderName = activeAudioDecoderName,
                                    onSelectAudioDecoderMode = onSelectAudioDecoderMode,
                                    onOpenSleepTimer = onOpenSleepTimer,
                                    isPipSupported = isPipSupported,
                                    onEnterPip = onEnterPip,
                                    onLockScreen = onLockScreen,
                                    seekIntervalSeconds = seekIntervalSeconds,
                                    onSelectSeekInterval = onSelectSeekInterval,
                                    smartFailoverEnabled = smartFailoverEnabled,
                                    onToggleSmartFailover = onToggleSmartFailover,
                                    dialogueBoostLevel = dialogueBoostLevel,
                                    onSelectDialogueBoost = onSelectDialogueBoost,
                                    isNightModeDrcEnabled = isNightModeDrcEnabled,
                                    onToggleNightModeDrc = onToggleNightModeDrc
                                )
                            }
                            PlayerSidePanelType.SLEEP_TIMER -> {
                                SleepTimerTabContent(
                                    selectedSleepTimer = selectedSleepTimer,
                                    sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                                    onSelectSleepTimer = onSelectSleepTimer
                                )
                            }
                            PlayerSidePanelType.VIDEO_QUALITY -> {
                                QualityTabContent(
                                    qualities = qualities,
                                    selectedQuality = selectedQuality ?: VideoQualityOption("auto", "Auto (Adaptive)", isAuto = true),
                                    onSelectQuality = onSelectQuality
                                )
                            }
                            else -> {}
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dedicated Audio Only Tab Content with generous breathing room.
 * Minimum row height 62dp, 20dp padding, Dialogue Boost & Night Mode DRC sections.
 */
@Composable
private fun AudioOnlyTabContent(
    audioTracks: List<AudioTrackOption>,
    selectedAudioTrack: AudioTrackOption,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    dialogueBoostLevel: DialogueBoostLevel,
    onSelectDialogueBoost: (DialogueBoostLevel) -> Unit,
    isNightModeDrcEnabled: Boolean,
    onToggleNightModeDrc: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Section: Audio tracks
        item {
            Text(
                text = "Audio tracks",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        val displayTracks = audioTracks.filter { it.displayName.isNotBlank() && !it.displayName.contains("Track -1", ignoreCase = true) }
        if (displayTracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing24),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No additional audio tracks found",
                        style = PlayerTokens.SheetSubtitle,
                        color = EuthopiarColors.TextWhite72
                    )
                }
            }
        } else {
            itemsIndexed(displayTracks) { idx, track ->
                val isSelected = track.id == selectedAudioTrack.id
                DrawerSelectionRow(
                    title = track.displayName,
                    meta = if (track.isAuto) "Default Track" else null,
                    isSelected = isSelected,
                    onClick = { onSelectAudioTrack(track) }
                )
            }
        }

        // Section: Audio enhancements
        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Audio enhancements",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing12, bottom = Dimens.spacing8)
            )
        }

        // Dialogue Boost Selection Row (Section 3.5)
        item {
            ResponsiveDialogueBoostControl(
                selectedLevel = dialogueBoostLevel,
                onSelectLevel = onSelectDialogueBoost
            )
        }

        // Night Mode DRC Row
        item {
            DrawerActionToggleRow(
                title = "Night Mode DRC",
                subtitle = "Compresses dynamic range so loud sounds are tempered",
                checked = isNightModeDrcEnabled,
                onCheckedChange = onToggleNightModeDrc
            )
        }
    }
}

/**
 * Dedicated Subtitles Only Tab Content with clean Tracks | Style & Place switcher.
 */
@Composable
private fun SubtitlesOnlyTabContent(
    subtitles: List<SubtitleOption>,
    selectedSubtitle: SubtitleOption,
    onSelectSubtitle: (SubtitleOption) -> Unit,
    subtitleOffsetMs: Long,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    isSearchingExternalSubtitles: Boolean,
    onSearchExternalSubtitles: () -> Unit,
    captionStyle: CaptionStyleConfig,
    onApplySubtitlePreset: (SubtitlePreset) -> Unit,
    onSubtitleSizeChange: (Int) -> Unit,
    onSubtitleColorChange: (String) -> Unit,
    onCaptionFontStyleChange: (CaptionFontStyle) -> Unit,
    onCaptionBoldChange: (Boolean) -> Unit,
    onCaptionEdgeStyleChange: (CaptionEdgeStyle) -> Unit,
    onCaptionBackgroundStyleChange: (CaptionBackgroundStyle) -> Unit,
    onCaptionBackgroundOpacityChange: (Int) -> Unit,
    onCaptionAnimationStyleChange: (CaptionAnimationStyle) -> Unit,
    onCaptionVerticalPositionChange: (CaptionVerticalPosition) -> Unit,
    onCaptionHorizontalAlignChange: (CaptionHorizontalAlign) -> Unit,
    onCaptionVerticalOffsetChange: (Int) -> Unit,
    onResetCaptionStyle: () -> Unit,
    onInteraction: () -> Unit
) {
    var activeSubTab by remember { mutableIntStateOf(0) } // 0 = Tracks, 1 = Style & Place
    var previewReplayKey by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Sleek 2-segment switcher: Tracks | Style & Place
        val switcherShape = RoundedCornerShape(11.dp)
        val activeCellShape = RoundedCornerShape(8.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12)
                .clip(switcherShape)
                .background(Color.White.copy(alpha = 0.06f))
                .border(HairlineWidth, Color.White.copy(alpha = 0.12f), switcherShape)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf("Tracks", "Style & Place").forEachIndexed { idx, label ->
                val selected = activeSubTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(activeCellShape)
                        .background(if (selected) Color.White else Color.Transparent)
                        .playerPressable(
                            role = Role.Tab,
                            onClickLabel = label,
                            onClick = {
                                activeSubTab = idx
                                onInteraction()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = PlayerTokens.PillText.copy(
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (selected) Color(0xFF0A0B0E) else EuthopiarColors.TextWhite72,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (activeSubTab == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
                contentPadding = PaddingValues(bottom = Dimens.spacing24)
            ) {
                item {
                    Text(
                        text = "Subtitles",
                        style = PlayerTokens.SectionLabel,
                        modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing8, bottom = Dimens.spacing8)
                    )
                }

                val isOffSelected = selectedSubtitle.id == "off" || selectedSubtitle.label.equals("Off", ignoreCase = true)
                item {
                    DrawerSelectionRow(
                        title = "Off",
                        meta = "Disable subtitles",
                        isSelected = isOffSelected,
                        onClick = { onSelectSubtitle(SubtitleOption("off", "Off")) }
                    )
                }

                val displaySubs = subtitles.filter { it.id != "off" && !it.label.equals("Off", ignoreCase = true) }
                itemsIndexed(displaySubs) { _, sub ->
                    val isSelected = sub.id == selectedSubtitle.id
                    DrawerSelectionRow(
                        title = sub.label,
                        meta = sub.language ?: "Subtitles",
                        isSelected = isSelected,
                        onClick = { onSelectSubtitle(sub) }
                    )
                }

                // Online Subtitle Search Button (48dp touch height)
                item {
                    val searchSubPressState = rememberLiquidPressState()
                    val searchSubPressProgress = animateLiquidPressProgress(searchSubPressState.isPressed)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(Dimens.buttonHeight)
                                .playerPressable(
                                    pressState = searchSubPressState,
                                    role = Role.Button,
                                    onClickLabel = "Search Online Subtitles",
                                    onClick = onSearchExternalSubtitles
                                )
                                .tvFocusable(shape = PlayerTokens.RadiusPill)
                                .videoOverlayGlass(
                                    shape = PlayerTokens.RadiusPill,
                                    pressState = searchSubPressState,
                                    pressProgress = searchSubPressProgress
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSearchingExternalSubtitles) {
                                BufferingSpinnerArc(modifier = Modifier.size(Dimens.iconM))
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_player_subtitles),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(Dimens.iconM)
                                    )
                                    Text(
                                        text = "Search Online Subtitles",
                                        style = PlayerTokens.PillText,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Subtitle Sync / Delay Adjustment
                item {
                    Spacer(modifier = Modifier.height(Dimens.spacing12))
                    Text(
                        text = "Subtitle synchronization",
                        style = PlayerTokens.SectionLabel,
                        modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing8, bottom = Dimens.spacing8)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Offset",
                                style = PlayerTokens.RowTitle
                            )
                            Text(
                                text = if (subtitleOffsetMs == 0L) "0 ms" else "${subtitleOffsetMs} ms",
                                style = PlayerTokens.Timecode,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.height(Dimens.spacing8))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)
                        ) {
                            listOf(
                                "-250ms" to { onAdjustSubtitleOffset(-250L) },
                                "-50ms" to { onAdjustSubtitleOffset(-50L) },
                                "Reset" to onResetSubtitleOffset,
                                "+50ms" to { onAdjustSubtitleOffset(50L) },
                                "+250ms" to { onAdjustSubtitleOffset(250L) }
                            ).forEach { (label, action) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(Dimens.minTouchTarget)
                                        .playerPressable(role = Role.Button, onClickLabel = label, onClick = action),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(Dimens.chipHeight)
                                            .videoOverlayGlass(shape = PlayerTokens.RadiusPill),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = PlayerTokens.PillText.copy(fontSize = 11.sp),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(Dimens.spacing8))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = Dimens.spacing20)
                            .height(HairlineWidth)
                            .background(EuthopiarColors.HairlineDivider)
                    )
                }
            }
        } else {
            val activePreset = remember(captionStyle) { SubtitlePreset.matchingPreset(captionStyle) }
            val sampleLine = if (previewReplayKey % 2 == 0) {
                "We'll always have Paris."
            } else {
                "Here's looking at you, kid."
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                contentPadding = PaddingValues(start = Dimens.spacing20, end = Dimens.spacing20, bottom = 28.dp)
            ) {
                // Live Compact Preview Stage
                item {
                    val stageShape = RoundedCornerShape(12.dp)
                    val previewAlignment = when (captionStyle.verticalPosition) {
                        CaptionVerticalPosition.TOP -> when (captionStyle.horizontalAlign) {
                            CaptionHorizontalAlign.START -> Alignment.TopStart
                            CaptionHorizontalAlign.CENTER -> Alignment.TopCenter
                            CaptionHorizontalAlign.END -> Alignment.TopEnd
                        }
                        CaptionVerticalPosition.LOWER_THIRD -> when (captionStyle.horizontalAlign) {
                            CaptionHorizontalAlign.START -> Alignment.CenterStart
                            CaptionHorizontalAlign.CENTER -> Alignment.Center
                            CaptionHorizontalAlign.END -> Alignment.CenterEnd
                        }
                        CaptionVerticalPosition.BOTTOM -> when (captionStyle.horizontalAlign) {
                            CaptionHorizontalAlign.START -> Alignment.BottomStart
                            CaptionHorizontalAlign.CENTER -> Alignment.BottomCenter
                            CaptionHorizontalAlign.END -> Alignment.BottomEnd
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp)
                            .clip(stageShape)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF141822), Color(0xFF0A0C12), Color(0xFF12151E))
                                )
                            )
                            .border(HairlineWidth, Color.White.copy(alpha = 0.14f), stageShape)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        AnimatedCaptionCue(
                            text = sampleLine,
                            config = captionStyle,
                            fontSizeOverrideSp = (captionStyle.safeFontSizeSp * 0.78f).toInt().coerceIn(12, 22),
                            maxLines = 2,
                            replayKey = previewReplayKey,
                            modifier = Modifier.align(previewAlignment)
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(HairlineWidth, Color.White.copy(alpha = 0.16f), CircleShape)
                                .playerPressable(
                                    role = Role.Button,
                                    onClickLabel = "Replay caption animation",
                                    onClick = {
                                        previewReplayKey++
                                        onInteraction()
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Replay",
                                tint = EuthopiarColors.TextWhite82,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // 1-Tap Cinema Presets
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "Presets", style = PlayerTokens.SectionLabel)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SubtitlePreset.entries.forEach { preset ->
                                val selected = activePreset == preset
                                DrawerCaptionOptionChip(
                                    label = preset.label,
                                    selected = selected,
                                    onClick = {
                                        onApplySubtitlePreset(preset)
                                        previewReplayKey++
                                        onInteraction()
                                    }
                                )
                            }
                        }
                    }
                }

                // Size & Bold
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "Text size", style = PlayerTokens.RowTitle)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DrawerCaptionOptionChip(
                                label = "−",
                                selected = false,
                                onClick = {
                                    onSubtitleSizeChange((captionStyle.safeFontSizeSp - 2).coerceAtLeast(CaptionStyleConfig.MIN_FONT_SIZE_SP))
                                    onInteraction()
                                }
                            )
                            Text(
                                text = "${captionStyle.safeFontSizeSp}sp",
                                style = PlayerTokens.Timecode.tabularNumbers(),
                                color = Color.White
                            )
                            DrawerCaptionOptionChip(
                                label = "+",
                                selected = false,
                                onClick = {
                                    onSubtitleSizeChange((captionStyle.safeFontSizeSp + 2).coerceAtMost(CaptionStyleConfig.MAX_FONT_SIZE_SP))
                                    onInteraction()
                                }
                            )
                        }
                    }
                }

                // 6 Cinema Text Colors
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "Text color", style = PlayerTokens.SectionLabel)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubtitleColors.allPresets.forEach { (key, color) ->
                                val selected = captionStyle.color.equals(key, ignoreCase = true)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .playerPressable(
                                            role = Role.RadioButton,
                                            onClickLabel = SubtitleColors.displayLabel(key),
                                            onClick = {
                                                onSubtitleColorChange(key)
                                                onInteraction()
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(if (selected) 30.dp else 24.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                            .border(
                                                width = if (selected) 2.dp else 0.75.dp,
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.28f),
                                                shape = CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                // Font Style + Bold
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "Font", style = PlayerTokens.SectionLabel)
                            DrawerCaptionOptionChip(
                                label = if (captionStyle.isBold) "Bold · On" else "Bold · Off",
                                selected = captionStyle.isBold,
                                onClick = {
                                    onCaptionBoldChange(!captionStyle.isBold)
                                    onInteraction()
                                }
                            )
                        }
                        DrawerCaptionSegmentedRow(
                            options = CaptionFontStyle.entries,
                            selected = captionStyle.fontStyle,
                            labelFor = { it.shortLabel },
                            onSelect = {
                                onCaptionFontStyleChange(it)
                                onInteraction()
                            }
                        )
                    }
                }

                // Edge / Outline Style
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "Text edge", style = PlayerTokens.SectionLabel)
                        DrawerCaptionSegmentedRow(
                            options = CaptionEdgeStyle.entries,
                            selected = captionStyle.edgeStyle,
                            labelFor = { it.shortLabel },
                            onSelect = {
                                onCaptionEdgeStyleChange(it)
                                onInteraction()
                            }
                        )
                    }
                }

                // Background Style + Opacity
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "Background", style = PlayerTokens.SectionLabel)
                        DrawerCaptionSegmentedRow(
                            options = CaptionBackgroundStyle.entries,
                            selected = captionStyle.backgroundStyle,
                            labelFor = { it.shortLabel },
                            onSelect = {
                                onCaptionBackgroundStyleChange(it)
                                onInteraction()
                            }
                        )
                        AnimatedVisibility(visible = captionStyle.backgroundStyle != CaptionBackgroundStyle.NONE) {
                            Column(modifier = Modifier.padding(top = 4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Backdrop opacity",
                                        style = PlayerTokens.SheetSubtitle,
                                        color = EuthopiarColors.TextWhite72
                                    )
                                    Text(
                                        text = "${captionStyle.safeBackgroundOpacityPercent}%",
                                        style = PlayerTokens.Timecode.tabularNumbers(),
                                        color = Color.White
                                    )
                                }
                                Slider(
                                    value = captionStyle.safeBackgroundOpacityPercent.toFloat(),
                                    onValueChange = {
                                        onCaptionBackgroundOpacityChange(it.toInt().coerceIn(15, 95))
                                        onInteraction()
                                    },
                                    valueRange = 15f..95f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = Color.White.copy(alpha = 0.78f),
                                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                    ),
                                    modifier = Modifier.fillMaxWidth().height(28.dp)
                                )
                            }
                        }
                    }
                }

                // Caption Animations (2 clean rows of 3)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = "Animation", style = PlayerTokens.SectionLabel)
                        val row1 = CaptionAnimationStyle.entries.take(3)
                        val row2 = CaptionAnimationStyle.entries.drop(3)
                        DrawerCaptionSegmentedRow(
                            options = row1,
                            selected = captionStyle.animationStyle,
                            labelFor = { it.shortLabel },
                            onSelect = {
                                onCaptionAnimationStyleChange(it)
                                previewReplayKey++
                                onInteraction()
                            }
                        )
                        DrawerCaptionSegmentedRow(
                            options = row2,
                            selected = captionStyle.animationStyle,
                            labelFor = { it.shortLabel },
                            onSelect = {
                                onCaptionAnimationStyleChange(it)
                                previewReplayKey++
                                onInteraction()
                            }
                        )
                    }
                }

                // Placement: Vertical Position + Horizontal Align + Height Offset
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(text = "Placement", style = PlayerTokens.SectionLabel)
                        DrawerCaptionSegmentedRow(
                            options = CaptionVerticalPosition.entries,
                            selected = captionStyle.verticalPosition,
                            labelFor = { it.shortLabel },
                            onSelect = {
                                onCaptionVerticalPositionChange(it)
                                onInteraction()
                            }
                        )
                        DrawerCaptionSegmentedRow(
                            options = CaptionHorizontalAlign.entries,
                            selected = captionStyle.horizontalAlign,
                            labelFor = { it.label },
                            onSelect = {
                                onCaptionHorizontalAlignChange(it)
                                onInteraction()
                            }
                        )
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (captionStyle.verticalPosition == CaptionVerticalPosition.TOP) {
                                        "Top distance"
                                    } else {
                                        "Height from bottom"
                                    },
                                    style = PlayerTokens.SheetSubtitle,
                                    color = EuthopiarColors.TextWhite72
                                )
                                Text(
                                    text = "${captionStyle.safeVerticalOffsetPercent}%",
                                    style = PlayerTokens.Timecode.tabularNumbers(),
                                    color = Color.White
                                )
                            }
                            Slider(
                                value = captionStyle.safeVerticalOffsetPercent.toFloat(),
                                onValueChange = {
                                    onCaptionVerticalOffsetChange(
                                        (it / 2f).toInt() * 2
                                    )
                                    onInteraction()
                                },
                                valueRange = 0f..CaptionStyleConfig.MAX_VERTICAL_OFFSET_PERCENT.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White.copy(alpha = 0.78f),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.fillMaxWidth().height(28.dp)
                            )
                        }
                    }
                }

                // Reset Caption Style
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(HairlineWidth, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                            .playerPressable(
                                role = Role.Button,
                                onClickLabel = "Reset caption style",
                                onClick = {
                                    onResetCaptionStyle()
                                    previewReplayKey++
                                    onInteraction()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Reset caption style",
                            style = PlayerTokens.PillText.copy(fontSize = 12.sp),
                            color = EuthopiarColors.TextWhite82
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerCaptionOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .background(if (selected) Color.White else Color.White.copy(alpha = 0.07f))
            .border(
                HairlineWidth,
                if (selected) Color.White else Color.White.copy(alpha = 0.14f),
                shape
            )
            .playerPressable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = PlayerTokens.PillText.copy(
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) Color(0xFF0A0B0E) else EuthopiarColors.TextWhite88,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun <T> DrawerCaptionSegmentedRow(
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit
) {
    val trackShape = RoundedCornerShape(10.dp)
    val cellShape = RoundedCornerShape(7.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(Color.White.copy(alpha = 0.055f))
            .border(HairlineWidth, Color.White.copy(alpha = 0.12f), trackShape)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEach { option ->
            val isActive = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(cellShape)
                    .background(if (isActive) Color.White else Color.Transparent)
                    .playerPressable(
                        role = Role.RadioButton,
                        onClickLabel = labelFor(option),
                        onClick = { onSelect(option) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelFor(option),
                    style = PlayerTokens.PillText.copy(
                        fontSize = 11.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (isActive) Color(0xFF0A0B0E) else EuthopiarColors.TextWhite72,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Audio & Subtitles Tab Content.
 */
@Composable
private fun AudioSubtitlesTabContent(
    audioTracks: List<AudioTrackOption>,
    selectedAudioTrack: AudioTrackOption,
    onSelectAudioTrack: (AudioTrackOption) -> Unit,
    subtitles: List<SubtitleOption>,
    selectedSubtitle: SubtitleOption,
    onSelectSubtitle: (SubtitleOption) -> Unit,
    subtitleOffsetMs: Long,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Dimens.spacing24)
    ) {
        item {
            Text(
                text = "Audio",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        val displayTracks = audioTracks.filter { it.displayName.isNotBlank() && !it.displayName.contains("Track -1", ignoreCase = true) }
        itemsIndexed(displayTracks) { idx, track ->
            val isSelected = track.id == selectedAudioTrack.id
            DrawerSelectionRow(
                title = track.displayName,
                meta = if (track.isAuto) "Default" else null,
                isSelected = isSelected,
                onClick = { onSelectAudioTrack(track) }
            )
        }

        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Subtitles",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing8, bottom = Dimens.spacing8)
            )
        }

        val isOffSelected = selectedSubtitle.id == "off" || selectedSubtitle.label.equals("Off", ignoreCase = true)
        item {
            DrawerSelectionRow(
                title = "Off",
                meta = null,
                isSelected = isOffSelected,
                onClick = { onSelectSubtitle(SubtitleOption("off", "Off")) }
            )
        }

        val displaySubs = subtitles.filter { it.id != "off" && !it.label.equals("Off", ignoreCase = true) }
        itemsIndexed(displaySubs) { idx, sub ->
            val isSelected = sub.id == selectedSubtitle.id
            DrawerSelectionRow(
                title = sub.label,
                meta = sub.language,
                isSelected = isSelected,
                onClick = { onSelectSubtitle(sub) }
            )
        }

        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Subtitle timing",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing8, bottom = Dimens.spacing8)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = Dimens.spacing20),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Delay: ${subtitleOffsetMs}ms",
                    style = PlayerTokens.RowTitle.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8)) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = Dimens.minTouchTarget)
                            .playerPressable(role = Role.Button, onClickLabel = "-50ms", onClick = { onAdjustSubtitleOffset(-50L) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(Dimens.chipHeight)
                                .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                                .padding(horizontal = Dimens.spacing12),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "-50ms", style = PlayerTokens.PillText, maxLines = 1, softWrap = false)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = Dimens.minTouchTarget)
                            .playerPressable(role = Role.Button, onClickLabel = "+50ms", onClick = { onAdjustSubtitleOffset(50L) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .height(Dimens.chipHeight)
                                .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                                .padding(horizontal = Dimens.spacing12),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "+50ms", style = PlayerTokens.PillText, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20)
                    .height(HairlineWidth)
                    .background(EuthopiarColors.HairlineDivider)
            )
        }
    }
}

/**
 * Video Quality Tab Content.
 */
@Composable
private fun QualityTabContent(
    qualities: List<VideoQualityOption>,
    selectedQuality: VideoQualityOption,
    onSelectQuality: (VideoQualityOption) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Dimens.spacing24)
    ) {
        item {
            Text(
                text = "Resolution",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        itemsIndexed(qualities) { idx, q ->
            val isSelected = q.id == selectedQuality.id
            val (iconRes, cleanTitle) = resolveQualityFullTitle(q)
            val metaText = when {
                (q.id == "auto" || q.isAuto) && (q.height ?: 0) <= 0 -> "Dynamically adapts to bandwidth"
                q.bitrate != null && q.bitrate > 0 -> "${q.bitrate / 1000} kbps"
                q.height != null -> "${q.height}p video stream"
                else -> null
            }
            DrawerSelectionRow(
                title = cleanTitle,
                meta = metaText,
                isSelected = isSelected,
                leadingIcon = {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = if (isSelected) Color.White else EuthopiarColors.TextWhite72,
                        modifier = Modifier.size(Dimens.iconM)
                    )
                },
                onClick = { onSelectQuality(q) }
            )
        }
    }
}

/**
 * Playback Speed Tab Content.
 */
@Composable
private fun SpeedTabContent(
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit
) {
    val speeds = listOf(
        0.5f to "0.5x",
        0.75f to "0.75x",
        1.0f to "1.0x (Normal)",
        1.25f to "1.25x",
        1.5f to "1.5x",
        2.0f to "2.0x"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Dimens.spacing24)
    ) {
        item {
            Text(
                text = "Playback speed",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        itemsIndexed(speeds) { idx, (spd, label) ->
            val isSelected = playbackSpeed == spd
            DrawerSelectionRow(
                title = label,
                meta = null,
                isSelected = isSelected,
                onClick = { onSelectSpeed(spd) }
            )
        }
    }
}

/**
 * Sleep Timer Tab Content.
 */
@Composable
private fun SleepTimerTabContent(
    selectedSleepTimer: SleepTimerOption,
    sleepTimerRemainingSeconds: Int?,
    onSelectSleepTimer: (SleepTimerOption) -> Unit
) {
    val options: List<Pair<SleepTimerOption, String>> = listOf(
        SleepTimerOption.OFF to "Off",
        SleepTimerOption.MIN_15 to "15 minutes",
        SleepTimerOption.MIN_30 to "30 minutes",
        SleepTimerOption.MIN_45 to "45 minutes",
        SleepTimerOption.MIN_60 to "60 minutes",
        SleepTimerOption.END_OF_EPISODE to "End of episode"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Dimens.spacing24)
    ) {
        item {
            Text(
                text = "Sleep timer",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }
        itemsIndexed(options) { idx, (opt, label) ->
            val isSelected = selectedSleepTimer == opt
            val meta = if (isSelected && sleepTimerRemainingSeconds != null && sleepTimerRemainingSeconds > 0) {
                "${sleepTimerRemainingSeconds / 60}m remaining"
            } else null

            DrawerSelectionRow(
                title = label,
                meta = meta,
                isSelected = isSelected,
                onClick = { onSelectSleepTimer(opt) }
            )
        }
    }
}

/**
 * Player Settings Panel Content.
 */
@Composable
private fun PlayerSettingsPanelContent(
    aspectRatioMode: AspectRatioMode,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    videoDecoderMode: VideoDecoderMode,
    activeVideoDecoderName: String?,
    onSelectVideoDecoderMode: (VideoDecoderMode) -> Unit,
    audioDecoderMode: AudioDecoderMode,
    activeAudioDecoderName: String?,
    onSelectAudioDecoderMode: (AudioDecoderMode) -> Unit,
    onOpenSleepTimer: () -> Unit,
    isPipSupported: Boolean,
    onEnterPip: () -> Unit,
    onLockScreen: () -> Unit,
    seekIntervalSeconds: Int,
    onSelectSeekInterval: (Int) -> Unit,
    smartFailoverEnabled: Boolean,
    onToggleSmartFailover: (Boolean) -> Unit,
    dialogueBoostLevel: DialogueBoostLevel,
    onSelectDialogueBoost: (DialogueBoostLevel) -> Unit,
    isNightModeDrcEnabled: Boolean,
    onToggleNightModeDrc: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacing4),
        contentPadding = PaddingValues(bottom = Dimens.spacing24)
    ) {
        item {
            Text(
                text = "Playback preferences",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing16, bottom = Dimens.spacing8)
            )
        }

        // Aspect Ratio Mode Segmented Row
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
            ) {
                Text(
                    text = "Aspect Ratio",
                    style = PlayerTokens.RowTitle
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = "Adjust video frame scaling and crop",
                    style = PlayerTokens.RowMeta
                )
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PlayerMotionMath.BUTTON_GAP_DP.dp)
                ) {
                    val modes = listOf(
                        AspectRatioMode.FIT to "Fit",
                        AspectRatioMode.ZOOM to "Fill",
                        AspectRatioMode.FIXED_16_9 to "16:9",
                        AspectRatioMode.STRETCH to "Stretch"
                    )
                    modes.forEach { (mode, label) ->
                        val isSelected = aspectRatioMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = Dimens.minTouchTarget)
                                .tvFocusable(shape = PlayerTokens.RadiusPill)
                                .playerPressable(
                                    isWhiteElement = isSelected,
                                    onClick = { onSelectAspectRatio(mode) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.spacing40)
                                    .clip(PlayerTokens.RadiusPill)
                                    .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                                    .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = PlayerTokens.PillText,
                                    color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Video Decoder Mode (Auto / HW / SW)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
            ) {
                Text(
                    text = "Video Decoder",
                    style = PlayerTokens.RowTitle
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                val activeCodecLabel = VideoDecoderSelectorPolicy.describeActiveDecoder(activeVideoDecoderName)
                val decoderHint = when {
                    activeCodecLabel != null -> "Active: $activeCodecLabel"
                    videoDecoderMode == VideoDecoderMode.SOFTWARE -> "Software decoding (best compatibility for downloads)"
                    videoDecoderMode == VideoDecoderMode.HARDWARE -> "Hardware acceleration (lower battery usage)"
                    else -> "Hardware preferred with automatic SW fallback"
                }
                Text(
                    text = decoderHint,
                    style = PlayerTokens.RowMeta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PlayerMotionMath.BUTTON_GAP_DP.dp)
                ) {
                    val decoderOptions = listOf(
                        VideoDecoderMode.AUTO to "Auto",
                        VideoDecoderMode.HARDWARE to "HW",
                        VideoDecoderMode.SOFTWARE to "SW"
                    )
                    decoderOptions.forEach { (mode, label) ->
                        val isSelected = videoDecoderMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = Dimens.minTouchTarget)
                                .playerPressable(
                                    isWhiteElement = isSelected,
                                    role = Role.Button,
                                    onClickLabel = mode.label,
                                    onClick = { onSelectVideoDecoderMode(mode) }
                                )
                                .tvFocusable(shape = PlayerTokens.RadiusPill),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.spacing40)
                                    .clip(PlayerTokens.RadiusPill)
                                    .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                                    .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = PlayerTokens.PillText,
                                    color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Audio Decoder Mode (Auto / System / FFmpeg)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
            ) {
                Text(
                    text = "Audio Decoder",
                    style = PlayerTokens.RowTitle
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                val audioHint = when {
                    !activeAudioDecoderName.isNullOrBlank() -> "Active: $activeAudioDecoderName"
                    audioDecoderMode == AudioDecoderMode.FFMPEG -> "FFmpeg software audio (AC3, EAC3, DTS, TrueHD)"
                    audioDecoderMode == AudioDecoderMode.SYSTEM -> "System MediaCodec audio only"
                    else -> "System preferred with automatic FFmpeg fallback"
                }
                Text(
                    text = audioHint,
                    style = PlayerTokens.RowMeta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PlayerMotionMath.BUTTON_GAP_DP.dp)
                ) {
                    val audioOptions = listOf(
                        AudioDecoderMode.AUTO to "Auto",
                        AudioDecoderMode.SYSTEM to "System",
                        AudioDecoderMode.FFMPEG to "FFmpeg"
                    )
                    audioOptions.forEach { (mode, label) ->
                        val isSelected = audioDecoderMode == mode
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = Dimens.minTouchTarget)
                                .playerPressable(
                                    isWhiteElement = isSelected,
                                    role = Role.Button,
                                    onClickLabel = mode.label,
                                    onClick = { onSelectAudioDecoderMode(mode) }
                                )
                                .tvFocusable(shape = PlayerTokens.RadiusPill),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.spacing40)
                                    .clip(PlayerTokens.RadiusPill)
                                    .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                                    .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = PlayerTokens.PillText,
                                    color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Seek Interval
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
            ) {
                Text(
                    text = "Double Tap Seek Interval",
                    style = PlayerTokens.RowTitle
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = "Number of seconds to skip on double tap",
                    style = PlayerTokens.RowMeta
                )
                Spacer(modifier = Modifier.height(Dimens.spacing8))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(PlayerMotionMath.BUTTON_GAP_DP.dp)
                ) {
                    listOf(5, 10, 15, 30).forEach { sec ->
                        val isSelected = seekIntervalSeconds == sec
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = Dimens.minTouchTarget)
                                .tvFocusable(shape = PlayerTokens.RadiusPill)
                                .playerPressable(
                                    isWhiteElement = isSelected,
                                    onClick = { onSelectSeekInterval(sec) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(Dimens.spacing40)
                                    .clip(PlayerTokens.RadiusPill)
                                    .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                                    .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${sec}s",
                                    style = PlayerTokens.PillText,
                                    color = if (isSelected) PlayerTokens.LabelDark else Color.White,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }

        // Smart Failover Toggle
        item {
            DrawerActionToggleRow(
                title = "Smart Source Failover",
                subtitle = "Automatically switches to backup server if current stream stalls",
                checked = smartFailoverEnabled,
                onCheckedChange = onToggleSmartFailover
            )
        }

        // Section: Controls & display
        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Controls & display",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing12, bottom = Dimens.spacing8)
            )
        }

        item {
            DrawerSelectionRow(
                title = "Lock Screen Gestures",
                meta = "Disables on-screen taps and gestures",
                isSelected = false,
                onClick = onLockScreen
            )
        }

        item {
            DrawerSelectionRow(
                title = "Sleep Timer",
                meta = "Schedule playback shutdown",
                isSelected = false,
                onClick = onOpenSleepTimer
            )
        }

        if (isPipSupported) {
            item {
                DrawerSelectionRow(
                    title = "Picture-in-Picture",
                    meta = "Continue watching in a floating window",
                    isSelected = false,
                    onClick = onEnterPip
                )
            }
        }

        // Section: Audio enhancements
        item {
            Spacer(modifier = Modifier.height(Dimens.spacing16))
            Text(
                text = "Audio enhancements",
                style = PlayerTokens.SectionLabel,
                modifier = Modifier.padding(start = Dimens.spacing20, top = Dimens.spacing12, bottom = Dimens.spacing8)
            )
        }

        item {
            ResponsiveDialogueBoostControl(
                selectedLevel = dialogueBoostLevel,
                onSelectLevel = onSelectDialogueBoost
            )
        }

        item {
            DrawerActionToggleRow(
                title = "Night Mode DRC",
                subtitle = "Normalizes sudden loud sound effects",
                checked = isNightModeDrcEnabled,
                onCheckedChange = onToggleNightModeDrc
            )
        }
    }
}

/**
 * Toggle Row for Side Panel settings.
 */
@Composable
private fun DrawerActionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .playerPressable(
                    role = Role.Switch,
                    onClickLabel = title,
                    onClick = { onCheckedChange(!checked) }
                )
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = PlayerTokens.RowTitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(Dimens.spacing4))
                Text(
                    text = subtitle,
                    style = PlayerTokens.RowMeta,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(Dimens.spacing16))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PlayerTokens.LabelDark,
                    checkedTrackColor = Color.White,
                    uncheckedThumbColor = Color.White.copy(alpha = 0.60f),
                    uncheckedTrackColor = PlayerTokens.VideoOverlayGlassBase,
                    uncheckedBorderColor = Color.White.copy(alpha = 0.20f)
                )
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20)
                .height(HairlineWidth)
                .background(EuthopiarColors.HairlineDivider)
        )
    }
}

/**
 * Hairline-divided row with 20 dp solid white circle with dark check for active items.
 */
@Composable
private fun DrawerSelectionRow(
    title: String,
    meta: String?,
    isSelected: Boolean,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .playerPressable(
                role = Role.Button,
                onClickLabel = title,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(modifier = Modifier.width(Dimens.spacing16))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = PlayerTokens.RowTitle.tabularNumbers(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!meta.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                    Text(
                        text = meta,
                        style = PlayerTokens.RowMeta,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(Dimens.spacing16))

            // Reserved 20 dp slot
            Box(
                modifier = Modifier.size(PlayerTokens.SizeCheckCircle),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(PlayerTokens.SizeCheckCircle)
                            .clip(CircleShape)
                            .background(Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Selected",
                            tint = PlayerTokens.LabelDark,
                            modifier = Modifier.size(PlayerTokens.IconCheck)
                        )
                    }
                }
            }
        }

        // 0.5 dp hairline divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing20)
                .height(HairlineWidth)
                .background(EuthopiarColors.HairlineDivider)
        )
    }
}

/**
 * Responsive 3-Tier Segmented Control for Dialogue Clarity Boost (Section 3.5).
 */
@Composable
fun ResponsiveDialogueBoostControl(
    selectedLevel: DialogueBoostLevel,
    onSelectLevel: (DialogueBoostLevel) -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val screenWidthDp = configuration.screenWidthDp.toFloat()
    val drawerWidthDp = PlayerMotionMath.calculateDrawerWidth(screenWidthDp)
    val fontScale = density.fontScale.coerceIn(0.85f, 2.0f)
    val buttonWidthDp = PlayerMotionMath.calculateButtonWidth(drawerWidthDp, numButtons = 4)
    val tier = PlayerMotionMath.determineSegmentedControlTier(buttonWidthDp, fontScale)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.spacing20, vertical = Dimens.spacing8)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Dialogue Clarity Boost",
                style = PlayerTokens.RowTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = Dimens.spacing8)
            )
            if (tier == PlayerMotionMath.SegmentedControlTier.TIER_3_NUMERIC_BADGE) {
                Text(
                    text = selectedLevel.label,
                    style = PlayerTokens.RowMeta.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Spacer(modifier = Modifier.height(Dimens.spacing4))
        Text(
            text = "Enhances vocal frequencies for clearer speech",
            style = PlayerTokens.RowMeta
        )
        Spacer(modifier = Modifier.height(Dimens.spacing8))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PlayerMotionMath.BUTTON_GAP_DP.dp)
        ) {
            val levels = DialogueBoostLevel.values()
            levels.forEach { level ->
                val isSelected = selectedLevel == level
                val (line1, line2) = when (tier) {
                    PlayerMotionMath.SegmentedControlTier.TIER_1_TWO_LINE_STACK -> when (level) {
                        DialogueBoostLevel.OFF -> "Off" to "0 dB"
                        DialogueBoostLevel.LOW -> "Low" to "+3 dB"
                        DialogueBoostLevel.MEDIUM -> "Medium" to "+6 dB"
                        DialogueBoostLevel.HIGH -> "High" to "+8 dB"
                    }
                    PlayerMotionMath.SegmentedControlTier.TIER_2_COMPACT_MICRO -> when (level) {
                        DialogueBoostLevel.OFF -> "Off" to "—"
                        DialogueBoostLevel.LOW -> "Low" to "+3dB"
                        DialogueBoostLevel.MEDIUM -> "Med" to "+6dB"
                        DialogueBoostLevel.HIGH -> "High" to "+8dB"
                    }
                    PlayerMotionMath.SegmentedControlTier.TIER_3_NUMERIC_BADGE -> when (level) {
                        DialogueBoostLevel.OFF -> "Off" to null
                        DialogueBoostLevel.LOW -> "1" to null
                        DialogueBoostLevel.MEDIUM -> "2" to null
                        DialogueBoostLevel.HIGH -> "3" to null
                    }
                }

                val buttonHeight = if (tier == PlayerMotionMath.SegmentedControlTier.TIER_1_TWO_LINE_STACK) 44.dp else Dimens.spacing40

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = Dimens.minTouchTarget)
                        .tvFocusable(shape = PlayerTokens.RadiusPill)
                        .playerPressable(
                            isWhiteElement = isSelected,
                            onClick = { onSelectLevel(level) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(buttonHeight)
                            .clip(PlayerTokens.RadiusPill)
                            .background(if (isSelected) Color.White else PlayerTokens.VideoOverlayGlassBase)
                            .border(HairlineWidth, PlayerTokens.VideoOverlayGlassBorder, PlayerTokens.RadiusPill),
                        contentAlignment = Alignment.Center
                    ) {
                        if (line2 != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = line1,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = if (tier == PlayerMotionMath.SegmentedControlTier.TIER_1_TWO_LINE_STACK) 12.sp else 11.sp,
                                        lineHeight = if (tier == PlayerMotionMath.SegmentedControlTier.TIER_1_TWO_LINE_STACK) 14.sp else 13.sp,
                                        fontFeatureSettings = "tnum",
                                        color = if (isSelected) PlayerTokens.LabelDark else Color.White
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = line2,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 10.sp,
                                        lineHeight = 12.sp,
                                        fontFeatureSettings = "tnum",
                                        color = if (isSelected) PlayerTokens.LabelDark.copy(alpha = 0.75f) else EuthopiarColors.TextWhite72
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        } else {
                            Text(
                                text = line1,
                                style = TextStyle(
                                    fontFamily = AppFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    fontFeatureSettings = "tnum",
                                    color = if (isSelected) PlayerTokens.LabelDark else Color.White
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
