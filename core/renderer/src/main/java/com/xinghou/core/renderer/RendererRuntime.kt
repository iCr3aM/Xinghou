package com.xinghou.core.renderer

import android.content.Context
import com.xinghou.core.scene.SceneQuality

/**
 * 渲染层运行时开关：默认启用 GLES 3D 场景；GL 初始化失败或能力不足时自动回落 AGSL/STATIC。
 * 调试构建可通过 [EXTRA_AGSL] 强制回退 AGSL 做 A/B 对照，通过 [EXTRA_GLES30] 验证 GLES 3.0 路径，
 * 通过 [EXTRA_QUALITY] 固定质量档位（正式构建忽略）。
 */
object RendererRuntime {
    const val EXTRA_GLES: String = "xinghou.gles"
    const val EXTRA_AGSL: String = "xinghou.agsl"
    const val EXTRA_GLES30: String = "xinghou.gles30"
    const val EXTRA_QUALITY: String = "xinghou.quality"

    @Volatile
    var glesEnabled: Boolean = true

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
        PrecipTexture.lutBytes()
        PrecipTexture.atlasBytes()
    }

    fun reset() {
        glesEnabled = true
        forceGles30 = false
        qualityOverride = null
    }
}
