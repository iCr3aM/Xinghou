package com.xinghou.core.domain.alerts

import com.xinghou.core.domain.alerts.rules.AirlessRules
import com.xinghou.core.domain.alerts.rules.DeepSpaceRules
import com.xinghou.core.domain.alerts.rules.EarthRules
import com.xinghou.core.domain.alerts.rules.ExoplanetRules
import com.xinghou.core.domain.alerts.rules.MarsRules
import com.xinghou.core.domain.alerts.rules.TitanRules
import com.xinghou.core.domain.alerts.rules.VenusGiantRules
import com.xinghou.core.model.AlertCertainty
import com.xinghou.core.model.AlertInput
import com.xinghou.core.model.HazardKind
import com.xinghou.core.model.WeatherAlert
import java.time.Instant
import java.time.ZoneId

/**
 * 通用风险/预警引擎（纯函数，无外部依赖）。
 * 规则注册表按天体族输出风险提示；相同天体、相同规则、相同内容稳定去重；
 * 时间戳仅在状态内容变化时刷新，有效期按 onset + duration 计算。
 */
object AlertEngine {

    val rules: List<HazardRule> = listOf(
        EarthRules,
        MarsRules,
        AirlessRules,
        VenusGiantRules,
        TitanRules,
        ExoplanetRules,
        DeepSpaceRules,
    )

    fun generate(
        input: AlertInput,
        nowMillis: Long,
        previous: Map<String, WeatherAlert> = emptyMap(),
    ): List<WeatherAlert> {
        val zone = ZoneId.systemDefault()
        val localDate = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toString()
        val ctx = HazardContext.from(input)
        val results = rules.flatMap { rule -> rule.evaluate(ctx) }
            .distinctBy { it.rule }

        val fresh = results.map { res ->
            val baseKey = when {
                res.persistent -> "${input.bodyId}:${res.rule}:env"
                res.longTerm -> "${input.bodyId}:${res.rule}:long"
                else -> "${input.bodyId}:${res.rule}:$localDate"
            }
            val from = when {
                res.persistent || res.longTerm || res.ongoing -> nowMillis
                else -> res.onsetHours?.let { nowMillis + it * 3_600_000L }
            }
            val until = if (res.persistent || res.longTerm) null else res.durationHours?.let { duration ->
                val startOffset = if (res.ongoing) 0 else (res.onsetHours ?: 0)
                nowMillis + (startOffset + duration) * 3_600_000L
            }
            val onsetText = when {
                res.persistent || res.longTerm -> null
                res.ongoing -> "已生效"
                res.onsetHours != null -> "预计 ${res.onsetHours} 小时后影响"
                else -> null
            }
            WeatherAlert(
                id = "$baseKey:${res.severity.name}",
                dedupeKey = baseKey,
                title = res.title,
                severity = res.severity,
                updatedAtMillis = nowMillis,
                validFromMillis = from,
                expiresAtMillis = until,
                onsetText = onsetText,
                probabilityPct = res.probabilityPct,
                body = res.body,
                action = res.action,
                kind = res.kind,
                category = res.category,
                certainty = res.certainty,
                persistent = res.persistent,
                longTerm = res.longTerm,
            )
        }
        return sort(stabilize(fresh, previous))
    }

    /** 内容不变时沿用旧的首次更新时间与生效时间，避免每 60s 刷新成「刚刚更新」。 */
    fun stabilize(fresh: List<WeatherAlert>, previous: Map<String, WeatherAlert>): List<WeatherAlert> {
        val now = fresh.firstOrNull()?.updatedAtMillis ?: return fresh
        val byKey = previous.values.associateBy { it.dedupeKey }
        return fresh.map { alert ->
            val old = byKey[alert.dedupeKey]
            val oldExpiry = old?.expiresAtMillis
            val stillValid = old != null && (oldExpiry == null || oldExpiry > now)
            if (stillValid && old != null && contentSignature(old) == contentSignature(alert)) {
                alert.copy(
                    updatedAtMillis = old.updatedAtMillis,
                    validFromMillis = old.validFromMillis ?: alert.validFromMillis,
                    expiresAtMillis = old.expiresAtMillis ?: alert.expiresAtMillis,
                )
            } else {
                alert
            }
        }
    }

    private fun contentSignature(a: WeatherAlert): String = listOf(
        a.title, a.body, a.action.orEmpty(), a.severity.name, a.kind.name,
        a.category.name, a.certainty?.name.orEmpty(), a.probabilityPct?.toString().orEmpty(),
        a.persistent.toString(), a.longTerm.toString(), a.onsetText.orEmpty(),
    ).joinToString("|")

    private fun sort(alerts: List<WeatherAlert>): List<WeatherAlert> {
        val certaintyRank = mapOf(
            AlertCertainty.OBSERVED to 0,
            AlertCertainty.LIKELY to 1,
            AlertCertainty.POSSIBLE to 2,
            AlertCertainty.WATCHING to 3,
        )
        val kindRank = mapOf(HazardKind.WARNING to 0, HazardKind.RISK to 1, HazardKind.WATCH to 2)
        return alerts.sortedWith(
            compareBy<WeatherAlert> {
                when {
                    it.persistent -> 2
                    it.longTerm -> 1
                    else -> 0
                }
            }
                .thenBy { -it.severity.ordinal }
                .thenBy { certaintyRank[it.certainty] ?: 9 }
                .thenBy { kindRank[it.kind] ?: 9 }
                .thenBy { it.dedupeKey }
        )
    }
}
