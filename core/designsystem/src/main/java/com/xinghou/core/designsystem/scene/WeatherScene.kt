package com.xinghou.core.designsystem.scene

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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.HeroPalette
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun rnd(i: Int, salt: Int): Float {
    val x = ((i * 1103515245 + salt * 12345) ushr 8) and 0xFFFF
    return x / 65535f
}

private fun mod(x: Float, m: Float): Float = ((x % m) + m) % m

@Composable
fun LegacyHeroScene(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    Canvas(modifier = modifier.fillMaxSize()) {
        when (body.scene.kind) {
            SceneKind.EARTH_NIGHT_CLOUD -> if ((body.climateSpec?.elevationM ?: 0.0) >= 3500.0) {
                drawEarthAlpine(body.condition.contains("夜间"), phase)
            } else {
                drawEarthWeather(body.condition, phase, palette)
            }
            SceneKind.MARS_TWILIGHT -> drawMarsWeather(palette.dustLevel, phase, palette)
            SceneKind.MOON_NIGHT -> drawMoonSurface(body.condition, phase)
            SceneKind.MERCURY_SOLAR -> drawMercuryWeather(phase)
            SceneKind.VENUS_CLOUD -> drawVenusClouds(phase, palette)
            SceneKind.JUPITER_BANDS -> drawGiantObservation("jupiter", phase, palette)
            SceneKind.SATURN_RINGS -> drawGiantObservation("saturn", phase, palette)
            SceneKind.URANUS_BANDS -> drawGiantObservation("uranus", phase, palette)
            SceneKind.NEPTUNE_BANDS -> drawGiantObservation("neptune", phase, palette)
            SceneKind.PLUTO_ICE -> drawPlutoObservation(phase)
            SceneKind.SUN_PHOTOSPHERE -> drawSunObservation(phase)
            SceneKind.DEEP_SEA -> drawDeepSea(phase, palette)
            SceneKind.EXO_ROCKY -> drawExoRocky(body.condition, phase, palette)
            SceneKind.EXO_HOT_JUPITER -> drawExoHotJupiter(phase, palette)
            SceneKind.EXO_SUB_NEPTUNE -> drawExoSubNeptune(phase, palette)
            SceneKind.BLACK_HOLE -> drawBlackHoleLegacy(phase, palette)
            SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR -> drawSupernovaLegacy(phase, palette)
            SceneKind.MAGNETAR -> drawMagnetarLegacy(phase, palette)
            SceneKind.TITAN -> drawTitanLegacy(phase, palette)
            SceneKind.IO -> drawIoLegacy(phase, palette)
            SceneKind.ENCELADUS -> drawEnceladusLegacy(phase, palette)
            SceneKind.HOT_JUPITER -> drawGiantObservation("hot_jupiter", phase, palette)
            SceneKind.LAVA_PLANET -> drawLavaLegacy(phase, palette)
            SceneKind.GALAXY -> drawGalaxyLegacy(phase, palette)
        }
    }
}

