package com.xinghou.feature.weather.sheet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo

private data class DayView(
    val label: String,
    val dateText: String,
    val condition: String,
    val nightCondition: String,
    val glyph: WeatherGlyphKind,
    val nightGlyph: WeatherGlyphKind,
    val highText: String,
    val lowText: String,
    val highValue: Double,
    val lowValue: Double,
    val windLabel: String,
    val windDirectionDeg: Int?,
    val isToday: Boolean,
    val isYesterday: Boolean,
)

private data class DayLayout(
    val contentTop: Dp,
    val labelH: Dp,
    val dateH: Dp,
    val glyphH: Dp,
    val conditionH: Dp,
    val highH: Dp,
    val bandH: Dp,
    val lowH: Dp,
    val nightGlyphH: Dp,
    val nightConditionH: Dp,
    val windH: Dp,
    val bottomPad: Dp,
) {
    val topBlock: Dp get() = contentTop + labelH + dateH + glyphH + conditionH + highH
    val bottomBlock: Dp
        get() = lowH + nightGlyphH + nightConditionH + windH + bottomPad
    val cardHeight: Dp get() = topBlock + bandH + bottomBlock
}

private fun dayLayout(fontScale: Float, hasNightDiff: Boolean): DayLayout {
    val fs = fontScale.coerceIn(1f, 2f)
    return DayLayout(
        contentTop = 8.dp,
        labelH = 20.dp * fs,
        dateH = 16.dp * fs,
        glyphH = 28.dp,
        conditionH = 20.dp * fs,
        highH = 22.dp * fs,
        bandH = (104.dp * (1f + (fs - 1f) * 0.4f)),
        lowH = 22.dp * fs,
        nightGlyphH = if (hasNightDiff) 24.dp else 0.dp,
        nightConditionH = if (hasNightDiff) 18.dp * fs else 0.dp,
        windH = 18.dp * fs + if (fs > 1.35f) 18.dp else 0.dp,
        bottomPad = 8.dp,
    )
}

private fun actualHigh(a: DayActual, unit: TemperatureUnit): String =
    a.highK?.let { TemperatureFormatter.formatKelvin(it, unit, compact = true) }
        ?: TemperatureFormatter.format(a.highC, unit)

private fun actualLow(a: DayActual, unit: TemperatureUnit): String =
    a.lowK?.let { TemperatureFormatter.formatKelvin(it, unit, compact = true) }
        ?: TemperatureFormatter.format(a.lowC, unit)

private fun buildViews(body: CelestialBody, unit: TemperatureUnit): Pair<List<DayView>, Int> {
    val yesterday = body.yesterday
    val todayIndex = if (yesterday != null) ComponentTokens.FifteenDay.todayColumnIndex else 0
    val views = buildList {
        if (yesterday != null) {
            val wind = yesterday.wind
            add(
                DayView(
                    label = "昨天",
                    dateText = yesterday.dateText,
                    condition = yesterday.condition,
                    nightCondition = stripNightPrefix(yesterday.condition, yesterday.nightCondition),
                    glyph = yesterday.glyph,
                    nightGlyph = yesterday.nightGlyph,
                    highText = actualHigh(yesterday, unit),
                    lowText = actualLow(yesterday, unit),
                    highValue = yesterday.highK ?: (yesterday.highC + 273.15),
                    lowValue = yesterday.lowK ?: (yesterday.lowC + 273.15),
                    windLabel = wind?.shortText() ?: "—",
                    windDirectionDeg = wind?.directionDeg,
                    isToday = false,
                    isYesterday = true,
                ),
            )
        }
        val forecastTodayIndex = if (yesterday != null) todayIndex - 1 else 0
        body.forecast15.forEachIndexed { index, day ->
            add(day.toView(unit, isToday = index == forecastTodayIndex, isYesterday = false))
        }
    }
    return views to todayIndex
}

/** 夜间描述若以白天现象开头（如「晴 低温」），去掉与白天重复的前缀，只保留差异信息。 */
private fun stripNightPrefix(dayCondition: String, nightCondition: String): String {
    if (nightCondition == dayCondition) return ""
    if (dayCondition.isNotBlank() && nightCondition.startsWith(dayCondition)) {
        return nightCondition.removePrefix(dayCondition).trim()
    }
    return nightCondition
}

