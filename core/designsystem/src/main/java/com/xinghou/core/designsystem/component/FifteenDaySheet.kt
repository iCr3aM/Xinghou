package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.fitSp
import com.xinghou.core.designsystem.theme.XinghouLineHeight
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.XinghouType
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.TemperatureUnit

/**
 * 15 日列槽位几何：全部槽位随 fontScale 放大，卡片高度取「参考屏高比例」与「槽位总和 + 曲线带」的较大值，
 * 保证 200% 字体下列头不被裁切、内容不越列；曲线带占卡片剩余高度，避免底部空白。
 */
private data class DaySlotSpec(
    val height: Dp,
    val top: Dp,
    val label: Dp,
    val date: Dp,
    val gap: Dp,
    val dayGlyph: Dp,
    val dayCondition: Dp,
    val bandTop: Dp,
    val bandHeight: Dp,
    val nightCondition: Dp,
    val nightGlyph: Dp,
    val aqi: Dp?,
    val wind: Dp,
    val bottom: Dp,
)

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
    val sheetHeight = (LocalConfiguration.current.screenHeightDp.dp * XinghouTokens.SheetMaxHeightFraction).coerceAtLeast(XinghouTokens.SheetMinHeight)
    val compactWidth = LocalConfiguration.current.screenWidthDp < 360
    val tempToken = if (compactWidth) XinghouType.DayTempCompact else XinghouType.DayTemp
    val cardShape = RoundedCornerShape(XinghouTokens.SheetCardCorner)
    val showAqi = days.any { !it.aqiText.isNullOrBlank() }
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)

    // 槽位随 fontScale 放大：200% 字体下列头/天气文字不再被固定 dp 槽位裁切或重叠。
    val slotTop = XinghouTokens.DaySlotTop * fontScale
    val slotLabel = XinghouTokens.DaySlotLabel * fontScale
    val slotDate = XinghouTokens.DaySlotDate * fontScale
    val slotGap = XinghouTokens.DaySlotGap * fontScale
    val slotDayGlyph = XinghouTokens.DaySlotDayGlyph * fontScale
    val slotDayCondition = XinghouTokens.DaySlotDayCondition * fontScale
    val bandTop = slotTop + slotLabel + slotDate + slotGap + slotDayGlyph + slotDayCondition
    val slotNightCondition = XinghouTokens.DaySlotNightCondition * fontScale
    val slotNightGlyph = XinghouTokens.DaySlotNightGlyph * fontScale
    val slotAqi = if (showAqi) XinghouTokens.DaySlotAqi * fontScale else null
    val slotWind = XinghouTokens.DaySlotWind * fontScale
    val slotBottom = XinghouTokens.DaySlotBottom * fontScale
    val bandMinHeight = XinghouTokens.DayCurveBandHeight * fontScale
    val fixedSlotSum = bandTop + slotNightCondition + slotNightGlyph +
        (slotAqi ?: XinghouTokens.Space0) + slotWind + slotBottom
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    // 卡片高度：至少参考比例（约 46% 屏高），且保证槽位 + 曲线带完整放下；超出部分由 Sheet 纵向滚动承接。
    val cardHeight = (screenHeight * XinghouTokens.SheetCardHeightFraction)
        .coerceAtLeast(fixedSlotSum + bandMinHeight)
    val slots = DaySlotSpec(
        height = cardHeight,
        top = slotTop,
        label = slotLabel,
        date = slotDate,
        gap = slotGap,
        dayGlyph = slotDayGlyph,
        dayCondition = slotDayCondition,
        bandTop = bandTop,
        bandHeight = cardHeight - fixedSlotSum,
        nightCondition = slotNightCondition,
        nightGlyph = slotNightGlyph,
        aqi = slotAqi,
        wind = slotWind,
        bottom = slotBottom,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color.Transparent,
        scrimColor = XinghouTokens.ScrimDialog,
        shape = RoundedCornerShape(topStart = XinghouTokens.SheetTopCorner, topEnd = XinghouTokens.SheetTopCorner),
        dragHandle = null,
        modifier = modifier,
    ) {
        DarkDialogSystemBars()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetHeight)
                .background(
                    Brush.verticalGradient(
                        listOf(palette.contentTop, palette.contentMid, palette.contentBottom),
                    ),
                )
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = XinghouTokens.Space20),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(XinghouTokens.Space56)
                    .padding(horizontal = XinghouTokens.PageHorizontalPadding),
            ) {
                Text(
                    text = "15 日天气预报",
                    color = XinghouTokens.TextPrimary,
                    fontSize = XinghouType.SheetTitle,
                    lineHeight = XinghouLineHeight.SheetTitle,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.Center),
                )
                CloseIcon(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
            Spacer(Modifier.height(XinghouTokens.Space8))
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = XinghouTokens.PageHorizontalPadding),
            ) {
                val columnWidth = maxWidth / XinghouTokens.DayVisibleColumns
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(cardHeight)
                        .clip(cardShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(XinghouTokens.Hairline, Color.White.copy(alpha = 0.10f), cardShape),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(columnWidth * days.size)
                                .height(cardHeight),
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                days.forEachIndexed { index, _ ->
                                    Box(
                                        modifier = Modifier
                                            .width(columnWidth)
                                            .height(cardHeight),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (index == 0) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(
                                                        horizontal = XinghouTokens.DayHighlightHorizontal,
                                                        vertical = XinghouTokens.DayHighlightVertical,
                                                    )
                                                    .clip(RoundedCornerShape(XinghouTokens.PillCorner))
                                                    .background(Color.White.copy(alpha = 0.10f))
                                                    .border(
                                                        XinghouTokens.Hairline,
                                                        Color.White.copy(alpha = 0.12f),
                                                        RoundedCornerShape(XinghouTokens.PillCorner),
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
                                        slots = slots,
                                    )
                                }
                            }
                            TemperatureCurve(
                                days = days,
                                unit = unit,
                                columnWidth = columnWidth,
                                bandTop = slots.bandTop,
                                bandHeight = slots.bandHeight,
                                tempLabelSp = tempToken.value,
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
    slots: DaySlotSpec,
) {
    // 列间隙：内容左右各收 2dp，相邻列文字/风速之间保持 ≥4dp 视觉间距。
    val contentWidth = (columnWidth - XinghouTokens.DayColumnInnerPadding * 2)
        .coerceAtLeast(XinghouTokens.Space18)
    val labelSp = autoFitSp(day.label, contentWidth, XinghouType.SectionTitle.value, 8f)
    val dateSp = autoFitSp(day.dateText, contentWidth, XinghouType.Micro.value, 7f)
    val condSp = autoFitSp(day.condition, contentWidth, XinghouType.Micro.value, 7f)
    val nightSp = autoFitSp(day.nightCondition, contentWidth, XinghouType.Micro.value, 7f)
    Column(
        modifier = Modifier
            .width(columnWidth)
            .height(slots.height)
            .padding(horizontal = XinghouTokens.DayColumnInnerPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(slots.top))
        Box(Modifier.height(slots.label), contentAlignment = Alignment.Center) {
            Text(
                text = day.label,
                color = if (isToday) XinghouTokens.TextPrimary else textSecondary,
                fontSize = labelSp.sp,
                lineHeight = (labelSp * 1.25f).sp,
                fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
            )
        }
        Box(Modifier.height(slots.date), contentAlignment = Alignment.Center) {
            Text(
                text = day.dateText,
                color = textSecondary,
                fontSize = dateSp.sp,
                lineHeight = (dateSp * 1.25f).sp,
                style = TabularNumbers,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(slots.gap))
        Box(Modifier.height(slots.dayGlyph), contentAlignment = Alignment.Center) {
            WeatherGlyph(kind = day.glyph, modifier = Modifier.size(XinghouTokens.Space28))
        }
        Box(Modifier.height(slots.dayCondition), contentAlignment = Alignment.Center) {
            Text(
                text = day.condition,
                color = textSecondary,
                fontSize = condSp.sp,
                lineHeight = (condSp * 1.25f).sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(slots.bandHeight))
        Box(Modifier.height(slots.nightCondition), contentAlignment = Alignment.Center) {
            Text(
                text = day.nightCondition,
                color = textSecondary,
                fontSize = nightSp.sp,
                lineHeight = (nightSp * 1.25f).sp,
                maxLines = 1,
            )
        }
        Box(Modifier.height(slots.nightGlyph), contentAlignment = Alignment.Center) {
            WeatherGlyph(kind = day.nightGlyph, modifier = Modifier.size(XinghouTokens.Space26))
        }
        slots.aqi?.let {
            Box(Modifier.height(it), contentAlignment = Alignment.Center) {
                val aqi = day.aqiText
                if (!aqi.isNullOrBlank()) {
                    AqiPill(text = aqi)
                }
            }
        }
        Box(Modifier.height(slots.wind), contentAlignment = Alignment.Center) {
            WindInfo(
                windText = day.windText,
                textSecondary = textSecondary,
                columnWidth = contentWidth,
            )
        }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(slots.bottom))
    }
}

/** AQI 等级胶囊：数据提供 aqiText 时显示（参考 06_15day.png 的「优/良」行）。 */
@Composable
private fun AqiPill(text: String) {
    val sp = autoFitSp(text, XinghouTokens.Space42, XinghouType.Micro.value, 7f)
    Text(
        text = text,
        color = XinghouTokens.TextSecondary,
        fontSize = sp.sp,
        lineHeight = (sp * 1.1f).sp,
        fontWeight = FontWeight.Medium,
        style = TabularNumbers,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.10f))
            .border(XinghouTokens.Hairline, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = XinghouTokens.Space8, vertical = XinghouTokens.Space2),
    )
}

private fun rawWindSpeed(text: String?): String? {
    val raw = text?.trim().orEmpty()
    val match = SpeedRegex.find(raw) ?: return null
    return raw.substring(match.range.first).trim().replace(Regex("\\s+"), " ")
}

@Composable
private fun WindInfo(
    windText: String?,
    textSecondary: Color,
    columnWidth: Dp,
) {
    val raw = windText?.trim().orEmpty()
    val speedText = rawWindSpeed(raw)
    if (speedText == null) {
        val phraseSp = autoFitSp(raw, columnWidth, XinghouType.DayWind.value, 6f)
        Text(
            text = raw,
            color = textSecondary,
            fontSize = phraseSp.sp,
            lineHeight = XinghouLineHeight.DayWind,
            maxLines = 1,
        )
        return
    }
    val prefix = raw.substring(0, SpeedRegex.find(raw)?.range?.first ?: 0).trim()
    val angle = windAngle(prefix)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(XinghouTokens.Space2),
    ) {
        Canvas(modifier = Modifier.size(width = XinghouTokens.Space8, height = XinghouTokens.Space9)) {
            rotate(degrees = angle) {
                val stroke = XinghouTokens.GlyphStrokeBold.toPx()
                drawLine(textSecondary, Offset(size.width * 0.5f, size.height * 0.88f), Offset(size.width * 0.5f, size.height * 0.12f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(textSecondary, Offset(size.width * 0.5f, size.height * 0.12f), Offset(size.width * 0.20f, size.height * 0.42f), strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(textSecondary, Offset(size.width * 0.5f, size.height * 0.12f), Offset(size.width * 0.80f, size.height * 0.42f), strokeWidth = stroke, cap = StrokeCap.Round)
            }
        }
        val speedSp = autoFitSp(speedText, (columnWidth - XinghouTokens.Space12).coerceAtLeast(XinghouTokens.Space18), XinghouType.DayWind.value, 6f)
        Text(
            text = speedText,
            color = textSecondary,
            fontSize = speedSp.sp,
            lineHeight = XinghouLineHeight.DayWind,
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
    bandTop: Dp,
    bandHeight: Dp,
    tempLabelSp: Float,
    highColor: Color,
    lowColor: Color,
    highTextColor: Color,
    lowTextColor: Color,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val fontScale = LocalDensity.current.fontScale
    val highTexts = days.map { TemperatureFormatter.formatDayHigh(it, unit, compact = true) }
    val lowTexts = days.map { TemperatureFormatter.formatDayLow(it, unit, compact = true) }
    val unifiedLabelSp = (highTexts + lowTexts).minOfOrNull {
        fitSp(it, (columnWidth * 0.94f).value, tempLabelSp, 6f, fontScale)
    } ?: tempLabelSp
    Canvas(modifier = modifier) {
        if (days.isEmpty()) return@Canvas
        val colPx = columnWidth.toPx()
        val bandTopPx = bandTop.toPx()
        val bandHeightPx = bandHeight.toPx()
        // 标签预留带随 fontScale 同步放大，高低温标签始终收在曲线带内，不与天气文字重叠。
        val reserveTop = XinghouTokens.DayCurveReserveTop.toPx() * fontScale
        val reserveBottom = XinghouTokens.DayCurveReserveBottom.toPx() * fontScale
        val usableTop = bandTopPx + reserveTop
        val usableBottom = bandTopPx + bandHeightPx - reserveBottom
        val highs = days.map { (it.highK ?: it.highC.toDouble()).toFloat() }
        val lows = days.map { (it.lowK ?: it.lowC.toDouble()).toFloat() }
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
                style = Stroke(width = XinghouTokens.GlyphStrokeExtra.toPx(), cap = StrokeCap.Round),
            )
            values.forEachIndexed { index, value ->
                drawCircle(
                    color = color,
                    radius = XinghouTokens.GlyphDotRadius.toPx(),
                    center = Offset(xOf(index), yOf(value)),
                )
            }
        }
        drawSeries(highs, highColor)
        drawSeries(lows, lowColor)

        fun drawLabels(texts: List<String>, values: List<Float>, color: Color, above: Boolean) {
            texts.forEachIndexed { index, text ->
                val value = values[index]
                val measured = textMeasurer.measure(
                    text = text,
                    style = TextStyle(
                        color = color,
                        fontSize = unifiedLabelSp.sp,
                        fontWeight = if (above) FontWeight.Medium else FontWeight.Normal,
                        lineHeight = XinghouLineHeight.DayTemp,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
                val center = xOf(index)
                val cy = yOf(value)
                val x = center - measured.size.width / 2f
                val y = if (above) {
                    cy - measured.size.height - XinghouTokens.Space8.toPx()
                } else {
                    cy + XinghouTokens.Space8.toPx()
                }
                drawText(measured, topLeft = Offset(x, y))
            }
        }
        drawLabels(highTexts, highs, highTextColor, above = true)
        drawLabels(lowTexts, lows, lowTextColor, above = false)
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
            .size(XinghouTokens.Space40)
            .pressScale(interaction, pressedScale = 0.88f)
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = "关闭" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(XinghouTokens.Space15)) {
            drawLine(
                Color.White,
                Offset(0f, 0f),
                Offset(size.width, size.height),
                strokeWidth = XinghouTokens.GlyphStrokeHeavy.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                Color.White,
                Offset(size.width, 0f),
                Offset(0f, size.height),
                strokeWidth = XinghouTokens.GlyphStrokeHeavy.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}
