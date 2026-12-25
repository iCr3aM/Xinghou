package com.xinghou.feature.weather.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.component.MetricGlyph
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.instrument.ArcGauge
import com.xinghou.core.designsystem.component.instrument.CompassDial
import com.xinghou.core.designsystem.component.instrument.HorizonArc
import com.xinghou.core.designsystem.component.instrument.PressureTrack
import com.xinghou.core.designsystem.component.instrument.ScaleTrack
import com.xinghou.core.designsystem.component.metricKindForTitle
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.model.CelestialBody
import kotlin.math.roundToInt

private enum class InstrumentKind { HORIZON, ARC, SCALE, COMPASS, PRESSURE }

private data class InstrumentCardData(
    val title: String,
    val value: String,
    val caption: String,
    val kind: InstrumentKind,
    val fraction: Float,
    val directionDeg: Int? = null,
    val segments: Int = 5,
)

private fun instrumentCards(body: CelestialBody): List<InstrumentCardData> {
    val metrics = body.metrics
    val special = body.forecastKind != "NORMAL"
    val details = body.details
    if (special) {
        val period = details.firstOrNull { it.title.contains("周期") || it.title.contains("节律") }?.value
            ?: details.getOrNull(2)?.value ?: "—"
        val prob = body.alerts.firstOrNull()?.probabilityPct
            ?: body.forecast.firstOrNull()?.probability
        val tempSpec = details.firstOrNull { it.title.contains("温度") }?.value ?: body.primaryMetricLabel
        val wind = body.wind
        val probCaption = when {
            prob != null -> "概率约 $prob%"
            body.forecastKind == "PROBABILITY" -> "活动概率监测中"
            else -> "周期节律平稳"
        }
        return listOf(
            InstrumentCardData("周期与节律", period, "随周期节律变化", InstrumentKind.HORIZON, 0.5f),
            InstrumentCardData("活动与概率", body.condition, probCaption,
                InstrumentKind.SCALE, ((prob ?: 0) / 100f).coerceIn(0.05f, 1f)),
            InstrumentCardData("观测面与温度", body.primaryMetricLabel,
                details.firstOrNull { it.title == "温度基准" }?.caption ?: tempSpec,
                InstrumentKind.ARC, 0.55f),
            InstrumentCardData("流动与风场", wind?.shortText() ?: details.getOrNull(3)?.value ?: "—",
                "查看层流动", if (wind?.hasDirection == true) InstrumentKind.COMPASS else InstrumentKind.SCALE,
                0.6f, directionDeg = wind?.directionDeg),
        )
    }
    val first = details.getOrNull(0)
    val third = details.getOrNull(2)
    val fourth = details.getOrNull(3)
    val pressure = metrics.pressureHpa
    val visibility = metrics.visibilityKm
    val uv = metrics.uvIndex
    val daylightFraction = ((body.solarElevationDeg + 18.0) / 90.0).coerceIn(0.05, 1.0).toFloat()
    val pressureFraction = when {
        pressure == null -> 0f
        pressure >= 1000.0 -> 0.55f + ((pressure - 1000.0) / 200.0).coerceIn(0.0, 0.35).toFloat()
        else -> (pressure / 1000.0).coerceIn(0.05, 0.55).toFloat()
    }
    val humidity = metrics.humidityPct?.let { "湿度 ${it.roundToInt()}%" } ?: "湿度 —"
    val windText = body.wind?.displayText() ?: "—"
    val pressureCaption = "$humidity\n$windText"
    val visibilityCaption = visibility?.let { "能见度约 ${if (it >= 10) it.roundToInt().toString() else String.format(java.util.Locale.US, "%.1f", it)} km" }
        ?: third?.caption ?: "—"
    val uvValue = metrics.radiationLevel ?: fourth?.value ?: "—"
    val uvCaption = fourth?.caption ?: "云层遮蔽"
    return listOf(
        InstrumentCardData("日照与周期", first?.value ?: "—", first?.caption ?: "—", InstrumentKind.HORIZON, daylightFraction),
        InstrumentCardData(
            "大气与气压",
            if (pressure != null) (metrics.pressureText ?: String.format(java.util.Locale.US, "%.0f hPa", pressure)) else "无大气",
            if (pressure != null) pressureCaption else "真空或极稀薄",
            InstrumentKind.PRESSURE, pressureFraction,
        ),
        InstrumentCardData("天气现象", body.condition, visibilityCaption, InstrumentKind.SCALE,
            (visibility?.div(50.0)?.toFloat() ?: 0.4f).coerceIn(0.05f, 1f)),
        InstrumentCardData("辐射与紫外线", uvValue, uvCaption, InstrumentKind.SCALE,
            ((uv ?: 5.0) / 12.0).toFloat().coerceIn(0.05f, 1f), segments = 5),
    )
}

