package com.kuneplay.app.ui.player.subtitles

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kuneplay.app.ui.theme.AppFontFamily
import com.kuneplay.app.ui.theme.LocalReduceMotion
import com.kuneplay.app.ui.theme.Motion
import com.kuneplay.app.ui.theme.SubtitleColors

/**
 * Shared WYSIWYG cinema caption block used identically by:
 * - Fullscreen video playback (`PlayerScreen.kt`)
 * - In-player Subtitles drawer live preview (`PlayerSidePanel.kt`)
 * - Settings -> Playback live preview stage (`PlaybackSettingsPage.kt`)
 */
@Composable
fun StyledCaptionBlock(
    text: String,
    config: CaptionStyleConfig,
    textAlign: TextAlign = config.horizontalAlign.toTextAlign(),
    fontSizeOverrideSp: Int? = null,
    maxLines: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val effectiveSize = (fontSizeOverrideSp ?: config.safeFontSizeSp).coerceIn(
        CaptionStyleConfig.MIN_FONT_SIZE_SP,
        CaptionStyleConfig.MAX_FONT_SIZE_SP
    )
    val foregroundColor = remember(config.color) { SubtitleColors.resolve(config.color) }
    val bgAlpha = (config.safeBackgroundOpacityPercent / 100f).coerceIn(0f, 1f)

    val fontFamily = when (config.fontStyle) {
        CaptionFontStyle.SANS, CaptionFontStyle.CONDENSED -> AppFontFamily
        CaptionFontStyle.SERIF -> FontFamily.Serif
        CaptionFontStyle.MONO -> FontFamily.Monospace
    }
    val fontWeight = when {
        config.fontStyle == CaptionFontStyle.CONDENSED && config.isBold -> FontWeight.Bold
        config.isBold -> FontWeight.SemiBold
        else -> FontWeight.Medium
    }
    val letterSpacing = when (config.fontStyle) {
        CaptionFontStyle.CONDENSED -> (-0.25).sp
        CaptionFontStyle.SERIF -> 0.15.sp
        CaptionFontStyle.MONO -> 0.sp
        CaptionFontStyle.SANS -> 0.2.sp
    }
    val lineHeight = (effectiveSize * 1.32f).sp

    val containerModifier = when (config.backgroundStyle) {
        CaptionBackgroundStyle.NONE -> Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        CaptionBackgroundStyle.SOFT_PILL -> {
            val pillShape = RoundedCornerShape(10.dp)
            Modifier
                .clip(pillShape)
                .background(Color.Black.copy(alpha = bgAlpha))
                .padding(horizontal = 14.dp, vertical = 6.dp)
        }
        CaptionBackgroundStyle.GLASS_PILL -> {
            val glassShape = RoundedCornerShape(12.dp)
            val topAlpha = (bgAlpha * 0.90f).coerceIn(0.14f, 0.92f)
            val botAlpha = (bgAlpha * 1.04f).coerceIn(0.18f, 0.96f)
            Modifier
                .clip(glassShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF141822).copy(alpha = topAlpha),
                            Color(0xFF07090F).copy(alpha = botAlpha)
                        )
                    )
                )
                .border(
                    width = 0.6.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.28f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = glassShape
                )
                .padding(horizontal = 16.dp, vertical = 7.dp)
        }
        CaptionBackgroundStyle.SOLID_BOX -> {
            val boxShape = RoundedCornerShape(4.dp)
            Modifier
                .clip(boxShape)
                .background(Color.Black.copy(alpha = bgAlpha.coerceAtLeast(0.72f)))
                .padding(horizontal = 12.dp, vertical = 5.dp)
        }
    }

    val fillShadow: Shadow? = when (config.edgeStyle) {
        CaptionEdgeStyle.NONE -> null
        CaptionEdgeStyle.DROP_SHADOW -> Shadow(
            color = Color.Black.copy(alpha = 0.95f),
            offset = Offset(0f, 1.8f),
            blurRadius = if (config.backgroundEnabled) 3f else 6.5f
        )
        CaptionEdgeStyle.CRISP_OUTLINE -> Shadow(
            color = Color.Black.copy(alpha = 0.60f),
            offset = Offset(0f, 1.5f),
            blurRadius = 2.5f
        )
        CaptionEdgeStyle.SOFT_GLOW -> Shadow(
            color = Color.Black.copy(alpha = 0.94f),
            offset = Offset.Zero,
            blurRadius = 15f
        )
    }

    val baseTextStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontSize = effectiveSize.sp,
        lineHeight = lineHeight,
        letterSpacing = letterSpacing,
        textAlign = textAlign
    )

    Box(
        modifier = modifier.then(containerModifier),
        contentAlignment = Alignment.Center
    ) {
        if (config.edgeStyle == CaptionEdgeStyle.CRISP_OUTLINE) {
            val strokePx = with(density) { (effectiveSize * 0.16f).coerceIn(2.0f, 5.2f).dp.toPx() }
            // True vector stroke drawn behind the fill for razor-sharp anime/cinema legibility
            Text(
                text = text,
                color = Color.Black.copy(alpha = 0.96f),
                style = baseTextStyle.copy(
                    drawStyle = Stroke(
                        width = strokePx,
                        miter = 4f,
                        join = StrokeJoin.Round
                    )
                ),
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = text,
            color = foregroundColor,
            style = baseTextStyle.copy(shadow = fillShadow),
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class CaptionCueFrame(
    val text: String,
    val replayKey: Int
)

/**
 * GPU-only animated caption cue container.
 * Runs transitions strictly when [text] or [replayKey] changes (zero idle frame ticks),
 * prevents text reflow/line-wrapping jumps, and honors [LocalReduceMotion].
 */
@Composable
fun AnimatedCaptionCue(
    text: String,
    config: CaptionStyleConfig,
    textAlign: TextAlign = config.horizontalAlign.toTextAlign(),
    fontSizeOverrideSp: Int? = null,
    maxLines: Int = Int.MAX_VALUE,
    replayKey: Int = 0,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current
    val effectiveAnim = when {
        config.animationStyle == CaptionAnimationStyle.NONE -> CaptionAnimationStyle.NONE
        reduceMotion -> CaptionAnimationStyle.FADE
        else -> config.animationStyle
    }

    if (effectiveAnim == CaptionAnimationStyle.NONE) {
        StyledCaptionBlock(
            text = text,
            config = config,
            textAlign = textAlign,
            fontSizeOverrideSp = fontSizeOverrideSp,
            maxLines = maxLines,
            modifier = modifier
        )
        return
    }

    if (effectiveAnim == CaptionAnimationStyle.SMOOTH_WIPE) {
        val wipeProgress = remember { Animatable(1f) }
        LaunchedEffect(text, replayKey, effectiveAnim) {
            wipeProgress.snapTo(0f)
            wipeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 220, easing = Motion.EaseOutQuint)
            )
        }
        StyledCaptionBlock(
            text = text,
            config = config,
            textAlign = textAlign,
            fontSizeOverrideSp = fontSizeOverrideSp,
            maxLines = maxLines,
            modifier = modifier.drawWithContent {
                val p = wipeProgress.value.coerceIn(0f, 1f)
                if (p >= 0.999f) {
                    drawContent()
                } else {
                    val left = if (layoutDirection == LayoutDirection.Rtl) size.width * (1f - p) else 0f
                    val right = if (layoutDirection == LayoutDirection.Rtl) size.width else size.width * p
                    clipRect(left = left, top = 0f, right = right, bottom = size.height) {
                        this@drawWithContent.drawContent()
                    }
                }
            }
        )
        return
    }

    val slidePx = with(density) { 10.dp.roundToPx() }
    val enterMs = if (reduceMotion) 85 else when (effectiveAnim) {
        CaptionAnimationStyle.FADE -> 145
        CaptionAnimationStyle.SLIDE_UP -> 185
        CaptionAnimationStyle.SCALE_POP -> 180
        CaptionAnimationStyle.OPTICAL_FOCUS -> 210
        else -> 140
    }
    val exitMs = if (reduceMotion) 70 else 105

    val animContentAlignment = when (textAlign) {
        TextAlign.Start, TextAlign.Left -> Alignment.CenterStart
        TextAlign.End, TextAlign.Right -> Alignment.CenterEnd
        else -> Alignment.Center
    }

    AnimatedContent(
        targetState = CaptionCueFrame(text = text, replayKey = replayKey),
        contentAlignment = animContentAlignment,
        transitionSpec = {
            val enter = when (effectiveAnim) {
                CaptionAnimationStyle.FADE -> fadeIn(tween(enterMs, easing = Motion.EaseOutQuint))
                CaptionAnimationStyle.SLIDE_UP -> fadeIn(tween(enterMs, easing = Motion.EaseOutQuint)) +
                    slideInVertically(tween(enterMs, easing = Motion.EaseOutQuint)) { slidePx }
                CaptionAnimationStyle.SCALE_POP -> fadeIn(tween(enterMs, easing = Motion.EaseOutQuint)) +
                    scaleIn(initialScale = 0.93f, animationSpec = tween(enterMs, easing = Motion.EaseOutQuint))
                CaptionAnimationStyle.OPTICAL_FOCUS -> fadeIn(tween(enterMs, easing = Motion.EaseOutQuint)) +
                    scaleIn(initialScale = 1.045f, animationSpec = tween(enterMs, easing = Motion.EaseOutQuint))
                else -> fadeIn(snap())
            }
            val exit = fadeOut(tween(exitMs))
            (enter togetherWith exit).using(SizeTransform(clip = false))
        },
        modifier = modifier,
        label = "AnimatedCaptionCue"
    ) { frame ->
        StyledCaptionBlock(
            text = frame.text,
            config = config,
            textAlign = textAlign,
            fontSizeOverrideSp = fontSizeOverrideSp,
            maxLines = maxLines
        )
    }
}
