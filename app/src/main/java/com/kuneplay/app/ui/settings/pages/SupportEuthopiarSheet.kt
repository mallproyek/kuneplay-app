package com.kuneplay.app.ui.settings.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kuneplay.app.R
import com.kuneplay.app.data.common.DonationConfig
import com.kuneplay.app.data.sync.supabase.SupabaseSyncManager
import com.kuneplay.app.ui.components.LocalSnackbarController
import com.kuneplay.app.ui.gifts.SupportProviderChooserDialog
import com.kuneplay.app.ui.components.tvFocusable
import com.kuneplay.app.ui.settings.components.SettingsTokens
import com.kuneplay.app.ui.settings.components.settingsPressable
import androidx.compose.foundation.layout.widthIn
import com.kuneplay.app.ui.theme.Accent
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.AppGlassTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.ShapeL
import com.kuneplay.app.ui.theme.adaptiveHorizontalSafePadding
import com.kuneplay.app.ui.theme.euthopiarGlassCard
import com.kuneplay.app.ui.theme.isLowEndHardware
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Settings "Support Euthopiar" Bottom Sheet.
 *
 * Implements fluid SeasonSheet-style drag-to-dismiss gesture physics:
 * - Direct drag on drag handle and header
 * - Nested scroll integration with content so dragging down from the top seamlessly drags the sheet down
 * - Velocity-aware flick to dismiss
 * - Dynamic scrim opacity responsive to drag offset
 * - Calibrated Emil Kowalski spring entrance and 160ms decelerating exit
 * - Tactile 0.96f button presses with Confirm haptic feedback
 */
@Composable
fun SupportEuthopiarSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null
) {
    if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    val haptic = LocalHapticFeedback.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }
    val snackbarController = LocalSnackbarController.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val syncManager = remember(context) { SupabaseSyncManager.getInstance(context) }
    val session by syncManager.sessionFlow.collectAsState()
    var showSupportChooser by remember { mutableStateOf(false) }

    val sheetProgress = remember { Animatable(0f) }
    val settleAnim = remember { Animatable(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    var sheetHeightPx by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            sheetProgress.snapTo(1f)
        } else {
            sheetProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = 380f
                )
            )
        }
        delay(80L)
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    val dismissWithAnim: (Float) -> Unit = { velocity ->
        if (!isDismissing) {
            isDismissing = true
            coroutineScope.launch {
                if (reduceMotion) {
                    onDismiss()
                } else {
                    sheetProgress.animateTo(
                        targetValue = 0f,
                        initialVelocity = if (velocity > 0f) -velocity / 1000f else 0f,
                        animationSpec = spring(
                            dampingRatio = 0.85f,
                            stiffness = 450f
                        )
                    )
                    onDismiss()
                }
            }
        }
    }

    BackHandler { dismissWithAnim(0f) }

    val animValue = sheetProgress.value
    val maxSheetHeight = (configuration.screenHeightDp * 0.90f).dp
    val sheetShape = RoundedCornerShape(topStart = EuthopiarGlassTokens.RadiusSheet, topEnd = EuthopiarGlassTokens.RadiusSheet)
    val sheetFill = EuthopiarGlassTokens.cardFill(isAmoled)
    val fallbackColor = EuthopiarGlassTokens.fallbackFill(isAmoled)

    // Dynamic scrim fade proportional to drag offset
    val scrimDragFactor = if (sheetHeightPx > 0f) (1f - (dragOffsetY / sheetHeightPx)).coerceIn(0f, 1f) else 1f
    val scrimAlpha = if (reduceMotion) EuthopiarGlassTokens.ScrimAlpha else (EuthopiarGlassTokens.ScrimAlpha * animValue * scrimDragFactor).coerceIn(0f, EuthopiarGlassTokens.ScrimAlpha)

    // Content rise animation matching SeasonSheet
    val contentAlpha = if (reduceMotion) 1f else animValue
    val contentOffsetY = if (reduceMotion) 0f else (1f - animValue) * with(density) { 8.dp.toPx() }

    val openDonationLink = {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        showSupportChooser = true
    }

    val copyDonationLink = {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("Buy Me a Coffee Link", DonationConfig.BUY_ME_A_COFFEE_URL)
            clipboard.setPrimaryClip(clip)
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            snackbarController.show("Link copied to clipboard")
        } catch (_: Exception) {}
    }

    // Direct draggable state for drag handle & header
    val sheetDraggableState = rememberDraggableState { delta ->
        if (delta > 0 || dragOffsetY > 0) {
            dragOffsetY = (dragOffsetY + delta).coerceAtLeast(0f)
        }
    }

    val onDragEnd = { velocity: Float ->
        if (dragOffsetY > 120f || velocity > 600f) {
            dismissWithAnim(velocity)
        } else {
            coroutineScope.launch {
                settleAnim.snapTo(dragOffsetY)
                settleAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMedium
                    )
                ) {
                    dragOffsetY = value
                }
            }
        }
    }

    // Seamless NestedScrollConnection to allow pulling down the sheet from the scrollable body
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < 0 && dragOffsetY > 0f) {
                    val consumed = delta.coerceAtLeast(-dragOffsetY)
                    dragOffsetY += consumed
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val delta = available.y
                if (delta > 0 && available.y > 0 && scrollState.value == 0) {
                    dragOffsetY += delta
                    return Offset(0f, delta)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (dragOffsetY > 120f || available.y > 600f) {
                    dismissWithAnim(available.y)
                    return available
                } else if (dragOffsetY > 0f) {
                    coroutineScope.launch {
                        settleAnim.snapTo(dragOffsetY)
                        settleAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) {
                            dragOffsetY = value
                        }
                    }
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val uiBlurEnabled = LocalUiBlurEnabled.current
    val fallbackSlideDistancePx = with(density) { maxSheetHeight.toPx() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(100f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { dismissWithAnim(0f) }
            )
    ) {
        // Scrim with dynamic opacity
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrimAlpha))
        )

        // Bottom Sheet Container with SeasonSheet physics
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .adaptiveHorizontalSafePadding(includeRailClearance = false)
                .widthIn(max = Dimens.maxSheetWidth)
                .fillMaxWidth()
                .heightIn(max = maxSheetHeight)
                .onGloballyPositioned { coordinates ->
                    sheetHeightPx = coordinates.size.height.toFloat()
                }
                .graphicsLayer {
                    val slideDistance = if (sheetHeightPx > 0f) sheetHeightPx else fallbackSlideDistancePx
                    translationY = (1f - animValue) * slideDistance + dragOffsetY
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { /* prevent dismiss on sheet body click */ }
                )
                .euthopiarGlassCard(
                    shape = sheetShape,
                    hazeState = hazeState,
                    isAmoled = isAmoled,
                    blurRadius = EuthopiarGlassTokens.AppleFrostBlurRadius,
                    useSpecularBrush = true
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = contentAlpha
                        translationY = contentOffsetY
                    }
            ) {
                // Drag Handle area with generous 40dp hit-box for direct dragging
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .draggable(
                            state = sheetDraggableState,
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity -> onDragEnd(velocity) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.30f))
                    )
                }

                SupportEuthopiarSheetBody(
                    scrollState = scrollState,
                    nestedScrollConnection = nestedScrollConnection,
                    focusRequester = focusRequester,
                    onOpenDonationLink = openDonationLink,
                    onCopyDonationLink = copyDonationLink,
                )
            }
        }
    }

    if (showSupportChooser) {
        SupportProviderChooserDialog(
            userEmail = session?.email,
            onDismiss = { showSupportChooser = false },
            onShowMessage = { snackbarController.show(it) },
        )
    }
}

