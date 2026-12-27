package com.kuneplay.app.ui.navigation

import androidx.compose.animation.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import androidx.lifecycle.Lifecycle
import android.os.SystemClock
import com.kuneplay.app.core.model.MediaItem
import com.kuneplay.app.core.registry.PluginRegistry
import com.kuneplay.app.ui.details.MediaDetailsScreen
import com.kuneplay.app.ui.home.HomeScreen
import com.kuneplay.app.ui.player.PlayerScreen
import com.kuneplay.app.ui.search.SearchScreen
import com.kuneplay.app.ui.walkthrough.SpotlightWalkthroughOverlay
import com.kuneplay.app.ui.walkthrough.WalkthroughCoordinator
import com.kuneplay.app.ui.components.AppSnackbarController
import com.kuneplay.app.ui.components.AppSnackbarHost
import com.kuneplay.app.ui.components.AppSnackbarHostState
import com.kuneplay.app.ui.components.GlassOverlayHostLayer
import com.kuneplay.app.ui.components.GlassOverlayHostState
import com.kuneplay.app.ui.components.LocalActiveHazeState
import com.kuneplay.app.ui.components.LocalGlassOverlayHost
import com.kuneplay.app.ui.components.LocalHazeMaxSourceZIndex
import com.kuneplay.app.ui.components.LocalSnackbarController
import com.kuneplay.app.ui.profile.DetroitProfileUnlockDialog
import com.kuneplay.app.ui.profile.QuickProfileSwitcherDialog
import com.kuneplay.app.ui.theme.*
import com.kuneplay.app.ui.util.findActivity
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.net.URLEncoder
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.hazeSource

val LocalNavbarVisible = compositionLocalOf { mutableStateOf(true) }

private var lastNavigationEventTime = -100000L
private const val NAVIGATION_DEBOUNCE_MS = 500L

/**
 * Safely navigates to a target route, preventing duplicate backstack entries and multi-click spam.
 * 1. Checks if the current screen lifecycle is RESUMED (if it is transitioning away or paused, navigation is blocked).
 * 2. Applies a 500ms time-window debounce across the application.
 * 3. Enforces launchSingleTop = true so identical destinations cannot be pushed on top of each other.
 */
internal fun NavController.navigateSafely(
    route: String,
    builder: (NavOptionsBuilder.() -> Unit)? = null
) {
    val currentEntry = currentBackStackEntry
    if (currentEntry != null && currentEntry.lifecycle.currentState != Lifecycle.State.RESUMED) {
        return
    }

    val now = SystemClock.elapsedRealtime()
    if (now - lastNavigationEventTime < NAVIGATION_DEBOUNCE_MS) {
        return
    }
    lastNavigationEventTime = now

    navigate(route) {
        launchSingleTop = true
        builder?.invoke(this)
    }
}

/**
 * Computes directional scroll delta handling item boundary transitions and heterogeneous item sizes.
 * If currentIndex > previousIndex, user scrolled DOWN (content moved UP) past at least one item boundary,
 * so the delta is guaranteed positive and clamped to at least [thresholdPx].
 * If currentIndex < previousIndex, user scrolled UP (content moved DOWN) past at least one item boundary,
 * so the delta is guaranteed negative and clamped to at most -[thresholdPx].
 */
internal fun computeScrollDelta(
    currentIndex: Int,
    currentOffset: Int,
    previousIndex: Int,
    previousOffset: Int,
    itemDimension: Int,
    thresholdPx: Float
): Float {
    return if (currentIndex > previousIndex) {
        val estimatedPassed = (currentIndex - previousIndex) * itemDimension - previousOffset + currentOffset
        maxOf(thresholdPx, estimatedPassed.toFloat())
    } else if (currentIndex < previousIndex) {
        val estimatedPassed = (currentIndex - previousIndex) * itemDimension - previousOffset + currentOffset
        minOf(-thresholdPx, estimatedPassed.toFloat())
    } else {
        (currentOffset - previousOffset).toFloat()
    }
}

/**
 * Accumulates directional scroll deltas against a threshold before requesting navbar visibility changes.
 * Direction reversals immediately reset opposing accumulation, preventing flutter and jitter.
 */
internal class ScrollDirectionAccumulator(val thresholdPx: Float) {
    var accumulatedScroll = 0f
        private set

    /**
     * Updates the accumulator with [delta].
     * Returns true if navbar should show, false if navbar should hide, or null if threshold not reached.
     */
    fun onDelta(delta: Float): Boolean? {
        if (delta > 0f) {
            if (accumulatedScroll < 0f) {
                accumulatedScroll = 0f
            }
            accumulatedScroll += delta
            if (accumulatedScroll >= thresholdPx) {
                accumulatedScroll = 0f
                return false
            }
        } else if (delta < 0f) {
            if (accumulatedScroll > 0f) {
                accumulatedScroll = 0f
            }
            accumulatedScroll += delta
            if (accumulatedScroll <= -thresholdPx) {
                accumulatedScroll = 0f
                return true
            }
        }
        return null
    }

    fun reset() {
        accumulatedScroll = 0f
    }
}

private data class NavbarScrollSnapshot(
    val index: Int,
    val offset: Int,
    val isScrollInProgress: Boolean
)

/**
 * Resolves navbar visibility change for a scroll-state emission:
 * - Always reveals the navbar near the top of content (including programmatic scroll-to-top).
 * - Ignores passive layout/data shifts while [isScrollInProgress] is false so async prepends
 *   (such as Search recent history loading above index 0) never hide the navbar.
 * - Accumulates genuine user drag/fling deltas when [isScrollInProgress] is true.
 */
internal fun resolveNavbarScrollStep(
    currentIndex: Int,
    currentOffset: Int,
    previousIndex: Int,
    previousOffset: Int,
    isScrollInProgress: Boolean,
    itemDimension: Int,
    thresholdPx: Float,
    accumulator: ScrollDirectionAccumulator
): Boolean? {
    val isNearTop = currentIndex == 0 && currentOffset < thresholdPx
    if (isNearTop) {
        accumulator.reset()
        return true
    }
    if (!isScrollInProgress) {
        accumulator.reset()
        return null
    }
    val delta = computeScrollDelta(
        currentIndex = currentIndex,
        currentOffset = currentOffset,
        previousIndex = previousIndex,
        previousOffset = previousOffset,
        itemDimension = itemDimension,
        thresholdPx = thresholdPx
    )
    return accumulator.onDelta(delta)
}

@Composable
fun ObserveScrollForNavbar(lazyListState: androidx.compose.foundation.lazy.LazyListState) {
    // Side navigation rail occupies a dedicated edge gutter and must remain accessible during scroll.
    if (com.kuneplay.app.ui.theme.LocalNavigationLayout.current.hasSideRail) return

    val navbarVisible = LocalNavbarVisible.current
    val thresholdPx = with(LocalDensity.current) { 28.dp.toPx() }

    LaunchedEffect(lazyListState, thresholdPx) {
        var previousIndex = lazyListState.firstVisibleItemIndex
        var previousOffset = lazyListState.firstVisibleItemScrollOffset
        val accumulator = ScrollDirectionAccumulator(thresholdPx)

        snapshotFlow {
            NavbarScrollSnapshot(
                index = lazyListState.firstVisibleItemIndex,
                offset = lazyListState.firstVisibleItemScrollOffset,
                isScrollInProgress = lazyListState.isScrollInProgress
            )
        }
            .distinctUntilChanged()
            .collect { (currentIndex, currentOffset, isScrolling) ->
                val itemSize = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: thresholdPx.toInt()
                val visibilityChange = resolveNavbarScrollStep(
                    currentIndex = currentIndex,
                    currentOffset = currentOffset,
                    previousIndex = previousIndex,
                    previousOffset = previousOffset,
                    isScrollInProgress = isScrolling,
                    itemDimension = itemSize,
                    thresholdPx = thresholdPx,
                    accumulator = accumulator
                )

                previousIndex = currentIndex
                previousOffset = currentOffset

                if (visibilityChange != null) {
                    navbarVisible.value = visibilityChange
                }
            }
    }
}

@Composable
fun ObserveScrollForNavbar(gridState: androidx.compose.foundation.lazy.grid.LazyGridState) {
    // Side navigation rail occupies a dedicated edge gutter and must remain accessible during scroll.
    if (com.kuneplay.app.ui.theme.LocalNavigationLayout.current.hasSideRail) return

    val navbarVisible = LocalNavbarVisible.current
    val thresholdPx = with(LocalDensity.current) { 28.dp.toPx() }

    LaunchedEffect(gridState, thresholdPx) {
        var previousIndex = gridState.firstVisibleItemIndex
        var previousOffset = gridState.firstVisibleItemScrollOffset
        val accumulator = ScrollDirectionAccumulator(thresholdPx)

        snapshotFlow {
            NavbarScrollSnapshot(
                index = gridState.firstVisibleItemIndex,
                offset = gridState.firstVisibleItemScrollOffset,
                isScrollInProgress = gridState.isScrollInProgress
            )
        }
            .distinctUntilChanged()
            .collect { (currentIndex, currentOffset, isScrolling) ->
                val itemHeight = gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: thresholdPx.toInt()
                val visibilityChange = resolveNavbarScrollStep(
                    currentIndex = currentIndex,
                    currentOffset = currentOffset,
                    previousIndex = previousIndex,
                    previousOffset = previousOffset,
                    isScrollInProgress = isScrolling,
                    itemDimension = itemHeight,
                    thresholdPx = thresholdPx,
                    accumulator = accumulator
                )

                previousIndex = currentIndex
                previousOffset = currentOffset

                if (visibilityChange != null) {
                    navbarVisible.value = visibilityChange
                }
            }
    }
}

