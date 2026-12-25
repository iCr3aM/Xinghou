package com.xinghou.feature.weather

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xinghou.core.designsystem.component.FloatingDock
import com.xinghou.core.designsystem.component.PinnedBlurHeader
import com.xinghou.core.designsystem.component.SectionHeader
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.feature.weather.sheet.FifteenDaySheet
import com.xinghou.feature.weather.sheet.LifeAdviceSheet
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.designsystem.theme.tokens.xinghouColors
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.domain.theme.SceneThemeResolver
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.SceneThemeSpec
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherAlert
import com.xinghou.feature.weather.home.AlertDetailSheet
import com.xinghou.feature.weather.home.FooterNote
import com.xinghou.feature.weather.home.HomeHero
import com.xinghou.feature.weather.home.HourlySection
import com.xinghou.feature.weather.home.InstrumentGrid
import com.xinghou.feature.weather.home.LifeAdviceSection
import com.xinghou.feature.weather.home.ProcessCard
import com.xinghou.feature.weather.home.ThreeDaySection
import com.xinghou.feature.weather.home.WeatherAlertCard
import com.xinghou.feature.weather.home.processSummary
import com.xinghou.feature.weather.home.rememberTiltParallax
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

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
    val colors = LocalXinghouColors.current
    val unit = state.temperatureUnit
    val body = state.selectedBody
    val motionEnabled = LocalMotionEnabled.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var foreground by remember(lifecycleOwner) { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_START, lifecycleOwner) { foreground = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP, lifecycleOwner) { foreground = false }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
        if (body == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (state.isLoading) "正在准备天气…" else "暂无天气数据",
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.CardTitle,
                )
            }
            return@Box
        }

        var show15DaySheet by remember { mutableStateOf(false) }
        var selectedAdvice by remember { mutableStateOf<LifeAdvice?>(null) }
        var selectedAlert by remember { mutableStateOf<WeatherAlert?>(null) }
        val savedIds = state.savedBodyIds
        val paused = show15DaySheet || selectedAdvice != null || selectedAlert != null
        BackHandler(enabled = paused) {
            when {
                selectedAlert != null -> selectedAlert = null
                selectedAdvice != null -> selectedAdvice = null
                show15DaySheet -> show15DaySheet = false
            }
        }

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
            val scene = remember(targetBody) { SceneThemeResolver.resolve(targetBody) }
            val animatedAccent by androidx.compose.animation.animateColorAsState(
                targetValue = Color(scene.bodyAccentArgb),
                animationSpec = tween(280),
                label = "sceneAccent",
            )
            val pageColors = xinghouColors(animatedAccent)
            CompositionLocalProvider(LocalXinghouColors provides pageColors) {
                HomePageContent(
                    body = targetBody,
                    scene = scene,
                    unit = unit,
                    savedIds = savedIds,
                    paused = paused,
                    tiltEnabled = motionEnabled && foreground && !paused,
                    onOpenManage = onOpenManage,
                    onToggleUnit = onToggleUnit,
                    onSelectNext = onSelectNext,
                    onSelectPrevious = onSelectPrevious,
                    onOpen15Day = { show15DaySheet = true },
                    onOpenSettings = onOpenSettings,
                    onAdviceClick = { selectedAdvice = it },
                    onAlertClick = { selectedAlert = it },
                )
            }
        }

        val pageCount = savedIds.size.coerceAtLeast(1)
        val currentPage = state.selectedIndex.coerceIn(0, pageCount - 1)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(colors.canvas)
                .navigationBarsPadding()
                .height(LayoutTokens.dockOverlayHeight),
        )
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

        if (show15DaySheet) {
            FifteenDaySheet(body = body, unit = unit, onDismiss = { show15DaySheet = false })
        }
        selectedAdvice?.let { advice ->
            LifeAdviceSheet(
                body = body,
                advice = advice,
                unit = unit,
                onDismiss = { selectedAdvice = null },
                onOpenSettings = onOpenSettings,
            )
        }
        selectedAlert?.let { alert ->
            AlertDetailSheet(alert = alert, onDismiss = { selectedAlert = null })
        }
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
    scene: SceneThemeSpec,
    unit: TemperatureUnit,
    savedIds: List<String>,
    paused: Boolean,
    tiltEnabled: Boolean,
    onOpenManage: () -> Unit,
    onToggleUnit: () -> Unit,
    onSelectNext: () -> Unit,
    onSelectPrevious: () -> Unit,
    onOpen15Day: () -> Unit,
    onOpenSettings: () -> Unit,
    onAdviceClick: (LifeAdvice) -> Unit,
    onAlertClick: (WeatherAlert) -> Unit,
) {
    val colors = LocalXinghouColors.current
    val listState = rememberLazyListState()
    val hazeState = remember { HazeState() }
    val navigationBottomInset = with(LocalDensity.current) {
        WindowInsets.navigationBars.getBottom(this).toDp()
    }
    val listBottomPadding = LayoutTokens.dockOverlayHeight + LayoutTokens.listBottomInset + navigationBottomInset
    val headerThresholdPx = with(LocalDensity.current) { LayoutTokens.topBlurBarHeight.toPx() }.toInt()
    val showHeader by remember(headerThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > headerThresholdPx
        }
    }
    val config = LocalConfiguration.current
    val screenWidthDp = config.screenWidthDp.dp
    val screenHeightDp = config.screenHeightDp.dp
    val compact = config.screenWidthDp < 360
    val wide = config.screenWidthDp >= 600
    val landscape = config.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val heroFraction = when {
        wide || landscape -> LayoutTokens.heroHeightFractionLandscape
        compact -> LayoutTokens.heroHeightFractionCompact
        else -> LayoutTokens.heroHeightFraction
    }
    val statusBarInset = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val heroMinHeight = if (landscape) 176.dp + statusBarInset else 220.dp
    val heroHeight: Dp = (screenHeightDp * heroFraction)
        .coerceAtLeast(heroMinHeight)
        .coerceAtMost(560.dp)
    val pagePadding = when {
        wide -> LayoutTokens.pageHorizontalPaddingWide
        compact -> LayoutTokens.pageHorizontalPaddingCompact
        else -> LayoutTokens.pageHorizontalPadding
    }
    val contentWidthDp = minOf(screenWidthDp, LayoutTokens.contentMaxWidth) - pagePadding * 2
    val sectionModifier = Modifier
        .fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = LayoutTokens.contentMaxWidth)
        .padding(horizontal = pagePadding)
        .fillMaxWidth()
    val tilt = rememberTiltParallax(tiltEnabled)
    val nowMillis by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            value = System.currentTimeMillis()
        }
    }
    val firstAlert = body.alerts.firstOrNull { !it.persistent }
    val process = processSummary(body)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .haze(hazeState),
            contentPadding = PaddingValues(bottom = listBottomPadding),
            verticalArrangement = Arrangement.spacedBy(LayoutTokens.cardSpacing),
        ) {
            item(key = "hero") {
                HomeHero(
                    body = body,
                    scene = scene,
                    heroHeight = heroHeight,
                    contentWidthDp = contentWidthDp,
                    contentInset = pagePadding,
                    maxTempOverride = if (landscape) 64f else null,
                    unit = unit,
                    tilt = tilt,
                    paused = paused,
                    onTitleClick = onOpenManage,
                    onToggleUnit = onToggleUnit,
                    onSelectNext = onSelectNext,
                    onSelectPrevious = onSelectPrevious,
                )
            }
            firstAlert?.let { alert ->
                item(key = "alert") {
                    HomeSection(title = "提示", modifier = sectionModifier) {
                        WeatherAlertCard(
                            alert = alert,
                            nowMillis = nowMillis,
                            onClick = { onAlertClick(alert) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            item(key = "forecast") {
                HomeSection(
                    title = "预报",
                    modifier = sectionModifier,
                    action = { SectionAction(text = "15 日预报", onClick = onOpen15Day) },
                ) {
                    ThreeDaySection(
                        body = body,
                        unit = unit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "hourly") {
                HomeSection(title = "逐时", modifier = sectionModifier) {
                    HourlySection(
                        body = body,
                        unit = unit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            process?.let { summary ->
                item(key = "process") {
                    HomeSection(title = summary.title, modifier = sectionModifier) {
                        ProcessCard(
                            summary = summary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            item(key = "details") {
                HomeSection(title = "观测", modifier = sectionModifier) {
                    InstrumentGrid(
                        body = body,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "advice") {
                HomeSection(title = "建议", modifier = sectionModifier) {
                    LifeAdviceSection(
                        body = body,
                        onAdviceClick = onAdviceClick,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "footer") {
                FooterNote(
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentWidth(Alignment.CenterHorizontally)
                        .widthIn(max = LayoutTokens.contentMaxWidth)
                        .padding(horizontal = pagePadding),
                )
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
                onClick = onOpenManage,
            )
        }
    }
}

@Composable
private fun HomeSection(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = title, action = action)
        Spacer(Modifier.height(LayoutTokens.itemGap))
        content()
    }
}

@Composable
private fun SectionAction(text: String, onClick: () -> Unit) {
    val colors = LocalXinghouColors.current
    Box(
        modifier = Modifier
            .heightIn(min = LayoutTokens.touchTargetMin)
            .xinghouClickable(onClick = onClick, contentDescription = text),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Text(
            text = text,
            color = colors.accentFunctional,
            style = XinghouTypeScale.Button,
            maxLines = 1,
        )
    }
}
