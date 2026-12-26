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

/** 后期参数：HIGH/MEDIUM/LOW 共用同一套 ACES + bloom + dither，避免切档/暂停降采样时亮度跳变。 */
fun postParamsFor(quality: SceneQuality): PostParams = when (quality) {
    SceneQuality.HIGH, SceneQuality.MEDIUM, SceneQuality.LOW -> PostParams(
        exposure = 1.0f,
        bloomStrength = 0.55f,
        bloomThreshold = 0.62f,
        bloomRadius = 1.35f,
        dither = true,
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
 * HIGH/MEDIUM/LOW 统一走离屏场景与相同 ACES/bloom/dither 合成，质量档只改变内部分辨率；
 * STATIC 走非 GL 回退。
 */
fun postEnabled(quality: SceneQuality): Boolean =
    quality == SceneQuality.HIGH || quality == SceneQuality.MEDIUM || quality == SceneQuality.LOW

/** 所有 GL 动画档位共用 bloom 开关，避免降采样/切档时后期突变。 */
fun bloomEnabled(quality: SceneQuality): Boolean = postEnabled(quality)
