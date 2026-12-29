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
            val scaled = if (src.width > 720) {
                Bitmap.createScaledBitmap(src, 720, (src.height * 720f / src.width).toInt().coerceAtLeast(1), true)
            } else {
                src
            }
            val w = scaled.width
            val h = scaled.height
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            for (i in pixels.indices) {
                val p = pixels[i]
                val coverage = (p ushr 24) and 0xFF
                val light = ((p ushr 8) and 0xFF) / 255f
                val v = (158 + (light * 97f).toInt()).coerceIn(150, 255)
                pixels[i] = (coverage shl 24) or (v shl 16) or (v shl 8) or v
            }
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            out.setPixels(pixels, 0, w, 0, 0, w, h)
            if (scaled !== out && scaled !== src) scaled.recycle()
            if (src !== scaled) src.recycle()
            out.asImageBitmap()
        }.getOrNull()
    }
    if (image != null) synchronized(foregroundCloudCache) { foregroundCloudCache[bankName] = image }
    return image
}
