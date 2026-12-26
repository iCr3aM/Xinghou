package com.xinghou.feature.weather.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.adaptiveMinLineHeightDp
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.renderer.GlesWeatherSurface
import com.xinghou.core.renderer.RendererRuntime
import com.xinghou.core.scene.SceneHost
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.SceneQualitySelector
import com.xinghou.core.scene.SceneState
import com.xinghou.core.scene.WeatherVeil
import com.xinghou.core.scene.tier
import com.xinghou.core.scene.fadeOutBottom
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.MotionAnimatedContent
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextRole
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.heroTemperatureFontHeightDp
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneThemeSpec
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.isActive

@Composable
internal fun HomeHero(
    body: CelestialBody,
    scene: SceneThemeSpec,
    heroHeight: Dp,
    contentWidthDp: Dp,
    contentInset: Dp = LayoutTokens.pageHorizontalPadding,
    maxTempOverride: Float? = null,
    unit: TemperatureUnit,
    tilt: State<Offset>,
    paused: Boolean,
    onTitleClick: () -> Unit,
    onToggleUnit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var foreground by remember(lifecycleOwner) { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_START, lifecycleOwner) { foreground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP, lifecycleOwner) { foreground = false }
    val motionEnabled = LocalMotionEnabled.current && foreground && !paused
    val context = androidx.compose.ui.platform.LocalContext.current
    val glesBackend = remember(context) { RendererRuntime.backendFor(context) }
    val qualitySelector = remember(context) { SceneQualitySelector.forContext(context) }
    var sceneQuality by remember(context) {
        mutableStateOf(RendererRuntime.qualityOverride ?: qualitySelector.initialQuality())
    }
    val sceneMotion = motionEnabled && sceneQuality.tier().animate
    // 滑动/暂停期间以半分辨率绘制场景（片段开销降为 1/4，风格不变），避免两页全屏着色器逐帧执行拖慢切换。
    val renderQuality = remember(sceneQuality, paused) {
        when {
            !paused -> sceneQuality
            sceneQuality == SceneQuality.HIGH || sceneQuality == SceneQuality.MEDIUM -> SceneQuality.LOW
            else -> sceneQuality
        }
    }
    LaunchedEffect(sceneMotion) {
        qualitySelector.resetHysteresis()
        if (!sceneMotion || RendererRuntime.qualityOverride != null) return@LaunchedEffect
        var last = androidx.compose.runtime.withFrameNanos { it }
        while (isActive) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            val frameMs = ((now - last) / 1_000_000L).coerceIn(1L, 200L)
            last = now
            val next = qualitySelector.onFrame(sceneQuality, frameMs, 60)
            if (next != sceneQuality) sceneQuality = next
        }
    }
    val drift = remember { Animatable(0f) }
    val phase = remember { Animatable(0f) }
    // 相位与 tilt 仅在绘制阶段经 provider 读取，避免每帧组合期解包触发 Hero 重组。
    val sceneTiltProvider: () -> Offset = { if (sceneMotion) tilt.value else Offset.Zero }
    val scenePhaseProvider: () -> Float = { if (sceneQuality == SceneQuality.STATIC) 0f else phase.value }
    LaunchedEffect(sceneMotion) {
        if (sceneMotion) {
            while (isActive) {
                drift.animateTo(1f, tween(18_000, easing = LinearEasing))
                drift.animateTo(0f, tween(18_000, easing = LinearEasing))
            }
        }
    }
    LaunchedEffect(sceneMotion) {
        if (sceneMotion) {
            while (isActive) {
                // 从当前相位续播剩余时长，避免暂停恢复/降档回升时硬跳回 0
                val remaining = (1f - phase.value).coerceIn(0f, 1f)
                phase.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = (remaining * 26_000f).toInt().coerceAtLeast(1),
                        easing = LinearEasing,
                    ),
                )
                phase.snapTo(0f)
            }
        }
    }
    LaunchedEffect(sceneQuality) {
        if (sceneQuality == SceneQuality.STATIC) phase.snapTo(0f)
    }
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .fadeOutBottom(startFraction = 0.72f, endFraction = 1f)
                .graphicsLayer {
                    val t = sceneTiltProvider()
                    translationX = drift.value * 10f + t.x * 8f
                    translationY = drift.value * 5f + t.y * 6f
                    scaleX = 1f + drift.value * 0.012f + kotlin.math.abs(t.x) * 0.010f
                    scaleY = 1f + drift.value * 0.012f + kotlin.math.abs(t.y) * 0.010f
                    rotationX = -t.y * 1.2f
                    rotationY = t.x * 1.2f
                },
        ) {
            val sceneState = SceneState(
                body = body,
                sceneKind = body.scene.kind,
                theme = scene,
                phase = 0f,
                tilt = Offset.Zero,
                daylight = scene.daylight,
            )
            if (glesBackend.isGles) {
                GlesWeatherSurface(
                    state = sceneState,
                    quality = renderQuality,
                    paused = !motionEnabled,
                    modifier = Modifier.matchParentSize(),
                    phaseProvider = scenePhaseProvider,
                    tiltProvider = sceneTiltProvider,
                    fallback = {
                        SceneHost(
                            state = sceneState,
                            quality = renderQuality,
                            paused = !motionEnabled,
                            modifier = Modifier.matchParentSize(),
                            phaseProvider = scenePhaseProvider,
                            tiltProvider = sceneTiltProvider,
                        )
                    },
                )
            } else {
                SceneHost(
                    state = sceneState,
                    quality = renderQuality,
                    paused = !motionEnabled,
                    modifier = Modifier.matchParentSize(),
                    phaseProvider = scenePhaseProvider,
                    tiltProvider = sceneTiltProvider,
                )
            }
        }

        val widthDp = contentWidthDp
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            // 固定三段基线：标题贴顶、温度贴底（状态带上方 8dp）、状态带贴底；
            // 先保留各角色 minSp 行高与最小行盒，再把剩余高度按份额分配，
            // 保证 200% 字号、320dp 与横屏最小高都不会挤压重叠。
            val fixedVertical = 8.dp + 4.dp + 8.dp + 8.dp + 12.dp
            val availableForText = (maxHeight - fixedVertical).coerceAtLeast(0.dp)
            fun lineRatio(role: AdaptiveTextRole): Float =
                role.base.lineHeight.value / role.base.fontSize.value
            val titleMinLine = adaptiveMinLineHeightDp(AdaptiveTextTokens.HeroTitle, density)
            val captionMinLine = adaptiveMinLineHeightDp(AdaptiveTextTokens.HeroCaption, density)
            val statusMinLine = adaptiveMinLineHeightDp(AdaptiveTextTokens.HeroStatus, density)
            val tempMinLine = adaptiveMinLineHeightDp(AdaptiveTextTokens.HeroTemp, density)
            val titleMinBox = maxOf(ComponentTokens.Hero.titleRowHeight, titleMinLine)
            val captionMinBox = maxOf(ComponentTokens.Hero.descriptorRowHeight, captionMinLine)
            val statusMinBox = maxOf(ComponentTokens.Hero.statusRowHeight, statusMinLine)
            val reservedMin = titleMinBox + captionMinBox + statusMinBox + tempMinLine
            val freeDp = (availableForText - reservedMin).coerceAtLeast(0.dp)
            fun capSp(role: AdaptiveTextRole, minLine: Dp, share: Float): Float {
                val lineDp = minLine + freeDp * share
                return with(density) { lineDp.toSp().value } / lineRatio(role)
            }
            val titleMaxSp = minOf(
                AdaptiveTextTokens.HeroTitle.base.fontSize.value,
                capSp(AdaptiveTextTokens.HeroTitle, titleMinBox, ComponentTokens.Hero.titleBudgetShare),
            ).coerceAtLeast(AdaptiveTextTokens.HeroTitle.minSp)
            val captionMaxSp = minOf(
                AdaptiveTextTokens.HeroCaption.base.fontSize.value,
                capSp(AdaptiveTextTokens.HeroCaption, captionMinBox, ComponentTokens.Hero.captionBudgetShare),
            ).coerceAtLeast(AdaptiveTextTokens.HeroCaption.minSp)
            val statusMaxSp = minOf(
                AdaptiveTextTokens.HeroStatus.base.fontSize.value,
                capSp(AdaptiveTextTokens.HeroStatus, statusMinBox, ComponentTokens.Hero.statusBudgetShare),
            ).coerceAtLeast(AdaptiveTextTokens.HeroStatus.minSp)
            val tempHeightCapSp = capSp(
                AdaptiveTextTokens.HeroTemp,
                tempMinLine,
                ComponentTokens.Hero.tempBudgetShare,
            )
            Column(
                modifier = Modifier
                    .widthIn(max = LayoutTokens.contentMaxWidth)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(horizontal = contentInset)
                    .padding(top = 8.dp, bottom = 12.dp)
                    .graphicsLayer {
                        val t = sceneTiltProvider()
                        translationX = t.x * 5f
                        translationY = t.y * 3f
                    },
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = ComponentTokens.Hero.titleRowHeight)
                        .xinghouClickable(onClick = onTitleClick, pressedScale = 0.97f, contentDescription = "目的地管理"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    XinghouText(
                        text = body.displayTitle,
                        role = AdaptiveTextTokens.HeroTitle,
                        color = colors.inkPrimary,
                        maxWidth = (widthDp - 26.dp).coerceAtLeast(80.dp),
                        maxLines = 1,
                        maxSp = titleMaxSp,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.size(8.dp))
                    ObservatoryGlyph(ObservatoryIcon.CHEVRON_DOWN, Modifier.size(18.dp), color = colors.inkSecondary)
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier.heightIn(min = ComponentTokens.Hero.descriptorRowHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    XinghouText(
                        text = body.primaryMetricLabel,
                        role = AdaptiveTextTokens.HeroCaption,
                        color = colors.inkSecondary,
                        maxWidth = widthDp,
                        maxLines = 1,
                        maxSp = captionMaxSp,
                    )
                }
                Spacer(Modifier.height(8.dp))
                // 温度区吸收剩余高度并贴底：先保证状态行完整，再按剩余高度收口温度字号
                val temperatureText = TemperatureFormatter.formatBody(body, unit)
                val maxTemp = maxTempOverride ?: with(density) { widthDp.value }.let { w ->
                    when {
                        w < 320f -> 78f
                        w < 360f -> 86f
                        w < 400f -> 94f
                        else -> ComponentTokens.Hero.maxTemp.toFloat()
                    }
                }
                val tempRole = AdaptiveTextTokens.HeroTemp
                BoxWithConstraints(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    val heightCapSp = with(density) {
                        heroTemperatureFontHeightDp(maxHeight.value).dp.toSp().value
                    }
                    val resolvedTempMaxSp = minOf(maxTemp, tempHeightCapSp, heightCapSp)
                        .coerceAtLeast(tempRole.minSp)
                    MotionAnimatedContent(
                        targetState = temperatureText,
                        label = "heroTemperature",
                    ) { text ->
                        XinghouText(
                            text = text,
                            role = tempRole,
                            color = colors.inkPrimary,
                            fontWeight = FontWeight.Light,
                            maxWidth = widthDp,
                            maxLines = 1,
                            maxSp = resolvedTempMaxSp,
                            modifier = Modifier
                                .xinghouClickable(
                                    onClick = onToggleUnit,
                                    pressedScale = 0.98f,
                                    contentDescription = "当前温度，点击切换温度单位",
                                )
                                .semantics { },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val statusLine = "${body.condition}  最高 ${TemperatureFormatter.formatBodyHigh(body, unit)}  最低 ${TemperatureFormatter.formatBodyLow(body, unit)}"
                Box(
                    modifier = Modifier.heightIn(min = ComponentTokens.Hero.statusRowHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    XinghouText(
                        text = statusLine,
                        role = AdaptiveTextTokens.HeroStatus,
                        color = colors.inkPrimary,
                        maxWidth = widthDp,
                        maxLines = 1,
                        maxSp = statusMaxSp,
                    )
                }
            }
        }

        WeatherVeil(
            body = body,
            phase = 0f,
            modifier = Modifier
                .matchParentSize()
                .fadeOutBottom(startFraction = 0.76f, endFraction = 0.98f),
            tilt = Offset.Zero,
            quality = renderQuality,
            paused = !motionEnabled,
            phaseProvider = scenePhaseProvider,
            tiltProvider = sceneTiltProvider,
        )
    }
}
