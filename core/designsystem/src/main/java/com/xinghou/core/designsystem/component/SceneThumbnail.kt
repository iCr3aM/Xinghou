package com.xinghou.core.designsystem.component

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.xinghou.core.designsystem.util.LruMemoryCache
import com.xinghou.core.model.CelestialBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val THUMB_CACHE_MAX_ENTRIES = 24

private object ThumbCache {
    private val cache = LruMemoryCache<String, ImageBitmap>(THUMB_CACHE_MAX_ENTRIES)
    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, bitmap: ImageBitmap) {
        cache.put(key, bitmap)
    }
}

private val thumbDecodeSemaphore = Semaphore(4)

private fun loadThumb(context: Context, bodyId: String): ImageBitmap? = runCatching {
    context.assets.open("offline/thumbs/body_$bodyId.webp").use { stream ->
        BitmapFactory.decodeStream(stream)?.asImageBitmap()
    }
}.getOrNull()

/** 预烘焙场景缩略图：读 offline/thumbs 的 WebP，缺失时回退为场景色渐变，不触发实时 shader。 */
@Composable
fun SceneThumbnail(
    body: CelestialBody,
    modifier: Modifier = Modifier,
    fallbackColors: (() -> List<Color>)? = null,
) {
    val context = LocalContext.current
    val key = body.id
    val bitmap by produceState<ImageBitmap?>(initialValue = ThumbCache.get(key), key) {
        val cached = ThumbCache.get(key)
        if (cached != null) {
            value = cached
            return@produceState
        }
        val loaded = withContext(Dispatchers.IO) {
            thumbDecodeSemaphore.withPermit { loadThumb(context, key) }
        }
        loaded?.let { ThumbCache.put(key, it) }
        value = loaded
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.High,
            modifier = modifier,
        )
    } else {
        val colors = fallbackColors?.invoke() ?: listOf(
            Color(body.scene.topColor),
            Color(body.scene.midColor),
            Color(body.scene.bottomColor),
        )
        Box(modifier = modifier) {
            Canvas(Modifier.matchParentSize()) {
                drawRect(Brush.verticalGradient(colors))
            }
        }
    }
}
