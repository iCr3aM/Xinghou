package com.xinghou.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlin.math.max

/** 计算文本宽度（em）：中文/全角按 1em，数字与拉丁字母按约 0.55em，用于按可用宽度自适应字号。 */
fun textWidthEm(text: String): Float {
    var width = 0f
    for (ch in text) {
        width += when {
            ch == ' ' -> 0.32f
            ch.code >= 0x2E80 -> 1.0f
            ch in ".,:;'|!il" -> 0.32f
            ch == '−' || ch == '-' || ch == '+' -> 0.60f
            ch == '°' -> 0.45f
            ch.isUpperCase() -> 0.68f
            ch.isDigit() -> 0.58f
            else -> 0.55f
        }
    }
    return width
}

/**
 * 计算单行文本在 [maxWidth] 内不截断的最大字号（sp）。
 * 会考虑系统字体缩放（fontScale），保证 320dp 宽与 200% 字体下也不溢出。
 */
fun fitSp(
    text: String,
    maxWidthDp: Float,
    maxSp: Float,
    minSp: Float,
    fontScale: Float,
): Float {
    val units = max(textWidthEm(text), 0.5f)
    val fit = maxWidthDp / (units * fontScale.coerceAtLeast(1f)) * 0.98f
    return fit.coerceIn(minSp, maxSp)
}

@Composable
fun autoFitSp(
    text: String,
    maxWidth: Dp,
    maxSp: Float,
    minSp: Float,
): Float = fitSp(
    text = text,
    maxWidthDp = maxWidth.value,
    maxSp = maxSp,
    minSp = minSp,
    fontScale = LocalDensity.current.fontScale,
)
