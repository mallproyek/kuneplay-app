package com.kuneplay.app.ui.gifts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.kuneplay.app.R
import com.kuneplay.app.core.BuildConfig as CoreBuildConfig
import com.kuneplay.app.core.gifts.BmacSupporterEntry
import com.kuneplay.app.core.gifts.SupporterConfig
import com.kuneplay.app.data.gifts.GiftManager
import com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
import com.kuneplay.app.ui.components.EuthopiarStickyHeaderBar
import com.kuneplay.app.ui.components.HeaderGlassActionButton
import com.kuneplay.app.ui.components.PrimaryButton
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.AppSmallFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarHeaderTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.GoldAccent
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.adaptiveGlassPressable
import com.kuneplay.app.ui.theme.adaptiveGlassSurface
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.animateLiquidPressProgress
import com.kuneplay.app.ui.theme.liquidBackdropSource
import com.kuneplay.app.ui.theme.liquidButtonIconMotion
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberActiveScreenLiquidBackdropController
import com.kuneplay.app.ui.theme.rememberLiquidPressState
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val PearlIvory = Color(0xFFF4EFE6)
private val BrassBright = Color(0xFFF2D47D)

private enum class ReelFilterTab(val label: String) {
    ALL("All"),
    MEMBERS("Members"),
    SUPPORTERS("Supporters"),
}

/**
 * Supporters Wall — "The Final Reel": theatrical cinema end-credits layout with
 * Executive Producer billing for Monthly Members, dual-column Associate Producers,
 * classic justified Special Thanks roll, vsync-locked Play/Pause/Speed auto-crawl,
 * instant touch-to-pause, and full Euthopiar Liquid/Frosted glass header support.
 */
