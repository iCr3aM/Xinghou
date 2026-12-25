package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DockIcon { LIST, PLUS }

private const val MaxVisibleDots = 7

/** 底部控制层三件套：管理、圆点分页、添加；分页指示随跟手偏移连续插值。 */
@Composable
fun FloatingDock(
    pageCount: Int,
    currentPage: Int,
    onManageClick: () -> Unit,
    onAddClick: () -> Unit,
    onNextClick: () -> Unit,
    modifier: Modifier = Modifier,
    pageOffsetFraction: () -> Float = { 0f },
) {
    Box(
        modifier = modifier.fillMaxWidth().padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = LayoutTokens.dockMaxWidth)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockCircle(icon = DockIcon.LIST, label = "目的地管理", onClick = onManageClick)
            PageIndicator(
                pageCount = pageCount,
                currentPage = currentPage,
                pageOffsetFraction = pageOffsetFraction,
                onClick = onNextClick,
            )
            DockCircle(icon = DockIcon.PLUS, label = "添加目的地", onClick = onAddClick)
        }
    }
}

@Composable
private fun PageIndicator(
    pageCount: Int,
    currentPage: Int,
    pageOffsetFraction: () -> Float,
    onClick: () -> Unit,
) {
    val colors = LocalXinghouColors.current
    val safeCount = pageCount.coerceAtLeast(1)
    val safeCurrent = currentPage.coerceIn(0, safeCount - 1)
    val fraction = pageOffsetFraction().coerceIn(-0.5f, 0.5f)
    val continuousPage = (safeCurrent + fraction).coerceIn(0f, (safeCount - 1).toFloat())
    val anchor = continuousPage.roundToInt().coerceIn(0, safeCount - 1)
    val visibleCount = minOf(MaxVisibleDots, safeCount)
    val windowStart = (anchor - visibleCount / 2)
        .coerceIn(0, (safeCount - visibleCount).coerceAtLeast(0))
    val inactiveDot = colors.inkTertiary.copy(alpha = 0.55f)
    val interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Row(
        modifier = Modifier
            .height(ComponentTokens.Dock.pillHeight)
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(ShapeTokens.Full)
            .background(colors.control.copy(alpha = 0.88f))
            .border(1.dp, colors.hairlineStrong, ShapeTokens.Full)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.tick()
                    onClick()
                },
            )
            .semantics {
                contentDescription = "第 ${safeCurrent + 1} 个目的地，共 $safeCount 个，点击切换到下一个"
            }
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        repeat(visibleCount) { offset ->
            val index = windowStart + offset
            val proximity = (1f - abs(continuousPage - index)).coerceIn(0f, 1f)
            val dotWidth = ComponentTokens.Dock.dotWidth +
                (ComponentTokens.Dock.dotActiveWidth - ComponentTokens.Dock.dotWidth) * proximity
            val dotColor = lerp(inactiveDot, colors.accentFunctional, proximity)
            Box(
                modifier = Modifier
                    .height(ComponentTokens.Dock.dotHeight)
                    .width(dotWidth)
                    .clip(ShapeTokens.Full)
                    .background(dotColor),
            )
        }
    }
}

@Composable
private fun DockCircle(icon: DockIcon, label: String, onClick: () -> Unit) {
    val colors = LocalXinghouColors.current
    var interaction = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()
    Box(
        modifier = Modifier
            .size(ComponentTokens.Dock.buttonSize)
            .pressScale(interaction, pressedScale = 0.92f)
            .clip(CircleShape)
            .background(colors.control.copy(alpha = 0.88f))
            .border(1.dp, colors.hairlineStrong, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = {
                    haptics.press()
                    onClick()
                },
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val stroke = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (icon) {
                DockIcon.LIST -> {
                    listOf(0.30f, 0.50f, 0.70f).forEach { y ->
                        drawLine(colors.inkPrimary, Offset(size.width * 0.18f, size.height * y), Offset(size.width * 0.40f, size.height * y), strokeWidth = stroke.width, cap = StrokeCap.Round)
                        drawLine(colors.inkPrimary, Offset(size.width * 0.52f, size.height * y), Offset(size.width * 0.82f, size.height * y), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    }
                }
                DockIcon.PLUS -> {
                    val path = Path().apply {
                        moveTo(size.width * 0.5f, size.height * 0.18f)
                        lineTo(size.width * 0.5f, size.height * 0.82f)
                        moveTo(size.width * 0.18f, size.height * 0.5f)
                        lineTo(size.width * 0.82f, size.height * 0.5f)
                    }
                    drawPath(path, colors.inkPrimary, style = stroke)
                }
            }
        }
    }
}
