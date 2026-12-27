package com.xinghou.feature.weather

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xinghou.core.designsystem.component.FloatingDock
import com.xinghou.core.designsystem.component.LocalGlyphMotionPaused
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.PinnedBlurHeader
import com.xinghou.core.designsystem.component.SectionHeader
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.feature.weather.sheet.EnvironmentSheet
import com.xinghou.feature.weather.sheet.FifteenDaySheet
import com.xinghou.feature.weather.sheet.LifeAdviceSheet
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.MotionAnimatedVisibility
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.heroHeightDp
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.designsystem.theme.tokens.xinghouColors
import com.xinghou.core.designsystem.theme.xinghouAnimateColorAsState
import com.xinghou.core.domain.alerts.HomeOverlay
import com.xinghou.core.domain.alerts.adviceForOverlay
import com.xinghou.core.domain.alerts.bodyForOverlay
import com.xinghou.core.domain.alerts.isVisible
import com.xinghou.core.domain.alerts.resolveAlertInitialIndex
import com.xinghou.core.domain.climate.processSummary
import com.xinghou.core.domain.destinations.PagerSyncDecision
import com.xinghou.core.domain.destinations.decidePagerSync
import com.xinghou.core.domain.destinations.nextPreviousSettledId
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.domain.theme.SceneThemeResolver
import com.xinghou.core.model.AccentColorPolicy
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.LifeAdvice
import com.xinghou.core.model.SceneThemeSpec
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.scene.HeroPalette
import com.xinghou.core.scene.heroPalette
import com.xinghou.feature.weather.home.AlertCarousel
import com.xinghou.feature.weather.home.AlertDetailSheet
import com.xinghou.feature.weather.home.FooterNote
import com.xinghou.feature.weather.home.HomeHero
import com.xinghou.feature.weather.home.HourlySection
import com.xinghou.feature.weather.home.InstrumentGrid
import com.xinghou.feature.weather.home.LifeAdviceSection
import com.xinghou.feature.weather.home.ProcessCard
import com.xinghou.feature.weather.home.ThreeDaySection
import com.xinghou.feature.weather.home.WeatherAlertCard
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.floor

internal data class HomeBackdropColors(val top: Color, val mid: Color, val bottom: Color)

/** 首页连续背景：按 Pager 跟手位置在两页气候色板之间插值，避免拖动中硬切与停稳后再补过渡。 */
internal fun homeBackdropAt(palettes: List<HeroPalette>, page: Int, fraction: Float): HomeBackdropColors? {
    if (palettes.isEmpty()) return null
    val last = palettes.lastIndex
    val continuous = (page.coerceIn(0, last) + fraction).coerceIn(0f, last.toFloat())
    val left = floor(continuous).toInt().coerceIn(0, last)
    val right = (left + 1).coerceAtMost(last)
    val f = (continuous - left).coerceIn(0f, 1f)
    val a = palettes[left]
    val b = palettes[right]
    return HomeBackdropColors(
        top = lerp(a.contentTop, b.contentTop, f),
        mid = lerp(a.contentMid, b.contentMid, f),
        bottom = lerp(a.contentBottom, b.contentBottom, f),
    )
}