/** 覆盖在 Hero 文字之上的尘幕：沙尘越强，温度被半透明尘雾与流线遮挡得越明显。 */
@Composable
fun LegacyWeatherVeil(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    if (palette.dustLevel <= 0f) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val level = palette.dustLevel
        val alpha = 0.08f + 0.26f * level
        // 下半部扬起的尘雾
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0x00C68A4C), Color(0xE6B0763C)),
                startY = h * 0.26f,
                endY = h,
            ),
            topLeft = Offset(0f, h * 0.26f),
            size = Size(w, h * 0.74f),
            alpha = alpha,
        )
        // 飘过温度区域的尘团
        repeat(3) { i ->
            val cx = mod(w * (0.1f + i * 0.42f) + phase * w * (0.55f + i * 0.18f), w * 1.3f) - w * 0.15f
            val cy = h * (0.40f + i * 0.075f)
            drawOval(
                color = Color(0xFFB9874F),
                topLeft = Offset(cx, cy),
                size = Size(w * (0.62f - i * 0.08f), h * (0.13f + 0.04f * level)),
                alpha = (0.12f + 0.20f * level) * (1f - i * 0.15f),
            )
        }
        // 斜向风沙流线
        val streakCount = (4 + (level * 8).toInt()).coerceAtMost(12)
        repeat(streakCount) { i ->
            val speed = 0.7f + rnd(i, 3) * 0.6f
            val y = h * (0.24f + rnd(i, 5) * 0.62f)
            val x = mod(phase * w * 1.4f * speed + rnd(i, 7) * w, w * 1.3f) - w * 0.15f
            val len = w * (0.22f + rnd(i, 9) * 0.24f)
            drawLine(
                color = Color(0xFFD9A566),
                start = Offset(x, y),
                end = Offset(x + len, y - len * 0.26f),
                strokeWidth = (1.2f + rnd(i, 11) * 1.4f).dp.toPx(),
                cap = StrokeCap.Round,
                alpha = (0.10f + 0.24f * level) * (0.6f + rnd(i, 13) * 0.4f),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 可登陆天体：天气动画
// ---------------------------------------------------------------------------

private fun DrawScope.drawEarthAlpine(night: Boolean, phase: Float) {
    val w = size.width
    val h = size.height
    val horizon = h * 0.60f
    val top = if (night) Color(0xFF050A18) else Color(0xFF1A4B8C)
    val low = if (night) Color(0xFF1B2A4A) else Color(0xFF8CB4DE)
    drawRect(Brush.verticalGradient(listOf(top, low), endY = horizon), size = Size(w, horizon))
    if (night) {
        drawStars(90, 0.85f, phase, salt = 331)
        val bandY = h * 0.30f
        drawRect(
            Brush.verticalGradient(
                listOf(Color.Transparent, Color(0x403A4A78), Color.Transparent),
                startY = bandY - h * 0.16f,
                endY = bandY + h * 0.16f,
            ),
            topLeft = Offset(0f, bandY - h * 0.16f),
            size = Size(w, h * 0.32f),
        )
    } else {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xCCFFF4D6), Color(0x33FFF4D6), Color.Transparent),
                center = Offset(w * 0.78f, h * 0.22f),
                radius = w * 0.26f,
            ),
            radius = w * 0.26f,
            center = Offset(w * 0.78f, h * 0.22f),
        )
    }
    val snow = if (night) Color(0xFF7F92B5) else Color(0xFFF2F6FF)
    val shadow = if (night) Color(0xFF2C3854) else Color(0xFF8FA6C4)
    val farRidge = Path().apply {
        moveTo(0f, horizon)
        var x = 0f
        var i = 0
        while (x <= w) {
            val peak = horizon - h * (0.10f + 0.08f * mod(rnd(i, 341) + phase * 0.02f, 1f))
            lineTo(x, peak)
            x += w * 0.06f
            i++
        }
        lineTo(w, horizon + h * 0.06f)
        lineTo(0f, horizon + h * 0.06f)
        close()
    }
    drawPath(farRidge, snow.copy(alpha = if (night) 0.72f else 0.95f))
    val nearRidge = Path().apply {
        moveTo(0f, h)
        lineTo(0f, horizon + h * 0.05f)
        var x = 0f
        var i = 0
        while (x <= w) {
            val peak = horizon + h * (0.01f + 0.05f * mod(rnd(i, 353), 1f))
            lineTo(x, peak)
            x += w * 0.09f
            i++
        }
        lineTo(w, h)
        close()
    }
    drawPath(nearRidge, shadow)
}

private fun DrawScope.drawStars(count: Int, alpha: Float, phase: Float, salt: Int = 1) {
    repeat(count) { i ->
        val x = rnd(i, salt) * size.width
        val y = rnd(i, salt + 17) * size.height * 0.78f
        val twinkle = 0.72f + 0.28f * sin((phase * 2.0 * PI + i).toFloat())
        drawCircle(
            color = Color.White,
            radius = (0.9f + rnd(i, salt + 31) * 1.1f).dp.toPx(),
            center = Offset(x, y),
            alpha = alpha * twinkle,
        )
    }
}

