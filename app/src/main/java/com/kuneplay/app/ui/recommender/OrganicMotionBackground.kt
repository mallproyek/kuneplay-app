package com.kuneplay.app.ui.recommender

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kuneplay.app.data.recommender.RecommenderSeason
import com.kuneplay.app.ui.theme.LocalLiquidLightState
import com.kuneplay.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Live 2nd-order spring-pendulum & 3D tilt physics state of a hanging movie frame
 * welded directly onto a real overhanging tree bough.
 * Mutated in-place every frame with zero heap allocations and consumed inside `graphicsLayer`.
 */
class HangingPickAnchor(
    val slotIndex: Int,
    var branchX: Float = 0f,
    var branchY: Float = 0f,
    var hookX: Float = 0f,
    var hookY: Float = 0f,
    var swayDeg: Float = 0f,
    var tiltYDeg: Float = 0f,
    var active: Boolean = false
)

/**
 * High-FPS Sakura & Winter living botanical simulation backed by a sculpted forked bough
 * hierarchy with pre-baked 192x192 clusters, animated bark grain, and 6 weighted hanging movie cards.
 *
 * - Zero AGSL fragment shader compilation/execution overhead and zero per-frame heap allocations.
 * - Calm 60fps ambient idle cadence (`16ms`), automatically boosting to native 120fps only
 *   during direct touch/drag/burst interaction (`boostFrameRate = true`).
 */
