package com.xinghou.core.designsystem.scene

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer

/**
 * 只在自身图层内把内容向底部淡出，让 Hero 场景自然融进整页连续渐变，
 * 不在 Hero 底缘留下硬边；使用独立离屏图层避免 DstIn 影响下方背景。
 */
fun Modifier.fadeOutBottom(startFraction: Float = 0.58f, endFraction: Float = 1f): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val start = startFraction.coerceIn(0f, 0.95f)
            val end = endFraction.coerceIn(start + 0.01f, 1f)
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.Black,
                        start to Color.Black,
                        end to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                ),
                blendMode = BlendMode.DstIn,
            )
        }
