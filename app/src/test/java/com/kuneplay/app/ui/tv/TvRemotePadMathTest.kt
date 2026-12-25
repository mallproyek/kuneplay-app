package com.kuneplay.app.ui.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvRemotePadMathTest {

    private val centerR = 43f
    private val outerR = 118f

    @Test
    fun resolveDPadZone_returnsCenterInsideInnerOkDisc() {
        assertEquals(DPadZone.CENTER, resolveDPadZone(0f, 0f, centerR, outerR))
        assertEquals(DPadZone.CENTER, resolveDPadZone(30f, 30f, centerR, outerR))
        assertEquals(DPadZone.CENTER, resolveDPadZone(centerR, 0f, centerR, outerR))
    }

    @Test
    fun resolveDPadZone_returnsCardinalDirectionsInOuterRing() {
        assertEquals(DPadZone.UP, resolveDPadZone(0f, -80f, centerR, outerR))
        assertEquals(DPadZone.DOWN, resolveDPadZone(0f, 80f, centerR, outerR))
        assertEquals(DPadZone.LEFT, resolveDPadZone(-80f, 0f, centerR, outerR))
        assertEquals(DPadZone.RIGHT, resolveDPadZone(80f, 0f, centerR, outerR))
    }

    @Test
    fun resolveDPadZone_returnsNullOutsideOuterRim() {
        assertNull(resolveDPadZone(120f, 0f, centerR, outerR))
        assertNull(resolveDPadZone(90f, 90f, centerR, outerR))
    }

    @Test
    fun resolveDPadZone_handlesDiagonalSectorBoundariesDeterministically() {
        assertEquals(DPadZone.RIGHT, resolveDPadZone(70f, -20f, centerR, outerR))
        assertEquals(DPadZone.UP, resolveDPadZone(20f, -70f, centerR, outerR))
        assertEquals(DPadZone.LEFT, resolveDPadZone(-70f, 20f, centerR, outerR))
        assertEquals(DPadZone.DOWN, resolveDPadZone(-20f, 70f, centerR, outerR))
    }
}
