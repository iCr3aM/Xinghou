package com.xinghou.feature.weather.home

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.weatherscene.CloudMorph
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.PrecipKind
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.deterministicSceneTime
import com.xinghou.core.weatherscene.TransitionMask
import com.xinghou.core.weatherscene.drawImagePanCover
import com.xinghou.core.weatherscene.loadForegroundCloudTexture
import kotlin.math.roundToInt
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
    coverAlpha: () -> Float = { 0f },
) {
    if (!plan.animated || plan.tier == QualityTier.STATIC) return
    val motionEnabled = LocalMotionEnabled.current
    // 相位与 GL 场景同源（deterministicSceneTime 同 10 分钟桶）：替代旧 2.4f 常量重启，
    // 覆盖期交接时前景云幕/降水相位与场景一致，无相位跳变。
    val time = remember(plan.bodyId) {
        mutableFloatStateOf(deterministicSceneTime(plan.bodyId, System.currentTimeMillis()))
    }
    val layerPaused = paused || !motionEnabled
    val reduced = plan.tier == QualityTier.LITE || plan.tier == QualityTier.LOW
    val cloudStrength = foregroundCloudStrength(plan)
    val needsFrames = cloudStrength > 0.01f ||
        (plan.precip.kind != PrecipKind.NONE && plan.precip.intensity > 0.01f)
    LaunchedEffect(plan.bodyId, layerPaused, needsFrames) {
        // 无云幕也无降水时不驱动帧循环，避免静止画面每帧空转重绘。
        if (layerPaused || !needsFrames) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
            last = now
            // 拖动/落位期间冻结前景计时但不重启协程、不重组页面。
            if (!scrolling()) {
                time.floatValue += dt
            }
        }
    }
    val seed = remember(plan.bodyId) { plan.bodyId.hashCode() }
    val cloudLight = Color(plan.cloudLightArgb)
    val precipColor = Color(plan.precip.colorArgb)
    val context = LocalContext.current
    val cloudBankName = remember(plan.cloudMorph) {
        if (plan.cloudMorph == CloudMorph.NONE) "" else "cloud_thin.png"
    }
    val cloudTexture by produceState<ImageBitmap?>(initialValue = null, cloudBankName) {
        value = if (cloudBankName.isBlank()) null else loadForegroundCloudTexture(context, cloudBankName)
    }
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val t = time.floatValue
        // 横滑覆盖期交棒给页面级 SwipeAtmosphereLayer，避免每页前景在页边界被硬裁断。
        val ownAlpha = (1f - coverAlpha().coerceIn(0f, 1f)).coerceIn(0f, 1f)
        if (ownAlpha <= 0.001f) return@Canvas
        val texture = cloudTexture
        if (texture != null && cloudStrength > 0.01f) {
            drawTexturedCloudVeil(
                texture, w, h, t, cloudStrength * ownAlpha, cloudLight,
            )
        }
        val precip = plan.precip
        if (precip.kind == PrecipKind.NONE || precip.intensity <= 0.01f) return@Canvas
        val intensity = (precip.intensity.coerceIn(0f, 1f) * ownAlpha).coerceIn(0f, 1f)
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

internal fun DrawScope.drawTexturedCloudVeil(
    image: ImageBitmap,
    w: Float,
    h: Float,
    t: Float,
    strength: Float,
    tint: Color,
    parallaxFraction: Float = 0f,
    near: Boolean = false,
) {
    // 使用真实体积云切片生成的云絮纹理等比铺满英雄区：通过源窗口平移+轻微放大实现漂移/视差，
    // 始终绘制在目标矩形内部（禁止负 dstOffset 过扫描，避免硬件合成竖向亮线）。
    val wPx = w.toInt().coerceAtLeast(1)
    val hPx = h.toInt().coerceAtLeast(1)
    val sway = if (near) sin(t * 0.18f) * 0.19f else sin(t * 0.12f) * 0.48f
    val pan = (sway + parallaxFraction * (if (near) 1.54f else 0.67f)).coerceIn(-1f, 1f)
    drawImagePanCover(
        image = image,
        dstSize = IntSize(wPx, hPx),
        pan = pan,
        zoom = if (near) 1.65f else 1.22f,
        anchorY = 1f,
        continuousPan = true,
        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(
            lerp(Color.White, tint, if (near) 0.65f else 0.40f), androidx.compose.ui.graphics.BlendMode.Modulate,
        ),
        alpha = (strength * (if (near) 1.42f else 0.42f)).coerceIn(0f, if (near) 0.90f else 0.42f),
    )
}

internal fun DrawScope.drawRainForeground(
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
        val alpha = (0.16f + 0.16f * unit(i, seed + 15)) * (0.6f + 0.4f * intensity) * TransitionMask.foregroundAlpha(yNorm)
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

internal fun DrawScope.drawSnowForeground(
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
        val alpha = (0.20f + 0.14f * unit(i, seed + 26)) * (0.65f + 0.35f * intensity) * TransitionMask.foregroundAlpha(yNorm)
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
        val alpha = (0.42f + 0.25f * unit(i, seed + 36)) * (0.6f + 0.4f * intensity) * TransitionMask.foregroundAlpha(yNorm)
        drawCircle(
            color = Color(0xF2F8FF).copy(alpha = alpha.coerceAtMost(0.85f)),
            radius = radius,
            center = Offset(x, cy),
        )
    }
}

internal fun DrawScope.drawGlassForeground(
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
        val alpha = (0.30f + 0.30f * unit(i, seed + 46)) * (0.65f + 0.35f * intensity) * TransitionMask.foregroundAlpha(yNorm)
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

internal fun DrawScope.drawMoltenForeground(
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
        val alpha = (0.55f + 0.30f * unit(i, seed + 55)) * (0.7f + 0.3f * intensity) * TransitionMask.foregroundAlpha(yNorm)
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

internal fun DrawScope.drawMethaneForeground(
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
        val alpha = (0.38f + 0.24f * unit(i, seed + 65)) * (0.7f + 0.3f * intensity) * TransitionMask.foregroundAlpha(yNorm)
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
