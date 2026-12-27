package com.xinghou.feature.locations

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.LocalSceneHeroTransition
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.XinghouText
import com.xinghou.core.designsystem.component.predictiveBackPage
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.MotionAnimatedVisibility
import com.xinghou.core.designsystem.theme.tokens.AdaptiveTextTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.designsystem.theme.tokens.addDestinationCardPolicy
import com.xinghou.core.designsystem.theme.tokens.AddDestinationCardPolicy
import com.xinghou.core.designsystem.theme.xinghouAnimateColorAsState
import com.xinghou.core.domain.destinations.RecommendationSession
import com.xinghou.core.domain.destinations.SearchScope
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.destinations.destinationLocationFor
import com.xinghou.core.domain.destinations.destinationTitleFor
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.domain.theme.SceneThemeResolver
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.scene.heroPalette
import com.xinghou.core.weatherscene.FramePlanner
import com.xinghou.core.weatherscene.WeatherSceneAdapter
import com.xinghou.core.weatherscene.WeatherSceneRuntime
import kotlinx.coroutines.launch

/** 添加目的地页：默认推荐 16 处；输入关键词检索全目录；上限 10 个。已添加项仅用高亮表示。 */
@Composable
fun AddLocationsRoute(
    weatherRepository: WeatherRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    recommendationSession: RecommendationSession = RecommendationSession(0L),
    onAdded: (String) -> Unit = {},
) {
    val allBodies by weatherRepository.observeBodies().collectAsStateWithLifecycle(initialValue = emptyList())
    val savedIds by weatherRepository.observeSavedBodyIds().collectAsStateWithLifecycle(initialValue = emptyList())
    val selected by weatherRepository.observeSelectedBody().collectAsStateWithLifecycle(initialValue = null)
    var query by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var pendingAddId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val colors = LocalXinghouColors.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val tier = remember(context) { WeatherSceneRuntime.tierFor(context) }
    val motionEnabled = LocalMotionEnabled.current
    val heroTransition = LocalSceneHeroTransition.current
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    LaunchedEffect(pendingAddId, selected?.id, savedIds) {
        val id = pendingAddId ?: return@LaunchedEffect
        if (selected?.id == id && id in savedIds) {
            pendingAddId = null
            onAdded(id)
        }
    }
    val textScale = with(density) { AdaptiveTextTokens.RowLabel.base.lineHeight.toDp() }.value /
        AdaptiveTextTokens.RowLabel.base.lineHeight.value
    val cardPolicy = addDestinationCardPolicy(textScale)
    val savedSet = remember(savedIds) { savedIds.toSet() }
    val capReached = savedIds.size >= SavedDestinations.MaxCount

    val featuredBodies = remember(allBodies, savedSet, recommendationSession) {
        val byId = allBodies.associateBy { it.id }
        recommendationSession.featuredIds(allBodies = allBodies, savedIds = savedSet, count = 16)
            .mapNotNull { byId[it] }
    }
    val featuredIds = remember(featuredBodies) { featuredBodies.map { it.id }.toSet() }
    val searchIndex = rememberSearchIndex(allBodies)
    val searchResults by rememberDestinationSearchResults(
        index = searchIndex,
        query = query,
        scope = SearchScope.ALL,
        savedIds = savedSet,
        featuredIds = featuredIds,
    )
    val filtered = if (query.trim().isEmpty()) featuredBodies else searchResults

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .predictiveBackPage(onBack = onBack)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LayoutTokens.touchTargetMin)
                .padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(LayoutTokens.touchTargetMin)
                    .xinghouClickable(onClick = onBack, contentDescription = "返回"),
                contentAlignment = Alignment.CenterStart,
            ) {
                ObservatoryGlyph(ObservatoryIcon.BACK, Modifier.size(22.dp), color = colors.inkPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                XinghouText(
                    text = "添加目的地",
                    role = AdaptiveTextTokens.PageTitle,
                    color = colors.inkPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                )
                Text(
                    "已添加 ${savedIds.size} / ${SavedDestinations.MaxCount}",
                    color = if (capReached) colors.statusWarn else colors.inkSecondary,
                    style = XinghouTypeScale.Caption,
                    maxLines = 1,
                )
            }
        }
        DestinationSearchField(
            query = query,
            onQueryChange = { query = it; notice = "" },
            modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding),
        )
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
        Text(
            text = if (query.isBlank()) "推荐目的地" else "搜索结果：${filtered.size} 处",
            color = colors.inkSecondary,
            style = XinghouTypeScale.Caption,
            modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 12.dp),
        )
        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("未找到“${query.trim()}”", color = colors.inkPrimary, style = XinghouTypeScale.Body)
                Spacer(Modifier.height(8.dp))
                Text(
                    "试试：火星、木星、珠穆朗玛峰、黑洞、超新星、土卫六",
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.Caption,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 120.dp),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(
                    start = LayoutTokens.pageHorizontalPadding,
                    end = LayoutTokens.pageHorizontalPadding,
                    bottom = 24.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(cardPolicy.gridHorizontalGap),
                verticalArrangement = Arrangement.spacedBy(LayoutTokens.itemGap),
            ) {
                items(filtered, key = { it.id }, contentType = { "destination" }) { body ->
                    val saved = body.id in savedSet
                    AddDestinationCard(
                        title = destinationTitleFor(body),
                        location = destinationLocationFor(body),
                        saved = saved,
                        enabled = !saved && !capReached,
                        policy = cardPolicy,
                        modifier = Modifier.onGloballyPositioned { coordinates ->
                            cardBounds[body.id] = coordinates.boundsInRoot()
                        },
                        onClick = {
                            when {
                                saved -> Unit
                                capReached -> {
                                    notice = "最多添加 ${SavedDestinations.MaxCount} 个目的地，请先删除一个"
                                }
                                else -> {
                                    notice = "已添加 ${body.displayTitle}"
                                    val bounds = cardBounds[body.id] ?: Rect.Zero
                                    if (motionEnabled && bounds.width > 0f && bounds.height > 0f) {
                                        val plan = FramePlanner.plan(
                                            WeatherSceneAdapter.from(body, heroPalette(body), SceneThemeResolver.resolve(body)),
                                            tier,
                                            body.id,
                                        )
                                        heroTransition?.playExpand(bounds, plan)
                                    }
                                    pendingAddId = body.id
                                    scope.launch {
                                        weatherRepository.addSavedBody(body.id)
                                        weatherRepository.selectBody(body.id)
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

private const val AddCardMinHeightDp = 72

@Composable
private fun AddDestinationCard(
    title: String,
    location: String,
    saved: Boolean,
    enabled: Boolean,
    policy: AddDestinationCardPolicy,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalXinghouColors.current
    val fill by xinghouAnimateColorAsState(
        targetValue = when {
            saved -> colors.accentFunctional.copy(alpha = 0.16f)
            enabled -> colors.plateRaised
            else -> colors.plateRaised.copy(alpha = 0.55f)
        },
        label = "addCardFill",
    )
    val stroke by xinghouAnimateColorAsState(
        targetValue = if (saved) colors.accentFunctional.copy(alpha = 0.85f) else colors.hairline,
        label = "addCardStroke",
    )
    val titleColor = if (enabled || saved) colors.inkPrimary else colors.inkTertiary
    val locationColor = if (enabled || saved) colors.inkSecondary else colors.inkTertiary.copy(alpha = 0.72f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AddCardMinHeightDp.dp)
            .clip(ShapeTokens.PlateInset)
            .background(fill)
            .border(1.dp, stroke, ShapeTokens.PlateInset)
            .xinghouClickable(
                onClick = onClick,
                pressedScale = 0.97f,
                contentDescription = when {
                    saved -> "已添加 $title"
                    enabled -> "添加 $title"
                    else -> "$title，已达添加上限"
                },
            )
            .padding(horizontal = policy.horizontalPadding, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val textWidth = maxWidth
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                XinghouText(
                    text = title,
                    role = AdaptiveTextTokens.RowTitle,
                    color = titleColor,
                    fontWeight = if (saved) FontWeight.SemiBold else FontWeight.Normal,
                    maxWidth = textWidth,
                    maxLines = policy.titleMaxLines,
                    minLines = policy.titleMinLines,
                )
                Spacer(Modifier.height(2.dp))
                XinghouText(
                    text = location,
                    role = AdaptiveTextTokens.RowLabel,
                    color = locationColor,
                    maxWidth = textWidth,
                    maxLines = 1,
                )
            }
        }
    }
}
