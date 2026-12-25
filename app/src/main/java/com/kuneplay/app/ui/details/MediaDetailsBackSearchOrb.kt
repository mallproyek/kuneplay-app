package com.kuneplay.app.ui.details

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.R
import com.kuneplay.app.ui.icons.LucideIcons
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppSmallFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.TextPrimary
import com.kuneplay.app.ui.theme.adaptiveGlassSurface
import com.kuneplay.app.ui.components.tvFocusable
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.tanh

/**
 * Top-right Back orb that morphs into a compact 4x Search pill (40dp -> 160dp) on press-and-hold.
 * Reuses Euthopiar's existing adaptiveGlassSurface tokens and drives shape fluidity purely through
 * Viscous Pour dual-spring physics (velocity-coupled height breathing + anchored icon handoff).
 */
@Composable
fun MediaDetailsBackSearchOrb(
    onBack: () -> Unit,
    onSearchSubmit: (String) -> Unit,
    onExpandedChanged: (Boolean) -> Unit = {},
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = true,
    scrollDockFraction: Float? = null,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnSearchSubmit by rememberUpdatedState(onSearchSubmit)
    val currentOnExpandedChanged by rememberUpdatedState(onExpandedChanged)

    var isExpanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val expandProgress = remember { Animatable(0f) }
    val pressProgress = remember { Animatable(0f) }
    val holdRatio = remember { Animatable(0f) }

    fun setExpanded(expanded: Boolean) {
        if (isExpanded == expanded) return
        isExpanded = expanded
        currentOnExpandedChanged(expanded)
        if (!expanded) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
        scope.launch {
            if (reduceMotion) {
                expandProgress.snapTo(if (expanded) 1f else 0f)
            } else {
                val spec = if (expanded) {
                    spring<Float>(dampingRatio = 0.62f, stiffness = 240f)
                } else {
                    spring<Float>(dampingRatio = 0.90f, stiffness = 280f)
                }
                expandProgress.animateTo(if (expanded) 1f else 0f, animationSpec = spec)
            }
            if (!expanded && !isExpanded) {
                query = ""
            }
        }
    }

    BackHandler(enabled = isExpanded) {
        setExpanded(false)
    }

    LaunchedEffect(isExpanded) {
        if (isExpanded) {
            snapshotFlow { expandProgress.value > 0.85f }.first { it }
            runCatching { focusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val backLabel = stringResource(R.string.onboarding_back)
    val searchHint = stringResource(R.string.details_quick_search_hint)
    val closeSearchLabel = stringResource(R.string.details_quick_search_close_desc)

    Box(
        modifier = modifier
            .sizeIn(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .semantics {
                if (!isExpanded) {
                    role = Role.Button
                    contentDescription = backLabel
                }
            },
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .layout { measurable, constraints ->
                    // Read progress & velocity strictly in layout phase to avoid per-frame recomposition
                    val p = expandProgress.value
                    val signedVel = tanh((expandProgress.velocity / 3.2f).toDouble()).toFloat()
                    val rawDelta = 120f * p
                    val smoothDelta = when {
                        rawDelta < 0f -> -7.5f * tanh((-rawDelta / 7.5f).toDouble()).toFloat()
                        rawDelta > 120f -> 120f + 12f * tanh(((rawDelta - 120f) / 12f).toDouble()).toFloat()
                        else -> rawDelta
                    }
                    val squashBoost = when {
                        smoothDelta < 0f -> -smoothDelta * 0.28f
                        smoothDelta > 120f -> -(smoothDelta - 120f) * 0.14f
                        else -> 0f
                    }
                    val wPx = (40f + smoothDelta).dp.roundToPx().coerceIn(constraints.minWidth, constraints.maxWidth)
                    val hPx = (40f - signedVel * 2.2f + squashBoost)
                        .coerceIn(36.8f, 43.2f)
                        .dp
                        .roundToPx()
                        .coerceIn(constraints.minHeight, constraints.maxHeight)
                    val placeable = measurable.measure(Constraints.fixed(wPx, hPx))
                    layout(wPx, hPx) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .graphicsLayer {
                    transformOrigin = TransformOrigin(1f, 0.5f)
                    val press = pressProgress.value
                    val hold = holdRatio.value
                    val signedVel = tanh((expandProgress.velocity / 3.2f).toDouble()).toFloat()
                    val pressScale = 1f - 0.08f * press
                    val elasticX = 1f + signedVel * 0.022f
                    val elasticY = 1f - signedVel * 0.022f
                    scaleX = pressScale * elasticX
                    scaleY = pressScale * elasticY
                    translationX = (-2.8f * hold).dp.toPx()
                }
                .adaptiveGlassSurface(
                    shape = ShapeFull,
                    cornerRadius = 20.dp,
                    hazeState = hazeState,
                    pressProgress = (pressProgress.value + holdRatio.value * 0.35f).coerceIn(0f, 1f),
                    appleHazeMaterial = if (isOverArtwork) {
                        EuthopiarGlassTokens.AppleHazeMaterial.THIN
                    } else {
                        EuthopiarGlassTokens.AppleHazeMaterial.REGULAR
                    },
                    isAmoled = isAmoled,
                    customFillColor = scrollDockFraction?.let { frac ->
                        lerp(
                            EuthopiarGlassTokens.appleDarkFillColor(EuthopiarGlassTokens.AppleHazeMaterial.THIN, isAmoled),
                            EuthopiarGlassTokens.appleDarkFillColor(EuthopiarGlassTokens.AppleHazeMaterial.REGULAR, isAmoled),
                            frac.coerceIn(0f, 1f)
                        )
                    }
                )
                .then(
                    if (!isExpanded) {
                        Modifier.pointerInput(reduceMotion) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var holdTriggered = false
                                val pressJob = scope.launch {
                                    if (reduceMotion) pressProgress.snapTo(1f)
                                    else pressProgress.animateTo(1f, EuthopiarMotionTokens.SpringPress)
                                }
                                val holdJob = scope.launch {
                                    if (!reduceMotion) {
                                        holdRatio.animateTo(1f, tween(320))
                                    } else {
                                        delay(320)
                                        holdRatio.snapTo(1f)
                                    }
                                    holdTriggered = true
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    } catch (_: Throwable) {}
                                    setExpanded(true)
                                }
                                val up = waitForUpOrCancellation()
                                holdJob.cancel()
                                pressJob.cancel()
                                scope.launch {
                                    if (reduceMotion) {
                                        pressProgress.snapTo(0f)
                                        holdRatio.snapTo(0f)
                                    } else {
                                        launch { pressProgress.animateTo(0f, EuthopiarMotionTokens.SpringPress) }
                                        launch { holdRatio.animateTo(0f, tween(160)) }
                                    }
                                }
                                if (!holdTriggered && up != null) {
                                    try {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    } catch (_: Throwable) {}
                                    currentOnBack()
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .tvFocusable(shape = ShapeFull),
            contentAlignment = Alignment.CenterEnd
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(if (isExpanded) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = expandProgress.value
                        val hold = holdRatio.value
                        val backOut = (p / 0.34f).coerceIn(0f, 1f)
                        alpha = 1f - backOut
                        translationX = (-6f * backOut - 2f * hold).dp.toPx()
                        val iconScale = 1f - 0.24f * backOut
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = backLabel,
                    tint = Color.White.copy(alpha = 0.96f),
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .padding(start = 11.dp, end = 6.dp)
                    .then(if (!isExpanded) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        val p = expandProgress.value
                        val searchIn = if (isExpanded) {
                            ((p - 0.24f) / 0.52f).coerceIn(0f, 1f)
                        } else {
                            // Tuck search text & close icon away cleanly before pill narrows past ~105dp
                            ((p - 0.42f) / 0.40f).coerceIn(0f, 1f)
                        }
                        alpha = searchIn
                        translationX = (7f * (1f - searchIn)).dp.toPx()
                        val contentScale = 0.90f + 0.10f * searchIn
                        scaleX = contentScale
                        scaleY = contentScale
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier.size(14.dp)
                )

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = searchHint,
                            style = TextStyle(
                                fontFamily = AppSmallFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.2.sp,
                                color = Color.White.copy(alpha = 0.48f)
                            ),
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        enabled = isExpanded,
                        singleLine = true,
                        cursorBrush = SolidColor(Color.White),
                        textStyle = TextStyle(
                            fontFamily = AppSmallFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.15.sp,
                            color = Color.White.copy(alpha = 0.96f)
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                val clean = query.trim()
                                if (clean.isNotEmpty()) {
                                    setExpanded(false)
                                    currentOnSearchSubmit(clean)
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(
                            enabled = isExpanded,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClickLabel = closeSearchLabel,
                            onClick = { setExpanded(false) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = closeSearchLabel,
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }
}

/**
 * Top-left ambient trailer mute orb sharing the exact glass tokens, 40dp footprint,
 * and subtle spring press feel of [MediaDetailsBackSearchOrb].
 */
@Composable
fun LiquidMuteOrb(
    isMuted: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    isOverArtwork: Boolean = true,
    scrollDockFraction: Float? = null
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pressProgress = remember { Animatable(0f) }
    val currentOnToggle by rememberUpdatedState(onToggle)

    val muteLabel = stringResource(
        if (isMuted) R.string.details_unmute_trailer_desc else R.string.details_mute_trailer_desc
    )
    val pressScale by animateFloatAsState(
        targetValue = 1f - 0.085f * pressProgress.value,
        animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.58f, stiffness = 360f),
        label = "muteOrbScale"
    )

    Box(
        modifier = modifier
            .sizeIn(minWidth = Dimens.minTouchTarget, minHeight = Dimens.minTouchTarget)
            .semantics {
                role = Role.Button
                contentDescription = muteLabel
            }
            .pointerInput(reduceMotion) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val downJob = scope.launch {
                        if (reduceMotion) pressProgress.snapTo(1f)
                        else pressProgress.animateTo(1f, EuthopiarMotionTokens.SpringPress)
                    }
                    val up = waitForUpOrCancellation()
                    downJob.cancel()
                    scope.launch {
                        if (reduceMotion) pressProgress.snapTo(0f)
                        else pressProgress.animateTo(0f, EuthopiarMotionTokens.SpringPress)
                    }
                    if (up != null) {
                        try {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } catch (_: Throwable) {}
                        currentOnToggle()
                    }
                }
            }
            .tvFocusable(shape = ShapeFull),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .adaptiveGlassSurface(
                    shape = ShapeFull,
                    cornerRadius = 20.dp,
                    hazeState = hazeState,
                    pressProgress = pressProgress.value,
                    appleHazeMaterial = if (isOverArtwork) {
                        EuthopiarGlassTokens.AppleHazeMaterial.THIN
                    } else {
                        EuthopiarGlassTokens.AppleHazeMaterial.REGULAR
                    },
                    isAmoled = isAmoled,
                    customFillColor = scrollDockFraction?.let { frac ->
                        lerp(
                            EuthopiarGlassTokens.appleDarkFillColor(EuthopiarGlassTokens.AppleHazeMaterial.THIN, isAmoled),
                            EuthopiarGlassTokens.appleDarkFillColor(EuthopiarGlassTokens.AppleHazeMaterial.REGULAR, isAmoled),
                            frac.coerceIn(0f, 1f)
                        )
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isMuted,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(snap()) togetherWith fadeOut(snap())
                    } else {
                        (fadeIn(tween(Motion.DurationFast)) + scaleIn(tween(Motion.DurationFast), initialScale = 0.78f))
                            .togetherWith(fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 0.78f))
                    }
                },
                label = "muteIconSwap"
            ) { muted ->
                Icon(
                    imageVector = if (muted) LucideIcons.VolumeMute else LucideIcons.VolumeUp,
                    contentDescription = muteLabel,
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
