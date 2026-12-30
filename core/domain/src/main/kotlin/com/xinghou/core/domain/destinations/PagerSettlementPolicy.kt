package com.xinghou.core.domain.destinations

/** 横滑两段层次淡变权重：旧天气按层淡出、新天气按层淡入，中间由背景渐变桥接。 */
data class SwipeLayers(
    val oldFade: Float,
    val newFade: Float,
    val bridgeBlur: Float,
)

/**
 * 停稳后若页面只残留极小水平偏移，必须瞬时归零，避免「未滑动但位置自己变了」。
 * 拖动进行中绝不强拽页面。
 */
fun shouldSnapOffset(
    pageOffsetFraction: Float,
    isScrollInProgress: Boolean,
    threshold: Float = 0.02f,
): Boolean {
    val absOffset = kotlin.math.abs(pageOffsetFraction)
    return !isScrollInProgress && absOffset > 0f && absOffset <= threshold
}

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
