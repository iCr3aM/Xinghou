package com.xinghou.core.renderer

import kotlin.math.floor
import kotlin.math.sqrt

/**
 * 体积云 3D 噪声生成器（纯 Kotlin、确定性、可平铺）：
 * - 形状噪声：64³ R8，3 倍频可平铺值噪声 fBm，决定云体覆盖与轮廓；
 * - 细节噪声：32³ RG8，R 为可平铺 Worley fBm（云缘侵蚀），G 为可平铺值噪声 fBm（蓬松层次）。
 * 每个倍频都在整数周期格点上取值并取模，保证三轴首尾无缝衔接，可直接作为 GL_TEXTURE_3D REPEAT 数据源。
 */
object CloudNoise {
    const val SHAPE_SIZE = 64
    const val DETAIL_SIZE = 32

    private val SHAPE_PERIODS = intArrayOf(4, 8, 16)
    private val SHAPE_AMPS = floatArrayOf(0.5f, 0.3f, 0.2f)
    private val DETAIL_PERIODS = intArrayOf(4, 8)
    private val DETAIL_AMPS = floatArrayOf(0.62f, 0.38f)
    private val shapeCache: ByteArray by lazy { generateShape() }
    private val detailCache: ByteArray by lazy { generateDetail() }

    /** 进程内缓存的形状噪声（只读共享，供多个 GL 上下文/页面复用，避免重复生成）。 */
    fun shapeData(): ByteArray = shapeCache

    /** 进程内缓存的细节噪声（只读共享）。 */
    fun detailData(): ByteArray = detailCache

    fun generateShape(): ByteArray {
        val size = SHAPE_SIZE
        val values = FloatArray(size * size * size)
        var index = 0
        for (z in 0 until size) {
            val fz = z.toFloat() / size
            for (y in 0 until size) {
                val fy = y.toFloat() / size
                for (x in 0 until size) {
                    val fx = x.toFloat() / size
                    var sum = 0f
                    for (o in SHAPE_PERIODS.indices) {
                        val p = SHAPE_PERIODS[o]
                        sum += valueNoise(fx * p, fy * p, fz * p, p, 17 + o * 31) * SHAPE_AMPS[o]
                    }
                    values[index++] = sum
                }
            }
        }
        return normalizeToBytes(values)
    }

    fun generateDetail(): ByteArray {
        val size = DETAIL_SIZE
        val count = size * size * size
        val worley = FloatArray(count)
        val perlin = FloatArray(count)
        var index = 0
        for (z in 0 until size) {
            val fz = z.toFloat() / size
            for (y in 0 until size) {
                val fy = y.toFloat() / size
                for (x in 0 until size) {
                    val fx = x.toFloat() / size
                    var w = 0f
                    var n = 0f
                    for (o in DETAIL_PERIODS.indices) {
                        val p = DETAIL_PERIODS[o]
                        val seed = 53 + o * 37
                        w += (1f - worleyDistance(fx * p, fy * p, fz * p, p, seed).coerceAtMost(1f)) * DETAIL_AMPS[o]
                        n += valueNoise(fx * p, fy * p, fz * p, p, seed + 11) * DETAIL_AMPS[o]
                    }
                    worley[index] = w
                    perlin[index] = n
                    index++
                }
            }
        }
        val r = normalizeToBytes(worley)
        val g = normalizeToBytes(perlin)
        val out = ByteArray(count * 2)
        for (i in 0 until count) {
            out[i * 2] = r[i]
            out[i * 2 + 1] = g[i]
        }
        return out
    }

    private fun normalizeToBytes(values: FloatArray): ByteArray {
        var min = Float.MAX_VALUE
        var max = -Float.MAX_VALUE
        for (v in values) {
            if (v < min) min = v
            if (v > max) max = v
        }
        val span = (max - min).takeIf { it > 1e-6f } ?: 1f
        val out = ByteArray(values.size)
        for (i in values.indices) {
            val n = ((values[i] - min) / span * 255f + 0.5f).toInt().coerceIn(0, 255)
            out[i] = n.toByte()
        }
        return out
    }

    private fun valueNoise(x: Float, y: Float, z: Float, period: Int, seed: Int): Float {
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val z0 = floor(z).toInt()
        val tx = smooth(x - x0)
        val ty = smooth(y - y0)
        val tz = smooth(z - z0)
        val xa = wrap(x0, period)
        val xb = wrap(x0 + 1, period)
        val ya = wrap(y0, period)
        val yb = wrap(y0 + 1, period)
        val za = wrap(z0, period)
        val zb = wrap(z0 + 1, period)
        val c000 = hash(xa, ya, za, seed)
        val c100 = hash(xb, ya, za, seed)
        val c010 = hash(xa, yb, za, seed)
        val c110 = hash(xb, yb, za, seed)
        val c001 = hash(xa, ya, zb, seed)
        val c101 = hash(xb, ya, zb, seed)
        val c011 = hash(xa, yb, zb, seed)
        val c111 = hash(xb, yb, zb, seed)
        val x00 = lerp(c000, c100, tx)
        val x10 = lerp(c010, c110, tx)
        val x01 = lerp(c001, c101, tx)
        val x11 = lerp(c011, c111, tx)
        return lerp(lerp(x00, x10, ty), lerp(x01, x11, ty), tz)
    }

    private fun worleyDistance(x: Float, y: Float, z: Float, period: Int, seed: Int): Float {
        val cx = floor(x).toInt()
        val cy = floor(y).toInt()
        val cz = floor(z).toInt()
        var best = Float.MAX_VALUE
        for (dz in -1..1) {
            val gz = cz + dz
            val wz = wrap(gz, period)
            for (dy in -1..1) {
                val gy = cy + dy
                val wy = wrap(gy, period)
                for (dx in -1..1) {
                    val gx = cx + dx
                    val wx = wrap(gx, period)
                    val px = gx + hash(wx, wy, wz, seed)
                    val py = gy + hash(wx, wy, wz, seed + 101)
                    val pz = gz + hash(wx, wy, wz, seed + 211)
                    val ddx = px - x
                    val ddy = py - y
                    val ddz = pz - z
                    val d2 = ddx * ddx + ddy * ddy + ddz * ddz
                    if (d2 < best) best = d2
                }
            }
        }
        return sqrt(best)
    }

    private fun hash(x: Int, y: Int, z: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + z * 2147483647 + seed * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777216f
    }

    private fun wrap(v: Int, period: Int): Int {
        val m = v % period
        return if (m < 0) m + period else m
    }

    private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
