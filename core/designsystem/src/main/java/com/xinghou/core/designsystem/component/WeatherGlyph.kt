package com.xinghou.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import com.xinghou.core.designsystem.theme.tokens.GlyphTokens
import com.xinghou.core.model.WeatherGlyphKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val SunColor = GlyphTokens.IconSun
private val MoonColor = GlyphTokens.IconSun
private val CloudColor = GlyphTokens.IconCloud
private val CloudShade = GlyphTokens.IconCloudShade
private val DustColor = GlyphTokens.IconDust
private val RainColor = GlyphTokens.IconRain
private const val TAU = (2.0 * PI).toFloat()

// 静态起点避开粒子生灭处；循环首尾完全透明，雨丝、雪点不会从底端瞬移到顶端。
private const val DROP_START = 0.09f

internal fun glyphDropAlpha(t: Float): Float {
    val edge = (minOf(t, 1f - t) / DROP_START).coerceIn(0f, 1f)
    return edge * edge * (3f - 2f * edge) * (0.35f + 0.65f * sin(PI.toFloat() * t))
}

/** 天气图标：24 网格内少色块面 + 克制线条，随尺寸等比缩放；相位 0 时与静态完整外观一致。 */
@Composable
fun WeatherGlyph(
    kind: WeatherGlyphKind,
    modifier: Modifier = Modifier,
    phase: () -> Float = { 0f },
) {
    GlyphCanvas(modifier = modifier) {
        val localPhase = { glyphPhaseOffset(phase(), kind.ordinal) }
        val p = localPhase()
        val turn = sin(TAU * p)
        val drift = turn * 0.9f
        when (kind) {
            WeatherGlyphKind.SUN -> drawSun(
                center = Offset(12f, 12f),
                radius = 4.0f,
                spinDeg = p * 360f,
                glow = 0.16f + 0.04f * turn,
            )
            WeatherGlyphKind.MOON -> withTransform({ translate(left = 0f, top = turn * 0.5f) }) {
                drawMoon(glowAlpha = 0.18f + 0.05f * turn)
            }
            WeatherGlyphKind.CLOUD -> withTransform({ translate(left = drift, top = 0f) }) {
                drawCloud(Offset(12f, 12.6f), 15f)
            }
            WeatherGlyphKind.CLOUD_SUN -> {
                drawSun(
                    center = Offset(16.2f, 7.4f),
                    radius = 2.6f,
                    spinDeg = p * 360f,
                    glow = 0.16f + 0.04f * turn,
                )
                withTransform({ translate(left = drift, top = 0f) }) {
                    drawCloud(Offset(10.4f, 14.4f), 12.5f)
                }
            }
            WeatherGlyphKind.DUST -> withTransform({ translate(left = drift * 1.2f, top = 0f) }) {
                drawDust()
            }
            WeatherGlyphKind.RAIN -> {
                withTransform({ translate(left = drift * 0.8f, top = 0f) }) {
                    drawCloud(Offset(12f, 9.6f), 13f)
                }
                repeat(3) { index ->
                    val x = 7.6f + index * 4.2f
                    val t = (p + DROP_START + index * 0.33f) % 1f
                    val fall = t * 3.6f
                    drawLine(
                        color = RainColor.copy(alpha = glyphDropAlpha(t)),
                        start = Offset(x + 0.8f, 15.8f + fall),
                        end = Offset(x - 0.6f, 19.0f + fall),
                        strokeWidth = GlyphSpec.StrokePrimary,
                        cap = StrokeCap.Round,
                    )
                }
            }
            WeatherGlyphKind.SNOW -> {
                withTransform({ translate(left = drift * 0.7f, top = 0f) }) {
                    drawCloud(Offset(12f, 9.4f), 13f)
                }
                repeat(3) { index ->
                    val t = (p + DROP_START + index * 0.37f) % 1f
                    val cx = 7.8f + index * 4.2f + sin(TAU * (p + index * 0.2f)) * 0.4f
                    val cy = 16.2f + (index % 2) * 1.4f + t * 2.4f
                    val flakeColor = CloudColor.copy(alpha = glyphDropAlpha(t))
                    drawLine(flakeColor, Offset(cx - 1.4f, cy), Offset(cx + 1.4f, cy), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                    drawLine(flakeColor, Offset(cx, cy - 1.4f), Offset(cx, cy + 1.4f), strokeWidth = GlyphSpec.StrokePrimary, cap = StrokeCap.Round)
                }
            }
            WeatherGlyphKind.FLARE -> drawFlare(spinDeg = p * 360f, glow = 0.30f + 0.06f * turn)
            WeatherGlyphKind.SHOCK -> drawShock(pulse = 1f + 0.025f * turn)
            WeatherGlyphKind.MAGNETAR -> drawMagnetar(spinDeg = p * 360f)
            WeatherGlyphKind.IRON_RAIN -> {
                drawSun(
                    center = Offset(15.2f, 8.2f),
                    radius = 2.8f,
                    spinDeg = p * 360f,
                    glow = 0.16f + 0.04f * turn,
                )
                repeat(4) { index ->
                    val x = 5.8f + index * 3.6f
                    val t = (p + DROP_START + index * 0.27f) % 1f
                    val y = 12.6f + (index % 2) * 2.2f + t * 3.2f
                    drawLine(
                        color = DustColor.copy(alpha = glyphDropAlpha(t)),
                        start = Offset(x, y),
                        end = Offset(x - 1.0f, y + 3.0f),
                        strokeWidth = GlyphSpec.StrokePrimary,
                        cap = StrokeCap.Round,
                    )
                }
            }
            WeatherGlyphKind.METHANE -> {
                withTransform({ translate(left = drift * 0.7f, top = 0f) }) {
                    drawCloud(Offset(12f, 9.2f), 13f, color = GlyphTokens.MetricDust)
                }
                repeat(2) { index ->
                    val t = (p + DROP_START + index * 0.5f) % 1f
                    drawCircle(
                        color = GlyphTokens.MetricDust.copy(alpha = glyphDropAlpha(t)),
                        radius = 1.5f,
                        center = Offset(9.4f + index * 5.2f, 16.2f - index * 1.2f + t * 3.4f),
                    )
                }
            }
            WeatherGlyphKind.PLUME -> {
                drawCircle(GlyphTokens.AccentOrange, radius = 3.6f + 0.18f * turn, center = Offset(12f, 17.6f))
                repeat(3) { index ->
                    val x = 8.6f + index * 2.8f
                    val sway = (sin(TAU * p + index * 0.8f) - sin(index * 0.8f)) * 0.9f
                    val path = Path().apply {
                        moveTo(x, 14.4f)
                        quadraticTo(x + (index - 1) * 1.4f + sway, 10.6f, x + (index - 1) * 2.6f + sway * 1.4f, 6.2f)
                    }
                    drawPath(path, GlyphTokens.AccentYellow, style = glyphStroke())
                }
            }
            WeatherGlyphKind.GEYSER -> {
                repeat(3) { index ->
                    val x = 8.4f + index * 3.6f
                    val spread = kotlin.math.abs(index - 1)
                    val lift = (sin(TAU * p + index * 0.7f) - sin(index * 0.7f)) * 1.0f
                    drawLine(
                        color = RainColor,
                        start = Offset(x, 19.4f + lift * 0.3f),
                        end = Offset(x + (index - 1) * 2.2f, 6.4f + spread * 1.6f + lift),
                        strokeWidth = GlyphSpec.StrokePrimary,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = RainColor.copy(alpha = 0.7f),
                        radius = 1.1f,
                        center = Offset(x + (index - 1) * 2.6f, 5.2f + spread * 1.6f + lift),
                    )
                }
            }
            WeatherGlyphKind.LAVA -> {
                val breathe = 1f + 0.02f * turn
                withTransform({ scale(breathe, breathe, pivot = Offset(12f, 14.6f)) }) {
                    drawCircle(GlyphTokens.AccentOrange, radius = 6.2f, center = Offset(12f, 14.6f))
                    drawCircle(GlyphTokens.AccentYellow, radius = 3.4f, center = Offset(11.4f, 13.4f))
                    drawCircle(GlyphTokens.IconSunHighlight.copy(alpha = 0.85f), radius = 1.5f, center = Offset(10.2f, 11.8f))
                }
                val waveShift = drift * 0.6f
                val wave = Path().apply {
                    moveTo(6.6f + waveShift, 8.4f)
                    quadraticTo(9.4f + waveShift, 6.0f, 12f + waveShift, 8.0f)
                    quadraticTo(14.6f + waveShift, 10.0f, 17.4f + waveShift, 7.4f)
                }
                drawPath(wave, GlyphTokens.AccentOrange.copy(alpha = 0.8f), style = glyphStroke())
            }
        }
    }
}

private fun glyphStroke(): Stroke = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.drawSun(center: Offset, radius: Float, spinDeg: Float = 0f, glow: Float = 0.16f) {
    drawCircle(SunColor.copy(alpha = glow), radius = radius * 1.6f, center = center)
    drawCircle(SunColor, radius = radius, center = center)
    drawCircle(GlyphTokens.IconSunHighlight, radius = radius * 0.52f, center = Offset(center.x - radius * 0.2f, center.y - radius * 0.2f), alpha = 0.75f)
    rotate(degrees = spinDeg, pivot = center) {
        repeat(8) { index ->
            val angle = Math.toRadians((index * 45).toDouble())
            val c = cos(angle).toFloat()
            val s = sin(angle).toFloat()
            drawLine(
                color = SunColor,
                start = Offset(center.x + c * radius * 1.5f, center.y + s * radius * 1.5f),
                end = Offset(center.x + c * radius * 2.05f, center.y + s * radius * 2.05f),
                strokeWidth = GlyphSpec.StrokeEmphasis,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawMoon(glowAlpha: Float = 0.18f) {
    val center = Offset(12f, 12f)
    val radius = 7.2f
    drawCircle(MoonColor.copy(alpha = glowAlpha), radius = radius * 1.1f, center = center)
    val moon = Path().apply {
        addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
    }
    val cut = Path().apply {
        addOval(Rect(center.x - radius * 0.3f, center.y - radius * 1.05f, center.x + radius * 1.4f, center.y + radius * 0.95f))
    }
    val crescent = Path().apply { op(moon, cut, PathOperation.Difference) }
    drawPath(crescent, MoonColor)
}

private fun DrawScope.drawFlare(spinDeg: Float = 0f, glow: Float = 0.30f) {
    val center = Offset(12f, 12f)
    drawCircle(GlyphTokens.AccentOrange.copy(alpha = glow), radius = 9.4f, center = center)
    drawSun(center, 4.2f, spinDeg = spinDeg)
    rotate(degrees = spinDeg, pivot = center) {
        repeat(6) { index ->
            val angle = Math.toRadians((index * 60 + 15).toDouble())
            val c = cos(angle).toFloat()
            val s = sin(angle).toFloat()
            drawLine(
                color = GlyphTokens.AccentYellow,
                start = Offset(center.x + c * 7.2f, center.y + s * 7.2f),
                end = Offset(center.x + c * 10.4f, center.y + s * 10.4f),
                strokeWidth = GlyphSpec.StrokeEmphasis,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun DrawScope.drawShock(pulse: Float = 1f) {
    val center = Offset(12f, 12f)
    withTransform({ scale(pulse, pulse, pivot = center) }) {
        repeat(3) { index ->
            val r = 4.4f + index * 2.6f
            drawCircle(
                color = if (index % 2 == 0) GlyphTokens.AccentOrange else GlyphTokens.AccentYellow,
                radius = r,
                center = center,
                alpha = 0.85f - index * 0.18f,
                style = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
    drawCircle(GlyphTokens.IconSunHighlight, radius = 2.2f, center = center)
}

private fun DrawScope.drawMagnetar(spinDeg: Float = 0f) {
    val center = Offset(12f, 12f)
    drawCircle(GlyphTokens.IconRain, radius = 3.0f, center = center)
    rotate(degrees = spinDeg, pivot = center) {
        repeat(4) { index ->
            val r = 5.2f + index * 1.3f
            drawArc(
                color = GlyphTokens.IconRain.copy(alpha = 0.8f - index * 0.15f),
                startAngle = 200f + index * 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(center.x - r, center.y - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

private fun DrawScope.drawCloud(center: Offset, width: Float, color: Color = CloudColor) {
    val radius = width * 0.22f
    drawCircle(CloudShade, radius = radius * 1.02f, center = Offset(center.x - width * 0.21f, center.y + radius * 0.32f))
    drawCircle(CloudShade, radius = radius * 1.10f, center = Offset(center.x + width * 0.02f, center.y + radius * 0.10f))
    drawCircle(CloudShade, radius = radius * 0.92f, center = Offset(center.x + width * 0.22f, center.y + radius * 0.28f))
    drawRoundRect(
        color = CloudShade,
        topLeft = Offset(center.x - width * 0.45f, center.y + radius * 0.30f),
        size = Size(width * 0.90f, radius * 1.02f),
        cornerRadius = CornerRadius(radius * 0.5f, radius * 0.5f),
    )
    drawCircle(color, radius = radius * 0.94f, center = Offset(center.x - width * 0.21f, center.y + radius * 0.24f))
    drawCircle(color, radius = radius * 1.04f, center = Offset(center.x + width * 0.02f, center.y + radius * 0.02f))
    drawCircle(color, radius = radius * 0.86f, center = Offset(center.x + width * 0.22f, center.y + radius * 0.20f))
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - width * 0.44f, center.y + radius * 0.22f),
        size = Size(width * 0.88f, radius * 0.94f),
        cornerRadius = CornerRadius(radius * 0.48f, radius * 0.48f),
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.20f),
        topLeft = Offset(center.x - width * 0.24f, center.y - radius * 0.36f),
        size = Size(width * 0.34f, radius * 0.34f),
        cornerRadius = CornerRadius(radius * 0.34f, radius * 0.34f),
    )
}

private fun DrawScope.drawDust() {
    drawCircle(DustColor.copy(alpha = 0.20f), radius = 8.0f, center = Offset(12f, 10f))
    drawCircle(DustColor.copy(alpha = 0.85f), radius = 4.4f, center = Offset(12f, 10f))
    repeat(3) { index ->
        val y = 14.2f + index * 2.4f
        val inset = 3.8f + index * 1.4f
        val path = Path().apply {
            moveTo(inset, y)
            cubicTo(8.6f, y - 1.7f, 14.9f, y + 1.7f, 24f - inset, y)
        }
        drawPath(
            path = path,
            color = DustColor.copy(alpha = 0.88f - index * 0.18f),
            style = Stroke(width = GlyphSpec.StrokePrimary, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    drawCircle(DustColor.copy(alpha = 0.75f), radius = 1.1f, center = Offset(6.2f, 8.6f))
    drawCircle(DustColor.copy(alpha = 0.55f), radius = 0.9f, center = Offset(17.8f, 10.1f))
}
