package com.xinghou.feature.weather.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody

/** 上午/降水/尘暴等过程摘要；无对应过程时返回 null 不占位。 */
internal data class ProcessSummary(val title: String, val headline: String, val caption: String)

internal fun processSummary(body: CelestialBody): ProcessSummary? {
    val m = body.metrics
    val cond = body.condition
    val isEarth = body.parentBodyId == "earth" || body.id.startsWith("earth_")
    return when {
        isEarth && m.precipProbabilityPct != null -> {
            val prob = m.precipProbabilityPct!!
            if (prob >= 35) ProcessSummary("降水过程", "预计有降水", "降水概率 $prob%  云量 ${m.cloudCoverPct ?: "—"}%")
            else ProcessSummary("降水过程", "短时间内无降水", "降水概率 $prob%  云量 ${m.cloudCoverPct ?: "—"}%")
        }
        cond.contains("尘暴") || cond.contains("高尘") || cond.contains("扬尘") ->
            ProcessSummary("局地过程", cond, m.visibilityKm?.let { "能见度约 ${it.toInt()} km" } ?: "尘幕影响")
        cond.contains("硫酸云") || cond.contains("云层遮蔽") ->
            ProcessSummary("云层过程", "硫酸云覆盖", m.visibilityKm?.let { "能见度约 ${it.toInt()} km" } ?: "云层遮蔽持续")
        cond.contains("甲烷") ->
            ProcessSummary("局地过程", cond, m.precipProbabilityPct?.let { "降水概率 $it%" } ?: "甲烷循环活跃")
        cond.contains("强风") || cond.contains("急流") ->
            ProcessSummary("风场过程", cond, body.wind?.shortText() ?: "注意固定随身物品")
        cond.contains("火山") || cond.contains("羽流") ->
            ProcessSummary("喷发过程", cond, "羽流高度与风向可能快速变化")
        else -> null
    }
}

/** 过程摘要：无卡片容器，发丝线 + 文字层级。 */
@Composable
internal fun ProcessCard(body: CelestialBody, modifier: Modifier = Modifier) {
    val summary = processSummary(body) ?: return
    val colors = LocalXinghouColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Hairline(color = colors.hairlineStrong)
        Spacer(Modifier.height(12.dp))
        Text(text = summary.title, color = colors.inkSecondary, style = XinghouTypeScale.Kicker)
        Spacer(Modifier.height(6.dp))
        Text(text = summary.headline, color = colors.inkPrimary, style = XinghouTypeScale.SheetTitle)
        Spacer(Modifier.height(4.dp))
        Text(text = summary.caption, color = colors.inkSecondary, style = XinghouTypeScale.Caption, modifier = Modifier.fillMaxWidth())
    }
}
