package com.xinghou.feature.locations

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xinghou.core.designsystem.component.ObservatoryGlyph
import com.xinghou.core.designsystem.component.ObservatoryIcon
import com.xinghou.core.designsystem.component.PlateInset
import com.xinghou.core.designsystem.component.SceneThumbnail
import com.xinghou.core.designsystem.component.autoFitSp
import com.xinghou.core.designsystem.component.rememberHaptics
import com.xinghou.core.designsystem.component.xinghouClickable
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import com.xinghou.core.domain.destinations.DestinationSearch
import com.xinghou.core.domain.destinations.FeaturedDestinations
import com.xinghou.core.domain.destinations.SearchScope
import com.xinghou.core.domain.destinations.SavedDestinations
import com.xinghou.core.domain.repository.WeatherRepository
import com.xinghou.core.model.CelestialBody
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 添加目的地页：默认推荐 16 处；输入关键词检索全目录；上限 10 个。 */
@Composable
fun AddLocationsRoute(
    weatherRepository: WeatherRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val allBodies by weatherRepository.observeBodies().collectAsStateWithLifecycle(initialValue = emptyList())
    val savedIds by weatherRepository.observeSavedBodyIds().collectAsStateWithLifecycle(initialValue = emptyList())
    var query by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val haptics = rememberHaptics()
    val colors = LocalXinghouColors.current
    val savedSet = remember(savedIds) { savedIds.toSet() }
    val capReached = savedIds.size >= SavedDestinations.MaxCount

    LaunchedEffect(Unit) {
        delay(320)
        runCatching { focusRequester.requestFocus() }
        keyboard?.show()
    }

    val featuredBodies = remember(allBodies) { FeaturedDestinations.order(allBodies) }
    val featuredIds = remember(featuredBodies) { featuredBodies.map { it.id }.toSet() }
    val duplicateNames = remember(allBodies) { duplicateNameSet(allBodies) }
    val filtered = remember(allBodies, featuredBodies, query, savedSet, featuredIds) {
        val q = query.trim()
        if (q.isEmpty()) featuredBodies
        else DestinationSearch.search(allBodies, q, SearchScope.ALL, savedSet, featuredIds).map { it.body }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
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
                Text("添加目的地", color = colors.inkPrimary, style = XinghouTypeScale.PageTitle, maxLines = 1)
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
            focusRequester = focusRequester,
            modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding),
        )
        if (notice.isNotBlank()) {
            Text(
                text = notice,
                color = colors.statusWarn,
                style = XinghouTypeScale.Condition,
                modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 6.dp),
            )
        }
        Text(
            text = if (query.isBlank()) "推荐目的地" else "搜索结果：${filtered.size} 处",
            color = colors.inkSecondary,
            style = XinghouTypeScale.Caption,
            modifier = Modifier.padding(horizontal = LayoutTokens.pageHorizontalPadding, vertical = 10.dp),
        )
        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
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
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(
                    start = LayoutTokens.pageHorizontalPadding,
                    end = LayoutTokens.pageHorizontalPadding,
                    bottom = 24.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(filtered, key = { it.id }) { body ->
                    val saved = body.id in savedSet
                    AddDestinationCard(
                        body = body,
                        label = destinationLabel(body, duplicateNames),
                        saved = saved,
                        enabled = !saved && !capReached,
                        onClick = {
                            when {
                                saved -> Unit
                                capReached -> {
                                    notice = "最多添加 ${SavedDestinations.MaxCount} 个目的地，请先删除一个"
                                    haptics.reject()
                                }
                                else -> {
                                    haptics.tick()
                                    notice = "已添加 ${body.displayTitle}"
                                    scope.launch {
                                        weatherRepository.addSavedBody(body.id)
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

@Composable
private fun AddDestinationCard(
    body: CelestialBody,
    label: String,
    saved: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalXinghouColors.current
    val nameSp = autoFitSp(label, 100.dp, 15f, 9f)
    PlateInset(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .xinghouClickable(
                onClick = onClick,
                pressedScale = 0.97f,
                contentDescription = if (saved) "$label 已添加" else "添加 $label",
            ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp)),
            ) {
                SceneThumbnail(
                    body = body,
                    modifier = Modifier.matchParentSize(),
                    fallbackColors = { listOf(androidx.compose.ui.graphics.Color(body.scene.topColor), androidx.compose.ui.graphics.Color(body.scene.midColor)) },
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = colors.inkPrimary,
                    fontSize = nameSp.sp,
                    lineHeight = (nameSp * 1.25f).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (body.parentNameZh.isNotBlank() && body.parentNameZh != body.nameZh) {
                        "${body.parentNameZh} / ${body.condition}"
                    } else {
                        body.condition
                    },
                    color = colors.inkSecondary,
                    style = XinghouTypeScale.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            saved -> colors.plateInset
                            enabled -> colors.accentFunctional.copy(alpha = 0.20f)
                            else -> colors.plateInset.copy(alpha = 0.6f)
                        },
                    )
                    .border(
                        1.dp,
                        when {
                            saved -> colors.hairlineStrong
                            enabled -> colors.accentFunctional.copy(alpha = 0.7f)
                            else -> colors.hairline
                        },
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (saved) {
                    Text("✓", color = colors.inkSecondary, style = XinghouTypeScale.Condition)
                } else {
                    ObservatoryGlyph(
                        ObservatoryIcon.PLUS,
                        Modifier.size(16.dp),
                        color = if (enabled) colors.accentFunctional else colors.inkTertiary.copy(alpha = 0.55f),
                    )
                }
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
    val base = body.displayTitle
    return if (body.cleanNameZh in duplicateNames && body.parentNameZh.isNotBlank() && !base.startsWith(body.parentNameZh)) {
        "${body.parentNameZh} $base"
    } else base
}
