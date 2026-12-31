package com.xinghou.weather

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 开屏动画：应用图标的动态版本，暮光行星与轨道环缩放淡入。
 * 保持不透明直至真实首份数据就绪，由调用方淡出切入首页，避免「正在准备天气…」空态闪现。
 */
@Composable
fun SplashScreen(
    motionEnabled: Boolean,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (!motionEnabled) {
            progress.snapTo(1f)
        } else {
            progress.animateTo(1f, tween(480, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF080A0F), Color(0xFF0E1117), Color(0xFF080A0F))))
            .graphicsLayer {
                // 动画值只在 layer/draw 阶段读取：旧实现在组合期读 Animatable.value，
                // 480ms 进场每帧重组 Splash。
                val ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f).transform(progress.value)
                scaleX = 0.86f + 0.14f * ease
                scaleY = 0.86f + 0.14f * ease
            },
    ) {
        val p = progress.value
        val ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f).transform(p)
        val w = size.width
        val h = size.height
        val center = Offset(w * 0.5f, h * 0.47f)
        val planetR = w * 0.17f
        // 星空
        repeat(36) { i ->
            val x = ((i * 73 + 17) % 100) / 100f * w
            val y = ((i * 37 + 11) % 100) / 100f * h * 0.85f
            val tw = (0.45f + 0.55f * sin((p * 3.0 * PI + i).toFloat())).coerceIn(0f, 1f)
            drawCircle(Color.White.copy(alpha = 0.25f + 0.45f * tw), radius = (w * 0.0022f).coerceAtLeast(1f), center = Offset(x, y))
        }
        // 轨道环（后半）
        val ringRect = androidx.compose.ui.geometry.Rect(center.x - w * 0.34f, center.y - w * 0.115f, center.x + w * 0.34f, center.y + w * 0.115f)
        rotate(degrees = -22f + (1f - ease) * 28f, pivot = center) {
            drawArc(Color(0x557FE3D2), 180f, 180f, false, Offset(ringRect.left, ringRect.top), Size(ringRect.width, ringRect.height), style = Stroke(width = w * 0.010f, cap = StrokeCap.Round))
        }
        // 行星：暮光球体 + 暗面 + 高光
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFFF5F7FA), Color(0xFF9AD4D4), Color(0xFF3B7C86), Color(0xFF12161F)),
                center = Offset(center.x - planetR * 0.35f, center.y - planetR * 0.35f),
                radius = planetR * 1.55f,
            ),
            radius = planetR,
            center = center,
        )
        drawCircle(Color(0x660A0E1E), radius = planetR, center = Offset(center.x + planetR * 0.28f, center.y + planetR * 0.20f))
        drawCircle(Color(0x33FFFFFF), radius = planetR * 0.86f, center = Offset(center.x - planetR * 0.18f, center.y - planetR * 0.18f), style = Stroke(width = w * 0.006f))
        // 轨道环（前半，遮住行星）
        rotate(degrees = -22f + (1f - ease) * 28f, pivot = center) {
            val path = Path().apply {
                addArc(ringRect, 0f, 180f)
            }
            drawPath(path, Color(0xCC7FE3D2), style = Stroke(width = w * 0.010f, cap = StrokeCap.Round))
            val a = (-0.15 + 0.35 * p) * 2 * PI
            val rx = ringRect.width / 2f
            val ry = ringRect.height / 2f
            drawCircle(Color(0xFFF5F7FA), radius = w * 0.014f, center = Offset(center.x + cos(a).toFloat() * rx, center.y + sin(a).toFloat() * ry))
        }
        // 双星点
        drawCircle(Color(0xFF7FE3D2), radius = w * 0.012f, center = Offset(w * 0.69f, h * 0.30f), alpha = 0.85f)
        drawCircle(Color(0xFFF2A05C), radius = w * 0.008f, center = Offset(w * 0.29f, h * 0.64f), alpha = 0.75f)
    }
}
