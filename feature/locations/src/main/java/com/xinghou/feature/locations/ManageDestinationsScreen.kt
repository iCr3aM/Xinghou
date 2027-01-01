package com.xinghou.feature.locations

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.LocalSceneHeroTransition
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.SceneHeroDirection
import com.xinghou.core.designsystem.component.SceneThumbnail
import com.xinghou.core.designsystem.component.XinghouSheet
import com.xinghou.core.designsystem.component.XinghouSheetHeader
import com.xinghou.core.designsystem.component.predictiveBackDriven
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.MotionAnimatedVisibility
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.designsystem.theme.tokens.manageCardTextPolicy
import com.xinghou.core.designsystem.theme.xinghouAnimateItem
import com.xinghou.core.designsystem.theme.tokens.xinghouColors
import com.xinghou.core.domain.destinations.RecommendationSession
import com.xinghou.core.domain.destinations.SearchScope
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.destinations.destinationTitleFor
import com.xinghou.core.domain.destinations.previewTargetIds
import com.xinghou.core.domain.destinations.selectCardDisplayBody
import com.xinghou.core.domain.destinations.settleReveal
import com.xinghou.core.domain.repository.SettingsRepository
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.domain.selection.SelectionGate
import com.xinghou.core.domain.theme.SceneThemeResolver
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureFormatter
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.scene.heroPalette
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.FramePlanner
import com.xinghou.core.weatherscene.LocalWeatherSceneSnapshots
import com.xinghou.core.weatherscene.WeatherSceneAdapter
import com.xinghou.core.weatherscene.WeatherSceneRuntime
import com.xinghou.core.weatherscene.cardSnapshotSize
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 目的地管理页：整卡天气缩略背景、搜索全目录、恢复默认确认、左滑露出删除、撤销。 */
@Composable
fun LocationsRoute(
    weatherRepository: WeatherRepository,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    onSelected: () -> Unit,
    modifier: Modifier = Modifier,
    recommendationSession: RecommendationSession = RecommendationSession(0L),
) {
    val bodies by weatherRepository.observeBodies().collectAsStateWithLifecycle(initialValue = emptyList())
    val selected by weatherRepository.observeSelectedBody().collectAsStateWithLifecycle(initialValue = null)
    val savedIds by weatherRepository.observeSavedBodyIds().collectAsStateWithLifecycle(initialValue = emptyList())
    val unit by settingsRepository.observeTemperatureUnit().collectAsStateWithLifecycle(initialValue = TemperatureUnit.CELSIUS)
    var query by remember { mutableStateOf("") }
    var showResetConfirm by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var undoBody by remember { mutableStateOf<CelestialBody?>(null) }
    var lastUndo by remember { mutableStateOf<CelestialBody?>(null) }
    var openId by remember { mutableStateOf<String?>(null) }
    var pendingSelectId by remember { mutableStateOf<String?>(null) }
    val selectionGate = remember { SelectionGate() }
    val motionEnabled = LocalMotionEnabled.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val tier = remember(context) { WeatherSceneRuntime.tierFor(context) }
    val heroTransition = LocalSceneHeroTransition.current
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    var pendingNavigate by remember { mutableStateOf(false) }
    var pendingWasSaved by remember { mutableStateOf(false) }
    var pendingPlan by remember { mutableStateOf<FramePlan?>(null) }
    var pendingSourceRect by remember { mutableStateOf(Rect.Zero) }
    val planCache = remember { mutableMapOf<String, FramePlan>() }
    fun planFor(body: CelestialBody): FramePlan {
        val key = buildString {
            append(body.id)
            append('|')
            append(tier.label)
            append('|')
            append(body.condition)
            append('|')
            append(body.temperatureC)
            append('|')
            append(body.scene.kind)
            append('|')
            append(body.solarElevationDeg.toInt())
            append('|')
            append(body.solarAzimuthDeg.toInt())
        }
        synchronized(planCache) {
            if (planCache.size > 96) planCache.clear()
            return planCache.getOrPut(key) {
                FramePlanner.plan(WeatherSceneAdapter.from(body, heroPalette(body), SceneThemeResolver.resolve(body)), tier, body.id)
            }
        }
    }
    val selectedPlan = remember(selected, tier) {
        selected?.let { body -> planFor(body) }
    }
    val handleBack: () -> Unit = {
        val sel = selected
        val bounds = sel?.let { cardBounds[it.id] } ?: Rect.Zero
        val plan = selectedPlan
        if (motionEnabled && plan != null && bounds.width > 0f && bounds.height > 0f) {
            heroTransition?.playExpand(bounds, plan, instantPagerSelect = false)
        }
        onBack()
    }
    LaunchedEffect(pendingNavigate, pendingSelectId, selected?.id, savedIds) {
        val target = pendingSelectId
        if (pendingNavigate && target != null && selected?.id == target && (pendingWasSaved || target in savedIds)) {
            pendingNavigate = false
            val plan = pendingPlan
            val source = pendingSourceRect
            if (motionEnabled && plan != null && source.width > 0f && source.height > 0f &&
                heroTransition?.active == null
            ) {
                heroTransition?.playExpand(source, plan)
            }
            pendingPlan = null
            selectionGate.reset()
            onSelected()
        }
    }
    LaunchedEffect(heroTransition?.active, selected?.id, pendingSelectId) {
        val active = heroTransition?.active
        if (active != null && active.direction == SceneHeroDirection.COLLAPSE_TO_CARD) {
            val id = pendingSelectId ?: selected?.id
            val bounds = id?.let { cardBounds[it] } ?: Rect.Zero
            if (bounds.width > 0f && bounds.height > 0f) {
                heroTransition.collapseTargetRect = bounds
            }
        }
    }
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val compactLargeHeader = screenWidthDp < 360 && with(density) {
        AdaptiveTextTokens.RowLabel.base.lineHeight.toDp().value / AdaptiveTextTokens.RowLabel.base.lineHeight.value
    } >= 1.5f
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snapshots = LocalWeatherSceneSnapshots.current
    fun beginSelection(bodyId: String, displayBody: CelestialBody, wasSaved: Boolean) {
        val source = cardBounds[bodyId] ?: Rect.Zero
        val plan = planFor(displayBody)
        pendingSelectId = bodyId
        pendingWasSaved = wasSaved
        pendingSourceRect = source
        pendingPlan = plan
        pendingNavigate = true
        // 点击即启动过渡，不等待人为延迟；仓库写入并行执行，选中流追上后立刻导航。
        if (motionEnabled && source.width > 0f && source.height > 0f) {
            heroTransition?.playExpand(source, plan)
        }
        scope.launch {
            if (!wasSaved) weatherRepository.addSavedBody(bodyId)
            weatherRepository.selectBody(bodyId)
        }
        // 兜底：极端异常下选中流未追上时释放门控，避免后续点击被永久拒绝。
        scope.launch {
            delay(2500)
            if (pendingNavigate && pendingSelectId == bodyId) {
                pendingNavigate = false
                pendingPlan = null
                selectionGate.reset()
            }
        }
    }
    val baseColors = LocalXinghouColors.current
    val selectedScene = remember(selected) { selected?.let { SceneThemeResolver.resolve(it) } }
    val colors = remember(selectedScene) { xinghouColors(selectedScene?.let { Color(it.bodyAccentArgb) }) }
    val duplicateNames = remember(bodies) { duplicateNameSet(bodies) }
    val savedBodies = remember(bodies, savedIds) {
        val byId = bodies.associateBy { it.id }
        savedIds.mapNotNull { id -> byId[id] }
    }
    val savedSet = remember(savedIds) { savedIds.toSet() }
    val featuredIds = remember(bodies, savedSet, recommendationSession) {
        recommendationSession.featuredIds(allBodies = bodies, savedIds = savedSet, count = 16).toSet()
    }
    val searchIndex = rememberSearchIndex(bodies)
    val searchResults by rememberDestinationSearchResults(
        index = searchIndex,
        query = query,
        scope = SearchScope.ALL,
        savedIds = savedSet,
        featuredIds = featuredIds,
    )
    val filtered = if (query.trim().isEmpty()) savedBodies else searchResults
    val liveSavedById = remember(savedBodies) { savedBodies.associateBy { it.id } }
    // 进入管理页时若目标卡片不在视口内（收起过渡需要其真实几何），先无动画定位到目标卡片。
    LaunchedEffect(heroTransition?.active, savedBodies, query) {
        val active = heroTransition?.active ?: return@LaunchedEffect
        if (active.direction != SceneHeroDirection.COLLAPSE_TO_CARD || query.isNotBlank()) return@LaunchedEffect
        val index = savedBodies.indexOfFirst { it.id == active.plan.bodyId }
        if (index < 0) return@LaunchedEffect
        val columns = if ((screenWidthDp - 32) >= 540) 2 else 1
        val rowIndex = index / columns
        val visible = listState.layoutInfo.visibleItemsInfo.any { it.index == rowIndex }
        if (!visible && rowIndex > 0) listState.scrollToItem(rowIndex)
    }
    val previewTargets = remember(filtered, savedSet, query) {
        if (query.trim().isEmpty()) emptyList() else previewTargetIds(filtered, savedSet, 16)
    }
    val previews = rememberSearchPreviewBodies(weatherRepository, previewTargets, query)
    val currentMinuteBucket = System.currentTimeMillis() / 60_000L
    // 背景渐变在进入管理页时即固定（对应入场前预准备渐变色），选中变化离场时不再重算闪色。
    val entryScene = remember(selectedScene == null) { selectedScene }
    val pageBg = remember(entryScene, baseColors.canvas) {
        val top = entryScene?.let { Color(it.skyTopArgb) } ?: baseColors.canvas
        Brush.verticalGradient(listOf(top.copy(alpha = 0.72f), baseColors.canvas, baseColors.canvas))
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) openId = null
    }
    LaunchedEffect(selected?.id) {
        openId = null
    }
    LaunchedEffect(undoBody) {
        if (undoBody != null) lastUndo = undoBody
    }
    LaunchedEffect(savedIds) {
        notice = SavedDestinations.noticeAfterMutation(notice, savedIdsChanged = true)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val state = heroTransition
                alpha = if (state?.active?.direction == SceneHeroDirection.COLLAPSE_TO_CARD) {
                    (state.progress / 0.42f).coerceIn(0f, 1f)
                } else 1f
            }
            .background(pageBg)
            .predictiveBackDriven(
                enabled = !showResetConfirm,
                onBack = onBack,
                onGestureStart = {
                    val sel = selected
                    val bounds = sel?.let { cardBounds[it.id] } ?: Rect.Zero
                    val plan = selectedPlan
                    if (motionEnabled && plan != null && bounds.width > 0f && bounds.height > 0f) {
                        heroTransition?.beginBackGesture(bounds, plan)
                    } else {
                        heroTransition?.clear()
                    }
                },
                onProgress = { progress -> heroTransition?.setGestureProgress(progress) },
                onCancel = {
                    heroTransition?.setGestureProgress(0f)
                    heroTransition?.finish()
                },
                onCommit = {
                    heroTransition?.setGestureProgress(1f)
                    heroTransition?.finish()
                },
                applyTransform = true,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = LayoutTokens.touchTargetMin)
                    .graphicsLayer { alpha = heroTransition?.manageTitleAlpha() ?: 1f }
                    .padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(LayoutTokens.touchTargetMin)
                        .xinghouClickable(onClick = handleBack, contentDescription = "返回"),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    ObservatoryGlyph(ObservatoryIcon.BACK, Modifier.size(22.dp), color = colors.inkPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    XinghouText(
                        text = "目的地管理",
                        role = AdaptiveTextTokens.PageTitle,
                        color = colors.inkPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                    )
                    if (!compactLargeHeader) {
                        Text(
                            text = "已添加 ${savedIds.size} / ${SavedDestinations.MaxCount}",
                            color = colors.inkSecondary,
                            style = XinghouTypeScale.Caption,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = LayoutTokens.touchTargetMin)
                        .xinghouClickable(onClick = { showResetConfirm = true }, contentDescription = "恢复默认列表"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "恢复默认", color = colors.inkPrimary, style = XinghouTypeScale.Button)
                }
            }
            if (compactLargeHeader) {
                Text(
                    text = "已添加 ${savedIds.size} / ${SavedDestinations.MaxCount}",
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.Caption,
                    modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 4.dp),
                )
            }
            DestinationSearchField(
                query = query,
                onQueryChange = { query = it; notice = ""; openId = null },
                modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding),
            )
            if (query.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "搜索结果：${filtered.size} 处",
                        color = colors.inkSecondary,
                        style = XinghouTypeScale.Caption,
                    )
                }
            }
            MotionAnimatedVisibility(
                visible = notice.isNotBlank(),
                enter = fadeIn(MotionTokens.Content.enter),
                exit = fadeOut(MotionTokens.Content.exit),
            ) {
                Text(
                    text = notice,
                    color = colors.statusWarn,
                    style = XinghouTypeScale.Condition,
                    modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 8.dp),
                )
            }
            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val columns = if (maxWidth >= 540.dp) 2 else 1
                val rows = remember(filtered, columns) { filtered.chunked(columns) }
                // 可见行及相邻行的卡片宽幅帧提前预热，点击时只从缓存取图，杜绝现渲染 FBO 卡顿。
                LaunchedEffect(snapshots, rows, columns, density, heroTransition) {
                    if (snapshots == null) return@LaunchedEffect
                    val cardWidthDp = (maxWidth - LayoutTokens.pageHorizontalPadding * 2 -
                        if (columns >= 2) LayoutTokens.itemGap else 0.dp) / columns.coerceAtLeast(1)
                    val (w, h) = cardSnapshotSize(
                        with(density) { cardWidthDp.roundToPx() },
                        with(density) { ComponentTokens.Manage.cardHeight.roundToPx() },
                        tier,
                    )
                    val heroFraction = heroTransition?.heroFraction ?: 0.38f
                    snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { it.index } }
                        .distinctUntilChanged()
                        .collect { visible ->
                            val from = (visible.minOrNull() ?: 0) - 1
                            val to = (visible.maxOrNull() ?: 0) + 1
                            val bodies = (maxOf(0, from)..minOf(rows.lastIndex, to)).flatMap { rows[it] }
                            // FramePlan 计算移到后台线程，避免进入管理页/滚动时在主线程批量规划掉帧。
                            val plans = withContext(Dispatchers.Default) { bodies.map { planFor(it) } }
                            for (plan in plans) {
                                snapshots.request(plan, w, h, heroFraction, opaque = true)
                            }
                        }
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = LayoutTokens.pageHorizontalPadding,
                        end = LayoutTokens.pageHorizontalPadding,
                        top = 16.dp,
                        bottom = LayoutTokens.dockOverlayHeight + LayoutTokens.listBottomInset,
                    ),
                    verticalArrangement = Arrangement.spacedBy(LayoutTokens.itemGap),
                ) {
                    itemsIndexed(
                        items = rows,
                        key = { _, row -> row.joinToString(",") { it.id } },
                        contentType = { _, _ -> "destinationRow" },
                    ) { rowIndex, rowBodies ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val state = heroTransition
                                    val active = state?.active
                                    if (active != null && active.direction == SceneHeroDirection.COLLAPSE_TO_CARD) {
                                        val p = state.progress
                                        val start = 0.24f + rowIndex.coerceAtMost(6) * 0.038f
                                        alpha = ((p - start) / 0.50f).coerceIn(0f, 1f)
                                    }
                                }
                                .then(xinghouAnimateItem()),
                            horizontalArrangement = Arrangement.spacedBy(LayoutTokens.itemGap),
                        ) {
                            rowBodies.forEach { body ->
                                key(body.id) {
                                    val isSaved = body.id in savedSet
                                    val displayBody = selectCardDisplayBody(
                                        base = body,
                                        liveSavedById = liveSavedById,
                                        previewsById = previews,
                                        currentMinuteBucket = currentMinuteBucket,
                                        isSaved = isSaved,
                                    )
                                    ManagedDestinationCard(
                                        body = displayBody,
                                        label = destinationLabel(body, duplicateNames),
                                        unit = unit,
                                        isSelected = (pendingSelectId ?: selected?.id) == body.id,
                                        isSaved = isSaved,
                                        canRemove = isSaved && savedIds.size > 1,
                                        scenePlan = planFor(displayBody),
                                        revealed = openId == body.id,
                                        onRevealRequest = { reveal ->
                                            if (reveal) openId = body.id else if (openId == body.id) openId = null
                                        },
                                        onDragStarted = {
                                            if (openId != null && openId != body.id) openId = null
                                        },
                                        onClick = {
                                            if (!isSaved) {
                                                if (savedIds.size >= SavedDestinations.MaxCount) {
                                                    notice = "最多添加 ${SavedDestinations.MaxCount} 个目的地，请先删除一个"
                                                } else if (selectionGate.tryStart()) {
                                                    beginSelection(body.id, displayBody, wasSaved = false)
                                                }
                                            } else if (selectionGate.tryStart()) {
                                                beginSelection(body.id, displayBody, wasSaved = true)
                                            }
                                        },
                                        onDelete = {
                                            if (!canRemoveCheck(savedIds.size)) {
                                                notice = "至少保留 1 个目的地"
                                            } else {
                                                if (openId == body.id) openId = null
                                                notice = SavedDestinations.noticeAfterMutation(notice, savedIdsChanged = true)
                                                undoBody = body
                                                scope.launch {
                                                    weatherRepository.removeSavedBody(body.id)
                                                    delay(5000)
                                                    if (undoBody?.id == body.id) undoBody = null
                                                }
                                            }
                                        },
                                        onCannotRemove = {
                                            notice = "至少保留 1 个目的地"
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .onGloballyPositioned { coordinates ->
                                                val bounds = coordinates.boundsInRoot()
                                                cardBounds[body.id] = bounds
                                                val state = heroTransition
                                                val active = state?.active
                                                val targetId = pendingSelectId ?: selected?.id
                                                if (targetId == body.id && active != null &&
                                                    active.direction == SceneHeroDirection.COLLAPSE_TO_CARD
                                                ) {
                                                    state.collapseTargetRect = bounds
                                                }
                                            }
                                    )
                                }
                            }
                            repeat(columns - rowBodies.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item(key = "empty") {
                            if (bodies.isEmpty()) {
                                // 目录流尚未首帧到达时保留留白，避免转场瞬间闪现错误空态。
                                Spacer(Modifier.fillMaxWidth().height(240.dp))
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = if (query.isBlank()) "还没有添加目的地" else "未找到“${query.trim()}”",
                                        color = colors.inkPrimary,
                                        style = XinghouTypeScale.Body,
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "试试：火星、木星、珠穆朗玛峰、黑洞、超新星、土卫六",
                                        color = colors.inkSecondary,
                                        style = XinghouTypeScale.Caption,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        MotionAnimatedVisibility(
            visible = undoBody != null,
            // 撤销条为不透明底板：不做整层 alpha 淡变（短暂透底），仅位移进出（令牌规格）。
            enter = slideInVertically(MotionTokens.Content.enterOffset) { it / 3 },
            exit = slideOutVertically(MotionTokens.Content.exitOffset) { it / 3 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = LayoutTokens.pageHorizontalPadding, end = LayoutTokens.pageHorizontalPadding, bottom = 88.dp)
                .fillMaxWidth()
                .widthIn(max = 520.dp),
        ) {
            val removed = undoBody ?: lastUndo
            if (removed != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(ShapeTokens.PlateInset)
                        .background(colors.plateRaised)
                        .border(1.dp, colors.hairlineStrong, ShapeTokens.PlateInset)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "已移除 ${removed.displayTitle}",
                        color = colors.inkPrimary,
                        style = XinghouTypeScale.Body,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                    )
                    Spacer(Modifier.width(LayoutTokens.itemGap))
                    Box(
                        modifier = Modifier
                            .widthIn(min = LayoutTokens.touchTargetMin)
                            .heightIn(min = LayoutTokens.touchTargetMin)
                            .xinghouClickable(
                                onClick = {
                                    val target = removed
                                    undoBody = null
                                    notice = SavedDestinations.noticeAfterMutation(notice, savedIdsChanged = true)
                                    scope.launch { weatherRepository.addSavedBody(target.id) }
                                },
                                contentDescription = "撤销移除",
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "撤销", color = colors.accentFunctional, style = XinghouTypeScale.Button)
                    }
                }
            }
        }
    }
    if (showResetConfirm) {
        XinghouSheet(
            onDismissRequest = { showResetConfirm = false },
            heightFraction = 0.50f,
        ) { dismiss ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LayoutTokens.pageHorizontalPadding),
            ) {
                XinghouSheetHeader(
                    title = "恢复默认列表",
                    onClose = dismiss,
                    closeDescription = "关闭恢复默认确认",
                )
                Spacer(Modifier.height(LayoutTokens.rowGap))
                Text(
                    text = "将清空当前 ${savedIds.size} 个目的地并恢复 ${SavedDestinations.DefaultIds.size} 个默认目的地，是否继续？",
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.Body,
                )
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(LayoutTokens.itemGap),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = LayoutTokens.touchTargetMin)
                            .clip(ShapeTokens.PlateInset)
                            .border(1.dp, colors.hairlineStrong, ShapeTokens.PlateInset)
                            .xinghouClickable(onClick = dismiss, contentDescription = "取消恢复默认"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "取消", color = colors.inkSecondary, style = XinghouTypeScale.Button)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = LayoutTokens.touchTargetMin)
                            .clip(ShapeTokens.PlateInset)
                            .background(colors.statusWarn.copy(alpha = 0.16f))
                            .border(1.dp, colors.statusWarn.copy(alpha = 0.55f), ShapeTokens.PlateInset)
                            .xinghouClickable(
                                onClick = {
                                    query = ""
                                    openId = null
                                    notice = SavedDestinations.noticeAfterMutation(notice, resetConfirmed = true)
                                    scope.launch { weatherRepository.resetSavedBodies() }
                                    dismiss()
                                },
                                contentDescription = "确认恢复默认",
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "恢复默认", color = colors.statusWarn, style = XinghouTypeScale.Button)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

private fun canRemoveCheck(savedSize: Int): Boolean = savedSize > 1

@Composable
internal fun ManagedDestinationCard(
    body: CelestialBody,
    label: String,
    unit: TemperatureUnit,
    isSelected: Boolean,
    isSaved: Boolean,
    canRemove: Boolean,
    scenePlan: FramePlan,
    revealed: Boolean,
    onRevealRequest: (Boolean) -> Unit,
    onDragStarted: () -> Unit = {},
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onCannotRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    val density = LocalDensity.current
    val textScale = with(density) { AdaptiveTextTokens.RowLabel.base.lineHeight.toDp() }.value /
        AdaptiveTextTokens.RowLabel.base.lineHeight.value
    val textPolicy = manageCardTextPolicy(textScale)
    val revealWidth = ComponentTokens.Manage.swipeRevealWidth
    val revealPx = with(density) { revealWidth.toPx() }
    val revealAnim = remember(body.id) { Animatable(0f) }
    val springSpec = remember {
        spring<Float>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
    }
    var dragging by remember(body.id) { mutableStateOf(false) }
    var dragOffset by remember(body.id) { mutableFloatStateOf(0f) }
    var warned by remember(body.id) { mutableStateOf(false) }
    var deleting by remember(body.id) { mutableStateOf(false) }
    val velocityTracker = remember(body.id) { VelocityTracker() }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(ComponentTokens.Manage.corner)
    val cardHeight = ComponentTokens.Manage.cardHeight
    val motionEnabled = LocalMotionEnabled.current

    suspend fun settleRevealAnim(target: Float) {
        if (motionEnabled) revealAnim.animateTo(target, springSpec) else revealAnim.snapTo(target)
    }

    LaunchedEffect(revealed, revealPx, motionEnabled) {
        settleRevealAnim(if (revealed) revealPx else 0f)
    }

    Box(
        modifier = modifier
            .heightIn(min = cardHeight)
            .clip(shape)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) colors.accent.copy(alpha = 0.55f) else colors.hairlineStrong,
                shape = shape,
            ),
    ) {
        // 删除区与卡片同一外轮廓：实色铺满右侧、与卡片同高、无独立圆角
        Box(
            modifier = Modifier.matchParentSize(),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(revealWidth)
                    .testTag("manage_delete_${body.id}")
                    .background(Color(0xFFD9534F))
                    .xinghouClickable(onClick = {
                        if (!deleting) {
                            deleting = true
                            scope.launch {
                                settleRevealAnim(0f)
                                onRevealRequest(false)
                                onDelete()
                                deleting = false
                            }
                        }
                    }, contentDescription = "删除 ${body.displayTitle}"),
                contentAlignment = Alignment.Center,
            ) {
                Text("删除", color = Color.White, style = XinghouTypeScale.Button)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("manage_card_${body.id}")
                .graphicsLayer {
                    val reveal = if (dragging) dragOffset else revealAnim.value
                    val progress = (reveal / revealPx).coerceIn(0f, 1f)
                    translationX = -reveal
                    // 前景右侧圆角随露出进度收直，与删除区直线贴合；外轮廓由外层统一裁剪与描边
                    this.shape = RoundedCornerShape(
                        topStart = ComponentTokens.Manage.corner,
                        bottomStart = ComponentTokens.Manage.corner,
                        topEnd = ComponentTokens.Manage.corner * (1f - progress),
                        bottomEnd = ComponentTokens.Manage.corner * (1f - progress),
                    )
                    clip = true
                }
                .pointerInput(body.id, canRemove, revealPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            warned = false
                            onDragStarted()
                            velocityTracker.resetTracking()
                            dragOffset = revealAnim.value
                            dragging = true
                            scope.launch { revealAnim.stop() }
                        },
                        onDragEnd = {
                            val start = dragOffset
                            val velocity = velocityTracker.calculateVelocity().x
                            val keep = canRemove && settleReveal(start, revealPx, velocity)
                            scope.launch {
                                revealAnim.snapTo(start)
                                dragging = false
                                settleRevealAnim(if (keep) revealPx else 0f)
                                onRevealRequest(keep)
                            }
                        },
                        onDragCancel = {
                            val start = dragOffset
                            val keep = canRemove && settleReveal(start, revealPx, 0f)
                            scope.launch {
                                revealAnim.snapTo(start)
                                dragging = false
                                settleRevealAnim(if (keep) revealPx else 0f)
                                onRevealRequest(keep)
                            }
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            if (!canRemove) {
                                if (isSaved && !warned) {
                                    warned = true
                                    onCannotRemove()
                                }
                            } else {
                                val next = (dragOffset - amount).coerceIn(0f, revealPx)
                                dragOffset = next
                                velocityTracker.addPosition(change.uptimeMillis, Offset(next, 0f))
                            }
                        },
                    )
                }
                .xinghouClickable(
                    onClick = {
                        if (revealed || dragging || revealAnim.value > 1f) {
                            onRevealRequest(false)
                            scope.launch { settleRevealAnim(0f) }
                        } else {
                            onClick()
                        }
                    },
                    pressedScale = 0.98f,
                    contentDescription = "${body.displayTitle}，${body.condition}",
                ),
        ) {
            SceneThumbnail(
                plan = scenePlan,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Black.copy(alpha = 0.52f),
                            0.31f to Color.Black.copy(alpha = 0.30f),
                            0.56f to Color.Black.copy(alpha = 0.06f),
                            1f to Color.Black.copy(alpha = 0.54f),
                        ),
                    ),
            )
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(vertical = 16.dp)
                        .width(3.dp)
                        .fillMaxHeight()
                        .clip(ShapeTokens.Full)
                        .background(colors.accentFunctional),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = cardHeight)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LayoutTokens.rowGap)) {
                    XinghouText(
                        text = label,
                        role = AdaptiveTextTokens.ItemTitle,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = listOf(body.subtitleZh.takeIf { it.isNotBlank() && it != label }, body.condition.takeUnless { it == label })
                            .filterNotNull().distinct().joinToString(" / ").ifBlank { body.parentNameZh },
                        color = Color.White.copy(alpha = 0.86f),
                        style = XinghouTypeScale.Caption,
                        maxLines = 3,
                    )
                }
                val tempText = TemperatureFormatter.formatBody(body, unit)
                Column(
                    modifier = Modifier.widthIn(max = textPolicy.rightColumnMaxWidth),
                    horizontalAlignment = Alignment.End,
                ) {
                    XinghouText(
                        text = tempText,
                        role = AdaptiveTextTokens.CardTemp,
                        color = Color.White,
                        fontWeight = FontWeight.Light,
                        maxWidth = 88.dp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                    val range = if (textPolicy.rangeMaxLines >= 2) {
                        "高 ${TemperatureFormatter.formatBodyHigh(body, unit)}\n低 ${TemperatureFormatter.formatBodyLow(body, unit)}"
                    } else {
                        "${TemperatureFormatter.formatBodyHigh(body, unit)} / ${TemperatureFormatter.formatBodyLow(body, unit)}"
                    }
                    XinghouText(
                        text = range,
                        role = AdaptiveTextTokens.RowLabel,
                        color = Color.White.copy(alpha = 0.82f),
                        maxWidth = textPolicy.rangeMaxWidth,
                        maxLines = textPolicy.rangeMaxLines,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DestinationSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val colors = LocalXinghouColors.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(ShapeTokens.PlateInset)
            .background(colors.plateRaised)
            .border(1.dp, colors.hairline, ShapeTokens.PlateInset),
        contentAlignment = Alignment.CenterStart,
    ) {
        ObservatoryGlyph(
            ObservatoryIcon.SEARCH,
            Modifier
                .padding(start = 16.dp)
                .size(20.dp),
            color = colors.inkSecondary,
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = XinghouTypeScale.Body.copy(color = colors.inkPrimary),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accentFunctional),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .padding(start = 48.dp, end = if (query.isEmpty()) 16.dp else 48.dp),
            decorationBox = { inner ->
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(text = "搜索目的地", color = colors.inkTertiary, style = XinghouTypeScale.Body)
                    }
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(48.dp)
                    .xinghouClickable(onClick = { onQueryChange("") }, contentDescription = "清除搜索"),
                contentAlignment = Alignment.Center,
            ) {
                ObservatoryGlyph(ObservatoryIcon.CLOSE, Modifier.size(18.dp), color = colors.inkSecondary)
            }
        }
    }
}

private fun duplicateNameSet(bodies: List<CelestialBody>): Set<String> {
    val counts = mutableMapOf<String, Int>()
    bodies.forEach { counts[it.cleanNameZh] = (counts[it.cleanNameZh] ?: 0) + 1 }
    return counts.filterValues { it > 1 }.keys
}

private fun destinationLabel(body: CelestialBody, duplicateNames: Set<String>): String {
    val base = destinationTitleFor(body)
    return if (body.cleanNameZh in duplicateNames && body.parentNameZh.isNotBlank() && !base.startsWith(body.parentNameZh)) {
        "${body.parentNameZh} $base"
    } else base
}
