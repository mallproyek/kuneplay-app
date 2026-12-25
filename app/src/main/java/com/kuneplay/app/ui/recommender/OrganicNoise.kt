package com.kuneplay.app.ui.recommender

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * Pure-Kotlin allocation-free continuous gradient/value noise & fractal Brownian motion (fBm)
 * designed for non-periodic organic nature motion.
 *
 * Uses unbounded 3D coordinates with irrational octave time ratios (phi, e, sqrt(2))
 * so wind currents, branch sway, and drifting spores evolve continuously and never loop.
 */
object OrganicNoise {

    // Irrational speed multipliers prevent periodic phase alignment across octaves.
    private const val PHI = 1.618033988749895
    private const val EULER = 2.718281828459045
    private const val SQRT2 = 1.4142135623730951

    private fun fade(t: Double): Double = t * t * t * (t * (t * 6.0 - 15.0) + 10.0)

    private fun lerp(a: Double, b: Double, t: Double): Double = a + t * (b - a)

    /**
     * Deterministic 3D integer lattice hash returning [-1.0, 1.0].
     */
    private fun hash3(ix: Int, iy: Int, iz: Int): Double {
        var h = ix * 374761393 + iy * 668265263 + iz * 2147483647
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        // Map signed 32-bit int smoothly to [-1.0, 1.0]
        return (h.toDouble() / 2147483647.0)
    }

    /**
     * Deterministic 2D integer lattice hash returning [0.0, 1.0].
     */
    fun hash01(seed: Int, salt: Int = 0): Float {
        var h = seed * 374761393 + salt * 668265263 + 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return ((h and 0x7FFFFFFF).toDouble() / 2147483647.0).toFloat()
    }

    /**
     * Smooth C2-continuous 3D value noise in [-1.0, 1.0].
     */
    fun noise3D(x: Double, y: Double, z: Double): Double {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val iz = floor(z).toInt()

        val fx = x - ix
        val fy = y - iy
        val fz = z - iz

        val u = fade(fx)
        val v = fade(fy)
        val w = fade(fz)

        val n000 = hash3(ix, iy, iz)
        val n100 = hash3(ix + 1, iy, iz)
        val n010 = hash3(ix, iy + 1, iz)
        val n110 = hash3(ix + 1, iy + 1, iz)
        val n001 = hash3(ix, iy, iz + 1)
        val n101 = hash3(ix + 1, iy, iz + 1)
        val n011 = hash3(ix, iy + 1, iz + 1)
        val n111 = hash3(ix + 1, iy + 1, iz + 1)

        val nx00 = lerp(n000, n100, u)
        val nx10 = lerp(n010, n110, u)
        val nx01 = lerp(n001, n101, u)
        val nx11 = lerp(n011, n111, u)

        val nxy0 = lerp(nx00, nx10, v)
        val nxy1 = lerp(nx01, nx11, v)

        return lerp(nxy0, nxy1, w)
    }

    /**
     * Multi-octave non-periodic fractal Brownian motion in 3D space-time, normalized roughly to [-1, 1].
     */
    fun fbm3D(x: Double, y: Double, time: Double, octaves: Int = 3): Double {
        var value = 0.0
        var amplitude = 0.56
        var freqXY = 1.0
        var timeRate = 1.0
        var norm = 0.0

        for (i in 0 until octaves) {
            val z = time * timeRate + (i * 19.371)
            value += amplitude * noise3D(x * freqXY, y * freqXY, z)
            norm += amplitude
            freqXY *= 2.07
            timeRate *= when (i) {
                0 -> PHI
                1 -> EULER * 0.55
                else -> SQRT2
            }
            amplitude *= 0.48
        }
        return if (norm > 0.0) (value / norm).coerceIn(-1.0, 1.0) else 0.0
    }

    /**
     * Computes a smooth organic 2D wind/curl force vector at (nx, ny) in normalized viewport space
     * at unbounded continuous time `t`. Writes result into caller-provided `out` array `[vx, vy]`
     * for zero per-frame heap allocations.
     */
    fun sampleCurlWind(nx: Double, ny: Double, t: Double, swirlStrength: Double, out: FloatArray) {
        val eps = 0.035
        val sx = nx * 2.15 + t * 0.065
        val sy = ny * 2.15 - t * 0.041
        val nCenter = fbm3D(sx, sy, t * 0.28, octaves = 2)
        val nDx = fbm3D(sx + eps, sy, t * 0.28, octaves = 2)
        val nDy = fbm3D(sx, sy + eps, t * 0.28, octaves = 2)

        // Divergence-free curl gives natural eddying gusts
        val curlX = (nDy - nCenter) / eps
        val curlY = -(nDx - nCenter) / eps

        // Underlying drifting wind gust
        val gustX = fbm3D(nx * 0.85 + 7.3, ny * 0.85, t * 0.19, octaves = 2)
        val gustY = fbm3D(nx * 0.85 - 4.1, ny * 0.85 + 11.7, t * 0.16, octaves = 2)

        out[0] = (gustX * 0.65 + curlX * 0.24 * swirlStrength).toFloat()
        out[1] = (gustY * 0.45 + curlY * 0.24 * swirlStrength).toFloat()
    }

    /**
     * Fast trigonometric curl-wind approximation using irrational frequency ratios for
     * non-periodic organic drift without per-frame lattice hash overhead.
     */
    fun sampleFastCurlWind(nx: Double, ny: Double, t: Double, swirlStrength: Double, out: FloatArray) {
        val safeNx = if (nx.isFinite()) nx else 0.0
        val safeNy = if (ny.isFinite()) ny else 0.0
        val safeT = if (t.isFinite()) t else 0.0
        val safeSwirl = if (swirlStrength.isFinite()) swirlStrength else 1.0

        val ax = safeNx * 3.14159265 + safeT * 0.41
        val ay = safeNy * 2.71828182 - safeT * 0.29

        val w1Cos = cos(ax + sin(ay * PHI) * 0.85)
        val w1Sin = sin(ay - cos(ax * SQRT2) * 0.85)
        val w2Cos = cos(ay * EULER + ax * 0.65 - safeT * 0.23)
        val w2Sin = sin(ax * PHI - ay * 0.72 + safeT * 0.19)

        val gustX = 0.58 * w1Cos + 0.42 * w2Sin
        val gustY = 0.55 * w1Sin - 0.45 * w2Cos
        val curlX = w2Cos - w1Sin * 0.55
        val curlY = w1Cos * 0.55 - w2Sin

        out[0] = (gustX * 0.65 + curlX * 0.24 * safeSwirl).toFloat()
        out[1] = (gustY * 0.45 + curlY * 0.24 * safeSwirl).toFloat()
    }
}
