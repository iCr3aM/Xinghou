package com.xinghou.core.scene

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xinghou.core.model.CelestialBody
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 程序化写实回退：API<33、AGSL 着色器不可用或 STATIC 档使用。
 * D3 起与 AGSL/GLES 共用 [SceneLook] 场景模型与 [SceneNoise] 噪声/现象公式：
 * 同一轮廓、太阳位置与材质分布，仅降低内部分辨率、噪声倍频与云层数（质量档不改变画面风格）。
 */
@Composable
fun SceneFallback(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
    layers: Int = 2,
    phaseProvider: (() -> Float)? = null,
) {
    SoftSkyScene(body = body, phase = phase, modifier = modifier, layers = layers, phaseProvider = phaseProvider)
}

private fun softRnd(i: Int, salt: Int): Float {
    val x = ((i * 1103515245 + salt * 12345) ushr 8) and 0xFFFF
    return x / 65535f
}

private fun softMod(x: Float, m: Float): Float = ((x % m) + m) % m

/** 用缩放圆叠径向渐变画柔光团，避免椭圆 / 折线几何感。 */
internal fun DrawScope.drawSoftGlow(
    color: Color,
    center: Offset,
    radiusX: Float,
    radiusY: Float,
    alpha: Float,
) {
    if (radiusX <= 0f || radiusY <= 0f || alpha <= 0f) return
    val sy = (radiusY / radiusX).coerceAtLeast(0.02f)
    withTransform({ scale(1f, sy, pivot = center) }) {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.45f), Color.Transparent),
                center = center,
                radius = radiusX,
            ),
            radius = radiusX,
            center = center,
        )
    }
}

/** 回退固定按 LOW 档噪声倍频（2 倍频）求值，与 AGSL LOW 同口径，只降采样与倍频。 */
internal const val FALLBACK_OCTAVES = 2

/** 回退帧缓存：低内部分辨率 + 相位分桶，复用位图避免每帧分配，降低低端设备抖动。 */
private class SoftwareFrame {
    private var pixels = IntArray(0)
    private var bitmap: Bitmap? = null
    private var image: ImageBitmap? = null
    private var key: String? = null

    fun frame(look: SceneLook, viewW: Int, viewH: Int, phase: Float, layers: Int): ImageBitmap {
        val fw = 72
        val fh = ((fw * viewH) / viewW.toFloat()).roundToInt().coerceIn(48, 160)
        val bucket = (phase * FRAME_BUCKETS).toLong()
        val newKey = "${look.hashCode()}|$fw|$fh|$layers|$bucket"
        val cached = image
        if (cached != null && newKey == key) return cached
        if (pixels.size != fw * fh) pixels = IntArray(fw * fh)
        val target = bitmap?.takeIf { it.width == fw && it.height == fh } ?: Bitmap.createBitmap(
            fw,
            fh,
            Bitmap.Config.ARGB_8888,
        ).also {
            bitmap = it
            image = it.asImageBitmap()
        }
        SceneSoftwareRenderer.render(
            look = look,
            width = fw,
            height = fh,
            phase = phase,
            octaves = FALLBACK_OCTAVES,
            cloudLayers = layers,
            out = pixels,
        )
        target.setPixels(pixels, 0, fw, 0, 0, fw, fh)
        key = newKey
        return image ?: target.asImageBitmap().also { image = it }
    }

    private companion object {
        const val FRAME_BUCKETS = 72f
    }
}

/**
 * 程序化回退场景：按 [SceneLook] 以软件求值器渲染与 AGSL LOW 同模型的低分辨率帧，
 * 再放大铺满 Hero；STATIC 档由调用方固定相位为 0。
 */
@Composable
private fun SoftSkyScene(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
    layers: Int = 2,
    phaseProvider: (() -> Float)? = null,
) {
    val palette = remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg) {
        heroPalette(body)
    }
    val look = remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg, palette) {
        sceneLookFor(body, palette)
    }
    val frame = remember { SoftwareFrame() }
    val cloudLayers = layers.coerceIn(1, 3)
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width.roundToInt().coerceAtLeast(1)
        val h = size.height.roundToInt().coerceAtLeast(1)
        val p = phaseProvider?.invoke() ?: phase
        val image = frame.frame(look, w, h, p, cloudLayers)
        drawImage(
            image = image,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(w, h),
            filterQuality = FilterQuality.Low,
        )
    }
}

/**
 * 柔和天气 veil 回退：尘暴 / 雨雪 / 硫酸霾 / 热辉 / 冷雾等叠加在 Hero 文字之上。
 * 仅使用竖向渐变、柔光团与细流线。
 */
