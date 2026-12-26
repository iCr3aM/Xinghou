package com.xinghou.core.scene

import com.xinghou.core.model.SceneKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/** 统一太阳光照：屏幕位置（0..1 自上而下）、世界/屏幕空间光照方向、曝光与环境光比例。 */
data class SunLighting(
    val screenX: Float,
    val screenY: Float,
    val dirX: Float,
    val dirY: Float,
    val dirZ: Float,
    val elevationDeg: Float,
    val azimuthDeg: Float,
    val daylight: Float,
    val exposure: Float,
    val ambient: Float,
)

/** 天体自转参数（NASA 行星概况口径）：恒星日、转轴倾角与太阳日，负值为逆行。 */
data class BodyRotation(
    val siderealRotationHours: Double,
    val axialTiltDeg: Double,
    val solarDayHours: Double,
    val retrograde: Boolean = false,
)

/**
 * 天体运动与光照纯函数（D6）：
 * 1. 太阳方位角/高度角 → 屏幕太阳位置与统一光照方向（天空、地形、云、粒子与回退共用）；
 * 2. 昼夜曝光与环境光比例（驱动 ACES 后期/回退增益）；
 * 3. 各天体自转/轴倾角/太阳日与自转相位；月相/地照由 [MoonPhasePolicy] 提供。
 */
object AstronomyLighting {
    private const val DEG = PI / 180.0

    fun daylightFor(elevationDeg: Double): Float =
        ((elevationDeg + 6.0) / 12.0).coerceIn(0.0, 1.0).toFloat()

    /** 各场景既有构图基位（太阳/月亮/主光源屏幕位置 0..1，自上而下）。 */
    fun defaultSunPos(kind: SceneKind, alpine: Boolean = false): Pair<Float, Float> = when (kind) {
        SceneKind.MARS_TWILIGHT -> 0.80f to 0.26f
        SceneKind.EARTH_NIGHT_CLOUD -> if (alpine) 0.22f to 0.18f else 0.78f to 0.16f
        SceneKind.VENUS_CLOUD -> 0.68f to 0.16f
        SceneKind.MOON_NIGHT -> 0.82f to 0.26f
        SceneKind.PLUTO_ICE -> 0.80f to 0.22f
        SceneKind.MERCURY_SOLAR -> 0.72f to 0.28f
        SceneKind.EXO_ROCKY -> 0.16f to 0.30f
        SceneKind.DEEP_SEA -> 0.50f to 0.00f
        SceneKind.BLACK_HOLE -> 0.56f to 0.42f
        SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR -> 0.50f to 0.44f
        SceneKind.MAGNETAR -> 0.50f to 0.42f
        SceneKind.TITAN -> 0.72f to 0.24f
        SceneKind.IO -> 0.76f to 0.28f
        SceneKind.ENCELADUS -> 0.50f to 0.28f
        SceneKind.LAVA_PLANET -> 0.50f to 0.36f
        SceneKind.GALAXY -> 0.72f to 0.30f
        else -> 0.80f to 0.25f
    }

    /** 全屏构图场景（光球/黑洞/深空）保留中心构图，文字区由压暗与字号保障对比度。 */
    private val FULL_SCREEN_COMPOSITIONS = setOf(
        SceneKind.SUN_PHOTOSPHERE, SceneKind.BLACK_HOLE, SceneKind.SUPERNOVA_REMNANT,
        SceneKind.SUPERNOVA_PROGENITOR, SceneKind.MAGNETAR, SceneKind.GALAXY, SceneKind.DEEP_SEA,
    )

    /**
     * 主光源安全区避让：标题/副标题占顶部 0–38%，温度大字占左下 50–88%，状态行占底部 88–96%；
     * 普通天体的太阳/月亮/主光源推入右侧/中部自由带，避免被文字遮挡或压暗文字可读性。
     */
    fun safeScreenPosition(kind: SceneKind, x: Float, y: Float): Pair<Float, Float> {
        if (kind in FULL_SCREEN_COMPOSITIONS) return x.coerceIn(0.04f, 0.96f) to y.coerceIn(0.04f, 0.94f)
        val rawY = y.coerceIn(0.04f, 0.94f)
        // 压缩映射到 38%–86% 自由带，保留高度角/方位角带来的连续位移而不落入标题或状态行
        val sy = 0.38f + ((rawY - 0.04f) / 0.90f) * 0.48f
        val sx = x.coerceIn(0.04f, 0.96f)
        // 左侧低位会落入温度大字：抬升至中段自由带，保持日出在左、日落在右的方位关系
        val safeY = if (sx < 0.54f && sy > 0.50f) 0.50f else sy
        return sx to safeY
    }

