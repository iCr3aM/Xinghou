package com.xinghou.core.designsystem.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.xinghou.core.designsystem.theme.HeroPalette
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

/**
 * 场景底图（ScenePlate）体系：真实授权图像作为 Hero 底图，
 * 其上叠加纯 Compose 动态天气/光照层。底图由 scripts/build_scene_assets.py
 * 按目标分辨率裁切为 WebP，运行时按 body.id 精确映射，不再做半透明假叠图。
 *
 * 底图清单与 license/credit 记录在
 * core/data/src/main/assets/offline/scenes/manifest.json。
 */
data class ScenePlateSpec(
    val id: String,
    val baseAsset: String,
    val variantAssets: Map<String, String> = emptyMap(),
)

object ScenePlates {
    private val earthEverest = ScenePlateSpec(
        id = "earth_everest",
        baseAsset = "offline/scenes/earth_everest_day.webp",
        variantAssets = mapOf(
            "day" to "offline/scenes/earth_everest_day.webp",
            "dusk" to "offline/scenes/earth_everest_dusk.webp",
            "night" to "offline/scenes/earth_everest_night.webp",
        ),
    )
    private val bhSgrA = ScenePlateSpec(
        id = "bh_sgr_a",
        baseAsset = "offline/scenes/bh_sgr_a_base.webp",
    )
    private val bhM87 = ScenePlateSpec(
        id = "bh_m87",
        baseAsset = "offline/scenes/bh_m87_base.webp",
    )

    /** 按目的地 id 精确映射底图；未登记的天体返回 null，走 AGSL/程序化场景。 */
    fun resolve(body: CelestialBody): ScenePlateSpec? = when (body.id) {
        "earth_everest" -> earthEverest
        "bh_sgr_a" -> bhSgrA
        "bh_m87" -> bhM87
        else -> null
    }
}

/** 按太阳高度角选择 day/dusk/night 变体；无变体时回退底图。 */
private fun ScenePlateSpec.assetFor(body: CelestialBody): String {
    if (variantAssets.isEmpty()) return baseAsset
    val elevation = body.solarElevationDeg
    val variant = when {
        elevation > 8.0 -> "day"
        elevation >= -6.0 -> "dusk"
        else -> "night"
    }
    return variantAssets[variant] ?: baseAsset
}

/** IO 线程解码 + 进程内 LruCache，避免主线程解码卡顿与重复解码。 */
private object ScenePlateCache {
    private const val MAX_CACHE_KB = 48 * 1024
    private const val MAX_DECODE_DIM = 2048

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    suspend fun load(context: Context, assetPath: String): ImageBitmap? =
        withContext(Dispatchers.IO) {
            cache.get(assetPath)?.asImageBitmap() ?: runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.assets.open(assetPath).use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1024) {
                    sample *= 2
                }
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bitmap = context.assets.open(assetPath).use {
                    BitmapFactory.decodeStream(it, null, options)
                }
                if (bitmap != null) {
                    cache.put(assetPath, bitmap)
                    bitmap.asImageBitmap()
                } else {
                    null
                }
            }.getOrNull()
        }
}

/**
 * 底图场景层：ContentScale.Crop 铺满 Hero（占屏 48%，即第一人称近场视角），
 * 底图未解码完成时用场景色板兜底，避免黑屏闪烁。
 */
@Composable
fun ScenePlateLayer(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    val spec = remember(body.id, body.scene.kind) { ScenePlates.resolve(body) } ?: return
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val asset = remember(spec, body.solarElevationDeg) { spec.assetFor(body) }
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = asset) {
        value = ScenePlateCache.load(context, asset)
    }
    Box(modifier = modifier.fillMaxSize()) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(palette.top, palette.mid, palette.bottom)),
                    ),
            )
        }
        ScenePlateDynamics(body = body, palette = palette, phase = phase, modifier = Modifier.fillMaxSize())
    }
}

/**
 * 底图之上的动态层：只做光照分级、飘雪与轻微云霭，
 * 全部用 Compose Canvas 实现，API 33 以下与 AGSL 版观感一致；
 * 不生成假的山脊、圆环或小球，地形结构一律来自真实底图。
 */
