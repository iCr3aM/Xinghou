package com.xinghou.feature.weather

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xinghou.core.designsystem.component.FloatingDock
import com.xinghou.core.designsystem.component.LocalGlyphMotionPaused
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.LocalSceneHeroTransition
import com.xinghou.core.designsystem.component.PinnedBlurHeader
import com.xinghou.core.designsystem.component.SceneHeroDirection
import com.xinghou.core.designsystem.component.SceneHeroTransitionState
import com.xinghou.core.designsystem.component.SectionHeader
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.feature.weather.sheet.EnvironmentSheet
import com.xinghou.feature.weather.sheet.FifteenDaySheet
import com.xinghou.feature.weather.sheet.LifeAdviceSheet
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.MotionAnimatedVisibility
import com.xinghou.core.designsystem.theme.xinghouAnimateColorAsState
import com.xinghou.core.designsystem.theme.xinghouAnimateFloatAsState
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.heroHeightDp
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.designsystem.theme.tokens.xinghouColors
import com.xinghou.core.domain.alerts.HomeOverlay
import com.xinghou.core.domain.alerts.adviceForOverlay
import com.xinghou.core.domain.alerts.bodyForOverlay
import com.xinghou.core.domain.alerts.isVisible
import com.xinghou.core.domain.alerts.resolveAlertInitialIndex
import com.xinghou.core.domain.climate.processSummary
import com.xinghou.core.domain.destinations.PagerSyncDecision
import com.xinghou.core.domain.destinations.allowAnimatedExternalScroll
import com.xinghou.core.domain.destinations.decidePagerSync
import com.xinghou.core.domain.destinations.isPagerCovered
import com.xinghou.core.domain.destinations.nextPreviousSettledId
import com.xinghou.core.domain.destinations.shouldSnapOffset
import com.xinghou.core.domain.destinations.swipeFrame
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
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.FramePlanner
import com.xinghou.core.weatherscene.LocalWeatherSceneSnapshots
import com.xinghou.core.weatherscene.SceneFrame
import com.xinghou.core.weatherscene.ScenePage
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.WeatherSceneAdapter
import com.xinghou.core.weatherscene.WeatherSceneHost
import com.xinghou.core.weatherscene.WeatherSceneRuntime
import com.xinghou.core.weatherscene.WeatherSceneSessionHolder
import com.xinghou.core.weatherscene.deterministicSceneTime
import com.xinghou.core.weatherscene.rememberWeatherSceneSession
import com.xinghou.core.weatherscene.sceneSnapshotSize
import com.xinghou.feature.weather.home.AlertCarousel
import com.xinghou.feature.weather.home.AlertDetailSheet
import com.xinghou.feature.weather.home.ClimateForegroundOverlay
import com.xinghou.feature.weather.home.FooterNote
import com.xinghou.feature.weather.home.HomeHero
import com.xinghou.feature.weather.home.HourlySection
import com.xinghou.feature.weather.home.LiveCloudVeil
import com.xinghou.feature.weather.home.PageSwipeBackdrop
import com.xinghou.feature.weather.home.InstrumentGrid
import com.xinghou.feature.weather.home.LifeAdviceSection
import com.xinghou.feature.weather.home.ProcessCard
import com.xinghou.feature.weather.home.SwipeAtmosphereLayer
import com.xinghou.feature.weather.home.ThreeDaySection
import com.xinghou.feature.weather.home.WeatherAlertCard
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.floor

// 只由页距决定，回拖时完全可逆。读数先隐，标题与状态在翻过半页时交接。
internal fun heroInk(distance: Float, temperature: Boolean): Float {
    val start = if (temperature) 0.05f else 0.27f
    val end = if (temperature) 0.46f else 0.50f
    val t = ((kotlin.math.abs(distance) - start) / (end - start)).coerceIn(0f, 1f)
    return 1f - t * t * (3f - 2f * t)
}

internal data class HomeBackdropColors(val top: Color, val mid: Color, val bottom: Color)

