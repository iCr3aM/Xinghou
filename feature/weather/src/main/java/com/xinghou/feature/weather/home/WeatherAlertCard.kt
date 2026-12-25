package com.xinghou.feature.weather.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.AlertTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.WeatherAlert
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 预警条：无圆角容器，以左侧严重度色条 + 柔和底色区分，内容允许两行标题。 */
@Composable
internal fun WeatherAlertCard(
    alert: WeatherAlert,
    nowMillis: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val severityColor = AlertTokens.colorFor(alert.severity, colors)
    val container = AlertTokens.containerFor(alert.severity, colors)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(container)
            .xinghouClickable(
                onClick = onClick,
                pressedScale = 0.98f,
                contentDescription = "${alert.title}，点击查看详情",
            ),
    ) {
        Box(
            modifier = Modifier
                .width(ComponentTokens.Alert.severityBarWidth)
                .fillMaxHeight()
                .background(severityColor),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        ) {
            Text(
                text = alert.title,
                color = colors.inkPrimary,
                style = XinghouTypeScale.CardTitle,
                maxLines = 2,
            )
            Spacer(Modifier.height(4.dp))
            val meta = buildList {
                add(relativeUpdateText(alert.updatedAtMillis, nowMillis))
                alert.onsetText?.let { add(it) }
                alert.probabilityPct?.let { add("概率 $it%") }
            }.joinToString("  /  ")
            Text(
                text = meta,
                color = colors.inkSecondary,
                style = XinghouTypeScale.Caption,
                maxLines = 2,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = alert.body,
                color = colors.inkSecondary,
                style = XinghouTypeScale.Condition,
            )
            alert.action?.let { action ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = action,
                    color = colors.inkPrimary,
                    fontSize = XinghouTypeScale.Condition.fontSize,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = kindLabel(alert),
                color = colors.inkTertiary,
                style = XinghouTypeScale.Micro,
            )
        }
    }
}

@Composable
internal fun AlertDetailSheet(
    alert: WeatherAlert,
    onDismiss: () -> Unit,
) {
    val colors = LocalXinghouColors.current
    XinghouSheet(onDismissRequest = onDismiss, heightFraction = 0.62f) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            XinghouSheetHeader(
                title = "预警提示",
                onClose = dismiss,
                closeDescription = "关闭预警详情",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LayoutTokens.pageHorizontalPadding),
            ) {
                XinghouText(
                    text = alert.title,
                    role = AdaptiveTextTokens.ItemTitle,
                    color = colors.inkPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                )
                Spacer(Modifier.height(8.dp))
                val meta = listOfNotNull(
                    kindLabel(alert),
                    alert.onsetText,
                    alert.probabilityPct?.let { "概率 $it%" },
                ).joinToString("  /  ")
                Text(
                    text = meta,
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.Caption,
                )
                Spacer(Modifier.height(12.dp))
                Hairline(color = colors.hairline)
                Spacer(Modifier.height(12.dp))
                Text(text = alert.body, color = colors.inkPrimary, style = XinghouTypeScale.Body)
                alert.action?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(text = it, color = colors.inkPrimary, style = XinghouTypeScale.CardTitle)
                }
                Spacer(Modifier.height(12.dp))
                Text(text = "影响范围：当前目的地", color = colors.inkSecondary, style = XinghouTypeScale.Caption)
            }
        }
    }
}

private fun kindLabel(alert: WeatherAlert): String = when (alert.kind) {
    com.xinghou.core.model.HazardKind.WARNING -> "预警"
    com.xinghou.core.model.HazardKind.RISK -> if (alert.persistent) "环境提示" else "风险提示"
    com.xinghou.core.model.HazardKind.WATCH -> "监测"
}

private fun relativeUpdateText(updatedAtMillis: Long, nowMillis: Long): String {
    val diff = (nowMillis - updatedAtMillis).coerceAtLeast(0L)
    val minutes = diff / 60_000L
    val hours = minutes / 60L
    return when {
        minutes < 1 -> "刚刚更新"
        minutes < 60 -> "${minutes} 分钟前更新"
        hours < 24 -> "${hours} 小时前更新"
        else -> {
            val fmt = DateTimeFormatter.ofPattern("MM/dd HH:mm")
            "更新于 ${fmt.format(Instant.ofEpochMilli(updatedAtMillis).atZone(ZoneId.systemDefault()))}"
        }
    }
}
