package com.xinghou.feature.weather.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xinghou.core.designsystem.component.AdviceGlyph
import com.xinghou.core.designsystem.component.MetricGlyph
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.metricAccent
import com.xinghou.core.designsystem.component.metricKindForPill
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.scene.SceneHost
import com.xinghou.core.scene.SceneQualitySelector
import com.xinghou.core.scene.SceneState
import com.xinghou.core.scene.WeatherVeil
import com.xinghou.core.scene.fadeOutBottom
import com.xinghou.core.designsystem.theme.HeroPalette
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneThemeSpec
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import kotlinx.coroutines.isActive

@Composable
internal fun HomeHero(
    body: CelestialBody,
    scene: SceneThemeSpec,
    palette: HeroPalette,
    heroHeight: Dp,
    contentWidthDp: Dp,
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
    LaunchedEffect(motionEnabled) {
        if (!motionEnabled) return@LaunchedEffect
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
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            while (isActive) {
                drift.animateTo(1f, tween(18_000, easing = LinearEasing))
                drift.animateTo(0f, tween(18_000, easing = LinearEasing))
            }
        }
    }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            while (isActive) {
                phase.snapTo(0f)
                phase.animateTo(1f, tween(26_000, easing = LinearEasing))
            }
        }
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
                    translationX = drift.value * 10f + drag * 0.35f + tilt.value.x * 16f
                    translationY = drift.value * 5f + tilt.value.y * 12f
                    scaleX = 1f + drift.value * 0.012f + kotlin.math.abs(tilt.value.x) * 0.012f
                    scaleY = 1f + drift.value * 0.012f + kotlin.math.abs(tilt.value.y) * 0.012f
                    rotationX = -tilt.value.y * 2.2f
                    rotationY = tilt.value.x * 2.2f
                    cameraDistance = 14f
                },
        ) {
            val sceneState = SceneState(
                body = body,
                sceneKind = body.scene.kind,
                theme = scene,
                phase = phase.value,
                tilt = tilt.value,
                daylight = scene.daylight,
            )
            SceneHost(
                state = sceneState,
                quality = sceneQuality,
                modifier = Modifier.matchParentSize(),
            )
        }

        val widthDp = contentWidthDp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = ComponentTokens.Hero.contentInset)
                .padding(top = 12.dp)
                .graphicsLayer {
                    translationX = drag * 0.18f + tilt.value.x * 8f
                    translationY = tilt.value.y * 4f
                },
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = ComponentTokens.Hero.titleRowHeight)
                    .xinghouClickable(onClick = onTitleClick, pressedScale = 0.97f, contentDescription = "目的地管理"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val titleSp = autoFitSp(body.displayTitle, widthDp - 24.dp, XinghouTypeScale.PageTitle.fontSize.value, 14f)
                Text(
                    text = body.displayTitle,
                    color = colors.inkPrimary,
                    fontSize = titleSp.sp,
                    lineHeight = (titleSp * 1.24f).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.size(6.dp))
                ObservatoryGlyph(ObservatoryIcon.CHEVRON_DOWN, Modifier.size(18.dp), color = colors.inkSecondary)
            }
            Box(
                modifier = Modifier.heightIn(min = ComponentTokens.Hero.descriptorRowHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                val descSp = autoFitSp(body.primaryMetricLabel, widthDp, XinghouTypeScale.Caption.fontSize.value, 10f)
                Text(
                    text = body.primaryMetricLabel,
                    color = colors.inkSecondary,
                    fontSize = descSp.sp,
                    lineHeight = (descSp * 1.3f).sp,
                    maxLines = 1,
                )
            }
            val temperatureText = TemperatureFormatter.formatBody(body, unit)
            val maxTemp = with(density) { widthDp.value }.let { w ->
                when {
                    w < 340f -> 84f
                    w < 380f -> 94f
                    else -> ComponentTokens.Hero.maxTemp.toFloat()
                }
            }
            val temperatureSize = autoFitSp(temperatureText, widthDp, maxTemp, ComponentTokens.Hero.minTemp.toFloat())
            var tempPressed by remember { mutableStateOf(false) }
            val tempScale by animateFloatAsState(
                targetValue = if (tempPressed && motionEnabled) 0.97f else 1f,
                label = "heroTempTap",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 88.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = temperatureText,
                    color = colors.inkPrimary,
                    fontSize = temperatureSize.sp,
                    fontWeight = FontWeight.Light,
                    lineHeight = (temperatureSize * 1.0f).sp,
                    maxLines = 1,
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
            val statusLine = "${body.condition}  最高 ${TemperatureFormatter.formatBodyHigh(body, unit)}  最低 ${TemperatureFormatter.formatBodyLow(body, unit)}"
            val statusSp = autoFitSp(statusLine, widthDp, XinghouTypeScale.Condition.fontSize.value, 9f)
            Box(
                modifier = Modifier.heightIn(min = ComponentTokens.Hero.statusRowHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = statusLine,
                    color = colors.inkPrimary,
                    fontSize = statusSp.sp,
                    lineHeight = (statusSp * 1.28f).sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(12.dp))
            EnvironmentChipRow(text = body.environmentPill.text, kind = body.environmentPill.kind)
        }

        WeatherVeil(
            body = body,
            phase = phase.value,
            modifier = Modifier
                .matchParentSize()
                .fadeOutBottom(startFraction = 0.76f, endFraction = 0.98f),
            tilt = tilt.value,
        )
    }
}

@Composable
private fun EnvironmentChipRow(text: String, kind: com.xinghou.core.model.PillKind) {
    val colors = LocalXinghouColors.current
    val metricKind = metricKindForPill(kind)
    val textSp = autoFitSp(text, 220.dp, XinghouTypeScale.Caption.fontSize.value, 8f)
    Row(
        modifier = Modifier
            .heightIn(min = ComponentTokens.Hero.pillHeight)
            .clip(ShapeTokens.Full)
            .background(colors.plateRaised)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MetricGlyph(kind = metricKind, modifier = Modifier.size(14.dp), color = metricAccent(metricKind))
        Spacer(Modifier.size(7.dp))
        Text(text = text, color = colors.inkPrimary, fontSize = textSp.sp, lineHeight = (textSp * 1.25f).sp, maxLines = 1)
    }
}