@Composable
fun SupportersWallScreen(
    onBack: () -> Unit,
    onOpenGiftBox: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val syncManager = remember(context) { SupabaseSyncManager.getInstance(context) }
    val giftManager = remember(context) { GiftManager.getInstance(context) }

    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val windowDims = rememberWindowDimensions()
    val hazeState = remember { HazeState() }
    val ambientHazeState = remember { HazeState() }
    val wallBackdropController = rememberActiveScreenLiquidBackdropController()
    val scrollState = rememberScrollState()
    val isUserDragging by scrollState.interactionSource.collectIsDraggedAsState()

    val session by syncManager.sessionFlow.collectAsState()
    val wall by giftManager.supportersWall.collectAsState()
    var isLoading by remember { mutableStateOf(wall == null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var activeFilter by remember { mutableStateOf(ReelFilterTab.ALL) }
    var expandedNoteId by remember { mutableStateOf<String?>(null) }
    var showSupportChooser by remember { mutableStateOf(false) }

    var isRolling by remember { mutableStateOf(false) }
    var rollSpeedMultiplier by remember { mutableIntStateOf(1) }

    val screenBg = if (isAmoled) Color.Black else Color(0xFF06070B)
    val topBarHeight = EuthopiarHeaderTokens.barHeight(windowDims.isCompactHeight)
    val headerFadePx = with(density) { 80.dp.toPx() }
    val headerGlassFraction by remember {
        derivedStateOf {
            EuthopiarHeaderTokens.smootherStep(scrollState.value.toFloat() / headerFadePx)
        }
    }

    // One-shot calm opening reveal (never replays on scroll)
    val heroReveal = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            heroReveal.snapTo(1f)
        } else if (heroReveal.value < 1f) {
            heroReveal.animateTo(1f, tween(durationMillis = 360, easing = Motion.EaseOutQuint))
        }
    }

    fun loadWall(isManual: Boolean) {
        coroutineScope.launch {
            if (isManual) isRefreshing = true else if (wall == null) isLoading = true
            loadError = null
            val res = giftManager.refreshSupportersWall(syncManager.giftClient)
            isLoading = false
            isRefreshing = false
            res.exceptionOrNull()?.let {
                if (wall == null) {
                    loadError = "Unable to load the credits right now."
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        loadWall(isManual = false)
    }

    // Pause auto-crawl the instant the user touches/drags
    LaunchedEffect(isUserDragging) {
        if (isUserDragging && isRolling) {
            isRolling = false
        }
    }

    // Vsync-locked smooth credit crawl (respects Reduce Motion and stops cleanly at end of reel)
    val basePxPerSecond = with(density) { 38.dp.toPx() }
    LaunchedEffect(isRolling, rollSpeedMultiplier, reduceMotion, basePxPerSecond) {
        if (!isRolling || reduceMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (isRolling) {
            val frameDeltaSec = withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1_000_000_000f).coerceAtMost(0.05f)
                lastNanos = now
                dt
            }
            if (frameDeltaSec <= 0f) continue
            if (scrollState.value >= scrollState.maxValue && scrollState.maxValue > 0) {
                isRolling = false
                break
            }
            val consumed = scrollState.dispatchRawDelta(frameDeltaSec * basePxPerSecond * rollSpeedMultiplier)
            if (scrollState.value >= scrollState.maxValue && consumed == 0f) {
                isRolling = false
                break
            }
        }
    }

    val members = remember(wall) { wall?.members.orEmpty() }
    val donators = remember(wall) { wall?.donators.orEmpty() }
    val associateProducers = remember(donators) {
        donators.filter { isAssociateProducer(it) }
    }
    val specialThanks = remember(donators) {
        donators.filterNot { isAssociateProducer(it) }
    }
    val totalListed = members.size + donators.size
    val totalHeadline = (wall?.membersCount ?: members.size) + (wall?.donatorsCount ?: donators.size)
    val hasBottomDock = CoreBuildConfig.IS_SIDELOAD_BUILD || onOpenGiftBox != null
    val canRoll = !reduceMotion && totalListed > 0

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg),
    ) {
        SupportersWallScrollBody(
            screenBg = screenBg,
            topBarHeight = topBarHeight,
            hasBottomDock = hasBottomDock,
            isAmoled = isAmoled,
            reduceMotion = reduceMotion,
            hazeState = hazeState,
            ambientHazeState = ambientHazeState,
            wallBackdropController = wallBackdropController,
            scrollState = scrollState,
            heroRevealProgress = heroReveal.value,
            totalHeadline = totalHeadline,
            totalListed = totalListed,
            canRoll = canRoll,
            isRolling = isRolling,
            rollSpeedMultiplier = rollSpeedMultiplier,
            activeFilter = activeFilter,
            isLoading = isLoading,
            loadError = loadError,
            members = members,
            donatorsCount = donators.size,
            associateProducers = associateProducers,
            specialThanks = specialThanks,
            expandedNoteId = expandedNoteId,
            onToggleRoll = {
                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                if (!isRolling && scrollState.value >= scrollState.maxValue - 4 && scrollState.maxValue > 0) {
                    coroutineScope.launch {
                        scrollState.animateScrollTo(0, tween(340, easing = Motion.EaseOutQuint))
                        isRolling = true
                    }
                } else {
                    isRolling = !isRolling
                }
            },
            onToggleSpeed = {
                try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                rollSpeedMultiplier = if (rollSpeedMultiplier == 1) 2 else 1
            },
            onResetTop = {
                isRolling = false
                coroutineScope.launch {
                    if (reduceMotion) scrollState.scrollTo(0)
                    else scrollState.animateScrollTo(0, tween(380, easing = Motion.EaseOutQuint))
                }
            },
            onSelectFilter = { tab ->
                if (activeFilter != tab) {
                    isRolling = false
                    try { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } catch (_: Throwable) {}
                    activeFilter = tab
                    expandedNoteId = null
                }
            },
            onRetry = { loadWall(isManual = true) },
            onToggleExpandedNote = { keyId ->
                expandedNoteId = if (expandedNoteId == keyId) null else keyId
            },
            onOpenSupportChooser = { showSupportChooser = true },
        )

        SupportersWallHeader(
            headerGlassFraction = headerGlassFraction,
            hazeState = hazeState,
            wallBackdropController = wallBackdropController,
            reduceMotion = reduceMotion,
            totalHeadline = totalHeadline,
            isRefreshing = isRefreshing,
            onBack = {
                isRolling = false
                onBack()
            },
            onRefresh = { if (!isRefreshing) loadWall(isManual = true) },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .zIndex(20f),
        )

        if (hasBottomDock) {
            SupportersWallBottomDock(
                screenBg = screenBg,
                hazeState = hazeState,
                isAmoled = isAmoled,
                onOpenGiftBox = onOpenGiftBox?.let { callback ->
                    {
                        isRolling = false
                        callback()
                    }
                },
                onJoinCredits = {
                    isRolling = false
                    showSupportChooser = true
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .zIndex(24f),
            )
        }
    }

    if (showSupportChooser) {
        SupportProviderChooserDialog(
            userEmail = session?.email,
            onDismiss = { showSupportChooser = false },
        )
    }
}

@Composable
private fun SupportersWallScrollBody(
    screenBg: Color,
    topBarHeight: androidx.compose.ui.unit.Dp,
    hasBottomDock: Boolean,
    isAmoled: Boolean,
    reduceMotion: Boolean,
    hazeState: HazeState,
    ambientHazeState: HazeState,
    wallBackdropController: com.kuneplay.app.ui.theme.LiquidBackdropController?,
    scrollState: androidx.compose.foundation.ScrollState,
    heroRevealProgress: Float,
    totalHeadline: Int,
    totalListed: Int,
    canRoll: Boolean,
    isRolling: Boolean,
    rollSpeedMultiplier: Int,
    activeFilter: ReelFilterTab,
    isLoading: Boolean,
    loadError: String?,
    members: List<BmacSupporterEntry>,
    donatorsCount: Int,
    associateProducers: List<BmacSupporterEntry>,
    specialThanks: List<BmacSupporterEntry>,
    expandedNoteId: String?,
    onToggleRoll: () -> Unit,
    onToggleSpeed: () -> Unit,
    onResetTop: () -> Unit,
    onSelectFilter: (ReelFilterTab) -> Unit,
    onRetry: () -> Unit,
    onToggleExpandedNote: (String) -> Unit,
    onOpenSupportChooser: () -> Unit,
) {
    // Outer source feeds sticky header (Haze + AGSL LiquidBackdropController).
    // Inner sibling Box feeds ambient glass controls with zero self-nesting.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
            .liquidBackdropSource(wallBackdropController, active = wallBackdropController != null),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isAmoled) Modifier.hazeSource(state = ambientHazeState) else Modifier)
                .drawBehind {
                    drawRect(screenBg)
                    // Quiet projection-lamp glow from top center (no rainbow neon blobs)
                    drawRect(
                        brush = Brush.radialGradient(
                            0.0f to GoldAccent.copy(alpha = if (isAmoled) 0.11f else 0.16f),
                            0.45f to PearlIvory.copy(alpha = if (isAmoled) 0.025f else 0.04f),
                            1.0f to Color.Transparent,
                            center = Offset(size.width * 0.5f, 88.dp.toPx()),
                            radius = size.width * 0.92f,
                        ),
                    )
                },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .windowInsetsPadding(
                    WindowInsets.statusBars.union(
                        WindowInsets.displayCutout.only(WindowInsetsSides.Top)
                    )
                )
                .navigationBarsPadding()
                .adaptiveHorizontalSafePadding(baseStart = 18.dp, baseEnd = 18.dp, includeRailClearance = false)
                .padding(
                    top = topBarHeight + 12.dp,
                    bottom = if (hasBottomDock) 114.dp else 36.dp,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Opening Theatrical Title Card
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 6.dp)
                        .graphicsLayer {
                            alpha = heroRevealProgress
                            translationY = (1f - heroRevealProgress) * 14.dp.toPx()
                        },
                ) {
                    Text(
                        text = "AN INDEPENDENT ANDROID APP",
                        style = TextStyle(
                            fontFamily = AppSmallFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp,
                            letterSpacing = 3.2.sp,
                            color = EuthopiarColors.TextWhite42,
                        ),
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = "BACKED BY YOU",
                        style = TextStyle(
                            fontFamily = AppSmallFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 40.sp,
                            lineHeight = 40.sp,
                            letterSpacing = 1.6.sp,
                            color = PearlIvory,
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (totalHeadline > 0) {
                            "Zero ads. Zero locked streams. Kept alive by $totalHeadline ${if (totalHeadline == 1) "real person" else "real people"}."
                        } else {
                            "Zero ads. Zero locked streams. Built independently and powered by the community."
                        },
                        style = AppGlassTypography.caption.tabularNumbers().copy(
                            fontSize = 12.sp,
                            lineHeight = 16.5.sp,
                            color = EuthopiarColors.TextWhite72,
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 280.dp),
                    )

                    if (canRoll) {
                        Spacer(modifier = Modifier.height(14.dp))
                        ReelTransportControls(
                            isRolling = isRolling,
                            speedMultiplier = rollSpeedMultiplier,
                            hazeState = if (!isAmoled) ambientHazeState else null,
                            isAmoled = isAmoled,
                            reduceMotion = reduceMotion,
                            onToggleRoll = onToggleRoll,
                            onToggleSpeed = onToggleSpeed,
                            onResetTop = onResetTop,
                        )
                    }
                }

                ReelHairlineRule(modifier = Modifier.padding(vertical = 14.dp))

                // Compact sliding filter pill once there are enough supporters to filter
                if (totalListed >= 4) {
                    ReelSegmentedFilter(
                        active = activeFilter,
                        allCount = totalListed,
                        membersCount = members.size,
                        supportersCount = donatorsCount,
                        hazeState = if (!isAmoled) ambientHazeState else null,
                        isAmoled = isAmoled,
                        reduceMotion = reduceMotion,
                        onSelect = onSelectFilter,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                SupportersWallReelStates(
                    isLoading = isLoading,
                    loadError = loadError,
                    totalListed = totalListed,
                    activeFilter = activeFilter,
                    members = members,
                    donatorsCount = donatorsCount,
                    associateProducers = associateProducers,
                    specialThanks = specialThanks,
                    expandedNoteId = expandedNoteId,
                    reduceMotion = reduceMotion,
                    onRetry = onRetry,
                    onToggleExpandedNote = onToggleExpandedNote,
                    onOpenSupportChooser = onOpenSupportChooser,
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Names, avatars, and public notes come from verified supporter contributions. Emails remain strictly private.",
                    style = AppGlassTypography.caption.copy(
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        color = EuthopiarColors.TextWhite42,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 310.dp),
                )
            }
        }
    }
}

