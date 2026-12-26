package com.xinghou.core.renderer

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudNoiseTest {

    companion object {
        private val shape: ByteArray by lazy { CloudNoise.generateShape() }
        private val detail: ByteArray by lazy { CloudNoise.generateDetail() }
    }

    @Test
    fun shapeAndDetailHaveExpectedSizeAndDeterminism() {
        val shapeSize = CloudNoise.SHAPE_SIZE
        val detailSize = CloudNoise.DETAIL_SIZE
        assertEquals(64, shapeSize)
        assertEquals(32, detailSize)
        assertEquals(shapeSize * shapeSize * shapeSize, shape.size)
        assertEquals(detailSize * detailSize * detailSize * 2, detail.size)
        assertArrayEquals(shape, CloudNoise.generateShape())
        assertArrayEquals(detail, CloudNoise.generateDetail())
        // 渲染程序使用进程内缓存，缓存内容与重新生成一致且多次调用不重复生成
        assertArrayEquals(shape, CloudNoise.shapeData())
        assertArrayEquals(detail, CloudNoise.detailData())
        assertSame(CloudNoise.shapeData(), CloudNoise.shapeData())
        assertSame(CloudNoise.detailData(), CloudNoise.detailData())
    }

    @Test
    fun noiseIsNonTrivialAndFullyNormalized() {
        val shapeMin = shape.minOf { it.toInt() and 0xFF }
        val shapeMax = shape.maxOf { it.toInt() and 0xFF }
        assertEquals(0, shapeMin)
        assertEquals(255, shapeMax)
        val distinct = shape.map { it.toInt() and 0xFF }.toSet().size
        assertTrue("形状噪声灰度级过少: $distinct", distinct >= 180)
        val mean = shape.sumOf { (it.toInt() and 0xFF).toDouble() } / shape.size
        assertTrue("形状噪声均值异常: $mean", mean in 60.0..200.0)

        val detailR = (detail.indices step 2).map { detail[it].toInt() and 0xFF }
        val detailG = (detail.indices step 2).map { detail[it + 1].toInt() and 0xFF }
        assertEquals(0, detailR.min())
        assertEquals(255, detailR.max())
        assertEquals(0, detailG.min())
        assertEquals(255, detailG.max())
        val diff = detailR.indices.sumOf { abs(detailR[it] - detailG[it]).toDouble() } / detailR.size
        assertTrue("细节 R/G 通道应彼此独立: $diff", diff > 20.0)
    }

    @Test
    fun shapeTilesSeamlesslyAcrossAxes() {
        val size = CloudNoise.SHAPE_SIZE
        fun at(x: Int, y: Int, z: Int): Int = shape[(z * size + y) * size + x].toInt() and 0xFF
        // 接缝处（0 与 size-1 相邻）的平均差值应与内部相邻切片同量级，证明可无缝平铺
        var seam = 0.0
        var interior = 0.0
        var count = 0
        for (a in 0 until size) {
            for (b in 0 until size) {
                seam += abs(at(0, a, b) - at(size - 1, a, b))
                seam += abs(at(a, 0, b) - at(a, size - 1, b))
                seam += abs(at(a, b, 0) - at(a, b, size - 1))
                interior += abs(at(size / 2, a, b) - at(size / 2 + 1, a, b))
                interior += abs(at(a, size / 2, b) - at(a, size / 2 + 1, b))
                interior += abs(at(a, b, size / 2) - at(a, b, size / 2 + 1))
                count += 3
            }
        }
        val seamAvg = seam / count
        val interiorAvg = interior / count
        assertTrue("接缝平均差 $seamAvg 应接近内部相邻差 $interiorAvg", seamAvg <= interiorAvg * 1.8 + 1.0)
        assertTrue("内部相邻差应保持平滑: $interiorAvg", interiorAvg < 30.0)
    }

    @Test
    fun detailChannelsDifferAndTile() {
        val size = CloudNoise.DETAIL_SIZE
        fun at(x: Int, y: Int, z: Int, channel: Int): Int =
            detail[((z * size + y) * size + x) * 2 + channel].toInt() and 0xFF
        for (channel in 0..1) {
            var seam = 0.0
            var interior = 0.0
            var count = 0
            for (a in 0 until size) {
                for (b in 0 until size) {
                    seam += abs(at(0, a, b, channel) - at(size - 1, a, b, channel))
                    seam += abs(at(a, 0, b, channel) - at(a, size - 1, b, channel))
                    seam += abs(at(a, b, 0, channel) - at(a, b, size - 1, channel))
                    interior += abs(at(size / 2, a, b, channel) - at(size / 2 + 1, a, b, channel))
                    interior += abs(at(a, size / 2, b, channel) - at(a, size / 2 + 1, b, channel))
                    interior += abs(at(a, b, size / 2, channel) - at(a, b, size / 2 + 1, channel))
                    count += 3
                }
            }
            val seamAvg = seam / count
            val interiorAvg = interior / count
            assertTrue("通道 $channel 接缝差 $seamAvg 过大（内部 $interiorAvg）", seamAvg <= interiorAvg * 1.9 + 1.5)
        }
    }
}
