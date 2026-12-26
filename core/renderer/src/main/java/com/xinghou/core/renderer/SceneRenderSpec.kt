package com.xinghou.core.renderer

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.scene.HeroPalette
import com.xinghou.core.scene.SceneQuality

/** GPU 渲染输入：天空 4 帧时段调色板 + 地形/气雾参数 + 质量档细节层数。 */
data class SceneRenderSpec(
    val sky: SkyFramePalette,
    val gpu: SceneGpuParams,
) {
    companion object {
        fun from(body: CelestialBody, palette: HeroPalette, quality: SceneQuality): SceneRenderSpec {
            val elevationM = body.climateSpec?.elevationM ?: 0.0
            return SceneRenderSpec(
                sky = skyFramePalette(body, palette),
                gpu = sceneGpuParamsFor(body.scene.kind, body.condition, elevationM, palette.dustLevel, quality),
            )
        }
    }
}
