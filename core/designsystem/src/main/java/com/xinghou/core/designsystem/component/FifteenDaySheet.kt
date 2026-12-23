package com.xinghou.core.designsystem.component

import android.os.Build
import android.view.View
import android.view.WindowInsetsController
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.theme.TabularNumbers
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.XinghouType
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureUnit

private val CardHeight = 430.dp
private val CurveBandTop = 104.dp
private val CurveBandHeight = 230.dp
private val SlotTop = 14.dp
private val SlotDayLabel = 22.dp
private val SlotDate = 16.dp
private val SlotDateGap = 6.dp
private val SlotDayGlyph = 28.dp
private val SlotDayCondition = 18.dp
private val SlotNightCondition = 18.dp
private val SlotNightGlyph = 26.dp
private val SlotWind = 24.dp
private val SlotBottom = 12.dp

private val SpeedRegex = Regex("\\d+(?:\\.\\d+)?\\s*(?:m/s|km/s)")

/**
 * 15 日天气预报 Sheet：近全屏页面式，标题居中，内部 28dp 大圆角玻璃卡片；
 * 列宽 = 卡片内容宽 / 5（横向滚动 15 天），固定槽位且显式行高，避免文字被相邻图标遮挡；
 * 高低温标签按全部天数统一字号，由 Canvas + TextMeasurer 贴点绘制。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FifteenDaySheet(
    body: CelestialBody,
    unit: TemperatureUnit = TemperatureUnit.CELSIUS,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val days = body.forecast15.ifEmpty { body.forecast }
    val sheetHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.94f).coerceAtLeast(480.dp)
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    val cardShape = RoundedCornerShape(28.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        scrimColor = Color(0x99080C1A),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = null,
        modifier = modifier,
    ) {
        val sheetView = LocalView.current
        DisposableEffect(sheetView) {
            // Sheet 位于独立 Dialog 窗口，需单独清掉主题带来的浅色系统栏图标标记。
            val apply = Runnable {
                val root = sheetView.rootView
                val lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                    View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                @Suppress("DEPRECATION")
                root.systemUiVisibility = root.systemUiVisibility and lightFlags.inv()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    root.windowInsetsController?.setSystemBarsAppearance(
                        0,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                    )
                }
            }
            sheetView.post(apply)
            onDispose { }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetHeight)
                .background(
                    Brush.verticalGradient(
                        listOf(palette.contentTop, palette.contentMid, palette.contentBottom),
                    ),
                )
                .padding(bottom = 20.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = XinghouTokens.PageHorizontalPadding),
            ) {
                Text(
                    text = "15 日天气预报",
                    color = XinghouTokens.TextPrimary,
                    fontSize = XinghouType.SheetTitle,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.Center),
                )
                CloseIcon(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
            Spacer(Modifier.height(8.dp))
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = XinghouTokens.PageHorizontalPadding),
            ) {
                val columnWidth = maxWidth / 5
                val innerWidth = (columnWidth - 10.dp).coerceAtLeast(32.dp)
                val windPhraseSp = remember(days, innerWidth, fontScale) {
                    days.mapNotNull { rawWindPhrase(it.windText) }
                        .minOfOrNull { fitSp(it, innerWidth.value, 10f, 8f, fontScale) } ?: 10f
                }
                val windSpeedSp = remember(days, innerWidth, fontScale) {
                    days.mapNotNull { rawWindSpeed(it.windText) }
                        .minOfOrNull { fitSp(it, (innerWidth.value - 11f).coerceAtLeast(18f), 10f, 8f, fontScale) } ?: 10f
                }
                val tempLabelSp = remember(days, unit, columnWidth, fontScale) {
                    days.flatMap {
                        listOf(
                            TemperatureFormatter.format(it.highC, unit),
                            TemperatureFormatter.format(it.lowC, unit),
                        )
                    }.minOfOrNull {
                        fitSp(it, columnWidth.value * 0.86f, 14f, 10f, fontScale)
                    } ?: 14f
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CardHeight)
                        .clip(cardShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), cardShape),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(columnWidth * days.size)
                                .height(CardHeight),
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                days.forEachIndexed { index, _ ->
                                    Box(
                                        modifier = Modifier
                                            .width(columnWidth)
                                            .height(CardHeight),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (index == 0) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                                                    .clip(RoundedCornerShape(22.dp))
                                                    .background(Color.White.copy(alpha = 0.10f))
                                                    .border(
                                                        1.dp,
                                                        Color.White.copy(alpha = 0.12f),
                                                        RoundedCornerShape(22.dp),
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxSize()) {
                                days.forEachIndexed { index, day ->
                                    ForecastColumn(
                                        day = day,
                                        isToday = index == 0,
                                        textSecondary = palette.textSecondary,
                                        columnWidth = columnWidth,
                                        windPhraseSp = windPhraseSp,
                                        windSpeedSp = windSpeedSp,
                                    )
                                }
                            }
                            TemperatureCurve(
                                days = days,
                                unit = unit,
                                columnWidth = columnWidth,
                                tempLabelSp = tempLabelSp,
                                highColor = palette.accentEnd,
                                lowColor = palette.accentStart,
                                highTextColor = XinghouTokens.TextPrimary,
                                lowTextColor = palette.textSecondary,
                                modifier = Modifier.fillMaxSize(),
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
    isToday: Boolean,
    textSecondary: Color,
    columnWidth: Dp,
    windPhraseSp: Float,
    windSpeedSp: Float,
) {
    Column(
        modifier = Modifier
            .width(columnWidth)
            .height(CardHeight),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(SlotTop))
        Box(Modifier.height(SlotDayLabel), contentAlignment = Alignment.Center) {
            Text(
                text = day.label,
                color = if (isToday) XinghouTokens.TextPrimary else textSecondary,
                fontSize = XinghouType.SectionTitle,
                lineHeight = 19.sp,
                fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
            )
        }
        Box(Modifier.height(SlotDate), contentAlignment = Alignment.Center) {
            Text(
                text = day.dateText,
                color = textSecondary,
                fontSize = XinghouType.Micro,
                lineHeight = 14.sp,
                style = TabularNumbers,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(SlotDateGap))
        Box(Modifier.height(SlotDayGlyph), contentAlignment = Alignment.Center) {
            WeatherGlyph(kind = day.glyph, modifier = Modifier.size(28.dp))
        }
        Box(Modifier.height(SlotDayCondition), contentAlignment = Alignment.Center) {
            Text(
                text = day.condition,
                color = textSecondary,
                fontSize = XinghouType.Micro,
                lineHeight = 14.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(CurveBandHeight))
        Box(Modifier.height(SlotNightCondition), contentAlignment = Alignment.Center) {
            Text(
                text = day.nightCondition,
                color = textSecondary,
                fontSize = XinghouType.Micro,
                lineHeight = 14.sp,
                maxLines = 1,
            )
        }
        Box(Modifier.height(SlotNightGlyph), contentAlignment = Alignment.Center) {
            WeatherGlyph(kind = day.nightGlyph, modifier = Modifier.size(26.dp))
        }
        Box(Modifier.height(SlotWind), contentAlignment = Alignment.Center) {
            WindInfo(
                windText = day.windText,
                textSecondary = textSecondary,
                phraseSp = windPhraseSp,
                speedSp = windSpeedSp,
            )
        }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(SlotBottom))
    }
}

private fun rawWindSpeed(text: String?): String? {
    val raw = text?.trim().orEmpty()
    val match = SpeedRegex.find(raw) ?: return null
    return raw.substring(match.range.first).trim().replace(Regex("\\s+"), " ")
}

private fun rawWindPhrase(text: String?): String? {
    val raw = text?.trim().orEmpty()
    val match = SpeedRegex.find(raw) ?: return raw.ifEmpty { null }
    return raw.substring(0, match.range.first).trim().ifEmpty { null }
}

@Composable
private fun WindInfo(
    windText: String?,
    textSecondary: Color,
    phraseSp: Float,
    speedSp: Float,
) {
    val raw = windText?.trim().orEmpty()
    val speedText = rawWindSpeed(raw)
    if (speedText == null) {
        Text(
            text = raw,
            color = textSecondary,
            fontSize = phraseSp.sp,
            lineHeight = 14.sp,
            maxLines = 1,
        )
        return
    }
    val prefix = raw.substring(0, SpeedRegex.find(raw)?.range?.first ?: 0).trim()
    val angle = windAngle(prefix)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Canvas(modifier = Modifier.size(width = 8.dp, height = 9.dp)) {
            rotate(degrees = angle) {
                val path = Path().apply {
                    moveTo(size.width * 0.5f, size.height * 0.04f)
                    lineTo(size.width * 0.96f, size.height * 0.92f)
                    lineTo(size.width * 0.04f, size.height * 0.92f)
                    close()
                }
                drawPath(path, textSecondary)
            }
        }
        Text(
            text = speedText,
            color = textSecondary,
            fontSize = speedSp.sp,
            lineHeight = 14.sp,
            style = TabularNumbers,
            maxLines = 1,
        )
    }
}

/** 风向短语换算为来风去向箭头角度（0 度朝上，顺时针）。 */
private fun windAngle(prefix: String): Float = when {
    prefix.contains("东北") -> 225f
    prefix.contains("东南") -> 315f
    prefix.contains("西南") -> 45f
    prefix.contains("西北") -> 135f
    prefix.contains("东") -> 270f
    prefix.contains("南") -> 0f
    prefix.contains("西") -> 90f
    prefix.contains("北") -> 180f
    else -> 180f
}

