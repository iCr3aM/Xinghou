package com.xinghou.feature.weather.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.rememberGlyphPhaseSource
import com.xinghou.core.designsystem.component.rememberHorizontalOverscrollConnection
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit

/** 24 小时逐时：无卡片容器、无竖分隔线，只保留时间、温度曲线、天气图标与风场。 */
private val HourlyColumnTopPadding = 2.dp
private val HourlyColumnBottomPadding = 8.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HourlySection(
    body: CelestialBody,
    unit: TemperatureUnit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val listState = rememberSaveable(body.id, saver = LazyListState.Saver) { LazyListState() }
    val overscrollConnection = rememberHorizontalOverscrollConnection()
    val hasWind = body.hourly.any { it.wind != null }
    val weatherPhase = rememberGlyphPhaseSource(
        MotionTokens.IconLoop.weatherPeriodMs,
        enabled = LocalMotionEnabled.current,
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val gap = 8.dp
        val minCol = ComponentTokens.Hourly.minColumnWidth
        val visibleColumns = (((maxWidth + gap) / (minCol + gap)).toInt()).coerceIn(4, 7)
        val columnWidth = (maxWidth - gap * (visibleColumns - 1)) / visibleColumns
        val density = LocalDensity.current
        val colPx = with(density) { columnWidth.toPx() }
        val gapPx = with(density) { gap.toPx() }
        // 行高由角色文本行高换算（toDp 已包含系统字号缩放），不做 dp 与系统字号的布局乘法
        val timeRowHeight = with(density) { AdaptiveTextTokens.RowLabel.base.lineHeight.toDp() } + 2.dp
        val tempRowHeight = with(density) { AdaptiveTextTokens.RowValue.base.lineHeight.toDp() } + 8.dp
        val spacerHeight = 8.dp
        val glyphSize = 24.dp
        val windRowHeight = if (hasWind) {
            with(density) { AdaptiveTextTokens.RowMeta.base.lineHeight.toDp() } + 4.dp
        } else {
            0.dp
        }
        val rowHeight = timeRowHeight + ComponentTokens.Hourly.curveBandHeight + tempRowHeight +
            spacerHeight + glyphSize + windRowHeight + HourlyColumnTopPadding + HourlyColumnBottomPadding
        val temps = body.hourly.map { it.temperatureK ?: (it.temperatureC + 273.15) }
        val minV = temps.minOrNull() ?: 0.0
        val maxV = temps.maxOrNull() ?: 1.0
        val span = (maxV - minV).coerceAtLeast(0.0001)
        val bandTop = with(density) { (timeRowHeight + 2.dp).toPx() }
        val bandHeight = with(density) { ComponentTokens.Hourly.curveBandHeight.toPx() }
        val snapBehavior = remember(listState, temps.size, colPx, gapPx) {
            val baseProvider = SnapLayoutInfoProvider(listState, SnapPosition.Start)
            val clampedProvider = object : SnapLayoutInfoProvider {
                override fun calculateSnapOffset(velocity: Float): Float {
                    val raw = baseProvider.calculateSnapOffset(velocity)
                    val viewport = listState.layoutInfo.viewportSize.width
                    val total = temps.size * colPx + (temps.size - 1).coerceAtLeast(0) * gapPx
                    val maxScroll = (total - viewport).coerceAtLeast(0f)
                    val current = listState.firstVisibleItemIndex * (colPx + gapPx) + listState.firstVisibleItemScrollOffset
                    val target = (current + raw).coerceIn(0f, maxScroll)
                    return target - current
                }

                override fun calculateApproachOffset(velocity: Float, decayOffset: Float): Float =
                    baseProvider.calculateApproachOffset(velocity, decayOffset)
            }
            snapFlingBehavior(
                snapLayoutInfoProvider = clampedProvider,
                decayAnimationSpec = exponentialDecay<Float>(),
                snapAnimationSpec = spring<Float>(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }

        LazyRow(
            state = listState,
            flingBehavior = snapBehavior,
            horizontalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .nestedScroll(overscrollConnection)
                .drawBehind {
                    if (temps.isEmpty()) return@drawBehind
                    val scrollIndex = listState.firstVisibleItemIndex
                    val scrollOffset = listState.firstVisibleItemScrollOffset
                    val step = colPx + gapPx
                    val scrollPx = scrollIndex * step + scrollOffset
                    val contentWidth = temps.size * colPx + (temps.size - 1).coerceAtLeast(0) * gapPx
                    fun xAt(i: Int) = i * step + colPx * 0.5f
                    fun yAt(v: Double): Float {
                        val t = ((v - minV) / span).toFloat()
                        return bandTop + bandHeight * (0.82f - t * 0.64f)
                    }
                    val lastIndex = temps.lastIndex
                    val firstX = xAt(0)
                    val firstY = yAt(temps[0])
                    val lastX = xAt(lastIndex)
                    val lastY = yAt(temps[lastIndex])
                    // 仅在真实内容边界（x=0 与 x=contentWidth）按相邻线段斜率延伸；滚动后内容边界在视口外自然裁剪，不再出现视口边缘漂浮段。
                    val leftY = if (temps.size >= 2) {
                        val leftSlope = (yAt(temps[1]) - firstY) / (xAt(1) - firstX)
                        (firstY - leftSlope * firstX).coerceIn(bandTop, bandTop + bandHeight)
                    } else firstY
                    val rightY = if (temps.size >= 2) {
                        val rightSlope = (lastY - yAt(temps[lastIndex - 1])) / (lastX - xAt(lastIndex - 1))
                        (lastY + rightSlope * (contentWidth - lastX)).coerceIn(bandTop, bandTop + bandHeight)
                    } else lastY
                    val path = Path().apply {
                        moveTo(0f, leftY)
                        cubicTo(firstX * 0.5f, leftY, firstX * 0.5f, firstY, firstX, firstY)
                        for (i in 1..lastIndex) {
                            val px = xAt(i - 1)
                            val py = yAt(temps[i - 1])
                            val cx = xAt(i)
                            val cy = yAt(temps[i])
                            cubicTo((px + cx) / 2f, py, (px + cx) / 2f, cy, cx, cy)
                        }
                        val edgeMidX = (lastX + contentWidth) / 2f
                        cubicTo(edgeMidX, lastY, edgeMidX, rightY, contentWidth, rightY)
                    }
                    clipRect(left = 0f, top = 0f, right = size.width, bottom = size.height) {
                        translate(left = -scrollPx) {
                            drawPath(path, colors.accent.copy(alpha = 0.78f), style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
                            temps.forEachIndexed { i, v ->
                                drawCircle(colors.dataRangeHot.copy(alpha = 0.9f), radius = 2.dp.toPx(), center = Offset(xAt(i), yAt(v)))
                            }
                        }
                    }
                }
                .semantics { contentDescription = "24 小时逐时天气，横向滑动查看" },
        ) {
            itemsIndexed(body.hourly) { _, point ->
                HourlyColumn(
                    point = point,
                    unit = unit,
                    columnWidth = columnWidth,
                    rowHeight = rowHeight,
                    timeRowHeight = timeRowHeight,
                    tempRowHeight = tempRowHeight,
                    spacerHeight = spacerHeight,
                    glyphSize = glyphSize,
                    windRowHeight = windRowHeight,
                    showWind = hasWind,
                    phase = weatherPhase,
                )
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
    timeRowHeight: Dp,
    tempRowHeight: Dp,
    spacerHeight: Dp,
    glyphSize: Dp,
    windRowHeight: Dp,
    showWind: Boolean,
    phase: () -> Float = { 0f },
) {
    val colors = LocalXinghouColors.current
    val isNow = point.timeLabel == "现在"
    val hourText = TemperatureFormatter.formatHourly(point, unit)
    Column(
        modifier = Modifier.width(columnWidth).height(rowHeight).padding(top = HourlyColumnTopPadding, bottom = HourlyColumnBottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.height(timeRowHeight), contentAlignment = Alignment.Center) {
            XinghouText(
                text = point.timeLabel,
                role = AdaptiveTextTokens.RowLabel,
                color = if (isNow) colors.accentFunctional else colors.inkSecondary,
                fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxWidth = columnWidth * 0.94f,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(ComponentTokens.Hourly.curveBandHeight))
        Box(modifier = Modifier.height(tempRowHeight), contentAlignment = Alignment.Center) {
            XinghouText(
                text = hourText,
                role = AdaptiveTextTokens.RowValue,
                color = colors.inkPrimary,
                fontWeight = FontWeight.Light,
                textAlign = TextAlign.Center,
                maxWidth = columnWidth * 0.94f,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(spacerHeight))
        WeatherGlyph(kind = point.glyph, modifier = Modifier.size(glyphSize), phase = phase)
        if (showWind) {
            Spacer(Modifier.height(2.dp))
            Box(modifier = Modifier.height((windRowHeight - 2.dp).coerceAtLeast(12.dp)), contentAlignment = Alignment.Center) {
                XinghouText(
                    text = point.wind?.shortText().orEmpty(),
                    role = AdaptiveTextTokens.RowMeta,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                    maxWidth = columnWidth * 0.80f,
                    maxLines = 1,
                )
            }
        }
    }
}
