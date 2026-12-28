package com.xinghou.feature.weather.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.weatherscene.CloudMorph
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.PrecipKind
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.WeatherPreset
import kotlin.math.sin

/**
 * 气候前景遮挡层：参考小米天气“云穿文字”思路，在英雄区文字之上叠加漂移云幕与近景降水，
 * 让文字被半透明气候层真实覆盖、产生纵深；所有元素仍保持低不透明度，确保标题与温度可读。
 */
@Composable
fun ClimateForegroundOverlay(
    plan: FramePlan,
    paused: Boolean,
    modifier: Modifier = Modifier,
    scrolling: () -> Boolean = { false },
) {
    if (!plan.animated || plan.tier == QualityTier.STATIC) return
    val motionEnabled = LocalMotionEnabled.current
    val time = remember(plan.bodyId) { mutableFloatStateOf(2.4f) }
    val layerPaused = paused || !motionEnabled
    LaunchedEffect(plan.bodyId, layerPaused) {
        if (layerPaused) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
            last = now
            // 拖动/落位期间冻结前景计时但不重启协程、不重组页面。
            if (!scrolling()) {
                time.floatValue = (time.floatValue + dt) % 240f
            }
        }
    }
    val reduced = plan.tier == QualityTier.LITE || plan.tier == QualityTier.LOW
    val seed = remember(plan.bodyId) { plan.bodyId.hashCode() }
    val cloudLight = Color(plan.cloudLightArgb)
    val cloudDark = Color(plan.cloudDarkArgb)
    val precipColor = Color(plan.precip.colorArgb)
    val cloudCount = when {
        plan.cloudMorph == CloudMorph.NONE -> 0
        reduced -> 2
        else -> 4
    }
    val cloudStrength = when (plan.preset) {
        WeatherPreset.CLEAR_DAY, WeatherPreset.CLEAR_NIGHT -> 0f
        WeatherPreset.PARTLY -> 0.52f
        WeatherPreset.CLOUDY, WeatherPreset.FOG, WeatherPreset.HAZE, WeatherPreset.DUST -> 0.78f
        else -> 1f
    } * if (plan.cloudMorph == CloudMorph.NONE) 0f else 1f
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val t = time.floatValue
        if (cloudCount > 0 && cloudStrength > 0.01f) {
            drawCloudVeils(w, h, t, cloudCount, cloudStrength, cloudLight, cloudDark, seed)
        }
        val precip = plan.precip
        if (precip.kind == PrecipKind.NONE || precip.intensity <= 0.01f) return@Canvas
        val intensity = precip.intensity.coerceIn(0f, 1f)
        val countScale = if (reduced) 0.62f else 1f
        when (precip.kind) {
            PrecipKind.RAIN -> drawRainForeground(w, h, t, intensity * countScale, precip.windSlope, precipColor, seed)
            PrecipKind.SNOW -> drawSnowForeground(w, h, t, intensity * countScale, precip.windSlope, seed)
            PrecipKind.GLASS_RAIN -> drawGlassForeground(w, h, t, intensity * countScale, seed)
            PrecipKind.IRON_RAIN -> drawMoltenForeground(w, h, t, intensity * countScale, precip.windSlope, seed, metallic = true)
            PrecipKind.ROCK_RAIN -> drawMoltenForeground(w, h, t, intensity * countScale, precip.windSlope, seed, metallic = false)
            PrecipKind.METHANE_RAIN -> drawMethaneForeground(w, h, t, intensity * countScale, seed)
            PrecipKind.NONE -> Unit
        }
    }
}

private fun unit(index: Int, salt: Int): Float {
    val x = (index * 374761393 + salt * 668265263) xor (index shl 7)
    val m = ((x xor (x ushr 13)) * 1274126177) and 0x7FFFFFFF
    return (m % 10_000) / 10_000f
}

