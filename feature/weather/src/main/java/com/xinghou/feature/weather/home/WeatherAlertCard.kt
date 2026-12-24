package com.xinghou.feature.weather.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.Plate
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.AlertTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.designsystem.theme.tokens.XinghouColors
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.WeatherAlert
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun WeatherAlertCard(
    alert: WeatherAlert,
    alertCount: Int,
    nowMillis: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val severityColor = AlertTokens.colorFor(alert.severity, colors)
    Plate(
        modifier = modifier
            .xinghouClickable(onClick = onClick, pressedScale = 0.98f, contentDescription = "${alert.title}，点击查看详情")
            .heightIn(min = ComponentTokens.Alert.minHeight),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .width(ComponentTokens.Alert.severityBarWidth)
                    .height(ComponentTokens.Alert.minHeight)
                    .background(severityColor),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = alert.title,
                        color = colors.inkPrimary,
                        style = XinghouTypeScale.CardTitle,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    ObservatoryGlyph(
                        icon = ObservatoryIcon.SUN,
                        modifier = Modifier.size(ComponentTokens.Alert.iconSize),
                        color = severityColor,
                    )
                }
                Spacer(Modifier.height(4.dp))
                val meta = buildList {
                    add(relativeUpdateText(alert.updatedAtMillis, nowMillis))
                    alert.onsetText?.let { add(it) }
                    alert.probabilityPct?.let { add("概率 $it%") }
                    if (alertCount > 1) add("另有 ${alertCount - 1} 条")
                }.joinToString("  /  ")
                Text(
                    text = meta,
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.Caption,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = alert.body,
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.Condition,
                    maxLines = ComponentTokens.Alert.bodyMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
                alert.action?.let { action ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = action,
                        color = colors.inkPrimary,
                        fontSize = XinghouTypeScale.Condition.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = alert.source,
                    color = colors.inkTertiary,
                    style = XinghouTypeScale.Micro,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlertDetailSheet(
    alert: WeatherAlert,
    onDismiss: () -> Unit,
) {
    val colors = LocalXinghouColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxWidth = minOf(LocalConfiguration.current.screenWidthDp, 560)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.sheet,
        shape = ShapeTokens.Sheet,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = alert.title,
                    color = colors.inkPrimary,
                    style = XinghouTypeScale.SheetTitle,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(ComponentTokens.Sheet.closeTouch)
                        .xinghouClickable(onClick = onDismiss, contentDescription = "关闭预警详情"),
                    contentAlignment = Alignment.Center,
                ) {
                    ObservatoryGlyph(ObservatoryIcon.CLOSE, Modifier.size(20.dp), color = colors.inkPrimary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = listOfNotNull(alert.onsetText, alert.probabilityPct?.let { "概率 $it%" }, alert.source).joinToString("  /  "),
                color = colors.inkSecondary,
                style = XinghouTypeScale.Caption,
            )
            Spacer(Modifier.height(12.dp))
            Text(text = alert.body, color = colors.inkPrimary, style = XinghouTypeScale.Body)
            alert.action?.let {
                Spacer(Modifier.height(10.dp))
                Text(text = it, color = colors.inkPrimary, style = XinghouTypeScale.CardTitle)
            }
            Spacer(Modifier.height(8.dp))
            Text(text = "影响范围：当前目的地", color = colors.inkSecondary, style = XinghouTypeScale.Caption)
            val width = with(LocalConfiguration.current) { screenWidthDp.dp }
            if (width < 560.dp) Spacer(Modifier.height(4.dp))
        }
    }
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
