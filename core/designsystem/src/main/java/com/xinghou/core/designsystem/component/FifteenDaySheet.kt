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
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureUnit

private val CardHeight = 416.dp
private val CurveBandTop = 99.dp
private val CurveBandHeight = 214.dp

/**
 * 15 日天气预报 Sheet：近全屏页面式，标题居中，内部 28dp 大圆角卡片；
 * 列宽 = 卡片内容宽 / 5（横向滚动 15 天），固定槽位：
 * 顶部 14 / 星期 22 / 日期副行 15 / 间距 6 / 日图标 26 / 天气 16 /
 * 曲线区 214 / 夜间天气 16 / 夜图标 24 / 风向风速 22 / 底部留白。
 * 曲线区由 Canvas + TextMeasurer 绘制平滑双折线、圆点与贴点高低温，今日列整列高亮。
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
    val todayTint = palette.mid.copy(alpha = 0.88f)
    val days = body.forecast15.ifEmpty { body.forecast }
    val sheetHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.94f).coerceAtLeast(480.dp)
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
                    Brush.verticalGradient(listOf(palette.contentBottom, palette.contentTop)),
                )
                .padding(bottom = 20.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = "15 日天气预报",
                    color = XinghouTokens.TextPrimary,
                    fontSize = 19.sp,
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
                    .padding(horizontal = 16.dp),
            ) {
                val columnWidth = maxWidth / 5
                val cardShape = RoundedCornerShape(28.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CardHeight)
                        .clip(cardShape)
                        .background(palette.mid.copy(alpha = 0.40f))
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
                                                    .background(todayTint),
                                            )
                                        }
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxSize()) {
                                days.forEachIndexed { index, day ->
                                    ForecastColumn(
                                        day = day,
                                        unit = unit,
                                        isToday = index == 0,
                                        textSecondary = palette.textSecondary,
                                        columnWidth = columnWidth,
                                    )
                                }
                            }
                            TemperatureCurve(
                                days = days,
                                unit = unit,
                                columnWidth = columnWidth,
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
    unit: TemperatureUnit,
    isToday: Boolean,
    textSecondary: Color,
    columnWidth: Dp,
) {
    val innerWidth = (columnWidth - 10.dp).coerceAtLeast(32.dp)
    Column(
        modifier = Modifier
            .width(columnWidth)
            .height(CardHeight),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(14.dp))
        Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
            val size = autoFitSp(day.label, innerWidth, 15f, 10f)
            Text(
                text = day.label,
                color = if (isToday) XinghouTokens.TextPrimary else textSecondary,
                fontSize = size.sp,
                fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
            )
        }
        Box(Modifier.height(15.dp), contentAlignment = Alignment.Center) {
            val size = autoFitSp(day.dateText, innerWidth, 11f, 8f)
            Text(
                text = day.dateText,
                color = textSecondary,
                fontSize = size.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.height(26.dp), contentAlignment = Alignment.Center) {
            WeatherGlyph(kind = day.glyph, modifier = Modifier.size(26.dp))
        }
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            val size = autoFitSp(day.condition, innerWidth, 11f, 8f)
            Text(
                text = day.condition,
                color = textSecondary,
                fontSize = size.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(CurveBandHeight))
        Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
            val size = autoFitSp(day.nightCondition, innerWidth, 11f, 8f)
            Text(
                text = day.nightCondition,
                color = textSecondary,
                fontSize = size.sp,
                maxLines = 1,
            )
        }
        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
            WeatherGlyph(kind = day.nightGlyph, modifier = Modifier.size(24.dp))
        }
        Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
            WindInfo(
                windText = day.windText,
                maxWidth = innerWidth,
                textSecondary = textSecondary,
            )
        }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun WindInfo(
    windText: String?,
    maxWidth: Dp,
    textSecondary: Color,
) {
    val raw = windText?.trim().orEmpty()
    val speedMatch = Regex("\\d+(?:\\.\\d+)?\\s*m/s").find(raw)
    if (speedMatch == null) {
        val size = autoFitSp(raw, maxWidth, 10f, 7f)
        Text(
            text = raw,
            color = textSecondary,
            fontSize = size.sp,
            maxLines = 1,
        )
        return
    }
    val prefix = raw.substring(0, speedMatch.range.first).trim()
    val speedText = raw.substring(speedMatch.range.first).trim().replace(Regex("\\s+"), " ")
    val angle = windAngle(prefix)
    val speedSize = autoFitSp(speedText, (maxWidth - 11.dp).coerceAtLeast(18.dp), 10f, 7f)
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
            fontSize = speedSize.sp,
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
    highColor: Color,
    lowColor: Color,
    highTextColor: Color,
    lowTextColor: Color,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Canvas(modifier = modifier) {
        if (days.isEmpty()) return@Canvas
        val colPx = columnWidth.toPx()
        val bandTop = CurveBandTop.toPx()
        val bandHeight = CurveBandHeight.toPx()
        val reserveTop = 30.dp.toPx()
        val reserveBottom = 28.dp.toPx()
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
                val em = textWidthEm(text).coerceAtLeast(0.5f)
                val fitSp = (colPx * 0.86f) / (em * fontScale * density)
                val fontSize = fitSp.coerceIn(8f, if (above) 14f else 13f)
                val measured = textMeasurer.measure(
                    text = text,
                    style = TextStyle(
                        color = color,
                        fontSize = fontSize.sp,
                        fontWeight = if (above) FontWeight.Medium else FontWeight.Normal,
                        lineHeight = (fontSize * 1.1f).sp,
                    ),
                    maxLines = 1,
                )
                val center = xOf(index)
                val cy = yOf(value.toFloat())
                val x = center - measured.size.width / 2f
                val y = if (above) {
                    cy - measured.size.height - 6.dp.toPx()
                } else {
                    cy + 6.dp.toPx()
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
