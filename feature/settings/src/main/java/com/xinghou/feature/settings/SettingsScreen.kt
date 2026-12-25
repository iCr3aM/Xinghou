package com.xinghou.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.rememberHaptics
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.launch

/** 数据说明与设置页：编辑式分组、发丝分隔、单位行可切换。 */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    settingsRepository: SettingsRepository? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val unit by (settingsRepository?.observeTemperatureUnit()
        ?: remember { kotlinx.coroutines.flow.flowOf(TemperatureUnit.CELSIUS) })
        .collectAsStateWithLifecycle(initialValue = TemperatureUnit.CELSIUS)
    val attribution = remember(context) {
        runCatching {
            context.resources.openRawResource(R.raw.attribution).bufferedReader().useLines { it.toList() }
        }.getOrDefault(emptyList())
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LayoutTokens.touchTargetMin)
                .padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(LayoutTokens.touchTargetMin)
                    .xinghouClickable(onClick = onBack, contentDescription = "返回"),
                contentAlignment = Alignment.CenterStart,
            ) {
                ObservatoryGlyph(ObservatoryIcon.BACK, Modifier.size(22.dp), color = colors.inkPrimary)
            }
            Text(
                text = "数据说明",
                color = colors.inkPrimary,
                style = XinghouTypeScale.PageTitle,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(
                start = LayoutTokens.pageHorizontalPadding,
                end = LayoutTokens.pageHorizontalPadding,
                top = 16.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(LayoutTokens.cardSpacing),
        ) {
            item(key = "data") {
                EditorialGroup(title = "数据来源") {
                    InfoRow("气候数据", "星候离线气候数据 v2.0")
                    InfoRow("地球参考", "内置离线气候引擎与本地观测资料")
                    InfoRow("资料归属", "NASA、USGS、IAU、PDS，版权归原机构")
                }
            }
            item(key = "prefs") {
                EditorialGroup(title = "单位与偏好") {
                    SettingRow(
                        label = "温度单位",
                        value = unitLabel(unit),
                        onClick = {
                            val next = unit.toggled()
                            haptics.tick()
                            scope.launch { settingsRepository?.setTemperatureUnit(next) }
                        },
                        contentDescription = "温度单位，当前 ${unitLabel(unit)}，点击切换",
                    )
                    SettingRow(
                        label = "动效",
                        value = "跟随系统设置",
                        onClick = null,
                        contentDescription = "动效跟随系统设置",
                    )
                }
            }
            item(key = "credits") {
                EditorialGroup(title = "场景素材与许可") {
                    Text(
                        text = "离线素材署名与许可见下，完整清单与 SHA-256 随数据包登记。",
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Caption,
                        modifier = Modifier.padding(vertical = LayoutTokens.rowGap),
                    )
                    attribution.forEach { line ->
                        CreditRow(line)
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    val colors = LocalXinghouColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = colors.inkSecondary,
            style = XinghouTypeScale.Kicker,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Hairline(color = colors.hairlineStrong)
        content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = LocalXinghouColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            color = colors.inkPrimary,
            style = XinghouTypeScale.Body,
            modifier = Modifier.weight(0.32f),
        )
        Spacer(Modifier.size(LayoutTokens.rowGap))
        Text(
            text = value,
            color = colors.inkSecondary,
            style = XinghouTypeScale.Body,
            modifier = Modifier.weight(0.68f),
        )
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
    onClick: (() -> Unit)?,
    contentDescription: String? = null,
) {
    val colors = LocalXinghouColors.current
    val base = Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
    val rowModifier = (if (onClick != null) {
        base.xinghouClickable(onClick = onClick, contentDescription = contentDescription)
    } else {
        base
    }).padding(vertical = LayoutTokens.rowGap)
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Text(
            text = label,
            color = colors.inkPrimary,
            style = XinghouTypeScale.Body,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.size(LayoutTokens.rowGap))
        Text(
            text = value,
            color = if (onClick != null) colors.accentFunctional else colors.inkSecondary,
            style = XinghouTypeScale.Body,
            textAlign = TextAlign.End,
            maxLines = 2,
        )
    }
}

@Composable
private fun CreditRow(text: String) {
    val colors = LocalXinghouColors.current
    Text(
        text = text,
        color = colors.inkSecondary,
        style = XinghouTypeScale.Caption,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = LayoutTokens.rowGap),
    )
}

private fun unitLabel(unit: TemperatureUnit): String = when (unit) {
    TemperatureUnit.CELSIUS -> "°C"
    TemperatureUnit.FAHRENHEIT -> "°F"
    TemperatureUnit.KELVIN -> "K"
}
