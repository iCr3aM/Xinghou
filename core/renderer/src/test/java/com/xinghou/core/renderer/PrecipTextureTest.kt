package com.xinghou.core.renderer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrecipTextureTest {

    @Test
    fun lutIsDeterministicAndTileableSize() {
        val a = PrecipTexture.lutBytes()
        val b = PrecipTexture.lutBytes()
        assertEquals(PrecipTexture.SIZE * PrecipTexture.SIZE * 4, a.size)
        assertTrue(a.contentEquals(b))
        val minCh = IntArray(3) { 255 }
        val maxCh = IntArray(3) { 0 }
        for (i in a.indices step 4) {
            for (c in 0 until 3) {
                val v = a[i + c].toInt() and 0xFF
                if (v < minCh[c]) minCh[c] = v
                if (v > maxCh[c]) maxCh[c] = v
            }
            assertEquals(255, a[i + 3].toInt() and 0xFF)
        }
        for (c in 0 until 3) {
            assertTrue("LUT 通道 $c 应有可见变化", maxCh[c] - minCh[c] > 40)
        }
    }

    @Test
    fun atlasRowsAreVisibleAndDistinct() {
        val bytes = PrecipTexture.atlasBytes()
        assertEquals(PrecipTexture.SIZE * PrecipTexture.SIZE * 4, bytes.size)
        val rowPeak = IntArray(PrecipTexture.CELLS)
        val rowSum = LongArray(PrecipTexture.CELLS)
        for (py in 0 until PrecipTexture.SIZE) {
            val row = py / PrecipTexture.CELL
            for (px in 0 until PrecipTexture.SIZE) {
                val a = bytes[(py * PrecipTexture.SIZE + px) * 4 + 3].toInt() and 0xFF
                if (a > rowPeak[row]) rowPeak[row] = a
                rowSum[row] += a.toLong()
            }
        }
        // 四行分别是清晰雪晶、虚化雪景光斑、雨滴、雨丝，均需有非空像素且密度不同
        rowPeak.forEachIndexed { row, peak ->
            assertTrue("图集第 $row 行应有可见形状", peak > 80)
            assertTrue("图集第 $row 行应有覆盖", rowSum[row] > 2000)
        }
        assertTrue("清晰雪晶与虚化光斑密度应不同", rowSum[0] != rowSum[1])
        assertTrue("雨丝与雨滴密度应不同", rowSum[2] != rowSum[3])
    }
}
