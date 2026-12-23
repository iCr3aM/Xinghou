package com.xinghou.feature.weather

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
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class HeroPalette(
    val top: Color,
    val mid: Color,
    val bottom: Color,
    val accentStart: Color,
    val accentMid: Color,
    val accentEnd: Color,
    val dustLevel: Float,
)

/** 按当前天气状态推导 Hero 色板：火星沙尘分级改色，地球雨雪降温，其余天体沿用场景色板。 */
fun heroPalette(body: CelestialBody): HeroPalette {
    val scene = body.scene
    val accentStart = Color(scene.accentStartColor)
    val accentMid = Color(scene.accentMidColor)
    val accentEnd = Color(scene.accentEndColor)
    if (body.parentBodyId == "mars") {
        val condition = body.condition
        return when {
            condition.contains("尘暴") -> HeroPalette(
                Color(0xFF3B2410), Color(0xFF7A4A1E), Color(0xFF241208),
                accentStart, accentMid, accentEnd, dustLevel = 1.0f,
            )
            condition.contains("高尘") -> HeroPalette(
                Color(0xFF33201A), Color(0xFF6B3B1B), Color(0xFF1F110F),
                accentStart, accentMid, accentEnd, dustLevel = 0.68f,
            )
            condition.contains("扬尘") -> HeroPalette(
                Color(0xFF2E1E1C), Color(0xFF5C3220), Color(0xFF1C1212),
                accentStart, accentMid, accentEnd, dustLevel = 0.35f,
            )
            else -> HeroPalette(
                Color(scene.topColor), Color(scene.midColor), Color(scene.bottomColor),
                accentStart, accentMid, accentEnd, dustLevel = 0f,
            )
        }
    }
    if (body.parentBodyId == "earth" && (body.condition.contains("雨") || body.condition.contains("雪"))) {
        val snow = body.condition.contains("雪")
        return HeroPalette(
            if (snow) Color(0xFF232B3E) else Color(0xFF141C30),
            if (snow) Color(0xFF39445C) else Color(0xFF1F2E4C),
            Color(scene.bottomColor),
            accentStart, accentMid, accentEnd, dustLevel = 0f,
        )
    }
    return HeroPalette(
        Color(scene.topColor), Color(scene.midColor), Color(scene.bottomColor),
        accentStart, accentMid, accentEnd, dustLevel = 0f,
    )
}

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
            SceneKind.EARTH_NIGHT_CLOUD -> drawEarthWeather(body.condition, phase, palette)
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
            SceneKind.DEEP_SEA -> drawDeepSea(phase)
            SceneKind.EXO_ROCKY -> drawExoRocky(body.condition, phase, palette)
            SceneKind.EXO_HOT_JUPITER -> drawExoHotJupiter(phase, palette)
            SceneKind.EXO_SUB_NEPTUNE -> drawExoSubNeptune(phase, palette)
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

private fun DrawScope.drawDeepSea(phase: Float) {
    val w = size.width
    val h = size.height
    repeat(6) { index ->
        val y = h * (0.16f + index * 0.11f)
        drawLine(
            Color(0x224B86B8),
            Offset(-w * 0.1f, y),
            Offset(w * 1.1f, y - h * 0.02f),
            strokeWidth = 2.dp.toPx(),
        )
    }
    // 隐约透下的光柱
    repeat(4) { i ->
        val x = mod(rnd(i, 151) * w + phase * w * 0.16f, w * 1.2f) - w * 0.1f
        drawLine(
            color = Color(0xFF8FC4E8),
            start = Offset(x, 0f),
            end = Offset(x + w * 0.18f, h * 0.82f),
            strokeWidth = (6f + rnd(i, 157) * 8f).dp.toPx(),
            cap = StrokeCap.Round,
            alpha = 0.05f + 0.05f * sin((phase * 2.0 * PI + i).toFloat()),
        )
    }
    // 缓慢上浮的颗粒
    repeat(18) { i ->
        val x = rnd(i, 163) * w
        val y = h - mod(rnd(i, 167) * h + phase * h * 0.4f, h)
        drawCircle(Color(0x338FC4E8), radius = (1f + rnd(i, 173) * 1.4f).dp.toPx(), center = Offset(x, y))
    }
    drawOval(
        color = Color(0xCC040B1C),
        topLeft = Offset(-w * 0.25f, h * 0.72f),
        size = Size(w * 1.5f, h * 0.46f),
    )
}

