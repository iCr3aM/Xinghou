package com.xinghou.feature.weather

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.xinghou.core.designsystem.component.AdviceGlyph
import com.xinghou.core.designsystem.component.FifteenDaySheet
import com.xinghou.core.designsystem.component.FloatingDock
import com.xinghou.core.designsystem.component.GlassCard
import com.xinghou.core.designsystem.component.LifeAdviceSheet
import com.xinghou.core.designsystem.component.MetricGlyph
import com.xinghou.core.designsystem.component.PinnedBlurHeader
import com.xinghou.core.designsystem.component.TempRangeBar
import com.xinghou.core.designsystem.component.WeatherGlyph
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.fitSp
import com.xinghou.core.designsystem.component.metricAccent
import com.xinghou.core.designsystem.component.metricKindForPill
import com.xinghou.core.designsystem.component.metricKindForTitle
import com.xinghou.core.designsystem.component.pressScale
import com.xinghou.core.designsystem.scene.HeroScene
import com.xinghou.core.designsystem.scene.WeatherVeil
import com.xinghou.core.designsystem.scene.fadeOutBottom
import com.xinghou.core.designsystem.theme.HeroPalette
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.TabularNumbers
import com.xinghou.core.designsystem.theme.XinghouLineHeight
import com.xinghou.core.designsystem.theme.XinghouTokens
import com.xinghou.core.designsystem.theme.XinghouType
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.designsystem.theme.pageGradientBrush
import com.xinghou.core.domain.TemperatureFormatter
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.DetailMetric
import com.xinghou.core.model.ForecastDay
import com.xinghou.core.model.HourlyPoint
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.TemperatureUnit
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.isActive

private val AppleEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun HomeRoute(
    weatherRepository: WeatherRepository,
    settingsRepository: SettingsRepository,
    onOpenManage: () -> Unit,
    onOpenAdd: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.factory(weatherRepository, settingsRepository),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        state = state,
        onOpenManage = onOpenManage,
        onOpenAdd = onOpenAdd,
        onOpenSettings = onOpenSettings,
        onSelectNext = viewModel::selectNext,
        onSelectPrevious = viewModel::selectPrevious,
        onToggleUnit = viewModel::toggleTemperatureUnit,
        modifier = modifier,
    )
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenManage: () -> Unit,
    onOpenAdd: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectNext: () -> Unit = {},
    onSelectPrevious: () -> Unit = {},
    onToggleUnit: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val unit = state.temperatureUnit
    val body = state.selectedBody
    val motionEnabled = LocalMotionEnabled.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(XinghouTokens.ContentBottom),
    ) {
        if (body == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在准备天气…", color = XinghouTokens.TextSecondary, fontSize = XinghouType.CardTitle)
            }
            return@Box
        }

        var show15DaySheet by remember { mutableStateOf(false) }
        val savedIds = state.savedBodyIds

        AnimatedContent(
            targetState = body,
            transitionSpec = {
                homeSwitchTransition(
                    savedIds = savedIds,
                    fromId = initialState.id,
                    toId = targetState.id,
                    motionEnabled = motionEnabled,
                )
            },
            contentKey = { it.id },
            label = "homeBody",
            modifier = Modifier.fillMaxSize(),
        ) { targetBody ->
            HomePageContent(
                body = targetBody,
                palette = heroPalette(targetBody),
                unit = unit,
                savedIds = savedIds,
                onOpenManage = onOpenManage,
                onToggleUnit = onToggleUnit,
                onSelectNext = onSelectNext,
                onSelectPrevious = onSelectPrevious,
                onOpen15Day = { show15DaySheet = true },
                onOpenSettings = onOpenSettings,
            )
        }

        if (show15DaySheet) {
            FifteenDaySheet(
                body = body,
                unit = unit,
                onDismiss = { show15DaySheet = false },
            )
        }

        val pageCount = savedIds.size.coerceAtLeast(1)
        val currentPage = state.selectedIndex.coerceIn(0, pageCount - 1)
        FloatingDock(
            pageCount = pageCount,
            currentPage = currentPage,
            onManageClick = onOpenManage,
            onAddClick = onOpenAdd,
            onNextClick = onSelectNext,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        )
    }
}

