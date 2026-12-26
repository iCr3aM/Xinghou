package com.xinghou.core.renderer

import androidx.compose.ui.graphics.toArgb
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.HeroPalette

/** 4 帧时段：夜 / 晨昏 / 金色时段 / 白昼，由太阳高度角分档。 */
enum class SkyPeriod { NIGHT, TWILIGHT, GOLDEN, DAY }

/** 单帧时段关键帧色板。 */
data class SkyKeyframe(
    val topArgb: Int,
    val midArgb: Int,
    val bottomArgb: Int,
    val sunArgb: Int,
    val hazeArgb: Int,
    val starIntensity: Float,
    val horizonGlow: Float,
)

/** 天空着色器输入：4 帧时段色板 + 太阳方位/高度 + 大气模式。 */
data class SkyFramePalette(
    val topArgb: Int,
    val midArgb: Int,
    val bottomArgb: Int,
    val sunArgb: Int,
    val hazeArgb: Int,
    val sunX: Float,
    val sunY: Float,
    val sunElevationDeg: Float,
    val daylight: Float,
    val twilight: Float,
    val night: Float,
    val starIntensity: Float,
    val hazeDensity: Float,
    val dust: Float,
    val mode: Int,
    val lightX: Float = 0f,
    val lightY: Float = -0.5f,
    val lightZ: Float = 0.86f,
    val exposure: Float = 1f,
    val spin: Float = 0f,
    val phenomena: com.xinghou.core.scene.ScenePhenomena = com.xinghou.core.scene.ScenePhenomena(),
    val deckStyle: Int = 0,
) {
    companion object {
        const val MODE_ATMOSPHERE = 0
        const val MODE_AIRLESS = 1
        const val MODE_DECK = 2
        const val MODE_SUN = 3
        const val MODE_BLACK_HOLE = 4
        const val MODE_SUPERNOVA = 5
        const val MODE_MAGNETAR = 6
        const val MODE_GALAXY = 7
        const val MODE_DEEP_SEA = 8
    }
}

private const val OPAQUE = 0xFF000000.toInt()

private fun opaque(argb: Int): Int = argb or OPAQUE

private fun channel(argb: Int, shift: Int): Int = (argb shr shift) and 0xFF

private fun pack(r: Int, g: Int, b: Int): Int =
    OPAQUE or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

fun mixArgb(a: Int, b: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    return pack(
        (channel(a, 16) * (1f - k) + channel(b, 16) * k + 0.5f).toInt(),
        (channel(a, 8) * (1f - k) + channel(b, 8) * k + 0.5f).toInt(),
        (channel(a, 0) * (1f - k) + channel(b, 0) * k + 0.5f).toInt(),
    )
}

fun scaleArgb(argb: Int, factor: Float): Int = pack(
    (channel(argb, 16) * factor + 0.5f).toInt(),
    (channel(argb, 8) * factor + 0.5f).toInt(),
    (channel(argb, 0) * factor + 0.5f).toInt(),
)

/** 太阳高度角分档：≤-12° 夜、-12..0° 晨昏、0..12° 金色时段、>12° 白昼。 */
fun skyPeriodFor(solarElevationDeg: Double): SkyPeriod = when {
    solarElevationDeg <= -12.0 -> SkyPeriod.NIGHT
    solarElevationDeg < 0.0 -> SkyPeriod.TWILIGHT
    solarElevationDeg < 12.0 -> SkyPeriod.GOLDEN
    else -> SkyPeriod.DAY
}

fun skyDaylightFor(solarElevationDeg: Double): Float =
    ((solarElevationDeg + 6.0) / 12.0).coerceIn(0.0, 1.0).toFloat()

fun skyTwilightFor(solarElevationDeg: Double): Float =
    if (solarElevationDeg in -12.0..8.0) {
        (1.0 - kotlin.math.abs(solarElevationDeg) / 12.0).coerceIn(0.0, 1.0).toFloat()
    } else {
        0f
    }

/** 大气模式：气态天体/光球/吸积盘走云海底图，无大气天体走硬边星空，深空/深海走专属模式，其余走散射大气。 */
fun skyModeFor(kind: SceneKind): Int = when (kind) {
    SceneKind.SUN_PHOTOSPHERE -> SkyFramePalette.MODE_SUN
    SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS, SceneKind.NEPTUNE_BANDS,
    SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE, SceneKind.HOT_JUPITER -> SkyFramePalette.MODE_DECK
    SceneKind.BLACK_HOLE -> SkyFramePalette.MODE_BLACK_HOLE
    SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR -> SkyFramePalette.MODE_SUPERNOVA
    SceneKind.MAGNETAR -> SkyFramePalette.MODE_MAGNETAR
    SceneKind.GALAXY -> SkyFramePalette.MODE_GALAXY
    SceneKind.DEEP_SEA -> SkyFramePalette.MODE_DEEP_SEA
    SceneKind.MOON_NIGHT, SceneKind.MERCURY_SOLAR, SceneKind.PLUTO_ICE, SceneKind.ENCELADUS -> SkyFramePalette.MODE_AIRLESS
    else -> SkyFramePalette.MODE_ATMOSPHERE
}

