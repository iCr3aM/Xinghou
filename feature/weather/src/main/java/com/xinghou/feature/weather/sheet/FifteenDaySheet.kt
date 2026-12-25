package com.xinghou.feature.weather.sheet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.fitSp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.domain.climate.FifteenDayRow
import com.xinghou.core.domain.climate.fifteenDayRows
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureUnit

/**
 * 15 日预报（v3.2 方案 A）：近全屏 Sheet + 顶部紧凑趋势带 + 竖向每日列表。
 * 逐日行可点击展开夜间、风向风速与概率；昨日/今天用轻高亮区分。
 */
@Composable
fun FifteenDaySheet(
    body: CelestialBody,
    unit: TemperatureUnit = TemperatureUnit.CELSIUS,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val (rows, todayIndex) = remember(body.id, unit, body.forecast15, body.yesterday) {
        fifteenDayRows(body, unit)
    }
    val lowAll = rows.minOfOrNull { it.lowK } ?: 0.0
    val highAll = rows.maxOfOrNull { it.highK } ?: 1.0
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }

    XinghouSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        heightFraction = 0.94f,
        fillHeight = true,
    ) { dismiss ->
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            XinghouSheetHeader(
                title = "15 日天气预报",
                onClose = dismiss,
                closeDescription = "关闭 15 日天气预报",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = LayoutTokens.cardInnerPadding),
            ) {
                TrendBand(
                    rows = rows,
                    lowAll = lowAll,
                    highAll = highAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LayoutTokens.pageHorizontalPadding)
                        .height(ComponentTokens.FifteenDay.trendHeight),
                )
                Spacer(Modifier.height(8.dp))
                rows.forEachIndexed { index, row ->
                    val key = "${row.label}-${row.dateText}-$index"
                    DayRowItem(
                        row = row,
                        isToday = index == todayIndex,
                        lowAll = lowAll,
                        highAll = highAll,
                        expanded = expandedKey == key,
                        onToggle = { expandedKey = if (expandedKey == key) null else key },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrendBand(
    rows: List<FifteenDayRow>,
    lowAll: Double,
    highAll: Double,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier.padding(vertical = 6.dp)) {
        if (rows.size < 2) return@Canvas
        val span = (highAll - lowAll).coerceAtLeast(1.0)
        val pad = size.width * 0.04f
        val usable = size.width - pad * 2f
        val cy = size.height * 0.5f
        val amp = size.height * 0.36f
        fun xAt(i: Int) = pad + usable * i / (rows.size - 1).toFloat()
        fun yAt(v: Double) = cy - (((v - lowAll) / span).toFloat() - 0.5f) * 2f * amp
        fun drawSeries(values: List<Double>, color: androidx.compose.ui.graphics.Color, dashed: Boolean) {
            val path = Path().apply {
                moveTo(xAt(0), yAt(values[0]))
                for (i in 1 until values.size) {
                    val px = xAt(i - 1)
                    val py = yAt(values[i - 1])
                    val cx = xAt(i)
                    val cyv = yAt(values[i])
                    cubicTo((px + cx) / 2f, py, (px + cx) / 2f, cyv, cx, cyv)
                }
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = 1.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = if (dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null,
                ),
            )
            values.forEachIndexed { i, v ->
                drawCircle(color, radius = 2.2.dp.toPx(), center = Offset(xAt(i), yAt(v)))
            }
        }
        drawSeries(rows.map { it.highK }, colors.dataRangeHot, dashed = false)
        drawSeries(rows.map { it.lowK }, colors.dataRangeCold, dashed = true)
    }
}

@Composable
private fun DayRowItem(
    row: FifteenDayRow,
    isToday: Boolean,
    lowAll: Double,
    highAll: Double,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val alpha = if (row.isYesterday) 0.60f else 1f
    val labelColor = if (isToday) colors.inkPrimary else colors.inkSecondary.copy(alpha = alpha)
    val textColor = colors.inkPrimary.copy(alpha = alpha)
    val subColor = colors.inkSecondary.copy(alpha = alpha)
    val lowSp = fitSp(row.lowText, 44f, 14f, 7f, fontScale)
    val highSp = fitSp(row.highText, 44f, 14f, 7f, fontScale)

    Box(
        modifier = modifier
            .clip(ShapeTokens.PlateInset)
            .background(if (isToday) colors.accent.copy(alpha = 0.08f) else androidx.compose.ui.graphics.Color.Transparent)
            .then(
                if (isToday) {
                    Modifier.border(1.dp, colors.accent.copy(alpha = 0.32f), ShapeTokens.PlateInset)
                } else {
                    Modifier
                },
            )
            .xinghouClickable(
                onClick = onToggle,
                pressedScale = 0.99f,
                contentDescription = "${row.label} ${row.condition} ${row.lowText} 到 ${row.highText}，点击${if (expanded) "收起" else "展开"}详情",
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.width(48.dp)) {
                    Text(
                        text = row.label,
                        color = if (isToday) colors.inkPrimary else labelColor,
                        style = XinghouTypeScale.CardTitle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Text(
                        text = row.dateText,
                        color = subColor,
                        style = XinghouTypeScale.Caption,
                        maxLines = 1,
                    )
                }
                WeatherGlyph(kind = row.glyph, modifier = Modifier.size(26.dp))
                Text(
                    text = row.condition,
                    color = subColor,
                    style = XinghouTypeScale.Condition,
                    maxLines = 2,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = row.lowText,
                    color = subColor,
                    fontSize = lowSp.sp,
                    lineHeight = (lowSp * 1.2f).sp,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.width(44.dp),
                )
                RangeBar(
                    lowK = row.lowK,
                    highK = row.highK,
                    lowAll = lowAll,
                    highAll = highAll,
                    modifier = Modifier.width(52.dp).height(10.dp),
                )
                Text(
                    text = row.highText,
                    color = textColor,
                    fontSize = highSp.sp,
                    lineHeight = (highSp * 1.2f).sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.width(44.dp),
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 56.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (row.hasNightDifference) {
                        WeatherGlyph(kind = row.nightGlyph, modifier = Modifier.size(18.dp))
                        Text(
                            text = "夜间 ${row.nightCondition}",
                            color = subColor,
                            style = XinghouTypeScale.Caption,
                        )
                    }
                    val windArrowDeg = row.windDirectionDeg
                    if (row.windLabel.isNotBlank()) {
                        if (windArrowDeg != null) {
                            WindArrow(degrees = windArrowDeg, color = subColor)
                        }
                        Text(
                            text = row.windLabel,
                            color = subColor,
                            style = XinghouTypeScale.Caption,
                        )
                    }
                    row.probability?.let { prob ->
                        Text(
                            text = "概率 $prob%",
                            color = subColor,
                            style = XinghouTypeScale.Caption,
                        )
                    }
                }
            }
        }
    }
}


