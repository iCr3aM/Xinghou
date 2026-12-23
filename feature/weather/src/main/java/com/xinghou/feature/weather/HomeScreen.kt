package com.xinghou.feature.weather

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import kotlinx.coroutines.isActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xinghou.core.designsystem.component.FifteenDaySheet
import com.xinghou.core.designsystem.component.FloatingDock
import com.xinghou.core.designsystem.component.GlassCard
import com.xinghou.core.designsystem.component.PinnedBlurHeader
import com.xinghou.core.designsystem.component.TempRangeBar
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DetailMetric
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherGlyphKind
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

@Composable
fun HomeRoute(
    weatherRepository: WeatherRepository,
    settingsRepository: SettingsRepository,
    onOpenLocations: () -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(weatherRepository, settingsRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        onOpenLocations = onOpenLocations,
        onOpenKnowledge = onOpenKnowledge,
        onOpenSettings = onOpenSettings,
        onRefresh = viewModel::refresh,
        onToggleUnit = viewModel::toggleTemperatureUnit,
        modifier = modifier,
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenLocations: () -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    onToggleUnit: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val unit = state.temperatureUnit
    val body = state.selectedBody
    val contentBackground = remember(body) {
        if (body == null) {
            Brush.verticalGradient(listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom))
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(body.scene.contentTopColor),
                    XinghouTokens.ContentMid,
                    Color(body.scene.contentBottomColor),
                ),
            )
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(contentBackground),
    ) {
        if (body == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在准备天气…", color = XinghouTokens.TextSecondary, fontSize = 16.sp)
            }
            return@Box
        }

        val listState = rememberLazyListState()
        val hazeState = remember { HazeState() }
        var show15DaySheet by remember { mutableStateOf(false) }
        val showHeader by remember {
            derivedStateOf {
                listState.firstVisibleItemIndex > 0 ||
                    listState.firstVisibleItemScrollOffset > 180
            }
        }
        val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
        val heroHeight = (screenHeightDp * XinghouTokens.HeroHeightFraction)
            .coerceAtLeast(380.dp)
            .coerceAtMost(560.dp)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .haze(hazeState),
            contentPadding = PaddingValues(bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(XinghouTokens.CardSpacing),
        ) {
            item(key = "hero") {
                HeroStage(
                    body = body,
                    heroHeight = heroHeight,
                    unit = unit,
                    onTitleClick = onOpenLocations,
                    onRefresh = onRefresh,
                    onToggleUnit = onToggleUnit,
                )
            }
            item(key = "forecast") {
                ThreeDayCard(body = body, unit = unit, onOpen15Day = { show15DaySheet = true })
            }
            item(key = "hourly") {
                HourlyCard(body = body, unit = unit)
            }
            item(key = "details") {
                DetailGrid(body = body)
            }
            item(key = "advice") {
                LifeAdviceCard(body = body)
            }
            item(key = "explore") {
                ExploreBar(onOpenKnowledge = onOpenKnowledge)
            }
            item(key = "footer") {
                FooterNote(onOpenSettings = onOpenSettings)
            }
        }

        if (showHeader) {
            PinnedBlurHeader(
                title = body.displayTitle,
                hazeState = hazeState,
                onClick = onOpenLocations,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        if (show15DaySheet) {
            FifteenDaySheet(
                body = body,
                unit = unit,
                onDismiss = { show15DaySheet = false },
            )
        }

        FloatingDock(
            onLocationsClick = onOpenLocations,
            onNowClick = onRefresh,
            onAddClick = onOpenLocations,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        )
    }
}

