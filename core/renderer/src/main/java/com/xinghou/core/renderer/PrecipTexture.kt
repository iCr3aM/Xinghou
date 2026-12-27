package com.xinghou.core.renderer

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 程序化降水贴图（不引入任何真实图片）：
 * - 256×256 4×4 雪花/雨滴图集：行 0 清晰雪晶、行 1 虚化雪景光斑、行 2 雨滴、行 3 雨丝；
 * - 256×256 可平铺噪声 LUT：R 低中频团块、G 高频湍流、B 风场扰动。
 * 由 GLES 主场景与文字上方前景云 Surface 共用，实现远近雪/雨分层与景深差异。
 */
internal object PrecipTexture {
    const val SIZE: Int = 256
    const val CELLS: Int = 4
    const val CELL: Int = 64

    private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

    private fun hash2(x: Int, y: Int): Float {
        var h = x * 374761393 + y * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return ((h and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat())
    }

    private fun periodicNoise(x: Float, y: Float, period: Int): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt()
        val xf = x - floor(x); val yf = y - floor(y)
        val u = xf * xf * (3f - 2f * xf); val v = yf * yf * (3f - 2f * yf)
        fun h(ix: Int, iy: Int): Float {
            val wx = ((ix % period) + period) % period
            val wy = ((iy % period) + period) % period
            return hash2(wx, wy)
        }
        val a = h(xi, yi); val b = h(xi + 1, yi); val c = h(xi, yi + 1); val d = h(xi + 1, yi + 1)
        return (a + (b - a) * u) + ((c + (d - c) * u) - (a + (b - a) * u)) * v
    }

    private fun fbm(x: Float, y: Float, basePeriod: Int, octaves: Int): Float {
        var sum = 0f; var amp = 0.5f; var period = basePeriod; var norm = 0f
        for (i in 0 until octaves) {
            sum += periodicNoise(x * period, y * period, period) * amp
            norm += amp
            amp *= 0.5f
            period *= 2
        }
        return sum / norm
    }

    private val cachedLut: ByteArray by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { generateLut() }
    private val cachedAtlas: ByteArray by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { generateAtlas() }

    fun lutBytes(): ByteArray = cachedLut

    fun atlasBytes(): ByteArray = cachedAtlas

    private fun generateLut(): ByteArray {
        val out = ByteArray(SIZE * SIZE * 4)
        for (py in 0 until SIZE) {
            val v = (py + 0.5f) / SIZE
            for (px in 0 until SIZE) {
                val u = (px + 0.5f) / SIZE
                val r = clamp01(fbm(u, v, 4, 2) * 0.72f + fbm(u, v, 8, 1) * 0.28f)
                val g = clamp01(fbm(u, v, 12, 2))
                val b = clamp01(fbm(u, v, 6, 1))
                val i = (py * SIZE + px) * 4
                out[i] = (r * 255f).toInt().coerceIn(0, 255).toByte()
                out[i + 1] = (g * 255f).toInt().coerceIn(0, 255).toByte()
                out[i + 2] = (b * 255f).toInt().coerceIn(0, 255).toByte()
                out[i + 3] = 255.toByte()
            }
        }
        return out
    }

