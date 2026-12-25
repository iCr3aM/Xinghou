package com.xinghou.feature.weather.sheet

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.rememberGlyphPhaseSource
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.domain.climate.calibratedProbability
import com.xinghou.core.domain.forecast.CurveColumnPoints
import com.xinghou.core.domain.forecast.DailyForecastRow
import com.xinghou.core.domain.forecast.FifteenDayColumnPolicy
import com.xinghou.core.domain.forecast.fifteenDayColumnPolicy
import com.xinghou.core.domain.forecast.fifteenDayRowsFor
import com.xinghou.core.domain.forecast.layoutCurveLabels
import com.xinghou.core.domain.forecast.stripNightPrefix
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 15 日预报（U10-A）：横向可滑日列 + 跨列共享高低温双曲线 + 今日整列胶囊 + 下方选中日常驻详情。
 */
@Composable
fun FifteenDaySheet(
    body: CelestialBody,
    unit: TemperatureUnit = TemperatureUnit.CELSIUS,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val rowsModel = remember(body.id, body.forecast15, body.yesterday) { fifteenDayRowsFor(body) }
    val rows = rowsModel.rows
    val todayIndex = rowsModel.todayIndex
    var selectedIndex by rememberSaveable(body.id) { mutableIntStateOf(todayIndex) }
    val safeSelected = selectedIndex.coerceIn(0, (rows.lastIndex).coerceAtLeast(0))
    val special = body.forecastKind != "NORMAL"
    val weatherPhase = rememberGlyphPhaseSource(
        MotionTokens.IconLoop.weatherPeriodMs,
        enabled = LocalMotionEnabled.current,
    )

    XinghouSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        heightFraction = 0.94f,
        fillHeight = false,
    ) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            XinghouSheetHeader(
                title = "15 日预报",
                onClose = dismiss,
                closeDescription = "关闭 15 日预报",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LayoutTokens.pageHorizontalPadding),
                contentAlignment = Alignment.CenterEnd,
            ) {
                XinghouText(
                    text = "最高温实线 / 最低温虚线",
                    role = AdaptiveTextTokens.Caption,
                    color = colors.inkSecondary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(8.dp))
            FifteenDayColumnStrip(
                rows = rows,
                todayIndex = todayIndex,
                selectedIndex = safeSelected,
                unit = unit,
                stateKey = body.id,
                phase = weatherPhase,
                onSelect = { selectedIndex = it },
            )
            Spacer(Modifier.height(16.dp))
            Hairline(
                color = colors.divider,
                modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding),
            )
            rows.getOrNull(safeSelected)?.let { row ->
                DailyForecastDetail(
                    row = row,
                    unit = unit,
                    special = special,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fifteen_day_detail")
                        .padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 12.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FifteenDayColumnStrip(
    rows: List<DailyForecastRow>,
    todayIndex: Int,
    selectedIndex: Int,
    unit: TemperatureUnit,
    stateKey: String,
    phase: () -> Float = { 0f },
    onSelect: (Int) -> Unit,
) {
    val colors = LocalXinghouColors.current
    val density = LocalDensity.current
    val textScale = (with(density) { AdaptiveTextTokens.RowLabel.base.lineHeight.toDp() }.value /
        AdaptiveTextTokens.RowLabel.base.lineHeight.value).coerceAtLeast(0.5f)
    val labelLine = with(density) { AdaptiveTextTokens.RowTitle.base.lineHeight.toDp() }
    val dateLine = with(density) { AdaptiveTextTokens.RowMeta.base.lineHeight.toDp() }
    val condLine = with(density) { AdaptiveTextTokens.Condition.base.lineHeight.toDp() }
    val metaLine = with(density) { AdaptiveTextTokens.Caption.base.lineHeight.toDp() }
    val valueLine = with(density) { AdaptiveTextTokens.RowValue.base.lineHeight.toDp() }
    val topBlockHeight = labelLine + dateLine + 28.dp + condLine * 2f + 12.dp
    val bottomBlockHeight = 18.dp + 2.dp + metaLine * 2f + 4.dp + metaLine * 2f + 12.dp
    val labelGapPx = with(density) { (valueLine + 4.dp).toPx() }
    val labelHalfPx = with(density) { (AdaptiveTextTokens.RowValue.base.lineHeight.toDp() / 2f).toPx() }
    val stageTopPx = with(density) { (12.dp + topBlockHeight).toPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = LayoutTokens.pageHorizontalPadding)) {
        val policy = remember(maxWidth, textScale) { fifteenDayColumnPolicy(maxWidth.value, textScale) }
        val listState = rememberSaveable(stateKey, saver = LazyListState.Saver) {
            LazyListState(firstVisibleItemIndex = (todayIndex - 1).coerceAtLeast(0))
        }
        val snapBehavior = rememberSnapFlingBehavior(lazyListState = listState)
        val curvePoints = remember(rows, policy.curveStageHeightDp, labelGapPx) {
            layoutCurveLabels(
                highValuesK = rows.map { it.highK ?: (it.highC + 273.15) },
                lowValuesK = rows.map { it.lowK ?: (it.lowC + 273.15) },
                stageHeightPx = with(density) { policy.curveStageHeightDp.dp.toPx() },
                labelGapPx = labelGapPx,
            )
        }
        val colPx = with(density) { policy.columnWidthDp.dp.toPx() }
        val stepPx = colPx + with(density) { policy.gapDp.dp.toPx() }
        val columnHeight = 12.dp + topBlockHeight + policy.curveStageHeightDp.dp + bottomBlockHeight + 12.dp
        val highLineColor = colors.accent
        val lowLineColor = colors.dataRangeCold

        LazyRow(
            state = listState,
            flingBehavior = snapBehavior,
            horizontalArrangement = Arrangement.spacedBy(policy.gapDp.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(columnHeight)
                .drawBehind {
                    if (curvePoints.size < 2) return@drawBehind
                    val baseX = -(listState.firstVisibleItemIndex * stepPx + listState.firstVisibleItemScrollOffset)
                    fun xAt(i: Int): Float = baseX + i * stepPx + colPx * 0.5f
                    fun highYAt(i: Int): Float = stageTopPx + curvePoints[i].lineHighY
                    fun lowYAt(i: Int): Float = stageTopPx + curvePoints[i].lineLowY
                    fun drawSeries(yAt: (Int) -> Float, color: Color, dashed: Boolean) {
                        val path = Path().apply {
                            moveTo(xAt(0), yAt(0))
                            for (i in 1 until curvePoints.size) {
                                val px = xAt(i - 1)
                                val py = yAt(i - 1)
                                val cx = xAt(i)
                                val cy = yAt(i)
                                cubicTo((px + cx) / 2f, py, (px + cx) / 2f, cy, cx, cy)
                            }
                        }
                        drawPath(
                            path = path,
                            color = color,
                            style = Stroke(
                                width = 1.6.dp.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null,
                            ),
                        )
                        for (i in 0 until curvePoints.size) {
                            drawCircle(color, radius = 2.2.dp.toPx(), center = Offset(xAt(i), yAt(i)))
                        }
                    }
                    drawSeries({ i -> highYAt(i) }, highLineColor, dashed = false)
                    drawSeries({ i -> lowYAt(i) }, lowLineColor, dashed = true)
                    val connectorThreshold = 4.dp.toPx()
                    val connectorWidth = 1.dp.toPx()
                    for (i in 0 until curvePoints.size) {
                        val p = curvePoints[i]
                        val x = xAt(i)
                        if (abs(p.highLabelY - p.lineHighY) > connectorThreshold) {
                            val edgeY = p.highLabelY + if (p.highLabelY < p.lineHighY) labelHalfPx else -labelHalfPx
                            drawLine(
                                color = highLineColor.copy(alpha = 0.5f),
                                start = Offset(x, stageTopPx + p.lineHighY),
                                end = Offset(x, stageTopPx + edgeY),
                                strokeWidth = connectorWidth,
                            )
                        }
                        if (abs(p.lowLabelY - p.lineLowY) > connectorThreshold) {
                            val edgeY = p.lowLabelY + if (p.lowLabelY > p.lineLowY) -labelHalfPx else labelHalfPx
                            drawLine(
                                color = lowLineColor.copy(alpha = 0.5f),
                                start = Offset(x, stageTopPx + p.lineLowY),
                                end = Offset(x, stageTopPx + edgeY),
                                strokeWidth = connectorWidth,
                            )
                        }
                    }
                }
                .semantics { contentDescription = "15 日预报横向日列，横向滑动查看" },
        ) {
            itemsIndexed(rows, key = { _, row -> row.key }, contentType = { _, _ -> "dayColumn" }) { index, row ->
                FifteenDayColumn(
                    row = row,
                    index = index,
                    isToday = index == todayIndex,
                    isSelected = index == selectedIndex,
                    unit = unit,
                    policy = policy,
                    points = curvePoints.getOrNull(index),
                    topBlockHeight = topBlockHeight,
                    bottomBlockHeight = bottomBlockHeight,
                    columnHeight = columnHeight,
                    labelHalfPx = labelHalfPx,
                    phase = phase,
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

@Composable
private fun FifteenDayColumn(
    row: DailyForecastRow,
    index: Int,
    isToday: Boolean,
    isSelected: Boolean,
    unit: TemperatureUnit,
    policy: FifteenDayColumnPolicy,
    points: CurveColumnPoints?,
    topBlockHeight: androidx.compose.ui.unit.Dp,
    bottomBlockHeight: androidx.compose.ui.unit.Dp,
    columnHeight: androidx.compose.ui.unit.Dp,
    labelHalfPx: Float,
    phase: () -> Float = { 0f },
    onClick: () -> Unit,
) {
    val colors = LocalXinghouColors.current
    val alpha = if (row.isYesterday) 0.60f else 1f
    val innerWidth = (policy.columnWidthDp.dp - 24.dp).coerceAtLeast(48.dp)
    val highText = TemperatureFormatter.formatDayHigh(row.highK, row.highC, unit)
    val lowText = TemperatureFormatter.formatDayLow(row.lowK, row.lowC, unit)
    val nightText = stripNightPrefix(row.condition, row.nightCondition)
    val hasNight = nightText.isNotBlank() || row.nightGlyph != row.glyph
    val windText = row.wind?.shortText().orEmpty()

    Box(
        modifier = Modifier
            .width(policy.columnWidthDp.dp)
            .height(columnHeight)
            .then(
                if (isToday) {
                    Modifier
                        .testTag("today_fifteen_capsule")
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.accent.copy(alpha = 0.10f))
                        .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                } else {
                    Modifier.testTag("fifteen_day_col_$index")
                },
            )
            .xinghouClickable(
                onClick = onClick,
                pressedScale = 0.98f,
                contentDescription = "${row.label} ${row.dateText} ${row.condition} ${highText} 到 ${lowText}，点击查看详情",
            )
            .semantics { selected = isSelected },
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (isToday) Modifier.testTag("today_fifteen_content") else Modifier),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().height(topBlockHeight),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    XinghouText(
                        text = row.label,
                        role = AdaptiveTextTokens.RowTitle,
                        color = if (isToday) colors.inkPrimary else colors.inkSecondary.copy(alpha = alpha),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        maxWidth = innerWidth,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    XinghouText(
                        text = row.dateText,
                        role = AdaptiveTextTokens.RowMeta,
                        color = colors.inkSecondary.copy(alpha = alpha),
                        textAlign = TextAlign.Center,
                        maxWidth = innerWidth,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                    WeatherGlyph(kind = row.glyph, modifier = Modifier.size(28.dp), phase = phase)
                    Spacer(Modifier.height(4.dp))
                    XinghouText(
                        text = row.condition,
                        role = AdaptiveTextTokens.Condition,
                        color = colors.inkSecondary.copy(alpha = alpha),
                        textAlign = TextAlign.Center,
                        maxWidth = innerWidth,
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(modifier = Modifier.fillMaxWidth().height(policy.curveStageHeightDp.dp)) {
                    if (points != null) {
                        XinghouText(
                            text = highText,
                            role = AdaptiveTextTokens.RowValue,
                            color = colors.accent,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxWidth = innerWidth,
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .offset {
                                    IntOffset(0, (points.highLabelY - labelHalfPx).roundToInt())
                                },
                        )
                        XinghouText(
                            text = lowText,
                            role = AdaptiveTextTokens.RowValue,
                            color = colors.dataRangeCold,
                            textAlign = TextAlign.Center,
                            maxWidth = innerWidth,
                            maxLines = 1,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .offset {
                                    IntOffset(0, (points.lowLabelY - labelHalfPx).roundToInt())
                                },
                        )
                    }
                }
                Column(
                    modifier = Modifier.fillMaxWidth().height(bottomBlockHeight),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (hasNight) {
                        WeatherGlyph(kind = row.nightGlyph, modifier = Modifier.size(18.dp), phase = phase)
                        if (nightText.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            XinghouText(
                                text = nightText,
                                role = AdaptiveTextTokens.Caption,
                                color = colors.inkSecondary.copy(alpha = alpha),
                                textAlign = TextAlign.Center,
                                maxWidth = innerWidth,
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    if (windText.isNotBlank()) {
                        XinghouText(
                            text = windText,
                            role = AdaptiveTextTokens.Caption,
                            color = colors.inkSecondary.copy(alpha = alpha),
                            textAlign = TextAlign.Center,
                            maxWidth = innerWidth,
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (isSelected && !isToday) {
                        Box(
                            modifier = Modifier
                                .width(24.dp)
                                .height(3.dp)
                                .clip(ShapeTokens.Full)
                                .background(colors.accentFunctional),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyForecastDetail(
    row: DailyForecastRow,
    unit: TemperatureUnit,
    special: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val highText = TemperatureFormatter.formatDayHigh(row.highK, row.highC, unit)
    val lowText = TemperatureFormatter.formatDayLow(row.lowK, row.lowC, unit)
    val nightText = stripNightPrefix(row.condition, row.nightCondition)
    val prob = calibratedProbability(row.probability, row.probabilityCalibrated)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(LayoutTokens.rowGap)) {
        XinghouText(
            text = if (row.dateText.isNotBlank()) "${row.label} / ${row.dateText}" else row.label,
            role = AdaptiveTextTokens.ItemTitle,
            color = colors.inkPrimary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
        )
        XinghouText(
            text = "最高 $highText / 最低 $lowText",
            role = AdaptiveTextTokens.Condition,
            color = colors.inkPrimary,
            maxLines = 2,
        )
        XinghouText(
            text = if (nightText.isNotBlank()) "${row.condition}，夜间 ${nightText}" else row.condition,
            role = AdaptiveTextTokens.Condition,
            color = colors.inkSecondary,
            maxLines = 3,
        )
        row.wind?.let { wind ->
            XinghouText(
                text = wind.displayText(),
                role = AdaptiveTextTokens.Caption,
                color = colors.inkSecondary,
                maxLines = 2,
            )
        }
        if (prob != null) {
            XinghouText(
                text = if (special) "24 小时活动概率 $prob%" else "概率 $prob%",
                role = AdaptiveTextTokens.Caption,
                color = colors.inkSecondary,
                maxLines = 1,
            )
        } else if (special) {
            XinghouText(
                text = "活动监测中",
                role = AdaptiveTextTokens.Caption,
                color = colors.inkSecondary,
                maxLines = 1,
            )
        }
    }
}
