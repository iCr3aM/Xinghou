package com.xinghou.core.scene

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.xinghou.core.model.CelestialBody
import kotlin.math.PI
import kotlin.math.sin

/**
 * 写实回退场景：API<33、AGSL 着色器不可用或 STATIC 档使用。
 * 有随包参考底图的天体走 [ScenePlateLayer]（真实底图 + 光照/氛围层）；
 * 地球城镇等未登记底图的目标走 [SoftSkyScene]（渐变天空 + 柔光云层 + 地平线雾带），
 * 不再使用折线山脊或椭圆星球等低多边形几何。
 */
@Composable
fun SceneFallback(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
    layers: Int = 2,
    phaseProvider: (() -> Float)? = null,
) {
    val hasPlate = remember(body.id, body.scene.kind) { ScenePlates.resolve(body) != null }
    if (hasPlate) {
        ScenePlateLayer(body = body, phase = phase, modifier = modifier, layers = layers, phaseProvider = phaseProvider)
    } else {
        SoftSkyScene(body = body, phase = phase, modifier = modifier, layers = layers, phaseProvider = phaseProvider)
    }
}

private fun softRnd(i: Int, salt: Int): Float {
    val x = ((i * 1103515245 + salt * 12345) ushr 8) and 0xFFFF
    return x / 65535f
}

private fun softMod(x: Float, m: Float): Float = ((x % m) + m) % m

/** 用缩放圆叠径向渐变画柔光团，避免椭圆 / 折线几何感；ScenePlate 共用同一实现。 */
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

/**
 * 柔光程序化天空：按场景色板铺渐变，叠柔和日晕 / 月晕、缓慢漂移的多层云带、
 * 地平线雾带与条件降水；夜间加稀疏星点。全部为渐变与柔边圆，不含任何折线或硬边几何。
 */
@Composable
private fun SoftSkyScene(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
    layers: Int = 2,
    phaseProvider: (() -> Float)? = null,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val condition = body.condition
    val night = condition.contains("夜间") || body.solarElevationDeg < -4.0
    val rain = condition.contains("雨") || condition.contains("雷")
    val snow = condition.contains("雪")
    val cloudCount = layers.coerceIn(1, 3)
    val cloudColor = if (snow) Color(0xFFE4ECF8) else Color(0xFFD3DEEC)
    val sunColor = if (night) Color(0xFFDCE6FF) else Color(0xFFFFF1D6)
    val sunX = if (night) 0.78f else 0.76f
    val sunY = if (night) 0.22f else 0.24f

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val p = phaseProvider?.invoke() ?: phase
        // 天空主渐变
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0f to palette.top,
                    0.52f to palette.mid,
                    1f to palette.bottom,
                ),
            ),
            size = Size(w, h),
        )
        // 天顶柔光
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.05f), Color.Transparent),
                startY = 0f,
                endY = h * 0.45f,
            ),
            size = Size(w, h * 0.45f),
        )
        // 日/月晕：径向渐变柔光，无硬边圆盘
        val sunCenter = Offset(w * sunX, h * sunY)
        drawSoftGlow(
            color = sunColor,
            center = sunCenter,
            radiusX = w * 0.34f,
            radiusY = w * 0.34f,
            alpha = if (night) 0.20f else 0.34f,
        )
        drawSoftGlow(
            color = sunColor,
            center = sunCenter,
            radiusX = w * 0.09f,
            radiusY = w * 0.09f,
            alpha = if (night) 0.26f else 0.45f,
        )
        // 夜间稀疏星点
        if (night) {
            repeat(52) { i ->
                val sx = softRnd(i, 211) * w
                val sy = softRnd(i, 223) * h * 0.62f
                val twinkle = 0.62f + 0.38f * sin((p * 2.0 * PI + i).toFloat())
                drawCircle(
                    color = Color(0xE6EAF4FF),
                    radius = (0.8f + softRnd(i, 227) * 1.1f) * w / 440f,
                    center = Offset(sx, sy),
                    alpha = 0.55f * twinkle,
                )
            }
        }
        // 多层柔边云带：低档只减少层数，形态一致
        repeat(cloudCount) { layer ->
            val speed = 0.035f + layer * 0.02f
            val cx = softMod(p * w * speed + (0.16f + layer * 0.37f) * w, w * 1.5f) - w * 0.25f
            val cy = h * (0.16f + layer * 0.115f)
            val rx = w * (0.36f + layer * 0.07f)
            val ry = h * (0.050f + layer * 0.016f)
            drawSoftGlow(
                color = cloudColor,
                center = Offset(cx + rx * 0.6f, cy + ry * 0.4f),
                radiusX = rx,
                radiusY = ry,
                alpha = if (rain || snow) 0.30f - layer * 0.05f else 0.18f - layer * 0.04f,
            )
            val cx2 = softMod(cx + w * 0.34f, w * 1.5f) - w * 0.2f
            drawSoftGlow(
                color = cloudColor,
                center = Offset(cx2 + rx * 0.5f, cy + h * 0.028f + ry * 0.3f),
                radiusX = rx * 0.72f,
                radiusY = ry * 0.8f,
                alpha = if (rain || snow) 0.22f - layer * 0.04f else 0.12f - layer * 0.03f,
            )
        }
        // 地平线雾带
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Transparent, cloudColor.copy(alpha = 0.16f), palette.bottom.copy(alpha = 0.55f)),
                startY = h * 0.52f,
                endY = h,
            ),
            topLeft = Offset(0f, h * 0.52f),
            size = Size(w, h * 0.48f),
        )
        // 降水：雨为细斜线，雪为柔边小点
        if (rain) {
            repeat(26) { i ->
                val speed = 0.8f + softRnd(i, 301) * 0.5f
                val x = softMod(softRnd(i, 307) * w + p * w * 0.18f * speed, w * 1.1f) - w * 0.05f
                val y = softMod(softRnd(i, 311) * h * 0.9f + p * h * 1.15f * speed, h * 0.9f)
                val len = h * (0.035f + softRnd(i, 313) * 0.03f)
                drawLine(
                    color = Color(0xCCB9D6F2),
                    start = Offset(x, y),
                    end = Offset(x - len * 0.18f, y + len),
                    strokeWidth = (1.0f + softRnd(i, 317) * 0.8f).dp.toPx(),
                    cap = StrokeCap.Round,
                    alpha = 0.34f,
                )
            }
        } else if (snow) {
            repeat(30) { i ->
                val speed = 0.35f + softRnd(i, 321) * 0.35f
                val x = softMod(softRnd(i, 331) * w + p * w * 0.12f * speed, w)
                val y = softMod(softRnd(i, 337) * h * 0.92f + p * h * 0.55f * speed, h * 0.92f)
                drawCircle(
                    color = Color(0xEEF4F8FF),
                    radius = (1.0f + softRnd(i, 347) * 1.5f) * w / 420f,
                    center = Offset(x, y),
                    alpha = 0.46f,
                )
            }
        }
    }
}

/**
 * 柔和天气 veil 回退：尘暴 / 雨雪 / 硫酸霾 / 热辉 / 冷雾等叠加在 Hero 文字之上。
 * 与旧版折线无关，仅使用竖向渐变、柔光团与细流线。
 */
@Composable
fun SoftWeatherVeil(
    color: Color,
    strength: Float,
    phase: Float,
    modifier: Modifier = Modifier,
    layers: Int = 2,
    phaseProvider: (() -> Float)? = null,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val p = phaseProvider?.invoke() ?: phase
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
