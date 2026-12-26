package com.xinghou.core.scene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** 1 bar 云层高度第一人称配色：每种气态天体独立云海色系。 */
data class CloudDeckLook(
    val style: Float,
    val skyHigh: Color,
    val skyLow: Color,
    val cloudLight: Color,
    val cloudDark: Color,
    val glow: Color,
)

/**
 * 场景统一模型（D3）：AGSL 着色器、GLES 渲染层与程序化回退共用同一套场景构图参数，
 * 质量档只允许改变采样分辨率 / 噪声倍频 / 云层数 / 步进，不得改变轮廓、太阳位置与材质分布。
 */
data class SceneLook(
    val mode: Float,
    val cloud: Float,
    val precip: Float,
    val cloudColor: Color,
    val sunColor: Color,
    val sunPos: Offset,
    val top: Color,
    val mid: Color,
    val bottom: Color,
    val night: Float,
    val daylight: Float,
    val dust: Float,
    val moonPhase: Float,
    val earthshine: Float,
    val deck: CloudDeckLook?,
    val deckCover: Float = 0.68f,
    val deckStorm: Float = 0.22f,
    val isSun: Boolean = false,
    val lightX: Float = 0f,
    val lightY: Float = -0.5f,
    val lightZ: Float = 0.86f,
    val exposure: Float = 1f,
    val ambient: Float = 1f,
    val spin: Float = 0f,
    val phenomena: ScenePhenomena = ScenePhenomena(),
)

/** 天气 → 云量/风暴强度（与质量档无关，AGSL/GLES/回退共用）。 */
fun sceneCloudCoverFor(condition: String): Float = when {
    condition.contains("尘暴") -> 1f
    condition.contains("晴") -> 0.45f
    condition.contains("云") || condition.contains("霾") || condition.contains("风") -> 0.86f
    else -> 0.68f
}

fun sceneStormFor(condition: String): Float = when {
    condition.contains("强风") || condition.contains("雷") || condition.contains("铁雨") ||
        condition.contains("熔岩") || condition.contains("尘暴") -> 0.82f
    condition.contains("云") || condition.contains("霾") -> 0.38f
    else -> 0.22f
}