private fun DrawScope.drawCloudVeils(
    w: Float,
    h: Float,
    t: Float,
    count: Int,
    strength: Float,
    cloudLight: Color,
    cloudDark: Color,
    seed: Int,
) {
    // 前景云带：多个宽扁云团沿水平方向层叠漂移，形成自然云影掠过标题与温度文字
    val banks = if (count <= 2) 1 else 2
    val puffs = if (count <= 2) 4 else 6
    for (bank in 0 until banks) {
        val bankSeed = seed + bank * 131
        val speed = 0.012f + 0.009f * unit(bank, bankSeed + 1)
        val bankY = (if (bank == 0) 0.20f else 0.46f) * h
        val drift = ((t * speed) % 1.35f) - 0.35f
        for (p in 0 until puffs) {
            val fx = (p / puffs.toFloat() + drift) % 1.35f - 0.18f
            val cx = (fx + (unit(p, bankSeed + 2) - 0.5f) * 0.06f) * w
            val cy = bankY + (unit(p, bankSeed + 3) - 0.5f) * 0.13f * h
            val rx = (0.12f + 0.10f * unit(p, bankSeed + 4)) * w
            val ry = (0.045f + 0.045f * unit(p, bankSeed + 5)) * h
            val alpha = (0.13f + 0.08f * unit(p, bankSeed + 6)) * strength
            val tint = lerp(cloudLight, cloudDark, 0.15f + 0.45f * unit(p, bankSeed + 7))
            // 上缘受光偏亮、下缘偏暗，叠加出体积感而非单一平椭圆
            val topTint = lerp(tint, Color.White, 0.18f)
            val brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to tint.copy(alpha = alpha),
                    0.42f to topTint.copy(alpha = alpha * 0.78f),
                    0.76f to cloudDark.copy(alpha = alpha * 0.42f),
                    1f to Color.Transparent,
                ),
                center = Offset(cx, cy - ry * 0.15f),
                radius = rx.coerceAtLeast(1f),
            )
            drawOval(
                brush = brush,
                topLeft = Offset(cx - rx, cy - ry),
                size = Size(rx * 2f, ry * 2f),
            )
        }
    }
}

private fun DrawScope.drawRainForeground(
    w: Float,
    h: Float,
    t: Float,
    intensity: Float,
    windSlope: Float,
    color: Color,
    seed: Int,
) {
    val count = (12f + 14f * intensity).toInt().coerceAtMost(24)
    val stroke = (0.9f + 1.1f * density).coerceAtMost(2.6f)
    val slope = windSlope.coerceIn(-0.28f, 0.28f)
    val tint = lerp(color, Color(0xD8E8FF), 0.45f)
    for (i in 0 until count) {
        val speed = 0.78f + 0.62f * unit(i, seed + 11) + 0.35f * intensity
        val phase = unit(i, seed + 12)
        val yNorm = ((phase + t * speed) % 1.18f) - 0.09f
        val headY = yNorm * h
        val x0 = unit(i, seed + 13) * (w * 1.12f) - w * 0.06f
        val x = x0 + (yNorm - 0.5f) * slope * w * 0.85f
        val len = (0.032f + 0.045f * unit(i, seed + 14) + 0.02f * intensity) * h
        val alpha = (0.16f + 0.16f * unit(i, seed + 15)) * (0.6f + 0.4f * intensity)
        drawLine(
            color = tint.copy(alpha = alpha),
            start = Offset(x - slope * len * 0.5f, headY - len),
            end = Offset(x + slope * len * 0.5f, headY),
            strokeWidth = stroke * (0.75f + 0.5f * unit(i, seed + 16)),
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = tint.copy(alpha = alpha * 1.45f),
            radius = stroke * 1.05f,
            center = Offset(x + slope * len * 0.5f, headY),
        )
    }
}

