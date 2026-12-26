package com.xinghou.feature.weather.sheet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.domain.env.EnvironmentConverter
import com.xinghou.core.domain.env.buildEnvironmentGroups
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureUnit
import java.util.Locale

private val SignedDecimalPattern = Regex("^-?\\d*(\\.\\d*)?$")
private val PositiveDecimalPattern = Regex("^\\d*(\\.\\d*)?$")

@Composable
fun EnvironmentSheet(
    body: CelestialBody,
    unit: TemperatureUnit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val groups = remember(
        body.id,
        body.temperatureC,
        body.metrics.pressureHpa,
        body.surfaceGravityMps2,
        body.solarDayHours,
        body.siderealRotationHours,
        body.commDelayOneWaySecondsMin,
        body.commDelayOneWaySecondsMax,
    ) { buildEnvironmentGroups(body) }
    var temperatureInput by rememberSaveable(body.id) { mutableStateOf(initialNumber(body.temperatureC.toDouble())) }
    var pressureInput by rememberSaveable(body.id) {
        mutableStateOf(body.metrics.pressureHpa?.let { initialNumber(it) } ?: "")
    }
    var weightInput by rememberSaveable(body.id) { mutableStateOf("60") }

    XinghouSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        heightFraction = 0.88f,
        fillHeight = false,
    ) { dismiss ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            XinghouSheetHeader(
                title = "环境折算",
                onClose = dismiss,
                closeDescription = "关闭环境折算",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LayoutTokens.pageHorizontalPadding),
            ) {
                groups.forEachIndexed { index, group ->
                    if (index > 0) {
                        Spacer(Modifier.height(16.dp))
                        Hairline(color = colors.divider)
                        Spacer(Modifier.height(16.dp))
                    }
                    GroupTitle(group.title)
                    group.rows.forEach { (label, value) -> InfoRow(label = label, value = value) }
                    when (group.title) {
                        "温度与气压" -> {
                            DecimalInput(
                                label = "输入温度（°C）",
                                value = temperatureInput,
                                allowNegative = true,
                                onValueChange = { temperatureInput = it },
                            )
                            val parsedTemperature = EnvironmentConverter.parseSignedDecimal(temperatureInput)
                            InfoRow(
                                label = "摄氏",
                                value = parsedTemperature
                                    ?.let { EnvironmentConverter.formatConvertedTemperatureC(it, TemperatureUnit.CELSIUS) }
                                    ?: "—",
                            )
                            InfoRow(
                                label = "华氏",
                                value = parsedTemperature
                                    ?.let { EnvironmentConverter.formatConvertedTemperatureC(it, TemperatureUnit.FAHRENHEIT) }
                                    ?: "—",
                            )
                            InfoRow(
                                label = "开尔文",
                                value = parsedTemperature
                                    ?.let { EnvironmentConverter.formatConvertedTemperatureC(it, TemperatureUnit.KELVIN) }
                                    ?: "—",
                            )
                            if (body.metrics.pressureHpa != null) {
                                Spacer(Modifier.height(12.dp))
                                DecimalInput(
                                    label = "输入气压（hPa）",
                                    value = pressureInput,
                                    onValueChange = { pressureInput = it },
                                )
                                val hpa = EnvironmentConverter.parsePositiveDecimal(pressureInput)
                                InfoRow("百帕", hpa?.let { "${formatValue(it, 1)} hPa" } ?: "—")
                                InfoRow("千帕", hpa?.let { "${formatValue(EnvironmentConverter.hpaToKpa(it), 2)} kPa" } ?: "—")
                                InfoRow("巴", hpa?.let { "${formatValue(EnvironmentConverter.hpaToBar(it), 3)} bar" } ?: "—")
                                InfoRow("标准大气压", hpa?.let { "${formatValue(EnvironmentConverter.hpaToAtm(it), 3)} atm" } ?: "—")
                            }
                        }
                        "重力与重量" -> {
                            val gravity = body.surfaceGravityMps2
                            if (gravity != null && gravity > 0.0) {
                                DecimalInput(
                                    label = "输入地球重量（kg）",
                                    value = weightInput,
                                    onValueChange = { weightInput = it },
                                )
                                val earthKg = EnvironmentConverter.parsePositiveDecimal(weightInput)
                                val equivalent = earthKg?.let { EnvironmentConverter.equivalentWeightKg(it, gravity) }
                                InfoRow("等效称重", equivalent?.let { "${formatValue(it, 1)} kg" } ?: "—")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun GroupTitle(text: String) {
    val colors = LocalXinghouColors.current
    XinghouText(
        text = text,
        role = AdaptiveTextTokens.Kicker,
        color = colors.inkSecondary,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = LocalXinghouColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        XinghouText(
            text = label,
            role = AdaptiveTextTokens.RowLabel,
            color = colors.inkSecondary,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        XinghouText(
            text = value,
            role = AdaptiveTextTokens.RowLabel,
            color = colors.inkPrimary,
            textAlign = TextAlign.End,
            maxLines = 2,
            modifier = Modifier.weight(1.4f),
        )
    }
}

@Composable
private fun DecimalInput(
    label: String,
    value: String,
    allowNegative: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    val colors = LocalXinghouColors.current
    val pattern = if (allowNegative) SignedDecimalPattern else PositiveDecimalPattern
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)) {
        XinghouText(
            text = label,
            role = AdaptiveTextTokens.RowLabel,
            color = colors.inkSecondary,
            maxLines = 2,
        )
        BasicTextField(
            value = value,
            onValueChange = { updated ->
                if (updated.length <= 12 && updated.matches(pattern)) onValueChange(updated)
            },
            singleLine = true,
            textStyle = XinghouTypeScale.Body.copy(color = colors.inkPrimary),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (allowNegative) KeyboardType.Text else KeyboardType.Decimal,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LayoutTokens.touchTargetMin)
                .drawBehind {
                    val y = size.height - 1.dp.toPx()
                    drawLine(colors.hairlineStrong, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                },
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = LayoutTokens.touchTargetMin),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    innerTextField()
                }
            },
        )
    }
}

private fun initialNumber(value: Double): String = formatValue(value, 2)

private fun formatValue(value: Double, decimals: Int): String {
    val raw = String.format(Locale.US, "%.${decimals}f", value)
    return if (raw.contains('.')) raw.trimEnd('0').trimEnd('.') else raw
}