/** 场景 → 统一构图参数；纯函数，与质量档无关。 */
fun sceneLookFor(
    body: CelestialBody,
    palette: HeroPalette,
    moonPhase: Float = MoonPhasePolicy.phaseFor(System.currentTimeMillis()),
    earthshine: Float = MoonPhasePolicy.earthshine(moonPhase),
    spin: Float = 0f,
): SceneLook {
    val cond = body.condition
    val kind = body.scene.kind
    val alpine = kind == SceneKind.EARTH_NIGHT_CLOUD && (body.climateSpec?.elevationM ?: 0.0) >= 3500.0
    val mode: Float
    val cloud: Float
    val precip: Float
    val cloudColor: Color
    val sunColor: Color
    val sunPos: Offset
    when (kind) {
        SceneKind.MARS_TWILIGHT -> {
            mode = 0f; cloud = 0f; precip = 0f
            cloudColor = Color(0xFFD2A066); sunColor = Color(0xFFF4C98E); sunPos = Offset(0.80f, 0.26f)
        }
        SceneKind.EARTH_NIGHT_CLOUD -> {
            if (alpine) {
                mode = 8f
                cloud = 0f
                precip = 0f
                cloudColor = Color(0xFFDCE6F5)
                sunColor = Color(0xFFF2F6FF)
                sunPos = Offset(0.22f, 0.18f)
            } else {
                mode = 1f
                cloud = if (cond == "晴" || cond.startsWith("晴 ")) 0.32f else 0.72f
                precip = when {
                    cond.contains("雨") || cond.contains("雷") -> 1f
                    cond.contains("雪") -> 2f
                    else -> 0f
                }
                cloudColor = if (precip > 1.5f) Color(0xFFC4D0E8) else Color(0xFF7C8DB8)
                sunColor = Color(0xFFB7C6E2); sunPos = Offset(0.78f, 0.16f)
            }
        }
        SceneKind.VENUS_CLOUD -> {
            mode = 2f; cloud = 0.85f; precip = 0f
            cloudColor = Color(0xFFE8B368); sunColor = Color(0xFFF2D6A0); sunPos = Offset(0.68f, 0.16f)
        }
        SceneKind.MOON_NIGHT -> {
            mode = 3f; cloud = 0f; precip = 0f
            cloudColor = Color.White; sunColor = Color(0xFFFFF5E0); sunPos = Offset(0.82f, 0.26f)
        }
        SceneKind.PLUTO_ICE -> {
            mode = 4f; cloud = 0f; precip = 0f
            cloudColor = Color(0xFFB9D8F0); sunColor = Color(0xFFF8D692); sunPos = Offset(0.80f, 0.22f)
        }
        SceneKind.DEEP_SEA -> {
            mode = 5f; cloud = 0f; precip = 0f
            cloudColor = Color(0xFF8FC4E8); sunColor = Color(0xFF8FC4E8); sunPos = Offset(0.5f, 0.0f)
        }
        SceneKind.MERCURY_SOLAR -> {
            mode = 6f; cloud = 0f; precip = 0f
            cloudColor = Color(0xFFFFF1D0); sunColor = Color(0xFFFFF5E0); sunPos = Offset(0.72f, 0.28f)
        }
        SceneKind.EXO_ROCKY -> {
            mode = 7f; cloud = 0.35f; precip = 0f
            cloudColor = palette.accentStart; sunColor = Color(0xFFF0965E); sunPos = Offset(0.16f, 0.30f)
        }
        SceneKind.BLACK_HOLE -> {
            mode = 9f; cloud = 1f; precip = 0f
            cloudColor = Color(0xFFFFB15A); sunColor = Color(0xFFFFD9A0); sunPos = Offset(0.56f, 0.42f)
        }
        SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR -> {
            mode = 10f; cloud = 0.8f; precip = 0f
            cloudColor = Color(0xFFFF9A50); sunColor = Color(0xFFFFE8C0); sunPos = Offset(0.5f, 0.44f)
        }
        SceneKind.MAGNETAR -> {
            mode = 11f; cloud = 0.7f; precip = 0f
            cloudColor = Color(0xFFBFE6FF); sunColor = Color(0xFFE8F6FF); sunPos = Offset(0.5f, 0.42f)
        }
        SceneKind.TITAN -> {
            mode = 12f; cloud = 0.6f; precip = 0f
            cloudColor = Color(0xFFFFC878); sunColor = Color(0xFFFFD28A); sunPos = Offset(0.72f, 0.24f)
        }
        SceneKind.IO -> {
            mode = 13f; cloud = 0.5f; precip = 0f
            cloudColor = Color(0xFFFFB347); sunColor = Color(0xFFFFD27A); sunPos = Offset(0.76f, 0.28f)
        }
        SceneKind.ENCELADUS -> {
            mode = 14f; cloud = 0.6f; precip = 0f
            cloudColor = Color(0xFFDCEAF4); sunColor = Color(0xFFEAF6FF); sunPos = Offset(0.5f, 0.28f)
        }
        SceneKind.LAVA_PLANET -> {
            mode = 15f; cloud = 0.6f; precip = 0f
            cloudColor = Color(0xFFFF7A2E); sunColor = Color(0xFFFFB15A); sunPos = Offset(0.5f, 0.36f)
        }
        SceneKind.GALAXY -> {
            mode = 16f; cloud = 0.9f; precip = 0f
            cloudColor = Color(0xFFCDE2FF); sunColor = Color(0xFFFFF2C8); sunPos = Offset(0.72f, 0.30f)
        }
        else -> {
            mode = 3f; cloud = 0f; precip = 0f
            cloudColor = Color.White; sunColor = Color.White; sunPos = Offset(0.8f, 0.25f)
        }
    }
    val dayFactor = (((body.solarElevationDeg + 6.0) / 12.0).coerceIn(0.0, 1.0)).toFloat()
    val deck = cloudDeckLook(kind)
    val lighting = AstronomyLighting.sunLighting(kind, body.solarElevationDeg, body.solarAzimuthDeg, alpine)
    return SceneLook(
        mode = mode,
        cloud = cloud,
        precip = precip,
        cloudColor = cloudColor,
        sunColor = sunColor,
        sunPos = Offset(lighting.screenX, lighting.screenY),
        top = palette.top,
        mid = palette.mid,
        bottom = palette.bottom,
        night = 1f - dayFactor,
        daylight = dayFactor,
        dust = palette.dustLevel,
        moonPhase = moonPhase,
        earthshine = earthshine,
        deck = deck,
        deckCover = sceneCloudCoverFor(cond),
        deckStorm = sceneStormFor(cond),
        isSun = kind == SceneKind.SUN_PHOTOSPHERE,
        lightX = lighting.dirX,
        lightY = lighting.dirY,
        lightZ = lighting.dirZ,
        exposure = lighting.exposure,
        ambient = lighting.ambient,
        spin = spin,
        phenomena = scenePhenomenaFor(kind, cond, body.solarElevationDeg),
    )
}

