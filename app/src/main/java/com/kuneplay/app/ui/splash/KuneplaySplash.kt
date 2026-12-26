package com.kuneplay.app.ui.splash

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

internal const val SPLASH_MONOGRAM_DURATION_MS = 600f
internal const val SPLASH_WORDMARK_START_MS = 600f
internal const val SPLASH_WORDMARK_STAGGER_MS = 45f
internal const val SPLASH_WORDMARK_LETTER_DURATION_MS = 280f
internal const val SPLASH_DESCRIPTOR_START_MS = 900f
internal const val SPLASH_DESCRIPTOR_STAGGER_MS = 30f
internal const val SPLASH_DESCRIPTOR_LETTER_DURATION_MS = 160f
internal const val SPLASH_HOLD_DURATION_MS = 300f
internal const val SPLASH_CONTENT_END_MS = 1300f
internal const val SPLASH_TOTAL_DURATION_MS = SPLASH_CONTENT_END_MS + SPLASH_HOLD_DURATION_MS
internal const val SPLASH_REDUCED_MOTION_HOLD_MS = 400L

internal data class SplashLetterFrame(
    val alpha: Float,
    val riseFraction: Float
)

internal fun computeMonogramRevealFraction(elapsedMs: Float): Float {
    val raw = (elapsedMs / SPLASH_MONOGRAM_DURATION_MS).coerceIn(0f, 1f)
    return LinearOutSlowInEasing.transform(raw)
}

internal fun computeWordmarkLetterFrame(elapsedMs: Float, index: Int): SplashLetterFrame {
    val startMs = SPLASH_WORDMARK_START_MS + (index * SPLASH_WORDMARK_STAGGER_MS)
    val raw = ((elapsedMs - startMs) / SPLASH_WORDMARK_LETTER_DURATION_MS).coerceIn(0f, 1f)
    val eased = LinearOutSlowInEasing.transform(raw)
    return SplashLetterFrame(
        alpha = eased,
        riseFraction = 1f - eased
    )
}

internal fun computeDescriptorLetterAlpha(elapsedMs: Float, index: Int): Float {
    val startMs = SPLASH_DESCRIPTOR_START_MS + (index * SPLASH_DESCRIPTOR_STAGGER_MS)
    val raw = ((elapsedMs - startMs) / SPLASH_DESCRIPTOR_LETTER_DURATION_MS).coerceIn(0f, 1f)
    return LinearOutSlowInEasing.transform(raw)
}

internal fun isAnimatorDurationDisabled(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }.getOrDefault(false)
}

internal fun parseEvenOddLogoPath(pathData: String): Path {
    return PathParser().parsePathString(pathData).toPath().apply {
        fillType = PathFillType.EvenOdd
    }
}

@Composable
fun KuneplaySplash(
    onIgnitionFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val finish by rememberUpdatedState(onIgnitionFinished)
    var hasFinished by remember { mutableStateOf(false) }

    val monogramPath = remember { parseEvenOddLogoPath(KuneplayLogoPaths.MONOGRAM.d) }
    val wordmarkPaths = remember {
        KuneplayLogoPaths.WORDMARK.map { parseEvenOddLogoPath(it.d) }
    }
    val descriptorPaths = remember {
        KuneplayLogoPaths.DESCRIPTOR.map { parseEvenOddLogoPath(it.d) }
    }

    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        if (isAnimatorDurationDisabled(context)) {
            progress.snapTo(SPLASH_TOTAL_DURATION_MS)
            delay(SPLASH_REDUCED_MOTION_HOLD_MS)
        } else {
            progress.animateTo(
                targetValue = SPLASH_TOTAL_DURATION_MS,
                animationSpec = tween(
                    durationMillis = SPLASH_TOTAL_DURATION_MS.toInt(),
                    easing = LinearEasing
                )
            )
        }
        if (!hasFinished) {
            hasFinished = true
            AppLaunchCoordinator.updateHomeRevealProgress(1f)
            AppLaunchCoordinator.notifyHeaderRevealReady()
            AppLaunchCoordinator.notifyIgnitionFinished()
            finish()
        }
    }

    if (hasFinished) return

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("kuneplay_splash_canvas")
            .semantics { contentDescription = "Kuneplay" }
    ) {
        val elapsedMs = progress.value
        val scale = minOf(size.width, size.height) / KuneplayLogoPaths.VIEWPORT
        val originX = (size.width - KuneplayLogoPaths.VIEWPORT * scale) / 2f
        val originY = (size.height - KuneplayLogoPaths.VIEWPORT * scale) / 2f
        val maxRisePx = 10.dp.toPx()

        // 1. Monogram K: left-to-right clip sweep over 0.6s (ease-out).
        val monogramReveal = computeMonogramRevealFraction(elapsedMs)
        if (monogramReveal > 0f) {
            val monogram = KuneplayLogoPaths.MONOGRAM
            val clipRight = if (monogramReveal >= 0.999f) {
                monogram.right + 1f
            } else {
                monogram.left + (monogram.right - monogram.left) * monogramReveal
            }
            withTransform({
                translate(left = originX, top = originY)
                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
            }) {
                clipRect(
                    left = monogram.left - 1f,
                    top = monogram.top - 1f,
                    right = clipRight,
                    bottom = monogram.bottom + 1f
                ) {
                    drawPath(
                        path = monogramPath,
                        color = Color.White
                    )
                }
            }
        }

        // 2. "Kuneplay": 8 letters staggered by 45ms starting at 0.6s, fade-in + rise 10dp.
        for (i in wordmarkPaths.indices) {
            val frame = computeWordmarkLetterFrame(elapsedMs, i)
            if (frame.alpha > 0f) {
                val risePx = maxRisePx * frame.riseFraction
                withTransform({
                    translate(left = originX, top = originY + risePx)
                    scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                }) {
                    drawPath(
                        path = wordmarkPaths[i],
                        color = Color.White.copy(alpha = frame.alpha)
                    )
                }
            }
        }

        // 3. "STREAMING": 9 letters staggered by 30ms starting at 0.9s, fade-in.
        for (i in descriptorPaths.indices) {
            val alpha = computeDescriptorLetterAlpha(elapsedMs, i)
            if (alpha > 0f) {
                withTransform({
                    translate(left = originX, top = originY)
                    scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                }) {
                    drawPath(
                        path = descriptorPaths[i],
                        color = Color.White.copy(alpha = alpha)
                    )
                }
            }
        }
    }
}
