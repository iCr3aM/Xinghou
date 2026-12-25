package com.xinghou.core.domain.climate

import com.xinghou.core.model.EventRateSpec
import kotlin.math.exp
import kotlin.math.roundToInt

/** 泊松至少发生一次概率；负速率、负窗口或非法值返回 null。 */
fun poissonAtLeastOnce(ratePerDay: Double, windowHours: Double): Double? {
    if (!ratePerDay.isFinite() || !windowHours.isFinite()) return null
    if (ratePerDay < 0.0 || windowHours < 0.0) return null
    return 1.0 - exp(-ratePerDay * windowHours / 24.0)
}

/**
 * 已校准活动概率（0..100）：仅接受 calibrated=true、mode=POISSON 且来源为 https 的配置；
 * 用速率区间中点计算窗口内至少一次概率，不伪造逐小时精准曲线。
 */
fun probabilityWindow(spec: EventRateSpec?, hours: Double): Int? {
    if (spec == null || !spec.calibrated || spec.mode != "POISSON") return null
    if (!spec.referenceUrl.startsWith("https://")) return null
    if (!hours.isFinite() || hours < 0.0) return null
    val min = spec.ratePerDayMin ?: return null
    val max = spec.ratePerDayMax ?: return null
    if (!min.isFinite() || !max.isFinite() || min < 0.0 || max < min) return null
    val probability = poissonAtLeastOnce((min + max) / 2.0, hours) ?: return null
    return (probability * 100.0).roundToInt().coerceIn(0, 100)
}
