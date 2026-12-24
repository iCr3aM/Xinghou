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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.Plate
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import kotlin.math.max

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
                    nightCondition = yesterday.nightCondition,
                    glyph = yesterday.glyph,
                    nightGlyph = yesterday.nightGlyph,
                    highText = actualHigh(yesterday, unit),
                    lowText = actualLow(yesterday, unit),
                    highValue = yesterday.highK ?: yesterday.highC.toDouble(),
                    lowValue = yesterday.lowK ?: yesterday.lowC.toDouble(),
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

private fun ForecastDay.toView(unit: TemperatureUnit, isToday: Boolean, isYesterday: Boolean): DayView {
    val wind = wind ?: WindInfo.parse(windText)
    return DayView(
        label = label,
        dateText = dateText,
        condition = condition,
        nightCondition = nightCondition,
        glyph = glyph,
        nightGlyph = nightGlyph,
        highText = TemperatureFormatter.formatDayHigh(this, unit),
        lowText = TemperatureFormatter.formatDayLow(this, unit),
        highValue = highK ?: highC.toDouble(),
        lowValue = lowK ?: lowC.toDouble(),
        windLabel = wind?.shortText() ?: windText?.take(12).orEmpty(),
        windDirectionDeg = wind?.directionDeg,
        isToday = isToday,
        isYesterday = isYesterday,
    )
}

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
    val compact = config.screenWidthDp < 360
    val pagePadding = if (compact) 16.dp else 20.dp
    val screenHeight = config.screenHeightDp.dp
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val topBlock = (22.dp + 16.dp + 28.dp + 20.dp + 20.dp) * fontScale
    val bottomBlock = (20.dp + 24.dp + 16.dp + 20.dp + 8.dp) * fontScale
    val minBand = 96.dp * fontScale
    val cardHeight = max((screenHeight * LayoutTokens.fifteenDayCardHeightFraction).value, (topBlock + bottomBlock + minBand).value).dp
    val bandHeight = (cardHeight - topBlock - bottomBlock).coerceAtLeast(72.dp)

    XinghouSheet(onDismissRequest = onDismiss, modifier = modifier, heightFraction = 0.94f) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ComponentTokens.Sheet.headerHeight)
                    .padding(horizontal = pagePadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.size(ComponentTokens.Sheet.closeTouch))
                Text(
                    text = "15 日天气预报",
                    color = colors.inkPrimary,
                    style = XinghouTypeScale.SheetTitle,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                Box(
                    modifier = Modifier
                        .size(ComponentTokens.Sheet.closeTouch)
                        .xinghouClickable(onClick = dismiss, contentDescription = "关闭 15 日天气预报"),
                    contentAlignment = Alignment.Center,
                ) {
                    ObservatoryGlyph(ObservatoryIcon.CLOSE, Modifier.size(20.dp), color = colors.inkPrimary)
                }
            }
            Spacer(Modifier.height(6.dp))
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = pagePadding),
            ) {
                val visibleColumns = if (config.screenWidthDp >= 600) 7 else ComponentTokens.FifteenDay.visibleColumns
                val columnWidth: Dp = maxWidth / visibleColumns
                val scrollState = rememberScrollState()
                val totalWidth = columnWidth * views.size
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardHeight)
                        .clip(ShapeTokens.Plate)
                        .background(colors.plate)
                        .border(1.dp, colors.hairlineStrong, ShapeTokens.Plate),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(scrollState),
                    ) {
                        Box(modifier = Modifier.width(totalWidth).height(cardHeight)) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                views.forEachIndexed { index, day ->
                                    Box(
                                        modifier = Modifier
                                            .width(columnWidth)
                                            .height(cardHeight),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (index == todayIndex) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                                    .clip(ShapeTokens.PlateInset)
                                                    .background(colors.plateRaised)
                                                    .border(1.dp, colors.accent.copy(alpha = 0.35f), ShapeTokens.PlateInset),
                                            )
                                        }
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
                                    .height(bandHeight)
                                    .offset(y = topBlock),
                            ) {
                                val colPx = with(density) { columnWidth.toPx() }
                                val cy = size.height * 0.5f
                                val amp = size.height * 0.34f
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
                            Row(modifier = Modifier.fillMaxSize()) {
                                views.forEach { day ->
                                    DayColumn(
                                        day = day,
                                        columnWidth = columnWidth,
                                        cardHeight = cardHeight,
                                        topBlock = topBlock,
                                        bandHeight = bandHeight,
                                        bottomBlock = bottomBlock,
                                        fontScale = fontScale,
                                    )
                                }
                            }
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
    cardHeight: Dp,
    topBlock: Dp,
    bandHeight: Dp,
    bottomBlock: Dp,
    fontScale: Float,
) {
    val colors = LocalXinghouColors.current
    val innerWidth = (columnWidth - 8.dp).coerceAtLeast(36.dp)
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
    val windSp = autoFitSp(day.windLabel, innerWidth, 10f, 7f)
    Column(
        modifier = Modifier
            .width(columnWidth)
            .height(cardHeight)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(22.dp * fontScale), contentAlignment = Alignment.Center) {
            Text(day.label, color = labelColor, fontSize = labelSp.sp, lineHeight = (labelSp * 1.2f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Box(Modifier.height(16.dp * fontScale), contentAlignment = Alignment.Center) {
            Text(day.dateText, color = subColor, fontSize = dateSp.sp, lineHeight = (dateSp * 1.2f).sp, maxLines = 1)
        }
        Box(Modifier.height(28.dp * fontScale), contentAlignment = Alignment.Center) {
            WeatherGlyph(kind = day.glyph, modifier = Modifier.size(if (fontScale > 1.3f) 24.dp else 22.dp))
        }
        Box(Modifier.height(20.dp * fontScale), contentAlignment = Alignment.Center) {
            Text(day.condition, color = subColor, fontSize = conditionSp.sp, lineHeight = (conditionSp * 1.2f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        Box(Modifier.height(20.dp * fontScale), contentAlignment = Alignment.Center) {
            Text(day.highText, color = textColor, fontSize = highSp.sp, lineHeight = (highSp * 1.2f).sp, maxLines = 1)
        }
        Spacer(Modifier.height(bandHeight))
        Box(Modifier.height(20.dp * fontScale), contentAlignment = Alignment.Center) {
            Text(day.lowText, color = textColor, fontSize = lowSp.sp, lineHeight = (lowSp * 1.2f).sp, maxLines = 1)
        }
        Box(Modifier.height(24.dp * fontScale), contentAlignment = Alignment.Center) {
            WeatherGlyph(kind = day.nightGlyph, modifier = Modifier.size(if (fontScale > 1.3f) 22.dp else 20.dp))
        }
        Box(Modifier.height(16.dp * fontScale), contentAlignment = Alignment.Center) {
            Text(day.nightCondition, color = subColor, fontSize = nightSp.sp, lineHeight = (nightSp * 1.2f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
        Row(
            modifier = Modifier.height(20.dp * fontScale),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (day.windDirectionDeg != null) {
                Text(
                    text = "↑",
                    color = subColor,
                    fontSize = 10.sp,
                    modifier = Modifier.rotate(day.windDirectionDeg.toFloat()),
                )
                Spacer(Modifier.width(2.dp))
            }
            Text(day.windLabel, color = subColor, fontSize = windSp.sp, lineHeight = (windSp * 1.2f).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(8.dp * fontScale))
    }
}
