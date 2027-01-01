package com.xinghou.core.weatherscene

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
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

/**
 * 平移 + 轻微放大的等比覆盖源窗口：始终画到目标矩形内部（不使用负 dstOffset 过扫描），
 * 规避硬件合成在 RenderNode 越界裁切处产生竖向亮线/接缝。
 * [pan] ∈ [-1, 1]：正数表示采样窗口向右移动（画面内容相对向左移动）；
 * [zoom] >= 1 提供平移余量，pan = ±1 时吃满全部余量。
 */
fun panCoverCrop(
    srcW: Int,
    srcH: Int,
    dstW: Int,
    dstH: Int,
    pan: Float = 0f,
    zoom: Float = 1f,
    anchorY: Float = 0.5f,
): CoverCrop? {
    if (srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) return null
    val base = cropRectForAspect(srcW, srcH, dstW, dstH, anchorY) ?: return null
    val z = zoom.coerceAtLeast(1f)
    if (z <= 1.001f) return base
    val cropW = (base.width / z).roundToInt().coerceIn(1, base.width)
    val cropH = (base.height / z).roundToInt().coerceIn(1, base.height)
    val rangeX = base.width - cropW
    val rangeY = base.height - cropH
    val offsetX = (((pan.coerceIn(-1f, 1f) + 1f) * 0.5f) * rangeX).roundToInt().coerceIn(0, rangeX)
    val offsetY = (rangeY * anchorY.coerceIn(0f, 1f)).roundToInt().coerceIn(0, rangeY)
    return CoverCrop(base.left + offsetX, base.top + offsetY, cropW, cropH)
}

/** 以源窗口平移到 dst 全幅的方式绘制 cover 图，无越界 dstOffset，可安全用于 RenderNode 内。 */
fun DrawScope.drawImagePanCover(
    image: ImageBitmap,
    dstSize: IntSize,
    pan: Float = 0f,
    zoom: Float = 1f,
    anchorY: Float = 0.5f,
    continuousPan: Boolean = false,
    colorFilter: ColorFilter? = null,
    alpha: Float = 1f,
    filterQuality: FilterQuality = FilterQuality.Medium,
) {
    if (dstSize.width <= 0 || dstSize.height <= 0) return
    val crop = panCoverCrop(image.width, image.height, dstSize.width, dstSize.height, pan, zoom, anchorY) ?: return
    if (continuousPan && crop.width + 2 <= image.width) {
        // 360px 云幕的整像素平移会放大成屏幕数像素的顿挫。两侧留采样余量，平移小数部分。
        val base = cropRectForAspect(image.width, image.height, dstSize.width, dstSize.height, anchorY) ?: return
        val sourceX = base.left + (pan.coerceIn(-1f, 1f) + 1f) * 0.5f * (base.width - crop.width)
        val left = (sourceX.toInt() - 1).coerceIn(0, image.width - crop.width - 2)
        val width = dstSize.width * (crop.width + 2f) / crop.width
        val shift = (sourceX - left) * dstSize.width / crop.width
        clipRect(0f, 0f, dstSize.width.toFloat(), dstSize.height.toFloat()) {
            translate(left = -shift) {
                drawImage(
                    image, srcOffset = IntOffset(left, crop.top), srcSize = IntSize(crop.width + 2, crop.height),
                    dstSize = IntSize(width.roundToInt(), dstSize.height), alpha = alpha, filterQuality = filterQuality, colorFilter = colorFilter,
                )
            }
        }
        return
    }
    drawImage(
        image = image,
        srcOffset = IntOffset(crop.left, crop.top),
        srcSize = IntSize(crop.width, crop.height),
        dstOffset = IntOffset.Zero,
        dstSize = dstSize,
        colorFilter = colorFilter,
        alpha = alpha,
        filterQuality = filterQuality,
    )
}
