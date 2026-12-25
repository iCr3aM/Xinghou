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
import androidx.compose.ui.platform.LocalDensity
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
import com.xinghou.core.designsystem.component.rememberGlyphPhaseSource
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.InstrumentTextPolicy
import com.xinghou.core.designsystem.theme.tokens.instrumentTextPolicy
import com.xinghou.core.domain.climate.InstrumentCardSnapshot
import com.xinghou.core.domain.climate.InstrumentVisual
import com.xinghou.core.domain.climate.instrumentCardsFor
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureUnit

/** 观测仪表：编辑式 2×2（宽屏 4 列），同行等高、仪表区占满整格宽度并底对齐。 */
@Composable
internal fun InstrumentGrid(
    body: CelestialBody,
    unit: TemperatureUnit,
    modifier: Modifier = Modifier,
) {
    val cards = instrumentCardsFor(body, unit)
    val density = LocalDensity.current
    val textScale = with(density) { AdaptiveTextTokens.RowLabel.base.lineHeight.toDp() }.value /
        AdaptiveTextTokens.RowLabel.base.lineHeight.value
    val textPolicy = instrumentTextPolicy(textScale)
    val metricPhase = rememberGlyphPhaseSource(
        MotionTokens.IconLoop.metricPeriodMs,
        enabled = LocalMotionEnabled.current,
    )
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
                            textPolicy = textPolicy,
                            phase = metricPhase,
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
    card: InstrumentCardSnapshot,
    width: Dp,
    textPolicy: InstrumentTextPolicy,
    phase: () -> Float = { 0f },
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
                phase = phase,
            )
            XinghouText(
                text = card.title,
                role = AdaptiveTextTokens.Caption,
                color = colors.inkSecondary,
                fontWeight = FontWeight.SemiBold,
                maxWidth = (innerWidth - 24.dp).coerceAtLeast(36.dp),
                maxLines = textPolicy.titleMaxLines,
                minLines = textPolicy.titleMinLines,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(modifier = Modifier.heightIn(min = 36.dp), contentAlignment = Alignment.CenterStart) {
            XinghouText(
                text = card.value,
                role = AdaptiveTextTokens.Metric,
                maxWidth = innerWidth,
                maxLines = textPolicy.valueMaxLines,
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
            when (card.visual) {
                InstrumentVisual.HORIZON -> HorizonArc(card.fraction, gaugeModifier, description)
                InstrumentVisual.ARC -> ArcGauge(card.fraction, gaugeModifier, description)
                InstrumentVisual.PRESSURE -> PressureTrack(card.fraction, gaugeModifier, description)
                InstrumentVisual.COMPASS -> CompassDial(card.directionDeg, gaugeModifier, description)
                InstrumentVisual.SCALE -> ScaleTrack(card.fraction, gaugeModifier, description, segments = card.segments)
            }
        }
    }
}
