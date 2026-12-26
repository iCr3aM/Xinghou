package com.xinghou.core.renderer

import android.content.Context

/**
 * 渲染层运行时开关：默认关闭（沿用现有 AGSL/静态路径）；
 * 调试构建可通过启动 Intent extra [EXTRA_GLES] 开启 GLES 路径做验证。
 */
object RendererRuntime {
    const val EXTRA_GLES: String = "xinghou.gles"

    @Volatile
    var glesEnabled: Boolean = false

    fun resolveBackend(capabilities: RendererCapabilities, glesEnabled: Boolean): RendererBackend =
        if (glesEnabled) capabilities.select() else RendererBackend.AGSL

    fun backendFor(context: Context): RendererBackend =
        resolveBackend(RendererCapabilities.probe(context), glesEnabled)

    fun reset() {
        glesEnabled = false
    }
}