@Composable
private fun HeroStage(
    body: CelestialBody,
    heroHeight: androidx.compose.ui.unit.Dp,
    unit: TemperatureUnit,
    onTitleClick: () -> Unit,
    onRefresh: () -> Unit,
    onToggleUnit: () -> Unit,
) {
    val scene = body.scene
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember(lifecycleOwner) { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_START, lifecycleOwner) { isForeground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP, lifecycleOwner) { isForeground = false }
    val motionEnabled = LocalMotionEnabled.current && isForeground
    val drift = remember { Animatable(0f) }
    val phase = remember { Animatable(0f) }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            while (isActive) {
                drift.animateTo(1f, tween(durationMillis = 18_000, easing = LinearEasing))
                drift.animateTo(0f, tween(durationMillis = 18_000, easing = LinearEasing))
            }
        }
    }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            while (isActive) {
                phase.animateTo(1f, tween(durationMillis = 26_000, easing = LinearEasing))
                phase.snapTo(0f)
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clip(RoundedCornerShape(bottomStart = 0.dp, bottomEnd = 0.dp)),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(listOf(palette.top, palette.mid, palette.bottom)),
                ),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer(
                    translationX = drift.value * 10f,
                    translationY = drift.value * 5f,
                    scaleX = 1f + drift.value * 0.012f,
                    scaleY = 1f + drift.value * 0.012f,
                ),
        ) {
            HeroScene(body = body, phase = phase.value, modifier = Modifier.matchParentSize())
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer(alpha = 0.04f + drift.value * 0.05f)
                .background(
                    Brush.radialGradient(
                        listOf(palette.accentMid, Color.Transparent),
                    ),
                ),
        )
        // 场景只在首屏上半部分出现，底部收束到内容背景，避免把动画/云层铺到整页。
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(96.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(scene.contentTopColor)),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 34.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable(onClick = onTitleClick),
            ) {
                Text(
                    text = body.displayTitle,
                    color = XinghouTokens.TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = "  ⌄",
                    color = XinghouTokens.TextSecondary,
                    fontSize = 16.sp,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = body.primaryMetricLabel,
                color = XinghouTokens.TextSecondary,
                fontSize = 13.sp,
            )
            val temperatureText = TemperatureFormatter.format(body.temperatureC, unit)
            val temperatureSize = when {
                temperatureText.length >= 9 -> 52.sp
                temperatureText.length >= 8 -> 60.sp
                temperatureText.length >= 7 -> 72.sp
                temperatureText.length >= 6 -> 86.sp
                temperatureText.length >= 5 -> 104.sp
                temperatureText.length == 4 -> 124.sp
                else -> 148.sp
            }
            val tempInteraction = remember { MutableInteractionSource() }
            val tempPressed by tempInteraction.collectIsPressedAsState()
            val tempScale by animateFloatAsState(if (tempPressed) 0.95f else 1f, label = "tempTap")
            Text(
                text = temperatureText,
                color = XinghouTokens.TextPrimary,
                fontSize = temperatureSize,
                fontWeight = FontWeight.Light,
                lineHeight = (temperatureSize.value * 1.05f).sp,
                maxLines = 1,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = tempScale
                        scaleY = tempScale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }
                    .clickable(
                        interactionSource = tempInteraction,
                        indication = null,
                        onClick = onToggleUnit,
                    )
                    .semantics { contentDescription = "当前温度，点击切换温度单位" },
            )
            val statusLine = "${body.condition}  最高 ${TemperatureFormatter.format(body.highC, unit)}  最低 ${TemperatureFormatter.format(body.lowC, unit)}"
            val statusSize = if (statusLine.length > 22) 14.sp else if (statusLine.length > 17) 16.sp else 18.sp
            Text(
                text = statusLine,
                color = XinghouTokens.TextPrimary,
                fontSize = statusSize,
                lineHeight = (statusSize.value * 1.3f).sp,
                fontWeight = FontWeight.Normal,
                maxLines = 2,
            )
            Spacer(Modifier.height(14.dp))
            EnvironmentPillChip(text = body.environmentPill.text)
        }
        // 沙尘暴等天气下，半透明尘幕覆盖在文字之上，让温度被隐隐约约挡住。
        WeatherVeil(
            body = body,
            phase = phase.value,
            modifier = Modifier.matchParentSize(),
        )
    }
}


@Composable
private fun EnvironmentPillChip(text: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(XinghouTokens.AccentGreen),
        )
        Text(text = text, color = XinghouTokens.TextPrimary, fontSize = 13.sp)
    }
}

