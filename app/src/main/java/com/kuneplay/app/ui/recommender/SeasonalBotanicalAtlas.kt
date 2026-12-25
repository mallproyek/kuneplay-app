package com.kuneplay.app.ui.recommender

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates high-detail photorealistic botanical & winter texture bitmaps ONCE on a
 * background worker thread (`Dispatchers.Default`) and caches them in memory so the
 * main UI thread NEVER stalls on frame 0 and 60/120fps rendering stays allocation-free.
 */
internal object SeasonalBotanicalAtlas {

    data class Textures(
        val sakuraBarkShader: BitmapShader,
        val winterBarkShader: BitmapShader,
        val twilightMist: Bitmap,
        val sakuraClusters: List<Bitmap>,
        val sakuraPetals: List<Bitmap>,
        val winterClusters: List<Bitmap>,
        val snowNearBokeh: Bitmap,
        val snowMidCrystal: Bitmap,
        val snowFarSpeck: Bitmap
    )

    private val buildScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var cached: Textures? = null

    @Volatile
    private var buildStarted = false

    private val _texturesFlow = MutableStateFlow<Textures?>(null)
    val texturesFlow: StateFlow<Textures?> = _texturesFlow.asStateFlow()

    /**
     * Returns cached textures immediately if ready, or triggers non-blocking background generation
     * and returns null until ready (~35ms) so Home/Search/Recommender never drop a startup frame.
     */
    fun getOrPreload(): Textures? {
        cached?.let { return it }
        preloadAsync()
        return cached
    }

    fun preloadAsync() {
        if (cached != null || buildStarted) return
        synchronized(this) {
            if (cached != null || buildStarted) return
            buildStarted = true
            buildScope.launch {
                try {
                    val built = buildTextures()
                    cached = built
                    _texturesFlow.value = built
                } catch (_: Throwable) {
                    synchronized(this@SeasonalBotanicalAtlas) {
                        buildStarted = false
                    }
                }
            }
        }
    }

