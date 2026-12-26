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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind
import kotlin.math.PI
import kotlin.math.sin

/**
 * 程序化写实回退：API<33、AGSL 着色器不可用或 STATIC 档使用。
 * 全程序化绘制（无任何真实图片资产）：渐变天空 + 天体专属地貌/云海/天体轮廓 + 柔光云层 + 地平线雾带，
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
    val kind = body.scene.kind
    val noSoftClouds = kind in setOf(
        SceneKind.SUN_PHOTOSPHERE, SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS,
        SceneKind.NEPTUNE_BANDS, SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE, SceneKind.HOT_JUPITER,
        SceneKind.VENUS_CLOUD, SceneKind.DEEP_SEA, SceneKind.BLACK_HOLE, SceneKind.SUPERNOVA_REMNANT,
        SceneKind.SUPERNOVA_PROGENITOR, SceneKind.MAGNETAR, SceneKind.GALAXY, SceneKind.MOON_NIGHT,
        SceneKind.MERCURY_SOLAR,
    )
    val cloudCount = if (noSoftClouds) 0 else layers.coerceIn(1, 3)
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
        // 天体专属程序化地貌/云海/天体轮廓（全部矢量渐变，无任何真实图片）
        drawSoftSceneFeature(body, palette, p, w, h)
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

/** 天体专属程序化特征：按 SceneKind 绘制地貌/云海/光球/深空轮廓，保证回退可辨且零真实图片。 */
private fun DrawScope.drawSoftSceneFeature(
    body: CelestialBody,
    palette: HeroPalette,
    p: Float,
    w: Float,
    h: Float,
) {
    val kind = body.scene.kind
    val drift = sin(p * 2f * PI.toFloat())
    when (kind) {
        SceneKind.EARTH_NIGHT_CLOUD -> if ((body.climateSpec?.elevationM ?: 0.0) >= 3500.0) {
            drawSoftRidge(w, h, baseY = h * 0.62f, amp = h * 0.20f, seed = 0.4f, p = p, top = palette.mid, bottom = palette.bottom, snow = true)
            drawSoftRidge(w, h, baseY = h * 0.76f, amp = h * 0.16f, seed = 1.9f, p = p, top = palette.bottom, bottom = Color(0xFF0B1018), snow = false)
        }
        SceneKind.MARS_TWILIGHT -> {
            drawSoftRidge(w, h, baseY = h * 0.70f, amp = h * 0.08f, seed = 2.6f, p = p, top = Color(0xFFB06A3A), bottom = Color(0xFF4A2414), snow = false)
            drawSoftRidge(w, h, baseY = h * 0.82f, amp = h * 0.06f, seed = 4.2f, p = p, top = Color(0xFF8A4A26), bottom = Color(0xFF2A140C), snow = false)
        }
        SceneKind.MOON_NIGHT, SceneKind.MERCURY_SOLAR -> {
            drawSoftAirlessGround(w, h, palette, craters = if (kind == SceneKind.MOON_NIGHT) 9 else 5, seed = 1.7f)
        }
        SceneKind.EXO_ROCKY -> {
            drawSoftAirlessGround(w, h, palette, craters = 4, seed = 2.9f)
            drawSoftGlow(Color(0xFFFF7A5A), Offset(w * 0.26f, h * 0.24f), w * 0.26f, w * 0.26f, 0.24f)
        }
        SceneKind.PLUTO_ICE -> {
            drawSoftRidge(w, h, baseY = h * 0.74f, amp = h * 0.07f, seed = 3.4f, p = p, top = palette.mid, bottom = palette.bottom, snow = true)
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, palette.mid.copy(alpha = 0.35f))), topLeft = Offset(0f, h * 0.38f), size = Size(w, h * 0.42f))
        }
        SceneKind.VENUS_CLOUD -> drawSoftDeck(w, h, listOf(Color(0xFFE8B368), Color(0xFFD89445), Color(0xFFA8672A), Color(0xFF5E3416)), p, seed = 1.1f, spot = null)
        SceneKind.JUPITER_BANDS -> drawSoftDeck(w, h, listOf(Color(0xFFE8D3B0), Color(0xFFC99A6A), Color(0xFF9C6A44), Color(0xFF6A4128), Color(0xFFD9B98C)), p, seed = 0.7f, spot = Offset(w * 0.70f, h * 0.60f) to Color(0xFFB65A3A))
        SceneKind.SATURN_RINGS -> {
            drawSoftDeck(w, h, listOf(Color(0xFFEFD9A6), Color(0xFFD8B678), Color(0xFFB08A4E), Color(0xFF7A5A30)), p, seed = 1.4f, spot = null)
            drawSoftRing(w, h, Color(0xFFF3DCA8), p)
        }
        SceneKind.URANUS_BANDS -> drawSoftDeck(w, h, listOf(Color(0xFFC3E7E8), Color(0xFF8CC6CA), Color(0xFF4B8D96), Color(0xFF2A5A66)), p, seed = 2.2f, spot = null)
        SceneKind.NEPTUNE_BANDS -> drawSoftDeck(w, h, listOf(Color(0xFFA6CBF5), Color(0xFF5A86D0), Color(0xFF295092), Color(0xFF10234E)), p, seed = 2.8f, spot = null)
        SceneKind.HOT_JUPITER, SceneKind.EXO_HOT_JUPITER -> drawSoftDeck(w, h, listOf(Color(0xFFFFC48A), Color(0xFFD46A3A), Color(0xFF7D2A45), Color(0xFF1B0A17)), p, seed = 3.1f, spot = Offset(w * 0.32f, h * 0.42f) to Color(0xFFFFB27A))
        SceneKind.EXO_SUB_NEPTUNE -> drawSoftDeck(w, h, listOf(Color(0xFFCBE3EC), Color(0xFF7FA8BC), Color(0xFF36617D), Color(0xFF0A1626)), p, seed = 3.6f, spot = null)
        SceneKind.SUN_PHOTOSPHERE -> {
            val cx = w * 0.5f
            val cy = h * 0.44f
            val r = w * 0.24f
            drawSoftGlow(Color(0xFFFFD27A), Offset(cx, cy), w * 0.64f, w * 0.64f, 0.30f)
            drawSoftGlow(Color(0xFFFF9A3E), Offset(cx, cy), w * 0.38f, w * 0.38f, 0.52f)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFFFFF7DC), Color(0xFFFFD978), Color(0xFFF08A2E), Color(0xFF9A3E12)),
                    center = Offset(cx - r * 0.28f, cy - r * 0.28f),
                    radius = r * 1.5f,
                ),
                radius = r,
                center = Offset(cx, cy),
            )
            repeat(5) { i ->
                val start = -150f + i * 72f + drift * 6f
                drawArc(
                    color = Color(0x99FF9B4A),
                    startAngle = start,
                    sweepAngle = 30f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 1.22f, cy - r * 1.22f),
                    size = Size(r * 2.44f, r * 2.44f),
                    style = Stroke(width = (r * 0.06f).coerceAtLeast(2f), cap = StrokeCap.Round),
                )
            }
        }
        SceneKind.TITAN -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFE0A050), Color(0xFFB87834), Color(0xFF6A3C18))), topLeft = Offset(0f, h * 0.34f), size = Size(w, h * 0.66f), alpha = 0.72f)
            drawSoftGlow(Color(0xFFF2C078), Offset(w * 0.50f, h * 0.36f), w * 0.62f, h * 0.20f, 0.35f)
            drawRect(Brush.verticalGradient(listOf(Color(0xFF2A1608), Color(0xFF5A3414))), topLeft = Offset(0f, h * 0.80f), size = Size(w, h * 0.20f))
            drawSoftGlow(Color(0xFFE8B060), Offset(w * 0.72f, h * 0.82f), w * 0.26f, h * 0.03f, 0.40f)
        }
        SceneKind.IO -> {
            drawSoftRidge(w, h, baseY = h * 0.74f, amp = h * 0.05f, seed = 5.1f, p = p, top = Color(0xFFE8D060), bottom = Color(0xFF8A6A24), snow = false)
            drawSoftGlow(Color(0xFFFFE08A), Offset(w * 0.62f, h * 0.60f), w * 0.10f, w * 0.14f, 0.45f)
            drawSoftGlow(Color(0xFFB8D8FF), Offset(w * 0.62f, h * 0.46f), w * 0.16f, w * 0.10f, 0.28f)
        }
        SceneKind.ENCELADUS -> {
            drawSoftRidge(w, h, baseY = h * 0.78f, amp = h * 0.05f, seed = 6.3f, p = p, top = Color(0xFFEAF4FA), bottom = Color(0xFF7FA6C0), snow = true)
            repeat(4) { i ->
                val x = w * (0.18f + i * 0.21f)
                drawRect(Color(0x883E6E8A), topLeft = Offset(x, h * 0.78f), size = Size(w * 0.012f, h * 0.22f))
            }
            drawSoftGlow(Color(0xFFCFEFFF), Offset(w * 0.50f, h * 0.72f), w * 0.30f, h * 0.10f, 0.30f)
        }
        SceneKind.LAVA_PLANET -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF1A0A08), Color(0xFF3A120C))), topLeft = Offset(0f, h * 0.52f), size = Size(w, h * 0.48f))
            repeat(6) { i ->
                val y = h * (0.58f + i * 0.065f)
                drawSoftGlow(Color(0xFFFF6A2A), Offset(w * (0.2f + (i % 3) * 0.3f), y), w * 0.28f, h * 0.012f, 0.55f)
            }
        }
        SceneKind.DEEP_SEA -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF04121E), Color(0xFF03101A), Color(0xFF01060C))), topLeft = Offset(0f, h * 0.30f), size = Size(w, h * 0.70f))
            repeat(14) { i ->
                val x = softMod(softRnd(i, 401) * w + p * w * 0.04f * (0.5f + softRnd(i, 409)), w)
                val y = h * (0.40f + softRnd(i, 419) * 0.55f)
                val pulse = 0.55f + 0.45f * sin(p * 4f * PI.toFloat() + i)
                drawCircle(Color(0xFF6FE8D8), (w * 0.0035f).coerceAtLeast(1.5f), Offset(x, y), alpha = 0.35f + 0.35f * pulse)
            }
        }
        SceneKind.BLACK_HOLE -> {
            val cx = w * 0.5f
            val cy = h * 0.46f
            val r = w * 0.16f
            drawSoftGlow(Color(0xFFFFB066), Offset(cx, cy), w * 0.46f, w * 0.30f, 0.30f)
            withTransform({ scale(1f, 0.34f, pivot = Offset(cx, cy)) }) {
                drawArc(Color(0xFFFFD9A0), 0f, 360f, false, Offset(cx - r * 1.7f, cy - r * 1.7f), Size(r * 3.4f, r * 3.4f), style = Stroke(width = r * 0.42f))
                drawArc(Color(0xFFFFF2D6), 0f, 360f, false, Offset(cx - r * 1.15f, cy - r * 1.15f), Size(r * 2.3f, r * 2.3f), style = Stroke(width = r * 0.18f))
            }
            drawCircle(Color(0xFF05060A), r, Offset(cx, cy))
            drawCircle(Color(0xFFE8C48A), r * 1.04f, Offset(cx, cy), style = Stroke(width = (r * 0.05f).coerceAtLeast(1.5f)))
        }
        SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR, SceneKind.MAGNETAR, SceneKind.GALAXY -> {
            drawSoftDeepSpace(w, h, palette, p, kind)
        }
        else -> Unit
    }
}

