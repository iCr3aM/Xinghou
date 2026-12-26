package com.xinghou.core.scene

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 程序化回退的软件场景求值器（D3）：与 AGSL `SKY_AGSL` / `DECK_AGSL` / `SUN_AGSL` 使用同一套
 * 场景模型（[SceneLook]）、同一组噪声与现象公式（[SceneNoise]），
 * 仅降低内部分辨率、噪声倍频与云层数；质量档不改变轮廓、太阳位置与材质分布。
 */
object SceneSoftwareRenderer {

    fun render(
        look: SceneLook,
        width: Int,
        height: Int,
        phase: Float,
        octaves: Int,
        cloudLayers: Int,
        out: IntArray,
    ) {
        require(out.size >= width * height) { "out buffer too small" }
        val ctx = Ctx(look, width.toFloat() / max(height, 1).toFloat(), phase, octaves.coerceAtLeast(1), cloudLayers.coerceAtLeast(1))
        var idx = 0
        for (y in 0 until height) {
            val v = (y + 0.5f) / height
            for (x in 0 until width) {
                val u = (x + 0.5f) / width
                val c = ctx.pixel(u, v)
                val r = (c[0].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val g = (c[1].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                val b = (c[2].coerceIn(0f, 1f) * 255f + 0.5f).toInt()
                out[idx++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
    }
}

private class Ctx(
    val look: SceneLook,
    val aspect: Float,
    val t: Float,
    val octaves: Int,
    val cloudLayers: Int,
) {
    private fun n(x: Float, y: Float) = SceneNoise.vnoise(x, y)
    private fun fbm(x: Float, y: Float, oct: Int = octaves) = SceneNoise.fbm(x, y, oct)
    private fun ridged(x: Float, y: Float, oct: Int = octaves) = SceneNoise.ridged(x, y, oct)
    private fun ss(a: Float, b: Float, x: Float) = SceneNoise.smoothstep(a, b, x)
    private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
    private fun cl(x: Float, a: Float, b: Float) = x.coerceIn(a, b)
    private fun cl0(x: Float, a: Float, b: Float) = x.coerceIn(a, b)

    private val top = look.top.rgb()
    private val mid = look.mid.rgb()
    private val bot = look.bottom.rgb()
    private val cloudC = look.cloudColor.rgb()
    private val sunC = look.sunColor.rgb()

    private fun FloatArray.rgb() = floatArrayOf(this[0], this[1], this[2])
    private fun Color.rgb() = floatArrayOf(red, green, blue)

    private fun mixc(a: FloatArray, b: FloatArray, k: Float) = floatArrayOf(
        a[0] + (b[0] - a[0]) * k,
        a[1] + (b[1] - a[1]) * k,
        a[2] + (b[2] - a[2]) * k,
    )

    private fun mul(a: FloatArray, k: Float) = floatArrayOf(a[0] * k, a[1] * k, a[2] * k)

    private fun addIn(a: FloatArray, b: FloatArray, k: Float) {
        a[0] += b[0] * k; a[1] += b[1] * k; a[2] += b[2] * k
    }

    fun pixel(u: Float, v: Float): FloatArray {
        val col = when {
            look.isSun -> sunPixel(u, v)
            look.deck != null -> deckPixel(u, v, look.deck)
            else -> skyPixel(u, v)
        }
        // 与 AGSL 相同的收尾压暗与昼夜曝光，保证边缘与构图一致
        val exp = if (look.isSun) 1f else look.exposure
        val kx = mix(0.70f, 1f, ss(0f, 0.62f, u)) * exp
        val ky = mix(0.80f, 1f, ss(0f, 0.10f, v)) * exp
        col[0] *= kx * ky
        col[1] *= kx * ky
        col[2] *= kx * ky
        return col
    }

    // ---------- SKY_AGSL 移植 ----------

    private fun skyPixel(u: Float, v: Float): FloatArray {
        // 与 AGSL 同步：只保留天空、日月/光源天体展示与天气/气候/现象特效，不再绘制任何地表/地形
        val px = u * aspect
        val py = v
        var col = mixc(top, mid, ss(0f, 0.52f, v))
        col = mixc(col, bot, ss(0.44f, 0.94f, v))
        val sunX = look.sunPos.x
        val sunY = look.sunPos.y
        val moonX = look.moonPos.x
        val moonY = look.moonPos.y
        val night = look.night
        val daylight = look.daylight
        val dust = look.dust
        val cloud = look.cloud
        val precip = look.precip
        val mode = look.mode.toInt()
        val ph = look.phenomena

        fun sunGlow(strength: Float, blueSunset: Float = 0f) {
            val sdx = (u - sunX) * aspect
            val sdy = v - sunY
            val sd2 = sdx * sdx + sdy * sdy
            val sd = sqrt(sd2)
            addIn(col, sunC, exp(-sd * 5.2f) * 0.42f * strength)
            col = mixc(col, sunC, ss(0.075f, 0.018f, sd) * 0.75f * strength)
            if (blueSunset > 0.01f) {
                addIn(col, floatArrayOf(0.42f, 0.60f, 1f), exp(-sd * 4.5f) * 0.38f * blueSunset)
                col = mixc(col, floatArrayOf(0.70f, 0.84f, 1f), ss(0.075f, 0.015f, sd) * 0.52f * blueSunset)
            }
        }
        fun stars(thresh: Float, vis: Float, topCut: Float = 0.82f) {
            addIn(col, floatArrayOf(0.84f, 0.90f, 1f), SceneNoise.starfield(px * 150f, py * 150f, t, thresh) * vis * (1f - ss(0.42f, topCut, v)))
        }
        fun cloudLayer(flowSpeed: Float, cover: Float, tint: FloatArray) {
            val flow = t * flowSpeed
            val qx = px * 1.6f
            val qy = py * 2.3f
            val c1 = fbm(qx + flow, qy)
            val c2 = fbm(qx * 2.5f + flow * 1.6f, qy * 2.5f + 0.8f)
            val cov = ss(0.54f - 0.16f * cover, 0.80f, c1 * 0.76f + c2 * 0.32f)
            val shade = cl((c1 - fbm(qx + flow - 0.07f, qy + 0.06f)) * 5.5f + 0.55f, 0.18f, 1f)
            val cc = mixc(mul(tint, 0.42f), mul(tint, 1.22f), shade)
            col = mixc(col, cc, cov * (0.20f + 0.52f * cover))
        }
        fun moonDisc(cx: Float, cy: Float, radius: Float, phase: Float, earthshine: Float, addHalo: Boolean = true) {
            val mdx = (u - cx) * aspect
            val mdy = v - cy
            val mdist = sqrt(mdx * mdx + mdy * mdy)
            val theta = phase * 6.2831853f
            val mlx = sin(theta)
            val mlz = cos(theta)
            val mnx = if (mdist > 0.0001f) mdx / mdist else 0f
            val nz = sqrt(max(1f - (mdist * mdist) / (radius * radius), 0f))
            val lit = cl(mnx * (mdist / radius) * mlx + nz * mlz, 0f, 1f)
            val disc = ss(radius + 0.004f, radius, mdist)
            if (addHalo) addIn(col, floatArrayOf(1f, 0.96f, 0.86f), exp(-mdist * 14f) * 0.22f * (0.25f + 0.75f * lit))
            col = mixc(col, mixc(floatArrayOf(0.035f, 0.045f, 0.075f), floatArrayOf(1f, 0.98f, 0.92f), ss(0.02f, 0.85f, lit)), disc)
            addIn(col, floatArrayOf(0.10f, 0.15f, 0.26f), earthshine * exp(-mdist * 6f) * 0.28f)
        }

        when (mode) {
            0 -> {
                // 火星：尘暴分级尘幕 + 蓝调日落 + 星野
                sunGlow(0.55f - 0.42f * dust, ph.blueSunset)
                val grade = max(dust, ph.dustGrading * 0.45f)
                cloudLayer(2.4f, grade, cloudC)
                addIn(col, cloudC, n(px * 3.4f - t * 8f, py * 24f + t * 1.5f).pow(6f) * 0.30f * dust)
                stars(0.992f, 0.55f * night)
            }
            1 -> {
                // 地球：星野 + 月光 + 云层 + 雨雪/霜花/雨滴/闪电
                stars(0.988f, 0.9f * night, 0.85f)
                val mdx = max(0f, 1f - (u - moonX) * (u - moonX) - (v - moonY) * (v - moonY)) * 0f
                val sdx = (u - moonX) * aspect
                val sdy = v - moonY
                val md2 = sqrt(sdx * sdx + sdy * sdy)
                addIn(col, sunC, exp(-md2 * 4.2f) * mix(0.10f, 0.55f, daylight) + mdx)
                col = mixc(col, sunC, ss(0.075f, 0.022f, md2) * mix(0.18f, 0.52f, daylight))
                addIn(col, floatArrayOf(1f, 0.72f, 0.32f), daylight * exp(-md2 * 2.2f) * 0.22f)
                cloudLayer(1.8f, cloud, cloudC)
                if (ph.lightning > 0.01f) {
                    val flash = max(0f, sin(u * 14f + t * 6.2832f * 2f)).pow(20f) * ss(0.38f, 0.80f, fbm(px * 6f + t * 3f, py * 6f))
                    addIn(col, floatArrayOf(0.86f, 0.92f, 1f), flash * 0.85f * ph.lightning * ss(0.16f, 0.48f, v))
                }
                if (precip > 0.5f && precip < 1.5f) {
                    val rgy = py * 26f - t * 290f
                    val rcx = floor(px * 90f); val rcy = floor(rgy)
                    val rfx = (px * 90f - rcx) - 0.5f; val rfy = (rgy - rcy) - 0.5f
                    val rd = sqrt(((rfx - (SceneNoise.hash21(rcx + 1.7f, rcy + 1.7f) - 0.5f) * 0.6f) * 1.4f).pow(2f) + ((rfy - (SceneNoise.hash21(rcx + 4.3f, rcy + 4.3f) - 0.5f) * 0.2f) * 0.35f).pow(2f))
                    val rain = ss(0.16f, 0.02f, rd) * (if (SceneNoise.hash21(rcx, rcy) >= 0.972f) 1f else 0f)
                    addIn(col, floatArrayOf(0.68f, 0.85f, 0.96f), rain * 0.34f * ss(0.12f, 0.32f, v))
                } else if (precip > 1.5f) {
                    val sgx = px * 70f; val sgy = py * 70f + t * 10f
                    val scx = floor(sgx); val scy = floor(sgy)
                    val sfx = (sgx - scx) - 0.5f; val sfy = (sgy - scy) - 0.5f
                    val sdist = sqrt((sfx - (SceneNoise.hash21(scx + 2.1f, scy + 2.1f) - 0.5f) * 0.6f).pow(2f) + (sfy - (SceneNoise.hash21(scx + 6.3f, scy + 6.3f) - 0.5f) * 0.6f).pow(2f))
                    val flake = ss(0.11f, 0.02f, sdist) * (if (SceneNoise.hash21(scx, scy) >= 0.982f) 1f else 0f)
                    val tw = 0.55f + 0.45f * sin(t * 3.1416f + SceneNoise.hash21(scx + 9.1f, scy + 9.1f) * 6.28f)
                    addIn(col, floatArrayOf(0.92f, 0.95f, 1f), flake * tw * 0.55f * ss(0.14f, 0.32f, v))
                }
                if (ph.frost > 0.01f) {
                    val fh = SceneNoise.hash21(floor(px * 36f) + 4.7f, floor(py * 36f) + 4.7f)
                    addIn(col, floatArrayOf(0.86f, 0.94f, 1f), (if (fh >= 0.86f) 1f else 0f) * (ss(0.55f, 1f, v) + ss(0.35f, 0f, min(u, 1f - u))) * 0.16f * ph.frost)
                }
                if (ph.raindrop > 0.01f) {
                    val dh = SceneNoise.hash21(floor(px * 26f) + 3.3f, floor(py * 26f) + 3.3f)
                    addIn(col, floatArrayOf(0.72f, 0.86f, 1f), (if (dh >= 0.78f) 1f else 0f) * 0.14f * ph.raindrop)
                }
            }
            2 -> {
                // 金星：硫酸云覆盖 + 超旋云带 + 硫酸云闪电（无地表）
                val flow = t * 0.9f * (1f + 0.6f * ph.venusSuperRotation)
                val nn = fbm(px * 1.3f + flow, py * 2.4f + flow * 0.2f)
                val bands = 0.5f + 0.5f * sin(v * 22f + nn * 4f + flow)
                col = mixc(col, cloudC, bands * 0.32f * max(ph.sulfuric, 0.25f))
                addIn(col, sunC, exp(-abs(v - 0.62f) * 8f) * 0.25f)
                if (ph.lightning > 0.01f) {
                    val vf = max(0f, sin(u * 11f + t * 6.2832f * 2f)).pow(16f) * ss(0.45f, 0.82f, fbm(px * 5f + t * 2.5f, py * 5f))
                    addIn(col, floatArrayOf(1f, 0.92f, 0.72f), vf * 0.7f * ph.lightning)
                }
            }
            3 -> {
                // 月球：星野 + 银河淡带 + 真实月相月盘（无月面地表）
                val starVis = mix(1f, 0.10f, daylight)
                stars(0.986f, 0.95f * starVis, 0.82f)
                val mw = (v - 0.34f - 0.10f * sin(u * 3.2f + 0.7f)) * 4f
                addIn(col, floatArrayOf(0.34f, 0.42f, 0.68f), exp(-mw * mw) * (0.22f + 0.34f * fbm(px * 3f, py * 6f + t * 0.02f)) * starVis)
                moonDisc(0.78f, 0.20f, 0.032f, look.moonPhase, look.earthshine)
            }
            4 -> {
                // 冥王星：星野 + 微光 + 薄霾 + 冷色天体盘
                stars(0.992f, 0.9f)
                sunGlow(0.5f)
                addIn(col, cloudC, fbm(px * 2f + t * 0.05f, py * 5f) * 0.16f * ss(0.15f, 0.85f, v) * max(ph.hazeLayers.toFloat(), 1f))
                val pdx = (u - 0.80f) * aspect; val pdy = v - 0.46f
                val pdist = sqrt(pdx * pdx + pdy * pdy)
                if (pdist < 0.075f) {
                    col = mixc(col, mixc(bot, floatArrayOf(0.82f, 0.86f, 0.94f), 0.55f + 0.35f * fbm(px * 9f + 3f, py * 9f)), ss(0.075f, 0.070f, pdist) * 0.85f * ph.plutoHeart.coerceAtLeast(0.5f))
                }
            }
            5 -> {
                // 超深渊：海雪 + 生物发光
                col = mixc(mul(top, 0.42f), mul(bot, 0.30f), ss(0f, 0.95f, v))
                val gx = px * 26f; val gy = py * 20f - t * 2.2f
                val cx = floor(gx); val cy = floor(gy)
                val fx = (gx - cx) - 0.5f; val fy = (gy - cy) - 0.5f
                val dx = fx - (SceneNoise.hash21(cx + 3.1f, cy + 3.1f) - 0.5f) * 0.62f
                val dy = fy - (SceneNoise.hash21(cx + 7.7f, cy + 7.7f) - 0.5f) * 0.62f
                val dist = sqrt(dx * dx + dy * dy)
                val seed = SceneNoise.hash21(cx + 11.3f, cy + 11.3f)
                val snow = ss(0.018f + 0.030f * SceneNoise.hash21(cx + 5.9f, cy + 5.9f), 0f, dist)
                val drift = 0.45f + 0.55f * sin(t * 3.1416f + seed * 6.2832f)
                addIn(col, cloudC, snow * (if (seed >= 0.70f) 1f else 0f) * (0.07f + 0.13f * drift) * (0.35f + 0.65f * ph.deepSeaSnow))
                addIn(col, floatArrayOf(0.30f, 0.72f, 0.80f), ss(0.075f, 0f, dist) * (if (seed >= 0.992f) 1f else 0f) * (0.30f + 0.30f * sin(t * 2f + seed * 18f)))
            }
            6 -> {
                // 水星：强日 + 星野 + 钠尾
                stars(0.993f, 0.8f * mix(1f, 0.15f, daylight), 0.82f)
                sunGlow(1.0f)
                val tailX = u - sunX; val tailY = v - sunY
                val tail = exp(-abs(tailY) * 14f) * ss(-0.12f, 0.65f, tailX) * exp(-max(tailX, 0f) * 2.6f)
                addIn(col, floatArrayOf(0.98f, 0.82f, 0.52f), tail * 0.28f * ph.mercurySodiumTail)
            }
            7 -> {
                // 系外岩石行星：红矮星微光 + 薄云
                stars(0.990f, 0.9f, 0.82f)
                sunGlow(0.9f)
                cloudLayer(0.8f, 0.4f, cloudC)
            }
            8 -> {
                // 高海拔第一视角：天空 + 日晕/幻日 + 旗云/荚状云/吹雪 + 云海 + 星空/月相
                val horizon = 0.60f + 0.012f * sin(u * 2.6f + 0.4f)
                val skyHigh = mixc(floatArrayOf(0.10f, 0.26f, 0.54f), floatArrayOf(0.015f, 0.030f, 0.082f), night)
                val skyLow = mixc(floatArrayOf(0.56f, 0.74f, 0.92f), floatArrayOf(0.09f, 0.15f, 0.27f), night)
                col = mixc(skyHigh, skyLow, ss(0f, horizon, v))
                addIn(col, floatArrayOf(0.95f, 0.45f, 0.22f), exp(-abs(v - horizon) * 12f) * 0.35f * daylight * (1f - daylight))
                if (night > 0.5f) {
                    stars(0.984f, 0.95f, 0.70f)
                    moonDisc(0.82f, 0.46f, 0.032f, look.moonPhase, look.earthshine)
                } else {
                    sunGlow(0.9f)
                    val sdx = (u - sunX) * aspect; val sdy = v - sunY
                    val sdLen = sqrt(sdx * sdx + sdy * sdy)
                    addIn(col, sunC, (ss(0.012f, 0f, abs(sdLen - 0.30f)) * 0.32f * 0.5f + ss(0.022f, 0f, sqrt((abs(sdx) - 0.32f).pow(2f) + (sdy * 1.4f).pow(2f))) * 0.42f * 0.7f) * (0.35f + 0.65f * cloud))
                }
                val wisp = fbm(u * 2.4f + t * 0.04f, v * 9f + 2f)
                addIn(col, mixc(floatArrayOf(0.86f, 0.91f, 0.98f), floatArrayOf(0.20f, 0.24f, 0.34f), night), ss(0.56f, 0.90f, wisp) * ss(horizon - 0.34f, horizon - 0.08f, v) * (1f - ss(horizon - 0.02f, horizon + 0.06f, v)) * 0.14f * (0.5f + 0.5f * cloud))
                val lentY = horizon - 0.26f + 0.025f * sin(u * 4f + t * 0.25f)
                addIn(col, mixc(floatArrayOf(0.84f, 0.90f, 0.98f), floatArrayOf(0.22f, 0.26f, 0.36f), night), exp(-abs(v - lentY) * 34f) * ss(0.08f, 0.35f, u) * (1f - ss(0.62f, 0.92f, u)) * ss(0.34f, 0.76f, fbm(u * 4.2f - t * 0.12f, v * 18f)) * 0.26f * cloud)
                if (precip > 1.5f) {
                    val bgx = u * 42f - t * 18f; val bgy = v * 26f + t * 3f
                    val bcx = floor(bgx); val bcy = floor(bgy)
                    val bfx = (bgx - bcx) - 0.5f; val bfy = (bgy - bcy) - 0.5f
                    val ox = SceneNoise.hash21(bcx + 7.1f, bcy + 7.1f) * 0.4f; val oy = SceneNoise.hash21(bcx + 2.3f, bcy + 2.3f) * 0.3f
                    val bd = sqrt(((bfx - ox) * 1.6f).pow(2f) + ((bfy - oy) * 0.5f).pow(2f))
                    addIn(col, floatArrayOf(0.92f, 0.96f, 1f), ss(0.16f, 0.02f, bd) * (if (SceneNoise.hash21(bcx + 5.7f, bcy + 5.7f) >= 0.74f) 1f else 0f) * 0.34f * ss(horizon - 0.02f, horizon + 0.30f, v))
                }
                val below = v - horizon
                if (below > 0f) {
                    val z = 1f / (below + 0.05f)
                    val cqx = (u - 0.5f) * z * 0.62f + t * 0.14f; val cqy = z * 0.34f
                    val cn1 = fbm(cqx * 0.9f, cqy * 0.9f)
                    val cn2 = fbm(cqx * 0.55f + t * 0.08f, cqy * 0.55f + 2.7f)
                    val mixv = cl((0.5f + 0.5f * sin(z * 0.85f + cn1 * 6f + cn2 * 2.4f + t * 0.42f)) * 0.5f + cn1 * 0.46f, 0f, 1f)
                    val seaDark = mixc(floatArrayOf(0.46f, 0.58f, 0.76f), floatArrayOf(0.05f, 0.08f, 0.14f), night)
                    val seaLight = mixc(floatArrayOf(0.92f, 0.96f, 1f), floatArrayOf(0.22f, 0.28f, 0.42f), night)
                    var sea = mixc(seaDark, seaLight, mixv)
                    val lit = cl(0.46f + (cn1 - fbm((cqx + 0.14f) * 0.9f, (cqy + 0.10f) * 0.9f)) * 3.4f, 0.12f, 1.15f)
                    sea = mul(sea, 0.66f + 0.46f * lit)
                    col = mixc(col, sea, ss(horizon - 0.02f, horizon + 0.04f, v) * (0.35f + 0.65f * cloud))
                    col = mixc(col, seaLight, exp(-abs(below) * 26f) * 0.22f * (0.4f + 0.6f * cloud))
                }
            }
            9 -> {
                // 黑洞：阴影 + 光子环 + 集束吸积盘
                col = mixc(top, bot, ss(0f, 1f, v))
                val dx = (u - 0.56f) * aspect; val dy = v - 0.42f
                val dist = sqrt(dx * dx + dy * dy); val ang = atan2(dy, dx)
                val disk = ss(0.34f, 0.05f, abs(dy - 0.06f * sin(ang * 2f)) / (0.18f + 0.06f * u))
                val mask = ss(0.07f, 0.16f, dist) * (1f - ss(0.30f, 0.42f, dist))
                val beam = 1f + 0.45f * ph.blackHoleBeaming * ss(-0.4f, 1f, sin(ang))
                col = mixc(col, mixc(floatArrayOf(1f, 0.42f, 0.12f), floatArrayOf(1f, 0.86f, 0.55f), ss(0f, 0.4f, dist)), cl(disk * mask * (0.70f + 0.25f * sin(ang * 6f + t * 6.2832f)) * beam, 0f, 1f))
                addIn(col, floatArrayOf(1f, 0.68f, 0.32f), exp(-abs(dist - 0.105f) * 42f) * 0.95f)
                addIn(col, floatArrayOf(1f, 0.45f, 0.15f), exp(-dist * 7f) * 0.42f)
                col = mixc(col, floatArrayOf(0.008f, 0.004f, 0.006f), ss(0.115f, 0.085f, dist))
            }
            10 -> {
                // 超新星：壳层/丝状辐射
                val dx = (u - 0.5f) * aspect; val dy = v - 0.44f
                val dist = sqrt(dx * dx + dy * dy)
                val nn = fbm(atan2(dy, dx) * 2.4f, dist * 7f + t * 1.6f)
                val shell = exp(-abs(dist - (0.20f + 0.02f * sin(t * 6.2832f))) * 15f) * (0.5f + 0.5f * nn)
                addIn(col, mixc(floatArrayOf(1f, 0.38f, 0.12f), floatArrayOf(0.55f, 0.78f, 1f), nn), shell * 1.05f * (0.45f + 0.55f * ph.supernovaFilaments))
                addIn(col, floatArrayOf(1f, 0.82f, 0.55f), exp(-dist * 9f) * (0.35f + 0.35f * fbm(u * 5f + t, v * 5f)) * 0.9f * (0.45f + 0.55f * ph.supernovaFilaments))
            }
            11 -> {
                // 磁星：磁场弧与极冠
                col = mixc(top, mid, ss(0f, 0.8f, v))
                val dx = (u - 0.5f) * aspect; val dy = v - 0.42f
                val dist = sqrt(dx * dx + dy * dy); val ang = atan2(dy, dx)
                for (i in 0 until 4) {
                    val fi = i.toFloat()
                    val rr = 0.12f + fi * 0.075f
                    addIn(col, floatArrayOf(0.62f, 0.86f, 1f), exp(-abs(dist - rr) * 34f) * (0.55f + 0.45f * sin(ang * 3f + fi * 1.7f + t * 6.2832f)) * (0.65f - fi * 0.10f) * (0.45f + 0.55f * ph.magnetarArcs))
                }
                addIn(col, floatArrayOf(0.85f, 0.95f, 1f), exp(-dist * 22f) * 1.3f)
            }
            12 -> {
                // 土卫六：橙色浓霾分层 + 甲烷雨
                val ref = 0.64f + 0.012f * sin(u * 3f + t * 6.2832f)
                col = mixc(mul(top, 0.7f), mid, ss(0f, 1f, v))
                addIn(col, sunC, exp(-abs(v - ref) * 9f) * 0.45f)
                val sdx = (u - 0.72f) * aspect; val sdy = v - 0.24f
                addIn(col, sunC, exp(-sqrt(sdx * sdx + sdy * sdy) * 6f) * 0.35f)
                for (i in 0 until min(ph.hazeLayers, 3)) {
                    val fi = i.toFloat()
                    val bandY = ref * (0.36f + fi * 0.22f)
                    addIn(col, cloudC, exp(-abs(v - bandY) * (9f + fi * 3f)) * (0.55f + 0.45f * fbm(u * (2.4f + fi) + t * (0.3f + fi * 0.2f), v * 9f + fi * 2f)) * (0.14f - fi * 0.03f))
                }
                addIn(col, cloudC, fbm(u * 2.4f + t * 0.6f, v * 9f) * 0.18f)
                if (ph.methaneRain > 0.01f) {
                    val rgx = px * 76f; val rgy = py * 22f - t * 240f
                    val rcx = floor(rgx); val rcy = floor(rgy)
                    val rf = (rgx - rcx) - 0.5f; val rfy = (rgy - rcy) - 0.5f
                    val rd = sqrt(((rf - (SceneNoise.hash21(rcx + 1.7f, rcy + 1.7f) - 0.5f) * 0.6f) * 1.4f).pow(2f) + ((rfy - (SceneNoise.hash21(rcx + 4.3f, rcy + 4.3f) - 0.5f) * 0.2f) * 0.32f).pow(2f))
                    val rain = ss(0.16f, 0.02f, rd) * (if (SceneNoise.hash21(rcx, rcy) >= 0.966f) 1f else 0f)
                    addIn(col, floatArrayOf(0.86f, 0.72f, 0.42f), rain * 0.34f * ph.methaneRain * ss(0.10f, 0.30f, v))
                }
            }
            13 -> {
                // 木卫一：暗夜天空 + 多火山羽流
                col = mixc(top, mid, ss(0f, 1f, v))
                addIn(col, sunC, exp(-abs(v - 0.68f) * 10f) * 0.25f)
                val hline = 0.68f
                for ((cx, amp) in listOf(0.34f to 0.9f, 0.68f to 0.55f)) {
                    val ppx = u - cx; val ppy = v - hline
                    val plume = exp(-abs(ppx) * 25f) * ss(0.32f, 0f, ppy) * (0.5f + 0.5f * fbm(u * 13f + t * 1.8f + cx, v * 6f))
                    addIn(col, floatArrayOf(1f, 0.60f, 0.17f), plume * amp * ph.plume)
                }
            }
            14 -> {
                // 土卫二：冰质星野 + 间歇喷泉羽流
                col = mixc(top, mid, ss(0f, 1f, v))
                stars(0.990f, 0.75f, 0.85f)
                addIn(col, sunC, exp(-abs(v - 0.72f) * 12f) * 0.18f)
                if (ph.geyser > 0.01f) {
                    for (i in 0 until 4) {
                        val x = 0.24f + i * 0.17f
                        val plume = exp(-abs(u - x - 0.02f * sin(v * 40f + t * 6.2832f)) * 80f) * ss(0.70f, 0.32f, v) * ss(0f, 0.06f, 0.70f - v)
                        addIn(col, floatArrayOf(0.78f, 0.90f, 1f), plume * 0.48f * ph.geyser * (0.5f + 0.5f * ph.icePlain))
                    }
                }
            }
            15 -> {
                // 熔岩行星：炽热天幕 + 岩雨 + 熔岩世界微光
                col = mixc(top, mid, ss(0f, 1f, v))
                addIn(col, floatArrayOf(1f, 0.42f, 0.10f), exp(-abs(v - 0.62f) * 7f) * 0.55f)
                val heat = fbm(u * 3f + t * 0.3f, v * 6f - t * 0.4f)
                addIn(col, floatArrayOf(1f, 0.45f, 0.14f), ss(0.55f, 0.90f, heat) * 0.22f * ss(0.25f, 0.9f, v))
                if (ph.rockRain > 0.01f) {
                    val rgx = px * 58f; val rgy = py * 18f - t * 210f
                    val rcx = floor(rgx); val rcy = floor(rgy)
                    val rf = (rgx - rcx) - 0.5f; val rfy = (rgy - rcy) - 0.5f
                    val rd = sqrt(((rf - (SceneNoise.hash21(rcx + 2.7f, rcy + 2.7f) - 0.5f) * 0.5f) * 1.5f).pow(2f) + ((rfy - (SceneNoise.hash21(rcx + 6.3f, rcy + 6.3f) - 0.5f) * 0.2f) * 0.30f).pow(2f))
                    val rock = ss(0.15f, 0.02f, rd) * (if (SceneNoise.hash21(rcx, rcy) >= 0.968f) 1f else 0f)
                    addIn(col, floatArrayOf(1f, 0.56f, 0.18f), rock * 0.62f * ph.rockRain * ss(0.10f, 0.30f, v))
                }
                val ldx = (u - 0.80f) * aspect; val ldy = v - 0.46f
                addIn(col, floatArrayOf(1f, 0.52f, 0.18f), exp(-sqrt(ldx * ldx + ldy * ldy) * 10f) * 0.35f)
            }
            16 -> {
                // 银河系盘内：星系带 + 尘埃暗纹 + 双星野
                val bx = u - 0.5f; val by = v - (0.42f + 0.20f * (u - 0.5f))
                val bd = by * 3.6f
                val dustN = fbm(bx * 4f + t * 0.04f, by * 8f)
                val lane = exp(-(bd * bd)) * (0.50f + 0.50f * dustN)
                val bandCol = mixc(floatArrayOf(0.70f, 0.78f, 0.98f), floatArrayOf(1f, 0.90f, 0.70f), 0.35f + 0.45f * dustN)
                addIn(col, bandCol, lane * 0.42f * (0.45f + 0.55f * ph.galaxyArms))
                val laneOffset = abs(bd) - 0.30f
                col = mixc(col, mul(col, 0.55f), exp(-laneOffset * laneOffset * 30f) * (0.5f + 0.5f * dustN) * 0.5f * (0.45f + 0.55f * ph.galaxyArms))
                addIn(col, floatArrayOf(0.82f, 0.89f, 1f), SceneNoise.starfield(px * 150f, py * 150f, t, 0.988f) * 0.85f * (1f - ss(0.72f, 1f, v)))
            }
            else -> {
                cloudLayer(1.2f, cloud, cloudC)
            }
        }
        // 与 AGSL 一致的收尾压暗（保留文字对比度）
        col = mixc(col, mul(cloudC, 0.5f), 0f)
        val shadeX = mix(0.70f, 1f, ss(0f, 0.62f, u))
        val shadeY = mix(0.80f, 1f, ss(0f, 0.10f, v))
        return mul(mul(col, look.exposure), shadeX * shadeY)
    }

    // ---------- DECK_AGSL 移植 ----------

    private fun deckPixel(u: Float, v: Float, deck: CloudDeckLook): FloatArray {
        val px = u * aspect
        val py = v
        val style = deck.style
        val skyHigh = deck.skyHigh.rgb()
        val skyLow = deck.skyLow.rgb()
        val cloudLight = deck.cloudLight.rgb()
        val cloudDark = deck.cloudDark.rgb()
        val glow = deck.glow.rgb()
        val cloud = look.deckCover
        val storm = look.deckStorm
        val horizon = 0.56f + 0.010f * sin(u * 2.2f + t * 6.2832f)
        val sunPosX = if (style > 3.5f) 0.68f else 0.76f
        val sunPosY = horizon - 0.06f
        val sdx = (u - sunPosX) * aspect
        val sdy = v - sunPosY
        val sdist = sqrt(sdx * sdx + sdy * sdy)
        val skyT = 1f - ss(0f, horizon + 0.06f, v)
        var col = mixc(skyLow, skyHigh, cl(skyT, 0f, 1f).pow(0.72f))
        addIn(col, glow, exp(-abs(v - horizon) * 10f) * 0.26f)
        addIn(col, glow, exp(-sdist * (if (style > 3.5f) 3.2f else 2.6f)) * (if (style > 3.5f) 0.62f else 0.46f))
        col = mixc(col, mul(glow, 1.08f), ss(0.075f, 0.018f, sdist) * (if (style > 3.5f) 0.55f else 0.40f))
        val skyWisp = fbm(px * 2.2f + t * 0.20f, py * 7f + 1.3f)
        val wispMask = ss(0.56f, 0.86f, skyWisp) * ss(horizon + 0.02f, horizon + 0.16f, v) * ss(0f, 0.10f, v - horizon)
        addIn(col, cloudLight, wispMask * 0.14f * cloud * (1f - skyT))
        if (style > 0.5f && style < 1.5f) {
            val ringDist = abs((v - 0.25f) - 0.20f * (u - 0.5f) - 0.05f)
            val ring = ss(0.052f, 0f, ringDist) * (0.40f + 0.28f * sin(u * 9f))
            val ringGap = 1f - 0.65f * look.phenomena.saturnRingGap * ss(0.007f, 0f, abs(ringDist - 0.014f))
            val ringShadow = 1f - 0.28f * look.phenomena.saturnRingGap * ss(0.04f, 0f, abs(v - (horizon + 0.10f)))
            addIn(col, cloudLight, ring * ringGap * ringShadow * 0.40f * look.phenomena.ring * ss(0f, 0.22f, u) * (1f - ss(0.78f, 1f, u)))
        }
        if (style > 1.5f && style < 2.5f) {
            val ringDist = abs((v - 0.23f) - 0.16f * (u - 0.5f))
            addIn(col, cloudLight, ss(0.022f, 0f, ringDist) * 0.14f)
        }
        if (v > horizon - 0.03f) {
            val below = max(v - horizon + 0.03f, 0.0008f)
            val z = 1f / (below + 0.042f)
            val stormWarp = storm * sin(z * 0.22f + t * 3f) * 0.18f
            val q1x = (u - 0.5f) * z * 0.55f + t * 0.15f + stormWarp + look.spin * 6.2832f
            val q1y = z * 0.30f
            val n1 = fbm(q1x * 0.9f, q1y * 0.9f)
            val w = fbm(q1x * 0.55f + t * 0.08f, q1y * 0.55f + 2.7f)
            val bands = 0.5f + 0.5f * sin(z * 0.82f + n1 * 6f + w * 2.4f + t * 0.42f)
            val baseMix = cl(bands * 0.52f + n1 * 0.46f, 0f, 1f)
            var cloudCol = mixc(cloudDark, cloudLight, baseMix)
            val n1b = fbm((q1x + 0.14f) * 0.9f, (q1y + 0.10f) * 0.9f)
            val lit = cl(0.46f + (n1 - n1b) * 3.4f + (1f - below) * 0.18f, 0.14f, 1.18f)
            cloudCol = mul(cloudCol, mix(0.62f, 1.12f, lit))
            cloudCol = mixc(cloudCol, glow, lit.pow(3f) * 0.18f)
            val detailSum = floatArrayOf(0f, 0f, 0f)
            var detailWeight = 0f
            for (i in 0 until min(cloudLayers, 3)) {
                val fi = i.toFloat()
                val shiftX = sin(z * 0.17f + fi) * storm * 0.12f
                val shiftY = cos(z * 0.13f - fi) * storm * 0.12f
                val qix = (u - 0.5f) * z * (0.86f + fi * 0.42f) + t * (0.14f + fi * 0.07f) + shiftX
                val qiy = z * (0.38f + fi * 0.24f) + fi * 5.3f + shiftY
                val ni = fbm(qix * (1.2f + fi * 0.38f), qiy * (1.2f + fi * 0.38f))
                val niche = fbm(qix * 2.6f - t * 0.2f, qiy * 2.6f + fi)
                val dens = ss(0.34f, 0.78f, ni * 0.68f + niche * 0.36f) * (0.48f + 0.52f * cloud)
                val lightI = cl(0.34f + (ni - niche) * 1.8f + (1f - fi / 3f) * 0.24f, 0.10f, 1.18f)
                var layerCol = mixc(cloudDark, cloudLight, lightI)
                layerCol = mixc(layerCol, glow, lightI.pow(3f) * 0.24f)
                addIn(detailSum, layerCol, dens)
                detailWeight += dens
            }
            cloudCol = mixc(cloudCol, mul(detailSum, 1f / max(detailWeight, 0.001f)), cl(detailWeight * 0.48f, 0f, 0.82f))
            cloudCol = mixc(cloudCol, mul(skyLow, 1.08f), (1f - ss(0f, 0.10f, below)) * 0.72f)
            cloudCol = mul(cloudCol, 0.70f + 0.30f * ss(0f, 0.22f, below))
            val deckMask = ss(horizon - 0.028f, horizon + 0.016f, v)
            col = mixc(col, cloudCol, deckMask)
            if (style < 0.5f) {
                val vpx = (u - 0.62f) * aspect
                val vpy = (v - (horizon + 0.13f)) * 2.4f
                val vd = sqrt(vpx * vpx + vpy * vpy)
                val swirl = fbm(atan2(vpy, vpx) * 2f + t * 0.6f, vd * 5f)
                val vortex = ss(0.16f, 0.04f, vd) * (0.65f + 0.35f * swirl)
                col = mixc(col, floatArrayOf(0.78f, 0.36f, 0.24f), vortex * 0.55f * max(look.phenomena.vortex, 0.2f))
            } else if (style > 2.5f && style < 3.5f) {
                val vpx = (u - 0.66f) * aspect
                val vpy = (v - (horizon + 0.12f)) * 2.2f
                col = mul(col, mix(1f, 0.55f, ss(0.14f, 0.04f, sqrt(vpx * vpx + vpy * vpy))))
            } else if (style > 3.5f && style < 4.5f) {
                val vpx = (u - 0.60f) * aspect
                val vpy = (v - (horizon + 0.12f)) * 2.4f
                val vd = sqrt(vpx * vpx + vpy * vpy)
                val swirl = fbm(atan2(vpy, vpx) * 2f - t * 0.8f, vd * 4.5f)
                col = mixc(col, glow, ss(0.13f, 0.035f, vd) * (0.36f + 0.26f * swirl))
            }
            if (style > 1.5f && style < 5.5f) {
                val streak = fbm((u * 2.2f - t * 0.9f) * 2f, (v - horizon) * 16f)
                val cirrus = ss(0.62f, 0.86f, streak) * (1f - ss(horizon + 0.02f, horizon + 0.25f, v)) * ss(0f, 0.04f, v - horizon)
                addIn(col, cloudLight, cirrus * (if (style > 3.5f) 0.22f else 0.16f))
            }
            if (style > 5.5f) {
                addIn(col, glow, 0.10f * (1f - ss(horizon, horizon + 0.36f, v)))
            }
            val ironRain = look.phenomena.ironRain
            if (ironRain > 0.01f) {
                val rgx = px * 66f
                val rgy = py * 20f - t * 235f
                val rcx = floor(rgx)
                val rcy = floor(rgy)
                val rfx = (rgx - rcx) - 0.5f
                val rfy = (rgy - rcy) - 0.5f
                val rox = (SceneNoise.hash21(rcx + 2.1f, rcy + 2.1f) - 0.5f) * 0.5f
                val roy = (SceneNoise.hash21(rcx + 6.7f, rcy + 6.7f) - 0.5f) * 0.2f
                val rdx = (rfx - rox) * 1.5f
                val rdy = (rfy - roy) * 0.30f
                val rd = sqrt(rdx * rdx + rdy * rdy)
                val iron = (if (SceneNoise.hash21(rcx, rcy) >= 0.966f) 1f else 0f) * ss(0.15f, 0.02f, rd)
                addIn(col, floatArrayOf(0.92f, 0.86f, 0.78f), iron * 0.55f * ironRain * ss(horizon, horizon + 0.36f, v))
            }
            if (style < 0.5f || (style > 3.5f && style < 4.5f) || storm > 0.72f) {
                val flash = max(0f, sin(u * 17f + t * 6.2832f * 3f)).pow(18f) * ss(0.42f, 0.85f, fbm(u * 9f + t * 2f, v * 7f))
                val flick = ss(0.86f, 1f, sin(t * 6.2832f * 7f + u * 12f))
                addIn(col, floatArrayOf(0.86f, 0.92f, 1f), flash * flick * 0.78f * ss(horizon, horizon + 0.30f, v))
            }
        }
        col = mixc(col, mul(skyLow, 0.45f), ss(0.88f, 1f, v) * 0.5f)
        col = mul(col, mix(0.62f, 1f, ss(0f, 0.62f, u)) * mix(0.78f, 1f, ss(0f, 0.14f, v)))
        return col
    }

    // ---------- SUN_AGSL 移植 ----------

    private fun sunPixel(u: Float, v: Float): FloatArray {
        val pxx = (u - 0.5f) * aspect
        val pyy = v - 0.5f
        val r = sqrt(pxx * pxx + pyy * pyy)
        val discR = 0.40f
        val inDisc = ss(discR, discR - 0.006f, r)
        var col = floatArrayOf(0.012f, 0.006f, 0.004f)
        val ang = atan2(pyy, pxx)
        val streamer = 0.55f + 0.45f * sin(ang * 9f + t * 1.4f) * sin(ang * 4f - t * 0.8f)
        val corona = exp(-max(r - discR, 0f) * 7.5f) * (0.55f + 0.45f * streamer)
        addIn(col, floatArrayOf(1f, 0.72f, 0.38f), corona * 0.55f)
        addIn(col, floatArrayOf(1f, 0.92f, 0.76f), exp(-max(r - discR, 0f) * 26f) * 0.65f)
        for (i in 0 until 4) {
            val fi = i.toFloat()
            val pa = -2.4f + fi * 1.25f + 0.35f * sin(t * 2f + fi * 1.7f)
            val arcR = discR + 0.035f + 0.025f * sin(fi * 2.3f + t * 1.1f)
            val da = abs(atan2(sin(ang - pa), cos(ang - pa)))
            val promRing = exp(-abs(r - arcR) * 90f) * (1f - ss(0.10f, 0.24f, da))
            addIn(col, floatArrayOf(1f, 0.42f, 0.16f), promRing * 0.85f * (0.55f + 0.75f * look.phenomena.solarActivity))
            addIn(col, floatArrayOf(1f, 0.68f, 0.30f), exp(-abs(r - arcR) * 34f) * (1f - ss(0.12f, 0.30f, da)) * 0.22f)
        }
        if (inDisc > 0.001f) {
            val spx = pxx / discR
            val spy = pyy / discR
            val rn = sqrt(spx * spx + spy * spy)
            val mu = sqrt(max(1f - rn * rn, 0f))
            val gqx = spx * 8.0f
            val gqy = spy * 8.0f
            val g1 = fbm(gqx + t * 0.05f, gqy)
            val g2 = fbm(gqx * 2.3f + 1.7f, gqy * 2.3f + 0.6f - t * 0.04f)
            val granule = ss(0.34f, 0.66f, g1 * 0.62f + g2 * 0.38f)
            val lanes = ss(0.18f, 0.44f, g1 * 0.62f + g2 * 0.38f)
            var plasma = mixc(floatArrayOf(1f, 0.46f, 0.16f), floatArrayOf(1f, 0.78f, 0.40f), lanes)
            plasma = mixc(plasma, floatArrayOf(1f, 0.97f, 0.88f), granule * 0.72f)
            val spotField = fbm(spx * 2.1f + 4.3f, spy * 2.1f + 1.1f)
            val d1x = (spx - 0.30f) * 1.0f
            val d1y = (spy + 0.16f) * 0.86f
            val d1 = sqrt(d1x * d1x + d1y * d1y)
            val d2x = (spx + 0.34f) * 1.0f
            val d2y = (spy - 0.28f) * 0.92f
            val d2 = sqrt(d2x * d2x + d2y * d2y)
            val penumbra = max(1f - ss(0.10f, 0.17f, d1), 1f - ss(0.07f, 0.12f, d2))
            val umbra = max(1f - ss(0.045f, 0.075f, d1), 1f - ss(0.03f, 0.055f, d2))
            plasma = mul(plasma, mix(1f, 0.58f, penumbra) * mix(1f, 0.24f, umbra))
            val facula = ss(0.58f, 0.82f, spotField) * ss(0.35f, 0.92f, rn) * 0.35f
            addIn(plasma, floatArrayOf(1f, 0.90f, 0.68f), facula)
            val limbDarkening = 0.36f + 0.64f * mu
            plasma = mul(plasma, limbDarkening)
            addIn(plasma, floatArrayOf(1f, 0.55f, 0.20f), (1f - mu).pow(3f) * 0.35f)
            col = mixc(col, plasma, inDisc)
        }
        col = mul(col, mix(0.86f, 1f, ss(0f, 0.18f, v)))
        return col
    }
}
