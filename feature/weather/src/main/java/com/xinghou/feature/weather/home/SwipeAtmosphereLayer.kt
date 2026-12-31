package com.xinghou.feature.weather.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.domain.destinations.swipeFrame
import com.xinghou.core.domain.destinations.swipeLayers
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.CloudMorph
import com.xinghou.core.weatherscene.PrecipKind
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.WeatherPreset
import com.xinghou.core.weatherscene.loadForegroundCloudTexture

/**
 * 页面级气候前景层：横滑期间统一绘制旧/新目的地的前景云幕与降水，按两段深度淡变权重交替，
 * 避免每页前景在 HorizontalPager 边界被裁出硬竖缝。所有 pager 状态只在 Canvas draw 阶段读取。
 * 降水与云幕使用推进的动画时钟：旧实现把相位固定在常量 2.4s，覆盖期内雨层天然静止，
 * 停稳回落稍慢就会在整屏留下"冻住的雨"。
 */
@Composable
internal fun SwipeAtmosphereLayer(
    pagerState: PagerState,
    pages: List<CelestialBody>,
    pagePlans: List<FramePlan>,
    coverAlpha: () -> Float,
    initialPhaseSeconds: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val motionEnabled = LocalMotionEnabled.current
    // 相位由首页传入（与当前停稳页 GL 场景同源），替代旧 2.4f 常量；remember 无 key 保持连续。
    val swipeTime = remember { mutableFloatStateOf(initialPhaseSeconds) }
    LaunchedEffect(motionEnabled) {
        if (!motionEnabled) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
            last = now
            // 仅覆盖期推进时钟：非横滑期间不空转，恢复横滑时从冻结相位无缝续播。
            if (coverAlpha() > 0.001f) {
                swipeTime.floatValue = (swipeTime.floatValue + dt) % 240f
            }
        }
    }
    val cloudTexture by produceState<ImageBitmap?>(initialValue = null) {
        value = loadForegroundCloudTexture(context, "cloud_thin.png")
    }
    Canvas(modifier = modifier) {
        val cover = coverAlpha().coerceIn(0f, 1f)
        val w = size.width
        val h = size.height
        val texture = cloudTexture
        if (cover <= 0.001f || pages.isEmpty() || pagePlans.isEmpty() || w <= 0f || h <= 0f || texture == null) return@Canvas
        val frame = swipeFrame(
            currentPage = pagerState.currentPage,
            offsetFraction = pagerState.currentPageOffsetFraction,
            pageCount = pages.size,
        )
        // 位置驱动契约：左右页权重与视差都是 spatialT 的纯位置函数，翻转点连续、双向一致；
        // 视差与 PageSwipeBackdrop 同式（左页 +t / 右页 -(1-t)），云幕与背景位移同源。
        val layers = swipeLayers(frame.spatialT)
        val spatialT = frame.spatialT
        val t = swipeTime.floatValue
        val leftPlan = pagePlans.getOrNull(frame.leftPage)
        val rightPlan = pagePlans.getOrNull(frame.rightPage).takeIf { frame.rightPage != frame.leftPage }
        val entries = listOf(
            Triple(leftPlan, layers.leftFade, spatialT),
            Triple(rightPlan, layers.rightFade, -(1f - spatialT)),
        )
        for ((plan, layerFade, parallax) in entries) {
            if (plan == null || layerFade <= 0.001f) continue
            val strength = foregroundCloudStrength(plan) * cover * layerFade
            if (strength > 0.01f) {
                drawTexturedCloudVeil(
                    image = texture,
                    w = w,
                    h = h,
                    t = t,
                    strength = strength,
                    tint = androidx.compose.ui.graphics.Color(plan.cloudLightArgb),
                    parallaxFraction = parallax,
                )
            }
            val precip = plan.precip
            // 连续 alpha 渐变：旧实现 layerFade > 0.5f 硬门槛让降水在中段整层瞬现/瞬隐。
            if (precip.kind != PrecipKind.NONE && precip.intensity > 0.01f && layerFade > 0.001f) {
                val intensity = (precip.intensity.coerceIn(0f, 1f) * cover * layerFade).coerceIn(0f, 1f)
                val reduced = plan.tier == QualityTier.LITE || plan.tier == QualityTier.LOW
                val seed = plan.bodyId.hashCode()
                when (precip.kind) {
                    PrecipKind.RAIN -> drawRainForeground(w, h, t, intensity * if (reduced) 0.62f else 1f, precip.windSlope, androidx.compose.ui.graphics.Color(precip.colorArgb), seed)
                    PrecipKind.SNOW -> drawSnowForeground(w, h, t, intensity * if (reduced) 0.62f else 1f, precip.windSlope, seed)
                    PrecipKind.GLASS_RAIN -> drawGlassForeground(w, h, t, intensity * if (reduced) 0.62f else 1f, seed)
                    PrecipKind.IRON_RAIN -> drawMoltenForeground(w, h, t, intensity * if (reduced) 0.62f else 1f, precip.windSlope, seed, metallic = true)
                    PrecipKind.ROCK_RAIN -> drawMoltenForeground(w, h, t, intensity * if (reduced) 0.62f else 1f, precip.windSlope, seed, metallic = false)
                    PrecipKind.METHANE_RAIN -> drawMethaneForeground(w, h, t, intensity * if (reduced) 0.62f else 1f, seed)
                    PrecipKind.NONE -> Unit
                }
            }
        }
    }
}

private fun foregroundCloudStrength(plan: FramePlan): Float {
    if (plan.cloudMorph == CloudMorph.NONE || !plan.animated || plan.tier == QualityTier.STATIC) return 0f
    val base = when (plan.preset) {
        WeatherPreset.CLEAR_DAY, WeatherPreset.CLEAR_NIGHT -> 0f
        WeatherPreset.PARTLY -> 0.46f
        WeatherPreset.CLOUDY, WeatherPreset.FOG, WeatherPreset.HAZE, WeatherPreset.DUST -> 0.68f
        else -> 0.86f
    }
    val morph = if (plan.cloudMorph == CloudMorph.VENUS_DECK) 0.55f else 1f
    val reduced = if (plan.tier == QualityTier.LITE || plan.tier == QualityTier.LOW) 0.82f else 1f
    return base * morph * reduced
}