private fun DrawScope.drawSnowForeground(
    w: Float,
    h: Float,
    t: Float,
    intensity: Float,
    windSlope: Float,
    seed: Int,
) {
    val bokehCount = (8f + 8f * intensity).toInt().coerceAtMost(16)
    val fineCount = (8f + 6f * intensity).toInt().coerceAtMost(14)
    val slope = windSlope.coerceIn(-0.2f, 0.2f)
    for (i in 0 until bokehCount) {
        val speed = 0.030f + 0.028f * unit(i, seed + 21)
        val yNorm = ((unit(i, seed + 22) + t * speed) % 1.24f) - 0.12f
        val drift = sin(t * (0.35f + 0.25f * unit(i, seed + 23)) + i * 1.7f) * 0.035f
        val x = (unit(i, seed + 24) + drift + (yNorm - 0.5f) * slope) * w
        val cy = yNorm * h
        val radius = (5f + 9f * unit(i, seed + 25)) * density
        val alpha = (0.20f + 0.14f * unit(i, seed + 26)) * (0.65f + 0.35f * intensity)
        val brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color.White.copy(alpha = alpha * 1.25f),
                0.55f to Color(0xEAF4FF).copy(alpha = alpha * 0.7f),
                1f to Color.Transparent,
            ),
            center = Offset(x, cy),
            radius = radius,
        )
        drawCircle(brush = brush, radius = radius, center = Offset(x, cy))
    }
    for (i in 0 until fineCount) {
        val speed = 0.060f + 0.050f * unit(i, seed + 31)
        val yNorm = ((unit(i, seed + 32) + t * speed) % 1.18f) - 0.09f
        val drift = sin(t * (0.55f + 0.4f * unit(i, seed + 33)) + i * 2.3f) * 0.028f
        val x = (unit(i, seed + 34) + drift + (yNorm - 0.5f) * slope) * w
        val cy = yNorm * h
        val radius = (1.1f + 1.5f * unit(i, seed + 35)) * density
        val alpha = (0.42f + 0.25f * unit(i, seed + 36)) * (0.6f + 0.4f * intensity)
        drawCircle(
            color = Color(0xF2F8FF).copy(alpha = alpha.coerceAtMost(0.85f)),
            radius = radius,
            center = Offset(x, cy),
        )
    }
}

private fun DrawScope.drawGlassForeground(
    w: Float,
    h: Float,
    t: Float,
    intensity: Float,
    seed: Int,
) {
    // 横向高速细碎玻璃闪屑：短闪丝 + 高光点，禁止粗长直杆
    val count = (9f + 9f * intensity).toInt().coerceAtMost(18)
    val stroke = (0.8f + 0.7f * density).coerceAtMost(2.0f)
    for (i in 0 until count) {
        val speed = 0.55f + 0.55f * unit(i, seed + 41) + 0.4f * intensity
        val xNorm = 1.15f - ((unit(i, seed + 42) + t * speed) % 1.32f)
        val yNorm = 0.06f + 0.78f * unit(i, seed + 43)
        val slope = 0.20f + 0.24f * unit(i, seed + 44)
        val cx = xNorm * w
        val cy = (yNorm + (0.6f - xNorm) * slope * 0.22f) * h
        val len = (10f + 20f * unit(i, seed + 45)) * density * (0.8f + 0.4f * intensity)
        val dx = len
        val dy = -len * slope
        val alpha = (0.30f + 0.30f * unit(i, seed + 46)) * (0.65f + 0.35f * intensity)
        val col = lerp(Color(0x9FDFFF), Color.White, 0.45f + 0.35f * unit(i, seed + 47))
        drawLine(
            color = col.copy(alpha = alpha),
            start = Offset(cx, cy),
            end = Offset(cx + dx, cy + dy),
            strokeWidth = stroke * (0.7f + 0.5f * unit(i, seed + 48)),
            cap = StrokeCap.Round,
        )
        val glint = (2.2f + 2.6f * unit(i, seed + 49)) * density
        drawCircle(
            color = Color.White.copy(alpha = (alpha * 1.5f).coerceAtMost(0.85f)),
            radius = glint,
            center = Offset(cx + dx, cy + dy),
        )
        drawCircle(
            color = Color(0xB6EEFF).copy(alpha = alpha * 0.42f),
            radius = glint * 2.4f,
            center = Offset(cx + dx, cy + dy),
        )
    }
    // 两片柔和的折射光带增强玻璃质感
    for (i in 0 until 2) {
        val xShift = ((t * (0.05f + 0.03f * i)) % 1.4f - 0.2f) * w
        val brush = Brush.linearGradient(
            colors = listOf(
                Color.Transparent,
                Color(0xC8EEFF).copy(alpha = 0.10f * intensity),
                Color.Transparent,
            ),
            start = Offset(xShift, h * (0.25f + 0.3f * i)),
            end = Offset(xShift + w * 0.55f, h * (0.1f + 0.18f * i)),
        )
        drawRect(brush, Offset(0f, 0f), Size(w, h))
    }
}

