package com.xinghou.core.domain.climate

import com.xinghou.core.model.CelestialBody
import java.util.Locale
import kotlin.math.roundToInt

data class ProcessSummary(val title: String, val headline: String, val caption: String)

private fun visibilityText(km: Double): String =
    if (km >= 10) km.roundToInt().toString() else String.format(Locale.US, "%.1f", km)

/** 上午/降水/尘暴等过程摘要；无对应过程时返回 null 不占位。 */
fun processSummary(body: CelestialBody): ProcessSummary? {
    val m = body.metrics
    val cond = body.condition
    val isEarth = body.parentBodyId == "earth" || body.id.startsWith("earth_")
    return when {
        isEarth && m.precipProbabilityPct != null -> {
            val facts = buildList {
                m.cloudCoverPct?.let { add("云量 ${it}%") }
                m.visibilityKm?.let { add("能见度约 ${visibilityText(it)} km") }
            }
            val caption = facts.joinToString(" / ").ifBlank {
                body.wind?.shortText()?.takeIf { it.isNotBlank() } ?: "关注临近天气变化"
            }
            ProcessSummary("降水过程", cond, caption)
        }
        cond.contains("尘暴") || cond.contains("高尘") || cond.contains("扬尘") ->
            ProcessSummary("局地过程", cond, m.visibilityKm?.let { "能见度约 ${it.toInt()} km" } ?: "尘幕影响")
        cond.contains("硫酸云") || cond.contains("云层遮蔽") ->
            ProcessSummary("云层过程", "硫酸云覆盖", m.visibilityKm?.let { "能见度约 ${it.toInt()} km" } ?: "云层遮蔽持续")
        cond.contains("甲烷") ->
            ProcessSummary("局地过程", cond, "甲烷循环活跃")
        cond.contains("风暴") ->
            ProcessSummary("风暴过程", cond, body.wind?.shortText() ?: "云层扰动剧烈")
        cond.contains("强风") || cond.contains("急流") ->
            ProcessSummary("风场过程", cond, body.wind?.shortText() ?: "注意固定随身物品")
        cond.contains("火山") || cond.contains("羽流") ->
            ProcessSummary("喷发过程", cond, "羽流高度与风向可能快速变化")
        else -> null
    }
}
