package com.xinghou.core.renderer

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneThemeSpec
import com.xinghou.core.scene.HeroPalette
import com.xinghou.core.scene.SceneQuality

/** GPU 渲染输入：天空 4 帧时段调色板 + 地形/气雾/体积云/粒子参数 + 质量档细节层数。 */
data class SceneRenderSpec(
    val sky: SkyFramePalette,
    val gpu: SceneGpuParams,
) {
    companion object {
        /** [theme] 为 `SceneThemeResolver` 推导的主题规格：其 daylight/twilight/dustLevel 覆盖默认推导，保证 GL 与 AGSL 同源。 */
        fun from(
            body: CelestialBody,
            palette: HeroPalette,
            quality: SceneQuality,
            theme: SceneThemeSpec? = null,
        ): SceneRenderSpec {
            val elevationM = body.climateSpec?.elevationM ?: 0.0
            val dust = theme?.dustLevel ?: palette.dustLevel
            return SceneRenderSpec(
                sky = skyFramePalette(
                    kind = body.scene.kind,
                    condition = body.condition,
                    solarElevationDeg = body.solarElevationDeg,
                    elevationM = elevationM,
                    palette = palette,
                    daylightOverride = theme?.daylight,
                    twilightOverride = theme?.twilight,
                    dustOverride = theme?.dustLevel,
                    solarAzimuthDeg = body.solarAzimuthDeg,
                    spin = com.xinghou.core.scene.AstronomyLighting.rotationPhase(body.scene.kind, com.xinghou.core.scene.SceneTime.nowMillis()),
                ),
                gpu = sceneGpuParamsFor(body.scene.kind, body.condition, elevationM, dust, quality),
            )
        }
    }
}