@Composable
fun AppNavHost(
    navController: NavHostController = rememberNavController(),
    registry: PluginRegistry = PluginRegistry.Default
) {
    val reduceMotion = LocalReduceMotion.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val visibleEntries by navController.visibleEntries.collectAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: NavTab.HOME.route
    LaunchedEffect(currentRoute) {
        com.kuneplay.app.core.telemetry.CrashBreadcrumbTracker.recordRoute(currentRoute)
        com.kuneplay.app.core.network.VaultCallTelemetry.markScreen(currentRoute)
    }
    val isFullscreenRoute: (String?) -> Boolean = { route ->
        route != null && (route.startsWith("details") || route.startsWith("player") || route.startsWith("settings/") || route.startsWith("recommender"))
    }
    val isFullscreen = isFullscreenRoute(currentRoute)
    val isAnyFullscreenVisible = isFullscreen || visibleEntries.any { isFullscreenRoute(it.destination.route) }

    val navbarVisible = remember { mutableStateOf(true) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val preferencesRepository = remember { com.kuneplay.app.data.preferences.PreferencesRepository.getInstance(context) }
    val cardScaleMode by preferencesRepository.cardScaleMode.collectAsState(initial = com.kuneplay.app.data.preferences.CardScaleMode.FLAGSHIP)
    val navbarStyle by preferencesRepository.navbarStyle.collectAsState(initial = com.kuneplay.app.data.preferences.NavbarStyle.FLOATING)
    val firstRunCompleted by preferencesRepository.firstRunCompleted.collectAsState(initial = null)
    val isAmoledMode by preferencesRepository.amoledMode.collectAsState(initial = true)
    val isUiBlurEnabled by preferencesRepository.uiBlurEnabled.collectAsState(initial = true)
    val glassStyle by preferencesRepository.glassStyle.collectAsState(initial = com.kuneplay.app.data.preferences.GlassStyle.LIQUID)
    val giftManager = remember(context) { com.kuneplay.app.data.gifts.GiftManager.getInstance(context) }
    val giftEntitlements by giftManager.entitlements.collectAsState()
    val pendingEquipPromptGrant by giftManager.pendingEquipPromptGrant.collectAsState()

    val windowDimensions = com.kuneplay.app.ui.theme.rememberWindowDimensions()

    val snackbarHostState = remember { AppSnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val snackbarController = remember(snackbarHostState, coroutineScope) {
        AppSnackbarController(snackbarHostState, coroutineScope)
    }

    val tabReselectionEvents = remember { kotlinx.coroutines.flow.MutableSharedFlow<NavTab>(extraBufferCapacity = 1) }
    val navbarHazeState = rememberHazeState()
    val overlayHazeState = rememberHazeState()
    val glassOverlayHostState = remember { GlassOverlayHostState() }
    val liquidBackdropController = com.kuneplay.app.ui.theme.rememberLiquidBackdropController()
    val tiltLightState = rememberLiquidTiltLightState(
        enabled = glassStyle == com.kuneplay.app.data.preferences.GlassStyle.LIQUID &&
            !reduceMotion &&
            !currentRoute.startsWith("player")
    )

    CompositionLocalProvider(
        LocalNavbarVisible provides navbarVisible,
        LocalNavbarHazeState provides navbarHazeState,
        LocalActiveHazeState provides overlayHazeState,
        LocalGlassOverlayHost provides glassOverlayHostState,
        com.kuneplay.app.ui.theme.LocalLiquidBackdropController provides liquidBackdropController,
        LocalLiquidLightState provides tiltLightState,
        com.kuneplay.app.ui.components.LocalCardScaleMode provides cardScaleMode,
        LocalSnackbarController provides snackbarController,
        LocalTabReselection provides tabReselectionEvents,
        com.kuneplay.app.ui.theme.LocalAmoledMode provides isAmoledMode,
        com.kuneplay.app.ui.theme.LocalUiBlurEnabled provides isUiBlurEnabled,
        com.kuneplay.app.ui.theme.LocalGlassStyle provides glassStyle,
        com.kuneplay.app.data.gifts.LocalEntitlements provides giftEntitlements
    ) {
        val profileManager = remember { com.kuneplay.app.data.profile.ProfileManager.getInstance(context) }
        val supabaseSyncManager = remember { com.kuneplay.app.data.sync.supabase.SupabaseSyncManager.getInstance(context) }
        val authMode by com.kuneplay.app.data.auth.AuthAccessGate.authMode.collectAsState()
        val pendingAuthPrompt by com.kuneplay.app.data.auth.AuthAccessGate.pendingPrompt.collectAsState()
        val pendingPasswordReset by com.kuneplay.app.data.auth.AuthAccessGate.pendingPasswordReset.collectAsState()
        val isGuestMode = authMode == com.kuneplay.app.data.auth.AuthMode.GUEST
        LaunchedEffect(currentRoute, isGuestMode) {
            if (isGuestMode && !com.kuneplay.app.data.auth.AuthAccessGate.isRouteAllowedForGuest(currentRoute)) {
                com.kuneplay.app.data.auth.AuthAccessGate.notifySignInRequired(
                    com.kuneplay.app.data.auth.AuthAccessGate.promptActionForBlockedRoute(currentRoute)
                )
                val popped = navController.popBackStack(NavTab.HOME.route, inclusive = false)
                if (!popped) {
                    navController.navigate(NavTab.HOME.route) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }
        val activeProfile by profileManager.activeProfile.collectAsState()
        val unlockedProfileIds by profileManager.unlockedProfileIds.collectAsState()
        val isCurrentProfileUnlocked = !activeProfile.isPinLocked || unlockedProfileIds.contains(activeProfile.id)
        var showColdStartSwitcher by remember { mutableStateOf(false) }

        LaunchedEffect(firstRunCompleted, isCurrentProfileUnlocked, authMode) {
            when {
                firstRunCompleted == false -> com.kuneplay.app.ui.splash.AppLaunchCoordinator.notifyDestinationMode(
                    com.kuneplay.app.ui.splash.LaunchDestinationMode.ONBOARDING
                )
                firstRunCompleted == true && authMode == com.kuneplay.app.data.auth.AuthMode.SIGNED_OUT ->
                    com.kuneplay.app.ui.splash.AppLaunchCoordinator.notifyDestinationMode(
                        com.kuneplay.app.ui.splash.LaunchDestinationMode.HOME
                    )
                firstRunCompleted == true && authMode != com.kuneplay.app.data.auth.AuthMode.UNKNOWN && !isCurrentProfileUnlocked ->
                    com.kuneplay.app.ui.splash.AppLaunchCoordinator.notifyDestinationMode(
                        com.kuneplay.app.ui.splash.LaunchDestinationMode.PIN_LOCK
                    )
                firstRunCompleted == true && authMode != com.kuneplay.app.data.auth.AuthMode.UNKNOWN && isCurrentProfileUnlocked ->
                    com.kuneplay.app.ui.splash.AppLaunchCoordinator.notifyDestinationMode(
                        com.kuneplay.app.ui.splash.LaunchDestinationMode.HOME
                    )
            }
        }

        if (firstRunCompleted == null || (firstRunCompleted == true && authMode == com.kuneplay.app.data.auth.AuthMode.UNKNOWN)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
            return@CompositionLocalProvider
        }

        var isOnboardingExiting by remember { mutableStateOf(false) }
        val onboardingAlpha by animateFloatAsState(
            targetValue = if (isOnboardingExiting) 0f else 1f,
            animationSpec = if (reduceMotion) {
                snap()
            } else {
                tween(durationMillis = Motion.DurationExit, easing = Motion.EaseOutQuint)
            },
            label = "onboardingExitAlpha"
        )

        if (firstRunCompleted == false) {
            CompositionLocalProvider(
                LocalActiveHazeState provides null,
                LocalGlassOverlayHost provides null
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = onboardingAlpha
                            if (!reduceMotion) {
                                val s = 1f + (1f - onboardingAlpha) * 0.02f
                                scaleX = s
                                scaleY = s
                            }
                        }
                ) {
                    com.kuneplay.app.ui.onboarding.OnboardingScreen(
                        onComplete = {
                            coroutineScope.launch {
                                isOnboardingExiting = true
                                if (!reduceMotion) {
                                    delay(Motion.DurationExit.toLong())
                                }
                                preferencesRepository.setFirstRunCompleted(true)
                            }
                        }
                    )
                }
            }
            return@CompositionLocalProvider
        }

        if (authMode == com.kuneplay.app.data.auth.AuthMode.SIGNED_OUT) {
            CompositionLocalProvider(
                LocalActiveHazeState provides null,
                LocalGlassOverlayHost provides null
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    com.kuneplay.app.ui.auth.AuthScreen(
                        onAuthenticated = {
                            navController.popBackStack(NavTab.HOME.route, inclusive = false)
                        },
                        onContinueAsGuest = {
                            navController.popBackStack(NavTab.HOME.route, inclusive = false)
                        }
                    )
                    if (pendingPasswordReset != null) {
                        com.kuneplay.app.ui.auth.ResetPasswordDialog(
                            onSuccess = {
                                snackbarController.show("Kata sandi berhasil diperbarui.")
                                navController.popBackStack(NavTab.HOME.route, inclusive = false)
                            },
                            onDismiss = {
                                com.kuneplay.app.data.auth.AuthAccessGate.setPendingPasswordReset(null)
                            }
                        )
                    }
                }
            }
            return@CompositionLocalProvider
        }

        if (!isCurrentProfileUnlocked) {
            val isPinRevealReady by com.kuneplay.app.ui.splash.AppLaunchCoordinator.isHeaderRevealReady.collectAsState()
            val isPinIgnitionActive by com.kuneplay.app.ui.splash.AppLaunchCoordinator.isIgnitionActive.collectAsState()
            CompositionLocalProvider(
                LocalActiveHazeState provides null,
                LocalGlassOverlayHost provides null
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    DetroitProfileUnlockDialog(
                        profile = activeProfile,
                        onDismissRequest = {
                            activity?.finish()
                        },
                        onUnlocked = {
                            profileManager.unlockProfile(activeProfile.id)
                        },
                        onSwitchProfileClick = {
                            showColdStartSwitcher = true
                        },
                        inlineHost = true,
                        revealReady = isPinRevealReady || !isPinIgnitionActive
                    )

                    if (showColdStartSwitcher) {
                        QuickProfileSwitcherDialog(
                            onDismissRequest = { showColdStartSwitcher = false },
                            onManageProfilesClick = {
                                showColdStartSwitcher = false
                            }
                        )
                    }
                }
            }
            return@CompositionLocalProvider
        }

        val tvManager = remember { com.kuneplay.app.data.tv.TvCompanionManager.getInstance(context) }
        val tvConnState by tvManager.connectionState.collectAsState()
        val connectedTv by tvManager.connectedTv.collectAsState()
        val tvNowPlaying by tvManager.nowPlaying.collectAsState()
        var showGlobalTvRemoteSheet by remember { mutableStateOf(false) }
        var dismissedPillForTvId by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(tvConnState) {
            if (tvConnState == com.kuneplay.app.data.tv.TvConnectionState.DISCONNECTED) {
                dismissedPillForTvId = null
            }
        }

        LaunchedEffect(tvManager) {
            tvManager.pairEvents.collect { event ->
                when (event) {
                    is com.kuneplay.app.data.tv.TvPairEvent.Paired -> {
                        dismissedPillForTvId = null
                        snackbarController.show("Paired with ${event.tv.name}")
                        showGlobalTvRemoteSheet = true
                    }
                    is com.kuneplay.app.data.tv.TvPairEvent.Failed -> {
                        snackbarController.show(event.message)
                    }
                }
            }
        }

        LaunchedEffect(giftManager) {
            if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) return@LaunchedEffect
            giftManager.openGiftBoxEvents.collect {
                navController.navigateSafely("settings/gifts")
            }
        }

        LaunchedEffect(giftManager) {
            if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) return@LaunchedEffect
            giftManager.openSupportersWallEvents.collect {
                navController.navigateSafely("settings/supporters")
            }
        }

        val showNavRail = windowDimensions.useSideNavigationRail && !isFullscreen
        val showBottomNav = !windowDimensions.useSideNavigationRail && !isFullscreen

        val layoutDirection = LocalLayoutDirection.current
        val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val leftSysInset = WindowInsets.displayCutout.union(WindowInsets.navigationBars)
            .asPaddingValues()
            .calculateLeftPadding(layoutDirection)
        val sideRailStartClearance = if (showNavRail) {
            calculateSideRailStartClearance(
                style = navbarStyle,
                isCompactHeight = windowDimensions.isCompactHeight,
                leftSysInset = leftSysInset
            )
        } else {
            0.dp
        }
        val navBottomClearanceBase = if (navbarStyle == com.kuneplay.app.data.preferences.NavbarStyle.FLOATING) {
            Dimens.bottomClearanceFloating
        } else {
            Dimens.bottomClearanceDocked
        }
        val navigationLayoutState = NavigationLayoutState(
            hasBottomNav = showBottomNav,
            hasSideRail = showNavRail,
            isRailFloating = showNavRail && navbarStyle == com.kuneplay.app.data.preferences.NavbarStyle.FLOATING,
            isCompactRail = windowDimensions.isCompactHeight,
            sideRailStartClearance = sideRailStartClearance,
            bottomNavClearance = navBottomClearanceBase + navBarBottomInset
        )

        val onSelectNavTab: (NavTab) -> Unit = { tab ->
            navbarVisible.value = true
            val blockedAction = if (isGuestMode) {
                when (tab) {
                    NavTab.LIBRARY -> com.kuneplay.app.data.auth.ProtectedAction.VIEW_LIBRARY
                    NavTab.PROFILE -> com.kuneplay.app.data.auth.ProtectedAction.VIEW_PROFILE
                    NavTab.DISCOVER -> com.kuneplay.app.data.auth.ProtectedAction.VIEW_DISCOVER
                    else -> null
                }
            } else {
                null
            }
            if (blockedAction != null) {
                com.kuneplay.app.data.auth.AuthAccessGate.notifySignInRequired(blockedAction)
            } else {
                when (tab) {
                    NavTab.HOME -> {
                        navController.popBackStack(NavTab.HOME.route, inclusive = false)
                    }
                    NavTab.DISCOVER -> {
                        navController.navigateSafely("recommender")
                    }
                    else -> {
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            }
        }
        val onReselectNavTab: (NavTab) -> Unit = { tab ->
            navbarVisible.value = true
            val currentDest = navController.currentDestination?.route
            if (currentDest != null && currentDest != tab.route) {
                navController.popBackStack(tab.route, inclusive = false)
            } else {
                coroutineScope.launch {
                    tabReselectionEvents.emit(tab)
                }
            }
        }

        LaunchedEffect(showNavRail) {
            if (showNavRail) {
                navbarVisible.value = true
            }
        }

        val currentAppVersion = remember(context) {
            com.kuneplay.app.data.update.AppUpdateManager.getInstance(context).getCurrentVersionName()
        }
        val lastSavedVersion by preferencesRepository.lastAppVersion.collectAsState(initial = null)
        val walkthroughCompletedVersion by preferencesRepository.walkthroughCompletedVersion.collectAsState(initial = null)

        DisposableEffect(navController) {
            WalkthroughCoordinator.instance.navigationHandler = { route ->
                if (route == "home" || route == NavTab.HOME.route) {
                    navController.popBackStack(NavTab.HOME.route, inclusive = false)
                } else {
                    navController.navigateSafely(route)
                }
            }
            onDispose {
                WalkthroughCoordinator.instance.navigationHandler = null
            }
        }

        LaunchedEffect(firstRunCompleted, lastSavedVersion, walkthroughCompletedVersion, activeProfile.isKids) {
            if (firstRunCompleted != true) return@LaunchedEffect
            if (activeProfile.isKids) return@LaunchedEffect
            val lastVer = lastSavedVersion ?: return@LaunchedEffect
            val completedVer = walkthroughCompletedVersion ?: return@LaunchedEffect

            if (completedVer.isNotBlank()) return@LaunchedEffect

            val coordinator = WalkthroughCoordinator.instance
            if (!coordinator.isActive) {
                val isFreshInstall = lastVer.isBlank()
                if (isFreshInstall) {
                    coordinator.start(isFreshInstall = true)
                } else {
                    // Existing installation updated to a newer version: do not show the walkthrough
                    preferencesRepository.setWalkthroughCompletedVersion(currentAppVersion)
                }
            }
        }

        CompositionLocalProvider(
            LocalNavigationLayout provides navigationLayoutState,
            LocalWindowDimensions provides windowDimensions
        ) {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                            if (navController.previousBackStackEntry != null) {
                                navController.popBackStack()
                                true
                            } else {
                                false
                            }
                        } else {
                            false
                        }
                    },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { innerPadding ->
                val isLowEndDevice = remember(context) { context.isLowEndHardware() }
                val captureLiquidBackdrop = isUiBlurEnabled &&
                    glassStyle == com.kuneplay.app.data.preferences.GlassStyle.LIQUID &&
                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                    !isLowEndDevice
                val visibleEntries by navController.visibleEntries.collectAsState()
                val isHomeActiveRoute = currentRoute == NavTab.HOME.route
                val captureNavHostLiquid = captureLiquidBackdrop && !isFullscreen && !isHomeActiveRoute
                LaunchedEffect(currentRoute, visibleEntries.size, captureLiquidBackdrop, isFullscreen) {
                    if (!captureLiquidBackdrop || isFullscreen) return@LaunchedEffect
                    liquidBackdropController.forceRefresh()
                    var maxFrames = 45
                    while (visibleEntries.size > 1 && maxFrames > 0) {
                        withFrameNanos { }
                        liquidBackdropController.forceRefresh()
                        maxFrames--
                    }
                    repeat(2) {
                        withFrameNanos { }
                        liquidBackdropController.forceRefresh()
                    }
                }
                val isLiquidStyleActive = glassStyle == com.kuneplay.app.data.preferences.GlassStyle.LIQUID
                val isRtl = layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl
                val activeConnectedTvEarly = connectedTv
                val showTvQuickPillEarly = activeConnectedTvEarly != null &&
                    tvConnState == com.kuneplay.app.data.tv.TvConnectionState.CONNECTED &&
                    !currentRoute.startsWith("player") &&
                    currentRoute != "settings/tv_companion" &&
                    dismissedPillForTvId != activeConnectedTvEarly.id
                val needsOverlayHaze = glassOverlayHostState.hasEntries ||
                    snackbarHostState.currentSnackbarData != null ||
                    showTvQuickPillEarly ||
                    WalkthroughCoordinator.instance.isActive
                val needsNavbarHaze = isUiBlurEnabled &&
                    !isLowEndDevice &&
                    !captureLiquidBackdrop &&
                    !isAnyFullscreenVisible &&
                    navbarVisible.value
                val navbarHazeModifier = if (needsNavbarHaze) Modifier.hazeSource(state = navbarHazeState) else Modifier
                var pendingDetailsSearchQuery by remember { mutableStateOf<String?>(null) }
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (needsOverlayHaze) Modifier.hazeSource(state = overlayHazeState, zIndex = 0f) else Modifier)
                    ) {
                    NavHost(
                        navController = navController,
                        startDestination = NavTab.HOME.route,
                        modifier = Modifier
                            .fillMaxSize()
                            .liquidBackdropSource(liquidBackdropController, active = captureNavHostLiquid),
                        enterTransition = {
                            EuthopiarNavTransitions.tabEnter(
                                fromRoute = initialState.destination.route,
                                toRoute = targetState.destination.route,
                                reduceMotion = reduceMotion,
                                isLiquidGlass = isLiquidStyleActive,
                                isRtl = isRtl
                            )
                        },
                        exitTransition = {
                            EuthopiarNavTransitions.tabExit(
                                fromRoute = initialState.destination.route,
                                toRoute = targetState.destination.route,
                                reduceMotion = reduceMotion,
                                isLiquidGlass = isLiquidStyleActive,
                                isRtl = isRtl
                            )
                        },
                        popEnterTransition = {
                            EuthopiarNavTransitions.tabEnter(
                                fromRoute = initialState.destination.route,
                                toRoute = targetState.destination.route,
                                reduceMotion = reduceMotion,
                                isLiquidGlass = isLiquidStyleActive,
                                isRtl = isRtl
                            )
                        },
                        popExitTransition = {
                            EuthopiarNavTransitions.tabExit(
                                fromRoute = initialState.destination.route,
                                toRoute = targetState.destination.route,
                                reduceMotion = reduceMotion,
                                isLiquidGlass = isLiquidStyleActive,
                                isRtl = isRtl
                            )
                        }
                    ) {
            composable(
                route = NavTab.HOME.route,
                enterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                exitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popEnterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popExitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                }
            ) {
                HomeScreen(
                    registry = registry,
                    liquidBackdropController = if (captureLiquidBackdrop && isHomeActiveRoute) liquidBackdropController else null,
                    onOpenGiftBox = if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                        { navController.navigateSafely("settings/gifts") }
                    } else null,
                    onOpenRecommender = { navController.navigateSafely("recommender") },
                    onOpenProfile = {
                        if (isGuestMode) {
                            com.kuneplay.app.data.auth.AuthAccessGate.notifySignInRequired(
                                com.kuneplay.app.data.auth.ProtectedAction.VIEW_PROFILE
                            )
                        } else {
                            navController.navigateSafely(NavTab.PROFILE.route)
                        }
                    },
                    onOpenLogin = {
                        com.kuneplay.app.data.auth.AuthAccessGate.setAuthMode(
                            com.kuneplay.app.data.auth.AuthMode.SIGNED_OUT
                        )
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(navbarHazeModifier),
                    onMediaClick = { item: MediaItem ->
                        navController.navigateSafely(
                            buildDetailsRoute(
                                mediaId = item.id,
                                provider = item.provider,
                                type = item.type.name,
                                title = item.title,
                                posterUrl = item.posterUrl ?: item.backdropUrl,
                                logoUrl = item.logoUrl
                            )
                        )
                    },
                    onContinueWatchingClick = { item ->
                        val isTv = item.mediaType != "LIVE_TV" && (item.mediaType == "TV_SERIES" || item.mediaType == "ANIME" || (item.mediaType == null && item.seasonNumber != null && item.seasonNumber > 0 && item.episodeNumber != null))
                        val typeStr = if (isTv) (item.mediaType ?: "TV_SERIES") else (item.mediaType ?: "MOVIE")
                        val epData = item.episodeData ?: if (isTv) "${item.mediaId}:${item.seasonNumber ?: 1}:${item.episodeNumber ?: 1}" else item.mediaId
                        val season = if (isTv) (item.seasonNumber ?: 1) else 0
                        val episode = if (isTv) (item.episodeNumber ?: 1) else 0
                        navController.navigateSafely(
                            buildPlayerRoute(
                                mediaId = item.mediaId,
                                provider = item.provider,
                                type = typeStr,
                                episodeData = epData,
                                mediaTitle = item.title,
                                episodeTitle = if (isTv) item.episodeTitle else null,
                                season = season,
                                episode = episode
                            )
                        )
                    },
                    onPlayHero = { item, history ->
                        val isTv = item.type != com.kuneplay.app.core.model.MediaType.LIVE_TV &&
                            history?.mediaType != "LIVE_TV" &&
                            (item.type == com.kuneplay.app.core.model.MediaType.TV_SERIES ||
                            item.type == com.kuneplay.app.core.model.MediaType.ANIME ||
                            history?.mediaType == "TV_SERIES" ||
                            history?.mediaType == "ANIME" ||
                            (history?.seasonNumber != null && history.seasonNumber > 0))
                        val typeStr = if (isTv) (history?.mediaType ?: item.type.name) else "MOVIE"
                        val epData = history?.episodeData ?: if (isTv) "${item.id}:${history?.seasonNumber ?: 1}:${history?.episodeNumber ?: 1}" else item.id
                        val season = if (isTv) (history?.seasonNumber ?: 1) else 0
                        val episode = if (isTv) (history?.episodeNumber ?: 1) else 0
                        val title = history?.title?.ifBlank { item.title } ?: item.title
                        navController.navigateSafely(
                            buildPlayerRoute(
                                mediaId = item.id,
                                provider = history?.provider ?: item.provider,
                                type = typeStr,
                                episodeData = epData,
                                mediaTitle = title,
                                episodeTitle = if (isTv) history?.episodeTitle else null,
                                season = season,
                                episode = episode
                            )
                        )
                    },
                    onNavigateToPluginManager = {
                        navController.navigateSafely("settings/plugins")
                    }
                )
            }

            composable(
                route = NavTab.SEARCH.route,
                enterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                exitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popEnterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popExitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                }
            ) {
                SearchScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(navbarHazeModifier),
                    onMediaClick = { item: MediaItem ->
                        navController.navigateSafely(
                            buildDetailsRoute(
                                mediaId = item.id,
                                provider = item.provider,
                                type = item.type.name,
                                title = item.title,
                                posterUrl = item.posterUrl ?: item.backdropUrl,
                                logoUrl = item.logoUrl
                            )
                        )
                    },
                    onPlayMedia = { item: MediaItem ->
                        val isTv = item.type != com.kuneplay.app.core.model.MediaType.LIVE_TV &&
                            (item.type == com.kuneplay.app.core.model.MediaType.TV_SERIES || item.type == com.kuneplay.app.core.model.MediaType.ANIME)
                        val typeStr = item.type.name
                        val epData = if (isTv) "${item.id}:1:1" else item.id
                        navController.navigateSafely(
                            buildPlayerRoute(
                                mediaId = item.id,
                                provider = item.provider,
                                type = typeStr,
                                episodeData = epData,
                                mediaTitle = item.title,
                                episodeTitle = null,
                                season = if (isTv) 1 else -1,
                                episode = if (isTv) 1 else -1
                            )
                        )
                    },
                    onNavigateToPluginManager = {
                        navController.navigateSafely("settings/plugins")
                    },
                    onOpenRecommender = {
                        navController.navigateSafely("recommender")
                    },
                    initialQuery = pendingDetailsSearchQuery,
                    onInitialQueryConsumed = { pendingDetailsSearchQuery = null }
                )
            }

            composable(
                route = "details/{mediaId}?provider={provider}&type={type}&depth={depth}&title={title}&posterUrl={posterUrl}&logoUrl={logoUrl}",
                arguments = listOf(
                    navArgument("mediaId") { type = NavType.StringType },
                    navArgument("provider") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("type") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("depth") { type = NavType.IntType; defaultValue = 1 },
                    navArgument("title") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("posterUrl") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("logoUrl") { type = NavType.StringType; nullable = true; defaultValue = null }
                ),
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion, isRtl = isRtl) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion, isRtl = isRtl) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion, isRtl = isRtl) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion, isRtl = isRtl) }
            ) { backStackEntry ->
                val rawMediaId = backStackEntry.arguments?.getString("mediaId") ?: return@composable
                val mediaId = safeDecode(rawMediaId)
                val provider = backStackEntry.arguments?.getString("provider")
                val type = backStackEntry.arguments?.getString("type")
                val depth = backStackEntry.arguments?.getInt("depth") ?: 1
                val rawTitle = backStackEntry.arguments?.getString("title")
                val initialTitle = rawTitle?.takeIf { it.isNotBlank() }
                val rawPosterUrl = backStackEntry.arguments?.getString("posterUrl")
                val initialPosterUrl = rawPosterUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    if (url.contains("%3A", ignoreCase = true)) safeDecode(url) else url
                }
                val rawLogoUrl = backStackEntry.arguments?.getString("logoUrl")
                val initialLogoUrl = rawLogoUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    if (url.contains("%3A", ignoreCase = true)) safeDecode(url) else url
                }
                MediaDetailsScreen(
                    mediaId = mediaId,
                    provider = provider,
                    type = type,
                    initialTitle = initialTitle,
                    initialPosterUrl = initialPosterUrl,
                    initialLogoUrl = initialLogoUrl,
                    depth = depth,
                    onBack = {
                        val currentEntry = navController.currentBackStackEntry
                        if (currentEntry != null && currentEntry.lifecycle.currentState != Lifecycle.State.RESUMED) {
                            return@MediaDetailsScreen
                        }
                        if (!navController.popBackStack()) {
                            navController.navigateSafely("home") {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    onCloseToRoot = {
                        navController.popBackStack(navController.graph.startDestinationId, inclusive = false)
                    },
                    onNavigateToMedia = { rec ->
                        val p = rec.provider ?: provider ?: "tmdb"
                        navController.navigateSafely(
                            buildDetailsRoute(
                                mediaId = rec.id,
                                provider = p,
                                type = rec.type.name,
                                depth = depth + 1,
                                title = rec.title,
                                posterUrl = rec.posterUrl ?: rec.backdropUrl,
                                logoUrl = rec.logoUrl
                            )
                        )
                    },
                    onPlayMedia = { detail, episode ->
                        if (!com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(
                                com.kuneplay.app.data.auth.ProtectedAction.PLAY_VIDEO
                            )
                        ) {
                            return@MediaDetailsScreen
                        }
                        val prov = detail.provider ?: provider ?: "tmdb"
                        val firstEp = detail.episodes.firstOrNull()
                        val isTv = detail.type != com.kuneplay.app.core.model.MediaType.LIVE_TV &&
                            (firstEp == null || firstEp.seasonNumber > 0) &&
                            (detail.type == com.kuneplay.app.core.model.MediaType.TV_SERIES || detail.type == com.kuneplay.app.core.model.MediaType.ANIME)
                        val season = if (isTv) (episode?.seasonNumber ?: 1) else -1
                        val epNum = if (isTv) (episode?.episodeNumber ?: 1) else -1
                        val rawEpData = if (isTv) episode?.data else (firstEp?.data ?: episode?.data)
                        val epData = if (isTv) {
                            if (!rawEpData.isNullOrBlank() && rawEpData.contains(":")) rawEpData else "${detail.id}:$season:$epNum"
                        } else {
                            rawEpData ?: detail.id
                        }
                        val epTitle = if (isTv) (episode?.title ?: "") else ""
                        navController.navigateSafely(
                            buildPlayerRoute(
                                mediaId = detail.id,
                                provider = prov,
                                type = detail.type.name,
                                episodeData = epData,
                                mediaTitle = detail.title,
                                episodeTitle = epTitle,
                                season = season,
                                episode = epNum
                            )
                        )
                    },
                    onNavigateToPluginManager = {
                        if (com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(
                                com.kuneplay.app.data.auth.ProtectedAction.MANAGE_PLUGINS
                            )
                        ) {
                            navController.navigateSafely("settings/plugins")
                        }
                    },
                    onOpenRecommender = {
                        if (com.kuneplay.app.data.auth.AuthAccessGate.requireAuthenticated(
                                com.kuneplay.app.data.auth.ProtectedAction.VIEW_DISCOVER
                            )
                        ) {
                            navController.navigateSafely("recommender")
                        }
                    },
                    onNavigateToSearch = { query ->
                        pendingDetailsSearchQuery = query
                        navController.navigateSafely(NavTab.SEARCH.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(
                route = "player/{mediaId}?provider={provider}&type={type}&episodeData={episodeData}&mediaTitle={mediaTitle}&episodeTitle={episodeTitle}&season={season}&episode={episode}",
                arguments = listOf(
                    navArgument("mediaId") { type = NavType.StringType },
                    navArgument("provider") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("type") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("episodeData") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("mediaTitle") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("episodeTitle") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("season") { type = NavType.IntType; defaultValue = 0 },
                    navArgument("episode") { type = NavType.IntType; defaultValue = 0 }
                ),
                enterTransition = { fadeIn(animationSpec = tween(200)) },
                exitTransition = { fadeOut(animationSpec = tween(200)) },
                popEnterTransition = { fadeIn(animationSpec = tween(200)) },
                popExitTransition = { fadeOut(animationSpec = tween(200)) }
            ) { backStackEntry ->
                if (isGuestMode) {
                    GuestBlockedRouteFallback(route = "player", navController = navController)
                    return@composable
                }
                val rawMediaId = backStackEntry.arguments?.getString("mediaId") ?: return@composable
                val mediaId = safeDecode(rawMediaId)
                val provider = backStackEntry.arguments?.getString("provider")
                val type = backStackEntry.arguments?.getString("type")
                val rawEpData = backStackEntry.arguments?.getString("episodeData")
                val episodeData = rawEpData?.takeIf { it.isNotBlank() }
                val rawTitle = backStackEntry.arguments?.getString("mediaTitle")
                val mediaTitle = rawTitle?.takeIf { it.isNotBlank() }
                val isTv = type == "TV_SERIES" || type == "ANIME"
                val rawEpTitle = backStackEntry.arguments?.getString("episodeTitle")
                val episodeTitle = if (isTv) rawEpTitle?.takeIf { it.isNotBlank() } else null
                val rawSeason = backStackEntry.arguments?.getInt("season") ?: 0
                val rawEpisode = backStackEntry.arguments?.getInt("episode") ?: 0
                val season = if (isTv && rawSeason > 0) rawSeason else null
                val episode = if (isTv && rawEpisode > 0) rawEpisode else null

                PlayerScreen(
                    mediaId = mediaId,
                    provider = provider,
                    type = type,
                    episodeData = episodeData,
                    mediaTitle = mediaTitle,
                    episodeTitle = episodeTitle,
                    initialSeason = season,
                    initialEpisode = episode,
                    onBack = {
                        val currentEntry = navController.currentBackStackEntry
                        if (currentEntry != null && currentEntry.lifecycle.currentState != Lifecycle.State.RESUMED) {
                            return@PlayerScreen
                        }
                        val popped = navController.popBackStack()
                        if (!popped) {
                            navController.navigateSafely(NavTab.HOME.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    },
                    onNavigateToPluginManager = { navController.navigateSafely("settings/plugins") }
                )
            }

            composable(
                route = NavTab.LIBRARY.route,
                enterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                exitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popEnterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popExitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                }
            ) {
                if (isGuestMode) {
                    GuestBlockedRouteFallback(route = NavTab.LIBRARY.route, navController = navController)
                    return@composable
                }
                com.kuneplay.app.ui.library.LibraryScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(navbarHazeModifier),
                    onMediaClick = { mediaId, type, prov ->
                        val providerName = prov ?: registry.activePlugin.value.name
                        navController.navigateSafely(
                            buildDetailsRoute(
                                mediaId = mediaId,
                                provider = providerName,
                                type = type.name
                            )
                        )
                    },
                    onPlayMedia = { mediaId, title, epTitle, season, episode, type, prov, epData ->
                        val providerName = prov ?: registry.activePlugin.value.name
                        val isTv = type == com.kuneplay.app.core.model.MediaType.TV_SERIES || type == com.kuneplay.app.core.model.MediaType.ANIME
                        val streamEpData = if (isTv) {
                            if (!epData.isNullOrBlank() && epData.contains(":")) epData else "$mediaId:${season ?: 1}:${episode ?: 1}"
                        } else {
                            epData ?: mediaId
                        }
                        val s = if (isTv) (season ?: 1) else 0
                        val ep = if (isTv) (episode ?: 1) else 0
                        navController.navigateSafely(
                            buildPlayerRoute(
                                mediaId = mediaId,
                                provider = providerName,
                                type = type.name,
                                episodeData = streamEpData,
                                mediaTitle = title,
                                episodeTitle = if (isTv) epTitle else null,
                                season = s,
                                episode = ep
                            )
                        )
                    },
                    onPlayDownload = { downloadItem ->
                        val epData = downloadItem.episodeId ?: downloadItem.id
                        val typeStr = if (downloadItem.isTvSeries) "TV_SERIES" else "MOVIE"
                        val prov = downloadItem.provider ?: "Offline"
                        val s = if (downloadItem.isTvSeries) (downloadItem.seasonNumber ?: 1) else 0
                        val ep = if (downloadItem.isTvSeries) (downloadItem.episodeNumber ?: 1) else 0
                        navController.navigateSafely(
                            buildPlayerRoute(
                                mediaId = downloadItem.mediaId,
                                provider = prov,
                                type = typeStr,
                                episodeData = epData,
                                mediaTitle = downloadItem.title,
                                episodeTitle = downloadItem.subtitle,
                                season = s,
                                episode = ep
                            )
                        )
                    },
                    onExploreClick = {
                        navController.navigateSafely(NavTab.HOME.route) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            composable(
                route = "${NavTab.LIBRARY.route}?filter={filter}",
                arguments = listOf(
                    navArgument("filter") { type = NavType.StringType; nullable = true; defaultValue = null }
                ),
                enterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                exitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popEnterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popExitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                }
            ) { backStackEntry ->
                if (isGuestMode) {
                    GuestBlockedRouteFallback(route = NavTab.LIBRARY.route, navController = navController)
                    return@composable
                }
                val filterArg = backStackEntry.arguments?.getString("filter")
                val initialFilter = when (filterArg?.lowercase()) {
                    "downloads" -> com.kuneplay.app.ui.library.LibraryFilter.DOWNLOADS
                    "watchlist" -> com.kuneplay.app.ui.library.LibraryFilter.WATCHLIST
                    "history" -> com.kuneplay.app.ui.library.LibraryFilter.HISTORY
                    "favorites" -> com.kuneplay.app.ui.library.LibraryFilter.FAVORITES
                    else -> null
                }
                com.kuneplay.app.ui.library.LibraryScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(navbarHazeModifier),
                    onMediaClick = { mediaId, type, prov ->
                        val providerName = prov ?: registry.activePlugin.value.name
                        navController.navigateSafely(
                            buildDetailsRoute(
                                mediaId = mediaId,
                                provider = providerName,
                                type = type.name
                            )
                        )
                    },
                    onPlayMedia = { mediaId, title, epTitle, season, episode, type, prov, epData ->
                        val providerName = prov ?: registry.activePlugin.value.name
                        val isTv = type == com.kuneplay.app.core.model.MediaType.TV_SERIES || type == com.kuneplay.app.core.model.MediaType.ANIME
                        val streamEpData = if (isTv) {
                            if (!epData.isNullOrBlank() && epData.contains(":")) epData else "$mediaId:${season ?: 1}:${episode ?: 1}"
                        } else {
                            epData ?: mediaId
                        }
                        val s = if (isTv) (season ?: 1) else 0
                        val ep = if (isTv) (episode ?: 1) else 0
                        navController.navigateSafely(
                            buildPlayerRoute(
                                mediaId = mediaId,
                                provider = providerName,
                                type = type.name,
                                episodeData = streamEpData,
                                mediaTitle = title,
                                episodeTitle = if (isTv) epTitle else null,
                                season = s,
                                episode = ep
                            )
                        )
                    },
                    onPlayDownload = { downloadItem ->
                        val epData = downloadItem.episodeId ?: downloadItem.id
                        val typeStr = if (downloadItem.isTvSeries) "TV_SERIES" else "MOVIE"
                        val prov = downloadItem.provider ?: "Offline"
                        val s = if (downloadItem.isTvSeries) (downloadItem.seasonNumber ?: 1) else 0
                        val ep = if (downloadItem.isTvSeries) (downloadItem.episodeNumber ?: 1) else 0
                        navController.navigateSafely(
                            buildPlayerRoute(
                                mediaId = downloadItem.mediaId,
                                provider = prov,
                                type = typeStr,
                                episodeData = epData,
                                mediaTitle = downloadItem.title,
                                episodeTitle = downloadItem.subtitle,
                                season = s,
                                episode = ep
                            )
                        )
                    },
                    onExploreClick = {
                        navController.navigateSafely(NavTab.HOME.route) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    initialFilter = initialFilter
                )
            }

            composable("downloads") {
                if (isGuestMode) {
                    GuestBlockedRouteFallback(route = "downloads", navController = navController)
                    return@composable
                }
                LaunchedEffect(Unit) {
                    navController.navigate("${NavTab.LIBRARY.route}?filter=downloads") {
                        popUpTo("downloads") { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }

            composable(
                route = NavTab.PROFILE.route,
                enterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                exitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popEnterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popExitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                }
            ) {
                if (isGuestMode) {
                    GuestBlockedRouteFallback(route = NavTab.PROFILE.route, navController = navController)
                    return@composable
                }
                com.kuneplay.app.ui.profile.ProfileScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(navbarHazeModifier),
                    onNavigateToPage = { route -> navController.navigateSafely(route) }
                )
            }

            composable(
                route = "settings",
                enterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                exitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popEnterTransition = {
                    EuthopiarNavTransitions.tabEnter(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                },
                popExitTransition = {
                    EuthopiarNavTransitions.tabExit(
                        fromRoute = initialState.destination.route,
                        toRoute = targetState.destination.route,
                        reduceMotion = reduceMotion,
                        isLiquidGlass = isLiquidStyleActive,
                        isRtl = isRtl
                    )
                }
            ) {
                if (isGuestMode) {
                    GuestBlockedRouteFallback(route = "settings", navController = navController)
                    return@composable
                }
                com.kuneplay.app.ui.profile.ProfileScreen(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(navbarHazeModifier),
                    onNavigateToPage = { route -> navController.navigateSafely(route) }
                )
            }

            composable(
                route = "settings/playback",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.PlaybackSettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/appearance",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.AppearanceSettingsPage(
                    onBack = { navController.popBackStack() },
                    onOpenCatalogRegions = { navController.navigateSafely("settings/appearance/catalog_regions") },
                    onOpenTypography = { navController.navigateSafely("settings/appearance/typography") }
                )
            }

            composable(
                route = "settings/appearance/typography",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.TypographySettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/appearance/catalog_regions",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.CatalogRegionsSettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/downloads",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.StorageSettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/notifications",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.NotificationsSettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/assistant",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.AssistantSettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/privacy",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.PrivacySettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/language",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.LanguageSettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/integrations",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.IntegrationsSettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/tv_companion",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.TvCompanionSettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/plugins",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.PluginsSettingsPage(
                    onBack = { navController.popBackStack() },
                    onNavigateToRepo = { repoRoute -> navController.navigateSafely(repoRoute) }
                )
            }

            composable(
                route = "settings/plugins/repo/{encodedRepoUrl}",
                arguments = listOf(
                    androidx.navigation.navArgument("encodedRepoUrl") {
                        type = androidx.navigation.NavType.StringType
                    }
                ),
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) { backStackEntry ->
                val encodedUrl = backStackEntry.arguments?.getString("encodedRepoUrl") ?: ""
                val decodedUrl = try {
                    java.net.URLDecoder.decode(encodedUrl, "UTF-8")
                } catch (_: Exception) {
                    encodedUrl
                }
                com.kuneplay.app.ui.settings.pages.RepoPluginsScreen(
                    repoUrl = decodedUrl,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/storage",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.StorageSettingsPage(
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = "settings/updates",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.UpdateSettingsPage(
                    onBack = { navController.popBackStack() },
                    onNavigateHome = {
                        navController.navigate("home") {
                            popUpTo(navController.graph.startDestinationId) {
                                inclusive = false
                            }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(
                route = "settings/help_feedback",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                    com.kuneplay.app.ui.settings.pages.HelpAndFeedbackSettingsPage(
                        onBack = { navController.popBackStack() },
                        onShowMessage = { snackbarController.show(it) }
                    )
                } else {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                }
            }

            composable(
                route = "settings/about",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                com.kuneplay.app.ui.settings.pages.AboutSettingsPage(
                    onBack = { navController.popBackStack() },
                    onNavigateToUpdates = { navController.navigateSafely("settings/updates") },
                    onNavigateToSupporters = if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                        { navController.navigateSafely("settings/supporters") }
                    } else null,
                    onNavigateToHelpFeedback = if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                        { navController.navigateSafely("settings/help_feedback") }
                    } else null
                )
            }

            composable(
                route = "settings/gifts",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                    com.kuneplay.app.ui.gifts.GiftBoxScreen(
                        onBack = { navController.popBackStack() },
                        onShowMessage = { snackbarController.show(it) },
                        onOpenSupportersWall = { navController.navigateSafely("settings/supporters") }
                    )
                } else {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                }
            }

            composable(
                route = "settings/supporters",
                enterTransition = { EuthopiarNavTransitions.lateralPushEnter(reduceMotion) },
                exitTransition = { EuthopiarNavTransitions.lateralPushExit(reduceMotion) },
                popEnterTransition = { EuthopiarNavTransitions.lateralPopEnter(reduceMotion) },
                popExitTransition = { EuthopiarNavTransitions.lateralPopExit(reduceMotion) }
            ) {
                if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                    com.kuneplay.app.ui.gifts.SupportersWallScreen(
                        onBack = { navController.popBackStack() },
                        onOpenGiftBox = { navController.navigateSafely("settings/gifts") }
                    )
                } else {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                }
            }

            composable(
                route = "recommender",
                enterTransition = {
                    if (reduceMotion) {
                        fadeIn(snap())
                    } else {
                        fadeIn(tween(400, easing = Motion.EaseOutQuint)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(420, easing = Motion.EaseOutQuint))
                    }
                },
                exitTransition = {
                    if (reduceMotion) {
                        fadeOut(snap())
                    } else {
                        fadeOut(tween(220, easing = Motion.EaseOutQuint)) +
                            scaleOut(targetScale = 1.012f, animationSpec = tween(220))
                    }
                },
                popEnterTransition = {
                    if (reduceMotion) {
                        fadeIn(snap())
                    } else {
                        fadeIn(tween(300, easing = Motion.EaseOutQuint))
                    }
                },
                popExitTransition = {
                    if (reduceMotion) {
                        fadeOut(snap())
                    } else {
                        fadeOut(tween(220, easing = Motion.EaseOutQuint)) +
                            scaleOut(targetScale = 0.985f, animationSpec = tween(220))
                    }
                }
            ) {
                if (isGuestMode) {
                    GuestBlockedRouteFallback(route = "recommender", navController = navController)
                    return@composable
                }
                com.kuneplay.app.ui.recommender.RecommenderScreen(
                    onBack = { navController.popBackStack() },
                    onMediaClick = { item: MediaItem ->
                        navController.navigateSafely(
                            buildDetailsRoute(
                                mediaId = item.id,
                                provider = item.provider ?: "tmdb",
                                type = item.type.name,
                                title = item.title,
                                posterUrl = item.posterUrl ?: item.backdropUrl,
                                logoUrl = item.logoUrl
                            )
                        )
                    }
                )
            }
                }

            val isIgnitionActive by com.kuneplay.app.ui.splash.AppLaunchCoordinator.isIgnitionActive.collectAsState()
            val ignitionNavModifier = if (isIgnitionActive && !reduceMotion) {
                Modifier.graphicsLayer {
                    val p = com.kuneplay.app.ui.splash.AppLaunchCoordinator.homeRevealFraction.floatValue
                    alpha = if (p >= 0.999f) 1f else ((p - 0.14f) / 0.72f).coerceIn(0f, 1f)
                }
            } else {
                Modifier
            }

            var showNavbarProfileSwitcher by remember { mutableStateOf(false) }
            var showNavbarProfileManagement by remember { mutableStateOf(false) }

            if (windowDimensions.useSideNavigationRail && !currentRoute.startsWith("player")) {
                FrostedNavigationRail(
                    currentRoute = currentRoute,
                    style = navbarStyle,
                    isCompactHeight = windowDimensions.isCompactHeight,
                    isVisible = navbarVisible.value && !isAnyFullscreenVisible,
                    profileAvatarId = activeProfile.avatarId,
                    profileName = activeProfile.name,
                    onTabSelected = onSelectNavTab,
                    onTabReselected = onReselectNavTab,
                    onProfileLongPress = {
                        if (isGuestMode) {
                            com.kuneplay.app.data.auth.AuthAccessGate.notifySignInRequired(
                                com.kuneplay.app.data.auth.ProtectedAction.EDIT_PROFILE
                            )
                        } else {
                            showNavbarProfileSwitcher = true
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .then(ignitionNavModifier)
                )
            }

            if (!windowDimensions.useSideNavigationRail && !currentRoute.startsWith("player")) {
                FloatingNavbar(
                    currentRoute = currentRoute,
                    style = navbarStyle,
                    onTabSelected = onSelectNavTab,
                    onTabReselected = onReselectNavTab,
                    onProfileLongPress = {
                        if (isGuestMode) {
                            com.kuneplay.app.data.auth.AuthAccessGate.notifySignInRequired(
                                com.kuneplay.app.data.auth.ProtectedAction.EDIT_PROFILE
                            )
                        } else {
                            showNavbarProfileSwitcher = true
                        }
                    },
                    isVisible = navbarVisible.value && !isAnyFullscreenVisible,
                    profileAvatarId = activeProfile.avatarId,
                    profileName = activeProfile.name,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .then(ignitionNavModifier)
                )
            }

            if (showNavbarProfileSwitcher) {
                QuickProfileSwitcherDialog(
                    onDismissRequest = { showNavbarProfileSwitcher = false },
                    onManageProfilesClick = {
                        showNavbarProfileSwitcher = false
                        showNavbarProfileManagement = true
                    },
                    hazeState = overlayHazeState
                )
            }

            if (showNavbarProfileManagement) {
                com.kuneplay.app.ui.profile.ProfileManagementSheet(
                    onDismiss = { showNavbarProfileManagement = false }
                )
            }
                    }

            val snackbarLiftTarget = if (showBottomNav && navbarVisible.value) 1f else 0f
            val snackbarLiftProgress by animateFloatAsState(
                targetValue = snackbarLiftTarget,
                animationSpec = when {
                    reduceMotion -> snap()
                    snackbarLiftTarget > 0.5f -> tween(durationMillis = Motion.DurationEnter, easing = Motion.EaseOutQuint)
                    else -> tween(durationMillis = Motion.DurationExit, easing = Motion.EaseOutQuint)
                },
                label = "snackbarLiftProgress"
            )
            val snackbarExtraLiftPx = with(LocalDensity.current) {
                (navBottomClearanceBase - Dimens.spacing16).coerceAtLeast(0.dp).toPx()
            }

            val activeConnectedTv = connectedTv
            var lastVisibleTv by remember { mutableStateOf<com.kuneplay.app.data.tv.TvDevice?>(null) }
            if (activeConnectedTv != null) {
                lastVisibleTv = activeConnectedTv
            }
            val showTvQuickPill = activeConnectedTv != null &&
                tvConnState == com.kuneplay.app.data.tv.TvConnectionState.CONNECTED &&
                !currentRoute.startsWith("player") &&
                currentRoute != "settings/tv_companion" &&
                dismissedPillForTvId != activeConnectedTv.id

            val isSnackbarVisible = snackbarHostState.currentSnackbarData != null
            val snackbarClearancePxTarget = with(LocalDensity.current) {
                if (isSnackbarVisible) 56.dp.toPx() else 0f
            }
            val snackbarClearancePx by animateFloatAsState(
                targetValue = snackbarClearancePxTarget,
                animationSpec = if (reduceMotion) snap() else tween(Motion.DurationEnter, easing = Motion.EaseOutQuint),
                label = "tvPillSnackbarClearance"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(175f)
                    .padding(end = Dimens.spacing16),
                contentAlignment = Alignment.BottomEnd
            ) {
                AnimatedVisibility(
                    visible = showTvQuickPill,
                    enter = if (reduceMotion) {
                        fadeIn(tween(0))
                    } else {
                        fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                            slideInHorizontally(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) { it / 3 }
                    },
                    exit = if (reduceMotion) {
                        fadeOut(tween(0))
                    } else {
                        fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint)) +
                            slideOutHorizontally(tween(Motion.DurationExit, easing = Motion.EaseOutQuint)) { it / 2 }
                    },
                    modifier = Modifier
                        .padding(bottom = Dimens.spacing12 + navBarBottomInset)
                        .graphicsLayer {
                            translationY = -(snackbarLiftProgress * snackbarExtraLiftPx + snackbarClearancePx)
                        }
                ) {
                    val pillTv = activeConnectedTv ?: lastVisibleTv
                    if (pillTv != null) {
                        TvQuickRemotePill(
                            tvName = pillTv.name,
                            nowPlaying = tvNowPlaying,
                            hazeState = overlayHazeState,
                            isAmoled = isAmoledMode,
                            onOpenRemote = { showGlobalTvRemoteSheet = true },
                            onTogglePlayPause = {
                                tvManager.sendCommandAsync(
                                    com.kuneplay.app.data.tv.TvRemoteCommand(command = "play_pause")
                                )
                            },
                            onDisconnect = {
                                tvManager.disconnect(forgetSaved = false)
                                snackbarController.show(
                                    message = "Disconnected from ${pillTv.name}",
                                    actionLabel = "Reconnect"
                                ) {
                                    coroutineScope.launch {
                                        tvManager.reconnectSavedTv()
                                    }
                                }
                            },
                            onHide = { dismissedPillForTvId = pillTv.id }
                        )
                    }
                }
            }

            if (com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
                pendingEquipPromptGrant?.let { grantToEquip ->
                    com.kuneplay.app.ui.gifts.PostUnboxEquipDialog(
                        grant = grantToEquip,
                        onDismiss = { giftManager.dismissEquipPrompt() },
                        onEquippedFeedback = { msg -> snackbarController.show(msg) }
                    )
                }
            }

            if (showGlobalTvRemoteSheet) {
                com.kuneplay.app.ui.tv.TvCompanionSheet(
                    onDismiss = { showGlobalTvRemoteSheet = false }
                )
            }

            pendingAuthPrompt?.let { action ->
                com.kuneplay.app.ui.auth.GuestSignInPromptDialog(
                    action = action,
                    onSignInClick = {
                        com.kuneplay.app.data.auth.AuthAccessGate.dismissPrompt()
                        coroutineScope.launch {
                            supabaseSyncManager.exitGuestModeToSignIn()
                        }
                    },
                    onDismiss = {
                        com.kuneplay.app.data.auth.AuthAccessGate.dismissPrompt()
                    }
                )
            }

            if (pendingPasswordReset != null) {
                com.kuneplay.app.ui.auth.ResetPasswordDialog(
                    onSuccess = {
                        snackbarController.show("Kata sandi berhasil diperbarui.")
                    },
                    onDismiss = {
                        com.kuneplay.app.data.auth.AuthAccessGate.setPendingPasswordReset(null)
                    }
                )
            }

            SpotlightWalkthroughOverlay(
                coordinator = WalkthroughCoordinator.instance,
                hazeState = overlayHazeState,
                modifier = Modifier.zIndex(190f)
            )

            GlassOverlayHostLayer(
                hostState = glassOverlayHostState,
                hazeState = overlayHazeState,
                modifier = Modifier.zIndex(200f)
            )

            CompositionLocalProvider(LocalHazeMaxSourceZIndex provides 1000f) {
                AppSnackbarHost(
                    hostState = snackbarHostState,
                    bottomPadding = Dimens.spacing16,
                    hazeState = overlayHazeState,
                    modifier = Modifier
                        .zIndex(300f)
                        .graphicsLayer {
                            translationY = -(snackbarLiftProgress * snackbarExtraLiftPx)
                        }
                )
            }
        }
    }
        }
    }
}

@Composable
private fun TvQuickRemotePill(
    tvName: String,
    nowPlaying: com.kuneplay.app.data.tv.TvNowPlayingState?,
    hazeState: dev.chrisbanes.haze.HazeState,
    isAmoled: Boolean,
    onOpenRemote: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onDisconnect: () -> Unit,
    onHide: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 48.dp.toPx() }
    val dragOffsetX = remember { Animatable(0f) }
    val isLiquidGlass = LocalGlassStyle.current == com.kuneplay.app.data.preferences.GlassStyle.LIQUID
    val pillPressState = rememberLiquidPressState()
    val pillPressProgress = animateLiquidPressProgress(pillPressState.isPressed)

    val npTitle = nowPlaying?.title?.takeIf { it.isNotBlank() }
    val epTag = com.kuneplay.app.data.tv.TvCompanionProtocol.formatEpisodeTag(
        nowPlaying?.seasonNumber,
        nowPlaying?.episodeNumber
    )
    val labelText = when {
        npTitle != null && epTag != null -> "$npTitle · $epTag"
        npTitle != null -> npTitle
        else -> tvName
    }

    val pillInteractionModifier = if (isLiquidGlass) {
        Modifier.liquidGlassPressable(
            pressState = pillPressState,
            swellScale = 1.05f,
            role = Role.Button,
            onClickLabel = "Open TV Remote",
            onClick = onOpenRemote
        )
    } else {
        Modifier.pressable(
            scaleDown = 0.97f,
            role = Role.Button,
            onClickLabel = "Open TV Remote",
            onClick = onOpenRemote
        )
    }

    CompositionLocalProvider(LocalHazeMaxSourceZIndex provides 2f) {
        Row(
            modifier = Modifier
                .hazeSource(state = hazeState, zIndex = 2f)
                .height(38.dp)
                .widthIn(max = 232.dp)
                .graphicsLayer {
                    translationX = dragOffsetX.value
                    alpha = (1f - (dragOffsetX.value / (dismissThresholdPx * 2f)).coerceIn(0f, 0.45f))
                }
                .pointerInput(dismissThresholdPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            coroutineScope.launch {
                                if (dragOffsetX.value >= dismissThresholdPx) {
                                    onHide()
                                } else {
                                    dragOffsetX.animateTo(0f, EuthopiarMotionTokens.SpringPress)
                                }
                            }
                        },
                        onDragCancel = {
                            coroutineScope.launch {
                                dragOffsetX.animateTo(0f, EuthopiarMotionTokens.SpringPress)
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (dragOffsetX.value + dragAmount).coerceAtLeast(0f)
                            coroutineScope.launch { dragOffsetX.snapTo(next) }
                        }
                    )
                }
                .glassElevationShadow(cornerRadius = 999.dp, pressProgress = pillPressProgress)
                .euthopiarGlassCard(
                    shape = CircleShape,
                    cornerRadius = 999.dp,
                    hazeState = hazeState,
                    isAmoled = isAmoled,
                    useSpecularBrush = true,
                    useLiveRefraction = false,
                    pressProgress = pillPressProgress,
                    surfaceRole = GlassSurfaceRole.COMPACT_PILL
                )
                .then(pillInteractionModifier)
                .padding(start = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(EuthopiarColors.Success.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(EuthopiarColors.Success)
            )
        }

        Text(
            text = labelText,
            style = AppTypography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp
            ),
            color = androidx.compose.ui.graphics.Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )

        if (npTitle != null && nowPlaying != null) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.12f))
                    .pressable(
                        scaleDown = 0.92f,
                        role = Role.Button,
                        onClickLabel = if (nowPlaying.isPlaying) "Pause TV" else "Resume TV",
                        onClick = onTogglePlayPause
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (nowPlaying.isPlaying) {
                        com.kuneplay.app.ui.icons.LucideIcons.Pause
                    } else {
                        com.kuneplay.app.ui.icons.LucideIcons.Play
                    },
                    contentDescription = if (nowPlaying.isPlaying) "Pause TV" else "Resume TV",
                    tint = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .width(0.5.dp)
                .height(14.dp)
                .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f))
        )

        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .pressable(
                    scaleDown = 0.92f,
                    role = Role.Button,
                    onClickLabel = "Disconnect TV",
                    onClick = onDisconnect
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.LinkOff,
                contentDescription = "Disconnect TV",
                tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(14.dp)
            )
        }
        }
    }
}

