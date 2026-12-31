package com.xinghou.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** 页面不在前台、滚动中或 Sheet 打开时暂停图标循环；暂停时冻结当前相位，不跳回静止位。 */
val LocalGlyphMotionPaused = staticCompositionLocalOf { false }

/**
 * 图标相位偏移合成：静态 0 保持完整对齐；动效从 0 开启时在首 0.08 周期内平滑淡入错峰，
 * 避免关闭→开启瞬间从全对齐跳到错峰；返回值为 [0f, 1f) 区间。
 */
fun glyphPhaseOffset(base: Float, ordinal: Int): Float {
    if (base <= 0f) return 0f
    val t = (base / PHASE_OFFSET_FADE_CYCLES).coerceIn(0f, 1f)
    // 仅淡入不足一圈的相位差，避免编号靠后的图标在启动时加速旋转好几圈。
    val fade = t * t * (3f - 2f * t)
    val stagger = (ordinal * 0.113f) % 1f
    val shifted = (base + stagger * fade) % 1f
    return if (shifted < 0f) shifted + 1f else shifted
}

/** 错峰偏移从 0 平滑进入的周期窗口（6.4s 周期 ≈ 0.51s）。 */
const val PHASE_OFFSET_FADE_CYCLES: Float = 0.08f

/**
 * 每个展示区块共享一个时钟，在 draw 阶段读取。仅首轮返回 [0,1)，之后返回 [1,2)，
 * 由 glyphPhaseOffset 统一规约至 [0,1)，不重复触发初始淡入。
 * 关闭动效（enabled=false）时相位归零并保持静态完整外观；
 * 仅暂停（滚动 / Sheet / 非当前页）时冻结当前相位，恢复后从冻结值继续，避免点击时图标跳一下。
 */
@Composable
fun rememberGlyphPhaseSource(
    periodMillis: Int,
    enabled: Boolean = true,
    hold: () -> Boolean = { false },
): () -> Float {
    val paused = LocalGlyphMotionPaused.current
    val active = enabled && !paused && periodMillis > 0
    val currentHold = rememberUpdatedState(hold)
    val enabledState = rememberUpdatedState(enabled && periodMillis > 0)
    val phaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(enabled, periodMillis) {
        if (!enabled || periodMillis <= 0) {
            phaseState.floatValue = 0f
        }
    }
    LaunchedEffect(active, periodMillis) {
        if (!active) return@LaunchedEffect
        // 只给装饰性小图标限频，绝不节流手势、吸附、场景或面板动画。
        // 起拖和惯性滚动期间取消帧请求。恢复重建时间基准，不追补暂停时长。
        snapshotFlow { currentHold.value() }.collectLatest { held ->
            if (held) return@collectLatest
            var last = withFrameMillis { it }
            while (true) {
                delay(26L)
                withFrameMillis { now ->
                    val elapsed = (now - last).coerceIn(0L, 80L)
                    last = now
                    val next = phaseState.floatValue + elapsed.toFloat() / periodMillis
                    phaseState.floatValue = if (next < 2f) next else 1f + next % 1f
                }
            }
        }
    }
    return remember { { if (enabledState.value) phaseState.floatValue else 0f } }
}