@Composable
private fun TemperatureCurve(
    days: List<ForecastDay>,
    unit: TemperatureUnit,
    columnWidth: Dp,
    tempLabelSp: Float,
    highColor: Color,
    lowColor: Color,
    highTextColor: Color,
    lowTextColor: Color,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier = modifier) {
        if (days.isEmpty()) return@Canvas
        val colPx = columnWidth.toPx()
        val bandTop = CurveBandTop.toPx()
        val bandHeight = CurveBandHeight.toPx()
        val reserveTop = 32.dp.toPx()
        val reserveBottom = 30.dp.toPx()
        val usableTop = bandTop + reserveTop
        val usableBottom = bandTop + bandHeight - reserveBottom
        val highs = days.map { it.highC.toFloat() }
        val lows = days.map { it.lowC.toFloat() }
        val maxV = highs.maxOrNull() ?: 0f
        val minV = lows.minOrNull() ?: 0f
        val midV = (maxV + minV) / 2f
        val halfSpan = ((maxV - minV) / 2f).coerceAtLeast(0.5f)
        val midY = (usableTop + usableBottom) / 2f
        val halfHeight = (usableBottom - usableTop) / 2f
        fun yOf(value: Float): Float = midY - ((value - midV) / halfSpan) * halfHeight * 0.94f
        fun xOf(index: Int): Float = (index + 0.5f) * colPx

        fun smoothPath(values: List<Float>): Path {
            val path = Path()
            val xs = values.indices.map { xOf(it) }
            val ys = values.map { yOf(it) }
            path.moveTo(xs.first(), ys.first())
            for (i in 0 until values.lastIndex) {
                val p0x = xs[(i - 1).coerceAtLeast(0)]
                val p0y = ys[(i - 1).coerceAtLeast(0)]
                val p3x = xs[(i + 2).coerceAtMost(values.lastIndex)]
                val p3y = ys[(i + 2).coerceAtMost(values.lastIndex)]
                val c1x = xs[i] + (xs[i + 1] - p0x) / 6f
                val c1y = ys[i] + (ys[i + 1] - p0y) / 6f
                val c2x = xs[i + 1] - (p3x - xs[i]) / 6f
                val c2y = ys[i + 1] - (p3y - ys[i]) / 6f
                path.cubicTo(c1x, c1y, c2x, c2y, xs[i + 1], ys[i + 1])
            }
            return path
        }

        fun drawSeries(values: List<Float>, color: Color) {
            drawPath(
                path = smoothPath(values),
                color = color,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
            )
            values.forEachIndexed { index, value ->
                drawCircle(
                    color = color,
                    radius = 2.4.dp.toPx(),
                    center = Offset(xOf(index), yOf(value)),
                )
            }
        }
        drawSeries(highs, highColor)
        drawSeries(lows, lowColor)

        fun drawLabels(values: List<Int>, color: Color, above: Boolean) {
            values.forEachIndexed { index, value ->
                val text = TemperatureFormatter.format(value, unit)
                val measured = textMeasurer.measure(
                    text = text,
                    style = TextStyle(
                        color = color,
                        fontSize = tempLabelSp.sp,
                        fontWeight = if (above) FontWeight.Medium else FontWeight.Normal,
                        lineHeight = (tempLabelSp * 1.15f).sp,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
                val center = xOf(index)
                val cy = yOf(value.toFloat())
                val x = center - measured.size.width / 2f
                val y = if (above) {
                    cy - measured.size.height - 8.dp.toPx()
                } else {
                    cy + 8.dp.toPx()
                }
                drawText(measured, topLeft = Offset(x, y))
            }
        }
        drawLabels(days.map { it.highC }, highTextColor, above = true)
        drawLabels(days.map { it.lowC }, lowTextColor, above = false)
    }
}

@Composable
private fun CloseIcon(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(40.dp)
            .pressScale(interaction, pressedScale = 0.88f)
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = "关闭" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(15.dp)) {
            drawLine(
                Color.White,
                Offset(0f, 0f),
                Offset(size.width, size.height),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                Color.White,
                Offset(size.width, 0f),
                Offset(0f, size.height),
                strokeWidth = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
