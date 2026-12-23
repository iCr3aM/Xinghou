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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureUnit

private val SheetColumnWidth = 58.dp
private val SheetColumnHeight = 272.dp
private val CurveBandTop = 90.dp
private val CurveBandHeight = 64.dp

/**
 * 15 日预报 Sheet。列高与曲线带使用固定槽位，保证双折线和高低温文字严格对齐；
 * 配色取自当前天体的 scene 与 accent，与 Hero 共用同一组场景 token。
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
    val sheetBackground = Brush.verticalGradient(
        listOf(Color(scene.bottomColor), Color(scene.contentTopColor)),
    )
    val accentStart = Color(scene.accentStartColor)
    val accentMid = Color(scene.accentMidColor)
    val accentEnd = Color(scene.accentEndColor)
    val todayTint = Color(scene.midColor).copy(alpha = 0.72f)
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
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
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
            Column(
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
    Column(
        modifier = modifier
            .height(SheetColumnHeight)
            .padding(horizontal = 2.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .then(if (isToday) Modifier.background(todayTint) else Modifier)
            .padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) {
            Text(
                text = day.label,
                color = if (isToday) XinghouTokens.TextPrimary else XinghouTokens.TextSecondary,
                fontSize = 12.sp,
                fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
            )
        }
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            Text(
                text = day.condition,
                color = XinghouTokens.TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        WeatherGlyph(kind = day.glyph, modifier = Modifier.size(22.dp))
        val highText = TemperatureFormatter.format(day.highC, unit)
        val lowText = TemperatureFormatter.format(day.lowC, unit)
        val tempFont = if (highText.length > 4 || lowText.length > 4) 13.sp else 16.sp
        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = highText,
                color = XinghouTokens.TextPrimary,
                fontSize = tempFont,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(CurveBandHeight))
        Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
            Text(
                text = lowText,
                color = XinghouTokens.TextSecondary,
                fontSize = tempFont,
                maxLines = 1,
            )
        }
        WeatherGlyph(kind = day.nightGlyph, modifier = Modifier.size(20.dp))
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            Text(
                text = day.nightCondition,
                color = XinghouTokens.TextSecondary,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.height(20.dp), contentAlignment = Alignment.Center) {
            day.aqiText?.let { aqi ->
                Text(
                    text = aqi,
                    color = XinghouTokens.TextPrimary,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accentStart.copy(alpha = 0.28f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Box(Modifier.height(26.dp), contentAlignment = Alignment.Center) {
            Text(
                text = day.windText.orEmpty(),
                color = XinghouTokens.TextSecondary,
                fontSize = 9.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .width(24.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(listOf(accentStart, accentMid, accentEnd))),
        )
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
        fun yOf(value: Float): Float = size.height - ((value - bottom) / span) * size.height * 0.8f - size.height * 0.1f
        fun drawCurve(values: List<Float>, color: Color) {
            val path = Path()
            values.forEachIndexed { index, value ->
                val x = column * (index + 0.5f)
                val y = yOf(value)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
            values.forEachIndexed { index, value ->
                drawCircle(
                    color = color,
                    radius = 3.dp.toPx(),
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
            .size(32.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "关闭" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(14.dp)) {
            drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), strokeWidth = 1.5.dp.toPx())
            drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = 1.5.dp.toPx())
        }
    }
}
