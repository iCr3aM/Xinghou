package com.xinghou.feature.weather.sheet

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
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
import com.xinghou.core.domain.climate.calibratedProbability
import com.xinghou.core.domain.forecast.CurveColumnPoints
import com.xinghou.core.domain.forecast.DailyForecastRow
import com.xinghou.core.domain.forecast.FifteenDayColumnPolicy
import com.xinghou.core.domain.forecast.extrapolateSeriesEdgeY
import com.xinghou.core.domain.forecast.fifteenDayColumnPolicy
import com.xinghou.core.domain.forecast.fifteenDayRowsFor
import com.xinghou.core.domain.forecast.layoutCurveLabels
import com.xinghou.core.domain.forecast.stripNightPrefix
import com.xinghou.core.domain.forecast.visibleDayColumnRange
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.feature.weather.ForecastStrip
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 15 日预报（U10-A）：横向可滑日列 + 跨列共享高低温双曲线 + 今日整列胶囊；
 * 列内已含日期、天气、高低温、夜间与风速，不另设重复的选中详情区。
 */
@Composable
fun FifteenDaySheet(
    body: CelestialBody,
    unit: TemperatureUnit = TemperatureUnit.CELSIUS,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowsModel = remember(body.id, body.forecast15, body.yesterday) { fifteenDayRowsFor(body) }
    val rows = rowsModel.rows
    val todayIndex = rowsModel.todayIndex
    val listState = rememberSaveable(body.id, saver = LazyListState.Saver) {
        LazyListState(firstVisibleItemIndex = (todayIndex - 1).coerceAtLeast(0))
    }
    val awayFromToday by remember(listState, todayIndex) {
        derivedStateOf { listState.firstVisibleItemIndex > todayIndex }
    }
    val motion = LocalMotionEnabled.current
    val scope = rememberCoroutineScope()
    val special = body.forecastKind != "NORMAL"
    val weatherPhase = rememberGlyphPhaseSource(
        MotionTokens.IconLoop.weatherPeriodMs,
        enabled = LocalMotionEnabled.current,
        hold = { listState.isScrollInProgress },
    )

    XinghouSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        heightFraction = 0.94f,
        fillHeight = false,
    ) { dismiss ->
        XinghouSheetHeader(
            title = "15 日预报",
            onClose = dismiss,
            closeDescription = "关闭 15 日预报",
            action = {
                if (awayFromToday) {
                    XinghouText(
                        text = "回今天", role = AdaptiveTextTokens.RowLabel,
                        color = LocalXinghouColors.current.accent,
                        modifier = Modifier.xinghouClickable(onClick = {
                            scope.launch {
                                if (motion) listState.animateScrollToItem(0) else listState.scrollToItem(0)
                            }
                        }, contentDescription = "回到今天").height(48.dp).wrapContentHeight().padding(horizontal = 12.dp),
                    )
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(8.dp))
            FifteenDayColumnStrip(
                rows = rows,
                todayIndex = todayIndex,
                unit = unit,
                special = special,
                listState = listState,
                phase = weatherPhase,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

private val NightGlyphSlot = 18.dp

private fun rowHasNight(row: DailyForecastRow): Boolean =
    stripNightPrefix(row.condition, row.nightCondition).isNotBlank() || row.nightGlyph != row.glyph

private fun rowProbabilityText(row: DailyForecastRow, special: Boolean): String? {
    val prob = calibratedProbability(row.probability, row.probabilityCalibrated) ?: return null
    return if (special) "24 小时活动概率 $prob%" else "概率 $prob%"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FifteenDayColumnStrip(
    rows: List<DailyForecastRow>,
    todayIndex: Int,
    unit: TemperatureUnit,
    special: Boolean,
    listState: LazyListState,
    phase: () -> Float = { 0f },
) {
    val colors = LocalXinghouColors.current
    val density = LocalDensity.current
    val shortScreen = LocalConfiguration.current.screenHeightDp < 420
    val textScale = (with(density) { AdaptiveTextTokens.RowLabel.base.lineHeight.toDp() }.value /
        AdaptiveTextTokens.RowLabel.base.lineHeight.value).coerceAtLeast(0.5f)
    val labelLine = with(density) { AdaptiveTextTokens.RowTitle.base.lineHeight.toDp() }
    val dateLine = with(density) { AdaptiveTextTokens.RowMeta.base.lineHeight.toDp() }
    val condLine = with(density) { AdaptiveTextTokens.Condition.base.lineHeight.toDp() }
    val metaLine = with(density) { AdaptiveTextTokens.Caption.base.lineHeight.toDp() }
    val valueLine = with(density) { AdaptiveTextTokens.RowValue.base.lineHeight.toDp() }
    val compact = shortScreen && textScale < 1.3f
    val conditionLines = if (compact) 1 else 2
    val captionLines = if (compact) 1 else 2
    val glyphSize = if (compact) 20.dp else 28.dp
    val topSpacer = if (compact) 2.dp else 4.dp
    val topBlockHeight = labelLine + dateLine + glyphSize + topSpacer * 2f + condLine * conditionLines +
        if (compact) 8.dp else 12.dp
    // 底部固定槽位：任一列存在夜间图标/夜间文案/风速/概率时，所有列统一预留等高槽位，保证风速基线一致。
    val hasAnyNightGlyph = rows.any { rowHasNight(it) }
    val hasAnyNightText = rows.any { stripNightPrefix(it.condition, it.nightCondition).isNotBlank() }
    val hasAnyWind = rows.any { it.wind?.shortText().orEmpty().isNotBlank() }
    val hasAnyProbability = rows.any { rowProbabilityText(it, special) != null }
    val nightGlyphSlot = if (hasAnyNightGlyph) (if (compact) 14.dp else NightGlyphSlot) else 0.dp
    val nightTextSlot = if (hasAnyNightText) 2.dp + metaLine * captionLines else 0.dp
    val windSlot = if (hasAnyWind) 4.dp + metaLine * captionLines else 0.dp
    val probabilitySlot = if (hasAnyProbability) 2.dp + metaLine else 0.dp
    val bottomBlockHeight = nightGlyphSlot + nightTextSlot + windSlot + probabilitySlot +
        if (compact) 8.dp else 12.dp
    val labelGapPx = with(density) { (valueLine + 4.dp).toPx() }
    val labelHalfPx = with(density) { (AdaptiveTextTokens.RowValue.base.lineHeight.toDp() / 2f).toPx() }
    val stageTopPx = with(density) { (12.dp + topBlockHeight).toPx() }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = LayoutTokens.pageHorizontalPadding)) {
        val policy = remember(maxWidth, textScale, shortScreen) { fifteenDayColumnPolicy(maxWidth.value, textScale, shortScreen) }
        val curvePoints = remember(rows, policy.curveStageHeightDp, labelGapPx) {
            layoutCurveLabels(
                highValuesK = rows.map { it.highK ?: (it.highC + 273.15) },
                lowValuesK = rows.map { it.lowK ?: (it.lowC + 273.15) },
                stageHeightPx = with(density) { policy.curveStageHeightDp.dp.toPx() },
                labelGapPx = labelGapPx,
            )
        }
        val colPx = with(density) { policy.columnWidthDp.dp.roundToPx().toFloat() }
        val gapPx = with(density) { policy.gapDp.dp.roundToPx().toFloat() }
        val stepPx = colPx + gapPx
        val columnHeight = 12.dp + topBlockHeight + policy.curveStageHeightDp.dp + bottomBlockHeight + 12.dp
        val highLineColor = colors.accent
        val lowLineColor = colors.dataRangeCold

        ForecastStrip(listState, rows.size, colPx, gapPx) { snapBehavior ->
            LazyRow(
                state = listState,
                flingBehavior = snapBehavior,
                horizontalArrangement = Arrangement.spacedBy(policy.gapDp.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(columnHeight)
                    .clipToBounds()
                    .drawWithCache {
                        if (curvePoints.size < 2) return@drawWithCache onDrawBehind { }
                        // 两条曲线都从真实内容起点起笔。滚动时只平移，不随首个可见列重新设定虚线相位。
                        val last = curvePoints.lastIndex
                        val contentWidth = curvePoints.size * stepPx - gapPx
                        fun xAt(i: Int) = i * stepPx + colPx * 0.5f
                        fun series(yAt: (Int) -> Float) = Path().apply {
                            val firstY = extrapolateSeriesEdgeY(
                                previousY = yAt(1), edgeY = yAt(0), previousX = xAt(1), edgeX = xAt(0), targetX = 0f,
                            )
                            moveTo(0f, firstY)
                            lineTo(xAt(0), yAt(0))
                            for (i in 1..last) {
                                val mid = (xAt(i - 1) + xAt(i)) * 0.5f
                                cubicTo(mid, yAt(i - 1), mid, yAt(i), xAt(i), yAt(i))
                            }
                            val lastY = extrapolateSeriesEdgeY(
                                previousY = yAt(last - 1), edgeY = yAt(last), previousX = xAt(last - 1),
                                edgeX = xAt(last), targetX = contentWidth,
                            )
                            lineTo(contentWidth, lastY)
                        }
                        val high = series { stageTopPx + curvePoints[it].lineHighY }
                        val low = series { stageTopPx + curvePoints[it].lineLowY }
                        val solid = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                        val dashed = Stroke(
                            width = solid.width, cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                        )
                        val bandBottom = stageTopPx + policy.curveStageHeightDp.dp.toPx()
                        val connectorThreshold = 4.dp.toPx()
                        val connectorWidth = 1.dp.toPx()
                        val radius = 2.2.dp.toPx()
                        onDrawBehind {
                            val scrollPx = listState.firstVisibleItemIndex * stepPx + listState.firstVisibleItemScrollOffset
                            clipRect(top = stageTopPx, bottom = bandBottom) {
                                translate(left = -scrollPx) {
                                    drawPath(high, highLineColor, style = solid)
                                    drawPath(low, lowLineColor, style = dashed)
                                }
                            }
                            // 将半径也计入裁剪，圆点从左右边沿逐渐移入。
                            val visible = visibleDayColumnRange(
                                count = curvePoints.size, stepPx = stepPx, colPx = colPx,
                                scrollPx = scrollPx - radius, viewportWidthPx = size.width + 2 * radius,
                            )
                            for (i in visible.first..visible.last) {
                                val p = curvePoints[i]
                                val x = xAt(i) - scrollPx
                                drawCircle(highLineColor, radius, Offset(x, stageTopPx + p.lineHighY))
                                drawCircle(lowLineColor, radius, Offset(x, stageTopPx + p.lineLowY))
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
                    }
                    .semantics { contentDescription = "15 日预报横向日列，横向滑动查看" },
            ) {
                itemsIndexed(rows, key = { _, row -> row.key }, contentType = { _, _ -> "dayColumn" }) { index, row ->
                    FifteenDayColumn(
                        row = row,
                        index = index,
                        isToday = index == todayIndex,
                        unit = unit,
                        special = special,
                        policy = policy,
                        points = curvePoints.getOrNull(index),
                        topBlockHeight = topBlockHeight,
                        bottomBlockHeight = bottomBlockHeight,
                        columnHeight = columnHeight,
                        labelHalfPx = labelHalfPx,
                        hasAnyNightGlyph = hasAnyNightGlyph,
                        hasAnyNightText = hasAnyNightText,
                        hasAnyWind = hasAnyWind,
                        hasAnyProbability = hasAnyProbability,
                        captionLine = metaLine,
                        conditionLines = conditionLines,
                        captionLines = captionLines,
                        glyphSize = glyphSize,
                        topSpacer = topSpacer,
                        nightGlyphSize = nightGlyphSlot,
                        phase = phase,
                    )
                }
            }
        }
    }
}

@Composable
private fun FifteenDayColumn(
    row: DailyForecastRow,
    index: Int,
    isToday: Boolean,
    unit: TemperatureUnit,
    special: Boolean,
    policy: FifteenDayColumnPolicy,
    points: CurveColumnPoints?,
    topBlockHeight: Dp,
    bottomBlockHeight: Dp,
    columnHeight: Dp,
    labelHalfPx: Float,
    hasAnyNightGlyph: Boolean,
    hasAnyNightText: Boolean,
    hasAnyWind: Boolean,
    hasAnyProbability: Boolean,
    captionLine: Dp,
    conditionLines: Int = 2,
    captionLines: Int = 2,
    glyphSize: Dp = 28.dp,
    topSpacer: Dp = 4.dp,
    nightGlyphSize: Dp = NightGlyphSlot,
    phase: () -> Float = { 0f },
) {
    val colors = LocalXinghouColors.current
    val alpha = if (row.isYesterday) 0.60f else 1f
    val innerWidth = (policy.columnWidthDp.dp - 24.dp).coerceAtLeast(48.dp)
    val highText = TemperatureFormatter.formatDayHigh(row.highK, row.highC, unit)
    val lowText = TemperatureFormatter.formatDayLow(row.lowK, row.lowC, unit)
    val nightText = stripNightPrefix(row.condition, row.nightCondition)
    val hasNight = rowHasNight(row)
    val windText = row.wind?.shortText().orEmpty()
    val probabilityText = rowProbabilityText(row, special)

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
            .semantics(mergeDescendants = true) { },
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
                    Spacer(Modifier.height(topSpacer))
                    XinghouText(
                        text = row.dateText,
                        role = AdaptiveTextTokens.RowMeta,
                        color = colors.inkSecondary.copy(alpha = alpha),
                        textAlign = TextAlign.Center,
                        maxWidth = innerWidth,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(topSpacer))
                    WeatherGlyph(kind = row.glyph, modifier = Modifier.size(glyphSize), phase = phase)
                    Spacer(Modifier.height(topSpacer))
                    XinghouText(
                        text = row.condition,
                        role = AdaptiveTextTokens.Condition,
                        color = colors.inkSecondary.copy(alpha = alpha),
                        textAlign = TextAlign.Center,
                        maxWidth = innerWidth,
                        maxLines = conditionLines,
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
                    if (hasAnyNightGlyph) {
                        if (hasNight) {
                            WeatherGlyph(kind = row.nightGlyph, modifier = Modifier.size(nightGlyphSize), phase = phase)
                        } else {
                            Spacer(Modifier.height(nightGlyphSize))
                        }
                    }
                    if (hasAnyNightText) {
                        Spacer(Modifier.height(2.dp))
                        if (nightText.isNotBlank()) {
                            XinghouText(
                                text = nightText,
                                role = AdaptiveTextTokens.Caption,
                                color = colors.inkSecondary.copy(alpha = alpha),
                                textAlign = TextAlign.Center,
                                maxWidth = innerWidth,
                                maxLines = captionLines,
                                minLines = captionLines,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Spacer(Modifier.height(captionLine * captionLines))
                        }
                    }
                    if (hasAnyWind) {
                        Spacer(Modifier.height(4.dp))
                        if (windText.isNotBlank()) {
                            XinghouText(
                                text = windText,
                                role = AdaptiveTextTokens.Caption,
                                color = colors.inkSecondary.copy(alpha = alpha),
                                textAlign = TextAlign.Center,
                                maxWidth = innerWidth,
                                maxLines = captionLines,
                                minLines = captionLines,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Spacer(Modifier.height(captionLine * captionLines))
                        }
                    }
                    if (hasAnyProbability) {
                        Spacer(Modifier.height(2.dp))
                        if (probabilityText != null) {
                            XinghouText(
                                text = probabilityText,
                                role = AdaptiveTextTokens.Caption,
                                color = colors.inkSecondary.copy(alpha = alpha),
                                textAlign = TextAlign.Center,
                                maxWidth = innerWidth,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Spacer(Modifier.height(captionLine))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
