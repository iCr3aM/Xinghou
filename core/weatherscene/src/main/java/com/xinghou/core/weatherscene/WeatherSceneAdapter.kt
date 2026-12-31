package com.xinghou.core.weatherscene

import androidx.compose.ui.graphics.toArgb
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.WindUnit
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneThemeSpec
import com.xinghou.core.scene.AstronomyLighting
import com.xinghou.core.scene.HeroPalette
import com.xinghou.core.scene.MoonPhasePolicy
import com.xinghou.core.scene.SceneTime
import com.xinghou.core.scene.cloudDeckLook
import com.xinghou.core.scene.heroPalette
import com.xinghou.core.scene.scenePhenomenaFor
import com.xinghou.core.scene.snowHeavinessFor
import com.xinghou.core.scene.rainHeavinessFor

/** 现有气候/天文/现象纯数据 → [WeatherSceneSpec] 的唯一适配层，不重写气候物理。 */
object WeatherSceneAdapter {
    fun from(
        body: CelestialBody,
        palette: HeroPalette = heroPalette(body),
        theme: SceneThemeSpec? = null,
        epochMillis: Long = SceneTime.nowMillis(),
    ): WeatherSceneSpec {
        val kind = body.scene.kind
        val elevationM = body.climateSpec?.elevationM ?: 0.0
        val alpine = kind == SceneKind.EARTH_NIGHT_CLOUD && elevationM >= 3500.0
        val daylight = (theme?.daylight ?: AstronomyLighting.daylightFor(body.solarElevationDeg)).coerceIn(0f, 1f)
        val twilight = (theme?.twilight ?: defaultTwilight(body.solarElevationDeg)).coerceIn(0f, 1f)
        val night = 1f - daylight
        val dust = (theme?.dustLevel ?: palette.dustLevel).coerceIn(0f, 1f)
        // 目录的 BARE_ROCK 共用岩质系外行星色板；不由色板推断厚大气。
        val bareRock = body.specialSpec?.pattern == "BARE_ROCK"
        val mode = if (bareRock) SceneMode.AIRLESS else modeFor(kind)
        val deck = cloudDeckLook(kind)
        val deckStyle = deck?.style?.toInt() ?: 0
        val preset = presetFor(kind, body.condition, daylight, twilight)
        val sunColor = sunColorFor(kind)
        val key = presetNameKey(preset, body.condition)
        val keyframes = keyframesFor(kind, preset, sunColor, deck?.cloudLight?.let { argbOf(it.toArgb()) }, deck?.cloudDark?.let { argbOf(it.toArgb()) })
        val lighting = AstronomyLighting.sunLighting(kind, body.solarElevationDeg, body.solarAzimuthDeg, alpine)
        val moonPhase = MoonPhasePolicy.phaseFor(epochMillis)
        val earthshine = MoonPhasePolicy.earthshine(moonPhase)
        val local = scenePhenomenaFor(kind, body.condition, body.solarElevationDeg)
        // 目录复用的是色板和材质，并不意味着所有同类地点都有喷泉、薄霾或喷发。
        val phenomena = when {
            kind == SceneKind.ENCELADUS && body.id != "enceladus" -> local.copy(geyser = 0f)
            kind == SceneKind.PLUTO_ICE && body.parentBodyId !in setOf("pluto", "triton") -> local.copy(thinHaze = 0f)
            body.id == "star_sirius_b" -> local.copy(solarActivity = 0f)
            else -> local
        }
        val weatherHaze = when {
            body.condition.contains("尘暴") || body.condition.contains("高尘") || body.condition.contains("扬尘") -> 0.75f
            body.condition.contains("霾") || body.condition.contains("云") || body.condition.contains("雾") -> 0.55f
            body.condition.contains("雨") || body.condition.contains("雪") -> 0.50f
            else -> 0f
        }
        val hazeDensity = if (mode == SceneMode.ATMOSPHERE) {
            (0.30f + 0.45f * dust + weatherHaze * 0.45f + preset.fogWeight * 0.35f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val skyVisibility = if (bareRock) SkyVisibility.AIRLESS else visibilityFor(kind)
        // 屏幕透射率是视觉分档，不是由光学厚度反演的实测值。
        val transmission = when (preset) {
            WeatherPreset.CLEAR_NIGHT, WeatherPreset.CLEAR_DAY -> 1f
            WeatherPreset.PARTLY -> 0.74f
            WeatherPreset.CLOUDY -> 0.38f
            WeatherPreset.HAZE -> 0.15f
            WeatherPreset.DUST -> if (phenomena.dustGrading >= 0.95f) 0f else 0.26f
            WeatherPreset.EXOTIC -> 0.65f
            else -> 0f
        }
        val starIntensity = when (skyVisibility) {
            SkyVisibility.AIRLESS -> 0.88f
            SkyVisibility.OPEN_SKY -> night * night * transmission
            SkyVisibility.HAZE_SKY, SkyVisibility.GAS_OPAQUE, SkyVisibility.EMISSIVE -> 0f
        }
        val showMoon = kind == SceneKind.EARTH_NIGHT_CLOUD && night > 0.25f
        val baseCloudLight = when {
            deck != null -> argbOf(deck.cloudLight.toArgb())
            kind == SceneKind.VENUS_CLOUD -> 0xFFF2D8A8.toInt()
            kind == SceneKind.LAVA_PLANET -> 0xFFC45A22.toInt()
            kind == SceneKind.IO -> 0xFFF2D29A.toInt()
            else -> 0xFFF2F6FF.toInt()
        }
        val baseCloudDark = when {
            deck != null -> argbOf(deck.cloudDark.toArgb())
            kind == SceneKind.VENUS_CLOUD -> 0xFFB88A48.toInt()
            kind == SceneKind.TITAN -> 0xFFB08A50.toInt()
            kind == SceneKind.LAVA_PLANET -> 0xFF2A120A.toInt()
            kind == SceneKind.IO -> 0xFF6A4A22.toInt()
            else -> 0xFF93A4BE.toInt()
        }
        val cloudColor = when {
            deck != null -> baseCloudLight
            kind == SceneKind.VENUS_CLOUD -> 0xFFE8C07A.toInt()
            kind == SceneKind.TITAN -> 0xFFFFC878.toInt()
            kind == SceneKind.LAVA_PLANET -> 0xFFB84A1C.toInt()
            kind == SceneKind.IO -> 0xFFE2B870.toInt()
            kind == SceneKind.EXO_ROCKY -> argbOf(palette.accentStart.toArgb())
            else -> 0xFFDCE6F5.toInt()
        }
        val hazeColor = when (kind) {
            SceneKind.VENUS_CLOUD -> 0xFFD8A860.toInt()
            SceneKind.TITAN -> 0xFFD89048.toInt()
            else -> lerpArgb(colorOf(palette.bottom.toArgb()), sunColor, 0.35f)
        }
        val illuminator = StarCatalog.illuminatorFor(
            bodyId = body.id,
            kind = kind,
            parentBodyId = body.parentBodyId,
            mode = mode,
            skyVisibility = skyVisibility,
            sunColorArgb = sunColor,
            daylight = daylight,
            twilight = twilight,
            night = night,
        )
        val sunPos = screenSunPosition(body.solarElevationDeg, body.solarAzimuthDeg)
        val moonX = if (kind == SceneKind.EARTH_NIGHT_CLOUD) 0.80f else sunPos.first
        val moonY = if (kind == SceneKind.EARTH_NIGHT_CLOUD) 0.20f else sunPos.second
        val sunVisible = illuminator.visible
        return WeatherSceneSpec(
            bodyId = body.id,
            kind = kind,
            mode = mode,
            deckStyle = deckStyle,
            preset = preset,
            topArgb = colorOf(palette.top.toArgb()),
            midArgb = colorOf(palette.mid.toArgb()),
            bottomArgb = colorOf(palette.bottom.toArgb()),
            contentTopArgb = colorOf(palette.contentTop.toArgb()),
            contentMidArgb = colorOf(palette.contentMid.toArgb()),
            contentBottomArgb = colorOf(palette.contentBottom.toArgb()),
            sunArgb = sunColor,
            hazeArgb = hazeColor,
            cloudLightArgb = baseCloudLight,
            cloudDarkArgb = baseCloudDark,
            cloudColorArgb = cloudColor,
            sunX = illuminator.x,
            sunY = illuminator.y,
            moonX = moonX,
            moonY = moonY,
            daylight = daylight,
            twilight = twilight,
            night = night,
            starIntensity = starIntensity,
            scintillation = when (kind) {
                SceneKind.EARTH_NIGHT_CLOUD -> 1f
                SceneKind.MARS_TWILIGHT -> 0.16f
                else -> 0f
            },
            // 与 screenSunPosition 一样面南；东风从画面左侧吹向右侧。
            crosswindMps = body.wind?.takeIf { it.unit == WindUnit.MPS && it.speed.isFinite() }?.let { wind ->
                wind.directionDeg?.let { (wind.speed * kotlin.math.sin(Math.toRadians(it.toDouble()))).toFloat() }
            },
            hazeDensity = hazeDensity,
            dust = dust,
            exposure = lighting.exposure,
            spin = AstronomyLighting.rotationPhase(kind, epochMillis),
            moonPhase = moonPhase,
            earthshine = earthshine,
            phenomena = phenomena,
            keyframes = keyframes,
            skyVisibility = skyVisibility,
            showMoon = showMoon,
            sunVisible = sunVisible,
            sunAngularDeg = illuminator.angularDeg,
            illuminator = illuminator,
        )
    }

    /**
     * 面向南天视角的太阳屏幕位置：东侧在左、西侧在右，正午偏上，地平线贴近英雄区底部。
     * 结果始终落在可见天空带（y 0.14..0.46），不因旧通用安全区压缩而落到英雄区淡出带之外。
     */
    fun screenSunPosition(elevationDeg: Double, azimuthDeg: Double): Pair<Float, Float> {
        val elev = elevationDeg.coerceIn(-90.0, 90.0)
        val az = ((azimuthDeg % 360.0) + 360.0) % 360.0
        val sinElev = kotlin.math.sin(Math.toRadians(elev))
        val cosElev = kotlin.math.cos(Math.toRadians(elev))
        val x = (0.5 + kotlin.math.sin(Math.toRadians(az - 180.0)) * 0.36 * cosElev)
            .toFloat().coerceIn(0.08f, 0.92f)
        val y = (0.30 - sinElev * 0.22).toFloat().coerceIn(0.08f, 0.30f)
        return x to y
    }

    /**
     * 太阳在该天体天空中的视直径（度）：以 1 AU 处 0.533° 为基准，按轨道半长轴反比换算。
     * 水星约 1.38°、金星约 0.74°、月球/地球约 0.53°、火星约 0.35°、木星约 0.10°、土星约 0.056°。
     */
    fun sunAngularDiameterDeg(body: CelestialBody): Float =
        StarCatalog.realAngularDiameterDeg(body.id, body.parentBodyId)

    /** 场景天空可见度：区分看得到天空、浓霾/云雾、真空无大气、气态行星全气体与自发光天体。 */
    fun visibilityFor(kind: SceneKind): SkyVisibility = when (kind) {
        SceneKind.SUN_PHOTOSPHERE, SceneKind.BLACK_HOLE, SceneKind.SUPERNOVA_REMNANT,
        SceneKind.SUPERNOVA_PROGENITOR, SceneKind.MAGNETAR, SceneKind.GALAXY, SceneKind.DEEP_SEA -> SkyVisibility.EMISSIVE
        SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS, SceneKind.NEPTUNE_BANDS,
        SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE, SceneKind.HOT_JUPITER -> SkyVisibility.GAS_OPAQUE
        SceneKind.VENUS_CLOUD, SceneKind.TITAN -> SkyVisibility.HAZE_SKY
        SceneKind.MOON_NIGHT, SceneKind.MERCURY_SOLAR, SceneKind.PLUTO_ICE, SceneKind.ENCELADUS -> SkyVisibility.AIRLESS
        else -> SkyVisibility.OPEN_SKY
    }

    fun snapshotName(body: CelestialBody): String {
        val daylight = AstronomyLighting.daylightFor(body.solarElevationDeg)
        val twilight = defaultTwilight(body.solarElevationDeg)
        return presetFor(body.scene.kind, body.condition, daylight, twilight).overlayName
    }

    fun modeFor(kind: SceneKind): Int = when (kind) {
        SceneKind.SUN_PHOTOSPHERE -> SceneMode.SUN
        SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS, SceneKind.NEPTUNE_BANDS,
        SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE, SceneKind.HOT_JUPITER -> SceneMode.DECK
        SceneKind.BLACK_HOLE -> SceneMode.BLACK_HOLE
        SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR -> SceneMode.SUPERNOVA
        SceneKind.MAGNETAR -> SceneMode.MAGNETAR
        SceneKind.GALAXY -> SceneMode.GALAXY
        SceneKind.DEEP_SEA -> SceneMode.DEEP_SEA
        SceneKind.MOON_NIGHT, SceneKind.MERCURY_SOLAR, SceneKind.PLUTO_ICE, SceneKind.ENCELADUS -> SceneMode.AIRLESS
        else -> SceneMode.ATMOSPHERE
    }

    fun presetFor(kind: SceneKind, condition: String, daylight: Float, twilight: Float): WeatherPreset {
        if (kind != SceneKind.EARTH_NIGHT_CLOUD) {
            return when {
                SceneKind.SUN_PHOTOSPHERE == kind || SceneKind.BLACK_HOLE == kind || SceneKind.SUPERNOVA_REMNANT == kind ||
                    SceneKind.SUPERNOVA_PROGENITOR == kind || SceneKind.MAGNETAR == kind || SceneKind.GALAXY == kind ||
                    SceneKind.DEEP_SEA == kind -> if (daylight < 0.2f) WeatherPreset.CLEAR_NIGHT else WeatherPreset.CLEAR_DAY
                condition.contains("尘暴") || condition.contains("沙") || condition.contains("尘") -> WeatherPreset.DUST
                condition.contains("雾") || condition.contains("霾") -> WeatherPreset.FOG
                kind == SceneKind.TITAN && condition.contains("甲烷雨") -> WeatherPreset.RAIN_LIGHT
                condition.contains("放电") -> WeatherPreset.OVERCAST
                condition.contains("云") || condition.contains("超旋") -> WeatherPreset.CLOUDY
                condition.contains("晴") -> if (daylight < 0.2f) WeatherPreset.CLEAR_NIGHT else WeatherPreset.CLEAR_DAY
                else -> WeatherPreset.EXOTIC
            }
        }
        val snow = snowHeavinessFor(condition)
        if (snow > 0f || condition.contains("雪")) {
            return when {
                condition.contains("暴雪") || condition.contains("强降雪") || snow >= 0.99f -> WeatherPreset.BLIZZARD
                snow >= 0.85f -> WeatherPreset.SNOW_HEAVY
                snow >= 0.55f -> WeatherPreset.SNOW_MID
                else -> WeatherPreset.SNOW_LIGHT
            }
        }
        val rain = rainHeavinessFor(condition)
        if (rain > 0f || condition.contains("雨")) {
            return when {
                condition.contains("雷") -> WeatherPreset.THUNDER
                condition.contains("暴雨") || condition.contains("大雨") || rain >= 0.99f -> WeatherPreset.RAIN_HEAVY
                condition.contains("中雨") || condition.contains("阵雨") || rain >= 0.5f -> WeatherPreset.RAIN_MID
                else -> WeatherPreset.RAIN_LIGHT
            }
        }
        if (condition.contains("尘暴") || condition.contains("尘")) return WeatherPreset.DUST
        if (condition.contains("雾")) return WeatherPreset.FOG
        if (condition.contains("霾")) return WeatherPreset.HAZE
        if (condition.contains("阴")) return WeatherPreset.OVERCAST
        if (condition.contains("晴间") || condition.contains("少云") || condition.contains("局部")) return WeatherPreset.PARTLY
        if (condition.contains("多云")) return WeatherPreset.CLOUDY
        if (condition.startsWith("晴") || condition == "晴") {
            return if (daylight < 0.18f) WeatherPreset.CLEAR_NIGHT else WeatherPreset.CLEAR_DAY
        }
        return if (daylight < 0.18f) WeatherPreset.CLEAR_NIGHT else WeatherPreset.PARTLY
    }

    private fun keyframesFor(
        kind: SceneKind,
        preset: WeatherPreset,
        sunColor: Int,
        deckLight: Int?,
        deckDark: Int?,
    ): WeatherKeyframes {
        val base = WeatherPresets.keyframesFor(preset)
        if (deckLight == null || deckDark == null) return base
        fun tint(k: WeatherKeyframes, light: Int, dark: Int): WeatherKeyframes {
            val day = k.day.copy(cloudLightArgb = light, cloudDarkArgb = dark)
            val night = k.night.copy(
                cloudLightArgb = lerpArgb(light, 0xFF48546C.toInt(), 0.55f),
                cloudDarkArgb = lerpArgb(dark, 0xFF141A26.toInt(), 0.6f),
            )
            val warm = lerpTime(night, day, 0.5f).copy(tintArgb = 0xFFC98252.toInt(), tintAlpha = 0.22f)
            return k.copy(night = night, dawn = warm, day = day, dusk = warm)
        }
        return tint(base, deckLight, deckDark)
    }

    private fun keyframesFor(kind: SceneKind, preset: WeatherPreset, sunColor: Int): WeatherKeyframes =
        WeatherPresets.keyframesFor(preset)

    private fun presetNameKey(preset: WeatherPreset, condition: String): String = "${preset.name}|$condition"

    private fun defaultTwilight(elevationDeg: Double): Float =
        if (elevationDeg in -12.0..8.0) (1.0 - kotlin.math.abs(elevationDeg) / 12.0).coerceIn(0.0, 1.0).toFloat() else 0f

    private fun sunColorFor(kind: SceneKind): Int = when (kind) {
        SceneKind.MARS_TWILIGHT -> 0xFFF4C98E.toInt()
        SceneKind.JUPITER_BANDS, SceneKind.HOT_JUPITER, SceneKind.EXO_HOT_JUPITER -> 0xFFFFD9A0.toInt()
        SceneKind.SATURN_RINGS -> 0xFFFFE8B8.toInt()
        SceneKind.URANUS_BANDS -> 0xFFBFE8F0.toInt()
        SceneKind.NEPTUNE_BANDS, SceneKind.EXO_SUB_NEPTUNE -> 0xFF9CC8F0.toInt()
        SceneKind.SUN_PHOTOSPHERE -> 0xFFFFF1D6.toInt()
        SceneKind.EARTH_NIGHT_CLOUD -> 0xFFB7C6E2.toInt()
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

    private fun colorOf(argb: Int): Int = argb or (0xFF shl 24)

    private fun argbOf(argb: Int): Int = argb or (0xFF shl 24)
}
