package com.xinghou.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis

/** 页面不在前台、滚动中或 Sheet 打开时暂停图标循环；暂停时冻结当前相位，不跳回静止位。 */
val LocalGlyphMotionPaused = staticCompositionLocalOf { false }

/**
 * 图标相位偏移合成：静态 0 保持完整对齐；动效从 0 开启时在首 0.08 周期内平滑淡入错峰，
 * 避免关闭→开启瞬间从全对齐跳到错峰；返回值为 [0f, 1f) 区间。
 */
fun glyphPhaseOffset(base: Float, ordinal: Int): Float {
    if (base <= 0f) return 0f
    val t = (base / PHASE_OFFSET_FADE_CYCLES).coerceIn(0f, 1f)
    val fade = t * t
    val shifted = (base + ordinal * 0.113f * fade) % 1f
    return if (shifted < 0f) shifted + 1f else shifted
}

/** 错峰偏移从 0 平滑进入的周期窗口（6.4s 周期 ≈ 0.51s）。 */
const val PHASE_OFFSET_FADE_CYCLES: Float = 0.08f

/**
 * 单协程图标相位源：每个展示区块只创建一个实例，所有图标共享并在 draw 阶段读取。
 * 关闭动效（enabled=false）时相位归零并保持静态完整外观；
 * 仅暂停（滚动 / Sheet / 非当前页）时冻结当前相位，恢复后从冻结值继续，避免点击时图标跳一下。
 */
@Composable
fun rememberGlyphPhaseSource(periodMillis: Int, enabled: Boolean = true): () -> Float {
    val paused = LocalGlyphMotionPaused.current
    val active = enabled && !paused && periodMillis > 0
    val activeState = rememberUpdatedState(active)
    val enabledState = rememberUpdatedState(enabled && periodMillis > 0)
    val periodState = rememberUpdatedState(periodMillis.coerceAtLeast(1))
    val phaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(enabled, periodMillis) {
        if (!enabled || periodMillis <= 0) {
            phaseState.floatValue = 0f
        }
    }
    LaunchedEffect(active, periodMillis) {
        if (!active) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameMillis { now ->
                val delta = if (last == 0L) 0L else (now - last).coerceIn(0L, 50L)
                last = now
                phaseState.floatValue = (phaseState.floatValue + delta.toFloat() / periodState.value) % 1f
            }
        }
    }
    return remember { { if (enabledState.value) phaseState.floatValue else 0f } }
}