private data class PagerSyncSnapshot(
    val ids: List<String>,
    val selectedId: String,
    val settledPage: Int,
    val scrolling: Boolean,
)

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
        onSelectBody = viewModel::selectPage,
        onToggleUnit = viewModel::toggleTemperatureUnit,
        modifier = modifier,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenManage: () -> Unit,
    onOpenAdd: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectNext: () -> Unit = {},
    onSelectBody: (String) -> Unit = {},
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

        val pages = remember(state.savedBodies, body) {
            if (state.savedBodies.any { it.id == body.id }) state.savedBodies else listOf(body)
        }
        val initialPage = remember(pages) { pages.indexOfFirst { it.id == body.id }.coerceAtLeast(0) }
        val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pages.size })
        // 首帧只组合当前页与相邻一页，空闲 700ms 后再预热其余目的地页，避免冷启动变慢又能让切换不再现算整页。
        var precomposeAhead by remember { mutableIntStateOf(1) }
        LaunchedEffect(pages.size) {
            precomposeAhead = 1
            if (pages.size > 1) {
                kotlinx.coroutines.delay(700)
                precomposeAhead = if (pages.size <= 4) pages.size - 1 else 2
            }
        }
        val pageAccents = remember(pages) { pages.map { SceneThemeResolver.resolve(it).bodyAccentArgb } }
        val pagePalettes = remember(pages) { pages.map { heroPalette(it) } }
        // 目标页一经确定即启动颜色过渡（拖过中点或松手 fling 时），不再等停稳后再补 300ms；背景按偏移连续插值。
        val targetAccentArgb = remember(pagerState.targetPage, pageAccents) {
            val index = pagerState.targetPage.coerceIn(0, (pageAccents.size - 1).coerceAtLeast(0))
            pageAccents.getOrElse(index) { AccentColorPolicy.resolve(null).accentArgb }
        }
        val animatedAccent by xinghouAnimateColorAsState(
            targetValue = Color(targetAccentArgb),
            animationSpec = MotionTokens.Transition.color,
            label = "sharedAccent",
        )
        val sharedColors = remember(animatedAccent) { xinghouColors(animatedAccent) }
        val selectedId by rememberUpdatedState(body.id)

        val pageIds = remember(pages) { pages.map { it.id } }
        // 分页同步：本地停稳页是唯一来源，先上报本地页并抑制旧 selectedId 拉回；仅外部选中才滚动。
        LaunchedEffect(pagerState, pageIds, motionEnabled) {
            var pendingLocalId: String? = null
            var localBaseSelectedId: String? = null
            var previousSettledId: String? = pageIds.getOrNull(pagerState.settledPage)
            snapshotFlow {
                PagerSyncSnapshot(
                    ids = pageIds,
                    selectedId = selectedId,
                    settledPage = pagerState.settledPage,
                    scrolling = pagerState.isScrollInProgress,
                )
            }
                .distinctUntilChanged()
                .collect { snap ->
                    val settledId = snap.ids.getOrNull(snap.settledPage)
                    when (val decision = decidePagerSync(
                        ids = snap.ids,
                        selectedId = snap.selectedId,
                        settledPage = snap.settledPage,
                        isScrollInProgress = snap.scrolling,
                        pendingLocalId = pendingLocalId,
                        localBaseSelectedId = localBaseSelectedId,
                        previousSettledId = previousSettledId,
                    )) {
                        is PagerSyncDecision.ReportLocal -> {
                            pendingLocalId = decision.pageId
                            localBaseSelectedId = snap.selectedId
                            previousSettledId = decision.pageId
                            onSelectBody(decision.pageId)
                        }
                        PagerSyncDecision.ClearPending -> {
                            pendingLocalId = null
                            localBaseSelectedId = null
                            previousSettledId = settledId
                        }
                        is PagerSyncDecision.ScrollTo -> {
                            pendingLocalId = null
                            localBaseSelectedId = null
                            previousSettledId = settledId
                            if (motionEnabled) pagerState.animateScrollToPage(decision.pageIndex) else pagerState.scrollToPage(decision.pageIndex)
                        }
                        PagerSyncDecision.None -> {
                            previousSettledId = nextPreviousSettledId(previousSettledId, settledId, snap.scrolling)
                        }
                    }
                }
        }

        var overlay by remember { mutableStateOf<HomeOverlay>(HomeOverlay.None) }
        val paused = overlay.isVisible

        CompositionLocalProvider(LocalXinghouColors provides sharedColors) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawBehind {
                            val backdrop = homeBackdropAt(
                                palettes = pagePalettes,
                                page = pagerState.currentPage,
                                fraction = pagerState.currentPageOffsetFraction,
                            ) ?: return@drawBehind
                            drawRect(Brush.verticalGradient(listOf(backdrop.top, backdrop.mid, backdrop.bottom)))
                        },
                )
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    // 预组合页数由空闲预热逐步放开：相邻目的地提前组合完成，切换时不再现算整页导致掉帧。
                    beyondViewportPageCount = precomposeAhead,
                    pageSpacing = 0.dp,
                    userScrollEnabled = pages.size > 1,
                    key = { pages[it].id },
                ) { pageIndex ->
                    val pageBody = pages[pageIndex]
                    val scene = remember(pageBody) { SceneThemeResolver.resolve(pageBody) }
                    val pagerScrolling = pagerState.isScrollInProgress
                    val pagePaused = paused || pagerState.currentPage != pageIndex || pagerScrolling
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val offset = ((pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction)
                                    .coerceIn(-1f, 1f)
                                val distance = kotlin.math.abs(offset)
                                val scale = 1f - 0.04f * distance
                                scaleX = scale
                                scaleY = scale
                            },
                    ) {
                        HomePageContent(
                            body = pageBody,
                            scene = scene,
                            unit = unit,
                            paused = pagePaused,
                            pagerScrolling = pagerScrolling,
                            onOpenManage = onOpenManage,
                            onToggleUnit = onToggleUnit,
                            onOpen15Day = { overlay = HomeOverlay.FifteenDay(pageBody.id) },
                            onOpenEnvironment = { overlay = HomeOverlay.Environment(pageBody.id) },
                            onOpenSettings = onOpenSettings,
                            onAdviceClick = { overlay = HomeOverlay.LifeAdvice(it, pageBody.id) },
                            onOpenAlerts = { initialId -> overlay = HomeOverlay.Alerts(initialId, pageBody.id) },
                        )
                    }
                }

                val pageCount = pages.size
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .drawBehind {
                            val backdrop = homeBackdropAt(
                                palettes = pagePalettes,
                                page = pagerState.currentPage,
                                fraction = pagerState.currentPageOffsetFraction,
                            )
                            val bottomColor = backdrop?.bottom ?: heroPalette(body).contentBottom
                            drawRect(Brush.verticalGradient(listOf(bottomColor, colors.canvas)))
                        }
                        .navigationBarsPadding()
                        .height(LayoutTokens.dockOverlayHeight)
                        .testTag("dock_bounds_anchor"),
                )
                FloatingDock(
                    pageCount = pageCount,
                    currentPage = { pagerState.currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) },
                    onManageClick = onOpenManage,
                    onAddClick = onOpenAdd,
                    onNextClick = onSelectNext,
                    pageOffsetFraction = { if (pageCount > 1) pagerState.currentPageOffsetFraction else 0f },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding(),
                )

                when (val current = overlay) {
                    HomeOverlay.None -> Unit
                    is HomeOverlay.FifteenDay -> FifteenDaySheet(
                        body = bodyForOverlay(pages, current, body),
                        unit = unit,
                        onDismiss = { overlay = HomeOverlay.None },
                    )
                    is HomeOverlay.Environment -> EnvironmentSheet(
                        body = bodyForOverlay(pages, current, body),
                        unit = unit,
                        onDismiss = { overlay = HomeOverlay.None },
                    )
                    is HomeOverlay.LifeAdvice -> {
                        val adviceBody = bodyForOverlay(pages, current, body)
                        LifeAdviceSheet(
                            body = adviceBody,
                            advice = adviceForOverlay(adviceBody, current),
                            unit = unit,
                            onDismiss = { overlay = HomeOverlay.None },
                        )
                    }
                    is HomeOverlay.Alerts -> {
                        val alertsBody = bodyForOverlay(pages, current, body)
                        val allAlerts = alertsBody.alerts
                        val initialIndex = resolveAlertInitialIndex(allAlerts, current.initialAlertId)
                        val sheetNowMillis = remember(current) { System.currentTimeMillis() }
                        AlertDetailSheet(
                            alerts = allAlerts,
                            initialIndex = initialIndex,
                            nowMillis = sheetNowMillis,
                            onDismiss = { overlay = HomeOverlay.None },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomePageContent(
    body: CelestialBody,
    scene: SceneThemeSpec,
    unit: TemperatureUnit,
    paused: Boolean,
    pagerScrolling: Boolean,
    onOpenManage: () -> Unit,
    onToggleUnit: () -> Unit,
    onOpen15Day: () -> Unit,
    onOpenEnvironment: () -> Unit,
    onOpenSettings: () -> Unit,
    onAdviceClick: (LifeAdvice) -> Unit,
    onOpenAlerts: (String?) -> Unit,
) {
    val colors = LocalXinghouColors.current
    val listState = rememberSaveable(body.id, saver = LazyListState.Saver) { LazyListState() }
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
    val statusBarInset = with(LocalDensity.current) { WindowInsets.statusBars.getTop(this).toDp() }
    val textScale = with(LocalDensity.current) {
        AdaptiveTextTokens.RowLabel.base.lineHeight.toDp()
    }.value / AdaptiveTextTokens.RowLabel.base.lineHeight.value
    val heroHeight: Dp = heroHeightDp(
        screenHeightDp = screenHeightDp.value,
        compact = compact,
        wide = wide,
        landscape = landscape,
        textScale = textScale,
        statusBarInsetDp = statusBarInset.value,
    )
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
    val nowMillis by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            value = System.currentTimeMillis()
        }
    }
    val activeAlerts = remember(body.alerts) { body.alerts.filterNot { it.persistent } }
    val persistentAlerts = remember(body.alerts) { body.alerts.filter { it.persistent } }
    val process = processSummary(body)

    CompositionLocalProvider(
        LocalGlyphMotionPaused provides (paused || pagerScrolling || listState.isScrollInProgress),
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_list")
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
                    paused = paused,
                    heroSemanticsHidden = showHeader,
                    onTitleClick = onOpenManage,
                    onToggleUnit = onToggleUnit,
                )
            }
            if (activeAlerts.isNotEmpty() || persistentAlerts.isNotEmpty()) {
                item(key = "alert") {
                    HomeSection(title = "预警提示", modifier = sectionModifier) {
                        if (activeAlerts.isNotEmpty()) {
                            AlertCarousel(
                                alerts = activeAlerts,
                                nowMillis = nowMillis,
                                onAlertClick = { index -> onOpenAlerts(activeAlerts.getOrNull(index)?.id) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            WeatherAlertCard(
                                alert = persistentAlerts.first(),
                                nowMillis = nowMillis,
                                onClick = { onOpenAlerts(null) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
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
                        unit = unit,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = LayoutTokens.touchTargetMin)
                            .xinghouClickable(
                                onClick = onOpenEnvironment,
                                pressedScale = 0.98f,
                                contentDescription = "环境折算",
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        XinghouText(
                            text = "环境折算",
                            role = AdaptiveTextTokens.RowLabel,
                            color = colors.accentFunctional,
                            modifier = Modifier.weight(1f),
                        )
                        ObservatoryGlyph(
                            icon = ObservatoryIcon.CHEVRON_DOWN,
                            modifier = Modifier.size(18.dp),
                            color = colors.inkSecondary,
                        )
                    }
                }
            }
            item(key = "advice") {
                HomeSection(title = "生活建议", modifier = sectionModifier) {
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

        MotionAnimatedVisibility(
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
