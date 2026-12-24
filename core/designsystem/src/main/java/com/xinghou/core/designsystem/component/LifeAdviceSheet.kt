package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xinghou.core.designsystem.theme.TabularNumbers
import com.xinghou.core.designsystem.theme.XinghouLineHeight
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.XinghouType
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.TemperatureUnit

/** 点开生活建议后的详情 Sheet：标题建议、原因与说明，以及未来三日的对应提醒。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LifeAdviceSheet(
    body: CelestialBody,
    advice: LifeAdvice,
    unit: TemperatureUnit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val days = body.forecast15.drop(1).take(3)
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
                .background(
                    Brush.verticalGradient(
                        listOf(palette.contentTop, palette.contentMid, palette.contentBottom),
                    ),
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = XinghouTokens.Space26),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(XinghouTokens.Space56)
                    .padding(horizontal = XinghouTokens.PageHorizontalPadding),
            ) {
                Text(
                    text = "生活建议",
                    color = XinghouTokens.TextPrimary,
                    fontSize = XinghouType.SheetTitle,
                    lineHeight = XinghouLineHeight.SheetTitle,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
                AdviceCloseButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = XinghouTokens.PageHorizontalPadding),
            ) {
                Column(modifier = Modifier.padding(start = XinghouTokens.Space8)) {
                Text(
                    text = "${body.condition}  ${TemperatureFormatter.formatBodyHigh(body, unit)} / ${TemperatureFormatter.formatBodyLow(body, unit)}",
                    color = palette.textSecondary,
                    fontSize = XinghouType.Compact,
                    lineHeight = XinghouLineHeight.Compact,
                    maxLines = 1,
                )
                Spacer(Modifier.height(XinghouTokens.Space8))
                Text(
                    text = advice.label,
                    color = XinghouTokens.TextPrimary,
                    fontSize = XinghouType.AdviceTitle,
                    lineHeight = XinghouLineHeight.AdviceTitle,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                if (advice.reason.isNotBlank()) {
                    Spacer(Modifier.height(XinghouTokens.Space6))
                    Text(
                        text = TemperatureFormatter.formatAdviceText(advice.reason, unit),
                        color = palette.textSecondary,
                        fontSize = XinghouType.Body,
                        lineHeight = XinghouLineHeight.Body,
                        maxLines = 2,
                    )
                }
                if (advice.detail.isNotBlank()) {
                    Spacer(Modifier.height(XinghouTokens.Space6))
                    Text(
                        text = TemperatureFormatter.formatAdviceText(advice.detail, unit),
                        color = palette.textSecondary,
                        fontSize = XinghouType.Secondary,
                        lineHeight = XinghouLineHeight.Compact,
                        maxLines = 3,
                    )
                }
                }
                Spacer(Modifier.height(XinghouTokens.Space18))
                val shape = RoundedCornerShape(XinghouTokens.SheetCardCorner)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = XinghouTokens.Space0)
                        .clip(shape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(XinghouTokens.Space1, Color.White.copy(alpha = 0.10f), shape)
                        .padding(horizontal = XinghouTokens.Space12, vertical = XinghouTokens.Space16),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        days.forEachIndexed { index, day ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = day.label,
                                    color = XinghouTokens.TextPrimary,
                                    fontSize = XinghouType.Body,
                                    lineHeight = XinghouLineHeight.SectionTitle,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.height(XinghouTokens.Space3))
                                Text(
                                    text = day.dateText,
                                    color = palette.textSecondary,
                                    fontSize = XinghouType.Micro,
                                    lineHeight = XinghouLineHeight.Micro,
                                    style = TabularNumbers,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.height(XinghouTokens.Space5))
                                Text(
                                    text = "${TemperatureFormatter.formatDayHigh(day, unit)}/${TemperatureFormatter.formatDayLow(day, unit)}",
                                    color = palette.textSecondary,
                                    fontSize = XinghouType.Secondary,
                                    lineHeight = XinghouLineHeight.Secondary,
                                    style = TabularNumbers,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.height(XinghouTokens.Space12))
                                AdviceGlyph(
                                    icon = advice.icon,
                                    modifier = Modifier.size(XinghouTokens.Space32),
                                )
                                Spacer(Modifier.height(XinghouTokens.Space10))
                                Text(
                                    text = dayAdviceLabel(day, advice, index, body.extremeTemperatureK != null),
                                    color = XinghouTokens.TextPrimary,
                                    fontSize = XinghouType.Secondary,
                                    lineHeight = XinghouLineHeight.Secondary,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun dayAdviceLabel(day: com.xinghou.core.model.ForecastDay, advice: LifeAdvice, index: Int, special: Boolean): String {
    val condition = day.condition
    val highC = day.highC
    val range = day.highC - day.lowC
    val labels = when {
        special -> listOf("防护出行", "观景窗口", "休整留意")
        condition.contains("雨") -> listOf("防雨出行", "防滑留意", "防雨出行")
        condition.contains("雪") -> listOf("防雪防滑", "防寒穿搭", "防雪防滑")
        highC <= -15 -> listOf("防寒穿搭", "保暖出行", "防寒穿搭")
        range >= 15 -> listOf("温差留意", "分层穿搭", "温差留意")
        highC >= 32 -> listOf("防晒补水", "遮阳出行", "补水休整")
        else -> listOf(advice.label, "轻装出行", "行程留意")
    }
    return labels[index % labels.size]
}

@Composable
private fun AdviceCloseButton(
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