private fun homeSwitchTransition(
    savedIds: List<String>,
    fromId: String,
    toId: String,
    motionEnabled: Boolean,
): ContentTransform {
    if (!motionEnabled) {
        return fadeIn(tween(0)) togetherWith fadeOut(tween(0))
    }
    val direction = SavedDestinations.direction(savedIds, fromId, toId)
    val enter = slideInHorizontally(tween(320, easing = AppleEasing)) { width ->
        (direction * width * 0.28f).toInt()
    } + fadeIn(tween(240)) + scaleIn(tween(320, easing = AppleEasing), initialScale = 0.97f)
    val exit = slideOutHorizontally(tween(320, easing = AppleEasing)) { width ->
        (-direction * width * 0.28f).toInt()
    } + fadeOut(tween(200)) + scaleOut(tween(260, easing = AppleEasing), targetScale = 0.97f)
    return enter togetherWith exit
}

@Composable
private fun HomePageContent(
    body: CelestialBody,
    palette: HeroPalette,
    unit: TemperatureUnit,
    savedIds: List<String>,
    onOpenManage: () -> Unit,
    onToggleUnit: () -> Unit,
    onSelectNext: () -> Unit,
    onSelectPrevious: () -> Unit,
    onOpen15Day: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val listState = rememberLazyListState()
    val hazeState = remember { HazeState() }
    // 底部预留 = Dock 高度 × max(fontScale, 1) + 余量：200% 字体滚到底时最后一张卡文字不被 Dock 压住。
    val fontScale = LocalDensity.current.fontScale
    val listBottomPadding = XinghouTokens.DockReserveHeight * maxOf(fontScale, 1f) +
        XinghouTokens.ListBottomPaddingMargin
    val headerThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }.toInt()
    val showHeader by remember(headerThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 ||
                listState.firstVisibleItemScrollOffset > headerThresholdPx
        }
    }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val heroHeight = (screenHeightDp * XinghouTokens.HeroHeightFraction)
        .coerceAtLeast(XinghouTokens.HeroMinHeight)
        .coerceAtMost(XinghouTokens.HeroMaxHeight)
    val pageBrush = remember(palette, heroHeight, screenHeightDp) {
        pageGradientBrush(palette, heroHeight.value / screenHeightDp.value.coerceAtLeast(1f))
    }
    var swipeOffset by remember { mutableFloatStateOf(0f) }
    var selectedAdvice by remember { mutableStateOf<LifeAdvice?>(null) }
    val hourlyScrollState = remember(body.id) { ScrollState(0) }
    val tilt = rememberTiltParallax(LocalMotionEnabled.current)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pageBrush),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .haze(hazeState),
            contentPadding = PaddingValues(bottom = listBottomPadding),
            verticalArrangement = Arrangement.spacedBy(XinghouTokens.CardSpacing),
        ) {
            item(key = "hero") {
                HeroStage(
                    body = body,
                    heroHeight = heroHeight,
                    unit = unit,
                    palette = palette,
                    swipeOffset = swipeOffset,
                    tilt = tilt,
                    onTitleClick = onOpenManage,
                    onToggleUnit = onToggleUnit,
                    modifier = Modifier.pointerInput(body.id, savedIds) {
                        val threshold = XinghouTokens.HeroSwipeThreshold.toPx()
                        detectHorizontalDragGestures(
                            onDragStart = { swipeOffset = 0f },
                            onDragEnd = {
                                if (swipeOffset <= -threshold) {
                                    onSelectNext()
                                } else if (swipeOffset >= threshold) {
                                    onSelectPrevious()
                                }
                                swipeOffset = 0f
                            },
                            onDragCancel = { swipeOffset = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                swipeOffset = (swipeOffset + dragAmount).coerceIn(-220f, 220f)
                            },
                        )
                    },
                )
            }
            item(key = "forecast") {
                ThreeDayCard(body = body, unit = unit, palette = palette, onOpen15Day = onOpen15Day)
            }
            item(key = "hourly") {
                HourlyCard(body = body, unit = unit, palette = palette, scrollState = hourlyScrollState)
            }
            item(key = "details") {
                DetailGrid(body = body, palette = palette)
            }
            item(key = "advice") {
                LifeAdviceCard(
                    body = body,
                    palette = palette,
                    onAdviceClick = { selectedAdvice = it },
                )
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
                palette = palette,
                onClick = onOpenManage,
            )
        }

        // 底部渐变遮罩：让内容自然收束到底部悬浮按钮下方，避免文字被按钮压住。
        val scrimBottom = palette.contentBottom
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(XinghouTokens.HeroBottomFadeHeight)
                .background(
                    Brush.verticalGradient(
                        0f to scrimBottom.copy(alpha = 0f),
                        0.40f to scrimBottom.copy(alpha = 0.96f),
                        0.62f to scrimBottom,
                    ),
                ),
        )
        selectedAdvice?.let { advice ->
            LifeAdviceSheet(
                body = body,
                advice = advice,
                unit = unit,
                onDismiss = { selectedAdvice = null },
            )
        }
    }
}

