package com.xinghou.core.designsystem.component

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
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

/** 底部控制层三件套：管理、圆点分页、添加；分页指示的跟手偏移在绘制期读取（拖动不重组），页码变化仅重组指示条。 */
@Composable
fun FloatingDock(
    pageCount: Int,
    currentPage: () -> Int,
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
                .padding(horizontal = 16.dp)
                .graphicsLayer {
                    val distance = abs(pageOffsetFraction()).coerceIn(0f, 1f)
                    val scale = 1f - 0.04f * distance
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - 0.10f * distance
                    translationY = -2.dp.toPx() * distance
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DockCircle(icon = DockIcon.LIST, label = "目的地管理", tag = "dock_manage", onClick = onManageClick)
            PageIndicator(
                pageCount = pageCount,
                currentPage = currentPage,
                pageOffsetFraction = pageOffsetFraction,
                onClick = onNextClick,
            )
            DockCircle(icon = DockIcon.PLUS, label = "添加目的地", tag = "dock_add", onClick = onAddClick)
        }
    }
}

@Composable
private fun PageIndicator(
    pageCount: Int,
    currentPage: () -> Int,
    pageOffsetFraction: () -> Float,
    onClick: () -> Unit,
) {
    val colors = LocalXinghouColors.current
    val safeCount = pageCount.coerceAtLeast(1)
    val safeCurrent = currentPage().coerceIn(0, safeCount - 1)
    val visibleCount = minOf(MaxVisibleDots, safeCount)
    val inactiveDot = colors.inkTertiary.copy(alpha = 0.55f)
    val activeDot = colors.accentFunctional
    val slotWidth = ComponentTokens.Dock.dotActiveWidth
    val gapWidth = 4.dp
    val dotsWidth = slotWidth * visibleCount + gapWidth * (visibleCount - 1)
    Row(
        modifier = Modifier
            .height(ComponentTokens.Dock.pillHeight)
            .testTag("dock_indicator")
            .clip(ShapeTokens.Full)
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors.control.copy(alpha = 0.66f),
                        colors.control.copy(alpha = 0.84f),
                    ),
                ),
            )
            .border(1.dp, colors.inkPrimary.copy(alpha = 0.12f), ShapeTokens.Full)
            .xinghouClickable(
                onClick = onClick,
                pressedScale = 0.96f,
                contentDescription = "第 ${safeCurrent + 1} 个目的地，共 $safeCount 个，点击切换到下一个",
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(dotsWidth)
                .height(ComponentTokens.Dock.dotHeight)
                .drawBehind {
                    val fraction = pageOffsetFraction().coerceIn(-0.5f, 0.5f)
                    val continuousPage = (safeCurrent + fraction).coerceIn(0f, (safeCount - 1).toFloat())
                    val anchor = continuousPage.roundToInt().coerceIn(0, safeCount - 1)
                    val windowStart = (anchor - visibleCount / 2)
                        .coerceIn(0, (safeCount - visibleCount).coerceAtLeast(0))
                    val slotPx = slotWidth.toPx()
                    val gapPx = gapWidth.toPx()
                    val minDot = ComponentTokens.Dock.dotWidth.toPx()
                    val maxDot = ComponentTokens.Dock.dotActiveWidth.toPx()
                    val dotH = ComponentTokens.Dock.dotHeight.toPx()
                    repeat(visibleCount) { offset ->
                        val index = windowStart + offset
                        val proximity = (1f - abs(continuousPage - index)).coerceIn(0f, 1f)
                        val dotWidth = minDot + (maxDot - minDot) * proximity
                        val centerX = offset * (slotPx + gapPx) + slotPx / 2f
                        drawRoundRect(
                            color = lerp(inactiveDot, activeDot, proximity),
                            topLeft = Offset(centerX - dotWidth / 2f, 0f),
                            size = Size(dotWidth, dotH),
                            cornerRadius = CornerRadius(dotH / 2f, dotH / 2f),
                        )
                    }
                },
        )
    }
}

@Composable
private fun DockCircle(icon: DockIcon, label: String, tag: String, onClick: () -> Unit) {
    val colors = LocalXinghouColors.current
    Box(
        modifier = Modifier
            .size(ComponentTokens.Dock.buttonSize)
            .testTag(tag)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors.control.copy(alpha = 0.66f),
                        colors.control.copy(alpha = 0.84f),
                    ),
                ),
            )
            .border(1.dp, colors.inkPrimary.copy(alpha = 0.12f), CircleShape)
            .xinghouClickable(onClick = onClick, pressedScale = 0.92f, contentDescription = label),
        contentAlignment = Alignment.Center,
    ) {
        GlyphCanvas(modifier = Modifier.size(GlyphSpec.sizeAction)) {
            val stroke = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (icon) {
                DockIcon.LIST -> {
                    listOf(7.2f, 12f, 16.8f).forEach { y ->
                        drawLine(colors.inkPrimary, Offset(4.3f, y), Offset(9.1f, y), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                        drawLine(colors.inkPrimary, Offset(12.5f, y), Offset(19.7f, y), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                    }
                }
                DockIcon.PLUS -> {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(12f, 4.3f)
                        lineTo(12f, 19.7f)
                        moveTo(4.3f, 12f)
                        lineTo(19.7f, 12f)
                    }
                    drawPath(path, colors.inkPrimary, style = stroke)
                }
            }
        }
    }
}
