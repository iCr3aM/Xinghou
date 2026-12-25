package com.xinghou.core.domain.climate

import com.xinghou.core.model.EventRateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp

class HazardProbabilityTest {
    private val calibrated = EventRateSpec(
        mode = "POISSON",
        ratePerDayMin = 1.0,
        ratePerDayMax = 2.0,
        referenceUrl = "https://arxiv.org/abs/2307.11821",
        calibrated = true,
    )

    @Test
    fun poissonAtLeastOnceMatchesClosedForm() {
        val p = poissonAtLeastOnce(1.0, 24.0)
        assertNotNull(p)
        assertEquals(1.0 - exp(-1.0), p!!, 1e-4)
        assertEquals(0.0, poissonAtLeastOnce(0.0, 24.0)!!, 1e-12)
        assertEquals(0.0, poissonAtLeastOnce(1.5, 0.0)!!, 1e-12)
        assertNull(poissonAtLeastOnce(-0.1, 24.0))
        assertNull(poissonAtLeastOnce(1.0, -1.0))
        assertNull(poissonAtLeastOnce(Double.NaN, 24.0))
        assertNull(poissonAtLeastOnce(1.0, Double.POSITIVE_INFINITY))
    }

    @Test
    fun probabilityWindowRoundsMidpointRate() {
        val singleRate = calibrated.copy(ratePerDayMax = 1.0)
        assertEquals(63, probabilityWindow(singleRate, 24.0))
        assertEquals(78, probabilityWindow(calibrated, 24.0))
        val half = probabilityWindow(calibrated, 12.0)
        val full = probabilityWindow(calibrated, 24.0)
        assertNotNull(half)
        assertNotNull(full)
        assertTrue(half!! < full!!)
        assertEquals(0, probabilityWindow(calibrated, 0.0))
        assertTrue(probabilityWindow(calibrated, 168.0)!! >= full)
    }

    @Test
    fun probabilityWindowRejectsInvalidSpecs() {
        assertNull(probabilityWindow(null, 24.0))
        assertNull(probabilityWindow(calibrated.copy(calibrated = false), 24.0))
        assertNull(probabilityWindow(calibrated.copy(mode = "WATCH"), 24.0))
        assertNull(probabilityWindow(calibrated.copy(referenceUrl = ""), 24.0))
        assertNull(probabilityWindow(calibrated.copy(referenceUrl = "http://example.org"), 24.0))
        assertNull(probabilityWindow(calibrated.copy(ratePerDayMin = null), 24.0))
        assertNull(probabilityWindow(calibrated.copy(ratePerDayMax = null), 24.0))
        assertNull(probabilityWindow(calibrated.copy(ratePerDayMin = 2.0, ratePerDayMax = 1.0), 24.0))
        assertNull(probabilityWindow(calibrated.copy(ratePerDayMin = -1.0), 24.0))
        assertNull(probabilityWindow(calibrated, -1.0))
        assertNull(probabilityWindow(calibrated, Double.NaN))
    }
}