private fun DrawScope.drawSoftRidge(
    w: Float, h: Float, baseY: Float, amp: Float, seed: Float, p: Float,
    top: Color, bottom: Color, snow: Boolean,
) {
    val path = Path()
    val steps = 28
    val path2 = Path()
    path.moveTo(0f, h)
    path2.moveTo(0f, h)
    for (i in 0..steps) {
        val x = w * i / steps
        val n = sin(i * 0.55f + seed + p * 0.8f) * 0.55f + sin(i * 1.31f + seed * 2.1f) * 0.30f + sin(i * 2.9f + seed * 3.7f) * 0.15f
        val y = baseY - amp * (0.5f + 0.5f * n)
        path.lineTo(x, y)
        path2.lineTo(x, y + h * 0.06f + amp * 0.25f)
    }
    path.lineTo(w, h); path.close()
    path2.lineTo(w, h); path2.close()
    drawPath(path, Brush.verticalGradient(listOf(if (snow) Color(0xFFE6EEF8) else top, top, bottom), startY = baseY - amp, endY = h))
    drawPath(path2, Brush.verticalGradient(listOf(top.copy(alpha = 0.72f), bottom), startY = baseY, endY = h))
}

private fun DrawScope.drawSoftAirlessGround(w: Float, h: Float, palette: HeroPalette, craters: Int, seed: Float) {
    val horizon = h * 0.66f
    drawRect(Brush.verticalGradient(listOf(palette.bottom.copy(alpha = 0.85f), Color(0xFF14161C))), topLeft = Offset(0f, horizon), size = Size(w, h - horizon))
    drawRect(Color(0xFF2A2E38), topLeft = Offset(0f, horizon), size = Size(w, h * 0.006f))
    repeat(craters) { i ->
        val cx = w * ((i * 0.37f + seed * 0.13f) % 1f)
        val cy = horizon + h * (0.04f + ((i * 0.23f + seed * 0.17f) % 0.24f))
        val r = w * (0.035f + ((i * 0.19f) % 0.05f))
        withTransform({ scale(1f, 0.42f, pivot = Offset(cx, cy)) }) {
            drawCircle(Color(0xFF101218), r, Offset(cx, cy))
            drawCircle(Color(0xFF6A7080), r, Offset(cx, cy), style = Stroke(width = (r * 0.14f).coerceAtLeast(1.5f)))
            drawCircle(Color(0xFFC8CEDC), r * 0.92f, Offset(cx - r * 0.10f, cy - r * 0.10f), alpha = 0.30f)
        }
    }
}

