package com.xinghou.feature.weather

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xinghou.core.designsystem.component.FloatingDock
import com.xinghou.core.designsystem.component.PinnedBlurHeader
import com.xinghou.feature.weather.sheet.FifteenDaySheet
import com.xinghou.feature.weather.sheet.LifeAdviceSheet
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.heroPalette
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
    scene: SceneThemeSpec,
    unit: TemperatureUnit,
    savedIds: List<String>,
    paused: Boolean,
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
    val fontScale = LocalDensity.current.fontScale
    val listBottomPadding = 80.dp * maxOf(fontScale, 1f) + 48.dp
    val headerThresholdPx = with(LocalDensity.current) { 72.dp.toPx() }.toInt()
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
    val heroFraction = when {
        wide || config.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ->
            LayoutTokens.heroHeightFractionLandscape
        compact -> LayoutTokens.heroHeightFractionCompact
        else -> LayoutTokens.heroHeightFraction
    }
    val heroHeight: Dp = (screenHeightDp * heroFraction).coerceAtLeast(220.dp).coerceAtMost(560.dp)
    val pagePadding = when {
        wide -> LayoutTokens.pageHorizontalPaddingWide
        compact -> LayoutTokens.pageHorizontalPaddingCompact
        else -> LayoutTokens.pageHorizontalPadding
    }
    val tilt = rememberTiltParallax(LocalMotionEnabled.current)
    val headerPalette = remember(body) { heroPalette(body) }
    val nowMillis = remember(body.alerts) { System.currentTimeMillis() }
    val firstAlert = body.alerts.firstOrNull()
    val hasProcess = processSummary(body) != null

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
                    palette = headerPalette,
                    heroHeight = heroHeight,
                    contentWidthDp = screenWidthDp - pagePadding * 2,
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
                    WeatherAlertCard(
                        alert = alert,
                        alertCount = body.alerts.size,
                        nowMillis = nowMillis,
                        onClick = { onAlertClick(alert) },
                        modifier = Modifier
                            .padding(horizontal = pagePadding)
                            .fillMaxWidth(),
                    )
                }
            }
            item(key = "forecast") {
                ThreeDaySection(
                    body = body,
                    unit = unit,
                    onOpen15Day = onOpen15Day,
                    modifier = Modifier
                        .padding(horizontal = pagePadding)
                        .fillMaxWidth(),
                )
            }
            item(key = "hourly") {
                HourlySection(
                    body = body,
                    unit = unit,
                    modifier = Modifier
                        .padding(horizontal = pagePadding)
                        .fillMaxWidth(),
                )
            }
            if (hasProcess) {
                item(key = "process") {
                    ProcessCard(
                        body = body,
                        modifier = Modifier
                            .padding(horizontal = pagePadding)
                            .fillMaxWidth(),
                    )
                }
            }
            item(key = "details") {
                InstrumentGrid(
                    body = body,
                    modifier = Modifier
                        .padding(horizontal = pagePadding)
                        .fillMaxWidth(),
                )
            }
            item(key = "advice") {
                LifeAdviceSection(
                    body = body,
                    onAdviceClick = onAdviceClick,
                    modifier = Modifier
                        .padding(horizontal = pagePadding)
                        .fillMaxWidth(),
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
                palette = headerPalette,
                onClick = onOpenManage,
            )
        }
    }
}
