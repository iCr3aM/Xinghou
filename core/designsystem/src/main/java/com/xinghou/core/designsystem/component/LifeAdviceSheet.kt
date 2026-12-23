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
        scrimColor = Color(0x99080C1A),
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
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
                .padding(bottom = 26.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = XinghouTokens.PageHorizontalPadding),
            ) {
                Text(
                    text = "生活建议",
                    color = XinghouTokens.TextPrimary,
                    fontSize = XinghouType.SheetTitle,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.Center),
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
                Text(
                    text = "${body.condition}  ${TemperatureFormatter.format(body.highC, unit)} / ${TemperatureFormatter.format(body.lowC, unit)}",
                    color = palette.textSecondary,
                    fontSize = XinghouType.Compact,
                    maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = advice.label,
                    color = XinghouTokens.TextPrimary,
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                if (advice.reason.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = advice.reason,
                        color = palette.textSecondary,
                        fontSize = XinghouType.Body,
                        lineHeight = 20.sp,
                        maxLines = 2,
                    )
                }
                if (advice.detail.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = advice.detail,
                        color = palette.textSecondary,
                        fontSize = XinghouType.Secondary,
                        lineHeight = 18.sp,
                        maxLines = 3,
                    )
                }
                Spacer(Modifier.height(18.dp))
                val shape = RoundedCornerShape(28.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        days.forEach { day ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = day.label,
                                    color = XinghouTokens.TextPrimary,
                                    fontSize = XinghouType.Body,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = day.dateText,
                                    color = palette.textSecondary,
                                    fontSize = XinghouType.Micro,
                                    lineHeight = 14.sp,
                                    style = TabularNumbers,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = "${TemperatureFormatter.format(day.highC, unit)}/${TemperatureFormatter.format(day.lowC, unit)}",
                                    color = palette.textSecondary,
                                    fontSize = XinghouType.Secondary,
                                    lineHeight = 16.sp,
                                    style = TabularNumbers,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                )
                                Spacer(Modifier.height(12.dp))
                                AdviceGlyph(
                                    icon = advice.icon,
                                    modifier = Modifier.size(32.dp),
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = advice.label,
                                    color = XinghouTokens.TextPrimary,
                                    fontSize = XinghouType.Secondary,
                                    lineHeight = 16.sp,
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

@Composable
private fun AdviceCloseButton(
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
