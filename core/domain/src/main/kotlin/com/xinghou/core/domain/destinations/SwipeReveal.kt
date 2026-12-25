package com.xinghou.core.domain.destinations

/** 左滑松手后的吸附判定：速度优先，未过速度阈值时按展开比例判断。 */
fun settleReveal(
    currentPx: Float,
    revealWidthPx: Float,
    velocityPxPerSec: Float = 0f,
): Boolean {
    if (revealWidthPx <= 0f || !currentPx.isFinite() || !velocityPxPerSec.isFinite()) return false
    val fraction = (currentPx / revealWidthPx).coerceIn(0f, 1f)
    val flingThreshold = revealWidthPx * 3.5f
    return when {
        velocityPxPerSec >= flingThreshold -> true
        velocityPxPerSec <= -flingThreshold -> false
        else -> fraction >= 0.4f
    }
}
