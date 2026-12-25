package com.kuneplay.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.theme.AppTypography
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarColors
import com.kuneplay.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay

/**
 * Transient notification model for in-player stream failover.
 */
data class FailoverNotice(
    val id: Long = System.currentTimeMillis(),
    val title: String = "Switching source",
    val serverName: String = "",
    val resolutionLabel: String = "",
    val provider: String = serverName,
    val onAction: (() -> Unit)? = null,
    val actionLabel: String? = null
)

/**
 * In-Player Failover Notification Pill.
 *
 * - Top-Center below status bar and display cutouts, GPU-translated when HUD is visible.
 * - Sleek 36dp capsule inside a 48dp accessible touch wrapper.
 * - Video-overlay glass surface with 0.5dp white 16% hairline border.
 * - 16dp spinner indicator on left, truncated concise copy, 48dp-tall action hit zone.
 */
@Composable
fun FailoverPill(
    notice: FailoverNotice?,
    controlsVisible: Boolean = false,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit = {}
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current

    var currentNotice by remember { mutableStateOf<FailoverNotice?>(null) }
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(notice?.id) {
        if (notice != null) {
            currentNotice = notice
            visible = true
            delay(PlayerTokens.FailoverCountdownMs.toLong())
            visible = false
            delay(PlayerTokens.FailoverExitMs.toLong() + 50L)
            onDismiss()
        } else {
            visible = false
        }
    }

    val enterTransition = remember(reduceMotion, density) {
        if (reduceMotion) {
            fadeIn(animationSpec = tween(PlayerTokens.ReduceMotionFadeInMs))
        } else {
            val slidePx = with(density) { 12.dp.roundToPx() }
            slideInVertically(
                initialOffsetY = { -slidePx },
                animationSpec = tween(PlayerTokens.FailoverEnterMs, easing = PlayerTokens.EaseOut)
            ) + fadeIn(animationSpec = tween(PlayerTokens.FailoverEnterMs, easing = PlayerTokens.EaseOut))
        }
    }

    val exitTransition = remember(reduceMotion, density) {
        if (reduceMotion) {
            fadeOut(animationSpec = tween(PlayerTokens.ReduceMotionFadeOutMs))
        } else {
            val slidePx = with(density) { 8.dp.roundToPx() }
            slideOutVertically(
                targetOffsetY = { -slidePx },
                animationSpec = tween(PlayerTokens.FailoverExitMs, easing = PlayerTokens.EaseIn)
            ) + fadeOut(animationSpec = tween(PlayerTokens.FailoverExitMs, easing = PlayerTokens.EaseIn))
        }
    }

    val targetOffsetPx = with(density) { (if (controlsVisible) 80.dp else 16.dp).toPx() }
    val topOffsetPx by animateFloatAsState(
        targetValue = targetOffsetPx,
        animationSpec = if (reduceMotion) snap() else tween(PlayerTokens.ControlsShowDuration, easing = PlayerTokens.EaseOut),
        label = "failoverTopOffsetPx"
    )

    AnimatedVisibility(
        visible = visible && currentNotice != null,
        enter = enterTransition,
        exit = exitTransition,
        modifier = modifier
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = Dimens.spacing16)
            .graphicsLayer { translationY = topOffsetPx }
    ) {
        val activeNotice = currentNotice ?: return@AnimatedVisibility
        val providerName = activeNotice.provider.ifBlank { activeNotice.serverName }.ifBlank { "Stream" }
        val qualityName = activeNotice.resolutionLabel.trim()
        val displayText = if (qualityName.isNotBlank()) {
            "Switching to $providerName ($qualityName)"
        } else {
            "Switching to $providerName"
        }

        Box(
            modifier = Modifier
                .heightIn(min = Dimens.minTouchTarget)
                .widthIn(max = 360.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .videoOverlayGlass(shape = PlayerTokens.RadiusPill)
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = displayText
                    }
                    .padding(start = Dimens.spacing12, end = Dimens.spacing4),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Dimens.iconS),
                        strokeWidth = 1.5.dp,
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.width(Dimens.spacing8))

                    Text(
                        text = displayText,
                        style = AppTypography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 16.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    val actionText = activeNotice.actionLabel ?: "Dismiss"
                    Spacer(modifier = Modifier.width(Dimens.spacing8))
                    Box(
                        modifier = Modifier
                            .heightIn(min = Dimens.minTouchTarget)
                            .widthIn(min = Dimens.minTouchTarget)
                            .playerPressable(
                                role = Role.Button,
                                onClickLabel = actionText
                            ) {
                                activeNotice.onAction?.invoke()
                                visible = false
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(EuthopiarColors.SurfacePressed)
                                .padding(horizontal = Dimens.spacing8, vertical = Dimens.spacing4),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = actionText,
                                style = PlayerTokens.PillText.copy(fontSize = 11.sp),
                                color = EuthopiarColors.TextWhite88,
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