private fun DrawScope.drawMoltenForeground(
    w: Float,
    h: Float,
    t: Float,
    intensity: Float,
    windSlope: Float,
    seed: Int,
    metallic: Boolean,
) {
    val count = (6f + 6f * intensity).toInt().coerceAtMost(12)
    val slope = windSlope.coerceIn(-0.3f, 0.3f)
    for (i in 0 until count) {
        val speed = 0.42f + 0.38f * unit(i, seed + 51) + 0.25f * intensity
        val yNorm = ((unit(i, seed + 52) + t * speed) % 1.18f) - 0.09f
        val x = (unit(i, seed + 53) + (yNorm - 0.5f) * slope) * w
        val cy = yNorm * h
        val radius = (2.2f + 2.8f * unit(i, seed + 54)) * density * (0.8f + 0.35f * intensity)
        val alpha = (0.55f + 0.30f * unit(i, seed + 55)) * (0.7f + 0.3f * intensity)
        val coreColor = if (metallic) Color(0xFFF7E2) else Color(0xFFF2B8)
        val midColor = if (metallic) Color(0xFFB35E) else Color(0xFF8A2E)
        val tailLen = (14f + 26f * unit(i, seed + 56)) * density
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(Color.Transparent, midColor.copy(alpha = alpha * 0.55f)),
                start = Offset(x - slope * tailLen * 0.5f, cy - tailLen),
                end = Offset(x + slope * tailLen * 0.5f, cy),
            ),
            start = Offset(x - slope * tailLen * 0.5f, cy - tailLen),
            end = Offset(x + slope * tailLen * 0.5f, cy),
            strokeWidth = radius * 0.85f,
            cap = StrokeCap.Round,
        )
        val brush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to coreColor.copy(alpha = alpha),
                0.55f to midColor.copy(alpha = alpha * 0.65f),
                1f to Color.Transparent,
            ),
            center = Offset(x, cy),
            radius = radius * 2.1f,
        )
        drawCircle(brush = brush, radius = radius * 2.1f, center = Offset(x, cy))
    }
}

private fun DrawScope.drawMethaneForeground(
    w: Float,
    h: Float,
    t: Float,
    intensity: Float,
    seed: Int,
) {
    val count = (5f + 5f * intensity).toInt().coerceAtMost(10)
    for (i in 0 until count) {
        val speed = 0.14f + 0.12f * unit(i, seed + 61) + 0.06f * intensity
        val yNorm = ((unit(i, seed + 62) + t * speed) % 1.12f) - 0.06f
        val x = (unit(i, seed + 63) + sin(t * 0.22f + i) * 0.012f) * w
        val cy = yNorm * h
        val radius = (4.5f + 5.5f * unit(i, seed + 64)) * density * (0.8f + 0.3f * intensity)
        val alpha = (0.38f + 0.24f * unit(i, seed + 65)) * (0.7f + 0.3f * intensity)
        val amber = Color(0xFFD98A)
        val dropBrush = Brush.radialGradient(
            colorStops = arrayOf(
                0f to Color(0x8A5A28).copy(alpha = alpha * 0.55f),
                0.62f to amber.copy(alpha = alpha * 0.72f),
                0.90f to Color(0xFFC27A).copy(alpha = alpha),
                1f to Color.Transparent,
            ),
            center = Offset(x, cy),
            radius = radius,
        )
        drawCircle(brush = dropBrush, radius = radius, center = Offset(x, cy))
        drawCircle(
            color = Color(0xFFF4D6).copy(alpha = alpha * 0.85f),
            radius = radius * 0.26f,
            center = Offset(x - radius * 0.32f, cy - radius * 0.35f),
        )
    }
}
