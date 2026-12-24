package com.xinghou.core.domain.theme

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneThemeSpec
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 场景 → 语义主题规格推导（纯 Kotlin，无 Compose 依赖）。
 * 只输出天空、强调色与表面微调色；不透明观测片与文字色由设计系统统一保证对比度。
 */
object SceneThemeResolver {

    private const val OBSIDIAN = 0xFF0E1117
    private const val AIRLESS_DAY_ACCENT = 0xFFB7C7E0

    fun resolve(
        body: CelestialBody,
        daylightOverride: Float? = null,
        twilightOverride: Float? = null,
        dustLevelOverride: Float? = null,
    ): SceneThemeSpec {
        val scene = body.scene
        val airless = isAirless(body)
        val computedDaylight = daylightOverride ?: computeDaylight(body.solarElevationDeg)
        val twilight = twilightOverride ?: computeTwilight(body.solarElevationDeg)
        val dust = dustLevelOverride ?: computeDust(body)
        val accent = scene.accentStartColor
        val top = mix(scene.topColor, 0xFF080A0F, 0.20f * (1f - computedDaylight) * 0.6f)
        val mid = mix(scene.midColor, 0xFF080A0F, 0.18f * (1f - computedDaylight) * 0.6f)
        val bottom = mix(scene.bottomColor, OBSIDIAN, 0.28f)
        val bodyAccent = if (airless) {
            mix(scene.accentMidColor, AIRLESS_DAY_ACCENT, 0.35f * computedDaylight)
        } else {
            scene.accentMidColor
        }
        val params = buildMap {
            put("daylight", computedDaylight)
            put("twilight", twilight)
            put("dust", dust)
            put("elevationM", (body.climateSpec?.elevationM ?: 0.0).toFloat())
            put("tidallyLocked", if (body.climateSpec?.tidallyLocked == true) 1f else 0f)
            put("airless", if (airless) 1f else 0f)
        }
        return SceneThemeSpec(
            skyTopArgb = top,
            skyMidArgb = mid,
            skyBottomArgb = bottom,
            bodyAccentArgb = bodyAccent,
            accentStartArgb = scene.accentStartColor,
            accentMidArgb = scene.accentMidColor,
            accentEndArgb = scene.accentEndColor,
            surfaceTintArgb = mix(OBSIDIAN, bodyAccent, 0.06f),
            daylight = computedDaylight,
            twilight = twilight,
            dustLevel = dust,
            isAirless = airless,
            isTidallyLocked = body.climateSpec?.tidallyLocked == true,
            sceneParams = params,
        )
    }

    fun computeDaylight(elevationDeg: Double): Float = ((elevationDeg + 6.0) / 12.0).coerceIn(0.0, 1.0).toFloat()

    fun computeTwilight(elevationDeg: Double): Float =
        if (elevationDeg in -12.0..8.0) (1.0 - abs(elevationDeg) / 12.0).coerceIn(0.0, 1.0).toFloat() else 0f

    private fun computeDust(body: CelestialBody): Float {
        val condition = body.condition
        return when {
            condition.contains("尘暴") -> 1.0f
            condition.contains("高尘") -> 0.68f
            condition.contains("扬尘") -> 0.35f
            else -> 0f
        }
    }

    fun isAirless(body: CelestialBody): Boolean = when (body.scene.kind) {
        SceneKind.MOON_NIGHT, SceneKind.MERCURY_SOLAR, SceneKind.PLUTO_ICE,
        SceneKind.BLACK_HOLE, SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR,
        SceneKind.MAGNETAR, SceneKind.GALAXY -> true
        else -> false
    }

    private fun mix(a: Long, b: Long, t: Float): Long {
        val tt = max(0f, min(1f, t))
        val ar = ((a shr 16) and 0xFF).toInt()
        val ag = ((a shr 8) and 0xFF).toInt()
        val ab = (a and 0xFF).toInt()
        val br = ((b shr 16) and 0xFF).toInt()
        val bg = ((b shr 8) and 0xFF).toInt()
        val bb = (b and 0xFF).toInt()
        val r = (ar * (1 - tt) + br * tt).toInt().coerceIn(0, 255)
        val g = (ag * (1 - tt) + bg * tt).toInt().coerceIn(0, 255)
        val bl = (ab * (1 - tt) + bb * tt).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or bl.toLong()
    }
}