    private fun buildTextures(): Textures {
        val sakuraBarkBmp = generateBarkTexture(isWinter = false)
        val winterBarkBmp = generateBarkTexture(isWinter = true)
        val sakuraBarkShader = BitmapShader(sakuraBarkBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val winterBarkShader = BitmapShader(winterBarkBmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val sakuraClusters = listOf(
            generateSakuraCluster(seed = 101, size = 224),
            generateSakuraCluster(seed = 211, size = 224),
            generateSakuraCluster(seed = 307, size = 224),
            generateSakuraCluster(seed = 419, size = 224)
        )
        val winterClusters = listOf(
            generateWinterSprigCluster(seed = 409, size = 224),
            generateWinterSprigCluster(seed = 521, size = 224),
            generateWinterSprigCluster(seed = 617, size = 224),
            generateWinterSprigCluster(seed = 733, size = 224)
        )
        return Textures(
            sakuraBarkShader = sakuraBarkShader,
            winterBarkShader = winterBarkShader,
            twilightMist = generateTwilightMist(size = 256),
            sakuraClusters = sakuraClusters,
            sakuraPetals = listOf(
                generateSingleSakuraPetal(size = 56, slim = false),
                generateSingleSakuraPetal(size = 56, slim = true)
            ),
            winterClusters = winterClusters,
            snowNearBokeh = generateBokehSnowflake(size = 72),
            snowMidCrystal = generateCrystalSnowflake(size = 44),
            snowFarSpeck = generateSoftSnowSpeck(size = 22)
        )
    }

    /**
     * Generates a seamless 256x256 white-RGB twilight cloud mist texture using toroidal fBm alpha.
     */
    private fun generateTwilightMist(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val cosT = DoubleArray(size) { cos(it.toDouble() / size * 2.0 * PI) }
        val sinT = DoubleArray(size) { sin(it.toDouble() / size * 2.0 * PI) }

        for (y in 0 until size) {
            val cy = cosT[y]
            val sy = sinT[y]
            val rowOff = y * size
            for (x in 0 until size) {
                val cx = cosT[x]
                val sx = sinT[x]
                val baseN = OrganicNoise.fbm3D(cx * 1.35 + cy * 0.45, sx * 1.35 + sy * 0.45, sy * 1.15 + cx * 0.35, octaves = 3)
                val detailN = OrganicNoise.noise3D(cx * 2.8 - sy * 0.7, sx * 2.8 + cy * 0.7, cy * 2.2)
                val veil = (((baseN * 0.78 + detailN * 0.22) + 0.32) / 0.92).coerceIn(0.0, 1.0)
                val smooth = veil * veil * (3.0 - 2.0 * veil)
                val alpha = (smooth * 180.0).toInt().coerceIn(0, 180)
                pixels[rowOff + x] = Color.argb(alpha, 255, 255, 255)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    /**
     * Generates a 256x256 seamless organic wood bark bitmap with longitudinal fibrous grain,
     * cherry-bark horizontal lenticels (Sakura) or frosted crevices (Winter).
     */
    private fun generateBarkTexture(isWinter: Boolean): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)

        val baseR = if (isWinter) 28f else 38f
        val baseG = if (isWinter) 36f else 25f
        val baseB = if (isWinter) 44f else 30f

        // Precompute trig lookup tables for fast off-thread generation
        val cosT = DoubleArray(size) { cos(it.toDouble() / size * 2.0 * PI) }
        val sinT = DoubleArray(size) { sin(it.toDouble() / size * 2.0 * PI) }

        for (y in 0 until size) {
            val v = y.toDouble() / size
            val bx = cosT[y] * 0.4
            val by = sinT[y] * 0.4
            val rowOff = y * size
            for (x in 0 until size) {
                val ax = cosT[x]
                val ay = sinT[x]

                val grain = OrganicNoise.fbm3D(ax * 2.4 + bx, ay * 2.4 + by, v * 5.0, octaves = 2)
                val fineRidge = OrganicNoise.noise3D(ax * 7.0, ay * 7.0, v * 14.0)
                val feature = if (isWinter) {
                    val frostMask = ((grain + 0.12) * 1.35).coerceIn(0.0, 1.0)
                    frostMask * frostMask * 44.0
                } else {
                    val lenticel = OrganicNoise.noise3D(ax * 1.4, v * 20.0, ay * 1.4)
                    if (lenticel > 0.50) 28.0 else 0.0
                }

                val shade = (grain * 18.0 + fineRidge * 9.0 + feature * 0.85).toFloat()
                val r = (baseR + shade + if (isWinter) feature.toFloat() * 0.22f else feature.toFloat() * 0.14f).toInt().coerceIn(10, 165)
                val g = (baseG + shade + if (isWinter) feature.toFloat() * 0.30f else feature.toFloat() * 0.06f).toInt().coerceIn(8, 172)
                val b = (baseB + shade + if (isWinter) feature.toFloat() * 0.46f else feature.toFloat() * 0.08f).toInt().coerceIn(10, 188)
                pixels[rowOff + x] = Color.argb(255, r, g, b)
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun generateSakuraCluster(seed: Int, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        var rng = seed * 7919
        fun r01(): Float {
            rng = rng * 1664525 + 1013904223
            return ((rng ushr 8) and 0xFFFFFF).toFloat() / 16777216f
        }
        fun rr(a: Float, b: Float) = a + (b - a) * r01()

        val cx = size * 0.5f
        val cy = size * 0.5f

        // 1. Soft atmospheric cherry-blossom halo (slightly asymmetric wide cloud)
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, size * 0.46f,
                intArrayOf(
                    Color.argb(74, 242, 174, 198),
                    Color.argb(30, 196, 108, 142),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.save()
        canvas.scale(1.08f, 0.90f, cx, cy)
        canvas.drawCircle(cx, cy, size * 0.46f, glowPaint)
        canvas.restore()

        // 2. Delicate dark cherry twiglets & calyx stems rooting the blossom cloud
        val twigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.argb(185, 58, 30, 42)
        }
        for (s in 0 until 6) {
            val a = (s.toFloat() / 6f) * (2.0 * PI).toFloat() + rr(-0.35f, 0.35f)
            val len = size * rr(0.14f, 0.27f)
            val ex = cx + cos(a) * len * 1.12f
            val ey = cy + sin(a) * len * 0.86f
            twigPaint.strokeWidth = rr(1.2f, 2.2f)
            canvas.drawLine(cx, cy, ex, ey, twigPaint)
        }

        // 3. Deep shaded plum-rose background blossoms for rich 3D depth & volume
        for (i in 0 until 6) {
            val ang = (i.toFloat() / 6f) * (2.0 * PI).toFloat() + rr(-0.32f, 0.32f)
            val dist = rr(size * 0.12f, size * 0.28f)
            drawDetailedSakuraFlower(
                canvas = canvas,
                cx = cx + cos(ang) * dist * 1.14f,
                cy = cy + sin(ang) * dist * 0.88f,
                radius = rr(size * 0.13f, size * 0.18f),
                rotationDeg = rr(0f, 360f),
                innerColor = Color.argb(228, 146, 68, 98),
                outerColor = Color.argb(208, 218, 150, 174),
                stamenAlpha = 95,
                softBlur = 2.4f
            )
        }

        // 4. Rosy unopened sakura buds peeking around outer rim
        val budPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (i in 0 until 5) {
            val ang = rr(0f, (2.0 * PI).toFloat())
            val dist = rr(size * 0.26f, size * 0.38f)
            val bx = cx + cos(ang) * dist * 1.06f
            val by = cy + sin(ang) * dist * 0.84f
            val br = rr(size * 0.028f, size * 0.044f)
            budPaint.shader = RadialGradient(
                bx - br * 0.2f, by - br * 0.2f, br * 1.5f,
                intArrayOf(Color.argb(242, 255, 214, 228), Color.argb(232, 186, 76, 114)),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.save()
            canvas.rotate(rr(0f, 360f), bx, by)
            canvas.drawOval(bx - br * 0.70f, by - br * 1.28f, bx + br * 0.70f, by + br * 1.28f, budPaint)
            canvas.restore()
        }

        // 5. Mid-layer blush blossoms bridging depth into foreground
        for (i in 0 until 3) {
            val ang = (i.toFloat() / 3f) * (2.0 * PI).toFloat() + rr(-0.45f, 0.45f)
            val dist = rr(size * 0.08f, size * 0.20f)
            drawDetailedSakuraFlower(
                canvas = canvas,
                cx = cx + cos(ang) * dist * 1.08f,
                cy = cy + sin(ang) * dist * 0.86f,
                radius = rr(size * 0.14f, size * 0.18f),
                rotationDeg = rr(0f, 360f),
                innerColor = Color.argb(238, 206, 108, 142),
                outerColor = Color.argb(238, 250, 222, 232),
                stamenAlpha = 165,
                softBlur = 0.8f
            )
        }

        // 6. Crisp luminous foreground hero sakura flowers catching moonlight
        val heroCount = 5
        for (i in 0 until heroCount) {
            val ang = (i.toFloat() / heroCount) * (2.0 * PI).toFloat() + rr(-0.36f, 0.36f)
            val dist = if (i == 0) rr(0f, size * 0.06f) else rr(size * 0.12f, size * 0.24f)
            drawDetailedSakuraFlower(
                canvas = canvas,
                cx = cx + cos(ang) * dist * 1.12f,
                cy = cy + sin(ang) * dist * 0.86f,
                radius = rr(size * 0.145f, size * 0.195f),
                rotationDeg = rr(0f, 360f),
                innerColor = Color.argb(246, 230, 128, 162),
                outerColor = Color.argb(250, 255, 246, 250),
                stamenAlpha = 225,
                softBlur = 0f
            )
        }

        return bmp
    }

    private fun drawDetailedSakuraFlower(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        rotationDeg: Float,
        innerColor: Int,
        outerColor: Int,
        stamenAlpha: Int,
        softBlur: Float
    ) {
        val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            if (softBlur > 0f) {
                maskFilter = BlurMaskFilter(softBlur, BlurMaskFilter.Blur.NORMAL)
            }
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(56, 36, 12, 22)
            maskFilter = BlurMaskFilter(radius * 0.22f, BlurMaskFilter.Blur.NORMAL)
        }
        val veinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (radius * 0.025f).coerceAtLeast(0.6f)
            color = Color.argb(46, 212, 118, 146)
        }

        val petalPath = Path()
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(rotationDeg)

        canvas.drawCircle(1.5f, 2.5f, radius * 0.68f, shadowPaint)

        for (p in 0 until 5) {
            canvas.save()
            canvas.rotate(p * 72f)

            val w = radius * 0.44f
            val h = radius
            petalPath.reset()
            petalPath.moveTo(0f, -radius * 0.08f)
            petalPath.cubicTo(-w * 1.15f, -h * 0.34f, -w * 1.05f, -h * 0.88f, -w * 0.24f, -h * 0.99f)
            petalPath.lineTo(0f, -h * 0.85f)
            petalPath.lineTo(w * 0.24f, -h * 0.99f)
            petalPath.cubicTo(w * 1.05f, -h * 0.88f, w * 1.15f, -h * 0.34f, 0f, -radius * 0.08f)
            petalPath.close()

            petalPaint.shader = LinearGradient(
                0f, -radius * 0.06f, 0f, -h,
                intArrayOf(innerColor, Color.argb(242, 249, 210, 222), outerColor),
                floatArrayOf(0f, 0.46f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(petalPath, petalPaint)

            canvas.drawLine(0f, -radius * 0.14f, 0f, -h * 0.72f, veinPaint)
            canvas.drawLine(0f, -radius * 0.22f, -w * 0.32f, -h * 0.62f, veinPaint)
            canvas.drawLine(0f, -radius * 0.22f, w * 0.32f, -h * 0.62f, veinPaint)

            canvas.restore()
        }

        val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f, 0f, radius * 0.26f,
                intArrayOf(Color.argb(stamenAlpha, 186, 72, 108), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(0f, 0f, radius * 0.26f, corePaint)

        val filamentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((stamenAlpha * 0.78f).toInt(), 245, 206, 218)
            strokeWidth = (radius * 0.028f).coerceAtLeast(0.7f)
            strokeCap = Paint.Cap.ROUND
        }
        val antherPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(stamenAlpha, 242, 206, 134)
        }
        val stamenCount = 11
        for (s in 0 until stamenCount) {
            val a = (s.toFloat() / stamenCount) * (2.0 * PI).toFloat() + 0.2f
            val len = radius * (0.24f + (s % 3) * 0.055f)
            val ex = cos(a) * len
            val ey = sin(a) * len
            canvas.drawLine(0f, 0f, ex, ey, filamentPaint)
            canvas.drawCircle(ex, ey, (radius * 0.042f).coerceAtLeast(1.1f), antherPaint)
        }

        canvas.restore()
    }

    private fun generateSingleSakuraPetal(size: Int, slim: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size * 0.5f
        val cy = size * 0.5f
        val r = size * 0.42f
        val w = if (slim) r * 0.56f else r * 0.74f

        val path = Path().apply {
            moveTo(cx, cy + r * 0.85f)
            cubicTo(cx - w * 1.25f, cy + r * 0.22f, cx - w * 1.05f, cy - r * 0.72f, cx - w * 0.26f, cy - r * 0.94f)
            lineTo(cx, cy - r * 0.70f)
            lineTo(cx + w * 0.26f, cy - r * 0.94f)
            cubicTo(cx + w * 1.05f, cy - r * 0.72f, cx + w * 1.25f, cy + r * 0.22f, cx, cy + r * 0.85f)
            close()
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx - w * 0.3f, cy + r * 0.8f,
                cx + w * 0.3f, cy - r * 0.9f,
                intArrayOf(
                    Color.argb(232, 232, 148, 174),
                    Color.argb(242, 250, 212, 224),
                    Color.argb(245, 255, 247, 250)
                ),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(path, paint)

        val vein = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(44, 206, 118, 144)
            strokeWidth = 0.9f
        }
        canvas.drawLine(cx, cy + r * 0.72f, cx, cy - r * 0.52f, vein)
        return bmp
    }

    /**
     * Generates a lush, wide, gravity-upright Japanese cedar / alpine pine foliage bough cloud
     * crowned with layered wind-swept snow pillows and delicate frost crystals (NEVER directional
     * shuttlecock tufts). Drawn upright in world space so snow always rests authentically on top.
     */
    private fun generateWinterSprigCluster(seed: Int, size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        var rng = seed * 6311
        fun r01(): Float {
            rng = rng * 1664525 + 1013904223
            return ((rng ushr 8) and 0xFFFFFF).toFloat() / 16777216f
        }
        fun rr(a: Float, b: Float) = a + (b - a) * r01()

        val cx = size * 0.5f
        val cy = size * 0.54f

        // 1. Soft moonlit glacier aura backing the wide cedar foliage mass
        val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy - size * 0.04f, size * 0.46f,
                intArrayOf(
                    Color.argb(66, 152, 206, 244),
                    Color.argb(26, 78, 134, 178),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.save()
        canvas.scale(1.18f, 0.82f, cx, cy)
        canvas.drawCircle(cx, cy, size * 0.45f, auraPaint)
        canvas.restore()

        // 2. Deep shadow pine mass underneath so evergreen boughs have crisp 3D depth on night sky
        val shadowMassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(145, 11, 24, 34)
            maskFilter = BlurMaskFilter(size * 0.045f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawOval(
            cx - size * 0.35f,
            cy - size * 0.14f,
            cx + size * 0.35f,
            cy + size * 0.22f,
            shadowMassPaint
        )

        val stemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.argb(205, 36, 48, 58)
        }
        val needlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        val frostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

        // Helper drawing a lush, wide evergreen bough fan radiating symmetrically left & right
        fun drawEvergreenSpray(
            ox: Float,
            oy: Float,
            dirAngle: Float,
            length: Float,
            needleCount: Int,
            depthBright: Float,
            frostChance: Float
        ) {
            val exStem = ox + cos(dirAngle) * length
            val eyStem = oy + sin(dirAngle) * length
            stemPaint.strokeWidth = rr(1.4f, 2.2f)
            canvas.drawLine(ox, oy, exStem, eyStem, stemPaint)

            for (n in 0 until needleCount) {
                val u = (n.toFloat() + 0.5f) / needleCount.toFloat()
                val px = ox + cos(dirAngle) * (length * u)
                val py = oy + sin(dirAngle) * (length * u)
                val side = if (n % 2 == 0) 1f else -1f
                // Full feathery cedar spray silhouette (wider in middle, soft rounded tip)
                val envelope = (0.58f + 0.56f * sin(u * PI.toFloat())).coerceIn(0.45f, 1.15f)
                val nAng = dirAngle + side * rr(0.55f, 1.05f)
                val nLen = size * rr(0.085f, 0.145f) * envelope
                val ex = px + cos(nAng) * nLen
                val ey = py + sin(nAng) * nLen

                val baseG = (56f + depthBright * 54f + u * 24f).toInt().coerceIn(32, 138)
                val baseB = (74f + depthBright * 58f + u * 26f).toInt().coerceIn(48, 162)
                val baseR = (24f + depthBright * 38f + u * 16f).toInt().coerceIn(14, 88)
                needlePaint.strokeWidth = rr(1.7f, 2.8f)
                needlePaint.color = Color.argb((212 + (depthBright * 34).toInt()).coerceIn(195, 248), baseR, baseG, baseB)
                canvas.drawLine(px, py, ex, ey, needlePaint)

                // Hoarfrost rim mostly on upward-facing and outer needles
                val pointsUp = ey < py + 2f
                if ((pointsUp && r01() < frostChance) || (!pointsUp && r01() < frostChance * 0.35f)) {
                    val mx = px + (ex - px) * 0.42f
                    val my = py + (ey - py) * 0.42f
                    frostPaint.strokeWidth = rr(1.0f, 1.85f)
                    frostPaint.color = Color.argb(
                        rr(135f, 228f).toInt(),
                        rr(192f, 232f).toInt(),
                        rr(222f, 246f).toInt(),
                        255
                    )
                    canvas.drawLine(mx, my, ex, ey, frostPaint)
                }
            }
        }

        // 3. Back layer: 5 wide horizontal-draping deep spruce sprays spanning BOTH left & right
        val backAngles = floatArrayOf(
            (PI - 0.18).toFloat(),
            (PI + 0.24).toFloat(),
            -0.22f,
            0.20f,
            (PI * 0.52).toFloat()
        )
        for (i in backAngles.indices) {
            val a = backAngles[i] + rr(-0.14f, 0.14f)
            val ox = cx + rr(-size * 0.08f, size * 0.08f)
            val oy = cy + rr(-size * 0.04f, size * 0.06f)
            drawEvergreenSpray(
                ox = ox,
                oy = oy,
                dirAngle = a,
                length = size * rr(0.24f, 0.34f),
                needleCount = 24,
                depthBright = 0.28f,
                frostChance = 0.42f
            )
        }

        // 4. Mid & front layer: 5 lush moonlit evergreen cedar sprays filling a rich continuous cloud
        val frontAngles = floatArrayOf(
            (PI - 0.42).toFloat(),
            (PI + 0.05).toFloat(),
            -0.06f,
            0.40f,
            (-PI * 0.5).toFloat() + rr(-0.35f, 0.35f)
        )
        for (i in frontAngles.indices) {
            val a = frontAngles[i] + rr(-0.15f, 0.15f)
            val ox = cx + rr(-size * 0.12f, size * 0.12f)
            val oy = cy + rr(-size * 0.06f, size * 0.04f)
            drawEvergreenSpray(
                ox = ox,
                oy = oy,
                dirAngle = a,
                length = size * rr(0.20f, 0.30f),
                needleCount = 22,
                depthBright = 0.78f,
                frostChance = 0.68f
            )
        }

        // 5. Sculpted fresh snow drifts nestled authentically ON TOP of the evergreen cloud
        val snowShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(125, 42, 74, 108)
            maskFilter = BlurMaskFilter(3.5f, BlurMaskFilter.Blur.NORMAL)
        }
        val snowDriftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            maskFilter = BlurMaskFilter(2.2f, BlurMaskFilter.Blur.NORMAL)
        }
        val snowSpecPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 250, 253, 255)
            maskFilter = BlurMaskFilter(1.6f, BlurMaskFilter.Blur.NORMAL)
        }

        val pillowOffsets = arrayOf(
            floatArrayOf(-0.20f, -0.05f, 0.145f, 0.058f, -10f),
            floatArrayOf(-0.07f, -0.11f, 0.165f, 0.066f, -4f),
            floatArrayOf(0.08f, -0.10f, 0.160f, 0.064f, 5f),
            floatArrayOf(0.21f, -0.04f, 0.135f, 0.054f, 11f),
            floatArrayOf(0.01f, -0.02f, 0.140f, 0.052f, 2f)
        )
        for (p in pillowOffsets) {
            val sx = cx + (p[0] + rr(-0.025f, 0.025f)) * size
            val sy = cy + (p[1] + rr(-0.02f, 0.02f)) * size
            val rx = p[2] * size * rr(0.88f, 1.12f)
            val ry = p[3] * size * rr(0.86f, 1.12f)
            val rot = p[4] + rr(-5f, 5f)

            canvas.save()
            canvas.rotate(rot, sx, sy)
            // Soft glacier shadow tucked underneath each snow pillow
            canvas.drawOval(sx - rx * 0.94f, sy - ry * 0.45f, sx + rx * 0.94f, sy + ry * 1.25f, snowShadowPaint)
            // Smooth top-lit snow mound
            snowDriftPaint.shader = LinearGradient(
                sx, sy - ry, sx, sy + ry,
                intArrayOf(
                    Color.argb(242, 246, 252, 255),
                    Color.argb(228, 206, 228, 246),
                    Color.argb(185, 134, 174, 210)
                ),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawOval(sx - rx, sy - ry, sx + rx, sy + ry, snowDriftPaint)
            // Moonlight crisp snow crest
            canvas.drawOval(sx - rx * 0.62f, sy - ry * 0.78f, sx + rx * 0.62f, sy - ry * 0.10f, snowSpecPaint)
            canvas.restore()
        }

        // 6. Subtle frosted icy-silver winter sparkle glints (2-3 delicate ice crystals per bough)
        val glintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (g in 0 until 3) {
            val gx = cx + rr(-size * 0.24f, size * 0.24f)
            val gy = cy + rr(-size * 0.14f, size * 0.06f)
            val gr = size * rr(0.016f, 0.024f)
            glintPaint.shader = RadialGradient(
                gx, gy, gr * 2.2f,
                intArrayOf(Color.argb(225, 242, 250, 255), Color.argb(95, 168, 218, 255), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(gx, gy, gr * 2.2f, glintPaint)
        }

        return bmp
    }

    private fun generateBokehSnowflake(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val c = size * 0.5f
        val r = size * 0.46f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                c, c, r,
                intArrayOf(
                    Color.argb(175, 240, 248, 255),
                    Color.argb(118, 214, 232, 248),
                    Color.argb(38, 184, 212, 236),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.42f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(c, c, r, paint)
        return bmp
    }

    private fun generateCrystalSnowflake(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val c = size * 0.5f
        val r = size * 0.40f

        val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                c, c, r * 1.15f,
                intArrayOf(Color.argb(120, 232, 244, 255), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(c, c, r * 1.15f, halo)

        val armPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 244, 250, 255)
            strokeWidth = (size * 0.042f).coerceAtLeast(1.2f)
            strokeCap = Paint.Cap.ROUND
        }
        val barbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(205, 224, 240, 255)
            strokeWidth = (size * 0.028f).coerceAtLeast(0.9f)
            strokeCap = Paint.Cap.ROUND
        }

        canvas.save()
        canvas.translate(c, c)
        for (i in 0 until 6) {
            canvas.save()
            canvas.rotate(i * 60f)
            canvas.drawLine(0f, 0f, 0f, -r, armPaint)
            val b1 = -r * 0.48f
            val b2 = -r * 0.74f
            canvas.drawLine(0f, b1, -r * 0.24f, b1 - r * 0.20f, barbPaint)
            canvas.drawLine(0f, b1, r * 0.24f, b1 - r * 0.20f, barbPaint)
            canvas.drawLine(0f, b2, -r * 0.16f, b2 - r * 0.14f, barbPaint)
            canvas.drawLine(0f, b2, r * 0.16f, b2 - r * 0.14f, barbPaint)
            canvas.restore()
        }
        canvas.restore()
        return bmp
    }

    private fun generateSoftSnowSpeck(size: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val c = size * 0.5f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                c, c, c,
                intArrayOf(Color.argb(225, 245, 251, 255), Color.argb(80, 210, 232, 250), Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(c, c, c, paint)
        return bmp
    }
}
