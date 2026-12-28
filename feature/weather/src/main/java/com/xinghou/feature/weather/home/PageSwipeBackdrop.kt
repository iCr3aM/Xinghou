package com.xinghou.feature.weather.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.weatherscene.FramePlan
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * 横向切换跟手背景层：拖动期间用当前/相邻页的同源 GL 定格帧做横向位移+视差+交叉淡化，
 * 始终不透明覆盖旧 GL 场景，彻底消除页内静态回退淡入淡出造成的残留。
 * 所有 pager 状态与缓存读取只在 Canvas 绘制阶段进行，不触发 composition 重组。
 */
@Composable
internal fun PageSwipeBackdrop(
    pagerState: androidx.compose.foundation.pager.PagerState,
    pages: List<CelestialBody>,
    pagePlans: List<FramePlan>,
    snapshots: Map<String, ImageBitmap>,
    coverAlpha: () -> Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val cover = coverAlpha().coerceIn(0f, 1f)
        if (cover <= 0.001f || pages.isEmpty() || pagePlans.isEmpty()) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val last = pages.lastIndex
        val continuous = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
            .coerceIn(0f, last.toFloat())
        val a = floor(continuous).toInt().coerceIn(0, last)
        val b = (a + 1).coerceAtMost(last)
        val t = (continuous - a).coerceIn(0f, 1f)
        val planA = pagePlans.getOrNull(a) ?: return@Canvas
        val planB = pagePlans.getOrNull(b) ?: planA

        // 底部内容色渐变随拖动连续插值，与 Shader scrim / 首页底层保持一致。
        val top = lerp(Color(planA.contentTopArgb), Color(planB.contentTopArgb), t)
        val mid = lerp(Color(planA.contentMidArgb), Color(planB.contentMidArgb), t)
        val bottom = lerp(Color(planA.contentBottomArgb), Color(planB.contentBottomArgb), t)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(0f to top, 0.5f to mid, 1f to bottom),
                startY = 0f,
                endY = h,
            ),
            size = size,
            alpha = cover,
        )

        val overscan = w * 0.08f
        val dstWidth = (w + overscan * 2f).roundToInt().coerceAtLeast(1)
        val dstHeight = h.roundToInt().coerceAtLeast(1)
        val imageA = snapshots[pages[a].id]
        if (imageA != null) {
            val shiftA = (-t * overscan).roundToInt()
            drawImage(
                image = imageA,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(imageA.width, imageA.height),
                dstOffset = IntOffset((-overscan).roundToInt() + shiftA, 0),
                dstSize = IntSize(dstWidth, dstHeight),
                alpha = cover,
                filterQuality = FilterQuality.Medium,
            )
        }
        if (b != a && t > 0.001f) {
            val imageB = snapshots[pages[b].id]
            if (imageB != null) {
                val shiftB = ((1f - t) * overscan).roundToInt()
                drawImage(
                    image = imageB,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(imageB.width, imageB.height),
                    dstOffset = IntOffset((-overscan).roundToInt() + shiftB, 0),
                    dstSize = IntSize(dstWidth, dstHeight),
                    alpha = (cover * t).coerceIn(0f, 1f),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
    }
}