fun isAlpineScene(kind: SceneKind, elevationM: Double): Boolean =
    kind == SceneKind.EARTH_NIGHT_CLOUD && elevationM >= 3500.0

/** 太阳/月亮屏幕位置（0..1），沿用各场景既有的构图基位；实际画面位置由 AstronomyLighting 按方位/高度驱动。 */
fun skySunPosition(kind: SceneKind, alpine: Boolean = false): Pair<Float, Float> =
    com.xinghou.core.scene.AstronomyLighting.defaultSunPos(kind, alpine)

/** 各场景主光源色（太阳/月亮/辉光），与 AGSL 既有构图一致。 */
fun skySunColor(kind: SceneKind, alpine: Boolean = false): Int = when (kind) {
    SceneKind.MARS_TWILIGHT -> 0xFFF4C98E.toInt()
    SceneKind.JUPITER_BANDS, SceneKind.HOT_JUPITER, SceneKind.EXO_HOT_JUPITER -> 0xFFFFD9A0.toInt()
    SceneKind.SATURN_RINGS -> 0xFFFFE8B8.toInt()
    SceneKind.URANUS_BANDS -> 0xFFBFE8F0.toInt()
    SceneKind.NEPTUNE_BANDS, SceneKind.EXO_SUB_NEPTUNE -> 0xFF9CC8F0.toInt()
    SceneKind.SUN_PHOTOSPHERE -> 0xFFFFF1D6.toInt()
    SceneKind.EARTH_NIGHT_CLOUD -> if (alpine) 0xFFF2F6FF.toInt() else 0xFFB7C6E2.toInt()
    SceneKind.VENUS_CLOUD -> 0xFFF2D6A0.toInt()
    SceneKind.MOON_NIGHT -> 0xFFFFF5E0.toInt()
    SceneKind.PLUTO_ICE -> 0xFFF8D692.toInt()
    SceneKind.MERCURY_SOLAR -> 0xFFFFF5E0.toInt()
    SceneKind.EXO_ROCKY -> 0xFFF0965E.toInt()
    SceneKind.DEEP_SEA -> 0xFF8FC4E8.toInt()
    SceneKind.BLACK_HOLE -> 0xFFFFD9A0.toInt()
    SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR -> 0xFFFFE8C0.toInt()
    SceneKind.MAGNETAR -> 0xFFE8F6FF.toInt()
    SceneKind.TITAN -> 0xFFFFD28A.toInt()
    SceneKind.IO -> 0xFFFFD27A.toInt()
    SceneKind.ENCELADUS -> 0xFFEAF6FF.toInt()
    SceneKind.LAVA_PLANET -> 0xFFFFB15A.toInt()
    SceneKind.GALAXY -> 0xFFFFF2C8.toInt()
    else -> 0xFFF4F7FF.toInt()
}

/** 4 帧时段关键帧：以天体色板为基底，按夜/晨昏/金色/白昼推导色调、星强与地平辉光。 */
fun skyKeyframeFor(period: SkyPeriod, palette: HeroPalette, sunArgb: Int): SkyKeyframe {
    val top = opaque(palette.top.toArgb())
    val mid = opaque(palette.mid.toArgb())
    val bottom = opaque(palette.bottom.toArgb())
    val nightBlue = 0xFF0A1020.toInt()
    val warm = 0xFFC98252.toInt()
    return when (period) {
        SkyPeriod.NIGHT -> SkyKeyframe(
            topArgb = mixArgb(scaleArgb(top, 0.52f), nightBlue, 0.30f),
            midArgb = mixArgb(scaleArgb(mid, 0.50f), nightBlue, 0.26f),
            bottomArgb = mixArgb(scaleArgb(bottom, 0.55f), nightBlue, 0.20f),
            sunArgb = mixArgb(sunArgb, 0xFFDCE6FF.toInt(), 0.55f),
            hazeArgb = mixArgb(scaleArgb(bottom, 0.70f), nightBlue, 0.40f),
            starIntensity = 1.0f,
            horizonGlow = 0.12f,
        )
        SkyPeriod.TWILIGHT -> SkyKeyframe(
            topArgb = mixArgb(scaleArgb(top, 0.82f), 0xFF1A2440.toInt(), 0.18f),
            midArgb = mixArgb(mid, warm, 0.42f),
            bottomArgb = mixArgb(bottom, warm, 0.26f),
            sunArgb = mixArgb(sunArgb, 0xFFF4C98E.toInt(), 0.45f),
            hazeArgb = mixArgb(bottom, warm, 0.45f),
            starIntensity = 0.55f,
            horizonGlow = 1.0f,
        )
        SkyPeriod.GOLDEN -> SkyKeyframe(
            topArgb = top,
            midArgb = mixArgb(mid, 0xFFD89A66.toInt(), 0.18f),
            bottomArgb = bottom,
            sunArgb = mixArgb(sunArgb, 0xFFF6D3A0.toInt(), 0.30f),
            hazeArgb = mixArgb(bottom, warm, 0.22f),
            starIntensity = 0.15f,
            horizonGlow = 0.70f,
        )
        SkyPeriod.DAY -> SkyKeyframe(
            topArgb = top,
            midArgb = mid,
            bottomArgb = bottom,
            sunArgb = sunArgb,
            hazeArgb = mixArgb(bottom, 0xFFDCE6F5.toInt(), 0.35f),
            starIntensity = 0f,
            horizonGlow = 0.35f,
        )
    }
}

