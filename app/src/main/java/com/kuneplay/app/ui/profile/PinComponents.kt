package com.kuneplay.app.ui.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kuneplay.app.data.profile.UserProfile
import com.kuneplay.app.data.profile.hashPin
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.theme.AppFontFamily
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
import com.kuneplay.app.ui.theme.pressable
import com.kuneplay.app.ui.theme.rememberWindowDimensions
import com.kuneplay.app.ui.theme.tabularNumbers
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

/**
 * Reusable 4-dot PIN indicator with GPU-only `graphicsLayer` horizontal shake (`10.dp`)
 * and per-dot spring pop on digit entry. Honors [LocalReduceMotion].
 */
@Composable
fun PinDots(
    pinLength: Int,
    maxDigits: Int = 4,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val shakeAmplitudePx = with(density) { 10.dp.toPx() }
    val shakeOffset = remember { Animatable(0f) }
    val errorAlphaPulse = remember { Animatable(1f) }

    LaunchedEffect(isError, reduceMotion) {
        if (isError) {
            if (reduceMotion) {
                errorAlphaPulse.animateTo(0.35f, tween(80))
                errorAlphaPulse.animateTo(1f, tween(80))
            } else {
                shakeOffset.snapTo(0f)
                shakeOffset.animateTo(
                    targetValue = 0f,
                    animationSpec = keyframes {
                        durationMillis = 240
                        0f at 0
                        -shakeAmplitudePx at 40
                        shakeAmplitudePx at 80
                        (-shakeAmplitudePx * 0.7f) at 120
                        (shakeAmplitudePx * 0.5f) at 160
                        (-shakeAmplitudePx * 0.25f) at 200
                        0f at 240
                    }
                )
            }
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacing16),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .graphicsLayer {
                translationX = shakeOffset.value
                alpha = errorAlphaPulse.value
            }
    ) {
        repeat(maxDigits) { index ->
            val isFilled = index < pinLength
            val dotScale by animateFloatAsState(
                targetValue = if (isFilled) 1.05f else 1f,
                animationSpec = if (reduceMotion) snap() else EuthopiarMotionTokens.SpringMicro,
                label = "pinDotScale_$index"
            )
            val dotColor = if (isFilled) Color.White else Color.Transparent
            val borderColor = when {
                isError -> EuthopiarColors.DestructiveText
                isFilled -> Color.White
                else -> Color.White.copy(alpha = 0.35f)
            }

            Box(
                modifier = Modifier
                    .size(Dimens.spacing16)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(EuthopiarGlassTokens.HairlineWidth, borderColor, CircleShape)
            )
        }
    }
}

/**
 * Glass numeric keypad with tabular 22sp regular numerals and GPU spring press physics.
 */
