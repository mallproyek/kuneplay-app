package com.kuneplay.app.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.data.profile.UserProfile
import com.kuneplay.app.data.profile.hashPin
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.ApplyWindowBlurEffect
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeDialog
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * Profile Unlock PIN Dialog using canonical frosted glass & GPU motion tokens.
 * Supports inline hosting so cold-start ignition never gets occluded by a separate OS Dialog window.
 */
@Composable
fun DetroitProfileUnlockDialog(
    profile: UserProfile,
    onDismissRequest: () -> Unit,
    onUnlocked: () -> Unit,
    onSwitchProfileClick: (() -> Unit)? = null,
    hazeState: HazeState? = null,
    inlineHost: Boolean = false,
    revealReady: Boolean = true,
) {
    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current

    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val dialogAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(revealReady, reduceMotion) {
        if (!revealReady) {
            if (reduceMotion) dialogAnim.snapTo(1f)
            return@LaunchedEffect
        }
        if (!reduceMotion) {
            dialogAnim.animateTo(
                targetValue = 1f,
                animationSpec = EuthopiarMotionTokens.SpringDialogScale
            )
        } else {
            dialogAnim.snapTo(1f)
        }
    }

    fun animateDismiss(action: () -> Unit) {
        if (isClosing) return
        isClosing = true
        coroutineScope.launch {
            if (!reduceMotion) {
                dialogAnim.animateTo(0f, tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
            }
            action()
        }
    }

    fun onDigitPress(digit: String) {
        if (isError) {
            isError = false
            errorMessage = null
        }
        if (enteredPin.length < 4) {
            val updated = enteredPin + digit
            enteredPin = updated
            if (updated.length == 4) {
                val isValid = if (!profile.pinHash.isNullOrBlank()) {
                    hashPin(updated) == profile.pinHash
                } else if (!profile.pin.isNullOrBlank()) {
                    updated == profile.pin
                } else {
                    false
                }
                if (isValid) {
                    try {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    } catch (_: Exception) {}
                    animateDismiss { onUnlocked() }
                } else {
                    isError = true
                    errorMessage = "Wrong PIN. Try again."
                    enteredPin = ""
                    try {
                        haptic.performHapticFeedback(HapticFeedbackType.Reject)
                    } catch (_: Exception) {
                        try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                    }
                }
            }
        }
    }

    fun onBackspacePress() {
        if (isError) {
            isError = false
            errorMessage = null
        }
        if (enteredPin.isNotEmpty()) {
            enteredPin = enteredPin.dropLast(1)
        }
    }

    val animVal = dialogAnim.value
    val scrimAlpha = if (reduceMotion) EuthopiarGlassTokens.ScrimAlpha else (EuthopiarGlassTokens.ScrimAlpha * animVal).coerceIn(0f, EuthopiarGlassTokens.ScrimAlpha)
    val cardScale = if (reduceMotion) 1f else EuthopiarMotionTokens.DialogInitialScale + (1f - EuthopiarMotionTokens.DialogInitialScale) * animVal
    val cardTranslationY = if (reduceMotion) 0f else (1f - animVal) * 24f

    val content: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (inlineHost) Color.Transparent else Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!inlineHost) animateDismiss(onDismissRequest) }
                ),
            contentAlignment = Alignment.Center
        ) {
            val windowDims = rememberWindowDimensions()
            Box(
                modifier = Modifier
                    .adaptiveHorizontalSafePadding(baseStart = Dimens.spacing16, baseEnd = Dimens.spacing16, includeRailClearance = false)
                    .widthIn(max = if (windowDims.isCompactHeight) 560.dp else Dimens.maxDialogWidth)
                    .fillMaxWidth()
                    .heightIn(max = windowDims.dialogMaxHeight())
                    .graphicsLayer {
                        alpha = animVal.coerceIn(0f, 1f)
                        scaleX = cardScale
                        scaleY = cardScale
                        translationY = cardTranslationY
                    }
                    .euthopiarGlassCard(
                        shape = ShapeDialog,
                        hazeState = hazeState
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(if (windowDims.isCompactHeight) Dimens.spacing16 else Dimens.spacing24),
            ) {
                if (windowDims.isCompactHeight) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing20)
                    ) {
                        Column(
                            modifier = Modifier.weight(0.95f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AvatarWithThinRing(
                                avatarId = profile.avatarId,
                                avatarSize = Dimens.spacing48,
                                ringGap = Dimens.spacing4,
                                ringBorderWidth = EuthopiarGlassTokens.HairlineWidth,
                                ringColor = Color.White.copy(alpha = 0.20f)
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing8))
                            Text(
                                text = profile.name,
                                style = AppGlassTypography.sheetTitle,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing4))
                            Text(
                                text = "Enter 4-digit PIN",
                                style = AppGlassTypography.sheetSubtitle,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(Dimens.spacing12))
                            PinDots(
                                pinLength = enteredPin.length,
                                isError = isError
                            )
                            if (errorMessage != null) {
                                Spacer(modifier = Modifier.height(Dimens.spacing8))
                                Text(
                                    text = errorMessage ?: "",
                                    style = AppGlassTypography.caption.copy(color = EuthopiarColors.DestructiveText),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(Dimens.spacing12))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(Dimens.spacing8),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (onSwitchProfileClick != null) {
                                    ProfileGlassPill(
                                        text = "Switch Profile",
                                        onClick = onSwitchProfileClick,
                                        visualHeight = 36.dp,
                                        fontSize = 12
                                    )
                                }
                                ProfileGlassPill(
                                    text = "Cancel",
                                    onClick = { animateDismiss(onDismissRequest) },
                                    visualHeight = 36.dp,
                                    fontSize = 12
                                )
                            }
                        }

                        PinKeypad(
                            onDigitClick = ::onDigitPress,
                            onBackspaceClick = ::onBackspacePress,
                            buttonSize = Dimens.spacing48,
                            modifier = Modifier.weight(1.05f)
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AvatarWithThinRing(
                            avatarId = profile.avatarId,
                            avatarSize = Dimens.spacing64,
                            ringGap = Dimens.spacing4,
                            ringBorderWidth = EuthopiarGlassTokens.HairlineWidth,
                            ringColor = Color.White.copy(alpha = 0.20f)
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing12))

                        Text(
                            text = profile.name,
                            style = AppGlassTypography.sheetTitle,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing4))

                        Text(
                            text = "Enter 4-digit PIN to access",
                            style = AppGlassTypography.sheetSubtitle,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing20))

                        PinDots(
                            pinLength = enteredPin.length,
                            isError = isError
                        )

                        if (errorMessage != null) {
                            Spacer(modifier = Modifier.height(Dimens.spacing8))
                            Text(
                                text = errorMessage ?: "",
                                style = AppGlassTypography.caption.copy(color = EuthopiarColors.DestructiveText),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing24))

                        PinKeypad(
                            onDigitClick = ::onDigitPress,
                            onBackspaceClick = ::onBackspacePress,
                            buttonSize = Dimens.spacing64
                        )

                        Spacer(modifier = Modifier.height(Dimens.spacing16))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Dimens.spacing12),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (onSwitchProfileClick != null) {
                                ProfileGlassPill(
                                    text = "Switch Profile",
                                    onClick = onSwitchProfileClick,
                                    visualHeight = Dimens.spacing40,
                                    fontSize = 13
                                )
                            }
                            ProfileGlassPill(
                                text = "Cancel",
                                onClick = { animateDismiss(onDismissRequest) },
                                visualHeight = Dimens.spacing40,
                                fontSize = 13
                            )
                        }
                    }
                }
            }
        }
    }

    if (inlineHost) {
        BackHandler(enabled = revealReady && !isClosing) {
            animateDismiss(onDismissRequest)
        }
        content()
    } else {
        Dialog(
            onDismissRequest = { animateDismiss(onDismissRequest) },
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
            ),
        ) {
            ApplyWindowBlurEffect(dismissing = isClosing)
            content()
        }
    }
}
