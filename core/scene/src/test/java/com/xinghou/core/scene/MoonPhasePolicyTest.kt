package com.xinghou.core.scene

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MoonPhasePolicyTest {

    @Test
    fun epochIsNewMoonAndHalfCycleIsFullMoon() {
        val epoch = 947_182_440_000L
        assertEquals(0f, MoonPhasePolicy.phaseFor(epoch), 0.0001f)
        val half = (29.530588853 * 86_400_000.0 / 2).toLong()
        assertEquals(0.5f, MoonPhasePolicy.phaseFor(epoch + half), 0.001f)
        assertEquals(0f, MoonPhasePolicy.illumination(0f), 0.001f)
        assertEquals(1f, MoonPhasePolicy.illumination(0.5f), 0.001f)
        assertEquals(0.5f, MoonPhasePolicy.illumination(0.25f), 0.001f)
    }

    @Test
    fun phaseWrapsAndStaysInRange() {
        val epoch = 947_182_440_000L
        val synodic = (29.530588853 * 86_400_000.0).toLong()
        val p = MoonPhasePolicy.phaseFor(epoch + synodic + synodic / 4)
        assertTrue(p in 0.24f..0.26f)
        assertEquals(0f, MoonPhasePolicy.phaseFor(epoch - synodic), 0.001f)
    }

    @Test
    fun earthshineStrongestNearNewMoonAndWeakestNearFullMoon() {
        val newMoon = MoonPhasePolicy.earthshine(0f)
        val fullMoon = MoonPhasePolicy.earthshine(0.5f)
        assertTrue(newMoon > fullMoon)
        assertTrue(fullMoon >= 0.05f && newMoon <= 0.45f)
    }
}
