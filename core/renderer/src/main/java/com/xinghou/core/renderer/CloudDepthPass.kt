package com.xinghou.core.renderer

import androidx.compose.ui.unit.IntSize
import com.xinghou.core.model.SceneKind
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.foregroundCloudFor
import kotlin.math.PI
import kotlin.math.sin

/**
 * 真 3D 云预深度纯逻辑：云深度切割面、depthCuttingAlpha、前景云 Surface 分辨率与步数。
 * 供 GLES 预深度 FBO、前景云合成与单测共用，禁止新增全屏 fBm/贴图。
 */
object CloudDepthPass {
    const val FOREGROUND_WINDOW: Float = 0.08f
    const val MAX_FOREGROUND_STEPS: Int = 6

    /** 云切割面随 Hero 相位缓慢前后推进；值域落在 [0.2, 0.8]，避免整层突然切换。 */
    fun cutProgress(phase: Float): Float {
        val p = phase - kotlin.math.floor(phase)
        return 0.50f + 0.30f * sin(p * PI).toFloat()
    }

    /** 与 GLSL 预深度合成同式：depth 为归一化云前表面深度，越小越靠近镜头。 */
    fun depthCuttingAlpha(depth: Float, progress: Float, smooth: Float = FOREGROUND_WINDOW): Float {
        val lo = (progress - smooth).coerceIn(0f, 1f)
        val hi = (progress + smooth).coerceIn(lo + 0.0001f, 1f)
        val t = ((depth - lo) / (hi - lo)).coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        return 1f - eased
    }

    /** 前景云 Surface 使用固定 2/3 线性分辨率，避免质量档切换重建 Surface/线程；档位只改步数。 */
    fun overlaySurfaceSize(widthPx: Int, heightPx: Int, quality: SceneQuality): IntSize {
        if (widthPx <= 0 || heightPx <= 0 || quality == SceneQuality.STATIC) return IntSize.Zero
        val scale = 0.66f
        return IntSize(
            (widthPx * scale).toInt().coerceAtLeast(1),
            (heightPx * scale).toInt().coerceAtLeast(1),
        )
    }

    fun overlaySteps(quality: SceneQuality): Int = when (quality) {
        SceneQuality.HIGH -> 6
        SceneQuality.MEDIUM -> 5
        SceneQuality.LOW -> 4
        SceneQuality.STATIC -> 0
    }

    /** 主场景与前景云预深度共用的切割终点；禁止与主 GLES 采用不同上限造成双重叠加。 */
    fun cutEnd(phase: Float): Float = (cutProgress(phase) + FOREGROUND_WINDOW).coerceIn(0.02f, 0.95f)

    fun overlayActiveFor(
        kind: SceneKind,
        condition: String,
        quality: SceneQuality,
        glesAvailable: Boolean,
        elevationM: Double = 0.0,
    ): Boolean = glesAvailable &&
        quality != SceneQuality.STATIC &&
        kind == SceneKind.EARTH_NIGHT_CLOUD &&
        // 高山走 TYPE_ALPINE 2D 云层，无 3D 前景云可切；由 AGSL 云丝回退，避免空转与云消失。
        elevationM < 3500.0 &&
        foregroundCloudFor(kind, condition) > 0.01f
}