@Composable
private fun ScenePlateDynamics(
    body: CelestialBody,
    palette: HeroPalette,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        when {
            body.scene.kind == SceneKind.EARTH_NIGHT_CLOUD && body.id == "earth_everest" ->
                drawEverestDynamics(body, palette, phase)
            body.scene.kind == SceneKind.BLACK_HOLE -> drawBlackHoleGlow(palette, phase)
        }
    }
}

private fun plateRnd(i: Int, salt: Int): Float {
    val x = ((i * 1103515245 + salt * 12345) ushr 8) and 0xFFFF
    return x / 65535f
}

private fun plateMod(x: Float, m: Float): Float = ((x % m) + m) % m

private fun DrawScope.drawEverestDynamics(
    body: CelestialBody,
    palette: HeroPalette,
    phase: Float,
) {
    val w = size.width
    val h = size.height
    val elevation = body.solarElevationDeg
    val daylight = ((elevation + 6.0) / 12.0).coerceIn(0.0, 1.0).toFloat()
    // 顶部光照分级：白天轻微暖光压顶，夜间冷蓝压暗，与变体图自然衔接
    val dayScrim = Color(0x22FFE9C4)
    val nightScrim = Color(0x66101830)
    drawRect(
        brush = Brush.verticalGradient(
            listOf(if (daylight > 0.5f) dayScrim else nightScrim, Color.Transparent),
            startY = 0f,
            endY = h * 0.55f,
        ),
        size = Size(w, h * 0.55f),
    )
    val condition = body.condition
    if (condition.contains("雪")) {
        repeat(26) { i ->
            val x = plateMod(plateRnd(i, 79) * w + phase * w * 0.35f, w)
            val y = plateMod(plateRnd(i, 83) * h + phase * h * 0.9f, h * 0.86f)
            val radius = (1.0f + plateRnd(i, 89) * 1.6f) * w / 400f
            val twinkle = 0.55f + 0.45f * sin((phase * 2.0 * PI + i).toFloat())
            drawCircle(
                color = Color(0xE6F4F8FF),
                radius = radius,
                center = Offset(x, y),
                alpha = 0.42f * twinkle + 0.18f,
            )
        }
    }
    // 低层云霭：随时间缓慢横移的柔和高层雾带，不遮挡山脊主体
    val haze = if (condition.contains("雨") || condition.contains("雪") || condition.contains("雾")) 0.30f else 0.14f
    repeat(2) { layer ->
        val cx = plateMod(phase * w * (0.05f + layer * 0.03f) + plateRnd(layer, 41) * w, w * 1.3f) - w * 0.15f
        val cy = h * (0.12f + layer * 0.10f)
        drawOval(
            color = Color(0xFFB9C6E0),
            topLeft = Offset(cx, cy),
            size = Size(w * (0.62f + plateRnd(layer, 47) * 0.30f), h * (0.07f + plateRnd(layer, 53) * 0.04f)),
            alpha = haze * (1f - layer * 0.35f),
        )
    }
    // 底缘向下淡出的暗角，帮助 Hero 融入内容区渐变
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color.Transparent, Color(0x55101426)),
            startY = h * 0.72f,
            endY = h,
        ),
        topLeft = Offset(0f, h * 0.72f),
        size = Size(w, h * 0.28f),
    )
}

/** 黑洞底图的光照动态：吸积光环呼吸式微光，不改变底图结构。 */
private fun DrawScope.drawBlackHoleGlow(
    palette: HeroPalette,
    phase: Float,
) {
    val w = size.width
    val h = size.height
    val breath = 0.5f + 0.5f * sin((phase * 2.0 * PI).toFloat())
    val center = Offset(w * 0.5f, h * 0.52f)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(palette.accentEnd.copy(alpha = 0.10f + 0.08f * breath), Color.Transparent),
            center = center,
            radius = w * 0.42f,
        ),
        radius = w * 0.42f,
        center = center,
    )
}