@Composable
private fun HeroStage(
    body: CelestialBody,
    heroHeight: Dp,
    unit: TemperatureUnit,
    palette: HeroPalette,
    onTitleClick: () -> Unit,
    onToggleUnit: () -> Unit,
    modifier: Modifier = Modifier,
    swipeOffset: Float = 0f,
    tilt: State<Offset> = remember { mutableStateOf(Offset.Zero) },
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
    val compact = heroHeight < XinghouTokens.HeroCompactThreshold
    val tempSlotHeight = if (compact) XinghouTokens.HeroTempSlotCompact else XinghouTokens.HeroTempSlot
    val maxTempSp = if (compact) XinghouType.HeroTempCompactMax else XinghouType.HeroTempMax
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val contentWidth = (screenWidth - XinghouTokens.HeroContentInset).coerceAtLeast(XinghouTokens.HeroContentMinWidth)
    val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val titleSp = autoFitSp(body.displayTitle, contentWidth - 20.dp, XinghouType.HeroTitle.value, 14f)
    val descSp = autoFitSp(body.primaryMetricLabel, contentWidth, XinghouType.HeroDescriptor.value, 10f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clip(RoundedCornerShape(bottomStart = XinghouTokens.Space0, bottomEnd = XinghouTokens.Space0)),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .fadeOutBottom(startFraction = 0.72f, endFraction = 1f)
                .graphicsLayer {
                    translationX = drift.value * 10f + swipeOffset * 0.14f + tilt.value.x * 16f
                    translationY = drift.value * 5f + tilt.value.y * 12f
                    scaleX = 1f + drift.value * 0.012f + kotlin.math.abs(tilt.value.x) * 0.012f
                    scaleY = 1f + drift.value * 0.012f + kotlin.math.abs(tilt.value.y) * 0.012f
                    // 传感器透视：轻微旋转 + 拉远相机距离，配合 shader 内 parallax 形成层次
                    rotationX = -tilt.value.y * 2.2f
                    rotationY = tilt.value.x * 2.2f
                    cameraDistance = 14f
                },
        ) {
            HeroScene(
                body = body,
                phase = phase.value,
                modifier = Modifier.matchParentSize(),
                tilt = tilt.value,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = XinghouTokens.HeroTextInset)
                .padding(top = if (compact) XinghouTokens.Space10 else XinghouTokens.Space16),
        ) {
            val titleInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .heightIn(min = XinghouTokens.HeroTitleRowHeight * fontScale)
                    .pressScale(titleInteraction, pressedScale = 0.97f)
                    .clickable(interactionSource = titleInteraction, indication = null, onClick = onTitleClick),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = body.displayTitle,
                    color = XinghouTokens.TextPrimary,
                    fontSize = titleSp.sp,
                    lineHeight = (titleSp * 1.28f).sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = "  ⌄",
                    color = palette.textSecondary,
                    fontSize = XinghouType.CardTitle,
                )
            }
            Box(modifier = Modifier.heightIn(min = XinghouTokens.HeroDescriptorRowHeight * fontScale), contentAlignment = Alignment.CenterStart) {
                Text(
                    text = body.primaryMetricLabel,
                    color = palette.textSecondary,
                    fontSize = descSp.sp,
                    lineHeight = (descSp * 1.35f).sp,
                    maxLines = 1,
                )
            }
            val temperatureText = TemperatureFormatter.formatBody(body, unit)
            val temperatureSize = autoFitSp(temperatureText, contentWidth, maxTempSp, 26f)
            val tempInteraction = remember { MutableInteractionSource() }
            val tempPressed by tempInteraction.collectIsPressedAsState()
            val tempScale by animateFloatAsState(if (tempPressed) 0.95f else 1f, label = "tempTap")
            Box(
                // 温度槽占据 Hero 剩余高度（最小高度由 token 保证），
                // 文字垂直居中：320dp 等小屏下不再出现 Hero 底部大面积空档。
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = tempSlotHeight),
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
            val statusLine = "${body.condition}  最高 ${TemperatureFormatter.formatBodyHigh(body, unit)}  最低 ${TemperatureFormatter.formatBodyLow(body, unit)}"
            val statusSize = autoFitSp(statusLine, contentWidth, XinghouType.HeroStatus.value, 8f)
            Box(modifier = Modifier.heightIn(min = XinghouTokens.HeroStatusRowHeight * fontScale), contentAlignment = Alignment.CenterStart) {
                Text(
                    text = statusLine,
                    color = XinghouTokens.TextPrimary,
                    fontSize = statusSize.sp,
                    lineHeight = (statusSize * 1.25f).sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(XinghouTokens.HeroPillGap))
            Box(modifier = Modifier.heightIn(min = XinghouTokens.HeroPillRowHeight * fontScale), contentAlignment = Alignment.CenterStart) {
                EnvironmentPillChip(text = body.environmentPill.text, kind = body.environmentPill.kind)
            }
        }
        // 沙尘暴等天气下，半透明尘幕覆盖在文字之上，并在 Hero 底缘前淡出，避免与内容区形成硬边。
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
private fun EnvironmentPillChip(text: String, kind: com.xinghou.core.model.PillKind) {
    val metricKind = metricKindForPill(kind)
    val textSp = autoFitSp(text, 220.dp, XinghouType.Compact.value, 8f)
    Row(
        modifier = Modifier
            .heightIn(min = XinghouTokens.PillHeight)
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f))
            .border(XinghouTokens.Hairline, Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
            .padding(horizontal = XinghouTokens.Space12),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(XinghouTokens.Space7),
    ) {
        MetricGlyph(
            kind = metricKind,
            modifier = Modifier.size(XinghouTokens.Space14),
            color = metricAccent(metricKind),
        )
        Text(
            text = text,
            color = XinghouTokens.TextPrimary,
            fontSize = textSp.sp,
            lineHeight = (textSp * 1.25f).sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun ThreeDayCard(
    body: CelestialBody,
    unit: TemperatureUnit,
    palette: HeroPalette,
    onOpen15Day: () -> Unit,
) {
    val buttonInteraction = remember { MutableInteractionSource() }
    val forecastTempSp = XinghouType.ForecastTemp.value
    GlassCard(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
        contentPadding = PaddingValues(XinghouTokens.CardInnerPadding),
        tint = palette.cardTint,
        stroke = palette.cardStroke,
    ) {
        body.forecast.forEachIndexed { index, day ->
            ForecastRow(day = day, body = body, unit = unit, textSecondary = palette.textSecondary, tempSp = forecastTempSp)
            if (index != body.forecast.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = XinghouTokens.Space3)
                        .height(XinghouTokens.Space1)
                        .background(palette.divider),
                )
            }
        }
        Spacer(Modifier.height(XinghouTokens.Space10))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(XinghouTokens.CardButtonHeight)
                .pressScale(buttonInteraction, pressedScale = 0.97f)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.10f))
                .clickable(interactionSource = buttonInteraction, indication = null, onClick = onOpen15Day),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "查看近15日天气",
                color = XinghouTokens.TextPrimary,
                fontSize = XinghouType.SectionTitle,
                lineHeight = XinghouLineHeight.SectionTitle,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun ForecastRow(
    day: ForecastDay,
    body: CelestialBody,
    unit: TemperatureUnit,
    textSecondary: Color,
    tempSp: Float,
) {
    val range = (day.highC - day.lowC).coerceAtLeast(1).toFloat()
    val lowSpanFraction = 0.58f
    // 320dp 等窄屏：压缩固定列宽，保证温度范围条可见宽度 ≥ 行宽 25%。
    val compact = LocalConfiguration.current.screenWidthDp < 360
    val labelWidth = if (compact) XinghouTokens.ForecastCompactLabelWidth else XinghouTokens.ForecastTimeWidth
    val conditionWidth = if (compact) XinghouTokens.ForecastCompactConditionWidth else XinghouTokens.ForecastConditionWidth
    val glyphSize = if (compact) XinghouTokens.ForecastCompactGlyphSize else XinghouTokens.ForecastGlyphSize
    val tempWidth = if (compact) XinghouTokens.ForecastCompactTempWidth else XinghouTokens.ForecastTempWidth
    val rowGap = if (compact) XinghouTokens.ForecastCompactRowGap else XinghouTokens.Space4
    val labelSp = autoFitSp(day.label, labelWidth, XinghouType.ForecastLabel.value, 8f)
    val conditionSp = autoFitSp(day.condition, conditionWidth, XinghouType.ForecastCondition.value, 7f)
    val lowPreview = TemperatureFormatter.formatDayLow(day, unit)
    val highPreview = TemperatureFormatter.formatDayHigh(day, unit)
    val tempTextSp = minOf(
        autoFitSp(lowPreview, tempWidth, tempSp, 7f),
        autoFitSp(highPreview, tempWidth, tempSp, 7f),
    )
    val visibleWidth = (range / (range + 14f)).coerceIn(0.25f, 0.82f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(XinghouTokens.ForecastRowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(rowGap),
    ) {
        Box(modifier = Modifier.width(labelWidth), contentAlignment = Alignment.CenterStart) {
            Text(
                day.label,
                color = XinghouTokens.TextPrimary,
                fontSize = labelSp.sp,
                lineHeight = (labelSp * 1.25f).sp,
                maxLines = 1,
            )
        }
        Box(modifier = Modifier.width(conditionWidth), contentAlignment = Alignment.Center) {
            Text(
                day.condition,
                color = textSecondary,
                fontSize = conditionSp.sp,
                lineHeight = (conditionSp * 1.25f).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        WeatherGlyph(kind = day.glyph, modifier = Modifier.size(glyphSize))
        val lowText = lowPreview
        val highText = highPreview
        Box(modifier = Modifier.width(tempWidth), contentAlignment = Alignment.CenterEnd) {
            Text(
                lowText,
                color = XinghouTokens.TextPrimary,
                fontSize = tempTextSp.sp,
                lineHeight = XinghouLineHeight.DayTemp,
                style = TabularNumbers,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
        }
        TempRangeBar(
            fraction = lowSpanFraction * visibleWidth,
            modifier = Modifier.weight(1f),
            accentStart = Color(body.scene.accentStartColor),
            accentMid = Color(body.scene.accentMidColor),
            accentEnd = Color(body.scene.accentEndColor),
        )
        Box(modifier = Modifier.width(tempWidth), contentAlignment = Alignment.CenterEnd) {
            Text(
                highText,
                color = XinghouTokens.TextPrimary,
                fontSize = tempTextSp.sp,
                lineHeight = XinghouLineHeight.DayTemp,
                style = TabularNumbers,
                maxLines = 1,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun HourlyCard(
    body: CelestialBody,
    unit: TemperatureUnit,
    palette: HeroPalette,
    scrollState: ScrollState,
) {
    val visibleColumns = XinghouTokens.HourlyVisibleColumns
    val compactWidth = LocalConfiguration.current.screenWidthDp < 360
    val hourlyTempSp = (if (compactWidth) XinghouType.HourlyTempCompact else XinghouType.HourlyTemp).value
    val spacing = XinghouTokens.GridGap
    GlassCard(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
        contentPadding = PaddingValues(XinghouTokens.CardInnerPadding),
        tint = palette.cardTint,
        stroke = palette.cardStroke,
    ) {
        Text(
            "24 小时天气",
            color = palette.textSecondary,
            fontSize = XinghouType.SectionTitle,
            lineHeight = XinghouLineHeight.SectionTitle,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(XinghouTokens.Space8))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(XinghouTokens.Hairline)
                .background(palette.divider),
        )
        Spacer(Modifier.height(XinghouTokens.Space10))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columnWidth = (maxWidth - spacing * (visibleColumns - 1)) / visibleColumns
            val totalWidth = columnWidth * body.hourly.size + spacing * (body.hourly.size - 1).coerceAtLeast(0)
            val hourlyFontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
            // 时间行与温度行之间的独立曲线带：曲线只画在带内，不再与文字行重叠。
            val timeRowHeight = XinghouTokens.HourlyTimeRowHeight * hourlyFontScale
            val bandHeight = XinghouTokens.HourlyCurveBandHeight * hourlyFontScale
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState),
            ) {
            Box(modifier = Modifier.width(totalWidth)) {
            Canvas(modifier = Modifier.matchParentSize()) {
                if (body.hourly.size >= 2) {
                    val temps = body.hourly.map { it.temperatureK ?: it.temperatureC.toDouble() }
                    val maxV = temps.maxOrNull() ?: 0.0
                    val minV = temps.minOrNull() ?: 0.0
                    val span = (maxV - minV).coerceAtLeast(0.0001)
                    val bandTopPx = timeRowHeight.toPx()
                    val bandHeightPx = bandHeight.toPx()
                    val colPx = columnWidth.toPx()
                    val gap = spacing.toPx()
                    fun xAt(i: Int) = i * (colPx + gap) + colPx * 0.5f
                    fun yAt(v: Double): Float {
                        val t = ((v - minV) / span).toFloat()
                        return bandTopPx + bandHeightPx * (0.82f - t * 0.64f)
                    }
                    val path = Path().apply {
                        moveTo(xAt(0), yAt(temps[0]))
                        for (i in 1 until temps.size) {
                            val px = xAt(i - 1); val py = yAt(temps[i - 1])
                            val cx = xAt(i); val cy = yAt(temps[i])
                            cubicTo((px + cx) / 2f, py, (px + cx) / 2f, cy, cx, cy)
                        }
                    }
                    drawPath(path, color = palette.accentMid.copy(alpha = 0.75f), style = Stroke(width = XinghouTokens.GlyphStroke.toPx(), cap = StrokeCap.Round))
                    temps.forEachIndexed { i, v ->
                        drawCircle(palette.accentEnd.copy(alpha = 0.85f), radius = XinghouTokens.GlyphDotSmall.toPx(), center = Offset(xAt(i), yAt(v)))
                    }
                }
            }
            Row(
                modifier = Modifier.width(totalWidth),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                body.hourly.forEachIndexed { index, point: HourlyPoint ->
                    val isNow = point.timeLabel == "现在"
                    val hourText = TemperatureFormatter.formatHourly(point, unit)
                    val timeSp = autoFitSp(point.timeLabel, columnWidth, XinghouType.HourlyTime.value, 7f)
                    val hourSp = autoFitSp(hourText, columnWidth, hourlyTempSp, 7f)
                    Box(modifier = Modifier.width(columnWidth)) {
                    if (index != 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(XinghouTokens.Hairline)
                                .fillMaxHeight()
                                .background(palette.divider),
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(start = if (index == 0) XinghouTokens.Space0 else XinghouTokens.Space4),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(timeRowHeight),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = point.timeLabel,
                                color = if (isNow) XinghouTokens.TextPrimary else palette.textSecondary,
                                fontSize = timeSp.sp,
                                lineHeight = (timeSp * 1.25f).sp,
                                fontWeight = if (isNow) FontWeight.Medium else FontWeight.Normal,
                                style = TabularNumbers,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.height(bandHeight))
                        Text(
                            text = hourText,
                            color = XinghouTokens.TextPrimary,
                            fontSize = hourSp.sp,
                            lineHeight = (hourSp * 1.3f).sp,
                            fontWeight = FontWeight.Light,
                            style = TabularNumbers,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(XinghouTokens.Space6))
                        WeatherGlyph(kind = point.glyph, modifier = Modifier.size(XinghouTokens.Space22))
                    }
                    }
                }
            }
            }
            }
        }
    }
}

@Composable
private fun DetailGrid(body: CelestialBody, palette: HeroPalette) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(
        modifier = Modifier.padding(horizontal = XinghouTokens.PageHorizontalPadding),
    ) {
        val cardWidth = (maxWidth - XinghouTokens.CardSpacing) / 2
        val valueWidth = (cardWidth - XinghouTokens.CardInnerPadding * 2).coerceAtLeast(XinghouTokens.DetailValueMinWidth)
        val valueSp = remember(body.details, valueWidth, fontScale) {
            body.details.minOfOrNull {
                fitSp(it.value, valueWidth.value, XinghouType.DetailValue.value, 8f, fontScale)
            } ?: XinghouType.DetailValue.value
        }
        Column(verticalArrangement = Arrangement.spacedBy(XinghouTokens.CardSpacing)) {
            body.details.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(XinghouTokens.CardSpacing),
                ) {
                    rowItems.forEach { metric ->
                        DetailCard(
                            metric = metric,
                            body = body,
                            palette = palette,
                            valueSp = valueSp,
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
}

@Composable
private fun DetailCard(
    metric: DetailMetric,
    body: CelestialBody,
    palette: HeroPalette,
    valueSp: Float,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    val cardWidthDp = (LocalConfiguration.current.screenWidthDp.dp - XinghouTokens.PageHorizontalPadding * 2 - XinghouTokens.CardSpacing) / 2
    val innerWidthDp = (cardWidthDp - XinghouTokens.CardInnerPadding * 2).coerceAtLeast(XinghouTokens.DetailValueMinWidth)
    val titleSp = fitSp(metric.title, innerWidthDp.value - 20f, XinghouType.Compact.value, 8f, fontScale)
    val captionSp = fitSp(metric.caption, innerWidthDp.value, XinghouType.Secondary.value, 8f, fontScale)
    GlassCard(
        modifier = modifier.heightIn(min = XinghouTokens.DetailCardHeight),
        contentPadding = PaddingValues(XinghouTokens.CardInnerPadding),
        tint = palette.cardTint,
        stroke = palette.cardStroke,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.heightIn(min = XinghouTokens.DetailTitleRowHeight),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(XinghouTokens.Space6),
            ) {
                MetricGlyph(
                    kind = metricKindForTitle(metric.title),
                    modifier = Modifier.size(XinghouTokens.Space14),
                    color = palette.textSecondary,
                )
                Text(
                    metric.title,
                    color = palette.textSecondary,
                    fontSize = titleSp.sp,
                    lineHeight = (titleSp * 1.25f).sp,
                    maxLines = 2,
                )
            }
            Box(modifier = Modifier.heightIn(min = XinghouTokens.Space44), contentAlignment = Alignment.CenterStart) {
                Text(
                    metric.value,
                    color = XinghouTokens.TextPrimary,
                    fontSize = valueSp.sp,
                    lineHeight = (valueSp * 1.12f).sp,
                    fontWeight = FontWeight.Light,
                    style = TabularNumbers,
                    maxLines = 1,
                )
            }
            Box(modifier = Modifier.heightIn(min = XinghouTokens.Space36), contentAlignment = Alignment.TopStart) {
                Text(
                    metric.caption,
                    color = palette.textSecondary,
                    fontSize = captionSp.sp,
                    lineHeight = (captionSp * 1.25f).sp,
                    maxLines = 4,
                )
            }
            Spacer(Modifier.weight(1f))
            TempRangeBar(
                fraction = (metric.meterFraction ?: 0f).coerceIn(0.05f, 1f),
                modifier = Modifier.width(XinghouTokens.Space64),
                accentStart = Color(body.scene.accentStartColor),
                accentMid = Color(body.scene.accentMidColor),
                accentEnd = Color(body.scene.accentEndColor),
                height = XinghouTokens.Space4,
            )
        }
    }
}

@Composable
private fun LifeAdviceCard(
    body: CelestialBody,
    palette: HeroPalette,
    onAdviceClick: (LifeAdvice) -> Unit,
) {
    GlassCard(
        modifier = Modifier
            .padding(horizontal = XinghouTokens.PageHorizontalPadding)
            .fillMaxWidth(),
        contentPadding = PaddingValues(XinghouTokens.CardInnerPadding),
        tint = palette.cardTint,
        stroke = palette.cardStroke,
    ) {
        Text(
            "生活建议",
            color = palette.textSecondary,
            fontSize = XinghouType.SectionTitle,
            lineHeight = XinghouLineHeight.SectionTitle,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(XinghouTokens.Space12))
        Column(verticalArrangement = Arrangement.spacedBy(XinghouTokens.GridGap)) {
            body.advice.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(XinghouTokens.GridGap),
                ) {
                    rowItems.forEach { advice ->
                        AdviceTile(
                            advice = advice,
                            modifier = Modifier.weight(1f),
                            onClick = { onAdviceClick(advice) },
                        )
                    }
                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun AdviceTile(
    advice: LifeAdvice,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val labelSp = autoFitSp(advice.label, 66.dp, XinghouType.Compact.value, 7f)
    Column(
        modifier = modifier
            .heightIn(min = XinghouTokens.TileHeight)
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(RoundedCornerShape(XinghouTokens.TileCorner))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = "${advice.label}，点击查看建议" }
            .padding(horizontal = XinghouTokens.Space6, vertical = XinghouTokens.Space8),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AdviceGlyph(
            icon = advice.icon,
            modifier = Modifier.size(XinghouTokens.AdviceTileIconSize),
        )
        Spacer(Modifier.height(XinghouTokens.Space6))
        Text(
            text = advice.label,
            color = XinghouTokens.TextPrimary,
            fontSize = labelSp.sp,
            lineHeight = (labelSp * 1.25f).sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun FooterNote(onOpenSettings: () -> Unit) {
    Text(
        text = "数据说明",
        color = XinghouTokens.TextTertiary,
        fontSize = XinghouType.Footer,
        lineHeight = XinghouLineHeight.Secondary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSettings)
            .padding(top = XinghouTokens.Space2, bottom = XinghouTokens.Space8),
        textAlign = TextAlign.Center,
    )
}


@Composable
private fun rememberTiltParallax(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(enabled) {
        if (!enabled) { state.value = Offset.Zero; return@DisposableEffect onDispose { } }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) return@DisposableEffect onDispose { }
        var fx = 0f; var fy = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX: Float; val rawY: Float
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    val rm = FloatArray(9); SensorManager.getRotationMatrixFromVector(rm, event.values)
                    val o = FloatArray(3); SensorManager.getOrientation(rm, o)
                    rawX = o[2].coerceIn(-0.6f, 0.6f); rawY = o[1].coerceIn(-0.6f, 0.6f)
                } else {
                    rawX = (event.values[0] / 9.81f).coerceIn(-0.6f, 0.6f); rawY = (event.values[1] / 9.81f).coerceIn(-0.6f, 0.6f)
                }
                fx += (rawX - fx) * 0.12f; fy += (rawY - fy) * 0.12f
                state.value = Offset(fx, fy)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    return state
}