@Composable
fun SoftWeatherVeil(
    color: Color,
    strength: Float,
    phase: Float,
    modifier: Modifier = Modifier,
    layers: Int = 2,
    phaseProvider: (() -> Float)? = null,
    snow: Boolean = false,
    cloudVeil: Float = 0f,
    snowHeaviness: Float = 0f,
    suppressPrecip: Boolean = false,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val p = phaseProvider?.invoke() ?: phase
        if (cloudVeil > 0.01f) {
            // 前景云丝（文字上层）：低透明度柔团横向缓移，对应 AGSL 的 uCloudVeil 分支
            val count = 3
            repeat(count) { i ->
                val cx = softMod(w * (0.12f + i * 0.38f) + p * w * (0.30f + i * 0.08f), w * 1.35f) - w * 0.18f
                val cy = h * (0.24f + i * 0.085f)
                val rx = w * (0.58f - i * 0.07f) * 0.5f
                val ry = h * (0.09f + 0.025f * cloudVeil) * 0.5f
                drawSoftGlow(
                    color = color,
                    center = Offset(cx + rx, cy + ry),
                    radiusX = rx,
                    radiusY = ry,
                    alpha = 0.16f * cloudVeil * (1f - i * 0.12f),
                )
            }
        }
        if (strength <= 0.01f) return@Canvas
        if (snow && !suppressPrecip) {
            // 降雪回退：与 AGSL 同向的竖向落雪 + 正弦摆动；近景层在文字上方，远景层留给场景
            // GLES 分层雨雪已接管时关闭此路径，避免前景雪叠层。
            val sec = p * 26f
            val heavy = snowHeaviness.coerceIn(0f, 1f)
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, color.copy(alpha = 0.55f)),
                    startY = h * 0.35f,
                    endY = h,
                ),
                topLeft = Offset(0f, h * 0.35f),
                size = Size(w, h * 0.65f),
                alpha = (0.06f + 0.14f * strength).coerceAtMost(0.24f),
            )
            val count = (56 + 76 * heavy).toInt()
            repeat(count) { i ->
                val layer = i % 2
                val speed = (0.20f - layer * 0.04f) * (0.75f + 0.25f * heavy)
                val y = softMod(softRnd(i, 23) + sec * speed, 1f)
                val x = softMod(softRnd(i, 17) + 0.028f * sin(sec * 0.9f + i * 1.7f), 1f)
                val radiusDp = (1.1f + softRnd(i, 31) * 1.5f) * (1.18f - layer * 0.28f) * (0.85f + 0.25f * heavy)
                val twinkle = 0.86f + 0.14f * sin(sec * 1.8f + i * 2.3f)
                drawCircle(
                    color = color,
                    radius = radiusDp.dp.toPx(),
                    center = Offset(x * w, y * h),
                    alpha = (0.34f + 0.30f * softRnd(i, 41)) * twinkle * (1f - 0.16f * layer),
                )
            }
            return@Canvas
        }
        val puffCount = layers.coerceIn(1, 3)
        val alpha = (0.08f + 0.26f * strength).coerceAtMost(0.42f)
        // 下半部扬起的柔雾
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Transparent, color.copy(alpha = 0.75f)),
                startY = h * 0.28f,
                endY = h,
            ),
            topLeft = Offset(0f, h * 0.28f),
            size = Size(w, h * 0.72f),
            alpha = alpha,
        )
        // 飘过温度区域的柔光雾团（低档减少雾团数量，形态一致）
        repeat(puffCount) { i ->
            val cx = softMod(w * (0.10f + i * 0.42f) + p * w * (0.55f + i * 0.18f), w * 1.3f) - w * 0.15f
            val cy = h * (0.40f + i * 0.075f)
            val rx = w * (0.62f - i * 0.08f) * 0.5f
            val ry = h * (0.13f + 0.04f * strength) * 0.5f
            drawSoftGlow(
                color = color,
                center = Offset(cx + rx, cy + ry),
                radiusX = rx,
                radiusY = ry,
                alpha = (0.18f + 0.26f * strength) * (1f - i * 0.15f),
            )
        }
        // 斜向风沙流线（低档减少条数，形态一致）
        val streakCount = (2 + puffCount * (1 + (strength * 4).toInt())).coerceAtMost(12)
        repeat(streakCount) { i ->
            val speed = 0.7f + softRnd(i, 3) * 0.6f
            val y = h * (0.24f + softRnd(i, 5) * 0.62f)
            val x = softMod(p * w * 1.4f * speed + softRnd(i, 7) * w, w * 1.3f) - w * 0.15f
            val len = w * (0.22f + softRnd(i, 9) * 0.24f)
            drawLine(
                color = color.copy(alpha = 0.55f),
                start = Offset(x, y),
                end = Offset(x + len, y - len * 0.26f),
                strokeWidth = (1.2f + softRnd(i, 11) * 1.4f).dp.toPx(),
                cap = StrokeCap.Round,
                alpha = (0.10f + 0.24f * strength) * (0.6f + softRnd(i, 13) * 0.4f),
            )
        }
    }
}
