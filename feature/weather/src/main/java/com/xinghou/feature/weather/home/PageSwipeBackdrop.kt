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
import androidx.compose.ui.unit.IntSize
import com.xinghou.core.domain.destinations.swipeFrame
import com.xinghou.core.domain.destinations.swipeLayers
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.drawImagePanCover
import kotlin.math.roundToInt

private const val SWIPE_BACKDROP_ZOOM = 1.18f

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
    heroFraction: Float = 0.62f,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val cover = coverAlpha().coerceIn(0f, 1f)
        if (cover <= 0.001f || pages.isEmpty() || pagePlans.isEmpty()) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val frame = swipeFrame(
            currentPage = pagerState.currentPage,
            offsetFraction = pagerState.currentPageOffsetFraction,
            pageCount = pages.size,
        )
        val planLeft = pagePlans.getOrNull(frame.leftPage) ?: return@Canvas
        val planRight = pagePlans.getOrNull(frame.rightPage) ?: planLeft
        val t = frame.spatialT

        // 底部内容色渐变随拖动连续插值，与 Shader scrim / 首页底层保持一致。
        val top = lerp(Color(planLeft.contentTopArgb), Color(planRight.contentTopArgb), t)
        val mid = lerp(Color(planLeft.contentMidArgb), Color(planRight.contentMidArgb), t)
        val bottom = lerp(Color(planLeft.contentBottomArgb), Color(planRight.contentBottomArgb), t)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(0f to top, 0.5f to mid, 1f to bottom),
                startY = 0f,
                endY = h,
            ),
            size = size,
            alpha = cover,
        )

        val dstWidth = w.roundToInt().coerceAtLeast(1)
        val dstHeight = h.roundToInt().coerceAtLeast(1)
        // 小米式两段淡变：旧天气先按层淡出，中段由同源背景渐变桥接，新天气后按层淡入；
        // 方向统一由 swipeFrame 处理，向右滑回上一页时新旧页角色正确反转。
        // 视差改用源窗口 pan（无负 dstOffset 越界），避免硬件合成竖向亮线。
        val layers = swipeLayers(frame.progress)
        val outgoing = snapshots[pages.getOrNull(frame.outgoingPage)?.id]
        if (outgoing != null && layers.oldFade > 0.001f) {
            drawImagePanCover(
                image = outgoing,
                dstSize = IntSize(dstWidth, dstHeight),
                pan = (frame.direction * frame.progress).coerceIn(-1f, 1f),
                zoom = SWIPE_BACKDROP_ZOOM,
                alpha = (cover * layers.oldFade).coerceIn(0f, 1f),
                filterQuality = FilterQuality.Medium,
            )
        }
        if (frame.incomingPage != frame.outgoingPage && frame.progress > 0.001f && layers.newFade > 0.001f) {
            val incoming = snapshots[pages.getOrNull(frame.incomingPage)?.id]
            if (incoming != null) {
                drawImagePanCover(
                    image = incoming,
                    dstSize = IntSize(dstWidth, dstHeight),
                    pan = (-frame.direction * (1f - frame.progress)).coerceIn(-1f, 1f),
                    zoom = SWIPE_BACKDROP_ZOOM,
                    alpha = (cover * layers.newFade).coerceIn(0f, 1f),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
        if (layers.bridgeBlur > 0.001f) {
            // 中段桥接：轻微柔化层遮盖两页交界，消除硬竖缝，保持中性背景色。
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(0f to top.copy(alpha = 0.32f), 0.5f to mid.copy(alpha = 0.24f), 1f to bottom.copy(alpha = 0.42f)),
                    startY = 0f,
                    endY = h,
                ),
                alpha = (cover * layers.bridgeBlur).coerceIn(0f, 1f),
            )
        }
        // hero 分界以下补不透明连续插值渐变：live GL 已是全出血一体场景（旧页场景 +
        // 新页 scrim），横滑中若靠定格帧透明区露出 live，内容底色会在停稳瞬间跳色，
        // 违背"整页背景按分页偏移连续插值"拍板；此层保证覆盖期内容底色连续，
        // 停稳后 cover 淡出交接给 GL 新页 scrim（同色系无缝）。
        val heroPx = (h * heroFraction.coerceIn(0.05f, 1f)).coerceIn(0f, h)
        if (heroPx < h - 1f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = arrayOf(0f to top, 0.5f to mid, 1f to bottom),
                    startY = 0f,
                    endY = h,
                ),
                topLeft = Offset(0f, heroPx),
                size = Size(w, h - heroPx),
            )
        }
    }
}
