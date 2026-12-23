package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureUnit

private val SheetColumnWidth = 62.dp
private val SheetColumnHeight = 251.dp
private val CurveBandTop = 90.dp
private val CurveBandHeight = 62.dp
private val CellInnerWidth = 56.dp

/**
 * 15 日天气预报 Sheet：固定槽位列布局（label 18 / 天气 16 / 日图标 22 / 高温 24 /
 * 曲线带 62 / 低温 22 / 夜图标 20 / 夜天气 16 / 风 28 / 点缀条 3），
 * 曲线带与高低温数值严格对齐；今日列高亮（索引 0）铺满整列。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FifteenDaySheet(
    body: CelestialBody,
    unit: TemperatureUnit = TemperatureUnit.CELSIUS,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scene = body.scene
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val sheetBackground = Brush.verticalGradient(
        listOf(palette.contentBottom, palette.contentTop),
    )
    val accentStart = Color(scene.accentStartColor)
    val accentMid = Color(scene.accentMidColor)
    val accentEnd = Color(scene.accentEndColor)
    val todayTint = palette.mid.copy(alpha = 0.78f)
    val days = body.forecast15.ifEmpty { body.forecast }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        scrimColor = Color(0x99080C1A),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(sheetBackground)
                .padding(bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "15 日天气预报",
                    color = XinghouTokens.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                CloseIcon(onClick = onDismiss)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                Box(modifier = Modifier.width(SheetColumnWidth * days.size)) {
                    TemperatureCurve(
                        days = days,
                        highColor = accentEnd,
                        lowColor = accentStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SheetColumnHeight)
                            .padding(
                                top = CurveBandTop,
                                bottom = SheetColumnHeight - CurveBandTop - CurveBandHeight,
                            ),
                    )
                    Row {
                        days.forEachIndexed { index, day ->
                            ForecastColumn(
                                day = day,
                                unit = unit,
                                isToday = index == 0,
                                todayTint = todayTint,
                                accentStart = accentStart,
                                accentMid = accentMid,
                                accentEnd = accentEnd,
                                modifier = Modifier.width(SheetColumnWidth),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForecastColumn(
    day: ForecastDay,
    unit: TemperatureUnit,
    isToday: Boolean,
    todayTint: Color,
    accentStart: Color,
    accentMid: Color,
    accentEnd: Color,
    modifier: Modifier = Modifier,
) {
    val highText = TemperatureFormatter.format(day.highC, unit)
    val lowText = TemperatureFormatter.format(day.lowC, unit)
    Column(
        modifier = modifier
            .height(SheetColumnHeight)
            .padding(horizontal = 2.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (isToday) todayTint else Color.Transparent)
            .padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(10.dp))
        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) {
            val size = autoFitSp(day.label, CellInnerWidth, 12f, 9f)
            Text(
                text = day.label,
                color = if (isToday) XinghouTokens.TextPrimary else XinghouTokens.TextSecondary,
                fontSize = size.sp,
                fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
            )
        }
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            val size = autoFitSp(day.condition, CellInnerWidth, 10f, 8f)
            Text(
                text = day.condition,
                color = XinghouTokens.TextSecondary,
                fontSize = size.sp,
                maxLines = 1,
            )
        }
        WeatherGlyph(kind = day.glyph, modifier = Modifier.size(22.dp))
        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
            val size = autoFitSp(highText, CellInnerWidth, 16f, 10f)
            Text(
                text = highText,
                color = XinghouTokens.TextPrimary,
                fontSize = size.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(CurveBandHeight))
        Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
            val size = autoFitSp(lowText, CellInnerWidth, 15f, 10f)
            Text(
                text = lowText,
                color = XinghouTokens.TextSecondary,
                fontSize = size.sp,
                maxLines = 1,
            )
        }
        WeatherGlyph(kind = day.nightGlyph, modifier = Modifier.size(20.dp))
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            val size = autoFitSp(day.nightCondition, CellInnerWidth, 10f, 8f)
            Text(
                text = day.nightCondition,
                color = XinghouTokens.TextSecondary,
                fontSize = size.sp,
                maxLines = 1,
            )
        }
        val windParts = day.windText.orEmpty().trim().split(" ").filter { it.isNotBlank() }
        val windLine1 = windParts.firstOrNull().orEmpty()
        val windLine2 = if (windParts.size > 1) windParts.drop(1).joinToString(" ") else ""
        Box(Modifier.height(28.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val s1 = autoFitSp(windLine1, CellInnerWidth, 9f, 7f)
                Text(windLine1, color = XinghouTokens.TextSecondary, fontSize = s1.sp, lineHeight = 11.sp, maxLines = 1)
                if (windLine2.isNotEmpty()) {
                    val s2 = autoFitSp(windLine2, CellInnerWidth, 9f, 7f)
                    Text(windLine2, color = XinghouTokens.TextSecondary, fontSize = s2.sp, lineHeight = 11.sp, maxLines = 1)
                }
            }
        }
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(accentStart, accentMid, accentEnd))),
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun TemperatureCurve(
    days: List<ForecastDay>,
    highColor: Color,
    lowColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (days.size < 2) return@Canvas
        val column = size.width / days.size
        val highs = days.map { it.highC.toFloat() }
        val lows = days.map { it.lowC.toFloat() }
        val top = highs.maxOrNull() ?: 0f
        val bottom = lows.minOrNull() ?: 0f
        val span = (top - bottom).coerceAtLeast(1f)
        fun yOf(value: Float): Float =
            size.height - ((value - bottom) / span) * size.height * 0.84f - size.height * 0.08f

        fun drawCurve(values: List<Float>, color: Color) {
            val path = Path()
            values.forEachIndexed { index, value ->
                val x = column * (index + 0.5f)
                val y = yOf(value)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
            values.forEachIndexed { index, value ->
                drawCircle(
                    color = color,
                    radius = 2.6.dp.toPx(),
                    center = Offset(column * (index + 0.5f), yOf(value)),
                )
            }
        }
        drawCurve(highs, highColor)
        drawCurve(lows, lowColor)
    }
}

@Composable
private fun CloseIcon(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "关闭" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(14.dp)) {
            drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}
