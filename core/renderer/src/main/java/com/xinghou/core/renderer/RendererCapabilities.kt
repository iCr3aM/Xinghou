package com.xinghou.core.renderer

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/** 场景渲染后端：按 GLES 3.1 → GLES 3.0 → AGSL → 静态回落链逐级降级。 */
enum class RendererBackend(val label: String) {
    GLES31("gles31"),
    GLES30("gles30"),
    AGSL("agsl"),
    STATIC("static"),
    ;

    val isGles: Boolean get() = this == GLES31 || this == GLES30
}

/** 设备图形能力探测结果；[select] 为纯函数，便于单测验证回落链顺序。 */
data class RendererCapabilities(
    val glEsVersion: Int,
    val hasCompute: Boolean,
    val sdkInt: Int,
) {
    fun select(): RendererBackend = select(glEsVersion, hasCompute, sdkInt)

    companion object {
        /** OpenGL ES 版本编码与 ActivityManager.reqGlEsVersion 一致：major << 16 | minor。 */
        const val GLES_3_0: Int = 0x30000
        const val GLES_3_1: Int = 0x30001
        const val API_OREO: Int = 26
        const val API_TIRAMISU: Int = 33

        fun encodeGlEsVersion(major: Int, minor: Int): Int = (major shl 16) or (minor and 0xFFFF)

        fun select(glVersion: Int, hasCompute: Boolean, sdkInt: Int): RendererBackend = when {
            sdkInt < API_OREO -> RendererBackend.STATIC
            glVersion >= GLES_3_1 && hasCompute -> RendererBackend.GLES31
            glVersion >= GLES_3_0 -> RendererBackend.GLES30
            sdkInt >= API_TIRAMISU -> RendererBackend.AGSL
            else -> RendererBackend.STATIC
        }

        /** 运行时探测：读取设备声明的 GLES 版本；compute 为 GLES 3.1 核心能力。 */
        fun probe(context: Context): RendererCapabilities {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val glVersion = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
            return RendererCapabilities(
                glEsVersion = glVersion,
                hasCompute = glVersion >= GLES_3_1,
                sdkInt = Build.VERSION.SDK_INT,
            )
        }
    }
}