@Composable
private fun RangeBar(
    lowK: Double,
    highK: Double,
    lowAll: Double,
    highAll: Double,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    Canvas(modifier = modifier) {
        val span = (highAll - lowAll).coerceAtLeast(1.0)
        val w = size.width
        val h = size.height
        val trackH = 4.dp.toPx()
        val y = h * 0.5f
        drawRoundRect(
            color = colors.hairlineStrong,
            topLeft = Offset(0f, y - trackH * 0.5f),
            size = Size(w, trackH),
            cornerRadius = CornerRadius(trackH * 0.5f),
        )
        val start = ((lowK - lowAll) / span).toFloat().coerceIn(0f, 1f)
        val end = ((highK - lowAll) / span).toFloat().coerceIn(0f, 1f)
        val left = w * start
        val right = (w * end).coerceAtLeast(left + 4.dp.toPx())
        drawRoundRect(
            brush = Brush.horizontalGradient(
                listOf(colors.dataRangeCold, colors.accent, colors.dataRangeHot),
                startX = left,
                endX = right,
            ),
            topLeft = Offset(left, y - trackH * 0.5f),
            size = Size((right - left).coerceAtMost(w - left), trackH),
            cornerRadius = CornerRadius(trackH * 0.5f),
        )
    }
}

@Composable
private fun WindArrow(degrees: Int, color: androidx.compose.ui.graphics.Color) {
    Canvas(modifier = Modifier.size(10.dp).rotate(degrees.toFloat())) {
        val strokeWidth = 1.4.dp.toPx()
        val w = size.width
        val h = size.height
        drawLine(
            color = color,
            start = Offset(w * 0.5f, h * 0.86f),
            end = Offset(w * 0.5f, h * 0.16f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        val head = Path().apply {
            moveTo(w * 0.28f, h * 0.40f)
            lineTo(w * 0.5f, h * 0.16f)
            lineTo(w * 0.72f, h * 0.40f)
        }
        drawPath(head, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    }
}