/** 气态天体 1 bar 云海配色；非云海场景返回 null。 */
fun cloudDeckLook(kind: SceneKind): CloudDeckLook? = when (kind) {
    SceneKind.JUPITER_BANDS -> CloudDeckLook(
        style = 0f,
        skyHigh = Color(0xFF2A1A11),
        skyLow = Color(0xFF7E4C24),
        cloudLight = Color(0xFFF5DFBB),
        cloudDark = Color(0xFF9A5C30),
        glow = Color(0xFFD9A060),
    )
    SceneKind.SATURN_RINGS -> CloudDeckLook(
        style = 1f,
        skyHigh = Color(0xFF2C2210),
        skyLow = Color(0xFFA98752),
        cloudLight = Color(0xFFEFD9A6),
        cloudDark = Color(0xFF876B3B),
        glow = Color(0xFFFFE3A8),
    )
    SceneKind.URANUS_BANDS -> CloudDeckLook(
        style = 2f,
        skyHigh = Color(0xFF082027),
        skyLow = Color(0xFF3C7B84),
        cloudLight = Color(0xFFC3E7E8),
        cloudDark = Color(0xFF4B8D96),
        glow = Color(0xFFD9F6F2),
    )
    SceneKind.NEPTUNE_BANDS -> CloudDeckLook(
        style = 3f,
        skyHigh = Color(0xFF07142E),
        skyLow = Color(0xFF295092),
        cloudLight = Color(0xFFA6CBF5),
        cloudDark = Color(0xFF284A93),
        glow = Color(0xFFD2E5FF),
    )
    SceneKind.EXO_HOT_JUPITER -> CloudDeckLook(
        style = 4f,
        skyHigh = Color(0xFF1B0A17),
        skyLow = Color(0xFF7D2A45),
        cloudLight = Color(0xFFF4B1A2),
        cloudDark = Color(0xFF5C1D34),
        glow = Color(0xFFFFB27A),
    )
    SceneKind.EXO_SUB_NEPTUNE -> CloudDeckLook(
        style = 5f,
        skyHigh = Color(0xFF0A1626),
        skyLow = Color(0xFF36617D),
        cloudLight = Color(0xFFCBE3EC),
        cloudDark = Color(0xFF3C6B84),
        glow = Color(0xFFDCEFF8),
    )
    SceneKind.HOT_JUPITER -> CloudDeckLook(
        style = 6f,
        skyHigh = Color(0xFF160B0B),
        skyLow = Color(0xFF8A4A2A),
        cloudLight = Color(0xFFFFC48A),
        cloudDark = Color(0xFF6B3018),
        glow = Color(0xFFFFD9A0),
    )
    else -> null
}

/**
 * 高海拔雪山共享模型（D3）：三层山体参数与雪线阈值同时驱动 AGSL、GLES 与回退，
 * 质量档只降噪声倍频/采样分辨率，不得裁剪山体层数或改轮廓权重。
 */
object AlpineModel {
    const val LAYER_COUNT = 3
    const val SNOW_LO = 0.44f
    const val SNOW_HI = 0.72f
    const val SNOW_ALT_WEIGHT = 0.62f
    const val SNOW_SLOPE_WEIGHT = 0.26f
    const val SNOW_NOISE_WEIGHT = 0.30f
    const val SNOW_FACING_WEIGHT = 0.06f
    const val LIT_DIR_X = 0.62f
    const val LIT_DIR_Y = -0.42f
    const val LIT_DIR_Z = 0.66f

    fun freq(i: Int): Float = 1.7f + i * 0.85f
    fun seed(i: Int): Float = 1.7f + i * 3.7f
    fun baseOffset(i: Int): Float = when (i) { 0 -> -0.05f; 1 -> 0.02f; else -> 0.18f }
    fun amp(i: Int): Float = when (i) { 0 -> 0.14f; 1 -> 0.26f; else -> 0.13f }
    fun span(i: Int): Float = 0.24f + i * 0.12f
    fun clarity(i: Int): Float = when (i) { 0 -> 0.50f; 1 -> 0.86f; else -> 0.97f }
    fun layerMix(i: Int): Float = when (i) { 0 -> 0.80f; 1 -> 0.96f; else -> 1.0f }
}

