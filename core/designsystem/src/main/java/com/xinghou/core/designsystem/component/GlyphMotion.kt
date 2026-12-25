package com.xinghou.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis

/** 页面不在前台、滚动中或 Sheet 打开时暂停图标循环；暂停时相位归零保持静态完整外观。 */
val LocalGlyphMotionPaused = staticCompositionLocalOf { false }

/**
 * 图标相位偏移合成：仅当基准相位大于 0 时按序号错开，静态 0 保持完整对齐。
 * 返回值为 [0f, 1f) 区间。
 */
fun glyphPhaseOffset(base: Float, ordinal: Int): Float {
    if (base <= 0f) return 0f
    val shifted = (base + ordinal * 0.113f) % 1f
    return if (shifted < 0f) shifted + 1f else shifted
}

/**
 * 单协程图标相位源：每个展示区块只创建一个实例，所有图标共享并在 draw 阶段读取。
 * 关闭动效 / 暂停时协程停止且返回 0f，图标退化为静态完整外观。
 */
@Composable
fun rememberGlyphPhaseSource(periodMillis: Int, enabled: Boolean = true): () -> Float {
    val paused = LocalGlyphMotionPaused.current
    val active = enabled && !paused && periodMillis > 0
    val activeState = rememberUpdatedState(active)
    val periodState = rememberUpdatedState(periodMillis.coerceAtLeast(1))
    val phaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(active, periodMillis) {
        if (!active) {
            phaseState.floatValue = 0f
            return@LaunchedEffect
        }
        var last = 0L
        while (true) {
            withFrameMillis { now ->
                val delta = if (last == 0L) 0L else (now - last).coerceIn(0L, 50L)
                last = now
                phaseState.floatValue = (phaseState.floatValue + delta.toFloat() / periodState.value) % 1f
            }
        }
    }
    return remember { { if (activeState.value) phaseState.floatValue else 0f } }
}