private fun DrawScope.drawMarsWeather(dustLevel: Float, phase: Float, palette: HeroPalette) {
    val w = size.width
    val h = size.height
    if (dustLevel < 0.2f) {
        drawStars(10, 0.18f, phase, salt = 41)
        drawCircle(Color(0x44E2A26B), radius = w * 0.20f, center = Offset(w * 0.82f, h * 0.24f))
        drawCircle(Color(0x66F1C58A), radius = w * 0.085f, center = Offset(w * 0.82f, h * 0.24f))
    } else {
        // 尘暴时太阳只剩一圈模糊暗晕
        val sunAlpha = (0.30f - 0.22f * dustLevel).coerceAtLeast(0.06f)
        drawCircle(Color(0xFFD9A566), radius = w * 0.16f, center = Offset(w * 0.80f, h * 0.25f), alpha = sunAlpha)
    }
    // 分层尘幕：越靠近尘暴层数越多、越厚
    val layers = 3 + (dustLevel * 3f).toInt()
    repeat(layers) { layer ->
        val depth = (layer + 1) / layers.toFloat()
        val count = 4 + layer
        repeat(count) { i ->
            val seed = layer * 31 + i
            val speed = 0.35f + depth * 0.55f + rnd(seed, 3) * 0.35f
            val baseX = rnd(seed, 7) * w * 1.4f
            val cx = mod(baseX + phase * w * 1.3f * speed, w * 1.5f) - w * 0.25f
            val cy = h * (0.22f + depth * 0.30f + rnd(seed, 11) * 0.18f)
            val cloudW = w * (0.55f + rnd(seed, 13) * 0.45f)
            val cloudH = h * (0.10f + rnd(seed, 17) * 0.07f)
            val baseAlpha = 0.07f + 0.20f * dustLevel
            drawOval(
                color = if (layer % 2 == 0) Color(0xFFC08A50) else Color(0xFF9A6A3A),
                topLeft = Offset(cx, cy),
                size = Size(cloudW, cloudH),
                alpha = baseAlpha * depth,
            )
        }
    }
    // 贴地流沙
    repeat(9) { i ->
        val speed = 0.9f + rnd(i, 23) * 0.7f
        val y = h * (0.56f + rnd(i, 29) * 0.26f)
        val x = mod(rnd(i, 37) * w + phase * w * 1.5f * speed, w * 1.3f) - w * 0.15f
        val len = w * (0.14f + rnd(i, 43) * 0.22f)
        drawLine(
            color = Color(0xFFE0B070),
            start = Offset(x, y),
            end = Offset(x + len, y - len * 0.16f),
            strokeWidth = (1.0f + rnd(i, 47) * 1.2f).dp.toPx(),
            cap = StrokeCap.Round,
            alpha = 0.10f + 0.30f * dustLevel,
        )
    }
    // 暗色地表剪影
    drawOval(
        color = Color(0xCC150B09),
        topLeft = Offset(-w * 0.2f, h * 0.68f),
        size = Size(w * 1.4f, h * 0.42f),
    )
}

