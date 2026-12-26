package com.xinghou.core.renderer

import android.content.Context
import com.xinghou.core.scene.SceneQuality

/**
 * 渲染层运行时开关：默认关闭（沿用现有 AGSL/静态路径）；
 * 调试构建可通过启动 Intent extra [EXTRA_GLES] 开启 GLES 路径做验证，
 * 并通过 [EXTRA_QUALITY] 固定质量档位（用于档位对照验证，正式构建忽略）。
 */
object RendererRuntime {
    const val EXTRA_GLES: String = "xinghou.gles"
    const val EXTRA_GLES30: String = "xinghou.gles30"
    const val EXTRA_QUALITY: String = "xinghou.quality"

    @Volatile
    var glesEnabled: Boolean = false

    @Volatile
    var forceGles30: Boolean = false

    @Volatile
    var qualityOverride: SceneQuality? = null

    fun parseQuality(raw: String?): SceneQuality? = when (raw?.trim()?.uppercase()) {
        "HIGH" -> SceneQuality.HIGH
        "MEDIUM" -> SceneQuality.MEDIUM
        "LOW" -> SceneQuality.LOW
        "STATIC" -> SceneQuality.STATIC
        else -> null
    }

    fun resolveBackend(capabilities: RendererCapabilities, glesEnabled: Boolean): RendererBackend =
        if (glesEnabled) capabilities.select() else RendererBackend.AGSL

    fun backendFor(context: Context): RendererBackend =
        resolveBackend(RendererCapabilities.probe(context), glesEnabled)

    /** 后台预热 3D 云噪声与透射率 LUT（不创建 EGL/线程），缩短 GL 首帧初始化耗时。 */
    fun warmUp() {
        CloudNoise.shapeData()
        CloudNoise.detailData()
        TransmittanceLut.lutData()
    }

    fun reset() {
        glesEnabled = false
        forceGles30 = false
        qualityOverride = null
    }
}