/**
 * 天空输入纯函数：色板 + 太阳高度角 + 场景类型 → 4 帧时段调色板与大气参数。
 * [daylightOverride]/[twilightOverride]/[dustOverride] 来自 `SceneThemeResolver` 的主题规格，缺省按太阳高度角与色板推导。
 */
fun skyFramePalette(
    kind: SceneKind,
    condition: String,
    solarElevationDeg: Double,
    elevationM: Double,
    palette: HeroPalette,
    daylightOverride: Float? = null,
    twilightOverride: Float? = null,
    dustOverride: Float? = null,
    solarAzimuthDeg: Double = 180.0,
    spin: Float = 0f,
): SkyFramePalette {
    val rawPeriod = skyPeriodFor(solarElevationDeg)
    // 火星场景按晨昏构图：太阳落到夜档时仍保留暮光色板，避免丢失火星标志性的暖红暮色。
    val period = if (kind == SceneKind.MARS_TWILIGHT && rawPeriod == SkyPeriod.NIGHT) SkyPeriod.TWILIGHT else rawPeriod
    val daylight = (daylightOverride ?: skyDaylightFor(solarElevationDeg)).coerceIn(0f, 1f)
    val twilight = (twilightOverride ?: skyTwilightFor(solarElevationDeg)).coerceIn(0f, 1f)
    val night = 1f - daylight
    val alpine = isAlpineScene(kind, elevationM)
    val sunColor = skySunColor(kind, alpine)
    val key = skyKeyframeFor(period, palette, sunColor)
    val mode = skyModeFor(kind)
    val dust = (dustOverride ?: palette.dustLevel).coerceIn(0f, 1f)
    val weatherHaze = when {
        condition.contains("尘暴") || condition.contains("高尘") || condition.contains("扬尘") -> 0.75f
        condition.contains("霾") || condition.contains("云") || condition.contains("雾") -> 0.55f
        condition.contains("雨") || condition.contains("雪") -> 0.50f
        else -> 0f
    }
    val hazeDensity = when (mode) {
        SkyFramePalette.MODE_ATMOSPHERE -> (0.30f + 0.45f * dust + weatherHaze * 0.45f).coerceIn(0f, 1f)
        else -> 0f
    }
    val starIntensity = when (mode) {
        SkyFramePalette.MODE_AIRLESS -> 0.88f
        SkyFramePalette.MODE_DECK -> key.starIntensity * 0.35f
        else -> (key.starIntensity * (0.35f + 0.65f * night)).coerceIn(0f, 1f)
    }
    val lighting = com.xinghou.core.scene.AstronomyLighting.sunLighting(
        kind = kind,
        solarElevationDeg = solarElevationDeg,
        solarAzimuthDeg = solarAzimuthDeg,
        alpine = alpine,
    )
    return SkyFramePalette(
        topArgb = key.topArgb,
        midArgb = key.midArgb,
        bottomArgb = key.bottomArgb,
        sunArgb = key.sunArgb,
        hazeArgb = key.hazeArgb,
        sunX = lighting.screenX,
        sunY = lighting.screenY,
        sunElevationDeg = solarElevationDeg.toFloat(),
        daylight = daylight,
        twilight = twilight,
        night = night,
        starIntensity = starIntensity,
        hazeDensity = hazeDensity,
        dust = dust,
        mode = mode,
        lightX = lighting.dirX,
        lightY = lighting.dirY,
        lightZ = lighting.dirZ,
        exposure = lighting.exposure,
        spin = spin,
        phenomena = com.xinghou.core.scene.scenePhenomenaFor(kind, condition, solarElevationDeg),
        deckStyle = com.xinghou.core.scene.cloudDeckLook(kind)?.style?.toInt() ?: 0,
    )
}

/** 天体入口：从 CelestialBody 读取场景类型、天气、太阳高度/方位与海拔后委托纯函数。 */
fun skyFramePalette(body: CelestialBody, palette: HeroPalette): SkyFramePalette = skyFramePalette(
    kind = body.scene.kind,
    condition = body.condition,
    solarElevationDeg = body.solarElevationDeg,
    elevationM = body.climateSpec?.elevationM ?: 0.0,
    palette = palette,
    solarAzimuthDeg = body.solarAzimuthDeg,
    spin = com.xinghou.core.scene.AstronomyLighting.rotationPhase(body.scene.kind, System.currentTimeMillis()),
)
