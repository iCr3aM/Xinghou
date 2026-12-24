package com.xinghou.feature.weather.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.component.MetricGlyph
import com.xinghou.core.designsystem.component.Plate
import com.xinghou.core.designsystem.component.SectionHeader
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.fitSp
import com.xinghou.core.designsystem.component.instrument.ArcGauge
import com.xinghou.core.designsystem.component.instrument.CompassDial
import com.xinghou.core.designsystem.component.instrument.HorizonArc
import com.xinghou.core.designsystem.component.instrument.ScaleTrack
import com.xinghou.core.designsystem.component.metricKindForTitle
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody
import kotlin.math.roundToInt

private enum class InstrumentKind { HORIZON, ARC, SCALE, COMPASS }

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
        return listOf(
            InstrumentCardData("周期与节律", period, "按天体周期相位推演", InstrumentKind.HORIZON, 0.5f),
            InstrumentCardData("活动与概率", body.condition, prob?.let { "概率约 $it%" } ?: "按周期相位推演",
                InstrumentKind.SCALE, ((prob ?: 50) / 100f).coerceIn(0.05f, 1f)),
            InstrumentCardData("观测面与温度", body.primaryMetricLabel,
                details.firstOrNull { it.title == "温度口径" }?.caption ?: tempSpec,
                InstrumentKind.ARC, 0.55f),
            InstrumentCardData("流动与风场", wind?.shortText() ?: details.getOrNull(3)?.value ?: "—",
                "查看层流动", if (wind?.hasDirection == true) InstrumentKind.COMPASS else InstrumentKind.SCALE,
                0.6f, directionDeg = wind?.directionDeg),
        )
    }
    val first = details.getOrNull(0)
    val second = details.getOrNull(1)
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
    val pressureCaption = listOf(humidity, "风 $windText").joinToString("  ")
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
            InstrumentKind.ARC, pressureFraction,
        ),
        InstrumentCardData("天气现象", body.condition, visibilityCaption, InstrumentKind.SCALE,
            (visibility?.div(50.0)?.toFloat() ?: 0.4f).coerceIn(0.05f, 1f)),
        InstrumentCardData("辐射与紫外线", uvValue, uvCaption, InstrumentKind.SCALE,
            ((uv ?: 5.0) / 12.0).toFloat().coerceIn(0.05f, 1f), segments = 5),
    )
}

@Composable
internal fun InstrumentGrid(body: CelestialBody, modifier: Modifier = Modifier) {
    val colors = LocalXinghouColors.current
    val cards = instrumentCards(body)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(index = 3, title = "当前观测")
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 840.dp) 4 else 2
            val cellWidth = (maxWidth - 12.dp * (columns - 1)) / columns
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                cards.chunked(columns).forEach { rowCards ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        rowCards.forEach { card ->
                            InstrumentCard(card = card, width = cellWidth, modifier = Modifier.weight(1f))
                        }
                        repeat(columns - rowCards.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstrumentCard(
    card: InstrumentCardData,
    width: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val innerWidth = (width - 40.dp).coerceAtLeast(72.dp)
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val valueSp = fitSp(card.value, innerWidth.value, 26f, 9f, fontScale)
    Plate(modifier = modifier.heightIn(min = ComponentTokens.Details.cardMinHeight)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MetricGlyph(
                    kind = metricKindForTitle(card.title),
                    modifier = Modifier.size(14.dp),
                    color = colors.inkSecondary,
                )
                Text(
                    text = card.title,
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.Kicker,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.heightIn(min = 38.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    text = card.value,
                    color = colors.inkPrimary,
                    fontSize = valueSp.sp,
                    lineHeight = (valueSp * 1.1f).sp,
                    fontWeight = FontWeight.Light,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = card.caption,
                color = colors.inkSecondary,
                style = XinghouTypeScale.Caption,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                val description = "${card.title} ${card.value}，${card.caption}"
                when (card.kind) {
                    InstrumentKind.HORIZON -> HorizonArc(card.fraction, description = description)
                    InstrumentKind.ARC -> ArcGauge(card.fraction, description = description)
                    InstrumentKind.COMPASS -> CompassDial(card.directionDeg, description = description)
                    InstrumentKind.SCALE -> ScaleTrack(card.fraction, description = description, segments = card.segments)
                }
            }
        }
    }
}