// ---------------------------------------------------------------------------
// 不可登陆天体：航天器观测视角
// ---------------------------------------------------------------------------

private fun DrawScope.drawGiantObservation(body: String, phase: Float, palette: HeroPalette) {
    val w = size.width
    val h = size.height
    drawStars(30, 0.30f, phase, salt = 181 + body.hashCode() % 7)
    val cx = w * 0.78f + noStreet(phase) * w * 0.015f
    val cy = h * 0.52f
    val r = h * 0.46f
    val planetPath = Path().apply { addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r)) }
    clipPath(planetPath) {
        drawCircle(Color(0xFF141A2A), radius = r, center = Offset(cx, cy))
        // 条带：随 phase 轻微平移，形成镜头缓动感
        repeat(7) { i ->
            val bandY = cy - r + (i + 0.5f) / 7f * r * 2f + sin((phase * 2.0 * PI).toFloat()) * r * 0.012f
            val bandColor = when (body) {
                "jupiter" -> if (i % 2 == 0) palette.accentStart else palette.accentMid
                "saturn" -> if (i % 2 == 0) palette.accentStart else palette.accentMid
                "uranus" -> if (i % 2 == 0) palette.accentStart else palette.accentMid
                else -> if (i % 2 == 0) palette.accentMid else palette.accentEnd
            }
            drawOval(
                color = bandColor,
                topLeft = Offset(cx - r * 0.95f, bandY - r * 0.11f),
                size = Size(r * 1.9f, r * 0.20f),
                alpha = 0.16f + 0.08f * (i % 2),
            )
        }
        // 行星特征：大红斑 / 海王星暗斑 / 天王星细环
        if (body == "jupiter") {
            drawOval(
                color = Color(0xFFD9734F),
                topLeft = Offset(cx + r * 0.12f, cy + r * 0.22f),
                size = Size(r * 0.34f, r * 0.18f),
                alpha = 0.55f,
            )
        } else if (body == "neptune") {
            drawOval(
                color = Color(0xFF17264A),
                topLeft = Offset(cx - r * 0.42f, cy + r * 0.10f),
                size = Size(r * 0.30f, r * 0.13f),
                alpha = 0.65f,
            )
        }
    }
    // 边缘大气辉光
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.Transparent, Color.Transparent, palette.accentStart.copy(alpha = 0.35f), Color.Transparent),
            center = Offset(cx, cy),
            radius = r * 1.20f,
        ),
        radius = r * 1.20f,
        center = Offset(cx, cy),
    )
    // 土星环
    if (body == "saturn") {
        repeat(3) { i ->
            drawOval(
                color = palette.accentStart,
                topLeft = Offset(cx - r * (1.55f - i * 0.12f), cy - r * (0.42f - i * 0.05f)),
                size = Size(r * (3.1f - i * 0.24f), r * (0.84f - i * 0.10f)),
                alpha = 0.26f - i * 0.05f,
                style = Stroke(width = (3.2f - i * 0.6f).dp.toPx()),
            )
        }
    }
    if (body == "uranus") {
        drawOval(
            color = palette.accentStart,
            topLeft = Offset(cx - r * 1.10f, cy - r * 0.16f),
            size = Size(r * 2.2f, r * 0.32f),
            alpha = 0.22f,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

private fun noStreet(phase: Float): Float = sin((phase * 2.0 * PI).toFloat())

private fun DrawScope.drawSunObservation(phase: Float) {
    val w = size.width
    val h = size.height
    // 日冕外晕
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0xCCF6B85C), Color(0x66F6B85C), Color.Transparent),
            center = Offset(w * 0.76f, h * 0.30f),
            radius = w * 0.62f,
        ),
        radius = w * 0.62f,
        center = Offset(w * 0.76f, h * 0.30f),
    )
    drawCircle(Color(0xBBF6C453), radius = w * 0.24f, center = Offset(w * 0.76f, h * 0.30f))
    // 米粒组织：缓慢明暗呼吸
    repeat(26) { i ->
        val x = rnd(i, 191) * w
        val y = rnd(i, 193) * h * 0.62f
        val breath = 0.55f + 0.45f * sin((phase * 2.0 * PI + i * 1.7).toFloat())
        drawCircle(
            color = if (i % 2 == 0) Color(0x33FFF1C9) else Color(0x33A6541E),
            radius = (6f + rnd(i, 197) * 14f).dp.toPx(),
            center = Offset(x, y),
            alpha = 0.35f * breath,
        )
    }
    // 日冕射线
    repeat(12) { i ->
        val a = (i / 12f) * 2f * PI.toFloat()
        val r0 = w * 0.28f
        val r1 = w * (0.34f + 0.05f * sin((phase * 2.0 * PI + i * 2).toFloat()))
        drawLine(
            color = Color(0x55F6B957),
            start = Offset(w * 0.76f + cos(a) * r0, h * 0.30f + sin(a) * r0),
            end = Offset(w * 0.76f + cos(a) * r1, h * 0.30f + sin(a) * r1),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
    drawOval(
        color = Color(0xCC140B06),
        topLeft = Offset(-w * 0.25f, h * 0.74f),
        size = Size(w * 1.5f, h * 0.42f),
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
    val w = size.width
    val h = size.height
    drawStars(26, 0.30f, phase, salt = 241)
    val cx = w * 0.80f
    val cy = h * 0.50f
    val r = h * 0.40f
    // 炽热昼面弧光
    drawCircle(Color(0x33E8895E), radius = r * 1.26f, center = Offset(cx, cy))
    val path = Path().apply { addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r)) }
    clipPath(path) {
        drawCircle(Color(0xFF2A1220), radius = r, center = Offset(cx, cy))
        repeat(6) { i ->
            val bandY = cy - r + (i + 0.5f) / 6f * r * 2f + noStreet(phase) * r * 0.014f
            drawOval(
                color = if (i % 2 == 0) palette.accentMid else palette.accentStart,
                topLeft = Offset(cx - r * 0.95f, bandY - r * 0.10f),
                size = Size(r * 1.9f, r * 0.17f),
                alpha = 0.22f + 0.10f * sin((phase * 2.0 * PI + i).toFloat()),
            )
        }
    }
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color.Transparent, palette.accentMid.copy(alpha = 0.45f), Color.Transparent),
            center = Offset(cx, cy),
            radius = r * 1.18f,
        ),
        radius = r * 1.18f,
        center = Offset(cx, cy),
    )
    // 恒星反光
    drawCircle(Color(0x44FFFFFF), radius = w * 0.06f, center = Offset(w * 0.12f, h * 0.22f))
}

private fun DrawScope.drawExoSubNeptune(phase: Float, palette: HeroPalette) {
    val w = size.width
    val h = size.height
    drawStars(28, 0.34f, phase, salt = 271)
    val cx = w * 0.76f
    val cy = h * 0.56f
    val r = h * 0.34f
    // 厚大气边缘辉光
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0xFF1A3048), Color(0xFF25486A), Color(0x888FC4E8), Color.Transparent),
            center = Offset(cx, cy),
            radius = r * 1.24f,
        ),
        radius = r * 1.24f,
        center = Offset(cx, cy),
    )
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(cx - r, cy - r * 0.96f, cx + r, cy + r * 0.96f)) }) {
        repeat(4) { i ->
            val y = cy - r * 0.8f + i * r * 0.45f + noStreet(phase) * r * 0.02f
            drawOval(
                color = if (i % 2 == 0) palette.accentMid else palette.accentStart,
                topLeft = Offset(cx - r, y),
                size = Size(r * 2f, r * 0.22f),
                alpha = 0.18f,
            )
        }
    }
}