@Composable
private fun ThreeDayCard(body: CelestialBody, unit: TemperatureUnit, onOpen15Day: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
    ) {
        GlassCard {
            body.forecast.forEachIndexed { index, day ->
                ForecastRow(day = day, body = body, unit = unit)
                if (index != body.forecast.lastIndex) {
                    Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable(onClick = onOpen15Day),
                contentAlignment = Alignment.Center,
            ) {
                Text("查看 15 日天气", color = XinghouTokens.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ForecastRow(day: ForecastDay, body: CelestialBody, unit: TemperatureUnit) {
    val range = (day.highC - day.lowC).coerceAtLeast(1).toFloat()
    val lowSpanFraction = 0.58f
    val visibleWidth = (range / (range + 14f)).coerceIn(0.25f, 0.82f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(day.label, color = XinghouTokens.TextPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(42.dp))
        Text(day.condition, color = XinghouTokens.TextSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(62.dp))
        WeatherGlyph(kind = day.glyph, modifier = Modifier.size(22.dp))
        val lowText = TemperatureFormatter.format(day.lowC, unit)
        val highText = TemperatureFormatter.format(day.highC, unit)
        val tempSize = if (lowText.length > 4 || highText.length > 4) 12.sp else 15.sp
        Text(lowText, color = XinghouTokens.TextPrimary, fontSize = tempSize, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(44.dp))
        TempRangeBar(
            fraction = lowSpanFraction * visibleWidth,
            modifier = Modifier.weight(1f),
            accentStart = Color(body.scene.accentStartColor),
            accentMid = Color(body.scene.accentMidColor),
            accentEnd = Color(body.scene.accentEndColor),
        )
        Text(highText, color = XinghouTokens.TextPrimary, fontSize = tempSize, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(44.dp))
    }
}

@Composable
private fun HourlyCard(body: CelestialBody, unit: TemperatureUnit) {
    Column(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
    ) {
        GlassCard {
            Text("未来 24 小时", color = XinghouTokens.TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                body.hourly.forEach { point: HourlyPoint ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(point.timeLabel, color = XinghouTokens.TextSecondary, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        val hourText = TemperatureFormatter.format(point.temperatureC, unit)
                        Text(
                            hourText,
                            color = XinghouTokens.TextPrimary,
                            fontSize = if (hourText.length > 4) 15.sp else 20.sp,
                            fontWeight = FontWeight.Light,
                        )
                        Spacer(Modifier.height(8.dp))
                        WeatherGlyph(kind = point.glyph, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailGrid(body: CelestialBody) {
    Column(
        modifier = Modifier.padding(horizontal = XinghouTokens.PageHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        body.details.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowItems.forEach { metric ->
                    DetailCard(
                        metric = metric,
                        body = body,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DetailCard(
    metric: DetailMetric,
    body: CelestialBody,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier,
        contentPadding = PaddingValues(18.dp),
    ) {
        Text(metric.title, color = XinghouTokens.TextSecondary, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        val valueSize = when {
            metric.value.length > 13 -> 18.sp
            metric.value.length > 9 -> 23.sp
            metric.value.length > 6 -> 28.sp
            else -> 32.sp
        }
        Text(
            metric.value,
            color = XinghouTokens.TextPrimary,
            fontSize = valueSize,
            fontWeight = FontWeight.Light,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            metric.caption,
            color = XinghouTokens.TextSecondary,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        metric.meterFraction?.let { fraction ->
            Spacer(Modifier.height(14.dp))
            TempRangeBar(
                fraction = fraction.coerceIn(0.05f, 1f),
                modifier = Modifier.fillMaxWidth(),
                accentStart = Color(body.scene.accentStartColor),
                accentMid = Color(body.scene.accentMidColor),
                accentEnd = Color(body.scene.accentEndColor),
            )
        }
    }
}

private fun adviceGlyph(key: String): WeatherGlyphKind = when (key) {
    "sun", "coat" -> WeatherGlyphKind.SUN
    "wind", "dust" -> WeatherGlyphKind.DUST
    "rain" -> WeatherGlyphKind.RAIN
    "snow" -> WeatherGlyphKind.SNOW
    "cloud" -> WeatherGlyphKind.CLOUD
    else -> WeatherGlyphKind.CLOUD_SUN
}

@Composable
private fun LifeAdviceCard(body: CelestialBody) {
    GlassCard(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
    ) {
        Text("生活建议", color = XinghouTokens.TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            body.advice.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { advice ->
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(86.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            WeatherGlyph(
                                kind = adviceGlyph(advice.glyphKey),
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = advice.label,
                                color = XinghouTokens.TextPrimary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ExploreBar(onOpenKnowledge: () -> Unit) {
    GlassCard(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth()
            .clickable(onClick = onOpenKnowledge),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("星候知识", color = XinghouTokens.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text("看懂这颗星球的天气", color = XinghouTokens.TextSecondary, fontSize = 12.sp)
            }
            Text("进入  ›", color = XinghouTokens.TextSecondary, fontSize = 13.sp)
        }
    }
}

@Composable
private fun FooterNote(onOpenSettings: () -> Unit) {
    Text(
        text = "数据说明与来源",
        color = XinghouTokens.TextTertiary,
        fontSize = 12.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSettings)
            .padding(bottom = 8.dp),
        textAlign = TextAlign.Center,
    )
}