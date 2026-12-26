package com.xinghou.core.renderer

import androidx.compose.ui.graphics.toArgb
import com.xinghou.core.scene.HeroPalette

/** GPU 渲染输入：C0 先承接三色色板，C1 起扩展为完整大气/云/地形参数。 */
data class SceneRenderSpec(
    val topArgb: Int,
    val midArgb: Int,
    val bottomArgb: Int,
) {
    companion object {
        private const val OPAQUE_ALPHA = 0xFF000000.toInt()

        fun fromPalette(palette: HeroPalette): SceneRenderSpec = SceneRenderSpec(
            topArgb = palette.top.toArgb() or OPAQUE_ALPHA,
            midArgb = palette.mid.toArgb() or OPAQUE_ALPHA,
            bottomArgb = palette.bottom.toArgb() or OPAQUE_ALPHA,
        )
    }
}