@Composable
private fun SupportersWallReelStates(
    isLoading: Boolean,
    loadError: String?,
    totalListed: Int,
    activeFilter: ReelFilterTab,
    members: List<BmacSupporterEntry>,
    donatorsCount: Int,
    associateProducers: List<BmacSupporterEntry>,
    specialThanks: List<BmacSupporterEntry>,
    expandedNoteId: String?,
    reduceMotion: Boolean,
    onRetry: () -> Unit,
    onToggleExpandedNote: (String) -> Unit,
    onOpenSupportChooser: () -> Unit,
) {
    when {
        isLoading -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(
                    color = GoldAccent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = "THREADING THE REEL",
                    style = TextStyle(
                        fontFamily = AppSmallFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 2.2.sp,
                        color = EuthopiarColors.TextWhite54,
                    ),
                )
            }
        }

        loadError != null && totalListed == 0 -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = loadError,
                    style = AppGlassTypography.body.copy(color = EuthopiarColors.TextWhite72),
                    textAlign = TextAlign.Center,
                )
                PrimaryButton(
                    text = "Try again",
                    onClick = onRetry,
                    ambientGlowColor = GoldAccent,
                    modifier = Modifier.widthIn(min = 160.dp),
                )
            }
        }

        totalListed == 0 -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 26.dp, horizontal = 18.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.025f))
                    .border(0.6.dp, GoldAccent.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "OPENING NIGHT",
                    style = TextStyle(
                        fontFamily = AppSmallFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        letterSpacing = 2.6.sp,
                        color = BrassBright,
                    ),
                )
                Text(
                    text = "Be the first name on the credits.",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        color = Color.White,
                    ),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "Verified Buy Me a Coffee, Ko-fi, GitHub Sponsors, and Razorpay patrons appear here automatically with their tier and optional note. Emails stay strictly private.",
                    style = AppGlassTypography.caption.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp,
                        color = EuthopiarColors.TextWhite54,
                    ),
                    textAlign = TextAlign.Center,
                )
            }
        }

        else -> {
            val showMembers = activeFilter != ReelFilterTab.SUPPORTERS && members.isNotEmpty()
            val showAssociates = activeFilter != ReelFilterTab.MEMBERS && associateProducers.isNotEmpty()
            val showSpecialThanks = activeFilter != ReelFilterTab.MEMBERS && specialThanks.isNotEmpty()

            // 1. EXECUTIVE PRODUCERS (Monthly Members)
            if (showMembers) {
                CreditSectionTitle(text = "EXECUTIVE PRODUCERS · MONTHLY")
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    members.forEach { member ->
                        ExecutiveProducerBilling(supporter = member)
                    }
                }
                if (showAssociates || showSpecialThanks) {
                    ReelHairlineRule(modifier = Modifier.padding(vertical = 16.dp))
                }
            }

            // 2. ASSOCIATE PRODUCERS (Featured / Full Vault)
            if (showAssociates) {
                CreditSectionTitle(text = "ASSOCIATE PRODUCERS")
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    associateProducers.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            pair.forEach { supporter ->
                                val keyId = supporter.id.ifBlank { supporter.displayName }
                                AssociateProducerItem(
                                    supporter = supporter,
                                    expanded = expandedNoteId == keyId,
                                    reduceMotion = reduceMotion,
                                    onClick = {
                                        if (!supporter.publicNote.isNullOrBlank()) {
                                            onToggleExpandedNote(keyId)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (showSpecialThanks) {
                    ReelHairlineRule(modifier = Modifier.padding(vertical = 16.dp))
                }
            }

            // 3. SPECIAL THANKS (Curators & Supporters — dual-column theatrical roll)
            if (showSpecialThanks) {
                CreditSectionTitle(text = "SPECIAL THANKS")
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    specialThanks.forEach { supporter ->
                        val keyId = supporter.id.ifBlank { "${supporter.displayName}_${supporter.supportedAtMs}" }
                        SpecialThanksCreditLine(
                            supporter = supporter,
                            expanded = expandedNoteId == keyId,
                            reduceMotion = reduceMotion,
                            onClick = {
                                if (!supporter.publicNote.isNullOrBlank()) {
                                    onToggleExpandedNote(keyId)
                                }
                            },
                        )
                    }
                }
            }

            val filteredEmpty = (activeFilter == ReelFilterTab.MEMBERS && members.isEmpty()) ||
                (activeFilter == ReelFilterTab.SUPPORTERS && donatorsCount == 0)
            if (filteredEmpty) {
                Text(
                    text = if (activeFilter == ReelFilterTab.MEMBERS) {
                        "No active monthly members listed yet."
                    } else {
                        "No one-time supporters listed yet."
                    },
                    style = AppGlassTypography.body.copy(
                        fontSize = 13.sp,
                        color = EuthopiarColors.TextWhite54,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 28.dp),
                )
            }

            // End-of-Reel Endcap
            Spacer(modifier = Modifier.height(24.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.022f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(14.dp))
                    .then(
                        if (CoreBuildConfig.IS_SIDELOAD_BUILD) {
                            Modifier.pressable(
                                scaleDown = EuthopiarMotionTokens.PressScaleCard,
                                role = Role.Button,
                                onClick = onOpenSupportChooser,
                            )
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "END OF REEL · HOUSE LIGHTS UP",
                    style = TextStyle(
                        fontFamily = AppSmallFontFamily,
                        fontSize = 9.5.sp,
                        letterSpacing = 2.4.sp,
                        color = EuthopiarColors.TextWhite42,
                    ),
                )
                Text(
                    text = if (CoreBuildConfig.IS_SIDELOAD_BUILD) "Put your name in the credits" else "Thank you for watching",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp,
                        color = Color.White,
                    ),
                )
            }
        }
    }
}