private fun DrawScope.drawEarthWeather(condition: String, phase: Float, palette: HeroPalette) {
    val w = size.width
    val h = size.height
    val rainy = condition.contains("雨") || condition.contains("雷")
    val snowy = condition.contains("雪")
    val clear = condition == "晴" || condition == "晴 夜间"
    drawStars(if (clear) 16 else 6, 0.22f, phase, salt = 61)
    // 柔和月光
    drawCircle(Color(0x33A9B9D8), radius = w * 0.34f, center = Offset(w * 0.78f, h * 0.16f))
    // 云层
    val layers = if (clear) 2 else 4
    repeat(layers) { layer ->
        val depth = (layer + 1) / layers.toFloat()
        repeat(4) { i ->
            val seed = layer * 19 + i
            val speed = 0.25f + depth * 0.5f
            val cx = mod(rnd(seed, 5) * w * 1.3f + phase * w * 1.2f * speed, w * 1.4f) - w * 0.2f
            val cy = h * (0.18f + depth * 0.38f + rnd(seed, 9) * 0.16f)
            drawOval(
                color = if (snowy) Color(0xFFB9C6E0) else Color(0xFF3E4D74),
                topLeft = Offset(cx, cy),
                size = Size(w * (0.48f + rnd(seed, 13) * 0.4f), h * (0.10f + rnd(seed, 17) * 0.07f)),
                alpha = (0.10f + 0.16f * depth) * (if (clear) 0.7f else 1f),
            )
        }
    }
    if (rainy) {
        repeat(26) { i ->
            val x = rnd(i, 71) * w
            val y = mod(rnd(i, 73) * h + phase * h * 2.2f, h * 0.75f) + h * 0.10f
            drawLine(
                color = Color(0xFFADD8F5),
                start = Offset(x, y),
                end = Offset(x - w * 0.02f, y + h * 0.075f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
                alpha = 0.32f,
            )
        }
    }
    if (snowy) {
        repeat(30) { i ->
            val x = mod(rnd(i, 79) * w + phase * w * 0.35f, w)
            val y = mod(rnd(i, 83) * h + phase * h * 0.9f, h * 0.78f) + h * 0.08f
            drawCircle(Color.White, radius = (1.0f + rnd(i, 89)).dp.toPx(), center = Offset(x, y), alpha = 0.55f)
        }
    }
    drawOval(
        color = Color(0xAA0A0E1E),
        topLeft = Offset(-w * 0.18f, h * 0.68f),
        size = Size(w * 1.36f, h * 0.42f),
    )
}

private fun DrawScope.drawMoonSurface(condition: String, phase: Float) {
    val w = size.width
    val h = size.height
    drawStars(26, 0.34f, phase, salt = 101)
    // 月面地平线
    drawOval(
        color = Color(0xDD1A2338),
        topLeft = Offset(-w * 0.25f, h * 0.70f),
        size = Size(w * 1.5f, h * 0.46f),
    )
    // 环形山剪影
    repeat(3) { i ->
        drawOval(
            color = Color(0x8825324D),
            topLeft = Offset(w * (0.08f + i * 0.28f), h * (0.74f + i * 0.02f)),
            size = Size(w * 0.22f, h * 0.05f),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
    if (!condition.contains("月夜")) {
        drawCircle(Color(0x33FFF5E0), radius = w * 0.16f, center = Offset(w * 0.82f, h * 0.26f))
    }
}

private fun DrawScope.drawMercuryWeather(phase: Float) {
    val w = size.width
    val h = size.height
    val pulse = 0.9f + 0.1f * sin((phase * 2.0 * PI).toFloat())
    drawCircle(Color(0x55FFF1D0), radius = w * 0.30f * pulse, center = Offset(w * 0.72f, h * 0.28f))
    drawCircle(Color(0xCCFFF5E0), radius = w * 0.125f, center = Offset(w * 0.72f, h * 0.28f))
    // 日冕射线
    repeat(10) { i ->
        val a = (i / 10f) * 2f * PI.toFloat()
        val r0 = w * 0.15f
        val r1 = w * (0.20f + 0.03f * sin((phase * 2.0 * PI + i).toFloat()))
        drawLine(
            color = Color(0x44FFF1D0),
            start = Offset(w * 0.72f + cos(a) * r0, h * 0.28f + sin(a) * r0),
            end = Offset(w * 0.72f + cos(a) * r1, h * 0.28f + sin(a) * r1),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
    drawOval(
        color = Color(0xCC0B0B0D),
        topLeft = Offset(-w * 0.3f, h * 0.74f),
        size = Size(w * 1.6f, h * 0.44f),
    )
}

private fun DrawScope.drawVenusClouds(phase: Float, palette: HeroPalette) {
    val w = size.width
    val h = size.height
    repeat(5) { layer ->
        val depth = (layer + 1) / 5f
        repeat(4) { i ->
            val seed = layer * 23 + i
            val speed = 0.2f + depth * 0.45f
            val cx = mod(rnd(seed, 3) * w * 1.3f + phase * w * 1.2f * speed, w * 1.4f) - w * 0.2f
            val cy = h * (0.14f + depth * 0.56f + rnd(seed, 13) * 0.08f)
            drawOval(
                color = if (layer % 2 == 0) palette.accentMid else palette.accentEnd,
                topLeft = Offset(cx, cy),
                size = Size(w * (0.62f + rnd(seed, 19) * 0.4f), h * (0.09f + rnd(seed, 29) * 0.05f)),
                alpha = 0.08f + 0.14f * depth,
            )
        }
    }
    drawOval(
        color = Color(0x88160E08),
        topLeft = Offset(-w * 0.2f, h * 0.72f),
        size = Size(w * 1.4f, h * 0.42f),
    )
}

private fun DrawScope.drawPlutoObservation(phase: Float) {
    val w = size.width
    val h = size.height
    drawStars(24, 0.42f, phase, salt = 131)
    // 遥远微弱的太阳
    drawCircle(Color(0x88F8D692), radius = w * 0.022f, center = Offset(w * 0.80f, h * 0.22f))
    drawCircle(Color(0x22F8D692), radius = w * 0.09f, center = Offset(w * 0.80f, h * 0.22f))
    // 冰面与薄霾
    drawRect(
        brush = Brush.verticalGradient(listOf(Color(0x00B9D8F0), Color(0x55B9D8F0)), startY = h * 0.48f, endY = h * 0.72f),
    )
    drawOval(
        color = Color(0xCC0A0D17),
        topLeft = Offset(-w * 0.2f, h * 0.70f),
        size = Size(w * 1.4f, h * 0.46f),
    )
}

private fun DrawScope.drawDeepSea(phase: Float, palette: HeroPalette) {
    val w = size.width
    val h = size.height
    // 超深渊无光：柔和海雪粒子缓慢下沉，极稀疏生物发光柔点
    repeat(26) { i ->
        val seed = rnd(i, 163)
        val x = seed * w
        val y = h - mod(rnd(i, 167) * h + phase * h * 0.12f, h)
        val radius = (0.8f + rnd(i, 173) * 1.8f).dp.toPx()
        val twinkle = 0.45f + 0.55f * sin((phase * 2.0 * PI + i).toFloat())
        drawCircle(
            color = Color(0x8C8FC4E8),
            radius = radius,
            center = Offset(x, y),
            alpha = 0.05f + 0.10f * twinkle,
        )
    }
    repeat(4) { i ->
        val x = rnd(i, 181) * w
        val y = h * (0.25f + rnd(i, 191) * 0.6f)
        val pulse = 0.5f + 0.5f * sin((phase * 2.0 * PI + i * 1.7f).toFloat())
        drawCircle(Color(0x5530B8CC), radius = 9.dp.toPx(), center = Offset(x, y), alpha = 0.05f + 0.08f * pulse)
        drawCircle(Color(0x9930B8CC), radius = 2.dp.toPx(), center = Offset(x, y), alpha = 0.12f + 0.18f * pulse)
    }
    drawOval(
        color = palette.contentBottom.copy(alpha = 0.55f),
        topLeft = Offset(-w * 0.25f, h * 0.78f),
        size = Size(w * 1.5f, h * 0.4f),
    )
}

// ---------------------------------------------------------------------------
// 不可登陆天体：航天器观测视角
// ---------------------------------------------------------------------------

private fun DrawScope.drawGiantObservation(body: String, phase: Float, palette: HeroPalette) {
    val w = size.width
    val h = size.height
    val horizon = h * (0.62f + 0.012f * sin((phase * 2f * PI.toFloat()) * 2.0f))
    val skyLow = when (body) {
        "saturn" -> Color(0xFFA98752)
        "uranus" -> Color(0xFF3C7B84)
        "neptune" -> Color(0xFF295092)
        "exo_hot_jupiter", "hot_jupiter" -> Color(0xFF8A4A2A)
        "exo_sub_neptune" -> Color(0xFF36617D)
        else -> Color(0xFF7E4C24)
    }
    drawRect(
        brush = Brush.verticalGradient(listOf(palette.top, skyLow), startY = 0f, endY = horizon),
        topLeft = Offset.Zero,
        size = Size(w, horizon),
    )
    drawCircle(
        brush = Brush.radialGradient(
            listOf(palette.accentEnd.copy(alpha = 0.55f), Color.Transparent),
            center = Offset(w * 0.76f, horizon - h * 0.05f),
            radius = w * 0.5f,
        ),
        radius = w * 0.5f,
        center = Offset(w * 0.76f, horizon - h * 0.05f),
    )
    if (body == "saturn") {
        drawArc(
            color = palette.accentStart,
            startAngle = 196f,
            sweepAngle = 34f,
            useCenter = false,
            topLeft = Offset(w * 0.08f, h * 0.04f),
            size = Size(w * 0.92f, h * 0.48f),
            alpha = 0.22f,
            style = Stroke(width = 5.dp.toPx()),
        )
    }
    if (body == "uranus") {
        drawArc(
            color = palette.accentStart,
            startAngle = 200f,
            sweepAngle = 26f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, h * 0.10f),
            size = Size(w * 0.80f, h * 0.40f),
            alpha = 0.14f,
            style = Stroke(width = 1.5.dp.toPx()),
        )
    }
    // 透视云海
    repeat(18) { i ->
        val k = i / 18f
        val y = horizon + (h - horizon) * (k * k)
        val drift = mod(phase * w * 0.4f * (0.3f + k) + i * 53f, w * 1.4f) - w * 0.2f
        val color = if (i % 2 == 0) palette.accentStart else palette.accentMid
        drawOval(
            color = color,
            topLeft = Offset(drift * 0.25f, y - h * 0.01f),
            size = Size(w * 1.4f, h * (0.022f + 0.035f * (1f - k))),
            alpha = 0.16f + 0.24f * (1f - k),
        )
    }
    drawRect(
        brush = Brush.verticalGradient(
            listOf(skyLow.copy(alpha = 0f), skyLow.copy(alpha = 0.7f)),
            startY = horizon - h * 0.07f,
            endY = horizon + h * 0.04f,
        ),
        topLeft = Offset(0f, horizon - h * 0.07f),
        size = Size(w, h * 0.11f),
    )
    if (body == "jupiter") {
        drawOval(
            color = Color(0xFFD9734F),
            topLeft = Offset(w * 0.52f, horizon + h * 0.04f),
            size = Size(w * 0.30f, h * 0.10f),
            alpha = 0.45f,
        )
    } else if (body == "neptune") {
        drawOval(
            color = Color(0xFF17264A),
            topLeft = Offset(w * 0.56f, horizon + h * 0.05f),
            size = Size(w * 0.24f, h * 0.08f),
            alpha = 0.45f,
        )
    }
}

private fun noStreet(phase: Float): Float = sin((phase * 2.0 * PI).toFloat())

private fun DrawScope.drawSunObservation(phase: Float) {
    val w = size.width
    val h = size.height
    val horizon = h * (0.60f + 0.016f * sin((phase * 2f * PI.toFloat()) * 3.0f))
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF3A1006), Color(0xFF1A0704)),
            startY = 0f,
            endY = horizon,
        ),
        topLeft = Offset.Zero,
        size = Size(w, horizon),
    )
    // 日冕辉光与日珥弧
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color.Transparent, Color(0x88FF7A2E)),
            startY = horizon - h * 0.16f,
            endY = horizon,
        ),
        topLeft = Offset(0f, horizon - h * 0.16f),
        size = Size(w, h * 0.16f),
    )
    repeat(2) { i ->
        val arc = Path().apply {
            moveTo(w * (0.12f + i * 0.42f), horizon - h * 0.12f)
            quadraticTo(w * (0.34f + i * 0.42f), horizon - h * (0.46f + 0.06f * sin((phase * 2f * PI + i).toFloat())), w * (0.58f + i * 0.42f), horizon - h * 0.12f)
        }
        drawPath(arc, Color(0x66FF7A2E), style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
    }
    // 沸腾等离子海面
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFFC4621E), Color(0xFF7A2A0C), Color(0xFF200805)),
            startY = horizon,
            endY = h,
        ),
        topLeft = Offset(0f, horizon),
        size = Size(w, h - horizon),
    )
    repeat(30) { i ->
        val k = rnd(i, 191)
        val y = horizon + (h - horizon) * (k * k)
        val scale = 0.4f + k * 0.9f
        val breath = 0.5f + 0.5f * sin((phase * 2.0 * PI + i * 1.3).toFloat())
        val x = mod(rnd(i, 193) * w + phase * w * 0.08f * k, w)
        drawOval(
            color = if (i % 2 == 0) Color(0x66FFD27A) else Color(0x557A2A0C),
            topLeft = Offset(x - 18.dp.toPx() * scale, y - 7.dp.toPx() * scale),
            size = Size(36.dp.toPx() * scale, 14.dp.toPx() * scale),
            alpha = 0.22f + 0.22f * breath,
        )
    }
    drawOval(
        color = Color(0xCC3A1206),
        topLeft = Offset(w * 0.52f, horizon + (h - horizon) * 0.10f),
        size = Size(w * 0.18f, h * 0.035f),
    )
}

