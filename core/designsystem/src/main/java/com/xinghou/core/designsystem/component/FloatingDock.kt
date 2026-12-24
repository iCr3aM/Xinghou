package com.xinghou.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.XinghouTokens

private enum class DockIcon { LIST, PLUS }

private const val MaxVisibleDots = 7

/**
 * 底部三件套：左侧目的地管理、右侧添加目的地、中央胶囊指示器
 * （小箭头 + 已添加目的地圆点，当前页圆点加宽高亮；点击切到下一个目的地）。
 */
@Composable
fun FloatingDock(
    pageCount: Int,
    currentPage: Int,
    onManageClick: () -> Unit,
    onAddClick: () -> Unit,
    onNextClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = XinghouTokens.DockHorizontalPadding, vertical = XinghouTokens.Space14),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DockCircle(icon = DockIcon.LIST, label = "目的地管理", onClick = onManageClick)
        PageIndicator(
            pageCount = pageCount,
            currentPage = currentPage,
            onClick = onNextClick,
        )
        DockCircle(icon = DockIcon.PLUS, label = "添加目的地", onClick = onAddClick)
    }
}

@Composable
private fun PageIndicator(
    pageCount: Int,
    currentPage: Int,
    onClick: () -> Unit,
) {
    val safeCount = pageCount.coerceAtLeast(1)
    val safeCurrent = currentPage.coerceIn(0, safeCount - 1)
    val visibleCount = minOf(MaxVisibleDots, safeCount)
    val windowStart = (safeCurrent - visibleCount / 2)
        .coerceIn(0, (safeCount - visibleCount).coerceAtLeast(0))
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .height(XinghouTokens.Space44)
            .pressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .border(XinghouTokens.Space1, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = "第 ${safeCurrent + 1} 个目的地，共 $safeCount 个，点击切换到下一个" }
            .padding(horizontal = XinghouTokens.Space14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(XinghouTokens.Space6),
    ) {
        Canvas(modifier = Modifier.size(width = XinghouTokens.Space8, height = XinghouTokens.Space12)) {
            val path = Path().apply {
                moveTo(size.width * 0.18f, size.height * 0.10f)
                lineTo(size.width * 0.82f, size.height * 0.5f)
                lineTo(size.width * 0.18f, size.height * 0.90f)
            }
            drawPath(
                path,
                color = XinghouTokens.TextPrimary.copy(alpha = 0.78f),
                style = Stroke(width = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(XinghouTokens.Space5),
        ) {
            repeat(visibleCount) { offset ->
                val index = windowStart + offset
                val active = index == safeCurrent
                val dotWidth by animateDpAsState(
                    targetValue = if (active) XinghouTokens.Space18 else XinghouTokens.Space6,
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
                    label = "dockDotWidth",
                )
                val dotColor by animateColorAsState(
                    targetValue = if (active) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.34f),
                    label = "dockDotColor",
                )
                Box(
                    modifier = Modifier
                        .height(XinghouTokens.Space6)
                        .width(dotWidth)
                        .clip(RoundedCornerShape(50))
                        .background(dotColor),
                )
            }
        }
    }
}

@Composable
private fun DockCircle(
    icon: DockIcon,
    label: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(XinghouTokens.Space52)
            .pressScale(interaction, pressedScale = 0.92f)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .border(XinghouTokens.Space1, Color.White.copy(alpha = 0.14f), CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(XinghouTokens.Space22)) {
            val stroke = Stroke(width = XinghouTokens.GlyphStrokeBold.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (icon) {
                DockIcon.LIST -> {
                    listOf(0.28f, 0.5f, 0.72f).forEach { y ->
                        drawLine(
                            XinghouTokens.TextPrimary,
                            Offset(size.width * 0.16f, size.height * y),
                            Offset(size.width * 0.84f, size.height * y),
                            strokeWidth = XinghouTokens.GlyphStrokeBold.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
                DockIcon.PLUS -> {
                    val path = Path().apply {
                        moveTo(size.width * 0.5f, size.height * 0.18f)
                        lineTo(size.width * 0.5f, size.height * 0.82f)
                        moveTo(size.width * 0.18f, size.height * 0.5f)
                        lineTo(size.width * 0.82f, size.height * 0.5f)
                    }
                    drawPath(path, XinghouTokens.TextPrimary, style = stroke)
                }
            }
        }
    }
}