@Composable
private fun SupportEuthopiarSheetBody(
    scrollState: androidx.compose.foundation.ScrollState,
    nestedScrollConnection: NestedScrollConnection,
    focusRequester: FocusRequester,
    onOpenDonationLink: () -> Unit,
    onCopyDonationLink: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .nestedScroll(nestedScrollConnection)
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp)
            .navigationBarsPadding()
            .padding(bottom = 24.dp)
    ) {
        Text(
            text = "Support Euthopiar",
            style = EuthopiarGlassTokens.HeaderTitle
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "Free and open source. If it is part of your evenings, your support helps keep it going.",
            style = EuthopiarGlassTokens.HeaderSubtitle
        )

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(EuthopiarGlassTokens.HairlineWidth)
                .background(EuthopiarGlassTokens.HairlineDivider)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(CircleShape)
                .background(Color.White)
                .focusRequester(focusRequester)
                .settingsPressable(scaleDown = 0.96f, onClick = onOpenDonationLink)
                .tvFocusable(
                    shape = CircleShape,
                    focusedBorderColor = Accent,
                    onClick = onOpenDonationLink
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Support Euthopiar",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = SettingsTokens.TextDark
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = SettingsTokens.TextDark,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(
                    width = 0.5.dp,
                    color = Color.White.copy(alpha = 0.18f),
                    shape = CircleShape
                )
                .settingsPressable(scaleDown = 0.96f, onClick = onCopyDonationLink)
                .tvFocusable(shape = CircleShape, onClick = onCopyDonationLink),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Link,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Copy link",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Dimens.spacing4),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = Dimens.HairlineWidth,
                color = EuthopiarColors.HairlineDivider
            )
            Text(
                text = "Or scan from another device",
                style = AppGlassTypography.caption.copy(
                    color = EuthopiarColors.TextWhite45,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.padding(horizontal = Dimens.spacing12)
            )
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                thickness = Dimens.HairlineWidth,
                color = EuthopiarColors.HairlineDivider
            )
        }

        Spacer(modifier = Modifier.height(Dimens.spacing16))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Dimens.spacing8),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(180.dp)
                    .clip(ShapeL)
                    .background(Color.White)
                    .padding(Dimens.spacing12),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.qr_donation),
                    contentDescription = "Support Euthopiar QR Code",
                    modifier = Modifier.size(156.dp)
                )
            }
        }
    }
}
