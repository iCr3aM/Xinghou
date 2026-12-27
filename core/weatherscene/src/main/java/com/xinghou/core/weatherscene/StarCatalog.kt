package com.xinghou.core.weatherscene

import com.xinghou.core.model.SceneKind

/**
 * 通用光照天体表：按真实轨道距离与宿主恒星半径换算视直径，并统一所有场景的发光体显示策略。
 * 太阳系使用轨道半长轴；系外行星使用宿主恒星半径/半长轴（NASA Exoplanet Archive / exoplanet.eu 口径）。
 * 参考来源与数值记录于 docs/superpowers/specs/2026-12-28-universal-celestial-climate-design.md。
 */
object StarCatalog {
    /** 真实比例下的可读上限：指数压缩保留大小排序，巨恒星渐近 4.2°，避免遮挡温度文字与标题。 */
    const val DISPLAY_CAP_DEG = 4.2f

    private data class HostStar(val radiusRsun: Float, val orbitAu: Float, val colorArgb: Int)

    private val SOLAR_RADIUS_DEG_AT_1AU = 0.5333f

    /** 太阳系行星/矮行星轨道半长轴（AU）。 */
    private val SOLAR_ORBIT_AU = mapOf(
        "mercury" to 0.387f,
        "venus" to 0.723f,
        "earth" to 1.0f,
        "moon" to 1.0f,
        "mars" to 1.524f,
        "ceres" to 2.77f,
        "jupiter" to 5.203f,
        "io" to 5.203f,
        "europa" to 5.203f,
        "saturn" to 9.537f,
        "titan" to 9.537f,
        "enceladus" to 9.537f,
        "uranus" to 19.191f,
        "neptune" to 30.07f,
        "triton" to 30.07f,
        "pluto" to 39.482f,
    )

    private val SOLAR_COLORS = mapOf(
        "mercury" to 0xFFFFF4E2.toInt(),
        "venus" to 0xFFFFE9BC.toInt(),
        "earth" to 0xFFFFF6E8.toInt(),
        "moon" to 0xFFFFF6E8.toInt(),
        "mars" to 0xFFFFE8CE.toInt(),
        "jupiter" to 0xFFFFF0D8.toInt(),
        "saturn" to 0xFFFFEED0.toInt(),
        "uranus" to 0xFFE8F4FF.toInt(),
        "neptune" to 0xFFD8EAFF.toInt(),
        "pluto" to 0xFFFFEED8.toInt(),
    )

    /** 系外行星宿主恒星：半径（Rsun）、轨道半长轴（AU）、主星色。 */
    private val HOST_STARS = mapOf(
        "exo_hd_189733b" to HostStar(0.805f, 0.0313f, 0xFFF2E2C4.toInt()),
        "exo_hd_209458b" to HostStar(1.20f, 0.047f, 0xFFFFF4E0.toInt()),
        "exo_wasp_12b" to HostStar(1.57f, 0.0234f, 0xFFFFF2D8.toInt()),
        "exo_51_peg_b" to HostStar(1.15f, 0.0527f, 0xFFFFF4E4.toInt()),
        "wasp_76b" to HostStar(1.73f, 0.0330f, 0xFFFFF6E8.toInt()),
        "kelt_9b" to HostStar(2.36f, 0.03462f, 0xFFEAF2FF.toInt()),
        "cancri_55_e" to HostStar(0.943f, 0.01544f, 0xFFFFE8C8.toInt()),
        "k2_141b" to HostStar(0.681f, 0.00716f, 0xFFFFD8B0.toInt()),
        "exo_kepler_22b" to HostStar(0.979f, 0.849f, 0xFFFFF4E0.toInt()),
        "exo_k2_18b" to HostStar(0.47f, 0.159f, 0xFFFFD8C0.toInt()),
        "exo_kepler_452b" to HostStar(1.11f, 1.046f, 0xFFFFF4E0.toInt()),
        "exo_gj_1214b" to HostStar(0.216f, 0.0143f, 0xFFFFC8A0.toInt()),
        "exo_trappist_1e" to HostStar(0.1192f, 0.0292f, 0xFFFFB890.toInt()),
        "exo_proxima_b" to HostStar(0.154f, 0.0485f, 0xFFFFB080.toInt()),
        "exo_lhs_1140b" to HostStar(0.21f, 0.087f, 0xFFFFB890.toInt()),
        "exo_kepler_186f" to HostStar(0.472f, 0.36f, 0xFFFFC8A0.toInt()),
    )