    private fun segDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val pax = px - ax; val pay = py - ay
        val bax = bx - ax; val bay = by - ay
        val h = clamp01((pax * bax + pay * bay) / max(bax * bax + bay * bay, 1e-6f))
        val dx = pax - bax * h; val dy = pay - bay * h
        return sqrt(dx * dx + dy * dy)
    }

    private fun snowCrisp(col: Int, x: Float, y: Float): Float {
        val r = sqrt(x * x + y * y)
        if (r > 0.96f) return 0f
        return when (col) {
            0 -> {
                var d = 1f
                for (k in 0 until 6) {
                    val a = k * 1.0471976f
                    val ex = cos(a) * 0.82f; val ey = sin(a) * 0.82f
                    d = min(d, segDist(x, y, 0f, 0f, ex, ey))
                    val bx = cos(a) * 0.48f; val by = sin(a) * 0.48f
                    val ba1 = a + 0.85f; val ba2 = a - 0.85f
                    d = min(d, segDist(x, y, bx, by, bx + cos(ba1) * 0.24f, by + sin(ba1) * 0.24f))
                    d = min(d, segDist(x, y, bx, by, bx + cos(ba2) * 0.24f, by + sin(ba2) * 0.24f))
                }
                val line = 1f - smooth01(0.025f, 0.085f, d)
                clamp01(line * 0.95f + exp(-r * r / 0.018f) * 0.45f)
            }
            1 -> {
                // 六角薄片雪晶：实心柔边，避免远景缩小时退化成空心圆环
                val hex = max(abs(x), abs(y) * 0.866f + abs(x) * 0.5f)
                val plate = 1f - smooth01(0.46f, 0.62f, hex)
                val core = exp(-r * r / 0.06f) * 0.35f
                clamp01(plate * 0.86f + core)
            }
            2 -> {
                var d = 1f
                for (k in 0 until 8) {
                    val a = k * 0.7853982f
                    val r2 = if (k % 2 == 0) 0.78f else 0.55f
                    d = min(d, segDist(x, y, 0f, 0f, cos(a) * r2, sin(a) * r2))
                }
                val line = 1f - smooth01(0.022f, 0.075f, d)
                clamp01(line * 0.92f + exp(-r * r / 0.025f) * 0.5f)
            }
            else -> {
                var a = 0f
                val pts = arrayOf(floatArrayOf(-0.30f, -0.12f, 0.24f), floatArrayOf(0.26f, -0.22f, 0.18f), floatArrayOf(0.10f, 0.30f, 0.14f), floatArrayOf(-0.28f, 0.28f, 0.12f))
                for (p in pts) {
                    val dx = x - p[0]; val dy = y - p[1]
                    a = max(a, exp(-(dx * dx + dy * dy) / (p[2] * p[2])) * 0.9f)
                }
                clamp01(a)
            }
        }
    }

    private fun snowBokeh(col: Int, x: Float, y: Float): Float {
        // 虚化雪景光斑：柔边实心光斑，避免空心圆环和过大遮挡
        val r = sqrt(x * x + y * y)
        return when (col) {
            0 -> clamp01(smooth01(0.95f, 0.10f, r) * 0.82f + exp(-r * r / 0.16f) * 0.16f)
            1 -> clamp01(exp(-r * r / 0.22f) * 0.78f + smooth01(0.62f, 0.0f, r) * 0.20f)
            2 -> {
                val r2 = sqrt((x - 0.12f) * (x - 0.12f) + (y + 0.10f) * (y + 0.10f))
                clamp01(smooth01(0.86f, 0.14f, r) * 0.70f + exp(-r2 * r2 / 0.20f) * 0.22f)
            }
            else -> clamp01(exp(-r * r / 0.28f) * 0.74f + smooth01(0.80f, 0.12f, r) * 0.18f)
        }
    }

    private fun droplet(col: Int, x: Float, y: Float): Float {
        val r = sqrt(x * x + y * y)
        val body = smooth01(0.78f, 0.42f, r)
        val hiX = x + 0.18f; val hiY = y + 0.2f
        val hi = exp(-(hiX * hiX + hiY * hiY) / 0.045f) * 0.55f
        val rim = smooth01(0.80f, 0.68f, r) * (1f - smooth01(0.62f, 0.5f, r)) * 0.4f
        return when (col) {
            0 -> clamp01(body * 0.58f + hi + rim)
            1 -> clamp01(body * 0.42f + hi * 0.8f)
            2 -> clamp01(smooth01(0.85f, 0.55f, sqrt((x - 0.12f) * (x - 0.12f) + (y + 0.05f) * (y + 0.05f))) * 0.5f + hi * 0.5f)
            else -> clamp01(body * 0.36f + hi)
        }
    }

    private fun streak(col: Int, x: Float, y: Float): Float {
        val ay = abs(y)
        val width = (0.12f + 0.04f * col) * (1f - 0.55f * ay)
        val shape = smooth01(width, 0.0f, abs(x)) * smooth01(0.92f, 0.55f, ay)
        return clamp01(shape * (0.7f + 0.3f * (1f - ay)))
    }

    private fun smooth01(edge0: Float, edge1: Float, x: Float): Float {
        val t = clamp01((x - edge0) / (edge1 - edge0))
        return t * t * (3f - 2f * t)
    }

    private fun generateAtlas(): ByteArray {
        val out = ByteArray(SIZE * SIZE * 4)
        for (py in 0 until SIZE) {
            val cellRow = py / CELL
            val ly = ((py % CELL + 0.5f) / CELL) * 2f - 1f
            for (px in 0 until SIZE) {
                val cellCol = px / CELL
                val lx = ((px % CELL + 0.5f) / CELL) * 2f - 1f
                val a = when (cellRow) {
                    0 -> snowCrisp(cellCol, lx, ly)
                    1 -> snowBokeh(cellCol, lx, ly)
                    2 -> droplet(cellCol, lx, ly)
                    else -> streak(cellCol, lx, ly)
                }
                val i = (py * SIZE + px) * 4
                out[i] = 255.toByte()
                out[i + 1] = 255.toByte()
                out[i + 2] = 255.toByte()
                out[i + 3] = (clamp01(a) * 255f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }
}