/** 首页滚动到场景宿主的轻量桥：只传各页偏移，不触发列表重组。 */
internal class SceneScrollBridge {
    val fraction = mutableFloatStateOf(0f)
}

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
    sceneHolder: WeatherSceneSessionHolder? = null,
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
        sceneHolder = sceneHolder,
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
    sceneHolder: WeatherSceneSessionHolder? = null,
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
        val pageAccents = remember(pages) { pages.map { SceneThemeResolver.resolve(it).bodyAccentArgb } }
        val pagePalettes = remember(pages) { pages.map { heroPalette(it) } }
        val context = LocalContext.current
        val tier = remember(context) { WeatherSceneRuntime.tierFor(context) }
        val planCache = remember { mutableMapOf<String, FramePlan>() }
        val pagePlans = remember(pages, tier) {
            if (planCache.size > 128) planCache.clear()
            pages.map { pageBody ->
                val key = "${pageBody.id}|${pageBody.hashCode()}|${tier.label}"
                planCache.getOrPut(key) {
                    FramePlanner.plan(
                        WeatherSceneAdapter.from(pageBody, heroPalette(pageBody), SceneThemeResolver.resolve(pageBody)),
                        tier,
                        pageBody.id,
                    )
                }
            }
        }
        val density = LocalDensity.current
        val config = LocalConfiguration.current
        val screenWidthDp = config.screenWidthDp.dp
        val screenHeightDp = config.screenHeightDp.dp
        val compact = config.screenWidthDp < 360
        val wide = config.screenWidthDp >= 600
        val landscape = config.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val pagePadding = when {
            wide -> LayoutTokens.pageHorizontalPaddingWide
            compact -> LayoutTokens.pageHorizontalPaddingCompact
            else -> LayoutTokens.pageHorizontalPadding
        }
        val contentWidthDp = minOf(screenWidthDp, LayoutTokens.contentMaxWidth) - pagePadding * 2
        val statusBarInset = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
        val textScale = with(density) {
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
        val heroFraction = (heroHeight.value / screenHeightDp.value.coerceAtLeast(1f)).coerceIn(0.05f, 1f)
        val activePageIndex = pagerState.settledPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        val activePlan = pagePlans.getOrElse(activePageIndex) { pagePlans.first() }
        val (sceneSession, sceneStatus) = rememberWeatherSceneSession(
            initialPlan = pagePlans.getOrElse(initialPage) { pagePlans.first() },
            tier = tier,
            holder = sceneHolder,
        )
        val heroTransition = LocalSceneHeroTransition.current
        val snapshots = LocalWeatherSceneSnapshots.current
        LaunchedEffect(sceneSession, snapshots) {
            snapshots?.updateSession(sceneSession)
        }
        LaunchedEffect(heroTransition, heroFraction) {
            heroTransition?.updateHeroFraction(heroFraction)
        }
        var heroBounds by remember { mutableStateOf(Rect.Zero) }
        val openManageWithTransition: () -> Unit = {
            snapshots?.freezeCardTimes(pagePlans)
            if (motionEnabled && heroBounds.width > 0f && heroBounds.height > 0f) {
                heroTransition?.playCollapse(heroBounds, activePlan)
            }
            onOpenManage()
        }
        val lifecycleOwner = LocalLifecycleOwner.current
        var sceneForeground by remember(lifecycleOwner) { mutableStateOf(true) }
        LifecycleEventEffect(Lifecycle.Event.ON_START, lifecycleOwner) { sceneForeground = true }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP, lifecycleOwner) { sceneForeground = false }
        // 主题强调色随停稳页连续过渡：目标色仅在停稳时离散变化，经 MotionTokens.Transition.color
        // 插值消除停稳瞬间强调色跳变；颜色动画的重组作用域隔离在 SceneAccentTheme 内，
        // 拖动期零重组（对齐 398f8db 的静态派发性能口径）。
        val accentIndex = activePageIndex.coerceIn(0, (pageAccents.size - 1).coerceAtLeast(0))
        val targetAccent = Color(pageAccents.getOrElse(accentIndex) { AccentColorPolicy.resolve(null).accentArgb })
        val selectedId by rememberUpdatedState(body.id)

        val pageIds = remember(pages) { pages.map { it.id } }
        val scrollBridges = remember(pageIds) { pageIds.map { SceneScrollBridge() } }
        val useSnapshots = tier.usesGl && !tier.liveSwipe && !sceneStatus.failed
        // 在 snapshotFlow / draw 中求值，不让手势逐帧重组首页。左右页和各自纵向视口一起提交。
        val viewportState = remember(pagePlans, scrollBridges, pagerState, heroFraction) {
            derivedStateOf {
                fun page(index: Int) = ScenePage(pagePlans[index], scrollBridges[index].fraction.floatValue)
                val swipe = swipeFrame(pagerState.currentPage, pagerState.currentPageOffsetFraction, pagePlans.size)
                SceneFrame.between(page(swipe.leftPage), page(swipe.rightPage), swipe.spatialT, heroFraction)
            }
        }
        val viewport = { viewportState.value }
        val livePageIds by rememberUpdatedState(pageIds)
        val livePages by rememberUpdatedState(pages)
        // key 用 ids 拼接签名：天气每 60s 刷新会产生新 pages 实例，按列表实例做 key 会周期性重启
        // 收集器并重置 pending 状态，写回窗口内可能触发"拉回旧页"跳变；签名稳定则不重启。
        val pageIdsSignature = pages.joinToString(separator = "\u0000") { it.id }
        // 分页同步：本地停稳页是唯一来源，先上报本地页并抑制旧 selectedId 拉回；仅外部选中才滚动。
        LaunchedEffect(pagerState, pageIdsSignature, motionEnabled) {
            var pendingLocalId: String? = null
            var localBaseSelectedId: String? = null
            var previousSettledId: String? = livePageIds.getOrNull(pagerState.settledPage)
            snapshotFlow {
                PagerSyncSnapshot(
                    ids = livePageIds,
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
                            val targetId = snap.ids.getOrNull(decision.pageIndex).orEmpty()
                            val instant = heroTransition?.consumeInstantPagerSelect(targetId) == true ||
                                !allowAnimatedExternalScroll(heroTransition?.active != null, pagerState.isScrollInProgress)
                            if (instant || !motionEnabled) {
                                pagerState.scrollToPage(decision.pageIndex)
                            } else {
                                pagerState.animateScrollToPage(decision.pageIndex)
                            }
                        }
                        PagerSyncDecision.None -> {
                            previousSettledId = nextPreviousSettledId(previousSettledId, settledId, snap.scrolling)
                        }
                    }
                }
        }

        var overlay by remember { mutableStateOf<HomeOverlay>(HomeOverlay.None) }
        val paused = overlay.isVisible
        val pageSnapshots = remember { mutableStateMapOf<String, ImageBitmap>() }
        val swipeCover = remember { Animatable(0f) }

        // 停稳残留偏移瞬时归零：禁止未滑动时页面停在几像素偏移上（图 1/2 位移 BUG）。
        LaunchedEffect(pagerState) {
            snapshotFlow {
                pagerState.currentPageOffsetFraction to pagerState.isScrollInProgress
            }.distinctUntilChanged().collect { (offset, _) ->
                // 执行时实时重读 isScrollInProgress：emission 捕获与处理之间用户可能已重新按下，
                // 撕裂窗口内不得打断正在进行的 settle 动画。
                if (shouldSnapOffset(offset, pagerState.isScrollInProgress)) {
                    pagerState.scrollToPage(pagerState.currentPage)
                }
            }
        }
        // 暂停只有一个写入者。实时路径不因按下、松手或翻过半页而停帧。
        // 低档位才启用定格帧，覆盖层的延迟退场不能解除开卡/后台暂停。
        LaunchedEffect(sceneSession, paused, sceneForeground, useSnapshots, pagerState) {
            snapshotFlow {
                val covered = useSnapshots && isPagerCovered(
                    pagerState.currentPageOffsetFraction, pagerState.isScrollInProgress,
                )
                paused || !sceneForeground || covered
            }.collect { sceneSession?.setPaused(it) }
        }
        LaunchedEffect(pagerState, useSnapshots) {
            if (!useSnapshots) {
                swipeCover.snapTo(0f)
                return@LaunchedEffect
            }
            snapshotFlow {
                isPagerCovered(pagerState.currentPageOffsetFraction, pagerState.isScrollInProgress)
            }.collectLatest { covered ->
                if (covered) {
                    swipeCover.animateTo(1f, tween(90, easing = MotionTokens.EasingEffects))
                } else {
                    kotlinx.coroutines.delay(60)
                    swipeCover.animateTo(0f, tween(140, easing = MotionTokens.EasingEffects))
                }
            }
        }
        // 低档位预取相邻定格帧；实时横滑不做周期性 FBO 读回，管理转场按需请求。
        val livePagePlans by rememberUpdatedState(pagePlans)
        LaunchedEffect(
            sceneSession,
            snapshots,
            pageIdsSignature,
            activePageIndex,
            sceneStatus.ready,
            useSnapshots,
            heroFraction,
            config.screenWidthDp,
            config.screenHeightDp,
        ) {
            if (!useSnapshots || sceneSession == null || snapshots == null || !sceneStatus.ready) return@LaunchedEffect
            while (true) {
                kotlinx.coroutines.delay(180)
                val currentPages = livePages
                val currentPlans = livePagePlans
                val targets = listOf(activePageIndex - 1, activePageIndex, activePageIndex + 1)
                    .filter { it in currentPages.indices }
                    .distinct()
                // 只保留当前与相邻页的定格帧引用，避免随访问页数累积额外位图内存。
                val keepIds = targets.map { currentPages[it].id }.toSet()
                pageSnapshots.keys.retainAll(keepIds)
                for (index in targets) {
                    val page = currentPages[index]
                    val plan = currentPlans.getOrNull(index) ?: continue
                    val (snapshotWidth, snapshotHeight) =
                        sceneSnapshotSize(config.screenWidthDp, config.screenHeightDp, plan.tier)
                    val cached = snapshots.peek(plan, snapshotWidth, snapshotHeight, heroFraction)
                    // 缓存命中/未命中分支都会回填当前可见页映射
                    if (cached != null) {
                        pageSnapshots[page.id] = cached
                    } else {
                        fun requestSnapshot(retry: Boolean) {
                            snapshots.request(plan, snapshotWidth, snapshotHeight, heroFraction) { image ->
                                // 迟到回调仅写回仍在当前目的地列表中的页，避免旧页/旧计划覆盖或残留位图。
                                if (image != null) {
                                    if (livePages.any { it.id == page.id }) {
                                        pageSnapshots[page.id] = image
                                    }
                                } else if (!retry) {
                                    // 定格帧渲染失败（surface 未就绪/GPU 争用）单次立即重试，
                                    // 旧实现失败后要等下次 key 变化（最长 60s）才补，首滑会露出无内容渐变桥。
                                    requestSnapshot(retry = true)
                                }
                            }
                        }
                        requestSnapshot(retry = false)
                    }
                }
                kotlinx.coroutines.delay(20_000L)
            }
        }

        SceneAccentTheme(targetAccent = targetAccent) {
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
                WeatherSceneHost(
                    session = sceneSession,
                    status = sceneStatus,
                    handoffAlpha = xinghouAnimateFloatAsState(
                        if (sceneStatus.surfaceReady) 0f else 1f,
                        if (sceneStatus.surfaceReady) MotionTokens.Transition.firstFrame else androidx.compose.animation.core.snap(),
                        "sceneHandoff",
                    ),
                    frame = if (useSnapshots) {
                        { SceneFrame.single(ScenePage(activePlan, scrollBridges[activePageIndex].fraction.floatValue), heroFraction) }
                    } else viewport,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        // 卡片尚在原位时，背景只保留色板，避免同时看到两套天空。
                        val state = heroTransition
                        alpha = if (state?.active?.direction == SceneHeroDirection.EXPAND_TO_HERO) {
                            ((state.progress - 0.34f) / 0.5f).coerceIn(0f, 1f)
                        } else 1f
                    },
                )
                if (useSnapshots) {
                    PageSwipeBackdrop(
                        pagerState = pagerState,
                        pages = pages,
                        pagePlans = pagePlans,
                        snapshots = pageSnapshots,
                        coverAlpha = { swipeCover.value },
                        heroFraction = heroFraction,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // 顶部文字保护渐变属于窗口而非 Pager 子页，否则左右色板在页边界形成竖缝。
                Box(Modifier.fillMaxWidth().height(heroHeight).drawBehind {
                    val frame = viewport()
                    val left = frame.left
                    val right = frame.right ?: left
                    val top = lerp(Color(left.plan.contentTopArgb), Color(right.plan.contentTopArgb), frame.rightWeight)
                    val scroll = left.scrollFraction + (right.scrollFraction - left.scrollFraction) * frame.rightWeight
                    if (scroll < 0.28f) {
                        drawRect(Brush.verticalGradient(
                            colors = listOf(top.copy(alpha = 0.86f), Color.Transparent),
                            startY = -scroll * size.height,
                            endY = (0.28f - scroll) * size.height,
                        ))
                    }
                })
                // LazyColumn 会裁剪越界的子项，不能用反向位移抵消横移。拖动时只在窗口画最近一页，
                // 保留列表里的布局、点击和语义。窗口副本没有指针处理器，不拦截下一次滑动。
                val pinnedPage by remember(pagerState, motionEnabled, scrollBridges) {
                    derivedStateOf {
                        // 任一侧已纵滚时让标题随对应列表一起走，避免覆盖另一页的吸顶栏或正文。
                        if (!motionEnabled || !pagerState.isScrollInProgress) return@derivedStateOf null
                        val swipe = swipeFrame(pagerState.currentPage, pagerState.currentPageOffsetFraction, scrollBridges.size)
                        if (scrollBridges[swipe.leftPage].fraction.floatValue == 0f &&
                            scrollBridges[swipe.rightPage].fraction.floatValue == 0f
                        ) pagerState.currentPage else null
                    }
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    // 只预组合相邻 1 页，提前获得目标页的纵向视口。
                    beyondViewportPageCount = 1,
                    pageSpacing = 0.dp,
                    userScrollEnabled = pages.size > 1,
                    key = { pages[it].id },
                ) { pageIndex ->
                    val pageBody = pages[pageIndex]
                    val scene = remember(pageBody) { SceneThemeResolver.resolve(pageBody) }
                    val pagePaused = paused || pageIndex != activePageIndex
                    Box(modifier = Modifier.fillMaxSize()) {
                        HomePageContent(
                            body = pageBody,
                            scene = scene,
                            unit = unit,
                            heroHeight = heroHeight,
                            statusBarInsetDp = statusBarInset,
                            pagePadding = pagePadding,
                            contentWidthDp = contentWidthDp,
                            landscape = landscape,
                            pinned = pinnedPage != null,
                            pagePlan = pagePlans.getOrElse(pageIndex) { activePlan },
                            scrollBridge = scrollBridges[pageIndex],
                            heroTransition = heroTransition,
                            isActiveHero = pageIndex == activePageIndex,
                            onHeroBoundsChanged = { bounds -> heroBounds = bounds },
                            paused = pagePaused,
                            isScrolling = { pagerState.isScrollInProgress },
                            coverAlpha = { swipeCover.value },
                            onOpenManage = openManageWithTransition,
                            onToggleUnit = onToggleUnit,
                            onOpen15Day = { overlay = HomeOverlay.FifteenDay(pageBody.id) },
                            onOpenEnvironment = { overlay = HomeOverlay.Environment(pageBody.id) },
                            onOpenSettings = onOpenSettings,
                            onAdviceClick = { overlay = HomeOverlay.LifeAdvice(it, pageBody.id) },
                            onOpenAlerts = { initialId -> overlay = HomeOverlay.Alerts(initialId, pageBody.id) },
                        )
                    }
                }

                pinnedPage?.takeIf { it in pages.indices }?.let { index ->
                    val page = pages[index]
                    androidx.compose.runtime.key(page.id) {
                        HomeHero(
                            body = page,
                            scene = remember(page) { SceneThemeResolver.resolve(page) },
                            heroHeight = heroHeight,
                            contentWidthDp = contentWidthDp,
                            contentInset = pagePadding,
                            maxTempOverride = if (landscape) 64f else null,
                            unit = unit,
                            paused = true,
                            heroSemanticsHidden = true,
                            onTitleClick = {},
                            onToggleUnit = {},
                            swipeDistance = { pagerState.currentPage - index + pagerState.currentPageOffsetFraction },
                            modifier = Modifier.fillMaxWidth().height(heroHeight),
                        )
                    }
                }

                if (tier.liveSwipe && sceneSession != null && sceneStatus.surfaceReady) {
                    LiveCloudVeil(
                        viewport = viewport,
                        session = sceneSession,
                        paused = paused || !sceneForeground,
                        modifier = Modifier.fillMaxWidth().height(heroHeight),
                    )
                } else if (useSnapshots) {
                    SwipeAtmosphereLayer(
                        pagerState = pagerState,
                        pages = pages,
                        pagePlans = pagePlans,
                        coverAlpha = { swipeCover.value },
                        initialPhaseSeconds = deterministicSceneTime(activePlan.bodyId, System.currentTimeMillis()),
                        modifier = Modifier.fillMaxSize(),
                    )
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
                            val canvas = colors.canvas
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0f to bottomColor.copy(alpha = 0f),
                                        0.26f to bottomColor.copy(alpha = 0.30f),
                                        0.62f to canvas.copy(alpha = 0.78f),
                                        1f to canvas,
                                    ),
                                    startY = 0f,
                                    endY = size.height,
                                ),
                                size = size,
                            )
                        }
                        .navigationBarsPadding()
                        .height(LayoutTokens.dockOverlayHeight + LayoutTokens.dockScrimExtra)
                        .testTag("dock_bounds_anchor"),
                )
                FloatingDock(
                    pageCount = pageCount,
                    currentPage = { pagerState.currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) },
                    onManageClick = openManageWithTransition,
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
    heroHeight: Dp,
    statusBarInsetDp: Dp,
    pagePadding: Dp,
    contentWidthDp: Dp,
    landscape: Boolean,
    pinned: Boolean,
    pagePlan: FramePlan,
    scrollBridge: SceneScrollBridge,
    heroTransition: SceneHeroTransitionState?,
    isActiveHero: Boolean,
    onHeroBoundsChanged: (Rect) -> Unit,
    paused: Boolean,
    isScrolling: () -> Boolean,
    coverAlpha: () -> Float,
    onOpenManage: () -> Unit,
    onToggleUnit: () -> Unit,
    onOpen15Day: () -> Unit,
    onOpenEnvironment: () -> Unit,
    onOpenSettings: () -> Unit,
    onAdviceClick: (LifeAdvice) -> Unit,
    onOpenAlerts: (String?) -> Unit,
) {
    val colors = LocalXinghouColors.current
    val density = LocalDensity.current
    val listState = rememberSaveable(body.id, saver = LazyListState.Saver) { LazyListState() }
    val navigationBottomInset = with(density) {
        WindowInsets.navigationBars.getBottom(this).toDp()
    }
    val listBottomPadding = LayoutTokens.dockOverlayHeight + LayoutTokens.listBottomInset + navigationBottomInset
    // 阈值 = 状态栏 + 吸顶栏内容高度：与吸顶栏真实遮挡高度（statusBarsPadding + 56dp）几何一致，
    // 消除吸顶栏提前约一个状态栏高度出现、遮住尚未滚到位的场景顶部。
    val headerThresholdPx = with(density) { (LayoutTokens.topBlurBarHeight + statusBarInsetDp).toPx() }.toInt()
    val showHeader by remember(headerThresholdPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > headerThresholdPx
        }
    }
    // 首页正文在场景基本铺开后按 layer 阶段淡入，不触发整页重组（对齐小米 _contentOpacity 时序）。
    val contentReveal: () -> Float = {
        val state = heroTransition
        val active = state?.active
        if (isActiveHero && state != null && active != null &&
            active.direction == SceneHeroDirection.EXPAND_TO_HERO
        ) {
            ((state.progress - 0.42f) / 0.58f).coerceIn(0f, 1f)
        } else 1f
    }
    // 仅过渡激活时挂离屏 layer（整次过渡只触发起止两次重组），日常滚动不为每个 section 保留离屏缓冲。
    val revealLayerActive = isActiveHero &&
        heroTransition?.active?.direction == SceneHeroDirection.EXPAND_TO_HERO
    val sectionModifier = Modifier
        .fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = LayoutTokens.contentMaxWidth)
        .padding(horizontal = pagePadding)
        .fillMaxWidth()
        .then(
            if (revealLayerActive) {
                Modifier.graphicsLayer { alpha = contentReveal() }
            } else {
                Modifier
            },
        )
    val nowMillis by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            value = System.currentTimeMillis()
        }
    }
    val activeAlerts = remember(body.alerts) { body.alerts.filterNot { it.persistent } }
    val persistentAlerts = remember(body.alerts) { body.alerts.filter { it.persistent } }
    val process = processSummary(body)
    val heroHeightPx = with(density) { heroHeight.toPx() }.coerceAtLeast(1f)
    // 滚动只把偏移与英雄区可见性写入桥接状态，不重组列表；出屏后会话停帧但保留 EGL 与最后一帧。
    LaunchedEffect(listState, scrollBridge, heroHeightPx) {
        snapshotFlow {
            val heroGone = listState.firstVisibleItemIndex > 0
            val offset = if (heroGone) heroHeightPx else listState.firstVisibleItemScrollOffset.toFloat()
            (offset / heroHeightPx).coerceIn(0f, 1f)
        }
            .distinctUntilChanged()
            .collect { scrollBridge.fraction.floatValue = it }
    }

    CompositionLocalProvider(
        LocalGlyphMotionPaused provides paused,
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_list"),
            contentPadding = PaddingValues(bottom = listBottomPadding),
            verticalArrangement = Arrangement.spacedBy(LayoutTokens.cardSpacing),
        ) {
            item(key = "hero") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .onGloballyPositioned { coordinates ->
                            // heroRect/heroBounds 仅在事件回调与 draw/snapshotFlow 中读取（无组合期读者）：
                            // 直接写入不触发重组；滚动期每帧边界变化不再拉起 LaunchedEffect
                            // 逐帧重启与 HomePageContent 逐帧重组（P1 性能收敛）。
                            val bounds = coordinates.boundsInRoot()
                            if (isActiveHero) {
                                heroTransition?.heroRect = bounds
                                onHeroBoundsChanged(bounds)
                            }
                        },
                ) {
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
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                // 仅在 layer 阶段读取转场进度：卡片放大时首页文字渐入，不重组整页内容。
                                val state = heroTransition
                                val active = state?.active
                                alpha = if (pinned) 0f else if (isActiveHero && state != null && active != null &&
                                    active.direction == SceneHeroDirection.EXPAND_TO_HERO
                                ) {
                                    ((state.progress - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                } else {
                                    1f
                                }
                            },
                    )
                    if (!pagePlan.tier.liveSwipe) {
                        ClimateForegroundOverlay(
                            plan = pagePlan,
                            paused = paused,
                            scrolling = isScrolling,
                            coverAlpha = coverAlpha,
                            modifier = Modifier.matchParentSize(),
                        )
                    }
                }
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

        // 吸顶栏：不透明底衬不做整层 alpha 淡入淡出（过渡期整栏半透明透出滚动正文残片），
        // 改用高度展开/收起，底衬全程不透明、无透底窗口。
        MotionAnimatedVisibility(
            visible = showHeader,
            enter = expandVertically(MotionTokens.Content.expand),
            exit = shrinkVertically(MotionTokens.Content.expand),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            PinnedBlurHeader(
                title = body.displayTitle,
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

/** 场景强调色连续过渡容器：把颜色动画的重组作用域隔离在本组合内，内容 lambda 不随之逐帧重组。 */
@Composable
private fun SceneAccentTheme(targetAccent: Color, content: @Composable () -> Unit) {
    val accent by xinghouAnimateColorAsState(targetAccent, MotionTokens.Transition.color)
    val colors = remember(accent) { xinghouColors(accent) }
    CompositionLocalProvider(LocalXinghouColors provides colors) { content() }
}
