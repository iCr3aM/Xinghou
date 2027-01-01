package com.xinghou.feature.weather.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.domain.destinations.swipeFrame
import com.xinghou.core.domain.destinations.swipeLayers
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.SceneFrame
import com.xinghou.core.weatherscene.ScenePage
import com.xinghou.core.weatherscene.gl.SceneSession
import com.xinghou.core.weatherscene.CloudMorph
import com.xinghou.core.weatherscene.PrecipKind
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.WeatherPreset
import com.xinghou.core.weatherscene.loadForegroundCloudTexture

/** 实时路径只有一层跨页穿字云幕，静止、拖动、落位共用它；降水完全由 GL 绘制。 */
@Composable
internal fun LiveCloudVeil(
    viewport: () -> SceneFrame,
    session: SceneSession,
    paused: Boolean,
    modifier: Modifier = Modifier,
) {
    val currentViewport by rememberUpdatedState(viewport)
    val hasClouds by remember {
        derivedStateOf {
            val frame = currentViewport()
            fun visible(page: ScenePage) = page.scrollFraction < 0.99f && foregroundCloudStrength(page.plan) > 0f
            visible(frame.left) || frame.right?.let { visible(it) } == true
        }
    }
    if (!hasClouds) return
    val context = LocalContext.current
    val motion = LocalMotionEnabled.current
    val clouds by produceState<Pair<ImageBitmap, ImageBitmap?>?>(null, motion) {
        val middle = loadForegroundCloudTexture(context, "cloud_thin.png") ?: return@produceState
        val near = if (motion) loadForegroundCloudTexture(context, "cloud_cumulonimbus.png") else null
        value = middle to near
    }
    val (texture, closeCloud) = clouds ?: return
    val arrival = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (motion) arrival.animateTo(1f, tween(220)) else arrival.snapTo(1f)
    }
    val tick = remember { mutableLongStateOf(0L) }
    val animate = !paused && LocalMotionEnabled.current
    LaunchedEffect(animate) {
        if (animate) while (true) withFrameNanos { tick.longValue = it }
    }
    Canvas(modifier) {
        // 只在绘制阶段订阅帧，不用 Compose 自己累加相位。
        tick.longValue
        val frame = currentViewport()
        fun veil(page: ScenePage, weight: Float, offset: Float) {
            val strength = foregroundCloudStrength(page.plan) * weight * arrival.value
            if (strength <= 0f || page.scrollFraction >= 1f) return
            translate(top = -size.height * page.scrollFraction) {
                val time = session.sceneTime(page.plan.bodyId)
                val tint = Color(page.plan.cloudLightArgb)
                drawTexturedCloudVeil(texture, size.width, size.height, time, strength, tint, offset)
                // 手指带动近云先越过温标，半途停住仍随会话时钟漂移，回拖不重播。
                val crossing = if (motion) cloudCrossing(offset) else 0f
                if (closeCloud != null && crossing > 0f) {
                    drawTexturedCloudVeil(
                        closeCloud, size.width, size.height, time, strength * crossing, tint, offset, near = true,
                    )
                }
            }
        }
        veil(frame.left, 1f - frame.rightWeight, frame.leftOffset)
        frame.right?.let { veil(it, frame.rightWeight, frame.rightOffset) }
    }
}

/**
 * 低档位页面级气候前景层：横滑期间统一绘制旧/新目的地的前景云幕与降水，按两段深度淡变权重交替，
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
            if (plan == null) continue
            val distance = kotlin.math.abs(parallax)
            val cloudWeight = 1f - distance * distance * (3f - 2f * distance)
            val strength = foregroundCloudStrength(plan) * cover * cloudWeight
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

internal fun cloudCrossing(offset: Float): Float {
    val d = kotlin.math.abs(offset)
    fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    return ease(d / 0.24f) * ease((0.76f - d) / 0.34f)
}

internal fun foregroundCloudStrength(plan: FramePlan): Float {
    if (plan.cloudMorph != CloudMorph.PHOTO_BANKS || !plan.animated || plan.tier == QualityTier.STATIC) return 0f
    val base = when (plan.preset) {
        WeatherPreset.CLEAR_DAY, WeatherPreset.CLEAR_NIGHT -> 0f
        WeatherPreset.PARTLY -> 0.46f
        WeatherPreset.CLOUDY, WeatherPreset.FOG, WeatherPreset.HAZE, WeatherPreset.DUST -> 0.68f
        else -> 0.86f
    }
    val reduced = if (plan.tier == QualityTier.LITE || plan.tier == QualityTier.LOW) 0.82f else 1f
    return base * reduced
}