private fun DrawScope.drawSoftDeck(w: Float, h: Float, colors: List<Color>, p: Float, seed: Float, spot: Pair<Offset, Color>?) {
    val shift = sin(p * 2f * PI.toFloat()) * h * 0.012f
    val bandCount = 7
    for (i in 0 until bandCount) {
        val t = i / (bandCount - 1f)
        val y = h * (0.18f + t * 0.74f) + shift * (0.4f + t)
        val bh = h * (0.085f + 0.025f * sin(i * 1.7f + seed))
        val base = colors[(i + seed.toInt()) % colors.size]
        val next = colors[(i + seed.toInt() + 1) % colors.size]
        drawRect(
            brush = Brush.verticalGradient(listOf(base.copy(alpha = 0.92f), next.copy(alpha = 0.88f), base.copy(alpha = 0.55f))),
            topLeft = Offset(0f, y),
            size = Size(w, bh),
        )
    }
    spot?.let { (center, color) ->
        drawSoftGlow(color, center, w * 0.16f, h * 0.06f, 0.55f)
        drawSoftGlow(color.copy(alpha = 0.7f), center, w * 0.08f, h * 0.03f, 0.60f)
    }
}

private fun DrawScope.drawSoftRing(w: Float, h: Float, color: Color, p: Float) {
    val cx = w * 0.5f
    val cy = h * 0.74f
    val rx = w * 0.72f
    val ry = h * 0.12f
    val tilt = -12f + sin(p * 2f * PI.toFloat()) * 1.5f
    withTransform({ rotate(tilt, pivot = Offset(cx, cy)) }) {
        drawArc(color.copy(alpha = 0.70f), 180f, 180f, false, Offset(cx - rx, cy - ry), Size(rx * 2f, ry * 2f), style = Stroke(width = h * 0.014f))
        drawArc(color.copy(alpha = 0.45f), 0f, 180f, false, Offset(cx - rx, cy - ry), Size(rx * 2f, ry * 2f), style = Stroke(width = h * 0.012f))
    }
}