@Composable
private fun SupportersWallHeader(
    headerGlassFraction: Float,
    hazeState: HazeState,
    wallBackdropController: com.kuneplay.app.ui.theme.LiquidBackdropController?,
    reduceMotion: Boolean,
    totalHeadline: Int,
    isRefreshing: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Canonical Euthopiar Glass Sticky Header (AGSL Liquid Glass OR Frosted Haze per setting)
    EuthopiarStickyHeaderBar(
        modifier = modifier
            .then(
                if (headerGlassFraction > 0.25f) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { /* Absorb header taps while scrolled */ }
                } else {
                    Modifier
                }
            ),
        visible = true,
        glassFraction = { headerGlassFraction },
        hazeState = hazeState,
        liquidBackdropController = wallBackdropController,
        showArtworkScrim = false,
        horizontalBasePadding = Dimens.spacing16,
        includeRailClearance = false,
    ) { isFloatingOverArtwork ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HeaderGlassActionButton(
                onClickLabel = stringResource(R.string.onboarding_back),
                onClick = onBack,
                floatingOverArtwork = isFloatingOverArtwork,
                hazeState = hazeState,
                scrollDockFraction = headerGlassFraction,
            ) { pressProgress ->
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.onboarding_back),
                    tint = Color.White.copy(alpha = 0.96f),
                    modifier = Modifier
                        .size(20.dp)
                        .liquidButtonIconMotion(
                            pressProgress = pressProgress,
                            nudgeX = (-2).dp,
                            scaleBoost = 0.16f,
                            reduceMotion = reduceMotion,
                        ),
                )
            }
            Text(
                text = "Credits",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    letterSpacing = (-0.25).sp,
                    color = Color.White,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer { alpha = (0.86f + 0.14f * headerGlassFraction).coerceIn(0f, 1f) },
            )
            if (totalHeadline > 0) {
                Box(
                    modifier = Modifier
                        .height(22.dp)
                        .clip(ShapeFull)
                        .background(GoldAccent.copy(alpha = 0.13f))
                        .border(0.5.dp, GoldAccent.copy(alpha = 0.40f), ShapeFull)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "$totalHeadline CREDITED",
                        style = TextStyle(
                            fontFamily = AppSmallFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp,
                            letterSpacing = 0.7.sp,
                            color = BrassBright,
                        ).tabularNumbers(),
                        maxLines = 1,
                    )
                }
            }
            HeaderGlassActionButton(
                onClickLabel = "Refresh supporters wall",
                onClick = onRefresh,
                floatingOverArtwork = isFloatingOverArtwork,
                hazeState = hazeState,
                scrollDockFraction = headerGlassFraction,
            ) { pressProgress ->
                if (isRefreshing) {
                    CircularProgressIndicator(
                        color = BrassBright,
                        strokeWidth = 1.75.dp,
                        modifier = Modifier.size(15.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh",
                        tint = Color.White,
                        modifier = Modifier
                            .size(18.dp)
                            .liquidButtonIconMotion(
                                pressProgress = pressProgress,
                                scaleBoost = 0.16f,
                                reduceMotion = reduceMotion,
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun SupportersWallBottomDock(
    screenBg: Color,
    hazeState: HazeState,
    isAmoled: Boolean,
    onOpenGiftBox: (() -> Unit)?,
    onJoinCredits: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Bottom Floating Support / Gift Box Dock (with soft vignette fade so rolling credits dissolve behind it)
    Box(
        modifier = modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { /* Block taps behind the dock */ }
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.32f to screenBg.copy(alpha = 0.88f),
                    1.0f to screenBg.copy(alpha = 0.99f),
                ),
            )
            .navigationBarsPadding()
            .adaptiveHorizontalSafePadding(baseStart = 16.dp, baseEnd = 16.dp, includeRailClearance = false)
            .padding(top = 18.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onOpenGiftBox != null) {
                val giftPress = rememberLiquidPressState()
                val giftProgress = animateLiquidPressProgress(isPressed = giftPress.isPressed)
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .adaptiveGlassPressable(
                            pressState = giftPress,
                            liquidSwellScale = 1.025f,
                            frostedScaleDown = EuthopiarMotionTokens.PressScaleLarge,
                            role = Role.Button,
                            onClickLabel = "Open Gift Box",
                            onClick = onOpenGiftBox,
                        )
                        .adaptiveGlassSurface(
                            shape = ShapeFull,
                            cornerRadius = 24.dp,
                            hazeState = hazeState,
                            pressProgress = giftProgress,
                            appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                            isAmoled = isAmoled,
                        )
                        .padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CardGiftcard,
                            contentDescription = null,
                            tint = BrassBright,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Gift Box",
                            style = TextStyle(
                                fontFamily = AppFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 13.sp,
                                color = Color.White,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            if (CoreBuildConfig.IS_SIDELOAD_BUILD) {
                PrimaryButton(
                    text = "Join the Credits",
                    icon = Icons.Outlined.Coffee,
                    ambientGlowColor = GoldAccent,
                    onClick = onJoinCredits,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ReelTransportControls(
    isRolling: Boolean,
    speedMultiplier: Int,
    hazeState: HazeState?,
    isAmoled: Boolean,
    reduceMotion: Boolean,
    onToggleRoll: () -> Unit,
    onToggleSpeed: () -> Unit,
    onResetTop: () -> Unit,
) {
    Row(
        modifier = Modifier
            .height(34.dp)
            .adaptiveGlassSurface(
                shape = ShapeFull,
                cornerRadius = 17.dp,
                hazeState = hazeState,
                appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                isAmoled = isAmoled,
            )
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val playBg by animateColorAsState(
            targetValue = if (isRolling) Color.White else Color.Transparent,
            animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
            label = "reelPlayBg",
        )
        val playInk by animateColorAsState(
            targetValue = if (isRolling) EuthopiarColors.TextDark else PearlIvory,
            animationSpec = if (reduceMotion) snap() else tween(180, easing = Motion.EaseOutQuint),
            label = "reelPlayInk",
        )
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .clip(ShapeFull)
                .background(playBg)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClickLabel = if (isRolling) "Pause credits" else "Roll credits",
                    onClick = onToggleRoll,
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = if (isRolling) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = playInk,
                modifier = Modifier.size(14.dp),
            )
            AnimatedContent(
                targetState = if (isRolling) "PAUSE" else "ROLL CREDITS",
                transitionSpec = {
                    if (reduceMotion) fadeIn(snap()) togetherWith fadeOut(snap())
                    else fadeIn(tween(140, easing = Motion.EaseOutQuint)) togetherWith fadeOut(tween(90))
                },
                label = "reelRollLabel",
            ) { label ->
                Text(
                    text = label,
                    style = TextStyle(
                        fontFamily = AppSmallFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.8.sp,
                        color = playInk,
                    ),
                    maxLines = 1,
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .clip(ShapeFull)
                .background(if (speedMultiplier > 1) GoldAccent.copy(alpha = 0.18f) else Color.Transparent)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClickLabel = "Toggle roll speed",
                    onClick = onToggleSpeed,
                )
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "${speedMultiplier}×",
                style = TextStyle(
                    fontFamily = AppSmallFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.5.sp,
                    color = if (speedMultiplier > 1) BrassBright else EuthopiarColors.TextWhite72,
                ).tabularNumbers(),
                maxLines = 1,
            )
        }

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .pressable(
                    scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                    role = Role.Button,
                    onClickLabel = "Back to top",
                    onClick = onResetTop,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Replay,
                contentDescription = "Top",
                tint = EuthopiarColors.TextWhite72,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun ReelSegmentedFilter(
    active: ReelFilterTab,
    allCount: Int,
    membersCount: Int,
    supportersCount: Int,
    hazeState: HazeState?,
    isAmoled: Boolean,
    reduceMotion: Boolean,
    onSelect: (ReelFilterTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeIdx = active.ordinal
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(34.dp)
            .adaptiveGlassSurface(
                shape = ShapeFull,
                cornerRadius = 17.dp,
                hazeState = hazeState,
                appleHazeMaterial = EuthopiarGlassTokens.AppleHazeMaterial.ULTRA_THIN,
                isAmoled = isAmoled,
            )
            .padding(3.dp),
    ) {
        val segWidth = maxWidth / 3f
        val thumbOffset by animateDpAsState(
            targetValue = segWidth * activeIdx,
            animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringToggleKnob,
            label = "reelFilterThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segWidth)
                .fillMaxHeight()
                .clip(ShapeFull)
                .background(Color.White),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            ReelFilterTab.entries.forEach { tab ->
                val count = when (tab) {
                    ReelFilterTab.ALL -> allCount
                    ReelFilterTab.MEMBERS -> membersCount
                    ReelFilterTab.SUPPORTERS -> supportersCount
                }
                val isSelected = tab == active
                val ink by animateColorAsState(
                    targetValue = if (isSelected) EuthopiarColors.TextDark else EuthopiarColors.TextWhite72,
                    animationSpec = if (reduceMotion) snap() else tween(170, easing = Motion.EaseOutQuint),
                    label = "reelFilterInk_${tab.name}",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressable(
                            scaleDown = 0.96f,
                            role = Role.Tab,
                            onClick = { onSelect(tab) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${tab.label} · $count",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 11.sp,
                            color = ink,
                        ).tabularNumbers(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReelHairlineRule(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth(0.70f)
            .height(0.8.dp)
            .background(
                Brush.horizontalGradient(
                    0.0f to Color.Transparent,
                    0.5f to GoldAccent.copy(alpha = 0.50f),
                    1.0f to Color.Transparent,
                ),
            ),
    )
}

@Composable
private fun CreditSectionTitle(text: String) {
    Text(
        text = text,
        style = TextStyle(
            fontFamily = AppSmallFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            letterSpacing = 2.6.sp,
            color = GoldAccent,
        ),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp),
    )
}

@Composable
private fun ExecutiveProducerBilling(supporter: BmacSupporterEntry) {
    val dateText = remember(supporter.supportedAtMs) { formatCreditDate(supporter.supportedAtMs) }
    val providerTag = remember(supporter.provider) { formatCreditProvider(supporter.provider) }
    val metaLine = remember(providerTag, dateText) {
        listOfNotNull(providerTag, dateText?.let { "SINCE ${it.uppercase(Locale.US)}" }).joinToString(" · ")
    }
    val tier = remember(supporter.tierLabel) {
        supporter.tierLabel.trim().ifEmpty { "Monthly Member" }
    }
    val note = supporter.publicNote?.trim().orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (metaLine.isNotEmpty()) {
            Text(
                text = metaLine,
                style = TextStyle(
                    fontFamily = AppSmallFontFamily,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.9.sp,
                    color = EuthopiarColors.TextWhite42,
                ).tabularNumbers(),
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 4.dp),
        ) {
            SupporterMonochromeAvatar(
                displayName = supporter.displayName,
                avatarUrl = supporter.avatarUrl,
                sizeDp = 34,
                ringColor = GoldAccent.copy(alpha = 0.72f),
            )
            Text(
                text = supporter.displayName.uppercase(Locale.US),
                style = TextStyle(
                    fontFamily = AppSmallFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 27.sp,
                    lineHeight = 30.sp,
                    letterSpacing = 0.8.sp,
                    color = Color.White,
                ),
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 260.dp),
            )
        }
        if (note.isNotEmpty()) {
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = "“$note”",
                style = TextStyle(
                    fontFamily = AppFontFamily,
                    fontStyle = FontStyle.Italic,
                    fontSize = 11.8.sp,
                    lineHeight = 16.5.sp,
                    color = EuthopiarColors.TextWhite72,
                ),
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 290.dp),
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = "✦ ${tier.uppercase(Locale.US)}",
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
                color = BrassBright.copy(alpha = 0.86f),
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun AssociateProducerItem(
    supporter: BmacSupporterEntry,
    expanded: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val providerTag = remember(supporter.provider) { formatCreditProvider(supporter.provider) }
    val dateText = remember(supporter.supportedAtMs) { formatCreditDate(supporter.supportedAtMs) }
    val tier = remember(supporter.tierLabel) { supporter.tierLabel.trim().ifEmpty { "Legend" } }
    val note = supporter.publicNote?.trim().orEmpty()
    val hasNote = note.isNotEmpty()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (hasNote) {
                    Modifier.pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClickLabel = "Read note from ${supporter.displayName}",
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            SupporterMonochromeAvatar(
                displayName = supporter.displayName,
                avatarUrl = supporter.avatarUrl,
                sizeDp = 24,
                ringColor = PearlIvory.copy(alpha = 0.34f),
            )
            Text(
                text = supporter.displayName.uppercase(Locale.US),
                style = TextStyle(
                    fontFamily = AppSmallFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 17.sp,
                    lineHeight = 20.sp,
                    letterSpacing = 0.4.sp,
                    color = PearlIvory,
                ),
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = listOfNotNull(tier.uppercase(Locale.US), providerTag).joinToString(" · "),
            style = TextStyle(
                fontFamily = AppSmallFontFamily,
                fontSize = 9.5.sp,
                letterSpacing = 0.9.sp,
                color = EuthopiarColors.TextWhite42,
            ),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (hasNote) {
            AnimatedVisibility(
                visible = expanded,
                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(180, easing = Motion.EaseOutQuint)) + expandVertically(tween(220, easing = Motion.EaseOutQuint)),
                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(120)) + shrinkVertically(tween(160, easing = Motion.DrawerCurve)),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 5.dp),
                ) {
                    Text(
                        text = "“$note”",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontStyle = FontStyle.Italic,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = EuthopiarColors.TextWhite72,
                        ),
                        textAlign = TextAlign.Center,
                    )
                    if (dateText != null) {
                        Text(
                            text = dateText,
                            style = TextStyle(
                                fontFamily = AppSmallFontFamily,
                                fontSize = 9.sp,
                                color = EuthopiarColors.TextWhite42,
                            ).tabularNumbers(),
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpecialThanksCreditLine(
    supporter: BmacSupporterEntry,
    expanded: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val tier = remember(supporter.tierLabel) { supporter.tierLabel.trim().ifEmpty { "Supporter" } }
    val providerTag = remember(supporter.provider) { formatCreditProvider(supporter.provider) }
    val dateText = remember(supporter.supportedAtMs) { formatCreditDate(supporter.supportedAtMs) }
    val note = supporter.publicNote?.trim().orEmpty()
    val hasNote = note.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (hasNote) {
                    Modifier.pressable(
                        scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                        role = Role.Button,
                        onClickLabel = "Toggle note from ${supporter.displayName}",
                        onClick = onClick,
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = tier.uppercase(Locale.US),
                style = TextStyle(
                    fontFamily = AppSmallFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.1.sp,
                    color = EuthopiarColors.TextWhite42,
                ),
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "·",
                style = TextStyle(
                    fontFamily = AppSmallFontFamily,
                    fontSize = 11.sp,
                    color = GoldAccent.copy(alpha = 0.60f),
                ),
                modifier = Modifier.padding(horizontal = 10.dp),
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SupporterMonochromeAvatar(
                    displayName = supporter.displayName,
                    avatarUrl = supporter.avatarUrl,
                    sizeDp = 20,
                    ringColor = Color.White.copy(alpha = 0.24f),
                )
                Text(
                    text = supporter.displayName,
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.5.sp,
                        color = Color.White.copy(alpha = 0.92f),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (hasNote) {
                    Text(
                        text = if (expanded) "▴" else "▾",
                        style = TextStyle(
                            fontSize = 10.sp,
                            color = GoldAccent.copy(alpha = 0.72f),
                        ),
                    )
                }
            }
        }

        if (hasNote) {
            AnimatedVisibility(
                visible = expanded,
                enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(180, easing = Motion.EaseOutQuint)) + expandVertically(tween(220, easing = Motion.EaseOutQuint)),
                exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(120)) + shrinkVertically(tween(160, easing = Motion.DrawerCurve)),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 4.dp, start = 18.dp, end = 18.dp),
                ) {
                    Text(
                        text = "“$note”",
                        style = TextStyle(
                            fontFamily = AppFontFamily,
                            fontStyle = FontStyle.Italic,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = EuthopiarColors.TextWhite72,
                        ),
                        textAlign = TextAlign.Center,
                    )
                    val meta = listOfNotNull(providerTag, dateText).joinToString(" · ")
                    if (meta.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = meta,
                            style = TextStyle(
                                fontFamily = AppSmallFontFamily,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.8.sp,
                                color = EuthopiarColors.TextWhite42,
                            ).tabularNumbers(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SupporterMonochromeAvatar(
    displayName: String,
    avatarUrl: String?,
    sizeDp: Int,
    ringColor: Color,
) {
    val context = LocalContext.current
    val initials = remember(displayName) { computeSupporterInitials(displayName) }
    val validUrl = remember(avatarUrl) {
        avatarUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
    }
    var photoFailed by remember(validUrl) { mutableStateOf(false) }

    val ringWidth = if (sizeDp >= 30) 1.dp else 0.7.dp
    val ringGap = if (sizeDp >= 30) 2.dp else 1.2.dp
    val initialSp = (sizeDp * 0.34f).coerceIn(8f, 12f).sp

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .border(ringWidth, ringColor, CircleShape)
            .padding(ringGap)
            .clip(CircleShape)
            .background(Color(0xFF151821)),
        contentAlignment = Alignment.Center,
    ) {
        if (validUrl != null && !photoFailed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(validUrl)
                    .size(160)
                    .crossfade(true)
                    .build(),
                contentDescription = "$displayName avatar",
                contentScale = ContentScale.Crop,
                onError = { photoFailed = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = initials,
                style = TextStyle(
                    fontFamily = AppSmallFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = initialSp,
                    letterSpacing = 0.4.sp,
                    color = PearlIvory.copy(alpha = 0.86f),
                ),
                maxLines = 1,
            )
        }
    }
}

private fun isAssociateProducer(supporter: BmacSupporterEntry): Boolean =
    SupporterConfig.isHighTierSupporter(supporter)

private fun computeSupporterInitials(displayName: String): String {
    val clean = displayName.trim()
    if (clean.isEmpty()) return "EU"
    val tokens = clean.split(Regex("[\\s_\\-.]+")).filter { it.isNotEmpty() }
    return when {
        tokens.size >= 2 -> "${tokens[0].first().uppercaseChar()}${tokens[1].first().uppercaseChar()}"
        clean.length >= 2 -> clean.substring(0, 2).uppercase(Locale.US)
        else -> clean.uppercase(Locale.US)
    }
}

private fun formatCreditProvider(provider: String?): String? =
    SupporterConfig.formatProviderShortTag(provider)

private fun formatCreditDate(supportedAtMs: Long): String? {
    if (supportedAtMs <= 0L) return null
    return SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(supportedAtMs))
}