    /**
     * 太阳/主光源位置与光照方向：
     * - 地球按方位角/高度角映射到面向南天的画面（方位 180° 居中，东侧在左、西侧在右）；
     * - 其他天体保留构图基位，仅随高度角微调垂直位置；
     * - 光照方向与屏幕太阳侧别、高度一致，供坡面法线/云自阴影/回退共用。
     */
    fun sunLighting(
        kind: SceneKind,
        solarElevationDeg: Double,
        solarAzimuthDeg: Double = 180.0,
        alpine: Boolean = false,
    ): SunLighting {
        val elev = solarElevationDeg.coerceIn(-90.0, 90.0)
        val az = ((solarAzimuthDeg % 360.0) + 360.0) % 360.0
        val daylight = daylightFor(elev)
        val sinElev = sin(elev * DEG)
        val cosElev = cos(elev * DEG)
        val (rawX, rawY) = if (kind == SceneKind.EARTH_NIGHT_CLOUD) {
            val sx = (0.5 + sin((az - 180.0) * DEG) * 0.42 * cosElev).toFloat().coerceIn(0.04f, 0.96f)
            val sy = (0.60 - sinElev * 0.46).toFloat().coerceIn(0.04f, 0.98f)
            sx to sy
        } else {
            val (bx, by) = defaultSunPos(kind, alpine)
            // 高度角越高，太阳在画面中越靠上（y 越小）
            val sy = (by - ((elev - 35.0) * 0.0022).toFloat()).coerceIn(0.04f, 0.94f)
            bx to sy
        }
        val (x, y) = safeScreenPosition(kind, rawX, rawY)
        val dx = ((x - 0.5f) * 2f).coerceIn(-1f, 1f)
        var lx = dx * 0.62f
        var ly = -0.42f + ((elev - 35.0) * 0.006).toFloat()
        var lz = 0.66f
        val len = sqrt(lx * lx + ly * ly + lz * lz).coerceAtLeast(0.0001f)
        lx /= len
        ly /= len
        lz /= len
        val exposure = 0.86f + 0.24f * daylight
        val ambient = 0.25f + 0.75f * daylight
        return SunLighting(
            screenX = x,
            screenY = y,
            dirX = lx,
            dirY = ly,
            dirZ = lz,
            elevationDeg = elev.toFloat(),
            azimuthDeg = az.toFloat(),
            daylight = daylight,
            exposure = exposure,
            ambient = ambient,
        )
    }

    /** 自转参数表（恒星日/转轴倾角/太阳日，单位小时与度）；无固体表面或未知天体取气态参考值。 */
    fun bodyRotation(kind: SceneKind): BodyRotation = when (kind) {
        SceneKind.EARTH_NIGHT_CLOUD -> BodyRotation(23.9345, 23.44, 24.0)
        SceneKind.MARS_TWILIGHT -> BodyRotation(24.6229, 25.19, 24.6597)
        SceneKind.MOON_NIGHT -> BodyRotation(655.72, 1.54, 709.3)
        SceneKind.MERCURY_SOLAR -> BodyRotation(1407.6, 0.034, 4222.6)
        SceneKind.VENUS_CLOUD -> BodyRotation(5832.5, 177.4, 2802.0, retrograde = true)
        SceneKind.JUPITER_BANDS, SceneKind.EXO_HOT_JUPITER, SceneKind.HOT_JUPITER -> BodyRotation(9.925, 3.13, 9.925)
        SceneKind.SATURN_RINGS -> BodyRotation(10.56, 26.73, 10.56)
        SceneKind.URANUS_BANDS -> BodyRotation(17.24, 97.77, 17.24, retrograde = true)
        SceneKind.NEPTUNE_BANDS, SceneKind.EXO_SUB_NEPTUNE -> BodyRotation(16.11, 28.32, 16.11)
        SceneKind.PLUTO_ICE -> BodyRotation(153.3, 122.5, 153.3, retrograde = true)
        SceneKind.TITAN -> BodyRotation(382.7, 0.3, 382.7)
        SceneKind.IO -> BodyRotation(42.46, 0.05, 42.46)
        SceneKind.ENCELADUS -> BodyRotation(32.9, 0.009, 32.9)
        SceneKind.SUN_PHOTOSPHERE -> BodyRotation(609.12, 7.25, 609.12)
        else -> BodyRotation(24.0, 0.0, 24.0)
    }

    /** 自转相位 0..1：由太阳日周期与历元时间推算，驱动云带/涡旋空间相位。 */
    fun rotationPhase(kind: SceneKind, epochMillis: Long): Float {
        val r = bodyRotation(kind)
        val periodMs = r.solarDayHours * 3_600_000.0
        if (periodMs <= 0.0) return 0f
        val turns = epochMillis / periodMs
        val phase = turns - floor(turns)
        val signed = if (r.retrograde) -phase else phase
        return (((signed % 1.0) + 1.0) % 1.0).toFloat()
    }
}
