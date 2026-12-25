package com.xinghou.core.domain.alerts

import com.xinghou.core.model.CelestialBody

/** 首页 Sheet 互斥状态：同一时刻最多一个面板可见。 */
sealed interface HomeOverlay {
    data object None : HomeOverlay
    data object FifteenDay : HomeOverlay
    data object Environment : HomeOverlay
    data class LifeAdvice(val advice: com.xinghou.core.model.LifeAdvice) : HomeOverlay
    data class Alerts(val initialAlertId: String?, val bodyId: String) : HomeOverlay
}

val HomeOverlay.isVisible: Boolean get() = this != HomeOverlay.None

/** 预警详情定位到打开时的目的地页，找不到则回退当前选中页。 */
fun bodyForOverlay(pages: List<CelestialBody>, overlay: HomeOverlay, fallback: CelestialBody): CelestialBody =
    when (overlay) {
        is HomeOverlay.Alerts -> pages.firstOrNull { it.id == overlay.bodyId } ?: fallback
        else -> fallback
    }