private fun ForecastDay.toView(unit: TemperatureUnit, isToday: Boolean, isYesterday: Boolean): DayView {
    val wind = wind ?: WindInfo.parse(windText)
    return DayView(
        label = label,
        dateText = dateText,
        condition = condition,
        nightCondition = stripNightPrefix(condition, nightCondition),
        glyph = glyph,
        nightGlyph = nightGlyph,
        highText = TemperatureFormatter.formatDayHigh(this, unit),
        lowText = TemperatureFormatter.formatDayLow(this, unit),
        highValue = highK ?: (highC + 273.15),
        lowValue = lowK ?: (lowC + 273.15),
        windLabel = wind?.shortText() ?: windText?.take(12).orEmpty(),
        windDirectionDeg = wind?.directionDeg,
        isToday = isToday,
        isYesterday = isYesterday,
    )
}

/** 15 日预报：内容自适应高度、无外层卡片、今天仅用轻高亮带安全包住整列文字。 */
@Composable
fun FifteenDaySheet(
    body: CelestialBody,
    unit: TemperatureUnit = TemperatureUnit.CELSIUS,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val (views, todayIndex) = buildViews(body, unit)
    val config = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val pagePadding = LayoutTokens.pageHorizontalPadding
    val hasNightDiff = views.any {
        it.nightGlyph != it.glyph || (it.nightCondition.isNotBlank() && it.nightCondition != it.condition)
    }
    val layout = dayLayout(fontScale, hasNightDiff)

    XinghouSheet(onDismissRequest = onDismiss, modifier = modifier, heightFraction = 0.94f) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = LayoutTokens.cardInnerPadding),
        ) {
            XinghouSheetHeader(
                title = "15 日天气预报",
                onClose = dismiss,
                closeDescription = "关闭 15 日天气预报",
            )
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = pagePadding),
            ) {
                val visibleColumns = when {
                    config.screenWidthDp >= 600 -> 7
                    fontScale > 1.35f -> 4
                    else -> ComponentTokens.FifteenDay.visibleColumns
                }
                val columnWidth: Dp = maxWidth / visibleColumns
                val scrollState = rememberScrollState()
                val totalWidth = columnWidth * views.size
                val cardHeight = layout.cardHeight
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardHeight)
                        .horizontalScroll(scrollState),
                ) {
                    Box(modifier = Modifier.width(totalWidth).height(cardHeight)) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            views.forEachIndexed { index, day ->
                                Box(
                                    modifier = Modifier
                                        .width(columnWidth)
                                        .height(cardHeight),
                                ) {
                                    if (index == todayIndex) {
                                        Box(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .padding(horizontal = 2.dp, vertical = 4.dp)
                                                .clip(ShapeTokens.PlateInset)
                                                .background(colors.accent.copy(alpha = 0.08f))
                                                .border(1.dp, colors.accent.copy(alpha = 0.32f), ShapeTokens.PlateInset),
                                        )
                                    }
                                    DayColumn(
                                        day = day,
                                        columnWidth = columnWidth,
                                        layout = layout,
                                        hasNightDiff = hasNightDiff,
                                        fontScale = fontScale,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                        val highs = views.map { it.highValue }
                        val lows = views.map { it.lowValue }
                        val maxV = (highs + lows).maxOrNull() ?: 1.0
                        val minV = (highs + lows).minOrNull() ?: 0.0
                        val span = (maxV - minV).coerceAtLeast(0.0001)
                        val density = LocalDensity.current
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(layout.bandH)
                                .offset(y = layout.topBlock),
                        ) {
                            val colPx = with(density) { columnWidth.toPx() }
                            val cy = size.height * 0.5f
                            val amp = size.height * 0.32f
                            fun xAt(i: Int) = i * colPx + colPx * 0.5f
                            fun yAt(v: Double) = cy - (((v - minV) / span).toFloat() - 0.5f) * 2f * amp
                            fun drawSeries(values: List<Double>, color: androidx.compose.ui.graphics.Color, dashed: Boolean) {
                                if (values.size < 2) return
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
                            drawSeries(highs, colors.dataRangeHot, dashed = false)
                            drawSeries(lows, colors.dataRangeCold, dashed = true)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayColumn(
    day: DayView,
    columnWidth: Dp,
    layout: DayLayout,
    hasNightDiff: Boolean,
    fontScale: Float,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val innerWidth = (columnWidth - 12.dp).coerceAtLeast(36.dp)
    val alpha = if (day.isYesterday) 0.60f else 1f
    val labelColor = if (day.isToday) colors.inkPrimary else colors.inkSecondary.copy(alpha = alpha)
    val textColor = colors.inkPrimary.copy(alpha = alpha)
    val subColor = colors.inkSecondary.copy(alpha = alpha)
    val labelSp = autoFitSp(day.label, innerWidth, 15f, 8f)
    val dateSp = autoFitSp(day.dateText, innerWidth, 11f, 7f)
    val conditionSp = autoFitSp(day.condition, innerWidth, 11f, 7f)
    val nightSp = autoFitSp(day.nightCondition, innerWidth, 10f, 7f)
    val highSp = autoFitSp(day.highText, innerWidth, 13f, 7f)
    val lowSp = autoFitSp(day.lowText, innerWidth, 13f, 7f)
    val windWidth = if (day.windDirectionDeg != null) (innerWidth - 20.dp).coerceAtLeast(24.dp) else innerWidth
    val windSp = autoFitSp(day.windLabel, windWidth, 10f, 6f)
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(layout.contentTop))
        Box(Modifier.height(layout.labelH), contentAlignment = Alignment.Center) {
            Text(day.label, color = labelColor, fontSize = labelSp.sp, lineHeight = (labelSp * 1.2f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Box(Modifier.height(layout.dateH), contentAlignment = Alignment.Center) {
            Text(day.dateText, color = subColor, fontSize = dateSp.sp, lineHeight = (dateSp * 1.2f).sp, maxLines = 1)
        }
        Box(Modifier.height(layout.glyphH), contentAlignment = Alignment.Center) {
            WeatherGlyph(kind = day.glyph, modifier = Modifier.size(if (fontScale > 1.3f) 24.dp else 22.dp))
        }
        Box(Modifier.height(layout.conditionH), contentAlignment = Alignment.Center) {
            Text(day.condition, color = subColor, fontSize = conditionSp.sp, lineHeight = (conditionSp * 1.2f).sp, maxLines = 2, textAlign = TextAlign.Center)
        }
        Box(Modifier.height(layout.highH), contentAlignment = Alignment.Center) {
            Text(day.highText, color = textColor, fontSize = highSp.sp, lineHeight = (highSp * 1.2f).sp, maxLines = 1)
        }
        Spacer(Modifier.height(layout.bandH))
        Box(Modifier.height(layout.lowH), contentAlignment = Alignment.Center) {
            Text(day.lowText, color = textColor, fontSize = lowSp.sp, lineHeight = (lowSp * 1.2f).sp, maxLines = 1)
        }
        if (hasNightDiff) {
            val showNight = day.nightGlyph != day.glyph ||
                (day.nightCondition.isNotBlank() && day.nightCondition != day.condition)
            Box(Modifier.height(layout.nightGlyphH), contentAlignment = Alignment.Center) {
                if (showNight) {
                    WeatherGlyph(kind = day.nightGlyph, modifier = Modifier.size(if (fontScale > 1.3f) 22.dp else 20.dp))
                }
            }
            Box(Modifier.height(layout.nightConditionH), contentAlignment = Alignment.Center) {
                if (showNight) {
                    Text(day.nightCondition, color = subColor, fontSize = nightSp.sp, lineHeight = (nightSp * 1.2f).sp, maxLines = 2, textAlign = TextAlign.Center)
                }
            }
        }
        Row(
            modifier = Modifier.height(layout.windH),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (day.windDirectionDeg != null) {
                WindArrow(degrees = day.windDirectionDeg, color = subColor)
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = day.windLabel,
                color = subColor,
                fontSize = windSp.sp,
                lineHeight = (windSp * 1.2f).sp,
                maxLines = 3,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(layout.bottomPad))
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
