package com.kuneplay.app.ui.recommender

import androidx.compose.ui.graphics.Color
import com.kuneplay.app.data.recommender.RecommenderSeason
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class OrganicCanopyOptimizationTest {

    @Test
    fun ambientGustDoesNotBoostFrameRate_interactiveGustAndCardDragDoBoost() {
        val ambientSim = OrganicCinemaSimulation(seedBase = 101)
        ambientSim.step(
            dtSec = 1f / 60f,
            season = RecommenderSeason.SAKURA,
            warmth = 0.5f,
            pace = 0.5f,
            isGathering = false,
            posterAccentColor = null
        )
        assertFalse(ambientSim.wantsHighFrameRate)

        // Default boostFrameRate = false keeps entrance/wave gusts at calm 60fps pacing
        ambientSim.triggerSweepGust(intensity = 0.88f, directionSign = -1f)
        ambientSim.step(
            dtSec = 1f / 60f,
            season = RecommenderSeason.SAKURA,
            warmth = 0.5f,
            pace = 0.5f,
            isGathering = false,
            posterAccentColor = null
        )
        assertFalse(ambientSim.wantsHighFrameRate)

        // Explicit interactive swipe/tap gust engages brief 120fps burst
        ambientSim.triggerSweepGust(intensity = 0.95f, directionSign = -1f, boostFrameRate = true)
        ambientSim.step(
            dtSec = 1f / 60f,
            season = RecommenderSeason.SAKURA,
            warmth = 0.5f,
            pace = 0.5f,
            isGathering = false,
            posterAccentColor = null
        )
        assertTrue(ambientSim.wantsHighFrameRate)

        val dragSim = OrganicCinemaSimulation(seedBase = 202)
        dragSim.step(
            dtSec = 1f / 60f,
            season = RecommenderSeason.WINTER,
            warmth = 0.4f,
            pace = 0.6f,
            isGathering = false,
            posterAccentColor = Color(0xFF9ECAE8)
        )
        assertFalse(dragSim.wantsHighFrameRate)
        dragSim.beginCardDrag(0)
        assertTrue(dragSim.wantsHighFrameRate)
    }

    @Test
    fun sampleFastCurlWind_producesBoundedFiniteVectorsAcrossDomain() {
        val out = FloatArray(2)
        val prev = FloatArray(2)
        var observedNonZero = false

        val coords = doubleArrayOf(-2.5, -0.35, 0.0, 0.25, 0.5, 0.85, 3.2)
        val times = doubleArrayOf(0.0, 0.5, 4.25, 120.0, 4800.0)
        for (t in times) {
            for (ny in coords) {
                for (nx in coords) {
                    OrganicNoise.sampleFastCurlWind(nx, ny, t, swirlStrength = 1.15, out = out)
                    assertTrue(out[0].isFinite())
                    assertTrue(out[1].isFinite())
                    assertTrue(abs(out[0]) < 10f)
                    assertTrue(abs(out[1]) < 10f)
                    if (abs(out[0]) > 0.01f || abs(out[1]) > 0.01f) {
                        observedNonZero = true
                    }
                }
            }
        }
        assertTrue(observedNonZero)

        // Verify spatial continuity for small step
        OrganicNoise.sampleFastCurlWind(0.42, 0.31, 3.2, swirlStrength = 1.0, out = prev)
        OrganicNoise.sampleFastCurlWind(0.421, 0.311, 3.2, swirlStrength = 1.0, out = out)
        assertTrue(abs(out[0] - prev[0]) < 0.05f)
        assertTrue(abs(out[1] - prev[1]) < 0.05f)

        // Verify non-finite guard produces finite zeroed vector
        OrganicNoise.sampleFastCurlWind(Double.NaN, Double.POSITIVE_INFINITY, 1.0, 1.0, out)
        assertTrue(out[0].isFinite())
        assertTrue(out[1].isFinite())
    }

    @Test
    fun simulationStep_remainsFiniteAcrossNormalZeroAndExtremeDeltaTimes() {
        val seasons = arrayOf(RecommenderSeason.SAKURA, RecommenderSeason.WINTER)
        val dts = floatArrayOf(1f / 60f, 1f / 120f, 0f, 0.5f, Float.NaN, Float.POSITIVE_INFINITY, -0.04f)
        for (season in seasons) {
            val sim = OrganicCinemaSimulation(seedBase = 303 + season.ordinal)
            for (stepIdx in 0 until 240) {
                if (stepIdx % 45 == 0) {
                    sim.triggerSweepGust(intensity = 1.0f, directionSign = -1f, boostFrameRate = true)
                }
                val dt = dts[stepIdx % dts.size]
                val accent = if (stepIdx % 2 == 0) Color(0xFFF3B7C8) else null
                sim.step(
                    dtSec = dt,
                    season = season,
                    warmth = (stepIdx % 10) / 9f,
                    pace = ((stepIdx * 3) % 10) / 9f,
                    isGathering = stepIdx % 3 == 0,
                    posterAccentColor = accent
                )
                assertTrue(sim.currentWindShear().isFinite())
                assertTrue(sim.elapsedSec.isFinite())
                for (anchor in sim.hangingAnchors) {
                    assertTrue(anchor.branchX.isFinite())
                    assertTrue(anchor.branchY.isFinite())
                    assertTrue(anchor.hookX.isFinite())
                    assertTrue(anchor.hookY.isFinite())
                    assertTrue(anchor.swayDeg.isFinite())
                    assertTrue(anchor.tiltYDeg.isFinite())
                }
            }
        }
    }
}