/** 观测仪表：编辑式 2×2（宽屏 4 列），同行等高、仪表区占满整格宽度并底对齐。 */
@Composable
internal fun InstrumentGrid(body: CelestialBody, modifier: Modifier = Modifier) {
    val cards = instrumentCards(body)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 540.dp) 4 else 2
        val gap = LayoutTokens.cardSpacing
        val cellWidth = (maxWidth - gap * (columns - 1)) / columns
        Column(verticalArrangement = Arrangement.spacedBy(LayoutTokens.cardSpacing)) {
            cards.chunked(columns).forEach { rowCards ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    rowCards.forEach { card ->
                        InstrumentCard(
                            card = card,
                            width = cellWidth,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    repeat(columns - rowCards.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun InstrumentCard(
    card: InstrumentCardData,
    width: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val innerWidth = width.coerceAtLeast(72.dp)
    Column(
        modifier = modifier
            .heightIn(min = ComponentTokens.Details.cellHeight)
            .fillMaxWidth(),
    ) {
        Hairline(color = colors.hairlineStrong)
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MetricGlyph(
                kind = metricKindForTitle(card.title),
                modifier = Modifier.size(14.dp),
                color = colors.inkSecondary,
            )
            XinghouText(
                text = card.title,
                role = AdaptiveTextTokens.Caption,
                color = colors.inkSecondary,
                fontWeight = FontWeight.SemiBold,
                maxWidth = (innerWidth - 24.dp).coerceAtLeast(36.dp),
                maxLines = 2,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(modifier = Modifier.heightIn(min = 36.dp), contentAlignment = Alignment.CenterStart) {
            XinghouText(
                text = card.value,
                role = AdaptiveTextTokens.Metric,
                maxWidth = innerWidth,
                maxLines = 1,
                fontWeight = FontWeight.Light,
            )
        }
        Box(modifier = Modifier.heightIn(min = ComponentTokens.Details.captionMinHeight)) {
            Column {
                card.caption.split('\n').forEach { line ->
                    XinghouText(
                        text = line,
                        role = AdaptiveTextTokens.Caption,
                        color = colors.inkSecondary,
                        maxWidth = innerWidth,
                        maxLines = 2,
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ComponentTokens.Details.instrumentHeight),
            contentAlignment = Alignment.Center,
        ) {
            val description = "${card.title} ${card.value}，${card.caption}"
            val gaugeModifier = Modifier.fillMaxSize()
            when (card.kind) {
                InstrumentKind.HORIZON -> HorizonArc(card.fraction, gaugeModifier, description)
                InstrumentKind.ARC -> ArcGauge(card.fraction, gaugeModifier, description)
                InstrumentKind.PRESSURE -> PressureTrack(card.fraction, gaugeModifier, description)
                InstrumentKind.COMPASS -> CompassDial(card.directionDeg, gaugeModifier, description)
                InstrumentKind.SCALE -> ScaleTrack(card.fraction, gaugeModifier, description, segments = card.segments)
            }
        }
    }
}
