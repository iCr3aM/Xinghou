package com.xinghou.core.renderer

import com.xinghou.core.scene.SceneQuality

/** 天气场景渲染器统一协议：feature 层不感知 EGL/GL 细节，仅下发场景、档位与暂停状态。 */
interface WeatherRenderer {
    fun setScene(spec: SceneRenderSpec)

    fun setQuality(quality: SceneQuality)

    fun setPaused(paused: Boolean)

    fun setSize(width: Int, height: Int)

    fun release()
}