private fun DrawScope.drawExoRocky(condition: String, phase: Float, palette: HeroPalette) {
    val w = size.width
    val h = size.height
    drawStars(28, 0.36f, phase, salt = 211)
    // 红矮星微弱光晕（晨昏带）
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0x55F2A26B), Color.Transparent),
            center = Offset(w * 0.16f, h * 0.30f),
            radius = w * 0.42f,
        ),
        radius = w * 0.42f,
        center = Offset(w * 0.16f, h * 0.30f),
    )
    drawCircle(Color(0xFFF6C08A), radius = w * 0.035f, center = Offset(w * 0.16f, h * 0.30f))
    // 薄云
    repeat(3) { i ->
        val seed = i * 37
        val cx = mod(rnd(seed, 3) * w * 1.2f + phase * w * 0.8f * (0.4f + i * 0.2f), w * 1.4f) - w * 0.2f
        val cy = h * (0.34f + i * 0.10f)
        drawOval(
            color = palette.accentStart,
            topLeft = Offset(cx, cy),
            size = Size(w * (0.38f + rnd(seed, 7) * 0.25f), h * 0.075f),
            alpha = 0.10f + 0.04f * i,
        )
    }
    drawOval(
        color = Color(0xCC0A1220),
        topLeft = Offset(-w * 0.2f, h * 0.70f),
        size = Size(w * 1.4f, h * 0.46f),
    )
}

