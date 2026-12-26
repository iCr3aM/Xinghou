package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind
import kotlin.math.PI
import kotlin.math.sin

/**
 * 程序化场景缩略图：按天体色板绘制渐变天空与 SceneKind 专属地貌/云海/天体轮廓，
 * 不读取任何图片资产、不触发实时 shader；同一天体每次绘制结果一致。
 */
@Composable
fun SceneThumbnail(
    body: CelestialBody,
    modifier: Modifier = Modifier,
    fallbackColors: (() -> List<Color>)? = null,
) {
    val colors = fallbackColors?.invoke() ?: listOf(
        Color(body.scene.topColor),
        Color(body.scene.midColor),
        Color(body.scene.bottomColor),
    )
    val accent = Color(body.scene.accentMidColor)
    val kind = body.scene.kind
    Box(modifier = modifier) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(colors))
            when (kind) {
                SceneKind.EARTH_NIGHT_CLOUD -> {
                    val ridge = Path().apply {
                        moveTo(0f, h)
                        val steps = 18
                        for (i in 0..steps) {
                            val x = w * i / steps
                            val n = sin(i * 0.7f) * 0.5f + sin(i * 1.9f + 1.3f) * 0.3f
                            lineTo(x, h * (0.62f - n * 0.16f))
                        }
                        lineTo(w, h)
                        close()
                    }
                    drawPath(ridge, Brush.verticalGradient(listOf(colors[1], colors[2]), startY = h * 0.45f, endY = h))
                    drawRect(Color.White.copy(alpha = 0.55f), Offset(0f, h * 0.60f), Size(w, h * 0.05f))
                }
                SceneKind.MARS_TWILIGHT -> {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFFC57A44).copy(alpha = 0.75f), colors[2])), Offset(0f, h * 0.58f), Size(w, h * 0.42f))
                    drawRect(Color(0xFF7A3E1E).copy(alpha = 0.6f), Offset(0f, h * 0.70f), Size(w, h * 0.05f))
                }
                SceneKind.MOON_NIGHT, SceneKind.MERCURY_SOLAR -> {
                    drawRect(colors[2].copy(alpha = 0.9f), Offset(0f, h * 0.66f), Size(w, h * 0.34f))
                    repeat(5) { i ->
                        val cx = w * (0.12f + i * 0.19f)
                        val cy = h * (0.74f + (i % 2) * 0.09f)
                        val r = w * (0.045f + (i % 3) * 0.012f)
                        drawCircle(Color(0xFF16181E), r, Offset(cx, cy))
                        drawCircle(Color(0xFFB8C0D0), r, Offset(cx, cy), style = Stroke(width = (r * 0.16f).coerceAtLeast(1f)), alpha = 0.6f)
                    }
                }
                SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS,
                SceneKind.NEPTUNE_BANDS, SceneKind.HOT_JUPITER, SceneKind.EXO_HOT_JUPITER,
                SceneKind.EXO_SUB_NEPTUNE, SceneKind.VENUS_CLOUD -> {
                    val bands = 5
                    for (i in 0 until bands) {
                        val y = h * (0.22f + i * 0.14f)
                        val c = if (i % 2 == 0) colors[1] else accent
                        drawRect(c.copy(alpha = 0.55f), Offset(0f, y), Size(w, h * 0.085f))
                    }
                    if (kind == SceneKind.SATURN_RINGS) {
                        rotate(-14f) {
                            drawArc(Color(0xFFF3DCA8), 190f, 160f, false, Offset(w * 0.10f, h * 0.70f), Size(w * 0.80f, h * 0.24f), style = Stroke(width = h * 0.035f))
                        }
                    }
                }
                SceneKind.SUN_PHOTOSPHERE -> {
                    drawCircle(
                        Brush.radialGradient(listOf(Color(0xFFFFF7DC), Color(0xFFFFD978), Color(0xFFF08A2E)), center = Offset(w * 0.46f, h * 0.42f), radius = w * 0.55f),
                        w * 0.26f, Offset(w * 0.5f, h * 0.48f),
                    )
                }
                SceneKind.BLACK_HOLE -> {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF05060A), Color(0xFF0A0C16))))
                    scale(1f, 0.34f, pivot = Offset(w * 0.5f, h * 0.5f)) {
                        drawArc(Color(0xFFFFD9A0), 0f, 360f, false, Offset(w * 0.22f, h * 0.5f - w * 0.28f), Size(w * 0.56f, w * 0.56f), style = Stroke(width = w * 0.07f))
                    }
                    drawCircle(Color(0xFF05060A), w * 0.14f, Offset(w * 0.5f, h * 0.5f))
                }
                SceneKind.TITAN -> {
                    drawRect(Color(0xFFD89445).copy(alpha = 0.55f), Offset(0f, h * 0.32f), Size(w, h * 0.68f))
                    drawRect(Color(0xFF2A1608), Offset(0f, h * 0.80f), Size(w, h * 0.20f))
                }
                SceneKind.DEEP_SEA -> {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF04121E), Color(0xFF01060C))), Offset(0f, h * 0.25f), Size(w, h * 0.75f))
                    repeat(6) { i ->
                        drawCircle(Color(0xFF6FE8D8), w * 0.012f, Offset(w * (0.15f + i * 0.14f), h * (0.55f + (i % 3) * 0.12f)), alpha = 0.75f)
                    }
                }
                SceneKind.LAVA_PLANET -> {
                    drawRect(Color(0xFF2A0E0A), Offset(0f, h * 0.55f), Size(w, h * 0.45f))
                    drawRect(Color(0xFFFF6A2A).copy(alpha = 0.8f), Offset(w * 0.10f, h * 0.66f), Size(w * 0.55f, h * 0.035f))
                    drawRect(Color(0xFFFF6A2A).copy(alpha = 0.65f), Offset(w * 0.45f, h * 0.80f), Size(w * 0.45f, h * 0.03f))
                }
                SceneKind.GALAXY, SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR, SceneKind.MAGNETAR -> {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF04050A), Color(0xFF0A0C16))))
                    repeat(14) { i ->
                        drawCircle(Color(0xFFE8EEFF), w * 0.008f, Offset(w * ((i * 0.37f) % 1f), h * ((i * 0.53f) % 0.9f)), alpha = 0.75f)
                    }
                    rotate(-22f, pivot = Offset(w * 0.5f, h * 0.5f)) {
                        drawOval(accent.copy(alpha = 0.45f), Offset(w * 0.18f, h * 0.36f), Size(w * 0.64f, h * 0.28f))
                    }
                    drawCircle(Color.White.copy(alpha = 0.85f), w * 0.05f, Offset(w * 0.5f, h * 0.5f))
                }
                SceneKind.IO, SceneKind.ENCELADUS, SceneKind.PLUTO_ICE -> {
                    drawRect(colors[2].copy(alpha = 0.8f), Offset(0f, h * 0.62f), Size(w, h * 0.38f))
                    drawRect(accent.copy(alpha = 0.5f), Offset(0f, h * 0.62f), Size(w, h * 0.04f))
                    drawCircle(accent.copy(alpha = 0.35f), w * 0.16f, Offset(w * 0.68f, h * 0.58f))
                }
                else -> {
                    drawRect(colors[2].copy(alpha = 0.55f), Offset(0f, h * 0.68f), Size(w, h * 0.32f))
                }
            }
        }
    }
}
