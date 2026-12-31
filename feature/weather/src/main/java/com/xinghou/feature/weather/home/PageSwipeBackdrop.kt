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
 * 横向切换跟手背景层：拖动期间用左右页同源 GL 定格帧做位置视差+交叉淡化，
 * 始终不透明覆盖旧 GL 场景，彻底消除页内静态回退淡入淡出造成的残留。
 * 契约（R3 复核修正后）：
 * - 全部权重由位置驱动的 [swipeLayers] 派生，换页翻转点（spatialT=0.5）前后连续，无 alpha 阶跃；
 * - 位置视差：左页 pan=+t（内容左移出屏）、右页 pan=-(1-t)（内容右移入位），对双向滑动物理正确；
 * - zoom 随 cover 渐入渐出：起手/收尾 zoom≈1 与 live GL 对齐，无固定 1.18 过扫跳变；
 * - 所有绘制层（含底部内容渐变）统一乘 cover，淡出逐帧收敛到 0，末端无单帧硬切；
 * - 所有 pager 状态与缓存读取只在 Canvas 绘制阶段进行，不触发 composition 重组。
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
        val layers = swipeLayers(t)
        val zoom = 1f + (SWIPE_BACKDROP_ZOOM - 1f) * cover
        val leftSnapshot = snapshots[pages.getOrNull(frame.leftPage)?.id]
        if (leftSnapshot != null && layers.leftFade > 0.001f) {
            drawImagePanCover(
                image = leftSnapshot,
                dstSize = IntSize(dstWidth, dstHeight),
                pan = t.coerceIn(-1f, 1f),
                zoom = zoom,
                alpha = (cover * layers.leftFade).coerceIn(0f, 1f),
                filterQuality = FilterQuality.Medium,
            )
        }
        if (frame.rightPage != frame.leftPage && layers.rightFade > 0.001f) {
            val rightSnapshot = snapshots[pages.getOrNull(frame.rightPage)?.id]
            if (rightSnapshot != null) {
                drawImagePanCover(
                    image = rightSnapshot,
                    dstSize = IntSize(dstWidth, dstHeight),
                    pan = -(1f - t),
                    zoom = zoom,
                    alpha = (cover * layers.rightFade).coerceIn(0f, 1f),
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
        // 新页 scrim），横滑中若靠定格帧透明区露出 live，内容底色会在停稳瞬间跳色；
        // 此层保证覆盖期内容底色连续，停稳后 cover 淡出交接给 GL 新页 scrim（同色系无缝）。
        // 旧实现漏乘 cover，淡出末端整层单帧硬切；统一乘 cover 逐帧收敛。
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
                alpha = cover,
            )
        }
    }
}
