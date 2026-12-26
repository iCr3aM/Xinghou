package com.xinghou.core.renderer

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.scene.HeroPalette

/** GPU 渲染输入：C1 承接 4 帧时段天空调色板，C2/C3 起扩展为地形与体积云参数。 */
data class SceneRenderSpec(
    val sky: SkyFramePalette,
) {
    companion object {
        fun from(body: CelestialBody, palette: HeroPalette): SceneRenderSpec =
            SceneRenderSpec(skyFramePalette(body, palette))
    }
}
