package com.xinghou.core.weatherscene

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.roundToInt

/** 等比覆盖裁剪窗口（源图像素坐标），保证 src 宽高比与目标宽高比一致。 */
data class CoverCrop(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * 按 cover（等比撑满 + 居中/顶部锚点裁剪）计算源裁剪矩形。
 * [anchorY] = 0f 顶部对齐，0.5f 居中，1f 底部对齐。
 */
fun cropRectForAspect(
    srcW: Int,
    srcH: Int,
    dstW: Int,
    dstH: Int,
    anchorY: Float = 0.5f,
): CoverCrop? {
    if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) return null
    val scale = max(dstW.toFloat() / srcW.toFloat(), dstH.toFloat() / srcH.toFloat())
    val cropW = (dstW / scale).roundToInt().coerceIn(1, srcW)
    val cropH = (dstH / scale).roundToInt().coerceIn(1, srcH)
    val left = ((srcW - cropW) * 0.5f).roundToInt().coerceIn(0, srcW - cropW)
    val top = ((srcH - cropH) * anchorY.coerceIn(0f, 1f)).roundToInt().coerceIn(0, srcH - cropH)
    return CoverCrop(left, top, cropW, cropH)
}

/** 统一等比覆盖绘制：禁止把竖屏定格帧直接非等比拉伸进宽幅卡片/过渡矩形。 */
fun DrawScope.drawImageCover(
    image: ImageBitmap,
    dstOffset: IntOffset = IntOffset.Zero,
    dstSize: IntSize,
    anchorY: Float = 0.5f,
    alpha: Float = 1f,
    filterQuality: FilterQuality = FilterQuality.Medium,
    colorFilter: ColorFilter? = null,
) {
    if (dstSize.width <= 0 || dstSize.height <= 0) return
    val crop = cropRectForAspect(image.width, image.height, dstSize.width, dstSize.height, anchorY) ?: return
    drawImage(
        image = image,
        srcOffset = IntOffset(crop.left, crop.top),
        srcSize = IntSize(crop.width, crop.height),
        dstOffset = dstOffset,
        dstSize = dstSize,
        alpha = alpha,
        filterQuality = filterQuality,
        colorFilter = colorFilter,
    )
}
