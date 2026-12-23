package com.xinghou.feature.weather

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DetailMetric
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.WeatherGlyphKind
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

@Composable
fun HomeRoute(
    weatherRepository: WeatherRepository,
    onOpenLocations: () -> Unit,
    onOpenKnowledge: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(weatherRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        onOpenLocations = onOpenLocations,
        onOpenKnowledge = onOpenKnowledge,
        onOpenSettings = onOpenSettings,
        onRefresh = viewModel::refresh,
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
    modifier: Modifier = Modifier,
) {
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
                    onTitleClick = onOpenLocations,
                    onRefresh = onRefresh,
                )
            }
            item(key = "forecast") {
                ThreeDayCard(body = body, onOpen15Day = { show15DaySheet = true })
            }
            item(key = "hourly") {
                HourlyCard(body = body)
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
    onTitleClick: () -> Unit,
    onRefresh: () -> Unit,
) {
    val scene = body.scene
    val lifecycleOwner = LocalLifecycleOwner.current
    var isForeground by remember(lifecycleOwner) { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_START, lifecycleOwner) { isForeground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP, lifecycleOwner) { isForeground = false }
    val motionEnabled = LocalMotionEnabled.current && isForeground
    val drift = remember { Animatable(0f) }
    LaunchedEffect(motionEnabled) {
        if (motionEnabled) {
            while (isActive) {
                drift.animateTo(1f, tween(durationMillis = 18_000, easing = LinearEasing))
                drift.animateTo(0f, tween(durationMillis = 18_000, easing = LinearEasing))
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
                    Brush.verticalGradient(
                        listOf(
                            Color(scene.topColor),
                            Color(scene.midColor),
                            Color(scene.bottomColor),
                        ),
                    ),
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
            SceneArtwork(
                kind = scene.kind,
                accentStart = Color(scene.accentStartColor),
                accentMid = Color(scene.accentMidColor),
                modifier = Modifier.matchParentSize(),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer(alpha = 0.04f + drift.value * 0.05f)
                .background(
                    Brush.radialGradient(
                        listOf(Color(scene.accentMidColor), Color.Transparent),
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
            val temperatureText = TemperatureFormatter.formatCelsius(body.temperatureC)
            val temperatureSize = when {
                temperatureText.length >= 9 -> 52.sp
                temperatureText.length >= 8 -> 60.sp
                temperatureText.length >= 7 -> 72.sp
                temperatureText.length >= 6 -> 86.sp
                temperatureText.length >= 5 -> 104.sp
                temperatureText.length == 4 -> 124.sp
                else -> 148.sp
            }
            Text(
                text = temperatureText,
                color = XinghouTokens.TextPrimary,
                fontSize = temperatureSize,
                fontWeight = FontWeight.Light,
                lineHeight = (temperatureSize.value * 1.05f).sp,
                maxLines = 1,
            )
            val statusLine = "${body.condition}  最高 ${TemperatureFormatter.formatCelsius(body.highC)}  最低 ${TemperatureFormatter.formatCelsius(body.lowC)}"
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
    }
}

@Composable
private fun SceneArtwork(
    kind: SceneKind,
    accentStart: Color,
    accentMid: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (kind) {
            SceneKind.EARTH_NIGHT_CLOUD -> {
                drawCircle(Color(0x33A9B9D8), radius = w * 0.34f, center = Offset(w * 0.78f, h * 0.16f))
                drawOval(Color(0x660A0E1E), topLeft = Offset(-w * 0.18f, h * 0.66f), size = Size(w * 1.36f, h * 0.42f))
            }
            SceneKind.MARS_TWILIGHT -> {
                drawCircle(Color(0x33E2A26B), radius = w * 0.23f, center = Offset(w * 0.82f, h * 0.24f))
                drawOval(Color(0x880F0A0E), topLeft = Offset(-w * 0.2f, h * 0.68f), size = Size(w * 1.4f, h * 0.42f))
            }
            SceneKind.MOON_NIGHT -> {
                repeat(22) { index ->
                    val x = ((index * 37) % 100) / 100f * w
                    val y = ((index * 53) % 55) / 100f * h
                    drawCircle(Color.White.copy(alpha = 0.30f), radius = 1.2.dp.toPx(), center = Offset(x, y))
                }
                drawOval(Color(0xAA050913), topLeft = Offset(-w * 0.25f, h * 0.73f), size = Size(w * 1.5f, h * 0.45f))
            }
            SceneKind.MERCURY_SOLAR -> {
                drawCircle(Color(0x55FFF1D0), radius = w * 0.28f, center = Offset(w * 0.72f, h * 0.28f))
                drawCircle(Color(0xCCFFF5E0), radius = w * 0.12f, center = Offset(w * 0.72f, h * 0.28f))
                drawOval(Color(0xCC0B0B0D), topLeft = Offset(-w * 0.3f, h * 0.75f), size = Size(w * 1.6f, h * 0.42f))
            }
            SceneKind.VENUS_CLOUD -> {
                drawOval(Color(0x44E8B773), topLeft = Offset(-w * 0.2f, h * 0.38f), size = Size(w * 0.95f, h * 0.26f))
                drawOval(Color(0x33E8B773), topLeft = Offset(w * 0.32f, h * 0.22f), size = Size(w * 0.9f, h * 0.22f))
                drawOval(Color(0x88160E08), topLeft = Offset(-w * 0.2f, h * 0.72f), size = Size(w * 1.4f, h * 0.4f))
            }
            SceneKind.JUPITER_BANDS -> {
                repeat(5) { index ->
                    val y = h * (0.28f + index * 0.11f)
                    drawOval(
                        color = if (index % 2 == 0) accentMid.copy(alpha = 0.16f) else accentStart.copy(alpha = 0.10f),
                        topLeft = Offset(-w * 0.22f, y),
                        size = Size(w * 1.5f, h * 0.14f),
                    )
                }
            }
            SceneKind.SATURN_RINGS -> {
                drawOval(
                    color = accentMid.copy(alpha = 0.20f),
                    topLeft = Offset(-w * 0.1f, h * 0.42f),
                    size = Size(w * 1.25f, h * 0.42f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()),
                )
                drawOval(Color(0x660A0F1C), topLeft = Offset(-w * 0.2f, h * 0.72f), size = Size(w * 1.4f, h * 0.42f))
            }
            SceneKind.PLUTO_ICE -> {
                drawCircle(Color(0x55D9E6FF), radius = w * 0.16f, center = Offset(w * 0.80f, h * 0.22f))
                drawOval(Color(0xAA0A0F1A), topLeft = Offset(-w * 0.2f, h * 0.72f), size = Size(w * 1.4f, h * 0.42f))
            }
            SceneKind.SUN_PHOTOSPHERE -> {
                drawCircle(Color(0x44F6B85C), radius = w * 0.36f, center = Offset(w * 0.78f, h * 0.28f))
                drawCircle(Color(0x88F6C453), radius = w * 0.24f, center = Offset(w * 0.78f, h * 0.28f))
                drawOval(Color(0xCC140B06), topLeft = Offset(-w * 0.25f, h * 0.74f), size = Size(w * 1.5f, h * 0.42f))
            }
            SceneKind.URANUS_BANDS -> {
                repeat(3) { index ->
                    val y = h * (0.34f + index * 0.14f)
                    drawOval(
                        color = accentMid.copy(alpha = 0.12f),
                        topLeft = Offset(-w * 0.2f, y),
                        size = Size(w * 1.4f, h * 0.12f),
                    )
                }
                drawOval(Color(0xAA07111B), topLeft = Offset(-w * 0.2f, h * 0.72f), size = Size(w * 1.4f, h * 0.42f))
            }
            SceneKind.NEPTUNE_BANDS -> {
                repeat(4) { index ->
                    val y = h * (0.28f + index * 0.12f)
                    drawOval(
                        color = accentStart.copy(alpha = 0.14f),
                        topLeft = Offset(-w * 0.2f, y),
                        size = Size(w * 1.4f, h * 0.10f),
                    )
                }
                drawOval(Color(0xAA080D1C), topLeft = Offset(-w * 0.2f, h * 0.72f), size = Size(w * 1.4f, h * 0.42f))
            }
            SceneKind.DEEP_SEA -> {
                repeat(6) { index ->
                    val y = h * (0.18f + index * 0.11f)
                    drawLine(
                        Color(0x224B86B8),
                        Offset(-w * 0.1f, y),
                        Offset(w * 1.1f, y - h * 0.02f),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
                drawOval(Color(0xCC040B1C), topLeft = Offset(-w * 0.25f, h * 0.72f), size = Size(w * 1.5f, h * 0.44f))
            }
        }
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
private fun ThreeDayCard(body: CelestialBody, onOpen15Day: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
    ) {
        GlassCard {
            body.forecast.forEachIndexed { index, day ->
                ForecastRow(day = day, body = body)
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
private fun ForecastRow(day: ForecastDay, body: CelestialBody) {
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
        Text(TemperatureFormatter.formatCelsius(day.lowC), color = XinghouTokens.TextPrimary, fontSize = 15.sp, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(38.dp))
        TempRangeBar(
            fraction = lowSpanFraction * visibleWidth,
            modifier = Modifier.weight(1f),
            accentStart = Color(body.scene.accentStartColor),
            accentMid = Color(body.scene.accentMidColor),
            accentEnd = Color(body.scene.accentEndColor),
        )
        Text(TemperatureFormatter.formatCelsius(day.highC), color = XinghouTokens.TextPrimary, fontSize = 15.sp, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.width(38.dp))
    }
}

@Composable
private fun HourlyCard(body: CelestialBody) {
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
                        Text(
                            TemperatureFormatter.formatCelsius(point.temperatureC),
                            color = XinghouTokens.TextPrimary,
                            fontSize = 20.sp,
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