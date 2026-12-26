package com.xinghou.core.designsystem.component

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.scene.ScenePreview

/**
 * 管理页卡片场景预览：复用首页同源的 SceneLook/ScenePhenomena/AstronomyLighting 软件求值静态帧，
 * 后台线程低分辨率生成并按目的地/天气/太阳/月相分桶 LRU 缓存；不读取图片资产、不开启实时 GL。
 */
@Composable
fun SceneThumbnail(
    body: CelestialBody,
    modifier: Modifier = Modifier,
    fallbackColors: (() -> List<Color>)? = null,
) {
    val nowMillis = remember(body.id, body.condition, body.scene.kind, body.solarElevationDeg, body.solarAzimuthDeg) {
        System.currentTimeMillis()
    }
    val cacheKey = remember(body, nowMillis) { ScenePreview.key(body, nowMillis) }
    val image by produceState<ImageBitmap?>(initialValue = ScenePreviewCache.peek(cacheKey), cacheKey) {
        val cached = ScenePreviewCache.peek(cacheKey)
        value = cached ?: withContext(Dispatchers.Default) {
            ScenePreviewCache.load(cacheKey, body, nowMillis)
        }
    }
    Box(modifier = modifier) {
        val frame = image
        if (frame != null) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width.toInt().coerceAtLeast(1)
                val h = size.height.toInt().coerceAtLeast(1)
                val source = ScenePreview.centerCropRect(frame.width, frame.height, w, h)
                drawContext.canvas.nativeCanvas.drawBitmap(
                    frame.asAndroidBitmap(),
                    Rect(source[0], source[1], source[0] + source[2], source[1] + source[3]),
                    android.graphics.Rect(0, 0, w, h),
                    android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG),
                )
            }
        } else {
            val colors = fallbackColors?.invoke() ?: listOf(
                Color(body.scene.topColor),
                Color(body.scene.midColor),
                Color(body.scene.bottomColor),
            )
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.verticalGradient(colors))
            }
        }
    }
}

private object ScenePreviewCache {
    private val lru = object : android.util.LruCache<String, ImageBitmap>(ScenePreview.MAX_CACHE) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = 1
    }

    fun peek(key: String): ImageBitmap? = synchronized(lru) { lru.get(key) }

    fun load(key: String, body: CelestialBody, epochMillis: Long): ImageBitmap {
        peek(key)?.let { return it }
        val width = ScenePreview.WIDTH
        val height = ScenePreview.HEIGHT
        val pixels = IntArray(width * height)
        ScenePreview.renderPixels(body, epochMillis, pixels, width, height)
        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        val image = bitmap.asImageBitmap()
        synchronized(lru) { lru.put(key, image) }
        return image
    }
}
