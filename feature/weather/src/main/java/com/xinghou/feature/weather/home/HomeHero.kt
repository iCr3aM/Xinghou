package com.xinghou.feature.weather.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.scene.SceneHost
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.SceneQualitySelector
import com.xinghou.core.scene.SceneState
import com.xinghou.core.scene.WeatherVeil
import com.xinghou.core.scene.tier
import com.xinghou.core.scene.fadeOutBottom
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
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
    onSelectNext: () -> Unit,
    onSelectPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var foreground by remember(lifecycleOwner) { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_START, lifecycleOwner) { foreground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP, lifecycleOwner) { foreground = false }
    val motionEnabled = LocalMotionEnabled.current && foreground && !paused
    val context = androidx.compose.ui.platform.LocalContext.current
    val qualitySelector = remember(context) { SceneQualitySelector.forContext(context) }
    var sceneQuality by remember(context) { mutableStateOf(qualitySelector.initialQuality()) }
    val sceneMotion = motionEnabled && sceneQuality.tier().animate
    val activeTilt = if (sceneMotion) tilt.value else Offset.Zero
    LaunchedEffect(sceneMotion) {
        qualitySelector.resetHysteresis()
        if (!sceneMotion) return@LaunchedEffect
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
    val thresholdPx = with(density) { (contentWidthDp * 0.25f).toPx() }
    var drag by remember(body.id) { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .pointerInput(body.id, contentWidthDp) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragCancel = { drag = 0f },
                    onDragEnd = {
                        if (drag <= -thresholdPx) onSelectNext() else if (drag >= thresholdPx) onSelectPrevious()
                        drag = 0f
                    },
                    onHorizontalDrag = { change, amount ->
                        change.consume()
                        drag = (drag + amount).coerceIn(-thresholdPx * 1.6f, thresholdPx * 1.6f)
                    },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .fadeOutBottom(startFraction = 0.72f, endFraction = 1f)
                .graphicsLayer {
                    translationX = drift.value * 10f + drag * 0.35f + activeTilt.x * 16f
                    translationY = drift.value * 5f + activeTilt.y * 12f
                    scaleX = 1f + drift.value * 0.012f + kotlin.math.abs(activeTilt.x) * 0.012f
                    scaleY = 1f + drift.value * 0.012f + kotlin.math.abs(activeTilt.y) * 0.012f
                    rotationX = -activeTilt.y * 2.2f
                    rotationY = activeTilt.x * 2.2f
                    cameraDistance = 14f
                },
        ) {
            val scenePhase = if (sceneQuality == SceneQuality.STATIC) 0f else phase.value
            val sceneState = SceneState(
                body = body,
                sceneKind = body.scene.kind,
                theme = scene,
                phase = scenePhase,
                tilt = activeTilt,
                daylight = scene.daylight,
            )
            SceneHost(
                state = sceneState,
                quality = sceneQuality,
                paused = !motionEnabled,
                modifier = Modifier.matchParentSize(),
            )
        }

        val widthDp = contentWidthDp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = LayoutTokens.contentMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(horizontal = contentInset)
                .padding(top = 8.dp, bottom = 10.dp)
                .graphicsLayer {
                    translationX = drag * 0.18f + activeTilt.x * 8f
                    translationY = activeTilt.y * 4f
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
                    maxWidth = (widthDp - 24.dp).coerceAtLeast(80.dp),
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.size(6.dp))
                ObservatoryGlyph(ObservatoryIcon.CHEVRON_DOWN, Modifier.size(18.dp), color = colors.inkSecondary)
            }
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
                )
            }
            val temperatureText = TemperatureFormatter.formatBody(body, unit)
            val maxTemp = maxTempOverride ?: with(density) { widthDp.value }.let { w ->
                when {
                    w < 320f -> 78f
                    w < 360f -> 86f
                    w < 400f -> 94f
                    else -> ComponentTokens.Hero.maxTemp.toFloat()
                }
            }
            var tempPressed by remember { mutableStateOf(false) }
            val tempScale by animateFloatAsState(
                targetValue = if (tempPressed && motionEnabled) 0.97f else 1f,
                label = "heroTempTap",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 84.dp)
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val tempRole = AdaptiveTextTokens.HeroTemp
                    val ratio = tempRole.base.lineHeight.value / tempRole.base.fontSize.value
                    val heightCapSp = with(density) { maxHeight.toSp().value } / ratio
                    val resolvedMaxSp = minOf(maxTemp, heightCapSp).coerceAtLeast(tempRole.minSp)
                    XinghouText(
                        text = temperatureText,
                        role = tempRole,
                        color = colors.inkPrimary,
                        fontWeight = FontWeight.Light,
                        maxWidth = widthDp,
                        maxLines = 1,
                        maxSp = resolvedMaxSp,
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = tempScale
                                scaleY = tempScale
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .xinghouClickable(
                                onClick = onToggleUnit,
                                pressedScale = 1f,
                                contentDescription = "当前温度，点击切换温度单位",
                            )
                            .semantics { },
                    )
                }
            }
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
                )
            }
        }
        }

        WeatherVeil(
            body = body,
            phase = if (sceneQuality == SceneQuality.STATIC) 0f else phase.value,
            modifier = Modifier
                .matchParentSize()
                .fadeOutBottom(startFraction = 0.76f, endFraction = 0.98f),
            tilt = activeTilt,
            quality = sceneQuality,
            paused = !motionEnabled,
        )
    }
}
