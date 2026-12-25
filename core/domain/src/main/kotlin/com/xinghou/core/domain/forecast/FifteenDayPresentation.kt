package com.xinghou.core.domain.forecast

import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DayActual
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.WeatherGlyphKind
import com.xinghou.core.model.WindInfo
import kotlin.math.max
import kotlin.math.min

/** 15 日横向日列的行模型：昨日 + 15 日统一为同一结构，概率保留校准标记由展示层过滤。 */
data class DailyForecastRow(
    val key: String,
    val label: String,
    val dateText: String,
    val glyph: WeatherGlyphKind,
    val condition: String,
    val nightGlyph: WeatherGlyphKind,
    val nightCondition: String,
    val lowC: Int,
    val highC: Int,
    val lowK: Double?,
    val highK: Double?,
    val wind: WindInfo?,
    val probability: Int?,
    val probabilityCalibrated: Boolean,
    val isYesterday: Boolean = false,
)

data class FifteenDayRows(val rows: List<DailyForecastRow>, val todayIndex: Int)

/** 构建昨日 + 15 日共 16 行；无昨日数据时隐藏昨日，今天索引随之调整为 0。 */
fun fifteenDayRowsFor(body: CelestialBody): FifteenDayRows {
    val todayIndex = if (body.yesterday != null) 1 else 0
    val rows = buildList {
        body.yesterday?.let { add(it.toRow()) }
        val forecastTodayIndex = if (body.yesterday != null) todayIndex - 1 else 0
        body.forecast15.forEachIndexed { index, day ->
            add(day.toRow(index == forecastTodayIndex, index))
        }
    }
    return FifteenDayRows(rows, todayIndex)
}

/** 夜间描述若以白天现象开头（如「晴 低温」），去掉与白天重复的前缀，只保留差异信息。 */
fun stripNightPrefix(dayCondition: String, nightCondition: String): String {
    if (nightCondition == dayCondition) return ""
    if (dayCondition.isNotBlank() && nightCondition.startsWith(dayCondition)) {
        return nightCondition.removePrefix(dayCondition).trim()
    }
    return nightCondition
}

private fun DayActual.toRow(): DailyForecastRow = DailyForecastRow(
    key = "yesterday-$dateText",
    label = "昨天",
    dateText = dateText,
    glyph = glyph,
    condition = condition,
    nightGlyph = nightGlyph,
    nightCondition = nightCondition,
    lowC = lowC,
    highC = highC,
    lowK = lowK,
    highK = highK,
    wind = wind,
    probability = null,
    probabilityCalibrated = false,
    isYesterday = true,
)

private fun ForecastDay.toRow(isToday: Boolean, index: Int): DailyForecastRow = DailyForecastRow(
    key = "day-$index-$label-$dateText",
    label = label,
    dateText = dateText,
    glyph = glyph,
    condition = condition,
    nightGlyph = nightGlyph,
    nightCondition = nightCondition,
    lowC = lowC,
    highC = highC,
    lowK = lowK,
    highK = highK,
    wind = wind ?: WindInfo.parse(windText),
    probability = probability,
    probabilityCalibrated = probabilityCalibrated,
    isYesterday = false,
)

data class FifteenDayColumnPolicy(
    val columnWidthDp: Float,
    val gapDp: Float,
    val innerPaddingDp: Float,
    val curveStageHeightDp: Float,
    val targetVisibleColumns: Float,
)

/** 15 日横向日列尺寸策略：按可用宽度与系统字号离散断点给出列宽、间距与曲线舞台高度。 */
fun fifteenDayColumnPolicy(maxWidthDp: Float, textScale: Float): FifteenDayColumnPolicy {
    val targetVisible = when {
        textScale >= 1.5f -> 2.7f
        maxWidthDp < 340f -> 3.2f
        maxWidthDp < 480f -> 4.2f
        else -> 5.2f
    }
    val minColumn = if (textScale >= 1.5f) 104f else 72f
    val gap = 8f
    val columnWidth = max(minColumn, maxWidthDp / targetVisible - gap)
    val curveStage = when {
        textScale >= 1.8f -> 168f
        textScale >= 1.35f -> 152f
        else -> 124f
    }
    return FifteenDayColumnPolicy(
        columnWidthDp = columnWidth,
        gapDp = gap,
        innerPaddingDp = 12f,
        curveStageHeightDp = curveStage,
        targetVisibleColumns = targetVisible,
    )
}

data class CurveColumnPoints(
    val highLabelY: Float,
    val lowLabelY: Float,
    val lineHighY: Float,
    val lineLowY: Float,
)

/**
 * 曲线与标签布局：曲线点按全局高低温映射到舞台 [14%, 86%]；
 * 标签初始贴合曲线点，再按 labelGapPx 对称推开并夹紧在舞台内，迭代至多 16 轮消除叠字。
 */
fun layoutCurveLabels(
    highValuesK: List<Double>,
    lowValuesK: List<Double>,
    stageHeightPx: Float,
    labelGapPx: Float,
): List<CurveColumnPoints> {
    val count = min(highValuesK.size, lowValuesK.size)
    if (count == 0 || stageHeightPx <= 0f) return emptyList()
    val all = highValuesK.take(count) + lowValuesK.take(count)
    val minV = all.minOrNull() ?: 0.0
    val maxV = all.maxOrNull() ?: 1.0
    val span = maxV - minV
    val topPad = stageHeightPx * 0.14f
    val bottomPad = stageHeightPx * 0.14f
    val usable = (stageHeightPx - topPad - bottomPad).coerceAtLeast(0f)
    fun lineY(value: Double): Float =
        if (span < 1e-9) topPad + usable * 0.5f
        else topPad + ((maxV - value) / span).toFloat() * usable

    val lineHigh = highValuesK.take(count).map { lineY(it) }
    val lineLow = lowValuesK.take(count).map { lineY(it) }
    val highLabel = lineHigh.toMutableList()
    val lowLabel = lineLow.toMutableList()
    val margin = (labelGapPx / 2f).coerceAtMost(stageHeightPx / 2f)
    val minY = margin
    val maxY = stageHeightPx - margin
    if (maxY > minY) {
        for (round in 0 until 16) {
            var changed = false
            for (i in 0 until count) {
                var hi = highLabel[i].coerceIn(minY, maxY)
                var lo = lowLabel[i].coerceIn(minY, maxY)
                if (lo - hi < labelGapPx) {
                    val need = (labelGapPx - (lo - hi)) / 2f
                    hi -= need
                    lo += need
                    if (hi < minY) {
                        hi = minY
                        lo = (hi + labelGapPx).coerceAtMost(maxY)
                    }
                    if (lo > maxY) {
                        lo = maxY
                        hi = (lo - labelGapPx).coerceAtLeast(minY)
                    }
                    changed = true
                }
                highLabel[i] = hi
                lowLabel[i] = lo
            }
            if (!changed) break
        }
    }
    return (0 until count).map { i ->
        CurveColumnPoints(
            highLabelY = highLabel[i],
            lowLabelY = lowLabel[i],
            lineHighY = lineHigh[i],
            lineLowY = lineLow[i],
        )
    }
}
