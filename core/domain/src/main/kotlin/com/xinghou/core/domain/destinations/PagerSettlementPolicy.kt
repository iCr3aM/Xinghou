package com.xinghou.core.domain.destinations

import kotlin.math.floor

/** 横滑两段层次淡变权重：旧天气按层淡出、新天气按层淡入，中间由背景渐变桥接。 */
data class SwipeLayers(
    val oldFade: Float,
    val newFade: Float,
    val bridgeBlur: Float,
)

/**
 * 横滑帧几何与方向：把 `currentPage + offsetFraction` 归一为
 * 左右页空间位置与「旧页淡出 / 新页淡入」进度；向右滑回上一页时正确反转角色。
 */
data class SwipeFrame(
    val leftPage: Int,
    val rightPage: Int,
    val spatialT: Float,
    val outgoingPage: Int,
    val incomingPage: Int,
    val progress: Float,
    /** -1 = 滑向下一页（内容左移），+1 = 滑回上一页（内容右移）。 */
    val direction: Float,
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

/** 按小米「先淡出、后淡入」结构计算两段权重；中点由 bridgeBlur 承接，消除硬竖缝。 */
fun swipeLayers(offsetFraction: Float): SwipeLayers {
    val p = offsetFraction.coerceIn(0f, 1f)
    val out = (p / 0.48f).coerceIn(0f, 1f)
    val oldFade = 1f - out * out * (3f - 2f * out)
    val inn = ((p - 0.42f) / 0.58f).coerceIn(0f, 1f)
    val newFade = inn * inn * (3f - 2f * inn)
    return SwipeLayers(
        oldFade = oldFade,
        newFade = newFade,
        bridgeBlur = (1f - kotlin.math.max(oldFade, newFade)).coerceIn(0f, 1f),
    )
}

/** 统一计算左右页与方向感知的出入页/进度，供背景与前景层共用，保证双向横滑一致。 */
fun swipeFrame(currentPage: Int, offsetFraction: Float, pageCount: Int): SwipeFrame {
    val last = (pageCount - 1).coerceAtLeast(0)
    val page = currentPage.coerceIn(0, last)
    val fraction = offsetFraction.coerceIn(-0.5f, 0.5f)
    val continuous = (page + fraction).coerceIn(0f, last.toFloat())
    val left = floor(continuous).toInt().coerceIn(0, last)
    val right = (left + 1).coerceAtMost(last)
    val spatialT = (continuous - left).coerceIn(0f, 1f)
    // offsetFraction >= 0 表示滑向下一页：左页(current)是旧页；负值表示滑回上一页：右页(current)是旧页。
    val toNext = fraction >= 0f || left == last
    return if (toNext) {
        SwipeFrame(left, right, spatialT, outgoingPage = left, incomingPage = right, progress = spatialT, direction = -1f)
    } else {
        SwipeFrame(left, right, spatialT, outgoingPage = right, incomingPage = left, progress = 1f - spatialT, direction = 1f)
    }
}