/**
 * 与 AGSL/GLSL 完全同式的值噪声与地形函数（D3 回退共享模型）：
 * 同一组系数保证回退路径与着色器路径的轮廓与材质分布一致。
 */
object SceneNoise {
    fun fract(x: Float): Float = x - floor(x)

    fun hash21(px: Float, py: Float): Float {
        var x = fract(px * 0.1031f)
        var y = fract(py * 0.1031f)
        var z = fract(px * 0.1031f)
        val d = x * (y + 33.33f) + y * (z + 33.33f) + z * (x + 33.33f)
        x += d
        y += d
        z += d
        return fract((x + y) * z)
    }

    fun vnoise(px: Float, py: Float): Float {
        val ix = floor(px)
        val iy = floor(py)
        val fx0 = px - ix
        val fy0 = py - iy
        val fx = fx0 * fx0 * (3f - 2f * fx0)
        val fy = fy0 * fy0 * (3f - 2f * fy0)
        val a = hash21(ix, iy)
        val b = hash21(ix + 1f, iy)
        val c = hash21(ix, iy + 1f)
        val d = hash21(ix + 1f, iy + 1f)
        return (a + (b - a) * fx) * (1f - fy) + (c + (d - c) * fx) * fy
    }

    private fun warpX(px: Float, py: Float) = px * 1.6f - py * 1.2f
    private fun warpY(px: Float, py: Float) = px * 1.2f + py * 1.6f

    /** fBm：倍频上限由质量档给出（与 AGSL `float(i) >= uDetail` 同口径），归一化系数一致。 */
    fun fbm(px0: Float, py0: Float, octaves: Int): Float {
        var px = px0
        var py = py0
        var total = 0f
        var amp = 0.5f
        var norm = 0f
        for (i in 0 until min(octaves, 5)) {
            total += vnoise(px, py) * amp
            norm += amp
            val nx = warpX(px, py)
            val ny = warpY(px, py)
            px = nx
            py = ny
            amp *= 0.5f
        }
        return total / max(norm, 0.0001f) * 0.96875f
    }

    fun ridged(px0: Float, py0: Float, octaves: Int): Float {
        var px = px0
        var py = py0
        var total = 0f
        var amp = 0.5f
        var norm = 0f
        for (i in 0 until min(octaves, 4)) {
            val r = 1f - kotlin.math.abs(vnoise(px, py) * 2f - 1f)
            total += r * r * amp
            norm += amp
            val nx = warpX(px, py) * 1.04f
            val ny = warpY(px, py) * 1.04f
            px = nx
            py = ny
            amp *= 0.5f
        }
        return total / max(norm, 0.0001f)
    }

    fun starfield(px: Float, py: Float, t: Float, thresh: Float): Float {
        val cx = floor(px)
        val cy = floor(py)
        val fx = (px - cx) - 0.5f
        val fy = (py - cy) - 0.5f
        val h = hash21(cx, cy)
        val on = if (h >= thresh) 1f else 0f
        val tw = 0.6f + 0.4f * sin(t * 6.2832f + h * 37f)
        val d = smoothstep(0.36f, 0f, kotlin.math.sqrt(fx * fx + fy * fy))
        return on * tw * d
    }

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge0 == edge1) return if (x < edge0) 0f else 1f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /** 高海拔山脊剖面（与 SKY_AGSL alpineRidge 同式，已去除 detail 权重分叉）。 */
    fun alpineRidge(x: Float, freq: Float, seed: Float): Float {
        val n1 = vnoise(x * freq + seed, seed * 1.7f)
        val n2 = vnoise(x * freq * 2.1f + seed * 2.9f, seed * 0.6f + 4.1f)
        val n3 = 1f - kotlin.math.abs(vnoise(x * freq * 4.3f + seed * 1.3f, 9.2f) * 2f - 1f)
        return n1 * 0.64f + n2 * 0.26f + n3 * n3 * 0.10f + 0.02f
    }

    /** 二维坡面高度场（与 SKY_AGSL alpineHeight 同式，已去除 detail 权重分叉）。 */
    fun alpineHeight(qx: Float, qy: Float, octaves: Int): Float {
        val w = fbm(qx * 0.85f + 1.7f, qy * 0.85f + 0.3f, octaves)
        val h = fbm(qx * 2f + w * 1.3f, qy * 2f - w * 0.7f, octaves)
        val r = ridged(qx * 1.25f, qy * 1.25f + w * 0.45f, octaves)
        return mix(h, r, 0.48f)
    }
}
