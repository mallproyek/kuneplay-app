package com.kuneplay.app.ui.splash

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LaunchDestinationMode { UNKNOWN, HOME, ONBOARDING, PIN_LOCK }

/**
 * Coordinates dynamic early release and visual handoff between HomeScreen catalog readiness
 * and the AppIgnitionSequence.
 */
object AppLaunchCoordinator {
    private val _isHomeDataReady = MutableStateFlow(false)
    val isHomeDataReady: StateFlow<Boolean> = _isHomeDataReady.asStateFlow()

    private val _isIgnitionActive = MutableStateFlow(true)
    val isIgnitionActive: StateFlow<Boolean> = _isIgnitionActive.asStateFlow()

    private val _isHeaderRevealReady = MutableStateFlow(false)
    val isHeaderRevealReady: StateFlow<Boolean> = _isHeaderRevealReady.asStateFlow()

    private val _homeRevealProgress = MutableStateFlow(0f)
    val homeRevealProgress: StateFlow<Float> = _homeRevealProgress.asStateFlow()

    // Snapshot FloatStates read exclusively inside graphicsLayer/draw lambdas for zero recomposition at 120fps
    val homeRevealFraction = mutableFloatStateOf(0f)
    val headerRevealFraction = mutableFloatStateOf(0f)

    private val _destinationMode = MutableStateFlow(LaunchDestinationMode.UNKNOWN)
    val destinationMode: StateFlow<LaunchDestinationMode> = _destinationMode.asStateFlow()

    private val _wordmarkTargetOffset = MutableStateFlow<Offset?>(null)
    val wordmarkTargetOffset: StateFlow<Offset?> = _wordmarkTargetOffset.asStateFlow()

    var hasCompletedInitialLaunch: Boolean = false
        private set

    fun notifyHomeDataReady() {
        _isHomeDataReady.value = true
    }

    fun notifyDestinationMode(mode: LaunchDestinationMode) {
        _destinationMode.value = mode
    }

    fun reportWordmarkTarget(offset: Offset) {
        _wordmarkTargetOffset.value = offset
    }

    fun notifyHeaderRevealReady() {
        _isHeaderRevealReady.value = true
        headerRevealFraction.floatValue = 1f
    }

    fun updateHomeRevealProgress(progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        _homeRevealProgress.value = clamped
        homeRevealFraction.floatValue = clamped
    }

    fun notifyIgnitionFinished() {
        _homeRevealProgress.value = 1f
        homeRevealFraction.floatValue = 1f
        _isHeaderRevealReady.value = true
        headerRevealFraction.floatValue = 1f
        _isIgnitionActive.value = false
        hasCompletedInitialLaunch = true
    }

    fun reset() {
        _isHomeDataReady.value = false
        _isIgnitionActive.value = true
        _isHeaderRevealReady.value = false
        headerRevealFraction.floatValue = 0f
        _homeRevealProgress.value = 0f
        homeRevealFraction.floatValue = 0f
        _destinationMode.value = LaunchDestinationMode.UNKNOWN
        _wordmarkTargetOffset.value = null
        hasCompletedInitialLaunch = false
    }
}
