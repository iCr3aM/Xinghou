package com.xinghou.core.weatherscene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 前景云幕纹理：把体积云切片的覆盖/受光通道离线转为半透明白灰云絮，
 * 供 Compose 前景遮挡层做等比纹理漂移，替代手绘椭圆色块。
 */
private val foregroundCloudCache = HashMap<String, ImageBitmap>()

suspend fun loadForegroundCloudTexture(context: Context, bankName: String): ImageBitmap? {
    synchronized(foregroundCloudCache) { foregroundCloudCache[bankName]?.let { return it } }
    val image = withContext(Dispatchers.IO) {
        runCatching {
            val src = context.assets.open("weatherscene/$bankName").use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@runCatching null
            val scaled = if (src.width > 360) {
                Bitmap.createScaledBitmap(src, 360, (src.height * 360f / src.width).toInt().coerceAtLeast(1), true)
            } else {
                src
            }
            val w = scaled.width
            val h = scaled.height
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            val near = bankName == "cloud_cumulonimbus.png"
            for (i in pixels.indices) {
                val p = pixels[i]
                // 对齐源窗口底边，在缓存生成时羽化，不为每帧申请全屏离屏层。
                val y = (i / w).toFloat() / (h - 1).coerceAtLeast(1)
                val depth = ((p ushr 16) and 255) / 255f
                val light = ((p ushr 8) and 255) / 255f
                val density = (p and 255) / 255f
                // 近云只取深度靠前的浓密团块，避免整张灰纱平铺到标题和读数上。
                val depthMask = ((depth - 0.23f) / 0.34f).coerceIn(0f, 1f)
                val opacity = if (near) {
                    val topFade = ((y - 0.46f) / 0.17f).coerceIn(0f, 1f)
                    density * (0.7f + 1.25f * depthMask) * topFade
                } else (p ushr 24) / 255f * (1.25f - 0.55f * depthMask)
                val coverage = (opacity.coerceIn(0f, 1f) * 255f * TransitionMask.foregroundAlpha(y)).toInt()
                val v = (132 + (light * 123f).toInt()).coerceIn(132, 255)
                pixels[i] = (coverage shl 24) or (v shl 16) or (v shl 8) or v
            }
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.setPixels(pixels, 0, w, 0, 0, w, h)
            if (scaled !== src) scaled.recycle()
            src.recycle()
            out.asImageBitmap()
        }.getOrNull()
    }
    if (image != null) synchronized(foregroundCloudCache) { foregroundCloudCache[bankName] = image }
    return image
}
