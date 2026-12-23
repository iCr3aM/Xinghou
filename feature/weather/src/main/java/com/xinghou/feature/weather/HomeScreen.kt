package com.xinghou.feature.weather

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xinghou.core.designsystem.component.FifteenDaySheet
import com.xinghou.core.designsystem.component.FloatingDock
import com.xinghou.core.designsystem.component.GlassCard
import com.xinghou.core.designsystem.component.PinnedBlurHeader
import com.xinghou.core.designsystem.component.TempRangeBar
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.theme.HeroPalette
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.heroPalette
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
import kotlinx.coroutines.isActive

@Composable
fun HomeRoute(
    weatherRepository: WeatherRepository,
    settingsRepository: SettingsRepository,
    onOpenLocations: () -> Unit,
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
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    onToggleUnit: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val unit = state.temperatureUnit
    val body = state.selectedBody
    val palette = remember(body?.condition, body?.scene) {
        body?.let { heroPalette(it) }
    }
    val contentBackground = remember(palette) {
        if (palette == null) {
            Brush.verticalGradient(listOf(XinghouTokens.ContentTop, XinghouTokens.ContentBottom))
        } else {
            Brush.verticalGradient(
                listOf(palette.contentTop, palette.contentMid, palette.contentBottom),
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
                    listState.firstVisibleItemScrollOffset > 150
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
            contentPadding = PaddingValues(bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(XinghouTokens.CardSpacing),
        ) {
            val pagePalette = palette ?: heroPalette(body)
            item(key = "hero") {
                HeroStage(
                    body = body,
                    heroHeight = heroHeight,
                    unit = unit,
                    palette = pagePalette,
                    onTitleClick = onOpenLocations,
                    onRefresh = onRefresh,
                    onToggleUnit = onToggleUnit,
                )
            }
            item(key = "forecast") {
                ThreeDayCard(body = body, unit = unit, palette = pagePalette, onOpen15Day = { show15DaySheet = true })
            }
            item(key = "hourly") {
                HourlyCard(body = body, unit = unit, palette = pagePalette)
            }
            item(key = "details") {
                DetailGrid(body = body, palette = pagePalette)
            }
            item(key = "advice") {
                LifeAdviceCard(body = body, palette = pagePalette)
            }
            item(key = "footer") {
                FooterNote(onOpenSettings = onOpenSettings)
            }
        }

        AnimatedVisibility(
            visible = showHeader,
            enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { -it / 4 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 6 },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            PinnedBlurHeader(
                title = body.displayTitle,
                hazeState = hazeState,
                onClick = onOpenLocations,
            )
        }

        if (show15DaySheet) {
            FifteenDaySheet(
                body = body,
                unit = unit,
                onDismiss = { show15DaySheet = false },
            )
        }

        // 底部渐变遮罩：让内容自然收束到底部悬浮按钮下方，避免文字被按钮压住。
        val scrimBottom = palette?.contentBottom ?: XinghouTokens.ContentBottom
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(190.dp)
                .background(
                    Brush.verticalGradient(
                        0f to scrimBottom.copy(alpha = 0f),
                        0.40f to scrimBottom.copy(alpha = 0.96f),
                        0.62f to scrimBottom,
                    ),
                ),
        )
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
    heroHeight: Dp,
    unit: TemperatureUnit,
    palette: HeroPalette,
    onTitleClick: () -> Unit,
    onRefresh: () -> Unit,
    onToggleUnit: () -> Unit,
) {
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
    val compact = heroHeight < 420.dp
    val tempSlotHeight = if (compact) 116.dp else 148.dp
    val maxTempSp = if (compact) 110f else 148f
    val pillBottomPadding = if (compact) 24.dp else 42.dp
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val contentWidth = (screenWidth - 48.dp).coerceAtLeast(200.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clip(RoundedCornerShape(bottomStart = 0.dp, bottomEnd = 0.dp)),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(listOf(palette.top, palette.mid, palette.bottom))),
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
        // 场景只在首屏上半部分出现，底部收束到内容背景，避免把动画/云层铺到整页。
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(96.dp)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, palette.contentTop)),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = if (compact) 10.dp else 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .height(30.dp)
                    .clickable(onClick = onTitleClick),
                verticalAlignment = Alignment.CenterVertically,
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
            Box(modifier = Modifier.height(18.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    text = body.primaryMetricLabel,
                    color = XinghouTokens.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
            val temperatureText = TemperatureFormatter.format(body.temperatureC, unit)
            val temperatureSize = autoFitSp(temperatureText, contentWidth, maxTempSp, 40f)
            val tempInteraction = remember { MutableInteractionSource() }
            val tempPressed by tempInteraction.collectIsPressedAsState()
            val tempScale by animateFloatAsState(if (tempPressed) 0.95f else 1f, label = "tempTap")
            Box(
                modifier = Modifier.height(tempSlotHeight),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = temperatureText,
                    color = XinghouTokens.TextPrimary,
                    fontSize = temperatureSize.sp,
                    fontWeight = FontWeight.Light,
                    lineHeight = (temperatureSize * 1.02f).sp,
                    maxLines = 1,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = tempScale
                            scaleY = tempScale
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .clickable(
                            interactionSource = tempInteraction,
                            indication = null,
                            onClick = onToggleUnit,
                        )
                        .semantics { contentDescription = "当前温度，点击切换温度单位" },
                )
            }
            val statusLine = "${body.condition}  最高 ${TemperatureFormatter.format(body.highC, unit)}  最低 ${TemperatureFormatter.format(body.lowC, unit)}"
            val statusSize = autoFitSp(statusLine, contentWidth, 18f, 11f)
            Box(modifier = Modifier.height(30.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    text = statusLine,
                    color = XinghouTokens.TextPrimary,
                    fontSize = statusSize.sp,
                    lineHeight = (statusSize * 1.25f).sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            Box(modifier = Modifier.height(34.dp), contentAlignment = Alignment.CenterStart) {
                EnvironmentPillChip(text = body.environmentPill.text)
            }
            Spacer(Modifier.height(pillBottomPadding))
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
            .height(32.dp)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(XinghouTokens.AccentGreen),
        )
        Text(text = text, color = XinghouTokens.TextPrimary, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun ThreeDayCard(
    body: CelestialBody,
    unit: TemperatureUnit,
    palette: HeroPalette,
    onOpen15Day: () -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
        tint = palette.cardTint,
        stroke = palette.cardStroke,
    ) {
        body.forecast.forEachIndexed { index, day ->
            ForecastRow(day = day, body = body, unit = unit, textSecondary = palette.textSecondary)
            if (index != body.forecast.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .height(1.dp)
                        .background(palette.divider),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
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

@Composable
private fun ForecastRow(
    day: ForecastDay,
    body: CelestialBody,
    unit: TemperatureUnit,
    textSecondary: Color,
) {
    val range = (day.highC - day.lowC).coerceAtLeast(1).toFloat()
    val lowSpanFraction = 0.58f
    val visibleWidth = (range / (range + 14f)).coerceIn(0.25f, 0.82f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val labelSize = autoFitSp(day.label, 46.dp, 15f, 11f)
        Box(modifier = Modifier.width(46.dp), contentAlignment = Alignment.CenterStart) {
            Text(day.label, color = XinghouTokens.TextPrimary, fontSize = labelSize.sp, maxLines = 1)
        }
        val condSize = autoFitSp(day.condition, 64.dp, 14f, 10f)
        Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.CenterStart) {
            Text(day.condition, color = textSecondary, fontSize = condSize.sp, maxLines = 1)
        }
        WeatherGlyph(kind = day.glyph, modifier = Modifier.size(22.dp))
        val lowText = TemperatureFormatter.format(day.lowC, unit)
        val highText = TemperatureFormatter.format(day.highC, unit)
        val lowSize = autoFitSp(lowText, 42.dp, 15f, 10f)
        val highSize = autoFitSp(highText, 42.dp, 15f, 10f)
        Box(modifier = Modifier.width(44.dp), contentAlignment = Alignment.CenterEnd) {
            Text(lowText, color = XinghouTokens.TextPrimary, fontSize = lowSize.sp, maxLines = 1, textAlign = TextAlign.End)
        }
        TempRangeBar(
            fraction = lowSpanFraction * visibleWidth,
            modifier = Modifier.weight(1f),
            accentStart = Color(body.scene.accentStartColor),
            accentMid = Color(body.scene.accentMidColor),
            accentEnd = Color(body.scene.accentEndColor),
        )
        Box(modifier = Modifier.width(44.dp), contentAlignment = Alignment.CenterEnd) {
            Text(highText, color = XinghouTokens.TextPrimary, fontSize = highSize.sp, maxLines = 1, textAlign = TextAlign.End)
        }
    }
}

@Composable
private fun HourlyCard(body: CelestialBody, unit: TemperatureUnit, palette: HeroPalette) {
    GlassCard(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
        tint = palette.cardTint,
        stroke = palette.cardStroke,
    ) {
        Text("未来 24 小时", color = palette.textSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            body.hourly.forEach { point: HourlyPoint ->
                Column(
                    modifier = Modifier.width(44.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val timeSize = autoFitSp(point.timeLabel, 44.dp, 13f, 9f)
                    Text(point.timeLabel, color = palette.textSecondary, fontSize = timeSize.sp, maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    val hourText = TemperatureFormatter.format(point.temperatureC, unit)
                    val hourSize = autoFitSp(hourText, 44.dp, 20f, 11f)
                    Text(
                        hourText,
                        color = XinghouTokens.TextPrimary,
                        fontSize = hourSize.sp,
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(6.dp))
                    WeatherGlyph(kind = point.glyph, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

@Composable
private fun DetailGrid(body: CelestialBody, palette: HeroPalette) {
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
                        palette = palette,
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
    palette: HeroPalette,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier.height(148.dp),
        contentPadding = PaddingValues(16.dp),
        tint = palette.cardTint,
        stroke = palette.cardStroke,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val valueSize = autoFitSp(metric.value, maxWidth, 32f, 11f)
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.height(18.dp), contentAlignment = Alignment.CenterStart) {
                    Text(
                        metric.title,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                    )
                }
                Box(modifier = Modifier.height(44.dp), contentAlignment = Alignment.CenterStart) {
                    Text(
                        metric.value,
                        color = XinghouTokens.TextPrimary,
                        fontSize = valueSize.sp,
                        fontWeight = FontWeight.Light,
                        maxLines = 1,
                    )
                }
                Box(modifier = Modifier.height(36.dp), contentAlignment = Alignment.TopStart) {
                    Text(
                        metric.caption,
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.weight(1f))
                TempRangeBar(
                    fraction = (metric.meterFraction ?: 0f).coerceIn(0.05f, 1f),
                    modifier = Modifier.fillMaxWidth(),
                    accentStart = Color(body.scene.accentStartColor),
                    accentMid = Color(body.scene.accentMidColor),
                    accentEnd = Color(body.scene.accentEndColor),
                )
            }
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
private fun LifeAdviceCard(body: CelestialBody, palette: HeroPalette) {
    GlassCard(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
        tint = palette.cardTint,
        stroke = palette.cardStroke,
    ) {
        Text("生活建议", color = palette.textSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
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
                                .height(78.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            WeatherGlyph(
                                kind = adviceGlyph(advice.glyphKey),
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = advice.label,
                                color = XinghouTokens.TextPrimary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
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
private fun FooterNote(onOpenSettings: () -> Unit) {
    Text(
        text = "数据说明",
        color = XinghouTokens.TextTertiary,
        fontSize = 12.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSettings)
            .padding(top = 2.dp, bottom = 8.dp),
        textAlign = TextAlign.Center,
    )
}
