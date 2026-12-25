package com.xinghou.feature.weather.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit

/** 24 小时逐时：无卡片容器、无竖分隔线，只保留时间、温度曲线、天气图标与风场。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HourlySection(
    body: CelestialBody,
    unit: TemperatureUnit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val listState = rememberSaveable(body.id, saver = LazyListState.Saver) { LazyListState() }
    val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val hasWind = body.hourly.any { it.wind != null }
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val visibleColumns = when {
            maxWidth >= 540.dp -> 7
            fontScale > 1.35f -> 4
            else -> ComponentTokens.Hourly.visibleColumns
        }
        val gap = 8.dp
        val columnWidth = (maxWidth - gap * (visibleColumns - 1)) / visibleColumns
        val density = LocalDensity.current
        val colPx = with(density) { columnWidth.toPx() }
        val gapPx = with(density) { gap.toPx() }
        val timeRowHeight = 18.dp * fontScale
        val tempRowHeight = 24.dp * fontScale
        val spacerHeight = 8.dp * fontScale
        val glyphSize = 24.dp * fontScale.coerceAtMost(1.5f)
        val windRowHeight = if (hasWind) 18.dp * fontScale else 0.dp
        val rowHeight = timeRowHeight + ComponentTokens.Hourly.curveBandHeight + tempRowHeight +
            spacerHeight + glyphSize + windRowHeight + 8.dp
        val temps = body.hourly.map { it.temperatureK ?: (it.temperatureC + 273.15) }
        val minV = temps.minOrNull() ?: 0.0
        val maxV = temps.maxOrNull() ?: 1.0
        val span = (maxV - minV).coerceAtLeast(0.0001)
        val bandTop = with(density) { timeRowHeight.toPx() }
        val bandHeight = with(density) { ComponentTokens.Hourly.curveBandHeight.toPx() }

        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        if (temps.size < 2) return@drawBehind
                        val scrollIndex = listState.firstVisibleItemIndex
                        val scrollOffset = listState.firstVisibleItemScrollOffset
                        val step = colPx + gapPx
                        val baseX = -(scrollIndex * step + scrollOffset)
                        fun xAt(i: Int) = baseX + i * step + colPx * 0.5f
                        fun yAt(v: Double): Float {
                            val t = ((v - minV) / span).toFloat()
                            return bandTop + bandHeight * (0.82f - t * 0.64f)
                        }
                        val path = Path().apply {
                            moveTo(xAt(0), yAt(temps[0]))
                            for (i in 1 until temps.size) {
                                val px = xAt(i - 1)
                                val py = yAt(temps[i - 1])
                                val cx = xAt(i)
                                val cy = yAt(temps[i])
                                cubicTo((px + cx) / 2f, py, (px + cx) / 2f, cy, cx, cy)
                            }
                        }
                        drawPath(path, colors.accent.copy(alpha = 0.78f), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
                        temps.forEachIndexed { i, v ->
                            drawCircle(colors.dataRangeHot.copy(alpha = 0.9f), radius = 2.dp.toPx(), center = Offset(xAt(i), yAt(v)))
                        }
                    },
            )
            LazyRow(
                state = listState,
                flingBehavior = snapBehavior,
                horizontalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .semantics { contentDescription = "24 小时逐时天气，横向滑动查看" },
            ) {
                itemsIndexed(body.hourly) { _, point ->
                    HourlyColumn(
                        point = point,
                        unit = unit,
                        columnWidth = columnWidth,
                        rowHeight = rowHeight,
                        fontScale = fontScale,
                        timeRowHeight = timeRowHeight,
                        tempRowHeight = tempRowHeight,
                        spacerHeight = spacerHeight,
                        glyphSize = glyphSize,
                        windRowHeight = windRowHeight,
                        showWind = hasWind,
                    )
                }
            }
        }
    }
}

@Composable
private fun HourlyColumn(
    point: HourlyPoint,
    unit: TemperatureUnit,
    columnWidth: Dp,
    rowHeight: Dp,
    fontScale: Float,
    timeRowHeight: Dp,
    tempRowHeight: Dp,
    spacerHeight: Dp,
    glyphSize: Dp,
    windRowHeight: Dp,
    showWind: Boolean,
) {
    val colors = LocalXinghouColors.current
    val isNow = point.timeLabel == "现在"
    val hourText = TemperatureFormatter.formatHourly(point, unit)
    val timeSp = autoFitSp(point.timeLabel, columnWidth * 0.94f, XinghouTypeScale.Caption.fontSize.value, 7f)
    val hourSp = autoFitSp(hourText, columnWidth * 0.94f, XinghouTypeScale.NumericS.fontSize.value, 7f)
    val windSp = autoFitSp(point.wind?.shortText().orEmpty(), columnWidth * 0.80f, XinghouTypeScale.Micro.fontSize.value, 6f)
    Column(
        modifier = Modifier.width(columnWidth).height(rowHeight).padding(top = 2.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.height(timeRowHeight), contentAlignment = Alignment.Center) {
            Text(
                text = point.timeLabel,
                color = if (isNow) colors.accentFunctional else colors.inkSecondary,
                fontSize = timeSp.sp,
                lineHeight = (timeSp * 1.2f).sp,
                fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(ComponentTokens.Hourly.curveBandHeight))
        Box(modifier = Modifier.height(tempRowHeight), contentAlignment = Alignment.Center) {
            Text(
                text = hourText,
                color = colors.inkPrimary,
                fontSize = hourSp.sp,
                lineHeight = (hourSp * 1.2f).sp,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(spacerHeight))
        WeatherGlyph(kind = point.glyph, modifier = Modifier.size(glyphSize))
        if (showWind) {
            Spacer(Modifier.height(2.dp * fontScale))
            Box(modifier = Modifier.height((windRowHeight - 2.dp * fontScale).coerceAtLeast(12.dp)), contentAlignment = Alignment.Center) {
                Text(
                    text = point.wind?.shortText().orEmpty(),
                    color = colors.inkSecondary,
                    fontSize = windSp.sp,
                    lineHeight = (windSp * 1.2f).sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
