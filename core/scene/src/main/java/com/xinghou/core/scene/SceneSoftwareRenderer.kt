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
        val px = u * aspect
        val py = v
        var col = mixc(top, mid, ss(0f, 0.52f, v))
        col = mixc(col, bot, ss(0.44f, 0.94f, v))
        val sunX = look.sunPos.x
        val sunY = look.sunPos.y
        val night = look.night
        val daylight = look.daylight
        val dust = look.dust
        val cloud = look.cloud
        val precip = look.precip
        when (look.mode.roundToInt()) {
            0 -> {
                // 火星：尘暴分级 + 尘幕 + 流沙 + 地平线
                val sdx = (u - sunX) * aspect
                val sdy = v - sunY
                val sd2 = sqrt(sdx * sdx + sdy * sdy)
                addIn(col, sunC, exp(-sd2 * 6f) * (0.55f - 0.42f * dust))
                col = mixc(col, sunC, ss(0.075f, 0.015f, sd2) * (1f - 0.88f * dust))
                val blueSunset = look.phenomena.blueSunset
                if (blueSunset > 0.01f) {
                    addIn(col, floatArrayOf(0.42f, 0.60f, 1f), exp(-sd2 * 4.5f) * 0.38f * blueSunset)
                    col = mixc(col, floatArrayOf(0.70f, 0.84f, 1f), ss(0.075f, 0.015f, sd2) * 0.52f * blueSunset)
                }
                val flow = t * 2.4f
                val qx = px * 1.7f
                val qy = py * 2.5f
                val w = fbm(qx * 0.7f + flow * 0.35f, qy * 0.7f)
                val n1 = fbm(qx + flow + w * 1.4f, qy - w * 1.4f)
                val n2 = fbm(qx * 2.6f + flow * 1.7f, qy * 2.6f + 1.7f)
                val dustGrade = max(dust, look.phenomena.dustGrading * 0.45f)
                val billow = ss(0.34f - 0.16f * dustGrade, 0.78f, n1 * 0.82f + n2 * 0.24f)
                val band = ss(0.24f, 0.62f, v) * (1f - ss(0.82f, 1f, v))
                val shade = cl(0.55f + 1.8f * (n1 - 0.5f), 0.25f, 1f)
                col = mixc(col, mul(cloudC, shade), band * (0.10f + 0.50f * dustGrade) * billow)
                val streaks = n(px * 3.4f - t * 8f, py * 24f + t * 1.5f).pow(6f)
                addIn(col, cloudC, streaks * 0.30f * dust * ss(0.34f, 0.66f, v))
                addIn(col, floatArrayOf(0.82f, 0.88f, 1f), SceneNoise.starfield(px * 150f, py * 150f, t, 0.992f) * 0.55f * night * (1f - ss(0.45f, 0.78f, v)))
                val hline = 0.73f + 0.026f * sin(u * 4.2f + 0.6f) + 0.012f * sin(u * 10f + 2.1f)
                val farRidge = hline - 0.028f - 0.052f * fbm(u * 4.4f, 5.1f)
                col = mixc(col, mul(bot, mix(0.50f, 0.66f, daylight)), ss(farRidge, farRidge + 0.007f, v))
                val gDepth = max(v - hline + 0.004f, 0.0012f)
                val gInv = min(1f / (gDepth * 3f + 0.02f), 24f)
                val gx = (u - 0.5f) * gInv * 0.85f
                val gy = gInv * 0.55f
                val gRelief = fbm(gx * 1.7f, gy * 1.7f)
                val gFine = fbm(gx * 4.4f, gy * 4.4f)
                val gRidge = ridged(gx * 2.2f, gy * 2.2f)
                var ground = mul(bot, 0.52f + 0.62f * gRelief + 0.24f * gFine + 0.22f * gRidge)
                addIn(ground, cloudC, 0.16f * ss(0.52f, 0.88f, fbm(gx * 0.8f + t * 0.10f, gy * 0.8f)) * (0.28f + 0.72f * dust))
                ground = mixc(ground, mul(bot, 0.62f), ss(0f, 0.05f, gDepth) * 0.42f)
                col = mixc(col, ground, ss(hline - 0.004f, hline + 0.014f, v))
            }
            1 -> {
                // 地球：星野 + 月光 + 云层 + 雨雪
                addIn(col, floatArrayOf(0.80f, 0.88f, 1f), SceneNoise.starfield(px * 150f, py * 150f, t, 0.988f) * 0.9f * (1f - ss(0.4f, 0.85f, v)) * night)
                val moonX = look.moonPos.x
                val moonY = look.moonPos.y
                val mdx = (u - moonX) * aspect
                val mdy = v - moonY
                val md2 = sqrt(mdx * mdx + mdy * mdy)
                addIn(col, sunC, exp(-md2 * 4.2f) * mix(0.10f, 0.55f, daylight))
                col = mixc(col, sunC, ss(0.075f, 0.022f, md2) * mix(0.18f, 0.52f, daylight))
                addIn(col, floatArrayOf(1f, 0.72f, 0.32f), daylight * exp(-md2 * 2.2f) * 0.22f)
                val flow = t * 1.8f
                val qx = px * 1.6f
                val qy = py * 2.3f
                val c1 = fbm(qx + flow, qy)
                val c2 = fbm(qx * 2.5f + flow * 1.6f, qy * 2.5f + 0.8f)
                val cov = ss(0.54f - 0.16f * cloud, 0.80f, c1 * 0.76f + c2 * 0.32f)
                val shade = cl((c1 - fbm(qx + flow - 0.07f, qy + 0.06f)) * 5.5f + 0.55f, 0.18f, 1f)
                val cc = mixc(mul(cloudC, 0.42f), mul(cloudC, 1.22f), shade)
                col = mixc(col, cc, cov * (0.20f + 0.52f * cloud))
                val lightning = look.phenomena.lightning
                if (lightning > 0.01f) {
                    val flash = max(0f, sin(u * 14f + t * 6.2832f * 2f)).pow(20f) * ss(0.38f, 0.80f, fbm(px * 6f + t * 3f, py * 6f))
                    addIn(col, floatArrayOf(0.86f, 0.92f, 1f), flash * 0.85f * lightning * ss(0.16f, 0.48f, v))
                }
                if (precip > 0.5f && precip < 1.5f) {
                    val rgx = px * 90f
                    val rgy = py * 26f - t * 290f
                    val rcx = floor(rgx)
                    val rcy = floor(rgy)
                    val rfx = (rgx - rcx) - 0.5f
                    val rfy = (rgy - rcy) - 0.5f
                    val rox = (SceneNoise.hash21(rcx + 1.7f, rcy + 1.7f) - 0.5f) * 0.6f
                    val roy = (SceneNoise.hash21(rcx + 4.3f, rcy + 4.3f) - 0.5f) * 0.2f
                    val rdx = (rfx - rox) * 1.4f
                    val rdy = (rfy - roy) * 0.35f
                    val rd = sqrt(rdx * rdx + rdy * rdy)
                    val rain = (if (SceneNoise.hash21(rcx, rcy) >= 0.972f) 1f else 0f) * ss(0.16f, 0.02f, rd)
                    addIn(col, floatArrayOf(0.68f, 0.85f, 0.96f), rain * 0.34f * ss(0.12f, 0.32f, v))
                } else if (precip > 1.5f) {
                    val sgx = px * 70f
                    val sgy = py * 70f + t * 10f
                    val scx = floor(sgx)
                    val scy = floor(sgy)
                    val sfx = (sgx - scx) - 0.5f
                    val sfy = (sgy - scy) - 0.5f
                    val sox = (SceneNoise.hash21(scx + 2.1f, scy + 2.1f) - 0.5f) * 0.6f
                    val soy = (SceneNoise.hash21(scx + 6.3f, scy + 6.3f) - 0.5f) * 0.6f
                    val sdx = sfx - sox
                    val sdy = sfy - soy
                    val sdist = sqrt(sdx * sdx + sdy * sdy)
                    val flake = ss(0.11f, 0.02f, sdist) * (if (SceneNoise.hash21(scx, scy) >= 0.982f) 1f else 0f)
                    val twinkle = 0.55f + 0.45f * sin(t * 3.1416f + SceneNoise.hash21(scx + 9.1f, scy + 9.1f) * 6.28f)
                    addIn(col, floatArrayOf(0.92f, 0.95f, 1f), flake * twinkle * 0.55f * ss(0.14f, 0.32f, v))
                }
                if (look.phenomena.frost > 0.01f) {
                    val fgx = u * aspect * 36f
                    val fgy = v * 36f
                    val fcx = floor(fgx)
                    val fcy = floor(fgy)
                    val ffx = (fgx - fcx) - 0.5f
                    val ffy = (fgy - fcy) - 0.5f
                    val fh = SceneNoise.hash21(fcx + 4.7f, fcy + 4.7f)
                    val edge = ss(0.55f, 1f, v) + ss(0.35f, 0f, min(u, 1f - u))
                    val ox = (SceneNoise.hash21(fcx + 1.1f, fcy + 1.1f) - 0.5f) * 0.5f
                    val oy = (SceneNoise.hash21(fcx + 8.3f, fcy + 8.3f) - 0.5f) * 0.5f
                    val crystal = ss(0.30f, 0f, sqrt((ffx - ox) * (ffx - ox) + (ffy - oy) * (ffy - oy))) * (if (fh >= 0.82f) 1f else 0f)
                    addIn(col, floatArrayOf(0.86f, 0.94f, 1f), crystal * edge * 0.30f * look.phenomena.frost)
                }
                if (look.phenomena.raindrop > 0.01f) {
                    val dgx = u * aspect * 26f
                    val dgy = v * 26f
                    val dcx = floor(dgx)
                    val dcy = floor(dgy)
                    val dfx = (dgx - dcx) - 0.5f
                    val dfy = (dgy - dcy) - 0.5f
                    val dh = SceneNoise.hash21(dcx + 3.3f, dcy + 3.3f)
                    val dox = (SceneNoise.hash21(dcx + 1.9f, dcy + 1.9f) - 0.5f) * 0.4f
                    val doy = (SceneNoise.hash21(dcx + 6.1f, dcy + 6.1f) - 0.5f) * 0.4f
                    val ddx = (dfx - dox)
                    val ddy = (dfy - doy) * 1.25f
                    val drop = ss(0.11f, 0.03f, sqrt(ddx * ddx + ddy * ddy)) * (if (dh >= 0.72f) 1f else 0f)
                    addIn(col, floatArrayOf(0.72f, 0.86f, 1f), drop * 0.22f * look.phenomena.raindrop)
                }
            }
            2 -> {
                // 金星：琥珀色硫酸云盖 + 暗玄武岩平原
                val hline = 0.64f + 0.02f * sin(u * 3.0f + 0.6f)
                val skyT = ss(0f, hline, v)
                col = mixc(mul(top, 0.55f), mid, skyT.pow(1.4f))
                val flow = t * 0.9f * (1f + 0.6f * look.phenomena.venusSuperRotation)
                val qx = px * 1.3f
                val qy = py * 2.4f
                val w = fbm(qx * 0.7f + flow * 0.3f, qy * 0.7f)
                val nn = fbm(qx + flow + w * 1.2f, qy - w * 1.2f)
                val bands = 0.5f + 0.5f * sin(v * 22f + nn * 4f + flow)
                col = mixc(col, cloudC, bands * 0.24f * max(look.phenomena.sulfuric, 0.25f) * (1f - ss(hline - 0.14f, hline, v)))
                if (look.phenomena.lightning > 0.01f) {
                    val vf = max(0f, sin(u * 11f + t * 6.2832f * 2f)).pow(16f) * ss(0.45f, 0.82f, fbm(px * 5f + t * 2.5f, py * 5f))
                    addIn(col, floatArrayOf(1f, 0.92f, 0.72f), vf * 0.7f * look.phenomena.lightning * ss(hline - 0.45f, hline, v))
                }
                addIn(col, sunC, exp(-abs(v - hline) * 8f) * 0.25f)
                val groundN = fbm(px * 5f, py * 8f)
                col = mixc(col, mul(bot, 0.70f + 0.42f * groundN), ss(hline, hline + 0.085f, v))
            }
            3 -> {
                // 月球：星野 + 月海/高地 + 撞击坑 + 硬阴影 + 地照 + 真实月相
                val starVis = mix(1f, 0.10f, daylight)
                addIn(col, floatArrayOf(0.82f, 0.89f, 1f), SceneNoise.starfield(px * 150f, py * 150f, t, 0.986f) * 0.95f * (1f - ss(0.45f, 0.82f, v)) * starVis)
                val mw = (v - 0.34f - 0.10f * sin(u * 3.2f + 0.7f)) * 4f
                val mwDust = fbm(px * 3f, py * 6f + t * 0.02f)
                addIn(col, floatArrayOf(0.34f, 0.42f, 0.68f), exp(-mw * mw) * (0.22f + 0.34f * mwDust) * starVis * (1f - ss(0.42f, 0.78f, v)))
                // 月盘：真实月相晨昏线 + 地照
                val msdx = (u - 0.78f) * aspect
                val msdy = v - 0.20f
                val msdist = sqrt(msdx * msdx + msdy * msdy)
                val moonTheta = look.moonPhase * 6.2831853f
                val mlx = sin(moonTheta)
                val mlz = cos(moonTheta)
                val mnx = msdx / max(msdist, 0.0001f)
                val mny = msdy / max(msdist, 0.0001f)
                val nz = sqrt(max(1f - (msdist * msdist) / (0.032f * 0.032f), 0f))
                val moonLit = cl(mnx * (msdist / 0.032f) * mlx + nz * mlz, 0f, 1f)
                val moonDisc = ss(0.034f, 0.030f, msdist)
                addIn(col, floatArrayOf(1f, 0.96f, 0.86f), exp(-msdist * 14f) * 0.22f * (0.25f + 0.75f * moonLit))
                col = mixc(col, mixc(floatArrayOf(0.035f, 0.045f, 0.075f), floatArrayOf(1f, 0.98f, 0.92f), ss(0.02f, 0.85f, moonLit)), moonDisc)
                val hline = 0.72f + 0.022f * sin(u * 4.6f + 1.1f) + 0.010f * sin(u * 11f + 0.4f)
                val depth = max(v - hline + 0.004f, 0.0010f)
                val inv = min(1f / (depth * 3.2f + 0.02f), 30f)
                val gx = (u - 0.5f) * inv * 0.85f * 1.15f
                val gy = inv * 0.58f * 1.15f
                val mariaField = fbm(gx * 0.55f + 2.1f, gy * 0.55f + 0.7f)
                val maria = 1f - ss(0.42f, 0.58f, mariaField)
                val relief = fbm(gx * 2.2f, gy * 2.2f + maria * 0.6f)
                val fine = fbm(gx * 7.5f, gy * 7.5f)
                val sunSide = sign(sunX - 0.5f)
                val highland = mixc(floatArrayOf(0.58f, 0.57f, 0.55f), floatArrayOf(0.80f, 0.79f, 0.76f), 0.35f + 0.65f * relief)
                val mare = mixc(floatArrayOf(0.24f, 0.24f, 0.26f), floatArrayOf(0.36f, 0.36f, 0.38f), relief)
                var albedo = mixc(highland, mare, maria * 0.82f)
                albedo = mul(albedo, 0.88f + 0.24f * fine)
                val craterCol = floatArrayOf(0f, 0f, 0f)
                for (k in 0 until 2) {
                    val fk = k.toFloat()
                    val scale = if (k == 0) 1.6f else 4.2f
                    val cgx = gx * scale
                    val cgy = gy * scale
                    val cellx = floor(cgx)
                    val celly = floor(cgy)
                    val cfx = (cgx - cellx) - 0.5f
                    val cfy = (cgy - celly) - 0.5f
                    val coffx = (SceneNoise.hash21(cellx + 1.3f + fk, celly + 1.3f + fk) - 0.5f) * 0.26f
                    val coffy = (SceneNoise.hash21(cellx + 5.7f + fk * 2f, celly + 5.7f + fk * 2f) - 0.5f) * 0.26f
                    val cr = (if (k == 0) 0.18f else 0.12f) + 0.12f * SceneNoise.hash21(cellx + 8.1f + fk, celly + 8.1f + fk)
                    val relx = cfx - coffx
                    val rely = (cfy - coffy) * (0.86f + 0.24f * SceneNoise.hash21(cellx + 2.2f + fk, celly + 2.2f + fk))
                    val cd = sqrt(relx * relx + rely * rely)
                    val craterFloor = 1f - ss(cr * 0.45f, cr * 0.95f, cd)
                    val craterRim = ss(cr * 0.95f, cr * 1.12f, cd) * (1f - ss(cr * 1.12f, cr * 1.45f, cd))
                    val ejecta = ss(cr * 1.2f, cr * 1.4f, cd) * (1f - ss(cr * 1.5f, cr * 2.4f, cd))
                    val rl = sqrt(relx * relx + rely * rely + 0.0001f)
                    val shadowSide = cl(0.5f + 0.5f * ((relx / rl) * (-sunSide) + (rely / rl) * 0.35f), 0f, 1f)
                    val w = craterFloor * 0.35f + craterRim * (0.55f + 0.45f * shadowSide) + ejecta * 0.16f * (1f - 0.5f * maria)
                    addIn(craterCol, albedo, w)
                }
                val slopeLit = cl(0.5f + 0.5f * sunSide * (relief - 0.5f) * 2.4f + 0.28f * (fine - 0.5f), 0f, 1f)
                val hardLit = ss(0.16f, 0.34f, slopeLit)
                var ground = mul(albedo, mix(0.16f, 1.05f, hardLit))
                addIn(ground, craterCol, 0.75f)
                addIn(ground, floatArrayOf(0.10f, 0.15f, 0.26f), look.earthshine * (1f - hardLit) * 0.55f)
                addIn(ground, sunC, ss(0.30f, 0.86f, relief) * daylight * 0.10f)
                ground = mixc(ground, mul(mid, 0.72f), ss(0f, 0.06f, depth) * 0.35f)
                col = mixc(col, ground, ss(hline - 0.004f, hline + 0.012f, v))
                addIn(col, floatArrayOf(0.55f, 0.62f, 0.78f), exp(-abs(v - hline) * 90f) * 0.18f)
                addIn(col, floatArrayOf(0.08f, 0.12f, 0.20f), look.earthshine * ss(hline, 1f, v) * 0.40f)
            }
            4 -> {
                // 冥王星：稀疏星野 + 微光 + 冰面
                addIn(col, floatArrayOf(0.85f, 0.92f, 1f), SceneNoise.starfield(px * 160f, py * 160f, t, 0.992f) * 0.9f * (1f - ss(0.4f, 0.8f, v)))
                val sdx = (u - sunX) * aspect
                val sdy = v - sunY
                val d = sqrt(sdx * sdx + sdy * sdy)
                addIn(col, sunC, exp(-d * 14f) * 0.5f)
                val hline = 0.74f + 0.02f * sin(u * 4.5f + 0.5f)
                val iceN = fbm(px * 4f, py * 7f + t * 0.03f)
                val iceRidge = ridged(px * 6f + 2f, py * 9f + 1f)
                var iceCol = mixc(bot, floatArrayOf(0.82f, 0.88f, 0.96f), ss(0.32f, 0.78f, iceN))
                iceCol = mixc(iceCol, floatArrayOf(0.58f, 0.64f, 0.74f), ss(0.60f, 0.90f, iceRidge) * 0.55f)
                val hpx = (u - 0.62f) * aspect
                val hpy = (v - 0.80f) * 1.6f
                val heart = ss(0.15f, 0.04f, sqrt(hpx * hpx + (hpy - 0.05f) * (hpy - 0.05f))) + ss(0.11f, 0.03f, sqrt((hpx + 0.095f) * (hpx + 0.095f) + hpy * hpy)) + ss(0.11f, 0.03f, sqrt((hpx - 0.095f) * (hpx - 0.095f) + hpy * hpy))
                iceCol = mixc(iceCol, floatArrayOf(0.94f, 0.96f, 1f), cl(heart, 0f, 1f) * 0.55f * look.phenomena.plutoHeart)
                col = mixc(col, iceCol, ss(hline, hline + 0.07f, v))
                addIn(col, cloudC, fbm(px * 2f + t * 0.05f, py * 5f) * 0.10f * ss(hline - 0.20f, hline, v) * look.phenomena.hazeLayers)
            }
            5 -> {
                // 超深渊：几乎无光，海雪 + 生物发光
                col = mixc(mul(top, 0.42f), mul(bot, 0.30f), ss(0f, 0.95f, v))
                val gx = px * 26f
                val gy = py * 20f - t * 2.2f
                val cellx = floor(gx)
                val celly = floor(gy)
                val fx = (gx - cellx) - 0.5f
                val fy = (gy - celly) - 0.5f
                val ox = (SceneNoise.hash21(cellx + 3.1f, celly + 3.1f) - 0.5f) * 0.62f
                val oy = (SceneNoise.hash21(cellx + 7.7f, celly + 7.7f) - 0.5f) * 0.62f
                val dx = fx - ox
                val dy = fy - oy
                val dist = sqrt(dx * dx + dy * dy)
                val seed = SceneNoise.hash21(cellx + 11.3f, celly + 11.3f)
                val size = 0.018f + 0.030f * SceneNoise.hash21(cellx + 5.9f, celly + 5.9f)
                val snow = ss(size, 0f, dist)
                val drift = 0.45f + 0.55f * sin(t * 3.1416f + seed * 6.2832f)
                addIn(col, cloudC, snow * (if (seed >= 0.70f) 1f else 0f) * (0.07f + 0.13f * drift) * (0.35f + 0.65f * look.phenomena.deepSeaSnow))
                val sparkle = ss(0.075f, 0f, dist) * (if (seed >= 0.992f) 1f else 0f)
                addIn(col, floatArrayOf(0.30f, 0.72f, 0.80f), sparkle * (0.30f + 0.30f * sin(t * 2f + seed * 18f)))
                val haze = fbm(px * 1.6f + t * 0.04f, py * 2.4f)
                addIn(col, cloudC, haze * 0.025f)
                col = mul(col, mix(0.70f, 1f, ss(0f, 0.45f, v)) * mix(0.65f, 1f, ss(1f, 0.52f, v)))
            }
            6 -> {
                // 水星：强日 + 星野 + 暗地平线
                addIn(col, floatArrayOf(0.82f, 0.89f, 1f), SceneNoise.starfield(px * 150f, py * 150f, t, 0.993f) * 0.8f * (1f - ss(0.45f, 0.82f, v)) * mix(1f, 0.15f, daylight))
                val sdx = (u - sunX) * aspect
                val sdy = v - sunY
                val d = sqrt(sdx * sdx + sdy * sdy)
                val pulse = 0.92f + 0.08f * sin(t * 6.2832f)
                addIn(col, sunC, exp(-d * 5f) * 0.65f * pulse)
                col = mixc(col, sunC, ss(0.16f * pulse, 0.09f * pulse, d))
                val hline = 0.75f + 0.02f * sin(u * 4.8f + 2.1f)
                val depth = max(v - hline + 0.004f, 0.0012f)
                val inv = min(1f / (depth * 3.2f + 0.02f), 26f)
                val mqx = (u - 0.5f) * inv * 0.85f * 1.25f
                val mqy = inv * 0.55f * 1.25f
                val mRelief = fbm(mqx * 2f + 1.3f, mqy * 2f + 0.7f)
                val mFine = fbm(mqx * 7f, mqy * 7f)
                var mAlb = mixc(floatArrayOf(0.34f, 0.32f, 0.30f), floatArrayOf(0.68f, 0.65f, 0.60f), 0.30f + 0.70f * mRelief)
                mAlb = mul(mAlb, 0.86f + 0.28f * mFine)
                val mCrater = floatArrayOf(0f, 0f, 0f)
                for (k in 0 until 2) {
                    val fk = k.toFloat()
                    val scale = if (k == 0) 1.5f else 4.0f
                    val cgx = mqx * scale
                    val cgy = mqy * scale
                    val cellx = floor(cgx)
                    val celly = floor(cgy)
                    val cfx = (cgx - cellx) - 0.5f
                    val cfy = (cgy - celly) - 0.5f
                    val coffx = (SceneNoise.hash21(cellx + 1.3f + fk, celly + 1.3f + fk) - 0.5f) * 0.24f
                    val coffy = (SceneNoise.hash21(cellx + 5.7f + fk, celly + 5.7f + fk) - 0.5f) * 0.24f
                    val cr = (if (k == 0) 0.18f else 0.12f) + 0.10f * SceneNoise.hash21(cellx + 8.1f + fk, celly + 8.1f + fk)
                    val relx = cfx - coffx
                    val rely = cfy - coffy
                    val cd = sqrt(relx * relx + rely * rely)
                    val floorC = 1f - ss(cr * 0.45f, cr * 0.95f, cd)
                    val rimC = ss(cr * 0.95f, cr * 1.12f, cd) * (1f - ss(cr * 1.12f, cr * 1.45f, cd))
                    val rl = sqrt(relx * relx + rely * rely + 0.0001f)
                    val shadowC = cl(0.5f + 0.5f * ((relx / rl) * (-sign(sunX - 0.5f)) + (rely / rl) * 0.30f), 0f, 1f)
                    addIn(mCrater, mAlb, floorC * 0.30f + rimC * (0.55f + 0.45f * shadowC))
                }
                val mSlope = cl(0.5f + 0.5f * sign(sunX - 0.5f) * (mRelief - 0.5f) * 2.2f, 0f, 1f)
                val mHard = ss(0.20f, 0.40f, mSlope)
                var mGround = mul(mAlb, mix(0.14f, 1.10f, mHard))
                addIn(mGround, mCrater, 0.75f)
                addIn(mGround, sunC, ss(0.45f, 0.90f, mRelief) * daylight * 0.16f)
                mGround = mixc(mGround, mul(bot, 0.72f), ss(0f, 0.05f, depth) * 0.38f)
                col = mixc(col, mGround, ss(hline, hline + 0.075f, v))
                val tailX = u - sunX
                val tailY = v - sunY
                val tail = exp(-abs(tailY) * 14f) * ss(-0.12f, 0.65f, tailX) * exp(-max(tailX, 0f) * 2.6f)
                addIn(col, floatArrayOf(0.98f, 0.82f, 0.52f), tail * 0.28f * look.phenomena.mercurySodiumTail)
            }
            7 -> {
                // 系外岩石行星：红矮星微光 + 晨昏带薄云
                addIn(col, floatArrayOf(0.85f, 0.9f, 1f), SceneNoise.starfield(px * 150f, py * 150f, t, 0.990f) * 0.9f * (1f - ss(0.45f, 0.82f, v)))
                val sdx = (u - sunX) * aspect
                val sdy = v - sunY
                val d = sqrt(sdx * sdx + sdy * sdy)
                addIn(col, sunC, exp(-d * 3.8f) * 0.36f)
                col = mixc(col, sunC, ss(0.05f, 0.016f, d) * 0.82f)
                val qx = px * 1.4f
                val qy = py * 2.4f
                val nn = fbm(qx + t * 0.8f, qy)
                col = mixc(col, cloudC, ss(0.54f, 0.80f, nn) * 0.22f * (1f - ss(0.58f, 0.86f, v)))
                val hline = 0.72f + 0.026f * sin(u * 4.6f + 0.8f)
                col = mixc(col, mul(bot, 0.85f), ss(hline, hline + 0.08f, v))
            }
            8 -> {
                // 高海拔第一视角：与 SKY_AGSL 同口径（稀薄天空 + 日晕/幻日 + 云海 + 旗云 + 星空/月相，无地形）
                val horizon = 0.60f + 0.012f * sin(u * 2.6f + 0.4f)
                val skyHigh = mixc(floatArrayOf(0.10f, 0.26f, 0.54f), floatArrayOf(0.015f, 0.030f, 0.082f), night)
                val skyLow = mixc(floatArrayOf(0.56f, 0.74f, 0.92f), floatArrayOf(0.09f, 0.15f, 0.27f), night)
                col = mixc(skyHigh, skyLow, ss(0f, horizon, v))
                addIn(col, floatArrayOf(0.95f, 0.45f, 0.22f), exp(-abs(v - horizon) * 12f) * 0.35f * daylight * (1f - daylight))
                if (night > 0.5f) {
                    addIn(col, floatArrayOf(0.85f, 0.90f, 1f), SceneNoise.starfield(px * 140f, py * 140f, t, 0.984f) * 0.95f * (1f - ss(0.34f, 0.70f, v)))
                    val bd = (v - 0.30f - 0.10f * sin(u * 3f + 0.8f)) * 4.6f
                    val dustBand = fbm(px * 3f, py * 6f + t * 0.02f)
                    addIn(col, floatArrayOf(0.34f, 0.40f, 0.62f), exp(-(bd * bd)) * dustBand * 0.36f)
                    val mdx = (u - 0.78f) * aspect
                    val mdy = v - 0.20f
                    val mdist = sqrt(mdx * mdx + mdy * mdy)
                    val mTheta = look.moonPhase * 6.2831853f
                    val tx = if (mdist > 0.0001f) mdx / mdist else 0f
                    val ty = if (mdist > 0.0001f) mdy / mdist else 0f
                    val mz = sqrt(max(1f - (mdist * mdist) / (0.032f * 0.032f), 0f))
                    val mLit = cl0((mdx / 0.032f) * sin(mTheta) + mz * cos(mTheta), 0f, 1f)
                    addIn(col, floatArrayOf(1f, 0.96f, 0.86f), exp(-mdist * 14f) * 0.22f * (0.25f + 0.75f * mLit))
                    val mDisc = ss(0.034f, 0.030f, mdist)
                    val moonBody = mixc(floatArrayOf(0.035f, 0.045f, 0.075f), floatArrayOf(1f, 0.98f, 0.92f), ss(0.02f, 0.85f, mLit))
                    col = mixc(col, moonBody, mDisc)
                    addIn(col, floatArrayOf(0.10f, 0.15f, 0.26f), look.earthshine * exp(-mdist * 6f) * 0.35f)
                } else {
                    val sdx = (u - sunX) * aspect
                    val sdy = v - sunY
                    val sdLen = sqrt(sdx * sdx + sdy * sdy)
                    addIn(col, sunC, exp(-sdLen * 3.6f) * 0.42f)
                    col = mixc(col, sunC, ss(0.055f, 0.018f, sdLen) * 0.80f)
                    val halo = ss(0.012f, 0f, abs(sdLen - 0.30f)) * 0.32f
                    val phx = abs(sdx) - 0.32f
                    val phLen = sqrt(phx * phx + (sdy * 1.4f) * (sdy * 1.4f))
                    val parhelia = ss(0.022f, 0f, phLen) * 0.42f
                    addIn(col, sunC, (halo * 0.5f + parhelia * 0.7f) * (0.35f + 0.65f * cloud))
                }
                // 高层卷云 / 荚状云丝
                val wisp = fbm(u * 2.4f + t * 0.04f, v * 9f + 2f)
                val wispMask = ss(0.56f, 0.90f, wisp) * ss(horizon - 0.34f, horizon - 0.08f, v) * (1f - ss(horizon - 0.02f, horizon + 0.06f, v))
                addIn(col, mixc(floatArrayOf(0.86f, 0.91f, 0.98f), floatArrayOf(0.20f, 0.24f, 0.34f), night), wispMask * 0.14f * (0.5f + 0.5f * cloud))
                // 旗云：高海拔强风标志性长条对流云
                val flagY = horizon - 0.16f + 0.035f * sin(u * 5f + t * 0.8f)
                val flagBand = exp(-abs(v - flagY) * 26f) * ss(0.35f, 0.95f, u) * (1f - ss(0.92f, 1.02f, u))
                val flagN = fbm(u * 6f - t * 0.35f, v * 12f + 1.7f)
                addIn(col, mixc(floatArrayOf(0.88f, 0.92f, 0.98f), floatArrayOf(0.22f, 0.26f, 0.36f), night), flagBand * ss(0.30f, 0.72f, flagN) * 0.34f * cloud)
                // 荚状云：山地波叠层透镜云带
                val lentY = horizon - 0.26f + 0.025f * sin(u * 4f + t * 0.25f)
                val lentBand = exp(-abs(v - lentY) * 34f) * ss(0.08f, 0.35f, u) * (1f - ss(0.62f, 0.92f, u))
                val lentN = fbm(u * 4.2f - t * 0.12f, v * 18f)
                addIn(col, mixc(floatArrayOf(0.84f, 0.90f, 0.98f), floatArrayOf(0.22f, 0.26f, 0.36f), night), lentBand * ss(0.34f, 0.76f, lentN) * 0.26f * cloud)
                // 吹雪：强风斜向雪粒
                if (precip > 1.5f) {
                    val bgx = u * 42f - t * 18f
                    val bgy = v * 26f + t * 3f
                    val bcx = floor(bgx)
                    val bcy = floor(bgy)
                    val bfx = (bgx - bcx) - 0.5f
                    val bfy = (bgy - bcy) - 0.5f
                    val ox = (SceneNoise.hash21(bcx + 7.1f, bcy + 7.1f)) * 0.4f
                    val oy = (SceneNoise.hash21(bcx + 2.3f, bcy + 2.3f)) * 0.3f
                    val bdist = sqrt(((bfx - ox) * 1.6f) * ((bfx - ox) * 1.6f) + ((bfy - oy) * 0.5f) * ((bfy - oy) * 0.5f))
                    val bokeh = ss(0.16f, 0.02f, bdist) * (if (SceneNoise.hash21(bcx + 5.7f, bcy + 5.7f) >= 0.74f) 1f else 0f)
                    addIn(col, floatArrayOf(0.92f, 0.96f, 1f), bokeh * 0.34f * ss(horizon - 0.02f, horizon + 0.30f, v))
                }
                // 云海：地平线以下俯视云顶 + 冰雾
                val below = v - horizon
                if (below > 0f) {
                    val z = 1f / (below + 0.05f)
                    val cqx = (u - 0.5f) * z * 0.62f + t * 0.14f
                    val cqy = z * 0.34f
                    val cn1 = fbm(cqx * 0.9f, cqy * 0.9f)
                    val cn2 = fbm(cqx * 0.55f + t * 0.08f, cqy * 0.55f + 2.7f)
                    val bands = 0.5f + 0.5f * sin(z * 0.85f + cn1 * 6f + cn2 * 2.4f + t * 0.42f)
                    val mixv = cl0(bands * 0.5f + cn1 * 0.46f, 0f, 1f)
                    val seaDark = mixc(floatArrayOf(0.46f, 0.58f, 0.76f), floatArrayOf(0.05f, 0.08f, 0.14f), night)
                    val seaLight = mixc(floatArrayOf(0.92f, 0.96f, 1f), floatArrayOf(0.22f, 0.28f, 0.42f), night)
                    var sea = mixc(seaDark, seaLight, mixv)
                    val lit = cl0(0.46f + (cn1 - fbm((cqx + 0.14f) * 0.9f, (cqy + 0.10f) * 0.9f)) * 3.4f, 0.12f, 1.15f)
                    sea = mul(sea, 0.66f + 0.46f * lit)
                    col = mixc(col, sea, ss(horizon - 0.02f, horizon + 0.04f, v) * (0.35f + 0.65f * cloud))
                    col = mixc(col, seaLight, exp(-abs(below) * 26f) * 0.22f * (0.4f + 0.6f * cloud))
                }
            }
            9 -> {
                // 黑洞：事件视界阴影 + 光子环 + 吸积盘
                col = mixc(top, bot, ss(0f, 1f, v))
                val c = 0.56f to 0.42f
                val dx = (u - c.first) * aspect
                val dy = v - c.second
                val dist = sqrt(dx * dx + dy * dy)
                val ang = atan2(dy, dx)
                val disk = ss(0.34f, 0.05f, abs(dy - 0.06f * sin(ang * 2f)) / (0.18f + 0.06f * u))
                val diskMask = ss(0.07f, 0.16f, dist) * (1f - ss(0.30f, 0.42f, dist))
                val diskCol = mixc(floatArrayOf(1f, 0.42f, 0.12f), floatArrayOf(1f, 0.86f, 0.55f), ss(0f, 0.4f, dist))
                val beam = 1f + 0.45f * look.phenomena.blackHoleBeaming * ss(-0.4f, 1f, sin(ang))
                col = mixc(col, diskCol, cl(disk * diskMask * (0.70f + 0.25f * sin(ang * 6f + t * 6.2832f)) * beam, 0f, 1f))
                addIn(col, floatArrayOf(1f, 0.68f, 0.32f), exp(-abs(dist - 0.105f) * 42f) * 0.95f)
                addIn(col, floatArrayOf(1f, 0.45f, 0.15f), exp(-dist * 7f) * 0.42f)
                col = mixc(col, floatArrayOf(0.008f, 0.004f, 0.006f), ss(0.115f, 0.085f, dist))
                val hpx = c.first + 0.20f * cos(t * 6.2832f)
                val hpy = c.second + 0.035f * sin(t * 6.2832f)
                val hdx = (u - hpx) * aspect
                val hdy = v - hpy
                addIn(col, floatArrayOf(1f, 0.92f, 0.72f), exp(-sqrt(hdx * hdx + hdy * hdy) * 52f) * 1.2f)
            }
            10 -> {
                // 超新星遗迹/前身星：膨胀壳层与丝状辐射
                val dx = (u - 0.5f) * aspect
                val dy = v - 0.44f
                val dist = sqrt(dx * dx + dy * dy)
                val nn = fbm(atan2(dy, dx) * 2.4f, dist * 7f + t * 1.6f)
                val shell = exp(-abs(dist - (0.20f + 0.02f * sin(t * 6.2832f))) * 15f) * (0.5f + 0.5f * nn)
                val inner = exp(-dist * 9f) * (0.35f + 0.35f * fbm(u * 5f + t, v * 5f))
                addIn(col, mixc(floatArrayOf(1f, 0.38f, 0.12f), floatArrayOf(0.55f, 0.78f, 1f), nn), shell * 1.05f * (0.45f + 0.55f * look.phenomena.supernovaFilaments))
                addIn(col, floatArrayOf(1f, 0.82f, 0.55f), inner * 0.9f * (0.45f + 0.55f * look.phenomena.supernovaFilaments))
                addIn(col, floatArrayOf(1f, 0.55f, 0.22f), exp(-abs(dist - 0.31f) * 28f) * 0.35f * (0.6f + 0.4f * nn))
            }
            11 -> {
                // 磁星：强磁场弧与表面亮点
                col = mixc(top, mid, ss(0f, 0.8f, v))
                val dx = (u - 0.5f) * aspect
                val dy = v - 0.44f
                val dist = sqrt(dx * dx + dy * dy)
                val ang = atan2(dy, dx)
                for (i in 0 until 4) {
                    val fi = i.toFloat()
                    val rr = 0.12f + fi * 0.075f
                    val arc = exp(-abs(dist - rr) * 34f) * (0.55f + 0.45f * sin(ang * 3f + fi * 1.7f + t * 6.2832f))
                    addIn(col, floatArrayOf(0.62f, 0.86f, 1f), arc * (0.65f - fi * 0.10f) * (0.45f + 0.55f * look.phenomena.magnetarArcs))
                }
                addIn(col, floatArrayOf(0.85f, 0.95f, 1f), exp(-dist * 22f) * 1.3f)
                addIn(col, floatArrayOf(0.6f, 0.8f, 1f), exp(-abs(dist - 0.085f) * 60f) * 0.9f)
            }
            12 -> {
                // 土卫六：橙色浓霾 + 低角度微光 + 甲烷湖海
                val hline = 0.64f + 0.012f * sin(u * 3f + t * 6.2832f)
                col = mixc(mul(top, 0.7f), mid, ss(0f, hline, v))
                addIn(col, sunC, exp(-abs(v - hline) * 9f) * 0.45f)
                val sdx = (u - 0.72f) * aspect
                val sdy = v - 0.24f
                addIn(col, sunC, exp(-sqrt(sdx * sdx + sdy * sdy) * 6f) * 0.35f)
                val hz = fbm(u * 2.4f + t * 0.6f, v * 9f)
                for (i in 0 until min(look.phenomena.hazeLayers, 3)) {
                    val fi = i.toFloat()
                    val bandY = hline * (0.36f + fi * 0.22f)
                    val hzBand = exp(-abs(v - bandY) * (9f + fi * 3f)) * (0.55f + 0.45f * fbm(u * (2.4f + fi) + t * (0.3f + fi * 0.2f), v * 9f + fi * 2f))
                    addIn(col, cloudC, hzBand * (0.14f - fi * 0.03f))
                }
                addIn(col, cloudC, hz * 0.18f * ss(0f, hline, v))
                val lake = ss(0.03f, 0f, abs(v - (hline + 0.035f + 0.02f * sin(u * 7f))))
                col = mixc(col, floatArrayOf(0.035f, 0.03f, 0.025f), ss(hline, hline + 0.04f, v))
                addIn(col, floatArrayOf(0.55f, 0.38f, 0.18f), lake * 0.35f * (0.35f + 0.65f * look.phenomena.methaneLake))
                val methaneRain = look.phenomena.methaneRain
                if (methaneRain > 0.01f) {
                    val rgx = px * 76f
                    val rgy = py * 22f - t * 240f
                    val rcx = floor(rgx)
                    val rcy = floor(rgy)
                    val rfx = (rgx - rcx) - 0.5f
                    val rfy = (rgy - rcy) - 0.5f
                    val rox = (SceneNoise.hash21(rcx + 1.7f, rcy + 1.7f) - 0.5f) * 0.6f
                    val roy = (SceneNoise.hash21(rcx + 4.3f, rcy + 4.3f) - 0.5f) * 0.2f
                    val rdx = (rfx - rox) * 1.4f
                    val rdy = (rfy - roy) * 0.32f
                    val rd = sqrt(rdx * rdx + rdy * rdy)
                    val rain = (if (SceneNoise.hash21(rcx, rcy) >= 0.966f) 1f else 0f) * ss(0.16f, 0.02f, rd)
                    addIn(col, floatArrayOf(0.86f, 0.72f, 0.42f), rain * 0.34f * methaneRain * ss(0.10f, 0.30f, v))
                }
            }
            13 -> {
                // 木卫一：硫磺平原与火山羽流
                val hline = 0.68f + 0.02f * sin(u * 4f)
                col = mixc(top, mid, ss(0f, hline, v))
                addIn(col, sunC, exp(-abs(v - hline) * 10f) * 0.25f)
                val ground = fbm(u * 6f, v * 9f)
                val g = mixc(floatArrayOf(0.38f, 0.26f, 0.07f), floatArrayOf(0.85f, 0.58f, 0.12f), ground)
                col = mixc(col, g, ss(hline, hline + 0.05f, v))
                val ppx = u - 0.34f
                val ppy = v - hline
                val plume = exp(-abs(ppx) * 26f) * ss(0.34f, 0f, ppy) * (0.5f + 0.5f * fbm(u * 12f + t * 2f, v * 6f))
                addIn(col, floatArrayOf(1f, 0.62f, 0.18f), plume * 0.9f * look.phenomena.plume)
                val ppx2 = u - 0.68f
                val ppy2 = v - hline
                val plume2 = exp(-abs(ppx2) * 24f) * ss(0.28f, 0f, ppy2) * (0.5f + 0.5f * fbm(u * 14f - t * 1.6f, v * 7f + 3.1f))
                addIn(col, floatArrayOf(1f, 0.58f, 0.16f), plume2 * 0.55f * look.phenomena.plume)
            }
            14 -> {
                // 土卫二：冰壳与南极喷泉
                val hline = 0.70f + 0.015f * sin(u * 3f)
                col = mixc(top, mid, ss(0f, hline, v))
                val ice = mul(mixc(floatArrayOf(0.55f, 0.68f, 0.78f), floatArrayOf(0.90f, 0.95f, 1f), fbm(u * 7f, v * 8f)), 0.55f + 0.45f * look.phenomena.icePlain)
                col = mixc(col, ice, ss(hline, hline + 0.03f, v))
                if (look.phenomena.geyser > 0.01f) {
                    for (i in 0 until 4) {
                        val x = 0.24f + i * 0.17f
                        val plume = exp(-abs(u - x - 0.02f * sin(v * 40f + t * 6.2832f)) * 80f) * ss(hline, hline - 0.38f, v) * ss(0f, 0.06f, hline - v)
                        addIn(col, floatArrayOf(0.78f, 0.90f, 1f), plume * 0.48f * look.phenomena.geyser)
                    }
                }
                val stripes = ss(0.62f, 0.86f, fbm(u * 14f + t * 0.4f, v * 22f - t * 0.5f)) * ss(hline, hline + 0.30f, v)
                addIn(col, floatArrayOf(0.85f, 0.93f, 1f), stripes * 0.28f * look.phenomena.icePlain)
            }
            15 -> {
                // 熔岩行星：岩浆海与暗壳
                val hline = 0.60f + 0.025f * sin(u * 3.5f + t * 6.2832f)
                col = mixc(top, mid, ss(0f, hline, v))
                addIn(col, floatArrayOf(1f, 0.42f, 0.10f), exp(-abs(v - hline) * 7f) * 0.55f)
                val m = fbm((u - 0.5f) * 3f / (v - hline + 0.06f) + t * 0.6f, (v - hline) * 8f)
                val lava = mixc(floatArrayOf(0.30f, 0.05f, 0.02f), floatArrayOf(1f, 0.55f, 0.14f), ss(0.35f, 0.72f, m))
                col = mixc(col, lava, ss(hline, hline + 0.03f, v))
                val crack = ss(0.62f, 0.78f, fbm(u * 8f, v * 16f + t * 0.5f))
                addIn(col, floatArrayOf(1f, 0.78f, 0.35f), crack * 0.22f * ss(hline, hline + 0.04f, v))
                val rockRain = look.phenomena.rockRain
                if (rockRain > 0.01f) {
                    val rgx = px * 58f
                    val rgy = py * 18f - t * 210f
                    val rcx = floor(rgx)
                    val rcy = floor(rgy)
                    val rfx = (rgx - rcx) - 0.5f
                    val rfy = (rgy - rcy) - 0.5f
                    val rox = (SceneNoise.hash21(rcx + 2.7f, rcy + 2.7f) - 0.5f) * 0.5f
                    val roy = (SceneNoise.hash21(rcx + 6.3f, rcy + 6.3f) - 0.5f) * 0.2f
                    val rdx = (rfx - rox) * 1.5f
                    val rdy = (rfy - roy) * 0.30f
                    val rd = sqrt(rdx * rdx + rdy * rdy)
                    val rock = (if (SceneNoise.hash21(rcx, rcy) >= 0.968f) 1f else 0f) * ss(0.15f, 0.02f, rd)
                    addIn(col, floatArrayOf(1f, 0.56f, 0.18f), rock * 0.62f * rockRain * ss(0.10f, 0.30f, v))
                }
            }
            16 -> {
                // 银河系盘内：发光星系带 + 尘埃暗纹 + 双星野
                val bx = u - 0.5f
                val by = v - (0.42f + 0.20f * (u - 0.5f))
                val bd = by * 3.6f
                val dustN = fbm(bx * 4f + t * 0.04f, by * 8f)
                val lane = exp(-(bd * bd)) * (0.50f + 0.50f * dustN)
                val bandCol = mixc(floatArrayOf(0.70f, 0.78f, 0.98f), floatArrayOf(1f, 0.90f, 0.70f), 0.35f + 0.45f * dustN)
                addIn(col, bandCol, lane * 0.42f * (0.45f + 0.55f * look.phenomena.galaxyArms))
                val laneOffset = abs(bd) - 0.30f
                val darkLane = exp(-laneOffset * laneOffset * 30f) * (0.5f + 0.5f * dustN)
                col = mixc(col, mul(col, 0.55f), darkLane * 0.5f * (0.45f + 0.55f * look.phenomena.galaxyArms))
                addIn(col, floatArrayOf(1f, 0.95f, 0.82f), exp(-bd * bd * 2.2f) * 0.10f * ss(0.30f, 0.75f, dustN))
                val blx = (u - 0.60f) * aspect
                val bly = v - 0.44f
                addIn(col, floatArrayOf(1f, 0.88f, 0.66f), exp(-sqrt(blx * blx + bly * bly) * 3.4f) * 0.18f)
                addIn(col, floatArrayOf(0.82f, 0.89f, 1f), SceneNoise.starfield(px * 150f, py * 150f, t, 0.988f) * 0.85f * (1f - ss(0.72f, 1f, v)))
                addIn(col, floatArrayOf(1f, 0.94f, 0.84f), SceneNoise.starfield(px * 92f + 31.7f, py * 92f + 31.7f, t, 0.984f) * 0.65f * (1f - ss(0.70f, 1f, v)))
            }
        }
        return col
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
