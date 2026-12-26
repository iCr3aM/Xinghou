package com.xinghou.core.renderer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransmittanceLutTest {

    private fun red(lut: ByteArray, x: Int, y: Int): Int = lut[(y * TransmittanceLut.WIDTH + x) * 4].toInt() and 0xFF
    private fun green(lut: ByteArray, x: Int, y: Int): Int = lut[(y * TransmittanceLut.WIDTH + x) * 4 + 1].toInt() and 0xFF
    private fun blue(lut: ByteArray, x: Int, y: Int): Int = lut[(y * TransmittanceLut.WIDTH + x) * 4 + 2].toInt() and 0xFF
    private fun alpha(lut: ByteArray, x: Int, y: Int): Int = lut[(y * TransmittanceLut.WIDTH + x) * 4 + 3].toInt() and 0xFF

    @Test
    fun lutHasExpectedSizeAlphaAndDeterministicBytes() {
        val lut = TransmittanceLut.generate()
        assertEquals(TransmittanceLut.WIDTH * TransmittanceLut.HEIGHT * 4, lut.size)
        assertEquals(128 * 64 * 4, lut.size)
        assertEquals(0xFF, alpha(lut, 0, 0))
        assertEquals(0xFF, alpha(lut, 127, 63))
        assertArrayEquals(lut, TransmittanceLut.generate())
    }

    @Test
    fun transmittanceLutZenithExceedsHorizon() {
        val lut = TransmittanceLut.generate()
        // x=127 → cos 天顶角 1（天顶），x=64 → 0（地平线）
        assertTrue(red(lut, 127, 0) > red(lut, 64, 0))
        assertTrue(green(lut, 127, 0) > green(lut, 64, 0))
        assertTrue(blue(lut, 127, 0) > blue(lut, 64, 0))
        // 地平线以下（x=0，cos=-1）完全衰减
        assertEquals(0, red(lut, 0, 0))
        assertEquals(0, blue(lut, 0, 0))
    }

    @Test
    fun transmittanceLutAltitudeIncreasesTransmittance() {
        val lut = TransmittanceLut.generate()
        assertTrue(red(lut, 127, 63) > red(lut, 127, 0))
        assertTrue(green(lut, 127, 63) > green(lut, 127, 0))
        assertTrue(blue(lut, 127, 63) > blue(lut, 127, 0))
        assertEquals(255, red(lut, 127, 63))
    }

    @Test
    fun transmittanceLutRedPassesMoreThanBlue() {
        val lut = TransmittanceLut.generate()
        assertTrue(red(lut, 127, 0) > green(lut, 127, 0))
        assertTrue(green(lut, 127, 0) > blue(lut, 127, 0))
        assertTrue(red(lut, 96, 0) > blue(lut, 96, 0))
    }
}
