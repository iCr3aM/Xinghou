package com.xinghou.core.domain.alerts

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.LifeAdvice

/** 首页 Sheet 互斥状态：同一时刻最多一个面板可见；页面级浮层均携带触发页目的地 id。 */
sealed interface HomeOverlay {
    data object None : HomeOverlay
    data class FifteenDay(val bodyId: String) : HomeOverlay
    data class Environment(val bodyId: String) : HomeOverlay
    data class LifeAdvice(val advice: com.xinghou.core.model.LifeAdvice, val bodyId: String) : HomeOverlay
    data class Alerts(val initialAlertId: String?, val bodyId: String) : HomeOverlay
}

val HomeOverlay.isVisible: Boolean get() = this != HomeOverlay.None

val HomeOverlay.bodyId: String?
    get() = when (this) {
        HomeOverlay.None -> null
        is HomeOverlay.FifteenDay -> bodyId
        is HomeOverlay.Environment -> bodyId
        is HomeOverlay.LifeAdvice -> bodyId
        is HomeOverlay.Alerts -> bodyId
    }

/** 所有页面级浮层统一按打开时的目的地 id 定位，找不到则回退当前选中页。 */
fun bodyForOverlay(pages: List<CelestialBody>, overlay: HomeOverlay, fallback: CelestialBody): CelestialBody {
    val bodyId = overlay.bodyId ?: return fallback
    return pages.firstOrNull { it.id == bodyId } ?: fallback
}

/** 生活建议与其展示页同源：按标签与图标在解析后的目的地中匹配，缺失时退回触发项。 */
fun adviceForOverlay(body: CelestialBody, overlay: HomeOverlay.LifeAdvice): LifeAdvice =
    body.advice.firstOrNull { it.label == overlay.advice.label && it.icon == overlay.advice.icon }
        ?: overlay.advice
