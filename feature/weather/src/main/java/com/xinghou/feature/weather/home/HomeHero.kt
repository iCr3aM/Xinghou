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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import com.xinghou.core.designsystem.component.sharedCityElement
import com.xinghou.core.designsystem.component.adaptiveMinLineHeightDp
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.renderer.CloudDepthPass
import com.xinghou.core.renderer.GlesCloudOverlay
import com.xinghou.core.renderer.GlesWeatherSurface
import com.xinghou.core.renderer.RendererRuntime
import com.xinghou.core.scene.SceneHost
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.heroPalette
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
    paused: Boolean,
    onTitleClick: () -> Unit,
    onToggleUnit: () -> Unit,
    heroSemanticsHidden: Boolean = false,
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
    // 质量监测与场景动画解耦：即使降到 STATIC 停帧，仍持续观测帧耗时以便低延迟恢复。
    val qualityMonitoring = motionEnabled && RendererRuntime.qualityOverride == null
    // 滑动/暂停期间以半分辨率绘制场景（片段开销降为 1/4，风格不变），避免两页全屏着色器逐帧执行拖慢切换。
    val renderQuality = remember(sceneQuality, paused) {
        when {
            !paused -> sceneQuality
            sceneQuality == SceneQuality.HIGH || sceneQuality == SceneQuality.MEDIUM -> SceneQuality.LOW
            else -> sceneQuality
        }
    }
    LaunchedEffect(qualityMonitoring) {
        qualitySelector.resetHysteresis()
        if (!qualityMonitoring) return@LaunchedEffect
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
    // 相位仅在绘制阶段经 provider 读取，避免每帧组合期解包触发 Hero 重组。
    // 相位为单调递增的连续周期计数（不回到 0），暂停或 STATIC 时停在当前相位，恢复后无缝续播。
    val scenePhaseProvider: () -> Float = { phase.value }
    var glesFailed by remember(body.id) { mutableStateOf(false) }
    var overlayReady by remember(body.id, body.condition, renderQuality, motionEnabled) { mutableStateOf(false) }
    var overlayFailed by remember(body.id, body.condition) { mutableStateOf(false) }
    // 真 3D 云穿字：仅在 GLES 可用、动画运行（前台且未暂停）、非静态且地球低海拔有云层时启用，
    // 失败或关闭动效/高山场景自动恢复 AGSL 云切割。
    val overlayEligible = glesBackend.isGles && !glesFailed && motionEnabled && !overlayFailed &&
        CloudDepthPass.overlayActiveFor(
            body.scene.kind, body.condition, renderQuality, true,
            elevationM = body.climateSpec?.elevationM ?: 0.0,
        )
    val overlayActive = overlayEligible && overlayReady
    val overlayActiveState = rememberUpdatedState(overlayActive)
    val cloudCutProvider: () -> Float = remember {
        { if (overlayActiveState.value) CloudDepthPass.cutEnd(scenePhaseProvider()) else 0f }
    }
    val sceneState = SceneState(
        body = body,
        sceneKind = body.scene.kind,
        theme = scene,
        phase = 0f,
        daylight = scene.daylight,
    )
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
                // 连续推进到下一个整周期：26 秒/周期，跨周期不重置相位，避免云/雨/流场跳变
                val nextCycle = kotlin.math.floor(phase.value) + 1f
                val remaining = (nextCycle - phase.value).coerceIn(0f, 1f)
                phase.animateTo(
                    targetValue = nextCycle,
                    animationSpec = tween(
                        durationMillis = (remaining * 26_000f).toInt().coerceAtLeast(1),
                        easing = LinearEasing,
                    ),
                )
            }
        }
    }
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .then(if (heroSemanticsHidden) Modifier.clearAndSetSemantics {} else Modifier),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .fadeOutBottom(startFraction = 0.72f, endFraction = 1f)
                .graphicsLayer {
                    translationX = drift.value * 10f
                    translationY = drift.value * 5f
                    scaleX = 1f + drift.value * 0.012f
                    scaleY = 1f + drift.value * 0.012f
                },
        ) {
            if (glesBackend.isGles) {
                GlesWeatherSurface(
                    state = sceneState,
                    quality = renderQuality,
                    paused = !motionEnabled,
                    modifier = Modifier.matchParentSize(),
                    phaseProvider = scenePhaseProvider,
                    cloudCutProvider = cloudCutProvider,
                    onFallback = { glesFailed = true },
                    fallback = {
                        SceneHost(
                            state = sceneState,
                            quality = renderQuality,
                            paused = !motionEnabled,
                            modifier = Modifier.matchParentSize(),
                            phaseProvider = scenePhaseProvider,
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
                )
            }
        }

        val palette = remember(body) { heroPalette(body) }
        // 顶部文字保护渐变；底部保持透明，让场景经 fadeOutBottom 自然融入整页连续背景，
        // 避免 Hero 底缘再压一层 contentBottom 形成硬边分割。
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to palette.contentTop.copy(alpha = 0.86f),
                        0.28f to androidx.compose.ui.graphics.Color.Transparent,
                        1f to androidx.compose.ui.graphics.Color.Transparent,
                    ),
                ),
        )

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
                    .padding(top = 8.dp, bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .sharedCityElement(body.id)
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
            quality = renderQuality,
            paused = !motionEnabled,
            phaseProvider = scenePhaseProvider,
            suppressCloudVeil = overlayActive,
        )
        if (overlayEligible) {
            GlesCloudOverlay(
                state = sceneState,
                quality = renderQuality,
                active = overlayEligible,
                modifier = Modifier
                    .matchParentSize()
                    .fadeOutBottom(startFraction = 0.76f, endFraction = 0.98f)
                    .graphicsLayer {
                        translationX = drift.value * 10f
                        translationY = drift.value * 5f
                        scaleX = 1f + drift.value * 0.012f
                        scaleY = 1f + drift.value * 0.012f
                    },
                phaseProvider = scenePhaseProvider,
                onReady = { overlayReady = true },
                onFailed = { overlayFailed = true },
            )
        }
    }
}