    fun realAngularDiameterDeg(bodyId: String, parentBodyId: String): Float {
        val id = bodyId.lowercase()
        HOST_STARS[id]?.let { return (SOLAR_RADIUS_DEG_AT_1AU * it.radiusRsun / it.orbitAu).coerceAtLeast(0.005f) }
        val parent = parentBodyId.lowercase()
        val au = SOLAR_ORBIT_AU[parent] ?: SOLAR_ORBIT_AU.entries
            .firstOrNull { parent.startsWith(it.key) }?.value
        if (au != null) return SOLAR_RADIUS_DEG_AT_1AU / au
        return 0.5333f
    }

    /** 指数压缩：小角直径保持真实（0.1° 仍是 0.1°），20°–50° 的巨恒星渐近 14° 但保持大小排序。 */
    fun displayAngularDeg(realDeg: Float): Float {
        val r = realDeg.coerceAtLeast(0.001f)
        return DISPLAY_CAP_DEG * (1f - kotlin.math.exp(-r / DISPLAY_CAP_DEG))
    }

    fun haloScale(realDeg: Float): Float =
        1f + (realDeg / 7f).coerceIn(0f, 2.0f) * 0.30f

    fun colorFor(bodyId: String, parentBodyId: String): Int {
        HOST_STARS[bodyId.lowercase()]?.let { return it.colorArgb }
        val parent = parentBodyId.lowercase()
        return SOLAR_COLORS.entries.firstOrNull { parent.startsWith(it.key) }?.value ?: 0xFFFFF5E4.toInt()
    }

    fun illuminatorFor(
        bodyId: String,
        kind: SceneKind,
        parentBodyId: String,
        mode: Int,
        skyVisibility: SkyVisibility,
        sunColorArgb: Int,
        daylight: Float,
        twilight: Float,
        night: Float,
    ): IlluminatorSpec {
        // 全屏自发光/深空/深海场景：不绘制外部光源盘。
        if (kind == SceneKind.SUN_PHOTOSPHERE || kind == SceneKind.BLACK_HOLE ||
            kind == SceneKind.SUPERNOVA_REMNANT || kind == SceneKind.SUPERNOVA_PROGENITOR ||
            kind == SceneKind.MAGNETAR || kind == SceneKind.GALAXY || kind == SceneKind.DEEP_SEA ||
            mode in SceneMode.SUN..SceneMode.DEEP_SEA
        ) {
            return IlluminatorSpec(kind = IlluminatorKind.NONE, visible = false)
        }
        val realDeg = realAngularDiameterDeg(bodyId, parentBodyId)
        val displayDeg = displayAngularDeg(realDeg)
        val color = colorFor(bodyId, parentBodyId)
        // 地球夜晚由月亮接管；白天/晨昏显示太阳。
        val earthNight = kind == SceneKind.EARTH_NIGHT_CLOUD && night > 0.58f && twilight < 0.22f
        val visible = !earthNight && (kind == SceneKind.EARTH_NIGHT_CLOUD ||
            skyVisibility == SkyVisibility.OPEN_SKY || skyVisibility == SkyVisibility.AIRLESS ||
            skyVisibility == SkyVisibility.HAZE_SKY || skyVisibility == SkyVisibility.GAS_OPAQUE)
        val hugeDisc = displayDeg > 1.2f
        val (x, y) = when {
            earthNight -> 0.80f to 0.20f
            hugeDisc -> 0.80f to 0.14f
            skyVisibility == SkyVisibility.GAS_OPAQUE -> 0.76f to 0.19f
            twilight > 0.35f -> 0.82f to 0.27f
            else -> 0.72f to 0.20f
        }
        val intensity = when {
            skyVisibility == SkyVisibility.GAS_OPAQUE -> 0.92f
            skyVisibility == SkyVisibility.HAZE_SKY -> 0.85f
            else -> 1f
        }
        return IlluminatorSpec(
            kind = if (skyVisibility == SkyVisibility.GAS_OPAQUE || parentBodyId.isExoplanetHost()) {
                IlluminatorKind.STAR
            } else {
                IlluminatorKind.SUN
            },
            visible = visible,
            angularDeg = displayDeg,
            colorArgb = color,
            intensity = intensity,
            halo = haloScale(realDeg),
            x = x,
            y = y,
            realAngularDeg = realDeg,
        )
    }

    private fun String.isExoplanetHost(): Boolean {
        val p = lowercase()
        return p.startsWith("exo_") || p in HOST_STARS.keys
    }
}
