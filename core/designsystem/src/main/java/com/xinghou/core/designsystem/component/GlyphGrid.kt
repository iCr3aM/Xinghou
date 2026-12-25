package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp

/** 统一图标绘制规范：24 视图网格、主线条 1.75 / 重点 2、圆头圆角与尺寸阶梯。 */
object GlyphSpec {
    const val Viewport = 24f
    const val StrokePrimary = 1.75f
    const val StrokeEmphasis = 2f
    val sizeSmall = 16.dp
    val sizeCompact = 18.dp
    val sizeAction = 22.dp
    val sizeStandard = 24.dp
    val sizeAdvice = 28.dp
}

/** 在 24×24 逻辑网格内绘制并按实际尺寸等比缩放；线宽使用 GlyphSpec 常量。 */
@Composable
fun GlyphCanvas(modifier: Modifier = Modifier, content: DrawScope.() -> Unit) {
    Canvas(modifier = modifier) {
        val scale = size.minDimension / GlyphSpec.Viewport
        withTransform({ scale(scale, scale, pivot = Offset.Zero) }) {
            content()
        }
    }
}