private fun DrawScope.drawExoHotJupiter(phase: Float, palette: HeroPalette) {
    drawGiantObservation("exo_hot_jupiter", phase, palette)
}

private fun DrawScope.drawExoSubNeptune(phase: Float, palette: HeroPalette) {
    drawGiantObservation("exo_sub_neptune", phase, palette)
}


// ---------------------------------------------------------------------------
// 特殊天体：硬科幻观测点场景（API<33 回退，AGSL 在 ShaderScene 中）
// ---------------------------------------------------------------------------

private fun DrawScope.drawBlackHoleLegacy(phase: Float, palette: HeroPalette) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(palette.top, palette.mid, palette.bottom)))
    val c = Offset(w * 0.55f, h * 0.42f)
    drawCircle(Color(0xFF0A0508), radius = w * 0.20f, center = c)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFD9A0), Color(0xFFFF7A2E), Color.Transparent), center = c, radius = w * 0.34f), radius = w * 0.34f, center = c)
    drawCircle(Color(0xFF050305), radius = w * 0.145f, center = c)
    drawArc(Color(0xFFFFC46A), 190f, 160f, false, topLeft = Offset(c.x - w * 0.32f, c.y - w * 0.09f), size = Size(w * 0.64f, w * 0.18f), style = Stroke(width = (w * 0.012f).coerceAtLeast(2f)))
    val a = (phase * 2 * PI).toFloat()
    drawCircle(Color(0xFFFFF0C8), radius = w * 0.025f, center = Offset(c.x + cos(a) * w * 0.22f, c.y + sin(a) * w * 0.06f))
}

