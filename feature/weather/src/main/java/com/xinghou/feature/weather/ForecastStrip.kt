package com.xinghou.feature.weather

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.snapping.SnapLayoutInfoProvider
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.snapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** 逐时和日列用相同的、按真实像素对齐的起点吸附。曲线、图标和日期共用一个平移层。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ForecastStrip(
    state: LazyListState,
    count: Int,
    columnPx: Float,
    gapPx: Float,
    content: @Composable (FlingBehavior) -> Unit,
) {
    val motion = LocalMotionEnabled.current
    val limit = with(LocalDensity.current) { if (motion) 18.dp.toPx() else 0f }
    val scope = rememberCoroutineScope()
    val edge = remember(state, limit, scope) { ForecastEdge(scope, limit) }
    LaunchedEffect(state, edge) {
        // 手势取消（例如系统抢占）不一定收到 fling。
        snapshotFlow { state.isScrollInProgress }.collect { scrolling -> if (!scrolling) edge.release() }
    }
    val snap = remember(state, count, columnPx, gapPx) {
        val base = SnapLayoutInfoProvider(state, SnapPosition.Start)
        val step = columnPx + gapPx
        val clamped = object : SnapLayoutInfoProvider {
            private fun bounded(delta: Float): Float {
                val viewport = state.layoutInfo.viewportSize.width
                val maxScroll = (count * step - gapPx - viewport).coerceAtLeast(0f)
                val current = state.firstVisibleItemIndex * step + state.firstVisibleItemScrollOffset
                return (current + delta).coerceIn(0f, maxScroll) - current
            }

            override fun calculateSnapOffset(velocity: Float) = bounded(base.calculateSnapOffset(velocity))

            override fun calculateApproachOffset(velocity: Float, decayOffset: Float) =
                bounded(base.calculateApproachOffset(velocity, decayOffset))
        }
        snapFlingBehavior(
            snapLayoutInfoProvider = clamped,
            decayAnimationSpec = exponentialDecay<Float>(),
            snapAnimationSpec = MotionTokens.Follow.forecastSnap,
        )
    }
    // 仅禁用这两条预报带的系统 stretch；不能在已有位移上再拉伸文字。
    CompositionLocalProvider(LocalOverscrollConfiguration provides null) {
        Box(Modifier.clipToBounds().nestedScroll(edge)) {
            Box(Modifier.graphicsLayer { translationX = edge.offset }) { content(snap) }
        }
    }
}

/** 只接管列表未消费的水平余量，不保存越界的原始拖距，反向时不必拖回整段空行程。 */
private class ForecastEdge(private val scope: CoroutineScope, private val limit: Float) : NestedScrollConnection {
    var offset by mutableFloatStateOf(0f)
        private set
    private var returning: Job? = null

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.x == 0f || offset == 0f) return Offset.Zero
        returning?.cancel()
        if (available.x * offset >= 0f) return Offset.Zero
        val used = sign(available.x) * minOf(abs(offset), abs(available.x))
        offset += used
        return Offset(used, 0f)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val dx = available.x
        if (dx == 0f) return Offset.Zero
        if (source == NestedScrollSource.UserInput && limit > 0f) {
            returning?.cancel()
            val room = (limit - abs(offset)).coerceAtLeast(0f)
            offset += sign(dx) * room * (1f - exp(-0.42f * abs(dx) / limit))
        }
        return Offset(dx, 0f)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val outward = offset * available.x > 0f
        release()
        return if (outward) Velocity(available.x, 0f) else Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(available.x, 0f)

    fun release() {
        if (offset == 0f || returning?.isActive == true) return
        returning = scope.launch {
            animate(offset, 0f, animationSpec = MotionTokens.Follow.forecastEdgeReturn) { x, _ -> offset = x }
            offset = 0f
        }
    }
}
