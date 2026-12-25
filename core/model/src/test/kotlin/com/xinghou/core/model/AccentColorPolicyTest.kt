package com.xinghou.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class AccentColorPolicyTest {

    private val obsidian = 0xFF0E1117L
    private val basalt = 0xFF141821L
    private val void = 0xFF080A0FL

    @Test
    fun nullReturnsAuroraAndOnAurora() {
        val result = AccentColorPolicy.resolve(null)
        assertEquals(0xFF7FE3D2L, result.accentArgb)
        assertEquals(0xFF06231FL, result.onAccentArgb)
    }

    @Test
    fun fixedVectorsMatchApprovedValues() {
        val vectors = listOf(
            0xFF000000L to (0xFF6F8783L to 0xFF0E1117L),
            0xFFFFFFFFL to (0xFFD2F5EFL to 0xFF0E1117L),
            0xFFFF0000L to (0xFFD55B56L to 0xFF0E1117L),
            0xFF145A32L to (0xFF429071L to 0xFF0E1117L),
            0xFF8A6D00L to (0xFF86964AL to 0xFF0E1117L),
            0xFF7D3C98L to (0xFF837CAFL to 0xFF0E1117L),
            0xFF808080L to (0xFF80A39DL to 0xFF0E1117L),
            0xFF7FE3D2L to (0xFF7FE3D2L to 0xFF0E1117L),
        )
        for ((input, expected) in vectors) {
            val result = AccentColorPolicy.resolve(input)
            assertEquals("accent for $input", expected.first, result.accentArgb)
            assertEquals("onAccent for $input", expected.second, result.onAccentArgb)
        }
    }

    @Test
    fun representativeColorsMeetContrastThresholds() {
        val inputs = listOf(
            0xFF000000L, 0xFFFFFFFFL, 0xFFFF0000L, 0xFF145A32L,
            0xFF8A6D00L, 0xFF7D3C98L, 0xFF808080L, 0xFF7FE3D2L,
        )
        for (input in inputs) {
            val scene = input or 0xFF000000L
            val result = AccentColorPolicy.resolve(input)
            assertEquals("alpha must be opaque for $input", 0xFFL, (result.accentArgb ushr 24) and 0xFF)
            assertEquals("onAccent alpha for $input", 0xFFL, (result.onAccentArgb ushr 24) and 0xFF)
            val plate = AccentColorPolicy.mixArgb(obsidian, scene, 0.06f)
            assertTrue("plate contrast for $input", AccentColorPolicy.contrastRatio(result.accentArgb, plate) >= 4.5)
            assertTrue("basalt contrast for $input", AccentColorPolicy.contrastRatio(result.accentArgb, basalt) >= 4.5)
            assertTrue("void contrast for $input", AccentColorPolicy.contrastRatio(result.accentArgb, void) >= 4.5)
            assertTrue("onAccent contrast for $input", AccentColorPolicy.contrastRatio(result.accentArgb, result.onAccentArgb) >= 4.5)
        }
    }

    @Test
    fun thousandRandomColorsAllMeetThresholds() {
        val rng = Random(42)
        repeat(1000) {
            val input = (rng.nextInt().toLong() and 0xFFFFFFL) or 0xFF000000L
            val result = AccentColorPolicy.resolve(input)
            val plate = AccentColorPolicy.mixArgb(obsidian, input, 0.06f)
            assertTrue("plate $input", AccentColorPolicy.contrastRatio(result.accentArgb, plate) >= 4.5)
            assertTrue("basalt $input", AccentColorPolicy.contrastRatio(result.accentArgb, basalt) >= 4.5)
            assertTrue("void $input", AccentColorPolicy.contrastRatio(result.accentArgb, void) >= 4.5)
            assertTrue("onAccent $input", AccentColorPolicy.contrastRatio(result.accentArgb, result.onAccentArgb) >= 4.5)
        }
    }

    @Test
    fun interpolatePagerAccentCoversEndpointsMidpointAndClamping() {
        val accents = listOf(0xFFFF0000L, 0xFF0000FFL)
        assertEquals(0xFFFF0000L, AccentColorPolicy.interpolatePagerAccent(accents, 0f))
        assertEquals(0xFF800080L, AccentColorPolicy.interpolatePagerAccent(accents, 0.5f))
        assertEquals(0xFF0000FFL, AccentColorPolicy.interpolatePagerAccent(accents, 1f))
        assertEquals(0xFFFF0000L, AccentColorPolicy.interpolatePagerAccent(accents, -0.5f))
        assertEquals(0xFF0000FFL, AccentColorPolicy.interpolatePagerAccent(accents, 1.5f))
        assertEquals(0xFF7FE3D2L, AccentColorPolicy.interpolatePagerAccent(emptyList(), 0f))
        assertEquals(0xFF145A32L, AccentColorPolicy.interpolatePagerAccent(listOf(0xFF145A32L), 0.7f))
        val three = listOf(0xFF000000L, 0xFFFF0000L, 0xFFFFFFFFL)
        val mid = AccentColorPolicy.interpolatePagerAccent(three, 1.5f)
        assertEquals(0xFFFF8080L, AccentColorPolicy.mixArgb(0xFFFF0000L, 0xFFFFFFFFL, 0.5f))
        assertEquals(0xFFFF8080L, mid)
    }
}