private fun DrawScope.drawSupernovaLegacy(phase: Float, palette: HeroPalette) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(palette.top, palette.mid, palette.bottom)))
    val c = Offset(w * 0.5f, h * 0.44f)
    repeat(4) { i ->
        val r = w * (0.14f + i * 0.055f) * (0.94f + 0.06f * sin((phase * 2 * PI + i).toFloat()))
        drawCircle(if (i % 2 == 0) Color(0x88FF9A4A) else Color(0x669AD4F0), radius = r, center = c, style = Stroke(width = (w * 0.012f).coerceAtLeast(2f)))
    }
    drawCircle(Color(0xCCFFF2D0), radius = w * 0.035f, center = c)
}

private fun DrawScope.drawMagnetarLegacy(phase: Float, palette: HeroPalette) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(palette.top, palette.mid, palette.bottom)))
    val c = Offset(w * 0.5f, h * 0.44f)
    drawCircle(Color(0xFFBFE6FF), radius = w * 0.07f, center = c)
    repeat(6) { i ->
        val r = w * (0.12f + i * 0.055f)
        drawArc(Color(0x88BFE6FF), 200f + i * 12f + phase * 40f, 140f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(width = (w * 0.008f).coerceAtLeast(1.5f)))
    }
}

private fun DrawScope.drawTitanLegacy(phase: Float, palette: HeroPalette) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF3A2A16), Color(0xFFB07A32), Color(0xFF6B4A1E))), size = Size(w, h * 0.68f))
    drawRect(Brush.verticalGradient(listOf(Color(0xFF2A1C0E), Color(0xFF120C06))), topLeft = Offset(0f, h * 0.68f), size = Size(w, h * 0.32f))
    repeat(5) { i ->
        val x = ((phase + i * 0.21f) % 1f) * w
        drawOval(Color(0x44FFD28A), Offset(x - w * 0.18f, h * (0.18f + i * 0.08f)), Size(w * 0.36f, h * 0.06f))
    }
}

