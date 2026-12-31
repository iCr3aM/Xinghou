package com.xinghou.core.domain.destinations

import kotlin.math.floor
import kotlin.math.max

/**
 * 横滑位置驱动的左右页可见度：左页（旧页）先淡出、中段由背景渐变桥接、右页（新页）后淡入。
 * 权重是 [spatialT]（视口在左右页之间的位置进度）的纯位置函数，不携带滑动方向：
 * 前进翻转（fraction 0→+0.5→翻页 -0.5→0）与后拉回翻在翻转点前后取值连续，
 * 双向滑动均无角色反转与 alpha 阶跃。
 */
data class SwipeLayers(
    val leftFade: Float,
    val rightFade: Float,
    val bridgeBlur: Float,
)

/**
 * 横滑帧几何：把 `currentPage + offsetFraction` 归一为左右页与连续位置 [spatialT]。
 * [spatialT] 是位置量 ∈ [0,1]，在 ±0.5 翻转点前后取值连续（0.5→0.5）。
 * 符号契约与 Compose Pager 平台一致（androidx `getOffsetDistanceInPages` 算例锚定）：
 * 正 `currentPageOffsetFraction` = 滑向下一页。
 */
data class SwipeFrame(
    val leftPage: Int,
    val rightPage: Int,
    val spatialT: Float,
)

/**
 * 停稳后若页面仍残留任意非零水平偏移，必须瞬时归零，避免「未滑动但位置自己变了」。
 * 拖动进行中绝不强拽页面。
 */
fun shouldSnapOffset(
    pageOffsetFraction: Float,
    isScrollInProgress: Boolean,
    threshold: Float = 0.0005f,
): Boolean {
    val absOffset = kotlin.math.abs(pageOffsetFraction)
    return !isScrollInProgress && absOffset > threshold
}

/** 覆盖层/GL 暂停判定：拖动中或仍存在空闲残留偏移都视为处于横滑覆盖态。 */
fun isPagerCovered(
    pageOffsetFraction: Float,
    isScrollInProgress: Boolean,
    threshold: Float = 0.0005f,
): Boolean = isScrollInProgress || kotlin.math.abs(pageOffsetFraction) > threshold

/** 场景过渡或拖动进行中，禁止外部选中触发 animateScrollToPage 与缩放过渡打架。 */
fun allowAnimatedExternalScroll(transitionActive: Boolean, isScrollInProgress: Boolean): Boolean =
    !transitionActive && !isScrollInProgress

/** 统一计算左右页与连续位置进度，供背景与前景层共用；纯位置函数，与滑动方向解耦。 */
fun swipeFrame(currentPage: Int, offsetFraction: Float, pageCount: Int): SwipeFrame {
    val last = (pageCount - 1).coerceAtLeast(0)
    val page = currentPage.coerceIn(0, last)
    val fraction = offsetFraction.coerceIn(-0.5f, 0.5f)
    val continuous = (page + fraction).coerceIn(0f, last.toFloat())
    val left = floor(continuous).toInt().coerceIn(0, last)
    val right = (left + 1).coerceAtMost(last)
    val spatialT = (continuous - left).coerceIn(0f, 1f)
    return SwipeFrame(leftPage = left, rightPage = right, spatialT = spatialT)
}

/**
 * 按小米「先淡出、后淡入」结构计算位置权重：左页 [0,0.45] 淡出、右页 [0.55,1] 淡入，
 * 中点由 bridgeBlur 承接消除硬竖缝；t=0.5（翻转点）附近左右页权重连续，无阶跃。
 */
fun swipeLayers(spatialT: Float): SwipeLayers {
    val t = spatialT.coerceIn(0f, 1f)
    val out = (t / 0.45f).coerceIn(0f, 1f)
    val leftFade = 1f - out * out * (3f - 2f * out)
    val inn = ((t - 0.55f) / 0.45f).coerceIn(0f, 1f)
    val rightFade = inn * inn * (3f - 2f * inn)
    return SwipeLayers(
        leftFade = leftFade,
        rightFade = rightFade,
        bridgeBlur = (1f - max(leftFade, rightFade)).coerceIn(0f, 1f),
    )
}
