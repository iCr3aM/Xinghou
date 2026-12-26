package com.xinghou.core.renderer

import com.xinghou.core.scene.SceneQuality

/** 后期参数：曝光、bloom 强度/阈值/模糊半径、ACES 与 dither 开关。 */
data class PostParams(
    val exposure: Float,
    val bloomStrength: Float,
    val bloomThreshold: Float,
    val bloomRadius: Float,
    val dither: Boolean,
    val aces: Boolean,
)

/** 质量档 → 后期参数：HIGH bloom + ACES + dither；MEDIUM ACES + dither；LOW/STATIC 直接输出不走后期。 */
fun postParamsFor(quality: SceneQuality): PostParams = when (quality) {
    SceneQuality.HIGH -> PostParams(
        exposure = 1.0f,
        bloomStrength = 0.55f,
        bloomThreshold = 0.62f,
        bloomRadius = 1.35f,
        dither = true,
        aces = true,
    )
    SceneQuality.MEDIUM -> PostParams(
        exposure = 1.0f,
        bloomStrength = 0f,
        bloomThreshold = 0.62f,
        bloomRadius = 1.0f,
        dither = true,
        aces = true,
    )
    SceneQuality.LOW -> PostParams(
        exposure = 1.0f,
        bloomStrength = 0f,
        bloomThreshold = 1f,
        bloomRadius = 1f,
        dither = false,
        aces = true,
    )
    SceneQuality.STATIC -> PostParams(
        exposure = 1.0f,
        bloomStrength = 0f,
        bloomThreshold = 1f,
        bloomRadius = 1f,
        dither = false,
        aces = false,
    )
}

/**
 * HIGH/MEDIUM/LOW 统一走离屏场景与 ACES 合成，避免暂停/滑动降档到 LOW 时出现色调跳变；
 * 仅 bloom（HIGH）与 dither（HIGH/MEDIUM）随档位递减，STATIC 走非 GL 回退。
 */
fun postEnabled(quality: SceneQuality): Boolean =
    quality == SceneQuality.HIGH || quality == SceneQuality.MEDIUM || quality == SceneQuality.LOW

/** 仅 HIGH 走半分辨率亮度提取 + 两趟高斯模糊。 */
fun bloomEnabled(quality: SceneQuality): Boolean = quality == SceneQuality.HIGH