private fun DrawScope.drawIoLegacy(phase: Float, palette: HeroPalette) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF120A08), Color(0xFF4A2A12), Color(0xFF1A0E06))), size = Size(w, h * 0.62f))
    drawRect(Color(0xFF2A1A0A), Offset(0f, h * 0.62f), Size(w, h * 0.38f))
    val x = w * 0.35f
    drawOval(Color(0xCCFFB347), Offset(x - w * 0.12f, h * 0.50f), Size(w * 0.24f, h * 0.08f))
    repeat(3) { i -> drawLine(Color(0x88FFD27A), Offset(x + i * w * 0.02f, h * 0.50f), Offset(x + (i - 1) * w * 0.06f, h * 0.16f), strokeWidth = (w * 0.015f).coerceAtLeast(2f)) }
}

private fun DrawScope.drawEnceladusLegacy(phase: Float, palette: HeroPalette) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF040A14), Color(0xFF0E2434), Color(0xFF1A3648))))
    drawRect(Color(0xFFDCEAF4), Offset(0f, h * 0.68f), Size(w, h * 0.32f))
    repeat(4) { i ->
        val x = w * (0.25f + i * 0.16f)
        drawLine(Color(0x88DCEAF4), Offset(x, h * 0.68f), Offset(x + (i - 1.5f) * w * 0.03f, h * 0.24f), strokeWidth = (w * 0.012f).coerceAtLeast(2f))
    }
}

private fun DrawScope.drawGalaxyLegacy(phase: Float, palette: HeroPalette) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF050714), palette.mid, Color(0xFF090B18))))
    repeat(140) { i ->
        val x = rnd(i, 501) * w
        val y = rnd(i, 503) * h
        val alpha = 0.35f + 0.55f * rnd(i, 507)
        val radius = (0.55f + rnd(i, 509) * 1.25f).dp.toPx()
        drawCircle(if (i % 11 == 0) Color(0xFFFFE7A0) else Color(0xFFCDE2FF), radius = radius, center = Offset(x, y), alpha = alpha)
    }
    val band = Path().apply {
        moveTo(-w * 0.12f, h * 0.62f)
        cubicTo(w * 0.20f, h * 0.42f, w * 0.70f, h * 0.20f, w * 1.12f, h * 0.38f)
        lineTo(w * 1.12f, h * 0.54f)
        cubicTo(w * 0.72f, h * 0.38f, w * 0.22f, h * 0.58f, -w * 0.12f, h * 0.78f)
        close()
    }
    drawPath(band, Color(0x66B5C7FF))
    val p = (phase * 2 * PI).toFloat()
    drawCircle(Color(0xFFFFF2C8), radius = w * 0.018f, center = Offset(w * (0.72f + 0.03f * cos(p)), h * (0.30f + 0.02f * sin(p))))
}

private fun DrawScope.drawLavaLegacy(phase: Float, palette: HeroPalette) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF1A0A04), Color(0xFF6A2208), Color(0xFF2A0C04))))
    drawOval(Color(0xFFE0601E), Offset(-w * 0.1f, h * 0.58f), Size(w * 1.2f, h * 0.42f))
    repeat(5) { i ->
        val x = w * (0.1f + i * 0.2f)
        drawOval(Color(0xAAFFD27A), Offset(x, h * (0.64f + 0.04f * sin((phase * 2 * PI + i).toFloat()))), Size(w * 0.14f, h * 0.025f))
    }
}