class OrganicCinemaSimulation(
    private val compactMode: Boolean = false,
    private val lowEndMode: Boolean = false,
    seedBase: Int = 5171
) {

    private var rng = seedBase

    private fun rand01(): Float {
        rng = rng * 1664525 + 1013904223
        return ((rng ushr 8) and 0xFFFFFF).toFloat() / 16777216f
    }

    private fun rand(lo: Float, hi: Float): Float = lo + (hi - lo) * rand01()

    private class ClusterAnchor(
        val t: Float,
        val offsetPerpDp: Float,
        val scale: Float,
        val sakuraRotOffset: Float,
        val winterTiltOffset: Float,
        val phase: Float,
        val variant: Int
    )

    private class TexturedBough(
        val layer: Int,
        val depth: Int,
        val rootNormX: Float,
        val rootNormY: Float,
        val canopyRowFrac: Float, // >= 0f binds root Y directly to canopyTopPx + frac * canopyH
        val useWidthForLength: Boolean,
        val parent: TexturedBough?,
        val parentAttachT: Float,
        var baseAngleRad: Float,
        var curvatureArcRad: Float,
        var organicSwayWave: Float,
        var lengthNorm: Float,
        val baseWidthDp: Float,
        val weightInertia: Float,
        val steps: Int,
        var noiseOffsetX: Float,
        var noiseOffsetY: Float,
        val clusters: ArrayList<ClusterAnchor>
    ) {
        val spineX = FloatArray(steps + 1)
        val spineY = FloatArray(steps + 1)
        val spineAngle = FloatArray(steps + 1)
        val leftX = FloatArray(steps + 1)
        val leftY = FloatArray(steps + 1)
        val rightX = FloatArray(steps + 1)
        val rightY = FloatArray(steps + 1)
        var windAngRad: Float = 0f
        var windAngVel: Float = 0f
        var secAngRad: Float = 0f
        var visibility: Float = 1f
        var growth: Float = 1f
    }

    private class FallingParticle(
        var nx: Float,
        var ny: Float,
        var vxExtra: Float,
        var vyExtra: Float,
        val depthLayer: Int,
        val scale: Float,
        var rollDeg: Float,
        var rollSpeed: Float,
        var pitchRad: Float,
        val pitchSpeed: Float,
        val fallSpeed: Float,
        val variant: Int,
        val seed: Float,
        val alphaPeak: Float,
        var age: Float,
        var maxAge: Float
    )

    private class InteractiveVortex(
        var nx: Float = -2f,
        var ny: Float = -2f,
        var vxNorm: Float = 0f,
        var vyNorm: Float = 0f,
        var radiusNorm: Float = 0.28f,
        var life: Float = 0f,
        var maxLife: Float = 1.0f
    )

    private class WindMote(
        var nx: Float = 0f,
        var ny: Float = 0f,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var sizeDp: Float = 2f,
        var life: Float = 0f,
        var maxLife: Float = 1f,
        var seed: Float = 0f
    )

    private class HostAttachment(
        val bough: TexturedBough,
        val attachT: Float,
        val stemDp: Float
    )

    /** 6 live hanging movie anchor states indexed by active pick index 0..5 (zero heap allocs). */
    val hangingAnchors: Array<HangingPickAnchor> = Array(6) { HangingPickAnchor(slotIndex = it) }

    // Real branch host attachments for physical slots 0..5 (3 upper tier, 3 mid tier)
    private val hostAttachments = ArrayList<HostAttachment>(6)
    private val activeSlotMap = IntArray(6) { it }

    // Individual 2nd-order spring-damper pendulum physics per active pick
    private val slotOmega = floatArrayOf(3.85f, 3.30f, 4.15f, 3.50f, 3.95f, 3.15f)
    private val slotDamp = floatArrayOf(1.18f, 1.08f, 1.26f, 1.10f, 1.22f, 1.04f)
    private val slotPendAng = FloatArray(6)
    private val slotPendVel = FloatArray(6)
    private val slotTiltY = FloatArray(6)
    private val slotPullX = FloatArray(6)
    private val slotPullY = FloatArray(6)
    private val slotDragged = BooleanArray(6)

    // Smoothly elevates refresh pacing to native 120Hz ONLY on explicit interaction (stays 60fps calm idle)
    private var highRateBoostSec = 0f
    val wantsHighFrameRate: Boolean
        get() = highRateBoostSec > 0f || slotDragged.any { it }

    private val boughs = ArrayList<TexturedBough>(20)
    private val particles = ArrayList<FallingParticle>(24)
    private val vortices = Array(8) { InteractiveVortex() }
    private var vortexCursor = 0
    private val motes = Array(14) { WindMote() }
    private var moteCursor = 0

    // Uneven irregular natural gust state machine
    private var gustCooldownSec = 1.4f
    private var gustActive = false
    private var gustAgeSec = 0f
    private var gustDurationSec = 3.2f
    private var gustPeakStrength = 0.9f
    private var gustDirSign = -1f
    private var gustTiltY = 0.15f
    private var gustFrontX = 1.2f
    private var gustFrontWidth = 0.36f
    private var currentAmbientWindX = 0f
    private var currentAmbientWindY = 0f
    private var cumulativeWindShear = 0f

    // Pre-allocated native drawing buffers & cached shaders (lazily created on first draw; ZERO allocations per frame!)
    private val stemPath by lazy(LazyThreadSafetyMode.NONE) { AndroidPath() }
    private val barkPath by lazy(LazyThreadSafetyMode.NONE) { AndroidPath() }
    private val rimPath by lazy(LazyThreadSafetyMode.NONE) { AndroidPath() }
    private val drawMatrix by lazy(LazyThreadSafetyMode.NONE) { Matrix() }
    private val barkMatrix by lazy(LazyThreadSafetyMode.NONE) { Matrix() }
    private val curlBuf = FloatArray(2)

    private val barkShaderPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { style = Paint.Style.FILL }
    }
    private val solidWoodPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }
    private val shadowWoodPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }
    private val rimWoodPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    }
    private val stemPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    }
    private val knotPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }
    private val motePaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    }
    private val bitmapPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }

    // Pre-cached moonlight & seamless twilight mist backdrop helpers
    private val moonPaint by lazy(LazyThreadSafetyMode.NONE) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val moonMatrix by lazy(LazyThreadSafetyMode.NONE) { Matrix() }
    private var moonShader: RadialGradient? = null
    private val moonColors = intArrayOf(0, 0)
    private var lastMoonW = -1f
    private var lastMoonH = -1f
    private var lastMoonTintArgb = 0
    private var lastMoonAlphaByte = -1

    private val mistPaint by lazy(LazyThreadSafetyMode.NONE) {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }
    private val mistMatrix by lazy(LazyThreadSafetyMode.NONE) { Matrix() }
    private var mistShader: BitmapShader? = null
    private var lastMistTex: Bitmap? = null
    private var lastMistTintArgb = 0
    private var cachedMistFilter: PorterDuffColorFilter? = null

    var elapsedSec: Double = 31.419
        private set

    private var smoothWarmth = 0.45f
    private var smoothPace = 0.48f
    private var smoothGathering = 0f
    private var smoothWinterBlend = 0f
    private var smoothAtlasAlpha = 0f
    private var smoothAccentR = 0.90f
    private var smoothAccentG = 0.72f
    private var smoothAccentB = 0.78f
    private var smoothAccentMix = 0f
    private var lastViewportW = 1080f
    private var lastViewportH = 2200f

    init {
        buildComposition()
        buildParticles()
    }

    private fun buildComposition() {
        boughs.clear()
        hostAttachments.clear()
        if (compactMode) {
            addForkedLimb(
                layer = 1, rx = 1.04f, ry = 0.04f, canopyRowFrac = -1f, useWidth = false,
                angleDeg = 152f, arcDeg = 14f, len = 0.72f, widthDp = 4.8f, inertia = 0.92f,
                childCount = 0, mainClusters = 3, childClusters = 0
            )
            addForkedLimb(
                layer = 2, rx = 1.05f, ry = 0.92f, canopyRowFrac = -1f, useWidth = false,
                angleDeg = -148f, arcDeg = -12f, len = 0.50f, widthDp = 3.4f, inertia = 1.08f,
                childCount = 0, mainClusters = 2, childClusters = 0
            )
            return
        }

        // Layer 0: Distant sky silhouette depth (4 boughs total)
        addForkedLimb(
            layer = 0, rx = -0.05f, ry = 0.04f, canopyRowFrac = -1f, useWidth = false,
            angleDeg = 10f, arcDeg = 20f, len = 0.64f, widthDp = 6.4f, inertia = 0.68f,
            childCount = 1, mainClusters = 4, childClusters = 3
        )
        addForkedLimb(
            layer = 0, rx = 1.05f, ry = 0.05f, canopyRowFrac = -1f, useWidth = false,
            angleDeg = 170f, arcDeg = -18f, len = 0.60f, widthDp = 6.0f, inertia = 0.72f,
            childCount = 1, mainClusters = 4, childClusters = 3
        )

        // Layer 1: 4 sturdy gnarled overhanging hero carrier boughs + forked sub-twigs
        val upperRight = addForkedLimb(
            layer = 1, rx = 1.05f, ry = 0.05f, canopyRowFrac = 0.00f, useWidth = true,
            angleDeg = 169f, arcDeg = 19f, len = 0.76f, widthDp = 12.6f, inertia = 0.92f,
            childCount = if (lowEndMode) 1 else 2,
            mainClusters = if (lowEndMode) 4 else 5,
            childClusters = if (lowEndMode) 2 else 3
        )
        val upperLeft = addForkedLimb(
            layer = 1, rx = -0.05f, ry = 0.07f, canopyRowFrac = 0.03f, useWidth = true,
            angleDeg = 11f, arcDeg = -20f, len = 0.62f, widthDp = 10.8f, inertia = 0.90f,
            childCount = if (lowEndMode) 1 else 2,
            mainClusters = if (lowEndMode) 4 else 5,
            childClusters = if (lowEndMode) 2 else 3
        )
        val midLeft = addForkedLimb(
            layer = 1, rx = -0.05f, ry = 0.34f, canopyRowFrac = 0.44f, useWidth = true,
            angleDeg = 9f, arcDeg = -17f, len = 0.70f, widthDp = 9.2f, inertia = 0.94f,
            childCount = if (lowEndMode) 1 else 2,
            mainClusters = if (lowEndMode) 3 else 4,
            childClusters = if (lowEndMode) 2 else 3,
            secondChildClusters = 3
        )
        val midRight = addForkedLimb(
            layer = 1, rx = 1.05f, ry = 0.36f, canopyRowFrac = 0.46f, useWidth = true,
            angleDeg = 171f, arcDeg = 17f, len = 0.58f, widthDp = 8.4f, inertia = 0.92f,
            childCount = 1,
            mainClusters = if (lowEndMode) 3 else 4,
            childClusters = 3
        )

        // Weld physical slots 0..5 directly onto evaluated host spine points
        hostAttachments.add(HostAttachment(bough = upperLeft, attachT = 0.43f, stemDp = 18f))
        hostAttachments.add(HostAttachment(bough = upperRight, attachT = 0.78f, stemDp = 15f))
        hostAttachments.add(HostAttachment(bough = upperRight, attachT = 0.36f, stemDp = 20f))
        hostAttachments.add(HostAttachment(bough = midLeft, attachT = 0.38f, stemDp = 18f))
        hostAttachments.add(HostAttachment(bough = midLeft, attachT = 0.81f, stemDp = 15f))
        hostAttachments.add(HostAttachment(bough = midRight, attachT = 0.47f, stemDp = 19f))

        // Layer 2: Foreground lower corner framing boughs (4 boughs total)
        addForkedLimb(
            layer = 2, rx = -0.06f, ry = 0.89f, canopyRowFrac = -1f, useWidth = false,
            angleDeg = -28f, arcDeg = 22f, len = 0.48f, widthDp = 7.4f, inertia = 1.08f,
            childCount = 1, mainClusters = 4, childClusters = 3
        )
        addForkedLimb(
            layer = 2, rx = 1.06f, ry = 0.82f, canopyRowFrac = -1f, useWidth = false,
            angleDeg = -152f, arcDeg = -20f, len = 0.50f, widthDp = 7.6f, inertia = 1.10f,
            childCount = 1, mainClusters = 4, childClusters = 3
        )
    }

    private fun buildClusterAnchors(count: Int, isMainTrunk: Boolean): ArrayList<ClusterAnchor> {
        val list = ArrayList<ClusterAnchor>(count)
        if (count <= 0) return list
        val tStart = if (isMainTrunk) 0.16f else 0.24f
        val tSpan = if (isMainTrunk) 0.78f else 0.72f
        for (i in 0 until count) {
            val u = if (count == 1) 0.65f else i.toFloat() / (count - 1).toFloat()
            val t = (tStart + u * tSpan + rand(-0.035f, 0.035f)).coerceIn(0.12f, 0.98f)
            val side = if (i % 2 == 0) -1f else 1f
            list.add(
                ClusterAnchor(
                    t = t,
                    offsetPerpDp = side * rand(1.5f, 5.5f),
                    scale = if (isMainTrunk) rand(0.84f, 1.16f) else rand(0.72f, 1.02f),
                    sakuraRotOffset = rand(-38f, 38f),
                    winterTiltOffset = rand(-8f, 8f),
                    phase = rand(0f, (2.0 * PI).toFloat()),
                    variant = (i + (rand01() * 4f).toInt()) % 4
                )
            )
        }
        return list
    }

    private fun addForkedLimb(
        layer: Int,
        rx: Float,
        ry: Float,
        canopyRowFrac: Float,
        useWidth: Boolean,
        angleDeg: Float,
        arcDeg: Float,
        len: Float,
        widthDp: Float,
        inertia: Float,
        childCount: Int,
        mainClusters: Int,
        childClusters: Int,
        secondChildClusters: Int = childClusters
    ): TexturedBough {
        val parent = TexturedBough(
            layer = layer,
            depth = 0,
            rootNormX = rx,
            rootNormY = ry,
            canopyRowFrac = canopyRowFrac,
            useWidthForLength = useWidth,
            parent = null,
            parentAttachT = 0f,
            baseAngleRad = toRad(angleDeg),
            curvatureArcRad = toRad(arcDeg),
            organicSwayWave = (if (arcDeg >= 0f) 1f else -1f) * rand(0.08f, 0.14f),
            lengthNorm = len,
            baseWidthDp = widthDp,
            weightInertia = inertia,
            steps = 10,
            noiseOffsetX = rand(-40f, 40f),
            noiseOffsetY = rand(-40f, 40f),
            clusters = buildClusterAnchors(mainClusters, isMainTrunk = true)
        )
        boughs.add(parent)

        for (c in 0 until childCount) {
            val attachT = if (childCount == 1) {
                rand(0.42f, 0.54f)
            } else if (c == 0) {
                rand(0.32f, 0.42f)
            } else {
                rand(0.62f, 0.72f)
            }
            val sign = if (c % 2 == 0) -1f else 1f
            val childAngleOffset = sign * rand(0.34f, 0.54f)
            val childArc = sign * rand(0.10f, 0.24f)
            val clustersForChild = if (c == 1) secondChildClusters else childClusters
            val child = TexturedBough(
                layer = layer,
                depth = 1,
                rootNormX = rx,
                rootNormY = ry,
                canopyRowFrac = canopyRowFrac,
                useWidthForLength = useWidth,
                parent = parent,
                parentAttachT = attachT,
                baseAngleRad = childAngleOffset,
                curvatureArcRad = childArc,
                organicSwayWave = rand(-0.08f, 0.08f),
                lengthNorm = len * rand(0.42f, 0.52f),
                baseWidthDp = (widthDp * 0.48f).coerceAtLeast(1.4f),
                weightInertia = inertia * 1.15f,
                steps = 7,
                noiseOffsetX = rand(-40f, 40f),
                noiseOffsetY = rand(-40f, 40f),
                clusters = buildClusterAnchors(clustersForChild, isMainTrunk = false)
            )
            boughs.add(child)
        }
        return parent
    }

    private fun buildParticles() {
        particles.clear()
        val count = when {
            compactMode -> 6
            lowEndMode -> 14
            else -> 24
        }
        for (i in 0 until count) {
            val layer = when {
                i % 6 == 0 -> 2
                i % 2 == 0 -> 1
                else -> 0
            }
            val maxAge = rand(12f, 24f)
            particles.add(
                FallingParticle(
                    nx = rand(-0.08f, 1.08f),
                    ny = rand(-0.10f, 1.08f),
                    vxExtra = 0f,
                    vyExtra = 0f,
                    depthLayer = layer,
                    scale = when (layer) {
                        0 -> rand(0.32f, 0.52f)
                        1 -> rand(0.56f, 0.88f)
                        else -> rand(1.02f, 1.48f)
                    } * (if (compactMode) 0.72f else 1f),
                    rollDeg = rand(0f, 360f),
                    rollSpeed = rand(-32f, 32f),
                    pitchRad = rand(0f, (2.0 * PI).toFloat()),
                    pitchSpeed = rand(0.8f, 1.85f),
                    fallSpeed = when (layer) {
                        0 -> rand(0.018f, 0.032f)
                        1 -> rand(0.032f, 0.052f)
                        else -> rand(0.048f, 0.074f)
                    },
                    variant = i % 2,
                    seed = rand(0f, 400f),
                    alphaPeak = when (layer) {
                        0 -> rand(0.36f, 0.58f)
                        1 -> rand(0.68f, 0.92f)
                        else -> rand(0.45f, 0.74f)
                    },
                    age = rand(0f, maxAge),
                    maxAge = maxAge
                )
            )
        }
    }

    /**
     * Launches an uneven, organic natural wind gust across the canopy.
     * Pass [boostFrameRate] = true only on direct user interaction so idle remains at calm 60fps.
     */
    fun triggerSweepGust(
        intensity: Float = 0.95f,
        directionSign: Float = -1f,
        boostFrameRate: Boolean = false
    ) {
        if (boostFrameRate) {
            highRateBoostSec = max(highRateBoostSec, 1.2f)
        }
        gustActive = true
        gustAgeSec = 0f
        gustDurationSec = rand(2.2f, 3.6f)
        gustPeakStrength = intensity.coerceIn(0.45f, 1.45f)
        gustDirSign = if (directionSign >= 0f) 1f else -1f
        gustTiltY = rand(-0.22f, 0.28f)
        gustFrontX = if (gustDirSign < 0f) 1.20f else -0.20f
        gustFrontWidth = rand(0.30f, 0.44f)
        gustCooldownSec = rand(2.2f, 4.4f)

        shedParticlesFromArea(
            nx = if (gustDirSign < 0f) 0.88f else 0.12f,
            ny = 0.16f,
            vxNorm = gustDirSign * 0.24f * gustPeakStrength,
            vyNorm = 0.04f,
            count = 4
        )
    }

    /**
     * Injects a real localized interactive wind eddy at finger coordinates `(xPx, yPx)`.
     */
    fun injectInteractiveWind(xPx: Float, yPx: Float, dxPx: Float, dyPx: Float) {
        highRateBoostSec = max(highRateBoostSec, 1.1f)
        val w = lastViewportW.coerceAtLeast(1f)
        val h = lastViewportH.coerceAtLeast(1f)
        val nx = (xPx / w).coerceIn(-0.05f, 1.05f)
        val ny = (yPx / h).coerceIn(-0.05f, 1.05f)
        val vxNorm = (dxPx / w * 8.5f).coerceIn(-2.2f, 2.2f)
        val vyNorm = (dyPx / h * 8.5f).coerceIn(-1.8f, 1.8f)
        val speed = hypot(vxNorm, vyNorm)
        if (speed < 0.02f) return

        val v = vortices[vortexCursor]
        vortexCursor = (vortexCursor + 1) % vortices.size
        v.nx = nx
        v.ny = ny
        v.vxNorm = vxNorm
        v.vyNorm = vyNorm
        v.radiusNorm = (0.26f + speed * 0.08f).coerceAtMost(0.42f)
        v.life = 0.95f
        v.maxLife = 0.95f

        for (i in 0 until 6) {
            val anchor = hangingAnchors[i]
            if (!anchor.active || slotDragged[i]) continue
            val cardNx = anchor.hookX / w
            val cardNy = (anchor.hookY + 55f) / h
            val dist = hypot(cardNx - nx, cardNy - ny)
            if (dist < 0.42f) {
                val falloff = (1f - dist / 0.42f).pow(1.4f)
                slotPendVel[i] = (slotPendVel[i] - vxNorm * 1.75f * falloff).coerceIn(-3.8f, 3.8f)
            }
        }

        for (i in 0 until particles.size) {
            val p = particles[i]
            val dist = hypot(p.nx - nx, p.ny - ny)
            if (dist < 0.28f) {
                val force = (1f - dist / 0.28f) * 0.65f
                p.vxExtra = (p.vxExtra + vxNorm * 0.35f * force).coerceIn(-0.65f, 0.65f)
                p.vyExtra = (p.vyExtra + vyNorm * 0.28f * force - 0.03f * force).coerceIn(-0.45f, 0.45f)
                p.rollSpeed = (p.rollSpeed + vxNorm * 95f * force).coerceIn(-220f, 220f)
            }
        }

        if (!compactMode && speed > 0.08f) {
            spawnWindMote(
                nx = nx + rand(-0.025f, 0.025f),
                ny = ny + rand(-0.025f, 0.025f),
                vx = vxNorm * rand(0.14f, 0.28f) + rand(-0.04f, 0.04f),
                vy = vyNorm * rand(0.14f, 0.28f) + rand(-0.05f, 0.03f)
            )
            if (speed > 0.45f) {
                shedParticlesFromArea(nx, ny, vxNorm * 0.20f, vyNorm * 0.14f - 0.03f, count = 1)
            }
        }
    }

    /**
     * Begins direct spring-tethered finger drag on a hanging card (auto-elevates to native 120Hz).
     */
    fun beginCardDrag(pickIndex: Int) {
        if (pickIndex !in 0..5) return
        slotDragged[pickIndex] = true
        highRateBoostSec = max(highRateBoostSec, 1.5f)
    }

    /**
     * Pulls the card directly along its tether with rubber-band resistance while physically bending
     * the real host branch above it in real time!
     */
    fun updateCardDrag(pickIndex: Int, totalDxPx: Float, totalDyPx: Float, stepDxPx: Float, stepDyPx: Float) {
        if (pickIndex !in 0..5) return
        slotDragged[pickIndex] = true
        highRateBoostSec = max(highRateBoostSec, 1.2f)

        val w = lastViewportW.coerceAtLeast(1f)
        val h = lastViewportH.coerceAtLeast(1f)

        val maxPullX = w * 0.11f
        val maxPullY = h * 0.045f
        val rubberX = tanh(totalDxPx / (maxPullX * 1.35f)) * maxPullX
        val rubberY = tanh(totalDyPx / (maxPullY * 1.45f)) * maxPullY
        slotPullX[pickIndex] = rubberX
        slotPullY[pickIndex] = rubberY

        val targetAng = (-atan2(rubberX, maxPullX * 2.4f)).coerceIn(-0.34f, 0.34f)
        slotPendAng[pickIndex] += (targetAng - slotPendAng[pickIndex]) * 0.35f
        slotTiltY[pickIndex] = (rubberX / maxPullX * 11f).coerceIn(-12f, 12f)

        val hostIdx = activeSlotMap[pickIndex].coerceIn(0, (hostAttachments.size - 1).coerceAtLeast(0))
        val host = hostAttachments.getOrNull(hostIdx)?.bough
        if (host != null) {
            val pullNormX = (stepDxPx / w).coerceIn(-0.08f, 0.08f)
            val pullNormY = (stepDyPx / h).coerceIn(-0.08f, 0.08f)
            val branchSign = if (host.rootNormX > 0.5f) -1f else 1f
            host.windAngVel = (host.windAngVel + (pullNormY * 6.5f * branchSign - pullNormX * 3.8f)).coerceIn(-2.2f, 2.2f)
        }

        val anchor = hangingAnchors[pickIndex]
        if (anchor.active) {
            injectInteractiveWind(anchor.hookX, anchor.hookY + 40f, stepDxPx * 0.7f, stepDyPx * 0.7f)
        }
    }

    /**
     * Releases a dragged card with real angular velocity flick carry-over & host branch spring recoil.
     */
    fun releaseCardDrag(pickIndex: Int, velXPxPerSec: Float) {
        if (pickIndex !in 0..5) return
        slotDragged[pickIndex] = false
        highRateBoostSec = max(highRateBoostSec, 1.6f)

        val w = lastViewportW.coerceAtLeast(1f)
        val normVelX = (velXPxPerSec / w).coerceIn(-3.5f, 3.5f)
        val rubberSnapVel = -(slotPullX[pickIndex] / w) * 14f
        slotPendVel[pickIndex] = (slotPendVel[pickIndex] - normVelX * 1.45f + rubberSnapVel).coerceIn(-4.2f, 4.2f)

        val anchor = hangingAnchors[pickIndex]
        if (anchor.active) {
            val nx = (anchor.branchX / w).coerceIn(0.05f, 0.95f)
            val ny = (anchor.branchY / lastViewportH.coerceAtLeast(1f)).coerceIn(0.04f, 0.72f)
            shedParticlesFromArea(nx, ny, normVelX * 0.14f, 0.02f, count = 3)
        }

        if (pickIndex - 1 in 0..5) slotPendVel[pickIndex - 1] = (slotPendVel[pickIndex - 1] - normVelX * 0.30f).coerceIn(-3.0f, 3.0f)
        if (pickIndex + 1 in 0..5) slotPendVel[pickIndex + 1] = (slotPendVel[pickIndex + 1] - normVelX * 0.30f).coerceIn(-3.0f, 3.0f)
    }

    /**
     * Imparts a crisp tactile pendulum pluck directly to a hanging movie card (on tap or bloom).
     */
    fun pluckHangingCard(pickIndex: Int, velocityNormX: Float = 0.85f) {
        if (pickIndex !in 0..5) return
        highRateBoostSec = max(highRateBoostSec, 1.3f)
        val kick = velocityNormX.coerceIn(-2.8f, 2.8f)
        slotPendVel[pickIndex] = (slotPendVel[pickIndex] - kick * 1.45f).coerceIn(-3.8f, 3.8f)

        val hostIdx = activeSlotMap[pickIndex].coerceIn(0, (hostAttachments.size - 1).coerceAtLeast(0))
        val host = hostAttachments.getOrNull(hostIdx)?.bough
        if (host != null) {
            val branchSign = if (host.rootNormX > 0.5f) -1f else 1f
            host.windAngVel = (host.windAngVel + branchSign * 0.42f).coerceIn(-2.0f, 2.0f)
        }

        val anchor = hangingAnchors[pickIndex]
        if (anchor.active) {
            val nx = (anchor.branchX / lastViewportW.coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
            val ny = (anchor.branchY / lastViewportH.coerceAtLeast(1f)).coerceIn(0.04f, 0.72f)
            shedParticlesFromArea(nx, ny, kick * 0.12f, 0.02f, count = 2)
        }
    }

    /**
     * Releases a soft swirl of petals or snow crystals and luminous motes when tapping open sky.
     */
    fun releaseTapBurst(xPx: Float, yPx: Float) {
        highRateBoostSec = max(highRateBoostSec, 1.1f)
        val nx = (xPx / lastViewportW.coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
        val ny = (yPx / lastViewportH.coerceAtLeast(1f)).coerceIn(0.05f, 0.90f)
        shedParticlesFromArea(nx, ny, rand(-0.08f, 0.08f), -0.05f, count = 4)
        for (k in 0 until 3) {
            val ang = rand(0f, (2.0 * PI).toFloat())
            spawnWindMote(nx, ny, cos(ang) * rand(0.05f, 0.14f), sin(ang) * rand(0.05f, 0.14f) - 0.02f)
        }
        val v = vortices[vortexCursor]
        vortexCursor = (vortexCursor + 1) % vortices.size
        v.nx = nx
        v.ny = ny
        v.vxNorm = rand(-0.55f, 0.55f)
        v.vyNorm = -0.18f
        v.radiusNorm = 0.30f
        v.life = 0.65f
        v.maxLife = 0.65f
    }

    private fun shedParticlesFromArea(nx: Float, ny: Float, vxNorm: Float, vyNorm: Float, count: Int) {
        var spawned = 0
        for (i in 0 until particles.size) {
            if (spawned >= count) break
            val p = particles[i]
            if (p.age > p.maxAge * 0.45f || i % 5 == 0) {
                val ang = rand(0f, (2.0 * PI).toFloat())
                p.nx = (nx + cos(ang) * rand(0.01f, 0.05f)).coerceIn(-0.04f, 1.04f)
                p.ny = (ny + sin(ang) * rand(0.01f, 0.05f)).coerceIn(-0.04f, 0.96f)
                p.vxExtra = vxNorm + cos(ang) * rand(0.04f, 0.14f)
                p.vyExtra = vyNorm + sin(ang) * rand(0.03f, 0.10f)
                p.rollSpeed = rand(-140f, 140f)
                p.age = 0.05f
                p.maxAge = rand(9f, 16f)
                spawned++
            }
        }
    }

    private fun spawnWindMote(nx: Float, ny: Float, vx: Float, vy: Float) {
        val m = motes[moteCursor]
        moteCursor = (moteCursor + 1) % motes.size
        m.nx = nx
        m.ny = ny
        m.vx = vx
        m.vy = vy
        m.sizeDp = rand(1.4f, 3.0f)
        m.maxLife = rand(0.65f, 1.35f)
        m.life = m.maxLife
        m.seed = rand(0f, 50f)
    }

    fun snapSeason(season: RecommenderSeason) {
        smoothWinterBlend = if (season == RecommenderSeason.WINTER) 1f else 0f
    }

    fun step(
        dtSec: Float,
        season: RecommenderSeason,
        warmth: Float,
        pace: Float,
        isGathering: Boolean,
        posterAccentColor: Color?
    ) {
        val safeDt = if (dtSec.isFinite()) dtSec.coerceIn(0.001f, 0.042f) else 0.016f
        if (highRateBoostSec > 0f) {
            highRateBoostSec = (highRateBoostSec - safeDt).coerceAtLeast(0f)
        }

        val slowEase = (safeDt * 2.1f).coerceIn(0f, 1f)
        val targetWinter = if (season == RecommenderSeason.WINTER) 1f else 0f
        smoothWinterBlend += (targetWinter - smoothWinterBlend) * (safeDt * 2.6f).coerceIn(0f, 1f)
        smoothWarmth += ((if (warmth.isFinite()) warmth else 0.5f).coerceIn(0f, 1f) - smoothWarmth) * slowEase
        smoothPace += ((if (pace.isFinite()) pace else 0.5f).coerceIn(0f, 1f) - smoothPace) * slowEase
        smoothGathering += ((if (isGathering) 1f else 0f) - smoothGathering) * (safeDt * 2.4f).coerceIn(0f, 1f)

        if (SeasonalBotanicalAtlas.getOrPreload() != null) {
            smoothAtlasAlpha = (smoothAtlasAlpha + safeDt * 4.5f).coerceAtMost(1f)
        }

        if (posterAccentColor != null) {
            smoothAccentR += (posterAccentColor.red - smoothAccentR) * (safeDt * 1.6f).coerceIn(0f, 1f)
            smoothAccentG += (posterAccentColor.green - smoothAccentG) * (safeDt * 1.6f).coerceIn(0f, 1f)
            smoothAccentB += (posterAccentColor.blue - smoothAccentB) * (safeDt * 1.6f).coerceIn(0f, 1f)
            smoothAccentMix += (1f - smoothAccentMix) * (safeDt * 1.5f).coerceIn(0f, 1f)
        } else {
            smoothAccentMix += (0f - smoothAccentMix) * (safeDt * 1.6f).coerceIn(0f, 1f)
        }

        val timeRate = 0.34 + smoothPace * 0.22 + smoothGathering * 0.34
        elapsedSec += safeDt.toDouble() * timeRate
        val t = elapsedSec

        // 1. Irregular natural gust state machine (stays at calm 60fps when triggered automatically)
        var gustEnvelope = 0f
        if (!compactMode) {
            if (gustActive) {
                gustAgeSec += safeDt
                val u = (gustAgeSec / gustDurationSec).coerceIn(0f, 1f)
                if (u >= 1f) {
                    gustActive = false
                    gustCooldownSec = if (isGathering) rand(0.9f, 1.8f) else rand(2.2f, 5.2f)
                } else {
                    val rise = if (u < 0.28f) (u / 0.28f).pow(0.70f) else (1f - (u - 0.28f) / 0.72f).pow(1.55f)
                    val turbulence = 0.78f + 0.28f * sin(u * 6.5 + t * 1.1).toFloat()
                    gustEnvelope = (rise * turbulence * gustPeakStrength).coerceIn(0f, 1.6f)

                    val frontSpeed = 0.42f + 0.28f * gustPeakStrength + 0.16f * sin(u * 9.0).toFloat()
                    gustFrontX += gustDirSign * frontSpeed * safeDt

                    if (gustEnvelope > 0.42f && rand01() < safeDt * 5.0f) {
                        spawnWindMote(
                            nx = (gustFrontX + rand(-0.12f, 0.12f)).coerceIn(0f, 1f),
                            ny = rand(0.06f, 0.78f),
                            vx = gustDirSign * rand(0.10f, 0.24f) * gustEnvelope,
                            vy = gustTiltY * 0.10f + rand(-0.04f, 0.04f)
                        )
                    }
                }
            } else {
                gustCooldownSec -= safeDt * (1f + smoothPace * 0.45f + smoothGathering * 1.1f)
                if (gustCooldownSec <= 0f) {
                    val dir = if (rand01() < 0.76f) -1f else 1f
                    triggerSweepGust(
                        intensity = if (isGathering) rand(0.75f, 1.25f) else rand(0.50f, 1.15f),
                        directionSign = dir,
                        boostFrameRate = false
                    )
                }
            }
        }

        val slowMeander = sin(t * 0.24 + cos(t * 0.14) * 0.6).toFloat()
        val targetAmbientX = slowMeander * 0.20f + gustDirSign * gustEnvelope * 0.92f
        val targetAmbientY = gustTiltY * gustEnvelope * 0.35f
        currentAmbientWindX += (targetAmbientX - currentAmbientWindX) * (safeDt * 2.4f).coerceIn(0f, 1f)
        currentAmbientWindY += (targetAmbientY - currentAmbientWindY) * (safeDt * 2.4f).coerceIn(0f, 1f)
        cumulativeWindShear += currentAmbientWindX * safeDt

        // 2. Update active user interactive vortices
        for (i in vortices.indices) {
            val v = vortices[i]
            if (v.life > 0f) {
                v.life = (v.life - safeDt).coerceAtLeast(0f)
                v.nx += v.vxNorm * safeDt * 0.18f
                v.ny += v.vyNorm * safeDt * 0.18f
                v.vxNorm *= (1f - safeDt * 1.85f).coerceAtLeast(0f)
                v.vyNorm *= (1f - safeDt * 1.85f).coerceAtLeast(0f)
            }
        }

        // 3. Update luminous atmospheric pollen / frost motes via fast curl wind
        for (i in motes.indices) {
            val m = motes[i]
            if (m.life > 0f) {
                m.life = (m.life - safeDt).coerceAtLeast(0f)
                OrganicNoise.sampleFastCurlWind(m.nx.toDouble() + m.seed * 0.02, m.ny.toDouble(), t * 0.45, 0.9, curlBuf)
                m.nx += (m.vx + currentAmbientWindX * 0.10f + curlBuf[0] * 0.045f) * safeDt
                m.ny += (m.vy + currentAmbientWindY * 0.06f + curlBuf[1] * 0.035f) * safeDt
                m.vx *= (1f - safeDt * 1.2f).coerceAtLeast(0f)
                m.vy *= (1f - safeDt * 1.2f).coerceAtLeast(0f)
            }
        }

        // 4. Update all forked boughs & child twigs with independent wind + turbulence physics
        for (i in 0 until boughs.size) {
            val b = boughs[i]
            val boughMidX = if (b.spineX[b.steps / 2] > 0f) {
                (b.spineX[b.steps / 2] / lastViewportW.coerceAtLeast(1f)).coerceIn(0f, 1f)
            } else {
                b.rootNormX.coerceIn(0f, 1f)
            }
            val boughMidY = if (b.spineY[b.steps / 2] > 0f) {
                (b.spineY[b.steps / 2] / lastViewportH.coerceAtLeast(1f)).coerceIn(0f, 1f)
            } else {
                b.rootNormY.coerceIn(0f, 1f)
            }

            val frontDist = abs(boughMidX - gustFrontX)
            val localGust = if (gustActive && frontDist < gustFrontWidth) {
                (1f - frontDist / gustFrontWidth).pow(1.4f) * gustEnvelope * gustDirSign
            } else {
                0f
            }

            var vortexForce = 0f
            for (vi in vortices.indices) {
                val v = vortices[vi]
                if (v.life <= 0.02f) continue
                val d = hypot(boughMidX - v.nx, boughMidY - v.ny)
                if (d < v.radiusNorm * 1.45f) {
                    val f = (1f - d / (v.radiusNorm * 1.45f)).pow(1.3f) * (v.life / v.maxLife)
                    vortexForce += (v.vxNorm * 0.22f + v.vyNorm * 0.10f) * f
                }
            }

            OrganicNoise.sampleFastCurlWind(
                nx = b.noiseOffsetX * 0.05 + boughMidX * 0.6,
                ny = b.noiseOffsetY * 0.05 + boughMidY * 0.6,
                t = t * 0.26,
                swirlStrength = 0.75,
                out = curlBuf
            )
            val organicNoise = (curlBuf[0] * 0.75f).coerceIn(-1f, 1f)

            val maxBend = if (b.canopyRowFrac >= 0f) 0.16f else 0.20f
            val targetAngle = (
                organicNoise * (0.065f + smoothPace * 0.035f + smoothGathering * 0.05f) +
                    localGust * (if (b.canopyRowFrac >= 0f) 0.10f else 0.15f) +
                    vortexForce * (if (b.canopyRowFrac >= 0f) 0.14f else 0.20f)
                ) * b.weightInertia

            val stiffness = (14.5f / b.weightInertia.coerceAtLeast(0.6f)).coerceIn(9f, 22f)
            val damping = 3.6f
            val acc = (targetAngle - b.windAngRad) * stiffness - b.windAngVel * damping
            b.windAngVel += acc * safeDt
            b.windAngRad = (b.windAngRad + b.windAngVel * safeDt).coerceIn(-maxBend, maxBend)

            val targetSec = (curlBuf[1] * 0.03f * b.weightInertia).coerceIn(-0.045f, 0.045f)
            b.secAngRad += (targetSec - b.secAngRad) * (safeDt * 2.2f).coerceIn(0f, 1f)
        }

        // 5. 2nd-order Spring-Damper Pendulum Physics + 3D Y-axis moonlight tilt for hanging cards
        for (i in 0 until 6) {
            if (!slotDragged[i]) {
                slotPullX[i] *= (1f - safeDt * 11f).coerceAtLeast(0f)
                slotPullY[i] *= (1f - safeDt * 11f).coerceAtLeast(0f)

                val anchor = hangingAnchors[i]
                val sx = if (anchor.active) (anchor.branchX / lastViewportW.coerceAtLeast(1f)).coerceIn(0f, 1f) else (0.2f + (i % 3) * 0.3f)
                val sy = if (anchor.active) (anchor.branchY / lastViewportH.coerceAtLeast(1f)).coerceIn(0f, 1f) else 0.25f

                val frontDist = abs(sx - gustFrontX)
                val localGustX = if (gustActive && frontDist < gustFrontWidth) {
                    (1f - frontDist / gustFrontWidth).pow(1.35f) * gustEnvelope * gustDirSign
                } else {
                    0f
                }

                var vortexWindX = 0f
                for (vi in vortices.indices) {
                    val v = vortices[vi]
                    if (v.life <= 0.02f) continue
                    val d = hypot(sx - v.nx, sy - v.ny)
                    if (d < v.radiusNorm * 1.35f) {
                        val f = (1f - d / (v.radiusNorm * 1.35f)).pow(1.25f) * (v.life / v.maxLife)
                        vortexWindX += v.vxNorm * f
                    }
                }

                val ambientRipple = (sin(t * 0.85 + i * 2.17 + sy * 3.1) * 0.65 +
                    cos(t * 1.38 - i * 1.43) * 0.35).toFloat() *
                    (0.042f + smoothPace * 0.025f + smoothGathering * 0.04f)

                val windTorque = -(localGustX * 1.50f + vortexWindX * 1.95f) + ambientRipple * 3.2f
                val w2 = slotOmega[i] * slotOmega[i]
                val angAcc = -w2 * slotPendAng[i] - slotDamp[i] * slotPendVel[i] + windTorque
                slotPendVel[i] += angAcc * safeDt
                slotPendAng[i] = (slotPendAng[i] + slotPendVel[i] * safeDt).coerceIn(-0.36f, 0.36f)

                val targetTiltY = (-slotPendVel[i] * 4.5f).coerceIn(-11.5f, 11.5f)
                slotTiltY[i] += (targetTiltY - slotTiltY[i]) * (safeDt * 7.5f).coerceIn(0f, 1f)
            }
        }

        // 6. Update falling Sakura petals & Winter snow via fast curl wind
        for (i in 0 until particles.size) {
            val p = particles[i]
            p.age += safeDt
            if (p.age >= p.maxAge || p.ny > 1.12f || p.nx < -0.18f || p.nx > 1.18f) {
                respawnParticle(p)
                continue
            }
            OrganicNoise.sampleFastCurlWind(
                nx = p.nx.toDouble() + p.seed * 0.013,
                ny = p.ny.toDouble(),
                t = t * 0.36,
                swirlStrength = 1.05 + smoothGathering * 0.60 + abs(currentAmbientWindX) * 0.65,
                out = curlBuf
            )
            val pFrontDist = abs(p.nx - gustFrontX)
            val pGust = if (gustActive && pFrontDist < gustFrontWidth) {
                (1f - pFrontDist / gustFrontWidth) * gustEnvelope * gustDirSign * 0.16f
            } else {
                0f
            }

            val depthMult = when (p.depthLayer) {
                0 -> 0.62f
                1 -> 1.0f
                else -> 1.38f
            }
            val lateralMult = 1.0f - smoothWinterBlend * 0.25f
            val vx = ((currentAmbientWindX * 0.095f + pGust) * lateralMult + curlBuf[0] * (0.036f + smoothPace * 0.015f)) * depthMult + p.vxExtra
            val vy = p.fallSpeed * (0.82f + smoothPace * 0.30f) + currentAmbientWindY * 0.04f + curlBuf[1] * 0.020f + p.vyExtra

            p.nx += vx * safeDt
            p.ny += vy * safeDt
            p.vxExtra *= (1f - safeDt * 1.65f).coerceAtLeast(0f)
            p.vyExtra *= (1f - safeDt * 1.65f).coerceAtLeast(0f)
            p.rollDeg += (p.rollSpeed + (vx * 240f)) * safeDt
            p.pitchRad += (p.pitchSpeed + abs(vx) * 2.5f) * safeDt
        }
    }

    private fun respawnParticle(p: FallingParticle) {
        p.age = 0f
        p.maxAge = rand(12f, 24f)
        p.vxExtra = 0f
        p.vyExtra = 0f
        if (rand01() > 0.34f) {
            p.nx = rand(0.02f, 1.08f)
            p.ny = rand(-0.08f, 0.04f)
        } else if (gustDirSign < 0f) {
            p.nx = rand(0.95f, 1.10f)
            p.ny = rand(-0.04f, 0.65f)
        } else {
            p.nx = rand(-0.10f, 0.05f)
            p.ny = rand(-0.04f, 0.65f)
        }
        p.rollDeg = rand(0f, 360f)
        p.rollSpeed = rand(-34f, 34f)
        p.pitchRad = rand(0f, (2.0 * PI).toFloat())
    }

    fun currentAtmosphereTint(): Color {
        val sakuraTint = lerp(Color(0xFF6B4158), Color(0xFFD69CB0), 0.35f + smoothWarmth * 0.45f)
        val winterTint = lerp(Color(0xFF436582), Color(0xFFA9CCE4), 0.35f + smoothWarmth * 0.45f)
        var base = lerp(sakuraTint, winterTint, smoothWinterBlend)
        if (smoothAccentMix > 0.01f) {
            base = lerp(base, Color(smoothAccentR, smoothAccentG, smoothAccentB, 1f), smoothAccentMix * 0.36f)
        }
        return base
    }

    fun currentBaseSky(isAmoled: Boolean): Color {
        val sakuraSky = if (isAmoled) Color(0xFF050408) else Color(0xFF09070E)
        val winterSky = if (isAmoled) Color(0xFF03060B) else Color(0xFF060B12)
        return lerp(sakuraSky, winterSky, smoothWinterBlend)
    }

    fun currentWindShear(): Float = cumulativeWindShear

    private fun resolveBalancedSlotIndices(count: Int) {
        when (count) {
            1 -> { activeSlotMap[0] = 1 }
            2 -> { activeSlotMap[0] = 0; activeSlotMap[1] = 2 }
            3 -> { activeSlotMap[0] = 0; activeSlotMap[1] = 1; activeSlotMap[2] = 2 }
            4 -> { activeSlotMap[0] = 0; activeSlotMap[1] = 2; activeSlotMap[2] = 3; activeSlotMap[3] = 5 }
            5 -> { activeSlotMap[0] = 0; activeSlotMap[1] = 1; activeSlotMap[2] = 2; activeSlotMap[3] = 3; activeSlotMap[4] = 5 }
            else -> {
                for (i in 0 until 6) activeSlotMap[i] = i
            }
        }
    }

    private fun updateWeldedHangingAnchors(
        density: Float,
        pickCount: Int,
        reduceMotion: Boolean
    ) {
        val count = pickCount.coerceIn(0, 6)
        if (count == 0 || hostAttachments.size < 6) {
            for (i in 0 until 6) hangingAnchors[i].active = false
            return
        }
        resolveBalancedSlotIndices(count)

        for (i in 0 until 6) {
            val anchor = hangingAnchors[i]
            if (i >= count) {
                anchor.active = false
                continue
            }
            val host = hostAttachments[activeSlotMap[i]]
            val b = host.bough
            val idxF = host.attachT * b.steps
            val idx0 = idxF.toInt().coerceIn(0, b.steps - 1)
            val frac = (idxF - idx0).coerceIn(0f, 1f)

            val bx = b.spineX[idx0] + (b.spineX[idx0 + 1] - b.spineX[idx0]) * frac
            val by = b.spineY[idx0] + (b.spineY[idx0 + 1] - b.spineY[idx0]) * frac

            val pend = if (reduceMotion) 0f else slotPendAng[i]
            val stemPx = host.stemDp * density
            val pullX = if (reduceMotion) 0f else slotPullX[i]
            val pullY = if (reduceMotion) 0f else slotPullY[i]

            anchor.active = true
            anchor.branchX = bx
            anchor.branchY = by
            anchor.hookX = bx - sin(pend) * stemPx + pullX
            anchor.hookY = by + cos(pend) * stemPx + pullY
            anchor.swayDeg = (pend * 180.0 / PI).toFloat().coerceIn(-21f, 21f)
            anchor.tiltYDeg = if (reduceMotion) 0f else slotTiltY[i]
        }
    }

    /**
     * Renders the sky fill, cached moonlight wash, and two cross-drifting seamless mist layers
     * in pure pre-allocated native Canvas calls (< 0.2ms, zero runtime shaders).
     */
    fun drawSkyAndMist(
        scope: DrawScope,
        isAmoled: Boolean,
        isGathering: Boolean,
        reduceMotion: Boolean
    ) {
        val w = scope.size.width
        val h = scope.size.height
        if (w <= 1f || h <= 1f) return

        val skyArgb = currentBaseSky(isAmoled).toArgb()
        val tint = currentAtmosphereTint()
        val tintRgbArgb = tint.copy(alpha = 1f).toArgb()
        val moonAlpha = if (isGathering) 0.25f else 0.16f
        val moonAlphaByte = (moonAlpha * 255f).toInt().coerceIn(0, 255)
        val quantMoonRgb = quantizeArgb(tintRgbArgb)

        val tex = SeasonalBotanicalAtlas.getOrPreload()
        val t = if (reduceMotion) 31.419f else elapsedSec.toFloat()

        scope.drawIntoCanvas { composeCanvas ->
            val canvas = composeCanvas.nativeCanvas
            canvas.drawColor(skyArgb)

            // Upper-right soft moonlight radial wash
            if (moonShader == null ||
                abs(w - lastMoonW) > 1f ||
                abs(h - lastMoonH) > 1f ||
                quantMoonRgb != lastMoonTintArgb ||
                abs(moonAlphaByte - lastMoonAlphaByte) > 2
            ) {
                lastMoonW = w
                lastMoonH = h
                lastMoonTintArgb = quantMoonRgb
                lastMoonAlphaByte = moonAlphaByte
                moonColors[0] = (quantMoonRgb and 0x00FFFFFF) or (moonAlphaByte shl 24)
                moonColors[1] = android.graphics.Color.TRANSPARENT
                val radius = max(w, h) * 0.78f
                moonShader = RadialGradient(
                    w * 0.72f,
                    h * 0.22f,
                    radius,
                    moonColors,
                    null,
                    Shader.TileMode.CLAMP
                )
                moonPaint.shader = moonShader
            }

            val driftX = if (reduceMotion) 0f else sin(t * 0.13f) * (w * 0.045f)
            val driftY = if (reduceMotion) 0f else cos(t * 0.10f) * (h * 0.032f)
            moonMatrix.reset()
            moonMatrix.setTranslate(driftX, driftY)
            moonShader?.setLocalMatrix(moonMatrix)
            canvas.drawRect(0f, 0f, w, h, moonPaint)

            // Two cross-drifting layered seamless mist passes
            if (tex != null && smoothAtlasAlpha > 0.01f) {
                val mistBmp = tex.twilightMist
                if (mistBmp !== lastMistTex) {
                    lastMistTex = mistBmp
                    mistShader = BitmapShader(mistBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
                }
                val shader = mistShader ?: return@drawIntoCanvas
                if (quantMoonRgb != lastMistTintArgb || cachedMistFilter == null) {
                    lastMistTintArgb = quantMoonRgb
                    cachedMistFilter = PorterDuffColorFilter(quantMoonRgb, PorterDuff.Mode.SRC_IN)
                }
                mistPaint.shader = shader
                mistPaint.colorFilter = cachedMistFilter

                val density = scope.density
                val invBmpW = 1f / mistBmp.width.toFloat().coerceAtLeast(1f)
                val invBmpH = 1f / mistBmp.height.toFloat().coerceAtLeast(1f)

                val alpha1 = ((if (isGathering) 0.24f else 0.15f) * smoothAtlasAlpha * 255f).toInt().coerceIn(0, 255)
                if (alpha1 > 1) {
                    mistPaint.alpha = alpha1
                    mistMatrix.reset()
                    mistMatrix.setScale(w * 1.15f * invBmpW, h * 0.78f * invBmpH)
                    mistMatrix.postTranslate(
                        (t * 10f + cumulativeWindShear * 28f) * density,
                        (-t * 5.5f) * density
                    )
                    shader.setLocalMatrix(mistMatrix)
                    canvas.drawRect(0f, 0f, w, h, mistPaint)
                }

                val alpha2 = ((if (isGathering) 0.17f else 0.10f) * smoothAtlasAlpha * 255f).toInt().coerceIn(0, 255)
                if (alpha2 > 1) {
                    mistPaint.alpha = alpha2
                    mistMatrix.reset()
                    mistMatrix.setScale(w * 0.85f * invBmpW, h * 0.62f * invBmpH)
                    mistMatrix.postTranslate(
                        (-t * 7.5f + cumulativeWindShear * 18f) * density,
                        (t * 4.2f) * density
                    )
                    shader.setLocalMatrix(mistMatrix)
                    canvas.drawRect(0f, 0f, w, h, mistPaint)
                }
            }
        }
    }

    private fun quantizeArgb(argb: Int): Int {
        val r = ((argb ushr 16) and 0xFF) and 0xFC
        val g = ((argb ushr 8) and 0xFF) and 0xFC
        val b = (argb and 0xFF) and 0xFC
        return (argb and (0xFF shl 24)) or (r shl 16) or (g shl 8) or b
    }

    fun drawScene(
        scope: DrawScope,
        tiltOffset: Offset,
        reduceMotion: Boolean,
        hangingPickCount: Int = 0,
        focusedPickIndex: Int = -1,
        canopyTopPx: Float = 0f,
        canopyBottomPx: Float = 0f
    ) {
        val w = scope.size.width
        val h = scope.size.height
        if (w <= 1f || h <= 1f) return
        lastViewportW = w
        lastViewportH = h

        val tex = SeasonalBotanicalAtlas.getOrPreload() ?: return
        if (smoothAtlasAlpha <= 0.01f) return

        val minDim = min(w, h)
        val density = scope.density

        val resolvedTop = if (canopyBottomPx > canopyTopPx) canopyTopPx else h * 0.045f
        val resolvedBottom = if (canopyBottomPx > canopyTopPx) canopyBottomPx else h * 0.54f
        val canopyH = (resolvedBottom - resolvedTop).coerceAtLeast(160f * density)

        // 1. Evaluate all bough spines (parent-before-child so child twigs weld onto parent joints)
        for (i in 0 until boughs.size) {
            val b = boughs[i]
            val startX: Float
            val startY: Float
            val startAngle: Float
            val parent = b.parent
            if (parent == null) {
                val parallax = when (b.layer) {
                    0 -> 4f * density
                    1 -> 9f * density
                    else -> 15f * density
                } * if (reduceMotion || compactMode) 0f else 1f

                startX = b.rootNormX * w + tiltOffset.x * parallax
                val baseY = if (b.canopyRowFrac >= 0f) {
                    resolvedTop + b.canopyRowFrac * canopyH
                } else {
                    b.rootNormY * h
                }
                startY = baseY + tiltOffset.y * parallax
                startAngle = b.baseAngleRad
            } else {
                val pIdxF = b.parentAttachT * parent.steps
                val pIdx0 = pIdxF.toInt().coerceIn(0, parent.steps - 1)
                val pFrac = (pIdxF - pIdx0).coerceIn(0f, 1f)
                startX = parent.spineX[pIdx0] + (parent.spineX[pIdx0 + 1] - parent.spineX[pIdx0]) * pFrac
                startY = parent.spineY[pIdx0] + (parent.spineY[pIdx0 + 1] - parent.spineY[pIdx0]) * pFrac
                startAngle = parent.spineAngle[pIdx0] + (parent.spineAngle[pIdx0 + 1] - parent.spineAngle[pIdx0]) * pFrac + b.baseAngleRad
            }

            val refDim = if (b.useWidthForLength) w else minDim
            val totalLen = b.lengthNorm * refDim * (0.25f + 0.75f * b.growth)
            val stepLen = totalLen / b.steps.toFloat()

            var curX = startX
            var curY = startY
            b.spineX[0] = curX
            b.spineY[0] = curY
            b.spineAngle[0] = startAngle

            val windAmt = if (reduceMotion) 0f else b.windAngRad
            val secAmt = if (reduceMotion) 0f else b.secAngRad

            for (s in 1..b.steps) {
                val u = s.toFloat() / b.steps.toFloat()
                val liveBend = (windAmt * (u * u) + secAmt * (u * u * u)).coerceIn(-0.24f, 0.24f)
                val gnarledWave = b.organicSwayWave * sin(u * PI.toFloat() * 1.45f)
                val angle = startAngle +
                    b.curvatureArcRad * u +
                    gnarledWave +
                    liveBend
                curX += cos(angle) * stepLen
                curY += sin(angle) * stepLen
                b.spineX[s] = curX
                b.spineY[s] = curY
                b.spineAngle[s] = angle
            }
        }

        // 2. Sample welded filament roots directly from the live evaluated host bough spines
        updateWeldedHangingAnchors(
            density = density,
            pickCount = hangingPickCount,
            reduceMotion = reduceMotion
        )

        scope.drawIntoCanvas { composeCanvas ->
            val native = composeCanvas.nativeCanvas

            // Layer 0 particles behind boughs
            drawParticlesForLayers(native, w, h, density, tiltOffset, reduceMotion, tex, layerFilter = 0)

            // Forked wood limbs + independent fluttering clusters (Layers 0 -> 1 -> 2) & Layer 1 filaments
            for (targetLayer in 0..2) {
                for (i in 0 until boughs.size) {
                    val b = boughs[i]
                    if (b.layer != targetLayer || b.visibility <= 0.02f) continue
                    drawBoughWood(native, b, density, tex)
                }
                for (i in 0 until boughs.size) {
                    val b = boughs[i]
                    if (b.layer != targetLayer || b.visibility <= 0.02f) continue
                    drawBoughClusters(native, b, w, density, reduceMotion, tex)
                }
                if (targetLayer == 1) {
                    if (hangingPickCount > 0) {
                        drawHangingFilaments(native, density, hangingPickCount, focusedPickIndex)
                    }
                    drawParticlesForLayers(native, w, h, density, tiltOffset, reduceMotion, tex, layerFilter = 1)
                }
            }

            if (!compactMode && !reduceMotion) {
                drawWindMotes(native, w, h, density)
            }

            // Foreground near-lens bokeh petals & snowflakes
            drawParticlesForLayers(native, w, h, density, tiltOffset, reduceMotion, tex, layerFilter = 2)
        }
    }

    private fun drawBoughWood(
        canvas: android.graphics.Canvas,
        b: TexturedBough,
        density: Float,
        tex: SeasonalBotanicalAtlas.Textures
    ) {
        val layerAlpha = when (b.layer) {
            0 -> 0.56f
            1 -> 0.96f
            else -> 0.94f
        } * b.visibility * smoothAtlasAlpha
        if (layerAlpha <= 0.02f) return

        val steps = b.steps
        val baseHalfW = b.baseWidthDp * density * 0.5f
        val tipHalfW = max(0.85f * density, baseHalfW * 0.16f)

        for (s in 0..steps) {
            val prev = (s - 1).coerceAtLeast(0)
            val next = (s + 1).coerceAtMost(steps)
            val tx = b.spineX[next] - b.spineX[prev]
            val ty = b.spineY[next] - b.spineY[prev]
            val len = hypot(tx, ty).coerceAtLeast(0.001f)
            val nx = -ty / len
            val ny = tx / len
            val u = s.toFloat() / steps.toFloat()
            val knotRipple = 1f + 0.12f * sin(u * PI.toFloat() * 3.2f)
            val hw = (tipHalfW + (baseHalfW - tipHalfW) * (1f - u) * (1f - u * 0.22f)) * knotRipple
            b.leftX[s] = b.spineX[s] - nx * hw
            b.leftY[s] = b.spineY[s] - ny * hw
            b.rightX[s] = b.spineX[s] + nx * hw
            b.rightY[s] = b.spineY[s] + ny * hw
        }

        barkPath.reset()
        barkPath.moveTo(b.leftX[0], b.leftY[0])
        for (s in 1..steps) barkPath.lineTo(b.leftX[s], b.leftY[s])
        barkPath.lineTo(b.spineX[steps], b.spineY[steps])
        for (s in steps downTo 0) barkPath.lineTo(b.rightX[s], b.rightY[s])
        barkPath.close()

        val winRatio = smoothWinterBlend.coerceIn(0f, 1f)
        val sakRatio = 1f - winRatio

        if (b.layer == 1 && b.depth == 0) {
            // Subtle shadow under thick gnarled Layer-1 trunks for crisp 3D depth over twilight sky
            shadowWoodPaint.color = android.graphics.Color.argb((46f * layerAlpha).toInt().coerceIn(0, 255), 2, 4, 8)
            canvas.save()
            canvas.translate(1.5f * density, 3.2f * density)
            canvas.drawPath(barkPath, shadowWoodPaint)
            canvas.restore()

            val rotDeg = Math.toDegrees(b.baseAngleRad.toDouble()).toFloat()
            barkMatrix.reset()
            barkMatrix.postRotate(rotDeg)
            barkMatrix.postTranslate(b.spineX[0], b.spineY[0])

            if (sakRatio > 0.02f) {
                tex.sakuraBarkShader.setLocalMatrix(barkMatrix)
                barkShaderPaint.shader = tex.sakuraBarkShader
                barkShaderPaint.alpha = (sakRatio * layerAlpha * 255f).toInt().coerceIn(0, 255)
                canvas.drawPath(barkPath, barkShaderPaint)
            }
            if (winRatio > 0.02f) {
                tex.winterBarkShader.setLocalMatrix(barkMatrix)
                barkShaderPaint.shader = tex.winterBarkShader
                barkShaderPaint.alpha = (winRatio * layerAlpha * 255f).toInt().coerceIn(0, 255)
                canvas.drawPath(barkPath, barkShaderPaint)
            }

            // Trace screen-upper 72% trunk edge for subtle rose moonlight kiss (Sakura) or snow blanket (Winter)
            val midIdx = steps / 2
            val useLeftTop = b.leftY[midIdx] <= b.rightY[midIdx]
            val upperX = if (useLeftTop) b.leftX else b.rightX
            val upperY = if (useLeftTop) b.leftY else b.rightY
            val rimEnd = (steps * 0.72f).toInt().coerceIn(2, steps)
            val liftPx = 0.55f * density

            rimPath.reset()
            rimPath.moveTo(upperX[0], upperY[0] - liftPx)
            for (s in 1..rimEnd) {
                rimPath.lineTo(upperX[s], upperY[s] - liftPx)
            }

            if (sakRatio > 0.02f) {
                rimWoodPaint.strokeWidth = 1.05f * density
                rimWoodPaint.color = android.graphics.Color.argb(
                    (46f * sakRatio * layerAlpha).toInt().coerceIn(0, 255),
                    244, 194, 214
                )
                canvas.drawPath(rimPath, rimWoodPaint)
            }
            if (winRatio > 0.02f) {
                // Soft sculpted glacier-blue underside + crisp moonlit snow ridge along trunk top
                rimWoodPaint.strokeWidth = 2.8f * density
                rimWoodPaint.color = android.graphics.Color.argb(
                    (110f * winRatio * layerAlpha).toInt().coerceIn(0, 255),
                    148, 190, 224
                )
                canvas.drawPath(rimPath, rimWoodPaint)

                rimWoodPaint.strokeWidth = 1.65f * density
                rimWoodPaint.color = android.graphics.Color.argb(
                    (195f * winRatio * layerAlpha).toInt().coerceIn(0, 255),
                    236, 246, 255
                )
                canvas.save()
                canvas.translate(0f, -0.55f * density)
                canvas.drawPath(rimPath, rimWoodPaint)
                canvas.restore()
            }
        } else {
            // Single-pass rich dark wood fill for child twigs & Layer 0/2 branches
            val wr = (44f + (30f - 44f) * winRatio).toInt().coerceIn(0, 255)
            val wg = (27f + (40f - 27f) * winRatio).toInt().coerceIn(0, 255)
            val wb = (35f + (52f - 35f) * winRatio).toInt().coerceIn(0, 255)
            solidWoodPaint.color = android.graphics.Color.argb(
                (layerAlpha * 255f).toInt().coerceIn(0, 255),
                wr, wg, wb
            )
            canvas.drawPath(barkPath, solidWoodPaint)
        }
    }

    private fun drawBoughClusters(
        canvas: android.graphics.Canvas,
        b: TexturedBough,
        w: Float,
        density: Float,
        reduceMotion: Boolean,
        tex: SeasonalBotanicalAtlas.Textures
    ) {
        if (b.clusters.isEmpty()) return
        val baseClusterAlpha = when (b.layer) {
            0 -> 0.54f
            1 -> 0.96f
            else -> 0.94f
        } * b.visibility * smoothAtlasAlpha
        if (baseClusterAlpha <= 0.02f) return

        val sakuraAlpha = ((1f - smoothWinterBlend) * baseClusterAlpha).coerceIn(0f, 1f)
        val winterAlpha = (smoothWinterBlend * baseClusterAlpha).coerceIn(0f, 1f)

        val layerScaleBase = when (b.layer) {
            0 -> 0.62f
            1 -> 0.92f
            else -> 1.00f
        } * (density / 3.05f).coerceIn(0.72f, 1.38f) * (w / 1080f).coerceIn(0.86f, 1.32f)

        val t = elapsedSec
        val steps = b.steps

        for (i in 0 until b.clusters.size) {
            val c = b.clusters[i]
            val idxF = c.t * steps
            val idx0 = idxF.toInt().coerceIn(0, steps - 1)
            val frac = (idxF - idx0).coerceIn(0f, 1f)

            val px = b.spineX[idx0] + (b.spineX[idx0 + 1] - b.spineX[idx0]) * frac
            val py = b.spineY[idx0] + (b.spineY[idx0 + 1] - b.spineY[idx0]) * frac
            val ang = b.spineAngle[idx0] + (b.spineAngle[idx0 + 1] - b.spineAngle[idx0]) * frac
            val nx = -sin(ang)
            val ny = cos(ang)

            val cx = px + nx * (c.offsetPerpDp * density)
            val cy = py + ny * (c.offsetPerpDp * density)
            val flutter = if (reduceMotion) 0f else (b.windAngVel * 12f + sin(t * 1.45 + c.phase).toFloat() * 5.0f)
            val scale = c.scale * layerScaleBase

            if (sakuraAlpha > 0.02f) {
                val bmp = tex.sakuraClusters[c.variant % tex.sakuraClusters.size]
                val sakuraRotDeg = (ang * 180.0 / PI).toFloat() + c.sakuraRotOffset + flutter
                bitmapPaint.alpha = (sakuraAlpha * 255f).toInt().coerceIn(0, 255)
                drawMatrix.reset()
                drawMatrix.postTranslate(-bmp.width * 0.5f, -bmp.height * 0.5f)
                drawMatrix.postScale(scale, scale)
                drawMatrix.postRotate(sakuraRotDeg)
                drawMatrix.postTranslate(cx, cy)
                canvas.drawBitmap(bmp, drawMatrix, bitmapPaint)
            }

            if (winterAlpha > 0.02f) {
                val bmp = tex.winterClusters[c.variant % tex.winterClusters.size]
                // Keep Winter snow drifts gravity-upright (never spun upside down!) with natural bough slope
                val winterTiltDeg = (sin(ang) * cos(ang) * 30f + c.winterTiltOffset + flutter * 0.65f).coerceIn(-22f, 22f)
                bitmapPaint.alpha = (winterAlpha * 255f).toInt().coerceIn(0, 255)
                drawMatrix.reset()
                drawMatrix.postTranslate(-bmp.width * 0.5f, -bmp.height * 0.5f)
                drawMatrix.postScale(scale * 1.12f, scale * 1.00f)
                drawMatrix.postRotate(winterTiltDeg)
                drawMatrix.postTranslate(cx, cy)
                canvas.drawBitmap(bmp, drawMatrix, bitmapPaint)
            }
        }
    }

    private fun drawWindMotes(
        canvas: android.graphics.Canvas,
        w: Float,
        h: Float,
        density: Float
    ) {
        val isWinter = smoothWinterBlend > 0.5f
        val rCol = if (isWinter) 212 else 255
        val gCol = if (isWinter) 236 else 224
        val bCol = if (isWinter) 255 else 235

        for (i in motes.indices) {
            val m = motes[i]
            if (m.life <= 0.02f) continue
            val u = 1f - (m.life / m.maxLife).coerceIn(0f, 1f)
            val env = sin(u * PI.toFloat()).coerceIn(0f, 1f)
            val cx = m.nx * w
            val cy = m.ny * h
            val rPx = m.sizeDp * density

            motePaint.color = android.graphics.Color.argb((env * 30f * smoothAtlasAlpha).toInt().coerceIn(0, 255), rCol, gCol, bCol)
            canvas.drawCircle(cx, cy, rPx * 2.4f, motePaint)
            motePaint.color = android.graphics.Color.argb((env * 125f * smoothAtlasAlpha).toInt().coerceIn(0, 255), 255, 252, 254)
            canvas.drawCircle(cx, cy, rPx * 0.65f, motePaint)
        }
    }

    private fun drawHangingFilaments(
        canvas: android.graphics.Canvas,
        density: Float,
        pickCount: Int,
        focusedIndex: Int
    ) {
        val count = pickCount.coerceIn(0, 6)
        val isWinter = smoothWinterBlend > 0.5f
        val rCol = if (isWinter) 214 else 250
        val gCol = if (isWinter) 236 else 218
        val bCol = if (isWinter) 254 else 228

        for (i in 0 until count) {
            val anchor = hangingAnchors[i]
            if (!anchor.active) continue
            val isFocused = i == focusedIndex

            val midX = (anchor.branchX + anchor.hookX) * 0.5f - (anchor.swayDeg * 0.30f * density)
            val midY = (anchor.branchY + anchor.hookY) * 0.5f
            stemPath.reset()
            stemPath.moveTo(anchor.branchX, anchor.branchY)
            stemPath.quadTo(midX, midY, anchor.hookX, anchor.hookY)

            stemPaint.strokeWidth = (if (isFocused) 1.35f else 0.9f) * density
            stemPaint.color = android.graphics.Color.argb(if (isFocused) 195 else 112, rCol, gCol, bCol)
            canvas.drawPath(stemPath, stemPaint)

            knotPaint.color = android.graphics.Color.argb(if (isFocused) 240 else 155, 248, 244, 248)
            canvas.drawCircle(anchor.branchX, anchor.branchY, (if (isFocused) 2.4f else 1.8f) * density, knotPaint)
            canvas.drawCircle(anchor.hookX, anchor.hookY, (if (isFocused) 2.1f else 1.5f) * density, knotPaint)
        }
    }

    private fun drawParticlesForLayers(
        canvas: android.graphics.Canvas,
        w: Float,
        h: Float,
        density: Float,
        tiltOffset: Offset,
        reduceMotion: Boolean,
        tex: SeasonalBotanicalAtlas.Textures,
        layerFilter: Int
    ) {
        val sakuraAlphaMult = (1f - smoothWinterBlend) * smoothAtlasAlpha
        val winterAlphaMult = smoothWinterBlend * smoothAtlasAlpha

        for (i in 0 until particles.size) {
            val p = particles[i]
            if (p.depthLayer != layerFilter) continue

            val u = (p.age / p.maxAge).coerceIn(0f, 1f)
            val env = when {
                u < 0.14f -> smoothStep(u / 0.14f)
                u > 0.80f -> 1f - smoothStep((u - 0.80f) / 0.20f)
                else -> 1f
            }
            val baseA = (p.alphaPeak * env).coerceIn(0f, 1f)
            if (baseA <= 0.02f) continue

            val pStrength = (6f + p.depthLayer * 9f) * density * if (reduceMotion || compactMode) 0f else 1f
            val cx = p.nx * w + tiltOffset.x * pStrength
            val cy = p.ny * h + tiltOffset.y * pStrength
            val scaleUnit = p.scale * (density / 2.8f)

            if (sakuraAlphaMult > 0.02f) {
                val petalBmp = tex.sakuraPetals[p.variant % tex.sakuraPetals.size]
                val foreshortenY = 0.28f + 0.72f * abs(cos(p.pitchRad))
                val shimmer = 0.84f + 0.16f * abs(sin(p.pitchRad))
                bitmapPaint.alpha = (baseA * sakuraAlphaMult * shimmer * 255f).toInt().coerceIn(0, 255)

                drawMatrix.reset()
                drawMatrix.postTranslate(-petalBmp.width * 0.5f, -petalBmp.height * 0.5f)
                drawMatrix.postScale(scaleUnit * 0.72f, scaleUnit * 0.72f * foreshortenY)
                drawMatrix.postRotate(p.rollDeg)
                drawMatrix.postTranslate(cx, cy)
                canvas.drawBitmap(petalBmp, drawMatrix, bitmapPaint)
            }

            if (winterAlphaMult > 0.02f) {
                val snowBmp = when (p.depthLayer) {
                    0 -> tex.snowFarSpeck
                    1 -> tex.snowMidCrystal
                    else -> tex.snowNearBokeh
                }
                bitmapPaint.alpha = (baseA * winterAlphaMult * 255f).toInt().coerceIn(0, 255)

                drawMatrix.reset()
                drawMatrix.postTranslate(-snowBmp.width * 0.5f, -snowBmp.height * 0.5f)
                drawMatrix.postScale(scaleUnit * 0.78f, scaleUnit * 0.78f)
                if (p.depthLayer == 1) drawMatrix.postRotate(p.rollDeg * 0.45f)
                drawMatrix.postTranslate(cx, cy)
                canvas.drawBitmap(snowBmp, drawMatrix, bitmapPaint)
            }
        }
    }

    private fun toRad(deg: Float): Float = (deg * PI / 180.0).toFloat()

    private fun smoothStep(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }
}

/**
 * High-FPS Sakura & Winter living canopy background with adaptive 60fps calm idle cadence
 * and automatic 120fps touch burst during direct user interaction.
 */
@Composable
fun OrganicMotionBackground(
    simulation: OrganicCinemaSimulation,
    frameTick: MutableLongState,
    season: RecommenderSeason,
    warmth: Float,
    pace: Float,
    isGathering: Boolean,
    posterAccentColor: Color?,
    hangingPickCount: Int = 0,
    focusedPickIndex: Int = -1,
    canopyTopPx: Float = 0f,
    canopyBottomPx: Float = 0f,
    isAmoled: Boolean = false,
    isPaused: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val tiltLightState = LocalLiquidLightState.current

    val currentSeason by rememberUpdatedState(season)
    val currentWarmth by rememberUpdatedState(warmth)
    val currentPace by rememberUpdatedState(pace)
    val currentGathering by rememberUpdatedState(isGathering)
    val currentPosterAccent by rememberUpdatedState(posterAccentColor)
    val currentPaused by rememberUpdatedState(isPaused)

    LaunchedEffect(simulation) {
        simulation.snapSeason(currentSeason)
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(simulation, reduceMotion, lifecycleOwner) {
        if (reduceMotion) {
            simulation.snapSeason(currentSeason)
            simulation.step(0.016f, currentSeason, currentWarmth, currentPace, currentGathering, currentPosterAccent)
            frameTick.longValue++
            return@LaunchedEffect
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastDrawNanos = 0L
            val ambientIntervalNs = 16_000_000L // Steady ~60fps ambient glide; 120fps only during active interaction
            while (true) {
                if (currentPaused) {
                    lastDrawNanos = 0L
                    delay(90L)
                    continue
                }
                withFrameNanos { nowNanos ->
                    if (currentPaused) {
                        lastDrawNanos = 0L
                        return@withFrameNanos
                    }
                    val highRate = simulation.wantsHighFrameRate
                    if (lastDrawNanos == 0L || highRate || (nowNanos - lastDrawNanos) >= ambientIntervalNs) {
                        val dt = if (lastDrawNanos == 0L) 0.016f else ((nowNanos - lastDrawNanos) / 1_000_000_000.0).toFloat().coerceIn(0.004f, 0.04f)
                        lastDrawNanos = nowNanos
                        simulation.step(dt, currentSeason, currentWarmth, currentPace, currentGathering, currentPosterAccent)
                        frameTick.longValue = nowNanos
                    }
                }
            }
        }
    }

    LaunchedEffect(reduceMotion, season, warmth, pace, isGathering, posterAccentColor) {
        if (reduceMotion) {
            simulation.snapSeason(season)
            simulation.step(0.04f, season, warmth, pace, isGathering, posterAccentColor)
            frameTick.longValue++
        }
    }

    Canvas(modifier = modifier) {
        val _tick = frameTick.longValue
        if (_tick < 0L) return@Canvas

        simulation.drawSkyAndMist(
            scope = this,
            isAmoled = isAmoled,
            isGathering = currentGathering,
            reduceMotion = reduceMotion
        )

        val tilt = if (reduceMotion) Offset.Zero else tiltLightState.direction
        simulation.drawScene(
            scope = this,
            tiltOffset = tilt,
            reduceMotion = reduceMotion,
            hangingPickCount = hangingPickCount,
            focusedPickIndex = focusedPickIndex,
            canopyTopPx = canopyTopPx,
            canopyBottomPx = canopyBottomPx
        )
    }
}

@Composable
fun rememberOrganicCinemaSimulation(): OrganicCinemaSimulation {
    val context = LocalContext.current
    val isLowEnd = remember(context) {
        try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.isLowRamDevice == true
        } catch (_: Exception) {
            false
        }
    }
    return remember(isLowEnd) {
        OrganicCinemaSimulation(compactMode = false, lowEndMode = isLowEnd)
    }
}