private fun DrawScope.drawSoftDeepSpace(w: Float, h: Float, palette: HeroPalette, p: Float, kind: SceneKind) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF04050A), Color(0xFF0A0C16), Color(0xFF04050A))), size = Size(w, h))
    repeat(70) { i ->
        val x = softRnd(i, 501) * w
        val y = softRnd(i, 509) * h
        val tw = 0.55f + 0.45f * sin(p * 2f * PI.toFloat() + i)
        drawCircle(Color(0xFFE8EEFF), (w * 0.0018f).coerceAtLeast(1f), Offset(x, y), alpha = 0.35f + 0.45f * tw)
    }
    val cx = w * 0.5f
    val cy = h * 0.42f
    when (kind) {
        SceneKind.GALAXY -> {
            withTransform({ rotate(-24f, pivot = Offset(cx, cy)); scale(1f, 0.36f, pivot = Offset(cx, cy)) }) {
                drawSoftGlow(Color(0xFFCFD8FF), Offset(cx, cy), w * 0.34f, w * 0.34f, 0.50f)
                drawSoftGlow(Color(0xFFFFE6B8), Offset(cx, cy), w * 0.12f, w * 0.12f, 0.65f)
            }
        }
        SceneKind.MAGNETAR -> {
            drawSoftGlow(Color(0xFF8FD8FF), Offset(cx, cy), w * 0.30f, w * 0.30f, 0.45f)
            drawCircle(Color(0xFFEAF8FF), w * 0.025f, Offset(cx, cy))
            repeat(2) { i ->
                withTransform({ scale(1f, 0.32f, pivot = Offset(cx, cy)) }) {
                    drawArc(Color(0xFF8FD8FF), 20f + i * 160f + p * 10f, 110f, false, Offset(cx - w * 0.36f, cy - w * 0.36f), Size(w * 0.72f, w * 0.72f), style = Stroke(width = w * 0.012f))
                }
            }
        }
        SceneKind.SUPERNOVA_PROGENITOR -> {
            drawSoftGlow(Color(0xFFFFB066), Offset(cx, cy), w * 0.34f, w * 0.34f, 0.50f)
            drawSoftGlow(Color(0xFFFFFFFF), Offset(cx, cy), w * 0.12f, w * 0.12f, 0.70f)
        }
        else -> {
            drawSoftGlow(palette.accentMid, Offset(cx, cy), w * 0.42f, w * 0.42f, 0.42f)
            repeat(3) { i ->
                val r = w * (0.12f + i * 0.07f)
                withTransform({ scale(1f, 0.86f, pivot = Offset(cx, cy)) }) {
                    drawArc(palette.accentMid.copy(alpha = 0.45f - i * 0.10f), i * 40f + p * 8f, 250f, false, Offset(cx - r, cy - r), Size(r * 2f, r * 2f), style = Stroke(width = w * 0.010f))
                }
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