@Composable
fun PinKeypad(
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = Dimens.spacing64
) {
    val haptic = LocalHapticFeedback.current
    val resolvedButtonSize = buttonSize.coerceAtLeast(Dimens.minTouchTarget)
    val keypadRows = remember {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "DEL")
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(if (resolvedButtonSize < 60.dp) Dimens.spacing8 else Dimens.spacing12),
        modifier = modifier.fillMaxWidth()
    ) {
        keypadRows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                row.forEach { digit ->
                    when (digit) {
                        "" -> {
                            Box(modifier = Modifier.size(resolvedButtonSize))
                        }
                        "DEL" -> {
                            KeypadButton(
                                buttonSize = resolvedButtonSize,
                                onClickLabel = "Backspace",
                                onClick = {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Exception) {}
                                    onBackspaceClick()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                    contentDescription = "Backspace",
                                    tint = EuthopiarColors.TextWhite72,
                                    modifier = Modifier.size(if (resolvedButtonSize < 60.dp) Dimens.iconM else Dimens.iconL)
                                )
                            }
                        }
                        else -> {
                            KeypadButton(
                                buttonSize = resolvedButtonSize,
                                onClickLabel = "Digit $digit",
                                onClick = {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Exception) {}
                                    onDigitClick(digit)
                                }
                            ) {
                                Text(
                                    text = digit,
                                    style = TextStyle(
                                        fontFamily = AppFontFamily,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = if (resolvedButtonSize < 60.dp) 19.sp else 22.sp,
                                        color = Color.White
                                    ).tabularNumbers()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    onClick: () -> Unit,
    onClickLabel: String? = null,
    buttonSize: Dp = Dimens.spacing64,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val currentFill = if (isPressed) ProfileGlassTokens.GlassFillPressed else ProfileGlassTokens.GlassFill

    Box(
        modifier = Modifier
            .size(buttonSize)
            .pressable(
                scaleDown = EuthopiarMotionTokens.PressScaleCompact,
                interactionSource = interactionSource,
                role = Role.Button,
                onClickLabel = onClickLabel,
                debounceIntervalMs = 0L,
                onClick = onClick
            )
            .clip(CircleShape)
            .background(currentFill)
            .border(ProfileGlassTokens.HairlineWidthDp, ProfileGlassTokens.HairlineBorder, CircleShape)
            .tvFocusable(shape = CircleShape),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/**
 * PIN Challenge Dialog shown when switching into a locked profile.
 * Supports compact landscape 2-column layout, Haze blur fallback, and [LocalReduceMotion].
 */
@Composable
fun PinChallengeDialog(
    profile: UserProfile,
    onDismissRequest: () -> Unit,
    onSuccess: () -> Unit,
    hazeState: HazeState? = null
) {
    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current

    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val dialogAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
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
                    profile.pin == updated
                } else {
                    false
                }

                if (isValid) {
                    try {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    } catch (_: Exception) {}
                    animateDismiss { onSuccess() }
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

    Dialog(
        onDismissRequest = { animateDismiss(onDismissRequest) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyWindowBlurEffect(dismissing = isClosing)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { animateDismiss(onDismissRequest) }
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
                    .padding(if (windowDims.isCompactHeight) Dimens.spacing16 else Dimens.spacing24)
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
                            ProfileGlassPill(
                                text = "Cancel",
                                onClick = { animateDismiss(onDismissRequest) },
                                visualHeight = 36.dp,
                                fontSize = 12
                            )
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
                        horizontalAlignment = Alignment.CenterHorizontally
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
                            text = "Enter 4-digit PIN to switch in",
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

private enum class SetupPinStep {
    ENTER_NEW,
    CONFIRM_NEW
}

/**
 * 2-Step PIN Creator Dialog: Enter PIN -> Confirm PIN -> Verified.
 * Supports compact landscape 2-column layout, Haze blur fallback, and [LocalReduceMotion].
 */
@Composable
fun PinCreatorDialog(
    onDismissRequest: () -> Unit,
    onPinConfirmed: (String) -> Unit,
    hazeState: HazeState? = null
) {
    var step by remember { mutableStateOf(SetupPinStep.ENTER_NEW) }
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current

    val currentEntered = if (step == SetupPinStep.ENTER_NEW) firstPin else confirmPin

    val reduceMotion = LocalReduceMotion.current
    val coroutineScope = rememberCoroutineScope()
    val dialogAnim = remember { Animatable(if (reduceMotion) 1f else 0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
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
        if (currentEntered.length < 4) {
            val updated = currentEntered + digit
            if (step == SetupPinStep.ENTER_NEW) {
                firstPin = updated
                if (updated.length == 4) {
                    step = SetupPinStep.CONFIRM_NEW
                }
            } else {
                confirmPin = updated
                if (updated.length == 4) {
                    if (updated == firstPin) {
                        try {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } catch (_: Exception) {}
                        animateDismiss { onPinConfirmed(updated) }
                    } else {
                        isError = true
                        errorMessage = "PINs do not match. Try again."
                        firstPin = ""
                        confirmPin = ""
                        step = SetupPinStep.ENTER_NEW
                        try {
                            haptic.performHapticFeedback(HapticFeedbackType.Reject)
                        } catch (_: Exception) {
                            try { haptic.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
                        }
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
        if (step == SetupPinStep.ENTER_NEW) {
            if (firstPin.isNotEmpty()) {
                firstPin = firstPin.dropLast(1)
            }
        } else {
            if (confirmPin.isNotEmpty()) {
                confirmPin = confirmPin.dropLast(1)
            } else {
                step = SetupPinStep.ENTER_NEW
            }
        }
    }

    val animVal = dialogAnim.value
    val scrimAlpha = if (reduceMotion) EuthopiarGlassTokens.ScrimAlpha else (EuthopiarGlassTokens.ScrimAlpha * animVal).coerceIn(0f, EuthopiarGlassTokens.ScrimAlpha)
    val cardScale = if (reduceMotion) 1f else EuthopiarMotionTokens.DialogInitialScale + (1f - EuthopiarMotionTokens.DialogInitialScale) * animVal
    val cardTranslationY = if (reduceMotion) 0f else (1f - animVal) * 24f

    Dialog(
        onDismissRequest = { animateDismiss(onDismissRequest) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyWindowBlurEffect(dismissing = isClosing)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { animateDismiss(onDismissRequest) }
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
                    .padding(if (windowDims.isCompactHeight) Dimens.spacing16 else Dimens.spacing24)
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
                            AnimatedContent(
                                targetState = step,
                                transitionSpec = {
                                    if (reduceMotion) EnterTransition.None.togetherWith(ExitTransition.None)
                                    else fadeIn(tween(Motion.DurationEnter)).togetherWith(fadeOut(tween(Motion.DurationExit)))
                                },
                                label = "PinSetupStepAnimCompact"
                            ) { currentStep ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = if (currentStep == SetupPinStep.ENTER_NEW) "Set 4-Digit PIN" else "Confirm PIN",
                                        style = AppGlassTypography.sheetTitle,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(Dimens.spacing4))
                                    Text(
                                        text = if (currentStep == SetupPinStep.ENTER_NEW) {
                                            "Create a PIN to protect this profile"
                                        } else {
                                            "Re-enter the 4-digit PIN to confirm"
                                        },
                                        style = AppGlassTypography.sheetSubtitle,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(Dimens.spacing16))
                            PinDots(
                                pinLength = currentEntered.length,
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
                            Spacer(modifier = Modifier.height(Dimens.spacing16))
                            ProfileGlassPill(
                                text = "Cancel",
                                onClick = { animateDismiss(onDismissRequest) },
                                visualHeight = 36.dp,
                                fontSize = 12
                            )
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
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        AnimatedContent(
                            targetState = step,
                            transitionSpec = {
                                if (reduceMotion) EnterTransition.None.togetherWith(ExitTransition.None)
                                else fadeIn(tween(Motion.DurationEnter)).togetherWith(fadeOut(tween(Motion.DurationExit)))
                            },
                            label = "PinSetupStepAnim"
                        ) { currentStep ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (currentStep == SetupPinStep.ENTER_NEW) "Set 4-Digit PIN" else "Confirm PIN",
                                    style = AppGlassTypography.sheetTitle,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(Dimens.spacing4))
                                Text(
                                    text = if (currentStep == SetupPinStep.ENTER_NEW) {
                                        "Create a PIN to protect this profile"
                                    } else {
                                        "Re-enter the 4-digit PIN to confirm"
                                    },
                                    style = AppGlassTypography.sheetSubtitle,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(Dimens.spacing20))

                        PinDots(
                            pinLength = currentEntered.length,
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
