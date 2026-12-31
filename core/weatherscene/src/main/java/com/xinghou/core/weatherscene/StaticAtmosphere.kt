package com.xinghou.core.weatherscene

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.sin
import kotlin.random.Random

/** 非大气场景不使用通用晴天云图。专属降水纹理仍按材质选取。 */
internal fun FramePlan.staticOverlayName(): String? = when {
    mode == SceneMode.ATMOSPHERE -> overlayName
    overlayName == "glass_rain" || overlayName == "iron_rain" || overlayName == "rock_rain" -> overlayName
    else -> null
}

/** 无 GL 回退只画穿过视野的开放形状。坐标确定，重绘和暂停不改变相位。 */
internal fun DrawScope.drawLocalAtmosphere(plan: FramePlan, opacity: Float) {
    val w = size.width
    val h = size.height
    val scale = size.minDimension
    val random = Random(317)
    when (plan.mode) {
        SceneMode.SUN, SceneMode.DECK -> {
            val solar = plan.mode == SceneMode.SUN
            val activity = plan.phenomena.solarActivity
            if (solar && activity == 0f) return
            val tint = if (solar) Color(0xFFFFB257) else Color(plan.cloudLightArgb)
            val path = Path()
            repeat(if (solar) 5 else 9) { i ->
                val y = if (solar) 0.38f - 0.055f * i else 0.10f * i
                val lift = if (solar) 0.13f + 0.14f * activity else 0.055f * sin(i * 1.7f)
                repeat(7) { j ->
                    val base = y + random.nextFloat() * 0.043f
                    val x = 0.36f + sin(i * 1.6f) * 0.35f
                    path.reset()
                    path.moveTo(-0.1f * w, (base + if (solar) 0.2f else 0f) * h)
                    path.cubicTo(x * w, (base - lift) * h, (x + 0.25f) * w, (base + lift * 0.4f) * h,
                        1.1f * w, (base - lift) * h)
                    val width = if (j == 0) 0.072f else if (solar) 0.002f else 0.018f
                    drawPath(path, tint, alpha = opacity * (if (j == 0 || !solar) 0.055f else 0.19f),
                        style = Stroke(width = scale * width))
                }
            }
        }
        SceneMode.AIRLESS, SceneMode.GALAXY, SceneMode.DEEP_SEA -> {
            val sea = plan.mode == SceneMode.DEEP_SEA
            val strength = when (plan.mode) {
                SceneMode.GALAXY -> 1f
                SceneMode.DEEP_SEA -> 0.24f
                else -> plan.starIntensity
            }
            repeat(if (sea) 52 else 208) {
                val center = Offset(random.nextFloat() * w, random.nextFloat() * h)
                val flux = random.nextFloat()
                drawCircle(Color(plan.cloudLightArgb), scale * (0.0006f + flux * 0.0014f), center,
                    alpha = opacity * strength * flux)
            }
        }
    }
}
