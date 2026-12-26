package com.xinghou.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.Hairline
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.predictiveBackPage
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.MotionAnimatedContent
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.designsystem.theme.xinghouAnimateFloatAsState
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.launch

/** 数据说明与设置页：单位与偏好优先，数据来源精简，素材与许可收纳到独立子页。 */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    settingsRepository: SettingsRepository? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCredits by remember { mutableStateOf(false) }
    var publicExpanded by remember { mutableStateOf(false) }
    val unit by (settingsRepository?.observeTemperatureUnit()
        ?: remember { kotlinx.coroutines.flow.flowOf(TemperatureUnit.CELSIUS) })
        .collectAsStateWithLifecycle(initialValue = TemperatureUnit.CELSIUS)
    val attributionText = remember(context) {
        runCatching {
            context.resources.openRawResource(R.raw.attribution).bufferedReader().use { it.readText() }
        }.getOrDefault("")
    }
    val attributionGroups = remember(attributionText) { parseAttribution(attributionText) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .predictiveBackPage(enabled = !showCredits, onBack = onBack),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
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
                item(key = "prefs") {
                    EditorialGroup(title = "单位与偏好") {
                        SettingRow(
                            label = "温度单位",
                            value = unitLabel(unit),
                            onClick = {
                                val next = unit.toggled()
                                scope.launch { settingsRepository?.setTemperatureUnit(next) }
                            },
                            contentDescription = "温度单位，当前 ${unitLabel(unit)}，点击切换",
                        )
                        SettingRow(
                            label = "动效",
                            value = "跟随设备设置",
                            onClick = null,
                            contentDescription = "动效跟随设备设置",
                        )
                    }
                }
                item(key = "data") {
                    EditorialGroup(title = "数据来源") {
                        InfoRow("气候数据", "星候离线气候数据 v2.0")
                        InfoRow("资料归属", "NASA、USGS、IAU、PDS，版权归原机构")
                    }
                }
                item(key = "credits") {
                    EditorialGroup(title = "字体与数据许可") {
                        SettingRow(
                            label = "素材与许可",
                            value = "查看署名与许可",
                            onClick = { showCredits = true },
                            contentDescription = "查看素材与许可",
                        )
                    }
                }
            }
        }

        if (showCredits) {
            XinghouSheet(
                onDismissRequest = { showCredits = false },
                heightFraction = 0.88f,
                fillHeight = true,
            ) { dismiss ->
                Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    XinghouSheetHeader(
                        title = "素材与许可",
                        onClose = dismiss,
                        closeDescription = "关闭素材与许可",
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = LayoutTokens.pageHorizontalPadding),
                    ) {
                        SelectionContainer {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                CreditGroupTitle("素材与字体署名")
                                attributionGroups.required.forEach { line ->
                                    CreditRow(line)
                                }
                                if (attributionGroups.other.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    CreditGroupTitle("资料来源汇总")
                                    attributionGroups.other.forEach { line ->
                                        CreditRow(line)
                                    }
                                }
                            }
                        }
                        if (attributionGroups.publicItems.isNotEmpty()) {
                            val arrowDegrees by xinghouAnimateFloatAsState(
                                targetValue = if (publicExpanded) 180f else 0f,
                                animationSpec = MotionTokens.StateChange,
                                label = "publicCreditsArrow",
                            )
                            Spacer(Modifier.height(12.dp))
                            Hairline(color = colors.hairlineStrong)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = LayoutTokens.touchTargetMin)
                                    .xinghouClickable(
                                        onClick = { publicExpanded = !publicExpanded },
                                        pressedScale = 0.98f,
                                        contentDescription = if (publicExpanded) "收起完整素材署名" else "展开完整素材署名",
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (publicExpanded) {
                                        "收起完整素材署名"
                                    } else {
                                        "展开完整素材署名（${attributionGroups.publicItems.size} 项）"
                                    },
                                    color = colors.inkPrimary,
                                    style = XinghouTypeScale.Body,
                                    modifier = Modifier.weight(1f),
                                )
                                ObservatoryGlyph(
                                    icon = ObservatoryIcon.CHEVRON_DOWN,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .rotate(arrowDegrees),
                                    color = colors.inkSecondary,
                                )
                            }
                            if (publicExpanded) {
                                SelectionContainer {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        attributionGroups.publicItems.forEachIndexed { index, line ->
                                            CreditRow(line)
                                            if (index != attributionGroups.publicItems.lastIndex) {
                                                Hairline(color = colors.divider)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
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
        MotionAnimatedContent(
            targetState = value,
            label = "settingValue",
        ) { shown ->
            Text(
                text = shown,
                color = if (onClick != null) colors.accentFunctional else colors.inkSecondary,
                style = XinghouTypeScale.Body,
                textAlign = TextAlign.End,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun CreditGroupTitle(text: String) {
    val colors = LocalXinghouColors.current
    Text(
        text = text,
        color = colors.inkSecondary,
        style = XinghouTypeScale.Kicker,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

@Composable
private fun CreditRow(text: String) {
    val colors = LocalXinghouColors.current
    XinghouText(
        text = text,
        role = AdaptiveTextTokens.Caption,
        color = colors.inkSecondary,
        maxLines = Int.MAX_VALUE,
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