internal fun rfc3986Encode(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")

internal fun safeDoubleEncode(value: String): String {
    return rfc3986Encode(rfc3986Encode(value))
}

internal fun safeDecode(value: String): String {
    return try {
        val sanitized = value.replace("+", "%2B")
        URLDecoder.decode(sanitized, "UTF-8")
    } catch (_: Exception) {
        value
    }
}

internal fun buildDetailsRoute(
    mediaId: String,
    provider: String? = null,
    type: String? = null,
    depth: Int = 1,
    title: String? = null,
    posterUrl: String? = null,
    logoUrl: String? = null
): String {
    val safeId = mediaId.trim().ifBlank { "unknown" }
    val encodedId = safeDoubleEncode(safeId)
    val prov = if (provider.isNullOrBlank()) "tmdb" else provider
    val encodedProv = rfc3986Encode(prov)
    val typeStr = type ?: "MOVIE"
    val encodedTitle = title?.let { rfc3986Encode(it) } ?: ""
    val posterQuery = if (!posterUrl.isNullOrBlank()) "&posterUrl=${rfc3986Encode(posterUrl)}" else ""
    val logoQuery = if (!logoUrl.isNullOrBlank()) "&logoUrl=${rfc3986Encode(logoUrl)}" else ""
    return "details/$encodedId?provider=$encodedProv&type=$typeStr&depth=$depth&title=$encodedTitle$posterQuery$logoQuery"
}

internal fun buildPlayerRoute(
    mediaId: String,
    provider: String? = null,
    type: String? = null,
    episodeData: String? = null,
    mediaTitle: String? = null,
    episodeTitle: String? = null,
    season: Int = 0,
    episode: Int = 0
): String {
    val safeId = mediaId.trim().ifBlank { "unknown" }
    val encodedMediaId = safeDoubleEncode(safeId)
    val prov = if (provider.isNullOrBlank()) "tmdb" else provider
    val encodedProv = rfc3986Encode(prov)
    val typeStr = type ?: "MOVIE"
    val encodedEpData = episodeData?.let { rfc3986Encode(it) } ?: ""
    val encodedTitle = mediaTitle?.let { rfc3986Encode(it) } ?: ""
    val encodedEpTitle = episodeTitle?.let { rfc3986Encode(it) } ?: ""
    return "player/$encodedMediaId?provider=$encodedProv&type=$typeStr&episodeData=$encodedEpData&mediaTitle=$encodedTitle&episodeTitle=$encodedEpTitle&season=$season&episode=$episode"
}

@Composable
private fun GuestBlockedRouteFallback(
    route: String,
    navController: androidx.navigation.NavController
) {
    LaunchedEffect(route) {
        com.kuneplay.app.data.auth.AuthAccessGate.notifySignInRequired(
            com.kuneplay.app.data.auth.AuthAccessGate.promptActionForBlockedRoute(route)
        )
        val popped = navController.popBackStack(NavTab.HOME.route, inclusive = false)
        if (!popped) {
            navController.navigate(NavTab.HOME.route) {
                popUpTo(0) { inclusive = true }
                launchSingleTop = true
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    )
}
