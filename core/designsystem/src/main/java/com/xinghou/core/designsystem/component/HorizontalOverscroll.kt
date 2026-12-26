package com.xinghou.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/**
 * 内层横向滚动容器越界保护：把子滚动容器无法消费的剩余横向位移与惯性全部吃掉，
 * 避免手势在末端继续滑动时泄漏给外层整页分页容器造成整页拖动或误切目的地。
 */
class HorizontalOverscrollConnection : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.x != 0f) Offset(available.x, 0f) else Offset.Zero

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (available.x != 0f) Velocity(available.x, 0f) else Velocity.Zero
}

@Composable
fun rememberHorizontalOverscrollConnection(): HorizontalOverscrollConnection =
    remember { HorizontalOverscrollConnection() }
