package com.xinghou.core.domain.alerts

import com.xinghou.core.domain.climate.alertProbability
import com.xinghou.core.model.HazardKind
import com.xinghou.core.model.WeatherAlert
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class AlertLabelKind { WARNING, RISK, WATCH, LONG_TERM, ENVIRONMENT }

fun alertLabelKind(alert: WeatherAlert): AlertLabelKind = when {
    alert.persistent -> AlertLabelKind.ENVIRONMENT
    alert.longTerm -> AlertLabelKind.LONG_TERM
    else -> when (alert.kind) {
        HazardKind.WARNING -> AlertLabelKind.WARNING
        HazardKind.RISK -> AlertLabelKind.RISK
        HazardKind.WATCH -> AlertLabelKind.WATCH
    }
}

fun alertLabelText(kind: AlertLabelKind): String = when (kind) {
    AlertLabelKind.WARNING -> "预警"
    AlertLabelKind.RISK -> "风险提示"
    AlertLabelKind.WATCH -> "监测"
    AlertLabelKind.LONG_TERM -> "长期风险"
    AlertLabelKind.ENVIRONMENT -> "环境提示"
}

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val dayTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm")

/**
 * 预警元信息片段（不含分隔符，UI 用 " / " 连接）：
 * 以风险发生/预测生效时刻为起点，而非进入页面时的生成时间；随后是结束时间与经校准过滤后的概率。
 * - 预测型（未来生效）：显示绝对生效时刻「HH:mm 预计生效」；
 * - 已发生型：显示「已生效」或规则自带生效描述；
 * - 常驻环境/长期风险：用「常驻」「持续生效」表达持续状态，不显示入口生成时间。
 */
fun alertMetaParts(alert: WeatherAlert, nowMillis: Long): List<String> {
    val zone = ZoneId.systemDefault()
    val parts = mutableListOf<String>()
    val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
    val onset = alert.validFromMillis
    val onsetText = alert.onsetText?.trim()?.takeIf { it.isNotBlank() }
    when {
        alert.persistent -> parts += "常驻"
        alert.longTerm -> parts += "持续生效"
        onset != null && onset > nowMillis + 60_000L -> {
            val start = Instant.ofEpochMilli(onset).atZone(zone)
            parts += if (start.toLocalDate() == now.toLocalDate()) {
                "${timeFormatter.format(start)} 预计生效"
            } else {
                "${dayTimeFormatter.format(start)} 预计生效"
            }
        }
        onsetText != null && !onsetText.contains("预计") -> parts += onsetText
        onset != null || onsetText != null -> parts += "已生效"
        else -> {
            val updated = Instant.ofEpochMilli(alert.updatedAtMillis).atZone(zone)
            parts += "${timeFormatter.format(updated)} 更新"
        }
    }
    alert.expiresAtMillis?.let { expiresMillis ->
        val end = Instant.ofEpochMilli(expiresMillis).atZone(zone)
        parts += if (end.toLocalDate() == now.toLocalDate()) {
            "至 ${timeFormatter.format(end)}"
        } else {
            "${dayTimeFormatter.format(end)} 结束"
        }
    }
    alertProbability(alert)?.let { parts += "概率 $it%" }
    return parts
}

/** 详情高亮定位：initialId 为空时指向首个环境提示；找不到或不存在返回 null。 */
fun resolveAlertInitialIndex(allAlerts: List<WeatherAlert>, initialId: String?): Int? {
    if (allAlerts.isEmpty()) return null
    if (initialId == null) {
        val index = allAlerts.indexOfFirst { it.persistent }
        return if (index >= 0) index else null
    }
    val index = allAlerts.indexOfFirst { it.id == initialId }
    return if (index >= 0) index else null
}

/** 详情展示顺序：活跃预警在前、环境提示在后；调用方按 id 把原始下标映射到重排后的位置。 */
fun orderedAlertIdsForDetail(alerts: List<WeatherAlert>): List<String> =
    alerts.filterNot { it.persistent }.map { it.id } + alerts.filter { it.persistent }.map { it.id }
