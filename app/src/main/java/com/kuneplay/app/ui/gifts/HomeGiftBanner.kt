package com.kuneplay.app.ui.gifts

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.data.gifts.GiftManager
import com.kuneplay.app.data.preferences.GlassStyle
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.Dimens
import com.kuneplay.app.ui.theme.EuthopiarGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarLiquidGlassTokens
import com.kuneplay.app.ui.theme.EuthopiarMotionTokens
import com.kuneplay.app.ui.theme.LocalAmoledMode
import com.kuneplay.app.ui.theme.LocalGlassStyle
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.LiquidGlassVariant
import com.kuneplay.app.ui.theme.LocalUiBlurEnabled
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.ShapeFull
import com.kuneplay.app.ui.theme.isLowEndHardware
import com.kuneplay.app.ui.theme.pressable
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Calm obsidian glass banner prompting when a verified Creator Gift is waiting to unwrap.
 * Styled to sit cleanly under [com.kuneplay.app.ui.components.HomeUpdateBanner] without crowding the Home feed.
 */
@Composable
fun HomeGiftBanner(
    onOpenGiftBox: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
) {
    if (!com.kuneplay.app.data.common.DonationConfig.DONATIONS_ENABLED) return
    val context = LocalContext.current
    val giftManager = remember(context) { GiftManager.getInstance(context) }
    val unopenedCount by giftManager.unopenedGiftsCount.collectAsState()
    val isAmoled = LocalAmoledMode.current
    val isLiquidGlass = LocalGlassStyle.current == GlassStyle.LIQUID
    val uiBlurEnabled = LocalUiBlurEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val isLowEnd = remember(context) { context.isLowEndHardware() }
    val canBlur = uiBlurEnabled && !isLowEnd && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && hazeState != null
    val bannerFill = EuthopiarGlassTokens.chromeFill(isAmoled)
    val fallbackFill = EuthopiarGlassTokens.fallbackFill(isAmoled)

    AnimatedVisibility(
        visible = unopenedCount > 0,
        enter = if (reduceMotion) fadeIn(snap()) else {
            expandVertically(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint)) +
                fadeIn(tween(Motion.DurationEnter, easing = Motion.EaseOutQuint))
        },
        exit = if (reduceMotion) fadeOut(snap()) else {
            shrinkVertically(tween(Motion.DurationExit, easing = Motion.EaseOutQuint)) +
                fadeOut(tween(Motion.DurationExit, easing = Motion.EaseOutQuint))
        },
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.spacing16, vertical = Dimens.spacing4),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .clip(ShapeFull)
                    .then(
                        if (canBlur) {
                            Modifier.hazeEffect(state = hazeState!!) {
                                backgroundColor = EuthopiarGlassTokens.backdropBaseColor(isAmoled)
                                blurRadius = if (isLiquidGlass) {
                                    EuthopiarLiquidGlassTokens.CrystalBlurRadius
                                } else {
                                    EuthopiarGlassTokens.AppleFrostBlurRadius
                                }
                                tints = if (isLiquidGlass) {
                                    EuthopiarLiquidGlassTokens.crystalHazeTints(
                                        isAmoled = isAmoled,
                                        variant = LiquidGlassVariant.DARK_CRYSTAL
                                    )
                                } else {
                                    EuthopiarGlassTokens.appleDarkTints(
                                        material = EuthopiarGlassTokens.AppleHazeMaterial.THIN,
                                        isAmoled = isAmoled
                                    )
                                }
                                noiseFactor = if (isLiquidGlass) 0f else EuthopiarGlassTokens.NoiseFactor
                                fallbackTint = HazeTint(fallbackFill)
                            }
                        } else {
                            Modifier.background(fallbackFill)
                        }
                    )
                    .border(EuthopiarGlassTokens.HairlineWidth, Color(0xFF46D2FF).copy(alpha = 0.45f), ShapeFull)
                    .defaultMinSize(minHeight = 36.dp)
                    .pressable(
                        scaleDown = 0.98f,
                        role = Role.Button,
                        onClick = onOpenGiftBox
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.CardGiftcard,
                    contentDescription = null,
                    tint = Color(0xFF46D2FF),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(Dimens.spacing8))
                Text(
                    text = if (unopenedCount == 1) "A creator gift is waiting · Unwrap" else "$unopenedCount creator gifts waiting · Unwrap",
                    style = TextStyle(
                        fontFamily = AppFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = Color.White
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}
