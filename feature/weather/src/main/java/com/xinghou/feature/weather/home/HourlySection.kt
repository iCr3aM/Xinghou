package com.xinghou.feature.weather.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.saveable.rememberSaveable
import com.xinghou.core.designsystem.component.Plate
import com.xinghou.core.designsystem.component.SectionHeader
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit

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

    Plate(modifier = modifier) {
        SectionHeader(index = 2, title = "24 小时天气")
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.divider),
        )
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val visibleColumns = if (maxWidth >= 600.dp) 7 else 5
            val columnWidth = (maxWidth - 8.dp * (visibleColumns - 1)) / visibleColumns
            val gap = 8.dp
            val density = LocalDensity.current
            val colPx = with(density) { columnWidth.toPx() }
            val gapPx = with(density) { gap.toPx() }
            val rowHeight = 18.dp + ComponentTokens.Hourly.curveBandHeight + 22.dp + 6.dp +
                ComponentTokens.Hourly.glyphSize + (if (hasWind) 18.dp else 0.dp)
            val temps = body.hourly.map { it.temperatureK ?: it.temperatureC.toDouble() }
            val minV = temps.minOrNull() ?: 0.0
            val maxV = temps.maxOrNull() ?: 1.0
            val span = (maxV - minV).coerceAtLeast(0.0001)
            val bandTop = with(density) { 18.dp.toPx() }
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
                                return bandTop + bandHeight * (0.84f - t * 0.68f)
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
                    itemsIndexed(body.hourly) { index, point ->
                        HourlyColumn(
                            point = point,
                            unit = unit,
                            columnWidth = columnWidth,
                            rowHeight = rowHeight,
                            showDivider = index != 0,
                            showWind = hasWind,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyColumn(
    point: HourlyPoint,
    unit: TemperatureUnit,
    columnWidth: androidx.compose.ui.unit.Dp,
    rowHeight: androidx.compose.ui.unit.Dp,
    showDivider: Boolean,
    showWind: Boolean,
) {
    val colors = LocalXinghouColors.current
    val isNow = point.timeLabel == "现在"
    val hourText = TemperatureFormatter.formatHourly(point, unit)
    val timeSp = autoFitSp(point.timeLabel, columnWidth, XinghouTypeScale.Caption.fontSize.value, 7f)
    val hourSp = autoFitSp(hourText, columnWidth, XinghouTypeScale.NumericS.fontSize.value, 7f)
    Box(modifier = Modifier.width(columnWidth).height(rowHeight)) {
        if (showDivider) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(colors.divider),
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(modifier = Modifier.height(18.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = point.timeLabel,
                    color = if (isNow) colors.accentFunctional else colors.inkSecondary,
                    fontSize = timeSp.sp,
                    lineHeight = (timeSp * 1.25f).sp,
                    fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(ComponentTokens.Hourly.curveBandHeight))
            Box(modifier = Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = hourText,
                    color = colors.inkPrimary,
                    fontSize = hourSp.sp,
                    lineHeight = (hourSp * 1.25f).sp,
                    fontWeight = FontWeight.Light,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(6.dp))
            WeatherGlyph(kind = point.glyph, modifier = Modifier.size(ComponentTokens.Hourly.glyphSize))
            if (showWind) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = point.wind?.shortText().orEmpty(),
                    color = colors.inkSecondary,
                    fontSize = XinghouTypeScale.Micro.fontSize.value.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
